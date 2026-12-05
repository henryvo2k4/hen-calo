package com.hencalo.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hencalo.core.ConfidenceLevel
import com.hencalo.data.local.MealSlot
import com.hencalo.data.remote.FamilyMember
import com.hencalo.ui.EditableScannedItem
import com.hencalo.ui.ScannerUiState
import com.hencalo.ui.family.FamilyMemberSyncPicker
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.neuInset
import com.hencalo.ui.theme.neuRaised
import java.util.concurrent.Executors

@Composable
fun AiFoodScannerScreen(
    scannerState: ScannerUiState,
    hasApiKey: Boolean,
    familyOtherMembers: List<FamilyMember>,
    onAnalyzePhoto: (ByteArray) -> Unit,
    onUpdateMultiplier: (Int, Double) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onSelectMealSlot: (MealSlot) -> Unit,
    onToggleFamilyMember: (String) -> Unit,
    onToggleAllFamilyMembers: () -> Unit,
    onSaveMeal: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null && bytes.isNotEmpty()) {
                onAnalyzePhoto(bytes)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background),
    ) {
        when (scannerState) {
            is ScannerUiState.Idle -> {
                CaptureModeContent(
                    hasApiKey = hasApiKey,
                    hasCameraPermission = hasCameraPermission,
                    onRequestCameraPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onOpenGallery = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPhotoCaptured = onAnalyzePhoto,
                    onOpenSettings = onOpenSettings,
                )
            }

            is ScannerUiState.Analyzing -> {
                AnalyzingModeContent(previewBytes = scannerState.previewBytes)
            }

            is ScannerUiState.Error -> {
                ErrorModeContent(
                    message = scannerState.message,
                    previewBytes = scannerState.previewBytes,
                    onRetry = {
                        if (scannerState.previewBytes != null) {
                            onAnalyzePhoto(scannerState.previewBytes)
                        } else {
                            onReset()
                        }
                    },
                    onReset = onReset,
                    onOpenSettings = onOpenSettings,
                )
            }

            is ScannerUiState.Review -> {
                ReviewModeContent(
                    state = scannerState,
                    familyOtherMembers = familyOtherMembers,
                    onUpdateMultiplier = onUpdateMultiplier,
                    onRemoveItem = onRemoveItem,
                    onSelectMealSlot = onSelectMealSlot,
                    onToggleFamilyMember = onToggleFamilyMember,
                    onToggleAllFamilyMembers = onToggleAllFamilyMembers,
                    onSaveMeal = onSaveMeal,
                    onRetake = onReset,
                )
            }
        }
    }
}

@Composable
private fun CaptureModeContent(
    hasApiKey: Boolean,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onOpenGallery: () -> Unit,
    onPhotoCaptured: (ByteArray) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    var isCapturing by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("AI Food Scanner", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Chụp hình bữa ăn — Rust nén siêu nhẹ và Gemini Vision AI nhận diện từng món & Calories.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (!hasApiKey) {
            NeuCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(14.dp),
                onClick = onOpenSettings,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = NeuColors.Warning,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Bản build chưa có Gemini API Key nội bộ — kiểm tra trong Settings.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = NeuColors.Warning,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }

        // Camera Viewfinder inside sculpted Neumorphic frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .neuRaised(cornerRadius = 28.dp, elevation = 8.dp, blurRadius = 14.dp)
                .padding(10.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(NeuColors.SurfaceInset),
            contentAlignment = Alignment.Center,
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener(
                            {
                                val cameraProvider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                runCatching {
                                    cameraProvider.unbindAll()
                                    cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageCapture,
                                    )
                                }
                            },
                            ContextCompat.getMainExecutor(ctx),
                        )
                        previewView
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = NeuColors.Emerald,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        "Cần quyền Camera để chụp bữa ăn",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Bạn cũng có thể chọn ảnh có sẵn từ Gallery bên dưới.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    NeuButton(
                        text = "Cấp quyền Camera",
                        accent = true,
                        onClick = onRequestCameraPermission,
                    )
                }
            }
        }

        // Bottom Controls: Gallery + Big Shutter Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NeuButton(
                text = "Gallery",
                icon = Icons.Rounded.PhotoLibrary,
                onClick = onOpenGallery,
            )

            NeuIconButton(
                icon = Icons.Rounded.CameraAlt,
                contentDescription = "Chụp ảnh bữa ăn",
                size = 72.dp,
                accent = true,
                onClick = {
                    if (!hasCameraPermission) {
                        onRequestCameraPermission()
                        return@NeuIconButton
                    }
                    if (isCapturing) return@NeuIconButton
                    isCapturing = true
                    imageCapture.takePicture(
                        cameraExecutor,
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val bytes = imageProxyToBytes(image)
                                image.close()
                                ContextCompat.getMainExecutor(context).execute {
                                    isCapturing = false
                                    if (bytes != null) onPhotoCaptured(bytes)
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                ContextCompat.getMainExecutor(context).execute {
                                    isCapturing = false
                                }
                            }
                        },
                    )
                },
            )

            Spacer(Modifier.width(72.dp))
        }
    }
}

private fun imageProxyToBytes(image: ImageProxy): ByteArray? {
    val buffer = image.planes.firstOrNull()?.buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    return bytes
}

@Composable
private fun AnalyzingModeContent(previewBytes: ByteArray) {
    val bitmap = remember(previewBytes) {
        BitmapFactory.decodeByteArray(previewBytes, 0, previewBytes.size)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Ảnh bữa ăn",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(18.dp)),
                    )
                }
                CircularProgressIndicator(color = NeuColors.Emerald, strokeWidth = 3.dp)
                Text("AI đang phân tích bữa ăn...", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Rust Core đã nén tối ưu ảnh -> Gemini Vision AI đang nhận diện từng món & ước lượng Macro.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun ErrorModeContent(
    message: String,
    previewBytes: ByteArray?,
    onRetry: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NeuCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = NeuColors.Warning,
                    modifier = Modifier.size(44.dp),
                )
                Text("Chưa phân tích được ảnh", style = MaterialTheme.typography.titleMedium)
                Text(message, style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NeuButton(
                        text = "Chụp lại",
                        icon = Icons.Rounded.Refresh,
                        onClick = onReset,
                        modifier = Modifier.weight(1f),
                    )
                    if (previewBytes != null) {
                        NeuButton(
                            text = "Thử lại",
                            accent = true,
                            onClick = onRetry,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                NeuButton(
                    text = "Mở Settings kiểm tra API Key",
                    icon = Icons.Rounded.Key,
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ReviewModeContent(
    state: ScannerUiState.Review,
    familyOtherMembers: List<FamilyMember>,
    onUpdateMultiplier: (Int, Double) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onSelectMealSlot: (MealSlot) -> Unit,
    onToggleFamilyMember: (String) -> Unit,
    onToggleAllFamilyMembers: () -> Unit,
    onSaveMeal: () -> Unit,
    onRetake: () -> Unit,
) {
    val bitmap = remember(state.previewBytes) {
        BitmapFactory.decodeByteArray(state.previewBytes, 0, state.previewBytes.size)
    }

    val totalCal = state.items.sumOf { it.scaledItem.calories.toInt() }
    val totalP = state.items.sumOf { it.scaledItem.proteinG }
    val totalC = state.items.sumOf { it.scaledItem.carbsG }
    val totalF = state.items.sumOf { it.scaledItem.fatG }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header + Photo Thumbnail + Totals
        item {
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = state.mealTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(state.mealTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "$totalCal kcal",
                                style = MaterialTheme.typography.headlineSmall.copy(color = NeuColors.EmeraldDark),
                            )
                            Text(
                                text = "P ${totalP.toInt()}g  •  C ${totalC.toInt()}g  •  F ${totalF.toInt()}g",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }

                    // Coach note
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = NeuColors.EmeraldDark,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = state.coachNote,
                            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextPrimary),
                        )
                    }

                    // Rust validation warnings (if any)
                    state.validationWarnings.forEach { warn ->
                        Text(
                            text = "Rust Check: $warn",
                            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Warning),
                        )
                    }
                }
            }
        }

        // Meal Slot Selector
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MealSlot.entries.forEach { slot ->
                    NeuChip(
                        label = slot.label.removePrefix("Bữa "),
                        selected = state.selectedSlot == slot,
                        onClick = { onSelectMealSlot(slot) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            Text(
                "Tinh chỉnh khẩu phần từng món (Portion Check)",
                style = MaterialTheme.typography.titleSmall,
            )
        }

        if (state.items.isEmpty()) {
            item {
                NeuCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Không phát hiện món ăn nào trong ảnh. Hãy thử chụp lại rõ hơn hoặc thêm thủ công ở tab Food DB.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            items(state.items, key = { it.id }) { editable ->
                ScannedFoodItemCard(
                    editable = editable,
                    onMultiplierChange = { m -> onUpdateMultiplier(editable.id, m) },
                    onRemove = { onRemoveItem(editable.id) },
                )
            }
        }

        // Family Shared Meal Picker (auto-hidden if solo user)
        if (familyOtherMembers.isNotEmpty()) {
            item {
                FamilyMemberSyncPicker(
                    otherMembers = familyOtherMembers,
                    selectedUids = state.selectedFamilyUids,
                    title = "Ăn cùng gia đình (Đồng bộ ảnh & Macro)",
                    subtitle = "Thành viên được chọn sẽ tự nhận bữa ăn này và hình ảnh trên máy họ mà không cần chụp lại.",
                    onToggleMember = onToggleFamilyMember,
                    onToggleAll = onToggleAllFamilyMembers,
                )
            }
        }

        // Save / Retake buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NeuButton(
                    text = "Chụp lại",
                    icon = Icons.Rounded.Refresh,
                    onClick = onRetake,
                    modifier = Modifier.weight(0.85f),
                )
                NeuButton(
                    text = if (state.selectedFamilyUids.isNotEmpty()) {
                        "Lưu & Sync (${state.selectedFamilyUids.size + 1})"
                    } else {
                        "Lưu bữa ăn"
                    },
                    icon = Icons.Rounded.Check,
                    accent = true,
                    enabled = state.items.isNotEmpty(),
                    onClick = onSaveMeal,
                    modifier = Modifier.weight(1.25f),
                )
            }
        }
    }
}

@Composable
private fun ScannedFoodItemCard(
    editable: EditableScannedItem,
    onMultiplierChange: (Double) -> Unit,
    onRemove: () -> Unit,
) {
    val item = editable.scaledItem
    val confidenceText = when (item.confidence) {
        ConfidenceLevel.HIGH -> "High"
        ConfidenceLevel.MEDIUM -> "Medium"
        ConfidenceLevel.LOW -> "Low"
    }
    val confidenceColor = when (item.confidence) {
        ConfidenceLevel.HIGH -> NeuColors.EmeraldDark
        ConfidenceLevel.MEDIUM -> NeuColors.Carbs
        ConfidenceLevel.LOW -> NeuColors.Warning
    }

    NeuCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = confidenceText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = confidenceColor,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    Text(
                        text = "${item.portionDescription} • ~${item.estimatedGrams}g",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${item.calories} kcal",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = NeuColors.EmeraldDark,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    NeuIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Bỏ món",
                        size = 30.dp,
                        tint = NeuColors.TextMuted,
                        onClick = onRemove,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Protein ${item.proteinG}g", style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Protein, fontWeight = FontWeight.SemiBold))
                Text("Carbs ${item.carbsG}g", style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Carbs, fontWeight = FontWeight.SemiBold))
                Text("Fat ${item.fatG}g", style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Fat, fontWeight = FontWeight.SemiBold))
            }

            // Portion multiplier slider (Rust scaleFoodItem)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${String.format("%.1f", editable.multiplier)}x",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = NeuColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.width(36.dp),
                )
                Slider(
                    value = editable.multiplier.toFloat(),
                    onValueChange = { onMultiplierChange(it.toDouble()) },
                    valueRange = 0.5f..2.0f,
                    steps = 14,
                    colors = SliderDefaults.colors(
                        thumbColor = NeuColors.Emerald,
                        activeTrackColor = NeuColors.Emerald,
                        inactiveTrackColor = NeuColors.ShadowDark,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
