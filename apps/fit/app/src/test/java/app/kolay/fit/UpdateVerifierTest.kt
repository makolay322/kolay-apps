package app.kolay.fit

import app.kolay.fit.update.AppUpdater
import app.kolay.fit.update.UpdateVerifier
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

        val payload = "kolay-fit-release-payload".toByteArray(Charsets.UTF_8)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(kp.private)
        signer.update(payload)
        val derSig = signer.sign()

        val pubB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
        assertTrue(UpdateVerifier.verifySignature(payload, derSig, pubB64))

        val tampered = "kolay-fit-tampered-payload".toByteArray(Charsets.UTF_8)
        assertFalse(UpdateVerifier.verifySignature(tampered, derSig, pubB64))
    }

    @Test
    fun `sha256 and base64 decode produce expected digests and bytes`() {
        val digest = UpdateVerifier.sha256(ByteArrayInputStream("abc".toByteArray()))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", digest)

        val decoded = UpdateVerifier.decodeBase64("a29sYXktZml0")
        assertArrayEquals("kolay-fit".toByteArray(), decoded)
    }

    @Test
    fun `trusted host check allows only github and rejects others`() {
        assertTrue(AppUpdater.trustedHost("github.com"))
        assertTrue(AppUpdater.trustedHost("objects.githubusercontent.com"))
        assertFalse(AppUpdater.trustedHost("evil.com"))
        assertFalse(AppUpdater.trustedHost("github.com.evil.com"))
    }
}
