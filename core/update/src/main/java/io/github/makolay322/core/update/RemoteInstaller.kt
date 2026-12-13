package io.github.makolay322.core.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

/** A third-party Kolay app that [RemoteInstaller] may download and install. */
data class RemoteTarget(
    val packageName: String,
    val label: String,
    /** `https://github.com/<owner>/<repo>`; every download must live under `<repoBase>/releases/download/`. */
    val repoBase: String,
    val manifestUrl: String,
    /** Pinned ECDSA P-256 public key (X.509 DER, base64) the app's releases are signed with. */
    val publicKeyB64: String,
    val userAgent: String = "kolay-hub",
)

/** An APK that passed every check and is ready to be handed to the system installer. */
data class PreparedInstall(
    val target: RemoteTarget,
    val apk: File,
    val versionName: String,
    val versionCode: Long,
)

/**
 * Downloads and installs another app from its own GitHub release manifest with the same checks
 * [AppUpdater] applies to itself: allowed download prefix, SHA-256, pinned ECDSA P-256 signature,
 * package name, versionCode and (for installed apps) the signing certificate.
 */
object RemoteInstaller {
    fun allowedPrefix(repoBase: String): String = repoBase.trimEnd('/') + "/releases/download/"

    @Suppress("DEPRECATION")
    fun installedVersionCode(c: Context, packageName: String): Long? = try {
        val p = c.packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) p.longVersionCode else p.versionCode.toLong()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun installedVersionName(c: Context, packageName: String): String? = try {
        c.packageManager.getPackageInfo(packageName, 0).versionName
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    /** Blocking (call off the main thread). Returns null when the installed version is already current. */
    fun prepare(c: Context, target: RemoteTarget, expectedCode: Long, updateOnly: Boolean): PreparedInstall? {
        val ctx = c.applicationContext
        val raw = AppUpdater.fetch(target.manifestUrl, target.userAgent, 64 shl 10)
        val mf = UpdateVerifier.parseAndValidateManifest(
            rawJson = String(raw, Charsets.UTF_8),
            allowedDownloadPrefix = allowedPrefix(target.repoBase),
        )
        if (mf.versionCode != expectedCode) throw SecurityException(ctx.getString(R.string.upd_err_vc))
        val installed = installedVersionCode(ctx, target.packageName)
        if (updateOnly && installed == null) return null
        if (installed != null && !UpdateVerifier.isUpdateNewer(mf.versionCode, installed)) return null

        val dir = File(ctx.cacheDir, "remote").apply { mkdirs() }
        val apk = File(dir, "${target.packageName}.apk")
        apk.delete()
        try {
            AppUpdater.download(mf.url, target.userAgent, apk, mf.size)
            if (!UpdateVerifier.sha256(apk).equals(mf.sha256, ignoreCase = true)) {
                throw SecurityException(ctx.getString(R.string.upd_err_sha))
            }
            val sig = UpdateVerifier.decodeBase64(mf.signature)
            if (!UpdateVerifier.verifySignature(apk, sig, listOf(target.publicKeyB64))) {
                throw SecurityException(ctx.getString(R.string.upd_err_sig))
            }
            AppUpdater.checkArchiveFor(ctx, apk, target.packageName, mf.versionCode, requireInstalledCertMatch = updateOnly || installed != null)
        } catch (e: Throwable) {
            apk.delete()
            throw e
        }
        return PreparedInstall(target, apk, mf.versionName, mf.versionCode)
    }

    /** Hands the verified APK to PackageInstaller; the system asks the user to confirm. */
    fun commit(c: Context, prepared: PreparedInstall, beforeCommit: (Int) -> Unit) {
        val ctx = c.applicationContext
        try {
            AppUpdater.commitInstall(ctx, prepared.target.packageName, prepared.apk, "${prepared.target.packageName}.apk", beforeCommit)
        } finally {
            prepared.apk.delete()
        }
    }
}
