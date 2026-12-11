package io.github.makolay322.core.update

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class PendingUpdateOffer(
    val versionName: String,
    val versionCode: Long,
)

/**
 * GitHub Releases self-updater: checks manifest.json on launch (with cooldown) or on demand,
 * verifies SHA-256 + ECDSA P-256 signature + package name + higher versionCode + signing cert,
 * and installs in-place via PackageInstaller after user confirmation in a themed bottom sheet.
 */
object AppUpdater {
    const val ACTION_RESULT = "io.github.makolay322.core.update.INSTALL_RESULT"

    private const val LAUNCH_COOLDOWN_MS = 5L * 60 * 1000
    private const val OFFER_COOLDOWN_MS = 24L * 60 * 60 * 1000

    @Volatile
    var foreground: Boolean = false

    @Volatile
    private var activeConfig: UpdateConfig? = null

    private val _pendingOffer = MutableStateFlow<PendingUpdateOffer?>(null)
    val pendingOffer: StateFlow<PendingUpdateOffer?> = _pendingOffer.asStateFlow()

    fun configure(config: UpdateConfig) {
        activeConfig = config
    }

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("kolay_upd", Context.MODE_PRIVATE)

    fun check(
        activity: Activity,
        config: UpdateConfig,
        force: Boolean,
        onStatus: ((String) -> Unit)? = null,
    ) {
        configure(config)
        val appCtx = activity.applicationContext
        Thread({
            val res = run(appCtx, config, force)
            if (res == null) {
                if (force && onStatus != null) {
                    activity.runOnUiThread { onStatus("") }
                }
                return@Thread
            }
            activity.runOnUiThread {
                if (res == "ready") {
                    val stagedName = stagedName(appCtx)
                    onStatus?.invoke(appCtx.getString(R.string.upd_status_verified, stagedName))
                    offer(activity, force)
                } else if (force) {
                    if (onStatus != null) {
                        onStatus(res)
                    } else {
                        Toast.makeText(activity, res, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }, "kolay-upd").start()
    }

    @Synchronized
    fun run(c: Context, config: UpdateConfig, force: Boolean): String? {
        val p = sp(c)
        val now = System.currentTimeMillis()
        if (!force && now - p.getLong("last", 0L) < LAUNCH_COOLDOWN_MS) {
            return if (ready(c, config)) "ready" else null
        }

        val pubKeys = UpdateVerifier.parsePemPublicKeys(config.publicKeyPem)
        if (pubKeys.isEmpty()) {
            return if (force) c.getString(R.string.upd_err_no_key) else null
        }

        return try {
            val raw = fetch(config.manifestUrl, config.userAgent, 64 shl 10)
            p.edit().putLong("last", now).apply()
            val allowedPrefix = config.repoBase.trimEnd('/') + "/releases/download/"
            val mf = UpdateVerifier.parseAndValidateManifest(
                rawJson = String(raw, Charsets.UTF_8),
                allowedDownloadPrefix = allowedPrefix,
            )

            if (!UpdateVerifier.isUpdateNewer(mf.versionCode, installedVersionCode(c))) {
                clear(c, config)
                return c.getString(R.string.upd_status_up_to_date, installedVersionName(c))
            }
            if (ready(c, config) && p.getLong("staged_vc", 0L) == mf.versionCode) {
                return "ready"
            }

            val tmp = File(c.cacheDir, "upd.download")
            try {
                download(mf.url, config.userAgent, tmp, mf.size)
                val gotSha = UpdateVerifier.sha256(tmp)
                if (!gotSha.equals(mf.sha256, ignoreCase = true)) {
                    throw SecurityException(c.getString(R.string.upd_err_sha))
                }
                if (!UpdateVerifier.verifySignature(tmp, UpdateVerifier.decodeBase64(mf.signature), pubKeys)) {
                    throw SecurityException(c.getString(R.string.upd_err_sig))
                }
                checkArchive(c, tmp, mf.versionCode)

                val dest = stagedFile(c, config.apkFileName)
                dest.parentFile?.mkdirs()
                dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                }
                p.edit()
                    .putLong("staged_vc", mf.versionCode)
                    .putString("staged_name", mf.versionName)
                    .putString("staged_sha", gotSha)
                    .putString("staged_file", config.apkFileName)
                    .apply()
                "ready"
            } finally {
                tmp.delete()
            }
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            c.getString(R.string.upd_err_failed, detail)
        }
    }

    fun offer(activity: Activity, force: Boolean) {
        val cfg = activeConfig ?: return
        if (activity.isFinishing || activity.isDestroyed || !ready(activity, cfg)) return
        val p = sp(activity)
        val stagedVc = p.getLong("staged_vc", -1L)
        if (stagedVc <= 0L) return
        val now = System.currentTimeMillis()
        if (!force && p.getLong("offered_vc", 0L) == stagedVc && now - p.getLong("offered_at", 0L) < OFFER_COOLDOWN_MS) {
            return
        }
        p.edit().putLong("offered_vc", stagedVc).putLong("offered_at", now).apply()
        _pendingOffer.value = PendingUpdateOffer(stagedName(activity), stagedVc)
    }

    fun acceptPendingOffer(activity: Activity) {
        _pendingOffer.value = null
        installFg(activity)
    }

    fun dismissPendingOffer(context: Context) {
        val current = _pendingOffer.value
        if (current != null) {
            sp(context).edit()
                .putLong("offered_vc", current.versionCode)
                .putLong("offered_at", System.currentTimeMillis())
                .apply()
        }
        _pendingOffer.value = null
    }

    fun installFg(activity: Activity) {
        val cfg = activeConfig ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                activity,
                activity.getString(R.string.upd_allow_unknown_sources, cfg.appLabel),
                Toast.LENGTH_LONG,
            ).show()
            activity.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}"),
                ),
            )
            return
        }
        Toast.makeText(
            activity,
            activity.getString(R.string.upd_installing, cfg.appLabel),
            Toast.LENGTH_SHORT,
        ).show()
        Thread({
            try {
                install(activity, cfg)
            } catch (e: Exception) {
                activity.runOnUiThread {
                    val msg = activity.getString(R.string.upd_err_install, e.message ?: e.javaClass.simpleName)
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                }
            }
        }, "kolay-upd-install").start()
    }

    @Synchronized
    fun install(ctx: Context, config: UpdateConfig) {
        val c = ctx.applicationContext
        val apk = stagedFile(c, config.apkFileName)
        if (!ready(c, config)) throw IOException(c.getString(R.string.upd_err_no_staged))
        val wantSha = sp(c).getString("staged_sha", "").orEmpty()
        if (wantSha.isEmpty() || !UpdateVerifier.sha256(apk).equals(wantSha, ignoreCase = true)) {
            clear(c, config)
            throw IOException(c.getString(R.string.upd_err_corrupted))
        }

        sp(c).edit().putLong("installing_vc", sp(c).getLong("staged_vc", 0L)).apply()
        commitInstall(c, c.packageName, apk, config.apkFileName)
    }

    /** Streams [apk] into a PackageInstaller session for [packageName]; the result goes to [UpdateReceiver]. */
    fun commitInstall(c: Context, packageName: String, apk: File, sessionFileName: String) {
        val pi = c.packageManager.packageInstaller
        for (si in pi.mySessions) {
            if (!si.isActive) {
                runCatching { pi.abandonSession(si.sessionId) }
            }
        }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = pi.createSession(params)
        try {
            pi.openSession(sessionId).use { session ->
                FileInputStream(apk).use { input ->
                    session.openWrite(sessionFileName, 0, apk.length()).use { out ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                        session.fsync(out)
                    }
                }
                val cb = Intent(c, UpdateReceiver::class.java)
                    .setAction(ACTION_RESULT)
                    .setPackage(c.packageName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(c, sessionId, cb, flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { pi.abandonSession(sessionId) }
            throw e
        }
    }

    fun cleanupAfterUpgrade(c: Context) {
        val p = sp(c)
        val fileName = p.getString("staged_file", null)
        p.edit().remove("installing_vc").apply()
        val vc = p.getLong("staged_vc", 0L)
        if (vc <= installedVersionCode(c)) {
            if (!fileName.isNullOrBlank()) {
                stagedFile(c, fileName).delete()
            }
            p.edit()
                .remove("staged_vc")
                .remove("staged_name")
                .remove("staged_sha")
                .remove("staged_file")
                .remove("offered_vc")
                .remove("offered_at")
                .apply()
        }
    }

    private fun stagedFile(c: Context, apkFileName: String): File =
        File(File(c.filesDir, "upd"), apkFileName)

    fun stagedName(c: Context): String = sp(c).getString("staged_name", "").orEmpty()

    private fun ready(c: Context, config: UpdateConfig): Boolean {
        val vc = sp(c).getLong("staged_vc", 0L)
        if (vc > installedVersionCode(c) && stagedFile(c, config.apkFileName).isFile) return true
        if (vc != 0L || stagedFile(c, config.apkFileName).exists()) clear(c, config)
        return false
    }

    private fun clear(c: Context, config: UpdateConfig) {
        _pendingOffer.value = null
        stagedFile(c, config.apkFileName).delete()
        sp(c).edit()
            .remove("staged_vc")
            .remove("staged_name")
            .remove("staged_sha")
            .remove("staged_file")
            .remove("offered_vc")
            .remove("offered_at")
            .apply()
    }

    private fun checkArchive(c: Context, apk: File, expectedVc: Long) =
        checkArchiveFor(c, apk, c.packageName, expectedVc, requireInstalledCertMatch = true)

    /**
     * Verifies that [apk] is [packageName] at [expectedVc]. When the package is already installed
     * its signing certificate must match; when it is not (first install), only package + version
     * are checked (the ECDSA release signature is verified by the caller).
     */
    @Suppress("DEPRECATION")
    fun checkArchiveFor(
        c: Context,
        apk: File,
        packageName: String,
        expectedVc: Long,
        requireInstalledCertMatch: Boolean,
    ) {
        val pm = c.packageManager
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        val flag = if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archived = pm.getPackageArchiveInfo(apk.absolutePath, flag)
            ?: throw SecurityException(c.getString(R.string.upd_err_parse_apk))
        if (archived.packageName != packageName) {
            throw SecurityException(c.getString(R.string.upd_err_pkg))
        }
        val archivedVc = if (modern) archived.longVersionCode else archived.versionCode.toLong()
        if (archivedVc != expectedVc) {
            throw SecurityException(c.getString(R.string.upd_err_vc))
        }
        val mine = try {
            pm.getPackageInfo(packageName, flag)
        } catch (_: PackageManager.NameNotFoundException) {
            if (requireInstalledCertMatch) throw SecurityException(c.getString(R.string.upd_err_cert))
            return
        }
        // A rotated APK (v3 proof-of-rotation) lists the installed cert in its signing history.
        val archSigners = (
            if (modern) {
                archived.signingInfo?.let { si ->
                    (si.apkContentsSigners?.toList().orEmpty() + si.signingCertificateHistory?.toList().orEmpty())
                        .toTypedArray()
                }
            } else {
                archived.signatures
            }
            ) ?: throw SecurityException(c.getString(R.string.upd_err_cert))
        val mineSigners = (if (modern) mine.signingInfo?.apkContentsSigners else mine.signatures)
            ?: throw SecurityException(c.getString(R.string.upd_err_cert))
        if (!archSigners.any { a -> mineSigners.any { m -> a == m } }) {
            throw SecurityException(c.getString(R.string.upd_err_cert))
        }
    }

    @Suppress("DEPRECATION")
    fun installedVersionCode(c: Context): Long = try {
        val p = c.packageManager.getPackageInfo(c.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) p.longVersionCode else p.versionCode.toLong()
    } catch (_: Exception) {
        Long.MAX_VALUE
    }

    fun installedVersionName(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "1.0.0"
    } catch (_: Exception) {
        "1.0.0"
    }

    private fun openConn(urlStr: String, userAgent: String): HttpURLConnection {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", userAgent)
        conn.instanceFollowRedirects = true
        return conn
    }

    private fun requireTrusted(conn: HttpURLConnection) {
        val u = conn.url
        if (u.protocol != "https" || !UpdateVerifier.trustedHost(u.host)) {
            throw SecurityException("Untrusted host: ${u.host}")
        }
    }

    fun fetch(urlStr: String, userAgent: String, maxBytes: Int): ByteArray {
        val conn = openConn(urlStr, userAgent)
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            requireTrusted(conn)
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) throw IOException("Response too large")
                }
                return out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }

    fun download(urlStr: String, userAgent: String, dest: File, expectedBytes: Long) {
        val conn = openConn(urlStr, userAgent)
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            requireTrusted(conn)
            var total = 0L
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > expectedBytes) throw IOException("File larger than declared")
                        out.write(buf, 0, n)
                    }
                }
            }
            if (total != expectedBytes) throw IOException("Incomplete download")
        } finally {
            conn.disconnect()
        }
    }
}
