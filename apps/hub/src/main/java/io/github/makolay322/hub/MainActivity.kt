package io.github.makolay322.hub

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.ThemePreferences
import io.github.makolay322.core.update.AppUpdater
import io.github.makolay322.hub.ui.HubApp

class MainActivity : AppCompatActivity() {
    private val viewModel: HubViewModel by viewModels()
    private lateinit var themePrefs: ThemePreferences
    private var currentLanguageTag by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themePrefs = ThemePreferences(this)
        currentLanguageTag = AppLanguageManager.currentTag()

        setContent {
            val appearance by themePrefs.state.collectAsState()
            val state by viewModel.state.collectAsState()
            val isDark = when (appearance.darkMode) {
                DarkModeChoice.SYSTEM -> isSystemInDarkTheme()
                DarkModeChoice.LIGHT -> false
                DarkModeChoice.DARK -> true
            }
            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            KolayTheme(preset = appearance.preset, darkMode = appearance.darkMode) {
                HubApp(
                    activity = this,
                    state = state,
                    appearance = appearance,
                    onSelectPreset = themePrefs::setPreset,
                    onSelectDarkMode = themePrefs::setDarkMode,
                    currentLanguageTag = currentLanguageTag,
                    onSelectLanguage = { tag ->
                        currentLanguageTag = tag
                        AppLanguageManager.setLanguage(tag)
                    },
                    onAutoUpdateChange = viewModel::setAutoUpdate,
                    onRefresh = viewModel::refresh,
                    onRequestInstall = viewModel::requestInstall,
                    onConfirmInstall = viewModel::confirmInstall,
                    onDismissConfirm = viewModel::dismissConfirm,
                    onMessageShown = viewModel::consumeMessage,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppUpdater.foreground = true
        viewModel.refreshInstalled()
    }

    override fun onPause() {
        AppUpdater.foreground = false
        super.onPause()
    }
}
