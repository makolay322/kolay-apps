package io.github.makolay322.haber

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens

internal fun thumbnailRequest(context: Context, url: String, dataSaver: Boolean) =
    ImageRequest.Builder(context).data(url).size(192, 192)
        .networkCachePolicy(if (dataSaver) CachePolicy.DISABLED else CachePolicy.ENABLED)
        .build()

@Composable
private fun Thumbnail(url: String, dataSaver: Boolean) {
    val context = LocalContext.current
    val request = remember(context, url, dataSaver) { thumbnailRequest(context, url, dataSaver) }
    val painter = rememberAsyncImagePainter(request, contentScale = ContentScale.Crop)
    if (painter.state is AsyncImagePainter.State.Success) {
        Image(
            painter, null,
            Modifier.padding(end = 8.dp).size(68.dp).clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
internal fun StoryRow(group: StoryGroup, images: Boolean, dataSaver: Boolean, open: () -> Unit, save: () -> Unit) {
    val k = KolayThemeTokens.colors
    val row = group.main
    val count = group.publishers.size
    val saved = group.savedId != null
    Surface(color = k.surface, shape = RoundedCornerShape(16.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = open).heightIn(min = 56.dp)
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (images) group.image?.let { Thumbnail(it, dataSaver) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    row.title, color = if (group.seen) k.ink2 else k.ink,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (group.seen) FontWeight.Normal else FontWeight.SemiBold,
                    maxLines = 4, overflow = TextOverflow.Ellipsis,
                )
                val byline = if (count > 1) stringResource(R.string.source_count, count) else group.publishers.first()
                val status = if (group.seen) " · " + stringResource(R.string.seen) else ""
                Text(
                    byline + " · " + date(row.published) + status, style = MaterialTheme.typography.bodyMedium,
                    color = if (count > 1) k.accentInk else k.ink3,
                )
            }
            Action(KolayIcons.Pin, if (saved) R.string.unsave else R.string.save, saved, save)
        }
    }
}

@Composable
internal fun CompactSwitch(checked: Boolean) {
    val k = KolayThemeTokens.colors
    Switch(
        checked, onCheckedChange = null, modifier = Modifier.scale(0.8f),
        colors = SwitchDefaults.colors(
            checkedTrackColor = k.primary, checkedThumbColor = k.onPrimary,
            uncheckedTrackColor = k.surface2, uncheckedThumbColor = k.ink3, uncheckedBorderColor = k.line,
        ),
    )
}

@Composable
internal fun Sources(
    model: NewsViewModel, feeds: List<Source>, state: LazyListState,
    search: String, onSearch: (String) -> Unit, expanded: List<String>, toggle: (String) -> Unit,
) {
    val k = KolayThemeTokens.colors
    val reasons by model.news.refresh.failures.collectAsStateWithLifecycle()
    val query = normalizedTitle(search.trim())
    val groups = remember(feeds) { feeds.groupBy { it.category } }
    val labels = groups.keys.associateWith { categoryLabel(it) }
    val matches = remember(groups, labels, query) {
        groups.mapValues { (category, group) ->
            if (query in normalizedTitle(labels.getValue(category))) group
            else group.filter { query in normalizedTitle(it.name + " " + it.url.substringAfter("://").substringBefore('/')) }
        }.filterValues { it.isNotEmpty() }
    }
    LaunchedEffect(query) { if (query.isNotEmpty()) state.scrollToItem(0) }
    val enabledCount = remember(feeds) { feeds.count { it.enabled } }
    Column(Modifier.padding(horizontal = 12.dp)) {
        OutlinedTextField(
            search, { onSearch(it.take(96)) }, Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.search_sources)) },
            leadingIcon = { KolayIcon(KolayIcons.Search, null) },
            trailingIcon = if (search.isEmpty()) null else {{
                Action(KolayIcons.Close, R.string.close) { onSearch("") }
            }},
            singleLine = true, shape = RoundedCornerShape(16.dp),
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = k.line, focusedBorderColor = k.primary),
        )
        if (feeds.isNotEmpty()) {
            Text(
                stringResource(R.string.sources_active_count, enabledCount, feeds.size),
                style = MaterialTheme.typography.bodySmall,
                color = k.ink3,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
            )
        }
        if (matches.isEmpty() && query.isNotEmpty()) {
            Text(stringResource(R.string.no_sources), Modifier.padding(12.dp), color = k.ink2)
        }
        LazyColumn(state = state, contentPadding = PaddingValues(vertical = 8.dp)) {
            matches.forEach { (category, results) ->
                val label = labels.getValue(category)
                val group = groups.getValue(category)
                val count = group.count { it.enabled }
                val open = query.isNotEmpty() || category in expanded
                item(category) {
                    Surface(color = k.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).clickable(enabled = query.isEmpty()) { toggle(category) }
                                    .heightIn(min = 56.dp).padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                KolayIcon(
                                    KolayIcons.Forward, null, Modifier.rotate(if (open) 90f else 0f),
                                    tint = if (open) k.primary else k.ink3,
                                )
                                Text(label, Modifier.weight(1f), color = k.ink, style = MaterialTheme.typography.titleMedium)
                                if (group.any { it.enabled && it.failed }) KolayIcon(KolayIcons.Warning, null, tint = k.warn)
                                Text("$count/${group.size}", color = k.ink2, style = MaterialTheme.typography.bodyMedium)
                            }
                            Box(
                                Modifier.toggleable(count > 0, role = Role.Switch) { model.selectGroup(category, it) }
                                    .semantics { contentDescription = label }
                                    .heightIn(min = 56.dp).padding(end = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) { CompactSwitch(count > 0) }
                        }
                    }
                }
                if (open) items(results, key = { it.url }) { source ->
                    Row(
                        Modifier.fillMaxWidth().toggleable(source.enabled, role = Role.Switch) { model.select(source, it) }
                            .heightIn(min = 56.dp).padding(start = 24.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(source.name, color = k.ink, style = MaterialTheme.typography.bodyLarge)
                            val status = when {
                                source.failed -> listOfNotNull(
                                    stringResource(R.string.failed, date(source.checked)),
                                    when (val reason = reasons[source.url]) {
                                        "Timeout" -> stringResource(R.string.timeout)
                                        else -> reason
                                    }
                                ).joinToString(" · ")
                                source.checked == 0L -> source.url.substringAfter("://").substringBefore('/').removePrefix("www.")
                                else -> stringResource(R.string.checked, date(source.checked))
                            }
                            Text(status, style = MaterialTheme.typography.bodySmall, color = if (source.failed) k.warn else k.ink3)
                        }
                        CompactSwitch(source.enabled)
                    }
                }
            }
        }
    }
}
