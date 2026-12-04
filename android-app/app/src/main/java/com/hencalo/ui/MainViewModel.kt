package com.hencalo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import com.hencalo.data.local.ActivityLogEntity
import com.hencalo.data.local.AiSettings
import com.hencalo.data.local.MealSlot
import com.hencalo.data.local.MealWithItems
import com.hencalo.data.local.SettingsStore
import com.hencalo.data.local.UserProfileEntity
import com.hencalo.data.local.WeightLogEntity
import com.hencalo.data.repository.HenCaloRepository
import com.hencalo.data.repository.toBiometrics
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

data class EditableScannedItem(
    val id: Int,
    val baseItem: AnalyzedFoodItem,
    val multiplier: Double = 1.0,
    val scaledItem: AnalyzedFoodItem = baseItem,
)

sealed interface ScannerUiState {
    data object Idle : ScannerUiState
    data class Analyzing(val previewBytes: ByteArray) : ScannerUiState
    data class Review(
        val previewBytes: ByteArray,
        val mealTitle: String,
        val items: List<EditableScannedItem>,
        val coachNote: String,
        val validationWarnings: List<String>,
        val selectedSlot: MealSlot,
    ) : ScannerUiState
    data class Error(val message: String, val previewBytes: ByteArray? = null) : ScannerUiState
}

data class DashboardUiState(
    val isLoaded: Boolean = false,
    val profile: UserProfileEntity? = null,
    val selectedDate: LocalDate = LocalDate.now(),
    val meals: List<MealWithItems> = emptyList(),
    val activities: List<ActivityLogEntity> = emptyList(),
    val waterMl: Int = 0,
    val burnedCalories: Int = 0,
    val recentWeights: List<WeightLogEntity> = emptyList(),
    val aiSettings: AiSettings = AiSettings("", SettingsStore.DEFAULT_GEMINI_MODEL),
) {
    val consumedCalories: Int get() = meals.sumOf { it.meal.totalCalories }
    val consumedProtein: Double get() = meals.sumOf { it.meal.proteinG }
    val consumedCarbs: Double get() = meals.sumOf { it.meal.carbsG }
    val consumedFat: Double get() = meals.sumOf { it.meal.fatG }
    val consumedFiber: Double get() = meals.sumOf { it.meal.fiberG }

    val targetCalories: Int get() = profile?.targetCalories ?: 2000
    val remainingCalories: Int get() = (targetCalories + burnedCalories) - consumedCalories
}

data class CoachSuggestionState(
    val isLoading: Boolean = false,
    val text: String? = null,
    val error: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(private val repo: HenCaloRepository) : ViewModel() {

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val dateKeyFlow = _selectedDate.flatMapLatest { date ->
        val key = date.toString()
        combine(
            repo.observeMealsForDate(key),
            repo.observeWaterForDate(key),
            repo.observeActivitiesForDate(key),
            repo.observeBurnedCaloriesForDate(key),
        ) { meals, water, activities, burned ->
            DailyDataBundle(date, meals, water, activities, burned)
        }
    }

    val dashboardState: StateFlow<DashboardUiState> = combine(
        repo.profileFlow,
        dateKeyFlow,
        repo.recentWeightsFlow,
        repo.aiSettingsFlow,
    ) { profile, daily, weights, aiSettings ->
        DashboardUiState(
            isLoaded = true,
            profile = profile,
            selectedDate = daily.date,
            meals = daily.meals,
            activities = daily.activities,
            waterMl = daily.waterMl,
            burnedCalories = daily.burnedCalories,
            recentWeights = weights,
            aiSettings = aiSettings,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(),
    )

    // --- Scanner State ---
    private val _scannerState = MutableStateFlow<ScannerUiState>(ScannerUiState.Idle)
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    // --- Offline Food Search State ---
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<FoodCategory?>(null)
    val selectedCategory: StateFlow<FoodCategory?> = _selectedCategory.asStateFlow()

    private val _searchResults = MutableStateFlow<List<FoodCatalogItem>>(emptyList())
    val searchResults: StateFlow<List<FoodCatalogItem>> = _searchResults.asStateFlow()

    // --- AI Quick Meal Suggestion State ---
    private val _coachSuggestion = MutableStateFlow(CoachSuggestionState())
    val coachSuggestion: StateFlow<CoachSuggestionState> = _coachSuggestion.asStateFlow()

    // --- Toast / Snackbar Feedback ---
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val rustCoreVersion: String = repo.getRustCoreVersion()

    init {
        refreshFoodSearch()
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    fun previousDay() {
        _selectedDate.update { it.minusDays(1) }
    }

    fun nextDay() {
        _selectedDate.update { current ->
            if (current.isBefore(LocalDate.now())) current.plusDays(1) else current
        }
    }

    fun resetToToday() {
        _selectedDate.value = LocalDate.now()
    }

    fun previewNutritionTargets(bio: UserBiometrics): Result<DailyNutritionTargets> =
        repo.previewTargets(bio)

    fun saveOnboardingProfile(
        name: String,
        age: Int,
        gender: Gender,
        heightCm: Double,
        weightKg: Double,
        targetWeightKg: Double,
        activityLevel: ActivityLevel,
        goal: FitnessGoal,
        optionalApiKey: String? = null,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val bio = UserBiometrics(
                age = age.toUInt(),
                gender = gender,
                heightCm = heightCm,
                weightKg = weightKg,
                targetWeightKg = targetWeightKg,
                bodyFatPercent = null,
                activityLevel = activityLevel,
                goal = goal,
            )
            val result = repo.saveProfileAndTargets(name, bio)
            result.onSuccess {
                if (!optionalApiKey.isNullOrBlank()) {
                    repo.saveGeminiSettings(optionalApiKey, SettingsStore.DEFAULT_GEMINI_MODEL)
                }
                _statusMessage.value = "Đã cập nhật mục tiêu Calories & Macro từ Rust Core!"
                onSuccess()
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Không thể lưu hồ sơ."
            }
        }
    }

    fun addWater(amountMl: Int) {
        viewModelScope.launch {
            repo.addWater(_selectedDate.value.toString(), amountMl)
        }
    }

    fun undoWater() {
        viewModelScope.launch {
            repo.undoLastWater(_selectedDate.value.toString())
        }
    }

    fun logWeight(weightKg: Double) {
        viewModelScope.launch {
            repo.logWeight(weightKg)
            _statusMessage.value = "Đã cập nhật cân nặng ${String.format("%.1f", weightKg)} kg!"
        }
    }

    fun logQuickWorkout(activityType: ActivityType, durationMinutes: Int) {
        val weight = dashboardState.value.profile?.weightKg ?: 65.0
        viewModelScope.launch {
            repo.logQuickActivity(
                dateKey = _selectedDate.value.toString(),
                activityType = activityType,
                durationMinutes = durationMinutes,
                weightKg = weight,
            ).onSuccess { burned ->
                _statusMessage.value = "Đã ghi nhận vận động: đốt cháy $burned kcal!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Lỗi tính Calories vận động."
            }
        }
    }

    fun deleteActivity(id: Long) {
        viewModelScope.launch {
            repo.deleteActivity(id)
        }
    }

    fun deleteMeal(mealId: Long) {
        viewModelScope.launch {
            repo.deleteMeal(mealId)
            _statusMessage.value = "Đã xóa bữa ăn khỏi nhật ký."
        }
    }

    // --- AI Food Scanner Actions ---

    fun analyzeMealPhoto(rawBytes: ByteArray) {
        val state = dashboardState.value
        val goal = state.profile?.toBiometrics()?.goal ?: FitnessGoal.CUT
        val remaining = state.remainingCalories

        _scannerState.value = ScannerUiState.Analyzing(rawBytes)
        viewModelScope.launch {
            val result = repo.analyzeMealPhotoWithAi(
                rawImageBytes = rawBytes,
                goal = goal,
                remainingCalories = remaining,
            )
            result.onSuccess { analyzed: AnalyzedMeal ->
                val editableItems = analyzed.items.mapIndexed { idx, item ->
                    EditableScannedItem(id = idx + 1, baseItem = item, multiplier = 1.0, scaledItem = item)
                }
                _scannerState.value = ScannerUiState.Review(
                    previewBytes = rawBytes,
                    mealTitle = analyzed.mealTitle,
                    items = editableItems,
                    coachNote = analyzed.coachNote,
                    validationWarnings = analyzed.validationWarnings,
                    selectedSlot = defaultMealSlotForCurrentTime(),
                )
            }.onFailure { err ->
                _scannerState.value = ScannerUiState.Error(
                    message = err.message ?: "Không phân tích được ảnh bữa ăn.",
                    previewBytes = rawBytes,
                )
            }
        }
    }

    fun updateScannedItemMultiplier(itemId: Int, multiplier: Double) {
        val current = _scannerState.value as? ScannerUiState.Review ?: return
        val updated = current.items.map { item ->
            if (item.id == itemId) {
                val snapped = (multiplier * 10.0).roundToInt() / 10.0
                val scaled = repo.scaleAnalyzedItem(item.baseItem, snapped)
                item.copy(multiplier = snapped, scaledItem = scaled)
            } else {
                item
            }
        }
        _scannerState.value = current.copy(items = updated)
    }

    fun removeScannedItem(itemId: Int) {
        val current = _scannerState.value as? ScannerUiState.Review ?: return
        _scannerState.value = current.copy(items = current.items.filterNot { it.id == itemId })
    }

    fun updateScannedMealSlot(slot: MealSlot) {
        val current = _scannerState.value as? ScannerUiState.Review ?: return
        _scannerState.value = current.copy(selectedSlot = slot)
    }

    fun saveScannedMeal(onSaved: () -> Unit) {
        val current = _scannerState.value as? ScannerUiState.Review ?: return
        if (current.items.isEmpty()) {
            _statusMessage.value = "Không có món nào để lưu."
            return
        }
        viewModelScope.launch {
            repo.saveAnalyzedMeal(
                dateKey = _selectedDate.value.toString(),
                slot = current.selectedSlot,
                title = current.mealTitle,
                items = current.items.map { it.scaledItem },
                coachNote = current.coachNote,
                source = "AI_SCAN",
            )
            _scannerState.value = ScannerUiState.Idle
            _statusMessage.value = "Đã lưu '${current.mealTitle}' vào ${current.selectedSlot.label}!"
            onSaved()
        }
    }

    fun resetScanner() {
        _scannerState.value = ScannerUiState.Idle
    }

    // --- Offline Food Search & Manual Entry Actions ---

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        refreshFoodSearch()
    }

    fun onCategorySelected(category: FoodCategory?) {
        _selectedCategory.value = category
        refreshFoodSearch()
    }

    private fun refreshFoodSearch() {
        _searchResults.value = repo.searchOfflineFoods(
            query = _searchQuery.value,
            category = _selectedCategory.value,
            limit = 50,
        )
    }

    fun logCatalogFood(item: FoodCatalogItem, slot: MealSlot, servings: Double) {
        viewModelScope.launch {
            repo.saveCatalogFoodItem(
                dateKey = _selectedDate.value.toString(),
                slot = slot,
                item = item,
                servings = servings,
                source = "CATALOG",
            )
            _statusMessage.value = "Đã thêm '${item.name}' vào ${slot.label}!"
        }
    }

    fun logManualFood(
        name: String,
        slot: MealSlot,
        grams: Int,
        calories: Int,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
    ) {
        viewModelScope.launch {
            val synthetic = FoodCatalogItem(
                id = "manual",
                name = name.trim(),
                servingLabel = "${grams}g",
                servingGrams = grams.toUInt(),
                calories = calories.toUInt(),
                proteinG = proteinG,
                carbsG = carbsG,
                fatG = fatG,
                fiberG = 0.0,
                category = FoodCategory.VIETNAMESE_DISH,
            )
            repo.saveCatalogFoodItem(
                dateKey = _selectedDate.value.toString(),
                slot = slot,
                item = synthetic,
                servings = 1.0,
                source = "MANUAL",
            )
            _statusMessage.value = "Đã lưu món tự nhập '$name'!"
        }
    }

    // --- Quick AI Coach Suggestion ---

    fun requestQuickAiMealSuggestion() {
        val state = dashboardState.value
        val profile = state.profile ?: return
        val goal = profile.toBiometrics().goal
        val remCal = state.remainingCalories.coerceAtLeast(100)
        val remPro = (profile.proteinGrams - state.consumedProtein.roundToInt()).coerceAtLeast(0)
        val remCarb = (profile.carbsGrams - state.consumedCarbs.roundToInt()).coerceAtLeast(0)
        val remFat = (profile.fatGrams - state.consumedFat.roundToInt()).coerceAtLeast(0)

        _coachSuggestion.value = CoachSuggestionState(isLoading = true)
        viewModelScope.launch {
            repo.getQuickAiMealSuggestion(goal, remCal, remPro, remCarb, remFat)
                .onSuccess { advice ->
                    _coachSuggestion.value = CoachSuggestionState(text = advice)
                }
                .onFailure { err ->
                    _coachSuggestion.value = CoachSuggestionState(error = err.message ?: "Không thể gọi AI Coach.")
                }
        }
    }

    fun saveGeminiSettings(apiKey: String, model: String) {
        viewModelScope.launch {
            repo.saveGeminiSettings(apiKey, model)
            _statusMessage.value = "Đã lưu cấu hình Gemini AI ($model)!"
        }
    }

    companion object {
        fun defaultMealSlotForCurrentTime(): MealSlot {
            val hour = LocalTime.now().hour
            return when (hour) {
                in 5..10 -> MealSlot.BREAKFAST
                in 11..14 -> MealSlot.LUNCH
                in 17..21 -> MealSlot.DINNER
                else -> MealSlot.SNACK
            }
        }

        fun factory(repo: HenCaloRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(repo) as T
            }
    }
}

private data class DailyDataBundle(
    val date: LocalDate,
    val meals: List<MealWithItems>,
    val waterMl: Int,
    val activities: List<ActivityLogEntity>,
    val burnedCalories: Int,
)
