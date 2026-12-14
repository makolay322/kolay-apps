package io.github.makolay322.hub

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import io.github.makolay322.core.update.InstallResultHandler
import io.github.makolay322.core.update.RemoteInstaller
import io.github.makolay322.core.update.RemoteTarget
import io.github.makolay322.core.update.R as UpdateR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class HubApplication : Application(), InstallResultHandler {
    val queue by lazy { InstallQueue(this) }

    override fun onInstallResult(sessionId: Int, status: Int, confirm: Intent?) {
        queue.result(sessionId, status, confirm)
    }
}

data class QueueStatus(val current: String?, val message: String? = null)

/**
 * The receiver can start a fresh process. Keep the approved items until a matching terminal
 * callback, and persist the session before committing so even a fast callback can be matched.
 * Only a resumed Hub can start the next download or launch Android's confirmation activity.
 */
class InstallQueue(private val context: Context) {
    private val store = context.getSharedPreferences("kolay_upd", 0) // excluded from backup
    private val installer get() = context.packageManager.packageInstaller
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var items = store.getString("items", null)?.let {
        runCatching { Json.decodeFromString<List<CatalogApp>>(it) }.getOrNull()
    }.orEmpty()
    private val session get() = store.getInt("session", -1)
    private var resumed = false
    private var busy = false
    private var confirmation: Intent? = null
    private var restored = session >= 0
    val state = MutableStateFlow(QueueStatus(items.firstOrNull()?.packageName, store.getString("message", null)))

    fun begin(apps: List<CatalogApp>, updateOnly: Boolean) {
        if (items.isNotEmpty() || apps.isEmpty()) return
        require(updateOnly || apps.size == 1)
        store.edit().putBoolean("updatesOnly", updateOnly).apply()
        save(apps)
        advance()
    }

    private fun save(remaining: List<CatalogApp>, message: String? = null) {
        items = remaining
        confirmation = null
        restored = false
        store.edit().putString("items", Json.encodeToString(items))
            .remove("session").remove("pending").putString("message", message).commit()
        state.value = QueueStatus(items.firstOrNull()?.packageName, message)
    }

    internal val queued: List<CatalogApp> get() = items

    /**
     * A persisted queue can outlive the catalog it was built from. Drop queued apps the catalog no
     * longer lists and take the current entry (version, key) for the rest, so a newer release does
     * not fail the versionCode check. The item already downloading or committed is left alone.
     */
    fun sync(catalog: List<CatalogApp>) {
        if (items.isEmpty()) return
        val listed = catalog.associateBy { it.packageName }
        val active = busy || session >= 0
        val next = items.mapIndexedNotNull { i, app -> if (i == 0 && active) app else listed[app.packageName] }
        if (next == items) return
        items = next
        store.edit().putString("items", Json.encodeToString(items)).commit()
        state.value = state.value.copy(current = items.firstOrNull()?.packageName)
        if (!active) advance()
    }

    fun consumeMessage() {
        store.edit().remove("message").apply()
        state.value = state.value.copy(message = null)
    }

    fun foreground(active: Boolean) {
        resumed = active
        if (active) advance()
    }

    private fun advance() {
        val app = items.firstOrNull() ?: return
        if (!resumed || busy) return
        val id = session
        if (id >= 0) {
            confirmation?.let { return showConfirmation(id, it) }
            if (!restored) return
            restored = false
            val info = installer.getSessionInfo(id)
            when {
                (RemoteInstaller.installedVersionCode(context, app.packageName) ?: 0) >= app.versionCode ->
                    result(id, PackageInstaller.STATUS_SUCCESS, null)
                info == null -> fail(id.toString())
                !info.isSealed || store.getBoolean("pending", false) -> {
                    // Interrupted before commit or lost the system Intent. Never synthesize one.
                    if (runCatching { installer.abandonSession(id) }.isSuccess) {
                        save(items)
                        advance()
                    } else fail(id.toString())
                }
                // A sealed session is still being processed. Wait for its broadcast.
            }
            return
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            save(emptyList(), context.getString(R.string.hub_allow_unknown))
            return
        }
        val updateOnly = store.getBoolean("updatesOnly", true)
        val target = RemoteTarget(app.packageName, app.name, app.repoBase, app.manifestUrl, app.pubkey)
        busy = true
        scope.launch {
            try {
                val prepared = withContext(Dispatchers.IO) {
                    RemoteInstaller.prepare(context, target, app.versionCode, updateOnly)
                }
                if (prepared == null) {
                    save(items.drop(1), context.getString(R.string.hub_msg_up_to_date))
                } else if (resumed) {
                    withContext(Dispatchers.IO) {
                        RemoteInstaller.commit(context, prepared) { id ->
                            check(store.edit().putInt("session", id).commit())
                        }
                    }
                }
            } catch (e: Exception) {
                fail(e.message ?: e.javaClass.simpleName)
            } finally {
                busy = false
                advance()
            }
        }
    }

    fun result(id: Int, status: Int, confirm: Intent?) {
        if (id < 0 || id != session || items.isEmpty()) return
        restored = false
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                store.edit().putBoolean("pending", true).commit()
                if (confirm == null) {
                    runCatching { installer.abandonSession(id) }
                    fail(status.toString())
                } else if (resumed) showConfirmation(id, confirm) else confirmation = confirm
                return
            }
            PackageInstaller.STATUS_SUCCESS -> save(items.drop(1), context.getString(R.string.hub_installed, items.first().name))
            PackageInstaller.STATUS_FAILURE_ABORTED -> save(emptyList(), context.getString(UpdateR.string.upd_cancelled))
            else -> fail(status.toString())
        }
        advance()
    }

    private fun showConfirmation(id: Int, intent: Intent) {
        confirmation = null
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            fail(e.javaClass.simpleName)
        }
    }

    private fun fail(detail: String) = save(emptyList(), context.getString(UpdateR.string.upd_err_install, detail))
}
