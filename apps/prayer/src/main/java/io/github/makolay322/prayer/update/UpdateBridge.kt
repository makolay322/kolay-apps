package io.github.makolay322.prayer.update

import android.app.Activity
import androidx.compose.runtime.Composable

interface UpdateBridge {
    val isSupported: Boolean
    fun onForegroundChanged(foreground: Boolean)
    fun checkOnLaunch(activity: Activity)
    fun checkManual(activity: Activity, onStatus: (String) -> Unit)

    @Composable
    fun UpdateOfferHost(activity: Activity)

    @Composable
    fun SettingsUpdateRow(activity: Activity)
}
