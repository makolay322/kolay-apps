package app.kolay.fit.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Cleans up staged APK and posts completion notification after an in-place upgrade. */
class UpdateBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED == intent.action) {
            AppUpdater.afterUpdate(context)
        }
    }
}
