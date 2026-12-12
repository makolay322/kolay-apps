package app.kolay.fit.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kolay.fit.R
import app.kolay.fit.model.AppThemeMode

val SoraFontFamily = FontFamily(
    Font(R.font.sora_semibold, FontWeight.SemiBold),
    Font(R.font.sora_bold, FontWeight.Bold)
)

val JakartaFontFamily = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold)
)

val LoraFontFamily = FontFamily(
    Font(R.font.lora_semibold, FontWeight.SemiBold),
    Font(R.font.lora_bold, FontWeight.Bold)
)

@Immutable
data class KolayFitColors(
    val mode: AppThemeMode,
    val isDark: Boolean,
    val bg: Color,
    val bgDeep: Color,
    val surface: Color,
    val surface2: Color,
    val well: Color,
    val line: Color,
    val lineStrong: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val accent: Color,
    val accentHover: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val ok: Color,
    val warn: Color,
    val danger: Color,
    val onDanger: Color,
    val info: Color,
    val flameStart: Color,
    val flameEnd: Color,
    val cardRadius: Dp,
    val buttonRadius: Dp
)

private val TakimyildizColors = KolayFitColors(
    mode = AppThemeMode.TAKIMYILDIZ,
    isDark = true,
    bg = Color(0xFF100E1A),
    bgDeep = Color(0xFF0B0A14),
    surface = Color(0xFF1C1930),
    surface2 = Color(0xFF28233F),
    well = Color(0xFF0D0B17),
    line = Color(0x24C8BEFF),
    lineStrong = Color(0x42C8BEFF),
    ink = Color(0xFFECE9FF),
    ink2 = Color(0xFFB7B1D9),
    ink3 = Color(0xFFA19BCB),
    accent = Color(0xFFB6A4FF),
    accentHover = Color(0xFFC5B7FF),
    onAccent = Color(0xFF17132B),
    accentSoft = Color(0x29B6A4FF),
    ok = Color(0xFF8FF0C4),
    warn = Color(0xFFFFD27F),
    danger = Color(0xFFFFA3A3),
    onDanger = Color(0xFF2A0B10),
    info = Color(0xFF7FD1FF),
    flameStart = Color(0xFFFFD27F),
    flameEnd = Color(0xFFE58B6C),
    cardRadius = 16.dp,
    buttonRadius = 12.dp
)

private val SicakColors = KolayFitColors(
    mode = AppThemeMode.SICAK,
    isDark = true,
    bg = Color(0xFF191512),
    bgDeep = Color(0xFF14110E),
    surface = Color(0xFF221D19),
    surface2 = Color(0xFF2B2520),
    well = Color(0xFF14110E),
    line = Color(0x1AF0E1D2),
    lineStrong = Color(0x33F0E1D2),
    ink = Color(0xFFF3EDE7),
    ink2 = Color(0xFFC2B7AB),
    ink3 = Color(0xFFA39789),
    accent = Color(0xFFD97757),
    accentHover = Color(0xFFE3876A),
    onAccent = Color(0xFF1D0F08),
    accentSoft = Color(0x24D97757),
    ok = Color(0xFF8FCCA5),
    warn = Color(0xFFE9BD63),
    danger = Color(0xFFF0918A),
    onDanger = Color(0xFF2A0F0C),
    info = Color(0xFF9FC6E4),
    flameStart = Color(0xFFE9BD63),
    flameEnd = Color(0xFFD97757),
    cardRadius = 16.dp,
    buttonRadius = 12.dp
)

private val AtlasColors = KolayFitColors(
    mode = AppThemeMode.ATLAS,
    isDark = false,
    bg = Color(0xFFF6F1E8),
    bgDeep = Color(0xFFEFE8DC),
    surface = Color(0xFFFFFDF8),
    surface2 = Color(0xFFEFE8DC),
    well = Color(0xFFFFFDF9),
    line = Color(0x243C2819),
    lineStrong = Color(0x423C2819),
    ink = Color(0xFF2A2119),
    ink2 = Color(0xFF5A4F46),
    ink3 = Color(0xFF665A4E),
    accent = Color(0xFFA8481F),
    accentHover = Color(0xFF963F1B),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0x1FB9532F),
    ok = Color(0xFF2A7450),
    warn = Color(0xFF82590A),
    danger = Color(0xFFB3393A),
    onDanger = Color(0xFFFFFFFF),
    info = Color(0xFF245F8A),
    flameStart = Color(0xFFD97757),
    flameEnd = Color(0xFFA8481F),
    cardRadius = 8.dp,
    buttonRadius = 8.dp
)

val LocalFitColors = staticCompositionLocalOf { TakimyildizColors }

fun colorsForTheme(mode: AppThemeMode): KolayFitColors = when (mode) {
    AppThemeMode.TAKIMYILDIZ -> TakimyildizColors
    AppThemeMode.SICAK -> SicakColors
    AppThemeMode.ATLAS -> AtlasColors
}

@Composable
fun KolayFitTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val fitColors = colorsForTheme(themeMode)
    val headFamily = if (themeMode == AppThemeMode.ATLAS) LoraFontFamily else SoraFontFamily
    val bodyFamily = JakartaFontFamily

    val m3Scheme = if (fitColors.isDark) {
        darkColorScheme(
            primary = fitColors.accent,
            onPrimary = fitColors.onAccent,
            primaryContainer = fitColors.accentSoft,
            onPrimaryContainer = fitColors.ink,
            secondary = fitColors.info,
            onSecondary = fitColors.onAccent,
            tertiary = fitColors.ok,
            onTertiary = fitColors.onAccent,
            background = fitColors.bg,
            onBackground = fitColors.ink,
            surface = fitColors.surface,
            onSurface = fitColors.ink,
            surfaceVariant = fitColors.surface2,
            onSurfaceVariant = fitColors.ink2,
            outline = fitColors.lineStrong,
            outlineVariant = fitColors.line,
            error = fitColors.danger,
            onError = fitColors.onDanger
        )
    } else {
        lightColorScheme(
            primary = fitColors.accent,
            onPrimary = fitColors.onAccent,
            primaryContainer = fitColors.accentSoft,
            onPrimaryContainer = fitColors.ink,
            secondary = fitColors.info,
            onSecondary = Color.White,
            tertiary = fitColors.ok,
            onTertiary = Color.White,
            background = fitColors.bg,
            onBackground = fitColors.ink,
            surface = fitColors.surface,
            onSurface = fitColors.ink,
            surfaceVariant = fitColors.surface2,
            onSurfaceVariant = fitColors.ink2,
            outline = fitColors.lineStrong,
            outlineVariant = fitColors.line,
            error = fitColors.danger,
            onError = fitColors.onDanger
        )
    }

    val typography = Typography(
        displaySmall = TextStyle(
            fontFamily = headFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.4).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = headFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.25).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = headFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.15).sp
        ),
        titleLarge = TextStyle(
            fontFamily = headFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            letterSpacing = (-0.1).sp
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 21.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
    )

    val shapes = Shapes(
        small = RoundedCornerShape(fitColors.buttonRadius),
        medium = RoundedCornerShape(fitColors.cardRadius),
        large = RoundedCornerShape(fitColors.cardRadius + 4.dp)
    )

    CompositionLocalProvider(LocalFitColors provides fitColors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
