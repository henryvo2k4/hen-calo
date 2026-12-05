package com.hencalo.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hencalo.data.local.AiSettings
import com.hencalo.data.local.AiUserMemoryEntity
import com.hencalo.data.local.FoodMemoryEntity
import com.hencalo.data.local.SettingsStore
import com.hencalo.data.local.UserProfileEntity
import com.hencalo.data.remote.CloudAccountState
import com.hencalo.data.remote.FamilyGroupState
import com.hencalo.data.repository.toBiometrics
import com.hencalo.data.repository.toDisplayLabel
import com.hencalo.tracking.HealthConnectAvailability
import com.hencalo.tracking.HealthConnectUiState
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.NeuTextField
import com.hencalo.ui.theme.neuInset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfileEntity?,
    aiSettings: AiSettings,
    aiMemory: AiUserMemoryEntity?,
    topFoodMemories: List<FoodMemoryEntity>,
    cloudAccount: CloudAccountState,
    familyState: FamilyGroupState,
    autoSelectFamilyOnMeal: Boolean,
    healthConnectState: HealthConnectUiState,
    rustCoreVersion: String,
    onSaveAiSettings: (String, String) -> Unit,
    onSaveDietaryNotes: (String) -> Unit,
    onClearAiMemory: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreFromCloud: () -> Unit,
    onLinkEmail: (String, String) -> Unit,
    onSignInEmail: (String, String) -> Unit,
    onSignOutCloud: () -> Unit,
    onCreateFamily: (String) -> Unit,
    onJoinFamily: (String) -> Unit,
    onLeaveFamily: () -> Unit,
    onSyncFamilyNow: () -> Unit,
    onToggleAutoSelectFamily: (Boolean) -> Unit,
    onRequestHealthConnectPermissions: () -> Unit,
    onSyncHealthConnect: () -> Unit,
    onOpenHealthConnectApp: () -> Unit,
    onEditProfile: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var selectedModel by remember { mutableStateOf(aiSettings.geminiModel) }
    var dietaryNotes by remember { mutableStateOf(aiMemory?.dietaryNotes.orEmpty()) }
    var cloudEmail by remember { mutableStateOf("") }
    var cloudPassword by remember { mutableStateOf("") }
    var showEmailForm by remember { mutableStateOf(false) }
    var isJoinFamilyTab by remember { mutableStateOf(false) }
    var familyNameInput by remember { mutableStateOf("") }
    var familyCodeInput by remember { mutableStateOf("") }
    var showLeaveFamilyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(aiSettings.geminiModel) {
        selectedModel = aiSettings.geminiModel
    }

    LaunchedEffect(aiMemory?.dietaryNotes) {
        if (aiMemory != null && dietaryNotes.isEmpty() && aiMemory.dietaryNotes.isNotEmpty()) {
            dietaryNotes = aiMemory.dietaryNotes
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onBack != null) {
                NeuIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Quay lại",
                    size = 40.dp,
                    onClick = onBack,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Settings", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Hồ sơ cơ thể, Gemini AI và đồng bộ dữ liệu.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // Section 1: Body Profile (Most frequently reviewed)
        if (profile != null) {
            SettingsSectionLabel("HỒ SƠ CƠ THỂ")
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(profile.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = profile.toBiometrics().goal.toDisplayLabel(),
                                style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.EmeraldDark),
                            )
                        }
                        NeuButton(
                            text = "Sửa",
                            icon = Icons.Rounded.Edit,
                            onClick = onEditProfile,
                        )
                    }

                    HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

                    ProfileRow("Chiều cao / Cân nặng", "${profile.heightCm.toInt()} cm • ${profile.weightKg} kg")
                    ProfileRow("BMI", "${profile.bmi} (${profile.bmiCategory})")
                    ProfileRow("BMR / TDEE", "${profile.bmr.toInt()} / ${profile.tdee.toInt()} kcal")
                    ProfileRow("Target Calories", "${profile.targetCalories} kcal / ngày")
                    ProfileRow("Macro", "P ${profile.proteinGrams}g • C ${profile.carbsGrams}g • F ${profile.fatGrams}g")
                }
            }
        }

        // Section 2: Gemini Vision AI
        SettingsSectionLabel("GEMINI VISION AI")
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = NeuColors.EmeraldDark,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Cấu hình Model AI", style = MaterialTheme.typography.titleSmall)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val keyStatus = if (aiSettings.geminiApiKey.isNotBlank()) {
                        "Đã tích hợp sẵn"
                    } else {
                        "Chưa cấu hình"
                    }
                    ProfileRow("API Key hệ thống", keyStatus)
                    ProfileRow("Model hiện tại", selectedModel)
                }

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
                    text = "Lưu model Gemini",
                    icon = Icons.Rounded.Check,
                    accent = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSaveAiSettings("", selectedModel) },
                )
            }
        }

        // Section 3: AI Personal Memory
        SettingsSectionLabel("BỘ NHỚ AI CÁ NHÂN")
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = NeuColors.TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("AI Personal Memory", style = MaterialTheme.typography.titleSmall)
                    }
                    if (aiMemory != null || topFoodMemories.isNotEmpty()) {
                        NeuIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = "Đặt lại bộ nhớ AI",
                            size = 34.dp,
                            tint = NeuColors.TextMuted,
                            onClick = {
                                dietaryNotes = ""
                                onClearAiMemory()
                            },
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val biasText = if ((aiMemory?.scanFeedbackCount ?: 0) > 0) {
                        "${String.format(Locale.getDefault(), "%.2f", aiMemory?.scanBiasRatio ?: 1.0)}x (${aiMemory?.scanFeedbackCount ?: 0} lần chỉnh)"
                    } else {
                        "Chưa có dữ liệu chỉnh"
                    }
                    ProfileRow("Món đã ghi nhớ", "${topFoodMemories.size} món")
                    ProfileRow("Hệ số khẩu phần", biasText)
                    val learnedSummary = aiMemory?.learnedSummary
                    if (!learnedSummary.isNullOrBlank()) {
                        HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                        Text(
                            text = learnedSummary,
                            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextPrimary),
                        )
                    }
                }

                if (topFoodMemories.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        topFoodMemories.take(6).forEach { food ->
                            NeuChip(
                                label = "${food.displayName} (~${food.preferredGrams}g)",
                                selected = false,
                                onClick = {},
                            )
                        }
                    }
                }

                NeuTextField(
                    value = dietaryNotes,
                    onValueChange = { dietaryNotes = it },
                    placeholder = "Ghi chú ăn uống (vd: dị ứng hải sản, thích cơm tấm)",
                    modifier = Modifier.fillMaxWidth(),
                )

                NeuButton(
                    text = "Lưu ghi chú cho AI",
                    icon = Icons.Rounded.Check,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSaveDietaryNotes(dietaryNotes) },
                )
            }
        }

        // Section 4: Firebase Cloud Sync
        SettingsSectionLabel("ĐỒNG BỘ CLOUD")
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = NeuColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Firebase Cloud Sync", style = MaterialTheme.typography.titleSmall)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val statusText = when {
                        cloudAccount.isSyncing -> "Đang đồng bộ..."
                        cloudAccount.uid == null -> "Offline (Tự sync khi có mạng)"
                        cloudAccount.isAnonymous -> "Khách • ${cloudAccount.uid.take(6)}..."
                        else -> cloudAccount.email ?: cloudAccount.uid.take(8)
                    }
                    ProfileRow("Tài khoản", statusText)
                    val lastSyncText = cloudAccount.lastSyncMs?.let { ts ->
                        SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(ts))
                    } ?: "Chưa đồng bộ thủ công"
                    ProfileRow("Đồng bộ gần nhất", lastSyncText)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NeuButton(
                        text = if (cloudAccount.isSyncing) "Đang sync..." else "Đẩy lên",
                        icon = Icons.Rounded.CloudSync,
                        accent = true,
                        enabled = !cloudAccount.isSyncing,
                        modifier = Modifier.weight(1f),
                        onClick = onSyncNow,
                    )
                    NeuButton(
                        text = "Tải về",
                        icon = Icons.Rounded.CloudDownload,
                        enabled = !cloudAccount.isSyncing,
                        modifier = Modifier.weight(1f),
                        onClick = onRestoreFromCloud,
                    )
                }

                if (cloudAccount.isAnonymous) {
                    HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showEmailForm = !showEmailForm }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Liên kết / Đăng nhập Email",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Icon(
                            imageVector = if (showEmailForm) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = NeuColors.TextSecondary,
                        )
                    }

                    if (showEmailForm) {
                        NeuTextField(
                            value = cloudEmail,
                            onValueChange = { cloudEmail = it },
                            placeholder = "Email của bạn",
                            leadingIcon = Icons.Rounded.Email,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        NeuTextField(
                            value = cloudPassword,
                            onValueChange = { cloudPassword = it },
                            placeholder = "Mật khẩu (>= 6 ký tự)",
                            leadingIcon = Icons.Rounded.Lock,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            NeuButton(
                                text = "Liên kết mới",
                                icon = Icons.Rounded.PersonAdd,
                                modifier = Modifier.weight(1f),
                                onClick = { onLinkEmail(cloudEmail, cloudPassword) },
                            )
                            NeuButton(
                                text = "Đăng nhập",
                                icon = Icons.Rounded.Check,
                                modifier = Modifier.weight(1f),
                                onClick = { onSignInEmail(cloudEmail, cloudPassword) },
                            )
                        }
                    }
                } else {
                    NeuButton(
                        text = "Đăng xuất Email",
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onSignOutCloud,
                    )
                }
            }
        }

        // Section 4A: Family Group & Shared Sync
        SettingsSectionLabel("NHÓM GIA ĐÌNH (FAMILY SYNC)")
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = NeuColors.EmeraldDark,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = familyState.familyName ?: "Đồng bộ bữa ăn & vận động",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    if (familyState.isInFamily) {
                        Text(
                            text = "${familyState.members.size} thành viên",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = NeuColors.EmeraldDark,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }

                if (!familyState.isInFamily) {
                    Text(
                        text = "Tạo nhóm gia đình hoặc nhập mã mời từ người thân. Chỉ cần 1 người chụp bữa ăn hoặc log buổi tập cùng nhau, cả nhà sẽ tự động đồng bộ!",
                        style = MaterialTheme.typography.bodySmall,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NeuChip(
                            label = "Tạo gia đình",
                            selected = !isJoinFamilyTab,
                            onClick = { isJoinFamilyTab = false },
                            modifier = Modifier.weight(1f),
                        )
                        NeuChip(
                            label = "Tham gia bằng mã",
                            selected = isJoinFamilyTab,
                            onClick = { isJoinFamilyTab = true },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (!isJoinFamilyTab) {
                        NeuTextField(
                            value = familyNameInput,
                            onValueChange = { familyNameInput = it },
                            placeholder = "Tên gia đình (vd: Nhà Henry)",
                            leadingIcon = Icons.Rounded.Groups,
                        )
                        NeuButton(
                            text = if (familyState.isLoading) "Đang tạo..." else "Tạo nhóm gia đình",
                            icon = Icons.Rounded.Check,
                            accent = true,
                            enabled = !familyState.isLoading && familyNameInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onCreateFamily(familyNameInput)
                                familyNameInput = ""
                            },
                        )
                    } else {
                        NeuTextField(
                            value = familyCodeInput,
                            onValueChange = { familyCodeInput = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(8) },
                            placeholder = "Nhập mã mời 6 ký tự (vd: HN4K8P)",
                            leadingIcon = Icons.Rounded.Key,
                        )
                        NeuButton(
                            text = if (familyState.isLoading) "Đang tham gia..." else "Tham gia gia đình",
                            icon = Icons.Rounded.PersonAdd,
                            accent = true,
                            enabled = !familyState.isLoading && familyCodeInput.length >= 4,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onJoinFamily(familyCodeInput)
                                familyCodeInput = ""
                            },
                        )
                    }
                } else {
                    val code = familyState.familyId.orEmpty()
                    // Invite Code Highlight Box
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Mã mời gia đình", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = code,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = NeuColors.EmeraldDark,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 3.sp,
                                ),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NeuIconButton(
                                icon = Icons.Rounded.ContentCopy,
                                contentDescription = "Sao chép mã mời",
                                size = 38.dp,
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("HenCalo Family Code", code))
                                    Toast.makeText(context, "Đã sao chép mã mời: $code", Toast.LENGTH_SHORT).show()
                                },
                            )
                            NeuIconButton(
                                icon = Icons.Rounded.Share,
                                contentDescription = "Chia sẻ mã mời",
                                size = 38.dp,
                                accent = true,
                                onClick = {
                                    val shareText = "Tham gia nhóm gia đình '${familyState.familyName ?: code}' trên HenCalo để đồng bộ bữa ăn & tập luyện nhé!\nMã mời: $code"
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Chia sẻ mã gia đình"))
                                },
                            )
                        }
                    }

                    // Member List (Astryx dense hairline rows)
                    if (familyState.members.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            familyState.members.forEachIndexed { idx, member ->
                                val isMe = member.uid == familyState.currentUid
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isMe) "${member.name} (Bạn)" else member.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = NeuColors.TextPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                        val sub = buildString {
                                            append("${String.format(Locale.US, "%.1f", member.weightKg)} kg")
                                            if (!member.email.isNullOrBlank()) append(" • ${member.email}")
                                        }
                                        Text(sub, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(
                                        text = if (member.role == "OWNER") "Trưởng nhóm" else "Thành viên",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = if (member.role == "OWNER") NeuColors.EmeraldDark else NeuColors.TextMuted,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                }
                                if (idx < familyState.members.lastIndex) {
                                    HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                                }
                            }
                        }
                    }

                    // Auto-select family toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Tự chọn cả nhà khi chụp bữa ăn",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = NeuColors.TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                            Text(
                                "Tiện khi cả nhà hay ăn chung mâm, vẫn bỏ chọn được từng người.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = autoSelectFamilyOnMeal,
                            onCheckedChange = onToggleAutoSelectFamily,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NeuColors.ShadowLight,
                                checkedTrackColor = NeuColors.Emerald,
                            ),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NeuButton(
                            text = if (familyState.isSyncing) "Đang sync..." else "Đồng bộ nhà",
                            icon = Icons.Rounded.Sync,
                            accent = true,
                            enabled = !familyState.isSyncing && !familyState.isLoading,
                            modifier = Modifier.weight(1f),
                            onClick = onSyncFamilyNow,
                        )
                        NeuButton(
                            text = "Rời nhóm",
                            icon = Icons.AutoMirrored.Rounded.Logout,
                            enabled = !familyState.isLoading,
                            modifier = Modifier.weight(1f),
                            onClick = { showLeaveFamilyDialog = true },
                        )
                    }
                }
            }
        }

        if (showLeaveFamilyDialog) {
            AlertDialog(
                onDismissRequest = { showLeaveFamilyDialog = false },
                shape = RoundedCornerShape(22.dp),
                containerColor = NeuColors.Surface,
                title = { Text("Rời khỏi nhóm gia đình?", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Text(
                        "Các bữa ăn đã đồng bộ trước đó vẫn được giữ nguyên trên máy bạn. Bạn luôn có thể tham gia lại bằng mã mời.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    NeuButton(
                        text = "Rời nhóm",
                        accent = true,
                        onClick = {
                            showLeaveFamilyDialog = false
                            onLeaveFamily()
                        },
                    )
                },
                dismissButton = {
                    NeuButton(text = "Hủy", onClick = { showLeaveFamilyDialog = false })
                },
            )
        }

        // Section 4B: Health Connect & Samsung Health 2-Way Bridge
        SettingsSectionLabel("HEALTH CONNECT & SAMSUNG HEALTH")
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.MonitorHeart,
                        contentDescription = null,
                        tint = NeuColors.EmeraldDark,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Đồng bộ sức khỏe 2 chiều", style = MaterialTheme.typography.titleSmall)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val statusLabel = when (healthConnectState.availability) {
                        HealthConnectAvailability.NOT_SUPPORTED -> "Thiết bị chưa hỗ trợ"
                        HealthConnectAvailability.UPDATE_OR_INSTALL_REQUIRED -> "Cần cài / cập nhật Health Connect"
                        HealthConnectAvailability.AVAILABLE -> when {
                            healthConnectState.hasAllPermissions ->
                                "Đã kết nối (${healthConnectState.grantedCount}/${healthConnectState.totalRequiredPermissions} quyền)"
                            healthConnectState.isConnected ->
                                "Kết nối một phần (${healthConnectState.grantedCount}/${healthConnectState.totalRequiredPermissions} quyền)"
                            else -> "Sẵn sàng (Chưa cấp quyền)"
                        }
                    }
                    ProfileRow("Trạng thái", statusLabel)
                    val lastHcSync = healthConnectState.lastSyncMs?.let { ts ->
                        SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(ts))
                    } ?: "Chưa đồng bộ"
                    ProfileRow("Đồng bộ gần nhất", lastHcSync)
                    if (!healthConnectState.lastSyncSummary.isNullOrBlank()) {
                        HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                        Text(
                            text = healthConnectState.lastSyncSummary,
                            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextPrimary),
                        )
                    }
                }

                Text(
                    text = "Samsung Health, Google Fit & đồng hồ thông minh tự đồng bộ bước chân, cân nặng, bữa ăn, nước và bài tập qua Health Connect. Bật liên kết trong Samsung Health → Health Connect để dữ liệu thông suốt.",
                    style = MaterialTheme.typography.bodySmall,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (healthConnectState.availability == HealthConnectAvailability.AVAILABLE &&
                        !healthConnectState.hasAllPermissions
                    ) {
                        NeuButton(
                            text = "Cấp quyền",
                            icon = Icons.Rounded.Check,
                            accent = true,
                            modifier = Modifier.weight(1f),
                            onClick = onRequestHealthConnectPermissions,
                        )
                    } else if (healthConnectState.availability == HealthConnectAvailability.AVAILABLE) {
                        NeuButton(
                            text = if (healthConnectState.isSyncing) "Đang sync..." else "Đồng bộ ngay",
                            icon = Icons.Rounded.Sync,
                            accent = true,
                            enabled = !healthConnectState.isSyncing,
                            modifier = Modifier.weight(1f),
                            onClick = onSyncHealthConnect,
                        )
                    }

                    NeuButton(
                        text = if (healthConnectState.availability == HealthConnectAvailability.UPDATE_OR_INSTALL_REQUIRED) {
                            "Cài Health Connect"
                        } else {
                            "Mở Health Connect"
                        },
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenHealthConnectApp,
                    )
                }

                if (healthConnectState.isConnected && !healthConnectState.hasAllPermissions) {
                    NeuButton(
                        text = if (healthConnectState.isSyncing) "Đang đồng bộ..." else "Đồng bộ dữ liệu hiện có",
                        icon = Icons.Rounded.Sync,
                        enabled = !healthConnectState.isSyncing,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onSyncHealthConnect,
                    )
                }
            }
        }

        // Section 5: System Diagnostics
        SettingsSectionLabel("HỆ THỐNG")
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = NeuColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Rust Core Engine", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    text = rustCoreVersion,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = NeuColors.EmeraldDark,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsSectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            color = NeuColors.TextMuted,
            fontWeight = FontWeight.Bold,
        ),
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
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
