package io.github.makolay322.scan.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import io.github.makolay322.scan.imaging.PageImaging
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.IdentityHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed class PdfOpenError(message: String, cause: Throwable? = null) : IOException(message, cause) {
    class Encrypted(cause: Throwable? = null) : PdfOpenError("PDF is password-protected", cause)
    class Corrupted(cause: Throwable? = null) : PdfOpenError("PDF file is damaged or invalid", cause)
}

/**
 * Page-level PDF tools engine powered by PdfBox-Android:
 * merge multiple PDFs, split/extract page subsets, reorder, rotate, delete, and insert images.
 * Handles encrypted and broken PDFs with clear typed exceptions.
 */
object PdfEditorEngine {
    const val A4_W = 595.28f
    const val A4_H = 841.89f
    private const val PDF_DPI = 300f
    private const val JPEG_QUALITY = 0.90f

    sealed class PageRef {
        abstract val rotationDeg: Int

        data class PdfPageRef(
            val sourceFile: File,
            val pageIndex: Int,
            override val rotationDeg: Int = 0,
            val password: String = "",
        ) : PageRef()

        data class ImagePageRef(
            val imageFile: File,
            override val rotationDeg: Int = 0,
        ) : PageRef()
    }

    data class PdfInspection(
        val file: File,
        val pageCount: Int,
        val password: String = "",
    )

    fun init(context: Context) {
        if (!PDFBoxResourceLoader.isReady()) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    private fun mem(tmpDir: File): MemoryUsageSetting {
        tmpDir.mkdirs()
        return MemoryUsageSetting.setupTempFileOnly().setTempDir(tmpDir)
    }

    /**
     * Validates a PDF file and returns its page count.
     * Throws [PdfOpenError.Encrypted] when a password is needed or wrong,
     * and [PdfOpenError.Corrupted] when the file is not a valid PDF.
     */
    @Throws(PdfOpenError::class)
    fun inspect(file: File, password: String = "", tmpDir: File): PdfInspection {
        return try {
            PDDocument.load(file, password, mem(tmpDir)).use { doc ->
                val count = doc.numberOfPages
                if (count <= 0) throw PdfOpenError.Corrupted()
                PdfInspection(file = file, pageCount = count, password = password)
            }
        } catch (e: InvalidPasswordException) {
            throw PdfOpenError.Encrypted(e)
        } catch (e: PdfOpenError) {
            throw e
        } catch (t: Throwable) {
            if (isPasswordError(t)) throw PdfOpenError.Encrypted(t)
            throw PdfOpenError.Corrupted(t)
        }
    }

    /**
     * Decrypts a password-protected PDF into [outFile] so Android's [PdfRenderer] can render thumbnails.
     */
    @Throws(PdfOpenError::class, IOException::class)
    fun decryptCopy(input: File, password: String, outFile: File, tmpDir: File) {
        try {
            PDDocument.load(input, password, mem(tmpDir)).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                doc.save(outFile)
            }
        } catch (e: InvalidPasswordException) {
            throw PdfOpenError.Encrypted(e)
        } catch (t: Throwable) {
            if (isPasswordError(t)) throw PdfOpenError.Encrypted(t)
            throw PdfOpenError.Corrupted(t)
        }
    }

    /**
     * Renders a thumbnail for either a PDF page (via platform [PdfRenderer]) or an image file.
     */
    fun renderThumb(ref: PageRef, longPx: Int = 280): Bitmap? {
        return runCatching {
            val raw: Bitmap
            var extraRot = ((ref.rotationDeg % 360) + 360) % 360
            when (ref) {
                is PageRef.PdfPageRef -> {
                    val pfd = ParcelFileDescriptor.open(ref.sourceFile, ParcelFileDescriptor.MODE_READ_ONLY)
                    pfd.use { fd ->
                        PdfRenderer(fd).use { renderer ->
                            renderer.openPage(ref.pageIndex).use { page ->
                                val w = page.width.toFloat()
                                val h = page.height.toFloat()
                                val scale = longPx / max(1f, max(w, h))
                                raw = Bitmap.createBitmap(
                                    max(1, (w * scale).roundToInt()),
                                    max(1, (h * scale).roundToInt()),
                                    Bitmap.Config.ARGB_8888,
                                )
                                raw.eraseColor(Color.WHITE)
                                page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    }
                }
                is PageRef.ImagePageRef -> {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(ref.imageFile.path, o)
                    if (o.outWidth <= 0 || o.outHeight <= 0) return null
                    var sample = 1
                    while (max(o.outWidth, o.outHeight) / (sample * 2) >= longPx) sample *= 2
                    raw = BitmapFactory.decodeFile(
                        ref.imageFile.path,
                        BitmapFactory.Options().apply { inSampleSize = sample },
                    ) ?: return null
                    extraRot = (extraRot + PageImaging.exifRotation(ref.imageFile)) % 360
                }
            }
            if (extraRot == 0) return raw
            val m = Matrix().apply { postRotate(extraRot.toFloat()) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            if (rotated !== raw) raw.recycle()
            rotated
        }.getOrNull()
    }

    /**
     * Writes a new PDF containing [pages] in exact order (supporting merge, split/extract,
     * reorder, rotate, delete, and image insertion).
     */
    @Throws(IOException::class)
    fun buildPdf(
        pages: List<PageRef>,
        out: OutputStream,
        tmpDir: File,
        onPageDone: (Int) -> Unit = {},
    ) {
        if (pages.isEmpty()) throw IOException("No pages selected")
        val loaded = LinkedHashMap<String, PDDocument>()
        val target = PDDocument(mem(tmpDir))
        try {
            val sizes = arrayOfNulls<PDRectangle>(pages.size)
            for (i in pages.indices) {
                val ref = pages[i]
                if (ref is PageRef.PdfPageRef) {
                    val doc = loadCached(loaded, ref.sourceFile, ref.password, tmpDir)
                    if (ref.pageIndex !in 0 until doc.numberOfPages) {
                        throw IOException("Page index out of bounds: ${ref.pageIndex}")
                    }
                    sizes[i] = doc.getPage(ref.pageIndex).mediaBox
                }
            }
            for (i in pages.indices) {
                val ref = pages[i]
                when (ref) {
                    is PageRef.PdfPageRef -> {
                        val srcDoc = loaded[ref.sourceFile.absolutePath]!!
                        val srcPage = srcDoc.getPage(ref.pageIndex)
                        val imported = target.importPage(srcPage)
                        val newRot = ((imported.rotation + ref.rotationDeg) % 360 + 360) % 360
                        imported.rotation = newRot
                    }
                    is PageRef.ImagePageRef -> {
                        val page = addPicturePage(target, ref.imageFile, neighbourSize(sizes, i))
                        val newRot = ((ref.rotationDeg % 360) + 360) % 360
                        page.rotation = newRot
                    }
                }
                onPageDone(i + 1)
            }
            target.save(out)
            out.flush()
        } catch (e: InvalidPasswordException) {
            throw PdfOpenError.Encrypted(e)
        } catch (e: PdfOpenError) {
            throw e
        } catch (e: IOException) {
            if (isPasswordError(e)) throw PdfOpenError.Encrypted(e)
            throw e
        } finally {
            runCatching { target.close() }
            for (d in loaded.values) runCatching { d.close() }
        }
    }

    /** Convenience helper: merge multiple PDF files in order. */
    @Throws(IOException::class)
    fun mergePdfs(files: List<File>, out: OutputStream, tmpDir: File) {
        val refs = mutableListOf<PageRef>()
        for (f in files) {
            val info = inspect(f, tmpDir = tmpDir)
            for (i in 0 until info.pageCount) {
                refs.add(PageRef.PdfPageRef(f, i))
            }
        }
        buildPdf(refs, out, tmpDir)
    }

    /** Convenience helper: extract 0-based [pageIndices] from [file]. */
    @Throws(IOException::class)
    fun extractPages(file: File, pageIndices: List<Int>, out: OutputStream, tmpDir: File) {
        val refs = pageIndices.map { PageRef.PdfPageRef(file, it) }
        buildPdf(refs, out, tmpDir)
    }

    private fun loadCached(
        cache: MutableMap<String, PDDocument>,
        file: File,
        password: String,
        tmpDir: File,
    ): PDDocument {
        val key = file.absolutePath
        cache[key]?.let { return it }
        val doc = try {
            PDDocument.load(file, password, mem(tmpDir))
        } catch (e: InvalidPasswordException) {
            throw PdfOpenError.Encrypted(e)
        } catch (t: Throwable) {
            if (isPasswordError(t)) throw PdfOpenError.Encrypted(t)
            throw PdfOpenError.Corrupted(t)
        }
        doc.isAllSecurityToBeRemoved = true
        cache[key] = doc
        return doc
    }

    private fun neighbourSize(sizes: Array<PDRectangle?>, idx: Int): PDRectangle {
        for (k in idx - 1 downTo 0) sizes[k]?.let { return it }
        for (k in idx + 1 until sizes.size) sizes[k]?.let { return it }
        return PDRectangle(A4_W, A4_H)
    }

    private fun addPicturePage(doc: PDDocument, file: File, like: PDRectangle): PDPage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("Cannot decode image")
        }
        val exif = PageImaging.exifRotation(file)
        val turned = exif == 90 || exif == 270
        val dw = (if (turned) bounds.outHeight else bounds.outWidth).toFloat()
        val dh = (if (turned) bounds.outWidth else bounds.outHeight).toFloat()
        val shortSide = min(like.width, like.height)
        val longSide = max(like.width, like.height)
        val pw = if (dw > dh) longSide else shortSide
        val ph = if (dw > dh) shortSide else longSide
        val scale = min(pw / dw, ph / dh)
        val w = dw * scale
        val h = dh * scale
        val x = (pw - w) / 2f
        val y = (ph - h) / 2f
        val k = min(1f, scale * PDF_DPI / 72f)
        val tw = max(1, (bounds.outWidth * k).roundToInt())
        val th = max(1, (bounds.outHeight * k).roundToInt())
        val img = createImageXObject(doc, file, bounds, tw, th)
        val page = PDPage(PDRectangle(pw, ph))
        doc.addPage(page)
        val m = when (exif) {
            90 -> com.tom_roush.pdfbox.util.Matrix(0f, -h, w, 0f, x, y + h)
            180 -> com.tom_roush.pdfbox.util.Matrix(-w, 0f, 0f, -h, x + w, y + h)
            270 -> com.tom_roush.pdfbox.util.Matrix(0f, h, -w, 0f, x + w, y)
            else -> com.tom_roush.pdfbox.util.Matrix(w, 0f, 0f, h, x, y)
        }
        PDPageContentStream(doc, page).use { cs ->
            cs.drawImage(img, m)
        }
        return page
    }

    private fun createImageXObject(
        doc: PDDocument,
        file: File,
        bounds: BitmapFactory.Options,
        tw: Int,
        th: Int,
    ): PDImageXObject {
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= tw && bounds.outHeight / (sample * 2) >= th) {
            sample *= 2
        }
        var bmp = BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: throw IOException("Cannot decode image")
        if (bmp.width > tw || bmp.height > th) {
            val sc = Bitmap.createScaledBitmap(bmp, tw, th, true)
            if (sc !== bmp) {
                bmp.recycle()
                bmp = sc
            }
        }
        return try {
            if (bounds.outMimeType == "image/png") {
                LosslessFactory.createFromImage(doc, bmp)
            } else {
                JPEGFactory.createFromImage(doc, bmp, JPEG_QUALITY)
            }
        } finally {
            bmp.recycle()
        }
    }

    private fun isPasswordError(t: Throwable): Boolean {
        var cur: Throwable? = t
        while (cur != null) {
            if (cur is InvalidPasswordException) return true
            val msg = cur.message?.lowercase().orEmpty()
            if ("password" in msg || "decrypt" in msg || "encrypted" in msg) return true
            cur = cur.cause
        }
        return false
    }
}
