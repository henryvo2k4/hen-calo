package com.hencalo.tracking

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import com.hencalo.core.ActivityType
import com.hencalo.data.local.ActivityLogEntity
import com.hencalo.data.local.MealEntryEntity
import com.hencalo.data.local.MealSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_OR_INSTALL_REQUIRED,
    NOT_SUPPORTED,
}

data class HealthConnectUiState(
    val availability: HealthConnectAvailability = HealthConnectAvailability.NOT_SUPPORTED,
    val grantedPermissions: Set<String> = emptySet(),
    val isSyncing: Boolean = false,
    val lastSyncMs: Long? = null,
    val lastSyncSummary: String? = null,
) {
    val totalRequiredPermissions: Int get() = HealthConnectManager.REQUIRED_PERMISSIONS.size
    val grantedCount: Int get() = grantedPermissions.intersect(HealthConnectManager.REQUIRED_PERMISSIONS).size
    val isConnected: Boolean
        get() = availability == HealthConnectAvailability.AVAILABLE && grantedCount > 0
    val hasAllPermissions: Boolean
        get() = availability == HealthConnectAvailability.AVAILABLE &&
            grantedPermissions.containsAll(HealthConnectManager.REQUIRED_PERMISSIONS)
}

data class ImportedHealthWeight(
    val dateKey: String,
    val weightKg: Double,
    val timestampMs: Long,
)

data class ImportedHealthExercise(
    val dateKey: String,
    val activityType: ActivityType,
    val title: String,
    val durationMinutes: Int,
    val caloriesBurned: Int,
    val timestampMs: Long,
)

data class HealthConnectPullPayload(
    val dailySteps: Map<String, Int>,
    val weights: List<ImportedHealthWeight>,
    val exercises: List<ImportedHealthExercise>,
)

/**
 * 2-way Health Connect bridge (automatically exchanges Steps, Weight, Nutrition,
 * Hydration & Workouts with Samsung Health, Google Fit, and wearables).
 */
class HealthConnectManager(private val context: Context) {

    private val _state = MutableStateFlow(HealthConnectUiState())
    val state: StateFlow<HealthConnectUiState> = _state.asStateFlow()

    private fun getClientOrNull(): HealthConnectClient? {
        val status = HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE)
        return if (status == HealthConnectClient.SDK_AVAILABLE) {
            runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
        } else {
            null
        }
    }

    suspend fun refreshStatus() {
        val sdkStatus = runCatching {
            HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE)
        }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)

        val availability = when (sdkStatus) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectAvailability.UPDATE_OR_INSTALL_REQUIRED
            else -> HealthConnectAvailability.NOT_SUPPORTED
        }

        val granted = if (availability == HealthConnectAvailability.AVAILABLE) {
            runCatching {
                getClientOrNull()?.permissionController?.getGrantedPermissions().orEmpty()
            }.getOrDefault(emptySet())
        } else {
            emptySet()
        }

        _state.value = _state.value.copy(
            availability = availability,
            grantedPermissions = granted,
        )
    }

    fun setSyncing(syncing: Boolean) {
        _state.value = _state.value.copy(isSyncing = syncing)
    }

    fun markSynced(summary: String) {
        _state.value = _state.value.copy(
            lastSyncMs = System.currentTimeMillis(),
            lastSyncSummary = summary,
        )
    }

    suspend fun pullRecentData(days: Int = 7): Result<HealthConnectPullPayload> = runCatching {
        refreshStatus()
        val client = getClientOrNull()
            ?: throw IllegalStateException("Health Connect chưa khả dụng trên thiết bị này.")
        val granted = _state.value.grantedPermissions
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        // 1. Daily Steps (aggregated across Samsung Health / watch / phone without double-counting)
        val dailySteps = mutableMapOf<String, Int>()
        if (granted.contains(HealthPermission.getReadPermission(StepsRecord::class))) {
            runCatching {
                val startLdt = today.minusDays((days - 1).toLong()).atStartOfDay()
                val endLdt = LocalDateTime.now(zone).plusMinutes(1)
                val buckets = client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(startLdt, endLdt),
                        timeRangeSlicer = Period.ofDays(1),
                    )
                )
                buckets.forEach { bucket ->
                    val count = bucket.result[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0
                    if (count > 0) {
                        val dateKey = bucket.startTime.toLocalDate().toString()
                        dailySteps[dateKey] = count
                    }
                }
            }.onFailure { Log.w(TAG, "Read steps failed: ${it.message}") }
        }

        // 2. Weight Records (last 30 days, excluding HenCalo's own writes)
        val importedWeights = mutableListOf<ImportedHealthWeight>()
        if (granted.contains(HealthPermission.getReadPermission(WeightRecord::class))) {
            runCatching {
                val now = Instant.now()
                val start = now.minus(30, ChronoUnit.DAYS)
                val response = client.readRecords(
                    ReadRecordsRequest(
                        recordType = WeightRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(start, now),
                    )
                )
                response.records.forEach { rec ->
                    if (rec.metadata.dataOrigin.packageName != context.packageName) {
                        val kg = rec.weight.inKilograms
                        if (kg in 25.0..300.0) {
                            val dateKey = rec.time.atZone(zone).toLocalDate().toString()
                            importedWeights.add(
                                ImportedHealthWeight(
                                    dateKey = dateKey,
                                    weightKg = (kg * 10.0).roundToInt() / 10.0,
                                    timestampMs = rec.time.toEpochMilli(),
                                )
                            )
                        }
                    }
                }
            }.onFailure { Log.w(TAG, "Read weight failed: ${it.message}") }
        }

        // 3. Exercise Sessions (last N days, excluding HenCalo's own writes)
        val importedExercises = mutableListOf<ImportedHealthExercise>()
        if (granted.contains(HealthPermission.getReadPermission(ExerciseSessionRecord::class))) {
            runCatching {
                val now = Instant.now()
                val start = now.minus(days.toLong(), ChronoUnit.DAYS)
                val response = client.readRecords(
                    ReadRecordsRequest(
                        recordType = ExerciseSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(start, now),
                    )
                )
                val canReadActiveCal = granted.contains(
                    HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
                )
                val canReadTotalCal = granted.contains(
                    HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
                )

                for (session in response.records) {
                    if (session.metadata.dataOrigin.packageName == context.packageName) continue
                    val durationMins = ChronoUnit.MINUTES.between(session.startTime, session.endTime)
                        .toInt().coerceIn(1, 360)
                    var burnedKcal = 0
                    if (canReadActiveCal || canReadTotalCal) {
                        val metrics = buildSet {
                            if (canReadActiveCal) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                            if (canReadTotalCal) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
                        }
                        runCatching {
                            val agg = client.aggregate(
                                AggregateRequest(
                                    metrics = metrics,
                                    timeRangeFilter = TimeRangeFilter.between(session.startTime, session.endTime),
                                )
                            )
                            val activeKcal = agg[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
                            val totalKcal = agg[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories
                            burnedKcal = (activeKcal ?: totalKcal ?: 0.0).roundToInt().coerceAtLeast(0)
                        }
                    }
                    val mappedType = mapExerciseTypeToHenCalo(session.exerciseType)
                    val dateKey = session.startTime.atZone(zone).toLocalDate().toString()
                    val title = session.title?.takeIf { it.isNotBlank() }
                        ?: "Health Connect • ${mappedType.name}"
                    importedExercises.add(
                        ImportedHealthExercise(
                            dateKey = dateKey,
                            activityType = mappedType,
                            title = "$title (${durationMins}p)",
                            durationMinutes = durationMins,
                            caloriesBurned = burnedKcal,
                            timestampMs = session.startTime.toEpochMilli(),
                        )
                    )
                }
            }.onFailure { Log.w(TAG, "Read exercises failed: ${it.message}") }
        }

        HealthConnectPullPayload(
            dailySteps = dailySteps,
            weights = importedWeights,
            exercises = importedExercises,
        )
    }

    suspend fun writeMealNutrition(meal: MealEntryEntity) {
        val client = getClientOrNull() ?: return
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        if (!granted.contains(HealthPermission.getWritePermission(NutritionRecord::class))) return

        runCatching {
            val end = Instant.ofEpochMilli(meal.createdAtMs)
            val start = end.minus(15, ChronoUnit.MINUTES)
            val offset = ZoneOffset.systemDefault().rules.getOffset(end)
            val mealType = when (runCatching { MealSlot.valueOf(meal.mealSlot) }.getOrNull()) {
                MealSlot.BREAKFAST -> MealType.MEAL_TYPE_BREAKFAST
                MealSlot.LUNCH -> MealType.MEAL_TYPE_LUNCH
                MealSlot.DINNER -> MealType.MEAL_TYPE_DINNER
                MealSlot.SNACK -> MealType.MEAL_TYPE_SNACK
                null -> MealType.MEAL_TYPE_UNKNOWN
            }
            val record = NutritionRecord(
                startTime = start,
                startZoneOffset = offset,
                endTime = end,
                endZoneOffset = offset,
                metadata = Metadata.manualEntry(),
                name = meal.title,
                mealType = mealType,
                energy = Energy.kilocalories(meal.totalCalories.toDouble().coerceAtLeast(0.0)),
                protein = Mass.grams(meal.proteinG.coerceAtLeast(0.0)),
                totalCarbohydrate = Mass.grams(meal.carbsG.coerceAtLeast(0.0)),
                totalFat = Mass.grams(meal.fatG.coerceAtLeast(0.0)),
                dietaryFiber = Mass.grams(meal.fiberG.coerceAtLeast(0.0)),
            )
            client.insertRecords(listOf(record))
        }.onFailure { Log.w(TAG, "writeMealNutrition failed: ${it.message}") }
    }

    suspend fun writeHydration(amountMl: Int) {
        if (amountMl <= 0) return
        val client = getClientOrNull() ?: return
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        if (!granted.contains(HealthPermission.getWritePermission(HydrationRecord::class))) return

        runCatching {
            val end = Instant.now()
            val start = end.minus(1, ChronoUnit.MINUTES)
            val offset = ZoneOffset.systemDefault().rules.getOffset(end)
            val record = HydrationRecord(
                startTime = start,
                startZoneOffset = offset,
                endTime = end,
                endZoneOffset = offset,
                volume = Volume.milliliters(amountMl.toDouble()),
                metadata = Metadata.manualEntry(),
            )
            client.insertRecords(listOf(record))
        }.onFailure { Log.w(TAG, "writeHydration failed: ${it.message}") }
    }

    suspend fun writeWeight(weightKg: Double) {
        if (weightKg !in 25.0..300.0) return
        val client = getClientOrNull() ?: return
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        if (!granted.contains(HealthPermission.getWritePermission(WeightRecord::class))) return

        runCatching {
            val now = Instant.now()
            val offset = ZoneOffset.systemDefault().rules.getOffset(now)
            val record = WeightRecord(
                time = now,
                zoneOffset = offset,
                weight = Mass.kilograms(weightKg),
                metadata = Metadata.manualEntry(),
            )
            client.insertRecords(listOf(record))
        }.onFailure { Log.w(TAG, "writeWeight failed: ${it.message}") }
    }

    suspend fun writeWorkout(activity: ActivityLogEntity) {
        val client = getClientOrNull() ?: return
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        val canWriteExercise = granted.contains(HealthPermission.getWritePermission(ExerciseSessionRecord::class))
        val canWriteCal = granted.contains(HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class))
        if (!canWriteExercise && !canWriteCal) return

        runCatching {
            val end = Instant.ofEpochMilli(activity.createdAtMs)
            val start = end.minus(activity.durationMinutes.coerceAtLeast(1).toLong(), ChronoUnit.MINUTES)
            val offset = ZoneOffset.systemDefault().rules.getOffset(end)
            val records = buildList {
                if (canWriteExercise) {
                    val actType = runCatching { ActivityType.valueOf(activity.activityType) }
                        .getOrDefault(ActivityType.WEIGHT_TRAINING)
                    add(
                        ExerciseSessionRecord(
                            startTime = start,
                            startZoneOffset = offset,
                            endTime = end,
                            endZoneOffset = offset,
                            metadata = Metadata.manualEntry(),
                            exerciseType = mapHenCaloTypeToExercise(actType),
                            title = activity.title,
                        )
                    )
                }
                if (canWriteCal && activity.caloriesBurned > 0) {
                    add(
                        ActiveCaloriesBurnedRecord(
                            startTime = start,
                            startZoneOffset = offset,
                            endTime = end,
                            endZoneOffset = offset,
                            energy = Energy.kilocalories(activity.caloriesBurned.toDouble()),
                            metadata = Metadata.manualEntry(),
                        )
                    )
                }
            }
            if (records.isNotEmpty()) {
                client.insertRecords(records)
            }
        }.onFailure { Log.w(TAG, "writeWorkout failed: ${it.message}") }
    }

    fun buildOpenHealthConnectIntent(): Intent {
        val hcIntent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        return if (hcIntent.resolveActivity(context.packageManager) != null) {
            hcIntent
        } else {
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$PROVIDER_PACKAGE"),
            )
        }
    }

    private fun mapHenCaloTypeToExercise(type: ActivityType): Int = when (type) {
        ActivityType.RUNNING -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        ActivityType.WALKING -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        ActivityType.CYCLING -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
        ActivityType.WEIGHT_TRAINING -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
        ActivityType.HIIT -> ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
        ActivityType.JUMP_ROPE -> ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS
        ActivityType.SWIMMING -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
        ActivityType.BADMINTON -> ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON
        ActivityType.YOGA -> ExerciseSessionRecord.EXERCISE_TYPE_YOGA
    }

    private fun mapExerciseTypeToHenCalo(exerciseType: Int): ActivityType = when (exerciseType) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> ActivityType.RUNNING
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> ActivityType.WALKING
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> ActivityType.CYCLING
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> ActivityType.WEIGHT_TRAINING
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP -> ActivityType.HIIT
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> ActivityType.SWIMMING
        ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON -> ActivityType.BADMINTON
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA,
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING,
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> ActivityType.YOGA
        else -> ActivityType.WEIGHT_TRAINING
    }

    companion object {
        private const val TAG = "HealthConnectManager"
        const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"

        val REQUIRED_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getWritePermission(StepsRecord::class),
            HealthPermission.getReadPermission(WeightRecord::class),
            HealthPermission.getWritePermission(WeightRecord::class),
            HealthPermission.getReadPermission(NutritionRecord::class),
            HealthPermission.getWritePermission(NutritionRecord::class),
            HealthPermission.getReadPermission(HydrationRecord::class),
            HealthPermission.getWritePermission(HydrationRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getWritePermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        )
    }
}
