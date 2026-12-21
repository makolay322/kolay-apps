package io.github.makolay322.core.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.makolay322.core.ui.R
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolaySectionTitle
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIconSpec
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
    languageTags: Set<String>? = null,
    showResolvedLanguage: Boolean = false,
    autoUpdateEnabled: Boolean? = null,
    onToggleAutoUpdate: ((Boolean) -> Unit)? = null,
    extraAppSection: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val k = KolayThemeTokens.colors
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showLicensesSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val noBrowser = stringResource(R.string.core_bug_no_browser)

    val options = AppLanguageManager.supported.filter { languageTags == null || it.tag in languageTags }
    val actual = stringResource(R.string.core_ui_language_tag)
    val selectedTag = if (showResolvedLanguage && currentLanguageTag.isNotBlank()) actual else currentLanguageTag
    val system = stringResource(R.string.core_lang_system)
    val systemLangLabel = if (showResolvedLanguage) {
        "$system · ${AppLanguageManager.displayLabel(actual, system)}"
    } else system

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.core_settings_title),
            style = MaterialTheme.typography.headlineSmall,
            color = k.ink,
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
        )

        ThemePicker(appearance.preset, onSelectPreset)

        Text(
            text = stringResource(R.string.core_settings_mode),
            style = MaterialTheme.typography.labelMedium,
            color = k.ink2,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        )
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DarkModeChoice.entries.forEach { mode ->
                val label = when (mode) {
                    DarkModeChoice.SYSTEM -> R.string.core_mode_system
                    DarkModeChoice.LIGHT -> R.string.core_mode_light
                    DarkModeChoice.DARK -> R.string.core_mode_dark
                }
                ChoiceChip(
                    modifier = Modifier.weight(1f),
                    label = stringResource(label),
                    selected = appearance.darkMode == mode,
                    onClick = { onSelectDarkMode(mode) },
                )
            }
        }

        Spacer(Modifier.height(2.dp))
        SettingsRow(
            title = stringResource(R.string.core_settings_language),
            icon = KolayIcons.Language,
            value = AppLanguageManager.displayLabel(selectedTag, systemLangLabel),
            onClick = { showLanguageSheet = true },
            standalone = true,
        )
        extraAppSection?.invoke(this)

        KolaySectionTitle(stringResource(R.string.core_settings_about))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(k.surface)
                .border(1.dp, k.line, MaterialTheme.shapes.medium),
        ) {
            SettingsRow(
                title = stringResource(R.string.core_settings_privacy),
                icon = KolayIcons.Lock,
                onClick = { showPrivacySheet = true },
            )
            HorizontalDivider(Modifier.padding(start = 48.dp), color = k.line)
            SettingsRow(
                title = stringResource(R.string.core_settings_licenses),
                icon = KolayIcons.Info,
                onClick = { showLicensesSheet = true },
            )
            HorizontalDivider(Modifier.padding(start = 48.dp), color = k.line)
            SettingsRow(
                title = stringResource(R.string.core_settings_report_bug),
                icon = KolayIcons.Mail,
                onClick = {
                    if (!BugReport.open(context)) {
                        Toast.makeText(context, noBrowser, Toast.LENGTH_LONG).show()
                    }
                },
            )
            if (autoUpdateEnabled != null && onToggleAutoUpdate != null) {
                HorizontalDivider(Modifier.padding(start = 48.dp), color = k.line)
                SettingsSwitchRow(
                    title = stringResource(R.string.core_settings_auto_update),
                    icon = KolayIcons.Refresh,
                    checked = autoUpdateEnabled,
                    onCheckedChange = onToggleAutoUpdate,
                )
            }
            HorizontalDivider(Modifier.padding(start = 48.dp), color = k.line)
            SettingsRow(
                title = stringResource(R.string.core_settings_version),
                icon = KolayIcons.Check,
                value = versionLabel,
            )
        }
    }

    if (showLanguageSheet) {
        KolayBottomSheet(onDismiss = { showLanguageSheet = false }) {
            Text(
                text = stringResource(R.string.core_settings_language),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().selectableGroup(),
            ) {
                item {
                    LanguagePickRow(
                        label = systemLangLabel,
                        selected = selectedTag.isBlank(),
                        onClick = {
                            showLanguageSheet = false
                            onSelectLanguage("")
                        },
                    )
                }
                items(options, key = { it.tag }) { option ->
                    LanguagePickRow(
                        label = option.nativeLabel,
                        selected = selectedTag == option.tag,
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
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Text(
                text = privacySummary,
                modifier = Modifier.verticalScroll(rememberScrollState()),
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
                modifier = Modifier.padding(bottom = 8.dp),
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
private fun ThemePicker(selected: ThemePreset, onSelect: (ThemePreset) -> Unit) {
    val k = KolayThemeTokens.colors
    val context = LocalContext.current
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        KolaySectionTitle(stringResource(R.string.core_settings_appearance))
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val themes = listOf(
                ThemePreset.SYSTEM to R.string.core_theme_default,
                ThemePreset.TAKIMYILDIZ to R.string.core_theme_takimyildiz,
            )
            themes.forEach { (preset, name) ->
                val palette = KolayPalettes.resolve(preset, k.isDark, context)
                ChoiceChip(
                    modifier = Modifier.weight(1f),
                    label = stringResource(name),
                    selected = selected == preset,
                    onClick = { onSelect(preset) },
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(11.dp).clip(CircleShape).background(palette.bg).border(1.dp, k.line, CircleShape))
                        Box(Modifier.size(11.dp).clip(CircleShape).background(palette.primary).border(0.5.dp, k.line, CircleShape))
                        Box(Modifier.size(11.dp).clip(CircleShape).background(palette.accent).border(0.5.dp, k.line, CircleShape))
                        if (selected == preset) {
                            KolayIcon(KolayIcons.Check, null, size = 12.dp, tint = k.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    swatch: (@Composable () -> Unit)? = null,
) {
    val k = KolayThemeTokens.colors
    val shape = MaterialTheme.shapes.medium
    val largeFont = LocalDensity.current.fontScale > 1.25f
    val textStyle = if (largeFont) {
        MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = (-0.25).sp,
        )
    } else {
        MaterialTheme.typography.labelMedium.copy(
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
    Column(
        modifier
            .heightIn(min = 48.dp)
            .fillMaxHeight()
            .clip(shape)
            .background(if (selected) k.primarySoft else k.surface)
            .border(1.dp, if (selected && k.line.alpha > 0f) k.primary else k.line, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(
            4.dp,
            if (swatch != null) Alignment.Top else Alignment.CenterVertically,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        swatch?.invoke()
        Text(
            text = label,
            style = textStyle,
            textAlign = TextAlign.Center,
            color = if (selected) k.onPrimarySoft else k.ink,
        )
    }
}

@Composable
private fun SettingsRow(
    title: String,
    icon: KolayIconSpec,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    standalone: Boolean = false,
) {
    val k = KolayThemeTokens.colors
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (standalone) {
                    Modifier
                        .clip(shape)
                        .background(k.surface)
                        .border(1.dp, k.line, shape)
                } else {
                    Modifier
                },
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KolayIcon(icon, null, size = 24.dp, tint = k.primary)
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.labelLarge, color = k.ink)
            if (value != null) {
                Text(value, style = MaterialTheme.typography.bodyMedium, color = k.ink2)
            }
        }
        if (onClick != null) {
            KolayIcon(KolayIcons.Forward, null, size = 16.dp, tint = k.ink3)
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    icon: KolayIconSpec,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val k = KolayThemeTokens.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KolayIcon(icon, null, size = 24.dp, tint = k.primary)
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = k.ink,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = k.onPrimary,
                checkedTrackColor = k.primary,
                checkedBorderColor = k.primary,
                uncheckedThumbColor = k.ink3,
                uncheckedTrackColor = k.surface2,
                uncheckedBorderColor = k.line,
            ),
        )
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
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) k.primarySoft else k.surface2)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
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
