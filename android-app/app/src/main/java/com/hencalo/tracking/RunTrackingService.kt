package com.hencalo.tracking

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.hencalo.MainActivity
import com.hencalo.R
import com.hencalo.core.GpsPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class RunTrackingStatus {
    IDLE,
    RUNNING,
    PAUSED,
}

data class LiveRunState(
    val status: RunTrackingStatus = RunTrackingStatus.IDLE,
    val points: List<GpsPoint> = emptyList(),
    val elapsedSeconds: Int = 0,
    val liveDistanceKm: Double = 0.0,
    val currentAccuracyM: Double? = null,
    val userWeightKg: Double = 65.0,
) {
    val livePaceSecPerKm: Int
        get() = if (liveDistanceKm >= 0.03 && elapsedSeconds > 0) {
            (elapsedSeconds / liveDistanceKm).roundToInt().coerceIn(120, 1800)
        } else {
            0
        }

    val liveEstimatedCalories: Int
        get() = if (liveDistanceKm > 0.01) {
            // Lightweight live estimate (~1.036 kcal * weightKg * km); final ACSM value comes from Rust analyzeRunTrack
            (liveDistanceKm * userWeightKg * 1.036).roundToInt()
        } else {
            0
        }
}

object RunTrackingStateHolder {
    private val _state = MutableStateFlow(LiveRunState())
    val state: StateFlow<LiveRunState> = _state.asStateFlow()

    fun startSession(weightKg: Double) {
        _state.value = LiveRunState(
            status = RunTrackingStatus.RUNNING,
            points = emptyList(),
            elapsedSeconds = 0,
            liveDistanceKm = 0.0,
            currentAccuracyM = null,
            userWeightKg = weightKg.coerceIn(30.0, 220.0),
        )
    }

    fun pauseSession() {
        _state.update {
            if (it.status == RunTrackingStatus.RUNNING) it.copy(status = RunTrackingStatus.PAUSED) else it
        }
    }

    fun resumeSession() {
        _state.update {
            if (it.status == RunTrackingStatus.PAUSED) it.copy(status = RunTrackingStatus.RUNNING) else it
        }
    }

    fun tickSecond() {
        _state.update {
            if (it.status == RunTrackingStatus.RUNNING) {
                it.copy(elapsedSeconds = it.elapsedSeconds + 1)
            } else {
                it
            }
        }
    }

    fun appendLocation(location: Location) {
        _state.update { current ->
            if (current.status != RunTrackingStatus.RUNNING) return@update current
            val accuracy = location.accuracy.toDouble()
            val newPoint = GpsPoint(
                latitude = location.latitude,
                longitude = location.longitude,
                altitudeM = if (location.hasAltitude()) location.altitude else 0.0,
                accuracyM = accuracy,
                timestampMs = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
            )
            // Keep raw points for Rust analyzeRunTrack, but filter spikes for smooth live distance display
            val updatedPoints = current.points + newPoint
            val addedKm = if (accuracy <= 35.0 && current.points.isNotEmpty()) {
                val prev = current.points.last()
                val distM = haversineMeters(prev.latitude, prev.longitude, newPoint.latitude, newPoint.longitude)
                val dtSec = ((newPoint.timestampMs - prev.timestampMs) / 1000.0).coerceAtLeast(0.5)
                val speedMs = distM / dtSec
                if (distM in 2.0..120.0 && speedMs <= 12.0) distM / 1000.0 else 0.0
            } else {
                0.0
            }
            current.copy(
                points = updatedPoints,
                liveDistanceKm = current.liveDistanceKm + addedKm,
                currentAccuracyM = accuracy,
            )
        }
    }

    fun snapshotAndReset(): LiveRunState {
        val snap = _state.value
        _state.value = LiveRunState()
        return snap
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}

class RunTrackingService : Service() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null
    private var isLocationActive = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { loc ->
                RunTrackingStateHolder.appendLocation(loc)
            }
            updateNotification()
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val weightKg = intent.getDoubleExtra(EXTRA_WEIGHT_KG, 65.0)
                RunTrackingStateHolder.startSession(weightKg)
                startForegroundCompat()
                startLocationUpdates()
                startTimer()
            }
            ACTION_PAUSE -> {
                RunTrackingStateHolder.pauseSession()
                stopLocationUpdates()
                updateNotification()
            }
            ACTION_RESUME -> {
                RunTrackingStateHolder.resumeSession()
                startLocationUpdates()
                updateNotification()
            }
            ACTION_STOP -> {
                stopLocationUpdates()
                timerJob?.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopLocationUpdates()
        timerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (isLocationActive) return
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L)
            .setMinUpdateIntervalMillis(1000L)
            .setMinUpdateDistanceMeters(3f)
            .build()
        runCatching {
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper(),
            )
            isLocationActive = true
        }
    }

    private fun stopLocationUpdates() {
        if (!isLocationActive) return
        runCatching { fusedLocationClient.removeLocationUpdates(locationCallback) }
        isLocationActive = false
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                if (RunTrackingStateHolder.state.value.status == RunTrackingStatus.RUNNING) {
                    RunTrackingStateHolder.tickSecond()
                    if (RunTrackingStateHolder.state.value.elapsedSeconds % 5 == 0) {
                        updateNotification()
                    }
                }
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "HenCalo GPS Run Tracking",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Theo dõi quãng đường và pace khi chạy bộ nền"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val s = RunTrackingStateHolder.state.value
        val statusText = if (s.status == RunTrackingStatus.PAUSED) "Đang tạm dừng" else "Đang chạy bộ"
        val distStr = String.format(Locale.US, "%.2f km", s.liveDistanceKm)
        val timeStr = formatDuration(s.elapsedSeconds)

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("HenCalo • $statusText")
            .setContentText("$distStr  •  $timeStr  •  ~${s.liveEstimatedCalories} kcal")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    companion object {
        private const val CHANNEL_ID = "hencalo_run_tracking"
        private const val NOTIFICATION_ID = 3001
        private const val EXTRA_WEIGHT_KG = "extra_weight_kg"

        const val ACTION_START = "com.hencalo.tracking.ACTION_START"
        const val ACTION_PAUSE = "com.hencalo.tracking.ACTION_PAUSE"
        const val ACTION_RESUME = "com.hencalo.tracking.ACTION_RESUME"
        const val ACTION_STOP = "com.hencalo.tracking.ACTION_STOP"

        fun sendCommand(context: Context, action: String, weightKg: Double = 65.0) {
            val intent = Intent(context, RunTrackingService::class.java).apply {
                this.action = action
                putExtra(EXTRA_WEIGHT_KG, weightKg)
            }
            if (action == ACTION_START && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun formatDuration(totalSec: Int): String {
            val hrs = totalSec / 3600
            val mins = (totalSec % 3600) / 60
            val secs = totalSec % 60
            return if (hrs > 0) {
                String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
            } else {
                String.format(Locale.US, "%02d:%02d", mins, secs)
            }
        }

        fun formatPace(secPerKm: Int): String {
            if (secPerKm <= 0) return "--'--\""
            val mins = secPerKm / 60
            val secs = secPerKm % 60
            return String.format(Locale.US, "%d'%02d\"", mins, secs)
        }
    }
}
