package io.github.makolay322.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import io.github.makolay322.scan.imaging.PageImaging
import io.github.makolay322.scan.ocr.OcrEngine
import io.github.makolay322.scan.ocr.OcrPage
import io.github.makolay322.scan.ocr.OcrWord
import io.github.makolay322.scan.pdf.SearchablePdfWriter
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SearchablePdfWriterTest {

    private fun tinyJpeg(): ByteArray {
        val bmp = Bitmap.createBitmap(64, 90, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    @Test
    fun extractsLatinTurkishCyrillicArabicDevanagariAndCjkFromToUnicodeLayer() {
        val samples = listOf(
            "Hello",
            "Türkçeğüşıöçİ",
            "Привет",
            "мир",
            "مرحبا",
            "بالعالم",
            "नमस्ते",
            "दुनिया",
            "你好世界文档测试",
            "こんにちは世界",
        )
        val words = samples.mapIndexed { idx, w ->
            OcrWord(w, left = 40, top = 60 + idx * 60, right = 480, bottom = 100 + idx * 60)
        }
        val ocrPage = OcrPage(
            text = samples.joinToString(" "),
            words = words,
            width = 600,
            height = 840,
        )

        val pdfOut = ByteArrayOutputStream()
        val writer = SearchablePdfWriter(pdfOut)
        writer.addPage(tinyJpeg(), 600, 840, ocrPage)
        writer.finish()
        val pdfBytes = pdfOut.toByteArray()

        PDDocument.load(pdfBytes).use { doc ->
            val extracted = PDFTextStripper().getText(doc)
            for (token in samples) {
                assertTrue(
                    "Expected extracted PDF text to contain '$token', got:\n$extracted",
                    extracted.contains(token),
                )
            }
        }
    }

    @Test
    fun ocrPrepareNormalizesResolutionRemovesShadowsAndDeskews() {
        // Synthetic small (600x840) shadowed, +3.5 deg tilted document image
        val w = 600
        val h = 840
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        // Uneven lighting gradient (bright top-left 245 -> shadowed bottom-right 140)
        val row = IntArray(w)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val bg = (245 - (x * 45) / w - (y * 60) / h).coerceIn(120, 250)
                row[x] = Color.rgb(bg, bg, bg)
            }
            bmp.setPixels(row, 0, w, 0, y, w, 1)
        }
        // Draw tilted synthetic text lines (+3.5 degrees downward left-to-right)
        cv.save()
        cv.rotate(3.5f, w * 0.5f, h * 0.5f)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 25, 28)
            strokeWidth = 5f
        }
        for (line in 0 until 18) {
            val y = 110f + line * 34f
            cv.drawLine(70f, y, w - 70f, y, ink)
        }
        cv.restore()

        val prep = OcrEngine.prepareForOcr(bmp, maxSide = 1200)
        try {
            // Small image must be upscaled toward target long side
            assertEquals(1200, maxOf(prep.bitmap.width, prep.bitmap.height))
            // Skew detector must detect the ~+3.5 deg tilt
            assertTrue("Expected positive skew near +3.5 deg, got ${prep.skewDeg}", prep.skewDeg in 2.0f..5.0f)
            // Shadowed bottom-right background should now be normalized near white (>225)
            val brPixel = prep.bitmap.getPixel(prep.bitmap.width - 20, prep.bitmap.height - 20)
            val brLuma = Color.red(brPixel)
            assertTrue("Expected shadowed corner normalized near white, got $brLuma", brLuma >= 220)
            // Un-rotating a word rect must keep valid in-bounds dimensions
            val rect = Rect(200, 300, 360, 340)
            val unrot = OcrEngine.unrotateRect(rect, prep.skewDeg, prep.bitmap.width, prep.bitmap.height)
            assertTrue(unrot.width() > 0 && unrot.height() > 0)
            assertTrue(unrot.left >= 0 && unrot.top >= 0)
        } finally {
            prep.bitmap.recycle()
            bmp.recycle()
        }

        // Quad area fraction helper matches known rectangle area
        val halfQuad = floatArrayOf(0.25f, 0.25f, 0.75f, 0.25f, 0.75f, 0.75f, 0.25f, 0.75f)
        assertEquals(0.25f, PageImaging.quadAreaFraction(halfQuad), 1e-4f)
    }

    @Test
    fun ocrPrepareDetectsWideSkewUpTo15DegreesAndBuildsAllVariants() {
        val w = 640
        val h = 900
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(Color.rgb(242, 240, 236))
        cv.save()
        cv.rotate(11.0f, w * 0.5f, h * 0.5f)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 20, 22)
            strokeWidth = 5f
        }
        for (line in 0 until 18) {
            val y = 120f + line * 36f
            cv.drawLine(90f, y, w - 90f, y, ink)
        }
        cv.restore()

        val prep = OcrEngine.prepareForOcr(bmp, maxSide = 1200)
        val adapt = OcrEngine.prepareVariant(bmp, OcrEngine.PassVariant.ADAPT_SOFT_2400, prep.skewDeg, maxSideOverride = 1200)
        val grayHi = OcrEngine.prepareVariant(bmp, OcrEngine.PassVariant.GRAY_3000, prep.skewDeg, maxSideOverride = 1500)
        try {
            assertTrue("Expected wide skew near +11.0 deg, got ${prep.skewDeg}", prep.skewDeg in 9.5f..12.5f)
            assertEquals(1200, maxOf(adapt.bitmap.width, adapt.bitmap.height))
            assertEquals(1500, maxOf(grayHi.bitmap.width, grayHi.bitmap.height))
            assertEquals(prep.skewDeg, adapt.skewDeg, 1e-3f)
            assertEquals(prep.skewDeg, grayHi.skewDeg, 1e-3f)
        } finally {
            prep.bitmap.recycle()
            adapt.bitmap.recycle()
            grayHi.bitmap.recycle()
            bmp.recycle()
        }
    }
}
