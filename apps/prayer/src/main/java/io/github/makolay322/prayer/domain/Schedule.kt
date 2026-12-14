package io.github.makolay322.prayer.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class PrayerMoment(val prayer: Prayer, val at: Long)

/** Pure "what comes next" logic on top of a per-day time table; used by the UI, the widget and the alarms. */
class Schedule(
    private val zone: ZoneId,
    private val timesFor: (LocalDate) -> LongArray,
) {
    fun day(date: LocalDate): LongArray = timesFor(date)

    private fun around(now: Long): List<PrayerMoment> = dated(now).map { it.second }

    private fun dated(now: Long): List<Pair<LocalDate, PrayerMoment>> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        // Yesterday matters: at high latitudes Isha falls after midnight.
        return (-1L..2L).flatMap { offset ->
            val date = today.plusDays(offset)
            val t = timesFor(date)
            Prayer.entries.map { date to PrayerMoment(it, t[it.ordinal]) }
        }.sortedBy { it.second.at }
    }

    /** The next time strictly after [now], sunrise included. */
    fun next(now: Long): PrayerMoment = around(now).first { it.at > now }

    /**
     * The table day [next] belongs to. Not the calendar date of the moment: an Isha after midnight
     * still belongs to the evening before.
     */
    fun nextDay(now: Long): LocalDate = dated(now).first { it.second.at > now }.first

    /** The next time after [now] whose notification is switched on, or null when all are off. */
    fun nextNotification(now: Long, mask: Int): PrayerMoment? =
        if (mask and NotificationMask.ALL == 0) null
        else around(now).firstOrNull { it.at > now && NotificationMask.isOn(mask, it.prayer) }

    /**
     * The notification to arm. An alarm that is due but was never delivered (inexact alarms can be late) is kept,
     * because re-arming from [now] would cancel and lose it.
     */
    fun nextToArm(now: Long, mask: Int, pendingAt: Long, deliveredAt: Long): PrayerMoment? {
        if (pendingAt > deliveredAt && now - pendingAt in 0..NotificationMask.STALE_AFTER_MS) {
            nextNotification(pendingAt - 1, mask)?.takeIf { it.at == pendingAt }?.let { return it }
        }
        return nextNotification(now, mask)
    }
}

object NotificationMask {
    const val ALL = 0b111111

    /** A notification delivered this late (phone was off, clock changed) is stale and not shown. */
    const val STALE_AFTER_MS = 20 * 60_000L

    fun isOn(mask: Int, prayer: Prayer) = mask and (1 shl prayer.ordinal) != 0

    fun toggle(mask: Int, prayer: Prayer, on: Boolean): Int =
        if (on) mask or (1 shl prayer.ordinal) else mask and (1 shl prayer.ordinal).inv()

    fun shouldShow(mask: Int, prayer: Prayer, scheduledAt: Long, now: Long): Boolean =
        isOn(mask, prayer) && now - scheduledAt in -60_000L..STALE_AFTER_MS

    /** Where to continue searching after an alarm fired, so the same moment is never scheduled twice. */
    fun searchFrom(firedAt: Long, now: Long): Long = maxOf(firedAt + 1_000, now)
}
