package app.kolay.fit.domain

import app.kolay.fit.data.ExerciseCatalog
import app.kolay.fit.model.BiText
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.Exercise
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.IntensityLevel
import app.kolay.fit.model.MovementPattern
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
                "Yaş, beden, ekipman, sakatlık koruması ve odak alanlarına göre tamamen sana özel dengeli plan.",
                "Balanced plan tailored to your body, equipment, injury exclusions, focus areas, and schedule."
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
                "Eklem dostu, alışkanlık kazandıran dengeli tüm vücut ve tempolu kardiyo akışı.",
                "Joint-friendly full body & brisk cardio designed to build a lasting habit."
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
                "İtiş-çekiş simetrili üst vücut, alt vücut, core ve kardiyo bitirişleriyle güç artışı.",
                "Push-pull balanced upper body, lower body, core, and cardio conditioning split."
            ),
            defaultWeeks = 8,
            recommendedDaysPerWeek = 4,
            focusAreas = setOf(FocusArea.UPPER_BODY, FocusArea.LOWER_BODY, FocusArea.CARDIO),
            intensityHint = IntensityLevel.INTERMEDIATE
        ),
        ProgramTemplate(
            key = "transform_12w",
            title = BiText("12 Haftalık Uzun Dönüşüm", "12-Week Transformation"),
            description = BiText(
                "Uzun vadeli dönemlendirilmiş program: temel form, hacim artışı ve zirve kondisyon.",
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
                "Sıfır ekipmanla her yerde yapılabilen, simetrik itiş/çekiş, squat ve kardiyo zinciri.",
                "Zero-gear anywhere routine with symmetric push/pull, squats, core, and cardio."
            ),
            defaultWeeks = 6,
            recommendedDaysPerWeek = 3,
            focusAreas = setOf(FocusArea.FULL_BODY, FocusArea.CARDIO),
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
            if (profile.experienceLevel == IntensityLevel.BEGINNER) IntensityLevel.BEGINNER
            else template.intensityHint
        }

        val daysCount = profile.daysPerWeek.coerceIn(2, 6)
        val totalWeeks = if (isCustom) profile.programWeeks else template.defaultWeeks

        val heightM = profile.heightCm.coerceIn(120, 230) / 100f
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

        val available = ExerciseCatalog.availableFor(
            owned = effectiveEquipment,
            injuries = profile.injuryZones,
            excludedIds = profile.excludedExerciseIds
        )
        val includeCardio = profile.includeCardio || FocusArea.CARDIO in effectiveFocus
        val dayFocusSequence = buildDayFocusSequence(effectiveFocus, daysCount, includeCardio)

        val days = dayFocusSequence.mapIndexed { idx, dayFocus ->
            val picked = pickExercisesForDay(
                available = available,
                focus = dayFocus,
                desiredCount = exerciseCount,
                maxTier = maxTier,
                preferLowImpact = preferLowImpact,
                includeCardioFinisher = includeCardio,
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
            id = "prog_${template.key}_$todayIso",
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

    fun generateCardioSession(minutes: Int, profile: UserProfile): WorkoutDayPlan {
        val available = ExerciseCatalog.availableFor(
            owned = profile.equipment,
            injuries = profile.injuryZones,
            excludedIds = profile.excludedExerciseIds
        )
        val maxTier = if (profile.experienceLevel == IntensityLevel.BEGINNER) 2 else 4
        val preferLowImpact = profile.age >= 55 || profile.experienceLevel == IntensityLevel.BEGINNER
        val count = when {
            minutes <= 12 -> 4
            minutes <= 22 -> 6
            else -> 8
        }
        val picked = pickExercisesForDay(
            available = available,
            focus = FocusArea.CARDIO,
            desiredCount = count,
            maxTier = maxTier,
            preferLowImpact = preferLowImpact,
            includeCardioFinisher = true,
            seedOffset = minutes % 3
        )
        val setsCount = if (minutes >= 25) 3 else 2
        val planned = picked.map { ex ->
            PlannedExercise(
                exerciseId = ex.id,
                sets = setsCount,
                repsOrSec = if (ex.isTimeBased) 40 else 12,
                restSec = 25
            )
        }
        return WorkoutDayPlan(
            dayIndex = -1,
            title = BiText("Hızlı Kardiyo ($minutes dk)", "Express Cardio ($minutes min)"),
            subtitle = BiText("Kalp atışı & yağ yakımı HIIT akışı", "Heart-rate & fat-burn intervals"),
            focusTag = FocusArea.CARDIO,
            exercises = planned,
            estimatedMinutes = minutes
        )
    }

    fun generateExpressDay(
        focus: FocusArea,
        profile: UserProfile
    ): WorkoutDayPlan {
        if (focus == FocusArea.CARDIO) {
            return generateCardioSession(12, profile)
        }
        val available = ExerciseCatalog.availableFor(
            owned = profile.equipment,
            injuries = profile.injuryZones,
            excludedIds = profile.excludedExerciseIds
        )
        val maxTier = if (profile.experienceLevel == IntensityLevel.BEGINNER) 2 else 3
        val preferLowImpact = profile.age >= 55 || profile.experienceLevel == IntensityLevel.BEGINNER
        val picked = pickExercisesForDay(
            available = available,
            focus = focus,
            desiredCount = 4,
            maxTier = maxTier,
            preferLowImpact = preferLowImpact,
            includeCardioFinisher = false,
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
            title = BiText("Ekspres Mobilite & Esneme", "Express Mobility Flow"),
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

    private fun buildDayFocusSequence(
        focusAreas: Set<FocusArea>,
        daysCount: Int,
        includeCardio: Boolean
    ): List<FocusArea> {
        val clean = focusAreas.ifEmpty { setOf(FocusArea.FULL_BODY) }

        if (FocusArea.FULL_BODY in clean && clean.size == 1) {
            return List(daysCount) { idx ->
                when {
                    includeCardio && daysCount >= 3 && idx == daysCount - 1 -> FocusArea.CARDIO
                    else -> FocusArea.FULL_BODY
                }
            }
        }

        val priorityOrder = listOf(
            FocusArea.UPPER_BODY,
            FocusArea.LOWER_BODY,
            FocusArea.CARDIO,
            FocusArea.CORE,
            FocusArea.FULL_BODY,
            FocusArea.MOBILITY
        ).filter { it in clean }.toMutableList()

        if (includeCardio && FocusArea.CARDIO !in priorityOrder && priorityOrder != listOf(FocusArea.MOBILITY) && daysCount >= 3) {
            priorityOrder.add(FocusArea.CARDIO)
        }

        val ordered = mutableListOf<FocusArea>()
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
        includeCardioFinisher: Boolean,
        seedOffset: Int
    ): List<Exercise> {
        val filtered = available.filter { ex ->
            ex.difficultyTier <= maxTier && (!preferLowImpact || ex.lowImpact)
        }.ifEmpty {
            available.filter { it.difficultyTier <= maxTier }.ifEmpty { available }
        }

        val selected = mutableListOf<Exercise>()

        fun addOneFrom(pool: List<Exercise>): Boolean {
            if (pool.isEmpty() || selected.size >= desiredCount) return false
            val sorted = pool.sortedWith(
                compareByDescending<Exercise> { it.requiredEquipment != Equipment.BODYWEIGHT }
                    .thenByDescending { it.difficultyTier }
            )
            val start = seedOffset % sorted.size
            for (step in sorted.indices) {
                val item = sorted[(start + step) % sorted.size]
                if (selected.none { it.id == item.id }) {
                    selected.add(item)
                    return true
                }
            }
            return false
        }

        fun addCountFrom(pool: List<Exercise>, count: Int) {
            repeat(count) {
                if (!addOneFrom(pool)) return
            }
        }

        val pushes = filtered.filter { it.movementPattern == MovementPattern.PUSH }
        val pulls = filtered.filter { it.movementPattern == MovementPattern.PULL }
        val quads = filtered.filter { it.movementPattern == MovementPattern.QUAD }
        val hinges = filtered.filter { it.movementPattern == MovementPattern.HINGE }
        val cores = filtered.filter { it.movementPattern == MovementPattern.CORE }
        val cardios = filtered.filter { it.movementPattern == MovementPattern.CARDIO }
        val mobilities = filtered.filter { it.movementPattern == MovementPattern.MOBILITY }

        when (focus) {
            FocusArea.UPPER_BODY -> {
                val hasFinisher = includeCardioFinisher && desiredCount >= 5 && cardios.isNotEmpty()
                val upperSlots = (desiredCount - 1 - (if (hasFinisher) 1 else 0)).coerceAtLeast(2)
                val pairs = upperSlots / 2
                for (p in 0 until pairs) {
                    addOneFrom(pushes)
                    addOneFrom(pulls)
                }
                if (upperSlots % 2 == 1) {
                    if (!addOneFrom(pulls)) addOneFrom(pushes)
                }
                addOneFrom(cores)
                if (hasFinisher) addOneFrom(cardios)
            }

            FocusArea.LOWER_BODY -> {
                val hasFinisher = includeCardioFinisher && desiredCount >= 5 && cardios.isNotEmpty()
                val lowerSlots = (desiredCount - 1 - (if (hasFinisher) 1 else 0)).coerceAtLeast(2)
                val pairs = lowerSlots / 2
                for (p in 0 until pairs) {
                    addOneFrom(quads)
                    addOneFrom(hinges)
                }
                if (lowerSlots % 2 == 1) {
                    if (!addOneFrom(quads)) addOneFrom(hinges)
                }
                addOneFrom(cores)
                if (hasFinisher) addOneFrom(cardios)
            }

            FocusArea.CARDIO -> {
                val cardioSlots = ((desiredCount * 2) / 3).coerceAtLeast(2)
                addCountFrom(cardios, cardioSlots)
                addOneFrom(cores)
                addOneFrom(mobilities)
            }

            FocusArea.CORE -> {
                addCountFrom(cores, (desiredCount - 2).coerceAtLeast(2))
                if (includeCardioFinisher) addOneFrom(cardios)
                addOneFrom(mobilities)
            }

            FocusArea.MOBILITY -> {
                addCountFrom(mobilities, desiredCount)
            }

            FocusArea.FULL_BODY -> {
                // Core balanced circuit: Push + Pull + Quad + Hinge + Core + Cardio
                addOneFrom(pushes)
                addOneFrom(pulls)
                addOneFrom(quads)
                if (desiredCount >= 6 || !includeCardioFinisher) {
                    addOneFrom(hinges)
                }
                addOneFrom(cores)
                if (includeCardioFinisher) {
                    addOneFrom(cardios)
                } else {
                    addOneFrom(hinges)
                }
                // Scale remaining slots symmetrically for 45/60 min sessions
                while (selected.size < desiredCount) {
                    val before = selected.size
                    addOneFrom(pushes)
                    addOneFrom(pulls)
                    addOneFrom(hinges)
                    addOneFrom(quads)
                    if (includeCardioFinisher) addOneFrom(cardios)
                    if (selected.size == before) break
                }
            }
        }

        // Fallback top-up from matching focus or entire safe pool
        if (selected.size < desiredCount) {
            addCountFrom(filtered.filter { it.focusArea == focus }, desiredCount - selected.size)
        }
        if (selected.size < desiredCount) {
            addCountFrom(available, desiredCount - selected.size)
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
            val ex = ExerciseCatalog.findById(p.exerciseId)
            val sides = if (ex?.isUnilateral == true) 2 else 1
            val workSecPerSet = 35 * sides
            p.sets * workSecPerSet + (p.sets * p.restSec)
        } + 120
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
        FocusArea.UPPER_BODY -> BiText("İtiş-çekiş dengeli üst gövde", "Balanced push & pull strength")
        FocusArea.LOWER_BODY -> BiText("Bacak, kalça ve denge gelişimi", "Legs, glutes & stability")
        FocusArea.CARDIO -> BiText("Kondisyon ve kalori yakımı", "Endurance & energy burn")
        FocusArea.CORE -> BiText("Omurga sağlığı ve karın gücü", "Spine stability & core power")
        FocusArea.FULL_BODY -> BiText("Simetrik tüm vücut + kardiyo", "Symmetric full-body + cardio")
        FocusArea.MOBILITY -> BiText("Eklem açısı ve rahatlama", "Joint range & recovery")
    }
}
