package app.kolay.app.viewer;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import io.github.makolay322.dosyalar.Ctx;
import io.github.makolay322.dosyalar.Ui;

/**
 * Draggable thumb on the right edge: appears while the pages move and fades out after a moment; dragging it jumps through
 * the document and shows a "Sayfa X / N" bubble. Touches away from the visible thumb fall through to the pages.
 */
final class FastScroll extends View {
    interface Host {
        int count();
        /** Fractional index of the first visible item. */
        float position();
        void jump(int index);
        String label(int index);
    }

    private static final long HIDE_MS = 1500;
    private final Ctx c;
    private final Host host;
    private final TextView bubble;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF thumb = new RectF();
    private final Runnable hide = () -> fade(false);
    private boolean shown, dragging;
    private int lastIndex = -1;

    FastScroll(Ctx c, Host host, TextView bubble) {
        super(c.a);
        this.c = c; this.host = host; this.bubble = bubble;
        paint.setColor(c.p.primary);
        setAlpha(0f);
        bubble.setVisibility(GONE);
    }

    private int thumbH() { return c.dp(52); }

    private float range() { return getHeight() - getPaddingTop() - getPaddingBottom() - thumbH(); }

    /** The pages moved: show the thumb and restart the hide timer. */
    void awake() {
        if (host.count() < 4) return;   // a short document needs no fast scroller
        invalidate();
        if (!shown) fade(true);
        removeCallbacks(hide);
        if (!dragging) postDelayed(hide, HIDE_MS);
    }

    private void fade(boolean in) {
        shown = in;
        animate().cancel();
        if (Ui.motion()) animate().alpha(in ? 1f : 0f).setDuration(in ? Ui.D_FAST : Ui.D_SLOW).setInterpolator(Ui.EXIT).start();
        else setAlpha(in ? 1f : 0f);
    }

    @Override protected void onDraw(Canvas cv) {
        if (host.count() < 4) return;
        float f = PdfMath.thumbFraction(host.position(), host.count());
        float top = getPaddingTop() + f * Math.max(0, range());
        float w = c.dp(dragging ? 8 : 6), right = getWidth() - c.dp(6);
        thumb.set(right - w, top, right, top + thumbH());
        cv.drawRoundRect(thumb, w / 2, w / 2, paint);
    }

    @SuppressLint("ClickableViewAccessibility")   // a drag handle; page jumps are also on the page pill ("Sayfaya git")
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!shown || host.count() < 4) return false;
                if (e.getY() < thumb.top - c.dp(24) || e.getY() > thumb.bottom + c.dp(24)) return false;
                dragging = true;
                lastIndex = -1;
                getParent().requestDisallowInterceptTouchEvent(true);
                removeCallbacks(hide);
                move(e.getY());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) move(e.getY());
                return dragging;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) return false;
                dragging = false;
                bubble.setVisibility(GONE);
                invalidate();
                postDelayed(hide, HIDE_MS);
                return true;
            default: return dragging;
        }
    }

    private void move(float y) {
        float r = Math.max(1, range());
        float f = PdfMath.clamp((y - getPaddingTop() - thumbH() / 2f) / r, 0f, 1f);
        int i = PdfMath.indexAt(f, host.count());
        if (i != lastIndex) {
            if (lastIndex >= 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            lastIndex = i;
            host.jump(i);
            bubble.setText(host.label(i));
        }
        bubble.setVisibility(VISIBLE);
        float top = getPaddingTop() + f * r;
        bubble.setTranslationY(getTop() + top + thumbH() / 2f - bubble.getHeight() / 2f);
        invalidate();
    }
}
