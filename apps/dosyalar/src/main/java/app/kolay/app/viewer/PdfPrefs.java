package app.kolay.app.viewer;

import android.content.Context;
import android.content.SharedPreferences;

/** The PDF viewer's display options and the remembered reading positions (hashed file keys, never paths). */
final class PdfPrefs {
    private PdfPrefs() {}

    static final int MODE_SCROLL = 0, MODE_PAGED = 1;
    static final int FIT_WIDTH = 0, FIT_PAGE = 1;
    static final int COLOR_NORMAL = 0, COLOR_SEPIA = 1, COLOR_NIGHT = 2;
    static final int ORIENT_AUTO = 0, ORIENT_PORTRAIT = 1, ORIENT_LANDSCAPE = 2;
    static final int[] GAP_DP = {0, 8, 16};
    private static final int POS_MAX = 300;

    static final class Options {
        int mode, fit, color, gap = 1, orient;
        boolean dbl = true, keepOn, vol;
        float bright = -1f;   // < 0: the system brightness
    }

    private static SharedPreferences opts(Context c) { return c.getSharedPreferences("pdfview", Context.MODE_PRIVATE); }
    private static SharedPreferences pos(Context c) { return c.getSharedPreferences("pdfpos", Context.MODE_PRIVATE); }

    static Options load(Context c) {
        SharedPreferences p = opts(c);
        Options o = new Options();
        o.mode = p.getInt("mode", o.mode);
        o.fit = p.getInt("fit", o.fit);
        o.color = p.getInt("color", o.color);
        o.gap = Math.max(0, Math.min(GAP_DP.length - 1, p.getInt("gap", o.gap)));
        o.orient = p.getInt("orient", o.orient);
        o.dbl = p.getBoolean("dbl", o.dbl);
        o.keepOn = p.getBoolean("keep_on", o.keepOn);
        o.vol = p.getBoolean("vol", o.vol);
        o.bright = p.getFloat("bright", o.bright);
        return o;
    }

    static void save(Context c, Options o) {
        opts(c).edit().putInt("mode", o.mode).putInt("fit", o.fit).putInt("color", o.color).putInt("gap", o.gap)
            .putInt("orient", o.orient).putBoolean("dbl", o.dbl).putBoolean("keep_on", o.keepOn).putBoolean("vol", o.vol)
            .putFloat("bright", o.bright).apply();
    }

    static PdfMath.Pos recall(Context c, String key) { return key == null ? null : PdfMath.decode(pos(c).getString(key, null)); }

    /** Stores the position (the start at 1× is forgotten instead); the least recently used beyond {@value #POS_MAX} are dropped. */
    static void remember(Context c, String key, PdfMath.Pos p) {
        if (key == null) return;
        SharedPreferences sp = pos(c);
        if (p.atStart()) { if (sp.contains(key)) sp.edit().remove(key).apply(); return; }
        SharedPreferences.Editor e = sp.edit().putString(key, PdfMath.encode(p));
        for (String k : PdfMath.evict(sp.getAll(), POS_MAX, key)) e.remove(k);
        e.apply();
    }
}
