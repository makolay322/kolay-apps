package io.github.makolay322.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.makolay322.core.ui.R

val SoraFontFamily = FontFamily(
    Font(R.font.sora_semibold, FontWeight.SemiBold),
    Font(R.font.sora_bold, FontWeight.Bold),
)

val KolayTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 43.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 19.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 17.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

val KolayShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

val LocalKolayColors = staticCompositionLocalOf { KolayPalettes.ClaudeLight }

object KolayThemeTokens {
    val colors: KolayColors
        @Composable
        @ReadOnlyComposable
        get() = LocalKolayColors.current
}

@Composable
fun KolayTheme(
    preset: ThemePreset = ThemePreset.SYSTEM,
    darkMode: DarkModeChoice = DarkModeChoice.SYSTEM,
    content: @Composable () -> Unit,
) {
    val isDark = when (darkMode) {
        DarkModeChoice.SYSTEM -> isSystemInDarkTheme()
        DarkModeChoice.LIGHT -> false
        DarkModeChoice.DARK -> true
    }
    val context = LocalContext.current
    val k = KolayPalettes.resolve(preset, isDark, context)
    val materialScheme = if (isDark) {
        darkColorScheme(
            primary = k.primary,
            onPrimary = k.onPrimary,
            primaryContainer = k.primarySoft,
            onPrimaryContainer = k.onPrimarySoft,
            secondary = k.accent,
            onSecondary = k.onAccent,
            background = k.bg,
            onBackground = k.ink,
            surface = k.surface,
            onSurface = k.ink,
            surfaceVariant = k.surface2,
            onSurfaceVariant = k.ink2,
            outline = k.line,
            outlineVariant = k.line,
            error = k.danger,
            onError = k.bg,
        )
    } else {
        lightColorScheme(
            primary = k.primary,
            onPrimary = k.onPrimary,
            primaryContainer = k.primarySoft,
            onPrimaryContainer = k.onPrimarySoft,
            secondary = k.accent,
            onSecondary = k.onAccent,
            background = k.bg,
            onBackground = k.ink,
            surface = k.surface,
            onSurface = k.ink,
            surfaceVariant = k.surface2,
            onSurfaceVariant = k.ink2,
            outline = k.line,
            outlineVariant = k.line,
            error = k.danger,
            onError = k.surface,
        )
    }

    CompositionLocalProvider(LocalKolayColors provides k) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = KolayTypography,
            shapes = KolayShapes,
            content = content,
        )
    }
}
