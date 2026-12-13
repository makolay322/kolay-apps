package app.kolay.fit.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.data.StateStorage
import app.kolay.fit.domain.GamificationEngine
import app.kolay.fit.domain.NutritionCalculator
import app.kolay.fit.domain.NutritionTargets
import app.kolay.fit.domain.ProgramGenerator
import app.kolay.fit.domain.ProgressionEngine
import app.kolay.fit.model.AchievementDef
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppState
import app.kolay.fit.model.AppThemeMode
import app.kolay.fit.model.CalorieEntry
import app.kolay.fit.model.DailyQuest
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.GamificationState
import app.kolay.fit.model.InjuryZone
import app.kolay.fit.model.ProgressionSuggestion
import app.kolay.fit.model.RpeFeedback
import app.kolay.fit.model.UserProfile
import app.kolay.fit.model.WeightEntry
import app.kolay.fit.model.WorkoutDayPlan
import app.kolay.fit.model.WorkoutLog
import app.kolay.fit.notifications.ReminderScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlin.math.roundToInt

enum class UnilateralPhase {
    NONE,
    RIGHT,
    SWITCHING,
    LEFT
}

data class ActiveSessionState(
    val dayPlan: WorkoutDayPlan,
    val currentExerciseIndex: Int = 0,
    val completedSetsByExercise: Map<String, Set<Int>> = emptyMap(),
    val activeExerciseIds: Map<Int, String> = emptyMap(),
    val loggedWeights: Map<String, Float?> = emptyMap(),
    val elapsedWorkoutSec: Int = 0,
    val restRemainingSec: Int = 0,
    val restTotalSec: Int = 0,
    val exerciseTimerRemainingSec: Int = 0,
    val exerciseTimerRunning: Boolean = false,
    val unilateralPhase: UnilateralPhase = UnilateralPhase.NONE
) {
    fun effectiveExerciseId(index: Int): String =
        activeExerciseIds[index] ?: dayPlan.exercises[index].exerciseId
}

data class PostWorkoutSummary(
    val dayPlan: WorkoutDayPlan,
    val durationMinutes: Int,
    val exercisesCompleted: Int,
    val totalSets: Int,
    val estimatedCaloriesBurned: Int,
    val completedExerciseIds: List<String>,
    val loggedWeights: Map<String, Float?>,
    val saved: Boolean = false,
    val xpEarned: Int = 0,
    val unlockedBadges: List<AchievementDef> = emptyList(),
    val newSuggestions: List<ProgressionSuggestion> = emptyList(),
    val leveledUpTo: Int? = null
)

class KolayFitViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    val targets: StateFlow<NutritionTargets> = _state
        .map { NutritionCalculator.calculateTargets(it.profile) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = NutritionCalculator.calculateTargets(_state.value.profile)
        )

    val dailyQuests: StateFlow<List<DailyQuest>> = _state
        .map { st ->
            val t = NutritionCalculator.calculateTargets(st.profile)
            GamificationEngine.evaluateDailyQuests(st, t, todayIso())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    private val _activeSession = MutableStateFlow<ActiveSessionState?>(null)
    val activeSession: StateFlow<ActiveSessionState?> = _activeSession.asStateFlow()

    private val _postSummary = MutableStateFlow<PostWorkoutSummary?>(null)
    val postSummary: StateFlow<PostWorkoutSummary?> = _postSummary.asStateFlow()

    private val _badgePopup = MutableStateFlow<List<AchievementDef>>(emptyList())
    val badgePopup: StateFlow<List<AchievementDef>> = _badgePopup.asStateFlow()

    init {
        startSessionTicker()
        ReminderScheduler.syncSchedule(getApplication(), _state.value.profile, _state.value.language)
    }

    private fun loadInitialState(): AppState {
        val loaded = StateStorage.load(getApplication())
        val today = todayIso()
        val refreshedGam = GamificationEngine.refreshStreakOnStartup(loaded.gamification, today)
        val ensuredProgram = if (loaded.profile.onboardingCompleted && loaded.activeProgram == null) {
            ProgramGenerator.generateProgram(loaded.profile, "adaptive_custom", today)
        } else {
            loaded.activeProgram
        }
        val seededWeights = if (loaded.profile.onboardingCompleted && loaded.weightHistory.isEmpty()) {
            listOf(WeightEntry(today, loaded.profile.weightKg))
        } else {
            loaded.weightHistory
        }
        return loaded.copy(
            gamification = refreshedGam,
            activeProgram = ensuredProgram,
            weightHistory = seededWeights
        )
    }

    private fun startSessionTicker() {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val current = _activeSession.value ?: continue
                val nextRest = if (current.restRemainingSec > 0) current.restRemainingSec - 1 else 0

                if (!current.exerciseTimerRunning) {
                    _activeSession.value = current.copy(
                        elapsedWorkoutSec = current.elapsedWorkoutSec + 1,
                        restRemainingSec = nextRest
                    )
                    continue
                }

                val idx = current.currentExerciseIndex
                val planned = current.dayPlan.exercises.getOrNull(idx)
                val exId = current.effectiveExerciseId(idx)
                val ex = ExerciseCatalog.findById(exId)
                val nextExTimer = (current.exerciseTimerRemainingSec - 1).coerceAtLeast(0)

                if (nextExTimer > 0) {
                    _activeSession.value = current.copy(
                        elapsedWorkoutSec = current.elapsedWorkoutSec + 1,
                        restRemainingSec = nextRest,
                        exerciseTimerRemainingSec = nextExTimer
                    )
                    continue
                }

                // Timer reached 0: handle unilateral transitions or set completion!
                val targetSec = planned?.repsOrSec ?: ex?.baseRepsOrSec ?: 30
                when (current.unilateralPhase) {
                    UnilateralPhase.RIGHT -> {
                        _activeSession.value = current.copy(
                            elapsedWorkoutSec = current.elapsedWorkoutSec + 1,
                            restRemainingSec = nextRest,
                            unilateralPhase = UnilateralPhase.SWITCHING,
                            exerciseTimerRemainingSec = 5,
                            exerciseTimerRunning = true
                        )
                    }
                    UnilateralPhase.SWITCHING -> {
                        _activeSession.value = current.copy(
                            elapsedWorkoutSec = current.elapsedWorkoutSec + 1,
                            restRemainingSec = nextRest,
                            unilateralPhase = UnilateralPhase.LEFT,
                            exerciseTimerRemainingSec = targetSec,
                            exerciseTimerRunning = true
                        )
                    }
                    else -> {
                        val completedMap = current.completedSetsByExercise.toMutableMap()
                        val currentSet = completedMap[exId].orEmpty().toMutableSet()
                        val maxSets = planned?.sets ?: 3
                        val nextSetNum = (1..maxSets).firstOrNull { it !in currentSet }
                        if (nextSetNum != null) {
                            currentSet.add(nextSetNum)
                            completedMap[exId] = currentSet
                        }
                        val nextPhase = if (ex?.isUnilateral == true && ex.isTimeBased) {
                            UnilateralPhase.RIGHT
                        } else {
                            UnilateralPhase.NONE
                        }
                        _activeSession.value = current.copy(
                            elapsedWorkoutSec = current.elapsedWorkoutSec + 1,
                            completedSetsByExercise = completedMap,
                            restRemainingSec = planned?.restSec ?: nextRest,
                            restTotalSec = planned?.restSec ?: current.restTotalSec,
                            exerciseTimerRemainingSec = targetSec,
                            exerciseTimerRunning = false,
                            unilateralPhase = nextPhase
                        )
                    }
                }
            }
        }
    }

    private fun persist(newState: AppState) {
        _state.value = newState
        StateStorage.save(getApplication(), newState)
    }

    fun todayIso(): String = LocalDate.now().toString()

    // ==================== LANGUAGE & THEME ====================

    fun setLanguage(lang: AppLanguage) {
        persist(_state.value.copy(language = lang))
        ReminderScheduler.ensureChannels(getApplication(), lang)
    }

    fun setTheme(mode: AppThemeMode) {
        persist(_state.value.copy(theme = mode))
    }

    // ==================== ONBOARDING & PROFILE ====================

    fun completeOnboarding(profile: UserProfile) {
        val finalized = profile.copy(onboardingCompleted = true)
        val today = todayIso()
        val program = ProgramGenerator.generateProgram(finalized, "adaptive_custom", today)
        val updated = _state.value.copy(
            profile = finalized,
            activeProgram = program,
            pendingSuggestions = emptyList(),
            weightHistory = listOf(WeightEntry(today, finalized.weightKg))
        )
        persist(updated)
        ReminderScheduler.syncSchedule(getApplication(), finalized, _state.value.language)
    }

    fun updateProfileAndProgram(profile: UserProfile, regenerateProgram: Boolean) {
        val finalized = profile.copy(onboardingCompleted = true)
        val today = todayIso()
        val current = _state.value
        val nextProgram = if (regenerateProgram || current.activeProgram == null) {
            val tpl = current.activeProgram?.templateKey ?: "adaptive_custom"
            ProgramGenerator.generateProgram(finalized, tpl, today)
        } else {
            current.activeProgram
        }
        val nextSuggestions = if (regenerateProgram) emptyList() else current.pendingSuggestions
        val nextWeights = upsertWeightEntry(current.weightHistory, today, finalized.weightKg)
        persist(
            current.copy(
                profile = finalized,
                activeProgram = nextProgram,
                pendingSuggestions = nextSuggestions,
                weightHistory = nextWeights
            )
        )
        ReminderScheduler.syncSchedule(getApplication(), finalized, _state.value.language)
    }

    fun updateInjuries(injuries: Set<InjuryZone>) {
        val current = _state.value
        val updatedProfile = current.profile.copy(injuryZones = injuries)
        val tpl = current.activeProgram?.templateKey ?: "adaptive_custom"
        val refreshedProgram = ProgramGenerator.generateProgram(updatedProfile, tpl, todayIso())
        persist(
            current.copy(
                profile = updatedProfile,
                activeProgram = refreshedProgram,
                pendingSuggestions = emptyList()
            )
        )
    }

    fun toggleExcludeExercise(exerciseId: String) {
        val current = _state.value
        val curExcluded = current.profile.excludedExerciseIds
        val adding = exerciseId !in curExcluded
        val nextExcluded = if (adding) curExcluded + exerciseId else curExcluded - exerciseId
        val updatedProfile = current.profile.copy(excludedExerciseIds = nextExcluded)

        var updatedProgram = current.activeProgram
        if (adding && updatedProgram != null) {
            val updatedDays = updatedProgram.days.map { day ->
                val dayIds = day.exercises.map { it.exerciseId }.toMutableSet()
                val newExs = day.exercises.map { planned ->
                    if (planned.exerciseId != exerciseId) {
                        planned
                    } else {
                        val rep = ExerciseCatalog.safeReplacement(
                            exerciseId = exerciseId,
                            owned = updatedProfile.equipment,
                            injuries = updatedProfile.injuryZones,
                            excludedIds = nextExcluded,
                            avoidIds = dayIds
                        )
                        if (rep != null) {
                            dayIds.add(rep.id)
                            planned.copy(
                                exerciseId = rep.id,
                                sets = rep.baseSets,
                                repsOrSec = rep.baseRepsOrSec,
                                restSec = rep.baseRestSec
                            )
                        } else {
                            planned
                        }
                    }
                }
                day.copy(exercises = newExs)
            }
            updatedProgram = updatedProgram.copy(days = updatedDays)
        }

        persist(
            current.copy(
                profile = updatedProfile,
                activeProgram = updatedProgram,
                pendingSuggestions = current.pendingSuggestions.filterNot {
                    it.exerciseId == exerciseId || it.newExerciseId == exerciseId
                }
            )
        )
    }

    fun updateReminderSettings(
        reminderEnabled: Boolean,
        hour: Int,
        minute: Int,
        eveningStreakNudge: Boolean
    ) {
        val updatedProfile = _state.value.profile.copy(
            reminderEnabled = reminderEnabled,
            reminderHour = hour.coerceIn(0, 23),
            reminderMinute = minute.coerceIn(0, 59),
            eveningStreakNudgeEnabled = eveningStreakNudge
        )
        persist(_state.value.copy(profile = updatedProfile))
        ReminderScheduler.syncSchedule(getApplication(), updatedProfile, _state.value.language)
    }

    fun sendTestNotification(): Boolean {
        return ReminderScheduler.sendTestNotification(
            getApplication(),
            _state.value.language,
            _state.value.gamification.currentStreak
        )
    }

    // ==================== PROGRAM SELECTION ====================

    fun selectProgramTemplate(templateKey: String) {
        val current = _state.value
        val newProg = ProgramGenerator.generateProgram(current.profile, templateKey, todayIso())
        persist(
            current.copy(
                activeProgram = newProg,
                pendingSuggestions = emptyList()
            )
        )
    }

    fun regenerateCurrentProgram() {
        val current = _state.value
        val key = current.activeProgram?.templateKey ?: "adaptive_custom"
        val newProg = ProgramGenerator.generateProgram(current.profile, key, todayIso())
        persist(current.copy(activeProgram = newProg, pendingSuggestions = emptyList()))
    }

    // ==================== WORKOUT SESSION ====================

    fun startWorkout(dayPlan: WorkoutDayPlan) {
        val current = _state.value
        val initialWeights = mutableMapOf<String, Float?>()
        dayPlan.exercises.forEach { planned ->
            val savedWeight = current.exerciseProgress[planned.exerciseId]?.currentWeightKg
            initialWeights[planned.exerciseId] = savedWeight ?: planned.weightKg
        }
        val firstEx = dayPlan.exercises.firstOrNull()?.let { ExerciseCatalog.findById(it.exerciseId) }
        val firstPlanned = dayPlan.exercises.firstOrNull()
        val initialTimer = if (firstEx?.isTimeBased == true && firstPlanned != null) firstPlanned.repsOrSec else 0
        val initialPhase = if (firstEx?.isTimeBased == true && firstEx.isUnilateral) UnilateralPhase.RIGHT else UnilateralPhase.NONE

        _postSummary.value = null
        _activeSession.value = ActiveSessionState(
            dayPlan = dayPlan,
            currentExerciseIndex = 0,
            loggedWeights = initialWeights,
            exerciseTimerRemainingSec = initialTimer,
            unilateralPhase = initialPhase
        )
    }

    fun startCardioSession(minutes: Int) {
        val day = ProgramGenerator.generateCardioSession(minutes, _state.value.profile)
        startWorkout(day)
    }

    fun startExpressSession(focus: FocusArea) {
        val day = ProgramGenerator.generateExpressDay(focus, _state.value.profile)
        startWorkout(day)
    }

    fun cancelWorkoutSession() {
        _activeSession.value = null
    }

    fun selectExerciseInSession(index: Int) {
        val session = _activeSession.value ?: return
        if (index !in session.dayPlan.exercises.indices) return
        val effectiveId = session.effectiveExerciseId(index)
        val ex = ExerciseCatalog.findById(effectiveId)
        val planned = session.dayPlan.exercises[index]
        val phase = if (ex?.isTimeBased == true && ex.isUnilateral) UnilateralPhase.RIGHT else UnilateralPhase.NONE
        _activeSession.value = session.copy(
            currentExerciseIndex = index,
            exerciseTimerRemainingSec = if (ex?.isTimeBased == true) planned.repsOrSec else 0,
            exerciseTimerRunning = false,
            unilateralPhase = phase
        )
    }

    fun toggleSetCompleted(exerciseIndex: Int, stepKey: Int) {
        val session = _activeSession.value ?: return
        val planned = session.dayPlan.exercises.getOrNull(exerciseIndex) ?: return
        val key = session.effectiveExerciseId(exerciseIndex)
        val ex = ExerciseCatalog.findById(key)
        val currentSet = session.completedSetsByExercise[key].orEmpty().toMutableSet()
        val added = if (stepKey in currentSet) {
            currentSet.remove(stepKey)
            false
        } else {
            currentSet.add(stepKey)
            true
        }
        val updatedMap = session.completedSetsByExercise.toMutableMap()
        updatedMap[key] = currentSet

        // For rep-based unilateral exercises, stepKey encodes (setNum-1)*2 + (0=Right, 1=Left).
        // Only start rest timer when BOTH sides of that set are checked!
        val shouldStartRest = if (added && ex?.isUnilateral == true && !ex.isTimeBased) {
            val pairKey = if (stepKey % 2 == 1) stepKey + 1 else stepKey - 1
            pairKey in currentSet
        } else {
            added
        }

        val nextRest = if (shouldStartRest) planned.restSec else session.restRemainingSec
        _activeSession.value = session.copy(
            completedSetsByExercise = updatedMap,
            restRemainingSec = nextRest,
            restTotalSec = if (shouldStartRest) planned.restSec else session.restTotalSec,
            exerciseTimerRunning = false
        )
    }

    fun adjustSessionWeight(exerciseId: String, deltaKg: Float) {
        val session = _activeSession.value ?: return
        val currentWeight = session.loggedWeights[exerciseId] ?: 0f
        val nextWeight = (currentWeight + deltaKg).coerceIn(0f, 300f)
        val map = session.loggedWeights.toMutableMap()
        map[exerciseId] = nextWeight
        _activeSession.value = session.copy(loggedWeights = map)
    }

    fun swapCurrentExerciseToBodyweight() {
        val session = _activeSession.value ?: return
        val idx = session.currentExerciseIndex
        val currentId = session.effectiveExerciseId(idx)
        val profile = _state.value.profile
        val fallback = ExerciseCatalog.bodyweightAlternative(
            currentId,
            profile.injuryZones,
            profile.excludedExerciseIds
        ) ?: return
        val updatedSwaps = session.activeExerciseIds.toMutableMap()
        updatedSwaps[idx] = fallback.id
        val planned = session.dayPlan.exercises[idx]
        val phase = if (fallback.isTimeBased && fallback.isUnilateral) UnilateralPhase.RIGHT else UnilateralPhase.NONE
        _activeSession.value = session.copy(
            activeExerciseIds = updatedSwaps,
            exerciseTimerRemainingSec = if (fallback.isTimeBased) planned.repsOrSec else 0,
            exerciseTimerRunning = false,
            unilateralPhase = phase
        )
    }

    fun excludeAndReplaceCurrentExercise() {
        val session = _activeSession.value ?: return
        val idx = session.currentExerciseIndex
        val currentId = session.effectiveExerciseId(idx)
        val current = _state.value
        val nextExcluded = current.profile.excludedExerciseIds + currentId
        val avoidIds = session.dayPlan.exercises.indices.map { session.effectiveExerciseId(it) }.toSet()

        val replacement = ExerciseCatalog.safeReplacement(
            exerciseId = currentId,
            owned = current.profile.equipment,
            injuries = current.profile.injuryZones,
            excludedIds = nextExcluded,
            avoidIds = avoidIds
        )

        val updatedProfile = current.profile.copy(excludedExerciseIds = nextExcluded)
        var updatedProgram = current.activeProgram
        if (replacement != null && updatedProgram != null && session.dayPlan.dayIndex >= 0) {
            updatedProgram = updatedProgram.copy(
                days = updatedProgram.days.map { d ->
                    if (d.dayIndex != session.dayPlan.dayIndex) d
                    else d.copy(
                        exercises = d.exercises.map { p ->
                            if (p.exerciseId == currentId) {
                                p.copy(
                                    exerciseId = replacement.id,
                                    sets = replacement.baseSets,
                                    repsOrSec = replacement.baseRepsOrSec,
                                    restSec = replacement.baseRestSec
                                )
                            } else p
                        }
                    )
                }
            )
        }
        persist(
            current.copy(
                profile = updatedProfile,
                activeProgram = updatedProgram,
                pendingSuggestions = current.pendingSuggestions.filterNot {
                    it.exerciseId == currentId || it.newExerciseId == currentId
                }
            )
        )

        if (replacement != null) {
            val updatedSwaps = session.activeExerciseIds.toMutableMap()
            updatedSwaps[idx] = replacement.id
            val planned = session.dayPlan.exercises[idx]
            val phase = if (replacement.isTimeBased && replacement.isUnilateral) UnilateralPhase.RIGHT else UnilateralPhase.NONE
            _activeSession.value = session.copy(
                activeExerciseIds = updatedSwaps,
                exerciseTimerRemainingSec = if (replacement.isTimeBased) planned.repsOrSec else 0,
                exerciseTimerRunning = false,
                unilateralPhase = phase
            )
        }
    }

    fun toggleExerciseTimer() {
        val session = _activeSession.value ?: return
        val idx = session.currentExerciseIndex
        val exId = session.effectiveExerciseId(idx)
        val ex = ExerciseCatalog.findById(exId) ?: return
        if (!ex.isTimeBased) return
        val planned = session.dayPlan.exercises[idx]
        val nextSec = if (session.exerciseTimerRemainingSec <= 0) planned.repsOrSec else session.exerciseTimerRemainingSec
        val phase = if (ex.isUnilateral && session.unilateralPhase == UnilateralPhase.NONE) {
            UnilateralPhase.RIGHT
        } else {
            session.unilateralPhase
        }
        _activeSession.value = session.copy(
            exerciseTimerRemainingSec = nextSec,
            exerciseTimerRunning = !session.exerciseTimerRunning,
            unilateralPhase = phase
        )
    }

    fun resetExerciseTimer() {
        val session = _activeSession.value ?: return
        val idx = session.currentExerciseIndex
        val exId = session.effectiveExerciseId(idx)
        val ex = ExerciseCatalog.findById(exId)
        val planned = session.dayPlan.exercises[idx]
        val phase = if (ex?.isTimeBased == true && ex.isUnilateral) UnilateralPhase.RIGHT else UnilateralPhase.NONE
        _activeSession.value = session.copy(
            exerciseTimerRemainingSec = planned.repsOrSec,
            exerciseTimerRunning = false,
            unilateralPhase = phase
        )
    }

    fun adjustRestTimer(deltaSec: Int) {
        val session = _activeSession.value ?: return
        val next = (session.restRemainingSec + deltaSec).coerceAtLeast(0)
        _activeSession.value = session.copy(restRemainingSec = next)
    }

    fun finishWorkoutSession() {
        val session = _activeSession.value ?: return
        val elapsedMinutes = (session.elapsedWorkoutSec / 60f).roundToInt().coerceAtLeast(1)
        val weightKg = _state.value.profile.weightKg

        var completedExercisesCount = 0
        var totalSetsDone = 0
        var totalBurned = 0f
        val completedIds = mutableListOf<String>()

        session.dayPlan.exercises.forEachIndexed { idx, planned ->
            val exId = session.effectiveExerciseId(idx)
            val ex = ExerciseCatalog.findById(exId)
            val rawChecked = session.completedSetsByExercise[exId]?.size ?: 0
            val setsDone = if (ex?.isUnilateral == true && !ex.isTimeBased) {
                (rawChecked + 1) / 2
            } else {
                rawChecked
            }
            if (setsDone > 0) {
                completedExercisesCount++
                totalSetsDone += setsDone
                completedIds.add(exId)
                val met = ex?.metValue ?: 5.0f
                val sideMult = if (ex?.isUnilateral == true) 1.6f else 1.0f
                val hours = (setsDone * (35f * sideMult + planned.restSec * 0.4f)) / 3600f
                totalBurned += met * weightKg * hours
            }
        }

        if (totalSetsDone == 0) {
            totalSetsDone = session.dayPlan.exercises.sumOf { it.sets }
            completedExercisesCount = session.dayPlan.exercises.size
            session.dayPlan.exercises.forEachIndexed { idx, planned ->
                val exId = session.effectiveExerciseId(idx)
                completedIds.add(exId)
                val met = ExerciseCatalog.findById(exId)?.metValue ?: 5.0f
                val hours = (planned.sets * 45f) / 3600f
                totalBurned += met * weightKg * hours
            }
        }

        _activeSession.value = null
        _postSummary.value = PostWorkoutSummary(
            dayPlan = session.dayPlan,
            durationMinutes = maxOf(elapsedMinutes, (totalSetsDone * 1.3f).roundToInt().coerceAtLeast(5)),
            exercisesCompleted = completedExercisesCount,
            totalSets = totalSetsDone,
            estimatedCaloriesBurned = totalBurned.roundToInt().coerceAtLeast(35),
            completedExerciseIds = completedIds,
            loggedWeights = session.loggedWeights
        )
    }

    fun saveWorkoutWithRpe(rpe: RpeFeedback) {
        val summary = _postSummary.value ?: return
        if (summary.saved) return

        val current = _state.value
        val today = todayIso()
        val prevLevel = GamificationEngine.levelFromXp(current.gamification.totalXp)

        val effortBonus = if (rpe == RpeFeedback.HARD || rpe == RpeFeedback.EXHAUSTING) 15 else 0
        val workoutXp = 40 + (summary.totalSets * 5) + effortBonus

        val log = WorkoutLog(
            id = UUID.randomUUID().toString(),
            dateIso = today,
            timestampEpochMs = System.currentTimeMillis(),
            programDayTitle = summary.dayPlan.title,
            durationMinutes = summary.durationMinutes,
            exercisesCompleted = summary.exercisesCompleted,
            totalSets = summary.totalSets,
            estimatedCaloriesBurned = summary.estimatedCaloriesBurned,
            rpe = rpe,
            xpEarned = workoutXp,
            focusTag = summary.dayPlan.focusTag
        )

        var gam = GamificationEngine.recordActivity(current.gamification, today)
        val isEarlyBird = LocalTime.now().hour < 9
        gam = gam.copy(
            totalXp = gam.totalXp + workoutXp,
            earlyBirdCompleted = gam.earlyBirdCompleted || isEarlyBird
        )

        val nextProgram = current.activeProgram?.let { prog ->
            if (summary.dayPlan.dayIndex < 0) {
                prog
            } else {
                val nextWeekCount = prog.completedSessionsThisWeek + 1
                val advanceWeek = nextWeekCount >= prog.days.size.coerceAtLeast(1)
                val nextWeekNum = if (advanceWeek) {
                    if (prog.totalWeeks > 0) (prog.currentWeek + 1).coerceAtMost(prog.totalWeeks) else prog.currentWeek + 1
                } else {
                    prog.currentWeek
                }
                prog.copy(
                    completedSessionsThisWeek = if (advanceWeek) 0 else nextWeekCount,
                    totalCompletedSessions = prog.totalCompletedSessions + 1,
                    currentWeek = nextWeekNum
                )
            }
        }

        val (updatedProgress, updatedSuggestions) = ProgressionEngine.evaluateAfterWorkout(
            program = current.activeProgram,
            completedDayIndex = summary.dayPlan.dayIndex,
            completedExerciseIds = summary.completedExerciseIds,
            loggedWeights = summary.loggedWeights,
            rpe = rpe,
            progressMap = current.exerciseProgress,
            userEquipment = current.profile.equipment,
            existingSuggestions = current.pendingSuggestions,
            injuryZones = current.profile.injuryZones,
            excludedExerciseIds = current.profile.excludedExerciseIds
        )

        val newlyAddedSuggestions = updatedSuggestions.filter { s ->
            current.pendingSuggestions.none { it.id == s.id }
        }

        var nextState = current.copy(
            activeProgram = nextProgram,
            exerciseProgress = updatedProgress,
            pendingSuggestions = updatedSuggestions,
            workoutLogs = current.workoutLogs + log,
            gamification = gam
        )

        nextState = applyDailyQuestBonusAndAchievements(nextState, today)
        val afterGam = nextState.gamification
        val newlyUnlocked = GamificationEngine.allAchievements.filter {
            it.id in afterGam.unlockedAchievements && it.id !in current.gamification.unlockedAchievements
        }
        val newLevel = GamificationEngine.levelFromXp(afterGam.totalXp)

        persist(nextState)
        _postSummary.value = summary.copy(
            saved = true,
            xpEarned = afterGam.totalXp - current.gamification.totalXp,
            unlockedBadges = newlyUnlocked,
            newSuggestions = newlyAddedSuggestions,
            leveledUpTo = if (newLevel > prevLevel) newLevel else null
        )
    }

    fun dismissPostSummary() {
        _postSummary.value = null
    }

    // ==================== PROGRESSIVE OVERLOAD SUGGESTIONS ====================

    fun applyProgressionSuggestion(suggestion: ProgressionSuggestion) {
        val current = _state.value
        val today = todayIso()
        val (updatedProg, updatedProgress) = ProgressionEngine.applySuggestion(
            program = current.activeProgram,
            progressMap = current.exerciseProgress,
            suggestion = suggestion
        )
        val remaining = current.pendingSuggestions.filterNot { it.id == suggestion.id }
        val gam = current.gamification.copy(
            totalXp = current.gamification.totalXp + 25,
            completedOverloadCount = current.gamification.completedOverloadCount + 1
        )
        var nextState = current.copy(
            activeProgram = updatedProg,
            exerciseProgress = updatedProgress,
            pendingSuggestions = remaining,
            gamification = gam
        )
        nextState = applyDailyQuestBonusAndAchievements(nextState, today)
        val newBadges = GamificationEngine.allAchievements.filter {
            it.id in nextState.gamification.unlockedAchievements && it.id !in current.gamification.unlockedAchievements
        }
        persist(nextState)
        if (newBadges.isNotEmpty()) {
            _badgePopup.value = newBadges
        }
    }

    fun dismissProgressionSuggestion(suggestionId: String) {
        val current = _state.value
        persist(
            current.copy(
                pendingSuggestions = current.pendingSuggestions.filterNot { it.id == suggestionId }
            )
        )
    }

    // ==================== NUTRITION & WEIGHT ====================

    fun addCalorieEntry(calories: Int, proteinGrams: Int, note: String = "") {
        val cleanCal = calories.coerceIn(0, 6000)
        val cleanPro = proteinGrams.coerceIn(0, 350)
        if (cleanCal == 0 && cleanPro == 0) return

        val current = _state.value
        val today = todayIso()
        val entry = CalorieEntry(
            id = UUID.randomUUID().toString(),
            dateIso = today,
            timestampEpochMs = System.currentTimeMillis(),
            calories = cleanCal,
            proteinGrams = cleanPro,
            note = note.trim()
        )

        val todayLogsCount = current.calorieEntries.count { it.dateIso == today }
        val xpBonus = if (todayLogsCount < 5) 5 else 0
        var gam = GamificationEngine.recordActivity(current.gamification, today)
        gam = gam.copy(totalXp = gam.totalXp + xpBonus)

        var nextState = current.copy(
            calorieEntries = current.calorieEntries + entry,
            gamification = gam
        )
        nextState = applyDailyQuestBonusAndAchievements(nextState, today)
        val newBadges = GamificationEngine.allAchievements.filter {
            it.id in nextState.gamification.unlockedAchievements && it.id !in current.gamification.unlockedAchievements
        }
        persist(nextState)
        if (newBadges.isNotEmpty()) {
            _badgePopup.value = newBadges
        }
    }

    fun deleteCalorieEntry(entryId: String) {
        val current = _state.value
        persist(current.copy(calorieEntries = current.calorieEntries.filterNot { it.id == entryId }))
    }

    fun updateNutritionOverrides(customCalories: Int?, customProtein: Int?) {
        val current = _state.value
        val updatedProfile = current.profile.copy(
            customCalorieTarget = customCalories?.coerceIn(1100, 6000),
            customProteinTargetG = customProtein?.coerceIn(40, 300)
        )
        persist(current.copy(profile = updatedProfile))
    }

    fun logWeight(weightKg: Float) {
        val clean = weightKg.coerceIn(35f, 250f)
        val current = _state.value
        val today = todayIso()
        val updatedProfile = current.profile.copy(weightKg = clean)
        val nextWeights = upsertWeightEntry(current.weightHistory, today, clean)
        persist(current.copy(profile = updatedProfile, weightHistory = nextWeights))
    }

    // ==================== GAMIFICATION SHOP & POPUPS ====================

    fun buyStreakFreeze(): Boolean {
        val current = _state.value
        val gam = current.gamification
        if (gam.streakFreezes >= 3 || gam.totalXp < 250) return false
        val updatedGam = gam.copy(
            totalXp = gam.totalXp - 250,
            streakFreezes = gam.streakFreezes + 1
        )
        persist(current.copy(gamification = updatedGam))
        return true
    }

    fun dismissBadgePopup() {
        _badgePopup.value = emptyList()
    }

    // ==================== PROGRESS & DATA RESET ====================

    fun resetWorkoutAndGamificationProgress() {
        val current = _state.value
        val resetProg = current.activeProgram?.copy(
            currentWeek = 1,
            completedSessionsThisWeek = 0,
            totalCompletedSessions = 0
        )
        persist(
            current.copy(
                activeProgram = resetProg,
                exerciseProgress = emptyMap(),
                pendingSuggestions = emptyList(),
                workoutLogs = emptyList(),
                gamification = GamificationState()
            )
        )
    }

    fun resetNutritionLogs() {
        val current = _state.value
        persist(current.copy(calorieEntries = emptyList()))
    }

    fun resetAllData() {
        val current = _state.value
        val blank = AppState(
            language = current.language,
            theme = current.theme
        )
        _activeSession.value = null
        _postSummary.value = null
        _badgePopup.value = emptyList()
        persist(blank)
        ReminderScheduler.syncSchedule(getApplication(), blank.profile, _state.value.language)
    }

    // ==================== INTERNAL HELPERS ====================

    private fun upsertWeightEntry(
        existing: List<WeightEntry>,
        dateIso: String,
        weightKg: Float
    ): List<WeightEntry> {
        val filtered = existing.filterNot { it.dateIso == dateIso } + WeightEntry(dateIso, weightKg)
        return filtered.sortedBy { it.dateIso }.takeLast(60)
    }

    private fun applyDailyQuestBonusAndAchievements(state: AppState, today: String): AppState {
        val calcTargets = NutritionCalculator.calculateTargets(state.profile)
        val quests = GamificationEngine.evaluateDailyQuests(state, calcTargets, today)
        var gam = state.gamification
        if (quests.all { it.isCompleted } && today !in gam.claimedDailyBonusDates) {
            gam = gam.copy(
                totalXp = gam.totalXp + 50,
                allQuestsCompletedDays = gam.allQuestsCompletedDays + today,
                claimedDailyBonusDates = gam.claimedDailyBonusDates + today
            )
        }
        val stateWithBonus = state.copy(gamification = gam)
        val (gamAfterBadges, _) = GamificationEngine.evaluateAchievements(stateWithBonus, today)
        return stateWithBonus.copy(gamification = gamAfterBadges)
    }

    fun nextScheduledWorkoutDay(): WorkoutDayPlan? {
        val prog = _state.value.activeProgram ?: return null
        if (prog.days.isEmpty()) return null
        val idx = prog.totalCompletedSessions % prog.days.size
        return prog.days[idx]
    }
}
