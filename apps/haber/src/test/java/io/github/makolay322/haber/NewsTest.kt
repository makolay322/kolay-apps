package io.github.makolay322.haber

import android.app.Application
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewsTest {
    private lateinit var db: NewsDatabase
    private lateinit var dao: NewsDao
    private val source = Source("https://example.org/a", "example.org", "A")
    private val entry = Entry("item", "https://example.org/story", "canonical", "İçerik", "Özet", 10)
    private val batch = Batch(listOf(entry), "version", null)
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, NewsDatabase::class.java).build()
        dao = db.news()
    }

    @After fun tearDown() = db.close()

    @Test fun periodicRefreshIsOptInUniqueAndCancellable() {
        val news = (app as HaberApplication).news
        assertFalse(news.options.getBoolean("background", false))
        assertFalse(news.options.getBoolean("notifications", false))
        assertFalse(news.key.configured)
        val work = try {
            WorkManager.getInstance(app)
        } catch (_: IllegalStateException) {
            WorkManager.initialize(app, Configuration.Builder().build())
            WorkManager.getInstance(app)
        }
        fun active() = work.getWorkInfosForUniqueWork("feeds").get(30, TimeUnit.SECONDS)
            .filterNot { it.state.isFinished }
        repeat(2) { news.schedule(true).result.get(30, TimeUnit.SECONDS) }
        val periodic = active().single()
        assertEquals(NetworkType.CONNECTED, periodic.constraints.requiredNetworkType)
        assertEquals(TimeUnit.HOURS.toMillis(3), periodic.periodicityInfo?.repeatIntervalMillis)
        news.schedule(false).result.get(30, TimeUnit.SECONDS)
        assertTrue(active().isEmpty())
    }

    @Test fun overlapAndFreshOrDisabledSourcesDoNotCauseExtraRequests() = runBlocking {
        val disabled = source.copy(url = "https://example.org/off", enabled = false)
        dao.seed(listOf(source, disabled))
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val count = AtomicInteger()
        val refresh = Refresh(dao) {
            assertEquals(source.url, it.url)
            count.incrementAndGet()
            started.complete(Unit)
            resume.await()
            batch
        }
        val first = async { refresh.run() }
        started.await()
        assertTrue(refresh.refreshing.value)
        assertEquals(0, refresh.run())
        resume.complete(Unit)
        assertEquals(1, first.await())
        assertFalse(refresh.refreshing.value)
        assertEquals(0, refresh.run(staleOnly = true))
        assertEquals(1, count.get())
    }

    @Test fun allSourcesAreIsolatedAndParallelismIsBounded() = runBlocking {
        val feeds = app.assets.open("kaynaklar.opml").use(::catalog)
        assertEquals(58, feeds.size)
        assertEquals(5, feeds.map { it.category }.distinct().size)
        dao.seed(feeds)
        val active = AtomicInteger()
        val maximum = AtomicInteger()
        val refresh = Refresh(dao) {
            maximum.accumulateAndGet(active.incrementAndGet(), ::maxOf)
            delay(10)
            active.decrementAndGet()
            if (it == feeds.first()) error("Broken feed")
            batch
        }
        assertEquals(1, refresh.run())
        assertTrue(maximum.get() in 2..4)
        val result = dao.sources().first()
        assertTrue(result.all { it.checked > 0 })
        assertEquals(1, result.count { it.failed })
        assertEquals(feeds.size - 1, result.count { it.etag == "version" })
        assertEquals(1, dao.headlines(false, "", false, "").first().size)
    }

    @Test fun localStateSurvivesDuplicatesFailuresAndReopening() = runBlocking {
        db.close()
        val name = UUID.randomUUID().toString()
        fun open() {
            db = Room.databaseBuilder(app, NewsDatabase::class.java, name).build()
            dao = db.news()
        }
        open()
        val second = source.copy(url = "https://example.org/b", category = "B")
        dao.seed(listOf(source, second))
        assertEquals(1, dao.accept(source, batch, 11))
        val id = dao.headlines(false, "A", true, searchable("İÇERİK")).first().single().id
        dao.read(id, true)
        dao.favorite(id)
        val alias = entry.copy(canonical = "new", link = "https://example.org/renamed")
        assertEquals(0, dao.accept(source, batch.copy(entries = listOf(alias)), 12))
        assertEquals(0, dao.accept(second, batch.copy(entries = listOf(entry.copy(guid = "other"))), 13))
        dao.failed(second.url, 14)
        dao.select(source.url, false)
        db.close()
        open()
        dao.seed(listOf(source, second))
        assertEquals(1, dao.enabled().size)
        assertTrue(dao.enabled().single().failed)
        assertEquals("version", dao.enabled().single().etag)
        assertTrue(dao.headlines(false, "B", true, "").first().isEmpty())
        assertEquals(id, dao.headlines(false, "B", false, searchable("ÖZET")).first().single().id)
        dao.select(second.url, false)
        assertTrue(dao.headlines(false, "", false, "").first().isEmpty())
        assertTrue(dao.headlines(true, "", false, "").first().single().seen)
        db.close()
        app.deleteDatabase(name)
        Unit
    }

    @Test fun summaryRequiresOptInAndSendsOnlyPublicTextOnce() = runBlocking {
        dao.seed(listOf(source))
        val article = entry.copy(excerpt = "Özet https://example.org/private example.org")
        dao.accept(source, batch.copy(entries = listOf(article)), 11)
        val id = dao.headlines(false, "", false, "").first().single().id
        dao.favorite(id)
        dao.read(id, true)
        val bodies = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor {
            val request = it.request()
            assertTrue(request.isHttps)
            assertEquals("generativelanguage.googleapis.com", request.url.host)
            assertNull(request.url.query)
            assertEquals(setOf("x-goog-api-key"), request.headers.names())
            val buffer = Buffer()
            request.body!!.writeTo(buffer)
            bodies.add(buffer.readUtf8())
            request.reply(200, """{"candidates":[{"content":{"parts":[{"text":"Kısa özet"}]}}]}""").build()
        }.build()
        var enabled = false
        val summaries = Summaries(dao, { if (enabled) UUID.randomUUID().toString() else null }, client)
        assertNull(summaries.get(id))
        assertTrue(bodies.isEmpty())
        enabled = true
        val results = List(2) { async { summaries.get(id) } }
        results.forEach { assertEquals("Kısa özet", it.await()) }
        val payload = JSONObject(bodies.single()).getJSONArray("contents").getJSONObject(0)
            .getJSONArray("parts").getJSONObject(0).getString("text")
        val fields = JSONObject(payload)
        assertEquals(2, fields.length())
        assertEquals("İçerik", fields.getString("title"))
        assertEquals("Özet", fields.getString("summary"))
        assertFalse(bodies.single().contains("example.org"))
        enabled = false
        assertNull(summaries.get(id))
        assertEquals(1, bodies.size)
    }

    @Test fun quotaErrorDoesNotReplaceArticleOrCacheAnError() = runBlocking {
        dao.seed(listOf(source))
        dao.accept(source, batch, 11)
        val id = dao.headlines(false, "", false, "").first().single().id
        val count = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor {
            count.incrementAndGet()
            it.request().reply(429, "").build()
        }.build()
        val summaries = Summaries(dao, { UUID.randomUUID().toString() }, client)
        repeat(2) { assertTrue(runCatching { summaries.get(id) }.isFailure) }
        assertEquals(2, count.get())
        assertEquals(entry.excerpt, dao.story(id).first()!!.excerpt)
    }
}
