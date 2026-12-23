package io.github.makolay322.haber

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource as label
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.*
import io.github.makolay322.core.update.SelfUpdater

internal val colors @Composable get() = KolayThemeTokens.colors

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
                    }, modifier = Modifier.safeDrawingPadding(),
                    extraAppSection = { Options() })
            }
        }
    }

    @Composable
    private fun Options() {
        val installed = remember { browsers() }
        var selected by remember { mutableStateOf(browser) }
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
        sources.groupBy { it.topic }.forEach { (topic, feeds) ->
            KolaySectionTitle(topic)
            KolayCard {
                feeds.forEach { source ->
                    var enabled by remember { mutableStateOf(preferences.getBoolean(source.url, true)) }
                    KolaySwitchRow(source.name, enabled, {
                        enabled = it
                        preferences.edit().putBoolean(source.url, it).apply()
                    })
                }
            }
        }
    }
}
