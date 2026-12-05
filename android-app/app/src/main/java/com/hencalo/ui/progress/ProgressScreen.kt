package com.hencalo.ui.progress

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hencalo.data.local.DailyCaloriesRow
import com.hencalo.data.local.MealEntryEntity
import com.hencalo.data.local.MealPhotoStorage
import com.hencalo.data.local.MealSlot
import com.hencalo.data.local.WeightLogEntity
import com.hencalo.data.repository.AdaptiveCheckInResult
import com.hencalo.data.repository.CoachChatTurn
import com.hencalo.data.repository.PeriodReportSummary
import com.hencalo.data.repository.ReportPeriodType
import com.hencalo.ui.CoachSuggestionState
import com.hencalo.ui.ProgressUiState
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.NeuTextField
import com.hencalo.ui.theme.neuInset
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressScreen(
    state: ProgressUiState,
    periodAiReportState: CoachSuggestionState,
    chatMessages: List<CoachChatTurn>,
    isChatLoading: Boolean,
    onSelectPeriodType: (ReportPeriodType) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onResetPeriod: () -> Unit,
    onApplyAdaptiveCalories: (Int) -> Unit,
    onRequestPeriodAiReport: () -> Unit,
    onSendChatMessage: (String) -> Unit,
    onClearChat: () -> Unit,
) {
    val profile = state.profile ?: return
    val report = state.report ?: return
    val context = LocalContext.current
    var previewPhotoMeal by remember { mutableStateOf<MealEntryEntity?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Header + Weekly / Monthly Segmented Toggle + Share Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Progress & Báo cáo", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Thống kê tuần/tháng, Adaptive TDEE & AI Coach",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                NeuIconButton(
                    icon = Icons.Rounded.Share,
                    contentDescription = "Chia sẻ báo cáo",
                    size = 38.dp,
                    tint = NeuColors.EmeraldDark,
                    onClick = {
                        val shareText = report.buildShareableText(profile.name, profile.targetCalories)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "HenCalo • ${report.title}")
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, "Chia sẻ báo cáo sức khỏe"))
                    },
                )
            }
        }

        // 2. Period Mode Selector (Tuần / Tháng) + Prev / Next Period Navigator
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NeuChip(
                        label = "Báo cáo Tuần",
                        selected = report.periodType == ReportPeriodType.WEEKLY,
                        onClick = { onSelectPeriodType(ReportPeriodType.WEEKLY) },
                        modifier = Modifier.weight(1f),
                    )
                    NeuChip(
                        label = "Báo cáo Tháng",
                        selected = report.periodType == ReportPeriodType.MONTHLY,
                        onClick = { onSelectPeriodType(ReportPeriodType.MONTHLY) },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NeuIconButton(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = "Kỳ trước",
                        size = 36.dp,
                        onClick = onPreviousPeriod,
                    )
                    Box(
                        modifier = Modifier
                            .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onResetPeriod)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = report.title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = NeuColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    NeuIconButton(
                        icon = Icons.Rounded.ChevronRight,
                        contentDescription = "Kỳ sau",
                        size = 36.dp,
                        tint = if (report.periodOffset < 0) NeuColors.TextPrimary else NeuColors.TextMuted,
                        onClick = onNextPeriod,
                    )
                }
            }
        }

        // 3. Weekly / Monthly Summary Report Card (Adherence + Comparison vs Previous + Macro Split)
        item {
            PeriodSummaryReportCard(
                report = report,
                targetCalories = profile.targetCalories,
                currentWeightKg = profile.weightKg,
            )
        }

        // 4. Meal Photo Gallery in Selected Period (when photos exist)
        if (report.photoMeals.isNotEmpty()) {
            item {
                MealPhotoGalleryCard(
                    photoMeals = report.photoMeals,
                    onClickMeal = { previewPhotoMeal = it },
                )
            }
        }

        // 5. Weight Trend Line Chart (synchronized to selected Week/Month)
        item {
            WeightTrendChartCard(
                weights = report.weightsInPeriod,
                targetWeightKg = profile.targetWeightKg,
                periodTitle = if (report.periodType == ReportPeriodType.WEEKLY) "tuần" else "tháng",
            )
        }

        // 6. Daily Calories Bar Chart (synchronized to selected Week/Month)
        item {
            CaloriesBarChartCard(
                dailyCalories = report.dailyCaloriesInPeriod,
                startDate = report.startDate,
                endDate = report.endDate,
                targetCalories = profile.targetCalories,
            )
        }

        // 7. Adaptive TDEE Check-in Card (Rust Core)
        item {
            AdaptiveTdeeCard(
                checkIn = state.adaptiveCheckIn,
                currentTargetKcal = profile.targetCalories,
                onApplyTarget = onApplyAdaptiveCalories,
            )
        }

        // 8. AI Weekly / Monthly Check-in Card
        item {
            val periodName = if (report.periodType == ReportPeriodType.WEEKLY) "Tuần" else "Tháng"
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = NeuColors.EmeraldDark,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("AI Báo cáo $periodName", style = MaterialTheme.typography.titleSmall)
                        }
                        NeuChip(
                            label = if (periodAiReportState.isLoading) "Đang phân tích..." else "Phân tích kỳ này",
                            selected = periodAiReportState.isLoading,
                            onClick = { if (!periodAiReportState.isLoading) onRequestPeriodAiReport() },
                        )
                    }

                    when {
                        periodAiReportState.isLoading -> {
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
                                    "Gemini đang tổng hợp toàn bộ số liệu ${report.title}...",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        periodAiReportState.error != null -> {
                            Text(
                                text = periodAiReportState.error,
                                style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Danger),
                            )
                        }

                        periodAiReportState.text != null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = periodAiReportState.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = NeuColors.TextPrimary),
                                )
                            }
                        }

                        else -> {
                            Text(
                                text = "Tạo đánh giá chi tiết gồm điểm làm tốt, điểm cần cải thiện và kế hoạch cho kỳ tiếp theo dựa trên số liệu thực tế của ${report.title}.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        // 9. Context-Aware AI Health Coach Chat
        item {
            AiCoachChatCard(
                messages = chatMessages,
                isLoading = isChatLoading,
                onSend = onSendChatMessage,
                onClear = onClearChat,
            )
        }
    }

    previewPhotoMeal?.let { meal ->
        GalleryPhotoLightboxDialog(
            meal = meal,
            onDismiss = { previewPhotoMeal = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodSummaryReportCard(
    report: PeriodReportSummary,
    targetCalories: Int,
    currentWeightKg: Double,
) {
    val prevWord = if (report.periodType == ReportPeriodType.WEEKLY) "tuần trước" else "tháng trước"

    NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Adherence header + bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Tuân thủ mục tiêu (${report.loggedDaysCount}/${report.daysInPeriod} ngày ghi)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = NeuColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = "${report.adherencePercent}% đạt Target",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = NeuColors.EmeraldDark,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .neuInset(cornerRadius = 6.dp, depth = 2.dp),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .padding(1.dp),
                    ) {
                        val frac = (report.adherencePercent / 100f).coerceIn(0f, 1f)
                        if (frac > 0f) {
                            drawRoundRect(
                                color = NeuColors.Emerald,
                                size = Size((size.width * frac).coerceAtLeast(size.height), size.height),
                                cornerRadius = CornerRadius(size.height / 2, size.height / 2),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

            // 2x2 KPI Grid with Comparison vs Previous Period
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val calSub = report.caloriesDeltaVsPrev?.let { d ->
                    "${if (d >= 0) "+" else ""}$d vs $prevWord"
                } ?: "Target $targetCalories kcal"
                KpiMetricCell(
                    label = "TB Calories / ngày",
                    value = if (report.avgDailyCaloriesIn > 0) "${report.avgDailyCaloriesIn} kcal" else "--",
                    sub = calSub,
                    modifier = Modifier.weight(1f),
                )

                KpiMetricCell(
                    label = "Biến động cân nặng",
                    value = report.weightDeltaKg?.let { String.format(Locale.US, "%+.1f kg", it) } ?: "--",
                    sub = "Hiện tại ${String.format(Locale.US, "%.1f", report.endWeightKg ?: currentWeightKg)} kg",
                    valueColor = when {
                        report.weightDeltaKg == null -> NeuColors.TextPrimary
                        report.weightDeltaKg < 0 -> NeuColors.EmeraldDark
                        else -> NeuColors.TextPrimary
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val workoutDeltaStr = when {
                    report.workoutsDeltaVsPrev > 0 -> "+${report.workoutsDeltaVsPrev} buổi vs $prevWord"
                    report.workoutsDeltaVsPrev < 0 -> "${report.workoutsDeltaVsPrev} buổi vs $prevWord"
                    else -> "Đốt ${report.totalBurnedCalories} kcal"
                }
                KpiMetricCell(
                    label = "Vận động & GPS Run",
                    value = "${report.totalWorkoutsCount} buổi • ${String.format(Locale.US, "%.1f", report.totalRunDistanceKm)}km",
                    sub = workoutDeltaStr,
                    modifier = Modifier.weight(1f),
                )

                val stepSub = report.stepsDeltaVsPrev?.let { d ->
                    "${if (d >= 0) "+" else ""}$d vs $prevWord"
                } ?: "Nước TB ${report.avgDailyWaterMl} ml"
                KpiMetricCell(
                    label = "TB Bước chân / ngày",
                    value = if (report.avgDailySteps > 0) report.avgDailySteps.toString() else "--",
                    sub = stepSub,
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

            // Macro Calorie Distribution Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "TB Macro: P ${report.avgProteinG}g • C ${report.avgCarbsG}g • F ${report.avgFatG}g",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = NeuColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Text(
                        text = "${report.proteinPct}/${report.carbsPct}/${report.fatPct}%",
                        style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                    )
                }
                if (report.loggedDaysCount > 0) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    ) {
                        val pW = size.width * (report.proteinPct / 100f)
                        val cW = size.width * (report.carbsPct / 100f)
                        val fW = (size.width - pW - cW).coerceAtLeast(0f)
                        drawRect(color = NeuColors.Protein, topLeft = Offset.Zero, size = Size(pW, size.height))
                        drawRect(color = NeuColors.Carbs, topLeft = Offset(pW, 0f), size = Size(cW, size.height))
                        drawRect(color = NeuColors.Fat, topLeft = Offset(pW + cW, 0f), size = Size(fW, size.height))
                    }
                }
            }

            // Top Foods in Period
            if (report.topFoods.isNotEmpty()) {
                HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Món ăn hay dùng nhất trong kỳ",
                        style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        report.topFoods.forEach { food ->
                            NeuChip(
                                label = "${food.name} (${food.count}x)",
                                selected = false,
                                onClick = {},
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MealPhotoGalleryCard(
    photoMeals: List<MealEntryEntity>,
    onClickMeal: (MealEntryEntity) -> Unit,
) {
    NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = NeuColors.EmeraldDark,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Ảnh bữa ăn đã lưu", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    text = "${photoMeals.size} ảnh",
                    style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(photoMeals, key = { it.id }) { meal ->
                    val bmp = remember(meal.photoPath) {
                        MealPhotoStorage.decodeSampledBitmap(meal.photoPath, maxDimPx = 260)
                    }
                    if (bmp != null) {
                        Column(
                            modifier = Modifier
                                .width(104.dp)
                                .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onClickMeal(meal) }
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = meal.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Text(
                                text = meal.title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = NeuColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${formatShortDate(meal.dateKey)} • ${meal.totalCalories}",
                                style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryPhotoLightboxDialog(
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
                    Text(text = meal.coachNote, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            NeuButton(text = "Đóng", accent = true, onClick = onDismiss)
        },
    )
}

@Composable
private fun KpiMetricCell(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    valueColor: Color = NeuColors.TextPrimary,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                color = valueColor,
                fontWeight = FontWeight.ExtraBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WeightTrendChartCard(
    weights: List<WeightLogEntity>,
    targetWeightKg: Double,
    periodTitle: String,
) {
    val dailyPoints = remember(weights) {
        weights
            .groupBy { it.dateKey }
            .toSortedMap()
            .map { (date, list) -> date to list.map { it.weightKg }.average() }
    }

    NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = NeuColors.EmeraldDark,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Xu hướng cân nặng ($periodTitle)", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    text = "Mục tiêu ${String.format(Locale.US, "%.1f", targetWeightKg)} kg",
                    style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                )
            }

            if (dailyPoints.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Chưa có dữ liệu cân nặng trong $periodTitle này.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                val values = dailyPoints.map { it.second }
                val minVal = (minOf(values.min(), targetWeightKg) - 1.0)
                val maxVal = (maxOf(values.max(), targetWeightKg) + 1.0)
                val span = (maxVal - minVal).coerceAtLeast(1.0)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                        .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height

                        listOf(0.25f, 0.5f, 0.75f).forEach { ratio ->
                            drawLine(
                                color = NeuColors.Divider,
                                start = Offset(0f, h * ratio),
                                end = Offset(w, h * ratio),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        val targetY = (h * (1.0 - ((targetWeightKg - minVal) / span))).toFloat().coerceIn(0f, h)
                        drawLine(
                            color = NeuColors.EmeraldDark.copy(alpha = 0.5f),
                            start = Offset(0f, targetY),
                            end = Offset(w, targetY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                        )

                        val coords = dailyPoints.mapIndexed { idx, (_, kg) ->
                            val x = if (dailyPoints.size == 1) w / 2f else (idx.toFloat() / (dailyPoints.size - 1)) * w
                            val y = (h * (1.0 - ((kg - minVal) / span))).toFloat().coerceIn(4f, h - 4f)
                            Offset(x, y)
                        }

                        if (coords.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 1 until coords.size) {
                                    lineTo(coords[i].x, coords[i].y)
                                }
                            }
                            drawPath(
                                path = linePath,
                                color = NeuColors.Emerald,
                                style = Stroke(
                                    width = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }

                        coords.forEach { pt ->
                            drawCircle(color = NeuColors.Surface, radius = 5.5.dp.toPx(), center = pt)
                            drawCircle(color = NeuColors.EmeraldDark, radius = 3.5.dp.toPx(), center = pt)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${formatShortDate(dailyPoints.first().first)}: ${String.format(Locale.US, "%.1f", dailyPoints.first().second)} kg",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "${formatShortDate(dailyPoints.last().first)}: ${String.format(Locale.US, "%.1f", dailyPoints.last().second)} kg",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = NeuColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun CaloriesBarChartCard(
    dailyCalories: List<DailyCaloriesRow>,
    startDate: LocalDate,
    endDate: LocalDate,
    targetCalories: Int,
) {
    val calMap = remember(dailyCalories) { dailyCalories.associateBy { it.dateKey } }
    val daysSeries = remember(startDate, endDate, calMap) {
        val list = mutableListOf<Pair<String, Int>>()
        var d = startDate
        while (!d.isAfter(endDate)) {
            val key = d.toString()
            list.add(key to (calMap[key]?.totalCalories ?: 0))
            d = d.plusDays(1)
        }
        list
    }

    NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Insights,
                        contentDescription = null,
                        tint = NeuColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Calories hàng ngày (${daysSeries.size} ngày)", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    text = "Target $targetCalories",
                    style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                )
            }

            val maxCal = maxOf(
                targetCalories.toFloat() * 1.25f,
                (daysSeries.maxOfOrNull { it.second } ?: 0).toFloat() * 1.1f,
                1500f,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
                    .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val count = daysSeries.size.coerceAtLeast(1)
                    val slotW = w / count
                    val barW = (slotW * 0.56f).coerceIn(3.5.dp.toPx(), 24.dp.toPx())

                    val targetY = h * (1f - (targetCalories / maxCal).coerceIn(0f, 1f))
                    drawLine(
                        color = NeuColors.EmeraldDark.copy(alpha = 0.55f),
                        start = Offset(0f, targetY),
                        end = Offset(w, targetY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    )

                    daysSeries.forEachIndexed { idx, (_, kcal) ->
                        val left = idx * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = NeuColors.ShadowDark.copy(alpha = 0.25f),
                            topLeft = Offset(left, 0f),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                        )
                        if (kcal > 0) {
                            val barH = (h * (kcal / maxCal).coerceIn(0f, 1f)).coerceAtLeast(4.dp.toPx())
                            val barColor = if (kcal > targetCalories + 150) NeuColors.Warning else NeuColors.Emerald
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, h - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                            )
                        }
                    }
                }
            }

            if (daysSeries.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(formatShortDate(daysSeries.first().first), style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "Xanh: Đạt target  •  Cam: Vượt target",
                        style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                    )
                    Text(formatShortDate(daysSeries.last().first), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun AdaptiveTdeeCard(
    checkIn: AdaptiveCheckInResult,
    currentTargetKcal: Int,
    onApplyTarget: (Int) -> Unit,
) {
    NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = NeuColors.EmeraldDark,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Adaptive TDEE (Rust Engine)", style = MaterialTheme.typography.titleSmall)
            }

            when (checkIn) {
                is AdaptiveCheckInResult.NeedMoreData -> {
                    Text(
                        text = "Cần ít nhất ${checkIn.requiredDays} ngày cân nặng khác nhau để tính Adaptive TDEE tự động (hiện có ${checkIn.distinctDaysLogged}/${checkIn.requiredDays} ngày).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                is AdaptiveCheckInResult.Ready -> {
                    val adj = checkIn.adjustment
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AdaptiveRow(
                            "TB cân nặng mốc trước -> gần đây",
                            "${String.format(Locale.US, "%.1f", checkIn.prevWeekAvgWeightKg)} -> ${String.format(Locale.US, "%.1f", checkIn.currWeekAvgWeightKg)} kg",
                        )
                        AdaptiveRow(
                            "Biến động thực tế",
                            String.format(Locale.US, "%+.2f kg", adj.actualWeeklyChangeKg),
                        )
                        AdaptiveRow(
                            "TB Calories đã ghi",
                            "${checkIn.avgDailyLoggedCalories} kcal / ngày",
                        )
                        AdaptiveRow(
                            "Đề xuất điều chỉnh",
                            "${if (adj.suggestedDeltaKcal >= 0) "+" else ""}${adj.suggestedDeltaKcal} kcal -> ${adj.newTargetCalories} kcal",
                            highlight = adj.suggestedDeltaKcal != 0,
                        )
                    }

                    Text(
                        text = adj.explanation,
                        style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextPrimary),
                    )

                    val newTarget = adj.newTargetCalories.toInt()
                    if (newTarget != currentTargetKcal) {
                        NeuButton(
                            text = "Áp dụng Target mới ($newTarget kcal)",
                            icon = Icons.Rounded.Check,
                            accent = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onApplyTarget(newTarget) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdaptiveRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (highlight) NeuColors.EmeraldDark else NeuColors.TextPrimary,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiCoachChatCard(
    messages: List<CoachChatTurn>,
    isLoading: Boolean,
    onSend: (String) -> Unit,
    onClear: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    val quickPrompts = listOf(
        "Tối nay ăn gì đủ Protein?",
        "Hôm nay mình ăn ổn chưa?",
        "Mẹo giảm mỡ không mất cơ?",
    )

    NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = NeuColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Hỏi AI Coach (Hiểu dữ liệu hôm nay)", style = MaterialTheme.typography.titleSmall)
                }
                if (messages.isNotEmpty()) {
                    NeuIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = "Xóa hội thoại",
                        size = 32.dp,
                        tint = NeuColors.TextMuted,
                        onClick = onClear,
                    )
                }
            }

            if (messages.isEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickPrompts.forEach { prompt ->
                        NeuChip(
                            label = prompt,
                            selected = false,
                            onClick = { onSend(prompt) },
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    messages.forEach { turn ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (turn.isUser) Alignment.CenterEnd else Alignment.CenterStart,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .then(
                                        if (turn.isUser) {
                                            Modifier.background(NeuColors.EmeraldSoft)
                                        } else {
                                            Modifier.neuInset(cornerRadius = 14.dp, depth = 2.dp)
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = turn.message,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = if (turn.isUser) NeuColors.EmeraldDark else NeuColors.TextPrimary,
                                        fontWeight = if (turn.isUser) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = NeuColors.Emerald,
                    )
                    Text("Coach đang xem nhật ký hôm nay của bạn...", style = MaterialTheme.typography.bodySmall)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NeuTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = "Hỏi về bữa ăn, Macro, lịch tập...",
                    modifier = Modifier.weight(1f),
                )
                NeuIconButton(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Gửi câu hỏi",
                    size = 46.dp,
                    accent = true,
                    onClick = {
                        if (input.isNotBlank() && !isLoading) {
                            val q = input
                            input = ""
                            onSend(q)
                        }
                    },
                )
            }
        }
    }
}

private fun formatShortDate(isoDate: String): String {
    return runCatching {
        LocalDate.parse(isoDate).format(DateTimeFormatter.ofPattern("dd/MM", Locale.getDefault()))
    }.getOrDefault(isoDate)
}
