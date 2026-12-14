package io.github.makolay322.hub.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomBar
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.components.KolayNavItem
import io.github.makolay322.core.ui.components.KolaySheetContent
import io.github.makolay322.core.ui.components.KolaySwitchRow
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.hub.AppStatus
import io.github.makolay322.hub.CatalogApp
import io.github.makolay322.hub.IconCache
import io.github.makolay322.hub.BuildConfig
import io.github.makolay322.hub.HubRow
import io.github.makolay322.hub.HubUiState
import io.github.makolay322.hub.R

private const val TAB_APPS = "apps"
private const val TAB_SETTINGS = "settings"

@Composable
fun HubApp(
    activity: Activity,
    state: HubUiState,
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onRequestInstall: (HubRow) -> Unit,
    onConfirmInstall: () -> Unit,
    onDismissConfirm: () -> Unit,
    onMessageShown: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    var tab by rememberSaveable { mutableStateOf(TAB_APPS) }

    val navItems = listOf(
        KolayNavItem(TAB_APPS, stringResource(R.string.nav_apps), KolayIcons.Download),
        KolayNavItem(TAB_SETTINGS, stringResource(R.string.nav_settings), KolayIcons.Settings),
    )

    Scaffold(
        containerColor = k.bg,
        bottomBar = { KolayBottomBar(items = navItems, selectedId = tab, onSelect = { tab = it }) },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().background(k.bg).padding(innerPadding)) {
            when (tab) {
                TAB_APPS -> AppsScreen(
                    state = state,
                    onRefresh = onRefresh,
                    onInstall = onRequestInstall,
                    onOpen = { row ->
                        activity.packageManager.getLaunchIntentForPackage(row.app.packageName)
                            ?.let { runCatching { activity.startActivity(it) } }
                    },
                )
                else -> SettingsScaffold(
                    showResolvedLanguage = true,
                    appearance = appearance,
                    onSelectPreset = onSelectPreset,
                    onSelectDarkMode = onSelectDarkMode,
                    currentLanguageTag = currentLanguageTag,
                    onSelectLanguage = onSelectLanguage,
                    versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    privacySummary = stringResource(R.string.hub_privacy_text),
                    licensesText = stringResource(R.string.hub_licenses_text),
                    extraAppSection = {
                        KolaySwitchRow(
                            title = stringResource(R.string.hub_auto_update_title),
                            subtitle = stringResource(R.string.hub_auto_update_desc),
                            checked = state.autoUpdate,
                            onCheckedChange = onAutoUpdateChange,
                            leadingIcon = KolayIcons.Download,
                        )
                    },
                )
            }
        }
    }

    val pending = state.confirm
    if (pending != null) {
        val updating = pending.status == AppStatus.UPDATE_AVAILABLE
        KolayBottomSheet(onDismiss = onDismissConfirm) {
            KolaySheetContent(
                title = stringResource(
                    if (updating) R.string.hub_sheet_update_title else R.string.hub_sheet_install_title,
                    pending.app.name,
                    pending.app.versionName,
                ),
                body = stringResource(R.string.hub_sheet_body),
                confirmLabel = stringResource(if (updating) R.string.hub_update else R.string.hub_install),
                dismissLabel = stringResource(R.string.hub_cancel),
                onConfirm = {
                    if (!ensureInstallPermission(activity)) onDismissConfirm() else onConfirmInstall()
                },
                onDismiss = onDismissConfirm,
                icon = KolayIcons.Download,
            )
        }
    }

    val text = state.message
    LaunchedEffect(text) {
        if (text != null) {
            Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
            onMessageShown()
        }
    }
}

internal fun installPermissionIntent(activity: Activity) =
    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))

/** Sends the user to the "install unknown apps" switch for Hub when needed; returns true if ready. */
private fun ensureInstallPermission(activity: Activity): Boolean {
    if (activity.packageManager.canRequestPackageInstalls()) return true
    Toast.makeText(activity, activity.getString(R.string.hub_allow_unknown), Toast.LENGTH_LONG).show()
    runCatching {
        activity.startActivity(installPermissionIntent(activity))
    }
    return false
}

@Composable
fun AppsScreen(
    state: HubUiState,
    onRefresh: () -> Unit,
    onInstall: (HubRow) -> Unit,
    onOpen: (HubRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    val minCell = 300.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(modifier.fillMaxSize().background(k.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.hub_title), style = MaterialTheme.typography.headlineSmall, color = k.ink)
            KolayTonalButton(
                text = stringResource(if (state.loading) R.string.hub_loading else R.string.hub_refresh),
                onClick = onRefresh,
                icon = KolayIcons.Refresh,
                enabled = !state.loading,
            )
        }
        val error = state.error
        if (error != null && state.rows.isNotEmpty()) {
            RefreshErrorBanner(
                if (state.offline) stringResource(R.string.hub_offline_cached)
                else stringResource(R.string.hub_refresh_failed, error),
            )
        }
        when {
            state.rows.isEmpty() && error != null -> KolayEmptyState(
                icon = KolayIcons.Warning,
                title = stringResource(R.string.hub_error_title),
                message = if (state.offline) stringResource(R.string.hub_offline_body) else error,
                actionLabel = stringResource(R.string.hub_retry),
                onAction = onRefresh,
            )
            state.rows.isEmpty() && state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val label = stringResource(R.string.hub_loading)
                CircularProgressIndicator(
                    color = k.primary,
                    trackColor = k.surface2,
                    modifier = Modifier.testTag("catalogLoading").semantics { contentDescription = label },
                )
            }
            state.rows.isEmpty() -> KolayEmptyState(
                icon = KolayIcons.Info,
                title = stringResource(R.string.hub_empty_title),
                message = stringResource(R.string.hub_empty_body),
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minCell),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.rows, key = { it.app.packageName }) { row ->
                    AppTile(
                        row = row,
                        working = state.workingPackage == row.app.packageName,
                        anyWorking = state.workingPackage != null,
                        onInstall = { onInstall(row) },
                        onOpen = { onOpen(row) },
                    )
                }
            }
        }
    }
}

/** Shown above a cached list when the latest refresh failed, so stale data is not mistaken for current. */
@Composable
private fun RefreshErrorBanner(text: String) {
    val k = KolayThemeTokens.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp))
            .background(k.surface2).padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KolayIcon(spec = KolayIcons.Warning, contentDescription = null, tint = k.warn, size = 18.dp)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = k.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(
    row: HubRow,
    working: Boolean,
    anyWorking: Boolean,
    onInstall: () -> Unit,
    onOpen: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    val installed = row.status != AppStatus.NOT_INSTALLED
    val canOpen = installed && !row.isSelf
    val needsInstall = row.status != AppStatus.UP_TO_DATE
    val shape = RoundedCornerShape(20.dp)
    val tap: () -> Unit = {
        when {
            !row.compatible || (anyWorking && needsInstall) -> Unit
            needsInstall -> onInstall()
            canOpen -> onOpen()
        }
    }
    val action = when {
        !row.compatible -> stringResource(R.string.hub_needs_android, row.app.minSdkLabel())
        working -> stringResource(R.string.hub_working)
        !installed -> stringResource(R.string.hub_install)
        needsInstall -> stringResource(R.string.hub_update)
        canOpen -> stringResource(R.string.hub_open)
        else -> stringResource(R.string.hub_status_current)
    }
    Row(
        Modifier.fillMaxWidth().clip(shape).background(k.surface)
            .combinedClickable(
                enabled = row.compatible && (canOpen || (needsInstall && !anyWorking)),
                onClick = tap,
                onLongClick = { if (canOpen) onOpen() },
                onLongClickLabel = if (canOpen) stringResource(R.string.hub_open) else null,
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(row.app, size = 48.dp, dim = !row.compatible)
        Column(Modifier.weight(1f)) {
            Text(
                row.app.name.removePrefix("Kolay").trimStart(' ', '-').ifEmpty { row.app.name },
                style = MaterialTheme.typography.titleMedium, color = k.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                row.app.description.ifBlank { row.app.name }.replace('\n', ' '),
                style = MaterialTheme.typography.bodySmall, color = k.ink2,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (installed) stringResource(R.string.hub_installed_ver, row.installedName ?: row.installedCode.toString())
                else stringResource(R.string.hub_status_not_installed),
                style = MaterialTheme.typography.labelSmall, color = k.ink3,
            )
        }
        Column(Modifier.widthIn(max = 100.dp), horizontalAlignment = Alignment.End) {
            if (needsInstall) {
                KolayIcon(
                    spec = if (installed) KolayIcons.Refresh else KolayIcons.Download,
                    contentDescription = if (installed) stringResource(R.string.hub_status_update) else null,
                    tint = if (installed) k.warn else k.ink3, size = 18.dp,
                )
            }
            Text(action, style = MaterialTheme.typography.labelLarge, color = if (working || !row.compatible) k.ink3 else k.ink)
        }
    }
}

private fun io.github.makolay322.hub.CatalogApp.minSdkLabel(): String = when (minSdk) {
    24 -> "7.0"; 26 -> "8.0"; 27 -> "8.1"; 28 -> "9"; 29 -> "10"; 30 -> "11"; 31 -> "12"; 32 -> "12L"; 33 -> "13"
    34 -> "14"; 35 -> "15"; 36 -> "16"
    else -> "API $minSdk"
}

/** Rounded-square app icon from the disk cache; the first letter of the name while it is missing. */
@Composable
private fun AppIcon(app: CatalogApp, size: Dp, dim: Boolean = false) {
    val k = KolayThemeTokens.colors
    val ctx = LocalContext.current.applicationContext
    val bitmap by produceState(IconCache.peek(app), app.iconUrl) {
        IconCache.load(ctx, app)?.let { value = it }
    }
    val shape = RoundedCornerShape(size / 4)
    Box(Modifier.size(size).testTag("appIcon").alpha(if (dim) 0.4f else 1f).clip(shape).background(k.surface2), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bitmap = bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize())
        } else {
            val name = app.name.removePrefix("Kolay").trim().ifEmpty { app.name }
            Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = k.ink2)
        }
    }
}
