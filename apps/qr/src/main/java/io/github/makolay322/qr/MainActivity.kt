package io.github.makolay322.qr

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.ThemePreferences
import io.github.makolay322.qr.data.HistoryStore
import io.github.makolay322.qr.ui.QrApp
import io.github.makolay322.qr.update.FlavorUpdateBridge

class MainActivity : AppCompatActivity() {

    private lateinit var themePrefs: ThemePreferences
    private lateinit var historyStore: HistoryStore
    private var scanRequestSeq by mutableIntStateOf(0)
    private var currentLanguageTag by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themePrefs = ThemePreferences(this)
        historyStore = HistoryStore(this)
        currentLanguageTag = AppLanguageManager.currentTag()

        if (intent?.action == QrTileService.ACTION_QR_SCAN) {
            scanRequestSeq++
        }

        FlavorUpdateBridge.checkOnLaunch(this)

        setContent {
            val appearance by themePrefs.state.collectAsState()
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
                QrApp(
                    activity = this,
                    appearance = appearance,
                    onSelectPreset = themePrefs::setPreset,
                    onSelectDarkMode = themePrefs::setDarkMode,
                    currentLanguageTag = currentLanguageTag,
                    onSelectLanguage = { tag ->
                        currentLanguageTag = tag
                        AppLanguageManager.setLanguage(tag)
                    },
                    historyStore = historyStore,
                    scanRequestSeq = scanRequestSeq,
                    updateBridge = FlavorUpdateBridge,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == QrTileService.ACTION_QR_SCAN) {
            scanRequestSeq++
        }
    }

    override fun onResume() {
        super.onResume()
        FlavorUpdateBridge.onForegroundChanged(true)
        currentLanguageTag = AppLanguageManager.currentTag()
    }

    override fun onPause() {
        FlavorUpdateBridge.onForegroundChanged(false)
        super.onPause()
    }
}
