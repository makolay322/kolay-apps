package io.github.makolay322.qr

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.makolay322.core.ui.components.KolayBottomBar
import io.github.makolay322.core.ui.components.KolayNavItem
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.qr.data.HistoryEntry
import io.github.makolay322.qr.domain.QrClassifier
import io.github.makolay322.qr.domain.ResolvedAppTarget
import io.github.makolay322.qr.ui.CreateScreen
import io.github.makolay322.qr.ui.HistoryScreen
import io.github.makolay322.qr.ui.QrSettingsScreen
import io.github.makolay322.qr.ui.QrTab
import io.github.makolay322.qr.ui.ResultSheetBody
import io.github.makolay322.qr.ui.ScanScreenContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class QrScreenshotTest {

    // ui-test-manifest is debug-only. Register the host in Robolectric for release tests too.
    init {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(app.packageManager)
            .addActivityIfNotPresent(android.content.ComponentName(app, ComponentActivity::class.java))
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shotFile(name: String): File {
        val dir = File(System.getProperty("kolay.shots.dir") ?: "build/outputs/roborazzi")
        dir.mkdirs()
        return File(dir, "$name.png")
    }

    private fun capture(
        name: String,
        dark: Boolean,
        rtl: Boolean = false,
        selectedTab: QrTab? = null,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            val dir = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                KolayTheme(
                    preset = ThemePreset.SYSTEM,
                    darkMode = if (dark) DarkModeChoice.DARK else DarkModeChoice.LIGHT,
                ) {
                    if (selectedTab != null) {
                        val navItems = listOf(
                            KolayNavItem(QrTab.SCAN.id, stringResource(R.string.nav_scan), KolayIcons.Camera),
                            KolayNavItem(QrTab.CREATE.id, stringResource(R.string.nav_create), KolayIcons.Add),
                            KolayNavItem(QrTab.HISTORY.id, stringResource(R.string.nav_history), KolayIcons.History),
                            KolayNavItem(QrTab.SETTINGS.id, stringResource(R.string.nav_settings), KolayIcons.Settings),
                        )
                        Scaffold(
                            containerColor = KolayThemeTokens.colors.bg,
                            bottomBar = {
                                KolayBottomBar(items = navItems, selectedId = selectedTab.id, onSelect = {})
                            },
                        ) { pad ->
                            Box(Modifier.fillMaxSize().padding(pad)) {
                                content()
                            }
                        }
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(KolayThemeTokens.colors.surface)
                                .padding(20.dp),
                        ) {
                            content()
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            file = shotFile(name),
            roborazziOptions = RoborazziOptions(
                recordOptions = RoborazziOptions.RecordOptions(resizeScale = 1.0),
            ),
        )
    }

    @Test
    fun scannerLight() = renderScanner("scanner_light", dark = false)

    @Test
    fun scannerDark() = renderScanner("scanner_dark", dark = true)

    private fun renderScanner(name: String, dark: Boolean) {
        capture(name, dark = dark, selectedTab = QrTab.SCAN) {
            ScanScreenContent(
                hasCameraPermission = true,
                permissionRequested = true,
                cameraError = null,
                hasFlash = true,
                torchOn = false,
                zoomRatio = 1.5f,
                minZoom = 1f,
                maxZoom = 5f,
                onToggleTorch = {},
                onZoomChange = {},
                onOpenGallery = {},
                onRequestPermission = {},
                onRetryCamera = {},
                cameraPreview = {
                    Box(Modifier.fillMaxSize().background(Color(0xFF1F272E)))
                },
            )
        }
    }

    @Test
    fun resultSheetLight() = renderResult("result_light", dark = false)

    @Test
    fun resultSheetDark() = renderResult("result_dark", dark = true)

    private fun renderResult(name: String, dark: Boolean) {
        val parsed = QrClassifier.classify("https://example.org/item/42?ref=qr")
        capture(name, dark = dark) {
            ResultSheetBody(
                content = parsed,
                onClose = {},
                resolvedTargetOverride = ResolvedAppTarget(
                    appLabel = "Example App",
                    packageName = "org.example.app",
                    canOpenInApp = true,
                ),
            )
        }
    }

    @Test
    fun createLight() = renderCreate("create_light", dark = false)

    @Test
    fun createDark() = renderCreate("create_dark", dark = true)

    private fun renderCreate(name: String, dark: Boolean) {
        capture(name, dark = dark, selectedTab = QrTab.CREATE) {
            CreateScreen(
                activity = null,
                initialText = "https://example.org/kolay-qr",
            )
        }
    }

    @Test
    fun historyLight() = renderHistory("history_light", dark = false)

    @Test
    fun historyDark() = renderHistory("history_dark", dark = true)

    private fun renderHistory(name: String, dark: Boolean) {
        val entries = listOf(
            HistoryEntry("1", "https://example.org/docs", 1733840000000L),
            HistoryEntry("2", "WIFI:T:WPA;S:Studio_5G;P:pass123;;", 1733836400000L),
            HistoryEntry("3", "mailto:hello@example.org", 1733832800000L),
        )
        capture(name, dark = dark, selectedTab = QrTab.HISTORY) {
            HistoryScreen(
                entries = entries,
                onSelectEntry = {},
                onDeleteEntry = {},
                onClearAll = {},
            )
        }
    }

    @Test
    fun settingsLight() = renderSettings("settings_light", dark = false)

    @Test
    fun settingsDark() = renderSettings("settings_dark", dark = true)

    @Test
    @Config(sdk = [34], qualifiers = "ar-ldrtl-w360dp-h780dp-xhdpi")
    fun settingsArabicRtl() = renderSettings("settings_ar_rtl", dark = false, rtl = true)

    private fun renderSettings(name: String, dark: Boolean, rtl: Boolean = false) {
        capture(name, dark = dark, rtl = rtl, selectedTab = QrTab.SETTINGS) {
            QrSettingsScreen(
                activity = composeRule.activity,
                appearance = AppearanceSettings(
                    preset = ThemePreset.SYSTEM,
                    darkMode = if (dark) DarkModeChoice.DARK else DarkModeChoice.LIGHT,
                ),
                onSelectPreset = {},
                onSelectDarkMode = {},
                currentLanguageTag = if (rtl) "ar" else "en",
                onSelectLanguage = {},
            )
        }
    }
}
