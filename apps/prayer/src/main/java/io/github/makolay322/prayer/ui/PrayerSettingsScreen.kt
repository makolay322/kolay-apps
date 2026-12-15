package io.github.makolay322.prayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySectionTitle
import io.github.makolay322.core.ui.components.KolaySegmentedControl
import io.github.makolay322.core.ui.components.KolaySwitchRow
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.core.update.SelfUpdater
import io.github.makolay322.prayer.BuildConfig
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.PrayerSettings
import io.github.makolay322.prayer.data.WidgetTone
import io.github.makolay322.prayer.domain.AsrSchool
import io.github.makolay322.prayer.domain.CalcMethod
import io.github.makolay322.prayer.domain.HijriCalendar
import io.github.makolay322.prayer.domain.LlmProvider

data class PrayerSettingsActions(
    val update: ((PrayerSettings) -> PrayerSettings) -> Unit,
    val chooseLocation: () -> Unit,
    val setUpKey: () -> Unit,
    val removeKey: () -> Unit,
    val addWidget: () -> Unit,
)

@Composable
fun PrayerSettingsScreen(
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    settings: PrayerSettings,
    hasKey: Boolean,
    actions: PrayerSettingsActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var autoUpdate by remember { mutableStateOf(SelfUpdater.isAutoUpdateEnabled(context)) }
    var sheet by remember { mutableStateOf("") }
    val method = stringResource(methodName(settings.effectiveMethod))
    val auto = stringResource(R.string.method_auto)

    SettingsScaffold(
        showResolvedLanguage = true,
        appearance = appearance,
        onSelectPreset = onSelectPreset,
        onSelectDarkMode = onSelectDarkMode,
        currentLanguageTag = currentLanguageTag,
        onSelectLanguage = onSelectLanguage,
        versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        privacySummary = stringResource(R.string.prayer_privacy_text),
        licensesText = stringResource(R.string.prayer_licenses_text),
        autoUpdateEnabled = autoUpdate,
        onToggleAutoUpdate = { enabled ->
            autoUpdate = enabled
            SelfUpdater.setAutoUpdateEnabled(context, enabled)
        },
        modifier = modifier,
        extraAppSection = {
            KolaySectionTitle(stringResource(R.string.settings_times))
            KolayListRow(
                title = stringResource(R.string.location_title),
                subtitle = settings.place?.let { it.name.ifBlank { stringResource(R.string.location_saved) } }
                    ?: stringResource(R.string.location_not_set),
                leadingIcon = KolayIcons.Pin,
                leadingAccent = true,
                onClick = actions.chooseLocation,
            )
            KolayListRow(
                title = stringResource(R.string.settings_method),
                subtitle = if (settings.method == null) "$auto · $method" else method,
                leadingIcon = KolayIcons.Clock,
                onClick = { sheet = "method" },
            )
            KolayListRow(
                title = stringResource(R.string.settings_asr),
                subtitle = stringResource(if (settings.asr == AsrSchool.HANAFI) R.string.asr_hanafi else R.string.asr_standard),
                leadingIcon = KolayIcons.Sun,
                onClick = { sheet = "asr" },
            )
            KolayListRow(
                title = stringResource(R.string.settings_widget),
                subtitle = stringResource(R.string.settings_widget_sub),
                leadingIcon = KolayIcons.Palette,
                onClick = { sheet = "widget" },
            )

            KolaySectionTitle(stringResource(R.string.days_title))
            KolayCard {
                Text(
                    stringResource(R.string.settings_hijri_offset),
                    style = MaterialTheme.typography.labelMedium,
                    color = KolayThemeTokens.colors.ink2,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                val offsets = (HijriCalendar.MIN_OFFSET..HijriCalendar.MAX_OFFSET).toList()
                KolaySegmentedControl(
                    options = offsets.map { if (it > 0) "+$it" else "$it" },
                    selectedIndex = offsets.indexOf(settings.hijriOffset),
                    onSelect = { i -> actions.update { it.copy(hijriOffset = offsets[i]) } },
                )
            }
            KolaySwitchRow(
                title = stringResource(R.string.settings_kandil),
                subtitle = stringResource(R.string.settings_kandil_sub),
                checked = settings.showKandil,
                onCheckedChange = { on -> actions.update { it.copy(showKandil = on) } },
            )

            KolaySectionTitle(stringResource(R.string.halal_title))
            KolayListRow(
                title = stringResource(R.string.madhhab_title),
                subtitle = stringResource(madhhabName(settings.madhhab)),
                leadingIcon = KolayIcons.Book,
                onClick = { sheet = "madhhab" },
            )
            KolayListRow(
                title = stringResource(R.string.settings_ai_key),
                subtitle = if (hasKey) {
                    stringResource(
                        R.string.settings_ai_key_set,
                        if (settings.provider == LlmProvider.CUSTOM) stringResource(R.string.provider_custom) else settings.provider.label,
                    )
                } else stringResource(R.string.settings_ai_key_missing),
                leadingIcon = KolayIcons.Key,
                leadingAccent = true,
                onClick = actions.setUpKey,
            )
            if (hasKey) {
                KolayListRow(
                    title = stringResource(R.string.settings_ai_key_remove),
                    leadingIcon = KolayIcons.Delete,
                    onClick = actions.removeKey,
                )
            }
        },
    )

    when (sheet) {
        "method" -> ChoiceSheet(stringResource(R.string.settings_method), { sheet = "" }) {
            ChoiceRow(auto, settings.method == null, {
                actions.update { it.copy(method = null) }
                sheet = ""
            })
            CalcMethod.entries.forEach { m ->
                ChoiceRow(stringResource(methodName(m)), settings.method == m, {
                    actions.update { it.copy(method = m) }
                    sheet = ""
                })
            }
        }
        "asr" -> ChoiceSheet(stringResource(R.string.settings_asr), { sheet = "" }) {
            AsrSchool.entries.forEach { a ->
                ChoiceRow(
                    stringResource(if (a == AsrSchool.HANAFI) R.string.asr_hanafi else R.string.asr_standard),
                    settings.asr == a,
                    {
                        actions.update { it.copy(asr = a) }
                        sheet = ""
                    },
                )
            }
        }
        "madhhab" -> MadhhabSheet(settings.madhhab, { sheet = "" }) { m ->
            actions.update { it.copy(madhhab = m) }
            sheet = ""
        }
        "widget" -> ChoiceSheet(stringResource(R.string.settings_widget), { sheet = "" }) {
            WidgetOptions(settings, actions)
        }
    }
}

@Composable
private fun WidgetOptions(settings: PrayerSettings, actions: PrayerSettingsActions) {
    val k = KolayThemeTokens.colors
    val tones = listOf(
        stringResource(R.string.tone_auto),
        stringResource(R.string.tone_light),
        stringResource(R.string.tone_dark),
    )
    var opacity by remember { mutableFloatStateOf(settings.widgetOpacity.toFloat()) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.widget_background), style = MaterialTheme.typography.labelMedium, color = k.ink2)
        KolaySegmentedControl(tones, settings.widgetBackground.ordinal, { i ->
            actions.update { it.copy(widgetBackground = WidgetTone.entries[i]) }
        })
        Text(
            stringResource(R.string.widget_opacity, opacity.toInt()),
            style = MaterialTheme.typography.labelMedium,
            color = k.ink2,
        )
        Slider(
            value = opacity,
            onValueChange = { opacity = it },
            onValueChangeFinished = { actions.update { it.copy(widgetOpacity = opacity.toInt()) } },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(thumbColor = k.primary, activeTrackColor = k.primary, inactiveTrackColor = k.surface2),
        )
        Text(stringResource(R.string.widget_ink), style = MaterialTheme.typography.labelMedium, color = k.ink2)
        KolaySegmentedControl(tones, settings.widgetInk.ordinal, { i ->
            actions.update { it.copy(widgetInk = WidgetTone.entries[i]) }
        })
        KolayPrimaryButton(stringResource(R.string.widget_add), actions.addWidget, Modifier.fillMaxWidth(), icon = KolayIcons.Add)
    }
}
