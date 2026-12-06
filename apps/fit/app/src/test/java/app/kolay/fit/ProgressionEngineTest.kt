package app.kolay.fit

import app.kolay.fit.domain.ProgramGenerator
import app.kolay.fit.domain.ProgressionEngine
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.ExerciseProgress
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.InjuryZone
import app.kolay.fit.model.RpeFeedback
import app.kolay.fit.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionEngineTest {

    @Test
    fun `too easy workout triggers immediate progressive overload suggestion`() {
        val profile = UserProfile(
            equipment = setOf(Equipment.BODYWEIGHT),
            focusAreas = setOf(FocusArea.UPPER_BODY),
            daysPerWeek = 3
        )
        val program = ProgramGenerator.generateProgram(profile, "adaptive_custom", "2026-12-06")
        val day = program.days.first()
        val firstExId = day.exercises.first().exerciseId

        val (progress, suggestions) = ProgressionEngine.evaluateAfterWorkout(
            program = program,
            completedDayIndex = day.dayIndex,
            completedExerciseIds = listOf(firstExId),
            loggedWeights = emptyMap(),
            rpe = RpeFeedback.TOO_EASY,
            progressMap = emptyMap(),
            userEquipment = profile.equipment,
            existingSuggestions = emptyList()
        )

        assertTrue("Expected at least one progression suggestion", suggestions.isNotEmpty())
        assertFalse(suggestions.first().isDeload)
        assertTrue(progress[firstExId]!!.consecutiveEasyOrIdeal >= 2)

        val (updatedProg, updatedProgress) = ProgressionEngine.applySuggestion(
            program = program,
            progressMap = progress,
            suggestion = suggestions.first()
        )
        val updatedPlanned = updatedProg!!.days.first().exercises.first()
        assertEquals(suggestions.first().newSets, updatedPlanned.sets)
        assertEquals(suggestions.first().newRepsOrSec, updatedPlanned.repsOrSec)
        assertEquals(0, updatedProgress[updatedPlanned.exerciseId]!!.consecutiveEasyOrIdeal)
    }

    @Test
    fun `two consecutive exhausting sessions trigger gentle deload suggestion`() {
        val profile = UserProfile(
            equipment = setOf(Equipment.BODYWEIGHT),
            focusAreas = setOf(FocusArea.FULL_BODY),
            daysPerWeek = 3
        )
        val program = ProgramGenerator.generateProgram(profile, "adaptive_custom", "2026-12-06")
        val day = program.days.first()
        val exId = day.exercises.first().exerciseId

        val (p1, s1) = ProgressionEngine.evaluateAfterWorkout(
            program = program,
            completedDayIndex = day.dayIndex,
            completedExerciseIds = listOf(exId),
            loggedWeights = emptyMap(),
            rpe = RpeFeedback.EXHAUSTING,
            progressMap = emptyMap(),
            userEquipment = profile.equipment,
            existingSuggestions = emptyList()
        )
        assertTrue(s1.isEmpty())

        val (_, s2) = ProgressionEngine.evaluateAfterWorkout(
            program = program,
            completedDayIndex = day.dayIndex,
            completedExerciseIds = listOf(exId),
            loggedWeights = emptyMap(),
            rpe = RpeFeedback.EXHAUSTING,
            progressMap = p1,
            userEquipment = profile.equipment,
            existingSuggestions = s1
        )
        assertTrue("Expected deload suggestion on 2nd consecutive exhausting session", s2.isNotEmpty())
        assertTrue(s2.first().isDeload)
    }

    @Test
    fun `exercise variation upgrade respects user equipment and exclusions`() {
        val profile = UserProfile(equipment = setOf(Equipment.BODYWEIGHT))
        val program = ProgramGenerator.generateProgram(profile, "home_bodyweight_6w", "2026-12-06")
        val day = program.days.first()
        val seededProgress = mapOf(
            "pushup" to ExerciseProgress(
                exerciseId = "pushup",
                currentSets = 4,
                currentRepsOrSec = 15,
                currentRestSec = 60,
                completedCount = 5,
                consecutiveEasyOrIdeal = 1
            )
        )
        val (_, suggestions) = ProgressionEngine.evaluateAfterWorkout(
            program = program,
            completedDayIndex = day.dayIndex,
            completedExerciseIds = listOf("pushup"),
            loggedWeights = emptyMap(),
            rpe = RpeFeedback.JUST_RIGHT,
            progressMap = seededProgress,
            userEquipment = setOf(Equipment.BODYWEIGHT),
            existingSuggestions = emptyList()
        )
        assertTrue(suggestions.isNotEmpty())
        assertEquals("diamond_pushup", suggestions.first().newExerciseId)

        // If diamond_pushup is excluded or SHOULDER injury selected, must NOT suggest diamond_pushup
        val (_, blockedSuggestions) = ProgressionEngine.evaluateAfterWorkout(
            program = program,
            completedDayIndex = day.dayIndex,
            completedExerciseIds = listOf("pushup"),
            loggedWeights = emptyMap(),
            rpe = RpeFeedback.JUST_RIGHT,
            progressMap = seededProgress,
            userEquipment = setOf(Equipment.BODYWEIGHT),
            existingSuggestions = emptyList(),
            injuryZones = setOf(InjuryZone.SHOULDER)
        )
        assertTrue(blockedSuggestions.isEmpty())
    }
}
