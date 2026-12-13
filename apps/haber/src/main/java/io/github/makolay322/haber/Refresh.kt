package io.github.makolay322.haber

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class Batch(val entries: List<Entry>, val etag: String?, val modified: String?)

internal fun httpClient() = OkHttpClient.Builder()
    .connectTimeout(6, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .callTimeout(18, TimeUnit.SECONDS)
    .followSslRedirects(false)
    .build()

internal fun Response.limitedBytes(max: Long): ByteArray {
    val stream = requireNotNull(body).source()
    require(!stream.request(max + 1))
    return stream.readByteArray()
}

internal suspend fun <T> Call.receive(decode: (Response) -> T): T = suspendCancellableCoroutine { result ->
    result.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = result.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) {
            val value = try {
                response.use(decode)
            } catch (e: Exception) {
                result.resumeWithException(e)
                return
            }
            result.resume(value)
        }
    })
}

internal class FeedClient(private val client: OkHttpClient) {
    suspend fun fetch(source: Source): Batch {
        val request = Request.Builder().url(source.url).apply {
            header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
            source.etag?.let { header("If-None-Match", it) }
            source.modified?.let { header("If-Modified-Since", it) }
        }.build()
        require(request.isHttps)
        return client.newCall(request).receive { response ->
            val etag = response.header("ETag")
            val modified = response.header("Last-Modified")
            if (response.code == 304) {
                require(source.etag != null || source.modified != null)
                Batch(emptyList(), etag ?: source.etag, modified ?: source.modified)
            } else {
                check(response.code == 200)
                val bytes = response.limitedBytes(3L * 1024 * 1024)
                Batch(parseFeed(bytes.inputStream(), response.request.url), etag, modified)
            }
        }
    }
}

internal class Refresh(
    private val dao: NewsDao,
    private val fetch: suspend (Source) -> Batch,
) {
    private val lock = Mutex()
    private val busy = MutableStateFlow(false)
    val refreshing = busy.asStateFlow()

    suspend fun run(staleOnly: Boolean = false): Int = withContext(Dispatchers.IO) {
        if (!lock.tryLock()) return@withContext 0
        try {
            val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)
            val feeds = dao.enabled().filter { !staleOnly || it.checked < cutoff }
            if (feeds.isEmpty()) return@withContext 0
            busy.value = true
            val permits = Semaphore(4)
            val count = feeds.map { source ->
                async {
                    permits.withPermit {
                        // A group can be switched off while these feeds wait in the queue.
                        if (!dao.isEnabled(source.url)) return@withPermit 0
                        val batch = try {
                            fetch(source)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            dao.failed(source.url, System.currentTimeMillis())
                            return@withPermit 0
                        }
                        dao.accept(source, batch, System.currentTimeMillis())
                    }
                }
            }.awaitAll().sum()
            dao.prune()
            count
        } finally {
            busy.value = false
            lock.unlock()
        }
    }
}
