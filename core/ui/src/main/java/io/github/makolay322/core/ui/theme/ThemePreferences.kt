package io.github.makolay322.core.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppearanceSettings(
    val preset: ThemePreset = ThemePreset.SYSTEM,
    val darkMode: DarkModeChoice = DarkModeChoice.SYSTEM,
)

class ThemePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppearanceSettings> = _state.asStateFlow()

    private fun read(): AppearanceSettings {
        val rawPreset = prefs.getString(KEY_PRESET, null)
        val preset = ThemePreset.fromKey(rawPreset)
        if (rawPreset != null && rawPreset != preset.key) {
            prefs.edit().putString(KEY_PRESET, preset.key).apply()
        }
        return AppearanceSettings(
            preset = preset,
            darkMode = DarkModeChoice.fromKey(prefs.getString(KEY_DARK_MODE, DarkModeChoice.SYSTEM.key)),
        )
    }

    fun setPreset(preset: ThemePreset) {
        prefs.edit().putString(KEY_PRESET, preset.key).apply()
        _state.value = _state.value.copy(preset = preset)
    }

    fun setDarkMode(choice: DarkModeChoice) {
        prefs.edit().putString(KEY_DARK_MODE, choice.key).apply()
        _state.value = _state.value.copy(darkMode = choice)
    }

    companion object {
        private const val PREFS_NAME = "kolay_appearance"
        private const val KEY_PRESET = "theme_preset"
        private const val KEY_DARK_MODE = "dark_mode"
    }
}
