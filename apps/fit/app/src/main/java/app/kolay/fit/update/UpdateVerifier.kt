package app.kolay.fit.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/** Pure-Kotlin SHA-256 and ECDSA P-256 verification helpers (JVM unit-test compatible). */
object UpdateVerifier {

    fun sha256(file: File): String = FileInputStream(file).use { sha256(it) }

    fun sha256(input: InputStream): String {
        try {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(65536)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        } catch (e: NoSuchAlgorithmException) {
            throw IOException(e)
        }
    }

    fun decodeBase64(s: String?): ByteArray {
        if (s.isNullOrEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream((s.length * 3) / 4)
        var buf = 0
        var bits = 0
        for (ch in s) {
            val valBits = when {
                ch in 'A'..'Z' -> ch - 'A'
                ch in 'a'..'z' -> ch - 'a' + 26
                ch in '0'..'9' -> ch - '0' + 52
                ch == '+' || ch == '-' -> 62
                ch == '/' || ch == '_' -> 63
                ch == '=' || ch <= ' ' -> continue
                else -> throw IllegalArgumentException("Invalid base64 character: $ch")
            }
            buf = (buf shl 6) or valBits
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buf shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    fun verifySignature(data: File, sigDer: ByteArray, pubKeysB64: List<String>): Boolean {
        if (sigDer.isEmpty() || pubKeysB64.isEmpty()) return false
        return pubKeysB64.any { verifySignature(data, sigDer, it) }
    }

    fun verifySignature(data: File, sigDer: ByteArray, pubB64: String): Boolean {
        return try {
            val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decodeBase64(pubB64)))
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(key)
            FileInputStream(data).use { input ->
                val buf = ByteArray(65536)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    sig.update(buf, 0, n)
                }
            }
            sig.verify(sigDer)
        } catch (_: Exception) {
            false
        }
    }

    fun verifySignature(data: ByteArray, sigDer: ByteArray, pubB64: String): Boolean {
        if (sigDer.isEmpty()) return false
        return try {
            val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decodeBase64(pubB64)))
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(key)
            sig.update(data)
            sig.verify(sigDer)
        } catch (_: Exception) {
            false
        }
    }
}
