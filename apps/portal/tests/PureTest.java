package app.kolay.panel;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.net.InetSocketAddress;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;

/** Saf-Java birim testleri (sahte haber/ntfy sunucusu ve ECDSA imza testi). Çalıştırma: tests/run.sh */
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
        in.put("ntfy_topics", "sunucu,haber");
        in.put("ntfy_user", "ornek");
        in.put("ntfy_pass", "sahte-\"parola\\ğ");
        in.put("news_token", "sahte-token");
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

    public static void main(String[] a) throws Exception {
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

        NtfyMsg m = NtfyMsg.parse("{\"id\":\"abc\",\"time\":1796407292,\"event\":\"message\",\"topic\":\"alerts\",\"title\":\"Disk\",\"message\":\"%90\",\"priority\":5,\"tags\":[\"warning\",\"x\"],\"click\":\"https://c\"}");
        ok(m != null && m.priority == 5 && "warning,x".equals(m.tags) && "Disk".equals(m.title), "NtfyMsg.parse mesaj");
        ok(NtfyMsg.parse("{\"id\":\"k\",\"event\":\"keepalive\",\"topic\":\"alerts\"}") == null && NtfyMsg.parse("{\"event\":\"open\"}") == null && NtfyMsg.parse("garbage") == null, "keepalive/open/cop satir yok sayilir");
        NtfyMsg d = NtfyMsg.parse("{\"id\":\"z\",\"time\":1,\"event\":\"message\",\"topic\":\"home\",\"message\":\"m\"}");
        ok(d.priority == 3 && d.title == null && "sunucu".equals(NtfyMsg.group("media")) && "sunucu".equals(NtfyMsg.group("home")), "oncelik varsayilani 3");

        t0 = System.currentTimeMillis();
        ok(Net.pick(Arrays.asList("http://127.0.0.1:1", "http://127.0.0.1:2"), "/", 1500) == null && System.currentTimeMillis() - t0 < 1900, "Net.pick: ag yok -> null (<1.9 sn)");

        ok("sicak".equals(Tm.norm("portal")) && "takimyildiz".equals(Tm.norm("gece")) && "takimyildiz".equals(Tm.norm(null)) && "atlas".equals(Tm.norm("atlas")) && "sicak".equals(Tm.norm("sicak")) && "takimyildiz".equals(Tm.norm("x")), "Tm.norm eski/yeni tema degerleri");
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
        ok(Tm.cookie("atlas", "192.168.1.10", shared).equals("tema=atlas; path=/; max-age=31536000; SameSite=Lax")
            && Tm.cookie("sicak", "example.com", shared).endsWith("; domain=.example.com")
            && Tm.cookie("sicak", "desk.example.com", shared).endsWith("; domain=.example.com")
            && !Tm.cookie("sicak", "evilexample.com", shared).contains("domain")
            && !Tm.cookie("sicak", null, shared).contains("domain"), "Tm.cookie");

        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair kp = kpg.generateKeyPair();
        byte[] payload = "kolay-portal-test-payload".getBytes("UTF-8");
        File tmp = File.createTempFile("portal-verify", ".bin");
        tmp.deleteOnExit();
        try (FileOutputStream fos = new FileOutputStream(tmp)) { fos.write(payload); }
        Signature sig = Signature.getInstance("SHA256withECDSA");
        sig.initSign(kp.getPrivate());
        sig.update(payload);
        byte[] derSig = sig.sign();
        String pubB64 = Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());
        String sigB64 = Base64.getEncoder().encodeToString(derSig);
        byte[] decoded = Verify.decodeBase64(sigB64);
        byte[] tampered = decoded.clone();
        tampered[tampered.length - 1] ^= 1;
        ok(Verify.sha256(new ByteArrayInputStream(payload)).length() == 64
            && Arrays.equals(derSig, decoded)
            && Verify.signature(tmp, decoded, new String[]{pubB64})
            && !Verify.signature(tmp, tampered, new String[]{pubB64}), "Verify ECDSA P-256 + SHA-256 + Base64");

        kurTests();

        hs.stop(0);
        slow.stop(0);
        System.out.println(fail == 0 ? "TUMU GECTI" : ("BASARISIZ: " + fail));
        System.exit(fail == 0 ? 0 : 1);
    }
}
