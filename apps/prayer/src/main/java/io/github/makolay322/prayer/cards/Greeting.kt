package io.github.makolay322.prayer.cards

import io.github.makolay322.prayer.domain.HijriCalendar
import java.time.DayOfWeek
import java.time.LocalDate

data class Greeting(val occasion: Occasion, val friday: Boolean)

fun greeting(
    today: LocalDate,
    now: Long,
    fajr: Long,
    maghrib: Long,
    offset: Int,
    showKandil: Boolean,
): Greeting {
    val evening = now >= maghrib
    val friday = today.dayOfWeek == DayOfWeek.FRIDAY ||
        (today.dayOfWeek == DayOfWeek.THURSDAY && evening)
    // The calendar already dates nights to the evening on which they begin.
    val night = when {
        evening -> today
        now < fajr -> today.minusDays(1)
        else -> null
    }
    val kandil = night != null &&
        HijriCalendar.eventsOfYear(HijriCalendar.hijri(night, offset).year, offset, showKandil)
            .any { it.date == night && it.type.night }
    val date = if (evening) today.plusDays(1) else today
    val h = HijriCalendar.hijri(date, offset)
    val occasion = when {
        kandil -> Occasion.KANDIL
        h.month == 10 && h.day <= 3 -> Occasion.EID
        h.month == 12 && h.day in 10..13 -> Occasion.EID
        h.month == 12 && h.day == 9 -> Occasion.EVE
        h.month == 9 && date.plusDays(1) == HijriCalendar.gregorian(h.year, 10, 1, offset) -> Occasion.EVE
        h.month == 9 -> Occasion.RAMADAN
        friday -> Occasion.FRIDAY
        else -> Occasion.GENERAL
    }
    return Greeting(occasion, friday)
}
