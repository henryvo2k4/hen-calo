package com.hencalo.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)
}

@Dao
interface MealDao {
    @Transaction
    @Query("SELECT * FROM meal_entries WHERE dateKey = :dateKey ORDER BY createdAtMs DESC")
    fun observeMealsForDate(dateKey: String): Flow<List<MealWithItems>>

    @Transaction
    @Query("SELECT * FROM meal_entries ORDER BY createdAtMs DESC LIMIT 200")
    suspend fun getRecentMealsOnce(): List<MealWithItems>

    @Insert
    suspend fun insertMeal(meal: MealEntryEntity): Long

    @Insert
    suspend fun insertMealItems(items: List<MealItemEntity>)

    @Transaction
    suspend fun insertMealWithItems(meal: MealEntryEntity, items: List<MealItemEntity>): Long {
        val mealId = insertMeal(meal)
        val boundItems = items.map { it.copy(mealEntryId = mealId) }
        insertMealItems(boundItems)
        return mealId
    }

    @Query("DELETE FROM meal_entries WHERE id = :mealId")
    suspend fun deleteMealById(mealId: Long)
}

@Dao
interface WaterDao {
    @Query("SELECT COALESCE(SUM(amountMl), 0) FROM water_logs WHERE dateKey = :dateKey")
    fun observeDailyWaterMl(dateKey: String): Flow<Int>

    @Insert
    suspend fun insertWater(log: WaterLogEntity)

    @Query("DELETE FROM water_logs WHERE id = (SELECT id FROM water_logs WHERE dateKey = :dateKey ORDER BY createdAtMs DESC LIMIT 1)")
    suspend fun deleteLatestForDate(dateKey: String)
}

@Dao
interface WeightDao {
    @Query("SELECT * FROM weight_logs ORDER BY createdAtMs DESC LIMIT 30")
    fun observeRecentWeights(): Flow<List<WeightLogEntity>>

    @Insert
    suspend fun insertWeight(log: WeightLogEntity)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_logs WHERE dateKey = :dateKey ORDER BY createdAtMs DESC")
    fun observeActivitiesForDate(dateKey: String): Flow<List<ActivityLogEntity>>

    @Query("SELECT COALESCE(SUM(caloriesBurned), 0) FROM activity_logs WHERE dateKey = :dateKey")
    fun observeDailyBurnedCalories(dateKey: String): Flow<Int>

    @Insert
    suspend fun insertActivity(log: ActivityLogEntity)

    @Query("DELETE FROM activity_logs WHERE id = :id")
    suspend fun deleteActivityById(id: Long)
}
