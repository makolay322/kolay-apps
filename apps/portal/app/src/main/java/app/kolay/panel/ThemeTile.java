package app.kolay.panel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Tema matrisinin bir karosu: temanın renkleriyle durağan küçük önizleme ve adı. */
final class ThemeTile extends LinearLayout {
    ThemeTile(Context c, String id, boolean sel) {
        super(c);
        setOrientation(VERTICAL);
        setClickable(true);
        setFocusable(true);
        setSelected(sel);
        String label = Palet.name(id);
        setContentDescription(Language.text("Theme: ", "Tema: ") + label + (sel ? Language.text(", selected", ", seçili") : ""));
        addView(new Preview(c, id, sel), new LayoutParams(-1, Ui.dp(48)));
        TextView t = Ui.tv(c, label, 10, Th.ink, sel);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 10);   // 5 sütunda büyük yazı tipi kelimeyi böler
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        addView(t, new LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private static final class Preview extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path icon, clip = new Path();
        private final RectF r = new RectF();
        private final int[] colors;
        private final boolean system, sel;

        Preview(Context c, String id, boolean sel) {
            super(c);
            this.sel = sel;
            system = Tm.SISTEM.equals(id);
            colors = Palet.colors(id);
            icon = parse(Palet.icon(id));
        }

        /** Mutlak M/L/C/Z yol verisi (tools/gen-themes.py üretir). */
        private static Path parse(String data) {
            Path path = new Path();
            String[] s = data.split(" ");
            float[] v = new float[6];
            for (int i = 0; i < s.length; ) {
                char cmd = s[i++].charAt(0);
                int n = cmd == 'C' ? 6 : cmd == 'Z' ? 0 : 2;
                for (int k = 0; k < n; k++) v[k] = Float.parseFloat(s[i++]);
                if (cmd == 'M') path.moveTo(v[0], v[1]);
                else if (cmd == 'L') path.lineTo(v[0], v[1]);
                else if (cmd == 'C') path.cubicTo(v[0], v[1], v[2], v[3], v[4], v[5]);
                else path.close();
            }
            return path;
        }

        private void box(Canvas cv, float l, float t, float right, float bottom, float radius, int color) {
            r.set(l, t, right, bottom);
            p.setColor(color);
            cv.drawRoundRect(r, radius, radius, p);
        }

        /** bg, surface, ink, accent renkleriyle karo. */
        private void draw(Canvas cv, int bg, int surface, int ink, int accent) {
            float w = getWidth(), h = getHeight(), pad = Ui.dp(6), top = h - Ui.dp(17);
            box(cv, 0, 0, w, h, 0, bg);
            box(cv, pad, top, w - pad, top + Ui.dp(12), Ui.dp(4), surface);
            box(cv, pad * 2, top + Ui.dp(4), pad * 2 + w * .32f, top + Ui.dp(7), Ui.dp(2), ink);
            p.setColor(accent);
            cv.drawCircle(w - pad * 2, top + Ui.dp(6), Ui.dp(3.5f), p);
            int side = Ui.dp(20);
            cv.save();
            cv.translate((w - side) / 2, Ui.dp(8));
            cv.scale(side / 24f, side / 24f);
            cv.drawPath(icon, p);
            cv.restore();
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), radius = Ui.dp(10);
            clip.reset();
            r.set(0, 0, w, h);
            clip.addRoundRect(r, radius, radius, Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);
            if (system) {   // cihaza uyar: yarısı açık, yarısı koyu
                cv.save(); cv.clipRect(0, 0, w / 2, h); draw(cv, 0xFFF6F1E8, 0xFFFFFDF8, 0xFF2A2119, 0xFFA8481F); cv.restore();
                cv.save(); cv.clipRect(w / 2, 0, w, h); draw(cv, 0xFF191512, 0xFF221D19, 0xFFF3EDE7, 0xFFD97757); cv.restore();
            } else {
                draw(cv, colors[0], colors[1], colors[5], colors[8]);
            }
            cv.restore();
            float stroke = Ui.dp(sel ? 2.5f : 1);
            r.set(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(stroke);
            p.setColor(sel ? Th.accent : Th.line);
            cv.drawRoundRect(r, radius, radius, p);
            p.setStyle(Paint.Style.FILL);
            if (sel) {
                float cx = w - Ui.dp(11), cy = Ui.dp(11);
                p.setColor(Th.accent);
                cv.drawCircle(cx, cy, Ui.dp(8), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Ui.dp(2));
                p.setColor(Th.onAccent);
                cv.drawLine(cx - Ui.dp(4), cy, cx - Ui.dp(1), cy + Ui.dp(3), p);
                cv.drawLine(cx - Ui.dp(1), cy + Ui.dp(3), cx + Ui.dp(4), cy - Ui.dp(3), p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }
}
