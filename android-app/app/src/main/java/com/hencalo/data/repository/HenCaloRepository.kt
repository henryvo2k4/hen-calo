package com.hencalo.data.repository

import com.hencalo.core.ActivityLevel
import com.hencalo.core.ActivityType
import com.hencalo.core.AnalyzedFoodItem
import com.hencalo.core.AnalyzedMeal
import com.hencalo.core.DailyNutritionTargets
import com.hencalo.core.FitnessGoal
import com.hencalo.core.FoodCatalogItem
import com.hencalo.core.FoodCategory
import com.hencalo.core.Gender
import com.hencalo.core.UserBiometrics
import com.hencalo.core.buildMealAnalysisPrompt
import com.hencalo.core.calculateActivityCalories
import com.hencalo.core.calculateDailyTargets
import com.hencalo.core.coreEngineVersion
import com.hencalo.core.parseAndValidateMealJson
import com.hencalo.core.preprocessMealImage
import com.hencalo.core.scaleFoodItem
import com.hencalo.core.searchFoodCatalog
import com.hencalo.data.local.ActivityLogEntity
import com.hencalo.data.local.AiSettings
import com.hencalo.data.local.HenCaloDatabase
import com.hencalo.data.local.MealEntryEntity
import com.hencalo.data.local.MealItemEntity
import com.hencalo.data.local.MealSlot
import com.hencalo.data.local.MealWithItems
import com.hencalo.data.local.SettingsStore
import com.hencalo.data.local.UserProfileEntity
import com.hencalo.data.local.WaterLogEntity
import com.hencalo.data.local.WeightLogEntity
import com.hencalo.data.remote.AiProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

class HenCaloRepository(
    private val db: HenCaloDatabase,
    private val settingsStore: SettingsStore,
    private val aiProvider: AiProvider,
) {
    val profileFlow: Flow<UserProfileEntity?> = db.userProfileDao().observeProfile()
    val aiSettingsFlow: Flow<AiSettings> = settingsStore.settingsFlow
    val recentWeightsFlow: Flow<List<WeightLogEntity>> = db.weightDao().observeRecentWeights()

    fun observeMealsForDate(dateKey: String): Flow<List<MealWithItems>> =
        db.mealDao().observeMealsForDate(dateKey)

    fun observeWaterForDate(dateKey: String): Flow<Int> =
        db.waterDao().observeDailyWaterMl(dateKey)

    fun observeActivitiesForDate(dateKey: String): Flow<List<ActivityLogEntity>> =
        db.activityDao().observeActivitiesForDate(dateKey)

    fun observeBurnedCaloriesForDate(dateKey: String): Flow<Int> =
        db.activityDao().observeDailyBurnedCalories(dateKey)

    fun getRustCoreVersion(): String = runCatching { coreEngineVersion() }
        .getOrElse { "HenCalo Rust Core" }

    fun previewTargets(bio: UserBiometrics): Result<DailyNutritionTargets> = runCatching {
        calculateDailyTargets(bio)
    }

    suspend fun saveProfileAndTargets(
        name: String,
        bio: UserBiometrics,
    ): Result<UserProfileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val targets = calculateDailyTargets(bio)
            val entity = UserProfileEntity(
                id = 1,
                name = name.trim().ifEmpty { "Bạn" },
                age = bio.age.toInt(),
                gender = bio.gender.name,
                heightCm = bio.heightCm,
                weightKg = bio.weightKg,
                targetWeightKg = bio.targetWeightKg,
                bodyFatPercent = bio.bodyFatPercent,
                activityLevel = bio.activityLevel.name,
                goal = bio.goal.name,
                bmr = targets.bmr,
                tdee = targets.tdee,
                targetCalories = targets.targetCalories.toInt(),
                proteinGrams = targets.proteinGrams.toInt(),
                carbsGrams = targets.carbsGrams.toInt(),
                fatGrams = targets.fatGrams.toInt(),
                fiberGrams = targets.fiberGrams.toInt(),
                waterMl = targets.waterMl.toInt(),
                expectedWeeklyChangeKg = targets.expectedWeeklyChangeKg,
                bmi = targets.bmi,
                bmiCategory = targets.bmiCategory,
            )
            db.userProfileDao().upsertProfile(entity)
            db.weightDao().insertWeight(
                WeightLogEntity(
                    dateKey = LocalDate.now().toString(),
                    weightKg = bio.weightKg,
                )
            )
            entity
        }
    }

    /**
     * Full Rust + Gemini AI Meal Scan pipeline:
     * 1. Rust preprocessMealImage resizes & compresses to ~120KB JPEG
     * 2. Rust buildMealAnalysisPrompt crafts Vietnamese/English structured prompt
     * 3. Gemini 2.5 Flash returns JSON
     * 4. Rust parseAndValidateMealJson parses & sanity-checks macros vs calories
     */
    suspend fun analyzeMealPhotoWithAi(
        rawImageBytes: ByteArray,
        goal: FitnessGoal,
        remainingCalories: Int,
    ): Result<AnalyzedMeal> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsStore.getSettingsOnce()
            val compressedJpeg = preprocessMealImage(
                rawBytes = rawImageBytes,
                maxDimension = 1024u,
                jpegQuality = 80u.toUByte(),
            )
            val prompt = buildMealAnalysisPrompt(goal, remainingCalories)
            val rawJson = aiProvider.analyzeMealPhoto(
                jpegBytes = compressedJpeg,
                prompt = prompt,
                apiKey = settings.geminiApiKey,
                model = settings.geminiModel,
            ).getOrThrow()

            parseAndValidateMealJson(rawJson)
        }
    }

    suspend fun getQuickAiMealSuggestion(
        goal: FitnessGoal,
        remainingCalories: Int,
        remainingProtein: Int,
        remainingCarbs: Int,
        remainingFat: Int,
    ): Result<String> = withContext(Dispatchers.IO) {
        val settings = settingsStore.getSettingsOnce()
        val prompt = """
            Bạn là AI Nutrition Coach của app HenCalo.
            Người dùng đang theo mục tiêu ${goal.toDisplayLabel()}.
            Chỉ số còn lại trong ngày hôm nay:
            - Calories còn lại: $remainingCalories kcal
            - Protein còn thiếu: ${remainingProtein}g
            - Carbs còn lại: ${remainingCarbs}g
            - Fat còn lại: ${remainingFat}g

            Hãy gợi ý đúng 2 phương án bữa ăn món Việt dễ mua hoặc dễ nấu (ngắn gọn, rõ ràng, gạch đầu dòng), kèm ước lượng Calories và Protein từng phương án.
            Viết bằng tiếng Việt tự nhiên, giữ các từ khóa Calories, Protein, Carbs, Fat, Macro bằng tiếng Anh. Tối đa 120 từ.
        """.trimIndent()
        aiProvider.generateNutritionAdvice(prompt, settings.geminiApiKey, settings.geminiModel)
    }

    fun scaleAnalyzedItem(item: AnalyzedFoodItem, multiplier: Double): AnalyzedFoodItem =
        scaleFoodItem(item, multiplier)

    fun searchOfflineFoods(
        query: String,
        category: FoodCategory? = null,
        limit: Int = 40,
    ): List<FoodCatalogItem> = searchFoodCatalog(query, category, limit.toUInt())

    suspend fun saveAnalyzedMeal(
        dateKey: String,
        slot: MealSlot,
        title: String,
        items: List<AnalyzedFoodItem>,
        coachNote: String?,
        source: String = "AI_SCAN",
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val totalCal = items.sumOf { it.calories.toInt() }
        val totalP = items.sumOf { it.proteinG }
        val totalC = items.sumOf { it.carbsG }
        val totalF = items.sumOf { it.fatG }
        val totalFiber = items.sumOf { it.fiberG }

        val meal = MealEntryEntity(
            dateKey = dateKey,
            mealSlot = slot.name,
            title = title.ifBlank { items.first().name },
            totalCalories = totalCal,
            proteinG = (totalP * 10.0).roundToInt() / 10.0,
            carbsG = (totalC * 10.0).roundToInt() / 10.0,
            fatG = (totalF * 10.0).roundToInt() / 10.0,
            fiberG = (totalFiber * 10.0).roundToInt() / 10.0,
            source = source,
            coachNote = coachNote,
        )
        val entities = items.map { item ->
            MealItemEntity(
                mealEntryId = 0,
                name = item.name,
                portionDescription = item.portionDescription,
                grams = item.estimatedGrams.toInt(),
                calories = item.calories.toInt(),
                proteinG = item.proteinG,
                carbsG = item.carbsG,
                fatG = item.fatG,
                fiberG = item.fiberG,
            )
        }
        db.mealDao().insertMealWithItems(meal, entities)
    }

    suspend fun saveCatalogFoodItem(
        dateKey: String,
        slot: MealSlot,
        item: FoodCatalogItem,
        servings: Double,
        source: String = "CATALOG",
    ) = withContext(Dispatchers.IO) {
        val m = servings.coerceIn(0.25, 10.0)
        val cal = (item.calories.toDouble() * m).roundToInt()
        val grams = (item.servingGrams.toDouble() * m).roundToInt()
        val p = ((item.proteinG * m) * 10.0).roundToInt() / 10.0
        val c = ((item.carbsG * m) * 10.0).roundToInt() / 10.0
        val f = ((item.fatG * m) * 10.0).roundToInt() / 10.0
        val fiber = ((item.fiberG * m) * 10.0).roundToInt() / 10.0

        val meal = MealEntryEntity(
            dateKey = dateKey,
            mealSlot = slot.name,
            title = item.name,
            totalCalories = cal,
            proteinG = p,
            carbsG = c,
            fatG = f,
            fiberG = fiber,
            source = source,
        )
        val mealItem = MealItemEntity(
            mealEntryId = 0,
            name = item.name,
            portionDescription = if (m == 1.0) item.servingLabel else "${String.format("%.1f", m)}x ${item.servingLabel}",
            grams = grams,
            calories = cal,
            proteinG = p,
            carbsG = c,
            fatG = f,
            fiberG = fiber,
        )
        db.mealDao().insertMealWithItems(meal, listOf(mealItem))
    }

    suspend fun deleteMeal(mealId: Long) = withContext(Dispatchers.IO) {
        db.mealDao().deleteMealById(mealId)
    }

    suspend fun addWater(dateKey: String, amountMl: Int) = withContext(Dispatchers.IO) {
        db.waterDao().insertWater(WaterLogEntity(dateKey = dateKey, amountMl = amountMl))
    }

    suspend fun undoLastWater(dateKey: String) = withContext(Dispatchers.IO) {
        db.waterDao().deleteLatestForDate(dateKey)
    }

    suspend fun logWeight(weightKg: Double) = withContext(Dispatchers.IO) {
        val today = LocalDate.now().toString()
        db.weightDao().insertWeight(WeightLogEntity(dateKey = today, weightKg = weightKg))
        val existing = db.userProfileDao().getProfileOnce() ?: return@withContext
        val bio = existing.toBiometrics().copy(weightKg = weightKg)
        saveProfileAndTargets(existing.name, bio)
    }

    suspend fun logQuickActivity(
        dateKey: String,
        activityType: ActivityType,
        durationMinutes: Int,
        weightKg: Double,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val burned = calculateActivityCalories(activityType, durationMinutes.toUInt(), weightKg).toInt()
            db.activityDao().insertActivity(
                ActivityLogEntity(
                    dateKey = dateKey,
                    activityType = activityType.name,
                    title = "${activityType.toDisplayLabel()} • ${durationMinutes} phút",
                    durationMinutes = durationMinutes,
                    caloriesBurned = burned,
                )
            )
            burned
        }
    }

    suspend fun deleteActivity(id: Long) = withContext(Dispatchers.IO) {
        db.activityDao().deleteActivityById(id)
    }

    suspend fun saveGeminiSettings(apiKey: String, model: String) {
        settingsStore.saveGeminiSettings(apiKey, model)
    }
}

fun UserProfileEntity.toBiometrics(): UserBiometrics = UserBiometrics(
    age = age.toUInt(),
    gender = runCatching { Gender.valueOf(gender) }.getOrDefault(Gender.MALE),
    heightCm = heightCm,
    weightKg = weightKg,
    targetWeightKg = targetWeightKg,
    bodyFatPercent = bodyFatPercent,
    activityLevel = runCatching { ActivityLevel.valueOf(activityLevel) }.getOrDefault(ActivityLevel.MODERATE),
    goal = runCatching { FitnessGoal.valueOf(goal) }.getOrDefault(FitnessGoal.CUT),
)

fun FitnessGoal.toDisplayLabel(): String = when (this) {
    FitnessGoal.CUT -> "Cut (Giảm mỡ)"
    FitnessGoal.MAINTAIN -> "Maintain (Giữ cân)"
    FitnessGoal.LEAN_BULK -> "Lean Bulk (Tăng cơ sạch)"
    FitnessGoal.BODY_RECOMP -> "Body Recomp (Giảm mỡ tăng cơ)"
}

fun ActivityLevel.toDisplayLabel(): String = when (this) {
    ActivityLevel.SEDENTARY -> "Ít vận động (Văn phòng)"
    ActivityLevel.LIGHT -> "Nhẹ nhàng (Tập 1-3 buổi/tuần)"
    ActivityLevel.MODERATE -> "Vừa phải (Tập 3-5 buổi/tuần)"
    ActivityLevel.ACTIVE -> "Năng động (Tập 6-7 buổi/tuần)"
    ActivityLevel.VERY_ACTIVE -> "Cường độ cao (Vận động viên)"
}

fun ActivityType.toDisplayLabel(): String = when (this) {
    ActivityType.RUNNING -> "Running (Chạy bộ)"
    ActivityType.WALKING -> "Walking (Đi bộ)"
    ActivityType.CYCLING -> "Cycling (Đạp xe)"
    ActivityType.WEIGHT_TRAINING -> "Gym / Weight Training"
    ActivityType.HIIT -> "HIIT Cardio"
    ActivityType.JUMP_ROPE -> "Jump Rope (Nhảy dây)"
    ActivityType.SWIMMING -> "Swimming (Bơi lội)"
    ActivityType.BADMINTON -> "Badminton (Cầu lông)"
    ActivityType.YOGA -> "Yoga / Stretching"
}
