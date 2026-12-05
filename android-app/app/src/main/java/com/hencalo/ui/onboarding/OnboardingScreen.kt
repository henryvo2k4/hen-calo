package com.hencalo.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

private enum class OnboardingFamilyMode { NONE, CREATE, JOIN }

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

    // Optional Account & Family setup during initial onboarding
    var showAccountSection by remember { mutableStateOf(false) }
    var isReturningLogin by remember { mutableStateOf(false) }
    var accountEmail by remember { mutableStateOf("") }
    var accountPassword by remember { mutableStateOf("") }
    var familyMode by remember { mutableStateOf(OnboardingFamilyMode.NONE) }
    var familyNameInput by remember { mutableStateOf("") }
    var familyCodeInput by remember { mutableStateOf("") }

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

        // Optional Quick Returning Sign-in / Family setup banner for first-time onboarding
        if (existingProfile == null) {
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAccountSection = !showAccountSection },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = NeuColors.EmeraldDark,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    "Tài khoản & Nhóm Gia đình (Tùy chọn)",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    "Đăng nhập tài khoản cũ hoặc tạo/tham gia nhóm gia đình ngay.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showAccountSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = NeuColors.TextSecondary,
                        )
                    }

                    if (showAccountSection) {
                        HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NeuChip(
                                label = "Tạo tài khoản mới",
                                selected = !isReturningLogin,
                                onClick = { isReturningLogin = false },
                                modifier = Modifier.weight(1f),
                            )
                            NeuChip(
                                label = "Đã có tài khoản",
                                selected = isReturningLogin,
                                onClick = { isReturningLogin = true },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        NeuTextField(
                            value = accountEmail,
                            onValueChange = { accountEmail = it },
                            placeholder = "Email (vd: henry@gmail.com)",
                            leadingIcon = Icons.Rounded.Email,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        )
                        NeuTextField(
                            value = accountPassword,
                            onValueChange = { accountPassword = it },
                            placeholder = "Mật khẩu (>= 6 ký tự)",
                            leadingIcon = Icons.Rounded.Lock,
                            visualTransformation = PasswordVisualTransformation(),
                        )

                        if (isReturningLogin) {
                            NeuButton(
                                text = "Đăng nhập & Tải dữ liệu Cloud",
                                icon = Icons.Rounded.Check,
                                accent = true,
                                enabled = accountEmail.isNotBlank() && accountPassword.length >= 6,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    viewModel.signInEmailAccount(
                                        email = accountEmail,
                                        password = accountPassword,
                                        onSuccess = onComplete,
                                    )
                                },
                            )
                        } else {
                            HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                            Text(
                                "Đồng bộ bữa ăn & tập luyện cùng gia đình:",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = NeuColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                NeuChip(
                                    label = "Để sau",
                                    selected = familyMode == OnboardingFamilyMode.NONE,
                                    onClick = { familyMode = OnboardingFamilyMode.NONE },
                                    modifier = Modifier.weight(1f),
                                )
                                NeuChip(
                                    label = "Tạo nhà",
                                    selected = familyMode == OnboardingFamilyMode.CREATE,
                                    onClick = { familyMode = OnboardingFamilyMode.CREATE },
                                    modifier = Modifier.weight(1f),
                                )
                                NeuChip(
                                    label = "Nhập mã",
                                    selected = familyMode == OnboardingFamilyMode.JOIN,
                                    onClick = { familyMode = OnboardingFamilyMode.JOIN },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            when (familyMode) {
                                OnboardingFamilyMode.CREATE -> {
                                    NeuTextField(
                                        value = familyNameInput,
                                        onValueChange = { familyNameInput = it },
                                        placeholder = "Tên gia đình (vd: Nhà Henry)",
                                        leadingIcon = Icons.Rounded.Groups,
                                    )
                                    Text(
                                        "Sau khi hoàn tất, app sẽ tạo mã mời 6 ký tự để người thân tham gia.",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }

                                OnboardingFamilyMode.JOIN -> {
                                    NeuTextField(
                                        value = familyCodeInput,
                                        onValueChange = { familyCodeInput = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(8) },
                                        placeholder = "Nhập mã mời 6 ký tự (vd: HN4K8P)",
                                        leadingIcon = Icons.Rounded.Key,
                                    )
                                }

                                OnboardingFamilyMode.NONE -> Unit
                            }
                        }
                    }
                }
            }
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

        NeuButton(
            text = if (existingProfile == null) "Bắt đầu hành trình" else "Lưu thay đổi",
            icon = if (existingProfile == null) Icons.Rounded.AutoAwesome else Icons.Rounded.Check,
            accent = true,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val createName = if (existingProfile == null && !isReturningLogin && familyMode == OnboardingFamilyMode.CREATE) {
                    familyNameInput.trim().ifBlank { null }
                } else null
                val joinCode = if (existingProfile == null && !isReturningLogin && familyMode == OnboardingFamilyMode.JOIN) {
                    familyCodeInput.trim().ifBlank { null }
                } else null
                val emailToLink = if (existingProfile == null && !isReturningLogin && accountEmail.isNotBlank() && accountPassword.length >= 6) {
                    accountEmail.trim()
                } else null
                val passToLink = if (emailToLink != null) accountPassword else null

                viewModel.saveOnboardingProfile(
                    name = name,
                    age = age.coerceIn(13, 110),
                    gender = gender,
                    heightCm = height.coerceIn(100.0, 250.0),
                    weightKg = weight.coerceIn(25.0, 300.0),
                    targetWeightKg = targetWeight.coerceIn(25.0, 300.0),
                    activityLevel = activityLevel,
                    goal = goal,
                    accountEmail = emailToLink,
                    accountPassword = passToLink,
                    createFamilyName = createName,
                    joinFamilyCode = joinCode,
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
