package io.github.makolay322.link;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

public class SendTile extends TileService {
    @Override public void onClick() {
        if (isLocked()) unlockAndRun(this::read);
        else read();
    }

    @SuppressWarnings("deprecation")
    private void read() {
        Intent intent = new Intent(this, ReadActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE));
        } else {
            startActivityAndCollapse(intent);
        }
    }
}
