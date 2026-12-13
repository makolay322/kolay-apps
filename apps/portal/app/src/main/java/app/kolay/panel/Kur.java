package app.kolay.panel;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kurulum kodu (saf Java; JVM'de birim test edilir).
 * Biçim: "kolayportal1:" + base64url(JSON). JSON: {"v":1, "panel_urls":"...", ...}.
 * Derin bağlantı: kolayportal://kur#kolayportal1:... (önek isteğe bağlı).
 * Liste alanları dizi ya da virgüllü metin olabilir. Bilinmeyen alanlar yok sayılır.
 */
final class Kur {
    private Kur() {}
    static final String PREFIX = "kolayportal1:";
    static final String LINK = "kolayportal://kur#";
    static final int VERSION = 1;
    static final int MAX_LEN = 16384;

    /** Kodun taşıyabileceği alanlar (Store anahtarlarıyla aynı; Store Android'e bağlı olduğundan burada düz metin). */
    static final String[] KEYS = {
        "panel_urls", "beyin_urls", "portal_url", "desk_url",
        "ntfy_urls", "ntfy_topics", "ntfy_user", "ntfy_pass"
    };
    private static final String[] URL_KEYS = {
        "panel_urls", "beyin_urls", "portal_url", "desk_url", "ntfy_urls"
    };

    /** Yapıştırılan metin, derin bağlantı ya da çıplak kod → alan haritası. Hata: IllegalArgumentException (Türkçe mesaj). */
    static Map<String, String> parse(String raw) {
        if (raw == null) throw new IllegalArgumentException(Language.text("Empty code", "Kod boş"));
        String s = raw.trim();
        if (s.isEmpty()) throw new IllegalArgumentException(Language.text("Empty code", "Kod boş"));
        if (s.length() > MAX_LEN) throw new IllegalArgumentException(Language.text("Code too long", "Kod çok uzun"));
        int at = s.indexOf(PREFIX);
        if (at >= 0) s = s.substring(at + PREFIX.length());
        else if (s.regionMatches(true, 0, "kolayportal://", 0, 14)) {
            int h = s.indexOf('#');
            if (h < 0) throw new IllegalArgumentException(Language.text("No code in link", "Bağlantıda kod yok"));
            s = s.substring(h + 1);
        } else throw new IllegalArgumentException(Language.text("Invalid Portal setup code. Expected prefix “", "Bu bir Portal uygulaması kurulum kodu değil (\"") + PREFIX + Language.text("”", "\" ile başlamalı)"));
        s = s.replaceAll("\\s+", "");
        int end = s.length();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean b64 = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '=';
            if (!b64) { end = i; break; }
        }
        s = s.substring(0, end);
        if (s.isEmpty()) throw new IllegalArgumentException(Language.text("Incomplete code", "Kod eksik"));

        Object o;
        try {
            o = Json.parse(new String(Verify.decodeBase64(s), StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(Language.text("Invalid or incomplete code", "Kod bozuk ya da eksik kopyalanmış"));
        }
        Map<String, Object> m = Json.obj(o);
        if (m == null) throw new IllegalArgumentException(Language.text("Invalid or incomplete code", "Kod bozuk ya da eksik kopyalanmış"));
        long v = Json.lng(m, "v", -1);
        if (v != VERSION) throw new IllegalArgumentException(Language.text("Unsupported code version (", "Desteklenmeyen kod sürümü (") + v + Language.text("). Update the app.", "); uygulamayı güncelleyin"));

        Map<String, String> out = new LinkedHashMap<>();
        for (String k : KEYS) {
            if (!m.containsKey(k)) continue;
            String val = text(m.get(k));
            if (val == null) throw new IllegalArgumentException(Language.text("Invalid field: ", "Geçersiz alan: ") + k);
            out.put(k, val.trim());
        }
        for (String k : URL_KEYS) {
            String val = out.get(k);
            if (val == null || val.isEmpty()) continue;
            for (String p : val.split("[,;\\s]+")) {
                if (p.isEmpty()) continue;
                String n = Net.norm(p);
                if (!n.matches("(?i)^https?://[^/\\s?#@:]+(:[0-9]{1,5})?(/[^\\s]*)?$"))
                    throw new IllegalArgumentException(Language.text("Invalid address (", "Geçersiz adres (") + k + ")");
            }
        }
        if (empty(out, "panel_urls") && empty(out, "portal_url") && empty(out, "desk_url") && empty(out, "ntfy_urls"))
            throw new IllegalArgumentException(Language.text("No server address in code", "Kodda hiç sunucu adresi yok"));
        if (!empty(out, "ntfy_urls") || out.containsKey("ntfy_topics"))
            out.put("ntfy_topics", Kolay.TOPICS);
        return out;
    }

    private static boolean empty(Map<String, String> m, String k) { String v = m.get(k); return v == null || v.isEmpty(); }

    private static String text(Object o) {
        if (o == null) return "";
        if (o instanceof String) return (String) o;
        List<Object> a = Json.arr(o);
        if (a == null) return null;
        StringBuilder b = new StringBuilder();
        for (Object x : a) {
            if (!(x instanceof String)) return null;
            if (b.length() > 0) b.append(',');
            b.append((String) x);
        }
        return b.toString();
    }

    /** Onay için kısa özet (parola değeri gösterilmez). */
    static String summary(Map<String, String> m) {
        StringBuilder b = new StringBuilder();
        line(b, "Panel", m.get("panel_urls"));
        line(b, Language.text("Family Portal", "Aile Portalı"), m.get("portal_url"));
        line(b, "Desk", m.get("desk_url"));
        line(b, "ntfy", m.get("ntfy_urls"));
        line(b, Language.text("Topics", "Konular"), m.get("ntfy_topics"));
        line(b, Language.text("ntfy user", "ntfy kullanıcı"), m.get("ntfy_user"));
        String p = m.get("ntfy_pass");
        if (p != null && !p.isEmpty()) line(b, Language.text("ntfy password", "ntfy parola"), Language.text("saved (hidden)", "kayıtlı (gizli)"));
        return b.toString().trim();
    }

    private static void line(StringBuilder b, String label, String v) {
        if (v == null || v.isEmpty()) return;
        b.append(label).append(": ").append(v.replaceAll("\\s*[,;]\\s*", ", ")).append('\n');
    }

    /** Kod üretimi (test ve olası araçlar için; sunucu aracı aynı biçimi üretir). */
    static String encode(Map<String, String> m) {
        StringBuilder j = new StringBuilder("{\"v\":").append(VERSION);
        for (String k : KEYS) {
            String v = m.get(k);
            if (v == null) continue;
            j.append(",\"").append(k).append("\":\"");
            for (int i = 0; i < v.length(); i++) {
                char c = v.charAt(i);
                if (c == '"' || c == '\\') j.append('\\').append(c);
                else if (c < 0x20) j.append(String.format("\\u%04x", (int) c));
                else j.append(c);
            }
            j.append('"');
        }
        j.append('}');
        return PREFIX + b64url(j.toString().getBytes(StandardCharsets.UTF_8));
    }

    static String b64url(byte[] d) {
        final String A = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
        StringBuilder o = new StringBuilder();
        int i = 0;
        for (; i + 2 < d.length; i += 3) {
            int n = ((d[i] & 255) << 16) | ((d[i + 1] & 255) << 8) | (d[i + 2] & 255);
            o.append(A.charAt(n >> 18)).append(A.charAt((n >> 12) & 63)).append(A.charAt((n >> 6) & 63)).append(A.charAt(n & 63));
        }
        int r = d.length - i;
        if (r == 1) {
            int n = (d[i] & 255) << 16;
            o.append(A.charAt(n >> 18)).append(A.charAt((n >> 12) & 63));
        } else if (r == 2) {
            int n = ((d[i] & 255) << 16) | ((d[i + 1] & 255) << 8);
            o.append(A.charAt(n >> 18)).append(A.charAt((n >> 12) & 63)).append(A.charAt((n >> 6) & 63));
        }
        return o.toString();
    }
}
