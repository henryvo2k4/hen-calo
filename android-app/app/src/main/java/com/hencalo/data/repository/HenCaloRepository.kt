package com.hencalo.data.repository

import com.hencalo.core.ActivityLevel
import com.hencalo.core.ActivityType
import com.hencalo.core.AdaptiveAdjustment
import com.hencalo.core.AnalyzedFoodItem
import com.hencalo.core.AnalyzedMeal
import com.hencalo.core.DailyNutritionTargets
import com.hencalo.core.FitnessGoal
import com.hencalo.core.FoodCatalogItem
import com.hencalo.core.FoodCategory
import com.hencalo.core.Gender
import com.hencalo.core.GpsPoint
import com.hencalo.core.RunSummary
import com.hencalo.core.UserBiometrics
import com.hencalo.core.analyzeRunTrack
import com.hencalo.core.buildMealAnalysisPrompt
import com.hencalo.core.calculateActivityCalories
import com.hencalo.core.calculateAdaptiveTdeeAdjustment
import com.hencalo.core.calculateDailyTargets
import com.hencalo.core.coreEngineVersion
import com.hencalo.core.estimateStepCalories
import com.hencalo.core.parseAndValidateMealJson
import com.hencalo.core.preprocessMealImage
import com.hencalo.core.scaleFoodItem
import com.hencalo.core.searchFoodCatalog
import com.hencalo.data.local.ActivityLogEntity
import com.hencalo.data.local.AiSettings
import com.hencalo.data.local.AiUserMemoryEntity
import com.hencalo.data.local.AppliedFamilyEventEntity
import com.hencalo.data.local.DailyBurnedRow
import com.hencalo.data.local.DailyCaloriesRow
import com.hencalo.data.local.DailyWaterRow
import com.hencalo.data.local.FoodMemoryEntity
import com.hencalo.data.local.HenCaloDatabase
import com.hencalo.data.local.MealEntryEntity
import com.hencalo.data.local.MealItemEntity
import com.hencalo.data.local.MealPhotoStorage
import com.hencalo.data.local.MealSlot
import com.hencalo.data.local.MealWithItems
import com.hencalo.data.local.RunSessionEntity
import com.hencalo.data.local.SettingsStore
import com.hencalo.data.local.StepLogEntity
import com.hencalo.data.local.UserProfileEntity
import com.hencalo.data.local.WaterLogEntity
import com.hencalo.data.local.WeightLogEntity
import com.hencalo.data.remote.AiProvider
import com.hencalo.data.remote.AiWorkoutPlan
import com.hencalo.data.remote.CloudAccountState
import com.hencalo.data.remote.FamilyGroupState
import com.hencalo.data.remote.FirebaseSyncManager
import com.hencalo.data.remote.SharedFamilyEvent
import com.hencalo.data.remote.WorkoutPlanParser
import com.hencalo.tracking.HealthConnectManager
import com.hencalo.tracking.HealthConnectUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

data class CompletedRunRecord(
    val session: RunSessionEntity,
    val summary: RunSummary,
)

sealed interface AdaptiveCheckInResult {
    data class Ready(
        val adjustment: AdaptiveAdjustment,
        val prevWeekAvgWeightKg: Double,
        val currWeekAvgWeightKg: Double,
        val avgDailyLoggedCalories: Int,
    ) : AdaptiveCheckInResult

    data class NeedMoreData(
        val distinctDaysLogged: Int,
        val requiredDays: Int = 2,
    ) : AdaptiveCheckInResult
}

data class CoachChatTurn(
    val isUser: Boolean,
    val message: String,
)

class HenCaloRepository(
    private val db: HenCaloDatabase,
    private val settingsStore: SettingsStore,
    private val aiProvider: AiProvider,
    private val firebaseSync: FirebaseSyncManager? = null,
    private val photoStorage: MealPhotoStorage? = null,
    private val healthConnect: HealthConnectManager? = null,
) {
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val familyImportMutex = Mutex()

    private val _incomingFamilyNotice = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val incomingFamilyNotice: SharedFlow<String> = _incomingFamilyNotice.asSharedFlow()

    val profileFlow: Flow<UserProfileEntity?> = db.userProfileDao().observeProfile()
    val aiSettingsFlow: Flow<AiSettings> = settingsStore.settingsFlow
    val recentWeightsFlow: Flow<List<WeightLogEntity>> = db.weightDao().observeRecentWeights()
    val aiMemoryFlow: Flow<AiUserMemoryEntity?> = db.aiMemoryDao().observeUserMemory()
    val topFoodMemoriesFlow: Flow<List<FoodMemoryEntity>> = db.aiMemoryDao().observeTopFoodMemories(12)
    val cloudAccountFlow: Flow<CloudAccountState> =
        firebaseSync?.accountState ?: MutableStateFlow(CloudAccountState())
    val familyStateFlow: StateFlow<FamilyGroupState> =
        firebaseSync?.familyState ?: MutableStateFlow(FamilyGroupState())
    val autoSelectFamilyOnMealFlow: Flow<Boolean> = settingsStore.autoSelectFamilyOnMealFlow
    val healthConnectStateFlow: StateFlow<HealthConnectUiState> =
        healthConnect?.state ?: MutableStateFlow(HealthConnectUiState())

    fun initFirebaseSession() {
        val sync = firebaseSync ?: return
        sync.setIncomingFamilyEventsHandler { events ->
            syncScope.launch { processIncomingFamilyEvents(events) }
        }
        syncScope.launch {
            sync.ensureSignedIn()
            refreshFamilySession()
        }
    }

    suspend fun refreshFamilySession() = withContext(Dispatchers.IO) {
        val sync = firebaseSync ?: return@withContext
        sync.ensureSignedIn() ?: return@withContext
        val remoteFamilyId = sync.loadLinkedFamilyId()
        val cachedFamilyId = settingsStore.getFamilyIdOnce()
        val activeFamilyId = remoteFamilyId ?: cachedFamilyId
        if (!activeFamilyId.isNullOrBlank()) {
            settingsStore.saveFamilyId(activeFamilyId)
            sync.attachFamilyListeners(activeFamilyId)
            db.userProfileDao().getProfileOnce()?.let { profile ->
                sync.updateMyFamilyMemberProfile(profile.name, profile.weightKg)
            }
        }
    }

    suspend fun refreshHealthConnectStatus() {
        healthConnect?.refreshStatus()
    }

    fun observeMealsForDate(dateKey: String): Flow<List<MealWithItems>> =
        db.mealDao().observeMealsForDate(dateKey)

    fun observeMealsSince(sinceDateKey: String): Flow<List<MealWithItems>> =
        db.mealDao().observeMealsSince(sinceDateKey)

    fun observeWaterForDate(dateKey: String): Flow<Int> =
        db.waterDao().observeDailyWaterMl(dateKey)

    fun observeDailyWaterSince(sinceDateKey: String): Flow<List<DailyWaterRow>> =
        db.waterDao().observeDailyWaterSince(sinceDateKey)

    fun observeActivitiesForDate(dateKey: String): Flow<List<ActivityLogEntity>> =
        db.activityDao().observeActivitiesForDate(dateKey)

    fun observeActivitiesSince(sinceDateKey: String): Flow<List<ActivityLogEntity>> =
        db.activityDao().observeActivitiesSince(sinceDateKey)

    fun observeBurnedCaloriesForDate(dateKey: String): Flow<Int> =
        db.activityDao().observeDailyBurnedCalories(dateKey)

    fun observeStepsForDate(dateKey: String): Flow<StepLogEntity?> =
        db.stepDao().observeStepsForDate(dateKey)

    fun observeStepsSince(sinceDateKey: String): Flow<List<StepLogEntity>> =
        db.stepDao().observeStepsSince(sinceDateKey)

    fun observeRecentRuns(limit: Int = 20): Flow<List<RunSessionEntity>> =
        db.runSessionDao().observeRecentRuns(limit)

    fun observeRunsSince(sinceDateKey: String): Flow<List<RunSessionEntity>> =
        db.runSessionDao().observeRunsSince(sinceDateKey)

    fun observeDailyCaloriesSince(sinceDateKey: String): Flow<List<DailyCaloriesRow>> =
        db.mealDao().observeDailyCaloriesSince(sinceDateKey)

    fun observeDailyBurnedSince(sinceDateKey: String): Flow<List<DailyBurnedRow>> =
        db.activityDao().observeDailyBurnedSince(sinceDateKey)

    fun observeWeightsSince(sinceDateKey: String): Flow<List<WeightLogEntity>> =
        db.weightDao().observeWeightsSince(sinceDateKey)

    fun observeRecentSteps(limit: Int = 30): Flow<List<StepLogEntity>> =
        db.stepDao().observeRecentSteps(limit)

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
            val weightLog = WeightLogEntity(
                dateKey = LocalDate.now().toString(),
                weightKg = bio.weightKg,
            )
            db.weightDao().insertWeight(weightLog)
            syncScope.launch {
                firebaseSync?.syncProfile(entity)
                firebaseSync?.syncWeight(weightLog)
                firebaseSync?.updateMyFamilyMemberProfile(entity.name, entity.weightKg)
                healthConnect?.writeWeight(bio.weightKg)
            }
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
            val basePrompt = buildMealAnalysisPrompt(goal, remainingCalories)
            val personalContext = buildScanPersonalizationBlock()
            val prompt = if (personalContext.isBlank()) {
                basePrompt
            } else {
                "$basePrompt\n\n$personalContext"
            }

            val rawJson = aiProvider.analyzeMealPhoto(
                jpegBytes = compressedJpeg,
                prompt = prompt,
                apiKey = settings.geminiApiKey,
                model = settings.geminiModel,
            ).getOrThrow()

            val parsed = parseAndValidateMealJson(rawJson)
            firebaseSync?.logAiScanEvent(parsed.items.size)
            parsed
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
        val coachContext = buildCoachPersonalizationBlock()
        val prompt = """
            Bạn là AI Nutrition Coach cá nhân hóa của app HenCalo.
            Người dùng đang theo mục tiêu ${goal.toDisplayLabel()}.
            Chỉ số còn lại trong ngày hôm nay:
            - Calories còn lại: $remainingCalories kcal
            - Protein còn thiếu: ${remainingProtein}g
            - Carbs còn lại: ${remainingCarbs}g
            - Fat còn lại: ${remainingFat}g

            $coachContext

            Hãy gợi ý đúng 2 phương án bữa ăn món Việt dễ mua hoặc dễ nấu, ưu tiên phù hợp với sở thích/thói quen đã học và tránh trùng món vừa ăn hôm nay (nếu có dữ liệu).
            Trình bày ngắn gọn, rõ ràng, gạch đầu dòng, kèm ước lượng Calories và Protein/Carbs/Fat từng phương án.
            Viết bằng tiếng Việt tự nhiên, giữ các từ khóa Calories, Protein, Carbs, Fat, Macro bằng tiếng Anh. Tối đa 140 từ.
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
        itemMultipliers: List<Double>? = null,
        photoBytes: ByteArray? = null,
        sharedWithMemberUids: List<String> = emptyList(),
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val totalCal = items.sumOf { it.calories.toInt() }
        val totalP = items.sumOf { it.proteinG }
        val totalC = items.sumOf { it.carbsG }
        val totalF = items.sumOf { it.fatG }
        val totalFiber = items.sumOf { it.fiberG }
        val createdAtMs = System.currentTimeMillis()
        val localPhotoPath = photoBytes?.let { bytes ->
            photoStorage?.saveMealPhoto(bytes, dateKey, createdAtMs)
        }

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
            photoPath = localPhotoPath,
            createdAtMs = createdAtMs,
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
        val mealId = db.mealDao().insertMealWithItems(meal, entities)
        val senderName = db.userProfileDao().getProfileOnce()?.name ?: "Thành viên"
        syncScope.launch {
            val remoteUrl = if (localPhotoPath != null) {
                firebaseSync?.uploadMealPhoto(File(localPhotoPath), dateKey, createdAtMs)
            } else {
                null
            }
            val syncedMeal = if (remoteUrl != null) {
                db.mealDao().updateMealPhoto(mealId, localPhotoPath, remoteUrl)
                meal.copy(id = mealId, photoRemoteUrl = remoteUrl)
            } else {
                meal.copy(id = mealId)
            }
            firebaseSync?.syncMeal(syncedMeal)
            firebaseSync?.logMealEvent(source, totalCal)
            healthConnect?.writeMealNutrition(syncedMeal)

            if (sharedWithMemberUids.isNotEmpty() && firebaseSync != null) {
                val familyId = firebaseSync.familyState.value.familyId
                val familyPhotoUrl = if (familyId != null && localPhotoPath != null) {
                    firebaseSync.uploadFamilyMealPhoto(familyId, File(localPhotoPath), dateKey, createdAtMs)
                } else {
                    null
                }
                val thumbBase64 = if (localPhotoPath != null) {
                    photoStorage?.encodeThumbnailBase64(localPhotoPath)
                } else {
                    null
                }
                firebaseSync.publishSharedMealEvent(
                    targetUids = sharedWithMemberUids,
                    senderName = senderName,
                    meal = syncedMeal,
                    items = entities,
                    familyPhotoRemoteUrl = familyPhotoUrl,
                    photoThumbBase64 = thumbBase64,
                )
            }
        }

        // Learn from user's final confirmed portions & slider adjustments
        learnFromAiScanItems(items, itemMultipliers)
    }

    suspend fun saveCatalogFoodItem(
        dateKey: String,
        slot: MealSlot,
        item: FoodCatalogItem,
        servings: Double,
        source: String = "CATALOG",
        sharedWithMemberUids: List<String> = emptyList(),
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
            portionDescription = if (m == 1.0) item.servingLabel else "${String.format(Locale.US, "%.1f", m)}x ${item.servingLabel}",
            grams = grams,
            calories = cal,
            proteinG = p,
            carbsG = c,
            fatG = f,
            fiberG = fiber,
        )
        db.mealDao().insertMealWithItems(meal, listOf(mealItem))
        val senderName = db.userProfileDao().getProfileOnce()?.name ?: "Thành viên"
        syncScope.launch {
            firebaseSync?.syncMeal(meal)
            firebaseSync?.logMealEvent(source, cal)
            healthConnect?.writeMealNutrition(meal)
            if (sharedWithMemberUids.isNotEmpty()) {
                firebaseSync?.publishSharedMealEvent(
                    targetUids = sharedWithMemberUids,
                    senderName = senderName,
                    meal = meal,
                    items = listOf(mealItem),
                    familyPhotoRemoteUrl = null,
                    photoThumbBase64 = null,
                )
            }
        }

        learnSingleFoodItem(
            displayName = item.name,
            grams = grams,
            calories = cal,
            proteinG = p,
            carbsG = c,
            fatG = f,
            multiplier = m,
            isAiScanFeedback = false,
        )
    }

    suspend fun deleteMeal(mealId: Long) = withContext(Dispatchers.IO) {
        val existing = db.mealDao().getMealByIdOnce(mealId)
        db.mealDao().deleteMealById(mealId)
        if (existing != null) {
            photoStorage?.deletePhoto(existing.photoPath)
            syncScope.launch { firebaseSync?.deleteMeal(existing.dateKey, existing.createdAtMs) }
        }
    }

    suspend fun saveDietaryNotes(notes: String) = withContext(Dispatchers.IO) {
        val current = db.aiMemoryDao().getUserMemoryOnce() ?: AiUserMemoryEntity()
        val updated = current.copy(
            dietaryNotes = notes.trim(),
            updatedAtMs = System.currentTimeMillis(),
        )
        db.aiMemoryDao().upsertUserMemory(updated)
        syncScope.launch { firebaseSync?.syncAiUserMemory(updated) }
    }

    suspend fun clearAiMemory() = withContext(Dispatchers.IO) {
        db.aiMemoryDao().clearFoodMemories()
        db.aiMemoryDao().clearUserMemory()
    }

    private suspend fun learnFromAiScanItems(
        items: List<AnalyzedFoodItem>,
        multipliers: List<Double>?,
    ) {
        items.forEachIndexed { idx, item ->
            val mult = multipliers?.getOrNull(idx) ?: 1.0
            learnSingleFoodItem(
                displayName = item.name,
                grams = item.estimatedGrams.toInt(),
                calories = item.calories.toInt(),
                proteinG = item.proteinG,
                carbsG = item.carbsG,
                fatG = item.fatG,
                multiplier = mult,
                isAiScanFeedback = true,
            )
        }
        refreshLearnedSummary()
    }

    private suspend fun learnSingleFoodItem(
        displayName: String,
        grams: Int,
        calories: Int,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        multiplier: Double,
        isAiScanFeedback: Boolean,
    ) {
        val key = normalizeFoodKey(displayName)
        if (key.isBlank()) return
        val now = System.currentTimeMillis()
        val existing = db.aiMemoryDao().getFoodMemoryByName(key)
        val updatedFood = if (existing == null) {
            FoodMemoryEntity(
                normalizedName = key,
                displayName = displayName.trim(),
                preferredGrams = grams,
                preferredCalories = calories,
                preferredProteinG = proteinG,
                preferredCarbsG = carbsG,
                preferredFatG = fatG,
                avgMultiplier = multiplier.coerceIn(0.4, 2.5),
                frequencyCount = 1,
                lastEatenMs = now,
            )
        } else {
            val alpha = 0.35
            val newMult = (existing.avgMultiplier * (1 - alpha)) + (multiplier.coerceIn(0.4, 2.5) * alpha)
            existing.copy(
                displayName = displayName.trim(),
                preferredGrams = ((existing.preferredGrams * (1 - alpha)) + (grams * alpha)).roundToInt(),
                preferredCalories = ((existing.preferredCalories * (1 - alpha)) + (calories * alpha)).roundToInt(),
                preferredProteinG = ((existing.preferredProteinG * (1 - alpha) + proteinG * alpha) * 10.0).roundToInt() / 10.0,
                preferredCarbsG = ((existing.preferredCarbsG * (1 - alpha) + carbsG * alpha) * 10.0).roundToInt() / 10.0,
                preferredFatG = ((existing.preferredFatG * (1 - alpha) + fatG * alpha) * 10.0).roundToInt() / 10.0,
                avgMultiplier = (newMult * 100.0).roundToInt() / 100.0,
                frequencyCount = existing.frequencyCount + 1,
                lastEatenMs = now,
            )
        }
        db.aiMemoryDao().upsertFoodMemory(updatedFood)
        syncScope.launch { firebaseSync?.syncFoodMemory(updatedFood) }

        if (isAiScanFeedback) {
            val mem = db.aiMemoryDao().getUserMemoryOnce() ?: AiUserMemoryEntity()
            val count = mem.scanFeedbackCount + 1
            val blendedBias = if (mem.scanFeedbackCount == 0) {
                multiplier
            } else {
                (mem.scanBiasRatio * 0.75) + (multiplier * 0.25)
            }
            db.aiMemoryDao().upsertUserMemory(
                mem.copy(
                    scanBiasRatio = (blendedBias.coerceIn(0.5, 2.0) * 100.0).roundToInt() / 100.0,
                    scanFeedbackCount = count,
                    updatedAtMs = now,
                )
            )
        } else {
            refreshLearnedSummary()
        }
    }

    private suspend fun refreshLearnedSummary() {
        val mem = db.aiMemoryDao().getUserMemoryOnce() ?: AiUserMemoryEntity()
        val topFoods = db.aiMemoryDao().getTopFoodMemoriesOnce(5)
        val recentMeals = db.mealDao().getRecentMealsOnce()
        val profile = db.userProfileDao().getProfileOnce()

        val recentDays = recentMeals.groupBy { it.meal.dateKey }.entries.take(7)
        val avgDailyCal = if (recentDays.isNotEmpty()) {
            recentDays.map { it.value.sumOf { m -> m.meal.totalCalories } }.average().roundToInt()
        } else 0
        val avgDailyPro = if (recentDays.isNotEmpty()) {
            recentDays.map { it.value.sumOf { m -> m.meal.proteinG } }.average().roundToInt()
        } else 0

        val parts = mutableListOf<String>()
        if (recentDays.isNotEmpty()) {
            val targetStr = profile?.let { " / Target ${it.targetCalories} kcal, ${it.proteinGrams}g P" }.orEmpty()
            parts += "Trung bình ${recentDays.size} ngày gần đây: $avgDailyCal kcal, ${avgDailyPro}g Protein$targetStr."
        }
        if (mem.scanFeedbackCount >= 2) {
            parts += "Xu hướng khẩu phần thực tế khi scan: ${String.format("%.2f", mem.scanBiasRatio)}x so với ước lượng mặc định."
        }
        if (topFoods.isNotEmpty()) {
            parts += "Món hay ăn: ${topFoods.joinToString(", ") { "${it.displayName} (~${it.preferredGrams}g)" }}."
        }

        val updatedMem = mem.copy(
            learnedSummary = parts.joinToString(" "),
            updatedAtMs = System.currentTimeMillis(),
        )
        db.aiMemoryDao().upsertUserMemory(updatedMem)
        syncScope.launch { firebaseSync?.syncAiUserMemory(updatedMem) }
    }

    private suspend fun buildScanPersonalizationBlock(): String {
        val mem = db.aiMemoryDao().getUserMemoryOnce()
        val topFoods = db.aiMemoryDao().getTopFoodMemoriesOnce(8)
        if (mem == null && topFoods.isEmpty()) return ""

        return buildString {
            appendLine("[Ngữ cảnh cá nhân hóa đã học từ lịch sử người dùng — dùng để hiệu chỉnh khẩu phần chính xác hơn:]")
            if (mem != null && mem.scanFeedbackCount >= 2) {
                appendLine("- Hệ số khẩu phần quen thuộc của người dùng: ${String.format("%.2f", mem.scanBiasRatio)}x so với khẩu phần phổ thông (hãy cân nhắc điều chỉnh gram cho sát thói quen ăn thực tế của họ).")
            }
            if (!mem?.dietaryNotes.isNullOrBlank()) {
                appendLine("- Lưu ý / sở thích ăn uống: ${mem!!.dietaryNotes}")
            }
            if (topFoods.isNotEmpty()) {
                val foodsText = topFoods.joinToString("; ") {
                    "${it.displayName} (~${it.preferredGrams}g, ${it.preferredCalories} kcal, ăn ${it.frequencyCount} lần)"
                }
                appendLine("- Các món người dùng hay ăn & định lượng quen thuộc: $foodsText")
            }
        }.trim()
    }

    private suspend fun buildCoachPersonalizationBlock(): String {
        val mem = db.aiMemoryDao().getUserMemoryOnce()
        val topFoods = db.aiMemoryDao().getTopFoodMemoriesOnce(6)
        val recentMeals = db.mealDao().getRecentMealsOnce()
        val todayKey = LocalDate.now().toString()
        val todayMeals = recentMeals.filter { it.meal.dateKey == todayKey }

        return buildString {
            appendLine("Ngữ cảnh cá nhân hóa đã học về người dùng:")
            if (!mem?.dietaryNotes.isNullOrBlank()) {
                appendLine("- Sở thích / dị ứng / lưu ý riêng: ${mem!!.dietaryNotes}")
            }
            if (!mem?.learnedSummary.isNullOrBlank()) {
                appendLine("- Thói quen gần đây: ${mem!!.learnedSummary}")
            }
            if (todayMeals.isNotEmpty()) {
                val eatenToday = todayMeals.joinToString(", ") { "${it.meal.title} (${it.meal.totalCalories} kcal)" }
                appendLine("- Hôm nay đã ăn: $eatenToday")
            }
            if (topFoods.isNotEmpty()) {
                val favs = topFoods.joinToString(", ") { it.displayName }
                appendLine("- Món yêu thích hay log: $favs")
            }
        }.trim()
    }

    private fun normalizeFoodKey(name: String): String {
        val decomposed = Normalizer.normalize(name.trim().lowercase(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace("đ", "d")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    suspend fun addWater(dateKey: String, amountMl: Int) = withContext(Dispatchers.IO) {
        db.waterDao().insertWater(WaterLogEntity(dateKey = dateKey, amountMl = amountMl))
        syncScope.launch { healthConnect?.writeHydration(amountMl) }
    }

    suspend fun undoLastWater(dateKey: String) = withContext(Dispatchers.IO) {
        db.waterDao().deleteLatestForDate(dateKey)
    }

    suspend fun logWeight(weightKg: Double) = withContext(Dispatchers.IO) {
        val today = LocalDate.now().toString()
        val weightLog = WeightLogEntity(dateKey = today, weightKg = weightKg)
        db.weightDao().insertWeight(weightLog)
        syncScope.launch {
            firebaseSync?.syncWeight(weightLog)
            healthConnect?.writeWeight(weightKg)
        }
        val existing = db.userProfileDao().getProfileOnce() ?: return@withContext
        val bio = existing.toBiometrics().copy(weightKg = weightKg)
        saveProfileAndTargets(existing.name, bio)
    }

    suspend fun logQuickActivity(
        dateKey: String,
        activityType: ActivityType,
        durationMinutes: Int,
        weightKg: Double,
        sharedWithMemberUids: List<String> = emptyList(),
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val burned = calculateActivityCalories(activityType, durationMinutes.toUInt(), weightKg).toInt()
            val activity = ActivityLogEntity(
                dateKey = dateKey,
                activityType = activityType.name,
                title = "${activityType.toDisplayLabel()} • $durationMinutes phút",
                durationMinutes = durationMinutes,
                caloriesBurned = burned,
            )
            db.activityDao().insertActivity(activity)
            val senderName = db.userProfileDao().getProfileOnce()?.name ?: "Thành viên"
            syncScope.launch {
                firebaseSync?.syncActivity(activity)
                firebaseSync?.logWorkoutEvent(activityType.name, burned)
                healthConnect?.writeWorkout(activity)
                if (sharedWithMemberUids.isNotEmpty()) {
                    firebaseSync?.publishSharedActivityEvent(
                        targetUids = sharedWithMemberUids,
                        senderName = senderName,
                        activity = activity,
                    )
                }
            }
            burned
        }
    }

    suspend fun deleteActivity(id: Long) = withContext(Dispatchers.IO) {
        val existing = db.activityDao().getActivityByIdOnce(id)
        db.activityDao().deleteActivityById(id)
        if (existing != null) {
            syncScope.launch { firebaseSync?.deleteActivity(existing.dateKey, existing.createdAtMs) }
        }
    }

    suspend fun saveGeminiSettings(apiKey: String, model: String) {
        settingsStore.saveGeminiSettings(apiKey, model)
    }

    suspend fun syncWithHealthConnect(): Result<String> = withContext(Dispatchers.IO) {
        val hc = healthConnect
            ?: return@withContext Result.failure(IllegalStateException("Health Connect chưa khả dụng."))
        runCatching {
            hc.setSyncing(true)
            try {
                val payload = hc.pullRecentData(days = 7).getOrThrow()
                val profile = db.userProfileDao().getProfileOnce()
                val weightKg = profile?.weightKg ?: 65.0
                val heightCm = profile?.heightCm ?: 170.0

                var updatedStepsDays = 0
                payload.dailySteps.forEach { (dateKey, hcSteps) ->
                    val existing = db.stepDao().getStepsForDateOnce(dateKey)
                    val mergedSteps = maxOf(existing?.steps ?: 0, hcSteps)
                    if (existing == null || mergedSteps > existing.steps) {
                        val cal = runCatching {
                            estimateStepCalories(mergedSteps.toUInt(), weightKg, heightCm).toInt()
                        }.getOrDefault((mergedSteps * 0.04).roundToInt())
                        db.stepDao().upsertSteps(
                            StepLogEntity(
                                dateKey = dateKey,
                                steps = mergedSteps,
                                caloriesBurned = cal,
                                lastHardwareCounter = existing?.lastHardwareCounter ?: 0L,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                        )
                        updatedStepsDays++
                    }
                }

                var importedWeights = 0
                payload.weights.forEach { w ->
                    if (db.weightDao().countWeightByTimestamp(w.dateKey, w.timestampMs) == 0) {
                        db.weightDao().insertWeight(
                            WeightLogEntity(
                                dateKey = w.dateKey,
                                weightKg = w.weightKg,
                                createdAtMs = w.timestampMs,
                            )
                        )
                        importedWeights++
                    }
                }

                var importedExercises = 0
                payload.exercises.forEach { ex ->
                    if (db.activityDao().countActivityByTimestamp(ex.dateKey, ex.timestampMs) == 0) {
                        val burned = if (ex.caloriesBurned > 0) {
                            ex.caloriesBurned
                        } else {
                            runCatching {
                                calculateActivityCalories(
                                    ex.activityType,
                                    ex.durationMinutes.toUInt(),
                                    weightKg,
                                ).toInt()
                            }.getOrDefault(ex.durationMinutes * 5)
                        }
                        db.activityDao().insertActivity(
                            ActivityLogEntity(
                                dateKey = ex.dateKey,
                                activityType = ex.activityType.name,
                                title = ex.title,
                                durationMinutes = ex.durationMinutes,
                                caloriesBurned = burned,
                                createdAtMs = ex.timestampMs,
                            )
                        )
                        importedExercises++
                    }
                }

                val summary = "Đồng bộ Health Connect xong: $updatedStepsDays ngày bước chân, $importedWeights cân nặng, $importedExercises bài tập mới."
                hc.markSynced(summary)
                summary
            } finally {
                hc.setSyncing(false)
            }
        }
    }

    suspend fun syncAllLocalToCloud(): Result<String> = withContext(Dispatchers.IO) {
        val sync = firebaseSync ?: return@withContext Result.failure(IllegalStateException("Firebase chưa khả dụng."))
        runCatching {
            sync.setSyncing(true)
            try {
                sync.ensureSignedIn() ?: throw IllegalStateException("Không kết nối được tới Firebase Auth.")
                db.userProfileDao().getProfileOnce()?.let { sync.syncProfile(it) }
                db.mealDao().getRecentMealsOnce().forEach { wrapper ->
                    var meal = wrapper.meal
                    val localPath = meal.photoPath
                    if (!localPath.isNullOrBlank() && meal.photoRemoteUrl.isNullOrBlank()) {
                        val uploadedUrl = sync.uploadMealPhoto(File(localPath), meal.dateKey, meal.createdAtMs)
                        if (uploadedUrl != null) {
                            db.mealDao().updateMealPhoto(meal.id, localPath, uploadedUrl)
                            meal = meal.copy(photoRemoteUrl = uploadedUrl)
                        }
                    }
                    sync.syncMeal(meal)
                }
                db.weightDao().getRecentWeightsOnce().forEach { sync.syncWeight(it) }
                db.activityDao().getRecentActivitiesOnce().forEach { sync.syncActivity(it) }
                db.aiMemoryDao().getUserMemoryOnce()?.let { sync.syncAiUserMemory(it) }
                db.aiMemoryDao().getTopFoodMemoriesOnce(50).forEach { sync.syncFoodMemory(it) }
                sync.markSynced()
                "Đã đồng bộ toàn bộ hồ sơ, ảnh bữa ăn, nhật ký & AI Memory lên Firebase Cloud!"
            } finally {
                sync.setSyncing(false)
            }
        }
    }

    suspend fun restoreFromCloud(): Result<String> = withContext(Dispatchers.IO) {
        val sync = firebaseSync ?: return@withContext Result.failure(IllegalStateException("Firebase chưa khả dụng."))
        runCatching {
            val snap = sync.pullBackupFromCloud().getOrThrow()
            var restoredCount = 0
            snap.profile?.let {
                db.userProfileDao().upsertProfile(it)
                restoredCount++
            }
            snap.meals.forEach { remoteMeal ->
                if (db.mealDao().countMealByTimestamp(remoteMeal.dateKey, remoteMeal.createdAtMs) == 0) {
                    val localPhotoPath = if (!remoteMeal.photoRemoteUrl.isNullOrBlank() && photoStorage != null) {
                        val dest = photoStorage.fileFor(remoteMeal.dateKey, remoteMeal.createdAtMs)
                        if (dest.exists() || sync.downloadMealPhoto(remoteMeal.photoRemoteUrl, dest)) {
                            dest.absolutePath
                        } else null
                    } else null

                    val mealToSave = remoteMeal.copy(photoPath = localPhotoPath)
                    db.mealDao().insertMealWithItems(
                        mealToSave,
                        listOf(
                            MealItemEntity(
                                mealEntryId = 0,
                                name = mealToSave.title,
                                portionDescription = "Khôi phục từ Cloud",
                                grams = 0,
                                calories = mealToSave.totalCalories,
                                proteinG = mealToSave.proteinG,
                                carbsG = mealToSave.carbsG,
                                fatG = mealToSave.fatG,
                                fiberG = mealToSave.fiberG,
                            )
                        )
                    )
                    restoredCount++
                }
            }
            snap.weights.forEach { w ->
                if (db.weightDao().countWeightByTimestamp(w.dateKey, w.createdAtMs) == 0) {
                    db.weightDao().insertWeight(w)
                    restoredCount++
                }
            }
            snap.activities.forEach { a ->
                if (db.activityDao().countActivityByTimestamp(a.dateKey, a.createdAtMs) == 0) {
                    db.activityDao().insertActivity(a)
                    restoredCount++
                }
            }
            snap.aiMemory?.let {
                db.aiMemoryDao().upsertUserMemory(it)
                restoredCount++
            }
            snap.foodMemories.forEach { fm ->
                db.aiMemoryDao().upsertFoodMemory(fm)
                restoredCount++
            }
            if (!snap.linkedFamilyId.isNullOrBlank()) {
                settingsStore.saveFamilyId(snap.linkedFamilyId)
                sync.attachFamilyListeners(snap.linkedFamilyId)
            }
            "Đã đồng bộ về máy ($restoredCount mục dữ liệu & ảnh từ Cloud)!"
        }
    }

    suspend fun linkOrCreateEmailAccount(email: String, password: String): Result<String> {
        val sync = firebaseSync ?: return Result.failure(IllegalStateException("Firebase chưa khả dụng."))
        return sync.linkOrCreateEmailAccount(email, password).map {
            syncAllLocalToCloud()
            refreshFamilySession()
            "Đã liên kết tài khoản & đồng bộ dữ liệu lên Cloud!"
        }
    }

    suspend fun signInWithEmailAndRestore(email: String, password: String): Result<String> {
        val sync = firebaseSync ?: return Result.failure(IllegalStateException("Firebase chưa khả dụng."))
        return sync.signInWithEmail(email, password).mapCatching {
            val msg = restoreFromCloud().getOrThrow()
            refreshFamilySession()
            msg
        }
    }

    suspend fun signOutToGuest(): Result<Unit> {
        val sync = firebaseSync ?: return Result.success(Unit)
        settingsStore.saveFamilyId(null)
        return sync.signOutToGuest()
    }

    // ==================== FAMILY GROUP & SHARED SYNC ====================

    suspend fun createFamily(familyName: String): Result<String> = withContext(Dispatchers.IO) {
        val sync = firebaseSync ?: return@withContext Result.failure(IllegalStateException("Firebase chưa khả dụng."))
        val profile = db.userProfileDao().getProfileOnce()
        val memberName = profile?.name ?: "Bạn"
        val weightKg = profile?.weightKg ?: 65.0
        sync.createFamily(familyName, memberName, weightKg).onSuccess { code ->
            settingsStore.saveFamilyId(code)
        }
    }

    suspend fun joinFamily(inviteCode: String): Result<String> = withContext(Dispatchers.IO) {
        val sync = firebaseSync ?: return@withContext Result.failure(IllegalStateException("Firebase chưa khả dụng."))
        val profile = db.userProfileDao().getProfileOnce()
        val memberName = profile?.name ?: "Bạn"
        val weightKg = profile?.weightKg ?: 65.0
        val cleanCode = com.hencalo.data.remote.FamilyInviteCodeHelper.normalize(inviteCode)
        sync.joinFamily(cleanCode, memberName, weightKg).onSuccess {
            settingsStore.saveFamilyId(cleanCode)
        }
    }

    suspend fun leaveFamily(): Result<Unit> = withContext(Dispatchers.IO) {
        val sync = firebaseSync ?: return@withContext Result.success(Unit)
        sync.leaveFamily().onSuccess {
            settingsStore.saveFamilyId(null)
        }
    }

    suspend fun saveAutoSelectFamilyOnMeal(enabled: Boolean) {
        settingsStore.saveAutoSelectFamilyOnMeal(enabled)
    }

    suspend fun syncFamilyNow(): Result<String> = withContext(Dispatchers.IO) {
        val sync = firebaseSync ?: return@withContext Result.failure(IllegalStateException("Firebase chưa khả dụng."))
        val events = sync.pullPendingFamilyEventsOnce().getOrElse { return@withContext Result.failure(it) }
        val imported = processIncomingFamilyEvents(events, emitNotice = false)
        Result.success(
            if (imported > 0) {
                "Đã đồng bộ $imported bữa ăn / hoạt động mới từ gia đình!"
            } else {
                "Dữ liệu gia đình đã mới nhất rồi!"
            }
        )
    }

    private suspend fun processIncomingFamilyEvents(
        events: List<SharedFamilyEvent>,
        emitNotice: Boolean = true,
    ): Int = familyImportMutex.withLock {
        val sync = firebaseSync ?: return@withLock 0
        val myUid = sync.accountState.value.uid ?: return@withLock 0
        val profile = db.userProfileDao().getProfileOnce()
        val myWeightKg = profile?.weightKg ?: 65.0

        var importedCount = 0
        var lastTitle = ""
        var lastSender = ""
        var lastType = ""

        events.sortedBy { it.createdAtMs }.forEach { event ->
            if (event.senderUid == myUid) return@forEach
            if (db.familyEventDao().hasApplied(event.eventId) > 0) return@forEach

            // Mark as applied immediately so concurrent snapshot callbacks cannot double-insert
            db.familyEventDao().markApplied(AppliedFamilyEventEntity(eventId = event.eventId))

            when (event.eventType) {
                "MEAL" -> {
                    val slot = event.mealSlot ?: MealSlot.LUNCH.name
                    val localPhotoPath = run {
                        val storage = photoStorage ?: return@run null
                        val dest = storage.fileFor(event.dateKey, event.createdAtMs)
                        val fromRemote = if (!event.photoRemoteUrl.isNullOrBlank()) {
                            dest.exists() || sync.downloadMealPhoto(event.photoRemoteUrl, dest)
                        } else {
                            false
                        }
                        if (fromRemote) {
                            dest.absolutePath
                        } else {
                            storage.saveBase64Photo(event.photoThumbBase64, event.dateKey, event.createdAtMs)
                        }
                    }

                    val meal = MealEntryEntity(
                        dateKey = event.dateKey,
                        mealSlot = slot,
                        title = event.title,
                        totalCalories = event.totalCalories ?: 0,
                        proteinG = event.proteinG ?: 0.0,
                        carbsG = event.carbsG ?: 0.0,
                        fatG = event.fatG ?: 0.0,
                        fiberG = event.fiberG ?: 0.0,
                        source = event.source ?: "AI_SCAN",
                        coachNote = event.coachNote,
                        photoPath = localPhotoPath,
                        photoRemoteUrl = event.photoRemoteUrl,
                        sharedByName = event.senderName,
                        createdAtMs = event.createdAtMs,
                    )
                    val mealItems = if (event.items.isNotEmpty()) {
                        event.items.map { item ->
                            MealItemEntity(
                                mealEntryId = 0,
                                name = item.name,
                                portionDescription = item.portionDescription,
                                grams = item.grams,
                                calories = item.calories,
                                proteinG = item.proteinG,
                                carbsG = item.carbsG,
                                fatG = item.fatG,
                                fiberG = item.fiberG,
                            )
                        }
                    } else {
                        listOf(
                            MealItemEntity(
                                mealEntryId = 0,
                                name = meal.title,
                                portionDescription = "Đồng bộ từ ${event.senderName}",
                                grams = 0,
                                calories = meal.totalCalories,
                                proteinG = meal.proteinG,
                                carbsG = meal.carbsG,
                                fatG = meal.fatG,
                                fiberG = meal.fiberG,
                            )
                        )
                    }
                    db.mealDao().insertMealWithItems(meal, mealItems)
                    syncScope.launch {
                        sync.syncMeal(meal)
                        healthConnect?.writeMealNutrition(meal)
                    }
                    importedCount++
                    lastTitle = meal.title
                    lastSender = event.senderName
                    lastType = "bữa ăn"
                }

                "ACTIVITY" -> {
                    val mins = (event.durationMinutes ?: 30).coerceIn(1, 1440)
                    val parsedType = event.activityType?.let { raw ->
                        runCatching { ActivityType.valueOf(raw.uppercase()) }.getOrNull()
                    }
                    val personalCalories = if (parsedType != null) {
                        runCatching {
                            calculateActivityCalories(parsedType, mins.toUInt(), myWeightKg).toInt()
                        }.getOrDefault(event.caloriesBurned ?: 0)
                    } else {
                        event.caloriesBurned ?: 0
                    }
                    val activity = ActivityLogEntity(
                        dateKey = event.dateKey,
                        activityType = event.activityType ?: ActivityType.RUNNING.name,
                        title = event.title,
                        durationMinutes = mins,
                        caloriesBurned = personalCalories,
                        distanceKm = event.distanceKm,
                        sharedByName = event.senderName,
                        createdAtMs = event.createdAtMs,
                    )
                    db.activityDao().insertActivity(activity)
                    syncScope.launch {
                        sync.syncActivity(activity)
                        healthConnect?.writeWorkout(activity)
                    }
                    importedCount++
                    lastTitle = activity.title
                    lastSender = event.senderName
                    lastType = "hoạt động"
                }
            }
        }

        if (emitNotice && importedCount > 0) {
            val msg = if (importedCount == 1) {
                "Đã đồng bộ $lastType '$lastTitle' từ $lastSender!"
            } else {
                "Đã đồng bộ $importedCount bữa ăn / hoạt động mới từ gia đình!"
            }
            _incomingFamilyNotice.tryEmit(msg)
        }
        importedCount
    }

    // ==================== PHASE 3: STEP COUNTER, GPS RUN & AI WORKOUT COACH ====================

    suspend fun recordHardwareStepCounter(rawCounter: Long) = withContext(Dispatchers.IO) {
        if (rawCounter < 0L) return@withContext
        val today = LocalDate.now().toString()
        val profile = db.userProfileDao().getProfileOnce()
        val weightKg = profile?.weightKg ?: 65.0
        val heightCm = profile?.heightCm ?: 170.0
        val existing = db.stepDao().getStepsForDateOnce(today)

        val updatedSteps = if (existing == null) {
            0
        } else if (rawCounter >= existing.lastHardwareCounter) {
            val delta = (rawCounter - existing.lastHardwareCounter).coerceAtMost(50_000L).toInt()
            existing.steps + delta
        } else {
            // Device rebooted: hardware counter reset to 0
            existing.steps + rawCounter.coerceAtMost(50_000L).toInt()
        }

        val stepCalories = runCatching {
            estimateStepCalories(updatedSteps.toUInt(), weightKg, heightCm).toInt()
        }.getOrDefault((updatedSteps * 0.04).roundToInt())

        db.stepDao().upsertSteps(
            StepLogEntity(
                dateKey = today,
                steps = updatedSteps,
                caloriesBurned = stepCalories,
                lastHardwareCounter = rawCounter,
                updatedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun addManualSteps(dateKey: String, deltaSteps: Int) = withContext(Dispatchers.IO) {
        if (deltaSteps == 0) return@withContext
        val profile = db.userProfileDao().getProfileOnce()
        val weightKg = profile?.weightKg ?: 65.0
        val heightCm = profile?.heightCm ?: 170.0
        val existing = db.stepDao().getStepsForDateOnce(dateKey)
        val newSteps = ((existing?.steps ?: 0) + deltaSteps).coerceIn(0, 150_000)
        val stepCalories = runCatching {
            estimateStepCalories(newSteps.toUInt(), weightKg, heightCm).toInt()
        }.getOrDefault((newSteps * 0.04).roundToInt())

        db.stepDao().upsertSteps(
            StepLogEntity(
                dateKey = dateKey,
                steps = newSteps,
                caloriesBurned = stepCalories,
                lastHardwareCounter = existing?.lastHardwareCounter ?: 0L,
                updatedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun finishAndSaveGpsRun(
        rawPoints: List<GpsPoint>,
        elapsedSeconds: Int,
        weightKg: Double,
        sharedWithMemberUids: List<String> = emptyList(),
    ): Result<CompletedRunRecord> = withContext(Dispatchers.IO) {
        runCatching {
            require(rawPoints.size >= 2) {
                "Chưa thu thập đủ tín hiệu GPS (cần ít nhất 2 điểm di chuyển ngoài trời)."
            }
            val summary = analyzeRunTrack(rawPoints, weightKg)
            val today = LocalDate.now().toString()

            val sampledRoute = downsampleRoute(rawPoints, maxPoints = 200)
            val routeJson = sampledRoute.joinToString(prefix = "[", postfix = "]") { pt ->
                "[${String.format(Locale.US, "%.6f", pt.latitude)},${String.format(Locale.US, "%.6f", pt.longitude)}]"
            }
            val splitsJson = summary.splits.joinToString(prefix = "[", postfix = "]") { sp ->
                "{\"km\":${sp.kmIndex},\"sec\":${sp.durationSec},\"pace\":${sp.paceSecPerKm}}"
            }

            val durationSec = summary.movingDurationSec.toInt().coerceAtLeast(elapsedSeconds.coerceAtLeast(1))
            val session = RunSessionEntity(
                dateKey = today,
                distanceKm = summary.distanceKm,
                movingDurationSec = durationSec,
                avgPaceSecPerKm = summary.avgPaceSecPerKm.toInt(),
                avgSpeedKmh = summary.avgSpeedKmh,
                elevationGainM = summary.elevationGainM,
                caloriesBurned = summary.caloriesBurned.toInt(),
                routeJson = routeJson,
                splitsJson = splitsJson,
            )
            val sessionId = db.runSessionDao().insertRun(session)

            val durationMins = (durationSec / 60).coerceAtLeast(1)
            val activity = ActivityLogEntity(
                dateKey = today,
                activityType = ActivityType.RUNNING.name,
                title = "GPS Run • ${String.format(Locale.US, "%.2f", summary.distanceKm)} km",
                durationMinutes = durationMins,
                caloriesBurned = summary.caloriesBurned.toInt(),
                distanceKm = summary.distanceKm,
            )
            db.activityDao().insertActivity(activity)
            val senderName = db.userProfileDao().getProfileOnce()?.name ?: "Thành viên"
            syncScope.launch {
                firebaseSync?.syncActivity(activity)
                firebaseSync?.logWorkoutEvent("GPS_RUNNING", activity.caloriesBurned)
                healthConnect?.writeWorkout(activity)
                if (sharedWithMemberUids.isNotEmpty()) {
                    firebaseSync?.publishSharedActivityEvent(
                        targetUids = sharedWithMemberUids,
                        senderName = senderName,
                        activity = activity,
                    )
                }
            }
            CompletedRunRecord(session = session.copy(id = sessionId), summary = summary)
        }
    }

    suspend fun deleteRunSession(id: Long) = withContext(Dispatchers.IO) {
        db.runSessionDao().deleteRunById(id)
    }

    suspend fun generateAiWorkoutPlan(
        goalLabel: String,
        location: String,
        durationMinutes: Int,
        injuryNotes: String,
    ): Result<AiWorkoutPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsStore.getSettingsOnce()
            val profile = db.userProfileDao().getProfileOnce()
            val mem = db.aiMemoryDao().getUserMemoryOnce()
            val profileContext = if (profile != null) {
                "Người dùng: ${profile.gender}, ${profile.age} tuổi, cao ${profile.heightCm.toInt()}cm, nặng ${profile.weightKg}kg, BMI ${profile.bmi}."
            } else {
                "Người dùng phổ thông."
            }
            val notes = buildString {
                if (injuryNotes.isNotBlank()) append("Lưu ý chấn thương / yêu cầu: ${injuryNotes.trim()}. ")
                val dietary = mem?.dietaryNotes
                if (!dietary.isNullOrBlank()) append("Ghi chú sức khỏe: $dietary.")
            }

            val prompt = """
                Bạn là AI Workout Coach chuyên nghiệp của ứng dụng HenCalo.
                $profileContext
                Mục tiêu buổi tập: $goalLabel
                Địa điểm / dụng cụ: $location
                Thời lượng mục tiêu: $durationMinutes phút
                $notes

                Hãy thiết kế 1 buổi tập khoa học, an toàn, thực tế (4 đến 7 bài tập) và trả về DUY NHẤT JSON hợp lệ theo schema sau (không giải thích ngoài JSON):
                {
                  "title": "Tên buổi tập ngắn gọn (tiếng Việt + thuật ngữ tiếng Anh)",
                  "summary": "Mô tả ngắn 1 câu về mục tiêu buổi tập",
                  "activity_type": "WEIGHT_TRAINING | HIIT | RUNNING | YOGA",
                  "estimated_minutes": $durationMinutes,
                  "coach_tip": "1 lời khuyên ngắn về khởi động / kỹ thuật thở / phục hồi",
                  "exercises": [
                    {
                      "name": "Tên bài tập (vd: Push-up / Chống đẩy)",
                      "sets": 3,
                      "reps_or_duration": "12 reps hoặc 40 giây",
                      "rest_seconds": 45,
                      "muscle_group": "Nhóm cơ chính",
                      "note": "Gợi ý form ngắn gọn"
                    }
                  ]
                }
            """.trimIndent()

            val rawJson = aiProvider.generateStructuredJson(
                prompt = prompt,
                apiKey = settings.geminiApiKey,
                model = settings.geminiModel,
            ).getOrThrow()

            WorkoutPlanParser.parse(rawJson).getOrThrow()
        }
    }

    suspend fun logCompletedAiWorkout(
        plan: AiWorkoutPlan,
        actualMinutes: Int,
        weightKg: Double,
        sharedWithMemberUids: List<String> = emptyList(),
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val mins = actualMinutes.coerceIn(1, 240)
            val type = runCatching { ActivityType.valueOf(plan.activityType.uppercase()) }
                .getOrDefault(ActivityType.WEIGHT_TRAINING)
            val burned = calculateActivityCalories(type, mins.toUInt(), weightKg).toInt()
            val activity = ActivityLogEntity(
                dateKey = LocalDate.now().toString(),
                activityType = type.name,
                title = "${plan.title} • $mins phút",
                durationMinutes = mins,
                caloriesBurned = burned,
            )
            db.activityDao().insertActivity(activity)
            val senderName = db.userProfileDao().getProfileOnce()?.name ?: "Thành viên"
            syncScope.launch {
                firebaseSync?.syncActivity(activity)
                firebaseSync?.logWorkoutEvent("AI_COACH_${type.name}", burned)
                healthConnect?.writeWorkout(activity)
                if (sharedWithMemberUids.isNotEmpty()) {
                    firebaseSync?.publishSharedActivityEvent(
                        targetUids = sharedWithMemberUids,
                        senderName = senderName,
                        activity = activity,
                    )
                }
            }
            burned
        }
    }

    // ==================== PHASE 4: PROGRESS, ADAPTIVE TDEE & AI CHAT ====================

    fun computeAdaptiveTdeeCheckIn(
        profile: UserProfileEntity,
        weights: List<WeightLogEntity>,
        dailyCalories: List<DailyCaloriesRow>,
    ): AdaptiveCheckInResult {
        val byDate = weights
            .groupBy { it.dateKey }
            .mapValues { (_, list) -> list.map { it.weightKg }.average() }
            .toSortedMap()

        if (byDate.size < 2) {
            return AdaptiveCheckInResult.NeedMoreData(distinctDaysLogged = byDate.size, requiredDays = 2)
        }

        val today = LocalDate.now()
        val weekBoundary = today.minusDays(7).toString()
        val twoWeekBoundary = today.minusDays(14).toString()

        val prevWindow = byDate.filterKeys { it >= twoWeekBoundary && it < weekBoundary }.values
        val currWindow = byDate.filterKeys { it >= weekBoundary }.values

        val (prevAvg, currAvg) = if (prevWindow.isNotEmpty() && currWindow.isNotEmpty()) {
            prevWindow.average() to currWindow.average()
        } else {
            // Fallback when user has >= 2 check-in days within recent window: split chronologically
            val allValues = byDate.values.toList()
            val mid = (allValues.size / 2).coerceAtLeast(1)
            allValues.take(mid).average() to allValues.drop(mid).average()
        }

        val last7Cal = dailyCalories.filter { it.dateKey >= weekBoundary && it.totalCalories > 0 }
        val avgLoggedCal = if (last7Cal.isNotEmpty()) {
            last7Cal.map { it.totalCalories }.average().roundToInt()
        } else {
            profile.targetCalories
        }

        val bio = profile.toBiometrics()
        val adjustment = runCatching {
            calculateAdaptiveTdeeAdjustment(
                currentTargetCalories = profile.targetCalories.toUInt(),
                gender = bio.gender,
                goal = bio.goal,
                prevWeekAvgWeightKg = prevAvg,
                currWeekAvgWeightKg = currAvg,
                avgDailyLoggedCalories = avgLoggedCal.toUInt(),
            )
        }.getOrElse {
            return AdaptiveCheckInResult.NeedMoreData(distinctDaysLogged = byDate.size, requiredDays = 2)
        }

        return AdaptiveCheckInResult.Ready(
            adjustment = adjustment,
            prevWeekAvgWeightKg = prevAvg,
            currWeekAvgWeightKg = currAvg,
            avgDailyLoggedCalories = avgLoggedCal,
        )
    }

    suspend fun applyAdaptiveTargetCalories(newTargetCalories: Int): Result<UserProfileEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existing = db.userProfileDao().getProfileOnce()
                    ?: throw IllegalStateException("Chưa có hồ sơ người dùng.")
                val floor = if (existing.gender == Gender.FEMALE.name) 1200 else 1500
                val clampedCal = newTargetCalories.coerceAtLeast(floor)
                val deltaCal = clampedCal - existing.targetCalories
                // Adjust carbs primarily to preserve muscle-sparing protein & essential fats
                val newCarbs = (existing.carbsGrams + (deltaCal / 4.0).roundToInt()).coerceAtLeast(60)
                val updated = existing.copy(
                    targetCalories = clampedCal,
                    carbsGrams = newCarbs,
                    updatedAtMs = System.currentTimeMillis(),
                )
                db.userProfileDao().upsertProfile(updated)
                syncScope.launch { firebaseSync?.syncProfile(updated) }
                updated
            }
        }

    suspend fun generateAiPeriodReport(summary: PeriodReportSummary): Result<String> =
        withContext(Dispatchers.IO) {
            val settings = settingsStore.getSettingsOnce()
            val profile = db.userProfileDao().getProfileOnce()
                ?: return@withContext Result.failure(IllegalStateException("Chưa có hồ sơ người dùng."))
            val mem = db.aiMemoryDao().getUserMemoryOnce()
            val periodName = if (summary.periodType == ReportPeriodType.WEEKLY) "TUẦN" else "THÁNG"
            val nextPeriod = if (summary.periodType == ReportPeriodType.WEEKLY) "tuần tới" else "tháng tới"
            val weightStr = when {
                summary.startWeightKg != null && summary.endWeightKg != null && summary.weightDeltaKg != null ->
                    "${String.format(Locale.US, "%.1f", summary.startWeightKg)}kg -> ${String.format(Locale.US, "%.1f", summary.endWeightKg)}kg (${String.format(Locale.US, "%+.1f", summary.weightDeltaKg)}kg)"
                summary.endWeightKg != null -> "${String.format(Locale.US, "%.1f", summary.endWeightKg)}kg"
                else -> "Chưa ghi đủ mốc so sánh"
            }
            val vsPrevCal = summary.caloriesDeltaVsPrev?.let {
                " (${if (it >= 0) "+" else ""}$it kcal so với kỳ trước)"
            }.orEmpty()
            val topFoodsLine = summary.topFoods.take(3).joinToString(", ") { "${it.name} (${it.count}x)" }
                .ifBlank { "Chưa có dữ liệu" }

            val prompt = """
                Bạn là AI Health & Nutrition Coach của ứng dụng HenCalo. Hãy viết **BÁO CÁO $periodName** ngắn gọn, sâu sắc cho kỳ: ${summary.title}.
                - Hồ sơ: ${profile.name}, mục tiêu ${profile.toBiometrics().goal.toDisplayLabel()}, Target ${profile.targetCalories} kcal (P ${profile.proteinGrams}g / C ${profile.carbsGrams}g / F ${profile.fatGrams}g).
                - Độ tuân thủ: Ghi nhật ký ${summary.loggedDaysCount}/${summary.daysInPeriod} ngày, đạt Target ${summary.onTargetDaysCount} ngày (${summary.adherencePercent}%).
                - TB Calories nạp: ${summary.avgDailyCaloriesIn} kcal/ngày$vsPrevCal • Net TB: ${summary.avgNetCalories} kcal.
                - TB Macro: P ${summary.avgProteinG}g (${summary.proteinPct}%) • C ${summary.avgCarbsG}g (${summary.carbsPct}%) • F ${summary.avgFatG}g (${summary.fatPct}%).
                - Vận động: ${summary.totalWorkoutsCount} buổi (đốt ${summary.totalBurnedCalories} kcal), chạy GPS ${String.format(Locale.US, "%.2f", summary.totalRunDistanceKm)} km, TB ${summary.avgDailySteps} bước/ngày.
                - Nước uống TB: ${summary.avgDailyWaterMl} ml/ngày.
                - Cân nặng: $weightStr.
                - Món ăn thường gặp: $topFoodsLine.
                - Ghi chú cá nhân: ${mem?.dietaryNotes.orEmpty().ifBlank { "Không có" }}.

                Trả lời bằng tiếng Việt tự nhiên (giữ thuật ngữ Calories, Protein, Carbs, Fat, Macro, TDEE, Workout bằng tiếng Anh) theo đúng 3 mục ngắn:
                1. Điểm nổi bật trong kỳ
                2. Điểm cần điều chỉnh
                3. 2 hành động cụ thể cho $nextPeriod
                Tối đa 170 từ, bám sát số liệu thực tế.
            """.trimIndent()

            aiProvider.generateNutritionAdvice(prompt, settings.geminiApiKey, settings.geminiModel)
        }

    suspend fun askAiHealthCoach(
        question: String,
        history: List<CoachChatTurn>,
    ): Result<String> = withContext(Dispatchers.IO) {
        val settings = settingsStore.getSettingsOnce()
        val profile = db.userProfileDao().getProfileOnce()
        val todayKey = LocalDate.now().toString()
        val todayMeals = db.mealDao().getRecentMealsOnce().filter { it.meal.dateKey == todayKey }
        val todayActs = db.activityDao().getRecentActivitiesOnce().filter { it.dateKey == todayKey }
        val todaySteps = db.stepDao().getStepsForDateOnce(todayKey)
        val personalBlock = buildCoachPersonalizationBlock()

        val consumedCal = todayMeals.sumOf { it.meal.totalCalories }
        val consumedPro = todayMeals.sumOf { it.meal.proteinG }.roundToInt()
        val burned = todayActs.sumOf { it.caloriesBurned }
        val target = profile?.targetCalories ?: 2000
        val remaining = (target + burned) - consumedCal

        val historyText = history.takeLast(6).joinToString("\n") { turn ->
            val role = if (turn.isUser) "Người dùng" else "Coach"
            "$role: ${turn.message}"
        }

        val prompt = """
            Bạn là AI Health & Nutrition Coach trực tiếp bên trong app HenCalo.
            Hồ sơ hiện tại: ${profile?.let { "${it.name}, ${it.weightKg}kg, mục tiêu ${it.toBiometrics().goal.toDisplayLabel()}, Target ${it.targetCalories} kcal, Protein ${it.proteinGrams}g" } ?: "Chưa thiết lập"}.
            Dữ liệu HÔM NAY ($todayKey):
            - Đã nạp: $consumedCal kcal, Protein ${consumedPro}g (${todayMeals.size} bữa).
            - Vận động: $burned kcal (${todayActs.size} buổi). Bước chân: ${todaySteps?.steps ?: 0} bước (~${todaySteps?.caloriesBurned ?: 0} kcal).
            - Calories còn lại: $remaining kcal.
            $personalBlock

            ${if (historyText.isNotBlank()) "Hội thoại gần đây:\n$historyText\n" else ""}
            Câu hỏi mới của người dùng: "$question"

            Hãy trả lời ngắn gọn, chính xác theo đúng số liệu hôm nay của người dùng (tối đa 140 từ), tiếng Việt tự nhiên, giữ thuật ngữ Calories, Protein, Carbs, Fat, Macro, TDEE, Workout bằng tiếng Anh.
        """.trimIndent()

        aiProvider.generateNutritionAdvice(prompt, settings.geminiApiKey, settings.geminiModel)
    }

    private fun downsampleRoute(points: List<GpsPoint>, maxPoints: Int): List<GpsPoint> {
        if (points.size <= maxPoints) return points
        val step = (points.size.toDouble() / maxPoints).coerceAtLeast(1.0)
        val result = ArrayList<GpsPoint>(maxPoints)
        var i = 0.0
        while (i < points.size) {
            result.add(points[i.toInt()])
            i += step
        }
        if (result.lastOrNull() != points.last()) {
            result.add(points.last())
        }
        return result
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
