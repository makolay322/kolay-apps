package io.github.makolay322.haber

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource as label
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.*
import io.github.makolay322.core.update.SelfUpdater

internal val colors @Composable get() = KolayThemeTokens.colors

@Composable
internal fun AppCompatActivity.ApplySystemBars(darkMode: DarkModeChoice) {
    val isDark = when (darkMode) {
        DarkModeChoice.SYSTEM -> isSystemInDarkTheme()
        DarkModeChoice.LIGHT -> false
        DarkModeChoice.DARK -> true
    }
    LaunchedEffect(isDark) {
        val style = if (isDark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

internal fun webIntent(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    .addCategory(Intent.CATEGORY_BROWSABLE)

internal fun Context.browsers() = packageManager.queryIntentActivities(
    webIntent("https://example.org/"), PackageManager.MATCH_ALL or PackageManager.MATCH_DEFAULT_ONLY or PackageManager.GET_RESOLVED_FILTER
).filter { it.filter?.countDataAuthorities() == 0 }.associate {
    it.activityInfo.packageName to it.loadLabel(packageManager).toString()
}

internal val Context.browser get() = preferences.getString("browser", "org.mozilla.firefox")

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val theme = ThemePreferences(this)
        setContent {
            val appearance by theme.state.collectAsState()
            var auto by remember { mutableStateOf(SelfUpdater.isAutoUpdateEnabled(this)) }
            ApplySystemBars(appearance.darkMode)
            KolayTheme(appearance.preset, appearance.darkMode) {
                SettingsScaffold(appearance = appearance, onSelectPreset = theme::setPreset,
                    onSelectDarkMode = theme::setDarkMode, currentLanguageTag = AppLanguageManager.currentTag(),
                    onSelectLanguage = AppLanguageManager::setLanguage,
                    versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    privacySummary = label(R.string.privacy_summary),
                    licensesText = "GPL-3.0 · AndroidX, Compose, Coil, OkHttp (Apache-2.0) · jsoup (MIT)",
                    autoUpdateEnabled = auto, onToggleAutoUpdate = {
                        auto = it
                        SelfUpdater.setAutoUpdateEnabled(this, it)
                    }, modifier = Modifier.fillMaxSize().background(colors.bg).safeDrawingPadding(),
                    extraAppSection = { Options() })
            }
        }
    }

    @Composable
    private fun Options() {
        val installed = remember { browsers() }
        var selected by remember { mutableStateOf(browser) }
        val grouped = remember { sources.groupBy { it.topic } }
        val expandedTopics = remember { mutableStateMapOf<String, Boolean>() }
        val enabledMap = remember {
            mutableStateMapOf<String, Boolean>().apply {
                sources.forEach { put(it.url, preferences.isEnabled(it)) }
            }
        }
        KolaySectionTitle(label(R.string.browser))
        KolayCard {
            if (installed.isEmpty()) Text(label(R.string.no_browser), color = colors.ink2)
            installed.forEach { (id, name) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected == id, role = Role.RadioButton) {
                        selected = id
                        preferences.edit().putString("browser", id).apply()
                    }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected == id, onClick = null)
                    Text(name, Modifier.padding(start = 12.dp))
                }
            }
        }
        KolaySectionTitle(label(R.string.sources))
        Text(
            label(R.string.sources_order_note),
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink2,
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
        )
        grouped.forEach { (topic, feeds) ->
            val expanded = expandedTopics[topic] == true
            val activeCount = feeds.count { enabledMap[it.url] == true }
            KolayCard {
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable { expandedTopics[topic] = !expanded }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        topic,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.ink,
                    )
                    Text(
                        "$activeCount / ${feeds.size}",
                        Modifier.padding(end = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (activeCount > 0) colors.accentInk else colors.ink2,
                    )
                    KolayIcon(
                        KolayIcons.Forward,
                        contentDescription = null,
                        size = 16.dp,
                        tint = colors.ink2,
                        modifier = Modifier.rotate(if (expanded) 90f else 0f),
                    )
                }
                if (expanded) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.line)
                    feeds.forEach { source ->
                        val enabled = enabledMap[source.url] == true
                        KolaySwitchRow(source.name, enabled, { checked ->
                            enabledMap[source.url] = checked
                            preferences.edit().putBoolean(source.url, checked).apply()
                        })
                    }
                }
            }
        }
    }
}
