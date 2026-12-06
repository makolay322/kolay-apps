package app.kolay.fit

import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.domain.ProgramGenerator
import app.kolay.fit.domain.ProgramTemplateCatalog
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.IntensityLevel
import app.kolay.fit.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramGeneratorTest {

    @Test
    fun `all catalog references resolve to real exercises`() {
        for (ex in ExerciseCatalog.allExercises) {
            ex.harderExerciseId?.let { assertNotNull("Missing harder $it for ${ex.id}", ExerciseCatalog.findById(it)) }
            ex.easierExerciseId?.let { assertNotNull("Missing easier $it for ${ex.id}", ExerciseCatalog.findById(it)) }
            ex.bodyweightFallbackId?.let { assertNotNull("Missing fallback $it for ${ex.id}", ExerciseCatalog.findById(it)) }
        }
    }

    @Test
    fun `bodyweight only user never receives barbell or machine moves`() {
        val profile = UserProfile(
            equipment = setOf(Equipment.BODYWEIGHT),
            focusAreas = setOf(FocusArea.UPPER_BODY, FocusArea.LOWER_BODY, FocusArea.CORE),
            daysPerWeek = 4,
            sessionMinutes = 45
        )
        val program = ProgramGenerator.generateProgram(profile, "adaptive_custom", "2026-12-06")
        assertEquals(4, program.days.size)
        program.days.forEach { day ->
            assertTrue("Day ${day.dayIndex} should have exercises", day.exercises.isNotEmpty())
            day.exercises.forEach { planned ->
                val ex = ExerciseCatalog.findById(planned.exerciseId)!!
                assertEquals(
                    "Expected bodyweight exercise but got ${ex.id} (${ex.requiredEquipment})",
                    Equipment.BODYWEIGHT,
                    ex.requiredEquipment
                )
            }
        }
    }

    @Test
    fun `senior beginner profile selects low impact exercises`() {
        val profile = UserProfile(
            age = 62,
            experienceLevel = IntensityLevel.BEGINNER,
            equipment = setOf(Equipment.BODYWEIGHT),
            focusAreas = setOf(FocusArea.CARDIO, FocusArea.FULL_BODY),
            daysPerWeek = 3,
            sessionMinutes = 30
        )
        val program = ProgramGenerator.generateProgram(profile, "adaptive_custom", "2026-12-06")
        program.days.forEach { day ->
            day.exercises.forEach { planned ->
                val ex = ExerciseCatalog.findById(planned.exerciseId)!!
                assertTrue("Expected low impact exercise for senior beginner, got ${ex.id}", ex.lowImpact)
                assertTrue("Expected tier <= 2 for beginner, got ${ex.id} tier ${ex.difficultyTier}", ex.difficultyTier <= 2)
            }
        }
    }

    @Test
    fun `all curated templates generate non empty programs for any equipment`() {
        val profile = UserProfile(
            equipment = setOf(Equipment.DUMBBELLS, Equipment.RESISTANCE_BANDS),
            daysPerWeek = 3,
            sessionMinutes = 30
        )
        for (tpl in ProgramTemplateCatalog.templates) {
            val program = ProgramGenerator.generateProgram(profile, tpl.key, "2026-12-06")
            assertEquals(3, program.days.size)
            assertTrue(program.days.all { it.exercises.isNotEmpty() })
        }
    }
}
