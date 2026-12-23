package com.example.geofence

import android.app.Notification
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.database.AppDatabase
import com.example.data.entity.ParkingSpot
import com.example.data.entity.isBluetoothEntry
import com.example.data.repository.ParkingRepository
import com.example.notification.ParkingNotificationHelper
import com.example.sensor.LocationHelper
import com.example.ui.i18n.getAppStrings
import com.example.util.HapticHelper
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Expedited WorkManager task that offloads database persistence, Wear OS companion sync,
 * and network-dependent Geocoder address resolution when parking is detected upon walking departure.
 *
 * CRITICAL RELIABILITY RULES:
 * 1. Saves raw coordinates immediately to Room DB so underground / offline parking events are never lost.
 * 2. Attempts reverse geocoding with a strict timeout so hanging network calls cannot freeze execution.
 * 3. Complies with modern Android background restrictions without holding manual WakeLocks in BroadcastReceivers.
 */
class GeofenceAutoParkWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "GeofenceAutoParkWorker"
        const val KEY_CAR_LAT = "car_lat"
        const val KEY_CAR_LNG = "car_lng"
        const val KEY_CAR_ALT = "car_alt"
        const val KEY_CAR_ACC = "car_acc"
        const val KEY_IS_SIMULATED = "is_simulated"
        const val KEY_WALKING_CONFIRMED_AT_TRIGGER = "walking_confirmed_at_trigger"
        const val KEY_UNDERGROUND_FALLBACK_ACTIVE = "underground_fallback_active"
        const val KEY_UNDERGROUND_ORIGINAL_ACC = "underground_original_acc"
        const val KEY_UNDERGROUND_FALLBACK_ACC = "underground_fallback_acc"
        const val KEY_TRIGGER_TIME_MS = "trigger_time_ms"
        private const val EXPEDITED_NOTIFICATION_ID = 2001
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        ParkingNotificationHelper.createNotificationChannels(context)
        val strings = context.getAppStrings()
        val notification: Notification = NotificationCompat.Builder(context, ParkingNotificationHelper.CHANNEL_PARKING_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_car)
            .setContentText(strings.recordingGps)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
        return ForegroundInfo(EXPEDITED_NOTIFICATION_ID, notification)
    }

    private fun clearFailedTriggerLockout(prefs: android.content.SharedPreferences, triggerTimeMs: Long) {
        val lastAutoSave = prefs.getLong(GeofenceManager.KEY_LAST_AUTO_SAVE_TIME, 0L)
        if (triggerTimeMs > 0L && kotlin.math.abs(lastAutoSave - triggerTimeMs) <= 5_000L) {
            prefs.edit().remove(GeofenceManager.KEY_LAST_AUTO_SAVE_TIME).apply()
        }
        GeofenceManager.syncAdaptivePowerTier(context, forceHighPrecision = false)
    }

    override suspend fun doWork(): Result {
        val prefs = context.getSharedPreferences(GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)
        val triggerTimeMs = inputData.getLong(KEY_TRIGGER_TIME_MS, 0L)
        val isGeofenceEnabled = prefs.getBoolean(
            GeofenceManager.KEY_GEOFENCE_ENABLED,
            GeofenceManager.DEFAULT_GEOFENCE_ENABLED
        )
        val isSimulated = inputData.getBoolean(KEY_IS_SIMULATED, false)
        if (!isGeofenceEnabled && !isSimulated) {
            Log.d(TAG, "Geofence auto-park is disabled in settings. Skipping auto-save.")
            return Result.success()
        }
        if (!isSimulated && GeofenceManager.isWalkAwaySaveSuppressedByBluetooth(context)) {
            Log.d(TAG, "Walk Away auto-save suppressed: parked session already saved by Bluetooth disconnect.")
            GeofenceManager.clearGpsBuffer(context)
            GeofenceManager.clearCandidateParkingState(context)
            return Result.success()
        }

        // 1. Resolve candidate car coordinates (persisted in SharedPreferences)
        var carLat = inputData.getDouble(KEY_CAR_LAT, 0.0)
        var carLng = inputData.getDouble(KEY_CAR_LNG, 0.0)
        var carAlt = inputData.getDouble(KEY_CAR_ALT, 0.0)
        var carAcc = inputData.getFloat(KEY_CAR_ACC, 10f)

        if (carLat == 0.0 || carLng == 0.0) {
            val candidateLat = GeofenceManager.getExactCoordinate(prefs, GeofenceManager.KEY_CAR_STOP_LAT, 0.0)
            val candidateLng = GeofenceManager.getExactCoordinate(prefs, GeofenceManager.KEY_CAR_STOP_LNG, 0.0)
            if (candidateLat != 0.0 && candidateLng != 0.0) {
                carLat = candidateLat
                carLng = candidateLng
                carAlt = prefs.getFloat(GeofenceManager.KEY_CAR_STOP_ALT, 0f).toDouble()
                carAcc = prefs.getFloat(GeofenceManager.KEY_CAR_STOP_ACC, 10f)
            } else {
                val loc = LocationHelper.getLocationForAutoPark(context)
                    ?: LocationHelper.getCurrentLocation(context)
                if (loc != null && (loc.latitude != 0.0 || loc.longitude != 0.0)) {
                    carLat = loc.latitude
                    carLng = loc.longitude
                    carAlt = loc.altitude
                    carAcc = loc.accuracy
                } else {
                    Log.w(TAG, "No valid car location fix available for Walk Away auto-park.")
                    clearFailedTriggerLockout(prefs, triggerTimeMs)
                    return Result.failure()
                }
            }
        }

        // Coordinate Staleness & Walking Safeguard (honors walkingConfirmedAtTrigger across Doze delays)
        val walkingConfirmedAtTrigger = inputData.getBoolean(KEY_WALKING_CONFIRMED_AT_TRIGGER, false)
        if (!isSimulated) {
            val safeguardPassed = GeofenceManager.verifyPassengerDropOffSafeguard(
                context = context,
                resolvedLat = carLat,
                resolvedLng = carLng,
                walkingConfirmedAtTrigger = walkingConfirmedAtTrigger
            )
            if (!safeguardPassed) {
                Log.w(TAG, "Walk Away safeguard rejected trigger (invalid/stale coordinates or active driving speed).")
                clearFailedTriggerLockout(prefs, triggerTimeMs)
                return Result.failure()
            }
        }

        val db = AppDatabase.getDatabase(context)
        val repository = ParkingRepository(
            db.parkingSpotDao(),
            db.bluetoothCarDeviceDao()
        )
        val strings = context.getAppStrings()

        val isUndergroundFallback = inputData.getBoolean(KEY_UNDERGROUND_FALLBACK_ACTIVE, false) ||
            prefs.getBoolean(GeofenceManager.KEY_UNDERGROUND_FALLBACK_ACTIVE, false)
        val undergroundOrigAcc = inputData.getFloat(
            KEY_UNDERGROUND_ORIGINAL_ACC,
            prefs.getFloat(GeofenceManager.KEY_UNDERGROUND_ORIGINAL_ACC, 45f)
        )

        val spotNote = if (isUndergroundFallback) {
            String.format(
                strings.undergroundWalkAwayFallbackNote,
                carAcc.toInt().coerceAtLeast(1)
            )
        } else {
            strings.geofenceExitNote
        }

        // 2. CRITICAL: Save RAW COORDINATES immediately to Room Database!
        // This ensures the app saves coordinates right away even if network/underground geocoding hangs.
        val spot = ParkingSpot(
            latitude = carLat,
            longitude = carLng,
            altitude = carAlt,
            accuracyMeters = carAcc,
            address = "", // Raw coordinates saved immediately
            spotName = strings.geofenceSavedSpotDefaultName,
            floorLevel = "",
            note = spotNote,
            timestamp = System.currentTimeMillis(),
            isAutoSaved = true,
            bluetoothDeviceName = "Walk Away Detection",
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION",
            meterExpiryTimestamp = null,
            photoUri = null,
            isActive = true
        )

        val allowGeofenceAfterBt = prefs.getBoolean(GeofenceManager.KEY_DEV_ALLOW_GEOFENCE_AFTER_BT, false)
        val btWalkAwayDedupEnabled = GeofenceManager.isBluetoothWalkAwayDedupEnabled(context)
        val priorSpot = repository.getMostRecentSpotDirect()
        if (!isSimulated && btWalkAwayDedupEnabled && priorSpot != null && priorSpot.isBluetoothEntry) {
            val btAgeMs = System.currentTimeMillis() - priorSpot.timestamp
            val distToBtSpot = LocationHelper.calculateDistanceMeters(priorSpot.latitude, priorSpot.longitude, carLat, carLng)
            val withinHardDebounce = btAgeMs in -5_000L until GeofenceManager.BLUETOOTH_SAVE_WALK_AWAY_COOLDOWN_MS
            val sameParkedSession = btAgeMs in 0L until GeofenceManager.BLUETOOTH_SESSION_SUPPRESSION_MAX_MS &&
                (distToBtSpot <= GeofenceManager.SAME_PARKED_CAR_RADIUS_METERS || GeofenceManager.isAwaitingNewDriveAfterBluetoothSave(context))
            if (withinHardDebounce || sameParkedSession) {
                Log.d(
                    TAG,
                    "Skipping duplicate Walk Away save: Bluetooth spot saved ${btAgeMs / 1000}s ago (${distToBtSpot.toInt()}m away)."
                )
                GeofenceManager.clearGpsBuffer(context)
                GeofenceManager.clearCandidateParkingState(context)
                GeofenceManager.removeGeofences(context)
                return Result.success()
            }
        }
        if (!isSimulated && priorSpot != null && priorSpot.isActive && priorSpot.isAutoSaved) {
            val ageMs = System.currentTimeMillis() - priorSpot.timestamp
            val dist = LocationHelper.calculateDistanceMeters(priorSpot.latitude, priorSpot.longitude, carLat, carLng)
            if (ageMs in 0L..120_000L && dist <= 35f && (!priorSpot.isBluetoothEntry || (!allowGeofenceAfterBt && btWalkAwayDedupEnabled))) {
                Log.d(TAG, "Skipping duplicate Walk Away save (${dist.toInt()}m from spot saved ${ageMs / 1000}s ago).")
                GeofenceManager.clearGpsBuffer(context)
                GeofenceManager.clearCandidateParkingState(context)
                GeofenceManager.removeGeofences(context)
                return Result.success()
            }
        }
        val newId = repository.saveNewParkingSpot(spot, allowGeofenceAfterBt, enableBtWalkAwayDedup = btWalkAwayDedupEnabled)
        val isMergedIntoBtSpot = !allowGeofenceAfterBt && btWalkAwayDedupEnabled && (priorSpot != null && priorSpot.id == newId && priorSpot.isBluetoothEntry)
        var savedSpot = spot.copy(id = newId)
        GeofenceManager.clearGpsBuffer(context)
        com.example.sensor.UndergroundEntranceTracker.clearPendingEntrance(context)
        Log.d(TAG, "Successfully auto-saved RAW coordinates to Room DB with ID: $newId at ($carLat, $carLng) [underground=$isUndergroundFallback]")

        // 3. Network-dependent Geocoder lookup with safety timeout (so underground / offline calls never hang the worker)
        try {
            val resolvedAddress = withTimeoutOrNull(3_500L) {
                try {
                    LocationHelper.getAddressFromCoordinates(context, carLat, carLng)
                } catch (e: Exception) {
                    Log.w(TAG, "Geocoder lookup failed or offline: ${e.message}")
                    null
                }
            }
            if (!resolvedAddress.isNullOrBlank()) {
                savedSpot = savedSpot.copy(address = resolvedAddress)
                repository.updateParkingSpot(savedSpot)
                Log.d(TAG, "Updated spot $newId with resolved address: $resolvedAddress")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error in geocoder background lookup: ${e.message}")
        }

        // 4. Mark trip complete, cleanly wipe transient candidate parking state only if a new drive hasn't already started
        val currentDriveStart = prefs.getLong(GeofenceManager.KEY_DRIVE_START_TIME, 0L)
        if (triggerTimeMs <= 0L || currentDriveStart <= triggerTimeMs) {
            GeofenceManager.clearCandidateParkingState(context)
        }

        // 6. Sync active spot to Wear OS companion app
        try {
            com.example.wear.WearDataLayerBridge.getInstance(context).syncParkingSpot(savedSpot)
        } catch (_: Throwable) {}

        // 7. Show rich system notification with Instant Navigate action (unless smoothly merged into existing BT spot)
        if (!isMergedIntoBtSpot) {
            ParkingNotificationHelper.showCarParkedNotification(context, savedSpot)

            // 8. Haptic vibration confirmation
            HapticHelper.getVibrator(context)?.let { vibrator ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0, 150, 100, 200),
                            -1
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(longArrayOf(0, 150, 100, 200), -1)
                }
            }
        } else {
            Log.d(TAG, "Geofence event merged smoothly into existing Bluetooth parking spot without re-notifying.")
        }

        return Result.success()
    }
}
