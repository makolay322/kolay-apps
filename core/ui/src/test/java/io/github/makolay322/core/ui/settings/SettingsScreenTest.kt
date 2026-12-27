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
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        // Fresh install defaults to system Claude palette, not purple.
        compose.onNodeWithText("Varsayılan").assertIsSelected()
        compose.onNodeWithText("Duvar kâğıdı").assertDoesNotExist()
        compose.onNodeWithText("Sıcak gece").assertDoesNotExist()
        compose.onNodeWithText("Kağıt atlas").assertDoesNotExist()

        val themes = listOf("Varsayılan" to ThemePreset.SYSTEM.key, "Takımyıldız" to ThemePreset.TAKIMYILDIZ.key)
        for ((name, key) in themes) {
            compose.onNodeWithText(name).performClick().assertIsSelected()
            assertEquals(key, ThemePreferences(compose.activity).state.value.preset.key)
        }

        // All 25 tiles exist, are tappable and at least 48dp; a fixed theme hides the light/dark chips.
        for (preset in ThemePreset.available().drop(1)) {
            val name = if (preset == ThemePreset.TAKIMYILDIZ) "Takımyıldız" else preset.nameTr
            val bounds = compose.onNodeWithText(name).performScrollTo().performClick().assertIsSelected()
                .fetchSemanticsNode().boundsInRoot
            assertTrue(name, bounds.width >= 48 * density && bounds.height >= 48 * density)
            assertEquals(preset.key, ThemePreferences(compose.activity).state.value.preset.key)
        }
        compose.onNodeWithText("Takımyıldız").performScrollTo().performClick()
        compose.onNodeWithText("Açık").assertExists()
        compose.onNodeWithText("Mermer").performScrollTo().performClick()
        compose.onNodeWithText("Açık").assertDoesNotExist()

        val variants = listOf(
            Triple("Varsayılan", DarkModeChoice.LIGHT, "system-light"),
            Triple("Varsayılan", DarkModeChoice.DARK, "system-dark"),
            Triple("Takımyıldız", DarkModeChoice.DARK, "purple-dark"),
        )
        for (percent in listOf(100, 150)) {
            compose.runOnIdle { scale.floatValue = percent / 100f }
            for ((themeLabel, mode, tag) in variants) {
                compose.onNodeWithText(themeLabel).performScrollTo().performClick().assertIsSelected()
                compose.onNodeWithText(if (mode == DarkModeChoice.LIGHT) "Açık" else "Koyu")
                    .performScrollTo().performClick().assertIsSelected()
                compose.onNodeWithText("2026.12.01 (123)").assertExists()
                val bitmap = captureActivityBitmap()
                assertEquals(width * density, bitmap.width.toFloat(), 1f)
                assertTrue(bitmap.height > 0)
                val file = File("build/reports/settings/$width-$percent-$tag.png")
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
                        if (label in setOf("Varsayılan", "Takımyıldız", "Sistem", "Açık", "Koyu")) {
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
                        // Rows below the fold are clipped by the scroll, so measure the node itself.
                        assertTrue(label, node.positionInRoot.x >= -1f)
                        assertTrue(label, node.positionInRoot.x + node.size.width <= width * density + 1f)
                        assertTrue(label, node.size.width >= layout.size.width - 1)
                        assertTrue(label, node.size.height >= layout.size.height - 1)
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
