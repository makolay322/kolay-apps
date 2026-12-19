package app.kolay.panel;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Küçük arayüz yardımcıları (tema renkleri Th'den). */
final class Ui {
    private Ui() {}
    static int dp(float v) { return Th.dp(v); }

    static TextView tv(Context c, CharSequence t, int sp, int color, boolean bold) {
        TextView v = new TextView(c); v.setText(t); v.setTextSize(sp); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    static TextView chip(Context c, String t, boolean sel) {
        TextView v = tv(c, t, 13, sel ? Th.onAccent : Th.ink2, true);
        v.setPadding(dp(14), dp(8), dp(14), dp(8));
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48));
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        styleChip(v, sel);
        return v;
    }
    static void styleChip(TextView v, boolean sel) {
        v.setTextColor(sel ? Th.onAccent : Th.ink2);
        v.setBackground(Th.ripple(
            Th.alpha(sel ? Th.onAccent : Th.accent, 48),
            Th.box(sel ? Th.accent : Th.surface2, 22, sel ? 0 : Th.line)));
    }
    static ImageView icon(Context c, int res, int color, int sizeDp) {
        ImageView v = new ImageView(c); v.setImageResource(res); v.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        int p = dp(10); v.setPadding(p, p, p, p);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        v.setBackground(Th.rippleBorderless(Th.alpha(Th.accent, 44), Th.box(Color.WHITE, sizeDp / 2f, 0)));
        return v;
    }
    static TextView button(Context c, String t, boolean primary) {
        TextView v = tv(c, t, 14, primary ? Th.onAccent : Th.ink, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(16), dp(10), dp(16), dp(10));
        v.setMinHeight(dp(48));
        v.setBackground(Th.ripple(
            Th.alpha(primary ? Th.onAccent : Th.accent, 48),
            Th.box(primary ? Th.accent : Th.surface2, 10, primary ? 0 : Th.line)));
        return v;
    }
    static View pad(Context c, int h) { View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(h))); return v; }

    static String ago(long ts) {
        long d = System.currentTimeMillis() / 1000 - ts;
        if (d < 60) return Language.text("now", "şimdi");
        if (d < 3600) return (d / 60) + Language.text(" min", " dk");
        if (d < 86400) return (d / 3600) + Language.text(" h", " sa");
        if (d < 7 * 86400) return (d / 86400) + Language.text(" d", " gün");
        return new java.text.SimpleDateFormat("d MMM", Language.locale()).format(new java.util.Date(ts * 1000));
    }
    static String clock(long ts) {
        return new java.text.SimpleDateFormat("d MMM HH:mm", Language.locale()).format(new java.util.Date(ts * 1000));
    }

    /** Üst çubuk: başlık + (isteğe bağlı) sağ düğmeler + altta 1dp çizgi. */
    static LinearLayout header(Context c, String title, View... right) {
        LinearLayout h = new LinearLayout(c); h.setOrientation(LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(16), dp(4), dp(6), dp(4));
        h.setBackground(Th.barBg(Th.bg, Th.line, false));
        TextView t = tv(c, title, 22, Th.ink, true);
        t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        h.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        for (View v : right) h.addView(v);
        return h;
    }
    static int transparent() { return Color.TRANSPARENT; }
}
