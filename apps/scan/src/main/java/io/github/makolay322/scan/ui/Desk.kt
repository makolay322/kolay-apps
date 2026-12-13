package io.github.makolay322.scan.ui

import android.app.Application
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.scan.R
import io.github.makolay322.scan.desk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class DeskModel(app: Application) : AndroidViewModel(app) {
    private val store = DeskStore(app)
    private val api by lazy { DeskApi() }
    private var session by mutableStateOf<DeskSession?>(null)
    val address get() = session?.server?.toString()?.trimEnd('/')
    var busy by mutableStateOf(false)
        private set
    var open by mutableStateOf(false)
        private set
    var error by mutableStateOf<Int?>(null)
        private set
    var server by mutableStateOf("")
    var text by mutableStateOf<String?>(null)
    var title by mutableStateOf("")

    init {
        runTask { session = withContext(Dispatchers.IO) { store.load() } }
    }

    private fun runTask(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                block()
            } catch (_: Exception) {
                error = R.string.desk_failed
                if (!open) Toast.makeText(getApplication(), R.string.desk_failed, Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }

    fun close() {
        open = false
        text = null
        title = ""
        server = ""
        error = null
    }

    fun settings() {
        if (busy) return
        if (session == null) open = true else runTask {
            withContext(Dispatchers.IO) { store.clear() }
            session = null
        }
    }

    fun preview(name: String, content: String) {
        title = name
        text = content
        server = address ?: ""
        open = true
    }

    fun submit(password: String) = runTask {
        val current = session
        val url = deskAddress(server)
        if (url == null) {
            error = R.string.desk_url_error
            return@runTask
        }
        val result = withContext(Dispatchers.IO) {
            if (current == null) {
                api.login(url, password, store::save)
            } else {
                api.send(current, requireNotNull(text), title)
            }
        }
        error = when (result) {
            DeskResult.OK -> {
                if (current == null) {
                    session = withContext(Dispatchers.IO) { requireNotNull(store.load()) }
                    if (text == null) close()
                } else {
                    close()
                    Toast.makeText(getApplication(), R.string.desk_sent, Toast.LENGTH_SHORT).show()
                }
                null
            }
            DeskResult.EXPIRED, DeskResult.LOCKED -> {
                session = null
                withContext(Dispatchers.IO) { store.clear() }
                R.string.desk_expired
            }
            DeskResult.WRONG_PASSWORD -> R.string.desk_wrong
            DeskResult.BANNED -> R.string.desk_banned
            DeskResult.RATE_LIMIT -> R.string.desk_rate
            DeskResult.FULL -> R.string.desk_full
            DeskResult.INVALID -> R.string.desk_invalid
            DeskResult.FAILED -> R.string.desk_failed
        }
    }
}

@Composable
internal fun DeskDialog(model: DeskModel) {
    if (!model.open) return
    val login = model.address == null
    val k = KolayThemeTokens.colors
    val action = stringResource(if (login) R.string.desk_login else R.string.desk_send)
    var password by remember { mutableStateOf("") }
    val text = model.text.orEmpty()
    val tooLong = text.length > 100_000 || model.title.length > 300
    AlertDialog(
        properties = DialogProperties(
            dismissOnClickOutside = false,
            dismissOnBackPress = !model.busy,
            securePolicy = SecureFlagPolicy.SecureOn,
        ),
        onDismissRequest = model::close,
        containerColor = k.surface,
        titleContentColor = k.ink,
        textContentColor = k.ink2,
        title = { Text(action) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (login) {
                    OutlinedTextField(
                        model.server, { model.server = it }, singleLine = true,
                        label = { Text(stringResource(R.string.desk_server)) },
                        placeholder = { Text("https://ornek.example") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        enabled = !model.busy && model.text == null,
                    )
                    OutlinedTextField(
                        password, { password = it }, singleLine = true,
                        label = { Text(stringResource(R.string.pdf_password_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        enabled = !model.busy,
                    )
                } else {
                    Text(model.address.orEmpty())
                    OutlinedTextField(
                        model.title, { model.title = it }, singleLine = true,
                        label = { Text(stringResource(R.string.desk_title)) },
                        supportingText = { Text("${model.title.length} / 300") },
                        enabled = !model.busy,
                    )
                    OutlinedTextField(
                        text, { model.text = it }, minLines = 4, maxLines = 10,
                        label = { Text(stringResource(R.string.ocr_result_title)) },
                        supportingText = { Text("${text.length} / 100000") },
                        enabled = !model.busy,
                    )
                    if (tooLong) Text(stringResource(R.string.desk_limit), color = k.danger)
                }
                model.error?.let { Text(stringResource(it), color = k.danger) }
                if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                enabled = !model.busy && if (login) password.isNotEmpty() && model.server.isNotBlank()
                    else !tooLong && text.isNotBlank(),
                onClick = {
                    model.submit(password)
                    password = ""
                },
            ) { Text(action) }
        },
        dismissButton = {
            TextButton(enabled = !model.busy, onClick = model::close) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
