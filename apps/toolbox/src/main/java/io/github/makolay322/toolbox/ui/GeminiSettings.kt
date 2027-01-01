package io.github.makolay322.toolbox.ui

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.toolbox.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ALIAS = "toolbox.gemini"
private fun Context.prefs() = getSharedPreferences("gemini", Context.MODE_PRIVATE)
internal fun Context.hasGeminiKey() = prefs().contains("data")

private fun storageKey(create: Boolean): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
    check(create)
    val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
    generator.init(
        KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build(),
    )
    return generator.generateKey()
}

private fun Context.saveKey(value: String) {
    val editor = prefs().edit().clear()
    if (value.isNotEmpty()) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, storageKey(true))
        editor.putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
        editor.putString("data", Base64.encodeToString(cipher.doFinal(value.toByteArray()), Base64.NO_WRAP))
    }
    check(editor.commit())
}

internal fun Context.geminiKey(): String? {
    val prefs = prefs()
    if (!prefs.contains("data")) return null
    fun bytes(name: String) = Base64.decode(prefs.getString(name, null), Base64.NO_WRAP)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, storageKey(false), GCMParameterSpec(128, bytes("iv")))
    return cipher.doFinal(bytes("data")).decodeToString()
}

@Composable
internal fun GeminiSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(context.hasGeminiKey()) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    KolaySectionTitle(stringResource(R.string.api_key))
    KolayCard {
        Text(stringResource(R.string.youtube_privacy))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it.trim() },
            enabled = !busy,
            label = { Text(stringResource(if (saved) R.string.key_saved else R.string.api_key)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (failed) Text(stringResource(R.string.key_error))
        KolayTonalButton(
            stringResource(if (saved && input.isEmpty()) R.string.remove_key else R.string.save),
            onClick = {
                val value = input
                busy = true
                scope.launch {
                    failed = withContext(Dispatchers.IO) { runCatching { context.saveKey(value) }.isFailure }
                    if (!failed) {
                        saved = value.isNotEmpty()
                        input = ""
                    }
                    busy = false
                }
            },
            enabled = !busy && (saved || input.isNotEmpty()),
        )
    }
}
