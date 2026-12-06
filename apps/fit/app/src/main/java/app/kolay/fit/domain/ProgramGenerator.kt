package app.kolay.fit.domain

import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.model.BiText
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.Exercise
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.IntensityLevel
import app.kolay.fit.model.PlannedExercise
import app.kolay.fit.model.ProgramTemplate
import app.kolay.fit.model.UserProfile
import app.kolay.fit.model.WorkoutDayPlan
import app.kolay.fit.model.WorkoutProgram
import kotlin.math.roundToInt

object ProgramTemplateCatalog {
    val templates: List<ProgramTemplate> = listOf(
        ProgramTemplate(
            key = "adaptive_custom",
            title = BiText("Kişisel Akıllı Plan", "Personal Smart Plan"),
            description = BiText(
                "Yaş, beden, ekipman, odak alanların ve sürene göre tamamen sana özel plan.",
                "Tailored to your exact age, equipment, focus areas, and weekly schedule."
            ),
            defaultWeeks = 8,
            recommendedDaysPerWeek = 3,
            focusAreas = setOf(FocusArea.FULL_BODY),
            intensityHint = IntensityLevel.INTERMEDIATE
        ),
        ProgramTemplate(
            key = "starter_4w",
            title = BiText("4 Haftalık Başlangıç Kıvılcımı", "4-Week Starter Spark"),
            description = BiText(
                "Eklem dostu, alışkanlık kazandıran dengeli tüm vücut ve hafif kardiyo akışı.",
                "Joint-friendly full body & light cardio designed to lock in a lasting habit."
            ),
            defaultWeeks = 4,
            recommendedDaysPerWeek = 3,
            focusAreas = setOf(FocusArea.FULL_BODY, FocusArea.CARDIO, FocusArea.MOBILITY),
            intensityHint = IntensityLevel.BEGINNER
        ),
        ProgramTemplate(
            key = "upper_lower_8w",
            title = BiText("8 Haftalık Üst / Alt Güç", "8-Week Upper / Lower Split"),
            description = BiText(
                "Üst vücut, alt vücut ve core dengesiyle kademeli güç ve hacim artışı.",
                "Balanced upper body, lower body, and core progression for steady strength gains."
            ),
            defaultWeeks = 8,
            recommendedDaysPerWeek = 4,
            focusAreas = setOf(FocusArea.UPPER_BODY, FocusArea.LOWER_BODY, FocusArea.CORE),
            intensityHint = IntensityLevel.INTERMEDIATE
        ),
        ProgramTemplate(
            key = "transform_12w",
            title = BiText("12 Haftalık Uzun Dönüşüm", "12-Week Transformation"),
            description = BiText(
                "Uzun vadeli dönemlendirilmiş program: temel form, hacim artışı ve zirve dayanıklılık.",
                "Long-term periodized plan moving from solid foundation to volume and peak conditioning."
            ),
            defaultWeeks = 12,
            recommendedDaysPerWeek = 4,
            focusAreas = setOf(FocusArea.UPPER_BODY, FocusArea.LOWER_BODY, FocusArea.CARDIO, FocusArea.CORE),
            intensityHint = IntensityLevel.INTERMEDIATE
        ),
        ProgramTemplate(
            key = "home_bodyweight_6w",
            title = BiText("Evde Ekipmansız Hızlı Form", "6-Week Bodyweight Flow"),
            description = BiText(
                "Sıfır ekipmanla her yerde yapılabilen, progressif şınav, squat ve core zinciri.",
                "Zero-gear anywhere routine with progressive push-ups, squats, and core control."
            ),
            defaultWeeks = 6,
            recommendedDaysPerWeek = 3,
            focusAreas = setOf(FocusArea.UPPER_BODY, FocusArea.LOWER_BODY, FocusArea.CORE),
            intensityHint = IntensityLevel.INTERMEDIATE
        ),
        ProgramTemplate(
            key = "cardio_core_burn",
            title = BiText("Kardiyo & Core Nabız Yükseltici", "Cardio & Core Burn"),
            description = BiText(
                "Yağ yakımı ve kondisyon odaklı yüksek tempolu kardiyo + karın kombinasyonu.",
                "High-energy conditioning and core intervals built for fat loss and stamina."
            ),
            defaultWeeks = 8,
            recommendedDaysPerWeek = 4,
            focusAreas = setOf(FocusArea.CARDIO, FocusArea.CORE, FocusArea.FULL_BODY),
            intensityHint = IntensityLevel.INTERMEDIATE
        )
    )

    fun findTemplate(key: String): ProgramTemplate =
        templates.firstOrNull { it.key == key } ?: templates.first()
}

object ProgramGenerator {

    fun generateProgram(
        profile: UserProfile,
        templateKey: String = "adaptive_custom",
        todayIso: String
    ): WorkoutProgram {
        val template = ProgramTemplateCatalog.findTemplate(templateKey)
        val isCustom = templateKey == "adaptive_custom"

        val effectiveEquipment = if (templateKey == "home_bodyweight_6w") {
            setOf(Equipment.BODYWEIGHT)
        } else {
            ExerciseCatalog.effectiveEquipment(profile.equipment)
        }

        val effectiveFocus = if (isCustom && profile.focusAreas.isNotEmpty()) {
            profile.focusAreas
        } else {
            template.focusAreas
        }

        val effectiveIntensity = if (isCustom) profile.experienceLevel else {
            // Respect user's lower experience if they are beginner
            if (profile.experienceLevel == IntensityLevel.BEGINNER) IntensityLevel.BEGINNER
            else template.intensityHint
        }

        val daysCount = (if (isCustom) profile.daysPerWeek else profile.daysPerWeek.coerceIn(2, 6)).coerceIn(2, 6)
        val totalWeeks = if (isCustom) profile.programWeeks else template.defaultWeeks

        val heightM = (profile.heightCm.coerceIn(120, 230)) / 100f
        val bmi = profile.weightKg / (heightM * heightM)
        val preferLowImpact = profile.age >= 55 || bmi >= 32f || effectiveIntensity == IntensityLevel.BEGINNER

        val maxTier = when (effectiveIntensity) {
            IntensityLevel.BEGINNER -> 2
            IntensityLevel.INTERMEDIATE -> 4
            IntensityLevel.ADVANCED -> 5
        }

        val exerciseCount = when {
            profile.sessionMinutes <= 18 -> 4
            profile.sessionMinutes <= 35 -> 5
            profile.sessionMinutes <= 50 -> 7
            else -> 8
        }

        val available = ExerciseCatalog.availableFor(effectiveEquipment)
        val dayFocusSequence = buildDayFocusSequence(effectiveFocus, daysCount)

        val days = dayFocusSequence.mapIndexed { idx, dayFocus ->
            val picked = pickExercisesForDay(
                available = available,
                focus = dayFocus,
                desiredCount = exerciseCount,
                maxTier = maxTier,
                preferLowImpact = preferLowImpact,
                seedOffset = idx
            )
            val planned = picked.map { ex ->
                scaleExercise(ex, effectiveIntensity, profile.age, profile.sessionMinutes)
            }
            val estMinutes = estimateDurationMinutes(planned)
            WorkoutDayPlan(
                dayIndex = idx,
                title = dayTitle(idx + 1, dayFocus),
                subtitle = daySubtitle(dayFocus),
                focusTag = dayFocus,
                exercises = planned,
                estimatedMinutes = estMinutes
            )
        }

        return WorkoutProgram(
            id = "prog_${template.key}_${todayIso}",
            templateKey = template.key,
            title = template.title,
            description = template.description,
            totalWeeks = totalWeeks,
            currentWeek = 1,
            startDateIso = todayIso,
            days = days,
            completedSessionsThisWeek = 0,
            totalCompletedSessions = 0
        )
    }

    fun generateExpressDay(
        focus: FocusArea,
        profile: UserProfile
    ): WorkoutDayPlan {
        val available = ExerciseCatalog.availableFor(profile.equipment)
        val maxTier = if (profile.experienceLevel == IntensityLevel.BEGINNER) 2 else 3
        val preferLowImpact = profile.age >= 55 || profile.experienceLevel == IntensityLevel.BEGINNER
        val picked = pickExercisesForDay(
            available = available,
            focus = focus,
            desiredCount = 4,
            maxTier = maxTier,
            preferLowImpact = preferLowImpact,
            seedOffset = 0
        )
        val planned = picked.map { ex ->
            PlannedExercise(
                exerciseId = ex.id,
                sets = 2,
                repsOrSec = ex.baseRepsOrSec,
                restSec = 30
            )
        }
        return WorkoutDayPlan(
            dayIndex = -1,
            title = if (focus == FocusArea.MOBILITY) {
                BiText("Ekspres Mobilite & Esneme", "Express Mobility Flow")
            } else {
                BiText("Ekspres Hızlı Kardiyo", "Express Quick Cardio")
            },
            subtitle = BiText("Dinlenme günü hafif aktivite", "Light recovery day booster"),
            focusTag = focus,
            exercises = planned,
            estimatedMinutes = 12
        )
    }

    fun weekPhaseLabel(currentWeek: Int, totalWeeks: Int): BiText {
        if (totalWeeks <= 0) {
            return BiText("Sürekli Adaptif İlerleme", "Continuous Adaptive Flow")
        }
        val ratio = currentWeek.toFloat() / totalWeeks.toFloat()
        return when {
            currentWeek > 1 && currentWeek % 4 == 0 && currentWeek < totalWeeks ->
                BiText("Aktif Toparlanma Haftası", "Active Recovery Week")
            ratio <= 0.35f ->
                BiText("Temel & Form İnşası", "Foundation & Form")
            ratio <= 0.75f ->
                BiText("Hacim & Kademeli Yüklenme", "Volume & Progressive Load")
            else ->
                BiText("Güç & Zirve Kondisyon", "Peak Strength & Conditioning")
        }
    }

    private fun buildDayFocusSequence(focusAreas: Set<FocusArea>, daysCount: Int): List<FocusArea> {
        val clean = focusAreas.ifEmpty { setOf(FocusArea.FULL_BODY) }

        if (FocusArea.FULL_BODY in clean && clean.size == 1) {
            return List(daysCount) { idx ->
                when {
                    daysCount >= 4 && idx % 3 == 2 -> FocusArea.CARDIO
                    else -> FocusArea.FULL_BODY
                }
            }
        }

        val ordered = mutableListOf<FocusArea>()
        val priorityOrder = listOf(
            FocusArea.UPPER_BODY,
            FocusArea.LOWER_BODY,
            FocusArea.CARDIO,
            FocusArea.CORE,
            FocusArea.FULL_BODY,
            FocusArea.MOBILITY
        ).filter { it in clean }

        var i = 0
        while (ordered.size < daysCount) {
            ordered.add(priorityOrder[i % priorityOrder.size])
            i++
        }
        return ordered
    }

    private fun pickExercisesForDay(
        available: List<Exercise>,
        focus: FocusArea,
        desiredCount: Int,
        maxTier: Int,
        preferLowImpact: Boolean,
        seedOffset: Int
    ): List<Exercise> {
        val filtered = available.filter { ex ->
            ex.difficultyTier <= maxTier && (!preferLowImpact || ex.lowImpact)
        }.ifEmpty {
            available.filter { it.difficultyTier <= maxTier }.ifEmpty { available }
        }

        val selected = mutableListOf<Exercise>()

        fun addFromPool(pool: List<Exercise>, count: Int) {
            if (pool.isEmpty() || count <= 0) return
            // Prefer non-bodyweight (owned gear) first if user selected equipment beyond bodyweight,
            // while keeping variety via seedOffset.
            val sorted = pool.sortedWith(
                compareByDescending<Exercise> { it.requiredEquipment != Equipment.BODYWEIGHT }
                    .thenByDescending { it.difficultyTier }
            )
            var added = 0
            val start = seedOffset % sorted.size
            for (step in sorted.indices) {
                val item = sorted[(start + step) % sorted.size]
                if (selected.none { it.id == item.id }) {
                    selected.add(item)
                    added++
                    if (added >= count || selected.size >= desiredCount) break
                }
            }
        }

        when (focus) {
            FocusArea.UPPER_BODY -> {
                addFromPool(filtered.filter { it.focusArea == FocusArea.UPPER_BODY }, desiredCount - 1)
                addFromPool(filtered.filter { it.focusArea == FocusArea.CORE }, 1)
            }
            FocusArea.LOWER_BODY -> {
                addFromPool(filtered.filter { it.focusArea == FocusArea.LOWER_BODY }, desiredCount - 1)
                addFromPool(filtered.filter { it.focusArea == FocusArea.CORE }, 1)
            }
            FocusArea.CARDIO -> {
                addFromPool(filtered.filter { it.focusArea == FocusArea.CARDIO }, (desiredCount * 2) / 3)
                addFromPool(filtered.filter { it.focusArea == FocusArea.CORE }, 1)
                addFromPool(filtered.filter { it.focusArea == FocusArea.LOWER_BODY }, 1)
            }
            FocusArea.CORE -> {
                addFromPool(filtered.filter { it.focusArea == FocusArea.CORE }, desiredCount - 1)
                addFromPool(filtered.filter { it.focusArea == FocusArea.MOBILITY }, 1)
            }
            FocusArea.MOBILITY -> {
                addFromPool(filtered.filter { it.focusArea == FocusArea.MOBILITY }, desiredCount)
            }
            FocusArea.FULL_BODY -> {
                addFromPool(filtered.filter { it.focusArea == FocusArea.UPPER_BODY }, 2)
                addFromPool(filtered.filter { it.focusArea == FocusArea.LOWER_BODY }, 2)
                addFromPool(filtered.filter { it.focusArea == FocusArea.CORE }, 1)
                addFromPool(filtered.filter { it.focusArea == FocusArea.CARDIO }, 1)
                addFromPool(filtered.filter { it.focusArea == FocusArea.MOBILITY }, 1)
            }
        }

        // Top up from matching focus or full pool if still short
        if (selected.size < desiredCount) {
            addFromPool(filtered.filter { it.focusArea == focus }, desiredCount - selected.size)
        }
        if (selected.size < desiredCount) {
            addFromPool(available, desiredCount - selected.size)
        }

        return selected.take(desiredCount)
    }

    private fun scaleExercise(
        ex: Exercise,
        intensity: IntensityLevel,
        age: Int,
        sessionMinutes: Int
    ): PlannedExercise {
        val setDelta = when {
            sessionMinutes <= 18 -> -1
            intensity == IntensityLevel.ADVANCED && sessionMinutes >= 45 -> 1
            else -> 0
        }
        val sets = (ex.baseSets + setDelta).coerceIn(2, 4)

        val repFactor = when (intensity) {
            IntensityLevel.BEGINNER -> 0.85f
            IntensityLevel.INTERMEDIATE -> 1.0f
            IntensityLevel.ADVANCED -> 1.15f
        }
        val repsOrSec = if (ex.isTimeBased) {
            (((ex.baseRepsOrSec * repFactor) / 5f).roundToInt() * 5).coerceIn(15, 60)
        } else {
            (ex.baseRepsOrSec * repFactor).roundToInt().coerceIn(5, 25)
        }

        val extraRestForAge = if (age >= 55) 15 else 0
        val restSec = (ex.baseRestSec + extraRestForAge).coerceIn(20, 120)

        val defaultWeight = when (ex.requiredEquipment) {
            Equipment.DUMBBELLS -> if (intensity == IntensityLevel.BEGINNER) 5f else 10f
            Equipment.KETTLEBELL -> if (intensity == IntensityLevel.BEGINNER) 8f else 12f
            Equipment.BARBELL_BENCH -> if (intensity == IntensityLevel.BEGINNER) 20f else 35f
            Equipment.FULL_GYM -> 20f
            else -> null
        }

        return PlannedExercise(
            exerciseId = ex.id,
            sets = sets,
            repsOrSec = repsOrSec,
            restSec = restSec,
            weightKg = defaultWeight
        )
    }

    private fun estimateDurationMinutes(exercises: List<PlannedExercise>): Int {
        val totalSec = exercises.sumOf { p ->
            val workSecPerSet = 35
            p.sets * workSecPerSet + (p.sets * p.restSec)
        } + 120 // warm-up/transition buffer
        return (totalSec / 60f).roundToInt().coerceAtLeast(10)
    }

    private fun dayTitle(dayNumber: Int, focus: FocusArea): BiText = when (focus) {
        FocusArea.UPPER_BODY -> BiText("Gün $dayNumber · Üst Vücut Gücü", "Day $dayNumber · Upper Body")
        FocusArea.LOWER_BODY -> BiText("Gün $dayNumber · Alt Vücut & Denge", "Day $dayNumber · Lower Body")
        FocusArea.CARDIO -> BiText("Gün $dayNumber · Kardiyo & Nabız", "Day $dayNumber · Cardio Burn")
        FocusArea.CORE -> BiText("Gün $dayNumber · Merkez & Karın", "Day $dayNumber · Core Focus")
        FocusArea.FULL_BODY -> BiText("Gün $dayNumber · Tüm Vücut Akışı", "Day $dayNumber · Full Body")
        FocusArea.MOBILITY -> BiText("Gün $dayNumber · Esneme & Mobilite", "Day $dayNumber · Mobility")
    }

    private fun daySubtitle(focus: FocusArea): BiText = when (focus) {
        FocusArea.UPPER_BODY -> BiText("İtiş, çekiş ve duruş odaklı", "Push, pull & posture strength")
        FocusArea.LOWER_BODY -> BiText("Bacak, kalça ve denge gelişimi", "Legs, glutes & stability")
        FocusArea.CARDIO -> BiText("Kondisyon ve kalori yakımı", "Endurance & energy burn")
        FocusArea.CORE -> BiText("Omurga sağlığı ve karın gücü", "Spine stability & core power")
        FocusArea.FULL_BODY -> BiText("Dengeli tam vücut çalışması", "Balanced head-to-toe session")
        FocusArea.MOBILITY -> BiText("Eklem açısı ve rahatlama", "Joint range & recovery")
    }
}
