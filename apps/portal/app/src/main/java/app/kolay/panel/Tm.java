package app.kolay.panel;

import java.net.URI;
import java.util.Locale;

/** Tema adı ve WebView çerezi (saf Java; çerez `tema` = sicak|atlas|takimyildiz). */
final class Tm {
    private Tm() {}
    static final String SICAK = "sicak", ATLAS = "atlas", TAKIM = "takimyildiz";

    /** Kayıtlı değeri çevirir: eski "portal" -> sicak, eski "gece" ve kayıtsız -> takimyildiz. */
    static String norm(String raw) {
        if (SICAK.equals(raw) || "portal".equals(raw)) return SICAK;
        if (ATLAS.equals(raw)) return ATLAS;
        return TAKIM;
    }

    static boolean isIpOrLocal(String host) {
        if (host == null || host.isEmpty() || "localhost".equals(host)) return true;
        return host.matches("^\\d{1,3}(\\.\\d{1,3}){3}$") || host.indexOf(':') >= 0;
    }

    private static String hostOf(String url) {
        if (url == null) return "";
        String s = Net.norm(url);
        if (s.isEmpty()) return "";
        try {
            String h = new URI(s).getHost();
            return h == null ? "" : h.toLowerCase(Locale.US);
        } catch (Exception e) {
            return "";
        }
    }

    /** İki adres aynı kök ve alt alanını paylaşıyorsa (ör. example.com & desk.example.com) kök alanı döndürür. */
    static String sharedDomain(String urlA, String urlB) {
        String a = hostOf(urlA), b = hostOf(urlB);
        if (isIpOrLocal(a) || isIpOrLocal(b)) return null;
        if (a.equals(b)) return a;
        if (b.endsWith("." + a)) return a;
        if (a.endsWith("." + b)) return b;
        return null;
    }

    static String cookie(String theme, String host) {
        return cookie(theme, host, null);
    }

    static String cookie(String theme, String host, String sharedDomain) {
        String c = "tema=" + theme + "; path=/; max-age=31536000; SameSite=Lax";
        if (sharedDomain != null && !sharedDomain.isEmpty() && host != null) {
            String h = host.toLowerCase(Locale.US);
            String d = sharedDomain.toLowerCase(Locale.US);
            if (h.equals(d) || h.endsWith("." + d)) c += "; domain=." + d;
        }
        return c;
    }
}
