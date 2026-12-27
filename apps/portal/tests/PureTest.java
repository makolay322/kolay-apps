package app.kolay.panel;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.net.InetSocketAddress;
import java.security.KeyPair;
import java.util.Arrays;
import java.util.Base64;

/** Saf-Java birim testleri (sahte haber/ntfy sunucusu ve base64 testi). Çalıştırma: tests/run.sh */
public class PureTest {
    static int fail = 0;
    static void ok(boolean c, String m) { System.out.println((c ? "PASS " : "FAIL ") + m); if (!c) fail++; }
    static void send(com.sun.net.httpserver.HttpExchange x, int code, String body) throws java.io.IOException {
        byte[] b = body.getBytes("UTF-8"); x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(code, b.length); x.getResponseBody().write(b); x.close();
    }
    static void kurBad(String code, String m) {
        try { Kur.parse(code); ok(false, m); } catch (IllegalArgumentException e) { ok(e.getMessage() != null && !e.getMessage().isEmpty(), m); }
    }
    static String b64(String json) { return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }

    static void kurTests() {
        java.util.Map<String, String> in = new java.util.LinkedHashMap<>();
        in.put("panel_urls", "http://panel.example.invalid,https://panel2.example.invalid:8443");
        in.put("portal_url", "https://portal.example.invalid");
        in.put("desk_url", "");
        in.put("ntfy_urls", "http://ntfy.example.invalid:2586");
        in.put("ntfy_topics", "acil,bilgi");
        in.put("ntfy_user", "ornek");
        in.put("ntfy_pass", "sahte-\"parola\\ğ");
                String code = Kur.encode(in);
        ok(code.startsWith(Kur.PREFIX) && code.substring(Kur.PREFIX.length()).matches("[A-Za-z0-9_-]+"), "Kur kod bicimi (onek + base64url)");
        java.util.Map<String, String> back = Kur.parse(code);
        ok(back.equals(in), "Kur uret -> ayristir dongusu");
        ok(Kur.parse("  " + code.substring(0, 20) + "\n" + code.substring(20) + "  ").equals(in), "Kur bosluk/satir kirilimi tolere edilir");
        ok(Kur.parse(Kur.LINK + code).equals(in), "Kur derin baglanti (onekli)");
        ok(Kur.parse(Kur.LINK + code.substring(Kur.PREFIX.length())).equals(in), "Kur derin baglanti (oneksiz)");
        ok(Kur.parse("Portal kodu: " + code + " (15 dk)").equals(in), "Kur cevre metinden cikarilir");
        String std = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"v\":1,\"ntfy_urls\":\"http://x.example.invalid\"}".getBytes());
        ok(Kur.b64url("{\"v\":1,\"ntfy_urls\":\"http://x.example.invalid\"}".getBytes()).equals(std), "Kur base64url JDK ile ayni");
        ok("http://a.example.invalid,http://b.example.invalid".equals(Kur.parse(Kur.PREFIX + b64("{\"v\":1,\"panel_urls\":[\"http://a.example.invalid\",\"http://b.example.invalid\"],\"bilinmeyen\":5}")).get("panel_urls")), "Kur dizi alan + bilinmeyen alan yok sayilir");
        ok(!Kur.summary(back).contains("parola\"") && Kur.summary(back).contains("ntfy parola: kayıtlı"), "Kur ozet parolayi gostermez");
        for (String saved : new String[]{null, "", "sunucu,haber,medya,ev", "bilgi,acil", "acil,bilgi,ozel"}) {
            ok(Kolay.needsTopicMigration(saved), "Eski/eksik konu kaydi tasinir");
        }
        ok(!Kolay.needsTopicMigration("acil,bilgi"), "Yeni kayitta bildirim gecmisi sifirlanmaz");
        in.put("ntfy_topics", "ev,haber,ozel");
        ok("acil,bilgi".equals(Kur.parse(Kur.encode(in)).get("ntfy_topics")), "Eski QR yalniz iki konu kullanir");
        in.remove("ntfy_topics");
        ok("acil,bilgi".equals(Kur.parse(Kur.encode(in)).get("ntfy_topics")), "Konusuz ntfy kodu");
        ok(!Kur.summary(Kur.parse(Kur.PREFIX + b64("{\"v\":1,\"panel_urls\":\"http://a.example.invalid\",\"news_token\":\"x\"}"))).contains("Haber"), "Eski haber anahtari yok sayilir");
        kurBad("", "Kur bos kod reddedilir");
        kurBad("merhaba", "Kur oneksiz metin reddedilir");
        kurBad(Kur.PREFIX + "!!!!", "Kur bozuk base64 reddedilir");
        kurBad(Kur.PREFIX + b64("[1,2]"), "Kur nesne olmayan JSON reddedilir");
        kurBad(Kur.PREFIX + b64("{\"v\":2,\"panel_urls\":\"http://a.example.invalid\"}"), "Kur bilinmeyen surum reddedilir");
        kurBad(Kur.PREFIX + b64("{\"panel_urls\":\"http://a.example.invalid\"}"), "Kur surumsuz kod reddedilir");
        kurBad(Kur.PREFIX + b64("{\"v\":1,\"ntfy_topics\":\"x\"}"), "Kur adressiz kod reddedilir");
        kurBad(Kur.PREFIX + b64("{\"v\":1,\"panel_urls\":\"javascript:alert(1)\"}"), "Kur gecersiz adres reddedilir");
        kurBad(Kur.PREFIX + b64("{\"v\":1,\"panel_urls\":\"http://u@a.example.invalid\"}"), "Kur kullanici@ adres reddedilir");
        kurBad(Kur.PREFIX + b64("{\"v\":1,\"panel_urls\":5}"), "Kur yanlis tipli alan reddedilir");
        kurBad(Kur.PREFIX + code.substring(Kur.PREFIX.length(), 30), "Kur kesik kod reddedilir");
        kurBad("kolayportal://kur", "Kur kodsuz baglanti reddedilir");
    }

    static byte[] ip(int... b) { byte[] o = new byte[b.length]; for (int i = 0; i < b.length; i++) o[i] = (byte) b[i]; return o; }

    static void kolayTests() throws Exception {
        // adres girdisi
        ok(Arrays.asList("http://192.168.1.10").equals(Kolay.candidates(" 192.168.1.10/ ")), "Kolay.candidates duz IP");
        ok(Arrays.asList("http://192.168.1.10", "http://100.64.0.7:8080").equals(Kolay.candidates("192.168.1.10, http://100.64.0.7:8080")), "Kolay.candidates coklu + port");
        ok(Kolay.candidates("http://a.example.invalid/yol").isEmpty() && Kolay.candidates("").isEmpty() && Kolay.candidates("http://u@h.example.invalid").isEmpty(), "Kolay.candidates yol/bos/kullanici@ reddedilir");
        java.util.Map<String, String> adr = new java.util.LinkedHashMap<>(); adr.put("panel_urls", "http://192.168.1.10,http://100.64.0.7");
        ok(Kolay.candidates(Kur.LINK + Kur.encode(adr)).size() == 2 && Kolay.addressOnly(Kur.parse(Kur.encode(adr))), "Kolay adres-kodu (QR) -> adayler + addressOnly");
        adr.put("ntfy_pass", "x"); ok(!Kolay.addressOnly(adr), "Kolay sirli kod addressOnly degil");
        // ozel ag kurali
        ok(Kolay.privateAddr(ip(10, 1, 2, 3)) && Kolay.privateAddr(ip(172, 20, 0, 1)) && Kolay.privateAddr(ip(192, 168, 0, 1)) && Kolay.privateAddr(ip(100, 64, 0, 1))
            && Kolay.privateAddr(ip(100, 127, 255, 1)) && Kolay.privateAddr(ip(127, 0, 0, 1)), "Kolay.privateAddr LAN/Tailscale/loopback");
        ok(!Kolay.privateAddr(ip(203, 0, 113, 5)) && !Kolay.privateAddr(ip(100, 128, 0, 1)) && !Kolay.privateAddr(ip(172, 32, 0, 1)) && !Kolay.privateAddr(ip(8, 8, 8, 8)), "Kolay.privateAddr genel adres degil");
        byte[] v6 = new byte[16]; v6[0] = (byte) 0xfd; v6[1] = 0x7a; byte[] g6 = new byte[16]; g6[0] = 0x20; g6[1] = 0x01;
        ok(Kolay.privateAddr(v6) && !Kolay.privateAddr(g6), "Kolay.privateAddr IPv6 ULA / genel");
        Kolay.Resolver pub = h -> new byte[][]{ip(203, 0, 113, 5)}, priv = h -> new byte[][]{ip(192, 168, 1, 10)}, mixed = h -> new byte[][]{ip(192, 168, 1, 10), ip(203, 0, 113, 5)};
        ok(Kolay.safeUrl("https://x.example.invalid", pub) && !Kolay.safeUrl("http://x.example.invalid", pub) && Kolay.safeUrl("http://x.example.invalid", priv)
            && !Kolay.safeUrl("http://x.example.invalid", mixed) && !Kolay.safeUrl("ftp://x", priv) && !Kolay.safeUrl("http://x", h -> { throw new java.net.UnknownHostException(); }), "Kolay.safeUrl duz HTTP yalniz ozel ag");
        // istek govdesi
        Object jb = Json.parse(Kolay.body("p\"a\\ğ\n", "Pixel 7"));
        ok("p\"a\\ğ\n".equals(Json.str(Json.obj(jb), "password")) && "Pixel 7".equals(Json.str(Json.obj(jb), "device")), "Kolay.body JSON kacisi");
        // yanit esleme
        Kolay.Result r = Kolay.parse(200, "{\"v\":1,\"role\":\"admin\",\"panel_urls\":[\"http://192.168.1.10\",\"http://100.64.0.7\"],\"ntfy_urls\":[\"http://192.168.1.10:2586\"],\"ntfy_topics\":[\"acil\",\"bilgi\"],\"ntfy_token\":\"tk_abcdefghijklmnopqrstuvwxyz012\",\"ntfy_expires\":1900000000,\"panel_cookie\":\"AbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-ab\",\"panel_cookie_exp\":1800000000,\"portal_url\":\"https://portal.example.invalid\"}");
        ok(r.ok() && "admin".equals(r.role) && "http://192.168.1.10,http://100.64.0.7".equals(r.values.get("panel_urls")) && "acil,bilgi".equals(r.values.get("ntfy_topics"))
            && r.ntfyToken.startsWith("tk_") && r.ntfyExp == 1900000000L && "".equals(r.values.get("desk_url")), "Kolay.parse yonetici -> tam ayar");
        r = Kolay.parse(200, "{\"v\":1,\"role\":\"ev\",\"panel_urls\":[\"http://100.64.0.7\"],\"panel_cookie\":\"AbCdEfGhIjKlMnOpQrStUvWxYz0123\",\"ntfy_token\":\"tk_abcdefghijklmnopqrstuvwxyz012\",\"ntfy_urls\":[\"http://x\"]}");
        ok(r.ok() && "ev".equals(r.role) && r.ntfyToken == null && r.values.keySet().equals(new java.util.HashSet<>(Arrays.asList("panel_urls"))), "Kolay.parse misafir -> yalniz panel (ntfy alanlari yok sayilir)");
        ok(!Kolay.parse(200, "{\"role\":\"root\",\"panel_urls\":[\"http://a\"],\"panel_cookie\":\"AbCdEfGhIjKlMnOpQrStUvWxYz0123\"}").ok(), "Kolay.parse bilinmeyen rol reddedilir");
        ok("Parola yanlış. (3 deneme kaldı)".equals(Kolay.parse(401, "{\"error\":\"Parola yanlış. (3 deneme kaldı)\",\"kod\":\"parola\"}").error), "Kolay.parse 401 -> parola yanlis");
        ok(Kolay.parse(429, "{\"error\":\"Çok fazla deneme. 5 dakika bekleyin.\",\"kod\":\"kilit\",\"retry\":300}").error.contains("5 dakika"), "Kolay.parse 429 -> bekleme suresi");
        ok(Kolay.parse(403, "{\"kod\":\"ag\"}").error.contains("Tailscale") && Kolay.parse(404, "not found").error.contains("bulunamadı") && Kolay.parse(200, "<html>").error.contains("bulunamadı"), "Kolay.parse ag disi / 404 / HTML");
        ok(Kolay.netError(new java.net.UnknownHostException()).contains("bulunamadı") && Kolay.netError(new java.net.SocketTimeoutException()).contains("ulaşılamadı"), "Kolay.netError sade Turkce");
        ok(Kolay.needsRenew(1000 + 6 * 86400, 1000) && !Kolay.needsRenew(1000 + 8 * 86400, 1000) && !Kolay.needsRenew(0, 1000), "Kolay.needsRenew 7 gun esigi");
        ok(Kolay.cookie("TOK", 2000, 1000).equals("dash_s=TOK; Path=/; Max-Age=1000; HttpOnly; SameSite=Strict"), "Kolay.cookie bicimi");
        ok("/istatistik".equals(Kolay.defaultPath(false)) && "/ev".equals(Kolay.defaultPath(true)), "Kolay.defaultPath yonetici/misafir");
        ok("/istatistik".equals(Kolay.normalizePath(null, false)) && "/istatistik".equals(Kolay.normalizePath(" ", false))
            && "/istatistik".equals(Kolay.normalizePath("ev", false)) && "/ev".equals(Kolay.normalizePath(null, true))
            && "/bildirimler".equals(Kolay.normalizePath("/bildirimler", false)) && "/ev".equals(Kolay.normalizePath("/ev", false)), "Kolay.normalizePath varsayilan ve derin baglanti");

        // sahte panel: ilk aday olu, ikincisi yanit verir; baslik ve govde denetlenir
        final String[] seen = new String[3];
        HttpServer ps = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ps.createContext("/api/portal/kur", x -> {
            seen[0] = x.getRequestHeaders().getFirst("X-Kolay-Portal");
            String b = new String(readAll(x.getRequestBody()), "UTF-8");
            String pw = Json.str(Json.obj(Json.parse(b)), "password");
            if ("dogru".equals(pw)) send(x, 200, "{\"v\":1,\"role\":\"ev\",\"panel_urls\":[\"http://100.64.0.7\"],\"panel_cookie\":\"AbCdEfGhIjKlMnOpQrStUvWxYz0123\",\"panel_cookie_exp\":1}");
            else send(x, 401, "{\"error\":\"Parola yanlış.\",\"kod\":\"parola\"}");
        });
        ps.createContext("/api/portal/yenile", x -> {
            seen[1] = x.getRequestHeaders().getFirst("Authorization");
            if ("Bearer tk_eskieskieskieskieski1".equals(seen[1])) send(x, 200, "{\"ntfy_token\":\"tk_yeniyeniyeniyeniyeni1\",\"ntfy_expires\":1900000000}");
            else send(x, 401, "{\"kod\":\"anahtar\"}");
        });
        ps.start();
        String pb = "http://127.0.0.1:" + ps.getAddress().getPort();
        Kolay.Resolver lo = h -> new byte[][]{ip(127, 0, 0, 1)};
        Kolay.Result lr = Kolay.login("http://127.0.0.1:1, " + pb, "dogru", "Test", lo, 1500);
        ok(lr.ok() && "ev".equals(lr.role) && "1".equals(seen[0]), "Kolay.login olu adaydan sonrakine gecer, baslik gonderilir");
        ok("Parola yanlış.".equals(Kolay.login(pb, "yanlis", "Test", lo, 1500).error), "Kolay.login yanlis parola mesaji");
        ok(Kolay.login("http://127.0.0.1:1", "x", "T", lo, 800).error.contains("ulaşılamadı"), "Kolay.login sunucu yok -> ulasilamadi");
        ok(Kolay.login(pb, "dogru", "T", pub, 800).error.contains("internette"), "Kolay.login genel adrese duz HTTP ile parola gondermez");
        int[] rc = new int[1];
        String[] nt = Kolay.renew(Arrays.asList("http://127.0.0.1:1", pb), "tk_eskieskieskieskieski1", lo, 1500, rc);
        ok(nt != null && "tk_yeniyeniyeniyeniyeni1".equals(nt[0]) && "1900000000".equals(nt[1]), "Kolay.renew yeni token");
        ok(Kolay.renew(Arrays.asList(pb), "tk_gecersizgecersizgec1", lo, 1500, rc) == null && rc[0] == 401, "Kolay.renew iptal/gecersiz -> 401");
        ps.stop(0);
    }

    static byte[] readAll(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[4096]; int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        return o.toByteArray();
    }

    static double isik(int c) {
        double t = 0;
        double[] w = {0.2126, 0.7152, 0.0722};
        for (int i = 0; i < 3; i++) {
            double v = ((c >> (16 - 8 * i)) & 255) / 255.0;
            t += w[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return t;
    }
    static double kontrast(int a, int b) {
        double x = isik(a), y = isik(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    public static void main(String[] a) throws Exception {
        java.util.Locale.setDefault(java.util.Locale.ENGLISH);
        ok(Kolay.parse(404, "").error.contains("No Panel server"), "English error");
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr"));
        Object o = Json.parse("{\"a\":[1,2.5,\"x\\u00e7\\n\",null,true],\"b\":{}}");
        ok(Json.arr(Json.obj(o).get("a")).size() == 5 && "xç\n".equals(Json.arr(Json.obj(o).get("a")).get(2)), "Json temel + unicode kacisi");
        try { Json.parse("{bad"); ok(false, "Json hatali girdi"); } catch (RuntimeException e) { ok(true, "Json hatali girdi reddedilir"); }

        final String items = "{\"ok\":true}";
        HttpServer hs = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        hs.createContext("/api/items", x -> send(x, 401, "{}"));
        hs.createContext("/api/status", x -> send(x, 200, items));
        hs.start();
        String base = "http://127.0.0.1:" + hs.getAddress().getPort();

        HttpServer slow = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slow.createContext("/", x -> { try { Thread.sleep(3000); } catch (Exception e) { } send(x, 200, "{}"); }); slow.start();
        String sb = "http://127.0.0.1:" + slow.getAddress().getPort();
        String dead = "http://127.0.0.1:1";
        long t0 = System.currentTimeMillis();
        String got = Net.pick(Arrays.asList(dead, sb, base), "/api/status", 1500);
        long dt = System.currentTimeMillis() - t0;
        ok(base.equals(got) && dt < 1200, "Net.pick: olu+yavas varken hizli adayi secer (" + dt + " ms)");
        t0 = System.currentTimeMillis();
        ok(Net.pick(Arrays.asList(dead, sb), "/x", 1500) == null && System.currentTimeMillis() - t0 < 2200, "Net.pick: hepsi yoksa ~zaman asiminda null");
        ok(base.equals(Net.pick(Arrays.asList(base), "/api/items", 1500)), "Net.pick: 401 yaniti da 'ulasilabilir'");
        ok(Arrays.asList("http://192.0.2.10:2586", "https://nt.example.com").equals(Net.split("192.0.2.10:2586, https://nt.example.com/ ,192.0.2.10:2586")), "Net.split/norm");
        ok("LAN".equals(Net.label("http://192.168.1.10")) && "Tailscale".equals(Net.label("http://100.64.0.10:2586")) && "HTTPS".equals(Net.label("https://nt.example.com")), "Net.label");
        ok(Net.basic("user:ı", "p/ss?").equals("Basic " + Base64.getEncoder().encodeToString("user:ı:p/ss?".getBytes("UTF-8"))), "Net.basic == java Base64");

        NtfyMsg m = NtfyMsg.parse("{\"id\":\"abc\",\"time\":1796407292,\"event\":\"message\",\"topic\":\"bilgi\",\"title\":\"Disk\",\"message\":\"%90\",\"priority\":5,\"tags\":[\"warning\",\"x\"],\"click\":\"https://c\"}");
        ok(m != null && !m.urgent() && m.priority == 5 && "warning,x".equals(m.tags) && "Disk".equals(m.title), "NtfyMsg.parse mesaj");
        ok(NtfyMsg.parse("{\"id\":\"k\",\"event\":\"keepalive\",\"topic\":\"bilgi\"}") == null && NtfyMsg.parse("{\"event\":\"open\"}") == null && NtfyMsg.parse("garbage") == null, "keepalive/open/cop satir yok sayilir");
        ok(NtfyMsg.parse("{\"id\":\"x\",\"event\":\"message\",\"topic\":\"haber\"}") == null, "Eski konu bildirim uretmez");
        NtfyMsg d = NtfyMsg.parse("{\"id\":\"z\",\"time\":1,\"event\":\"message\",\"topic\":\"acil\",\"message\":\"m\"}");
        ok(d.urgent() && d.priority == 3 && d.title == null && "sunucu".equals(NtfyMsg.group("bilgi")) && "sunucu".equals(NtfyMsg.group("acil")), "oncelik varsayilani 3");

        java.util.Set<String> ids = new java.util.HashSet<>();
        NtfyInbox.Insert save = (msg, read) -> {
            boolean added = ids.add(msg.id);
            if (added) ok(read == "old".equals(msg.id), "sadece gecmis okundu sayilir");
            return added;
        };
        String old = "{\"event\":\"message\",\"id\":\"old\",\"topic\":\"acil\",\"time\":98}";
        String urgent = old.replace("old", "new").replace("98", "101");
        String info = urgent.replace("new", "info").replace("acil", "bilgi");
        NtfyInbox history = new NtfyInbox(save, 0, 100);
        ok("?since=all&poll=1".equals(history.query(true)) && history.accept(old) == null
            && history.since() == 100 && ids.contains("old"), "ilk gecmis sessiz yuklenir");
        NtfyInbox live = new NtfyInbox(save, history.since(), 101);
        ok("?since=99".equals(live.query(true)) && live.accept(old) == null && live.accept(urgent).urgent()
            && live.accept(urgent) == null, "canli acil bir kez");
        NtfyInbox poll = new NtfyInbox(save, live.since(), 102);
        ok("?since=100&poll=1".equals(poll.query(false)) && poll.accept(urgent) == null
            && !poll.accept(info).urgent() && live.accept(info) == null && poll.since() == 101,
            "ayni saniyedeki bilgi ve is-akis tekrari");

        t0 = System.currentTimeMillis();
        ok(Net.pick(Arrays.asList("http://127.0.0.1:1", "http://127.0.0.1:2"), "/", 1500) == null && System.currentTimeMillis() - t0 < 1900, "Net.pick: ag yok -> null (<1.9 sn)");

        ok("sistem".equals(Tm.norm("portal"))
            && "sistem".equals(Tm.norm("sicak"))
            && "sistem".equals(Tm.norm("atlas"))
            && "sistem".equals(Tm.norm("kolay"))
            && "sistem".equals(Tm.norm("wallpaper"))
            && "sistem".equals(Tm.norm("sistem"))
            && "sistem".equals(Tm.norm(null))
            && "sistem".equals(Tm.norm("x"))
            && "takimyildiz".equals(Tm.norm("takimyildiz"))
            && "gravur".equals(Tm.norm("gravur")), "Tm.norm eski/yeni tema degerleri");
        boolean paletler = Palet.colors("sistem") == null && Palet.IDS.length == 15;
        for (String id : Palet.IDS) {
            int[] c = Palet.colors(id);
            if ("sistem".equals(id)) continue;
            paletler &= c != null && c.length == 16 && id.equals(Tm.norm(id))
                && kontrast(c[5], c[0]) >= 4.5 && kontrast(c[5], c[1]) >= 4.5 && kontrast(c[10], c[8]) >= 4.5;
        }
        ok(paletler, "Palet: 15 tema, metin karsitligi");
        String shared = Tm.sharedDomain("https://example.com", "https://desk.example.com");
        ok("example.com".equals(shared)
            && "example.com".equals(Tm.sharedDomain("https://portal.example.com", "https://desk.example.com"))
            && Tm.sharedDomain("https://a.co.uk", "https://b.co.uk") == null
            && Tm.sharedDomain("https://a.com.tr", "https://b.com.tr") == null
            && Tm.sharedDomain("https://a.ts.net", "https://b.ts.net") == null
            && "tail123.ts.net".equals(Tm.sharedDomain("https://a.tail123.ts.net", "https://b.tail123.ts.net"))
            && Tm.sharedDomain("https://example.com", "https://other.org") == null
            && Tm.sharedDomain("http://192.168.1.10", "http://192.168.1.10:7810") == null, "Tm.sharedDomain");
        java.util.List<String> allCfg = Arrays.asList("http://192.168.1.10:8080", "https://panel.example.com", "https://beyin.example.com", "https://portal.example.com", "https://other.org");
        ok("example.com".equals(Tm.sharedDomain("https://beyin.example.com", allCfg))
            && "example.com".equals(Tm.sharedDomain("https://panel.example.com", allCfg))
            && Tm.sharedDomain("https://other.org", allCfg) == null
            && Tm.sharedDomain("http://192.168.1.10:8080", allCfg) == null
            && "example.com".equals(Tm.sharedDomain(Arrays.asList("http://192.168.1.10", "https://beyin.example.com", "https://portal.example.com"))), "Tm.sharedDomain coklu adres");
        ok(Tm.isInternalHost("panel.example.com", allCfg)
            && Tm.isInternalHost("sub.portal.example.com", allCfg)
            && !Tm.isInternalHost("github.com", allCfg)
            && Tm.isAuthUrl("team.cloudflareaccess.com", "/cdn-cgi/access", allCfg)
            && Tm.isAuthUrl("auth.example.com", "/authorize", allCfg)
            && Tm.isAuthUrl("github.com", "/login/oauth/authorize", allCfg)
            && !Tm.isAuthUrl("github.com", "/makolay322/Kolay-Portal", allCfg), "Tm.isInternalHost / Tm.isAuthUrl");
        String[] mi = Tm.parseMediaIntent("intent://h.example:8093/t/1.ab/r/cD/a%20b.mkv#Intent;scheme=http;action=android.intent.action.VIEW;type=video/*;package=org.videolan.vlc;end");
        ok(mi != null && "http://h.example:8093/t/1.ab/r/cD/a%20b.mkv".equals(mi[0]) && "video/*".equals(mi[1]) && "org.videolan.vlc".equals(mi[2])
            && Tm.parseMediaIntent("intent:http://h.example/x.mp3#Intent;action=android.intent.action.VIEW;type=audio/*;end") != null
            && Tm.parseMediaIntent("intent://h.example/x#Intent;scheme=http;action=android.intent.action.VIEW;type=video/*;end")[2].isEmpty()
            && Tm.parseMediaIntent("intent://h/x#Intent;scheme=file;type=video/*;end") == null
            && Tm.parseMediaIntent("intent://h/x#Intent;scheme=http;action=android.intent.action.SEND;type=video/*;end") == null
            && Tm.parseMediaIntent("intent://h/x#Intent;scheme=http;type=text/html;end") == null
            && Tm.parseMediaIntent("intent://h/x#Intent;scheme=http;type=video/*;package=a b;end") == null
            && Tm.parseMediaIntent("intent:#Intent;component=a/b;type=video/*;end") == null
            && Tm.parseMediaIntent("https://h/x") == null && Tm.parseMediaIntent(null) == null, "Tm.parseMediaIntent");
        ok(Tm.isExternalScheme("mailto") && Tm.isExternalScheme("tel") && !Tm.isExternalScheme("intent")
            && !Tm.isExternalScheme("file") && !Tm.isExternalScheme("about") && !Tm.isExternalScheme("https".substring(5)),
            "Tm.isExternalScheme");
        java.util.List<String> ts = Arrays.asList("http://box.tail123.ts.net");
        ok(Tm.isInternalHost("nas.tail123.ts.net", ts) && !Tm.isInternalHost("evil.tail999.ts.net", ts),
            "Tm.isInternalHost tailnet sınırı");
        ok(Tm.cookie("atlas", "192.168.1.10", shared).equals("tema=sistem; path=/; max-age=31536000; SameSite=Lax")
            && Tm.cookie("takimyildiz", "192.168.1.10", shared).equals("tema=takimyildiz; path=/; max-age=31536000; SameSite=Lax")
            && Tm.cookie("sistem", "example.com", shared).endsWith("; domain=.example.com")
            && Tm.cookie("sicak", "desk.example.com", shared).equals("tema=sistem; path=/; max-age=31536000; SameSite=Lax; domain=.example.com")
            && !Tm.cookie("sistem", "evilexample.com", shared).contains("domain")
            && !Tm.cookie("sistem", null, shared).contains("domain"), "Tm.cookie");

        ok(Arrays.equals("kolay-portal-test?>".getBytes("UTF-8"), Verify.decodeBase64(Base64.getEncoder().encodeToString("kolay-portal-test?>".getBytes("UTF-8"))))
            && Arrays.equals(new byte[]{(byte) 0xfb, (byte) 0xff}, Verify.decodeBase64("-_8")), "Verify.decodeBase64 (standart + URL-safe)");

        String pref = SelfUpdateVerifier.allowedDownloadPrefix("makolay322", "kolay-apps", "portal");
        String sha = "a".repeat(64);
        String mfJson = "{\"versionCode\":35,\"versionName\":\"2026.12.10\",\"size\":1024,\"sha256\":\"" + sha + "\",\"signature\":\"MEUCIQ==\",\"url\":\"" + pref + "v2026.12.10/Kolay-Portal.apk\"}";
        SelfUpdateVerifier.Manifest mf = SelfUpdateVerifier.parseAndValidateManifest(mfJson, pref, SelfUpdateVerifier.DEFAULT_MAX_APK_BYTES);
        ok(mf.versionCode == 35 && SelfUpdateVerifier.isUpdateNewer(mf.versionCode, 34)
            && !SelfUpdateVerifier.isUpdateNewer(34, 34)
            && SelfUpdateVerifier.trustedHost("github.com")
            && SelfUpdateVerifier.trustedHost("objects.githubusercontent.com")
            && !SelfUpdateVerifier.trustedHost("evil.example")
            && SelfUpdateVerifier.shouldCheckNow(1000L, 0L, SelfUpdateVerifier.CHECK_INTERVAL_MS)
            && !SelfUpdateVerifier.shouldCheckNow(1000L, 500L, SelfUpdateVerifier.CHECK_INTERVAL_MS),
            "SelfUpdateVerifier manifest/host/interval");
        java.security.KeyPairGenerator kpg = java.security.KeyPairGenerator.getInstance("EC");
        kpg.initialize(new java.security.spec.ECGenParameterSpec("secp256r1"));
        KeyPair kp = kpg.generateKeyPair();
        byte[] payload = "portal-apk".getBytes("UTF-8");
        java.security.Signature signer = java.security.Signature.getInstance("SHA256withECDSA");
        signer.initSign(kp.getPrivate());
        signer.update(payload);
        byte[] sigDer = signer.sign();
        String pubB64 = Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());
        ok(SelfUpdateVerifier.verifySignature(payload, sigDer, pubB64)
            && !SelfUpdateVerifier.verifySignature("tampered".getBytes("UTF-8"), sigDer, pubB64),
            "SelfUpdateVerifier ECDSA P-256");

        kurTests();
        kolayTests();

        hs.stop(0);
        slow.stop(0);
        System.out.println(fail == 0 ? "TUMU GECTI" : ("BASARISIZ: " + fail));
        System.exit(fail == 0 ? 0 : 1);
    }
}
