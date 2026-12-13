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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.InjuryZone
import app.kolay.fit.model.RpeFeedback
import app.kolay.fit.ui.ActiveSessionState
import app.kolay.fit.ui.PostWorkoutSummary
import app.kolay.fit.ui.UnilateralPhase
import app.kolay.fit.ui.components.AchievementMedallion
import app.kolay.fit.ui.components.ConfettiBurstCanvas
import app.kolay.fit.ui.components.FitCard
import app.kolay.fit.ui.components.SelectableChip
import app.kolay.fit.ui.components.StreakFlameVisual
import app.kolay.fit.ui.i18n.LocalLang
import app.kolay.fit.ui.i18n.LocalStrings
import app.kolay.fit.ui.i18n.label
import app.kolay.fit.ui.theme.LocalFitColors
import app.kolay.fit.ui.theme.tabular

@Composable
fun WorkoutSessionScreen(
    session: ActiveSessionState,
    injuryZones: Set<InjuryZone>,
    excludedIds: Set<String>,
    onToggleSet: (Int, Int) -> Unit,
    onSelectExercise: (Int) -> Unit,
    onAdjustWeight: (String, Float) -> Unit,
    onSwapBodyweight: () -> Unit,
    onExcludeAndReplace: () -> Unit,
    onToggleExerciseTimer: () -> Unit,
    onResetExerciseTimer: () -> Unit,
    onAdjustRest: (Int) -> Unit,
    onFinishWorkout: () -> Unit,
    onCancelWorkout: () -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current
    val haptic = LocalHapticFeedback.current

    var showExitConfirm by remember { mutableStateOf(false) }

    val idx = session.currentExerciseIndex.coerceIn(0, session.dayPlan.exercises.lastIndex)
    val planned = session.dayPlan.exercises[idx]
    val effectiveId = session.effectiveExerciseId(idx)
    val exercise = ExerciseCatalog.findById(effectiveId) ?: return
    val isSwapped = session.activeExerciseIds[idx] != null
    val bwFallback = ExerciseCatalog.bodyweightAlternative(effectiveId, injuryZones, excludedIds)

    val completedSets = session.completedSetsByExercise[effectiveId].orEmpty()
    val unit = if (exercise.isTimeBased) s.secUnit else s.repsUnit
    val isWeighted = exercise.requiredEquipment in setOf(
        Equipment.DUMBBELLS, Equipment.KETTLEBELL, Equipment.BARBELL_BENCH, Equipment.FULL_GYM
    )
    val currentWeight = session.loggedWeights[effectiveId] ?: planned.weightKg

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { showExitConfirm = true }) {
                KolayIcon(KolayIcons.Close, contentDescription = s.exitWorkoutBtn, size = 22.dp, tint = colors.ink)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = session.dayPlan.title.text(lang),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink
                )
                Text(
                    text = formatMmSs(session.elapsedWorkoutSec),
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = colors.accent
                )
            }
            Text(
                text = "${idx + 1}/${session.dayPlan.exercises.size}",
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = colors.ink2,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        LinearProgressIndicator(
            progress = { (idx + 1).toFloat() / session.dayPlan.exercises.size.coerceAtLeast(1) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = colors.accent,
            trackColor = colors.well
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            session.dayPlan.exercises.forEachIndexed { stepIdx, item ->
                val stepId = session.effectiveExerciseId(stepIdx)
                val stepEx = ExerciseCatalog.findById(stepId)
                val requiredChecks = if (stepEx?.isUnilateral == true && !stepEx.isTimeBased) item.sets * 2 else item.sets
                val stepDone = (session.completedSetsByExercise[stepId]?.size ?: 0) >= requiredChecks
                val isCurrent = stepIdx == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            when {
                                isCurrent -> colors.accent
                                stepDone -> colors.ok
                                else -> colors.well
                            }
                        )
                        .clickable { onSelectExercise(stepIdx) }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FitCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${exercise.muscleGroup.label(lang)} · ${exercise.requiredEquipment.label(lang)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                        if (exercise.isUnilateral) {
                            Text(
                                text = s.unilateralBadge,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.info,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.well)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        } else if (isSwapped) {
                            Text(
                                text = s.swappedBadge,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.ok
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = exercise.name.text(lang),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.ink
                    )
                    Spacer(Modifier.height(6.dp))
                    val uniNote = if (exercise.isUnilateral) " (${s.unilateralBadge})" else ""
                    Text(
                        text = "${planned.sets} ${s.setsLabel} × ${planned.repsOrSec} $unit$uniNote",
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        color = colors.ink2
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (bwFallback != null) {
                            OutlinedButton(
                                onClick = onSwapBodyweight,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(colors.buttonRadius)
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.swapBodyweightBtn, maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = onExcludeAndReplace,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(colors.buttonRadius)
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.danger)
                            Spacer(Modifier.width(4.dp))
                            Text(s.cantDoSwapBtn, color = colors.danger, maxLines = 1)
                        }
                    }
                }
            }

            if (isWeighted) {
                item {
                    FitCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.weightOptionalKg, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onAdjustWeight(effectiveId, -2.5f) }) {
                                    Icon(Icons.Rounded.Remove, contentDescription = s.cdDecreaseWeight, tint = colors.ink)
                                }
                                Text(
                                    text = "${currentWeight ?: 0f} kg",
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    color = colors.accent
                                )
                                IconButton(onClick = { onAdjustWeight(effectiveId, 2.5f) }) {
                                    KolayIcon(KolayIcons.Add, contentDescription = s.cdIncreaseWeight, size = 20.dp, tint = colors.ink)
                                }
                            }
                        }
                    }
                }
            }

            // Time-based Exercise Built-in Countdown Timer (with Right -> Switch -> Left guidance!)
            if (exercise.isTimeBased) {
                item {
                    val phaseText = when (session.unilateralPhase) {
                        UnilateralPhase.RIGHT -> s.unilateralRightSide
                        UnilateralPhase.SWITCHING -> s.unilateralSwitchPrompt
                        UnilateralPhase.LEFT -> s.unilateralLeftSide
                        UnilateralPhase.NONE -> null
                    }
                    val phaseColor = when (session.unilateralPhase) {
                        UnilateralPhase.RIGHT -> colors.info
                        UnilateralPhase.SWITCHING -> colors.warn
                        UnilateralPhase.LEFT -> colors.ok
                        UnilateralPhase.NONE -> colors.info
                    }

                    FitCard(highlighted = session.unilateralPhase == UnilateralPhase.SWITCHING) {
                        if (phaseText != null) {
                            Text(
                                text = phaseText,
                                style = MaterialTheme.typography.labelLarge,
                                color = phaseColor,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                KolayIcon(KolayIcons.Clock, contentDescription = null, size = 22.dp, tint = phaseColor)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatMmSs(session.exerciseTimerRemainingSec),
                                    style = MaterialTheme.typography.headlineMedium.tabular(),
                                    color = colors.ink
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onResetExerciseTimer,
                                    shape = RoundedCornerShape(colors.buttonRadius)
                                ) {
                                    KolayIcon(KolayIcons.Refresh, contentDescription = s.resetTimer, size = 18.dp, tint = colors.accent)
                                }
                                Button(
                                    onClick = onToggleExerciseTimer,
                                    shape = RoundedCornerShape(colors.buttonRadius),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = phaseColor,
                                        contentColor = colors.onAccent
                                    )
                                ) {
                                    Icon(
                                        if (session.exerciseTimerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (session.exerciseTimerRunning) s.pauseTimer else s.startSetTimer)
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Set Checklist (Paired Right + Left buttons for rep-based unilateral exercises!)
            item {
                FitCard {
                    Text(s.setsLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(10.dp))
                    if (exercise.isUnilateral && !exercise.isTimeBased) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (setNum in 1..planned.sets) {
                                val rightKey = (setNum - 1) * 2 + 1
                                val leftKey = (setNum - 1) * 2 + 2
                                val rightDone = rightKey in completedSets
                                val leftDone = leftKey in completedSets
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#$setNum",
                                        style = MaterialTheme.typography.labelLarge.tabular(),
                                        color = colors.ink2,
                                        modifier = Modifier.width(28.dp)
                                    )
                                    SetCheckTile(
                                        label = s.unilateralRightSide.take(3),
                                        done = rightDone,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleSet(idx, rightKey)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    SetCheckTile(
                                        label = s.unilateralLeftSide.take(3),
                                        done = leftDone,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleSet(idx, leftKey)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            for (setNum in 1..planned.sets) {
                                val done = setNum in completedSets
                                SetCheckTile(
                                    label = "$setNum",
                                    done = done,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleSet(idx, setNum)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            item {
                FitCard {
                    Text(s.formCuesTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    Spacer(Modifier.height(6.dp))
                    Text(exercise.cues.text(lang), style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                }
            }
        }

        if (session.restRemainingSec > 0) {
            Spacer(Modifier.height(8.dp))
            FitCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(s.restTimerTitle, style = MaterialTheme.typography.labelMedium, color = colors.ink2)
                        Text(
                            text = formatMmSs(session.restRemainingSec),
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                            color = colors.accent
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onAdjustRest(-15) }) { Text("-15s") }
                        OutlinedButton(onClick = { onAdjustRest(15) }) { Text("+15s") }
                        TextButton(onClick = { onAdjustRest(-session.restRemainingSec) }) { Text(s.skipRest) }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (idx > 0) {
                OutlinedButton(
                    onClick = { onSelectExercise(idx - 1) },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(colors.buttonRadius)
                ) {
                    KolayIcon(KolayIcons.Back, contentDescription = null, size = 18.dp, tint = colors.accent)
                    Spacer(Modifier.width(4.dp))
                    Text(s.prevExercise)
                }
            }
            val isLast = idx == session.dayPlan.exercises.lastIndex
            Button(
                onClick = {
                    if (isLast) onFinishWorkout() else onSelectExercise(idx + 1)
                },
                modifier = Modifier.weight(1.6f).height(50.dp),
                shape = RoundedCornerShape(colors.buttonRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLast) colors.ok else colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text(
                    text = if (isLast) s.finishWorkout else s.nextExercise,
                    fontWeight = FontWeight.Bold
                )
                if (!isLast) {
                    Spacer(Modifier.width(6.dp))
                    KolayIcon(KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = colors.onAccent)
                }
            }
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = colors.surface,
            title = { Text(s.exitWorkoutTitle, color = colors.ink) },
            text = { Text(s.exitWorkoutConfirm, color = colors.ink2) },
            confirmButton = {
                TextButton(onClick = {
                    showExitConfirm = false
                    onCancelWorkout()
                }) {
                    Text(s.exitWorkoutBtn, color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text(s.keepGoing, color = colors.accent)
                }
            }
        )
    }
}

@Composable
private fun SetCheckTile(
    label: String,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(colors.buttonRadius))
            .background(if (done) colors.ok else colors.well)
            .border(
                1.dp,
                if (done) colors.ok else colors.lineStrong,
                RoundedCornerShape(colors.buttonRadius)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (done) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KolayIcon(KolayIcons.Check, contentDescription = null, size = 18.dp, tint = colors.onAccent)
                Text(label, style = MaterialTheme.typography.labelLarge.tabular(), color = colors.onAccent, fontWeight = FontWeight.Bold)
            }
        } else {
            Text(label, style = MaterialTheme.typography.titleMedium.tabular(), color = colors.ink)
        }
    }
}

@Composable
fun PostWorkoutSummaryScreen(
    summary: PostWorkoutSummary,
    currentStreak: Int,
    onSaveWithRpe: (RpeFeedback) -> Unit,
    onDone: () -> Unit
) {
    val s = LocalStrings.current
    val lang = LocalLang.current
    val colors = LocalFitColors.current

    var selectedRpe by remember { mutableStateOf(RpeFeedback.JUST_RIGHT) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        if (summary.saved) {
            ConfettiBurstCanvas(triggerKey = summary.xpEarned)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                StreakFlameVisual(active = true, size = 56.dp)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = s.workoutCompleteTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.ink
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (!summary.saved) s.workoutCompleteSubtitle else summary.dayPlan.title.text(lang),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.ink2
                )
            }

            item {
                FitCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SummaryStat("${summary.durationMinutes}", s.minUnit)
                        SummaryStat("${summary.totalSets}", s.setsLabel)
                        SummaryStat("~${summary.estimatedCaloriesBurned}", "kcal")
                    }
                }
            }

            if (!summary.saved) {
                item {
                    FitCard {
                        Text(s.howDidItFeel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            RpeFeedback.entries.forEach { rpe ->
                                SelectableChip(
                                    label = rpe.label(lang),
                                    selected = selectedRpe == rpe,
                                    onClick = { selectedRpe = rpe },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = { onSaveWithRpe(selectedRpe) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(colors.buttonRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        )
                    ) {
                        Text(s.saveWorkoutBtn, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                item {
                    FitCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(s.xpEarnedLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                                Text(
                                    "+${summary.xpEarned} XP",
                                    style = MaterialTheme.typography.headlineMedium.tabular(),
                                    color = colors.accent
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(s.streakLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                                Text(
                                    "$currentStreak ${s.daysUnit}",
                                    style = MaterialTheme.typography.headlineMedium.tabular(),
                                    color = colors.flameEnd
                                )
                            }
                        }
                        summary.leveledUpTo?.let { newLvl ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "${s.levelLabel} $newLvl!",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.ok
                            )
                        }
                    }
                }

                if (summary.unlockedBadges.isNotEmpty()) {
                    item {
                        FitCard {
                            Text(s.newBadgesUnlocked, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(Modifier.height(10.dp))
                            summary.unlockedBadges.forEach { badge ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AchievementMedallion(category = badge.category, unlocked = true, size = 42.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(badge.title.text(lang), style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                        Text(badge.description.text(lang), style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                                    }
                                    Text("+${badge.xpReward} XP", style = MaterialTheme.typography.labelLarge, color = colors.ok)
                                }
                            }
                        }
                    }
                }

                if (summary.newSuggestions.isNotEmpty()) {
                    item {
                        FitCard {
                            Text(s.overloadTriggeredTitle, style = MaterialTheme.typography.titleMedium, color = colors.ok)
                            Spacer(Modifier.height(6.dp))
                            summary.newSuggestions.forEach { sug ->
                                Text(
                                    text = "${sug.summaryBefore} → ${sug.summaryAfter}",
                                    style = MaterialTheme.typography.bodyMedium.tabular(),
                                    color = colors.ink
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = onDone,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(colors.buttonRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        )
                    ) {
                        Text(s.next, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(value: String, label: String) {
    val colors = LocalFitColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium.tabular(), color = colors.ink)
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
    }
}

private fun formatMmSs(totalSec: Int): String {
    val m = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(m, sec)
}
