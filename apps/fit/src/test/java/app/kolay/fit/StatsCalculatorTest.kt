package app.kolay.fit

import app.kolay.fit.domain.StatsCalculator
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppState
import app.kolay.fit.model.BiText
import app.kolay.fit.model.CalorieEntry
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.RpeFeedback
import app.kolay.fit.model.StatsRange
import app.kolay.fit.model.UserProfile
import app.kolay.fit.model.WorkoutLog
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsCalculatorTest {

    @Test
    fun `multi period stats differentiate 7 day 30 day and all time windows`() {
        val state = AppState(
            profile = UserProfile(age = 28, weightKg = 75f, heightCm = 178, onboardingCompleted = true),
            workoutLogs = listOf(
                WorkoutLog("w1", "2026-12-06", 1L, BiText("A", "A"), 30, 5, 15, 220, RpeFeedback.JUST_RIGHT, 115, FocusArea.FULL_BODY),
                WorkoutLog("w2", "2026-11-20", 2L, BiText("B", "B"), 40, 6, 18, 280, RpeFeedback.HARD, 130, FocusArea.CARDIO),
                WorkoutLog("w3", "2026-10-01", 3L, BiText("C", "C"), 25, 4, 12, 180, RpeFeedback.JUST_RIGHT, 100, FocusArea.UPPER_BODY)
            ),
            calorieEntries = listOf(
                CalorieEntry("c1", "2026-12-06", 1L, 2100, 140, ""),
                CalorieEntry("c2", "2026-11-20", 2L, 1900, 120, "")
            )
        )

        val s7 = StatsCalculator.calculate(state, StatsRange.DAYS_7, "2026-12-06", AppLanguage.TR)
        val s30 = StatsCalculator.calculate(state, StatsRange.DAYS_30, "2026-12-06", AppLanguage.TR)
        val sAll = StatsCalculator.calculate(state, StatsRange.ALL_TIME, "2026-12-06", AppLanguage.TR)

        assertEquals(1, s7.workoutsCount)
        assertEquals(2, s30.workoutsCount)
        assertEquals(3, sAll.workoutsCount)
        assertEquals(95, sAll.totalMinutes)
        assertEquals(35, s7.heatmapDays.size)
        assertEquals(8, s7.weeklyWorkouts.size)
    }

    @Test
    fun `nutrition series handles 30 day range cleanly`() {
        val state = AppState(
            calorieEntries = listOf(
                CalorieEntry("c1", "2026-12-06", 1L, 1800, 125, ""),
                CalorieEntry("c2", "2026-11-15", 2L, 2000, 130, "")
            )
        )
        val series = StatsCalculator.nutritionSeries(state, days = 30, proteinMode = true, todayIso = "2026-12-06", lang = AppLanguage.TR)
        assertEquals(30, series.size)
        assertEquals(125, series.last().second)
    }

    @Test
    fun `legacy v1_0_1 app state json decodes cleanly with new defaults`() {
        val legacyJson = """
            {"profile":{"name":"Demo","age":30,"weightKg":78.0,"heightCm":178,"onboardingCompleted":true},"language":"TR","theme":"TAKIMYILDIZ"}
        """.trimIndent()
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val decoded = json.decodeFromString<AppState>(legacyJson)
        assertEquals("Demo", decoded.profile.name)
        assertTrue(decoded.profile.includeCardio)
        assertTrue(decoded.profile.injuryZones.isEmpty())
        assertTrue(decoded.profile.excludedExerciseIds.isEmpty())
        assertTrue(decoded.weightHistory.isEmpty())
    }
}
