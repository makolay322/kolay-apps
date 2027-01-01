package io.github.makolay322.qr

import io.github.makolay322.qr.domain.QrEncoder
import io.github.makolay322.qr.domain.QrPayload
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Test

class QrDecoderEncoderTest {

    @Test
    fun `encodes and decodes utf8 text and wifi payloads`() {
        val samples = listOf(
            "https://example.org/kolay-qr",
            "Türkçe şğıöüç — مرحبا",
            QrPayload.wifi("Home_WiFi", "s3cr3t;pass", QrPayload.WifiSecurity.WPA, false),
        )
        for (sample in samples) {
            val matrix = QrEncoder.encode(sample)
            val (pixels, size) = QrEncoder.renderPixels(matrix, scale = 4)
            assertEquals(sample, decode(pixels, size))
        }
    }

    private fun decode(pixels: IntArray, size: Int): String =
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(size, size, pixels)))).text
}
