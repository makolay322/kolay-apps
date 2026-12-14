package app.kolay.app.viewer;

import io.github.makolay322.dosyalar.Label;
import io.github.makolay322.dosyalar.Sheet;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

import android.annotation.SuppressLint;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import io.github.makolay322.dosyalar.Ctx;
import io.github.makolay322.dosyalar.Icon;
import io.github.makolay322.dosyalar.Ui;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * PDF pages, either in a zoomable vertical list or one page (or a two-page spread) at a time with sideways swipes.
 * Only pages near the screen are rendered, one at a time on a private thread (PdfRenderer is single-threaded); bitmaps
 * live in a byte-bounded LRU and are re-rendered sharper after zooming in. The screen's header and a bottom bar float over
 * the pages: a tap shows or hides them (with the system bars), scrolling hides them. The reading position is remembered
 * per file content ({@link PdfMath#fileKey}) and restored on the next open.
 * <p>Hiding the bars must not move the pages: the window keeps drawing into the display cutout ({@code SHORT_EDGES}, else
 * the system letterboxes a full-screen window below the notch) and every padding uses the bar sizes as if the bars were
 * shown ({@link #onInsets}), so nothing changes size. A real resize (rotation, split screen, a padding change) keeps the
 * same page and the same place inside it ({@link #anchor}).
 */
final class PdfPane extends FrameLayout {
    private static final int MAX_PIXELS = 12_000_000;
    private static final int HASH_BYTES = 64 << 10;

    private final Ctx c;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final PdfRenderer renderer;
    private final ParcelFileDescriptor pfd;
    private final Runnable onClose;
    private final Uri uri;
    private final String key;              // remembered-position key; null when the content could not be read
    private final int count;
    private final float[] aspect;          // height / width per page, 0 = unknown
    private final float firstAspect;
    private final LruCache<Integer, Bitmap> cache;
    private final LruCache<Integer, Bitmap> thumbs = new LruCache<Integer, Bitmap>(16 << 20) {
        @Override protected int sizeOf(Integer k, Bitmap b) { return b.getByteCount(); }
    };
    private final HashSet<Integer> queued = new HashSet<>(), queuedThumbs = new HashSet<>();
    private final PdfPrefs.Options o;
    private final Paint pagePaint = new Paint(Paint.FILTER_BITMAP_FLAG), paperPaint = new Paint();
    private final ZoomLayout zoom;
    private final FastScroll fast;
    private final LinearLayout bottom;
    private final TextView pill;
    private View top;                      // the screen's header, floating over the pages
    private ListView list;                 // scroll mode
    private Flip flip;                     // paged mode
    private FrameLayout grid;              // page thumbnails overlay, null when closed
    private GridView gridView;
    private volatile boolean closed;
    private float quality = 1f;
    private volatile int first, last;      // pages near the screen (the worker skips the others)
    private boolean dbl;                   // two-page spreads right now (option on and a landscape view)
    private boolean chrome = true, windowOn;
    private int origOrient, origBehavior = -1, origCutout;
    private int insL, insT, insR, insB;    // system bar + cutout sizes, the same whether the bars are shown or hidden
    private boolean anchored;              // a pre-draw restore of {@link #pending} is scheduled
    private float origBright;
    private PdfMath.Pos pending;           // position to restore once the pages are laid out
    private List<Toc> toc;                 // outline, read on first use

    /** One outline entry. */
    private static final class Toc { final String title; final int page, depth; Toc(String t, int p, int d) { title = t; page = p; depth = d; } }

    /** Opens on the calling (background) thread; throws for broken or password-protected files. */
    static PdfPane open(Ctx c, ParcelFileDescriptor pfd, Uri uri, Runnable onClose) throws java.io.IOException {
        String key = key(pfd);   // before the renderer: pread does not move the descriptor's offset anyway
        PdfRenderer r;
        try { r = new PdfRenderer(pfd); }
        catch (java.io.IOException | RuntimeException e) { try { pfd.close(); } catch (java.io.IOException ignored) {} throw e; }
        float a = 1.414f;
        if (r.getPageCount() > 0) {
            try (PdfRenderer.Page p = r.openPage(0)) { if (p.getWidth() > 0) a = p.getHeight() / (float) p.getWidth(); }
        }
        return new PdfPane(c, r, pfd, uri, key, a, onClose);
    }

    /** Content key from the size and the first / last 64 KB (also works for a Samba stream); null when unreadable. */
    private static String key(ParcelFileDescriptor pfd) {
        try {
            long size = pfd.getStatSize();
            if (size <= 0) return null;
            byte[] head = new byte[(int) Math.min(HASH_BYTES, size)], tail = new byte[(int) Math.min(HASH_BYTES, size)];
            int h = readFully(pfd, head, 0), t = readFully(pfd, tail, size - tail.length);
            return PdfMath.fileKey(size, head, h, tail, t);
        } catch (Exception e) { return null; }
    }

    private static int readFully(ParcelFileDescriptor pfd, byte[] b, long at) throws android.system.ErrnoException, java.io.InterruptedIOException {
        int n = 0;
        while (n < b.length) {
            int r = android.system.Os.pread(pfd.getFileDescriptor(), b, n, b.length - n, at + n);
            if (r <= 0) break;
            n += r;
        }
        return n;
    }

    int count() { return count; }

    private PdfPane(Ctx c, PdfRenderer r, ParcelFileDescriptor pfd, Uri uri, String key, float a0, Runnable onClose) {
        super(c.a);
        this.c = c; this.renderer = r; this.pfd = pfd; this.uri = uri; this.key = key; this.onClose = onClose;
        count = r.getPageCount();
        aspect = new float[count];
        firstAspect = Math.max(0.2f, Math.min(5f, a0));
        o = PdfPrefs.load(c.a);
        int budget = (int) Math.min(Runtime.getRuntime().maxMemory() / 4, 160L << 20);
        cache = new LruCache<Integer, Bitmap>(budget) {
            @Override protected int sizeOf(Integer k, Bitmap b) { return b.getByteCount(); }
            @Override protected void entryRemoved(boolean evicted, Integer k, Bitmap old, Bitmap nu) {
                if (old != nu && !showing(old)) old.recycle();
            }
        };
        paperPaint.setColor(Color.WHITE);
        applyColor();
        setBackgroundColor(c.p.bg);

        zoom = new ZoomLayout(c.a);
        zoom.onZoom = s -> {
            float q = Math.min(3f, Math.max(1f, s));
            // Sharper pages are rendered for the new scale; until each arrives the old bitmap is drawn scaled (no blank flash).
            if (Math.abs(q - quality) / quality > 0.2f) { quality = q; invalidatePages(); }
        };
        zoom.onTap = () -> setChrome(!chrome);
        addView(zoom, new FrameLayout.LayoutParams(-1, -1));

        TextView bubble = Ui.text(c, "", Ui.T_SUB, c.p.onInverse, 600);
        bubble.setPadding(c.dp(12), c.dp(7), c.dp(12), c.dp(7));
        bubble.setBackground(Ui.rounded(c, c.p.inverse, Ui.R_CHIP));
        bubble.setElevation(c.dp(4));
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        bl.setMarginEnd(c.dp(Ui.H_GHOST - 10));
        fast = new FastScroll(c, new FastScroll.Host() {
            @Override public int count() { return PdfMath.spreads(PdfPane.this.count, dbl); }
            @Override public float position() { return spreadPosition(); }
            @Override public void jump(int i) { goSpread(i, false); }
            @Override public String label(int i) { return Label.READER_PAGE.text() + (PdfMath.firstPage(i, dbl) + 1) + " / " + PdfPane.this.count; }
        }, bubble);
        fast.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);   // the page pill (Label.READER_JUMP.text()) does the same
        addView(fast, new FrameLayout.LayoutParams(c.dp(Ui.H_GHOST), -1, Gravity.END));
        addView(bubble, bl);

        bottom = new LinearLayout(c.a);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setBackgroundColor(c.p.bg);
        bottom.setPadding(c.dp(8), c.dp(6), c.dp(8), c.dp(6));
        bottom.setClickable(true);   // taps on the bar do not reach the pages
        bottom.addView(Ui.iconButton(c, Icon.Kind.GRID, Label.READER_PAGES.text(), this::openGrid));
        bottom.addView(Ui.iconButton(c, Icon.Kind.LIST, Label.READER_TOC.text(), this::openToc));
        FrameLayout mid = new FrameLayout(c.a);
        pill = ViewerScreen.pill(c, this::askPage);
        mid.addView(pill, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        mid.setOnClickListener(v -> askPage());   // the bar-high area around the pill: a 48 dp touch target
        mid.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        bottom.addView(mid, new LinearLayout.LayoutParams(0, -1, 1));
        bottom.addView(Ui.iconButton(c, Icon.Kind.SETTINGS, Label.READER_VIEW.text(), () -> PdfOptions.show(c, o, this::optionsChanged)));
        addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        bottom.addOnLayoutChangeListener((v, l, t, rr, b, ol, ot, or, ob) -> { if (b - t != ob - ot) chromePadding(); });

        insL = c.insets.left; insT = c.insets.top; insR = c.insets.right; insB = c.insets.bottom;
        setOnApplyWindowInsetsListener((v, in) -> { onInsets(in); return in; });
        setFocusableInTouchMode(true);   // volume keys reach dispatchKeyEvent
        setDefaultFocusHighlightEnabled(false);
        pending = PdfPrefs.recall(c.a, key);
        // The pages are built on the UI thread once the size is known (onSizeChanged): this constructor runs on the
        // loader thread, where no animator may start.
    }

    // ---- chrome (header + bottom bar), insets, window ----------------------------------------

    /** The screen's header: floats over the pages and hides with the bottom bar. */
    void attachTop(View header) {
        top = header;
        top.setBackgroundColor(c.p.bg);
        top.setClickable(true);
        addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        top.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (b - t != ob - ot) chromePadding(); });
        padChrome();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); requestApplyInsets(); }

    /**
     * Bar and cutout sizes <i>ignoring whether the bars are shown</i>. The insets Nav keeps ({@code c.insets}) drop to 0
     * when the bars hide (API 30+); padding by them resized the header, which moved the list's top padding and so the
     * pages, at every tap. API 29 gets stable values from {@code SYSTEM_UI_FLAG_LAYOUT_STABLE} (set in Entry).
     */
    @SuppressWarnings("deprecation")
    private void onInsets(WindowInsets in) {
        int l, t, r, b;
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets s = in.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            l = s.left; t = s.top; r = s.right; b = s.bottom;
        } else {
            l = in.getStableInsetLeft();
            t = in.getStableInsetTop();
            r = in.getStableInsetRight();
            b = in.getStableInsetBottom();
            if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
                DisplayCutout dc = in.getDisplayCutout();
                l = Math.max(l, dc.getSafeInsetLeft());
                t = Math.max(t, dc.getSafeInsetTop());
                r = Math.max(r, dc.getSafeInsetRight());
                b = Math.max(b, dc.getSafeInsetBottom());
            }
        }
        if (l == insL && t == insT && r == insR && b == insB) return;
        insL = l; insT = t; insR = r; insB = b;
        padChrome();
    }

    /** Sideways the pages stay clear of the bars / cutout; the header and the bottom bar reach under them. */
    private void padChrome() {
        if (getPaddingLeft() != insL || getPaddingRight() != insR) { anchor(); setPadding(insL, 0, insR, 0); }
        if (top != null) top.setPadding(c.dp(Ui.GUTTER), insT + c.dp(12), c.dp(Ui.GUTTER), c.dp(14));
        bottom.setPadding(c.dp(8), c.dp(6), c.dp(8), insB + c.dp(6));
        if (grid != null) grid.setPadding(0, insT, 0, insB);
    }

    private void chromePadding() {
        int t = top == null ? 0 : top.getHeight(), b = bottom.getHeight();
        int g = c.dp(PdfPrefs.GAP_DP[o.gap]);
        if (list != null && list.getPaddingTop() != t + g) anchor();   // the reading place is measured from the padding
        if (list != null) list.setPadding(g, t + g, g, b + g + c.dp(8));
        fast.setPadding(0, t + c.dp(8), 0, b + c.dp(8));
    }

    /**
     * Keeps the reading place across a layout change: remembers it now (page + fraction inside it, from the old layout)
     * and puts it back just before the next frame is drawn, once the new sizes are known, so no shifted frame shows.
     */
    private void anchor() {
        if (list == null && flip == null) return;
        if (pending == null) pending = position();
        restoreSoon();
    }

    private void restoreSoon() {
        if (anchored || !isAttachedToWindow()) { if (!anchored) post(this::restorePending); return; }
        anchored = true;
        ViewTreeObserver vto = getViewTreeObserver();
        vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (getViewTreeObserver().isAlive()) getViewTreeObserver().removeOnPreDrawListener(this);
                anchored = false;
                if (pending == null) return true;
                restorePending();
                return false;   // skip this frame: the next one is laid out at the restored place
            }
        });
        invalidate();
    }

    void setChrome(boolean show) {
        if (show == chrome || grid != null) return;
        chrome = show;
        immersive(!show);
        slide(top, show, -1);
        slide(bottom, show, 1);
    }

    private static void slide(View v, boolean show, int dir) {
        if (v == null) return;
        v.animate().cancel();
        float hidden = dir * (float) Math.max(v.getHeight(), 1);
        if (show) v.setVisibility(VISIBLE);
        if (!Ui.motion()) { v.setTranslationY(show ? 0 : hidden); v.setAlpha(show ? 1 : 0); if (!show) v.setVisibility(INVISIBLE); return; }
        v.animate().translationY(show ? 0 : hidden).alpha(show ? 1f : 0f).setDuration(show ? Ui.D_MED : Ui.D_FAST)
            .setInterpolator(show ? Ui.EMPH : Ui.EXIT).withEndAction(() -> { if (!show) v.setVisibility(INVISIBLE); }).start();
    }

    /** Brightness, keep-screen-on, orientation lock and the bars for this viewer; {@link #releaseWindow} restores them. */
    void applyWindow() {
        if (closed) return;
        Window w = c.a.getWindow();
        if (!windowOn) {
            origOrient = c.a.getRequestedOrientation();
            origBright = w.getAttributes().screenBrightness;
            if (Build.VERSION.SDK_INT >= 28) origCutout = w.getAttributes().layoutInDisplayCutoutMode;
            windowOn = true;
        }
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.screenBrightness = o.bright >= 0 ? Math.max(0.02f, o.bright) : origBright;
        // With the default mode a window without visible bars is moved out of the cutout area: the pane would shrink and
        // shift by the notch height each time the bars hide. Short edges: the same window size with or without bars.
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        w.setAttributes(lp);
        if (o.keepOn) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        int want = o.orient == PdfPrefs.ORIENT_PORTRAIT ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            : o.orient == PdfPrefs.ORIENT_LANDSCAPE ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : origOrient;
        if (c.a.getRequestedOrientation() != want) c.a.setRequestedOrientation(want);
        immersive(!chrome);
        requestFocus();
    }

    /** Leaving the viewer (or covering it with another page): everything back as it was. */
    void releaseWindow() {
        if (!windowOn) return;
        windowOn = false;
        Window w = c.a.getWindow();
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.screenBrightness = origBright;
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = origCutout;
        w.setAttributes(lp);
        w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (c.a.getRequestedOrientation() != origOrient) c.a.setRequestedOrientation(origOrient);
        immersive(false);
    }

    /** System bars hidden (a swipe shows them for a moment) or back as before. */
    @SuppressLint("WrongConstant")   // origBehavior is a value read back from getSystemBarsBehavior()
    private void immersive(boolean on) {
        Window w = c.a.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ic = w.getInsetsController();
            if (ic == null) return;
            if (on) {
                if (origBehavior < 0) origBehavior = ic.getSystemBarsBehavior();
                ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                ic.hide(WindowInsets.Type.systemBars());
            } else {
                ic.show(WindowInsets.Type.systemBars());
                if (origBehavior >= 0) ic.setSystemBarsBehavior(origBehavior);
            }
        } else {
            View d = w.getDecorView();
            int f = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN;
            d.setSystemUiVisibility(on ? d.getSystemUiVisibility() | f : d.getSystemUiVisibility() & ~f);
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (o.vol && grid == null && (k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_UP)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) turn(k == KeyEvent.KEYCODE_VOLUME_DOWN ? 1 : -1);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** Back closes the thumbnails first. */
    boolean onBack() { if (grid != null) { closeGrid(); return true; } return false; }

    // ---- options ------------------------------------------------------------------------------

    private void optionsChanged(int what) {
        PdfPrefs.save(c.a, o);
        if (what == PdfOptions.LAYOUT) {
            pending = position();
            build();
        } else if (what == PdfOptions.COLOR) {
            applyColor();
            invalidatePages();
            if (gridView != null) gridView.invalidateViews();
        } else applyWindow();
    }

    private void applyColor() {
        ColorMatrix m = null;
        if (o.color == PdfPrefs.COLOR_NIGHT) {   // inverted, a little softer than pure black / white
            m = new ColorMatrix(new float[]{-0.86f, 0, 0, 0, 235, 0, -0.86f, 0, 0, 235, 0, 0, -0.86f, 0, 235, 0, 0, 0, 1, 0});
        } else if (o.color == PdfPrefs.COLOR_SEPIA) {   // warm paper: white turns cream, black stays black
            m = new ColorMatrix(new float[]{1, 0, 0, 0, 0, 0, 0.95f, 0, 0, 0, 0, 0, 0.82f, 0, 0, 0, 0, 0, 1, 0});
        }
        ColorFilter f = m == null ? null : new ColorMatrixColorFilter(m);
        pagePaint.setColorFilter(f);
        paperPaint.setColorFilter(f);
    }

    // ---- layout: scroll list or paged view ------------------------------------------------------

    /** (Re)creates the page view for the current options, then goes to {@link #pending} if set. */
    private void build() {
        zoom.removeAllViews();
        zoom.reset();
        quality = 1f;   // cached bitmaps stay: pages too small for the new layout are re-rendered on draw
        list = null; flip = null;
        dbl = o.dbl && getWidth() > getHeight() && getWidth() > 0;
        if (o.mode == PdfPrefs.MODE_PAGED) {
            flip = new Flip();
            zoom.addView(flip, new FrameLayout.LayoutParams(-1, -1));
        } else {
            list = new ListView(c.a);
            list.setDivider(new android.graphics.drawable.ColorDrawable(0));
            list.setDividerHeight(c.dp(PdfPrefs.GAP_DP[o.gap]));
            list.setClipToPadding(false);
            list.setVerticalScrollBarEnabled(false);   // the fast scroller replaces it
            list.setSelector(new android.graphics.drawable.ColorDrawable(0));
            list.setAdapter(new BaseAdapter() {
                @Override public int getCount() { return PdfMath.spreads(count, dbl); }
                @Override public Object getItem(int i) { return i; }
                @Override public long getItemId(int i) { return i; }
                @Override public View getView(int i, View v, ViewGroup parent) {
                    SpreadView sv = v instanceof SpreadView ? (SpreadView) v : new SpreadView();
                    sv.bind(i);
                    return sv;
                }
            });
            list.setOnScrollListener(new AbsListView.OnScrollListener() {
                @Override public void onScrollStateChanged(AbsListView v, int s) { if (s == SCROLL_STATE_TOUCH_SCROLL) setChrome(false); }
                @Override public void onScroll(AbsListView v, int f, int n, int total) {
                    first = PdfMath.firstPage(f, dbl);
                    last = PdfMath.firstPage(f + Math.max(n, 1), dbl);
                    moved();
                }
            });
            zoom.addView(list, new FrameLayout.LayoutParams(-1, -1));
            chromePadding();
        }
        moved();
        if (getWidth() > 0) restoreSoon();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        boolean nd = o.dbl && w > h;
        if (nd != dbl || ow == 0) {
            if (pending == null && ow != 0) pending = position();
            post(this::build);
        } else {   // rotation / split screen: the rows change height, so keep the page and the place inside it
            anchor();
            if (list != null) list.requestLayout();
            invalidatePages();
        }
    }

    private void restorePending() {
        PdfMath.Pos p = pending;
        if (p == null || closed) return;
        pending = null;
        int s = PdfMath.spreadOf(Math.min(p.page, count - 1), dbl);
        if (list != null) {
            int w = paneW() - 2 * c.dp(PdfPrefs.GAP_DP[o.gap]);   // the new list may not be laid out yet
            float h = spreadLayout(s, w, viewportH())[3 * PdfMath.pagesIn(s, count, dbl)];
            list.setSelectionFromTop(s, -Math.round(p.frac * h));
        } else if (flip != null) flip.go(s, p.frac);
        if (p.zoom > 1.01f) zoom.post(() -> zoom.setScale(p.zoom));
    }

    /** Where reading is now (for remembering it and for keeping the place across a layout change). */
    private PdfMath.Pos position() {
        int s = 0; float frac = 0;
        if (list != null && list.getChildCount() > 0) {
            View ch = list.getChildAt(0);
            s = list.getFirstVisiblePosition();
            if (ch.getHeight() > 0) frac = (list.getPaddingTop() - ch.getTop()) / (float) ch.getHeight();
        } else if (flip != null) { s = flip.cur; frac = flip.panFraction(); }
        return new PdfMath.Pos(PdfMath.firstPage(s, dbl), frac, zoom.scale(), System.currentTimeMillis());
    }

    void savePosition() { if (!closed && count > 0 && getWidth() > 0) PdfPrefs.remember(c.a, key, position()); }

    /** Width of the pages' area (inside the sideways bar / cutout padding). */
    private int paneW() { return getWidth() - getPaddingLeft() - getPaddingRight(); }

    /** Height a page fits into (Label.READER_FIT.text()): the whole pane, since the bars hide while reading; the same for every row. */
    private int viewportH() { return Math.max(1, getHeight() - 2 * c.dp(PdfPrefs.GAP_DP[o.gap])); }

    private float[] spreadLayout(int s, float w, float h) {
        int k = PdfMath.pagesIn(s, count, dbl), f = PdfMath.firstPage(s, dbl);
        float[] a = new float[Math.max(k, 1)];
        for (int i = 0; i < k; i++) a[i] = aspect[f + i] > 0 ? aspect[f + i] : firstAspect;
        return PdfMath.layout(a, k, w, h, c.dp(PdfPrefs.GAP_DP[o.gap] == 0 ? 2 : PdfPrefs.GAP_DP[o.gap]), o.fit == PdfPrefs.FIT_PAGE, dbl);
    }

    /** Fractional index of the first visible spread (fast scroller). */
    private float spreadPosition() {
        if (list != null) {
            View ch = list.getChildAt(0);
            if (ch == null) return 0;
            float part = ch.getHeight() > 0 ? (list.getPaddingTop() - ch.getTop()) / (float) ch.getHeight() : 0;
            return list.getFirstVisiblePosition() + PdfMath.clamp(part, 0, 1);
        }
        return flip != null ? flip.cur : 0;
    }

    private int currentSpread() {
        if (flip != null) return flip.cur;
        if (list == null) return 0;
        int p = list.getFirstVisiblePosition();
        View ch = list.getChildAt(0);
        if (ch != null && ch.getBottom() < list.getPaddingTop() + viewportH() / 3 && p + 1 < PdfMath.spreads(count, dbl)) p++;
        return p;
    }

    /** The pages moved: page pill and fast scroller follow. */
    private void moved() {
        if (list == null && flip == null) return;
        int s = currentSpread(), f = PdfMath.firstPage(s, dbl), k = PdfMath.pagesIn(s, count, dbl);
        String label = (k > 1 ? (f + 1) + "–" + (f + 2) : String.valueOf(Math.min(count, f + 1))) + " / " + count;
        // Only on a change: setText on a wrap-content TextView requests a layout of the whole screen, once per scroll frame.
        if (!label.contentEquals(pill.getText())) { pill.setText(label); pill.setContentDescription(Label.READER_PAGE.text() + label + ", " + Label.READER_JUMP.text()); }
        fast.awake();
    }

    private void goSpread(int s, boolean smooth) {
        int n = PdfMath.spreads(count, dbl);
        if (n == 0) return;
        s = Math.max(0, Math.min(n - 1, s));
        if (list != null) { if (smooth && Ui.motion()) list.smoothScrollToPositionFromTop(s, 0, Ui.D_SLOW); else list.setSelectionFromTop(s, 0); }
        else if (flip != null) flip.go(s, 0);
    }

    private void goPage(int page) { goSpread(PdfMath.spreadOf(page, dbl), false); }

    /** Volume keys: next / previous page (spread). */
    private void turn(int d) {
        if (flip != null) flip.animateTo(d);
        else goSpread(currentSpread() + d, true);
    }

    void askPageFromMenu() { askPage(); }

    private void askPage() { ViewerScreen.askNumber(c, Label.READER_JUMP.text(), count, n -> goPage(n - 1)); }

    // ---- rendering ---------------------------------------------------------------------------

    private boolean showing(Bitmap b) {
        if (list != null) for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            if (v instanceof SpreadView && ((SpreadView) v).holds(b)) return true;
        }
        return flip != null && flip.holds(b);
    }

    private void invalidatePages() {
        if (list != null) for (int i = 0; i < list.getChildCount(); i++) list.getChildAt(i).invalidate();
        if (flip != null) flip.invalidate();
    }

    private void relayoutPages() {
        if (list != null) for (int i = 0; i < list.getChildCount(); i++) list.getChildAt(i).requestLayout();
        if (flip != null) flip.invalidate();
    }

    /** The cached bitmap of {@code page} (sharp enough for {@code width} px or not); asks for a fresh one when needed. */
    private Bitmap bitmap(int page, int width) {
        Bitmap b = cache.get(page);
        if (b == null || b.isRecycled()
            || b.getWidth() < PdfMath.renderSize(width, quality, aspect[page] > 0 ? aspect[page] : firstAspect, pixelCap())[0] * 0.75f) request(page, width);
        return b != null && !b.isRecycled() ? b : null;
    }

    /**
     * Pixel cap of one page bitmap: three spreads' pages fit the cache together. A fit-to-width page in landscape is
     * ~2400 px wide (~32 MB); two of them at a page boundary overflowed a 64 MB cache, each render evicted the other
     * visible page, which then drew blank and re-rendered: an endless flicker while the boundary was on screen.
     */
    private long pixelCap() { return PdfMath.pixelCap(cache.maxSize(), 3 * (dbl ? 2 : 1), MAX_PIXELS); }

    private void request(int page, int width) {
        if (closed || width <= 0 || !queued.add(page)) return;
        final float q = quality;
        final long cap = pixelCap();
        worker.execute(() -> {
            Bitmap bmp = null;
            float a = 0;
            try {
                if (closed || page < first - 2 || page > last + 2) return;
                try (PdfRenderer.Page p = renderer.openPage(page)) {
                    a = p.getWidth() > 0 ? p.getHeight() / (float) p.getWidth() : firstAspect;
                    int[] sz = PdfMath.renderSize(width, q, a, cap);
                    int w = sz[0], h = sz[1];
                    if (w <= 0 || h <= 0) return;
                    bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(Color.WHITE);
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }
            } catch (RuntimeException | OutOfMemoryError e) {
                bmp = null;   // a damaged page stays blank; the others still render
            } finally {
                Bitmap done = bmp; float fa = a;
                c.ui.post(() -> {
                    queued.remove(page);
                    if (closed) { if (done != null) done.recycle(); return; }
                    if (fa > 0 && aspect[page] != fa) {   // re-lay out only when the row height really changes
                        float was = aspect[page] > 0 ? aspect[page] : firstAspect;
                        aspect[page] = fa;
                        if (Math.abs(fa - was) > 0.001f) relayoutPages();
                    }
                    if (done != null) { if (q == quality) cache.put(page, done); else done.recycle(); }
                    invalidatePages();
                });
            }
        });
    }

    /** Paper + bitmap of the pages of spread {@code s}, laid out by {@code lay}, at vertical offset {@code y}. */
    private void drawSpread(Canvas cv, int s, float[] lay, float x0, float y, RectF dst, Bitmap[] used) {
        int k = PdfMath.pagesIn(s, count, dbl), f = PdfMath.firstPage(s, dbl);
        for (int i = 0; i < k; i++) {
            float x = x0 + lay[3 * i], w = lay[3 * i + 1], h = lay[3 * i + 2];
            float top = y + (lay[3 * k] - h) / 2f;
            dst.set(x, top, x + w, top + h);
            cv.drawRect(dst, paperPaint);
            Bitmap b = bitmap(f + i, Math.round(w));
            if (used != null && i < used.length) used[i] = b;
            if (b != null) cv.drawBitmap(b, null, dst, pagePaint);
        }
    }

    void close() {
        if (closed) return;   // idempotent: a second call would hit the shut-down worker
        savePosition();
        releaseWindow();
        closed = true;
        worker.execute(() -> {
            try { renderer.close(); } catch (RuntimeException ignored) {}
            try { pfd.close(); } catch (java.io.IOException ignored) {}
            if (onClose != null) onClose.run();
        });
        worker.shutdown();
        cache.evictAll();
        thumbs.evictAll();
    }

    /** One list row: a page, or two side by side in double-page mode. */
    private final class SpreadView extends View {
        int spread = -1;
        final Bitmap[] used = new Bitmap[2];
        private final RectF dst = new RectF();

        SpreadView() { super(c.a); }

        void bind(int s) {
            if (s == spread) return;
            spread = s; used[0] = used[1] = null;
            int f = PdfMath.firstPage(s, dbl);
            setContentDescription(PdfMath.pagesIn(s, count, dbl) > 1 ? Label.READER_PAGE.text() + (f + 1) + "–" + (f + 2) : Label.READER_PAGE.text() + (f + 1));
            requestLayout(); invalidate();
        }

        boolean holds(Bitmap b) { return used[0] == b || used[1] == b; }

        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws);
            float[] lay = spreadLayout(spread, w, viewportH());
            setMeasuredDimension(w, Math.max(1, Math.round(lay[lay.length - 1])));
        }

        @Override protected void onDraw(Canvas cv) {
            float[] lay = spreadLayout(spread, getWidth(), viewportH());
            used[0] = used[1] = null;
            drawSpread(cv, spread, lay, 0, 0, dst, used);
        }
    }

    /**
     * Paged mode: one spread fills the view; a sideways swipe (or a volume key) turns to the next or previous one, the
     * neighbour sliding in with the finger. A spread taller than the view (fit to width) pans vertically.
     */
    private final class Flip extends View {
        int cur;
        private float dx, panY, downX, downY, startPan;
        private int axis;   // 0 undecided, 1 sideways, 2 vertical
        private int drawnW, drawnH;   // the size panY belongs to (the last frame), for the fraction across a resize
        private final int slop = ViewConfiguration.get(c.a).getScaledTouchSlop();
        private VelocityTracker vt;
        private android.animation.ValueAnimator anim;
        private final RectF dst = new RectF();
        private final Bitmap[] used = new Bitmap[6];
        private final Bitmap[] one = new Bitmap[2];

        Flip() { super(c.a); setContentDescription(Label.READER_PAGE.text() + 1); }

        /** The flip fills the pane; its size is known even before the flip's own first layout. */
        private int W() { return paneW(); }
        private int H() { return PdfPane.this.getHeight(); }

        boolean holds(Bitmap b) { for (Bitmap x : used) if (x == b) return true; return false; }

        int spreads() { return PdfMath.spreads(count, dbl); }

        float spreadH(int s) { return spreadLayout(s, W(), H())[3 * PdfMath.pagesIn(s, count, dbl)]; }

        float maxPan() { return Math.max(0, spreadH(cur) - H()); }

        float panFraction() {
            float h = drawnW > 0 ? spreadLayout(cur, drawnW, drawnH)[3 * PdfMath.pagesIn(cur, count, dbl)] : spreadH(cur);
            return h > 0 ? panY / h : 0;
        }

        void go(int s, float frac) {
            if (anim != null) anim.cancel();
            cur = Math.max(0, Math.min(spreads() - 1, s));
            dx = 0;
            panY = PdfMath.clamp(frac * spreadH(cur), 0, maxPan());
            window();
            int f = PdfMath.firstPage(cur, dbl);
            setContentDescription(PdfMath.pagesIn(cur, count, dbl) > 1 ? Label.READER_PAGE.text() + (f + 1) + "–" + (f + 2) : Label.READER_PAGE.text() + (f + 1));
            invalidate();
            moved();
        }

        /** The pages near the screen: this spread and both neighbours (prefetched). */
        private void window() {
            first = PdfMath.firstPage(Math.max(0, cur - 1), dbl);
            last = PdfMath.firstPage(cur + 2, dbl);
        }

        /** Slides to the next ({@code d} = 1) or previous spread, or back into place ({@code d} = 0). */
        void animateTo(int d) {
            if (d > 0 && cur + 1 >= spreads() || d < 0 && cur == 0) d = 0;
            float target = -d * (float) W();
            final int step = d;
            if (anim != null) anim.cancel();
            if (!Ui.motion()) { dx = 0; if (step != 0) go(cur + step, 0); else invalidate(); return; }
            anim = android.animation.ValueAnimator.ofFloat(dx, target);
            anim.setDuration(Ui.D_MED);
            anim.setInterpolator(Ui.EMPH);
            anim.addUpdateListener(a -> { dx = (float) a.getAnimatedValue(); invalidate(); });
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                boolean cancelled;
                @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    anim = null;
                    if (cancelled) return;
                    dx = 0;
                    if (step != 0) { go(cur + step, step < 0 ? 1 : 0); setChrome(false); } else invalidate();
                }
            });
            anim.start();
        }

        @Override protected void onDraw(Canvas cv) {
            int w = W(), h = H();
            if (w <= 0) return;
            drawnW = w; drawnH = h;
            for (int i = 0; i < used.length; i++) used[i] = null;
            draw(cv, cur, dx, panY, 0);
            if (dx < 0 && cur + 1 < spreads()) draw(cv, cur + 1, dx + w, 0, 2);
            if (dx > 0 && cur > 0) draw(cv, cur - 1, dx - w, Math.max(0, spreadH(cur - 1) - h), 4);
            if (dx == 0) {   // prefetch the neighbours so a turn shows a finished page
                if (cur + 1 < spreads()) prefetch(cur + 1);
                if (cur > 0) prefetch(cur - 1);
            }
        }

        private void draw(Canvas cv, int s, float x, float pan, int slot) {
            float[] lay = spreadLayout(s, W(), H());
            float sh = lay[lay.length - 1];
            float y = sh < H() ? (H() - sh) / 2f : -pan;
            one[0] = one[1] = null;
            drawSpread(cv, s, lay, x, y, dst, one);
            used[slot] = one[0]; used[slot + 1] = one[1];
        }

        private void prefetch(int s) {
            float[] lay = spreadLayout(s, W(), H());
            int k = PdfMath.pagesIn(s, count, dbl), f = PdfMath.firstPage(s, dbl);
            for (int i = 0; i < k; i++) bitmap(f + i, Math.round(lay[3 * i + 1]));
        }

        @SuppressLint("ClickableViewAccessibility")   // swipes; the page pill and volume keys offer the same
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (vt == null) vt = VelocityTracker.obtain();
            vt.addMovement(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (anim != null) anim.cancel();
                    downX = e.getX() - dx; downY = e.getY(); startPan = panY; axis = dx != 0 ? 1 : 0;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float mx = e.getX() - downX, my = e.getY() - downY;
                    if (axis == 0 && (Math.abs(mx) > slop || Math.abs(my) > slop)) axis = Math.abs(mx) > Math.abs(my) ? 1 : 2;
                    if (axis == 1) {
                        boolean edge = mx > 0 && cur == 0 || mx < 0 && cur + 1 >= spreads();
                        dx = edge ? mx * 0.3f : mx;
                        invalidate();
                    } else if (axis == 2 && maxPan() > 0) {
                        panY = PdfMath.clamp(startPan - my, 0, maxPan());
                        invalidate();
                        moved();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    vt.computeCurrentVelocity(1000);
                    float vx = vt.getXVelocity();
                    vt.recycle(); vt = null;
                    if (axis == 1) {
                        int fling = ViewConfiguration.get(c.a).getScaledMinimumFlingVelocity() * 4;
                        int d = dx < -W() / 4f || vx < -fling && dx < 0 ? 1 : dx > W() / 4f || vx > fling && dx > 0 ? -1 : 0;
                        animateTo(e.getActionMasked() == MotionEvent.ACTION_CANCEL ? 0 : d);
                    } else if (dx != 0) animateTo(0);
                    axis = 0;
                    return true;
                }
                default: return true;
            }
        }
    }

    // ---- thumbnails ----------------------------------------------------------------------------

    private void openGrid() {
        if (grid != null) return;
        grid = new FrameLayout(c.a);
        grid.setBackgroundColor(c.p.bg);
        grid.setClickable(true);
        LinearLayout col = new LinearLayout(c.a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(c.a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(c.dp(Ui.GUTTER), c.dp(12), c.dp(Ui.GUTTER), c.dp(8));
        head.addView(Ui.iconButton(c, Icon.Kind.BACK, Label.READER_CLOSE.text(), this::closeGrid));
        TextView t = Ui.text(c, Label.READER_PAGES.text() + " · " + count, Ui.T_HEAD, c.p.ink, 700);
        head.addView(t, Ui.lp(0, -2, c.dp(14), 0, 0, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        col.addView(head);
        gridView = new GridView(c.a);
        gridView.setColumnWidth(c.dp(104));
        gridView.setNumColumns(GridView.AUTO_FIT);
        gridView.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gridView.setHorizontalSpacing(c.dp(10));
        gridView.setVerticalSpacing(c.dp(14));
        gridView.setPadding(c.dp(Ui.GUTTER), c.dp(4), c.dp(Ui.GUTTER), c.dp(24));
        gridView.setClipToPadding(false);
        gridView.setSelector(new android.graphics.drawable.ColorDrawable(0));
        int current = PdfMath.firstPage(currentSpread(), dbl);
        gridView.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return count; }
            @Override public Object getItem(int i) { return i; }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup parent) {
                Cell cell = v instanceof Cell ? (Cell) v : new Cell();
                cell.bind(i, i == current);
                return cell;
            }
        });
        gridView.setOnItemClickListener((p, v, i, id) -> { closeGrid(); goPage(i); });
        col.addView(gridView, new LinearLayout.LayoutParams(-1, 0, 1));
        grid.addView(col, new FrameLayout.LayoutParams(-1, -1));
        grid.setPadding(0, insT, 0, insB);
        addView(grid, new FrameLayout.LayoutParams(-1, -1));
        gridView.setSelection(current);
        if (!chrome) immersive(false);
        if (Ui.motion()) { grid.setAlpha(0f); grid.animate().alpha(1f).setDuration(Ui.D_MED).setInterpolator(Ui.EMPH).start(); }
    }

    private void closeGrid() {
        if (grid == null) return;
        removeView(grid);
        grid = null; gridView = null;
        thumbs.evictAll();
        if (!chrome) immersive(true);
        requestFocus();
    }

    private void requestThumb(int page, int width) {
        if (closed || width <= 0 || !queuedThumbs.add(page)) return;
        worker.execute(() -> {
            Bitmap bmp = null;
            try {
                GridView g = gridView;
                if (closed || g == null) return;
                int fv = g.getFirstVisiblePosition();   // scrolled past while queued: skip
                if (page < fv - 6 || page > fv + g.getChildCount() + 6) return;
                try (PdfRenderer.Page p = renderer.openPage(page)) {
                    float a = p.getWidth() > 0 ? p.getHeight() / (float) p.getWidth() : firstAspect;
                    int w = width, h = Math.max(1, Math.round(w * Math.min(a, 3f)));
                    bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(Color.WHITE);
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    if (aspect[page] == 0) { float fa = a; c.ui.post(() -> aspect[page] = fa); }
                }
            } catch (RuntimeException | OutOfMemoryError e) {
                bmp = null;
            } finally {
                Bitmap done = bmp;
                c.ui.post(() -> {
                    queuedThumbs.remove(page);
                    if (closed || gridView == null) { if (done != null) done.recycle(); return; }
                    if (done != null) thumbs.put(page, done);
                    for (int i = 0; i < gridView.getChildCount(); i++) gridView.getChildAt(i).invalidate();
                });
            }
        });
    }

    /** One thumbnail: the page (current one outlined) with its number below. */
    private final class Cell extends View {
        int page;
        boolean current;
        private final RectF dst = new RectF();
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG), num = new Paint(Paint.ANTI_ALIAS_FLAG);

        Cell() {
            super(c.a);
            ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(c.dp(2)); ring.setColor(c.p.primary);
            num.setTextAlign(Paint.Align.CENTER); num.setTextSize(c.dp(Ui.T_CAP)); num.setColor(c.p.muted);
        }

        void bind(int p, boolean cur) { page = p; current = cur; setContentDescription(Label.READER_PAGE.text() + (p + 1)); requestLayout(); invalidate(); }

        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws);
            setMeasuredDimension(w, Math.round(w * 1.414f) + c.dp(22));
        }

        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), boxH = getHeight() - c.dp(22);
            float a = aspect[page] > 0 ? aspect[page] : firstAspect;
            float pw = w, ph = pw * a;
            if (ph > boxH) { ph = boxH; pw = ph / a; }
            float x = (w - pw) / 2f, y = (boxH - ph) / 2f;
            dst.set(x, y, x + pw, y + ph);
            cv.drawRect(dst, paperPaint);
            Bitmap b = thumbs.get(page);
            if (b == null || b.isRecycled()) requestThumb(page, Math.round(pw));
            else cv.drawBitmap(b, null, dst, pagePaint);
            if (current) cv.drawRect(dst, ring);
            num.setColor(current ? c.p.primary : c.p.muted);
            cv.drawText(String.valueOf(page + 1), w / 2f, getHeight() - c.dp(6), num);
        }
    }

    private String lastQuery = "";

    void search() {
        Sheet.input(c, Label.SEARCH.text(), Label.SEARCH.text(), lastQuery, android.text.InputType.TYPE_CLASS_TEXT,
            Label.SEARCH.text(), query -> {
                if (query.isEmpty()) return Label.SEARCH.text();
                lastQuery = query;
                Sheet sheet = new Sheet(c, query);
                TextView status = sheet.text(Label.SEARCHING.text());
                TextView stop = sheet.row(Label.STOP.text(), Icon.Kind.BACK, false, () -> {});
                AtomicBoolean cancelled = new AtomicBoolean();
                sheet.d.setOnDismissListener(dialog -> cancelled.set(true));
                sheet.show();
                if (sheet.d.isShowing()) c.io.execute(() -> {
                    int[] found = {0};
                    try {
                        withDocument(document -> new PdfSearch(query, () -> closed || cancelled.get(), page -> {
                            if (++found[0] <= 200) c.ui.post(() -> {
                                if (!closed && !cancelled.get())
                                    sheet.row(Label.READER_PAGE.text() + (page + 1), null, false, () -> goPage(page));
                            });
                        }).scan(document));
                        c.ui.post(() -> {
                            if (closed || cancelled.get()) return;
                            status.setText(found[0] == 0 ? Label.NO_RESULTS.text() : found[0] + Label.RESULTS.text()
                                + (found[0] > 200 ? " " + Label.PREVIEW_LIMIT_REACHED.text() : ""));
                            stop.setText(Label.READER_CLOSE.text());
                        });
                    } catch (Exception | OutOfMemoryError | StackOverflowError e) {
                        c.ui.post(() -> {
                            if (!closed && !cancelled.get()) {
                                status.setText(Label.CANNOT_READ_DOCUMENT.text());
                                stop.setText(Label.READER_CLOSE.text());
                            }
                        });
                    }
                });
                return null;
            });
    }

    // ---- outline ------------------------------------------------------------------

    private void openToc() {
        if (toc != null) { showToc(); return; }
        Ui.toast(c, Label.READER_READ_TOC.text());
        c.io.execute(() -> {
            List<Toc> out = readToc();
            c.ui.post(() -> { if (closed) return; toc = out; showToc(); });
        });
    }

    private void showToc() {
        if (toc.isEmpty()) { Ui.toast(c, Label.READER_NO_TOC.text()); return; }
        Sheet s = new Sheet(c, Label.READER_TOC.text());
        for (Toc t : toc) {
            TextView row = s.row(t.title, null, false, () -> goPage(t.page));
            row.setPaddingRelative(c.dp(12 + 16 * Math.min(t.depth, 4)), 0, c.dp(12), 0);
            row.setSingleLine(true);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.setTextSize(t.depth == 0 ? 16 : 15);
        }
        s.show();
    }

    /** Background: the document's bookmarks through PdfBox (a second, independent read of the file); empty when none. */
    private List<Toc> readToc() {
        List<Toc> out = new ArrayList<>();
        try {
            withDocument(d -> {
                com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline ol = d.getDocumentCatalog().getDocumentOutline();
                if (ol != null) walk(d, ol.children(), 0, out);
            });
        } catch (Exception | OutOfMemoryError | StackOverflowError ignored) { }
        return out;
    }

    private interface Read { void accept(PDDocument document) throws IOException; }

    private void withDocument(Read read) throws IOException {
        ParcelFileDescriptor p = null;
        try {
            if (!com.tom_roush.pdfbox.android.PDFBoxResourceLoader.isReady()) com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(c.a.getApplicationContext());
            java.io.File f;
            if ("file".equals(uri.getScheme())) f = new java.io.File(uri.getPath());
            else { p = Src.pfd(c.a, uri); f = new java.io.File("/proc/self/fd/" + p.getFd()); }
            java.io.File tmp = new java.io.File(c.a.getCacheDir(), "viewer");
            if (!tmp.isDirectory() && !tmp.mkdirs()) throw new IOException("cache");
            try (com.tom_roush.pdfbox.pdmodel.PDDocument d = com.tom_roush.pdfbox.pdmodel.PDDocument.load(f,
                    com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly().setTempDir(tmp))) {
                read.accept(d);
            }
        } finally {
            if (p != null) p.close();
        }
    }

    private void walk(com.tom_roush.pdfbox.pdmodel.PDDocument d,
                      Iterable<com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem> items, int depth, List<Toc> out) {
        for (com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem it : items) {
            if (out.size() >= 500 || closed) return;
            int page = -1;
            try {
                com.tom_roush.pdfbox.pdmodel.PDPage pg = it.findDestinationPage(d);
                if (pg != null) page = d.getPages().indexOf(pg);
            } catch (java.io.IOException | RuntimeException ignored) { }
            String title = it.getTitle() == null ? "" : it.getTitle().trim();
            if (page >= 0 && page < count && !title.isEmpty()) out.add(new Toc(title, page, depth));
            if (depth < 4 && it.hasChildren()) walk(d, it.children(), depth + 1, out);
        }
    }
}
