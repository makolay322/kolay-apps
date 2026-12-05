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
        NEWS_URLS = "news_urls", NEWS_TOKEN = "news_token", PANEL_URLS = "panel_urls", BEYIN_URLS = "beyin_urls",
        PORTAL_URL = "portal_url", DESK_URL = "desk_url";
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
        } catch (Exception e) { throw new IllegalStateException("kaydedilemedi: " + e.getMessage()); }
        cache.remove(k);
    }

    static boolean isSet(Context c, String k) { return sp(c).contains("s_" + k); }
    static List<String> urls(Context c, String k) { return Net.split(get(c, k)); }
    static boolean ntfyReady(Context c) { return !urls(c, NTFY_URLS).isEmpty() && !get(c, NTFY_TOPICS).trim().isEmpty(); }

    static String theme(Context c) { return Tm.norm(plain(c).getString("theme", null)); }
    static void setTheme(Context c, String t) { plain(c).edit().putString("theme", t).apply(); }
    static SharedPreferences prefs(Context c) { return plain(c); }

    static void setActive(Context c, String name, String base) { plain(c).edit().putString("active_" + name, base == null ? "" : base).apply(); }
    static String active(Context c, String name) { return plain(c).getString("active_" + name, ""); }
}
