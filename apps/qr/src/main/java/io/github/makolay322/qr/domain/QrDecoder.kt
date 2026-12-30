package io.github.makolay322.qr.domain

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import zxingcpp.BarcodeReader

/**
 * QR decoder for CameraX frames and gallery bitmaps, backed by zxing-cpp.
 * The Java ZXing port misses some large (long text) symbol versions even on clean images.
 */
class QrDecoder {
    private val reader = BarcodeReader(
        BarcodeReader.Options(
            formats = setOf(BarcodeReader.Format.QR_CODE),
            tryHarder = true,
            tryRotate = true,
            tryInvert = true,
            tryDownscale = true,
            textMode = BarcodeReader.TextMode.PLAIN,
        ),
    )

    fun decodeFrame(image: ImageProxy): String? = reader.read(image).firstOrNull()?.text

    fun decodeBitmap(bitmap: Bitmap): String? = reader.read(bitmap).firstOrNull()?.text
}
