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
    @Query("SELECT * FROM meal_entries WHERE dateKey >= :sinceDateKey ORDER BY createdAtMs DESC")
    fun observeMealsSince(sinceDateKey: String): Flow<List<MealWithItems>>

    @Transaction
    @Query("SELECT * FROM meal_entries ORDER BY createdAtMs DESC LIMIT 250")
    suspend fun getRecentMealsOnce(): List<MealWithItems>

    @Query(
        """
        SELECT dateKey,
               COALESCE(SUM(totalCalories), 0) AS totalCalories,
               COALESCE(SUM(proteinG), 0.0) AS totalProtein,
               COALESCE(SUM(carbsG), 0.0) AS totalCarbs,
               COALESCE(SUM(fatG), 0.0) AS totalFat
        FROM meal_entries
        WHERE dateKey >= :sinceDateKey
        GROUP BY dateKey
        ORDER BY dateKey ASC
        """
    )
    fun observeDailyCaloriesSince(sinceDateKey: String): Flow<List<DailyCaloriesRow>>

    @Query(
        """
        SELECT dateKey,
               COALESCE(SUM(totalCalories), 0) AS totalCalories,
               COALESCE(SUM(proteinG), 0.0) AS totalProtein,
               COALESCE(SUM(carbsG), 0.0) AS totalCarbs,
               COALESCE(SUM(fatG), 0.0) AS totalFat
        FROM meal_entries
        WHERE dateKey >= :sinceDateKey
        GROUP BY dateKey
        ORDER BY dateKey ASC
        """
    )
    suspend fun getDailyCaloriesSinceOnce(sinceDateKey: String): List<DailyCaloriesRow>

    @Query("SELECT * FROM meal_entries WHERE id = :mealId")
    suspend fun getMealByIdOnce(mealId: Long): MealEntryEntity?

    @Query("UPDATE meal_entries SET photoPath = :photoPath, photoRemoteUrl = :photoRemoteUrl WHERE id = :mealId")
    suspend fun updateMealPhoto(mealId: Long, photoPath: String?, photoRemoteUrl: String?)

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

    @Query("SELECT COUNT(*) FROM meal_entries WHERE dateKey = :dateKey AND createdAtMs = :createdAtMs")
    suspend fun countMealByTimestamp(dateKey: String, createdAtMs: Long): Int
}

@Dao
interface WaterDao {
    @Query("SELECT COALESCE(SUM(amountMl), 0) FROM water_logs WHERE dateKey = :dateKey")
    fun observeDailyWaterMl(dateKey: String): Flow<Int>

    @Query(
        """
        SELECT dateKey, COALESCE(SUM(amountMl), 0) AS totalWaterMl
        FROM water_logs
        WHERE dateKey >= :sinceDateKey
        GROUP BY dateKey
        ORDER BY dateKey ASC
        """
    )
    fun observeDailyWaterSince(sinceDateKey: String): Flow<List<DailyWaterRow>>

    @Insert
    suspend fun insertWater(log: WaterLogEntity)

    @Query("DELETE FROM water_logs WHERE id = (SELECT id FROM water_logs WHERE dateKey = :dateKey ORDER BY createdAtMs DESC LIMIT 1)")
    suspend fun deleteLatestForDate(dateKey: String)
}

@Dao
interface WeightDao {
    @Query("SELECT * FROM weight_logs ORDER BY createdAtMs DESC LIMIT 90")
    fun observeRecentWeights(): Flow<List<WeightLogEntity>>

    @Query("SELECT * FROM weight_logs WHERE dateKey >= :sinceDateKey ORDER BY createdAtMs ASC")
    fun observeWeightsSince(sinceDateKey: String): Flow<List<WeightLogEntity>>

    @Query("SELECT * FROM weight_logs ORDER BY createdAtMs DESC LIMIT 120")
    suspend fun getRecentWeightsOnce(): List<WeightLogEntity>

    @Query("SELECT COUNT(*) FROM weight_logs WHERE dateKey = :dateKey AND createdAtMs = :createdAtMs")
    suspend fun countWeightByTimestamp(dateKey: String, createdAtMs: Long): Int

    @Insert
    suspend fun insertWeight(log: WeightLogEntity)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_logs WHERE dateKey = :dateKey ORDER BY createdAtMs DESC")
    fun observeActivitiesForDate(dateKey: String): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs WHERE dateKey >= :sinceDateKey ORDER BY createdAtMs DESC")
    fun observeActivitiesSince(sinceDateKey: String): Flow<List<ActivityLogEntity>>

    @Query(
        """
        SELECT dateKey, COALESCE(SUM(caloriesBurned), 0) AS totalBurned
        FROM activity_logs
        WHERE dateKey >= :sinceDateKey
        GROUP BY dateKey
        ORDER BY dateKey ASC
        """
    )
    fun observeDailyBurnedSince(sinceDateKey: String): Flow<List<DailyBurnedRow>>

    @Query("SELECT * FROM activity_logs ORDER BY createdAtMs DESC LIMIT 150")
    suspend fun getRecentActivitiesOnce(): List<ActivityLogEntity>

    @Query("SELECT * FROM activity_logs WHERE id = :id")
    suspend fun getActivityByIdOnce(id: Long): ActivityLogEntity?

    @Query("SELECT COUNT(*) FROM activity_logs WHERE dateKey = :dateKey AND createdAtMs = :createdAtMs")
    suspend fun countActivityByTimestamp(dateKey: String, createdAtMs: Long): Int

    @Query("SELECT COALESCE(SUM(caloriesBurned), 0) FROM activity_logs WHERE dateKey = :dateKey")
    fun observeDailyBurnedCalories(dateKey: String): Flow<Int>

    @Insert
    suspend fun insertActivity(log: ActivityLogEntity)

    @Query("DELETE FROM activity_logs WHERE id = :id")
    suspend fun deleteActivityById(id: Long)
}

@Dao
interface AiMemoryDao {
    @Query("SELECT * FROM ai_user_memory WHERE id = 1")
    fun observeUserMemory(): Flow<AiUserMemoryEntity?>

    @Query("SELECT * FROM ai_user_memory WHERE id = 1")
    suspend fun getUserMemoryOnce(): AiUserMemoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserMemory(memory: AiUserMemoryEntity)

    @Query("SELECT * FROM ai_food_memory ORDER BY frequencyCount DESC, lastEatenMs DESC LIMIT :limit")
    fun observeTopFoodMemories(limit: Int = 15): Flow<List<FoodMemoryEntity>>

    @Query("SELECT * FROM ai_food_memory ORDER BY frequencyCount DESC, lastEatenMs DESC LIMIT :limit")
    suspend fun getTopFoodMemoriesOnce(limit: Int = 15): List<FoodMemoryEntity>

    @Query("SELECT * FROM ai_food_memory WHERE normalizedName = :normalizedName")
    suspend fun getFoodMemoryByName(normalizedName: String): FoodMemoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFoodMemory(memory: FoodMemoryEntity)

    @Query("DELETE FROM ai_food_memory")
    suspend fun clearFoodMemories()

    @Query("DELETE FROM ai_user_memory")
    suspend fun clearUserMemory()
}

@Dao
interface StepDao {
    @Query("SELECT * FROM step_logs WHERE dateKey = :dateKey")
    fun observeStepsForDate(dateKey: String): Flow<StepLogEntity?>

    @Query("SELECT * FROM step_logs WHERE dateKey = :dateKey")
    suspend fun getStepsForDateOnce(dateKey: String): StepLogEntity?

    @Query("SELECT * FROM step_logs WHERE dateKey >= :sinceDateKey ORDER BY dateKey ASC")
    fun observeStepsSince(sinceDateKey: String): Flow<List<StepLogEntity>>

    @Query("SELECT * FROM step_logs ORDER BY dateKey DESC LIMIT :limit")
    fun observeRecentSteps(limit: Int = 30): Flow<List<StepLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSteps(log: StepLogEntity)
}

@Dao
interface RunSessionDao {
    @Query("SELECT * FROM run_sessions ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeRecentRuns(limit: Int = 20): Flow<List<RunSessionEntity>>

    @Query("SELECT * FROM run_sessions WHERE dateKey >= :sinceDateKey ORDER BY createdAtMs DESC")
    fun observeRunsSince(sinceDateKey: String): Flow<List<RunSessionEntity>>

    @Insert
    suspend fun insertRun(run: RunSessionEntity): Long

    @Query("DELETE FROM run_sessions WHERE id = :id")
    suspend fun deleteRunById(id: Long)
}

@Dao
interface FamilyEventDao {
    @Query("SELECT COUNT(*) FROM applied_family_events WHERE eventId = :eventId")
    suspend fun hasApplied(eventId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markApplied(entity: AppliedFamilyEventEntity)

    @Query("DELETE FROM applied_family_events")
    suspend fun clearAll()
}

