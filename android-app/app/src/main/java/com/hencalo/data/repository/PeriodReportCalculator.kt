package com.hencalo.data.repository

import com.hencalo.data.local.ActivityLogEntity
import com.hencalo.data.local.DailyBurnedRow
import com.hencalo.data.local.DailyCaloriesRow
import com.hencalo.data.local.DailyWaterRow
import com.hencalo.data.local.MealEntryEntity
import com.hencalo.data.local.MealWithItems
import com.hencalo.data.local.RunSessionEntity
import com.hencalo.data.local.StepLogEntity
import com.hencalo.data.local.WeightLogEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ReportPeriodType {
    WEEKLY,
    MONTHLY,
}

data class TopFoodStat(
    val name: String,
    val count: Int,
    val avgCalories: Int,
)

data class PeriodReportSummary(
    val periodType: ReportPeriodType,
    val periodOffset: Int, // 0 = current week/month, -1 = previous, etc.
    val title: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val daysInPeriod: Int,
    val loggedDaysCount: Int,
    val onTargetDaysCount: Int,
    val adherencePercent: Int,
    val totalCaloriesIn: Int,
    val avgDailyCaloriesIn: Int,
    val totalBurnedCalories: Int,
    val avgNetCalories: Int,
    val avgProteinG: Int,
    val avgCarbsG: Int,
    val avgFatG: Int,
    val proteinPct: Int,
    val carbsPct: Int,
    val fatPct: Int,
    val totalWaterMl: Int,
    val avgDailyWaterMl: Int,
    val totalSteps: Int,
    val avgDailySteps: Int,
    val totalWorkoutsCount: Int,
    val totalRunDistanceKm: Double,
    val startWeightKg: Double?,
    val endWeightKg: Double?,
    val weightDeltaKg: Double?,
    // Comparison vs previous period
    val prevAvgDailyCalories: Int?,
    val caloriesDeltaVsPrev: Int?,
    val prevWorkoutsCount: Int,
    val workoutsDeltaVsPrev: Int,
    val prevAvgDailySteps: Int?,
    val stepsDeltaVsPrev: Int?,
    // Detail breakdowns
    val dailyCaloriesInPeriod: List<DailyCaloriesRow>,
    val weightsInPeriod: List<WeightLogEntity>,
    val topFoods: List<TopFoodStat>,
    val photoMeals: List<MealEntryEntity>,
) {
    fun buildShareableText(profileName: String, targetCalories: Int): String {
        val periodLabel = if (periodType == ReportPeriodType.WEEKLY) "BÁO CÁO TUẦN" else "BÁO CÁO THÁNG"
        val weightStr = when {
            startWeightKg != null && endWeightKg != null && weightDeltaKg != null ->
                "${String.format(Locale.US, "%.1f", startWeightKg)}kg -> ${String.format(Locale.US, "%.1f", endWeightKg)}kg (${String.format(Locale.US, "%+.1f", weightDeltaKg)}kg)"
            endWeightKg != null -> "${String.format(Locale.US, "%.1f", endWeightKg)}kg"
            else -> "Chưa ghi nhận"
        }
        val topFoodLine = if (topFoods.isNotEmpty()) {
            topFoods.take(3).joinToString(", ") { "${it.name} (${it.count} lần)" }
        } else {
            "Chưa có dữ liệu"
        }

        return buildString {
            appendLine("HenCalo • $periodLabel: $title")
            appendLine("Người dùng: $profileName (Target $targetCalories kcal/ngày)")
            appendLine("────────────────────────")
            appendLine("• Ngày ghi nhật ký: $loggedDaysCount/$daysInPeriod ngày ($onTargetDaysCount ngày đạt Target • $adherencePercent%)")
            appendLine("• TB Calories nạp: $avgDailyCaloriesIn kcal/ngày (Net TB: $avgNetCalories kcal)")
            appendLine("• TB Macro: P ${avgProteinG}g ($proteinPct%) • C ${avgCarbsG}g ($carbsPct%) • F ${avgFatG}g ($fatPct%)")
            appendLine("• Vận động: $totalWorkoutsCount buổi • Đốt cháy $totalBurnedCalories kcal • GPS Run ${String.format(Locale.US, "%.2f", totalRunDistanceKm)} km")
            appendLine("• Bước chân TB: $avgDailySteps bước/ngày (Tổng $totalSteps bước)")
            appendLine("• Nước uống TB: $avgDailyWaterMl ml/ngày")
            appendLine("• Cân nặng: $weightStr")
            appendLine("• Món ăn phổ biến: $topFoodLine")
        }.trim()
    }
}

object PeriodReportCalculator {

    private val shortFmt = DateTimeFormatter.ofPattern("dd/MM", Locale.getDefault())

    fun resolveBounds(
        periodType: ReportPeriodType,
        periodOffset: Int,
        today: LocalDate = LocalDate.now(),
    ): Pair<LocalDate, LocalDate> {
        val safeOffset = periodOffset.coerceAtMost(0)
        return when (periodType) {
            ReportPeriodType.WEEKLY -> {
                val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val start = thisMonday.plusWeeks(safeOffset.toLong())
                val end = start.plusDays(6)
                start to end
            }

            ReportPeriodType.MONTHLY -> {
                val ym = YearMonth.from(today).plusMonths(safeOffset.toLong())
                ym.atDay(1) to ym.atEndOfMonth()
            }
        }
    }

    fun compute(
        periodType: ReportPeriodType,
        periodOffset: Int,
        targetCalories: Int,
        allDailyCalories: List<DailyCaloriesRow>,
        allDailyBurned: List<DailyBurnedRow>,
        allDailyWater: List<DailyWaterRow>,
        allWeights: List<WeightLogEntity>,
        allSteps: List<StepLogEntity>,
        allActivities: List<ActivityLogEntity>,
        allRuns: List<RunSessionEntity>,
        allMeals: List<MealWithItems>,
        today: LocalDate = LocalDate.now(),
    ): PeriodReportSummary {
        val safeOffset = periodOffset.coerceAtMost(0)
        val (start, end) = resolveBounds(periodType, safeOffset, today)
        val (prevStart, prevEnd) = resolveBounds(periodType, safeOffset - 1, today)

        val startKey = start.toString()
        val endKey = end.toString()
        val prevStartKey = prevStart.toString()
        val prevEndKey = prevEnd.toString()

        val effectiveEnd = if (end.isAfter(today)) today else end
        val daysInPeriod = (java.time.temporal.ChronoUnit.DAYS.between(start, effectiveEnd).toInt() + 1)
            .coerceAtLeast(1)

        val title = when (periodType) {
            ReportPeriodType.WEEKLY -> when (safeOffset) {
                0 -> "Tuần này (${start.format(shortFmt)} - ${end.format(shortFmt)})"
                -1 -> "Tuần trước (${start.format(shortFmt)} - ${end.format(shortFmt)})"
                else -> "${start.format(shortFmt)} - ${end.format(shortFmt)}"
            }

            ReportPeriodType.MONTHLY -> when (safeOffset) {
                0 -> "Tháng này (T${start.monthValue}/${start.year})"
                -1 -> "Tháng trước (T${start.monthValue}/${start.year})"
                else -> "Tháng ${start.monthValue}/${start.year}"
            }
        }

        val calsInPeriod = allDailyCalories.filter { it.dateKey in startKey..endKey }
        val prevCals = allDailyCalories.filter { it.dateKey in prevStartKey..prevEndKey }

        val burnedInPeriod = allDailyBurned.filter { it.dateKey in startKey..endKey }
        val waterInPeriod = allDailyWater.filter { it.dateKey in startKey..endKey }
        val weightsInPeriod = allWeights.filter { it.dateKey in startKey..endKey }.sortedBy { it.createdAtMs }
        val stepsInPeriod = allSteps.filter { it.dateKey in startKey..endKey }
        val prevSteps = allSteps.filter { it.dateKey in prevStartKey..prevEndKey }
        val actsInPeriod = allActivities.filter { it.dateKey in startKey..endKey }
        val prevActs = allActivities.filter { it.dateKey in prevStartKey..prevEndKey }
        val runsInPeriod = allRuns.filter { it.dateKey in startKey..endKey }
        val mealsInPeriod = allMeals.filter { it.meal.dateKey in startKey..endKey }

        val loggedDays = calsInPeriod.count { it.totalCalories > 0 }
        val onTargetDays = calsInPeriod.count {
            it.totalCalories > 0 && abs(it.totalCalories - targetCalories) <= 150
        }
        val adherencePct = if (loggedDays > 0) ((onTargetDays * 100.0) / loggedDays).roundToInt() else 0

        val totalCalIn = calsInPeriod.sumOf { it.totalCalories }
        val avgCalIn = if (loggedDays > 0) (totalCalIn.toDouble() / loggedDays).roundToInt() else 0
        val totalBurned = burnedInPeriod.sumOf { it.totalBurned }
        val avgBurnedPerLogged = if (loggedDays > 0) (totalBurned.toDouble() / loggedDays).roundToInt() else 0
        val avgNet = (avgCalIn - avgBurnedPerLogged).coerceAtLeast(0)

        val avgP = if (loggedDays > 0) (calsInPeriod.sumOf { it.totalProtein } / loggedDays).roundToInt() else 0
        val avgC = if (loggedDays > 0) (calsInPeriod.sumOf { it.totalCarbs } / loggedDays).roundToInt() else 0
        val avgF = if (loggedDays > 0) (calsInPeriod.sumOf { it.totalFat } / loggedDays).roundToInt() else 0

        val macroCalSum = (avgP * 4 + avgC * 4 + avgF * 9).coerceAtLeast(1)
        val pPct = if (loggedDays > 0) ((avgP * 400.0) / macroCalSum).roundToInt() else 0
        val cPct = if (loggedDays > 0) ((avgC * 400.0) / macroCalSum).roundToInt() else 0
        val fPct = if (loggedDays > 0) (100 - pPct - cPct).coerceAtLeast(0) else 0

        val totalWater = waterInPeriod.sumOf { it.totalWaterMl }
        val waterDays = waterInPeriod.count { it.totalWaterMl > 0 }
        val avgWater = if (waterDays > 0) (totalWater.toDouble() / waterDays).roundToInt() else 0

        val totalSteps = stepsInPeriod.sumOf { it.steps }
        val stepDays = stepsInPeriod.count { it.steps > 0 }
        val avgSteps = if (stepDays > 0) (totalSteps.toDouble() / stepDays).roundToInt() else 0

        val totalRunKm = runsInPeriod.sumOf { it.distanceKm }

        val startW = weightsInPeriod.firstOrNull()?.weightKg
        val endW = weightsInPeriod.lastOrNull()?.weightKg
        val weightDelta = if (weightsInPeriod.size >= 2 && startW != null && endW != null) {
            ((endW - startW) * 10.0).roundToInt() / 10.0
        } else {
            null
        }

        // Previous period comparison
        val prevLoggedDays = prevCals.count { it.totalCalories > 0 }
        val prevAvgCal = if (prevLoggedDays > 0) {
            (prevCals.sumOf { it.totalCalories }.toDouble() / prevLoggedDays).roundToInt()
        } else null
        val calDeltaVsPrev = if (prevAvgCal != null && avgCalIn > 0) avgCalIn - prevAvgCal else null

        val prevStepDays = prevSteps.count { it.steps > 0 }
        val prevAvgSteps = if (prevStepDays > 0) {
            (prevSteps.sumOf { it.steps }.toDouble() / prevStepDays).roundToInt()
        } else null
        val stepsDeltaVsPrev = if (prevAvgSteps != null && avgSteps > 0) avgSteps - prevAvgSteps else null

        val topFoods = mealsInPeriod
            .groupBy { it.meal.title.trim() }
            .filterKeys { it.isNotBlank() }
            .map { (name, list) ->
                TopFoodStat(
                    name = name,
                    count = list.size,
                    avgCalories = list.map { it.meal.totalCalories }.average().roundToInt(),
                )
            }
            .sortedWith(compareByDescending<TopFoodStat> { it.count }.thenByDescending { it.avgCalories })
            .take(5)

        val photoMeals = mealsInPeriod
            .map { it.meal }
            .filter { !it.photoPath.isNullOrBlank() }
            .sortedByDescending { it.createdAtMs }

        return PeriodReportSummary(
            periodType = periodType,
            periodOffset = safeOffset,
            title = title,
            startDate = start,
            endDate = end,
            daysInPeriod = daysInPeriod,
            loggedDaysCount = loggedDays,
            onTargetDaysCount = onTargetDays,
            adherencePercent = adherencePct,
            totalCaloriesIn = totalCalIn,
            avgDailyCaloriesIn = avgCalIn,
            totalBurnedCalories = totalBurned,
            avgNetCalories = avgNet,
            avgProteinG = avgP,
            avgCarbsG = avgC,
            avgFatG = avgF,
            proteinPct = pPct,
            carbsPct = cPct,
            fatPct = fPct,
            totalWaterMl = totalWater,
            avgDailyWaterMl = avgWater,
            totalSteps = totalSteps,
            avgDailySteps = avgSteps,
            totalWorkoutsCount = actsInPeriod.size,
            totalRunDistanceKm = totalRunKm,
            startWeightKg = startW,
            endWeightKg = endW,
            weightDeltaKg = weightDelta,
            prevAvgDailyCalories = prevAvgCal,
            caloriesDeltaVsPrev = calDeltaVsPrev,
            prevWorkoutsCount = prevActs.size,
            workoutsDeltaVsPrev = actsInPeriod.size - prevActs.size,
            prevAvgDailySteps = prevAvgSteps,
            stepsDeltaVsPrev = stepsDeltaVsPrev,
            dailyCaloriesInPeriod = calsInPeriod,
            weightsInPeriod = weightsInPeriod,
            topFoods = topFoods,
            photoMeals = photoMeals,
        )
    }
}
