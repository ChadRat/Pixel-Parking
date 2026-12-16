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
}
