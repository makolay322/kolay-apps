package io.github.makolay322.hub

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.hub.ui.AppsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class HubScreenTest {
    // ui-test-manifest is debug-only. Register the host in Robolectric for release tests too.
    init {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(app.packageManager)
            .addActivityIfNotPresent(android.content.ComponentName(app, ComponentActivity::class.java))
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun app(id: String, name: String, code: Long) = CatalogApp(
        id = id, name = name, packageName = "io.github.makolay322.$id", repo = "makolay322/kolay-apps",
        description = "$name description", versionName = "1.0.$code", versionCode = code,
        manifestUrl = "https://github.com/makolay322/kolay-apps/releases/download/$id-latest/manifest.json",
        pubkey = "x",
    )

    @Test
    fun homeScreenListsAppsWithStatusAndActions() {
        val rows = listOf(
            HubRow(app("hub", "Hub", 3), "1.0.2", 2, isSelf = true),
            HubRow(app("qr", "QR", 2), "1.0.1", 2, isSelf = false),
            HubRow(app("scan", "Scan", 2), null, null, isSelf = false),
        )
        val tapped = mutableListOf<String>()
        val opened = mutableListOf<String>()
        composeRule.setContent {
            KolayTheme {
                AppsScreen(HubUiState(loading = false, rows = rows), onRefresh = {}, onInstall = { tapped += it.app.id }, onOpen = { opened += it.app.id })
            }
        }
        composeRule.onNodeWithText("Kolay apps").assertIsDisplayed()
        composeRule.onNodeWithText("Hub").assertIsDisplayed()
        composeRule.onNodeWithText("QR").assertIsDisplayed()
        composeRule.onNodeWithText("Scan").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Update available").assertIsDisplayed()
        composeRule.onNodeWithText("Not installed").assertIsDisplayed()
        for (text in listOf("QR description", "Installed 1.0.1", "Install", "Open", "Update")) {
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }
        // Tap: update-needed and not-installed tiles open the install flow; current (QR) tile does not.
        composeRule.onNodeWithText("Scan").performClick()
        composeRule.onNodeWithText("QR").performClick()
        composeRule.onNodeWithText("Hub").performClick()
        composeRule.onNodeWithText("QR").performTouchInput { longClick() }
        composeRule.onNodeWithText("Hub").performTouchInput { longClick() }
        assertEquals(listOf("scan", "hub"), tapped)
        assertEquals(listOf("qr", "qr"), opened)
    }

    @Test
    @Config(qualifiers = "en-rUS-w320dp-h1000dp-xhdpi")
    fun narrowGrid() = checkGrid(320, count = 7)

    @Test
    fun sixAppsShowDetails() = checkGrid(360, count = 6)

    @Test
    fun sevenAppsShowDetails() = checkGrid(360, count = 7)

    @Test
    fun phoneGrid() = checkGrid(360, count = 8)

    @Test
    @Config(qualifiers = "en-rUS-w412dp-h1000dp-xhdpi")
    fun widePhoneSparseGrid() = checkGrid(412, count = 6)

    @Test
    @Config(qualifiers = "en-rUS-w412dp-h1000dp-xhdpi")
    fun widePhoneGrid() = checkGrid(412, count = 9)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h1000dp-xhdpi")
    fun tabletGridRtl() = checkGrid(600, count = 9, rtl = true)

    private fun checkGrid(width: Int, count: Int, rtl: Boolean = false) {
        val names = listOf("Hub", "Dosyalar", "Haber", "QR", "Scan", "Prayer", "Portal", "Fit", "Toolkit").take(count)
        val rows = names.mapIndexed { i, name ->
            HubRow(app("app$i", "Kolay $name", 2), "1.0.1", 1, isSelf = i == 0)
        }
        val scale = mutableStateOf(1f)
        val density = composeRule.density.density
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density, scale.value),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                KolayTheme {
                    AppsScreen(HubUiState(loading = false, rows = rows), {}, {}, {})
                }
            }
        }
        for (fontScale in listOf(1f, 1.5f)) {
            composeRule.runOnIdle { scale.value = fontScale }
            val icon = composeRule.onAllNodesWithTag("appIcon", useUnmergedTree = true)[0]
                .fetchSemanticsNode().boundsInRoot
            assertEquals(48 * density, icon.width, 1f)
            assertEquals(icon.width, icon.height, 1f)
            val tiles = names.take(2).map {
                composeRule.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            }
            val first = tiles.first()
            assertEquals(12 * density, first.left, 1f)
            assertEquals((width - 12) * density, first.right, 1f)
            assertTrue(first.height >= 48 * density)
            assertEquals(8 * density, tiles.last().top - first.bottom, 1f)
        }
    }

    @Test
    fun errorStateOffersRetry() {
        composeRule.setContent {
            KolayTheme {
                AppsScreen(HubUiState(loading = false, error = "HTTP 404"), onRefresh = {}, onInstall = {}, onOpen = {})
            }
        }
        composeRule.onNodeWithText("Could not load the app list").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun offlineWithoutCacheExplainsConnection() {
        composeRule.setContent {
            KolayTheme {
                AppsScreen(HubUiState(loading = false, error = "Unable to resolve host", offline = true), {}, {}, {})
            }
        }
        composeRule.onNodeWithText("No internet connection. Connect and try again.").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun failedRefreshKeepsCachedListAndSaysSo() {
        val rows = listOf(HubRow(app("qr", "QR", 2), "1.0.2", 2, isSelf = false))
        val state = mutableStateOf(HubUiState(loading = false, rows = rows, error = "x", offline = true))
        composeRule.setContent { KolayTheme { AppsScreen(state.value, {}, {}, {}) } }
        composeRule.onNodeWithText("Offline. Showing the saved list.").assertIsDisplayed()
        composeRule.onNodeWithText("QR").assertIsDisplayed()
        composeRule.runOnIdle { state.value = state.value.copy(error = "HTTP 503", offline = false) }
        composeRule.onNodeWithText("Could not refresh the list: HTTP 503").assertIsDisplayed()
    }

    @Test
    fun networkFailuresAreClassifiedAsOffline() {
        assertTrue(isOffline(java.net.UnknownHostException("h")))
        assertTrue(isOffline(java.net.ConnectException()))
        assertTrue(isOffline(java.net.SocketTimeoutException()))
        assertEquals(false, isOffline(java.io.IOException("HTTP 404")))
        assertEquals(false, isOffline(SecurityException("Untrusted host")))
    }

    @Test
    fun firstLoadShowsProgressNotABlankGrid() {
        composeRule.setContent { KolayTheme { AppsScreen(HubUiState(loading = true), {}, {}, {}) } }
        composeRule.onNodeWithTag("catalogLoading").assertIsDisplayed()
        composeRule.onNodeWithText("No apps listed").assertDoesNotExist()
    }
}
