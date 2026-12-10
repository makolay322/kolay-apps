package io.github.makolay322.qr.domain

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.EnumMap

/**
 * Thin ZXing QR decoder for CameraX luminance frames and gallery bitmaps.
 * Tries inverted luminance on every third camera miss (light-on-dark QR codes),
 * and tries both normal and inverted + TRY_HARDER on static gallery images.
 */
class QrDecoder {
    private val reader = QRCodeReader()
    private val cameraHints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
        put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
    }
    private val galleryHints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
        put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
        put(DecodeHintType.TRY_HARDER, java.lang.Boolean.TRUE)
    }
    private var misses = 0

    fun decodeYuv(y: ByteArray, rowStride: Int, width: Int, height: Int): String? {
        val src = PlanarYUVLuminanceSource(y, rowStride, height, 0, 0, width, height, false)
        var res = tryDecode(src, cameraHints)
        if (res == null && ++misses % 3 == 0) {
            res = tryDecode(src.invert(), cameraHints)
        }
        return res
    }

    fun decodeArgb(pixels: IntArray, width: Int, height: Int): String? {
        val src = RGBLuminanceSource(width, height, pixels)
        return tryDecode(src, galleryHints) ?: tryDecode(src.invert(), galleryHints)
    }

    fun decodeBitmap(bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return decodeArgb(pixels, w, h)
    }

    private fun tryDecode(src: LuminanceSource, hints: Map<DecodeHintType, Any>): String? {
        return try {
            reader.decode(BinaryBitmap(HybridBinarizer(src)), hints).text
        } catch (_: ReaderException) {
            null
        } finally {
            reader.reset()
        }
    }
}
