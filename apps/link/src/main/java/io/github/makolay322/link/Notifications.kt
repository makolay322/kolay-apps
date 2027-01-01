package io.github.makolay322.link

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.components.KolaySwitchRow
import io.github.makolay322.core.ui.components.KolayTonalButton
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class Notifications : NotificationListenerService() {
    // Drop excess events when the computer is offline. Never persist notification content.
    private val worker = ThreadPoolExecutor(
        1, 1, 0, TimeUnit.SECONDS, ArrayBlockingQueue(8), ThreadPoolExecutor.DiscardPolicy()
    )

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onNotificationPosted(item: StatusBarNotification, rankings: RankingMap) {
        val pkg = item.packageName
        if (item.user != Process.myUserHandle() || pkg == packageName || !selected(this, pkg)) return
        val rank = Ranking()
        if (!rankings.getRanking(item.key, rank) || !rank.matchesInterruptionFilter() ||
            !eligible(item.isOngoing, rank.importance, item.notification.flags)) return
        // setSilent(true) suppresses child alerts even on a high-importance channel.
        if (item.isGroup && item.notification.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY) return
        val extras = item.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().limited(256)
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().limited(2048)
        if (title.isBlank() && body.isBlank()) return
        val peer = Peer.load(this) ?: return
        worker.execute {
            runCatching {
                if (!selected(this, pkg)) return@execute
                Link.session(this) { c ->
                    c.requireFeature("notification")
                    if (!peer.certificate.contentEquals(c.certificate) || !selected(this, pkg)) return@session
                    val id = UUID.randomUUID().toString()
                    c.send(Connection.message("notification").put("id", id).put("package", pkg)
                        .put("title", title).put("body", body))
                    if (c.expect("ack").opt("id") != id) throw Protocol.Failure("bad_message")
                }
            }
        }
    }

    private fun String.limited(max: Int) = take(max).dropLastWhile { it.isHighSurrogate() }

    companion object {
        const val ENABLED = "forward"
        const val APPS = "apps"

        private fun selected(context: Context, pkg: String) = Peer.prefs(context).run {
            getBoolean(ENABLED, false) && pkg in getStringSet(APPS, emptySet())!!
        }

        fun eligible(ongoing: Boolean, importance: Int, flags: Int) =
            !ongoing && importance >= NotificationManager.IMPORTANCE_DEFAULT &&
                flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_FOREGROUND_SERVICE) == 0
    }
}

@androidx.compose.runtime.Composable
fun NotificationSettings(context: Context, granted: Boolean) {
    val prefs = Peer.prefs(context)
    var enabled by remember { mutableStateOf(prefs.getBoolean(Notifications.ENABLED, false)) }
    var selected by remember { mutableStateOf(prefs.getStringSet(Notifications.APPS, emptySet())!!.toSet()) }
    KolaySwitchRow(stringResource(R.string.forward), enabled, {
        enabled = it
        prefs.edit().putBoolean(Notifications.ENABLED, it).apply()
    }, stringResource(R.string.forward_hint))
    if (!enabled) return
    if (!granted) {
        KolayTonalButton(stringResource(R.string.access), {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
    }
    val apps = remember {
        val manager = context.packageManager
        manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(manager).toString() }
            .filter { it.first != context.packageName }.distinctBy { it.first }.sortedBy { it.second }
    }
    apps.forEach { (pkg, label) ->
        KolaySwitchRow(label, pkg in selected, {
            selected = if (it) selected + pkg else selected - pkg
            prefs.edit().putStringSet(Notifications.APPS, selected).apply()
        }, pkg)
    }
}
