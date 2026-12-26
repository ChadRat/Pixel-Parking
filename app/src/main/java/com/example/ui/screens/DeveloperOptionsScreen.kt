package com.example.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.entity.BluetoothCarDevice
import com.example.ui.components.CustomFarAwayIcon
import com.example.ui.components.DevTimerStyleButton
import com.example.ui.components.SquigglyLoadingScreen
import com.example.ui.components.WavyDivider
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.PixelGreen
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.GpsSignalErrorType
import com.example.ui.viewmodel.ParkingViewModel
import kotlin.math.roundToInt

@Composable
fun DeveloperOptionsScreen(
    viewModel: ParkingViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val isBtProximity by viewModel.isBtProximityEnabled.collectAsStateWithLifecycle()
    val isBtDisconnectTestEnabled by viewModel.isBtDisconnectTestEnabled.collectAsStateWithLifecycle()
    val isCapyCarsEnabled by viewModel.isDevCapyCarsEnabled.collectAsStateWithLifecycle()
    val isCapyGameEnabled by viewModel.isDevCapyGameEnabled.collectAsStateWithLifecycle()
    val isGeofenceAfterBtEnabled by viewModel.isDevGeofenceAfterBtEnabled.collectAsStateWithLifecycle()
    val isBtWalkAwayDedupEnabled by viewModel.isDevBtWalkAwayDedupEnabled.collectAsStateWithLifecycle()
    val isCustomCoordsEnabled by viewModel.isCustomFarAwayCoordsEnabled.collectAsStateWithLifecycle()
    val customCoordsInput by viewModel.customFarAwayCoordsInput.collectAsStateWithLifecycle()
    val isSimpleScrollEnabled by viewModel.isDevSimpleScrollEnabled.collectAsStateWithLifecycle()
    val isDevFunWalkAwayIcon by viewModel.isDevFunWalkAwayIcon.collectAsStateWithLifecycle()
    val isDevFunSettingsIcons by viewModel.isDevFunSettingsIcons.collectAsStateWithLifecycle()
    val isSmoothThemeTransitionEnabled by viewModel.isDevSmoothThemeTransitionEnabled.collectAsStateWithLifecycle()
    val isExpressiveMapsEnabled by viewModel.isDevExpressiveMapsEnabled.collectAsStateWithLifecycle()
    val currentThemeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val whatsNewMessage by viewModel.whatsNewMessage.collectAsStateWithLifecycle()
    val devSimulatedProgress by viewModel.devSimulatedProgress.collectAsStateWithLifecycle()
    val allSpots by viewModel.allSpots.collectAsStateWithLifecycle()
    val nearbyBtDevices by viewModel.nearbyBtDevices.collectAsStateWithLifecycle()
    val isNearbyBtScanning by viewModel.isNearbyBtScanning.collectAsStateWithLifecycle()
    var hasBtScanPermission by remember { mutableStateOf(viewModel.hasBluetoothScanPermissions()) }
    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasBtScanPermission = viewModel.hasBluetoothScanPermissions()
        if (hasBtScanPermission && isBtProximity) {
            viewModel.startNearbyBtScan()
        }
    }
    DisposableEffect(isBtProximity, hasBtScanPermission) {
        if (isBtProximity && hasBtScanPermission) {
            viewModel.startNearbyBtScan()
        } else {
            viewModel.stopNearbyBtScan()
        }
        onDispose {
            viewModel.stopNearbyBtScan()
        }
    }
    var showSquigglyLoadingPreview by remember { mutableStateOf(false) }
    var showFarAwayMapPicker by remember { mutableStateOf(false) }

    if (showFarAwayMapPicker) {
        HistoryHeatmapMapScreen(
            viewModel = viewModel,
            spots = allSpots,
            onBack = { showFarAwayMapPicker = false },
            isFarAwayPickerMode = true
        )
        return
    }

    if (showSquigglyLoadingPreview) {
        SquigglyLoadingScreen(
            title = "Testing Squiggly Loading Screen",
            subtitle = "Acquiring precision GPS telemetry and verifying car Bluetooth status",
            onDismissRequest = { showSquigglyLoadingPreview = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("developer_options_screen")
    ) {
        // Simple, clean header matching app navigation standard
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("dev_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Text(
                text = "Developer options",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        WavyDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            waveLength = 34f,
            amplitude = 7f,
            thickness = 4.5f
        )

        val smoothFling = com.example.util.rememberSmoothFlingBehavior()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            flingBehavior = smoothFling
        ) {
            // Prominent Top Quick Actions Banner for What's New Window Trigger (Styled with Timer Style Button)
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("card_dev_top_whats_new_trigger")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "What's New Window Test",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Preview the dynamic window with blur (\"${whatsNewMessage.trim()}\")",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Button in developer options styled with the requested Timer Button pill + spinning scallop icon style
                        DevTimerStyleButton(
                            text = "Trigger What's New Window",
                            icon = Icons.Default.AutoAwesome,
                            onClick = {
                                viewModel.showWhatsNewWindow(force = true)
                            },
                            testTag = "button_dev_top_trigger_whats_new"
                        )
                    }
                }
            }

            item {
                WavyDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    waveLength = 34f,
                    amplitude = 6f,
                    thickness = 4f,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Section Header
            item {
                Text(
                    text = "Preferences & Features",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DeveloperOptionSimpleRow(
                        title = "Bluetooth proximity",
                        subtitle = "AirTag-style BLE, GATT RSSI, polar compass & walking proximity finder",
                        icon = Icons.Default.BluetoothSearching,
                        checked = isBtProximity,
                        onCheckedChange = { enabled ->
                            viewModel.setBtProximityEnabled(enabled)
                            hasBtScanPermission = viewModel.hasBluetoothScanPermissions()
                            if (enabled && !hasBtScanPermission) {
                                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH_SCAN,
                                        Manifest.permission.BLUETOOTH_CONNECT
                                    )
                                } else {
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                }
                                btPermLauncher.launch(perms)
                            }
                        },
                        testTag = "toggle_dev_bt_proximity"
                    )

                    AnimatedVisibility(
                        visible = isBtProximity,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("dev_bt_proximity_scanner_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Live Bluetooth Proximity Finder",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = when {
                                                !hasBtScanPermission -> "Bluetooth scan permission required"
                                                isNearbyBtScanning -> "Scanning nearby BLE & paired devices (${nearbyBtDevices.size})"
                                                else -> "Scanner paused • Tap Scan to find nearby devices"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (!hasBtScanPermission) {
                                        FilledTonalButton(
                                            onClick = {
                                                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                    arrayOf(
                                                        Manifest.permission.BLUETOOTH_SCAN,
                                                        Manifest.permission.BLUETOOTH_CONNECT
                                                    )
                                                } else {
                                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                                }
                                                btPermLauncher.launch(perms)
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("btn_dev_bt_grant_permission")
                                        ) {
                                            Text("Allow", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        FilledTonalButton(
                                            onClick = {
                                                if (isNearbyBtScanning) {
                                                    viewModel.stopNearbyBtScan()
                                                } else {
                                                    viewModel.startNearbyBtScan()
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("btn_dev_bt_toggle_scan")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isNearbyBtScanning) "Pause" else "Scan",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (hasBtScanPermission) {
                                    if (nearbyBtDevices.isEmpty()) {
                                        Text(
                                            text = "Listening for nearby Bluetooth signals... Keep Bluetooth on and move near a device.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 6.dp)
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            nearbyBtDevices.take(8).forEach { dev ->
                                                val hasLiveSignal = dev.rssi > -98
                                                val signalBars = when {
                                                    !hasLiveSignal -> 0
                                                    dev.smoothedRssi >= -56f -> 4
                                                    dev.smoothedRssi >= -68f -> 3
                                                    dev.smoothedRssi >= -80f -> 2
                                                    else -> 1
                                                }
                                                val barColor = when (signalBars) {
                                                    4 -> PixelGreen
                                                    3 -> MaterialTheme.colorScheme.primary
                                                    2 -> MaterialTheme.colorScheme.tertiary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                                Surface(
                                                    onClick = {
                                                        val target = BluetoothCarDevice(
                                                            address = dev.address,
                                                            name = dev.name,
                                                            deviceType = if (dev.isBle) "BLE Device" else "Bluetooth",
                                                            isMonitoredCar = false
                                                        )
                                                        viewModel.stopNearbyBtScan()
                                                        viewModel.startBtProximityFinder(
                                                            device = target,
                                                            useActiveSpotGps = dev.isPaired
                                                        )
                                                        viewModel.selectTab(AppTab.COMPASS_RADAR)
                                                    },
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("dev_bt_nearby_item_${dev.address}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Text(
                                                                    text = dev.name,
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = MaterialTheme.colorScheme.onSurface,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f, fill = false)
                                                                )
                                                                if (dev.isPaired) {
                                                                    Surface(
                                                                        shape = CircleShape,
                                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                                    ) {
                                                                        Text(
                                                                            text = "Paired",
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            val metaText = if (hasLiveSignal) {
                                                                val distLabel = if (dev.distanceMeters < 10f) {
                                                                    String.format(java.util.Locale.US, "~%.1fm", dev.distanceMeters)
                                                                } else {
                                                                    "~${dev.distanceMeters.toInt()}m"
                                                                }
                                                                "$distLabel • ${dev.smoothedRssi.toInt()} dBm • ${dev.address.takeLast(8)}"
                                                            } else {
                                                                "Paired • Tap to actively track signal"
                                                            }
                                                            Text(
                                                                text = metaText,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (hasLiveSignal) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }

                                                        Spacer(modifier = Modifier.width(8.dp))

                                                        // 4-bar live signal meter + Track chip
                                                        Row(
                                                            verticalAlignment = Alignment.Bottom,
                                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                            modifier = Modifier.padding(end = 8.dp)
                                                        ) {
                                                            for (b in 1..4) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .width(3.5.dp)
                                                                        .height((5 + b * 3).dp)
                                                                        .background(
                                                                            color = if (b <= signalBars) barColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                                            shape = RoundedCornerShape(2.dp)
                                                                        )
                                                                )
                                                            }
                                                        }

                                                        Surface(
                                                            shape = CircleShape,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.height(30.dp)
                                                        ) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier.padding(horizontal = 10.dp)
                                                            ) {
                                                                Text(
                                                                    text = "Find",
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = MaterialTheme.colorScheme.onPrimary
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "Test BT disconnect",
                    subtitle = "Show small pill test disconnect button on each vehicle in Car BT menu",
                    icon = Icons.Default.Bluetooth,
                    checked = isBtDisconnectTestEnabled,
                    onCheckedChange = { viewModel.setBtDisconnectTestEnabled(it) },
                    testTag = "toggle_dev_bt_disconnect_test"
                )
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "Remove smooth scrolling",
                    subtitle = "Remove custom inertia glide, keeping default simple and smooth scrolling without trying too hard",
                    icon = Icons.Default.SwapVert,
                    checked = isSimpleScrollEnabled,
                    onCheckedChange = { viewModel.setDevSimpleScrollEnabled(it) },
                    testTag = "toggle_dev_remove_smooth_scroll"
                )
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "Capy cars",
                    subtitle = "Enable capibara Cars as a third car style option",
                    icon = Icons.Default.Pets,
                    checked = isCapyCarsEnabled,
                    onCheckedChange = { viewModel.setDevCapyCarsEnabled(it) },
                    testTag = "toggle_dev_capy_cars"
                )
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "Capy car game",
                    subtitle = "Enable 2D driving game Easter egg on tapping & holding Capybara car artwork",
                    icon = Icons.Default.SportsEsports,
                    checked = isCapyGameEnabled,
                    onCheckedChange = { viewModel.setDevCapyGameEnabled(it) },
                    testTag = "toggle_dev_capy_game"
                )
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "Walk Away with Bluetooth save",
                    subtitle = "Allow Walk Away auto-save to still trigger even if location was automatically saved by Bluetooth",
                    icon = Icons.Default.LocationOn,
                    checked = isGeofenceAfterBtEnabled,
                    onCheckedChange = { viewModel.setDevGeofenceAfterBtEnabled(it) },
                    testTag = "toggle_dev_geofence_after_bt"
                )
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "BT & Walk Away duplicate guard",
                    subtitle = "Suppress Walk Away after Bluetooth saves (30s debounce, 3m session gate, 45m radius) to prevent double entries",
                    icon = Icons.Default.Shield,
                    checked = isBtWalkAwayDedupEnabled,
                    onCheckedChange = { viewModel.setDevBtWalkAwayDedupEnabled(it) },
                    testTag = "toggle_dev_bt_walk_away_dedup"
                )
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "Fun walk away icon",
                    subtitle = "Use the illustrated car and walking person icon for the Walk Away feature",
                    icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                    checked = isDevFunWalkAwayIcon,
                    onCheckedChange = { viewModel.setDevFunWalkAwayIcon(it) },
                    testTag = "toggle_dev_fun_walk_away_icon"
                )
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "Fun settings icons",
                    subtitle = "Use expressive scalloped, star, clover, and polygon shapes for settings icons",
                    icon = Icons.Default.AutoAwesome,
                    checked = isDevFunSettingsIcons,
                    onCheckedChange = { viewModel.setDevFunSettingsIcons(it) },
                    testTag = "toggle_dev_fun_settings_icons"
                )
            }

            item {
                DeveloperOptionSimpleRow(
                    title = "Expressive maps",
                    subtitle = "Warm hand-illustrated Mediterranean cartography with 2.5D terracotta buildings, turquoise ripple water & 3D landmarks",
                    icon = Icons.Default.Map,
                    checked = isExpressiveMapsEnabled,
                    onCheckedChange = { viewModel.setDevExpressiveMapsEnabled(it) },
                    testTag = "toggle_dev_expressive_maps"
                )
            }

            item {
                val isCurrentlyDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DeveloperOptionSimpleRow(
                        title = "Smooth dark / light mode transition",
                        subtitle = "Fast, smooth transitioning animation from dark mode to light mode and vice versa",
                        icon = Icons.Default.BrightnessAuto,
                        checked = isSmoothThemeTransitionEnabled,
                        onCheckedChange = { viewModel.setDevSmoothThemeTransitionEnabled(it) },
                        testTag = "toggle_dev_smooth_theme_transition"
                    )

                    AnimatedVisibility(
                        visible = isSmoothThemeTransitionEnabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            com.example.ui.components.CarBluetoothArtworkBanner(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(128.dp)
                            )

                            DevTimerStyleButton(
                                text = if (isCurrentlyDark) "Transition to Light Mode" else "Transition to Dark Mode",
                                icon = Icons.Default.BrightnessAuto,
                                onClick = {
                                    val nextMode = if (isCurrentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK
                                    viewModel.setThemeMode(nextMode)
                                },
                                testTag = "button_dev_test_smooth_theme_transition"
                            )
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("dev_custom_coords_container")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setDevCustomFarAwayCoordsEnabled(!isCustomCoordsEnabled) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isCustomCoordsEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    CustomFarAwayIcon(
                                        modifier = Modifier.size(24.dp),
                                        tint = if (isCustomCoordsEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column {
                                Text(
                                    text = "Custom far away parking location",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Paste custom coordinates to simulate a distant parking spot and test long-distance navigation",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Switch(
                            checked = isCustomCoordsEnabled,
                            onCheckedChange = { viewModel.setDevCustomFarAwayCoordsEnabled(it) },
                            modifier = Modifier.testTag("toggle_dev_custom_far_away_coords")
                        )
                    }

                    AnimatedVisibility(
                        visible = isCustomCoordsEnabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customCoordsInput,
                                onValueChange = { viewModel.setCustomFarAwayCoordsInput(it) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_dev_custom_coords"),
                                placeholder = {
                                    Text(
                                        text = "e.g. 48.8584, 2.2945 or Google Maps link",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    CustomFarAwayIcon(
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                trailingIcon = {
                                    if (customCoordsInput.isNotBlank()) {
                                        IconButton(
                                            onClick = { viewModel.setCustomFarAwayCoordsInput("") },
                                            modifier = Modifier.testTag("btn_dev_clear_custom_coords")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Clear,
                                                contentDescription = "Clear input",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                val clip = clipboardManager.getText()?.text
                                                if (!clip.isNullOrBlank()) {
                                                    viewModel.setCustomFarAwayCoordsInput(clip)
                                                }
                                            },
                                            modifier = Modifier.testTag("btn_dev_paste_custom_coords")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentPaste,
                                                contentDescription = "Paste from clipboard",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.35f)
                                ),
                                maxLines = 2
                            )

                            Text(
                                text = "Quick far away presets:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val presets = remember {
                                listOf(
                                    "Paris" to "48.8584, 2.2945",
                                    "New York" to "40.7128, -74.0060",
                                    "Tokyo" to "35.6762, 139.6503",
                                    "Sydney" to "-33.8688, 151.2093"
                                )
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(presets) { (city, coords) ->
                                    AssistChip(
                                        onClick = { viewModel.setCustomFarAwayCoordsInput(coords) },
                                        label = { Text(city, fontSize = 12.sp) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                        ),
                                        border = AssistChipDefaults.assistChipBorder(
                                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            enabled = true
                                        )
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DevTimerStyleButton(
                                    text = "Set Location",
                                    icon = Icons.Default.Place,
                                    onClick = {
                                        viewModel.applyCustomFarAwayCoordinates(
                                            coordsText = customCoordsInput,
                                            startNavigation = false,
                                            onResult = { success, msg ->
                                                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    },
                                    pillColor = MaterialTheme.colorScheme.secondaryContainer,
                                    pillTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    isFullWidth = false,
                                    modifier = Modifier.weight(1f),
                                    testTag = "button_dev_apply_custom_coords"
                                )

                                DevTimerStyleButton(
                                    text = "Set & Navigate",
                                    icon = Icons.Default.NearMe,
                                    onClick = {
                                        viewModel.applyCustomFarAwayCoordinates(
                                            coordsText = customCoordsInput,
                                            startNavigation = true,
                                            onResult = { success, msg ->
                                                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    },
                                    pillColor = MaterialTheme.colorScheme.primary,
                                    pillTextColor = MaterialTheme.colorScheme.onPrimary,
                                    isFullWidth = false,
                                    modifier = Modifier.weight(1.2f),
                                    testTag = "button_dev_apply_and_navigate_custom_coords"
                                )
                            }

                            DevTimerStyleButton(
                                text = "Select / Add on Map",
                                icon = Icons.Default.Map,
                                onClick = { showFarAwayMapPicker = true },
                                pillColor = MaterialTheme.colorScheme.tertiaryContainer,
                                pillTextColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                isFullWidth = true,
                                testTag = "button_dev_open_far_away_map"
                            )
                        }
                    }
                }
            }

            item {
                WavyDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    waveLength = 34f,
                    amplitude = 6f,
                    thickness = 4f,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Feature Testing & Simulation Actions styled with the requested Timer Style Buttons
            item {
                Text(
                    text = "Feature Testing & Simulation",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            // Preview Squiggly Loading Screen Button (Direct test for the user's requested squiggly line loading animation)
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    DevTimerStyleButton(
                        text = "Preview Squiggly Loading Screen",
                        icon = Icons.Default.Waves,
                        onClick = { showSquigglyLoadingPreview = true },
                        testTag = "action_dev_preview_squiggly_loading"
                    )
                }
            }


            // Test Walk Away Auto-Park
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    DevTimerStyleButton(
                        text = "Test Walk Away auto-park",
                        icon = Icons.Default.LocationOn,
                        onClick = {
                            viewModel.simulateGeofenceExit()
                            android.widget.Toast.makeText(
                                context,
                                "Simulated walking after driving (Walk Away triggered)",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        testTag = "action_dev_test_geofence_autopark"
                    )
                }
            }

            // Test Bluetooth Auto-Park
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    DevTimerStyleButton(
                        text = "Test Bluetooth auto-park",
                        icon = Icons.Default.Bluetooth,
                        onClick = {
                            viewModel.testBluetoothParkingAutoSave()
                            android.widget.Toast.makeText(
                                context,
                                "Simulated Bluetooth disconnect (Car parking location saved)",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        testTag = "action_dev_test_bt_autopark"
                    )
                }
            }

            // Test No GPS Signal Popup
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    DevTimerStyleButton(
                        text = "Test No GPS Signal popup",
                        icon = Icons.Default.LocationOff,
                        onClick = {
                            viewModel.triggerDevGpsSignalErrorDialog(
                                type = GpsSignalErrorType.NO_SIGNAL
                            )
                        },
                        testTag = "action_dev_test_no_gps_signal_popup"
                    )
                }
            }

            // Test Weak GPS Signal Popup
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    DevTimerStyleButton(
                        text = "Test Weak GPS Signal popup",
                        icon = Icons.Default.GpsNotFixed,
                        onClick = {
                            viewModel.triggerDevGpsSignalErrorDialog(
                                type = GpsSignalErrorType.WEAK_SIGNAL,
                                accuracyMeters = 100f
                            )
                        },
                        testTag = "action_dev_test_weak_gps_signal_popup"
                    )
                }
            }

            // Test Underground Signal Popup
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    DevTimerStyleButton(
                        text = "Test Underground popup",
                        icon = Icons.Default.Layers,
                        onClick = {
                            viewModel.triggerDevGpsSignalErrorDialog(
                                type = GpsSignalErrorType.UNDERGROUND,
                                accuracyMeters = 120f
                            )
                        },
                        testTag = "action_dev_test_underground_popup"
                    )
                }
            }

            item {
                WavyDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    waveLength = 34f,
                    amplitude = 6f,
                    thickness = 4f,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Interactive Distance Slider to preview waypoint fill percentage (Phone & Wear OS)
            item {
                DeveloperOptionDistanceFillSlider(
                    currentProgress = devSimulatedProgress,
                    onProgressChange = { viewModel.setDevSimulatedProgress(it) },
                    onReset = { viewModel.resetDevSimulatedProgress() }
                )
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}



/**
 * Interactive distance slider in Developer Options allowing live preview of
 * waypoint needle fill percentage (0% to 100%) on both Phone and Wear OS.
 */
@Composable
fun DeveloperOptionDistanceFillSlider(
    currentProgress: Float?,
    onProgressChange: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSimulating = currentProgress != null
    var sliderPosition by remember(currentProgress) {
        mutableFloatStateOf(currentProgress ?: 0.5f)
    }
    val percentageInt = (sliderPosition * 100f).roundToInt().coerceIn(0, 100)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("dev_distance_fill_container")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSimulating) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.NearMe,
                            contentDescription = null,
                            tint = if (isSimulating) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column {
                    Text(
                        text = "Waypoint fill preview slider",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isSimulating) "Simulated fill: $percentageInt% (Phone & Wear OS)" else "Real GPS distance • Inactive",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSimulating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isSimulating) {
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("btn_reset_distance_fill")
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Slider(
            value = sliderPosition,
            onValueChange = {
                sliderPosition = it
                onProgressChange(it)
            },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("slider_distance_fill")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "0% (Far away)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "50%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "100% (Arrived)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Developer Option Row with Settings-styled squircle icon badge and Material 3 Switch.
 */
@Composable
fun DeveloperOptionSimpleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (checked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun DeveloperOptionToggleItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    DeveloperOptionSimpleRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        checked = checked,
        onCheckedChange = onCheckedChange,
        testTag = testTag
    )
}

@Composable
fun DeveloperOptionActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
