package io.github.makolay322.core.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UpdateBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED == intent.action) {
            AppUpdater.cleanupAfterUpgrade(context)
        }
    }
}
