package app.kolay.fit.domain

import app.kolay.fit.model.BiText
import app.kolay.fit.model.Gender
import app.kolay.fit.model.UserProfile
import kotlin.math.roundToInt

data class NutritionTargets(
    val bmr: Int,
    val tdee: Int,
    val calorieTarget: Int,
    val proteinGrams: Int,
    val bmi: Float,
    val bmiCategory: BiText,
    val proteinPerKgUsed: Float,
    val isCalorieCustom: Boolean,
    val isProteinCustom: Boolean
)

object NutritionCalculator {

    fun calculateTargets(profile: UserProfile): NutritionTargets {
        val safeWeight = profile.weightKg.coerceIn(35f, 250f)
        val safeHeight = profile.heightCm.coerceIn(120, 230)
        val safeAge = profile.age.coerceIn(14, 95)

        val genderOffset = when (profile.gender) {
            Gender.MALE -> 5f
            Gender.FEMALE -> -161f
            Gender.UNSPECIFIED -> -78f
        }

        // Mifflin-St Jeor Equation
        val bmrRaw = (10f * safeWeight) + (6.25f * safeHeight) - (5f * safeAge) + genderOffset
        val bmr = bmrRaw.roundToInt().coerceAtLeast(1000)

        val tdee = (bmr * profile.activityLevel.multiplier).roundToInt()

        val minSafeCal = when (profile.gender) {
            Gender.MALE -> 1500
            Gender.FEMALE -> 1200
            Gender.UNSPECIFIED -> 1350
        }

        val rawAutoCalories = (tdee + profile.goal.calorieDelta).coerceAtLeast(minSafeCal)
        val autoCalories = ((rawAutoCalories / 10f).roundToInt() * 10).coerceAtLeast(minSafeCal)

        val heightM = safeHeight / 100f
        val bmi = safeWeight / (heightM * heightM)
        val bmiCat = when {
            bmi < 18.5f -> BiText("Zayıf", "Underweight")
            bmi < 25.0f -> BiText("Normal", "Healthy")
            bmi < 30.0f -> BiText("Hafif Kilolu", "Overweight")
            else -> BiText("Yüksek VKİ", "High BMI")
        }

        // Adjust protein anchor weight for high BMI so targets stay realistic
        val effectiveWeight = if (bmi > 30f) 28f * heightM * heightM else safeWeight
        val ageBoost = if (safeAge >= 50) 0.1f else 0f
        val proteinFactor = profile.goal.proteinPerKg + ageBoost
        val rawProtein = effectiveWeight * proteinFactor
        val autoProtein = (((rawProtein / 5f).roundToInt()) * 5).coerceIn(50, 220)

        val finalCalories = profile.customCalorieTarget?.coerceIn(1100, 6000) ?: autoCalories
        val finalProtein = profile.customProteinTargetG?.coerceIn(40, 300) ?: autoProtein

        return NutritionTargets(
            bmr = bmr,
            tdee = tdee,
            calorieTarget = finalCalories,
            proteinGrams = finalProtein,
            bmi = bmi,
            bmiCategory = bmiCat,
            proteinPerKgUsed = proteinFactor,
            isCalorieCustom = profile.customCalorieTarget != null,
            isProteinCustom = profile.customProteinTargetG != null
        )
    }
}
