package io.github.makolay322.scan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomSheet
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
import io.github.makolay322.core.update.SelfUpdater
import io.github.makolay322.scan.BuildConfig
import io.github.makolay322.scan.R
import io.github.makolay322.scan.data.ScanSettingsState
import io.github.makolay322.scan.ocr.OcrQualityMode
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
    onSelectOcrQuality: (OcrQualityMode) -> Unit = {},
) {
    val k = KolayThemeTokens.colors
    val context = LocalContext.current
    var autoUpdate by remember { mutableStateOf(SelfUpdater.isAutoUpdateEnabled(context)) }
    var showOcrSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }

    val ocrSubtitle = if (installedOcrCount == 0) {
        stringResource(R.string.settings_ocr_none)
    } else {
        stringResource(
            R.string.settings_ocr_installed_summary,
            installedOcrCount,
            String.format(Locale.ROOT, "%.1f MB", installedOcrBytes / (1024f * 1024f)),
        )
    }

    val qualityTitleLabel = ocrQualityLabel(scanSettings.ocrQualityMode)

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
        autoUpdateEnabled = autoUpdate,
        onToggleAutoUpdate = { enabled ->
            autoUpdate = enabled
            SelfUpdater.setAutoUpdateEnabled(context, enabled)
        },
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
                title = stringResource(R.string.settings_ocr_quality_title),
                subtitle = qualityTitleLabel,
                leadingIcon = KolayIcons.Ocr,
                leadingAccent = scanSettings.ocrQualityMode != OcrQualityMode.FAST,
                trailing = {
                    KolayIcon(spec = KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = k.ink3)
                },
                onClick = { showQualitySheet = true },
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

    if (showQualitySheet) {
        OcrQualitySheet(
            selected = scanSettings.ocrQualityMode,
            onSelect = { mode ->
                onSelectOcrQuality(mode)
                showQualitySheet = false
            },
            onDismiss = { showQualitySheet = false },
        )
    }

    if (showOcrSheet && tessManager != null) {
        OcrLanguagesSheet(
            tessManager = tessManager,
            onDismiss = { showOcrSheet = false },
        )
    }
}

@Composable
private fun ocrQualityLabel(mode: OcrQualityMode): String = when (mode) {
    OcrQualityMode.AUTO -> stringResource(R.string.ocr_quality_auto)
    OcrQualityMode.FAST -> stringResource(R.string.ocr_quality_fast)
}

@Composable
private fun ocrQualitySubtitle(mode: OcrQualityMode): String = when (mode) {
    OcrQualityMode.AUTO -> stringResource(R.string.ocr_quality_auto_sub)
    OcrQualityMode.FAST -> stringResource(R.string.ocr_quality_fast_sub)
}

@Composable
private fun OcrQualitySheet(
    selected: OcrQualityMode,
    onSelect: (OcrQualityMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    KolayBottomSheet(onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.settings_ocr_quality_title),
            style = MaterialTheme.typography.titleLarge,
            color = k.ink,
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OcrQualityMode.entries.forEach { mode ->
                val isSelected = mode == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) k.primarySoft else k.surface2)
                        .border(1.dp, if (isSelected) k.primary else k.line, RoundedCornerShape(16.dp))
                        .clickable { onSelect(mode) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ocrQualityLabel(mode),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isSelected) k.onPrimarySoft else k.ink,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = ocrQualitySubtitle(mode),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) k.onPrimarySoft.copy(alpha = 0.85f) else k.ink3,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .border(2.dp, if (isSelected) k.primary else k.line, CircleShape)
                            .background(if (isSelected) k.primary else k.surface),
                    )
                }
            }
        }
    }
}
