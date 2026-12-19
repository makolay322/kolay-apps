package io.github.makolay322.haber

import android.app.Application
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import coil.request.CachePolicy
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
        news.schedule(true, 6).result.get(30, TimeUnit.SECONDS)
        assertEquals(6, news.refreshHours)
        assertEquals(TimeUnit.HOURS.toMillis(6), active().single().periodicityInfo?.repeatIntervalMillis)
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

    @Test fun outageDoesNotMarkSourcesAndRecentFailuresAreRetried() = runBlocking {
        dao.seed(listOf(source))
        var online = false
        var attempts = 0
        val refresh = Refresh(dao, { online }) {
            attempts++
            when (attempts) {
                1 -> {
                    online = false
                    throw java.io.IOException()
                }
                2 -> throw java.net.UnknownHostException()
                else -> batch
            }
        }
        refresh.run()
        assertEquals(0, attempts)
        online = true
        refresh.run()
        assertEquals(source, dao.enabled().single())
        online = true
        refresh.run()
        assertTrue(dao.enabled().single().failed)
        assertEquals("DNS", refresh.failures.value[source.url])
        assertEquals(1, refresh.run(staleOnly = true))
        assertFalse(dao.enabled().single().failed)
        assertTrue(refresh.failures.value.isEmpty())
        assertEquals(0, refresh.run(staleOnly = true))
        assertEquals(3, attempts)
    }

    @Test fun notModifiedClearsFailureWithoutPruningExistingStory() = runBlocking {
        dao.seed(listOf(source))
        dao.accept(source, batch, 11)
        dao.failed(source.url, System.currentTimeMillis())
        val client = FeedClient(OkHttpClient.Builder().addInterceptor {
            it.request().reply(304, "").build()
        }.build())
        assertEquals(0, Refresh(dao, fetch = client::fetch).run(staleOnly = true))
        val updated = dao.enabled().single()
        assertFalse(updated.failed)
        assertEquals(batch.etag, updated.etag)
        assertEquals(entry.title, dao.headlines(false, "", false, "").first().single().title)
    }

    @Test fun cancellationDoesNotRecordFailureOrKeepLock() = runBlocking {
        dao.seed(listOf(source))
        val started = CompletableDeferred<Unit>()
        var first = true
        val refresh = Refresh(dao) {
            if (first) {
                first = false
                started.complete(Unit)
                kotlinx.coroutines.awaitCancellation()
            }
            batch
        }
        val job = async { refresh.run() }
        started.await()
        job.cancel()
        job.join()
        assertEquals(source, dao.enabled().single())
        assertEquals(1, refresh.run())
    }

    @Test fun allSourcesAreIsolatedAndParallelismIsBounded() = runBlocking {
        val feeds = app.assets.open("kaynaklar.opml").use(::catalog)
        assertEquals(11, feeds.count { it.enabled })
        dao.seed(feeds.map { it.copy(enabled = true) })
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

    @Test fun summaryRequiresOptInAndSendsOnlyPublicTitleOnce() = runBlocking {
        dao.seed(listOf(source))
        val article = entry.copy(title = "İçerik example.org", excerpt = "Özet https://example.org/private example.org")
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
        assertEquals(1, fields.length())
        assertEquals("İçerik", fields.getString("title"))
        assertFalse(bodies.single().contains("Özet"))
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

    @Test fun permanentRedirectsPreserveSelectionsAndStories() = runBlocking {
        val feeds = app.assets.open("kaynaklar.opml").use(::catalog)
        val old = catalogRedirects.keys.mapIndexed { i, url -> source.copy(url = url, enabled = i % 2 == 0) }
        dao.seed(old)
        old.forEach { dao.accept(it, batch, 42) }
        val id = dao.headlines(false, "", false, "").first().single().id
        dao.favorite(id)
        dao.read(id, true)
        repeat(2) { dao.syncCatalog(feeds) }
        val updated = dao.sources().first()
        assertEquals(feeds.map { it.copy(enabled = false) }.toSet(), updated.map { it.copy(enabled = false) }.toSet())
        assertEquals(old.filter { it.enabled }.map { catalogRedirects.getValue(it.url) }.toSet(),
            dao.enabled().map { it.url }.toSet())
        assertEquals(4, dao.coverage(listOf(id), true).first().size)
        assertTrue(dao.headlines(true, "", false, "").first().single().seen)
    }

    @Test fun catalogUpgradeKeepsChoicesAndGroupToggleIsIsolated() = runBlocking {
        val renamed = source.copy(name = "Haber", category = "Gündem")
        val added = source.copy(url = "https://example.org/c", name = "Yeni", category = "Gündem")
        val other = source.copy(url = "https://example.org/b", category = "Spor")
        dao.seed(listOf(source.copy(enabled = false, etag = "v1"), other))
        val catalog = listOf(renamed, added, other)
        dao.syncCatalog(catalog)
        assertEquals(listOf(other), dao.enabled())
        assertEquals(renamed.copy(enabled = false, etag = "v1"), dao.sources().first().first())
        dao.selectGroup("Gündem", true)
        assertEquals(3, dao.enabled().size)
        dao.select(added.url, false)
        dao.syncCatalog(catalog)
        assertEquals(2, dao.enabled().size)
        dao.selectGroup("Gündem", false)
        assertEquals(listOf(other), dao.enabled())
    }

    @Test fun sharedLinksAndSimilarTitlesKeepEveryPublisherAndReadTogether() = runBlocking {
        val second = source.copy(url = "https://example.org/b", name = "B")
        val third = source.copy(url = "https://example.org/c", name = "C")
        dao.seed(listOf(source, second, third))
        val original = entry.copy(title = "Bugün yeni demir yolu hattı hizmete açıldı")
        val image = "https://example.org/item.jpg"
        dao.accept(source, batch.copy(entries = listOf(original)), 20)
        dao.accept(second, batch.copy(entries = listOf(original.copy(image = image))), 20)
        val similar = original.copy(title = original.title + " törenle", link = third.url, canonical = third.url)
        dao.accept(third, batch.copy(entries = listOf(similar)), 20)
        val rows = dao.headlines(false, "", false, "")
        val group = cluster(rows.first()).single()
        val ids = group.members.map { it.id }
        assertEquals(2, ids.size)
        assertEquals(setOf(source.name, second.name, third.name), group.publishers.toSet())
        assertEquals(3, dao.coverage(ids, false).first().size)
        assertEquals(image, group.image)
        dao.readGroup(ids, true)
        assertTrue(rows.first().all { it.seen })
        dao.select(second.url, false)
        assertEquals(2, cluster(rows.first()).single().publishers.size)
    }

    @Test fun versionOneUpgradeKeepsStateAndBackfillsImageOnRepeatedGuid() = runBlocking {
        db.close()
        val name = UUID.randomUUID().toString()
        app.openOrCreateDatabase(name, 0, null).use { old ->
            old.execSQL("CREATE TABLE Source (url TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL, enabled INTEGER NOT NULL, checked INTEGER NOT NULL, failed INTEGER NOT NULL, etag TEXT, modified TEXT)")
            old.execSQL("CREATE TABLE Story (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, canonical TEXT NOT NULL, link TEXT NOT NULL, title TEXT NOT NULL, excerpt TEXT NOT NULL, published INTEGER NOT NULL, seen INTEGER NOT NULL, saved INTEGER NOT NULL, keywords TEXT NOT NULL)")
            old.execSQL("CREATE UNIQUE INDEX index_Story_canonical ON Story(canonical)")
            old.execSQL("CREATE TABLE Origin (source TEXT NOT NULL, identity TEXT NOT NULL, story INTEGER NOT NULL, PRIMARY KEY(source,identity))")
            old.execSQL("CREATE INDEX index_Origin_story ON Origin(story)")
            old.execSQL("CREATE TABLE Summary (digest TEXT NOT NULL PRIMARY KEY, text TEXT NOT NULL)")
            old.execSQL("INSERT INTO Source VALUES (?, 'example.org', 'A', 0, 10, 0, 'old', NULL)", arrayOf(source.url))
            old.execSQL("INSERT INTO Story VALUES (1, 'canonical', ?, 'Başlık', 'Özet', 10, 1, 1, 'başlık')", arrayOf(entry.link))
            old.execSQL("INSERT INTO Origin VALUES (?, 'id:item', 1)", arrayOf(source.url))
            old.version = 1
        }
        db = Room.databaseBuilder(app, NewsDatabase::class.java, name)
            .addMigrations(NewsDatabase.FROM_1).build()
        dao = db.news()
        val row = requireNotNull(dao.story(1).first())
        assertTrue(row.seen && row.saved)
        assertNull(row.image)
        assertTrue(dao.enabled().isEmpty())
        assertEquals("old", dao.sources().first().single().etag)
        val image = "https://example.org/thumbnail.jpg"
        assertEquals(0, dao.accept(source, batch.copy(entries = listOf(entry.copy(image = image))), 20))
        assertEquals(row.copy(image = image), dao.story(1).first())
        assertEquals(1L, dao.headlines(true, "", false, "").first().single().id)
        db.close()
        app.deleteDatabase(name)
        Unit
    }

    @Test fun sourceSearchFoldsTurkishCapitalsAndGroupPinTogglesAsOne() = runBlocking {
        val feed = source.copy(name = "Çağdaş Işık")
        dao.seed(listOf(feed))
        val second = entry.copy(guid = "two", canonical = "two", title = "Another")
        dao.accept(feed, Batch(listOf(entry, second), null, null), 100)
        val rows = dao.headlines(false, "", false, searchable("çağdaş ışık")).first()
        assertEquals(2, rows.size)
        val ids = rows.map { it.id }
        dao.favorite(ids[1])
        assertTrue(dao.anySaved(ids).first())
        dao.toggleSaved(ids)
        assertFalse(dao.anySaved(ids).first())
        dao.toggleSaved(ids)
        assertEquals(listOf(ids[0]), dao.headlines(true, "", false, "").first().map { it.id })
    }

    @Test fun groupDisabledDuringRefreshSkipsRemainingRequests() = runBlocking {
        val feeds = List(8) { source.copy(url = "https://example.org/$it") }
        dao.seed(feeds)
        val ready = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val count = AtomicInteger()
        val refresh = Refresh(dao) {
            if (count.incrementAndGet() == 4) ready.complete(Unit)
            resume.await()
            batch
        }
        val job = async { refresh.run() }
        ready.await()
        dao.selectGroup(source.category, false)
        resume.complete(Unit)
        job.await()
        assertEquals(4, count.get())
    }

    @Test fun dataSaverKeepsCacheAndDisablesImageNetwork() {
        val news = (app as HaberApplication).news
        assertTrue(news.images.value)
        assertFalse(news.dataSaver.value)
        news.imageOptions(false, true)
        assertFalse(news.options.getBoolean("images", true))
        assertTrue(news.options.getBoolean("dataSaver", false))
        val request = thumbnailRequest(app, "https://example.org/image", news.dataSaver.value)
        assertEquals(CachePolicy.DISABLED, request.networkCachePolicy)
        assertTrue(request.diskCachePolicy.readEnabled)
        assertTrue(request.memoryCachePolicy.readEnabled)
        news.imageOptions(true, false)
        assertEquals(CachePolicy.ENABLED, thumbnailRequest(app, source.url, false).networkCachePolicy)
    }
}
