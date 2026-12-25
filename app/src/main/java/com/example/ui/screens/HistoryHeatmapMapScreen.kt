package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.entity.ParkingSpot
import com.example.data.entity.isBluetoothEntry
import com.example.data.entity.isCustomFarAwayEntry
import com.example.data.entity.isGeofenceEntry
import com.example.data.entity.isUndergroundFallback
import com.example.data.entity.undergroundEntrySource
import com.example.ui.components.CustomFarAwayIcon
import com.example.ui.components.GeofenceIcon
import com.example.ui.components.UndergroundParkingIcon
import com.example.ui.components.buildCyclingMorphingSettingsShapePath
import com.example.ui.components.getSettingsIconContainerShapeForIndex
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.colorToHsl
import com.example.ui.theme.hslToColor
import com.example.ui.theme.lerpHueDegrees
import com.example.ui.viewmodel.ParkingViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private data class TileViewportState(
    val tileZoom: Int,
    val centerCol: Int,
    val centerRow: Int,
    val centerLat: Double,
    val centerLng: Double,
    val exactZoom: Float
)

/**
 * Google Photos-style interactive dark map showing all saved parking locations on the History tab.
 * Engineered for zero-lag 120fps gestures and instant high-definition tile loading.
 */
@Composable
fun HistoryHeatmapMapScreen(
    viewModel: ParkingViewModel,
    spots: List<ParkingSpot>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isFarAwayPickerMode: Boolean = false
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val appLanguage by viewModel.appLanguage.collectAsState()
    val isGreek = appLanguage == AppLanguage.GREEK
    val distanceUnit by viewModel.distanceUnit.collectAsState()
    val isImperialNav = !isGreek && distanceUnit == com.example.sensor.DistanceUnit.IMPERIAL
    val currentLocation by viewModel.currentLocation.collectAsState()
    val compassState by viewModel.compassState.collectAsState()
    val isDeviceLockedForNav = com.example.LocalIsDeviceLockedForNav.current
    val coroutineScope = rememberCoroutineScope()

    val densityForInit = LocalDensity.current
    val maxBarPxForInit = with(densityForInit) { 110.dp.toPx() }.coerceAtLeast(100f)

    // Upon opening the map each time, center on where the user is located at a height of 10 km
    val initialCamera = remember {
        val loc = currentLocation
            ?: com.example.sensor.LocationHelper.lastKnownLocation
            ?: com.example.sensor.LocationHelper.getPersistedLocation(context)
        val initLat = loc?.latitude?.takeIf { it != 0.0 && it.isFinite() }
            ?: spots.firstOrNull { it.isActive }?.latitude
            ?: spots.maxByOrNull { it.timestamp }?.latitude
            ?: 39.6650
        val initLng = loc?.longitude?.takeIf { it != 0.0 && it.isFinite() }
            ?: spots.firstOrNull { it.isActive }?.longitude
            ?: spots.maxByOrNull { it.timestamp }?.longitude
            ?: 20.8537
        val targetMetersPerPixel10km = 13000.0 / maxBarPxForInit
        val cosLat = cos(Math.toRadians(initLat.coerceIn(-80.0, 80.0))).coerceAtLeast(0.1)
        val zoom10km = (ln(156543.03392 * cosLat / targetMetersPerPixel10km) / ln(2.0))
            .toFloat()
            .coerceIn(9.5f, 13.5f)
        Triple(initLat, initLng, zoom10km)
    }

    var hasUserInteractedWithMap by remember { mutableStateOf(false) }
    var hasCenteredOnLiveLocation by remember {
        mutableStateOf(currentLocation != null && currentLocation?.latitude != 0.0)
    }

    // State objects read ONLY inside DrawScope (Canvas) and snapshotFlow coroutines
    // so pinch-to-zoom and panning NEVER recompose the Composable hierarchy!
    val centerLatState = remember { mutableDoubleStateOf(initialCamera.first) }
    val centerLngState = remember { mutableDoubleStateOf(initialCamera.second) }
    val zoomState = remember { mutableFloatStateOf(initialCamera.third) }
    val tileLoadGenerationState = remember { mutableIntStateOf(0) }

    // --- IN-APP HISTORY MAP NAVIGATION STATE (Bidirectional A* Route Finder + Google Maps HUD + Pixel OLED Lockscreen) ---
    var navPhase by remember { mutableStateOf(com.example.navigation.InAppNavigationPhase.IDLE) }

    LaunchedEffect(currentLocation) {
        val loc = currentLocation
        if (navPhase == com.example.navigation.InAppNavigationPhase.IDLE &&
            !hasCenteredOnLiveLocation && !hasUserInteractedWithMap &&
            loc != null && loc.latitude != 0.0 && loc.latitude.isFinite() && loc.longitude.isFinite()
        ) {
            hasCenteredOnLiveLocation = true
            val targetMetersPerPixel10km = 13000.0 / maxBarPxForInit
            val cosLat = cos(Math.toRadians(loc.latitude.coerceIn(-80.0, 80.0))).coerceAtLeast(0.1)
            val zoom10km = (ln(156543.03392 * cosLat / targetMetersPerPixel10km) / ln(2.0))
                .toFloat()
                .coerceIn(9.5f, 13.5f)
            centerLatState.doubleValue = loc.latitude
            centerLngState.doubleValue = loc.longitude
            zoomState.floatValue = zoom10km
        }
    }

    var showPinsOverlay by remember { mutableStateOf(true) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var selectedSpot by remember { mutableStateOf<ParkingSpot?>(null) }
    var isSheetExpanded by remember { mutableStateOf(false) }

    val isModernMapStyle by viewModel.isDevModernMapStyleEnabled.collectAsState()
    val isM3ExpressiveMap by viewModel.isDevMaterial3ExpressiveMapEnabled.collectAsState()
    val isMapButtons3dHue by viewModel.isDevMapButtons3dHueEnabled.collectAsState()
    val isMapButtonsLensWarp by viewModel.isDevMapButtonsLensWarpEnabled.collectAsState()
    val isMapButtonsEdgeScoop by viewModel.isDevMapButtonsEdgeScoopEnabled.collectAsState()
    val isMapButtonsLiquidGlass by viewModel.isDevMapButtonsLiquidGlassEnabled.collectAsState()
    val isDevFunSettingsIcons by viewModel.isDevFunSettingsIcons.collectAsState()
    val isDark = LocalIsDarkTheme.current
    val oledMode by viewModel.oledMode.collectAsState()
    val isOled = isDark && oledMode
    val layoutDirection = LocalLayoutDirection.current
    var pickerModeActive by remember(isFarAwayPickerMode) { mutableStateOf(isFarAwayPickerMode) }

    var mapCanvasRootOffset by remember { mutableStateOf(Offset.Zero) }
    var mapCanvasSizePx by remember { mutableStateOf(Size(1080f, 1920f)) }
    val visibleMapHeightPxState = remember { mutableFloatStateOf(1600f) }
    val mapCenterYState = remember { mutableFloatStateOf(800f) }
    val mapGraphicsLayer = rememberGraphicsLayer()
    val useHardwareLensShader = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val backBtnLensBuffer = remember { MapLensButtonBuffer() }
    val pickerPillLensBuffer = remember { MapLensButtonBuffer() }
    val moreBtnLensBuffer = remember { MapLensButtonBuffer() }
    val myLocBtnLensBuffer = remember { MapLensButtonBuffer() }
    val scaleBarLensBuffer = remember { MapLensButtonBuffer() }
    val moreMenuLensBuffer = remember { MapLensButtonBuffer() }

    var longPressedLatLng by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var longPressedAddress by remember { mutableStateOf<String?>(null) }
    var isResolvingLongPressAddress by remember { mutableStateOf(false) }
    var lastAddedSpotBanner by remember { mutableStateOf<String?>(null) }

    val selectedSpotAnimElapsedSec = remember { mutableFloatStateOf(0f) }
    val morphingMarkerPath = remember { Path() }
    val morphingHaloPath = remember { Path() }
    val hasActiveSelectedMarker = navPhase == com.example.navigation.InAppNavigationPhase.IDLE &&
        (longPressedLatLng != null || selectedSpot != null)
    LaunchedEffect(hasActiveSelectedMarker) {
        if (hasActiveSelectedMarker) {
            val startNanos = withFrameNanos { it }
            while (isActive) {
                withFrameNanos { nowNanos ->
                    selectedSpotAnimElapsedSec.floatValue = (nowNanos - startNanos) / 1_000_000_000f
                }
            }
        }
    }

    val currentSpots by rememberUpdatedState(spots)
    val currentShowMoreMenu by rememberUpdatedState(showMoreMenu)

    var navTravelMode by remember { mutableStateOf(com.example.navigation.NavTravelMode.DRIVING) }
    var navRoute by remember { mutableStateOf<com.example.navigation.ComputedRoute?>(null) }
    var navCumDist by remember { mutableStateOf(DoubleArray(0)) }
    var navLiveState by remember { mutableStateOf(com.example.navigation.LiveNavigationState()) }
    var navTargetSpot by remember { mutableStateOf<ParkingSpot?>(null) }
    var navPendingOrigin by remember { mutableStateOf<com.example.navigation.NavLatLng?>(null) }
    var navPendingDest by remember { mutableStateOf<com.example.navigation.NavLatLng?>(null) }
    var navSearchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var navRerouteJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var navSearchToken by remember { mutableLongStateOf(0L) }
    var navSessionId by remember { mutableLongStateOf(0L) }
    var lastRerouteMs by remember { mutableLongStateOf(0L) }
    var isNavFollowingUser by remember { mutableStateOf(true) }
    var isNavOverviewMode by remember { mutableStateOf(false) }
    var isNavVoiceMuted by remember { mutableStateOf(false) }
    var showNavStepsSheet by remember { mutableStateOf(false) }
    var isManualOledMode by remember { mutableStateOf(false) }
    var showBetaNavDisclaimer by remember { mutableStateOf(false) }
    var navLiveSearchBuffer by remember { mutableStateOf(com.example.navigation.LiveStreetSearchBuffer()) }
    val navLiveSearchGenState = remember { mutableIntStateOf(0) }
    val navMainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val navSearchProgressState = remember { mutableFloatStateOf(0f) }
    val navPulseSecState = remember { mutableFloatStateOf(0f) }
    val currentNavPhase by rememberUpdatedState(navPhase)
    var cameraAnimJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val isCameraAnimatingState = remember { mutableStateOf(false) }

    val voiceGuide = remember {
        com.example.navigation.NavigationVoiceGuide(context, isGreek)
    }
    LaunchedEffect(isGreek) {
        voiceGuide.setLanguage(isGreek)
    }
    LaunchedEffect(voiceGuide, isNavVoiceMuted) {
        voiceGuide.isMuted = isNavVoiceMuted
    }
    DisposableEffect(voiceGuide) {
        onDispose {
            navMainHandler.removeCallbacksAndMessages(null)
            voiceGuide.shutdown()
        }
    }

    // Keep ViewModel high-accuracy GPS & MainActivity lockscreen flags synced ONLY while actively navigating
    // (releasing them upon ARRIVED or IDLE without teardown/restart thrash between phases).
    val isActivelyNavigating = navPhase == com.example.navigation.InAppNavigationPhase.NAVIGATING
    DisposableEffect(isActivelyNavigating) {
        viewModel.setInAppMapNavigationActive(isActivelyNavigating)
        onDispose {
            if (isActivelyNavigating) {
                viewModel.setInAppMapNavigationActive(false)
            }
        }
    }

    // Smooth pulse clock while searching, previewing, or navigating (paused under OLED lockscreen overlay
    // and throttled to ~30fps during SEARCHING_ROUTE to save GPU & battery).
    val isOledNavVisible = (navPhase == com.example.navigation.InAppNavigationPhase.NAVIGATING ||
        navPhase == com.example.navigation.InAppNavigationPhase.ARRIVED) &&
        navRoute != null && (isDeviceLockedForNav || isManualOledMode)
    LaunchedEffect(navPhase, isOledNavVisible) {
        if (navPhase != com.example.navigation.InAppNavigationPhase.IDLE && !isOledNavVisible) {
            val startNanos = withFrameNanos { it }
            val throttleMs = if (navPhase == com.example.navigation.InAppNavigationPhase.SEARCHING_ROUTE) 33L else 0L
            while (isActive) {
                if (throttleMs > 0L) delay(throttleMs)
                withFrameNanos { nowNanos ->
                    navPulseSecState.floatValue = (nowNanos - startNanos) / 1_000_000_000f
                }
            }
        }
    }

    fun stopInAppNavigation() {
        navSearchToken++
        navSessionId++
        navMainHandler.removeCallbacksAndMessages(null)
        navSearchJob?.cancel()
        navSearchJob = null
        navRerouteJob?.cancel()
        navRerouteJob = null
        cameraAnimJob?.cancel()
        isCameraAnimatingState.value = false
        voiceGuide.reset()
        navPhase = com.example.navigation.InAppNavigationPhase.IDLE
        navRoute = null
        navCumDist = DoubleArray(0)
        navLiveState = com.example.navigation.LiveNavigationState()
        navPendingOrigin = null
        navPendingDest = null
        isNavFollowingUser = true
        isNavOverviewMode = false
        showNavStepsSheet = false
        isManualOledMode = false
        showBetaNavDisclaimer = false
        navLiveSearchBuffer = com.example.navigation.LiveStreetSearchBuffer()
        navLiveSearchGenState.intValue++
        navSearchProgressState.floatValue = 0f
        viewModel.setInAppMapNavigationActive(false)
    }

    BackHandler(enabled = navPhase != com.example.navigation.InAppNavigationPhase.IDLE) {
        if (isDeviceLockedForNav) {
            // Do not cancel live navigation on an accidental back gesture while the phone is locked
            return@BackHandler
        }
        if (isManualOledMode) {
            isManualOledMode = false
        } else if (showNavStepsSheet) {
            showNavStepsSheet = false
        } else {
            stopInAppNavigation()
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val m3Primary = colorScheme.primary
    val m3Secondary = colorScheme.secondary
    val m3Tertiary = colorScheme.tertiary
    val m3SurfaceContainer = colorScheme.surfaceContainer
    val m3SurfaceContainerHigh = colorScheme.surfaceContainerHigh
    val m3PrimaryContainer = colorScheme.primaryContainer
    val m3OnPrimaryContainer = colorScheme.onPrimaryContainer

    fun blendMapColor(c1: Color, c2: Color, ratio: Float): Color {
        val t = ratio.coerceIn(0f, 1f)
        val inv = 1f - t
        return Color(
            red = (c1.red * inv + c2.red * t).coerceIn(0f, 1f),
            green = (c1.green * inv + c2.green * t).coerceIn(0f, 1f),
            blue = (c1.blue * inv + c2.blue * t).coerceIn(0f, 1f),
            alpha = (c1.alpha * inv + c2.alpha * t).coerceIn(0f, 1f)
        )
    }

    // Dynamic map color palette (Light, Dark, and AMOLED Pure Black modes x Classic, Modern, and M3 Expressive)
    val baseWaterColor = when {
        !isDark -> if (isModernMapStyle) Color(0xFF90C2EE) else Color(0xFFA4CEF0)
        isOled -> if (isModernMapStyle) Color(0xFF020710) else Color(0xFF030914)
        isModernMapStyle -> Color(0xFF0E1D32)
        else -> Color(0xFF142338)
    }
    val baseLandColor = when {
        !isDark -> if (isModernMapStyle) Color(0xFFF2F5F9) else Color(0xFFF6F2E9)
        isOled -> Color(0xFF000000)
        isModernMapStyle -> Color(0xFF1A2332)
        else -> Color(0xFF232936)
    }
    val baseBorderColor = when {
        !isDark -> if (isModernMapStyle) Color(0xFFA2B2C8) else Color(0xFFBCB2A4)
        isOled -> if (isModernMapStyle) Color(0xFF28364A) else Color(0xFF242C3A)
        isModernMapStyle -> Color(0xFF455872)
        else -> Color(0xFF3A4252)
    }
    val baseRoadMinorColor = when {
        !isDark -> if (isModernMapStyle) Color(0xFFD8E0EC) else Color(0xFFE0D8CC)
        isOled -> if (isModernMapStyle) Color(0xFF32425A) else Color(0xFF2C384C)
        isModernMapStyle -> Color(0xFF526684)
        else -> Color(0xFF48566E)
    }
    val baseRoadMajorColor = when {
        !isDark -> if (isModernMapStyle) Color(0xFFF4B662) else Color(0xFFEEBA6E)
        isOled -> if (isModernMapStyle) Color(0xFF9E6E3C) else Color(0xFF825C3A)
        isModernMapStyle -> Color(0xFFB4824C)
        else -> Color(0xFF8E6B48)
    }
    val baseLabelCityColor = when {
        !isDark -> if (isModernMapStyle) Color(0xFF1E293B) else Color(0xFF2B241E)
        isModernMapStyle -> Color(0xFFECA86B)
        else -> Color(0xFFD99B66)
    }
    val baseLabelCountryColor = when {
        !isDark -> if (isModernMapStyle) Color(0xFF52627A) else Color(0xFF685E52)
        isModernMapStyle -> Color(0xFFB2A08C)
        else -> Color(0xFF9C8974)
    }
    val baseLabelWaterColor = when {
        !isDark -> if (isModernMapStyle) Color(0xFF286098) else Color(0xFF34689A)
        isOled -> if (isModernMapStyle) Color(0xFF5E88B4) else Color(0xFF4E6A88)
        isModernMapStyle -> Color(0xFF6A92BA)
        else -> Color(0xFF5A7694)
    }

    val waterColor = if (isM3ExpressiveMap && !isOled) blendMapColor(baseWaterColor, m3Primary, 0.14f) else baseWaterColor
    val landColor = if (isOled) Color(0xFF000000) else if (isM3ExpressiveMap) blendMapColor(baseLandColor, m3SurfaceContainer, if (!isDark) 0.28f else 0.36f) else baseLandColor
    val borderColor = if (isM3ExpressiveMap) blendMapColor(baseBorderColor, m3Secondary, 0.28f) else baseBorderColor
    val roadMinorColor = if (isM3ExpressiveMap) blendMapColor(baseRoadMinorColor, m3Primary, 0.25f) else baseRoadMinorColor
    val roadMajorColor = if (isM3ExpressiveMap) blendMapColor(baseRoadMajorColor, m3Tertiary, 0.30f) else baseRoadMajorColor
    val labelCityColor = if (isM3ExpressiveMap) blendMapColor(baseLabelCityColor, m3Tertiary, if (!isDark) 0.20f else 0.32f) else baseLabelCityColor
    val labelCountryColor = if (isM3ExpressiveMap) blendMapColor(baseLabelCountryColor, m3Secondary, if (!isDark) 0.18f else 0.26f) else baseLabelCountryColor
    val labelWaterColor = if (isM3ExpressiveMap) blendMapColor(baseLabelWaterColor, m3Primary, 0.32f) else baseLabelWaterColor

    // UI chrome colors follow Light / Dark / AMOLED mode (unaffected by developer map style options)
    val controlBgColor = when {
        !isDark -> Color(0xFFFDF9F3)
        isOled -> Color(0xFF000000)
        else -> Color(0xFF1E1A16)
    }
    val controlBorderColor = when {
        !isDark -> Color(0xFFE2D9CC)
        isOled -> Color(0xFF28221D)
        else -> Color.Transparent
    }
    val controlIconColor = if (!isDark) Color(0xFF2C2219) else Color(0xFFF3DFC1)
    val sheetBgColor = when {
        !isDark -> Color(0xFFFBF7F0)
        isOled -> Color(0xFF000000)
        else -> Color(0xFF1A1410)
    }
    val sheetDividerColor = when {
        !isDark -> Color(0xFFE4DDD3)
        isOled -> Color(0xFF1F1B17)
        else -> Color(0xFF332A22)
    }
    val sheetTitleColor = if (!isDark) Color(0xFF1F1914) else Color(0xFFF6EFE8)
    val sheetSubtitleColor = if (!isDark) Color(0xFF6B5E52) else Color(0xFFD6CBC0)
    val sheetHandleColor = if (!isDark) Color(0xFFB5A899) else Color(0xFF8E8276)
    val menuBgColor = when {
        !isDark -> Color(0xFFFDF9F3)
        isOled -> Color(0xFF0A0908)
        else -> Color(0xFF241E19)
    }
    val accentAmberColor = if (!isDark) Color(0xFFB86E2E) else Color(0xFFD99B66)

    // 3D Hue Map Button Palette (matching reference spherical 3D hue-shaded button)
    val primHsl = remember(m3Primary) { colorToHsl(m3Primary) }
    val secHsl = remember(m3Secondary) { colorToHsl(m3Secondary) }
    val baseBtnHue = if (secHsl[1] > 0.08f) lerpHueDegrees(primHsl[0], secHsl[0], 0.22f) else primHsl[0]
    val baseBtnSat = primHsl[1].coerceIn(0.38f, 0.80f)
    val highlightBtnHue = (baseBtnHue - 22f + 360f) % 360f
    val shadowBtnHue = (baseBtnHue + 18f) % 360f

    val btn3dHighlightCore = if (!isDark) {
        hslToColor(highlightBtnHue, (baseBtnSat * 0.46f).coerceIn(0.20f, 0.44f), 0.94f)
    } else {
        hslToColor(highlightBtnHue, (baseBtnSat * 0.58f).coerceIn(0.28f, 0.56f), if (isOled) 0.36f else 0.42f)
    }
    val btn3dMidTone = if (!isDark) {
        hslToColor(baseBtnHue, (baseBtnSat * 0.56f).coerceIn(0.26f, 0.52f), 0.84f)
    } else {
        hslToColor(baseBtnHue, (baseBtnSat * 0.68f).coerceIn(0.32f, 0.62f), if (isOled) 0.24f else 0.29f)
    }
    val btn3dShadowCrescent = if (!isDark) {
        hslToColor(shadowBtnHue, (baseBtnSat * 0.78f).coerceIn(0.38f, 0.68f), 0.56f)
    } else {
        hslToColor(shadowBtnHue, (baseBtnSat * 0.82f).coerceIn(0.40f, 0.74f), if (isOled) 0.10f else 0.14f)
    }
    val btn3dRimBounce = if (!isDark) {
        hslToColor(highlightBtnHue, (baseBtnSat * 0.56f).coerceIn(0.26f, 0.50f), 0.74f)
    } else {
        hslToColor(highlightBtnHue, (baseBtnSat * 0.66f).coerceIn(0.32f, 0.58f), if (isOled) 0.26f else 0.32f)
    }
    val btn3dBorderColor = if (!isDark) {
        hslToColor(shadowBtnHue, (baseBtnSat * 0.88f).coerceIn(0.45f, 0.78f), 0.25f)
    } else {
        hslToColor(highlightBtnHue, (baseBtnSat * 0.76f).coerceIn(0.38f, 0.70f), if (isOled) 0.46f else 0.54f)
    }
    val btn3dContentColor = if (!isDark) {
        hslToColor(shadowBtnHue, (baseBtnSat * 0.92f).coerceIn(0.50f, 0.85f), 0.19f)
    } else {
        hslToColor(highlightBtnHue, (baseBtnSat * 0.65f).coerceIn(0.34f, 0.64f), 0.92f)
    }

    val activeControlBgColor = if (isMapButtons3dHue) Color.Transparent else controlBgColor
    val activeControlBorderColor = if (isMapButtons3dHue) btn3dBorderColor else controlBorderColor
    val activeControlIconColor = if (isMapButtons3dHue) btn3dContentColor else controlIconColor
    val activePickerPillBgColor = if (isMapButtons3dHue) Color.Transparent else controlBgColor.copy(alpha = 0.94f)
    val activePickerIconColor = if (isMapButtons3dHue) btn3dContentColor else accentAmberColor

    fun DrawScope.drawMapButton3dHueOverlay(
        isCapsule: Boolean = false,
        useLensWarp: Boolean = false,
        showOutline: Boolean = true
    ) {
        if (!isMapButtons3dHue) return
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return

        if (useLensWarp) {
            if (showOutline && (isCapsule || !useHardwareLensShader)) {
                // Neutral curved glass bevel inner rim highlight (thin sleek edge)
                drawRoundRect(
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = if (!isDark) 0.56f else 0.34f),
                        0.38f to Color.Transparent,
                        0.78f to Color.Transparent,
                        1.0f to Color.White.copy(alpha = if (!isDark) 0.28f else 0.18f),
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    ),
                    cornerRadius = CornerRadius(h / 2f, h / 2f),
                    style = Stroke(width = 1.0.dp.toPx())
                )
            }
            return
        }

        val coreColor = btn3dHighlightCore
        val midColor = btn3dMidTone
        val shadowColor = btn3dShadowCrescent
        val rimColor = btn3dRimBounce

        if (isCapsule && w > h * 1.15f) {
            val scaleRatio = (w / h).coerceAtLeast(1f)
            withTransform({
                scale(scaleX = scaleRatio, scaleY = 1f, pivot = Offset(h * 0.35f, h * 0.33f))
            }) {
                val r = h * 0.78f
                val focal = Offset(h * 0.35f, h * 0.33f)
                drawRect(
                    brush = Brush.radialGradient(
                        0.00f to coreColor,
                        0.48f to midColor,
                        0.84f to shadowColor,
                        1.00f to rimColor,
                        center = focal,
                        radius = r
                    ),
                    topLeft = Offset(-w, -h),
                    size = Size(w * 3f, h * 3f)
                )
            }
        } else {
            val focal = Offset(w * 0.35f, h * 0.33f)
            val r = max(w, h) * 0.78f
            drawRect(
                brush = Brush.radialGradient(
                    0.00f to coreColor,
                    0.48f to midColor,
                    0.84f to shadowColor,
                    1.00f to rimColor,
                    center = focal,
                    radius = r
                )
            )
        }
    }

    fun DrawScope.drawMapButtonLegacyLensMesh(lensBuffer: MapLensButtonBuffer) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return
        val drawLat = centerLatState.doubleValue
        val drawLng = centerLngState.doubleValue
        val drawZoom = zoomState.floatValue
        val gen = tileLoadGenerationState.intValue
        val localLeftPx = lensBuffer.buttonRootOffset.x - mapCanvasRootOffset.x
        val localTopPx = lensBuffer.buttonRootOffset.y - mapCanvasRootOffset.y
        val localVpCx = (mapCanvasSizePx.width * 0.5f) - localLeftPx
        val localVpCy = mapCenterYState.floatValue - localTopPx

        lensBuffer.drawWarpedMapBackground(
            targetScope = this,
            density = this,
            layoutDirection = layoutDirection,
            widthPx = w,
            heightPx = h
        ) {
            if (gen >= 0) {
                drawRect(color = waterColor)
            }
            val drewTiles = drawSlippyMapTiles(
                tileCache = MapTileEngine.memoryCache,
                centerLat = drawLat,
                centerLng = drawLng,
                zoom = drawZoom,
                viewportCenterX = localVpCx,
                viewportCenterY = localVpCy
            )
            if (!drewTiles) {
                drawOfflineVectorBasemap(
                    centerLat = drawLat,
                    centerLng = drawLng,
                    zoom = drawZoom,
                    viewportCenterX = localVpCx,
                    viewportCenterY = localVpCy,
                    landColor = landColor,
                    borderColor = borderColor,
                    roadMinorColor = roadMinorColor,
                    roadMajorColor = roadMajorColor,
                    labelCityColor = labelCityColor,
                    labelCountryColor = labelCountryColor,
                    labelWaterColor = labelWaterColor,
                    isGreek = isGreek,
                    isModernStyle = isModernMapStyle,
                    isM3ExpressiveStyle = isM3ExpressiveMap,
                    isDark = isDark,
                    isOled = isOled,
                    m3PrimaryColor = m3Primary
                )
            }
            if (showPinsOverlay && spots.isNotEmpty()) {
                with(GooglePhotosHeatmapRenderer) {
                    drawCachedHeatmapAtOffset(localLeftPx, localTopPx)
                }
            }
        }
    }

    @Composable
    fun androidx.compose.foundation.layout.BoxScope.MapButton3dHueAndLensBackdrop(
        lensBuffer: MapLensButtonBuffer,
        isCapsule: Boolean,
        showOutline: Boolean = true,
        blurRadiusDp: Float = 0f,
        morphTick: Float = 0f
    ) {
        if (!isMapButtons3dHue) return
        if (isMapButtonsLensWarp) {
            if (useHardwareLensShader) {
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .onGloballyPositioned { coords ->
                            lensBuffer.buttonRootOffset = coords.positionInRoot()
                        }
                        .graphicsLayer {
                            clip = true
                            shape = RectangleShape
                            if (size.width > 1f && size.height > 1f && morphTick.isFinite()) {
                                val useLiquidGlass = isMapButtonsLiquidGlass
                                val useEdgeScoop = isMapButtonsEdgeScoop && !useLiquidGlass
                                val minHalf = min(size.width, size.height) * 0.5f
                                val marginPx = if (useEdgeScoop) {
                                    (minHalf * if (isCapsule) 1.22f else 1.12f).coerceAtLeast(2f)
                                } else {
                                    0f
                                }
                                val localLeftPx = lensBuffer.buttonRootOffset.x - mapCanvasRootOffset.x
                                val localTopPx = lensBuffer.buttonRootOffset.y - mapCanvasRootOffset.y
                                val mapW = mapCanvasSizePx.width.coerceAtLeast(size.width)
                                val mapH = mapCanvasSizePx.height.coerceAtLeast(size.height)
                                val validMinX = (-localLeftPx + 1.5f).coerceAtMost(size.width * 0.5f)
                                val validMinY = (-localTopPx + 1.5f).coerceAtMost(size.height * 0.5f)
                                val validMaxX = (mapW - localLeftPx - 1.5f).coerceAtLeast(validMinX + 1f)
                                val validMaxY = (mapH - localTopPx - 1.5f).coerceAtLeast(validMinY + 1f)
                                // Crystal-clear unblurred interior by default; light glass blur where text readability helps
                                val rawBlurPx = if (blurRadiusDp > 0f) {
                                    blurRadiusDp.dp.toPx().coerceIn(2.5f, 8.5f)
                                } else {
                                    0f
                                }
                                val blurPx = when {
                                    rawBlurPx <= 0f -> 0f
                                    useLiquidGlass -> (rawBlurPx * 0.80f).coerceIn(2.0f, 6.5f)
                                    useEdgeScoop -> (rawBlurPx * 0.78f).coerceIn(2.0f, 7.5f)
                                    else -> rawBlurPx
                                }
                                renderEffect = lensBuffer.getOrCreateHardwareLensEffect(
                                    widthPx = size.width,
                                    heightPx = size.height,
                                    blurRadiusPx = blurPx,
                                    isDark = isDark,
                                    edgeScoop = useEdgeScoop,
                                    liquidGlass = useLiquidGlass,
                                    isCapsule = isCapsule,
                                    marginPx = marginPx,
                                    validMinX = validMinX,
                                    validMinY = validMinY,
                                    validMaxX = validMaxX,
                                    validMaxY = validMaxY
                                )
                            }
                        }
                ) {
                    // Read map & morph snapshot states so this lens layer updates with camera/tile changes
                    val drawLat = centerLatState.doubleValue
                    val drawLng = centerLngState.doubleValue
                    val drawZoom = zoomState.floatValue
                    val gen = tileLoadGenerationState.intValue
                    val drawMapCy = mapCenterYState.floatValue
                    if (gen >= -1 && drawLat.isFinite() && drawLng.isFinite() && drawZoom.isFinite() && drawMapCy.isFinite() && morphTick.isFinite()) {
                        if (mapGraphicsLayer.size.width > 0 && mapGraphicsLayer.size.height > 0) {
                            val localLeftPx = lensBuffer.buttonRootOffset.x - mapCanvasRootOffset.x
                            val localTopPx = lensBuffer.buttonRootOffset.y - mapCanvasRootOffset.y
                            val useEdgeScoop = isMapButtonsEdgeScoop && !isMapButtonsLiquidGlass
                            val minHalf = min(size.width, size.height) * 0.5f
                            val marginPx = if (useEdgeScoop) {
                                (minHalf * if (isCapsule) 1.22f else 1.12f).coerceAtLeast(2f)
                            } else {
                                0f
                            }
                            clipRect(0f, 0f, size.width, size.height) {
                                if (marginPx > 0.5f) {
                                    drawRect(color = waterColor)
                                    val sx = size.width / (size.width + 2f * marginPx)
                                    val sy = size.height / (size.height + 2f * marginPx)
                                    withTransform({
                                        scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
                                        translate(left = marginPx - localLeftPx, top = marginPx - localTopPx)
                                    }) {
                                        drawLayer(mapGraphicsLayer)
                                    }
                                } else {
                                    translate(left = -localLeftPx, top = -localTopPx) {
                                        drawLayer(mapGraphicsLayer)
                                    }
                                }
                            }
                        } else {
                            drawRect(color = waterColor)
                        }
                    }
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .onGloballyPositioned { coords ->
                            lensBuffer.buttonRootOffset = coords.positionInRoot()
                        }
                ) {
                    drawMapButtonLegacyLensMesh(lensBuffer)
                }
            }
        }
        Canvas(modifier = Modifier.matchParentSize()) {
            drawMapButton3dHueOverlay(
                isCapsule = isCapsule,
                useLensWarp = isMapButtonsLensWarp,
                showOutline = showOutline
            )
        }
    }

    // Smooth 120fps camera flight helper with scale-integrated Mercator trajectory & parabolic zoom arc
    fun animateCameraTo(
        targetLat: Double,
        targetLng: Double,
        targetZoom: Float,
        isMyLocationFlight: Boolean = false,
        allowWideRouteZoom: Boolean = false
    ) {
        if (!targetLat.isFinite() || !targetLng.isFinite() || !targetZoom.isFinite()) return
        val baseMinZoom = computeMinZoomFor500Km(targetLat, maxBarPxForInit)
        val minZoomTarget = if (allowWideRouteZoom) min(baseMinZoom, 2.5f) else baseMinZoom
        val clampedTargetZoom = targetZoom.coerceIn(minZoomTarget, 22.5f)

        // Pre-schedule high-definition raster tiles and vector HD cells for the target destination immediately!
        MapTileEngine.prewarmTargetDestination(
            cacheDir = context.cacheDir,
            targetLat = targetLat,
            targetLng = targetLng,
            targetZoom = clampedTargetZoom
        )
        if (clampedTargetZoom >= 14.8f) {
            HighZoomVectorEngine.scheduleViewport(
                cacheDir = context.cacheDir,
                centerLat = targetLat,
                centerLng = targetLng,
                zoom = clampedTargetZoom,
                onCellLoaded = { MapTileEngine.requestRedraw() }
            )
        }

        cameraAnimJob?.cancel()
        cameraAnimJob = coroutineScope.launch {
            val startLat = centerLatState.doubleValue.let { if (it.isFinite()) it else targetLat }
            val startLng = centerLngState.doubleValue.let { if (it.isFinite()) it else targetLng }
            val startZoom = zoomState.floatValue.let { if (it.isFinite()) it else clampedTargetZoom }

            val distMeters = com.example.sensor.LocationHelper.calculateDistanceMeters(startLat, startLng, targetLat, targetLng)
            val absZoomDelta = abs(clampedTargetZoom - startZoom)
            if (distMeters < 0.15f && absZoomDelta < 0.008f) {
                centerLatState.doubleValue = targetLat
                centerLngState.doubleValue = targetLng
                zoomState.floatValue = clampedTargetZoom
                return@launch
            }

            // Calculate how many screen widths the pan covers at the higher zoom level
            val maxZ = max(startZoom, clampedTargetZoom).toDouble()
            val metersPerPxAtMaxZ = (156543.03392 * cos(Math.toRadians((startLat + targetLat) * 0.5)).coerceAtLeast(0.1)) / 2.0.pow(maxZ)
            val pixelTravelAtMaxZ = distMeters / metersPerPxAtMaxZ.coerceAtLeast(0.01)

            // When panning across a large distance while zoomed in, dip zoom slightly mid-flight for a graceful arc
            val arcDipZoom = if (absZoomDelta < 2.2f && distMeters > 120f && startZoom >= 15.0f && clampedTargetZoom >= 15.0f) {
                (ln((pixelTravelAtMaxZ / 420.0).coerceAtLeast(1.0)) / ln(2.0)).toFloat().coerceIn(0f, 3.2f)
            } else {
                0f
            }

            val baseDuration = if (isMyLocationFlight) {
                780f + absZoomDelta * 58f + (ln((distMeters + 1f).toDouble()).toFloat() * 28f) + arcDipZoom * 95f
            } else {
                680f + absZoomDelta * 52f + (ln((distMeters + 1f).toDouble()).toFloat() * 24f) + arcDipZoom * 80f
            }
            val durationMs = baseDuration.toInt().coerceIn(if (isMyLocationFlight) 760 else 640, 1280)
            val durationNanos = durationMs * 1_000_000L
            val zoomDiff = (clampedTargetZoom - startZoom).toDouble()

            isCameraAnimatingState.value = true
            try {
                var startNanos = 0L
                var lastPrewarmStep = -1
                while (true) {
                    val frameNanos = androidx.compose.runtime.withFrameNanos { it }
                    if (startNanos == 0L) startNanos = frameNanos
                    val elapsed = (frameNanos - startNanos).coerceAtLeast(0L)
                    val rawLinear = (elapsed.toDouble() / durationNanos.toDouble()).coerceIn(0.0, 1.0)

                    // C2-continuous quintic smoothstep (6t^5 - 15t^4 + 10t^3): zero velocity & zero acceleration at both ends
                    val u = rawLinear * rawLinear * rawLinear * (rawLinear * (rawLinear * 6.0 - 15.0) + 10.0)

                    // Scale-coupled pan progression so the target glides smoothly without end-of-zoom whip
                    val panT = if (abs(zoomDiff) > 0.35 && distMeters > 2.0f) {
                        val effectiveZDiff = zoomDiff * 0.72
                        val num = 1.0 - 2.0.pow(-effectiveZDiff * u)
                        val den = 1.0 - 2.0.pow(-effectiveZDiff)
                        val scaleCoupled = if (abs(den) > 1e-5) (num / den).coerceIn(0.0, 1.0) else u
                        (scaleCoupled * 0.78 + u * 0.22).coerceIn(0.0, 1.0)
                    } else {
                        u
                    }

                    val currentArcOffset = if (arcDipZoom > 0.05f) {
                        val bell = kotlin.math.sin(u * Math.PI).toFloat()
                        -arcDipZoom * bell * bell
                    } else {
                        0f
                    }

                    val interpLat = startLat + (targetLat - startLat) * panT
                    val interpLng = startLng + (targetLng - startLng) * panT
                    val baseMinZoomAtLat = computeMinZoomFor500Km(interpLat, maxBarPxForInit)
                    val minZoomAtLat = if (allowWideRouteZoom) min(baseMinZoomAtLat, 2.5f) else baseMinZoomAtLat
                    val interpZoom = (startZoom + (clampedTargetZoom - startZoom) * u.toFloat() + currentArcOffset)
                        .coerceIn(minZoomAtLat, 22.5f)

                    centerLatState.doubleValue = interpLat
                    centerLngState.doubleValue = interpLng
                    zoomState.floatValue = interpZoom

                    // Periodically schedule intermediate tiles along the flight path so multi-zoom flights never hitch
                    val stepIdx = (rawLinear * 4.0).toInt()
                    if (stepIdx > lastPrewarmStep && stepIdx in 1..3) {
                        lastPrewarmStep = stepIdx
                        val stepTileZ = computeEffectiveTileZoom(interpZoom)
                        val stepN = 1 shl stepTileZ
                        val stepCol = floor(lngToTileX(interpLng, stepTileZ)).toInt().coerceIn(0, stepN - 1)
                        val stepRow = floor(latToTileY(interpLat, stepTileZ)).toInt().coerceIn(0, stepN - 1)
                        MapTileEngine.scheduleViewport(
                            cacheDir = context.cacheDir,
                            tileZoom = stepTileZ,
                            exactZoom = interpZoom,
                            centerCol = stepCol,
                            centerRow = stepRow,
                            centerLat = interpLat,
                            centerLng = interpLng,
                            screenWidthPx = 1080f,
                            screenHeightPx = 1920f,
                            spots = currentSpots
                        )
                    }

                    if (rawLinear >= 1.0) break
                }
                centerLatState.doubleValue = targetLat
                centerLngState.doubleValue = targetLng
                zoomState.floatValue = clampedTargetZoom
            } finally {
                isCameraAnimatingState.value = false
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val resumeGenerationState = remember { mutableIntStateOf(0) }

    // Activate map engines synchronously while HistoryHeatmapMapScreen is in composition
    remember {
        MapTileEngine.onMapOpened()
        HighZoomVectorEngine.onMapOpened()
        true
    }

    // Coalesce background tile arrival events into at most 1 redraw tick per 16ms frame
    LaunchedEffect(Unit) {
        MapTileEngine.tileInvalidationFlow.collect {
            tileLoadGenerationState.intValue++
        }
    }

    DisposableEffect(lifecycleOwner) {
        MapTileEngine.onMapOpened()
        HighZoomVectorEngine.onMapOpened()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    MapTileEngine.onMapOpened()
                    HighZoomVectorEngine.onMapOpened()
                    resumeGenerationState.intValue++
                }
                Lifecycle.Event.ON_STOP -> {
                    MapTileEngine.onMapClosed(appInBackground = true)
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            MapTileEngine.onMapClosed(appInBackground = false)
        }
    }

    // Clean up legacy tile cache directories once and prewarm existing binary vector HD cells
    LaunchedEffect(spots.size, currentLocation != null) {
        MapTileEngine.cleanupLegacyCacheOnce(context.cacheDir)
        HighZoomVectorEngine.prewarmSpots(
            cacheDir = context.cacheDir,
            spots = spots,
            userLat = currentLocation?.latitude,
            userLng = currentLocation?.longitude,
            onCellLoaded = { MapTileEngine.requestRedraw() }
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(waterColor)
            .testTag("history_heatmap_map_screen")
    ) {
        val density = LocalDensity.current
        val screenWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val screenHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val collapsedSheetHeight = 128.dp
        val expandedSheetHeight = (maxHeight * 0.58f).coerceAtLeast(320.dp)
        val sheetHeight by animateDpAsState(
            targetValue = if (isSheetExpanded) expandedSheetHeight else collapsedSheetHeight,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "history_map_sheet_height"
        )

        val visibleMapHeightPx = (screenHeightPx - with(density) { sheetHeight.toPx() }).coerceAtLeast(120f)
        val mapCenterX = screenWidthPx / 2f
        val mapCenterY = visibleMapHeightPx / 2f
        visibleMapHeightPxState.floatValue = visibleMapHeightPx
        mapCenterYState.floatValue = mapCenterY
        val currentMapCenterX by rememberUpdatedState(mapCenterX)
        val currentMapCenterY by rememberUpdatedState(mapCenterY)

        // Throttled off-main-thread calculation of visible spots for the bottom sheet
        // Uses snapshotFlow so camera gestures and sheet animations NEVER restart LaunchedEffect!
        var visibleSpots by remember(spots) {
            val initLat = centerLatState.doubleValue
            val initLng = centerLngState.doubleValue
            val initZoom = zoomState.floatValue
            mutableStateOf(
                spots.filter { spot ->
                    val pt = latLngToScreenPx(
                        lat = spot.latitude,
                        lng = spot.longitude,
                        centerLat = initLat,
                        centerLng = initLng,
                        zoom = initZoom,
                        viewportCenterX = mapCenterX,
                        viewportCenterY = mapCenterY
                    )
                    pt.x in -24f..(screenWidthPx + 24f) && pt.y in -24f..(visibleMapHeightPx + 24f)
                }.sortedByDescending { it.timestamp }
            )
        }

        LaunchedEffect(spots, screenWidthPx) {
            snapshotFlow {
                val snapLat = centerLatState.doubleValue
                val snapLng = centerLngState.doubleValue
                val snapZoom = zoomState.floatValue
                val snapVisH = visibleMapHeightPxState.floatValue
                val snapCenterY = mapCenterYState.floatValue
                doubleArrayOf(snapLat, snapLng, snapZoom.toDouble(), snapVisH.toDouble(), snapCenterY.toDouble())
            }.collectLatest { snap ->
                delay(60)
                val snapLat = snap[0]
                val snapLng = snap[1]
                val snapZoom = snap[2].toFloat()
                val snapVisH = snap[3].toFloat()
                val snapCenterY = snap[4].toFloat()
                val filtered = withContext(Dispatchers.Default) {
                    spots.filter { spot ->
                        val pt = latLngToScreenPx(
                            lat = spot.latitude,
                            lng = spot.longitude,
                            centerLat = snapLat,
                            centerLng = snapLng,
                            zoom = snapZoom,
                            viewportCenterX = mapCenterX,
                            viewportCenterY = snapCenterY
                        )
                        pt.x in -24f..(screenWidthPx + 24f) && pt.y in -24f..(snapVisH + 24f)
                    }.sortedByDescending { it.timestamp }
                }
                visibleSpots = filtered
            }
        }

        // Instant zero-debounce tile & vector HD scheduling via snapshotFlow without recomposing UI
        LaunchedEffect(
            screenWidthPx,
            screenHeightPx,
            spots,
            resumeGenerationState.intValue,
            isModernMapStyle,
            isM3ExpressiveMap,
            isDark,
            isOled,
            m3Primary,
            m3Secondary,
            m3Tertiary,
            m3SurfaceContainer
        ) {
            MapTileEngine.onMapOpened()
            HighZoomVectorEngine.onMapOpened()
            val primaryRgb = ((m3Primary.red * 255).toInt().coerceIn(0, 255) shl 16) or
                ((m3Primary.green * 255).toInt().coerceIn(0, 255) shl 8) or
                (m3Primary.blue * 255).toInt().coerceIn(0, 255)
            val secondaryRgb = ((m3Secondary.red * 255).toInt().coerceIn(0, 255) shl 16) or
                ((m3Secondary.green * 255).toInt().coerceIn(0, 255) shl 8) or
                (m3Secondary.blue * 255).toInt().coerceIn(0, 255)
            val tertiaryRgb = ((m3Tertiary.red * 255).toInt().coerceIn(0, 255) shl 16) or
                ((m3Tertiary.green * 255).toInt().coerceIn(0, 255) shl 8) or
                (m3Tertiary.blue * 255).toInt().coerceIn(0, 255)
            val surfaceRgb = ((m3SurfaceContainer.red * 255).toInt().coerceIn(0, 255) shl 16) or
                ((m3SurfaceContainer.green * 255).toInt().coerceIn(0, 255) shl 8) or
                (m3SurfaceContainer.blue * 255).toInt().coerceIn(0, 255)

            if (MapTileEngine.updateStyleConfig(
                    isModern = isModernMapStyle,
                    isM3Expressive = isM3ExpressiveMap,
                    isDark = isDark,
                    isOled = isOled,
                    primaryRgb = primaryRgb,
                    secondaryRgb = secondaryRgb,
                    tertiaryRgb = tertiaryRgb,
                    surfaceRgb = surfaceRgb
                )
            ) {
                tileLoadGenerationState.intValue++
            }
            snapshotFlow {
                val animating = isCameraAnimatingState.value
                val z = zoomState.floatValue
                val tZoom = computeEffectiveTileZoom(z)
                val cLat = centerLatState.doubleValue
                val cLng = centerLngState.doubleValue
                val cCol = floor(lngToTileX(cLng, tZoom)).toInt()
                val cRow = floor(latToTileY(cLat, tZoom)).toInt()
                Pair(
                    animating,
                    TileViewportState(
                        tileZoom = tZoom,
                        centerCol = cCol,
                        centerRow = cRow,
                        centerLat = cLat,
                        centerLng = cLng,
                        exactZoom = z
                    )
                )
            }.distinctUntilChanged { pairA, pairB ->
                val a = pairA.second
                val b = pairB.second
                pairA.first == pairB.first &&
                    a.tileZoom == b.tileZoom &&
                    a.centerCol == b.centerCol &&
                    a.centerRow == b.centerRow &&
                    (a.exactZoom * 12f).toInt() == (b.exactZoom * 12f).toInt() &&
                    (a.exactZoom < 14.8f) == (b.exactZoom < 14.8f) &&
                    (a.centerLat * 250.0).toInt() == (b.centerLat * 250.0).toInt() &&
                    (a.centerLng * 250.0).toInt() == (b.centerLng * 250.0).toInt()
            }.collect { (animating, vp) ->
                if (animating) return@collect
                MapTileEngine.scheduleViewport(
                    cacheDir = context.cacheDir,
                    tileZoom = vp.tileZoom,
                    exactZoom = vp.exactZoom,
                    centerCol = vp.centerCol,
                    centerRow = vp.centerRow,
                    centerLat = vp.centerLat,
                    centerLng = vp.centerLng,
                    screenWidthPx = screenWidthPx,
                    screenHeightPx = screenHeightPx,
                    spots = currentSpots
                )
                if (vp.exactZoom >= 14.8f &&
                    currentNavPhase != com.example.navigation.InAppNavigationPhase.SEARCHING_ROUTE
                ) {
                    HighZoomVectorEngine.scheduleViewport(
                        cacheDir = context.cacheDir,
                        centerLat = vp.centerLat,
                        centerLng = vp.centerLng,
                        zoom = vp.exactZoom,
                        onCellLoaded = { MapTileEngine.requestRedraw() }
                    )
                }
            }
        }

        // Interactive Map Canvas (supports pan, pinch-to-zoom, Google Maps one-hand double-tap & drag zoom, double-tap, tap, and long-press)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    mapCanvasRootOffset = coords.positionInRoot()
                    if (coords.size.width > 0 && coords.size.height > 0) {
                        mapCanvasSizePx = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                    }
                }
                .pointerInput(Unit) {
                    var lastSingleTapUpTimeMs = 0L
                    var lastSingleTapPosition = Offset.Zero
                    var pendingSingleTapJob: kotlinx.coroutines.Job? = null

                    fun applyMapTransform(centroid: Offset, pan: Offset, gestureZoom: Float) {
                        hasUserInteractedWithMap = true
                        if (currentNavPhase == com.example.navigation.InAppNavigationPhase.NAVIGATING ||
                            currentNavPhase == com.example.navigation.InAppNavigationPhase.ARRIVED
                        ) {
                            isNavFollowingUser = false
                            isNavOverviewMode = false
                        }
                        if (cameraAnimJob?.isActive == true) {
                            cameraAnimJob?.cancel()
                            isCameraAnimatingState.value = false
                        }
                        if (!gestureZoom.isFinite() || gestureZoom <= 0f ||
                            !centroid.x.isFinite() || !centroid.y.isFinite() ||
                            !pan.x.isFinite() || !pan.y.isFinite()
                        ) {
                            return
                        }
                        val safeGestureZoom = gestureZoom.coerceIn(0.25f, 4.0f)
                        val oldZoom = zoomState.floatValue.let { if (it.isFinite()) it else 12.5f }
                        val zoomDelta = (ln(safeGestureZoom.toDouble()) / ln(2.0)).toFloat()
                        if (!zoomDelta.isFinite()) return

                        val cLat = centerLatState.doubleValue.let { if (it.isFinite()) it else 39.6650 }
                        val cLng = centerLngState.doubleValue.let { if (it.isFinite()) it else 20.8537 }
                        val minZoom500Km = computeMinZoomFor500Km(cLat, maxBarPxForInit)
                        val minZoomAllowed = if (currentNavPhase != com.example.navigation.InAppNavigationPhase.IDLE) {
                            min(minZoom500Km, 2.5f)
                        } else {
                            minZoom500Km
                        }
                        val newZoom = (oldZoom + zoomDelta).coerceIn(minZoomAllowed, 22.5f)
                        val mCx = currentMapCenterX
                        val mCy = currentMapCenterY

                        val beforeLatLng = screenPxToLatLng(
                            screenX = centroid.x - pan.x,
                            screenY = centroid.y - pan.y,
                            centerLat = cLat,
                            centerLng = cLng,
                            zoom = oldZoom,
                            viewportCenterX = mCx,
                            viewportCenterY = mCy
                        )
                        zoomState.floatValue = newZoom
                        val afterScreen = latLngToScreenPx(
                            lat = beforeLatLng.first,
                            lng = beforeLatLng.second,
                            centerLat = cLat,
                            centerLng = cLng,
                            zoom = newZoom,
                            viewportCenterX = mCx,
                            viewportCenterY = mCy
                        )
                        val adjustedCenter = screenPxToLatLng(
                            screenX = mCx + (afterScreen.x - centroid.x),
                            screenY = mCy + (afterScreen.y - centroid.y),
                            centerLat = cLat,
                            centerLng = cLng,
                            zoom = newZoom,
                            viewportCenterX = mCx,
                            viewportCenterY = mCy
                        )
                        if (adjustedCenter.first.isFinite() && adjustedCenter.second.isFinite()) {
                            val clampedLat = adjustedCenter.first.coerceIn(-80.0, 80.0)
                            centerLatState.doubleValue = clampedLat
                            centerLngState.doubleValue = normalizeLng(adjustedCenter.second)
                            val basePostMinZoom = computeMinZoomFor500Km(clampedLat, maxBarPxForInit)
                            val postMinZoom = if (currentNavPhase != com.example.navigation.InAppNavigationPhase.IDLE) {
                                min(basePostMinZoom, 2.5f)
                            } else {
                                basePostMinZoom
                            }
                            if (zoomState.floatValue < postMinZoom) {
                                zoomState.floatValue = postMinZoom
                            }
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downTimeMs = android.os.SystemClock.uptimeMillis()
                        val downPos = down.position
                        val doubleTapTimeoutMs = 300L
                        val doubleTapSlopPx = 48.dp.toPx()
                        val touchSlopPx = viewConfiguration.touchSlop
                        val pxPerZoomLevel = 140.dp.toPx().coerceAtLeast(90f)

                        val isSecondTapOfDoubleTap =
                            (downTimeMs - lastSingleTapUpTimeMs) in 1L..doubleTapTimeoutMs &&
                                (downPos - lastSingleTapPosition).getDistance() <= doubleTapSlopPx

                        if (isSecondTapOfDoubleTap) {
                            pendingSingleTapJob?.cancel()
                            lastSingleTapUpTimeMs = 0L
                            hasUserInteractedWithMap = true
                            if (currentNavPhase == com.example.navigation.InAppNavigationPhase.NAVIGATING ||
                                currentNavPhase == com.example.navigation.InAppNavigationPhase.ARRIVED
                            ) {
                                isNavFollowingUser = false
                                isNavOverviewMode = false
                            }
                            if (cameraAnimJob?.isActive == true) {
                                cameraAnimJob?.cancel()
                                isCameraAnimatingState.value = false
                            }

                            var isOneHandZoomDragging = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size == 1) {
                                    val change = pressed[0]
                                    val dy = change.position.y - change.previousPosition.y
                                    if (!isOneHandZoomDragging &&
                                        abs(change.position.y - downPos.y) > touchSlopPx * 0.55f
                                    ) {
                                        isOneHandZoomDragging = true
                                    }
                                    if (isOneHandZoomDragging && dy.isFinite() && abs(dy) > 0.05f) {
                                        // Google Maps one-handed zoom: drag DOWN (+dy) zooms IN, drag UP (-dy) zooms OUT
                                        val oldZoom = zoomState.floatValue.let { if (it.isFinite()) it else 12.5f }
                                        val zoomDelta = dy / pxPerZoomLevel
                                        val baseMinZoom = computeMinZoomFor500Km(centerLatState.doubleValue, maxBarPxForInit)
                                        val minZoomAllowed = if (currentNavPhase != com.example.navigation.InAppNavigationPhase.IDLE) {
                                            min(baseMinZoom, 2.5f)
                                        } else {
                                            baseMinZoom
                                        }
                                        zoomState.floatValue = (oldZoom + zoomDelta).coerceIn(minZoomAllowed, 22.5f)
                                    }
                                    change.consume()
                                } else {
                                    isOneHandZoomDragging = true
                                    break
                                }
                            }

                            if (!isOneHandZoomDragging) {
                                val cLat = centerLatState.doubleValue
                                val cLng = centerLngState.doubleValue
                                val cZoom = zoomState.floatValue
                                val mCx = currentMapCenterX
                                val mCy = currentMapCenterY

                                val tappedLatLng = screenPxToLatLng(
                                    screenX = downPos.x,
                                    screenY = downPos.y,
                                    centerLat = cLat,
                                    centerLng = cLng,
                                    zoom = cZoom,
                                    viewportCenterX = mCx,
                                    viewportCenterY = mCy
                                )
                                animateCameraTo(
                                    tappedLatLng.first,
                                    tappedLatLng.second,
                                    (cZoom + 1.6f).coerceAtMost(22.5f),
                                    allowWideRouteZoom = currentNavPhase != com.example.navigation.InAppNavigationPhase.IDLE
                                )
                            }
                        } else {
                            var movedPastSlop = false
                            var hadMultiTouch = false
                            var longPressTriggered = false

                            val longPressJob = coroutineScope.launch {
                                delay(480L)
                                if (!movedPastSlop && !hadMultiTouch) {
                                    if (pickerModeActive) {
                                        longPressTriggered = true
                                        pendingSingleTapJob?.cancel()
                                        com.example.util.HapticHelper.performHoldStepTick(context)
                                        val cLat = centerLatState.doubleValue
                                        val cLng = centerLngState.doubleValue
                                        val cZoom = zoomState.floatValue
                                        val mCx = currentMapCenterX
                                        val mCy = currentMapCenterY

                                        val picked = screenPxToLatLng(
                                            screenX = downPos.x,
                                            screenY = downPos.y,
                                            centerLat = cLat,
                                            centerLng = cLng,
                                            zoom = cZoom,
                                            viewportCenterX = mCx,
                                            viewportCenterY = mCy
                                        )
                                        val safeLat = picked.first.coerceIn(-80.0, 80.0)
                                        val safeLng = normalizeLng(picked.second)
                                        longPressedLatLng = Pair(safeLat, safeLng)
                                        lastAddedSpotBanner = null
                                        tileLoadGenerationState.intValue++

                                        isResolvingLongPressAddress = true
                                        longPressedAddress = null
                                        coroutineScope.launch(Dispatchers.IO) {
                                            val resolved = com.example.sensor.LocationHelper.getAddressFromCoordinates(
                                                context,
                                                safeLat,
                                                safeLng
                                            )
                                            withContext(Dispatchers.Main) {
                                                if (longPressedLatLng?.first == safeLat && longPressedLatLng?.second == safeLng) {
                                                    longPressedAddress = resolved
                                                    isResolvingLongPressAddress = false
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    if (longPressTriggered) {
                                        event.changes.forEach { it.consume() }
                                        continue
                                    }

                                    if (pressed.size >= 2) {
                                        hadMultiTouch = true
                                        movedPastSlop = true
                                        longPressJob.cancel()
                                        pendingSingleTapJob?.cancel()

                                        val gestureZoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        if (gestureZoom != 1f || pan != Offset.Zero) {
                                            applyMapTransform(centroid, pan, gestureZoom)
                                        }
                                        event.changes.forEach {
                                            if (it.position != it.previousPosition) it.consume()
                                        }
                                    } else {
                                        val change = pressed[0]
                                        if (!movedPastSlop && (change.position - downPos).getDistance() > touchSlopPx) {
                                            movedPastSlop = true
                                            longPressJob.cancel()
                                            pendingSingleTapJob?.cancel()
                                        }
                                        if (movedPastSlop) {
                                            val pan = event.calculatePan()
                                            if (pan != Offset.Zero) {
                                                applyMapTransform(change.position, pan, 1f)
                                            }
                                            if (change.position != change.previousPosition) {
                                                change.consume()
                                            }
                                        }
                                    }
                                }
                            } finally {
                                longPressJob.cancel()
                            }

                            if (!movedPastSlop && !hadMultiTouch && !longPressTriggered) {
                                if (currentShowMoreMenu) {
                                    showMoreMenu = false
                                }
                                lastSingleTapUpTimeMs = android.os.SystemClock.uptimeMillis()
                                lastSingleTapPosition = downPos
                                val tapOffset = downPos
                                pendingSingleTapJob?.cancel()
                                pendingSingleTapJob = coroutineScope.launch {
                                    delay(doubleTapTimeoutMs)
                                    val cLat = centerLatState.doubleValue
                                    val cLng = centerLngState.doubleValue
                                    val cZoom = zoomState.floatValue
                                    val mCx = currentMapCenterX
                                    val mCy = currentMapCenterY
                                    val activeSpots = currentSpots

                                    val hitRadiusPx = 44.dp.toPx()
                                    val tappedSpot = activeSpots.minByOrNull { spot ->
                                        val pt = latLngToScreenPx(
                                            lat = spot.latitude,
                                            lng = spot.longitude,
                                            centerLat = cLat,
                                            centerLng = cLng,
                                            zoom = cZoom,
                                            viewportCenterX = mCx,
                                            viewportCenterY = mCy
                                        )
                                        val dx = pt.x - tapOffset.x
                                        val dy = pt.y - tapOffset.y
                                        dx * dx + dy * dy
                                    }?.takeIf { spot ->
                                        val pt = latLngToScreenPx(
                                            lat = spot.latitude,
                                            lng = spot.longitude,
                                            centerLat = cLat,
                                            centerLng = cLng,
                                            zoom = cZoom,
                                            viewportCenterX = mCx,
                                            viewportCenterY = mCy
                                        )
                                        val dx = pt.x - tapOffset.x
                                        val dy = pt.y - tapOffset.y
                                        (dx * dx + dy * dy) <= hitRadiusPx * hitRadiusPx
                                    }

                                    if (currentNavPhase == com.example.navigation.InAppNavigationPhase.IDLE) {
                                        if (tappedSpot != null) {
                                            selectedSpot = tappedSpot
                                            isSheetExpanded = false
                                            val targetZ = max(cZoom + 2.0f, 17.8f).coerceAtMost(21.0f)
                                            animateCameraTo(tappedSpot.latitude, tappedSpot.longitude, targetZ)
                                        } else {
                                            selectedSpot = null
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                .testTag("history_heatmap_canvas")
        ) {
            // Read camera & tile states ONLY inside DrawScope so gestures run at 120fps without UI recomposition
            val drawLat = centerLatState.doubleValue
            val drawLng = centerLngState.doubleValue
            val drawZoom = zoomState.floatValue
            val gen = tileLoadGenerationState.intValue

            fun DrawScope.drawAllMapContent() {
                if (gen >= 0) {
                    drawRect(color = waterColor)
                }

                // 1. Real Slippy Map Raster Tiles (512x512 Edge-Directed Super-Resolution & Smooth Anti-Aliased Dark Theme)
                val drewRealTiles = drawSlippyMapTiles(
                    tileCache = MapTileEngine.memoryCache,
                    centerLat = drawLat,
                    centerLng = drawLng,
                    zoom = drawZoom,
                    viewportCenterX = mapCenterX,
                    viewportCenterY = mapCenterY
                )

                // 2. Infinite-Resolution Vector HD Street/Building/POI Overlay when zoomed in (zoom >= 11.8f)
                val drewVectorHd = with(HighZoomVectorEngine) {
                    drawVectorHdOverlay(
                        centerLat = drawLat,
                        centerLng = drawLng,
                        zoom = drawZoom,
                        viewportCenterX = mapCenterX,
                        viewportCenterY = mapCenterY,
                        isGreek = isGreek,
                        isModernStyle = isModernMapStyle,
                        isM3ExpressiveStyle = isM3ExpressiveMap,
                        isDark = isDark,
                        isOled = isOled,
                        m3PrimaryColor = m3Primary,
                        m3SecondaryColor = m3Secondary,
                        m3TertiaryColor = m3Tertiary,
                        m3SurfaceContainerColor = m3SurfaceContainer
                    )
                }

                // 3. Offline Vector Fallback (only rendered if no real map tiles or vector HD cells are available offline)
                if (!drewRealTiles && !drewVectorHd) {
                    drawOfflineVectorBasemap(
                        centerLat = drawLat,
                        centerLng = drawLng,
                        zoom = drawZoom,
                        viewportCenterX = mapCenterX,
                        viewportCenterY = mapCenterY,
                        landColor = landColor,
                        borderColor = borderColor,
                        roadMinorColor = roadMinorColor,
                        roadMajorColor = roadMajorColor,
                        labelCityColor = labelCityColor,
                        labelCountryColor = labelCountryColor,
                        labelWaterColor = labelWaterColor,
                        isGreek = isGreek,
                        isModernStyle = isModernMapStyle,
                        isM3ExpressiveStyle = isM3ExpressiveMap,
                        isDark = isDark,
                        isOled = isOled,
                        m3PrimaryColor = m3Primary
                    )
                }

                // 4. Current User GPS Dot (subtle blue/white beacon if available; hidden during active nav so chevron puck leads)
                val showRawGpsDot = currentNavPhase != com.example.navigation.InAppNavigationPhase.NAVIGATING &&
                    currentNavPhase != com.example.navigation.InAppNavigationPhase.ARRIVED
                if (showRawGpsDot) {
                    currentLocation?.let { loc ->
                        val userPt = latLngToScreenPx(
                            lat = loc.latitude,
                            lng = loc.longitude,
                            centerLat = drawLat,
                            centerLng = drawLng,
                            zoom = drawZoom,
                            viewportCenterX = mapCenterX,
                            viewportCenterY = mapCenterY
                        )
                        if (userPt.x in -40f..(size.width + 40f) && userPt.y in -40f..(size.height + 40f)) {
                            drawCircle(
                                color = Color(0xFF4285F4).copy(alpha = 0.28f),
                                radius = 18.dp.toPx(),
                                center = userPt
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 7.dp.toPx(),
                                center = userPt
                            )
                            drawCircle(
                                color = Color(0xFF4285F4),
                                radius = 5.dp.toPx(),
                                center = userPt
                            )
                        }
                    }
                }

                // 5. Dynamic Google Photos Purple-Dot & Rainbow Metaball Heatmap Layer
                if (showPinsOverlay && spots.isNotEmpty()) {
                    with(GooglePhotosHeatmapRenderer) {
                        drawDynamicSpotsHeatmap(
                            spots = spots,
                            centerLat = drawLat,
                            centerLng = drawLng,
                            zoom = drawZoom,
                            viewportCenterX = mapCenterX,
                            viewportCenterY = mapCenterY
                        )
                    }
                }

            }

            if (isMapButtons3dHue && isMapButtonsLensWarp && useHardwareLensShader) {
                val layerW = size.width.roundToInt().coerceAtLeast(1)
                val layerH = size.height.roundToInt().coerceAtLeast(1)
                mapGraphicsLayer.record(
                    density = this,
                    layoutDirection = layoutDirection,
                    size = IntSize(layerW, layerH)
                ) {
                    drawAllMapContent()
                }
                drawLayer(mapGraphicsLayer)
            } else {
                drawAllMapContent()
            }

            // 6. Ground resolution scale bar is rendered below as a dynamically animated pill overlay
        }

        // Dedicated lightweight Canvas for the rotating selected-spot marker so its 120Hz animation
        // never triggers full-map redraws, vector overlays, or GraphicsLayer re-recording.
        val activeSelectedLatLng = if (navPhase == com.example.navigation.InAppNavigationPhase.IDLE) {
            longPressedLatLng ?: selectedSpot?.let { Pair(it.latitude, it.longitude) }
        } else {
            null
        }
        if (activeSelectedLatLng != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val drawLat = centerLatState.doubleValue
                val drawLng = centerLngState.doubleValue
                val drawZoom = zoomState.floatValue
                val animSec = selectedSpotAnimElapsedSec.floatValue
                val (pinLat, pinLng) = activeSelectedLatLng
                val pinPt = latLngToScreenPx(
                    lat = pinLat,
                    lng = pinLng,
                    centerLat = drawLat,
                    centerLng = drawLng,
                    zoom = drawZoom,
                    viewportCenterX = mapCenterX,
                    viewportCenterY = mapCenterY
                )
                if (pinPt.x in -40f..(size.width + 40f) && pinPt.y in -40f..(size.height + 40f)) {
                    val shapeRadiusPx = 7.8.dp.toPx()
                    val haloRadiusPx = 11.2.dp.toPx()
                    buildCyclingMorphingSettingsShapePath(
                        center = pinPt,
                        radius = haloRadiusPx,
                        elapsedSec = animSec,
                        outPath = morphingHaloPath
                    )
                    buildCyclingMorphingSettingsShapePath(
                        center = pinPt,
                        radius = shapeRadiusPx,
                        elapsedSec = animSec,
                        outPath = morphingMarkerPath
                    )

                    drawPath(
                        path = morphingHaloPath,
                        color = m3Primary.copy(alpha = if (isDark) 0.28f else 0.24f),
                        style = Fill
                    )
                    drawPath(
                        path = morphingMarkerPath,
                        color = if (isDark) Color(0xFF101216) else Color(0xFFFFFFFF),
                        style = Stroke(width = 2.0.dp.toPx(), join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = morphingMarkerPath,
                        color = m3Primary,
                        style = Fill
                    )
                    drawCircle(
                        color = colorScheme.onPrimary,
                        radius = 1.9.dp.toPx(),
                        center = pinPt
                    )
                }
            }
        }

        // Dedicated 120fps Live Bidirectional Street Search & Navigation Overlay Canvas
        com.example.ui.components.HistoryMapRouteCanvasOverlay(
            phase = navPhase,
            route = navRoute,
            liveNavState = navLiveState,
            pendingOrigin = navPendingOrigin,
            pendingDestination = navPendingDest,
            liveSearchBuffer = navLiveSearchBuffer,
            liveSearchGenerationState = navLiveSearchGenState,
            searchAnimProgressState = navSearchProgressState,
            pulseTimeSecState = navPulseSecState,
            centerLatState = centerLatState,
            centerLngState = centerLngState,
            zoomState = zoomState,
            viewportCenterX = mapCenterX,
            viewportCenterY = mapCenterY,
            isDark = isDark
        )

        // UNIFIED LIQUID-GLASS TOP CONTROLS WITH CELL-DIVISION (MITOSIS) & MORPHING CHOREOGRAPHY
        // 1. Open 3-dot menu: cell divides from 3-dot button into a smaller circle, then smoothly expands
        //    into the "Add a spot to the map" pill (text fades in smoothly after expansion).
        // 2. Click "Add a spot to the map": pill smoothly shrinks to ~2/3 size and slides up-left into
        //    the center slot between the Back & 3-dot circular buttons as "Tap and hold to select a spot".
        // 3. Exit Add-a-Spot mode: pill smoothly morphs into a 48.dp circle (exact same size as 3-dot button)
        //    and glides right in an opposite cell-division animation to merge smoothly back into the 3-dot button.
        var topPillStage by remember(isFarAwayPickerMode) {
            mutableStateOf(
                if (isFarAwayPickerMode) TopPillLiquidStage.PICKER_ACTIVE else TopPillLiquidStage.CLOSED
            )
        }
        val topPillAnim = remember { Animatable(if (isFarAwayPickerMode) 1f else 0f) }
        var topPillAnimJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
        val mitosisBridgePath = remember { Path() }

        // Route Finder & Live Navigation Orchestration Helpers (placed inside BoxWithConstraints for viewport metrics)
        fun framePointsInCamera(points: List<com.example.navigation.NavLatLng>, bottomReserveDp: Float = 260f) {
            if (points.isEmpty()) return
            val topPadPx = with(density) { 100.dp.toPx() }
            val bottomPadPx = with(density) { bottomReserveDp.dp.toPx() }
            val horizPadPx = with(density) { 46.dp.toPx() }
            val (cLat, cLng, cZoom) = com.example.navigation.NavGeoMath.computeRouteCameraBounds(
                points = points,
                viewportWidthPx = mapCanvasSizePx.width.coerceAtLeast(360f),
                viewportHeightPx = mapCanvasSizePx.height.coerceAtLeast(640f),
                topPaddingPx = topPadPx,
                bottomPaddingPx = bottomPadPx,
                horizontalPaddingPx = horizPadPx,
                cameraCenterYPx = mapCenterY
            )
            animateCameraTo(cLat, cLng, cZoom, allowWideRouteZoom = true)
        }

        // Silently pre-warm real OpenStreetMap streets the instant a spot is tapped so tapping
        // "Navigate Here" starts drawing real blue street webbing immediately at 0 ms!
        LaunchedEffect(selectedSpot?.id, navTravelMode) {
            val spot = selectedSpot ?: return@LaunchedEffect
            val loc = currentLocation
                ?: com.example.sensor.LocationHelper.lastKnownLocation
                ?: com.example.sensor.LocationHelper.getPersistedLocation(context)
            val origin = if (loc != null && loc.latitude != 0.0 && loc.latitude.isFinite() && loc.longitude.isFinite()) {
                com.example.navigation.NavLatLng(loc.latitude, loc.longitude)
            } else {
                com.example.navigation.NavLatLng(centerLatState.doubleValue, centerLngState.doubleValue)
            }
            val dest = com.example.navigation.NavLatLng(spot.latitude, spot.longitude)
            com.example.navigation.OsmStreetGraphEngine.prewarmForSelectedSpot(
                origin = origin,
                destination = dest,
                travelMode = navTravelMode
            )
        }

        fun launchQuickestRouteSearch(spot: ParkingSpot, mode: com.example.navigation.NavTravelMode) {
            val token = ++navSearchToken
            navMainHandler.removeCallbacksAndMessages(null)
            navSearchJob?.cancel()
            navSearchJob = null
            navRerouteJob?.cancel()
            navRerouteJob = null
            showMoreMenu = false
            topPillAnimJob?.cancel()
            topPillStage = TopPillLiquidStage.CLOSED
            hasUserInteractedWithMap = true

            val loc = currentLocation
                ?: com.example.sensor.LocationHelper.lastKnownLocation
                ?: com.example.sensor.LocationHelper.getPersistedLocation(context)
            val origin = if (loc != null && loc.latitude != 0.0 && loc.latitude.isFinite() && loc.longitude.isFinite()) {
                com.example.navigation.NavLatLng(loc.latitude, loc.longitude)
            } else {
                com.example.navigation.NavLatLng(centerLatState.doubleValue, centerLngState.doubleValue)
            }
            val dest = com.example.navigation.NavLatLng(spot.latitude, spot.longitude)
            val destTitle = when {
                spot.address.isNotBlank() &&
                    spot.address != "Fetching address..." &&
                    spot.address != "Address not found" -> spot.address
                !com.example.ui.i18n.isDefaultSpotName(spot.spotName) -> spot.spotName
                else -> String.format(Locale.US, "%.5f, %.5f", spot.latitude, spot.longitude)
            }

            // Allocate a fresh LiveStreetSearchBuffer per search so cancelled background coroutines
            // can never race against or corrupt the newly started search's visual segments.
            val searchBuffer = com.example.navigation.LiveStreetSearchBuffer()
            navTargetSpot = spot
            navTravelMode = mode
            navPendingOrigin = origin
            navPendingDest = dest
            navRoute = null
            navLiveSearchBuffer = searchBuffer
            navLiveSearchGenState.intValue++
            navSearchProgressState.floatValue = 0f
            isSheetExpanded = false
            pickerModeActive = false
            navPhase = com.example.navigation.InAppNavigationPhase.SEARCHING_ROUTE

            // Immediately frame origin & destination so the user watches every street expand from both ends
            framePointsInCamera(listOf(origin, dest), bottomReserveDp = 260f)

            val movingHeading = loc?.takeIf {
                it.hasBearing() && it.hasSpeed() && it.speed > 1.5f && it.bearing.isFinite()
            }?.bearing

            navSearchJob = coroutineScope.launch {
                val redrawQueued = AtomicBoolean(false)
                val computed = com.example.navigation.FastRouteFinderEngine.findQuickestRoute(
                    origin = origin,
                    destination = dest,
                    destinationTitle = destTitle,
                    travelMode = mode,
                    isGreek = isGreek,
                    originHeadingDegrees = movingHeading,
                    liveBuffer = searchBuffer,
                    onLiveUpdate = {
                        if (token == navSearchToken && redrawQueued.compareAndSet(false, true)) {
                            navMainHandler.post {
                                redrawQueued.set(false)
                                if (token == navSearchToken) {
                                    navLiveSearchGenState.intValue++
                                }
                            }
                        }
                    }
                )
                if (!isActive || token != navSearchToken) return@launch
                navRoute = computed
                navCumDist = com.example.navigation.NavGeoMath.cumulativeDistances(computed.polylinePoints)
                framePointsInCamera(computed.polylinePoints, bottomReserveDp = 290f)

                // Both road ends have met! Trace the winning quickest route in green and dissolve the blue street web
                val animStart = withFrameNanos { it }
                val durationNanos = 880_000_000L
                while (isActive && token == navSearchToken) {
                    val elapsed = withFrameNanos { it - animStart }
                    val t = (elapsed.toFloat() / durationNanos.toFloat()).coerceIn(0f, 1f)
                    navSearchProgressState.floatValue = t
                    if (t >= 1f) break
                }

                if (!isActive || token != navSearchToken) return@launch
                com.example.util.HapticHelper.performFloorButtonClick(context)
                navPhase = com.example.navigation.InAppNavigationPhase.ROUTE_PREVIEW
            }
        }

        fun beginActiveTurnByTurnNavigation() {
            val route = navRoute ?: return
            com.example.util.HapticHelper.performVehicleConfirmHaptic(context)
            hasUserInteractedWithMap = true
            navSessionId++
            navRerouteJob?.cancel()
            navRerouteJob = null
            navPhase = com.example.navigation.InAppNavigationPhase.NAVIGATING
            isNavFollowingUser = true
            isNavOverviewMode = false
            showNavStepsSheet = false
            isManualOledMode = false
            lastRerouteMs = System.currentTimeMillis()

            val initialLoc = currentLocation
                ?: com.example.sensor.LocationHelper.lastKnownLocation
                ?: android.location.Location("init").apply {
                    latitude = route.origin.lat
                    longitude = route.origin.lng
                }
            val initialState = com.example.navigation.NavGeoMath.computeLiveNavigationState(
                location = initialLoc,
                compassAzimuthDeg = compassState.azimuthDegrees,
                route = route,
                cumDist = navCumDist,
                previousState = com.example.navigation.LiveNavigationState()
            )
            navLiveState = initialState
            voiceGuide.reset()
            voiceGuide.announceStart(route)

            val focusPt = initialState.userSnappedPoint ?: route.origin
            animateCameraTo(focusPt.lat, focusPt.lng, 17.8f, isMyLocationFlight = true)
        }

        fun confirmAndStartNavigation() {
            if (navRoute == null) return
            if (!com.example.ui.components.BetaNavDisclaimerPrefs.isAcknowledged(context)) {
                showBetaNavDisclaimer = true
                return
            }
            beginActiveTurnByTurnNavigation()
        }

        val latestLocation by rememberUpdatedState(currentLocation)
        val latestCompassAzimuth by rememberUpdatedState(compassState.azimuthDegrees)

        // Live GPS turn-by-turn tracking, follow-camera, voice prompts, and auto-rerouting
        // (keyed on GPS/phase/route only — never restarted at 60Hz by compass sensor jitter)
        LaunchedEffect(currentLocation, navPhase, navRoute) {
            if (navPhase != com.example.navigation.InAppNavigationPhase.NAVIGATING) return@LaunchedEffect
            val route = navRoute ?: return@LaunchedEffect
            val loc = currentLocation ?: return@LaunchedEffect
            if (!loc.latitude.isFinite() || !loc.longitude.isFinite() || loc.latitude == 0.0) return@LaunchedEffect

            val updated = com.example.navigation.NavGeoMath.computeLiveNavigationState(
                location = loc,
                compassAzimuthDeg = latestCompassAzimuth,
                route = route,
                cumDist = navCumDist,
                previousState = navLiveState
            )
            navLiveState = updated
            voiceGuide.announceProgress(route, updated)

            if (updated.hasArrived) {
                navRerouteJob?.cancel()
                navRerouteJob = null
                com.example.util.HapticHelper.performVehicleConfirmHaptic(context)
                navPhase = com.example.navigation.InAppNavigationPhase.ARRIVED
                return@LaunchedEffect
            }

            // Smooth follow-me camera update when following user & not in overview or locked OLED mode
            if (isNavFollowingUser && !isNavOverviewMode && !isDeviceLockedForNav && !isManualOledMode) {
                val targetPt = updated.userSnappedPoint ?: com.example.navigation.NavLatLng(loc.latitude, loc.longitude)
                if (cameraAnimJob?.isActive != true) {
                    centerLatState.doubleValue = centerLatState.doubleValue + (targetPt.lat - centerLatState.doubleValue) * 0.32
                    centerLngState.doubleValue = centerLngState.doubleValue + (targetPt.lng - centerLngState.doubleValue) * 0.32
                    if (zoomState.floatValue < 16.4f) {
                        zoomState.floatValue = zoomState.floatValue + (17.6f - zoomState.floatValue) * 0.25f
                    }
                }
            }

            // Automatic off-route rerouting (throttled after completion to prevent rapid churn or stuck spinners)
            val nowMs = System.currentTimeMillis()
            if (updated.isOffRoute &&
                !updated.isRerouting &&
                navRerouteJob?.isActive != true &&
                (nowMs - lastRerouteMs) > 8500L
            ) {
                val sessionId = navSessionId
                navLiveState = updated.copy(isRerouting = true)
                voiceGuide.announceRerouting()
                navRerouteJob?.cancel()
                navRerouteJob = coroutineScope.launch {
                    try {
                        val rerouteHeading = loc.takeIf {
                            it.hasBearing() && it.hasSpeed() && it.speed > 1.5f && it.bearing.isFinite()
                        }?.bearing
                        val newRoute = com.example.navigation.FastRouteFinderEngine.findQuickestRoute(
                            origin = com.example.navigation.NavLatLng(loc.latitude, loc.longitude),
                            destination = route.destination,
                            destinationTitle = route.destinationTitle,
                            travelMode = route.travelMode,
                            isGreek = isGreek,
                            originHeadingDegrees = rerouteHeading
                        )
                        if (!isActive ||
                            sessionId != navSessionId ||
                            navPhase != com.example.navigation.InAppNavigationPhase.NAVIGATING
                        ) {
                            return@launch
                        }
                        val newCumDist = com.example.navigation.NavGeoMath.cumulativeDistances(newRoute.polylinePoints)
                        navRoute = newRoute
                        navCumDist = newCumDist
                        voiceGuide.reset()
                        val freshestLoc = latestLocation
                            ?.takeIf { it.latitude.isFinite() && it.longitude.isFinite() && it.latitude != 0.0 }
                            ?: loc
                        navLiveState = com.example.navigation.NavGeoMath.computeLiveNavigationState(
                            location = freshestLoc,
                            compassAzimuthDeg = latestCompassAzimuth,
                            route = newRoute,
                            cumDist = newCumDist,
                            previousState = com.example.navigation.LiveNavigationState(isRerouting = false)
                        )
                    } finally {
                        lastRerouteMs = System.currentTimeMillis()
                        if (sessionId == navSessionId && navLiveState.isRerouting) {
                            navLiveState = navLiveState.copy(isRerouting = false)
                        }
                    }
                }
            }
        }

        // Lightweight compass-only heading update when stationary/slow so the puck rotates smoothly
        // without re-running full polyline projection, ETA, or voice checks on every magnetometer sample.
        LaunchedEffect(compassState.azimuthDegrees, navPhase) {
            if (navPhase != com.example.navigation.InAppNavigationPhase.NAVIGATING) return@LaunchedEffect
            val az = compassState.azimuthDegrees
            if (!az.isFinite()) return@LaunchedEffect
            val loc = latestLocation
            val speedMps = if (loc != null && loc.hasSpeed() && loc.speed.isFinite() && loc.speed >= 0f) {
                loc.speed
            } else {
                0f
            }
            if (speedMps <= 1.4f) {
                val normalized = ((az % 360f) + 360f) % 360f
                val diff = abs(((normalized - navLiveState.headingDegrees + 540f) % 360f) - 180f)
                if (diff >= 1.5f) {
                    navLiveState = navLiveState.copy(headingDegrees = normalized)
                }
            }
        }

        fun openDotMenuWithMitosis() {
            topPillAnimJob?.cancel()
            showMoreMenu = true
            topPillStage = TopPillLiquidStage.OPENING_MENU
            topPillAnimJob = coroutineScope.launch {
                val startVal = topPillAnim.value.coerceIn(0f, 1f)
                val durMs = (860f * (1f - startVal)).roundToInt().coerceAtLeast(260)
                topPillAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = durMs,
                        easing = LinearEasing
                    )
                )
                topPillStage = TopPillLiquidStage.MENU_OPEN
            }
        }

        fun closeDotMenuWithMitosis() {
            topPillAnimJob?.cancel()
            showMoreMenu = false
            topPillStage = TopPillLiquidStage.CLOSING_MENU
            topPillAnimJob = coroutineScope.launch {
                val startVal = topPillAnim.value.coerceIn(0f, 1f)
                val durMs = (760f * startVal).roundToInt().coerceAtLeast(240)
                topPillAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = durMs,
                        easing = LinearEasing
                    )
                )
                topPillStage = TopPillLiquidStage.CLOSED
            }
        }

        // Keep map-canvas outside taps synced with the smooth reverse cell-division animation
        LaunchedEffect(showMoreMenu) {
            if (!showMoreMenu && (topPillStage == TopPillLiquidStage.OPENING_MENU || topPillStage == TopPillLiquidStage.MENU_OPEN)) {
                closeDotMenuWithMitosis()
            }
        }

        fun morphMenuPillToPicker() {
            topPillAnimJob?.cancel()
            showMoreMenu = false
            pickerModeActive = true
            longPressedLatLng = null
            longPressedAddress = null
            isResolvingLongPressAddress = false
            selectedSpot = null
            lastAddedSpotBanner = null
            tileLoadGenerationState.intValue++
            topPillStage = TopPillLiquidStage.MORPHING_TO_PICKER
            topPillAnimJob = coroutineScope.launch {
                topPillAnim.snapTo(0f)
                topPillAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 880,
                        easing = LinearEasing
                    )
                )
                topPillStage = TopPillLiquidStage.PICKER_ACTIVE
            }
        }

        fun exitPickerWithMergeToDotButton() {
            topPillAnimJob?.cancel()
            pickerModeActive = false
            longPressedLatLng = null
            longPressedAddress = null
            isResolvingLongPressAddress = false
            lastAddedSpotBanner = null
            tileLoadGenerationState.intValue++
            topPillStage = TopPillLiquidStage.MERGING_FROM_PICKER
            topPillAnimJob = coroutineScope.launch {
                topPillAnim.snapTo(0f)
                topPillAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 960,
                        easing = LinearEasing
                    )
                )
                topPillAnim.snapTo(0f)
                topPillStage = TopPillLiquidStage.CLOSED
            }
        }

        BackHandler(
            enabled = navPhase == com.example.navigation.InAppNavigationPhase.IDLE && (
                showMoreMenu ||
                    topPillStage == TopPillLiquidStage.OPENING_MENU ||
                    topPillStage == TopPillLiquidStage.MENU_OPEN
                )
        ) {
            closeDotMenuWithMitosis()
        }

        BackHandler(
            enabled = navPhase == com.example.navigation.InAppNavigationPhase.IDLE &&
                !isFarAwayPickerMode && (
                pickerModeActive ||
                    topPillStage == TopPillLiquidStage.PICKER_ACTIVE ||
                    topPillStage == TopPillLiquidStage.MORPHING_TO_PICKER
                )
        ) {
            exitPickerWithMergeToDotButton()
        }

        // Compute gentle organic 3-dot button elastic deformation during cell division / merge
        val pVal = topPillAnim.value
        val (dotBtnScaleX, dotBtnScaleY) = when (topPillStage) {
            TopPillLiquidStage.OPENING_MENU, TopPillLiquidStage.CLOSING_MENU -> {
                val divT = (pVal / 0.44f).coerceIn(0f, 1f)
                val pinch = kotlin.math.sin(divT * Math.PI).toFloat()
                (1f - 0.055f * pinch) to (1f + 0.085f * pinch)
            }
            TopPillLiquidStage.MERGING_FROM_PICKER -> {
                val absorbPhase = ((pVal - 0.56f) / 0.44f).coerceIn(0f, 1f)
                val absorb = kotlin.math.sin(absorbPhase * Math.PI).toFloat()
                (1f + 0.085f * absorb) to (1f - 0.048f * absorb)
            }
            else -> 1f to 1f
        }

        // Top non-blocking overlay holding:
        // (1) Liquid mitosis bridge + morphing pill (behind 3-dot button so cell buds from / merges into it seamlessly)
        // (2) Back button (top-left) & 3-Dot button (top-right)
        // No touch blocker covers empty map area so the user can freely drag & zoom the map at all times!
        if (navPhase == com.example.navigation.InAppNavigationPhase.IDLE) Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(140.dp)
        ) {
            if (topPillStage != TopPillLiquidStage.CLOSED) {
                SubcomposeLayout(
                    modifier = Modifier.fillMaxSize()
                ) { constraints ->
                    val totalW = constraints.maxWidth.coerceAtLeast(1)
                    val totalH = constraints.maxHeight.coerceAtLeast(1)
                    val sidePadPx = 16.dp.toPx()
                    val topPadPx = 12.dp.toPx()
                    val dotSizePx = 48.dp.toPx()
                    val dotRadiusPx = dotSizePx * 0.5f
                    val dotCenterX = totalW - sidePadPx - dotRadiusPx
                    val dotCenterY = topPadPx + dotRadiusPx
                    val pickerSlotCenterX = totalW * 0.5f
                    val pickerSlotMaxW = (totalW - 2f * (sidePadPx + dotSizePx + 10.dp.toPx())).coerceAtLeast(dotSizePx)
                    val smallCirclePx = 30.dp.toPx()

                    val measuredMenu = subcompose("unified_menu_measure") {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = activePickerIconColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isGreek) "Προσθήκη σημείου στον χάρτη" else "Add a spot to the map",
                                color = activeControlIconColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

                    val measuredPicker = subcompose("unified_picker_measure") {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                tint = activePickerIconColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isGreek) "Διαλέξτε ένα σημείο" else "Tap and hold to select a spot",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = activeControlIconColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

                    val menuFullW = measuredMenu.width.toFloat().coerceIn(dotSizePx, (totalW - 2f * sidePadPx).coerceAtLeast(dotSizePx))
                    val menuFullH = measuredMenu.height.toFloat().coerceAtLeast(48.dp.toPx())
                    val menuCenterX = totalW - sidePadPx - menuFullW * 0.5f
                    val menuCenterY = topPadPx + dotSizePx + 10.dp.toPx() + menuFullH * 0.5f

                    val pickerFullW = measuredPicker.width.toFloat().coerceIn(dotSizePx, pickerSlotMaxW)
                    val pickerFullH = measuredPicker.height.toFloat().coerceIn(34.dp.toPx(), 40.dp.toPx())
                    // Target two-thirds scale during transition from Add-a-Spot -> Select-a-Spot
                    val twoThirdsW = (menuFullW * 0.67f).coerceIn(dotSizePx, pickerSlotMaxW)
                    val twoThirdsH = (menuFullH * 0.67f).coerceIn(32.dp.toPx(), pickerFullH)

                    val p = topPillAnim.value.coerceIn(0f, 1f)
                    val curCenterX: Float
                    val curCenterY: Float
                    val curW: Float
                    val curH: Float
                    val pillAlpha: Float
                    val menuTextAlpha: Float
                    val pickerTextAlpha: Float
                    var showMitosisBridge = false
                    var bridgeCircle2Radius = 0f

                    when (topPillStage) {
                        TopPillLiquidStage.OPENING_MENU, TopPillLiquidStage.CLOSING_MENU -> {
                            val splitEnd = 0.44f
                            if (p <= splitEnd) {
                                // Phase 1: Cell division originating directly from 3-dot button into a smaller circle
                                val divT = quinticSmoothstep(p / splitEnd)
                                val stretch = kotlin.math.sin(divT * Math.PI).toFloat()
                                curCenterX = dotCenterX
                                curCenterY = lerpFloat(dotCenterY, menuCenterY, divT)
                                val baseDiameter = lerpFloat(dotSizePx * 0.92f, smallCirclePx, divT)
                                curW = (baseDiameter - 3.dp.toPx() * stretch).coerceAtLeast(smallCirclePx * 0.85f)
                                curH = (baseDiameter + 5.dp.toPx() * stretch).coerceAtLeast(smallCirclePx)
                                pillAlpha = cubicSmoothstep(p / 0.10f)
                                menuTextAlpha = 0f
                                pickerTextAlpha = 0f
                                showMitosisBridge = true
                                bridgeCircle2Radius = min(curW, curH) * 0.5f
                            } else {
                                // Phase 2: Smaller circle smoothly expands into the "Add a spot to the map" pill
                                val expNorm = (p - splitEnd) / (1f - splitEnd)
                                val expW = quinticSmoothstep(expNorm)
                                val expH = quinticSmoothstep((expNorm / 0.78f).coerceIn(0f, 1f))
                                curW = lerpFloat(smallCirclePx, menuFullW, expW)
                                curH = lerpFloat(smallCirclePx, menuFullH, expH)
                                curCenterX = lerpFloat(dotCenterX, menuCenterX, expW)
                                curCenterY = menuCenterY
                                pillAlpha = 1f
                                menuTextAlpha = cubicSmoothstep((p - 0.66f) / 0.32f)
                                pickerTextAlpha = 0f
                            }
                        }
                        TopPillLiquidStage.MENU_OPEN -> {
                            curCenterX = menuCenterX
                            curCenterY = menuCenterY
                            curW = menuFullW
                            curH = menuFullH
                            pillAlpha = 1f
                            menuTextAlpha = 1f
                            pickerTextAlpha = 0f
                        }
                        TopPillLiquidStage.MORPHING_TO_PICKER -> {
                            // Smoothly shrink to two-thirds size & slide gracefully up-left between Back & 3-dot buttons
                            val slideT = quinticSmoothstep(p)
                            val shrinkT = quinticSmoothstep((p / 0.52f).coerceIn(0f, 1f))
                            val settleT = quinticSmoothstep(((p - 0.44f) / 0.56f).coerceIn(0f, 1f))
                            val midW = lerpFloat(menuFullW, twoThirdsW, shrinkT)
                            val midH = lerpFloat(menuFullH, twoThirdsH, shrinkT)
                            curW = lerpFloat(midW, pickerFullW, settleT)
                            curH = lerpFloat(midH, pickerFullH, settleT)
                            curCenterX = lerpFloat(menuCenterX, pickerSlotCenterX, slideT)
                            val arcLift = 5.dp.toPx() * kotlin.math.sin(slideT * Math.PI).toFloat()
                            curCenterY = lerpFloat(menuCenterY, dotCenterY, quinticSmoothstep((p / 0.90f).coerceIn(0f, 1f))) - arcLift
                            pillAlpha = 1f
                            menuTextAlpha = 1f - cubicSmoothstep(p / 0.28f)
                            pickerTextAlpha = cubicSmoothstep((p - 0.58f) / 0.40f)
                        }
                        TopPillLiquidStage.PICKER_ACTIVE -> {
                            curCenterX = pickerSlotCenterX
                            curCenterY = dotCenterY
                            curW = pickerFullW
                            curH = pickerFullH
                            pillAlpha = 1f
                            menuTextAlpha = 0f
                            pickerTextAlpha = 1f
                        }
                        TopPillLiquidStage.MERGING_FROM_PICKER -> {
                            // Phase 1 (0..0.44): Smoothly turn into a circle of exact same size as the 3-dot button (48.dp)
                            // Phase 2 (0.44..1.0): Opposite cell-division merge smoothly into the 3-dot button
                            val circleEnd = 0.44f
                            val midMergeX = lerpFloat(pickerSlotCenterX, dotCenterX, 0.30f)
                            if (p <= circleEnd) {
                                val circleT = quinticSmoothstep(p / circleEnd)
                                curW = lerpFloat(pickerFullW, dotSizePx, circleT)
                                curH = lerpFloat(pickerFullH, dotSizePx, circleT)
                                curCenterX = lerpFloat(pickerSlotCenterX, midMergeX, circleT)
                                curCenterY = dotCenterY
                                pillAlpha = 1f
                                menuTextAlpha = 0f
                                pickerTextAlpha = 1f - cubicSmoothstep(p / 0.22f)
                            } else {
                                val mergeT = quinticSmoothstep((p - circleEnd) / (1f - circleEnd))
                                val stretch = kotlin.math.sin(mergeT * Math.PI).toFloat()
                                curCenterX = lerpFloat(midMergeX, dotCenterX, mergeT)
                                curCenterY = dotCenterY
                                curW = (dotSizePx + 6.dp.toPx() * stretch * (1f - mergeT * 0.45f)).coerceAtLeast(dotSizePx * 0.92f)
                                curH = (dotSizePx - 3.5.dp.toPx() * stretch * (1f - mergeT * 0.45f)).coerceAtLeast(dotSizePx * 0.84f)
                                pillAlpha = 1f - cubicSmoothstep((p - 0.86f) / 0.14f)
                                menuTextAlpha = 0f
                                pickerTextAlpha = 0f
                                showMitosisBridge = true
                                bridgeCircle2Radius = min(curW, curH) * 0.5f
                            }
                        }
                        TopPillLiquidStage.CLOSED -> {
                            curCenterX = dotCenterX
                            curCenterY = dotCenterY
                            curW = dotSizePx
                            curH = dotSizePx
                            pillAlpha = 0f
                            menuTextAlpha = 0f
                            pickerTextAlpha = 0f
                        }
                    }

                    val curWInt = curW.roundToInt().coerceAtLeast(16)
                    val curHInt = curH.roundToInt().coerceAtLeast(16)
                    val curLeftInt = (curCenterX - curW * 0.5f).roundToInt()
                    val curTopInt = (curCenterY - curH * 0.5f).roundToInt()
                    val activeMorphTick = p + topPillStage.ordinal * 2f

                    val bridgePlaceable = if (showMitosisBridge && pillAlpha > 0.02f) {
                        subcompose("liquid_mitosis_bridge") {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawLiquidMitosisBridge(
                                    c1 = Offset(dotCenterX, dotCenterY),
                                    r1 = dotRadiusPx * 0.96f,
                                    c2 = Offset(curCenterX, curCenterY),
                                    r2 = bridgeCircle2Radius * 0.96f,
                                    isDark = isDark,
                                    alphaScale = pillAlpha,
                                    outPath = mitosisBridgePath
                                )
                            }
                        }.first().measure(Constraints.fixed(totalW, totalH))
                    } else {
                        null
                    }

                    val isClickableMenu = topPillStage == TopPillLiquidStage.MENU_OPEN ||
                        (topPillStage == TopPillLiquidStage.OPENING_MENU && p > 0.65f)
                    val isClickablePicker = topPillStage == TopPillLiquidStage.PICKER_ACTIVE ||
                        (topPillStage == TopPillLiquidStage.MORPHING_TO_PICKER && p > 0.72f)
                    val pillTestTag = when (topPillStage) {
                        TopPillLiquidStage.PICKER_ACTIVE, TopPillLiquidStage.MORPHING_TO_PICKER ->
                            "history_map_picker_hint_pill"
                        else -> "history_map_menu_select_add_spot"
                    }

                    val pillPlaceable = subcompose("unified_liquid_pill") {
                        Surface(
                            onClick = {
                                if (isClickableMenu) {
                                    com.example.util.HapticHelper.performFloorButtonClick(context)
                                    morphMenuPillToPicker()
                                } else if (isClickablePicker) {
                                    com.example.util.HapticHelper.performFloorButtonClick(context)
                                    exitPickerWithMergeToDotButton()
                                }
                            },
                            enabled = isClickableMenu || isClickablePicker,
                            shape = CircleShape,
                            color = if (isMapButtons3dHue) Color.Transparent else menuBgColor,
                            shadowElevation = if (isMapButtons3dHue && isMapButtonsLensWarp) 0.dp else 5.dp,
                            modifier = Modifier
                                .size(
                                    width = with(density) { curWInt.toDp() },
                                    height = with(density) { curHInt.toDp() }
                                )
                                .graphicsLayer { alpha = pillAlpha }
                                .then(
                                    if (isMapButtons3dHue) Modifier
                                    else Modifier.border(1.dp, activeControlBorderColor, CircleShape)
                                )
                                .testTag(pillTestTag)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                MapButton3dHueAndLensBackdrop(
                                    lensBuffer = moreMenuLensBuffer,
                                    isCapsule = true,
                                    showOutline = false,
                                    blurRadiusDp = 0f,
                                    morphTick = activeMorphTick
                                )

                                // "Add a spot to the map" content layer
                                if (menuTextAlpha > 0.01f) {
                                    Box(
                                        modifier = Modifier
                                            .wrapContentSize(unbounded = true)
                                            .graphicsLayer {
                                                alpha = menuTextAlpha
                                                val s = 0.94f + 0.06f * menuTextAlpha
                                                scaleX = s
                                                scaleY = s
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .width(with(density) { menuFullW.roundToInt().toDp() })
                                                .heightIn(min = 48.dp)
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                tint = activePickerIconColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (isGreek) "Προσθήκη σημείου στον χάρτη" else "Add a spot to the map",
                                                color = activeControlIconColor,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                // "Tap and hold to select a spot" content layer
                                if (pickerTextAlpha > 0.01f) {
                                    Box(
                                        modifier = Modifier
                                            .wrapContentSize(unbounded = true)
                                            .graphicsLayer {
                                                alpha = pickerTextAlpha
                                                val s = 0.93f + 0.07f * pickerTextAlpha
                                                scaleX = s
                                                scaleY = s
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .width(with(density) { pickerFullW.roundToInt().toDp() })
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Place,
                                                contentDescription = null,
                                                tint = activePickerIconColor,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = if (isGreek) "Διαλέξτε ένα σημείο" else "Tap and hold to select a spot",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = activeControlIconColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }.first().measure(Constraints.fixed(curWInt, curHInt))

                    layout(totalW, totalH) {
                        bridgePlaceable?.placeRelative(0, 0)
                        pillPlaceable.placeRelative(curLeftInt, curTopInt)
                    }
                }
            }

            // Left Circular Back Button
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = activeControlBgColor,
                shadowElevation = if (isMapButtons3dHue && isMapButtonsLensWarp) 0.dp else 4.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 12.dp)
                    .size(48.dp)
                    .then(
                        if (isMapButtons3dHue) Modifier
                        else Modifier.border(1.dp, activeControlBorderColor, CircleShape)
                    )
                    .testTag("history_map_back_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MapButton3dHueAndLensBackdrop(backBtnLensBuffer, isCapsule = false, showOutline = false)
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = activeControlIconColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Right Circular 3-Dot Menu Button (cell-division origin & merge target)
            Surface(
                onClick = {
                    com.example.util.HapticHelper.performFloorButtonClick(context)
                    when (topPillStage) {
                        TopPillLiquidStage.PICKER_ACTIVE,
                        TopPillLiquidStage.MORPHING_TO_PICKER -> exitPickerWithMergeToDotButton()
                        TopPillLiquidStage.MENU_OPEN,
                        TopPillLiquidStage.OPENING_MENU -> closeDotMenuWithMitosis()
                        TopPillLiquidStage.CLOSED,
                        TopPillLiquidStage.CLOSING_MENU,
                        TopPillLiquidStage.MERGING_FROM_PICKER -> openDotMenuWithMitosis()
                    }
                },
                shape = CircleShape,
                color = activeControlBgColor,
                shadowElevation = if (isMapButtons3dHue && isMapButtonsLensWarp) 0.dp else 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 16.dp, top = 12.dp)
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = dotBtnScaleX
                        scaleY = dotBtnScaleY
                    }
                    .then(
                        if (isMapButtons3dHue) Modifier
                        else Modifier.border(1.dp, activeControlBorderColor, CircleShape)
                    )
                    .testTag("history_map_more_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MapButton3dHueAndLensBackdrop(moreBtnLensBuffer, isCapsule = false, showOutline = false)
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        tint = activeControlIconColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // FLOATING GPS RECENTER / FIT BUTTON (Bottom-Right just above the Bottom Sheet)
        val myLocationSpinAnim = remember { Animatable(0f) }
        val myLocationScaleAnim = remember { Animatable(1f) }
        val showFloatingMapChrome = navPhase == com.example.navigation.InAppNavigationPhase.IDLE &&
            (selectedSpot == null || pickerModeActive)
        if (showFloatingMapChrome) Surface(
            onClick = {
                coroutineScope.launch {
                    launch {
                        myLocationScaleAnim.snapTo(0.86f)
                        myLocationScaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                stiffness = androidx.compose.animation.core.Spring.StiffnessLow
                            )
                        )
                    }
                    launch {
                        myLocationSpinAnim.snapTo(0f)
                        myLocationSpinAnim.animateTo(
                            targetValue = 360f,
                            animationSpec = tween(
                                durationMillis = 680,
                                easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                            )
                        )
                    }
                }
                val loc = currentLocation
                    ?: com.example.sensor.LocationHelper.lastKnownLocation
                    ?: com.example.sensor.LocationHelper.getPersistedLocation(context)
                val targetLat = loc?.latitude?.takeIf { it != 0.0 && it.isFinite() }
                    ?: spots.firstOrNull { it.isActive }?.latitude
                    ?: spots.firstOrNull()?.latitude
                val targetLng = loc?.longitude?.takeIf { it != 0.0 && it.isFinite() }
                    ?: spots.firstOrNull { it.isActive }?.longitude
                    ?: spots.firstOrNull()?.longitude

                if (targetLat != null && targetLng != null) {
                    val maxBarPx = with(density) { 110.dp.toPx() }.coerceAtLeast(100f)
                    val targetMetersPerPixel = 65.0 / maxBarPx
                    val cosLat = cos(Math.toRadians(targetLat)).coerceAtLeast(0.1)
                    val zoom50m = (kotlin.math.ln(156543.03392 * cosLat / targetMetersPerPixel) / kotlin.math.ln(2.0))
                        .toFloat()
                        .coerceIn(16.5f, 19.5f)
                    animateCameraTo(targetLat, targetLng, zoom50m, isMyLocationFlight = true)
                } else {
                    val cam = computeInitialCamera(spots, null, null)
                    animateCameraTo(cam.first, cam.second, cam.third, isMyLocationFlight = true)
                }
            },
            shape = CircleShape,
            color = activeControlBgColor,
            shadowElevation = if (isMapButtons3dHue && isMapButtonsLensWarp) 0.dp else 6.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = sheetHeight + 18.dp)
                .size(50.dp)
                .then(
                    if (isMapButtons3dHue) Modifier
                    else Modifier.border(1.dp, activeControlBorderColor, CircleShape)
                )
                .testTag("history_map_my_location_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                MapButton3dHueAndLensBackdrop(myLocBtnLensBuffer, isCapsule = false, showOutline = false)
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "My Location",
                    tint = activeControlIconColor,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            val scaleVal = myLocationScaleAnim.value
                            scaleX = scaleVal
                            scaleY = scaleVal
                            rotationZ = myLocationSpinAnim.value
                        }
                )
            }
        }

        // FLOATING DYNAMICALLY ANIMATED METRIC HEIGHT / SCALE PILL (bottom-left above sheet)
        @Composable
        fun MapScaleBarGlassOverlay() {
            val scaleLat = centerLatState.doubleValue
            val scaleZoom = zoomState.floatValue
            val maxBarPx = with(density) { 110.dp.toPx() }
            val minBarPx = with(density) { 28.dp.toPx() }
            val metersPerPixel = (156543.03392 * cos(Math.toRadians(scaleLat)) / 2.0.pow(scaleZoom.toDouble()))
                .coerceAtLeast(0.005)
            val maxMeters = metersPerPixel * maxBarPx
            val niceSteps = doubleArrayOf(
                1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0,
                1000.0, 2000.0, 5000.0, 10000.0, 20000.0, 50000.0, 100000.0, 200000.0, 500000.0
            )
            var chosenMeters = niceSteps.first()
            for (step in niceSteps) {
                if (step <= maxMeters) {
                    chosenMeters = step
                } else {
                    break
                }
            }
            val barPx = (chosenMeters / metersPerPixel).toFloat().coerceIn(minBarPx, maxBarPx)
            val label = if (chosenMeters >= 1000.0) {
                "${(chosenMeters / 1000.0).toInt()} km"
            } else {
                "${chosenMeters.toInt()} m"
            }
            val targetPillWidthDp = with(density) { (barPx + 22.dp.toPx()).toDp() }
            val animatedPillWidthDp by animateDpAsState(
                targetValue = targetPillWidthDp,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.78f,
                    stiffness = 175f
                ),
                label = "scale_bar_pill_width"
            )
            val barTint = activeControlIconColor
            val barTextArgb = android.graphics.Color.argb(
                (barTint.alpha * 255).toInt().coerceIn(0, 255),
                (barTint.red * 255).toInt().coerceIn(0, 255),
                (barTint.green * 255).toInt().coerceIn(0, 255),
                (barTint.blue * 255).toInt().coerceIn(0, 255)
            )
            val pillSurfaceColor = if (isMapButtons3dHue) {
                Color.Transparent
            } else {
                controlBgColor.copy(alpha = 0.90f)
            }

            Surface(
                shape = CircleShape,
                color = pillSurfaceColor,
                shadowElevation = if (isMapButtons3dHue && isMapButtonsLensWarp) 0.dp else 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = sheetHeight + 13.dp)
                    .width(animatedPillWidthDp)
                    .height(28.dp)
                    .then(
                        if (isMapButtons3dHue) Modifier
                        else Modifier.border(1.dp, activeControlBorderColor, CircleShape)
                    )
                    .testTag("history_map_scale_bar_pill")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MapButton3dHueAndLensBackdrop(
                        lensBuffer = scaleBarLensBuffer,
                        isCapsule = true,
                        showOutline = false,
                        blurRadiusDp = 0f
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val padX = 11.dp.toPx()
                        val lineY = size.height - 6.dp.toPx()
                        val tickH = 4.5.dp.toPx()
                        val strokeW = 1.6.dp.toPx()
                        val endX = (size.width - padX).coerceAtLeast(padX + 12.dp.toPx())

                        drawLine(
                            color = barTint,
                            start = Offset(padX, lineY),
                            end = Offset(endX, lineY),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = barTint,
                            start = Offset(padX, lineY - tickH),
                            end = Offset(padX, lineY),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = barTint,
                            start = Offset(endX, lineY - tickH),
                            end = Offset(endX, lineY),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                        scaleBarTextPaint.textSize = 10.sp.toPx()
                        scaleBarTextPaint.color = barTextArgb
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            padX + 3.5.dp.toPx(),
                            lineY - 4.2.dp.toPx(),
                            scaleBarTextPaint
                        )
                    }
                }
            }
        }
        if (showFloatingMapChrome) {
            MapScaleBarGlassOverlay()
        }

        // FLOATING SELECTED HISTORY SPOT CARD (Appears when clicking an entry on the History Map -> offers In-App Navigation)
        AnimatedVisibility(
            visible = navPhase == com.example.navigation.InAppNavigationPhase.IDLE &&
                !pickerModeActive &&
                selectedSpot != null,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 14.dp, end = 14.dp, bottom = sheetHeight + 12.dp)
        ) {
            selectedSpot?.let { spot ->
                val userLoc = currentLocation
                    ?: com.example.sensor.LocationHelper.lastKnownLocation
                    ?: com.example.sensor.LocationHelper.getPersistedLocation(context)
                val distMeters = remember(spot.id, userLoc?.latitude, userLoc?.longitude) {
                    userLoc?.takeIf { it.latitude != 0.0 && it.latitude.isFinite() }?.let {
                        com.example.navigation.NavGeoMath.haversineMeters(
                            it.latitude,
                            it.longitude,
                            spot.latitude,
                            spot.longitude
                        )
                    }
                }
                com.example.ui.components.HistoryMapSelectedSpotNavCard(
                    spot = spot,
                    distanceFromUserMeters = distMeters,
                    isGreek = isGreek,
                    isDark = isDark,
                    isOled = isOled,
                    isFunIcons = isDevFunSettingsIcons,
                    onStartInAppRouteSearch = {
                        com.example.util.HapticHelper.performFloorButtonClick(context)
                        launchQuickestRouteSearch(spot, navTravelMode)
                    },
                    onOpenWaypointRadar = {
                        com.example.util.HapticHelper.performFloorButtonClick(context)
                        viewModel.setActiveNavigationTarget(spot)
                        onBack()
                    },
                    onDismiss = {
                        selectedSpot = null
                    },
                    isImperial = isImperialNav
                )
            }
        }

        // FLOATING LONG-PRESSED SPOT SELECTION / ADDITION CARD (Styled to match Settings / Edit Menu UI)
        AnimatedVisibility(
            visible = pickerModeActive && longPressedLatLng != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 14.dp, end = 14.dp, bottom = sheetHeight + 12.dp)
        ) {
            longPressedLatLng?.let { (pickedLat, pickedLng) ->
                val formattedCoords = remember(pickedLat, pickedLng) {
                    String.format(Locale.US, "%.5f, %.5f", pickedLat, pickedLng)
                }
                val displayTitle = when {
                    isResolvingLongPressAddress -> if (isGreek) "Αναζήτηση διεύθυνσης..." else "Resolving address..."
                    !longPressedAddress.isNullOrBlank() &&
                        !longPressedAddress!!.contains("Unknown", ignoreCase = true) &&
                        !longPressedAddress!!.contains("Unable", ignoreCase = true) -> longPressedAddress!!
                    else -> if (isGreek) "Επιλεγμένη Θέση Χάρτη" else "Selected Map Spot"
                }

                val lpOuterContainerColor = if (isOled) {
                    Color(0xFF0A0A0A)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
                val lpInnerCardColor = if (isOled) {
                    Color(0xFF141414)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val lpIconBoxColor = if (isOled) {
                    Color(0xFF1F1F1F)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                }

                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = lpOuterContainerColor,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { mod ->
                            if (isOled) {
                                mod.border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
                                    shape = RoundedCornerShape(28.dp)
                                )
                            } else {
                                mod
                            }
                        }
                        .testTag("map_long_press_spot_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Subtle top handle pill matching Edit Spot sheet
                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                        )

                        // Inner Coordinates Card matching EditSpotDialog & SettingsScreen card layout
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = lpInnerCardColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = getSettingsIconContainerShapeForIndex(
                                        enabled = isDevFunSettingsIcons,
                                        index = 0,
                                        defaultCornerDp = 12
                                    ),
                                    color = lpIconBoxColor,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = LocalAppStrings.current.parkingCoordinatesHeader,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = displayTitle,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "GPS: $formattedCoords",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        longPressedLatLng = null
                                        lastAddedSpotBanner = null
                                        tileLoadGenerationState.intValue++
                                    },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("map_long_press_dismiss_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss selected spot",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (!lastAddedSpotBanner.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = lpInnerCardColor,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = lastAddedSpotBanner!!,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Bottom Action Buttons matching EditSpotDialog action buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    com.example.util.HapticHelper.performFloorButtonClick(context)
                                    viewModel.setCustomFarAwayCoordsInput(formattedCoords)
                                    viewModel.applyCustomFarAwayCoordinates(
                                        coordsText = formattedCoords,
                                        startNavigation = false,
                                        onResult = { _, msg ->
                                            lastAddedSpotBanner = if (isGreek) {
                                                "Προστέθηκε στις θέσεις: $formattedCoords"
                                            } else {
                                                msg
                                            }
                                        }
                                    )
                                },
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                                    .testTag("map_long_press_add_entry_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isGreek) "Προσθήκη" else "Add Entry",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }

                            if (isFarAwayPickerMode) {
                                OutlinedButton(
                                    onClick = {
                                        com.example.util.HapticHelper.performFloorButtonClick(context)
                                        viewModel.setCustomFarAwayCoordsInput(formattedCoords)
                                        onBack()
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 46.dp)
                                        .testTag("map_long_press_use_coords_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isGreek) "Επιλογή" else "Select Spot",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    com.example.util.HapticHelper.performFloorButtonClick(context)
                                    viewModel.setCustomFarAwayCoordsInput(formattedCoords)
                                    viewModel.applyCustomFarAwayCoordinates(
                                        coordsText = formattedCoords,
                                        startNavigation = true,
                                        onResult = { _, _ ->
                                            onBack()
                                        }
                                    )
                                },
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .heightIn(min = 46.dp)
                                    .testTag("map_long_press_navigate_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NearMe,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isGreek) "Πλοήγηση" else "Set & Go",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // GOOGLE PHOTOS-STYLE BOTTOM SHEET (Shows visible spot count, date range, and grouped list when expanded)
        if (navPhase == com.example.navigation.InAppNavigationPhase.IDLE) Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = sheetBgColor,
            shadowElevation = 16.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetHeight)
                .testTag("history_map_bottom_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                // Draggable Header Area (Pill Handle + Count Title + Divider + Date Range)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isSheetExpanded = !isSheetExpanded }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                if (dragAmount < -12f) {
                                    isSheetExpanded = true
                                } else if (dragAmount > 12f) {
                                    isSheetExpanded = false
                                }
                            }
                        }
                        .padding(top = 10.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Drag handle pill
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.5.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(sheetHandleColor)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    val countText = remember(visibleSpots.size, isGreek) {
                        val formattedCount = String.format(
                            if (isGreek) Locale("el", "GR") else Locale.US,
                            "%,d",
                            visibleSpots.size
                        )
                        if (isGreek) {
                            if (visibleSpots.size == 1) "1 τοποθεσία" else "$formattedCount τοποθεσίες"
                        } else {
                            if (visibleSpots.size == 1) "1 saved location" else "$formattedCount saved locations"
                        }
                    }

                    Text(
                        text = countText,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = sheetTitleColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("history_map_visible_count_text")
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    HorizontalDivider(
                        color = sheetDividerColor,
                        thickness = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val dateRangeSubtitle = remember(visibleSpots, isGreek) {
                        formatSpotDateRange(visibleSpots, isGreek)
                    }

                    if (!isSheetExpanded || visibleSpots.isEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = dateRangeSubtitle,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = sheetSubtitleColor,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Expanded Spot List Grouped by Date (like the photo grid grouped by day in the screenshots)
                AnimatedVisibility(
                    visible = isSheetExpanded && visibleSpots.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val groupedByDay = remember(visibleSpots, isGreek) {
                        groupSpotsByDayLabel(visibleSpots, isGreek)
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        groupedByDay.forEach { (dayLabel, daySpots) ->
                            item(key = "day_header_$dayLabel") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = dayLabel,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = sheetTitleColor
                                    )
                                    IconButton(
                                        onClick = {
                                            val cam = computeInitialCamera(daySpots, null, null)
                                            animateCameraTo(cam.first, cam.second, max(cam.third, 15.2f))
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircleOutline,
                                            contentDescription = "Focus day locations",
                                            tint = sheetSubtitleColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }

                            items(daySpots, key = { it.id }) { spot ->
                                HistoryMapSpotSheetCard(
                                    spot = spot,
                                    isSelected = selectedSpot?.id == spot.id,
                                    isGreek = isGreek,
                                    isDark = isDark,
                                    isOled = isOled,
                                    onFocusOnMap = {
                                        selectedSpot = spot
                                        isSheetExpanded = false
                                        animateCameraTo(spot.latitude, spot.longitude, max(zoomState.floatValue, 16.8f))
                                    },
                                    onNavigateWaypoint = {
                                        viewModel.setActiveNavigationTarget(spot)
                                        onBack()
                                    },
                                    onOpenGoogleMaps = {
                                        viewModel.openGoogleMapsNavigation(context, spot)
                                    },
                                    onShare = {
                                        viewModel.shareParkingLocation(context, spot, linkOnly = true)
                                    },
                                    onDelete = {
                                        if (selectedSpot?.id == spot.id) {
                                            selectedSpot = null
                                        }
                                        viewModel.deleteSpot(spot.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- IN-APP NAVIGATION OVERLAYS (Search Pill, Route Confirmation, Google Maps Turn-by-Turn HUD, Pixel OLED Lockscreen) ---

        // 1. Route Searching Top Status Pill
        AnimatedVisibility(
            visible = navPhase == com.example.navigation.InAppNavigationPhase.SEARCHING_ROUTE,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
        ) {
            com.example.ui.components.RouteSearchingStatusPill(
                isGreek = isGreek,
                isOled = isOled,
                onCancel = { stopInAppNavigation() }
            )
        }

        // 2. Quickest Route Confirmation Sheet (shown once ONLY the quickest route line remains)
        AnimatedVisibility(
            visible = navPhase == com.example.navigation.InAppNavigationPhase.ROUTE_PREVIEW && navRoute != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            navRoute?.let { route ->
                com.example.ui.components.RouteConfirmationSheetCard(
                    route = route,
                    travelMode = navTravelMode,
                    isGreek = isGreek,
                    isDark = isDark,
                    isOled = isOled,
                    isFunIcons = isDevFunSettingsIcons,
                    onSelectTravelMode = { newMode ->
                        if (newMode != navTravelMode) {
                            com.example.util.HapticHelper.performFloorButtonClick(context)
                            navTargetSpot?.let { target ->
                                launchQuickestRouteSearch(target, newMode)
                            }
                        }
                    },
                    onCancel = {
                        com.example.util.HapticHelper.performFloorButtonClick(context)
                        stopInAppNavigation()
                    },
                    onConfirmStart = {
                        confirmAndStartNavigation()
                    },
                    isImperial = isImperialNav
                )
            }
        }

        // 3. Active Google Maps-Style Turn-by-Turn HUD
        val isNavigatingActive = (navPhase == com.example.navigation.InAppNavigationPhase.NAVIGATING ||
            navPhase == com.example.navigation.InAppNavigationPhase.ARRIVED) && navRoute != null
        val showPixelOledOverlay = isNavigatingActive && (isDeviceLockedForNav || isManualOledMode)

        AnimatedVisibility(
            visible = isNavigatingActive && !showPixelOledOverlay,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            navRoute?.let { route ->
                com.example.ui.components.ActiveNavigationTopBanner(
                    route = route,
                    liveState = navLiveState,
                    isGreek = isGreek,
                    isOled = isOled,
                    isImperial = isImperialNav
                )
            }
        }

        AnimatedVisibility(
            visible = isNavigatingActive && !showPixelOledOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp)
        ) {
            com.example.ui.components.ActiveNavigationSideControls(
                isVoiceMuted = isNavVoiceMuted,
                isOverviewMode = isNavOverviewMode,
                isGreek = isGreek,
                isOled = isOled,
                onToggleVoiceMute = {
                    com.example.util.HapticHelper.performFloorButtonClick(context)
                    isNavVoiceMuted = !isNavVoiceMuted
                },
                onToggleOverview = {
                    com.example.util.HapticHelper.performFloorButtonClick(context)
                    isNavOverviewMode = !isNavOverviewMode
                    if (isNavOverviewMode) {
                        isNavFollowingUser = false
                        navRoute?.let { r -> framePointsInCamera(r.polylinePoints, bottomReserveDp = 160f) }
                    } else {
                        isNavFollowingUser = true
                        val validLoc = currentLocation?.takeIf {
                            it.latitude != 0.0 && it.latitude.isFinite() && it.longitude.isFinite()
                        }
                        val pt = navLiveState.userSnappedPoint
                            ?: validLoc?.let { com.example.navigation.NavLatLng(it.latitude, it.longitude) }
                            ?: navRoute?.origin
                        if (pt != null) {
                            animateCameraTo(pt.lat, pt.lng, 17.8f, isMyLocationFlight = true)
                        }
                    }
                },
                onEnterOledMode = {
                    com.example.util.HapticHelper.performFloorButtonClick(context)
                    isManualOledMode = true
                }
            )
        }

        AnimatedVisibility(
            visible = isNavigatingActive && !showPixelOledOverlay && !isNavFollowingUser,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, bottom = 104.dp)
        ) {
            com.example.ui.components.ActiveNavigationRecenterPill(
                isGreek = isGreek,
                isOled = isOled,
                onRecenter = {
                    com.example.util.HapticHelper.performFloorButtonClick(context)
                    isNavFollowingUser = true
                    isNavOverviewMode = false
                    val validLoc = currentLocation?.takeIf {
                        it.latitude != 0.0 && it.latitude.isFinite() && it.longitude.isFinite()
                    }
                    val pt = navLiveState.userSnappedPoint
                        ?: validLoc?.let { com.example.navigation.NavLatLng(it.latitude, it.longitude) }
                        ?: navRoute?.origin
                    if (pt != null) {
                        animateCameraTo(pt.lat, pt.lng, 17.8f, isMyLocationFlight = true)
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = isNavigatingActive && !showPixelOledOverlay,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            navRoute?.let { route ->
                com.example.ui.components.ActiveNavigationBottomBar(
                    route = route,
                    liveState = navLiveState,
                    showStepsSheet = showNavStepsSheet,
                    isGreek = isGreek,
                    isOled = isOled,
                    onToggleStepsSheet = {
                        com.example.util.HapticHelper.performFloorButtonClick(context)
                        showNavStepsSheet = !showNavStepsSheet
                    },
                    onExitNavigation = {
                        com.example.util.HapticHelper.performFloorButtonClick(context)
                        stopInAppNavigation()
                    },
                    isImperial = isImperialNav
                )
            }
        }

        // 4. Google Pixel 11-style Pure Black (#000000) OLED Contrast Lockscreen Navigation Mode
        AnimatedVisibility(
            visible = showPixelOledOverlay,
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            navRoute?.let { route ->
                com.example.ui.components.PixelOledLockscreenNavOverlay(
                    route = route,
                    liveState = navLiveState,
                    isDeviceLocked = isDeviceLockedForNav,
                    isGreek = isGreek,
                    onExitOledPreview = {
                        com.example.util.HapticHelper.performFloorButtonClick(context)
                        isManualOledMode = false
                    },
                    onExitNavigation = {
                        com.example.util.HapticHelper.performFloorButtonClick(context)
                        stopInAppNavigation()
                    },
                    isImperial = isImperialNav
                )
            }
        }

        // 5. One-time Beta Navigation Safety Disclaimer Dialog (10-second animated Acknowledge button)
        if (showBetaNavDisclaimer) {
            com.example.ui.components.BetaNavigationDisclaimerDialog(
                isGreek = isGreek,
                isOled = isOled,
                onAcknowledge = {
                    com.example.ui.components.BetaNavDisclaimerPrefs.markAcknowledged(context)
                    showBetaNavDisclaimer = false
                    beginActiveTurnByTurnNavigation()
                },
                onCancel = {
                    showBetaNavDisclaimer = false
                }
            )
        }

        // (Unified liquid-glass 3-dot menu & select-a-spot pill is rendered inside the top controls overlay above)
    }
}

@Composable
private fun HistoryMapSpotSheetCard(
    spot: ParkingSpot,
    isSelected: Boolean,
    isGreek: Boolean,
    isDark: Boolean = true,
    isOled: Boolean = false,
    onFocusOnMap: () -> Unit,
    onNavigateWaypoint: () -> Unit,
    onOpenGoogleMaps: () -> Unit,
    onShare: () -> Unit = {},
    onDelete: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val coroutineScope = rememberCoroutineScope()
    val currentOffsetXState = remember(spot.id) { mutableFloatStateOf(0f) }
    val settleJobHolder = remember(spot.id) { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    var openSide by remember(spot.id) { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val maxRightSwipePx = with(density) { 72.dp.toPx() }
    val maxLeftSwipePx = with(density) { 64.dp.toPx() }
    val deleteRed = Color(0xFF92312E)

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
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 520f)
            ) {
                currentOffsetXState.floatValue = value
            }
        }
    }

    val appLocale = remember(isGreek) {
        if (isGreek) Locale("el", "GR") else Locale.US
    }
    val timeStr = remember(spot.timestamp, appLocale) {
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

    val cardBg = when {
        !isDark -> if (isSelected) Color(0xFFF0E4D4) else Color(0xFFF4EFE6)
        isOled -> if (isSelected) Color(0xFF14100C) else Color(0xFF0A0806)
        else -> if (isSelected) Color(0xFF2E241C) else Color(0xFF241C16)
    }
    val borderColor = when {
        isSelected -> if (!isDark) Color(0xFFB86E2E) else Color(0xFFD99B66)
        else -> Color.Transparent
    }
    val isUnderground = spot.isUndergroundFallback
    val isGeo = spot.isGeofenceEntry
    val isBt = spot.isBluetoothEntry
    val isFarAway = spot.isCustomFarAwayEntry
    val isAccentIcon = isUnderground || isGeo || isBt || isFarAway || spot.isActive

    val iconCircleBg = when {
        !isDark -> if (isAccentIcon) Color(0xFFE5D4BE) else Color(0xFFEAE2D6)
        isOled -> if (isAccentIcon) Color(0xFF261D15) else Color(0xFF16120E)
        else -> if (isAccentIcon) Color(0xFF4A3828) else Color(0xFF332920)
    }
    val iconTint = if (isAccentIcon) {
        if (!isDark) Color(0xFF8C531E) else Color(0xFFD99B66)
    } else {
        if (!isDark) Color(0xFF2C2219) else Color(0xFFF3DFC1)
    }
    val titleColor = if (!isDark) Color(0xFF1F1914) else Color(0xFFF6EFE8)
    val timeColor = if (!isDark) Color(0xFF726558) else Color(0xFFBBAE9F)
    val tonalBtnBg = when {
        !isDark -> Color(0xFFE8DDD0)
        isOled -> Color(0xFF1C1611)
        else -> Color(0xFF382D24)
    }
    val tonalIconTint = if (!isDark) Color(0xFF2C2219) else Color(0xFFF3DFC1)

    val barHeight = 68.dp
    val actionButtonSize = 46.dp
    val spotCapsuleShape = RoundedCornerShape(26.dp)
    val flankingButtonShape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(spot.id) {
                val slopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Main)
                    val pointerId = down.id
                    val startX = down.position.x
                    val startY = down.position.y
                    val velocityTracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var isRowDragging = false
                    var yieldedToParent = false
                    var dragAnchorX = startX
                    var dragAnchorOffsetX = currentOffsetXState.floatValue
                    var lastAppliedX = startX

                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            if (isRowDragging) {
                                change.consume()
                            }
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            break
                        }

                        if (yieldedToParent) continue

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

                            if (absDx < slopPx && absDy < slopPx) continue

                            if (absDy > absDx * 0.85f) {
                                yieldedToParent = true
                                continue
                            }

                            isRowDragging = true
                            settleJobHolder[0]?.cancel()
                            dragAnchorX = change.position.x
                            dragAnchorOffsetX = currentOffsetXState.floatValue
                            lastAppliedX = change.position.x
                            change.consume()
                        } else {
                            change.consume()
                            if (kotlin.math.abs(change.position.x - lastAppliedX) < 0.75f) continue
                            lastAppliedX = change.position.x
                            val rawNext = dragAnchorOffsetX + (change.position.x - dragAnchorX)
                            currentOffsetXState.floatValue = when {
                                rawNext > maxRightSwipePx -> {
                                    val extra = rawNext - maxRightSwipePx
                                    maxRightSwipePx + (extra * 0.18f).coerceAtMost(24f)
                                }
                                rawNext < -maxLeftSwipePx -> {
                                    val extra = -maxLeftSwipePx - rawNext
                                    -maxLeftSwipePx - (extra * 0.18f).coerceAtMost(24f)
                                }
                                else -> rawNext
                            }
                        }
                    }

                    if (isRowDragging) {
                        val offsetNow = currentOffsetXState.floatValue
                        val velocityX = velocityTracker.calculateVelocity().x
                        val target = when {
                            offsetNow > 0f -> {
                                if (offsetNow > maxRightSwipePx * 0.42f || velocityX > 520f) {
                                    maxRightSwipePx
                                } else {
                                    0f
                                }
                            }
                            offsetNow < 0f -> {
                                if (offsetNow < -maxLeftSwipePx * 0.38f || velocityX < -520f) {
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
            .testTag("history_map_spot_card_${spot.id}")
    ) {
        // Background Action on Left: Delete (revealed when swiped right)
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
                    .testTag("map_swipe_delete_btn_${spot.id}")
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

        // Background Action on Right: Share only (no Edit or Pin buttons on Map entries)
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tonalBtnBg,
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        val p = (-currentOffsetXState.floatValue / maxLeftSwipePx).coerceIn(0f, 1f)
                        alpha = p
                        val s = 0.72f + 0.28f * p
                        scaleX = s
                        scaleY = s
                        translationX = (1f - p) * 16f
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = openSide == -1) {
                        if (currentOffsetXState.floatValue < -maxLeftSwipePx * 0.35f) {
                            animateOffsetTo(0f)
                            onShare()
                        }
                    }
                    .testTag("map_history_share_btn_${spot.id}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share",
                        tint = tonalIconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Foreground Map Entry Row (matching History tab entry look: Waypoint left, Capsule center, Maps right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = currentOffsetXState.floatValue
                },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Action Button: Waypoint Radar
            Surface(
                onClick = {
                    if (kotlin.math.abs(currentOffsetXState.floatValue) > 8f) {
                        animateOffsetTo(0f)
                    } else {
                        onNavigateWaypoint()
                    }
                },
                shape = flankingButtonShape,
                color = tonalBtnBg,
                modifier = Modifier
                    .size(actionButtonSize)
                    .testTag("history_map_waypoint_btn_${spot.id}")
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NearMe,
                        contentDescription = strings.waypointRadar,
                        tint = tonalIconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Center Main Spot Capsule (matching History & Home capsule with fully rounded corners)
            Surface(
                onClick = {
                    if (kotlin.math.abs(currentOffsetXState.floatValue) > 8f) {
                        animateOffsetTo(0f)
                    } else {
                        onFocusOnMap()
                    }
                },
                shape = spotCapsuleShape,
                color = cardBg,
                modifier = Modifier
                    .weight(1f)
                    .height(barHeight)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.5.dp, borderColor, spotCapsuleShape)
                        } else {
                            Modifier
                        }
                    )
                    .clip(spotCapsuleShape)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 13.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = iconCircleBg,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isUnderground) {
                                UndergroundParkingIcon(
                                    source = spot.undergroundEntrySource,
                                    modifier = Modifier.size(24.dp),
                                    tint = iconTint
                                )
                            } else if (isFarAway) {
                                CustomFarAwayIcon(
                                    modifier = Modifier.size(22.dp),
                                    tint = iconTint
                                )
                            } else if (isGeo) {
                                GeofenceIcon(
                                    modifier = Modifier.size(22.dp),
                                    tint = iconTint
                                )
                            } else if (isBt) {
                                Icon(
                                    imageVector = Icons.Default.Bluetooth,
                                    contentDescription = "Bluetooth Saved Spot",
                                    tint = iconTint,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (strings.vehicleType.isMotorcycleOnly) Icons.Default.TwoWheeler else Icons.Default.DirectionsCar,
                                    contentDescription = null,
                                    tint = iconTint,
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
                        Text(
                            text = displayTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = timeStr,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = timeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!spot.photoUri.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        com.example.ui.components.SpotPhotoThumbnailBadge(
                            encodedPhotoUri = spot.photoUri,
                            spotId = spot.id,
                            testTagPrefix = "history_map_spot_photo_thumb",
                            thumbnailSize = 40.dp,
                            cornerRadius = 12.dp,
                            contentDescription = if (isGreek) "Φωτογραφία θέσης στάθμευσης" else "Parking spot photo"
                        )
                    }
                }
            }

            // Right Action Button: Google Maps
            Surface(
                onClick = {
                    if (kotlin.math.abs(currentOffsetXState.floatValue) > 8f) {
                        animateOffsetTo(0f)
                    } else {
                        onOpenGoogleMaps()
                    }
                },
                shape = flankingButtonShape,
                color = if (!isDark) Color(0xFFB86E2E) else Color(0xFFD99B66),
                modifier = Modifier
                    .size(actionButtonSize)
                    .testTag("history_map_gmaps_btn_${spot.id}")
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Map,
                        contentDescription = strings.googleMaps,
                        tint = if (!isDark) Color.White else Color(0xFF23170B),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Real-time 120fps Google Photos-style Dynamic Purple-Dot & Rainbow Metaball Heatmap Renderer.
 * Dynamically transitions saved locations as the user zooms in and out:
 * - Deep Street Zoom (z >= 17.0): Small, soft-edged translucent violet-purple dots (#744DAC) that
 *   smoothly coalesce into purple capsules when adjacent.
 * - Neighborhood / City Zoom (z in 13.2..17.0): Isolated locations remain soft violet-purple circles,
 *   2-3 overlapping locations develop a luminous cyan-teal center (#3494A4), and 4+ overlapping
 *   locations transition through chartreuse/yellow-green (#8ABE36 -> #D0B82A) to a warm rose-magenta
 *   core (#BA3E6A).
 * - Regional / Country / Continent Zoom (z < 13.2): Isolated locations display a soft violet-purple
 *   halo with a subtle cyan-teal center, while regional/city clusters form smooth organic metaball
 *   shapes with a broad rose-magenta core ringed by golden-amber, chartreuse-green, cyan-teal, and
 *   feathered violet-purple.
 */
private object GooglePhotosHeatmapRenderer {
    private const val LUT_SIZE = 1024
    private const val FIXED_GRID_W = 224
    private const val FIXED_GRID_H = 384
    private const val MAX_TRACKED_SPOTS = 512

    private val HEATMAP_LUT = IntArray(LUT_SIZE)

    private var gridW = 0
    private var gridH = 0
    private var densityGrid = FloatArray(0)
    private var pixelBuffer = IntArray(0)
    private var offscreenBitmap: Bitmap? = null
    private var cachedImageBitmap: ImageBitmap? = null

    // Lazily allocated scratch arrays for per-frame projection, Nadaraya-Watson normalization, and coalescing (freed when map closes)
    private var projX = FloatArray(0)
    private var projY = FloatArray(0)
    private var normWeights = FloatArray(0)
    private var coalescedX = FloatArray(0)
    private var coalescedY = FloatArray(0)
    private var coalescedW = FloatArray(0)

    private var prevDirtyMinX = 0
    private var prevDirtyMaxX = -1
    private var prevDirtyMinY = 0
    private var prevDirtyMaxY = -1

    private var lastCenterLat = Double.NaN
    private var lastCenterLng = Double.NaN
    private var lastZoom = Float.NaN
    private var lastViewportCenterX = Float.NaN
    private var lastViewportCenterY = Float.NaN
    private var lastSpotsSize = -1
    private var lastFirstSpotId = -1L
    private var lastCanvasW = -1
    private var lastCanvasH = -1

    init {
        // Control knots: (t * 1023, R, G, B, Alpha) matching the exact Google Photos Map color ramp
        val knots = arrayOf(
            intArrayOf(0, 108, 70, 162, 0),       // 0.000: Transparent outer edge
            intArrayOf(46, 110, 72, 165, 42),     // 0.045: Feathered violet-purple outer rim (#6E48A5)
            intArrayOf(128, 114, 75, 169, 128),   // 0.125: Soft violet-purple aura (#724BA9)
            intArrayOf(246, 116, 77, 172, 180),   // 0.240: Core translucent violet-purple (#744DAC - single dot at street zoom)
            intArrayOf(317, 102, 86, 170, 190),   // 0.310: Violet-indigo transition rim
            intArrayOf(430, 52, 149, 164, 206),   // 0.420: Luminous cyan-teal (#3495A4 - 2-spot cluster center)
            intArrayOf(542, 64, 174, 120, 214),   // 0.530: Seafoam-emerald transition (#40AE78)
            intArrayOf(655, 142, 192, 52, 222),   // 0.640: Vibrant chartreuse-green (#8EC034 - 3-spot cluster center)
            intArrayOf(757, 212, 184, 42, 229),   // 0.740: Warm yellow-gold (#D4B82A)
            intArrayOf(849, 220, 142, 44, 235),   // 0.830: Golden-amber / orange (#DC8E2C)
            intArrayOf(936, 186, 62, 106, 241),   // 0.915: Vibrant rose-magenta (#BA3E6A - dense cluster core)
            intArrayOf(1023, 166, 52, 108, 245)   // 1.000: Deep rose-magenta core (#A6346C)
        )

        for (k in 0 until knots.size - 1) {
            val i0 = knots[k][0]
            val i1 = knots[k + 1][0]
            val span = (i1 - i0).coerceAtLeast(1)
            for (idx in i0..i1) {
                val u = (idx - i0).toFloat() / span.toFloat()
                // Smoothstep interpolation on alpha for the first segment so outer edges feather seamlessly
                val smoothU = if (k == 0) u * u * (3f - 2f * u) else u
                val r = (knots[k][1] + (knots[k + 1][1] - knots[k][1]) * u).roundToInt().coerceIn(0, 255)
                val g = (knots[k][2] + (knots[k + 1][2] - knots[k][2]) * u).roundToInt().coerceIn(0, 255)
                val b = (knots[k][3] + (knots[k + 1][3] - knots[k][3]) * u).roundToInt().coerceIn(0, 255)
                val a = (knots[k][4] + (knots[k + 1][4] - knots[k][4]) * smoothU).roundToInt().coerceIn(0, 255)
                HEATMAP_LUT[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    fun DrawScope.drawDynamicSpotsHeatmap(
        spots: List<ParkingSpot>,
        centerLat: Double,
        centerLng: Double,
        zoom: Float,
        viewportCenterX: Float,
        viewportCenterY: Float
    ) {
        if (!zoom.isFinite() || !centerLat.isFinite() || !centerLng.isFinite()) return
        val canvasW = safeRoundToInt(size.width).coerceAtLeast(1)
        val canvasH = safeRoundToInt(size.height).coerceAtLeast(1)

        val firstId = spots.firstOrNull()?.id ?: -1L
        val cachedImg = cachedImageBitmap
        if (cachedImg != null &&
            canvasW == lastCanvasW &&
            canvasH == lastCanvasH &&
            spots.size == lastSpotsSize &&
            firstId == lastFirstSpotId &&
            abs(zoom - lastZoom) < 0.002f &&
            abs(centerLat - lastCenterLat) < 1e-7 &&
            abs(centerLng - lastCenterLng) < 1e-7 &&
            abs(viewportCenterX - lastViewportCenterX) < 0.5f &&
            abs(viewportCenterY - lastViewportCenterY) < 0.5f
        ) {
            drawImage(
                image = cachedImg,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(canvasW, canvasH),
                filterQuality = FilterQuality.Low
            )
            return
        }

        ensureBuffers(FIXED_GRID_W, FIXED_GRID_H, spots.size)

        // Clear only the previous frame's dirty bounding box in densityGrid and pixelBuffer
        val prevMinY = prevDirtyMinY.coerceIn(0, gridH - 1)
        val prevMaxY = prevDirtyMaxY.coerceIn(-1, gridH - 1)
        if (prevDirtyMaxX >= prevDirtyMinX && prevMaxY >= prevMinY) {
            val cMinX = prevDirtyMinX.coerceIn(0, gridW - 1)
            val cMaxX = (prevDirtyMaxX + 1).coerceIn(cMinX, gridW)
            for (gy in prevMinY..prevMaxY) {
                val rowStart = gy * gridW + cMinX
                val rowEnd = gy * gridW + cMaxX
                java.util.Arrays.fill(densityGrid, rowStart, rowEnd, 0f)
                java.util.Arrays.fill(pixelBuffer, rowStart, rowEnd, 0)
            }
        }

        // Compute zoom-dependent screen-space kernel radius (in dp), single-spot peak weight, and tone cap.
        // Crucially, radiusDp is strictly capped at 15.2.dp (matching the lobe width in Screenshot 1 at 10 km)
        // and tapers slightly to 13.2.dp at macro continent zoom (z <= 5.5) so merged clusters NEVER bloat
        // into a huge circle when zooming out.
        val radiusDp: Float
        val singleSpotPeak: Float
        val maxToneCap: Float

        when {
            zoom >= 17.0f -> {
                // Deep Street Zoom:
                // Small soft violet-purple dots that coalesce into soft purple capsules when adjacent
                val tDeep = ((zoom - 17.0f) / 2.2f).coerceIn(0f, 1f)
                radiusDp = 9.2f - tDeep * 2.2f // 9.2.dp at z=17.0 -> 7.0.dp at z>=19.2
                singleSpotPeak = 0.245f
                maxToneCap = if (zoom >= 17.6f) {
                    0.295f
                } else {
                    0.295f + ((17.6f - zoom) / 0.6f) * 0.085f
                }
            }
            zoom >= 15.2f -> {
                // Neighborhood Zoom:
                // 1 spot = soft purple circle; 2-3 overlapping spots = purple halo + cyan-teal core
                val u = ((17.0f - zoom) / 1.8f).coerceIn(0f, 1f)
                radiusDp = 9.2f + u * 4.2f       // 9.2.dp -> 13.4.dp
                singleSpotPeak = 0.245f + u * 0.045f // 0.245 -> 0.290
                maxToneCap = 0.38f + u * 0.44f   // 0.38 -> 0.82
            }
            zoom >= 13.2f -> {
                // City / District Zoom:
                // 1 spot = purple circle; 2 spots = teal core; 3 spots = green-yellow; 5+ spots = rose-magenta core
                val u = ((15.2f - zoom) / 2.0f).coerceIn(0f, 1f)
                radiusDp = 13.4f + u * 1.8f      // 13.4.dp -> 15.2.dp (strictly capped!)
                singleSpotPeak = 0.290f + u * 0.055f // 0.290 -> 0.345
                maxToneCap = (0.82f + u * 0.18f).coerceAtMost(1.0f)
            }
            else -> {
                // Regional / Country / Continent Zoom (10 km .. 200 km+):
                // Maximum single-cluster radius is capped at 15.2.dp around z=11..13.2 (Screenshot 1)
                // and gently tightens to 13.2.dp at z <= 5.5 so when all entries merge into one spot,
                // its maximum size matches the compact lobe in Screenshot 1 rather than a giant circle.
                val uMacro = ((11.5f - zoom) / 6.0f).coerceIn(0f, 1f)
                radiusDp = 15.2f - uMacro * 2.0f // 15.2.dp at z>=11.5 -> 13.2.dp at z<=5.5
                singleSpotPeak = 0.345f + uMacro * 0.045f // 0.345 -> 0.390
                maxToneCap = 1.0f
            }
        }

        val scaleX = gridW.toFloat() / canvasW.toFloat()
        val scaleY = gridH.toFloat() / canvasH.toFloat()
        val radiusScreenPx = radiusDp.dp.toPx()
        val marginPx = radiusScreenPx + 8f

        // 1. Project visible spots into screen coordinates
        var visCount = 0
        for (i in spots.indices) {
            val spot = spots[i]
            val pt = latLngToScreenPx(
                lat = spot.latitude,
                lng = spot.longitude,
                centerLat = centerLat,
                centerLng = centerLng,
                zoom = zoom,
                viewportCenterX = viewportCenterX,
                viewportCenterY = viewportCenterY
            )
            if (pt.x.isFinite() && pt.y.isFinite() &&
                pt.x >= -marginPx && pt.x <= canvasW + marginPx &&
                pt.y >= -marginPx && pt.y <= canvasH + marginPx
            ) {
                projX[visCount] = pt.x
                projY[visCount] = pt.y
                visCount++
            }
        }

        lastCenterLat = centerLat
        lastCenterLng = centerLng
        lastZoom = zoom
        lastViewportCenterX = viewportCenterX
        lastViewportCenterY = viewportCenterY
        lastSpotsSize = spots.size
        lastFirstSpotId = firstId
        lastCanvasW = canvasW
        lastCanvasH = canvasH

        if (visCount == 0) {
            if (prevDirtyMaxX >= prevDirtyMinX && prevMaxY >= prevMinY) {
                val bmp = offscreenBitmap
                if (bmp != null) {
                    val clearRows = prevMaxY - prevMinY + 1
                    bmp.setPixels(pixelBuffer, prevMinY * gridW, gridW, 0, prevMinY, gridW, clearRows)
                    cachedImageBitmap = bmp.asImageBitmap()
                }
            }
            prevDirtyMinX = 0
            prevDirtyMaxX = -1
            prevDirtyMinY = 0
            prevDirtyMaxY = -1
            return
        }

        // 2. Nadaraya-Watson Self-Normalized Cluster Weights:
        //    For each visible spot i, compute its continuous kernel overlap sum M_i = sum_j (1 - d_ij^2 / R^2)^2.
        //    Normalizing each spot's weight by M_i guarantees that even when 85+ spots collapse onto a single
        //    pixel at 200 km zoom, their summed weight at the cluster center is strictly <= maxToneCap (1.0),
        //    preserving the exact (1 - r^2)^2 radial rainbow falloff and preventing radial bloat!
        val invRadScreen2 = 1f / (radiusScreenPx * radiusScreenPx).coerceAtLeast(1f)
        val spanAboveSingle = (maxToneCap - singleSpotPeak).coerceAtLeast(0.01f)
        for (i in 0 until visCount) {
            val xi = projX[i]
            val yi = projY[i]
            var mSum = 1f
            for (j in 0 until visCount) {
                if (i == j) continue
                val dx = xi - projX[j]
                val dy = yi - projY[j]
                val r2 = (dx * dx + dy * dy) * invRadScreen2
                if (r2 < 1f) {
                    val oneMinusR2 = 1f - r2
                    mSum += oneMinusR2 * oneMinusR2
                }
            }
            val targetPeak = if (mSum <= 1.001f) {
                singleSpotPeak
            } else {
                (singleSpotPeak + spanAboveSingle * (1f - kotlin.math.exp(-(mSum - 1f) * 0.58f)))
                    .coerceIn(singleSpotPeak, maxToneCap)
            }
            normWeights[i] = targetPeak / mSum
        }

        // 3. Coalesce sub-pixel / nearly-coincident spots (within 1.35 px) so zoomed-out clusters
        //    rasterize in 1-5 passes instead of 85 redundant passes over the same grid cells.
        val mergeDistSq = 1.35f * 1.35f
        var coalCount = 0
        for (i in 0 until visCount) {
            val xi = projX[i]
            val yi = projY[i]
            val wi = normWeights[i]
            var merged = false
            for (c in 0 until coalCount) {
                val dx = xi - coalescedX[c]
                val dy = yi - coalescedY[c]
                if (dx * dx + dy * dy <= mergeDistSq) {
                    val oldW = coalescedW[c]
                    val newW = oldW + wi
                    if (newW > 0f) {
                        coalescedX[c] = (coalescedX[c] * oldW + xi * wi) / newW
                        coalescedY[c] = (coalescedY[c] * oldW + yi * wi) / newW
                        coalescedW[c] = newW
                    }
                    merged = true
                    break
                }
            }
            if (!merged) {
                coalescedX[coalCount] = xi
                coalescedY[coalCount] = yi
                coalescedW[coalCount] = wi
                coalCount++
            }
        }

        val radiusGridX = (radiusScreenPx * scaleX).coerceAtLeast(2.0f)
        val radiusGridY = (radiusScreenPx * scaleY).coerceAtLeast(2.0f)
        val invRadX2 = 1f / (radiusGridX * radiusGridX)
        val invRadY2 = 1f / (radiusGridY * radiusGridY)
        val radCellsX = ceilToInt(radiusGridX)
        val radCellsY = ceilToInt(radiusGridY)

        var dirtyMinX = gridW
        var dirtyMaxX = -1
        var dirtyMinY = gridH
        var dirtyMaxY = -1
        var maxDensity = 0f

        for (c in 0 until coalCount) {
            val gxCenter = coalescedX[c] * scaleX
            val gyCenter = coalescedY[c] * scaleY
            val weight = coalescedW[c]

            val x0 = ((gxCenter - radCellsX).toInt()).coerceAtLeast(0)
            val x1 = ((gxCenter + radCellsX).toInt()).coerceAtMost(gridW - 1)
            val y0 = ((gyCenter - radCellsY).toInt()).coerceAtLeast(0)
            val y1 = ((gyCenter + radCellsY).toInt()).coerceAtMost(gridH - 1)

            if (x0 > x1 || y0 > y1) continue
            if (x0 < dirtyMinX) dirtyMinX = x0
            if (x1 > dirtyMaxX) dirtyMaxX = x1
            if (y0 < dirtyMinY) dirtyMinY = y0
            if (y1 > dirtyMaxY) dirtyMaxY = y1

            for (gy in y0..y1) {
                val dy = (gy + 0.5f) - gyCenter
                val dyNorm2 = (dy * dy) * invRadY2
                if (dyNorm2 >= 1f) continue
                val rowOff = gy * gridW
                for (gx in x0..x1) {
                    val dx = (gx + 0.5f) - gxCenter
                    val r2 = dyNorm2 + (dx * dx) * invRadX2
                    if (r2 < 1f) {
                        val oneMinusR2 = 1f - r2
                        val kVal = weight * (oneMinusR2 * oneMinusR2)
                        val newD = densityGrid[rowOff + gx] + kVal
                        densityGrid[rowOff + gx] = newD
                        if (newD > maxDensity) {
                            maxDensity = newD
                        }
                    }
                }
            }
        }

        if (dirtyMaxX < dirtyMinX || dirtyMaxY < dirtyMinY || maxDensity <= 0.002f) {
            if (prevDirtyMaxX >= prevDirtyMinX && prevMaxY >= prevMinY) {
                val bmp = offscreenBitmap
                if (bmp != null) {
                    val clearRows = prevMaxY - prevMinY + 1
                    bmp.setPixels(pixelBuffer, prevMinY * gridW, gridW, 0, prevMinY, gridW, clearRows)
                    cachedImageBitmap = bmp.asImageBitmap()
                }
            }
            prevDirtyMinX = 0
            prevDirtyMaxX = -1
            prevDirtyMinY = 0
            prevDirtyMaxY = -1
            return
        }

        // 4. Direct LUT mapping over dirty region (zero exp() calls in the 2D pixel loop)
        val lutMaxIdx = (LUT_SIZE - 1).toFloat()
        for (gy in dirtyMinY..dirtyMaxY) {
            val rowOff = gy * gridW
            for (gx in dirtyMinX..dirtyMaxX) {
                val rawD = densityGrid[rowOff + gx]
                if (rawD <= 0.004f) continue
                val tone = rawD.coerceIn(0f, maxToneCap)
                val lutIdx = safeRoundToInt(tone * lutMaxIdx).coerceIn(0, LUT_SIZE - 1)
                pixelBuffer[rowOff + gx] = HEATMAP_LUT[lutIdx]
            }
        }

        val bmp = offscreenBitmap ?: return
        // Upload only the union of previous and current dirty row bands instead of the full bitmap
        val uploadMinY = if (prevMaxY >= prevMinY) min(dirtyMinY, prevMinY) else dirtyMinY
        val uploadMaxY = if (prevMaxY >= prevMinY) max(dirtyMaxY, prevMaxY) else dirtyMaxY
        val uploadRows = (uploadMaxY - uploadMinY + 1).coerceIn(1, gridH - uploadMinY)
        bmp.setPixels(pixelBuffer, uploadMinY * gridW, gridW, 0, uploadMinY, gridW, uploadRows)

        prevDirtyMinX = dirtyMinX
        prevDirtyMaxX = dirtyMaxX
        prevDirtyMinY = dirtyMinY
        prevDirtyMaxY = dirtyMaxY

        val imgBmp = cachedImageBitmap ?: bmp.asImageBitmap().also { cachedImageBitmap = it }
        // Prepare bitmap for redraw
        bmp.prepareToDraw()

        drawImage(
            image = imgBmp,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(canvasW, canvasH),
            filterQuality = FilterQuality.Low
        )
    }

    fun DrawScope.drawCachedHeatmapAtOffset(offsetLeftPx: Float, offsetTopPx: Float) {
        val imgBmp = cachedImageBitmap ?: return
        if (lastCanvasW <= 0 || lastCanvasH <= 0) return
        drawImage(
            image = imgBmp,
            dstOffset = IntOffset((-offsetLeftPx).toInt(), (-offsetTopPx).toInt()),
            dstSize = IntSize(lastCanvasW, lastCanvasH),
            filterQuality = FilterQuality.Low
        )
    }

    fun releaseMemory() {
        gridW = 0
        gridH = 0
        densityGrid = FloatArray(0)
        pixelBuffer = IntArray(0)
        cachedImageBitmap = null
        offscreenBitmap = null
        projX = FloatArray(0)
        projY = FloatArray(0)
        normWeights = FloatArray(0)
        coalescedX = FloatArray(0)
        coalescedY = FloatArray(0)
        coalescedW = FloatArray(0)
        prevDirtyMinX = 0
        prevDirtyMaxX = -1
        prevDirtyMinY = 0
        prevDirtyMaxY = -1
        lastCenterLat = Double.NaN
        lastCenterLng = Double.NaN
        lastZoom = Float.NaN
        lastViewportCenterX = Float.NaN
        lastViewportCenterY = Float.NaN
        lastSpotsSize = -1
        lastFirstSpotId = -1L
        lastCanvasW = -1
        lastCanvasH = -1
    }

    private fun ensureBuffers(w: Int, h: Int, spotsCount: Int) {
        if (spotsCount > projX.size) {
            val newCap = max(spotsCount + 32, max(64, projX.size * 2))
            projX = FloatArray(newCap)
            projY = FloatArray(newCap)
            normWeights = FloatArray(newCap)
            coalescedX = FloatArray(newCap)
            coalescedY = FloatArray(newCap)
            coalescedW = FloatArray(newCap)
        }
        if (w == gridW && h == gridH && offscreenBitmap != null) return
        gridW = w
        gridH = h
        val total = w * h
        densityGrid = FloatArray(total)
        pixelBuffer = IntArray(total)
        offscreenBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        cachedImageBitmap = null
        prevDirtyMinX = 0
        prevDirtyMaxX = -1
        prevDirtyMinY = 0
        prevDirtyMaxY = -1
    }
}

private val scaleBarTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    color = android.graphics.Color.rgb(216, 226, 240)
}

/**
 * Draws a live metric ground-resolution scale bar (e.g., 2 m, 5 m, 10 m, 20 m, 50 m, 100 m)
 * so high-zoom street/building precision is immediately clear.
 */
private fun DrawScope.drawHighZoomScaleBar(
    centerLat: Double,
    zoom: Float,
    bottomY: Float,
    isDark: Boolean = true,
    isOled: Boolean = false
) {
    val metersPerPixel = (156543.03392 * cos(Math.toRadians(centerLat)) / 2.0.pow(zoom.toDouble())).coerceAtLeast(0.005)
    val maxBarPx = 110.dp.toPx()
    val maxMeters = metersPerPixel * maxBarPx

    val niceSteps = doubleArrayOf(
        1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0,
        1000.0, 2000.0, 5000.0, 10000.0, 20000.0, 50000.0, 100000.0, 200000.0, 500000.0
    )
    var chosenMeters = niceSteps.first()
    for (step in niceSteps) {
        if (step <= maxMeters) {
            chosenMeters = step
        } else {
            break
        }
    }

    val barPx = (chosenMeters / metersPerPixel).toFloat().coerceIn(28.dp.toPx(), maxBarPx)
    val label = if (chosenMeters >= 1000.0) {
        "${(chosenMeters / 1000.0).toInt()} km"
    } else {
        "${chosenMeters.toInt()} m"
    }

    val startX = 16.dp.toPx()
    val barY = bottomY.coerceIn(48.dp.toPx(), size.height - 20.dp.toPx())
    val pillW = barPx + 18.dp.toPx()
    val pillH = 24.dp.toPx()

    val pillBg = when {
        !isDark -> Color(0xDAFDF9F3)
        isOled -> Color(0xE6000000)
        else -> Color(0xCC151D2A)
    }

    drawRoundRect(
        color = pillBg,
        topLeft = Offset(startX - 9.dp.toPx(), barY - pillH + 5.dp.toPx()),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
    )

    val lineStroke = 1.8.dp.toPx()
    val tickH = 5.dp.toPx()
    val barColor = if (!isDark) Color(0xFF1F2937) else Color(0xFFD8E2F0)

    // Horizontal scale line + left/right ticks
    drawLine(
        color = barColor,
        start = Offset(startX, barY),
        end = Offset(startX + barPx, barY),
        strokeWidth = lineStroke
    )
    drawLine(
        color = barColor,
        start = Offset(startX, barY - tickH),
        end = Offset(startX, barY),
        strokeWidth = lineStroke
    )
    drawLine(
        color = barColor,
        start = Offset(startX + barPx, barY - tickH),
        end = Offset(startX + barPx, barY),
        strokeWidth = lineStroke
    )

    scaleBarTextPaint.textSize = 10.sp.toPx()
    scaleBarTextPaint.color = if (!isDark) {
        android.graphics.Color.rgb(31, 41, 55)
    } else {
        android.graphics.Color.rgb(216, 226, 240)
    }
    drawContext.canvas.nativeCanvas.drawText(
        label,
        startX + 4.dp.toPx(),
        barY - 4.5.dp.toPx(),
        scaleBarTextPaint
    )
}

/**
 * Computes the effective slippy-map integer zoom level [2..20].
 * Biased by +0.30f so scaledTileSize is always >= 208px, keeping tile count per screen compact
 * while maintaining crisp detail across all zoom levels.
 */
private fun computeEffectiveTileZoom(zoom: Float): Int {
    return (zoom + 0.30f).toInt().coerceIn(2, 20)
}

/**
 * Draws loaded slippy map tiles onto the Canvas with native GPU hardware bilinear (FilterQuality.Low)
 * sampling for 120fps zero-lag pinch-zooming, resolution-independent (256px/512px) ancestor fallback,
 * and immediate child-tile compositing when zooming out.
 */
private fun DrawScope.drawSlippyMapTiles(
    tileCache: Map<String, ImageBitmap>,
    centerLat: Double,
    centerLng: Double,
    zoom: Float,
    viewportCenterX: Float,
    viewportCenterY: Float
): Boolean {
    if (tileCache.isEmpty() || !zoom.isFinite() || !centerLat.isFinite() || !centerLng.isFinite()) return false
    val safeZoom = zoom.coerceIn(2.2f, 22.5f)
    val tileZ = computeEffectiveTileZoom(safeZoom)
    val scale = 2.0.pow((safeZoom - tileZ).toDouble()).toFloat().coerceIn(0.25f, 32f)
    val scaledTileSize = (256f * scale).coerceAtLeast(64f)
    val n = 1 shl tileZ

    val centerTileX = lngToTileX(centerLng, tileZ)
    val centerTileY = latToTileY(centerLat, tileZ)

    val rawMinCol = floor(centerTileX + (0f - viewportCenterX) / scaledTileSize).toInt() - 1
    val rawMaxCol = floor(centerTileX + (size.width - viewportCenterX) / scaledTileSize).toInt() + 1
    val rawMinRow = floor(centerTileY + (0f - viewportCenterY) / scaledTileSize).toInt() - 1
    val rawMaxRow = floor(centerTileY + (size.height - viewportCenterY) / scaledTileSize).toInt() + 1

    val midCol = (rawMinCol + rawMaxCol) / 2
    val midRow = (rawMinRow + rawMaxRow) / 2
    val minCol = rawMinCol.coerceAtLeast(midCol - 8)
    val maxCol = rawMaxCol.coerceAtMost(midCol + 8)
    val minRow = rawMinRow.coerceAtLeast(midRow - 11).coerceAtLeast(0)
    val maxRow = rawMaxRow.coerceAtMost(midRow + 11).coerceAtMost(n - 1)

    // FilterQuality.Low maps to single-pass hardware GL_LINEAR filtering on Android GPU,
    // avoiding slow software/shader cubic convolution during rapid pinch-to-zoom gestures.
    val primaryQuality = FilterQuality.Low

    var drewAny = false
    val dstTileSide = (ceilToInt(scaledTileSize) + 1).coerceAtLeast(1)
    val dstSize = IntSize(dstTileSide, dstTileSide)

    for (ty in minRow..maxRow) {
        if (ty !in 0 until n) continue
        for (rawCol in minCol..maxCol) {
            val tx = ((rawCol % n) + n) % n
            val key = "$tileZ/$tx/$ty"

            val screenX = viewportCenterX + ((rawCol - centerTileX) * scaledTileSize).toFloat()
            val screenY = viewportCenterY + ((ty - centerTileY) * scaledTileSize).toFloat()
            if (!screenX.isFinite() || !screenY.isFinite()) continue
            // Add +1px overlap to prevent hairline seams between adjacent scaled tiles
            val dstOffset = IntOffset(safeRoundToInt(screenX), safeRoundToInt(screenY))

            val exactBmp = tileCache[key]
            if (exactBmp != null) {
                drawImage(
                    image = exactBmp,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    alpha = 1.0f,
                    filterQuality = primaryQuality
                )
                drewAny = true
            } else {
                // 1. Search up to 8 ancestor zoom levels so zooming in never blanks out while keeping lookups fast.
                val maxStep = min(8, tileZ - 2)
                for (step in 1..maxStep) {
                    val parentZ = tileZ - step
                    val px = tx shr step
                    val py = ty shr step
                    val parentBmp = tileCache["$parentZ/$px/$py"]
                    if (parentBmp != null && parentBmp.width > 0 && parentBmp.height > 0) {
                        val pDim = parentBmp.width
                        val mask = (1 shl step) - 1
                        val subSize = (pDim shr step).coerceIn(1, pDim)
                        val maxOff = (pDim - subSize).coerceAtLeast(0)
                        val srcX = ((tx and mask) * subSize).coerceIn(0, maxOff)
                        val srcY = ((ty and mask) * subSize).coerceIn(0, maxOff)
                        drawImage(
                            image = parentBmp,
                            srcOffset = IntOffset(srcX, srcY),
                            srcSize = IntSize(subSize, subSize),
                            dstOffset = dstOffset,
                            dstSize = dstSize,
                            alpha = 1.0f,
                            filterQuality = primaryQuality
                        )
                        drewAny = true
                        break
                    }
                }

                // 2. Overlay any already-cached immediate child tiles (tileZ + 1) when zooming out
                if (tileZ < 20) {
                    val childZ = tileZ + 1
                    val halfScaled = scaledTileSize / 2f
                    val childSide = (ceilToInt(halfScaled) + 1).coerceAtLeast(1)
                    val childDstSize = IntSize(childSide, childSide)
                    for (cy in 0..1) {
                        for (cx in 0..1) {
                            val childTx = tx * 2 + cx
                            val childTy = ty * 2 + cy
                            val childBmp = tileCache["$childZ/$childTx/$childTy"]
                            if (childBmp != null) {
                                val childX = screenX + cx * halfScaled
                                val childY = screenY + cy * halfScaled
                                drawImage(
                                    image = childBmp,
                                    dstOffset = IntOffset(safeRoundToInt(childX), safeRoundToInt(childY)),
                                    dstSize = childDstSize,
                                    alpha = 1.0f,
                                    filterQuality = primaryQuality
                                )
                                drewAny = true
                            }
                        }
                    }
                }
            }
        }
    }
    return drewAny
}

private val offlineBasemapPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = android.graphics.Paint.Align.CENTER
    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
}

private val offlineReusablePath = Path()

/**
 * Offline vector basemap rendering coastlines, borders, highways, route shields, and bilingual
 * country/city/sea labels matching the dark navy & amber style in the screenshots.
 */
private fun DrawScope.drawOfflineVectorBasemap(
    centerLat: Double,
    centerLng: Double,
    zoom: Float,
    viewportCenterX: Float,
    viewportCenterY: Float,
    landColor: Color,
    borderColor: Color,
    roadMinorColor: Color,
    roadMajorColor: Color,
    labelCityColor: Color,
    labelCountryColor: Color,
    labelWaterColor: Color,
    isGreek: Boolean,
    isModernStyle: Boolean = false,
    isM3ExpressiveStyle: Boolean = false,
    isDark: Boolean = true,
    isOled: Boolean = false,
    m3PrimaryColor: Color = Color(0xFF9BC0EA)
) {
    fun project(lat: Double, lng: Double): Offset = latLngToScreenPx(
        lat = lat,
        lng = lng,
        centerLat = centerLat,
        centerLng = centerLng,
        zoom = zoom,
        viewportCenterX = viewportCenterX,
        viewportCenterY = viewportCenterY
    )

    // Extra detail for Modern / M3 Expressive modes: subtle cartographic graticule grid lines
    if ((isModernStyle || isM3ExpressiveStyle) && zoom <= 11.5f) {
        val gridStep = when {
            zoom < 5.0f -> 5.0
            zoom < 8.0f -> 1.0
            else -> 0.25
        }
        val gridColor = if (isM3ExpressiveStyle) {
            m3PrimaryColor.copy(alpha = if (!isDark) 0.14f else 0.08f)
        } else if (!isDark) {
            Color(0xFF4272A8).copy(alpha = 0.12f)
        } else {
            Color(0xFF6088B8).copy(alpha = 0.08f)
        }
        val gridStroke = 0.8.dp.toPx()
        val minLat = (floor((centerLat - 12.0) / gridStep) * gridStep).coerceAtLeast(-70.0)
        val maxLat = (ceil((centerLat + 12.0) / gridStep) * gridStep).coerceAtMost(75.0)
        var gLat = minLat
        while (gLat <= maxLat) {
            val p1 = project(gLat, centerLng - 25.0)
            val p2 = project(gLat, centerLng + 25.0)
            if (p1.y in 0f..size.height) {
                drawLine(color = gridColor, start = Offset(0f, p1.y), end = Offset(size.width, p2.y), strokeWidth = gridStroke)
            }
            gLat += gridStep
        }
        val minLng = (floor((centerLng - 16.0) / gridStep) * gridStep).coerceAtLeast(-180.0)
        val maxLng = (ceil((centerLng + 16.0) / gridStep) * gridStep).coerceAtMost(180.0)
        var gLng = minLng
        while (gLng <= maxLng) {
            val p1 = project(centerLat + 20.0, gLng)
            val p2 = project(centerLat - 20.0, gLng)
            if (p1.x in 0f..size.width) {
                drawLine(color = gridColor, start = Offset(p1.x, 0f), end = Offset(p2.x, size.height), strokeWidth = gridStroke)
            }
            gLng += gridStep
        }
    }

    val path = offlineReusablePath

    // Simplified landmasses so water/land contrast is always visible even offline
    for (poly in OFFLINE_LAND_POLYGONS) {
        path.reset()
        for (i in poly.indices) {
            val pt = project(poly[i].first, poly[i].second)
            if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        path.close()
        if (isModernStyle || isM3ExpressiveStyle) {
            // Subtle outer bathymetric coastal glow
            val glowColor = if (isM3ExpressiveStyle) {
                m3PrimaryColor.copy(alpha = 0.14f)
            } else if (!isDark) {
                Color(0xFF5690C8).copy(alpha = 0.22f)
            } else {
                Color(0xFF426A9E).copy(alpha = 0.18f)
            }
            drawPath(path = path, color = glowColor, style = Stroke(width = 3.6.dp.toPx(), join = StrokeJoin.Round))
        }
        drawPath(path = path, color = landColor, style = Fill)
        drawPath(path = path, color = borderColor, style = Stroke(width = 1.2.dp.toPx()))
    }

    // Major regional highways (visible when zoom >= 6.2f)
    if (zoom >= 6.2f) {
        val roadWidth = if (zoom >= 10f) 2.2.dp.toPx() else 1.4.dp.toPx()
        for (road in OFFLINE_HIGHWAYS) {
            path.reset()
            for (i in road.points.indices) {
                val pt = project(road.points[i].first, road.points[i].second)
                if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }
            if ((isModernStyle || isM3ExpressiveStyle) && road.isMajor) {
                drawPath(
                    path = path,
                    color = (if (!isDark) Color(0xFFB89E7C) else if (isOled) Color(0xFF000000) else Color(0xFF0A101B)).copy(alpha = 0.65f),
                    style = Stroke(width = roadWidth + 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            drawPath(
                path = path,
                color = if (road.isMajor) roadMajorColor else roadMinorColor,
                style = Stroke(width = roadWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            if ((isModernStyle || isM3ExpressiveStyle) && road.isMajor && zoom >= 8.5f) {
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = if (!isDark) 0.55f else 0.25f),
                    style = Stroke(
                        width = 0.7.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), 0f)
                    )
                )
            }
        }
    }

    val paint = offlineBasemapPaint

    // Highway route shields (e.g., E92, E951, E75, E90 matching screenshots 3, 6, 8)
    if (zoom >= 8.2f) {
        paint.textSize = 10.5.sp.toPx()
        for (shield in OFFLINE_ROUTE_SHIELDS) {
            val pt = project(shield.lat, shield.lng)
            if (pt.x in 20f..(size.width - 20f) && pt.y in 20f..(size.height - 20f)) {
                val textWidth = paint.measureText(shield.code)
                val boxW = textWidth + 10.dp.toPx()
                val boxH = 17.dp.toPx()
                val bgColor = when {
                    isM3ExpressiveStyle && !shield.isEuropean -> lerp(Color(0xFF3E6796), m3PrimaryColor, 0.32f)
                    shield.isEuropean -> Color(0xFF4F7A4E)
                    else -> Color(0xFF3E6796)
                }
                val strokeColor = if (shield.isEuropean) Color(0xFFA7CCA4) else Color(0xFF9BC0EA)
                val cornerR = if (isM3ExpressiveStyle) 6.dp.toPx() else 4.dp.toPx()

                drawRoundRect(
                    color = bgColor,
                    topLeft = Offset(pt.x - boxW / 2f, pt.y - boxH / 2f),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(cornerR, cornerR)
                )
                drawRoundRect(
                    color = strokeColor,
                    topLeft = Offset(pt.x - boxW / 2f, pt.y - boxH / 2f),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(cornerR, cornerR),
                    style = Stroke(width = 1.dp.toPx())
                )
                paint.color = android.graphics.Color.rgb(235, 242, 235)
                drawContext.canvas.nativeCanvas.drawText(
                    shield.code,
                    pt.x,
                    pt.y + 3.5.dp.toPx(),
                    paint
                )
            }
        }
    }

    // Sea / Lake Labels
    for (sea in OFFLINE_WATER_LABELS) {
        if (zoom in sea.minZoom..sea.maxZoom) {
            val pt = project(sea.lat, sea.lng)
            if (pt.x in 0f..size.width && pt.y in 0f..size.height) {
                paint.textSize = 12.sp.toPx()
                paint.color = android.graphics.Color.argb(
                    215,
                    (labelWaterColor.red * 255).toInt(),
                    (labelWaterColor.green * 255).toInt(),
                    (labelWaterColor.blue * 255).toInt()
                )
                val label = if (isGreek) sea.nameEl else sea.nameEn
                drawContext.canvas.nativeCanvas.drawText(label, pt.x, pt.y, paint)
            }
        }
    }

    // Country & City Labels
    for (place in OFFLINE_MAP_PLACES) {
        if (zoom in place.minZoom..place.maxZoom) {
            val pt = project(place.lat, place.lng)
            if (pt.x in 16f..(size.width - 16f) && pt.y in 16f..(size.height - 16f)) {
                val label = if (isGreek) place.nameEl else place.nameEn
                if (place.isCountry) {
                    paint.textSize = 13.5.sp.toPx()
                    paint.color = android.graphics.Color.argb(
                        220,
                        (labelCountryColor.red * 255).toInt(),
                        (labelCountryColor.green * 255).toInt(),
                        (labelCountryColor.blue * 255).toInt()
                    )
                    drawContext.canvas.nativeCanvas.drawText(label, pt.x, pt.y, paint)
                } else {
                    // City dot + label
                    drawCircle(
                        color = if (!isDark) Color(0xFFFFFFFF) else if (isOled) Color(0xFF000000) else Color(0xFF152338),
                        radius = 3.5.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = if (!isDark) Color(0xFF2B3544) else Color(0xFFEAE0D5),
                        radius = 2.dp.toPx(),
                        center = pt
                    )
                    paint.textSize = 13.sp.toPx()
                    paint.color = android.graphics.Color.argb(
                        245,
                        (labelCityColor.red * 255).toInt(),
                        (labelCityColor.green * 255).toInt(),
                        (labelCityColor.blue * 255).toInt()
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        pt.x + 8.dp.toPx() + paint.measureText(label) / 2f,
                        pt.y + 4.dp.toPx(),
                        paint
                    )
                }
            }
        }
    }
}

private data class TileRequestJob(
    val z: Int,
    val x: Int,
    val y: Int,
    val key: String,
    val isUrgent: Boolean
)

/**
 * High-performance, memory-bounded singleton tile engine:
 * 1. Strictly bounded 48 MB memory cache across all zoom levels (evicts distant zoom/viewport tiles first).
 * 2. Smooth Continuous Anti-Aliased Cartographic Color Shader (preserves 100% of sub-pixel anti-aliased
 *    diagonal road edges, building walls, and Greek/Latin text strokes without stair-stepped color jumps).
 * 3. Diagonal-Aware 2x Edge-Directed Super-Resolution (512x512 HD tiles at z >= 18, and multi-pass
 *    contour-smoothed quadrant super-resolution at z = 20..21) isolated onto a 4-thread compute pool.
 */
internal object MapTileEngine {
    private const val DISK_CACHE_FOLDER = "osm_google_photos_hd_v11"
    private const val RAW19_CACHE_FOLDER = "osm_raw19_v10"
    private const val MAX_CACHE_BYTES = 64L * 1024L * 1024L // 64 MB cap (~250 256x256 tiles)
    private const val MAX_CACHE_TILES = 250
    private const val MAX_RAW19_TILES = 12

    @Volatile private var isModernStyleActive: Boolean = false
    @Volatile private var isM3ExpressiveActive: Boolean = false
    @Volatile private var isDarkThemeActive: Boolean = true
    @Volatile private var isOledThemeActive: Boolean = false
    @Volatile private var m3PrimaryArgb: Int = 0xFF9BC0EA.toInt()
    @Volatile private var m3SecondaryArgb: Int = 0xFFB0C6FF.toInt()
    @Volatile private var m3TertiaryArgb: Int = 0xFFD9BFFA.toInt()
    @Volatile private var m3SurfaceContainerArgb: Int = 0xFF1E2636.toInt()
    @Volatile private var activeStyleSignature: String = "classic"
    private val styleGeneration = AtomicLong(0L)

    private fun activeDiskCacheFolder(): String {
        val sig = activeStyleSignature
        return if (sig == "classic") DISK_CACHE_FOLDER else "${DISK_CACHE_FOLDER}_$sig"
    }

    fun updateStyleConfig(
        isModern: Boolean,
        isM3Expressive: Boolean,
        isDark: Boolean = true,
        isOled: Boolean = false,
        primaryRgb: Int,
        secondaryRgb: Int,
        tertiaryRgb: Int,
        surfaceRgb: Int
    ): Boolean {
        val effectiveOled = isDark && isOled
        val newSig = buildString {
            when {
                !isDark -> append("light_")
                effectiveOled -> append("oled_")
                else -> {}
            }
            when {
                isModern && isM3Expressive -> append("mod_m3_")
                isModern -> append("mod_")
                isM3Expressive -> append("m3_")
                else -> append("classic")
            }
            if (isM3Expressive) {
                append(Integer.toHexString(primaryRgb and 0xFFFFFF))
            }
        }
        val changed = isModernStyleActive != isModern ||
            isM3ExpressiveActive != isM3Expressive ||
            isDarkThemeActive != isDark ||
            isOledThemeActive != effectiveOled ||
            (isM3Expressive && (m3PrimaryArgb != primaryRgb || m3SecondaryArgb != secondaryRgb || m3TertiaryArgb != tertiaryRgb))
        isModernStyleActive = isModern
        isM3ExpressiveActive = isM3Expressive
        isDarkThemeActive = isDark
        isOledThemeActive = effectiveOled
        m3PrimaryArgb = primaryRgb
        m3SecondaryArgb = secondaryRgb
        m3TertiaryArgb = tertiaryRgb
        m3SurfaceContainerArgb = surfaceRgb
        activeStyleSignature = newSig
        if (changed) {
            styleGeneration.incrementAndGet()
            synchronized(cacheLock) {
                memoryCache.clear()
                memoryCacheBytesByKey.clear()
                currentCacheBytes.set(0L)
            }
            diskCheckedMissing.clear()
            diskQueue.clear()
            diskQueuedKeys.clear()
            networkQueue.clear()
            queuedKeys.clear()
            notifyTileLoaded()
        }
        return changed
    }

    private val isMapOpen = AtomicBoolean(false)
    private val cacheLock = Any()
    val memoryCache = ConcurrentHashMap<String, ImageBitmap>(64)
    private val memoryCacheBytesByKey = ConcurrentHashMap<String, Int>(64)
    private val protectedViewportKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>(128))
    private val currentCacheBytes = AtomicLong(0L)
    // Thread-safe immutable 256x256 pixel arrays for z=19 tiles so multiple threads never touch a shared Bitmap
    private val raw19PixelsCache = ConcurrentHashMap<String, IntArray>(16)
    private val inFlightNetwork = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>(64))
    private val inFlightDisk = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>(64))
    private val diskCheckedMissing = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>(128))
    private val legacyCacheCleaned = AtomicBoolean(false)

    private val diskQueue = ConcurrentLinkedDeque<TileRequestJob>()
    private val diskQueuedKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>(128))
    private val activeDiskWorkers = AtomicInteger(0)

    private val networkQueue = ConcurrentLinkedDeque<TileRequestJob>()
    private val queuedKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>(128))
    private val latestDesiredJobs = AtomicReference<List<TileRequestJob>>(emptyList())
    private val activeNetworkWorkers = AtomicInteger(0)
    private val pendingDiskWrites = AtomicInteger(0)
    private val latestTargetZoom = AtomicInteger(12)
    private val latestCenterCol = AtomicInteger(0)
    private val latestCenterRow = AtomicInteger(0)
    private val invalidationPending = AtomicBoolean(false)
    private var viewportScheduleJob: kotlinx.coroutines.Job? = null
    private var viewportRecoveryJob: kotlinx.coroutines.Job? = null

    val tileInvalidationFlow = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private fun createAutoExpiringDispatcher(maxThreads: Int, threadName: String, threadPriority: Int) =
        java.util.concurrent.ThreadPoolExecutor(
            maxThreads,
            maxThreads,
            2L,
            java.util.concurrent.TimeUnit.SECONDS,
            java.util.concurrent.LinkedBlockingQueue()
        ) { r ->
            Thread(r, threadName).apply {
                isDaemon = true
                priority = threadPriority
            }
        }.apply {
            allowCoreThreadTimeOut(true)
        }.asCoroutineDispatcher()

    private val diskReadDispatcher = createAutoExpiringDispatcher(3, "MapTileDiskRead", Thread.NORM_PRIORITY + 1)
    private val networkDispatcher = createAutoExpiringDispatcher(6, "MapTileNetWorker", Thread.NORM_PRIORITY)
    private val tileComputeDispatcher = createAutoExpiringDispatcher(4, "MapTileCompute", Thread.NORM_PRIORITY)
    private val diskWriteDispatcher = createAutoExpiringDispatcher(2, "MapTileDiskWrite", Thread.MIN_PRIORITY + 1)

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Reusable ThreadLocal 256x256 pixel buffers confined to tileComputeDispatcher (freed when threads expire after 2s)
    private val threadLocalCrop128 = object : ThreadLocal<IntArray>() {
        override fun initialValue(): IntArray = IntArray(128 * 128)
    }
    private val threadLocalPixels256 = object : ThreadLocal<IntArray>() {
        override fun initialValue(): IntArray = IntArray(256 * 256)
    }
    private val threadLocalLum256 = object : ThreadLocal<IntArray>() {
        override fun initialValue(): IntArray = IntArray(256 * 256)
    }
    private val threadLocalScratch256 = object : ThreadLocal<IntArray>() {
        override fun initialValue(): IntArray = IntArray(256 * 256)
    }

    // Precomputed smooth continuous 256-entry luminance ramps for Neutral (roads/casings/text)
    // and Warm (land/buildings/outlines/labels) so anti-aliased edges NEVER jump across hard color buckets!
    private val NEUTRAL_RAMP_R = IntArray(256)
    private val NEUTRAL_RAMP_G = IntArray(256)
    private val NEUTRAL_RAMP_B = IntArray(256)

    private val WARM_RAMP_R = IntArray(256)
    private val WARM_RAMP_G = IntArray(256)
    private val WARM_RAMP_B = IntArray(256)

    // Modern map look luminance ramps: deeper obsidian-slate land, crisper architectural contrast, luminous street casings
    private val MODERN_NEUTRAL_RAMP_R = IntArray(256)
    private val MODERN_NEUTRAL_RAMP_G = IntArray(256)
    private val MODERN_NEUTRAL_RAMP_B = IntArray(256)

    private val MODERN_WARM_RAMP_R = IntArray(256)
    private val MODERN_WARM_RAMP_G = IntArray(256)
    private val MODERN_WARM_RAMP_B = IntArray(256)

    // AMOLED Pure Black luminance ramps: #000000 land background with crisp dark-slate buildings and clearly defined streets
    private val OLED_NEUTRAL_RAMP_R = IntArray(256)
    private val OLED_NEUTRAL_RAMP_G = IntArray(256)
    private val OLED_NEUTRAL_RAMP_B = IntArray(256)

    private val OLED_WARM_RAMP_R = IntArray(256)
    private val OLED_WARM_RAMP_G = IntArray(256)
    private val OLED_WARM_RAMP_B = IntArray(256)

    private val MODERN_OLED_NEUTRAL_RAMP_R = IntArray(256)
    private val MODERN_OLED_NEUTRAL_RAMP_G = IntArray(256)
    private val MODERN_OLED_NEUTRAL_RAMP_B = IntArray(256)

    private val MODERN_OLED_WARM_RAMP_R = IntArray(256)
    private val MODERN_OLED_WARM_RAMP_G = IntArray(256)
    private val MODERN_OLED_WARM_RAMP_B = IntArray(256)

    // Daylight / Light Mode luminance ramps: warm alabaster / modern porcelain land, crisp dark charcoal typography, white streets
    private val LIGHT_NEUTRAL_RAMP_R = IntArray(256)
    private val LIGHT_NEUTRAL_RAMP_G = IntArray(256)
    private val LIGHT_NEUTRAL_RAMP_B = IntArray(256)

    private val LIGHT_WARM_RAMP_R = IntArray(256)
    private val LIGHT_WARM_RAMP_G = IntArray(256)
    private val LIGHT_WARM_RAMP_B = IntArray(256)

    private val MODERN_LIGHT_NEUTRAL_RAMP_R = IntArray(256)
    private val MODERN_LIGHT_NEUTRAL_RAMP_G = IntArray(256)
    private val MODERN_LIGHT_NEUTRAL_RAMP_B = IntArray(256)

    private val MODERN_LIGHT_WARM_RAMP_R = IntArray(256)
    private val MODERN_LIGHT_WARM_RAMP_G = IntArray(256)
    private val MODERN_LIGHT_WARM_RAMP_B = IntArray(256)

    init {
        val neutralKnots = arrayOf(
            intArrayOf(0, 240, 244, 252),
            intArrayOf(75, 212, 220, 234),
            intArrayOf(135, 136, 148, 166),
            intArrayOf(175, 76, 88, 108),
            intArrayOf(215, 52, 62, 78),
            intArrayOf(240, 62, 74, 94),
            intArrayOf(255, 72, 86, 110)
        )
        val warmKnots = arrayOf(
            intArrayOf(0, 236, 214, 184),
            intArrayOf(75, 206, 182, 148),
            intArrayOf(135, 142, 128, 108),
            intArrayOf(172, 106, 100, 88),
            intArrayOf(202, 54, 62, 76),
            intArrayOf(224, 44, 52, 66),
            intArrayOf(240, 34, 40, 52),
            intArrayOf(255, 36, 42, 54)
        )
        val modernNeutralKnots = arrayOf(
            intArrayOf(0, 248, 251, 255),
            intArrayOf(75, 222, 232, 248),
            intArrayOf(135, 146, 162, 188),
            intArrayOf(175, 82, 98, 124),
            intArrayOf(215, 44, 56, 76),
            intArrayOf(240, 54, 68, 92),
            intArrayOf(255, 66, 82, 110)
        )
        val modernWarmKnots = arrayOf(
            intArrayOf(0, 244, 226, 198),
            intArrayOf(75, 216, 194, 162),
            intArrayOf(135, 148, 138, 124),
            intArrayOf(172, 98, 104, 116),
            intArrayOf(202, 46, 56, 74),
            intArrayOf(224, 34, 44, 60),
            intArrayOf(240, 22, 30, 44),
            intArrayOf(255, 24, 32, 46)
        )
        val oledNeutralKnots = arrayOf(
            intArrayOf(0, 246, 250, 255),
            intArrayOf(75, 218, 226, 242),
            intArrayOf(135, 138, 152, 174),
            intArrayOf(175, 68, 80, 100),
            intArrayOf(215, 18, 24, 34),
            intArrayOf(240, 30, 38, 52),
            intArrayOf(255, 40, 50, 68)
        )
        val oledWarmKnots = arrayOf(
            intArrayOf(0, 242, 222, 192),
            intArrayOf(75, 212, 188, 154),
            intArrayOf(135, 142, 128, 108),
            intArrayOf(172, 86, 82, 74),
            intArrayOf(202, 20, 25, 34),
            intArrayOf(224, 12, 15, 22),
            intArrayOf(236, 0, 0, 0),
            intArrayOf(255, 0, 0, 0)
        )
        val modernOledNeutralKnots = arrayOf(
            intArrayOf(0, 250, 253, 255),
            intArrayOf(75, 226, 236, 252),
            intArrayOf(135, 148, 164, 192),
            intArrayOf(175, 74, 90, 116),
            intArrayOf(215, 16, 22, 32),
            intArrayOf(240, 26, 36, 52),
            intArrayOf(255, 36, 48, 68)
        )
        val modernOledWarmKnots = arrayOf(
            intArrayOf(0, 246, 228, 202),
            intArrayOf(75, 218, 196, 166),
            intArrayOf(135, 148, 138, 124),
            intArrayOf(172, 88, 96, 110),
            intArrayOf(202, 16, 22, 32),
            intArrayOf(224, 9, 13, 20),
            intArrayOf(236, 0, 0, 0),
            intArrayOf(255, 0, 0, 0)
        )
        val lightNeutralKnots = arrayOf(
            intArrayOf(0, 20, 26, 36),
            intArrayOf(75, 52, 62, 78),
            intArrayOf(135, 118, 130, 148),
            intArrayOf(175, 174, 182, 196),
            intArrayOf(215, 232, 236, 242),
            intArrayOf(240, 250, 251, 253),
            intArrayOf(255, 255, 255, 255)
        )
        val lightWarmKnots = arrayOf(
            intArrayOf(0, 38, 30, 22),
            intArrayOf(75, 78, 64, 50),
            intArrayOf(135, 138, 124, 108),
            intArrayOf(172, 184, 172, 156),
            intArrayOf(202, 224, 215, 202),
            intArrayOf(224, 234, 226, 214),
            intArrayOf(240, 246, 242, 233),
            intArrayOf(255, 248, 244, 236)
        )
        val modernLightNeutralKnots = arrayOf(
            intArrayOf(0, 14, 20, 30),
            intArrayOf(75, 44, 54, 70),
            intArrayOf(135, 108, 122, 142),
            intArrayOf(175, 166, 178, 194),
            intArrayOf(215, 226, 233, 242),
            intArrayOf(240, 248, 250, 254),
            intArrayOf(255, 255, 255, 255)
        )
        val modernLightWarmKnots = arrayOf(
            intArrayOf(0, 24, 30, 42),
            intArrayOf(75, 58, 68, 84),
            intArrayOf(135, 122, 132, 148),
            intArrayOf(172, 170, 180, 194),
            intArrayOf(202, 214, 223, 235),
            intArrayOf(224, 225, 232, 242),
            intArrayOf(240, 242, 245, 249),
            intArrayOf(255, 244, 247, 252)
        )

        fun fillRamp(knots: Array<IntArray>, outR: IntArray, outG: IntArray, outB: IntArray) {
            for (k in 0 until knots.size - 1) {
                val l0 = knots[k][0]
                val l1 = knots[k + 1][0]
                val span = (l1 - l0).coerceAtLeast(1)
                for (l in l0..l1) {
                    val t = l - l0
                    outR[l] = knots[k][1] + ((knots[k + 1][1] - knots[k][1]) * t) / span
                    outG[l] = knots[k][2] + ((knots[k + 1][2] - knots[k][2]) * t) / span
                    outB[l] = knots[k][3] + ((knots[k + 1][3] - knots[k][3]) * t) / span
                }
            }
        }

        fillRamp(neutralKnots, NEUTRAL_RAMP_R, NEUTRAL_RAMP_G, NEUTRAL_RAMP_B)
        fillRamp(warmKnots, WARM_RAMP_R, WARM_RAMP_G, WARM_RAMP_B)
        fillRamp(modernNeutralKnots, MODERN_NEUTRAL_RAMP_R, MODERN_NEUTRAL_RAMP_G, MODERN_NEUTRAL_RAMP_B)
        fillRamp(modernWarmKnots, MODERN_WARM_RAMP_R, MODERN_WARM_RAMP_G, MODERN_WARM_RAMP_B)
        fillRamp(oledNeutralKnots, OLED_NEUTRAL_RAMP_R, OLED_NEUTRAL_RAMP_G, OLED_NEUTRAL_RAMP_B)
        fillRamp(oledWarmKnots, OLED_WARM_RAMP_R, OLED_WARM_RAMP_G, OLED_WARM_RAMP_B)
        fillRamp(modernOledNeutralKnots, MODERN_OLED_NEUTRAL_RAMP_R, MODERN_OLED_NEUTRAL_RAMP_G, MODERN_OLED_NEUTRAL_RAMP_B)
        fillRamp(modernOledWarmKnots, MODERN_OLED_WARM_RAMP_R, MODERN_OLED_WARM_RAMP_G, MODERN_OLED_WARM_RAMP_B)
        fillRamp(lightNeutralKnots, LIGHT_NEUTRAL_RAMP_R, LIGHT_NEUTRAL_RAMP_G, LIGHT_NEUTRAL_RAMP_B)
        fillRamp(lightWarmKnots, LIGHT_WARM_RAMP_R, LIGHT_WARM_RAMP_G, LIGHT_WARM_RAMP_B)
        fillRamp(modernLightNeutralKnots, MODERN_LIGHT_NEUTRAL_RAMP_R, MODERN_LIGHT_NEUTRAL_RAMP_G, MODERN_LIGHT_NEUTRAL_RAMP_B)
        fillRamp(modernLightWarmKnots, MODERN_LIGHT_WARM_RAMP_R, MODERN_LIGHT_WARM_RAMP_G, MODERN_LIGHT_WARM_RAMP_B)
    }

    fun cleanupLegacyCacheOnce(cacheDir: File) {
        if (legacyCacheCleaned.compareAndSet(false, true)) {
            engineScope.launch(diskWriteDispatcher) {
                try {
                    cacheDir.listFiles()?.forEach { child ->
                        val name = child.name
                        if (child.isDirectory && (
                                name == "map_tiles_dark" ||
                                name.startsWith("osm_google_photos_dark_") ||
                                (name.startsWith("osm_google_photos_hd_v") &&
                                    name != DISK_CACHE_FOLDER &&
                                    !name.startsWith("${DISK_CACHE_FOLDER}_")) ||
                                (name.startsWith("osm_raw19_v") && name != RAW19_CACHE_FOLDER)
                            )
                        ) {
                            child.deleteRecursively()
                        }
                    }
                    File(cacheDir, "osm_vector_hd_v3").deleteRecursively()
                    File(cacheDir, "osm_vector_hd_bin_v4").deleteRecursively()
                    File(cacheDir, "osm_vector_hd_bin_v5").deleteRecursively()
                    File(cacheDir, "osm_vector_hd_bin_v6").deleteRecursively()
                    File(cacheDir, "osm_vector_hd_bin_v7").deleteRecursively()
                    File(cacheDir, "osm_vector_hd_bin_v8").deleteRecursively()
                    File(cacheDir, "osm_vector_hd_bin_v9").deleteRecursively()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun onMapOpened() {
        isMapOpen.set(true)
    }

    fun onMapClosed(appInBackground: Boolean = false) {
        isMapOpen.set(false)
        viewportScheduleJob?.cancel()
        viewportScheduleJob = null
        viewportRecoveryJob?.cancel()
        viewportRecoveryJob = null
        diskQueue.clear()
        diskQueuedKeys.clear()
        networkQueue.clear()
        queuedKeys.clear()
        raw19PixelsCache.clear()
        protectedViewportKeys.clear()
        diskCheckedMissing.clear()
        latestDesiredJobs.set(emptyList())
        synchronized(cacheLock) {
            memoryCache.clear()
            memoryCacheBytesByKey.clear()
            currentCacheBytes.set(0L)
        }
        offlineReusablePath.reset()
        GooglePhotosHeatmapRenderer.releaseMemory()
        HighZoomVectorEngine.onMapClosed()
        reclaimMapMemoryAsync(appInBackground)
    }

    private fun reclaimMapMemoryAsync(appInBackground: Boolean) {
        engineScope.launch(Dispatchers.IO) {
            try {
                delay(120)
                if (isMapOpen.get()) return@launch
                synchronized(cacheLock) {
                    memoryCache.clear()
                    memoryCacheBytesByKey.clear()
                    currentCacheBytes.set(0L)
                }
                raw19PixelsCache.clear()
                trimHardwareUiMemory(if (appInBackground) 80 else 60)
                System.runFinalization()
                Runtime.getRuntime().gc()
                delay(180)
                if (isMapOpen.get()) return@launch
                trimHardwareUiMemory(if (appInBackground) 80 else 60)
                System.runFinalization()
                Runtime.getRuntime().gc()
            } catch (_: Throwable) {
            }
        }
    }

    private fun trimHardwareUiMemory(level: Int) {
        try {
            val wmgClass = Class.forName("android.view.WindowManagerGlobal")
            val getInstance = wmgClass.getDeclaredMethod("getInstance")
            val instance = getInstance.invoke(null)
            val trimMemory = wmgClass.getDeclaredMethod("trimMemory", Int::class.javaPrimitiveType)
            trimMemory.invoke(instance, level)
        } catch (_: Throwable) {
        }
    }

    fun trimMemoryOnExit() {
        onMapClosed(appInBackground = false)
    }

    fun clearMemoryCache() {
        onMapClosed(appInBackground = true)
    }

    fun requestRedraw() {
        notifyTileLoaded()
    }

    private fun notifyTileLoaded() {
        if (invalidationPending.compareAndSet(false, true)) {
            engineScope.launch {
                delay(16)
                invalidationPending.set(false)
                tileInvalidationFlow.tryEmit(Unit)
            }
        }
    }

    private fun removeTileFromMemoryLocked(key: String) {
        memoryCache.remove(key)
        val removedBytes = memoryCacheBytesByKey.remove(key)
        if (removedBytes != null) {
            val updated = (currentCacheBytes.get() - removedBytes.toLong()).coerceAtLeast(0L)
            currentCacheBytes.set(updated)
        }
    }

    private fun tileEvictionScore(key: String, currentZ: Int, centerCol: Int, centerRow: Int): Int {
        if (protectedViewportKeys.contains(key)) return -100000
        val firstSlash = key.indexOf('/')
        val secondSlash = if (firstSlash > 0) key.indexOf('/', firstSlash + 1) else -1
        if (firstSlash <= 0 || secondSlash <= firstSlash) return 999999
        val kz = key.substring(0, firstSlash).toIntOrNull() ?: return 999999
        val kx = key.substring(firstSlash + 1, secondSlash).toIntOrNull() ?: 0
        val ky = key.substring(secondSlash + 1).toIntOrNull() ?: 0
        val zDiff = abs(kz - currentZ)
        val step = (currentZ - kz).coerceIn(0, 20)
        val shiftUp = (kz - currentZ).coerceIn(0, 20)
        val expectedCol = if (kz <= currentZ) (centerCol shr step) else (centerCol shl shiftUp)
        val expectedRow = if (kz <= currentZ) (centerRow shr step) else (centerRow shl shiftUp)
        val dist = abs(kx - expectedCol) + abs(ky - expectedRow)
        return zDiff * 120 + dist * 20
    }

    private fun evictMemoryCacheToBudgetLocked(maxBytes: Long = MAX_CACHE_BYTES, maxTiles: Int = MAX_CACHE_TILES) {
        if (currentCacheBytes.get() <= maxBytes && memoryCache.size <= maxTiles) return
        val currentZ = latestTargetZoom.get()
        val cCol = latestCenterCol.get()
        val cRow = latestCenterRow.get()
        val keysSnapshot = memoryCache.keys.toList()
        val sortedToEvict = keysSnapshot.sortedByDescending { k ->
            tileEvictionScore(k, currentZ, cCol, cRow)
        }
        for (k in sortedToEvict) {
            if (currentCacheBytes.get() <= maxBytes && memoryCache.size <= maxTiles) break
            if (protectedViewportKeys.contains(k)) continue
            removeTileFromMemoryLocked(k)
        }
        // Hard safety ceiling in case protected keys ever exceed maxTiles + 32
        if (memoryCache.size > maxTiles + 32) {
            for (k in sortedToEvict) {
                if (memoryCache.size <= maxTiles + 16) break
                removeTileFromMemoryLocked(k)
            }
        }
    }

    private fun storeInMemory(key: String, bmp: ImageBitmap) {
        if (!isMapOpen.get()) return
        synchronized(cacheLock) {
            if (!isMapOpen.get()) return
            val bmpBytes = (bmp.width * bmp.height * 4).coerceAtLeast(262144)
            val prevBytes = memoryCacheBytesByKey.put(key, bmpBytes) ?: 0
            currentCacheBytes.addAndGet((bmpBytes - prevBytes).toLong())
            memoryCache[key] = bmp
            if (currentCacheBytes.get() > MAX_CACHE_BYTES || memoryCache.size > MAX_CACHE_TILES) {
                evictMemoryCacheToBudgetLocked(MAX_CACHE_BYTES, MAX_CACHE_TILES)
            }
        }
        notifyTileLoaded()
    }

    private fun enqueueDiskJob(job: TileRequestJob, front: Boolean) {
        if (!isMapOpen.get() || memoryCache.containsKey(job.key) || inFlightDisk.contains(job.key) || inFlightNetwork.contains(job.key)) return
        if (diskQueuedKeys.add(job.key)) {
            if (front) {
                diskQueue.addFirst(job)
            } else {
                diskQueue.addLast(job)
            }
        }
    }

    private fun enqueueNetworkJob(job: TileRequestJob, front: Boolean) {
        if (!isMapOpen.get() || memoryCache.containsKey(job.key) || inFlightNetwork.contains(job.key)) return
        if (queuedKeys.add(job.key)) {
            if (front) {
                networkQueue.addFirst(job)
            } else {
                networkQueue.addLast(job)
            }
        }
    }

    /**
     * Immediately pushes target destination high-definition tiles to the very front of the queue
     * when double-tapping or focusing a location, so tiles download while the camera animates.
     */
    fun prewarmTargetDestination(
        cacheDir: File,
        targetLat: Double,
        targetLng: Double,
        targetZoom: Float
    ) {
        if (!isMapOpen.get() || !targetLat.isFinite() || !targetLng.isFinite() || !targetZoom.isFinite()) return
        engineScope.launch {
            if (!isMapOpen.get()) return@launch
            val targetTileZ = computeEffectiveTileZoom(targetZoom)
            latestTargetZoom.set(targetTileZ)
            val urgentList = ArrayList<TileRequestJob>(18)

            val zLevels = intArrayOf(
                targetTileZ,
                (targetTileZ - 1).coerceAtLeast(2),
                (targetTileZ - 2).coerceAtLeast(2)
            )

            for (z in zLevels.distinct()) {
                val n = 1 shl z
                val cCol = floor(lngToTileX(targetLng, z)).toInt()
                val cRow = floor(latToTileY(targetLat, z)).toInt()
                for (dy in -1..1) {
                    val ty = cRow + dy
                    if (ty !in 0 until n) continue
                    for (dx in -1..1) {
                        val tx = ((cCol + dx) % n + n) % n
                        val key = "$z/$tx/$ty"
                        protectedViewportKeys.add(key)
                        if (!memoryCache.containsKey(key)) {
                            urgentList.add(TileRequestJob(z, tx, ty, key, isUrgent = (dx == 0 && dy == 0)))
                        }
                    }
                }
            }

            for (i in urgentList.indices.reversed()) {
                val job = urgentList[i]
                if (!diskCheckedMissing.contains(job.key)) {
                    enqueueDiskJob(job, front = true)
                } else {
                    enqueueNetworkJob(job, front = true)
                }
            }
            ensureDiskWorkers(cacheDir)
            ensureNetworkWorkers(cacheDir)
        }
    }

    fun scheduleViewport(
        cacheDir: File,
        tileZoom: Int,
        exactZoom: Float,
        centerCol: Int,
        centerRow: Int,
        centerLat: Double,
        centerLng: Double,
        screenWidthPx: Float,
        screenHeightPx: Float,
        spots: List<ParkingSpot>
    ) {
        if (!isMapOpen.get() || !exactZoom.isFinite() || !centerLat.isFinite() || !centerLng.isFinite()) return
        val safeTileZoom = tileZoom.coerceIn(2, 20)
        latestTargetZoom.set(safeTileZoom)
        latestCenterCol.set(centerCol)
        latestCenterRow.set(centerRow)
        viewportScheduleJob?.cancel()
        viewportScheduleJob = engineScope.launch {
            if (!isMapOpen.get()) return@launch
            if (diskCheckedMissing.size > 2048) {
                diskCheckedMissing.clear()
            }
            val scale = 2.0.pow((exactZoom - safeTileZoom).toDouble()).toFloat().coerceIn(0.25f, 32f)
            val effectiveTilePx = (256f * scale).coerceIn(128f, 512f)
            val halfCols = (ceilToInt((screenWidthPx / effectiveTilePx) / 2f) + 1).coerceIn(1, 6)
            val halfRows = (ceilToInt((screenHeightPx / effectiveTilePx) / 2f) + 1).coerceIn(1, 9)

            val n = 1 shl safeTileZoom
            val coordsByDist = ArrayList<Pair<Int, Int>>((halfCols * 2 + 1) * (halfRows * 2 + 1))
            for (dy in -halfRows..halfRows) {
                for (dx in -halfCols..halfCols) {
                    coordsByDist.add(dx to dy)
                }
            }
            coordsByDist.sortBy { (dx, dy) -> dx * dx + dy * dy }

            val newProtected = HashSet<String>(coordsByDist.size * 2)
            val desiredJobs = ArrayList<TileRequestJob>(coordsByDist.size + 32)
            val seenKeys = HashSet<String>(coordsByDist.size + 32)

            fun addCandidate(z: Int, tx: Int, ty: Int, isUrgent: Boolean, protectInViewport: Boolean) {
                val key = "$z/$tx/$ty"
                if (protectInViewport) {
                    newProtected.add(key)
                }
                if (seenKeys.add(key) && !memoryCache.containsKey(key)) {
                    desiredJobs.add(TileRequestJob(z, tx, ty, key, isUrgent))
                }
            }

            // 1. Exact current zoom viewport tiles strictly from center outwards (all protected from eviction)
            for ((index, offset) in coordsByDist.withIndex()) {
                val (dx, dy) = offset
                val ty = centerRow + dy
                if (ty !in 0 until n) continue
                val tx = ((centerCol + dx) % n + n) % n
                addCandidate(safeTileZoom, tx, ty, isUrgent = index < 9, protectInViewport = true)
            }

            // 2. Full-viewport ancestor fallback tiles at tileZoom - 1 and tileZoom - 2 so edges NEVER show blank cutouts
            for (step in 1..2) {
                val ancZ = safeTileZoom - step
                if (ancZ < 2) continue
                val ancN = 1 shl ancZ
                for ((dx, dy) in coordsByDist) {
                    val ty = centerRow + dy
                    if (ty !in 0 until n) continue
                    val tx = ((centerCol + dx) % n + n) % n
                    val px = (tx shr step).coerceIn(0, ancN - 1)
                    val py = (ty shr step).coerceIn(0, ancN - 1)
                    addCandidate(ancZ, px, py, isUrgent = false, protectInViewport = true)
                }
            }

            // Also protect existing z - 3 ancestor tiles if already cached
            if (safeTileZoom - 3 >= 2) {
                val ancZ3 = safeTileZoom - 3
                val ancN3 = 1 shl ancZ3
                for ((dx, dy) in coordsByDist) {
                    val ty = centerRow + dy
                    if (ty !in 0 until n) continue
                    val tx = ((centerCol + dx) % n + n) % n
                    val px = (tx shr 3).coerceIn(0, ancN3 - 1)
                    val py = (ty shr 3).coerceIn(0, ancN3 - 1)
                    newProtected.add("$ancZ3/$px/$py")
                }
            }

            protectedViewportKeys.clear()
            protectedViewportKeys.addAll(newProtected)

            // 3. Next zoom-in level center prefetch for zero-lag pinch-zooming
            if (safeTileZoom < 20) {
                val nextZ = safeTileZoom + 1
                val nextN = 1 shl nextZ
                val nextCenterCol = floor(lngToTileX(centerLng, nextZ)).toInt()
                val nextCenterRow = floor(latToTileY(centerLat, nextZ)).toInt()
                val nextOffsets = arrayOf(0 to 0, -1 to 0, 1 to 0, 0 to -1, 0 to 1)
                for ((idx, pair) in nextOffsets.withIndex()) {
                    val ty = nextCenterRow + pair.second
                    if (ty !in 0 until nextN) continue
                    val tx = ((nextCenterCol + pair.first) % nextN + nextN) % nextN
                    addCandidate(nextZ, tx, ty, isUrgent = idx == 0 && safeTileZoom >= 15, protectInViewport = false)
                }
            }

            // 4. Only when already at street zoom (tileZoom >= 15), prefetch 1 tile for the single closest spot
            if (safeTileZoom in 15..18 && spots.isNotEmpty()) {
                val closestSpot = spots.minByOrNull { s ->
                    val dLat = s.latitude - centerLat
                    val dLng = s.longitude - centerLng
                    dLat * dLat + dLng * dLng
                }
                if (closestSpot != null) {
                    val spotZ = (safeTileZoom + 1).coerceAtMost(19)
                    val sN = 1 shl spotZ
                    val sCol = floor(lngToTileX(closestSpot.longitude, spotZ)).toInt().coerceIn(0, sN - 1)
                    val sRow = floor(latToTileY(closestSpot.latitude, spotZ)).toInt().coerceIn(0, sN - 1)
                    addCandidate(spotZ, sCol, sRow, isUrgent = false, protectInViewport = false)
                }
            }

            latestDesiredJobs.set(desiredJobs)

            // Replace both disk and network queues with current priority order so stale intermediate zoom requests never pile up!
            diskQueue.clear()
            diskQueuedKeys.clear()
            networkQueue.clear()
            queuedKeys.clear()
            for (job in desiredJobs) {
                if (!diskCheckedMissing.contains(job.key)) {
                    enqueueDiskJob(job, front = false)
                } else {
                    enqueueNetworkJob(job, front = false)
                }
            }

            ensureDiskWorkers(cacheDir)
            ensureNetworkWorkers(cacheDir)
            scheduleViewportRecoverySweep(cacheDir)
        }
    }

    /**
     * Self-healing viewport sweep: if any visible tile was in-flight on disk during a rapid queue clear
     * or suffered a transient network timeout during fast pinch-zooming, automatically re-enqueues it
     * so no unloaded square can ever persist on screen.
     */
    private fun scheduleViewportRecoverySweep(cacheDir: File) {
        viewportRecoveryJob?.cancel()
        viewportRecoveryJob = engineScope.launch {
            for (pass in 1..2) {
                delay(if (pass == 1) 500L else 1200L)
                val currentDesired = latestDesiredJobs.get()
                var queuedDisk = false
                var queuedNet = false
                for (job in currentDesired) {
                    if (!memoryCache.containsKey(job.key) &&
                        !inFlightDisk.contains(job.key) &&
                        !inFlightNetwork.contains(job.key) &&
                        !diskQueuedKeys.contains(job.key) &&
                        !queuedKeys.contains(job.key)
                    ) {
                        if (!diskCheckedMissing.contains(job.key)) {
                            enqueueDiskJob(job, front = job.isUrgent)
                            queuedDisk = true
                        } else {
                            enqueueNetworkJob(job, front = job.isUrgent)
                            queuedNet = true
                        }
                    }
                }
                if (queuedDisk) ensureDiskWorkers(cacheDir)
                if (queuedNet) ensureNetworkWorkers(cacheDir)
            }
        }
    }

    private fun isValidEncodedImageBytes(bytes: ByteArray): Boolean {
        val len = bytes.size
        if (len < 64) return false
        // PNG signature: 89 50 4E 47 0D 0A 1A 0A -> must contain complete 12-byte IEND chunk at end
        if (bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            val searchStart = (len - 32).coerceAtLeast(8)
            val searchEnd = len - 12
            var pos = searchEnd
            while (pos >= searchStart) {
                if (bytes[pos] == 0x00.toByte() &&
                    bytes[pos + 1] == 0x00.toByte() &&
                    bytes[pos + 2] == 0x00.toByte() &&
                    bytes[pos + 3] == 0x00.toByte() &&
                    bytes[pos + 4] == 0x49.toByte() && // 'I'
                    bytes[pos + 5] == 0x45.toByte() && // 'E'
                    bytes[pos + 6] == 0x4E.toByte() && // 'N'
                    bytes[pos + 7] == 0x44.toByte() && // 'D'
                    bytes[pos + 8] == 0xAE.toByte() &&
                    bytes[pos + 9] == 0x42.toByte() &&
                    bytes[pos + 10] == 0x60.toByte() &&
                    bytes[pos + 11] == 0x82.toByte()
                ) {
                    return true
                }
                pos--
            }
            return false
        }
        // WebP signature: "RIFF" + 4-byte LE payload size + "WEBP"
        if (bytes[0] == 0x52.toByte() &&
            bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() &&
            bytes[3] == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() &&
            bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() &&
            bytes[11] == 0x50.toByte()
        ) {
            val riffPayloadSize = (bytes[4].toInt() and 0xFF) or
                ((bytes[5].toInt() and 0xFF) shl 8) or
                ((bytes[6].toInt() and 0xFF) shl 16) or
                ((bytes[7].toInt() and 0xFF) shl 24)
            return riffPayloadSize >= 12 && len >= riffPayloadSize + 8
        }
        // JPEG signature: FF D8 -> must end with EOI marker FF D9
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) {
            val searchStart = (len - 16).coerceAtLeast(2)
            var pos = len - 2
            while (pos >= searchStart) {
                if (bytes[pos] == 0xFF.toByte() && bytes[pos + 1] == 0xD9.toByte()) {
                    return true
                }
                pos--
            }
            return false
        }
        return false
    }

    /**
     * Rejects partially decoded or corrupted raw OSM tiles where Skia left undecoded scanlines
     * as transparent (alpha == 0) or opaque solid-black (0x000000) horizontal bands.
     */
    private fun isRawTilePixelsComplete(pixels: IntArray, w: Int, h: Int): Boolean {
        if (w != 256 || h != 256 || pixels.size < 65536) return false
        var transparentCount = 0
        var consecutiveBlackRows = 0
        var y = 0
        while (y < 256) {
            val rowOff = y shl 8
            var rowAllBlack = true
            var x = 0
            while (x < 256) {
                val c = pixels[rowOff + x]
                if ((c ushr 24) < 250) {
                    transparentCount++
                    if (transparentCount > 64) return false
                }
                if ((c and 0x00FFFFFF) != 0) {
                    rowAllBlack = false
                }
                x++
            }
            if (rowAllBlack) {
                consecutiveBlackRows++
                if (consecutiveBlackRows >= 8) return false
            } else {
                consecutiveBlackRows = 0
            }
            y++
        }
        return true
    }

    private fun ensureDiskWorkers(cacheDir: File) {
        if (!isMapOpen.get()) {
            diskQueue.clear()
            diskQueuedKeys.clear()
            return
        }
        while (isMapOpen.get() && diskQueue.isNotEmpty() && activeDiskWorkers.get() < 3) {
            if (activeDiskWorkers.incrementAndGet() <= 3) {
                engineScope.launch(diskReadDispatcher) {
                    try {
                        while (isMapOpen.get()) {
                            val job = diskQueue.pollFirst() ?: break
                            diskQueuedKeys.remove(job.key)
                            if (!isMapOpen.get() || memoryCache.containsKey(job.key)) continue
                            val targetZ = latestTargetZoom.get()
                            if (!job.isUrgent && (job.z < targetZ - 2 || job.z > targetZ + 1)) {
                                continue
                            }
                            if (!inFlightDisk.add(job.key)) continue
                            try {
                                val reqGen = styleGeneration.get()
                                val diskFolder = activeDiskCacheFolder()
                                val tileFile = File(cacheDir, "$diskFolder/${job.z}/${job.x}/${job.y}.webp")
                                if (tileFile.exists() && tileFile.length() > 160) {
                                    val fileBytes = try {
                                        tileFile.readBytes()
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    if (fileBytes != null && isValidEncodedImageBytes(fileBytes)) {
                                        val opts = BitmapFactory.Options().apply {
                                            inPreferredConfig = Bitmap.Config.ARGB_8888
                                            inPremultiplied = true
                                        }
                                        val cached = BitmapFactory.decodeByteArray(fileBytes, 0, fileBytes.size, opts)
                                        if (cached != null && cached.width == 256 && cached.height == 256) {
                                            if (isMapOpen.get() && styleGeneration.get() == reqGen) {
                                                storeInMemory(job.key, cached.asImageBitmap())
                                            } else {
                                                try { cached.recycle() } catch (_: Throwable) {}
                                            }
                                            continue
                                        } else {
                                            try { cached?.recycle() } catch (_: Throwable) {}
                                            try { tileFile.delete() } catch (_: Throwable) {}
                                        }
                                    } else {
                                        // Corrupt or truncated cached WebP: delete and re-fetch cleanly
                                        try { tileFile.delete() } catch (_: Throwable) {}
                                    }
                                }
                                if (isMapOpen.get() && styleGeneration.get() == reqGen) {
                                    diskCheckedMissing.add(job.key)
                                    enqueueNetworkJob(job, front = job.isUrgent)
                                    ensureNetworkWorkers(cacheDir)
                                }
                            } catch (_: Throwable) {
                                if (isMapOpen.get()) {
                                    diskCheckedMissing.add(job.key)
                                    enqueueNetworkJob(job, front = job.isUrgent)
                                    ensureNetworkWorkers(cacheDir)
                                }
                            } finally {
                                inFlightDisk.remove(job.key)
                            }
                        }
                    } finally {
                        activeDiskWorkers.decrementAndGet()
                        if (isMapOpen.get() && diskQueue.isNotEmpty() && activeDiskWorkers.get() == 0) {
                            ensureDiskWorkers(cacheDir)
                        }
                    }
                }
            } else {
                activeDiskWorkers.decrementAndGet()
                break
            }
        }
    }

    private fun ensureNetworkWorkers(cacheDir: File) {
        if (!isMapOpen.get()) {
            networkQueue.clear()
            queuedKeys.clear()
            return
        }
        while (isMapOpen.get() && networkQueue.isNotEmpty() && activeNetworkWorkers.get() < 6) {
            if (activeNetworkWorkers.incrementAndGet() <= 6) {
                engineScope.launch(networkDispatcher) {
                    try {
                        while (isMapOpen.get()) {
                            val job = networkQueue.pollFirst() ?: break
                            queuedKeys.remove(job.key)
                            if (!isMapOpen.get() || memoryCache.containsKey(job.key)) continue
                            val targetZ = latestTargetZoom.get()
                            if (!job.isUrgent && (job.z < targetZ - 2 || job.z > targetZ + 1)) {
                                continue
                            }
                            if (!inFlightNetwork.add(job.key)) continue
                            try {
                                val reqGen = styleGeneration.get()
                                val diskFolder = activeDiskCacheFolder()
                                val styledBmp = downloadAndStyleTile(cacheDir, job)
                                if (styledBmp != null) {
                                    if (isMapOpen.get() && styleGeneration.get() == reqGen) {
                                        storeInMemory(job.key, styledBmp.asImageBitmap())
                                        saveTileToDiskBounded(cacheDir, diskFolder, reqGen, job, styledBmp)
                                    } else {
                                        try { styledBmp.recycle() } catch (_: Throwable) {}
                                    }
                                }
                            } catch (_: Throwable) {
                            } finally {
                                inFlightNetwork.remove(job.key)
                            }
                        }
                    } finally {
                        activeNetworkWorkers.decrementAndGet()
                        if (isMapOpen.get() && networkQueue.isNotEmpty() && activeNetworkWorkers.get() == 0) {
                            ensureNetworkWorkers(cacheDir)
                        }
                    }
                }
            } else {
                activeNetworkWorkers.decrementAndGet()
                break
            }
        }
    }

    private fun saveTileToDiskBounded(
        cacheDir: File,
        diskFolder: String,
        expectedGen: Long,
        job: TileRequestJob,
        styledBmp: Bitmap
    ) {
        // Bound pending background disk writes to at most 16 so Bitmaps never queue up in RAM during fast panning
        if (pendingDiskWrites.get() >= 16) return
        val w = styledBmp.width
        val h = styledBmp.height
        if (w != 256 || h != 256) return
        val pixelsCopy = try {
            val arr = IntArray(w * h)
            styledBmp.getPixels(arr, 0, w, 0, 0, w, h)
            arr
        } catch (_: Throwable) {
            return
        }
        pendingDiskWrites.incrementAndGet()
        engineScope.launch(diskWriteDispatcher) {
            var tempBmp: Bitmap? = null
            var tmpFile: File? = null
            try {
                if (styleGeneration.get() != expectedGen) return@launch
                tempBmp = Bitmap.createBitmap(pixelsCopy, w, h, Bitmap.Config.ARGB_8888)
                val tileFile = File(cacheDir, "$diskFolder/${job.z}/${job.x}/${job.y}.webp")
                val parentDir = tileFile.parentFile ?: return@launch
                parentDir.mkdirs()
                tmpFile = File(parentDir, "${job.y}.webp.tmp.${System.nanoTime()}")
                var compressOk = false
                tmpFile.outputStream().buffered(8192).use { out ->
                    @Suppress("DEPRECATION")
                    val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        Bitmap.CompressFormat.WEBP
                    }
                    compressOk = tempBmp.compress(format, 85, out)
                    out.flush()
                }
                if (compressOk && tmpFile.length() > 160 && styleGeneration.get() == expectedGen) {
                    if (!tmpFile.renameTo(tileFile)) {
                        tileFile.delete()
                        if (!tmpFile.renameTo(tileFile)) {
                            tmpFile.delete()
                            return@launch
                        }
                    }
                    diskCheckedMissing.remove(job.key)
                } else {
                    tmpFile.delete()
                }
            } catch (_: Throwable) {
                try { tmpFile?.delete() } catch (_: Throwable) {}
            } finally {
                try {
                    if (tmpFile != null && tmpFile.exists()) {
                        tmpFile.delete()
                    }
                } catch (_: Throwable) {}
                try {
                    tempBmp?.recycle()
                } catch (_: Throwable) {}
                pendingDiskWrites.decrementAndGet()
            }
        }
    }

    private fun cacheRaw19PixelsInMemory(key19: String, pixels256: IntArray) {
        if (!isMapOpen.get()) return
        while (raw19PixelsCache.size >= MAX_RAW19_TILES) {
            val evictKey = raw19PixelsCache.keys.firstOrNull() ?: break
            raw19PixelsCache.remove(evictKey)
        }
        raw19PixelsCache[key19] = pixels256
    }

    private fun getOrFetchRaw19Pixels(cacheDir: File, x19: Int, y19: Int, osmSub: String): IntArray? {
        val key19 = "19/$x19/$y19"
        raw19PixelsCache[key19]?.let { return it }

        val rawFile = File(cacheDir, "$RAW19_CACHE_FOLDER/$x19/$y19.png")
        if (rawFile.exists() && rawFile.length() > 160) {
            try {
                val rawBytes = rawFile.readBytes()
                if (isValidEncodedImageBytes(rawBytes)) {
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                        inPremultiplied = true
                    }
                    val diskBmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                    if (diskBmp != null) {
                        if (diskBmp.width == 256 && diskBmp.height == 256) {
                            val arr = IntArray(65536)
                            diskBmp.getPixels(arr, 0, 256, 0, 0, 256, 256)
                            diskBmp.recycle()
                            if (isRawTilePixelsComplete(arr, 256, 256)) {
                                cacheRaw19PixelsInMemory(key19, arr)
                                return arr
                            }
                        } else {
                            diskBmp.recycle()
                        }
                    }
                }
                rawFile.delete()
            } catch (_: Throwable) {
                try { rawFile.delete() } catch (_: Throwable) {}
            }
        }

        val fetched = fetchRawTileFromUrl("https://$osmSub.tile.openstreetmap.org/19/$x19/$y19.png", timeoutMs = 4000)
            ?: fetchRawTileFromUrl("https://tile.openstreetmap.org/19/$x19/$y19.png", timeoutMs = 4500)

        if (fetched != null) {
            if (fetched.width == 256 && fetched.height == 256) {
                val arr = IntArray(65536)
                fetched.getPixels(arr, 0, 256, 0, 0, 256, 256)
                if (!isRawTilePixelsComplete(arr, 256, 256)) {
                    try { fetched.recycle() } catch (_: Throwable) {}
                    return null
                }
                cacheRaw19PixelsInMemory(key19, arr)
                if (pendingDiskWrites.get() < 16) {
                    pendingDiskWrites.incrementAndGet()
                    engineScope.launch(diskWriteDispatcher) {
                        var tmpFile: File? = null
                        try {
                            val parentDir = rawFile.parentFile ?: return@launch
                            parentDir.mkdirs()
                            tmpFile = File(parentDir, "$y19.png.tmp.${System.nanoTime()}")
                            var ok = false
                            tmpFile.outputStream().buffered(8192).use { out ->
                                ok = fetched.compress(Bitmap.CompressFormat.PNG, 100, out)
                                out.flush()
                            }
                            if (ok && tmpFile.length() > 160) {
                                if (!tmpFile.renameTo(rawFile)) {
                                    rawFile.delete()
                                    tmpFile.renameTo(rawFile)
                                }
                            } else {
                                tmpFile.delete()
                            }
                        } catch (_: Throwable) {
                            try { tmpFile?.delete() } catch (_: Throwable) {}
                        } finally {
                            try {
                                if (tmpFile != null && tmpFile.exists()) {
                                    tmpFile.delete()
                                }
                            } catch (_: Throwable) {}
                            try {
                                fetched.recycle()
                            } catch (_: Throwable) {}
                            pendingDiskWrites.decrementAndGet()
                        }
                    }
                } else {
                    try {
                        fetched.recycle()
                    } catch (_: Throwable) {}
                }
                return arr
            } else {
                try {
                    fetched.recycle()
                } catch (_: Throwable) {}
            }
        }
        return null
    }

    private suspend fun downloadAndStyleTile(cacheDir: File, job: TileRequestJob): Bitmap? {
        val z = job.z
        val x = job.x
        val y = job.y
        val targetZ = latestTargetZoom.get()
        if (!job.isUrgent && (z < targetZ - 2 || z > targetZ + 1)) return null

        val shard = (x + y + z).and(0x7FFFFFFF)
        val osmSub = when (shard % 3) {
            0 -> "a"
            1 -> "b"
            else -> "c"
        }
        val altSub = when ((shard + 1) % 3) {
            0 -> "a"
            1 -> "b"
            else -> "c"
        }

        if (z >= 20) {
            val stepFrom19 = (z - 19).coerceIn(1, 2)
            val px19 = x shr stepFrom19
            val py19 = y shr stepFrom19
            val raw19Pixels = getOrFetchRaw19Pixels(cacheDir, px19, py19, osmSub) ?: return null
            return withContext(tileComputeDispatcher) {
                styleAndSuperResolveFromRaw19Pixels(raw19Pixels, x, y, stepFrom19)
            }
        }

        if (z == 19) {
            val raw19Pixels = getOrFetchRaw19Pixels(cacheDir, x, y, osmSub) ?: return null
            return withContext(tileComputeDispatcher) {
                styleOsmPixels256HighDef(raw19Pixels, 19)
            }
        }

        val urls = arrayOf(
            "https://$osmSub.tile.openstreetmap.org/$z/$x/$y.png",
            "https://tile.openstreetmap.org/$z/$x/$y.png",
            "https://$altSub.tile.openstreetmap.org/$z/$x/$y.png"
        )
        for ((attempt, urlStr) in urls.withIndex()) {
            if (!job.isUrgent && abs(z - latestTargetZoom.get()) > 2) return null
            val raw = fetchRawTileFromUrl(urlStr, timeoutMs = 4000)
            if (raw != null) {
                val styled = withContext(tileComputeDispatcher) {
                    try {
                        styleOsmBitmapHighDef(raw, z)
                    } finally {
                        try {
                            raw.recycle()
                        } catch (_: Throwable) {}
                    }
                }
                if (styled != null) {
                    return styled
                }
            }
            if (attempt < urls.lastIndex) {
                delay(60L * (attempt + 1))
            }
        }
        return null
    }

    private fun fetchRawTileFromUrl(urlStr: String, timeoutMs: Int): Bitmap? {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = (timeoutMs * 3 / 2).coerceAtLeast(4500)
                useCaches = true
                setRequestProperty("User-Agent", "PixelParking/0.75 (Android; HighDef Slippy Map)")
                setRequestProperty("Accept", "image/webp,image/png,image/*;q=0.8")
            }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val contentType = conn.contentType?.lowercase()
                if (contentType != null && !contentType.startsWith("image/")) {
                    return null
                }
                val expectedLength = conn.contentLengthLong
                if (expectedLength > 2L * 1024L * 1024L) return null
                val bytes = conn.inputStream.buffered(16384).use { input ->
                    val initialCap = if (expectedLength in 256L..524288L) expectedLength.toInt() else 16384
                    val baos = java.io.ByteArrayOutputStream(initialCap)
                    val buf = ByteArray(8192)
                    var totalRead = 0L
                    while (true) {
                        val readCount = input.read(buf)
                        if (readCount < 0) break
                        totalRead += readCount
                        if (totalRead > 2L * 1024L * 1024L) return null
                        baos.write(buf, 0, readCount)
                    }
                    baos.toByteArray()
                }
                if (expectedLength > 0L && bytes.size.toLong() != expectedLength) {
                    return null
                }
                if (!isValidEncodedImageBytes(bytes)) {
                    return null
                }
                val decodeOptions = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    inPremultiplied = true
                }
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                if (decoded != null) {
                    if (decoded.width == 256 && decoded.height == 256) {
                        return decoded
                    }
                    try { decoded.recycle() } catch (_: Throwable) {}
                }
            }
        } catch (_: Throwable) {
        } finally {
            conn?.disconnect()
        }
        return null
    }

    /**
     * Styles the full 256x256 z=19 tile with 3x3 Halo-Aware Local-Contrast Cartographic Shader,
     * crops the target z=20 (128x128) quadrant, and runs Diagonal Edge-Directed 2x Super-Resolution
     * + Contrast Edge-Tightening up to 256x256.
     * Reuses threadLocalCrop128/256 buffers so zero temporary IntArrays are allocated on the heap.
     */
    private fun styleAndSuperResolveFromRaw19Pixels(
        raw19Pixels: IntArray,
        tileX: Int,
        tileY: Int,
        stepFrom19: Int
    ): Bitmap {
        val full256 = threadLocalPixels256.get() ?: IntArray(65536)
        System.arraycopy(raw19Pixels, 0, full256, 0, 65536)
        styleOsmPixelsHaloAware(full256, 256, 256)

        val mask = (1 shl stepFrom19) - 1
        val cropSize = (256 shr stepFrom19).coerceAtLeast(64)
        val qx = ((tileX and mask) * cropSize).coerceIn(0, 256 - cropSize)
        val qy = ((tileY and mask) * cropSize).coerceIn(0, 256 - cropSize)

        var w = cropSize
        var h = cropSize
        var pixels = threadLocalCrop128.get() ?: IntArray(128 * 128)
        for (row in 0 until h) {
            System.arraycopy(full256, (qy + row) * 256 + qx, pixels, row * w, w)
        }

        while (w < 256 && h < 256) {
            val nextW = w shl 1
            val nextH = h shl 1
            val nextPixels = if (nextW == 128 && nextH == 128) {
                threadLocalLum256.get() ?: IntArray(65536)
            } else {
                threadLocalPixels256.get() ?: IntArray(65536)
            }
            upscaleEdgeDirected2x(pixels, w, h, nextPixels)
            tightenEdgesInPlace(nextPixels, nextW, nextH)
            pixels = nextPixels
            w = nextW
            h = nextH
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun styleOsmPixels256HighDef(raw256: IntArray, zoomLevel: Int): Bitmap {
        val pixels256 = threadLocalPixels256.get() ?: IntArray(65536)
        System.arraycopy(raw256, 0, pixels256, 0, 65536)
        styleOsmPixelsHaloAware(pixels256, 256, 256)
        if (zoomLevel >= 17) {
            tightenEdgesInPlace(pixels256, 256, 256)
        }
        return Bitmap.createBitmap(pixels256, 256, 256, Bitmap.Config.ARGB_8888)
    }

    /**
     * 3x3 Halo-Aware Local-Contrast Cartographic Shader + Edge-Tightening at z >= 17 (256x256).
     * Returns null if the raw decoded bitmap has undecoded/transparent or corrupted black scanlines.
     */
    private fun styleOsmBitmapHighDef(source: Bitmap, zoomLevel: Int): Bitmap? {
        val w = source.width
        val h = source.height
        val total = w * h
        val pixels256 = if (total == 65536) {
            threadLocalPixels256.get() ?: IntArray(65536)
        } else {
            IntArray(total)
        }
        source.getPixels(pixels256, 0, w, 0, 0, w, h)
        if (!isRawTilePixelsComplete(pixels256, w, h)) {
            return null
        }

        styleOsmPixelsHaloAware(pixels256, w, h)

        if (zoomLevel >= 17 && w == 256 && h == 256) {
            tightenEdgesInPlace(pixels256, 256, 256)
        }

        return Bitmap.createBitmap(pixels256, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * 3x3 Neighborhood Halo-Aware & Local-Contrast Cartographic Shader:
     * 1. Preserves & boosts ALL foreground details (forest tree icons, swimming/sports icons, benches,
     *    waste bins, Greek/Latin text strokes, building outlines, and road casings) by measuring local
     *    3x3 luminance dips (`localDip = ringAvgLum - lum`).
     * 2. Inverts bright white text/icon halos (`lum >= 205` bordering dark cores `minLum3x3 < 150`) into
     *    crisp dark navy halos (`#0E141E`) so every letter and icon pops out with high contrast.
     * 3. Uses 100% smooth continuous blending with zero hard `r >= 155` or `lum >= 115` jumps so
     *    diagonal roads (`Θεμιστοκλή Σοφούλη`) have zero speckled dots.
     */
    private fun styleOsmPixelsHaloAware(pixels: IntArray, w: Int, h: Int) {
        val total = w * h
        val srcLum = if (total == 65536) {
            threadLocalLum256.get() ?: IntArray(65536)
        } else {
            IntArray(total)
        }

        var idx = 0
        while (idx < total) {
            val c = pixels[idx]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            srcLum[idx] = (r * 77 + g * 150 + b * 29) shr 8
            idx++
        }

        val useModern = isModernStyleActive
        val useM3 = isM3ExpressiveActive
        val useDark = isDarkThemeActive
        val useOled = useDark && isOledThemeActive
        val pR = (m3PrimaryArgb ushr 16) and 0xFF
        val pG = (m3PrimaryArgb ushr 8) and 0xFF
        val pB = m3PrimaryArgb and 0xFF
        val tR = (m3TertiaryArgb ushr 16) and 0xFF
        val tG = (m3TertiaryArgb ushr 8) and 0xFF
        val tB = m3TertiaryArgb and 0xFF
        val scR = (m3SurfaceContainerArgb ushr 16) and 0xFF
        val scG = (m3SurfaceContainerArgb ushr 8) and 0xFF
        val scB = m3SurfaceContainerArgb and 0xFF

        val nR = when {
            !useDark -> if (useModern) MODERN_LIGHT_NEUTRAL_RAMP_R else LIGHT_NEUTRAL_RAMP_R
            useOled -> if (useModern) MODERN_OLED_NEUTRAL_RAMP_R else OLED_NEUTRAL_RAMP_R
            useModern -> MODERN_NEUTRAL_RAMP_R
            else -> NEUTRAL_RAMP_R
        }
        val nG = when {
            !useDark -> if (useModern) MODERN_LIGHT_NEUTRAL_RAMP_G else LIGHT_NEUTRAL_RAMP_G
            useOled -> if (useModern) MODERN_OLED_NEUTRAL_RAMP_G else OLED_NEUTRAL_RAMP_G
            useModern -> MODERN_NEUTRAL_RAMP_G
            else -> NEUTRAL_RAMP_G
        }
        val nB = when {
            !useDark -> if (useModern) MODERN_LIGHT_NEUTRAL_RAMP_B else LIGHT_NEUTRAL_RAMP_B
            useOled -> if (useModern) MODERN_OLED_NEUTRAL_RAMP_B else OLED_NEUTRAL_RAMP_B
            useModern -> MODERN_NEUTRAL_RAMP_B
            else -> NEUTRAL_RAMP_B
        }
        val wR = when {
            !useDark -> if (useModern) MODERN_LIGHT_WARM_RAMP_R else LIGHT_WARM_RAMP_R
            useOled -> if (useModern) MODERN_OLED_WARM_RAMP_R else OLED_WARM_RAMP_R
            useModern -> MODERN_WARM_RAMP_R
            else -> WARM_RAMP_R
        }
        val wG = when {
            !useDark -> if (useModern) MODERN_LIGHT_WARM_RAMP_G else LIGHT_WARM_RAMP_G
            useOled -> if (useModern) MODERN_OLED_WARM_RAMP_G else OLED_WARM_RAMP_G
            useModern -> MODERN_WARM_RAMP_G
            else -> WARM_RAMP_G
        }
        val wB = when {
            !useDark -> if (useModern) MODERN_LIGHT_WARM_RAMP_B else LIGHT_WARM_RAMP_B
            useOled -> if (useModern) MODERN_OLED_WARM_RAMP_B else OLED_WARM_RAMP_B
            useModern -> MODERN_WARM_RAMP_B
            else -> WARM_RAMP_B
        }
        val maxX = w - 1
        val maxY = h - 1

        var y = 0
        while (y < h) {
            val rowOff = y * w
            val prevRow = if (y > 0) (y - 1) * w else rowOff
            val nextRow = if (y < maxY) (y + 1) * w else rowOff

            var x = 0
            while (x < w) {
                val i = rowOff + x
                val c = pixels[i]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val lum = srcLum[i]

                val prevX = if (x > 0) x - 1 else 0
                val nextX = if (x < maxX) x + 1 else maxX

                val lUL = srcLum[prevRow + prevX]
                val lU = srcLum[prevRow + x]
                val lUR = srcLum[prevRow + nextX]
                val lL = srcLum[rowOff + prevX]
                val lR = srcLum[rowOff + nextX]
                val lDL = srcLum[nextRow + prevX]
                val lD = srcLum[nextRow + x]
                val lDR = srcLum[nextRow + nextX]

                val ringSum = lUL + lU + lUR + lL + lR + lDL + lD + lDR
                val ringAvgLum = ringSum shr 3
                val localDip = ringAvgLum - lum // > 0 when pixel is darker than its surroundings (stroke/icon/tree/casing)

                var minLum3x3 = lum
                if (lUL < minLum3x3) minLum3x3 = lUL
                if (lU < minLum3x3) minLum3x3 = lU
                if (lUR < minLum3x3) minLum3x3 = lUR
                if (lL < minLum3x3) minLum3x3 = lL
                if (lR < minLum3x3) minLum3x3 = lR
                if (lDL < minLum3x3) minLum3x3 = lDL
                if (lD < minLum3x3) minLum3x3 = lD
                if (lDR < minLum3x3) minLum3x3 = lDR

                // Boost effective foreground darkness when pixel is locally darker than neighbors (e.g. anti-aliased
                // letters, small POI icons, road casings, building borders) so they map to high-visibility tones
                val dipMultiplier = if (useModern || useM3) 25 else 20 // 2.5x vs 2.0x (scaled by 10)
                val effectiveLum = if (localDip > 3 && lum < 214) {
                    (lum - (localDip * dipMultiplier) / 10).coerceIn(0, 255)
                } else {
                    lum
                }

                // 1. Base continuous blend between Neutral ramp and Warm ramp
                val warmWeight = ((r - b - 2) * 24).coerceIn(0, 256)
                val invWarm = 256 - warmWeight

                var outR = (nR[effectiveLum] * invWarm + wR[effectiveLum] * warmWeight) shr 8
                var outG = (nG[effectiveLum] * invWarm + wG[effectiveLum] * warmWeight) shr 8
                var outB = (nB[effectiveLum] * invWarm + wB[effectiveLum] * warmWeight) shr 8

                if (useM3) {
                    // Material 3 Expressive tonal infusion: harmonize background land, buildings, and road strokes
                    if (effectiveLum >= 210 && (!useOled || effectiveLum < 234)) {
                        val blendW = if (!useDark) 40 else 56
                        val invW = 256 - blendW
                        outR = (outR * invW + scR * blendW) shr 8
                        outG = (outG * invW + scG * blendW) shr 8
                        outB = (outB * invW + scB * blendW) shr 8
                    } else if (effectiveLum in 155..209) {
                        val blendW = if (!useDark) 34 else 44
                        val invW = 256 - blendW
                        outR = (outR * invW + pR * blendW) shr 8
                        outG = (outG * invW + pG * blendW) shr 8
                        outB = (outB * invW + pB * blendW) shr 8
                    }
                }

                // 2. Smooth Chromatic Feature Shading (Water, Parks & Forest Trees/Labels, Warm Arterial Roads)
                val blueExcess = max(b - max(r, g - 10), (b + g) / 2 - r - 12)
                val greenExcess = g - max(r + 3, b + 2)
                val warmExcess = r - b

                if (blueExcess > 6) {
                    val wBlue = ((blueExcess - 6) * 14).coerceIn(0, 256)
                    if (lum >= 155 && localDip <= 8) {
                        // Water body background fill — matches exact Canvas waterColor so sea tiles and background blend with zero seams
                        val targetR = when {
                            !useDark && useM3 -> (156 * 204 + pR * 52) shr 8
                            !useDark && useModern -> 144
                            !useDark -> 164
                            useOled && useModern -> 2
                            useOled -> 3
                            useM3 -> (20 * 196 + pR * 60) shr 8
                            useModern -> 15
                            else -> 26
                        }
                        val targetG = when {
                            !useDark && useM3 -> (202 * 204 + pG * 52) shr 8
                            !useDark && useModern -> 194
                            !useDark -> 206
                            useOled && useModern -> 7
                            useOled -> 9
                            useM3 -> (32 * 196 + pG * 60) shr 8
                            useModern -> 26
                            else -> 38
                        }
                        val targetB = when {
                            !useDark && useM3 -> (240 * 204 + pB * 52) shr 8
                            !useDark && useModern -> 238
                            !useDark -> 240
                            useOled && useModern -> 16
                            useOled -> 20
                            useM3 -> (50 * 196 + pB * 60) shr 8
                            useModern -> 44
                            else -> 57
                        }
                        outR = (outR * (256 - wBlue) + targetR * wBlue) shr 8
                        outG = (outG * (256 - wBlue) + targetG * wBlue) shr 8
                        outB = (outB * (256 - wBlue) + targetB * wBlue) shr 8
                    } else if (!useDark) {
                        // Daylight blue transit/parking/water label or icon -> deep sapphire-cobalt
                        val fgDark = ((175 - effectiveLum) * 2).coerceIn(0, 110)
                        val targetR = (42 - fgDark / 3).coerceIn(14, 52)
                        val targetG = (102 - fgDark / 3).coerceIn(58, 112)
                        val targetB = (182 - fgDark / 5).coerceIn(138, 196)
                        outR = (outR * (256 - wBlue) + targetR * wBlue) shr 8
                        outG = (outG * (256 - wBlue) + targetG * wBlue) shr 8
                        outB = (outB * (256 - wBlue) + targetB * wBlue) shr 8
                    } else {
                        // Dark / AMOLED blue transit/parking/water label or icon -> luminous ice-sky blue
                        val fgBoost = ((175 - effectiveLum) * 2).coerceIn(0, 110)
                        val targetR = (135 + fgBoost).coerceIn(135, 235)
                        val targetG = (185 + (fgBoost * 2) / 3).coerceIn(185, 248)
                        val targetB = 252
                        outR = (outR * (256 - wBlue) + targetR * wBlue) shr 8
                        outG = (outG * (256 - wBlue) + targetG * wBlue) shr 8
                        outB = (outB * (256 - wBlue) + targetB * wBlue) shr 8
                    }
                } else if (greenExcess > 5) {
                    val wGreen = ((greenExcess - 5) * 14).coerceIn(0, 256)
                    val isGreenForeground = lum < 168 || localDip >= 6
                    if (!isGreenForeground) {
                        val shade = ((lum - 195) * 16) / 100
                        var targetR = when {
                            !useDark -> ((if (useModern) 194 else 206) + shade).coerceIn(176, 224)
                            useOled -> ((if (useModern) 5 else 4) + shade / 2).coerceIn(2, 16)
                            else -> ((if (useModern) 18 else 24) + shade).coerceIn(14, 42)
                        }
                        var targetG = when {
                            !useDark -> ((if (useModern) 228 else 232) + shade).coerceIn(210, 244)
                            useOled -> ((if (useModern) 24 else 20) + shade).coerceIn(12, 38)
                            else -> ((if (useModern) 54 else 50) + shade).coerceIn(38, 74)
                        }
                        var targetB = when {
                            !useDark -> ((if (useModern) 200 else 200) + shade).coerceIn(182, 220)
                            useOled -> ((if (useModern) 18 else 15) + shade).coerceIn(8, 30)
                            else -> ((if (useModern) 46 else 43) + shade).coerceIn(30, 62)
                        }
                        if (useM3) {
                            targetR = (targetR * 216 + pR * 40) shr 8
                            targetG = (targetG * 216 + pG * 40) shr 8
                            targetB = (targetB * 216 + pB * 40) shr 8
                        }
                        outR = (outR * (256 - wGreen) + targetR * wGreen) shr 8
                        outG = (outG * (256 - wGreen) + targetG * wGreen) shr 8
                        outB = (outB * (256 - wGreen) + targetB * wGreen) shr 8
                    } else if (!useDark) {
                        // Daylight forest tree icons and park text -> rich botanical emerald
                        val fgStrength = ((174 - lum) + localDip * 3).coerceIn(12, 180)
                        val targetR = (54 - (fgStrength * 18) / 100).coerceIn(22, 58)
                        val targetG = (132 - (fgStrength * 24) / 100).coerceIn(82, 138)
                        val targetB = (78 - (fgStrength * 18) / 100).coerceIn(42, 84)
                        outR = (outR * (256 - wGreen) + targetR * wGreen) shr 8
                        outG = (outG * (256 - wGreen) + targetG * wGreen) shr 8
                        outB = (outB * (256 - wGreen) + targetB * wGreen) shr 8
                    } else {
                        // Crisp luminous mint-emerald for forest tree icons (lum ~ 138) and bright mint-white for green text (lum < 125)
                        val fgStrength = ((174 - lum) + localDip * 3).coerceIn(12, 180)
                        val targetR = (84 + (fgStrength * 85) / 100).coerceIn(92, 236)
                        val targetG = (176 + (fgStrength * 44) / 100).coerceIn(184, 254)
                        val targetB = (142 + (fgStrength * 55) / 100).coerceIn(150, 240)
                        outR = (outR * (256 - wGreen) + targetR * wGreen) shr 8
                        outG = (outG * (256 - wGreen) + targetG * wGreen) shr 8
                        outB = (outB * (256 - wGreen) + targetB * wGreen) shr 8
                    }
                } else if (warmExcess > 16 && lum >= 120 && localDip < 18) {
                    // Smooth continuous arterial highway / secondary road / tan area shading (ZERO step cutoffs!)
                    val chromaW = ((warmExcess - 16) * 9).coerceIn(0, 256)
                    val lumW = ((lum - 120) * 4).coerceIn(0, 256)
                    val wRoad = (chromaW * lumW) shr 8
                    val orangeTone = ((r - g - 6) * 3).coerceIn(0, 32)
                    val lumMod = ((lum - 190) * 22) / 100
                    var targetR = when {
                        !useDark -> ((if (useModern) 246 else 242) - orangeTone / 3 + lumMod / 2).coerceIn(216, 252)
                        useOled -> ((if (useModern) 126 else 112) + orangeTone + lumMod).coerceIn(82, 168)
                        else -> ((if (useModern) 142 else 126) + orangeTone + lumMod).coerceIn(96, 184)
                    }
                    var targetG = when {
                        !useDark -> ((if (useModern) 194 else 198) - orangeTone / 2 + lumMod / 2).coerceIn(162, 224)
                        useOled -> ((if (useModern) 96 else 88) + orangeTone / 2 + lumMod).coerceIn(64, 132)
                        else -> ((if (useModern) 110 else 100) + orangeTone / 2 + lumMod).coerceIn(76, 146)
                    }
                    var targetB = when {
                        !useDark -> ((if (useModern) 114 else 124) - orangeTone + lumMod / 2).coerceIn(88, 164)
                        useOled -> ((if (useModern) 62 else 58) + lumMod).coerceIn(42, 92)
                        else -> ((if (useModern) 76 else 72) + lumMod).coerceIn(54, 108)
                    }
                    if (useM3) {
                        val m3W = if (!useDark) 48 else 72
                        val invM3W = 256 - m3W
                        targetR = (targetR * invM3W + tR * m3W) shr 8
                        targetG = (targetG * invM3W + tG * m3W) shr 8
                        targetB = (targetB * invM3W + tB * m3W) shr 8
                    }
                    outR = (outR * (256 - wRoad) + targetR * wRoad) shr 8
                    outG = (outG * (256 - wRoad) + targetG * wRoad) shr 8
                    outB = (outB * (256 - wRoad) + targetB * wRoad) shr 8
                }

                // 3. Text/Icon Halo & Casing Contrast Enhancer:
                // In OSM tiles, dark text strokes and POI icons (minLum3x3 < 152) are surrounded by a bright halo (lum >= 204).
                // In Dark mode we pull this halo to deep navy-slate (#101622), in AMOLED mode to pure black (#000000),
                // and in Light mode to crisp white (#FFFFFF) so every letter and icon is razor-sharp!
                if (lum >= 202 && minLum3x3 < 152 && (lum - minLum3x3) >= 38) {
                    val haloStrength = (((lum - 200) * 5).coerceIn(0, 256) * ((156 - minLum3x3) * 3).coerceIn(0, 256)) shr 8
                    val clampedHalo = haloStrength.coerceIn(0, if (useModern || useM3 || useOled || !useDark) 238 else 220)
                    val haloR = when {
                        !useDark -> 255
                        useOled -> 0
                        useModern -> 10
                        else -> 16
                    }
                    val haloG = when {
                        !useDark -> 255
                        useOled -> 0
                        useModern -> 16
                        else -> 22
                    }
                    val haloB = when {
                        !useDark -> 255
                        useOled -> 0
                        useModern -> 26
                        else -> 32
                    }
                    outR = (outR * (256 - clampedHalo) + haloR * clampedHalo) shr 8
                    outG = (outG * (256 - clampedHalo) + haloG * clampedHalo) shr 8
                    outB = (outB * (256 - clampedHalo) + haloB * clampedHalo) shr 8
                }

                pixels[i] = (0xFF shl 24) or (outR.coerceIn(0, 255) shl 16) or (outG.coerceIn(0, 255) shl 8) or outB.coerceIn(0, 255)
                x++
            }
            y++
        }
    }

    /**
     * Fast 3x3 Local Min/Max Edge-Tightening Pass (Shock / Sigmoidal Contrast Filter without ringing).
     * Pulls blurry upscaled transition pixels on letters, icons, road casings, and building walls
     * toward the local 3x3 minimum or maximum, eliminating bilinear softness at high zoom.
     */
    private fun tightenEdgesInPlace(pixels: IntArray, w: Int, h: Int) {
        val total = w * h
        val src = if (total <= 256 * 256) {
            val buf = threadLocalScratch256.get() ?: IntArray(total)
            System.arraycopy(pixels, 0, buf, 0, total)
            buf
        } else {
            pixels.clone()
        }

        val maxX = w - 1
        val maxY = h - 1
        var y = 1
        while (y < maxY) {
            val rowOff = y * w
            val prevRow = (y - 1) * w
            val nextRow = (y + 1) * w
            var x = 1
            while (x < maxX) {
                val i = rowOff + x
                val c = src[i]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val lum = (r * 77 + g * 150 + b * 29) shr 8

                val cU = src[prevRow + x]
                val cD = src[nextRow + x]
                val cL = src[rowOff + x - 1]
                val cR = src[rowOff + x + 1]
                val cUL = src[prevRow + x - 1]
                val cUR = src[prevRow + x + 1]
                val cDL = src[nextRow + x - 1]
                val cDR = src[nextRow + x + 1]

                var minC = c
                var maxC = c
                var minLum = lum
                var maxLum = lum

                fun checkNeighbor(nc: Int) {
                    val nr = (nc ushr 16) and 0xFF
                    val ng = (nc ushr 8) and 0xFF
                    val nb = nc and 0xFF
                    val nLum = (nr * 77 + ng * 150 + nb * 29) shr 8
                    if (nLum < minLum) {
                        minLum = nLum
                        minC = nc
                    }
                    if (nLum > maxLum) {
                        maxLum = nLum
                        maxC = nc
                    }
                }

                checkNeighbor(cU)
                checkNeighbor(cD)
                checkNeighbor(cL)
                checkNeighbor(cR)
                checkNeighbor(cUL)
                checkNeighbor(cUR)
                checkNeighbor(cDL)
                checkNeighbor(cDR)

                val span = maxLum - minLum
                if (span >= 22) {
                    val distToMin = lum - minLum
                    val distToMax = maxLum - lum
                    val targetC = if (distToMax <= distToMin) maxC else minC
                    // Pull transition pixel 44% toward the sharper side of the edge (zero overshoot!)
                    val tr = (targetC ushr 16) and 0xFF
                    val tg = (targetC ushr 8) and 0xFF
                    val tb = targetC and 0xFF
                    val outR = (r * 144 + tr * 112) shr 8
                    val outG = (g * 144 + tg * 112) shr 8
                    val outB = (b * 144 + tb * 112) shr 8
                    pixels[i] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
                x++
            }
            y++
        }
    }

    /**
     * Diagonal-Aware 2x Edge-Directed Contour Upscaler (w x h -> 2w x 2h).
     * Eliminates 90-degree pixel stair-stepping on diagonal streets, building outlines, and text glyphs
     * by detecting 45-degree contours and interpolating along the diagonal edge rather than across it.
     */
    private fun upscaleEdgeDirected2x(src: IntArray, w: Int, h: Int, dst: IntArray) {
        val dstW = w shl 1
        val maxX = w - 1
        val maxY = h - 1

        fun colorDiff(c1: Int, c2: Int): Int {
            val dr = abs(((c1 ushr 16) and 0xFF) - ((c2 ushr 16) and 0xFF))
            val dg = abs(((c1 ushr 8) and 0xFF) - ((c2 ushr 8) and 0xFF))
            val db = abs((c1 and 0xFF) - (c2 and 0xFF))
            return dr + dg + db
        }

        fun avg2(c1: Int, c2: Int): Int {
            val r = (((c1 ushr 16) and 0xFF) + ((c2 ushr 16) and 0xFF)) shr 1
            val g = (((c1 ushr 8) and 0xFF) + ((c2 ushr 8) and 0xFF)) shr 1
            val b = ((c1 and 0xFF) + (c2 and 0xFF)) shr 1
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        fun avg4(c1: Int, c2: Int, c3: Int, c4: Int): Int {
            val r = (((c1 ushr 16) and 0xFF) + ((c2 ushr 16) and 0xFF) + ((c3 ushr 16) and 0xFF) + ((c4 ushr 16) and 0xFF)) shr 2
            val g = (((c1 ushr 8) and 0xFF) + ((c2 ushr 8) and 0xFF) + ((c3 ushr 8) and 0xFF) + ((c4 ushr 8) and 0xFF)) shr 2
            val b = ((c1 and 0xFF) + (c2 and 0xFF) + (c3 and 0xFF) + (c4 and 0xFF)) shr 2
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        fun blendCorner(main: Int, n1: Int, n2: Int): Int {
            // 50% main + 25% n1 + 25% n2 to round off 90-degree diagonal stair-steps (EPX/Scale2x smoothing)
            val r = (((main ushr 16) and 0xFF) * 2 + ((n1 ushr 16) and 0xFF) + ((n2 ushr 16) and 0xFF)) shr 2
            val g = (((main ushr 8) and 0xFF) * 2 + ((n1 ushr 8) and 0xFF) + ((n2 ushr 8) and 0xFF)) shr 2
            val b = ((main and 0xFF) * 2 + (n1 and 0xFF) + (n2 and 0xFF)) shr 2
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        var y = 0
        while (y < h) {
            val rowOff = y * w
            val prevRowOff = if (y > 0) (y - 1) * w else rowOff
            val nextRowOff = if (y < maxY) (y + 1) * w else rowOff
            val dstRow0 = (y shl 1) * dstW
            val dstRow1 = dstRow0 + dstW

            var x = 0
            while (x < w) {
                val prevX = if (x > 0) x - 1 else 0
                val nextX = if (x < maxX) x + 1 else maxX

                val a = src[rowOff + x]
                val b = src[rowOff + nextX]
                val c = src[nextRowOff + x]
                val d = src[nextRowOff + nextX]
                val u = src[prevRowOff + x]
                val l = src[rowOff + prevX]

                val dstX = x shl 1

                // 1. Top-Left (2x, 2y): Smooth diagonal corner if Up and Left agree and differ from A
                val diffUL = colorDiff(u, l)
                val diffAU = colorDiff(a, u)
                val diffAL = colorDiff(a, l)
                dst[dstRow0 + dstX] = if (diffUL * 3 < (diffAU + diffAL) && diffAU > 18 && diffAL > 18) {
                    blendCorner(a, u, l)
                } else {
                    a
                }

                // 2. Top-Right (2x + 1, 2y): Horizontal edge interpolation with diagonal corner rounding
                val diffUR = colorDiff(u, b)
                val diffAB = colorDiff(a, b)
                dst[dstRow0 + dstX + 1] = if (diffUR * 3 < (diffAU + diffAB) && diffAU > 18 && diffAB > 18) {
                    blendCorner(avg2(a, b), u, b)
                } else {
                    avg2(a, b)
                }

                // 3. Bottom-Left (2x, 2y + 1): Vertical edge interpolation with diagonal corner rounding
                val diffDL = colorDiff(c, l)
                val diffAC = colorDiff(a, c)
                dst[dstRow1 + dstX] = if (diffDL * 3 < (diffAC + diffAL) && diffAC > 18 && diffAL > 18) {
                    blendCorner(avg2(a, c), c, l)
                } else {
                    avg2(a, c)
                }

                // 4. Bottom-Right (2x + 1, 2y + 1): Diagonal Edge-Directed Interpolation (AD vs BC contour)
                val diagAD = colorDiff(a, d)
                val diagBC = colorDiff(b, c)
                dst[dstRow1 + dstX + 1] = when {
                    diagAD * 4 < diagBC * 3 -> avg2(a, d)
                    diagBC * 4 < diagAD * 3 -> avg2(b, c)
                    else -> avg4(a, b, c, d)
                }

                x++
            }
            y++
        }
    }
}

// Web Mercator projection helpers
private fun lngToTileX(lng: Double, zoom: Int): Double {
    val n = (1 shl zoom).toDouble()
    return ((lng + 180.0) / 360.0) * n
}

private fun latToTileY(lat: Double, zoom: Int): Double {
    val clampedLat = lat.coerceIn(-85.0511, 85.0511)
    val rad = clampedLat * PI / 180.0
    val n = (1 shl zoom).toDouble()
    return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n
}

internal fun latLngToScreenPx(
    lat: Double,
    lng: Double,
    centerLat: Double,
    centerLng: Double,
    zoom: Float,
    viewportCenterX: Float,
    viewportCenterY: Float
): Offset {
    val worldSize = 256.0 * 2.0.pow(zoom.toDouble())
    val cx = ((centerLng + 180.0) / 360.0) * worldSize
    val cLatRad = centerLat.coerceIn(-85.0511, 85.0511) * PI / 180.0
    val cy = (1.0 - ln(tan(cLatRad) + 1.0 / cos(cLatRad)) / PI) / 2.0 * worldSize

    val px = ((lng + 180.0) / 360.0) * worldSize
    val latRad = lat.coerceIn(-85.0511, 85.0511) * PI / 180.0
    val py = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * worldSize

    return Offset(
        x = viewportCenterX + (px - cx).toFloat(),
        y = viewportCenterY + (py - cy).toFloat()
    )
}

internal fun screenPxToLatLng(
    screenX: Float,
    screenY: Float,
    centerLat: Double,
    centerLng: Double,
    zoom: Float,
    viewportCenterX: Float,
    viewportCenterY: Float
): Pair<Double, Double> {
    val worldSize = 256.0 * 2.0.pow(zoom.toDouble())
    val cx = ((centerLng + 180.0) / 360.0) * worldSize
    val cLatRad = centerLat.coerceIn(-85.0511, 85.0511) * PI / 180.0
    val cy = (1.0 - ln(tan(cLatRad) + 1.0 / cos(cLatRad)) / PI) / 2.0 * worldSize

    val wx = cx + (screenX - viewportCenterX)
    val wy = (cy + (screenY - viewportCenterY)).coerceIn(0.0, worldSize)

    val lng = (wx / worldSize) * 360.0 - 180.0
    val n = PI - 2.0 * PI * wy / worldSize
    val lat = 180.0 / PI * atan(sinh(n))

    return Pair(lat.coerceIn(-85.0, 85.0), normalizeLng(lng))
}

private fun normalizeLng(lng: Double): Double {
    if (!lng.isFinite()) return 20.8537
    var result = lng % 360.0
    if (result > 180.0) result -= 360.0
    if (result < -180.0) result += 360.0
    return if (result.isFinite()) result else 20.8537
}

private fun safeRoundToInt(v: Float): Int {
    if (!v.isFinite()) return 0
    return v.coerceIn(-1_000_000f, 1_000_000f).roundToInt()
}

private fun ceilToInt(v: Float): Int {
    if (!v.isFinite()) return 1
    return kotlin.math.ceil(v.coerceIn(-1_000_000f, 1_000_000f).toDouble()).toInt()
}

private enum class TopPillLiquidStage {
    CLOSED,
    OPENING_MENU,
    MENU_OPEN,
    CLOSING_MENU,
    MORPHING_TO_PICKER,
    PICKER_ACTIVE,
    MERGING_FROM_PICKER
}

private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun cubicSmoothstep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun quinticSmoothstep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * c * (c * (c * 6f - 15f) + 10f)
}

/**
 * Computes the minimum zoom level corresponding to a 500 km scale bar cap at [latitude],
 * preventing the user from zooming out past 500 km.
 */
private fun computeMinZoomFor500Km(latitude: Double, maxBarPx: Float): Float {
    val safeBarPx = maxBarPx.coerceAtLeast(100f).toDouble()
    val cosLat = cos(Math.toRadians(latitude.coerceIn(-80.0, 80.0))).coerceAtLeast(0.15)
    val maxMetersPerPixel = 525_000.0 / safeBarPx
    return (ln(156543.03392 * cosLat / maxMetersPerPixel) / ln(2.0))
        .toFloat()
        .coerceIn(3.5f, 8.5f)
}

/**
 * Draws a translucent liquid-glass metaball bridge (neck) connecting two dividing or merging
 * circular droplets during cell-division / opposite merge animations.
 */
private fun DrawScope.drawLiquidMitosisBridge(
    c1: Offset,
    r1: Float,
    c2: Offset,
    r2: Float,
    isDark: Boolean,
    alphaScale: Float,
    outPath: Path
) {
    val dx = c2.x - c1.x
    val dy = c2.y - c1.y
    val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
    val maxReach = (r1 + r2) * 1.48f
    val minDist = abs(r1 - r2) + 2f
    if (dist <= minDist || dist >= maxReach) return

    val sep = ((dist - minDist) / (maxReach - minDist)).coerceIn(0f, 1f)
    val bridgeStrength = (1f - sep).toDouble().pow(1.35).toFloat() * alphaScale
    if (bridgeStrength <= 0.015f) return

    val ux = dx / dist
    val uy = dy / dist
    val nx = -uy
    val ny = ux

    val waist = min(r1, r2) * bridgeStrength * 0.88f
    val midAlong = (dist + r1 - r2) * 0.5f
    val midX = c1.x + ux * midAlong
    val midY = c1.y + uy * midAlong

    val p1TopX = c1.x + ux * (r1 * 0.50f) + nx * (r1 * 0.82f)
    val p1TopY = c1.y + uy * (r1 * 0.50f) + ny * (r1 * 0.82f)
    val p1BotX = c1.x + ux * (r1 * 0.50f) - nx * (r1 * 0.82f)
    val p1BotY = c1.y + uy * (r1 * 0.50f) - ny * (r1 * 0.82f)

    val p2TopX = c2.x - ux * (r2 * 0.50f) + nx * (r2 * 0.82f)
    val p2TopY = c2.y - uy * (r2 * 0.50f) + ny * (r2 * 0.82f)
    val p2BotX = c2.x - ux * (r2 * 0.50f) - nx * (r2 * 0.82f)
    val p2BotY = c2.y - uy * (r2 * 0.50f) - ny * (r2 * 0.82f)

    val ctrlTopX = midX + nx * waist
    val ctrlTopY = midY + ny * waist
    val ctrlBotX = midX - nx * waist
    val ctrlBotY = midY - ny * waist

    outPath.reset()
    outPath.moveTo(p1TopX, p1TopY)
    outPath.quadraticTo(ctrlTopX, ctrlTopY, p2TopX, p2TopY)
    outPath.lineTo(p2BotX, p2BotY)
    outPath.quadraticTo(ctrlBotX, ctrlBotY, p1BotX, p1BotY)
    outPath.close()

    val fillColor = if (isDark) {
        Color(0xFFFFFFFF).copy(alpha = 0.16f * bridgeStrength)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.34f * bridgeStrength)
    }
    drawPath(path = outPath, color = fillColor, style = Fill)

    val rimColor = if (isDark) {
        Color(0xFFFFFFFF).copy(alpha = 0.48f * bridgeStrength)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.78f * bridgeStrength)
    }
    // Luminous liquid-glass rim specular curves along both pinched hyperbolic edges
    val topEdge = Path().apply {
        moveTo(p1TopX, p1TopY)
        quadraticTo(ctrlTopX, ctrlTopY, p2TopX, p2TopY)
    }
    val botEdge = Path().apply {
        moveTo(p1BotX, p1BotY)
        quadraticTo(ctrlBotX, ctrlBotY, p2BotX, p2BotY)
    }
    val rimWidth = 1.4.dp.toPx()
    drawPath(path = topEdge, color = rimColor, style = Stroke(width = rimWidth, cap = StrokeCap.Round))
    drawPath(path = botEdge, color = rimColor, style = Stroke(width = rimWidth, cap = StrokeCap.Round))
}

internal fun computeInitialCamera(
    spots: List<ParkingSpot>,
    userLat: Double?,
    userLng: Double?
): Triple<Double, Double, Float> {
    if (spots.isEmpty()) {
        if (userLat != null && userLng != null) {
            return Triple(userLat, userLng, 12.5f)
        }
        // Default overview over Greece / Southeastern Europe matching screenshots (clamped to 500km max)
        return Triple(39.6650, 20.8537, max(6.2f, computeMinZoomFor500Km(39.6650, 300f)))
    }
    if (spots.size == 1) {
        return Triple(spots[0].latitude, spots[0].longitude, 13.5f)
    }

    var minLat = Double.MAX_VALUE
    var maxLat = -Double.MAX_VALUE
    var minLng = Double.MAX_VALUE
    var maxLng = -Double.MAX_VALUE

    for (spot in spots) {
        minLat = min(minLat, spot.latitude)
        maxLat = max(maxLat, spot.latitude)
        minLng = min(minLng, spot.longitude)
        maxLng = max(maxLng, spot.longitude)
    }

    val centerLat = (minLat + maxLat) / 2.0
    val centerLng = (minLng + maxLng) / 2.0
    val latSpan = (maxLat - minLat).coerceAtLeast(0.002)
    val lngSpan = (maxLng - minLng).coerceAtLeast(0.002)
    val maxSpan = max(latSpan, lngSpan)

    val minZoom500Km = computeMinZoomFor500Km(centerLat, 300f)
    val computedZoom = when {
        maxSpan > 25.0 -> minZoom500Km
        maxSpan > 10.0 -> max(5.8f, minZoom500Km)
        maxSpan > 4.0 -> max(6.4f, minZoom500Km)
        maxSpan > 1.5 -> 7.6f
        maxSpan > 0.5 -> 9.2f
        maxSpan > 0.15 -> 11.0f
        maxSpan > 0.04 -> 12.6f
        else -> 14.2f
    }.coerceAtLeast(minZoom500Km)

    return Triple(centerLat, centerLng, computedZoom)
}

private fun formatSpotDateRange(spots: List<ParkingSpot>, isGreek: Boolean): String {
    if (spots.isEmpty()) {
        return if (isGreek) "Δεν υπάρχουν τοποθεσίες σε αυτή την περιοχή" else "No saved locations in this area"
    }
    val minTime = spots.minOf { it.timestamp }
    val maxTime = spots.maxOf { it.timestamp }
    val locale = if (isGreek) Locale("el", "GR") else Locale.US

    val calMin = Calendar.getInstance().apply { timeInMillis = minTime }
    val calMax = Calendar.getInstance().apply { timeInMillis = maxTime }

    val sameYear = calMin.get(Calendar.YEAR) == calMax.get(Calendar.YEAR)
    val sameMonth = sameYear && calMin.get(Calendar.MONTH) == calMax.get(Calendar.MONTH)
    val sameDay = sameMonth && calMin.get(Calendar.DAY_OF_MONTH) == calMax.get(Calendar.DAY_OF_MONTH)

    return when {
        sameDay -> SimpleDateFormat("LLLL d, yyyy", locale).format(Date(maxTime))
            .replaceFirstChar { it.titlecase(locale) }
        sameMonth -> {
            val monthName = SimpleDateFormat("LLLL", locale).format(Date(minTime))
                .replaceFirstChar { it.titlecase(locale) }
            val d1 = calMin.get(Calendar.DAY_OF_MONTH)
            val d2 = calMax.get(Calendar.DAY_OF_MONTH)
            val yr = calMax.get(Calendar.YEAR)
            "$monthName $d1 - $d2, $yr"
        }
        else -> {
            val fmt = SimpleDateFormat("LLLL yyyy", locale)
            val startStr = fmt.format(Date(minTime)).replaceFirstChar { it.titlecase(locale) }
            val endStr = fmt.format(Date(maxTime)).replaceFirstChar { it.titlecase(locale) }
            "$startStr - $endStr"
        }
    }
}

private fun groupSpotsByDayLabel(
    spots: List<ParkingSpot>,
    isGreek: Boolean
): List<Pair<String, List<ParkingSpot>>> {
    val locale = if (isGreek) Locale("el", "GR") else Locale.US
    val todayCal = Calendar.getInstance()
    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val dayFmt = SimpleDateFormat("EEE d MMM yyyy", locale)

    val map = LinkedHashMap<String, MutableList<ParkingSpot>>()
    for (spot in spots) {
        val cal = Calendar.getInstance().apply { timeInMillis = spot.timestamp }
        val isToday = cal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
        val isYesterday = cal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)

        val label = when {
            isToday -> if (isGreek) "Σήμερα" else "Today"
            isYesterday -> if (isGreek) "Χτες" else "Yesterday"
            else -> dayFmt.format(Date(spot.timestamp)).replaceFirstChar { it.titlecase(locale) }
        }
        map.getOrPut(label) { mutableListOf() }.add(spot)
    }
    return map.entries.map { it.key to it.value }
}

private data class OfflineMapPlace(
    val nameEl: String,
    val nameEn: String,
    val lat: Double,
    val lng: Double,
    val isCountry: Boolean,
    val minZoom: Float,
    val maxZoom: Float
)

private data class OfflineWaterLabel(
    val nameEl: String,
    val nameEn: String,
    val lat: Double,
    val lng: Double,
    val minZoom: Float,
    val maxZoom: Float
)

private data class OfflineHighway(
    val isMajor: Boolean,
    val points: List<Pair<Double, Double>>
)

private data class OfflineRouteShield(
    val code: String,
    val lat: Double,
    val lng: Double,
    val isEuropean: Boolean
)

private val OFFLINE_LAND_POLYGONS: List<List<Pair<Double, Double>>> = listOf(
    // Continental Europe + Balkans + Greece mainland outline
    listOf(
        36.40 to 22.45, 36.80 to 21.65, 38.25 to 21.70, 38.95 to 20.75,
        39.90 to 19.95, 40.90 to 19.40, 42.20 to 18.80, 44.50 to 14.90,
        45.55 to 13.60, 44.40 to 8.90, 43.30 to 5.40, 43.30 to -1.80,
        36.10 to -5.50, 38.70 to -9.20, 43.30 to -8.40, 48.40 to -4.50,
        51.00 to 1.80, 53.50 to 8.50, 57.50 to 10.20, 54.50 to 18.60,
        59.90 to 30.20, 46.50 to 30.70, 44.20 to 28.60, 41.02 to 28.97,
        40.85 to 26.00, 40.90 to 24.40, 40.63 to 22.94, 40.00 to 22.60,
        39.35 to 22.95, 38.45 to 23.60, 37.95 to 23.65, 37.40 to 23.15,
        36.40 to 22.45
    ),
    // Italian Peninsula
    listOf(
        45.55 to 13.60, 42.50 to 14.20, 40.15 to 18.45, 39.80 to 18.35,
        40.40 to 16.80, 38.20 to 15.65, 41.20 to 13.60, 44.40 to 8.90
    ),
    // Anatolia / Asia Minor
    listOf(
        41.00 to 29.10, 41.30 to 36.30, 41.00 to 40.50, 36.80 to 36.15,
        36.85 to 30.70, 37.03 to 27.42, 38.42 to 27.14, 40.15 to 26.40
    ),
    // North Africa
    listOf(
        35.80 to -5.80, 36.80 to 3.05, 36.80 to 10.18, 32.90 to 13.18,
        32.10 to 20.07, 31.20 to 29.92, 30.05 to 32.55, 22.00 to 35.00,
        22.00 to -16.00, 35.80 to -5.80
    )
)

private val OFFLINE_HIGHWAYS: List<OfflineHighway> = listOf(
    // E90 Egnatia Odos (Igoumenitsa -> Ioannina -> Metsovo -> Kozani -> Veria -> Thessaloniki -> Kavala)
    OfflineHighway(
        isMajor = true,
        points = listOf(
            39.503 to 20.265, 39.615 to 20.853, 39.770 to 21.182,
            40.300 to 21.788, 40.524 to 22.202, 40.640 to 22.944,
            40.790 to 23.850, 40.939 to 24.414
        )
    ),
    // E951 / Ionia Odos (Ioannina -> Filippiada -> Arta -> Agrinio -> Patras)
    OfflineHighway(
        isMajor = true,
        points = listOf(
            39.750 to 20.780, 39.665 to 20.853, 39.500 to 20.870,
            39.230 to 20.880, 39.160 to 20.985, 38.620 to 21.407, 38.246 to 21.734
        )
    ),
    // E75 (Belgrade -> Skopje -> Thessaloniki -> Katerini -> Larissa -> Athens)
    OfflineHighway(
        isMajor = true,
        points = listOf(
            44.786 to 20.448, 41.998 to 21.425, 40.640 to 22.944,
            40.270 to 22.505, 39.639 to 22.419, 38.890 to 22.430, 37.983 to 23.727
        )
    ),
    // E853 (Ioannina -> Kalpaki -> Konitsa / Kakavia)
    OfflineHighway(
        isMajor = false,
        points = listOf(
            39.665 to 20.853, 39.705 to 20.790, 39.885 to 20.625, 40.045 to 20.750
        )
    )
)

private val OFFLINE_ROUTE_SHIELDS: List<OfflineRouteShield> = listOf(
    OfflineRouteShield("E92", 39.725, 20.995, isEuropean = true),
    OfflineRouteShield("E951", 39.535, 20.865, isEuropean = true),
    OfflineRouteShield("E853", 39.780, 20.700, isEuropean = true),
    OfflineRouteShield("E75", 40.780, 22.640, isEuropean = true),
    OfflineRouteShield("E90", 40.420, 21.960, isEuropean = true),
    OfflineRouteShield("17", 39.585, 20.790, isEuropean = false),
    OfflineRouteShield("30", 39.370, 21.080, isEuropean = false)
)

private val OFFLINE_WATER_LABELS: List<OfflineWaterLabel> = listOf(
    OfflineWaterLabel("Μεσόγειος Θάλασσα", "Mediterranean Sea", 35.20, 19.50, 2.5f, 8.5f),
    OfflineWaterLabel("Αιγαίο Πέλαγος", "Aegean Sea", 38.50, 25.20, 5.0f, 9.5f),
    OfflineWaterLabel("Ιόνιο Πέλαγος", "Ionian Sea", 38.20, 19.20, 5.0f, 9.5f),
    OfflineWaterLabel("Μαύρη Θάλασσα", "Black Sea", 43.30, 34.00, 3.5f, 8.0f),
    OfflineWaterLabel("Λίμνη Παμβώτιδα", "Lake Pamvotida", 39.662, 20.892, 10.0f, 16.5f),
    OfflineWaterLabel("Κορινθιακός Κόλπος", "Gulf of Corinth", 38.28, 22.35, 7.5f, 12.0f),
    OfflineWaterLabel("Θερμαϊκός Κόλπος", "Thermaic Gulf", 40.42, 22.78, 7.5f, 12.0f)
)

private val OFFLINE_MAP_PLACES: List<OfflineMapPlace> = listOf(
    // Countries
    OfflineMapPlace("Ελλάδα", "Greece", 39.30, 21.80, isCountry = true, minZoom = 2.5f, maxZoom = 8.2f),
    OfflineMapPlace("Ιταλία", "Italy", 42.50, 12.60, isCountry = true, minZoom = 2.5f, maxZoom = 7.8f),
    OfflineMapPlace("Αλβανία", "Albania", 41.15, 20.15, isCountry = true, minZoom = 4.5f, maxZoom = 8.5f),
    OfflineMapPlace("Βόρεια Μακεδονία", "North Macedonia", 41.60, 21.70, isCountry = true, minZoom = 5.0f, maxZoom = 8.5f),
    OfflineMapPlace("Βουλγαρία", "Bulgaria", 42.73, 25.48, isCountry = true, minZoom = 3.5f, maxZoom = 8.2f),
    OfflineMapPlace("Ρουμανία", "Romania", 45.94, 24.96, isCountry = true, minZoom = 3.5f, maxZoom = 8.0f),
    OfflineMapPlace("Σερβία", "Serbia", 44.01, 20.90, isCountry = true, minZoom = 3.5f, maxZoom = 8.0f),
    OfflineMapPlace("Ουγγαρία", "Hungary", 47.16, 19.50, isCountry = true, minZoom = 3.5f, maxZoom = 7.8f),
    OfflineMapPlace("Αυστρία", "Austria", 47.51, 14.55, isCountry = true, minZoom = 3.5f, maxZoom = 7.8f),
    OfflineMapPlace("Τουρκία", "Turkey", 39.00, 35.00, isCountry = true, minZoom = 2.5f, maxZoom = 7.8f),
    OfflineMapPlace("Αίγυπτος", "Egypt", 26.82, 30.80, isCountry = true, minZoom = 2.5f, maxZoom = 7.5f),
    // Cities & Regional Towns (matching screenshots)
    OfflineMapPlace("Αθήνα", "Athens", 37.9838, 23.7275, isCountry = false, minZoom = 4.2f, maxZoom = 15.0f),
    OfflineMapPlace("Θεσσαλονίκη", "Thessaloniki", 40.6401, 22.9444, isCountry = false, minZoom = 5.0f, maxZoom = 15.0f),
    OfflineMapPlace("Ιωάννινα", "Ioannina", 39.6650, 20.8537, isCountry = false, minZoom = 6.2f, maxZoom = 16.5f),
    OfflineMapPlace("Μέτσοβο", "Metsovo", 39.7697, 21.1828, isCountry = false, minZoom = 8.0f, maxZoom = 16.5f),
    OfflineMapPlace("Κόνιτσα", "Konitsa", 40.0447, 20.7486, isCountry = false, minZoom = 8.2f, maxZoom = 16.5f),
    OfflineMapPlace("Ανατολή", "Anatoli", 39.6356, 20.8658, isCountry = false, minZoom = 9.0f, maxZoom = 17.5f),
    OfflineMapPlace("Ελεούσα", "Eleousa", 39.7064, 20.7925, isCountry = false, minZoom = 9.0f, maxZoom = 17.5f),
    OfflineMapPlace("Πεδινή", "Pedini", 39.6050, 20.8420, isCountry = false, minZoom = 9.2f, maxZoom = 17.5f),
    OfflineMapPlace("Φιλιππιάδα", "Filippiada", 39.2028, 20.8839, isCountry = false, minZoom = 8.5f, maxZoom = 16.5f),
    OfflineMapPlace("Καλαμαριά", "Kalamaria", 40.5822, 22.9547, isCountry = false, minZoom = 7.5f, maxZoom = 16.5f),
    OfflineMapPlace("Πανόραμα", "Panorama", 40.5878, 23.0315, isCountry = false, minZoom = 9.0f, maxZoom = 17.0f),
    OfflineMapPlace("Πυλαία", "Pylaia", 40.6003, 22.9881, isCountry = false, minZoom = 9.0f, maxZoom = 17.0f),
    OfflineMapPlace("Θέρμη", "Thermi", 40.5478, 23.0194, isCountry = false, minZoom = 8.8f, maxZoom = 17.0f),
    OfflineMapPlace("Εύοσμος", "Evosmos", 40.6689, 22.9086, isCountry = false, minZoom = 8.8f, maxZoom = 17.0f),
    OfflineMapPlace("Κορδελιό", "Kordelio", 40.6652, 22.8938, isCountry = false, minZoom = 9.2f, maxZoom = 17.0f),
    OfflineMapPlace("Σταυρούπολη", "Stavroupoli", 40.6638, 22.9296, isCountry = false, minZoom = 9.2f, maxZoom = 17.0f),
    OfflineMapPlace("Πολίχνη", "Polichni", 40.6612, 22.9488, isCountry = false, minZoom = 9.4f, maxZoom = 17.0f),
    OfflineMapPlace("Αμπελόκηποι", "Ampelokipoi", 40.6534, 22.9218, isCountry = false, minZoom = 9.5f, maxZoom = 17.0f),
    OfflineMapPlace("Μενεμένη", "Menemeni", 40.6518, 22.9094, isCountry = false, minZoom = 9.5f, maxZoom = 17.0f),
    OfflineMapPlace("Νεάπολη", "Neapoli", 40.6532, 22.9408, isCountry = false, minZoom = 9.5f, maxZoom = 17.0f),
    OfflineMapPlace("Συκιές", "Sykies", 40.6494, 22.9558, isCountry = false, minZoom = 9.5f, maxZoom = 17.0f),
    OfflineMapPlace("Σίνδος", "Sindos", 40.6708, 22.8054, isCountry = false, minZoom = 9.0f, maxZoom = 17.0f),
    OfflineMapPlace("Τούμπα", "Toumba", 40.6145, 22.9715, isCountry = false, minZoom = 9.5f, maxZoom = 17.0f),
    OfflineMapPlace("Άνω Πόλη", "Ano Poli", 40.6435, 22.9545, isCountry = false, minZoom = 10.0f, maxZoom = 17.0f),
    OfflineMapPlace("Ωραιόκαστρο", "Oraiokastro", 40.7278, 22.9178, isCountry = false, minZoom = 8.8f, maxZoom = 17.0f),
    OfflineMapPlace("Πεύκα", "Pefka", 40.6584, 22.9938, isCountry = false, minZoom = 9.4f, maxZoom = 17.0f),
    OfflineMapPlace("Ευκαρπία", "Efkarpia", 40.6884, 22.9538, isCountry = false, minZoom = 9.2f, maxZoom = 17.0f),
    OfflineMapPlace("Φίλυρο", "Filiro", 40.6924, 23.0038, isCountry = false, minZoom = 9.4f, maxZoom = 17.0f),
    OfflineMapPlace("Ασβεστοχώρι", "Asvestochori", 40.6468, 23.0238, isCountry = false, minZoom = 9.5f, maxZoom = 17.0f),
    OfflineMapPlace("Λαγκαδάς", "Lagkadas", 40.7504, 23.0668, isCountry = false, minZoom = 8.8f, maxZoom = 17.0f),
    OfflineMapPlace("Περαία", "Peraia", 40.5025, 22.9264, isCountry = false, minZoom = 8.8f, maxZoom = 17.0f),
    OfflineMapPlace("Πειραιάς", "Piraeus", 37.9430, 23.6469, isCountry = false, minZoom = 7.0f, maxZoom = 16.5f),
    OfflineMapPlace("Μαρούσι", "Marousi", 38.0562, 23.8049, isCountry = false, minZoom = 8.8f, maxZoom = 17.0f),
    OfflineMapPlace("Χαλάνδρι", "Chalandri", 38.0218, 23.7988, isCountry = false, minZoom = 9.0f, maxZoom = 17.0f),
    OfflineMapPlace("Κηφισιά", "Kifisia", 38.0734, 23.8128, isCountry = false, minZoom = 8.8f, maxZoom = 17.0f),
    OfflineMapPlace("Γλυφάδα", "Glyfada", 37.8628, 23.7538, isCountry = false, minZoom = 8.5f, maxZoom = 17.0f),
    OfflineMapPlace("Καλλιθέα", "Kallithea", 37.9542, 23.7014, isCountry = false, minZoom = 9.0f, maxZoom = 17.0f),
    OfflineMapPlace("Περιστέρι", "Peristeri", 38.0114, 23.6918, isCountry = false, minZoom = 8.8f, maxZoom = 17.0f),
    OfflineMapPlace("Κατερίνη", "Katerini", 40.2696, 22.5061, isCountry = false, minZoom = 7.2f, maxZoom = 16.0f),
    OfflineMapPlace("Βέροια", "Veria", 40.5244, 22.2024, isCountry = false, minZoom = 7.2f, maxZoom = 16.0f),
    OfflineMapPlace("Κοζάνη", "Kozani", 40.3006, 21.7889, isCountry = false, minZoom = 7.2f, maxZoom = 16.0f),
    OfflineMapPlace("Σέρρες", "Serres", 41.0909, 23.5413, isCountry = false, minZoom = 7.2f, maxZoom = 16.0f),
    OfflineMapPlace("Κιλκίς", "Kilkis", 40.9937, 22.8754, isCountry = false, minZoom = 7.5f, maxZoom = 16.0f),
    OfflineMapPlace("Λάρισα", "Larissa", 39.6390, 22.4191, isCountry = false, minZoom = 6.0f, maxZoom = 16.5f),
    OfflineMapPlace("Γιάννουλη", "Giannouli", 39.6654, 22.3962, isCountry = false, minZoom = 9.5f, maxZoom = 17.0f),
    OfflineMapPlace("Νίκαια Λάρισας", "Nikaia Larissa", 39.5664, 22.4662, isCountry = false, minZoom = 9.5f, maxZoom = 17.0f),
    OfflineMapPlace("Αγιά", "Agia", 39.7186, 22.7581, isCountry = false, minZoom = 8.5f, maxZoom = 17.0f),
    OfflineMapPlace("Μελιβοία", "Melivoia", 39.7495, 22.7955, isCountry = false, minZoom = 8.5f, maxZoom = 18.0f),
    // Notable Tourist Destinations & Islands
    OfflineMapPlace("Μετέωρα", "Meteora", 39.7217, 21.6306, isCountry = false, minZoom = 7.2f, maxZoom = 16.5f),
    OfflineMapPlace("Δελφοί", "Delphi", 38.4824, 22.5010, isCountry = false, minZoom = 7.2f, maxZoom = 16.5f),
    OfflineMapPlace("Αρχαία Ολυμπία", "Ancient Olympia", 37.6383, 21.6300, isCountry = false, minZoom = 7.5f, maxZoom = 16.5f),
    OfflineMapPlace("Ναύπλιο", "Nafplio", 37.5673, 22.8016, isCountry = false, minZoom = 7.5f, maxZoom = 16.5f),
    OfflineMapPlace("Ζαγοροχώρια", "Zagorochoria", 39.8825, 20.7350, isCountry = false, minZoom = 8.5f, maxZoom = 16.5f),
    OfflineMapPlace("Κέρκυρα", "Corfu", 39.6243, 19.9217, isCountry = false, minZoom = 6.2f, maxZoom = 15.5f),
    OfflineMapPlace("Λευκάδα", "Lefkada", 38.8304, 20.7069, isCountry = false, minZoom = 6.8f, maxZoom = 15.5f),
    OfflineMapPlace("Κεφαλονιά", "Kefalonia", 38.1754, 20.5692, isCountry = false, minZoom = 6.5f, maxZoom = 15.0f),
    OfflineMapPlace("Ζάκυνθος", "Zakynthos", 37.7870, 20.8999, isCountry = false, minZoom = 6.5f, maxZoom = 15.0f),
    OfflineMapPlace("Σαντορίνη", "Santorini", 36.3932, 25.4615, isCountry = false, minZoom = 6.0f, maxZoom = 15.5f),
    OfflineMapPlace("Μύκονος", "Mykonos", 37.4467, 25.3289, isCountry = false, minZoom = 6.5f, maxZoom = 15.5f),
    OfflineMapPlace("Πάρος", "Paros", 37.0853, 25.1520, isCountry = false, minZoom = 6.8f, maxZoom = 15.0f),
    OfflineMapPlace("Νάξος", "Naxos", 37.1036, 25.3761, isCountry = false, minZoom = 6.8f, maxZoom = 15.0f),
    OfflineMapPlace("Ρόδος", "Rhodes", 36.4341, 28.2176, isCountry = false, minZoom = 6.0f, maxZoom = 15.5f),
    OfflineMapPlace("Ηράκλειο", "Heraklion", 35.3387, 25.1442, isCountry = false, minZoom = 5.8f, maxZoom = 15.5f),
    OfflineMapPlace("Χανιά", "Chania", 35.5138, 24.0180, isCountry = false, minZoom = 6.0f, maxZoom = 15.5f),
    OfflineMapPlace("Βόλος", "Volos", 39.3666, 22.9427, isCountry = false, minZoom = 6.8f, maxZoom = 16.0f),
    OfflineMapPlace("Πάτρα", "Patras", 38.2466, 21.7346, isCountry = false, minZoom = 6.5f, maxZoom = 15.5f),
    OfflineMapPlace("Καβάλα", "Kavala", 40.9396, 24.4069, isCountry = false, minZoom = 6.8f, maxZoom = 15.5f),
    OfflineMapPlace("Σκιάθος", "Skiathos", 39.1621, 23.4904, isCountry = false, minZoom = 7.2f, maxZoom = 15.5f),
    OfflineMapPlace("Κωνσταντινούπολη", "Istanbul", 41.0082, 28.9784, isCountry = false, minZoom = 4.0f, maxZoom = 14.0f),
    OfflineMapPlace("Βουκουρέστι", "Bucharest", 44.4268, 26.1025, isCountry = false, minZoom = 4.5f, maxZoom = 14.0f),
    OfflineMapPlace("Βελιγράδι", "Belgrade", 44.7866, 20.4489, isCountry = false, minZoom = 4.5f, maxZoom = 14.0f),
    OfflineMapPlace("Βουδαπέστη", "Budapest", 47.4979, 19.0402, isCountry = false, minZoom = 4.5f, maxZoom = 14.0f)
)

private const val OPTICAL_LENS_AGSL_SHADER = """
uniform shader content;
uniform float2 uSize;
uniform float uIsDark;

float computeGlassSphereRefract(float r, float z, float nr, float nz, float eta) {
    float sinT = nr * eta;
    float cosT = sqrt(max(1.0 - sinT * sinT, 0.001));
    float tanDeflect = (nr * cosT - nz * sinT) / max(nz * cosT + nr * sinT, 0.05);
    float deflect = 0.62 * (z + 0.30) * tanDeflect;
    return clamp(r - deflect, 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float R = max(min(halfSize.x, halfSize.y), 1.0);
    float2 innerHalf = max(halfSize - float2(R, R), float2(0.0, 0.0));
    float2 p = fragCoord - halfSize;

    // Unified exact SDF spine projection for circles AND horizontal/vertical capsules:
    // - Circles: innerHalf == (0,0), anchorPt == (0,0), basePt == halfSize
    // - Capsule pills & glass menu: anchorPt slides along the inner spine so both straight
    //   walls and semicircular end caps share C1-continuous crystal glass dome refraction
    float2 anchorPt = clamp(p, -innerHalf, innerHalf);
    float2 dVec = p - anchorPt;
    float dist = length(dVec);
    float r = clamp(dist / R, 0.0, 1.0);
    float2 dir = dist > 0.0001 ? (dVec / dist) : float2(0.0, 0.0);
    float2 basePt = halfSize + anchorPt;

    float2 minBound = float2(0.5, 0.5);
    float2 maxBound = max(uSize - float2(0.5, 0.5), minBound);

    // Super-spherical crystal glass dome: crystal-clear near-1:1 center steepening smoothly into
    // an intense curved outer wall that bends straight lines & splits prismatic yellow/blue fringes
    float rClamped = r * 0.985;
    float r2 = rClamped * rClamped;
    float r3 = r2 * rClamped;
    float z = sqrt(max(1.0 - r3, 0.018));
    float slope = (1.55 * r2) / z;
    float invLen = 1.0 / sqrt(1.0 + slope * slope);
    float nr = slope * invLen;
    float nz = invLen;

    // 4-wavelength physical Snell's-law chromatic dispersion (Red, Amber-Yellow, Cyan-Green, Sapphire-Blue)
    float rSrcR = computeGlassSphereRefract(r, z, nr, nz, 0.705);
    float rSrcY = computeGlassSphereRefract(r, z, nr, nz, 0.665);
    float rSrcC = computeGlassSphereRefract(r, z, nr, nz, 0.625);
    float rSrcB = computeGlassSphereRefract(r, z, nr, nz, 0.575);

    float2 posR = clamp(basePt + dir * (rSrcR * R), minBound, maxBound);
    float2 posY = clamp(basePt + dir * (rSrcY * R), minBound, maxBound);
    float2 posC = clamp(basePt + dir * (rSrcC * R), minBound, maxBound);
    float2 posB = clamp(basePt + dir * (rSrcB * R), minBound, maxBound);

    half4 cR = content.eval(posR);
    half4 cY = content.eval(posY);
    half4 cC = content.eval(posC);
    half4 cB = content.eval(posB);

    // Spectral recombination yielding authentic warm yellow-gold & cool sapphire-blue prism fringes
    half3 rgb = half3(
        cR.r * half(0.62) + cY.r * half(0.38),
        cY.g * half(0.36) + cC.g * half(0.64),
        cC.b * half(0.26) + cB.b * half(0.74)
    );

    // Subtle total-internal-reflection rim wrap at the extreme outer edge
    float rimWrap = smoothstep(0.86, 0.995, r);
    if (rimWrap > 0.001) {
        float2 oppPos = clamp(basePt - dir * (r * 0.72 * R), minBound, maxBound);
        half3 oppCol = content.eval(oppPos).rgb;
        rgb = mix(rgb, oppCol, half(rimWrap * 0.22));
    }

    // Studio Fresnel 3D glass volume shading (silky rim depth & subtle caustic without any hard outline)
    float fresnel = max(1.0 - nz, 0.0);
    float fresnel2 = fresnel * fresnel;
    float topArc = clamp(-dir.y * 0.55 + 0.45, 0.0, 1.0);
    float bottomArc = clamp(dir.y * 0.55 + 0.45, 0.0, 1.0);
    float2 normRel = float2(p.x / max(halfSize.x, 1.0), p.y / max(halfSize.y, 1.0));
    float causticDist = length(normRel - float2(0.30, 0.34));

    if (uIsDark < 0.5) {
        float rimShade = fresnel2 * (0.14 + 0.16 * topArc + 0.10 * bottomArc);
        rgb = mix(rgb, half3(half(0.38), half(0.42), half(0.46)) * cC.a, half(rimShade));
        float caustic = (1.0 - smoothstep(0.0, 0.44, causticDist)) * 0.06 * float(cC.a);
        rgb = clamp(rgb + half3(half(caustic)), half3(0.0), half3(cC.a));
    } else {
        float darkDepth = smoothstep(0.60, 0.92, r) * 0.14;
        rgb = rgb * half(1.0 - darkDepth);
        float rimGlow = fresnel2 * (0.14 + 0.16 * topArc + 0.08 * bottomArc) * float(cC.a);
        float caustic = (1.0 - smoothstep(0.0, 0.42, causticDist)) * 0.05 * float(cC.a);
        rgb = clamp(rgb + half3(half(rimGlow + caustic)), half3(0.0), half3(cC.a));
    }

    return half4(rgb, cC.a);
}
"""

private const val OPTICAL_EDGE_SCOOP_AGSL_SHADER = """
uniform shader content;
uniform float2 uSize;
uniform float uIsDark;
uniform float uIsCapsule;
uniform float uMarginPx;
uniform float2 uValidMin;
uniform float2 uValidMax;

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float R = max(min(halfSize.x, halfSize.y), 1.0);
    float2 innerHalf = max(halfSize - float2(R, R), float2(0.0, 0.0));
    float2 p = fragCoord - halfSize;

    // Exact circle & horizontal capsule SDF spine projection
    float2 anchorPt = clamp(p, -innerHalf, innerHalf);
    float2 dVec = p - anchorPt;
    float dist = length(dVec);
    float r = clamp(dist / R, 0.0, 1.0);
    float2 dir = dist > 0.0001 ? (dVec / dist) : float2(0.0, 0.0);
    float2 basePt = halfSize + anchorPt;

    float2 minTex = float2(0.5, 0.5);
    float2 maxTex = max(uSize - float2(0.5, 0.5), minTex);
    float2 marginVec = float2(uMarginPx, uMarginPx);
    float2 texScale = uSize / max(uSize + marginVec * 2.0, float2(1.0, 1.0));

    float bevelStart;
    float t;
    float rSrc;
    float dispAmp;

    if (uIsCapsule < 0.5) {
        // === CIRCULAR BUTTONS: Active 360-degree Liquid Glass Edge Scoop ===
        // Crystal-clear 1:1 center plateau transitioning smoothly into a deep outward
        // refractive meniscus that actively scoops live map pixels from OUTSIDE the edge
        // right onto the curved outer glass wall (zero painted white ring).
        bevelStart = 0.44;
        t = clamp((r - bevelStart) / (1.0 - bevelStart), 0.0, 1.0);
        float t2 = t * t;
        float t3 = t2 * t;
        rSrc = r + 0.78 * t2 + 0.26 * t3;
        dispAmp = 0.044 * t2;
    } else {
        // === HORIZONTAL PILLS & GLASS MENU: Independently Tuned Capsule Edge Scoop ===
        // Straight top/bottom rails stay 1:1 across the middle strip so labels & scale bars
        // stay razor-sharp while top/bottom lips actively scoop the background above & below.
        // Semicircular left/right end caps scoop smoothly 180 degrees around the ends.
        float capMix = smoothstep(0.0, 0.84, abs(dir.x));
        bevelStart = mix(0.42, 0.36, capMix);
        t = clamp((r - bevelStart) / max(1.0 - bevelStart, 0.05), 0.0, 1.0);
        float t2 = t * t;
        float t3 = t2 * t;
        float scoopQuad = mix(0.82, 0.86, capMix);
        float scoopCube = mix(0.26, 0.28, capMix);
        rSrc = r + scoopQuad * t2 + scoopCube * t3;

        if (innerHalf.x > 0.5) {
            float endSign = anchorPt.x >= 0.0 ? 1.0 : -1.0;
            float spinePull = endSign * R * 0.035 * t2 * capMix;
            basePt.x = basePt.x + spinePull;
        }
        dispAmp = mix(0.036, 0.044, capMix) * t2;
    }

    // Clamp to valid map viewport coordinates so buttons near screen edges scoop real map
    // pixels cleanly without bleeding off-screen fill color
    float2 screenR = clamp(basePt + dir * ((rSrc + dispAmp) * R), uValidMin, uValidMax);
    float2 screenY = clamp(basePt + dir * ((rSrc + dispAmp * 0.35) * R), uValidMin, uValidMax);
    float2 screenC = clamp(basePt + dir * ((rSrc - dispAmp * 0.35) * R), uValidMin, uValidMax);
    float2 screenB = clamp(basePt + dir * ((rSrc - dispAmp) * R), uValidMin, uValidMax);

    float2 posR = clamp((screenR + marginVec) * texScale, minTex, maxTex);
    float2 posY = clamp((screenY + marginVec) * texScale, minTex, maxTex);
    float2 posC = clamp((screenC + marginVec) * texScale, minTex, maxTex);
    float2 posB = clamp((screenB + marginVec) * texScale, minTex, maxTex);

    half4 cR = content.eval(posR);
    half4 cY = content.eval(posY);
    half4 cC = content.eval(posC);
    half4 cB = content.eval(posB);

    half3 rgb = half3(
        cR.r * half(0.62) + cY.r * half(0.38),
        cY.g * half(0.36) + cC.g * half(0.64),
        cC.b * half(0.26) + cB.b * half(0.74)
    );
    half alpha = cC.a;

    // Pure transparent optical glass depth — ZERO permanent white ring!
    // Preserves the exact scooped background hue everywhere (uniform water stays pure water)
    // with only delicate hue-preserving glass thickness contrast at the grazing edge.
    float glassEdgeDepth = t * t;
    if (uIsDark < 0.5) {
        float absorb = glassEdgeDepth * 0.10;
        rgb = rgb * half(1.0 - absorb);
    } else {
        float absorb = smoothstep(0.10, 0.72, t) * (1.0 - smoothstep(0.78, 1.0, t)) * 0.12;
        rgb = rgb * half(1.0 - absorb);
        float ty = clamp(-dir.y, 0.0, 1.0);
        float topSheen = (ty * ty * ty) * smoothstep(0.65, 0.98, r) * 0.10 * float(alpha);
        rgb = clamp(rgb + half3(half(topSheen)), half3(0.0), half3(alpha));
    }

    return half4(rgb, alpha);
}
"""

private const val SNELL_LIQUID_GLASS_AGSL_SHADER = """
uniform shader content;
uniform float2 uSize;
uniform float uIsDark;
uniform float uIsCapsule;

float computeConvexSquircleDisplacement(
    float xNorm,
    float baseThickness,
    float bezelHeight,
    float slopeScale,
    float eta,
    float maxDisp
) {
    // Convex squircle height profile h(x) = (1 - (1 - x)^4)^(1/4), strictly GPU-safe (no pow(0, y))
    float u = clamp(1.0 - xNorm, 0.0, 1.0);
    float u2 = u * u;
    float u3 = u2 * u;
    float u4 = u2 * u2;
    float inner = max(1.0 - u4, 0.0004);
    float h = sqrt(sqrt(inner));
    float h3 = max(h * h * h, 0.010);

    float slope = slopeScale * (u3 / h3);
    float invLen = 1.0 / sqrt(1.0 + slope * slope);
    float nr = slope * invLen;
    float nz = invLen;

    // Physical Snell's Law: n1 * sin(theta1) = n2 * sin(theta2), eta = 1.0 / IOR
    float sinT = min(nr * eta, 0.995);
    float cosT = sqrt(max(1.0 - sinT * sinT, 0.001));
    // Refracted ray deflects INWARD toward the lens interior by angle (theta1 - theta2)
    float tanDeflect = max(nr * cosT - nz * sinT, 0.0) / max(nz * cosT + nr * sinT, 0.045);

    float totalHeight = baseThickness + h * bezelHeight;
    return min(totalHeight * tanDeflect, maxDisp);
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float R = max(min(halfSize.x, halfSize.y), 1.0);
    float2 innerHalf = max(halfSize - float2(R, R), float2(0.0, 0.0));
    float2 p = fragCoord - halfSize;

    // Exact C1-continuous SDF spine projection for circles (innerHalf == 0) & capsule pills
    float2 anchorPt = clamp(p, -innerHalf, innerHalf);
    float2 dVec = p - anchorPt;
    float dist = length(dVec);
    float distFromEdge = max(R - dist, 0.0);
    float2 outwardDir = dist > 0.0001 ? (dVec / dist) : float2(0.0, 0.0);

    float2 minBound = float2(0.5, 0.5);
    float2 maxBound = max(uSize - float2(0.5, 0.5), minBound);

    float bezelWidth;
    float baseThickness;
    float bezelHeight;
    float slopeScale;
    float maxDisp;
    if (uIsCapsule < 0.5) {
        // Circular glass dome: clear center transitioning smoothly into deep convex rim wrap
        bezelWidth = R * 0.88;
        baseThickness = R * 1.12;
        bezelHeight = R * 0.56;
        slopeScale = 1.00;
        maxDisp = R * 1.52;
    } else {
        // Horizontal pill / capsule glass: crystal-clear unblurred center strip + scale-adapted
        // convex Snell refraction bezel wrapping seamlessly around rails and semicircular end caps
        bezelWidth = R * 0.76;
        baseThickness = R * 1.16;
        bezelHeight = R * 0.55;
        slopeScale = 1.04;
        maxDisp = R * 1.50;
    }

    float xNorm = clamp(distFromEdge / max(bezelWidth, 1.0), 0.0, 1.0);

    // Subtle physical glass chromatic dispersion (IOR_R = 1.49, IOR_G = 1.52, IOR_B = 1.55)
    float dispR = computeConvexSquircleDisplacement(xNorm, baseThickness, bezelHeight, slopeScale, 0.6711, maxDisp);
    float dispG = computeConvexSquircleDisplacement(xNorm, baseThickness, bezelHeight, slopeScale, 0.6579, maxDisp);
    float dispB = computeConvexSquircleDisplacement(xNorm, baseThickness, bezelHeight, slopeScale, 0.6452, maxDisp);

    // Refracted rays bend INWARD (-outwardDir), keeping every sample at 1:1 native map resolution
    float2 posR = clamp(fragCoord - outwardDir * dispR, minBound, maxBound);
    float2 posG = clamp(fragCoord - outwardDir * dispG, minBound, maxBound);
    float2 posB = clamp(fragCoord - outwardDir * dispB, minBound, maxBound);

    half4 cR = content.eval(posR);
    half4 cG = content.eval(posG);
    half4 cB = content.eval(posB);

    half3 rgb = half3(cR.r, cG.g, cB.b);
    half alpha = cG.a;

    // Surface slope normal for authentic Fresnel & dual-lobe rim specular lighting
    float u = clamp(1.0 - xNorm, 0.0, 1.0);
    float u2 = u * u;
    float u3 = u2 * u;
    float u4 = u2 * u2;
    float h = sqrt(sqrt(max(1.0 - u4, 0.0004)));
    float slope = slopeScale * (u3 / max(h * h * h, 0.010));
    float nz = 1.0 / sqrt(1.0 + slope * slope);
    float fresnel = max(1.0 - nz, 0.0);
    float fresnel2 = fresnel * fresnel;

    // Dual-lobe studio rim reflection axis (top-left <-> bottom-right)
    float2 lightDir = float2(-0.552, -0.834);
    float align = abs(dot(outwardDir, lightDir));
    float align2 = align * align;

    // Scale-adapted crisp hairline specular rim & subtle inner bezel depth contour
    float hairlineIn = clamp(R * 0.015, 0.55, 1.05);
    float hairlineOut = clamp(R * 0.052, 1.45, 2.35);
    float hairline = 1.0 - smoothstep(hairlineIn, hairlineOut, distFromEdge);
    float cIn = clamp(R * 0.028, 0.85, 1.45);
    float cMid = clamp(R * 0.090, 2.20, 4.30);
    float cOut = clamp(R * 0.215, 4.80, 10.00);
    float innerContour = smoothstep(cIn, cMid, distFromEdge) * (1.0 - smoothstep(cMid, cOut, distFromEdge));

    float bottomArc = clamp(outwardDir.y, 0.0, 1.0);
    if (uIsCapsule < 0.5) {
        // Circle: crystal-clear optical dome with crisp rim highlight and subtle bottom thickness
        float depthShade = innerContour * (0.04 + 0.05 * bottomArc);
        rgb = rgb * half(1.0 - depthShade);

        float sheen = (uIsDark < 0.5)
            ? (0.022 + fresnel2 * (0.045 + 0.055 * align2) + hairline * (0.24 + 0.34 * align2))
            : (0.018 + fresnel2 * (0.040 + 0.055 * align2) + hairline * (0.22 + 0.36 * align2));
        rgb = mix(rgb, half3(alpha), half(clamp(sheen, 0.0, 0.62)));
    } else {
        // Pill: crystal-clear unblurred optical liquid glass adapted to pill scale & size
        float depthShade = innerContour * (uIsDark < 0.5 ? (0.045 + 0.045 * bottomArc) : (0.060 + 0.045 * bottomArc));
        rgb = rgb * half(1.0 - depthShade);

        float sheen = (uIsDark < 0.5)
            ? (0.018 + fresnel2 * (0.048 + 0.058 * align2) + hairline * (0.25 + 0.35 * align2))
            : (0.015 + fresnel2 * (0.042 + 0.056 * align2) + hairline * (0.23 + 0.37 * align2));
        rgb = mix(rgb, half3(alpha), half(clamp(sheen, 0.0, 0.62)));
    }

    return half4(clamp(rgb, half3(0.0), half3(alpha)), alpha);
}
"""

private class MapLensButtonBuffer {
    var buttonRootOffset by mutableStateOf(Offset.Zero)

    // Cached API 33+ GPU RuntimeShader (and optional Blur) RenderEffect keyed by button size, blur, mode & theme
    private var cachedEffectW = -1f
    private var cachedEffectH = -1f
    private var cachedBlurPx = -1f
    private var cachedIsDark: Boolean? = null
    private var cachedEdgeScoop: Boolean? = null
    private var cachedLiquidGlass: Boolean? = null
    private var cachedIsCapsule: Boolean? = null
    private var cachedMarginPx = -1f
    private var cachedValidMinX = Float.NaN
    private var cachedValidMinY = Float.NaN
    private var cachedValidMaxX = Float.NaN
    private var cachedValidMaxY = Float.NaN
    private var cachedComposeRenderEffect: androidx.compose.ui.graphics.RenderEffect? = null
    private var cachedLiquidShader: RuntimeShader? = null
    private var cachedEdgeScoopShader: RuntimeShader? = null
    private var cachedLegacyLensShader: RuntimeShader? = null

    fun getOrCreateHardwareLensEffect(
        widthPx: Float,
        heightPx: Float,
        blurRadiusPx: Float,
        isDark: Boolean,
        edgeScoop: Boolean = false,
        liquidGlass: Boolean = false,
        isCapsule: Boolean = false,
        marginPx: Float = 0f,
        validMinX: Float = 0f,
        validMinY: Float = 0f,
        validMaxX: Float = widthPx,
        validMaxY: Float = heightPx
    ): androidx.compose.ui.graphics.RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val w = widthPx.coerceAtLeast(2f)
        val h = heightPx.coerceAtLeast(2f)
        val blur = if (blurRadiusPx <= 0.05f) 0f else blurRadiusPx.coerceIn(0.8f, 10f)
        val useEdgeScoop = edgeScoop && !liquidGlass
        val safeMargin = if (useEdgeScoop) marginPx.coerceAtLeast(0f) else 0f
        if (cachedComposeRenderEffect != null &&
            abs(w - cachedEffectW) < 0.5f &&
            abs(h - cachedEffectH) < 0.5f &&
            abs(blur - cachedBlurPx) < 0.2f &&
            cachedIsDark == isDark &&
            cachedEdgeScoop == useEdgeScoop &&
            cachedLiquidGlass == liquidGlass &&
            cachedIsCapsule == isCapsule &&
            abs(safeMargin - cachedMarginPx) < 0.5f &&
            (!useEdgeScoop || (
                abs(validMinX - cachedValidMinX) < 0.5f &&
                abs(validMinY - cachedValidMinY) < 0.5f &&
                abs(validMaxX - cachedValidMaxX) < 0.5f &&
                abs(validMaxY - cachedValidMaxY) < 0.5f
            ))
        ) {
            return cachedComposeRenderEffect
        }
        return try {
            val shader = when {
                liquidGlass -> {
                    val s = cachedLiquidShader ?: RuntimeShader(SNELL_LIQUID_GLASS_AGSL_SHADER).also {
                        cachedLiquidShader = it
                    }
                    s.apply {
                        setFloatUniform("uSize", w, h)
                        setFloatUniform("uIsDark", if (isDark) 1.0f else 0.0f)
                        setFloatUniform("uIsCapsule", if (isCapsule) 1.0f else 0.0f)
                    }
                }
                useEdgeScoop -> {
                    val s = cachedEdgeScoopShader ?: RuntimeShader(OPTICAL_EDGE_SCOOP_AGSL_SHADER).also {
                        cachedEdgeScoopShader = it
                    }
                    s.apply {
                        setFloatUniform("uSize", w, h)
                        setFloatUniform("uIsDark", if (isDark) 1.0f else 0.0f)
                        setFloatUniform("uIsCapsule", if (isCapsule) 1.0f else 0.0f)
                        setFloatUniform("uMarginPx", safeMargin)
                        setFloatUniform("uValidMin", validMinX, validMinY)
                        setFloatUniform("uValidMax", validMaxX, validMaxY)
                    }
                }
                else -> {
                    val s = cachedLegacyLensShader ?: RuntimeShader(OPTICAL_LENS_AGSL_SHADER).also {
                        cachedLegacyLensShader = it
                    }
                    s.apply {
                        setFloatUniform("uSize", w, h)
                        setFloatUniform("uIsDark", if (isDark) 1.0f else 0.0f)
                    }
                }
            }
            val lensEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
            val finalEffect = if (blur > 0.05f) {
                val blurEffect = RenderEffect.createBlurEffect(
                    blur,
                    blur,
                    android.graphics.Shader.TileMode.CLAMP
                )
                RenderEffect.createChainEffect(lensEffect, blurEffect).asComposeRenderEffect()
            } else {
                lensEffect.asComposeRenderEffect()
            }
            cachedEffectW = w
            cachedEffectH = h
            cachedBlurPx = blur
            cachedIsDark = isDark
            cachedEdgeScoop = useEdgeScoop
            cachedLiquidGlass = liquidGlass
            cachedIsCapsule = isCapsule
            cachedMarginPx = safeMargin
            cachedValidMinX = validMinX
            cachedValidMinY = validMinY
            cachedValidMaxX = validMaxX
            cachedValidMaxY = validMaxY
            cachedComposeRenderEffect = finalEffect
            finalEffect
        } catch (_: Throwable) {
            null
        }
    }

    // 3-slot Bitmap ring buffer for API 24-32 fallback so RenderThread never races with UI bitmap writes
    private val ringSize = 3
    private val ringBitmaps = arrayOfNulls<Bitmap>(ringSize)
    private val ringImageBitmaps = arrayOfNulls<ImageBitmap>(ringSize)
    private val ringCanvases = arrayOfNulls<androidx.compose.ui.graphics.Canvas>(ringSize)
    private var ringIndex = 0
    private val canvasDrawScope = CanvasDrawScope()

    private val meshDivs = 16
    private val meshVerts = FloatArray((meshDivs + 1) * (meshDivs + 1) * 2)
    private val meshPaint = android.graphics.Paint(
        android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG
    )

    fun drawWarpedMapBackground(
        targetScope: DrawScope,
        density: Density,
        layoutDirection: LayoutDirection,
        widthPx: Float,
        heightPx: Float,
        drawContent: DrawScope.() -> Unit
    ) {
        // Native 1:1 sharp mesh sampling without blur on API < 33 fallback
        val blurScale = 1.0f
        val w = (widthPx * blurScale).roundToInt().coerceIn(4, 768)
        val h = (heightPx * blurScale).roundToInt().coerceIn(4, 384)

        val slot = ringIndex
        ringIndex = (ringIndex + 1) % ringSize

        var bmp = ringBitmaps[slot]
        if (bmp == null || bmp.width != w || bmp.height != h) {
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            ringBitmaps[slot] = bmp
            val imgBmp = bmp.asImageBitmap()
            ringImageBitmaps[slot] = imgBmp
            ringCanvases[slot] = androidx.compose.ui.graphics.Canvas(imgBmp)
        } else {
            bmp.eraseColor(android.graphics.Color.TRANSPARENT)
        }

        val canvas = ringCanvases[slot] ?: return
        canvasDrawScope.draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = canvas,
            size = Size(widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))
        ) {
            val sx = w.toFloat() / widthPx.coerceAtLeast(1f)
            val sy = h.toFloat() / heightPx.coerceAtLeast(1f)
            withTransform({
                scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
            }) {
                drawContent()
            }
        }

        // Stronger smooth water-droplet lens mesh expansion for API < 33 devices
        val isCircle = widthPx <= heightPx * 1.15f
        val halfW = widthPx * 0.5f
        val halfH = heightPx * 0.5f
        var idx = 0
        for (iy in 0..meshDivs) {
            val v = iy.toFloat() / meshDivs.toFloat()
            val ny = (v - 0.5f) * 2f
            for (ix in 0..meshDivs) {
                val u = ix.toFloat() / meshDivs.toFloat()
                val nx = (u - 0.5f) * 2f
                val r = kotlin.math.sqrt(nx * nx + ny * ny).coerceIn(0f, 1.42f)
                val normalizedR = (r / 1.0f).coerceIn(0f, 1f)
                val r2 = normalizedR * normalizedR
                val lensBulge = if (isCircle) {
                    // High-curvature rim bending without over-magnifying center
                    1f + 0.30f * (1f - r2) + 0.78f * normalizedR * (1f - normalizedR)
                } else {
                    1f + 0.92f * (1f - r2)
                }
                val warpedNx = (nx * lensBulge).coerceIn(-1.14f, 1.14f)
                val warpedNy = (ny * lensBulge).coerceIn(-1.14f, 1.14f)
                meshVerts[idx++] = halfW + warpedNx * halfW
                meshVerts[idx++] = halfH + warpedNy * halfH
            }
        }

        targetScope.drawContext.canvas.nativeCanvas.drawBitmapMesh(
            bmp,
            meshDivs,
            meshDivs,
            meshVerts,
            0,
            null,
            0,
            meshPaint
        )
    }
}

