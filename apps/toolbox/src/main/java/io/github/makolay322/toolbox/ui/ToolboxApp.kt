package io.github.makolay322.toolbox.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomBar
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolayNavItem
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.toolbox.R
import io.github.makolay322.toolbox.updater.UpdaterScreen

private const val TAB_TOOLS = "tools"
private const val TAB_SETTINGS = "settings"

@Composable
fun ToolboxApp(
    activity: Activity,
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
) {
    val k = KolayThemeTokens.colors
    var tab by rememberSaveable { mutableStateOf(TAB_TOOLS) }
    var openTool by rememberSaveable { mutableStateOf<String?>(null) }

    // A tool takes the whole screen (no bottom bar) and goes back to the list.
    when (openTool) {
        Tools.PHOTOS -> return ToolPage(R.string.photos, { openTool = null }) { PhotoScreen() }
        Tools.YOUTUBE -> return ToolPage(R.string.youtube, { openTool = null }) { YoutubeScreen() }
        Tools.UPDATER -> {
            UpdaterScreen(activity = activity, onBack = { openTool = null })
            return
        }
    }

    val navItems = listOf(
        KolayNavItem(TAB_TOOLS, stringResource(R.string.nav_tools), KolayIcons.Menu),
        KolayNavItem(TAB_SETTINGS, stringResource(R.string.nav_settings), KolayIcons.Settings),
    )

    Scaffold(
        containerColor = k.bg,
        bottomBar = { KolayBottomBar(items = navItems, selectedId = tab, onSelect = { tab = it }) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().background(k.bg).padding(innerPadding)) {
            when (tab) {
                TAB_TOOLS -> ToolList(onOpen = { openTool = it })
                TAB_SETTINGS -> ToolboxSettingsScreen(
                    appearance = appearance,
                    onSelectPreset = onSelectPreset,
                    onSelectDarkMode = onSelectDarkMode,
                    currentLanguageTag = currentLanguageTag,
                    onSelectLanguage = onSelectLanguage,
                )
            }
        }
    }
}

@Composable
private fun ToolList(onOpen: (String) -> Unit) {
    val k = KolayThemeTokens.colors
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.tools_heading),
            style = MaterialTheme.typography.headlineSmall,
            color = k.ink,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        for (tool in Tools.all) {
            KolayListRow(
                title = stringResource(tool.titleRes),
                subtitle = stringResource(tool.subtitleRes),
                leadingIcon = tool.icon,
                leadingAccent = true,
                onClick = { onOpen(tool.id) },
            )
        }
    }
}
