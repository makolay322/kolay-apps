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
import io.github.makolay322.core.update.AppUpdater
import io.github.makolay322.core.update.UpdateManifest
import io.github.makolay322.core.update.UpdateVerifier
import io.github.makolay322.toolbox.BuildConfig
import io.github.makolay322.toolbox.R
import java.io.File
import java.text.Collator
import java.util.ArrayDeque
import java.util.Locale

enum class StatusKind { MUTED, PRIMARY, OK, WARN, DANGER }

enum class UpdaterTab { KOLAY, OTHER }

class AppItem(
    val pkg: String,
    label: String,
    version: String,
    installer: String,
    icon: ImageBitmap?,
    found: String?,
    choice: Int,
    tracked: Boolean,
    installed: Boolean = true,
    val isKolay: Boolean = false,
) {
    var label by mutableStateOf(label)
    var version by mutableStateOf(version)
    var installer by mutableStateOf(installer)
    var icon by mutableStateOf(icon)
    var found by mutableStateOf(found)
    var statusText by mutableStateOf<String?>(null)
    var statusKind by mutableStateOf(StatusKind.MUTED)
    var choice by mutableStateOf(choice)
    var tracked by mutableStateOf(tracked)
    var installed by mutableStateOf(installed)
    var busy by mutableStateOf(false)
    var code: Long = 0
}

data class LoadResult(
    val kolay: List<AppItem>,
    val other: List<AppItem>,
    val catalog: List<GithubSource.CatalogApp>?,
    val catalogError: String?,
)

/**
 * Runs the app-update queue: Kolay apps are checked, installed, and updated from GitHub Releases (signed manifests);
 * other non-Play apps use the chosen web source. Jobs run one after another so only one installer confirmation is ever
 * on screen. Main thread only (network/download runs on a worker thread and posts back).
 */
class UpdateRunner(private val activity: Activity) {
    private class Job(val item: AppItem, val install: Boolean)

    val kolayItems = mutableStateListOf<AppItem>()
    val otherItems = mutableStateListOf<AppItem>()
    var loaded by mutableStateOf(false)
        private set
    var running by mutableStateOf(false)
        private set
    var catalogError by mutableStateOf<String?>(null)
        private set
    var retryingCatalog by mutableStateOf(false)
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

    // ---- loading apps & catalog ---------------------------------------------------------------

    /** Blocking; call off the main thread, then hand the result to [applyLoad]. */
    fun load(): LoadResult {
        var catList: List<GithubSource.CatalogApp>? = null
        var catErr: String? = null
        try {
            val raw = AppUpdater.fetch(GithubSource.CATALOG_URL, USER_AGENT, GithubSource.MAX_CATALOG_BYTES)
            catList = GithubSource.parseCatalog(String(raw, Charsets.UTF_8))
        } catch (e: Exception) {
            catErr = e.message ?: e.javaClass.simpleName
        }

        val pm = activity.packageManager
        val installedKolay = LinkedHashMap<String, AppItem>()
        val other = LinkedHashMap<String, AppItem>()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (ri in pm.queryIntentActivities(launcher, 0)) {
            val pkg = ri.activityInfo.packageName
            if (installedKolay.containsKey(pkg) || other.containsKey(pkg)) continue
            try {
                val ai = pm.getApplicationInfo(pkg, 0)
                if (ai.flags and ApplicationInfo.FLAG_SYSTEM != 0) continue
                val isKolay = GithubSource.isKolayPackage(pkg) || (catList != null && GithubSource.find(catList, pkg) != null)
                val inst = installerOf(pm, pkg)
                if (!isKolay) {
                    if (pkg == activity.packageName || inst == PLAY) continue
                }
                val item = buildInstalledItem(pm, pkg, ai, inst, isKolay)
                if (isKolay) installedKolay[pkg] = item else other[pkg] = item
            } catch (_: Exception) {
            }
        }

        // Merge catalog entries: check PackageManager directly for any catalog app not seen in launcher query,
        // and add uninstalled catalog apps so the Kolay tab can install them.
        if (catList != null) {
            for (entry in catList) {
                if (installedKolay.containsKey(entry.pkg)) continue
                val installedItem = try {
                    val ai = pm.getApplicationInfo(entry.pkg, 0)
                    buildInstalledItem(pm, entry.pkg, ai, installerOf(pm, entry.pkg), isKolay = true)
                } catch (_: Exception) {
                    null
                }
                installedKolay[entry.pkg] = installedItem ?: AppItem(
                    pkg = entry.pkg,
                    label = entry.displayLabel,
                    version = entry.versionName,
                    installer = "",
                    icon = null,
                    found = null,
                    choice = Sources.GITHUB,
                    tracked = true,
                    installed = false,
                    isKolay = true,
                )
            }
        }

        val col = Collator.getInstance(Locale.getDefault())
        val kolaySorted = installedKolay.values.sortedWith { a, b -> col.compare(a.label, b.label) }
        val otherSorted = other.values.sortedWith { a, b -> col.compare(a.label, b.label) }
        return LoadResult(kolaySorted, otherSorted, catList, catErr)
    }

    private fun buildInstalledItem(
        pm: PackageManager,
        pkg: String,
        ai: ApplicationInfo,
        inst: String?,
        isKolay: Boolean,
    ): AppItem {
        val pi = pm.getPackageInfo(pkg, 0)
        val ver = pi.versionName ?: ""
        val rawLabel = ai.loadLabel(pm).toString()
        val label = if (isKolay) GithubSource.displayName(rawLabel) else rawLabel
        val f = prefs.getString("new:$pkg", null)
        val item = AppItem(
            pkg = pkg,
            label = label,
            version = ver,
            installer = installerLabel(pm, inst),
            icon = ai.loadIcon(pm).toBitmapOrNull(),
            found = if (f != null && Ver.compare(f, ver) > 0) f else null,
            choice = if (isKolay) Sources.GITHUB else choiceOf(pkg),
            tracked = if (isKolay) true else !prefs.getBoolean("off:$pkg", false),
            installed = true,
            isKolay = isKolay,
        )
        item.code = Installer.longCode(pi)
        return item
    }

    fun applyLoad(res: LoadResult) {
        if (destroyed) return
        catalog = res.catalog
        catalogTried = res.catalog != null
        catalogError = res.catalogError
        kolayItems.clear(); kolayItems.addAll(res.kolay)
        otherItems.clear(); otherItems.addAll(res.other)
        for (it in kolayItems) idle(it)
        for (it in otherItems) idle(it)
        loaded = true
        retryingCatalog = false
    }

    fun retryCatalog() {
        if (retryingCatalog || running || destroyed) return
        retryingCatalog = true
        Thread({
            val res = load()
            ui.post { applyLoad(res) }
        }, "app-update-catalog-retry").start()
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

    // ---- per-app settings (Other tab) ---------------------------------------------------------

    private fun choiceOf(pkg: String): Int {
        if (prefs.contains("choice:$pkg")) return prefs.getInt("choice:$pkg", Sources.MIRRORS)
        // Values from an earlier three-site version: LiteAPKs stays, the rest map to the two mirrors.
        return if (prefs.getInt("src:$pkg", 0) == 2) Sources.LITE else Sources.MIRRORS
    }

    fun toggleSource(it: AppItem) {
        if (current?.item === it || it.isKolay || it.choice == Sources.GITHUB) return
        val next = if (it.choice == Sources.LITE) Sources.MIRRORS else Sources.LITE
        prefs.edit().putInt("choice:${it.pkg}", next).remove("new:${it.pkg}").apply()
        it.choice = next
        it.found = null
        idle(it)
    }

    fun setTracked(it: AppItem, on: Boolean) {
        if (it.isKolay) return
        prefs.edit().putBoolean("off:${it.pkg}", !on).apply()
        it.tracked = on
    }

    fun siteName(choice: Int): String = when (choice) {
        Sources.GITHUB -> s(R.string.src_github_name)
        Sources.LITE -> s(R.string.src_lite_name)
        else -> s(R.string.src_mirrors_name)
    }

    // ---- status -------------------------------------------------------------------------------

    private fun status(it: AppItem, text: String, kind: StatusKind) {
        it.statusText = text; it.statusKind = kind
    }

    private fun idle(it: AppItem) {
        it.busy = false
        val v = it.version.ifEmpty { s(R.string.version_unknown) }
        if (!it.installed) {
            status(it, s(R.string.st_not_yet_installed, v), StatusKind.MUTED)
            return
        }
        val f = it.found
        if (f != null) status(it, "$v → $f", StatusKind.PRIMARY)
        else status(it, "$v · ${it.installer}", StatusKind.MUTED)
    }

    // ---- queue --------------------------------------------------------------------------------

    fun runOrStop(tab: UpdaterTab) {
        if (running) {
            stop(s(R.string.br_stopped))
            return
        }
        when (tab) {
            UpdaterTab.KOLAY -> runKolay()
            UpdaterTab.OTHER -> runOther()
        }
    }

    private fun runKolay() {
        var any = false
        for (it in kolayItems) {
            if (it.installed) {
                queue.add(Job(it, true))
                any = true
            }
        }
        if (!any) { toast = s(R.string.toast_none_kolay); return }
        for (j in queue) {
            j.item.busy = true
            status(j.item, s(R.string.st_queued), StatusKind.MUTED)
        }
        running = true
        next()
    }

    private fun runOther() {
        var any = false
        for (it in otherItems) {
            if (it.tracked) {
                queue.add(Job(it, true))
                any = true
            }
        }
        if (!any) { toast = s(R.string.toast_none); return }
        for (j in queue) {
            j.item.busy = true
            status(j.item, s(R.string.st_queued), StatusKind.MUTED)
        }
        running = true
        next()
    }

    fun enqueue(it: AppItem) {
        if (!it.installed) {
            installKolay(it)
            return
        }
        if (current?.item === it) return
        if (queue.any { q -> q.item === it }) return
        it.busy = true
        queue.add(Job(it, it.found != null))
        status(it, s(R.string.st_queued), StatusKind.MUTED)
        if (!running) { running = true; next() }
    }

    fun installKolay(it: AppItem) {
        if (!it.isKolay || it.installed) return
        if (current?.item === it) return
        if (queue.any { q -> q.item === it }) return
        it.busy = true
        queue.add(Job(it, install = true))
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
        if (catalog == null) catalogTried = false
    }

    fun cancelBrowser() = browser.cancel(s(R.string.br_cancelled))

    private fun next() {
        if (destroyed) return
        val j = queue.poll()
        current = j
        if (j == null) {
            running = false
            if (catalog == null) catalogTried = false
            return
        }
        route(j)
    }

    // ---- Kolay apps: GitHub Releases ----------------------------------------------------------

    private var catalog: List<GithubSource.CatalogApp>? = null
    private var catalogTried = false
    private var lastCatalogErr = ""

    /** Kolay apps go to GitHub Releases; everything else to the chosen web source. */
    private fun route(j: Job) {
        val it = j.item
        status(it, s(R.string.st_checking, siteName(it.choice)), StatusKind.MUTED)
        if (it.isKolay) {
            if (!catalogTried) { fetchCatalog(j); return }
            val cat = catalog
            val entry = cat?.let { c -> GithubSource.find(c, it.pkg) }
            when {
                cat == null -> fail(j, s(R.string.f_gh_net, lastCatalogErr.ifEmpty { catalogError.orEmpty() }))
                entry == null -> fail(j, s(R.string.f_gh_none))
                else -> githubCheck(j, entry)
            }
            return
        }
        webCheck(j)
    }

    private fun fail(j: Job, why: String) {
        if (j !== current) return
        j.item.busy = false
        status(j.item, why, StatusKind.WARN)
        next()
    }

    private fun fetchCatalog(j: Job) {
        val t = Thread({
            var list: List<GithubSource.CatalogApp>? = null
            var err = ""
            try {
                val raw = AppUpdater.fetch(GithubSource.CATALOG_URL, USER_AGENT, GithubSource.MAX_CATALOG_BYTES)
                list = GithubSource.parseCatalog(String(raw, Charsets.UTF_8))
            } catch (e: Exception) {
                err = e.message ?: e.javaClass.simpleName
            }
            ui.post {
                if (destroyed) return@post
                catalog = list
                lastCatalogErr = err
                catalogTried = true
                if (list != null) {
                    catalogError = null
                    mergeCatalogEntries(list)
                } else {
                    catalogError = err
                }
                if (j === current) route(j)
            }
        }, "app-update-catalog")
        worker = t
        t.start()
    }

    private fun mergeCatalogEntries(list: List<GithubSource.CatalogApp>) {
        val existing = kolayItems.map { it.pkg }.toHashSet()
        var added = false
        for (entry in list) {
            if (existing.contains(entry.pkg)) continue
            val item = AppItem(
                pkg = entry.pkg,
                label = entry.displayLabel,
                version = entry.versionName,
                installer = "",
                icon = null,
                found = null,
                choice = Sources.GITHUB,
                tracked = true,
                installed = false,
                isKolay = true,
            )
            idle(item)
            kolayItems.add(item)
            added = true
        }
        if (added) {
            val col = Collator.getInstance(Locale.getDefault())
            val sorted = kolayItems.sortedWith { a, b -> col.compare(a.label, b.label) }
            kolayItems.clear()
            kolayItems.addAll(sorted)
        }
    }

    private fun githubCheck(j: Job, entry: GithubSource.CatalogApp) {
        val t = Thread({
            try {
                val prefix = GithubSource.downloadPrefix(entry.manifestUrl) ?: throw SecurityException("Untrusted manifest address")
                val raw = AppUpdater.fetch(entry.manifestUrl, USER_AGENT, GithubSource.MAX_MANIFEST_BYTES)
                val mf = UpdateVerifier.parseAndValidateManifest(String(raw, Charsets.UTF_8), prefix)
                ui.post { if (j === current) githubFound(j, mf) }
            } catch (e: Exception) {
                val bad = e is SecurityException || e is IllegalArgumentException
                val m = e.message ?: e.javaClass.simpleName
                ui.post { fail(j, if (bad) s(R.string.f_gh_bad) else s(R.string.f_gh_net, m)) }
            }
        }, "app-update-gh")
        worker = t
        t.start()
    }

    private fun githubFound(j: Job, mf: UpdateManifest) {
        val it = j.item
        if (it.installed) {
            if (!GithubSource.isNewer(mf.versionCode, it.code)) {
                it.found = null
                it.busy = false
                prefs.edit().remove("new:${it.pkg}").apply()
                status(it, s(R.string.st_uptodate, it.version, s(R.string.src_github_name), mf.versionName), StatusKind.OK)
                next()
                return
            }
            it.found = mf.versionName
            prefs.edit().putString("new:${it.pkg}", mf.versionName).apply()
            if (!j.install) { idle(it); next(); return }
        }
        status(it, s(R.string.st_downloading, mf.versionName, s(R.string.src_github_name)), StatusKind.PRIMARY)
        val requireInstalledCert = it.installed
        val t = Thread({
            val dir = File(Installer.workDir(activity), it.pkg + ".parts")
            val file = File(Installer.workDir(activity), it.pkg + ".download")
            try {
                file.parentFile?.mkdirs()
                AppUpdater.download(mf.url, USER_AGENT, file, mf.size)
                ui.post { if (j === current) status(it, s(R.string.st_verifying), StatusKind.PRIMARY) }
                val key = UpdateVerifier.normalizePemKey(BuildConfig.UPDATE_PUBKEY_B64)
                if (!UpdateVerifier.sha256(file).equals(mf.sha256, ignoreCase = true)) throw SecurityException("SHA-256 mismatch")
                if (!UpdateVerifier.verifySignature(file, UpdateVerifier.decodeBase64(mf.signature), listOf(key))) {
                    throw SecurityException("Signature mismatch")
                }
                AppUpdater.checkArchiveFor(activity, file, it.pkg, mf.versionCode, requireInstalledCert)
                Installer.deleteTree(dir); dir.mkdirs()
                val base = File(dir, "base.apk")
                if (!file.renameTo(base)) { file.copyTo(base, overwrite = true); file.delete() }
                val pack = Installer.Pack()
                pack.apks.add(base); pack.dir = dir; pack.version = mf.versionName; pack.code = mf.versionCode
                ui.post { if (j === current) install(it, pack) else Installer.deleteTree(dir) }
            } catch (e: Exception) {
                file.delete(); Installer.deleteTree(dir)
                val m = e.message ?: e.javaClass.simpleName
                ui.post {
                    if (j === current) {
                        it.busy = false
                        status(it, s(R.string.st_download_failed, m), StatusKind.DANGER)
                        next()
                    }
                }
            }
        }, "app-update")
        worker = t
        t.start()
    }

    private fun webCheck(j: Job) {
        val it = j.item
        Sources.find(it.choice, browser, Sources.App(it.pkg, it.label, it.version, it.code), object : Sources.Result {
            override fun found(f: Sources.Found) {
                if (j !== current) return
                if (Ver.compare(f.version, it.version) <= 0) {
                    it.found = null
                    it.busy = false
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
                it.busy = false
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
                            it.busy = false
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
                it.busy = false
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
            it.busy = false
            status(it, s(R.string.st_install_failed, e.message ?: e.javaClass.simpleName), StatusKind.DANGER)
            next()
        }
    }

    /** Result broadcast from Android's installer. */
    private fun installed(pkg: String?, err: String?) {
        val cur = current
        if (destroyed || cur == null || cur.item.pkg != pkg) return
        val it = cur.item
        it.busy = false
        if (err == null) {
            val wasInstalled = it.installed
            try {
                val pm = activity.packageManager
                val pi = pm.getPackageInfo(it.pkg, 0)
                val ai = pm.getApplicationInfo(it.pkg, 0)
                it.version = pi.versionName ?: ""
                it.code = Installer.longCode(pi)
                it.installed = true
                it.installer = installerLabel(pm, installerOf(pm, it.pkg))
                it.icon = ai.loadIcon(pm).toBitmapOrNull() ?: it.icon
                if (it.isKolay) it.label = GithubSource.displayName(ai.loadLabel(pm).toString())
            } catch (_: Exception) {
                it.installed = true
            }
            it.found = null
            prefs.edit().remove("new:${it.pkg}").apply()
            status(it, s(if (wasInstalled) R.string.st_updated else R.string.st_installed, it.version), StatusKind.OK)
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
            it.busy = false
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
        private const val USER_AGENT = "kolay-toolbox"
    }
}
