package com.example.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.notification.ParkingNotificationHelper
import com.example.ui.i18n.getAppStrings
import com.example.ui.i18n.localizeSpotName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ParkingRadarService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val action = intent.action
        if (action == ACTION_STOP_RADAR) {
            setRunning(false)
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Throwable) {}
            stopSelf()
            return START_NOT_STICKY
        }

        if (!hasLocationPermission(this)) {
            Log.w(TAG, "ParkingRadarService started without location permissions; stopping service cleanly.")
            setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val strings = getAppStrings()
        val distanceText = intent.getStringExtra("distance_text") ?: strings.notificationTrackingDistance
        val spotName = intent.getStringExtra("spot_name") ?: strings.parkedVehicle

        val notification = buildForegroundNotification(spotName, distanceText)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    ParkingNotificationHelper.NOTIFICATION_ID_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(ParkingNotificationHelper.NOTIFICATION_ID_SERVICE, notification)
            }
            setRunning(true)
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to promote ParkingRadarService to foreground: ${e.message}")
            setRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        setRunning(false)
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {}
        super.onDestroy()
    }

    private fun buildForegroundNotification(spotName: String, distanceText: String): Notification {
        val strings = getAppStrings()
        val displaySpotName = localizeSpotName(spotName, strings)
        val title = String.format(strings.notificationActiveCompass, displaySpotName)

        val contentIntent = Intent(this, MainActivity::class.java).apply {
            putExtra("action", "open_radar")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ParkingRadarService::class.java).apply {
            action = ACTION_STOP_RADAR
        }
        val pendingStopIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ParkingNotificationHelper.CHANNEL_RADAR_SERVICE)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentText("$title • $distanceText")
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, strings.notificationStopGuidance, pendingStopIntent)
            .build()
    }

    companion object {
        private const val TAG = "ParkingRadarService"
        const val ACTION_START_RADAR = "com.example.autopark.START_RADAR"
        const val ACTION_STOP_RADAR = "com.example.autopark.STOP_RADAR"

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()

        @Volatile
        var isRunning: Boolean = false
            private set

        private fun setRunning(running: Boolean) {
            isRunning = running
            _isRunningFlow.value = running
        }

        private fun hasLocationPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        }

        fun start(context: Context, spotName: String, distanceText: String): Boolean {
            if (!hasLocationPermission(context)) {
                Log.w(TAG, "Skipping ParkingRadarService.start: location permission not granted.")
                setRunning(false)
                return false
            }
            val intent = Intent(context, ParkingRadarService::class.java).apply {
                action = ACTION_START_RADAR
                putExtra("spot_name", spotName)
                putExtra("distance_text", distanceText)
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Throwable) {
                Log.w(TAG, "Could not start ParkingRadarService: ${e.message}")
                setRunning(false)
                false
            }
        }

        fun stop(context: Context) {
            setRunning(false)
            try {
                context.stopService(Intent(context, ParkingRadarService::class.java))
            } catch (e: Throwable) {
                Log.d(TAG, "ParkingRadarService stop ignored: ${e.message}")
            }
        }
    }
}
