package io.github.makolay322.core.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

interface InstallResultHandler {
    fun onInstallResult(sessionId: Int, status: Int, confirm: Intent?)
}

class UpdateReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AppUpdater.ACTION_RESULT) return
        val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        if (id < 0) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val confirm: Intent? = when {
            status != PackageInstaller.STATUS_PENDING_USER_ACTION -> null
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            else -> intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
        (context.applicationContext as? InstallResultHandler)?.onInstallResult(id, status, confirm)
    }
}
