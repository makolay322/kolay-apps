package io.github.makolay322.toolbox.updater

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySegmentedControl
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.toolbox.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun UpdaterScreen(activity: Activity, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val k = KolayThemeTokens.colors
    val runner = remember { UpdateRunner(activity) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by rememberSaveable { mutableStateOf(UpdaterTab.KOLAY) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) runner.onResume() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runner.onDestroy()
        }
    }
    LaunchedEffect(Unit) {
        val res = withContext(Dispatchers.IO) { runner.load() }
        runner.applyLoad(res)
    }
    runner.toast?.let { msg ->
        LaunchedEffect(msg) {
            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
            runner.toast = null
        }
    }
    BackHandler(enabled = runner.browserShowing) { runner.cancelBrowser() }
    BackHandler(enabled = !runner.browserShowing, onBack = onBack)

    val kolayListState = rememberLazyListState()
    val otherListState = rememberLazyListState()
    val canCheck = runner.loaded && when (selectedTab) {
        UpdaterTab.KOLAY -> runner.kolayItems.any { it.installed }
        UpdaterTab.OTHER -> runner.otherItems.isNotEmpty()
    }

    Box(modifier = modifier.fillMaxSize().background(k.bg).safeDrawingPadding()) {
        // The WebView stays attached at full size, underneath, so pages render while it is invisible; when a site needs the
        // user it is shown under a banner with a cancel button and the tool content is taken out of the way.
        Column(modifier = Modifier.fillMaxSize()) {
            if (runner.browserShowing) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        runner.browserMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = k.ink,
                        modifier = Modifier.weight(1f),
                    )
                    KolayTonalButton(text = stringResource(R.string.action_cancel), onClick = runner::cancelBrowser)
                }
            }
            AndroidView(
                factory = { runner.browser.view() },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
        if (!runner.browserShowing) {
            Column(modifier = Modifier.fillMaxSize().background(k.bg)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val backDesc = stringResource(R.string.back)
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack)
                            .semantics { contentDescription = backDesc },
                        contentAlignment = Alignment.Center,
                    ) { KolayIcon(KolayIcons.Back, null, size = 24.dp) }
                    Column(modifier = Modifier.padding(start = 4.dp)) {
                        Text(stringResource(R.string.updater_title), style = MaterialTheme.typography.titleLarge, color = k.ink)
                        Text(stringResource(R.string.updater_sub), style = MaterialTheme.typography.bodySmall, color = k.ink2)
                    }
                }
                KolaySegmentedControl(
                    options = listOf(stringResource(R.string.tab_kolay), stringResource(R.string.tab_other)),
                    selectedIndex = if (selectedTab == UpdaterTab.KOLAY) 0 else 1,
                    onSelect = { idx -> selectedTab = if (idx == 0) UpdaterTab.KOLAY else UpdaterTab.OTHER },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        !runner.loaded -> Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(color = k.primary)
                            Text(
                                stringResource(R.string.loading_apps),
                                style = MaterialTheme.typography.bodyMedium,
                                color = k.ink2,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                        selectedTab == UpdaterTab.KOLAY -> {
                            if (runner.kolayItems.isEmpty()) {
                                val err = runner.catalogError
                                KolayEmptyState(
                                    icon = KolayIcons.Download,
                                    title = if (err != null) stringResource(R.string.catalog_error) else stringResource(R.string.empty_title),
                                    message = err ?: stringResource(R.string.hint_kolay),
                                    actionLabel = if (err != null) stringResource(R.string.action_retry) else null,
                                    onAction = if (err != null) runner::retryCatalog else null,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            } else {
                                KolayAppList(runner, kolayListState)
                            }
                        }
                        runner.otherItems.isEmpty() -> KolayEmptyState(
                            icon = KolayIcons.Download,
                            title = stringResource(R.string.empty_title),
                            message = stringResource(R.string.empty_msg),
                            modifier = Modifier.align(Alignment.Center),
                        )
                        else -> OtherAppList(runner, otherListState)
                    }
                }
                Column(modifier = Modifier.fillMaxWidth().background(k.surface).padding(16.dp)) {
                    if (runner.running) {
                        KolayTonalButton(
                            text = stringResource(R.string.run_stop),
                            onClick = { runner.runOrStop(selectedTab) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        KolayPrimaryButton(
                            text = stringResource(R.string.run_check),
                            onClick = { runner.runOrStop(selectedTab) },
                            icon = KolayIcons.Refresh,
                            enabled = canCheck,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KolayAppList(runner: UpdateRunner, state: LazyListState) {
    val k = KolayThemeTokens.colors
    val installed = runner.kolayItems.filter { it.installed }
    val available = runner.kolayItems.filter { !it.installed }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (runner.catalogError != null) {
            item(key = "catalog_err") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(k.surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        stringResource(R.string.catalog_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = k.warn,
                        modifier = Modifier.weight(1f),
                    )
                    KolayTonalButton(
                        text = stringResource(R.string.action_retry),
                        onClick = runner::retryCatalog,
                        enabled = !runner.retryingCatalog && !runner.running,
                    )
                }
            }
        }
        if (installed.isNotEmpty()) {
            item(key = "h_inst") { GroupTitle(stringResource(R.string.group_installed, installed.size)) }
            items(installed, key = { it.pkg }) { KolayAppRow(runner, it) }
        }
        if (available.isNotEmpty()) {
            item(key = "h_avail") {
                GroupTitle(
                    stringResource(R.string.group_available, available.size),
                    top = if (installed.isNotEmpty()) 12.dp else 0.dp,
                )
            }
            items(available, key = { it.pkg }) { KolayAppRow(runner, it) }
        }
        item(key = "hint_kolay") {
            Text(
                stringResource(R.string.hint_kolay),
                style = MaterialTheme.typography.bodySmall,
                color = k.ink2,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun KolayAppRow(runner: UpdateRunner, item: AppItem) {
    val k = KolayThemeTokens.colors
    val statusColor = statusColorOf(item.statusKind)
    val icon = item.icon

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(k.surface)
            .clickable { if (item.installed) runner.enqueue(item) else runner.installKolay(item) }
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(k.primarySoft),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(KolayIcons.Download, null, size = 20.dp, tint = k.onPrimarySoft)
            }
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                item.label,
                style = MaterialTheme.typography.bodyLarge,
                color = k.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.statusText ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!item.installed) {
            KolayTonalButton(
                text = stringResource(R.string.action_install),
                onClick = { runner.installKolay(item) },
                enabled = !item.busy,
            )
        }
    }
}

@Composable
private fun OtherAppList(runner: UpdateRunner, state: LazyListState) {
    val k = KolayThemeTokens.colors
    val on = runner.otherItems.filter { it.tracked }
    val off = runner.otherItems.filter { !it.tracked }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (on.isNotEmpty()) {
            item(key = "h_on") { GroupTitle(stringResource(R.string.group_tracked, on.size)) }
            items(on, key = { it.pkg }) { OtherAppRow(runner, it) }
        }
        if (off.isNotEmpty()) {
            item(key = "h_off") { GroupTitle(stringResource(R.string.group_off, off.size), top = 12.dp) }
            items(off, key = { it.pkg }) { OtherAppRow(runner, it) }
        }
        item(key = "hint") {
            Text(
                stringResource(R.string.hint),
                style = MaterialTheme.typography.bodySmall,
                color = k.ink2,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun GroupTitle(text: String, top: androidx.compose.ui.unit.Dp = 0.dp) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = KolayThemeTokens.colors.ink2,
        modifier = Modifier.padding(start = 4.dp, top = top, bottom = 4.dp),
    )
}

@Composable
private fun OtherAppRow(runner: UpdateRunner, item: AppItem) {
    val k = KolayThemeTokens.colors
    val statusColor = statusColorOf(item.statusKind)
    val chipText = when (item.choice) {
        Sources.LITE -> stringResource(R.string.chip_lite)
        else -> stringResource(R.string.chip_mirrors)
    }
    val sourceDesc = stringResource(R.string.cd_source, runner.siteName(item.choice))
    val trackDesc = stringResource(R.string.cd_track, item.label)
    val alpha = if (item.tracked) 1f else 0.55f
    val icon = item.icon

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(k.surface)
            .clickable { runner.enqueue(item) }
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                alpha = alpha,
            )
        } else {
            Box(Modifier.size(36.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                item.label,
                style = MaterialTheme.typography.bodyLarge,
                color = k.ink.copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.statusText ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 48.dp)
                .clip(CircleShape)
                .clickable { runner.toggleSource(item) }
                .semantics { contentDescription = sourceDesc },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                chipText,
                style = MaterialTheme.typography.labelMedium,
                color = k.onPrimarySoft,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(k.primarySoft)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        Switch(
            checked = item.tracked,
            onCheckedChange = { runner.setTracked(item, it) },
            modifier = Modifier.semantics { contentDescription = trackDesc },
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
private fun statusColorOf(kind: StatusKind): Color {
    val k = KolayThemeTokens.colors
    return when (kind) {
        StatusKind.MUTED -> k.ink2
        StatusKind.PRIMARY -> k.primary
        StatusKind.OK -> k.ok
        StatusKind.WARN -> k.warn
        StatusKind.DANGER -> k.danger
    }
}
