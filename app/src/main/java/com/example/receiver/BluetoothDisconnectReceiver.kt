package com.example.receiver

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.example.data.database.AppDatabase
import com.example.data.entity.BluetoothCarDevice
import com.example.data.entity.ParkingSpot
import com.example.notification.ParkingNotificationHelper
import com.example.sensor.LocationHelper
import com.example.sensor.UndergroundEntranceTracker
import com.example.ui.i18n.getAppStrings
import com.example.util.BluetoothDeviceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class BluetoothDisconnectReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BluetoothReceiver"
        private const val DEBOUNCE_WINDOW_MS = 4_000L // Fast 4 seconds window for hardware disconnects
        private const val CONNECT_DEBOUNCE_WINDOW_MS = 2_500L

        private val processLock = Any()
        private val connectLock = Any()

        @Volatile
        private var isDisconnectProcessing: Boolean = false

        @Volatile
        private var disconnectProcessingStartTime: Long = 0L

        @Volatile
        private var lastDisconnectHandledTime: Long = 0L

        @Volatile
        private var lastSavedAddress: String? = null

        @Volatile
        private var isConnectProcessing: Boolean = false

        @Volatile
        private var lastConnectHandledTime: Long = 0L

        @Volatile
        private var lastConnectedAddress: String? = null

        fun resetProcessingState() {
            synchronized(processLock) {
                isDisconnectProcessing = false
            }
        }

        val VEHICLE_KEYWORDS = listOf(
            "car", "auto", "vehicle", "infotainment",
            "head unit", "sync", "uconnect", "carplay",
            "android auto", "toyota", "vw", "volkswagen", "bmw", "audi", "mercedes",
            "ford", "hyundai", "kia", "nissan", "honda", "tesla", "chevy", "chevrolet",
            "mazda", "subaru", "jeep", "dodge", "ram", "lexus", "volvo", "renault",
            "peugeot", "fiat", "skoda", "seat", "citroen", "citroën", "opel", "mitsubishi",
            "land rover", "range rover", "porsche", "alfa", "alfa romeo", "suzuki", "genesis",
            "mmi", "idrive", "jaguar", "mini", "dacia", "cupra", "polestar",
            "infiniti", "acura", "cadillac", "lincoln", "buick", "gmc", "chrysler",
            "saab", "carkit", "car kit", "car audio", "car bt", "automotive", "entune",
            "mconnect", "mbux", "r-link", "starlink"
        )

        private val VEHICLE_REGEX_PATTERNS = listOf(
            Regex("""\b(car|cars|auto|automotive|carkit|car\s*kit|car\s*audio|car\s*bt|car\s*stereo|car\s*radio|car\s*media|head\s*unit|infotainment)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(carplay|android\s*auto|uconnect|idrive|entune|mconnect|mbux|r-link|starlink)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(audi\s*mmi|\bmmi\b|ford\s*sync|\bsync\b)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(toyota|volkswagen|\bvw\b|\bbmw\b|mercedes|mercedes-benz|ford|hyundai|kia|nissan|honda|tesla)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(chevy|chevrolet|mazda|subaru|jeep|dodge|\bram\b|lexus|volvo|renault|peugeot|fiat|skoda|citroen|citroën)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(opel|mitsubishi|land\s*rover|range\s*rover|porsche|alfa\s*romeo|\balfa\b|suzuki|genesis|jaguar|\bmini\b|dacia|cupra|polestar)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(infiniti|acura|cadillac|lincoln|buick|\bgmc\b|chrysler|saab|bentley|maserati|aston\s*martin|ferrari|lamborghini)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(smart\s*fortwo|smart\s*eq|smart\s*car|\bseat\b)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(pioneer\s*(avh|dmx|deh|sph)|kenwood\s*(dmx|ddx|kdc)|alpine\s*(ilx|ine|cde)|sony\s*(xav|mex))\b""", RegexOption.IGNORE_CASE)
        )

        fun hasVehicleKeywords(name: String?): Boolean {
            if (name.isNullOrBlank()) return false
            if (BluetoothDeviceHelper.hasNonCarKeywords(name)) return false
            val trimmed = name.trim()
            return VEHICLE_REGEX_PATTERNS.any { it.containsMatchIn(trimmed) }
        }

        fun isProfileConnectionEvent(action: String?, profileState: Int = -1, adapterState: Int = -1): Boolean {
            val isAclConnected = action == BluetoothDevice.ACTION_ACL_CONNECTED
            val isAdapterConnConnected = action == BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED &&
                    adapterState == BluetoothAdapter.STATE_CONNECTED
            val isA2dpConnected = (action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ||
                    action == "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED") &&
                    profileState == BluetoothProfile.STATE_CONNECTED
            val isHeadsetConnected = (action == BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED ||
                    action == "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED") &&
                    profileState == BluetoothProfile.STATE_CONNECTED
            return isAclConnected || isAdapterConnConnected || isA2dpConnected || isHeadsetConnected
        }

        fun isProfileDisconnectionEvent(action: String?, profileState: Int = -1, adapterState: Int = -1): Boolean {
            val isAclDisconnect = action == BluetoothDevice.ACTION_ACL_DISCONNECTED
            val isAdapterConnDisconnect = action == BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED &&
                    adapterState == BluetoothAdapter.STATE_DISCONNECTED
            val isA2dpDisconnect = (action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ||
                    action == "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED") &&
                    profileState == BluetoothProfile.STATE_DISCONNECTED
            val isHeadsetDisconnect = (action == BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED ||
                    action == "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED") &&
                    profileState == BluetoothProfile.STATE_DISCONNECTED
            val isBtTurningOff = action == BluetoothAdapter.ACTION_STATE_CHANGED &&
                    (adapterState == BluetoothAdapter.STATE_TURNING_OFF || adapterState == BluetoothAdapter.STATE_OFF)
            val isSimulatedDisconnect = action == "com.example.autopark.ACTION_SIMULATE_DISCONNECT"
            return isAclDisconnect || isAdapterConnDisconnect || isA2dpDisconnect ||
                    isHeadsetDisconnect || isBtTurningOff || isSimulatedDisconnect
        }
    }

    @SuppressLint("MissingPermission", "WakelockTimeout")
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.d(TAG, "onReceive action: $action")

        // 1. Handle system boot / update actions to warm up Application & services
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Log.d(TAG, "Device booted / package replaced; app initialized.")
            if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                com.example.util.WhatsNewManager.onPackageReplaced(context)
            }
            com.example.geofence.GeofenceManager.restoreOnStartup(context)
            ParkingTimerAlarmReceiver.rescheduleFromPrefs(context)
            return
        }

        // 2. Safe device extraction compatible with Android 13+ (Tiramisu) and legacy versions
        val device: BluetoothDevice? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    ?: @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
        } catch (_: Throwable) {
            null
        }

        val rawAddress: String? = intent.getStringExtra("simulated_address")
            ?: try { device?.address } catch (_: Throwable) { null }

        val rawName: String? = intent.getStringExtra("simulated_name")
            ?: intent.getStringExtra(BluetoothDevice.EXTRA_NAME)
            ?: try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    device?.alias ?: device?.name
                } else {
                    device?.name
                }
            } catch (_: Throwable) {
                null
            }

        // 3. Classify event type BEFORE acquiring WakeLock so unrelated broadcasts cost 0 power
        val profileState = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
        val adapterConnState = intent.getIntExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, -1)
        val adapterState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)

        val isConnectedEvent = isProfileConnectionEvent(action, profileState, adapterConnState)
        val isSimulatedDisconnect = action == "com.example.autopark.ACTION_SIMULATE_DISCONNECT"
        val isBtTurningOff = action == BluetoothAdapter.ACTION_STATE_CHANGED &&
                (adapterState == BluetoothAdapter.STATE_TURNING_OFF || adapterState == BluetoothAdapter.STATE_OFF)
        val isDisconnectEvent = isProfileDisconnectionEvent(
            action = action,
            profileState = profileState,
            adapterState = if (action == BluetoothAdapter.ACTION_STATE_CHANGED) adapterState else adapterConnState
        )

        if (!isConnectedEvent && !isDisconnectEvent) {
            return
        }

        // Acquire a temporary partial WakeLock so Android Doze doesn't suspend the CPU
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "PixelParking:BluetoothDisconnectWakeLock"
            )?.apply {
                setReferenceCounted(false)
                acquire(25_000L) // Safe cap: release after 25 seconds max
            }
        } catch (_: Throwable) {
            null
        }

        // 4. Handle connection events: refresh last-connected timestamp and register vehicle if new
        if (isConnectedEvent) {
            val connKey = rawAddress?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
                ?: rawName?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
                ?: "UNKNOWN"
            val nowConnect = System.currentTimeMillis()
            val shouldHandleConnect = synchronized(connectLock) {
                val duplicateRecent = connKey == lastConnectedAddress &&
                    lastConnectHandledTime > 0L &&
                    (nowConnect - lastConnectHandledTime) < CONNECT_DEBOUNCE_WINDOW_MS
                if ((isConnectProcessing && duplicateRecent) || duplicateRecent) {
                    false
                } else {
                    isConnectProcessing = true
                    lastConnectHandledTime = nowConnect
                    lastConnectedAddress = connKey
                    true
                }
            }
            if (!shouldHandleConnect) {
                safeReleaseWakeLock(wakeLock)
                return
            }

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = AppDatabase.getDatabase(context)
                    val repository = com.example.data.repository.ParkingRepository(
                        db.parkingSpotDao(),
                        db.bluetoothCarDeviceDao()
                    )

                    val connAddress = rawAddress
                    val connName = rawName

                    val matched = repository.findMatchingDevice(connAddress, connName)
                        ?: if (!connAddress.isNullOrBlank()) repository.getDeviceByAddress(connAddress) else null

                    if (matched != null) {
                        repository.updateBluetoothDevice(matched.copy(lastConnectedTimestamp = System.currentTimeMillis()))
                    } else if (!connAddress.isNullOrBlank()) {
                        val isBonded = try {
                            device?.bondState == BluetoothDevice.BOND_BONDED
                        } catch (_: Throwable) {
                            false
                        }
                        if (isBonded) {
                            val effectiveName = connName ?: "Bluetooth Device"
                            val isCar = BluetoothDeviceHelper.isCarDevice(name = effectiveName, bluetoothDevice = device)
                            repository.registerBluetoothDevice(
                                BluetoothCarDevice(
                                    address = connAddress,
                                    name = effectiveName,
                                    originalName = effectiveName,
                                    deviceType = if (isCar) "Car Audio / Infotainment" else "Bluetooth Device",
                                    isMonitoredCar = isCar,
                                    lastConnectedTimestamp = System.currentTimeMillis()
                                ),
                                setAsPrimary = isCar
                            )
                        }
                    }

                    // If a navigation was running or an active spot exists for this car, mark it as found automatically upon connecting
                    val activeSpot = repository.getActiveSpotDirect()
                    if (activeSpot != null && activeSpot.isActive) {
                        val isCarMatch = if (!connAddress.isNullOrBlank() && !activeSpot.bluetoothDeviceAddress.isNullOrBlank()) {
                            activeSpot.bluetoothDeviceAddress.equals(connAddress, ignoreCase = true)
                        } else if (!connName.isNullOrBlank() && !activeSpot.bluetoothDeviceName.isNullOrBlank()) {
                            activeSpot.bluetoothDeviceName.equals(connName, ignoreCase = true)
                        } else {
                            matched?.isMonitoredCar == true || repository.getMonitoredDevicesDirect().any { it.address.equals(connAddress, ignoreCase = true) }
                        }
                        if (isCarMatch) {
                            Log.d(TAG, "Car connected while active parking/navigation was present. Marking car as found.")
                            repository.deactivateActiveSpot()
                            try {
                                com.example.service.ParkingRadarService.stop(context)
                            } catch (_: Throwable) {}
                            try {
                                com.example.wear.WearDataLayerBridge.getInstance(context).syncParkingSpot(null)
                            } catch (_: Throwable) {}
                        }
                    }

                    val isCarOrMonitored = matched?.isMonitoredCar == true ||
                            (connName != null && BluetoothDeviceHelper.isCarDevice(name = connName, bluetoothDevice = device)) ||
                            repository.getMonitoredDevicesDirect().any { it.address.equals(connAddress, ignoreCase = true) }

                    if (isCarOrMonitored) {
                        val activeCarName = matched?.name ?: connName ?: "Car Bluetooth"
                        // Warm up GPS & fused location ONLY for monitored vehicles (never earbuds/smartwatches)
                        try {
                            LocationHelper.warmUpLocation(context)
                        } catch (_: Throwable) {}
                        UndergroundEntranceTracker.clearPendingEntrance(context)
                        com.example.geofence.GeofenceManager.onBluetoothCarConnected(context)
                        com.example.service.AutoParkLocationService.startWatching(context, activeCarName, connAddress)
                    } else if (matched?.isMonitoredCar == true && com.example.geofence.GeofenceManager.isWalkAwayEnabled(context)) {
                        com.example.geofence.GeofenceManager.clearGpsBuffer(context)
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "Error updating connected device", e)
                } finally {
                    synchronized(connectLock) {
                        isConnectProcessing = false
                    }
                    try {
                        if (wakeLock?.isHeld == true) wakeLock.release()
                    } catch (_: Throwable) {}
                    pendingResult.finish()
                }
            }
            return
        }

        // 5. Handle disconnect triggers (already classified above)
        if (!isDisconnectEvent) {
            safeReleaseWakeLock(wakeLock)
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            var acquiredProcessingLock = false
            try {
                val db = AppDatabase.getDatabase(context)
                val repository = com.example.data.repository.ParkingRepository(
                    db.parkingSpotDao(),
                    db.bluetoothCarDeviceDao()
                )

                // 6. Check explicitly selected (monitored) car devices from the BT car menu
                var allMonitored = repository.getMonitoredDevicesDirect()
                if (allMonitored.isEmpty() && !isSimulatedDisconnect) {
                    val allDevices = repository.getAllDevicesDirect()
                    val candidateCar = allDevices.firstOrNull { dev ->
                        dev.isMonitoredCar ||
                            BluetoothDeviceHelper.isCarDevice(dev.name, dev.deviceType) ||
                            (dev.originalName.isNotBlank() && BluetoothDeviceHelper.isCarDevice(dev.originalName, dev.deviceType))
                    } ?: if (!rawAddress.isNullOrBlank() || !rawName.isNullOrBlank()) {
                        repository.findMatchingDevice(rawAddress, rawName)?.takeIf {
                            it.isMonitoredCar ||
                                BluetoothDeviceHelper.isCarDevice(it.name, it.deviceType) ||
                                (it.originalName.isNotBlank() && BluetoothDeviceHelper.isCarDevice(it.originalName, it.deviceType))
                        }
                    } else null

                    if (candidateCar != null) {
                        Log.d(TAG, "Auto-monitoring '${candidateCar.name}' for disconnect auto-park.")
                        repository.setDeviceMonitored(candidateCar.address, true)
                        allMonitored = listOf(candidateCar.copy(isMonitoredCar = true))
                    } else if (BluetoothDeviceHelper.isCarDevice(rawName)) {
                        val newCar = BluetoothCarDevice(
                            address = rawAddress ?: "00:00:00:00:00:00",
                            name = rawName ?: "Car Bluetooth",
                            originalName = rawName ?: "Car Bluetooth",
                            deviceType = "Car Audio / Infotainment",
                            isMonitoredCar = true,
                            lastConnectedTimestamp = System.currentTimeMillis()
                        )
                        repository.registerBluetoothDevice(newCar, setAsPrimary = true)
                        allMonitored = listOf(newCar)
                    }
                }

                val targetAddress: String? = rawAddress
                val targetName: String? = rawName

                // Resolve matching vehicle against monitored vehicles
                val resolvedVehicle: BluetoothCarDevice? = if (isSimulatedDisconnect) {
                    repository.findMatchingMonitoredDevice(targetAddress, targetName)
                        ?: if (!targetAddress.isNullOrBlank()) {
                            repository.getDeviceByAddress(targetAddress)?.takeIf { it.isMonitoredCar }
                        } else null
                        ?: allMonitored.firstOrNull()
                        ?: BluetoothCarDevice(
                            name = targetName ?: "Developer Test Car",
                            originalName = targetName ?: "Developer Test Car",
                            address = targetAddress ?: "AA:BB:CC:DD:EE:FF",
                            deviceType = "Car",
                            isMonitoredCar = true
                        )
                } else if (!targetAddress.isNullOrBlank() || !targetName.isNullOrBlank()) {
                    // Physical device disconnect: MUST match a monitored vehicle!
                    // Do NOT fallback to sole monitored car if an unrelated device (smartwatch, headphones) disconnected!
                    val matchedMonitored = repository.findMatchingMonitoredDevice(targetAddress, targetName)
                    if (matchedMonitored != null) {
                        matchedMonitored
                    } else if (com.example.service.AutoParkLocationService.isWatching &&
                        !com.example.service.AutoParkLocationService.watchedCarAddress.isNullOrBlank() &&
                        (targetAddress.isNullOrBlank() || targetAddress.equals(com.example.service.AutoParkLocationService.watchedCarAddress, ignoreCase = true))
                    ) {
                        repository.getDeviceByAddress(com.example.service.AutoParkLocationService.watchedCarAddress!!)
                    } else {
                        // Unrelated Bluetooth device disconnected (e.g. smartwatch, earbuds). Ignore completely!
                        null
                    }
                } else {
                    // Disconnect event with no target device info (e.g., Bluetooth turned off completely on phone)
                    if (isBtTurningOff) {
                        if (com.example.service.AutoParkLocationService.isWatching &&
                            !com.example.service.AutoParkLocationService.watchedCarAddress.isNullOrBlank()
                        ) {
                            repository.getDeviceByAddress(com.example.service.AutoParkLocationService.watchedCarAddress!!)
                        } else if (allMonitored.size == 1) {
                            allMonitored.first()
                        } else {
                            allMonitored.maxByOrNull { it.lastConnectedTimestamp }
                        }
                    } else null
                }

                if (!isSimulatedDisconnect && resolvedVehicle == null) {
                    Log.d(
                        TAG,
                        "Ignored disconnect: disconnected device ($targetAddress, $targetName) is not a monitored car."
                    )
                    return@launch
                }

                val targetVehicle = resolvedVehicle ?: BluetoothCarDevice(
                    name = targetName ?: "Developer Test Car",
                    originalName = targetName ?: "Developer Test Car",
                    address = targetAddress ?: "AA:BB:CC:DD:EE:FF",
                    deviceType = "Car",
                    isMonitoredCar = true
                )

                // Strict process synchronization: drops concurrent or rapid post-save duplicate broadcasts for this car.
                // Note: lastDisconnectHandledTime is ONLY committed once a parking spot is actually saved,
                // so an early sub-profile disconnect (e.g. A2DP dropping 1-2s before HFP/ACL) that aborts
                // because ACL is still tearing down will NEVER block the real ACL_DISCONNECTED broadcast!
                val entryTime = System.currentTimeMillis()
                val candidateKey = targetVehicle.address.trim().uppercase().ifBlank { targetVehicle.name.trim().uppercase() }
                val shouldProceed = synchronized(processLock) {
                    val now = System.currentTimeMillis()
                    if (isDisconnectProcessing && (now - disconnectProcessingStartTime) > 30_000L) {
                        isDisconnectProcessing = false
                    }
                    val debounce = if (isSimulatedDisconnect) 3_000L else DEBOUNCE_WINDOW_MS
                    val sameAsLastSaved = lastSavedAddress == null ||
                        candidateKey.isBlank() ||
                        candidateKey.equals(lastSavedAddress, ignoreCase = true)
                    if (isDisconnectProcessing) {
                        Log.d(TAG, "Dropping disconnect broadcast: another disconnect event is currently being processed")
                        false
                    } else if (sameAsLastSaved && lastDisconnectHandledTime > 0L && (now - lastDisconnectHandledTime) < debounce) {
                        Log.d(TAG, "Dropping duplicate disconnect broadcast received within post-save debounce window ($debounce ms)")
                        false
                    } else {
                        isDisconnectProcessing = true
                        disconnectProcessingStartTime = now
                        true
                    }
                }

                if (!shouldProceed) {
                    return@launch
                }
                acquiredProcessingLock = true
                com.example.geofence.GeofenceManager.markBluetoothSaveInProgress(context)

                // 7. Handle Disconnection Event directly inside goAsync() with WakeLock:
                // Reliable execution that works even when the app is completely closed or killed.
                withTimeoutOrNull(25_000L) {
                    val activeSpot = repository.getActiveSpotDirect()
                    val mostRecentSpot = repository.getMostRecentSpotDirect()
                    val referenceSpot = activeSpot ?: mostRecentSpot

                    // Prioritize user's custom renamed vehicle name
                    val effectiveDeviceName = targetVehicle.name.ifBlank { null }
                        ?: targetVehicle.originalName.ifBlank { null }
                        ?: targetName?.ifBlank { null }
                        ?: "Car Bluetooth"

                    val effectiveDeviceAddress = targetVehicle.address.ifBlank { null }
                        ?: targetAddress?.ifBlank { null }
                        ?: "00:00:00:00:00:00"

                    // Support simulated coordinates from debug test actions if provided
                    val simLat = intent.getDoubleExtra("simulated_lat", 0.0)
                    val simLng = intent.getDoubleExtra("simulated_lng", 0.0)
                    val simAlt = intent.getDoubleExtra("simulated_alt", 0.0)
                    val simAcc = intent.getFloatExtra("simulated_accuracy", 10f)

                    val location: android.location.Location? = if (simLat != 0.0 || simLng != 0.0) {
                        android.location.Location("simulation").apply {
                            latitude = simLat
                            longitude = simLng
                            altitude = simAlt
                            accuracy = simAcc
                        }
                    } else {
                        // Rapid pinpoint live fix acquisition (1.0-2.4s) prioritizing fresh satellite/fused coordinates
                        LocationHelper.getLocationForAutoPark(
                            context,
                            oldSpotLat = referenceSpot?.latitude,
                            oldSpotLng = referenceSpot?.longitude,
                            oldSpotTimestamp = referenceSpot?.timestamp ?: 0L,
                            triggerTime = entryTime
                        ) ?: LocationHelper.getBestAvailableInstantFix(context)
                    }

                    // In-Transit Motion Safeguard:
                    // Only abort if a genuinely FRESH post-disconnect live GPS fix proves the vehicle is still
                    // moving in transit (>= 3.5 m/s ~ 12.6 km/h). Never abort on pre-disconnect or cached fixes
                    // (e.g. pulling into a parking spot right before ignition-off, or last outdoor ramp fix before an underground blackout).
                    val locAgeFromNow = if (location != null && location.time > 0L) (System.currentTimeMillis() - location.time) else Long.MAX_VALUE
                    val isFreshPostDisconnectLiveFix = location != null &&
                        location.provider != "persisted_cache" &&
                        (location.time - entryTime) >= 300L &&
                        locAgeFromNow in -5_000L..10_000L &&
                        location.accuracy in 0.1f..28f
                    if (!isSimulatedDisconnect && isFreshPostDisconnectLiveFix && location.hasSpeed() && location.speed >= 3.5f) {
                        Log.w(TAG, "Aborting auto-park: fresh post-disconnect fix shows vehicle moving in transit (${location.speed} m/s).")
                        return@withTimeoutOrNull
                    }

                    // Red-Light & Profile-Pause Connection Safeguard:
                    // If the car device is STILL connected to Bluetooth after location acquisition delay,
                    // abort auto-save. When an audio sub-profile (A2DP/Headset) drops 0.5-1.5s ahead of ACL on ignition-off,
                    // re-check once after a brief 1.2s settle delay before treating it as a red-light pause.
                    if (!isSimulatedDisconnect && effectiveDeviceAddress.isNotBlank() && !effectiveDeviceAddress.startsWith("AA:BB:CC")) {
                        var stillConnected = BluetoothDeviceHelper.isDeviceConnected(context, effectiveDeviceAddress)
                        if (stillConnected && action != BluetoothDevice.ACTION_ACL_DISCONNECTED && !isBtTurningOff) {
                            kotlinx.coroutines.delay(1_200L)
                            stillConnected = BluetoothDeviceHelper.isDeviceConnected(context, effectiveDeviceAddress)
                        }
                        if (stillConnected) {
                            Log.w(
                                TAG,
                                "Aborting auto-park: vehicle '$effectiveDeviceAddress' is still connected to Bluetooth. Likely audio profile pause or start-stop at a red light."
                            )
                            return@withTimeoutOrNull
                        }
                    }

                    // Underground Parking Entrance Resolution (works for BT disconnect even if Walk Away is OFF,
                    // and even when GPS has completely blacked out inside a concrete garage!):
                    val undergroundResolution = if (!isSimulatedDisconnect) {
                        UndergroundEntranceTracker.resolveUndergroundEntranceForParking(
                            context = context,
                            currentLoc = location,
                            referenceSpotTimestamp = referenceSpot?.timestamp ?: 0L
                        )
                    } else {
                        com.example.sensor.ResolvedUndergroundParking(isUnderground = false)
                    }
                    UndergroundEntranceTracker.stopDrivingMonitor(context)

                    val isUndergroundFallback = undergroundResolution.isUnderground
                    var lat = 0.0
                    var lng = 0.0
                    var alt = 0.0
                    var accuracy = 0f

                    if (isUndergroundFallback) {
                        lat = undergroundResolution.latitude
                        lng = undergroundResolution.longitude
                        alt = undergroundResolution.altitude
                        accuracy = undergroundResolution.accuracy
                        Log.w(
                            TAG,
                            "Bluetooth Disconnect: Underground entrance confirmed (${undergroundResolution.reason}). " +
                                "Committing pinpoint entrance: ($lat, $lng, ±${accuracy}m)"
                        )
                    } else if (location != null && (location.latitude != 0.0 || location.longitude != 0.0)) {
                        lat = location.latitude
                        lng = location.longitude
                        alt = location.altitude
                        accuracy = location.accuracy
                    } else {
                        Log.w(TAG, "No valid fresh location fix or underground entrance available for auto-park. Aborting auto-save.")
                        return@withTimeoutOrNull
                    }

                    val strings = context.getAppStrings()

                    // Resolve street name when on a street, or clean coordinates in remote locations
                    val resolvedAddress = withTimeoutOrNull(2200L) {
                        LocationHelper.getStreetNameOrCoordinates(context, lat, lng)
                    } ?: LocationHelper.formatCoordinates(lat, lng)

                    val spotNote = if (isUndergroundFallback) {
                        String.format(strings.undergroundBtFallbackNote, accuracy.toInt().coerceAtLeast(1))
                    } else {
                        strings.bluetoothDisconnectNote
                    }

                    val spot = ParkingSpot(
                        latitude = lat,
                        longitude = lng,
                        altitude = alt,
                        accuracyMeters = accuracy,
                        address = resolvedAddress,
                        spotName = String.format(strings.autoSavedSpotDefaultName, effectiveDeviceName),
                        floorLevel = "",
                        note = spotNote,
                        timestamp = System.currentTimeMillis(),
                        isAutoSaved = true,
                        bluetoothDeviceName = effectiveDeviceName,
                        bluetoothDeviceAddress = effectiveDeviceAddress,
                        meterExpiryTimestamp = null,
                        isActive = true
                    )

                    // Stop any ongoing radar service or previous navigation
                    try {
                        com.example.service.ParkingRadarService.stop(context)
                    } catch (_: Throwable) {}

                    // Commit to Room database immediately so spot is 100% secured in just a few seconds
                    val newId = repository.saveNewParkingSpot(
                        spot = spot,
                        enableBtWalkAwayDedup = com.example.geofence.GeofenceManager.isBluetoothWalkAwayDedupEnabled(context)
                    )
                    val savedSpot = spot.copy(id = newId)
                    synchronized(processLock) {
                        lastDisconnectHandledTime = System.currentTimeMillis()
                        lastSavedAddress = effectiveDeviceAddress.trim().uppercase()
                    }

                    // Clear temporary underground entrance & suppress Walk Away for this parked session
                    UndergroundEntranceTracker.clearPendingEntrance(context)
                    com.example.geofence.GeofenceManager.recordBluetoothSpotSaved(context, spot.timestamp, lat, lng)

                    // Immediately sync active parking spot to Wear OS companion
                    try {
                        com.example.wear.WearDataLayerBridge.getInstance(context).syncParkingSpot(savedSpot)
                    } catch (_: Throwable) {}

                    // Emit ONE clear notification (special Underground Entrance explanation when underground, else standard BT saved)
                    ParkingNotificationHelper.showCarParkedNotification(context, savedSpot)
                    Log.d(TAG, "Successfully auto-parked vehicle '$effectiveDeviceName' ($effectiveDeviceAddress) [underground=$isUndergroundFallback] with ID: $newId at $resolvedAddress (±${accuracy}m)")

                    // If initial save fell back to coordinates due to network delay, resolve in background and update notification
                    if (LocationHelper.isCoordinatesString(resolvedAddress)) {
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                val asyncAddress = withTimeoutOrNull(6000L) {
                                    LocationHelper.getStreetNameOrCoordinates(context, lat, lng)
                                }
                                if (!asyncAddress.isNullOrBlank() && !LocationHelper.isCoordinatesString(asyncAddress) && asyncAddress != savedSpot.address) {
                                    val updatedSpot = savedSpot.copy(address = asyncAddress)
                                    repository.updateParkingSpot(updatedSpot)
                                    com.example.wear.WearDataLayerBridge.getInstance(context).syncParkingSpot(updatedSpot)
                                    ParkingNotificationHelper.showCarParkedNotification(context, updatedSpot)
                                    Log.d(TAG, "Updated database spot and notification with resolved street address: $asyncAddress")
                                }
                            } catch (e: Throwable) {
                                Log.d(TAG, "Background geocoding completed: ${e.message}")
                            }
                        }
                    }

                    try {
                        com.example.service.AutoParkLocationService.stopWatching(context)
                    } catch (_: Throwable) {}
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error during auto-park bluetooth disconnect handling", e)
            } finally {
                if (acquiredProcessingLock) {
                    com.example.geofence.GeofenceManager.clearBluetoothSaveInProgress(context)
                    resetProcessingState()
                }
                safeReleaseWakeLock(wakeLock)
                pendingResult.finish()
            }
        }
    }

    private fun safeReleaseWakeLock(wakeLock: PowerManager.WakeLock?) {
        try {
            if (wakeLock?.isHeld == true) wakeLock.release()
        } catch (_: Throwable) {}
    }
}
