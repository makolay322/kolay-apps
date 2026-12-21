package io.github.makolay322.haber

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.work.*
import coil.ImageLoader
import coil.ImageLoaderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.util.concurrent.TimeUnit

class HaberApplication : Application(), ImageLoaderFactory {
    internal val reader by lazy { Reader(this) }
    override fun newImageLoader() = ImageLoader.Builder(this)
        .okHttpClient { http().newBuilder().addInterceptor { chain ->
            if (!chain.request().url.isHttps) throw java.io.IOException()
            chain.proceed(chain.request())
        }.build() }.build()

    override fun onCreate() {
        super.onCreate()
        val migration = getSharedPreferences("migration", MODE_PRIVATE)
        if (!migration.getBoolean("fresh", false)) {
            val manager = WorkManager.getInstance(this)
            manager.cancelUniqueWork("feeds").result.addListener({
                manager.pruneWork()
            }, ContextCompat.getMainExecutor(this))
            deleteSharedPreferences("summary")
            deleteSharedPreferences("reader")
            deleteDatabase("news.db")
            getSystemService(NotificationManager::class.java).cancel(1)
            runCatching {
                val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                if (keys.containsAlias("haber.summary")) keys.deleteEntry("haber.summary")
                if (cacheDir.resolve("thumbnails").deleteRecursively()) {
                    migration.edit().putBoolean("fresh", true).apply()
                }
            }
        }
    }
}

internal class Reader(private val app: Application) {
    private val db = Room.databaseBuilder(app, ReaderDatabase::class.java, "fresh.db").build()
    val cache = db.cache()
    val prefs = Preferences(app)
    private val vault = Vault(app)
    val connected = MutableStateFlow(vault.configured)
    val version = MutableStateFlow(0)
    private val lock = Mutex()
    private fun connection() = Connection(checkNotNull(app.getSystemService(ConnectivityManager::class.java).activeNetwork))
    private fun api() = ReaderApi(connection(), vault.read())

    suspend fun setup(address: String, password: String) = lock.withLock {
        val net = connection()
        val account = net.setup(address, password)
        val api = ReaderApi(net, account)
        val sources = api.directory()
        val first = api.load(Stream(), null)
        db.clearAllTables()
        cache.replace(sources)
        cache.merge(first.articles)
        vault.store(account)
        connected.value = true
        schedule()
    }

    suspend fun reset() = lock.withLock {
        vault.store(null)
        db.clearAllTables()
        prefs.resetSources()
        connected.value = false
        schedule()
    }

    private suspend fun flush(api: ReaderApi) {
        for (item in cache.pending()) {
            if (item.dirtyRead) {
                api.mark(item, READ, item.read)
                cache.sentRead(item.id, item.read)
            }
            if (item.dirtyStar) {
                api.mark(item, STAR, item.starred)
                cache.sentStar(item.id, item.starred)
            }
        }
    }

    suspend fun push() = lock.withLock { flush(api()) }

    suspend fun refresh(stream: Stream, next: String? = null, background: Boolean = false): String? = lock.withLock {
        val api = api()
        flush(api)
        if (next == null) cache.replace(api.directory())
        val page = api.load(stream, next)
        val known = if (background) cache.ids().toSet() else emptySet()
        cache.accept(stream, page, next == null)
        if (background && prefs.flag("notify")) {
            val filters = prefs.filters()
            val count = page.articles.count {
                !it.read && it.id !in known && !prefs.flag("silent" + it.feed) && filters.classify(it, false) != null
            }
            if (count > 0) notifyNew(count)
        }
        page.next
    }

    suspend fun edit(change: Edit) = lock.withLock {
        val api = api()
        api.edit(change)
        val updated = api.directory()
        cache.replace(updated)
        val fields = change.fields
        when (change.method) {
            "rename-tag" -> check(updated.any { it.id == fields["dest"] })
            "disable-tag" -> check(updated.none { it.id == fields["s"] })
            "subscription/edit" -> if (fields["s"] == "feed/0") check(updated.any { it.id == fields["a"] })
        }
        version.value++
    }

    fun schedule() {
        val manager = WorkManager.getInstance(app)
        val name = "reader-sync"
        val hours = prefs.number("hours", 3)
        if (!connected.value || hours == 0) manager.cancelUniqueWork(name)
        else manager.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<RefreshWorker>(hours.toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(hours.toLong(), TimeUnit.HOURS).build())
    }

    private fun notifyNew(count: Int) {
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val manager = app.getSystemService(NotificationManager::class.java)
        val title = app.getString(R.string.notifications)
        manager.createNotificationChannel(NotificationChannel("news", title, NotificationManager.IMPORTANCE_LOW))
        val intent = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, NotificationCompat.Builder(app, "news").setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title).setContentText(app.getString(R.string.new_count, count))
            .setContentIntent(intent).setAutoCancel(true).build())
    }
}

class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork() = withContext(Dispatchers.IO) {
        val reader = (applicationContext as HaberApplication).reader
        try {
            if (reader.connected.value && reader.prefs.number("hours", 3) > 0) {
                reader.refresh(Stream(), background = true)
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
