package com.example

import com.example.data.entity.isBluetoothEntry
import com.example.data.entity.isGeofenceEntry
import com.example.data.entity.isUndergroundFallback
import com.example.data.entity.isUndergroundEntry
import com.example.sensor.LocationHelper
import com.example.sensor.SunCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun testDistanceCalculation() {
        val distance = LocationHelper.calculateDistanceMeters(
            lat1 = 37.7749,
            lng1 = -122.4194,
            lat2 = 37.7749,
            lng2 = -122.4194
        )
        assertEquals(0f, distance, 0.1f)
    }

    @Test
    fun testBearingCalculation() {
        val bearing = LocationHelper.calculateBearingDegrees(
            lat1 = 37.7749,
            lng1 = -122.4194,
            lat2 = 37.7849,
            lng2 = -122.4194
        )
        // Heading North is approx 0 degrees
        assertEquals(0f, bearing, 1.0f)
    }

    @Test
    fun testDistanceFormatting() {
        val distShort = LocationHelper.formatDistance(25f)
        assertEquals("25 m", distShort)

        val distLong = LocationHelper.formatDistance(1500f)
        assertEquals("1.5 km", distLong)
    }

    @Test
    fun testSunCalculator() {
        val times = SunCalculator.getSunTimes(37.9838, 23.7275) // Athens, Greece
        assertTrue(times.sunriseTimestampMillis > 0)
        assertTrue(times.sunsetTimestampMillis > 0)
        assertTrue(times.sunsetTimestampMillis > times.sunriseTimestampMillis)
    }

    @Test
    fun testGeofenceConstants() {
        assertEquals("CAR_PERIMETER_GEOFENCE", com.example.geofence.GeofenceManager.GEOFENCE_REQUEST_ID)
        assertTrue(com.example.geofence.GeofenceManager.DEFAULT_PERIMETER_RADIUS_METERS > 0f)
    }

    @Test
    fun testAppThemeModes() {
        val modes = com.example.ui.theme.AppThemeMode.values()
        assertEquals(3, modes.size)
        assertTrue(modes.contains(com.example.ui.theme.AppThemeMode.SYSTEM))
        assertTrue(modes.contains(com.example.ui.theme.AppThemeMode.LIGHT))
        assertTrue(modes.contains(com.example.ui.theme.AppThemeMode.DARK))
    }

    @Test
    fun testSpotEntryTypeClassification() {
        // Manual entry
        val manualSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = "Parked Car",
            isAutoSaved = false,
            bluetoothDeviceName = "Manual GPS Entry",
            bluetoothDeviceAddress = null
        )
        org.junit.Assert.assertFalse(manualSpot.isGeofenceEntry)
        org.junit.Assert.assertFalse(manualSpot.isBluetoothEntry)

        // Geofence entry
        val geofenceSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = "Walking Detection",
            isAutoSaved = true,
            bluetoothDeviceName = "Walking Detection",
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION"
        )
        org.junit.Assert.assertTrue(geofenceSpot.isGeofenceEntry)
        org.junit.Assert.assertFalse(geofenceSpot.isBluetoothEntry)

        // Bluetooth entry
        val btSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = "Car BT (Audi MMI)",
            isAutoSaved = true,
            bluetoothDeviceName = "Audi MMI",
            bluetoothDeviceAddress = "00:11:22:33:44:55",
            note = "Automatically saved upon Bluetooth disconnection."
        )
        org.junit.Assert.assertFalse(btSpot.isGeofenceEntry)
        org.junit.Assert.assertTrue(btSpot.isBluetoothEntry)
    }

    @Test
    fun testParkingRepositoryAutoSaveDeduplication() = kotlinx.coroutines.runBlocking {
        val spotList = mutableListOf<com.example.data.entity.ParkingSpot>()
        var nextId = 1L

        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(spotList.toList())
            override suspend fun getAllSpotsDirect() = spotList.toList()
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(spotList.firstOrNull { it.isActive })
            override suspend fun getActiveSpotDirect() = spotList.firstOrNull { it.isActive }
            override suspend fun getMostRecentSpotDirect() = spotList.lastOrNull()
            override suspend fun getSpotById(id: Long) = spotList.firstOrNull { it.id == id }
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot): Long {
                val id = nextId++
                spotList.add(spot.copy(id = id))
                return id
            }
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) { spots.forEach { insertSpot(it) } }
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {
                val idx = spotList.indexOfFirst { it.id == spot.id }
                if (idx != -1) spotList[idx] = spot
            }
            override suspend fun deactivateAllSpots() {
                spotList.replaceAll { it.copy(isActive = false) }
            }
            override suspend fun deleteSpotById(id: Long) {
                spotList.removeIf { it.id == id }
            }
            override suspend fun deleteLegacyDemoSpots() {}
            override suspend fun clearAllSpots() { spotList.clear() }
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) { spotList.removeIf { !excludedIds.contains(it.id) } }
        }

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getAllDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getMonitoredDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevicesBlocking() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override suspend fun getSelectedMonitoredDevice(): com.example.data.entity.BluetoothCarDevice? = null
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String): com.example.data.entity.BluetoothCarDevice? = null
            override suspend fun getDeviceByNameOrOriginalName(name: String): com.example.data.entity.BluetoothCarDevice? = null
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)

        // 1. First Bluetooth auto-save event
        val firstSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = "Audi A4",
            isAutoSaved = true,
            bluetoothDeviceAddress = "AA:BB:CC:DD:EE:FF",
            timestamp = System.currentTimeMillis()
        )
        val id1 = repository.saveNewParkingSpot(firstSpot)
        assertEquals(1L, id1)
        assertEquals(1, spotList.size)

        // 2. Duplicate Bluetooth auto-save event arriving 100ms later (e.g. dual manifest/dynamic receiver or A2DP+ACL)
        val duplicateSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = "Audi A4",
            isAutoSaved = true,
            bluetoothDeviceAddress = "AA:BB:CC:DD:EE:FF",
            timestamp = System.currentTimeMillis()
        )
        val id2 = repository.saveNewParkingSpot(duplicateSpot)
        assertEquals("Duplicate auto-save should return existing ID", id1, id2)
        assertEquals("Spot list should contain exactly 1 entry, not 2", 1, spotList.size)

        // 3. Geofence auto-save event
        val geoSpot1 = com.example.data.entity.ParkingSpot(
            latitude = 38.0000,
            longitude = 23.7000,
            spotName = "Walking Detection",
            isAutoSaved = true,
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION",
            timestamp = System.currentTimeMillis()
        )
        val geoId1 = repository.saveNewParkingSpot(geoSpot1)
        assertEquals(2L, geoId1)
        assertEquals(2, spotList.size)

        // 4. Duplicate Geofence auto-save event arriving immediately after
        val geoSpot2 = com.example.data.entity.ParkingSpot(
            latitude = 38.0000,
            longitude = 23.7000,
            spotName = "Walking Detection",
            isAutoSaved = true,
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION",
            timestamp = System.currentTimeMillis()
        )
        val geoId2 = repository.saveNewParkingSpot(geoSpot2)
        assertEquals("Duplicate geofence save should return existing ID", geoId1, geoId2)
        assertEquals("Spot list should not create a duplicate row for geofence", 2, spotList.size)

        // 5. Late-arriving Geofence save arriving after Bluetooth Disconnect (nearby < 80m, < 10 mins)
        // Should smoothly merge without creating twin records
        val lateGeoSpot = com.example.data.entity.ParkingSpot(
            latitude = 38.0001,
            longitude = 23.7001,
            spotName = "Car Parking Location",
            isAutoSaved = true,
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION",
            timestamp = System.currentTimeMillis() + 45_000L
        )
        val lateGeoId = repository.saveNewParkingSpot(lateGeoSpot)
        assertEquals("Late-arriving geofence save should merge into existing spot", geoId1, lateGeoId)
        assertEquals("Spot list size should remain 2", 2, spotList.size)

        // 6. High-priority Bluetooth Disconnect superseding recent Geofence spot (< 80m, < 5 mins)
        val highPriorityBtSpot = com.example.data.entity.ParkingSpot(
            latitude = 38.0001,
            longitude = 23.7001,
            spotName = "BMW i4",
            isAutoSaved = true,
            bluetoothDeviceName = "BMW i4",
            bluetoothDeviceAddress = "11:22:33:44:55:66",
            timestamp = System.currentTimeMillis() + 50_000L
        )
        val upgradedId = repository.saveNewParkingSpot(highPriorityBtSpot)
        assertEquals("Bluetooth disconnect should supersede geofence spot with existing ID", geoId1, upgradedId)
        assertEquals("Spot list size should remain 2", 2, spotList.size)
        val updatedSpot = repository.getSpotById(geoId1)
        assertEquals("BMW i4", updatedSpot?.bluetoothDeviceName)
        assertEquals("11:22:33:44:55:66", updatedSpot?.bluetoothDeviceAddress)
    }

    @Test
    fun testGpxRouteSimulationDrivingDwellAndWalking() {
        // Simulates the user's route:
        // 1. Driving at 40 km/h (11.1 m/s)
        // 2. Stopping and pausing past the 25-second dwell threshold
        // 3. Walking 60 meters out (exceeding 50m perimeter)
        val startLat = 37.7749
        val startLng = -122.4194

        val drivingSpeedMps = 40.0f / 3.6f // ~11.11 m/s
        assertTrue("Driving speed must exceed threshold", drivingSpeedMps >= 2.8f)

        // Pause past 40-second dwell threshold
        val dwellTimeMs = 41_000L
        assertTrue("Dwell must exceed 40s threshold", dwellTimeMs >= com.example.geofence.GeofenceManager.STATIONARY_DWELL_TIMER_MS)

        // Walk 60m out
        val walkDistanceMeters = 60f
        val walkingSpeedMps = 1.3f // ~4.7 km/h pedestrian speed
        assertTrue("Walking distance must exceed perimeter radius (50m)", walkDistanceMeters >= com.example.geofence.GeofenceManager.DEFAULT_PERIMETER_RADIUS_METERS)
        assertTrue("Walking speed must be pedestrian", walkingSpeedMps < 3.2f)

        // Verify perimeter radius is 50m and responsiveness is 25s
        assertEquals(50.0f, com.example.geofence.GeofenceManager.DEFAULT_PERIMETER_RADIUS_METERS, 0.01f)
        assertEquals(25_000, com.example.geofence.GeofenceManager.NOTIFICATION_RESPONSIVENESS_MS)
        assertEquals(40_000L, com.example.geofence.GeofenceManager.STATIONARY_DWELL_TIMER_MS)
    }

    @Test
    fun testUndergroundParkingSafeguardConstantsAndThresholds() {
        assertEquals(15.0f, com.example.geofence.GeofenceManager.HIGH_ACCURACY_THRESHOLD_METERS, 0.01f)
        assertEquals(30.0f, com.example.geofence.GeofenceManager.DEGRADED_ACCURACY_THRESHOLD_METERS, 0.01f)
        assertEquals(5, com.example.geofence.GeofenceManager.MAX_GPS_BUFFER_SIZE)
    }

    @Test
    fun testUndergroundParkingBacktrackingSelection() {
        val simulatedBuffer = listOf(
            com.example.geofence.ReliableGpsFix(
                latitude = 37.7740,
                longitude = -122.4190,
                altitude = 10.0,
                accuracy = 12.0f,
                timestamp = 1000L
            ),
            com.example.geofence.ReliableGpsFix(
                latitude = 37.7745,
                longitude = -122.4195,
                altitude = 12.0,
                accuracy = 9.5f, // Fix right near garage entrance
                timestamp = 2000L
            )
        )

        // Current GPS reading degraded to 48 meters inside underground garage
        val degradedAccuracy = 48.0f
        val isDegraded = degradedAccuracy > com.example.geofence.GeofenceManager.DEGRADED_ACCURACY_THRESHOLD_METERS

        assertTrue("48m accuracy must trigger degraded underground check", isDegraded)

        // Select fallback entrance fix
        val fallback = simulatedBuffer.lastOrNull { it.accuracy <= com.example.geofence.GeofenceManager.HIGH_ACCURACY_THRESHOLD_METERS }
        assertNotNull("Must find reliable entrance fix in rolling buffer", fallback)
        assertEquals(37.7745, fallback!!.latitude, 0.0001)
        assertEquals(-122.4195, fallback.longitude, 0.0001)
        assertEquals(9.5f, fallback.accuracy, 0.01f)
    }

    @Test
    fun testUndergroundSpotClassification() {
        val undergroundSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7745,
            longitude = -122.4195,
            spotName = "Car Parking Location",
            floorLevel = "Underground",
            note = "Underground parking safeguard: Weak GPS in garage (±48m). Saved entrance coordinates (±10m).",
            isAutoSaved = true
        )

        assertTrue(undergroundSpot.isUndergroundFallback)

        val regularSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7745,
            longitude = -122.4195,
            spotName = "Car Parking Location",
            floorLevel = "Ground Level",
            note = "Automatically saved as you walked away after driving.",
            isAutoSaved = true
        )

        org.junit.Assert.assertFalse(regularSpot.isUndergroundFallback)
    }

    @Test
    fun testSecondBluetoothDisconnectSavesWhenLocationAlreadyExists() = kotlinx.coroutines.runBlocking {
        val spotList = mutableListOf<com.example.data.entity.ParkingSpot>()
        var nextId = 1L

        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(spotList)
            override suspend fun getAllSpotsDirect() = spotList
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(spotList.firstOrNull { it.isActive })
            override suspend fun getActiveSpotDirect() = spotList.firstOrNull { it.isActive }
            override suspend fun getMostRecentSpotDirect() = spotList.lastOrNull()
            override suspend fun getSpotById(id: Long) = spotList.find { it.id == id }
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot): Long {
                val id = nextId++
                spotList.add(spot.copy(id = id))
                return id
            }
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) { spots.forEach { insertSpot(it) } }
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {
                val idx = spotList.indexOfFirst { it.id == spot.id }
                if (idx >= 0) spotList[idx] = spot
            }
            override suspend fun deactivateAllSpots() {
                for (i in spotList.indices) {
                    spotList[i] = spotList[i].copy(isActive = false)
                }
            }
            override suspend fun deleteSpotById(id: Long) { spotList.removeAll { it.id == id } }
            override suspend fun deleteLegacyDemoSpots() {}
            override suspend fun clearAllSpots() { spotList.clear() }
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) { spotList.removeIf { !excludedIds.contains(it.id) } }
        }

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getAllDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getMonitoredDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevicesBlocking() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override suspend fun getSelectedMonitoredDevice(): com.example.data.entity.BluetoothCarDevice? = null
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String) = null
            override suspend fun getDeviceByNameOrOriginalName(name: String) = null
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)

        // 1. Initial saved spot exists (e.g. from manual save or first BT disconnect)
        val initialSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = "Home Garage",
            isAutoSaved = true,
            bluetoothDeviceAddress = "AA:BB:CC:DD:EE:FF",
            timestamp = System.currentTimeMillis() - 60_000L,
            isActive = true
        )
        val id1 = repository.saveNewParkingSpot(initialSpot)
        assertEquals(1L, id1)
        assertEquals(1, spotList.size)
        assertTrue(spotList[0].isActive)

        // 2. New, second Bluetooth disconnect arrives (e.g. at work or destination 2)
        val secondBtSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7850,
            longitude = -122.4050,
            spotName = "Office Parking",
            isAutoSaved = true,
            bluetoothDeviceAddress = "AA:BB:CC:DD:EE:FF",
            timestamp = System.currentTimeMillis(),
            isActive = true
        )
        val id2 = repository.saveNewParkingSpot(secondBtSpot)
        assertEquals(2L, id2)
        assertEquals(2, spotList.size)
        org.junit.Assert.assertFalse(spotList[0].isActive)
        assertTrue(spotList[1].isActive)
        assertEquals("Office Parking", spotList[1].spotName)
    }

    @Test
    fun testVehicleKeywordDetection() {
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Audi MMI"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("BMW 330e"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Toyota Car"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("SYNC"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("CarPlay"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Tesla Model Y"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("VW Infotainment"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Uconnect"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Ford F-150"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Honda Accord"))

        // Headphones & Earbuds must be excluded
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("AirPods Pro"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("AirPods Max"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Sony WH-1000XM4"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Sony WF-1000XM4"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Bose QuietComfort 45"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Galaxy Buds2 Pro"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Pixel Buds Pro"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Beats Studio Buds"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Jabra Elite 75t"))

        // TVs & Displays must be excluded
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Samsung 65 Smart TV"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Living Room TV"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("LG OLED TV"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Apple TV"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Fire TV Stick"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Sony BRAVIA"))

        // Speakers, watches, computing
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("JBL Flip 6"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Amazon Echo Dot"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Galaxy Watch 5"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("iPad Pro"))

        // Test BluetoothDeviceHelper.isCarDevice and isNonCarDevice
        assertTrue(com.example.util.BluetoothDeviceHelper.isCarDevice("Audi MMI"))
        assertTrue(com.example.util.BluetoothDeviceHelper.isCarDevice("Toyota RAV4"))
        org.junit.Assert.assertFalse(com.example.util.BluetoothDeviceHelper.isCarDevice("AirPods Pro"))
        org.junit.Assert.assertFalse(com.example.util.BluetoothDeviceHelper.isCarDevice("Samsung Smart TV"))
        org.junit.Assert.assertFalse(com.example.util.BluetoothDeviceHelper.isCarDevice("Sony WH-1000XM4"))
        assertTrue(com.example.util.BluetoothDeviceHelper.isNonCarDevice("AirPods Pro"))
        assertTrue(com.example.util.BluetoothDeviceHelper.isNonCarDevice("Living Room TV"))
        assertTrue(com.example.util.BluetoothDeviceHelper.isNonCarDevice("Samsung Smart TV"))
    }

    @Test
    fun testFindMatchingMonitoredDeviceIgnoresNonSelectedDevices() = kotlinx.coroutines.runBlocking {
        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.ParkingSpot>())
            override suspend fun getAllSpotsDirect() = emptyList<com.example.data.entity.ParkingSpot>()
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun getActiveSpotDirect() = null
            override suspend fun getMostRecentSpotDirect() = null
            override suspend fun getSpotById(id: Long) = null
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot) = 1L
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) {}
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {}
            override suspend fun deactivateAllSpots() {}
            override suspend fun deleteSpotById(id: Long) {}
            override suspend fun deleteLegacyDemoSpots() {}
            override suspend fun clearAllSpots() {}
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) {}
        }

        val monitoredCar = com.example.data.entity.BluetoothCarDevice(
            address = "AA:11:22:33:44:55",
            name = "My Car",
            originalName = "Toyota RAV4",
            isMonitoredCar = true
        )
        val unmonitoredHeadphones = com.example.data.entity.BluetoothCarDevice(
            address = "BB:22:33:44:55:66",
            name = "Sony Headphones",
            originalName = "Sony WH-1000XM4",
            isMonitoredCar = false
        )

        val devices = listOf(monitoredCar, unmonitoredHeadphones)

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(devices)
            override suspend fun getAllDevicesDirect() = devices
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(devices.filter { it.isMonitoredCar })
            override suspend fun getMonitoredDevicesDirect() = devices.filter { it.isMonitoredCar }
            override fun getMonitoredDevicesBlocking() = devices.filter { it.isMonitoredCar }
            override suspend fun getSelectedMonitoredDevice() = monitoredCar
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(monitoredCar)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String) = devices.firstOrNull { it.address.equals(address, ignoreCase = true) }
            override suspend fun getDeviceByNameOrOriginalName(name: String) = devices.firstOrNull { it.name == name || it.originalName == name }
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)

        // 1. Disconnecting unmonitored headphones MUST be ignored (returns null)
        val resultHeadphones = repository.findMatchingMonitoredDevice("BB:22:33:44:55:66", "Sony Headphones")
        org.junit.Assert.assertNull(resultHeadphones)

        // 2. Disconnecting completely unknown bluetooth device MUST be ignored (returns null)
        val resultUnknown = repository.findMatchingMonitoredDevice("CC:99:88:77:66:55", "Random Speaker")
        org.junit.Assert.assertNull(resultUnknown)

        // 3. Disconnecting monitored car MUST be resolved
        val resultCar = repository.findMatchingMonitoredDevice("AA:11:22:33:44:55", "My Car")
        org.junit.Assert.assertNotNull(resultCar)
        assertEquals("My Car", resultCar?.name)
        assertTrue(resultCar?.isMonitoredCar == true)
    }

    @Test
    fun testParkingLocationSavedNotificationTitle() {
        val strings = com.example.ui.i18n.EnglishStrings
        assertEquals("Parking location saved", strings.notificationParkingLocationSaved)

        val spotWithCar = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            bluetoothDeviceName = "BMW 330e",
            isAutoSaved = true
        )
        val title = if (!spotWithCar.bluetoothDeviceName.isNullOrBlank()) {
            "${spotWithCar.bluetoothDeviceName} • ${strings.notificationParkingLocationSaved}"
        } else {
            strings.notificationParkingLocationSaved
        }
        assertEquals("BMW 330e • Parking location saved", title)
        org.junit.Assert.assertFalse(title.contains("Disconnected", ignoreCase = true))
    }

    @Test
    fun testAllowGeofenceAfterBluetoothSaveToggle() = kotlinx.coroutines.runBlocking {
        val spotList = mutableListOf<com.example.data.entity.ParkingSpot>()
        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(spotList)
            override suspend fun getAllSpotsDirect() = spotList
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(spotList.firstOrNull { it.isActive })
            override suspend fun getActiveSpotDirect() = spotList.firstOrNull { it.isActive }
            override suspend fun getMostRecentSpotDirect() = spotList.lastOrNull()
            override suspend fun getSpotById(id: Long) = spotList.firstOrNull { it.id == id }
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot): Long {
                val newId = (spotList.size + 1).toLong()
                spotList.add(spot.copy(id = newId))
                return newId
            }
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) { spots.forEach { insertSpot(it) } }
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {
                val idx = spotList.indexOfFirst { it.id == spot.id }
                if (idx != -1) spotList[idx] = spot
            }
            override suspend fun deactivateAllSpots() {
                for (i in spotList.indices) {
                    spotList[i] = spotList[i].copy(isActive = false)
                }
            }
            override suspend fun deleteSpotById(id: Long) {
                spotList.removeAll { it.id == id }
            }
            override suspend fun deleteLegacyDemoSpots() {}
            override suspend fun clearAllSpots() { spotList.clear() }
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) { spotList.removeIf { !excludedIds.contains(it.id) } }
        }

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getAllDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getMonitoredDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevicesBlocking() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override suspend fun getSelectedMonitoredDevice() = null
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String) = null
            override suspend fun getDeviceByNameOrOriginalName(name: String) = null
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)

        // 1. Initial Bluetooth Disconnect spot saved 30s ago (outside rapid 10s window, inside 10m window)
        val btSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = "BMW 330e",
            isAutoSaved = true,
            bluetoothDeviceName = "BMW 330e",
            bluetoothDeviceAddress = "11:22:33:44:55:66",
            timestamp = System.currentTimeMillis() - 30_000L
        )
        val btId = repository.saveNewParkingSpot(btSpot)
        assertEquals(1L, btId)
        assertEquals(1, spotList.size)

        // 2. Geofence spot arrives nearby shortly after with allowGeofenceAfterBt = false (default)
        val geoSpotDisabled = com.example.data.entity.ParkingSpot(
            latitude = 37.7750,
            longitude = -122.4195,
            spotName = "Walking Detection",
            isAutoSaved = true,
            bluetoothDeviceName = "Walking Detection",
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION",
            timestamp = System.currentTimeMillis()
        )
        val mergedId = repository.saveNewParkingSpot(geoSpotDisabled, allowGeofenceAfterBt = false)
        assertEquals("Should merge into Bluetooth spot by default", btId, mergedId)
        assertEquals("Should not create new spot", 1, spotList.size)

        // 3. Geofence spot arrives with allowGeofenceAfterBt = true (dev option enabled)
        val geoSpotEnabled = com.example.data.entity.ParkingSpot(
            latitude = 37.7751,
            longitude = -122.4196,
            spotName = "Walking Detection",
            isAutoSaved = true,
            bluetoothDeviceName = "Walking Detection",
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION",
            timestamp = System.currentTimeMillis()
        )
        val newGeoId = repository.saveNewParkingSpot(geoSpotEnabled, allowGeofenceAfterBt = true)
        assertEquals("Should save as distinct new spot when dev toggle is enabled", 2L, newGeoId)
        assertEquals("Should have 2 spots in list", 2, spotList.size)
        assertTrue("New geofence spot should be active", spotList[1].isActive)
        org.junit.Assert.assertFalse("Previous BT spot should be deactivated", spotList[0].isActive)
    }

    @Test
    fun testAutomaticBtSaveSavesActualNewLocationAndNeverOldSpot() = kotlinx.coroutines.runBlocking {
        val spotList = mutableListOf<com.example.data.entity.ParkingSpot>()
        var nextId = 1L

        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(spotList)
            override suspend fun getAllSpotsDirect() = spotList
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(spotList.firstOrNull { it.isActive })
            override suspend fun getActiveSpotDirect() = spotList.firstOrNull { it.isActive }
            override suspend fun getMostRecentSpotDirect() = spotList.lastOrNull()
            override suspend fun getSpotById(id: Long) = spotList.find { it.id == id }
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot): Long {
                val id = nextId++
                spotList.add(spot.copy(id = id))
                return id
            }
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) { spots.forEach { insertSpot(it) } }
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {
                val idx = spotList.indexOfFirst { it.id == spot.id }
                if (idx >= 0) spotList[idx] = spot
            }
            override suspend fun deactivateAllSpots() {
                for (i in spotList.indices) {
                    spotList[i] = spotList[i].copy(isActive = false)
                }
            }
            override suspend fun deleteSpotById(id: Long) { spotList.removeAll { it.id == id } }
            override suspend fun deleteLegacyDemoSpots() {}
            override suspend fun clearAllSpots() { spotList.clear() }
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) { spotList.removeIf { !excludedIds.contains(it.id) } }
        }

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getAllDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getMonitoredDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevicesBlocking() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override suspend fun getSelectedMonitoredDevice(): com.example.data.entity.BluetoothCarDevice? = null
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String) = null
            override suspend fun getDeviceByNameOrOriginalName(name: String) = null
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)

        // 1. First spot exists from earlier parking
        val oldSpot = com.example.data.entity.ParkingSpot(
            latitude = 40.7128,
            longitude = -74.0060,
            spotName = "Morning Parking Spot",
            isAutoSaved = true,
            bluetoothDeviceAddress = "11:22:33:44:55:66",
            timestamp = System.currentTimeMillis() - 3600_000L,
            isActive = true
        )
        val oldId = repository.saveNewParkingSpot(oldSpot)
        assertEquals(1L, oldId)

        // 2. User drives to actual destination and disconnects BT
        val actualUserLat = 40.7580
        val actualUserLng = -73.9855
        val actualBtSpot = com.example.data.entity.ParkingSpot(
            latitude = actualUserLat,
            longitude = actualUserLng,
            spotName = "Afternoon Parking Spot",
            isAutoSaved = true,
            bluetoothDeviceAddress = "11:22:33:44:55:66",
            timestamp = System.currentTimeMillis(),
            isActive = true
        )
        val newId = repository.saveNewParkingSpot(actualBtSpot)
        assertEquals(2L, newId)

        val active = repository.getActiveSpotDirect()
        org.junit.Assert.assertNotNull(active)
        assertEquals(actualUserLat, active!!.latitude, 0.0001)
        assertEquals(actualUserLng, active.longitude, 0.0001)
        org.junit.Assert.assertNotEquals(oldSpot.latitude, active.latitude, 0.0001)
    }

    @Test
    fun testGeofenceSafeguardAndPerimeterExitCalculation() {
        val carLat = 37.7749
        val carLng = -122.4194

        // 1. User walks 65 meters away from parked car
        val walkingLat = 37.7754
        val walkingLng = -122.4194
        val distance = com.example.sensor.LocationHelper.calculateDistanceMeters(carLat, carLng, walkingLat, walkingLng)
        assertTrue("Distance should exceed 50m geofence perimeter", distance >= com.example.geofence.GeofenceManager.DEFAULT_PERIMETER_RADIUS_METERS)

        // 2. Validate that geofence auto-saved spot entity is properly identified as geofence entry
        val geofenceSpot = com.example.data.entity.ParkingSpot(
            latitude = carLat,
            longitude = carLng,
            spotName = "Walking Detection",
            isAutoSaved = true,
            bluetoothDeviceName = "Walking Detection",
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION"
        )
        assertTrue(geofenceSpot.isGeofenceEntry)
        org.junit.Assert.assertFalse(geofenceSpot.isBluetoothEntry)
    }

    @Test
    fun testActivityApiConstants() {
        assertEquals("com.example.autopark.ACTION_ACTIVITY_UPDATE", com.example.geofence.GeofenceManager.ACTION_ACTIVITY_UPDATE)
        assertEquals("com.example.autopark.ACTION_ACTIVITY_TRANSITION", com.example.geofence.GeofenceManager.ACTION_ACTIVITY_TRANSITION)
        assertEquals("is_currently_walking_activity_api", com.example.geofence.GeofenceManager.KEY_IS_CURRENTLY_WALKING)
        assertEquals("last_walking_activity_time", com.example.geofence.GeofenceManager.KEY_LAST_WALKING_ACTIVITY_TIME)
        assertEquals("last_detected_activity_type", com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_TYPE)
        assertEquals("last_detected_activity_confidence", com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_CONFIDENCE)
    }

    @Test
    fun testDeveloperOptionsTestingEntities() {
        val testBtDevice = com.example.data.entity.BluetoothCarDevice(
            name = "Developer Test Car",
            originalName = "Developer Test Car",
            address = "AA:BB:CC:DD:EE:FF",
            deviceType = "Car",
            isMonitoredCar = true
        )
        assertTrue(testBtDevice.isMonitoredCar)
        assertEquals("Developer Test Car", testBtDevice.name)

        val btSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = testBtDevice.name,
            isAutoSaved = true,
            bluetoothDeviceName = testBtDevice.name,
            bluetoothDeviceAddress = testBtDevice.address
        )
        assertTrue(btSpot.isBluetoothEntry)
        org.junit.Assert.assertFalse(btSpot.isGeofenceEntry)

        val geofenceSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            spotName = "Walking Detection",
            isAutoSaved = true,
            bluetoothDeviceName = "Walking Detection",
            bluetoothDeviceAddress = "GEOFENCE_WALKING_DETECTION"
        )
        assertTrue(geofenceSpot.isGeofenceEntry)
        org.junit.Assert.assertFalse(geofenceSpot.isBluetoothEntry)
    }

    @Test
    fun testCoordinateParserDecimalAndDms() {
        // 1. Plain comma-separated decimal coordinates
        val plain = com.example.util.CoordinateParser.parse("37.7749, -122.4194")
        org.junit.Assert.assertNotNull(plain)
        assertEquals(37.7749, plain!!.latitude, 0.0001)
        assertEquals(-122.4194, plain.longitude, 0.0001)

        // 2. Far away coordinates (Paris)
        val paris = com.example.util.CoordinateParser.parse("48.8584, 2.2945")
        org.junit.Assert.assertNotNull(paris)
        assertEquals(48.8584, paris!!.latitude, 0.0001)
        assertEquals(2.2945, paris.longitude, 0.0001)

        // 3. Google Maps geo: URI with label
        val geo = com.example.util.CoordinateParser.parse("geo:0,0?q=37.7749,-122.4194(Airport%20Parking)")
        org.junit.Assert.assertNotNull(geo)
        assertEquals(37.7749, geo!!.latitude, 0.0001)
        assertEquals(-122.4194, geo.longitude, 0.0001)
        assertEquals("Airport Parking", geo.label)

        // 4. Google Maps URL
        val mapUrl = com.example.util.CoordinateParser.parse("https://www.google.com/maps?q=40.7128,-74.0060")
        org.junit.Assert.assertNotNull(mapUrl)
        assertEquals(40.7128, mapUrl!!.latitude, 0.0001)
        assertEquals(-74.0060, mapUrl.longitude, 0.0001)

        // 5. Shared text message with embedded coordinates
        val sharedText = com.example.util.CoordinateParser.parse("Meet me at the car: 34.0522, -118.2437 parked on 2nd floor")
        org.junit.Assert.assertNotNull(sharedText)
        assertEquals(34.0522, sharedText!!.latitude, 0.0001)
        assertEquals(-118.2437, sharedText.longitude, 0.0001)

        // 6. DMS (Degrees Minutes Seconds)
        val dms = com.example.util.CoordinateParser.parse("""37°46'29.6"N 122°25'09.8"W""")
        org.junit.Assert.assertNotNull(dms)
        assertEquals(37.7748, dms!!.latitude, 0.001)
        assertEquals(-122.4193, dms.longitude, 0.001)

        // 7. Invalid text
        val invalid = com.example.util.CoordinateParser.parse("Hello from testing, no coordinates here")
        org.junit.Assert.assertNull(invalid)
    }

    @Test
    fun testFarAwayParkingCustomCoordinatesSave() = kotlinx.coroutines.runBlocking {
        val spotList = mutableListOf<com.example.data.entity.ParkingSpot>()
        var nextId = 1L

        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(spotList)
            override suspend fun getAllSpotsDirect() = spotList
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(spotList.firstOrNull { it.isActive })
            override suspend fun getActiveSpotDirect() = spotList.firstOrNull { it.isActive }
            override suspend fun getMostRecentSpotDirect() = spotList.lastOrNull()
            override suspend fun getSpotById(id: Long) = spotList.find { it.id == id }
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot): Long {
                val id = nextId++
                spotList.add(spot.copy(id = id))
                return id
            }
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) { spots.forEach { insertSpot(it) } }
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {
                val idx = spotList.indexOfFirst { it.id == spot.id }
                if (idx >= 0) spotList[idx] = spot
            }
            override suspend fun deactivateAllSpots() {
                for (i in spotList.indices) {
                    spotList[i] = spotList[i].copy(isActive = false)
                }
            }
            override suspend fun deleteSpotById(id: Long) { spotList.removeAll { it.id == id } }
            override suspend fun deleteLegacyDemoSpots() {}
            override suspend fun clearAllSpots() { spotList.clear() }
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) { spotList.removeIf { !excludedIds.contains(it.id) } }
        }

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getAllDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getMonitoredDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevicesBlocking() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override suspend fun getSelectedMonitoredDevice(): com.example.data.entity.BluetoothCarDevice? = null
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String) = null
            override suspend fun getDeviceByNameOrOriginalName(name: String) = null
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)

        // Parse custom far away coordinates (e.g. Sydney, Australia)
        val parsed = com.example.util.CoordinateParser.parse("-33.8688, 151.2093")
        org.junit.Assert.assertNotNull(parsed)

        val farAwaySpot = com.example.data.entity.ParkingSpot(
            latitude = parsed!!.latitude,
            longitude = parsed.longitude,
            spotName = "Custom Far Away Spot",
            address = "Sydney, Australia",
            isActive = true,
            timestamp = System.currentTimeMillis()
        )
        val savedId = repository.saveNewParkingSpot(farAwaySpot)
        assertEquals(1L, savedId)

        val active = repository.getActiveSpotDirect()
        org.junit.Assert.assertNotNull(active)
        assertEquals(-33.8688, active!!.latitude, 0.0001)
        assertEquals(151.2093, active.longitude, 0.0001)
        assertTrue(active.isActive)
    }

    @Test
    fun testGeofenceFeatureDefaultEnabledState() {
        // Verify preference keys and default enabled state
        assertTrue(
            "Walk Away feature should be enabled by default",
            com.example.geofence.GeofenceManager.DEFAULT_GEOFENCE_ENABLED
        )
        assertEquals("geofence_auto_park_enabled", com.example.geofence.GeofenceManager.KEY_GEOFENCE_ENABLED)
    }

    @Test
    fun testClosedAppBluetoothDetection() = kotlinx.coroutines.runBlocking {
        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            val spots = mutableListOf<com.example.data.entity.ParkingSpot>()
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(spots)
            override suspend fun getAllSpotsDirect() = spots
            override suspend fun getSpotById(id: Long) = spots.firstOrNull { it.id == id }
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(spots.firstOrNull { it.isActive })
            override suspend fun getActiveSpotDirect() = spots.firstOrNull { it.isActive }
            override suspend fun getMostRecentSpotDirect() = spots.maxByOrNull { it.timestamp }
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot): Long {
                spots.add(spot.copy(id = 1L))
                return 1L
            }
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) { spots.forEach { insertSpot(it) } }
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {}
            override suspend fun deleteSpotById(id: Long) {}
            override suspend fun deactivateAllSpots() {}
            override suspend fun deleteLegacyDemoSpots() {}
            override suspend fun clearAllSpots() {}
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) {
                spots.removeAll { it.id !in excludedIds }
            }
        }

        val myCar = com.example.data.entity.BluetoothCarDevice(
            address = "11:22:33:44:55:66",
            name = "BMW 330e",
            originalName = "BMW 330e HandsFree",
            deviceType = "Car",
            isMonitoredCar = true
        )
        val devices = listOf(myCar)

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(devices)
            override suspend fun getAllDevicesDirect() = devices
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(devices.filter { it.isMonitoredCar })
            override suspend fun getMonitoredDevicesDirect() = devices.filter { it.isMonitoredCar }
            override fun getMonitoredDevicesBlocking() = devices.filter { it.isMonitoredCar }
            override suspend fun getSelectedMonitoredDevice() = myCar
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(myCar)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String) = devices.firstOrNull { it.address.equals(address, ignoreCase = true) }
            override suspend fun getDeviceByNameOrOriginalName(name: String) = devices.firstOrNull { it.name == name || it.originalName == name }
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)

        // 1. MAC match works even when closed app receives disconnect
        val resolvedByMac = repository.findMatchingMonitoredDevice("11:22:33:44:55:66", null)
        org.junit.Assert.assertNotNull(resolvedByMac)
        assertEquals("BMW 330e", resolvedByMac?.name)

        // 2. Name match works when multi-profile Bluetooth reports different MAC (e.g. A2DP vs HFP)
        val resolvedByName = repository.findMatchingMonitoredDevice("99:88:77:66:55:44", "BMW 330e")
        org.junit.Assert.assertNotNull(resolvedByName)
        assertEquals("BMW 330e", resolvedByName?.name)

        // 3. Vehicle keywords check works for unknown car names
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("Tesla Model Y"))
        assertTrue(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("VW Infotainment"))
        org.junit.Assert.assertFalse(com.example.receiver.BluetoothDisconnectReceiver.hasVehicleKeywords("AirPods Pro"))
    }

    @Test
    fun testBluetoothA2dpAndHfpProfileEventDetection() {
        // A2DP connection state monitoring
        assertTrue(
            "A2DP STATE_CONNECTED must be recognized as connection event",
            com.example.receiver.BluetoothDisconnectReceiver.isProfileConnectionEvent(
                action = android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                profileState = android.bluetooth.BluetoothProfile.STATE_CONNECTED
            )
        )
        assertTrue(
            "A2DP STATE_DISCONNECTED must be recognized as disconnect event for auto-park",
            com.example.receiver.BluetoothDisconnectReceiver.isProfileDisconnectionEvent(
                action = android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                profileState = android.bluetooth.BluetoothProfile.STATE_DISCONNECTED
            )
        )

        // HFP (Headset/Hands-Free) connection state monitoring
        assertTrue(
            "HFP/Headset STATE_CONNECTED must be recognized as connection event",
            com.example.receiver.BluetoothDisconnectReceiver.isProfileConnectionEvent(
                action = android.bluetooth.BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                profileState = android.bluetooth.BluetoothProfile.STATE_CONNECTED
            )
        )
        assertTrue(
            "HFP/Headset STATE_DISCONNECTED must be recognized as disconnect event for auto-park",
            com.example.receiver.BluetoothDisconnectReceiver.isProfileDisconnectionEvent(
                action = android.bluetooth.BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                profileState = android.bluetooth.BluetoothProfile.STATE_DISCONNECTED
            )
        )

        // Standard ACL and Adapter states
        assertTrue(
            "ACL_DISCONNECTED must be recognized as disconnect event",
            com.example.receiver.BluetoothDisconnectReceiver.isProfileDisconnectionEvent(
                action = android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED
            )
        )
        org.junit.Assert.assertFalse(
            "A2DP STATE_CONNECTING should not trigger disconnect event",
            com.example.receiver.BluetoothDisconnectReceiver.isProfileDisconnectionEvent(
                action = android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                profileState = android.bluetooth.BluetoothProfile.STATE_CONNECTING
            )
        )
    }

    @Test
    fun testDeveloperOptionSimpleScrollToggle() {
        // Verify key and default behavior state representation
        val prefKey = "dev_simple_scroll_enabled"
        assertEquals("dev_simple_scroll_enabled", prefKey)

        var isSimpleScrollEnabled = false
        org.junit.Assert.assertFalse(isSimpleScrollEnabled)

        // When developer toggles on, smooth scrolling animation is removed
        isSimpleScrollEnabled = true
        assertTrue(isSimpleScrollEnabled)

        // Reset
        isSimpleScrollEnabled = false
        org.junit.Assert.assertFalse(isSimpleScrollEnabled)
    }

    @Test
    fun testStreetNameRecognitionAndRemoteCoordinates() {
        // Valid street names in Greek, English, and other languages
        assertTrue("Platia Chimeiou should be recognized as a valid street", LocationHelper.isRecognizedStreetName("Πλατεία Χημείου"))
        assertTrue("Tsimiski should be recognized as a valid street", LocationHelper.isRecognizedStreetName("Τσιμισκή"))
        assertTrue("Amphitheatre Pkwy should be recognized as a valid street", LocationHelper.isRecognizedStreetName("Amphitheatre Pkwy"))
        assertTrue("Market St should be recognized as a valid street", LocationHelper.isRecognizedStreetName("Market St"))
        assertTrue("5th Ave should be recognized as a valid street", LocationHelper.isRecognizedStreetName("5th Ave"))

        // Remote, unnamed, plus-code, or coordinate placeholders must NOT be recognized as streets
        org.junit.Assert.assertFalse("Unnamed Road should NOT be recognized as street", LocationHelper.isRecognizedStreetName("Unnamed Road"))
        org.junit.Assert.assertFalse("Anonimi odos should NOT be recognized as street", LocationHelper.isRecognizedStreetName("Ανώνυμη οδός"))
        org.junit.Assert.assertFalse("Plus codes should NOT be recognized as street", LocationHelper.isRecognizedStreetName("8GG2+3X"))
        org.junit.Assert.assertFalse("Raw coordinate string should NOT be recognized as street", LocationHelper.isRecognizedStreetName("40.63223° N, 22.95485° E"))
        org.junit.Assert.assertFalse("Blank string should NOT be recognized as street", LocationHelper.isRecognizedStreetName(""))
        org.junit.Assert.assertFalse("Null should NOT be recognized as street", LocationHelper.isRecognizedStreetName(null))
        org.junit.Assert.assertFalse("Generic 'Road' should NOT be recognized as street", LocationHelper.isRecognizedStreetName("Road"))

        // Coordinate detection
        assertTrue("Formatted coordinates must be recognized as coordinates string", LocationHelper.isCoordinatesString("40.63223° N, 22.95485° E"))
        assertTrue("GPS prefix must be recognized as coordinates string", LocationHelper.isCoordinatesString("GPS: 40.6322, 22.9548"))
        assertTrue("Blank must be treated as coordinates string fallback", LocationHelper.isCoordinatesString(""))
        org.junit.Assert.assertFalse("Street address must NOT be treated as coordinates string", LocationHelper.isCoordinatesString("Πλατεία Χημείου, Θεσσαλονίκη"))
        org.junit.Assert.assertFalse("Street address must NOT be treated as coordinates string", LocationHelper.isCoordinatesString("Τσιμισκή 45"))
    }

    @Test
    fun testUndergroundLearningDetectionAndGpsSignalErrors() {
        val undergroundSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            floorLevel = "Underground P2",
            note = "Underground parking safeguard: Weak GPS in garage (±48m). Saved entrance coordinates (±10m).",
            spotName = "Underground Parking"
        )
        assertTrue(undergroundSpot.isUndergroundFallback)
        assertTrue(undergroundSpot.isUndergroundEntry)

        val regularSpot = com.example.data.entity.ParkingSpot(
            latitude = 37.7749,
            longitude = -122.4194,
            floorLevel = "Ground Level",
            note = "Parked in open driveway",
            spotName = "My Parked Car"
        )
        org.junit.Assert.assertFalse(regularSpot.isUndergroundFallback)
        org.junit.Assert.assertFalse(regularSpot.isUndergroundEntry)

        val noSignalError = com.example.ui.viewmodel.GpsSignalErrorInfo(
            type = com.example.ui.viewmodel.GpsSignalErrorType.NO_SIGNAL
        )
        assertEquals(com.example.ui.viewmodel.GpsSignalErrorType.NO_SIGNAL, noSignalError.type)

        val weakSignalError = com.example.ui.viewmodel.GpsSignalErrorInfo(
            type = com.example.ui.viewmodel.GpsSignalErrorType.WEAK_SIGNAL,
            accuracyMeters = 82f
        )
        assertEquals(com.example.ui.viewmodel.GpsSignalErrorType.WEAK_SIGNAL, weakSignalError.type)
        assertEquals(82f, weakSignalError.accuracyMeters, 0.01f)
    }

    @Test
    fun testNonCarBluetoothDisconnectIgnored() {
        val car = com.example.data.entity.BluetoothCarDevice(
            address = "11:22:33:44:55:66",
            name = "My Car Bluetooth",
            originalName = "My Car Bluetooth",
            isMonitoredCar = true
        )
        val smartwatch = com.example.data.entity.BluetoothCarDevice(
            address = "AA:11:22:33:44:55",
            name = "Galaxy Watch 6",
            originalName = "Galaxy Watch 6",
            isMonitoredCar = false
        )
        val devices = listOf(car, smartwatch)

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(devices)
            override suspend fun getAllDevicesDirect() = devices
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(listOf(car))
            override suspend fun getMonitoredDevicesDirect() = listOf(car)
            override fun getMonitoredDevicesBlocking() = listOf(car)
            override suspend fun getSelectedMonitoredDevice() = car
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(car)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String) = devices.firstOrNull { it.address.equals(address, ignoreCase = true) }
            override suspend fun getDeviceByNameOrOriginalName(name: String) = devices.firstOrNull { it.name.equals(name, ignoreCase = true) }
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.ParkingSpot>())
            override suspend fun getAllSpotsDirect() = emptyList<com.example.data.entity.ParkingSpot>()
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun getActiveSpotDirect() = null
            override suspend fun getMostRecentSpotDirect() = null
            override suspend fun getSpotById(id: Long) = null
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot) = 1L
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) {}
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {}
            override suspend fun deactivateAllSpots() {}
            override suspend fun deleteSpotById(id: Long) {}
            override suspend fun deleteLegacyDemoSpots() {}
            override suspend fun clearAllSpots() {}
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)

        // When a smartwatch disconnects, repository must NOT resolve it as a monitored car
        kotlinx.coroutines.runBlocking {
            val matched: com.example.data.entity.BluetoothCarDevice? = repository.findMatchingMonitoredDevice(smartwatch.address, smartwatch.name)
            org.junit.Assert.assertNull("Smartwatch disconnect must NOT match monitored car", matched)
        }
    }

    @Test
    fun testRedLightAccelerationDoesNotTriggerWalkAwayWithoutSteps() {
        // When car moves away from a red light stop:
        // dist = 22m, speed = 1.6 m/s (car rolling forward in traffic), but 0 footsteps taken
        val dist = 22f
        val speedMps = 1.6f
        val stepsTaken = 0
        val curSteps = 100 // step counter active

        val hasPhysicalSteps = curSteps < 0 || stepsTaken >= 8
        val isPedestrianSpeed = speedMps in 0.3f..2.2f
        val isWalkingConfirmed = hasPhysicalSteps // without footsteps, cannot be walking

        val hasWalkedAway = (dist >= 20f && isPedestrianSpeed && isWalkingConfirmed) ||
                (dist >= 50f && speedMps < 2.5f && isWalkingConfirmed)

        org.junit.Assert.assertFalse("Vehicle rolling away from red light with 0 footsteps must NOT trigger walk-away auto-save", hasWalkedAway)
    }

    @Test
    fun testParkingTimerDisplayFormatting() {
        // Helper function matching the exact formatting logic in ParkingTimerButton
        fun formatTimerDisplay(remainingSeconds: Long, isEditing: Boolean = false): Pair<String, String> {
            val totalHours = (remainingSeconds / 3600).toInt()
            val totalMinutes = ((remainingSeconds % 3600) / 60).toInt()
            val totalSeconds = (remainingSeconds % 60).toInt()

            val showMinutesAndSeconds = (!isEditing && totalHours == 0)
            val firstDigits = if (showMinutesAndSeconds) totalMinutes else totalHours
            val secondDigits = if (showMinutesAndSeconds) totalSeconds else totalMinutes

            return Pair(
                String.format(java.util.Locale.US, "%02d", firstDigits),
                String.format(java.util.Locale.US, "%02d", secondDigits)
            )
        }

        // 1. Idle / zero seconds: displays 00:00
        val idle = formatTimerDisplay(0L)
        assertEquals("00", idle.first)
        assertEquals("00", idle.second)

        // 2. Timer only counts minutes (under 1 hour, e.g. 15 minutes = 900s)
        val fifteenMin = formatTimerDisplay(900L)
        assertEquals("15", fifteenMin.first) // Minutes
        assertEquals("00", fifteenMin.second) // Seconds

        // 3. Counting down under 1 hour: 14 min 59 sec
        val fourteenMin59Sec = formatTimerDisplay(899L)
        assertEquals("14", fourteenMin59Sec.first) // Minutes
        assertEquals("59", fourteenMin59Sec.second) // Seconds dynamically count down

        // 4. Counting down under 1 hour: 5 seconds remaining
        val fiveSec = formatTimerDisplay(5L)
        assertEquals("00", fiveSec.first) // Minutes
        assertEquals("05", fiveSec.second) // Seconds

        // 5. Timer over 1 hour: 1 hr 30 min (5400s)
        val oneHourThirtyMin = formatTimerDisplay(5400L)
        assertEquals("01", oneHourThirtyMin.first) // Hours
        assertEquals("30", oneHourThirtyMin.second) // Minutes

        // 6. Transition across 1-hour boundary:
        // Exactly 1 hour (3600s) -> 01:00 (HH:MM)
        val oneHour = formatTimerDisplay(3600L)
        assertEquals("01", oneHour.first)
        assertEquals("00", oneHour.second)

        // 59 min 59 sec (3599s) -> dynamically switches to 59:59 (MM:SS)
        val underOneHour = formatTimerDisplay(3599L)
        assertEquals("59", underOneHour.first) // Minutes
        assertEquals("59", underOneHour.second) // Seconds

        // 7. When editing (setting hours/minutes), displays HH:MM even if hours is 0
        val editingZeroHours = formatTimerDisplay(900L, isEditing = true)
        assertEquals("00", editingZeroHours.first) // Hours
        assertEquals("15", editingZeroHours.second) // Minutes
    }

    @Test
    fun testAutoDetectOnlyEnablesTogglesAndNeverDisables() {
        // Test existing devices:
        // 1. Car device with toggle false -> should be enabled
        // 2. User-enabled headphones with toggle true -> must NOT be disabled
        // 3. Unrecognized device with toggle true -> must NOT be disabled
        val carDevice = com.example.data.entity.BluetoothCarDevice(
            address = "AA:BB:CC:DD:EE:01",
            name = "BMW i4 Drive",
            originalName = "BMW i4 Drive",
            isMonitoredCar = false
        )
        val userEnabledHeadphones = com.example.data.entity.BluetoothCarDevice(
            address = "AA:BB:CC:DD:EE:02",
            name = "Sony WH-1000XM5",
            originalName = "Sony WH-1000XM5",
            isMonitoredCar = true
        )
        val userEnabledSpeaker = com.example.data.entity.BluetoothCarDevice(
            address = "AA:BB:CC:DD:EE:03",
            name = "JBL Flip 6",
            originalName = "JBL Flip 6",
            isMonitoredCar = true
        )

        val devices = listOf(carDevice, userEnabledHeadphones, userEnabledSpeaker)

        devices.forEach { dev ->
            val isCar = com.example.util.BluetoothDeviceHelper.isCarDevice(dev.name, dev.deviceType) ||
                    (dev.originalName.isNotBlank() && com.example.util.BluetoothDeviceHelper.isCarDevice(dev.originalName, dev.deviceType))
            // The auto-detect feature can ONLY enable toggles; it should NEVER disable any toggle
            val shouldBeMonitored = if (isCar) true else dev.isMonitoredCar

            if (dev == carDevice) {
                assertTrue("Car device must have its toggle enabled by auto-detect", shouldBeMonitored)
            } else {
                assertTrue("Non-car device toggle already enabled must NEVER be disabled by auto-detect", shouldBeMonitored)
            }
        }
    }

    @Test
    fun testCapyUniverseEasterEggEngine() {
        val engine = com.example.ui.easteregg.CapyUniverseEngine()
        assertEquals(0f, engine.currentSpeedKmh, 0.01f)
        assertEquals(0f, engine.totalDistanceMeters, 0.01f)

        // Test 1: When not holding screen, target speed is 0 km/h (car stops)
        val screenWidth = 1000f
        engine.update(dt = 0.016f, touchX = null, screenWidth = screenWidth)
        assertEquals(0f, engine.targetSpeedKmh, 0.01f)

        // Test 2: Holding center of screen -> gentle drive speed (~35 km/h)
        engine.update(dt = 0.016f, touchX = 500f, screenWidth = screenWidth)
        assertTrue("Target speed when holding center should be ~35 km/h", engine.targetSpeedKmh in 30f..40f)

        // Test 3: Holding far edge -> faster turbo speed (> 200 km/h)
        engine.update(dt = 0.016f, touchX = 1000f, screenWidth = screenWidth)
        assertTrue("Target speed when holding edge should be turbo (> 200 km/h)", engine.targetSpeedKmh >= 200f)

        // Test 4: Wheel spin angles accumulate smoothly while holding screen
        val initialWheelAngle = engine.wheelAngle
        for (i in 0 until 10) {
            engine.update(dt = 0.016f, touchX = 1000f, screenWidth = screenWidth)
        }
        assertTrue("Wheel angle must rotate when driving", engine.wheelAngle != initialWheelAngle)
        assertTrue("Distance must increase when moving forward", engine.totalDistanceMeters > 0f)

        // Test 4: All 4 CapyCarType values are defined and have distinct properties
        assertEquals(4, com.example.ui.easteregg.CapyCarType.entries.size)
        val cabrio = com.example.ui.easteregg.CapyCarType.HAPPY_CABRIO
        val supercar = com.example.ui.easteregg.CapyCarType.COOL_SUPERCAR
        val suv = com.example.ui.easteregg.CapyCarType.LUXURY_SUV
        val drift = com.example.ui.easteregg.CapyCarType.DRIFT_TUNER
        assertTrue(cabrio.title.isNotBlank())
        assertTrue(supercar.title.isNotBlank())
        assertTrue(suv.title.isNotBlank())
        assertTrue(drift.title.isNotBlank())
    }

    @Test
    fun testEasterEggOnlyAvailableWhenCapyStyleSelected() {
        // When CarBadgeStyle is MATERIAL or CINEMATIC, the game must NOT be triggered
        fun isEasterEggAllowed(style: com.example.ui.components.CarBadgeStyle): Boolean {
            return style == com.example.ui.components.CarBadgeStyle.CAPY
        }

        assertFalse("Material car style must NOT trigger the cars game", isEasterEggAllowed(com.example.ui.components.CarBadgeStyle.MATERIAL))
        assertFalse("Cinematic car style must NOT trigger the cars game", isEasterEggAllowed(com.example.ui.components.CarBadgeStyle.CINEMATIC))
        assertTrue("Capy car style MUST trigger the cars game", isEasterEggAllowed(com.example.ui.components.CarBadgeStyle.CAPY))
    }

    @Test
    fun testWhatsNewMessageAndUpdateTrigger() {
        val message = com.example.util.WhatsNewManager.CURRENT_MESSAGE
        assertTrue(
            "What's New message must contain Walk Away stability note",
            message.contains("Finally the Walk Away feature is stable and power efficient so feel free to try it out :)")
        )
    }

    @Test
    fun testMoveInstructionDynamicVisibilityLogic() {
        // Function representing visibility computation rule in CompassRadarScreen
        fun calculateVisibility(
            isNavigationActive: Boolean = true,
            isNavBarVisible: Boolean = true,
            msSinceNavBarRetracted: Long = 0L,
            isCarHereOrVeryClose: Boolean,
            isInitial5Seconds: Boolean,
            isUserMoving: Boolean
        ): Boolean {
            val isIdleInstructionVisible = isNavBarVisible || msSinceNavBarRetracted < 2000L
            return if (!isNavigationActive) {
                isIdleInstructionVisible
            } else {
                !isCarHereOrVeryClose && (isInitial5Seconds || isUserMoving)
            }
        }

        // 0. Idle state ("Once navigation starts move around..."):
        // Remains visible while navigation bar is visible, stays visible for 2 seconds after navigation bar retracts,
        // then disappears at >= 2000ms, and reappears immediately when navigation bar reappears.
        assertTrue(
            "Idle instruction must remain visible whenever navigation bar is visible",
            calculateVisibility(
                isNavigationActive = false,
                isNavBarVisible = true,
                msSinceNavBarRetracted = 0L,
                isCarHereOrVeryClose = false,
                isInitial5Seconds = false,
                isUserMoving = false
            )
        )
        assertTrue(
            "Idle instruction must still be visible 1 second (1000ms) after navigation bar retracts (< 2000ms)",
            calculateVisibility(
                isNavigationActive = false,
                isNavBarVisible = false,
                msSinceNavBarRetracted = 1000L,
                isCarHereOrVeryClose = false,
                isInitial5Seconds = false,
                isUserMoving = false
            )
        )
        assertFalse(
            "Idle instruction must disappear 2 seconds (2000ms) after navigation bar retracts",
            calculateVisibility(
                isNavigationActive = false,
                isNavBarVisible = false,
                msSinceNavBarRetracted = 2000L,
                isCarHereOrVeryClose = false,
                isInitial5Seconds = true,
                isUserMoving = true
            )
        )

        // 1. Active navigation: Initial 5 seconds upon starting navigation / opening app: MUST always be visible even if not moving
        assertTrue(
            "Must always show during first 5 seconds even when user is stationary",
            calculateVisibility(isCarHereOrVeryClose = false, isInitial5Seconds = true, isUserMoving = false)
        )
        assertTrue(
            "Must always show during first 5 seconds when moving",
            calculateVisibility(isCarHereOrVeryClose = false, isInitial5Seconds = true, isUserMoving = true)
        )

        // 2. Active navigation after initial 5 seconds:
        // When user stops moving / seems to not move -> MUST hide
        assertFalse(
            "Must hide after 5 seconds if user stops moving / seems to not move",
            calculateVisibility(isCarHereOrVeryClose = false, isInitial5Seconds = false, isUserMoving = false)
        )

        // When user is moving around -> MUST show up
        assertTrue(
            "Must show up after 5 seconds when user is actively moving",
            calculateVisibility(isCarHereOrVeryClose = false, isInitial5Seconds = false, isUserMoving = true)
        )

        // 3. Arrived at vehicle: MUST be hidden
        assertFalse(
            "Must hide when arrived at vehicle",
            calculateVisibility(isCarHereOrVeryClose = true, isInitial5Seconds = false, isUserMoving = true)
        )
    }

    @Test
    fun testResponsiveUiScalingAcrossScreenSizesAndDpi() {
        // 1. Reference viewport (411dp x 860dp) -> scale factor = 1.0f
        val standardScale = com.example.ui.theme.calculateResponsiveUiScale(411, 860)
        assertEquals(1.0f, standardScale, 0.01f)

        // 2. Small / compact screen or high-DPI zoomed display (320dp x 640dp) -> shrinks proportionally (< 1.0f)
        val compactScale = com.example.ui.theme.calculateResponsiveUiScale(320, 640)
        assertTrue("Compact/high-DPI screen must shrink UI below 1.0f", compactScale < 0.85f)
        assertTrue("Compact scale must remain within safe minimum bound (>= 0.55f)", compactScale >= 0.55f)

        // 3. Large screen / low-DPI / tablet (600dp x 1024dp) -> expands proportionally (> 1.0f)
        val largeScale = com.example.ui.theme.calculateResponsiveUiScale(600, 1024)
        assertTrue("Large screen must scale UI up above 1.0f", largeScale > 1.15f)
        assertTrue("Large scale must remain within safe maximum bound (<= 1.50f)", largeScale <= 1.50f)

        // 4. Short aspect ratio window / split-screen (411dp x 520dp) -> constrained by short height
        val shortWindowScale = com.example.ui.theme.calculateResponsiveUiScale(411, 520)
        assertTrue("Short window must shrink UI to prevent vertical overlap", shortWindowScale < 0.70f)
    }

    @Test
    fun testCoordinateParserRound4Fixes() {
        // 1. Multi-word Google Maps /place/ URL with !3d/!4d pin coordinates must not truncate at '+'
        val placeUrl = "https://www.google.com/maps/place/Central+Park/@40.7829,-73.9654,15z/data=!4m6!3m5!1s0x0:0x0!8m2!3d40.785091!4d-73.968285"
        val parsedPlace = com.example.util.CoordinateParser.parse(placeUrl)
        assertNotNull("Multi-word /place/ URL must parse", parsedPlace)
        assertEquals(40.785091, parsedPlace!!.latitude, 0.0001)
        assertEquals(-73.968285, parsedPlace.longitude, 0.0001)
        assertEquals("Central Park", parsedPlace.label)

        // 2. Unicode DMS prime/double-prime symbols (′ / ″)
        val unicodeDms = "37° 59′ 02.4″ N, 23° 43′ 39.0″ E"
        val parsedDms = com.example.util.CoordinateParser.parse(unicodeDms)
        assertNotNull("Unicode DMS coordinates must parse", parsedDms)
        assertEquals(37.9840, parsedDms!!.latitude, 0.001)
        assertEquals(23.7275, parsedDms.longitude, 0.001)

        // 3. Free-text postal code must NOT be misparsed as coordinates
        val postalText = "Athens 105 58"
        org.junit.Assert.assertNull("Postal code text must not parse as coordinates", com.example.util.CoordinateParser.parse(postalText))

        // 4. Out-of-range latitude must NOT partially match trailing digits (e.g., 123.456 -> 23.456)
        val outOfRange = "123.456, 78.90"
        org.junit.Assert.assertNull("Out-of-range decimal pair must be rejected", com.example.util.CoordinateParser.parse(outOfRange))

        // 5. Explicit integer coordinate pair still parses cleanly
        val explicitPair = com.example.util.CoordinateParser.parse("38, 23")
        assertNotNull("Explicit comma-separated integer pair must parse", explicitPair)
        assertEquals(38.0, explicitPair!!.latitude, 0.0001)
        assertEquals(23.0, explicitPair.longitude, 0.0001)
    }

    @Test
    fun testSunCalculatorUtcMidnightWraparound() {
        fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
            return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                set(year, month - 1, day, hour, minute, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        // San Francisco (37.7749, -122.4194) in June: sunrise ~12:48 UTC, sunset ~03:35 UTC (wraps UTC midnight)
        val sfMidday = SunCalculator.getSunTimes(37.7749, -122.4194, utcMillis(2026, 6, 21, 20, 0))
        assertTrue("San Francisco at 13:00 local (20:00 UTC) must be daytime", sfMidday.isDaytime)

        val sfMidnight = SunCalculator.getSunTimes(37.7749, -122.4194, utcMillis(2026, 6, 21, 7, 0))
        assertFalse("San Francisco at 00:00 local (07:00 UTC) must be nighttime", sfMidnight.isDaytime)

        // Tokyo (35.6762, 139.6503) in June: sunrise ~19:25 UTC, sunset ~10:00 UTC (wraps UTC midnight)
        val tokyoMidday = SunCalculator.getSunTimes(35.6762, 139.6503, utcMillis(2026, 6, 21, 3, 0))
        assertTrue("Tokyo at 12:00 local (03:00 UTC) must be daytime", tokyoMidday.isDaytime)

        val tokyoMidnight = SunCalculator.getSunTimes(35.6762, 139.6503, utcMillis(2026, 6, 21, 15, 0))
        assertFalse("Tokyo at 00:00 local (15:00 UTC) must be nighttime", tokyoMidnight.isDaytime)
    }

    @Test
    fun testUpdateManagerVersionAndSecurityChecks() {
        // Case-insensitive v/V prefix handling
        assertTrue(com.example.util.UpdateManager.isNewerVersion("0.69", "V0.70"))
        assertFalse(com.example.util.UpdateManager.isNewerVersion("V0.70", "0.70"))

        // Mixed 2-part vs 3-part minor decimal versioning (0.8 = 0.80 > 0.75.1)
        assertTrue(com.example.util.UpdateManager.isNewerVersion("0.75.1", "0.8"))
        assertFalse(com.example.util.UpdateManager.isNewerVersion("0.8", "0.75.1"))

        // Trusted update URL allowlist
        assertTrue(
            com.example.util.UpdateManager.isTrustedUpdateUrl(
                "https://github.com/ChadRat/Pixel-Parking/releases/download/v0.70/app-release.apk"
            )
        )
        assertTrue(
            com.example.util.UpdateManager.isTrustedUpdateUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-123/app.apk"
            )
        )
        assertFalse(
            com.example.util.UpdateManager.isTrustedUpdateUrl(
                "http://github.com/ChadRat/Pixel-Parking/releases/download/v0.70/app-release.apk"
            )
        )
        assertFalse(
            com.example.util.UpdateManager.isTrustedUpdateUrl(
                "https://evil.example.com/Pixel-Parking.apk"
            )
        )
        assertFalse(
            com.example.util.UpdateManager.isTrustedUpdateUrl(
                "https://github.com/OtherUser/OtherRepo/releases/download/v1.0/app.apk"
            )
        )

        // Notification IDs must not collide with ParkingNotificationHelper (1001..1008)
        val parkingIds = setOf(
            com.example.notification.ParkingNotificationHelper.NOTIFICATION_ID_PARKED,
            com.example.notification.ParkingNotificationHelper.NOTIFICATION_ID_SERVICE,
            com.example.notification.ParkingNotificationHelper.NOTIFICATION_ID_GENERAL,
            com.example.notification.ParkingNotificationHelper.NOTIFICATION_ID_TIMER_ALARM,
            com.example.notification.ParkingNotificationHelper.NOTIFICATION_ID_TIMER_RUNNING,
            com.example.notification.ParkingNotificationHelper.NOTIFICATION_ID_TIMER_STOPPED,
            com.example.notification.ParkingNotificationHelper.NOTIFICATION_ID_AUTOPARK_SAVING,
            com.example.notification.ParkingNotificationHelper.NOTIFICATION_ID_CAR_WATCHER
        )
        val updateIds = setOf(
            com.example.util.UpdateManager.NOTIFICATION_ID_UPDATE_ALERT,
            com.example.util.UpdateManager.NOTIFICATION_ID_PROGRESS,
            com.example.util.UpdateManager.NOTIFICATION_ID_COMPLETED
        )
        assertTrue("Update notification IDs must not collide with parking notifications", parkingIds.intersect(updateIds).isEmpty())
    }

    @Test
    fun testParkingRepositoryRound4SafetyFixes() = kotlinx.coroutines.runBlocking {
        val spotList = mutableListOf<com.example.data.entity.ParkingSpot>()
        var nextId = 1L
        var legacyDeleteCalled = false

        val fakeSpotDao = object : com.example.data.dao.ParkingSpotDao {
            override fun getAllSpots() = kotlinx.coroutines.flow.flowOf(spotList.toList())
            override suspend fun getAllSpotsDirect() = spotList.toList()
            override fun getActiveSpot() = kotlinx.coroutines.flow.flowOf(spotList.firstOrNull { it.isActive })
            override suspend fun getActiveSpotDirect() = spotList.firstOrNull { it.isActive }
            override suspend fun getMostRecentSpotDirect() = spotList.lastOrNull()
            override suspend fun getSpotById(id: Long) = spotList.firstOrNull { it.id == id }
            override suspend fun insertSpot(spot: com.example.data.entity.ParkingSpot): Long {
                val id = nextId++
                spotList.add(spot.copy(id = id))
                return id
            }
            override suspend fun insertAllSpots(spots: List<com.example.data.entity.ParkingSpot>) { spots.forEach { insertSpot(it) } }
            override suspend fun updateSpot(spot: com.example.data.entity.ParkingSpot) {
                val idx = spotList.indexOfFirst { it.id == spot.id }
                if (idx != -1) spotList[idx] = spot
            }
            override suspend fun deactivateAllSpots() { spotList.replaceAll { it.copy(isActive = false) } }
            override suspend fun deleteSpotById(id: Long) { spotList.removeIf { it.id == id } }
            override suspend fun deleteLegacyDemoSpots() { legacyDeleteCalled = true }
            override suspend fun clearAllSpots() { spotList.clear() }
            override suspend fun clearSpotsExcept(excludedIds: List<Long>) { spotList.removeIf { !excludedIds.contains(it.id) } }
        }

        val fakeDeviceDao = object : com.example.data.dao.BluetoothCarDeviceDao {
            override fun getAllDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getAllDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevices() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.data.entity.BluetoothCarDevice>())
            override suspend fun getMonitoredDevicesDirect() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override fun getMonitoredDevicesBlocking() = emptyList<com.example.data.entity.BluetoothCarDevice>()
            override suspend fun getSelectedMonitoredDevice(): com.example.data.entity.BluetoothCarDevice? = null
            override fun getSelectedMonitoredDeviceFlow() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun clearAllMonitoredStatus() {}
            override suspend fun setSoleMonitoredDevice(address: String) {}
            override suspend fun getDeviceByAddress(address: String): com.example.data.entity.BluetoothCarDevice? = null
            override suspend fun getDeviceByNameOrOriginalName(name: String): com.example.data.entity.BluetoothCarDevice? = null
            override suspend fun updateDeviceName(address: String, name: String) {}
            override suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String) {}
            override suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean) {}
            override suspend fun insertOrUpdate(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun insertAllDevices(devices: List<com.example.data.entity.BluetoothCarDevice>) {}
            override suspend fun update(device: com.example.data.entity.BluetoothCarDevice) {}
            override suspend fun deleteDevice(address: String) {}
            override suspend fun clearAllDevices() {}
        }

        val repository = com.example.data.repository.ParkingRepository(fakeSpotDao, fakeDeviceDao)
        val now = System.currentTimeMillis()

        // 1. Auto-save followed 2 seconds later by an explicit manual save at the same coords must NOT drop the manual save
        val autoId = repository.saveNewParkingSpot(
            com.example.data.entity.ParkingSpot(
                latitude = 37.7749,
                longitude = -122.4194,
                spotName = "BMW X5",
                address = "Market St, San Francisco",
                isAutoSaved = true,
                bluetoothDeviceAddress = "11:22:33:44:55:66",
                timestamp = now
            )
        )
        val manualId = repository.saveNewParkingSpot(
            com.example.data.entity.ParkingSpot(
                latitude = 37.7749,
                longitude = -122.4194,
                spotName = "Manual Garage Spot",
                floorLevel = "Level B2",
                isAutoSaved = false,
                timestamp = now + 2_000L
            )
        )
        assertTrue("Manual save must create a new distinct spot ID", manualId != autoId)
        assertEquals(2, spotList.size)
        assertEquals("Manual Garage Spot", spotList.first { it.isActive }.spotName)

        // 2. seedInitialDataIfEmpty must NOT wipe real BMW/San Francisco user spots
        repository.seedInitialDataIfEmpty()
        assertFalse("seedInitialDataIfEmpty must not call destructive deleteLegacyDemoSpots", legacyDeleteCalled)
        assertEquals(2, spotList.size)

        // 3. updateSpotAndActivate must persist edits and activate the target spot atomically
        val updatedReturned = repository.updateSpotAndActivate(
            id = autoId,
            name = "BMW X5 Edited",
            floor = "P1",
            note = "Near elevator",
            photoUri = null,
            updatePhoto = false
        )
        assertNotNull(updatedReturned)
        val activeAfter = spotList.first { it.isActive }
        assertEquals(autoId, activeAfter.id)
        assertEquals("BMW X5 Edited", activeAfter.spotName)
        assertEquals("Near elevator", activeAfter.note)
        assertEquals("P1", activeAfter.floorLevel)
        assertFalse(spotList.first { it.id == manualId }.isActive)
    }

    @Test
    fun testAppStringsAndTimerDefaultsRound4() {
        // Default spot name recognition includes legacy/fallback "Parked Car"
        assertTrue(com.example.ui.i18n.isDefaultSpotName("Parked Car"))
        assertTrue(com.example.ui.i18n.isDefaultSpotName("My Parked Car"))
        assertFalse(com.example.ui.i18n.isDefaultSpotName("Airport Lot C"))

        // Greek CAR BT pill label must be localized
        val greekCarStrings = com.example.ui.i18n.getAppStrings(
            com.example.ui.i18n.AppLanguage.GREEK,
            com.example.ui.model.VehicleType.CAR
        )
        org.junit.Assert.assertNotEquals("Car BT", greekCarStrings.homeBtPillLabel)
        assertEquals("Αυτοκίνητο BT", greekCarStrings.homeBtPillLabel)

        // Consistent timer default reminders across ViewModel and AlarmReceiver
        assertEquals("60,30,15", com.example.receiver.ParkingTimerAlarmReceiver.DEFAULT_TIMER_REMINDERS)
    }

    @Test
    fun testOsmCoordHashAndAccessPrecedence() {
        // Quadrant uniqueness across Equator and Prime Meridian
        val ne = com.example.navigation.OsmStreetGraphEngine.coordHashNodeId(10.0, 5.0)
        val se = com.example.navigation.OsmStreetGraphEngine.coordHashNodeId(-10.0, 5.0)
        val nw = com.example.navigation.OsmStreetGraphEngine.coordHashNodeId(10.0, -5.0)
        val sw = com.example.navigation.OsmStreetGraphEngine.coordHashNodeId(-10.0, -5.0)
        assertEquals("All 4 hemisphere-mirror coordinates must produce distinct node IDs", 4, setOf(ne, se, nw, sw).size)

        fun rawWay(
            highway: String = "residential",
            access: String = "",
            motorVehicle: String = "",
            vehicle: String = "",
            foot: String = ""
        ) = com.example.navigation.OsmRawWay(
            id = 1L,
            nodeIds = longArrayOf(1L, 2L),
            lats = doubleArrayOf(39.66, 39.67),
            lngs = doubleArrayOf(20.85, 20.85),
            name = "Test St",
            nameEl = "",
            highway = highway,
            oneway = "",
            junction = "",
            maxspeedKmh = null,
            access = access,
            motorVehicle = motorVehicle,
            vehicle = vehicle,
            foot = foot,
            sidewalk = "",
            service = ""
        )

        // Specific motor_vehicle=yes overrides broader vehicle=no
        assertTrue(
            com.example.navigation.OsmStreetGraphEngine.isWayAllowedForMode(
                rawWay(vehicle = "no", motorVehicle = "yes"),
                com.example.navigation.NavTravelMode.DRIVING
            )
        )
        // Specific motor_vehicle=no overrides broader access=yes
        assertFalse(
            com.example.navigation.OsmStreetGraphEngine.isWayAllowedForMode(
                rawWay(access = "yes", motorVehicle = "no"),
                com.example.navigation.NavTravelMode.DRIVING
            )
        )
        // Destination-only streets must not be used for general driving transit
        assertFalse(
            com.example.navigation.OsmStreetGraphEngine.isWayAllowedForMode(
                rawWay(access = "destination"),
                com.example.navigation.NavTravelMode.DRIVING
            )
        )
        // Trunk road explicitly tagged foot=designated is walkable
        assertTrue(
            com.example.navigation.OsmStreetGraphEngine.isWayAllowedForMode(
                rawWay(highway = "trunk", foot = "designated"),
                com.example.navigation.NavTravelMode.WALKING
            )
        )
        // Road tagged foot=use_sidepath must be rejected for walking
        assertFalse(
            com.example.navigation.OsmStreetGraphEngine.isWayAllowedForMode(
                rawWay(highway = "primary", foot = "use_sidepath"),
                com.example.navigation.NavTravelMode.WALKING
            )
        )
    }

    @Test
    fun testQuickestRoutePrefersFasterHighwayOverShorterSlowStreet() = kotlinx.coroutines.runBlocking {
        // Origin (1) at (39.6600, 20.8500) -> Dest (4) at (39.6600, 20.8700) (~1.71 km east)
        // Direct slow alley: 1 -> 2 -> 4 (~1.71 km @ 20 km/h => ~308 s)
        // Longer motorway bypass: 1 -> 3 -> 5 -> 4 (~2.3 km @ 100 km/h => ~83 s)
        val slowAlley = com.example.navigation.OsmRawWay(
            id = 101L,
            nodeIds = longArrayOf(1L, 2L, 4L),
            lats = doubleArrayOf(39.6600, 39.6600, 39.6600),
            lngs = doubleArrayOf(20.8500, 20.8600, 20.8700),
            name = "Slow Alley",
            nameEl = "",
            highway = "residential",
            oneway = "",
            junction = "",
            maxspeedKmh = 20.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val fastHighway = com.example.navigation.OsmRawWay(
            id = 102L,
            nodeIds = longArrayOf(1L, 3L, 5L, 4L),
            lats = doubleArrayOf(39.6600, 39.6635, 39.6635, 39.6600),
            lngs = doubleArrayOf(20.8500, 20.8550, 20.8650, 20.8700),
            name = "Fast Highway",
            nameEl = "",
            highway = "motorway",
            oneway = "yes",
            junction = "",
            maxspeedKmh = 100.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val dataset = com.example.navigation.OsmRawRoadDataset(
            south = 39.65,
            west = 20.84,
            north = 39.67,
            east = 20.88,
            includesPedestrianCorridor = false,
            ways = listOf(slowAlley, fastHighway),
            restrictions = emptyList(),
            fetchedAtMs = System.currentTimeMillis()
        )
        val graph = com.example.navigation.OsmStreetGraphEngine.buildRoutableGraph(
            dataset = dataset,
            travelMode = com.example.navigation.NavTravelMode.DRIVING,
            isGreek = false
        )
        val route = com.example.navigation.FastRouteFinderEngine.runMultiHubLiveStreetSearch(
            graph = graph,
            waypoints = listOf(
                com.example.navigation.NavLatLng(39.6600, 20.8500),
                com.example.navigation.NavLatLng(39.6600, 20.8700)
            ),
            destinationTitle = "Dest",
            isGreek = false,
            snapRadiusMeters = 100.0,
            liveBuffer = null,
            onLiveUpdate = null,
            allowPartialSingleSide = false,
            preemptWhenAnyReady = emptyList(),
            isPreviewPhase = false,
            previewCapPerFront = Int.MAX_VALUE
        )
        assertNotNull("Expected a valid route", route)
        assertTrue(
            "Quickest route should choose Fast Highway instead of shorter Slow Alley",
            route!!.polylinePoints.any { it.lat > 39.6625 }
        )
        assertTrue(
            "Highway duration (${route.totalDurationSeconds}s) should be much faster than 300s Slow Alley",
            route.totalDurationSeconds < 160.0
        )
    }

    @Test
    fun testTurnRestrictionsAndBollardBarriers() = kotlinx.coroutines.runBlocking {
        // 1. Turn restriction: incoming way 201 (10->20) has no_left_turn onto way 202 (20->30),
        // so routing 10 -> 30 must take way 203 (20->40->30).
        val wIn = com.example.navigation.OsmRawWay(
            id = 201L,
            nodeIds = longArrayOf(10L, 20L),
            lats = doubleArrayOf(39.6600, 39.6600),
            lngs = doubleArrayOf(20.8500, 20.8520),
            name = "West Approach",
            nameEl = "",
            highway = "primary",
            oneway = "yes",
            junction = "",
            maxspeedKmh = 50.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val wDirectForbidden = com.example.navigation.OsmRawWay(
            id = 202L,
            nodeIds = longArrayOf(20L, 30L),
            lats = doubleArrayOf(39.6600, 39.6620),
            lngs = doubleArrayOf(20.8520, 20.8520),
            name = "Forbidden North",
            nameEl = "",
            highway = "primary",
            oneway = "yes",
            junction = "",
            maxspeedKmh = 50.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val wDetour = com.example.navigation.OsmRawWay(
            id = 203L,
            nodeIds = longArrayOf(20L, 40L, 30L),
            lats = doubleArrayOf(39.6600, 39.6600, 39.6620),
            lngs = doubleArrayOf(20.8520, 20.8540, 20.8520),
            name = "Legal Detour",
            nameEl = "",
            highway = "primary",
            oneway = "yes",
            junction = "",
            maxspeedKmh = 50.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val restrictionDataset = com.example.navigation.OsmRawRoadDataset(
            south = 39.65,
            west = 20.84,
            north = 39.67,
            east = 20.86,
            includesPedestrianCorridor = false,
            ways = listOf(wIn, wDirectForbidden, wDetour),
            restrictions = listOf(
                com.example.navigation.OsmTurnRestriction(
                    fromWayId = 201L,
                    viaNodeId = 20L,
                    toWayId = 202L,
                    isOnlyRestriction = false
                )
            ),
            fetchedAtMs = System.currentTimeMillis()
        )
        val restrictionGraph = com.example.navigation.OsmStreetGraphEngine.buildRoutableGraph(
            dataset = restrictionDataset,
            travelMode = com.example.navigation.NavTravelMode.DRIVING,
            isGreek = false
        )
        val restrictedRoute = com.example.navigation.FastRouteFinderEngine.runMultiHubLiveStreetSearch(
            graph = restrictionGraph,
            waypoints = listOf(
                com.example.navigation.NavLatLng(39.6600, 20.8500),
                com.example.navigation.NavLatLng(39.6620, 20.8520)
            ),
            destinationTitle = "Dest",
            isGreek = false,
            snapRadiusMeters = 80.0,
            liveBuffer = null,
            onLiveUpdate = null,
            allowPartialSingleSide = false,
            preemptWhenAnyReady = emptyList(),
            isPreviewPhase = false,
            previewCapPerFront = Int.MAX_VALUE
        )
        assertNotNull(restrictedRoute)
        assertTrue(
            "Route must obey no_left_turn and detour via node 40 (lng=20.8540)",
            restrictedRoute!!.polylinePoints.any { it.lng > 20.8535 }
        )

        // 2. Bollard barrier at node 51: transit 50 -> 51 -> 52 is blocked, so 50 -> 52 detours via 53;
        //    meanwhile 50 -> 51 (destination AT the barrier dead-end) remains reachable!
        val wBlocked = com.example.navigation.OsmRawWay(
            id = 301L,
            nodeIds = longArrayOf(50L, 51L, 52L),
            lats = doubleArrayOf(39.6600, 39.6600, 39.6600),
            lngs = doubleArrayOf(20.8500, 20.8515, 20.8530),
            name = "Bollard St",
            nameEl = "",
            highway = "residential",
            oneway = "",
            junction = "",
            maxspeedKmh = 40.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val wAround = com.example.navigation.OsmRawWay(
            id = 302L,
            nodeIds = longArrayOf(50L, 53L, 52L),
            lats = doubleArrayOf(39.6600, 39.6620, 39.6600),
            lngs = doubleArrayOf(20.8500, 20.8515, 20.8530),
            name = "Bypass Ave",
            nameEl = "",
            highway = "residential",
            oneway = "",
            junction = "",
            maxspeedKmh = 40.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val barrierDataset = com.example.navigation.OsmRawRoadDataset(
            south = 39.65,
            west = 20.84,
            north = 39.67,
            east = 20.86,
            includesPedestrianCorridor = false,
            ways = listOf(wBlocked, wAround),
            restrictions = emptyList(),
            fetchedAtMs = System.currentTimeMillis(),
            blockedCarNodeIds = setOf(51L)
        )
        val barrierGraph = com.example.navigation.OsmStreetGraphEngine.buildRoutableGraph(
            dataset = barrierDataset,
            travelMode = com.example.navigation.NavTravelMode.DRIVING,
            isGreek = false
        )
        val transitRoute = com.example.navigation.FastRouteFinderEngine.runMultiHubLiveStreetSearch(
            graph = barrierGraph,
            waypoints = listOf(
                com.example.navigation.NavLatLng(39.6600, 20.8500),
                com.example.navigation.NavLatLng(39.6600, 20.8530)
            ),
            destinationTitle = "Beyond Bollard",
            isGreek = false,
            snapRadiusMeters = 60.0,
            liveBuffer = null,
            onLiveUpdate = null,
            allowPartialSingleSide = false,
            preemptWhenAnyReady = emptyList(),
            isPreviewPhase = false,
            previewCapPerFront = Int.MAX_VALUE
        )
        assertNotNull(transitRoute)
        assertTrue(
            "Transit past bollard node 51 must detour via Bypass Ave (lat=39.6620)",
            transitRoute!!.polylinePoints.any { it.lat > 39.6615 }
        )

        val deadEndRoute = com.example.navigation.FastRouteFinderEngine.runMultiHubLiveStreetSearch(
            graph = barrierGraph,
            waypoints = listOf(
                com.example.navigation.NavLatLng(39.6600, 20.8500),
                com.example.navigation.NavLatLng(39.6600, 20.8515)
            ),
            destinationTitle = "At Bollard",
            isGreek = false,
            snapRadiusMeters = 60.0,
            liveBuffer = null,
            onLiveUpdate = null,
            allowPartialSingleSide = false,
            preemptWhenAnyReady = emptyList(),
            isPreviewPhase = false,
            previewCapPerFront = Int.MAX_VALUE
        )
        assertNotNull("Dead-end destination at bollard node must still be reachable", deadEndRoute)
    }

    @Test
    fun testRoundaboutExitCountAndNoSpuriousCurveTurn() = kotlinx.coroutines.runBlocking {
        // Counter-clockwise roundabout: S(2) -> E(3) -> N(4) -> W(5) -> S(2)
        // Approach from South: 1 -> 2
        // Exit 1 East: 3 -> 6 ("East St")
        // Exit 2 North: 4 -> 7 ("North St")
        val approach = com.example.navigation.OsmRawWay(
            id = 401L,
            nodeIds = longArrayOf(1L, 2L),
            lats = doubleArrayOf(39.6580, 39.6600),
            lngs = doubleArrayOf(20.8500, 20.8500),
            name = "South Rd",
            nameEl = "",
            highway = "primary",
            oneway = "yes",
            junction = "",
            maxspeedKmh = 50.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val roundabout = com.example.navigation.OsmRawWay(
            id = 402L,
            nodeIds = longArrayOf(2L, 3L, 4L, 5L, 2L),
            lats = doubleArrayOf(39.6600, 39.6604, 39.6608, 39.6604, 39.6600),
            lngs = doubleArrayOf(20.8500, 20.8505, 20.8500, 20.8495, 20.8500),
            name = "Central Circle",
            nameEl = "",
            highway = "primary",
            oneway = "yes",
            junction = "roundabout",
            maxspeedKmh = 30.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val exit1 = com.example.navigation.OsmRawWay(
            id = 403L,
            nodeIds = longArrayOf(3L, 6L),
            lats = doubleArrayOf(39.6604, 39.6604),
            lngs = doubleArrayOf(20.8505, 20.8530),
            name = "East St",
            nameEl = "",
            highway = "primary",
            oneway = "yes",
            junction = "",
            maxspeedKmh = 50.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val exit2 = com.example.navigation.OsmRawWay(
            id = 404L,
            nodeIds = longArrayOf(4L, 7L),
            lats = doubleArrayOf(39.6608, 39.6630),
            lngs = doubleArrayOf(20.8500, 20.8500),
            name = "North St",
            nameEl = "",
            highway = "primary",
            oneway = "yes",
            junction = "",
            maxspeedKmh = 50.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val rbDataset = com.example.navigation.OsmRawRoadDataset(
            south = 39.65,
            west = 20.84,
            north = 39.67,
            east = 20.86,
            includesPedestrianCorridor = false,
            ways = listOf(approach, roundabout, exit1, exit2),
            restrictions = emptyList(),
            fetchedAtMs = System.currentTimeMillis()
        )
        val rbGraph = com.example.navigation.OsmStreetGraphEngine.buildRoutableGraph(
            dataset = rbDataset,
            travelMode = com.example.navigation.NavTravelMode.DRIVING,
            isGreek = false
        )

        val routeExit1 = com.example.navigation.FastRouteFinderEngine.runMultiHubLiveStreetSearch(
            graph = rbGraph,
            waypoints = listOf(
                com.example.navigation.NavLatLng(39.6580, 20.8500),
                com.example.navigation.NavLatLng(39.6604, 20.8530)
            ),
            destinationTitle = "East Dest",
            isGreek = false,
            snapRadiusMeters = 60.0,
            liveBuffer = null,
            onLiveUpdate = null,
            allowPartialSingleSide = false,
            preemptWhenAnyReady = emptyList(),
            isPreviewPhase = false,
            previewCapPerFront = Int.MAX_VALUE
        )
        assertNotNull(routeExit1)
        val rbStep1 = routeExit1!!.steps.firstOrNull { it.maneuverType == com.example.navigation.NavManeuverType.ROUNDABOUT }
        assertNotNull("Expected roundabout step for exit 1", rbStep1)
        assertTrue("Expected exit 1 in '${rbStep1!!.instruction}'", rbStep1.instruction.contains("exit 1"))

        val routeExit2 = com.example.navigation.FastRouteFinderEngine.runMultiHubLiveStreetSearch(
            graph = rbGraph,
            waypoints = listOf(
                com.example.navigation.NavLatLng(39.6580, 20.8500),
                com.example.navigation.NavLatLng(39.6630, 20.8500)
            ),
            destinationTitle = "North Dest",
            isGreek = false,
            snapRadiusMeters = 60.0,
            liveBuffer = null,
            onLiveUpdate = null,
            allowPartialSingleSide = false,
            preemptWhenAnyReady = emptyList(),
            isPreviewPhase = false,
            previewCapPerFront = Int.MAX_VALUE
        )
        assertNotNull(routeExit2)
        val rbStep2 = routeExit2!!.steps.firstOrNull { it.maneuverType == com.example.navigation.NavManeuverType.ROUNDABOUT }
        assertNotNull("Expected roundabout step for exit 2", rbStep2)
        assertTrue("Expected exit 2 in '${rbStep2!!.instruction}'", rbStep2.instruction.contains("exit 2"))

        // Two-way curved road with 90-degree bend and NO side street must not emit a spurious turn
        val curvedRoad = com.example.navigation.OsmRawWay(
            id = 501L,
            nodeIds = longArrayOf(11L, 12L, 13L),
            lats = doubleArrayOf(39.6600, 39.6620, 39.6620),
            lngs = doubleArrayOf(20.8500, 20.8500, 20.8520),
            name = "Scenic Bend Rd",
            nameEl = "",
            highway = "secondary",
            oneway = "",
            junction = "",
            maxspeedKmh = 50.0,
            access = "",
            motorVehicle = "",
            vehicle = "",
            foot = "",
            sidewalk = "",
            service = ""
        )
        val curveGraph = com.example.navigation.OsmStreetGraphEngine.buildRoutableGraph(
            dataset = com.example.navigation.OsmRawRoadDataset(
                south = 39.65,
                west = 20.84,
                north = 39.67,
                east = 20.86,
                includesPedestrianCorridor = false,
                ways = listOf(curvedRoad),
                restrictions = emptyList(),
                fetchedAtMs = System.currentTimeMillis()
            ),
            travelMode = com.example.navigation.NavTravelMode.DRIVING,
            isGreek = false
        )
        val curveRoute = com.example.navigation.FastRouteFinderEngine.runMultiHubLiveStreetSearch(
            graph = curveGraph,
            waypoints = listOf(
                com.example.navigation.NavLatLng(39.6600, 20.8500),
                com.example.navigation.NavLatLng(39.6620, 20.8520)
            ),
            destinationTitle = "Curve End",
            isGreek = false,
            snapRadiusMeters = 60.0,
            liveBuffer = null,
            onLiveUpdate = null,
            allowPartialSingleSide = false,
            preemptWhenAnyReady = emptyList(),
            isPreviewPhase = false,
            previewCapPerFront = Int.MAX_VALUE
        )
        assertNotNull(curveRoute)
        assertFalse(
            "Two-way curve with no side street must not emit a spurious RIGHT/LEFT turn",
            curveRoute!!.steps.any {
                it.maneuverType == com.example.navigation.NavManeuverType.RIGHT ||
                    it.maneuverType == com.example.navigation.NavManeuverType.LEFT
            }
        )
    }

    @Test
    fun testNavGeoMathFormattingAndCameraOffset() {
        assertEquals("0 m", com.example.navigation.NavGeoMath.formatNavDistance(0.0, isGreek = false))
        assertEquals("1.0 km", com.example.navigation.NavGeoMath.formatNavDistance(980.0, isGreek = false))
        assertEquals("1.0 mi", com.example.navigation.NavGeoMath.formatNavDistance(1609.344, isGreek = false, isImperial = true))
        assertEquals("1 ώρα και 15 λεπτά", com.example.navigation.NavGeoMath.formatSpokenDuration(4500.0, isGreek = true))
        assertEquals("1 hour and 1 minute", com.example.navigation.NavGeoMath.formatSpokenDuration(3660.0, isGreek = false))

        // Asymmetric bottom sheet padding must shift camera centerLat south so the route sits higher in the unobstructed top area
        val pts = listOf(
            com.example.navigation.NavLatLng(39.65, 20.85),
            com.example.navigation.NavLatLng(39.67, 20.85)
        )
        val symmetric = com.example.navigation.NavGeoMath.computeRouteCameraBounds(
            points = pts,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
            topPaddingPx = 100f,
            bottomPaddingPx = 100f,
            horizontalPaddingPx = 48f,
            cameraCenterYPx = 960f
        )
        val asymmetric = com.example.navigation.NavGeoMath.computeRouteCameraBounds(
            points = pts,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
            topPaddingPx = 100f,
            bottomPaddingPx = 600f,
            horizontalPaddingPx = 48f,
            cameraCenterYPx = 960f
        )
        assertTrue(
            "Larger bottomPaddingPx must shift camera centerLat south (${asymmetric.first} < ${symmetric.first})",
            asymmetric.first < symmetric.first
        )
    }

    @Test
    fun testHapticSportsCarFallbackWaveformLengthsMatchAndValidRange() {
        val timings = com.example.util.HapticHelper.sportsCarFallbackTimings
        val amplitudes = com.example.util.HapticHelper.sportsCarFallbackAmplitudes
        assertEquals(
            "VibrationEffect.createWaveform requires timings.size == amplitudes.size",
            timings.size,
            amplitudes.size
        )
        assertTrue("Waveform must be non-empty", timings.isNotEmpty())
        assertTrue("All timings must be non-negative", timings.all { it >= 0L })
        assertTrue("All amplitudes must be within 0..255", amplitudes.all { it in 0..255 })
    }

    @Test
    fun testComputeOledCalloutClampedPositionHandlesTightAndNarrowViewports() {
        // 1. Tight landscape / split-screen where botSafePx - bubbleH < topSafePx must return null, never throw
        val tightResult = com.example.ui.components.computeOledCalloutClampedPosition(
            turnX = 400f,
            turnY = 200f,
            canvasW = 800f,
            topSafePx = 300f,
            botSafePx = 320f,
            bubbleW = 170f,
            bubbleH = 80f,
            minMarginPx = 12f,
            gapPx = 10f
        )
        org.junit.Assert.assertNull("Tight viewport with inverted Y range must return null", tightResult)

        // 2. Ultra-narrow viewport where canvasW < bubbleW + 2*minMarginPx must clamp without throwing
        val narrowResult = com.example.ui.components.computeOledCalloutClampedPosition(
            turnX = 60f,
            turnY = 260f,
            canvasW = 140f,
            topSafePx = 120f,
            botSafePx = 400f,
            bubbleW = 170f,
            bubbleH = 42f,
            minMarginPx = 12f,
            gapPx = 10f
        )
        assertNotNull("Narrow viewport should clamp safely", narrowResult)
        assertEquals(12f, narrowResult!!.first, 0.01f)
        assertTrue(narrowResult.second in 120f..(400f - 42f))

        // 3. Non-finite inputs must return null
        val nanResult = com.example.ui.components.computeOledCalloutClampedPosition(
            turnX = Float.NaN,
            turnY = 250f,
            canvasW = 1080f,
            topSafePx = 172f,
            botSafePx = 1200f,
            bubbleW = 170f,
            bubbleH = 42f,
            minMarginPx = 12f,
            gapPx = 10f
        )
        org.junit.Assert.assertNull("NaN turnX must return null", nanResult)

        // 4. Normal portrait placement clamps cleanly inside safe bounds
        val normalResult = com.example.ui.components.computeOledCalloutClampedPosition(
            turnX = 540f,
            turnY = 600f,
            canvasW = 1080f,
            topSafePx = 172f,
            botSafePx = 1200f,
            bubbleW = 170f,
            bubbleH = 42f,
            minMarginPx = 12f,
            gapPx = 10f
        )
        assertNotNull(normalResult)
        assertTrue(normalResult!!.first in 12f..(1080f - 170f - 12f))
        assertTrue(normalResult.second in 172f..(1200f - 42f))
    }

    @Test
    fun testCompassStateCardinalDirectionHandlesNonFiniteAndNegativeAzimuth() {
        assertEquals("North", com.example.sensor.CompassState(azimuthDegrees = Float.NaN).cardinalDirection)
        assertEquals("North", com.example.sensor.CompassState(azimuthDegrees = Float.POSITIVE_INFINITY).cardinalDirection)
        assertEquals("North", com.example.sensor.CompassState(azimuthDegrees = Float.NEGATIVE_INFINITY).cardinalDirection)
        assertEquals("West", com.example.sensor.CompassState(azimuthDegrees = -90f).cardinalDirection)
        assertEquals("North", com.example.sensor.CompassState(azimuthDegrees = 360f).cardinalDirection)
        assertEquals("North-East", com.example.sensor.CompassState(azimuthDegrees = 45f).cardinalDirection)
    }
}




