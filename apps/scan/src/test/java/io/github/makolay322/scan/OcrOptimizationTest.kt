package io.github.makolay322.scan

import android.content.Context
import io.github.makolay322.scan.data.ScanPreferences
import io.github.makolay322.scan.ocr.OcrEngine
import io.github.makolay322.scan.ocr.OcrQualityMode
import io.github.makolay322.scan.ocr.OcrVoting
import io.github.makolay322.scan.ocr.TessDataManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OcrOptimizationTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun qualityModesExposeOnlyAutoAndFastAndMigrateLegacyValues() {
        assertEquals(listOf(OcrQualityMode.AUTO, OcrQualityMode.FAST), OcrQualityMode.entries)

        assertEquals(OcrQualityMode.AUTO, OcrQualityMode.fromId(null))
        assertEquals(OcrQualityMode.AUTO, OcrQualityMode.fromId(""))
        assertEquals(OcrQualityMode.AUTO, OcrQualityMode.fromId("auto"))
        assertEquals(OcrQualityMode.AUTO, OcrQualityMode.fromId("AUTO"))
        assertEquals(OcrQualityMode.AUTO, OcrQualityMode.fromId("balanced"))
        assertEquals(OcrQualityMode.AUTO, OcrQualityMode.fromId("BALANCED"))
        assertEquals(OcrQualityMode.AUTO, OcrQualityMode.fromId("unknown"))

        assertEquals(OcrQualityMode.FAST, OcrQualityMode.fromId("fast"))
        assertEquals(OcrQualityMode.FAST, OcrQualityMode.fromId("FAST"))
        assertEquals(OcrQualityMode.FAST, OcrQualityMode.fromId(" fast "))
    }

    @Test
    fun scanPreferencesMigratesLegacyValuesToAutoAndPersistsSelection() {
        val ctx = RuntimeEnvironment.getApplication()
        val rawPrefs = ctx.getSharedPreferences("kolay_scan_prefs", Context.MODE_PRIVATE)

        for (legacy in listOf("balanced", "BALANCED", "best", "unknown")) {
            rawPrefs.edit().putString(ScanPreferences.KEY_OCR_QUALITY_MODE, legacy).commit()
            val prefs = ScanPreferences(ctx)
            assertEquals("Legacy '$legacy' must migrate to AUTO", OcrQualityMode.AUTO, prefs.state.value.ocrQualityMode)
        }

        rawPrefs.edit().remove(ScanPreferences.KEY_OCR_QUALITY_MODE).commit()
        val fresh = ScanPreferences(ctx)
        assertEquals(OcrQualityMode.AUTO, fresh.state.value.ocrQualityMode)

        fresh.setOcrQualityMode(OcrQualityMode.FAST)
        assertEquals(OcrQualityMode.FAST, fresh.state.value.ocrQualityMode)
        assertEquals(OcrQualityMode.FAST, ScanPreferences(ctx).state.value.ocrQualityMode)

        fresh.setOcrQualityMode(OcrQualityMode.AUTO)
        assertEquals(OcrQualityMode.AUTO, ScanPreferences(ctx).state.value.ocrQualityMode)
    }

    @Test
    fun confidenceThresholdGatingRunsExtraPassesOnlyInAutoBelow80() {
        assertEquals(80f, OcrEngine.MULTI_PASS_CONFIDENCE_THRESHOLD, 0f)

        val emptyPass = OcrVoting.PassResult(emptyList(), 1000, 1000)
        assertEquals(0f, OcrEngine.meanWordConfidence(emptyPass), 0.001f)

        val lowConfPass = OcrVoting.PassResult(
            width = 1000,
            height = 1000,
            words = listOf(
                OcrVoting.PassWord("A", 70f, 0, 0, 10, 10),
                OcrVoting.PassWord("B", 89.8f, 20, 0, 30, 10),
            ),
        )
        assertEquals(79.9f, OcrEngine.meanWordConfidence(lowConfPass), 0.01f)
        assertTrue(OcrEngine.shouldRunExtraPasses(OcrQualityMode.AUTO, OcrEngine.meanWordConfidence(lowConfPass)))
        assertEquals(
            listOf(
                OcrEngine.PassVariant.BG_NORM_2400,
                OcrEngine.PassVariant.GRAY_3000,
                OcrEngine.PassVariant.GRAY_2400,
                OcrEngine.PassVariant.ADAPT_SOFT_2400,
            ),
            OcrEngine.resolvePassPlan(OcrQualityMode.AUTO, OcrEngine.meanWordConfidence(lowConfPass)),
        )

        // Exactly at threshold (80.0) and above: AUTO finishes in single pass
        assertFalse(OcrEngine.shouldRunExtraPasses(OcrQualityMode.AUTO, 80f))
        assertFalse(OcrEngine.shouldRunExtraPasses(OcrQualityMode.AUTO, 91.5f))
        assertEquals(
            listOf(OcrEngine.PassVariant.BG_NORM_2400),
            OcrEngine.resolvePassPlan(OcrQualityMode.AUTO, 80f),
        )

        // Empty pass (mean 0 < 80) in AUTO triggers extra passes
        assertTrue(OcrEngine.shouldRunExtraPasses(OcrQualityMode.AUTO, 0f))

        // FAST mode never runs extra passes regardless of confidence
        assertFalse(OcrEngine.shouldRunExtraPasses(OcrQualityMode.FAST, 0f))
        assertFalse(OcrEngine.shouldRunExtraPasses(OcrQualityMode.FAST, 45f))
        assertFalse(OcrEngine.shouldRunExtraPasses(OcrQualityMode.FAST, 95f))
        assertEquals(
            listOf(OcrEngine.PassVariant.BG_NORM_2400),
            OcrEngine.resolvePassPlan(OcrQualityMode.FAST, 45f),
        )
    }

    @Test
    fun votingAlignsMultiScalePassesSelectsMajorityAndPreservesAnchorBoxes() {
        // Anchor pass at 1000x1000 has one misread word ("Befund" -> "8efund")
        val pass1 = OcrVoting.PassResult(
            width = 1000,
            height = 1000,
            words = listOf(
                OcrVoting.PassWord("Patient", 92f, 100, 100, 260, 140, paraIndex = 0, lineIndex = 0),
                OcrVoting.PassWord("8efund", 54f, 280, 100, 440, 140, paraIndex = 0, lineIndex = 0),
                OcrVoting.PassWord("Unter-", 90f, 100, 160, 240, 200, paraIndex = 0, lineIndex = 1),
                OcrVoting.PassWord("suchung", 91f, 100, 220, 280, 260, paraIndex = 0, lineIndex = 2),
            ),
        )
        // Second pass at 1250x1250 (1.25x scale) reads "Befund" cleanly and catches a missed word "Datum"
        val pass2 = OcrVoting.PassResult(
            width = 1250,
            height = 1250,
            words = listOf(
                OcrVoting.PassWord("Patient", 93f, 125, 125, 325, 175),
                OcrVoting.PassWord("Befund", 89f, 350, 125, 550, 175),
                OcrVoting.PassWord("Datum", 91f, 625, 125, 780, 175),
                OcrVoting.PassWord("Unter-", 88f, 125, 200, 300, 250),
                OcrVoting.PassWord("suchung", 90f, 125, 275, 350, 325),
            ),
        )
        // Third pass at 1000x1000 agrees on "Befund" and "Datum"
        val pass3 = OcrVoting.PassResult(
            width = 1000,
            height = 1000,
            words = listOf(
                OcrVoting.PassWord("Patient", 91f, 100, 100, 260, 140),
                OcrVoting.PassWord("Befund", 87f, 280, 100, 440, 140),
                OcrVoting.PassWord("Datum", 88f, 500, 100, 624, 140),
                OcrVoting.PassWord("Unter-", 89f, 100, 160, 240, 200),
                OcrVoting.PassWord("suchung", 92f, 100, 220, 280, 260),
            ),
        )

        val page = OcrVoting.vote(listOf(pass1, pass2, pass3), addMissingMinVotes = 2)

        // Anchor dimensions and exact bounding box of corrected word must remain untouched for PDF alignment
        assertEquals(1000, page.width)
        assertEquals(1000, page.height)
        val befundWord = page.words.first { it.text == "Befund" }
        assertEquals(280, befundWord.left)
        assertEquals(100, befundWord.top)
        assertEquals(440, befundWord.right)
        assertEquals(140, befundWord.bottom)

        // Missed word agreed by >=2 secondary passes is recovered into anchor coordinate space
        val datumWord = page.words.firstOrNull { it.text == "Datum" }
        assertTrue("Expected missed word 'Datum' to be recovered", datumWord != null)
        assertTrue("Recovered box left should be ~500, got ${datumWord!!.left}", datumWord.left in 495..505)

        // PDF word list keeps original hyphenated word boxes, while plain text joins line-end hyphenation
        assertTrue(page.words.any { it.text == "Unter-" })
        assertTrue(page.words.any { it.text == "suchung" })
        assertTrue("Plain text should de-hyphenate 'Unter-\\nsuchung', got:\n${page.text}", page.text.contains("Untersuchung"))
    }

    @Test
    fun votingSinglePassPreservesAnchorBoxesAndRawText() {
        val anchor = OcrVoting.PassResult(
            width = 1200,
            height = 1600,
            rawText = "Hallo Welt",
            words = listOf(
                OcrVoting.PassWord("Hallo", 95f, 50, 80, 180, 120),
                OcrVoting.PassWord("Welt", 94f, 200, 80, 310, 120),
            ),
        )
        val page = OcrVoting.vote(listOf(anchor))
        assertEquals("Hallo Welt", page.text)
        assertEquals(1200, page.width)
        assertEquals(1600, page.height)
        assertEquals(2, page.words.size)
        assertEquals(50, page.words[0].left)
        assertEquals(310, page.words[1].right)
    }

    @Test
    fun votingRejectsGarbageCandidateEvenWithHigherRawConfidence() {
        val cands = listOf(
            OcrVoting.PassWord("Test", 78f, 0, 0, 50, 20),
            OcrVoting.PassWord("|~^", 84f, 0, 0, 50, 20),
        )
        val (chosen, _) = OcrVoting.chooseBestText(cands)
        assertEquals("Test", chosen)
    }

    @Test
    fun tessDataManagerUsesOnlyFastDirectoryLayout() {
        val root = tmp.newFolder("tess-fast-only")
        val mgr = TessDataManager(root)
        assertEquals(File(root, "tessdata"), mgr.tessDataDir)
        assertEquals(File(File(root, "tessdata"), "deu.traineddata"), mgr.fileFor("deu"))
        assertFalse(mgr.isInstalled("deu"))
    }
}
