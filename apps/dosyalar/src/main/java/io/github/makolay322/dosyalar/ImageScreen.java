package io.github.makolay322.dosyalar;

import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import android.net.Uri;
import java.io.IOException;
import java.io.InputStream;
import android.graphics.BitmapFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Built-in picture viewer (platform {@link ImageDecoder}: JPEG/PNG/WebP/HEIF/GIF, animated GIF/WebP play, EXIF rotation applied).
 * Local, SAF and SMB pictures are decoded from their content URIs without a temporary file.
 * Pinch / double tap zooms, drag pans; at normal size a sideways swipe goes to the previous / next picture of the same folder.
 * Tap shows / hides the top bar. A picture the phone cannot decode ends in an error page with "Birlikte aç".
 */
final class ImageScreen extends Screen {
    private static final int MAX_SIDE = 4096;                  // larger bitmaps are refused by the hardware canvas
    private static final long MAX_PIXELS = 16_000_000L;
    private static final long MAX_REMOTE = 200L << 20;          // a bigger "picture" on the network is opened with another app
    private static final float MAX_ZOOM = 5f;

    private final FileSource src;
    private final List<FileItem> items;
    private final boolean remote;
    private int index, rotation;
    private volatile int generation;
    private volatile boolean closed;
    private boolean barsOn = true;

    private FrameLayout page, top, errorLayer;
    private ImageView img;
    private TextView title, counter;
    private View spinner;

    // zoom state: base = fit-to-screen matrix, scale is relative to it
    private final Matrix base = new Matrix(), m = new Matrix();
    private float scale = 1f;
    private int dw, dh;

    /** {@code siblings}: the folder's entries in display order (non-pictures are skipped); {@code it} is the one tapped. */
    ImageScreen(FileSource src, FileItem it, List<FileItem> siblings) {
        this.src = src;
        remote = src != LocalSource.INSTANCE;
        items = new ArrayList<>();
        if (siblings != null) for (FileItem f : siblings) {
            if (!f.dir && canShow(f.name) && FileSource.parent(f.path).equals(FileSource.parent(it.path))) items.add(f);
        }
        index = -1;
        for (int i = 0; i < items.size(); i++) if (items.get(i).path.equals(it.path)) { index = i; break; }
        if (index < 0) { items.clear(); items.add(it); index = 0; }
    }

    /** Picture types the platform decoder reads (by extension / MIME). */
    static boolean canShow(String name) {
        String m = Files.mime(name);
        if (!m.startsWith("image/")) return false;
        String e = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return !e.equals("svg") && !e.equals("tif") && !e.equals("tiff") && !e.equals("psd") && !e.equals("ico");
    }

    @Override public View create() {
        page = new FrameLayout(c.a);
        page.setBackgroundColor(c.p.video);
        img = new ImageView(c.a);
        img.setScaleType(ImageView.ScaleType.MATRIX);
        img.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol || b - t != ob - ot) fit(); });
        page.addView(img, new FrameLayout.LayoutParams(-1, -1));

        Gestures g = new Gestures();
        ScaleGestureDetector sg = new ScaleGestureDetector(c.a, g);
        sg.setQuickScaleEnabled(false);
        GestureDetector gd = new GestureDetector(c.a, g);
        img.setOnTouchListener((v, e) -> { sg.onTouchEvent(e); if (!sg.isInProgress()) gd.onTouchEvent(e); return true; });

        spinner = new Arc(c.a, alpha(c.p.onVideo, 0x33), c.p.onVideo, c.dp(4));
        page.addView(spinner, new FrameLayout.LayoutParams(c.dp(48), c.dp(48), Gravity.CENTER));

        top = new FrameLayout(c.a);
        top.setBackground(Ui.gradient(c, c.p.scrim, Color.TRANSPARENT, 0, GradientDrawable.Orientation.TOP_BOTTOM));
        LinearLayout row = new LinearLayout(c.a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(roundButton(Icon.Kind.BACK, Label.BACK.text(), () -> c.nav.pop()));
        LinearLayout names = new LinearLayout(c.a);
        names.setOrientation(LinearLayout.VERTICAL);
        title = Ui.text(c, "", Ui.T_BODY, c.p.onVideo, 600);
        title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        counter = Ui.text(c, "", Ui.T_SUB, alpha(c.p.onVideo, 0xCC), 500);
        names.addView(title); names.addView(counter);
        row.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        if (items.size() > 1) {
            row.addView(roundButton(Icon.Kind.BACK, Label.PREVIOUS.text(), () -> step(-1)));
            row.addView(roundButton(Icon.Kind.CHEVRON, Label.NEXT.text(), () -> step(1)));
        }
        row.addView(roundButton(Icon.Kind.REFRESH, Label.ROTATE_RIGHT.text(), () -> {
            rotation = (rotation + 90) % 360;
            fit();
        }));
        row.addView(roundButton(Icon.Kind.LINK, Label.OPEN_WITH.text(), this::openWith));
        top.addView(row, new FrameLayout.LayoutParams(-1, -2));
        page.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        show(index);
        return page;
    }

    private FrameLayout roundButton(Icon.Kind k, String desc, Runnable r) {
        FrameLayout f = new FrameLayout(c.a);
        f.setBackground(Ui.ripple(c, 22));
        f.addView(Ui.icon(c, k, c.p.onVideo, 24), new FrameLayout.LayoutParams(c.dp(24), c.dp(24), Gravity.CENTER));
        f.setContentDescription(desc);
        f.setClickable(true);
        f.setOnClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY); r.run(); });
        f.setLayoutParams(new LinearLayout.LayoutParams(c.dp(48), c.dp(48)));
        return f;
    }

    @Override public boolean edgeToEdge() { return true; }
    @Override public boolean darkStatusIcons() { return false; }

    @Override public void onInsets() {
        int g = c.dp(4);
        top.setPadding(c.insets.left + g, c.insets.top + g, c.insets.right + g, c.dp(20));
        if (errorLayer != null) errorLayer.setPadding(c.insets.left, c.insets.top, c.insets.right, c.insets.bottom);
    }

    @Override public void onDestroy() {
        if (!barsOn) systemBars(true);
        closed = true;
        generation++;
        stopAnimation();
        img.setImageDrawable(null);
    }

    // ------------------------------------------------------------ loading

    private void show(int i) {
        index = i;
        rotation = 0;
        FileItem it = items.get(i);
        title.setText(it.name);
        counter.setText(items.size() > 1 ? (i + 1) + " / " + items.size() : Files.size(it.size));
        if (errorLayer != null) { page.removeView(errorLayer); errorLayer = null; }
        stopAnimation();
        img.setImageDrawable(null);
        spinner.setVisibility(View.VISIBLE);
        int gen = ++generation;
        int maxSide = Math.min(MAX_SIDE, Math.max(c.a.getResources().getDisplayMetrics().widthPixels, c.a.getResources().getDisplayMetrics().heightPixels) * 2);
        c.io.execute(() -> {
            if (closed || gen != generation) return;
            Drawable d = null;
            String err = null;
            try {
                if (remote && it.size > MAX_REMOTE) throw new IOException("big");
                d = decode(it, maxSide);
            } catch (IOException e) {
                err = "big".equals(e.getMessage()) ? "big" : remote ? "net" : "decode";
            } catch (RuntimeException | OutOfMemoryError e) {
                err = "decode";
            }
            Drawable dr = d; String er = err;
            c.ui.post(() -> {
                if (closed || gen != generation) return;
                spinner.setVisibility(View.GONE);
                if (dr == null) { fail(er == null ? "decode" : er); return; }
                img.setImageDrawable(dr);
                dw = dr.getIntrinsicWidth(); dh = dr.getIntrinsicHeight();
                fit();
                if (dr instanceof Animatable) ((Animatable) dr).start();
            });
        });
    }

    /** Bound decoded pixel memory even for very large pictures. */
    private Drawable decode(FileItem item, int maxSide) throws IOException {
        if (android.os.Build.VERSION.SDK_INT >= 28) return decodeModern(item, maxSide);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = src.openRead(item.path)) { BitmapFactory.decodeStream(in, null, options); }
        setSampleSize(options, maxSide);
        try (InputStream in = src.openRead(item.path)) {
            android.graphics.Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) throw new IOException();
            return new android.graphics.drawable.BitmapDrawable(c.a.getResources(), bitmap);
        }
    }

    @androidx.annotation.RequiresApi(28)
    private Drawable decodeModern(FileItem item, int maxSide) throws IOException {
        Uri uri = Files.uri(c, src, item);
        if (uri == null) throw new IOException();
        ImageDecoder.Source s = ImageDecoder.createSource(c.a.getContentResolver(), uri);
        return ImageDecoder.decodeDrawable(s, (dec, info, source) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            int sample = 1;
            while (Math.max(w, h) / sample > maxSide || (long) (w / sample) * (h / sample) > MAX_PIXELS) sample *= 2;
            if (sample > 1) dec.setTargetSampleSize(sample);
            dec.setOnPartialImageListener(e -> true);   // a truncated file still shows what was decoded
        });
    }

    static android.graphics.Bitmap sample(File file, int side) {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(file.getPath(), o);
        setSampleSize(o, side);
        return BitmapFactory.decodeFile(file.getPath(), o);
    }

    private static void setSampleSize(BitmapFactory.Options o, int side) {
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > side ||
                (long) o.outHeight * o.outWidth / o.inSampleSize / o.inSampleSize > MAX_PIXELS) o.inSampleSize *= 2;
    }

    private void stopAnimation() {
        Drawable d = img == null ? null : img.getDrawable();
        if (d instanceof Animatable) ((Animatable) d).stop();
    }

    private void fail(String why) {
        FileItem it = items.get(index);
        String body;
        switch (why) {
            case "big": body = Label.FILE.text() + Files.size(it.size) + Label.IMAGE_TOO_LARGE_TRY_ANOTHER_APP.text(); break;
            case "net": body = Label.CANNOT_READ_FILE_CHECK_PERMISSIONS_OR.text(); break;
            default: body = Label.UNSUPPORTED_OR_CORRUPT_IMAGE_TRY_ANOTHER.text();
        }
        Ctx oc = c.p.dark ? c : c.withPalette(Palette.dark(c.a));   // error page stays dark: status bar icons are light
        LinearLayout st = Ui.state(oc, Icon.Kind.IMAGE, Label.CANNOT_OPEN_IMAGE.text(), body, Label.OPEN_WITH.text(), this::openWith);
        if (why.equals("net")) {
            TextView retry = Ui.button(oc, Label.RETRY.text(), Ui.Style.GHOST, null);
            retry.setOnClickListener(v -> { Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY); show(index); });
            st.addView(retry, Ui.lp(-2, c.dp(Ui.H_GHOST), 0, c.dp(8), 0, 0));
        }
        errorLayer = new FrameLayout(c.a);
        errorLayer.setBackgroundColor(c.p.video);
        errorLayer.addView(st, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        errorLayer.setPadding(c.insets.left, c.insets.top, c.insets.right, c.insets.bottom);
        // Above the picture, below the top bar (Back, Birlikte aç). It swallows touches, so paging uses buttons here.
        errorLayer.setClickable(true);
        if (items.size() > 1) errorLayer.addView(pager(), new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        page.addView(errorLayer, page.indexOfChild(top));
        systemBars(true);
        top.animate().cancel(); top.setAlpha(1f); top.setVisibility(View.VISIBLE); barsOn = true;
    }

    /** Previous / next buttons on the error page (the swipe needs a picture under the finger). */
    private View pager() {
        LinearLayout r = new LinearLayout(c.a);
        r.setGravity(Gravity.CENTER);
        r.setPadding(0, 0, 0, c.insets.bottom + c.dp(16));
        TextView prev = Ui.button(c, Label.PREVIOUS.text(), Ui.Style.TONAL, null);
        TextView next = Ui.button(c, Label.NEXT.text(), Ui.Style.TONAL, null);
        prev.setOnClickListener(v -> step(-1));
        next.setOnClickListener(v -> step(1));
        r.addView(prev, Ui.lp(c.dp(120), c.dp(Ui.H_GHOST), 0, 0, c.dp(Ui.GAP), 0));
        r.addView(next, Ui.lp(c.dp(120), c.dp(Ui.H_GHOST)));
        return r;
    }

    private void step(int d) {
        if (items.size() < 2) return;
        show(Math.floorMod(index + d, items.size()));
    }

    private void openWith() {
        FileItem it = items.get(index);
        Files.openExternal(c, src, it);
    }

    // ------------------------------------------------------------ zoom

    /** Fits the picture into the view, centred, at scale 1. */
    private void fit() {
        int W = img.getWidth(), H = img.getHeight();
        if (W == 0 || H == 0 || dw <= 0 || dh <= 0) return;
        float rotatedWidth = rotation % 180 == 0 ? dw : dh;
        float rotatedHeight = rotation % 180 == 0 ? dh : dw;
        float fit = Math.min(W / rotatedWidth, H / rotatedHeight);
        base.setTranslate(-dw / 2f, -dh / 2f);
        base.postRotate(rotation);
        base.postScale(fit, fit);
        base.postTranslate(W / 2f, H / 2f);
        m.set(base);
        scale = 1f;
        img.setImageMatrix(m);
    }

    /** Keeps the picture covering the view where it is larger than the view, centred where it is smaller. */
    private void clamp() {
        RectF r = new RectF(0, 0, dw, dh);
        m.mapRect(r);
        int W = img.getWidth(), H = img.getHeight();
        float dx = 0, dy = 0;
        if (r.width() <= W) dx = (W - r.width()) / 2f - r.left; else if (r.left > 0) dx = -r.left; else if (r.right < W) dx = W - r.right;
        if (r.height() <= H) dy = (H - r.height()) / 2f - r.top; else if (r.top > 0) dy = -r.top; else if (r.bottom < H) dy = H - r.bottom;
        m.postTranslate(dx, dy);
        img.setImageMatrix(m);
    }

    private void zoomBy(float f, float fx, float fy) {
        float ns = Math.max(1f, Math.min(MAX_ZOOM, scale * f));
        f = ns / scale;
        scale = ns;
        m.postScale(f, f, fx, fy);
        if (scale <= 1.001f) { m.set(base); scale = 1f; img.setImageMatrix(m); } else clamp();
    }

    private void systemBars(boolean show) {
        androidx.core.view.WindowInsetsControllerCompat controller =
            androidx.core.view.WindowCompat.getInsetsController(c.a.getWindow(), page);
        int bars = androidx.core.view.WindowInsetsCompat.Type.systemBars();
        if (show) controller.show(bars);
        else controller.hide(bars);
    }

    private void toggleBars() {
        barsOn = !barsOn;
        systemBars(barsOn);
        top.animate().alpha(barsOn ? 1f : 0f).setDuration(Ui.D_FAST)
            .withStartAction(() -> { if (barsOn) top.setVisibility(View.VISIBLE); })
            .withEndAction(() -> { if (!barsOn) top.setVisibility(View.GONE); }).start();
    }

    private final class Gestures extends GestureDetector.SimpleOnGestureListener implements ScaleGestureDetector.OnScaleGestureListener {
        @Override public boolean onDown(MotionEvent e) { return true; }
        @Override public boolean onSingleTapConfirmed(MotionEvent e) { toggleBars(); return true; }
        @Override public boolean onDoubleTap(MotionEvent e) {
            if (img.getDrawable() == null) return true;
            if (scale > 1.2f) { m.set(base); scale = 1f; img.setImageMatrix(m); } else zoomBy(2.5f, e.getX(), e.getY());
            return true;
        }
        @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
            if (scale <= 1f || img.getDrawable() == null) return true;
            m.postTranslate(-dx, -dy);
            clamp();
            return true;
        }
        @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
            if (scale > 1.01f || e1 == null || items.size() < 2) return false;
            float ddx = e2.getX() - e1.getX(), ddy = e2.getY() - e1.getY();
            if (Math.abs(ddx) < c.dp(48) || Math.abs(ddx) < Math.abs(ddy) * 1.5f) return false;
            Ui.haptic(img, HapticFeedbackConstants.CLOCK_TICK);
            step(ddx < 0 ? 1 : -1);
            return true;
        }
        @Override public boolean onScale(ScaleGestureDetector d) { if (img.getDrawable() != null) zoomBy(d.getScaleFactor(), d.getFocusX(), d.getFocusY()); return true; }
        @Override public boolean onScaleBegin(ScaleGestureDetector d) { return true; }
        @Override public void onScaleEnd(ScaleGestureDetector d) { }
    }

    private static int alpha(int color, int a) { return (color & 0x00FFFFFF) | (a << 24); }
}
