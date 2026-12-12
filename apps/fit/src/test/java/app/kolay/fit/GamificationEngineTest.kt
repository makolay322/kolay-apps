package app.kolay.fit

import app.kolay.fit.domain.GamificationEngine
import app.kolay.fit.domain.NutritionCalculator
import app.kolay.fit.model.AppState
import app.kolay.fit.model.CalorieEntry
import app.kolay.fit.model.GamificationState
import app.kolay.fit.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GamificationEngineTest {

    @Test
    fun `consecutive days grow streak and award freeze at 7 day milestone`() {
        var g = GamificationState(currentStreak = 6, longestStreak = 6, lastActiveDateIso = "2026-12-05", streakFreezes = 1)
        g = GamificationEngine.recordActivity(g, "2026-12-06")
        assertEquals(7, g.currentStreak)
        assertEquals(7, g.longestStreak)
        assertEquals(2, g.streakFreezes)
    }

    @Test
    fun `missing one day uses streak freeze automatically to protect streak`() {
        val g = GamificationState(currentStreak = 5, longestStreak = 5, lastActiveDateIso = "2026-12-04", streakFreezes = 1)
        val next = GamificationEngine.recordActivity(g, "2026-12-06")
        assertEquals(6, next.currentStreak)
        assertEquals(0, next.streakFreezes)
        assertEquals("2026-12-05", next.lastFreezeUsedDateIso)
    }

    @Test
    fun `missing two days or missing with zero freezes resets streak to 1`() {
        val gNoFreeze = GamificationState(currentStreak = 10, longestStreak = 10, lastActiveDateIso = "2026-12-04", streakFreezes = 0)
        val next = GamificationEngine.recordActivity(gNoFreeze, "2026-12-06")
        assertEquals(1, next.currentStreak)
        assertEquals(10, next.longestStreak)

        val gTwoDays = GamificationState(currentStreak = 8, longestStreak = 8, lastActiveDateIso = "2026-12-03", streakFreezes = 2)
        val next2 = GamificationEngine.recordActivity(gTwoDays, "2026-12-06")
        assertEquals(1, next2.currentStreak)
    }

    @Test
    fun `achievements unlock when criteria met`() {
        val state = AppState(
            profile = UserProfile(onboardingCompleted = true),
            calorieEntries = listOf(
                CalorieEntry("1", "2026-12-06", 1000L, 500, 40, "Breakfast")
            ),
            gamification = GamificationState(
                longestStreak = 3,
                activeDates = setOf("2026-12-04", "2026-12-05", "2026-12-06")
            )
        )
        val (updatedGam, unlocked) = GamificationEngine.evaluateAchievements(state, "2026-12-06")
        val ids = unlocked.map { it.id }.toSet()
        assertTrue("streak_1" in ids)
        assertTrue("streak_3" in ids)
        assertTrue("cal_first" in ids)
        assertTrue(updatedGam.totalXp > 0)
    }

    @Test
    fun `daily quests reflect logged calories and protein`() {
        val profile = UserProfile(age = 28, weightKg = 70f, heightCm = 175)
        val targets = NutritionCalculator.calculateTargets(profile)
        val state = AppState(
            profile = profile,
            calorieEntries = listOf(
                CalorieEntry("1", "2026-12-06", 1000L, targets.calorieTarget, targets.proteinGrams, "Meals")
            )
        )
        val quests = GamificationEngine.evaluateDailyQuests(state, targets, "2026-12-06")
        val proteinQuest = quests.first { it.id == "quest_protein" }
        val calQuest = quests.first { it.id == "quest_calorie" }
        assertTrue(proteinQuest.isCompleted)
        assertTrue(calQuest.isCompleted)
    }
}
