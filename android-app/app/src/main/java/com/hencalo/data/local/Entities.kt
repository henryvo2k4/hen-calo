package com.hencalo.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class MealSlot(val label: String) {
    BREAKFAST("Bữa sáng"),
    LUNCH("Bữa trưa"),
    DINNER("Bữa tối"),
    SNACK("Bữa phụ"),
}

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val age: Int,
    val gender: String, // MALE | FEMALE
    val heightCm: Double,
    val weightKg: Double,
    val targetWeightKg: Double,
    val bodyFatPercent: Double?,
    val activityLevel: String, // SEDENTARY | LIGHT | MODERATE | ACTIVE | VERY_ACTIVE
    val goal: String, // CUT | MAINTAIN | LEAN_BULK | BODY_RECOMP
    val bmr: Double,
    val tdee: Double,
    val targetCalories: Int,
    val proteinGrams: Int,
    val carbsGrams: Int,
    val fatGrams: Int,
    val fiberGrams: Int,
    val waterMl: Int,
    val expectedWeeklyChangeKg: Double,
    val bmi: Double,
    val bmiCategory: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "meal_entries",
    indices = [Index(value = ["dateKey"])],
)
data class MealEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String, // YYYY-MM-DD
    val mealSlot: String, // BREAKFAST | LUNCH | DINNER | SNACK
    val title: String,
    val totalCalories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val source: String, // AI_SCAN | CATALOG | MANUAL
    val coachNote: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "meal_items",
    foreignKeys = [
        ForeignKey(
            entity = MealEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["mealEntryId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["mealEntryId"])],
)
data class MealItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealEntryId: Long,
    val name: String,
    val portionDescription: String,
    val grams: Int,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
)

data class MealWithItems(
    @Embedded val meal: MealEntryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "mealEntryId",
    )
    val items: List<MealItemEntity>,
)

@Entity(
    tableName = "water_logs",
    indices = [Index(value = ["dateKey"])],
)
data class WaterLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val amountMl: Int,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "weight_logs",
    indices = [Index(value = ["dateKey"])],
)
data class WeightLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val weightKg: Double,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "activity_logs",
    indices = [Index(value = ["dateKey"])],
)
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val activityType: String,
    val title: String,
    val durationMinutes: Int,
    val caloriesBurned: Int,
    val distanceKm: Double? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)
