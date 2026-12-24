package io.github.makolay322.link;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PersistableBundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;

import java.util.UUID;

public class ClearService extends Service {
    private static final String SAMPLE = "Link deneme";
    private final Handler timer = new Handler(Looper.getMainLooper());
    private View overlay;
    private String label;

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        reset();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("test", "Pano denemesi", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "test")
                .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                .setContentTitle("Pano 30 saniye sonra kontrol edilecek").build());

        label = UUID.randomUUID().toString();
        ClipData clip = ClipData.newPlainText(label, SAMPLE);
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
        clip.getDescription().setExtras(extras);
        getSystemService(ClipboardManager.class).setPrimaryClip(clip);
        MainActivity.record(this, "Hassas test • uzunluk " + SAMPLE.length());
        timer.postDelayed(this::requestFocus, 30_000);
        return START_NOT_STICKY;
    }

    private void requestFocus() {
        if (!Settings.canDrawOverlays(this)) {
            done("İzin yok • temizleme atlandı");
            return;
        }
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        View view = new View(this) {
            @Override public void onWindowFocusChanged(boolean focused) {
                super.onWindowFocusChanged(focused);
                if (focused && overlay == this) timer.post(ClearService.this::check);
            }
        };
        try {
            getSystemService(WindowManager.class).addView(view, params);
            overlay = view;
            timer.postDelayed(() -> done("Odak yok • temizleme atlandı"), 1500);
        } catch (SecurityException | WindowManager.BadTokenException e) {
            done("Pencere açılamadı • temizleme atlandı");
        }
    }

    private void check() {
        if (overlay == null || !overlay.hasWindowFocus() || !Settings.canDrawOverlays(this)) {
            done("Odak veya izin kayboldu • temizleme atlandı");
            return;
        }
        ClipboardManager manager = getSystemService(ClipboardManager.class);
        ClipData current = manager.getPrimaryClip();
        if (current == null) {
            done("Pano boş veya okunamadı • temizleme atlandı");
            return;
        }
        // Aynı metin yeniden kopyalansa da yalnız kendi yazımımızı temizle.
        boolean same = label.equals(current.getDescription().getLabel())
                && current.getItemCount() == 1 && SAMPLE.equals(current.getItemAt(0).getText());
        if (!same) {
            done("Pano değişti • temizleme atlandı");
            return;
        }
        if (Build.VERSION.SDK_INT >= 28) manager.clearPrimaryClip();
        else manager.setPrimaryClip(ClipData.newPlainText("", ""));
        done("Eşleşti • temizlendi");
    }

    private void done(String result) {
        reset();
        MainActivity.record(this, result);
        stopSelf();
    }

    private void reset() {
        timer.removeCallbacksAndMessages(null);
        if (overlay != null) {
            getSystemService(WindowManager.class).removeViewImmediate(overlay);
            overlay = null;
        }
    }

    @Override public void onDestroy() {
        reset();
        super.onDestroy();
    }
}
