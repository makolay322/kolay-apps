package io.github.makolay322.prayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.PrayerSettings
import io.github.makolay322.prayer.domain.HijriCalendar
import java.time.LocalDate
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

@Composable
fun DaysScreen(settings: PrayerSettings, today: LocalDate, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val days = remember(today, settings.hijriOffset, settings.showKandil) {
        HijriCalendar.upcoming(today, settings.hijriOffset, settings.showKandil)
    }
    Page(title = stringResource(R.string.days_title), modifier = modifier, onBack = onBack) {
        Notice(stringResource(R.string.days_note))
        days.forEach { day ->
            // For a night, the Hijri date is that of the day it leads into.
            val hijriDay = if (day.type.night) day.date.plusDays(1) else day.date
            val date = formatDate(day.date, FormatStyle.LONG)
            val dateLine = if (day.type.night) stringResource(R.string.days_evening_of, date) else date
            val away = today.until(day.date, ChronoUnit.DAYS).toInt()
            KolayListRow(
                title = stringResource(specialDayName(day.type)),
                subtitle = dateLine + "\n" + formatHijri(HijriCalendar.hijri(hijriDay, settings.hijriOffset)),
                leadingIcon = if (day.type.night) KolayIcons.Moon else KolayIcons.Calendar,
                leadingAccent = away <= 7,
            )
        }
        if (settings.showKandil) Notice(stringResource(R.string.days_kandil_note))
    }
}
