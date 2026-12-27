package io.github.makolay322.core.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemePreferencesTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private fun clearPrefs() {
        context.getSharedPreferences("kolay_appearance", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun freshInstallDefaultsToSystemNotPurple() {
        clearPrefs()
        val prefs = ThemePreferences(context)
        assertEquals(ThemePreset.SYSTEM, prefs.state.value.preset)
        assertEquals(DarkModeChoice.SYSTEM, prefs.state.value.darkMode)
        assertEquals(25, ThemePreset.available().size)
        assertEquals(12, ThemePreset.available().count { it.light == true })
    }

    @Test
    fun legacyPresetsMigrateToSystem() {
        val sp = context.getSharedPreferences("kolay_appearance", Context.MODE_PRIVATE)
        for (legacy in listOf("sicak", "atlas", "kolay", "wallpaper", "unknown")) {
            clearPrefs()
            sp.edit().putString("theme_preset", legacy).commit()
            val prefs = ThemePreferences(context)
            assertEquals("legacy '$legacy' must map to SYSTEM", ThemePreset.SYSTEM, prefs.state.value.preset)
            assertEquals(ThemePreset.SYSTEM.key, sp.getString("theme_preset", null))
        }
    }

    @Test
    fun explicitPurpleChoiceIsPreserved() {
        clearPrefs()
        val sp = context.getSharedPreferences("kolay_appearance", Context.MODE_PRIVATE)
        sp.edit().putString("theme_preset", "takimyildiz").commit()
        val prefs = ThemePreferences(context)
        assertEquals(ThemePreset.TAKIMYILDIZ, prefs.state.value.preset)
        assertEquals("takimyildiz", sp.getString("theme_preset", null))
    }

    @Test
    fun palettesMatchUnifiedContract() {
        val light = KolayPalettes.resolve(ThemePreset.SYSTEM, dark = false)
        assertFalse(light.isDark)
        assertEquals(Color(0xFFF6F1E8), light.bg)
        assertEquals(Color(0xFFA8481F), light.primary)

        val dark = KolayPalettes.resolve(ThemePreset.SYSTEM, dark = true)
        assertTrue(dark.isDark)
        assertEquals(Color(0xFF191512), dark.bg)
        assertEquals(Color(0xFFD97757), dark.primary)

        val purple = KolayPalettes.resolve(ThemePreset.TAKIMYILDIZ, dark = true)
        assertTrue(purple.isDark)
        assertEquals(Color(0xFF100E1A), purple.bg)
        assertEquals(Color(0xFFB6A4FF), purple.primary)
    }

    @Test
    fun fixedThemesIgnoreTheModeChoice() {
        for (preset in ThemePreset.available().filterNot { it.followsMode }) {
            assertEquals(preset, ThemePreset.fromKey(preset.key))
            val colors = KolayPalettes.resolve(preset, dark = false)
            assertEquals(preset.key, preset.light != true, colors.isDark)
            val settings = AppearanceSettings(preset, DarkModeChoice.DARK)
            assertEquals(preset.key, colors.isDark, settings.isDark(systemDark = preset.light == true))
        }
    }
}
