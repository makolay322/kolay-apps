package io.github.makolay322.qr

import io.github.makolay322.qr.domain.QrDecoder
import io.github.makolay322.qr.domain.QrEncoder
import io.github.makolay322.qr.domain.QrPayload
import org.junit.Assert.assertEquals
import org.junit.Test

class QrDecoderEncoderTest {

    @Test
    fun `encodes and decodes utf8 text and wifi payloads including inverted image`() {
        val samples = listOf(
            "https://example.org/kolay-qr",
            "Türkçe şğıöüç — مرحبا",
            QrPayload.wifi("Home_WiFi", "s3cr3t;pass", QrPayload.WifiSecurity.WPA, false),
        )
        val decoder = QrDecoder()
        for (sample in samples) {
            val matrix = QrEncoder.encode(sample)
            val (pixels, size) = QrEncoder.renderPixels(matrix, scale = 4)
            assertEquals(sample, decoder.decodeArgb(pixels, size, size))

            // Inverted light-on-dark QR
            val inverted = IntArray(pixels.size) { i ->
                val rgb = pixels[i] and 0x00FFFFFF
                0xFF000000.toInt() or (0x00FFFFFF - rgb)
            }
            assertEquals(sample, decoder.decodeArgb(inverted, size, size))
        }
    }
}
