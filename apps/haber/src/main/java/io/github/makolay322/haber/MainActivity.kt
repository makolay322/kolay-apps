package io.github.makolay322.haber

import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as label
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.icons.*
import io.github.makolay322.core.ui.theme.*
import io.github.makolay322.core.update.*
import kotlinx.coroutines.*

class MainActivity : AppCompatActivity() {
    private val appearance by lazy { ThemePreferences(this).state.value }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SelfUpdater.checkOnLaunch(this, SelfUpdateConfig(BuildConfig.UPDATE_REPO_OWNER,
            BuildConfig.UPDATE_REPO_NAME, BuildConfig.UPDATE_TAG_PREFIX, BuildConfig.UPDATE_PUBKEY_B64))
        val reader = (application as HaberApplication).reader
        setContent {
            val connected by reader.connected.collectAsStateWithLifecycle()
            val settings = { startActivity(Intent(this, SettingsActivity::class.java)) }
            Skin(appearance, reader.prefs) { revision ->
                Surface(Modifier.fillMaxSize(), color = colors.bg) {
                    Box(Modifier.safeDrawingPadding()) {
                        if (connected) Home(reader, revision, settings)
                        else {
                            DisposableEffect(Unit) {
                                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
                            }
                            Setup(reader, settings)
                        }
                    }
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
private fun Setup(reader: Reader, settings: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Action(KolayIcons.Settings, R.string.settings, click = settings)
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.size(68.dp).background(colors.primarySoft, CircleShape), contentAlignment = Alignment.Center) {
            KolayIcon(KolayIcons.Book, null, size = 36.dp, tint = colors.accentInk)
        }
        Text(label(R.string.welcome), style = MaterialTheme.typography.headlineMedium)
        Text(label(R.string.welcome_hint), color = colors.ink2)
        Spacer(Modifier.height(6.dp))
        Field(R.string.panel, address) { address = it }
        Field(R.string.password, password, true) { password = it }
        if (failed) Text(label(R.string.setup_error), color = colors.danger)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        KolayPrimaryButton(label(R.string.connect), onClick = {
            val entered = password
            val origin = address
            password = ""
            busy = true
            failed = false
            scope.launch {
                try { withContext(Dispatchers.IO) { reader.setup(origin, entered) } }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { failed = true }
                finally { busy = false }
            }
        }, modifier = Modifier.fillMaxWidth(), enabled = !busy && address.isNotBlank() && password.isNotEmpty())
    }
}

@Composable
private fun Home(reader: Reader, revision: Int, settings: () -> Unit) {
    val prefs = reader.prefs
    val entries by remember { reader.cache.items() }.collectAsStateWithLifecycle(emptyList())
    val directory by remember { reader.cache.directory() }.collectAsStateWithLifecycle(emptyList())
    var target by rememberSaveable { mutableStateOf(ALL) }
    var mode by rememberSaveable { mutableStateOf(Mode.Unread) }
    var sources by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val stream = Stream(target, mode)
    var next by remember(stream) { mutableStateOf<String?>(null) }
    var busy by remember(stream) { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var cursor by remember(stream) { mutableStateOf<String?>(null) }
    val version by reader.version.collectAsState()
    val scope = rememberCoroutineScope()
    val network = LocalContext.current.getSystemService(ConnectivityManager::class.java)
    DisposableEffect(network) {
        var previous = network.activeNetwork
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(current: Network) {
                if (previous != current) scope.launch { cursor = null; refresh++ }
                previous = current
            }
            override fun onLost(current: Network) {
                if (previous == current) previous = null
            }
        }
        network.registerDefaultNetworkCallback(callback)
        onDispose { network.unregisterNetworkCallback(callback) }
    }
    val list = rememberLazyListState()
    LaunchedEffect(stream) { list.scrollToItem(0) }
    LaunchedEffect(stream, refresh, version) {
        busy = true
        try {
            next = withContext(Dispatchers.IO) { reader.refresh(stream, cursor) }
            error = false
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = true }
        finally { busy = false }
    }
    val change: (Article, Boolean) -> Unit = { item, star ->
        scope.launch {
            if (star) reader.cache.star(item.id, !item.starred) else reader.cache.read(item.id, !item.read)
            try { withContext(Dispatchers.IO) { reader.push() } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = true }
        }
    }
    LaunchedEffect(directory, target) {
        if (directory.isNotEmpty() && target != ALL && directory.none { it.id == target }) target = ALL
    }
    val article = entries.find { it.id == opened }
    BackHandler(article != null || sources || query != null || target != ALL) {
        when {
            article != null -> opened = null
            sources -> sources = false
            query != null -> query = null
            else -> target = ALL
        }
    }
    if (article != null) {
        Reading(article, prefs, revision, change) { opened = null }
        return
    }
    if (sources) {
        Sources(reader, directory, revision, { sources = false }) {
            target = it
            query = null
            sources = false
        }
        return
    }
    val visible = remember(entries, stream, directory, query, revision) {
        val filters = prefs.filters()
        val feeds = directory.filter { it.folder == target }.map { it.id }.toSet()
        val term = folded(query.orEmpty().trim())
        entries.mapNotNull { item ->
            if (target != ALL && item.feed != target && item.feed !in feeds) return@mapNotNull null
            if (mode == Mode.Unread && item.read || mode == Mode.Starred && !item.starred) return@mapNotNull null
            if (term.isNotEmpty() && term !in folded(item.title + item.text + item.source)) return@mapNotNull null
            val highlight = filters.classify(item, prefs.flag("feature" + item.feed)) ?: return@mapNotNull null
            item to highlight
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Action(KolayIcons.Menu, R.string.sources) { sources = true }
            Text(label(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Action(KolayIcons.Search, R.string.search, query != null) { query = if (query == null) "" else null }
            Action(KolayIcons.Refresh, R.string.refresh) { cursor = null; refresh++ }
            Action(KolayIcons.Settings, R.string.settings, click = settings)
        }
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { sources = true }
            .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(directory.find { it.id == target }?.name ?: label(R.string.latest),
                Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (target != ALL) Action(KolayIcons.Close, R.string.close) { target = ALL }
            else KolayIcon(KolayIcons.Folder, label(R.string.sources), tint = colors.accentInk)
        }
        query?.let { Field(R.string.search, it) { value -> query = value } }
        Choices(null, listOf(label(R.string.unread), label(R.string.all), label(R.string.starred)), mode.ordinal) {
            mode = Mode.entries[it]
        }
        Spacer(Modifier.height(10.dp))
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accentInk)
        if (error) Text(label(R.string.sync_error), color = colors.danger, style = MaterialTheme.typography.bodyMedium)
        val pending = entries.count { it.dirtyStar || it.dirtyRead }
        if (pending > 0) Text(label(R.string.pending) + " · $pending", color = colors.ink2)
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp)) {
            if (visible.isEmpty() && !busy) item {
                Text(label(R.string.empty), Modifier.padding(vertical = 32.dp), color = colors.ink2)
            }
            items(visible, key = { it.first.id }) { (item, highlight) ->
                StoryRow(item, highlight, prefs, revision, change) {
                    opened = item.id
                    if (!item.read && prefs.flag("auto", true)) change(item, false)
                }
            }
            if (next != null) item {
                FilledTonalButton({ cursor = next; refresh++ }, Modifier.fillMaxWidth(), enabled = !busy) {
                    Text(label(R.string.more))
                }
            }
        }
    }
}
