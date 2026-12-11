package io.github.makolay322.scan

import android.graphics.Bitmap
import android.graphics.Color
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import io.github.makolay322.scan.pdf.PdfEditorEngine
import io.github.makolay322.scan.pdf.PdfOpenError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PdfEditorEngineTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun makeSamplePdf(name: String, pages: Int): File {
        val file = tmp.newFile(name)
        PDDocument().use { doc ->
            repeat(pages) { i ->
                val page = PDPage(if (i % 2 == 0) PDRectangle.A4 else PDRectangle.LETTER)
                doc.addPage(page)
            }
            doc.save(file)
        }
        return file
    }

    private fun makeSampleImage(name: String): File {
        val file = tmp.newFile(name)
        val bmp = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(210, 220, 230)) }
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bmp.recycle()
        return file
    }

    @Test
    fun mergeSplitReorderRotateDeleteAndInsertImageWork() {
        val workTmp = tmp.newFolder("pdf_tmp")
        val pdfA = makeSamplePdf("a.pdf", 2)
        val pdfB = makeSamplePdf("b.pdf", 3)
        val img = makeSampleImage("photo.jpg")

        // 1. Merge A (2 pages) + B (3 pages) = 5 pages
        val mergedOut = ByteArrayOutputStream()
        PdfEditorEngine.mergePdfs(listOf(pdfA, pdfB), mergedOut, workTmp)
        val mergedFile = tmp.newFile("merged.pdf").apply { writeBytes(mergedOut.toByteArray()) }
        assertEquals(5, PdfEditorEngine.inspect(mergedFile, tmpDir = workTmp).pageCount)

        // 2. Split/extract pages [0, 3]
        val splitOut = ByteArrayOutputStream()
        PdfEditorEngine.extractPages(mergedFile, listOf(0, 3), splitOut, workTmp)
        val splitFile = tmp.newFile("split.pdf").apply { writeBytes(splitOut.toByteArray()) }
        assertEquals(2, PdfEditorEngine.inspect(splitFile, tmpDir = workTmp).pageCount)

        // 3. Reorder + rotate + delete + insert image
        val refs = listOf(
            PdfEditorEngine.PageRef.PdfPageRef(mergedFile, pageIndex = 4, rotationDeg = 90),
            PdfEditorEngine.PageRef.ImagePageRef(img, rotationDeg = 180),
            PdfEditorEngine.PageRef.PdfPageRef(mergedFile, pageIndex = 1, rotationDeg = 270),
        )
        val editedOut = ByteArrayOutputStream()
        PdfEditorEngine.buildPdf(refs, editedOut, workTmp)
        PDDocument.load(editedOut.toByteArray()).use { doc ->
            assertEquals(3, doc.numberOfPages)
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(180, doc.getPage(1).rotation)
            assertEquals(270, doc.getPage(2).rotation)
        }
    }

    @Test
    fun brokenPdfThrowsClearCorruptedError() {
        val workTmp = tmp.newFolder("pdf_broken")
        val broken = tmp.newFile("broken.pdf").apply { writeText("NOT A VALID PDF FILE") }
        assertThrows(PdfOpenError.Corrupted::class.java) {
            PdfEditorEngine.inspect(broken, tmpDir = workTmp)
        }
    }

    @Test
    fun encryptedPdfRequiresPasswordAndUnlocksWithCorrectPassword() {
        val workTmp = tmp.newFolder("pdf_enc")
        val locked = tmp.newFile("locked.pdf")
        org.apache.pdfbox.pdmodel.PDDocument().use { doc ->
            doc.addPage(org.apache.pdfbox.pdmodel.PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.A4))
            val policy = org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy("owner123", "user123", org.apache.pdfbox.pdmodel.encryption.AccessPermission())
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(locked)
        }
        assertThrows(PdfOpenError.Encrypted::class.java) {
            PdfEditorEngine.inspect(locked, password = "", tmpDir = workTmp)
        }
        assertThrows(PdfOpenError.Encrypted::class.java) {
            PdfEditorEngine.inspect(locked, password = "wrong", tmpDir = workTmp)
        }
        val info = PdfEditorEngine.inspect(locked, password = "user123", tmpDir = workTmp)
        assertEquals(1, info.pageCount)

        val unlocked = tmp.newFile("unlocked.pdf")
        PdfEditorEngine.decryptCopy(locked, "user123", unlocked, workTmp)
        assertEquals(1, PdfEditorEngine.inspect(unlocked, password = "", tmpDir = workTmp).pageCount)
    }
}
