package app.kolay.panel;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/** Bağlantı seçici + minimal HTTP (saf Java; Android bağımlılığı yok). */
final class Net {
    private Net() {}

    static final class Resp { int code; String body; }

    /** "192.168.1.10:2586" -> "http://192.168.1.10:2586"; sondaki / atılır. */
    static String norm(String a) {
        a = a == null ? "" : a.trim();
        if (a.isEmpty()) return "";
        if (!a.matches("(?i)^https?://.*")) a = "http://" + a;
        while (a.endsWith("/")) a = a.substring(0, a.length() - 1);
        return a;
    }

    static List<String> split(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null) return out;
        for (String p : csv.split("[,;\\s]+")) { String n = norm(p); if (!n.isEmpty() && !out.contains(n)) out.add(n); }
        return out;
    }

    /** Adayları paralel dener; ilk yanıt vereni (HTTP <500 → yanıt var) döndürür, yoksa null. */
    static String pick(List<String> bases, final String probe, final int timeoutMs) {
        if (bases.isEmpty()) return null;
        final BlockingQueue<String> q = new ArrayBlockingQueue<>(bases.size());
        for (final String b : bases) {
            Thread t = new Thread(() -> {
                try { Resp r = req("GET", b + probe, (String) null, null, timeoutMs); q.offer(r.code < 500 ? b : ""); }
                catch (Exception e) { q.offer(""); }
            });
            t.setDaemon(true); t.start();
        }
        try {
            long end = System.currentTimeMillis() + timeoutMs + 400;
            for (int n = 0; n < bases.size(); n++) {
                long left = end - System.currentTimeMillis();
                if (left <= 0) break;
                String r = q.poll(left, TimeUnit.MILLISECONDS);
                if (r == null) break;
                if (!r.isEmpty()) return r;
            }
        } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        return null;
    }

    static String label(String base) {
        if (base == null) return "yok";
        String l = base.toLowerCase();
        if (l.startsWith("https://")) return "HTTPS";
        if (l.contains("//100.")) return "Tailscale";
        if (l.contains("//10.") || l.contains("//192.168.") || l.contains("//172.")) return "LAN";
        return Language.text("private", "özel");
    }

    static Resp req(String method, String url, String auth, String body, int timeoutMs) throws Exception {
        java.util.Map<String, String> h = new java.util.HashMap<>();
        if (auth != null) h.put("Authorization", auth);
        return req(method, url, h, body, timeoutMs);
    }

    static Resp req(String method, String url, java.util.Map<String, String> headers, String body, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs); c.setReadTimeout(Math.max(timeoutMs, 4000));
        c.setInstanceFollowRedirects(false);
        c.setRequestMethod(method);
        c.setRequestProperty("Accept", "application/json");
        for (java.util.Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
        if (body != null) { c.setDoOutput(true); c.getOutputStream().write(body.getBytes("UTF-8")); }
        Resp r = new Resp(); r.code = c.getResponseCode();
        InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) { r.body = ""; return r; }
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
        while ((n = in.read(b)) > 0 && o.size() < 4_000_000) o.write(b, 0, n);
        in.close(); r.body = o.toString("UTF-8");
        return r;
    }

    static String basic(String u, String p) {
        byte[] d; try { d = (u + ":" + p).getBytes("UTF-8"); } catch (Exception e) { d = new byte[0]; }
        String T = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder b = new StringBuilder("Basic ");
        for (int i = 0; i < d.length; i += 3) {
            int n = (d[i] & 255) << 16 | (i + 1 < d.length ? (d[i + 1] & 255) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 255 : 0);
            b.append(T.charAt(n >> 18 & 63)).append(T.charAt(n >> 12 & 63))
             .append(i + 1 < d.length ? T.charAt(n >> 6 & 63) : '=').append(i + 2 < d.length ? T.charAt(n & 63) : '=');
        }
        return b.toString();
    }
}
