package com.hencalo.ui.dashboard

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hencalo.core.ActivityType
import com.hencalo.data.local.ActivityLogEntity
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
import com.hencalo.ui.theme.NeuTextField
import com.hencalo.ui.theme.neuInset
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    coachState: CoachSuggestionState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onResetToday: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenFoodSearch: () -> Unit,
    onAddWater: (Int) -> Unit,
    onUndoWater: () -> Unit,
    onLogWeight: (Double) -> Unit,
    onLogQuickWorkout: (ActivityType, Int) -> Unit,
    onDeleteMeal: (Long) -> Unit,
    onDeleteActivity: (Long) -> Unit,
    onRequestAiSuggestion: () -> Unit,
) {
    val profile = state.profile ?: return
    var showWeightDialog by remember { mutableStateOf(false) }
    var showWorkoutDialog by remember { mutableStateOf(false) }

    val dateLabel = remember(state.selectedDate) {
        val today = LocalDate.now()
        when (state.selectedDate) {
            today -> "Hôm nay"
            today.minusDays(1) -> "Hôm qua"
            else -> state.selectedDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault()))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header + Date Switcher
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
                    )
                    Text(
                        text = profile.toBiometrics().goal.toDisplayLabel(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = NeuColors.EmeraldDark,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NeuIconButton(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = "Ngày trước",
                        size = 38.dp,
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
                        size = 38.dp,
                        tint = if (state.selectedDate.isBefore(LocalDate.now())) NeuColors.TextPrimary else NeuColors.TextMuted,
                        onClick = onNextDay,
                    )
                }
            }
        }

        // Hero Calorie Ring & Macro Progress Card
        item {
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NeuCalorieRing(
                            consumedKcal = state.consumedCalories,
                            targetKcal = profile.targetCalories,
                            burnedKcal = state.burnedCalories,
                            ringSize = 168.dp,
                        )

                        Spacer(Modifier.width(16.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StatPill("Target", "${profile.targetCalories} kcal", NeuColors.TextPrimary)
                            StatPill("Đã nạp", "${state.consumedCalories} kcal", NeuColors.EmeraldDark)
                            StatPill("Burned", "+${state.burnedCalories} kcal", NeuColors.Warning)
                        }
                    }

                    // 3 Macro Bars
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        NeuMacroBar(
                            label = "Protein",
                            currentGrams = state.consumedProtein,
                            targetGrams = profile.proteinGrams,
                            accentColor = NeuColors.Protein,
                        )
                        NeuMacroBar(
                            label = "Carbs",
                            currentGrams = state.consumedCarbs,
                            targetGrams = profile.carbsGrams,
                            accentColor = NeuColors.Carbs,
                        )
                        NeuMacroBar(
                            label = "Fat",
                            currentGrams = state.consumedFat,
                            targetGrams = profile.fatGrams,
                            accentColor = NeuColors.Fat,
                        )
                    }
                }
            }
        }

        // Quick Action Buttons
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
                    modifier = Modifier.weight(1.25f),
                )
                NeuButton(
                    text = "Tìm món",
                    icon = Icons.Rounded.Search,
                    onClick = onOpenFoodSearch,
                    modifier = Modifier.weight(0.9f),
                )
            }
        }

        // Water & Quick Log Row (Hydration + Weight + Workout)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hydration Card
                NeuCard(
                    modifier = Modifier.weight(1.2f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.WaterDrop,
                                    contentDescription = null,
                                    tint = NeuColors.Water,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Water", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = "${state.waterMl}/${profile.waterMl}ml",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = NeuColors.Water,
                                ),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NeuChip(
                                label = "+250ml",
                                selected = false,
                                accentColor = NeuColors.Water,
                                onClick = { onAddWater(250) },
                                modifier = Modifier.weight(1f),
                            )
                            NeuIconButton(
                                icon = Icons.Rounded.Undo,
                                contentDescription = "Hoàn tác nước",
                                size = 34.dp,
                                tint = NeuColors.TextSecondary,
                                onClick = onUndoWater,
                            )
                        }
                    }
                }

                // Weight & Workout mini column
                Column(
                    modifier = Modifier.weight(0.95f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NeuCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(12.dp),
                        onClick = { showWeightDialog = true },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.MonitorWeight,
                                contentDescription = null,
                                tint = NeuColors.Fat,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Cân nặng", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "${String.format("%.1f", profile.weightKg)} kg",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }

                    NeuCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(12.dp),
                        onClick = { showWorkoutDialog = true },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsRun,
                                contentDescription = null,
                                tint = NeuColors.Warning,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Workout", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "+ Log MET",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = NeuColors.Warning,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // AI Macro Coach Quick Suggestion Card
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
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("AI Nutrition Coach", style = MaterialTheme.typography.titleSmall)
                        }
                        NeuChip(
                            label = if (coachState.isLoading) "Đang nghĩ..." else "Gợi ý bữa tiếp",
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
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = NeuColors.Emerald,
                                )
                                Text(
                                    "Gemini đang tính món ăn khớp với Macro còn thiếu...",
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
                                    .neuInset(cornerRadius = 14.dp, depth = 2.dp)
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
                                text = "Bấm \"Gợi ý bữa tiếp\" để Gemini gợi ý món Việt khớp với ${state.remainingCalories.coerceAtLeast(0)} kcal & Protein còn thiếu hôm nay.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        // Daily Meal Log Section Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Nhật ký bữa ăn (Meals Log)", style = MaterialTheme.typography.titleMedium)
                Text("${state.meals.size} bữa", style = MaterialTheme.typography.bodySmall)
            }
        }

        if (state.meals.isEmpty()) {
            item {
                NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Chưa có bữa ăn nào hôm nay", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Chụp ảnh bữa ăn bằng AI Scanner hoặc tìm nhanh trong kho món Việt Offline nhé!",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        } else {
            items(state.meals, key = { it.meal.id }) { mealWithItems ->
                MealLogCard(
                    mealWithItems = mealWithItems,
                    onDelete = { onDeleteMeal(mealWithItems.meal.id) },
                )
            }
        }

        // Daily Logged Activities (if any)
        if (state.activities.isNotEmpty()) {
            item {
                Text("Vận động hôm nay (Workouts)", style = MaterialTheme.typography.titleMedium)
            }
            items(state.activities, key = { it.id }) { activity ->
                ActivityLogCard(activity = activity, onDelete = { onDeleteActivity(activity.id) })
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
            onDismiss = { showWorkoutDialog = false },
            onConfirm = { type, minutes ->
                onLogQuickWorkout(type, minutes)
                showWorkoutDialog = false
            },
        )
    }
}

@Composable
private fun StatPill(label: String, value: String, valueColor: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .neuInset(cornerRadius = 14.dp, depth = 2.dp, blurRadius = 5.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall)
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
private fun MealLogCard(
    mealWithItems: MealWithItems,
    onDelete: () -> Unit,
) {
    val meal = mealWithItems.meal
    val slotLabel = runCatching { MealSlot.valueOf(meal.mealSlot).label }.getOrDefault(meal.mealSlot)

    NeuCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = slotLabel,
                            style = MaterialTheme.typography.labelMedium.copy(color = NeuColors.EmeraldDark),
                        )
                        if (meal.source == "AI_SCAN") {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NeuColors.EmeraldSoft)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "AI Scan",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = NeuColors.EmeraldDark,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                    Text(
                        text = meal.title,
                        style = MaterialTheme.typography.titleMedium,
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
                        size = 34.dp,
                        tint = NeuColors.TextMuted,
                        onClick = onDelete,
                    )
                }
            }

            // Macro summary line
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("P ${meal.proteinG.toInt()}g", style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Protein, fontWeight = FontWeight.SemiBold))
                Text("C ${meal.carbsG.toInt()}g", style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Carbs, fontWeight = FontWeight.SemiBold))
                Text("F ${meal.fatG.toInt()}g", style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Fat, fontWeight = FontWeight.SemiBold))
            }

            if (mealWithItems.items.size > 1) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                        .padding(10.dp),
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
}

@Composable
private fun ActivityLogCard(activity: ActivityLogEntity, onDelete: () -> Unit) {
    NeuCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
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
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(activity.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Đốt cháy ${activity.caloriesBurned} kcal (MET Rust Engine)",
                        style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Warning),
                    )
                }
            }
            NeuIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "Xóa vận động",
                size = 34.dp,
                tint = NeuColors.TextMuted,
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun WeightCheckInDialog(
    currentWeight: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    var text by remember { mutableStateOf(String.format("%.1f", currentWeight)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NeuColors.Background,
        title = { Text("Cập nhật cân nặng (Check-in)", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Cân nặng mới sẽ được lưu vào lịch sử và Rust Core tự cập nhật lại Target Calories.",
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
    onDismiss: () -> Unit,
    onConfirm: (ActivityType, Int) -> Unit,
) {
    var selectedType by remember { mutableStateOf(ActivityType.RUNNING) }
    var durationText by remember { mutableStateOf("30") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NeuColors.Background,
        title = { Text("Ghi nhận vận động (MET Calculator)", style = MaterialTheme.typography.titleMedium) },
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
                                accentColor = NeuColors.Warning,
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
            }
        },
        confirmButton = {
            NeuButton(
                text = "Tính & Lưu",
                icon = Icons.Rounded.Add,
                accent = true,
                onClick = {
                    val mins = durationText.toIntOrNull()?.coerceIn(1, 360) ?: 30
                    onConfirm(selectedType, mins)
                },
            )
        },
        dismissButton = {
            NeuButton(text = "Hủy", onClick = onDismiss)
        },
    )
}
