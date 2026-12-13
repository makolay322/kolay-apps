package app.kolay.panel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal JSON ayrıştırıcı (bağımlılıksız, JVM'de de çalışır → birim test). Çıktı: Map, List, String, Long/Double, Boolean, null. */
final class Json {
    private final String s; private int i;
    private Json(String s) { this.s = s; }

    static Object parse(String s) {
        Json j = new Json(s); j.ws(); Object v = j.val(); j.ws();
        if (j.i != s.length()) throw new IllegalArgumentException(Language.text("extra data at ", "fazla veri @") + j.i);
        return v;
    }

    @SuppressWarnings("unchecked") static Map<String, Object> obj(Object o) { return o instanceof Map ? (Map<String, Object>) o : null; }
    @SuppressWarnings("unchecked") static List<Object> arr(Object o) { return o instanceof List ? (List<Object>) o : null; }
    static String str(Map<String, Object> m, String k) { Object v = m == null ? null : m.get(k); return v == null ? null : String.valueOf(v); }
    static long lng(Map<String, Object> m, String k, long d) { Object v = m == null ? null : m.get(k); return v instanceof Number ? ((Number) v).longValue() : d; }
    static boolean bool(Map<String, Object> m, String k) { return m != null && Boolean.TRUE.equals(m.get(k)); }

    /** JSON metin değeri (tırnaklı, kaçışlı). */
    static String quote(String v) {
        StringBuilder b = new StringBuilder("\"");
        for (int k = 0; k < v.length(); k++) {
            char c = v.charAt(k);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private void ws() { while (i < s.length() && s.charAt(i) <= ' ') i++; }
    private Object val() {
        if (i >= s.length()) throw new IllegalArgumentException(Language.text("unexpected end", "beklenmedik son"));
        char c = s.charAt(i);
        if (c == '{') {
            i++; Map<String, Object> m = new LinkedHashMap<>(); ws();
            if (s.charAt(i) == '}') { i++; return m; }
            while (true) {
                ws(); String k = str(); ws(); expect(':'); ws(); m.put(k, val()); ws();
                char d = s.charAt(i++);
                if (d == '}') return m;
                if (d != ',') throw new IllegalArgumentException(Language.text("expected comma at ", "',' bekleniyordu @") + i);
            }
        }
        if (c == '[') {
            i++; List<Object> a = new ArrayList<>(); ws();
            if (s.charAt(i) == ']') { i++; return a; }
            while (true) {
                ws(); a.add(val()); ws();
                char d = s.charAt(i++);
                if (d == ']') return a;
                if (d != ',') throw new IllegalArgumentException(Language.text("expected comma at ", "',' bekleniyordu @") + i);
            }
        }
        if (c == '"') return str();
        if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i)) { i += 4; return null; }
        int b = i;
        while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
        if (b == i) throw new IllegalArgumentException(Language.text("invalid value at ", "geçersiz değer @") + i);
        String n = s.substring(b, i);
        if (n.indexOf('.') < 0 && n.indexOf('e') < 0 && n.indexOf('E') < 0) return Long.parseLong(n);
        return Double.parseDouble(n);
    }
    private void expect(char c) { if (s.charAt(i++) != c) throw new IllegalArgumentException("'" + c + Language.text("' expected at ", "' bekleniyordu @") + i); }
    private String str() {
        expect('"'); StringBuilder b = new StringBuilder();
        while (true) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            char e = s.charAt(i++);
            switch (e) {
                case 'n': b.append('\n'); break; case 't': b.append('\t'); break; case 'r': b.append('\r'); break;
                case 'b': b.append('\b'); break; case 'f': b.append('\f'); break;
                case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                default: b.append(e);
            }
        }
    }
}
