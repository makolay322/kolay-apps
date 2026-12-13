package app.kolay.fit.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

@Serializable
enum class AppLanguage {
    TR,
    EN;

    companion object {
        fun forDevice(locale: java.util.Locale) = if (locale.language == "tr") TR else EN
    }
}

object AppThemeModeSerializer : KSerializer<AppThemeMode> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("AppThemeMode", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: AppThemeMode) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): AppThemeMode =
        AppThemeMode.fromRaw(decoder.decodeString())
}

@Serializable(with = AppThemeModeSerializer::class)
enum class AppThemeMode {
    SYSTEM,
    TAKIMYILDIZ;

    companion object {
        fun fromRaw(raw: String?): AppThemeMode = when (raw?.trim()?.uppercase()) {
            "TAKIMYILDIZ" -> TAKIMYILDIZ
            else -> SYSTEM
        }
    }
}

@Serializable
data class BiText(
    val tr: String,
    val en: String
) {
    fun text(lang: AppLanguage): String = when (lang) {
        AppLanguage.TR -> tr
        AppLanguage.EN -> en
    }
}

@Serializable
enum class Gender {
    MALE,
    FEMALE,
    UNSPECIFIED
}

@Serializable
enum class ActivityLevel(val multiplier: Float) {
    SEDENTARY(1.2f),
    LIGHT(1.375f),
    MODERATE(1.55f),
    ACTIVE(1.725f),
    ATHLETE(1.9f)
}

@Serializable
enum class FitnessGoal(val calorieDelta: Int, val proteinPerKg: Float) {
    FAT_LOSS(-450, 2.0f),
    MAINTAIN(0, 1.6f),
    MUSCLE_GAIN(300, 1.9f),
    ENDURANCE(150, 1.7f)
}

@Serializable
enum class IntensityLevel {
    BEGINNER,
    INTERMEDIATE,
    ADVANCED
}

@Serializable
enum class Equipment {
    BODYWEIGHT,
    DUMBBELLS,
    RESISTANCE_BANDS,
    PULL_UP_BAR,
    KETTLEBELL,
    BARBELL_BENCH,
    FULL_GYM
}

@Serializable
enum class FocusArea {
    UPPER_BODY,
    LOWER_BODY,
    CARDIO,
    CORE,
    FULL_BODY,
    MOBILITY
}

@Serializable
enum class MuscleGroup {
    CHEST,
    BACK,
    SHOULDERS,
    ARMS,
    LEGS,
    GLUTES,
    CORE,
    CARDIO,
    MOBILITY
}

@Serializable
enum class MovementPattern {
    PUSH,
    PULL,
    QUAD,
    HINGE,
    CORE,
    CARDIO,
    MOBILITY
}

@Serializable
enum class InjuryZone {
    KNEE,
    LOWER_BACK,
    SHOULDER,
    WRIST,
    NECK,
    ANKLE
}

enum class StatsRange {
    DAYS_7,
    DAYS_30,
    ALL_TIME
}

@Serializable
enum class RpeFeedback {
    TOO_EASY,
    JUST_RIGHT,
    HARD,
    EXHAUSTING
}

@Serializable
data class WeightEntry(
    val dateIso: String,
    val weightKg: Float
)

@Serializable
data class UserProfile(
    val name: String = "",
    val age: Int = 28,
    val gender: Gender = Gender.MALE,
    val weightKg: Float = 75f,
    val heightCm: Int = 175,
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val goal: FitnessGoal = FitnessGoal.MAINTAIN,
    val experienceLevel: IntensityLevel = IntensityLevel.INTERMEDIATE,
    val equipment: Set<Equipment> = setOf(Equipment.BODYWEIGHT),
    val focusAreas: Set<FocusArea> = setOf(FocusArea.FULL_BODY),
    val daysPerWeek: Int = 3,
    val sessionMinutes: Int = 30,
    val programWeeks: Int = 8,
    val customCalorieTarget: Int? = null,
    val customProteinTargetG: Int? = null,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 18,
    val reminderMinute: Int = 30,
    val eveningStreakNudgeEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val injuryZones: Set<InjuryZone> = emptySet(),
    val excludedExerciseIds: Set<String> = emptySet(),
    val includeCardio: Boolean = true
)

@Serializable
data class Exercise(
    val id: String,
    val name: BiText,
    val muscleGroup: MuscleGroup,
    val focusArea: FocusArea,
    val requiredEquipment: Equipment,
    val difficultyTier: Int,
    val isTimeBased: Boolean,
    val baseSets: Int,
    val baseRepsOrSec: Int,
    val baseRestSec: Int,
    val metValue: Float,
    val cues: BiText,
    val harderExerciseId: String? = null,
    val easierExerciseId: String? = null,
    val bodyweightFallbackId: String? = null,
    val lowImpact: Boolean = false,
    val isUnilateral: Boolean = false,
    val movementPattern: MovementPattern = MovementPattern.CORE,
    val injuryTags: Set<InjuryZone> = emptySet()
)

@Serializable
data class PlannedExercise(
    val exerciseId: String,
    val sets: Int,
    val repsOrSec: Int,
    val restSec: Int,
    val weightKg: Float? = null
)

@Serializable
data class WorkoutDayPlan(
    val dayIndex: Int,
    val title: BiText,
    val subtitle: BiText,
    val focusTag: FocusArea,
    val exercises: List<PlannedExercise>,
    val estimatedMinutes: Int
)

@Serializable
data class WorkoutProgram(
    val id: String,
    val templateKey: String,
    val title: BiText,
    val description: BiText,
    val totalWeeks: Int,
    val currentWeek: Int = 1,
    val startDateIso: String,
    val days: List<WorkoutDayPlan>,
    val completedSessionsThisWeek: Int = 0,
    val totalCompletedSessions: Int = 0
)

@Serializable
data class ExerciseProgress(
    val exerciseId: String,
    val currentSets: Int,
    val currentRepsOrSec: Int,
    val currentRestSec: Int,
    val currentWeightKg: Float? = null,
    val completedCount: Int = 0,
    val consecutiveEasyOrIdeal: Int = 0,
    val consecutiveExhausting: Int = 0,
    val lastRpe: RpeFeedback? = null
)

@Serializable
data class ProgressionSuggestion(
    val id: String,
    val exerciseId: String,
    val dayIndex: Int,
    val reason: BiText,
    val summaryBefore: String,
    val summaryAfter: String,
    val newExerciseId: String? = null,
    val newSets: Int,
    val newRepsOrSec: Int,
    val newRestSec: Int,
    val newWeightKg: Float? = null,
    val isDeload: Boolean = false
)

@Serializable
data class WorkoutLog(
    val id: String,
    val dateIso: String,
    val timestampEpochMs: Long,
    val programDayTitle: BiText,
    val durationMinutes: Int,
    val exercisesCompleted: Int,
    val totalSets: Int,
    val estimatedCaloriesBurned: Int,
    val rpe: RpeFeedback,
    val xpEarned: Int,
    val focusTag: FocusArea = FocusArea.FULL_BODY
)

@Serializable
data class CalorieEntry(
    val id: String,
    val dateIso: String,
    val timestampEpochMs: Long,
    val calories: Int,
    val proteinGrams: Int,
    val note: String = ""
)

@Serializable
data class GamificationState(
    val totalXp: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastActiveDateIso: String? = null,
    val streakFreezes: Int = 1,
    val lastFreezeUsedDateIso: String? = null,
    val unlockedAchievements: Map<String, String> = emptyMap(),
    val activeDates: Set<String> = emptySet(),
    val completedOverloadCount: Int = 0,
    val allQuestsCompletedDays: Set<String> = emptySet(),
    val earlyBirdCompleted: Boolean = false,
    val claimedDailyBonusDates: Set<String> = emptySet()
)

@Serializable
data class AppState(
    val profile: UserProfile = UserProfile(),
    val activeProgram: WorkoutProgram? = null,
    val exerciseProgress: Map<String, ExerciseProgress> = emptyMap(),
    val pendingSuggestions: List<ProgressionSuggestion> = emptyList(),
    val workoutLogs: List<WorkoutLog> = emptyList(),
    val calorieEntries: List<CalorieEntry> = emptyList(),
    val gamification: GamificationState = GamificationState(),
    val language: AppLanguage = AppLanguage.TR,
    val theme: AppThemeMode = AppThemeMode.SYSTEM,
    val weightHistory: List<WeightEntry> = emptyList()
)

enum class AchievementCategory {
    STREAK,
    WORKOUT,
    NUTRITION,
    MASTERY
}

data class AchievementDef(
    val id: String,
    val category: AchievementCategory,
    val title: BiText,
    val description: BiText,
    val xpReward: Int,
    val targetValue: Int,
    val progressProvider: (AppState) -> Int
)

data class DailyQuest(
    val id: String,
    val title: BiText,
    val subtitle: BiText,
    val current: Int,
    val target: Int,
    val xpReward: Int
) {
    val isCompleted: Boolean get() = current >= target
    val progressFraction: Float get() = if (target <= 0) 0f else (current.toFloat() / target).coerceIn(0f, 1f)
}

data class ProgramTemplate(
    val key: String,
    val title: BiText,
    val description: BiText,
    val defaultWeeks: Int,
    val recommendedDaysPerWeek: Int,
    val focusAreas: Set<FocusArea>,
    val intensityHint: IntensityLevel
)
