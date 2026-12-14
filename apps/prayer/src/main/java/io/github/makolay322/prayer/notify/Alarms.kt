package io.github.makolay322.prayer.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import io.github.makolay322.prayer.MainActivity
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.PrayerPrefs
import io.github.makolay322.prayer.domain.NotificationMask
import io.github.makolay322.prayer.domain.Prayer
import io.github.makolay322.prayer.widget.PrayerWidget
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Two alarms at most: the next enabled prayer notification, and (only while a widget is placed) a repaint at the
 * next prayer change. Each firing arms the following one.
 *
 * Exactness uses SCHEDULE_EXACT_ALARM, which the user grants on Android 14+. USE_EXACT_ALARM is deliberately not
 * declared: Google Play reserves it for apps whose core function is an alarm clock, timer or calendar.
 * Without the grant, the alarm still fires but may be late by some minutes.
 */
object Alarms {
    const val ACTION_NOTIFY = "io.github.makolay322.prayer.NOTIFY"
    const val ACTION_TICK = "io.github.makolay322.prayer.TICK"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_AT = "at"
    private const val CHANNEL = "prayer_times"

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    fun notificationsAllowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() != false

    /** Repaints widgets and re-arms alarms. Cheap; call after any change. [from] skips an alarm that just fired. */
    fun refresh(context: Context, from: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        runCatching { PrayerWidget.updateAll(app) }
        runCatching { schedule(app, from) }
    }

    private fun schedule(c: Context, from: Long) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(broadcast(c, 1, Intent(c, PrayerReceiver::class.java).setAction(ACTION_NOTIFY)))
        am.cancel(broadcast(c, 2, Intent(c, PrayerReceiver::class.java).setAction(ACTION_TICK)))
        val prefs = PrayerPrefs(c)
        val settings = prefs.current
        val schedule = settings.schedule() ?: return
        val armed = schedule.nextToArm(from, settings.notifyMask, prefs.armedAlarmAt, prefs.deliveredAlarmAt)
        prefs.armedAlarmAt = armed?.at ?: 0
        armed?.let { next ->
            val intent = Intent(c, PrayerReceiver::class.java).setAction(ACTION_NOTIFY)
                .putExtra(EXTRA_PRAYER, next.prayer.ordinal)
                .putExtra(EXTRA_AT, next.at)
            set(c, am, AlarmManager.RTC_WAKEUP, next.at, broadcast(c, 1, intent))
        }
        if (PrayerWidget.isPlaced(c)) {
            val tick = Intent(c, PrayerReceiver::class.java).setAction(ACTION_TICK)
            set(c, am, AlarmManager.RTC, schedule.next(System.currentTimeMillis()).at + 1_000, broadcast(c, 2, tick))
        }
    }

    private fun set(c: Context, am: AlarmManager, type: Int, at: Long, pi: PendingIntent) {
        if (canScheduleExact(c)) {
            try {
                am.setExactAndAllowWhileIdle(type, at, pi)
                return
            } catch (_: SecurityException) {
                // Grant was withdrawn between the check and the call.
            }
        }
        am.setAndAllowWhileIdle(type, at, pi)
    }

    private fun broadcast(c: Context, request: Int, intent: Intent) =
        PendingIntent.getBroadcast(c, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun show(context: Context, prayer: Prayer, at: Long) {
        val c = localized(context)
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.notify_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val settings = PrayerPrefs(c).current
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val name = c.getString(prayerName(prayer))
        val clock = clock(c, at, settings.zoneId.id)
        val notification = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(c.getString(R.string.notify_title, name))
            .setContentText(listOf(clock, settings.place?.name.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        try {
            nm.notify(100 + prayer.ordinal, notification)
        } catch (_: SecurityException) {
            // Notification permission missing.
        }
    }

    fun clock(context: Context, at: Long, zoneId: String): String {
        val format = DateFormat.getTimeFormat(context)
        format.timeZone = TimeZone.getTimeZone(zoneId)
        return format.format(Date(at))
    }

    /** Applies the in-app language to non-activity contexts (Android 13+ does this itself). */
    fun localized(context: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return context
        val tag = PrayerPrefs(context).languageTag
        if (tag.isBlank()) return context
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        return context.createConfigurationContext(config)
    }
}

fun prayerName(prayer: Prayer): Int = when (prayer) {
    Prayer.FAJR -> R.string.prayer_fajr
    Prayer.SUNRISE -> R.string.prayer_sunrise
    Prayer.DHUHR -> R.string.prayer_dhuhr
    Prayer.ASR -> R.string.prayer_asr
    Prayer.MAGHRIB -> R.string.prayer_maghrib
    Prayer.ISHA -> R.string.prayer_isha
}

/** Our own alarms plus the system events after which alarms must be set again. */
class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        if (intent.action == Alarms.ACTION_NOTIFY) {
            val prayer = Prayer.entries.getOrNull(intent.getIntExtra(Alarms.EXTRA_PRAYER, -1)) ?: return
            val at = intent.getLongExtra(Alarms.EXTRA_AT, 0)
            val prefs = PrayerPrefs(context)
            prefs.deliveredAlarmAt = at
            if (NotificationMask.shouldShow(prefs.current.notifyMask, prayer, at, now)) {
                Alarms.show(context, prayer, at)
            }
            Alarms.refresh(context, NotificationMask.searchFrom(at, now))
        } else {
            // Tick, boot, clock or zone change, app update, exact-alarm grant.
            Alarms.refresh(context)
        }
    }
}
