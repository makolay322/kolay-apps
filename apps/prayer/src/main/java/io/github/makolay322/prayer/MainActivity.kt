package io.github.makolay322.prayer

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
import io.github.makolay322.prayer.data.PrayerPrefs
import io.github.makolay322.prayer.data.SecretStore
import io.github.makolay322.prayer.notify.Alarms
import io.github.makolay322.prayer.ui.PrayerApp
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var themePrefs: ThemePreferences
    private lateinit var prefs: PrayerPrefs
    private var currentLanguageTag by mutableStateOf("")
    /** Bumped on every resume so permission-dependent UI re-reads the system state. */
    private var resumeCount by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themePrefs = ThemePreferences(this)
        prefs = PrayerPrefs(this)
        val secrets = SecretStore(this)
        currentLanguageTag = AppLanguageManager.currentTag()

        // The in-app updater was removed (updates come from Kolay Hub); drop what it left behind.
        File(filesDir, "upd").deleteRecursively()
        deleteSharedPreferences("kolay_upd")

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
                PrayerApp(
                    appearance = appearance,
                    onSelectPreset = themePrefs::setPreset,
                    onSelectDarkMode = themePrefs::setDarkMode,
                    currentLanguageTag = currentLanguageTag,
                    onSelectLanguage = { tag ->
                        AppLanguageManager.setLanguage(tag)
                        currentLanguageTag = AppLanguageManager.currentTag()
                        prefs.languageTag = currentLanguageTag
                        Alarms.refresh(this)
                    },
                    prefs = prefs,
                    secrets = secrets,
                    resumeCount = resumeCount,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        currentLanguageTag = AppLanguageManager.currentTag()
        prefs.languageTag = currentLanguageTag
        resumeCount++
        Alarms.refresh(this)
    }
}
