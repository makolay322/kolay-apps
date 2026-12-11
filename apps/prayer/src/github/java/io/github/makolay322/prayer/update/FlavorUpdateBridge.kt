package io.github.makolay322.prayer.update

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.update.AppUpdater
import io.github.makolay322.core.update.R as UpdR
import io.github.makolay322.core.update.UpdateConfig
import io.github.makolay322.core.update.UpdateConfirmationSheet
import io.github.makolay322.prayer.BuildConfig

object FlavorUpdateBridge : UpdateBridge {
    private val config = UpdateConfig(
        repoBase = "https://github.com/makolay322/kolay-apps",
        manifestUrl = "https://github.com/makolay322/kolay-apps/releases/download/prayer-latest/manifest.json",
        publicKeyPem = BuildConfig.UPDATE_PUBKEY_PEM,
        appLabel = "Prayer",
        apkFileName = "Kolay-Prayer.apk",
        userAgent = "kolay-prayer",
    )

    override val isSupported: Boolean = true

    override fun onForegroundChanged(foreground: Boolean) {
        AppUpdater.foreground = foreground
    }

    override fun checkOnLaunch(activity: Activity) {
        AppUpdater.check(activity, config, force = false)
    }

    override fun checkManual(activity: Activity, onStatus: (String) -> Unit) {
        AppUpdater.check(activity, config, force = true, onStatus = onStatus)
    }

    @Composable
    override fun UpdateOfferHost(activity: Activity) {
        val offer by AppUpdater.pendingOffer.collectAsState()
        val current = offer ?: return
        UpdateConfirmationSheet(
            offer = current,
            onInstall = { AppUpdater.acceptPendingOffer(activity) },
            onLater = { AppUpdater.dismissPendingOffer(activity) },
        )
    }

    @Composable
    override fun SettingsUpdateRow(activity: Activity) {
        val defaultSub = stringResource(UpdR.string.upd_check_sub)
        val checkingLabel = stringResource(UpdR.string.upd_checking)
        var status by remember { mutableStateOf<String?>(null) }
        KolayListRow(
            title = stringResource(UpdR.string.upd_check_title),
            subtitle = status ?: defaultSub,
            leadingIcon = KolayIcons.Refresh,
            leadingAccent = true,
            onClick = {
                status = checkingLabel
                checkManual(activity) { msg ->
                    status = msg.ifBlank { defaultSub }
                }
            },
        )
    }
}
