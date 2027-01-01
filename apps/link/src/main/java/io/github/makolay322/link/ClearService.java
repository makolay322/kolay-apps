package io.github.makolay322.link;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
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
    // Held only until the service writes it; never put in an Intent or a log.
    private static String incoming;
    private String written;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private View overlay;
    private String label;

    /** Writes a received text as sensitive and clears it 30 s later if still ours. Main thread. */
    static void receive(Context context, String text) {
        incoming = text;
        context.startForegroundService(new Intent(context, ClearService.class));
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        reset();
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(
                "clear", getString(R.string.channel_clear), NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "clear")
                .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                .setContentTitle(getString(R.string.clear_pending)).build());
        written = incoming;
        incoming = null;
        if (written == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        label = UUID.randomUUID().toString();
        ClipData clip = ClipData.newPlainText(label, written);
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
        clip.getDescription().setExtras(extras);
        getSystemService(ClipboardManager.class).setPrimaryClip(clip);
        timer.postDelayed(this::requestFocus, 30_000);
        return START_NOT_STICKY;
    }

    private void requestFocus() {
        if (!Settings.canDrawOverlays(this)) {
            done(R.string.skip_no_permission);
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
            timer.postDelayed(() -> done(R.string.skip_no_focus), 1500);
        } catch (SecurityException | WindowManager.BadTokenException e) {
            done(R.string.skip_window);
        }
    }

    private void check() {
        if (overlay == null || !overlay.hasWindowFocus() || !Settings.canDrawOverlays(this)) {
            done(R.string.skip_lost);
            return;
        }
        ClipboardManager manager = getSystemService(ClipboardManager.class);
        ClipData current = manager.getPrimaryClip();
        if (current == null) {
            done(R.string.skip_empty);
            return;
        }
        // Aynı metin yeniden kopyalansa da yalnız kendi yazımımızı temizle.
        boolean same = label.equals(current.getDescription().getLabel())
                && current.getItemCount() == 1 && current.getItemAt(0).getText() != null
                && written.contentEquals(current.getItemAt(0).getText());
        if (!same) {
            done(R.string.skip_changed);
            return;
        }
        if (Build.VERSION.SDK_INT >= 28) manager.clearPrimaryClip();
        else manager.setPrimaryClip(ClipData.newPlainText("", ""));
        done(R.string.cleared);
    }

    private void done(int result) {
        reset();
        written = null;
        MainActivity.record(this, getString(result));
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
