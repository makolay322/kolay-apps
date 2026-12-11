package io.github.makolay322.scan

import android.graphics.Bitmap
import android.graphics.Color
import io.github.makolay322.scan.ocr.OcrPage
import io.github.makolay322.scan.ocr.OcrWord
import io.github.makolay322.scan.pdf.SearchablePdfWriter
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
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
}
