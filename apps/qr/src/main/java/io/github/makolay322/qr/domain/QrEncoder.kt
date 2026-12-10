package io.github.makolay322.qr.domain

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.EnumMap

object QrEncoder {
    private const val QUIET_MODULES = 4
    private const val EXPORT_PX = 1080

    fun encode(content: String): BitMatrix {
        val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
            put(EncodeHintType.CHARACTER_SET, "UTF-8")
            put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M)
            put(EncodeHintType.MARGIN, 0)
        }
        return QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
    }

    fun renderPixels(matrix: BitMatrix, scale: Int): Pair<IntArray, Int> {
        val n = matrix.width
        val size = (n + 2 * QUIET_MODULES) * scale
        val pixels = IntArray(size * size) { Color.WHITE }
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (!matrix[x, y]) continue
                for (dy in 0 until scale) {
                    val start = ((y + QUIET_MODULES) * scale + dy) * size + (x + QUIET_MODULES) * scale
                    pixels.fill(Color.BLACK, start, start + scale)
                }
            }
        }
        return pixels to size
    }

    fun renderBitmap(matrix: BitMatrix, targetPx: Int = EXPORT_PX): Bitmap {
        val scale = maxOf(1, targetPx / (matrix.width + 2 * QUIET_MODULES))
        val (pixels, size) = renderPixels(matrix, scale)
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }
}
