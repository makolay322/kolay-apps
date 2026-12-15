package io.github.makolay322.core.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Download and install primitives for self-updating Kolay apps: trusted-host HTTPS fetches,
 * archive checks (package, versionCode, signing certificate), and PackageInstaller sessions.
 */
object AppUpdater {
    const val ACTION_RESULT = "io.github.makolay322.core.update.INSTALL_RESULT"

    @Suppress("DEPRECATION")
    fun installedVersionCode(c: Context): Long {
        val p = c.packageManager.getPackageInfo(c.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) p.longVersionCode else p.versionCode.toLong()
    }

    /** Streams [apk] into a PackageInstaller session for [packageName]; the result goes to [UpdateReceiver]. */
    fun commitInstall(
        c: Context,
        packageName: String,
        apk: File,
        sessionFileName: String,
        beforeCommit: (Int) -> Unit,
    ) {
        val pi = c.packageManager.packageInstaller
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
                beforeCommit(sessionId)
                session.commit(PendingIntent.getBroadcast(c, sessionId, cb, flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { pi.abandonSession(sessionId) }
            throw e
        }
    }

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
        val currentVc = if (modern) mine.longVersionCode else mine.versionCode.toLong()
        if (!UpdateVerifier.isUpdateNewer(archivedVc, currentVc)) {
            throw SecurityException(c.getString(R.string.upd_err_vc))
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
