package io.github.makolay322.link;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;

public class ReadActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                MainActivity.record(this, "Kutucuk • odak alınamadı");
                finish();
            }
        }, 3000);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused || isFinishing()) return;
        ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
        MainActivity.showLength(this, "Kutucuk", clip == null ? null : clip.getItemAt(0).getText());
    }
}
