package app.kolay.panel;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Açılışta en fazla 6 saatte bir GitHub Releases'ten imzalı güncellemeyi kontrol edip kurar. */
final class SelfUpdate {
    private SelfUpdate() {}

    static final String ACTION_RESULT = "app.kolay.panel.SELF_UPDATE_RESULT";
    private static final String TAG = "SelfUpdate";
    private static final String KEY_AUTO = "auto_update";
    private static final String KEY_LAST_CHECK = "last_update_check_ms";

    private static final class Pending {
        final File apk;
        final String versionName;
        Pending(File apk, String versionName) { this.apk = apk; this.versionName = versionName; }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean IN_PROGRESS = new AtomicBoolean(false);
    private static final AtomicBoolean COMMITTING = new AtomicBoolean(false);

    private static volatile boolean attemptedThisProcess;
    private static volatile WeakReference<MainActivity> activeActivity = new WeakReference<>(null);
    private static volatile Pending pending;
    private static volatile Intent pendingConfirm;
    private static volatile int activeSessionId = -1;
    private static volatile boolean waitingForPermission;
    private static volatile boolean permissionPromptShown;

    static boolean isAutoUpdateEnabled(Context c) {
        return Store.prefs(c).getBoolean(KEY_AUTO, true);
    }

    static void setAutoUpdateEnabled(Context c, boolean enabled) {
        Store.prefs(c).edit().putBoolean(KEY_AUTO, enabled).apply();
    }

    static void checkOnLaunch(MainActivity a) {
        activeActivity = new WeakReference<>(a);
        if (!isAutoUpdateEnabled(a)) return;
        if (pending != null) {
            tryProceedPending(a);
            return;
        }
        if (attemptedThisProcess) return;
        final Context appCtx = a.getApplicationContext();
        long last = Store.prefs(appCtx).getLong(KEY_LAST_CHECK, 0L);
        if (!SelfUpdateVerifier.shouldCheckNow(System.currentTimeMillis(), last, SelfUpdateVerifier.CHECK_INTERVAL_MS)) {
            return;
        }
        if (!IN_PROGRESS.compareAndSet(false, true)) return;
        attemptedThisProcess = true;
        if (UpdateBuild.PUBKEY_B64 == null || UpdateBuild.PUBKEY_B64.isEmpty()) {
            IN_PROGRESS.set(false);
            return;
        }

        Thread t = new Thread(() -> {
            try {
                runCheckAndPrepare(appCtx);
            } catch (Throwable e) {
                Log.w(TAG, "Update check failed: " + e.getMessage());
            } finally {
                IN_PROGRESS.set(false);
            }
        }, "portal-self-update");
        t.setDaemon(true);
        t.start();
    }

    static void onResume(MainActivity a) {
        activeActivity = new WeakReference<>(a);
        Intent confirm = pendingConfirm;
        if (confirm != null) {
            pendingConfirm = null;
            launchConfirm(a, confirm);
            return;
        }
        Pending ready = pending;
        if (ready == null) return;
        if (waitingForPermission) {
            waitingForPermission = false;
            if (canInstall(a)) {
                commitPending(a, ready);
            } else {
                recordSuccessfulCheck(a);
                clearPending();
            }
            return;
        }
        if (!permissionPromptShown) tryProceedPending(a);
    }

    @SuppressWarnings("deprecation")
    static void onInstallResult(Context context, int sessionId, int status, Intent confirm) {
        if (activeSessionId >= 0 && sessionId != activeSessionId) return;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (confirm == null) {
                try { context.getPackageManager().getPackageInstaller().abandonSession(sessionId); } catch (Exception ignored) {}
                Log.w(TAG, "Missing install confirmation intent");
                clearPending();
                return;
            }
            MAIN.post(() -> {
                MainActivity act = activeActivity.get();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    launchConfirm(act, confirm);
                } else {
                    pendingConfirm = confirm;
                }
            });
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            clearPending();
        } else {
            Log.w(TAG, "Install ended with status " + status);
            clearPending();
        }
    }

    private static void runCheckAndPrepare(Context appCtx) throws Exception {
        String ua = "kolay-" + UpdateBuild.TAG_PREFIX;
        String manifestUrl = SelfUpdateVerifier.manifestUrl(UpdateBuild.REPO_OWNER, UpdateBuild.REPO_NAME, UpdateBuild.TAG_PREFIX);
        String allowedPrefix = SelfUpdateVerifier.allowedDownloadPrefix(UpdateBuild.REPO_OWNER, UpdateBuild.REPO_NAME, UpdateBuild.TAG_PREFIX);

        byte[] raw = fetch(manifestUrl, ua, 64 << 10);
        SelfUpdateVerifier.Manifest mf = SelfUpdateVerifier.parseAndValidateManifest(
            new String(raw, "UTF-8"), allowedPrefix, SelfUpdateVerifier.DEFAULT_MAX_APK_BYTES);

        long installedVc = installedVersionCode(appCtx);
        if (!SelfUpdateVerifier.isUpdateNewer(mf.versionCode, installedVc)) {
            recordSuccessfulCheck(appCtx);
            cleanupCache(appCtx);
            return;
        }

        File dir = new File(appCtx.getCacheDir(), "self_update");
        if (!dir.exists()) dir.mkdirs();
        File apk = new File(dir, "update-" + mf.versionCode + ".apk");
        if (!apk.isFile() || !verifyApk(appCtx, apk, mf)) {
            cleanupCache(appCtx);
            dir.mkdirs();
            File tmp = new File(dir, "update.tmp");
            tmp.delete();
            try {
                download(mf.url, ua, tmp, mf.size);
                if (!verifyApk(appCtx, tmp, mf)) throw new SecurityException("APK verification failed");
                if (!tmp.renameTo(apk)) throw new IOException("Failed to stage verified APK");
            } catch (Throwable e) {
                tmp.delete();
                apk.delete();
                throw e;
            }
        }

        pending = new Pending(apk, mf.versionName);
        permissionPromptShown = false;
        MAIN.post(() -> {
            MainActivity act = activeActivity.get();
            if (act != null && !act.isFinishing() && !act.isDestroyed()) tryProceedPending(act);
        });
    }

    private static boolean verifyApk(Context appCtx, File apk, SelfUpdateVerifier.Manifest mf) {
        try {
            if (!SelfUpdateVerifier.sha256(apk).equalsIgnoreCase(mf.sha256)) return false;
            byte[] sig = Verify.decodeBase64(mf.signature);
            if (!SelfUpdateVerifier.verifySignature(apk, sig, UpdateBuild.PUBKEY_B64)) return false;
            checkArchive(appCtx, apk, mf.versionCode);
            return true;
        } catch (Throwable e) {
            Log.w(TAG, "APK verification failed: " + e.getMessage());
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static long installedVersionCode(Context c) throws PackageManager.NameNotFoundException {
        PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
    }

    @SuppressWarnings("deprecation")
    private static void checkArchive(Context c, File apk, long expectedVc) throws Exception {
        PackageManager pm = c.getPackageManager();
        boolean modern = Build.VERSION.SDK_INT >= 28;
        int flag = modern ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo archived = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flag);
        if (archived == null) throw new SecurityException("Failed to parse APK");
        if (!c.getPackageName().equals(archived.packageName)) throw new SecurityException("Package mismatch");
        long archVc = modern ? archived.getLongVersionCode() : archived.versionCode;
        if (archVc != expectedVc) throw new SecurityException("Version code mismatch");
        PackageInfo mine = pm.getPackageInfo(c.getPackageName(), flag);
        long curVc = modern ? mine.getLongVersionCode() : mine.versionCode;
        if (!SelfUpdateVerifier.isUpdateNewer(archVc, curVc)) throw new SecurityException("Not newer");

        List<Signature> archSigs = new ArrayList<>();
        if (modern && archived.signingInfo != null) {
            Signature[] a1 = archived.signingInfo.getApkContentsSigners();
            Signature[] a2 = archived.signingInfo.getSigningCertificateHistory();
            if (a1 != null) for (Signature s : a1) archSigs.add(s);
            if (a2 != null) for (Signature s : a2) archSigs.add(s);
        } else if (archived.signatures != null) {
            for (Signature s : archived.signatures) archSigs.add(s);
        }
        Signature[] mineSigs = (modern && mine.signingInfo != null)
            ? mine.signingInfo.getApkContentsSigners() : mine.signatures;
        if (archSigs.isEmpty() || mineSigs == null || mineSigs.length == 0) {
            throw new SecurityException("Missing signing certificate");
        }
        boolean matched = false;
        for (Signature a : archSigs) {
            for (Signature m : mineSigs) {
                if (a.equals(m)) { matched = true; break; }
            }
            if (matched) break;
        }
        if (!matched) throw new SecurityException("Signing certificate mismatch");
    }

    private static boolean canInstall(Context c) {
        return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls();
    }

    private static void tryProceedPending(MainActivity a) {
        Pending ready = pending;
        if (ready == null || a.isFinishing() || a.isDestroyed()) return;
        if (canInstall(a)) {
            commitPending(a, ready);
            return;
        }
        if (permissionPromptShown) return;
        permissionPromptShown = true;
        KolayView.sheet(
            a,
            Language.text("Update ready (" + ready.versionName + ")", "Güncelleme hazır (" + ready.versionName + ")"),
            Language.text("Allow installing updates from this app to continue.", "Devam etmek için bu uygulamadan güncelleme kurulumuna izin verin."),
            Language.text("Allow", "İzin ver"),
            () -> {
                if (Build.VERSION.SDK_INT >= 26) {
                    waitingForPermission = true;
                    try {
                        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()));
                        a.startActivity(i);
                    } catch (Exception e) {
                        waitingForPermission = false;
                        Log.w(TAG, "Failed to open install permission settings: " + e.getMessage());
                        clearPending();
                    }
                }
            }
        );
    }

    private static void commitPending(MainActivity a, Pending ready) {
        if (!COMMITTING.compareAndSet(false, true)) return;
        final Context appCtx = a.getApplicationContext();
        try {
            Toast.makeText(
                a,
                Language.text("Installing update " + ready.versionName + "…", "Güncelleme kuruluyor: " + ready.versionName + "…"),
                Toast.LENGTH_SHORT
            ).show();
        } catch (Exception ignored) {}

        Thread t = new Thread(() -> {
            try {
                commitInstall(appCtx, ready.apk);
                recordSuccessfulCheck(appCtx);
            } catch (Throwable e) {
                Log.w(TAG, "PackageInstaller commit failed: " + e.getMessage());
                clearPending();
            }
        }, "portal-self-update-install");
        t.setDaemon(true);
        t.start();
    }

    private static void commitInstall(Context c, File apk) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        params.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int sessionId = pi.createSession(params);
        try (PackageInstaller.Session session = pi.openSession(sessionId)) {
            try (FileInputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("update.apk", 0, apk.length())) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                session.fsync(out);
            }
            Intent cb = new Intent(c, SelfUpdateReceiver.class)
                .setAction(ACTION_RESULT)
                .setPackage(c.getPackageName());
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            activeSessionId = sessionId;
            session.commit(PendingIntent.getBroadcast(c, sessionId, cb, flags).getIntentSender());
        } catch (Exception e) {
            try { pi.abandonSession(sessionId); } catch (Exception ignored) {}
            throw e;
        }
    }

    private static void launchConfirm(MainActivity a, Intent confirm) {
        try {
            a.startActivity(confirm);
        } catch (Exception e) {
            Log.w(TAG, "Failed to launch install confirmation: " + e.getMessage());
            clearPending();
        }
    }

    private static HttpURLConnection openConn(String urlStr, String ua) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", ua);
        conn.setInstanceFollowRedirects(true);
        return conn;
    }

    private static void requireTrusted(HttpURLConnection conn) {
        URL u = conn.getURL();
        if (!"https".equals(u.getProtocol()) || !SelfUpdateVerifier.trustedHost(u.getHost())) {
            throw new SecurityException("Untrusted host: " + u.getHost());
        }
    }

    private static byte[] fetch(String urlStr, String ua, int maxBytes) throws IOException {
        HttpURLConnection conn = openConn(urlStr, ua);
        try {
            if (conn.getResponseCode() != 200) throw new IOException("HTTP " + conn.getResponseCode());
            requireTrusted(conn);
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > maxBytes) throw new IOException("Response too large");
                }
                return out.toByteArray();
            }
        } finally {
            conn.disconnect();
        }
    }

    private static void download(String urlStr, String ua, File dest, long expectedBytes) throws IOException {
        HttpURLConnection conn = openConn(urlStr, ua);
        try {
            if (conn.getResponseCode() != 200) throw new IOException("HTTP " + conn.getResponseCode());
            requireTrusted(conn);
            long total = 0L;
            try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > expectedBytes) throw new IOException("File larger than declared");
                    out.write(buf, 0, n);
                }
            }
            if (total != expectedBytes) throw new IOException("Incomplete download");
        } finally {
            conn.disconnect();
        }
    }

    private static void clearPending() {
        Pending old = pending;
        pending = null;
        pendingConfirm = null;
        activeSessionId = -1;
        waitingForPermission = false;
        permissionPromptShown = false;
        COMMITTING.set(false);
        if (old != null) old.apk.delete();
    }

    private static void cleanupCache(Context c) {
        try {
            File dir = new File(c.getCacheDir(), "self_update");
            File[] fs = dir.listFiles();
            if (fs != null) for (File f : fs) f.delete();
            dir.delete();
        } catch (Exception ignored) {}
    }

    private static void recordSuccessfulCheck(Context c) {
        Store.prefs(c).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply();
    }
}
