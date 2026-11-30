package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.example.ui.easteregg.CapyCarType
import com.example.ui.easteregg.CapyUniverseGameScreen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EditLocation
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.ParkingSpot
import com.example.data.entity.isBluetoothEntry
import com.example.data.entity.isCustomFarAwayEntry
import com.example.data.entity.isGeofenceEntry
import com.example.data.entity.isUndergroundFallback
import com.example.data.entity.undergroundEntrySource
import com.example.ui.components.CustomFarAwayIcon
import com.example.ui.components.EditSpotDialog
import com.example.ui.components.GeofenceIcon
import com.example.ui.components.UndergroundParkingIcon
import com.example.ui.components.ParkingMeterWidget
import com.example.ui.components.ParkingTimerButton
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.blur
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.PixelAnimatedCarBadge
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.PixelGreen
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.NavigationTelemetry
import com.example.ui.viewmodel.ParkingViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: ParkingViewModel,
    activeSpot: ParkingSpot?,
    recentSpots: List<ParkingSpot>,
    onNavigateTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val currentLocation by viewModel.currentLocation.collectAsState()
    val currentAddress by viewModel.currentAddress.collectAsState()
    val isGpsRefreshing by viewModel.isGpsRefreshing.collectAsState()
    val carBadgeStyle by viewModel.carBadgeStyle.collectAsState()
    val capyVariant by viewModel.capyVariant.collectAsState()
    val isTimerRunning by viewModel.timerIsRunning.collectAsStateWithLifecycle()
    val timerRemainingSeconds by viewModel.timerRemainingSeconds.collectAsStateWithLifecycle()
    val isParkingTimerEnabled by viewModel.isParkingTimerFeatureEnabled.collectAsStateWithLifecycle()
    val isDevFunWalkAwayIcon by viewModel.isDevFunWalkAwayIcon.collectAsStateWithLifecycle()
    val isCapyGameEnabled by viewModel.isDevCapyGameEnabled.collectAsStateWithLifecycle()
    val showTimerDialog by viewModel.showTimerDialog.collectAsStateWithLifecycle()

    var showNewParkDialog by remember { mutableStateOf(false) }
    var tapTimestamps by remember { mutableStateOf(emptyList<Long>()) }
    var activeEasterEggCar by remember { mutableStateOf<CapyCarType?>(null) }

    val smoothFling = com.example.util.rememberSmoothFlingBehavior()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 18.dp)
            .testTag("home_screen"),
        contentPadding = PaddingValues(top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        flingBehavior = smoothFling
    ) {
        // App Header: Pixel Parking Title + Theme Mode Pill + BT Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.appName,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {
                            val now = System.currentTimeMillis()
                            val targetTaps = 5
                            val validTaps = (tapTimestamps.filter { now - it <= 6000L } + now).takeLast(targetTaps)
                            tapTimestamps = validTaps

                            if (validTaps.size == 1) {
                                val message = if (strings.languageSection == "Γλώσσα") {
                                    "Επιλογές προγραμματιστή"
                                } else {
                                    "Developer options"
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            }

                            if (validTaps.size >= targetTaps) {
                                tapTimestamps = emptyList()
                                viewModel.unlockDeveloperMode()
                                onNavigateTab(AppTab.DEVELOPER_OPTIONS)
                            }
                        }
                        .testTag("pixel_parking_title")
                )

                // Car BT Quick Pill
                Surface(
                    onClick = { onNavigateTab(AppTab.BLUETOOTH_AUTO) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .testTag("car_bt_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Car BT",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // BACKGROUND RELIABILITY DIAGNOSTIC BANNER (One-tap battery & background location setup)
        item {
            com.example.ui.components.BackgroundDiagnosticBanner()
        }

        // MAIN PARKING STATE CARD
        item {
            EmptyParkingStateCard(
                activeSpot = activeSpot,
                currentLocation = currentLocation,
                currentAddress = currentAddress,
                isGpsRefreshing = isGpsRefreshing,
                carBadgeStyle = carBadgeStyle,
                capyVariant = capyVariant,
                isTimerRunning = isTimerRunning,
                timerRemainingSeconds = timerRemainingSeconds,
                isParkingTimerEnabled = isParkingTimerEnabled,
                viewModel = viewModel,
                onOpenTimer = { viewModel.openParkingTimer() },
                onManualPark = { showNewParkDialog = true },
                onFoundCar = { viewModel.markCarFound() },
                onRefreshGps = { viewModel.refreshCurrentLocation() },
                onCarLongClick = if (carBadgeStyle == com.example.ui.components.CarBadgeStyle.CAPY && isCapyGameEnabled) { car -> activeEasterEggCar = car } else null
            )
        }

        // RECENT SPOTS PREVIEW
        if (recentSpots.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.recentSpots,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${strings.viewAll} (${recentSpots.size})",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { onNavigateTab(AppTab.HISTORY) }
                    )
                }
            }

            items(recentSpots.take(5), key = { it.id }) { spot ->
                Box(modifier = Modifier.animateItem()) {
                    RecentSpotItem(
                        spot = spot,
                        onClick = {
                            viewModel.setActiveNavigationTarget(spot)
                            onNavigateTab(AppTab.COMPASS_RADAR)
                        },
                        onDelete = {
                            viewModel.deleteSpot(spot.id)
                        }
                    )
                }
            }
        }
    }

    if (showNewParkDialog) {
        EditSpotDialog(
            initialSpot = null,
            currentLocation = currentLocation,
            currentAddress = currentAddress,
            carBadgeStyle = carBadgeStyle,
            capyVariant = capyVariant,
            isTimerRunning = isTimerRunning,
            timerRemainingSeconds = timerRemainingSeconds,
            isTimerOpen = showTimerDialog,
            viewModel = viewModel,
            onOpenTimer = { viewModel.openParkingTimer() },
            onDismiss = { showNewParkDialog = false },
            onSave = { name, floor, note, customLat, customLng, customAddress, photoUri ->
                viewModel.saveCurrentLocationAsParking(
                    spotName = name,
                    floorLevel = floor,
                    note = note,
                    customLat = customLat,
                    customLng = customLng,
                    customAddress = customAddress,
                    photoUri = photoUri
                )
            }
        )
    }

    if (activeEasterEggCar != null && carBadgeStyle == com.example.ui.components.CarBadgeStyle.CAPY && isCapyGameEnabled) {
        CapyUniverseGameScreen(
            initialCarType = activeEasterEggCar!!,
            onDismiss = { activeEasterEggCar = null }
        )
    }
}

@Composable
fun EmptyParkingStateCard(
    activeSpot: ParkingSpot?,
    currentLocation: android.location.Location?,
    currentAddress: String,
    isGpsRefreshing: Boolean,
    carBadgeStyle: com.example.ui.components.CarBadgeStyle = com.example.ui.components.CarBadgeStyle.MATERIAL,
    capyVariant: com.example.ui.components.CapyVariant = com.example.ui.components.CapyVariant.BABY,
    isTimerRunning: Boolean = false,
    timerRemainingSeconds: Long = 0L,
    isParkingTimerEnabled: Boolean = false,
    viewModel: ParkingViewModel? = null,
    onOpenTimer: () -> Unit = {},
    onManualPark: () -> Unit,
    onFoundCar: () -> Unit,
    onRefreshGps: () -> Unit,
    onCarLongClick: ((CapyCarType) -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val hasActiveSpot = activeSpot != null
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .testTag("empty_parking_card"),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PixelAnimatedCarBadge(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 2.dp),
                size = 176.dp,
                style = carBadgeStyle,
                capyVariant = capyVariant,
                onCarLongClick = if (carBadgeStyle == com.example.ui.components.CarBadgeStyle.CAPY) onCarLongClick else null
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (hasActiveSpot) (activeSpot?.spotName?.ifBlank { strings.myParkedCar } ?: strings.myParkedCar) else strings.noActiveParking,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            val selectedTab = viewModel?.selectedTab?.collectAsStateWithLifecycle()?.value ?: AppTab.DASHBOARD
            val isHomeActive = selectedTab == AppTab.DASHBOARD
            var showNoActiveSubtitle by remember { mutableStateOf(true) }

            LaunchedEffect(isHomeActive, hasActiveSpot) {
                if (isHomeActive && !hasActiveSpot) {
                    showNoActiveSubtitle = true
                    delay(10000L)
                    showNoActiveSubtitle = false
                } else if (!isHomeActive) {
                    showNoActiveSubtitle = true
                }
            }

            val smoothSubtitleEasing = remember {
                androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
            }

            AnimatedVisibility(
                visible = hasActiveSpot || showNoActiveSubtitle,
                enter = fadeIn(tween(durationMillis = 600, easing = smoothSubtitleEasing)) +
                    expandVertically(
                        animationSpec = tween(durationMillis = 600, easing = smoothSubtitleEasing),
                        expandFrom = Alignment.Top
                    ),
                exit = fadeOut(tween(durationMillis = 850, easing = smoothSubtitleEasing)) +
                    shrinkVertically(
                        animationSpec = tween(durationMillis = 900, easing = smoothSubtitleEasing),
                        shrinkTowards = Alignment.Top
                    )
            ) {
                Text(
                    text = if (hasActiveSpot) {
                        if (activeSpot?.isUndergroundFallback == true) (activeSpot?.note?.ifBlank { null } ?: strings.undergroundSafeguardNotificationTitle)
                        else if (activeSpot?.isCustomFarAwayEntry == true) strings.customFarAwaySaved
                        else if (activeSpot?.isGeofenceEntry == true) strings.autoSavedViaGeofence
                        else if (activeSpot?.isBluetoothEntry == true || activeSpot?.isAutoSaved == true) strings.autoSavedViaBt
                        else strings.gpsLocationSaved
                    } else strings.noActiveSpotSubtitle,
                    fontSize = 13.sp,
                    color = if (activeSpot?.isUndergroundFallback == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            // Real-Time Live GPS Status Strip
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val displayLocation = remember(hasActiveSpot, activeSpot?.address, currentAddress, currentLocation) {
                        if (hasActiveSpot && !activeSpot?.address.isNullOrBlank() && activeSpot?.address != "Fetching address...") {
                            activeSpot.address
                        } else if (currentAddress.isNotBlank()) {
                            currentAddress
                        } else if (currentLocation != null) {
                            String.format(Locale.US, "GPS: %.5f, %.5f", currentLocation.latitude, currentLocation.longitude)
                        } else {
                            "Acquiring live satellite coordinates..."
                        }
                    }
                    Text(
                        text = displayLocation,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    IconButton(
                        onClick = onRefreshGps,
                        modifier = Modifier.size(32.dp)
                    ) {
                        if (isGpsRefreshing) {
                            com.example.ui.components.SquigglyLoadingInline(
                                modifier = Modifier.size(24.dp, 16.dp),
                                width = 24.dp,
                                height = 16.dp,
                                waveLength = 16f,
                                amplitude = 4f,
                                strokeWidth = 2.5f
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh GPS", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Active Spot Actions: Parking Timer and Found Car buttons side by side centered with same dimensions
            if (hasActiveSpot) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isParkingTimerEnabled) {
                        ParkingTimerButton(
                            isRunning = isTimerRunning,
                            remainingSeconds = timerRemainingSeconds,
                            viewModel = viewModel,
                            isFullWidth = false
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    }

                    com.example.ui.components.FoundCarTimerStyleButton(
                        text = strings.foundCar,
                        onClick = onFoundCar,
                        isFullWidth = false,
                        testTag = "found_car_home_btn"
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    com.example.ui.components.ParkHereTimerStyleButton(
                        text = strings.parkHereNow,
                        onClick = onManualPark,
                        isFullWidth = false,
                        testTag = "manual_park_now_btn"
                    )
                }
            }
        }
    }
}

@Composable
fun RecentSpotItem(
    spot: ParkingSpot,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val deleteRed = Color(0xFF92312E)
    val formattedTime = remember(spot.timestamp) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(spot.timestamp))
    }
    val displayAddress = remember(spot.address, spot.spotName, spot.latitude, spot.longitude) {
        if (spot.address.isNotBlank() && spot.address != "Fetching address..." && spot.address != "Address not found") {
            spot.address
        } else if (spot.spotName.isNotBlank() && spot.spotName != "My Parked Car") {
            spot.spotName
        } else {
            String.format(Locale.US, "GPS: %.4f, %.4f", spot.latitude, spot.longitude)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_spot_item_${spot.id}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Main Spot Capsule
        Surface(
            onClick = { onClick() },
            modifier = Modifier
                .weight(1f)
                .height(68.dp)
                .clip(RoundedCornerShape(26.dp)),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Circular icon container (darker circular inset)
                val isBt = spot.isBluetoothEntry
                val isGeo = spot.isGeofenceEntry
                val isFarAway = spot.isCustomFarAwayEntry
                val isUnderground = spot.isUndergroundFallback
                Surface(
                    shape = CircleShape,
                    color = if (isUnderground || isGeo || isBt || isFarAway) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isUnderground) {
                            UndergroundParkingIcon(
                                source = spot.undergroundEntrySource,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        } else if (isFarAway) {
                            CustomFarAwayIcon(
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        } else if (isGeo) {
                            GeofenceIcon(
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        } else if (isBt) {
                            Icon(
                                imageVector = Icons.Default.Bluetooth,
                                contentDescription = "Bluetooth Saved Spot",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = displayAddress,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formattedTime,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!spot.photoUri.isNullOrBlank()) {
                    var showPhotoViewer by remember(spot.photoUri) { mutableStateOf(false) }
                    val thumbBitmap = com.example.ui.components.rememberSpotImageBitmap(
                        photoUri = spot.photoUri,
                        maxDimensionPx = 240
                    )
                    if (thumbBitmap != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        androidx.compose.foundation.Image(
                            bitmap = thumbBitmap,
                            contentDescription = "Parking spot photo",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showPhotoViewer = true }
                                .testTag("recent_spot_photo_thumb_${spot.id}")
                        )
                    }
                    if (showPhotoViewer) {
                        com.example.ui.components.SpotPhotoLightboxDialog(
                            photoUri = spot.photoUri,
                            onDismiss = { showPhotoViewer = false }
                        )
                    }
                }
            }
        }

        // Separate Red Delete Pill (compact)
        Surface(
            onClick = { onDelete() },
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(16.dp))
                .testTag("delete_spot_${spot.id}"),
            shape = RoundedCornerShape(16.dp),
            color = deleteRed
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Spot",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
