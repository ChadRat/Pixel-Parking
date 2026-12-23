package com.example.sensor

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.entity.BluetoothCarDevice
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.getSavedAppLanguage
import com.example.util.HapticHelper
import com.example.util.HapticProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class BtSignalTier {
    SEARCHING,
    WEAK,
    MODERATE,
    CLOSE,
    VERY_CLOSE,
    IMMEDIATE
}

enum class BtProximityTrend {
    UNKNOWN,
    GETTING_CLOSER,
    STEADY,
    MOVING_AWAY
}

data class NearbyBtDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val smoothedRssi: Float,
    val distanceMeters: Float,
    val txPowerDbm: Int? = null,
    val isPaired: Boolean = false,
    val isBle: Boolean = true,
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class BtProximityState(
    val isSearching: Boolean = false,
    val targetDevice: BluetoothCarDevice? = null,
    val rawRssi: Int = -100,
    val smoothedRssi: Int = -100,
    val distanceMeters: Float = 0f,
    val signalStrengthPercent: Int = 0,
    val signalTier: BtSignalTier = BtSignalTier.SEARCHING,
    val relativeAngle: Float = 0f,
    val targetBearing: Float = 0f,
    val isAligned: Boolean = false,
    val lastPacketTimestamp: Long = 0L,
    val packetCount: Int = 0,
    val isConnected: Boolean = false,
    val statusText: String = "Searching for Bluetooth signal...",
    val trend: BtProximityTrend = BtProximityTrend.UNKNOWN,
    val trendDeltaDbm: Float = 0f,
    val signalSource: String = "Scanning",
    val txPowerAt1m: Float = -59f,
    val directionConfidence: Float = 0f,
    val sectorStrengths: List<Float> = List(12) { 0f },
    val rssiHistory: List<Int> = emptyList(),
    val isWalking: Boolean = false,
    val guidanceHint: String = "Hold phone flat in front of you and turn slowly 360°",
    val hasSignalLock: Boolean = false,
    val isPermissionMissing: Boolean = false,
    val isBluetoothOff: Boolean = false
)

/**
 * AirTag / Google Find Hub grade Bluetooth Precision Proximity Engine.
 *
 * Combines:
 * 1. Priority Low-Latency BLE 5.0/Legacy scanning + GATT live readRemoteRssi() (280ms cadence)
 *    + staggered Classic BT fallback (prevents 2.4GHz inquiry radio starvation).
 * 2. Hampel 7-sample median outlier rejection + 1D Kalman filter + dynamic BLE TxPower calibration.
 * 3. 12-sector (30° bins) 360° body-shadowing polar RSSI signal map.
 * 4. Accelerometer walking-motion detection + walking RSSI gradient ("Getting closer / Moving away").
 * 5. Live continuous GPS + Bluetooth bearing fusion.
 * 6. Variable-cadence AirTag-style LRA tactile heartbeat pulses.
 * 7. Standalone live nearby Bluetooth scanner for tracking any nearby device from Developer Options.
 */
class BluetoothProximityManager(
    private val context: Context,
    private val compassSensorManager: CompassSensorManager
) {
    companion object {
        private const val TAG = "BtProximityManager"
        private const val DEFAULT_TX_POWER_1M = -59.0f
        private const val PATH_LOSS_EXPONENT_STANDARD = 2.35
        private const val PATH_LOSS_EXPONENT_NEAR = 2.0
        private const val PACKET_TIMEOUT_MS = 7500L
        private const val SECTOR_COUNT = 12
        private const val SECTOR_DECAY_MS = 28_000L
        private const val NEARBY_STALE_MS = 14_000L
        private const val CLASSIC_FALLBACK_DELAY_MS = 2800L
        private const val GATT_RSSI_POLL_INTERVAL_MS = 280L
    }

    private data class TimestampedSample(
        val timestampMs: Long,
        val rssi: Float,
        val azimuth: Float,
        val wasWalking: Boolean
    )

    private data class BearingVote(
        val timestampMs: Long,
        val bearingDeg: Float,
        val weight: Float
    )

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _proximityState = MutableStateFlow(BtProximityState())
    val proximityState: StateFlow<BtProximityState> = _proximityState.asStateFlow()

    private val _nearbyDevices = MutableStateFlow<List<NearbyBtDevice>>(emptyList())
    val nearbyDevices: StateFlow<List<NearbyBtDevice>> = _nearbyDevices.asStateFlow()

    private val _isNearbyScanning = MutableStateFlow(false)
    val isNearbyScanning: StateFlow<Boolean> = _isNearbyScanning.asStateFlow()

    private val nearbyMap = ConcurrentHashMap<String, NearbyBtDevice>()

    private val sessionCounter = AtomicLong(0L)
    @Volatile private var activeSessionId = 0L
    private val classicReceiverLock = Any()

    private var activeJob: Job? = null
    private var gattRssiPollJob: Job? = null
    private var classicFallbackJob: Job? = null
    private var nearbyRefreshJob: Job? = null
    @Volatile private var bluetoothGatt: BluetoothGatt? = null
    private var gattRetryCount = 0
    @Volatile private var isBleScannerRunning = false
    private var currentBleScanMode = -1
    @Volatile private var isClassicReceiverRegistered = false
    @Volatile private var isClassicDiscoveryModeActive = false
    private var classicDiscoveryRestartCount = 0
    private var classicRestartJob: Job? = null

    private var targetAddress: String? = null
    private var targetName: String? = null
    private var targetGpsLat: Double? = null
    private var targetGpsLng: Double? = null
    private var liveLocationProvider: (() -> Location?)? = null

    // 1D Kalman Filter + Hampel Outlier Rejection State
    private val rawWindow = ArrayDeque<Int>(7)
    private var kalmanEstimate = Float.NaN
    private var kalmanErrorCov = 4.0f
    private var calibratedTxPower1m = DEFAULT_TX_POWER_1M
    private var hasDeviceReportedTxPower = false
    private var hasUserCalibratedTxPower = false

    // 12-Sector (30° bins) Body-Shadowing Polar Signal Map
    private val sectorRssi = FloatArray(SECTOR_COUNT) { Float.NaN }
    private val sectorTimestamp = LongArray(SECTOR_COUNT) { 0L }
    private val sectorHits = IntArray(SECTOR_COUNT) { 0 }

    // Walking RSSI Gradient & History
    private val recentSamples = ArrayDeque<TimestampedSample>(40)
    private val walkingBearingVotes = ArrayDeque<BearingVote>(12)
    private val rssiSparkline = ArrayDeque<Int>(24)

    // Accelerometer Step / Walking Motion Tracking
    private var sensorManager: SensorManager? = null
    private var isAccelRegistered = false
    @Volatile
    private var lastMotionBurstMs = 0L
    @Volatile
    private var motionIntensity = 0f

    // Haptics & State Bookkeeping
    private var lastPulseTimeMs = 0L
    private var lastAlignmentHapticMs = 0L
    private var previousSignalTier = BtSignalTier.SEARCHING
    private var lastBleOrGattPacketMs = 0L
    private var activeSignalSource = "Scanning"
    private var smoothedTargetBearing = Float.NaN

    private val accelListener = object : SensorEventListener {
        private var lastCheckMs = 0L
        private var gravity = floatArrayOf(0f, 0f, SensorManager.GRAVITY_EARTH)

        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || event.values.size < 3) return
            val now = System.currentTimeMillis()
            if (now - lastCheckMs < 50L) return
            lastCheckMs = now

            val linearMag = if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
                sqrt(
                    event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]
                )
            } else {
                // High-pass filter gravity out of raw accelerometer
                val alpha = 0.82f
                gravity[0] = alpha * gravity[0] + (1f - alpha) * event.values[0]
                gravity[1] = alpha * gravity[1] + (1f - alpha) * event.values[1]
                gravity[2] = alpha * gravity[2] + (1f - alpha) * event.values[2]
                val lx = event.values[0] - gravity[0]
                val ly = event.values[1] - gravity[1]
                val lz = event.values[2] - gravity[2]
                sqrt(lx * lx + ly * ly + lz * lz)
            }

            motionIntensity = motionIntensity * 0.7f + linearMag * 0.3f
            if (linearMag > 0.72f) {
                lastMotionBurstMs = now
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    // Classic Bluetooth Discovery Receiver (fallback only for non-BLE Classic devices)
    private val classicDiscoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action ?: return
            when (action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    if (device != null && rssi in -115..-10) {
                        val addr = device.address ?: return
                        val devName = resolveDeviceName(device, null)
                        if (_isNearbyScanning.value) {
                            recordNearbyDevice(
                                address = addr,
                                name = devName,
                                rssi = rssi,
                                txPower = null,
                                isBle = false
                            )
                        }
                        if (_proximityState.value.isSearching && matchesTarget(addr, devName)) {
                            onRssiReceived(
                                rawRssi = rssi,
                                isGatt = false,
                                sourceLabel = "Classic BT",
                                reportedTxPower = null
                            )
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    val scheduledSession = activeSessionId
                    if (_proximityState.value.isSearching && isClassicDiscoveryModeActive) {
                        // Only loop classic discovery if BLE/GATT hasn't taken over
                        val now = System.currentTimeMillis()
                        if (now - lastBleOrGattPacketMs > 5000L) {
                            mainHandler.postDelayed({
                                if (activeSessionId == scheduledSession) {
                                    restartClassicDiscoveryIfNeeded()
                                }
                            }, 650L)
                        } else {
                            isClassicDiscoveryModeActive = false
                        }
                    }
                }
            }
        }
    }

    // High-Frequency BLE Scan Callback (handles both targeted tracking AND live nearby scanner)
    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleBleScanResult(result)
        }

        @SuppressLint("MissingPermission")
        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            for (res in results) {
                handleBleScanResult(res)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w(TAG, "BLE Scan failed with errorCode=$errorCode")
            isBleScannerRunning = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleBleScanResult(result: ScanResult) {
        val device = result.device ?: return
        val addr = device.address ?: return
        val rssi = result.rssi
        if (rssi !in -115..-10) return

        val recordName = result.scanRecord?.deviceName?.trim()
        val devName = resolveDeviceName(device, result)
        val reportedTxPower = extractTxPowerAt1m(result)

        // Feed live nearby scanner whenever enabled
        if (_isNearbyScanning.value) {
            recordNearbyDevice(
                address = addr,
                name = devName,
                rssi = rssi,
                txPower = reportedTxPower,
                isBle = true
            )
        }

        // Feed active proximity target tracker
        if (_proximityState.value.isSearching) {
            if (matchesTarget(addr, devName) || (!recordName.isNullOrBlank() && matchesTarget(addr, recordName))) {
                lastBleOrGattPacketMs = System.currentTimeMillis()
                // If Classic discovery was running as a fallback, stop it immediately so BLE runs at full speed!
                if (isClassicDiscoveryModeActive) {
                    stopClassicDiscoveryOnly()
                }
                onRssiReceived(
                    rawRssi = rssi,
                    isGatt = false,
                    sourceLabel = "BLE",
                    reportedTxPower = reportedTxPower
                )
            }
        }
    }

    // Active GATT Callback for live connected readRemoteRssi() streaming (3.5 Hz!)
    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (!_proximityState.value.isSearching || gatt !== bluetoothGatt) {
                try {
                    gatt.close()
                } catch (_: Exception) {}
                return
            }

            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                gattRetryCount = 0
                lastBleOrGattPacketMs = System.currentTimeMillis()
                if (isClassicDiscoveryModeActive) {
                    stopClassicDiscoveryOnly()
                }
                // GATT live RSSI is now active — stop continuous 100%-duty BLE scanning unless Nearby Scan needs it
                if (!_isNearbyScanning.value) {
                    stopBleScannerOnly()
                }
                _proximityState.update { cur -> if (!cur.isSearching) cur else cur.copy(isConnected = true) }
                startGattRssiPolling()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                gattRssiPollJob?.cancel()
                _proximityState.update { cur -> if (!cur.isSearching) cur else cur.copy(isConnected = false) }
                try {
                    gatt.close()
                } catch (_: Exception) {}
                if (bluetoothGatt === gatt) {
                    bluetoothGatt = null
                }
                // Resume BLE scanning if we're still searching after GATT disconnect
                if (_proximityState.value.isSearching) {
                    getBluetoothAdapter()?.let { adapter ->
                        if (adapter.isEnabled) ensureBleScannerStarted(adapter, lowLatency = true)
                    }
                }
                // Retry GATT cleanly with backoff (max 2 retries) without blocking BLE scan
                val retrySession = activeSessionId
                if (_proximityState.value.isSearching && gattRetryCount < 2) {
                    gattRetryCount++
                    val retryDelay = 1600L * gattRetryCount
                    val addr = targetAddress
                    if (addr != null) {
                        mainHandler.postDelayed({
                            if (activeSessionId == retrySession && _proximityState.value.isSearching && bluetoothGatt == null) {
                                attemptGattConnect(addr)
                            }
                        }, retryDelay)
                    }
                }
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (gatt !== bluetoothGatt || !_proximityState.value.isSearching) return
            if (status == BluetoothGatt.GATT_SUCCESS && rssi in -115..-10) {
                lastBleOrGattPacketMs = System.currentTimeMillis()
                onRssiReceived(
                    rawRssi = rssi,
                    isGatt = true,
                    sourceLabel = "GATT Live",
                    reportedTxPower = null
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveDeviceName(device: BluetoothDevice, scanResult: ScanResult?): String {
        val scanRecordName = scanResult?.scanRecord?.deviceName?.trim()
        if (!scanRecordName.isNullOrBlank()) return scanRecordName

        val sysName = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                device.alias?.takeIf { it.isNotBlank() } ?: device.name?.takeIf { it.isNotBlank() }
            } else {
                device.name?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
        if (!sysName.isNullOrBlank()) return sysName.trim()

        // Identify unnamed BLE beacons nicely via Bluetooth SIG Company Identifiers
        val mfgData = scanResult?.scanRecord?.manufacturerSpecificData
        if (mfgData != null && mfgData.size() > 0) {
            val companyId = mfgData.keyAt(0)
            val brand = when (companyId) {
                0x004C -> "Apple Device"
                0x00E0 -> "Google / Fast Pair"
                0x0075 -> "Samsung Device"
                0x0006 -> "Microsoft Device"
                0x012D -> "Sony Audio"
                0x009E -> "Bose Audio"
                0x0057 -> "Harman / JBL"
                0x0087 -> "Garmin Device"
                0x0157 -> "Anhui Huami / Amazfit"
                0x038F -> "Xiaomi Device"
                0x027D -> "Huawei Device"
                0x067C -> "Tile / Tracker"
                else -> null
            }
            if (brand != null) {
                val suffix = device.address?.takeLast(5) ?: ""
                return "$brand ($suffix)"
            }
        }
        val suffix = device.address?.takeLast(5) ?: "BLE"
        return "Bluetooth Device ($suffix)"
    }

    private fun extractTxPowerAt1m(result: ScanResult): Int? {
        // Android 8+ ScanResult.txPower (returns dBm at 0m/antenna or TX_POWER_NOT_PRESENT=127)
        val recordTx = result.scanRecord?.txPowerLevel
        if (recordTx != null && recordTx != Int.MIN_VALUE && recordTx in -25..20) {
            // Standard BLE path loss at 1m is ~41 dB from 0m TxPower -> calibrate to 1m RSSI
            return (recordTx - 59).coerceIn(-82, -40)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val tx = result.txPower
            if (tx != ScanResult.TX_POWER_NOT_PRESENT && tx in -25..20) {
                return (tx - 59).coerceIn(-82, -40)
            }
        }
        return null
    }

    private fun isSyntheticResolvedName(name: String): Boolean {
        return name.startsWith("Bluetooth Device (") ||
            name.startsWith("Apple Device (") ||
            name.startsWith("Google / Fast Pair (") ||
            name.startsWith("Samsung Device (") ||
            name.startsWith("Microsoft Device (") ||
            name.startsWith("Sony Audio (") ||
            name.startsWith("Bose Audio (") ||
            name.startsWith("Harman / JBL (") ||
            name.startsWith("Garmin Device (") ||
            name.startsWith("Anhui Huami / Amazfit (") ||
            name.startsWith("Xiaomi Device (") ||
            name.startsWith("Huawei Device (") ||
            name.startsWith("Tile / Tracker (")
    }

    private fun matchesTarget(address: String?, name: String?): Boolean {
        val targetAddr = targetAddress ?: return false
        if (address != null && address.equals(targetAddr, ignoreCase = true)) {
            return true
        }
        // Dual-mode BT Classic / BLE MAC offset matching (same 5-octet prefix, last octet within ±3)
        if (address != null && targetAddr.length == 17 && address.length == 17) {
            if (address.substring(0, 14).equals(targetAddr.substring(0, 14), ignoreCase = true)) {
                val lastTarget = targetAddr.substring(15, 17).toIntOrNull(16)
                val lastCand = address.substring(15, 17).toIntOrNull(16)
                if (lastTarget != null && lastCand != null && abs(lastTarget - lastCand) <= 3) {
                    return true
                }
            }
        }
        // Exact non-synthetic device name fallback (prevents unrelated 4-char substring collisions like "Audi" vs "Audio")
        val tName = targetName?.trim()
        val cName = name?.trim()
        if (!tName.isNullOrBlank() && !cName.isNullOrBlank() &&
            !isSyntheticResolvedName(tName) && !isSyntheticResolvedName(cName)
        ) {
            if (cName.equals(tName, ignoreCase = true)) {
                return true
            }
            // Allow substring match ONLY when the 3-octet vendor OUI matches as well
            val sameOui = address != null && targetAddr.length >= 8 && address.length >= 8 &&
                address.substring(0, 8).equals(targetAddr.substring(0, 8), ignoreCase = true)
            if (sameOui && (
                    (tName.length >= 4 && cName.contains(tName, ignoreCase = true)) ||
                    (cName.length >= 4 && tName.contains(cName, ignoreCase = true))
                )
            ) {
                return true
            }
        }
        return false
    }

    private fun computeDistanceMeters(rssi: Float, txAt1m: Float): Float {
        val clampedRssi = rssi.coerceIn(-98f, -28f)
        val exponent = if (clampedRssi >= txAt1m + 3f) {
            PATH_LOSS_EXPONENT_NEAR
        } else {
            PATH_LOSS_EXPONENT_STANDARD
        }
        val ratioDb = (txAt1m - clampedRssi).toDouble()
        return 10.0.pow(ratioDb / (10.0 * exponent)).toFloat().coerceIn(0.25f, 35.0f)
    }

    private fun onRssiReceived(
        rawRssi: Int,
        isGatt: Boolean,
        sourceLabel: String,
        reportedTxPower: Int?
    ) {
        if (!_proximityState.value.isSearching) return
        val now = System.currentTimeMillis()
        activeSignalSource = sourceLabel

        // Apply device-reported TxPower calibration if user hasn't manually calibrated at 1m
        if (!hasUserCalibratedTxPower && reportedTxPower != null && !hasDeviceReportedTxPower) {
            calibratedTxPower1m = reportedTxPower.toFloat()
            hasDeviceReportedTxPower = true
        }

        // 1. Hampel / Median Outlier Rejector (rejects >11 dBm multipath spikes)
        val filteredMeasurement: Float
        synchronized(rawWindow) {
            if (rawWindow.size >= 4) {
                val sorted = rawWindow.sorted()
                val median = sorted[sorted.size / 2]
                filteredMeasurement = if (abs(rawRssi - median) > 11) {
                    // Dampen extreme spike sharply instead of letting it jump the distance
                    median + (rawRssi - median).coerceIn(-5, 5).toFloat()
                } else {
                    rawRssi.toFloat()
                }
            } else {
                filteredMeasurement = rawRssi.toFloat()
            }
            if (rawWindow.size >= 7) rawWindow.removeFirst()
            rawWindow.addLast(rawRssi)
        }

        // 2. 1D Kalman Filter (tighter R for live GATT, responsive Q when walking)
        val isWalkingNow = (now - lastMotionBurstMs) < 1600L
        val qNoise = if (isWalkingNow) 0.55f else 0.22f
        val rNoise = if (isGatt) 1.6f else 3.2f

        val smoothed: Float = if (kalmanEstimate.isNaN()) {
            kalmanErrorCov = 3.0f
            filteredMeasurement
        } else {
            val predCov = kalmanErrorCov + qNoise
            val kGain = predCov / (predCov + rNoise)
            kalmanErrorCov = (1f - kGain) * predCov
            kalmanEstimate + kGain * (filteredMeasurement - kalmanEstimate)
        }
        kalmanEstimate = smoothed

        // 3. Update 12-Sector (30° bin) 360° Body-Shadowing Polar Signal Map
        val currentAzimuth = normalizeAngle(compassSensorManager.compassState.value.azimuthDegrees)
        val sectorIdx = ((currentAzimuth + 15f) % 360f / 30f).toInt().coerceIn(0, SECTOR_COUNT - 1)
        synchronized(sectorRssi) {
            val prevSector = sectorRssi[sectorIdx]
            val prevTime = sectorTimestamp[sectorIdx]
            sectorRssi[sectorIdx] = if (prevSector.isNaN() || (now - prevTime) > SECTOR_DECAY_MS) {
                smoothed
            } else {
                prevSector * 0.62f + smoothed * 0.38f
            }
            sectorTimestamp[sectorIdx] = now
            sectorHits[sectorIdx] = (sectorHits[sectorIdx] + 1).coerceAtMost(50)
        }

        // 4. Record Timestamped Sample for Walking Gradient ("Hotter / Colder") + Sparkline
        synchronized(recentSamples) {
            if (recentSamples.size >= 40) recentSamples.removeFirst()
            recentSamples.addLast(
                TimestampedSample(
                    timestampMs = now,
                    rssi = smoothed,
                    azimuth = currentAzimuth,
                    wasWalking = isWalkingNow
                )
            )
        }
        synchronized(rssiSparkline) {
            if (rssiSparkline.size >= 24) rssiSparkline.removeFirst()
            rssiSparkline.addLast(smoothed.toInt())
        }

        // 5. Evaluate Distance, Percentage, Signal Tier & Trend
        val distance = computeDistanceMeters(smoothed, calibratedTxPower1m)
        val pct = (((smoothed.coerceIn(-94f, -38f) + 94f) / 56f) * 100f).toInt().coerceIn(4, 100)

        val tier = when {
            smoothed >= calibratedTxPower1m + 8f || distance <= 0.9f -> BtSignalTier.IMMEDIATE
            smoothed >= calibratedTxPower1m - 3f || distance <= 2.2f -> BtSignalTier.VERY_CLOSE
            smoothed >= calibratedTxPower1m - 12f || distance <= 5.5f -> BtSignalTier.CLOSE
            smoothed >= calibratedTxPower1m - 22f || distance <= 12.0f -> BtSignalTier.MODERATE
            smoothed >= -95f -> BtSignalTier.WEAK
            else -> BtSignalTier.SEARCHING
        }

        val (trend, trendDelta) = evaluateWalkingGradient(now, currentAzimuth)

        // Tactile chime when stepping up into a closer proximity tier
        if (tier.ordinal > previousSignalTier.ordinal && tier.ordinal >= BtSignalTier.CLOSE.ordinal) {
            HapticHelper.performClickTick(context, HapticProfile.AUTO)
        }
        previousSignalTier = tier

        val isGreek = context.getSavedAppLanguage() == AppLanguage.GREEK
        val distStr = if (isGreek) {
            String.format(Locale("el", "GR"), "%.1fμ", distance)
        } else {
            String.format(Locale.US, "%.1fm", distance)
        }

        val status = if (isGreek) {
            when {
                tier == BtSignalTier.IMMEDIATE -> "Ακριβώς εδώ • $distStr (${smoothed.toInt()} dBm)"
                tier == BtSignalTier.VERY_CLOSE && trend == BtProximityTrend.GETTING_CLOSER -> "Σχεδόν φτάσατε! Πλησιάζετε • $distStr"
                tier == BtSignalTier.VERY_CLOSE -> "Πολύ κοντά • $distStr (${smoothed.toInt()} dBm)"
                trend == BtProximityTrend.GETTING_CLOSER -> "Πλησιάζετε • Συνεχίστε ($distStr)"
                trend == BtProximityTrend.MOVING_AWAY -> "Το σήμα εξασθενεί • Δοκιμάστε να γυρίσετε ($distStr)"
                tier == BtSignalTier.CLOSE -> "Κοντά • $distStr"
                tier == BtSignalTier.MODERATE -> "Κλείδωμα σήματος • Κάντε μερικά βήματα ($distStr)"
                tier == BtSignalTier.WEAK -> "Αδύναμο σήμα • Μετακινηθείτε για ενίσχυση"
                else -> "Αναζήτηση σήματος Bluetooth..."
            }
        } else {
            when {
                tier == BtSignalTier.IMMEDIATE -> "Right here • $distStr (${smoothed.toInt()} dBm)"
                tier == BtSignalTier.VERY_CLOSE && trend == BtProximityTrend.GETTING_CLOSER -> "Almost there! Getting closer • $distStr"
                tier == BtSignalTier.VERY_CLOSE -> "Very close • $distStr (${smoothed.toInt()} dBm)"
                trend == BtProximityTrend.GETTING_CLOSER -> "Getting closer • Keep going ($distStr)"
                trend == BtProximityTrend.MOVING_AWAY -> "Signal fading • Try turning around ($distStr)"
                tier == BtSignalTier.CLOSE -> "Close by • $distStr"
                tier == BtSignalTier.MODERATE -> "Signal locked • Walk a few steps ($distStr)"
                tier == BtSignalTier.WEAK -> "Weak signal • Move around to strengthen"
                else -> "Searching for Bluetooth signal..."
            }
        }

        val sparkSnapshot = synchronized(rssiSparkline) { rssiSparkline.toList() }
        _proximityState.update { cur ->
            if (!cur.isSearching) {
                cur
            } else {
                cur.copy(
                    rawRssi = rawRssi,
                    smoothedRssi = smoothed.toInt(),
                    distanceMeters = distance,
                    signalStrengthPercent = pct,
                    signalTier = tier,
                    lastPacketTimestamp = now,
                    packetCount = cur.packetCount + 1,
                    isConnected = isGatt || cur.isConnected,
                    statusText = status,
                    trend = trend,
                    trendDeltaDbm = trendDelta,
                    signalSource = sourceLabel,
                    txPowerAt1m = calibratedTxPower1m,
                    rssiHistory = sparkSnapshot,
                    isWalking = isWalkingNow,
                    hasSignalLock = true
                )
            }
        }
    }

    private fun evaluateWalkingGradient(now: Long, currentAzimuth: Float): Pair<BtProximityTrend, Float> {
        val snapshot = synchronized(recentSamples) { recentSamples.toList() }
        if (snapshot.size < 4) return Pair(BtProximityTrend.UNKNOWN, 0f)

        val recent = snapshot.filter { now - it.timestampMs <= 1400L }
        val older = snapshot.filter { (now - it.timestampMs) in 1600L..4500L }
        if (recent.isEmpty() || older.isEmpty()) return Pair(BtProximityTrend.STEADY, 0f)

        val recentAvg = recent.map { it.rssi }.average().toFloat()
        val olderAvg = older.map { it.rssi }.average().toFloat()
        val delta = recentAvg - olderAvg

        // Check if user walked along a consistent heading so we can emit a high-confidence bearing vote
        val wasWalking = recent.any { it.wasWalking } || older.any { it.wasWalking }
        val headingSpread = angularDifference(older.last().azimuth, currentAzimuth)

        val trend = when {
            delta >= 2.0f -> {
                if (wasWalking && headingSpread < 55f) {
                    addWalkingBearingVote(now, currentAzimuth, weight = (delta / 3f).coerceIn(0.6f, 2.2f))
                }
                BtProximityTrend.GETTING_CLOSER
            }
            delta <= -2.0f -> {
                if (wasWalking && headingSpread < 55f) {
                    val opposite = normalizeAngle(currentAzimuth + 180f)
                    addWalkingBearingVote(now, opposite, weight = (abs(delta) / 3.5f).coerceIn(0.5f, 1.8f))
                }
                BtProximityTrend.MOVING_AWAY
            }
            else -> BtProximityTrend.STEADY
        }
        return Pair(trend, delta)
    }

    private fun addWalkingBearingVote(now: Long, bearingDeg: Float, weight: Float) {
        synchronized(walkingBearingVotes) {
            if (walkingBearingVotes.size >= 12) walkingBearingVotes.removeFirst()
            walkingBearingVotes.addLast(BearingVote(now, bearingDeg, weight))
        }
    }

    /**
     * Calibrates the 1-meter reference RSSI to the current smoothed RSSI reading
     * for ultra-accurate device-specific distance estimation.
     */
    fun calibrateAtOneMeter(): Boolean {
        if (kalmanEstimate.isNaN() || !_proximityState.value.hasSignalLock) return false
        calibratedTxPower1m = kalmanEstimate.coerceIn(-82f, -35f)
        hasUserCalibratedTxPower = true
        val newDist = computeDistanceMeters(kalmanEstimate, calibratedTxPower1m)
        _proximityState.value = _proximityState.value.copy(
            txPowerAt1m = calibratedTxPower1m,
            distanceMeters = newDist,
            statusText = "Calibrated 1m = ${calibratedTxPower1m.toInt()} dBm"
        )
        HapticHelper.performConfirmationHaptic(context, HapticProfile.AUTO)
        return true
    }

    @SuppressLint("MissingPermission")
    fun startProximityFinder(
        device: BluetoothCarDevice,
        currentPhoneLat: Double? = null,
        currentPhoneLng: Double? = null,
        spotLat: Double? = null,
        spotLng: Double? = null,
        locationProvider: (() -> Location?)? = null
    ): Boolean {
        stopProximityFinder()

        targetAddress = device.address
        targetName = device.name
        targetGpsLat = spotLat
        targetGpsLng = spotLng
        liveLocationProvider = locationProvider

        resetFilterState()

        val isVirtual = device.address.startsWith("AA:BB:CC", ignoreCase = true)
        val hasPerms = hasBluetoothPermissions()
        val adapter = getBluetoothAdapter()
        val btOff = !isVirtual && (adapter == null || !adapter.isEnabled)

        val initialStatus = when {
            !isVirtual && !hasPerms -> "Bluetooth scan permission required"
            btOff -> "Bluetooth is off — turn on Bluetooth to scan"
            else -> "Listening for ${device.name}..."
        }

        _proximityState.value = BtProximityState(
            isSearching = true,
            targetDevice = device,
            rawRssi = -100,
            smoothedRssi = -100,
            distanceMeters = 15f,
            signalStrengthPercent = 0,
            signalTier = BtSignalTier.SEARCHING,
            statusText = initialStatus,
            signalSource = if (isVirtual) "Simulated" else "Scanning",
            guidanceHint = "Hold phone in front of you and turn slowly 360°",
            hasSignalLock = false,
            isPermissionMissing = !isVirtual && !hasPerms,
            isBluetoothOff = btOff
        )

        startAccelerometer()

        if (!isVirtual && hasPerms && !btOff) {
            startHardwareScanners(device)
        }

        // Launch 10 Hz sensor-fusion, polar-map, GPS-blend, and AirTag heartbeat haptic loop
        activeJob = scope.launch {
            while (isActive && _proximityState.value.isSearching) {
                val liveLoc = liveLocationProvider?.invoke()
                val phoneLat = liveLoc?.latitude ?: currentPhoneLat
                val phoneLng = liveLoc?.longitude ?: currentPhoneLng

                val now = System.currentTimeMillis()
                val lastTime = _proximityState.value.lastPacketTimestamp

                if (isVirtual) {
                    simulateRealisticSignal(spotLat, spotLng)
                } else if (lastTime > 0L && now - lastTime > PACKET_TIMEOUT_MS) {
                    _proximityState.value = _proximityState.value.copy(
                        signalTier = BtSignalTier.SEARCHING,
                        hasSignalLock = false,
                        trend = BtProximityTrend.UNKNOWN,
                        statusText = "Signal lost — walk closer or wake ${device.name}..."
                    )
                }

                updateDirectionFusionAndHaptics(phoneLat, phoneLng, now)
                delay(150L)
            }
        }

        return true
    }

    private fun updateDirectionFusionAndHaptics(
        phoneLat: Double?,
        phoneLng: Double?,
        now: Long
    ) {
        val state = _proximityState.value
        val currentAzimuth = normalizeAngle(compassSensorManager.compassState.value.azimuthDegrees)

        // 1. Compute 12-Sector Body-Shadowing Polar Signal Map & Peak Direction
        val normalizedSectors = MutableList(SECTOR_COUNT) { 0f }
        var polarBearing = Float.NaN
        var activeSectorCount = 0
        var polarSpreadDbm = 0f

        synchronized(sectorRssi) {
            var minVal = Float.POSITIVE_INFINITY
            var maxVal = Float.NEGATIVE_INFINITY
            for (i in 0 until SECTOR_COUNT) {
                val r = sectorRssi[i]
                if (!r.isNaN() && (now - sectorTimestamp[i]) <= SECTOR_DECAY_MS) {
                    activeSectorCount++
                    if (r < minVal) minVal = r
                    if (r > maxVal) maxVal = r
                }
            }
            if (activeSectorCount > 0 && maxVal.isFinite()) {
                polarSpreadDbm = (maxVal - minVal).coerceAtLeast(0f)
                val denom = maxOf(polarSpreadDbm, 6.0f)
                var sinSum = 0.0
                var cosSum = 0.0
                for (i in 0 until SECTOR_COUNT) {
                    val r = sectorRssi[i]
                    if (!r.isNaN() && (now - sectorTimestamp[i]) <= SECTOR_DECAY_MS) {
                        val freshness = (1f - ((now - sectorTimestamp[i]).toFloat() / SECTOR_DECAY_MS)).coerceIn(0.2f, 1f)
                        val norm = (((r - minVal) / denom).coerceIn(0f, 1f) * 0.75f + 0.25f) * freshness
                        normalizedSectors[i] = norm.coerceIn(0f, 1f)

                        // Exponential weighting emphasizes the strongest unobstructed line-of-sight sector
                        val weight = exp(((r - maxVal) / 4.2f).toDouble()) * freshness
                        val rad = Math.toRadians((i * 30.0))
                        sinSum += sin(rad) * weight
                        cosSum += cos(rad) * weight
                    }
                }
                if (abs(sinSum) > 1e-4 || abs(cosSum) > 1e-4) {
                    polarBearing = normalizeAngle(Math.toDegrees(atan2(sinSum, cosSum)).toFloat())
                }
            }
        }

        val polarConfidence = when {
            activeSectorCount < 2 || polarBearing.isNaN() -> 0f
            else -> {
                val coverageScore = (activeSectorCount / 6f).coerceIn(0f, 1f)
                val spreadScore = (polarSpreadDbm / 7.5f).coerceIn(0f, 1f)
                (coverageScore * 0.5f + spreadScore * 0.5f).coerceIn(0f, 1f)
            }
        }

        // 2. Blend Polar Map Bearing with Walking RSSI Gradient Bearing Votes
        var btBearing = if (!polarBearing.isNaN()) polarBearing else currentAzimuth
        var walkingConfidence = 0f
        synchronized(walkingBearingVotes) {
            while (walkingBearingVotes.isNotEmpty() && now - walkingBearingVotes.first().timestampMs > 18_000L) {
                walkingBearingVotes.removeFirst()
            }
            if (walkingBearingVotes.isNotEmpty()) {
                var sinSum = 0.0
                var cosSum = 0.0
                var totalW = 0.0
                for (v in walkingBearingVotes) {
                    val ageFactor = (1.0 - ((now - v.timestampMs) / 18_000.0)).coerceIn(0.15, 1.0)
                    val w = v.weight * ageFactor
                    val rad = Math.toRadians(v.bearingDeg.toDouble())
                    sinSum += sin(rad) * w
                    cosSum += cos(rad) * w
                    totalW += w
                }
                if (totalW > 0.2) {
                    val walkBearing = normalizeAngle(Math.toDegrees(atan2(sinSum, cosSum)).toFloat())
                    walkingConfidence = (totalW.toFloat() / 3.2f).coerceIn(0.25f, 0.92f)
                    btBearing = if (!polarBearing.isNaN() && polarConfidence > 0.25f) {
                        blendAngles(polarBearing, walkBearing, walkingConfidence / (walkingConfidence + polarConfidence))
                    } else {
                        walkBearing
                    }
                }
            }
        }

        // 3. Fuse with Live GPS Bearing (if parked car GPS coordinates are available)
        var fusedBearing = btBearing
        var gpsUsed = false
        val sLat = targetGpsLat
        val sLng = targetGpsLng
        if (sLat != null && sLng != null && phoneLat != null && phoneLng != null &&
            sLat != 0.0 && sLng != 0.0 && phoneLat != 0.0 && phoneLng != 0.0
        ) {
            val gpsBearing = LocationHelper.calculateBearingDegrees(phoneLat, phoneLng, sLat, sLng)
            val gpsDist = LocationHelper.calculateDistanceMeters(phoneLat, phoneLng, sLat, sLng)
            gpsUsed = true
            val btWeight = when {
                !state.hasSignalLock -> 0.0f
                state.distanceMeters <= 4.0f -> 0.80f * maxOf(polarConfidence, walkingConfidence, 0.35f)
                state.distanceMeters <= 10.0f -> 0.55f * maxOf(polarConfidence, walkingConfidence, 0.25f)
                gpsDist <= 25.0f -> 0.30f * maxOf(polarConfidence, walkingConfidence, 0.15f)
                else -> 0.10f
            }.coerceIn(0f, 0.9f)
            fusedBearing = blendAngles(gpsBearing, btBearing, btWeight)
        }

        // Smooth bearing circularly so the compass arrow glides smoothly without jitter
        smoothedTargetBearing = if (smoothedTargetBearing.isNaN() || !smoothedTargetBearing.isFinite()) {
            if (fusedBearing.isFinite()) fusedBearing else currentAzimuth
        } else if (fusedBearing.isFinite()) {
            blendAngles(smoothedTargetBearing, fusedBearing, 0.28f)
        } else {
            smoothedTargetBearing
        }

        val combinedConfidence = maxOf(
            polarConfidence,
            walkingConfidence,
            if (gpsUsed) 0.85f else 0f
        ).coerceIn(0f, 1f)

        val relativeAngle = normalizeAngle(smoothedTargetBearing - currentAzimuth)
        val isAligned = combinedConfidence >= 0.25f && (relativeAngle <= 18f || relativeAngle >= 342f)

        // 4. Contextual AirTag / Find Hub Guidance Hint
        val hint = when {
            state.isPermissionMissing -> "Grant Nearby Devices permission to scan Bluetooth"
            state.isBluetoothOff -> "Enable Bluetooth in system settings"
            !state.hasSignalLock -> "Move closer to wake Bluetooth signal"
            state.signalTier == BtSignalTier.IMMEDIATE -> "Device is right next to you!"
            state.trend == BtProximityTrend.GETTING_CLOSER -> "Hotter! Keep walking this way"
            state.trend == BtProximityTrend.MOVING_AWAY -> "Colder — turn around & walk back"
            activeSectorCount < 4 && !gpsUsed -> "Slowly turn 360° with phone at chest height to map direction"
            isAligned -> "Strongest signal ahead — walk forward"
            else -> "Turn toward the arrow • walk a few steps to refine"
        }

        // 5. Dynamic AirTag-Style Proximity Heartbeat Haptics
        if (state.hasSignalLock) {
            val pulseIntervalMs = when (state.signalTier) {
                BtSignalTier.IMMEDIATE -> 300L
                BtSignalTier.VERY_CLOSE -> 480L
                BtSignalTier.CLOSE -> 820L
                BtSignalTier.MODERATE -> 1380L
                else -> Long.MAX_VALUE
            }
            val pulseIntensity = when (state.signalTier) {
                BtSignalTier.IMMEDIATE -> 1.0f
                BtSignalTier.VERY_CLOSE -> 0.85f
                BtSignalTier.CLOSE -> 0.62f
                BtSignalTier.MODERATE -> 0.36f
                else -> 0f
            }
            if (pulseIntervalMs < Long.MAX_VALUE && now - lastPulseTimeMs >= pulseIntervalMs) {
                lastPulseTimeMs = now
                HapticHelper.performProximityPulse(
                    context = context,
                    intensity = pulseIntensity,
                    isImmediate = state.signalTier == BtSignalTier.IMMEDIATE
                )
            } else if (isAligned && state.signalTier.ordinal >= BtSignalTier.CLOSE.ordinal && now - lastAlignmentHapticMs >= 1650L) {
                lastAlignmentHapticMs = now
                HapticHelper.performAlignmentTick(context, HapticProfile.AUTO)
            }
        }

        val effectiveSource = if (gpsUsed && state.hasSignalLock) {
            "$activeSignalSource + GPS"
        } else {
            activeSignalSource
        }

        _proximityState.update { cur ->
            if (!cur.isSearching) {
                cur
            } else {
                cur.copy(
                    relativeAngle = relativeAngle,
                    targetBearing = smoothedTargetBearing,
                    isAligned = isAligned,
                    directionConfidence = combinedConfidence,
                    sectorStrengths = normalizedSectors,
                    isWalking = (now - lastMotionBurstMs) < 1600L,
                    guidanceHint = hint,
                    signalSource = effectiveSource
                )
            }
        }
    }

    private fun simulateRealisticSignal(spotLat: Double?, spotLng: Double?) {
        val currentAzimuth = compassSensorManager.compassState.value.azimuthDegrees
        val targetBearing = if (spotLat != null && spotLng != null) 45f else 90f
        val angleDiff = angularDifference(targetBearing, currentAzimuth)
        val bodyShadowBonus = ((180f - angleDiff) / 180f) * 14f
        val simulatedRaw = (-68 + bodyShadowBonus.toInt() + kotlin.random.Random.nextInt(-2, 3)).coerceIn(-88, -40)
        onRssiReceived(
            rawRssi = simulatedRaw,
            isGatt = false,
            sourceLabel = "Simulated",
            reportedTxPower = -59
        )
    }

    // --- Live Nearby Bluetooth Device Scanner (for Developer Options & testing any BT device) ---

    @SuppressLint("MissingPermission")
    fun startNearbyScan() {
        if (!hasBluetoothPermissions()) {
            _isNearbyScanning.value = false
            return
        }
        val adapter = getBluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            _isNearbyScanning.value = false
            return
        }
        if (_isNearbyScanning.value) return
        _isNearbyScanning.value = true

        // Pre-seed paired devices so they appear right away even before their next beacon frame
        try {
            val bonded = adapter.bondedDevices
            val now = System.currentTimeMillis()
            bonded?.forEach { dev ->
                val addr = dev.address ?: return@forEach
                val name = resolveDeviceName(dev, null)
                if (!nearbyMap.containsKey(addr)) {
                    nearbyMap[addr] = NearbyBtDevice(
                        address = addr,
                        name = name,
                        rssi = -99,
                        smoothedRssi = -99f,
                        distanceMeters = 25f,
                        isPaired = true,
                        isBle = true,
                        lastSeenMs = now
                    )
                }
            }
        } catch (_: Exception) {}

        ensureBleScannerStarted(adapter, lowLatency = _proximityState.value.isSearching)
        publishNearbyDevices()

        nearbyRefreshJob?.cancel()
        nearbyRefreshJob = scope.launch {
            val scanStartMs = System.currentTimeMillis()
            val maxNearbyScanMs = 45_000L
            while (isActive && _isNearbyScanning.value) {
                publishNearbyDevices()
                if (System.currentTimeMillis() - scanStartMs >= maxNearbyScanMs) {
                    stopNearbyScan()
                    break
                }
                delay(750L)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopNearbyScan() {
        _isNearbyScanning.value = false
        nearbyRefreshJob?.cancel()
        nearbyRefreshJob = null
        // Only stop BLE hardware scanner if active proximity finder isn't using it
        if (!_proximityState.value.isSearching) {
            stopBleScannerOnly()
        }
    }

    @SuppressLint("MissingPermission")
    private fun recordNearbyDevice(
        address: String,
        name: String,
        rssi: Int,
        txPower: Int?,
        isBle: Boolean
    ) {
        val now = System.currentTimeMillis()
        val adapter = getBluetoothAdapter()
        val isPaired = try {
            adapter?.bondedDevices?.any { it.address.equals(address, ignoreCase = true) } == true
        } catch (_: Exception) {
            false
        }

        val existing = nearbyMap[address]
        val smoothed = if (existing == null || existing.rssi <= -98) {
            rssi.toFloat()
        } else {
            existing.smoothedRssi * 0.65f + rssi * 0.35f
        }
        val resolvedTx = txPower ?: existing?.txPowerDbm
        val dist = computeDistanceMeters(smoothed, (resolvedTx ?: DEFAULT_TX_POWER_1M.toInt()).toFloat())
        val bestName = if (existing != null && !existing.name.startsWith("Bluetooth Device (") && name.startsWith("Bluetooth Device (")) {
            existing.name
        } else {
            name
        }

        nearbyMap[address] = NearbyBtDevice(
            address = address,
            name = bestName,
            rssi = rssi,
            smoothedRssi = smoothed,
            distanceMeters = dist,
            txPowerDbm = resolvedTx,
            isPaired = isPaired || (existing?.isPaired == true),
            isBle = isBle,
            lastSeenMs = now
        )
    }

    private fun publishNearbyDevices() {
        val now = System.currentTimeMillis()
        val filtered = nearbyMap.values
            .filter { it.isPaired || (now - it.lastSeenMs) <= NEARBY_STALE_MS }
            .sortedWith(
                compareByDescending<NearbyBtDevice> { it.rssi > -98 }
                    .thenByDescending { it.smoothedRssi }
            )
            .take(20)
        _nearbyDevices.value = filtered
    }

    // --- Hardware Radio Orchestration ---

    @SuppressLint("MissingPermission")
    private fun startHardwareScanners(device: BluetoothCarDevice) {
        val adapter = getBluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            _proximityState.value = _proximityState.value.copy(
                isBluetoothOff = true,
                statusText = "Bluetooth is turned off. Please enable Bluetooth."
            )
            return
        }

        // Priority 1: Low-Latency BLE Scanner (sees BLE 5.0 Extended + Legacy ads)
        ensureBleScannerStarted(adapter, lowLatency = true)

        // Priority 2: Direct GATT Connection (LE transport) for live readRemoteRssi()
        attemptGattConnect(device.address)

        // Priority 3: Staggered Classic BT Discovery Fallback ONLY if no BLE/GATT arrives after 2.8s
        classicFallbackJob?.cancel()
        classicDiscoveryRestartCount = 0
        classicFallbackJob = scope.launch {
            delay(CLASSIC_FALLBACK_DELAY_MS)
            if (isActive && _proximityState.value.isSearching && lastBleOrGattPacketMs == 0L) {
                startClassicDiscoveryFallback(adapter)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun ensureBleScannerStarted(adapter: BluetoothAdapter, lowLatency: Boolean = true) {
        val desiredMode = if (lowLatency) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_BALANCED
        if (isBleScannerRunning && currentBleScanMode == desiredMode) return
        if (isBleScannerRunning) {
            stopBleScannerOnly()
        }
        try {
            val scanner: BluetoothLeScanner = adapter.bluetoothLeScanner ?: return
            val builder = ScanSettings.Builder()
                .setScanMode(desiredMode)
                .setReportDelay(0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                builder
                    .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                    .setMatchMode(if (lowLatency) ScanSettings.MATCH_MODE_AGGRESSIVE else ScanSettings.MATCH_MODE_STICKY)
                    .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setLegacy(false)
            }
            scanner.startScan(null, builder.build(), bleScanCallback)
            isBleScannerRunning = true
            currentBleScanMode = desiredMode
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start BLE Scan", e)
            isBleScannerRunning = false
            currentBleScanMode = -1
        }
    }

    @SuppressLint("MissingPermission")
    private fun attemptGattConnect(address: String) {
        if (!_proximityState.value.isSearching) return
        try {
            val adapter = getBluetoothAdapter() ?: return
            val remoteDevice = adapter.getRemoteDevice(address) ?: return
            val oldGatt = bluetoothGatt
            bluetoothGatt = null
            if (oldGatt != null) {
                try {
                    oldGatt.disconnect()
                    oldGatt.close()
                } catch (_: Exception) {}
            }
            bluetoothGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                remoteDevice.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                remoteDevice.connectGatt(context, false, gattCallback)
            }
        } catch (e: Exception) {
            Log.w(TAG, "GATT LE connect unavailable for $address: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun startClassicDiscoveryFallback(adapter: BluetoothAdapter) {
        val session = activeSessionId
        synchronized(classicReceiverLock) {
            if (activeSessionId != session || !_proximityState.value.isSearching) return
            try {
                val filter = IntentFilter().apply {
                    addAction(BluetoothDevice.ACTION_FOUND)
                    addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                }
                if (!isClassicReceiverRegistered) {
                    ContextCompat.registerReceiver(
                        context,
                        classicDiscoveryReceiver,
                        filter,
                        ContextCompat.RECEIVER_EXPORTED
                    )
                    isClassicReceiverRegistered = true
                }
                isClassicDiscoveryModeActive = true
                if (!adapter.isDiscovering) {
                    adapter.startDiscovery()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start Classic BT Discovery fallback", e)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopClassicDiscoveryOnly() {
        isClassicDiscoveryModeActive = false
        classicRestartJob?.cancel()
        classicRestartJob = null
        try {
            val adapter = getBluetoothAdapter()
            if (adapter?.isDiscovering == true) {
                adapter.cancelDiscovery()
            }
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    private fun stopBleScannerOnly() {
        if (!isBleScannerRunning) return
        try {
            getBluetoothAdapter()?.bluetoothLeScanner?.stopScan(bleScanCallback)
        } catch (_: Exception) {}
        isBleScannerRunning = false
        currentBleScanMode = -1
    }

    private fun startGattRssiPolling() {
        gattRssiPollJob?.cancel()
        gattRssiPollJob = scope.launch {
            while (isActive && _proximityState.value.isSearching) {
                try {
                    @SuppressLint("MissingPermission")
                    bluetoothGatt?.readRemoteRssi()
                } catch (_: Exception) {}
                delay(GATT_RSSI_POLL_INTERVAL_MS)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun restartClassicDiscoveryIfNeeded() {
        if (!_proximityState.value.isSearching || !isClassicDiscoveryModeActive) return
        // Cap Classic BT Inquiry cycles (high radio power ~200mW) with a 3s cooldown between inquiries
        if (classicDiscoveryRestartCount >= 10) {
            isClassicDiscoveryModeActive = false
            return
        }
        classicDiscoveryRestartCount++
        val session = activeSessionId
        classicRestartJob?.cancel()
        classicRestartJob = scope.launch {
            delay(3_000L)
            if (!isActive || activeSessionId != session || !_proximityState.value.isSearching || !isClassicDiscoveryModeActive) return@launch
            try {
                val adapter = getBluetoothAdapter()
                if (adapter != null && adapter.isEnabled && !adapter.isDiscovering) {
                    adapter.startDiscovery()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not restart classic discovery", e)
            }
        }
    }

    private fun startAccelerometer() {
        if (isAccelRegistered) return
        try {
            val mgr = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
            sensorManager = mgr
            val sensor = mgr.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
                ?: mgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (sensor != null) {
                // 250ms hardware FIFO batching cuts accelerometer CPU wakeups by 4x without affecting walking detection
                mgr.registerListener(accelListener, sensor, SensorManager.SENSOR_DELAY_UI, 250_000)
                isAccelRegistered = true
            }
        } catch (_: Exception) {}
    }

    private fun stopAccelerometer() {
        if (!isAccelRegistered) return
        try {
            sensorManager?.unregisterListener(accelListener)
        } catch (_: Exception) {}
        isAccelRegistered = false
    }

    private fun resetFilterState() {
        synchronized(rawWindow) { rawWindow.clear() }
        synchronized(recentSamples) { recentSamples.clear() }
        synchronized(walkingBearingVotes) { walkingBearingVotes.clear() }
        synchronized(rssiSparkline) { rssiSparkline.clear() }
        synchronized(sectorRssi) {
            sectorRssi.fill(Float.NaN)
            sectorTimestamp.fill(0L)
            sectorHits.fill(0)
        }
        kalmanEstimate = Float.NaN
        kalmanErrorCov = 4.0f
        calibratedTxPower1m = DEFAULT_TX_POWER_1M
        hasDeviceReportedTxPower = false
        hasUserCalibratedTxPower = false
        previousSignalTier = BtSignalTier.SEARCHING
        lastBleOrGattPacketMs = 0L
        lastPulseTimeMs = 0L
        lastAlignmentHapticMs = 0L
        gattRetryCount = 0
        smoothedTargetBearing = Float.NaN
        activeSignalSource = "Scanning"
    }

    @SuppressLint("MissingPermission")
    fun stopProximityFinder() {
        activeSessionId = sessionCounter.incrementAndGet()
        mainHandler.removeCallbacksAndMessages(null)
        _proximityState.value = BtProximityState(isSearching = false)

        activeJob?.cancel()
        activeJob = null
        gattRssiPollJob?.cancel()
        gattRssiPollJob = null
        classicFallbackJob?.cancel()
        classicFallbackJob = null
        stopAccelerometer()
        stopClassicDiscoveryOnly()

        // Keep BLE scanner alive if Developer Options nearby scanner is still open
        if (!_isNearbyScanning.value) {
            stopBleScannerOnly()
        }

        synchronized(classicReceiverLock) {
            if (isClassicReceiverRegistered) {
                try {
                    context.unregisterReceiver(classicDiscoveryReceiver)
                } catch (_: Exception) {}
                isClassicReceiverRegistered = false
            }
        }

        val oldGatt = bluetoothGatt
        bluetoothGatt = null
        try {
            oldGatt?.disconnect()
            oldGatt?.close()
        } catch (_: Exception) {}

        targetAddress = null
        targetName = null
        targetGpsLat = null
        targetGpsLng = null
        liveLocationProvider = null
        resetFilterState()
    }

    private fun getBluetoothAdapter(): BluetoothAdapter? {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        @Suppress("DEPRECATION")
        return bluetoothManager?.adapter ?: BluetoothAdapter.getDefaultAdapter()
    }

    fun hasBluetoothPermissions(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scan = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN)
            val connect = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
            return scan == PackageManager.PERMISSION_GRANTED && connect == PackageManager.PERMISSION_GRANTED
        }
        val fineLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        return fineLocation == PackageManager.PERMISSION_GRANTED
    }

    private fun normalizeAngle(deg: Float): Float {
        if (!deg.isFinite()) return 0f
        val mod = deg % 360f
        return if (mod < 0f) mod + 360f else mod
    }

    private fun angularDifference(a: Float, b: Float): Float {
        val diff = abs(normalizeAngle(a) - normalizeAngle(b))
        return if (diff > 180f) 360f - diff else diff
    }

    private fun blendAngles(angleA: Float, angleB: Float, weightB: Float): Float {
        if (!angleA.isFinite() && !angleB.isFinite()) return 0f
        if (!angleA.isFinite()) return normalizeAngle(angleB)
        if (!angleB.isFinite()) return normalizeAngle(angleA)
        val wB = if (weightB.isFinite()) weightB.coerceIn(0f, 1f) else 0f
        val wA = 1f - wB
        val radA = Math.toRadians(angleA.toDouble())
        val radB = Math.toRadians(angleB.toDouble())
        val s = wA * sin(radA) + wB * sin(radB)
        val c = wA * cos(radA) + wB * cos(radB)
        return normalizeAngle(Math.toDegrees(atan2(s, c)).toFloat())
    }
}
