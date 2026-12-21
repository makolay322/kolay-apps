package io.github.makolay322.haber

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource as label
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.icons.*
import kotlinx.coroutines.*

@Composable
internal fun Sources(reader: Reader, directory: List<Source>, revision: Int, close: () -> Unit, open: (String) -> Unit) {
    val prefs = reader.prefs
    val folders = remember(directory, revision) { prefs.ordered("folders", directory.filter { it.category }) }
    var folder by remember { mutableStateOf("") }
    var sorting by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Source?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val feeds = remember(folder, directory, revision) {
        prefs.ordered("feeds", directory.filter { !it.category && (folder.isBlank() || it.folder == folder) })
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Action(KolayIcons.Back, R.string.back, click = close)
            Text(label(R.string.sources), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            Action(KolayIcons.Rotate, R.string.order, sorting) { sorting = !sorting; folder = "" }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed) Text(label(R.string.edit_error), color = colors.danger)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KolayPrimaryButton(label(R.string.add_feed), { edit = Source("", "", folder) }, icon = KolayIcons.Add, enabled = !busy)
            TextButton({ edit = Source(LABEL, "") }, enabled = !busy) { Text(label(R.string.add_folder)) }
        }
        if (!sorting) Choices(null, listOf(label(R.string.all)) + folders.map { it.name },
            folders.indexOfFirst { it.id == folder } + 1) { folder = folders.getOrNull(it - 1)?.id.orEmpty() }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                TextButton(onClick = { open(ALL) }) { Text(label(R.string.latest)) }
            }
            for ((group, rows) in listOf("folders" to folders, "feeds" to feeds)) {
                item { KolaySectionTitle(label(if (group == "folders") R.string.category else R.string.sources)) }
                itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surface)
                        .clickable { open(row.id) }.padding(start = 14.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        KolayIcon(if (row.category) KolayIcons.Folder else KolayIcons.Document, null,
                            tint = if (row.category || prefs.flag("feature" + row.id)) colors.accentInk else colors.ink2)
                        Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                            Text(row.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium)
                            if (row.folder.isNotEmpty()) Text(row.folder.removePrefix(LABEL),
                                style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                        }
                        if (sorting) {
                            for (delta in listOf(-1, 1)) IconButton({
                                prefs.move(group, rows, index, delta)
                            }, enabled = index + delta in rows.indices) {
                                KolayIcon(KolayIcons.Forward, label(if (delta < 0) R.string.up else R.string.down),
                                    Modifier.rotate(delta * 90f), tint = if (index + delta in rows.indices) colors.ink else colors.surface2)
                            }
                        } else if (!busy) Action(KolayIcons.Edit, R.string.edit) { edit = row }
                    }
                }
            }
        }
    }
    edit?.let { selected ->
        Editor(selected, folders, prefs, { edit = null }) { change ->
            edit = null
            failed = false
            if (change != null) scope.launch {
                busy = true
                try {
                    withContext(Dispatchers.IO) { reader.edit(change) }
                    folder = ""
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { failed = true }
                finally { busy = false }
            }
        }
    }
}

@Composable
private fun Editor(row: Source, folders: List<Source>, prefs: Preferences, dismiss: () -> Unit, save: (Edit?) -> Unit) {
    val new = row.id.isBlank() || row.id == LABEL
    var name by remember { mutableStateOf(row.name) }
    var link by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf(row.folder) }
    var confirm by remember { mutableStateOf(false) }
    var layout by remember { mutableIntStateOf(prefs.number("layout" + row.id, -1)) }
    var length by remember { mutableIntStateOf(prefs.number("length" + row.id, -1)) }
    var feature by remember { mutableStateOf(prefs.flag("feature" + row.id)) }
    var silent by remember { mutableStateOf(prefs.flag("silent" + row.id)) }
    if (confirm) {
        Confirm(if (row.category) R.string.confirm_folder else R.string.confirm_feed, R.string.delete,
            { confirm = false }) {
            save(if (row.category) categoryEdit(row.id, null) else subscription("unsubscribe", row.id))
        }
        return
    }
    KolayBottomSheet(onDismiss = dismiss) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val title = if (!new) R.string.edit else if (row.category) R.string.add_folder else R.string.add_feed
            Text(label(title), style = MaterialTheme.typography.headlineSmall)
            if (new && !row.category) Field(R.string.url, link) { link = it }
            Field(R.string.title, name) { name = it }
            if (!row.category) {
                val choices = if (new) listOf(Source("", label(R.string.inherit))) + folders else folders
                Choices(R.string.category, choices.map { it.name }, choices.indexOfFirst { it.id == folder }) {
                    folder = choices[it].id
                }
                if (!new) {
                    Choices(R.string.layout, listOf(label(R.string.inherit)) + layoutLabels(), layout + 1) { layout = it - 1 }
                    Choices(R.string.reading, listOf(label(R.string.inherit), label(R.string.full), label(R.string.brief)),
                        length + 1) { length = it - 1 }
                    KolaySwitchRow(label(R.string.feature), feature, { feature = it })
                    KolaySwitchRow(label(R.string.silent), silent, { silent = it })
                }
            }
            val valid = when {
                row.category -> name.isNotBlank() && folders.none { it.name.equals(name.trim(), true) && it.id != row.id }
                new -> safeLink(link.trim()) != null
                else -> name.isNotBlank()
            }
            KolayPrimaryButton(label(R.string.apply), {
                when {
                    row.category -> save(categoryEdit(row.id.takeUnless { new }, name.trim()))
                    new -> save(subscription("subscribe", "feed/" + safeLink(link.trim()), name, folder))
                    else -> {
                        prefs.set("layout" + row.id, layout)
                        prefs.set("length" + row.id, length)
                        prefs.set("feature" + row.id, feature)
                        prefs.set("silent" + row.id, silent)
                        save(if (name.trim() == row.name && row.folder == folder) null
                            else subscription("edit", row.id, name, folder))
                    }
                }
            }, Modifier.fillMaxWidth(), enabled = valid)
            if (!new) TextButton(onClick = { confirm = true }) { Text(label(R.string.delete), color = colors.danger) }
        }
    }
}
