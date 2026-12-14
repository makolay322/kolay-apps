package io.github.makolay322.prayer

import io.github.makolay322.prayer.domain.AsrSchool
import io.github.makolay322.prayer.domain.CalcMethod
import io.github.makolay322.prayer.domain.Prayer
import io.github.makolay322.prayer.domain.PrayerCalc
import io.github.makolay322.prayer.domain.Schedule
import io.github.makolay322.prayer.domain.NotificationMask
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerCalcTest {
    private val istanbul = ZoneId.of("Europe/Istanbul")

    private fun local(ms: Long, zone: ZoneId): LocalTime = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()

    private fun assertNear(expected: String, actualMs: Long, zone: ZoneId, toleranceMin: Int) {
        val e = LocalTime.parse(expected)
        val a = local(actualMs, zone)
        val diff = abs(e.toSecondOfDay() - a.toSecondOfDay()) / 60
        assertTrue("expected ~$expected but was $a", diff <= toleranceMin)
    }

    @Test
    fun istanbulDecemberTimesAreInPlausibleOrderAndPlace() {
        val t = PrayerCalc.times(41.0082, 28.9784, LocalDate.of(2026, 12, 11), istanbul, CalcMethod.DIYANET, AsrSchool.STANDARD)
        for (i in 1 until t.size) assertTrue("times must be increasing", t[i] > t[i - 1])
        // Istanbul is at 29E but on UTC+3, so solar noon is about 12:58 and winter sunrise is late.
        assertNear("08:12", t[Prayer.SUNRISE.ordinal], istanbul, 6)
        assertNear("12:58", t[Prayer.DHUHR.ordinal], istanbul, 6)
    }

    @Test
    fun meccaSummerNoonIsNearTwelveTwenty() {
        val zone = ZoneId.of("Asia/Riyadh")
        val t = PrayerCalc.times(21.4225, 39.8262, LocalDate.of(2026, 6, 21), zone, CalcMethod.UMM_AL_QURA, AsrSchool.STANDARD)
        assertNear("12:21", t[Prayer.DHUHR.ordinal], zone, 6)
        assertNear("05:39", t[Prayer.SUNRISE.ordinal], zone, 6)
    }

    @Test
    fun hanafiAsrIsLaterThanStandard() {
        val d = LocalDate.of(2026, 7, 1)
        val std = PrayerCalc.times(41.0, 29.0, d, istanbul, CalcMethod.MWL, AsrSchool.STANDARD)
        val han = PrayerCalc.times(41.0, 29.0, d, istanbul, CalcMethod.MWL, AsrSchool.HANAFI)
        assertTrue(han[Prayer.ASR.ordinal] > std[Prayer.ASR.ordinal])
        assertEquals(std[Prayer.DHUHR.ordinal], han[Prayer.DHUHR.ordinal])
    }

    @Test
    fun ummAlQuraIshaIsFixedIntervalAfterMaghrib() {
        val zone = ZoneId.of("Asia/Riyadh")
        val t = PrayerCalc.times(21.4225, 39.8262, LocalDate.of(2026, 6, 21), zone, CalcMethod.UMM_AL_QURA, AsrSchool.STANDARD)
        assertEquals(90 * 60_000L, t[Prayer.ISHA.ordinal] - t[Prayer.MAGHRIB.ordinal])
    }

    @Test
    fun polarSummerDoesNotProduceGarbage() {
        val zone = ZoneId.of("Europe/Oslo")
        val t = PrayerCalc.times(69.65, 18.96, LocalDate.of(2026, 6, 21), zone, CalcMethod.MWL, AsrSchool.STANDARD)
        assertTrue(t.all { it > 0 })
    }

    @Test
    fun methodDefaultsByCountry() {
        assertEquals(CalcMethod.DIYANET, CalcMethod.defaultFor("tr"))
        assertEquals(CalcMethod.UMM_AL_QURA, CalcMethod.defaultFor("SA"))
        assertEquals(CalcMethod.MWL, CalcMethod.defaultFor("DE"))
        assertEquals(AsrSchool.STANDARD, AsrSchool.fromKey("nonsense"))
    }

    @Test
    fun scheduleFindsNextPrayerAcrossMidnight() {
        val schedule = Schedule(istanbul) { d ->
            PrayerCalc.times(41.0082, 28.9784, d, istanbul, CalcMethod.DIYANET, AsrSchool.STANDARD)
        }
        val d = LocalDate.of(2026, 12, 11)
        val day = schedule.day(d)
        val afterIsha = day[Prayer.ISHA.ordinal] + 60_000
        val next = schedule.next(afterIsha)
        assertEquals(Prayer.FAJR, next.prayer)
        assertTrue(next.at > afterIsha)
        val beforeDhuhr = day[Prayer.DHUHR.ordinal] - 60_000
        assertEquals(Prayer.DHUHR, schedule.next(beforeDhuhr).prayer)
    }

    @Test
    fun notificationMaskLogic() {
        val onlyMaghrib = NotificationMask.toggle(0, Prayer.MAGHRIB, true)
        assertTrue(NotificationMask.isOn(onlyMaghrib, Prayer.MAGHRIB))
        assertTrue(!NotificationMask.isOn(onlyMaghrib, Prayer.FAJR))
        val schedule = Schedule(istanbul) { d ->
            PrayerCalc.times(41.0082, 28.9784, d, istanbul, CalcMethod.DIYANET, AsrSchool.STANDARD)
        }
        val now = schedule.day(LocalDate.of(2026, 12, 11))[Prayer.FAJR.ordinal]
        assertEquals(Prayer.MAGHRIB, schedule.nextNotification(now, onlyMaghrib)?.prayer)
        assertNull(schedule.nextNotification(now, 0))
        assertNotNull(schedule.nextNotification(now, NotificationMask.ALL))
        assertTrue(NotificationMask.shouldShow(onlyMaghrib, Prayer.MAGHRIB, 1_000_000, 1_000_000 + 60_000))
        assertTrue(!NotificationMask.shouldShow(onlyMaghrib, Prayer.MAGHRIB, 1_000_000, 1_000_000 + 25 * 60_000))
        assertTrue(!NotificationMask.shouldShow(onlyMaghrib, Prayer.FAJR, 1_000_000, 1_000_000))
    }

    @Test
    fun aDueButUndeliveredNotificationIsNotDropped() {
        val zone = ZoneId.of("Europe/Istanbul")
        val schedule = Schedule(zone) { PrayerCalc.times(41.01, 28.98, it, zone, CalcMethod.DIYANET, AsrSchool.STANDARD) }
        val due = schedule.day(LocalDate.of(2026, 12, 14))[Prayer.DHUHR.ordinal]
        val late = due + 5 * 60_000L
        fun arm(pending: Long, delivered: Long, now: Long = late) =
            schedule.nextToArm(now, NotificationMask.ALL, pending, delivered)!!.at
        assertEquals(due, arm(pending = due, delivered = 0))
        assertTrue(arm(pending = due, delivered = due) > late)
        assertTrue(arm(pending = 0, delivered = 0) > late)
        assertTrue(arm(pending = due, delivered = 0, now = due + 60 * 60_000L) > due)
        // A time that no longer exists in the table (place or method changed) is not replayed.
        assertTrue(arm(pending = due + 60_000L, delivered = 0) > late)
    }

    @Test
    fun widgetTableStaysOnTheEveningWhenIshaFallsAfterMidnight() {
        val zone = ZoneId.of("UTC")
        // Synthetic high-latitude day: Isha at 00:30 of the following calendar day.
        val hours = doubleArrayOf(2.0, 4.0, 12.0, 15.0, 22.0, 24.5)
        val schedule = Schedule(zone) { d ->
            val start = d.atStartOfDay(zone).toInstant().toEpochMilli()
            LongArray(6) { start + (hours[it] * 3_600_000).toLong() }
        }
        val d = LocalDate.of(2026, 6, 20)
        val ishaD = schedule.day(d)[Prayer.ISHA.ordinal]
        // 23:00 on D and 00:10 on D+1: next is D's Isha, so the widget shows D's table.
        for (now in listOf(ishaD - 90 * 60_000L, ishaD - 20 * 60_000L)) {
            assertEquals(Prayer.ISHA, schedule.next(now).prayer)
            assertEquals(ishaD, schedule.next(now).at)
            assertEquals(d, schedule.nextDay(now))
        }
        // After that Isha, the next is D+1's Fajr and its table.
        assertEquals(Prayer.FAJR, schedule.next(ishaD + 60_000).prayer)
        assertEquals(d.plusDays(1), schedule.nextDay(ishaD + 60_000))
    }
}
