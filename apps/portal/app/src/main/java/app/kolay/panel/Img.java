package app.kolay.panel;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Arka planda indirme + bellek (LruCache) + disk önbelleği. */
final class Img {
    private Img() {}
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final ExecutorService EX = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> MEM = new LruCache<String, Bitmap>(Math.max(4, (int) (Runtime.getRuntime().maxMemory() / 1024 / 8))) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount() / 1024; }
    };

    interface Done { void ok(Bitmap b); }

    static void load(Context c, final ImageView v, final String url, final int reqW, final Done done) {
        v.setTag(url);
        Bitmap hit = MEM.get(url);
        if (hit != null) { v.setImageBitmap(hit); if (done != null) done.ok(hit); return; }
        v.setImageDrawable(null);
        final File dir = new File(c.getCacheDir(), "img");
        EX.execute(() -> {
            try {
                dir.mkdirs();
                File f = new File(dir, Integer.toHexString(url.hashCode()) + "_" + Integer.toHexString(url.length()));
                if (!f.exists() || f.length() == 0) {
                    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                    h.setConnectTimeout(5000); h.setReadTimeout(10000);
                    h.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Portal");
                    if (h.getResponseCode() != 200) return;
                    File tmp = new File(dir, f.getName() + ".tmp");
                    try (InputStream in = h.getInputStream(); FileOutputStream o = new FileOutputStream(tmp)) {
                        byte[] b = new byte[16384]; int n; long tot = 0;
                        while ((n = in.read(b)) > 0) { o.write(b, 0, n); if ((tot += n) > 8_000_000) throw new Exception("büyük"); }
                    }
                    tmp.renameTo(f);
                }
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getPath(), o);
                int s = 1; while (o.outWidth / (s * 2) >= reqW) s *= 2;
                o = new BitmapFactory.Options(); o.inSampleSize = s;
                final Bitmap bm = BitmapFactory.decodeFile(f.getPath(), o);
                if (bm == null) { f.delete(); return; }
                MEM.put(url, bm);
                H.post(() -> { if (url.equals(v.getTag())) { v.setImageBitmap(bm); if (done != null) done.ok(bm); } });
            } catch (Exception ignored) {}
        });
    }
}
