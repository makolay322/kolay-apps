package app.kolay.fit.domain

import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.model.BiText
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.Exercise
import app.kolay.fit.model.ExerciseProgress
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.InjuryZone
import app.kolay.fit.model.PlannedExercise
import app.kolay.fit.model.ProgressionSuggestion
import app.kolay.fit.model.RpeFeedback
import app.kolay.fit.model.WorkoutProgram

object ProgressionEngine {

    fun evaluateAfterWorkout(
        program: WorkoutProgram?,
        completedDayIndex: Int,
        completedExerciseIds: List<String>,
        loggedWeights: Map<String, Float?>,
        rpe: RpeFeedback,
        progressMap: Map<String, ExerciseProgress>,
        userEquipment: Set<Equipment>,
        existingSuggestions: List<ProgressionSuggestion>,
        injuryZones: Set<InjuryZone> = emptySet(),
        excludedExerciseIds: Set<String> = emptySet()
    ): Pair<Map<String, ExerciseProgress>, List<ProgressionSuggestion>> {
        val updatedProgress = progressMap.toMutableMap()
        val newSuggestions = existingSuggestions.toMutableList()

        val dayPlan = program?.days?.firstOrNull { it.dayIndex == completedDayIndex }

        for (exId in completedExerciseIds) {
            val catalogEx = ExerciseCatalog.findById(exId) ?: continue
            val planned = dayPlan?.exercises?.firstOrNull { it.exerciseId == exId }
            val current = updatedProgress[exId] ?: ExerciseProgress(
                exerciseId = exId,
                currentSets = planned?.sets ?: catalogEx.baseSets,
                currentRepsOrSec = planned?.repsOrSec ?: catalogEx.baseRepsOrSec,
                currentRestSec = planned?.restSec ?: catalogEx.baseRestSec,
                currentWeightKg = loggedWeights[exId] ?: planned?.weightKg
            )

            val weightUsed = loggedWeights[exId] ?: current.currentWeightKg
            val nextCompleted = current.completedCount + 1

            val (nextEasyStreak, nextExhaustingStreak) = when (rpe) {
                RpeFeedback.TOO_EASY -> (current.consecutiveEasyOrIdeal + 2) to 0
                RpeFeedback.JUST_RIGHT -> (current.consecutiveEasyOrIdeal + 1) to 0
                RpeFeedback.HARD -> current.consecutiveEasyOrIdeal to 0
                RpeFeedback.EXHAUSTING -> 0 to (current.consecutiveExhausting + 1)
            }

            val updatedEntry = current.copy(
                currentWeightKg = weightUsed,
                completedCount = nextCompleted,
                consecutiveEasyOrIdeal = nextEasyStreak,
                consecutiveExhausting = nextExhaustingStreak,
                lastRpe = rpe
            )
            updatedProgress[exId] = updatedEntry

            if (newSuggestions.any { it.exerciseId == exId && it.dayIndex == completedDayIndex }) {
                continue
            }
            if (exId in excludedExerciseIds) {
                continue
            }

            if (nextEasyStreak >= 2 && newSuggestions.size < 3 && completedDayIndex >= 0) {
                buildProgressionSuggestion(
                    catalogEx = catalogEx,
                    progress = updatedEntry,
                    dayIndex = completedDayIndex,
                    userEquipment = userEquipment,
                    injuryZones = injuryZones,
                    excludedIds = excludedExerciseIds,
                    isTooEasy = (rpe == RpeFeedback.TOO_EASY)
                )?.let { newSuggestions.add(it) }
            } else if (nextExhaustingStreak >= 2 && newSuggestions.size < 3 && completedDayIndex >= 0) {
                buildDeloadSuggestion(
                    catalogEx = catalogEx,
                    progress = updatedEntry,
                    dayIndex = completedDayIndex,
                    userEquipment = userEquipment,
                    injuryZones = injuryZones,
                    excludedIds = excludedExerciseIds
                )?.let { newSuggestions.add(it) }
            }
        }

        return updatedProgress to newSuggestions
    }

    fun applySuggestion(
        program: WorkoutProgram?,
        progressMap: Map<String, ExerciseProgress>,
        suggestion: ProgressionSuggestion
    ): Pair<WorkoutProgram?, Map<String, ExerciseProgress>> {
        val updatedProgress = progressMap.toMutableMap()
        val targetId = suggestion.newExerciseId ?: suggestion.exerciseId

        val existingTarget = updatedProgress[targetId]
        updatedProgress[targetId] = ExerciseProgress(
            exerciseId = targetId,
            currentSets = suggestion.newSets,
            currentRepsOrSec = suggestion.newRepsOrSec,
            currentRestSec = suggestion.newRestSec,
            currentWeightKg = suggestion.newWeightKg,
            completedCount = existingTarget?.completedCount ?: 0,
            consecutiveEasyOrIdeal = 0,
            consecutiveExhausting = 0,
            lastRpe = existingTarget?.lastRpe
        )
        updatedProgress[suggestion.exerciseId]?.let { old ->
            if (suggestion.newExerciseId != null && suggestion.newExerciseId != suggestion.exerciseId) {
                updatedProgress[suggestion.exerciseId] = old.copy(
                    consecutiveEasyOrIdeal = 0,
                    consecutiveExhausting = 0
                )
            }
        }

        val updatedProgram = program?.let { prog ->
            val updatedDays = prog.days.map { day ->
                if (day.dayIndex != suggestion.dayIndex) {
                    day
                } else {
                    val updatedExercises = day.exercises.map { item ->
                        if (item.exerciseId == suggestion.exerciseId) {
                            PlannedExercise(
                                exerciseId = targetId,
                                sets = suggestion.newSets,
                                repsOrSec = suggestion.newRepsOrSec,
                                restSec = suggestion.newRestSec,
                                weightKg = suggestion.newWeightKg
                            )
                        } else {
                            item
                        }
                    }
                    day.copy(exercises = updatedExercises)
                }
            }
            prog.copy(days = updatedDays)
        }

        return updatedProgram to updatedProgress
    }

    private fun buildProgressionSuggestion(
        catalogEx: Exercise,
        progress: ExerciseProgress,
        dayIndex: Int,
        userEquipment: Set<Equipment>,
        injuryZones: Set<InjuryZone>,
        excludedIds: Set<String>,
        isTooEasy: Boolean
    ): ProgressionSuggestion? {
        val before = formatSummary(catalogEx, progress.currentSets, progress.currentRepsOrSec, progress.currentWeightKg)
        val reason = if (isTooEasy) {
            BiText(
                "${catalogEx.name.tr} artık senin için çok kolay görünüyor — bir adım ileri taşıyalım.",
                "${catalogEx.name.en} felt easy — ready to step up your overload."
            )
        } else {
            BiText(
                "${catalogEx.name.tr} hareketinde üst üste istikrarlı performans gösterdin!",
                "Consistent solid performance on ${catalogEx.name.en}!"
            )
        }

        if (catalogEx.isTimeBased) {
            if (progress.currentRepsOrSec < 60) {
                val nextSec = (progress.currentRepsOrSec + 10).coerceAtMost(60)
                val after = formatSummary(catalogEx, progress.currentSets, nextSec, progress.currentWeightKg)
                return ProgressionSuggestion(
                    id = "sug_${catalogEx.id}_$dayIndex",
                    exerciseId = catalogEx.id,
                    dayIndex = dayIndex,
                    reason = reason,
                    summaryBefore = before,
                    summaryAfter = after,
                    newSets = progress.currentSets,
                    newRepsOrSec = nextSec,
                    newRestSec = progress.currentRestSec,
                    newWeightKg = progress.currentWeightKg
                )
            }
            if (progress.currentSets < 4) {
                val nextSets = progress.currentSets + 1
                val after = formatSummary(catalogEx, nextSets, 45, progress.currentWeightKg)
                return ProgressionSuggestion(
                    id = "sug_${catalogEx.id}_$dayIndex",
                    exerciseId = catalogEx.id,
                    dayIndex = dayIndex,
                    reason = reason,
                    summaryBefore = before,
                    summaryAfter = after,
                    newSets = nextSets,
                    newRepsOrSec = 45,
                    newRestSec = progress.currentRestSec,
                    newWeightKg = progress.currentWeightKg
                )
            }
        }

        val currentW = progress.currentWeightKg
        val isWeighted = catalogEx.requiredEquipment in setOf(
            Equipment.DUMBBELLS, Equipment.KETTLEBELL, Equipment.BARBELL_BENCH, Equipment.FULL_GYM
        )
        if (isWeighted && currentW != null && progress.currentRepsOrSec >= 12) {
            val step = if (catalogEx.focusArea == FocusArea.LOWER_BODY) 5f else 2.5f
            val nextWeight = currentW + step
            val resetReps = (progress.currentRepsOrSec - 2).coerceAtLeast(8)
            val after = formatSummary(catalogEx, progress.currentSets, resetReps, nextWeight)
            return ProgressionSuggestion(
                id = "sug_${catalogEx.id}_$dayIndex",
                exerciseId = catalogEx.id,
                dayIndex = dayIndex,
                reason = reason,
                summaryBefore = before,
                summaryAfter = after,
                newSets = progress.currentSets,
                newRepsOrSec = resetReps,
                newRestSec = progress.currentRestSec,
                newWeightKg = nextWeight
            )
        }

        if (!catalogEx.isTimeBased && progress.currentRepsOrSec < 15) {
            val repStep = if (catalogEx.difficultyTier >= 4) 1 else 2
            val nextReps = (progress.currentRepsOrSec + repStep).coerceAtMost(15)
            val after = formatSummary(catalogEx, progress.currentSets, nextReps, progress.currentWeightKg)
            return ProgressionSuggestion(
                id = "sug_${catalogEx.id}_$dayIndex",
                exerciseId = catalogEx.id,
                dayIndex = dayIndex,
                reason = reason,
                summaryBefore = before,
                summaryAfter = after,
                newSets = progress.currentSets,
                newRepsOrSec = nextReps,
                newRestSec = progress.currentRestSec,
                newWeightKg = progress.currentWeightKg
            )
        }

        if (progress.currentSets < 4) {
            val nextSets = progress.currentSets + 1
            val modReps = if (catalogEx.isTimeBased) progress.currentRepsOrSec else (progress.currentRepsOrSec - 2).coerceAtLeast(8)
            val after = formatSummary(catalogEx, nextSets, modReps, progress.currentWeightKg)
            return ProgressionSuggestion(
                id = "sug_${catalogEx.id}_$dayIndex",
                exerciseId = catalogEx.id,
                dayIndex = dayIndex,
                reason = reason,
                summaryBefore = before,
                summaryAfter = after,
                newSets = nextSets,
                newRepsOrSec = modReps,
                newRestSec = progress.currentRestSec,
                newWeightKg = progress.currentWeightKg
            )
        }

        val harderEx = catalogEx.harderExerciseId?.let { ExerciseCatalog.findById(it) }
        if (harderEx != null && ExerciseCatalog.isAllowed(harderEx, userEquipment, injuryZones, excludedIds)) {
            val after = "${harderEx.name.tr} (${harderEx.baseSets}x${harderEx.baseRepsOrSec})"
            return ProgressionSuggestion(
                id = "sug_${catalogEx.id}_$dayIndex",
                exerciseId = catalogEx.id,
                dayIndex = dayIndex,
                reason = BiText(
                    "${catalogEx.name.tr} tamamlandı! Daha zor varyasyona geçmeye hazırsın.",
                    "You mastered ${catalogEx.name.en}! Ready for the next variation."
                ),
                summaryBefore = before,
                summaryAfter = after,
                newExerciseId = harderEx.id,
                newSets = harderEx.baseSets,
                newRepsOrSec = harderEx.baseRepsOrSec,
                newRestSec = harderEx.baseRestSec,
                newWeightKg = null
            )
        }

        return null
    }

    private fun buildDeloadSuggestion(
        catalogEx: Exercise,
        progress: ExerciseProgress,
        dayIndex: Int,
        userEquipment: Set<Equipment>,
        injuryZones: Set<InjuryZone>,
        excludedIds: Set<String>
    ): ProgressionSuggestion? {
        val before = formatSummary(catalogEx, progress.currentSets, progress.currentRepsOrSec, progress.currentWeightKg)
        val reason = BiText(
            "Son 2 seansta ${catalogEx.name.tr} çok yıpratıcı hissettirdi — kısa bir yük azaltma toparlanmanı hızlandırır.",
            "${catalogEx.name.en} felt exhausting twice in a row — a brief deload will restore quality."
        )

        if (progress.currentSets > 2) {
            val nextSets = progress.currentSets - 1
            val after = formatSummary(catalogEx, nextSets, progress.currentRepsOrSec, progress.currentWeightKg)
            return ProgressionSuggestion(
                id = "deload_${catalogEx.id}_$dayIndex",
                exerciseId = catalogEx.id,
                dayIndex = dayIndex,
                reason = reason,
                summaryBefore = before,
                summaryAfter = after,
                newSets = nextSets,
                newRepsOrSec = progress.currentRepsOrSec,
                newRestSec = (progress.currentRestSec + 15).coerceAtMost(120),
                newWeightKg = progress.currentWeightKg,
                isDeload = true
            )
        }

        val easierEx = catalogEx.easierExerciseId?.let { ExerciseCatalog.findById(it) }
        if (easierEx != null && ExerciseCatalog.isAllowed(easierEx, userEquipment, injuryZones, excludedIds)) {
            val after = "${easierEx.name.tr} (${easierEx.baseSets}x${easierEx.baseRepsOrSec})"
            return ProgressionSuggestion(
                id = "deload_${catalogEx.id}_$dayIndex",
                exerciseId = catalogEx.id,
                dayIndex = dayIndex,
                reason = reason,
                summaryBefore = before,
                summaryAfter = after,
                newExerciseId = easierEx.id,
                newSets = easierEx.baseSets,
                newRepsOrSec = easierEx.baseRepsOrSec,
                newRestSec = easierEx.baseRestSec,
                newWeightKg = null,
                isDeload = true
            )
        }

        return null
    }

    private fun formatSummary(ex: Exercise, sets: Int, repsOrSec: Int, weightKg: Float?): String {
        val unit = if (ex.isTimeBased) "sn" else "tk"
        val weightStr = weightKg?.let { " · ${if (it % 1f == 0f) it.toInt().toString() else it.toString()} kg" } ?: ""
        return "${sets}×${repsOrSec} $unit$weightStr"
    }
}
