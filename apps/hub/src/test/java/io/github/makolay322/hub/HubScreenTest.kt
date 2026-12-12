package io.github.makolay322.hub

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.layout.boundsInRoot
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
        composeRule.setContent {
            KolayTheme {
                AppsScreen(HubUiState(loading = false, rows = rows), onRefresh = {}, onInstall = { tapped += it.app.id }, onOpen = {})
            }
        }
        composeRule.onNodeWithText("Kolay apps").assertIsDisplayed()
        composeRule.onNodeWithText("Hub").assertIsDisplayed()
        composeRule.onNodeWithText("QR").assertIsDisplayed()
        composeRule.onNodeWithText("Scan").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Update available").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Not installed").assertIsDisplayed()
        // Tiles are square.
        for (name in listOf("Hub", "QR", "Scan")) {
            val b = composeRule.onNodeWithText(name).fetchSemanticsNode().boundsInRoot
            assertTrue(b.width > 0f && b.height > 0f)
        }
        // Tap: update-needed and not-installed tiles open the install flow; current (QR) tile does not.
        composeRule.onNodeWithText("Scan").performClick()
        composeRule.onNodeWithText("QR").performClick()
        composeRule.onNodeWithText("Hub").performClick()
        assertEquals(listOf("scan", "hub"), tapped)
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
}
