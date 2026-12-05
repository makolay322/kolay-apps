package app.kolay.panel;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** PackageInstaller sonucu. Android onay isterse: uygulama öndeyse onay ekranı hemen açılır, değilse tek dokunuşluk bildirim. */
public class UpdReceiver extends BroadcastReceiver {
    @SuppressWarnings("deprecation")
    @Override public void onReceive(Context c, Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = android.os.Build.VERSION.SDK_INT >= 33
                ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class) : (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm == null) return;
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.getBooleanExtra(Upd.EXTRA_BG, false) && !MainActivity.foreground) {
                Upd.markAsked(c);
                Upd.notify(c, Upd.N_READY, "Portal güncellemesi hazır (" + Upd.stagedName(c) + ")", "Kurmak için dokunun ve onaylayın.", confirm);
                return;
            }
            try { c.startActivity(confirm); } catch (RuntimeException e) {
                Upd.notify(c, Upd.N_READY, "Portal güncellemesi hazır (" + Upd.stagedName(c) + ")", "Kurmak için dokunun ve onaylayın.", confirm);
            }
        } else if (st != PackageInstaller.STATUS_SUCCESS && MainActivity.foreground) {
            String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Toast.makeText(c, st == PackageInstaller.STATUS_FAILURE_ABORTED ? "Güncelleme iptal edildi" : "Güncelleme kurulamadı" + (m == null ? "" : ": " + m), Toast.LENGTH_LONG).show();
        }
    }
}
