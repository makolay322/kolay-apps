package app.kolay.fit.update

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.kolay.fit.MainActivity
import app.kolay.fit.R
import app.kolay.fit.data.StateStorage
import app.kolay.fit.model.AppLanguage
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * GitHub Releases self-updater: checks manifest.json on app launch (5-minute cooldown)
 * or manually from Settings, verifies SHA-256 + ECDSA P-256 signature + APK package/version/signing cert,
 * and installs in-place via PackageInstaller.
 */
object AppUpdater {
    const val REPO_BASE = "https://github.com/makolay322/Kolay-Fit/"
    const val MANIFEST_URL = REPO_BASE + "releases/latest/download/manifest.json"
    val UPDATE_PUBLIC_KEYS = listOf(
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEYGxW1zSE/iIflhb9QjHm8vwqLWV8fyelRzf/D/1dlXUP6oSJJzvWxGQV6kJ7yfn0W8ho1fLEF/khE+bJJPnj9g=="
    )

    const val ACTION_RESULT = "app.kolay.fit.INSTALL_RESULT"
    const val CHANNEL_UPD = "kolay_fit_upd"
    const val NOTIF_READY = 7101
    const val NOTIF_DONE = 7102

    private const val LAUNCH_COOLDOWN_MS = 5L * 60 * 1000
    private const val OFFER_COOLDOWN_MS = 24L * 60 * 60 * 1000
    private const val MAX_APK_BYTES = 50L shl 20

    fun trustedHost(host: String?): Boolean =
        host != null && (host == "github.com" || host.endsWith(".githubusercontent.com"))

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("upd", Context.MODE_PRIVATE)

    private fun lang(c: Context): AppLanguage =
        runCatching { StateStorage.load(c).language }.getOrDefault(AppLanguage.TR)

    fun check(
        activity: Activity,
        force: Boolean,
        onStatus: ((String) -> Unit)? = null
    ) {
        val appCtx = activity.applicationContext
        Thread({
            val res = run(appCtx, force)
            if (res == null) {
                if (force && onStatus != null) {
                    activity.runOnUiThread { onStatus("") }
                }
                return@Thread
            }
            activity.runOnUiThread {
                if (res == "ready") {
                    val tr = lang(appCtx) == AppLanguage.TR
                    onStatus?.invoke(
                        if (tr) "Yeni sürüm doğrulandı (${stagedName(appCtx)})"
                        else "Update verified (${stagedName(appCtx)})"
                    )
                    offer(activity, force)
                } else if (force) {
                    if (onStatus != null) {
                        onStatus(res)
                    } else {
                        Toast.makeText(activity, res, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }, "kolay-fit-upd").start()
    }

    @Synchronized
    fun run(c: Context, force: Boolean): String? {
        val p = sp(c)
        val now = System.currentTimeMillis()
        if (!force && now - p.getLong("last", 0L) < LAUNCH_COOLDOWN_MS) {
            return if (ready(c)) "ready" else null
        }
        val tr = lang(c) == AppLanguage.TR
        return try {
            val raw = fetch(MANIFEST_URL, 64 shl 10)
            p.edit().putLong("last", now).apply()
            val mf = JSONObject(String(raw, Charsets.UTF_8))
            val vc = mf.getLong("versionCode")
            val vn = mf.optString("versionName", vc.toString())
            val url = mf.getString("url")
            val sha = mf.getString("sha256").lowercase(Locale.US)
            val sig = mf.getString("signature")
            val size = mf.getLong("size")

            if (!url.startsWith(REPO_BASE + "releases/download/")) {
                throw SecurityException(if (tr) "Beklenmeyen indirme adresi" else "Unexpected download URL")
            }
            if (size <= 0 || size > MAX_APK_BYTES) {
                throw IOException(if (tr) "Geçersiz APK boyutu" else "Invalid APK size")
            }
            if (vc <= installedVersionCode(c)) {
                clear(c)
                return if (tr) "Güncel (v${installedVersionName(c)})" else "Up to date (v${installedVersionName(c)})"
            }
            if (ready(c) && p.getLong("staged_vc", 0L) == vc) {
                return "ready"
            }

            val tmp = File(c.cacheDir, "upd.download")
            try {
                download(url, tmp, size)
                val gotSha = UpdateVerifier.sha256(tmp)
                if (!gotSha.equals(sha, ignoreCase = true)) {
                    throw SecurityException(if (tr) "SHA-256 uyuşmuyor" else "SHA-256 mismatch")
                }
                if (!UpdateVerifier.verifySignature(tmp, UpdateVerifier.decodeBase64(sig), UPDATE_PUBLIC_KEYS)) {
                    throw SecurityException(if (tr) "Güncelleme imzası doğrulanamadı" else "Signature verification failed")
                }
                checkArchive(c, tmp, vc, tr)

                val dest = stagedFile(c)
                dest.parentFile?.mkdirs()
                dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                }
                p.edit()
                    .putLong("staged_vc", vc)
                    .putString("staged_name", vn)
                    .putString("staged_sha", gotSha)
                    .apply()
                "ready"
            } finally {
                tmp.delete()
            }
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            if (tr) "Güncelleme denetlenemedi: $detail" else "Update check failed: $detail"
        }
    }

    fun offer(activity: Activity, force: Boolean) {
        if (activity.isFinishing || activity.isDestroyed || !ready(activity)) return
        if (force) {
            installFg(activity)
            return
        }
        val p = sp(activity)
        val stagedVc = p.getLong("staged_vc", -1L)
        val now = System.currentTimeMillis()
        if (stagedVc <= 0L) return
        if (p.getLong("offered_vc", 0L) == stagedVc && now - p.getLong("offered_at", 0L) < OFFER_COOLDOWN_MS) {
            return
        }
        p.edit().putLong("offered_vc", stagedVc).putLong("offered_at", now).apply()
        val tr = lang(activity) == AppLanguage.TR
        try {
            AlertDialog.Builder(activity)
                .setTitle(if (tr) "Yeni sürüm hazır" else "Update ready")
                .setMessage(
                    if (tr) "Kolay Fit ${stagedName(activity)} indirildi ve doğrulandı. Şimdi kurulsun mu?"
                    else "Kolay Fit ${stagedName(activity)} has been downloaded and verified. Install now?"
                )
                .setPositiveButton(if (tr) "Şimdi kur" else "Install now") { _, _ -> installFg(activity) }
                .setNegativeButton(if (tr) "Sonra" else "Later") { _, _ ->
                    p.edit().putLong("offered_vc", stagedVc).putLong("offered_at", System.currentTimeMillis()).apply()
                }
                .setOnCancelListener {
                    p.edit().putLong("offered_vc", stagedVc).putLong("offered_at", System.currentTimeMillis()).apply()
                }
                .show()
        } catch (_: RuntimeException) {
            // Avoid BadTokenException if window tears down concurrently.
        }
    }

    fun installFg(activity: Activity) {
        val tr = lang(activity) == AppLanguage.TR
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                activity,
                if (tr) "Kurulum için önce 'Bu kaynaktan yüklemeye izin ver' ayarını açın."
                else "Please allow 'Install unknown apps' for Kolay Fit first.",
                Toast.LENGTH_LONG
            ).show()
            activity.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}")
                )
            )
            return
        }
        Toast.makeText(
            activity,
            if (tr) "Kolay Fit güncelleniyor…" else "Updating Kolay Fit…",
            Toast.LENGTH_SHORT
        ).show()
        Thread({
            try {
                install(activity)
            } catch (e: Exception) {
                activity.runOnUiThread {
                    val msg = if (tr) "Güncelleme kurulamadı: ${e.message}" else "Install failed: ${e.message}"
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                }
            }
        }, "kolay-fit-install").start()
    }

    @Synchronized
    fun install(ctx: Context) {
        val c = ctx.applicationContext
        val tr = lang(c) == AppLanguage.TR
        val apk = stagedFile(c)
        if (!ready(c)) throw IOException(if (tr) "İndirilmiş güncelleme yok" else "No staged update")
        val wantSha = sp(c).getString("staged_sha", "") ?: ""
        if (wantSha.isEmpty() || !UpdateVerifier.sha256(apk).equals(wantSha, ignoreCase = true)) {
            clear(c)
            throw IOException(if (tr) "İndirilen dosya bozulmuş, yeniden indirilecek" else "Staged APK corrupted; will re-download")
        }

        val pi = c.packageManager.packageInstaller
        for (si in pi.mySessions) {
            if (!si.isActive) {
                runCatching { pi.abandonSession(si.sessionId) }
            }
        }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = pi.createSession(params)
        try {
            pi.openSession(sessionId).use { session ->
                FileInputStream(apk).use { input ->
                    session.openWrite("kolay-fit", 0, apk.length()).use { out ->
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
                sp(c).edit().putLong("installing_vc", sp(c).getLong("staged_vc", 0L)).apply()
                session.commit(PendingIntent.getBroadcast(c, sessionId, cb, flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { pi.abandonSession(sessionId) }
            throw e
        }
    }

    fun afterUpdate(c: Context) {
        val vc = sp(c).getLong("installing_vc", 0L)
        sp(c).edit().remove("installing_vc").apply()
        ready(c)
        if (vc > 0 && installedVersionCode(c) >= vc) {
            val tr = lang(c) == AppLanguage.TR
            val title = if (tr) "Kolay Fit güncellendi (v${installedVersionName(c)})" else "Kolay Fit updated (v${installedVersionName(c)})"
            val body = if (tr) "Açmak için dokunun." else "Tap to open."
            notifyUpdate(c, NOTIF_DONE, title, body, openAppIntent(c))
        }
    }

    fun openAppIntent(c: Context): Intent =
        Intent(c, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun notifyUpdate(c: Context, nid: Int, title: String, text: String, target: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                c,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_UPD,
                        "App Updates",
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
            val pi = PendingIntent.getActivity(
                c,
                nid,
                target,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notif = NotificationCompat.Builder(c, CHANNEL_UPD)
                .setSmallIcon(R.drawable.ic_notif_flame)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setTimeoutAfter(24L * 3600 * 1000)
                .build()
            NotificationManagerCompat.from(c).notify(nid, notif)
        } catch (_: SecurityException) {
            // Ignored if notification permission was revoked
        } catch (_: Exception) {
            // Ignored
        }
    }

    fun clearNotifs(c: Context) {
        runCatching {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm?.cancel(NOTIF_DONE)
            nm?.cancel(NOTIF_READY)
        }
    }

    fun stagedFile(c: Context): File =
        File(File(c.filesDir, "upd"), "Kolay-Fit.apk")

    fun stagedName(c: Context): String =
        if (ready(c)) sp(c).getString("staged_name", "") ?: "" else ""

    fun ready(c: Context): Boolean {
        val vc = sp(c).getLong("staged_vc", 0L)
        if (vc > installedVersionCode(c) && stagedFile(c).isFile) return true
        if (vc != 0L || stagedFile(c).exists()) clear(c)
        return false
    }

    fun clear(c: Context) {
        stagedFile(c).delete()
        sp(c).edit()
            .remove("staged_vc")
            .remove("staged_name")
            .remove("staged_sha")
            .remove("offered_vc")
            .remove("offered_at")
            .apply()
    }

    @Suppress("DEPRECATION")
    private fun checkArchive(c: Context, apk: File, vc: Long, tr: Boolean) {
        val pm = c.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val archived = pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: throw SecurityException(if (tr) "APK okunamadı" else "Failed to parse APK")
            if (archived.packageName != c.packageName) {
                throw SecurityException(if (tr) "Paket adı uyuşmuyor" else "Package name mismatch")
            }
            if (archived.longVersionCode != vc) {
                throw SecurityException(if (tr) "Sürüm numarası manifest ile uyuşmuyor" else "Version code mismatch")
            }
            val mine = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val archSigners = archived.signingInfo?.apkContentsSigners ?: throw SecurityException(if (tr) "APK imzası okunamadı" else "Missing archive signers")
            val mineSigners = mine.signingInfo?.apkContentsSigners ?: throw SecurityException(if (tr) "Mevcut imza okunamadı" else "Missing installed signers")
            val matched = archSigners.any { aSig -> mineSigners.any { mSig -> aSig == mSig } }
            if (!matched) {
                throw SecurityException(if (tr) "APK imzası bu uygulamayla aynı değil" else "APK signing certificate mismatch")
            }
        } else {
            val archived = pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNATURES)
                ?: throw SecurityException(if (tr) "APK okunamadı" else "Failed to parse APK")
            if (archived.packageName != c.packageName) {
                throw SecurityException(if (tr) "Paket adı uyuşmuyor" else "Package name mismatch")
            }
            if (archived.versionCode.toLong() != vc) {
                throw SecurityException(if (tr) "Sürüm numarası manifest ile uyuşmuyor" else "Version code mismatch")
            }
            val mine = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNATURES)
            val archSigners = archived.signatures ?: throw SecurityException(if (tr) "APK imzası okunamadı" else "Missing archive signatures")
            val mineSigners = mine.signatures ?: throw SecurityException(if (tr) "Mevcut imza okunamadı" else "Missing installed signatures")
            val matched = archSigners.any { aSig -> mineSigners.any { mSig -> aSig == mSig } }
            if (!matched) {
                throw SecurityException(if (tr) "APK imzası bu uygulamayla aynı değil" else "APK signing certificate mismatch")
            }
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

    private fun openConn(urlStr: String): HttpURLConnection {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", "kolay-fit")
        conn.instanceFollowRedirects = true
        return conn
    }

    private fun requireTrusted(conn: HttpURLConnection) {
        val u = conn.url
        if (u.protocol != "https" || !trustedHost(u.host)) {
            throw SecurityException("Untrusted host: ${u.host}")
        }
    }

    private fun fetch(urlStr: String, maxBytes: Int): ByteArray {
        val conn = openConn(urlStr)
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

    private fun download(urlStr: String, dest: File, expectedBytes: Long) {
        val conn = openConn(urlStr)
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
