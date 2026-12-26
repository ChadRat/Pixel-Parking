package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import com.example.ui.components.WaypointMapsTimerStyleButton
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.PixelRed
import com.example.ui.viewmodel.ParkingViewModel
import com.example.util.HapticHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    viewModel: ParkingViewModel,
    spots: List<ParkingSpot>,
    isNavBarVisible: Boolean = true,
    onMapOpenChanged: (Boolean) -> Unit = {},
    onOpenHistoryMap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val appLanguage by viewModel.appLanguage.collectAsState()
    val isGreek = appLanguage == AppLanguage.GREEK
    var showHistoryMap by remember { mutableStateOf(false) }
    var wasHistoryMapOpened by remember { mutableStateOf(false) }

    LaunchedEffect(showHistoryMap) {
        if (onOpenHistoryMap == null) {
            if (showHistoryMap) {
                wasHistoryMapOpened = true
                onMapOpenChanged(true)
            } else if (wasHistoryMapOpened) {
                onMapOpenChanged(false)
            }
        }
    }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchVisible by remember { mutableStateOf(false) }
    val isSearchExpanded = isSearchVisible || searchQuery.isNotBlank()
    val searchButtonRotation by animateFloatAsState(
        targetValue = if (isSearchExpanded) 90f else 0f,
        animationSpec = tween(
            durationMillis = 800,
            easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f)
        ),
        label = "search_button_rotation"
    )
    var showClearDialog by remember { mutableStateOf(false) }
    var editingSpotId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }

    val pinnedSpotIds by viewModel.pinnedSpotIds.collectAsStateWithLifecycle()

    val filteredSpots = remember(spots, searchQuery, pinnedSpotIds) {
        spots.filter {
            it.spotName.contains(searchQuery, ignoreCase = true) ||
                    it.address.contains(searchQuery, ignoreCase = true) ||
                    it.floorLevel.contains(searchQuery, ignoreCase = true) ||
                    it.note.contains(searchQuery, ignoreCase = true)
        }.sortedWith(
            compareByDescending<ParkingSpot> { pinnedSpotIds.contains(it.id) }
                .thenByDescending { it.timestamp }
        )
    }

    val currentEditingSpot = remember(editingSpotId, spots) {
        editingSpotId?.let { id -> spots.firstOrNull { it.id == id } }
    }
    LaunchedEffect(editingSpotId, currentEditingSpot) {
        if (editingSpotId != null && currentEditingSpot == null) {
            editingSpotId = null
        }
    }
    val carBadgeStyle by viewModel.carBadgeStyle.collectAsState()
    val capyVariant by viewModel.capyVariant.collectAsState()
    val isTimerRunning by viewModel.timerIsRunning.collectAsStateWithLifecycle()
    val timerRemainingSeconds by viewModel.timerRemainingSeconds.collectAsStateWithLifecycle()
    val showTimerDialog by viewModel.showTimerDialog.collectAsStateWithLifecycle()

    val smoothFling = com.example.util.rememberSmoothFlingBehavior()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val animatedBottomSpacerHeight by animateDpAsState(
        targetValue = if (isNavBarVisible) 102.dp else 24.dp,
        animationSpec = tween(
            durationMillis = 650,
            easing = FastOutSlowInEasing
        ),
        label = "history_bottom_spacer_height"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 18.dp)
            .testTag("history_screen"),
        contentPadding = PaddingValues(top = 16.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        flingBehavior = smoothFling
    ) {
        // Header & Animated Search Bar
        item(key = "history_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = strings.historyTitle,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                if (isGreek) "${filteredSpots.size} θέσεις βρέθηκαν" else "${filteredSpots.size} spots found"
                            } else {
                                "${spots.size} ${strings.historySubtitle}"
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Small Search Button (squircle shape with well-rounded corners, smaller than the 36dp delete button, smooth 1/4 rotation)
                        Surface(
                            onClick = {
                                val nextState = !isSearchVisible
                                isSearchVisible = nextState
                                if (!nextState) {
                                    searchQuery = ""
                                }
                                HapticHelper.performSearchQuarterTurnHaptic(context)
                            },
                            shape = RoundedCornerShape(13.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .size(32.dp)
                                .graphicsLayer {
                                    rotationZ = searchButtonRotation
                                }
                                .testTag("toggle_history_search_btn")
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search Entries",
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer {
                                            rotationZ = -searchButtonRotation
                                        },
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        if (spots.isNotEmpty()) {
                            Surface(
                                onClick = { showClearDialog = true },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("clear_history_btn")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.DeleteSweep,
                                        contentDescription = "Clear History",
                                        modifier = Modifier.size(20.dp),
                                        tint = PixelRed
                                    )
                                }
                            }
                        }
                    }
                }

                // Search Bar expands downwards smoothly without overlapping list items
                AnimatedVisibility(
                    visible = isSearchExpanded,
                    enter = expandVertically(
                        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
                        expandFrom = Alignment.Top
                    ) + fadeIn(animationSpec = tween(durationMillis = 250)),
                    exit = shrinkVertically(
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    ) + fadeOut(animationSpec = tween(durationMillis = 180)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .padding(top = 12.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(strings.searchSpots) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Clear search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_search_input")
                        )
                    }
                }
            }
        }

        if (filteredSpots.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (strings.vehicleType.isMotorcycleOnly) Icons.Default.TwoWheeler else Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                if (isGreek) "Δεν βρέθηκαν θέσεις για '$searchQuery'" else "No spots match '$searchQuery'"
                            } else {
                                strings.noSpotsSubtitle
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredSpots, key = { it.id }) { spot ->
                val isPinned = pinnedSpotIds.contains(spot.id)
                SwipeableHistorySpotRow(
                    spot = spot,
                    isPinned = isPinned,
                    onTogglePin = { viewModel.togglePinSpot(spot.id) },
                    onNavigateMaps = { viewModel.openGoogleMapsNavigation(context, spot) },
                    onNavigateCompass = { viewModel.setActiveNavigationTarget(spot) },
                    onShare = { viewModel.shareParkingLocation(context, spot, linkOnly = true) },
                    onEdit = { editingSpotId = spot.id },
                    onDelete = { viewModel.deleteSpot(spot.id) }
                )
            }
        }
    }

        // Bottom-Right Floating Map Button styled identically to the Google Maps button in the Waypoint tab
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.End
        ) {
            WaypointMapsTimerStyleButton(
                text = strings.locationsMap,
                onClick = {
                    if (onOpenHistoryMap != null) {
                        onOpenHistoryMap()
                    } else {
                        showHistoryMap = true
                    }
                },
                isFullWidth = false,
                badgeShape = com.example.ui.components.MapBadgeShape.ROUNDED_PENTAGON,
                testTag = "history_open_map_button"
            )

            Spacer(
                modifier = Modifier
                    .height(animatedBottomSpacerHeight)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            )
        }

        if (onOpenHistoryMap == null && showHistoryMap) {
            HistoryHeatmapMapScreen(
                viewModel = viewModel,
                spots = spots,
                onBack = { showHistoryMap = false }
            )
        }
    }

    // Comprehensive Edit Spot Dialog
    if (currentEditingSpot != null) {
        EditSpotDialog(
            initialSpot = currentEditingSpot,
            carBadgeStyle = carBadgeStyle,
            capyVariant = capyVariant,
            isTimerRunning = isTimerRunning,
            timerRemainingSeconds = timerRemainingSeconds,
            isTimerOpen = showTimerDialog,
            viewModel = viewModel,
            onOpenTimer = { viewModel.openParkingTimer() },
            onDismiss = { editingSpotId = null },
            onSave = { name, floor, note, customLat, customLng, customAddress, photoUri ->
                viewModel.updateHistorySpot(
                    id = currentEditingSpot.id,
                    name = name,
                    floor = floor,
                    note = note,
                    customLat = customLat,
                    customLng = customLng,
                    customAddress = customAddress,
                    photoUri = photoUri,
                    updatePhoto = true
                )
                editingSpotId = null
            },
            onRefreshGps = { viewModel.refreshCurrentLocation() },
            showHistoryNavigationActions = true,
            onAutoSave = { name, floor, note, photoUri ->
                viewModel.updateHistorySpot(
                    id = currentEditingSpot.id,
                    name = name,
                    floor = floor,
                    note = note,
                    photoUri = photoUri,
                    updatePhoto = true
                )
            },
            onSaveAndNavigateWaypoint = { name, floor, note, photoUri ->
                viewModel.saveHistorySpotAndNavigateWaypoint(
                    id = currentEditingSpot.id,
                    name = name,
                    floor = floor,
                    note = note,
                    photoUri = photoUri,
                    updatePhoto = true
                )
                editingSpotId = null
            },
            onSaveAndNavigateMaps = { name, floor, note, photoUri ->
                viewModel.saveHistorySpotAndOpenMaps(
                    context = context,
                    id = currentEditingSpot.id,
                    name = name,
                    floor = floor,
                    note = note,
                    photoUri = photoUri,
                    updatePhoto = true
                )
                editingSpotId = null
            },
            onNavigateWaypoint = {
                val latestSpot = spots.firstOrNull { it.id == currentEditingSpot.id } ?: currentEditingSpot
                viewModel.setActiveNavigationTarget(latestSpot)
                editingSpotId = null
            },
            onNavigateMaps = {
                val latestSpot = spots.firstOrNull { it.id == currentEditingSpot.id } ?: currentEditingSpot
                viewModel.openGoogleMapsNavigation(context, latestSpot)
                editingSpotId = null
            }
        )
    }

    if (showClearDialog) {
        var confirmationInput by remember { mutableStateOf("") }
        var deletePinned by remember { mutableStateOf(false) }
        val trimmedConfirmation = confirmationInput.trim()
        val isConfirmed = trimmedConfirmation.equals("DELETE", ignoreCase = true) ||
            (isGreek && trimmedConfirmation.equals("ΔΙΑΓΡΑΦΗ", ignoreCase = true))
        val pinnedCount = remember(spots, pinnedSpotIds) {
            spots.count { pinnedSpotIds.contains(it.id) }
        }

        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = strings.clearAllConfirmTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = strings.clearAllConfirmMsg,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )

                    // Delete Pinned Entries Toggle (Disabled by default)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = if (deletePinned) PixelRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isGreek) "Διαγραφή και των καρφιτσωμένων" else "Delete pinned entries as well",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (deletePinned) {
                                            if (isGreek) {
                                                if (pinnedCount > 0) "Θα διαγραφούν και οι $pinnedCount καρφιτσωμένες θέσεις" else "Θα διαγραφούν και οι καρφιτσωμένες θέσεις"
                                            } else {
                                                if (pinnedCount > 0) "All $pinnedCount pinned spot(s) will also be deleted" else "Pinned spots will also be deleted"
                                            }
                                        } else {
                                            if (isGreek) {
                                                if (pinnedCount > 0) "Θα διατηρηθούν $pinnedCount καρφιτσωμένες θέσεις" else "Διατηρεί τυχόν καρφιτσωμένες θέσεις"
                                            } else {
                                                if (pinnedCount > 0) "$pinnedCount pinned spot(s) will be preserved" else "Preserves any pinned spots"
                                            }
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = deletePinned,
                                onCheckedChange = { deletePinned = it },
                                modifier = Modifier.testTag("toggle_delete_pinned_switch")
                            )
                        }
                    }

                    // Confirmation Text Box Requirement: type DELETE
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isGreek) "Πληκτρολογήστε DELETE για επιβεβαίωση:" else "Type DELETE to confirm:",
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = confirmationInput,
                            onValueChange = { confirmationInput = it },
                            placeholder = { Text("DELETE") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PixelRed,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_all_confirmation_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isConfirmed) {
                            viewModel.clearHistory(keepPinned = !deletePinned)
                            showClearDialog = false
                            HapticHelper.performHoldStepTick(context)
                        }
                    },
                    enabled = isConfirmed,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelRed,
                        contentColor = Color.White,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.testTag("confirm_clear_history_btn")
                ) {
                    Text(
                        text = strings.clearAll,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(strings.cancel)
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }
}

/**
 * Swipeable History Row:
 * - Beside each box: small Notes / Edit button matching recent spots button styling.
 * - Swipe right: smoothly reveals Delete action on the left side.
 * - Swipe left: smoothly reveals Edit action on the right side.
 */
@Composable
fun SwipeableHistorySpotRow(
    spot: ParkingSpot,
    isPinned: Boolean = false,
    onTogglePin: () -> Unit = {},
    onNavigateMaps: () -> Unit,
    onNavigateCompass: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxRightSwipePx = with(density) { 72.dp.toPx() }
    val maxLeftSwipePx = with(density) { 156.dp.toPx() }
    val edgeSwipeZonePx = with(density) { 30.dp.toPx() }
    val tabSwitchFlickSpeedPxPerMs = with(density) { 2.2f.dp.toPx() }
    val deleteRed = Color(0xFF92312E)

    // Synchronous float state read ONLY in graphicsLayer, pointerInput, and onClick (0 recompositions during drag!)
    val currentOffsetXState = remember(spot.id) { mutableFloatStateOf(0f) }
    val settleJobHolder = remember(spot.id) { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    // 0 = closed, 1 = right-swiped (Delete revealed), -1 = left-swiped (Pin/Share/Edit revealed)
    // Updated ONLY when the row settles open/closed so clickable(enabled) NEVER flips mid-drag!
    var openSide by remember(spot.id) { mutableIntStateOf(0) }

    fun animateOffsetTo(target: Float, initialVelocity: Float = 0f) {
        settleJobHolder[0]?.cancel()
        openSide = when {
            target > 0f -> 1
            target < 0f -> -1
            else -> 0
        }
        val startValue = currentOffsetXState.floatValue
        if (kotlin.math.abs(startValue - target) < 0.5f && kotlin.math.abs(initialVelocity) < 10f) {
            currentOffsetXState.floatValue = target
            return
        }
        settleJobHolder[0] = coroutineScope.launch {
            Animatable(startValue).animateTo(
                targetValue = target,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = 0.84f,
                    stiffness = 520f
                )
            ) {
                currentOffsetXState.floatValue = value
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(spot.id) {
                // Match HorizontalPager / LazyColumn slop exactly so deliberate row slides are never stolen first
                val slopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    val pointerId = down.id
                    val downTime = down.uptimeMillis
                    val startX = down.position.x
                    val startY = down.position.y
                    val rowWidth = size.width.toFloat().coerceAtLeast(1f)
                    val wasAlreadyOpen = kotlin.math.abs(currentOffsetXState.floatValue) > 6f

                    // 1. If the row is closed and the gesture starts in the outer screen-edge bezel zone,
                    // yield immediately so edge swipes always switch tabs cleanly.
                    val startedInScreenEdgeZone =
                        startX < edgeSwipeZonePx || startX > (rowWidth - edgeSwipeZonePx)
                    if (!wasAlreadyOpen && startedInScreenEdgeZone) {
                        return@awaitEachGesture
                    }

                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var isRowDragging = false
                    var yieldedToParent = false
                    var dragAnchorX = startX
                    var dragAnchorOffsetX = currentOffsetXState.floatValue
                    var lastAppliedX = startX

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            if (isRowDragging) {
                                change.consume()
                            }
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            break
                        }

                        if (yieldedToParent) {
                            continue
                        }

                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        if (!isRowDragging) {
                            if (change.isConsumed) {
                                yieldedToParent = true
                                continue
                            }

                            val dxFromStart = change.position.x - startX
                            val dyFromStart = change.position.y - startY
                            val absDx = kotlin.math.abs(dxFromStart)
                            val absDy = kotlin.math.abs(dyFromStart)

                            // Wait until the finger moves past touch slop so taps on revealed buttons & card fire cleanly
                            if (absDx < slopPx && absDy < slopPx) {
                                continue
                            }

                            // Vertical scroll -> yield immediately to LazyColumn
                            if (absDy > absDx * 0.85f) {
                                yieldedToParent = true
                                continue
                            }

                            // If the row is closed, distinguish fast tab-navigation flicks from deliberate row slides
                            if (!wasAlreadyOpen) {
                                val elapsedMs = (change.uptimeMillis - downTime).coerceAtLeast(1L)
                                val initialSpeedPxPerMs = absDx / elapsedMs.toFloat()
                                if (initialSpeedPxPerMs >= tabSwitchFlickSpeedPxPerMs && elapsedMs < 65L) {
                                    yieldedToParent = true
                                    continue
                                }
                            }

                            isRowDragging = true
                            settleJobHolder[0]?.cancel()
                            dragAnchorX = change.position.x
                            dragAnchorOffsetX = currentOffsetXState.floatValue
                            lastAppliedX = change.position.x
                            change.consume()
                        } else {
                            change.consume()
                            // Filter sub-pixel capacitive jitter when user holds finger still
                            if (kotlin.math.abs(change.position.x - lastAppliedX) < 0.75f) {
                                continue
                            }
                            lastAppliedX = change.position.x
                            // Track directly in stationary parent Box coordinate space (zero feedback oscillation!)
                            val rawNext = dragAnchorOffsetX + (change.position.x - dragAnchorX)
                            currentOffsetXState.floatValue = when {
                                rawNext > maxRightSwipePx -> {
                                    val extra = rawNext - maxRightSwipePx
                                    maxRightSwipePx + (extra * 0.18f).coerceAtMost(24f)
                                }
                                rawNext < -maxLeftSwipePx -> {
                                    val extra = -maxLeftSwipePx - rawNext
                                    -maxLeftSwipePx - (extra * 0.18f).coerceAtMost(28f)
                                }
                                else -> rawNext
                            }
                        }
                    }

                    if (isRowDragging) {
                        val offsetNow = currentOffsetXState.floatValue
                        val velocityX = velocityTracker.calculateVelocity().x
                        val target = when {
                            // Swiping/opening to the right (revealing Delete on left)
                            offsetNow > 0f -> {
                                if (offsetNow > maxRightSwipePx * 0.45f || velocityX > 550f) {
                                    maxRightSwipePx
                                } else {
                                    0f
                                }
                            }
                            // Swiping/opening to the left (revealing Pin, Share, Edit on right)
                            offsetNow < 0f -> {
                                if (offsetNow < -maxLeftSwipePx * 0.38f || velocityX < -550f) {
                                    -maxLeftSwipePx
                                } else {
                                    0f
                                }
                            }
                            else -> 0f
                        }
                        animateOffsetTo(target, initialVelocity = velocityX)
                    }
                }
            }
            .testTag("history_spot_row_${spot.id}")
    ) {
        // Background Action on Left: Delete (always mounted and animated in GPU graphicsLayer with 0 recompositions)
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = deleteRed,
                modifier = Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        val p = (currentOffsetXState.floatValue / maxRightSwipePx).coerceIn(0f, 1f)
                        alpha = p
                        val s = 0.6f + 0.4f * p
                        scaleX = s
                        scaleY = s
                        translationX = -(1f - p) * 14f
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = openSide == 1) {
                        if (currentOffsetXState.floatValue > maxRightSwipePx * 0.4f) {
                            animateOffsetTo(0f)
                            onDelete()
                        }
                    }
                    .testTag("swipe_delete_btn_${spot.id}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete Spot",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Background Actions on Right: Pin, Share & Edit (always mounted and animated in GPU graphicsLayer with 0 recompositions)
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    val p = (-currentOffsetXState.floatValue / maxLeftSwipePx).coerceIn(0f, 1f)
                    alpha = p
                    val s = 0.72f + 0.28f * p
                    scaleX = s
                    scaleY = s
                    translationX = (1f - p) * 18f
                }
            ) {
                val actionsEnabled = openSide == -1
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = actionsEnabled) {
                            if (currentOffsetXState.floatValue < -maxLeftSwipePx * 0.35f) {
                                animateOffsetTo(0f)
                                onTogglePin()
                            }
                        }
                        .testTag("history_pin_btn_${spot.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (isPinned) "Unpin entry" else "Pin entry to top",
                            tint = if (isPinned) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = actionsEnabled) {
                            if (currentOffsetXState.floatValue < -maxLeftSwipePx * 0.35f) {
                                animateOffsetTo(0f)
                                onShare()
                            }
                        }
                        .testTag("history_share_btn_${spot.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = actionsEnabled) {
                            if (currentOffsetXState.floatValue < -maxLeftSwipePx * 0.35f) {
                                animateOffsetTo(0f)
                                onEdit()
                            }
                        }
                        .testTag("swipe_edit_btn_${spot.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Spot Details",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Foreground History Card (Home-style capsule + paired segmented Waypoint & Maps buttons)
        HistorySpotCardContent(
            spot = spot,
            isPinned = isPinned,
            onTogglePin = onTogglePin,
            onNavigateMaps = onNavigateMaps,
            onNavigateCompass = onNavigateCompass,
            onShare = onShare,
            onClick = {
                if (kotlin.math.abs(currentOffsetXState.floatValue) > 8f) {
                    animateOffsetTo(0f)
                } else {
                    onEdit()
                }
            },
            modifier = Modifier
                .graphicsLayer {
                    translationX = currentOffsetXState.floatValue
                }
        )
    }
}

@Composable
fun HistorySpotCardContent(
    spot: ParkingSpot,
    isPinned: Boolean = false,
    onTogglePin: () -> Unit = {},
    onNavigateMaps: () -> Unit,
    onNavigateCompass: () -> Unit,
    onShare: () -> Unit,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val appLocale = remember(strings.languageSection) {
        if (strings.languageSection == "Γλώσσα") Locale("el", "GR") else Locale.US
    }
    val dateStr = remember(spot.timestamp, appLocale) {
        SimpleDateFormat("MMM d, h:mm a", appLocale).format(Date(spot.timestamp))
    }
    val displayTitle = remember(spot.address, spot.spotName, spot.latitude, spot.longitude) {
        if (spot.address.isNotBlank() && spot.address != "Fetching address..." && spot.address != "Address not found") {
            spot.address
        } else if (!com.example.ui.i18n.isDefaultSpotName(spot.spotName)) {
            spot.spotName
        } else {
            String.format(Locale.US, "GPS: %.4f, %.4f", spot.latitude, spot.longitude)
        }
    }

    val barHeight = 68.dp
    val spotCapsuleShape = RoundedCornerShape(26.dp)

    // Full-width Spot Capsule (Waypoint & Google Maps actions moved into the Edit menu)
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .clip(spotCapsuleShape)
            .testTag("history_spot_${spot.id}"),
        shape = spotCapsuleShape,
        color = if (spot.isActive) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isUnderground = spot.isUndergroundFallback
            val isGeo = spot.isGeofenceEntry
            val isBt = spot.isBluetoothEntry
            val isFarAway = spot.isCustomFarAwayEntry
            Surface(
                shape = CircleShape,
                color = if (isUnderground || isGeo || isBt || isFarAway || spot.isActive) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isUnderground) {
                        UndergroundParkingIcon(
                            source = spot.undergroundEntrySource,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else if (isFarAway) {
                        CustomFarAwayIcon(
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else if (isGeo) {
                        GeofenceIcon(
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else if (isBt) {
                        Icon(
                            imageVector = Icons.Default.Bluetooth,
                            contentDescription = "Bluetooth Saved Spot",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (strings.vehicleType.isMotorcycleOnly) Icons.Default.TwoWheeler else Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = if (spot.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPinned) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = dateStr,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!spot.photoUri.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(10.dp))
                com.example.ui.components.SpotPhotoThumbnailBadge(
                    encodedPhotoUri = spot.photoUri,
                    spotId = spot.id,
                    testTagPrefix = "history_spot_photo_thumb",
                    thumbnailSize = 42.dp,
                    cornerRadius = 12.dp,
                    contentDescription = "Parking spot photo"
                )
            }
        }
    }
}
