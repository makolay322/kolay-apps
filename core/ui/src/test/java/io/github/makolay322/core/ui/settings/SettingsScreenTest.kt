package io.github.makolay322.core.ui.settings

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.ThemePreferences
import io.github.makolay322.core.ui.theme.ThemePreset
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {
    init {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
    }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun compactPhone() = checkSettings(360)

    @Test
    @Config(qualifiers = "tr-rTR-w411dp-h860dp-xhdpi")
    fun widePhone() = checkSettings(411)

    private fun checkSettings(width: Int) {
        val scale = mutableFloatStateOf(1f)
        val density = compose.density.density
        val preferences = ThemePreferences(compose.activity)
        preferences.setPreset(ThemePreset.WALLPAPER)
        compose.setContent {
            val appearance by preferences.state.collectAsState()
            CompositionLocalProvider(LocalDensity provides Density(density, scale.floatValue)) {
                KolayTheme(appearance.preset, appearance.darkMode) {
                    SettingsScaffold(
                        appearance, preferences::setPreset, preferences::setDarkMode,
                        currentLanguageTag = "", onSelectLanguage = {},
                        versionLabel = "2026.12.01 (123)", privacySummary = "", licensesText = "",
                    )
                }
            }
        }
        compose.onNodeWithText("Duvar kâğıdı").assertIsSelected()
        val themes = listOf("Takımyıldız" to "takimyildiz", "Sıcak gece" to "kolay", "Kağıt atlas" to "atlas")
        for ((name, key) in themes) {
            compose.onNodeWithText(name).performClick().assertIsSelected()
            assertEquals(key, ThemePreferences(compose.activity).state.value.preset.key)
        }
        for (percent in listOf(100, 150)) {
            compose.runOnIdle { scale.floatValue = percent / 100f }
            for (mode in listOf(DarkModeChoice.LIGHT, DarkModeChoice.DARK)) {
                compose.onNodeWithText(if (mode == DarkModeChoice.LIGHT) "Açık" else "Koyu")
                    .performClick().assertIsSelected()
                val theme = if (mode == DarkModeChoice.LIGHT) "Kağıt atlas" else "Sıcak gece"
                compose.onNodeWithText(theme).performClick().assertIsSelected()
                val chips = themes.map { (name, _) ->
                    compose.onNodeWithText(name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                }
                chips.zipWithNext { a, b ->
                    assertEquals(a.top, b.top, 1f)
                    assertTrue(a.right <= b.left)
                }
                assertTrue(chips.all { it.width >= 48 * density && it.height >= 48 * density })
                compose.onNodeWithText("2026.12.01 (123)").assertIsDisplayed()
                val bitmap = captureActivityBitmap()
                assertEquals(width * density, bitmap.width.toFloat(), 1f)
                assertTrue(bitmap.height > 0)
                val file = File("build/reports/settings/$width-$percent-${mode.key}.png")
                file.parentFile!!.mkdirs()
                file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }

                val action = SemanticsActions.GetTextLayoutResult
                val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(action), useUnmergedTree = true)
                    .fetchSemanticsNodes()
                assertTrue(texts.isNotEmpty())
                compose.runOnIdle {
                    for (node in texts) {
                        val layouts = mutableListOf<TextLayoutResult>()
                        assertTrue(node.config[action].action!!.invoke(layouts))
                        val layout = layouts.single()
                        val label = layout.layoutInput.text.text
                        assertFalse("$label vertical overflow", layout.didOverflowHeight)
                        if (label in setOf("Takımyıldız", "Sistem", "Açık", "Koyu")) {
                            assertEquals("$label should not wrap mid-word", 1, layout.lineCount)
                        }
                        for (line in 0 until layout.lineCount) {
                            assertFalse("$label line $line ellipsized", layout.isLineEllipsized(line))
                            val lineWidth = layout.getLineRight(line) - layout.getLineLeft(line)
                            assertTrue(
                                "$label line $line width $lineWidth > ${layout.size.width}",
                                lineWidth <= layout.size.width + 1f,
                            )
                        }
                        assertTrue(label, node.boundsInRoot.left >= -1f)
                        assertTrue(label, node.boundsInRoot.right <= width * density + 1f)
                        assertTrue(label, node.boundsInRoot.width >= layout.size.width - 1f)
                        assertTrue(label, node.boundsInRoot.height >= layout.size.height - 1f)
                    }
                }
            }
        }
    }

    private fun captureActivityBitmap(): Bitmap {
        compose.waitForIdle()
        var captured: Bitmap? = null
        compose.runOnUiThread {
            val content = compose.activity.findViewById<View>(android.R.id.content)
            val bmp = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
            content.draw(Canvas(bmp))
            captured = bmp
        }
        return requireNotNull(captured)
    }
}
