package com.hencalo.ui.workout

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hencalo.core.ActivityType
import com.hencalo.core.GpsPoint
import com.hencalo.data.local.RunSessionEntity
import com.hencalo.data.remote.AiWorkoutPlan
import com.hencalo.data.remote.WorkoutExercise
import com.hencalo.data.repository.CompletedRunRecord
import com.hencalo.data.repository.toDisplayLabel
import com.hencalo.tracking.LiveRunState
import com.hencalo.tracking.RunTrackingService
import com.hencalo.tracking.RunTrackingStateHolder
import com.hencalo.tracking.RunTrackingStatus
import com.hencalo.ui.WorkoutCoachUiState
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuChip
import com.hencalo.ui.theme.NeuColors
import com.hencalo.ui.theme.NeuIconButton
import com.hencalo.ui.theme.NeuTextField
import com.hencalo.ui.theme.neuInset
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import java.io.File
import com.hencalo.data.remote.FamilyMember
import com.hencalo.ui.family.FamilyMemberSyncPicker
import java.util.Locale

private enum class WorkoutMode { GPS_RUN, AI_COACH }

@Composable
fun WorkoutScreen(
    userWeightKg: Double,
    liveRunState: LiveRunState,
    recentRuns: List<RunSessionEntity>,
    lastCompletedRun: CompletedRunRecord?,
    coachState: WorkoutCoachUiState,
    familyOtherMembers: List<FamilyMember>,
    onFinishGpsRun: (List<GpsPoint>, Int, List<String>) -> Unit,
    onDismissCompletedRun: () -> Unit,
    onDeleteRunSession: (Long) -> Unit,
    onLogQuickWorkout: (ActivityType, Int, List<String>) -> Unit,
    onGenerateWorkoutPlan: (String, String, Int, String) -> Unit,
    onIncrementExerciseSet: (Int, Int) -> Unit,
    onCompleteAiWorkout: (Int, List<String>) -> Unit,
    onClearWorkoutPlan: () -> Unit,
) {
    var mode by remember { mutableStateOf(WorkoutMode.GPS_RUN) }
    var showQuickMetDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuColors.Background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header + Quick MET Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Workout", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "GPS chạy bộ ngoài trời & AI Workout Coach",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                NeuChip(
                    label = "+ Ghi MET",
                    selected = false,
                    accentColor = NeuColors.EmeraldDark,
                    onClick = { showQuickMetDialog = true },
                )
            }
        }

        // Clean 2-mode Segmented Toggle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NeuChip(
                    label = "GPS Run",
                    selected = mode == WorkoutMode.GPS_RUN,
                    accentColor = NeuColors.EmeraldDark,
                    onClick = { mode = WorkoutMode.GPS_RUN },
                    modifier = Modifier.weight(1f),
                )
                NeuChip(
                    label = "AI Coach",
                    selected = mode == WorkoutMode.AI_COACH,
                    accentColor = NeuColors.EmeraldDark,
                    onClick = { mode = WorkoutMode.AI_COACH },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        when (mode) {
            WorkoutMode.GPS_RUN -> {
                item {
                    GpsRunTrackerCard(
                        userWeightKg = userWeightKg,
                        liveRunState = liveRunState,
                        familyOtherMembers = familyOtherMembers,
                        onFinishGpsRun = onFinishGpsRun,
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Lịch sử GPS Run", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${recentRuns.size} buổi",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                item {
                    NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                        if (recentRuns.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Chưa có buổi chạy GPS nào", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Nhấn Bắt đầu chạy để ghi lộ trình OpenStreetMap & tính Calories bằng Rust Core.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                recentRuns.forEachIndexed { index, run ->
                                    RunHistoryRow(
                                        run = run,
                                        onDelete = { onDeleteRunSession(run.id) },
                                    )
                                    if (index < recentRuns.lastIndex) {
                                        HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            WorkoutMode.AI_COACH -> {
                item {
                    AiWorkoutCoachSection(
                        coachState = coachState,
                        familyOtherMembers = familyOtherMembers,
                        onGenerate = onGenerateWorkoutPlan,
                        onIncrementSet = onIncrementExerciseSet,
                        onCompleteWorkout = onCompleteAiWorkout,
                        onClearPlan = onClearWorkoutPlan,
                    )
                }
            }
        }
    }

    if (lastCompletedRun != null) {
        RunSummaryDialog(
            record = lastCompletedRun,
            onDismiss = onDismissCompletedRun,
        )
    }

    if (showQuickMetDialog) {
        QuickMetWorkoutDialog(
            familyOtherMembers = familyOtherMembers,
            onDismiss = { showQuickMetDialog = false },
            onConfirm = { type, minutes, selectedUids ->
                onLogQuickWorkout(type, minutes, selectedUids)
                showQuickMetDialog = false
            },
        )
    }
}

@Composable
private fun GpsRunTrackerCard(
    userWeightKg: Double,
    liveRunState: LiveRunState,
    familyOtherMembers: List<FamilyMember>,
    onFinishGpsRun: (List<GpsPoint>, Int, List<String>) -> Unit,
) {
    val context = LocalContext.current
    var selectedRunFamilyUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var recenterSignal by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val fine = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = fine || coarse
        if (hasLocationPermission) {
            RunTrackingService.sendCommand(context, RunTrackingService.ACTION_START, userWeightKg)
        }
    }

    NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.DirectionsRun,
                        contentDescription = null,
                        tint = NeuColors.EmeraldDark,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("OpenStreetMap GPS", style = MaterialTheme.typography.titleSmall)
                }
                val badgeText = when (liveRunState.status) {
                    RunTrackingStatus.IDLE -> "Sẵn sàng"
                    RunTrackingStatus.RUNNING -> liveRunState.currentAccuracyM?.let {
                        "GPS ±${it.toInt()}m"
                    } ?: "Đang bắt GPS..."
                    RunTrackingStatus.PAUSED -> "Đang tạm dừng"
                }
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (liveRunState.status == RunTrackingStatus.RUNNING) NeuColors.EmeraldDark else NeuColors.TextMuted,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }

            // Embedded OpenStreetMap View
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .neuInset(cornerRadius = 16.dp, depth = 3.dp)
                    .clip(RoundedCornerShape(16.dp)),
            ) {
                OsmRunMapView(
                    points = liveRunState.points,
                    recenterSignal = recenterSignal,
                    modifier = Modifier.fillMaxSize(),
                )

                NeuIconButton(
                    icon = Icons.Rounded.MyLocation,
                    contentDescription = "Căn giữa vị trí",
                    size = 38.dp,
                    onClick = { recenterSignal++ },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                )
            }

            // Live 4-Metric Telemetry Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TelemetryColumn(
                    label = "Quãng đường",
                    value = String.format(Locale.US, "%.2f km", liveRunState.liveDistanceKm),
                    modifier = Modifier.weight(1f),
                )
                TelemetryColumn(
                    label = "Thời gian",
                    value = RunTrackingService.formatDuration(liveRunState.elapsedSeconds),
                    modifier = Modifier.weight(1f),
                )
                TelemetryColumn(
                    label = "Pace",
                    value = RunTrackingService.formatPace(liveRunState.livePaceSecPerKm),
                    modifier = Modifier.weight(1f),
                )
                TelemetryColumn(
                    label = "Burned",
                    value = "~${liveRunState.liveEstimatedCalories}",
                    valueColor = NeuColors.EmeraldDark,
                    modifier = Modifier.weight(0.9f),
                )
            }

            // Controls
            when (liveRunState.status) {
                RunTrackingStatus.IDLE -> {
                    NeuButton(
                        text = if (hasLocationPermission) "Bắt đầu chạy GPS" else "Cấp quyền GPS & Bắt đầu",
                        icon = Icons.Rounded.PlayArrow,
                        accent = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (hasLocationPermission) {
                                RunTrackingService.sendCommand(
                                    context,
                                    RunTrackingService.ACTION_START,
                                    userWeightKg,
                                )
                            } else {
                                val perms = buildList {
                                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                permissionLauncher.launch(perms.toTypedArray())
                            }
                        },
                    )
                }

                RunTrackingStatus.RUNNING -> {
                    FamilyMemberSyncPicker(
                        otherMembers = familyOtherMembers,
                        selectedUids = selectedRunFamilyUids,
                        title = "Chạy bộ cùng gia đình",
                        compact = true,
                        onToggleMember = { uid ->
                            selectedRunFamilyUids = if (uid in selectedRunFamilyUids) {
                                selectedRunFamilyUids - uid
                            } else {
                                selectedRunFamilyUids + uid
                            }
                        },
                        onToggleAll = {
                            val all = familyOtherMembers.map { it.uid }.toSet()
                            selectedRunFamilyUids = if (selectedRunFamilyUids.containsAll(all)) emptySet() else all
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NeuButton(
                            text = "Tạm dừng",
                            icon = Icons.Rounded.Pause,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                RunTrackingService.sendCommand(context, RunTrackingService.ACTION_PAUSE)
                            },
                        )
                        NeuButton(
                            text = "Kết thúc",
                            icon = Icons.Rounded.Stop,
                            accent = true,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val snap = RunTrackingStateHolder.snapshotAndReset()
                                RunTrackingService.sendCommand(context, RunTrackingService.ACTION_STOP)
                                onFinishGpsRun(snap.points, snap.elapsedSeconds, selectedRunFamilyUids.toList())
                                selectedRunFamilyUids = emptySet()
                            },
                        )
                    }
                }

                RunTrackingStatus.PAUSED -> {
                    FamilyMemberSyncPicker(
                        otherMembers = familyOtherMembers,
                        selectedUids = selectedRunFamilyUids,
                        title = "Chạy bộ cùng gia đình",
                        compact = true,
                        onToggleMember = { uid ->
                            selectedRunFamilyUids = if (uid in selectedRunFamilyUids) {
                                selectedRunFamilyUids - uid
                            } else {
                                selectedRunFamilyUids + uid
                            }
                        },
                        onToggleAll = {
                            val all = familyOtherMembers.map { it.uid }.toSet()
                            selectedRunFamilyUids = if (selectedRunFamilyUids.containsAll(all)) emptySet() else all
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NeuButton(
                            text = "Tiếp tục",
                            icon = Icons.Rounded.PlayArrow,
                            accent = true,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                RunTrackingService.sendCommand(context, RunTrackingService.ACTION_RESUME)
                            },
                        )
                        NeuButton(
                            text = "Kết thúc",
                            icon = Icons.Rounded.Stop,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val snap = RunTrackingStateHolder.snapshotAndReset()
                                RunTrackingService.sendCommand(context, RunTrackingService.ACTION_STOP)
                                onFinishGpsRun(snap.points, snap.elapsedSeconds, selectedRunFamilyUids.toList())
                                selectedRunFamilyUids = emptySet()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OsmRunMapView(
    points: List<GpsPoint>,
    recenterSignal: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember {
        val osmdroidBase = File(context.cacheDir, "osmdroid")
        val tileCache = File(osmdroidBase, "tiles")
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            osmdroidBasePath = osmdroidBase
            osmdroidTileCache = tileCache
        }
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(16.0)
            // Default view: Ho Chi Minh City center until first GPS fix arrives
            controller.setCenter(GeoPoint(10.7769, 106.7009))
        }
    }

    val polyline = remember(mapView) {
        Polyline(mapView).apply {
            outlinePaint.color = AndroidColor.parseColor("#10B981")
            outlinePaint.strokeWidth = 10f
            mapView.overlays.add(this)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { mv ->
            val geoPoints = points.map { GeoPoint(it.latitude, it.longitude) }
            polyline.setPoints(geoPoints)
            geoPoints.lastOrNull()?.let { latest ->
                if (points.size == 1 || recenterSignal > 0) {
                    mv.controller.animateTo(latest)
                }
            }
            mv.invalidate()
        },
    )
}

@Composable
private fun TelemetryColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = NeuColors.TextPrimary,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                color = valueColor,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RunHistoryRow(
    run: RunSessionEntity,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = String.format(Locale.US, "%.2f km", run.distanceKm),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "• ${run.dateKey}",
                    style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                )
            }
            Text(
                text = "${RunTrackingService.formatDuration(run.movingDurationSec)}  •  Pace ${RunTrackingService.formatPace(run.avgPaceSecPerKm)}/km  •  +${run.elevationGainM.toInt()}m",
                style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextSecondary),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${run.caloriesBurned} kcal",
                style = MaterialTheme.typography.titleSmall.copy(
                    color = NeuColors.EmeraldDark,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(Modifier.width(8.dp))
            NeuIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "Xóa buổi chạy",
                size = 32.dp,
                tint = NeuColors.TextMuted,
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun RunSummaryDialog(
    record: CompletedRunRecord,
    onDismiss: () -> Unit,
) {
    val s = record.summary
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = NeuColors.Surface,
        title = { Text("Tổng kết GPS Run (Rust Core)", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 14.dp, depth = 2.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SummaryRow("Quãng đường", String.format(Locale.US, "%.2f km", s.distanceKm))
                    SummaryRow("Thời gian di chuyển", RunTrackingService.formatDuration(s.movingDurationSec.toInt()))
                    SummaryRow("Pace trung bình", "${RunTrackingService.formatPace(s.avgPaceSecPerKm.toInt())}/km")
                    SummaryRow("Tốc độ trung bình", String.format(Locale.US, "%.1f km/h", s.avgSpeedKmh))
                    SummaryRow("Độ cao tích lũy", "+${s.elevationGainM.toInt()} m")
                    SummaryRow("ACSM Calories", "${s.caloriesBurned} kcal", highlight = true)
                }

                if (s.splits.isNotEmpty()) {
                    Text("Splits mỗi km", style = MaterialTheme.typography.labelMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        s.splits.forEach { split ->
                            SummaryRow(
                                label = "Km ${split.kmIndex}",
                                value = "${RunTrackingService.formatPace(split.paceSecPerKm.toInt())}/km",
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            NeuButton(text = "Hoàn tất", accent = true, onClick = onDismiss)
        },
    )
}

@Composable
private fun SummaryRow(label: String, value: String, highlight: Boolean = false) {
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

// ==================== AI WORKOUT COACH + INTERACTIVE TIMER ====================

@Composable
private fun AiWorkoutCoachSection(
    coachState: WorkoutCoachUiState,
    familyOtherMembers: List<FamilyMember>,
    onGenerate: (String, String, Int, String) -> Unit,
    onIncrementSet: (Int, Int) -> Unit,
    onCompleteWorkout: (Int, List<String>) -> Unit,
    onClearPlan: () -> Unit,
) {
    val goals = listOf("Cut (Giảm mỡ)", "Lean Bulk (Tăng cơ)", "5K Running", "Body Recomp")
    val locations = listOf("Home (No-Equipment)", "Gym")
    val durations = listOf(15, 30, 45)

    var selectedGoal by remember { mutableStateOf(goals.first()) }
    var selectedLocation by remember { mutableStateOf(locations.first()) }
    var selectedDuration by remember { mutableIntStateOf(30) }
    var injuryNotes by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Generator Preferences Card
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
                    Text("Tạo lịch tập cá nhân hóa", style = MaterialTheme.typography.titleSmall)
                }

                Text("Mục tiêu", style = MaterialTheme.typography.bodySmall)
                goals.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { goal ->
                            NeuChip(
                                label = goal,
                                selected = selectedGoal == goal,
                                onClick = { selectedGoal = goal },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Text("Địa điểm / Dụng cụ", style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    locations.forEach { loc ->
                        NeuChip(
                            label = loc,
                            selected = selectedLocation == loc,
                            onClick = { selectedLocation = loc },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text("Thời lượng", style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    durations.forEach { mins ->
                        NeuChip(
                            label = "$mins phút",
                            selected = selectedDuration == mins,
                            onClick = { selectedDuration = mins },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                NeuTextField(
                    value = injuryNotes,
                    onValueChange = { injuryNotes = it },
                    placeholder = "Lưu ý chấn thương / nhóm cơ muốn tập (tuỳ chọn)",
                )

                NeuButton(
                    text = if (coachState.isLoading) "Gemini đang tạo lịch tập..." else "Tạo lịch tập bằng AI",
                    icon = Icons.Rounded.FitnessCenter,
                    accent = true,
                    enabled = !coachState.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        onGenerate(selectedGoal, selectedLocation, selectedDuration, injuryNotes)
                    },
                )

                if (coachState.isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = NeuColors.Emerald,
                        )
                        Text("Đang xây dựng bài tập an toàn theo hồ sơ của bạn...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (coachState.error != null) {
                    Text(
                        text = coachState.error,
                        style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.Danger),
                    )
                }
            }
        }

        // Active Generated Workout Plan + Interactive Timer
        val plan = coachState.plan
        if (plan != null) {
            ActiveWorkoutPlanView(
                plan = plan,
                completedSets = coachState.completedSets,
                familyOtherMembers = familyOtherMembers,
                onIncrementSet = onIncrementSet,
                onCompleteWorkout = onCompleteWorkout,
                onClearPlan = onClearPlan,
            )
        }
    }
}

@Composable
private fun ActiveWorkoutPlanView(
    plan: AiWorkoutPlan,
    completedSets: Map<Int, Int>,
    familyOtherMembers: List<FamilyMember>,
    onIncrementSet: (Int, Int) -> Unit,
    onCompleteWorkout: (Int, List<String>) -> Unit,
    onClearPlan: () -> Unit,
) {
    var timerTotalSec by remember { mutableIntStateOf(45) }
    var timerRemainingSec by remember { mutableIntStateOf(45) }
    var isTimerRunning by remember { mutableStateOf(false) }
    var selectedFamilyUids by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(isTimerRunning, timerRemainingSec) {
        if (isTimerRunning && timerRemainingSec > 0) {
            delay(1000L)
            timerRemainingSec -= 1
            if (timerRemainingSec == 0) {
                isTimerRunning = false
            }
        }
    }

    val totalSetsAll = plan.exercises.sumOf { it.sets }.coerceAtLeast(1)
    val doneSetsAll = plan.exercises.mapIndexed { idx, ex ->
        (completedSets[idx] ?: 0).coerceAtMost(ex.sets)
    }.sum()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Rest / Work Interactive Countdown Timer Card
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = NeuColors.EmeraldDark,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Rest / Interval Timer", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = RunTrackingService.formatDuration(timerRemainingSec),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (timerRemainingSec == 0) NeuColors.EmeraldDark else NeuColors.TextPrimary,
                        ),
                    )
                }

                // Recessed Timer Progress Groove
                val progress = if (timerTotalSec > 0) {
                    (timerRemainingSec.toFloat() / timerTotalSec.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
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
                        val w = size.width * progress
                        if (w > 0f) {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(listOf(NeuColors.Emerald, NeuColors.EmeraldDark)),
                                size = Size(w.coerceAtLeast(size.height), size.height),
                                cornerRadius = CornerRadius(size.height / 2, size.height / 2),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(30, 45, 60, 90).forEach { sec ->
                        NeuChip(
                            label = "${sec}s",
                            selected = timerTotalSec == sec,
                            onClick = {
                                timerTotalSec = sec
                                timerRemainingSec = sec
                                isTimerRunning = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NeuButton(
                        text = if (isTimerRunning) "Tạm dừng" else "Đếm ngược",
                        icon = if (isTimerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        accent = !isTimerRunning,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (timerRemainingSec == 0) timerRemainingSec = timerTotalSec
                            isTimerRunning = !isTimerRunning
                        },
                    )
                    NeuButton(
                        text = "Reset",
                        icon = Icons.Rounded.Refresh,
                        modifier = Modifier.weight(0.75f),
                        onClick = {
                            isTimerRunning = false
                            timerRemainingSec = timerTotalSec
                        },
                    )
                }
            }
        }

        // Exercise Checklist Card (Astryx Rule: single clean surface + hairline dividers)
        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(plan.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${plan.estimatedMinutes} phút • Đã tập $doneSetsAll / $totalSetsAll sets",
                            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.EmeraldDark),
                        )
                    }
                    NeuIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = "Đóng lịch tập",
                        size = 34.dp,
                        tint = NeuColors.TextMuted,
                        onClick = onClearPlan,
                    )
                }

                if (plan.coachTip.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neuInset(cornerRadius = 12.dp, depth = 2.dp)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "Tip: ${plan.coachTip}",
                            style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextPrimary),
                        )
                    }
                }

                HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

                plan.exercises.forEachIndexed { index, exercise ->
                    val done = (completedSets[index] ?: 0).coerceAtMost(exercise.sets)
                    ExerciseChecklistRow(
                        exercise = exercise,
                        completedSets = done,
                        onToggleSet = { onIncrementSet(index, exercise.sets) },
                        onStartRest = { restSec ->
                            timerTotalSec = restSec
                            timerRemainingSec = restSec
                            isTimerRunning = true
                        },
                    )
                    if (index < plan.exercises.lastIndex) {
                        HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)
                    }
                }

                HorizontalDivider(color = NeuColors.Divider, thickness = 1.dp)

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

                NeuButton(
                    text = if (selectedFamilyUids.isNotEmpty()) {
                        "Hoàn thành & Sync (${selectedFamilyUids.size + 1} người)"
                    } else {
                        "Hoàn thành & Log Calories (${plan.estimatedMinutes}p)"
                    },
                    icon = Icons.Rounded.Check,
                    accent = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onCompleteWorkout(plan.estimatedMinutes, selectedFamilyUids.toList()) },
                )
            }
        }
    }
}

@Composable
private fun ExerciseChecklistRow(
    exercise: WorkoutExercise,
    completedSets: Int,
    onToggleSet: () -> Unit,
    onStartRest: (Int) -> Unit,
) {
    val isAllDone = completedSets >= exercise.sets
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleSet)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isAllDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isAllDone) NeuColors.Emerald else NeuColors.TextMuted,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = if (isAllDone) NeuColors.TextSecondary else NeuColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = "${exercise.sets} sets × ${exercise.repsOrDuration}" +
                        if (exercise.muscleGroup.isNotBlank()) " • ${exercise.muscleGroup}" else "",
                    style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextSecondary),
                )
                if (exercise.note.isNotBlank()) {
                    Text(
                        text = exercise.note,
                        style = MaterialTheme.typography.bodySmall.copy(color = NeuColors.TextMuted),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "$completedSets/${exercise.sets}",
                style = MaterialTheme.typography.titleSmall.copy(
                    color = if (isAllDone) NeuColors.EmeraldDark else NeuColors.TextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
            Text(
                text = "Nghỉ ${exercise.restSeconds}s",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = NeuColors.EmeraldDark,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onStartRest(exercise.restSeconds) }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun QuickMetWorkoutDialog(
    familyOtherMembers: List<FamilyMember>,
    onDismiss: () -> Unit,
    onConfirm: (ActivityType, Int, List<String>) -> Unit,
) {
    var selectedType by remember { mutableStateOf(ActivityType.WEIGHT_TRAINING) }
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
                    ActivityType.YOGA,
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
