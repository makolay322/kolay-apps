package app.kolay.fit.domain

import app.kolay.fit.model.AchievementCategory
import app.kolay.fit.model.AchievementDef
import app.kolay.fit.model.AppState
import app.kolay.fit.model.BiText
import app.kolay.fit.model.DailyQuest
import app.kolay.fit.model.GamificationState
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object GamificationEngine {

    private val levelThresholds = listOf(
        0, 100, 250, 450, 700, 1000, 1400, 1900, 2500, 3200,
        4000, 4900, 5900, 7000, 8200, 9500, 11000, 13000, 15500, 18500
    )

    fun levelFromXp(xp: Int): Int {
        var lvl = 1
        for (i in 1 until levelThresholds.size) {
            if (xp >= levelThresholds[i]) lvl = i + 1 else break
        }
        return lvl
    }

    fun xpBoundsForLevel(level: Int): Pair<Int, Int> {
        val idx = (level - 1).coerceIn(0, levelThresholds.lastIndex)
        val floor = levelThresholds[idx]
        val ceil = if (idx + 1 < levelThresholds.size) levelThresholds[idx + 1] else floor + 3000
        return floor to ceil
    }

    fun xpProgressFraction(xp: Int): Float {
        val lvl = levelFromXp(xp)
        val (floor, ceil) = xpBoundsForLevel(lvl)
        val span = (ceil - floor).coerceAtLeast(1)
        return ((xp - floor).toFloat() / span).coerceIn(0f, 1f)
    }

    fun rankTitle(level: Int): BiText = when {
        level <= 2 -> BiText("Kıvılcım", "Spark")
        level <= 4 -> BiText("Isınan Koşucu", "Rising Mover")
        level <= 7 -> BiText("Ritim Ustası", "Rhythm Builder")
        level <= 10 -> BiText("Çelik İrade", "Iron Habit")
        level <= 14 -> BiText("Yıldız Atlet", "Star Athlete")
        else -> BiText("Takımyıldız Efsanesi", "Constellation Legend")
    }

    fun recordActivity(state: GamificationState, todayIso: String): GamificationState {
        val updatedDates = state.activeDates + todayIso
        val lastIso = state.lastActiveDateIso
        if (lastIso == null) {
            return state.copy(
                currentStreak = 1,
                longestStreak = maxOf(state.longestStreak, 1),
                lastActiveDateIso = todayIso,
                activeDates = updatedDates
            )
        }
        if (lastIso == todayIso) {
            return state.copy(activeDates = updatedDates)
        }

        val lastDate = runCatching { LocalDate.parse(lastIso) }.getOrNull()
        val todayDate = runCatching { LocalDate.parse(todayIso) }.getOrNull()
        if (lastDate == null || todayDate == null) {
            return state.copy(
                currentStreak = 1,
                longestStreak = maxOf(state.longestStreak, 1),
                lastActiveDateIso = todayIso,
                activeDates = updatedDates
            )
        }

        val gap = ChronoUnit.DAYS.between(lastDate, todayDate).toInt()
        return when {
            gap <= 0 -> state.copy(activeDates = updatedDates)
            gap == 1 -> {
                val nextStreak = state.currentStreak + 1
                val milestoneFreeze = if (nextStreak % 7 == 0 && state.streakFreezes < 3) 1 else 0
                state.copy(
                    currentStreak = nextStreak,
                    longestStreak = maxOf(state.longestStreak, nextStreak),
                    lastActiveDateIso = todayIso,
                    streakFreezes = (state.streakFreezes + milestoneFreeze).coerceAtMost(3),
                    activeDates = updatedDates
                )
            }
            gap == 2 && state.streakFreezes > 0 -> {
                val nextStreak = state.currentStreak + 1
                val yesterdayIso = todayDate.minusDays(1).toString()
                state.copy(
                    currentStreak = nextStreak,
                    longestStreak = maxOf(state.longestStreak, nextStreak),
                    lastActiveDateIso = todayIso,
                    streakFreezes = (state.streakFreezes - 1).coerceAtLeast(0),
                    lastFreezeUsedDateIso = yesterdayIso,
                    activeDates = updatedDates
                )
            }
            else -> {
                state.copy(
                    currentStreak = 1,
                    longestStreak = maxOf(state.longestStreak, 1),
                    lastActiveDateIso = todayIso,
                    activeDates = updatedDates
                )
            }
        }
    }

    /**
     * Checks whether the current streak is still alive on startup (without mutating if user simply hasn't
     * logged today yet). If gap >= 2 and no freeze can rescue it, resets active streak to 0.
     */
    fun refreshStreakOnStartup(state: GamificationState, todayIso: String): GamificationState {
        val lastIso = state.lastActiveDateIso ?: return state
        val lastDate = runCatching { LocalDate.parse(lastIso) }.getOrNull() ?: return state
        val todayDate = runCatching { LocalDate.parse(todayIso) }.getOrNull() ?: return state
        val gap = ChronoUnit.DAYS.between(lastDate, todayDate).toInt()
        return when {
            gap <= 1 -> state
            gap == 2 && state.streakFreezes > 0 -> state // freeze still ready to rescue if user acts today
            else -> state.copy(currentStreak = 0)
        }
    }

    fun evaluateDailyQuests(
        state: AppState,
        targets: NutritionTargets,
        todayIso: String
    ): List<DailyQuest> {
        val todayWorkoutDone = state.workoutLogs.any { it.dateIso == todayIso }
        val todayEntries = state.calorieEntries.filter { it.dateIso == todayIso }
        val todayCalories = todayEntries.sumOf { it.calories }
        val todayProtein = todayEntries.sumOf { it.proteinGrams }

        val proteinGoalThreshold = (targets.proteinGrams * 0.8f).toInt().coerceAtLeast(30)
        val calGoalThreshold = (targets.calorieTarget * 0.5f).toInt().coerceAtLeast(600)

        return listOf(
            DailyQuest(
                id = "quest_workout",
                title = BiText("Günün Hareketi", "Move Today"),
                subtitle = BiText("Bir antrenman veya ekspres seans tamamla", "Complete 1 workout or express flow"),
                current = if (todayWorkoutDone) 1 else 0,
                target = 1,
                xpReward = 40
            ),
            DailyQuest(
                id = "quest_protein",
                title = BiText("Protein Gücü", "Protein Power"),
                subtitle = BiText(
                    "Günlük hedefin %80'ine ulaş (${proteinGoalThreshold}g)",
                    "Hit 80% of your daily protein (${proteinGoalThreshold}g)"
                ),
                current = todayProtein.coerceAtMost(proteinGoalThreshold),
                target = proteinGoalThreshold,
                xpReward = 30
            ),
            DailyQuest(
                id = "quest_calorie",
                title = BiText("Yakıt Takibi", "Fuel Check-in"),
                subtitle = BiText(
                    "En az ${calGoalThreshold} kcal beslenme kaydı gir",
                    "Log at least ${calGoalThreshold} kcal today"
                ),
                current = if (todayEntries.isEmpty()) 0 else todayCalories.coerceAtLeast(1).coerceAtMost(calGoalThreshold),
                target = calGoalThreshold,
                xpReward = 25
            )
        )
    }

    val allAchievements: List<AchievementDef> = listOf(
        // STREAK
        AchievementDef(
            id = "streak_1",
            category = AchievementCategory.STREAK,
            title = BiText("İlk Kıvılcım", "First Spark"),
            description = BiText("İlk aktif gününü kaydet", "Log your first active day"),
            xpReward = 30,
            targetValue = 1
        ) { maxOf(it.gamification.longestStreak, it.gamification.activeDates.size) },
        AchievementDef(
            id = "streak_3",
            category = AchievementCategory.STREAK,
            title = BiText("Üç Günlük Ritim", "3-Day Rhythm"),
            description = BiText("3 günlük kesintisiz seri yakala", "Reach a 3-day streak"),
            xpReward = 50,
            targetValue = 3
        ) { it.gamification.longestStreak },
        AchievementDef(
            id = "streak_7",
            category = AchievementCategory.STREAK,
            title = BiText("Haftanın Ateşi", "Week on Fire"),
            description = BiText("7 günlük seriyle Seri Dondurma kazan", "Hit a 7-day streak"),
            xpReward = 100,
            targetValue = 7
        ) { it.gamification.longestStreak },
        AchievementDef(
            id = "streak_14",
            category = AchievementCategory.STREAK,
            title = BiText("İki Haftalık İrade", "Two-Week Iron"),
            description = BiText("14 gün boyunca seriyi koru", "Maintain a 14-day streak"),
            xpReward = 175,
            targetValue = 14
        ) { it.gamification.longestStreak },
        AchievementDef(
            id = "streak_30",
            category = AchievementCategory.STREAK,
            title = BiText("30 Günlük Efsane", "30-Day Legend"),
            description = BiText("30 günlük seri başarısını gör", "Achieve a 30-day streak"),
            xpReward = 350,
            targetValue = 30
        ) { it.gamification.longestStreak },

        // WORKOUT
        AchievementDef(
            id = "workout_1",
            category = AchievementCategory.WORKOUT,
            title = BiText("Başlangıç Çizgisi", "Starting Line"),
            description = BiText("İlk antrenmanını tamamla", "Complete your first workout"),
            xpReward = 40,
            targetValue = 1
        ) { it.workoutLogs.size },
        AchievementDef(
            id = "workout_5",
            category = AchievementCategory.WORKOUT,
            title = BiText("Beşlik Ritim", "High Five"),
            description = BiText("5 antrenman tamamla", "Complete 5 workouts"),
            xpReward = 75,
            targetValue = 5
        ) { it.workoutLogs.size },
        AchievementDef(
            id = "workout_15",
            category = AchievementCategory.WORKOUT,
            title = BiText("İstikrarlı Atlet", "Steady Athlete"),
            description = BiText("15 antrenmanı geride bırak", "Complete 15 workouts"),
            xpReward = 150,
            targetValue = 15
        ) { it.workoutLogs.size },
        AchievementDef(
            id = "workout_30",
            category = AchievementCategory.WORKOUT,
            title = BiText("Antrenman Ustası", "Workout Master"),
            description = BiText("30 antrenman tamamla", "Complete 30 workouts"),
            xpReward = 250,
            targetValue = 30
        ) { it.workoutLogs.size },
        AchievementDef(
            id = "sets_100",
            category = AchievementCategory.WORKOUT,
            title = BiText("Yüz Set Kulübü", "100-Set Club"),
            description = BiText("Toplamda 100 set bitir", "Finish 100 total sets"),
            xpReward = 120,
            targetValue = 100
        ) { it.workoutLogs.sumOf { log -> log.totalSets } },

        // NUTRITION
        AchievementDef(
            id = "cal_first",
            category = AchievementCategory.NUTRITION,
            title = BiText("İlk Yakıt Kaydı", "First Fuel Log"),
            description = BiText("İlk kalori kaydını ekle", "Log your first calorie entry"),
            xpReward = 25,
            targetValue = 1
        ) { it.calorieEntries.size },
        AchievementDef(
            id = "cal_days_7",
            category = AchievementCategory.NUTRITION,
            title = BiText("Bilinçli Beslenme", "Mindful Eater"),
            description = BiText("7 farklı günde kalori takibi yap", "Track calories on 7 distinct days"),
            xpReward = 100,
            targetValue = 7
        ) { it.calorieEntries.map { e -> e.dateIso }.distinct().size },
        AchievementDef(
            id = "protein_days_5",
            category = AchievementCategory.NUTRITION,
            title = BiText("Protein Ustası", "Protein Pro"),
            description = BiText("5 günde günlük protein hedefini tuttur", "Hit protein goal on 5 days"),
            xpReward = 125,
            targetValue = 5
        ) { state ->
            val targetP = NutritionCalculator.calculateTargets(state.profile).proteinGrams
            state.calorieEntries
                .groupBy { it.dateIso }
                .count { (_, entries) -> entries.sumOf { it.proteinGrams } >= (targetP * 0.9f) }
        },
        AchievementDef(
            id = "protein_days_14",
            category = AchievementCategory.NUTRITION,
            title = BiText("Kas Yakıtı Ustası", "Lean Fuel Champion"),
            description = BiText("14 günde protein hedefine ulaş", "Hit protein goal on 14 days"),
            xpReward = 220,
            targetValue = 14
        ) { state ->
            val targetP = NutritionCalculator.calculateTargets(state.profile).proteinGrams
            state.calorieEntries
                .groupBy { it.dateIso }
                .count { (_, entries) -> entries.sumOf { it.proteinGrams } >= (targetP * 0.9f) }
        },

        // MASTERY
        AchievementDef(
            id = "overload_1",
            category = AchievementCategory.MASTERY,
            title = BiText("Seviye Atlama", "Level Up Load"),
            description = BiText("İlk kademeli zorluk artışını onayla", "Accept your first progressive overload"),
            xpReward = 50,
            targetValue = 1
        ) { it.gamification.completedOverloadCount },
        AchievementDef(
            id = "overload_5",
            category = AchievementCategory.MASTERY,
            title = BiText("Sınırları Zorlayan", "Limit Pusher"),
            description = BiText("5 kez zorluk artışı uygula", "Apply 5 progressive overload upgrades"),
            xpReward = 140,
            targetValue = 5
        ) { it.gamification.completedOverloadCount },
        AchievementDef(
            id = "quests_3",
            category = AchievementCategory.MASTERY,
            title = BiText("Üçlü Şampiyon", "Quest Trio"),
            description = BiText("3 farklı günde tüm günlük görevleri bitir", "Complete all daily quests on 3 days"),
            xpReward = 120,
            targetValue = 3
        ) { it.gamification.allQuestsCompletedDays.size },
        AchievementDef(
            id = "early_bird",
            category = AchievementCategory.MASTERY,
            title = BiText("Sabah Enerjisi", "Early Bird"),
            description = BiText("Saat 09:00 öncesi bir antrenman bitir", "Complete a workout before 09:00 AM"),
            xpReward = 60,
            targetValue = 1
        ) { if (it.gamification.earlyBirdCompleted) 1 else 0 }
    )

    fun evaluateAchievements(
        state: AppState,
        todayIso: String
    ): Pair<GamificationState, List<AchievementDef>> {
        var gam = state.gamification
        val newlyUnlocked = mutableListOf<AchievementDef>()
        var bonusXp = 0

        for (badge in allAchievements) {
            if (badge.id in gam.unlockedAchievements) continue
            val progress = badge.progressProvider(state)
            if (progress >= badge.targetValue) {
                newlyUnlocked.add(badge)
                bonusXp += badge.xpReward
            }
        }

        if (newlyUnlocked.isNotEmpty()) {
            val map = gam.unlockedAchievements.toMutableMap()
            newlyUnlocked.forEach { map[it.id] = todayIso }
            gam = gam.copy(
                unlockedAchievements = map,
                totalXp = gam.totalXp + bonusXp
            )
        }

        return gam to newlyUnlocked
    }

    fun coachMessage(
        state: AppState,
        targets: NutritionTargets,
        todayIso: String,
        hourOfDay: Int
    ): BiText {
        val todayWorkoutDone = state.workoutLogs.any { it.dateIso == todayIso }
        val todayProtein = state.calorieEntries.filter { it.dateIso == todayIso }.sumOf { it.proteinGrams }
        val remainingProtein = (targets.proteinGrams - todayProtein).coerceAtLeast(0)
        val streak = state.gamification.currentStreak

        return when {
            state.pendingSuggestions.isNotEmpty() -> BiText(
                "Gücün arttı! Ana ekranda bekleyen zorluk artışı önerisini onaylayıp +25 XP kapabilirsin.",
                "You're getting stronger! Approve your pending overload upgrade above for +25 XP."
            )
            !todayWorkoutDone && hourOfDay >= 19 && streak >= 2 -> BiText(
                "$streak günlük serin tehlikede! 10 dakikalık hızlı bir esneme ya da kardiyo bile serini kurtarır.",
                "Your $streak-day streak is on the line! Even a 10-min express flow keeps it alive."
            )
            todayWorkoutDone && remainingProtein > 25 -> BiText(
                "Antrenman harikaydı! Kas toparlanması için bugün yaklaşık ${remainingProtein}g daha protein iyi gelir.",
                "Great session today! Around ${remainingProtein}g more protein will fuel recovery nicely."
            )
            todayWorkoutDone -> BiText(
                "Bugünkü görev harika gidiyor! $streak günlük serini kutlamak için dinlenmeyi de ihmal etme.",
                "Awesome momentum today! Enjoy your recovery and celebrate your $streak-day streak."
            )
            streak == 0 -> BiText(
                "Her büyük değişim tek bir 15 dakikalık adımla başlar. Bugün ilk kıvılcımı yakalım!",
                "Every strong habit starts with one focused session. Let's spark day 1 today!"
            )
            else -> BiText(
                "$streak günlük harika bir ritimdesin. Bugün programındaki hareketlerle bunu bir üst seviyeye taşı!",
                "You're riding a $streak-day streak! Today's workout is ready whenever you are."
            )
        }
    }
}
