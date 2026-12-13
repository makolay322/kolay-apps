package io.github.makolay322.haber

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val preferences = ThemePreferences(this)
        val news = (application as HaberApplication).news
        setContent {
            val appearance by preferences.state.collectAsState()
            KolayTheme(appearance.preset, appearance.darkMode) {
                SettingsScaffold(
                    appearance = appearance,
                    onSelectPreset = preferences::setPreset,
                    onSelectDarkMode = preferences::setDarkMode,
                    currentLanguageTag = AppLanguageManager.currentTag(),
                    onSelectLanguage = AppLanguageManager::setLanguage,
                    versionLabel = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                    privacySummary = stringResource(R.string.privacy_summary),
                    licensesText = "GPL-3.0 · AndroidX, Compose, OkHttp (Apache-2.0) · jsoup (MIT)",
                    modifier = Modifier.safeDrawingPadding(),
                    extraAppSection = { ReaderSettings(news) },
                )
            }
        }
    }

    @Composable
    private fun ReaderSettings(news: News) {
        val options = news.options
        var background by remember { mutableStateOf(options.getBoolean("background", false)) }
        var notifications by remember {
            mutableStateOf(options.getBoolean("notifications", false) &&
                (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED))
        }
        fun notify(enabled: Boolean) {
            notifications = enabled
            options.edit { putBoolean("notifications", enabled) }
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notify(it) }
        KolaySectionTitle(stringResource(R.string.app_name))
        KolaySwitchRow(stringResource(R.string.background), background, {
            background = it
            if (!it) notify(false)
            news.schedule(it)
        })
        if (background) {
            KolaySwitchRow(stringResource(R.string.notifications), notifications, {
                if (it && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else notify(it)
            })
        }
        var configured by remember { mutableStateOf(news.key.configured) }
        var show by remember { mutableStateOf(false) }
        KolayListRow(
            stringResource(R.string.gemini),
            stringResource(if (configured) R.string.remove_key else R.string.add_key),
            leadingIcon = KolayIcons.Key, leadingAccent = configured,
            onClick = { show = true },
        )
        if (show) KeySheet(news.key, configured, { show = false }) {
            configured = news.key.configured
            show = false
        }
    }
}

@Composable
private fun KeySheet(key: GeminiKey, configured: Boolean, dismiss: () -> Unit, done: () -> Unit) {
    var value by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    KolayBottomSheet(onDismiss = { if (!busy) dismiss() }) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.privacy_summary))
            if (!configured) {
                OutlinedTextField(
                    value, { value = it.trim().take(512) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.api_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                )
            }
            if (failed) Text(stringResource(R.string.key_error), color = KolayThemeTokens.colors.danger)
            KolayPrimaryButton(
                stringResource(if (configured) R.string.remove_key else R.string.enable),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { key.save(if (configured) null else value) }
                            value = ""
                            done()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && (configured || value.isNotBlank()),
            )
            KolayTonalButton(stringResource(R.string.close), dismiss, enabled = !busy)
        }
    }
}
