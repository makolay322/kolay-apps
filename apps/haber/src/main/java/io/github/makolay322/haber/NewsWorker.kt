package io.github.makolay322.haber

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.room.Room
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.Operation
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.TimeUnit

class HaberApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader() = ImageLoader.Builder(this)
        .okHttpClient { httpClient() }
        .diskCache {
            DiskCache.Builder().directory(cacheDir.resolve("thumbnails"))
                .maxSizeBytes(40L * 1024 * 1024).build()
        }
        .build()

    internal val news by lazy { News(this) }
}

internal class News(private val context: Application) {
    private val http = httpClient()
    val dao = Room.databaseBuilder(context, NewsDatabase::class.java, "news.db")
        .addMigrations(NewsDatabase.FROM_1).build().news()
    val network = context.getSystemService(ConnectivityManager::class.java)
    // Manual refresh also works on networks where Android's validation probe is blocked.
    fun online() = network.activeNetwork != null

    val refresh = Refresh(dao, ::online, FeedClient(http)::fetch)
    val key = GeminiKey(context)
    val summaries = Summaries(dao, key::read, http)
    val options = context.getSharedPreferences("reader", Context.MODE_PRIVATE)

    val images = MutableStateFlow(options.getBoolean("images", true))
    val dataSaver = MutableStateFlow(options.getBoolean("dataSaver", false))

    fun imageOptions(show: Boolean, saveData: Boolean) {
        options.edit {
            putBoolean("images", show)
            putBoolean("dataSaver", saveData)
        }
        images.value = show
        dataSaver.value = saveData
    }

    suspend fun seed() {
        dao.syncCatalog(context.assets.open("kaynaklar.opml").use(::catalog))
    }

    val refreshHours: Int
        get() = options.getInt("refresh_hours", 3).coerceIn(1, 24)

    fun schedule(enabled: Boolean, hours: Int = refreshHours): Operation {
        val interval = hours.coerceIn(1, 24)
        options.edit {
            putBoolean("background", enabled)
            putInt("refresh_hours", interval)
        }
        val manager = WorkManager.getInstance(context)
        val name = "feeds"
        return if (enabled) {
            val request = PeriodicWorkRequestBuilder<NewsWorker>(interval.toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(interval.toLong(), TimeUnit.HOURS)
                .build()
            manager.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            manager.cancelUniqueWork(name)
        }
    }
}

class NewsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val news = (applicationContext as HaberApplication).news
        if (!news.options.getBoolean("background", false)) return Result.success()
        news.seed()
        val count = news.refresh.run()
        if (count > 0 && news.options.getBoolean("notifications", false)) notifyNew(count)
        return Result.success()
    }

    private fun notifyNew(count: Int) {
        val context = applicationContext
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val title = context.getString(R.string.notifications)
        manager.createNotificationChannel(NotificationChannel("news", title, NotificationManager.IMPORTANCE_LOW))
        val intent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, "news")
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.new_count, count))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        manager.notify(1, notification)
    }
}
