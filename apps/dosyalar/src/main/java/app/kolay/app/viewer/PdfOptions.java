package app.kolay.app.viewer;

import io.github.makolay322.dosyalar.Label;

import android.content.res.ColorStateList;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import io.github.makolay322.dosyalar.Ctx;
import io.github.makolay322.dosyalar.Sheet;
import io.github.makolay322.dosyalar.Ui;
import java.util.function.IntConsumer;

/** Label.READER_VIEW.text() sheet of the PDF viewer; every change applies at once and is kept for the next PDF. */
final class PdfOptions {
    private PdfOptions() {}

    /** What changed: the page layout (rebuild), the page colors, or a window setting (brightness, screen, rotation, keys). */
    static final int LAYOUT = 0, COLOR = 1, WINDOW = 2;

    static void show(Ctx c, PdfPrefs.Options o, IntConsumer changed) {
        Sheet s = new Sheet(c, Label.READER_VIEW.text());
        section(c, s, Label.READER_READ.text());
        seg(c, s, new String[]{Label.READER_VERTICAL.text(), Label.READER_PAGED.text()}, o.mode, i -> { o.mode = i; changed.accept(LAYOUT); });
        gap(c, s);
        seg(c, s, new String[]{Label.READER_WIDTH.text(), Label.READER_FIT.text()}, o.fit, i -> { o.fit = i; changed.accept(LAYOUT); });
        s.toggle(Label.READER_DOUBLE.text(), o.dbl, on -> { o.dbl = on; changed.accept(LAYOUT); });
        section(c, s, Label.READER_GAP.text());
        seg(c, s, new String[]{Label.READER_NONE.text(), Label.READER_NARROW.text(), Label.READER_WIDE.text()}, o.gap, i -> { o.gap = i; changed.accept(LAYOUT); });
        section(c, s, Label.READER_COLOR.text());
        seg(c, s, new String[]{"Normal", Label.READER_SEPIA.text(), Label.READER_NIGHT.text()}, o.color, i -> { o.color = i; changed.accept(COLOR); });
        section(c, s, Label.READER_SCREEN.text());
        SeekBar bar = new SeekBar(c.a);
        bar.setMax(100);
        bar.setProgress(Math.round((o.bright < 0 ? 0.5f : o.bright) * 100));
        bar.setEnabled(o.bright >= 0);
        bar.setContentDescription(Label.READER_BRIGHT.text());
        bar.setProgressTintList(ColorStateList.valueOf(c.p.primary));
        bar.setThumbTintList(ColorStateList.valueOf(c.p.primary));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(c.p.track));
        s.toggle(Label.READER_MANUAL.text(), o.bright >= 0, on -> {
            o.bright = on ? bar.getProgress() / 100f : -1f;
            bar.setEnabled(on);
            changed.accept(WINDOW);
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) { if (user && o.bright >= 0) { o.bright = v / 100f; changed.accept(WINDOW); } }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        s.body.addView(bar, Ui.lp(-1, c.dp(Ui.H_GHOST)));
        s.toggle(Label.READER_AWAKE.text(), o.keepOn, on -> { o.keepOn = on; changed.accept(WINDOW); });
        s.toggle(Label.READER_VOLUME.text(), o.vol, on -> { o.vol = on; changed.accept(WINDOW); });
        section(c, s, Label.READER_ORIENT.text());
        seg(c, s, new String[]{Label.READER_AUTO.text(), Label.READER_PORTRAIT.text(), Label.READER_LANDSCAPE.text()}, o.orient, i -> { o.orient = i; changed.accept(WINDOW); });
        s.show();
    }

    private static void section(Ctx c, Sheet s, String title) {
        s.body.addView(Ui.label(c, title), Ui.lp(-1, -2, c.dp(4), c.dp(14), 0, c.dp(8)));
    }

    private static void gap(Ctx c, Sheet s) { s.body.addView(new android.view.View(c.a), Ui.lp(-1, c.dp(8))); }

    /** Segmented choice that redraws itself on a pick (Ui.segmented shows a fixed selection). */
    private static void seg(Ctx c, Sheet s, String[] labels, int selected, IntConsumer pick) {
        FrameLayout holder = new FrameLayout(c.a);
        fill(c, holder, labels, selected, pick);
        s.body.addView(holder, Ui.lp(-1, c.dp(Ui.H_GHOST)));
    }

    private static void fill(Ctx c, FrameLayout holder, String[] labels, int selected, IntConsumer pick) {
        holder.removeAllViews();
        holder.addView(Ui.segmented(c, labels, null, selected, i -> { fill(c, holder, labels, i, pick); pick.accept(i); }),
            new FrameLayout.LayoutParams(-1, -1));
    }
}
