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
import io.github.makolay322.core.update.SelfUpdateConfig
import io.github.makolay322.core.update.SelfUpdater
import io.github.makolay322.qr.data.HistoryStore
import io.github.makolay322.qr.ui.QrApp

class MainActivity : AppCompatActivity() {

    private lateinit var themePrefs: ThemePreferences
    private lateinit var historyStore: HistoryStore
    private var scanRequestSeq by mutableIntStateOf(0)
    private var currentLanguageTag by mutableStateOf("")
    private val updateConfig = SelfUpdateConfig(
        repoOwner = BuildConfig.UPDATE_REPO_OWNER,
        repoName = BuildConfig.UPDATE_REPO_NAME,
        tagPrefix = BuildConfig.UPDATE_TAG_PREFIX,
        publicKeyB64 = BuildConfig.UPDATE_PUBKEY_B64,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themePrefs = ThemePreferences(this)
        historyStore = HistoryStore(this)
        currentLanguageTag = AppLanguageManager.currentTag()

        if (savedInstanceState == null && intent?.action == QrTileService.ACTION_QR_SCAN) {
            scanRequestSeq++
        }

        SelfUpdater.checkOnLaunch(this, updateConfig)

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
                        AppLanguageManager.setLanguage(tag)
                        currentLanguageTag = AppLanguageManager.currentTag()
                    },
                    historyStore = historyStore,
                    scanRequestSeq = scanRequestSeq,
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
        currentLanguageTag = AppLanguageManager.currentTag()
        SelfUpdater.onResume(this)
    }
}
