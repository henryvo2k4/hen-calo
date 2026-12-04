package com.hencalo.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hencalo.core.ActivityLevel
import com.hencalo.core.FitnessGoal
import com.hencalo.core.Gender
import com.hencalo.core.UserBiometrics
import com.hencalo.data.local.UserProfileEntity
import com.hencalo.data.repository.toBiometrics
import com.hencalo.data.repository.toDisplayLabel
import com.hencalo.ui.MainViewModel
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuTextField

@Composable
fun OnboardingScreen(
    viewModel: MainViewModel,
    existingProfile: UserProfileEntity? = null,
    onComplete: () -> Unit,
) {
    val existingBio = existingProfile?.toBiometrics()

    var name by remember { mutableStateOf(existingProfile?.name ?: "") }
    var gender by remember { mutableStateOf(existingBio?.gender ?: Gender.MALE) }
    var ageText by remember { mutableStateOf(existingProfile?.age?.toString() ?: "23") }
    var heightText by remember { mutableStateOf(existingProfile?.heightCm?.toInt()?.toString() ?: "170") }
    var weightText by remember { mutableStateOf(existingProfile?.weightKg?.toString() ?: "68.0") }
    var targetWeightText by remember { mutableStateOf(existingProfile?.targetWeightKg?.toString() ?: "64.0") }
    var activityLevel by remember { mutableStateOf(existingBio?.activityLevel ?: ActivityLevel.MODERATE) }
    var goal by remember { mutableStateOf(existingBio?.goal ?: FitnessGoal.CUT) }
    var apiKey by remember { mutableStateOf("") }

    val age = ageText.toIntOrNull() ?: 23
    val height = heightText.toDoubleOrNull() ?: 170.0
    val weight = weightText.toDoubleOrNull() ?: 68.0
    val targetWeight = targetWeightText.toDoubleOrNull() ?: weight

    val previewResult = remember(age, gender, height, weight, targetWeight, activityLevel, goal) {
        viewModel.previewNutritionTargets(
            UserBiometrics(
                age = age.coerceIn(13, 110).toUInt(),
                gender = gender,
                heightCm = height.coerceIn(100.0, 250.0),
                weightKg = weight.coerceIn(25.0, 300.0),
                targetWeightKg = targetWeight.coerceIn(25.0, 300.0),
                bodyFatPercent = null,
                activityLevel = activityLevel,
                goal = goal,
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (existingProfile == null) "Chào mừng tới HenCalo" else "Cập nhật Hồ sơ & Mục tiêu",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "Thiết lập chỉ số cơ thể để Rust Core tính chính xác BMR, TDEE và Macro cho riêng bạn.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        // Basic Info Card
        NeuCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Thông tin cơ bản", style = MaterialTheme.typography.titleMedium)

                NeuTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "Tên của bạn (vd: Henry)",
                    leadingIcon = Icons.Rounded.Person,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NeuChip(
                        label = "Nam (Male)",
                        selected = gender == Gender.MALE,
                        onClick = { gender = Gender.MALE },
                        modifier = Modifier.weight(1f),
                    )
                    NeuChip(
                        label = "Nữ (Female)",
                        selected = gender == Gender.FEMALE,
                        onClick = { gender = Gender.FEMALE },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NeuTextField(
                        value = ageText,
                        onValueChange = { ageText = it.filter { c -> c.isDigit() }.take(3) },
                        placeholder = "Tuổi",
                        suffix = "tuổi",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    NeuTextField(
                        value = heightText,
                        onValueChange = { heightText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                        placeholder = "Chiều cao",
                        suffix = "cm",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NeuTextField(
                        value = weightText,
                        onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                        placeholder = "Cân nặng",
                        suffix = "kg",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    NeuTextField(
                        value = targetWeightText,
                        onValueChange = { targetWeightText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                        placeholder = "Mục tiêu",
                        suffix = "kg",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Fitness Goal Card
        NeuCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Chế độ mục tiêu (Fitness Goal)", style = MaterialTheme.typography.titleMedium)
                val goals = listOf(
                    FitnessGoal.CUT,
                    FitnessGoal.LEAN_BULK,
                    FitnessGoal.MAINTAIN,
                    FitnessGoal.BODY_RECOMP,
                )
                goals.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { g ->
                            NeuChip(
                                label = g.toDisplayLabel(),
                                selected = goal == g,
                                onClick = { goal = g },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Activity Level Card
        NeuCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Mức độ vận động (Activity Level)", style = MaterialTheme.typography.titleMedium)
                ActivityLevel.entries.forEach { level ->
                    NeuChip(
                        label = level.toDisplayLabel(),
                        selected = activityLevel == level,
                        onClick = { activityLevel = level },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Live Rust Calculation Preview Card
        previewResult.getOrNull()?.let { targets ->
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Kế hoạch đề xuất (Rust Engine)",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "BMI ${targets.bmi}",
                            style = MaterialTheme.typography.labelMedium.copy(color = NeuColors.EmeraldDark),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MetricPreviewColumn("Target Calories", "${targets.targetCalories} kcal", NeuColors.EmeraldDark)
                        MetricPreviewColumn("BMR", "${targets.bmr.toInt()} kcal", NeuColors.TextPrimary)
                        MetricPreviewColumn("TDEE", "${targets.tdee.toInt()} kcal", NeuColors.TextPrimary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MetricPreviewColumn("Protein", "${targets.proteinGrams}g", NeuColors.Protein)
                        MetricPreviewColumn("Carbs", "${targets.carbsGrams}g", NeuColors.Carbs)
                        MetricPreviewColumn("Fat", "${targets.fatGrams}g", NeuColors.Fat)
                        MetricPreviewColumn("Water", "${targets.waterMl}ml", NeuColors.Water)
                    }
                    Text(
                        text = targets.bmiCategory,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        // Optional Gemini API Key on first onboarding
        if (existingProfile == null) {
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Gemini AI Key (Tùy chọn)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Nhập Gemini API Key để dùng AI Food Scanner ngay. Bạn có thể bỏ qua và nhập sau trong tab Settings.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    NeuTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        placeholder = "AIzaSy...",
                        leadingIcon = Icons.Rounded.Key,
                    )
                }
            }
        }

        NeuButton(
            text = if (existingProfile == null) "Bắt đầu hành trình" else "Lưu thay đổi",
            icon = if (existingProfile == null) Icons.Rounded.AutoAwesome else Icons.Rounded.Check,
            accent = true,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                viewModel.saveOnboardingProfile(
                    name = name,
                    age = age.coerceIn(13, 110),
                    gender = gender,
                    heightCm = height.coerceIn(100.0, 250.0),
                    weightKg = weight.coerceIn(25.0, 300.0),
                    targetWeightKg = targetWeight.coerceIn(25.0, 300.0),
                    activityLevel = activityLevel,
                    goal = goal,
                    optionalApiKey = apiKey.takeIf { it.isNotBlank() },
                    onSuccess = onComplete,
                )
            },
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MetricPreviewColumn(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(text = label, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                color = valueColor,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}
