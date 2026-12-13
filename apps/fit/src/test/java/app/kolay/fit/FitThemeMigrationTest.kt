package app.kolay.fit

import androidx.compose.ui.graphics.Color
import app.kolay.fit.data.StateStorage
import app.kolay.fit.model.AppState
import app.kolay.fit.model.AppThemeMode
import app.kolay.fit.ui.theme.colorsForTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FitThemeMigrationTest {
    @Test
    fun freshStateDefaultsToSystemNotPurple() {
        val state = AppState()
        assertEquals(AppThemeMode.SYSTEM, state.theme)
        assertEquals(listOf(AppThemeMode.SYSTEM, AppThemeMode.TAKIMYILDIZ), AppThemeMode.entries)
    }

    @Test
    fun legacyJsonThemesMigrateToSystemAndPreservePurple() {
        for (legacy in listOf("SICAK", "ATLAS", "KOLAY", "WALLPAPER", "sicak", "atlas", "unknown")) {
            val decoded = StateStorage.json.decodeFromString<AppState>("""{"theme":"$legacy"}""")
            assertEquals("legacy '$legacy' must become SYSTEM", AppThemeMode.SYSTEM, decoded.theme)
        }
        val purple = StateStorage.json.decodeFromString<AppState>("""{"theme":"TAKIMYILDIZ"}""")
        assertEquals(AppThemeMode.TAKIMYILDIZ, purple.theme)
    }

    @Test
    fun colorsFollowUnifiedContract() {
        val light = colorsForTheme(AppThemeMode.SYSTEM, isSystemDark = false)
        assertFalse(light.isDark)
        assertEquals(Color(0xFFF6F1E8), light.bg)
        assertEquals(Color(0xFFA8481F), light.accent)

        val dark = colorsForTheme(AppThemeMode.SYSTEM, isSystemDark = true)
        assertTrue(dark.isDark)
        assertEquals(Color(0xFF191512), dark.bg)
        assertEquals(Color(0xFFD97757), dark.accent)

        val purple = colorsForTheme(AppThemeMode.TAKIMYILDIZ, isSystemDark = false)
        assertTrue(purple.isDark)
        assertEquals(Color(0xFF100E1A), purple.bg)
        assertEquals(Color(0xFFB6A4FF), purple.accent)
    }
}
