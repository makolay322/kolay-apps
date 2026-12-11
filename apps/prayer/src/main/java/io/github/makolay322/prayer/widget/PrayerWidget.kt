package io.github.makolay322.prayer.widget

import android.app.PendingIntent
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.ArrayMap
import android.util.SizeF
import android.widget.RemoteViews
import io.github.makolay322.prayer.MainActivity
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.PrayerPrefs
import io.github.makolay322.prayer.data.PrayerSettings
import io.github.makolay322.prayer.data.WidgetTone
import io.github.makolay322.prayer.domain.Prayer
import io.github.makolay322.prayer.notify.Alarms
import io.github.makolay322.prayer.notify.prayerName
import java.time.Instant

/**
 * Resizable home-screen widget: next prayer with a live countdown and, where it fits, all six times.
 * One layout per size bucket (Android 12+ lets the launcher choose; older versions pick from the options).
 */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Alarms.refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        paint(context, manager, id)

    override fun onEnabled(context: Context) = Alarms.refresh(context)

    companion object {
        private class Bucket(val width: Int, val height: Int, val layout: Int)

        private val buckets = listOf(
            Bucket(40, 40, R.layout.widget_mini),
            Bucket(110, 40, R.layout.widget_small),
            Bucket(250, 40, R.layout.widget_row),
            Bucket(110, 170, R.layout.widget_list),
        )

        private val nameIds = intArrayOf(R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4, R.id.n5)
        private val timeIds = intArrayOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5)

        private const val LIGHT_BG = 0xFFFFFDF8.toInt()
        private const val DARK_BG = 0xFF1F1824.toInt()
        private const val DARK_INK = 0xFF231526.toInt()
        private const val LIGHT_INK = 0xFFF3EDF5.toInt()

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context)
                ?.getAppWidgetIds(ComponentName(context, PrayerWidget::class.java))
                ?: IntArray(0)

        fun isPlaced(context: Context) = ids(context).isNotEmpty()

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            ids(context).forEach { paint(context, manager, it) }
        }

        fun requestPin(context: Context): Boolean {
            val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
            if (!manager.isRequestPinAppWidgetSupported) return false
            return manager.requestPinAppWidget(ComponentName(context, PrayerWidget::class.java), null, null)
        }

        private fun paint(context: Context, manager: AppWidgetManager, id: Int) {
            val c = Alarms.localized(context)
            val settings = PrayerPrefs(c).current
            val views = if (Build.VERSION.SDK_INT >= 31) {
                val bySize = ArrayMap<SizeF, RemoteViews>()
                buckets.forEach { bySize[SizeF(it.width.toFloat(), it.height.toFloat())] = build(c, it.layout, settings) }
                RemoteViews(bySize)
            } else {
                val o = manager.getAppWidgetOptions(id)
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                val best = buckets.filter { it.width <= w && it.height <= h }.maxByOrNull { it.width * it.height }
                build(c, (best ?: buckets.first()).layout, settings)
            }
            manager.updateAppWidget(id, views)
        }

        private fun wallpaperIsLight(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 27) return false
            return runCatching {
                val colors = WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                colors != null && Color.luminance(colors.primaryColor.toArgb()) > 0.5f
            }.getOrDefault(false)
        }

        /** Background colour and text colour for the user's widget settings. */
        fun colors(settings: PrayerSettings, wallpaperLight: Boolean): Pair<Int, Int> {
            val background = when (settings.widgetBackground) {
                WidgetTone.LIGHT -> LIGHT_BG
                WidgetTone.DARK -> DARK_BG
                WidgetTone.AUTO -> if (wallpaperLight) DARK_BG else LIGHT_BG
            }
            val ink = when (settings.widgetInk) {
                WidgetTone.LIGHT -> LIGHT_INK
                WidgetTone.DARK -> DARK_INK
                WidgetTone.AUTO -> {
                    // What is really seen: the card blended over the wallpaper.
                    val opaqueEnough = settings.widgetOpacity >= 50
                    val lightBehind = if (opaqueEnough) background == LIGHT_BG else wallpaperLight
                    if (lightBehind) DARK_INK else LIGHT_INK
                }
            }
            return background to ink
        }

        fun build(c: Context, layout: Int, settings: PrayerSettings, now: Long = System.currentTimeMillis()): RemoteViews {
            val (background, ink) = colors(settings, wallpaperIsLight(c))
            val soft = (ink and 0x00FFFFFF) or 0xCC000000.toInt()
            val v = RemoteViews(c.packageName, layout)
            v.setInt(R.id.bg, "setColorFilter", background)
            v.setInt(R.id.bg, "setImageAlpha", settings.widgetOpacity * 255 / 100)
            val open = Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            v.setOnClickPendingIntent(
                R.id.root,
                PendingIntent.getActivity(c, 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            val hasCountdown = layout == R.layout.widget_small || layout == R.layout.widget_list
            v.setTextColor(R.id.name, soft)
            v.setTextColor(R.id.time, ink)
            if (hasCountdown) v.setTextColor(R.id.left, soft)

            val schedule = settings.schedule()
            if (schedule == null) {
                v.setTextViewText(R.id.name, c.getString(R.string.widget_no_location))
                v.setTextViewText(R.id.time, "--:--")
                if (hasCountdown) v.setChronometer(R.id.left, SystemClock.elapsedRealtime(), "", false)
                return v
            }
            val next = schedule.next(now)
            val zone = settings.zoneId
            v.setTextViewText(R.id.name, c.getString(prayerName(next.prayer)))
            v.setTextViewText(R.id.time, Alarms.clock(c, next.at, zone.id))
            v.setContentDescription(
                R.id.root,
                c.getString(prayerName(next.prayer)) + " " + Alarms.clock(c, next.at, zone.id),
            )
            if (hasCountdown) {
                v.setChronometer(R.id.left, SystemClock.elapsedRealtime() + (next.at - now), null, true)
                v.setChronometerCountDown(R.id.left, true)
            }
            if (layout == R.layout.widget_row || layout == R.layout.widget_list) {
                val day = schedule.day(Instant.ofEpochMilli(next.at).atZone(zone).toLocalDate())
                Prayer.entries.forEach { p ->
                    val i = p.ordinal
                    val color = if (p == next.prayer) ink else soft
                    v.setTextViewText(nameIds[i], c.getString(prayerName(p)))
                    v.setTextViewText(timeIds[i], Alarms.clock(c, day[i], zone.id))
                    v.setTextColor(nameIds[i], color)
                    v.setTextColor(timeIds[i], color)
                }
            }
            return v
        }
    }
}
