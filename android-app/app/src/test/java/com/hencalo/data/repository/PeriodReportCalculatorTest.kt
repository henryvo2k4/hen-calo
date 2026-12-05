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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeriodReportCalculatorTest {

    @Test
    fun computesWeeklyReportWithComparisonAndTopFoods() {
        val today = LocalDate.of(2026, 12, 5) // Saturday; week Mon 2026-11-30 .. Sun 2026-12-06
        val dailyCals = listOf(
            // Previous week
            DailyCaloriesRow("2026-11-24", 2100, 120.0, 230.0, 70.0),
            // Current week
            DailyCaloriesRow("2026-12-01", 1800, 140.0, 180.0, 55.0),
            DailyCaloriesRow("2026-12-02", 1850, 150.0, 175.0, 58.0),
            DailyCaloriesRow("2026-12-03", 2200, 130.0, 250.0, 72.0),
        )
        val burned = listOf(DailyBurnedRow("2026-12-02", 420))
        val water = listOf(
            DailyWaterRow("2026-12-01", 2000),
            DailyWaterRow("2026-12-02", 2400),
        )
        val weights = listOf(
            WeightLogEntity(dateKey = "2026-12-01", weightKg = 70.4, createdAtMs = 1000L),
            WeightLogEntity(dateKey = "2026-12-05", weightKg = 69.8, createdAtMs = 2000L),
        )
        val steps = listOf(
            StepLogEntity(dateKey = "2026-11-25", steps = 5000, caloriesBurned = 200, lastHardwareCounter = 5000L),
            StepLogEntity(dateKey = "2026-12-01", steps = 7000, caloriesBurned = 280, lastHardwareCounter = 7000L),
            StepLogEntity(dateKey = "2026-12-02", steps = 9000, caloriesBurned = 360, lastHardwareCounter = 9000L),
        )
        val acts = listOf(
            ActivityLogEntity(dateKey = "2026-12-02", activityType = "RUNNING", title = "GPS Run", durationMinutes = 30, caloriesBurned = 420),
        )
        val runs = listOf(
            RunSessionEntity(dateKey = "2026-12-02", distanceKm = 5.2, movingDurationSec = 1800, avgPaceSecPerKm = 346, avgSpeedKmh = 10.4, elevationGainM = 20.0, caloriesBurned = 420),
        )
        val meals = listOf(
            MealWithItems(
                MealEntryEntity(id = 1, dateKey = "2026-12-01", mealSlot = "LUNCH", title = "Cơm ức gà", totalCalories = 550, proteinG = 45.0, carbsG = 60.0, fatG = 12.0, fiberG = 6.0, source = "AI_SCAN", photoPath = "/tmp/p1.jpg"),
                emptyList(),
            ),
            MealWithItems(
                MealEntryEntity(id = 2, dateKey = "2026-12-02", mealSlot = "LUNCH", title = "Cơm ức gà", totalCalories = 580, proteinG = 48.0, carbsG = 62.0, fatG = 13.0, fiberG = 6.0, source = "AI_SCAN", photoPath = "/tmp/p2.jpg"),
                emptyList(),
            ),
        )

        val summary = PeriodReportCalculator.compute(
            periodType = ReportPeriodType.WEEKLY,
            periodOffset = 0,
            targetCalories = 1850,
            allDailyCalories = dailyCals,
            allDailyBurned = burned,
            allDailyWater = water,
            allWeights = weights,
            allSteps = steps,
            allActivities = acts,
            allRuns = runs,
            allMeals = meals,
            today = today,
        )

        assertEquals(3, summary.loggedDaysCount)
        assertEquals(2, summary.onTargetDaysCount) // 1800 & 1850 within ±150 of 1850
        assertEquals(67, summary.adherencePercent)
        assertEquals(1950, summary.avgDailyCaloriesIn)
        assertEquals(-150, summary.caloriesDeltaVsPrev) // 1950 - 2100
        assertEquals(-0.6, summary.weightDeltaKg!!, 0.01)
        assertEquals(8000, summary.avgDailySteps)
        assertEquals(3000, summary.stepsDeltaVsPrev) // 8000 - 5000
        assertEquals(5.2, summary.totalRunDistanceKm, 0.01)
        assertEquals("Cơm ức gà", summary.topFoods.first().name)
        assertEquals(2, summary.photoMeals.size)

        val share = summary.buildShareableText("Nice", 1850)
        assertTrue(share.contains("BÁO CÁO TUẦN"))
        assertTrue(share.contains("Cơm ức gà"))
    }
}
