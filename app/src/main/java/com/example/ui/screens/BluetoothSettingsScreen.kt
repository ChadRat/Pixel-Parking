package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.BluetoothCarDevice
import com.example.ui.components.BackgroundDiagnosticBanner
import com.example.ui.components.BluetoothScallopBadge
import com.example.ui.components.CarBluetoothArtworkBanner
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.ParkingViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BluetoothSettingsSheet(
    viewModel: ParkingViewModel,
    devices: List<BluetoothCarDevice>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val showWhatsNew by viewModel.showWhatsNew.collectAsStateWithLifecycle()
    val sheetBlurRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (showWhatsNew) 24.dp else 0.dp,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 300),
        label = "bt_sheet_blur"
    )

    val scheme = MaterialTheme.colorScheme
    val sheetContainerColor = scheme.surfaceContainerLow
    val dragHandleColor = scheme.onSurfaceVariant.copy(alpha = 0.4f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = sheetContainerColor,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(percent = 50),
                    color = dragHandleColor,
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                ) {}
            }
        },
        modifier = Modifier.testTag("bluetooth_settings_bottom_sheet")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val maxSheetContentHeight = if (constraints.hasBoundedHeight) {
                (maxHeight * 0.90f).coerceAtLeast(340.dp)
            } else {
                680.dp
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .heightIn(max = maxSheetContentHeight)
                    .then(if (sheetBlurRadius > 0.dp) Modifier.blur(sheetBlurRadius) else Modifier)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
            ) {
                BluetoothSettingsContent(
                    viewModel = viewModel,
                    devices = devices,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
fun BluetoothSettingsScreen(
    viewModel: ParkingViewModel,
    devices: List<BluetoothCarDevice>,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BluetoothSettingsSheet(
        viewModel = viewModel,
        devices = devices,
        onDismiss = onBack
    )
}

@Composable
fun BluetoothSettingsContent(
    viewModel: ParkingViewModel,
    devices: List<BluetoothCarDevice>,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f

    // Dynamic M3 colors matching theme
    val heroCardBg = scheme.surfaceContainerHigh
    val heroAccentColor = scheme.primary
    val heroTitleColor = scheme.onSurface
    val heroPillTextColor = scheme.onPrimary
    val itemCardBg = scheme.surfaceContainer

    var deviceToRename by remember { mutableStateOf<BluetoothCarDevice?>(null) }
    var renameInputText by remember { mutableStateOf("") }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.any { it }) {
            viewModel.syncSystemPairedDevices()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.syncSystemPairedDevices()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            if (!hasPerm) {
                btPermissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                viewModel.syncSystemPairedDevices()
            }
        } else {
            viewModel.syncSystemPairedDevices()
        }
        onPauseOrDispose { }
    }

    val monitoredDevices = devices.filter { it.isMonitoredCar }
    val hasMonitored = monitoredDevices.isNotEmpty()
    val isBtProximityEnabled by viewModel.isBtProximityEnabled.collectAsStateWithLifecycle()
    val isBtDisconnectTestEnabled by viewModel.isBtDisconnectTestEnabled.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        // 1. Stationary Hero Header Card (Inspired by What's New hero card + Extra Dim artwork)
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = heroCardBg,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_car_bt_hero_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val pillText = strings.btSelectedVehiclesPill(monitoredDevices.size)
                val vehicleType by viewModel.vehicleType.collectAsStateWithLifecycle()

                // Vector landscape artwork banner with extended bottom ground area housing the Selected Vehicles pill
                CarBluetoothArtworkBanner(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(184.dp),
                    vehicleType = vehicleType,
                    bottomOverlay = {
                        Surface(
                            shape = RoundedCornerShape(percent = 50),
                            color = heroAccentColor,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                                .testTag("pill_bt_status")
                        ) {
                            Text(
                                text = pillText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = heroPillTextColor,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = strings.bluetoothTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = heroTitleColor,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (hasMonitored) {
                        strings.btHeroConfiguredDesc
                    } else {
                        strings.btHeroUnconfiguredDesc
                    },
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. Scrollable Body: Bullet / Device cards underneath Hero
        val scrollState = rememberScrollState()
        var viewportTopY by remember { mutableFloatStateOf(0f) }
        var viewportBottomY by remember { mutableFloatStateOf(0f) }
        val hasScrolled = scrollState.value > 0 || scrollState.isScrollInProgress

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .onGloballyPositioned { coords ->
                    val pos = coords.localToWindow(Offset.Zero)
                    viewportTopY = pos.y
                    viewportBottomY = pos.y + coords.size.height
                }
                .verticalScroll(scrollState)
                .testTag("bluetooth_settings_screen"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Reliability & Background Diagnostics Banner
            BackgroundDiagnosticBanner(
                showWhenAllGranted = false,
                dismissible = false,
                modifier = Modifier.fillMaxWidth()
            )

            // Paired devices header row (without count next to text)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.pairedDevices,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FilledTonalButton(
                    onClick = { viewModel.openSystemBluetoothSettings(context) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("open_system_bt_btn")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.pairNew, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (devices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = itemCardBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BluetoothScallopBadge(
                            badgeColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            icon = Icons.Default.BluetoothSearching,
                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            badgeSize = 48.dp,
                            variantIndex = 0
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.noPairedDevices,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = strings.noPairedSubtitle,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            } else {
                devices.forEachIndexed { index, dev ->
                    GoogleCarBluetoothChoiceItem(
                        device = dev,
                        isMonitored = dev.isMonitoredCar,
                        itemCardBg = itemCardBg,
                        variantIndex = index,
                        viewportTopY = viewportTopY,
                        viewportBottomY = viewportBottomY,
                        canScaleTopEdge = hasScrolled,
                        canScaleBottomEdge = scrollState.maxValue > 0,
                        isBtProximityEnabled = isBtProximityEnabled,
                        isBtDisconnectTestEnabled = isBtDisconnectTestEnabled,
                        onTestDisconnect = { targetDev ->
                            viewModel.simulateBluetoothDisconnect(targetDev.name, targetDev.address)
                            Toast.makeText(context, "Testing disconnect for ${targetDev.name}...", Toast.LENGTH_SHORT).show()
                        },
                        onStartProximityFinder = { targetDev ->
                            val success = viewModel.startBtProximityFinder(targetDev)
                            if (success) {
                                viewModel.selectTab(AppTab.COMPASS_RADAR)
                            } else {
                                Toast.makeText(context, "Device not connected", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onToggleMonitor = { isChecked ->
                            viewModel.toggleMonitoredDevice(dev.address, isChecked)
                        },
                        onRename = {
                            deviceToRename = dev
                            renameInputText = dev.name
                        },
                        onDelete = {
                            viewModel.deleteBluetoothDevice(dev.address)
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3. Pinned Bottom "Got it" Confirmation Button matching What's New
        Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = heroAccentColor,
                contentColor = heroPillTextColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("btn_car_bt_got_it")
        ) {
            Text(
                text = strings.whatsNewGotIt,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    // RENAME VEHICLE DIALOG (Minimal Settings-style floating window)
    if (deviceToRename != null) {
        val targetDev = deviceToRename!!
        val originalBtName = targetDev.originalName.ifBlank { targetDev.name }
        var isNameFocused by remember { mutableStateOf(false) }

        Dialog(onDismissRequest = { deviceToRename = null }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_bt_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Settings-style minimal header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Bluetooth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.renameVehicle,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = originalBtName,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Minimal Settings-card tonal text input
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (isNameFocused) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 16.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (renameInputText.isEmpty()) {
                                    Text(
                                        text = originalBtName,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = renameInputText,
                                    onValueChange = { renameInputText = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { isNameFocused = it.isFocused }
                                        .testTag("rename_bt_input")
                                )
                            }

                            if (renameInputText.isNotEmpty()) {
                                IconButton(
                                    onClick = { renameInputText = "" },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = strings.cancel,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Dev-only disconnect trigger (hidden during normal use for minimal UI)
                    if (isBtDisconnectTestEnabled) {
                        FilledTonalButton(
                            onClick = {
                                val activeName = if (renameInputText.isNotBlank()) renameInputText.trim() else targetDev.name
                                if (renameInputText.isNotBlank() && renameInputText.trim() != targetDev.name) {
                                    viewModel.renameBluetoothDevice(targetDev.address, renameInputText.trim())
                                }
                                viewModel.simulateBluetoothDisconnect(activeName, targetDev.address)
                                deviceToRename = null
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .testTag("test_disconnect_dialog_btn")
                        ) {
                            Text(
                                text = "Test Disconnect",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Balanced single-row Cancel + Save pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { deviceToRename = null },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                        ) {
                            Text(
                                text = strings.cancel,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = {
                                if (renameInputText.isNotBlank()) {
                                    viewModel.renameBluetoothDevice(targetDev.address, renameInputText.trim())
                                }
                                deviceToRename = null
                            },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 46.dp)
                                .testTag("confirm_rename_bt_btn")
                        ) {
                            Text(
                                text = strings.save,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GoogleCarBluetoothChoiceItem(
    device: BluetoothCarDevice,
    isMonitored: Boolean,
    itemCardBg: Color = MaterialTheme.colorScheme.surfaceContainer,
    variantIndex: Int = 0,
    viewportTopY: Float = 0f,
    viewportBottomY: Float = 0f,
    canScaleTopEdge: Boolean = false,
    canScaleBottomEdge: Boolean = false,
    isBtProximityEnabled: Boolean = false,
    isBtDisconnectTestEnabled: Boolean = false,
    onTestDisconnect: (BluetoothCarDevice) -> Unit = {},
    onStartProximityFinder: (BluetoothCarDevice) -> Unit = {},
    onToggleMonitor: (Boolean) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var itemTopY by remember { mutableFloatStateOf(0f) }
    var itemHeightPx by remember { mutableFloatStateOf(0f) }

    val targetScale = remember(
        itemTopY,
        itemHeightPx,
        viewportTopY,
        viewportBottomY,
        canScaleTopEdge,
        canScaleBottomEdge
    ) {
        val viewportH = viewportBottomY - viewportTopY
        if (viewportH <= 1f || itemHeightPx <= 1f) {
            1f
        } else {
            val itemBottomY = itemTopY + itemHeightPx
            val edgeZone = itemHeightPx * 1.40f

            // Top edge proximity (as item is about to scroll out the top or be revealed from top)
            val topFactor = if (canScaleTopEdge) {
                val visibleBelowTop = itemBottomY - viewportTopY
                (visibleBelowTop / edgeZone).coerceIn(0f, 1f)
            } else {
                1f
            }

            // Bottom edge proximity (as item is about to scroll out the bottom or be revealed from bottom)
            val bottomFactor = if (canScaleBottomEdge) {
                val visibleAboveBottom = viewportBottomY - itemTopY
                (visibleAboveBottom / edgeZone).coerceIn(0f, 1f)
            } else {
                1f
            }

            val f = kotlin.math.min(topFactor, bottomFactor)
            // C2-continuous quintic smootherstep curve for ultra-smooth easing between 3.5/4 (0.875f) and 1.0f
            val smooth = f * f * f * (f * (f * 6f - 15f) + 10f)
            0.875f + 0.125f * smooth
        }
    }

    val animatedScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = targetScale,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
            stiffness = 220f
        ),
        label = "bt_item_scroll_scale"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                itemTopY = coords.localToWindow(Offset.Zero).y
                itemHeightPx = coords.size.height.toFloat()
            }
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
            .clip(RoundedCornerShape(22.dp))
            .clickable { onToggleMonitor(!isMonitored) }
            .testTag("bt_choice_item_${device.address}"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMonitored) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                itemCardBg
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    // Scallop Seal Badge with unique smooth harmonic wave per device
                    val badgeColor = if (isMonitored) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    val badgeIconColor = if (isMonitored) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val deviceIcon = if (device.deviceType.contains("Car", ignoreCase = true) || isMonitored) {
                        Icons.Default.DirectionsCar
                    } else {
                        Icons.Default.Bluetooth
                    }

                    BluetoothScallopBadge(
                        badgeColor = badgeColor,
                        icon = deviceIcon,
                        iconColor = badgeIconColor,
                        badgeSize = 46.dp,
                        variantIndex = variantIndex
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = device.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = onRename,
                                modifier = Modifier
                                    .size(24.dp)
                                    .testTag("rename_bt_btn_${device.address}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Rename vehicle",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        val strings = LocalAppStrings.current
                        val origText = if (device.isCustomRenamed && device.originalName.isNotBlank() && !device.originalName.equals(device.name, ignoreCase = true)) {
                            "Orig: ${device.originalName} • "
                        } else ""
                        val statusDesc = if (isMonitored) strings.btAutoParksOnDisconnect else "${device.deviceType} • $origText${device.address}"
                        Text(
                            text = statusDesc,
                            fontSize = 12.sp,
                            color = if (isMonitored) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isBtDisconnectTestEnabled) {
                        Surface(
                            onClick = { onTestDisconnect(device) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .testTag("test_disconnect_pill_${device.address}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bluetooth,
                                    contentDescription = "Test disconnect",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Test",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    if (isBtProximityEnabled) {
                        IconButton(
                            onClick = { onStartProximityFinder(device) },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .testTag("bt_find_device_btn_${device.address}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.BluetoothSearching,
                                contentDescription = "Find my device",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Switch(
                        checked = isMonitored,
                        onCheckedChange = onToggleMonitor,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("switch_car_bt_${device.address}")
                    )
                }
            }

            // Option to delete custom added device
            if (device.address.startsWith("AA:BB:CC")) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("delete_bt_btn_${device.address}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete device",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
