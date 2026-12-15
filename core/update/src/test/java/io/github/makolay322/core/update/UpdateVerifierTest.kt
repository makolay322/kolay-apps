package io.github.makolay322.core.update

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class UpdateVerifierTest {

    @Test
    fun `ecdsa p256 signature verification accepts valid data and rejects tampering`() {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val kp = kpg.generateKeyPair()

        val payload = "kolay-qr-release-payload".toByteArray(Charsets.UTF_8)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(kp.private)
        signer.update(payload)
        val derSig = signer.sign()

        val pubB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
        assertTrue(UpdateVerifier.verifySignature(payload, derSig, pubB64))

        val tampered = "kolay-qr-tampered-payload".toByteArray(Charsets.UTF_8)
        assertFalse(UpdateVerifier.verifySignature(tampered, derSig, pubB64))
    }

    @Test
    fun `manifest validation accepts valid manifest and rejects bad url or sha or size`() {
        val prefix = "https://github.com/makolay322/kolay-apps/releases/download/"
        val goodSha = "a".repeat(64)
        val validJson = """
            {"versionCode":2,"versionName":"1.0.1","size":4200000,"sha256":"$goodSha","signature":"MEUCIQ==","url":"${prefix}qr-v1.0.1/Kolay-QR.apk"}
        """.trimIndent()
        val mf = UpdateVerifier.parseAndValidateManifest(validJson, prefix)
        assertEquals(2L, mf.versionCode)
        assertEquals("1.0.1", mf.versionName)
        assertTrue(UpdateVerifier.isUpdateNewer(mf.versionCode, 1L))
        assertFalse(UpdateVerifier.isUpdateNewer(1L, 1L))
        assertFalse(UpdateVerifier.isUpdateNewer(1L, 2L))

        val badUrl = validJson.replace(prefix, "https://evil.example/releases/download/")
        assertThrowsSecurity { UpdateVerifier.parseAndValidateManifest(badUrl, prefix) }

        val badSha = validJson.replace(goodSha, "not-hex")
        assertThrowsSecurity { UpdateVerifier.parseAndValidateManifest(badSha, prefix) }

        val badSize = validJson.replace("4200000", "999999999")
        assertThrowsSecurity { UpdateVerifier.parseAndValidateManifest(badSize, prefix) }
    }

    @Test
    fun `sha256 base64 and trusted host checks behave as expected`() {
        val digest = UpdateVerifier.sha256(ByteArrayInputStream("abc".toByteArray()))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", digest)

        assertArrayEquals("kolay-qr".toByteArray(), UpdateVerifier.decodeBase64("a29sYXktcXI="))

        assertTrue(UpdateVerifier.trustedHost("github.com"))
        assertTrue(UpdateVerifier.trustedHost("objects.githubusercontent.com"))
        assertFalse(UpdateVerifier.trustedHost("evil.com"))
        assertFalse(UpdateVerifier.trustedHost("github.com.evil.com"))
        assertFalse(UpdateVerifier.trustedHost(null))
    }

    @Test
    fun `check interval url helpers and pem normalization behave as expected`() {
        val sixHours = UpdateVerifier.DEFAULT_CHECK_INTERVAL_MS
        assertEquals(6L * 60L * 60L * 1000L, sixHours)
        assertTrue(UpdateVerifier.shouldCheckNow(1000L, 0L))
        assertFalse(UpdateVerifier.shouldCheckNow(sixHours, 1L))
        assertTrue(UpdateVerifier.shouldCheckNow(sixHours + 1L, 1L))
        assertTrue(UpdateVerifier.shouldCheckNow(500L, 1000L))

        assertEquals(
            "https://github.com/makolay322/kolay-apps/releases/download/files-latest/manifest.json",
            UpdateVerifier.manifestUrl("makolay322", "kolay-apps", "files"),
        )
        assertEquals(
            "https://github.com/makolay322/kolay-apps/releases/download/files-",
            UpdateVerifier.allowedDownloadPrefix("makolay322", "kolay-apps", "files"),
        )
        val pem = "-----BEGIN PUBLIC KEY-----\nAAAA\nBBBB==\n-----END PUBLIC KEY-----\n"
        assertEquals("AAAABBBB==", UpdateVerifier.normalizePemKey(pem))
    }

    private fun assertThrowsSecurity(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected SecurityException")
        } catch (_: SecurityException) {
            // expected
        }
    }
}
