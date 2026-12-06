package app.kolay.fit.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import app.kolay.fit.MainActivity
import app.kolay.fit.data.StateStorage
import app.kolay.fit.model.AppLanguage

/** Handles PackageInstaller status callbacks for Kolay Fit self-updates. */
class UpdateReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val tr = runCatching { StateStorage.load(context).language }.getOrDefault(AppLanguage.TR) == AppLanguage.TR
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            if (confirm == null) return
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val title = if (tr) "Kolay Fit güncellemesi hazır (${AppUpdater.stagedName(context)})"
            else "Kolay Fit update ready (${AppUpdater.stagedName(context)})"
            val body = if (tr) "Kurmak için dokunun ve onaylayın." else "Tap to install and confirm."
            if (!MainActivity.foreground) {
                AppUpdater.notifyUpdate(context, AppUpdater.NOTIF_READY, title, body, confirm)
                return
            }
            try {
                context.startActivity(confirm)
            } catch (_: RuntimeException) {
                AppUpdater.notifyUpdate(context, AppUpdater.NOTIF_READY, title, body, confirm)
            }
        } else if (status != PackageInstaller.STATUS_SUCCESS && MainActivity.foreground) {
            val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            val text = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
                if (tr) "Güncelleme iptal edildi" else "Update cancelled"
            } else {
                val base = if (tr) "Güncelleme kurulamadı" else "Update failed"
                if (msg.isNullOrBlank()) base else "$base: $msg"
            }
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }
}
