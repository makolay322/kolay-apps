package io.github.makolay322.core.ui.settings

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreferences

/** Shared settings for standalone apps. */
abstract class AppSettingsActivity : AppCompatActivity() {
    protected open val languageTags: Set<String>? = null
    protected abstract val version: String
    protected abstract val privacy: String
    protected abstract val licenses: String
    protected open val autoUpdateSupported: Boolean get() = false
    protected open fun isAutoUpdateEnabled(): Boolean = true
    protected open fun setAutoUpdateEnabled(enabled: Boolean) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = ThemePreferences(this)
        setContentView(ComposeView(this).apply {
            setContent {
                var language by remember { mutableStateOf(AppLanguageManager.currentTag()) }
                var autoUpdate by remember { mutableStateOf(if (autoUpdateSupported) isAutoUpdateEnabled() else true) }
                val appearance by preferences.state.collectAsState()
                val isDark = when (appearance.darkMode) {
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
                KolayTheme(appearance.preset, appearance.darkMode) {
                    SettingsScaffold(
                        appearance = appearance,
                        onSelectPreset = preferences::setPreset,
                        onSelectDarkMode = preferences::setDarkMode,
                        languageTags = languageTags,
                        showResolvedLanguage = languageTags != null,
                        currentLanguageTag = language,
                        onSelectLanguage = { tag ->
                            AppLanguageManager.setLanguage(tag)
                            language = AppLanguageManager.currentTag()
                        },
                        versionLabel = version,
                        privacySummary = privacy,
                        licensesText = licenses,
                        autoUpdateEnabled = if (autoUpdateSupported) autoUpdate else null,
                        onToggleAutoUpdate = if (autoUpdateSupported) {
                            { enabled ->
                                autoUpdate = enabled
                                setAutoUpdateEnabled(enabled)
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(KolayThemeTokens.colors.bg)
                            .safeDrawingPadding(),
                    )
                }
            }
        })
    }
}
