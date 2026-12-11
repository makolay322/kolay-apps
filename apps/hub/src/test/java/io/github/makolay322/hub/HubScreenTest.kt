package io.github.makolay322.hub

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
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
        composeRule.setContent {
            KolayTheme {
                AppsScreen(HubUiState(loading = false, rows = rows), onRefresh = {}, onInstall = {}, onOpen = {})
            }
        }
        composeRule.onNodeWithText("Kolay apps").assertIsDisplayed()
        composeRule.onNodeWithText("Hub").assertIsDisplayed()
        composeRule.onNodeWithText("Update available").assertIsDisplayed()
        composeRule.onNodeWithText("Update").assertIsDisplayed()
        composeRule.onNodeWithText("Up to date").assertIsDisplayed()
        composeRule.onNodeWithText("Not installed").assertIsDisplayed()
        composeRule.onNodeWithText("Install").assertIsDisplayed()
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
