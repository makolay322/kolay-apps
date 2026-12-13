package io.github.makolay322.core.ui.settings

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreferences

/** Shared settings for standalone apps with no update controls. */
abstract class AppSettingsActivity : AppCompatActivity() {
    protected abstract val version: String
    protected abstract val privacy: String
    protected abstract val licenses: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = ThemePreferences(this)
        setContentView(ComposeView(this).apply {
            setContent {
                val appearance by preferences.state.collectAsState()
                KolayTheme(appearance.preset, appearance.darkMode) {
                    SettingsScaffold(
                        appearance = appearance,
                        onSelectPreset = preferences::setPreset,
                        onSelectDarkMode = preferences::setDarkMode,
                        currentLanguageTag = AppLanguageManager.currentTag(),
                        onSelectLanguage = AppLanguageManager::setLanguage,
                        versionLabel = version,
                        privacySummary = privacy,
                        licensesText = licenses,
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
