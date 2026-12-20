package io.github.makolay322.toolbox.updater

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.makolay322.toolbox.R
import java.io.File
import java.text.Collator
import java.util.ArrayDeque
import java.util.Locale

enum class StatusKind { MUTED, PRIMARY, OK, WARN, DANGER }

class AppItem(
    val pkg: String,
    val label: String,
    version: String,
    val installer: String,
    val icon: ImageBitmap?,
    found: String?,
    choice: Int,
    tracked: Boolean,
) {
    var version by mutableStateOf(version)
    var found by mutableStateOf(found)
    var statusText by mutableStateOf<String?>(null)
    var statusKind by mutableStateOf(StatusKind.MUTED)
    var choice by mutableStateOf(choice)
    var tracked by mutableStateOf(tracked)
    var code: Long = 0
}

/**
 * Runs the app-update queue: checks the chosen site for a newer version of each installed (non-Play) app, downloads it,
 * hands it to Android's installer and deletes the file. Updates run one after another so only one confirmation is ever on
 * screen. Main thread only (the download runs on a worker thread and posts back).
 */
class UpdateRunner(private val activity: Activity) {
    private class Job(val item: AppItem, val install: Boolean)

    val items = mutableStateListOf<AppItem>()
    var loaded by mutableStateOf(false)
        private set
    var running by mutableStateOf(false)
        private set
    var browserShowing by mutableStateOf(false)
        private set
    var browserMessage by mutableStateOf("")
        private set
    var toast by mutableStateOf<String?>(null)

    private val ui = Handler(Looper.getMainLooper())
    private val prefs: SharedPreferences = activity.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private val queue = ArrayDeque<Job>()
    private var current: Job? = null
    private var worker: Thread? = null
    private var destroyed = false
    private var pendingPack: Installer.Pack? = null
    private var pendingItem: AppItem? = null

    val browser = Browser(activity) { showing, message ->
        browserShowing = showing
        if (showing) browserMessage = message
    }
    private val receiver: BroadcastReceiver

    init {
        Installer.cleanup(activity)
        receiver = Installer.receiver(activity, { go -> if (!destroyed) activity.startActivity(go) }) { pkg, err ->
            ui.post { installed(pkg, err) }
        }
    }

    private fun s(id: Int, vararg a: Any): String = activity.getString(id, *a)

    // ---- installed apps -----------------------------------------------------------------------

    /** Blocking; call off the main thread, then hand the result to [setItems]. */
    fun load(): List<AppItem> {
        val pm = activity.packageManager
        val out = LinkedHashMap<String, AppItem>()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (ri in pm.queryIntentActivities(launcher, 0)) {
            val pkg = ri.activityInfo.packageName
            if (out.containsKey(pkg) || pkg == activity.packageName) continue
            try {
                val ai = pm.getApplicationInfo(pkg, 0)
                if (ai.flags and ApplicationInfo.FLAG_SYSTEM != 0) continue
                val inst = installerOf(pm, pkg)
                if (inst == PLAY) continue
                val pi = pm.getPackageInfo(pkg, 0)
                val ver = pi.versionName ?: ""
                val f = prefs.getString("new:$pkg", null)
                val item = AppItem(
                    pkg = pkg,
                    label = ai.loadLabel(pm).toString(),
                    version = ver,
                    installer = installerLabel(pm, inst),
                    icon = ai.loadIcon(pm).toBitmapOrNull(),
                    found = if (f != null && Ver.compare(f, ver) > 0) f else null,
                    choice = choiceOf(pkg),
                    tracked = !prefs.getBoolean("off:$pkg", false),
                )
                item.code = Installer.longCode(pi)
                out[pkg] = item
            } catch (_: Exception) {
            }
        }
        val col = Collator.getInstance(Locale.getDefault())
        return out.values.sortedWith { a, b -> col.compare(a.label, b.label) }
    }

    fun setItems(list: List<AppItem>) {
        if (destroyed) return
        items.clear(); items.addAll(list)
        for (it in items) idle(it)
        loaded = true
    }

    private fun installerOf(pm: PackageManager, pkg: String): String? = try {
        if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(pkg)
    } catch (_: Exception) {
        null
    }

    private fun installerLabel(pm: PackageManager, inst: String?): String {
        if (inst == null || inst.endsWith("packageinstaller") || inst == "com.android.shell") return s(R.string.installer_manual)
        if (inst == activity.packageName) return s(R.string.installer_toolbox)
        return try { pm.getApplicationInfo(inst, 0).loadLabel(pm).toString() } catch (_: Exception) { inst }
    }

    private fun Drawable.toBitmapOrNull(): ImageBitmap? = try {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        setBounds(0, 0, size, size)
        draw(Canvas(bmp))
        bmp.asImageBitmap()
    } catch (_: Exception) {
        null
    }

    // ---- per-app settings ---------------------------------------------------------------------

    private fun choiceOf(pkg: String): Int {
        if (prefs.contains("choice:$pkg")) return prefs.getInt("choice:$pkg", Sources.MIRRORS)
        // Values from an earlier three-site version: LiteAPKs stays, the rest map to the two mirrors.
        return if (prefs.getInt("src:$pkg", 0) == 2) Sources.LITE else Sources.MIRRORS
    }

    fun toggleSource(it: AppItem) {
        if (current?.item === it) return
        val next = if (it.choice == Sources.LITE) Sources.MIRRORS else Sources.LITE
        prefs.edit().putInt("choice:${it.pkg}", next).remove("new:${it.pkg}").apply()
        it.choice = next
        it.found = null
        idle(it)
    }

    fun setTracked(it: AppItem, on: Boolean) {
        prefs.edit().putBoolean("off:${it.pkg}", !on).apply()
        it.tracked = on
    }

    fun siteName(choice: Int): String = if (choice == Sources.LITE) "LiteAPKs" else s(R.string.src_mirrors_name)

    // ---- status -------------------------------------------------------------------------------

    private fun status(it: AppItem, text: String, kind: StatusKind) {
        it.statusText = text; it.statusKind = kind
    }

    private fun idle(it: AppItem) {
        val v = it.version.ifEmpty { s(R.string.version_unknown) }
        val f = it.found
        if (f != null) status(it, "$v → $f", StatusKind.PRIMARY)
        else status(it, "$v · ${it.installer}", StatusKind.MUTED)
    }

    // ---- queue --------------------------------------------------------------------------------

    fun runOrStop() {
        if (running) stop(s(R.string.br_stopped)) else runAll()
    }

    private fun runAll() {
        var any = false
        for (it in items) if (it.tracked) { queue.add(Job(it, true)); any = true }
        if (!any) { toast = s(R.string.toast_none); return }
        for (j in queue) status(j.item, s(R.string.st_queued), StatusKind.MUTED)
        running = true
        next()
    }

    fun enqueue(it: AppItem) {
        if (current?.item === it) return
        if (queue.any { q -> q.item === it }) return
        queue.add(Job(it, it.found != null))
        status(it, s(R.string.st_queued), StatusKind.MUTED)
        if (!running) { running = true; next() }
    }

    fun stop(why: String) {
        worker?.interrupt(); worker = null
        val cur = current
        current = null
        browser.cancel(why)
        for (j in queue) idle(j.item)
        queue.clear()
        if (cur != null) idle(cur.item)
        pendingPack?.let { Installer.deleteTree(it.dir) }
        pendingPack = null; pendingItem = null
        running = false
    }

    fun cancelBrowser() = browser.cancel(s(R.string.br_cancelled))

    private fun next() {
        if (destroyed) return
        val j = queue.poll()
        current = j
        if (j == null) { running = false; return }
        val it = j.item
        status(it, s(R.string.st_checking, siteName(it.choice)), StatusKind.MUTED)
        Sources.find(it.choice, browser, Sources.App(it.pkg, it.label, it.version, it.code), object : Sources.Result {
            override fun found(f: Sources.Found) {
                if (j !== current) return
                if (Ver.compare(f.version, it.version) <= 0) {
                    it.found = null
                    prefs.edit().remove("new:${it.pkg}").apply()
                    status(it, s(R.string.st_uptodate, it.version, f.site, f.version), StatusKind.OK)
                    next()
                    return
                }
                it.found = f.version
                prefs.edit().putString("new:${it.pkg}", f.version).apply()
                if (!j.install) { idle(it); next(); return }
                fetch(j, f)
            }

            override fun fail(why: String) {
                if (j !== current) return
                status(it, why, StatusKind.WARN)
                next()
            }
        })
    }

    private fun fetch(j: Job, f: Sources.Found) {
        val it = j.item
        status(it, s(R.string.st_downloading, f.version, f.site), StatusKind.PRIMARY)
        browser.download(f.start, f.hosts, f.hop, f.hops, { url, ua, referer ->
            if (j !== current) return@download
            val t = Thread({
                try {
                    val file = Installer.download(activity, url, ua, referer, it.pkg) { p ->
                        ui.post {
                            if (j === current) {
                                status(
                                    it,
                                    if (p >= 0) s(R.string.st_downloading_pct, f.version, p.toInt()) else s(R.string.st_downloading, f.version, f.site),
                                    StatusKind.PRIMARY,
                                )
                            }
                        }
                    }
                    ui.post { if (j === current) status(it, s(R.string.st_verifying), StatusKind.PRIMARY) }
                    val pack = Installer.prepare(activity, file, it.pkg)
                    ui.post { if (j === current) install(it, pack) else Installer.deleteTree(pack.dir) }
                } catch (e: Exception) {
                    val m = e.message ?: e.javaClass.simpleName
                    Installer.deleteTree(File(Installer.workDir(activity), it.pkg + ".parts"))
                    File(Installer.workDir(activity), it.pkg + ".download").delete()
                    ui.post {
                        if (j === current) {
                            status(it, s(R.string.st_download_failed, m), StatusKind.DANGER)
                            next()
                        }
                    }
                }
            }, "app-update")
            worker = t
            t.start()
        }, object : Browser.Done {
            override fun ok(value: String?) {}
            override fun fail(why: String) {
                if (j !== current) return
                status(it, s(R.string.st_download_failed, why), StatusKind.DANGER)
                next()
            }
        })
    }

    private fun install(it: AppItem, pack: Installer.Pack) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            pendingPack = pack; pendingItem = it
            status(it, s(R.string.st_perm_needed), StatusKind.WARN)
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName)))
            return
        }
        status(it, s(R.string.st_installing, pack.version), StatusKind.PRIMARY)
        try {
            Installer.install(activity, it.pkg, pack)
        } catch (e: Exception) {
            status(it, s(R.string.st_install_failed, e.message ?: e.javaClass.simpleName), StatusKind.DANGER)
            next()
        }
    }

    /** Result broadcast from Android's installer. */
    private fun installed(pkg: String?, err: String?) {
        val cur = current
        if (destroyed || cur == null || cur.item.pkg != pkg) return
        val it = cur.item
        if (err == null) {
            try {
                val pi = activity.packageManager.getPackageInfo(it.pkg, 0)
                it.version = pi.versionName ?: ""
                it.code = Installer.longCode(pi)
            } catch (_: Exception) {
            }
            it.found = null
            prefs.edit().remove("new:${it.pkg}").apply()
            status(it, s(R.string.st_updated, it.version), StatusKind.OK)
        } else {
            status(it, s(R.string.st_not_installed, err), StatusKind.DANGER)
        }
        next()
    }

    fun onResume() {
        val p = pendingPack ?: return
        val it = pendingItem ?: return
        pendingPack = null; pendingItem = null
        if (activity.packageManager.canRequestPackageInstalls()) {
            install(it, p)
        } else {
            Installer.deleteTree(p.dir)
            status(it, s(R.string.st_perm_denied), StatusKind.WARN)
            next()
        }
    }

    fun onDestroy() {
        destroyed = true
        worker?.interrupt()
        queue.clear(); current = null
        browser.destroy()
        try { activity.unregisterReceiver(receiver) } catch (_: Exception) {}
        Installer.cleanup(activity)
    }

    companion object {
        private const val PLAY = "com.android.vending"
    }
}
