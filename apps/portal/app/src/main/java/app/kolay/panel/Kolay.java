package app.kolay.panel;

import java.net.ConnectException;
import java.net.InetAddress;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "Kolay kurulum" (saf Java; JVM'de birim test edilir). Kullanıcı sunucu adresi + parola girer; sunucu (panel
 * POST /api/portal/kur) parolanın rolüne göre ayarları verir: yönetici → adresler + ntfy konuları + cihaza özel süreli
 * ntfy token'ı; misafir → yalnız Tailscale adresi (ev ekranı). Parola cihazda saklanmaz, yalnız bu istekte gönderilir.
 * Parola ve token yalnız HTTPS ya da özel ağ (LAN / Tailscale) adreslerine gider ({@link #safeUrl}).
 */
final class Kolay {
    private Kolay() {}
    static final String KUR = "/api/portal/kur", YENILE = "/api/portal/yenile", HEADER = "X-Kolay-Portal";
    static final long RENEW_BEFORE = 7L * 86400;   // bitişe 7 günden az kala yenile

    /** Sunucu yanıtı (başarılıysa role != null). */
    static final class Result {
        String role, error, cookie, ntfyToken, warning;
        long cookieExp, ntfyExp;
        final Map<String, String> values = new LinkedHashMap<>();   // Store anahtarı -> değer
        boolean ok() { return role != null; }
    }

    /** "192.168.1.10", "http://h:8080/", "a, b" ya da kurulum kodu → aday taban adresleri. */
    static List<String> candidates(String input) {
        String s = input == null ? "" : input.trim();
        if (s.contains(Kur.PREFIX) || s.regionMatches(true, 0, "kolayportal://", 0, 14)) {
            try { s = Kur.parse(s).get("panel_urls"); } catch (IllegalArgumentException e) { return new ArrayList<>(); }
            if (s == null) return new ArrayList<>();
        }
        List<String> out = new ArrayList<>();
        for (String u : Net.split(s)) {
            if (u.matches("(?i)^https?://[^/\\s?#@]+$")) out.add(u);
        }
        return out;
    }

    /** Kurulum kodu yalnız adres taşıyorsa (sır yok) → kolay kurulum ekranına yönlendirilir. */
    static boolean addressOnly(Map<String, String> code) {
        if (code == null || code.isEmpty()) return false;
        for (Map.Entry<String, String> e : code.entrySet()) {
            if (!"panel_urls".equals(e.getKey()) && e.getValue() != null && !e.getValue().isEmpty()) return false;
        }
        String p = code.get("panel_urls");
        return p != null && !p.isEmpty();
    }

    // ---- düz HTTP kuralı (Android network_security_config IP aralığı tanımlayamadığı için kodda) ----

    static boolean privateAddr(byte[] a) {
        if (a == null) return false;
        if (a.length == 4) {
            int b0 = a[0] & 255, b1 = a[1] & 255;
            return b0 == 10 || (b0 == 172 && b1 >= 16 && b1 <= 31) || (b0 == 192 && b1 == 168)
                || (b0 == 100 && b1 >= 64 && b1 <= 127) || b0 == 127 || (b0 == 169 && b1 == 254);
        }
        if (a.length == 16) {
            int b0 = a[0] & 255, b1 = a[1] & 255;
            boolean mapped = true;
            for (int i = 0; i < 10; i++) if (a[i] != 0) { mapped = false; break; }
            if (mapped && (a[10] & 255) == 255 && (a[11] & 255) == 255) return privateAddr(new byte[]{a[12], a[13], a[14], a[15]});
            return (b0 & 0xfe) == 0xfc || (b0 == 0xfe && (b1 & 0xc0) == 0x80);   // fc00::/7 (Tailscale dahil), fe80::/10
        }
        return false;
    }

    interface Resolver { byte[][] resolve(String host) throws Exception; }

    static final Resolver DNS = host -> {
        InetAddress[] all = InetAddress.getAllByName(host);
        byte[][] out = new byte[all.length][];
        for (int i = 0; i < all.length; i++) out[i] = all[i].getAddress();
        return out;
    };

    /** HTTPS her zaman; düz HTTP yalnız ana makinenin TÜM adresleri özel ağda (LAN / Tailscale / loopback) ise. */
    static boolean safeUrl(String url, Resolver r) {
        try {
            URL u = new URL(url);
            if ("https".equalsIgnoreCase(u.getProtocol())) return true;
            if (!"http".equalsIgnoreCase(u.getProtocol())) return false;
            String h = u.getHost();
            if (h == null || h.isEmpty()) return false;
            if (h.startsWith("[") && h.endsWith("]")) h = h.substring(1, h.length() - 1);
            byte[][] addrs = r.resolve(h);
            if (addrs == null || addrs.length == 0) return false;
            for (byte[] a : addrs) if (!privateAddr(a)) return false;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---- istek / yanıt ----

    static String body(String password, String device) {
        return "{\"v\":1,\"password\":" + Json.quote(password) + ",\"device\":" + Json.quote(device == null ? "" : device) + "}";
    }

    static Map<String, String> headers(String auth) {
        Map<String, String> h = new LinkedHashMap<>();
        h.put(HEADER, "1");
        h.put("Content-Type", "application/json");
        if (auth != null) h.put("Authorization", auth);
        return h;
    }

    static String join(Object v) {
        List<Object> a = Json.arr(v);
        if (a == null) return v instanceof String ? (String) v : "";
        StringBuilder b = new StringBuilder();
        for (Object x : a) if (x instanceof String && !((String) x).isEmpty()) { if (b.length() > 0) b.append(','); b.append((String) x); }
        return b.toString();
    }


    static final String TOPICS = "acil,bilgi";

    static boolean needsTopicMigration(String saved) {
        return !TOPICS.equals(saved);
    }

    static String defaultPath(boolean guest) {
        return guest ? "/ev" : "/istatistik";
    }

    static String normalizePath(String p, boolean guest) {
        if (p == null) return defaultPath(guest);
        p = p.trim();
        if (p.isEmpty() || !p.startsWith("/")) return defaultPath(guest);
        return p;
    }

    /** HTTP kodu + gövde → sade Türkçe sonuç. */
    static Result parse(int code, String body) {
        Result r = new Result();
        Map<String, Object> m = null;
        try { m = Json.obj(Json.parse(body == null ? "" : body)); } catch (RuntimeException ignored) {}
        String srv = Json.str(m, "error");
        if (code == 200 && m != null) {
            String role = Json.str(m, "role");
            String cookie = Json.str(m, "panel_cookie");
            String panels = join(m.get("panel_urls"));
            if (("admin".equals(role) || "ev".equals(role)) && !panels.isEmpty() && cookie != null && cookie.matches("[A-Za-z0-9_-]{20,100}")) {
                r.role = role;
                r.cookie = cookie;
                r.cookieExp = Json.lng(m, "panel_cookie_exp", 0);
                r.values.put("panel_urls", panels);
                if ("admin".equals(role)) {
                    r.values.put("portal_url", nz(Json.str(m, "portal_url")));
                    r.values.put("desk_url", nz(Json.str(m, "desk_url")));
                    r.values.put("ntfy_urls", join(m.get("ntfy_urls")));
                    if (!r.values.get("ntfy_urls").isEmpty()) r.values.put("ntfy_topics", TOPICS);
                    String t = Json.str(m, "ntfy_token");
                    if (t != null && t.matches("tk_[A-Za-z0-9]{10,64}")) { r.ntfyToken = t; r.ntfyExp = Json.lng(m, "ntfy_expires", 0); }
                    r.warning = Json.str(m, "uyari");
                }
                return r;
            }
            r.error = Language.text("Unexpected server response.", "Sunucudan beklenmeyen yanıt geldi.");
            return r;
        }
        String kod = Json.str(m, "kod");
        if (code == 401) r.error = Language.turkish() && srv != null && srv.startsWith("Parola") ? srv : Language.text("Incorrect password.", "Parola yanlış.");
        else if (code == 429) r.error = srv != null ? srv : Language.text("Too many attempts. Try again later.", "Çok fazla deneme. Biraz bekleyip yeniden deneyin.");
        else if (code == 403 && "ag".equals(kod)) r.error = Language.text("Connect to your home network or enable Tailscale.", "Bağlantı yalnız ev ağından veya Tailscale açıkken kurulabilir.");
        else if (code == 404 || (code == 200 && m == null)) r.error = Language.text("No Panel server at this address.", "Bu adreste Panel sunucusu bulunamadı.");
        else r.error = Language.text("Server error (", "Sunucu hatası (") + code + Language.text("). Try again later.", "). Biraz sonra yeniden deneyin.");
        return r;
    }

    private static String nz(String s) { return s == null ? "" : s; }

    static String netError(Exception e) {
        if (e instanceof UnknownHostException) return Language.text("Server not found. Check the address.", "Sunucu bulunamadı. Adresi denetleyin.");
        if (e instanceof SocketTimeoutException || e instanceof ConnectException || e instanceof NoRouteToHostException)
            return Language.text("Server unreachable. Check the address and connect to your home network or Tailscale.", "Sunucuya ulaşılamadı. Ev ağında ya da Tailscale açık mısınız? Adres doğru mu?");
        return Language.text("Connection failed. Check your network.", "Bağlantı kurulamadı. Ağ bağlantınızı denetleyin.");
    }

    /** Adayları sırayla dener (ilk yanıt veren sunucunun cevabı geçerli). */
    static Result login(String addressInput, String password, String device, Resolver dns, int timeoutMs) {
        List<String> cands = candidates(addressInput);
        Result r = new Result();
        if (cands.isEmpty()) { r.error = Language.text("Enter a server address.", "Sunucu adresini girin."); return r; }
        if (password == null || password.isEmpty()) { r.error = Language.text("Enter your password.", "Parolayı girin."); return r; }
        String lastNet = null;
        for (String base : cands) {
            if (!safeUrl(base, dns)) {
                lastNet = Language.text("Passwords can only be sent over HTTPS, your home network or Tailscale. This address appears to be public.", "Parola yalnız ev ağı / Tailscale adresine ya da HTTPS'e gönderilir. Bu adres internette görünüyor.");
                continue;
            }
            try {
                Net.Resp resp = Net.req("POST", base + KUR, headers(null), body(password, device), timeoutMs);
                return parse(resp.code, resp.body);
            } catch (Exception e) {
                lastNet = netError(e);
            }
        }
        r.error = lastNet;
        return r;
    }

    /** Token yenileme: yeni token + bitiş, ya da null (kod: 401 = geçersiz/iptal, 0 = ulaşılamadı). */
    static String[] renew(List<String> panelBases, String token, Resolver dns, int timeoutMs, int[] codeOut) {
        codeOut[0] = 0;
        for (String base : panelBases) {
            if (!safeUrl(base, dns)) continue;
            try {
                Net.Resp resp = Net.req("POST", base + YENILE, headers("Bearer " + token), "{}", timeoutMs);
                codeOut[0] = resp.code;
                if (resp.code == 200) {
                    Map<String, Object> m = Json.obj(Json.parse(resp.body));
                    String t = Json.str(m, "ntfy_token");
                    if (t != null && t.matches("tk_[A-Za-z0-9]{10,64}")) return new String[]{t, String.valueOf(Json.lng(m, "ntfy_expires", 0))};
                }
                if (resp.code == 401 || resp.code == 429) return null;
            } catch (Exception ignored) {}
        }
        return null;
    }

    static boolean needsRenew(long expEpoch, long nowEpoch) { return expEpoch > 0 && expEpoch - nowEpoch < RENEW_BEFORE; }

    /** Panel oturum çerezi (Set-Cookie biçimi, CookieManager.setCookie için). */
    static String cookie(String token, long exp, long now) {
        long age = Math.max(60, exp - now);
        return "dash_s=" + token + "; Path=/; Max-Age=" + age + "; HttpOnly; SameSite=Strict";
    }
}
