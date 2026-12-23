package io.github.makolay322.haber

import android.app.Application
import android.content.Context
import android.util.AtomicFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal val Context.preferences get() = getSharedPreferences("standalone", Context.MODE_PRIVATE)

internal class Reader(app: Application) : AndroidViewModel(app) {
    private val prefs = app.preferences
    private val client = OkHttpClient.Builder().followSslRedirects(false)
        .callTimeout(14, TimeUnit.SECONDS).build()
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
        val active = sources.filter { prefs.getBoolean(it.url, true) }
        val previous = refresh
        previous?.cancel()
        refresh = viewModelScope.launch {
            busy.value = true
            previous?.join()
            val files = active.associateWith { AtomicFile(directory.resolve("feed-${it.url.hashCode()}")) }
            fun publish() {
                val rows = active.flatMap { cache[it].orEmpty() }
                stories.value = timeline(rows, current?.takeIf { it.source in active })
            }
            files.filterKeys { it !in cache }.map { (source, file) ->
                async(Dispatchers.IO) {
                    source to runCatching { parseFeed(source, file.readFully().decodeToString()) }.getOrDefault(emptyList())
                }
            }.awaitAll().forEach { (source, items) -> cache[source] = items }
            publish()
            val workers = Dispatchers.IO.limitedParallelism(6)
            files.map { (source, file) ->
                launch {
                    val items = withContext(workers) {
                        runCatching {
                            val request = Request.Builder().url(source.url).build()
                            val xml = client.newCall(request).execute().use { response ->
                                check(response.code == 200)
                                val input = checkNotNull(response.body).source()
                                check(!input.request(2_000_000))
                                input.readUtf8()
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
                        }.getOrNull()
                    }
                    if (items != null) {
                        cache[source] = items
                        if (stories.value.isEmpty()) publish()
                    }
                }
            }.joinAll()
            publish()
            busy.value = false
        }
    }
}
