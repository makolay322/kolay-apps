package io.github.makolay322.hub

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import io.github.makolay322.core.update.AppUpdater
import io.github.makolay322.core.update.RemoteInstaller
import java.util.UUID
import java.util.concurrent.TimeUnit

class DailyUpdateWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        if (!DailyUpdates.enabled(applicationContext)) return Result.success()
        return try {
            DailyUpdates.check(applicationContext, force = true)
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

object DailyUpdates {
    const val WORK = "hub.daily.updates"
    const val EXTRA_BATCH = "hub.batch"
    private const val CHANNEL = "updates"
    private const val NOTICE = 1
    private val fetchLock = Any()

    private fun prefs(c: Context) = c.getSharedPreferences("hub_catalog", 0)
    private fun settings(c: Context) = c.getSharedPreferences("hub_settings", 0)
    fun enabled(c: Context) = settings(c).getBoolean("auto_update_self", true)

    fun schedule(c: Context) = with(WorkManager.getInstance(c)) {
        if (enabled(c)) {
            val request = PeriodicWorkRequestBuilder<DailyUpdateWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            cancelUniqueWork(WORK)
        }
    }

    @Synchronized
    fun setEnabled(c: Context, enabled: Boolean) {
        settings(c).edit().putBoolean("auto_update_self", enabled).apply()
        schedule(c)
        if (!enabled) clearNotice(c)
    }

    fun cached(c: Context) = prefs(c).getString("raw", null)?.let {
        runCatching { Catalog.parse(it).apps }.getOrNull()
    }

    // Only successful fetches move the clock. A foreground catch-up can reuse a worker's result.
    fun check(c: Context, force: Boolean): List<CatalogApp> = synchronized(fetchLock) {
        val store = prefs(c)
        val due = AutoUpdatePolicy.due(System.currentTimeMillis(), store.getLong("success", 0L))
        val apps = if (!force && (!enabled(c) || !due)) cached(c) else null
        val current = apps ?: run {
            val raw = String(AppUpdater.fetch(CATALOG_URL, "kolay-hub", 512 shl 10), Charsets.UTF_8)
            val parsed = Catalog.parse(raw)
            store.edit().putString("raw", raw).putLong("success", System.currentTimeMillis()).apply()
            parsed.apps
        }
        // Returning from each Android confirmation must not advertise the remaining queue.
        if ((c.applicationContext as HubApplication).queue.state.value.current == null) {
            notifyUpdates(c, installedUpdates(c, current))
        }
        current
    }

    private fun installedUpdates(c: Context, apps: List<CatalogApp>) =
        AutoUpdatePolicy.updates(apps, c.packageName, Build.VERSION.SDK_INT) {
            RemoteInstaller.installedVersionCode(c, it)
        }

    private fun clearNotice(c: Context) {
        c.getSystemService(NotificationManager::class.java).cancel(NOTICE)
        prefs(c).edit().remove("batch").apply()
    }

    @Synchronized
    internal fun notifyUpdates(c: Context, apps: List<CatalogApp>) {
        if (!enabled(c) || apps.isEmpty()) return clearNotice(c)
        val versions = AutoUpdatePolicy.versions(apps)
        val store = prefs(c)
        if (versions == store.getString("notified", null)) return
        val manager = c.getSystemService(NotificationManager::class.java)
        val title = c.getString(R.string.hub_updates_available)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_DEFAULT))
        if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(CHANNEL).importance == NotificationManager.IMPORTANCE_NONE) return
        val batch = UUID.randomUUID().toString()
        val open = Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_BATCH, batch)
        val pending = PendingIntent.getActivity(c, NOTICE, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(apps.joinToString { it.name })
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        manager.notify(NOTICE, notification)
        store.edit().putString("notified", versions).putString("batch", batch).apply()
    }

    // MainActivity is exported. Accept only the outstanding one-use notification, never caller-supplied packages.
    @Synchronized
    fun takeBatch(c: Context, batch: String): List<CatalogApp> {
        val store = prefs(c)
        if (!enabled(c) || batch != store.getString("batch", null)) return emptyList()
        clearNotice(c)
        val offered = store.getString("notified", "").orEmpty().split(",").toSet()
        return installedUpdates(c, cached(c).orEmpty()).filter { "${it.packageName}:${it.versionCode}" in offered }
    }
}
