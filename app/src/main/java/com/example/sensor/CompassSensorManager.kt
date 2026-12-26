package com.example.sensor

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import com.example.util.HapticHelper
import com.example.util.HapticProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class CompassState(
    val azimuthDegrees: Float = 0f, // 0..360 where 0 is True North (when location known)
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val isAlignedWithTarget: Boolean = false,
    val needsCalibration: Boolean = false,
    val hasMagneticInterference: Boolean = false
) {
    val cardinalDirection: String
        get() {
            if (!azimuthDegrees.isFinite()) return "North"
            val normalized = ((azimuthDegrees % 360f) + 360f) % 360f
            val index = (((normalized + 22.5f) % 360f) / 45f).toInt()
            return when (index) {
                0 -> "North"
                1 -> "North-East"
                2 -> "East"
                3 -> "South-East"
                4 -> "South"
                5 -> "South-West"
                6 -> "West"
                7 -> "North-West"
                else -> "North"
            }
        }
}

class CompassSensorManager(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    var hapticProfile: HapticProfile = HapticProfile.AUTO
    var waypointHapticMode: WaypointHapticMode = WaypointHapticMode.AUTO_ADAPTIVE
    @Volatile
    var waypointHapticsActive: Boolean = false

    val adaptiveHapticScheduler = AdaptiveWaypointHapticScheduler(context)

    private val _compassState = MutableStateFlow(CompassState())
    val compassState: StateFlow<CompassState> = _compassState.asStateFlow()

    @Volatile
    private var targetBearing: Float? = null
    private var lastVibratedTimestamp = 0L
    @Volatile
    private var magneticDeclinationDeg: Float = 0f

    private val sensorLock = Any()
    private val rotationMatrix = FloatArray(9)
    private val displayRemappedMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val remappedAngles = FloatArray(3)
    private var smoothedAzimuth = 0f

    private var instabilitySpikeCount = 0
    private var lastRawAzimuth = 0f
    private var lastSampleTimestamp = 0L
    private var lastEmitTimestamp = 0L
    private var isUserDismissedCalibration = false
    private var isUserDismissedInterference = false
    private var isManualCalibrationActive = false
    private val gravityValues = FloatArray(3)
    private var hasGravity = false
    private val geomagneticValues = FloatArray(3)
    private var hasGeomagnetic = false

    private var hasRotationVector = false
    private var hasMagnetometer = false
    private var magAccuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    private var currentMagInterference = false
    @Volatile
    private var isListening = false

    /**
     * Updates True North magnetic declination using Android's GeomagneticField model for the latest GPS fix.
     */
    fun updateLocation(location: Location?) {
        if (location == null || !location.latitude.isFinite() || !location.longitude.isFinite()) return
        if (location.latitude == 0.0 && location.longitude == 0.0) return
        try {
            val field = GeomagneticField(
                location.latitude.toFloat(),
                location.longitude.toFloat(),
                location.altitude.toFloat(),
                System.currentTimeMillis()
            )
            val dec = field.declination
            if (dec.isFinite()) {
                magneticDeclinationDeg = dec
            }
        } catch (_: Exception) {}
    }

    private fun getDisplayRotation(): Int {
        return try {
            val dm = context.getSystemService(android.hardware.display.DisplayManager::class.java)
            dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        } catch (_: Throwable) {
            Surface.ROTATION_0
        }
    }

    fun triggerManualCalibration() {
        isUserDismissedCalibration = false
        isUserDismissedInterference = false
        isManualCalibrationActive = true
        instabilitySpikeCount = 0
        // Restart sensor listening to reset OS-level magnetic sensor matrix and buffers
        stopListening()
        startListening()
        _compassState.value = _compassState.value.copy(needsCalibration = true)
        HapticHelper.performClickTick(context, hapticProfile)
    }

    fun dismissCalibration() {
        isManualCalibrationActive = false
        isUserDismissedCalibration = true
        isUserDismissedInterference = true
        instabilitySpikeCount = 0
        _compassState.value = _compassState.value.copy(
            needsCalibration = false,
            hasMagneticInterference = false
        )
        HapticHelper.performConfirmationHaptic(context, hapticProfile)
    }

    fun setTargetBearing(bearing: Float?) {
        val sanitized = bearing?.takeIf { it.isFinite() }
        val prev = this.targetBearing
        this.targetBearing = sanitized
        if (sanitized == null && prev != null) {
            cancelVibration()
        }
    }

    fun cancelVibration() {
        HapticHelper.cancelVibration(context)
    }

    fun startListening() {
        synchronized(sensorLock) {
            if (isListening) return
            val mgr = sensorManager ?: return
            try {
                val rotationVectorSensor = mgr.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                val magSensor = mgr.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
                hasRotationVector = rotationVectorSensor != null
                hasMagnetometer = magSensor != null

                if (rotationVectorSensor != null) {
                    mgr.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
                } else {
                    // Fallback to Accelerometer + Magnetic field sensors
                    val accelSensor = mgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                    if (accelSensor != null) mgr.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
                }

                // Register magnetic field sensor: use low-power 500ms hardware FIFO batching when rotation vector is available
                // since magnetometer is only needed to detect strong magnetic interference in that mode.
                if (magSensor != null) {
                    if (hasRotationVector) {
                        mgr.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_NORMAL, 500_000)
                    } else {
                        mgr.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI)
                    }
                }
                isListening = true
            } catch (_: Throwable) {
                runCatching { mgr.unregisterListener(this) }
                isListening = false
            }
        }
    }

    fun stopListening() {
        synchronized(sensorLock) {
            if (!isListening) return
            cancelVibration()
            try {
                sensorManager?.unregisterListener(this)
            } catch (_: Throwable) {}
            isListening = false
            hasGravity = false
            hasGeomagnetic = false
            lastSampleTimestamp = 0L
            lastEmitTimestamp = 0L
            if (!smoothedAzimuth.isFinite()) {
                smoothedAzimuth = 0f
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val values = event.values ?: return
        if (values.size < 3) return
        if (!values[0].isFinite() || !values[1].isFinite() || !values[2].isFinite()) return

        try {
            if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                for (i in 3 until values.size) {
                    if (!values[i].isFinite()) return
                }
                if (!hasMagnetometer) {
                    magAccuracy = event.accuracy
                }
                SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                processRotationMatrix(magAccuracy)
            } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                System.arraycopy(values, 0, gravityValues, 0, 3)
                hasGravity = true
                if (!hasRotationVector && hasGeomagnetic) {
                    if (SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, geomagneticValues)) {
                        processRotationMatrix(magAccuracy)
                    }
                }
            } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                System.arraycopy(values, 0, geomagneticValues, 0, 3)
                hasGeomagnetic = true
                magAccuracy = event.accuracy

                // Detect magnetic interference (Earth's magnetic field is ~25 to 65 microteslas)
                val vx = values[0]
                val vy = values[1]
                val vz = values[2]
                val magSq = vx * vx + vy * vy + vz * vz
                currentMagInterference = magSq > 22500f || magSq < 25f

                if (!hasRotationVector && hasGravity) {
                    if (SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, geomagneticValues)) {
                        processRotationMatrix(magAccuracy)
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun processRotationMatrix(accuracy: Int) {
        for (i in rotationMatrix.indices) {
            if (!rotationMatrix[i].isFinite()) return
        }

        // Always use original physical pitch and roll for UI consistency
        SensorManager.getOrientation(rotationMatrix, orientationAngles)
        val originalPitch = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
        val originalRoll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
        if (!originalPitch.isFinite() || !originalRoll.isFinite()) return

        // Remap rotation matrix for current screen orientation (portrait/landscape) BEFORE evaluating
        // upright camera-axis fallback so landscape upright readings stay right-handed and accurate.
        val remappedOk = when (getDisplayRotation()) {
            Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_Y,
                SensorManager.AXIS_MINUS_X,
                displayRemappedMatrix
            )
            Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_MINUS_X,
                SensorManager.AXIS_MINUS_Y,
                displayRemappedMatrix
            )
            Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_MINUS_Y,
                SensorManager.AXIS_X,
                displayRemappedMatrix
            )
            else -> {
                System.arraycopy(rotationMatrix, 0, displayRemappedMatrix, 0, 9)
                true
            }
        }
        if (!remappedOk) {
            System.arraycopy(rotationMatrix, 0, displayRemappedMatrix, 0, 9)
        }

        // Dynamically select the most horizontal axis to avoid gimbal lock and backwards readings
        // displayRemappedMatrix[7] is the Up component of the Screen Y axis (Top)
        // displayRemappedMatrix[8] is the Up component of the Screen Z axis (Normal). So -Z is back camera.
        val yUp = kotlin.math.abs(displayRemappedMatrix[7])
        val cameraUp = kotlin.math.abs(displayRemappedMatrix[8])

        var rawAzimuth = if (cameraUp < yUp) {
            // Camera axis is more horizontal than Top. Preserve right-handed frame and avoid
            // a 180° flip when the phone top is tilted downward past 45° (displayRemappedMatrix[7] < 0).
            remappedMatrix[0] = displayRemappedMatrix[0]
            remappedMatrix[3] = displayRemappedMatrix[3]
            remappedMatrix[6] = displayRemappedMatrix[6]

            if (displayRemappedMatrix[7] >= 0f) {
                // Top pitched up: New X = X, New Y = -Z (back camera), New Z = Y
                remappedMatrix[1] = -displayRemappedMatrix[2]
                remappedMatrix[4] = -displayRemappedMatrix[5]
                remappedMatrix[7] = -displayRemappedMatrix[8]

                remappedMatrix[2] = displayRemappedMatrix[1]
                remappedMatrix[5] = displayRemappedMatrix[4]
                remappedMatrix[8] = displayRemappedMatrix[7]
            } else {
                // Top pitched down: New X = X, New Y = +Z (screen normal), New Z = -Y
                remappedMatrix[1] = displayRemappedMatrix[2]
                remappedMatrix[4] = displayRemappedMatrix[5]
                remappedMatrix[7] = displayRemappedMatrix[8]

                remappedMatrix[2] = -displayRemappedMatrix[1]
                remappedMatrix[5] = -displayRemappedMatrix[4]
                remappedMatrix[8] = -displayRemappedMatrix[7]
            }

            SensorManager.getOrientation(remappedMatrix, remappedAngles)
            Math.toDegrees(remappedAngles[0].toDouble()).toFloat()
        } else {
            SensorManager.getOrientation(displayRemappedMatrix, remappedAngles)
            Math.toDegrees(remappedAngles[0].toDouble()).toFloat()
        }
        if (!rawAzimuth.isFinite()) return

        // Convert Magnetic North -> True North
        val normalizedAzimuth = (((rawAzimuth + magneticDeclinationDeg) % 360f) + 360f) % 360f
        if (!normalizedAzimuth.isFinite()) return

        val pitch = originalPitch
        val roll = originalRoll

        val now = System.currentTimeMillis()
        if (lastSampleTimestamp > 0L) {
            val dt = now - lastSampleTimestamp
            val deltaAngle = kotlin.math.abs(normalizeAngleDifference(normalizedAzimuth - lastRawAzimuth))
            if (deltaAngle > 35f && dt < 150L) {
                instabilitySpikeCount++
            } else if (dt > 1000L) {
                instabilitySpikeCount = (instabilitySpikeCount - 1).coerceAtLeast(0)
            }
        }
        lastRawAzimuth = normalizedAzimuth
        lastSampleTimestamp = now

        // Fast convergence factor when calibrating
        val smoothFactor = if (isManualCalibrationActive) 0.6f else 0.25f
        smoothedAzimuth = smoothAngle(smoothedAzimuth, normalizedAzimuth, smoothFactor)

        val isAligned = checkAlignment(smoothedAzimuth)
        if (waypointHapticsActive) {
            adaptiveHapticScheduler.checkCardinalSweep(smoothedAzimuth, waypointHapticMode)
        }

        val isAccuracyLow = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE
        val isJittery = instabilitySpikeCount >= 3

        if (isManualCalibrationActive && !isAccuracyLow && !isJittery && !currentMagInterference) {
            isManualCalibrationActive = false
            isUserDismissedCalibration = true
        }

        val shouldCalibrate = isManualCalibrationActive ||
                (isAccuracyLow && targetBearing != null && !isUserDismissedCalibration)

        val prev = _compassState.value
        var currentNeedsCalibration = prev.needsCalibration
        if (shouldCalibrate && !currentNeedsCalibration) {
            currentNeedsCalibration = true
            HapticHelper.performClickTick(context, hapticProfile)
        } else if (!shouldCalibrate && currentNeedsCalibration) {
            currentNeedsCalibration = false
            instabilitySpikeCount = 0
            HapticHelper.performConfirmationHaptic(context, hapticProfile)
        }

        if (!currentMagInterference) {
            isUserDismissedInterference = false
        }
        val effectiveInterference = currentMagInterference && !isUserDismissedInterference

        // Throttle emissions (~30Hz max) and suppress sub-degree noise when stationary to avoid wasted recompositions
        val flagsChanged = prev.isAlignedWithTarget != isAligned ||
            prev.needsCalibration != shouldCalibrate ||
            prev.hasMagneticInterference != effectiveInterference ||
            prev.accuracy != accuracy
        val azimuthDelta = abs(normalizeAngleDifference(smoothedAzimuth - prev.azimuthDegrees))
        val tiltDelta = maxOf(abs(pitch - prev.pitchDegrees), abs(roll - prev.rollDegrees))
        if (!flagsChanged && ((now - lastEmitTimestamp) < 33L || (azimuthDelta < 0.35f && tiltDelta < 0.6f))) {
            return
        }
        lastEmitTimestamp = now

        _compassState.value = CompassState(
            azimuthDegrees = smoothedAzimuth,
            pitchDegrees = pitch,
            rollDegrees = roll,
            accuracy = accuracy,
            isAlignedWithTarget = isAligned,
            needsCalibration = shouldCalibrate,
            hasMagneticInterference = effectiveInterference
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        val sensorType = sensor?.type
        if (sensorType == Sensor.TYPE_MAGNETIC_FIELD || (!hasMagnetometer && sensorType == Sensor.TYPE_ROTATION_VECTOR)) {
            magAccuracy = accuracy
        } else {
            // Ignore accelerometer / unrelated sensor accuracy callbacks so they don't thrash mag calibration state
            return
        }
        val lowAcc = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE

        if (isManualCalibrationActive && !lowAcc && !currentMagInterference) {
            isManualCalibrationActive = false
            isUserDismissedCalibration = true
        }

        val shouldCal = isManualCalibrationActive || (lowAcc && targetBearing != null && !isUserDismissedCalibration)
        val effectiveInterference = currentMagInterference && !isUserDismissedInterference
        _compassState.value = _compassState.value.copy(
            accuracy = accuracy,
            needsCalibration = shouldCal,
            hasMagneticInterference = effectiveInterference
        )
    }

    private fun checkAlignment(currentAzimuth: Float): Boolean {
        val target = targetBearing ?: return false
        val diff = abs(normalizeAngleDifference(target - currentAzimuth))
        val aligned = diff <= 8f // Within 8 degrees of target
        if (aligned && waypointHapticsActive && System.currentTimeMillis() - lastVibratedTimestamp > 1200L) {
            triggerTargetHaptic()
            lastVibratedTimestamp = System.currentTimeMillis()
        }
        return aligned
    }

    private fun triggerTargetHaptic() {
        adaptiveHapticScheduler.playPattern(HapticPatternEvent.BEARING_LOCK, waypointHapticMode)
    }

    internal fun normalizeAngleDifference(angle: Float): Float {
        if (!angle.isFinite()) return 0f
        var diff = angle % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    internal fun smoothAngle(current: Float, target: Float, factor: Float): Float {
        if (!target.isFinite()) return if (current.isFinite()) ((current % 360f) + 360f) % 360f else 0f
        if (!current.isFinite() || !factor.isFinite()) return ((target % 360f) + 360f) % 360f
        val diff = normalizeAngleDifference(target - current)
        return (((current + diff * factor) % 360f) + 360f) % 360f
    }
}
