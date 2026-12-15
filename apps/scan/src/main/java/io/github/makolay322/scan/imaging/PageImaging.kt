package io.github.makolay322.scan.imaging

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class PageFilter(val key: String) {
    ORIGINAL("original"),
    AUTO("auto"),
    GRAY("gray"),
    BW("bw"),
    SHADOW("shadow");

    companion object {
        fun fromKey(key: String?): PageFilter = entries.firstOrNull { it.key == key } ?: ORIGINAL
    }
}

/**
 * Page image pipeline (API 26+): EXIF-upright memory-capped decode -> perspective warp ->
 * clockwise rotation -> banded in-place filters -> ID card A4 composition.
 */
object PageImaging {
    const val FULL_PIXELS = 12_000_000L
    const val PREVIEW_PIXELS = 1_500_000L
    const val THUMB_PIXELS = 120_000L
    private const val BAND = 64

    @Throws(IOException::class)
    fun decode(file: File, maxPixels: Long): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val px = info.size.width.toLong() * info.size.height.toLong()
                var sample = 1
                while (px / (sample.toLong() * sample.toLong()) > maxPixels) sample++
                if (sample > 1) decoder.setTargetSampleSize(sample)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("Cannot decode image bounds")
        }
        val px = bounds.outWidth.toLong() * bounds.outHeight.toLong()
        var sample = 1
        while (px / (sample.toLong() * sample.toLong() * 4L) > maxPixels) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.path, opts) ?: throw IOException("Cannot decode image")
        val rot = exifRotation(file)
        if (rot == 0) return raw
        val turned = rotate(raw, rot)
        if (turned !== raw) raw.recycle()
        return turned
    }

    fun exifRotation(file: File): Int {
        return try {
            when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90
                ExifInterface.ORIENTATION_ROTATE_180, ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180
                ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270
                else -> 0
            }
        } catch (_: Throwable) {
            0
        }
    }

    private fun dist(q: FloatArray, a: Int, b: Int): Float =
        hypot(q[b] - q[a], q[b + 1] - q[a + 1])

    fun warp(src: Bitmap, quadN: FloatArray, maxPixels: Long): Bitmap {
        val sw = src.width
        val sh = src.height
        val q = FloatArray(8)
        for (i in 0 until 8 step 2) {
            q[i] = quadN[i] * sw
            q[i + 1] = quadN[i + 1] * sh
        }
        val ow = max(16f, max(dist(q, 0, 2), dist(q, 6, 4)))
        val oh = max(16f, max(dist(q, 0, 6), dist(q, 2, 4)))
        val k = min(1.0, sqrt(maxPixels / (ow.toDouble() * oh.toDouble())))
        val w = max(16, (ow * k).roundToInt())
        val h = max(16, (oh * k).roundToInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val m = Matrix()
        val dst = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
        if (!m.setPolyToPoly(q, 0, dst, 0, 4)) {
            m.setScale(w / sw.toFloat(), h / sh.toFloat())
        }
        val cv = Canvas(out)
        cv.drawColor(Color.WHITE)
        cv.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    fun rotate(b: Bitmap, degInput: Int): Bitmap {
        val deg = ((degInput % 360) + 360) % 360
        if (deg == 0) return b
        val w = b.width
        val h = b.height
        val swap = deg != 180
        val r = Bitmap.createBitmap(if (swap) h else w, if (swap) w else h, Bitmap.Config.ARGB_8888)
        val m = Matrix()
        m.postRotate(deg.toFloat())
        when (deg) {
            90 -> m.postTranslate(h.toFloat(), 0f)
            180 -> m.postTranslate(w.toFloat(), h.toFloat())
            else -> m.postTranslate(0f, w.toFloat())
        }
        Canvas(r).drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return r
    }

    @Throws(IOException::class)
    fun render(src: File, quad: FloatArray, rotation: Int, filter: PageFilter, maxPixels: Long): Bitmap {
        return try {
            renderOnce(src, quad, rotation, filter, maxPixels)
        } catch (_: OutOfMemoryError) {
            renderOnce(src, quad, rotation, filter, maxPixels / 4L)
        }
    }

    internal fun quadAreaFraction(quadN: FloatArray): Float {
        if (quadN.size != 8) return 1f
        var area2 = 0f
        for (i in 0 until 4) {
            val a = i * 2
            val b = ((i + 1) % 4) * 2
            area2 += quadN[a] * quadN[b + 1] - quadN[b] * quadN[a + 1]
        }
        return (abs(area2) * 0.5f).coerceIn(0.15f, 1f)
    }

    @Throws(IOException::class)
    private fun renderOnce(src: File, quad: FloatArray, rotation: Int, filter: PageFilter, maxPixels: Long): Bitmap {
        // Account for quad crop fraction so decode() does not prematurely downsample the document region.
        val areaFrac = quadAreaFraction(quad)
        val decodePixels = min(FULL_PIXELS, (maxPixels.toDouble() / areaFrac.toDouble()).toLong())
        val decoded = decode(src, decodePixels)
        val warped = try {
            warp(decoded, quad, maxPixels)
        } finally {
            decoded.recycle()
        }
        val rotated = try {
            rotate(warped, rotation)
        } catch (oom: OutOfMemoryError) {
            warped.recycle()
            throw oom
        }
        if (rotated !== warped) warped.recycle()
        try {
            applyFilter(rotated, filter)
        } catch (oom: OutOfMemoryError) {
            rotated.recycle()
            throw oom
        }
        return rotated
    }

    /**
     * Composes front and back ID card scans onto a single portrait A4 page (1654 x 2339 px ~ 200 DPI)
     * with clean margins and balanced vertical spacing.
     */
    fun composeIdCardA4(front: Bitmap, back: Bitmap, pageWidth: Int = 1654, pageHeight: Int = 2339): Bitmap {
        val out = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.drawColor(Color.WHITE)

        val marginX = pageWidth * 0.14f
        val maxCardW = pageWidth - 2f * marginX
        val maxCardH = pageHeight * 0.34f
        val gap = pageHeight * 0.06f

        val frontFit = fitSize(front.width.toFloat(), front.height.toFloat(), maxCardW, maxCardH)
        val backFit = fitSize(back.width.toFloat(), back.height.toFloat(), maxCardW, maxCardH)
        val totalH = frontFit.second + gap + backFit.second
        val startY = (pageHeight - totalH) / 2f

        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val frontRect = RectF(
            (pageWidth - frontFit.first) / 2f,
            startY,
            (pageWidth + frontFit.first) / 2f,
            startY + frontFit.second,
        )
        val backRect = RectF(
            (pageWidth - backFit.first) / 2f,
            startY + frontFit.second + gap,
            (pageWidth + backFit.first) / 2f,
            startY + frontFit.second + gap + backFit.second,
        )
        cv.drawBitmap(front, null, frontRect, paint)
        cv.drawBitmap(back, null, backRect, paint)
        return out
    }

    private fun fitSize(srcW: Float, srcH: Float, maxW: Float, maxH: Float): Pair<Float, Float> {
        val s = min(maxW / max(1f, srcW), maxH / max(1f, srcH))
        return (srcW * s) to (srcH * s)
    }

    fun applyFilter(b: Bitmap, filter: PageFilter) {
        when (filter) {
            PageFilter.ORIGINAL -> Unit
            PageFilter.AUTO -> filterAuto(b)
            PageFilter.GRAY -> filterGray(b)
            PageFilter.BW -> filterBw(b)
            PageFilter.SHADOW -> filterShadow(b)
        }
    }

    private fun luma(c: Int): Int =
        (((c ushr 16) and 0xFF) * 77 + ((c ushr 8) and 0xFF) * 150 + (c and 0xFF) * 29) ushr 8

    private fun pct(hist: IntArray, total: Long, p: Double): Int {
        val target = (total * p).toLong()
        var run = 0L
        for (v in 0 until 256) {
            run += hist[v]
            if (run > target) return v
        }
        return 255
    }

    private fun stretch(lo: Int, hi: Int): IntArray {
        val lut = IntArray(256)
        if (hi - lo < 32) {
            for (v in 0 until 256) lut[v] = v
            return lut
        }
        for (v in 0 until 256) {
            lut[v] = ((v - lo) * 255 / (hi - lo)).coerceIn(0, 255)
        }
        return lut
    }

    private fun filterAuto(b: Bitmap) {
        val w = b.width
        val h = b.height
        val hr = IntArray(256)
        val hg = IntArray(256)
        val hb = IntArray(256)
        val step = max(1, sqrt((w.toDouble() * h.toDouble()) / 250_000.0).toInt())
        val row = IntArray(w)
        var n = 0L
        var y = 0
        while (y < h) {
            b.getPixels(row, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w) {
                val c = row[x]
                hr[(c ushr 16) and 0xFF]++
                hg[(c ushr 8) and 0xFF]++
                hb[c and 0xFF]++
                n++
                x += step
            }
            y += step
        }
        val lr = stretch(pct(hr, n, 0.01), pct(hr, n, 0.985))
        val lg = stretch(pct(hg, n, 0.01), pct(hg, n, 0.985))
        val lb = stretch(pct(hb, n, 0.01), pct(hb, n, 0.985))
        val px = IntArray(w * BAND)
        y = 0
        while (y < h) {
            val rows = min(BAND, h - y)
            b.getPixels(px, 0, w, 0, y, w, rows)
            val end = w * rows
            for (i in 0 until end) {
                val c = px[i]
                px[i] = (0xFF shl 24) or
                    (lr[(c ushr 16) and 0xFF] shl 16) or
                    (lg[(c ushr 8) and 0xFF] shl 8) or
                    lb[c and 0xFF]
            }
            b.setPixels(px, 0, w, 0, y, w, rows)
            y += BAND
        }
    }

    private fun filterGray(b: Bitmap) {
        val w = b.width
        val h = b.height
        val hist = IntArray(256)
        val step = max(1, sqrt((w.toDouble() * h.toDouble()) / 250_000.0).toInt())
        val row = IntArray(w)
        var n = 0L
        var y = 0
        while (y < h) {
            b.getPixels(row, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w) {
                hist[luma(row[x])]++
                n++
                x += step
            }
            y += step
        }
        val lut = stretch(pct(hist, n, 0.01), pct(hist, n, 0.99))
        val px = IntArray(w * BAND)
        y = 0
        while (y < h) {
            val rows = min(BAND, h - y)
            b.getPixels(px, 0, w, 0, y, w, rows)
            val end = w * rows
            for (i in 0 until end) {
                val v = lut[luma(px[i])]
                px[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
            b.setPixels(px, 0, w, 0, y, w, rows)
            y += BAND
        }
    }

    private fun smallChannel(b: Bitmap, f: Int, channel: Int, dims: IntArray): IntArray {
        val w = b.width
        val h = b.height
        val sw = (w + f - 1) / f
        val sh = (h + f - 1) / f
        dims[0] = sw
        dims[1] = sh
        val sum = IntArray(sw * sh)
        val cnt = IntArray(sw * sh)
        val px = IntArray(w * BAND)
        var y = 0
        while (y < h) {
            val rows = min(BAND, h - y)
            b.getPixels(px, 0, w, 0, y, w, rows)
            for (r in 0 until rows) {
                val so = ((y + r) / f) * sw
                val po = r * w
                for (x in 0 until w) {
                    val c = px[po + x]
                    val v = if (channel == 0) luma(c) else (c ushr (8 * (3 - channel))) and 0xFF
                    val k = so + x / f
                    sum[k] += v
                    cnt[k]++
                }
            }
            y += BAND
        }
        for (i in sum.indices) sum[i] = if (cnt[i] == 0) 255 else sum[i] / cnt[i]
        return sum
    }

    private fun boxMean(a: IntArray, w: Int, h: Int, r: Int): IntArray {
        val ii = IntArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var rs = 0
            for (x in 0 until w) {
                rs += a[y * w + x]
                ii[(y + 1) * (w + 1) + x + 1] = ii[y * (w + 1) + x + 1] + rs
            }
        }
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - r)
            val y1 = min(h, y + r + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - r)
                val x1 = min(w, x + r + 1)
                val s = ii[y1 * (w + 1) + x1] - ii[y0 * (w + 1) + x1] - ii[y1 * (w + 1) + x0] + ii[y0 * (w + 1) + x0]
                out[y * w + x] = s / ((y1 - y0) * (x1 - x0))
            }
        }
        return out
    }

    private fun dilate(a: IntArray, w: Int, h: Int, r: Int): IntArray {
        val t = IntArray(w * h)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var m = 0
                val end = min(w - 1, x + r)
                for (k in max(0, x - r)..end) m = max(m, a[y * w + k])
                t[y * w + x] = m
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var m = 0
                val end = min(h - 1, y + r)
                for (k in max(0, y - r)..end) m = max(m, t[k * w + x])
                out[y * w + x] = m
            }
        }
        return out
    }

    private class UpSampler(w: Int, private val f: Int, private val sw: Int, private val sh: Int) {
        private val x0 = IntArray(w)
        private val x1 = IntArray(w)
        private val wx = IntArray(w)
        private var ry0 = 0
        private var ry1 = 0
        private var wy = 0

        init {
            for (x in 0 until w) {
                val s = (x + 0.5f) / f - 0.5f
                val i = floor(s).toInt()
                wx[x] = ((s - i) * 256f).roundToInt()
                x0[x] = i.coerceIn(0, sw - 1)
                x1[x] = (i + 1).coerceIn(0, sw - 1)
            }
        }

        fun row(y: Int) {
            val s = (y + 0.5f) / f - 0.5f
            val i = floor(s).toInt()
            wy = ((s - i) * 256f).roundToInt()
            ry0 = i.coerceIn(0, sh - 1) * sw
            ry1 = (i + 1).coerceIn(0, sh - 1) * sw
        }

        fun at(m: IntArray, x: Int): Int {
            val a = m[ry0 + x0[x]]
            val b = m[ry0 + x1[x]]
            val c = m[ry1 + x0[x]]
            val d = m[ry1 + x1[x]]
            val top = a * 256 + (b - a) * wx[x]
            val bot = c * 256 + (d - c) * wx[x]
            return (top * 256 + (bot - top) * wy) shr 16
        }
    }

    private fun downFactor(b: Bitmap, target: Int): Int =
        max(1, max(b.width, b.height) / target)

    private fun filterBw(b: Bitmap) {
        val w = b.width
        val h = b.height
        val f = downFactor(b, 640)
        val dims = IntArray(2)
        val sm = smallChannel(b, f, 0, dims)
        val sw = dims[0]
        val sh = dims[1]
        val mean = boxMean(sm, sw, sh, max(2, max(sw, sh) / 24))
        val up = UpSampler(w, f, sw, sh)
        val px = IntArray(w * BAND)
        var y = 0
        while (y < h) {
            val rows = min(BAND, h - y)
            b.getPixels(px, 0, w, 0, y, w, rows)
            for (r in 0 until rows) {
                up.row(y + r)
                val o = r * w
                for (x in 0 until w) {
                    val l = luma(px[o + x])
                    val t = up.at(mean, x) * 85 / 100
                    val v = ((l - t + 8) * 16).coerceIn(0, 255)
                    px[o + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                }
            }
            b.setPixels(px, 0, w, 0, y, w, rows)
            y += BAND
        }
    }

    private fun filterShadow(b: Bitmap) {
        val w = b.width
        val h = b.height
        val f = downFactor(b, 400)
        val dims = IntArray(2)
        val bg = Array(3) { ch ->
            val sm = smallChannel(b, f, ch + 1, dims)
            boxMean(dilate(sm, dims[0], dims[1], 3), dims[0], dims[1], 5)
        }
        val up = UpSampler(w, f, dims[0], dims[1])
        val px = IntArray(w * BAND)
        var y = 0
        while (y < h) {
            val rows = min(BAND, h - y)
            b.getPixels(px, 0, w, 0, y, w, rows)
            for (r in 0 until rows) {
                up.row(y + r)
                val o = r * w
                for (x in 0 until w) {
                    val c = px[o + x]
                    var out = 0xFF shl 24
                    for (ch in 0 until 3) {
                        val sh = 8 * (2 - ch)
                        val v = (c ushr sh) and 0xFF
                        val base = max(24, up.at(bg[ch], x))
                        val n = min(255, v * 255 / base)
                        out = out or (n shl sh)
                    }
                    px[o + x] = out
                }
            }
            b.setPixels(px, 0, w, 0, y, w, rows)
            y += BAND
        }
    }
}
