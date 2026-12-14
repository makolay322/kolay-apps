package io.github.makolay322.scan

import io.github.makolay322.scan.data.DocumentLibraryStore
import io.github.makolay322.scan.data.EditorPage
import io.github.makolay322.scan.ocr.OcrLanguage
import io.github.makolay322.scan.ocr.TessDataManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Locale

class OcrCatalogAndLibraryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun ocrCatalogContainsAll12AppLanguagesWithValidPinnedHashesAndUrls() {
        val expectedCodes = setOf(
            "eng", "tur", "spa", "por", "deu", "fra",
            "rus", "ara", "hin", "ind", "chi_sim", "jpn",
        )
        assertEquals(12, OcrLanguage.catalog.size)
        assertEquals(expectedCodes, OcrLanguage.catalog.map { it.code }.toSet())

        val hex64 = Regex("^[0-9a-f]{64}$")
        for (lang in OcrLanguage.catalog) {
            assertTrue("Bad hash for ${lang.code}", hex64.matches(lang.sha256))
            assertTrue("Size must be > 0 for ${lang.code}", lang.sizeBytes > 500_000L)
            assertTrue(
                "URL must be pinned HTTPS on raw.githubusercontent.com",
                lang.downloadUrl.startsWith("https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/${OcrLanguage.TESSDATA_COMMIT}/"),
            )
            assertTrue(TessDataManager.verifySha256(lang.sha256, lang.sha256.uppercase(Locale.ROOT)))
            assertFalse(TessDataManager.verifySha256("0".repeat(64), lang.sha256))
        }
    }

    @Test
    fun suggestForLocaleMapsAllSupportedLocales() {
        assertEquals("tur", OcrLanguage.suggestForLocale(Locale.forLanguageTag("tr-TR")).code)
        assertEquals("ara", OcrLanguage.suggestForLocale(Locale.forLanguageTag("ar-SA")).code)
        assertEquals("chi_sim", OcrLanguage.suggestForLocale(Locale.forLanguageTag("zh-CN")).code)
        assertEquals("jpn", OcrLanguage.suggestForLocale(Locale.forLanguageTag("ja-JP")).code)
        assertEquals("ind", OcrLanguage.suggestForLocale(Locale.forLanguageTag("id-ID")).code)
        assertEquals("hin", OcrLanguage.suggestForLocale(Locale.forLanguageTag("hi-IN")).code)
        assertEquals("eng", OcrLanguage.suggestForLocale(Locale.forLanguageTag("sv-SE")).code)
    }

    @Test
    fun tessDataManagerTracksInstallAndDeleteAndHashesFiles() {
        val dir = tmp.newFolder("tess")
        val mgr = TessDataManager(dir)
        assertTrue(mgr.installedCodes().isEmpty())

        mgr.tessDataDir.mkdirs()
        val f = mgr.fileFor("eng")
        f.writeBytes("sample-traineddata".toByteArray())
        assertTrue(mgr.isInstalled("eng"))
        assertEquals(listOf("eng"), mgr.installedCodes())
        assertTrue(mgr.totalInstalledBytes() > 0L)
        val actualHash = TessDataManager.sha256OfFile(f)
        assertEquals(64, actualHash.length)

        assertTrue(mgr.delete("eng"))
        assertFalse(mgr.isInstalled("eng"))
    }

    @Test
    fun documentLibrarySupportsSearchByNameAndOcrRenameAndDelete() {
        val store = DocumentLibraryStore(tmp.newFolder("docs"))
        val p1 = tmp.newFile("p1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val p2 = tmp.newFile("p2.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }

        val d1 = store.saveDocument(
            title = "Electricity Bill",
            pages = listOf(EditorPage(sourceFile = p1, ocrText = "Account total 145 EUR")),
        )
        val d2 = store.saveDocument(
            title = "Passport Scan",
            pages = listOf(EditorPage(sourceFile = p2, ocrText = "Republic of Türkiye")),
        )

        assertEquals(2, store.documents.value.size)
        assertTrue(d1.matchesQuery("electricity"))
        assertTrue(d1.matchesQuery("145 eur"))
        assertFalse(d1.matchesQuery("passport"))
        assertTrue(d2.matchesQuery("türkiye"))

        store.rename(d1.id, "Utility Invoice 2026")
        assertEquals("Utility Invoice 2026", store.documents.value.first { it.id == d1.id }.title)

        store.delete(d1.id)
        assertEquals(1, store.documents.value.size)
    }

    @Test
    fun corruptIndexIsKeptAndDocumentsAreRecoveredInsteadOfOverwritten() {
        val root = tmp.newFolder("docs-corrupt")
        val src = tmp.newFile("c1.jpg").apply { writeBytes(byteArrayOf(7, 8, 9)) }
        val saved = DocumentLibraryStore(root).saveDocument(title = "Tax 2026", pages = listOf(EditorPage(sourceFile = src)))
        val index = java.io.File(root, "documents.json")
        index.writeText("{\"documents\": [ truncated")

        val reopened = DocumentLibraryStore(root)
        assertEquals(listOf(saved.id), reopened.documents.value.map { it.id })
        assertEquals(1, reopened.documents.value.single().pages.size)
        val backups = root.listFiles { f -> f.name.startsWith("documents.corrupt-") }.orEmpty()
        assertEquals(1, backups.size)
        assertTrue(backups.single().readText().contains("truncated"))

        // The recovered list survives a relaunch even when nothing was saved in between.
        assertEquals(listOf(saved.id), DocumentLibraryStore(root).documents.value.map { it.id })

        // A later save must keep the recovered document next to the new one.
        reopened.saveDocument(title = "New", pages = listOf(EditorPage(sourceFile = src)))
        assertEquals(2, DocumentLibraryStore(root).documents.value.size)
    }

    @Test
    fun savingTwiceWithTheSameIdUpdatesOneDocument() {
        val store = DocumentLibraryStore(tmp.newFolder("docs-twice"))
        val src = tmp.newFile("t1.jpg").apply { writeBytes(byteArrayOf(1)) }
        val pages = listOf(EditorPage(sourceFile = src))
        store.saveDocument(docId = "fixed-id", title = "A", pages = pages)
        store.saveDocument(docId = "fixed-id", title = "B", pages = pages)
        assertEquals(listOf("B"), store.documents.value.map { it.title })
    }
}
