package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Pixel Parking", appName)
  }

  @Test
  fun `test walking detection tied to android activity api`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences(com.example.geofence.GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)

    // 1. Initial / idle state: user is NOT walking
    prefs.edit()
      .putBoolean(com.example.geofence.GeofenceManager.KEY_IS_CURRENTLY_WALKING, false)
      .remove(com.example.geofence.GeofenceManager.KEY_LAST_WALKING_ACTIVITY_TIME)
      .putInt(com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_TYPE, com.google.android.gms.location.DetectedActivity.STILL)
      .commit()
    org.junit.Assert.assertFalse(
      "Should not be walking when Activity API has not detected walking",
      com.example.geofence.GeofenceManager.isWalkingAccordingToActivityApi(context)
    )

    // 2. User is driving in car (IN_VEHICLE): must NOT be considered walking
    prefs.edit()
      .putBoolean(com.example.geofence.GeofenceManager.KEY_IS_CURRENTLY_WALKING, false)
      .putInt(com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_TYPE, com.google.android.gms.location.DetectedActivity.IN_VEHICLE)
      .commit()
    org.junit.Assert.assertFalse(
      "Should not be walking when Activity API detects IN_VEHICLE",
      com.example.geofence.GeofenceManager.isWalkingAccordingToActivityApi(context)
    )

    // 3. Android Activity API confirms WALKING
    prefs.edit()
      .putBoolean(com.example.geofence.GeofenceManager.KEY_IS_CURRENTLY_WALKING, true)
      .putLong(com.example.geofence.GeofenceManager.KEY_LAST_WALKING_ACTIVITY_TIME, System.currentTimeMillis())
      .putInt(com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_TYPE, com.google.android.gms.location.DetectedActivity.WALKING)
      .commit()
    org.junit.Assert.assertTrue(
      "Must be walking when Android Activity API confirms WALKING",
      com.example.geofence.GeofenceManager.isWalkingAccordingToActivityApi(context)
    )

    // 4. Android Activity API confirms ON_FOOT
    prefs.edit()
      .putInt(com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_TYPE, com.google.android.gms.location.DetectedActivity.ON_FOOT)
      .commit()
    org.junit.Assert.assertTrue(
      "Must be walking when Android Activity API confirms ON_FOOT",
      com.example.geofence.GeofenceManager.isWalkingAccordingToActivityApi(context)
    )

    // 5. Activity API walking detection staleness (> 90s)
    prefs.edit()
      .putBoolean(com.example.geofence.GeofenceManager.KEY_IS_CURRENTLY_WALKING, false)
      .putLong(com.example.geofence.GeofenceManager.KEY_LAST_WALKING_ACTIVITY_TIME, System.currentTimeMillis() - 120_000L)
      .commit()
    org.junit.Assert.assertFalse(
      "Stale walking detection (> 90s) should not count as active walking",
      com.example.geofence.GeofenceManager.isWalkingAccordingToActivityApi(context)
    )
  }

  @Test
  fun `test safeguard requires android activity api walking`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences(com.example.geofence.GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)

    val carLat = 37.7749
    val carLng = -122.4194

    prefs.edit()
      .putFloat(com.example.geofence.GeofenceManager.KEY_CAR_STOP_LAT, carLat.toFloat())
      .putFloat(com.example.geofence.GeofenceManager.KEY_CAR_STOP_LNG, carLng.toFloat())
      .putLong(com.example.geofence.GeofenceManager.KEY_CAR_STOP_TIME, System.currentTimeMillis())
      .commit()

    // 1. Without Activity API confirming walking, safeguard MUST reject to prevent misfire
    prefs.edit()
      .putBoolean(com.example.geofence.GeofenceManager.KEY_IS_CURRENTLY_WALKING, false)
      .remove(com.example.geofence.GeofenceManager.KEY_LAST_WALKING_ACTIVITY_TIME)
      .putInt(com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_TYPE, com.google.android.gms.location.DetectedActivity.IN_VEHICLE)
      .commit()

    val rejected = com.example.geofence.GeofenceManager.verifyPassengerDropOffSafeguard(context, carLat, carLng)
    org.junit.Assert.assertFalse("Safeguard MUST reject when Activity API does NOT report walking", rejected)

    // 2. With Android Activity API confirming walking, safeguard MUST approve
    prefs.edit()
      .putBoolean(com.example.geofence.GeofenceManager.KEY_IS_CURRENTLY_WALKING, true)
      .putLong(com.example.geofence.GeofenceManager.KEY_LAST_WALKING_ACTIVITY_TIME, System.currentTimeMillis())
      .putInt(com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_TYPE, com.google.android.gms.location.DetectedActivity.WALKING)
      .commit()

    val approved = com.example.geofence.GeofenceManager.verifyPassengerDropOffSafeguard(context, carLat, carLng)
    org.junit.Assert.assertTrue("Safeguard MUST approve when Android Activity API confirms user is walking", approved)
  }

  @Test
  fun `test bluetooth connect and disconnect event classification`() {
    org.junit.Assert.assertTrue(
      com.example.receiver.BluetoothDisconnectReceiver.isProfileConnectionEvent(
        android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED
      )
    )
    org.junit.Assert.assertTrue(
      com.example.receiver.BluetoothDisconnectReceiver.isProfileDisconnectionEvent(
        android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED
      )
    )
    org.junit.Assert.assertTrue(
      com.example.receiver.BluetoothDisconnectReceiver.isProfileDisconnectionEvent(
        action = android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
        profileState = android.bluetooth.BluetoothProfile.STATE_DISCONNECTED
      )
    )
    org.junit.Assert.assertFalse(
      com.example.receiver.BluetoothDisconnectReceiver.isProfileDisconnectionEvent(
        action = android.bluetooth.BluetoothDevice.ACTION_BOND_STATE_CHANGED
      )
    )
    org.junit.Assert.assertTrue(
      com.example.util.BluetoothDeviceHelper.isCarDevice(name = "Toyota Auris Audio")
    )
    org.junit.Assert.assertFalse(
      com.example.util.BluetoothDeviceHelper.isCarDevice(name = "Pixel Buds Pro")
    )
  }

  @Test
  fun `test walk away locked stop is not wiped by delayed pre-stop driving fix`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences(com.example.geofence.GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    val stopLat = 40.6322
    val stopLng = 22.9548

    val ed = prefs.edit()
      .putBoolean(com.example.geofence.GeofenceManager.KEY_GEOFENCE_ENABLED, true)
      .putBoolean(com.example.geofence.GeofenceManager.KEY_CAR_STOP_LOCKED, true)
      .putBoolean(com.example.geofence.GeofenceManager.KEY_IS_MOVING_IN_CAR, false)
      .putLong(com.example.geofence.GeofenceManager.KEY_CAR_STOP_TIME, now)
    com.example.geofence.GeofenceManager.putExactCoordinate(ed, com.example.geofence.GeofenceManager.KEY_CAR_STOP_LAT, stopLat)
    com.example.geofence.GeofenceManager.putExactCoordinate(ed, com.example.geofence.GeofenceManager.KEY_CAR_STOP_LNG, stopLng)
    ed.commit()

    // Delayed pre-stop driving fix (captured 5s before stop) MUST NOT wipe the locked stop
    com.example.geofence.GeofenceManager.recordCarLocation(
      context = context,
      latitude = 40.6310,
      longitude = 22.9530,
      accuracy = 8f,
      speedMps = 9.5f,
      fixTimestamp = now - 5_000L
    )

    org.junit.Assert.assertTrue(
      "Locked car stop must remain intact when a delayed pre-stop driving fix arrives",
      prefs.getBoolean(com.example.geofence.GeofenceManager.KEY_CAR_STOP_LOCKED, false)
    )
    assertEquals(
      stopLat,
      com.example.geofence.GeofenceManager.getExactCoordinate(prefs, com.example.geofence.GeofenceManager.KEY_CAR_STOP_LAT, 0.0),
      0.0001
    )
  }

  @Test
  fun `test underground entrance tracker buffers outdoor fix and resolves on blackout`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.sensor.UndergroundEntranceTracker.clearAllSessionData(context)
    val now = System.currentTimeMillis()

    com.example.sensor.UndergroundEntranceTracker.onLocationSample(
      context = context,
      latitude = 40.6335,
      longitude = 22.9555,
      altitude = 35.0,
      accuracy = 7.5f,
      speedMps = 4.0f,
      bearingDeg = 90f,
      timestamp = now - 4_000L
    )

    val resolved = com.example.sensor.UndergroundEntranceTracker.resolveUndergroundEntranceForParking(
      context = context,
      currentLoc = null,
      referenceSpotTimestamp = 0L
    )
    org.junit.Assert.assertTrue("Underground blackout must resolve using cached outdoor breadcrumb", resolved.isUnderground)
    assertEquals(40.6335, resolved.latitude, 0.0005)
    assertEquals(22.9555, resolved.longitude, 0.0005)
  }

  @Test
  fun `test persisted location preserves exact 64-bit double precision`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val exactLat = 40.63223456789
    val exactLng = -122.41941234567
    val exactAlt = 54.321
    val loc = android.location.Location("gps").apply {
      latitude = exactLat
      longitude = exactLng
      altitude = exactAlt
      accuracy = 4.5f
      time = System.currentTimeMillis()
    }
    try {
      com.example.sensor.LocationHelper.persistLocation(context, loc)
      val restored = com.example.sensor.LocationHelper.getPersistedLocation(context)
      org.junit.Assert.assertNotNull(restored)
      assertEquals(exactLat, restored!!.latitude, 1e-10)
      assertEquals(exactLng, restored.longitude, 1e-10)
      assertEquals(exactAlt, restored.altitude, 1e-6)
    } finally {
      com.example.sensor.LocationHelper.lastKnownLocation = null
    }
  }

  @Test
  fun `test walk away safeguard ignores pre-stop driving speed but rejects fresh post-stop driving speed`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences(com.example.geofence.GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    val stopTime = now - 5_000L
    val carLat = 40.6322
    val carLng = 22.9548

    val ed = prefs.edit()
      .putLong(com.example.geofence.GeofenceManager.KEY_CAR_STOP_TIME, stopTime)
      .putBoolean(com.example.geofence.GeofenceManager.KEY_IS_CURRENTLY_WALKING, true)
      .putLong(com.example.geofence.GeofenceManager.KEY_LAST_WALKING_ACTIVITY_TIME, now)
      .putInt(com.example.geofence.GeofenceManager.KEY_LAST_DETECTED_ACTIVITY_TYPE, com.google.android.gms.location.DetectedActivity.WALKING)
    com.example.geofence.GeofenceManager.putExactCoordinate(ed, com.example.geofence.GeofenceManager.KEY_CAR_STOP_LAT, carLat)
    com.example.geofence.GeofenceManager.putExactCoordinate(ed, com.example.geofence.GeofenceManager.KEY_CAR_STOP_LNG, carLng)
    ed.commit()

    try {
      // 1. Pre-stop fix (recorded 3s BEFORE stop while pulling into spot at 6.0 m/s) MUST NOT reject walk-away
      com.example.sensor.LocationHelper.lastKnownLocation = android.location.Location("gps").apply {
        latitude = carLat
        longitude = carLng
        accuracy = 8f
        speed = 6.0f
        time = stopTime - 3_000L
      }
      org.junit.Assert.assertTrue(
        "Pre-stop driving fix must not reject a confirmed walk-away after stopping",
        com.example.geofence.GeofenceManager.verifyPassengerDropOffSafeguard(
          context = context,
          resolvedLat = carLat,
          resolvedLng = carLng,
          walkingConfirmedAtTrigger = true
        )
      )

      // 2. Fresh post-stop live fix (recorded 3s AFTER stop at 6.0 m/s) MUST reject false trigger
      com.example.sensor.LocationHelper.lastKnownLocation = android.location.Location("gps").apply {
        latitude = carLat
        longitude = carLng
        accuracy = 8f
        speed = 6.0f
        time = stopTime + 3_000L
      }
      org.junit.Assert.assertFalse(
        "Fresh post-stop live driving fix must reject false trigger",
        com.example.geofence.GeofenceManager.verifyPassengerDropOffSafeguard(
          context = context,
          resolvedLat = carLat,
          resolvedLng = carLng,
          walkingConfirmedAtTrigger = true
        )
      )
    } finally {
      com.example.sensor.LocationHelper.lastKnownLocation = null
    }
  }

  @Test
  fun `test underground entrance tracker tolerates gnss clock skew`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.sensor.UndergroundEntranceTracker.clearAllSessionData(context)
    val now = System.currentTimeMillis()

    // GNSS UTC timestamp 2 seconds ahead of system wall clock
    com.example.sensor.UndergroundEntranceTracker.onLocationSample(
      context = context,
      latitude = 37.9838,
      longitude = 23.7275,
      altitude = 70.0,
      accuracy = 6.5f,
      speedMps = 3.5f,
      bearingDeg = 180f,
      timestamp = now + 2_000L
    )

    val best = com.example.sensor.UndergroundEntranceTracker.getBestEntranceFix(context)
    org.junit.Assert.assertNotNull("GNSS fix slightly ahead of wall clock must not be dropped", best)
    assertEquals(37.9838, best!!.latitude, 0.0005)
    assertEquals(23.7275, best.longitude, 0.0005)
  }

  @Test
  fun `test backup and restore preserves vehicle type and realistic badge swap prefs`() = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val badgePrefs = app.getSharedPreferences("pixel_parking_badge_prefs", Context.MODE_PRIVATE)
    val mainPrefs = app.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)

    com.example.ui.model.VehicleTypePrefs.saveVehicleType(app, com.example.ui.model.VehicleType.BOTH)
    badgePrefs.edit()
      .putBoolean("realistic_top_right_polo", true)
      .putBoolean("realistic_bottom_left_corolla", true)
      .putBoolean("realistic_bottom_right_hyundai", false)
      .commit()

    val (json, exportSummary) = com.example.util.BackupRestoreManager.createBackupJson(app, app.repository)
    org.junit.Assert.assertTrue("Backup export should succeed", exportSummary.success)

    // Wipe preferences to simulate a clean install / different device before restore
    mainPrefs.edit().clear().commit()
    badgePrefs.edit().clear().commit()
    assertEquals(com.example.ui.model.VehicleType.CAR, com.example.ui.model.VehicleTypePrefs.getVehicleType(app))
    org.junit.Assert.assertFalse(badgePrefs.getBoolean("realistic_top_right_polo", false))

    val restoreSummary = com.example.util.BackupRestoreManager.importBackupFromJson(app, app.repository, json)
    org.junit.Assert.assertTrue("Backup restore should succeed: ${restoreSummary.message}", restoreSummary.success)
    assertEquals(com.example.ui.model.VehicleType.BOTH, com.example.ui.model.VehicleTypePrefs.getVehicleType(app))
    org.junit.Assert.assertTrue(badgePrefs.getBoolean("realistic_top_right_polo", false))
    org.junit.Assert.assertTrue(badgePrefs.getBoolean("realistic_bottom_left_corolla", false))
    org.junit.Assert.assertFalse(badgePrefs.getBoolean("realistic_bottom_right_hyundai", true))
  }

  @Test
  fun `test reloadSettingsFromPreferences reloads vehicle type and downgrades realistic style for motorcycle`() {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val mainPrefs = app.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)

    // Start in CAR + REALISTIC
    com.example.ui.model.VehicleTypePrefs.saveVehicleType(app, com.example.ui.model.VehicleType.CAR)
    mainPrefs.edit()
      .putString("car_badge_style", com.example.ui.components.CarBadgeStyle.REALISTIC.name)
      .commit()

    val viewModel = com.example.ui.viewmodel.ParkingViewModel(app)
    assertEquals(com.example.ui.model.VehicleType.CAR, viewModel.vehicleType.value)
    assertEquals(com.example.ui.components.CarBadgeStyle.REALISTIC, viewModel.carBadgeStyle.value)

    // Simulate backup import changing preferences to MOTORCYCLE + REALISTIC
    com.example.ui.model.VehicleTypePrefs.saveVehicleType(app, com.example.ui.model.VehicleType.MOTORCYCLE)
    mainPrefs.edit()
      .putString("car_badge_style", com.example.ui.components.CarBadgeStyle.REALISTIC.name)
      .commit()

    viewModel.reloadSettingsFromPreferences()

    assertEquals(com.example.ui.model.VehicleType.MOTORCYCLE, viewModel.vehicleType.value)
    assertEquals(com.example.ui.components.CarBadgeStyle.MATERIAL, viewModel.carBadgeStyle.value)
  }

  @Test
  fun `test backup merge avoids primary key collision and remaps pinned spot ids`() = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val mainPrefs = app.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)
    app.repository.clearHistory(emptyList())
    mainPrefs.edit().clear().commit()

    // 1. Seed a spot on Device A (id = 1) and pin it, then export backup JSON
    val spotAId = app.repository.saveNewParkingSpot(
      com.example.data.entity.ParkingSpot(
        latitude = 37.9838,
        longitude = 23.7275,
        spotName = "Athens Garage",
        timestamp = 1_700_000_000_000L,
        isActive = true
      )
    )
    mainPrefs.edit()
      .putStringSet("pinned_spot_ids", setOf(spotAId.toString()))
      .putFloat("max_dist_spot_$spotAId", 240f)
      .commit()
    val (backupJson, exportSummary) = com.example.util.BackupRestoreManager.createBackupJson(app, app.repository)
    org.junit.Assert.assertTrue(exportSummary.success)

    // 2. Simulate Device B having a completely different spot that ALSO received primary key id = spotAId
    app.repository.clearHistory(emptyList())
    val spotBId = app.repository.saveNewParkingSpot(
      com.example.data.entity.ParkingSpot(
        latitude = 40.6322,
        longitude = 22.9548,
        spotName = "Thessaloniki Lot",
        timestamp = 1_710_000_000_000L,
        isActive = true
      )
    )
    mainPrefs.edit()
      .putStringSet("pinned_spot_ids", setOf(spotBId.toString()))
      .commit()

    // 3. Merge Device A's backup into Device B
    val restoreSummary = com.example.util.BackupRestoreManager.importBackupFromJson(
      context = app,
      repository = app.repository,
      jsonString = backupJson,
      mergeHistory = true
    )
    org.junit.Assert.assertTrue("Merge restore should succeed: ${restoreSummary.message}", restoreSummary.success)

    val allSpots = app.repository.getAllSpotsDirect()
    assertEquals("Both Device A and Device B spots must be preserved without PK overwrite", 2, allSpots.size)
    val mergedAthens = allSpots.firstOrNull { it.spotName == "Athens Garage" }
    val existingThess = allSpots.firstOrNull { it.spotName == "Thessaloniki Lot" }
    org.junit.Assert.assertNotNull(mergedAthens)
    org.junit.Assert.assertNotNull(existingThess)
    org.junit.Assert.assertNotEquals(mergedAthens!!.id, existingThess!!.id)

    val pinnedAfterMerge = mainPrefs.getStringSet("pinned_spot_ids", emptySet()).orEmpty()
    org.junit.Assert.assertTrue("Existing pinned spot must remain pinned", pinnedAfterMerge.contains(existingThess.id.toString()))
    org.junit.Assert.assertTrue("Merged pinned spot must be remapped to its new ID", pinnedAfterMerge.contains(mergedAthens.id.toString()))
    assertEquals(240f, mainPrefs.getFloat("max_dist_spot_${mergedAthens.id}", 0f), 0.1f)
  }

  @Test
  fun `test corrupted backup json does not clobber existing preferences`() = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val mainPrefs = app.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)
    mainPrefs.edit().putString("theme_mode", "DARK").commit()

    // Malformed backup where preferences appear BEFORE a truncated/corrupted parkingSpots section
    val corruptedJson = """
      {
        "backupFormat": "PIXEL_PARKING_BACKUP",
        "preferences": {
          "pixel_parking_prefs": {
            "theme_mode": { "type": "string", "value": "LIGHT" }
          }
        },
        "parkingSpots": [ { "latitude": 37.98, "longitude":
    """.trimIndent()

    val result = com.example.util.BackupRestoreManager.importBackupFromJson(app, app.repository, corruptedJson)
    org.junit.Assert.assertFalse("Corrupted JSON must fail restore", result.success)
    assertEquals(
      "Existing SharedPreferences must remain untouched when backup JSON is corrupted",
      "DARK",
      mainPrefs.getString("theme_mode", null)
    )
  }

  @Test
  fun `test alarm and timer receivers broadcast internal actions instead of looping on manifest actions`() {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val shadowApp = org.robolectric.Shadows.shadowOf(app)
    shadowApp.clearBroadcastIntents()

    val dismissReceiver = com.example.receiver.ParkingAlarmDismissReceiver()
    dismissReceiver.onReceive(app, android.content.Intent(com.example.receiver.ParkingAlarmDismissReceiver.ACTION_DISMISS_ALARM))
    val dismissBroadcasts = shadowApp.broadcastIntents
    assertEquals(1, dismissBroadcasts.size)
    assertEquals(
      com.example.receiver.ParkingAlarmDismissReceiver.ACTION_INTERNAL_DISMISS_ALARM,
      dismissBroadcasts.first().action
    )
    org.junit.Assert.assertNotEquals(
      com.example.receiver.ParkingAlarmDismissReceiver.ACTION_DISMISS_ALARM,
      dismissBroadcasts.first().action
    )

    shadowApp.clearBroadcastIntents()
    val resumeReceiver = com.example.receiver.ParkingTimerActionReceiver()
    resumeReceiver.onReceive(app, android.content.Intent(com.example.receiver.ParkingTimerActionReceiver.ACTION_RESUME_TIMER))
    val resumeBroadcasts = shadowApp.broadcastIntents
    assertEquals(1, resumeBroadcasts.size)
    assertEquals(
      com.example.receiver.ParkingTimerActionReceiver.ACTION_INTERNAL_RESUME_TIMER,
      resumeBroadcasts.first().action
    )
    org.junit.Assert.assertNotEquals(
      com.example.receiver.ParkingTimerActionReceiver.ACTION_RESUME_TIMER,
      resumeBroadcasts.first().action
    )
  }

  @Test
  fun `test parking timer preserves zero off reminders and persists running timer across restart`() {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val mainPrefs = app.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)
    mainPrefs.edit().clear().commit()

    val vm1 = com.example.ui.viewmodel.ParkingViewModel(app)
    vm1.setTimerReminders(listOf(0, 15, 0))
    vm1.setTimerDuration(1800L)
    org.junit.Assert.assertTrue(vm1.startParkingTimer())
    assertEquals(listOf(0, 15, 0), vm1.timerRemindersMinutes.value)

    // Simulate process/ViewModel restart
    val vm2 = com.example.ui.viewmodel.ParkingViewModel(app)
    assertEquals(
      "Disabled 0-minute reminder slots must persist across restart",
      listOf(0, 15, 0),
      vm2.timerRemindersMinutes.value
    )
    org.junit.Assert.assertTrue("Running parking timer must restore across restart", vm2.timerIsRunning.value)
    org.junit.Assert.assertTrue(
      "Restored remaining seconds must be close to 1800s",
      vm2.timerRemainingSeconds.value in 1790L..1800L
    )

    // Clean up timer & alarms
    vm2.resetTimerToZero()
    org.junit.Assert.assertFalse(vm2.timerIsRunning.value)
    assertEquals(0L, vm2.timerRemainingSeconds.value)
  }

  @Test
  fun `test antipodal distance calculation never returns NaN`() {
    val dist = com.example.sensor.LocationHelper.calculateDistanceMeters(
      lat1 = 0.0,
      lng1 = 0.0,
      lat2 = 0.0,
      lng2 = 180.0
    )
    org.junit.Assert.assertTrue("Antipodal distance must be finite", dist.isFinite())
    org.junit.Assert.assertTrue("Antipodal distance must be ~20,000 km", dist > 19_900_000f)
  }

  @Test
  fun `test CoordinateParser parses geo URI with percent-encoded multi-word label`() {
    val parsed = com.example.util.CoordinateParser.parse(
      "geo:37.9838,23.7275?q=37.9838,23.7275(Syntagma%20Square)"
    )
    org.junit.Assert.assertNotNull("geo: URI with encoded label must parse", parsed)
    assertEquals(37.9838, parsed!!.latitude, 0.0001)
    assertEquals(23.7275, parsed.longitude, 0.0001)
    assertEquals("Syntagma Square", parsed.label)
  }

  @Test
  fun `test UpdateManager selectPhoneApkDownloadUrl excludes wear and non-apk assets`() {
    val assets = org.json.JSONArray().apply {
      put(org.json.JSONObject().apply {
        put("name", "checksums.sha256")
        put("browser_download_url", "https://github.com/ChadRat/Pixel-Parking/releases/download/v1.0/checksums.sha256")
      })
      put(org.json.JSONObject().apply {
        put("name", "pixel-parking-wear-release.apk")
        put("browser_download_url", "https://github.com/ChadRat/Pixel-Parking/releases/download/v1.0/pixel-parking-wear-release.apk")
      })
      put(org.json.JSONObject().apply {
        put("name", "pixel-parking-app-release.apk")
        put("browser_download_url", "https://github.com/ChadRat/Pixel-Parking/releases/download/v1.0/pixel-parking-app-release.apk")
      })
    }
    assertEquals(
      "https://github.com/ChadRat/Pixel-Parking/releases/download/v1.0/pixel-parking-app-release.apk",
      com.example.util.UpdateManager.selectPhoneApkDownloadUrl(assets)
    )

    // Release with only Wear APK + zip must return empty string (never install Wear APK or zip on phone)
    val wearOnlyAssets = org.json.JSONArray().apply {
      put(org.json.JSONObject().apply {
        put("name", "pixel-parking-wear.apk")
        put("browser_download_url", "https://github.com/ChadRat/Pixel-Parking/releases/download/v1.0/pixel-parking-wear.apk")
      })
      put(org.json.JSONObject().apply {
        put("name", "source.zip")
        put("browser_download_url", "https://github.com/ChadRat/Pixel-Parking/releases/download/v1.0/source.zip")
      })
    }
    assertEquals("", com.example.util.UpdateManager.selectPhoneApkDownloadUrl(wearOnlyAssets))
  }

  @Test
  fun `test BluetoothDeviceHelper returns null when BT off and uses cache safely on main thread`() {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val btManager = app.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
    val adapter = btManager?.adapter
    if (adapter != null) {
      org.robolectric.Shadows.shadowOf(adapter).setEnabled(false)
      val bonded = com.example.util.BluetoothDeviceHelper.getSystemBondedDevices(app)
      org.junit.Assert.assertNull("Disabled Bluetooth adapter must return null instead of empty list", bonded)
    }

    // Update monitored cache and verify main-thread call does not throw Room main-thread exception
    com.example.util.BluetoothDeviceHelper.updateMonitoredDevicesCache(app, listOf("11:22:33:44:55:66"))
    val cached = com.example.util.BluetoothDeviceHelper.getCachedMonitoredAddresses(app)
    assertEquals(setOf("11:22:33:44:55:66"), cached)
    val connected = com.example.util.BluetoothDeviceHelper.isAnyCarBluetoothConnected(app)
    org.junit.Assert.assertFalse(connected)
  }

  @Test
  fun `test SpotPhotoStorage deletes unreferenced photos and cleans up failed camera temp file`(): Unit = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val photosDir = java.io.File(app.filesDir, "spot_photos").apply { mkdirs() }
    val keptFile = java.io.File(photosDir, "kept_test.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
    val orphanFile = java.io.File(photosDir, "orphan_test.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
    val explicitDeleteFile = java.io.File(photosDir, "explicit_delete.jpg").apply { writeBytes(byteArrayOf(7, 8, 9)) }

    com.example.util.SpotPhotoStorage.deletePhotoFiles(
      app,
      listOf(android.net.Uri.fromFile(explicitDeleteFile).toString())
    )
    org.junit.Assert.assertFalse("Explicitly deleted photo file must be removed", explicitDeleteFile.exists())
    org.junit.Assert.assertTrue("Unrelated photo file must remain", keptFile.exists())

    com.example.util.SpotPhotoStorage.cleanupOrphanedPhotos(
      app,
      listOf(android.net.Uri.fromFile(keptFile).toString())
    )
    org.junit.Assert.assertTrue("Referenced photo file must remain after orphan cleanup", keptFile.exists())
    org.junit.Assert.assertFalse("Orphaned photo file must be deleted", orphanFile.exists())

    // 0-byte temp file must still be deleted in finally block
    val emptyTemp = java.io.File(app.cacheDir, "empty_camera_temp.jpg").apply { createNewFile() }
    org.junit.Assert.assertTrue(emptyTemp.exists())
    val persisted = com.example.util.SpotPhotoStorage.persistPhotoFromCameraFile(app, emptyTemp)
    org.junit.Assert.assertNull(persisted)
    org.junit.Assert.assertFalse("Empty temp camera file must be deleted in finally", emptyTemp.exists())

    keptFile.delete()
    Unit
  }

  @Test
  fun `test WhatsNewManager stays seen across English and Greek language switch`() {
    val app = ApplicationProvider.getApplicationContext<AutoParkApplication>()
    val mainPrefs = app.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)
    mainPrefs.edit().putString("app_language", com.example.ui.i18n.AppLanguage.ENGLISH.name).commit()
    com.example.util.WhatsNewManager.resetToDefaultMessage(app)
    com.example.util.WhatsNewManager.resetSeenState(app)

    val enMsg = com.example.util.WhatsNewManager.getActiveMessage(
      app,
      com.example.ui.i18n.getAppStrings(com.example.ui.i18n.AppLanguage.ENGLISH)
    )
    com.example.util.WhatsNewManager.markMessageSeen(app, enMsg)
    org.junit.Assert.assertFalse(com.example.util.WhatsNewManager.hasMessageChanged(app))

    // Switch language to Greek — canonical release note did NOT change, so hasMessageChanged must stay false
    mainPrefs.edit().putString("app_language", com.example.ui.i18n.AppLanguage.GREEK.name).commit()
    org.junit.Assert.assertFalse(
      "Switching app language must not cause What's New to reappear",
      com.example.util.WhatsNewManager.hasMessageChanged(app)
    )
  }

  @Test
  fun testComputeLiveNavigationStateGuardsEtaAndOffRouteHysteresis() {
    // 10 km straight highway east along lat 39.6600 (lng 20.8000 -> 20.9168, ~10,000 m, 360 s @ 100 km/h)
    val start = com.example.navigation.NavLatLng(39.6600, 20.8000)
    val mid = com.example.navigation.NavLatLng(39.6600, 20.8584)
    val end = com.example.navigation.NavLatLng(39.6600, 20.9168)
    val poly = listOf(start, mid, end)
    val cumDist = com.example.navigation.NavGeoMath.cumulativeDistances(poly)
    val totalDist = cumDist.last()
    val route = com.example.navigation.ComputedRoute(
      origin = start,
      destination = end,
      destinationTitle = "Highway Exit",
      travelMode = com.example.navigation.NavTravelMode.DRIVING,
      polylinePoints = poly,
      steps = listOf(
        com.example.navigation.NavStep(
          instruction = "Head east",
          streetName = "A2 Highway",
          maneuverType = com.example.navigation.NavManeuverType.DEPART,
          distanceMeters = totalDist * 0.5,
          durationSeconds = 180.0,
          maneuverPoint = start,
          startPolylineIndex = 0
        ),
        com.example.navigation.NavStep(
          instruction = "Turn right",
          streetName = "Exit Ramp",
          maneuverType = com.example.navigation.NavManeuverType.RIGHT,
          distanceMeters = totalDist * 0.5,
          durationSeconds = 180.0,
          maneuverPoint = mid,
          startPolylineIndex = 1
        ),
        com.example.navigation.NavStep(
          instruction = "Arrive at Highway Exit",
          streetName = "Highway Exit",
          maneuverType = com.example.navigation.NavManeuverType.ARRIVE,
          distanceMeters = 0.0,
          durationSeconds = 0.0,
          maneuverPoint = end,
          startPolylineIndex = 2
        )
      ),
      totalDistanceMeters = totalDist,
      totalDurationSeconds = 360.0,
      exploredSegments = emptyList()
    )

    fun loc(lat: Double, lng: Double, accuracy: Float = 6f, speed: Float = 27f, bearing: Float = 90f): android.location.Location {
      return android.location.Location("test").apply {
        latitude = lat
        longitude = lng
        this.accuracy = accuracy
        this.speed = speed
        this.bearing = bearing
      }
    }

    // 1. Halfway along 100 km/h highway -> ETA must be ~180 s (NOT inflated to > 400 s by urban speed cap)
    val halfState = com.example.navigation.NavGeoMath.computeLiveNavigationState(
      location = loc(39.6600, 20.8584),
      compassAzimuthDeg = 90f,
      route = route,
      cumDist = cumDist,
      previousState = com.example.navigation.LiveNavigationState()
    )
    org.junit.Assert.assertTrue(
      "Highway remainingDurationSeconds (${halfState.remainingDurationSeconds}s) should be ~180s",
      halfState.remainingDurationSeconds in 160.0..200.0
    )
    org.junit.Assert.assertFalse("Should not be arrived at halfway", halfState.hasArrived)

    // 2. False-arrival guard: passing 160 m north of destination (remainingDist ~ 0, crossTrack ~ 160 m) must NOT arrive
    val parallelPass = com.example.navigation.NavGeoMath.computeLiveNavigationState(
      location = loc(39.6615, 20.9168),
      compassAzimuthDeg = 90f,
      route = route,
      cumDist = cumDist,
      previousState = halfState
    )
    org.junit.Assert.assertFalse("Passing 160m away from destination must NOT trigger arrival", parallelPass.hasArrived)

    // 3. Monotonic step guard: after advancing past mid (+30m -> step 2), a 15m backward GPS jitter keeps step 2
    val pastMid = com.example.navigation.NavGeoMath.computeLiveNavigationState(
      location = loc(39.6600, 20.8588),
      compassAzimuthDeg = 90f,
      route = route,
      cumDist = cumDist,
      previousState = halfState
    )
    assertEquals(2, pastMid.currentStepIndex)
    val minorBackwardJitter = com.example.navigation.NavGeoMath.computeLiveNavigationState(
      location = loc(39.6600, 20.8586),
      compassAzimuthDeg = 90f,
      route = route,
      cumDist = cumDist,
      previousState = pastMid
    )
    assertEquals("Minor backward GPS jitter must not revert completed step", 2, minorBackwardJitter.currentStepIndex)

    // 4. Off-route accuracy gate + 3-consecutive-sample hysteresis + polylineSnapPoint stays on route
    val noisyOffRoute = com.example.navigation.NavGeoMath.computeLiveNavigationState(
      location = loc(39.6612, 20.8300, accuracy = 85f),
      compassAzimuthDeg = 90f,
      route = route,
      cumDist = cumDist,
      previousState = com.example.navigation.LiveNavigationState()
    )
    org.junit.Assert.assertFalse("Inaccurate (>35m) GPS fix must not trigger off-route", noisyOffRoute.isOffRoute)
    assertEquals(0, noisyOffRoute.consecutiveOffRouteSamples)

    val off1 = com.example.navigation.NavGeoMath.computeLiveNavigationState(
      location = loc(39.6610, 20.8300, accuracy = 8f),
      compassAzimuthDeg = 90f,
      route = route,
      cumDist = cumDist,
      previousState = noisyOffRoute
    )
    org.junit.Assert.assertFalse("1st off-route sample should not reroute yet", off1.isOffRoute)
    assertEquals(1, off1.consecutiveOffRouteSamples)
    assertEquals("polylineSnapPoint must remain on route polyline", 39.6600, off1.polylineSnapPoint!!.lat, 0.0001)

    val off2 = com.example.navigation.NavGeoMath.computeLiveNavigationState(
      location = loc(39.6610, 20.8310, accuracy = 8f),
      compassAzimuthDeg = 90f,
      route = route,
      cumDist = cumDist,
      previousState = off1
    )
    org.junit.Assert.assertFalse("2nd off-route sample should not reroute yet", off2.isOffRoute)
    assertEquals(2, off2.consecutiveOffRouteSamples)

    val off3 = com.example.navigation.NavGeoMath.computeLiveNavigationState(
      location = loc(39.6610, 20.8320, accuracy = 8f),
      compassAzimuthDeg = 90f,
      route = route,
      cumDist = cumDist,
      previousState = off2
    )
    org.junit.Assert.assertTrue("3rd consecutive accurate off-route sample must trigger off-route", off3.isOffRoute)
    assertEquals(3, off3.consecutiveOffRouteSamples)
  }

  @Test
  fun testParseOsrmJsonHandlesMissingDurationWalkingClampAndLoops() {
    // 1. Missing duration field falls back cleanly (never Double.MAX_VALUE)
    val missingDurJson = """
      {
        "code": "Ok",
        "routes": [{
          "distance": 1000.0,
          "geometry": {
            "type": "LineString",
            "coordinates": [[20.8500, 39.6600], [20.8550, 39.6600], [20.8600, 39.6600]]
          },
          "legs": [{
            "steps": [{
              "name": "Main St",
              "distance": 1000.0,
              "maneuver": { "type": "depart", "location": [20.8500, 39.6600] }
            }]
          }]
        }]
      }
    """.trimIndent()
    val parsedDriving = com.example.navigation.FastRouteFinderEngine.parseOsrmJson(
      jsonBody = missingDurJson,
      travelMode = com.example.navigation.NavTravelMode.DRIVING,
      isGreek = false
    )
    org.junit.Assert.assertNotNull(parsedDriving)
    org.junit.Assert.assertTrue(
      "Fallback duration (${parsedDriving!!.durationSeconds}) must be finite and realistic",
      parsedDriving.durationSeconds.isFinite() && parsedDriving.durationSeconds in 20.0..500.0
    )

    // 2. Walking duration clamp scales step durations proportionally AND looping geometry advances step indices monotonically
    val walkingLoopJson = """
      {
        "code": "Ok",
        "routes": [{
          "distance": 1000.0,
          "duration": 100.0,
          "geometry": {
            "type": "LineString",
            "coordinates": [
              [20.8500, 39.6600],
              [20.8520, 39.6600],
              [20.8520, 39.6620],
              [20.8500, 39.6620],
              [20.8500, 39.6601]
            ]
          },
          "legs": [{
            "steps": [
              {
                "name": "South Leg",
                "distance": 500.0,
                "duration": 50.0,
                "maneuver": { "type": "depart", "location": [20.8500, 39.6600] }
              },
              {
                "name": "East Leg",
                "distance": 500.0,
                "duration": 50.0,
                "maneuver": { "type": "turn", "modifier": "left", "location": [20.8520, 39.6600] }
              },
              {
                "name": "Loop End",
                "distance": 0.0,
                "duration": 0.0,
                "maneuver": { "type": "arrive", "location": [20.8500, 39.6601] }
              }
            ]
          }]
        }]
      }
    """.trimIndent()
    val parsedWalking = com.example.navigation.FastRouteFinderEngine.parseOsrmJson(
      jsonBody = walkingLoopJson,
      travelMode = com.example.navigation.NavTravelMode.WALKING,
      isGreek = false
    )
    org.junit.Assert.assertNotNull(parsedWalking)
    org.junit.Assert.assertTrue(
      "Walking 1000m must clamp unrealistic 100s duration to >= 700s (got ${parsedWalking!!.durationSeconds})",
      parsedWalking.durationSeconds >= 700.0
    )
    val sumStepDur = parsedWalking.steps.sumOf { it.durationSeconds }
    assertEquals(
      "Scaled step durations should match clamped total walking duration",
      parsedWalking.durationSeconds,
      sumStepDur,
      2.0
    )
    assertEquals(
      "First depart step must match start of loop (index 0), not tail (index 4)",
      0,
      parsedWalking.steps[0].startPolylineIndex
    )
    org.junit.Assert.assertTrue(
      "Second step index must strictly follow first step",
      parsedWalking.steps[1].startPolylineIndex in 1..2
    )
  }

  @Test
  fun `test navigation voice guide lazy init queue sync callback retry and mute safety`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sampleRoute = com.example.navigation.ComputedRoute(
      origin = com.example.navigation.NavLatLng(39.6600, 20.8500),
      destination = com.example.navigation.NavLatLng(39.6650, 20.8550),
      destinationTitle = "Egnatia 12",
      travelMode = com.example.navigation.NavTravelMode.DRIVING,
      polylinePoints = listOf(
        com.example.navigation.NavLatLng(39.6600, 20.8500),
        com.example.navigation.NavLatLng(39.6650, 20.8550)
      ),
      steps = listOf(
        com.example.navigation.NavStep(
          instruction = "Turn right onto Main Street",
          streetName = "Main Street",
          distanceMeters = 120.0,
          durationSeconds = 20.0,
          maneuverType = com.example.navigation.NavManeuverType.RIGHT,
          maneuverPoint = com.example.navigation.NavLatLng(39.6620, 20.8520),
          startPolylineIndex = 0
        )
      ),
      totalDistanceMeters = 450.0,
      totalDurationSeconds = 90.0,
      exploredSegments = emptyList()
    )
    val progressState = com.example.navigation.LiveNavigationState(
      currentStepIndex = 0,
      distanceToNextTurnMeters = 100.0,
      remainingDistanceMeters = 400.0,
      remainingDurationSeconds = 80.0
    )

    // 1. Lazy init must NOT construct TextToSpeech while muted; pre-init queue must keep BOTH start & progress
    var factoryCalls = 0
    val spokenTexts = mutableListOf<String>()
    var capturedListener: android.speech.tts.TextToSpeech.OnInitListener? = null
    var speakReturnCode = android.speech.tts.TextToSpeech.SUCCESS

    class FakeTts(ctx: Context) : android.speech.tts.TextToSpeech(ctx, null) {
      var shutdownCalled = false
      override fun setLanguage(loc: java.util.Locale?): Int = LANG_AVAILABLE
      override fun setSpeechRate(speechRate: Float): Int = SUCCESS
      override fun setPitch(pitch: Float): Int = SUCCESS
      override fun setAudioAttributes(audioAttributes: android.media.AudioAttributes?): Int = SUCCESS
      override fun setOnUtteranceProgressListener(listener: android.speech.tts.UtteranceProgressListener?): Int = SUCCESS
      override fun speak(text: CharSequence?, queueMode: Int, params: android.os.Bundle?, utteranceId: String?): Int {
        if (text != null) spokenTexts.add(text.toString())
        return speakReturnCode
      }
      override fun stop(): Int = SUCCESS
      override fun shutdown() { shutdownCalled = true }
    }

    val guide = com.example.navigation.NavigationVoiceGuide(
      context = context,
      initialGreek = false,
      ttsFactory = { ctx, listener ->
        factoryCalls++
        capturedListener = listener
        FakeTts(ctx)
      }
    )

    // Default muted: announceStart must not spin up TTS
    guide.announceStart(sampleRoute)
    assertEquals("Muted guide must not lazily instantiate TTS", 0, factoryCalls)

    // Unmute -> queue both announceStart and announceProgress before async onInit finishes
    guide.isMuted = false
    guide.announceStart(sampleRoute)
    guide.announceProgress(sampleRoute, progressState)
    assertEquals("Only one TTS engine should be initializing", 1, factoryCalls)
    assertEquals("Nothing should speak before onInit(SUCCESS)", 0, spokenTexts.size)

    capturedListener!!.onInit(android.speech.tts.TextToSpeech.SUCCESS)
    assertEquals(
      "Both queued announceStart and announceProgress utterances must flush in order",
      2,
      spokenTexts.size
    )
    guide.shutdown()

    // 2. Synchronous OnInitListener firing INSIDE constructor must flush queued utterance immediately
    val syncSpoken = mutableListOf<String>()
    val syncGuide = com.example.navigation.NavigationVoiceGuide(
      context = context,
      initialGreek = false,
      ttsFactory = { ctx, listener ->
        val fake = object : android.speech.tts.TextToSpeech(ctx, null) {
          override fun setLanguage(loc: java.util.Locale?): Int = LANG_AVAILABLE
          override fun setSpeechRate(speechRate: Float): Int = SUCCESS
          override fun setPitch(pitch: Float): Int = SUCCESS
          override fun setAudioAttributes(audioAttributes: android.media.AudioAttributes?): Int = SUCCESS
          override fun setOnUtteranceProgressListener(l: android.speech.tts.UtteranceProgressListener?): Int = SUCCESS
          override fun speak(text: CharSequence?, queueMode: Int, params: android.os.Bundle?, utteranceId: String?): Int {
            if (text != null) syncSpoken.add(text.toString())
            return SUCCESS
          }
          override fun stop(): Int = SUCCESS
          override fun shutdown() {}
        }
        listener.onInit(android.speech.tts.TextToSpeech.SUCCESS)
        fake
      }
    )
    syncGuide.isMuted = false
    syncGuide.announceStart(sampleRoute)
    assertEquals("Synchronous onInit inside constructor must speak queued start prompt", 1, syncSpoken.size)
    syncGuide.shutdown()

    // 3. Init failure must tear down failed engine, unmark pending keys, and allow subsequent retry to succeed
    var retryCalls = 0
    val retrySpoken = mutableListOf<String>()
    var firstEngineShutdown = false
    val retryGuide = com.example.navigation.NavigationVoiceGuide(
      context = context,
      initialGreek = false,
      ttsFactory = { ctx, listener ->
        retryCalls++
        val attempt = retryCalls
        val fake = object : android.speech.tts.TextToSpeech(ctx, null) {
          override fun setLanguage(loc: java.util.Locale?): Int = LANG_AVAILABLE
          override fun setSpeechRate(speechRate: Float): Int = SUCCESS
          override fun setPitch(pitch: Float): Int = SUCCESS
          override fun setAudioAttributes(audioAttributes: android.media.AudioAttributes?): Int = SUCCESS
          override fun setOnUtteranceProgressListener(l: android.speech.tts.UtteranceProgressListener?): Int = SUCCESS
          override fun speak(text: CharSequence?, queueMode: Int, params: android.os.Bundle?, utteranceId: String?): Int {
            if (text != null) retrySpoken.add(text.toString())
            return SUCCESS
          }
          override fun stop(): Int = SUCCESS
          override fun shutdown() {
            if (attempt == 1) firstEngineShutdown = true
          }
        }
        listener.onInit(
          if (attempt == 1) android.speech.tts.TextToSpeech.ERROR
          else android.speech.tts.TextToSpeech.SUCCESS
        )
        fake
      }
    )
    retryGuide.isMuted = false
    retryGuide.announceStart(sampleRoute)
    org.junit.Assert.assertTrue("Failed TTS engine must be shut down on init error", firstEngineShutdown)
    assertEquals("Nothing should speak when first init fails", 0, retrySpoken.size)

    // Retry same announcement — key must have been unmarked on failure so it speaks on retry!
    retryGuide.announceStart(sampleRoute)
    assertEquals("Second attempt must construct a fresh TTS engine", 2, retryCalls)
    assertEquals("Retry after init failure must speak unmarked start announcement", 1, retrySpoken.size)
    retryGuide.shutdown()

    // 4. Muting while init is pending must unmark pending keys so unmuting later still speaks
    val muteSpoken = mutableListOf<String>()
    var muteListener: android.speech.tts.TextToSpeech.OnInitListener? = null
    val muteGuide = com.example.navigation.NavigationVoiceGuide(
      context = context,
      initialGreek = false,
      ttsFactory = { ctx, listener ->
        muteListener = listener
        object : android.speech.tts.TextToSpeech(ctx, null) {
          override fun setLanguage(loc: java.util.Locale?): Int = LANG_AVAILABLE
          override fun setSpeechRate(speechRate: Float): Int = SUCCESS
          override fun setPitch(pitch: Float): Int = SUCCESS
          override fun setAudioAttributes(audioAttributes: android.media.AudioAttributes?): Int = SUCCESS
          override fun setOnUtteranceProgressListener(l: android.speech.tts.UtteranceProgressListener?): Int = SUCCESS
          override fun speak(text: CharSequence?, queueMode: Int, params: android.os.Bundle?, utteranceId: String?): Int {
            if (text != null) muteSpoken.add(text.toString())
            return SUCCESS
          }
          override fun stop(): Int = SUCCESS
          override fun shutdown() {}
        }
      }
    )
    muteGuide.isMuted = false
    muteGuide.announceStart(sampleRoute)
    muteGuide.isMuted = true
    muteListener!!.onInit(android.speech.tts.TextToSpeech.SUCCESS)
    assertEquals("Muted guide must not flush cancelled pending utterances", 0, muteSpoken.size)
    muteGuide.isMuted = false
    muteGuide.announceStart(sampleRoute)
    assertEquals("Unmuting later must allow previously cancelled key to speak", 1, muteSpoken.size)
    muteGuide.shutdown()

    // 5. speak() returning ERROR must not crash or throw
    speakReturnCode = android.speech.tts.TextToSpeech.ERROR
    val errGuide = com.example.navigation.NavigationVoiceGuide(
      context = context,
      initialGreek = false,
      ttsFactory = { ctx, listener ->
        val fake = FakeTts(ctx)
        listener.onInit(android.speech.tts.TextToSpeech.SUCCESS)
        fake
      }
    )
    errGuide.isMuted = false
    errGuide.announceStart(sampleRoute)
    errGuide.shutdown()
  }

  @Test
  fun `test compass sensor manager non-finite smoothing and repeated null target bearing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = com.example.sensor.CompassSensorManager(context)

    // Non-finite inputs must terminate immediately (no infinite while loop) and return finite outputs
    assertEquals(0f, manager.normalizeAngleDifference(Float.NaN), 0.001f)
    assertEquals(0f, manager.normalizeAngleDifference(Float.POSITIVE_INFINITY), 0.001f)
    assertEquals(0f, manager.normalizeAngleDifference(Float.NEGATIVE_INFINITY), 0.001f)
    assertEquals(-90f, manager.normalizeAngleDifference(270f), 0.001f)
    assertEquals(90f, manager.normalizeAngleDifference(-270f), 0.001f)

    org.junit.Assert.assertTrue(manager.smoothAngle(Float.NaN, 90f, 0.2f).isFinite())
    org.junit.Assert.assertTrue(manager.smoothAngle(45f, Float.NaN, 0.2f).isFinite())
    org.junit.Assert.assertTrue(manager.smoothAngle(Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 0.2f).isFinite())
    val smoothedWrap = manager.smoothAngle(355f, 5f, 0.5f)
    assertEquals(0f, smoothedWrap, 0.1f)

    // Repeated setTargetBearing(null) calls must be idempotent and safe
    manager.setTargetBearing(120f)
    manager.setTargetBearing(null)
    manager.setTargetBearing(null)
    manager.setTargetBearing(Float.NaN)
    manager.stopListening()
  }

  @Test
  fun `test metaball liquid glass cache safely rejects non-finite coordinates`() {
    val cache = com.example.ui.components.MetaballLiquidGlassEffectCache()
    val res1 = cache.getOrCreate(
      widthPx = Float.NaN,
      heightPx = 100f,
      density = 3f,
      isDark = false,
      highlightTint = androidx.compose.ui.graphics.Color.White,
      glassTint = androidx.compose.ui.graphics.Color.Transparent,
      glassTintAlpha = 0f,
      c0x = 50f, c0y = 50f, hw0 = 20f, hh0 = 20f, r0 = 20f,
      c1x = 80f, c1y = 50f, hw1 = 20f, hh1 = 20f, r1 = 20f,
      smoothK = 12f
    )
    org.junit.Assert.assertNull(res1)
    org.junit.Assert.assertFalse(cache.hasActiveEffect)

    val res2 = cache.getOrCreate(
      widthPx = 200f,
      heightPx = 100f,
      density = 3f,
      isDark = false,
      highlightTint = androidx.compose.ui.graphics.Color.White,
      glassTint = androidx.compose.ui.graphics.Color.Transparent,
      glassTintAlpha = Float.NaN,
      c0x = Float.POSITIVE_INFINITY, c0y = 50f, hw0 = 20f, hh0 = 20f, r0 = 20f,
      c1x = Float.NaN, c1y = 50f, hw1 = 20f, hh1 = 20f, r1 = 20f,
      smoothK = Float.POSITIVE_INFINITY
    )
    org.junit.Assert.assertNull(res2)
    org.junit.Assert.assertFalse(cache.hasActiveEffect)
  }

  @Test
  fun `test high zoom vector engine cap and order roads preserves major roads`() {
    val dummyLats = doubleArrayOf(39.66, 39.661)
    val dummyLngs = doubleArrayOf(20.85, 20.851)
    fun mkRoad(cls: com.example.ui.screens.VectorRoadClass, idx: Int) =
      com.example.ui.screens.VectorRoadWay(
        lats = dummyLats,
        lngs = dummyLngs,
        roadClass = cls,
        name = "${cls.name}_$idx",
        nameEl = null,
        nameEn = null,
        onewayDir = 0
      )

    val denseCityRoads = buildList {
      repeat(300) { add(mkRoad(com.example.ui.screens.VectorRoadClass.FOOTPATH, it)) }
      repeat(2) { add(mkRoad(com.example.ui.screens.VectorRoadClass.TERTIARY, it)) }
      repeat(3) { add(mkRoad(com.example.ui.screens.VectorRoadClass.SECONDARY, it)) }
      repeat(5) { add(mkRoad(com.example.ui.screens.VectorRoadClass.MOTORWAY_PRIMARY, it)) }
    }

    val visible = com.example.ui.screens.HighZoomVectorEngine.capAndOrderRoadsForRender(
      roads = denseCityRoads,
      maxCap = 260
    )

    assertEquals(260, visible.size)
    assertEquals(
      "All 5 MOTORWAY_PRIMARY roads must survive capping in dense cities",
      5,
      visible.count { it.roadClass == com.example.ui.screens.VectorRoadClass.MOTORWAY_PRIMARY }
    )
    assertEquals(
      "All 3 SECONDARY roads must survive capping",
      3,
      visible.count { it.roadClass == com.example.ui.screens.VectorRoadClass.SECONDARY }
    )
    assertEquals(
      "All 2 TERTIARY roads must survive capping",
      2,
      visible.count { it.roadClass == com.example.ui.screens.VectorRoadClass.TERTIARY }
    )
    for (i in 1 until visible.size) {
      val prevPri = com.example.ui.screens.HighZoomVectorEngine.roadRenderPriority(visible[i - 1].roadClass)
      val curPri = com.example.ui.screens.HighZoomVectorEngine.roadRenderPriority(visible[i].roadClass)
      org.junit.Assert.assertTrue(
        "Roads must be ordered ascending by render priority (index $i: $prevPri > $curPri)",
        prevPri <= curPri
      )
    }
  }
}


