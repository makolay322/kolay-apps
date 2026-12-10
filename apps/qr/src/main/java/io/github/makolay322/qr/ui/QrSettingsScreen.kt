package io.github.makolay322.qr.ui

import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.qr.BuildConfig
import io.github.makolay322.qr.QrTileService
import io.github.makolay322.qr.R
import io.github.makolay322.qr.update.UpdateBridge

@Composable
fun QrSettingsScreen(
    activity: Activity?,
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    updateBridge: UpdateBridge,
    modifier: Modifier = Modifier,
) {
    val tileAddedMsg = stringResource(R.string.qs_tile_added)
    val tileAlreadyMsg = stringResource(R.string.qs_tile_already_added)
    val tileLabel = stringResource(R.string.qs_tile_label)

    SettingsScaffold(
        appearance = appearance,
        onSelectPreset = onSelectPreset,
        onSelectDarkMode = onSelectDarkMode,
        currentLanguageTag = currentLanguageTag,
        onSelectLanguage = onSelectLanguage,
        versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        privacySummary = stringResource(R.string.qr_privacy_text),
        licensesText = stringResource(R.string.qr_licenses_text),
        modifier = modifier,
        extraAppSection = {
            if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                KolayListRow(
                    title = stringResource(R.string.qs_tile_add_title),
                    subtitle = stringResource(R.string.qs_tile_add_sub),
                    leadingIcon = KolayIcons.Qr,
                    leadingAccent = true,
                    onClick = {
                        requestQuickTile(activity, tileLabel, tileAddedMsg, tileAlreadyMsg)
                    },
                )
            }
            if (activity != null && updateBridge.isSupported) {
                updateBridge.SettingsUpdateRow(activity = activity)
            }
        },
    )
}

private fun requestQuickTile(
    activity: Activity,
    tileLabel: String,
    addedMsg: String,
    alreadyMsg: String,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    runCatching {
        val sbm = activity.getSystemService(StatusBarManager::class.java) ?: return
        sbm.requestAddTileService(
            ComponentName(activity, QrTileService::class.java),
            tileLabel,
            Icon.createWithResource(activity, R.drawable.ic_qr_tile),
            activity.mainExecutor,
        ) { result ->
            when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                    Toast.makeText(activity, addedMsg, Toast.LENGTH_SHORT).show()
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                    Toast.makeText(activity, alreadyMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
