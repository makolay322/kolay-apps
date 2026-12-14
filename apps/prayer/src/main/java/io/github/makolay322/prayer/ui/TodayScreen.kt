package io.github.makolay322.prayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.PrayerSettings
import io.github.makolay322.prayer.domain.Hadith
import io.github.makolay322.prayer.domain.HijriCalendar
import io.github.makolay322.prayer.domain.NotificationMask
import io.github.makolay322.prayer.domain.Prayer
import io.github.makolay322.prayer.domain.SpecialDay
import io.github.makolay322.prayer.notify.Alarms
import io.github.makolay322.prayer.notify.prayerName
import java.time.Instant
import java.time.temporal.ChronoUnit

data class TodayActions(
    val chooseLocation: () -> Unit,
    val useMyLocation: () -> Unit,
    val toggleNotification: (Prayer, Boolean) -> Unit,
    val allowNotifications: () -> Unit,
    val allowExactAlarms: () -> Unit,
    val openQibla: () -> Unit,
    val openDays: () -> Unit,
    val makeCard: (Hadith) -> Unit,
)

@Composable
fun TodayScreen(
    settings: PrayerSettings,
    now: Long,
    hadith: Hadith?,
    notificationsBlocked: Boolean,
    exactBlocked: Boolean,
    locating: Boolean,
    actions: TodayActions,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    val context = LocalContext.current
    val zone = settings.zoneId
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    // The zone is part of the key: it follows the phone when travelling.
    val schedule = remember(settings, zone) { settings.schedule() }
    val upcoming = remember(today, settings.hijriOffset, settings.showKandil) {
        HijriCalendar.next(today, settings.hijriOffset, settings.showKandil)
    }

    Page(title = stringResource(R.string.nav_today), modifier = modifier) {
        Column(Modifier.padding(start = 4.dp)) {
            Text(formatDate(today), style = MaterialTheme.typography.bodyLarge, color = k.ink2)
            Text(formatHijri(HijriCalendar.hijri(today, settings.hijriOffset)), style = MaterialTheme.typography.bodyMedium, color = k.ink3)
        }

        if (schedule == null) {
            KolayCard {
                KolayEmptyState(
                    icon = KolayIcons.Pin,
                    title = stringResource(R.string.location_needed_title),
                    message = stringResource(R.string.location_needed_body),
                    actionLabel = stringResource(if (locating) R.string.location_searching else R.string.location_use_mine),
                    onAction = actions.useMyLocation,
                )
                KolayTonalButton(
                    text = stringResource(R.string.location_choose_city),
                    icon = KolayIcons.Search,
                    onClick = actions.chooseLocation,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        } else {
            val next = schedule.next(now)
            val times = schedule.day(today)
            val minutes = ((next.at - now + 59_999) / 60_000).toInt()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(k.primarySoft)
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = actions.chooseLocation)
                        .defaultMinSize(minHeight = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    KolayIcon(KolayIcons.Pin, contentDescription = null, size = 16.dp, tint = k.onPrimarySoft)
                    Text(
                        settings.place?.name?.ifBlank { null } ?: stringResource(R.string.location_saved),
                        style = MaterialTheme.typography.labelMedium,
                        color = k.onPrimarySoft,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(prayerName(next.prayer)),
                    style = MaterialTheme.typography.titleLarge,
                    color = k.onPrimarySoft,
                )
                Text(
                    Alarms.clock(context, next.at, zone.id),
                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                    color = k.onPrimarySoft,
                )
                Text(
                    if (minutes >= 60) stringResource(R.string.countdown_hm, minutes / 60, minutes % 60)
                    else stringResource(R.string.countdown_m, minutes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = k.onPrimarySoft,
                )
            }

            KolayCard(padding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                Prayer.entries.forEach { prayer ->
                    val at = times[prayer.ordinal]
                    val isNext = next.prayer == prayer && next.at == at
                    val on = NotificationMask.isOn(settings.notifyMask, prayer)
                    val name = stringResource(prayerName(prayer))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isNext) k.surface2 else k.surface)
                            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                            fontFeatureSettings = "tnum",
                        )
                        val color = if (at <= now && !isNext) k.ink3 else k.ink
                        Text(name, style = style, color = color, modifier = Modifier.weight(1f))
                        Text(Alarms.clock(context, at, zone.id), style = style, color = color)
                        IconTap(
                            icon = KolayIcons.Bell,
                            description = stringResource(if (on) R.string.notify_off_for else R.string.notify_on_for, name),
                            onClick = { actions.toggleNotification(prayer, !on) },
                            active = on,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.method_line, stringResource(methodName(settings.effectiveMethod))),
                style = MaterialTheme.typography.bodySmall,
                color = k.ink3,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        if (settings.notifyMask != 0 && notificationsBlocked) {
            Notice(
                stringResource(R.string.notify_blocked),
                icon = KolayIcons.Warning,
                warning = true,
                actionLabel = stringResource(R.string.action_allow),
                onAction = actions.allowNotifications,
            )
        } else if (settings.notifyMask != 0 && exactBlocked) {
            Notice(
                stringResource(R.string.exact_blocked),
                icon = KolayIcons.Warning,
                warning = true,
                actionLabel = stringResource(R.string.action_allow),
                onAction = actions.allowExactAlarms,
            )
        }

        if (upcoming != null) UpcomingCard(upcoming, today.until(upcoming.date, ChronoUnit.DAYS).toInt(), actions.openDays)

        KolayListRow(
            title = stringResource(R.string.qibla_title),
            subtitle = stringResource(R.string.qibla_subtitle),
            leadingIcon = KolayIcons.Compass,
            leadingAccent = true,
            onClick = actions.openQibla,
        )

        if (hadith != null) {
            HadithCard(hadith, actions.makeCard, heading = stringResource(R.string.hadith_of_day))
            Text(
                stringResource(R.string.hadith_ai_note),
                style = MaterialTheme.typography.bodySmall,
                color = k.ink3,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
fun whenLabel(day: SpecialDay, daysAway: Int): String = when {
    daysAway == 0 && day.type.night -> stringResource(R.string.when_tonight)
    daysAway == 0 -> stringResource(R.string.when_today)
    daysAway == 1 -> stringResource(R.string.when_tomorrow)
    else -> stringResource(R.string.when_in_days, daysAway)
}

@Composable
private fun UpcomingCard(day: SpecialDay, daysAway: Int, onClick: () -> Unit) {
    val date = formatDate(day.date, java.time.format.FormatStyle.LONG)
    KolayListRow(
        title = stringResource(specialDayName(day.type)),
        subtitle = whenLabel(day, daysAway) + " · " + date,
        leadingIcon = KolayIcons.Calendar,
        leadingAccent = true,
        trailing = {
            KolayIcon(KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = KolayThemeTokens.colors.ink3)
        },
        onClick = onClick,
    )
}
