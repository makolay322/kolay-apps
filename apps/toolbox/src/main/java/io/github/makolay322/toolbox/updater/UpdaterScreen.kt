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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) runner.onResume() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runner.onDestroy()
        }
    }
    LaunchedEffect(Unit) {
        val list = withContext(Dispatchers.IO) { runner.load() }
        runner.setItems(list)
    }
    runner.toast?.let { msg ->
        LaunchedEffect(msg) {
            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
            runner.toast = null
        }
    }
    BackHandler(enabled = runner.browserShowing) { runner.cancelBrowser() }
    BackHandler(enabled = !runner.browserShowing, onBack = onBack)

    val listState = rememberLazyListState()

    Box(modifier = modifier.fillMaxSize().background(k.bg)) {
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
                        runner.items.isEmpty() -> KolayEmptyState(
                            icon = KolayIcons.Download,
                            title = stringResource(R.string.empty_title),
                            message = stringResource(R.string.empty_msg),
                            modifier = Modifier.align(Alignment.Center),
                        )
                        else -> AppList(runner, listState)
                    }
                }
                Column(modifier = Modifier.fillMaxWidth().background(k.surface).padding(16.dp)) {
                    if (runner.running) {
                        KolayTonalButton(
                            text = stringResource(R.string.run_stop),
                            onClick = runner::runOrStop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        KolayPrimaryButton(
                            text = stringResource(R.string.run_check),
                            onClick = runner::runOrStop,
                            icon = KolayIcons.Refresh,
                            enabled = runner.loaded && runner.items.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppList(runner: UpdateRunner, state: LazyListState) {
    val k = KolayThemeTokens.colors
    val on = runner.items.filter { it.tracked }
    val off = runner.items.filter { !it.tracked }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (on.isNotEmpty()) {
            item(key = "h_on") { GroupTitle(stringResource(R.string.group_tracked, on.size)) }
            items(on, key = { it.pkg }) { AppRow(runner, it) }
        }
        if (off.isNotEmpty()) {
            item(key = "h_off") { GroupTitle(stringResource(R.string.group_off, off.size), top = 12.dp) }
            items(off, key = { it.pkg }) { AppRow(runner, it) }
        }
        item(key = "hint") {
            Text(
                stringResource(R.string.hint) + " " + stringResource(R.string.hint_github),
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
private fun AppRow(runner: UpdateRunner, item: AppItem) {
    val k = KolayThemeTokens.colors
    val statusColor: Color = when (item.statusKind) {
        StatusKind.MUTED -> k.ink2
        StatusKind.PRIMARY -> k.primary
        StatusKind.OK -> k.ok
        StatusKind.WARN -> k.warn
        StatusKind.DANGER -> k.danger
    }
    val chipText = when (item.choice) {
        Sources.GITHUB -> stringResource(R.string.chip_github)
        Sources.LITE -> stringResource(R.string.chip_lite)
        else -> stringResource(R.string.chip_mirrors)
    }
    val sourceDesc = stringResource(R.string.cd_source, runner.siteName(item.choice))
    val trackDesc = stringResource(R.string.cd_track, item.label)
    val alpha = if (item.tracked) 1f else 0.55f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(k.surface)
            .clickable { runner.enqueue(item) }
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) {
            Image(
                bitmap = item.icon,
                contentDescription = null,
                modifier = Modifier.size(36.dp).padding(0.dp),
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
