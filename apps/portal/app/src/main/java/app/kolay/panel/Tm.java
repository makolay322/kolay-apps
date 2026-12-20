package app.kolay.panel;

import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Tema adı, WebView çerezi ve host/domain eşleştirme yardımcıları (saf Java). */
final class Tm {
    private Tm() {}
    static final String SISTEM = "sistem", TAKIM = "takimyildiz";

    private static final Set<String> MULTI_TENANT_2 = new HashSet<>(Arrays.asList(
        "ts.net", "github.io", "herokuapp.com", "appspot.com", "blogspot.com",
        "pages.dev", "workers.dev", "netlify.app", "vercel.app"
    ));
    private static final Set<String> CC_SLD = new HashSet<>(Arrays.asList(
        "co", "com", "org", "net", "edu", "gov", "mil", "ac", "nom", "bel",
        "pol", "k12", "av", "dr", "gen", "biz", "info", "name", "pro", "web", "tel", "me"
    ));
    private static final String[] AUTH_PREFIXES = {
        "auth.", "sso.", "login.", "id.", "iam.", "keycloak.", "authentik.", "authelia.", "oauth.", "oidc."
    };

    /** Kayıtlı değeri çevirir: açıkça seçilmiş "takimyildiz" korunur; eski sicak/atlas/kolay/wallpaper/portal ve kayıtsız -> sistem. */
    static String norm(String raw) {
        if (TAKIM.equals(raw)) return TAKIM;
        return SISTEM;
    }

    static boolean isIpOrLocal(String host) {
        if (host == null || host.isEmpty() || "localhost".equals(host)) return true;
        return host.matches("^\\d{1,3}(\\.\\d{1,3}){3}$") || host.indexOf(':') >= 0;
    }

    static String hostOf(String url) {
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

    private static boolean isPublicSuffixTwo(String cand, String sld, String tld) {
        if (MULTI_TENANT_2.contains(cand)) return true;
        return tld.length() == 2 && CC_SLD.contains(sld);
    }

    /** İki adres aynı kök/üst alanı paylaşıyorsa (ör. example.com & desk.example.com veya a.example.com & b.example.com) ortak alanı döndürür. */
    static String sharedDomain(String urlA, String urlB) {
        String a = hostOf(urlA), b = hostOf(urlB);
        if (isIpOrLocal(a) || isIpOrLocal(b)) return null;
        if (a.equals(b)) return a;
        if (b.endsWith("." + a)) return a;
        if (a.endsWith("." + b)) return b;
        String[] pa = a.split("\\."), pb = b.split("\\.");
        int common = 0;
        while (common < pa.length && common < pb.length
            && pa[pa.length - 1 - common].equals(pb[pb.length - 1 - common])) {
            common++;
        }
        if (common < 2) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = pa.length - common; i < pa.length; i++) {
            if (sb.length() > 0) sb.append('.');
            sb.append(pa[i]);
        }
        String cand = sb.toString();
        if (common == 2 && isPublicSuffixTwo(cand, pa[pa.length - 2], pa[pa.length - 1])) return null;
        return cand;
    }

    /** Verilen URL'nin tüm yapılandırılmış URL'lerle paylaştığı en geniş kök çerez alanını döndürür. */
    static String sharedDomain(String url, List<String> allUrls) {
        if (url == null || allUrls == null) return null;
        String host = hostOf(url);
        if (isIpOrLocal(host)) return null;
        String best = null;
        for (String other : allUrls) {
            String oh = hostOf(other);
            if (oh.isEmpty() || oh.equals(host)) continue;
            String s = sharedDomain(url, other);
            if (s != null && (best == null || s.length() < best.length())) best = s;
        }
        return best;
    }

    /** Verilen URL listesindeki eşleşen ortak çerez alanını döndürür. */
    static String sharedDomain(List<String> urls) {
        if (urls == null || urls.size() < 2) return null;
        String best = null;
        for (int i = 0; i < urls.size(); i++) {
            String s = sharedDomain(urls.get(i), urls);
            if (s != null && (best == null || s.length() < best.length())) best = s;
        }
        return best;
    }

    /** WebView'ın kendisinin açtığı http dışı şemalar. */
    static boolean isWebViewScheme(String scheme) {
        return "about".equals(scheme) || "data".equals(scheme) || "blob".equals(scheme) || "javascript".equals(scheme);
    }

    /** Başka uygulamaya devredilebilecek şema (mailto, tel, …); yerel dosya ve intent adresleri hiç açılmaz. */
    static boolean isExternalScheme(String scheme) {
        return scheme != null && !scheme.isEmpty() && !isWebViewScheme(scheme) && !"file".equals(scheme)
            && !"content".equals(scheme) && !"intent".equals(scheme) && !"android-app".equals(scheme);
    }

    /**
     * Sayfadaki intent: bağlantısından yalnız güvenli medya açma isteğini ayıklar.
     * Dönüş: {veri-url, mime, paket|""} ya da reddedilirse null. Yalnız ACTION_VIEW, http/https veri, video/* | audio/*.
     * component/selector/extra/flag gibi her şey yok sayılır (Intent bu değerlerden sıfırdan kurulur).
     */
    static String[] parseMediaIntent(String uri) {
        if (uri == null || uri.length() > 4096 || !uri.regionMatches(true, 0, "intent:", 0, 7)) return null;
        int i = uri.lastIndexOf("#Intent;");
        if (i < 0) return null;
        String body = uri.substring(7, i), tail = uri.substring(i + 8);
        String scheme = null, action = null, type = null, pkg = "";
        for (String kv : tail.split(";")) {
            int e = kv.indexOf('=');
            if (e <= 0) continue;
            String k = kv.substring(0, e), v = kv.substring(e + 1);
            try { v = java.net.URLDecoder.decode(v.replace("+", "%2B"), "UTF-8"); } catch (Exception x) { return null; }
            switch (k) {
                case "scheme": scheme = v.toLowerCase(Locale.US); break;
                case "action": action = v; break;
                case "type": type = v.toLowerCase(Locale.US); break;
                case "package": pkg = v; break;
                default: break;
            }
        }
        if (action != null && !"android.intent.action.VIEW".equals(action)) return null;
        String data;
        if (body.startsWith("//")) {
            if (!"http".equals(scheme) && !"https".equals(scheme)) return null;
            data = scheme + ":" + body;
        } else {
            String b = body.toLowerCase(Locale.US);
            if (!b.startsWith("http://") && !b.startsWith("https://")) return null;
            data = body;
        }
        if (type == null || !type.matches("(video|audio)/[a-z0-9.+*-]+")) return null;
        if (!pkg.isEmpty() && !pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) return null;
        try {
            java.net.URI d = new java.net.URI(data);
            if (d.getHost() == null || d.getUserInfo() != null) return null;
        } catch (Exception x) { return null; }
        return new String[] { data, type, pkg };
    }

    static boolean isInternalHost(String host, List<String> configuredUrls) {
        if (host == null || host.isEmpty() || configuredUrls == null) return false;
        String h = host.toLowerCase(Locale.US);
        for (String u : configuredUrls) {
            String cfg = hostOf(u);
            if (cfg.isEmpty()) continue;
            if (h.equals(cfg)) return true;
            if (!isIpOrLocal(cfg) && cfg.indexOf('.') >= 0 && h.endsWith("." + cfg)) return true;
            // yalnız aynı tailnet'teki makineler; başka birinin *.ts.net adresi iç sayılmaz
            if (cfg.endsWith(".ts.net")) {
                String[] p = cfg.split("\\.");
                if (p.length >= 4 && h.endsWith("." + p[p.length - 3] + ".ts.net")) return true;
            }
        }
        return false;
    }

    static boolean isAuthUrl(String host, String path, List<String> configuredUrls) {
        if (host == null || host.isEmpty()) return false;
        String h = host.toLowerCase(Locale.US);
        if (h.endsWith(".cloudflareaccess.com") || "cloudflareaccess.com".equals(h)
            || "login.tailscale.com".equals(h) || "auth.tailscale.com".equals(h)
            || "accounts.google.com".equals(h) || "login.microsoftonline.com".equals(h)
            || "appleid.apple.com".equals(h)) return true;
        if ("github.com".equals(h) && path != null
            && (path.startsWith("/login") || path.equals("/session"))) return true;
        for (String p : AUTH_PREFIXES) {
            if (h.startsWith(p) && sharedDomain("https://" + h, configuredUrls) != null) return true;
        }
        return false;
    }

    static String cookie(String theme, String host) {
        return cookie(theme, host, null);
    }

    static String cookie(String theme, String host, String sharedDomain) {
        String c = "tema=" + norm(theme) + "; path=/; max-age=31536000; SameSite=Lax";
        if (sharedDomain != null && !sharedDomain.isEmpty() && host != null) {
            String h = host.toLowerCase(Locale.US);
            String d = sharedDomain.toLowerCase(Locale.US);
            if (h.equals(d) || h.endsWith("." + d)) c += "; domain=." + d;
        }
        return c;
    }
}
