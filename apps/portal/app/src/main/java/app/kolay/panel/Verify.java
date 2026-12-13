package app.kolay.panel;

import java.io.ByteArrayOutputStream;

/** Saf-Java base64 çözücü (standart + URL-safe; API 24+ ve masaüstü JVM uyumlu). */
final class Verify {
    private Verify() {}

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
            else throw new IllegalArgumentException(Language.text("Invalid base64 character", "Geçersiz base64 karakteri"));
            buf = (buf << 6) | val;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out.write((buf >> bits) & 0xFF);
            }
        }
        return out.toByteArray();
    }
}
