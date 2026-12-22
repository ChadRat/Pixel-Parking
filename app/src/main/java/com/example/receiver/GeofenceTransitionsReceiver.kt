package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.geofence.GeofenceManager
import com.google.android.gms.location.ActivityRecognitionResult
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.LocationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pure Activity-Transition Receiver for Walk Away Auto-Parking (ZERO geofencing).
 *
 * Handles:
 * 1. Hardware-DSP Activity Transitions (IN_VEHICLE, STILL, WALKING, ON_FOOT, RUNNING) inside
 *    goAsync() so Android never freezes the process while capturing a single-shot car stop fix
 *    and immediately saving as soon as walking is sensed.
 * 2. 0mW PRIORITY_PASSIVE driving location piggyback (caching underground garage entrance fixes).
 * 3. Instant developer simulations for testing Walk Away.
 * 4. Automatic cleanup if any legacy periodic ActivityRecognition or geofence PendingIntent fires.
 */
class GeofenceTransitionsReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "WalkAwayReceiver"
        private val processLock = Any()
        @Volatile
        private var isProcessing = false
        @Volatile
        private var lastAutoSaveTimestamp = 0L
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isSimulated = action == GeofenceManager.ACTION_SIMULATE_GEOFENCE_EXIT
        val isActivityTransition = action == GeofenceManager.ACTION_ACTIVITY_TRANSITION
        val isActivityUpdate = action == GeofenceManager.ACTION_ACTIVITY_UPDATE
        val isLocationUpdate = action == GeofenceManager.ACTION_LOCATION_UPDATE
        val isLegacyGeofence = action == GeofenceManager.ACTION_GEOFENCE_TRANSITION

        // Purge any stale legacy geofence from an older install and ignore it completely
        if (isLegacyGeofence) {
            GeofenceManager.removeGeofences(context)
            return
        }

        if (!isSimulated && !isActivityTransition && !isActivityUpdate && !isLocationUpdate) {
            return
        }

        if (!GeofenceManager.isWalkAwayEnabled(context) && !isSimulated) {
            return
        }

        val prefs = context.getSharedPreferences(GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)

        // 1. Handle Driving Location Breadcrumbs (only active during IN_VEHICLE; zero GPS draw when idle)
        if (isLocationUpdate && LocationResult.hasResult(intent)) {
            val result = LocationResult.extractResult(intent)
            val loc = result?.lastLocation
            if (loc != null) {
                com.example.sensor.UndergroundEntranceTracker.onLocationSample(context, loc)
                GeofenceManager.recordCarLocation(
                    context = context,
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    altitude = loc.altitude,
                    accuracy = loc.accuracy,
                    speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                    fixTimestamp = if (loc.time > 0L) loc.time else System.currentTimeMillis(),
                    feedUndergroundTracker = false
                )
            }
            return
        }

        // 2. Car Bluetooth Connection & Post-BT Save Cooldown Safeguard:
        // If phone is currently connected to car Bluetooth, or a Bluetooth disconnect entry was
        // saved within the last 60 seconds, Walk Away must not activate.
        if (!isSimulated && com.example.util.BluetoothDeviceHelper.isAnyCarBluetoothConnected(context)) {
            Log.d(TAG, "Walk Away event suppressed: phone is connected to car Bluetooth.")
            return
        }
        if (!isSimulated && GeofenceManager.isWithinBluetoothSaveCooldown(context)) {
            Log.d(TAG, "Walk Away event suppressed: within 60s cooldown after Bluetooth disconnect save.")
            return
        }

        // 3. Handle Legacy ActivityRecognition Updates (auto-cleanup if an old PendingIntent fired)
        if (isActivityUpdate && ActivityRecognitionResult.hasResult(intent)) {
            val result = ActivityRecognitionResult.extractResult(intent)
            if (result != null) {
                GeofenceManager.processActivityRecognitionResult(context, result)
            }
            GeofenceManager.registerActivityTransitions(context, highFrequencyUpdates = false)
            return
        }

        // 4. Handle Hardware-DSP Activity Transitions inside goAsync() with a brief bounded WakeLock
        // so Android Doze never suspends the background process mid-single-shot GPS capture or Walk Away save!
        if (isActivityTransition && ActivityTransitionResult.hasResult(intent)) {
            val result = ActivityTransitionResult.extractResult(intent)
            if (result != null) {
                val appContext = context.applicationContext
                val wakeLock = try {
                    val pm = appContext.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                    pm?.newWakeLock(
                        android.os.PowerManager.PARTIAL_WAKE_LOCK,
                        "PixelParking:WalkAwayTransitionWakeLock"
                    )?.apply {
                        setReferenceCounted(false)
                        acquire(8_000L)
                    }
                } catch (_: Throwable) { null }
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        withTimeoutOrNull(7_000L) {
                            GeofenceManager.processActivityTransitionResultSuspend(appContext, result)
                        }
                    } catch (e: Throwable) {
                        Log.e(TAG, "Error processing hardware ActivityTransitionResult: ${e.message}", e)
                    } finally {
                        try { if (wakeLock?.isHeld == true) wakeLock.release() } catch (_: Throwable) {}
                        try { pendingResult.finish() } catch (_: Throwable) {}
                    }
                }
            }
            return
        }

        // 5. Handle Developer Walk Away Simulation
        if (!isSimulated) return

        val now = System.currentTimeMillis()
        synchronized(processLock) {
            if (isProcessing) return
            if (now - lastAutoSaveTimestamp < 3_000L) return
            isProcessing = true
            lastAutoSaveTimestamp = now
        }

        val pendingResult = goAsync()
        try {
            val simCarLat = intent.getDoubleExtra("car_lat", 0.0)
            val simCarLng = intent.getDoubleExtra("car_lng", 0.0)
            val candidateAlt = prefs.getFloat(GeofenceManager.KEY_CAR_STOP_ALT, 0f).toDouble()
            val candidateAcc = prefs.getFloat(GeofenceManager.KEY_CAR_STOP_ACC, 10f)

            var carLat = simCarLat
            var carLng = simCarLng
            var carAlt = candidateAlt
            var carAcc = candidateAcc

            if (carLat == 0.0 && carLng == 0.0) {
                val loc = com.example.sensor.LocationHelper.lastKnownLocation
                    ?: com.example.sensor.LocationHelper.getPersistedLocation(context)
                if (loc != null && (loc.latitude != 0.0 || loc.longitude != 0.0)) {
                    carLat = loc.latitude
                    carLng = loc.longitude
                    carAlt = loc.altitude
                    carAcc = loc.accuracy
                }
            }

            GeofenceManager.enqueueAutoParkSave(
                context = context.applicationContext,
                carLat = carLat,
                carLng = carLng,
                carAlt = carAlt,
                carAcc = carAcc,
                isSimulated = true,
                walkingConfirmedAtTrigger = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enqueue simulated Walk Away save: ${e.message}", e)
        } finally {
            synchronized(processLock) {
                isProcessing = false
            }
            try { pendingResult.finish() } catch (_: Throwable) {}
        }
    }
}
