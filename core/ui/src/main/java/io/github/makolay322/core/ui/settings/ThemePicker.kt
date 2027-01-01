package io.github.makolay322.core.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.makolay322.core.ui.R
import io.github.makolay322.core.ui.components.KolaySectionTitle
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayColors
import io.github.makolay322.core.ui.theme.KolayPalettes
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset

private const val COLUMNS = 5

/** 5x5 matrix of static theme previews. */
@Composable
internal fun ThemePicker(selected: ThemePreset, onSelect: (ThemePreset) -> Unit, presets: List<ThemePreset>) {
    val turkish = stringResource(R.string.core_ui_language_tag) == "tr"
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        KolaySectionTitle(stringResource(R.string.core_settings_appearance))
        presets.chunked(COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { preset ->
                    val name = when (preset) {
                        ThemePreset.SYSTEM -> stringResource(R.string.core_theme_default)
                        ThemePreset.TAKIMYILDIZ -> stringResource(R.string.core_theme_takimyildiz)
                        else -> if (turkish) preset.nameTr else preset.nameEn
                    }
                    ThemeTile(preset, name, selected == preset, { onSelect(preset) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ThemeTile(
    preset: ThemePreset,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val k = KolayThemeTokens.colors
    val shape = RoundedCornerShape(10.dp)
    // System follows the device, so it is drawn half light and half dark.
    val palette = KolayPalettes.resolve(preset, preset != ThemePreset.SYSTEM && k.isDark)
    val icon = remember(preset) { PathParser().parsePathString(preset.icon).toPath() }
    Column(
        modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(shape)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) k.primary else k.line, shape),
        ) {
            Canvas(Modifier.matchParentSize()) {
                fun preview(c: KolayColors) {
                    drawRect(c.bg)
                    val pad = 6.dp.toPx()
                    val top = size.height - 17.dp.toPx()
                    drawRoundRect(c.surface, Offset(pad, top), Size(size.width - 2 * pad, 12.dp.toPx()), CornerRadius(4.dp.toPx()))
                    drawRoundRect(c.ink, Offset(pad * 2, top + 4.dp.toPx()), Size(size.width * .32f, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
                    drawCircle(c.accent, 3.5.dp.toPx(), Offset(size.width - pad * 2, top + 6.dp.toPx()))
                    val side = 20.dp.toPx()
                    translate((size.width - side) / 2, 8.dp.toPx()) {
                        scale(side / 24f, pivot = Offset.Zero) { drawPath(icon, c.primary) }
                    }
                }
                fun half(c: KolayColors, from: Float, to: Float) = clipRect(left = from, right = to) { preview(c) }
                if (preset == ThemePreset.SYSTEM) {
                    half(palette, 0f, size.width / 2)
                    half(KolayPalettes.ClaudeDark, size.width / 2, size.width)
                } else {
                    preview(palette)
                }
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp).clip(CircleShape).background(k.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    KolayIcon(KolayIcons.Check, null, size = 11.dp, tint = k.onPrimary)
                }
            }
        }
        // Five columns leave about 64dp per name; larger system fonts would break words apart.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1f))) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    letterSpacing = (-0.2).sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = k.ink,
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
