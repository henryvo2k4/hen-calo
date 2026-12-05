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
import com.hencalo.core.GpsPoint
import com.hencalo.core.UserBiometrics
import com.hencalo.data.local.ActivityLogEntity
import com.hencalo.data.local.AiSettings
import com.hencalo.data.local.AiUserMemoryEntity
import com.hencalo.data.local.DailyBurnedRow
import com.hencalo.data.local.DailyCaloriesRow
import com.hencalo.data.local.DailyWaterRow
import com.hencalo.data.local.FoodMemoryEntity
import com.hencalo.data.local.MealSlot
import com.hencalo.data.local.MealWithItems
import com.hencalo.data.local.RunSessionEntity
import com.hencalo.data.local.SettingsStore
import com.hencalo.data.local.StepLogEntity
import com.hencalo.data.local.UserProfileEntity
import com.hencalo.data.local.WeightLogEntity
import com.hencalo.data.remote.AiWorkoutPlan
import com.hencalo.data.remote.CloudAccountState
import com.hencalo.data.remote.FamilyGroupState
import com.hencalo.data.repository.AdaptiveCheckInResult
import com.hencalo.data.repository.CoachChatTurn
import com.hencalo.data.repository.CompletedRunRecord
import com.hencalo.data.repository.HenCaloRepository
import com.hencalo.data.repository.PeriodReportCalculator
import com.hencalo.data.repository.PeriodReportSummary
import com.hencalo.data.repository.ReportPeriodType
import com.hencalo.data.repository.toBiometrics
import com.hencalo.tracking.HealthConnectUiState
import com.hencalo.tracking.LiveRunState
import com.hencalo.tracking.RunTrackingStateHolder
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
import java.util.Locale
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
        val selectedFamilyUids: Set<String> = emptySet(),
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
    val stepsToday: Int = 0,
    val stepCaloriesToday: Int = 0,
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

data class WorkoutCoachUiState(
    val isLoading: Boolean = false,
    val plan: AiWorkoutPlan? = null,
    val completedSets: Map<Int, Int> = emptyMap(),
    val error: String? = null,
)

data class ProgressUiState(
    val profile: UserProfileEntity? = null,
    val report: PeriodReportSummary? = null,
    val adaptiveCheckIn: AdaptiveCheckInResult = AdaptiveCheckInResult.NeedMoreData(0, 2),
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(private val repo: HenCaloRepository) : ViewModel() {

    private val _selectedDate = MutableStateFlow(LocalDate.now())

    private val dateKeyFlow = _selectedDate.flatMapLatest { date ->
        val key = date.toString()
        combine(
            repo.observeMealsForDate(key),
            repo.observeWaterForDate(key),
            repo.observeActivitiesForDate(key),
            repo.observeBurnedCaloriesForDate(key),
            repo.observeStepsForDate(key),
        ) { meals, water, activities, burned, stepLog ->
            DailyDataBundle(
                date = date,
                meals = meals,
                waterMl = water,
                activities = activities,
                burnedCalories = burned,
                steps = stepLog?.steps ?: 0,
                stepCalories = stepLog?.caloriesBurned ?: 0,
            )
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
            stepsToday = daily.steps,
            stepCaloriesToday = daily.stepCalories,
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

    // --- Phase 3: GPS Run & AI Workout Coach State ---
    val liveRunState: StateFlow<LiveRunState> = RunTrackingStateHolder.state

    val recentRuns: StateFlow<List<RunSessionEntity>> = repo.observeRecentRuns(20).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val _lastCompletedRun = MutableStateFlow<CompletedRunRecord?>(null)
    val lastCompletedRun: StateFlow<CompletedRunRecord?> = _lastCompletedRun.asStateFlow()

    private val _workoutCoachState = MutableStateFlow(WorkoutCoachUiState())
    val workoutCoachState: StateFlow<WorkoutCoachUiState> = _workoutCoachState.asStateFlow()

    // --- Phase 4 & 5: Weekly/Monthly Analytics Report, Adaptive TDEE & AI Chat ---
    private val _reportPeriodType = MutableStateFlow(ReportPeriodType.WEEKLY)
    private val _reportPeriodOffset = MutableStateFlow(0)

    private val reportLookbackKey: String = LocalDate.now().minusDays(180).toString()

    private val reportNutritionBundleFlow = combine(
        repo.observeDailyCaloriesSince(reportLookbackKey),
        repo.observeDailyBurnedSince(reportLookbackKey),
        repo.observeDailyWaterSince(reportLookbackKey),
        repo.observeMealsSince(reportLookbackKey),
    ) { calories, burned, water, meals ->
        ReportNutritionBundle(calories, burned, water, meals)
    }

    private val reportActivityBundleFlow = combine(
        repo.observeWeightsSince(reportLookbackKey),
        repo.observeStepsSince(reportLookbackKey),
        repo.observeActivitiesSince(reportLookbackKey),
        repo.observeRunsSince(reportLookbackKey),
    ) { weights, steps, activities, runs ->
        ReportActivityBundle(weights, steps, activities, runs)
    }

    val progressState: StateFlow<ProgressUiState> = combine(
        _reportPeriodType,
        _reportPeriodOffset,
        repo.profileFlow,
        reportNutritionBundleFlow,
        reportActivityBundleFlow,
    ) { periodType, offset, profile, nut, act ->
        val targetCal = profile?.targetCalories ?: 2000
        val report = PeriodReportCalculator.compute(
            periodType = periodType,
            periodOffset = offset,
            targetCalories = targetCal,
            allDailyCalories = nut.dailyCalories,
            allDailyBurned = nut.dailyBurned,
            allDailyWater = nut.dailyWater,
            allWeights = act.weights,
            allSteps = act.steps,
            allActivities = act.activities,
            allRuns = act.runs,
            allMeals = nut.meals,
        )
        val checkIn = if (profile != null) {
            repo.computeAdaptiveTdeeCheckIn(
                profile = profile,
                weights = act.weights,
                dailyCalories = nut.dailyCalories,
            )
        } else {
            AdaptiveCheckInResult.NeedMoreData(0, 2)
        }
        ProgressUiState(
            profile = profile,
            report = report,
            adaptiveCheckIn = checkIn,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressUiState(),
    )

    private val _periodAiReportState = MutableStateFlow(CoachSuggestionState())
    val periodAiReportState: StateFlow<CoachSuggestionState> = _periodAiReportState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<CoachChatTurn>>(emptyList())
    val chatMessages: StateFlow<List<CoachChatTurn>> = _chatMessages.asStateFlow()

    private val _isChatLoading = MutableStateFlow(false)
    val isChatLoading: StateFlow<Boolean> = _isChatLoading.asStateFlow()

    // --- Health Connect (Samsung Health / Google Fit) ---
    val healthConnectState: StateFlow<HealthConnectUiState> = repo.healthConnectStateFlow

    // --- Toast / Snackbar Feedback ---
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val aiMemory: StateFlow<AiUserMemoryEntity?> = repo.aiMemoryFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    val topFoodMemories: StateFlow<List<FoodMemoryEntity>> = repo.topFoodMemoriesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val cloudAccount: StateFlow<CloudAccountState> = repo.cloudAccountFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CloudAccountState(),
    )

    val familyState: StateFlow<FamilyGroupState> = repo.familyStateFlow

    val autoSelectFamilyOnMeal: StateFlow<Boolean> = repo.autoSelectFamilyOnMealFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val rustCoreVersion: String = repo.getRustCoreVersion()

    init {
        refreshFoodSearch()
        repo.initFirebaseSession()
        refreshHealthConnectStatus()
        viewModelScope.launch {
            repo.incomingFamilyNotice.collect { notice ->
                _statusMessage.value = notice
            }
        }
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
        accountEmail: String? = null,
        accountPassword: String? = null,
        createFamilyName: String? = null,
        joinFamilyCode: String? = null,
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
                val notes = mutableListOf<String>()
                if (!accountEmail.isNullOrBlank() && !accountPassword.isNullOrBlank()) {
                    repo.linkOrCreateEmailAccount(accountEmail, accountPassword)
                        .onSuccess { notes += "đã liên kết Email" }
                        .onFailure { err -> notes += "lỗi tài khoản: ${err.message}" }
                }
                when {
                    !createFamilyName.isNullOrBlank() -> {
                        repo.createFamily(createFamilyName)
                            .onSuccess { code -> notes += "đã tạo gia đình (Mã: $code)" }
                            .onFailure { err -> notes += "lỗi tạo gia đình: ${err.message}" }
                    }
                    !joinFamilyCode.isNullOrBlank() -> {
                        repo.joinFamily(joinFamilyCode)
                            .onSuccess { famName -> notes += "đã tham gia '$famName'" }
                            .onFailure { err -> notes += "lỗi tham gia gia đình: ${err.message}" }
                    }
                }
                _statusMessage.value = if (notes.isEmpty()) {
                    "Đã cập nhật mục tiêu Calories & Macro từ Rust Core!"
                } else {
                    "Đã lưu hồ sơ & ${notes.joinToString(", ")}!"
                }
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
            _statusMessage.value = "Đã cập nhật cân nặng ${String.format(Locale.US, "%.1f", weightKg)} kg!"
        }
    }

    fun logQuickWorkout(
        activityType: ActivityType,
        durationMinutes: Int,
        sharedWithMemberUids: List<String> = emptyList(),
    ) {
        val weight = dashboardState.value.profile?.weightKg ?: 65.0
        viewModelScope.launch {
            repo.logQuickActivity(
                dateKey = _selectedDate.value.toString(),
                activityType = activityType,
                durationMinutes = durationMinutes,
                weightKg = weight,
                sharedWithMemberUids = sharedWithMemberUids,
            ).onSuccess { burned ->
                val shareSuffix = if (sharedWithMemberUids.isNotEmpty()) {
                    " • Đã đồng bộ cùng ${sharedWithMemberUids.size} thành viên"
                } else ""
                _statusMessage.value = "Đã ghi nhận vận động: đốt cháy $burned kcal!$shareSuffix"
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
            _statusMessage.value = "Đã xóa bữa ăn & ảnh liên quan."
        }
    }

    // --- Health Connect (Samsung Health / Google Fit) Actions ---

    fun refreshHealthConnectStatus() {
        viewModelScope.launch {
            repo.refreshHealthConnectStatus()
        }
    }

    fun syncHealthConnectNow() {
        viewModelScope.launch {
            repo.syncWithHealthConnect()
                .onSuccess { msg -> _statusMessage.value = msg }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Không thể đồng bộ Health Connect."
                }
        }
    }

    // --- Phase 3: Step Counter, GPS Run & AI Workout Coach Actions ---

    fun recordHardwareSteps(rawCounter: Long) {
        viewModelScope.launch {
            repo.recordHardwareStepCounter(rawCounter)
        }
    }

    fun addManualSteps(deltaSteps: Int) {
        viewModelScope.launch {
            repo.addManualSteps(_selectedDate.value.toString(), deltaSteps)
            _statusMessage.value = "Đã cập nhật +$deltaSteps bước chân!"
        }
    }

    fun finishGpsRun(
        points: List<GpsPoint>,
        elapsedSeconds: Int,
        sharedWithMemberUids: List<String> = emptyList(),
    ) {
        val weight = dashboardState.value.profile?.weightKg ?: 65.0
        viewModelScope.launch {
            repo.finishAndSaveGpsRun(
                rawPoints = points,
                elapsedSeconds = elapsedSeconds,
                weightKg = weight,
                sharedWithMemberUids = sharedWithMemberUids,
            ).onSuccess { completed ->
                _lastCompletedRun.value = completed
                val shareSuffix = if (sharedWithMemberUids.isNotEmpty()) {
                    " • Đã đồng bộ cùng ${sharedWithMemberUids.size} người"
                } else ""
                _statusMessage.value =
                    "Đã lưu buổi chạy ${String.format(Locale.US, "%.2f", completed.session.distanceKm)} km (+${completed.session.caloriesBurned} kcal)!$shareSuffix"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Không đủ dữ liệu GPS để lưu buổi chạy."
            }
        }
    }

    fun dismissCompletedRun() {
        _lastCompletedRun.value = null
    }

    fun deleteRunSession(id: Long) {
        viewModelScope.launch {
            repo.deleteRunSession(id)
            _statusMessage.value = "Đã xóa lịch sử buổi chạy."
        }
    }

    fun generateWorkoutPlan(
        goalLabel: String,
        location: String,
        durationMinutes: Int,
        injuryNotes: String,
    ) {
        _workoutCoachState.value = WorkoutCoachUiState(isLoading = true)
        viewModelScope.launch {
            repo.generateAiWorkoutPlan(
                goalLabel = goalLabel,
                location = location,
                durationMinutes = durationMinutes,
                injuryNotes = injuryNotes,
            ).onSuccess { plan ->
                _workoutCoachState.value = WorkoutCoachUiState(
                    isLoading = false,
                    plan = plan,
                    completedSets = emptyMap(),
                )
            }.onFailure { err ->
                _workoutCoachState.value = WorkoutCoachUiState(
                    isLoading = false,
                    error = err.message ?: "Không tạo được lịch tập bằng AI.",
                )
            }
        }
    }

    fun incrementExerciseSet(exerciseIndex: Int, totalSets: Int) {
        _workoutCoachState.update { current ->
            val prev = current.completedSets[exerciseIndex] ?: 0
            val next = if (prev >= totalSets) 0 else prev + 1
            current.copy(completedSets = current.completedSets + (exerciseIndex to next))
        }
    }

    fun completeAiWorkout(
        actualMinutes: Int,
        sharedWithMemberUids: List<String> = emptyList(),
    ) {
        val plan = _workoutCoachState.value.plan ?: return
        val weight = dashboardState.value.profile?.weightKg ?: 65.0
        viewModelScope.launch {
            repo.logCompletedAiWorkout(plan, actualMinutes, weight, sharedWithMemberUids)
                .onSuccess { burned ->
                    val shareSuffix = if (sharedWithMemberUids.isNotEmpty()) {
                        " • Đồng bộ cùng ${sharedWithMemberUids.size} người"
                    } else ""
                    _statusMessage.value = "Hoàn thành '${plan.title}' • đốt cháy +$burned kcal!$shareSuffix"
                    _workoutCoachState.value = WorkoutCoachUiState()
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Không thể lưu buổi tập."
                }
        }
    }

    fun clearWorkoutPlan() {
        _workoutCoachState.value = WorkoutCoachUiState()
    }

    // --- Phase 4 & 5: Weekly/Monthly Report, Adaptive TDEE & AI Chat ---

    fun setReportPeriodType(type: ReportPeriodType) {
        if (_reportPeriodType.value != type) {
            _reportPeriodType.value = type
            _reportPeriodOffset.value = 0
            _periodAiReportState.value = CoachSuggestionState()
        }
    }

    fun previousReportPeriod() {
        _reportPeriodOffset.update { (it - 1).coerceAtLeast(-5) }
        _periodAiReportState.value = CoachSuggestionState()
    }

    fun nextReportPeriod() {
        _reportPeriodOffset.update { (it + 1).coerceAtMost(0) }
        _periodAiReportState.value = CoachSuggestionState()
    }

    fun resetReportPeriodToCurrent() {
        _reportPeriodOffset.value = 0
        _periodAiReportState.value = CoachSuggestionState()
    }

    fun applyAdaptiveCalories(newTargetKcal: Int) {
        viewModelScope.launch {
            repo.applyAdaptiveTargetCalories(newTargetKcal)
                .onSuccess { updated ->
                    _statusMessage.value = "Đã áp dụng Adaptive Target mới: ${updated.targetCalories} kcal/ngày!"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Không thể cập nhật Target Calories."
                }
        }
    }

    fun requestAiPeriodReport() {
        val summary = progressState.value.report ?: return
        _periodAiReportState.value = CoachSuggestionState(isLoading = true)
        viewModelScope.launch {
            repo.generateAiPeriodReport(summary)
                .onSuccess { text ->
                    _periodAiReportState.value = CoachSuggestionState(text = text)
                }
                .onFailure { err ->
                    _periodAiReportState.value = CoachSuggestionState(
                        error = err.message ?: "Không thể tạo báo cáo AI lúc này.",
                    )
                }
        }
    }

    fun sendCoachChatMessage(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isChatLoading.value) return
        val prevHistory = _chatMessages.value
        _chatMessages.value = prevHistory + CoachChatTurn(isUser = true, message = trimmed)
        _isChatLoading.value = true

        viewModelScope.launch {
            repo.askAiHealthCoach(trimmed, prevHistory)
                .onSuccess { reply ->
                    _chatMessages.update { it + CoachChatTurn(isUser = false, message = reply) }
                }
                .onFailure { err ->
                    _chatMessages.update {
                        it + CoachChatTurn(
                            isUser = false,
                            message = "Không thể kết nối AI Coach lúc này: ${err.message ?: "Lỗi mạng"}",
                        )
                    }
                }
            _isChatLoading.value = false
        }
    }

    fun clearCoachChat() {
        _chatMessages.value = emptyList()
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
                val defaultFamilyUids = if (autoSelectFamilyOnMeal.value) {
                    familyState.value.otherMembers.map { it.uid }.toSet()
                } else {
                    emptySet()
                }
                _scannerState.value = ScannerUiState.Review(
                    previewBytes = rawBytes,
                    mealTitle = analyzed.mealTitle,
                    items = editableItems,
                    coachNote = analyzed.coachNote,
                    validationWarnings = analyzed.validationWarnings,
                    selectedSlot = defaultMealSlotForCurrentTime(),
                    selectedFamilyUids = defaultFamilyUids,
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

    fun toggleScannedFamilyMember(uid: String) {
        val current = _scannerState.value as? ScannerUiState.Review ?: return
        val next = if (uid in current.selectedFamilyUids) {
            current.selectedFamilyUids - uid
        } else {
            current.selectedFamilyUids + uid
        }
        _scannerState.value = current.copy(selectedFamilyUids = next)
    }

    fun toggleAllScannedFamilyMembers() {
        val current = _scannerState.value as? ScannerUiState.Review ?: return
        val allOther = familyState.value.otherMembers.map { it.uid }.toSet()
        val next = if (current.selectedFamilyUids.containsAll(allOther) && allOther.isNotEmpty()) {
            emptySet()
        } else {
            allOther
        }
        _scannerState.value = current.copy(selectedFamilyUids = next)
    }

    fun saveScannedMeal(onSaved: () -> Unit) {
        val current = _scannerState.value as? ScannerUiState.Review ?: return
        if (current.items.isEmpty()) {
            _statusMessage.value = "Không có món nào để lưu."
            return
        }
        val targetFamilyUids = current.selectedFamilyUids.toList()
        viewModelScope.launch {
            repo.saveAnalyzedMeal(
                dateKey = _selectedDate.value.toString(),
                slot = current.selectedSlot,
                title = current.mealTitle,
                items = current.items.map { it.scaledItem },
                coachNote = current.coachNote,
                source = "AI_SCAN",
                itemMultipliers = current.items.map { it.multiplier },
                photoBytes = current.previewBytes,
                sharedWithMemberUids = targetFamilyUids,
            )
            _scannerState.value = ScannerUiState.Idle
            val shareSuffix = if (targetFamilyUids.isNotEmpty()) {
                " & đồng bộ cùng ${targetFamilyUids.size} thành viên!"
            } else {
                "!"
            }
            _statusMessage.value = "Đã lưu '${current.mealTitle}' vào ${current.selectedSlot.label}$shareSuffix"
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

    fun logCatalogFood(
        item: FoodCatalogItem,
        slot: MealSlot,
        servings: Double,
        sharedWithMemberUids: List<String> = emptyList(),
    ) {
        viewModelScope.launch {
            repo.saveCatalogFoodItem(
                dateKey = _selectedDate.value.toString(),
                slot = slot,
                item = item,
                servings = servings,
                source = "CATALOG",
                sharedWithMemberUids = sharedWithMemberUids,
            )
            val shareSuffix = if (sharedWithMemberUids.isNotEmpty()) {
                " • Đồng bộ ${sharedWithMemberUids.size} thành viên"
            } else ""
            _statusMessage.value = "Đã thêm '${item.name}' vào ${slot.label}!$shareSuffix"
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
        sharedWithMemberUids: List<String> = emptyList(),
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
                sharedWithMemberUids = sharedWithMemberUids,
            )
            val shareSuffix = if (sharedWithMemberUids.isNotEmpty()) {
                " • Đồng bộ ${sharedWithMemberUids.size} thành viên"
            } else ""
            _statusMessage.value = "Đã lưu món tự nhập '$name'!$shareSuffix"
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

    fun saveDietaryNotes(notes: String) {
        viewModelScope.launch {
            repo.saveDietaryNotes(notes)
            _statusMessage.value = "Đã lưu sở thích & ghi chú cá nhân cho AI!"
        }
    }

    fun clearAiMemory() {
        viewModelScope.launch {
            repo.clearAiMemory()
            _statusMessage.value = "Đã đặt lại bộ nhớ học thói quen AI."
        }
    }

    fun syncNowToCloud() {
        viewModelScope.launch {
            repo.syncAllLocalToCloud()
                .onSuccess { msg -> _statusMessage.value = msg }
                .onFailure { err -> _statusMessage.value = err.message ?: "Đồng bộ thất bại." }
        }
    }

    fun restoreFromCloud() {
        viewModelScope.launch {
            repo.restoreFromCloud()
                .onSuccess { msg -> _statusMessage.value = msg }
                .onFailure { err -> _statusMessage.value = err.message ?: "Khôi phục thất bại." }
        }
    }

    fun linkEmailAccount(email: String, password: String) {
        viewModelScope.launch {
            repo.linkOrCreateEmailAccount(email, password)
                .onSuccess { msg -> _statusMessage.value = msg }
                .onFailure { err -> _statusMessage.value = err.message ?: "Không liên kết được tài khoản." }
        }
    }

    fun signInEmailAccount(email: String, password: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.signInWithEmailAndRestore(email, password)
                .onSuccess { msg ->
                    _statusMessage.value = msg
                    onSuccess()
                }
                .onFailure { err -> _statusMessage.value = err.message ?: "Đăng nhập thất bại." }
        }
    }

    fun signOutCloud() {
        viewModelScope.launch {
            repo.signOutToGuest()
            _statusMessage.value = "Đã đăng xuất khỏi tài khoản Email (về chế độ Guest)."
        }
    }

    // --- Family Group & Shared Sync Actions ---

    fun createFamily(familyName: String) {
        viewModelScope.launch {
            repo.createFamily(familyName)
                .onSuccess { code ->
                    _statusMessage.value = "Đã tạo nhóm gia đình! Mã mời của nhà mình là: $code"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Không tạo được nhóm gia đình."
                }
        }
    }

    fun joinFamily(inviteCode: String) {
        viewModelScope.launch {
            repo.joinFamily(inviteCode)
                .onSuccess { famName ->
                    _statusMessage.value = "Đã tham gia gia đình '$famName' thành công!"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Không tham gia được gia đình."
                }
        }
    }

    fun leaveFamily() {
        viewModelScope.launch {
            repo.leaveFamily()
                .onSuccess {
                    _statusMessage.value = "Đã rời khỏi nhóm gia đình."
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Không thể rời nhóm lúc này."
                }
        }
    }

    fun syncFamilyNow() {
        viewModelScope.launch {
            repo.syncFamilyNow()
                .onSuccess { msg -> _statusMessage.value = msg }
                .onFailure { err -> _statusMessage.value = err.message ?: "Đồng bộ gia đình thất bại." }
        }
    }

    fun setAutoSelectFamilyOnMeal(enabled: Boolean) {
        viewModelScope.launch {
            repo.saveAutoSelectFamilyOnMeal(enabled)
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
    val steps: Int,
    val stepCalories: Int,
)

private data class ReportNutritionBundle(
    val dailyCalories: List<DailyCaloriesRow>,
    val dailyBurned: List<DailyBurnedRow>,
    val dailyWater: List<DailyWaterRow>,
    val meals: List<MealWithItems>,
)

private data class ReportActivityBundle(
    val weights: List<WeightLogEntity>,
    val steps: List<StepLogEntity>,
    val activities: List<ActivityLogEntity>,
    val runs: List<RunSessionEntity>,
)
