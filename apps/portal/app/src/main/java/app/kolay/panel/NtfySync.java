package app.kolay.panel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** Yalnız görünür etkinlik uzun bağlantı açar. İşler aynı alıcıyı sonlu sorguyla kullanır. */
final class NtfySync {
    private static final String CH_NORMAL = "normal", CH_CRIT = "kritik";
    private static final String SINCE = "ntfy_since";
    private static final Object RENEW_LOCK = new Object();
    private static NtfySync live; // Yalnız ana iş parçacığında değiştirilir.
    private final Context app;
    private volatile boolean cancelled;
    private volatile HttpURLConnection connection;

    NtfySync(Context c) { app = c.getApplicationContext(); }

    static boolean streaming() { return live != null; }

    static void start(Context c) {
        stop();
        if (!Store.ntfyReady(c)) return;
        live = new NtfySync(c);
        new Thread(live::loop, "ntfy-live").start();
    }

    static void stop() {
        if (live != null) live.cancel();
        live = null;
    }

    void cancel() {
        synchronized (this) { cancelled = true; notifyAll(); }
        HttpURLConnection c = connection;
        if (c != null) new Thread(c::disconnect, "ntfy-close").start();
    }

    static void channels(Context c) {
        Store.migrate(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.cancel(1); // Eski sürümün bağlantı bildirimi.
        if (Build.VERSION.SDK_INT < 26) return;
        nm.deleteNotificationChannel("servis");
        nm.createNotificationChannel(new NotificationChannel(CH_NORMAL, Language.text("Information notifications", "Bilgi bildirimleri"), NotificationManager.IMPORTANCE_DEFAULT));
        NotificationChannel k = new NotificationChannel(CH_CRIT, Language.text("Urgent notifications", "Acil bildirimler"), NotificationManager.IMPORTANCE_HIGH);
        k.enableVibration(true); nm.createNotificationChannel(k);
    }

    private Notification.Builder builder(String ch) {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(app, ch) : new Notification.Builder(app);
    }
    private PendingIntent open() {
        Intent i = new Intent(app, MainActivity.class).putExtra("path", "/bildirimler").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(app, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private void loop() {
        long backoff = 2000;
        while (!cancelled) {
            long start = android.os.SystemClock.elapsedRealtime();
            try { receive(true); }
            catch (java.net.ProtocolException denied) { backoff = 60000; }
            catch (Exception ignored) {}
            if (android.os.SystemClock.elapsedRealtime() - start > 30000) backoff = 2000;
            synchronized (this) {
                if (cancelled) return;
                try { wait(backoff); } catch (InterruptedException done) { return; }
            }
            backoff = Math.min(60000, backoff * 2);
        }
    }

    boolean poll() {
        try {
            channels(app);
            if (Store.ntfyReady(app) && !cancelled) receive(false);
            return true;
        } catch (java.net.ProtocolException denied) { return true; }
        catch (Exception failed) { return false; }
    }

    private void receive(boolean liveMode) throws Exception {
        String base = Net.pick(Store.urls(app, Store.NTFY_URLS), "/v1/health", 1500);
        if (cancelled) return;
        Store.setActive(app, "ntfy", base);
        if (base == null) throw new java.io.IOException();
        synchronized (RENEW_LOCK) { if (!cancelled) maybeRenew(); }
        if (cancelled) return;
        SharedPreferences p = Store.prefs(app);
        // İlk geçmiş kesilirse imleci ilerletme. Sonraki deneme kalan geçmişi de sessizce alır.
        if (p.getLong(SINCE, 0) == 0) {
            read(base, p, false);
            if (!liveMode) return;
        }
        if (!cancelled) read(base, p, liveMode);
    }

    private void read(String base, SharedPreferences p, boolean stream) throws Exception {
        NtfyInbox inbox = new NtfyInbox(NtfyDb.get(app)::insert, p.getLong(SINCE, 0),
            System.currentTimeMillis() / 1000);
        URL url = new URL(base + "/" + Kolay.TOPICS + "/json" + inbox.query(stream));
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        connection = c;
        try {
            if (cancelled) return;
            c.setConnectTimeout(5000);
            c.setReadTimeout(stream ? 90000 : 15000);
            c.setInstanceFollowRedirects(false);
            String token, user, pass;
            synchronized (Store.class) {
                if (cancelled || !Store.urls(app, Store.NTFY_URLS).contains(base)) return;
                token = Store.get(app, Store.NTFY_TOKEN);
                user = Store.get(app, Store.NTFY_USER);
                pass = Store.get(app, Store.NTFY_PASS);
            }
            if ((!token.isEmpty() || !user.isEmpty() || !pass.isEmpty()) && !Kolay.safeUrl(base, Kolay.DNS))
                throw new java.io.IOException();
            if (!token.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + token);
            else if (!user.isEmpty() || !pass.isEmpty()) c.setRequestProperty("Authorization", Net.basic(user, pass));
            if (cancelled) return;
            int code = c.getResponseCode();
            if (code == 401 || code == 403) throw new java.net.ProtocolException();
            if (code != 200) throw new java.io.IOException();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                String line;
                while (!cancelled && (line = r.readLine()) != null) {
                    if (cancelled) return;
                    NtfyMsg m = inbox.accept(line);
                    if (m != null) notify(m);
                    if (stream) advance(p, inbox.since());
                }
            }
            if (!stream) advance(p, inbox.since());
        } finally { connection = null; c.disconnect(); }
    }

    private void advance(SharedPreferences p, long since) {
        synchronized (Store.class) {
            if (!cancelled && since > p.getLong(SINCE, 0)) p.edit().putLong(SINCE, since).apply();
        }
    }

    /** Kolay kurulum token'ı: bitişe 7 günden az kala panelden yeniler (ulaşılamazsa 1 sa, reddedilirse 6 sa sonra yeniden). */
    private void maybeRenew() {
        String tok = Store.get(app, Store.NTFY_TOKEN);
        if (tok.isEmpty()) return;
        long now = System.currentTimeMillis() / 1000;
        if (!Kolay.needsRenew(Store.ntfyExp(app), now)) return;
        SharedPreferences p = Store.prefs(app);
        if (now < p.getLong("renew_try", 0)) return;
        int[] code = new int[1];
        String[] r = Kolay.renew(Store.urls(app, Store.PANEL_URLS), tok, Kolay.DNS, 6000, code);
        synchronized (Store.class) {
            if (!tok.equals(Store.get(app, Store.NTFY_TOKEN))) return;
            if (r != null) {
                try {
                    Store.setToken(app, r[0], Long.parseLong(r[1]));
                    p.edit().remove("renew_try").apply();
                    return;
                } catch (RuntimeException ignored) {}
            }
            p.edit().putLong("renew_try", now + (code[0] == 0 ? 3600 : 6 * 3600)).apply();
        }
    }

    private void notify(NtfyMsg m) {
        boolean crit = m.urgent();
        String title = m.title != null && !m.title.isEmpty() ? m.title : Language.text("Notification · ", "Bildirim · ") + m.topic;
        String text = Md.plain(m.message);
        Notification.Builder b = builder(crit ? CH_CRIT : CH_NORMAL).setSmallIcon(R.drawable.ic_stat_notification).setContentTitle(title)
            .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text.length() > 400 ? text.substring(0, 400) + "…" : text))
            .setLargeIcon(android.graphics.BitmapFactory.decodeResource(app.getResources(), R.drawable.ic_logo)).setWhen(m.time * 1000).setAutoCancel(true).setContentIntent(open());
        if (Build.VERSION.SDK_INT < 26) b.setPriority(crit ? Notification.PRIORITY_HIGH : Notification.PRIORITY_DEFAULT);
        try { app.getSystemService(NotificationManager.class).notify(m.id, 100, b.build()); } catch (SecurityException ignored) {}
    }
}
