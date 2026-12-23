package com.example.service

import android.Manifest
import android.content.pm.PackageManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.AutoParkApplication
import com.example.data.entity.ParkingSpot
import com.example.notification.ParkingNotificationHelper
import com.example.sensor.LocationHelper
import com.example.ui.i18n.getAppStrings
import com.example.ui.i18n.getSavedAppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QuickSaveTileService : TileService() {

    companion object {
        // Application-lifetime scope so closing the Quick Settings shade (TileService.onDestroy)
        // never cancels an in-flight GPS acquisition or Room DB write.
        private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onClick() {
        val appContext = applicationContext
        val application = appContext as AutoParkApplication
        val repository = application.repository
        val strings = appContext.getAppStrings()

        val isGreek = appContext.getSavedAppLanguage() == com.example.ui.i18n.AppLanguage.GREEK

        val hasLocationPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (!hasLocationPerm) {
            Toast.makeText(
                appContext,
                if (isGreek) "Απαιτείται άδεια τοποθεσίας για αποθήκευση θέσης" else "Location permission is required to save parking spot",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        // Show accurate in-progress feedback while acquiring fresh GPS
        Toast.makeText(appContext, strings.recordingGps, Toast.LENGTH_SHORT).show()
        qsTile?.let { tile ->
            tile.state = Tile.STATE_ACTIVE
            tile.updateTile()
        }

        saveScope.launch {
            val location = LocationHelper.getCurrentLocation(appContext, forceFresh = true)
                ?: LocationHelper.getLocationForAutoPark(appContext)
            if (location != null && (location.latitude != 0.0 || location.longitude != 0.0)) {
                val resolvedAddress = LocationHelper.getStreetNameOrCoordinates(
                    appContext,
                    location.latitude,
                    location.longitude
                )
                val spot = ParkingSpot(
                    spotName = strings.myParkedCar,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    altitude = location.altitude,
                    accuracyMeters = location.accuracy,
                    address = resolvedAddress,
                    timestamp = System.currentTimeMillis(),
                    isActive = true,
                    isAutoSaved = false,
                    bluetoothDeviceName = "Quick Settings Tile",
                    floorLevel = "",
                    note = ""
                )

                val savedId = repository.saveNewParkingSpot(spot)
                val savedSpot = spot.copy(id = savedId)
                try {
                    com.example.wear.WearDataLayerBridge.getInstance(appContext)
                        .syncParkingSpot(savedSpot)
                } catch (_: Throwable) {}
                ParkingNotificationHelper.showCarParkedNotification(appContext, savedSpot)

                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, strings.notificationParkingLocationSaved, Toast.LENGTH_SHORT).show()
                    try {
                        qsTile?.let { tile ->
                            tile.state = Tile.STATE_INACTIVE
                            tile.updateTile()
                        }
                    } catch (_: Throwable) {}
                }
            } else {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        appContext,
                        if (isGreek) "Αδυναμία λήψης σήματος GPS. Δοκιμάστε ξανά σε ανοιχτό χώρο." else "Unable to acquire GPS signal. Please try again outdoors.",
                        Toast.LENGTH_SHORT
                    ).show()
                    try {
                        qsTile?.let { tile ->
                            tile.state = Tile.STATE_INACTIVE
                            tile.updateTile()
                        }
                    } catch (_: Throwable) {}
                }
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile
        tile?.state = Tile.STATE_INACTIVE
        tile?.updateTile()
    }
}
