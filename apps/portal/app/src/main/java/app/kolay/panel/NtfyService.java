package app.kolay.panel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.IBinder;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;

/** Ön plan servisi: ntfy JSON akışına abone olur; yeni mesajda Android bildirimi üretir. */
public class NtfyService extends Service {
    static final String CH_SVC = "servis", CH_NORMAL = "normal", CH_CRIT = "kritik";
    static volatile String state = "";
    private volatile boolean run;
    private Thread th;
    private volatile HttpURLConnection cur;
    private final Object lock = new Object();
    private ConnectivityManager.NetworkCallback cb;
    private boolean cbFirst = true;

    static String topics(Context c) {
        String raw = Store.get(c, Store.NTFY_TOPICS);
        StringBuilder sb = new StringBuilder();
        for (String p : raw.split("[,;\\s]+")) {
            String t = p.trim();
            if (!t.isEmpty()) {
                if (sb.length() > 0) sb.append(',');
                sb.append(t);
            }
        }
        return sb.toString();
    }

    static void start(Context c) {
        if (!Store.ntfyReady(c)) return;
        Intent i = new Intent(c, NtfyService.class);
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); } catch (Exception ignored) {}
    }

    /** Ayar değişti / ağ değişti: bağlantıyı yeniden seç. */
    static void poke(Context c) { start(c); c.sendBroadcast(new Intent("app.kolay.panel.POKE").setPackage(c.getPackageName())); }

    static void channels(Context c) {
        Store.migrate(c);
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH_SVC, "Bağlantı durumu (sessiz)", NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(CH_NORMAL, "Bilgi bildirimleri", NotificationManager.IMPORTANCE_DEFAULT));
        NotificationChannel k = new NotificationChannel(CH_CRIT, "Acil bildirimler", NotificationManager.IMPORTANCE_HIGH);
        k.enableVibration(true); nm.createNotificationChannel(k);
    }

    private Notification.Builder builder(String ch) {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, ch) : new Notification.Builder(this);
    }
    private PendingIntent open() {
        Intent i = new Intent(this, MainActivity.class).putExtra("path", "/bildirimler").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification ongoing(String text) {
        Notification.Builder b = builder(CH_SVC).setSmallIcon(R.drawable.ic_stat_notification).setContentTitle("Portal bildirimleri").setContentText(text)
            .setOngoing(true).setContentIntent(open());
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_MIN);
        return b.build();
    }
    private void setOngoing(String text) {
        state = text;
        getSystemService(NotificationManager.class).notify(1, ongoing(text));
    }

    private final android.content.BroadcastReceiver pokeRx = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { wake(); }
    };

    @Override public void onCreate() {
        super.onCreate();
        channels(this);
        android.content.IntentFilter f = new android.content.IntentFilter("app.kolay.panel.POKE");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(pokeRx, f, Context.RECEIVER_NOT_EXPORTED); else registerReceiver(pokeRx, f);
        cb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { if (cbFirst) { cbFirst = false; return; } wake(); }
        };
        try { getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(cb); } catch (Exception ignored) {}
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        Notification n = ongoing(state.isEmpty() ? "Bağlanılıyor…" : state);
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, 1 << 30 /* SPECIAL_USE */); else startForeground(1, n);
        if (!Store.ntfyReady(this)) { setOngoing("Ayarlardan ntfy adresi ve konularını girin"); }
        if (th == null || !th.isAlive()) { run = true; th = new Thread(this::loop, "ntfy"); th.setDaemon(true); th.start(); }
        else wake();
        return START_STICKY;
    }

    private void wake() {
        synchronized (lock) { lock.notifyAll(); }
        HttpURLConnection c = cur;
        if (c != null) new Thread(() -> { try { c.disconnect(); } catch (Exception ignored) {} }).start();
    }
    private void sleep(long ms) { synchronized (lock) { try { lock.wait(ms); } catch (InterruptedException ignored) {} } }

    private void loop() {
        long backoff = 2000;
        while (run) {
            if (!Store.ntfyReady(this)) { setOngoing("Ayarlardan ntfy adresi ve konularını girin"); sleep(30000); continue; }
            List<String> bases = Store.urls(this, Store.NTFY_URLS);
            String base = Net.pick(bases, "/v1/health", 1500);
            Store.setActive(this, "ntfy", base);
            if (base == null) {
                setOngoing("Sunucuya ulaşılamıyor, " + (backoff / 1000) + " sn sonra yeniden denenecek");
                sleep(backoff); backoff = Math.min(backoff * 2, 60000); continue;
            }
            maybeRenew();
            long t0 = System.currentTimeMillis();
            try { stream(base); } catch (Exception ignored) {}
            if (System.currentTimeMillis() - t0 > 30000) backoff = 2000;
            else { sleep(backoff); backoff = Math.min(backoff * 2, 60000); }
        }
    }

    private void stream(String base) throws Exception {
        String topicList = topics(this);
        if (topicList.isEmpty()) throw new Exception("Konu yok");
        SharedPreferences p = Store.prefs(this);
        boolean first = !p.contains("ntfy_since");
        long since = p.getLong("ntfy_since", 0);
        String u = base + "/" + topicList + "/json?since=" + (first ? "all" : String.valueOf(since));
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        cur = c;
        c.setConnectTimeout(5000); c.setReadTimeout(90000);
        String token = Store.get(this, Store.NTFY_TOKEN);
        String user = Store.get(this, Store.NTFY_USER), pass = Store.get(this, Store.NTFY_PASS);
        boolean creds = !token.isEmpty() || !user.isEmpty() || !pass.isEmpty();
        if (creds && !Kolay.safeUrl(base, Kolay.DNS)) { c.disconnect(); throw new Exception("kimlik yalniz HTTPS / ozel ag"); }
        if (!token.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + token);
        else if (!user.isEmpty() || !pass.isEmpty()) c.setRequestProperty("Authorization", Net.basic(user, pass));
        int code = c.getResponseCode();
        if (code == 401 || code == 403) {
            setOngoing(token.isEmpty() ? "Kimlik doğrulama reddedildi (" + code + "): ayarları denetleyin"
                : "Bildirim anahtarı geçersiz ya da süresi doldu: Ayarlar > Bağlantıyı sıfırla");
            c.disconnect(); sleep(60000); return;
        }
        if (code != 200) { c.disconnect(); throw new Exception("HTTP " + code); }
        setOngoing("Bağlı: " + Net.label(base));
        NtfyDb db = NtfyDb.get(this);
        final long started = System.currentTimeMillis() / 1000;
        if (first) p.edit().putLong("ntfy_since", started - 5).apply();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
            String line;
            while (run && (line = r.readLine()) != null) {
                NtfyMsg m = NtfyMsg.parse(line);
                if (m == null) continue;
                boolean hist = first && m.time < started - 5;
                if (db.insert(m, hist) && !hist) {
                    notify(m);
                }
                if (!hist && m.time > p.getLong("ntfy_since", 0)) p.edit().putLong("ntfy_since", m.time).apply();
            }
        } finally { cur = null; c.disconnect(); }
    }

    /** Kolay kurulum token'ı: bitişe 7 günden az kala panelden yeniler (ulaşılamazsa 1 sa, reddedilirse 6 sa sonra yeniden). */
    private void maybeRenew() {
        String tok = Store.get(this, Store.NTFY_TOKEN);
        if (tok.isEmpty()) return;
        long now = System.currentTimeMillis() / 1000;
        if (!Kolay.needsRenew(Store.ntfyExp(this), now)) return;
        SharedPreferences p = Store.prefs(this);
        if (now < p.getLong("renew_try", 0)) return;
        int[] code = new int[1];
        String[] r = Kolay.renew(Store.urls(this, Store.PANEL_URLS), tok, Kolay.DNS, 6000, code);
        if (r != null) {
            try { Store.setToken(this, r[0], Long.parseLong(r[1])); p.edit().remove("renew_try").apply(); return; } catch (RuntimeException ignored) {}
        }
        p.edit().putLong("renew_try", now + (code[0] == 0 ? 3600 : 6 * 3600)).apply();
    }

    private void notify(NtfyMsg m) {
        boolean crit = m.priority >= 4 || "acil".equals(m.topic);
        String title = m.title != null && !m.title.isEmpty() ? m.title : "Bildirim · " + m.topic;
        String text = Md.plain(m.message);
        Notification.Builder b = builder(crit ? CH_CRIT : CH_NORMAL).setSmallIcon(R.drawable.ic_stat_notification).setContentTitle(title)
            .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text.length() > 400 ? text.substring(0, 400) + "…" : text))
            .setLargeIcon(android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.ic_logo)).setWhen(m.time * 1000).setAutoCancel(true).setContentIntent(open());
        if (Build.VERSION.SDK_INT < 26) b.setPriority(crit ? Notification.PRIORITY_HIGH : Notification.PRIORITY_DEFAULT);
        try { getSystemService(NotificationManager.class).notify(100 + (m.id.hashCode() & 0x7fffff), b.build()); } catch (SecurityException ignored) {}
    }

    @Override public void onDestroy() {
        run = false; wake();
        try { unregisterReceiver(pokeRx); } catch (Exception ignored) {}
        try { getSystemService(ConnectivityManager.class).unregisterNetworkCallback(cb); } catch (Exception ignored) {}
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
