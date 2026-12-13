package io.github.makolay322.hub

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
        composeRule.onNodeWithContentDescription("Not installed").assertIsDisplayed()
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
    fun narrowGrid() = checkGrid(320, 3, 2, count = 7)

    @Test
    fun sixAppsUseLargerTiles() = checkGrid(360, 2, 2, count = 6)

    @Test
    fun sevenAppsUseCompactTiles() = checkGrid(360, 3, 2, count = 7)

    @Test
    fun phoneGrid() = checkGrid(360, 3, 2, count = 8)

    @Test
    @Config(qualifiers = "en-rUS-w412dp-h1000dp-xhdpi")
    fun widePhoneSparseGrid() = checkGrid(412, 3, 2, count = 6)

    @Test
    @Config(qualifiers = "en-rUS-w412dp-h1000dp-xhdpi")
    fun widePhoneGrid() = checkGrid(412, 4, 2, count = 9)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h1000dp-xhdpi")
    fun tabletGridRtl() = checkGrid(600, 6, 4, count = 9, rtl = true)

    private fun checkGrid(width: Int, normal: Int, large: Int, count: Int, rtl: Boolean = false) {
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
        for ((fontScale, columns) in listOf(1f to normal, 1.5f to large)) {
            composeRule.runOnIdle { scale.value = fontScale }
            val icon = composeRule.onAllNodesWithTag("appIcon", useUnmergedTree = true)[0]
                .fetchSemanticsNode().boundsInRoot
            assertEquals((if (count <= 6) 48 else 40) * density, icon.width, 1f)
            assertEquals(icon.width, icon.height, 1f)
            val tiles = names.take(columns + 1).map {
                composeRule.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            }
            val first = tiles.first()
            val row = tiles.take(columns).sortedBy { it.left }
            assertEquals(if (rtl) row.last() else row.first(), first)
            assertEquals(12 * density, row.first().left, 1f)
            assertEquals((width - 12) * density, row.last().right, 1f)
            for (tile in tiles) {
                assertEquals(tile.width, tile.height, 1f)
                assertTrue(tile.width >= 48 * density)
            }
            row.zipWithNext { a, b ->
                assertEquals(a.top, b.top, 1f)
                assertEquals(8 * density, b.left - a.right, 1f)
            }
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
}
