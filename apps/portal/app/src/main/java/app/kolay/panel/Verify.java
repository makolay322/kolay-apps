package app.kolay.panel;

import java.io.ByteArrayOutputStream;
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

/** Saf-Java SHA-256 ve ECDSA P-256 imza doğrulama (API 24+ ve masaüstü JVM uyumlu). */
final class Verify {
    private Verify() {}

    static String sha256(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return sha256(in);
        }
    }

    static String sha256(InputStream in) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    static byte[] decodeBase64(String s) {
        if (s == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream((s.length() * 3) / 4);
        int buf = 0;
        int bits = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int val;
            if (c >= 'A' && c <= 'Z') val = c - 'A';
            else if (c >= 'a' && c <= 'z') val = c - 'a' + 26;
            else if (c >= '0' && c <= '9') val = c - '0' + 52;
            else if (c == '+' || c == '-') val = 62;
            else if (c == '/' || c == '_') val = 63;
            else if (c == '=' || c <= ' ') continue;
            else throw new IllegalArgumentException("Geçersiz base64 karakteri");
            buf = (buf << 6) | val;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out.write((buf >> bits) & 0xFF);
            }
        }
        return out.toByteArray();
    }

    static boolean signature(File data, byte[] sigDer, String[] pubKeysB64) {
        if (sigDer == null || sigDer.length == 0 || pubKeysB64 == null) return false;
        for (String k : pubKeysB64) {
            if (signature(data, sigDer, k)) return true;
        }
        return false;
    }

    static boolean signature(File data, byte[] sigDer, String pubB64) {
        try {
            PublicKey k = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(decodeBase64(pubB64)));
            Signature sig = Signature.getInstance("SHA256withECDSA");
            sig.initVerify(k);
            try (InputStream in = new FileInputStream(data)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) sig.update(buf, 0, n);
            }
            return sig.verify(sigDer);
        } catch (Exception e) {
            return false;
        }
    }
}
