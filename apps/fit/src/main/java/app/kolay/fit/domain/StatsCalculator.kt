package app.kolay.fit.domain

import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppState
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.StatsRange
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

data class HeatmapDay(
    val dateIso: String,
    val level: Int // 0 = empty, 1 = nutrition/active, 2 = workout done
)

data class PeriodStats(
    val workoutsCount: Int,
    val totalMinutes: Int,
    val totalSets: Int,
    val totalCaloriesBurned: Int,
    val avgWorkoutMinutes: Int,
    val avgDailyCalories: Int,
    val avgDailyProtein: Int,
    val proteinHitDays: Int,
    val calorieHitDays: Int,
    val loggedNutritionDays: Int,
    val focusCounts: Map<FocusArea, Int>,
    val weeklyWorkouts: List<Pair<String, Int>>,
    val heatmapDays: List<HeatmapDay>
)

object StatsCalculator {

    fun calculate(
        state: AppState,
        range: StatsRange,
        todayIso: String,
        lang: AppLanguage
    ): PeriodStats {
        val today = runCatching { LocalDate.parse(todayIso) }.getOrElse { LocalDate.now() }
        val cutoff: LocalDate? = when (range) {
            StatsRange.DAYS_7 -> today.minusDays(6)
            StatsRange.DAYS_30 -> today.minusDays(29)
            StatsRange.ALL_TIME -> null
        }

        val logs = state.workoutLogs.filter { log ->
            val d = runCatching { LocalDate.parse(log.dateIso) }.getOrNull() ?: return@filter false
            cutoff == null || !d.isBefore(cutoff)
        }
        val entries = state.calorieEntries.filter { entry ->
            val d = runCatching { LocalDate.parse(entry.dateIso) }.getOrNull() ?: return@filter false
            cutoff == null || !d.isBefore(cutoff)
        }

        val workoutsCount = logs.size
        val totalMinutes = logs.sumOf { it.durationMinutes }
        val totalSets = logs.sumOf { it.totalSets }
        val totalBurned = logs.sumOf { it.estimatedCaloriesBurned }
        val avgWorkoutMin = if (workoutsCount == 0) 0 else (totalMinutes.toFloat() / workoutsCount).roundToInt()

        val targets = NutritionCalculator.calculateTargets(state.profile)
        val byDay = entries.groupBy { it.dateIso }
        val loggedDays = byDay.size
        val avgCal = if (loggedDays == 0) 0 else (byDay.values.sumOf { list -> list.sumOf { it.calories } }.toFloat() / loggedDays).roundToInt()
        val avgPro = if (loggedDays == 0) 0 else (byDay.values.sumOf { list -> list.sumOf { it.proteinGrams } }.toFloat() / loggedDays).roundToInt()
        val proHits = byDay.values.count { list -> list.sumOf { it.proteinGrams } >= (targets.proteinGrams * 0.85f) }
        val calHits = byDay.values.count { list ->
            val sum = list.sumOf { it.calories }
            sum >= (targets.calorieTarget * 0.75f) && sum <= (targets.calorieTarget * 1.15f)
        }

        val focusCounts = logs.groupingBy { it.focusTag }.eachCount()

        // 8-week workout frequency chart (always shows recent 8-week trend)
        val currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weeklyWorkouts = (7 downTo 0).map { weeksAgo ->
            val wStart = currentMonday.minusWeeks(weeksAgo.toLong())
            val wEnd = wStart.plusDays(6)
            val cnt = state.workoutLogs.count { log ->
                val d = runCatching { LocalDate.parse(log.dateIso) }.getOrNull() ?: return@count false
                !d.isBefore(wStart) && !d.isAfter(wEnd)
            }
            val label = if (weeksAgo == 0) {
                if (lang == AppLanguage.TR) "Bu H" else "Now"
            } else {
                if (lang == AppLanguage.TR) "-${weeksAgo}H" else "-${weeksAgo}W"
            }
            label to cnt
        }

        // 35-day (5x7) activity heatmap
        val workoutDates = state.workoutLogs.map { it.dateIso }.toSet()
        val nutritionDates = state.calorieEntries.map { it.dateIso }.toSet()
        val heatmapDays = (34 downTo 0).map { offset ->
            val iso = today.minusDays(offset.toLong()).toString()
            val lvl = when {
                iso in workoutDates -> 2
                iso in nutritionDates || iso in state.gamification.activeDates -> 1
                else -> 0
            }
            HeatmapDay(dateIso = iso, level = lvl)
        }

        return PeriodStats(
            workoutsCount = workoutsCount,
            totalMinutes = totalMinutes,
            totalSets = totalSets,
            totalCaloriesBurned = totalBurned,
            avgWorkoutMinutes = avgWorkoutMin,
            avgDailyCalories = avgCal,
            avgDailyProtein = avgPro,
            proteinHitDays = proHits,
            calorieHitDays = calHits,
            loggedNutritionDays = loggedDays,
            focusCounts = focusCounts,
            weeklyWorkouts = weeklyWorkouts,
            heatmapDays = heatmapDays
        )
    }

    fun nutritionSeries(
        state: AppState,
        days: Int,
        proteinMode: Boolean,
        todayIso: String,
        lang: AppLanguage
    ): List<Pair<String, Int>> {
        val today = runCatching { LocalDate.parse(todayIso) }.getOrElse { LocalDate.now() }
        val locale = if (lang == AppLanguage.TR) Locale("tr", "TR") else Locale.ENGLISH
        val cleanDays = days.coerceIn(7, 30)

        return (cleanDays - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val iso = date.toString()
            val label = if (cleanDays <= 7) {
                date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).take(2)
            } else {
                if (offset % 5 == 0 || offset == 0) "${date.dayOfMonth}" else ""
            }
            val sum = state.calorieEntries
                .filter { it.dateIso == iso }
                .sumOf { if (proteinMode) it.proteinGrams else it.calories }
            label to sum
        }
    }
}
