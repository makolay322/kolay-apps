package io.github.makolay322.prayer.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API keys, AES-GCM encrypted with a key that never leaves the Android Keystore. The file is excluded from
 * backup and device transfer. A slot is "provider|host", so a key is only ever sent to the host it was saved for.
 */
class SecretStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun has(slot: String) = prefs.contains(slot)

    /** False when the Keystore is unavailable; the key is then not stored at all. */
    fun put(slot: String, value: String): Boolean = runCatching {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(slot, encode(cipher.iv) + ":" + encode(data)).apply()
    }.isSuccess

    fun get(slot: String): String? = runCatching {
        val (iv, data) = prefs.getString(slot, null)?.split(':') ?: return null
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, decode(iv)))
        String(cipher.doFinal(decode(data)), Charsets.UTF_8)
    }.getOrNull()

    fun remove(slot: String) = prefs.edit().remove(slot).apply()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encode(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun decode(s: String) = Base64.decode(s, Base64.NO_WRAP)

    companion object {
        const val NAME = "prayer_secrets"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "kolay_prayer_llm"
        private const val TRANSFORM = "AES/GCM/NoPadding"

        fun slot(settings: PrayerSettings): String? {
            val base = settings.llmBaseUrl ?: return null
            return settings.provider.id + "|" + io.github.makolay322.prayer.domain.UrlPolicy.host(base)
        }
    }
}
