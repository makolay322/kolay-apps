package io.github.makolay322.scan.desk

import android.annotation.SuppressLint
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class DeskStore(context: Context) {
    private val prefs = context.getSharedPreferences("desk_session", Context.MODE_PRIVATE)
    private val alias = "scan_desk_session"

    // KTX edit discards the commit result. Report storage failures to the caller.
    @SuppressLint("UseKtx")
    private fun editor() = prefs.edit()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }

    fun save(session: DeskSession) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val content = "${session.server}\n${session.cookie}".encodeToByteArray()
        val data = Base64.encodeToString(cipher.iv + cipher.doFinal(content), Base64.NO_WRAP)
        check(editor().putString("session", data).commit())
    }

    fun load(): DeskSession? {
        val data = prefs.getString("session", null) ?: return null
        return runCatching {
            val bytes = Base64.decode(data, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
            val content = cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
            DeskSession(requireNotNull(deskAddress(content.substringBefore('\n'))), content.substringAfter('\n'))
        }.getOrElse {
            clear()
            null
        }
    }

    fun clear() { check(editor().clear().commit()) }
}
