package io.github.makolay322.core.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.R
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolaySectionTitle
import io.github.makolay322.core.ui.components.KolaySegmentedControl
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayPalettes
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset

@Composable
fun SettingsScaffold(
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    versionLabel: String,
    privacySummary: String,
    licensesText: String,
    modifier: Modifier = Modifier,
    extraAppSection: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val k = KolayThemeTokens.colors
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showLicensesSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val noBrowser = stringResource(R.string.core_bug_no_browser)

    val availableThemes = remember { ThemePreset.available() }
    val systemLangLabel = stringResource(R.string.core_lang_system)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.core_settings_title),
            style = MaterialTheme.typography.headlineSmall,
            color = k.ink,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        )

        KolaySectionTitle(stringResource(R.string.core_settings_appearance))

        KolayCard(padding = PaddingValues(14.dp)) {
            Text(
                text = stringResource(R.string.core_settings_theme),
                style = MaterialTheme.typography.labelMedium,
                color = k.ink2,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                availableThemes.forEach { preset ->
                    val selected = appearance.preset == preset
                    val swatchColor = when (preset) {
                        ThemePreset.KOLAY -> if (k.isDark) KolayPalettes.KolayDark.primary else KolayPalettes.KolayLight.primary
                        ThemePreset.WALLPAPER -> k.primary
                        ThemePreset.TAKIMYILDIZ -> if (k.isDark) KolayPalettes.TakimyildizDark.primary else KolayPalettes.TakimyildizLight.primary
                        ThemePreset.KAGIT_ATLAS -> if (k.isDark) KolayPalettes.KagitAtlasDark.primary else KolayPalettes.KagitAtlasLight.primary
                    }
                    val accentDot = when (preset) {
                        ThemePreset.KOLAY -> if (k.isDark) KolayPalettes.KolayDark.accent else KolayPalettes.KolayLight.accent
                        ThemePreset.WALLPAPER -> k.accent
                        ThemePreset.TAKIMYILDIZ -> if (k.isDark) KolayPalettes.TakimyildizDark.accent else KolayPalettes.TakimyildizLight.accent
                        ThemePreset.KAGIT_ATLAS -> if (k.isDark) KolayPalettes.KagitAtlasDark.ink2 else KolayPalettes.KagitAtlasLight.bg
                    }
                    ThemeOptionRow(
                        label = themePresetLabel(preset),
                        primaryDot = swatchColor,
                        accentDot = accentDot,
                        selected = selected,
                        onClick = { onSelectPreset(preset) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.core_settings_mode),
                style = MaterialTheme.typography.labelMedium,
                color = k.ink2,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            val modes = listOf(DarkModeChoice.SYSTEM, DarkModeChoice.LIGHT, DarkModeChoice.DARK)
            val modeLabels = listOf(
                stringResource(R.string.core_mode_system),
                stringResource(R.string.core_mode_light),
                stringResource(R.string.core_mode_dark),
            )
            KolaySegmentedControl(
                options = modeLabels,
                selectedIndex = modes.indexOf(appearance.darkMode).coerceAtLeast(0),
                onSelect = { onSelectDarkMode(modes[it]) },
            )
        }

        KolayListRow(
            title = stringResource(R.string.core_settings_language),
            subtitle = AppLanguageManager.displayLabel(currentLanguageTag, systemLangLabel),
            leadingIcon = KolayIcons.Language,
            leadingAccent = true,
            trailing = {
                KolayIcon(spec = KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = k.ink3)
            },
            onClick = { showLanguageSheet = true },
        )

        if (extraAppSection != null) {
            extraAppSection()
        }

        KolaySectionTitle(stringResource(R.string.core_settings_about))

        KolayListRow(
            title = stringResource(R.string.core_settings_privacy),
            subtitle = stringResource(R.string.core_settings_privacy_sub),
            leadingIcon = KolayIcons.Lock,
            trailing = {
                KolayIcon(spec = KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = k.ink3)
            },
            onClick = { showPrivacySheet = true },
        )

        KolayListRow(
            title = stringResource(R.string.core_settings_licenses),
            subtitle = stringResource(R.string.core_settings_licenses_sub),
            leadingIcon = KolayIcons.Info,
            trailing = {
                KolayIcon(spec = KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = k.ink3)
            },
            onClick = { showLicensesSheet = true },
        )

        KolayListRow(
            title = stringResource(R.string.core_settings_report_bug),
            subtitle = stringResource(R.string.core_settings_report_bug_sub),
            leadingIcon = KolayIcons.Mail,
            trailing = {
                KolayIcon(spec = KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = k.ink3)
            },
            onClick = {
                if (!BugReport.open(context)) {
                    Toast.makeText(context, noBrowser, Toast.LENGTH_LONG).show()
                }
            },
        )

        KolayListRow(
            title = stringResource(R.string.core_settings_version),
            subtitle = versionLabel,
            leadingIcon = KolayIcons.Check,
        )

        Spacer(Modifier.height(12.dp))
    }

    if (showLanguageSheet) {
        KolayBottomSheet(onDismiss = { showLanguageSheet = false }) {
            Text(
                text = stringResource(R.string.core_settings_language),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                item {
                    LanguagePickRow(
                        label = systemLangLabel,
                        selected = currentLanguageTag.isBlank(),
                        onClick = {
                            showLanguageSheet = false
                            onSelectLanguage("")
                        },
                    )
                }
                items(AppLanguageManager.supported, key = { it.tag }) { option ->
                    LanguagePickRow(
                        label = option.nativeLabel,
                        selected = currentLanguageTag == option.tag,
                        onClick = {
                            showLanguageSheet = false
                            onSelectLanguage(option.tag)
                        },
                    )
                }
            }
        }
    }

    if (showPrivacySheet) {
        KolayBottomSheet(onDismiss = { showPrivacySheet = false }) {
            Text(
                text = stringResource(R.string.core_settings_privacy),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            Text(
                text = privacySummary,
                style = MaterialTheme.typography.bodyLarge,
                color = k.ink2,
            )
        }
    }

    if (showLicensesSheet) {
        KolayBottomSheet(onDismiss = { showLicensesSheet = false }) {
            Text(
                text = stringResource(R.string.core_settings_licenses),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            Text(
                text = licensesText,
                style = MaterialTheme.typography.bodyMedium,
                color = k.ink2,
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        }
    }
}

@Composable
private fun themePresetLabel(preset: ThemePreset): String = when (preset) {
    ThemePreset.KOLAY -> stringResource(R.string.core_theme_kolay)
    ThemePreset.WALLPAPER -> stringResource(R.string.core_theme_wallpaper)
    ThemePreset.TAKIMYILDIZ -> stringResource(R.string.core_theme_takimyildiz)
    ThemePreset.KAGIT_ATLAS -> stringResource(R.string.core_theme_kagit_atlas)
}

@Composable
private fun ThemeOptionRow(
    label: String,
    primaryDot: Color,
    accentDot: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) k.primarySoft else k.surface2)
            .border(1.dp, if (selected) k.primary else k.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(16.dp).clip(CircleShape).background(primaryDot).border(1.dp, k.line, CircleShape))
            Box(Modifier.size(16.dp).clip(CircleShape).background(accentDot).border(1.dp, k.line, CircleShape))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected) k.onPrimarySoft else k.ink,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            KolayIcon(spec = KolayIcons.Check, contentDescription = null, size = 18.dp, tint = k.primary)
        }
    }
}

@Composable
private fun LanguagePickRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) k.primarySoft else k.surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected) k.onPrimarySoft else k.ink,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            KolayIcon(spec = KolayIcons.Check, contentDescription = null, size = 18.dp, tint = k.primary)
        }
    }
}
