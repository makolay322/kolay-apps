package io.github.makolay322.dosyalar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaMetadataRetriever;
import android.os.ParcelFileDescriptor;
import android.media.ThumbnailUtils;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lazy PDF/image/video thumbnails with a memory LRU cache and a disk tier (cacheDir/thumbs, JPEG, trimmed to 40 MB once per process). A request is tied to its ImageView by tag, so a recycled row never
 * shows another file's picture; rows scrolled away before their turn are skipped.
 */
final class Thumbs {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>((int) Math.min(Runtime.getRuntime().maxMemory() / 8, 48L << 20)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private static final long DISK_MAX = 40L << 20;
    private static boolean trimmed;

    private Thumbs() {}

    /** Prefer provider thumbnails. For SMB, read through the seekable proxy without creating share links. */
    static void remote(ImageView view, FileSource source, FileItem item, int px, Runnable loaded) {
        android.net.Uri uri = source instanceof SafSource ? ((SafSource) source).uri(item.path) : null;
        if (uri == null && !(source instanceof SmbSource)) return;
        String key = (uri != null ? uri.toString() : source + "|" + item.path) + "|" + item.modified + "|" + item.size + "|" + px;
        view.setTag(key);
        Bitmap hit = CACHE.get(key);
        if (hit != null) { view.setImageBitmap(hit); loaded.run(); return; }
        Context context = view.getContext().getApplicationContext();
        POOL.execute(() -> {
            if (!key.equals(view.getTag())) return;
            try {
                Bitmap result = null;
                if (uri != null) {
                    try {
                        result = android.provider.DocumentsContract.getDocumentThumbnail(
                            context.getContentResolver(), uri, new android.graphics.Point(px, px), null);
                    } catch (Exception ignored) { }
                }
                if (result == null && key.equals(view.getTag())) {
                    try (ParcelFileDescriptor fd = uri == null
                            ? ShareProvider.descriptor(context, (SmbSource) source, item.path, item.size)
                            : context.getContentResolver().openFileDescriptor(uri, "r")) {
                        if (fd == null || fd.getStatSize() < 0) return;
                        result = decode(fd, item.name, px);
                    }
                }
                if (result == null) return;
                Bitmap bitmap = result;
                CACHE.put(key, bitmap);
                UI.post(() -> {
                    if (key.equals(view.getTag())) { view.setImageBitmap(bitmap); loaded.run(); }
                });
            } catch (Exception | OutOfMemoryError unavailable) { /* leave the file-type icon */ }
        });
    }

    private static Bitmap decode(ParcelFileDescriptor fd, String name, int px) throws Exception {
        if (Files.ext(name).equals("pdf")) {
            try (PdfRenderer pdf = new PdfRenderer(fd); PdfRenderer.Page page = pdf.openPage(0)) {
                float scale = (float) px / Math.max(page.getWidth(), page.getHeight());
                Bitmap bitmap = Bitmap.createBitmap(Math.max(1, Math.round(page.getWidth() * scale)),
                    Math.max(1, Math.round(page.getHeight() * scale)), Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(android.graphics.Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            }
        }
        if (Files.mime(name).startsWith("video/")) {
            MediaMetadataRetriever video = new MediaMetadataRetriever();
            try {
                video.setDataSource(fd.getFileDescriptor());
                if (android.os.Build.VERSION.SDK_INT >= 27)
                    return video.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, px, px);
                return video.getFrameAtTime();
            } finally { video.release(); }
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFileDescriptor(fd.getFileDescriptor(), null, opts);
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = 1;
        while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 2 * px) opts.inSampleSize *= 2;
        return BitmapFactory.decodeFileDescriptor(fd.getFileDescriptor(), null, opts);
    }

    private static File diskFile(File dir, String key) throws Exception {
        StringBuilder h = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-1").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8))) h.append(String.format("%02x", b));
        return new File(dir, h + ".jpg");
    }

    /** Deletes the oldest cached thumbnails until the folder fits {@link #DISK_MAX}. */
    private static synchronized void trim(File dir) {
        if (trimmed) return;
        trimmed = true;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        long total = 0;
        for (File f : fs) total += f.length();
        if (total <= DISK_MAX) return;
        Arrays.sort(fs, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File f : fs) { if (total <= DISK_MAX) break; total -= f.length(); f.delete(); }
    }

    /** Shows the cached thumbnail now or loads it in the background; {@code onLoaded} runs on the UI thread when it arrives. */
    static void load(ImageView v, FileItem it, int px, Runnable onLoaded) {
        String key = it.path + "|" + it.modified + "|" + px;
        v.setTag(key);
        Bitmap hit = CACHE.get(key);
        if (hit != null) { v.setImageBitmap(hit); onLoaded.run(); return; }
        File dir = new File(v.getContext().getCacheDir(), "thumbs");
        POOL.execute(() -> {
            if (!key.equals(v.getTag())) return;   // row reused for another file meanwhile
            Bitmap b = null;
            File df = null;
            try {
                dir.mkdirs();
                trim(dir);
                df = diskFile(dir, key);
                if (df.isFile()) {
                    b = android.graphics.BitmapFactory.decodeFile(df.getPath());
                    if (b != null) df.setLastModified(System.currentTimeMillis());
                }
            } catch (Exception | OutOfMemoryError ignored) { }
            if (b == null) b = generate(it, px, df);
            if (b == null) return;
            CACHE.put(key, b);
            Bitmap bm = b;
            UI.post(() -> { if (key.equals(v.getTag())) { v.setImageBitmap(bm); onLoaded.run(); } });
        });
    }

    private static Bitmap generate(FileItem it, int px, File df) {
        Bitmap b = null;
        try {
            File f = new File(it.path);
            if (Files.ext(it.name).equals("pdf")) {
                try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)) {
                    b = decode(fd, it.name, px);
                }
            } else if (android.os.Build.VERSION.SDK_INT < 29)
                return Files.mime(it.name).startsWith("video/")
                    ? ThumbnailUtils.createVideoThumbnail(it.path, android.provider.MediaStore.Video.Thumbnails.MINI_KIND)
                    : ImageScreen.sample(f, px);
            else {
                Size s = new Size(px, px);
                CancellationSignal cs = new CancellationSignal();
                b = Files.mime(it.name).startsWith("video/") ? ThumbnailUtils.createVideoThumbnail(f, s, cs) : ThumbnailUtils.createImageThumbnail(f, s, cs);
            }
        } catch (Exception | OutOfMemoryError ignored) { }
        if (b != null && df != null) {
            try (FileOutputStream o = new FileOutputStream(df)) { b.compress(Bitmap.CompressFormat.JPEG, 80, o); }
            catch (Exception ignored) { df.delete(); }
        }
        return b;
    }
}
