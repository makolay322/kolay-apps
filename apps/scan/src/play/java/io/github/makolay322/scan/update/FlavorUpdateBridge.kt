package io.github.makolay322.scan.update

import android.app.Activity
import androidx.compose.runtime.Composable

/** Play flavor stub: zero updater code and zero REQUEST_INSTALL_PACKAGES permission. */
object FlavorUpdateBridge : UpdateBridge {
    override val isSupported: Boolean = false
    override fun onForegroundChanged(foreground: Boolean) = Unit
    override fun checkOnLaunch(activity: Activity) = Unit
    override fun checkManual(activity: Activity, onStatus: (String) -> Unit) = Unit

    @Composable
    override fun UpdateOfferHost(activity: Activity) = Unit

    @Composable
    override fun SettingsUpdateRow(activity: Activity) = Unit
}
