package io.github.makolay322.haber

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

internal val Context.preferences get() = getSharedPreferences("standalone", Context.MODE_PRIVATE)

internal fun SharedPreferences.isEnabled(source: Source): Boolean =
    getBoolean(source.url, source.defaultEnabled)

internal fun isSourceEnabled(source: Source, saved: Map<String, Boolean>): Boolean =
    saved[source.url] ?: source.defaultEnabled

internal suspend fun <K, V> runBounded(
    items: List<K>,
    concurrency: Int,
    dispatcher: CoroutineDispatcher,
    onResult: suspend (K, V) -> Unit,
    fetch: suspend (K) -> V?,
) = coroutineScope {
    val gate = Semaphore(concurrency)
    items.map { item ->
        launch {
            val result = gate.withPermit {
                withContext(dispatcher) {
                    try {
                        fetch(item)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            if (result != null) onResult(item, result)
        }
    }.joinAll()
}

internal class Reader(app: Application) : AndroidViewModel(app) {
    private val prefs = app.preferences
    private val client = OkHttpClient.Builder()
        .followSslRedirects(false)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
    private val directory = app.noBackupFilesDir
    private val cache = mutableMapOf<Source, List<Story>>()
    private var refresh: Job? = null
    var current: Story? = null
    val stories = MutableStateFlow<List<Story>>(emptyList())
    val busy = MutableStateFlow(true)
    val read = MutableStateFlow(prefs.getStringSet("seen", emptySet()).orEmpty())

    fun mark(url: String) {
        if (url in read.value) return
        val seen = (read.value + url).let { all ->
            if (all.size <= 3000) all else all.intersect(stories.value.map { it.url }.toSet())
        }
        read.value = seen
        prefs.edit().putStringSet("seen", seen).apply()
    }

    fun reload() {
        val active = sources.filter { prefs.isEnabled(it) }
        val previous = refresh
        previous?.cancel()
        refresh = viewModelScope.launch {
            busy.value = true
            previous?.join()
            if (active.isEmpty()) {
                stories.value = emptyList()
                busy.value = false
                return@launch
            }
            val files = active.associateWith { AtomicFile(directory.resolve("feed-${it.url.hashCode()}")) }
            suspend fun publish() {
                val rows = active.flatMap { cache[it].orEmpty() }
                val pinned = current?.takeIf { it.source in active }
                stories.value = withContext(Dispatchers.Default) { timeline(rows, pinned) }
            }
            runBounded(
                items = active.filter { it !in cache },
                concurrency = 8,
                dispatcher = Dispatchers.IO,
                onResult = { source, items -> cache[source] = items },
                fetch = { source ->
                    runCatching { parseFeed(source, files.getValue(source).readFully().decodeToString()) }
                        .getOrDefault(emptyList())
                },
            )
            publish()
            runBounded(
                items = active,
                concurrency = 8,
                dispatcher = Dispatchers.IO,
                onResult = { source, items ->
                    cache[source] = items
                    if (stories.value.isEmpty()) publish()
                },
                fetch = { source ->
                    val file = files.getValue(source)
                    val request = Request.Builder().url(source.url).build()
                    val call = client.newCall(request)
                    val handle = coroutineContext[Job]?.invokeOnCompletion { if (it != null) call.cancel() }
                    val xml = try {
                        call.execute().use { response ->
                            check(response.code == 200)
                            val input = checkNotNull(response.body).source()
                            check(!input.request(2_000_000))
                            input.readUtf8()
                        }
                    } finally {
                        handle?.dispose()
                    }
                    val parsed = parseFeed(source, xml)
                    check(parsed.isNotEmpty())
                    ensureActive()
                    val stream = file.startWrite()
                    try {
                        stream.write(xml.encodeToByteArray())
                        file.finishWrite(stream)
                    } catch (e: Exception) {
                        file.failWrite(stream)
                        throw e
                    }
                    parsed
                },
            )
            publish()
            busy.value = false
        }
    }
}
