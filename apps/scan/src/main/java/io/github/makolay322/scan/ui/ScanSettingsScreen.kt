package io.github.makolay322.scan.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolaySectionTitle
import io.github.makolay322.core.ui.components.KolaySwitchRow
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.scan.BuildConfig
import io.github.makolay322.scan.R
import io.github.makolay322.scan.data.ScanSettingsState
import io.github.makolay322.scan.ocr.TessDataManager
import java.util.Locale

@Composable
fun ScanSettingsScreen(
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    scanSettings: ScanSettingsState,
    onToggleAiEdge: (Boolean) -> Unit,
    tessManager: TessDataManager?,
    installedOcrCount: Int,
    installedOcrBytes: Long,
    modifier: Modifier = Modifier,
    deskAddress: String? = null,
    onDesk: (() -> Unit)? = null,
) {
    val k = KolayThemeTokens.colors
    var showOcrSheet by remember { mutableStateOf(false) }

    val ocrSubtitle = if (installedOcrCount == 0) {
        stringResource(R.string.settings_ocr_none)
    } else {
        stringResource(
            R.string.settings_ocr_installed_summary,
            installedOcrCount,
            String.format(Locale.ROOT, "%.1f MB", installedOcrBytes / (1024f * 1024f)),
        )
    }

    SettingsScaffold(
        showResolvedLanguage = true,
        appearance = appearance,
        onSelectPreset = onSelectPreset,
        onSelectDarkMode = onSelectDarkMode,
        currentLanguageTag = currentLanguageTag,
        onSelectLanguage = onSelectLanguage,
        versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        privacySummary = stringResource(R.string.scan_privacy_text),
        licensesText = stringResource(R.string.scan_licenses_text),
        modifier = modifier,
        extraAppSection = {
            KolaySectionTitle(stringResource(R.string.settings_scanner_section))
            if (onDesk != null) {
                KolayListRow(
                    title = stringResource(if (deskAddress == null) R.string.desk_login else R.string.desk_logout),
                    subtitle = deskAddress,
                    leadingIcon = KolayIcons.Document,
                    onClick = onDesk,
                )
            }

            KolaySwitchRow(
                title = stringResource(R.string.settings_ai_edge_title),
                subtitle = if (scanSettings.isWeakDevice) {
                    stringResource(R.string.settings_ai_edge_sub_weak)
                } else {
                    stringResource(R.string.settings_ai_edge_sub)
                },
                checked = scanSettings.aiEdgeEnabled,
                onCheckedChange = onToggleAiEdge,
                leadingIcon = KolayIcons.Crop,
                leadingAccent = scanSettings.aiEdgeEnabled,
            )

            KolayListRow(
                title = stringResource(R.string.ocr_langs_title),
                subtitle = ocrSubtitle,
                leadingIcon = KolayIcons.Ocr,
                leadingAccent = installedOcrCount > 0,
                trailing = {
                    KolayIcon(spec = KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = k.ink3)
                },
                onClick = { showOcrSheet = true },
            )
        },
    )

    if (showOcrSheet && tessManager != null) {
        OcrLanguagesSheet(
            tessManager = tessManager,
            onDismiss = { showOcrSheet = false },
        )
    }
}
