package app.kolay.panel;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;

/** Etkin tema renkleri: sistem (Claude açık/koyu) ya da Palet'teki sabit paletlerden biri. */
final class Th {
    private Th() {}
    static int bg, surface, surface2, well, line, ink, ink2, ink3, accent, accentInk, onAccent, accentSoft, ok, warn, danger, info;
    static boolean light;   // sistem açık: koyu sistem çubuğu simgeleri, açık Material teması
    static String name = Tm.SISTEM;
    static float density = 3;

    static void load(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        name = Store.theme(c);
        boolean sysDark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int[] p = Palet.colors(name);
        if (p != null) {
            bg = p[0]; surface = p[1]; surface2 = p[2]; well = p[3]; line = p[4]; ink = p[5]; ink2 = p[6]; ink3 = p[7];
            accent = p[8]; accentInk = p[9]; onAccent = p[10]; accentSoft = p[11];
            ok = p[12]; warn = p[13]; danger = p[14]; info = p[15];
            light = Color.red(bg) + Color.green(bg) + Color.blue(bg) > 384;
        } else if (sysDark) {
            light = false;
            bg = 0xFF191512; surface = 0xFF221D19; surface2 = 0xFF2B2520; well = 0xFF14110E; line = 0x1AF0E1D2; ink = 0xFFF3EDE7; ink2 = 0xFFC2B7AB; ink3 = 0xFFA39789;
            accent = 0xFFD97757; accentInk = 0xFFE58B6C; onAccent = 0xFF1D0F08; accentSoft = 0x24D97757;
            ok = 0xFF8FCCA5; warn = 0xFFE9BD63; danger = 0xFFF0918A; info = 0xFF9FC6E4;
        } else {
            light = true;
            bg = 0xFFF6F1E8; surface = 0xFFFFFDF8; surface2 = 0xFFEFE8DC; well = 0xFFFFFDF9; line = 0x243C2819; ink = 0xFF2A2119; ink2 = 0xFF5A4F46; ink3 = 0xFF665A4E;
            accent = 0xFFA8481F; accentInk = 0xFF9C4220; onAccent = 0xFFFFFFFF; accentSoft = 0x1FB9532F;
            ok = 0xFF2A7450; warn = 0xFF82590A; danger = 0xFFB3393A; info = 0xFF245F8A;
        }
    }

    /** Durum/gezinme çubuğu simgeleri: açık temada koyu. */
    @SuppressWarnings("deprecation")
    static int barFlags() {
        if (!light) return 0;
        int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        return f;
    }
    @SuppressWarnings("deprecation")
    static void bars(Window w, int nav) {
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(light && Build.VERSION.SDK_INT < 26 ? ink : nav);   // API 24-25: gezinme simgeleri hep beyaz
        w.getDecorView().setSystemUiVisibility(barFlags());
    }
    static int dp(float v) { return (int) (v * density + .5f); }
    static GradientDrawable box(int fill, float radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }
    static GradientDrawable sheet(int fill) {
        GradientDrawable g = new GradientDrawable(); g.setColor(fill); float r = dp(20);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0}); return g;
    }
    static Drawable barBg(int fill, int border, boolean top) {
        int h = Math.max(1, dp(1));
        LayerDrawable ld = new LayerDrawable(new Drawable[]{new ColorDrawable(fill), new ColorDrawable(border)});
        ld.setLayerHeight(1, h);
        ld.setLayerGravity(1, top ? Gravity.TOP : Gravity.BOTTOM);
        return ld;
    }
    static Drawable ripple(int color, Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
    }
    static Drawable rippleBorderless(int color, Drawable mask) {
        return new RippleDrawable(ColorStateList.valueOf(color), null, mask);
    }
    static int alpha(int c, int a) { return Color.argb(a, Color.red(c), Color.green(c), Color.blue(c)); }
}
