package app.kolay.app.viewer;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

/** HTTPS downloads from GitHub only ({@link Config#trustedHost}), for the files Kolay fetches on demand ({@link TessData}, {@link OfficePlugin}). */
final class Download {
    private Download() {}

    private static HttpURLConnection open(String u) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "kolay");
        c.setInstanceFollowRedirects(true);
        return c;
    }

    /** After redirects the final endpoint must still be GitHub over HTTPS. */
    private static void requireTrusted(HttpURLConnection c) {
        URL u = c.getURL();
        if (!"https".equals(u.getProtocol()) || !("github.com".equals(u.getHost()) || u.getHost().endsWith(".githubusercontent.com"))) throw new SecurityException("güvenilmeyen sunucu: " + u.getHost());
    }

    /**
     * Downloads {@code u} into {@code to}; it must be exactly {@code expected} bytes. {@code progress} receives the bytes so
     * far, {@code cancelled} is polled between chunks (both may be null).
     */
    static void download(String u, File to, long expected, java.util.function.LongConsumer progress,
                         java.util.function.BooleanSupplier cancelled) throws IOException {
        HttpURLConnection c = open(u);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            requireTrusted(c);
            long total = 0;
            try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(to)) {
                byte[] b = new byte[65536]; int n;
                while ((n = in.read(b)) > 0) {
                    if (cancelled != null && cancelled.getAsBoolean()) throw new InterruptedIOException("iptal");
                    total += n; if (total > expected) throw new IOException("dosya beklenenden büyük"); o.write(b, 0, n);
                    if (progress != null) progress.accept(total);
                }
            }
            if (total != expected) throw new IOException("indirme eksik (" + total + "/" + expected + ")");
        } finally { c.disconnect(); }
    }
}
