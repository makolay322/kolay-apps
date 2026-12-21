package io.github.makolay322.haber

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource as label
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.icons.*
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.*
import io.github.makolay322.core.update.SelfUpdater
import kotlinx.coroutines.*

internal val colors @Composable get() = KolayThemeTokens.colors

@Composable
internal fun Skin(appearance: AppearanceSettings, prefs: Preferences, content: @Composable (Int) -> Unit) {
    val revision by prefs.changes.collectAsState()
    KolayTheme(appearance.preset, appearance.darkMode) {
        val k = colors
        val accent = when (prefs.number("accent")) {
            1 -> k.info
            2 -> k.ok
            3 -> if (k.isDark) Color(0xFFDAB4FF) else Color(0xFF75369C)
            else -> k.accentInk
        }
        CompositionLocalProvider(LocalKolayColors provides k.copy(
            line = Color.Transparent, accentInk = accent, accent = accent,
            primarySoft = accent.copy(alpha = .13f), onPrimarySoft = accent
        )) { content(revision) }
    }
}

@Composable
internal fun Action(icon: KolayIconSpec, title: Int, active: Boolean = false, click: () -> Unit) {
    IconButton(onClick = click) {
        KolayIcon(icon, label(title), size = 23.dp, tint = if (active) colors.accentInk else colors.ink)
    }
}

@Composable
internal fun Field(title: Int, text: String, password: Boolean = false, change: (String) -> Unit) {
    TextField(text, change, Modifier.fillMaxWidth(), label = { Text(label(title)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
            autoCorrectEnabled = false),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        shape = MaterialTheme.shapes.medium,
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent, focusedContainerColor = colors.surface2,
            unfocusedContainerColor = colors.surface2, focusedLabelColor = colors.accentInk))
}

@Composable
internal fun Choices(title: Int?, names: List<String>, index: Int, select: (Int) -> Unit) {
    if (title != null) Text(label(title), style = MaterialTheme.typography.labelLarge,
        color = colors.ink2, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        names.forEachIndexed { i, name ->
            val selected = index == i
            Box(Modifier.clip(CircleShape).background(if (selected) colors.primarySoft else colors.surface2)
                .selectable(selected, role = Role.Tab) { select(i) }
                .heightIn(min = 46.dp).padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
                Text(name, color = if (selected) colors.accentInk else colors.ink2,
                    style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun layoutLabels() = listOf(label(R.string.list), label(R.string.cards), label(R.string.magazine))

@Composable
internal fun Confirm(message: Int, action: Int, dismiss: () -> Unit, confirm: () -> Unit) {
    KolayBottomSheet(onDismiss = dismiss) {
        KolaySheetContent(title = label(action), body = label(message), confirmLabel = label(action),
            dismissLabel = label(R.string.cancel), onConfirm = confirm, onDismiss = dismiss, destructive = true)
    }
}

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val theme = ThemePreferences(this)
        val reader = (application as HaberApplication).reader
        setContent {
            val appearance by theme.state.collectAsState()
            var auto by remember { mutableStateOf(SelfUpdater.isAutoUpdateEnabled(this)) }
            Skin(appearance, reader.prefs) { revision ->
                SettingsScaffold(appearance = appearance, onSelectPreset = theme::setPreset,
                    onSelectDarkMode = theme::setDarkMode, currentLanguageTag = AppLanguageManager.currentTag(),
                    onSelectLanguage = AppLanguageManager::setLanguage,
                    versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    privacySummary = label(R.string.privacy_summary),
                    licensesText = "GPL-3.0 · AndroidX, Compose, Coil, OkHttp (Apache-2.0) · jsoup (MIT)",
                    autoUpdateEnabled = auto, onToggleAutoUpdate = {
                        auto = it
                        SelfUpdater.setAutoUpdateEnabled(this, it)
                    }, modifier = Modifier.safeDrawingPadding(),
                    extraAppSection = { Options(reader, revision) })
            }
        }
    }

    @Composable
    private fun Options(reader: Reader, revision: Int) {
        val prefs = reader.prefs
        val connected by reader.connected.collectAsState()
        val scope = rememberCoroutineScope()
        var disconnect by remember { mutableStateOf(false) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            prefs.set("notify", it)
        }
        val spaces = listOf(label(R.string.compact), label(R.string.normal), label(R.string.roomy))
        KolaySectionTitle(label(R.string.layout))
        KolayCard {
            Choices(null, layoutLabels(), prefs.number("layout", 1)) { prefs.set("layout", it) }
            Choices(R.string.font, listOf("Sans", "Serif", "Sora"), prefs.number("font")) { prefs.set("font", it) }
            Choices(R.string.size, listOf("15", "17", "19", "22"), prefs.number("size", 1)) { prefs.set("size", it) }
            Choices(R.string.density, spaces, prefs.number("density", 1)) { prefs.set("density", it) }
            Choices(R.string.accent, listOf(label(R.string.inherit), label(R.string.blue),
                label(R.string.green), label(R.string.purple)), prefs.number("accent")) { prefs.set("accent", it) }
            KolaySwitchRow(label(R.string.thumbnails), prefs.flag("images", true), { prefs.set("images", it) })
        }
        KolaySectionTitle(label(R.string.reading))
        KolayCard {
            Choices(null, listOf(label(R.string.full), label(R.string.brief)), prefs.number("length")) {
                prefs.set("length", it)
            }
            Choices(R.string.spacing, spaces, prefs.number("spacing", 1)) { prefs.set("spacing", it) }
            KolaySwitchRow(label(R.string.auto_read), prefs.flag("auto", true), { prefs.set("auto", it) })
        }
        KolaySectionTitle(label(R.string.filters))
        KolayCard {
            Text(label(R.string.comma), style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
            for ((key, title) in listOf("mute" to R.string.muted, "highlight" to R.string.highlighted)) {
                Spacer(Modifier.height(10.dp))
                Field(title, prefs.text(key)) { prefs.set(key, it) }
            }
        }
        KolaySectionTitle(label(R.string.background))
        KolayCard {
            val hours = listOf(0, 1, 3, 6, 12)
            val interval = remember(revision) { prefs.number("hours", 3) }
            Choices(null, hours.map { if (it == 0) label(R.string.off) else label(R.string.every_hours, it) },
                hours.indexOf(interval)) {
                prefs.set("hours", hours[it])
                reader.schedule()
            }
            if (interval > 0) KolaySwitchRow(label(R.string.notifications), prefs.flag("notify"), {
                if (it && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else prefs.set("notify", it)
            })
        }
        if (connected) TextButton(onClick = { disconnect = true }) {
            Text(label(R.string.disconnect), color = colors.danger)
        }
        if (disconnect) Confirm(R.string.disconnect_hint, R.string.disconnect, { disconnect = false }) {
            disconnect = false
            scope.launch {
                withContext(Dispatchers.IO) { reader.reset() }
                finish()
            }
        }
    }
}
