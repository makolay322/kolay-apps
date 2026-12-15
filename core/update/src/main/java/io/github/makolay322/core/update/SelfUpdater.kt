package io.github.makolay322.core.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

data class SelfUpdateConfig(
    val repoOwner: String,
    val repoName: String,
    val tagPrefix: String,
    val publicKeyB64: String,
)

/**
 * Automatic self-updater for Kolay apps distributed via GitHub Releases.
 *
 * Checks the app's `<tagPrefix>-latest/manifest.json` at launch (at most once every 6 hours),
 * downloads and verifies any newer signed APK (HTTPS trusted host, SHA-256, ECDSA P-256,
 * package name, versionCode, and installed signing certificate), and installs via
 * [PackageInstaller]. Failures are logged silently and retried on the next launch.
 */
object SelfUpdater {
    private const val TAG = "SelfUpdater"
    private const val PREFS = "kolay_self_update"
    private const val KEY_AUTO_UPDATE = "auto_update"
    private const val KEY_LAST_CHECK = "last_check_ms"

    private data class PendingUpdate(
        val apk: File,
        val versionName: String,
        val versionCode: Long,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val inProgress = AtomicBoolean(false)
    private val committing = AtomicBoolean(false)

    @Volatile private var attemptedThisProcess = false
    @Volatile private var activeActivity = WeakReference<Activity>(null)
    @Volatile private var pending: PendingUpdate? = null
    @Volatile private var pendingConfirm: Intent? = null
    @Volatile private var activeSessionId = -1
    @Volatile private var waitingForPermission = false
    @Volatile private var permissionPromptShown = false

    fun isAutoUpdateEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_UPDATE, true)

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_UPDATE, enabled).apply()
    }

    fun checkOnLaunch(activity: Activity, config: SelfUpdateConfig) {
        activeActivity = WeakReference(activity)
        if ("robolectric".equals(Build.FINGERPRINT, ignoreCase = true)) return
        if (!isAutoUpdateEnabled(activity)) return

        pending?.let {
            tryProceedPending(activity)
            return
        }

        if (attemptedThisProcess) return
        val appCtx = activity.applicationContext
        val lastCheck = prefs(appCtx).getLong(KEY_LAST_CHECK, 0L)
        val now = System.currentTimeMillis()
        if (!UpdateVerifier.shouldCheckNow(now, lastCheck)) return

        if (!inProgress.compareAndSet(false, true)) return
        attemptedThisProcess = true

        val pubKey = UpdateVerifier.normalizePemKey(config.publicKeyB64)
        if (pubKey.isEmpty()) {
            inProgress.set(false)
            return
        }

        Thread({
            try {
                runCheckAndPrepare(appCtx, config, pubKey)
            } catch (t: Throwable) {
                Log.w(TAG, "Update check failed: ${t.message}")
            } finally {
                inProgress.set(false)
            }
        }, "kolay-self-update").apply {
            isDaemon = true
            start()
        }
    }

    fun onResume(activity: Activity) {
        activeActivity = WeakReference(activity)
        if ("robolectric".equals(Build.FINGERPRINT, ignoreCase = true)) return

        pendingConfirm?.let { confirm ->
            pendingConfirm = null
            launchConfirm(activity, confirm)
            return
        }

        val ready = pending ?: return
        if (waitingForPermission) {
            waitingForPermission = false
            if (activity.packageManager.canRequestPackageInstalls()) {
                commitPending(activity, ready)
            } else {
                recordSuccessfulCheck(activity)
                clearPending()
            }
            return
        }
        if (!permissionPromptShown) {
            tryProceedPending(activity)
        }
    }

    internal fun onInstallResult(context: Context, sessionId: Int, status: Int, confirm: Intent?) {
        if (activeSessionId >= 0 && sessionId != activeSessionId) return
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                if (confirm == null) {
                    runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
                    Log.w(TAG, "Missing install confirmation intent for session $sessionId")
                    clearPending()
                    return
                }
                mainHandler.post {
                    val act = activeActivity.get()
                    if (act != null && !act.isFinishing && !act.isDestroyed) {
                        launchConfirm(act, confirm)
                    } else {
                        pendingConfirm = confirm
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> clearPending()
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                Log.i(TAG, "Update install cancelled by user")
                clearPending()
            }
            else -> {
                Log.w(TAG, "Update install failed with status $status")
                clearPending()
            }
        }
    }

    private fun runCheckAndPrepare(appCtx: Context, config: SelfUpdateConfig, pubKey: String) {
        val ua = "kolay-${config.tagPrefix}"
        val manifestUrl = UpdateVerifier.manifestUrl(config.repoOwner, config.repoName, config.tagPrefix)
        val allowedPrefix = UpdateVerifier.allowedDownloadPrefix(config.repoOwner, config.repoName, config.tagPrefix)

        val raw = AppUpdater.fetch(manifestUrl, ua, 64 shl 10)
        val mf = UpdateVerifier.parseAndValidateManifest(String(raw, Charsets.UTF_8), allowedPrefix)
        val installedVc = AppUpdater.installedVersionCode(appCtx)
        if (!UpdateVerifier.isUpdateNewer(mf.versionCode, installedVc)) {
            recordSuccessfulCheck(appCtx)
            cleanupCache(appCtx)
            return
        }

        val dir = File(appCtx.cacheDir, "self_update").apply { mkdirs() }
        val apk = File(dir, "update-${mf.versionCode}.apk")
        val alreadyVerified = apk.isFile && verifyApk(appCtx, apk, mf, pubKey)
        if (!alreadyVerified) {
            cleanupCache(appCtx)
            dir.mkdirs()
            val tmp = File(dir, "update.tmp")
            tmp.delete()
            try {
                AppUpdater.download(mf.url, ua, tmp, mf.size)
                if (!verifyApk(appCtx, tmp, mf, pubKey)) {
                    throw SecurityException("APK verification failed")
                }
                if (!tmp.renameTo(apk)) {
                    tmp.copyTo(apk, overwrite = true)
                    tmp.delete()
                }
            } catch (t: Throwable) {
                tmp.delete()
                apk.delete()
                throw t
            }
        }

        pending = PendingUpdate(apk, mf.versionName, mf.versionCode)
        permissionPromptShown = false
        mainHandler.post {
            activeActivity.get()?.let { act ->
                if (!act.isFinishing && !act.isDestroyed) {
                    tryProceedPending(act)
                }
            }
        }
    }

    private fun verifyApk(appCtx: Context, file: File, mf: UpdateManifest, pubKey: String): Boolean {
        return try {
            if (!UpdateVerifier.sha256(file).equals(mf.sha256, ignoreCase = true)) {
                Log.w(TAG, "SHA-256 mismatch")
                return false
            }
            val sig = UpdateVerifier.decodeBase64(mf.signature)
            if (!UpdateVerifier.verifySignature(file, sig, listOf(pubKey))) {
                Log.w(TAG, "Signature verification failed")
                return false
            }
            AppUpdater.checkArchiveFor(
                c = appCtx,
                apk = file,
                packageName = appCtx.packageName,
                expectedVc = mf.versionCode,
                requireInstalledCertMatch = true,
            )
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Archive verification failed: ${t.message}")
            false
        }
    }

    private fun tryProceedPending(activity: Activity) {
        val ready = pending ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        if (activity.packageManager.canRequestPackageInstalls()) {
            commitPending(activity, ready)
            return
        }
        if (permissionPromptShown) return
        permissionPromptShown = true
        UpdateDialogs.showInstallPermissionDialog(
            activity = activity,
            versionName = ready.versionName,
            onAllow = {
                waitingForPermission = true
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}"),
                )
                runCatching { activity.startActivity(intent) }.onFailure { e ->
                    waitingForPermission = false
                    Log.w(TAG, "Failed to open install permission settings: ${e.message}")
                    clearPending()
                }
            },
            onLater = {
                recordSuccessfulCheck(activity)
                clearPending()
            },
        )
    }

    private fun commitPending(activity: Activity, ready: PendingUpdate) {
        if (!committing.compareAndSet(false, true)) return
        val appCtx = activity.applicationContext
        runCatching {
            Toast.makeText(
                activity,
                activity.getString(R.string.upd_installing, ready.versionName),
                Toast.LENGTH_SHORT,
            ).show()
        }
        Thread({
            try {
                AppUpdater.commitInstall(
                    c = appCtx,
                    packageName = appCtx.packageName,
                    apk = ready.apk,
                    sessionFileName = "update.apk",
                ) { sessionId ->
                    activeSessionId = sessionId
                }
                recordSuccessfulCheck(appCtx)
            } catch (t: Throwable) {
                Log.w(TAG, "PackageInstaller commit failed: ${t.message}")
                clearPending()
            }
        }, "kolay-self-update-install").apply {
            isDaemon = true
            start()
        }
    }

    private fun launchConfirm(activity: Activity, confirm: Intent) {
        runCatching {
            activity.startActivity(confirm)
        }.onFailure { e ->
            Log.w(TAG, "Failed to launch system install confirmation: ${e.message}")
            clearPending()
        }
    }

    private fun clearPending() {
        val old = pending
        pending = null
        pendingConfirm = null
        activeSessionId = -1
        waitingForPermission = false
        permissionPromptShown = false
        committing.set(false)
        old?.apk?.delete()
    }

    private fun cleanupCache(context: Context) {
        runCatching { File(context.cacheDir, "self_update").deleteRecursively() }
    }

    private fun recordSuccessfulCheck(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
