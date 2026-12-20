package io.github.makolay322.toolbox.updater;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.webkit.CookieManager;
import io.github.makolay322.toolbox.R;
import java.io.*;
import java.security.SecureRandom;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Download → unpack (plain APK, or an XAPK / APKM / APKS bundle of split APKs) → checks → Android's package installer.
 * Downloaded and unpacked files live in the cache and are deleted as soon as the installer has its own copy.
 */
public final class Installer {
    private Installer() {}

    static final String ACTION = "io.github.makolay322.toolbox.APP_UPDATE_RESULT";
    /** Random per-process token carried by our own result PendingIntent. Below Android 13 a runtime receiver cannot be made
     *  non-exported, so any app could send ACTION with a forged confirmation intent; without this token such a broadcast is ignored. */
    private static final String TOKEN = newToken();

    private static String newToken() {
        byte[] b = new byte[16]; new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder(); for (byte x : b) sb.append(String.format(Locale.ROOT, "%02x", x));
        return sb.toString();
    }
    private static final long MAX_BYTES = 2_000_000_000L;

    public static File workDir(Context ctx) { return new File(ctx.getCacheDir(), "app-updates"); }

    /** Removes anything left over from an earlier run (for example when the app was closed mid-download). */
    public static void cleanup(Context ctx) { deleteTree(workDir(ctx)); }

    /** Fetches the file the browser was about to download, with the browser's cookies and user agent. Blocking. */
    public static File download(Context ctx, String url, String ua, String referer, String pkg, LongConsumer percent) throws IOException {
        File dir = workDir(ctx); dir.mkdirs();
        File out = new File(dir, pkg + ".download");
        HttpURLConnection h = null;
        for (int redirects = 0; ; redirects++) {
            URL u = new URL(url);
            if (!"https".equals(u.getProtocol())) throw new IOException(ctx.getString(R.string.i_insecure));
            h = (HttpURLConnection) u.openConnection();
            h.setInstanceFollowRedirects(false);
            h.setConnectTimeout(20_000); h.setReadTimeout(60_000);
            if (ua != null) h.setRequestProperty("User-Agent", ua);
            if (referer != null && !referer.isEmpty()) h.setRequestProperty("Referer", referer);
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) h.setRequestProperty("Cookie", cookie);
            int code = h.getResponseCode();
            if (code >= 300 && code < 400 && h.getHeaderField("Location") != null && redirects < 8) {
                url = new URL(u, h.getHeaderField("Location")).toString();
                h.disconnect();
                continue;
            }
            if (code != 200) throw new IOException(ctx.getString(R.string.i_server, code));
            break;
        }
        String type = h.getContentType() == null ? "" : h.getContentType().toLowerCase(Locale.ROOT);
        if (type.startsWith("text/html")) throw new IOException(ctx.getString(R.string.i_html));
        long total = h.getContentLengthLong();
        if (total > MAX_BYTES) throw new IOException(ctx.getString(R.string.i_big));
        try (InputStream in = new BufferedInputStream(h.getInputStream()); OutputStream o = new FileOutputStream(out)) {
            byte[] b = new byte[65536]; int n; long got = 0; long last = -1;
            while ((n = in.read(b)) > 0) {
                o.write(b, 0, n); got += n;
                if (got > MAX_BYTES) throw new IOException(ctx.getString(R.string.i_big));
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException(ctx.getString(R.string.i_stopped));
                long p = total > 0 ? got * 100 / total : -1;
                if (p != last) { last = p; percent.accept(p); }
            }
        } catch (IOException e) { out.delete(); throw e; }
        finally { h.disconnect(); }
        return out;
    }

    /** What gets installed: one APK, or a base APK plus the split APKs this phone needs. */
    public static final class Pack {
        public final List<File> apks = new ArrayList<>();
        public File dir;
        public String version = ""; public long code;
    }

    private static final String[] ABIS = {"arm64_v8a", "armeabi_v7a", "armeabi", "x86_64", "x86", "mips64", "mips"};

    /** Unpacks the download and checks it belongs to {@code pkg}, is newer, and is signed like the installed app. */
    public static Pack prepare(Context ctx, File file, String pkg) throws IOException {
        Pack p = new Pack();
        p.dir = new File(workDir(ctx), pkg + ".parts");
        deleteTree(p.dir); p.dir.mkdirs();
        try (ZipFile z = new ZipFile(file)) {
            if (z.getEntry("AndroidManifest.xml") != null) {   // a plain APK
                File apk = new File(p.dir, "base.apk");
                if (!file.renameTo(apk)) copy(z, null, apk, file);
                p.apks.add(apk);
            } else {
                List<ZipEntry> splits = new ArrayList<>();
                java.util.Enumeration<? extends ZipEntry> en = z.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    String n = e.getName();
                    if (e.isDirectory() || !n.toLowerCase(Locale.ROOT).endsWith(".apk") || n.contains("..")) continue;
                    if (wanted(new File(n).getName())) splits.add(e);
                }
                if (splits.isEmpty()) throw new IOException(ctx.getString(R.string.i_noapk));
                for (ZipEntry e : splits) {
                    File out = new File(p.dir, new File(e.getName()).getName());
                    copy(z, e, out, null);
                    p.apks.add(out);
                }
            }
        } catch (java.util.zip.ZipException e) { throw new IOException(ctx.getString(R.string.i_notapk)); }
        finally { file.delete(); }

        PackageManager pm = ctx.getPackageManager();
        // The base APK: named base.apk / <package>.apk in bundles, otherwise the largest one Android can read.
        PackageInfo base = null; boolean named = false; long size = -1;
        for (File f : p.apks) {
            PackageInfo i = pm.getPackageArchiveInfo(f.getAbsolutePath(), SIGN_FLAGS);
            if (i == null || (i.splitNames != null && i.splitNames.length > 0)) continue;
            boolean n = f.getName().equalsIgnoreCase("base.apk") || f.getName().equalsIgnoreCase(pkg + ".apk");
            if (named && !n) continue;
            if (n && !named || f.length() > size) { base = i; named = n; size = f.length(); }
        }
        if (base == null) throw new IOException(ctx.getString(R.string.i_unread));
        if (!pkg.equals(base.packageName)) throw new IOException(ctx.getString(R.string.i_other, base.packageName));
        p.version = base.versionName == null ? "" : base.versionName;
        p.code = longCode(base);

        PackageInfo mine;
        try { mine = pm.getPackageInfo(pkg, SIGN_FLAGS); }
        catch (PackageManager.NameNotFoundException e) { throw new IOException(ctx.getString(R.string.i_gone)); }
        if (p.code <= longCode(mine)) throw new IOException(ctx.getString(R.string.i_notnewer, p.version));
        if (!sameSigner(signers(base), signers(mine)))
            throw new IOException(ctx.getString(R.string.i_sig));
        return p;
    }

    /** Split filter: architecture splits only for this phone's processors; densities, languages and features all stay. */
    private static boolean wanted(String name) {
        String n = name.toLowerCase(Locale.ROOT).replace('-', '_');
        for (String abi : ABIS) {
            if (n.endsWith("config." + abi + ".apk") || n.endsWith("." + abi + ".apk") || n.equals(abi + ".apk")) {
                for (String s : Build.SUPPORTED_ABIS) if (s.replace('-', '_').equals(abi)) return true;
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("deprecation")
    private static final int SIGN_FLAGS = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;

    @SuppressWarnings("deprecation")
    public static long longCode(PackageInfo i) { return Build.VERSION.SDK_INT >= 28 ? i.getLongVersionCode() : i.versionCode; }

    @SuppressWarnings("deprecation")
    private static Signature[] signers(PackageInfo i) {
        if (Build.VERSION.SDK_INT >= 28) return i.signingInfo == null ? null : i.signingInfo.getApkContentsSigners();
        return i.signatures;
    }

    private static boolean sameSigner(Signature[] a, Signature[] b) {
        if (a == null || b == null) return true;
        for (Signature x : a) for (Signature y : b) if (x.equals(y)) return true;
        return false;
    }

    /**
     * Hands the files to Android in one session and deletes them right after (the installer keeps its own copy).
     * The result arrives as a broadcast with {@link #ACTION}; see {@link #receiver}.
     */
    public static void install(Context ctx, String pkg, Pack p) throws IOException {
        PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(pkg);
        long size = 0; for (File f : p.apks) size += f.length();
        sp.setSize(size);
        if (Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);   // silent when Toolbox installed it last time
        if (Build.VERSION.SDK_INT >= 33) sp.setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE);
        int id = pi.createSession(sp);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            for (File f : p.apks) {
                try (InputStream in = new FileInputStream(f); OutputStream o = s.openWrite(f.getName(), 0, f.length())) {
                    byte[] b = new byte[65536]; int n;
                    while ((n = in.read(b)) > 0) o.write(b, 0, n);
                    s.fsync(o);
                }
            }
            Intent cb = new Intent(ACTION).setPackage(ctx.getPackageName()).putExtra("pkg", pkg).putExtra("tok", TOKEN);
            // Mutable on purpose: the system fills in the status extras.
            PendingIntent pend = PendingIntent.getBroadcast(ctx, id, cb, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            s.commit(pend.getIntentSender());
        } catch (IOException | RuntimeException e) {
            try { pi.abandonSession(id); } catch (Exception ignored) { }
            throw e;
        } finally { deleteTree(p.dir); }
    }

    /** Install outcome: {@code null} = success, otherwise a short localized reason. "Onay bekleniyor" states are handled inside. */
    public interface Outcome { void done(String pkg, String error); }

    /** Registers the result receiver; the confirmation screen is opened from it when Android asks for one. */
    @SuppressLint("UnspecifiedRegisterReceiverFlag")   // below 33 there is no flag; the token check guards it
    public static BroadcastReceiver receiver(Context ctx, Consumer<Intent> confirm, Outcome out) {
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (!TOKEN.equals(i.getStringExtra("tok"))) return;   // not from our own install session
                String pkg = i.getStringExtra("pkg");
                int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    Intent go = confirmIntent(i);
                    if (go != null) confirm.accept(go);
                    return;
                }
                if (st == PackageInstaller.STATUS_SUCCESS) { out.done(pkg, null); return; }
                out.done(pkg, reason(c, st, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)));
            }
        };
        IntentFilter f = new IntentFilter(ACTION);
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED);
        else ctx.registerReceiver(r, f);
        return r;
    }

    @SuppressWarnings("deprecation")
    private static Intent confirmIntent(Intent i) {
        return Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class) : i.getParcelableExtra(Intent.EXTRA_INTENT);
    }

    private static String reason(Context ctx, int st, String msg) {
        switch (st) {
            case PackageInstaller.STATUS_FAILURE_ABORTED: return ctx.getString(R.string.ir_aborted);
            case PackageInstaller.STATUS_FAILURE_CONFLICT: return ctx.getString(R.string.ir_conflict);
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE: return ctx.getString(R.string.ir_incompat);
            case PackageInstaller.STATUS_FAILURE_STORAGE: return ctx.getString(R.string.ir_storage);
            case PackageInstaller.STATUS_FAILURE_BLOCKED: return ctx.getString(R.string.ir_blocked);
            case PackageInstaller.STATUS_FAILURE_INVALID: return ctx.getString(R.string.ir_invalid);
            default: return msg == null || msg.isEmpty() ? ctx.getString(R.string.ir_failed) : ctx.getString(R.string.ir_failed_msg, msg);
        }
    }

    /** Deletes a file or a whole directory tree (best effort). */
    public static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.isDirectory() ? f.listFiles() : null;
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }

    private static void copy(ZipFile z, ZipEntry e, File out, File whole) throws IOException {
        try (InputStream in = e != null ? z.getInputStream(e) : new FileInputStream(whole); OutputStream o = new FileOutputStream(out)) {
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
        }
    }
}
