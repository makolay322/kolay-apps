package io.github.makolay322.core.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class ThemePreset(val key: String) {
    KOLAY("kolay"),
    WALLPAPER("wallpaper"),
    TAKIMYILDIZ("takimyildiz"),
    KAGIT_ATLAS("atlas");

    companion object {
        fun fromKey(key: String?): ThemePreset =
            entries.firstOrNull { it.key == key } ?: KOLAY

        fun available(): List<ThemePreset> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                listOf(KOLAY, WALLPAPER, TAKIMYILDIZ, KAGIT_ATLAS)
            } else {
                listOf(KOLAY, TAKIMYILDIZ, KAGIT_ATLAS)
            }
    }
}

enum class DarkModeChoice(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): DarkModeChoice =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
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
    val ok = Color(0xFF23704B)
    val warn = Color(0xFF7E5600)
    val danger = Color(0xFFB0303A)
    val info = Color(0xFF285E96)
}

private object FixedStatusDark {
    val ok = Color(0xFF7FD1A2)
    val warn = Color(0xFFEBC063)
    val danger = Color(0xFFFF9A9C)
    val info = Color(0xFF93C4F2)
}

object KolayPalettes {
    val KolayLight = KolayColors(
        isDark = false,
        bg = Color(0xFFF4F6F9),
        surface = Color(0xFFFFFFFF),
        surface2 = Color(0xFFE9EAF0),
        line = Color(0xFFD8D6DF),
        ink = Color(0xFF231526),
        ink2 = Color(0xFF4F4054),
        ink3 = Color(0xFF6B5D70),
        primary = Color(0xFF572A57),
        onPrimary = Color(0xFFFFFFFF),
        primarySoft = Color(0xFFEFE3EF),
        onPrimarySoft = Color(0xFF572A57),
        accent = Color(0xFFC76A40),
        accentInk = Color(0xFF9A4724),
        onAccent = Color(0xFF231526),
        ok = FixedStatusLight.ok,
        warn = FixedStatusLight.warn,
        danger = FixedStatusLight.danger,
        info = FixedStatusLight.info,
    )

    val KolayDark = KolayColors(
        isDark = true,
        bg = Color(0xFF151019),
        surface = Color(0xFF1F1824),
        surface2 = Color(0xFF2A2130),
        line = Color(0xFF3B3042),
        ink = Color(0xFFF3EDF5),
        ink2 = Color(0xFFC9BCCE),
        ink3 = Color(0xFFA796AD),
        primary = Color(0xFFD3ABDB),
        onPrimary = Color(0xFF2C102F),
        primarySoft = Color(0xFF3A2640),
        onPrimarySoft = Color(0xFFF3EDF5),
        accent = Color(0xFFE08A5E),
        accentInk = Color(0xFFEE9C74),
        onAccent = Color(0xFF231526),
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
        ink3 = Color(0xFFA8A2D0),
        primary = Color(0xFFB6A4FF),
        onPrimary = Color(0xFF17132B),
        primarySoft = Color(0xFF2E2850),
        onPrimarySoft = Color(0xFFECE9FF),
        accent = Color(0xFF7FD1FF),
        accentInk = Color(0xFF8AD6FF),
        onAccent = Color(0xFF100E1A),
        ok = FixedStatusDark.ok,
        warn = FixedStatusDark.warn,
        danger = FixedStatusDark.danger,
        info = FixedStatusDark.info,
    )

    val KagitAtlasLight = KolayColors(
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
        accent = Color(0xFF9C4220),
        accentInk = Color(0xFF9C4220),
        onAccent = Color(0xFFFFFFFF),
        ok = FixedStatusLight.ok,
        warn = FixedStatusLight.warn,
        danger = FixedStatusLight.danger,
        info = FixedStatusLight.info,
    )

    val KagitAtlasDark = KolayColors(
        isDark = true,
        bg = Color(0xFF1A1612),
        surface = Color(0xFF241F1A),
        surface2 = Color(0xFF2F2922),
        line = Color(0xFF443C33),
        ink = Color(0xFFF5EFE6),
        ink2 = Color(0xFFC7BDB0),
        ink3 = Color(0xFFB0A496),
        primary = Color(0xFFE38D66),
        onPrimary = Color(0xFF221008),
        primarySoft = Color(0xFF3D2A20),
        onPrimarySoft = Color(0xFFF5EFE6),
        accent = Color(0xFFEBA07D),
        accentInk = Color(0xFFEBA07D),
        onAccent = Color(0xFF221008),
        ok = FixedStatusDark.ok,
        warn = FixedStatusDark.warn,
        danger = FixedStatusDark.danger,
        info = FixedStatusDark.info,
    )

    fun resolve(preset: ThemePreset, dark: Boolean, context: Context): KolayColors {
        return when (preset) {
            ThemePreset.KOLAY -> if (dark) KolayDark else KolayLight
            ThemePreset.TAKIMYILDIZ -> if (dark) TakimyildizDark else TakimyildizLight
            ThemePreset.KAGIT_ATLAS -> if (dark) KagitAtlasDark else KagitAtlasLight
            ThemePreset.WALLPAPER -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                    if (dark) {
                        KolayColors(
                            isDark = true,
                            bg = scheme.surface,
                            surface = scheme.surfaceContainerLow,
                            surface2 = scheme.surfaceContainerHigh,
                            line = scheme.outlineVariant,
                            ink = scheme.onSurface,
                            ink2 = scheme.onSurfaceVariant,
                            ink3 = scheme.onSurfaceVariant,
                            primary = scheme.primary,
                            onPrimary = scheme.onPrimary,
                            primarySoft = scheme.primaryContainer,
                            onPrimarySoft = scheme.onPrimaryContainer,
                            accent = scheme.tertiary,
                            accentInk = scheme.tertiary,
                            onAccent = scheme.onTertiary,
                            ok = FixedStatusDark.ok,
                            warn = FixedStatusDark.warn,
                            danger = FixedStatusDark.danger,
                            info = FixedStatusDark.info,
                        )
                    } else {
                        KolayColors(
                            isDark = false,
                            bg = scheme.surfaceContainerLow,
                            surface = scheme.surfaceContainerLowest,
                            surface2 = scheme.surfaceContainerHigh,
                            line = scheme.outlineVariant,
                            ink = scheme.onSurface,
                            ink2 = scheme.onSurfaceVariant,
                            ink3 = scheme.onSurfaceVariant,
                            primary = scheme.primary,
                            onPrimary = scheme.onPrimary,
                            primarySoft = scheme.primaryContainer,
                            onPrimarySoft = scheme.onPrimaryContainer,
                            accent = scheme.tertiary,
                            accentInk = scheme.tertiary,
                            onAccent = scheme.onTertiary,
                            ok = FixedStatusLight.ok,
                            warn = FixedStatusLight.warn,
                            danger = FixedStatusLight.danger,
                            info = FixedStatusLight.info,
                        )
                    }
                } else {
                    if (dark) KolayDark else KolayLight
                }
            }
        }
    }
}
