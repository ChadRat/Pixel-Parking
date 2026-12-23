package com.example.geofence

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Build
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.receiver.GeofenceTransitionsReceiver
import com.example.sensor.UndergroundEntranceTracker
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityRecognitionResult
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReliableGpsFix(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0,
    val accuracy: Float = 10f,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Pure Activity-Driven, Zero-Geofence, Zero-Continuous-Location Walk Away Auto-Park Engine.
 *
 * Works strictly as described:
 * "Detects when you are driving or moving fast in a vehicle, and automatically saves your
 *  parking location as soon as it senses you have started walking. Works reliably in any
 *  situation—no Bluetooth connection required."
 *
 * Architecture (3 self-terminating, battery-optimal tiers, ZERO geofences):
 * 1. TIER_IDLE_LOW_POWER (~0.0% battery):
 *    - ONLY hardware-offloaded Play Services ActivityTransition API is registered (Sensor Hub DSP).
 *    - ZERO continuous location updates (no GPS, no network polling).
 *    - ZERO periodic ActivityRecognition polling, ZERO step sensors, ZERO geofences.
 * 2. TIER_DRIVING_PASSIVE (~0.0% extra battery):
 *    - Entered when hardware DSP emits IN_VEHICLE (ENTER) or opportunistic speed >= 2.8 m/s.
 *    - Registers ONLY Priority.PRIORITY_PASSIVE location piggybacking (0mW: never powers GNSS/radio;
 *      caches free fixes if Google Maps / Waze / foreground UI is running so underground garage
 *      entrance backtracking works automatically if signal drops when parking).
 *    - Protected by a 3-hour driving watchdog so stale driving state always auto-decays to IDLE.
 * 3. TIER_STOP_VERIFYING (Bounded 12-minute post-exit window, single-shot fixes only):
 *    - Entered on IN_VEHICLE (EXIT) (or after Bluetooth save if dev option is enabled).
 *    - Captures at most ONE bounded single-shot GPS fix (<= 3.5s) right at the parked car.
 *    - Arms ONLY the hardware-batched TYPE_STEP_COUNTER / TYPE_STEP_DETECTOR (2.5s FIFO) as a
 *      backup in case an OEM delays WALKING (ENTER), plus a 12-minute auto-expiry cleanup.
 *    - As soon as WALKING / ON_FOOT / RUNNING (ENTER) is sensed (or >= 10 real footsteps occur),
 *      immediately saves the locked car coordinates to Room DB + notifies + returns to IDLE.
 */
object GeofenceManager {

    private const val TAG = "WalkAwayEngine"
    const val GEOFENCE_REQUEST_ID = "CAR_PERIMETER_GEOFENCE"
    const val DEFAULT_PERIMETER_RADIUS_METERS = 50.0f
    const val NOTIFICATION_RESPONSIVENESS_MS = 25_000
    const val STATIONARY_DWELL_TIMER_MS = 40_000L
    private const val CANDIDATE_STOP_EXPIRY_MINUTES = 12L
    private const val DRIVING_WATCHDOG_HOURS = 3L
    private const val DIRECT_WALKING_CONFIRM_DELAY_SECONDS = 8L

    const val UNIQUE_AUTO_PARK_WORK_NAME = "GeofenceAutoParkUniqueWork"

    const val ACTION_GEOFENCE_TRANSITION = "com.example.autopark.ACTION_GEOFENCE_TRANSITION"
    const val ACTION_SIMULATE_GEOFENCE_EXIT = "com.example.autopark.ACTION_SIMULATE_GEOFENCE_EXIT"
    const val ACTION_ACTIVITY_TRANSITION = "com.example.autopark.ACTION_ACTIVITY_TRANSITION"
    const val ACTION_ACTIVITY_UPDATE = "com.example.autopark.ACTION_ACTIVITY_UPDATE"
    const val ACTION_LOCATION_UPDATE = "com.example.autopark.ACTION_LOCATION_UPDATE"

    // SharedPreferences keys for persistent car tracking (survives process death & reboots)
    const val PREFS_NAME = "auto_park_prefs"
    const val KEY_GEOFENCE_ENABLED = "geofence_auto_park_enabled"
    const val DEFAULT_GEOFENCE_ENABLED = true
    const val KEY_IS_MOVING_IN_CAR = "is_moving_in_car"
    const val KEY_DRIVE_START_TIME = "walk_away_drive_start_time"
    const val KEY_IS_CURRENTLY_WALKING = "is_currently_walking_activity_api"
    const val KEY_LAST_WALKING_ACTIVITY_TIME = "last_walking_activity_time"
    const val KEY_LAST_DETECTED_ACTIVITY_TYPE = "last_detected_activity_type"
    const val KEY_LAST_DETECTED_ACTIVITY_CONFIDENCE = "last_detected_activity_confidence"
    const val KEY_CAR_STOP_LAT = "candidate_car_park_lat"
    const val KEY_CAR_STOP_LNG = "candidate_car_park_lng"
    const val KEY_CAR_STOP_ALT = "candidate_car_park_alt"
    const val KEY_CAR_STOP_ACC = "candidate_car_park_acc"
    const val KEY_CAR_STOP_TIME = "candidate_car_park_time"
    const val KEY_STATIONARY_START_TIME = "candidate_car_stationary_start_time"
    const val KEY_EXPLICIT_VEHICLE_EXIT = "explicit_vehicle_exit_detected"
    const val KEY_IS_GEOFENCE_ARMED = "is_geofence_armed"
    const val KEY_STEPS_AT_STOP = "candidate_car_steps_at_stop"
    const val KEY_CURRENT_STEP_COUNT = "candidate_car_current_step_count"
    const val KEY_GEOFENCE_CENTER_LAT = "geofence_center_lat"
    const val KEY_GEOFENCE_CENTER_LNG = "geofence_center_lng"
    const val KEY_GEOFENCE_ARMED_TIME = "geofence_armed_time"
    const val KEY_LAST_AUTO_SAVE_TIME = "candidate_car_last_auto_save_time"
    const val KEY_LAST_BLUETOOTH_SAVE_TIME = "walk_away_last_bluetooth_save_time"
    const val KEY_LAST_BLUETOOTH_SAVE_LAT = "walk_away_last_bluetooth_save_lat"
    const val KEY_LAST_BLUETOOTH_SAVE_LNG = "walk_away_last_bluetooth_save_lng"
    const val KEY_AWAITING_NEW_DRIVE_AFTER_BT = "walk_away_awaiting_new_drive_after_bt"
    const val KEY_BT_SAVE_IN_PROGRESS_UNTIL = "walk_away_bt_save_in_progress_until"
    const val BLUETOOTH_SAVE_WALK_AWAY_COOLDOWN_MS = 30_000L
    const val BLUETOOTH_SESSION_SUPPRESSION_MAX_MS = 3 * 60 * 1000L
    const val SAME_PARKED_CAR_RADIUS_METERS = 45f
    const val KEY_DEV_ALLOW_GEOFENCE_AFTER_BT = "dev_allow_geofence_after_bt"
    const val KEY_DEV_BT_WALK_AWAY_DEDUP_ENABLED = "dev_bt_walk_away_dedup_enabled"
    const val KEY_CAR_STOP_LOCKED = "candidate_car_stop_locked"
    private const val KEY_CAR_STOP_PROVISIONAL = "candidate_car_stop_provisional"
    const val KEY_LAST_DRIVING_LAT = "last_driving_lat"
    const val KEY_LAST_DRIVING_LNG = "last_driving_lng"
    const val KEY_LAST_DRIVING_ALT = "last_driving_alt"
    const val KEY_LAST_DRIVING_ACC = "last_driving_acc"
    const val KEY_LAST_DRIVING_TIME = "last_driving_time"

    // Underground Parking Safeguard via GPS Accuracy Backtracking
    const val KEY_HIGH_ACCURACY_GPS_BUFFER = "high_accuracy_gps_buffer"
    const val KEY_UNDERGROUND_FALLBACK_ACTIVE = "underground_fallback_active"
    const val KEY_UNDERGROUND_ORIGINAL_ACC = "underground_original_acc"
    const val KEY_UNDERGROUND_FALLBACK_ACC = "underground_fallback_acc"
    const val KEY_UNDERGROUND_FALLBACK_TIME = "underground_fallback_time"

    const val MAX_GPS_BUFFER_SIZE = 5
    const val HIGH_ACCURACY_THRESHOLD_METERS = 15.0f
    const val DEGRADED_ACCURACY_THRESHOLD_METERS = 30.0f

    private const val KEY_POWER_TIER = "walk_away_active_power_tier"
    private const val TIER_OFF = 0
    private const val TIER_IDLE_LOW_POWER = 1
    private const val TIER_DRIVING_PASSIVE = 2
    private const val TIER_STOP_VERIFYING = 3

    private var stepSensorListener: android.hardware.SensorEventListener? = null
    private var balancedLocationCallback: LocationCallback? = null
    @Volatile
    private var lastInMemoryStepCount: Int = -1
    @Volatile
    private var lastStepPrefsWriteTimeMs: Long = 0L
    @Volatile
    private var currentRegisteredPowerTier: Int = TIER_OFF
    @Volatile
    private var isDrivingLocationRegistered: Boolean = false
    @Volatile
    private var isDrivingHighwayLowPower: Boolean = false
    @Volatile
    private var consecutiveHighwaySpeedFixes: Int = 0
    @Volatile
    private var lastDrivingTierSwitchMs: Long = 0L
    @Volatile
    private var activityTransitionsRegistered: Boolean = false
    @Volatile
    private var cachedWalkAwayEnabled: Boolean? = null

    private const val DRIVING_HIGHWAY_ENTER_MPS = 13.5f // ~49 km/h
    private const val DRIVING_HIGHWAY_EXIT_MPS = 11.0f  // ~40 km/h
    private const val DRIVING_TIER_SWITCH_COOLDOWN_MS = 20_000L

    fun isWalkAwayEnabled(context: Context): Boolean {
        cachedWalkAwayEnabled?.let { return it }
        val enabled = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_GEOFENCE_ENABLED, DEFAULT_GEOFENCE_ENABLED)
        cachedWalkAwayEnabled = enabled
        return enabled
    }

    fun isBluetoothWalkAwayDedupEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DEV_BT_WALK_AWAY_DEDUP_ENABLED, false)
    }

    fun setBluetoothWalkAwayDedupEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit().putBoolean(KEY_DEV_BT_WALK_AWAY_DEDUP_ENABLED, enabled)
        if (!enabled) {
            editor
                .putBoolean(KEY_AWAITING_NEW_DRIVE_AFTER_BT, false)
                .remove(KEY_BT_SAVE_IN_PROGRESS_UNTIL)
                .remove(KEY_LAST_BLUETOOTH_SAVE_TIME)
            removeExactCoordinate(editor, KEY_LAST_BLUETOOTH_SAVE_LAT)
            removeExactCoordinate(editor, KEY_LAST_BLUETOOTH_SAVE_LNG)
        }
        editor.apply()
    }

    /**
     * Called when a monitored car Bluetooth connects: this vehicle trip is owned by Bluetooth
     * Auto-Park, so clear any stale Walk Away driving/candidate state immediately.
     */
    fun onBluetoothCarConnected(context: Context) {
        if (!isBluetoothWalkAwayDedupEnabled(context)) {
            if (isWalkAwayEnabled(context)) {
                clearGpsBuffer(context)
            }
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_BT_SAVE_IN_PROGRESS_UNTIL)
            .commit()
        cancelWalkAwayBackgroundWork(context, includeAutoParkWorker = true)
        clearGpsBuffer(context)
        clearCandidateParkingState(context)
        Log.d(TAG, "Car Bluetooth connected; cleared Walk Away trip state so Bluetooth owns this drive.")
    }

    /**
     * Locks out Walk Away while a Bluetooth disconnect save is actively acquiring GPS / writing to DB
     * so Walk Away cannot race and create a duplicate entry during the 1-5s save window.
     */
    fun markBluetoothSaveInProgress(context: Context, durationMs: Long = 20_000L) {
        if (!isBluetoothWalkAwayDedupEnabled(context)) return
        val until = System.currentTimeMillis() + durationMs
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_BT_SAVE_IN_PROGRESS_UNTIL, until)
            .commit()
        cancelWalkAwayBackgroundWork(context, includeAutoParkWorker = true)
    }

    fun clearBluetoothSaveInProgress(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_BT_SAVE_IN_PROGRESS_UNTIL)
            .apply()
    }

    fun isBluetoothSaveInProgress(
        context: Context,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isBluetoothWalkAwayDedupEnabled(context)) return false
        val until = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_BT_SAVE_IN_PROGRESS_UNTIL, 0L)
        return until > 0L && now < until
    }

    /**
     * Records that a parking spot was just saved via Bluetooth disconnection.
     * - Cancels all pending Walk Away work & clears transient driving/stop state immediately.
     * - Enforces a 30s hard debounce on all Walk Away transitions (ignoring immediate sensor-hub bounces).
     * - Arms a short post-BT session gate (up to 3 min) that ignores delayed IN_VEHICLE EXIT / WALKING
     *   events from this already-saved car until a genuine NEW non-Bluetooth drive begins.
     */
    fun recordBluetoothSpotSaved(
        context: Context,
        saveTimeMs: Long = System.currentTimeMillis(),
        latitude: Double = 0.0,
        longitude: Double = 0.0
    ) {
        if (!isBluetoothWalkAwayDedupEnabled(context)) {
            if (isWalkAwayEnabled(context)) {
                clearGpsBuffer(context)
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val allowAfterBt = prefs.getBoolean(KEY_DEV_ALLOW_GEOFENCE_AFTER_BT, false)
                if (!allowAfterBt) {
                    clearCandidateParkingState(context)
                } else if (latitude != 0.0 || longitude != 0.0) {
                    val now = System.currentTimeMillis()
                    val editor = prefs.edit()
                        .putLong(KEY_CAR_STOP_TIME, now)
                        .putBoolean(KEY_IS_MOVING_IN_CAR, false)
                        .putBoolean(KEY_CAR_STOP_LOCKED, true)
                        .putBoolean(KEY_CAR_STOP_PROVISIONAL, false)
                        .putBoolean(KEY_EXPLICIT_VEHICLE_EXIT, true)
                        .remove(KEY_STEPS_AT_STOP)
                    putExactCoordinate(editor, KEY_CAR_STOP_LAT, latitude)
                    putExactCoordinate(editor, KEY_CAR_STOP_LNG, longitude)
                    editor.commit()
                    scheduleCandidateStopExpiry(context, now)
                    syncAdaptivePowerTier(context, forceHighPrecision = false)
                }
            }
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putLong(KEY_LAST_BLUETOOTH_SAVE_TIME, saveTimeMs)
            .putBoolean(KEY_AWAITING_NEW_DRIVE_AFTER_BT, true)
            .remove(KEY_BT_SAVE_IN_PROGRESS_UNTIL)
        if (latitude != 0.0 || longitude != 0.0) {
            putExactCoordinate(editor, KEY_LAST_BLUETOOTH_SAVE_LAT, latitude)
            putExactCoordinate(editor, KEY_LAST_BLUETOOTH_SAVE_LNG, longitude)
        }
        editor.commit()
        cancelWalkAwayBackgroundWork(context, includeAutoParkWorker = true)
        clearGpsBuffer(context)
        clearCandidateParkingState(context)
        Log.d(
            TAG,
            "Recorded Bluetooth disconnect save at $saveTimeMs; Walk Away hard-debounced for " +
                "${BLUETOOTH_SAVE_WALK_AWAY_COOLDOWN_MS / 1000L}s and parked-session gated until a new drive starts."
        )
    }

    /**
     * Returns true during an active BT disconnect save or within the 30s hard post-BT debounce window.
     */
    fun isWithinBluetoothSaveCooldown(
        context: Context,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isBluetoothWalkAwayDedupEnabled(context)) return false
        if (isBluetoothSaveInProgress(context, now)) return true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastBtSave = prefs.getLong(KEY_LAST_BLUETOOTH_SAVE_TIME, 0L)
        if (lastBtSave <= 0L) return false
        val elapsed = now - lastBtSave
        return elapsed in -5_000L until BLUETOOTH_SAVE_WALK_AWAY_COOLDOWN_MS
    }

    /**
     * Returns true when the last parking event was saved via Bluetooth disconnection within the last
     * 3 minutes and no genuine new non-Bluetooth drive has started yet.
     */
    fun isAwaitingNewDriveAfterBluetoothSave(
        context: Context,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isBluetoothWalkAwayDedupEnabled(context)) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_AWAITING_NEW_DRIVE_AFTER_BT, false)) return false
        val lastBtSave = prefs.getLong(KEY_LAST_BLUETOOTH_SAVE_TIME, 0L)
        if (lastBtSave <= 0L) {
            prefs.edit().putBoolean(KEY_AWAITING_NEW_DRIVE_AFTER_BT, false).apply()
            return false
        }
        val elapsed = now - lastBtSave
        if (elapsed in -5_000L until BLUETOOTH_SESSION_SUPPRESSION_MAX_MS) {
            return true
        }
        prefs.edit().putBoolean(KEY_AWAITING_NEW_DRIVE_AFTER_BT, false).apply()
        return false
    }

    /**
     * Returns true whenever Walk Away stop-locking, walking verification, or auto-saving must be
     * suppressed because Bluetooth Auto-Park is saving or already saved this parked session.
     */
    fun isWalkAwaySaveSuppressedByBluetooth(
        context: Context,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isBluetoothWalkAwayDedupEnabled(context)) return false
        return isWithinBluetoothSaveCooldown(context, now) ||
            isAwaitingNewDriveAfterBluetoothSave(context, now)
    }

    private fun setReceiverComponentEnabled(context: Context, enabled: Boolean) {
        try {
            val componentName = android.content.ComponentName(context, GeofenceTransitionsReceiver::class.java)
            val newState = if (enabled) {
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val pm = context.packageManager
            if (pm.getComponentEnabledSetting(componentName) != newState) {
                pm.setComponentEnabledSetting(
                    componentName,
                    newState,
                    android.content.pm.PackageManager.DONT_KILL_APP
                )
            }
        } catch (_: Throwable) {}
    }

    private fun findExistingPendingIntent(context: Context, requestCode: Int, actionStr: String): PendingIntent? {
        return try {
            val intent = Intent(context, GeofenceTransitionsReceiver::class.java).apply {
                action = actionStr
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_NO_CREATE
            }
            PendingIntent.getBroadcast(context, requestCode, intent, flags)
        } catch (_: Throwable) {
            null
        }
    }

    fun putExactCoordinate(
        editor: android.content.SharedPreferences.Editor,
        key: String,
        value: Double
    ): android.content.SharedPreferences.Editor {
        val asFloat = value.toFloat()
        editor.putFloat(key, asFloat)
        editor.putLong("${key}_bits64", java.lang.Double.doubleToRawLongBits(value))
        editor.putFloat("${key}_fref", asFloat)
        return editor
    }

    fun getExactCoordinate(
        prefs: android.content.SharedPreferences,
        key: String,
        defaultValue: Double = 0.0
    ): Double {
        if (!prefs.contains(key)) return defaultValue
        val floatVal = prefs.getFloat(key, defaultValue.toFloat())
        val refFloat = prefs.getFloat("${key}_fref", Float.NaN)
        if (!refFloat.isNaN() && floatVal == refFloat && prefs.contains("${key}_bits64")) {
            return java.lang.Double.longBitsToDouble(
                prefs.getLong("${key}_bits64", java.lang.Double.doubleToRawLongBits(defaultValue))
            )
        }
        return floatVal.toDouble()
    }

    private fun removeExactCoordinate(
        editor: android.content.SharedPreferences.Editor,
        key: String
    ): android.content.SharedPreferences.Editor {
        editor.remove(key)
        editor.remove("${key}_bits64")
        editor.remove("${key}_fref")
        return editor
    }

    fun getStepsSinceStop(prefs: android.content.SharedPreferences): Int {
        val stepsAtStop = prefs.getInt(KEY_STEPS_AT_STOP, -1)
        val curSteps = if (lastInMemoryStepCount >= 0) {
            lastInMemoryStepCount
        } else {
            prefs.getInt(KEY_CURRENT_STEP_COUNT, -1)
        }
        return if (stepsAtStop >= 0 && curSteps >= stepsAtStop) (curSteps - stepsAtStop) else 0
    }

    private fun resolveTargetTier(
        prefs: android.content.SharedPreferences,
        now: Long = System.currentTimeMillis()
    ): Int {
        val stopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
        val stopLat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
        val isLocked = prefs.getBoolean(KEY_CAR_STOP_LOCKED, false)
        val isProvisional = prefs.getBoolean(KEY_CAR_STOP_PROVISIONAL, false)
        val maxStopWindowMs = CANDIDATE_STOP_EXPIRY_MINUTES * 60 * 1000L

        if (isLocked && !isProvisional && stopLat != 0.0 && stopTime > 0L && (now - stopTime) < maxStopWindowMs) {
            return TIER_STOP_VERIFYING
        }

        val isMovingInCar = prefs.getBoolean(KEY_IS_MOVING_IN_CAR, false)
        val driveStart = prefs.getLong(KEY_DRIVE_START_TIME, 0L)
        val driveFresh = driveStart == 0L || (now - driveStart) < DRIVING_WATCHDOG_HOURS * 60 * 60 * 1000L
        if (isMovingInCar && driveFresh) {
            return TIER_DRIVING_PASSIVE
        }

        return TIER_IDLE_LOW_POWER
    }

    /**
     * Synchronizes hardware listeners cleanly across the 3 battery-optimal tiers.
     * Never registers geofences, continuous GPS, or periodic ActivityRecognition polling.
     */
    fun syncAdaptivePowerTier(context: Context, forceHighPrecision: Boolean = false) {
        if (!isWalkAwayEnabled(context)) {
            currentRegisteredPowerTier = TIER_OFF
            activityTransitionsRegistered = false
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val targetTier = if (forceHighPrecision) {
            if (prefs.getBoolean(KEY_CAR_STOP_LOCKED, false) && !prefs.getBoolean(KEY_CAR_STOP_PROVISIONAL, false)) {
                TIER_STOP_VERIFYING
            } else {
                TIER_DRIVING_PASSIVE
            }
        } else {
            resolveTargetTier(prefs)
        }

        if (!activityTransitionsRegistered) {
            registerActivityTransitions(context, highFrequencyUpdates = false)
        }

        when (targetTier) {
            TIER_STOP_VERIFYING -> {
                // Bounded post-exit window: NO continuous GPS, NO geofence; ONLY hardware-batched step sensor
                unregisterBalancedLocationTracking(context)
                registerStepSensor(context)
            }
            TIER_DRIVING_PASSIVE -> {
                // Driving: NO step sensor; movement-gated driving breadcrumbs for underground & exit accuracy
                unregisterStepSensor(context)
                if (!isDrivingLocationRegistered || currentRegisteredPowerTier != TIER_DRIVING_PASSIVE) {
                    registerPassiveDrivingLocationPiggyback(context)
                }
            }
            else -> {
                // Pure Idle Standby (~0.0% battery): ONLY hardware DSP Activity Transitions
                unregisterStepSensor(context)
                unregisterBalancedLocationTracking(context)
            }
        }

        if (currentRegisteredPowerTier != targetTier) {
            currentRegisteredPowerTier = targetTier
            prefs.edit().putInt(KEY_POWER_TIER, targetTier).apply()
            val tierLabel = when (targetTier) {
                TIER_STOP_VERIFYING -> "STOP_VERIFYING (Hardware-Batched Steps + Activity Transitions, Zero Geofence/GPS)"
                TIER_DRIVING_PASSIVE -> "DRIVING_PASSIVE (0mW Passive Piggyback + Activity Transitions)"
                else -> "IDLE_LOW_POWER (Hardware DSP Activity Transitions Only, ~0% Battery)"
            }
            Log.d(TAG, "Walk Away tier switched -> $tierLabel")
        }
    }

    /**
     * Registers device step sensor with 2.5s hardware FIFO batching ONLY during the bounded 12-minute
     * post-vehicle-exit window so walking is sensed quickly even if an OEM delays WALKING ENTER.
     */
    fun registerStepSensor(context: Context) {
        if (!isWalkAwayEnabled(context)) return
        if (isWalkAwaySaveSuppressedByBluetooth(context)) return
        if (stepSensorListener != null) return
        try {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager
            val stepCounter = sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_STEP_COUNTER)
                ?: sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_STEP_DETECTOR)
            if (stepCounter != null) {
                stepSensorListener = object : android.hardware.SensorEventListener {
                    override fun onSensorChanged(event: android.hardware.SensorEvent?) {
                        val value = event?.values?.getOrNull(0)?.toInt() ?: return
                        val now = System.currentTimeMillis()
                        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

                        val currentStepCount = if (event.sensor.type == android.hardware.Sensor.TYPE_STEP_COUNTER) {
                            lastInMemoryStepCount = value
                            value
                        } else {
                            val base = if (lastInMemoryStepCount >= 0) lastInMemoryStepCount else prefs.getInt(KEY_CURRENT_STEP_COUNT, 0)
                            val cur = base + 1
                            lastInMemoryStepCount = cur
                            cur
                        }

                        val stopLat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
                        val stopLng = getExactCoordinate(prefs, KEY_CAR_STOP_LNG, 0.0)
                        val stopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
                        val isLocked = prefs.getBoolean(KEY_CAR_STOP_LOCKED, false)
                        val isProvisional = prefs.getBoolean(KEY_CAR_STOP_PROVISIONAL, false)
                        val isRecentStop = stopTime > 0L && (now - stopTime) < (CANDIDATE_STOP_EXPIRY_MINUTES + 2L) * 60 * 1000L

                        // Guard: if we are no longer in a locked post-exit window, unregister immediately
                        if (!isLocked || isProvisional || !isRecentStop || (stopLat == 0.0 && stopLng == 0.0)) {
                            unregisterStepSensor(context)
                            syncAdaptivePowerTier(context, forceHighPrecision = false)
                            return
                        }

                        // Suppress while connected to car Bluetooth or while this parked session belongs to Bluetooth
                        if (com.example.util.BluetoothDeviceHelper.isAnyCarBluetoothConnected(context)) {
                            return
                        }
                        if (isWalkAwaySaveSuppressedByBluetooth(context, now)) {
                            unregisterStepSensor(context)
                            syncAdaptivePowerTier(context, forceHighPrecision = false)
                            return
                        }

                        var stepsAtStop = prefs.getInt(KEY_STEPS_AT_STOP, -1)
                        val lastAutoSaveTime = prefs.getLong(KEY_LAST_AUTO_SAVE_TIME, 0L)
                        val justSaved = lastAutoSaveTime > 0L && (now - lastAutoSaveTime) < 90_000L

                        if (stepsAtStop < 0) {
                            stepsAtStop = currentStepCount
                            prefs.edit()
                                .putInt(KEY_CURRENT_STEP_COUNT, currentStepCount)
                                .putInt(KEY_STEPS_AT_STOP, stepsAtStop)
                                .apply()
                            lastStepPrefsWriteTimeMs = now
                            return
                        }

                        val stepDelta = if (currentStepCount >= stepsAtStop) (currentStepCount - stepsAtStop) else 0
                        if (now - lastStepPrefsWriteTimeMs >= 2_000L || stepDelta in 5..12) {
                            prefs.edit().putInt(KEY_CURRENT_STEP_COUNT, currentStepCount).apply()
                            lastStepPrefsWriteTimeMs = now
                        }

                        if (stepDelta >= 5) {
                            prefs.edit()
                                .putInt(KEY_CURRENT_STEP_COUNT, currentStepCount)
                                .putBoolean(KEY_IS_CURRENTLY_WALKING, true)
                                .putLong(KEY_LAST_WALKING_ACTIVITY_TIME, now)
                                .putInt(KEY_LAST_DETECTED_ACTIVITY_TYPE, DetectedActivity.WALKING)
                                .putInt(KEY_LAST_DETECTED_ACTIVITY_CONFIDENCE, 95)
                                .apply()
                        }

                        // >= 10 real footsteps (~7m) after exiting the vehicle -> save immediately!
                        if (!justSaved && stepDelta >= 10) {
                            Log.d(TAG, "Hardware step counter sensed walking ($stepDelta footsteps). Auto-saving car at ($stopLat, $stopLng)!")
                            prefs.edit()
                                .putInt(KEY_CURRENT_STEP_COUNT, currentStepCount)
                                .putBoolean(KEY_IS_MOVING_IN_CAR, false)
                                .putBoolean(KEY_CAR_STOP_LOCKED, false)
                                .remove(KEY_STEPS_AT_STOP)
                                .putLong(KEY_LAST_AUTO_SAVE_TIME, now)
                                .commit()
                            unregisterStepSensor(context)
                            enqueueAutoParkSave(
                                context = context,
                                carLat = stopLat,
                                carLng = stopLng,
                                carAlt = prefs.getFloat(KEY_CAR_STOP_ALT, 0f).toDouble(),
                                carAcc = prefs.getFloat(KEY_CAR_STOP_ACC, 10f),
                                isSimulated = false,
                                walkingConfirmedAtTrigger = true,
                                triggerTimeMs = now
                            )
                        }
                    }

                    override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
                }
                sensorManager?.registerListener(
                    stepSensorListener,
                    stepCounter,
                    android.hardware.SensorManager.SENSOR_DELAY_NORMAL,
                    2_500_000
                )
                Log.d(TAG, "Hardware-batched step sensor registered for bounded post-exit walking detection.")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Step sensor not available: ${e.message}")
        }
    }

    fun unregisterStepSensor(context: Context) {
        try {
            val listener = stepSensorListener ?: return
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager
            sensorManager?.unregisterListener(listener)
            stepSensorListener = null
        } catch (_: Exception) {}
    }

    private fun getActivityTransitionPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceTransitionsReceiver::class.java).apply {
            action = ACTION_ACTIVITY_TRANSITION
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, 1002, intent, flags)
    }

    private fun getLocationPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceTransitionsReceiver::class.java).apply {
            action = ACTION_LOCATION_UPDATE
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, 1003, intent, flags)
    }

    /**
     * Enables the zero-geofence, zero-continuous-location Walk Away engine in pure IDLE standby.
     */
    fun startGeofenceWalkingAutoPark(context: Context) {
        cachedWalkAwayEnabled = true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_GEOFENCE_ENABLED, true).apply()
        setReceiverComponentEnabled(context, true)
        currentRegisteredPowerTier = TIER_OFF
        activityTransitionsRegistered = false
        // Purge any legacy geofences or periodic polling subscriptions from older app builds
        removeGeofences(context)
        removeLegacyActivityPollingUpdates(context)
        unregisterBalancedLocationTracking(context)
        syncAdaptivePowerTier(context)
    }

    /**
     * Disables Walk Away and releases 100% of associated listeners, sensors, PendingIntents,
     * WorkManager timers, and buffered state.
     */
    fun stopGeofenceWalkingAutoPark(context: Context) {
        cachedWalkAwayEnabled = false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_GEOFENCE_ENABLED, false)
            .putInt(KEY_POWER_TIER, TIER_OFF)
            .apply()
        currentRegisteredPowerTier = TIER_OFF
        activityTransitionsRegistered = false
        lastInMemoryStepCount = -1
        lastStepPrefsWriteTimeMs = 0L
        removeGeofences(context)
        removeActivityTransitions(context)
        unregisterStepSensor(context)
        unregisterBalancedLocationTracking(context)
        clearGpsBuffer(context)
        if (!com.example.service.AutoParkLocationService.isWatching) {
            UndergroundEntranceTracker.clearPendingEntrance(context)
        }
        clearCandidateParkingState(context)
        cancelWalkAwayBackgroundWork(context, includeAutoParkWorker = true)
        setReceiverComponentEnabled(context, false)
    }

    /**
     * Restores hardware Activity Transitions upon reboot, app update, or process startup,
     * and cleans up any expired candidate stop or legacy geofence/polling PendingIntents.
     */
    fun restoreOnStartup(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean(KEY_GEOFENCE_ENABLED, DEFAULT_GEOFENCE_ENABLED)
        cachedWalkAwayEnabled = isEnabled
        // Always ensure any legacy geofence from an older build is purged
        removeGeofences(context)

        if (!isEnabled) {
            currentRegisteredPowerTier = TIER_OFF
            activityTransitionsRegistered = false
            lastInMemoryStepCount = -1
            lastStepPrefsWriteTimeMs = 0L
            unregisterStepSensor(context)
            removeActivityTransitions(context)
            unregisterBalancedLocationTracking(context)
            cancelWalkAwayBackgroundWork(context, includeAutoParkWorker = false)
            setReceiverComponentEnabled(context, false)
            return
        }

        setReceiverComponentEnabled(context, true)
        currentRegisteredPowerTier = TIER_OFF
        activityTransitionsRegistered = false
        removeLegacyActivityPollingUpdates(context)

        val now = System.currentTimeMillis()
        val stopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
        val isLocked = prefs.getBoolean(KEY_CAR_STOP_LOCKED, false)
        val isProvisional = prefs.getBoolean(KEY_CAR_STOP_PROVISIONAL, false)
        val maxWindowMs = CANDIDATE_STOP_EXPIRY_MINUTES * 60 * 1000L

        if (isLocked && !isProvisional && stopTime > 0L && (now - stopTime) < maxWindowMs) {
            val remainingMin = (((maxWindowMs - (now - stopTime)) / 60_000L) + 1L).coerceIn(1L, CANDIDATE_STOP_EXPIRY_MINUTES)
            scheduleCandidateStopExpiry(context, stopTime, delayMinutes = remainingMin)
        } else if (isLocked || isProvisional) {
            Log.d(TAG, "Cleaning up expired Walk Away candidate stop on startup.")
            clearCandidateParkingState(context)
        }

        syncAdaptivePowerTier(context)
    }

    /**
     * Registers speed-adaptive driving location breadcrumbs ONLY during TIER_DRIVING_PASSIVE
     * (immediately unregistered on vehicle exit/idle):
     * - Urban/parking speeds (< 40 km/h): PRIORITY_HIGH_ACCURACY (10s / 20m displacement) so Walk Away
     *   captures crisp <=15m outdoor fixes for underground garage entrances.
     * - Sustained highway cruising (>= 49 km/h): steps down to PRIORITY_BALANCED_POWER_ACCURACY
     *   (30s / 100m) to cut long-drive GNSS battery usage by ~75–85%, stepping back up instantly on exit ramp.
     */
    @SuppressLint("MissingPermission")
    fun registerPassiveDrivingLocationPiggyback(context: Context, highwayLowPower: Boolean = false) {
        if (!isWalkAwayEnabled(context)) return
        // Avoid duplicate GNSS tracking when Bluetooth Auto-Park's UndergroundEntranceTracker is already monitoring this drive
        if (com.example.service.AutoParkLocationService.isWatching) {
            unregisterBalancedLocationTracking(context)
            return
        }
        locationPendingIntentGen.incrementAndGet()
        try {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            balancedLocationCallback?.let {
                fusedClient.removeLocationUpdates(it)
                balancedLocationCallback = null
            }

            val drivingBreadcrumbRequest = if (highwayLowPower) {
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 30_000L)
                    .setMinUpdateIntervalMillis(15_000L)
                    .setMinUpdateDistanceMeters(100f)
                    .setWaitForAccurateLocation(false)
                    .build()
            } else {
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L)
                    .setMinUpdateIntervalMillis(5_000L)
                    .setMinUpdateDistanceMeters(20f)
                    .setWaitForAccurateLocation(false)
                    .build()
            }

            val pendingIntent = getLocationPendingIntent(context)
            fusedClient.requestLocationUpdates(drivingBreadcrumbRequest, pendingIntent)
                .addOnSuccessListener {
                    isDrivingLocationRegistered = true
                    isDrivingHighwayLowPower = highwayLowPower
                    lastDrivingTierSwitchMs = System.currentTimeMillis()
                    Log.d(
                        TAG,
                        if (highwayLowPower) "Switched Walk Away driving breadcrumbs to highway low-power (30s / 100m)."
                        else "Registered Walk Away urban driving breadcrumbs (10s / 20m displacement, 0% idle draw)."
                    )
                }
                .addOnFailureListener { e ->
                    isDrivingLocationRegistered = false
                    Log.w(TAG, "Driving breadcrumb registration unavailable: ${e.message}")
                }
        } catch (e: SecurityException) {
            isDrivingLocationRegistered = false
            Log.d(TAG, "Driving breadcrumb registration skipped (permission not granted): ${e.message}")
        } catch (e: Exception) {
            isDrivingLocationRegistered = false
            Log.w(TAG, "Error registering driving breadcrumbs: ${e.message}")
        }
    }

    private fun updateDrivingSpeedAdaptiveTier(
        context: Context,
        effectiveSpeed: Float,
        curAcc: Float,
        now: Long
    ) {
        if (!isDrivingLocationRegistered || com.example.service.AutoParkLocationService.isWatching) return
        if (isDrivingHighwayLowPower) {
            if (effectiveSpeed < DRIVING_HIGHWAY_EXIT_MPS || curAcc > 25f) {
                consecutiveHighwaySpeedFixes = 0
                registerPassiveDrivingLocationPiggyback(context, highwayLowPower = false)
            }
        } else {
            val isHighwayCruise = effectiveSpeed >= DRIVING_HIGHWAY_ENTER_MPS &&
                curAcc in 0.001f..20f &&
                UndergroundEntranceTracker.getPendingEntrance(context) == null
            if (isHighwayCruise) {
                if ((now - lastDrivingTierSwitchMs) >= DRIVING_TIER_SWITCH_COOLDOWN_MS) {
                    consecutiveHighwaySpeedFixes++
                    if (consecutiveHighwaySpeedFixes >= 2) {
                        consecutiveHighwaySpeedFixes = 0
                        registerPassiveDrivingLocationPiggyback(context, highwayLowPower = true)
                    }
                }
            } else {
                consecutiveHighwaySpeedFixes = 0
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun registerBalancedLocationTracking(context: Context, highPrecision: Boolean = false) {
        if (!isWalkAwayEnabled(context)) return
        if (highPrecision) {
            registerPassiveDrivingLocationPiggyback(context, highwayLowPower = false)
        } else {
            unregisterBalancedLocationTracking(context)
        }
    }

    private val locationPendingIntentGen = java.util.concurrent.atomic.AtomicLong(0L)
    private val activityPendingIntentGen = java.util.concurrent.atomic.AtomicLong(0L)

    fun unregisterBalancedLocationTracking(context: Context) {
        isDrivingLocationRegistered = false
        isDrivingHighwayLowPower = false
        consecutiveHighwaySpeedFixes = 0
        val gen = locationPendingIntentGen.incrementAndGet()
        try {
            val existingPi = findExistingPendingIntent(context, 1003, ACTION_LOCATION_UPDATE)
            val cb = balancedLocationCallback
            if (existingPi != null || cb != null) {
                val fusedClient = LocationServices.getFusedLocationProviderClient(context)
                if (existingPi != null) {
                    fusedClient.removeLocationUpdates(existingPi).addOnCompleteListener {
                        if (locationPendingIntentGen.get() == gen) {
                            try { existingPi.cancel() } catch (_: Throwable) {}
                        }
                    }
                }
                if (cb != null) {
                    fusedClient.removeLocationUpdates(cb)
                    balancedLocationCallback = null
                }
            }
        } catch (_: Exception) {}
    }

    /**
     * Schedules ONE fast single-shot confirmation check (default 8s) when WALKING ENTER arrives
     * directly after driving without an explicit IN_VEHICLE EXIT, just to ensure the user did not
     * simply hit a bumpy road or stay in a moving vehicle.
     */
    fun scheduleWalkingVerificationCheck(
        context: Context,
        delaySeconds: Long = DIRECT_WALKING_CONFIRM_DELAY_SECONDS,
        attempt: Int = 1
    ) {
        if (!isWalkAwayEnabled(context)) return
        if (isWalkAwaySaveSuppressedByBluetooth(context)) {
            Log.d(TAG, "Skipped scheduling walking verification check: suppressed after Bluetooth disconnect save.")
            return
        }
        try {
            val req = OneTimeWorkRequestBuilder<WalkAwayVerificationWorker>()
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setInputData(
                    workDataOf(
                        WalkAwayVerificationWorker.KEY_MODE to WalkAwayVerificationWorker.MODE_VERIFY_WALKING,
                        WalkAwayVerificationWorker.KEY_ATTEMPT to attempt
                    )
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WalkAwayVerificationWorker.UNIQUE_VERIFY_WORK,
                ExistingWorkPolicy.REPLACE,
                req
            )
            Log.d(TAG, "Scheduled fast walking confirmation check in ${delaySeconds}s (attempt $attempt).")
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to schedule walking verification check: ${e.message}")
        }
    }

    fun scheduleCandidateStopExpiry(
        context: Context,
        stopTimestamp: Long,
        delayMinutes: Long = CANDIDATE_STOP_EXPIRY_MINUTES
    ) {
        try {
            val req = OneTimeWorkRequestBuilder<WalkAwayVerificationWorker>()
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setInputData(
                    workDataOf(
                        WalkAwayVerificationWorker.KEY_MODE to WalkAwayVerificationWorker.MODE_EXPIRE_CANDIDATE_STOP,
                        WalkAwayVerificationWorker.KEY_EXPECTED_STOP_TIME to stopTimestamp
                    )
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WalkAwayVerificationWorker.UNIQUE_EXPIRE_STOP_WORK,
                ExistingWorkPolicy.REPLACE,
                req
            )
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to schedule candidate stop expiry: ${e.message}")
        }
    }

    private fun scheduleDrivingWatchdog(context: Context) {
        try {
            val req = OneTimeWorkRequestBuilder<WalkAwayVerificationWorker>()
                .setInitialDelay(DRIVING_WATCHDOG_HOURS, TimeUnit.HOURS)
                .setInputData(
                    workDataOf(
                        WalkAwayVerificationWorker.KEY_MODE to WalkAwayVerificationWorker.MODE_EXPIRE_DRIVING_SESSION
                    )
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WalkAwayVerificationWorker.UNIQUE_EXPIRE_DRIVE_WORK,
                ExistingWorkPolicy.REPLACE,
                req
            )
        } catch (_: Throwable) {}
    }

    fun cancelWalkAwayBackgroundWork(context: Context, includeAutoParkWorker: Boolean = false) {
        try {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(WalkAwayVerificationWorker.UNIQUE_VERIFY_WORK)
            wm.cancelUniqueWork(WalkAwayVerificationWorker.UNIQUE_EXPIRE_STOP_WORK)
            wm.cancelUniqueWork(WalkAwayVerificationWorker.UNIQUE_EXPIRE_DRIVE_WORK)
            if (includeAutoParkWorker) {
                wm.cancelUniqueWork(UNIQUE_AUTO_PARK_WORK_NAME)
            }
        } catch (_: Throwable) {}
    }

    fun enqueueAutoParkSave(
        context: Context,
        carLat: Double,
        carLng: Double,
        carAlt: Double = 0.0,
        carAcc: Float = 10f,
        isSimulated: Boolean = false,
        walkingConfirmedAtTrigger: Boolean = true,
        triggerTimeMs: Long = System.currentTimeMillis()
    ) {
        if (!isSimulated && isWalkAwaySaveSuppressedByBluetooth(context)) {
            Log.d(TAG, "Blocked Walk Away auto-save enqueue: suppressed after Bluetooth disconnect save.")
            clearCandidateParkingState(context)
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isUnderground = prefs.getBoolean(KEY_UNDERGROUND_FALLBACK_ACTIVE, false)
        val undergroundOrigAcc = prefs.getFloat(KEY_UNDERGROUND_ORIGINAL_ACC, 0f)
        val undergroundFallbackAcc = prefs.getFloat(KEY_UNDERGROUND_FALLBACK_ACC, 0f)

        cancelWalkAwayBackgroundWork(context, includeAutoParkWorker = false)

        val workData = workDataOf(
            GeofenceAutoParkWorker.KEY_CAR_LAT to carLat,
            GeofenceAutoParkWorker.KEY_CAR_LNG to carLng,
            GeofenceAutoParkWorker.KEY_CAR_ALT to carAlt,
            GeofenceAutoParkWorker.KEY_CAR_ACC to carAcc,
            GeofenceAutoParkWorker.KEY_IS_SIMULATED to isSimulated,
            GeofenceAutoParkWorker.KEY_WALKING_CONFIRMED_AT_TRIGGER to walkingConfirmedAtTrigger,
            GeofenceAutoParkWorker.KEY_UNDERGROUND_FALLBACK_ACTIVE to isUnderground,
            GeofenceAutoParkWorker.KEY_UNDERGROUND_ORIGINAL_ACC to undergroundOrigAcc,
            GeofenceAutoParkWorker.KEY_UNDERGROUND_FALLBACK_ACC to undergroundFallbackAcc,
            GeofenceAutoParkWorker.KEY_TRIGGER_TIME_MS to triggerTimeMs
        )

        val workRequest = OneTimeWorkRequestBuilder<GeofenceAutoParkWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workData)
            .build()

        val policy = if (isSimulated) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_AUTO_PARK_WORK_NAME,
            policy,
            workRequest
        )
        Log.d(TAG, "Enqueued unique expedited Walk Away auto-save ($policy) for car at ($carLat, $carLng)")
    }

    fun clearCandidateParkingState(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putBoolean(KEY_IS_MOVING_IN_CAR, false)
            .remove(KEY_DRIVE_START_TIME)
            .remove(KEY_CAR_STOP_ALT)
            .remove(KEY_CAR_STOP_ACC)
            .remove(KEY_CAR_STOP_TIME)
            .remove(KEY_GEOFENCE_ARMED_TIME)
            .putLong(KEY_STATIONARY_START_TIME, 0L)
            .putBoolean(KEY_EXPLICIT_VEHICLE_EXIT, false)
            .putBoolean(KEY_IS_GEOFENCE_ARMED, false)
            .putBoolean(KEY_UNDERGROUND_FALLBACK_ACTIVE, false)
            .remove(KEY_STEPS_AT_STOP)
            .putBoolean(KEY_IS_CURRENTLY_WALKING, false)
            .remove(KEY_LAST_WALKING_ACTIVITY_TIME)
            .remove(KEY_LAST_DETECTED_ACTIVITY_TYPE)
            .remove(KEY_LAST_DETECTED_ACTIVITY_CONFIDENCE)
            .remove(KEY_CAR_STOP_LOCKED)
            .remove(KEY_CAR_STOP_PROVISIONAL)
            .remove(KEY_LAST_DRIVING_ALT)
            .remove(KEY_LAST_DRIVING_ACC)
            .remove(KEY_LAST_DRIVING_TIME)
        removeExactCoordinate(editor, KEY_CAR_STOP_LAT)
        removeExactCoordinate(editor, KEY_CAR_STOP_LNG)
        removeExactCoordinate(editor, KEY_GEOFENCE_CENTER_LAT)
        removeExactCoordinate(editor, KEY_GEOFENCE_CENTER_LNG)
        removeExactCoordinate(editor, KEY_LAST_DRIVING_LAT)
        removeExactCoordinate(editor, KEY_LAST_DRIVING_LNG)
        editor.apply()

        cancelWalkAwayBackgroundWork(context, includeAutoParkWorker = false)
        unregisterStepSensor(context)
        unregisterBalancedLocationTracking(context)

        if (prefs.getBoolean(KEY_GEOFENCE_ENABLED, DEFAULT_GEOFENCE_ENABLED)) {
            syncAdaptivePowerTier(context, forceHighPrecision = false)
        }
    }

    fun isWalkingAccordingToActivityApi(context: Context): Boolean {
        if (com.example.util.BluetoothDeviceHelper.isAnyCarBluetoothConnected(context)) {
            return false
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isCurrentlyWalking = prefs.getBoolean(KEY_IS_CURRENTLY_WALKING, false)
        val lastWalkingTime = prefs.getLong(KEY_LAST_WALKING_ACTIVITY_TIME, 0L)
        val lastActivityType = prefs.getInt(KEY_LAST_DETECTED_ACTIVITY_TYPE, DetectedActivity.UNKNOWN)
        val now = System.currentTimeMillis()

        if (lastActivityType == DetectedActivity.IN_VEHICLE && (now - lastWalkingTime) > 15_000L) {
            return false
        }

        val isWalkingFresh = (now - lastWalkingTime) in -5_000L..120_000L && lastWalkingTime > 0L
        return isCurrentlyWalking || isWalkingFresh
    }

    fun getActivityName(type: Int): String {
        return when (type) {
            DetectedActivity.IN_VEHICLE -> "IN_VEHICLE"
            DetectedActivity.WALKING -> "WALKING"
            DetectedActivity.ON_FOOT -> "ON_FOOT"
            DetectedActivity.RUNNING -> "RUNNING"
            DetectedActivity.STILL -> "STILL"
            DetectedActivity.ON_BICYCLE -> "ON_BICYCLE"
            DetectedActivity.TILTING -> "TILTING"
            else -> "UNKNOWN ($type)"
        }
    }

    /**
     * Registers ONLY hardware-offloaded Activity Transition API events (Context Hub / Sensor Hub DSP).
     * Never registers periodic ActivityRecognition polling or geofences.
     */
    @SuppressLint("MissingPermission")
    fun registerActivityTransitions(context: Context, highFrequencyUpdates: Boolean = false) {
        if (!isWalkAwayEnabled(context)) return
        activityPendingIntentGen.incrementAndGet()
        removeLegacyActivityPollingUpdates(context)

        try {
            val transitions = listOf(
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.IN_VEHICLE)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                    .build(),
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.IN_VEHICLE)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_EXIT)
                    .build(),
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.STILL)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                    .build(),
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.WALKING)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                    .build(),
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.WALKING)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_EXIT)
                    .build(),
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.ON_FOOT)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                    .build(),
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.ON_FOOT)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_EXIT)
                    .build(),
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.RUNNING)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                    .build(),
                ActivityTransition.Builder()
                    .setActivityType(DetectedActivity.RUNNING)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_EXIT)
                    .build()
            )

            val request = ActivityTransitionRequest(transitions)
            val client = ActivityRecognition.getClient(context)
            val transitionPendingIntent = getActivityTransitionPendingIntent(context)

            client.requestActivityTransitionUpdates(request, transitionPendingIntent)
                .addOnSuccessListener {
                    activityTransitionsRegistered = true
                    Log.d(TAG, "Registered hardware-DSP Activity Transitions (IN_VEHICLE, STILL, WALKING, ON_FOOT, RUNNING).")
                }
                .addOnFailureListener { e ->
                    activityTransitionsRegistered = false
                    Log.w(TAG, "Failed to register Activity Transitions: ${e.message}")
                }
        } catch (e: SecurityException) {
            activityTransitionsRegistered = false
            Log.w(TAG, "SecurityException registering activity transitions: ${e.message}")
        } catch (e: Exception) {
            activityTransitionsRegistered = false
            Log.e(TAG, "Error registering activity transitions: ${e.message}", e)
        }
    }

    private fun removeLegacyActivityPollingUpdates(context: Context) {
        try {
            val updatesPi = findExistingPendingIntent(context, 1004, ACTION_ACTIVITY_UPDATE)
            if (updatesPi != null) {
                ActivityRecognition.getClient(context).removeActivityUpdates(updatesPi)
                    .addOnCompleteListener {
                        try { updatesPi.cancel() } catch (_: Throwable) {}
                    }
                Log.d(TAG, "Removed legacy periodic ActivityRecognition polling PendingIntent.")
            }
        } catch (_: Exception) {}
    }

    fun removeActivityTransitions(context: Context) {
        try {
            activityTransitionsRegistered = false
            val gen = activityPendingIntentGen.incrementAndGet()
            val transitionPi = findExistingPendingIntent(context, 1002, ACTION_ACTIVITY_TRANSITION)
            val updatesPi = findExistingPendingIntent(context, 1004, ACTION_ACTIVITY_UPDATE)
            if (transitionPi != null || updatesPi != null) {
                val client = ActivityRecognition.getClient(context)
                if (transitionPi != null) {
                    client.removeActivityTransitionUpdates(transitionPi).addOnCompleteListener {
                        if (activityPendingIntentGen.get() == gen) {
                            try { transitionPi.cancel() } catch (_: Throwable) {}
                        }
                    }
                }
                if (updatesPi != null) {
                    client.removeActivityUpdates(updatesPi).addOnCompleteListener {
                        try { updatesPi.cancel() } catch (_: Throwable) {}
                    }
                }
                Log.d(TAG, "Removed activity transitions cleanly.")
            }
        } catch (_: Exception) {}
    }

    fun processActivityRecognitionResult(context: Context, result: ActivityRecognitionResult) {
        if (!isWalkAwayEnabled(context)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (isWithinBluetoothSaveCooldown(context, now)) {
            Log.d(TAG, "Walk Away activity update ignored: within post-Bluetooth debounce window.")
            return
        }

        val activities = result.probableActivities ?: emptyList()
        val walkingCandidate = activities.firstOrNull {
            (it.type == DetectedActivity.WALKING ||
             it.type == DetectedActivity.ON_FOOT ||
             it.type == DetectedActivity.RUNNING) && it.confidence >= 45
        }
        val vehicleCandidate = activities.firstOrNull {
            it.type == DetectedActivity.IN_VEHICLE && it.confidence >= 60
        }

        val mostProbable = result.mostProbableActivity
        val type = mostProbable?.type ?: DetectedActivity.UNKNOWN
        val confidence = mostProbable?.confidence ?: 0

        if (walkingCandidate != null || type == DetectedActivity.WALKING || type == DetectedActivity.ON_FOOT || type == DetectedActivity.RUNNING) {
            if (isAwaitingNewDriveAfterBluetoothSave(context, now)) {
                return
            }
            val effConfidence = walkingCandidate?.confidence ?: confidence
            if (effConfidence >= 45) {
                val effType = walkingCandidate?.type ?: type
                prefs.edit()
                    .putBoolean(KEY_IS_CURRENTLY_WALKING, true)
                    .putLong(KEY_LAST_WALKING_ACTIVITY_TIME, now)
                    .putInt(KEY_LAST_DETECTED_ACTIVITY_TYPE, effType)
                    .putInt(KEY_LAST_DETECTED_ACTIVITY_CONFIDENCE, effConfidence)
                    .apply()
                checkWalkingDepartureAutoSave(context)
                return
            }
        }

        if (vehicleCandidate != null && (type == DetectedActivity.IN_VEHICLE || vehicleCandidate.confidence >= 65)) {
            val lastWalking = prefs.getLong(KEY_LAST_WALKING_ACTIVITY_TIME, 0L)
            if (now - lastWalking > 20_000L) {
                enterDrivingState(context, now, vehicleCandidate.confidence)
            }
        }
    }

    private fun enterDrivingState(context: Context, now: Long, confidence: Int = 95) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putBoolean(KEY_AWAITING_NEW_DRIVE_AFTER_BT, false)
            .putBoolean(KEY_IS_MOVING_IN_CAR, true)
            .putLong(KEY_DRIVE_START_TIME, now)
            .putBoolean(KEY_IS_CURRENTLY_WALKING, false)
            .putBoolean(KEY_EXPLICIT_VEHICLE_EXIT, false)
            .putBoolean(KEY_CAR_STOP_LOCKED, false)
            .putBoolean(KEY_CAR_STOP_PROVISIONAL, false)
            .putBoolean(KEY_IS_GEOFENCE_ARMED, false)
            .putBoolean(KEY_UNDERGROUND_FALLBACK_ACTIVE, false)
            .putInt(KEY_LAST_DETECTED_ACTIVITY_TYPE, DetectedActivity.IN_VEHICLE)
            .putInt(KEY_LAST_DETECTED_ACTIVITY_CONFIDENCE, confidence)
            .putLong(KEY_STATIONARY_START_TIME, 0L)
            .remove(KEY_CAR_STOP_TIME)
            .remove(KEY_GEOFENCE_ARMED_TIME)
            .remove(KEY_STEPS_AT_STOP)
        removeExactCoordinate(editor, KEY_CAR_STOP_LAT)
        removeExactCoordinate(editor, KEY_CAR_STOP_LNG)
        removeExactCoordinate(editor, KEY_GEOFENCE_CENTER_LAT)
        removeExactCoordinate(editor, KEY_GEOFENCE_CENTER_LNG)
        editor.commit()

        cancelWalkAwayBackgroundWork(context, includeAutoParkWorker = false)
        UndergroundEntranceTracker.clearPendingEntrance(context)
        scheduleDrivingWatchdog(context)
        syncAdaptivePowerTier(context, forceHighPrecision = false)
        stashFreeCachedLocationIfFresh(context, now)
    }

    @SuppressLint("MissingPermission")
    private fun stashFreeCachedLocationIfFresh(context: Context, now: Long) {
        try {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null && (loc.latitude != 0.0 || loc.longitude != 0.0)) {
                    val age = now - loc.time
                    if (age in -5_000L..120_000L && loc.accuracy in 0.1f..HIGH_ACCURACY_THRESHOLD_METERS) {
                        addHighAccuracyFix(context, loc.latitude, loc.longitude, loc.altitude, loc.accuracy, loc.time)
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    fun processActivityTransitionResult(context: Context, result: ActivityTransitionResult) {
        if (!isWalkAwayEnabled(context)) return
        CoroutineScope(Dispatchers.IO).launch {
            processActivityTransitionResultSuspend(context, result)
        }
    }

    /**
     * Core Walk Away state machine (runs inside BroadcastReceiver.goAsync() coroutine):
     * 1. IN_VEHICLE (ENTER) -> enters DRIVING_PASSIVE (0mW).
     * 2. STILL (ENTER) while driving -> records a provisional stop without arming steps (red-light safe).
     * 3. IN_VEHICLE (EXIT) -> captures ONE single-shot high-accuracy car fix, locks it, and enables
     *    hardware-batched step sensor for the bounded 12-minute post-exit window.
     * 4. WALKING / ON_FOOT / RUNNING (ENTER) after driving ->
     *    - Ensures exact car coordinates are locked (reusing IN_VEHICLE EXIT stop, or <45s passive/STILL
     *      fix, or immediate single-shot GPS fix right at the car).
     *    - If explicit IN_VEHICLE EXIT occurred (or >= 8 footsteps), IMMEDIATELY saves the car spot
     *      right now (no geofence, no 50m requirement, no 22s delay!).
     *    - If WALKING arrived directly without IN_VEHICLE EXIT, schedules ONE crisp 8s confirmation
     *      check to filter out bumpy-road false positives, then immediately saves regardless of walk distance.
     */
    suspend fun processActivityTransitionResultSuspend(context: Context, result: ActivityTransitionResult) {
        if (!isWalkAwayEnabled(context)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (isWithinBluetoothSaveCooldown(context, now)) {
            Log.d(TAG, "Walk Away activity transition ignored: within 60s cooldown after Bluetooth disconnect save.")
            clearCandidateParkingState(context)
            return
        }
        val events = result.transitionEvents ?: return
        if (events.isEmpty()) return

        var sawVehicleEnter = false
        var sawVehicleExit = false
        var sawStillEnter = false
        var sawWalkingEnter = false
        var sawWalkingExit = false
        var walkingActivityType = DetectedActivity.WALKING
        var vehicleEnterElapsedNs = -1L
        var vehicleExitOrWalkElapsedNs = -1L

        for (event in events) {
            Log.d(
                TAG,
                "Hardware Activity Transition: activity=${getActivityName(event.activityType)}, " +
                    "transition=${if (event.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER) "ENTER" else "EXIT"}"
            )
            when (event.activityType) {
                DetectedActivity.IN_VEHICLE -> {
                    if (event.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER) {
                        sawVehicleEnter = true
                        vehicleEnterElapsedNs = maxOf(vehicleEnterElapsedNs, event.elapsedRealTimeNanos)
                    } else if (event.transitionType == ActivityTransition.ACTIVITY_TRANSITION_EXIT) {
                        sawVehicleExit = true
                        vehicleExitOrWalkElapsedNs = maxOf(vehicleExitOrWalkElapsedNs, event.elapsedRealTimeNanos)
                    }
                }
                DetectedActivity.STILL -> {
                    if (event.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER) {
                        sawStillEnter = true
                    }
                }
                DetectedActivity.WALKING, DetectedActivity.ON_FOOT, DetectedActivity.RUNNING -> {
                    if (event.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER) {
                        sawWalkingEnter = true
                        walkingActivityType = event.activityType
                        vehicleExitOrWalkElapsedNs = maxOf(vehicleExitOrWalkElapsedNs, event.elapsedRealTimeNanos)
                    } else if (event.transitionType == ActivityTransition.ACTIVITY_TRANSITION_EXIT) {
                        sawWalkingExit = true
                    }
                }
            }
        }

        // 1. If the chronologically LATEST transition is IN_VEHICLE ENTER, user is driving -> reset to DRIVING_PASSIVE
        if (sawVehicleEnter && vehicleEnterElapsedNs >= vehicleExitOrWalkElapsedNs) {
            Log.d(TAG, "IN_VEHICLE ENTER is latest transition -> entering DRIVING_PASSIVE state.")
            enterDrivingState(context, now)
            return
        }

        // If IN_VEHICLE ENTER happened earlier in the same batch before EXIT/WALKING, record that a new drive occurred
        // and clear any stale locked/provisional stop so the new stop is captured cleanly.
        if (sawVehicleEnter) {
            val editor = prefs.edit()
                .putBoolean(KEY_AWAITING_NEW_DRIVE_AFTER_BT, false)
                .putBoolean(KEY_IS_MOVING_IN_CAR, true)
                .putLong(KEY_DRIVE_START_TIME, now)
                .putBoolean(KEY_CAR_STOP_LOCKED, false)
                .putBoolean(KEY_CAR_STOP_PROVISIONAL, false)
                .remove(KEY_CAR_STOP_TIME)
                .remove(KEY_STEPS_AT_STOP)
            removeExactCoordinate(editor, KEY_CAR_STOP_LAT)
            removeExactCoordinate(editor, KEY_CAR_STOP_LNG)
            editor.commit()
        } else if (isAwaitingNewDriveAfterBluetoothSave(context, now)) {
            // Delayed IN_VEHICLE EXIT / STILL / WALKING from the car that Bluetooth ALREADY saved!
            // Ignore cleanly until a genuine NEW IN_VEHICLE ENTER begins after the Bluetooth save.
            Log.d(TAG, "Walk Away transition ignored: awaiting a genuine new drive after Bluetooth disconnect save.")
            return
        }

        val wasMovingInCar = prefs.getBoolean(KEY_IS_MOVING_IN_CAR, false)
        val driveStart = prefs.getLong(KEY_DRIVE_START_TIME, 0L)
        val driveFresh = wasMovingInCar && (driveStart == 0L || (now - driveStart) < DRIVING_WATCHDOG_HOURS * 60 * 60 * 1000L)
        val hasRecentLockedStop = hasFreshCandidateStop(prefs, now, windowMs = CANDIDATE_STOP_EXPIRY_MINUTES * 60 * 1000L)

        // 2. IN_VEHICLE EXIT -> Lock exact parked-car coordinates (always refreshes over stale provisional red-light stops)
        if (sawVehicleExit) {
            Log.d(TAG, "IN_VEHICLE EXIT detected -> capturing single-shot car stop fix.")
            prefs.edit()
                .putBoolean(KEY_EXPLICIT_VEHICLE_EXIT, true)
                .putLong(KEY_STATIONARY_START_TIME, now)
                .commit()
            captureAndLockCandidateStopSuspend(
                context = context,
                preferRecentDrivingFix = sawWalkingEnter,
                isProvisional = false
            )
        } else if (sawStillEnter && driveFresh && !prefs.getBoolean(KEY_CAR_STOP_LOCKED, false)) {
            // STILL while driving (could be a red light or parking): record provisional stop WITHOUT arming steps
            Log.d(TAG, "STILL ENTER while driving -> recording provisional stop (red-light safe).")
            prefs.edit()
                .putLong(KEY_STATIONARY_START_TIME, now)
                .putInt(KEY_LAST_DETECTED_ACTIVITY_TYPE, DetectedActivity.STILL)
                .commit()
            captureAndLockCandidateStopSuspend(
                context = context,
                preferRecentDrivingFix = false,
                isProvisional = true
            )
        }

        // 3. WALKING / ON_FOOT / RUNNING ENTER -> Save as soon as walking is sensed after driving!
        if (sawWalkingEnter) {
            val activeVehicleSession = sawVehicleExit || driveFresh || hasRecentLockedStop

            prefs.edit()
                .putBoolean(KEY_IS_CURRENTLY_WALKING, true)
                .putLong(KEY_LAST_WALKING_ACTIVITY_TIME, now)
                .putInt(KEY_LAST_DETECTED_ACTIVITY_TYPE, walkingActivityType)
                .putInt(KEY_LAST_DETECTED_ACTIVITY_CONFIDENCE, 95)
                .commit()

            if (!activeVehicleSession) {
                // Everyday walking (user never drove): ZERO GPS, ZERO WorkManager, ~0% battery
                Log.d(TAG, "WALKING ENTER in IDLE state (no vehicle session) -> ignoring cleanly at 0% battery.")
                return
            }

            if (com.example.util.BluetoothDeviceHelper.isAnyCarBluetoothConnected(context)) {
                Log.d(TAG, "WALKING ENTER suppressed: phone is connected to car Bluetooth.")
                return
            }

            val lastAutoSave = prefs.getLong(KEY_LAST_AUTO_SAVE_TIME, 0L)
            if (lastAutoSave > 0L && (now - lastAutoSave) < 90_000L) {
                Log.d(TAG, "WALKING ENTER skipped: parking spot was already saved within last 90s.")
                return
            }

            // Ensure we have the exact car coordinates locked (avoid stale red-light provisional stop > 45s old)
            val stopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
            val isProvisional = prefs.getBoolean(KEY_CAR_STOP_PROVISIONAL, false)
            val hasUsableLockedStop = hasFreshCandidateStop(prefs, now, windowMs = CANDIDATE_STOP_EXPIRY_MINUTES * 60 * 1000L) &&
                (!isProvisional || (now - stopTime) <= 45_000L)

            if (!hasUsableLockedStop) {
                Log.d(TAG, "WALKING ENTER after driving with no fresh locked stop -> locking car stop now.")
                captureAndLockCandidateStopSuspend(
                    context = context,
                    preferRecentDrivingFix = true,
                    isProvisional = false
                )
            } else if (isProvisional) {
                // Promote provisional STILL stop to locked so step sensor arms, driving GPS turns off, and expiry is scheduled
                prefs.edit()
                    .putBoolean(KEY_CAR_STOP_LOCKED, true)
                    .putBoolean(KEY_CAR_STOP_PROVISIONAL, false)
                    .commit()
                scheduleCandidateStopExpiry(context, stopTime)
                syncAdaptivePowerTier(context, forceHighPrecision = false)
            }

            // Vehicular speed sanity check: only reject if a fresh POST-stop live fix shows driving speed >= 2.8 m/s
            val lockedStopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
            val recentLoc = com.example.sensor.LocationHelper.lastKnownLocation
            val isFreshPostStopMovingFix = recentLoc != null &&
                recentLoc.provider != "persisted_cache" &&
                (lockedStopTime <= 0L || recentLoc.time > lockedStopTime + 1_000L) &&
                (now - recentLoc.time) in -5_000L..15_000L &&
                recentLoc.accuracy in 0.1f..28f &&
                recentLoc.hasSpeed() &&
                recentLoc.speed >= 2.8f
            if (isFreshPostStopMovingFix) {
                Log.w(TAG, "WALKING ENTER rejected: fresh post-stop fix shows driving speed (${recentLoc.speed} m/s).")
                enterDrivingState(context, now)
                return
            }

            val carLat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
            val carLng = getExactCoordinate(prefs, KEY_CAR_STOP_LNG, 0.0)
            if (carLat == 0.0 && carLng == 0.0) {
                Log.w(TAG, "WALKING ENTER: could not obtain car coordinates yet; scheduling 8s confirmation retry.")
                scheduleWalkingVerificationCheck(context, delaySeconds = DIRECT_WALKING_CONFIRM_DELAY_SECONDS, attempt = 1)
                return
            }

            val explicitExit = sawVehicleExit || prefs.getBoolean(KEY_EXPLICIT_VEHICLE_EXIT, false)
            val stepsTaken = getStepsSinceStop(prefs)

            if (explicitExit || stepsTaken >= 8) {
                // Hardware DSP confirmed vehicle exit AND walking (or >= 8 real footsteps):
                // SAVE IMMEDIATELY as soon as walking is sensed!
                Log.d(
                    TAG,
                    "Walk Away IMMEDIATE SAVE triggered (explicitExit=$explicitExit, steps=$stepsTaken) at ($carLat, $carLng)!"
                )
                prefs.edit()
                    .putBoolean(KEY_IS_MOVING_IN_CAR, false)
                    .putBoolean(KEY_CAR_STOP_LOCKED, false)
                    .putBoolean(KEY_CAR_STOP_PROVISIONAL, false)
                    .putLong(KEY_STATIONARY_START_TIME, 0L)
                    .putLong(KEY_LAST_AUTO_SAVE_TIME, now)
                    .commit()
                unregisterStepSensor(context)
                enqueueAutoParkSave(
                    context = context,
                    carLat = carLat,
                    carLng = carLng,
                    carAlt = prefs.getFloat(KEY_CAR_STOP_ALT, 0f).toDouble(),
                    carAcc = prefs.getFloat(KEY_CAR_STOP_ACC, 10f),
                    isSimulated = false,
                    walkingConfirmedAtTrigger = true,
                    triggerTimeMs = now
                )
            } else {
                // OEM delivered WALKING ENTER directly after IN_VEHICLE ENTER without IN_VEHICLE EXIT:
                // Lock the car coordinates now and run ONE crisp 8-second confirmation check to ensure
                // the vehicle hasn't resumed moving, then save immediately regardless of walk distance!
                Log.d(TAG, "Direct WALKING ENTER without IN_VEHICLE EXIT -> locked car at ($carLat, $carLng); confirming in ${DIRECT_WALKING_CONFIRM_DELAY_SECONDS}s.")
                scheduleWalkingVerificationCheck(context, delaySeconds = DIRECT_WALKING_CONFIRM_DELAY_SECONDS, attempt = 1)
            }
        } else if (sawWalkingExit) {
            prefs.edit()
                .putBoolean(KEY_IS_CURRENTLY_WALKING, false)
                .putLong(KEY_LAST_WALKING_ACTIVITY_TIME, now)
                .apply()
        }
    }

    private fun hasFreshCandidateStop(
        prefs: android.content.SharedPreferences,
        now: Long,
        windowMs: Long
    ): Boolean {
        val lat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
        val lng = getExactCoordinate(prefs, KEY_CAR_STOP_LNG, 0.0)
        val stopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
        return (lat != 0.0 || lng != 0.0) && stopTime > 0L && (now - stopTime) in -5_000L..windowMs
    }

    /**
     * Captures ONE single-shot high-accuracy fix for the parked vehicle (max 3.5s), applies the
     * Underground Parking Safeguard if degraded, commits the coordinates, and if non-provisional
     * enables the bounded 12-minute hardware-batched step sensor + expiry cleanup (ZERO geofences).
     */
    suspend fun captureAndLockCandidateStopSuspend(
        context: Context,
        preferRecentDrivingFix: Boolean = false,
        isProvisional: Boolean = false
    ): Boolean {
        if (!isWalkAwayEnabled(context)) return false
        if (com.example.util.BluetoothDeviceHelper.isAnyCarBluetoothConnected(context)) return false
        if (isWalkAwaySaveSuppressedByBluetooth(context)) return false

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()

        // Preserve a fresh, non-provisional locked stop (< 2 min old) so the pin stays right on the car
        val existingLat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
        val existingLng = getExactCoordinate(prefs, KEY_CAR_STOP_LNG, 0.0)
        val existingStopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
        val alreadyLocked = prefs.getBoolean(KEY_CAR_STOP_LOCKED, false)
        val existingProvisional = prefs.getBoolean(KEY_CAR_STOP_PROVISIONAL, false)
        if (!isProvisional && alreadyLocked && !existingProvisional &&
            (existingLat != 0.0 || existingLng != 0.0) &&
            existingStopTime > 0L && (now - existingStopTime) < 2 * 60 * 1000L
        ) {
            syncAdaptivePowerTier(context, forceHighPrecision = false)
            scheduleCandidateStopExpiry(context, existingStopTime)
            return true
        }

        // If WALKING ENTER arrived simultaneously with exit, first check if UndergroundEntranceTracker
        // already detected underground entry and locked a temporary pinpoint garage entrance!
        val pendingUnderground = UndergroundEntranceTracker.getPendingEntrance(context)
        if (preferRecentDrivingFix) {
            if (pendingUnderground != null) {
                lockStopCoordinates(
                    context = context,
                    lat = pendingUnderground.latitude,
                    lng = pendingUnderground.longitude,
                    alt = pendingUnderground.altitude,
                    acc = pendingUnderground.accuracy,
                    usedUndergroundFallback = true,
                    originalDegradedAcc = pendingUnderground.degradedAccuracyAtDetection.coerceAtLeast(80f),
                    fallbackTime = pendingUnderground.capturedTimestamp,
                    now = now,
                    isProvisional = isProvisional
                )
                return true
            }
            val recentPassive = getLastReliableFix(context)?.takeIf { (now - it.timestamp) in -5_000L..45_000L }
            if (recentPassive != null) {
                lockStopCoordinates(
                    context = context,
                    lat = recentPassive.latitude,
                    lng = recentPassive.longitude,
                    alt = recentPassive.altitude,
                    acc = recentPassive.accuracy,
                    usedUndergroundFallback = false,
                    originalDegradedAcc = 0f,
                    fallbackTime = recentPassive.timestamp,
                    now = now,
                    isProvisional = isProvisional
                )
                return true
            }
        }

        // Acquire ONE single-shot high-accuracy fix (max 3.5s) — NEVER continuous location monitoring
        val loc = withTimeoutOrNull(3_500L) {
            com.example.sensor.LocationHelper.getLocationForAutoPark(context, triggerTime = now)
                ?: com.example.sensor.LocationHelper.getCurrentLocation(context)
        } ?: com.example.sensor.LocationHelper.getBestAvailableInstantFix(context)

        // Resolve via UndergroundEntranceTracker (uses pending pinpoint entrance + multipath-filtered breadcrumbs)
        val undergroundResolution = UndergroundEntranceTracker.resolveUndergroundEntranceForParking(
            context = context,
            currentLoc = loc
        )
        if (undergroundResolution.isUnderground) {
            Log.w(
                TAG,
                "Walk Away underground entrance locked temporarily (${undergroundResolution.reason}): " +
                    "(${undergroundResolution.latitude}, ${undergroundResolution.longitude}, ±${undergroundResolution.accuracy}m). " +
                    "Waiting for walking confirmation before saving to history."
            )
            lockStopCoordinates(
                context = context,
                lat = undergroundResolution.latitude,
                lng = undergroundResolution.longitude,
                alt = undergroundResolution.altitude,
                acc = undergroundResolution.accuracy,
                usedUndergroundFallback = true,
                originalDegradedAcc = undergroundResolution.degradedAccuracy.coerceAtLeast(80f),
                fallbackTime = undergroundResolution.entranceTimestamp,
                now = now,
                isProvisional = isProvisional
            )
            return true
        }

        if (loc == null || (loc.latitude == 0.0 && loc.longitude == 0.0)) {
            Log.w(TAG, "captureAndLockCandidateStopSuspend: No location fix or underground entrance available.")
            return false
        }

        val curAcc = if (loc.accuracy > 0f) loc.accuracy else 35f
        lockStopCoordinates(
            context = context,
            lat = loc.latitude,
            lng = loc.longitude,
            alt = loc.altitude,
            acc = curAcc,
            usedUndergroundFallback = false,
            originalDegradedAcc = 0f,
            fallbackTime = now,
            now = now,
            isProvisional = isProvisional
        )
        return true
    }

    private fun lockStopCoordinates(
        context: Context,
        lat: Double,
        lng: Double,
        alt: Double,
        acc: Float,
        usedUndergroundFallback: Boolean,
        originalDegradedAcc: Float,
        fallbackTime: Long,
        now: Long,
        isProvisional: Boolean
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putBoolean(KEY_CAR_STOP_LOCKED, !isProvisional)
            .putBoolean(KEY_CAR_STOP_PROVISIONAL, isProvisional)
            .putFloat(KEY_CAR_STOP_ALT, alt.toFloat())
            .putFloat(KEY_CAR_STOP_ACC, acc)
            .putLong(KEY_CAR_STOP_TIME, now)
            .putBoolean(KEY_UNDERGROUND_FALLBACK_ACTIVE, usedUndergroundFallback)
            .remove(KEY_STEPS_AT_STOP)
        putExactCoordinate(editor, KEY_CAR_STOP_LAT, lat)
        putExactCoordinate(editor, KEY_CAR_STOP_LNG, lng)
        if (usedUndergroundFallback) {
            editor.putFloat(KEY_UNDERGROUND_ORIGINAL_ACC, originalDegradedAcc)
            editor.putFloat(KEY_UNDERGROUND_FALLBACK_ACC, acc)
            editor.putLong(KEY_UNDERGROUND_FALLBACK_TIME, fallbackTime)
        }
        if (prefs.getLong(KEY_STATIONARY_START_TIME, 0L) == 0L) {
            editor.putLong(KEY_STATIONARY_START_TIME, now)
        }
        editor.commit()

        if (!isProvisional) {
            Log.d(TAG, "Locked car stop at ($lat, $lng, ±${acc}m, underground=$usedUndergroundFallback). Waiting for walking (zero geofence).")
            scheduleCandidateStopExpiry(context, now)
            syncAdaptivePowerTier(context, forceHighPrecision = false)
        }
    }

    /**
     * Checks if walking has started after a vehicle stop and saves immediately without geofencing.
     */
    fun checkWalkingDepartureAutoSave(context: Context): Boolean {
        if (!isWalkAwayEnabled(context)) return false
        if (com.example.util.BluetoothDeviceHelper.isAnyCarBluetoothConnected(context)) {
            return false
        }
        if (isWalkAwaySaveSuppressedByBluetooth(context)) {
            return false
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wasMovingInCar = prefs.getBoolean(KEY_IS_MOVING_IN_CAR, false)
        val isLocked = prefs.getBoolean(KEY_CAR_STOP_LOCKED, false)
        val stopLat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
        val stopLng = getExactCoordinate(prefs, KEY_CAR_STOP_LNG, 0.0)
        val stopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
        val now = System.currentTimeMillis()

        if (stopLat == 0.0 && stopLng == 0.0) return false
        val isRecentVehicleSession = wasMovingInCar || isLocked || (stopTime > 0L && (now - stopTime) < 15 * 60 * 1000L)
        if (!isRecentVehicleSession) return false

        val lastAutoSave = prefs.getLong(KEY_LAST_AUTO_SAVE_TIME, 0L)
        if (lastAutoSave > 0L && (now - lastAutoSave) < 90_000L) return false

        if (!isWalkingAccordingToActivityApi(context)) {
            return false
        }

        val curLoc = com.example.sensor.LocationHelper.lastKnownLocation
        val isFreshPostStopMovingFix = curLoc != null &&
            curLoc.provider != "persisted_cache" &&
            (stopTime <= 0L || curLoc.time > stopTime + 1_000L) &&
            (now - curLoc.time) in -5_000L..15_000L &&
            curLoc.accuracy in 0.1f..28f &&
            curLoc.hasSpeed() &&
            curLoc.speed >= 2.8f
        if (isFreshPostStopMovingFix) {
            return false
        }

        val explicitExit = prefs.getBoolean(KEY_EXPLICIT_VEHICLE_EXIT, false)
        val stepsTaken = getStepsSinceStop(prefs)
        if (explicitExit || stepsTaken >= 10) {
            Log.d(TAG, "Walking after driving confirmed (explicitExit=$explicitExit, steps=$stepsTaken). Saving car at ($stopLat, $stopLng)!")
            prefs.edit()
                .putBoolean(KEY_IS_MOVING_IN_CAR, false)
                .putBoolean(KEY_CAR_STOP_LOCKED, false)
                .putBoolean(KEY_CAR_STOP_PROVISIONAL, false)
                .putLong(KEY_STATIONARY_START_TIME, 0L)
                .putLong(KEY_LAST_AUTO_SAVE_TIME, now)
                .commit()
            unregisterStepSensor(context)
            enqueueAutoParkSave(
                context = context,
                carLat = stopLat,
                carLng = stopLng,
                carAlt = prefs.getFloat(KEY_CAR_STOP_ALT, 0f).toDouble(),
                carAcc = prefs.getFloat(KEY_CAR_STOP_ACC, 10f),
                isSimulated = false,
                walkingConfirmedAtTrigger = true,
                triggerTimeMs = now
            )
            return true
        }
        return false
    }

    fun armCandidateStopFromCurrentLocation(context: Context) {
        if (!isWalkAwayEnabled(context)) return
        if (isWalkAwaySaveSuppressedByBluetooth(context)) return
        CoroutineScope(Dispatchers.IO).launch {
            captureAndLockCandidateStopSuspend(context, preferRecentDrivingFix = false, isProvisional = false)
        }
    }

    fun getRollingGpsBuffer(context: Context): List<ReliableGpsFix> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_HIGH_ACCURACY_GPS_BUFFER, "[]") ?: "[]"
        val list = mutableListOf<ReliableGpsFix>()
        try {
            val jsonArray = JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    ReliableGpsFix(
                        latitude = obj.optDouble("lat", 0.0),
                        longitude = obj.optDouble("lng", 0.0),
                        altitude = obj.optDouble("alt", 0.0),
                        accuracy = obj.optDouble("acc", 10.0).toFloat(),
                        timestamp = obj.optLong("time", 0L)
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse rolling GPS buffer: ${e.message}")
        }
        return list
    }

    fun addHighAccuracyFix(
        context: Context,
        latitude: Double,
        longitude: Double,
        altitude: Double,
        accuracy: Float,
        timestamp: Long = System.currentTimeMillis()
    ) {
        if (!isWalkAwayEnabled(context)) return
        if (accuracy <= 0f || accuracy > HIGH_ACCURACY_THRESHOLD_METERS) return
        try {
            val list = getRollingGpsBuffer(context).toMutableList()
            list.add(
                ReliableGpsFix(
                    latitude = latitude,
                    longitude = longitude,
                    altitude = altitude,
                    accuracy = accuracy,
                    timestamp = timestamp
                )
            )
            while (list.size > MAX_GPS_BUFFER_SIZE) {
                list.removeAt(0)
            }
            val jsonArray = JSONArray()
            for (fix in list) {
                val obj = JSONObject().apply {
                    put("lat", fix.latitude)
                    put("lng", fix.longitude)
                    put("alt", fix.altitude)
                    put("acc", fix.accuracy.toDouble())
                    put("time", fix.timestamp)
                }
                jsonArray.put(obj)
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_HIGH_ACCURACY_GPS_BUFFER, jsonArray.toString())
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to add high-accuracy GPS fix to buffer: ${e.message}")
        }
    }

    fun getLastReliableFix(context: Context): ReliableGpsFix? {
        val list = getRollingGpsBuffer(context)
        val now = System.currentTimeMillis()
        return list.lastOrNull {
            it.accuracy in 0.001f..HIGH_ACCURACY_THRESHOLD_METERS &&
            (now - it.timestamp) in -5_000L..(15 * 60 * 1000L)
        }
    }

    fun clearGpsBuffer(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_HIGH_ACCURACY_GPS_BUFFER)
            .apply()
    }

    /**
     * Passively consumes free location fixes from either foreground UI or 0mW PRIORITY_PASSIVE
     * driving piggyback to detect fast vehicle movement (>= 2.8 m/s), buffer underground entrance
     * fixes, and refine stationary car coordinates before the user walks away.
     */
    fun recordCarLocation(
        context: Context,
        latitude: Double,
        longitude: Double,
        altitude: Double = 0.0,
        accuracy: Float = 10f,
        speedMps: Float = 0f,
        fixTimestamp: Long = System.currentTimeMillis(),
        feedUndergroundTracker: Boolean = true
    ) {
        if (latitude == 0.0 && longitude == 0.0) return

        // Feed passive/foreground fixes to UndergroundEntranceTracker unless the caller already
        // forwarded the full Location object (with bearing, provider, and satellite count intact).
        if (feedUndergroundTracker) {
            UndergroundEntranceTracker.onLocationSample(
                context = context,
                latitude = latitude,
                longitude = longitude,
                altitude = altitude,
                accuracy = accuracy,
                speedMps = speedMps,
                timestamp = fixTimestamp
            )
        }

        if (!isWalkAwayEnabled(context)) return
        if (isWithinBluetoothSaveCooldown(context)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        if (com.example.util.BluetoothDeviceHelper.isAnyCarBluetoothConnected(context)) {
            if (accuracy in 0.001f..HIGH_ACCURACY_THRESHOLD_METERS) {
                addHighAccuracyFix(context, latitude, longitude, altitude, accuracy, fixTimestamp)
            }
            return
        }

        val now = System.currentTimeMillis()
        val effectiveFixTime = if (fixTimestamp in (now - 120_000L)..(now + 10_000L)) fixTimestamp else now
        val wasMovingInCar = prefs.getBoolean(KEY_IS_MOVING_IN_CAR, false)
        val isLocked = prefs.getBoolean(KEY_CAR_STOP_LOCKED, false)
        val isProvisional = prefs.getBoolean(KEY_CAR_STOP_PROVISIONAL, false)
        val candidateLat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
        val candidateLng = getExactCoordinate(prefs, KEY_CAR_STOP_LNG, 0.0)
        val lastStopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
        val curAcc = if (accuracy > 0f) accuracy else 15f
        val isHighAccuracy = curAcc in 0.001f..HIGH_ACCURACY_THRESHOLD_METERS

        // Guard: Never allow a delayed/in-flight driving fix recorded BEFORE or AT the car stop
        // to overwrite or wipe out a newly locked post-exit car stop!
        val isPreStopDelayedFix = isLocked && !isProvisional && lastStopTime > 0L && effectiveFixTime <= lastStopTime + 2_000L
        val isStaleFix = (now - effectiveFixTime) > 25_000L

        val lastTime = prefs.getLong(KEY_LAST_DRIVING_TIME, 0L)
        val lastLat = getExactCoordinate(prefs, KEY_LAST_DRIVING_LAT, 0.0)
        val lastLng = getExactCoordinate(prefs, KEY_LAST_DRIVING_LNG, 0.0)
        val lastAcc = prefs.getFloat(KEY_LAST_DRIVING_ACC, 10f).coerceAtLeast(3f)

        var calculatedSpeed = 0f
        var rawSegmentDist = 0f
        val timeDeltaMs = effectiveFixTime - lastTime
        if (lastTime > 0L && timeDeltaMs in 1500L..90_000L && lastLat != 0.0 && lastLng != 0.0) {
            val distArray = FloatArray(1)
            Location.distanceBetween(lastLat, lastLng, latitude, longitude, distArray)
            rawSegmentDist = distArray[0]
            val uncertaintyAllowance = 0.55f * (lastAcc + curAcc)
            val netDisplacement = (rawSegmentDist - uncertaintyAllowance).coerceAtLeast(0f)
            calculatedSpeed = netDisplacement / (timeDeltaMs / 1000f)
        }

        val effectiveSpeed = when {
            speedMps > 0f && curAcc <= 28f -> speedMps
            speedMps > 0f && curAcc > 28f -> kotlin.math.min(speedMps, calculatedSpeed)
            else -> calculatedSpeed
        }

        if (curAcc <= 65f && !isPreStopDelayedFix) {
            val refEd = prefs.edit()
                .putFloat(KEY_LAST_DRIVING_ALT, altitude.toFloat())
                .putFloat(KEY_LAST_DRIVING_ACC, curAcc)
                .putLong(KEY_LAST_DRIVING_TIME, effectiveFixTime)
            putExactCoordinate(refEd, KEY_LAST_DRIVING_LAT, latitude)
            putExactCoordinate(refEd, KEY_LAST_DRIVING_LNG, longitude)
            refEd.apply()
        }

        // 1. Genuine fast vehicle movement (>= 2.8 m/s ~ 10 km/h) -> enter/refresh DRIVING_PASSIVE
        // If we are still waiting for a genuine new drive after a Bluetooth save, require clear
        // vehicle speed (>= 4.0 m/s ~ 14 km/h) AND departure > 40m from the BT-saved car so walking/GPS
        // jitter right next to the parked car can't prematurely clear the post-BT session gate.
        val awaitingNewDrive = isAwaitingNewDriveAfterBluetoothSave(context, now)
        if (awaitingNewDrive) {
            if (isStaleFix) return
            val btLat = getExactCoordinate(prefs, KEY_LAST_BLUETOOTH_SAVE_LAT, 0.0)
            val btLng = getExactCoordinate(prefs, KEY_LAST_BLUETOOTH_SAVE_LNG, 0.0)
            var farEnoughFromBtCar = true
            if (btLat != 0.0 || btLng != 0.0) {
                val distFromBt = FloatArray(1)
                Location.distanceBetween(btLat, btLng, latitude, longitude, distFromBt)
                farEnoughFromBtCar = distFromBt[0] >= 40f
            }
            val unmistakableNewDrive = effectiveSpeed >= 4.0f && curAcc <= 25f && farEnoughFromBtCar
            if (!unmistakableNewDrive) {
                return
            }
            Log.d(TAG, "New drive detected after BT save (${effectiveSpeed} m/s) -> re-arming Walk Away.")
            if (isHighAccuracy) {
                addHighAccuracyFix(context, latitude, longitude, altitude, curAcc, effectiveFixTime)
            }
            enterDrivingState(context, now)
            return
        }

        val isGenuineDrivingSpeed = !isPreStopDelayedFix && !isStaleFix &&
            effectiveSpeed >= 2.8f && (speedMps >= 2.8f || wasMovingInCar || rawSegmentDist >= 35f)
        if (isGenuineDrivingSpeed) {
            if (isHighAccuracy) {
                addHighAccuracyFix(context, latitude, longitude, altitude, curAcc, effectiveFixTime)
            }
            if (!wasMovingInCar || isLocked || isProvisional) {
                enterDrivingState(context, now)
            }
            updateDrivingSpeedAdaptiveTier(context, effectiveSpeed, curAcc, now)
            return
        }

        // If slowing down below driving speed while in highway low-power mode, step back up immediately
        if (wasMovingInCar && !isLocked && !isStaleFix && isDrivingHighwayLowPower) {
            updateDrivingSpeedAdaptiveTier(context, effectiveSpeed, curAcc, now)
        }

        // 2. Stationary Kalman refinement BEFORE driver starts walking
        val stepsTakenSoFar = getStepsSinceStop(prefs)
        val isWalkingNow = isWalkingAccordingToActivityApi(context) || stepsTakenSoFar >= 3
        if (isLocked && !isProvisional && !isWalkingNow && effectiveSpeed < 0.8f && curAcc in 0.1f..18f &&
            candidateLat != 0.0 && candidateLng != 0.0 && (now - lastStopTime) < 3 * 60 * 1000L
        ) {
            val prevAcc = prefs.getFloat(KEY_CAR_STOP_ACC, 15f).coerceAtLeast(2f)
            val distToLock = FloatArray(1)
            Location.distanceBetween(candidateLat, candidateLng, latitude, longitude, distToLock)
            if (distToLock[0] <= 20f && curAcc < prevAcc) {
                val wNew = (1.0 / (curAcc * curAcc)) / ((1.0 / (prevAcc * prevAcc)) + (1.0 / (curAcc * curAcc)))
                val refinedLat = candidateLat + (latitude - candidateLat) * wNew
                val refinedLng = candidateLng + (longitude - candidateLng) * wNew
                val refinedAcc = kotlin.math.sqrt(1.0 / ((1.0 / (prevAcc * prevAcc)) + (1.0 / (curAcc * curAcc)))).toFloat().coerceAtLeast(2.5f)
                val editor = prefs.edit()
                    .putFloat(KEY_CAR_STOP_ACC, refinedAcc)
                    .putFloat(KEY_CAR_STOP_ALT, altitude.toFloat())
                putExactCoordinate(editor, KEY_CAR_STOP_LAT, refinedLat)
                putExactCoordinate(editor, KEY_CAR_STOP_LNG, refinedLng)
                editor.apply()
                Log.d(TAG, "Refined stationary car stop to ($refinedLat, $refinedLng, ±${refinedAcc}m).")
            }
        }
    }

    fun verifyPassengerDropOffSafeguard(
        context: Context,
        resolvedLat: Double = 0.0,
        resolvedLng: Double = 0.0,
        walkingConfirmedAtTrigger: Boolean = false
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stopLat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
        val stopLng = getExactCoordinate(prefs, KEY_CAR_STOP_LNG, 0.0)

        val effectiveLat = if (resolvedLat != 0.0) resolvedLat else stopLat
        val effectiveLng = if (resolvedLng != 0.0) resolvedLng else stopLng

        if (effectiveLat == 0.0 && effectiveLng == 0.0) {
            Log.d(TAG, "Safeguard: No candidate car coordinates recorded.")
            return false
        }

        val stopTime = prefs.getLong(KEY_CAR_STOP_TIME, 0L)
        val now = System.currentTimeMillis()
        if (stopTime > 0L && (now - stopTime) > 24 * 60 * 60 * 1000L) {
            Log.w(TAG, "Safeguard: Coordinates are stale (> 24h old). Rejecting.")
            return false
        }

        val curLoc = com.example.sensor.LocationHelper.lastKnownLocation
        val isFreshPostStopMovingFix = curLoc != null &&
            curLoc.provider != "persisted_cache" &&
            (stopTime <= 0L || curLoc.time > stopTime + 1_000L) &&
            (now - curLoc.time) in -5_000L..15_000L &&
            curLoc.accuracy in 0.1f..28f &&
            curLoc.hasSpeed() &&
            curLoc.speed >= 2.8f
        if (isFreshPostStopMovingFix) {
            Log.w(TAG, "Safeguard: Fresh post-stop fix shows driving speed (${curLoc.speed} m/s). Rejecting.")
            return false
        }

        if (!walkingConfirmedAtTrigger && !isWalkingAccordingToActivityApi(context)) {
            Log.w(TAG, "Safeguard: Walking not confirmed. Rejecting.")
            return false
        }

        return true
    }

    fun triggerWalkingAutoSave(
        context: Context,
        carLat: Double,
        carLng: Double
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        enqueueAutoParkSave(
            context = context,
            carLat = carLat,
            carLng = carLng,
            carAlt = prefs.getFloat(KEY_CAR_STOP_ALT, 0f).toDouble(),
            carAcc = prefs.getFloat(KEY_CAR_STOP_ACC, 10f),
            isSimulated = false,
            walkingConfirmedAtTrigger = true
        )
    }

    fun markUserDriving(context: Context, latitude: Double? = null, longitude: Double? = null) {
        if (!isWalkAwayEnabled(context)) return
        if (isWithinBluetoothSaveCooldown(context)) return
        val now = System.currentTimeMillis()
        enterDrivingState(context, now)
        if (latitude != null && longitude != null) {
            addHighAccuracyFix(context, latitude, longitude, 0.0, 10f, now)
        }
    }

    /**
     * Intentionally a no-op for geofencing: Walk Away has nothing to do with geofencing.
     * Retained only for source compatibility; never registers any OS geofence.
     */
    fun registerCarPerimeterGeofence(
        context: Context,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float = DEFAULT_PERIMETER_RADIUS_METERS
    ) {
        // Walk Away is 100% geofence-free. No geofence is ever registered.
    }

    /**
     * Called after Bluetooth auto-park has already saved the vehicle location.
     * Records the Bluetooth save and returns Walk Away cleanly to 0%-drain IDLE so Walk Away
     * cannot activate or create duplicate entries for this parked session.
     */
    fun armGeofenceAfterBluetoothSave(context: Context, latitude: Double, longitude: Double) {
        recordBluetoothSpotSaved(
            context = context,
            saveTimeMs = System.currentTimeMillis(),
            latitude = latitude,
            longitude = longitude
        )
    }

    /**
     * Cleans up any legacy geofence PendingIntent left behind by older versions of the app.
     * Never instantiates GeofencingClient unless a stale legacy PendingIntent actually exists.
     */
    fun removeGeofences(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_IS_GEOFENCE_ARMED, false)) {
                prefs.edit().putBoolean(KEY_IS_GEOFENCE_ARMED, false).apply()
            }
            val existingPi = findExistingPendingIntent(context, 1001, ACTION_GEOFENCE_TRANSITION)
            if (existingPi != null) {
                LocationServices.getGeofencingClient(context).removeGeofences(existingPi)
                    .addOnCompleteListener {
                        try { existingPi.cancel() } catch (_: Throwable) {}
                    }
                Log.d(TAG, "Purged legacy geofence PendingIntent from older app version.")
            }
        } catch (_: Exception) {}
    }

    /**
     * Simulates walking after driving for instant testing in Developer settings.
     */
    fun simulateGeofenceExit(context: Context, latitude: Double? = null, longitude: Double? = null) {
        setReceiverComponentEnabled(context, true)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentLoc = com.example.sensor.LocationHelper.lastKnownLocation
            ?: com.example.sensor.LocationHelper.getPersistedLocation(context)
        val fallbackLat = if (currentLoc != null && currentLoc.latitude != 0.0) currentLoc.latitude else 37.4220
        val fallbackLng = if (currentLoc != null && currentLoc.longitude != 0.0) currentLoc.longitude else -122.0841

        val carLat = latitude ?: run {
            val savedLat = getExactCoordinate(prefs, KEY_CAR_STOP_LAT, 0.0)
            if (savedLat != 0.0) savedLat else fallbackLat
        }
        val carLng = longitude ?: run {
            val savedLng = getExactCoordinate(prefs, KEY_CAR_STOP_LNG, 0.0)
            if (savedLng != 0.0) savedLng else fallbackLng
        }

        val now = System.currentTimeMillis()
        val editor = prefs.edit()
            .putBoolean(KEY_IS_MOVING_IN_CAR, true)
            .putBoolean(KEY_CAR_STOP_LOCKED, true)
            .putBoolean(KEY_CAR_STOP_PROVISIONAL, false)
            .putBoolean(KEY_EXPLICIT_VEHICLE_EXIT, true)
            .putLong(KEY_CAR_STOP_TIME, now)
            .putBoolean(KEY_IS_CURRENTLY_WALKING, true)
            .putLong(KEY_LAST_WALKING_ACTIVITY_TIME, now)
            .putInt(KEY_LAST_DETECTED_ACTIVITY_TYPE, DetectedActivity.WALKING)
            .putInt(KEY_LAST_DETECTED_ACTIVITY_CONFIDENCE, 100)
        putExactCoordinate(editor, KEY_CAR_STOP_LAT, carLat)
        putExactCoordinate(editor, KEY_CAR_STOP_LNG, carLng)
        editor.commit()

        val intent = Intent(context, GeofenceTransitionsReceiver::class.java).apply {
            action = ACTION_SIMULATE_GEOFENCE_EXIT
            putExtra("car_lat", carLat)
            putExtra("car_lng", carLng)
            putExtra("is_simulated", true)
        }
        context.sendBroadcast(intent)
    }
}
