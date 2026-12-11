package io.github.makolay322.prayer.domain

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap

/** Product barcodes (EAN / UPC) from a camera luminance plane, in either orientation. */
class BarcodeDecoder {
    private val reader = MultiFormatReader().apply {
        setHints(
            EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
                put(
                    DecodeHintType.POSSIBLE_FORMATS,
                    listOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E),
                )
                put(DecodeHintType.TRY_HARDER, java.lang.Boolean.TRUE)
            },
        )
    }

    fun decode(y: ByteArray, rowStride: Int, width: Int, height: Int): String? {
        decodeUpright(y, rowStride, width, height)?.let { return it }
        // The sensor image is landscape: a barcode held level in portrait appears turned by 90 degrees.
        val turned = ByteArray(width * height)
        for (row in 0 until height) {
            for (col in 0 until width) {
                turned[col * height + (height - 1 - row)] = y[row * rowStride + col]
            }
        }
        return decodeUpright(turned, height, height, width)
    }

    private fun decodeUpright(y: ByteArray, rowStride: Int, width: Int, height: Int): String? = try {
        // The last row of a camera plane may be shorter than the stride.
        val data = if (y.size >= rowStride * height) y else y.copyOf(rowStride * height)
        val source = PlanarYUVLuminanceSource(data, rowStride, height, 0, 0, width, height, false)
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: ReaderException) {
        null
    } finally {
        reader.reset()
    }
}
