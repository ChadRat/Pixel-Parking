package com.PixelParking.wear.datalayer

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.google.android.gms.tasks.Tasks

data class WearParkingState(
    val hasActiveSpot: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitude: Double = 0.0,
    val spotName: String = "Car",
    val address: String = "",
    val timestamp: Long = 0L,
    val phoneDistanceMeters: Float? = null,
    val phoneRelativeAngle: Float? = null,
    val phoneDistanceCoveredProgress: Float? = null,
    val crownOnRight: Boolean = true,
    val lastSyncTime: Long = 0L
)

class WearParkingStateHolder private constructor(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("wear_parking_prefs", Context.MODE_PRIVATE)

    private val _parkingState = MutableStateFlow(loadFromPrefs())
    val parkingState: StateFlow<WearParkingState> = _parkingState.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "WearParkingState"
        private const val KEY_LAT_BITS = "latitude_bits"
        private const val KEY_LNG_BITS = "longitude_bits"
        private const val KEY_ALT_BITS = "altitude_bits"
        private const val KEY_LAST_LAT_BITS = "last_latitude_bits"
        private const val KEY_LAST_LNG_BITS = "last_longitude_bits"
        private const val KEY_LAST_ALT_BITS = "last_altitude_bits"
        private const val KEY_LAST_SPOT_NAME = "last_spot_name"
        private const val KEY_LAST_ADDRESS = "last_address"
        private const val KEY_LAST_TIMESTAMP = "last_timestamp"

        @Volatile
        private var INSTANCE: WearParkingStateHolder? = null

        fun getInstance(context: Context): WearParkingStateHolder {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WearParkingStateHolder(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun readDoublePref(bitsKey: String, legacyFloatKey: String? = null): Double {
        return if (prefs.contains(bitsKey)) {
            Double.fromBits(prefs.getLong(bitsKey, 0L)).takeIf { it.isFinite() } ?: 0.0
        } else if (legacyFloatKey != null && prefs.contains(legacyFloatKey)) {
            prefs.getFloat(legacyFloatKey, 0f).toDouble()
        } else {
            0.0
        }
    }

    private fun loadFromPrefs(): WearParkingState {
        val hasSpot = prefs.getBoolean("has_active_spot", false)
        val lat = readDoublePref(KEY_LAT_BITS, "latitude")
        val lng = readDoublePref(KEY_LNG_BITS, "longitude")
        val alt = readDoublePref(KEY_ALT_BITS)
        val name = prefs.getString("spot_name", "Car") ?: "Car"
        val address = prefs.getString("address", "") ?: ""
        val timestamp = prefs.getLong("timestamp", 0L)
        val crownRight = prefs.getBoolean("crown_on_right", true)
        return WearParkingState(
            hasActiveSpot = hasSpot,
            latitude = lat,
            longitude = lng,
            altitude = alt,
            spotName = name,
            address = address,
            timestamp = timestamp,
            crownOnRight = crownRight
        )
    }

    fun updateCrownPosition(crownOnRight: Boolean) {
        _parkingState.update { it.copy(crownOnRight = crownOnRight) }
        prefs.edit().putBoolean("crown_on_right", crownOnRight).apply()
        Log.d(TAG, "Updated crown position: crownOnRight=$crownOnRight")
    }

    fun updateSpot(
        hasActive: Boolean,
        latitude: Double,
        longitude: Double,
        altitude: Double,
        spotName: String,
        address: String,
        timestamp: Long,
        crownOnRight: Boolean? = null
    ) {
        if (crownOnRight != null) {
            prefs.edit().putBoolean("crown_on_right", crownOnRight).apply()
        }
        val now = System.currentTimeMillis()
        _parkingState.update { current ->
            val resolvedCrown = crownOnRight ?: prefs.getBoolean("crown_on_right", current.crownOnRight)
            WearParkingState(
                hasActiveSpot = hasActive,
                latitude = latitude,
                longitude = longitude,
                altitude = altitude,
                spotName = spotName,
                address = address,
                timestamp = timestamp,
                crownOnRight = resolvedCrown,
                lastSyncTime = now
            )
        }

        val editor = prefs.edit()
            .putBoolean("has_active_spot", hasActive)
            .putLong(KEY_LAT_BITS, latitude.toRawBits())
            .putLong(KEY_LNG_BITS, longitude.toRawBits())
            .putLong(KEY_ALT_BITS, altitude.toRawBits())
            .putFloat("latitude", latitude.toFloat())
            .putFloat("longitude", longitude.toFloat())
            .putString("spot_name", spotName)
            .putString("address", address)
            .putLong("timestamp", timestamp)

        // Preserve non-zero coordinates separately so offline double-tap restore works after markCarFound()
        if (hasActive && (latitude != 0.0 || longitude != 0.0)) {
            editor
                .putLong(KEY_LAST_LAT_BITS, latitude.toRawBits())
                .putLong(KEY_LAST_LNG_BITS, longitude.toRawBits())
                .putLong(KEY_LAST_ALT_BITS, altitude.toRawBits())
                .putString(KEY_LAST_SPOT_NAME, spotName)
                .putString(KEY_LAST_ADDRESS, address)
                .putLong(KEY_LAST_TIMESTAMP, timestamp)
        }
        editor.apply()

        Log.d(TAG, "Updated Wear parking state: hasSpot=$hasActive, lat=$latitude, lng=$longitude")
    }

    fun updatePhoneTelemetry(distanceMeters: Float, relativeAngle: Float, distanceCoveredProgress: Float? = null) {
        if (!distanceMeters.isFinite() || !relativeAngle.isFinite()) return
        val safeProgress = distanceCoveredProgress?.takeIf { it.isFinite() }
        _parkingState.update { current ->
            if (!current.hasActiveSpot) {
                current
            } else {
                current.copy(
                    phoneDistanceMeters = distanceMeters,
                    phoneRelativeAngle = relativeAngle,
                    phoneDistanceCoveredProgress = safeProgress
                )
            }
        }
    }

    /**
     * Marks the active parking spot as found and notifies connected companion nodes.
     */
    fun markCarFound() {
        updateSpot(
            hasActive = false,
            latitude = 0.0,
            longitude = 0.0,
            altitude = 0.0,
            spotName = "Car",
            address = "",
            timestamp = 0L
        )

        scope.launch {
            try {
                val nodeClient = Wearable.getNodeClient(context)
                val messageClient = Wearable.getMessageClient(context)
                val nodes = Tasks.await(nodeClient.connectedNodes)
                Log.d(TAG, "Sending car_found to connected nodes: ${nodes.size}")
                for (node in nodes) {
                    Tasks.await(messageClient.sendMessage(node.id, "/car_found", ByteArray(0)))
                    Log.d(TAG, "Sent /car_found to node ${node.id}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error sending car found message: ${e.message}", e)
            }
        }
    }

    /**
     * Manually saves current location on the watch and notifies connected companion nodes to start navigation.
     */
    fun saveCurrentSpot(
        latitude: Double,
        longitude: Double,
        altitude: Double = 0.0,
        spotName: String = "Car"
    ) {
        val timestamp = System.currentTimeMillis()
        // Only optimistically activate locally if the watch has a real GPS fix;
        // otherwise let the phone acquire a fresh fix and sync the real coordinates back.
        if (latitude != 0.0 || longitude != 0.0) {
            updateSpot(
                hasActive = true,
                latitude = latitude,
                longitude = longitude,
                altitude = altitude,
                spotName = spotName,
                address = "Saved from Watch",
                timestamp = timestamp
            )
        }

        scope.launch {
            try {
                val nodeClient = Wearable.getNodeClient(context)
                val messageClient = Wearable.getMessageClient(context)
                val payload = "$latitude,$longitude,$altitude,$spotName".toByteArray(Charsets.UTF_8)
                val nodes = Tasks.await(nodeClient.connectedNodes)
                Log.d(TAG, "Connected nodes: ${nodes.size}")
                for (node in nodes) {
                    Tasks.await(messageClient.sendMessage(node.id, "/save_spot", payload))
                    Log.d(TAG, "Sent /save_spot to node ${node.id}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error sending save spot message: ${e.message}", e)
            }
        }
    }

    /**
     * Requests the phone companion app to restore navigation to the latest saved parking location from history.
     */
    fun restoreLatestSpotFromHistory() {
        // Reactivate from preserved last-spot cache for instant offline UI response
        val lat = readDoublePref(KEY_LAST_LAT_BITS).takeIf { it != 0.0 } ?: readDoublePref(KEY_LAT_BITS, "latitude")
        val lng = readDoublePref(KEY_LAST_LNG_BITS).takeIf { it != 0.0 } ?: readDoublePref(KEY_LNG_BITS, "longitude")
        if (lat != 0.0 || lng != 0.0) {
            val alt = readDoublePref(KEY_LAST_ALT_BITS)
            val name = prefs.getString(KEY_LAST_SPOT_NAME, null) ?: prefs.getString("spot_name", "Car") ?: "Car"
            val address = prefs.getString(KEY_LAST_ADDRESS, null) ?: prefs.getString("address", "") ?: ""
            val timestamp = prefs.getLong(KEY_LAST_TIMESTAMP, 0L).takeIf { it > 0L } ?: prefs.getLong("timestamp", 0L)
            updateSpot(
                hasActive = true,
                latitude = lat,
                longitude = lng,
                altitude = alt,
                spotName = name,
                address = address,
                timestamp = timestamp
            )
        }

        scope.launch {
            try {
                val nodeClient = Wearable.getNodeClient(context)
                val messageClient = Wearable.getMessageClient(context)
                val nodes = Tasks.await(nodeClient.connectedNodes)
                Log.d(TAG, "Requesting /restore_latest_spot to ${nodes.size} companion nodes")
                for (node in nodes) {
                    Tasks.await(messageClient.sendMessage(node.id, "/restore_latest_spot", ByteArray(0)))
                    Log.d(TAG, "Sent /restore_latest_spot to node ${node.id}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error sending restore_latest_spot message: ${e.message}", e)
            }
        }
    }

    /**
     * Reads cached DataItems from local Play Services and asks connected phone nodes for fresh sync.
     */
    fun refreshFromDataLayer() {
        scope.launch {
            try {
                val dataClient = Wearable.getDataClient(context)
                dataClient.dataItems.addOnSuccessListener { buffer ->
                    try {
                        for (i in 0 until buffer.count) {
                            val item = buffer.get(i)
                            if (item.uri.path == "/parking_spot") {
                                val dataMap = DataMapItem.fromDataItem(item).dataMap
                                val hasSpot = dataMap.getBoolean("has_active_spot", false)
                                val lat = dataMap.getDouble("latitude", 0.0)
                                val lng = dataMap.getDouble("longitude", 0.0)
                                val alt = dataMap.getDouble("altitude", 0.0)
                                val name = dataMap.getString("spot_name", "Car") ?: "Car"
                                val address = dataMap.getString("address", "") ?: ""
                                val timestamp = dataMap.getLong("timestamp", 0L)
                                val crownOnRight = if (dataMap.containsKey("crown_on_right")) dataMap.getBoolean("crown_on_right") else null
                                updateSpot(hasSpot, lat, lng, alt, name, address, timestamp, crownOnRight)
                            } else if (item.uri.path == "/parking_config") {
                                val dataMap = DataMapItem.fromDataItem(item).dataMap
                                if (dataMap.containsKey("crown_on_right")) {
                                    val crownOnRight = dataMap.getBoolean("crown_on_right", true)
                                    updateCrownPosition(crownOnRight)
                                }
                            }
                        }
                    } finally {
                        buffer.release()
                    }
                }

                val nodeClient = Wearable.getNodeClient(context)
                nodeClient.connectedNodes.addOnSuccessListener { nodes ->
                    val messageClient = Wearable.getMessageClient(context)
                    for (node in nodes) {
                        messageClient.sendMessage(node.id, "/request_sync", ByteArray(0))
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Sync initialization note: ${e.message}")
            }
        }
    }
}
