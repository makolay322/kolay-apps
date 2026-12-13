package io.github.makolay322.hub

import android.app.NotificationManager
import android.content.pm.PackageInstaller
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class DailyUpdatesTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun app(id: String) = CatalogApp(
        id, id, "example.$id", "owner/repo", versionName = "2", versionCode = 2,
        manifestUrl = "https://github.com/owner/repo/releases/latest/download/manifest.json", pubkey = "fixture",
    )
    private val hub = app("hub")
    private val qr = app("qr")
    private val catalog = listOf(hub, app("new"), qr)

    @Test
    fun onlyInstalledUpdatesHubLastAndOneNotificationPerSet() {
        val manager = context.getSystemService(NotificationManager::class.java)
        val none = AutoUpdatePolicy.updates(catalog, hub.packageName, 34) { 2L }
        assertTrue(none.isEmpty())
        DailyUpdates.notifyUpdates(context, none)
        assertEquals(0, manager.activeNotifications.size)
        val updates = AutoUpdatePolicy.updates(catalog, hub.packageName, 34) { if (it == "example.new") null else 1L }
        assertEquals(listOf(qr, hub), updates)
        DailyUpdates.notifyUpdates(context, updates)
        val notification = manager.activeNotifications.single()
        assertEquals("Updates available", notification.notification.extras.getString("android.title"))
        manager.cancel(notification.id)
        DailyUpdates.notifyUpdates(context, updates.reversed())
        assertEquals(0, manager.activeNotifications.size)
    }

    @Test
    fun repeatedSchedulingKeepsOneConnectedDailyWorker() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(context, Configuration.Builder().build())
        repeat(2) { DailyUpdates.schedule(context).result.get(10, TimeUnit.SECONDS) }
        val work = WorkManager.getInstance(context).getWorkInfosForUniqueWork(DailyUpdates.WORK)
            .get(10, TimeUnit.SECONDS).single()
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertEquals(AutoUpdatePolicy.INTERVAL_MS, work.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun restartAndSessionResults() {
        val store = context.getSharedPreferences("kolay_upd", 0)
        InstallQueue(context).begin(listOf(qr, hub), updateOnly = true)
        store.edit().putInt("session", 12).commit()
        val restored = InstallQueue(context)
        restored.result(11, PackageInstaller.STATUS_SUCCESS, null)
        assertEquals(qr.packageName, restored.state.value.current)
        restored.result(12, PackageInstaller.STATUS_SUCCESS, null)
        assertEquals(hub.packageName, InstallQueue(context).state.value.current)
        store.edit().putInt("session", 13).commit()
        restored.result(13, PackageInstaller.STATUS_FAILURE_ABORTED, null)
        assertNull(InstallQueue(context).state.value.current)
        assertEquals("Update cancelled", restored.state.value.message)
        restored.begin(listOf(qr, hub), updateOnly = true)
        store.edit().putInt("session", 14).commit()
        restored.result(14, PackageInstaller.STATUS_FAILURE_INVALID, null)
        assertTrue(restored.state.value.message!!.startsWith("Install failed"))
        assertNull(restored.state.value.current)
    }
}
