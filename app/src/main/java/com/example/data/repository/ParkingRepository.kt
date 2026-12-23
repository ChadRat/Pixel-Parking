package com.example.data.repository

import android.content.Context
import android.location.Location
import android.util.Log
import androidx.room.withTransaction
import com.example.data.dao.BluetoothCarDeviceDao
import com.example.data.dao.ParkingSpotDao
import com.example.data.database.AppDatabase
import com.example.data.entity.BluetoothCarDevice
import com.example.data.entity.ParkingSpot
import com.example.data.entity.isBluetoothEntry
import com.example.data.entity.isCustomFarAwayEntry
import com.example.data.entity.isGeofenceEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull

class ParkingRepository(
    private val parkingSpotDao: ParkingSpotDao,
    private val bluetoothCarDeviceDao: BluetoothCarDeviceDao,
    private val database: AppDatabase? = null
) {
    val allSpots: Flow<List<ParkingSpot>> = parkingSpotDao.getAllSpots()
    val activeSpot: Flow<ParkingSpot?> = parkingSpotDao.getActiveSpot()
    val allDevices: Flow<List<BluetoothCarDevice>> = bluetoothCarDeviceDao.getAllDevices()
    val monitoredDevices: Flow<List<BluetoothCarDevice>> = bluetoothCarDeviceDao.getMonitoredDevices()
    val selectedCarDevice: Flow<BluetoothCarDevice?> = bluetoothCarDeviceDao.getSelectedMonitoredDeviceFlow()

    suspend fun saveNewParkingSpot(
        spot: ParkingSpot,
        allowGeofenceAfterBt: Boolean = false,
        enableBtWalkAwayDedup: Boolean = true
    ): Long {
        val sanitizedSpot = if (spot.isBluetoothEntry || spot.isGeofenceEntry || spot.isCustomFarAwayEntry) {
            spot.copy(floorLevel = "")
        } else {
            spot
        }
        val mostRecent = parkingSpotDao.getMostRecentSpotDirect()
        val refTimestamp = if (sanitizedSpot.timestamp > 0L) sanitizedSpot.timestamp else System.currentTimeMillis()
        if (mostRecent != null) {
            val timeDiffMs = kotlin.math.abs(refTimestamp - mostRecent.timestamp)
            val distMeters = try {
                com.example.sensor.LocationHelper.calculateDistanceMeters(
                    mostRecent.latitude, mostRecent.longitude,
                    sanitizedSpot.latitude, sanitizedSpot.longitude
                )
            } catch (_: Throwable) {
                999f
            }

            val isNearby = distMeters < 80f || (mostRecent.latitude == sanitizedSpot.latitude && mostRecent.longitude == sanitizedSpot.longitude)
            val isSameCoords = distMeters < 30f || (mostRecent.latitude == sanitizedSpot.latitude && mostRecent.longitude == sanitizedSpot.longitude)
            val isSameBtDevice = !sanitizedSpot.bluetoothDeviceAddress.isNullOrBlank() &&
                    sanitizedSpot.bluetoothDeviceAddress.equals(mostRecent.bluetoothDeviceAddress, ignoreCase = true)
            val isBothGeofence = sanitizedSpot.isGeofenceEntry && mostRecent.isGeofenceEntry

            // Case A: High-priority Bluetooth disconnect arrives and a Walk Away spot was recently saved
            // Bluetooth disconnect provides hardware-level vehicle certainty -> supersedes/upgrades recent Walk Away spot
            val isSameBtSpot = distMeters < com.example.geofence.GeofenceManager.SAME_PARKED_CAR_RADIUS_METERS ||
                (mostRecent.latitude == sanitizedSpot.latitude && mostRecent.longitude == sanitizedSpot.longitude)
            // Bound 30s GPS-drift cooldown to <= 350m so genuinely distinct locations (e.g. far-away saves or separate vehicles) are never merged
            val withinBtCooldown = timeDiffMs < com.example.geofence.GeofenceManager.BLUETOOTH_SAVE_WALK_AWAY_COOLDOWN_MS &&
                (distMeters <= 350f || isSameBtSpot)
            if (enableBtWalkAwayDedup && sanitizedSpot.isBluetoothEntry && mostRecent.isGeofenceEntry &&
                timeDiffMs < 2 * 60 * 1000L && (isSameBtSpot || withinBtCooldown)
            ) {
                try {
                    Log.d("ParkingRepository", "High-priority Bluetooth disconnect event supersedes recent geofence spot (${mostRecent.id})")
                } catch (_: Throwable) {}
                val upgradedSpot = mostRecent.copy(
                    latitude = sanitizedSpot.latitude,
                    longitude = sanitizedSpot.longitude,
                    altitude = if (sanitizedSpot.altitude != 0.0) sanitizedSpot.altitude else mostRecent.altitude,
                    accuracyMeters = if (sanitizedSpot.accuracyMeters > 0) sanitizedSpot.accuracyMeters else mostRecent.accuracyMeters,
                    address = if (sanitizedSpot.address.isNotBlank() && !sanitizedSpot.address.startsWith("Lat")) sanitizedSpot.address else mostRecent.address,
                    spotName = sanitizedSpot.spotName,
                    floorLevel = "",
                    bluetoothDeviceName = sanitizedSpot.bluetoothDeviceName,
                    bluetoothDeviceAddress = sanitizedSpot.bluetoothDeviceAddress,
                    note = sanitizedSpot.note.ifBlank { mostRecent.note },
                    isAutoSaved = true,
                    isActive = true
                )
                parkingSpotDao.updateSpot(upgradedSpot)
                return mostRecent.id
            }

            // Case B: Walk Away save arrives after a Bluetooth disconnect event already saved the spot
            // Within 30s debounce (plausible GPS/indoor drift <= 350m) OR same parked spot (< 45m, < 3 mins): Bluetooth spot takes precedence
            if (enableBtWalkAwayDedup && sanitizedSpot.isGeofenceEntry && mostRecent.isBluetoothEntry &&
                (withinBtCooldown || (isSameBtSpot && timeDiffMs < com.example.geofence.GeofenceManager.BLUETOOTH_SESSION_SUPPRESSION_MAX_MS))
            ) {
                if (!allowGeofenceAfterBt) {
                    try {
                        Log.d("ParkingRepository", "Walk Away event suppressed/merged into existing Bluetooth disconnect spot (${mostRecent.id})")
                    } catch (_: Throwable) {}
                    if (isSameBtSpot && sanitizedSpot.address.isNotBlank() && !sanitizedSpot.address.startsWith("Lat") && sanitizedSpot.address != "Unknown Address" &&
                        (mostRecent.address.isBlank() || mostRecent.address.startsWith("Lat") || mostRecent.address == "Unknown Address")
                    ) {
                        parkingSpotDao.updateSpot(mostRecent.copy(address = sanitizedSpot.address, floorLevel = "", isActive = true))
                    }
                    return mostRecent.id
                } else {
                    try {
                        Log.d("ParkingRepository", "Dev option enabled: allowing geofence auto-save even though Bluetooth spot exists (${mostRecent.id})")
                    } catch (_: Throwable) {}
                }
            }

            // Case C: Rapid broadcast duplicate detection (ACL + A2DP + Headset arriving within seconds)
            // Simultaneous profile broadcasts arrive within milliseconds at the exact same coordinates.
            // Never drop manual saves or cross-source saves (e.g. Walk Away when BT dedup is disabled).
            val isSameBtSource = sanitizedSpot.isBluetoothEntry && mostRecent.isBluetoothEntry && (
                isSameBtDevice ||
                (!sanitizedSpot.bluetoothDeviceName.isNullOrBlank() &&
                    sanitizedSpot.bluetoothDeviceName.equals(mostRecent.bluetoothDeviceName, ignoreCase = true))
            )
            val isRapidDuplicate = sanitizedSpot.isAutoSaved && mostRecent.isAutoSaved &&
                isSameCoords && timeDiffMs < 10_000L && (isSameBtSource || isBothGeofence)
            val isDuplicateGeofence = isBothGeofence && isNearby && timeDiffMs < 60_000L

            if (isRapidDuplicate || isDuplicateGeofence) {
                try {
                    Log.w("ParkingRepository", "Deduplicated parking spot save! Returning existing ID: ${mostRecent.id}")
                } catch (_: Throwable) {}
                if (sanitizedSpot.address.isNotBlank() && !sanitizedSpot.address.startsWith("Lat") && sanitizedSpot.address != "Unknown Address" &&
                    (mostRecent.address.isBlank() || mostRecent.address.startsWith("Lat") || mostRecent.address == "Unknown Address")
                ) {
                    val updatedFloor = if (mostRecent.isBluetoothEntry || mostRecent.isGeofenceEntry || mostRecent.isCustomFarAwayEntry) "" else mostRecent.floorLevel
                    parkingSpotDao.updateSpot(mostRecent.copy(address = sanitizedSpot.address, floorLevel = updatedFloor, isActive = true))
                }
                return mostRecent.id
            }
        }

        // Deactivate previous active spot first
        parkingSpotDao.deactivateAllSpots()
        return parkingSpotDao.insertSpot(sanitizedSpot.copy(isActive = true))
    }

    suspend fun getSpotById(id: Long): ParkingSpot? {
        return parkingSpotDao.getSpotById(id)
    }

    suspend fun updateParkingSpot(spot: ParkingSpot) {
        parkingSpotDao.updateSpot(spot)
    }

    suspend fun updateSpotNote(spotId: Long, newNote: String) {
        val spot = parkingSpotDao.getSpotById(spotId)
        if (spot != null) {
            parkingSpotDao.updateSpot(spot.copy(note = newNote))
        }
    }

    suspend fun setActiveSpot(spotId: Long) {
        val block: suspend () -> Unit = {
            val spot = parkingSpotDao.getSpotById(spotId)
            if (spot != null) {
                parkingSpotDao.deactivateAllSpots()
                parkingSpotDao.updateSpot(spot.copy(isActive = true))
            }
        }
        if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    suspend fun updateSpotAndActivate(
        id: Long,
        name: String,
        floor: String,
        note: String,
        photoUri: String?,
        updatePhoto: Boolean
    ): ParkingSpot? {
        val block: suspend () -> ParkingSpot? = {
            val spot = parkingSpotDao.getSpotById(id)
            if (spot != null) {
                val updated = spot.copy(
                    spotName = name,
                    floorLevel = floor,
                    note = note,
                    photoUri = if (updatePhoto) photoUri?.takeIf { it.isNotBlank() } else spot.photoUri,
                    isActive = true
                )
                parkingSpotDao.deactivateAllSpots()
                parkingSpotDao.updateSpot(updated)
                updated
            } else {
                null
            }
        }
        return if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    suspend fun getActiveSpotDirect(): ParkingSpot? {
        return parkingSpotDao.getActiveSpotDirect()
    }

    suspend fun getMostRecentSpotDirect(): ParkingSpot? {
        return parkingSpotDao.getMostRecentSpotDirect()
    }

    suspend fun deleteSpot(id: Long) {
        parkingSpotDao.deleteSpotById(id)
    }

    suspend fun clearHistory(excludedIds: List<Long> = emptyList()) {
        if (excludedIds.isEmpty()) {
            parkingSpotDao.clearAllSpots()
        } else {
            parkingSpotDao.clearSpotsExcept(excludedIds)
        }
    }

    suspend fun deactivateActiveSpot() {
        parkingSpotDao.deactivateAllSpots()
    }

    suspend fun getAllSpotsDirect(): List<ParkingSpot> {
        return parkingSpotDao.getAllSpotsDirect()
    }

    suspend fun restoreBackupData(
        spots: List<ParkingSpot>,
        devices: List<BluetoothCarDevice>,
        mergeWithExisting: Boolean = false
    ): Map<Long, Long> {
        val block: suspend () -> Map<Long, Long> = {
            val idMap = mutableMapOf<Long, Long>()
            if (!mergeWithExisting) {
                parkingSpotDao.clearAllSpots()
                if (spots.isNotEmpty()) {
                    // Pick at most one active spot by index so duplicate id == 0L entries never all become active
                    val newestActiveIndex = spots.withIndex()
                        .filter { it.value.isActive }
                        .maxByOrNull { it.value.timestamp }
                        ?.index
                    spots.forEachIndexed { index, spot ->
                        val normalized = spot.copy(
                            isActive = newestActiveIndex != null && index == newestActiveIndex
                        )
                        val insertedId = parkingSpotDao.insertSpot(normalized)
                        if (spot.id > 0L) {
                            idMap[spot.id] = insertedId
                        }
                    }
                }
                if (devices.isNotEmpty()) {
                    bluetoothCarDeviceDao.clearAllDevices()
                    bluetoothCarDeviceDao.insertAllDevices(devices)
                }
            } else {
                val existingSpots = parkingSpotDao.getAllSpotsDirect().toMutableList()
                val backupHasActive = spots.any { it.isActive }
                if (backupHasActive) {
                    parkingSpotDao.deactivateAllSpots()
                }
                val newestActiveIndex = spots.withIndex()
                    .filter { it.value.isActive }
                    .maxByOrNull { it.value.timestamp }
                    ?.index
                spots.forEachIndexed { index, spot ->
                    // Match duplicates strictly by timestamp + coordinates, never by primary key ID
                    val duplicate = existingSpots.firstOrNull { existing ->
                        kotlin.math.abs(existing.timestamp - spot.timestamp) < 2000L &&
                            kotlin.math.abs(existing.latitude - spot.latitude) < 1e-6 &&
                            kotlin.math.abs(existing.longitude - spot.longitude) < 1e-6
                    }
                    val shouldBeActive = newestActiveIndex != null && index == newestActiveIndex
                    if (duplicate != null) {
                        val updated = spot.copy(
                            id = duplicate.id,
                            isActive = if (backupHasActive) shouldBeActive else duplicate.isActive
                        )
                        parkingSpotDao.updateSpot(updated)
                        val dupIdx = existingSpots.indexOfFirst { it.id == duplicate.id }
                        if (dupIdx >= 0) existingSpots[dupIdx] = updated
                        if (spot.id > 0L) {
                            idMap[spot.id] = duplicate.id
                        }
                    } else {
                        // Insert with id = 0L so Room generates a fresh non-colliding primary key
                        val insertedId = parkingSpotDao.insertSpot(
                            spot.copy(
                                id = 0L,
                                isActive = shouldBeActive
                            )
                        )
                        existingSpots.add(spot.copy(id = insertedId, isActive = shouldBeActive))
                        if (spot.id > 0L) {
                            idMap[spot.id] = insertedId
                        }
                    }
                }
                if (devices.isNotEmpty()) {
                    bluetoothCarDeviceDao.insertAllDevices(devices)
                }
            }
            idMap
        }
        return if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    suspend fun getAllDevicesDirect(): List<BluetoothCarDevice> {
        return bluetoothCarDeviceDao.getAllDevicesDirect()
    }

    suspend fun getDeviceByAddress(address: String): BluetoothCarDevice? {
        return bluetoothCarDeviceDao.getDeviceByAddress(address)
    }

    suspend fun getMonitoredDevicesDirect(): List<BluetoothCarDevice> {
        return bluetoothCarDeviceDao.getMonitoredDevicesDirect()
    }

    suspend fun registerBluetoothDevice(device: BluetoothCarDevice, setAsPrimary: Boolean = false) {
        val existing = bluetoothCarDeviceDao.getDeviceByAddress(device.address)
        if (existing != null) {
            val origName = if (existing.originalName.isNotBlank()) existing.originalName else (if (device.originalName.isNotBlank()) device.originalName else device.name)
            val updated = existing.copy(
                originalName = origName,
                name = if (existing.isCustomRenamed) existing.name else device.name,
                deviceType = if (existing.deviceType.isNotBlank()) existing.deviceType else device.deviceType,
                isMonitoredCar = if (setAsPrimary) true else existing.isMonitoredCar
            )
            bluetoothCarDeviceDao.update(updated)
        } else {
            val origName = if (device.originalName.isNotBlank()) device.originalName else device.name
            bluetoothCarDeviceDao.insertOrUpdate(
                device.copy(
                    originalName = origName,
                    isMonitoredCar = if (setAsPrimary) true else device.isMonitoredCar
                )
            )
        }
    }

    suspend fun updateBluetoothDevice(device: BluetoothCarDevice) {
        bluetoothCarDeviceDao.update(device)
    }

    suspend fun renameBluetoothDevice(address: String, newName: String) {
        val existing = bluetoothCarDeviceDao.getDeviceByAddress(address)
        val trimmed = newName.trim()
        if (existing != null) {
            val origName = if (existing.originalName.isNotBlank()) existing.originalName else existing.name
            val updated = existing.copy(
                name = trimmed,
                originalName = origName,
                isCustomRenamed = true
            )
            bluetoothCarDeviceDao.update(updated)
        } else {
            bluetoothCarDeviceDao.updateDeviceName(address, trimmed)
        }
    }

    /**
     * Resolves a disconnected Bluetooth device against registered vehicles with high resilience.
     * Matches across:
     * 1. Exact MAC address
     * 2. Normalized MAC address (stripped of separators)
     * 3. Custom renamed vehicle name
     * 4. Original hardware Bluetooth name
     * 5. Fallback to sole active monitored car when a disconnect arrives from a car audio device or simulation
     */
    suspend fun findMatchingDevice(rawAddress: String?, rawName: String?): BluetoothCarDevice? {
        val allDevices = bluetoothCarDeviceDao.getAllDevicesDirect()
        if (allDevices.isEmpty()) return null

        val cleanAddress = rawAddress?.trim()?.uppercase()
        val strippedAddress = cleanAddress?.replace(":", "")?.replace("-", "")
        val cleanName = rawName?.trim()

        // 1. Direct or normalized MAC address match
        if (!cleanAddress.isNullOrBlank()) {
            val matchByAddress = allDevices.firstOrNull { dev ->
                dev.address.equals(cleanAddress, ignoreCase = true) ||
                        dev.address.replace(":", "").replace("-", "").equals(strippedAddress, ignoreCase = true)
            }
            if (matchByAddress != null) return matchByAddress
        }

        // 2. Exact match on custom renamed name
        if (!cleanName.isNullOrBlank()) {
            val matchByName = allDevices.firstOrNull { dev ->
                dev.name.equals(cleanName, ignoreCase = true)
            }
            if (matchByName != null) return matchByName

            // 3. Exact match on original hardware Bluetooth name
            val matchByOriginalName = allDevices.firstOrNull { dev ->
                dev.originalName.isNotBlank() && dev.originalName.equals(cleanName, ignoreCase = true)
            }
            if (matchByOriginalName != null) return matchByOriginalName

            // 4. Fuzzy containment match on name or originalName
            val matchByFuzzy = allDevices.firstOrNull { dev ->
                (dev.name.isNotBlank() && (dev.name.contains(cleanName, ignoreCase = true) || cleanName.contains(dev.name, ignoreCase = true))) ||
                        (dev.originalName.isNotBlank() && (dev.originalName.contains(cleanName, ignoreCase = true) || cleanName.contains(dev.originalName, ignoreCase = true)))
            }
            if (matchByFuzzy != null) return matchByFuzzy
        }

        return null
    }

    /**
     * Resolves a disconnected Bluetooth device against explicitly monitored vehicles in the Car Bluetooth menu.
     * Returns the matching BluetoothCarDevice only if it is in the user's enabled device list.
     */
    suspend fun findMatchingMonitoredDevice(rawAddress: String?, rawName: String?): BluetoothCarDevice? {
        val monitored = bluetoothCarDeviceDao.getMonitoredDevicesDirect()
        if (monitored.isEmpty()) return null

        val cleanAddress = rawAddress?.trim()?.uppercase()
        val strippedAddress = cleanAddress?.replace(":", "")?.replace("-", "")
        val cleanName = rawName?.trim()

        // 1. Direct or normalized MAC address match among monitored devices
        if (!cleanAddress.isNullOrBlank() && cleanAddress != "00:00:00:00:00:00") {
            val matchByAddress = monitored.firstOrNull { dev ->
                dev.address.equals(cleanAddress, ignoreCase = true) ||
                        dev.address.replace(":", "").replace("-", "").equals(strippedAddress, ignoreCase = true)
            }
            if (matchByAddress != null) return matchByAddress
        }

        // 2. Exact match on custom renamed name among monitored devices
        if (!cleanName.isNullOrBlank()) {
            val matchByName = monitored.firstOrNull { dev ->
                dev.name.equals(cleanName, ignoreCase = true)
            }
            if (matchByName != null) return matchByName

            // 3. Exact match on original hardware Bluetooth name among monitored devices
            val matchByOriginalName = monitored.firstOrNull { dev ->
                dev.originalName.isNotBlank() && dev.originalName.equals(cleanName, ignoreCase = true)
            }
            if (matchByOriginalName != null) return matchByOriginalName

            // 4. Fuzzy containment match on name or originalName among monitored devices (min length 4 to avoid false positives)
            if (cleanName.length >= 4) {
                val matchByFuzzy = monitored.firstOrNull { dev ->
                    (dev.name.isNotBlank() && dev.name.length >= 4 && (dev.name.contains(cleanName, ignoreCase = true) || cleanName.contains(dev.name, ignoreCase = true))) ||
                            (dev.originalName.isNotBlank() && dev.originalName.length >= 4 && (dev.originalName.contains(cleanName, ignoreCase = true) || cleanName.contains(dev.originalName, ignoreCase = true)))
                }
                if (matchByFuzzy != null) return matchByFuzzy
            }
        }

        return null
    }

    suspend fun setDeviceMonitored(address: String, isMonitored: Boolean) {
        bluetoothCarDeviceDao.setDeviceMonitoredState(address, isMonitored)
    }

    suspend fun selectPrimaryCarDevice(address: String) {
        bluetoothCarDeviceDao.setDeviceMonitoredState(address, true)
    }

    suspend fun deleteBluetoothDevice(address: String) {
        bluetoothCarDeviceDao.deleteDevice(address)
    }

    suspend fun getSelectedCarDevice(): BluetoothCarDevice? {
        return bluetoothCarDeviceDao.getSelectedMonitoredDevice()
    }

    suspend fun isDeviceMonitored(address: String): Boolean {
        val dev = bluetoothCarDeviceDao.getDeviceByAddress(address)
        return dev?.isMonitoredCar == true
    }

    suspend fun seedInitialDataIfEmpty() {
        // Intentionally no-op: never run broad substring deletes on startup (previously wiped real BMW/Tesla/San Francisco/Market St spots).
    }
}
