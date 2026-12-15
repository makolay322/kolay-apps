package app.kolay.panel;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Locale;
import java.util.Map;

/** Saf-Java güncelleme manifesti, SHA-256 ve ECDSA P-256 doğrulayıcı (JVM birim testleriyle uyumlu). */
final class SelfUpdateVerifier {
    private SelfUpdateVerifier() {}

    static final long DEFAULT_MAX_APK_BYTES = 50L << 20;
    static final long CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;

    static final class Manifest {
        final long versionCode;
        final String versionName;
        final long size;
        final String sha256;
        final String signature;
        final String url;

        Manifest(long versionCode, String versionName, long size, String sha256, String signature, String url) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.size = size;
            this.sha256 = sha256;
            this.signature = signature;
            this.url = url;
        }
    }

    static String manifestUrl(String owner, String repo, String tagPrefix) {
        return "https://github.com/" + owner + "/" + repo + "/releases/download/" + tagPrefix + "-latest/manifest.json";
    }

    static String allowedDownloadPrefix(String owner, String repo, String tagPrefix) {
        return "https://github.com/" + owner + "/" + repo + "/releases/download/" + tagPrefix + "-";
    }

    static boolean trustedHost(String host) {
        if (host == null || host.trim().isEmpty()) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        return "github.com".equals(lower) || lower.endsWith(".githubusercontent.com");
    }

    static boolean shouldCheckNow(long nowMs, long lastCheckMs, long intervalMs) {
        return lastCheckMs <= 0L || nowMs < lastCheckMs || (nowMs - lastCheckMs) >= intervalMs;
    }

    static boolean isUpdateNewer(long manifestVc, long installedVc) {
        return manifestVc > installedVc;
    }

    static Manifest parseAndValidateManifest(String rawJson, String allowedPrefix, long maxApkBytes) {
        Map<String, Object> m = Json.obj(Json.parse(rawJson));
        if (m == null) throw new SecurityException("Invalid manifest JSON");
        long vc = Json.lng(m, "versionCode", 0L);
        String vn = Json.str(m, "versionName");
        long size = Json.lng(m, "size", 0L);
        String sha = Json.str(m, "sha256");
        String sig = Json.str(m, "signature");
        String url = Json.str(m, "url");

        if (vc <= 0L) throw new SecurityException("Invalid versionCode");
        if (vn == null || vn.trim().isEmpty()) throw new SecurityException("Missing versionName");
        if (url == null || !url.startsWith(allowedPrefix)) throw new SecurityException("Unexpected download URL");
        if (size <= 0L || size > maxApkBytes) throw new SecurityException("Invalid APK size");
        String normSha = sha == null ? "" : sha.trim().toLowerCase(Locale.ROOT);
        if (!isHex64(normSha)) throw new SecurityException("Invalid SHA-256 format");
        if (sig == null || sig.trim().isEmpty()) throw new SecurityException("Missing signature");
        return new Manifest(vc, vn.trim(), size, normSha, sig.trim(), url);
    }

    private static boolean isHex64(String s) {
        if (s.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = s.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!ok) return false;
        }
        return true;
    }

    static String sha256(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            return sha256(in);
        }
    }

    static String sha256(InputStream in) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    static boolean verifySignature(File file, byte[] sigDer, String pubB64) {
        if (sigDer == null || sigDer.length == 0 || pubB64 == null || pubB64.isEmpty()) return false;
        try {
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Verify.decodeBase64(pubB64)));
            Signature sig = Signature.getInstance("SHA256withECDSA");
            sig.initVerify(key);
            try (FileInputStream in = new FileInputStream(file)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) sig.update(buf, 0, n);
            }
            return sig.verify(sigDer);
        } catch (Exception e) {
            return false;
        }
    }

    static boolean verifySignature(byte[] data, byte[] sigDer, String pubB64) {
        if (sigDer == null || sigDer.length == 0 || pubB64 == null || pubB64.isEmpty()) return false;
        try {
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Verify.decodeBase64(pubB64)));
            Signature sig = Signature.getInstance("SHA256withECDSA");
            sig.initVerify(key);
            sig.update(data);
            return sig.verify(sigDer);
        } catch (Exception e) {
            return false;
        }
    }
}
