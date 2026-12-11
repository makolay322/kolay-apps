package io.github.makolay322.scan.netscan

import android.annotation.SuppressLint
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

/**
 * Per-scanner Trust-On-First-Use (TOFU) X509TrustManager. Never installed globally.
 * Remembers the SHA-256 fingerprint of the leaf certificate presented on first connect;
 * subsequent connections accept only that exact certificate.
 */
@SuppressLint("CustomX509TrustManager")
class TofuTrustManager(@Volatile var pinned: String? = null) : X509TrustManager {
    @Volatile var seen: String? = null
    @Volatile var mismatch: Boolean = false
    private var sslFactory: SSLSocketFactory? = null

    @Throws(CertificateException::class)
    override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {
        if (chain.isNullOrEmpty()) throw CertificateException("No server certificate")
        val fp = fingerprint(chain[0])
        seen = fp
        val expected = pinned
        if (expected != null && expected != fp) {
            mismatch = true
            throw CertificateException("Certificate fingerprint mismatch")
        }
    }

    @Throws(CertificateException::class)
    override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {
        throw CertificateException("Client auth not supported")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    @Synchronized
    @Throws(GeneralSecurityException::class)
    fun socketFactory(): SSLSocketFactory {
        sslFactory?.let { return it }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf(this), null)
        return ctx.socketFactory.also { sslFactory = it }
    }

    companion object {
        @Throws(CertificateException::class)
        fun fingerprint(cert: X509Certificate): String {
            return try {
                val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
                digest.joinToString("") { "%02x".format(Locale.ROOT, it) }
            } catch (e: Exception) {
                throw CertificateException(e)
            }
        }

        fun pretty(hex: String, bytes: Int = 8): String {
            val sb = StringBuilder()
            val limit = minOf(bytes * 2, hex.length)
            var i = 0
            while (i + 1 < limit) {
                if (sb.isNotEmpty()) sb.append(':')
                sb.append(hex.substring(i, i + 2).uppercase(Locale.ROOT))
                i += 2
            }
            return sb.toString()
        }
    }
}
