package com.example.ui.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AutoParkApplication
import com.example.data.entity.BluetoothCarDevice
import com.example.data.entity.ParkingSpot
import com.example.data.entity.isBluetoothEntry
import com.example.data.entity.isGeofenceEntry
import com.example.data.entity.isUndergroundFallback
import com.example.data.repository.ParkingRepository
import com.example.notification.ParkingNotificationHelper
import com.example.sensor.BluetoothProximityManager
import com.example.sensor.BtProximityState
import com.example.sensor.BtSignalTier
import com.example.sensor.CompassSensorManager
import com.example.sensor.CompassState
import com.example.sensor.DeviceHardwareProfile
import com.example.sensor.DistanceUnit
import com.example.sensor.HapticPatternEvent
import com.example.sensor.HardwareSensorProfiler
import com.example.sensor.LocationHelper
import com.example.sensor.SunCalculator
import com.example.sensor.UndergroundEntranceTracker
import com.example.sensor.WaypointHapticMode
import com.example.service.ParkingRadarService
import com.example.service.WaypointHapticService
import com.example.ui.components.CarBadgeStyle
import com.example.ui.components.CapyVariant
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.getAppStrings
import com.example.ui.i18n.localizeFloor
import com.example.ui.i18n.localizeSpotName
import com.example.ui.theme.AppThemeMode
import com.example.util.BluetoothDeviceHelper
import com.example.util.CoordinateParser
import com.example.util.HapticHelper
import com.example.util.HapticProfile
import com.example.wear.WearDataLayerBridge
import com.google.android.gms.location.LocationCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppTab {
    DASHBOARD,
    COMPASS_RADAR,
    BLUETOOTH_AUTO,
    HISTORY,
    SETTINGS,
    DEVELOPER_OPTIONS,
    ABOUT
}

class ParkingViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ParkingRepository =
        (application as AutoParkApplication).repository

    private val compassSensorManager = CompassSensorManager(application)
    private val bluetoothProximityManager = BluetoothProximityManager(application, compassSensorManager)

    // Theme Mode: SYSTEM, LIGHT, DARK
    private val prefs = application.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        try {
            AppThemeMode.valueOf(prefs.getString("theme_mode", AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name)
        } catch (_: Exception) {
            AppThemeMode.SYSTEM
        }
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _oledMode = MutableStateFlow(prefs.getBoolean("oled_mode", false))
    val oledMode: StateFlow<Boolean> = _oledMode.asStateFlow()

    private val _autoSunTheme = MutableStateFlow(prefs.getBoolean("auto_sun_theme", false))
    val autoSunTheme: StateFlow<Boolean> = _autoSunTheme.asStateFlow()

    private val _isDaytime = MutableStateFlow(true)
    val isDaytime: StateFlow<Boolean> = _isDaytime.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()


    private val _carBadgeStyle = MutableStateFlow(
        try {
            val saved = CarBadgeStyle.valueOf(prefs.getString("car_badge_style", CarBadgeStyle.MATERIAL.name) ?: CarBadgeStyle.MATERIAL.name)
            val savedVehicleType = com.example.ui.model.VehicleTypePrefs.getVehicleType(application)
            if (saved == CarBadgeStyle.REALISTIC && !savedVehicleType.includesCar) {
                CarBadgeStyle.MATERIAL
            } else {
                saved
            }
        } catch (_: Exception) {
            CarBadgeStyle.MATERIAL
        }
    )
    val carBadgeStyle: StateFlow<CarBadgeStyle> = _carBadgeStyle.asStateFlow()

    private val _capyVariant = MutableStateFlow(
        try {
            CapyVariant.valueOf(prefs.getString("capy_variant", CapyVariant.BABY.name) ?: CapyVariant.BABY.name)
        } catch (_: Exception) {
            CapyVariant.BABY
        }
    )
    val capyVariant: StateFlow<CapyVariant> = _capyVariant.asStateFlow()

    private val _appLanguage = MutableStateFlow(
        try {
            val saved = prefs.getString("app_language", null)
            if (saved != null) {
                AppLanguage.valueOf(saved)
            } else {
                val sysLang = java.util.Locale.getDefault().language.lowercase()
                if (sysLang == "el" || sysLang == "gr") AppLanguage.GREEK else AppLanguage.ENGLISH
            }
        } catch (_: Exception) {
            AppLanguage.ENGLISH
        }
    )
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    private val _vehicleType = MutableStateFlow(
        com.example.ui.model.VehicleTypePrefs.getVehicleType(application)
    )
    val vehicleType: StateFlow<com.example.ui.model.VehicleType> = _vehicleType.asStateFlow()

    private val _showVehicleSelection = MutableStateFlow(
        !com.example.ui.model.VehicleTypePrefs.hasShownInitialPrompt(application)
    )
    val showVehicleSelection: StateFlow<Boolean> = _showVehicleSelection.asStateFlow()

    private val _isVehicleSelectionFirstTime = MutableStateFlow(
        !com.example.ui.model.VehicleTypePrefs.hasShownInitialPrompt(application)
    )
    val isVehicleSelectionFirstTime: StateFlow<Boolean> = _isVehicleSelectionFirstTime.asStateFlow()

    val currentStrings: AppStrings
        get() = getAppStrings(_appLanguage.value, _vehicleType.value)

    private val _distanceUnit = MutableStateFlow(
        try {
            DistanceUnit.valueOf(prefs.getString("distance_unit", DistanceUnit.METRIC.name) ?: DistanceUnit.METRIC.name)
        } catch (_: Exception) {
            DistanceUnit.METRIC
        }
    )
    val distanceUnit: StateFlow<DistanceUnit> = _distanceUnit.asStateFlow()

    private val _wearCrownOnRight = MutableStateFlow(prefs.getBoolean("wear_crown_on_right", true))
    val wearCrownOnRight: StateFlow<Boolean> = _wearCrownOnRight.asStateFlow()

    private val _hapticProfile = MutableStateFlow(
        try {
            HapticProfile.valueOf(prefs.getString("haptic_profile", HapticProfile.AUTO.name) ?: HapticProfile.AUTO.name)
        } catch (_: Exception) {
            HapticProfile.AUTO
        }
    )
    val hapticProfile: StateFlow<HapticProfile> = _hapticProfile.asStateFlow()

    private val _hardwareProfile = MutableStateFlow(HardwareSensorProfiler.profileDevice(application))
    val hardwareProfile: StateFlow<DeviceHardwareProfile> = _hardwareProfile.asStateFlow()

    private val _waypointHapticMode = MutableStateFlow(
        try {
            WaypointHapticMode.valueOf(prefs.getString("waypoint_haptic_mode", WaypointHapticMode.AUTO_ADAPTIVE.name) ?: WaypointHapticMode.AUTO_ADAPTIVE.name)
        } catch (_: Exception) {
            WaypointHapticMode.AUTO_ADAPTIVE
        }
    )
    val waypointHapticMode: StateFlow<WaypointHapticMode> = _waypointHapticMode.asStateFlow()

    val activeSpot: StateFlow<ParkingSpot?> = repository.activeSpot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allSpots: StateFlow<List<ParkingSpot>> = repository.allSpots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDevices: StateFlow<List<BluetoothCarDevice>> = repository.allDevices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val compassState: StateFlow<CompassState> = compassSensorManager.compassState

    private val _currentLocation = MutableStateFlow<Location?>(null)
    val currentLocation: StateFlow<Location?> = _currentLocation.asStateFlow()

    private val _currentAddress = MutableStateFlow<String>("")
    val currentAddress: StateFlow<String> = _currentAddress.asStateFlow()

    private var locationCallback: LocationCallback? = null
    private var activeLocationTier: Int = LOCATION_TIER_OFF
    private var isAppInForeground: Boolean = false
    private var keepNavAliveInBackground: Boolean = false
    private var isHistoryMapOpen: Boolean = false
    private var reverseGeocodeJob: kotlinx.coroutines.Job? = null

    private val _selectedTab = MutableStateFlow(AppTab.DASHBOARD)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    companion object {
        private const val LOCATION_TIER_OFF = 0
        private const val LOCATION_TIER_BALANCED = 1
        private const val LOCATION_TIER_HIGH_ACCURACY = 2
        private const val LOCATION_TIER_NAVIGATION = 3
    }

    private val _isGpsRefreshing = MutableStateFlow(false)
    val isGpsRefreshing: StateFlow<Boolean> = _isGpsRefreshing.asStateFlow()

    val isRadarServiceRunning: StateFlow<Boolean> = ParkingRadarService.isRunningFlow

    private val _isInAppMapNavigationActive = MutableStateFlow(false)
    val isInAppMapNavigationActive: StateFlow<Boolean> = _isInAppMapNavigationActive.asStateFlow()

    // Developer Options State
    private val _isDeveloperUnlocked = MutableStateFlow(prefs.getBoolean("dev_mode_unlocked", false))
    val isDeveloperUnlocked: StateFlow<Boolean> = _isDeveloperUnlocked.asStateFlow()

    private val _isDevMockGpsEnabled = MutableStateFlow(prefs.getBoolean("dev_mock_gps", false))
    val isDevMockGpsEnabled: StateFlow<Boolean> = _isDevMockGpsEnabled.asStateFlow()

    // Second toggle in Developer Options: Bluetooth Proximity Finder (default OFF)
    private val _isBtProximityEnabled = MutableStateFlow(prefs.getBoolean("bt_proximity_enabled", false))
    val isBtProximityEnabled: StateFlow<Boolean> = _isBtProximityEnabled.asStateFlow()

    // Developer toggle to test Bluetooth disconnect on any vehicle in Car BT menu
    private val _isBtDisconnectTestEnabled = MutableStateFlow(prefs.getBoolean("bt_disconnect_test_enabled", false))
    val isBtDisconnectTestEnabled: StateFlow<Boolean> = _isBtDisconnectTestEnabled.asStateFlow()

    private val _isDevHapticDiagnostics = MutableStateFlow(prefs.getBoolean("dev_haptic_diag", false))
    val isDevHapticDiagnostics: StateFlow<Boolean> = _isDevHapticDiagnostics.asStateFlow()

    private val _isParkingTimerFeatureEnabled = MutableStateFlow(prefs.getBoolean("parking_timer_feature_enabled", true))
    val isParkingTimerFeatureEnabled: StateFlow<Boolean> = _isParkingTimerFeatureEnabled.asStateFlow()

    // Walk Away / Geofencing Auto-Park Feature (Default enabled)
    private val autoParkPrefs = application.getSharedPreferences(com.example.geofence.GeofenceManager.PREFS_NAME, Context.MODE_PRIVATE)
    private val _isGeofenceAutoParkEnabled = MutableStateFlow(
        autoParkPrefs.getBoolean(
            com.example.geofence.GeofenceManager.KEY_GEOFENCE_ENABLED,
            com.example.geofence.GeofenceManager.DEFAULT_GEOFENCE_ENABLED
        )
    )
    val isGeofenceAutoParkEnabled: StateFlow<Boolean> = _isGeofenceAutoParkEnabled.asStateFlow()

    // Image Compression Option in Settings (Default enabled: 70% JPEG quality)
    private val _isImageCompressionEnabled = MutableStateFlow(
        prefs.getBoolean(
            com.example.util.SpotPhotoStorage.KEY_IMAGE_COMPRESSION_ENABLED,
            com.example.util.SpotPhotoStorage.DEFAULT_IMAGE_COMPRESSION_ENABLED
        )
    )
    val isImageCompressionEnabled: StateFlow<Boolean> = _isImageCompressionEnabled.asStateFlow()

    // Capy Cars Option in Developer Options (Default disabled; preserved if user already manually enabled it)
    private fun resolveDevCapyCarsEnabled(): Boolean {
        if (prefs.contains("dev_capy_cars_enabled")) {
            return prefs.getBoolean("dev_capy_cars_enabled", false)
        }
        return prefs.getString("car_badge_style", null) == CarBadgeStyle.CAPY.name
    }

    private val _isDevCapyCarsEnabled = MutableStateFlow(resolveDevCapyCarsEnabled())
    val isDevCapyCarsEnabled: StateFlow<Boolean> = _isDevCapyCarsEnabled.asStateFlow()

    // Capy Car Game Easter Egg Option in Developer Options (Default disabled)
    private val _isDevCapyGameEnabled = MutableStateFlow(prefs.getBoolean("dev_capy_game_enabled", false))
    val isDevCapyGameEnabled: StateFlow<Boolean> = _isDevCapyGameEnabled.asStateFlow()

    // Geofence after Bluetooth Option in Developer Options (Default disabled)
    private val _isDevGeofenceAfterBtEnabled = MutableStateFlow(
        autoParkPrefs.getBoolean(com.example.geofence.GeofenceManager.KEY_DEV_ALLOW_GEOFENCE_AFTER_BT, false)
    )
    val isDevGeofenceAfterBtEnabled: StateFlow<Boolean> = _isDevGeofenceAfterBtEnabled.asStateFlow()

    // Bluetooth & Walk Away duplicate prevention integration in Developer Options (Default disabled)
    private val _isDevBtWalkAwayDedupEnabled = MutableStateFlow(
        autoParkPrefs.getBoolean(com.example.geofence.GeofenceManager.KEY_DEV_BT_WALK_AWAY_DEDUP_ENABLED, false)
    )
    val isDevBtWalkAwayDedupEnabled: StateFlow<Boolean> = _isDevBtWalkAwayDedupEnabled.asStateFlow()

    // Text Weight Option in Developer Options (Default 400 - System Default)
    private val _devTextWeight = MutableStateFlow(prefs.getInt("dev_text_weight", 400))
    val devTextWeight: StateFlow<Int> = _devTextWeight.asStateFlow()

    // Developer option to remove custom smooth scrolling animation, keeping default simple and smooth scrolling
    private val _isDevSimpleScrollEnabled = MutableStateFlow(prefs.getBoolean("dev_simple_scroll_enabled", false))
    val isDevSimpleScrollEnabled: StateFlow<Boolean> = _isDevSimpleScrollEnabled.asStateFlow()

    // Developer Fun Walk Away Icon Option (Default disabled)
    private val _isDevFunWalkAwayIcon = MutableStateFlow(prefs.getBoolean("dev_fun_walk_away_icon", false))
    val isDevFunWalkAwayIcon: StateFlow<Boolean> = _isDevFunWalkAwayIcon.asStateFlow()

    // Developer Fun Settings Icons Option (Default enabled)
    private val _isDevFunSettingsIcons = MutableStateFlow(prefs.getBoolean("dev_fun_settings_icons", true))
    val isDevFunSettingsIcons: StateFlow<Boolean> = _isDevFunSettingsIcons.asStateFlow()

    // Developer Smooth Dark/Light Mode Transition Option (Default enabled)
    private val _isDevSmoothThemeTransitionEnabled = MutableStateFlow(prefs.getBoolean("dev_smooth_theme_transition", true))
    val isDevSmoothThemeTransitionEnabled: StateFlow<Boolean> = _isDevSmoothThemeTransitionEnabled.asStateFlow()

    // Grounded stock app features (permanently configured, no longer exposed in Developer Options)
    val isDevFadeThemeTransitionEnabled: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    val isDevDynamicArtworkEnabled: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    val isDevArtwork3dHueShiftEnabled: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()

    // Developer Custom Far Away Coordinates Options (Default enabled)
    private val _isCustomFarAwayCoordsEnabled = MutableStateFlow(
        prefs.getBoolean("dev_custom_far_away_coords_enabled", true)
    )
    val isCustomFarAwayCoordsEnabled: StateFlow<Boolean> = _isCustomFarAwayCoordsEnabled.asStateFlow()

    private val _customFarAwayCoordsInput = MutableStateFlow(
        prefs.getString("dev_custom_far_away_coords_input", "") ?: ""
    )
    val customFarAwayCoordsInput: StateFlow<String> = _customFarAwayCoordsInput.asStateFlow()

    // Grounded stock map & liquid glass visual options (permanently configured)
    val isDevModernMapStyleEnabled: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    val isDevMaterial3ExpressiveMapEnabled: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    val isDevMapButtons3dHueEnabled: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    val isDevMapButtonsLensWarpEnabled: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    val isDevMapButtonsEdgeScoopEnabled: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    val isDevMapButtonsLiquidGlassEnabled: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()

    // Developer Expressive Maps Option (Warm hand-illustrated Mediterranean cartography, 2.5D buildings & 3D landmarks)
    private val _isDevExpressiveMapsEnabled = MutableStateFlow(
        prefs.getBoolean("dev_expressive_maps_enabled", true)
    )
    val isDevExpressiveMapsEnabled: StateFlow<Boolean> = _isDevExpressiveMapsEnabled.asStateFlow()

    // Automatic Backup Schedule State (OFF, DAILY, WEEKLY, MONTHLY)
    private val _autoBackupFrequency = MutableStateFlow(
        com.example.util.BackupRestoreManager.getSavedAutoBackupFrequency(application)
    )
    val autoBackupFrequency: StateFlow<com.example.util.AutoBackupFrequency> = _autoBackupFrequency.asStateFlow()

    private val _lastAutoBackupTimestamp = MutableStateFlow(
        com.example.util.BackupRestoreManager.getLastAutoBackupTimestamp(application)
    )
    val lastAutoBackupTimestamp: StateFlow<Long> = _lastAutoBackupTimestamp.asStateFlow()

    // Exclusive Google Drive Automatic Backup State
    private val _googleDriveStatus = MutableStateFlow(
        com.example.util.GoogleDriveBackupManager.getStatus(application)
    )
    val googleDriveStatus: StateFlow<com.example.util.GoogleDriveBackupStatus> = _googleDriveStatus.asStateFlow()

    private val _isGoogleDriveBusy = MutableStateFlow(false)
    val isGoogleDriveBusy: StateFlow<Boolean> = _isGoogleDriveBusy.asStateFlow()

    // Developer Waypoint Proximity Fill Simulator State (null = use real GPS progress)
    private val _devSimulatedProgress = MutableStateFlow<Float?>(null)
    val devSimulatedProgress: StateFlow<Float?> = _devSimulatedProgress.asStateFlow()

    // Active Bluetooth Proximity Tracking & Live Nearby Device Scanner
    val btProximityState: StateFlow<BtProximityState> = bluetoothProximityManager.proximityState
    val nearbyBtDevices: StateFlow<List<com.example.sensor.NearbyBtDevice>> = bluetoothProximityManager.nearbyDevices
    val isNearbyBtScanning: StateFlow<Boolean> = bluetoothProximityManager.isNearbyScanning

    val activeBtProximityDevice: StateFlow<BluetoothCarDevice?> = bluetoothProximityManager.proximityState
        .map { it.targetDevice }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val btProximityRssi: StateFlow<Int> = bluetoothProximityManager.proximityState
        .map { it.smoothedRssi }
        .stateIn(viewModelScope, SharingStarted.Eagerly, -100)

    val btProximityDistanceMeters: StateFlow<Float> = bluetoothProximityManager.proximityState
        .map { it.distanceMeters }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 15.0f)

    // History Tab Pinned Spots
    private val _pinnedSpotIds = MutableStateFlow<Set<Long>>(
        try {
            prefs.getStringSet("pinned_spot_ids", emptySet())
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
    )
    val pinnedSpotIds: StateFlow<Set<Long>> = _pinnedSpotIds.asStateFlow()

    fun togglePinSpot(spotId: Long) {
        val current = _pinnedSpotIds.value
        val updated = if (current.contains(spotId)) {
            current - spotId
        } else {
            current + spotId
        }
        _pinnedSpotIds.value = updated
        prefs.edit().putStringSet("pinned_spot_ids", updated.map { it.toString() }.toSet()).apply()
    }

    // --- Parking & Charging Timer Feature ---
    private val _timerTotalSeconds = MutableStateFlow(
        prefs.getLong("parking_timer_total_seconds", 0L).coerceIn(0L, 24 * 3600L)
    )
    val timerTotalSeconds: StateFlow<Long> = _timerTotalSeconds.asStateFlow()

    private val _timerRemainingSeconds = MutableStateFlow(
        prefs.getLong("parking_timer_remaining_seconds", 0L).coerceIn(0L, 24 * 3600L)
    )
    val timerRemainingSeconds: StateFlow<Long> = _timerRemainingSeconds.asStateFlow()

    private val _timerEndTimestamp = MutableStateFlow<Long?>(null)
    val timerEndTimestamp: StateFlow<Long?> = _timerEndTimestamp.asStateFlow()

    private val _timerIsRunning = MutableStateFlow(false)
    val timerIsRunning: StateFlow<Boolean> = _timerIsRunning.asStateFlow()

    private val _timerIsPaused = MutableStateFlow(false)
    val timerIsPaused: StateFlow<Boolean> = _timerIsPaused.asStateFlow()

    private val _timerIsStopped = MutableStateFlow(false)
    val timerIsStopped: StateFlow<Boolean> = _timerIsStopped.asStateFlow()

    // Up to 3 reminder alerts before end of timer (e.g. 60, 30, 15 mins; 0 = Off)
    private val _timerRemindersMinutes = MutableStateFlow(
        prefs.getString("parking_timer_reminders", "60,30,15")
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it in 0..180 }
            ?.take(3)
            ?.ifEmpty { listOf(60, 30, 15) }
            ?: listOf(60, 30, 15)
    )
    val timerRemindersMinutes: StateFlow<List<Int>> = _timerRemindersMinutes.asStateFlow()

    private val _timerAlertsTriggered = MutableStateFlow<Set<Int>>(emptySet())
    val timerAlertsTriggered: StateFlow<Set<Int>> = _timerAlertsTriggered.asStateFlow()

    private val _isAlarmActive = MutableStateFlow(false)
    val isAlarmActive: StateFlow<Boolean> = _isAlarmActive.asStateFlow()

    private val _showTimerDialog = MutableStateFlow(false)
    val showTimerDialog: StateFlow<Boolean> = _showTimerDialog.asStateFlow()

    private val _showWhatsNew = MutableStateFlow(false)
    val showWhatsNew: StateFlow<Boolean> = _showWhatsNew.asStateFlow()


    private val _whatsNewMessage = MutableStateFlow(
        com.example.util.WhatsNewManager.getActiveMessage(application)
    )
    val whatsNewMessage: StateFlow<String> = _whatsNewMessage.asStateFlow()

    private val _alarmSoundTitle = MutableStateFlow(com.example.util.AlarmSoundHelper.getAlarmTitle(application))
    val alarmSoundTitle: StateFlow<String> = _alarmSoundTitle.asStateFlow()

    private val _gpsSignalErrorInfo = MutableStateFlow<GpsSignalErrorInfo?>(null)
    val gpsSignalErrorInfo: StateFlow<GpsSignalErrorInfo?> = _gpsSignalErrorInfo.asStateFlow()

    fun dismissGpsSignalErrorDialog(cleanupPendingPhotos: Boolean = false) {
        val pending = _gpsSignalErrorInfo.value
        _gpsSignalErrorInfo.value = null
        if (cleanupPendingPhotos && !pending?.photoUri.isNullOrBlank()) {
            val urisToDelete = com.example.util.SpotPhotoStorage.parsePhotoUris(pending?.photoUri)
            if (urisToDelete.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    com.example.util.SpotPhotoStorage.deletePhotoFiles(getApplication(), urisToDelete)
                }
            }
        }
    }

    fun triggerDevGpsSignalErrorDialog(
        type: GpsSignalErrorType = GpsSignalErrorType.NO_SIGNAL,
        accuracyMeters: Float = 100f
    ) {
        val currentLoc = _currentLocation.value
        val devEntranceLat = if (type == GpsSignalErrorType.UNDERGROUND) {
            lastReliableOutdoorFix?.latitude ?: currentLoc?.latitude
        } else null
        val devEntranceLng = if (type == GpsSignalErrorType.UNDERGROUND) {
            lastReliableOutdoorFix?.longitude ?: currentLoc?.longitude
        } else null
        val devEntranceAcc = if (devEntranceLat != null && devEntranceLng != null) {
            (lastReliableOutdoorFix?.accuracy ?: currentLoc?.accuracy ?: 10f).coerceAtMost(20f)
        } else null

        _gpsSignalErrorInfo.value = GpsSignalErrorInfo(
            type = type,
            accuracyMeters = accuracyMeters,
            entranceLat = devEntranceLat,
            entranceLng = devEntranceLng,
            entranceAccuracyMeters = devEntranceAcc
        )
    }

    private val _isEditSpotSheetOpen = MutableStateFlow(false)
    val isEditSpotSheetOpen: StateFlow<Boolean> = _isEditSpotSheetOpen.asStateFlow()

    fun setEditSpotSheetOpen(isOpen: Boolean) {
        _isEditSpotSheetOpen.value = isOpen
    }

    fun openVehicleSelectionSheet() {
        _isVehicleSelectionFirstTime.value = false
        _showVehicleSelection.value = true
    }

    fun confirmVehicleType(type: com.example.ui.model.VehicleType) {
        val changed = _vehicleType.value != type
        com.example.ui.model.VehicleTypePrefs.saveVehicleType(getApplication(), type)
        _vehicleType.value = type
        if (!type.includesCar && _carBadgeStyle.value == CarBadgeStyle.REALISTIC) {
            setCarBadgeStyle(CarBadgeStyle.MATERIAL)
        }
        _isVehicleSelectionFirstTime.value = false
        _showVehicleSelection.value = false
        if (changed) {
            com.example.ui.components.CarBluetoothBannerSession.resetSession()
        }
    }

    fun dismissVehicleSelectionSheet() {
        com.example.ui.model.VehicleTypePrefs.markInitialPromptShown(getApplication())
        _isVehicleSelectionFirstTime.value = false
        _showVehicleSelection.value = false
    }

    private var timerJob: kotlinx.coroutines.Job? = null

    val btProximityRelativeAngle: StateFlow<Float> = bluetoothProximityManager.proximityState
        .map { it.relativeAngle }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0f)

    private val wearDataLayerBridge = WearDataLayerBridge.getInstance(application)

    // Derived Navigation Telemetry: Distance & Relative Arrow Angle
    val navigationTelemetry = combine(
        combine(activeSpot, currentLocation, _selectedTab, btProximityState) { spot, loc, tab, bt ->
            Quad(spot, loc, tab, bt.isSearching)
        },
        compassState,
        _distanceUnit,
        _appLanguage,
        _devSimulatedProgress
    ) { (spot, loc, selectedTab, isBtSearching), compass, unit, lang, devProgress ->
        val effectiveUnit = if (lang == AppLanguage.ENGLISH) unit else DistanceUnit.METRIC
        val hasRealFix = spot != null && spot.isActive && loc != null
        if (!hasRealFix && devProgress == null) {
            compassSensorManager.setTargetBearing(null)
            NavigationTelemetry(
                distanceMeters = 0f,
                formattedDistance = "No GPS Fix",
                targetBearing = 0f,
                relativeArrowAngle = 0f,
                altitudeDifference = 0.0,
                hasActiveTarget = false,
                distanceCoveredProgress = 0f
            )
        } else if (spot == null || !spot.isActive) {
            compassSensorManager.setTargetBearing(null)
            val effectiveProgress = devProgress ?: 0f
            val effectiveDist = 100f * (1f - effectiveProgress) + 2.5f * effectiveProgress
            NavigationTelemetry(
                distanceMeters = effectiveDist,
                formattedDistance = LocationHelper.formatDistanceWithUnit(effectiveDist, effectiveUnit),
                targetBearing = 0f,
                relativeArrowAngle = 0f,
                altitudeDifference = 0.0,
                hasActiveTarget = true,
                distanceCoveredProgress = effectiveProgress
            )
        } else {
            val rawDist = if (loc != null) {
                LocationHelper.calculateDistanceMeters(
                    loc.latitude,
                    loc.longitude,
                    spot.latitude,
                    spot.longitude
                )
            } else {
                val maxRef = maxOf(prefs.getFloat("max_dist_spot_${spot.id}", 100f), 100f)
                maxRef * (1f - (devProgress ?: 0f)) + 2.5f * (devProgress ?: 0f)
            }
            val dist = if (rawDist.isFinite()) rawDist.coerceAtLeast(0f) else 0f
            val rawBearing = if (loc != null) {
                LocationHelper.calculateBearingDegrees(
                    loc.latitude,
                    loc.longitude,
                    spot.latitude,
                    spot.longitude
                )
            } else {
                0f
            }
            val bearing = if (rawBearing.isFinite()) rawBearing else 0f
            val rawRelative = (bearing - compass.azimuthDegrees + 360f) % 360f
            val relativeAngle = if (rawRelative.isFinite()) rawRelative else 0f
            val altDiff = if (loc != null) {
                spot.altitude - (loc.altitude.takeIf { it != 0.0 } ?: spot.altitude)
            } else {
                0.0
            }

            if (dist <= 3.0f || isBtSearching || selectedTab != AppTab.COMPASS_RADAR) {
                compassSensorManager.setTargetBearing(null)
            } else {
                compassSensorManager.setTargetBearing(bearing)
            }

            val isAligned = kotlin.math.abs(relativeAngle) < 15f || relativeAngle > 345f
            val realProgress = if (loc != null) getDistanceCoveredProgress(spot.id, dist, isBtMode = false) else 0f
            val effectiveProgress = devProgress ?: realProgress
            val effectiveDist = if (devProgress != null) {
                val maxRef = maxOf(prefs.getFloat("max_dist_spot_${spot.id}", 100f), 100f)
                maxRef * (1f - effectiveProgress) + 2.5f * effectiveProgress
            } else {
                dist
            }

            if (spot.isActive && (loc != null || devProgress != null)) {
                wearDataLayerBridge.syncLiveTelemetry(
                    distanceMeters = effectiveDist,
                    targetBearing = bearing,
                    relativeArrowAngle = relativeAngle,
                    isAligned = isAligned,
                    distanceCoveredProgress = effectiveProgress
                )
            }

            NavigationTelemetry(
                distanceMeters = effectiveDist,
                formattedDistance = LocationHelper.formatDistanceWithUnit(effectiveDist, effectiveUnit),
                targetBearing = bearing,
                relativeArrowAngle = relativeAngle,
                altitudeDifference = altDiff,
                hasActiveTarget = true,
                distanceCoveredProgress = effectiveProgress
            )
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        NavigationTelemetry(0f, "--", 0f, 0f, 0.0, false, 0f)
    )

    private val _isAutoMonitorEnabled = MutableStateFlow(
        com.example.service.AutoParkLocationService.isMonitoringEnabled(application)
    )
    val isAutoMonitorEnabled: StateFlow<Boolean> = _isAutoMonitorEnabled.asStateFlow()

    fun setAutoMonitorEnabled(enabled: Boolean) {
        _isAutoMonitorEnabled.value = enabled
        com.example.service.AutoParkLocationService.setMonitoringEnabled(getApplication(), enabled)
    }

    @Volatile
    private var latestActiveSpot: ParkingSpot? = null

    private val timerActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                com.example.receiver.ParkingTimerActionReceiver.ACTION_INTERNAL_RESUME_TIMER -> {
                    com.example.notification.ParkingNotificationHelper.dismissTimerStoppedNotification(getApplication())
                    syncTimerStateFromPrefs()
                }
                com.example.receiver.ParkingTimerAlarmReceiver.ACTION_INTERNAL_TIMER_EXPIRED -> {
                    syncTimerStateFromPrefs()
                }
                com.example.receiver.ParkingAlarmDismissReceiver.ACTION_INTERNAL_DISMISS_ALARM -> {
                    dismissTimerAlarm()
                }
            }
        }
    }

    init {
        compassSensorManager.hapticProfile = _hapticProfile.value
        compassSensorManager.waypointHapticMode = _waypointHapticMode.value
        // Seed initial location from zero-power cache; active location starts in MainActivity.onStart()
        LocationHelper.getBestAvailableInstantFix(application)?.let { cached ->
            _currentLocation.value = cached
            compassSensorManager.updateLocation(cached)
        }
        syncSystemPairedDevices()
        updateDaytimeState()

        // Restore any persisted running, paused, stopped, or ringing parking timer across process restarts
        syncTimerStateFromPrefs()

        val filter = IntentFilter().apply {
            addAction(com.example.receiver.ParkingTimerActionReceiver.ACTION_INTERNAL_RESUME_TIMER)
            addAction(com.example.receiver.ParkingTimerAlarmReceiver.ACTION_INTERNAL_TIMER_EXPIRED)
            addAction(com.example.receiver.ParkingAlarmDismissReceiver.ACTION_INTERNAL_DISMISS_ALARM)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            application.registerReceiver(timerActionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            application.registerReceiver(timerActionReceiver, filter)
        }

        // Collect repository.activeSpot directly (not StateFlow initialValue = null) so cold launch
        // never wipes a saved parking spot from the paired Wear OS watch before Room emits!
        viewModelScope.launch {
            repository.activeSpot.collect { spot ->
                latestActiveSpot = spot
                wearDataLayerBridge.syncParkingSpot(spot)
                syncForegroundLocationTier()
            }
        }

        viewModelScope.launch {
            wearCrownOnRight.collect { onRight ->
                wearDataLayerBridge.syncCrownPosition(onRight)
            }
        }

        viewModelScope.launch {
            while (isActive) {
                // Only evaluate sunrise/sunset while foregrounded & Auto Sun Theme is enabled (checks every 5 min)
                if (isAppInForeground && _autoSunTheme.value) {
                    updateDaytimeState()
                }
                kotlinx.coroutines.delay(5 * 60_000L)
            }
        }

        viewModelScope.launch {
            com.example.util.WhatsNewManager.showWhatsNewEvent.collect { msg ->
                _whatsNewMessage.value = msg
                _showWhatsNew.value = true
            }
        }

        if (com.example.util.WhatsNewManager.checkShouldShowAfterUpdate(application)) {
            _whatsNewMessage.value = com.example.util.WhatsNewManager.getActiveMessage(application, currentStrings)
            _showWhatsNew.value = true
        }
    }

    fun triggerWearSync() {
        wearDataLayerBridge.syncParkingSpot(activeSpot.value)
        wearDataLayerBridge.syncCrownPosition(_wearCrownOnRight.value)
    }

    private var lastGeocodedLat: Double = Double.NaN
    private var lastGeocodedLng: Double = Double.NaN
    private var lastGeocodedTimeMs: Long = 0L
    private var lastReliableOutdoorFix: Location? = null
    private var lastReliableOutdoorFixTimeMs: Long = 0L

    private fun recordReliableOutdoorFix(loc: Location) {
        UndergroundEntranceTracker.onLocationSample(getApplication(), loc)
        if (loc.accuracy in 0.001f..20f) {
            lastReliableOutdoorFix = loc
            lastReliableOutdoorFixTimeMs = System.currentTimeMillis()
        }
    }

    private data class UndergroundDetectionResult(
        val isUnderground: Boolean,
        val entranceLat: Double? = null,
        val entranceLng: Double? = null,
        val entranceAccuracyMeters: Float? = null
    )

    private fun detectUndergroundSignal(
        currentLoc: Location?,
        floorLevel: String
    ): UndergroundDetectionResult {
        val app = getApplication<Application>()
        val nowMs = System.currentTimeMillis()
        val trackerResolution = UndergroundEntranceTracker.resolveUndergroundEntranceForParking(
            context = app,
            currentLoc = currentLoc
        )
        val trackerBestFix = UndergroundEntranceTracker.getBestEntranceFix(app, currentLoc)
        val geofenceFix = com.example.geofence.GeofenceManager.getLastReliableFix(app)
        val memFix = lastReliableOutdoorFix?.takeIf {
            (nowMs - lastReliableOutdoorFixTimeMs) < 15 * 60 * 1000L
        }

        val entranceLat: Double?
        val entranceLng: Double?
        val entranceAlt: Double
        val entranceAcc: Float?
        if (trackerResolution.isUnderground) {
            entranceLat = trackerResolution.latitude
            entranceLng = trackerResolution.longitude
            entranceAlt = trackerResolution.altitude
            entranceAcc = trackerResolution.accuracy
        } else if (trackerBestFix != null) {
            entranceLat = trackerBestFix.latitude
            entranceLng = trackerBestFix.longitude
            entranceAlt = trackerBestFix.altitude
            entranceAcc = trackerBestFix.accuracy
        } else if (geofenceFix != null && (memFix == null || geofenceFix.timestamp >= lastReliableOutdoorFixTimeMs)) {
            entranceLat = geofenceFix.latitude
            entranceLng = geofenceFix.longitude
            entranceAlt = geofenceFix.altitude
            entranceAcc = geofenceFix.accuracy
        } else if (memFix != null) {
            entranceLat = memFix.latitude
            entranceLng = memFix.longitude
            entranceAlt = if (memFix.hasAltitude()) memFix.altitude else 0.0
            entranceAcc = memFix.accuracy
        } else {
            entranceLat = null
            entranceLng = null
            entranceAlt = 0.0
            entranceAcc = null
        }

        val entranceIsNearby = entranceLat != null && entranceLng != null && (
            currentLoc == null || LocationHelper.calculateDistanceMeters(
                entranceLat,
                entranceLng,
                currentLoc.latitude,
                currentLoc.longitude
            ) <= 450f
        )
        val validEntranceLat = if (entranceIsNearby) entranceLat else null
        val validEntranceLng = if (entranceIsNearby) entranceLng else null
        val validEntranceAcc = if (entranceIsNearby) entranceAcc else null

        val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val isGpsProviderEnabled = try {
            locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        } catch (_: Exception) {
            false
        }

        val normalizedFloor = floorLevel.trim().lowercase()
        val isBasementFloorSelected = normalizedFloor.contains("underground") ||
            normalizedFloor.contains("υπόγει") ||
            normalizedFloor.contains("basement") ||
            normalizedFloor.startsWith("b") ||
            normalizedFloor.startsWith("-") ||
            normalizedFloor.startsWith("p-")

        val satelliteCount = currentLoc?.extras?.getInt("satellites", -1) ?: -1
        val isNonGpsCoarseFallback = currentLoc != null &&
            currentLoc.provider != LocationManager.GPS_PROVIDER &&
            currentLoc.accuracy >= 85f
        val hasZeroSatellites = currentLoc != null && satelliteCount == 0 && currentLoc.accuracy > 65f
        val hasAltitudeDrop = entranceIsNearby &&
            currentLoc != null &&
            currentLoc.hasAltitude() &&
            entranceAlt != 0.0 &&
            (entranceAlt - currentLoc.altitude) >= 3.0

        val isUnderground = trackerResolution.isUnderground ||
            hasAltitudeDrop ||
            isBasementFloorSelected ||
            (isGpsProviderEnabled && (isNonGpsCoarseFallback || hasZeroSatellites))

        return UndergroundDetectionResult(
            isUnderground = isUnderground,
            entranceLat = validEntranceLat,
            entranceLng = validEntranceLng,
            entranceAccuracyMeters = validEntranceAcc
        )
    }

    private fun resolveDesiredLocationTier(): Int {
        if (!isAppInForeground && !keepNavAliveInBackground) return LOCATION_TIER_OFF
        if (_isInAppMapNavigationActive.value) return LOCATION_TIER_NAVIGATION
        if (_selectedTab.value == AppTab.COMPASS_RADAR) {
            val hasActiveNavigationTarget = (activeSpot.value ?: latestActiveSpot) != null || btProximityState.value.isSearching
            return if (hasActiveNavigationTarget) LOCATION_TIER_HIGH_ACCURACY else LOCATION_TIER_OFF
        }
        if (isHistoryMapOpen || _selectedTab.value == AppTab.DASHBOARD) return LOCATION_TIER_BALANCED
        return LOCATION_TIER_OFF
    }

    fun onAppForegrounded() {
        isAppInForeground = true
        keepNavAliveInBackground = false
        syncTimerStateFromPrefs()
        if (_autoSunTheme.value) {
            updateDaytimeState()
        }
        syncForegroundLocationTier()
        if (_selectedTab.value == AppTab.COMPASS_RADAR || _isInAppMapNavigationActive.value) {
            startCompass()
        }
    }

    fun onAppBackgrounded(keepNavigationAliveForLockscreen: Boolean = false) {
        isAppInForeground = false
        keepNavAliveInBackground = keepNavigationAliveForLockscreen && _isInAppMapNavigationActive.value
        if (!keepNavAliveInBackground) {
            stopLocationTracking()
            stopCompass()
        }
        // Stop high-draw BLE/Classic scanners & accelerometer immediately when backgrounded
        bluetoothProximityManager.stopNearbyScan()
        bluetoothProximityManager.stopProximityFinder()
    }

    fun setWaypointHapticsActive(active: Boolean) {
        compassSensorManager.waypointHapticsActive = active
    }

    fun setInAppMapNavigationActive(active: Boolean) {
        if (_isInAppMapNavigationActive.value != active) {
            _isInAppMapNavigationActive.value = active
            if (!active) {
                keepNavAliveInBackground = false
            }
            syncForegroundLocationTier()
            if (active) {
                startCompass()
            } else if (!isAppInForeground || _selectedTab.value != AppTab.COMPASS_RADAR) {
                stopCompass()
            }
        }
    }

    fun setHistoryMapOpen(open: Boolean) {
        if (isHistoryMapOpen != open) {
            isHistoryMapOpen = open
            syncForegroundLocationTier()
        }
    }

    fun startLocationTracking() {
        isAppInForeground = true
        syncForegroundLocationTier()
    }

    private fun syncForegroundLocationTier() {
        try {
            val desiredTier = resolveDesiredLocationTier()
            if (desiredTier == activeLocationTier && (desiredTier == LOCATION_TIER_OFF || locationCallback != null)) {
                return
            }
            stopLocationTracking()
            if (desiredTier == LOCATION_TIER_OFF) return

            val (intervalMs, priority, minDistMeters, maxDelayMs) = when (desiredTier) {
                LOCATION_TIER_NAVIGATION -> Quad(
                    1_000L,
                    com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY,
                    0f,
                    0L
                )
                LOCATION_TIER_HIGH_ACCURACY -> Quad(
                    2_500L,
                    com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY,
                    1.5f,
                    0L
                )
                else -> Quad(
                    15_000L,
                    com.google.android.gms.location.Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    20f,
                    30_000L
                )
            }

            val cb = LocationHelper.startContinuousLocationUpdates(
                context = getApplication(),
                intervalMs = intervalMs,
                priority = priority,
                minDistanceMeters = minDistMeters,
                maxUpdateDelayMs = maxDelayMs
            ) { loc ->
                try {
                    if (!loc.latitude.isFinite() || !loc.longitude.isFinite()) return@startContinuousLocationUpdates
                    _currentLocation.value = loc
                    compassSensorManager.updateLocation(loc)
                    recordReliableOutdoorFix(loc)
                    if (_autoSunTheme.value) {
                        updateDaytimeState()
                    }
                    if (_isGeofenceAutoParkEnabled.value) {
                        com.example.geofence.GeofenceManager.recordCarLocation(
                            context = getApplication(),
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            altitude = loc.altitude,
                            accuracy = loc.accuracy,
                            speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                            fixTimestamp = if (loc.time > 0L) loc.time else System.currentTimeMillis(),
                            feedUndergroundTracker = false
                        )
                    }
                    // Skip background reverse-geocoding while actively driving/navigating on the map
                    if (!_isInAppMapNavigationActive.value) {
                        val nowMs = System.currentTimeMillis()
                        val movedEnough = lastGeocodedLat.isNaN() ||
                            LocationHelper.calculateDistanceMeters(
                                lastGeocodedLat,
                                lastGeocodedLng,
                                loc.latitude,
                                loc.longitude
                            ) >= 25f
                        val addressNeedsResolution = _currentAddress.value.isBlank() ||
                            LocationHelper.isCoordinatesString(_currentAddress.value)
                        if (movedEnough || (addressNeedsResolution && (nowMs - lastGeocodedTimeMs) >= 60_000L)) {
                            lastGeocodedLat = loc.latitude
                            lastGeocodedLng = loc.longitude
                            lastGeocodedTimeMs = nowMs
                            reverseGeocodeJob?.cancel()
                            reverseGeocodeJob = viewModelScope.launch(Dispatchers.IO) {
                                try {
                                    val addr = LocationHelper.getAddressFromCoordinates(getApplication(), loc.latitude, loc.longitude)
                                    _currentAddress.value = addr
                                } catch (_: Throwable) {}
                            }
                        }
                    }
                } catch (_: Throwable) {}
            }
            locationCallback = cb
            activeLocationTier = if (cb != null) desiredTier else LOCATION_TIER_OFF
        } catch (_: Throwable) {
            activeLocationTier = LOCATION_TIER_OFF
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun stopLocationTracking() {
        locationCallback?.let {
            LocationHelper.stopContinuousLocationUpdates(getApplication(), it)
            locationCallback = null
        }
        activeLocationTier = LOCATION_TIER_OFF
    }

    suspend fun searchAddressCoordinates(query: String): Pair<Double, Double>? {
        return LocationHelper.getCoordinatesFromAddress(getApplication(), query)
    }

    suspend fun getAddressForCoordinates(lat: Double, lng: Double): String {
        return LocationHelper.getAddressFromCoordinates(getApplication(), lat, lng)
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun setAutoSunTheme(enabled: Boolean) {
        _autoSunTheme.value = enabled
        prefs.edit().putBoolean("auto_sun_theme", enabled).apply()
        updateDaytimeState()
    }

    fun updateDaytimeState() {
        val loc = _currentLocation.value
        val sunTimes = SunCalculator.getSunTimes(loc?.latitude, loc?.longitude)
        _isDaytime.value = sunTimes.isDaytime
    }

    fun setOledMode(enabled: Boolean) {
        _oledMode.value = enabled
        prefs.edit().putBoolean("oled_mode", enabled).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
    }

    fun setWearCrownOnRight(onRight: Boolean) {
        _wearCrownOnRight.value = onRight
        prefs.edit().putBoolean("wear_crown_on_right", onRight).apply()
        wearDataLayerBridge.syncCrownPosition(onRight)
        wearDataLayerBridge.syncParkingSpot(activeSpot.value)
    }

    fun setImageCompressionEnabled(enabled: Boolean) {
        _isImageCompressionEnabled.value = enabled
        prefs.edit().putBoolean(com.example.util.SpotPhotoStorage.KEY_IMAGE_COMPRESSION_ENABLED, enabled).apply()
    }


    fun setCarBadgeStyle(style: CarBadgeStyle) {
        val effectiveStyle = if (style == CarBadgeStyle.REALISTIC && !_vehicleType.value.includesCar) {
            CarBadgeStyle.MATERIAL
        } else {
            style
        }
        _carBadgeStyle.value = effectiveStyle
        prefs.edit().putString("car_badge_style", effectiveStyle.name).apply()
    }

    fun setCapyVariant(variant: CapyVariant) {
        _capyVariant.value = variant
        prefs.edit().putString("capy_variant", variant.name).apply()
    }

    fun setAppLanguage(language: AppLanguage) {
        _appLanguage.value = language
        prefs.edit().putString("app_language", language.name).apply()
        val app = getApplication<Application>()
        _whatsNewMessage.value = com.example.util.WhatsNewManager.getActiveMessage(app, com.example.ui.i18n.getAppStrings(language))
        ParkingNotificationHelper.createNotificationChannels(app)
        com.example.util.UpdateManager.ensureNotificationChannel(app, language)
        com.example.service.AutoParkLocationService.refreshActiveNotification(app)
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        _distanceUnit.value = unit
        prefs.edit().putString("distance_unit", unit.name).apply()
    }

    fun setHapticProfile(profile: HapticProfile) {
        _hapticProfile.value = profile
        prefs.edit().putString("haptic_profile", profile.name).apply()
        compassSensorManager.hapticProfile = profile
        HapticHelper.performClickTick(getApplication(), profile)
    }

    fun setWaypointHapticMode(mode: WaypointHapticMode) {
        _waypointHapticMode.value = mode
        prefs.edit().putString("waypoint_haptic_mode", mode.name).apply()
        compassSensorManager.waypointHapticMode = mode
        compassSensorManager.adaptiveHapticScheduler.playPattern(HapticPatternEvent.CONFIRMATION, mode)
    }

    fun triggerHapticTest(event: HapticPatternEvent) {
        compassSensorManager.adaptiveHapticScheduler.playPattern(event, _waypointHapticMode.value)
    }

    fun startWaypointHapticService(spotName: String) {
        WaypointHapticService.startHapticService(getApplication(), spotName, _waypointHapticMode.value)
    }

    fun stopWaypointHapticService() {
        WaypointHapticService.stopHapticService(getApplication())
    }

    private val tabBackStack = mutableListOf<AppTab>()

    fun selectTab(tab: AppTab, addToHistory: Boolean = true) {
        val current = _selectedTab.value
        if (current != tab) {
            if (addToHistory) {
                // Avoid piling consecutive duplicates
                if (tabBackStack.isEmpty() || tabBackStack.last() != current) {
                    tabBackStack.add(current)
                }
            }
            _selectedTab.value = tab
            if (tab == AppTab.COMPASS_RADAR) {
                startCompass()
            } else if (current == AppTab.COMPASS_RADAR) {
                if (!_isInAppMapNavigationActive.value) {
                    stopCompass()
                }
                if (btProximityState.value.isSearching) {
                    stopBtProximityFinder()
                }
            }
            syncForegroundLocationTier()
        }
    }

    fun navigateBack(): Boolean {
        while (tabBackStack.isNotEmpty()) {
            val previous = tabBackStack.removeAt(tabBackStack.size - 1)
            if (previous != _selectedTab.value) {
                selectTab(previous, addToHistory = false)
                return true
            }
        }
        if (_selectedTab.value != AppTab.DASHBOARD) {
            selectTab(AppTab.DASHBOARD, addToHistory = false)
            return true
        }
        return false
    }

    fun handleQsTileLongPress() {
        viewModelScope.launch {
            val active = repository.getActiveSpotDirect()
            if (active != null && active.isActive) {
                selectTab(AppTab.COMPASS_RADAR)
            } else {
                selectTab(AppTab.HISTORY)
            }
        }
    }

    val canNavigateBack: Boolean
        get() = tabBackStack.isNotEmpty() || _selectedTab.value != AppTab.DASHBOARD

    fun startCompass() {
        compassSensorManager.startListening()
    }

    fun stopCompass() {
        compassSensorManager.setTargetBearing(null)
        compassSensorManager.cancelVibration()
        compassSensorManager.stopListening()
    }

    fun recalibrateCompass() {
        compassSensorManager.triggerManualCalibration()
    }

    fun dismissCompassCalibration() {
        compassSensorManager.dismissCalibration()
    }

    fun refreshCurrentLocation(forceFresh: Boolean = false, onComplete: ((Location?) -> Unit)? = null) {
        viewModelScope.launch {
            _isGpsRefreshing.value = true
            var loc: Location? = null
            try {
                loc = LocationHelper.getCurrentLocation(getApplication(), forceFresh = forceFresh)
                if (loc != null) {
                    LocationHelper.persistLocation(getApplication(), loc)
                    _currentLocation.value = loc
                    compassSensorManager.updateLocation(loc)
                    recordReliableOutdoorFix(loc)
                    updateDaytimeState()
                    val addr = LocationHelper.getAddressFromCoordinates(getApplication(), loc.latitude, loc.longitude)
                    _currentAddress.value = addr
                }
            } finally {
                _isGpsRefreshing.value = false
            }
            onComplete?.invoke(loc ?: _currentLocation.value)
        }
    }

    fun saveCurrentLocationAsParking(
        spotName: String = "My Parked Car",
        floorLevel: String = "",
        note: String = "",
        customLat: Double? = null,
        customLng: Double? = null,
        customAddress: String? = null,
        forceSaveAnyway: Boolean = false,
        photoUri: String? = null
    ) {
        viewModelScope.launch {
            _isGpsRefreshing.value = true
            try {
                val isCustomCoord = customLat != null && customLng != null

                // Attempt 1: Acquire current location
                var loc = if (isCustomCoord) {
                    _currentLocation.value
                } else {
                    _currentLocation.value ?: LocationHelper.getCurrentLocation(getApplication())
                }

                // If Attempt 1 came from balanced power (> 20m accuracy) or is stale (> 20s),
                // immediately fetch a fresh high-accuracy GPS fix so manual saves stay pinpoint accurate.
                val nowMs = System.currentTimeMillis()
                val locAgeMs = if (loc != null && loc.time > 0L) (nowMs - loc.time) else Long.MAX_VALUE
                val attempt1NeedsPinpoint = !isCustomCoord && (
                    loc == null || (!forceSaveAnyway && (loc.accuracy > 20f || locAgeMs > 20_000L))
                )
                if (attempt1NeedsPinpoint) {
                    val retryLoc = LocationHelper.getCurrentLocation(getApplication(), forceFresh = true)
                    if (retryLoc != null) {
                        val bestLoc = if (loc == null || retryLoc.accuracy <= loc.accuracy || locAgeMs > 20_000L) retryLoc else loc
                        loc = bestLoc
                        LocationHelper.persistLocation(getApplication(), bestLoc)
                        _currentLocation.value = bestLoc
                        recordReliableOutdoorFix(bestLoc)
                        updateDaytimeState()
                    }
                }

                val lat = customLat ?: loc?.latitude
                val lng = customLng ?: loc?.longitude

                // Second failure (still no signal after instant retry) -> check underground telemetry, else No Signal popup
                if (lat == null || lng == null) {
                    val underground = if (!isCustomCoord) {
                        detectUndergroundSignal(loc, floorLevel)
                    } else {
                        UndergroundDetectionResult(isUnderground = false)
                    }
                    _isGpsRefreshing.value = false
                    _gpsSignalErrorInfo.value = GpsSignalErrorInfo(
                        type = if (underground.isUnderground) GpsSignalErrorType.UNDERGROUND else GpsSignalErrorType.NO_SIGNAL,
                        accuracyMeters = 0f,
                        spotName = spotName,
                        floorLevel = floorLevel,
                        note = note,
                        customLat = customLat,
                        customLng = customLng,
                        customAddress = customAddress,
                        photoUri = photoUri,
                        entranceLat = underground.entranceLat,
                        entranceLng = underground.entranceLng,
                        entranceAccuracyMeters = underground.entranceAccuracyMeters
                    )
                    withContext(Dispatchers.Main) {
                        com.example.notification.ParkingNotificationHelper.showSystemNotification(
                            getApplication(),
                            currentStrings.appName,
                            currentStrings.notificationGpsAcquiring
                        )
                    }
                    return@launch
                }

                val alt = loc?.altitude ?: 0.0
                val accuracy = if (customLat != null && (loc == null || customLat != loc.latitude)) {
                    0f
                } else {
                    loc?.accuracy ?: 0f
                }

                // Second failure (still weak accuracy > 65m after instant retry) -> check underground telemetry, else Weak Signal popup
                if (!forceSaveAnyway && accuracy > 65f) {
                    val underground = if (!isCustomCoord) {
                        detectUndergroundSignal(loc, floorLevel)
                    } else {
                        UndergroundDetectionResult(isUnderground = false)
                    }
                    _isGpsRefreshing.value = false
                    _gpsSignalErrorInfo.value = GpsSignalErrorInfo(
                        type = if (underground.isUnderground) GpsSignalErrorType.UNDERGROUND else GpsSignalErrorType.WEAK_SIGNAL,
                        accuracyMeters = accuracy,
                        spotName = spotName,
                        floorLevel = floorLevel,
                        note = note,
                        customLat = customLat,
                        customLng = customLng,
                        customAddress = customAddress,
                        photoUri = photoUri,
                        entranceLat = underground.entranceLat,
                        entranceLng = underground.entranceLng,
                        entranceAccuracyMeters = underground.entranceAccuracyMeters
                    )
                    return@launch
                }

                _gpsSignalErrorInfo.value = null

                val address = if (!customAddress.isNullOrBlank()) {
                    customAddress
                } else {
                    LocationHelper.getAddressFromCoordinates(getApplication(), lat, lng)
                }

                val spot = ParkingSpot(
                    latitude = lat,
                    longitude = lng,
                    altitude = alt,
                    accuracyMeters = accuracy,
                    address = address,
                    spotName = spotName.ifBlank { currentStrings.myParkedCar },
                    floorLevel = floorLevel.trim(),
                    note = note,
                    photoUri = photoUri?.takeIf { it.isNotBlank() },
                    timestamp = System.currentTimeMillis(),
                    isAutoSaved = false,
                    bluetoothDeviceName = if (customLat != null) "Custom Location" else "Manual GPS Entry",
                    isActive = true
                )

                val id = repository.saveNewParkingSpot(spot)
                val saved = spot.copy(id = id)

                UndergroundEntranceTracker.clearPendingEntrance(getApplication())

                if (!isCustomCoord) {
                    _currentAddress.value = address
                }
                if (loc != null) {
                    _currentLocation.value = loc
                    recordReliableOutdoorFix(loc)
                }

                ParkingNotificationHelper.showCarParkedNotification(getApplication(), saved)
                _isGpsRefreshing.value = false

                if (!saved.isUndergroundFallback) {
                    withContext(Dispatchers.Main) {
                        com.example.notification.ParkingNotificationHelper.showSystemNotification(
                            getApplication(),
                            currentStrings.notificationParkingLocationSaved,
                            address
                        )
                    }
                }
            } finally {
                _isGpsRefreshing.value = false
            }
        }
    }

    fun updateSpotDetails(
        id: Long,
        newName: String,
        newFloor: String,
        newNote: String,
        meterMinutes: Int? = null,
        photoUri: String? = null,
        updatePhoto: Boolean = false
    ) {
        viewModelScope.launch {
            val current = repository.getSpotById(id) ?: activeSpot.value?.takeIf { it.id == id }
            if (current != null) {
                val meterExpiry = meterMinutes?.let { System.currentTimeMillis() + (it * 60 * 1000L) }
                    ?: current.meterExpiryTimestamp
                val newPhotoUri = if (updatePhoto) photoUri?.takeIf { it.isNotBlank() } else current.photoUri
                val updated = current.copy(
                    spotName = newName,
                    floorLevel = newFloor,
                    note = newNote,
                    photoUri = newPhotoUri,
                    meterExpiryTimestamp = meterExpiry
                )
                repository.updateParkingSpot(updated)
                if (updatePhoto) {
                    val oldUris = com.example.util.SpotPhotoStorage.parsePhotoUris(current.photoUri)
                    val keptSet = com.example.util.SpotPhotoStorage.parsePhotoUris(newPhotoUri).toSet()
                    val removed = oldUris.filterNot { it in keptSet }
                    if (removed.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            com.example.util.SpotPhotoStorage.deletePhotoFiles(getApplication(), removed)
                        }
                    }
                }
            }
        }
    }

    fun updateSpotNote(spotId: Long, newNote: String) {
        viewModelScope.launch {
            repository.updateSpotNote(spotId, newNote)
        }
    }

    fun updateHistorySpot(
        id: Long,
        name: String,
        floor: String,
        note: String,
        customLat: Double? = null,
        customLng: Double? = null,
        customAddress: String? = null,
        photoUri: String? = null,
        updatePhoto: Boolean = false
    ) {
        viewModelScope.launch {
            val spot = repository.getSpotById(id)
            if (spot != null) {
                val newPhotoUri = if (updatePhoto) photoUri?.takeIf { it.isNotBlank() } else spot.photoUri
                val updated = spot.copy(
                    spotName = name,
                    floorLevel = floor,
                    note = note,
                    photoUri = newPhotoUri,
                    latitude = customLat ?: spot.latitude,
                    longitude = customLng ?: spot.longitude,
                    address = customAddress ?: spot.address
                )
                repository.updateParkingSpot(updated)
                if (updatePhoto) {
                    val oldUris = com.example.util.SpotPhotoStorage.parsePhotoUris(spot.photoUri)
                    val keptSet = com.example.util.SpotPhotoStorage.parsePhotoUris(newPhotoUri).toSet()
                    val removed = oldUris.filterNot { it in keptSet }
                    if (removed.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            com.example.util.SpotPhotoStorage.deletePhotoFiles(getApplication(), removed)
                        }
                    }
                }
            }
        }
    }

    fun saveHistorySpotAndNavigateWaypoint(
        id: Long,
        name: String,
        floor: String,
        note: String,
        photoUri: String? = null,
        updatePhoto: Boolean = true
    ) {
        selectTab(AppTab.COMPASS_RADAR)
        viewModelScope.launch {
            val priorPhotoUri = repository.getSpotById(id)?.photoUri
            val updated = repository.updateSpotAndActivate(
                id = id,
                name = name,
                floor = floor,
                note = note,
                photoUri = photoUri,
                updatePhoto = updatePhoto
            )
            if (updatePhoto && priorPhotoUri != null && updated != null) {
                val oldUris = com.example.util.SpotPhotoStorage.parsePhotoUris(priorPhotoUri)
                val keptSet = com.example.util.SpotPhotoStorage.parsePhotoUris(updated.photoUri).toSet()
                val removed = oldUris.filterNot { it in keptSet }
                if (removed.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        com.example.util.SpotPhotoStorage.deletePhotoFiles(getApplication(), removed)
                    }
                }
            }
            startCompass()
            withContext(Dispatchers.Main) {
                val targetName = (updated?.spotName ?: name).ifBlank { currentStrings.parkedVehicle }
                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                    getApplication(),
                    currentStrings.appName,
                    String.format(currentStrings.notificationNavigatingTo, targetName)
                )
            }
        }
    }

    fun saveHistorySpotAndOpenMaps(
        context: Context,
        id: Long,
        name: String,
        floor: String,
        note: String,
        photoUri: String? = null,
        updatePhoto: Boolean = true
    ) {
        viewModelScope.launch {
            val spot = repository.getSpotById(id)
            if (spot != null) {
                val newPhotoUri = if (updatePhoto) photoUri?.takeIf { it.isNotBlank() } else spot.photoUri
                val updated = spot.copy(
                    spotName = name,
                    floorLevel = floor,
                    note = note,
                    photoUri = newPhotoUri
                )
                repository.updateParkingSpot(updated)
                if (updatePhoto) {
                    val oldUris = com.example.util.SpotPhotoStorage.parsePhotoUris(spot.photoUri)
                    val keptSet = com.example.util.SpotPhotoStorage.parsePhotoUris(newPhotoUri).toSet()
                    val removed = oldUris.filterNot { it in keptSet }
                    if (removed.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            com.example.util.SpotPhotoStorage.deletePhotoFiles(getApplication(), removed)
                        }
                    }
                }
                withContext(Dispatchers.Main) {
                    openGoogleMapsNavigation(context, updated)
                }
            }
        }
    }

    fun setActiveNavigationTarget(spot: ParkingSpot) {
        selectTab(AppTab.COMPASS_RADAR)
        viewModelScope.launch {
            repository.setActiveSpot(spot.id)
            startCompass()
            withContext(Dispatchers.Main) {
                val targetName = spot.spotName.ifBlank { currentStrings.parkedVehicle }
                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                    getApplication(),
                    currentStrings.appName,
                    String.format(currentStrings.notificationNavigatingTo, targetName)
                )
            }
        }
    }

    fun setParkingMeter(minutes: Int) {
        if (minutes <= 0) return
        viewModelScope.launch {
            val current = activeSpot.value
            val expiry = System.currentTimeMillis() + (minutes * 60 * 1000L)
            if (current != null) {
                repository.updateParkingSpot(current.copy(meterExpiryTimestamp = expiry))
            }
            withContext(Dispatchers.Main) {
                setTimerDuration(minutes * 60L)
                startParkingTimer()
                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                    getApplication(),
                    currentStrings.appName,
                    String.format(currentStrings.notificationMeterAlarmSet, minutes)
                )
            }
        }
    }

    fun getDistanceCoveredProgress(spotId: Long?, currentDistance: Float, isBtMode: Boolean = false): Float {
        if (_devSimulatedProgress.value != null) {
            return _devSimulatedProgress.value!!
        }
        if (!currentDistance.isFinite()) return 0f
        if (isBtMode) {
            val state = btProximityState.value
            if (!state.hasSignalLock) return 0.05f
            // Blend logarithmic distance progress (0.7m..16m) with real-time RSSI signal %
            // so the scalloped shape inflates smoothly just like AirTag / Find Hub proximity
            val distProgress = ((16f - currentDistance.coerceIn(0.7f, 16f)) / (16f - 0.7f)).coerceIn(0f, 1f)
            val sigProgress = (state.signalStrengthPercent / 100f).coerceIn(0f, 1f)
            return (distProgress * 0.55f + sigProgress * 0.45f).coerceIn(0.08f, 1.0f)
        }
        if (currentDistance <= 2.5f) return 1.0f
        val key = "max_dist_spot_${spotId ?: 0L}"
        val savedMax = prefs.getFloat(key, 0f)
        val maxDist = if (currentDistance > savedMax) {
            prefs.edit().putFloat(key, currentDistance).apply()
            currentDistance
        } else {
            savedMax
        }
        val effectiveMax = maxOf(maxDist, 15f)
        if (effectiveMax <= 2.5f) return 1.0f
        return ((effectiveMax - currentDistance) / (effectiveMax - 2.5f)).coerceIn(0f, 1f)
    }

    fun setDevSimulatedProgress(progress: Float?) {
        _devSimulatedProgress.value = progress?.coerceIn(0f, 1f)
    }

    fun resetDevSimulatedProgress() {
        _devSimulatedProgress.value = null
    }

    fun markCarFound() {
        viewModelScope.launch {
            val current = activeSpot.value ?: return@launch
            repository.updateParkingSpot(current.copy(isActive = false))
            prefs.edit().remove("max_dist_spot_${current.id}").apply()
            if (_isGeofenceAutoParkEnabled.value) {
                com.example.geofence.GeofenceManager.clearCandidateParkingState(getApplication())
                com.example.geofence.GeofenceManager.removeGeofences(getApplication())
            }
            compassSensorManager.setTargetBearing(null)
            compassSensorManager.cancelVibration()
            stopBtProximityFinder()
            stopRadarService()
            HapticHelper.performConfirmationHaptic(getApplication(), _hapticProfile.value)
        }
    }

    fun deleteSpot(id: Long) {
        viewModelScope.launch {
            val existingSpot = repository.getSpotById(id)
            val wasActive = existingSpot?.isActive == true || activeSpot.value?.id == id
            repository.deleteSpot(id)
            prefs.edit().remove("max_dist_spot_$id").apply()
            if (!existingSpot?.photoUri.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    com.example.util.SpotPhotoStorage.deletePhotoFiles(
                        getApplication(),
                        com.example.util.SpotPhotoStorage.parsePhotoUris(existingSpot?.photoUri)
                    )
                }
            }
            if (wasActive) {
                compassSensorManager.setTargetBearing(null)
                compassSensorManager.cancelVibration()
                stopBtProximityFinder()
                stopRadarService()
                try {
                    com.example.wear.WearDataLayerBridge.getInstance(getApplication()).syncParkingSpot(null)
                } catch (_: Throwable) {}
            }
            if (_pinnedSpotIds.value.contains(id)) {
                val updated = _pinnedSpotIds.value - id
                _pinnedSpotIds.value = updated
                prefs.edit().putStringSet("pinned_spot_ids", updated.map { it.toString() }.toSet()).apply()
            }
        }
    }

    fun clearHistory(keepPinned: Boolean = true) {
        viewModelScope.launch {
            val activeId = activeSpot.value?.id ?: repository.getActiveSpotDirect()?.id
            val pinned = if (keepPinned) _pinnedSpotIds.value.toList() else emptyList()
            val willDeleteActive = activeId != null && !pinned.contains(activeId)
            repository.clearHistory(pinned)
            val remainingPhotoUris = repository.getAllSpotsDirect().map { it.photoUri }
            withContext(Dispatchers.IO) {
                com.example.util.SpotPhotoStorage.cleanupOrphanedPhotos(getApplication(), remainingPhotoUris)
            }
            if (willDeleteActive) {
                compassSensorManager.setTargetBearing(null)
                compassSensorManager.cancelVibration()
                stopBtProximityFinder()
                stopRadarService()
                try {
                    com.example.wear.WearDataLayerBridge.getInstance(getApplication()).syncParkingSpot(null)
                } catch (_: Throwable) {}
            }
            if (!keepPinned) {
                _pinnedSpotIds.value = emptySet()
                prefs.edit().remove("pinned_spot_ids").apply()
            }
        }
    }

    // Bluetooth Car Device Management
    private suspend fun refreshMonitoredBtCache() {
        try {
            val monitored = repository.getMonitoredDevicesDirect()
            BluetoothDeviceHelper.updateMonitoredDevicesCache(getApplication(), monitored.map { it.address })
        } catch (_: Throwable) {}
    }

    fun syncSystemPairedDevices() {
        viewModelScope.launch {
            val systemBonded = BluetoothDeviceHelper.getSystemBondedDevices(getApplication())
            if (!systemBonded.isNullOrEmpty()) {
                val existing = repository.getAllDevicesDirect()
                val existingMap = existing.associateBy { it.address.uppercase() }
                val bondedAddresses = systemBonded.map { it.address.uppercase() }.toSet()

                // Register or update currently paired devices from the phone
                systemBonded.forEach { dev ->
                    val found = existingMap[dev.address.uppercase()]
                    val isCar = BluetoothDeviceHelper.isCarDevice(dev.name, dev.deviceType) ||
                            (dev.originalName.isNotBlank() && BluetoothDeviceHelper.isCarDevice(dev.originalName, dev.deviceType))

                    if (found == null) {
                        repository.registerBluetoothDevice(
                            dev.copy(
                                originalName = dev.name,
                                isMonitoredCar = isCar
                            ),
                            setAsPrimary = isCar
                        )
                    } else {
                        // Preserve user custom renaming, original hardware name, and explicit monitoring toggle
                        val origName = if (found.originalName.isNotBlank()) found.originalName else dev.name
                        val effectiveName = if (found.isCustomRenamed) found.name else dev.name
                        val effectiveDeviceType = if (isCar) "Car Audio / Infotainment" else found.deviceType
                        if (found.name != effectiveName ||
                            found.originalName != origName ||
                            found.deviceType != effectiveDeviceType
                        ) {
                            repository.updateBluetoothDevice(
                                found.copy(
                                    name = effectiveName,
                                    originalName = origName,
                                    deviceType = effectiveDeviceType
                                )
                            )
                        }
                    }
                }

                // Remove hardware devices that are no longer paired, while keeping custom virtual (AA:BB:CC) entries
                existing.forEach { dev ->
                    val upperAddr = dev.address.uppercase()
                    if (!upperAddr.startsWith("AA:BB:CC") && !bondedAddresses.contains(upperAddr)) {
                        repository.deleteBluetoothDevice(dev.address)
                    }
                }
            }
            refreshMonitoredBtCache()
        }
    }

    fun selectPrimaryCarDevice(address: String) {
        viewModelScope.launch {
            repository.selectPrimaryCarDevice(address)
            refreshMonitoredBtCache()
            val devices = allDevices.value
            val selected = devices.find { it.address == address }
            withContext(Dispatchers.Main) {
                val deviceName = selected?.name ?: "Device"
                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                    getApplication(),
                    currentStrings.appName,
                    String.format(currentStrings.notificationDeviceEnabledAutoPark, deviceName)
                )
            }
        }
    }

    fun toggleMonitoredDevice(address: String, isMonitored: Boolean) {
        viewModelScope.launch {
            repository.setDeviceMonitored(address, isMonitored)
            refreshMonitoredBtCache()
        }
    }

    fun renameBluetoothDevice(address: String, newName: String) {
        viewModelScope.launch {
            repository.renameBluetoothDevice(address, newName.trim())
        }
    }

    fun deleteBluetoothDevice(address: String) {
        viewModelScope.launch {
            repository.deleteBluetoothDevice(address)
            refreshMonitoredBtCache()
        }
    }

    fun registerNewDevice(name: String, address: String, deviceType: String) {
        viewModelScope.launch {
            repository.registerBluetoothDevice(
                BluetoothCarDevice(
                    address = address,
                    name = name,
                    isMonitoredCar = true,
                    deviceType = deviceType
                ),
                setAsPrimary = false
            )
            refreshMonitoredBtCache()
            withContext(Dispatchers.Main) {
                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                    getApplication(),
                    currentStrings.appName,
                    String.format(currentStrings.notificationDeviceAddedAutoPark, name)
                )
            }
        }
    }

    fun openSystemBluetoothSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            com.example.notification.ParkingNotificationHelper.showSystemNotification(
                getApplication(),
                currentStrings.appName,
                currentStrings.notificationOpenBluetoothSettings
            )
        }
    }

    fun simulateBluetoothDisconnect(deviceName: String, deviceAddress: String) {
        val intent = Intent("com.example.autopark.ACTION_SIMULATE_DISCONNECT").apply {
            setPackage(getApplication<Application>().packageName)
            putExtra("simulated_name", deviceName)
            putExtra("simulated_address", deviceAddress)
            val currentActive = activeSpot.value
            val loc = _currentLocation.value ?: LocationHelper.lastKnownLocation
            if (loc != null && (loc.latitude != 0.0 || loc.longitude != 0.0)) {
                // If an active parking spot is already saved at these coordinates, add a realistic movement offset (~200m)
                // so the new second BT disconnect is correctly recorded as a new parking destination
                val isSameAsActive = currentActive != null &&
                        kotlin.math.abs(currentActive.latitude - loc.latitude) < 0.0001 &&
                        kotlin.math.abs(currentActive.longitude - loc.longitude) < 0.0001
                val lat = if (isSameAsActive) loc.latitude + 0.002 else loc.latitude
                val lng = if (isSameAsActive) loc.longitude + 0.002 else loc.longitude
                putExtra("simulated_lat", lat)
                putExtra("simulated_lng", lng)
                putExtra("simulated_alt", loc.altitude)
                putExtra("simulated_accuracy", loc.accuracy)
            } else if (currentActive != null) {
                putExtra("simulated_lat", currentActive.latitude + 0.002)
                putExtra("simulated_lng", currentActive.longitude + 0.002)
            } else {
                putExtra("simulated_lat", 37.4220)
                putExtra("simulated_lng", -122.0841)
            }
        }
        getApplication<Application>().sendBroadcast(intent)
    }

    fun testBluetoothParkingAutoSave() {
        viewModelScope.launch(Dispatchers.IO) {
            val monitored = repository.getSelectedCarDevice()
                ?: repository.getMonitoredDevicesDirect().firstOrNull()
            val targetName = monitored?.name ?: "Bluetooth Car (Test)"
            val targetAddress = monitored?.address ?: "00:11:22:33:44:55"
            simulateBluetoothDisconnect(targetName, targetAddress)
        }
    }

    fun openGoogleMapsNavigation(context: Context, spot: ParkingSpot? = activeSpot.value) {
        if (spot == null) {
            com.example.notification.ParkingNotificationHelper.showSystemNotification(
                getApplication(),
                currentStrings.appName,
                currentStrings.notificationNoActiveSpotToNavigate
            )
            return
        }
        val lat = spot.latitude
        val lng = spot.longitude
        val label = Uri.encode(spot.spotName.ifBlank { "Parked Car" })

        // 1. Direct Turn-by-Turn walking navigation in Google Maps app
        val mapsAppUri = Uri.parse("google.navigation:q=$lat,$lng&mode=w")
        val mapsAppIntent = Intent(Intent.ACTION_VIEW, mapsAppUri).apply {
            setPackage("com.google.android.apps.maps")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

        // 2. Generic Geo intent (opens any installed map application)
        val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($label)")
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

        // 3. Universal Google Maps Web Directions URL (opens in Google Maps or default browser)
        val browserUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng&travelmode=walking")
        val browserIntent = Intent(Intent.ACTION_VIEW, browserUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

        try {
            context.startActivity(mapsAppIntent)
        } catch (e1: Exception) {
            // Only launch geo: intent if an external map app (not Pixel Parking itself) handles it
            val externalGeoHandler = try {
                context.packageManager.queryIntentActivities(geoIntent, 0)
                    .firstOrNull { it.activityInfo?.packageName != context.packageName }
            } catch (_: Throwable) {
                null
            }
            if (externalGeoHandler != null) {
                try {
                    geoIntent.setPackage(externalGeoHandler.activityInfo.packageName)
                    context.startActivity(geoIntent)
                    return
                } catch (_: Exception) {}
            }
            try {
                context.startActivity(browserIntent)
            } catch (e3: Exception) {
                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                    getApplication(),
                    currentStrings.appName,
                    currentStrings.notificationCouldNotOpenMaps
                )
            }
        }
    }

    fun shareParkingLocation(context: Context, spot: ParkingSpot? = null, linkOnly: Boolean = false) {
        val isGreek = _appLanguage.value == AppLanguage.GREEK
        val targetSpot = spot ?: activeSpot.value ?: allSpots.value.firstOrNull()
        if (targetSpot != null) {
            val mapsUrl = "https://maps.google.com/?q=${targetSpot.latitude},${targetSpot.longitude}"
            val displaySpotName = localizeSpotName(targetSpot.spotName, currentStrings)
            val shareText = if (linkOnly) {
                mapsUrl
            } else {
                buildString {
                    append("📍 $displaySpotName\n")
                    if (targetSpot.address.isNotBlank()) append("${targetSpot.address}\n")
                    if (targetSpot.floorLevel.isNotBlank()) {
                        val displayFloor = localizeFloor(targetSpot.floorLevel, currentStrings)
                        append("${currentStrings.floor}: $displayFloor\n")
                    }
                    if (targetSpot.note.isNotBlank()) {
                        append("${currentStrings.notes}: ${targetSpot.note}\n")
                    }
                    append(mapsUrl)
                }
            }

            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, displaySpotName)
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            val chooserTitle = if (isGreek) "Κοινοποίηση θέσης στάθμευσης" else "Share Parking Location"
            val chooserIntent = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(chooserIntent)
            } catch (e: Exception) {
                val errMsg = if (isGreek) "Αδυναμία ανοίγματος μενού κοινοποίησης" else "Could not open share menu"
                Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
            }
            return
        }

        // Fallback: Share current GPS location if no spot saved yet
        val loc = currentLocation.value
        if (loc != null) {
            val myLocTitle = if (isGreek) "Η τρέχουσα τοποθεσία μου" else "My Current Location"
            val shareText = "📍 $myLocTitle\n" +
                    (if (currentAddress.value.isNotBlank()) "${currentAddress.value}\n" else "") +
                    "https://maps.google.com/?q=${loc.latitude},${loc.longitude}"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, myLocTitle)
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            val chooserTitle = if (isGreek) "Κοινοποίηση τοποθεσίας" else "Share Location"
            val chooserIntent = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(chooserIntent)
            } catch (e: Exception) {
                val errMsg = if (isGreek) "Αδυναμία ανοίγματος μενού κοινοποίησης" else "Could not open share menu"
                Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
            }
        } else {
            val noLocMsg = if (isGreek) "Δεν υπάρχει θέση στάθμευσης ή τοποθεσία GPS για κοινοποίηση" else "No parking spot or GPS location to share"
            Toast.makeText(context, noLocMsg, Toast.LENGTH_SHORT).show()
        }
    }


    fun toggleRadarService() {
        val current = activeSpot.value ?: return
        if (isRadarServiceRunning.value) {
            ParkingRadarService.stop(getApplication())
        } else {
            val dist = navigationTelemetry.value.formattedDistance
            val displaySpot = localizeSpotName(current.spotName, currentStrings)
            val hasFloor = current.floorLevel.isNotBlank()
            val subtitle = if (hasFloor) {
                val displayFloor = localizeFloor(current.floorLevel, currentStrings)
                "$dist • ${currentStrings.notificationFloorLabel} $displayFloor"
            } else {
                dist
            }
            ParkingRadarService.start(getApplication(), displaySpot, subtitle)
        }
    }

    fun stopRadarService() {
        ParkingRadarService.stop(getApplication())
    }



    fun unlockDeveloperMode() {
        _isDeveloperUnlocked.value = true
        prefs.edit().putBoolean("dev_mode_unlocked", true).apply()
    }

    fun setDevMockGpsEnabled(enabled: Boolean) {
        _isDevMockGpsEnabled.value = enabled
        prefs.edit().putBoolean("dev_mock_gps", enabled).apply()
    }

    fun setBtProximityEnabled(enabled: Boolean) {
        _isBtProximityEnabled.value = enabled
        prefs.edit().putBoolean("bt_proximity_enabled", enabled).apply()
        if (!enabled) {
            stopBtProximityFinder()
        }
    }

    fun setBtDisconnectTestEnabled(enabled: Boolean) {
        _isBtDisconnectTestEnabled.value = enabled
        prefs.edit().putBoolean("bt_disconnect_test_enabled", enabled).apply()
    }

    fun setDevHapticDiagnostics(enabled: Boolean) {
        _isDevHapticDiagnostics.value = enabled
        prefs.edit().putBoolean("dev_haptic_diag", enabled).apply()
    }

    fun setParkingTimerFeatureEnabled(enabled: Boolean) {
        _isParkingTimerFeatureEnabled.value = enabled
        prefs.edit().putBoolean("parking_timer_feature_enabled", enabled).apply()
        if (!enabled) {
            // Optional: reset or stop timer if disabled while running
            resetTimerToZero()
        }
    }

    fun setDevCapyCarsEnabled(enabled: Boolean) {
        _isDevCapyCarsEnabled.value = enabled
        prefs.edit().putBoolean("dev_capy_cars_enabled", enabled).apply()
        if (!enabled && _carBadgeStyle.value == CarBadgeStyle.CAPY) {
            setCarBadgeStyle(CarBadgeStyle.MATERIAL)
        }
    }

    fun setDevCapyGameEnabled(enabled: Boolean) {
        _isDevCapyGameEnabled.value = enabled
        prefs.edit().putBoolean("dev_capy_game_enabled", enabled).apply()
    }

    fun setDevGeofenceAfterBtEnabled(enabled: Boolean) {
        _isDevGeofenceAfterBtEnabled.value = enabled
        autoParkPrefs.edit().putBoolean(com.example.geofence.GeofenceManager.KEY_DEV_ALLOW_GEOFENCE_AFTER_BT, enabled).apply()
    }

    fun setDevBtWalkAwayDedupEnabled(enabled: Boolean) {
        _isDevBtWalkAwayDedupEnabled.value = enabled
        com.example.geofence.GeofenceManager.setBluetoothWalkAwayDedupEnabled(getApplication(), enabled)
    }

    fun setDevTextWeight(weight: Int) {
        val clamped = weight.coerceIn(100, 900)
        _devTextWeight.value = clamped
        prefs.edit().putInt("dev_text_weight", clamped).apply()
    }

    fun setDevSimpleScrollEnabled(enabled: Boolean) {
        _isDevSimpleScrollEnabled.value = enabled
        prefs.edit().putBoolean("dev_simple_scroll_enabled", enabled).apply()
    }

    fun setDevFunWalkAwayIcon(enabled: Boolean) {
        _isDevFunWalkAwayIcon.value = enabled
        prefs.edit().putBoolean("dev_fun_walk_away_icon", enabled).apply()
    }

    fun setDevFunSettingsIcons(enabled: Boolean) {
        _isDevFunSettingsIcons.value = enabled
        prefs.edit().putBoolean("dev_fun_settings_icons", enabled).apply()
    }

    fun setDevSmoothThemeTransitionEnabled(enabled: Boolean) {
        _isDevSmoothThemeTransitionEnabled.value = enabled
        prefs.edit().putBoolean("dev_smooth_theme_transition", enabled).apply()
    }

    fun setDevExpressiveMapsEnabled(enabled: Boolean) {
        _isDevExpressiveMapsEnabled.value = enabled
        prefs.edit().putBoolean("dev_expressive_maps_enabled", enabled).apply()
    }

    fun setDevCustomFarAwayCoordsEnabled(enabled: Boolean) {
        _isCustomFarAwayCoordsEnabled.value = enabled
        prefs.edit().putBoolean("dev_custom_far_away_coords_enabled", enabled).apply()
    }

    fun setCustomFarAwayCoordsInput(input: String) {
        _customFarAwayCoordsInput.value = input
        prefs.edit().putString("dev_custom_far_away_coords_input", input).apply()
    }

    fun applyCustomFarAwayCoordinates(
        coordsText: String,
        startNavigation: Boolean = false,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val parsed = CoordinateParser.parseSuspend(coordsText)
            if (parsed == null) {
                withContext(Dispatchers.Main) {
                    onResult?.invoke(false, "Invalid coordinates format. Use 'lat, lng' or Google Maps link.")
                }
                return@launch
            }

            val address = LocationHelper.getAddressFromCoordinates(
                getApplication(),
                parsed.latitude,
                parsed.longitude
            )
            val spotName = when {
                !parsed.label.isNullOrBlank() -> parsed.label.trim()
                !address.isNullOrBlank() && !address.contains("Unknown", ignoreCase = true) && !address.contains("Unable", ignoreCase = true) -> address.trim()
                else -> "Custom Far Away Spot"
            }

            val spot = ParkingSpot(
                latitude = parsed.latitude,
                longitude = parsed.longitude,
                altitude = 0.0,
                accuracyMeters = 5.0f,
                address = address,
                spotName = spotName,
                floorLevel = "",
                note = "Dev Custom Coordinates",
                timestamp = System.currentTimeMillis(),
                isAutoSaved = false,
                bluetoothDeviceAddress = "DEV_CUSTOM_FAR_AWAY",
                bluetoothDeviceName = "Custom Coordinates",
                isActive = true
            )

            val id = repository.saveNewParkingSpot(spot)
            val saved = spot.copy(id = id)

            withContext(Dispatchers.Main) {
                if (startNavigation) {
                    selectTab(AppTab.COMPASS_RADAR)
                    startCompass()
                }

                val isGreek = _appLanguage.value == AppLanguage.GREEK
                ParkingNotificationHelper.showCarParkedNotification(getApplication(), saved)
                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                    getApplication(),
                    currentStrings.appName,
                    if (isGreek) "Αποθηκεύτηκε θέση στάθμευσης: $spotName" else "Saved parking location: $spotName"
                )
                onResult?.invoke(
                    true,
                    if (isGreek) {
                        "Αποθηκεύτηκε θέση: $spotName (${String.format(java.util.Locale.US, "%.4f, %.4f", parsed.latitude, parsed.longitude)})"
                    } else {
                        "Parking spot saved: $spotName (${String.format(java.util.Locale.US, "%.4f, %.4f", parsed.latitude, parsed.longitude)})"
                    }
                )
            }
        }
    }

    fun importSharedCoordinates(
        rawTextOrUri: String,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val isGreek = _appLanguage.value == AppLanguage.GREEK
            val isLikelyUrl = rawTextOrUri.contains("http://", ignoreCase = true) || rawTextOrUri.contains("https://", ignoreCase = true)
            if (isLikelyUrl) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        getApplication(),
                        if (isGreek) "Ανάλυση τοποθεσίας Google Maps..." else "Resolving Google Maps location...",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val parsed = CoordinateParser.parseSuspend(rawTextOrUri)
            if (parsed == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        getApplication(),
                        if (isGreek) "Δεν βρέθηκαν έγκυρες συντεταγμένες στο περιεχόμενο" else "Could not find valid coordinates in shared content",
                        Toast.LENGTH_SHORT
                    ).show()
                    onComplete?.invoke(false)
                }
                return@launch
            }

            val address = LocationHelper.getAddressFromCoordinates(
                getApplication(),
                parsed.latitude,
                parsed.longitude
            )
            val spotName = when {
                !parsed.label.isNullOrBlank() -> parsed.label.trim()
                !address.isNullOrBlank() && !address.contains("Unknown", ignoreCase = true) && !address.contains("Unable", ignoreCase = true) -> address.trim()
                else -> if (isGreek) "Κοινοποιημένη θέση στάθμευσης" else "Shared Parking Spot"
            }

            val spot = ParkingSpot(
                latitude = parsed.latitude,
                longitude = parsed.longitude,
                altitude = 0.0,
                accuracyMeters = 5.0f,
                address = address,
                spotName = spotName,
                floorLevel = "",
                note = "Far Away Spot (Shared Maps Link)",
                timestamp = System.currentTimeMillis(),
                isAutoSaved = false,
                bluetoothDeviceAddress = "DEV_CUSTOM_FAR_AWAY",
                bluetoothDeviceName = "Custom Coordinates",
                isActive = true
            )

            val id = repository.saveNewParkingSpot(spot)
            val saved = spot.copy(id = id)

            withContext(Dispatchers.Main) {
                // Automatically start navigation and open the Waypoint tab
                selectTab(AppTab.COMPASS_RADAR)
                startCompass()

                ParkingNotificationHelper.showCarParkedNotification(getApplication(), saved)
                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                    getApplication(),
                    currentStrings.appName,
                    if (isGreek) "Πλοήγηση προς απομακρυσμένη θέση: $spotName" else "Navigating to far away spot: $spotName"
                )
                Toast.makeText(
                    getApplication(),
                    if (isGreek) {
                        "Αποθηκεύτηκε απομακρυσμένη θέση: $spotName! Πλοήγηση μέσω Waypoint..."
                    } else {
                        "Far away spot saved: $spotName! Navigating via Waypoint radar..."
                    },
                    Toast.LENGTH_LONG
                ).show()

                onComplete?.invoke(true)
            }
        }
    }

    fun setGeofenceAutoParkEnabled(enabled: Boolean) {
        _isGeofenceAutoParkEnabled.value = enabled
        prefs.edit().putBoolean("geofence_auto_park_enabled", enabled).apply()
        autoParkPrefs.edit().putBoolean(com.example.geofence.GeofenceManager.KEY_GEOFENCE_ENABLED, enabled).apply()
        if (enabled) {
            com.example.geofence.GeofenceManager.startGeofenceWalkingAutoPark(getApplication())
        } else {
            com.example.geofence.GeofenceManager.stopGeofenceWalkingAutoPark(getApplication())
        }
    }

    fun simulateGeofenceExit() {
        viewModelScope.launch(Dispatchers.IO) {
            val loc = _currentLocation.value ?: activeSpot.value?.let {
                Location("car_spot").apply {
                    latitude = it.latitude
                    longitude = it.longitude
                }
            } ?: LocationHelper.getCurrentLocation(getApplication())
            val lat = if (loc != null && loc.latitude != 0.0) loc.latitude else 37.4220
            val lng = if (loc != null && loc.longitude != 0.0) loc.longitude else -122.0841
            com.example.geofence.GeofenceManager.simulateGeofenceExit(getApplication(), lat, lng)
        }
    }

    fun startBtProximityFinder(device: BluetoothCarDevice, useActiveSpotGps: Boolean = true): Boolean {
        val curLoc = _currentLocation.value
        val spot = if (useActiveSpotGps) {
            activeSpot.value?.takeIf { s ->
                val addrMatch = !s.bluetoothDeviceAddress.isNullOrBlank() &&
                    s.bluetoothDeviceAddress.equals(device.address, ignoreCase = true)
                val nameMatch = !s.bluetoothDeviceName.isNullOrBlank() &&
                    s.bluetoothDeviceName.equals(device.name, ignoreCase = true)
                addrMatch || nameMatch || device.isMonitoredCar
            }
        } else {
            null
        }
        val started = bluetoothProximityManager.startProximityFinder(
            device = device,
            currentPhoneLat = curLoc?.latitude,
            currentPhoneLng = curLoc?.longitude,
            spotLat = spot?.latitude,
            spotLng = spot?.longitude,
            locationProvider = { _currentLocation.value }
        )
        if (started) {
            startCompass()
            syncForegroundLocationTier()
        }
        return started
    }

    fun stopBtProximityFinder() {
        prefs.edit().remove("max_dist_bt_proximity").apply()
        bluetoothProximityManager.stopProximityFinder()
        syncForegroundLocationTier()
    }

    fun startNearbyBtScan() {
        bluetoothProximityManager.startNearbyScan()
    }

    fun stopNearbyBtScan() {
        bluetoothProximityManager.stopNearbyScan()
    }

    fun calibrateBtProximityAt1Meter(): Boolean {
        return bluetoothProximityManager.calibrateAtOneMeter()
    }

    fun hasBluetoothScanPermissions(): Boolean {
        return bluetoothProximityManager.hasBluetoothPermissions()
    }

    // --- Parking & Charging Timer Methods ---

    private fun persistTimerState() {
        val R = com.example.receiver.ParkingTimerAlarmReceiver
        prefs.edit()
            .putLong(R.KEY_TIMER_TOTAL_SECONDS, _timerTotalSeconds.value)
            .putLong(R.KEY_TIMER_REMAINING_SECONDS, _timerRemainingSeconds.value)
            .putLong(R.KEY_TIMER_END_TIMESTAMP, _timerEndTimestamp.value ?: 0L)
            .putBoolean(R.KEY_TIMER_IS_RUNNING, _timerIsRunning.value)
            .putBoolean(R.KEY_TIMER_IS_PAUSED, _timerIsPaused.value)
            .putBoolean(R.KEY_TIMER_IS_STOPPED, _timerIsStopped.value)
            .putBoolean(R.KEY_TIMER_ALARM_ACTIVE, _isAlarmActive.value)
            .putString(R.KEY_TIMER_TRIGGERED_ALERTS, _timerAlertsTriggered.value.sorted().joinToString(","))
            .apply()
    }

    private fun recomputeTriggeredAlerts(remainingSeconds: Long) {
        val triggered = _timerRemindersMinutes.value
            .filter { it > 0 && remainingSeconds <= it * 60L }
            .toSet()
        _timerAlertsTriggered.value = triggered
        com.example.receiver.ParkingTimerAlarmReceiver.saveTriggeredAlertMinutes(getApplication(), triggered)
    }

    private fun rescheduleTimerAlarmsIfRunning() {
        val app = getApplication<Application>()
        val endTs = _timerEndTimestamp.value
        if (_timerIsRunning.value && endTs != null && endTs > System.currentTimeMillis()) {
            com.example.receiver.ParkingTimerAlarmReceiver.scheduleAlarms(
                context = app,
                endTimestampMs = endTs,
                reminderMinutes = _timerRemindersMinutes.value,
                alreadyTriggeredMinutes = _timerAlertsTriggered.value
            )
        } else {
            com.example.receiver.ParkingTimerAlarmReceiver.cancelAllAlarms(app)
        }
    }

    fun syncTimerStateFromPrefs() {
        val app = getApplication<Application>()
        val R = com.example.receiver.ParkingTimerAlarmReceiver
        val savedRunning = prefs.getBoolean(R.KEY_TIMER_IS_RUNNING, false)
        val savedPaused = prefs.getBoolean(R.KEY_TIMER_IS_PAUSED, false)
        val savedStopped = prefs.getBoolean(R.KEY_TIMER_IS_STOPPED, false)
        val savedAlarmActive = prefs.getBoolean(R.KEY_TIMER_ALARM_ACTIVE, false) || com.example.util.AlarmSoundHelper.isAlarmActive()
        val savedEndTs = prefs.getLong(R.KEY_TIMER_END_TIMESTAMP, 0L)
        val savedTotal = prefs.getLong(R.KEY_TIMER_TOTAL_SECONDS, 0L).coerceIn(0L, 24 * 3600L)
        val savedRemaining = prefs.getLong(R.KEY_TIMER_REMAINING_SECONDS, 0L).coerceIn(0L, 24 * 3600L)

        if (savedAlarmActive) {
            timerJob?.cancel()
            _timerIsRunning.value = false
            _timerIsPaused.value = false
            _timerIsStopped.value = false
            _timerEndTimestamp.value = null
            _timerRemainingSeconds.value = 0L
            _timerTotalSeconds.value = 0L
            _isAlarmActive.value = true
            return
        }

        if (savedRunning && savedEndTs > 0L) {
            val now = System.currentTimeMillis()
            val remaining = ((savedEndTs - now + 500L) / 1000L).coerceAtLeast(0L)
            if (remaining > 0L) {
                _timerTotalSeconds.value = maxOf(savedTotal, remaining).coerceIn(0L, 24 * 3600L)
                _timerRemainingSeconds.value = remaining
                _timerEndTimestamp.value = savedEndTs
                _timerIsRunning.value = true
                _timerIsPaused.value = false
                _timerIsStopped.value = false
                _isAlarmActive.value = false
                _timerAlertsTriggered.value = R.getTriggeredAlertMinutes(app)
                startTimerTickerLoop()
                rescheduleTimerAlarmsIfRunning()
            } else {
                // Timer expired while app was dead or backgrounded
                R.triggerTimerExpiration(app)
                timerJob?.cancel()
                _timerIsRunning.value = false
                _timerIsPaused.value = false
                _timerIsStopped.value = false
                _timerEndTimestamp.value = null
                _timerRemainingSeconds.value = 0L
                _timerTotalSeconds.value = 0L
                _isAlarmActive.value = true
            }
            return
        }

        if ((savedPaused || savedStopped) && savedRemaining > 0L) {
            timerJob?.cancel()
            _timerTotalSeconds.value = maxOf(savedTotal, savedRemaining).coerceIn(0L, 24 * 3600L)
            _timerRemainingSeconds.value = savedRemaining
            _timerEndTimestamp.value = null
            _timerIsRunning.value = false
            _timerIsPaused.value = savedPaused
            _timerIsStopped.value = savedStopped
            _isAlarmActive.value = false
            return
        }

        // Clean zero state when no timer is active, paused, stopped, or ringing in persisted prefs
        timerJob?.cancel()
        _timerIsRunning.value = false
        _timerIsPaused.value = false
        _timerIsStopped.value = false
        _isAlarmActive.value = false
        _timerRemainingSeconds.value = 0L
        _timerTotalSeconds.value = 0L
        _timerEndTimestamp.value = null
    }

    private fun startTimerTickerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var lastNotifiedRemaining = _timerRemainingSeconds.value
            while (_timerIsRunning.value && _timerRemainingSeconds.value > 0L) {
                kotlinx.coroutines.delay(1000L)
                if (!_timerIsRunning.value) break
                val endTs = _timerEndTimestamp.value
                val remaining = if (endTs != null) {
                    ((endTs - System.currentTimeMillis() + 500L) / 1000L).coerceAtLeast(0L)
                } else {
                    (_timerRemainingSeconds.value - 1L).coerceAtLeast(0L)
                }
                _timerRemainingSeconds.value = remaining

                // Throttle ongoing notification IPC updates (every 15s when > 60s, every 5s in final minute)
                val notifIntervalSec = if (remaining <= 60L) 5L else 15L
                if (remaining > 0L && (lastNotifiedRemaining - remaining) >= notifIntervalSec) {
                    lastNotifiedRemaining = remaining
                    com.example.notification.ParkingNotificationHelper.showOngoingTimerNotification(getApplication(), remaining)
                }

                // Threshold-based early reminder check (resilient to tick jitter & Doze skips; deduped with AlarmManager)
                if (remaining > 0L) {
                    val triggeredMutable = _timerAlertsTriggered.value.toMutableSet()
                    var triggeredChanged = false
                    for (alertMin in _timerRemindersMinutes.value) {
                        if (alertMin > 0 && remaining <= alertMin * 60L && !triggeredMutable.contains(alertMin)) {
                            triggeredMutable.add(alertMin)
                            triggeredChanged = true
                            if (com.example.receiver.ParkingTimerAlarmReceiver.markAlertTriggeredIfNew(getApplication(), alertMin)) {
                                com.example.notification.ParkingNotificationHelper.showSystemNotification(
                                    getApplication(),
                                    currentStrings.notificationTimerAlertTitle,
                                    String.format(currentStrings.notificationTimerAlertBody, alertMin)
                                )
                                try {
                                    HapticHelper.getVibrator(getApplication())?.let { v ->
                                        if (v.hasVibrator()) {
                                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                                v.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 300, 200, 300), -1))
                                            } else {
                                                @Suppress("DEPRECATION")
                                                v.vibrate(longArrayOf(0, 300, 200, 300), -1)
                                            }
                                        }
                                    }
                                } catch (_: Throwable) {}
                            }
                        }
                    }
                    if (triggeredChanged) {
                        _timerAlertsTriggered.value = triggeredMutable
                    }
                }

                if (remaining <= 0L) {
                    com.example.receiver.ParkingTimerAlarmReceiver.triggerTimerExpiration(getApplication())
                    _timerIsRunning.value = false
                    _timerIsPaused.value = false
                    _timerIsStopped.value = false
                    _isAlarmActive.value = true
                    _timerRemainingSeconds.value = 0L
                    _timerTotalSeconds.value = 0L
                    _timerEndTimestamp.value = null
                    break
                }
            }
        }
    }

    fun openParkingTimer() {
        _showTimerDialog.value = true
    }

    fun closeParkingTimer() {
        _showTimerDialog.value = false
    }

    fun startParkingTimer(): Boolean {
        if (_timerRemainingSeconds.value <= 0L && _timerTotalSeconds.value <= 0L) {
            resetTimerToZero()
            return false
        }
        if (_timerRemainingSeconds.value <= 0L) {
            _timerRemainingSeconds.value = _timerTotalSeconds.value
        }
        if (_timerRemainingSeconds.value <= 0L) {
            resetTimerToZero()
            return false
        }
        val endTs = System.currentTimeMillis() + (_timerRemainingSeconds.value * 1000L)
        _timerIsRunning.value = true
        _timerIsPaused.value = false
        _timerIsStopped.value = false
        _isAlarmActive.value = false
        _timerEndTimestamp.value = endTs
        com.example.util.AlarmSoundHelper.stopAlarm(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerExpiredNotification(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerStoppedNotification(getApplication())
        com.example.notification.ParkingNotificationHelper.showOngoingTimerNotification(getApplication(), _timerRemainingSeconds.value)

        // Sync with active spot if present
        activeSpot.value?.let { spot ->
            viewModelScope.launch {
                repository.updateParkingSpot(spot.copy(meterExpiryTimestamp = endTs))
            }
        }

        // Mark alerts >= remaining duration as already triggered so we never fire past reminders
        recomputeTriggeredAlerts(_timerRemainingSeconds.value)
        persistTimerState()
        rescheduleTimerAlarmsIfRunning()
        startTimerTickerLoop()
        return true
    }

    fun pauseParkingTimer() {
        _timerIsRunning.value = false
        _timerIsPaused.value = true
        _timerIsStopped.value = false
        _timerEndTimestamp.value = null
        timerJob?.cancel()
        com.example.receiver.ParkingTimerAlarmReceiver.cancelAllAlarms(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
        persistTimerState()
    }

    fun stopParkingTimerWithNotification() {
        val hadRunning = _timerIsRunning.value || _timerRemainingSeconds.value > 0
        _timerIsRunning.value = false
        _timerIsPaused.value = false
        _timerIsStopped.value = hadRunning
        _timerEndTimestamp.value = null
        _isAlarmActive.value = false
        timerJob?.cancel()
        com.example.receiver.ParkingTimerAlarmReceiver.cancelAllAlarms(getApplication())
        com.example.util.AlarmSoundHelper.stopAlarm(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerExpiredNotification(getApplication())
        persistTimerState()
        if (hadRunning) {
            com.example.notification.ParkingNotificationHelper.showTimerStoppedNotification(getApplication())
        }
    }

    fun resetParkingTimer() {
        _timerIsRunning.value = false
        _timerIsPaused.value = false
        _timerIsStopped.value = false
        _timerEndTimestamp.value = null
        timerJob?.cancel()
        _timerRemainingSeconds.value = 0L
        _timerTotalSeconds.value = 0L
        _timerAlertsTriggered.value = emptySet()
        _isAlarmActive.value = false
        com.example.receiver.ParkingTimerAlarmReceiver.cancelAllAlarms(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerStoppedNotification(getApplication())
        com.example.util.AlarmSoundHelper.stopAlarm(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerExpiredNotification(getApplication())
        persistTimerState()
    }

    fun resetTimerToZero() {
        _timerIsRunning.value = false
        _timerIsPaused.value = false
        _timerIsStopped.value = false
        _timerEndTimestamp.value = null
        timerJob?.cancel()
        _timerTotalSeconds.value = 0L
        _timerRemainingSeconds.value = 0L
        _timerAlertsTriggered.value = emptySet()
        _isAlarmActive.value = false
        com.example.receiver.ParkingTimerAlarmReceiver.cancelAllAlarms(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerStoppedNotification(getApplication())
        com.example.util.AlarmSoundHelper.stopAlarm(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerExpiredNotification(getApplication())
        persistTimerState()
        activeSpot.value?.let { spot ->
            viewModelScope.launch {
                repository.updateParkingSpot(spot.copy(meterExpiryTimestamp = null))
            }
        }
    }

    fun toggleTimerPlayPause() {
        if (_timerIsRunning.value) {
            pauseParkingTimer()
        } else {
            if (_timerRemainingSeconds.value > 0L) {
                startParkingTimer()
            }
        }
    }

    fun adjustTimerHours(deltaHours: Int) {
        val wasRunning = _timerIsRunning.value
        val wasPausedOrStopped = _timerIsPaused.value || _timerIsStopped.value
        _timerIsStopped.value = false
        if (wasPausedOrStopped) {
            com.example.notification.ParkingNotificationHelper.dismissTimerStoppedNotification(getApplication())
        }
        val currentSeconds = if (wasRunning || wasPausedOrStopped) _timerRemainingSeconds.value else _timerTotalSeconds.value
        val curHours = (currentSeconds / 3600).toInt()
        val curMins = ((currentSeconds % 3600) / 60).toInt()
        val newHours = (curHours + deltaHours).coerceIn(0, 24)
        val newTotal = ((newHours * 3600L) + (curMins * 60L)).coerceIn(0L, 24 * 3600L)
        _timerTotalSeconds.value = if (wasRunning) maxOf(_timerTotalSeconds.value, newTotal) else newTotal
        _timerRemainingSeconds.value = newTotal
        _isAlarmActive.value = false
        com.example.util.AlarmSoundHelper.stopAlarm(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerExpiredNotification(getApplication())

        if (newTotal == 0L) {
            _timerIsRunning.value = false
            _timerIsPaused.value = false
            timerJob?.cancel()
            _timerEndTimestamp.value = null
            _timerTotalSeconds.value = 0L
            _timerAlertsTriggered.value = emptySet()
            com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
        } else if (wasRunning) {
            _timerEndTimestamp.value = System.currentTimeMillis() + (newTotal * 1000L)
            recomputeTriggeredAlerts(newTotal)
            com.example.notification.ParkingNotificationHelper.showOngoingTimerNotification(getApplication(), newTotal)
        } else {
            _timerAlertsTriggered.value = emptySet()
        }
        persistTimerState()
        rescheduleTimerAlarmsIfRunning()
    }

    fun adjustTimerMinutes(deltaMinutes: Int) {
        val wasRunning = _timerIsRunning.value
        val wasPausedOrStopped = _timerIsPaused.value || _timerIsStopped.value
        _timerIsStopped.value = false
        if (wasPausedOrStopped) {
            com.example.notification.ParkingNotificationHelper.dismissTimerStoppedNotification(getApplication())
        }
        val currentSeconds = if (wasRunning || wasPausedOrStopped) _timerRemainingSeconds.value else _timerTotalSeconds.value
        val curHours = (currentSeconds / 3600).toInt()
        val curMins = ((currentSeconds % 3600) / 60).toInt()
        val newMins = (curMins + deltaMinutes).coerceIn(0, 59)
        val newTotal = ((curHours * 3600L) + (newMins * 60L)).coerceIn(0L, 24 * 3600L)
        _timerTotalSeconds.value = if (wasRunning) maxOf(_timerTotalSeconds.value, newTotal) else newTotal
        _timerRemainingSeconds.value = newTotal
        _isAlarmActive.value = false
        com.example.util.AlarmSoundHelper.stopAlarm(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerExpiredNotification(getApplication())

        if (newTotal == 0L) {
            _timerIsRunning.value = false
            _timerIsPaused.value = false
            timerJob?.cancel()
            _timerEndTimestamp.value = null
            _timerTotalSeconds.value = 0L
            _timerAlertsTriggered.value = emptySet()
            com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
        } else if (wasRunning) {
            _timerEndTimestamp.value = System.currentTimeMillis() + (newTotal * 1000L)
            recomputeTriggeredAlerts(newTotal)
            com.example.notification.ParkingNotificationHelper.showOngoingTimerNotification(getApplication(), newTotal)
        } else {
            _timerAlertsTriggered.value = emptySet()
        }
        persistTimerState()
        rescheduleTimerAlarmsIfRunning()
    }

    fun addTimerMinutes(minutes: Int) {
        val newTotal = (_timerTotalSeconds.value + (minutes * 60L)).coerceIn(0L, 24 * 3600L)
        val newRemaining = (_timerRemainingSeconds.value + (minutes * 60L)).coerceIn(0L, 24 * 3600L)
        _timerTotalSeconds.value = maxOf(newTotal, newRemaining)
        _timerRemainingSeconds.value = newRemaining
        if (_timerIsRunning.value) {
            if (newRemaining == 0L) {
                _timerIsRunning.value = false
                timerJob?.cancel()
                _timerEndTimestamp.value = null
                com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
            } else {
                _timerEndTimestamp.value = System.currentTimeMillis() + (newRemaining * 1000L)
                recomputeTriggeredAlerts(newRemaining)
                com.example.notification.ParkingNotificationHelper.showOngoingTimerNotification(getApplication(), newRemaining)
            }
        }
        persistTimerState()
        rescheduleTimerAlarmsIfRunning()
    }

    fun setTimerDuration(seconds: Long) {
        val clamped = seconds.coerceIn(0L, 24 * 3600L)
        _timerTotalSeconds.value = clamped
        _timerRemainingSeconds.value = clamped
        if (clamped == 0L) {
            _timerIsRunning.value = false
            _timerIsPaused.value = false
            _timerIsStopped.value = false
            timerJob?.cancel()
            _timerEndTimestamp.value = null
            _timerAlertsTriggered.value = emptySet()
            com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
        } else if (!_timerIsRunning.value) {
            _timerAlertsTriggered.value = emptySet()
        } else {
            _timerEndTimestamp.value = System.currentTimeMillis() + (clamped * 1000L)
            recomputeTriggeredAlerts(clamped)
            com.example.notification.ParkingNotificationHelper.showOngoingTimerNotification(getApplication(), clamped)
        }
        persistTimerState()
        rescheduleTimerAlarmsIfRunning()
    }

    fun adjustTimerByDrag(isClockwise: Boolean) {
        val delta = if (isClockwise) 60L else -60L
        val newTotal = (_timerTotalSeconds.value + delta).coerceIn(0L, 24 * 3600L)
        _timerTotalSeconds.value = newTotal
        if (!_timerIsRunning.value) {
            _timerRemainingSeconds.value = newTotal
            _timerAlertsTriggered.value = emptySet()
        } else {
            val newRem = (_timerRemainingSeconds.value + delta).coerceIn(0L, 24 * 3600L)
            _timerRemainingSeconds.value = newRem
            if (newRem == 0L) {
                _timerIsRunning.value = false
                timerJob?.cancel()
                _timerEndTimestamp.value = null
                com.example.notification.ParkingNotificationHelper.dismissOngoingTimerNotification(getApplication())
            } else {
                _timerEndTimestamp.value = System.currentTimeMillis() + (newRem * 1000L)
                recomputeTriggeredAlerts(newRem)
            }
        }
        persistTimerState()
        rescheduleTimerAlarmsIfRunning()
    }

    fun adjustReminderMinutes(index: Int, delta: Int): Boolean {
        val currentList = _timerRemindersMinutes.value.toMutableList()
        while (currentList.size < 3) {
            currentList.add(when (currentList.size) { 0 -> 60; 1 -> 30; else -> 15 })
        }
        if (index in 0 until currentList.size) {
            val currentVal = currentList[index]
            val newVal = (currentVal + delta).coerceIn(0, 180)
            if (newVal != currentVal) {
                currentList[index] = newVal
                _timerRemindersMinutes.value = currentList
                prefs.edit().putString("parking_timer_reminders", currentList.joinToString(",")).apply()
                if (_timerIsRunning.value) {
                    recomputeTriggeredAlerts(_timerRemainingSeconds.value)
                    rescheduleTimerAlarmsIfRunning()
                }
                return true
            }
        }
        return false
    }

    fun adjustReminderMinutes(index: Int, isAdd: Boolean) {
        adjustReminderMinutes(index, if (isAdd) 1 else -1)
    }

    fun setTimerReminders(reminders: List<Int>) {
        val valid = reminders.filter { it in 0..180 }.take(3)
        _timerRemindersMinutes.value = valid
        prefs.edit().putString("parking_timer_reminders", valid.joinToString(",")).apply()
        if (_timerIsRunning.value) {
            recomputeTriggeredAlerts(_timerRemainingSeconds.value)
            rescheduleTimerAlarmsIfRunning()
        }
    }

    fun dismissTimerAlarm() {
        _isAlarmActive.value = false
        _timerIsRunning.value = false
        _timerIsPaused.value = false
        _timerIsStopped.value = false
        _timerEndTimestamp.value = null
        _timerRemainingSeconds.value = 0L
        _timerTotalSeconds.value = 0L
        timerJob?.cancel()
        com.example.receiver.ParkingTimerAlarmReceiver.cancelAllAlarms(getApplication())
        com.example.receiver.ParkingTimerAlarmReceiver.clearAlarmActiveFlag(getApplication())
        com.example.util.AlarmSoundHelper.stopAlarm(getApplication())
        com.example.notification.ParkingNotificationHelper.dismissTimerExpiredNotification(getApplication())
        persistTimerState()
    }

    fun snoozeTimerAlarm(minutes: Int = 5) {
        dismissTimerAlarm()
        setTimerDuration(minutes * 60L)
        startParkingTimer()
    }

    fun updateAlarmSoundUri(uri: Uri) {
        com.example.util.AlarmSoundHelper.saveAlarmUri(getApplication(), uri)
        _alarmSoundTitle.value = com.example.util.AlarmSoundHelper.getAlarmTitle(getApplication(), uri)
    }

    fun refreshAlarmTitle() {
        _alarmSoundTitle.value = com.example.util.AlarmSoundHelper.getAlarmTitle(getApplication())
    }

    private val _updateCheckState = kotlinx.coroutines.flow.MutableStateFlow<com.example.util.UpdateCheckResult?>(null)
    val updateCheckState: kotlinx.coroutines.flow.StateFlow<com.example.util.UpdateCheckResult?> = _updateCheckState.asStateFlow()

    private val _isCheckingForUpdates = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isCheckingForUpdates: kotlinx.coroutines.flow.StateFlow<Boolean> = _isCheckingForUpdates.asStateFlow()

    fun checkForUpdates(context: Context) {
        _isCheckingForUpdates.value = true
        com.example.util.UpdateManager.checkForUpdates(
            context = context,
            isAutomatic = false,
            language = _appLanguage.value
        ) { result ->
            _isCheckingForUpdates.value = false
            _updateCheckState.value = result
        }
    }

    fun clearUpdateCheckState() {
        _updateCheckState.value = null
    }

    fun downloadAndInstallUpdate(context: Context, downloadUrl: String) {
        com.example.util.UpdateManager.startDownload(context, downloadUrl, _appLanguage.value)
    }

    fun showWhatsNewWindow(force: Boolean = false) {
        _whatsNewMessage.value = com.example.util.WhatsNewManager.getActiveMessage(getApplication(), currentStrings)
        _showWhatsNew.value = true
    }

    fun dismissWhatsNewWindow() {
        _showWhatsNew.value = false
        com.example.util.WhatsNewManager.markMessageSeen(getApplication(), _whatsNewMessage.value)
    }


    fun setDeveloperWhatsNewMessage(newMsg: String) {
        _whatsNewMessage.value = newMsg
        com.example.util.WhatsNewManager.setDeveloperMessage(getApplication(), newMsg)
    }

    fun resetDeveloperWhatsNewMessage() {
        com.example.util.WhatsNewManager.resetToDefaultMessage(getApplication())
        _whatsNewMessage.value = com.example.util.WhatsNewManager.getActiveMessage(getApplication(), currentStrings)
    }

    /**
     * Reloads all in-memory StateFlows from SharedPreferences after a backup file is imported.
     */
    fun reloadSettingsFromPreferences() {
        val app = getApplication<Application>()
        _themeMode.value = try {
            AppThemeMode.valueOf(prefs.getString("theme_mode", AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name)
        } catch (_: Exception) {
            AppThemeMode.SYSTEM
        }
        _oledMode.value = prefs.getBoolean("oled_mode", false)
        _autoSunTheme.value = prefs.getBoolean("auto_sun_theme", false)
        updateDaytimeState()
        _dynamicColor.value = prefs.getBoolean("dynamic_color", true)
        val reloadedVehicleType = com.example.ui.model.VehicleTypePrefs.getVehicleType(app)
        val vehicleTypeChanged = _vehicleType.value != reloadedVehicleType
        _vehicleType.value = reloadedVehicleType
        if (vehicleTypeChanged) {
            com.example.ui.components.CarBluetoothBannerSession.resetSession()
        }
        _carBadgeStyle.value = try {
            val loaded = CarBadgeStyle.valueOf(prefs.getString("car_badge_style", CarBadgeStyle.MATERIAL.name) ?: CarBadgeStyle.MATERIAL.name)
            if (loaded == CarBadgeStyle.REALISTIC && !reloadedVehicleType.includesCar) {
                CarBadgeStyle.MATERIAL
            } else {
                loaded
            }
        } catch (_: Exception) {
            CarBadgeStyle.MATERIAL
        }
        _capyVariant.value = try {
            CapyVariant.valueOf(prefs.getString("capy_variant", CapyVariant.BABY.name) ?: CapyVariant.BABY.name)
        } catch (_: Exception) {
            CapyVariant.BABY
        }
        _appLanguage.value = try {
            val saved = prefs.getString("app_language", null)
            if (saved != null) {
                AppLanguage.valueOf(saved)
            } else {
                val sysLang = java.util.Locale.getDefault().language.lowercase()
                if (sysLang == "el" || sysLang == "gr") AppLanguage.GREEK else AppLanguage.ENGLISH
            }
        } catch (_: Exception) {
            AppLanguage.ENGLISH
        }
        _distanceUnit.value = try {
            DistanceUnit.valueOf(prefs.getString("distance_unit", DistanceUnit.METRIC.name) ?: DistanceUnit.METRIC.name)
        } catch (_: Exception) {
            DistanceUnit.METRIC
        }
        _wearCrownOnRight.value = prefs.getBoolean("wear_crown_on_right", true)
        _hapticProfile.value = try {
            HapticProfile.valueOf(prefs.getString("haptic_profile", HapticProfile.AUTO.name) ?: HapticProfile.AUTO.name)
        } catch (_: Exception) {
            HapticProfile.AUTO
        }
        compassSensorManager.hapticProfile = _hapticProfile.value
        _waypointHapticMode.value = try {
            WaypointHapticMode.valueOf(prefs.getString("waypoint_haptic_mode", WaypointHapticMode.AUTO_ADAPTIVE.name) ?: WaypointHapticMode.AUTO_ADAPTIVE.name)
        } catch (_: Exception) {
            WaypointHapticMode.AUTO_ADAPTIVE
        }
        compassSensorManager.waypointHapticMode = _waypointHapticMode.value

        _isDeveloperUnlocked.value = prefs.getBoolean("dev_mode_unlocked", false)
        _isDevMockGpsEnabled.value = prefs.getBoolean("dev_mock_gps", false)
        _isBtProximityEnabled.value = prefs.getBoolean("bt_proximity_enabled", false)
        _isBtDisconnectTestEnabled.value = prefs.getBoolean("bt_disconnect_test_enabled", false)
        _isDevHapticDiagnostics.value = prefs.getBoolean("dev_haptic_diag", false)
        _isParkingTimerFeatureEnabled.value = prefs.getBoolean("parking_timer_feature_enabled", true)
        _isGeofenceAutoParkEnabled.value = autoParkPrefs.getBoolean(
            com.example.geofence.GeofenceManager.KEY_GEOFENCE_ENABLED,
            com.example.geofence.GeofenceManager.DEFAULT_GEOFENCE_ENABLED
        )
        _isImageCompressionEnabled.value = prefs.getBoolean(
            com.example.util.SpotPhotoStorage.KEY_IMAGE_COMPRESSION_ENABLED,
            com.example.util.SpotPhotoStorage.DEFAULT_IMAGE_COMPRESSION_ENABLED
        )
        _isDevCapyCarsEnabled.value = resolveDevCapyCarsEnabled()
        _isDevCapyGameEnabled.value = prefs.getBoolean("dev_capy_game_enabled", false)
        _isDevGeofenceAfterBtEnabled.value = autoParkPrefs.getBoolean(com.example.geofence.GeofenceManager.KEY_DEV_ALLOW_GEOFENCE_AFTER_BT, false)
        _isDevBtWalkAwayDedupEnabled.value = autoParkPrefs.getBoolean(com.example.geofence.GeofenceManager.KEY_DEV_BT_WALK_AWAY_DEDUP_ENABLED, false)
        _devTextWeight.value = prefs.getInt("dev_text_weight", 400).coerceIn(100, 900)
        _isDevSimpleScrollEnabled.value = prefs.getBoolean("dev_simple_scroll_enabled", false)
        _isDevFunWalkAwayIcon.value = prefs.getBoolean("dev_fun_walk_away_icon", false)
        _isDevFunSettingsIcons.value = prefs.getBoolean("dev_fun_settings_icons", true)
        _isDevSmoothThemeTransitionEnabled.value = prefs.getBoolean("dev_smooth_theme_transition", true)
        _isCustomFarAwayCoordsEnabled.value = prefs.getBoolean("dev_custom_far_away_coords_enabled", true)
        _customFarAwayCoordsInput.value = prefs.getString("dev_custom_far_away_coords_input", "") ?: ""
        _autoBackupFrequency.value = com.example.util.BackupRestoreManager.getSavedAutoBackupFrequency(app)
        _lastAutoBackupTimestamp.value = com.example.util.BackupRestoreManager.getLastAutoBackupTimestamp(app)
        com.example.util.BackupRestoreManager.scheduleOrCancelAutoBackup(app, _autoBackupFrequency.value)

        _pinnedSpotIds.value = try {
            prefs.getStringSet("pinned_spot_ids", emptySet())
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }

        _timerTotalSeconds.value = prefs.getLong("parking_timer_total_seconds", 0L).coerceIn(0L, 24 * 3600L)
        _timerRemainingSeconds.value = prefs.getLong("parking_timer_remaining_seconds", 0L).coerceIn(0L, 24 * 3600L)
        _timerRemindersMinutes.value = prefs.getString("parking_timer_reminders", "60,30,15")
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it in 0..180 }
            ?.take(3)
            ?.ifEmpty { listOf(60, 30, 15) }
            ?: listOf(60, 30, 15)
        syncTimerStateFromPrefs()

        // Re-apply Walk Away & persistent Bluetooth monitor states to match restored preferences
        if (_isGeofenceAutoParkEnabled.value) {
            com.example.geofence.GeofenceManager.startGeofenceWalkingAutoPark(app)
        } else {
            com.example.geofence.GeofenceManager.stopGeofenceWalkingAutoPark(app)
        }
        val restoredAutoMonitor = com.example.service.AutoParkLocationService.isMonitoringEnabled(app)
        _isAutoMonitorEnabled.value = restoredAutoMonitor
        if (restoredAutoMonitor) {
            com.example.service.AutoParkLocationService.startMonitoring(app)
        } else {
            com.example.service.AutoParkLocationService.stopMonitoring(app)
        }

        _alarmSoundTitle.value = com.example.util.AlarmSoundHelper.getAlarmTitle(app)
        _whatsNewMessage.value = com.example.util.WhatsNewManager.getActiveMessage(app, currentStrings)
        wearDataLayerBridge.syncCrownPosition(_wearCrownOnRight.value)
    }

    fun setAutoBackupFrequency(
        frequency: com.example.util.AutoBackupFrequency,
        onBackupTriggered: ((com.example.util.BackupExportSummary) -> Unit)? = null
    ) {
        val app = getApplication<Application>()
        _autoBackupFrequency.value = frequency
        prefs.edit().putString(com.example.util.BackupRestoreManager.KEY_AUTO_BACKUP_FREQUENCY, frequency.name).apply()
        com.example.util.BackupRestoreManager.scheduleOrCancelAutoBackup(app, frequency)

        if (frequency != com.example.util.AutoBackupFrequency.OFF) {
            val now = System.currentTimeMillis()
            val lastRun = _lastAutoBackupTimestamp.value
            if (lastRun <= 0L || (now - lastRun) >= frequency.intervalMs) {
                viewModelScope.launch(Dispatchers.IO) {
                    val summary = com.example.util.BackupRestoreManager.performScheduledAutoBackup(app, repository)
                    val updatedTime = com.example.util.BackupRestoreManager.getLastAutoBackupTimestamp(app)
                    withContext(Dispatchers.Main) {
                        _lastAutoBackupTimestamp.value = updatedTime
                        onBackupTriggered?.invoke(summary)
                    }
                }
            }
        }
    }

    fun exportBackupToUri(
        context: Context,
        targetUri: Uri,
        onResult: (com.example.util.BackupExportSummary) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = com.example.util.BackupRestoreManager.exportBackupToUri(context, repository, targetUri)
            withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun exportBackupToDownloads(
        context: Context,
        onResult: (com.example.util.BackupExportSummary) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = com.example.util.BackupRestoreManager.exportBackupToDownloads(context, repository)
            withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun shareBackupFile(
        context: Context,
        onResult: ((com.example.util.BackupExportSummary) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = com.example.util.BackupRestoreManager.shareBackupFile(context, repository)
            withContext(Dispatchers.Main) {
                onResult?.invoke(result)
            }
        }
    }

    fun importBackupFromUri(
        context: Context,
        sourceUri: Uri,
        mergeHistory: Boolean = false,
        onResult: (com.example.util.BackupRestoreSummary) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = com.example.util.BackupRestoreManager.importBackupFromUri(
                context = context,
                repository = repository,
                sourceUri = sourceUri,
                mergeHistory = mergeHistory
            )
            withContext(Dispatchers.Main) {
                if (result.success) {
                    reloadSettingsFromPreferences()
                }
                onResult(result)
            }
        }
    }

    fun refreshGoogleDriveStatus() {
        val app = getApplication<Application>()
        _googleDriveStatus.value = com.example.util.GoogleDriveBackupManager.getStatus(app)
        if (_googleDriveStatus.value.isConnected) {
            viewModelScope.launch(Dispatchers.IO) {
                val refreshed = com.example.util.GoogleDriveBackupManager.refreshCloudBackupInfo(app)
                withContext(Dispatchers.Main) {
                    _googleDriveStatus.value = refreshed
                }
            }
        }
    }

    fun startGoogleDriveConnect(
        context: Context,
        onNeedsResolution: (android.app.PendingIntent) -> Unit,
        onConnected: (com.example.util.GoogleDriveBackupStatus, com.example.util.BackupExportSummary?) -> Unit,
        onError: (String) -> Unit
    ) {
        if (_isGoogleDriveBusy.value) return
        _isGoogleDriveBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val outcome = com.example.util.GoogleDriveBackupManager.beginAuthorization(context)
            when (outcome) {
                is com.example.util.GoogleDriveAuthOutcome.NeedsResolution -> {
                    withContext(Dispatchers.Main) {
                        _isGoogleDriveBusy.value = false
                        onNeedsResolution(outcome.pendingIntent)
                    }
                }
                is com.example.util.GoogleDriveAuthOutcome.Connected -> {
                    val app = getApplication<Application>()
                    // Ensure an automatic backup schedule is active when connecting Google Drive
                    if (_autoBackupFrequency.value == com.example.util.AutoBackupFrequency.OFF) {
                        prefs.edit().putString(
                            com.example.util.BackupRestoreManager.KEY_AUTO_BACKUP_FREQUENCY,
                            com.example.util.AutoBackupFrequency.DAILY.name
                        ).apply()
                        com.example.util.BackupRestoreManager.scheduleOrCancelAutoBackup(
                            app,
                            com.example.util.AutoBackupFrequency.DAILY
                        )
                        withContext(Dispatchers.Main) {
                            _autoBackupFrequency.value = com.example.util.AutoBackupFrequency.DAILY
                        }
                    }
                    // Never overwrite an existing cloud backup when connecting from a fresh install with 0 local spots
                    val localSpotCount = repository.getAllSpotsDirect().size
                    val uploadSummary = if (outcome.hasExistingCloudBackup && localSpotCount == 0) {
                        null
                    } else {
                        com.example.util.GoogleDriveBackupManager.uploadBackupToDrive(
                            context = app,
                            repository = repository,
                            accessTokenOverride = outcome.accessToken
                        )
                    }
                    val updatedStatus = com.example.util.GoogleDriveBackupManager.getStatus(app)
                    withContext(Dispatchers.Main) {
                        _googleDriveStatus.value = updatedStatus
                        _isGoogleDriveBusy.value = false
                        onConnected(updatedStatus, uploadSummary)
                    }
                }
                is com.example.util.GoogleDriveAuthOutcome.Error -> {
                    withContext(Dispatchers.Main) {
                        _isGoogleDriveBusy.value = false
                        onError(outcome.message)
                    }
                }
            }
        }
    }

    fun handleGoogleDriveAuthResult(
        context: Context,
        resultIntent: android.content.Intent?,
        pendingAction: com.example.util.GoogleDriveAuthAction = com.example.util.GoogleDriveAuthAction.CONNECT,
        mergeHistory: Boolean = false,
        onNeedsResolution: ((android.app.PendingIntent) -> Unit)? = null,
        onConnected: (com.example.util.GoogleDriveBackupStatus, com.example.util.BackupExportSummary?) -> Unit,
        onRestored: ((com.example.util.BackupRestoreSummary) -> Unit)? = null,
        onError: (String) -> Unit
    ) {
        _isGoogleDriveBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val outcome = com.example.util.GoogleDriveBackupManager.handleAuthorizationIntent(context, resultIntent)
            when (outcome) {
                is com.example.util.GoogleDriveAuthOutcome.Connected -> {
                    val app = getApplication<Application>()
                    if (pendingAction == com.example.util.GoogleDriveAuthAction.RESTORE) {
                        var triggeredReauth = false
                        val restoreResult = com.example.util.GoogleDriveBackupManager.restoreLatestBackupFromDrive(
                            context = app,
                            repository = repository,
                            mergeHistory = mergeHistory,
                            accessTokenOverride = outcome.accessToken,
                            onNeedsReauthorization = onNeedsResolution?.let { cb ->
                                { pi ->
                                    triggeredReauth = true
                                    viewModelScope.launch(Dispatchers.Main) { cb(pi) }
                                }
                            }
                        )
                        val updatedStatus = com.example.util.GoogleDriveBackupManager.getStatus(app)
                        withContext(Dispatchers.Main) {
                            _googleDriveStatus.value = updatedStatus
                            _isGoogleDriveBusy.value = false
                            if (restoreResult.success) {
                                reloadSettingsFromPreferences()
                            }
                            if (!triggeredReauth) {
                                onRestored?.invoke(restoreResult)
                            }
                        }
                        return@launch
                    }

                    if (_autoBackupFrequency.value == com.example.util.AutoBackupFrequency.OFF) {
                        prefs.edit().putString(
                            com.example.util.BackupRestoreManager.KEY_AUTO_BACKUP_FREQUENCY,
                            com.example.util.AutoBackupFrequency.DAILY.name
                        ).apply()
                        com.example.util.BackupRestoreManager.scheduleOrCancelAutoBackup(
                            app,
                            com.example.util.AutoBackupFrequency.DAILY
                        )
                        withContext(Dispatchers.Main) {
                            _autoBackupFrequency.value = com.example.util.AutoBackupFrequency.DAILY
                        }
                    }

                    val localSpotCount = repository.getAllSpotsDirect().size
                    val shouldSkipUpload = pendingAction == com.example.util.GoogleDriveAuthAction.CONNECT &&
                        outcome.hasExistingCloudBackup &&
                        localSpotCount == 0

                    val uploadSummary = if (shouldSkipUpload) {
                        null
                    } else {
                        com.example.util.GoogleDriveBackupManager.uploadBackupToDrive(
                            context = app,
                            repository = repository,
                            accessTokenOverride = outcome.accessToken,
                            onNeedsReauthorization = onNeedsResolution?.let { cb ->
                                { pi -> viewModelScope.launch(Dispatchers.Main) { cb(pi) } }
                            }
                        )
                    }
                    val updatedStatus = com.example.util.GoogleDriveBackupManager.getStatus(app)
                    withContext(Dispatchers.Main) {
                        _googleDriveStatus.value = updatedStatus
                        _isGoogleDriveBusy.value = false
                        onConnected(updatedStatus, uploadSummary)
                    }
                }
                is com.example.util.GoogleDriveAuthOutcome.Error -> {
                    withContext(Dispatchers.Main) {
                        _isGoogleDriveBusy.value = false
                        onError(outcome.message)
                    }
                }
                is com.example.util.GoogleDriveAuthOutcome.NeedsResolution -> {
                    withContext(Dispatchers.Main) {
                        _isGoogleDriveBusy.value = false
                        if (onNeedsResolution != null) {
                            onNeedsResolution(outcome.pendingIntent)
                        } else {
                            onError("Additional Google authorization required")
                        }
                    }
                }
            }
        }
    }

    fun setGoogleDriveAutoBackupEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        _googleDriveStatus.value = com.example.util.GoogleDriveBackupManager.setAutoBackupEnabled(app, enabled)
        if (enabled && _autoBackupFrequency.value == com.example.util.AutoBackupFrequency.OFF) {
            setAutoBackupFrequency(com.example.util.AutoBackupFrequency.DAILY)
        }
    }

    fun backupNowToGoogleDrive(
        context: Context,
        onNeedsResolution: ((android.app.PendingIntent) -> Unit)? = null,
        onResult: (com.example.util.BackupExportSummary) -> Unit
    ) {
        if (_isGoogleDriveBusy.value) return
        _isGoogleDriveBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            var triggeredReauth = false
            val result = com.example.util.GoogleDriveBackupManager.uploadBackupToDrive(
                context = context,
                repository = repository,
                onNeedsReauthorization = onNeedsResolution?.let { cb ->
                    { pi ->
                        triggeredReauth = true
                        viewModelScope.launch(Dispatchers.Main) { cb(pi) }
                    }
                }
            )
            val updatedStatus = com.example.util.GoogleDriveBackupManager.getStatus(context)
            withContext(Dispatchers.Main) {
                _googleDriveStatus.value = updatedStatus
                _isGoogleDriveBusy.value = false
                if (!triggeredReauth) {
                    onResult(result)
                }
            }
        }
    }

    fun restoreFromGoogleDrive(
        context: Context,
        mergeHistory: Boolean = false,
        onNeedsResolution: ((android.app.PendingIntent) -> Unit)? = null,
        onResult: (com.example.util.BackupRestoreSummary) -> Unit
    ) {
        if (_isGoogleDriveBusy.value) return
        _isGoogleDriveBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            var triggeredReauth = false
            val result = com.example.util.GoogleDriveBackupManager.restoreLatestBackupFromDrive(
                context = context,
                repository = repository,
                mergeHistory = mergeHistory,
                onNeedsReauthorization = onNeedsResolution?.let { cb ->
                    { pi ->
                        triggeredReauth = true
                        viewModelScope.launch(Dispatchers.Main) { cb(pi) }
                    }
                }
            )
            val updatedStatus = com.example.util.GoogleDriveBackupManager.getStatus(context)
            withContext(Dispatchers.Main) {
                _googleDriveStatus.value = updatedStatus
                _isGoogleDriveBusy.value = false
                if (result.success) {
                    reloadSettingsFromPreferences()
                }
                if (!triggeredReauth) {
                    onResult(result)
                }
            }
        }
    }

    fun disconnectGoogleDrive(
        context: Context,
        onDone: () -> Unit = {}
    ) {
        if (_isGoogleDriveBusy.value) return
        _isGoogleDriveBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val updatedStatus = com.example.util.GoogleDriveBackupManager.disconnect(context)
            withContext(Dispatchers.Main) {
                _googleDriveStatus.value = updatedStatus
                _isGoogleDriveBusy.value = false
                onDone()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            getApplication<Application>().unregisterReceiver(timerActionReceiver)
        } catch (_: Throwable) {}
        timerJob?.cancel()
        bluetoothProximityManager.stopNearbyScan()
        bluetoothProximityManager.stopProximityFinder()
        stopLocationTracking()
        compassSensorManager.stopListening()
    }
}

data class NavigationTelemetry(
    val distanceMeters: Float,
    val formattedDistance: String,
    val targetBearing: Float, // Target bearing relative to true North
    val relativeArrowAngle: Float, // Needle rotation relative to device heading (0 = straight ahead)
    val altitudeDifference: Double, // In meters (for floor estimation)
    val hasActiveTarget: Boolean,
    val distanceCoveredProgress: Float = 0f
)
