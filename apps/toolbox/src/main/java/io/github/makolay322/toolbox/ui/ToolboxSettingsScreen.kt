package io.github.makolay322.toolbox.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.core.update.SelfUpdater
import io.github.makolay322.toolbox.BuildConfig
import io.github.makolay322.toolbox.R

@Composable
fun ToolboxSettingsScreen(
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var autoUpdate by remember { mutableStateOf(SelfUpdater.isAutoUpdateEnabled(context)) }

    SettingsScaffold(
        showResolvedLanguage = true,
        appearance = appearance,
        onSelectPreset = onSelectPreset,
        onSelectDarkMode = onSelectDarkMode,
        currentLanguageTag = currentLanguageTag,
        onSelectLanguage = onSelectLanguage,
        versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        privacySummary = stringResource(R.string.privacy_text) + " " + stringResource(R.string.privacy_github) + " " + stringResource(R.string.youtube_privacy),
        licensesText = stringResource(R.string.licenses_text),
        autoUpdateEnabled = autoUpdate,
        onToggleAutoUpdate = { enabled ->
            autoUpdate = enabled
            SelfUpdater.setAutoUpdateEnabled(context, enabled)
        },
        modifier = modifier,
        extraAppSection = { GeminiSettings() },
    )
}
