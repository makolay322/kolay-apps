package io.github.makolay322.haber

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import io.github.makolay322.core.update.SelfUpdater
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
            var autoUpdate by remember { mutableStateOf(SelfUpdater.isAutoUpdateEnabled(this@SettingsActivity)) }
            KolayTheme(appearance.preset, appearance.darkMode) {
                SettingsScaffold(
                    appearance = appearance,
                    onSelectPreset = preferences::setPreset,
                    onSelectDarkMode = preferences::setDarkMode,
                    currentLanguageTag = AppLanguageManager.currentTag(),
                    onSelectLanguage = AppLanguageManager::setLanguage,
                    versionLabel = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                    privacySummary = stringResource(R.string.privacy_summary),
                    licensesText = "GPL-3.0 · AndroidX, Compose, Coil, OkHttp (Apache-2.0) · jsoup (MIT)",
                    autoUpdateEnabled = autoUpdate,
                    onToggleAutoUpdate = { enabled ->
                        autoUpdate = enabled
                        SelfUpdater.setAutoUpdateEnabled(this@SettingsActivity, enabled)
                    },
                    modifier = Modifier.safeDrawingPadding(),
                    extraAppSection = { ReaderSettings(news) },
                )
            }
        }
    }

    @Composable
    private fun ReaderSettings(news: News) {
        val context = LocalContext.current
        val options = news.options
        var background by remember { mutableStateOf(options.getBoolean("background", false)) }
        var intervalHours by remember { mutableIntStateOf(news.refreshHours) }
        var notifications by remember {
            mutableStateOf(options.getBoolean("notifications", false) &&
                (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED))
        }
        fun notify(enabled: Boolean) {
            notifications = enabled
            options.edit { putBoolean("notifications", enabled) }
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notify(granted)
            if (!granted) {
                Toast.makeText(context, R.string.notifications_denied, Toast.LENGTH_SHORT).show()
            }
        }
        val images by news.images.collectAsState()
        val saver by news.dataSaver.collectAsState()
        val k = KolayThemeTokens.colors

        KolaySectionTitle(stringResource(R.string.settings_reading))
        SettingsCard {
            Option(R.string.thumbnails, images, R.string.thumbnails_hint) { news.imageOptions(it, saver) }
            if (images) {
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = k.line)
                Option(R.string.data_saver, saver, R.string.cache_only) { news.imageOptions(images, it) }
            }
        }

        KolaySectionTitle(stringResource(R.string.settings_refresh))
        SettingsCard {
            Option(R.string.background, background, R.string.background_hint) {
                background = it
                if (!it) notify(false)
                news.schedule(it, intervalHours)
            }
            if (background) {
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = k.line)
                IntervalPicker(intervalHours) { hours ->
                    intervalHours = hours
                    news.schedule(true, hours)
                }
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = k.line)
                Option(R.string.notifications, notifications, R.string.notifications_hint) {
                    if (it && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else notify(it)
                }
            }
        }

        KolaySectionTitle(stringResource(R.string.settings_summary))
        var configured by remember { mutableStateOf(news.key.configured) }
        var show by remember { mutableStateOf(false) }
        KolayListRow(
            stringResource(R.string.gemini),
            stringResource(if (configured) R.string.gemini_on else R.string.add_key),
            leadingIcon = KolayIcons.Key, leadingAccent = configured,
            onClick = { show = true },
        )
        if (show) KeySheet(news.key, configured, { show = false }) { enabled ->
            configured = news.key.configured
            show = false
            Toast.makeText(
                context,
                if (enabled) R.string.gemini_enabled_toast else R.string.gemini_disabled_toast,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val k = KolayThemeTokens.colors
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(k.surface)
            .border(1.dp, k.line, shape),
        content = content,
    )
}

@Composable
private fun IntervalPicker(selected: Int, onSelect: (Int) -> Unit) {
    val k = KolayThemeTokens.colors
    val choices = listOf(1, 3, 6, 12)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.refresh_interval),
            style = MaterialTheme.typography.bodyMedium,
            color = k.ink2,
        )
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            choices.forEach { hours ->
                val isSelected = selected == hours
                val shape = MaterialTheme.shapes.medium
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(shape)
                        .background(if (isSelected) k.primarySoft else k.surface2)
                        .border(1.dp, if (isSelected) k.primary else k.line, shape)
                        .selectable(isSelected, role = Role.RadioButton) { onSelect(hours) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.every_hours, hours),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isSelected) k.onPrimarySoft else k.ink,
                    )
                }
            }
        }
    }
}

@Composable
private fun Option(label: Int, checked: Boolean, hint: Int? = null, toggle: (Boolean) -> Unit) {
    val k = KolayThemeTokens.colors
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = toggle)
            .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = k.ink)
            if (hint != null) Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = k.ink3)
        }
        CompactSwitch(checked)
    }
}

@Composable
private fun KeySheet(key: GeminiKey, configured: Boolean, dismiss: () -> Unit, done: (Boolean) -> Unit) {
    val k = KolayThemeTokens.colors
    var value by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    KolayBottomSheet(onDismiss = { if (!busy) dismiss() }) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.gemini), style = MaterialTheme.typography.titleLarge, color = k.ink)
            Text(
                stringResource(if (configured) R.string.gemini_active_note else R.string.gemini_explain),
                color = k.ink,
            )
            Text(stringResource(R.string.privacy_summary), style = MaterialTheme.typography.bodySmall, color = k.ink3)
            if (!configured) {
                OutlinedTextField(
                    value, { value = it.trim().take(512) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.api_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                )
            }
            if (failed) Text(stringResource(R.string.key_error), color = k.danger)
            KolayPrimaryButton(
                stringResource(if (configured) R.string.remove_key else R.string.enable),
                onClick = {
                    busy = true
                    failed = false
                    scope.launch {
                        try {
                            val enabling = !configured
                            withContext(Dispatchers.IO) { key.save(if (configured) null else value) }
                            value = ""
                            done(enabling)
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
