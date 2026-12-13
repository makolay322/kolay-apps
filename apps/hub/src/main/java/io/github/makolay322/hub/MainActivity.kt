package io.github.makolay322.hub

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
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
import io.github.makolay322.hub.ui.installPermissionIntent
import io.github.makolay322.hub.ui.HubApp

class MainActivity : AppCompatActivity() {
    private val viewModel: HubViewModel by viewModels()
    private lateinit var themePrefs: ThemePreferences
    private var currentLanguageTag by mutableStateOf("")

    private val queue get() = (application as HubApplication).queue
    private var waitingForPermission = false
    private val allowInstalls = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        waitingForPermission = false
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.resume()
    }

    private fun requestNotifications(explicit: Boolean = false) {
        if (Build.VERSION.SDK_INT < 33 || !DailyUpdates.enabled(this) ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = getSharedPreferences("hub_settings", 0)
        if (!explicit && prefs.getBoolean("asked", false)) return
        prefs.edit().putBoolean("asked", true).apply()
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themePrefs = ThemePreferences(this)
        currentLanguageTag = AppLanguageManager.currentTag()

        waitingForPermission = savedInstanceState?.getBoolean("waitingForPermission") == true
        handleBatch(intent)
        if (queue.state.value.current == null) requestNotifications()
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
                        AppLanguageManager.setLanguage(tag)
                        currentLanguageTag = AppLanguageManager.currentTag()
                    },
                    onAutoUpdateChange = {
                        viewModel.setAutoUpdate(it)
                        if (it) requestNotifications(explicit = true)
                    },
                    onRefresh = viewModel::refresh,
                    onRequestInstall = viewModel::requestInstall,
                    onConfirmInstall = viewModel::confirmInstall,
                    onDismissConfirm = viewModel::dismissConfirm,
                    onMessageShown = viewModel::consumeMessage,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleBatch(intent)
    }

    private fun handleBatch(intent: Intent) {
        val batch = intent.getStringExtra(DailyUpdates.EXTRA_BATCH) ?: return
        intent.removeExtra(DailyUpdates.EXTRA_BATCH)
        if (queue.state.value.current != null) return
        val updates = DailyUpdates.takeBatch(this, batch)
        if (updates.isEmpty()) return
        viewModel.dismissConfirm()
        if (!packageManager.canRequestPackageInstalls()) {
            queue.foreground(false)
            waitingForPermission = runCatching { allowInstalls.launch(installPermissionIntent(this)) }.isSuccess
        }
        queue.begin(updates, updateOnly = true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("waitingForPermission", waitingForPermission)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        currentLanguageTag = AppLanguageManager.currentTag()
        if (!waitingForPermission) queue.foreground(true)
        viewModel.resume()
    }

    override fun onPause() {
        queue.foreground(false)
        super.onPause()
    }
}
