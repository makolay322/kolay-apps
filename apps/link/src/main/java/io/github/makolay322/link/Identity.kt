package io.github.makolay322.link

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

/** This phone's key (never leaves Android Keystore) and the pinned TLS context. */
object Identity {
    private const val ALIAS = "link-identity"

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Synchronized
    fun certificate(): X509Certificate {
        (store().getCertificate(ALIAS) as X509Certificate?)?.let { return it }
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
            initialize(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    // TLS stacks hash first and ask the key for a raw signature.
                    .setDigests(
                        KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256,
                        KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512,
                    )
                    .setCertificateSubject(X500Principal("CN=Kolay Link"))
                    .setCertificateNotBefore(Date(0))
                    .setCertificateNotAfter(Date(4_102_444_800_000L))
                    .build()
            )
            generateKeyPair()
        }
        return store().getCertificate(ALIAS) as X509Certificate
    }

    /** [pinned] null accepts any server certificate; only pairing may do that. */
    fun context(pinned: ByteArray?): SSLContext {
        val own = certificate()
        val key = store().getKey(ALIAS, null) as PrivateKey
        val keys = object : X509ExtendedKeyManager() {
            override fun chooseClientAlias(types: Array<String>?, issuers: Array<Principal>?, socket: Socket?) = ALIAS
            override fun chooseEngineClientAlias(types: Array<String>?, issuers: Array<Principal>?, engine: SSLEngine?) = ALIAS
            override fun getClientAliases(type: String?, issuers: Array<Principal>?) = arrayOf(ALIAS)
            override fun getCertificateChain(alias: String?) = arrayOf(own)
            override fun getPrivateKey(alias: String?) = key
            override fun getServerAliases(type: String?, issuers: Array<Principal>?): Array<String>? = null
            override fun chooseServerAlias(type: String?, issuers: Array<Principal>?, socket: Socket?): String? = null
        }
        val trust = object : X509TrustManager {
            override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("no certificate")
                if (pinned != null && !MessageDigest.isEqual(leaf.encoded, pinned)) {
                    throw CertificateException("not the paired computer")
                }
            }

            override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) =
                throw CertificateException("client only")

            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        }
        // A new context per connection: no session resumption that could skip the pin check.
        return SSLContext.getInstance("TLS").apply { init(arrayOf(keys), arrayOf(trust), null) }
    }
}
