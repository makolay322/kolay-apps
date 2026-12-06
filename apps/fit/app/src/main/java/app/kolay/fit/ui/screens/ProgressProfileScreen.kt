package app.kolay.fit.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.domain.GamificationEngine
import app.kolay.fit.domain.StatsCalculator
import app.kolay.fit.model.ActivityLevel
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppState
import app.kolay.fit.model.AppThemeMode
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.FitnessGoal
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.Gender
import app.kolay.fit.model.InjuryZone
import app.kolay.fit.model.IntensityLevel
import app.kolay.fit.model.StatsRange
import app.kolay.fit.model.UserProfile
import app.kolay.fit.ui.components.AchievementMedallion
import app.kolay.fit.ui.components.ActivityHeatmapGrid
import app.kolay.fit.ui.components.FitCard
import app.kolay.fit.ui.components.LanguagePill
import app.kolay.fit.ui.components.SelectableChip
import app.kolay.fit.ui.components.StreakFlameVisual
import app.kolay.fit.ui.components.ThemeSelectorRow
import app.kolay.fit.ui.components.WeeklyBarChart
import app.kolay.fit.ui.components.WeightLineChart
import app.kolay.fit.ui.i18n.LocalLang
import app.kolay.fit.ui.i18n.LocalStrings
import app.kolay.fit.ui.i18n.label
import app.kolay.fit.ui.theme.LocalFitColors
import app.kolay.fit.ui.theme.tabular
import app.kolay.fit.update.AppUpdater
import kotlin.math.roundToInt

private enum class ResetKind { WORKOUT, NUTRITION, ALL }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProgressProfileScreen(
    state: AppState,
    todayIso: String,
    onBuyFreeze: () -> Boolean,
    onLogWeight: (Float) -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onUpdateReminders: (Boolean, Int, Int, Boolean) -> Unit,
    onSendTestNotification: () -> Boolean,
    onUpdateProfile: (UserProfile, Boolean) -> Unit,
    onToggleExcludeExercise: (String) -> Unit,
    onResetWorkout: () -> Unit,
    onResetNutrition: () -> Unit,
    onResetAll: () -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current
    val context = LocalContext.current

    var subTab by remember { mutableIntStateOf(0) } // 0 = Stats, 1 = Badges, 2 = Settings
    var statsRange by remember { mutableStateOf(StatsRange.DAYS_30) }
    var badgeFilter by remember { mutableIntStateOf(0) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var showWeightDialog by remember { mutableStateOf(false) }
    var pendingReset by remember { mutableStateOf<ResetKind?>(null) }
    var notifFeedback by remember { mutableStateOf<String?>(null) }
    var updateFeedback by remember { mutableStateOf<String?>(null) }
    var checkingUpdates by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSendTestNotification()
            notifFeedback = s.feedbackSaved
        } else {
            notifFeedback = s.notifPermissionNeeded
        }
    }

    val gam = state.gamification
    val level = GamificationEngine.levelFromXp(gam.totalXp)
    val rank = GamificationEngine.rankTitle(level).text(lang)
    val xpFrac = GamificationEngine.xpProgressFraction(gam.totalXp)
    val (_, nextLevelXp) = GamificationEngine.xpBoundsForLevel(level)

    val periodStats = remember(state, statsRange, todayIso, lang) {
        StatsCalculator.calculate(state, statsRange, todayIso, lang)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 3 Segmented Sub-tabs: Stats | Badges | Settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectableChip(s.tabStats, subTab == 0, { subTab = 0 }, Modifier.weight(1f))
            SelectableChip(s.tabBadges, subTab == 1, { subTab = 1 }, Modifier.weight(1f))
            SelectableChip(s.tabSettings, subTab == 2, { subTab = 2 }, Modifier.weight(1f))
        }

        when (subTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Rank & Streak Hero
                    item {
                        FitCard(highlighted = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${s.levelLabel} $level · $rank", style = MaterialTheme.typography.headlineSmall, color = colors.ink)
                                    Text("${gam.totalXp} / $nextLevelXp XP", style = MaterialTheme.typography.labelLarge.tabular(), color = colors.accent)
                                }
                                StreakFlameVisual(active = gam.currentStreak > 0, size = 38.dp)
                            }
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { xpFrac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = colors.accent,
                                trackColor = colors.well
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                StatCell("${gam.currentStreak} ${s.daysUnit}", s.streakLabel)
                                StatCell("${gam.longestStreak} ${s.daysUnit}", s.bestStreakLabel)
                                StatCell("${state.workoutLogs.size}", s.totalWorkoutsLabel)
                                StatCell("${gam.streakFreezes}/3", s.freezeLabel)
                            }
                        }
                    }

                    // Range Selector (7 Days | 30 Days | All Time)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatsRange.entries.forEach { rng ->
                                SelectableChip(
                                    label = rng.label(lang),
                                    selected = statsRange == rng,
                                    onClick = { statsRange = rng },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 6 Multi-Period KPI Cards
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiCard("${periodStats.workoutsCount}", s.totalWorkoutsLabel, Modifier.weight(1f))
                                KpiCard("${periodStats.totalMinutes} ${s.minUnit}", s.totalMinutesLabel, Modifier.weight(1f))
                                KpiCard("${periodStats.totalSets}", s.totalSetsLabel, Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiCard("${periodStats.totalCaloriesBurned} kcal", s.totalBurnedLabel, Modifier.weight(1f))
                                KpiCard("${periodStats.avgWorkoutMinutes} ${s.minUnit}", s.avgDurationLabel, Modifier.weight(1f))
                                KpiCard("${periodStats.proteinHitDays} ${s.daysUnit}", s.proteinHitDaysLabel, Modifier.weight(1f))
                            }
                        }
                    }

                    // 35-Day Heatmap
                    item {
                        FitCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(s.heatmapTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Text(
                                    text = "${s.heatmapLegendLow} · ${s.heatmapLegendHigh}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.ink3
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            ActivityHeatmapGrid(days = periodStats.heatmapDays)
                        }
                    }

                    // 8-Week Workout Frequency
                    item {
                        FitCard {
                            Text(s.weeklyFreqTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(10.dp))
                            WeeklyBarChart(
                                values = periodStats.weeklyWorkouts,
                                targetValue = state.profile.daysPerWeek,
                                barColor = colors.accent
                            )
                        }
                    }

                    // Focus Distribution
                    if (periodStats.focusCounts.isNotEmpty()) {
                        item {
                            val maxFocus = periodStats.focusCounts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
                            FitCard {
                                Text(s.focusDistTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Spacer(Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    periodStats.focusCounts.entries
                                        .sortedByDescending { it.value }
                                        .forEach { (focus, cnt) ->
                                            Column {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(focus.label(lang), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                                                    Text("$cnt", style = MaterialTheme.typography.labelLarge.tabular(), color = colors.accent)
                                                }
                                                Spacer(Modifier.height(3.dp))
                                                LinearProgressIndicator(
                                                    progress = { cnt.toFloat() / maxFocus },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .clip(RoundedCornerShape(999.dp)),
                                                    color = colors.info,
                                                    trackColor = colors.well
                                                )
                                            }
                                        }
                                }
                            }
                        }
                    }

                    // Weight Progress Chart + Log Weight
                    item {
                        FitCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(s.weightTrackerTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                TextButton(onClick = { showWeightDialog = true }) {
                                    Text(s.logWeightBtn, color = colors.ok, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (state.weightHistory.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                WeightLineChart(entries = state.weightHistory)
                            }
                        }
                    }

                    // Recent Workout History
                    item {
                        FitCard {
                            Text(s.recentWorkoutsTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(8.dp))
                            if (state.workoutLogs.isEmpty()) {
                                Text(s.noWorkoutsYet, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    state.workoutLogs.takeLast(12).reversed().forEach { log ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = log.programDayTitle.text(lang),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.ink,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${log.dateIso} · ${log.durationMinutes} ${s.minUnit} · ${log.totalSets} ${s.setsLabel}",
                                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                                    color = colors.ink2
                                                )
                                            }
                                            Text(
                                                text = "+${log.xpEarned} XP",
                                                style = MaterialTheme.typography.labelLarge.tabular(),
                                                color = colors.ok
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }

            1 -> {
                val filteredBadges = remember(badgeFilter, gam.unlockedAchievements) {
                    GamificationEngine.allAchievements.filter { b ->
                        val unlocked = b.id in gam.unlockedAchievements
                        when (badgeFilter) {
                            1 -> unlocked
                            2 -> !unlocked
                            else -> true
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        FitCard(highlighted = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(s.freezeLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                    Text("${gam.streakFreezes}/3 · ${gam.totalXp} XP", style = MaterialTheme.typography.bodySmall.tabular(), color = colors.ink2)
                                }
                                Icon(Icons.Rounded.AcUnit, contentDescription = null, tint = colors.info, modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            val canBuy = gam.streakFreezes < 3 && gam.totalXp >= 250
                            OutlinedButton(
                                onClick = { onBuyFreeze() },
                                enabled = canBuy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(colors.buttonRadius)
                            ) {
                                Text(
                                    when {
                                        gam.streakFreezes >= 3 -> s.freezeMaxReached
                                        gam.totalXp < 250 -> s.freezeNotEnoughXp
                                        else -> s.buyFreezeBtn
                                    }
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.achievementsTitle, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                            Text("${gam.unlockedAchievements.size}/${GamificationEngine.allAchievements.size}", style = MaterialTheme.typography.labelLarge.tabular(), color = colors.accent)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectableChip(s.filterAll, badgeFilter == 0, { badgeFilter = 0 }, Modifier.weight(1f))
                            SelectableChip(s.filterUnlocked, badgeFilter == 1, { badgeFilter = 1 }, Modifier.weight(1f))
                            SelectableChip(s.filterLocked, badgeFilter == 2, { badgeFilter = 2 }, Modifier.weight(1f))
                        }
                    }

                    items(filteredBadges, key = { it.id }) { badge ->
                        val unlockedDate = gam.unlockedAchievements[badge.id]
                        val unlocked = unlockedDate != null
                        val currentVal = badge.progressProvider(state).coerceAtMost(badge.targetValue)
                        val progress = (currentVal.toFloat() / badge.targetValue.coerceAtLeast(1)).coerceIn(0f, 1f)

                        FitCard(highlighted = unlocked) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AchievementMedallion(category = badge.category, unlocked = unlocked, size = 50.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(badge.title.text(lang), style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                        Text(
                                            text = "+${badge.xpReward} XP",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = if (unlocked) colors.ok else colors.ink3
                                        )
                                    }
                                    Text(badge.description.text(lang), style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                                    Spacer(Modifier.height(6.dp))
                                    if (unlocked) {
                                        Text(
                                            text = "${s.unlockedOnLabel}: $unlockedDate",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = colors.ok
                                        )
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            LinearProgressIndicator(
                                                progress = { progress },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(999.dp)),
                                                color = colors.accent,
                                                trackColor = colors.well
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "$currentVal/${badge.targetValue}",
                                                style = MaterialTheme.typography.labelMedium.tabular(),
                                                color = colors.ink3
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        FitCard {
                            Text(s.appearanceSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(10.dp))
                            ThemeSelectorRow(current = state.theme, onSelect = onThemeChange)
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(s.languageLabel, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                                LanguagePill(current = state.language, onSelect = onLanguageChange)
                            }
                        }
                    }

                    item {
                        val profile = state.profile
                        FitCard {
                            Text(s.remindersSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(s.dailyReminderToggle, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = profile.reminderEnabled,
                                    onCheckedChange = {
                                        onUpdateReminders(it, profile.reminderHour, profile.reminderMinute, profile.eveningStreakNudgeEnabled)
                                    }
                                )
                            }
                            if (profile.reminderEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(s.reminderTimeLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            val nextH = (profile.reminderHour + 23) % 24
                                            onUpdateReminders(true, nextH, profile.reminderMinute, profile.eveningStreakNudgeEnabled)
                                        }) { Text("−", style = MaterialTheme.typography.titleLarge, color = colors.ink) }
                                        Text(
                                            text = "%02d:%02d".format(profile.reminderHour, profile.reminderMinute),
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            color = colors.accent
                                        )
                                        IconButton(onClick = {
                                            val nextH = (profile.reminderHour + 1) % 24
                                            onUpdateReminders(true, nextH, profile.reminderMinute, profile.eveningStreakNudgeEnabled)
                                        }) { Text("+", style = MaterialTheme.typography.titleLarge, color = colors.ink) }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(s.eveningStreakNudgeToggle, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = profile.eveningStreakNudgeEnabled,
                                    onCheckedChange = {
                                        onUpdateReminders(profile.reminderEnabled, profile.reminderHour, profile.reminderMinute, it)
                                    }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        val ok = onSendTestNotification()
                                        notifFeedback = if (ok) s.feedbackSaved else s.notifPermissionNeeded
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(colors.buttonRadius)
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.sendTestNotifBtn)
                            }
                            notifFeedback?.let { msg ->
                                Spacer(Modifier.height(4.dp))
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = colors.info)
                            }
                        }
                    }

                    // Profile, Injuries & Equipment Editor
                    item {
                        FitCard {
                            Text(s.profileEditSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${state.profile.age} · %.1f kg · ${state.profile.heightCm} cm · ${state.profile.goal.label(lang)}".format(state.profile.weightKg),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink2
                            )
                            if (state.profile.injuryZones.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = state.profile.injuryZones.joinToString(", ") { it.label(lang) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.warn
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { showProfileEditor = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(colors.buttonRadius),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                )
                            ) {
                                Text(s.editProfileBtn, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Excluded Exercises Manager
                    item {
                        val excludedList = remember(state.profile.excludedExerciseIds) {
                            state.profile.excludedExerciseIds.mapNotNull { ExerciseCatalog.findById(it) }
                        }
                        FitCard {
                            Text(s.excludedManagerTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(6.dp))
                            if (excludedList.isEmpty()) {
                                Text(s.excludedEmptyNote, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    excludedList.forEach { ex ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(ex.name.text(lang), style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                                            TextButton(onClick = { onToggleExcludeExercise(ex.id) }) {
                                                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(s.restoreExerciseBtn, color = colors.ok)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // App Updates
                    item {
                        val installedVer = remember { AppUpdater.installedVersionName(context) }
                        val installedVc = remember { AppUpdater.installedVersionCode(context) }
                        FitCard {
                            Text(s.updatesSection, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${s.installedVersionLabel}: v$installedVer ($installedVc)",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = colors.ink2
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    val act = tailActivity(context) ?: return@OutlinedButton
                                    checkingUpdates = true
                                    updateFeedback = s.checkingUpdates
                                    AppUpdater.check(act, force = true) { msg ->
                                        checkingUpdates = false
                                        if (msg.isNotBlank()) updateFeedback = msg
                                    }
                                },
                                enabled = !checkingUpdates,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(colors.buttonRadius)
                            ) {
                                Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (checkingUpdates) s.checkingUpdates else s.checkUpdatesBtn)
                            }
                            updateFeedback?.let { msg ->
                                Spacer(Modifier.height(6.dp))
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = colors.info)
                            }
                        }
                    }

                    // Data & Progress Reset
                    item {
                        FitCard {
                            Text(s.resetSectionTitle, style = MaterialTheme.typography.titleMedium, color = colors.danger)
                            Spacer(Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { pendingReset = ResetKind.WORKOUT },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(colors.buttonRadius)
                                ) {
                                    Text(s.resetWorkoutProgressBtn, color = colors.warn)
                                }
                                OutlinedButton(
                                    onClick = { pendingReset = ResetKind.NUTRITION },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(colors.buttonRadius)
                                ) {
                                    Text(s.resetNutritionBtn, color = colors.warn)
                                }
                                OutlinedButton(
                                    onClick = { pendingReset = ResetKind.ALL },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(colors.buttonRadius)
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.resetAllBtn, color = colors.danger)
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showWeightDialog) {
        var weightStr by remember { mutableStateOf("%.1f".format(state.profile.weightKg)) }
        AlertDialog(
            onDismissRequest = { showWeightDialog = false },
            containerColor = colors.surface,
            title = { Text(s.weightTrackerTitle, color = colors.ink) },
            text = {
                OutlinedTextField(
                    value = weightStr,
                    onValueChange = { v ->
                        val cleaned = v.replace(',', '.')
                        if (cleaned.count { it == '.' } <= 1 && cleaned.all { it.isDigit() || it == '.' }) {
                            weightStr = cleaned.take(5)
                        }
                    },
                    label = { Text(s.weightKgLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    weightStr.toFloatOrNull()?.let { onLogWeight(it) }
                    showWeightDialog = false
                }) {
                    Text(s.saveBtn, color = colors.ok)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWeightDialog = false }) {
                    Text(s.cancelBtn, color = colors.ink2)
                }
            }
        )
    }

    pendingReset?.let { kind ->
        val (title, body) = when (kind) {
            ResetKind.WORKOUT -> s.resetWorkoutProgressBtn to s.resetWorkoutConfirm
            ResetKind.NUTRITION -> s.resetNutritionBtn to s.resetNutritionConfirm
            ResetKind.ALL -> s.resetAllBtn to s.resetAllConfirm
        }
        AlertDialog(
            onDismissRequest = { pendingReset = null },
            containerColor = colors.surface,
            title = { Text(title, color = colors.danger) },
            text = { Text(body, color = colors.ink2) },
            confirmButton = {
                TextButton(onClick = {
                    when (kind) {
                        ResetKind.WORKOUT -> onResetWorkout()
                        ResetKind.NUTRITION -> onResetNutrition()
                        ResetKind.ALL -> onResetAll()
                    }
                    pendingReset = null
                }) {
                    Text(s.confirmResetAction, color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingReset = null }) {
                    Text(s.cancelBtn, color = colors.ink2)
                }
            }
        )
    }

    if (showProfileEditor) {
        var draft by remember(state.profile) { mutableStateOf(state.profile) }
        ModalBottomSheet(
            onDismissRequest = { showProfileEditor = false },
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(s.editProfileBtn, style = MaterialTheme.typography.headlineSmall, color = colors.ink)

                Text("${s.ageLabel}: ${draft.age}", style = MaterialTheme.typography.bodyLarge.tabular(), color = colors.ink)
                Slider(value = draft.age.toFloat(), onValueChange = { draft = draft.copy(age = it.roundToInt()) }, valueRange = 15f..80f)

                Text("${s.weightKgLabel}: ${draft.weightKg.toInt()} kg", style = MaterialTheme.typography.bodyLarge.tabular(), color = colors.ink)
                Slider(value = draft.weightKg, onValueChange = { draft = draft.copy(weightKg = it.roundToInt().toFloat()) }, valueRange = 40f..160f)

                Text("${s.heightCmLabel}: ${draft.heightCm} cm", style = MaterialTheme.typography.bodyLarge.tabular(), color = colors.ink)
                Slider(value = draft.heightCm.toFloat(), onValueChange = { draft = draft.copy(heightCm = it.roundToInt()) }, valueRange = 140f..215f)

                Text(s.genderLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Gender.entries.forEach { g ->
                        SelectableChip(g.label(lang), draft.gender == g, { draft = draft.copy(gender = g) }, Modifier.weight(1f))
                    }
                }

                Text(s.goalLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FitnessGoal.entries.forEach { g ->
                        SelectableChip(g.label(lang), draft.goal == g, { draft = draft.copy(goal = g) })
                    }
                }

                Text(s.activityLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActivityLevel.entries.forEach { act ->
                        SelectableChip(act.label(lang), draft.activityLevel == act, { draft = draft.copy(activityLevel = act) })
                    }
                }

                Text(s.intensityLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntensityLevel.entries.forEach { lvl ->
                        SelectableChip(lvl.label(lang), draft.experienceLevel == lvl, { draft = draft.copy(experienceLevel = lvl) }, Modifier.weight(1f))
                    }
                }

                Text(s.equipmentLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Equipment.entries.forEach { eq ->
                        val sel = eq in draft.equipment
                        SelectableChip(eq.label(lang), sel, {
                            val next = draft.equipment.toMutableSet()
                            if (sel && next.size > 1) next.remove(eq) else next.add(eq)
                            draft = draft.copy(equipment = next)
                        })
                    }
                }

                Text(s.focusAreasLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusArea.entries.forEach { f ->
                        val sel = f in draft.focusAreas
                        SelectableChip(f.label(lang), sel, {
                            val next = draft.focusAreas.toMutableSet()
                            if (sel && next.size > 1) next.remove(f) else next.add(f)
                            draft = draft.copy(focusAreas = next)
                        })
                    }
                }

                Text(s.injuryZonesLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InjuryZone.entries.forEach { zone ->
                        val sel = zone in draft.injuryZones
                        SelectableChip(zone.label(lang), sel, {
                            val next = draft.injuryZones.toMutableSet()
                            if (sel) next.remove(zone) else next.add(zone)
                            draft = draft.copy(injuryZones = next)
                        })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.includeCardioToggle, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                    Switch(checked = draft.includeCardio, onCheckedChange = { draft = draft.copy(includeCardio = it) })
                }

                Text(s.daysPerWeekLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (2..6).forEach { d ->
                        SelectableChip("$d", draft.daysPerWeek == d, { draft = draft.copy(daysPerWeek = d) }, Modifier.weight(1f))
                    }
                }

                Text(s.sessionDurationLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45, 60).forEach { m ->
                        SelectableChip("$m ${s.minutesShort}", draft.sessionMinutes == m, { draft = draft.copy(sessionMinutes = m) }, Modifier.weight(1f))
                    }
                }

                Text(s.programLengthLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4, 8, 12, 0).forEach { w ->
                        val lbl = if (w == 0) s.continuousOption else "$w ${s.weeksOptionSuffix}"
                        SelectableChip(lbl, draft.programWeeks == w, { draft = draft.copy(programWeeks = w) })
                    }
                }

                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        onUpdateProfile(draft, true)
                        showProfileEditor = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(colors.buttonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text(s.saveAndUpdatePlan, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    val colors = LocalFitColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), color = colors.ink, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
    }
}

@Composable
private fun KpiCard(value: String, label: String, modifier: Modifier = Modifier) {
    val colors = LocalFitColors.current
    FitCard(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge.tabular(), color = colors.accent, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private tailrec fun tailActivity(context: android.content.Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> tailActivity(context.baseContext)
    else -> null
}
