package app.kolay.fit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.domain.GamificationEngine
import app.kolay.fit.domain.NutritionTargets
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppState
import app.kolay.fit.model.DailyQuest
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.ProgressionSuggestion
import app.kolay.fit.model.WorkoutDayPlan
import app.kolay.fit.ui.components.FitCard
import app.kolay.fit.ui.components.ProgressRingCanvas
import app.kolay.fit.ui.components.SelectableChip
import app.kolay.fit.ui.components.StreakFlameVisual
import app.kolay.fit.ui.i18n.LocalLang
import app.kolay.fit.ui.i18n.LocalStrings
import app.kolay.fit.ui.i18n.label
import app.kolay.fit.ui.theme.LocalFitColors
import app.kolay.fit.ui.theme.tabular
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: AppState,
    targets: NutritionTargets,
    quests: List<DailyQuest>,
    nextWorkoutDay: WorkoutDayPlan?,
    todayIso: String,
    onStartWorkout: (WorkoutDayPlan) -> Unit,
    onStartExpress: (FocusArea) -> Unit,
    onApplyOverload: (ProgressionSuggestion) -> Unit,
    onDismissOverload: (String) -> Unit,
    onQuickAddNutrition: (Int, Int, String) -> Unit,
    onOpenNutritionTab: () -> Unit,
    onOpenProgressTab: () -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current

    var showCustomNutritionSheet by remember { mutableStateOf(false) }

    val hour = LocalTime.now().hour
    val greeting = when {
        hour < 12 -> s.goodMorning
        hour < 18 -> s.goodAfternoon
        else -> s.goodEvening
    }
    val displayTitle = if (state.profile.name.isNotBlank()) "$greeting, ${state.profile.name}" else greeting

    val gam = state.gamification
    val level = GamificationEngine.levelFromXp(gam.totalXp)
    val rank = GamificationEngine.rankTitle(level).text(lang)

    val todayDone = state.workoutLogs.any { it.dateIso == todayIso }
    val todayCalories = state.calorieEntries.filter { it.dateIso == todayIso }.sumOf { it.calories }
    val todayProtein = state.calorieEntries.filter { it.dateIso == todayIso }.sumOf { it.proteinGrams }

    val yesterdayIso = LocalDate.now().minusDays(1).toString()
    val rescuedYesterday = gam.lastFreezeUsedDateIso == yesterdayIso

    val coachNote = GamificationEngine.coachMessage(state, targets, todayIso, hour).text(lang)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${s.levelLabel} $level · $rank",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink2
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.line, RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenProgressTab)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StreakFlameVisual(active = gam.currentStreak > 0, size = 20.dp)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${gam.currentStreak}",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = colors.ink,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.accentSoft)
                            .clickable(onClick = onOpenProgressTab)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AcUnit,
                            contentDescription = null,
                            tint = colors.info,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${gam.streakFreezes}",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = colors.ink
                        )
                    }
                }
            }
        }

        if (rescuedYesterday) {
            item {
                FitCard(highlighted = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AcUnit,
                            contentDescription = null,
                            tint = colors.info,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = s.freezeSavedBanner,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink
                        )
                    }
                }
            }
        }

        item {
            val prog = state.activeProgram
            FitCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (todayDone) s.restDayTitle else s.todaysWorkoutTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent
                    )
                    if (prog != null) {
                        val wkText = if (prog.totalWeeks > 0) {
                            "${s.weekLabel} ${prog.currentWeek}/${prog.totalWeeks}"
                        } else {
                            "${s.weekLabel} ${prog.currentWeek} · ${s.continuousPlan}"
                        }
                        Text(
                            text = wkText,
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = colors.ink2
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (todayDone) {
                    Text(
                        text = s.restDaySubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink2
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onStartExpress(FocusArea.MOBILITY) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(colors.buttonRadius)
                        ) {
                            Text(s.quickMobilityCta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onStartExpress(FocusArea.CARDIO) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(colors.buttonRadius)
                        ) {
                            Text(s.quickCardioCta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else if (nextWorkoutDay != null) {
                    Text(
                        text = nextWorkoutDay.title.text(lang),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${nextWorkoutDay.exercises.size} ${s.exercisesCountLabel} · ~${nextWorkoutDay.estimatedMinutes} ${s.minUnit} · ${nextWorkoutDay.focusTag.label(lang)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink2
                    )
                    Spacer(Modifier.height(6.dp))
                    val previewNames = nextWorkoutDay.exercises.take(3).mapNotNull {
                        ExerciseCatalog.findById(it.exerciseId)?.name?.text(lang)
                    }.joinToString(" · ")
                    if (previewNames.isNotEmpty()) {
                        Text(
                            text = previewNames,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.ink3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onStartWorkout(nextWorkoutDay) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(colors.buttonRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(s.startWorkout, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(s.restDaySubtitle, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                }
            }
        }

        val topSuggestion = state.pendingSuggestions.firstOrNull()
        if (topSuggestion != null) {
            item {
                val exName = ExerciseCatalog.findById(topSuggestion.exerciseId)?.name?.text(lang) ?: ""
                FitCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = if (topSuggestion.isDeload) colors.warn else colors.ok,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = s.overloadReadyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = topSuggestion.reason.text(lang),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink2
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(colors.buttonRadius))
                            .background(colors.well)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = exName,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${topSuggestion.summaryBefore} → ${topSuggestion.summaryAfter}",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = if (topSuggestion.isDeload) colors.warn else colors.ok
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApplyOverload(topSuggestion) },
                            modifier = Modifier.weight(1.5f),
                            shape = RoundedCornerShape(colors.buttonRadius),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.ok,
                                contentColor = colors.onAccent
                            )
                        ) {
                            Text(s.overloadApplyBtn, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onDismissOverload(topSuggestion.id) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(colors.buttonRadius)
                        ) {
                            Text(s.overloadLaterBtn)
                        }
                    }
                }
            }
        }

        item {
            val allQuestsDone = quests.isNotEmpty() && quests.all { it.isCompleted }
            FitCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.dailyQuestsTitle, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Text(
                        text = "${quests.count { it.isCompleted }}/${quests.size}",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = if (allQuestsDone) colors.ok else colors.accent
                    )
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    quests.forEach { q ->
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (q.isCompleted) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = colors.ok,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = q.title.text(lang),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "+${q.xpReward} XP",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = if (q.isCompleted) colors.ok else colors.ink3
                                )
                            }
                            Text(
                                text = q.subtitle.text(lang),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink2
                            )
                            Spacer(Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { q.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = if (q.isCompleted) colors.ok else colors.accent,
                                trackColor = colors.well
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (allQuestsDone) s.dailyTrioClaimed else s.dailyTrioBonus,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (allQuestsDone) colors.ok else colors.warn
                )
            }
        }

        // Quick Nutrition Snapshot with flexible inputs
        item {
            FitCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.nutritionSnapshotTitle, style = MaterialTheme.typography.titleLarge, color = colors.ink)
                    Text(
                        text = s.openNutrition,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent,
                        modifier = Modifier.clickable(onClick = onOpenNutritionTab)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProgressRingCanvas(
                        progress = todayCalories.toFloat() / targets.calorieTarget.coerceAtLeast(1),
                        ringColor = colors.accent,
                        trackColor = colors.well,
                        centerTitle = "$todayCalories",
                        centerSubtitle = "/ ${targets.calorieTarget} kcal",
                        size = 104.dp,
                        strokeWidth = 9.dp
                    )
                    ProgressRingCanvas(
                        progress = todayProtein.toFloat() / targets.proteinGrams.coerceAtLeast(1),
                        ringColor = colors.ok,
                        trackColor = colors.well,
                        centerTitle = "${todayProtein}g",
                        centerSubtitle = "/ ${targets.proteinGrams}g",
                        size = 104.dp,
                        strokeWidth = 9.dp
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SelectableChip(
                        label = "+100 kcal",
                        selected = false,
                        onClick = { onQuickAddNutrition(100, 0, "") },
                        modifier = Modifier.weight(1f)
                    )
                    SelectableChip(
                        label = "+10g P",
                        selected = false,
                        onClick = { onQuickAddNutrition(0, 10, "") },
                        modifier = Modifier.weight(0.9f)
                    )
                    SelectableChip(
                        label = "+15g P",
                        selected = false,
                        onClick = { onQuickAddNutrition(0, 15, "") },
                        modifier = Modifier.weight(0.9f)
                    )
                    SelectableChip(
                        label = s.customQuickLogBtn,
                        selected = true,
                        onClick = { showCustomNutritionSheet = true },
                        modifier = Modifier.weight(1.1f)
                    )
                }
            }
        }

        item {
            val locale = if (lang == AppLanguage.TR) Locale("tr", "TR") else Locale.ENGLISH
            val today = LocalDate.now()
            FitCard {
                Text(s.weeklyRhythmTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (offset in 6 downTo 0) {
                        val date = today.minusDays(offset.toLong())
                        val iso = date.toString()
                        val workedOut = state.workoutLogs.any { it.dateIso == iso }
                        val active = iso in gam.activeDates
                        val dayAbbr = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).take(2)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            workedOut -> colors.accent
                                            active -> colors.accentSoft
                                            else -> colors.well
                                        }
                                    )
                                    .border(
                                        width = if (offset == 0) 1.5.dp else 1.dp,
                                        color = if (offset == 0) colors.info else colors.line,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (workedOut) {
                                    Icon(
                                        imageVector = Icons.Rounded.FitnessCenter,
                                        contentDescription = null,
                                        tint = colors.onAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else if (active) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = dayAbbr,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (offset == 0) colors.ink else colors.ink3
                            )
                        }
                    }
                }
            }
        }

        item {
            FitCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.info,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(s.coachCornerTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                }
                Spacer(Modifier.height(6.dp))
                Text(coachNote, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
            }
        }
    }

    if (showCustomNutritionSheet) {
        var calStr by remember { mutableStateOf("") }
        var proStr by remember { mutableStateOf("") }
        var noteStr by remember { mutableStateOf("") }
        var autoKcal by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { showCustomNutritionSheet = false },
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(s.quickAddTitle, style = MaterialTheme.typography.headlineSmall, color = colors.ink)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 10, 15, 20, 30).forEach { g ->
                        SelectableChip(
                            label = "+${g}g",
                            selected = false,
                            onClick = {
                                val kcal = if (autoKcal) g * 4 else 0
                                onQuickAddNutrition(kcal, g, "")
                                showCustomNutritionSheet = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(50, 100, 250, 500).forEach { k ->
                        SelectableChip(
                            label = "+$k",
                            selected = false,
                            onClick = {
                                onQuickAddNutrition(k, 0, "")
                                showCustomNutritionSheet = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = calStr,
                        onValueChange = { v -> calStr = v.filter { it.isDigit() }.take(4) },
                        label = { Text(s.customCaloriesHint) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = proStr,
                        onValueChange = { v -> proStr = v.filter { it.isDigit() }.take(3) },
                        label = { Text(s.customProteinHint) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.autoKcalFromProteinToggle, style = MaterialTheme.typography.bodyMedium, color = colors.ink2, modifier = Modifier.weight(1f))
                    Switch(checked = autoKcal, onCheckedChange = { autoKcal = it })
                }

                OutlinedTextField(
                    value = noteStr,
                    onValueChange = { if (it.length <= 40) noteStr = it },
                    placeholder = { Text(s.optionalNoteHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val pro = proStr.toIntOrNull() ?: 0
                        val calRaw = calStr.toIntOrNull() ?: 0
                        val finalCal = if (calRaw == 0 && autoKcal && pro > 0) pro * 4 else calRaw
                        if (finalCal > 0 || pro > 0) {
                            onQuickAddNutrition(finalCal, pro, noteStr)
                            showCustomNutritionSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(colors.buttonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text(s.addEntryBtn, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
