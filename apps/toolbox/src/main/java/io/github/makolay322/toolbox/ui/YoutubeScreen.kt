package io.github.makolay322.toolbox.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.*
import io.github.makolay322.toolbox.R
import kotlinx.coroutines.*

class YoutubePopup : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action != Intent.ACTION_SEND || intent.type != "text/plain") {
            finish()
            return
        }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val preferences = ThemePreferences(this)
        setContent {
            val appearance by preferences.state.collectAsState()
            KolayTheme(preset = appearance.preset, darkMode = appearance.darkMode) {
                KolayBottomSheet(onDismiss = { finish() }) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.8f).dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.youtube), style = MaterialTheme.typography.titleLarge)
                        YoutubeScreen(text)
                    }
                }
            }
        }
    }
}

@Composable
internal fun YoutubeScreen(shared: String? = null) {
    val context = LocalContext.current
    val colors = KolayThemeTokens.colors
    val language = stringResource(io.github.makolay322.core.ui.R.string.core_ui_language_tag)
    var input by rememberSaveable { mutableStateOf("") }
    var requested by remember { mutableStateOf(shared) }
    var status by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<AnnotatedString?>(null) }
    var error by remember { mutableIntStateOf(0) }
    val configured = remember { context.hasGeminiKey() }
    if (!configured) {
        Text(stringResource(R.string.no_key), color = colors.ink)
        return
    }

    LaunchedEffect(requested, language) {
        val link = requested ?: return@LaunchedEffect
        val id = videoId(link)
        if (id == null) {
            error = R.string.invalid_link
            requested = null
            return@LaunchedEffect
        }
        try {
            status = R.string.fetching
            val key = withContext(Dispatchers.IO) { runCatching { context.geminiKey() }.getOrNull() }
                ?: throw ToolError(R.string.bad_key)
            val captions = withContext(Dispatchers.IO) { transcript(id) }
            status = R.string.summarizing
            result = withContext(Dispatchers.IO) { renderSummary(summarize(captions, language, key)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = errorMessage(e)
        } finally {
            status = 0
            requested = null
        }
    }
    if (shared == null) {
        KolayTextField(input, {
            if (requested == null) {
                input = it
                result = null
                error = 0
            }
        }, stringResource(R.string.link))
        Text(stringResource(R.string.youtube_privacy), color = colors.ink2)
        KolayPrimaryButton(stringResource(R.string.summarize), {
            result = null
            error = 0
            requested = input
        }, enabled = input.isNotBlank() && requested == null)
    }
    if (status != 0) {
        LinearProgressIndicator()
        Text(stringResource(status), color = colors.ink)
    }
    if (error != 0) Text(stringResource(error), color = colors.danger)
    result?.let { summary ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KolayTonalButton(stringResource(R.string.copy), {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText(null, summary.text))
            }, Modifier.weight(1f), icon = KolayIcons.Copy)
            KolayTonalButton(stringResource(R.string.share), {
                val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, summary.text)
                context.startActivity(Intent.createChooser(intent, null))
            }, Modifier.weight(1f), icon = KolayIcons.Share)
        }
        Text(summary, color = colors.ink)
    }
}
