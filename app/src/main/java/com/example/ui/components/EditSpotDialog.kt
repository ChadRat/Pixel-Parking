package com.example.ui.components

import android.location.Location
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.ParkingSpot
import com.example.data.entity.isBluetoothEntry
import com.example.data.entity.isCustomFarAwayEntry
import com.example.data.entity.isGeofenceEntry
import com.example.data.entity.isUndergroundFallback
import com.example.data.entity.undergroundEntrySource
import com.example.ui.i18n.LocalAppStrings
import com.example.util.HapticHelper
import com.example.util.SpotPhotoStorage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

private data class FloorOption(val id: String, val label: String, val aliases: List<String>)

private enum class AttachedPhotoSource {
    NONE,
    GALLERY,
    CAMERA
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSpotDialog(
    initialSpot: ParkingSpot?,
    currentLocation: Location? = null,
    currentAddress: String = "",
    carBadgeStyle: CarBadgeStyle = CarBadgeStyle.MATERIAL,
    capyVariant: CapyVariant = CapyVariant.BABY,
    isTimerRunning: Boolean = false,
    timerRemainingSeconds: Long = 0L,
    isTimerOpen: Boolean = false,
    viewModel: com.example.ui.viewmodel.ParkingViewModel? = null,
    onOpenTimer: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        floor: String,
        note: String,
        customLat: Double?,
        customLng: Double?,
        customAddress: String?,
        photoUri: String?
    ) -> Unit,
    onRefreshGps: () -> Unit = {},
    isRefreshingGps: Boolean = false,
    onSearchAddress: (suspend (String) -> Pair<Double, Double>?)? = null,
    showHistoryNavigationActions: Boolean = false,
    onAutoSave: ((name: String, floor: String, note: String, photoUri: String?) -> Unit)? = null,
    onNavigateWaypoint: (() -> Unit)? = null,
    onNavigateMaps: (() -> Unit)? = null,
    onSaveAndNavigateWaypoint: ((name: String, floor: String, note: String, photoUri: String?) -> Unit)? = null,
    onSaveAndNavigateMaps: ((name: String, floor: String, note: String, photoUri: String?) -> Unit)? = null
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val nameFocusRequester = remember { FocusRequester() }
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    var isFieldFocused by remember { mutableStateOf(false) }
    var keyboardDismissedByBack by remember { mutableStateOf(false) }

    LaunchedEffect(isImeVisible) {
        if (!isImeVisible) {
            keyboardDismissedByBack = false
        }
    }

    // Blur the rest of the screen while edit menu is open, just like the Bluetooth car menu does
    DisposableEffect(Unit) {
        viewModel?.setEditSpotSheetOpen(true)
        onDispose {
            viewModel?.setEditSpotSheetOpen(false)
        }
    }

    // When the user is typing in a text box and presses Back, only close the keyboard, not the edit menu
    BackHandler(enabled = (isImeVisible || isFieldFocused) && !keyboardDismissedByBack) {
        keyboardDismissedByBack = true
        isFieldFocused = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    val initialName = remember(initialSpot?.spotName, strings) {
        val raw = initialSpot?.spotName
        if (com.example.ui.i18n.isDefaultSpotName(raw)) {
            strings.myParkedCar
        } else {
            raw ?: strings.myParkedCar
        }
    }

    val initialFloor = remember(initialSpot?.floorLevel, strings) {
        val raw = initialSpot?.floorLevel?.trim()
        if (raw.isNullOrBlank() || raw.equals("None", ignoreCase = true) || raw.equals("none", ignoreCase = true) || raw == "Κανένας" || raw == "Χωρίς όροφο") {
            strings.floorNone
        } else {
            when (raw) {
                "Ground Level", "Ισόγειο" -> strings.floorGroundLevel
                "Level 1", "1ος Όροφος", "Επίπεδο 1" -> strings.floorLevel1
                "Level 2", "2ος Όροφος", "Επίπεδο 2" -> strings.floorLevel2
                "Level 3", "3ος Όροφος", "Επίπεδο 3" -> strings.floorLevel3
                "Underground P1", "Υπόγειο -1", "Υπόγειο 1" -> strings.floorUndergroundP1
                "Underground P2", "Υπόγειο -2", "Υπόγειο 2" -> strings.floorUndergroundP2
                "Underground P3", "Υπόγειο -3", "Υπόγειο 3" -> strings.floorUndergroundP3
                "Roof Deck", "Ταράτσα" -> strings.floorRoofDeck
                else -> raw
            }
        }
    }

    var spotName by rememberSaveable(initialSpot?.id) { mutableStateOf(initialName) }
    var selectedFloor by rememberSaveable(initialSpot?.id) { mutableStateOf(initialFloor) }
    var note by rememberSaveable(initialSpot?.id) { mutableStateOf(initialSpot?.note ?: "") }
    var encodedPhotoUris by rememberSaveable(initialSpot?.id) {
        mutableStateOf(
            SpotPhotoStorage.encodePhotoUris(SpotPhotoStorage.parsePhotoUris(initialSpot?.photoUri)) ?: ""
        )
    }
    val selectedPhotoUris = remember(encodedPhotoUris) {
        SpotPhotoStorage.parsePhotoUris(encodedPhotoUris)
    }
    var photoSource by rememberSaveable(initialSpot?.id) {
        mutableStateOf(
            if (SpotPhotoStorage.parsePhotoUris(initialSpot?.photoUri).isNotEmpty()) AttachedPhotoSource.GALLERY else AttachedPhotoSource.NONE
        )
    }
    var lightboxInitialIndex by remember { mutableStateOf<Int?>(null) }
    var pendingCameraTempPath by rememberSaveable(initialSpot?.id) { mutableStateOf<String?>(null) }
    var sessionAddedPhotoUrisEncoded by rememberSaveable(initialSpot?.id) { mutableStateOf("") }
    var isImportingPhoto by remember { mutableStateOf(false) }
    val latestEncodedPhotoUris by rememberUpdatedState(encodedPhotoUris)
    val latestSessionAddedUris by rememberUpdatedState(sessionAddedPhotoUrisEncoded)
    val savedOrCommittedRef = remember(initialSpot?.id) { BooleanArray(1) }

    fun cleanupUncommittedSessionPhotos(committedEncoded: String?) {
        val addedInSession = SpotPhotoStorage.parsePhotoUris(latestSessionAddedUris)
        if (addedInSession.isEmpty()) return
        val committedSet = SpotPhotoStorage.parsePhotoUris(committedEncoded).toSet()
        val toDelete = addedInSession.filterNot { it in committedSet }
        if (toDelete.isNotEmpty()) {
            SpotPhotoStorage.deletePhotoFiles(context, toDelete)
        }
    }

    // Zero-permission Android Photo Picker supporting up to 3 images per entry
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = SpotPhotoStorage.MAX_PHOTOS_PER_SPOT)
    ) { pickedUris ->
        if (pickedUris.isNotEmpty()) {
            coroutineScope.launch {
                isImportingPhoto = true
                val imported = mutableListOf<String>()
                var committed = false
                try {
                    val startCount = SpotPhotoStorage.parsePhotoUris(latestEncodedPhotoUris).size
                    val remainingSlots = (SpotPhotoStorage.MAX_PHOTOS_PER_SPOT - startCount).coerceAtLeast(0)
                    if (remainingSlots <= 0) {
                        Toast.makeText(context, strings.maxPhotosReachedToast, Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val toImport = pickedUris.take(remainingSlots)
                    val compress = SpotPhotoStorage.isImageCompressionEnabled(context)
                    for (uri in toImport) {
                        val persisted = SpotPhotoStorage.persistPhotoFromUri(context, uri, compressTo70Percent = compress)
                        if (persisted != null) {
                            imported.add(persisted)
                        }
                    }
                    if (imported.isNotEmpty()) {
                        // Re-read the latest encodedPhotoUris so concurrent removals are never clobbered
                        val latestList = SpotPhotoStorage.parsePhotoUris(latestEncodedPhotoUris)
                        val allowedNew = imported.take((SpotPhotoStorage.MAX_PHOTOS_PER_SPOT - latestList.size).coerceAtLeast(0))
                        val droppedNew = imported.drop(allowedNew.size)
                        if (droppedNew.isNotEmpty()) {
                            SpotPhotoStorage.deletePhotoFiles(context, droppedNew)
                        }
                        if (allowedNew.isNotEmpty()) {
                            encodedPhotoUris = SpotPhotoStorage.encodePhotoUris(latestList + allowedNew) ?: ""
                            val tracked = (SpotPhotoStorage.parsePhotoUris(latestSessionAddedUris) + allowedNew).distinct()
                            sessionAddedPhotoUrisEncoded = tracked.joinToString("\n")
                            photoSource = AttachedPhotoSource.GALLERY
                            committed = true
                        }
                        if (pickedUris.size > remainingSlots) {
                            Toast.makeText(context, strings.maxPhotosReachedToast, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(
                            context,
                            if (strings.languageSection == "Γλώσσα") "Αδυναμία φόρτωσης εικόνας" else "Could not load selected image",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } finally {
                    if (!committed && imported.isNotEmpty()) {
                        SpotPhotoStorage.deletePhotoFiles(context, imported)
                    }
                    isImportingPhoto = false
                }
            }
        }
    }

    // System Camera Capture via FileProvider (no broad CAMERA permission needed)
    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val tempPath = pendingCameraTempPath
        pendingCameraTempPath = null
        val tempFile = tempPath?.let { File(it) }
        if (success && tempFile != null) {
            coroutineScope.launch {
                isImportingPhoto = true
                var persisted: String? = null
                var committed = false
                try {
                    val startList = SpotPhotoStorage.parsePhotoUris(latestEncodedPhotoUris)
                    if (startList.size >= SpotPhotoStorage.MAX_PHOTOS_PER_SPOT) {
                        runCatching { tempFile.delete() }
                        Toast.makeText(context, strings.maxPhotosReachedToast, Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val compress = SpotPhotoStorage.isImageCompressionEnabled(context)
                    persisted = SpotPhotoStorage.persistPhotoFromCameraFile(context, tempFile, compressTo70Percent = compress)
                    if (persisted != null) {
                        // Re-read the latest encodedPhotoUris so concurrent removals are never clobbered
                        val latestList = SpotPhotoStorage.parsePhotoUris(latestEncodedPhotoUris)
                        if (latestList.size < SpotPhotoStorage.MAX_PHOTOS_PER_SPOT) {
                            encodedPhotoUris = SpotPhotoStorage.encodePhotoUris(latestList + persisted!!) ?: ""
                            val tracked = (SpotPhotoStorage.parsePhotoUris(latestSessionAddedUris) + persisted!!).distinct()
                            sessionAddedPhotoUrisEncoded = tracked.joinToString("\n")
                            photoSource = AttachedPhotoSource.CAMERA
                            committed = true
                        } else {
                            SpotPhotoStorage.deletePhotoFiles(context, listOf(persisted!!))
                            Toast.makeText(context, strings.maxPhotosReachedToast, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(
                            context,
                            if (strings.languageSection == "Γλώσσα") "Αδυναμία αποθήκευσης φωτογραφίας" else "Could not save captured photo",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } finally {
                    if (!committed && persisted != null) {
                        SpotPhotoStorage.deletePhotoFiles(context, listOf(persisted!!))
                    }
                    isImportingPhoto = false
                }
            }
        } else if (tempFile != null) {
            runCatching { tempFile.delete() }
        }
    }

    var showTimerInstructions by rememberSaveable { mutableStateOf(false) }
    val timerArrowRotation by animateFloatAsState(
        targetValue = if (showTimerInstructions) 180f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "timer_instructions_arrow"
    )

    val commonFloors = remember(strings) {
        listOf(
            FloorOption("none", strings.floorNone, listOf("None", "none", "Κανένας", "Χωρίς όροφο", "")),
            FloorOption("ground", strings.floorGroundLevel, listOf("Ground Level", "Ισόγειο")),
            FloorOption("lvl1", strings.floorLevel1, listOf("Level 1", "1ος Όροφος", "Επίπεδο 1")),
            FloorOption("lvl2", strings.floorLevel2, listOf("Level 2", "2ος Όροφος", "Επίπεδο 2")),
            FloorOption("lvl3", strings.floorLevel3, listOf("Level 3", "3ος Όροφος", "Επίπεδο 3")),
            FloorOption("p1", strings.floorUndergroundP1, listOf("Underground P1", "Υπόγειο -1", "Υπόγειο 1")),
            FloorOption("p2", strings.floorUndergroundP2, listOf("Underground P2", "Υπόγειο -2", "Υπόγειο 2")),
            FloorOption("p3", strings.floorUndergroundP3, listOf("Underground P3", "Υπόγειο -3", "Υπόγειο 3")),
            FloorOption("roof", strings.floorRoofDeck, listOf("Roof Deck", "Ταράτσα"))
        )
    }

    val configuration = LocalConfiguration.current
    val screenHeight = configuration.screenHeightDp.dp
    val maxSheetHeight = (screenHeight - 56.dp).coerceAtMost(screenHeight * 0.90f)

    fun normalizeFloorToSave(floorLabel: String): String {
        return if (floorLabel == strings.floorNone || floorLabel.equals("none", ignoreCase = true) || floorLabel.isBlank()) {
            ""
        } else {
            floorLabel.trim()
        }
    }

    // Seamless auto-save when opened from History tab (since Update Details button is removed)
    val initialNormalizedFloor = remember(initialFloor, strings.floorNone) { normalizeFloorToSave(initialFloor) }
    val initialEncodedPhotos = remember(initialSpot?.photoUri) {
        SpotPhotoStorage.encodePhotoUris(SpotPhotoStorage.parsePhotoUris(initialSpot?.photoUri))
    }
    var lastSavedKey by remember(initialSpot?.id) {
        mutableStateOf(
            listOf(initialName, initialNormalizedFloor, initialSpot?.note ?: "", initialEncodedPhotos ?: "")
        )
    }
    val cancelledByUserRef = remember(initialSpot?.id) { BooleanArray(1) }

    fun flushHistoryAutoSave() {
        if (cancelledByUserRef[0] || !showHistoryNavigationActions || initialSpot == null || onAutoSave == null) return
        val floorToSave = normalizeFloorToSave(selectedFloor)
        val encodedPhotosToSave = SpotPhotoStorage.encodePhotoUris(SpotPhotoStorage.parsePhotoUris(encodedPhotoUris))
        val currentKey = listOf(spotName, floorToSave, note, encodedPhotosToSave ?: "")
        if (currentKey != lastSavedKey) {
            lastSavedKey = currentKey
            savedOrCommittedRef[0] = true
            cleanupUncommittedSessionPhotos(encodedPhotosToSave)
            onAutoSave(spotName, floorToSave, note, encodedPhotosToSave)
        } else {
            cleanupUncommittedSessionPhotos(initialEncodedPhotos)
        }
    }

    val latestFlushHistoryAutoSave by rememberUpdatedState { flushHistoryAutoSave() }

    // Persist edits on normal close/dispose, unless the user explicitly pressed the Cancel (X) button
    DisposableEffect(showHistoryNavigationActions, initialSpot?.id) {
        onDispose {
            if (!cancelledByUserRef[0]) {
                latestFlushHistoryAutoSave()
            } else {
                cleanupUncommittedSessionPhotos(initialEncodedPhotos)
            }
        }
    }

    if (!isTimerOpen) {
        ModalBottomSheet(
            onDismissRequest = {
                if (!cancelledByUserRef[0] && showHistoryNavigationActions) {
                    flushHistoryAutoSave()
                } else if (!savedOrCommittedRef[0]) {
                    cleanupUncommittedSessionPhotos(initialEncodedPhotos)
                }
                onDismiss()
            },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrimColor = Color.Black.copy(alpha = 0.65f),
            dragHandle = {
                BottomSheetDefaults.DragHandle(
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 12.dp)
                .testTag("edit_spot_bottom_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                // Hero Section: Utility Drawer Icon with surrounding shapes
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 0.dp, bottom = 0.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val heroHeight = if (selectedPhotoUris.isNotEmpty()) 152.dp else 180.dp
                    val heroWidth = if (selectedPhotoUris.isNotEmpty()) 211.dp else 250.dp
                    UtilityDrawerHeroBadge(
                        modifier = Modifier.size(width = heroWidth, height = heroHeight)
                    )
                }

                // Header Title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (initialSpot != null) strings.editSpotDetailsTitle else strings.saveParkingSpotTitle,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }

                // Dedicated Parking Timer Option with interactive Pill on the right side & clear instructions
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_spot_timer_btn")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showTimerInstructions = !showTimerInstructions }
                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                            ) {
                                val isTimerStopped = viewModel?.timerIsStopped?.collectAsStateWithLifecycle()?.value ?: false
                                val iconBgColor = when {
                                    isTimerStopped -> Color(0xFFD93025)
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                }
                                val iconTint = when {
                                    isTimerStopped -> Color.White
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(
                                            color = iconBgColor,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = strings.parkingTimerTitle,
                                        tint = iconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = strings.parkingTimerTitle,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (showTimerInstructions) "Hide instructions" else "Show instructions",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer { rotationZ = timerArrowRotation }
                                )
                            }

                            // Interactive Timer Pill on the right side
                            ParkingTimerButton(
                                isRunning = isTimerRunning,
                                remainingSeconds = timerRemainingSeconds,
                                viewModel = viewModel,
                                isFullWidth = false
                            )
                        }

                        // Instructions of how to interact with the pill and set the timer
                        AnimatedVisibility(
                            visible = showTimerInstructions,
                            enter = expandVertically(animationSpec = tween(durationMillis = 280)) + fadeIn(animationSpec = tween(durationMillis = 240)),
                            exit = shrinkVertically(animationSpec = tween(durationMillis = 280)) + fadeOut(animationSpec = tween(durationMillis = 200))
                        ) {
                            val instructions = if (strings.languageSection == "Γλώσσα") {
                                "• 1ο πάτημα: Ρύθμιση ωρών (σύρετε πάνω/κάτω)\n• 2ο πάτημα: Ρύθμιση λεπτών (σύρετε πάνω/κάτω)\n• 3ο πάτημα: Έναρξη χρονομέτρου\n• Παρατεταμένο πάτημα (450ms): Διακοπή χρονομέτρου"
                            } else {
                                "• Tap 1: Set hours (swipe up/down)\n• Tap 2: Set minutes (swipe up/down)\n• Tap 3: Start timer\n• Press & hold (450ms): Stop timer"
                            }
                            Text(
                                text = instructions,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                    }
                }

                // Location Coordinates Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (initialSpot != null) strings.savedParkingCoordinatesHeader else strings.parkingCoordinatesHeader,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val displayAddress = when {
                                initialSpot != null -> initialSpot.address.ifBlank { strings.recordedParkingSpot }
                                currentAddress.isNotBlank() -> currentAddress
                                currentLocation != null -> String.format(Locale.US, "Lat: %.5f, Lng: %.5f", currentLocation.latitude, currentLocation.longitude)
                                else -> strings.currentVehicleLocation
                            }
                            Text(
                                text = displayAddress,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val coordsText = when {
                                initialSpot != null -> String.format(Locale.US, "GPS: %.5f, %.5f", initialSpot.latitude, initialSpot.longitude)
                                currentLocation != null -> String.format(
                                    Locale.US,
                                    "GPS: %.5f, %.5f (±%dm)",
                                    currentLocation.latitude,
                                    currentLocation.longitude,
                                    currentLocation.accuracy.toInt()
                                )
                                else -> null
                            }
                            if (coordsText != null) {
                                Text(
                                    text = coordsText,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (initialSpot == null) {
                            IconButton(
                                onClick = onRefreshGps,
                                modifier = Modifier.size(34.dp)
                            ) {
                                if (isRefreshingGps) {
                                    SquigglyLoadingInline(
                                        modifier = Modifier.size(24.dp, 16.dp),
                                        width = 24.dp,
                                        height = 16.dp,
                                        waveLength = 16f,
                                        amplitude = 4f,
                                        strokeWidth = 2.5f
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh GPS",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Scaled-up Segmented 3-Item Bar (matching the floor buttons style):
                // [ Compact "Vehicle Name" input (left cap) ] [ Upload Image (center) ] [ Camera (right cap) ]
                val barHeight = 58.dp
                val leftSegmentShape = RoundedCornerShape(
                    topStart = 29.dp,
                    bottomStart = 29.dp,
                    topEnd = 8.dp,
                    bottomEnd = 8.dp
                )
                val centerSegmentShape = RoundedCornerShape(8.dp)
                val rightSegmentShape = RoundedCornerShape(
                    topStart = 8.dp,
                    bottomStart = 8.dp,
                    topEnd = 29.dp,
                    bottomEnd = 29.dp
                )

                val hasPhoto = selectedPhotoUris.isNotEmpty()
                val canAddMorePhotos = selectedPhotoUris.size < SpotPhotoStorage.MAX_PHOTOS_PER_SPOT
                val isGalleryActive = hasPhoto && photoSource == AttachedPhotoSource.GALLERY
                val isCameraActive = hasPhoto && photoSource == AttachedPhotoSource.CAMERA

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Segment: Compact Spot Name Input Field
                    Surface(
                        shape = leftSegmentShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (isFieldFocused) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(barHeight)
                            .clip(leftSegmentShape)
                            .clickable { nameFocusRequester.requestFocus() }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 15.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isUnderground = initialSpot?.isUndergroundFallback == true
                            val isFarAway = initialSpot?.isCustomFarAwayEntry == true
                            val isGeo = initialSpot?.isGeofenceEntry == true
                            val isBt = initialSpot?.isBluetoothEntry == true
                            if (isUnderground) {
                                UndergroundParkingIcon(
                                    source = initialSpot?.undergroundEntrySource ?: UndergroundEntrySource.MANUAL,
                                    modifier = Modifier.size(22.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            } else if (isFarAway) {
                                CustomFarAwayIcon(
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            } else if (isGeo) {
                                GeofenceIcon(
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            } else if (isBt) {
                                Icon(
                                    imageVector = Icons.Default.Bluetooth,
                                    contentDescription = "Bluetooth Saved Spot",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = strings.spotName,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isFieldFocused) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                BasicTextField(
                                    value = spotName,
                                    onValueChange = { spotName = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(nameFocusRequester)
                                        .onFocusChanged { isFieldFocused = it.isFocused }
                                        .testTag("spot_name_input")
                                )
                            }
                        }
                    }

                    // Center Segment: Upload Image Icon Button (up to 3 images per entry)
                    Surface(
                        onClick = {
                            HapticHelper.performFloorButtonClick(context)
                            if (!canAddMorePhotos) {
                                Toast.makeText(context, strings.maxPhotosReachedToast, Toast.LENGTH_SHORT).show()
                            } else {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        shape = centerSegmentShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(width = 64.dp, height = barHeight)
                            .alpha(if (canAddMorePhotos) 1f else 0.55f)
                            .testTag("edit_spot_upload_photo_btn")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = strings.addPhoto,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    // Far Right Segment: Camera Icon Button (up to 3 images per entry)
                    Surface(
                        onClick = {
                            if (isImportingPhoto) return@Surface
                            HapticHelper.performFloorButtonClick(context)
                            if (!canAddMorePhotos) {
                                Toast.makeText(context, strings.maxPhotosReachedToast, Toast.LENGTH_SHORT).show()
                            } else {
                                try {
                                    val (tempFile, contentUri) = SpotPhotoStorage.createCameraCaptureTarget(context)
                                    pendingCameraTempPath = tempFile.absolutePath
                                    cameraCaptureLauncher.launch(contentUri)
                                } catch (_: Throwable) {
                                    pendingCameraTempPath = null
                                    Toast.makeText(
                                        context,
                                        if (strings.languageSection == "Γλώσσα") "Η κάμερα δεν είναι διαθέσιμη" else "Camera unavailable on this device",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        shape = rightSegmentShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(width = 64.dp, height = barHeight)
                            .alpha(if (canAddMorePhotos) 1f else 0.55f)
                            .testTag("edit_spot_camera_photo_btn")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = if (strings.languageSection == "Γλώσσα") "Λήψη φωτογραφίας" else "Take photo",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                // Attached Photos Preview Row (1 to 3 photos, smoothly revealed when photos are attached)
                AnimatedVisibility(
                    visible = hasPhoto,
                    enter = expandVertically(animationSpec = tween(260)) + fadeIn(animationSpec = tween(220)),
                    exit = shrinkVertically(animationSpec = tween(240)) + fadeOut(animationSpec = tween(180))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectedPhotoUris.forEachIndexed { index, uri ->
                                val previewBitmap = rememberSpotImageBitmap(photoUri = uri, maxDimensionPx = 720)
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(if (selectedPhotoUris.size == 1) 126.dp else 110.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { lightboxInitialIndex = index }
                                        .testTag(if (index == 0) "edit_spot_photo_preview" else "edit_spot_photo_preview_$index")
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        if (previewBitmap != null) {
                                            Image(
                                                bitmap = previewBitmap,
                                                contentDescription = if (strings.languageSection == "Γλώσσα") "Φωτογραφία θέσης στάθμευσης" else "Attached parking spot photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PhotoCamera,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }

                                        // Remove individual photo pill button at top-end (48dp accessible touch target)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    HapticHelper.performFloorButtonClick(context)
                                                    val updated = selectedPhotoUris.filterIndexed { i, _ -> i != index }
                                                    encodedPhotoUris = SpotPhotoStorage.encodePhotoUris(updated) ?: ""
                                                    if (updated.isEmpty()) {
                                                        photoSource = AttachedPhotoSource.NONE
                                                    }
                                                }
                                                .testTag(if (index == 0) "edit_spot_remove_photo_btn" else "edit_spot_remove_photo_btn_$index"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color.Black.copy(alpha = 0.58f),
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = if (strings.languageSection == "Γλώσσα") "Αφαίρεση φωτογραφίας" else "Remove photo",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                        }
                    }
                }

                // Floor / Level Selector
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.floorOrParkingLevelLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Active selected floor pill badge
                        val currentDisplay = remember(selectedFloor, strings) {
                            commonFloors.firstOrNull { it.label == selectedFloor || it.aliases.any { a -> a.equals(selectedFloor, ignoreCase = true) } }?.label
                                ?: selectedFloor.ifBlank { strings.floorNone }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = currentDisplay,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Segmented Line of Floor Level Icon Buttons with 120fps precomputed keyline
                    // carousel (3 large + 1 medium + 1 small edge-to-edge) and direct gesture
                    // capture that blocks vertical scrolling / bottom-sheet dismiss during swipes.
                    val buttonHeightDp = 58.dp
                    val buttonHeightPx = with(density) { buttonHeightDp.toPx() }.roundToInt()
                    val gapPx = with(density) { 6.dp.toPx() }
                    var scrollOffsetPx by remember { mutableFloatStateOf(0f) }
                    var pressedFloorIndex by remember { mutableIntStateOf(-1) }
                    val flingJobRef = remember { arrayOfNulls<Job>(1) }
                    val hitState = remember(commonFloors.size) { FloorCarouselHitState(commonFloors.size) }
                    val latestFloors by rememberUpdatedState(commonFloors)
                    val verticalBlockNestedScroll = remember {
                        object : NestedScrollConnection {
                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource
                            ): Offset = Offset(0f, available.y)

                            override suspend fun onPostFling(
                                consumed: Velocity,
                                available: Velocity
                            ): Velocity = Velocity(0f, available.y)
                        }
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(buttonHeightDp)
                            .clipToBounds()
                            .nestedScroll(verticalBlockNestedScroll)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    flingJobRef[0]?.cancel()
                                    flingJobRef[0] = null

                                    val velocityTracker = VelocityTracker()
                                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                                    val slop = viewConfiguration.touchSlop
                                    var prevPos = down.position
                                    var totalDx = 0f
                                    var totalDy = 0f
                                    var isDragging = false

                                    pressedFloorIndex = hitState.findIndexAt(down.position.x)

                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                            ?: break

                                        if (!change.pressed) {
                                            pressedFloorIndex = -1
                                            change.consume()
                                            if (!isDragging) {
                                                val tapIdx = hitState.findIndexAt(change.position.x)
                                                val floors = latestFloors
                                                if (tapIdx in floors.indices) {
                                                    selectedFloor = floors[tapIdx].label
                                                    HapticHelper.performFloorButtonClick(context)
                                                }
                                            } else {
                                                val vx = velocityTracker.calculateVelocity().x
                                                val maxS = hitState.maxScrollPx
                                                if (abs(vx) > 50f && maxS > 0.5f) {
                                                    val startVal = scrollOffsetPx.coerceIn(0f, maxS)
                                                    flingJobRef[0] = coroutineScope.launch {
                                                        AnimationState(
                                                            initialValue = startVal,
                                                            initialVelocity = -vx
                                                        ).animateDecay(
                                                            animationSpec = exponentialDecay(frictionMultiplier = 1.6f)
                                                        ) {
                                                            val clamped = value.coerceIn(0f, maxS)
                                                            scrollOffsetPx = clamped
                                                            if (value <= 0f || value >= maxS) {
                                                                cancelAnimation()
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            break
                                        }

                                        val pos = change.position
                                        val dx = pos.x - prevPos.x
                                        val dy = pos.y - prevPos.y
                                        prevPos = pos
                                        totalDx += dx
                                        totalDy += dy

                                        // Consume ALL move events from the first pixel so neither
                                        // Column.verticalScroll nor ModalBottomSheet drag-to-dismiss
                                        // can intercept gestures starting on the floor buttons.
                                        change.consume()

                                        if (!isDragging && hypot(totalDx, totalDy) > slop * 0.35f) {
                                            isDragging = true
                                            pressedFloorIndex = -1
                                        }

                                        if (isDragging) {
                                            velocityTracker.addPosition(change.uptimeMillis, pos)
                                            val maxS = hitState.maxScrollPx
                                            if (maxS > 0.5f) {
                                                scrollOffsetPx = (scrollOffsetPx - dx).coerceIn(0f, maxS)
                                            }
                                        }
                                    }
                                    pressedFloorIndex = -1
                                }
                            }
                    ) {
                        val viewportWidthPx = constraints.maxWidth.toFloat()
                        val keylines = remember(commonFloors.size, viewportWidthPx, gapPx) {
                            buildFloorKeylines(
                                count = commonFloors.size,
                                viewportW = viewportWidthPx,
                                gapPx = gapPx
                            )
                        }
                        hitState.maxScrollPx = keylines.maxScrollPx

                        Layout(
                            modifier = Modifier.fillMaxSize(),
                            content = {
                                commonFloors.forEachIndexed { index, option ->
                                    val isSelected = selectedFloor == option.label || option.aliases.any { it.equals(selectedFloor, ignoreCase = true) }
                                    val buttonShape = when {
                                        index == 0 -> RoundedCornerShape(
                                            topStart = 26.dp,
                                            bottomStart = 26.dp,
                                            topEnd = 8.dp,
                                            bottomEnd = 8.dp
                                        )
                                        index == commonFloors.lastIndex -> RoundedCornerShape(
                                            topStart = 8.dp,
                                            bottomStart = 8.dp,
                                            topEnd = 26.dp,
                                            bottomEnd = 26.dp
                                        )
                                        else -> RoundedCornerShape(8.dp)
                                    }

                                    FloorOptionButton(
                                        option = option,
                                        isSelected = isSelected,
                                        isPressed = pressedFloorIndex == index,
                                        buttonShape = buttonShape,
                                        baseWidthPx = keylines.largeWidthPx,
                                        onAccessibilityClick = {
                                            selectedFloor = option.label
                                            HapticHelper.performFloorButtonClick(context)
                                        }
                                    )
                                }
                            }
                        ) { measurables, layoutConstraints ->
                            val count = measurables.size
                            val widthInt = layoutConstraints.maxWidth
                            if (count == 0) {
                                return@Layout layout(widthInt, buttonHeightPx) {}
                            }

                            val clampedScroll = scrollOffsetPx.coerceIn(0f, keylines.maxScrollPx)
                            val stopPos = if (keylines.stepPx > 0.5f) {
                                (clampedScroll / keylines.stepPx).coerceIn(0f, (keylines.stopCount - 1).toFloat())
                            } else {
                                0f
                            }
                            val k0 = floor(stopPos).toInt().coerceIn(0, keylines.stopCount - 1)
                            val k1 = (k0 + 1).coerceAtMost(keylines.stopCount - 1)
                            val frac = stopPos - k0

                            val lefts0 = keylines.stopLefts[k0]
                            val rights0 = keylines.stopRights[k0]
                            val lefts1 = keylines.stopLefts[k1]
                            val rights1 = keylines.stopRights[k1]

                            val leftInts = IntArray(count)
                            val placeables = measurables.mapIndexed { i, measurable ->
                                val l = lefts0[i] + (lefts1[i] - lefts0[i]) * frac
                                val r = rights0[i] + (rights1[i] - rights0[i]) * frac
                                hitState.itemLefts[i] = l
                                hitState.itemRights[i] = r
                                val lInt = l.roundToInt()
                                val rInt = r.roundToInt()
                                leftInts[i] = lInt
                                val measuredW = (rInt - lInt).coerceAtLeast(1)
                                measurable.measure(Constraints.fixed(width = measuredW, height = buttonHeightPx))
                            }

                            layout(width = widthInt, height = buttonHeightPx) {
                                placeables.forEachIndexed { i, placeable ->
                                    placeable.placeRelative(x = leftInts[i], y = 0)
                                }
                            }
                        }
                    }
                }
                } // End of scrollable upper content Column

                // Pinned Bottom Action Row (always visible, never cropped out by scrolling):
                // - From History tab: [ X (Cancel) ] + [ Waypoint Icon | Google Maps Icon ] (no Update Details button, unified neutral style)
                // - From Home / Radar tab: [ Cancel ] + [ Save Spot / Update Details ]
                if (showHistoryNavigationActions && initialSpot != null && onNavigateWaypoint != null && onNavigateMaps != null) {
                    val actionBarHeight = 58.dp
                    val navButtonContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    val navButtonIconTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    val navLeftShape = RoundedCornerShape(
                        topStart = 29.dp,
                        bottomStart = 29.dp,
                        topEnd = 8.dp,
                        bottomEnd = 8.dp
                    )
                    val navRightShape = RoundedCornerShape(
                        topStart = 8.dp,
                        bottomStart = 8.dp,
                        topEnd = 29.dp,
                        bottomEnd = 29.dp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Cancel Icon Button (filled with color, X only; discards edits without saving)
                        Surface(
                            onClick = {
                                HapticHelper.performFloorButtonClick(context)
                                cancelledByUserRef[0] = true
                                cleanupUncommittedSessionPhotos(initialEncodedPhotos)
                                onDismiss()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(actionBarHeight)
                                .testTag("cancel_spot_btn")
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = strings.cancel,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        // Paired Segmented Icon Buttons: Waypoint & Google Maps (neutral surface color, inner edges less rounded)
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    if (isImportingPhoto) return@Surface
                                    HapticHelper.performFloorButtonClick(context)
                                    val floorToSave = normalizeFloorToSave(selectedFloor)
                                    val encodedPhotosToSave = SpotPhotoStorage.encodePhotoUris(SpotPhotoStorage.parsePhotoUris(encodedPhotoUris))
                                    if (onSaveAndNavigateWaypoint != null) {
                                        lastSavedKey = listOf(spotName, floorToSave, note, encodedPhotosToSave ?: "")
                                        savedOrCommittedRef[0] = true
                                        cleanupUncommittedSessionPhotos(encodedPhotosToSave)
                                        onSaveAndNavigateWaypoint(spotName, floorToSave, note, encodedPhotosToSave)
                                    } else {
                                        flushHistoryAutoSave()
                                        onNavigateWaypoint()
                                    }
                                },
                                shape = navLeftShape,
                                color = navButtonContainerColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(actionBarHeight)
                                    .alpha(if (isImportingPhoto) 0.55f else 1f)
                                    .testTag("edit_spot_history_waypoint_btn")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    DetailedWaypointIcon(
                                        tint = navButtonIconTint,
                                        contentDescription = strings.waypointRadar,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    if (isImportingPhoto) return@Surface
                                    HapticHelper.performFloorButtonClick(context)
                                    val floorToSave = normalizeFloorToSave(selectedFloor)
                                    val encodedPhotosToSave = SpotPhotoStorage.encodePhotoUris(SpotPhotoStorage.parsePhotoUris(encodedPhotoUris))
                                    if (onSaveAndNavigateMaps != null) {
                                        lastSavedKey = listOf(spotName, floorToSave, note, encodedPhotosToSave ?: "")
                                        savedOrCommittedRef[0] = true
                                        cleanupUncommittedSessionPhotos(encodedPhotosToSave)
                                        onSaveAndNavigateMaps(spotName, floorToSave, note, encodedPhotosToSave)
                                    } else {
                                        flushHistoryAutoSave()
                                        onNavigateMaps()
                                    }
                                },
                                shape = navRightShape,
                                color = navButtonContainerColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(actionBarHeight)
                                    .alpha(if (isImportingPhoto) 0.55f else 1f)
                                    .testTag("edit_spot_history_maps_btn")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    DetailedMapsPinIcon(
                                        tint = navButtonIconTint,
                                        contentDescription = strings.googleMaps,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                cancelledByUserRef[0] = true
                                cleanupUncommittedSessionPhotos(initialEncodedPhotos)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("cancel_spot_btn")
                        ) {
                            Text(strings.cancel, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            enabled = !isImportingPhoto,
                            onClick = {
                                val floorToSave = normalizeFloorToSave(selectedFloor)
                                val encodedPhotosToSave = SpotPhotoStorage.encodePhotoUris(selectedPhotoUris)
                                savedOrCommittedRef[0] = true
                                cleanupUncommittedSessionPhotos(encodedPhotosToSave)
                                // Pass null custom coords/address for manual saves so saveCurrentLocationAsParking()
                                // performs fresh pinpoint GPS validation, underground detection, and fresh reverse geocoding.
                                onSave(spotName, floorToSave, note, null, null, null, encodedPhotosToSave)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("save_spot_confirm_btn")
                        ) {
                            Icon(
                                imageVector = if (initialSpot != null) Icons.Default.CheckCircle else Icons.Default.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (initialSpot != null) strings.updateDetailsButton else strings.saveSpotButton,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }

    val activeLightboxIndex = lightboxInitialIndex
    if (activeLightboxIndex != null && selectedPhotoUris.isNotEmpty()) {
        SpotPhotoLightboxDialog(
            photoUris = selectedPhotoUris,
            initialIndex = activeLightboxIndex,
            onDismiss = { lightboxInitialIndex = null }
        )
    }
}

private class FloorCarouselHitState(count: Int) {
    var maxScrollPx: Float = 0f
    val itemLefts: FloatArray = FloatArray(count)
    val itemRights: FloatArray = FloatArray(count)

    fun findIndexAt(x: Float): Int {
        for (i in itemLefts.indices) {
            if (x >= itemLefts[i] && x <= itemRights[i]) return i
        }
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        for (i in itemLefts.indices) {
            if (itemRights[i] <= 0f) continue
            val center = (itemLefts[i] + itemRights[i]) * 0.5f
            val dist = abs(x - center)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
            }
        }
        return bestIdx
    }
}

private class FloorKeylines(
    val stopCount: Int,
    val stopLefts: Array<FloatArray>,
    val stopRights: Array<FloatArray>,
    val stepPx: Float,
    val maxScrollPx: Float,
    val largeWidthPx: Float
)

/**
 * Precomputes exact edge-to-edge Material 3 multi-browse carousel stops:
 *  - Start stop:  [L, L, L, M, S] filling 100% of viewport width
 *  - Middle stops:[S, M, L, L, M, S] filling 100% of viewport width
 *  - End stop:    [S, M, L, L, L] filling 100% of viewport width
 * Because every stop packs all items with identical [gapPx], linear interpolation
 * between adjacent stops guarantees constant gap spacing and 0-loop O(N) 120fps layout.
 */
private fun buildFloorKeylines(
    count: Int,
    viewportW: Float,
    gapPx: Float
): FloorKeylines {
    if (count <= 0 || viewportW <= 1f) {
        return FloorKeylines(1, arrayOf(FloatArray(count)), arrayOf(FloatArray(count)), 1f, 0f, 1f)
    }

    if (count <= 5) {
        val w = ((viewportW - (count - 1) * gapPx) / count).coerceAtLeast(1f)
        val lefts = FloatArray(count)
        val rights = FloatArray(count)
        var x = 0f
        for (i in 0 until count) {
            lefts[i] = x
            rights[i] = x + w
            x += w + gapPx
        }
        return FloorKeylines(1, arrayOf(lefts), arrayOf(rights), w + gapPx, 0f, w)
    }

    // Start / End stops: 3 Large (1.00) + 1 Medium (0.68) + 1 Small (0.54) + 4 gaps = viewportW
    val avail5 = (viewportW - 4f * gapPx).coerceAtLeast(1f)
    val l5 = avail5 * (1.00f / 4.22f)
    val m5 = avail5 * (0.68f / 4.22f)
    val s5 = avail5 * (0.54f / 4.22f)

    // Middle stops: 2 Small (0.48) + 2 Medium (0.67) + 2 Large (1.00) + 5 gaps = viewportW
    val avail6 = (viewportW - 5f * gapPx).coerceAtLeast(1f)
    val l6 = avail6 * (1.00f / 4.30f)
    val m6 = avail6 * (0.67f / 4.30f)
    val s6 = avail6 * (0.48f / 4.30f)

    val stopCount = count - 3 // 9 items -> 6 stops (k = 0..5)
    val stopLefts = Array(stopCount) { FloatArray(count) }
    val stopRights = Array(stopCount) { FloatArray(count) }

    for (k in 0 until stopCount) {
        val widths = FloatArray(count) { s6 }
        val anchorIdx: Int
        when (k) {
            0 -> {
                anchorIdx = 0
                widths[0] = l5
                widths[1] = l5
                widths[2] = l5
                widths[3] = m5
                widths[4] = s5
            }
            stopCount - 1 -> {
                anchorIdx = count - 5
                widths[anchorIdx] = s5
                widths[anchorIdx + 1] = m5
                widths[anchorIdx + 2] = l5
                widths[anchorIdx + 3] = l5
                widths[anchorIdx + 4] = l5
            }
            else -> {
                anchorIdx = k - 1
                widths[anchorIdx] = s6
                widths[anchorIdx + 1] = m6
                widths[anchorIdx + 2] = l6
                widths[anchorIdx + 3] = l6
                widths[anchorIdx + 4] = m6
                widths[anchorIdx + 5] = s6
            }
        }

        val lefts = stopLefts[k]
        val rights = stopRights[k]
        // Pack from anchorIdx rightward starting at x = 0
        var cursorRight = 0f
        for (i in anchorIdx until count) {
            lefts[i] = cursorRight
            rights[i] = cursorRight + widths[i]
            cursorRight += widths[i] + gapPx
        }
        // Pack from anchorIdx - 1 leftward ending at -gapPx
        var cursorLeft = -gapPx
        for (i in anchorIdx - 1 downTo 0) {
            rights[i] = cursorLeft
            lefts[i] = cursorLeft - widths[i]
            cursorLeft -= widths[i] + gapPx
        }
    }

    val stepPx = l6 + gapPx
    val maxScrollPx = (stopCount - 1) * stepPx
    return FloorKeylines(
        stopCount = stopCount,
        stopLefts = stopLefts,
        stopRights = stopRights,
        stepPx = stepPx,
        maxScrollPx = maxScrollPx,
        largeWidthPx = l5
    )
}

@Composable
private fun FloorOptionButton(
    option: FloorOption,
    isSelected: Boolean,
    isPressed: Boolean,
    buttonShape: Shape,
    baseWidthPx: Float,
    onAccessibilityClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(durationMillis = 160),
        label = "floor_btn_bg"
    )

    val iconColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "floor_btn_icon"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "floor_btn_press"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(buttonShape)
            .background(bgColor)
            .semantics {
                role = Role.Button
                selected = isSelected
                onClick(label = option.label) {
                    onAccessibilityClick()
                    true
                }
            }
            .testTag("floor_chip_${option.id}"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val widthRatio = if (baseWidthPx > 1f) {
                        (size.width / baseWidthPx).coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                    // Keep icon full crisp size on Large & Medium buttons, and scale
                    // subtly only on the narrowest Small edge button.
                    val iconScale = (widthRatio / 0.56f).coerceIn(0.78f, 1f)
                    scaleX = iconScale
                    scaleY = iconScale
                },
            contentAlignment = Alignment.Center
        ) {
            FloorLevelIcon(
                floorId = option.id,
                tint = iconColor,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

/**
 * Waypoint arrow icon matching the navigation bar's rounded upward-pointing Waypoint icon.
 */
@Composable
private fun DetailedWaypointIcon(
    tint: Color,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .semantics { this.contentDescription = contentDescription }
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        val tip = Offset(cx, cy - h * 0.38f)
        val rightWing = Offset(cx + w * 0.32f, cy + h * 0.36f)
        val notch = Offset(cx, cy + h * 0.16f)
        val leftWing = Offset(cx - w * 0.32f, cy + h * 0.36f)

        val outerCornerRadiusPx = w * 0.21f
        val notchCornerRadiusPx = w * 0.115f

        val points = listOf(tip, rightWing, notch, leftWing)
        val n = points.size
        val path = Path()

        for (i in 0 until n) {
            val prev = points[(i - 1 + n) % n]
            val curr = points[i]
            val next = points[(i + 1) % n]

            val vPrev = prev - curr
            val vNext = next - curr
            val lenPrev = hypot(vPrev.x, vPrev.y)
            val lenNext = hypot(vNext.x, vNext.y)

            val targetRadius = if (i == 2) notchCornerRadiusPx else outerCornerRadiusPx
            val r = targetRadius.coerceAtMost((lenPrev * 0.42f).coerceAtMost(lenNext * 0.42f))

            val startPt = curr + Offset(vPrev.x / lenPrev * r, vPrev.y / lenPrev * r)
            val endPt = curr + Offset(vNext.x / lenNext * r, vNext.y / lenNext * r)

            if (i == 0) {
                path.moveTo(startPt.x, startPt.y)
            } else {
                path.lineTo(startPt.x, startPt.y)
            }
            path.quadraticTo(curr.x, curr.y, endPt.x, endPt.y)
        }
        path.close()

        drawPath(path = path, color = tint, style = Fill)
    }
}

/**
 * Detailed solid-filled folded map + location pin icon with crisp negative-space fold creases
 * and pin halo, matching the Material Filled + cutout artistic style of PhotoCamera & AddPhotoAlternate.
 */
@Composable
private fun DetailedMapsPinIcon(
    tint: Color,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .semantics { this.contentDescription = contentDescription }
    ) {
        val w = size.width
        val h = size.height

        // 1. Solid 3-panel folded map base with gentle pleated top & bottom edges
        val mapPath = Path().apply {
            moveTo(w * 0.10f, h * 0.30f)
            lineTo(w * 0.36f, h * 0.22f)
            lineTo(w * 0.64f, h * 0.31f)
            lineTo(w * 0.88f, h * 0.24f)
            quadraticTo(w * 0.92f, h * 0.23f, w * 0.92f, h * 0.28f)
            lineTo(w * 0.92f, h * 0.80f)
            quadraticTo(w * 0.92f, h * 0.84f, w * 0.88f, h * 0.85f)
            lineTo(w * 0.64f, h * 0.92f)
            lineTo(w * 0.36f, h * 0.83f)
            lineTo(w * 0.12f, h * 0.90f)
            quadraticTo(w * 0.08f, h * 0.91f, w * 0.08f, h * 0.86f)
            lineTo(w * 0.08f, h * 0.34f)
            quadraticTo(w * 0.08f, h * 0.31f, w * 0.10f, h * 0.30f)
            close()
        }
        drawPath(path = mapPath, color = tint)

        // 2. Crisp negative-space fold crease lines separating the 3 panels
        val creaseWidth = w * 0.055f
        drawLine(
            color = Color.Transparent,
            start = Offset(w * 0.36f, h * 0.22f),
            end = Offset(w * 0.36f, h * 0.83f),
            strokeWidth = creaseWidth,
            blendMode = BlendMode.Clear
        )
        drawLine(
            color = Color.Transparent,
            start = Offset(w * 0.64f, h * 0.31f),
            end = Offset(w * 0.64f, h * 0.92f),
            strokeWidth = creaseWidth,
            blendMode = BlendMode.Clear
        )

        // 3. Subtle carved road/route curve across left & middle map panels
        val roadPath = Path().apply {
            moveTo(w * 0.16f, h * 0.74f)
            quadraticTo(w * 0.27f, h * 0.64f, w * 0.36f, h * 0.62f)
            quadraticTo(w * 0.49f, h * 0.60f, w * 0.56f, h * 0.72f)
        }
        drawPath(
            path = roadPath,
            color = Color.Transparent,
            style = Stroke(width = w * 0.052f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            blendMode = BlendMode.Clear
        )

        // 4. Prominent top-right location pin with negative-space halo cutout (just like AddPhotoAlternate's '+' badge)
        val pinCx = w * 0.68f
        val pinHeadCy = h * 0.31f
        val pinHeadR = w * 0.20f
        val pinTipY = h * 0.65f

        val pinHaloPath = Path().apply {
            val hr = pinHeadR + w * 0.06f
            moveTo(pinCx, pinTipY + h * 0.06f)
            cubicTo(
                pinCx - hr * 1.05f, pinHeadCy + hr * 0.82f,
                pinCx - hr, pinHeadCy - hr * 0.10f,
                pinCx - hr, pinHeadCy
            )
            cubicTo(
                pinCx - hr, pinHeadCy - hr * 1.05f,
                pinCx + hr, pinHeadCy - hr * 1.05f,
                pinCx + hr, pinHeadCy
            )
            cubicTo(
                pinCx + hr, pinHeadCy - hr * 0.10f,
                pinCx + hr * 1.05f, pinHeadCy + hr * 0.82f,
                pinCx, pinTipY + h * 0.06f
            )
            close()
        }
        drawPath(
            path = pinHaloPath,
            color = Color.Transparent,
            blendMode = BlendMode.Clear
        )

        // Solid filled teardrop pin body
        val pinPath = Path().apply {
            moveTo(pinCx, pinTipY)
            cubicTo(
                pinCx - pinHeadR * 1.02f, pinHeadCy + pinHeadR * 0.72f,
                pinCx - pinHeadR, pinHeadCy - pinHeadR * 0.08f,
                pinCx - pinHeadR, pinHeadCy
            )
            cubicTo(
                pinCx - pinHeadR, pinHeadCy - pinHeadR * 1.02f,
                pinCx + pinHeadR, pinHeadCy - pinHeadR * 1.02f,
                pinCx + pinHeadR, pinHeadCy
            )
            cubicTo(
                pinCx + pinHeadR, pinHeadCy - pinHeadR * 0.08f,
                pinCx + pinHeadR * 1.02f, pinHeadCy + pinHeadR * 0.72f,
                pinCx, pinTipY
            )
            close()
        }
        drawPath(path = pinPath, color = tint)

        // Crisp circular center cutout inside the pin head
        drawCircle(
            color = Color.Transparent,
            radius = pinHeadR * 0.40f,
            center = Offset(pinCx, pinHeadCy),
            blendMode = BlendMode.Clear
        )
    }
}

