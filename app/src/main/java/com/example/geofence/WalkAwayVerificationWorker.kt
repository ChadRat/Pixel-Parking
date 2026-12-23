package com.example.geofence

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.sensor.LocationHelper
import com.example.util.BluetoothDeviceHelper
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Bounded, zero-geofence, zero-continuous-location WorkManager worker for Walk Away.
 *
 * Handles three self-terminating jobs:
 * 1. MODE_VERIFY_WALKING: Runs ONCE ~8s after a direct WALKING/ON_FOOT ENTER (when an OEM skipped
 *    IN_VEHICLE EXIT) to confirm the user has not resumed driving (not back in IN_VEHICLE, not on
 *    car Bluetooth, and single-shot speed < 2.8 m/s). Once confirmed, saves the locked car spot
 *    immediately regardless of how short the walk was!
 * 2. MODE_EXPIRE_CANDIDATE_STOP: Runs 12 minutes after a vehicle exit to guarantee step sensors
 *    and transient stop state always return to pure 0%-drain IDLE standby.
 * 3. MODE_EXPIRE_DRIVING_SESSION: Safety watchdog (3h) that decays stale IN_VEHICLE state and
 *    releases the 0mW passive driving listener if a vehicle exit event was missed.
 */
class WalkAwayVerificationWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "WalkAwayVerifyWorker"
        const val KEY_MODE = "mode"
        const val KEY_ATTEMPT = "attempt"
        const val KEY_EXPECTED_STOP_TIME = "expected_stop_time"

        const val MODE_VERIFY_WALKING = "verify_walking"
        const val MODE_EXPIRE_CANDIDATE_STOP = "expire_candidate_stop"
        const val MODE_EXPIRE_DRIVING_SESSION = "expire_driving_session"

        const val UNIQUE_VERIFY_WORK = "WalkAwayVerifyWalkingWork"
        const val UNIQUE_EXPIRE_STOP_WORK = "WalkAwayExpireStopWork"
        const val UNIQUE_EXPIRE_DRIVE_WORK = "WalkAwayExpireDriveWork"
    }

    override suspend fun doWork(): Result {
        if (!GeofenceManager.isWalkAwayEnabled(context)) {
            GeofenceManager.stopGeofenceWalkingAutoPark(context)
            return Result.success()
        }

        val mode = inputData.getString(KEY_MODE) ?: MODE_VERIFY_WALKING
        return when (mode) {
            MODE_EXPIRE_CANDIDATE_STOP -> handleExpireCandidateStop()
            MODE_EXPIRE_DRIVING_SESSION -> handleExpireDrivingSession()
            else -> handleVerifyWalking()
        }
    }

    private fun handleExpireCandidateStop(): Result {
        val prefs = context.getSharedPreferences(GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)
        val expectedStopTime = inputData.getLong(KEY_EXPECTED_STOP_TIME, 0L)
        val currentStopTime = prefs.getLong(GeofenceManager.KEY_CAR_STOP_TIME, 0L)
        val isMovingInCar = prefs.getBoolean(GeofenceManager.KEY_IS_MOVING_IN_CAR, false)

        if (expectedStopTime > 0L && currentStopTime > expectedStopTime) {
            return Result.success()
        }
        if (isMovingInCar && currentStopTime == 0L) {
            return Result.success()
        }

        Log.d(TAG, "Candidate stop window expired (12m) with no walk-away. Returning to 0%-drain IDLE.")
        GeofenceManager.clearCandidateParkingState(context)
        return Result.success()
    }

    private fun handleExpireDrivingSession(): Result {
        val prefs = context.getSharedPreferences(GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val driveStart = prefs.getLong(GeofenceManager.KEY_DRIVE_START_TIME, 0L)
        val isLocked = prefs.getBoolean(GeofenceManager.KEY_CAR_STOP_LOCKED, false)
        if (!isLocked && driveStart > 0L && (now - driveStart) >= 2 * 60 * 60 * 1000L) {
            Log.d(TAG, "Driving watchdog expired after 3h without exit. Returning to 0%-drain IDLE.")
            GeofenceManager.clearCandidateParkingState(context)
        }
        return Result.success()
    }

    private suspend fun handleVerifyWalking(): Result {
        val prefs = context.getSharedPreferences(GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()

        // 1. Suppress immediately if connected to car Bluetooth or while this parked session belongs to Bluetooth
        if (BluetoothDeviceHelper.isAnyCarBluetoothConnected(context)) {
            Log.d(TAG, "VerifyWalking: Car Bluetooth connected. Suppressing.")
            return Result.success()
        }
        if (GeofenceManager.isWalkAwaySaveSuppressedByBluetooth(context, now)) {
            Log.d(TAG, "VerifyWalking: Suppressed after Bluetooth disconnect save. Aborting.")
            GeofenceManager.clearCandidateParkingState(context)
            return Result.success()
        }

        // 2. Deduplication guard: if already saved within last 90 seconds, we are done
        val lastAutoSave = prefs.getLong(GeofenceManager.KEY_LAST_AUTO_SAVE_TIME, 0L)
        if (lastAutoSave > 0L && (now - lastAutoSave) < 90_000L) {
            Log.d(TAG, "VerifyWalking: Already auto-saved recently. Skipping.")
            return Result.success()
        }

        // 3. Check if user resumed driving after the stop was captured
        val stopTime = prefs.getLong(GeofenceManager.KEY_CAR_STOP_TIME, 0L)
        val driveStart = prefs.getLong(GeofenceManager.KEY_DRIVE_START_TIME, 0L)
        if (driveStart > stopTime && stopTime > 0L && prefs.getBoolean(GeofenceManager.KEY_IS_MOVING_IN_CAR, false)) {
            Log.d(TAG, "VerifyWalking: User resumed driving after stop. Aborting.")
            return Result.success()
        }

        // 4. Ensure we have valid car stop coordinates (or capture a single-shot fix now if missed earlier)
        var carLat = GeofenceManager.getExactCoordinate(prefs, GeofenceManager.KEY_CAR_STOP_LAT, 0.0)
        var carLng = GeofenceManager.getExactCoordinate(prefs, GeofenceManager.KEY_CAR_STOP_LNG, 0.0)
        var carAlt = prefs.getFloat(GeofenceManager.KEY_CAR_STOP_ALT, 0f).toDouble()
        var carAcc = prefs.getFloat(GeofenceManager.KEY_CAR_STOP_ACC, 10f)

        // Perform ONE bounded single-shot check (<= 3s) to verify the user is NOT at driving speed
        val verifyStartMs = System.currentTimeMillis()
        val currentFix = withTimeoutOrNull(3_000L) {
            LocationHelper.getLocationForAutoPark(context, triggerTime = verifyStartMs)
                ?: LocationHelper.getCurrentLocation(context)
        } ?: LocationHelper.getBestAvailableInstantFix(context)

        val currentFixAgeMs = if (currentFix != null && currentFix.time > 0L) (System.currentTimeMillis() - currentFix.time) else Long.MAX_VALUE
        val isFreshPostStopLiveFix = currentFix != null &&
            currentFix.provider != "persisted_cache" &&
            currentFix.time > maxOf(stopTime, verifyStartMs - 12_000L) &&
            currentFixAgeMs in -5_000L..12_000L &&
            currentFix.accuracy in 0.1f..28f

        if (isFreshPostStopLiveFix && currentFix.hasSpeed() && currentFix.speed >= 2.8f) {
            Log.w(TAG, "VerifyWalking: Fresh post-stop fix shows vehicle speed (${currentFix.speed} m/s). Aborting false trigger and resetting to DRIVING.")
            GeofenceManager.markUserDriving(context)
            return Result.success()
        }

        if (carLat == 0.0 && carLng == 0.0 && currentFix != null && (currentFix.latitude != 0.0 || currentFix.longitude != 0.0)) {
            carLat = currentFix.latitude
            carLng = currentFix.longitude
            carAlt = currentFix.altitude
            carAcc = currentFix.accuracy
        }

        if (carLat == 0.0 && carLng == 0.0) {
            Log.w(TAG, "VerifyWalking: No valid car coordinates available. Exiting.")
            return Result.success()
        }

        // 5. Confirm walking was detected recently (within 2 minutes) or via hardware footsteps
        val stepsTaken = GeofenceManager.getStepsSinceStop(prefs)
        val isWalkingConfirmed = GeofenceManager.isWalkingAccordingToActivityApi(context) || stepsTaken >= 6
        if (!isWalkingConfirmed) {
            Log.d(TAG, "VerifyWalking: Walking signal no longer valid (steps=$stepsTaken). Aborting.")
            return Result.success()
        }

        // Confirmed: user drove, started walking, and did NOT resume driving -> SAVE IMMEDIATELY!
        // Works even for short walks (e.g. 5-10m into a coffee shop or home) with ZERO geofencing!
        Log.d(TAG, "VerifyWalking CONFIRMED walk-away after driving (steps=$stepsTaken). Saving car at ($carLat, $carLng)!")
        prefs.edit()
            .putBoolean(GeofenceManager.KEY_IS_MOVING_IN_CAR, false)
            .putBoolean(GeofenceManager.KEY_CAR_STOP_LOCKED, false)
            .putLong(GeofenceManager.KEY_STATIONARY_START_TIME, 0L)
            .putLong(GeofenceManager.KEY_LAST_AUTO_SAVE_TIME, now)
            .commit()
        GeofenceManager.unregisterStepSensor(context)
        GeofenceManager.enqueueAutoParkSave(
            context = context,
            carLat = carLat,
            carLng = carLng,
            carAlt = carAlt,
            carAcc = carAcc,
            isSimulated = false,
            walkingConfirmedAtTrigger = true,
            triggerTimeMs = now
        )
        return Result.success()
    }
}
