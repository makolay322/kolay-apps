package app.kolay.panel;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Ayarlar: tüm sunucu adresleri, kullanıcı, parola ve token değerleri Android Keystore AES-256-GCM
 * ile şifreli saklanır. Uygulamada gömülü adres veya sır bulunmaz. Tema tercihi düz prefs'te tutulur.
 */
final class Store {
    private Store() {}
    static final String NTFY_URLS = "ntfy_urls", NTFY_TOPICS = "ntfy_topics", NTFY_USER = "ntfy_user", NTFY_PASS = "ntfy_pass",
        PANEL_URLS = "panel_urls", BEYIN_URLS = "beyin_urls",
        PORTAL_URL = "portal_url", DESK_URL = "desk_url", NTFY_TOKEN = "ntfy_token";
    /** Kolay kurulumun yazdığı / sıfırlamanın sildiği tüm şifreli anahtarlar. */
    static final String[] ALL = {PANEL_URLS, BEYIN_URLS, PORTAL_URL, DESK_URL,
        NTFY_URLS, NTFY_TOPICS, NTFY_USER, NTFY_PASS, NTFY_TOKEN};
    private static final String ALIAS = "portal_secret_v1";
    private static final Map<String, String> cache = new HashMap<>();
    private static SharedPreferences sp;

    private static synchronized SharedPreferences sp(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences("portal_secrets", Context.MODE_PRIVATE);
        return sp;
    }
    private static SharedPreferences plain(Context c) { return c.getApplicationContext().getSharedPreferences("portal_plain", Context.MODE_PRIVATE); }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return g.generateKey();
    }

    /** Kayıtlı değer; yoksa "". */
    static synchronized String get(Context c, String k) {
        if (cache.containsKey(k)) return cache.get(k);
        String v = "";
        try {
            String s = sp(c).getString("s_" + k, null);
            if (s != null) {
                byte[] all = Base64.decode(s, Base64.NO_WRAP); int ivLen = all[0];
                Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
                ci.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 1, ivLen));
                v = new String(ci.doFinal(all, 1 + ivLen, all.length - 1 - ivLen), "UTF-8");
            }
        } catch (Exception e) { v = ""; }
        cache.put(k, v);
        return v;
    }

    /** Boş değer kaydı siler. */
    static synchronized void set(Context c, String k, String v) {
        v = v == null ? "" : v.trim();
        try {
            if (v.isEmpty()) sp(c).edit().remove("s_" + k).apply();
            else {
                Cipher ci = Cipher.getInstance("AES/GCM/NoPadding"); ci.init(Cipher.ENCRYPT_MODE, key());
                byte[] iv = ci.getIV(), ct = ci.doFinal(v.getBytes("UTF-8")), all = new byte[1 + iv.length + ct.length];
                all[0] = (byte) iv.length; System.arraycopy(iv, 0, all, 1, iv.length); System.arraycopy(ct, 0, all, 1 + iv.length, ct.length);
                sp(c).edit().putString("s_" + k, Base64.encodeToString(all, Base64.NO_WRAP)).apply();
            }
        } catch (Exception e) { throw new IllegalStateException(Language.text("could not save: ", "kaydedilemedi: ") + e.getMessage()); }
        cache.remove(k);
    }

    static boolean isSet(Context c, String k) { return sp(c).contains("s_" + k); }
    static List<String> urls(Context c, String k) { return Net.split(get(c, k)); }
    /** Açılışta/servis başında: eski kurulum bilgisini yeni konulara taşı, kullanılmayan haber anahtarlarını sil. */
    static synchronized void migrate(Context c) {
        for (String k : new String[]{"news_urls", "news_token"}) if (isSet(c, k)) set(c, k, "");
        if (urls(c, NTFY_URLS).isEmpty() && !isSet(c, NTFY_TOPICS)) return;
        if (Kolay.needsTopicMigration(get(c, NTFY_TOPICS))) {
            try {
                set(c, NTFY_TOPICS, Kolay.TOPICS);
                plain(c).edit().remove("ntfy_since").apply();
            } catch (IllegalStateException unavailable) {
                // Retry on the next launch. The stream always uses the fixed pair.
            }
        }
    }
    static boolean ntfyReady(Context c) { return !urls(c, NTFY_URLS).isEmpty(); }

    static String theme(Context c) {
        String raw = plain(c).getString("theme", null);
        String norm = Tm.norm(raw);
        if (raw != null && !raw.equals(norm)) plain(c).edit().putString("theme", norm).apply();
        return norm;
    }
    static void setTheme(Context c, String t) { plain(c).edit().putString("theme", Tm.norm(t)).apply(); }
    /** Uygulama ayarlarında seçilip henüz web'e iletilmemiş tema; yoksa null. */
    static String themePending(Context c) { return plain(c).getString("theme_pending", null); }
    static void setThemePending(Context c, String t) { plain(c).edit().putString("theme_pending", t).apply(); }
    static SharedPreferences prefs(Context c) { return plain(c); }

    /** Sunucunun verdiği rol: "admin", "ev" (misafir) ya da "" (eski / elle kurulum = tam ayarlar). */
    static String role(Context c) { return plain(c).getString("role", ""); }
    static boolean guest(Context c) { return "ev".equals(role(c)); }
    static long ntfyExp(Context c) { return plain(c).getLong("ntfy_exp", 0); }

    /** Kolay kurulum sonucu: eski adres/kimlik bilgileri tamamen sunucunun verdiğiyle değişir. */
    static synchronized void applyKolay(Context c, Kolay.Result r, String address) {
        for (String k : ALL) set(c, k, "");
        for (java.util.Map.Entry<String, String> e : r.values.entrySet()) set(c, e.getKey(), e.getValue());
        if (r.ntfyToken != null) set(c, NTFY_TOKEN, r.ntfyToken);
        plain(c).edit().putString("role", r.role).putLong("ntfy_exp", r.ntfyToken != null ? r.ntfyExp : 0)
            .remove("ntfy_since").remove("renew_try").apply();
        set(c, "kur_addr", address);
    }

    static synchronized void setToken(Context c, String token, long exp) {
        set(c, NTFY_TOKEN, token);
        migrate(c);
        plain(c).edit().putLong("ntfy_exp", token == null || token.isEmpty() ? 0 : exp).apply();
    }

    /** "Bağlantıyı sıfırla": tüm adres/kimlik bilgileri silinir (tema ve son girilen adres kalır). */
    static synchronized void resetAll(Context c) {
        for (String k : ALL) set(c, k, "");
        SharedPreferences.Editor e = plain(c).edit().remove("role").remove("ntfy_exp").remove("ntfy_since").remove("renew_try");
        for (String n : new String[]{"panel", "ntfy"}) e.remove("active_" + n);
        e.apply();
    }

    static String lastAddress(Context c) { return get(c, "kur_addr"); }

    static void setActive(Context c, String name, String base) { plain(c).edit().putString("active_" + name, base == null ? "" : base).apply(); }
    static String active(Context c, String name) { return plain(c).getString("active_" + name, ""); }
}
