package io.github.makolay322.scan.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import io.github.makolay322.scan.imaging.PageFilter
import io.github.makolay322.scan.imaging.PageImaging
import io.github.makolay322.scan.ocr.OcrPage
import io.github.makolay322.scan.pdf.SearchablePdfWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class ExportFormat { PDF, JPEG }

enum class ExportQuality(
    val maxLongSidePx: Int,
    val jpegQuality: Int,
    val approxKbPerPage: Int,
) {
    SMALL(maxLongSidePx = 1400, jpegQuality = 68, approxKbPerPage = 160),
    MEDIUM(maxLongSidePx = 2100, jpegQuality = 82, approxKbPerPage = 380),
    HIGH(maxLongSidePx = 3200, jpegQuality = 92, approxKbPerPage = 850),
}

data class ExportPageInput(
    val sourceFile: File,
    val quad: FloatArray,
    val rotationDeg: Int,
    val filter: PageFilter,
    val ocrPage: OcrPage? = null,
)

object DocumentExporter {

    fun sanitizeFileName(raw: String, fallback: String = "Scan"): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9._\\-\\p{L} ]+"), "_").trim()
        return cleaned.ifEmpty { fallback }.take(80)
    }

    @Throws(IOException::class)
    fun writePdfToStream(
        pages: List<ExportPageInput>,
        quality: ExportQuality,
        out: OutputStream,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ) {
        val writer = SearchablePdfWriter(out)
        pages.forEachIndexed { idx, p ->
            val maxPixels = quality.maxLongSidePx.toLong() * quality.maxLongSidePx.toLong()
            val bmp = PageImaging.render(p.sourceFile, p.quad, p.rotationDeg, p.filter, maxPixels)
            val scaled = scaleLongSide(bmp, quality.maxLongSidePx)
            if (scaled !== bmp) bmp.recycle()
            val jpegBytes = try {
                ByteArrayOutputStream().use { baos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, baos)
                    baos.toByteArray()
                }
            } finally {
                // Keep width/height before recycle
            }
            val w = scaled.width
            val h = scaled.height
            scaled.recycle()
            writer.addPage(jpegBytes, w, h, p.ocrPage)
            onProgress(idx + 1, pages.size)
        }
        writer.finish()
    }

    @Throws(IOException::class)
    fun exportPdfToCache(
        context: Context,
        title: String,
        pages: List<ExportPageInput>,
        quality: ExportQuality,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val name = sanitizeFileName(title) + ".pdf"
        val outFile = File(dir, name)
        FileOutputStream(outFile).use { fos ->
            writePdfToStream(pages, quality, fos, onProgress)
        }
        return outFile
    }

    @Throws(IOException::class)
    fun exportJpegsToCache(
        context: Context,
        title: String,
        pages: List<ExportPageInput>,
        quality: ExportQuality,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): List<File> {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val base = sanitizeFileName(title)
        val outFiles = mutableListOf<File>()
        pages.forEachIndexed { idx, p ->
            val maxPixels = quality.maxLongSidePx.toLong() * quality.maxLongSidePx.toLong()
            val bmp = PageImaging.render(p.sourceFile, p.quad, p.rotationDeg, p.filter, maxPixels)
            val scaled = scaleLongSide(bmp, quality.maxLongSidePx)
            if (scaled !== bmp) bmp.recycle()
            val suffix = if (pages.size > 1) "_${idx + 1}" else ""
            val file = File(dir, "$base$suffix.jpg")
            try {
                FileOutputStream(file).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, fos)
                }
            } finally {
                scaled.recycle()
            }
            outFiles.add(file)
            onProgress(idx + 1, pages.size)
        }
        return outFiles
    }

    /**
     * Saves PDF directly via MediaStore on API 29+ (no storage permission required).
     * Returns null on API 26-28 so caller launches SAF CreateDocument instead.
     */
    @Throws(IOException::class)
    fun savePdfToMediaStoreApi29(
        context: Context,
        title: String,
        pages: List<ExportPageInput>,
        quality: ExportQuality,
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val cr = context.contentResolver
        val fileName = sanitizeFileName(title) + ".pdf"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/Kolay Scan")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        var uri = runCatching {
            cr.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
        }.getOrNull()
        if (uri == null) {
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Kolay Scan")
            uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        }
        val target = uri ?: throw IOException("Could not create MediaStore document")
        try {
            cr.openOutputStream(target, "w")?.use { os ->
                writePdfToStream(pages, quality, os)
            } ?: throw IOException("Could not open MediaStore stream")
            val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            cr.update(target, publish, null, null)
            return target
        } catch (t: Throwable) {
            runCatching { cr.delete(target, null, null) }
            throw t
        }
    }

    /**
     * Saves JPEGs directly to Pictures/Kolay Scan on API 29+ (zero permissions).
     */
    @Throws(IOException::class)
    fun saveJpegsToMediaStoreApi29(
        context: Context,
        title: String,
        pages: List<ExportPageInput>,
        quality: ExportQuality,
    ): List<Uri>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val cr = context.contentResolver
        val base = sanitizeFileName(title)
        val uris = mutableListOf<Uri>()
        pages.forEachIndexed { idx, p ->
            val suffix = if (pages.size > 1) "_${idx + 1}" else ""
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$base$suffix.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Kolay Scan")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not create MediaStore image")
            try {
                val maxPixels = quality.maxLongSidePx.toLong() * quality.maxLongSidePx.toLong()
                val bmp = PageImaging.render(p.sourceFile, p.quad, p.rotationDeg, p.filter, maxPixels)
                val scaled = scaleLongSide(bmp, quality.maxLongSidePx)
                if (scaled !== bmp) bmp.recycle()
                try {
                    cr.openOutputStream(uri, "w")?.use { os ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, os)
                    } ?: throw IOException("Could not open image output stream")
                } finally {
                    scaled.recycle()
                }
                val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                cr.update(uri, publish, null, null)
                uris.add(uri)
            } catch (t: Throwable) {
                runCatching { cr.delete(uri, null, null) }
                throw t
            }
        }
        return uris
    }

    fun buildShareIntent(context: Context, files: List<File>, mimeType: String): Intent {
        val authority = "${context.packageName}.fileprovider"
        val uris = ArrayList<Uri>(files.size)
        for (f in files) {
            uris.add(FileProvider.getUriForFile(context, authority, f))
        }
        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uris[0])
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    private fun scaleLongSide(bmp: Bitmap, maxLong: Int): Bitmap {
        val m = max(bmp.width, bmp.height)
        if (m <= maxLong) return bmp
        val k = maxLong / m.toFloat()
        val w = max(1, (bmp.width * k).roundToInt())
        val h = max(1, (bmp.height * k).roundToInt())
        return Bitmap.createScaledBitmap(bmp, w, h, true)
    }
}
