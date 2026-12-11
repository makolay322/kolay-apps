package io.github.makolay322.prayer.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.TemporalAdjusters

/**
 * [night] events are shown on the civil date whose evening starts them (the Islamic day begins at sunset).
 * [kandil] events are not observed in every tradition and can be switched off.
 */
enum class SpecialDayType(val night: Boolean = false, val kandil: Boolean = false) {
    NEW_YEAR,
    ASHURA,
    MAWLID(night = true, kandil = true),
    THREE_MONTHS,
    RAGHAIB(night = true, kandil = true),
    MIRAJ(night = true, kandil = true),
    BARAAH(night = true, kandil = true),
    RAMADAN,
    QADR(night = true),
    EID_FITR,
    ARAFAH,
    EID_ADHA,
}

data class SpecialDay(val type: SpecialDayType, val date: LocalDate)

data class HijriDate(val year: Int, val month: Int, val day: Int)

/**
 * Hijri dates from the Umm al-Qura calendar built into Android ([HijrahDate]), shifted by the user's
 * [offset] in days (+1 = local sighting is one day later than Umm al-Qura).
 */
object HijriCalendar {
    const val MIN_OFFSET = -2
    const val MAX_OFFSET = 2

    fun hijri(date: LocalDate, offset: Int): HijriDate {
        val h = HijrahDate.from(date.minusDays(offset.toLong()))
        return HijriDate(
            h.get(ChronoField.YEAR),
            h.get(ChronoField.MONTH_OF_YEAR),
            h.get(ChronoField.DAY_OF_MONTH),
        )
    }

    fun gregorian(year: Int, month: Int, day: Int, offset: Int): LocalDate =
        LocalDate.from(HijrahDate.of(year, month, day)).plusDays(offset.toLong())

    /** All events of one Hijri year, in date order. */
    fun eventsOfYear(year: Int, offset: Int, includeKandil: Boolean): List<SpecialDay> {
        fun day(m: Int, d: Int) = gregorian(year, m, d, offset)
        fun eve(m: Int, d: Int) = day(m, d).minusDays(1)
        val firstFridayOfRajab = day(7, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))
        return listOf(
            SpecialDay(SpecialDayType.NEW_YEAR, day(1, 1)),
            SpecialDay(SpecialDayType.ASHURA, day(1, 10)),
            SpecialDay(SpecialDayType.MAWLID, eve(3, 12)),
            SpecialDay(SpecialDayType.THREE_MONTHS, day(7, 1)),
            SpecialDay(SpecialDayType.RAGHAIB, firstFridayOfRajab.minusDays(1)),
            SpecialDay(SpecialDayType.MIRAJ, eve(7, 27)),
            SpecialDay(SpecialDayType.BARAAH, eve(8, 15)),
            SpecialDay(SpecialDayType.RAMADAN, day(9, 1)),
            SpecialDay(SpecialDayType.QADR, eve(9, 27)),
            SpecialDay(SpecialDayType.EID_FITR, day(10, 1)),
            SpecialDay(SpecialDayType.ARAFAH, day(12, 9)),
            SpecialDay(SpecialDayType.EID_ADHA, day(12, 10)),
        )
            .filter { includeKandil || !it.type.kandil }
            .sortedBy { it.date }
    }

    /** Events from [from] (inclusive) for the following twelve months. */
    fun upcoming(from: LocalDate, offset: Int, includeKandil: Boolean): List<SpecialDay> {
        val year = hijri(from, offset).year
        val end = from.plusDays(370)
        return (year..year + 2)
            .flatMap { eventsOfYear(it, offset, includeKandil) }
            .filter { it.date >= from && it.date < end }
            .sortedBy { it.date }
    }

    fun next(from: LocalDate, offset: Int, includeKandil: Boolean): SpecialDay? =
        upcoming(from, offset, includeKandil).firstOrNull()
}
