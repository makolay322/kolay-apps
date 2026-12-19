package io.github.makolay322.haber

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIconSpec
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreferences
import io.github.makolay322.core.update.SelfUpdateConfig
import io.github.makolay322.core.update.SelfUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import io.github.makolay322.core.ui.R as CoreR

class MainActivity : AppCompatActivity() {
    private val appearance by lazy { ThemePreferences(this).state.value }
    private val model by viewModels<NewsViewModel>()
    private val updateConfig = SelfUpdateConfig(
        repoOwner = BuildConfig.UPDATE_REPO_OWNER,
        repoName = BuildConfig.UPDATE_REPO_NAME,
        tagPrefix = BuildConfig.UPDATE_TAG_PREFIX,
        publicKeyB64 = BuildConfig.UPDATE_PUBKEY_B64,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SelfUpdater.checkOnLaunch(this, updateConfig)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { model.refreshWhileVisible() }
        }
        setContent {
            KolayTheme(appearance.preset, appearance.darkMode) {
                Surface(Modifier.fillMaxSize(), color = KolayThemeTokens.colors.bg) {
                    Reader(model) { startActivity(Intent(this, SettingsActivity::class.java)) }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        SelfUpdater.onResume(this)
    }

    override fun onRestart() {
        super.onRestart()
        if (appearance != ThemePreferences(this).state.value) recreate()
    }
}

@Composable
internal fun Action(icon: KolayIconSpec, label: Int, active: Boolean = false, click: () -> Unit) {
    IconButton(onClick = click) {
        val k = KolayThemeTokens.colors
        KolayIcon(icon, stringResource(label), size = 26.dp, tint = if (active) k.accentInk else k.primary, accentActive = active)
    }
}

@Composable
private fun Reader(model: NewsViewModel, settings: () -> Unit) {
    val k = KolayThemeTokens.colors
    val feeds by model.sources.collectAsStateWithLifecycle()
    val filters by model.filters.collectAsStateWithLifecycle()
    val refreshing by model.news.refresh.refreshing.collectAsStateWithLifecycle()
    val headlines by model.headlines.collectAsStateWithLifecycle()
    var sources by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var sourceQuery by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }
    val images by model.news.images.collectAsStateWithLifecycle()
    val dataSaver by model.news.dataSaver.collectAsStateWithLifecycle()
    val feedState = rememberLazyGridState()
    val savedState = rememberLazyGridState()
    val sourcesState = rememberLazyListState()
    val list = if (filters.favorites) savedState else feedState
    val scope = rememberCoroutineScope()
    val tab = if (sources) "sources" else if (filters.favorites) "saved" else "feed"
    fun closeSearch() {
        model.filter(filters.copy(query = ""))
        searching = false
    }
    BackHandler(selected != null || sources || searching || filters.favorites) {
        when {
            selected != null -> selected = null
            sources && sourceQuery.isNotEmpty() -> sourceQuery = ""
            sources -> sources = false
            searching -> closeSearch()
            else -> model.filter(filters.copy(favorites = false))
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        val id = selected
        if (id != null) {
            Details(model, id, filters.favorites) { selected = null }
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val label = when (tab) {
                "sources" -> R.string.sources
                "saved" -> R.string.saved
                else -> R.string.app_name
            }
            Text(stringResource(label), Modifier.weight(1f), k.ink, style = MaterialTheme.typography.headlineSmall)
            if (!sources) {
                Action(if (searching) KolayIcons.Close else KolayIcons.Search, if (searching) R.string.close else R.string.search) {
                    if (searching) closeSearch() else searching = true
                }
            }
            if (refreshing) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            } else {
                Action(KolayIcons.Refresh, R.string.refresh, click = model::refresh)
            }
            Action(KolayIcons.Settings, CoreR.string.core_settings_title, click = settings)
        }
        Box(Modifier.weight(1f)) {
            if (sources) {
                Sources(
                    model, feeds, sourcesState, sourceQuery, { sourceQuery = it }, expanded,
                    { expanded = if (it in expanded) expanded - it else expanded + it },
                )
            } else {
                Column {
                    fun change(value: Filters) {
                        model.filter(value)
                        scope.launch { list.scrollToItem(0) }
                    }
                    if (searching) {
                        KolayTextField(
                            filters.query, { change(filters.copy(query = it.take(128))) },
                            stringResource(R.string.search), modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            filters.unread, { change(filters.copy(unread = !filters.unread)) },
                            { Text(stringResource(R.string.unread)) }, shape = CircleShape,
                            leadingIcon = if (filters.unread) {{ KolayIcon(KolayIcons.Check, null) }} else null,
                        )
                        val visible = feeds.filter { it.enabled || filters.favorites || it.category == filters.category }
                        for (category in listOf("") + visible.map { it.category }.distinct()) {
                            FilterChip(
                                category == filters.category, { change(filters.copy(category = category)) },
                                { Text(categoryLabel(category)) }, shape = CircleShape,
                            )
                        }
                    }
                    val errors = feeds.count { it.enabled && it.failed }
                    if (errors > 0 && !refreshing) {
                        TextButton(
                            onClick = { sources = true },
                            modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp),
                        ) {
                            KolayIcon(KolayIcons.Warning, null, tint = k.warn)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.errors, errors), color = k.warn)
                        }
                    }
                    // Keep the other tab's rows from resetting this tab's saved scroll position.
                    val rows = headlines?.takeIf { it.first == filters.favorites }?.second
                    when {
                        rows == null || rows.isEmpty() && refreshing -> Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Spacer(Modifier.height(24.dp))
                            Text(
                                stringResource(R.string.loading_stories),
                                style = MaterialTheme.typography.bodyMedium,
                                color = k.ink3,
                            )
                        }
                        rows.isEmpty() -> {
                            val filtered = filters.query.isNotEmpty() || filters.unread || filters.category.isNotEmpty()
                            val none = feeds.none { it.enabled } && !filters.favorites
                            KolayEmptyState(
                                KolayIcons.Document, stringResource(R.string.empty),
                                stringResource(when {
                                    filtered -> R.string.empty_filtered
                                    none -> R.string.empty_no_sources
                                    filters.favorites -> R.string.save_hint
                                    else -> R.string.empty_no_stories
                                }),
                                stringResource(if (filtered) R.string.reset else if (none) R.string.sources else if (filters.favorites) R.string.feed else R.string.refresh),
                                {
                                    when {
                                        filtered -> change(Filters(favorites = filters.favorites))
                                        none -> sources = true
                                        filters.favorites -> model.filter(filters.copy(favorites = false))
                                        else -> model.refresh()
                                    }
                                },
                                Modifier.verticalScroll(rememberScrollState()),
                            )
                        }
                        else -> LazyVerticalGrid(
                            columns = KolayGridCells(340.dp, rows.size),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            state = list,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(rows, key = { it.main.id }) { group ->
                                StoryRow(
                                    group, images, dataSaver,
                                    open = {
                                        val ids = group.members.map { it.id }.toLongArray()
                                        selected = ids
                                        model.read(ids, true)
                                    },
                                    save = { model.favorite(group.members.map { it.id }.toLongArray()) },
                                )
                            }
                        }
                    }
                }
            }
        }
        KolayBottomBar(
            listOf(
                KolayNavItem("feed", stringResource(R.string.feed), KolayIcons.Document),
                KolayNavItem("saved", stringResource(R.string.saved), KolayIcons.Pin),
                KolayNavItem("sources", stringResource(R.string.sources), KolayIcons.Folder),
            ),
            tab,
            { next ->
                sources = next == "sources"
                if (!sources) model.filter(filters.copy(favorites = next == "saved"))
            },
        )
    }
}

@Composable
private fun SaveAction(saved: Boolean, click: () -> Unit) {
    Action(KolayIcons.Pin, if (saved) R.string.unsave else R.string.save, saved, click)
}

@Composable
internal fun date(time: Long): String = remember(time) {
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))
}

@Composable
internal fun categoryLabel(category: String): String = when (category) {
    "" -> stringResource(R.string.all)
    "Gündem" -> stringResource(R.string.agenda)
    "Ekonomi" -> stringResource(R.string.economy)
    "Spor" -> stringResource(R.string.sport)
    "Bilim" -> stringResource(R.string.science)
    "Sağlık" -> stringResource(R.string.health)
    "Kültür-sanat" -> stringResource(R.string.culture)
    "Dünya" -> stringResource(R.string.world)
    "Yerel" -> stringResource(R.string.local)
    "Yapay Zeka" -> stringResource(R.string.ai)
    "Teknoloji" -> stringResource(R.string.tech)
    "Oyun" -> stringResource(R.string.games)
    else -> category
}

@Composable
private fun Details(model: NewsViewModel, ids: LongArray, savedTab: Boolean, back: () -> Unit) {
    val id = ids.first()
    val coverage by remember(ids) {
        model.news.dao.coverage(ids.take(900), savedTab)
    }.collectAsStateWithLifecycle(emptyList())
    val k = KolayThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val story by remember(id) { model.news.dao.story(id) }.collectAsStateWithLifecycle(null)
    var loading by remember { mutableStateOf(false) }
    // Survives rotation, so a fetched summary does not vanish.
    var summary by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var failed by rememberSaveable(id) { mutableStateOf(false) }
    val saved by remember(ids) { model.news.dao.anySaved(ids.take(900)) }.collectAsStateWithLifecycle(false)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Action(KolayIcons.Back, R.string.back, click = back)
        Spacer(Modifier.weight(1f))
        story?.let { row ->
            TextButton(onClick = { model.read(ids, !row.seen) }) {
                Text(stringResource(if (row.seen) R.string.mark_unread else R.string.mark_seen))
            }
            SaveAction(saved) { model.favorite(ids) }
        }
    }
    val row = story ?: return
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val link = remember(row.link) { row.link.toUri() }
        Text(link.host.orEmpty() + " · " + date(row.published), color = k.accentInk)
        Text(row.title, style = MaterialTheme.typography.headlineMedium, color = k.ink)
        if (row.excerpt.isNotBlank()) Text(row.excerpt, style = MaterialTheme.typography.bodyLarge, color = k.ink2)
        fun open(url: String) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
            } catch (_: Exception) {
                Toast.makeText(context, CoreR.string.core_bug_no_browser, Toast.LENGTH_SHORT).show()
            }
        }
        KolayPrimaryButton(stringResource(R.string.open), { open(row.link) }, icon = KolayIcons.Link)
        if (coverage.size > 1) {
            Column {
                KolaySectionTitle(stringResource(R.string.sources))
                coverage.distinctBy { it.name }.forEach { source ->
                    TextButton(onClick = { open(source.link) }) {
                        KolayIcon(KolayIcons.Link, null, tint = k.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(source.name)
                    }
                }
            }
        }
        if (model.news.key.configured) {
            if (summary == null) {
                KolayTonalButton(stringResource(R.string.summarize), {
                    loading = true
                    failed = false
                    scope.launch {
                        try {
                            summary = withContext(Dispatchers.IO) { model.news.summaries.get(id) }
                            failed = summary == null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            loading = false
                        }
                    }
                }, enabled = !loading)
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) Text(stringResource(R.string.no_summary), color = k.warn)
            summary?.let {
                KolayCard {
                    KolaySectionTitle(stringResource(R.string.gemini))
                    Text(it, color = k.ink)
                }
            }
        }
    }
}
