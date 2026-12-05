package com.hencalo.ui.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hencalo.core.ActivityType
import com.hencalo.data.local.ActivityLogEntity
import com.hencalo.data.local.MealEntryEntity
import com.hencalo.data.local.MealPhotoStorage
import com.hencalo.data.local.MealSlot
import com.hencalo.data.local.MealWithItems
import com.hencalo.data.repository.toBiometrics
import com.hencalo.data.repository.toDisplayLabel
import com.hencalo.ui.CoachSuggestionState
import com.hencalo.ui.DashboardUiState
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCalorieRing
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.NeuMacroBar
import com.hencalo.data.remote.FamilyMember
import com.hencalo.ui.family.FamilyMemberSyncPicker
import com.hencalo.ui.theme.NeuTextField
import com.hencalo.ui.theme.neuInset
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    coachState: CoachSuggestionState,
    familyOtherMembers: List<FamilyMember>,
    hasStepSensor: Boolean,
    hasActivityPermission: Boolean,
    onRequestActivityPermission: () -> Unit,
    onAddManualSteps: (Int) -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onResetToday: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenFoodSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddWater: (Int) -> Unit,
    onUndoWater: () -> Unit,
    onLogWeight: (Double) -> Unit,
    onLogQuickWorkout: (ActivityType, Int, List<String>) -> Unit,
    onDeleteMeal: (Long) -> Unit,
    onDeleteActivity: (Long) -> Unit,
    onRequestAiSuggestion: () -> Unit,
) {
    val profile = state.profile ?: return
    var showWeightDialog by remember { mutableStateOf(false) }
    var showWorkoutDialog by remember { mutableStateOf(false) }
    var previewPhotoMeal by remember { mutableStateOf<MealEntryEntity?>(null) }

    val dateLabel = remember(state.selectedDate) {
        val today = LocalDate.now()
        when (state.selectedDate) {
            today -> "Hôm nay"
            today.minusDays(1) -> "Hôm qua"
            else -> state.selectedDate.format(DateTimeFormatter.ofPattern("dd/MM", Locale.getDefault()))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Clean Top Header + Date Switcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chào ${profile.name}",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = profile.toBiometrics().goal.toDisplayLabel(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = NeuColors.TextSecondary,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NeuIconButton(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = "Ngày trước",
                        size = 36.dp,
                        onClick = onPreviousDay,
                    )
                    Box(
                        modifier = Modifier
                            .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onResetToday)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = NeuColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    NeuIconButton(
                        icon = Icons.Rounded.ChevronRight,
                        contentDescription = "Ngày sau",
                        size = 36.dp,
                        tint = if (state.selectedDate.isBefore(LocalDate.now())) NeuColors.TextPrimary else NeuColors.TextMuted,
                        onClick = onNextDay,
                    )
                    NeuIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Cài đặt",
                        size = 36.dp,
                        tint = NeuColors.TextSecondary,
                        onClick = onOpenSettings,
                    )
                }
            }
        }

        // 2. Hero Nutrition Overview Card (Calorie Ring + Clean Metrics + 3-Col Horizontal Macros)
        item {
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NeuCalorieRing(
                            consumedKcal = state.consumedCalories,
                            targetKcal = profile.targetCalories,
                            burnedKcal = state.burnedCalories,
                            ringSize = 152.dp,
                        )

                        Spacer(Modifier.width(18.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SummaryMetricRow(
                                label = "Mục tiêu",
                                value = "${profile.targetCalories} kcal",
                                valueColor = NeuColors.TextPrimary,
                            )
                            HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                            SummaryMetricRow(
                                label = "Đã nạp",
                                value = "${state.consumedCalories} kcal",
                                valueColor = NeuColors.EmeraldDark,
                            )
                            HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                            SummaryMetricRow(
                                label = "Burned",
                                value = "+${state.burnedCalories} kcal",
                                valueColor = if (state.burnedCalories > 0) NeuColors.Warning else NeuColors.TextSecondary,
                            )
                        }
                    }

                    HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

                    // 3-Column Macro Grid (Yazio / MacroFactor compact layout)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        NeuMacroBar(
                            label = "Protein",
                            currentGrams = state.consumedProtein,
                            targetGrams = profile.proteinGrams,
                            accentColor = NeuColors.Protein,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                        NeuMacroBar(
                            label = "Carbs",
                            currentGrams = state.consumedCarbs,
                            targetGrams = profile.carbsGrams,
                            accentColor = NeuColors.Carbs,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                        NeuMacroBar(
                            label = "Fat",
                            currentGrams = state.consumedFat,
                            targetGrams = profile.fatGrams,
                            accentColor = NeuColors.Fat,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 3. Primary Quick Actions (Scan + Food Search)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NeuButton(
                    text = "AI Scan bữa ăn",
                    icon = Icons.Rounded.CameraAlt,
                    accent = true,
                    onClick = onOpenScanner,
                    modifier = Modifier.weight(1.2f),
                )
                NeuButton(
                    text = "Tìm món",
                    icon = Icons.Rounded.Search,
                    onClick = onOpenFoodSearch,
                    modifier = Modifier.weight(0.9f),
                )
            }
        }

        // 4. Unified Daily Trackers Strip (Water + Weight + Workout — clean monochrome surface)
        item {
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Water Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                tint = NeuColors.Water,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Nước uống", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${state.waterMl} / ${profile.waterMl} ml",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = NeuColors.TextSecondary,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NeuChip(
                                label = "+250ml",
                                selected = false,
                                accentColor = NeuColors.Water,
                                onClick = { onAddWater(250) },
                            )
                            NeuIconButton(
                                icon = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Hoàn tác nước",
                                size = 34.dp,
                                tint = NeuColors.TextSecondary,
                                onClick = onUndoWater,
                            )
                        }
                    }

                    HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

                    // Hardware Step Counter Row (Low-power Sensor.TYPE_STEP_COUNTER + Rust calories)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                                contentDescription = null,
                                tint = NeuColors.EmeraldDark,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Bước chân hôm nay", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${state.stepsToday} bước  •  ~${state.stepCaloriesToday} kcal",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = NeuColors.TextSecondary,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }

                        if (hasStepSensor && !hasActivityPermission) {
                            NeuChip(
                                label = "Bật đếm bước",
                                selected = false,
                                accentColor = NeuColors.EmeraldDark,
                                onClick = onRequestActivityPermission,
                            )
                        } else {
                            NeuChip(
                                label = "+1000",
                                selected = false,
                                accentColor = NeuColors.EmeraldDark,
                                onClick = { onAddManualSteps(1000) },
                            )
                        }
                    }

                    HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

                    // Weight & Workout 2-Column Compact Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TrackerInlineTile(
                            icon = Icons.Rounded.MonitorWeight,
                            iconTint = NeuColors.TextSecondary,
                            label = "Cân nặng",
                            value = "${String.format(Locale.getDefault(), "%.1f", profile.weightKg)} kg",
                            onClick = { showWeightDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                        TrackerInlineTile(
                            icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                            iconTint = NeuColors.EmeraldDark,
                            label = "Workout",
                            value = if (state.burnedCalories > 0) "+${state.burnedCalories} kcal" else "+ Ghi vận động",
                            onClick = { showWorkoutDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 5. Compact AI Nutrition Coach Card (Clean neutral surface, expands cleanly on result)
        item {
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = NeuColors.EmeraldDark,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("AI Nutrition Coach", style = MaterialTheme.typography.titleSmall)
                        }
                        NeuChip(
                            label = if (coachState.isLoading) "Đang gợi ý..." else "Gợi ý bữa tiếp",
                            selected = coachState.isLoading,
                            onClick = { if (!coachState.isLoading) onRequestAiSuggestion() },
                        )
                    }

                    when {
                        coachState.isLoading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = NeuColors.Emerald,
                                )
                                Text(
                                    "Gemini đang tính món phù hợp với Macro còn thiếu...",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        coachState.error != null -> {
                            Text(
                                text = coachState.error,
                                style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Danger),
                            )
                        }
                        coachState.text != null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = coachState.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = NeuColors.TextPrimary),
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = "Gợi ý nhanh món Việt khớp với ${state.remainingCalories.coerceAtLeast(0)} kcal còn lại hôm nay.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        // 6. Daily Meals Diary (Astryx Rule: single clean card with hairline-separated rows)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Nhật ký bữa ăn", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${state.meals.size} bữa • ${state.consumedCalories} kcal",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        item {
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                if (state.meals.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Chưa ghi bữa ăn nào", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Chụp ảnh bằng AI Scan hoặc chọn nhanh món Việt trong Food DB.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.meals.forEachIndexed { index, mealWithItems ->
                            MealDiaryRow(
                                mealWithItems = mealWithItems,
                                onDelete = { onDeleteMeal(mealWithItems.meal.id) },
                                onClickPhoto = { previewPhotoMeal = mealWithItems.meal },
                            )
                            if (index < state.meals.lastIndex) {
                                HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                            }
                        }
                    }
                }
            }
        }

        // 7. Daily Logged Activities (Single clean card with dividers when non-empty)
        if (state.activities.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Vận động hôm nay", style = MaterialTheme.typography.titleMedium)
                    Text("+${state.burnedCalories} kcal", style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.activities.forEachIndexed { index, activity ->
                            ActivityDiaryRow(
                                activity = activity,
                                onDelete = { onDeleteActivity(activity.id) },
                            )
                            if (index < state.activities.lastIndex) {
                                HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWeightDialog) {
        WeightCheckInDialog(
            currentWeight = profile.weightKg,
            onDismiss = { showWeightDialog = false },
            onConfirm = { newWeight ->
                onLogWeight(newWeight)
                showWeightDialog = false
            },
        )
    }

    if (showWorkoutDialog) {
        QuickWorkoutDialog(
            familyOtherMembers = familyOtherMembers,
            onDismiss = { showWorkoutDialog = false },
            onConfirm = { type, minutes, selectedUids ->
                onLogQuickWorkout(type, minutes, selectedUids)
                showWorkoutDialog = false
            },
        )
    }

    previewPhotoMeal?.let { meal ->
        MealPhotoPreviewDialog(
            meal = meal,
            onDismiss = { previewPhotoMeal = null },
        )
    }
}

@Composable
private fun SummaryMetricRow(
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextSecondary),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                color = valueColor,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
private fun TrackerInlineTile(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .neuInset(cornerRadius = 14.dp, depth = 2.dp, blurRadius = 5.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = NeuColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MealDiaryRow(
    mealWithItems: MealWithItems,
    onDelete: () -> Unit,
    onClickPhoto: () -> Unit,
) {
    val meal = mealWithItems.meal
    val slotLabel = runCatching { MealSlot.valueOf(meal.mealSlot).label }.getOrDefault(meal.mealSlot)
    val thumbBitmap = remember(meal.photoPath) {
        MealPhotoStorage.decodeSampledBitmap(meal.photoPath, maxDimPx = 220)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap.asImageBitmap(),
                    contentDescription = meal.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClickPhoto),
                )
                Spacer(Modifier.width(10.dp))
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = slotLabel,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = NeuColors.EmeraldDark,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    if (meal.source == "AI_SCAN") {
                        Text(
                            text = "• AI Scan",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = NeuColors.TextMuted,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                    if (!meal.sharedByName.isNullOrBlank()) {
                        Text(
                            text = "• Từ ${meal.sharedByName}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = NeuColors.EmeraldDark,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
                Text(
                    text = meal.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "P ${meal.proteinG.toInt()}g  •  C ${meal.carbsG.toInt()}g  •  F ${meal.fatG.toInt()}g",
                    style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextSecondary),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${meal.totalCalories} kcal",
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = NeuColors.TextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                NeuIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "Xóa bữa ăn",
                    size = 32.dp,
                    tint = NeuColors.TextMuted,
                    onClick = onDelete,
                )
            }
        }

        if (mealWithItems.items.size > 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuInset(cornerRadius = 10.dp, depth = 2.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                mealWithItems.items.forEach { sub ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "• ${sub.name} (${sub.grams}g)",
                            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextPrimary),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${sub.calories} kcal",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MealPhotoPreviewDialog(
    meal: MealEntryEntity,
    onDismiss: () -> Unit,
) {
    val fullBitmap = remember(meal.photoPath) {
        MealPhotoStorage.decodeSampledBitmap(meal.photoPath, maxDimPx = 1024)
    }
    val slotLabel = runCatching { MealSlot.valueOf(meal.mealSlot).label }.getOrDefault(meal.mealSlot)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = NeuColors.Surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(meal.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "$slotLabel • ${meal.dateKey} • ${meal.totalCalories} kcal",
                    style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.EmeraldDark),
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (fullBitmap != null) {
                    Image(
                        bitmap = fullBitmap.asImageBitmap(),
                        contentDescription = meal.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 300.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                }
                Text(
                    text = "Protein ${meal.proteinG.toInt()}g  •  Carbs ${meal.carbsG.toInt()}g  •  Fat ${meal.fatG.toInt()}g",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = NeuColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                if (!meal.coachNote.isNullOrBlank()) {
                    Text(
                        text = meal.coachNote,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            NeuButton(text = "Đóng", accent = true, onClick = onDismiss)
        },
    )
}

@Composable
private fun ActivityDiaryRow(activity: ActivityLogEntity, onDelete: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = NeuColors.Warning,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(activity.title, style = MaterialTheme.typography.titleSmall)
                val sharedSuffix = if (!activity.sharedByName.isNullOrBlank()) {
                    " • Từ ${activity.sharedByName}"
                } else ""
                Text(
                    "Đốt cháy ${activity.caloriesBurned} kcal$sharedSuffix",
                    style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextSecondary),
                )
            }
        }
        NeuIconButton(
            icon = Icons.Rounded.DeleteOutline,
            contentDescription = "Xóa vận động",
            size = 32.dp,
            tint = NeuColors.TextMuted,
            onClick = onDelete,
        )
    }
}

@Composable
private fun WeightCheckInDialog(
    currentWeight: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    var text by remember { mutableStateOf(String.format(Locale.US, "%.1f", currentWeight)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = NeuColors.Surface,
        title = { Text("Cập nhật cân nặng", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Cân nặng mới sẽ được lưu vào lịch sử và tự động cập nhật lại Target Calories.",
                    style = MaterialTheme.typography.bodySmall,
                )
                NeuTextField(
                    value = text,
                    onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                    placeholder = "Cân nặng hiện tại",
                    suffix = "kg",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            NeuButton(
                text = "Lưu",
                accent = true,
                onClick = {
                    val v = text.toDoubleOrNull()
                    if (v != null && v in 25.0..300.0) onConfirm(v)
                },
            )
        },
        dismissButton = {
            NeuButton(text = "Hủy", onClick = onDismiss)
        },
    )
}

@Composable
private fun QuickWorkoutDialog(
    familyOtherMembers: List<FamilyMember>,
    onDismiss: () -> Unit,
    onConfirm: (ActivityType, Int, List<String>) -> Unit,
) {
    var selectedType by remember { mutableStateOf(ActivityType.RUNNING) }
    var durationText by remember { mutableStateOf("30") }
    var selectedFamilyUids by remember { mutableStateOf<Set<String>>(emptySet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = NeuColors.Surface,
        title = { Text("Ghi nhận vận động (MET)", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Chọn bộ môn:", style = MaterialTheme.typography.bodySmall)
                val quickTypes = listOf(
                    ActivityType.RUNNING,
                    ActivityType.WALKING,
                    ActivityType.WEIGHT_TRAINING,
                    ActivityType.HIIT,
                    ActivityType.CYCLING,
                    ActivityType.JUMP_ROPE,
                )
                quickTypes.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { t ->
                            NeuChip(
                                label = t.toDisplayLabel().substringBefore(" ("),
                                selected = selectedType == t,
                                accentColor = NeuColors.EmeraldDark,
                                onClick = { selectedType = t },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                NeuTextField(
                    value = durationText,
                    onValueChange = { durationText = it.filter { c -> c.isDigit() }.take(3) },
                    placeholder = "Thời gian tập",
                    suffix = "phút",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FamilyMemberSyncPicker(
                    otherMembers = familyOtherMembers,
                    selectedUids = selectedFamilyUids,
                    title = "Tập cùng gia đình",
                    compact = true,
                    onToggleMember = { uid ->
                        selectedFamilyUids = if (uid in selectedFamilyUids) {
                            selectedFamilyUids - uid
                        } else {
                            selectedFamilyUids + uid
                        }
                    },
                    onToggleAll = {
                        val all = familyOtherMembers.map { it.uid }.toSet()
                        selectedFamilyUids = if (selectedFamilyUids.containsAll(all)) emptySet() else all
                    },
                )
            }
        },
        confirmButton = {
            NeuButton(
                text = if (selectedFamilyUids.isNotEmpty()) "Lưu & Sync" else "Tính & Lưu",
                icon = Icons.Rounded.Add,
                accent = true,
                onClick = {
                    val mins = durationText.toIntOrNull()?.coerceIn(1, 360) ?: 30
                    onConfirm(selectedType, mins, selectedFamilyUids.toList())
                },
            )
        },
        dismissButton = {
            NeuButton(text = "Hủy", onClick = onDismiss)
        },
    )
}
