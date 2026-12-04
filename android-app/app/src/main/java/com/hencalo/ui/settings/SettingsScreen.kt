package com.hencalo.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hencalo.data.local.AiSettings
import com.hencalo.data.local.SettingsStore
import com.hencalo.data.local.UserProfileEntity
import com.hencalo.data.repository.toBiometrics
import com.hencalo.data.repository.toDisplayLabel
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.NeuTextField
import com.hencalo.ui.theme.neuInset

@Composable
fun SettingsScreen(
    profile: UserProfileEntity?,
    aiSettings: AiSettings,
    rustCoreVersion: String,
    onSaveAiSettings: (String, String) -> Unit,
    onEditProfile: () -> Unit,
) {
    var apiKey by remember { mutableStateOf(aiSettings.geminiApiKey) }
    var selectedModel by remember { mutableStateOf(aiSettings.geminiModel) }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(aiSettings) {
        if (apiKey.isEmpty() && aiSettings.geminiApiKey.isNotEmpty()) {
            apiKey = aiSettings.geminiApiKey
        }
        selectedModel = aiSettings.geminiModel
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Cấu hình Gemini AI, hồ sơ cơ thể và kiểm tra lõi Rust Engine.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Gemini AI Settings Card
        NeuCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = NeuColors.EmeraldDark,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Gemini Vision AI", style = MaterialTheme.typography.titleMedium)
                }

                Text(
                    "Lấy API Key miễn phí tại Google AI Studio (aistudio.google.com). Key chỉ lưu cục bộ trên điện thoại của bạn.",
                    style = MaterialTheme.typography.bodySmall,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NeuTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        placeholder = "Nhập Gemini API Key (AIzaSy...)",
                        leadingIcon = Icons.Rounded.Key,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f),
                    )
                    NeuIconButton(
                        icon = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = "Hiện/ẩn key",
                        size = 44.dp,
                        onClick = { showKey = !showKey },
                    )
                }

                Text("Chọn Model:", style = MaterialTheme.typography.labelMedium)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsStore.AVAILABLE_MODELS.forEach { model ->
                        NeuChip(
                            label = if (model == SettingsStore.DEFAULT_GEMINI_MODEL) "$model (Khuyên dùng)" else model,
                            selected = selectedModel == model,
                            onClick = { selectedModel = model },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                NeuButton(
                    text = "Lưu cấu hình Gemini",
                    icon = Icons.Rounded.Check,
                    accent = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSaveAiSettings(apiKey, selectedModel) },
                )
            }
        }

        // Body Profile Summary Card
        if (profile != null) {
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Hồ sơ & Chỉ số cơ thể", style = MaterialTheme.typography.titleMedium)
                        NeuButton(
                            text = "Sửa",
                            icon = Icons.Rounded.Edit,
                            onClick = onEditProfile,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ProfileRow("Tên", profile.name)
                        ProfileRow("Mục tiêu", profile.toBiometrics().goal.toDisplayLabel())
                        ProfileRow("Chiều cao / Cân nặng", "${profile.heightCm.toInt()} cm • ${profile.weightKg} kg")
                        ProfileRow("BMI", "${profile.bmi} (${profile.bmiCategory})")
                        ProfileRow("BMR / TDEE", "${profile.bmr.toInt()} / ${profile.tdee.toInt()} kcal")
                        ProfileRow("Target Calories", "${profile.targetCalories} kcal / ngày")
                        ProfileRow("Macro", "P ${profile.proteinGrams}g • C ${profile.carbsGrams}g • F ${profile.fatGrams}g")
                    }
                }
            }
        }

        // Rust Core Engine Status & Phase 3 Roadmap
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = NeuColors.Fat,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Engine Diagnostics", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Core Library: $rustCoreVersion (UniFFI Native)",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = NeuColors.EmeraldDark,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = "Lộ trình tiếp theo (Phase 3 & 4): GPS Running Tracker nền + bản đồ OpenStreetMap, đếm bước chân phần cứng (Step Counter), AI Workout Coach và Weekly Check-in.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                color = NeuColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}
