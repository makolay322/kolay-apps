package app.kolay.fit

import app.kolay.fit.domain.NutritionCalculator
import app.kolay.fit.model.ActivityLevel
import app.kolay.fit.model.FitnessGoal
import app.kolay.fit.model.Gender
import app.kolay.fit.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionCalculatorTest {

    @Test
    fun `mifflin st jeor calculates expected bmr and tdee for male maintain`() {
        val profile = UserProfile(
            age = 30,
            gender = Gender.MALE,
            weightKg = 80f,
            heightCm = 180,
            activityLevel = ActivityLevel.MODERATE,
            goal = FitnessGoal.MAINTAIN
        )
        val targets = NutritionCalculator.calculateTargets(profile)
        // BMR = 10*80 + 6.25*180 - 5*30 + 5 = 800 + 1125 - 150 + 5 = 1780
        assertEquals(1780, targets.bmr)
        // TDEE = round(1780 * 1.55) = 2759
        assertEquals(2759, targets.tdee)
        assertEquals(2760, targets.calorieTarget)
        assertFalse(targets.isCalorieCustom)
        assertFalse(targets.isProteinCustom)
    }

    @Test
    fun `female fat loss respects safe minimum calorie floor`() {
        val profile = UserProfile(
            age = 45,
            gender = Gender.FEMALE,
            weightKg = 50f,
            heightCm = 155,
            activityLevel = ActivityLevel.SEDENTARY,
            goal = FitnessGoal.FAT_LOSS
        )
        val targets = NutritionCalculator.calculateTargets(profile)
        assertTrue(targets.calorieTarget >= 1200)
    }

    @Test
    fun `older adult receives protein bump and high bmi uses adjusted cap`() {
        val older = UserProfile(
            age = 55,
            gender = Gender.MALE,
            weightKg = 75f,
            heightCm = 175,
            goal = FitnessGoal.MAINTAIN
        )
        val younger = older.copy(age = 25)
        val olderTargets = NutritionCalculator.calculateTargets(older)
        val youngerTargets = NutritionCalculator.calculateTargets(younger)
        assertTrue(olderTargets.proteinGrams >= youngerTargets.proteinGrams)

        val highBmi = UserProfile(
            age = 35,
            gender = Gender.MALE,
            weightKg = 140f,
            heightCm = 175,
            goal = FitnessGoal.FAT_LOSS
        )
        val highBmiTargets = NutritionCalculator.calculateTargets(highBmi)
        // Must stay within reasonable safe cap <= 220g instead of 280g
        assertTrue(highBmiTargets.proteinGrams <= 220)
    }

    @Test
    fun `custom calorie and protein overrides take precedence`() {
        val profile = UserProfile(
            customCalorieTarget = 2150,
            customProteinTargetG = 165
        )
        val targets = NutritionCalculator.calculateTargets(profile)
        assertEquals(2150, targets.calorieTarget)
        assertEquals(165, targets.proteinGrams)
        assertTrue(targets.isCalorieCustom)
        assertTrue(targets.isProteinCustom)
    }
}
