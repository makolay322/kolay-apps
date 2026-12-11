package io.github.makolay322.prayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIconSpec
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.domain.CalcMethod
import io.github.makolay322.prayer.domain.Hadith
import io.github.makolay322.prayer.domain.HijriDate
import io.github.makolay322.prayer.domain.Madhhab
import io.github.makolay322.prayer.domain.SpecialDayType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

@Composable
fun formatDate(date: LocalDate, style: FormatStyle = FormatStyle.FULL): String =
    DateTimeFormatter.ofLocalizedDate(style).withLocale(currentLocale()).format(date)

@Composable
fun formatHijri(h: HijriDate): String {
    val months = stringArrayResource(R.array.hijri_months)
    return stringResource(R.string.hijri_format, h.day, months[h.month - 1], h.year)
}

@Composable
fun hadithSource(hadith: Hadith): String {
    val name = when (hadith.collection) {
        "bukhari" -> stringResource(R.string.col_bukhari)
        "muslim" -> stringResource(R.string.col_muslim)
        "tirmidhi" -> stringResource(R.string.col_tirmidhi)
        else -> hadith.collection
    }
    return "$name ${hadith.number}".trim()
}

fun specialDayName(type: SpecialDayType): Int = when (type) {
    SpecialDayType.NEW_YEAR -> R.string.day_new_year
    SpecialDayType.ASHURA -> R.string.day_ashura
    SpecialDayType.MAWLID -> R.string.day_mawlid
    SpecialDayType.THREE_MONTHS -> R.string.day_three_months
    SpecialDayType.RAGHAIB -> R.string.day_raghaib
    SpecialDayType.MIRAJ -> R.string.day_miraj
    SpecialDayType.BARAAH -> R.string.day_baraah
    SpecialDayType.RAMADAN -> R.string.day_ramadan
    SpecialDayType.QADR -> R.string.day_qadr
    SpecialDayType.EID_FITR -> R.string.day_eid_fitr
    SpecialDayType.ARAFAH -> R.string.day_arafah
    SpecialDayType.EID_ADHA -> R.string.day_eid_adha
}

fun methodName(method: CalcMethod): Int = when (method) {
    CalcMethod.DIYANET -> R.string.method_diyanet
    CalcMethod.MWL -> R.string.method_mwl
    CalcMethod.ISNA -> R.string.method_isna
    CalcMethod.UMM_AL_QURA -> R.string.method_ummalqura
    CalcMethod.EGYPT -> R.string.method_egypt
    CalcMethod.KARACHI -> R.string.method_karachi
}

fun madhhabName(m: Madhhab): Int = when (m) {
    Madhhab.HANAFI -> R.string.madhhab_hanafi
    Madhhab.SHAFII -> R.string.madhhab_shafii
    Madhhab.MALIKI -> R.string.madhhab_maliki
    Madhhab.HANBALI -> R.string.madhhab_hanbali
    Madhhab.JAFARI -> R.string.madhhab_jafari
}

/** Scrolling page with a title and, for sub-screens, a back button. */
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KolayThemeTokens.colors.bg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PageTitle(title, onBack)
        content()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun PageTitle(title: String, onBack: (() -> Unit)? = null) {
    val k = KolayThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onBack != null) {
            IconTap(KolayIcons.Back, stringResource(R.string.action_back), onBack, mirror = true)
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, color = k.ink, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
fun IconTap(
    icon: KolayIconSpec,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    mirror: Boolean = false,
) {
    val k = KolayThemeTokens.colors
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (active) k.primarySoft else k.surface2)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        KolayIcon(
            spec = icon,
            contentDescription = description,
            size = 20.dp,
            tint = if (active) k.onPrimarySoft else k.ink3,
            accentActive = active,
            modifier = if (mirror && rtl) Modifier.flipHorizontally() else Modifier,
        )
    }
}

private fun Modifier.flipHorizontally() = this.scale(scaleX = -1f, scaleY = 1f)

/** Horizontally scrolling single-choice chips. */
@Composable
fun Chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val k = KolayThemeTokens.colors
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(if (on) k.primary else k.surface)
                    .border(1.dp, if (on) k.primary else k.line, CircleShape)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) k.onPrimary else k.ink2)
            }
        }
    }
}

@Composable
fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit, detail: String? = null) {
    val k = KolayThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) k.primarySoft else k.surface2)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                color = if (selected) k.onPrimarySoft else k.ink,
            )
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = if (selected) k.onPrimarySoft else k.ink3)
            }
        }
        if (selected) KolayIcon(KolayIcons.Check, contentDescription = null, size = 18.dp, tint = k.primary)
    }
}

/** Bottom sheet with a title and a scrolling list. */
@Composable
fun ChoiceSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    KolayBottomSheet(onDismiss = onDismiss) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = KolayThemeTokens.colors.ink,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** Icon + what happened + what to do. */
@Composable
fun Notice(
    text: String,
    modifier: Modifier = Modifier,
    icon: KolayIconSpec = KolayIcons.Info,
    warning: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val k = KolayThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (warning) k.warn.copy(alpha = 0.12f) else k.surface2)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KolayIcon(icon, contentDescription = null, size = 18.dp, tint = if (warning) k.warn else k.ink2)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = k.ink2, modifier = Modifier.weight(1f))
        }
        if (actionLabel != null && onAction != null) {
            KolayTonalButton(text = actionLabel, onClick = onAction)
        }
    }
}
