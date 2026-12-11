package io.github.makolay322.prayer.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.tan

enum class Prayer { FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA }

/**
 * Twilight angles per calculation authority. [ishaIntervalMin] > 0 means Isha is a fixed interval after Maghrib.
 * [tuneMin] are per-prayer safety margins in minutes (only the Diyanet calendar uses them).
 */
enum class CalcMethod(
    val key: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaIntervalMin: Int = 0,
    val tuneMin: List<Int> = listOf(0, 0, 0, 0, 0, 0),
) {
    DIYANET("diyanet", 18.0, 17.0, tuneMin = listOf(0, -7, 5, 4, 7, 0)),
    MWL("mwl", 18.0, 17.0),
    ISNA("isna", 15.0, 15.0),
    UMM_AL_QURA("ummalqura", 18.5, 0.0, ishaIntervalMin = 90),
    EGYPT("egypt", 19.5, 17.5),
    KARACHI("karachi", 18.0, 18.0);

    companion object {
        fun fromKey(key: String?): CalcMethod? = entries.firstOrNull { it.key == key }

        /** Sensible default for a country (ISO 3166 alpha-2). */
        fun defaultFor(country: String?): CalcMethod = when (country?.uppercase()) {
            "TR" -> DIYANET
            "SA" -> UMM_AL_QURA
            "US", "CA" -> ISNA
            "EG", "SD", "LY" -> EGYPT
            "PK", "IN", "BD", "AF" -> KARACHI
            else -> MWL
        }
    }
}

/** Asr starts when a shadow is [factor] times the object's length (plus its noon shadow). */
enum class AsrSchool(val key: String, val factor: Int) {
    STANDARD("standard", 1),
    HANAFI("hanafi", 2);

    companion object {
        fun fromKey(key: String?): AsrSchool = entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

/**
 * Astronomical prayer times (the usual solar-position method), fully offline.
 * At high latitudes, where the twilight angle is never reached (or lies unreasonably far from sunrise/sunset),
 * Fajr and Isha fall back to the angle-based portion of the night. Where the sun does not rise or set at all
 * (polar day/night), the day is computed for latitude 48.5 on the same meridian.
 */
object PrayerCalc {
    private const val SUN_ANGLE = 0.833
    private const val POLAR_FALLBACK_LAT = 48.5

    /** Returns six epoch-millisecond instants, indexed by [Prayer.ordinal], rounded to the nearest minute. */
    fun times(
        lat: Double,
        lon: Double,
        date: LocalDate,
        zone: ZoneId,
        method: CalcMethod,
        asr: AsrSchool,
    ): LongArray {
        val jd = date.toEpochDay() + 2440587.5 - lon / (15.0 * 24.0)
        var useLat = lat
        var hours = solve(useLat, jd, method, asr)
        if (hours[Prayer.SUNRISE.ordinal].isNaN() || hours[Prayer.MAGHRIB.ordinal].isNaN()) {
            useLat = if (lat < 0) -POLAR_FALLBACK_LAT else POLAR_FALLBACK_LAT
            hours = solve(useLat, jd, method, asr)
        }
        // Local solar hours -> UTC hours.
        val h = DoubleArray(6) { hours[it] - lon / 15.0 }
        highLatitudes(h, method)
        if (method.ishaIntervalMin > 0) {
            val ramadan = HijrahDate.from(date).get(ChronoField.MONTH_OF_YEAR) == 9
            val interval = if (ramadan) 120 else method.ishaIntervalMin
            h[Prayer.ISHA.ordinal] = h[Prayer.MAGHRIB.ordinal] + interval / 60.0
        }
        val utcMidnight = date.toEpochDay() * 86_400_000L
        // Keep every instant on the requested *local* day for zones far from their solar meridian (e.g. UTC+13/+14).
        val noonGuess = utcMidnight + (h[Prayer.DHUHR.ordinal] * 3_600_000).roundToLong()
        val localNoonDate = java.time.Instant.ofEpochMilli(noonGuess).atZone(zone).toLocalDate()
        val dayShift = (date.toEpochDay() - localNoonDate.toEpochDay()) * 86_400_000L
        return LongArray(6) {
            val ms = utcMidnight + dayShift + ((h[it] + method.tuneMin[it] / 60.0) * 3_600_000).roundToLong()
            Math.floorDiv(ms + 30_000, 60_000L) * 60_000L
        }
    }

    private fun solve(lat: Double, jd: Double, method: CalcMethod, asr: AsrSchool): DoubleArray {
        val seed = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        var r = compute(lat, jd, DoubleArray(6) { seed[it] / 24.0 }, method, asr)
        // Second pass refines the solar position at the first estimate.
        r = compute(lat, jd, DoubleArray(6) { (if (r[it].isNaN()) seed[it] else r[it]) / 24.0 }, method, asr)
        return r
    }

    private fun compute(lat: Double, jd: Double, t: DoubleArray, m: CalcMethod, asr: AsrSchool): DoubleArray =
        doubleArrayOf(
            angleTime(lat, jd, m.fajrAngle, t[0], before = true),
            angleTime(lat, jd, SUN_ANGLE, t[1], before = true),
            midDay(jd, t[2]),
            asrTime(lat, jd, asr.factor, t[3]),
            angleTime(lat, jd, SUN_ANGLE, t[4], before = false),
            angleTime(lat, jd, if (m.ishaIntervalMin > 0) SUN_ANGLE else m.ishaAngle, t[5], before = false),
        )

    /** Equation of time (hours) and declination (degrees). */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = Math.toDegrees(atan2(cos(e) * sin(l), cos(l))) / 15.0
        return (q / 15.0 - fix(ra, 24.0)) to Math.toDegrees(asin(sin(e) * sin(l)))
    }

    private fun midDay(jd: Double, t: Double) = fix(12 - sun(jd + t).first, 24.0)

    private fun angleTime(lat: Double, jd: Double, angle: Double, t: Double, before: Boolean): Double {
        val decl = sun(jd + t).second
        val noon = midDay(jd, t)
        val x = (-sin(angle) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat))
        val h = Math.toDegrees(acos(x)) / 15.0 // NaN when the sun never reaches that angle
        return noon + if (before) -h else h
    }

    private fun asrTime(lat: Double, jd: Double, factor: Int, t: Double): Double {
        val decl = sun(jd + t).second
        val angle = -Math.toDegrees(atan(1.0 / (factor + tan(Math.toRadians(abs(lat - decl))))))
        return angleTime(lat, jd, angle, t, before = false)
    }

    private fun highLatitudes(h: DoubleArray, m: CalcMethod) {
        val sunrise = h[Prayer.SUNRISE.ordinal]
        val maghrib = h[Prayer.MAGHRIB.ordinal]
        val night = fix(sunrise - maghrib, 24.0)
        val fajrLimit = night * (m.fajrAngle / 60.0)
        val fajr = h[Prayer.FAJR.ordinal]
        if (fajr.isNaN() || fix(sunrise - fajr, 24.0) > fajrLimit) h[Prayer.FAJR.ordinal] = sunrise - fajrLimit
        if (m.ishaIntervalMin == 0) {
            val ishaLimit = night * (m.ishaAngle / 60.0)
            val isha = h[Prayer.ISHA.ordinal]
            if (isha.isNaN() || fix(isha - maghrib, 24.0) > ishaLimit) h[Prayer.ISHA.ordinal] = maghrib + ishaLimit
        }
    }

    private fun sin(d: Double) = kotlin.math.sin(Math.toRadians(d))
    private fun cos(d: Double) = kotlin.math.cos(Math.toRadians(d))
    private fun fix(a: Double, m: Double) = a - m * floor(a / m)
}
