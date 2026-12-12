package app.kolay.panel;

import android.app.Activity;
import android.app.Dialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.Map;

/**
 * GitHub Releases üzerinden kendi kendine güncelleme:
 * Açılışta (5 dk aralıkla) + arka planda 6 saatte bir ({@link UpdJob}) manifest.json denetlenir.
 * Yeni APK indirilir, SHA-256 + ECDSA P-256 imza + paket/sürüm/sertifika doğrulanır ve PackageInstaller
 * ile kurulur. Yerel sunucu bağlantısı gerektirmez.
 */
class Upd {
    static final String REPO_BASE = "https://github.com/makolay322/Kolay-Portal/";
    static final String MANIFEST_URL = REPO_BASE + "releases/latest/download/manifest.json";
    static final String[] UPDATE_PUBLIC_KEYS = {
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEU4d22S2kN5xt+adxdFnylAD7gZk/RdusZ2xthEIndt/31Ui4OKtFlt+kqxpNWZiSd4X6DRmdnEnhBE9iKbNguQ==",
    };

    static final String ACTION_RESULT = "app.kolay.panel.INSTALL_RESULT", EXTRA_BG = "bg";
    static final String CH = "upd";
    static final int N_READY = 71, N_DONE = 72;
    private static final long LAUNCH_COOLDOWN_MS = 5L * 60 * 1000;
    private static final long MAX_APK_BYTES = 50L << 20;

    static boolean trustedHost(String host) {
        return host != null && (host.equals("github.com") || host.endsWith(".githubusercontent.com"));
    }

    static SharedPreferences sp(Context c) { return c.getApplicationContext().getSharedPreferences("upd", 0); }
    static String status(Context c) { return sp(c).getString("status", ""); }
    static void setStatus(Context c, String s) { sp(c).edit().putString("status", s == null ? "" : s).apply(); }

    /** Önden çağrılır (açılış / "Güncellemeyi denetle"). force = kullanıcı istedi: hemen kur. */
    static void check(final Activity a, final boolean force) {
        check(a, force, null);
    }

    static void check(final Activity a, final boolean force, final Runnable onDone) {
        final Context c = a.getApplicationContext();
        UpdJob.schedule(c);
        new Thread(() -> {
            String r = run(c, force);
            a.runOnUiThread(() -> {
                if ("ready".equals(r)) offer(a, force);
                else if (r != null && force) Toast.makeText(a, r, Toast.LENGTH_SHORT).show();
                if (onDone != null) onDone.run();
            });
        }, "upd").start();
    }

    /** @return "ready" (doğrulanmış yeni sürüm diskte), kısa durum metni, ya da null (aralık dolmadı). */
    static synchronized String run(Context c, boolean force) {
        SharedPreferences p = sp(c);
        long now = System.currentTimeMillis();
        if (!force && now - p.getLong("last", 0) < LAUNCH_COOLDOWN_MS) return ready(c) ? "ready" : null;
        try {
            byte[] raw = fetch(MANIFEST_URL, 64 << 10);
            p.edit().putLong("last", now).apply();
            Map<String, Object> mf = Json.obj(Json.parse(new String(raw, "UTF-8")));
            if (mf == null) throw new IOException("Geçersiz manifest");
            long vc = Json.lng(mf, "versionCode", 0);
            String vn = Json.str(mf, "versionName");
            String url = Json.str(mf, "url");
            String sha = Json.str(mf, "sha256");
            String sig = Json.str(mf, "signature");
            long size = Json.lng(mf, "size", 0);
            if (vc <= 0 || url == null || sha == null || sig == null) throw new IOException("Eksik manifest alanı");
            sha = sha.toLowerCase(Locale.US);
            if (!url.startsWith(REPO_BASE + "releases/download/")) throw new SecurityException("Beklenmeyen indirme adresi");
            if (size <= 0 || size > MAX_APK_BYTES) throw new IOException("Geçersiz APK boyutu");
            if (vc <= installed(c)) {
                clear(c);
                String ok = "Güncel (" + installedName(c) + ")";
                setStatus(c, ok);
                return ok;
            }
            if (ready(c) && p.getLong("staged_vc", 0) == vc) return "ready";

            File tmp = new File(c.getCacheDir(), "upd.download");
            try {
                download(url, tmp, size);
                String got = Verify.sha256(tmp);
                if (!sha.equalsIgnoreCase(got)) throw new SecurityException("SHA-256 uyuşmuyor");
                if (!Verify.signature(tmp, Verify.decodeBase64(sig), UPDATE_PUBLIC_KEYS)) {
                    throw new SecurityException("Güncelleme imzası doğrulanamadı");
                }
                checkArchive(c, tmp, vc);
                File dest = staged(c);
                File parent = dest.getParentFile();
                if (parent != null) parent.mkdirs();
                dest.delete();
                if (!tmp.renameTo(dest)) copy(tmp, dest);
                String name = vn == null || vn.isEmpty() ? String.valueOf(vc) : vn;
                p.edit().putLong("staged_vc", vc).putString("staged_name", name).putString("staged_sha", got)
                    .remove("asked_vc").apply();
                setStatus(c, "Yeni sürüm hazır: " + name);
                return "ready";
            } finally {
                tmp.delete();
            }
        } catch (Exception e) {
            String msg = "Güncelleme denetlenemedi: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            setStatus(c, msg);
            return msg;
        }
    }

    /** Önde yeni sürüm hazır: kullanıcı istediyse hemen kur, değilse temalı onay kutusu (Sonra = çıkınca kendiliğinden). */
    static void offer(final Activity a, boolean force) {
        if (a.isFinishing() || a.isDestroyed() || !ready(a)) return;
        if (force) { installFg(a); return; }
        long stagedVc = sp(a).getLong("staged_vc", -1);
        if (stagedVc <= 0 || sp(a).getLong("offered_vc", 0) == stagedVc) return;
        sp(a).edit().putLong("offered_vc", stagedVc).apply();

        Th.load(a);
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout wrap = new FrameLayout(a);
        wrap.setPadding(Ui.dp(24), 0, Ui.dp(24), 0);

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(22), Ui.dp(20), Ui.dp(22), Ui.dp(20));
        card.setBackground(Th.box(Th.surface, Th.light ? 12 : 20, Th.line));

        String ver = stagedName(a);
        TextView pill = Ui.tv(a, ver.isEmpty() ? "Yeni sürüm" : "v" + ver, 12, Th.accentInk, true);
        pill.setPadding(Ui.dp(10), Ui.dp(4), Ui.dp(10), Ui.dp(4));
        pill.setBackground(Th.box(Th.accentSoft, Th.light ? 6 : 999, 0));
        card.addView(pill, new LinearLayout.LayoutParams(-2, -2));

        TextView title = Ui.tv(a, "Güncelleme indirildi", 19, Th.ink, true);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(-1, -2);
        tLp.topMargin = Ui.dp(12);
        card.addView(title, tLp);

        TextView msg = Ui.tv(a,
            "Portal " + ver + " doğrulandı ve hazır. Şimdi kurulsun mu? (Sonra derseniz uygulamadan çıkınca kendiliğinden kurulur.)",
            14, Th.ink2, false);
        msg.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(-1, -2);
        mLp.topMargin = Ui.dp(8);
        card.addView(msg, mLp);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, -2);
        rLp.topMargin = Ui.dp(20);

        TextView later = Ui.button(a, "Sonra", false);
        later.setOnClickListener(x -> d.dismiss());
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, -2, 1f);
        lLp.rightMargin = Ui.dp(10);
        row.addView(later, lLp);

        TextView installBtn = Ui.button(a, "Şimdi kur", true);
        installBtn.setOnClickListener(x -> {
            d.dismiss();
            installFg(a);
        });
        row.addView(installBtn, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row, rLp);

        wrap.addView(card, new FrameLayout.LayoutParams(-1, -2));
        d.setContentView(wrap);

        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setDimAmount(Th.light ? 0.42f : 0.65f);
        }
        try {
            d.show();
        } catch (RuntimeException ignored) {
            // Avoid BadTokenException if window tears down concurrently.
        }
    }

    static void installFg(Activity a) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "Önce bu uygulamaya kurulum izni verin (bir kez), sonra tekrar deneyin", Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        Toast.makeText(a, "Portal güncelleniyor…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try { install(a, false); }
            catch (Exception e) { a.runOnUiThread(() -> Toast.makeText(a, "Güncelleme kurulamadı: " + e.getMessage(), Toast.LENGTH_LONG).show()); }
        }).start();
    }

    /** İndirilmiş APK'yı PackageInstaller oturumuyla kurar; sonuç/onay isteği {@link UpdReceiver}'a gelir. */
    static synchronized void install(Context ctx, boolean bg) throws Exception {
        Context c = ctx.getApplicationContext();
        File apk = staged(c);
        if (!ready(c)) throw new Exception("indirilmiş güncelleme yok");
        if (!Verify.sha256(apk).equalsIgnoreCase(sp(c).getString("staged_sha", ""))) {
            clear(c);
            throw new Exception("dosya bozulmuş, yeniden indirilecek");
        }
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo si : pi.getMySessions())
            if (!si.isActive()) try { pi.abandonSession(si.getSessionId()); } catch (RuntimeException ignored) {}
        PackageInstaller.SessionParams prm = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        prm.setAppPackageName(c.getPackageName());
        prm.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31) prm.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(prm);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream o = s.openWrite("portal", 0, apk.length())) {
                byte[] b = new byte[65536]; int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                s.fsync(o);
            }
            Intent cb = new Intent(c, UpdReceiver.class).setAction(ACTION_RESULT).setPackage(c.getPackageName()).putExtra(EXTRA_BG, bg);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            sp(c).edit().putLong("installing_vc", sp(c).getLong("staged_vc", 0)).apply();
            s.commit(PendingIntent.getBroadcast(c, id, cb, fl).getIntentSender());
        } catch (Exception e) {
            try { pi.abandonSession(id); } catch (Exception ignored) {}
            throw e;
        }
    }

    /** MY_PACKAGE_REPLACED: kopyayı sil, arka plan işini yeniden kur, "güncellendi" bildirimi. */
    static void afterUpdate(Context c) {
        long vc = sp(c).getLong("installing_vc", 0);
        sp(c).edit().remove("installing_vc").remove("asked_vc").apply();
        ready(c);
        UpdJob.schedule(c);
        if (vc != 0 && installed(c) >= vc) {
            setStatus(c, "Güncellendi: " + installedName(c));
            notify(c, N_DONE, "Portal güncellendi (" + installedName(c) + ")", "Açmak için dokunun.", openApp(c));
        }
    }

    static boolean asked(Context c) { long v = sp(c).getLong("staged_vc", 0); return v != 0 && sp(c).getLong("asked_vc", 0) == v; }
    static void markAsked(Context c) { sp(c).edit().putLong("asked_vc", sp(c).getLong("staged_vc", 0)).apply(); }

    static Intent openApp(Context c) {
        return new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @SuppressWarnings("deprecation")
    static void notify(Context c, int nid, String title, String text, Intent target) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return;
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(CH, "Uygulama güncellemesi", NotificationManager.IMPORTANCE_DEFAULT));
                b = new Notification.Builder(c, CH).setTimeoutAfter(24L * 3600 * 1000);
            } else b = new Notification.Builder(c);
            PendingIntent pi = PendingIntent.getActivity(c, nid, target, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(nid, b.setSmallIcon(R.drawable.ic_stat_app).setContentTitle(title).setContentText(text)
                .setContentIntent(pi).setAutoCancel(true).build());
        } catch (Exception ignored) {}
    }

    static void clearNotifs(Context c) {
        try { NotificationManager nm = c.getSystemService(NotificationManager.class); nm.cancel(N_DONE); nm.cancel(N_READY); } catch (Exception ignored) {}
    }

    static File staged(Context c) { return new File(new File(c.getFilesDir(), "upd"), "Portal.apk"); }
    static String stagedName(Context c) { return sp(c).getString("staged_name", ""); }
    static boolean ready(Context c) {
        long vc = sp(c).getLong("staged_vc", 0);
        if (vc > installed(c) && staged(c).isFile()) return true;
        if (vc != 0 || staged(c).exists()) clear(c);
        return false;
    }
    static void clear(Context c) {
        staged(c).delete();
        sp(c).edit().remove("staged_vc").remove("staged_name").remove("staged_sha").apply();
    }

    @SuppressWarnings("deprecation")
    static void checkArchive(Context c, File apk, long vc) {
        PackageManager pm = c.getPackageManager();
        if (Build.VERSION.SDK_INT >= 28) {
            PackageInfo n = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (n == null || !c.getPackageName().equals(n.packageName)) throw new SecurityException("paket adı uyuşmuyor");
            if (n.getLongVersionCode() != vc) throw new SecurityException("sürüm numarası uyuşmuyor");
            if (n.signingInfo == null) throw new SecurityException("APK imzası okunamadı");
            try {
                PackageInfo mine = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                if (mine.signingInfo == null) throw new SecurityException("Mevcut imza okunamadı");
                for (Signature x : n.signingInfo.getApkContentsSigners())
                    for (Signature y : mine.signingInfo.getApkContentsSigners()) if (x.equals(y)) return;
            } catch (PackageManager.NameNotFoundException e) { throw new SecurityException("Mevcut imza okunamadı"); }
            throw new SecurityException("APK imzası bu uygulamayla aynı değil");
        } else {
            PackageInfo n = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
            if (n == null || !c.getPackageName().equals(n.packageName)) throw new SecurityException("paket adı uyuşmuyor");
            if (n.versionCode != vc) throw new SecurityException("sürüm numarası uyuşmuyor");
            if (n.signatures == null) throw new SecurityException("APK imzası okunamadı");
            try {
                PackageInfo mine = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
                if (mine.signatures == null) throw new SecurityException("Mevcut imza okunamadı");
                for (Signature x : n.signatures)
                    for (Signature y : mine.signatures) if (x.equals(y)) return;
            } catch (PackageManager.NameNotFoundException e) { throw new SecurityException("Mevcut imza okunamadı"); }
            throw new SecurityException("APK imzası bu uygulamayla aynı değil");
        }
    }

    @SuppressWarnings("deprecation")
    static long installed(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) { return Long.MAX_VALUE; }
    }
    static String installedName(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    private static HttpURLConnection open(String u) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(u).openConnection();
        conn.setConnectTimeout(15000); conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "kolay-portal");
        conn.setInstanceFollowRedirects(true);
        return conn;
    }

    private static void requireTrusted(HttpURLConnection c) {
        URL u = c.getURL();
        if (!"https".equals(u.getProtocol()) || !trustedHost(u.getHost())) {
            throw new SecurityException("Güvenilmeyen sunucu: " + u.getHost());
        }
    }

    private static byte[] fetch(String u, int max) throws IOException {
        HttpURLConnection c = open(u);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            requireTrusted(c);
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
                byte[] b = new byte[8192]; int n;
                while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > max) throw new IOException("yanıt çok büyük"); }
                return o.toByteArray();
            }
        } finally { c.disconnect(); }
    }

    private static void download(String u, File to, long expected) throws IOException {
        HttpURLConnection c = open(u);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            requireTrusted(c);
            long t = 0;
            try (InputStream in = c.getInputStream(); FileOutputStream o = new FileOutputStream(to)) {
                byte[] b = new byte[65536]; int n;
                while ((n = in.read(b)) > 0) {
                    t += n;
                    if (t > expected) throw new IOException("dosya beklenenden büyük");
                    o.write(b, 0, n);
                }
            }
            if (t != expected) throw new IOException("indirme eksik");
        } finally { c.disconnect(); }
    }

    private static void copy(File a, File b) throws IOException {
        try (InputStream in = new FileInputStream(a); OutputStream o = new FileOutputStream(b)) {
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
    }
}
