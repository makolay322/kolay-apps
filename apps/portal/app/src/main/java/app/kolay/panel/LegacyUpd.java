package app.kolay.panel;

import android.app.NotificationManager;
import android.content.Context;
import java.io.File;

/** Tek seferlik temizlik: kaldırılan uygulama içi güncelleyicinin diskte bıraktığı APK, geçici dosya, prefs ve bildirimleri siler. İdempotent. */
final class LegacyUpd {
    private LegacyUpd() {}

    static void cleanup(Context c) {
        try {
            File dir = new File(c.getFilesDir(), "upd");
            File[] fs = dir.listFiles();
            if (fs != null) for (File f : fs) f.delete();
            dir.delete();
            new File(c.getCacheDir(), "upd.download").delete();
            c.deleteSharedPreferences("upd");
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            nm.cancel(71);
            nm.cancel(72);
            if (android.os.Build.VERSION.SDK_INT >= 26) nm.deleteNotificationChannel("upd");
        } catch (Exception ignored) {}
    }
}
