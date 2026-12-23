package com.example.wear

import android.location.Location
import android.util.Log
import com.example.AutoParkApplication
import com.example.data.database.AppDatabase
import com.example.data.entity.ParkingSpot
import com.example.data.repository.ParkingRepository
import com.example.sensor.LocationHelper
import com.example.service.ParkingRadarService
import com.example.service.WaypointHapticService
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.getAppStrings
import com.example.ui.i18n.getSavedAppLanguage
import com.google.android.gms.location.LocationServices
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await

class PhoneWearableListenerService : WearableListenerService() {

    private fun resolveRepository(): ParkingRepository {
        val db = AppDatabase.getDatabase(applicationContext)
        return (applicationContext as? AutoParkApplication)?.repository
            ?: ParkingRepository(db.parkingSpotDao(), db.bluetoothCarDeviceDao())
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        // Play Services already invokes onMessageReceived on a background Binder/handler thread.
        // Executing synchronously inside runBlocking and awaiting suspending sync ensures the service
        // stays bound until DB write and DataLayer sync complete.
        runBlocking(Dispatchers.IO) {
            try {
                when (messageEvent.path) {
                    WearDataLayerBridge.PATH_REQUEST_SYNC -> {
                        Log.d("PhoneWearableService", "Received sync request from Wear OS node: ${messageEvent.sourceNodeId}")
                        val repository = resolveRepository()
                        val activeSpot = repository.getActiveSpotDirect()
                        val bridge = WearDataLayerBridge.getInstance(applicationContext)
                        bridge.syncParkingSpotNow(activeSpot)
                        val prefs = applicationContext.getSharedPreferences("pixel_parking_prefs", android.content.Context.MODE_PRIVATE)
                        val crownOnRight = prefs.getBoolean("wear_crown_on_right", true)
                        bridge.syncCrownPositionNow(crownOnRight)
                    }

                    "/car_found", "/mark_found" -> {
                        Log.d("PhoneWearableService", "Received car found message from Wear OS node: ${messageEvent.sourceNodeId}")
                        val repository = resolveRepository()
                        repository.deactivateActiveSpot()
                        ParkingRadarService.stop(applicationContext)
                        WaypointHapticService.stopHapticService(applicationContext)
                        WearDataLayerBridge.getInstance(applicationContext).syncParkingSpotNow(null)
                    }

                    "/save_spot" -> {
                        Log.d("PhoneWearableService", "Received save spot message from Wear OS node: ${messageEvent.sourceNodeId}")
                        val repository = resolveRepository()
                        val strings = applicationContext.getAppStrings()
                        val isGreek = applicationContext.getSavedAppLanguage() == AppLanguage.GREEK
                        var lat = 0.0
                        var lng = 0.0
                        var alt = 0.0
                        var spotName = strings.myParkedCar
                        try {
                            val payload = String(messageEvent.data, Charsets.UTF_8)
                            if (payload.isNotBlank()) {
                                val parts = payload.split(",")
                                if (parts.size >= 2) {
                                    lat = parts[0].toDoubleOrNull() ?: 0.0
                                    lng = parts[1].toDoubleOrNull() ?: 0.0
                                }
                                if (parts.size >= 3) {
                                    alt = parts[2].toDoubleOrNull() ?: 0.0
                                }
                                if (parts.size >= 4 && parts[3].isNotBlank()) {
                                    val incomingName = parts[3].trim()
                                    if (!incomingName.equals("Saved Location", ignoreCase = true) &&
                                        !incomingName.equals("Car", ignoreCase = true)
                                    ) {
                                        spotName = incomingName
                                    }
                                }
                            }
                        } catch (_: Exception) {}

                        // Fallback to phone's fresh GPS location if watch coordinates were not available
                        if (lat == 0.0 && lng == 0.0) {
                            try {
                                val freshLoc = LocationHelper.getCurrentLocation(applicationContext, forceFresh = true)
                                    ?: LocationServices.getFusedLocationProviderClient(applicationContext).lastLocation.await()
                                if (freshLoc != null) {
                                    lat = freshLoc.latitude
                                    lng = freshLoc.longitude
                                    alt = freshLoc.altitude
                                }
                            } catch (_: Exception) {}
                        }

                        if (lat != 0.0 || lng != 0.0) {
                            val address = try {
                                LocationHelper.getAddressFromCoordinates(applicationContext, lat, lng)
                            } catch (_: Exception) {
                                null
                            } ?: if (isGreek) "Αποθήκευση από Ρολόι" else "Saved from Watch"
                            val newSpot = ParkingSpot(
                                latitude = lat,
                                longitude = lng,
                                altitude = alt,
                                spotName = spotName,
                                address = address,
                                timestamp = System.currentTimeMillis(),
                                isActive = true
                            )
                            val savedId = repository.saveNewParkingSpot(newSpot)
                            WearDataLayerBridge.getInstance(applicationContext).syncParkingSpotNow(newSpot.copy(id = savedId))
                        } else {
                            // Ensure watch stays consistent if neither watch nor phone could obtain a fix
                            WearDataLayerBridge.getInstance(applicationContext).syncParkingSpotNow(repository.getActiveSpotDirect())
                        }
                    }

                    "/restore_latest_spot", WearDataLayerBridge.PATH_RESTORE_LATEST_SPOT -> {
                        Log.d("PhoneWearableService", "Received restore latest spot request from Wear OS node: ${messageEvent.sourceNodeId}")
                        val repository = resolveRepository()
                        val mostRecentSpot = repository.getMostRecentSpotDirect()
                        if (mostRecentSpot != null) {
                            repository.setActiveSpot(mostRecentSpot.id)
                            val activeSpot = repository.getActiveSpotDirect()
                            WearDataLayerBridge.getInstance(applicationContext).syncParkingSpotNow(activeSpot)
                            Log.d("PhoneWearableService", "Restored latest parking spot #${mostRecentSpot.id} for Wear OS")
                        } else {
                            Log.d("PhoneWearableService", "No previous parking spot found in history to restore")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("PhoneWearableService", "Error handling Wear message ${messageEvent.path}: ${e.message}", e)
            }
        }
    }
}
