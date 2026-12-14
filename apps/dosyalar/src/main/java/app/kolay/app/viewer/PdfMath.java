package app.kolay.app.viewer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure arithmetic of the PDF viewer (no Android types, testable on a desktop JVM): double-page spreads, page fitting,
 * the fast scroller's mapping and the remembered reading positions.
 */
final class PdfMath {
    private PdfMath() {}

    static final float MAX_ZOOM = 4f;   // = ZoomLayout.MAX (kept here so this class needs no Android types)

    // ---- spreads: in double-page mode the first page (cover) stands alone, then pages pair up (2–3, 4–5, …)

    static int spreads(int pages, boolean dbl) {
        if (pages <= 0) return 0;
        return dbl ? 1 + pages / 2 : pages;
    }

    static int spreadOf(int page, boolean dbl) {
        if (page <= 0) return 0;
        return dbl ? (page + 1) / 2 : page;
    }

    static int firstPage(int spread, boolean dbl) {
        if (spread <= 0) return 0;
        return dbl ? spread * 2 - 1 : spread;
    }

    static int pagesIn(int spread, int pages, boolean dbl) {
        if (spread < 0 || pages <= 0) return 0;
        int f = firstPage(spread, dbl);
        if (f >= pages) return 0;
        return dbl && spread > 0 ? Math.min(2, pages - f) : 1;
    }

    /**
     * Places the {@code k} pages of one spread (aspects = height / width) in a box {@code w} wide. {@code fitPage}: each page
     * also fits the viewport height {@code h}; {@code twoSlots}: a lone page takes a half-width slot like its neighbours.
     * Returns {x0, w0, h0, x1, w1, h1, …, spreadHeight}; the pages are centred horizontally.
     */
    static float[] layout(float[] aspect, int k, float w, float h, float gap, boolean fitPage, boolean twoSlots) {
        float[] r = new float[3 * k + 1];
        if (k <= 0 || w <= 0) return r;
        float slot = twoSlots || k > 1 ? (w - gap) / 2f : w;
        float total = 0, tallest = 0;
        for (int i = 0; i < k; i++) {
            float a = aspect[i] > 0 ? aspect[i] : 1.414f;
            float pw = slot;
            if (fitPage && h > 0) pw = Math.min(pw, h / a);
            float ph = pw * a;
            r[3 * i + 1] = pw; r[3 * i + 2] = ph;
            total += pw;
            tallest = Math.max(tallest, ph);
        }
        total += gap * (k - 1);
        float x = (w - total) / 2f;
        for (int i = 0; i < k; i++) { r[3 * i] = x; x += r[3 * i + 1] + gap; }
        r[3 * k] = tallest;
        return r;
    }

    // ---- page bitmaps

    /**
     * Bitmap size {w, h} for a page shown {@code width} px wide at render scale {@code q} (aspect = height / width),
     * scaled down to at most {@code maxPixels}. Used both to render and to judge whether a cached bitmap is sharp enough,
     * so a capped page is not re-rendered at every draw.
     */
    static int[] renderSize(int width, float q, float aspect, long maxPixels) {
        int w = Math.round(width * q), h = Math.round(w * aspect);
        if (maxPixels > 0 && (long) w * h > maxPixels) {
            double f = Math.sqrt(maxPixels / (double) ((long) w * h));
            w = (int) (w * f); h = (int) (h * f);
        }
        return new int[]{w, h};
    }

    /**
     * Pixel cap per page bitmap so that {@code pages} of them (4 bytes / pixel) fit in a cache of {@code budgetBytes}:
     * the pages on screen at once never push each other out of the cache (which blanked and re-rendered them in turn).
     */
    static long pixelCap(long budgetBytes, int pages, long hardCap) {
        return Math.max(1, Math.min(hardCap, budgetBytes / 4 / Math.max(1, pages)));
    }

    // ---- fast scroller

    /** Thumb position 0…1 for a fractional index ({@code pos}: first visible item + the part of it scrolled away). */
    static float thumbFraction(float pos, int count) {
        if (count <= 1) return 0f;
        return clamp(pos / (count - 1), 0f, 1f);
    }

    /** Item index under a thumb position 0…1. */
    static int indexAt(float fraction, int count) {
        if (count <= 1) return 0;
        return Math.round(clamp(fraction, 0f, 1f) * (count - 1));
    }

    static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }

    // ---- remembered positions

    /** Where reading stopped: page index, how far into that page (0…1) and the zoom. */
    static final class Pos {
        final int page; final float frac, zoom; final long used;
        Pos(int page, float frac, float zoom, long used) {
            this.page = Math.max(0, page); this.frac = clamp(frac, 0f, 1f); this.zoom = clamp(zoom, 1f, MAX_ZOOM); this.used = used;
        }
        /** The very start at 1×: nothing worth remembering. */
        boolean atStart() { return page == 0 && frac < 0.02f && zoom < 1.01f; }
    }

    static String encode(Pos p) {
        return String.format(Locale.ROOT, "%d,%.4f,%.3f,%d", p.page, p.frac, p.zoom, p.used);
    }

    /** Null for a missing or damaged value. */
    static Pos decode(Object v) {
        if (v == null) return null;
        String[] f = String.valueOf(v).split(",");
        if (f.length != 4) return null;
        try { return new Pos(Integer.parseInt(f[0]), Float.parseFloat(f[1]), Float.parseFloat(f[2]), Long.parseLong(f[3])); }
        catch (NumberFormatException e) { return null; }
    }

    /** Keys to drop so that at most {@code max} entries stay, {@code keep} included; least recently used go first. */
    static List<String> evict(Map<String, ?> all, int max, String keep) {
        List<Map.Entry<String, ?>> others = new ArrayList<>();
        for (Map.Entry<String, ?> e : all.entrySet()) if (!e.getKey().equals(keep)) others.add(e);
        List<String> out = new ArrayList<>();
        int room = Math.max(0, max - 1);
        if (others.size() <= room) return out;
        others.sort((a, b) -> Long.compare(used(a.getValue()), used(b.getValue())));
        for (int i = 0; i < others.size() - room; i++) out.add(others.get(i).getKey());
        return out;
    }

    private static long used(Object v) { Pos p = decode(v); return p == null ? Long.MIN_VALUE : p.used; }

    /**
     * Stable key of a file's content, the same wherever it is opened from (local path, Samba copy, another app's link):
     * SHA-256 over the size and the first and last 64 KB. The path or name is never stored.
     */
    static String fileKey(long size, byte[] head, int headLen, byte[] tail, int tailLen) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(("pdf:" + size + ":").getBytes(StandardCharsets.US_ASCII));
            d.update(head, 0, headLen);
            d.update(tail, 0, tailLen);
            byte[] h = d.digest();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 16; i++) b.append(String.format(Locale.ROOT, "%02x", h[i]));
            return b.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
