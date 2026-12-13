package io.github.makolay322.scan

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.makolay322.scan.ui.DeskModel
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
import io.github.makolay322.scan.data.DocumentLibraryStore
import io.github.makolay322.scan.data.ScanPreferences
import io.github.makolay322.scan.ocr.TessDataManager
import io.github.makolay322.scan.ui.ScanApp
import java.io.File

class MainActivity : AppCompatActivity() {

    private val desk by viewModels<DeskModel>()
    private lateinit var themePrefs: ThemePreferences
    private lateinit var scanPrefs: ScanPreferences
    private lateinit var docStore: DocumentLibraryStore
    private lateinit var tessManager: TessDataManager
    private var currentLanguageTag by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themePrefs = ThemePreferences(this)
        scanPrefs = ScanPreferences(this)
        docStore = DocumentLibraryStore(this)
        tessManager = TessDataManager(this)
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
                ScanApp(
                    desk = desk,
                    appearance = appearance,
                    onSelectPreset = themePrefs::setPreset,
                    onSelectDarkMode = themePrefs::setDarkMode,
                    currentLanguageTag = currentLanguageTag,
                    onSelectLanguage = { tag ->
                        AppLanguageManager.setLanguage(tag)
                        currentLanguageTag = AppLanguageManager.currentTag()
                    },
                    scanPrefs = scanPrefs,
                    docStore = docStore,
                    tessManager = tessManager,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        currentLanguageTag = AppLanguageManager.currentTag()
    }
}
