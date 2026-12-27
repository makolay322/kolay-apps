package io.github.makolay322.core.ui.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class DarkModeChoice(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): DarkModeChoice =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/** Only System and Takımyıldız have a light and a dark variant; the other themes are fixed. */
val ThemePreset.followsMode: Boolean
    get() = this == ThemePreset.SYSTEM || this == ThemePreset.TAKIMYILDIZ

/** Whether the screen ends up dark: drives system bar icons and the Material scheme. */
fun AppearanceSettings.isDark(systemDark: Boolean): Boolean = when {
    !preset.followsMode -> preset.light == false
    darkMode == DarkModeChoice.SYSTEM -> systemDark
    else -> darkMode == DarkModeChoice.DARK
}

@Immutable
data class KolayColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val line: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val primary: Color,
    val onPrimary: Color,
    val primarySoft: Color,
    val onPrimarySoft: Color,
    val accent: Color,
    val accentInk: Color,
    val onAccent: Color,
    val ok: Color,
    val warn: Color,
    val danger: Color,
    val info: Color,
)

private object FixedStatusLight {
    val ok = Color(0xFF2A7450)
    val warn = Color(0xFF82590A)
    val danger = Color(0xFFB3393A)
    val info = Color(0xFF245F8A)
}

private object FixedStatusDark {
    val ok = Color(0xFF8FCCA5)
    val warn = Color(0xFFE9BD63)
    val danger = Color(0xFFF0918A)
    val info = Color(0xFF9FC6E4)
}

private object PurpleStatusDark {
    val ok = Color(0xFF8FF0C4)
    val warn = Color(0xFFFFD27F)
    val danger = Color(0xFFFFA3A3)
    val info = Color(0xFF7FD1FF)
}

object KolayPalettes {
    val ClaudeLight = KolayColors(
        isDark = false,
        bg = Color(0xFFF6F1E8),
        surface = Color(0xFFFFFDF8),
        surface2 = Color(0xFFEFE8DC),
        line = Color(0xFFD8CEBF),
        ink = Color(0xFF2A2119),
        ink2 = Color(0xFF5A4F46),
        ink3 = Color(0xFF665A4E),
        primary = Color(0xFFA8481F),
        onPrimary = Color(0xFFFFFFFF),
        primarySoft = Color(0xFFF3E2D8),
        onPrimarySoft = Color(0xFF752D10),
        accent = Color(0xFFA8481F),
        accentInk = Color(0xFF9C4220),
        onAccent = Color(0xFFFFFFFF),
        ok = FixedStatusLight.ok,
        warn = FixedStatusLight.warn,
        danger = FixedStatusLight.danger,
        info = FixedStatusLight.info,
    )

    val ClaudeDark = KolayColors(
        isDark = true,
        bg = Color(0xFF191512),
        surface = Color(0xFF221D19),
        surface2 = Color(0xFF2B2520),
        line = Color(0xFF3A322B),
        ink = Color(0xFFF3EDE7),
        ink2 = Color(0xFFC2B7AB),
        ink3 = Color(0xFFA39789),
        primary = Color(0xFFD97757),
        onPrimary = Color(0xFF1D0F08),
        primarySoft = Color(0xFF3D261D),
        onPrimarySoft = Color(0xFFF3EDE7),
        accent = Color(0xFFD97757),
        accentInk = Color(0xFFE58B6C),
        onAccent = Color(0xFF1D0F08),
        ok = FixedStatusDark.ok,
        warn = FixedStatusDark.warn,
        danger = FixedStatusDark.danger,
        info = FixedStatusDark.info,
    )

    val TakimyildizLight = KolayColors(
        isDark = false,
        bg = Color(0xFFF3F2FA),
        surface = Color(0xFFFFFFFF),
        surface2 = Color(0xFFE7E4F5),
        line = Color(0xFFD5D0EA),
        ink = Color(0xFF18142E),
        ink2 = Color(0xFF484266),
        ink3 = Color(0xFF5B547A),
        primary = Color(0xFF5641B8),
        onPrimary = Color(0xFFFFFFFF),
        primarySoft = Color(0xFFE9E4FA),
        onPrimarySoft = Color(0xFF3A288C),
        accent = Color(0xFF1B78A8),
        accentInk = Color(0xFF15638C),
        onAccent = Color(0xFFFFFFFF),
        ok = FixedStatusLight.ok,
        warn = FixedStatusLight.warn,
        danger = FixedStatusLight.danger,
        info = FixedStatusLight.info,
    )

    val TakimyildizDark = KolayColors(
        isDark = true,
        bg = Color(0xFF100E1A),
        surface = Color(0xFF1C1930),
        surface2 = Color(0xFF28233F),
        line = Color(0xFF3A3458),
        ink = Color(0xFFECE9FF),
        ink2 = Color(0xFFB7B1D9),
        ink3 = Color(0xFFA19BCB),
        primary = Color(0xFFB6A4FF),
        onPrimary = Color(0xFF17132B),
        primarySoft = Color(0xFF2E2850),
        onPrimarySoft = Color(0xFFECE9FF),
        accent = Color(0xFF7FD1FF),
        accentInk = Color(0xFF8AD6FF),
        onAccent = Color(0xFF100E1A),
        ok = PurpleStatusDark.ok,
        warn = PurpleStatusDark.warn,
        danger = PurpleStatusDark.danger,
        info = PurpleStatusDark.info,
    )

    fun resolve(preset: ThemePreset, dark: Boolean, @Suppress("UNUSED_PARAMETER") context: Context? = null): KolayColors {
        return when (preset) {
            ThemePreset.SYSTEM -> if (dark) ClaudeDark else ClaudeLight
            ThemePreset.TAKIMYILDIZ -> if (dark) TakimyildizDark else TakimyildizLight
            else -> FixedThemeColors.getValue(preset)
        }
    }
}
