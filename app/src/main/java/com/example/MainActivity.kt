package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import com.example.receiver.ParkingAlarmDismissReceiver
import com.example.ui.components.AnimatedNavIcon
import com.example.ui.components.GpsSignalErrorDialog
import com.example.ui.components.WhatsNewSheet
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.getAppStrings
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.BluetoothSettingsScreen
import com.example.ui.screens.DeveloperOptionsScreen
import com.example.ui.screens.CompassRadarScreen
import com.example.ui.screens.HistoryHeatmapMapScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.ParkingViewModel

import android.app.KeyguardManager
import android.view.WindowManager
import androidx.compose.runtime.compositionLocalOf

val LocalIsDeviceLockedForNav = compositionLocalOf { false }

class MainActivity : ComponentActivity() {

    private val viewModel: ParkingViewModel by viewModels()
    private val isDeviceLockedState = mutableStateOf(false)
    private var lockStateReceiver: BroadcastReceiver? = null

    private fun refreshKeyguardLockState() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        isDeviceLockedState.value = km?.isKeyguardLocked == true
    }

    private fun updateNavigationLockscreenFlags(navActive: Boolean, isLocked: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(navActive)
                setTurnScreenOn(false)
            } else {
                @Suppress("DEPRECATION")
                if (navActive) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
                }
            }
            if (navActive && !isLocked) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        } catch (_: Exception) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshKeyguardLockState()
        val lockFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        if (viewModel.isInAppMapNavigationActive.value) {
                            isDeviceLockedState.value = true
                        } else {
                            refreshKeyguardLockState()
                        }
                    }
                    Intent.ACTION_SCREEN_ON -> refreshKeyguardLockState()
                    Intent.ACTION_USER_PRESENT -> isDeviceLockedState.value = false
                }
                updateNavigationLockscreenFlags(
                    viewModel.isInAppMapNavigationActive.value,
                    isDeviceLockedState.value
                )
            }
        }
        lockStateReceiver = receiver
        ContextCompat.registerReceiver(this, receiver, lockFilter, ContextCompat.RECEIVER_NOT_EXPORTED)

        // Keep window flags in sync with navigation state even when Activity is stopped / screen-off
        lifecycleScope.launch {
            viewModel.isInAppMapNavigationActive.collect { navActive ->
                updateNavigationLockscreenFlags(navActive, isDeviceLockedState.value)
            }
        }

        com.example.ui.components.CarBluetoothBannerSession.resetSession()
        enableEdgeToEdge()
        configureHighRefreshRate()

        com.example.util.UpdateManager.scheduleDailyUpdateCheck(this)
        com.example.util.UpdateManager.checkForUpdates(this, isAutomatic = true, language = viewModel.appLanguage.value)

        if (savedInstanceState == null) {
            handleIntent(intent)
        }

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val oledMode by viewModel.oledMode.collectAsStateWithLifecycle()
            val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
            val autoSunTheme by viewModel.autoSunTheme.collectAsStateWithLifecycle()
            val isDaytime by viewModel.isDaytime.collectAsStateWithLifecycle()
            val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
            val vehicleType by viewModel.vehicleType.collectAsStateWithLifecycle()
            val textWeight by viewModel.devTextWeight.collectAsStateWithLifecycle()
            val isSimpleScrollEnabled by viewModel.isDevSimpleScrollEnabled.collectAsStateWithLifecycle()
            val isSmoothThemeTransitionEnabled by viewModel.isDevSmoothThemeTransitionEnabled.collectAsStateWithLifecycle()
            val isFadeThemeTransitionEnabled by viewModel.isDevFadeThemeTransitionEnabled.collectAsStateWithLifecycle()
            val isDynamicArtworkEnabled by viewModel.isDevDynamicArtworkEnabled.collectAsStateWithLifecycle()
            val isArtwork3dHueShiftEnabled by viewModel.isDevArtwork3dHueShiftEnabled.collectAsStateWithLifecycle()
            val isInAppMapNavActive by viewModel.isInAppMapNavigationActive.collectAsStateWithLifecycle()
            val isDeviceLocked = isDeviceLockedState.value
            val strings = remember(appLanguage, vehicleType) { getAppStrings(appLanguage, vehicleType) }

            LaunchedEffect(isInAppMapNavActive, isDeviceLocked) {
                updateNavigationLockscreenFlags(isInAppMapNavActive, isDeviceLocked)
            }

            CompositionLocalProvider(
                LocalAppStrings provides strings,
                LocalIsDeviceLockedForNav provides isDeviceLocked,
                com.example.util.LocalDisableSmoothScroll provides isSimpleScrollEnabled
            ) {
                MyApplicationTheme(
                    themeMode = themeMode,
                    dynamicColor = dynamicColor,
                    oledMode = oledMode,
                    autoSunTheme = autoSunTheme,
                    isDaytime = isDaytime,
                    textWeight = textWeight,
                    smoothThemeTransition = isSmoothThemeTransitionEnabled,
                    fadeThemeTransition = isFadeThemeTransitionEnabled,
                    dynamicArtworkEnabled = isDynamicArtworkEnabled,
                    artwork3dHueShiftEnabled = isArtwork3dHueShiftEnabled
                ) {
                    PixelParkingApp(viewModel)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onResume() {
        super.onResume()
        refreshKeyguardLockState()
        updateNavigationLockscreenFlags(
            viewModel.isInAppMapNavigationActive.value,
            isDeviceLockedState.value
        )
        configureHighRefreshRate()
        if (com.example.service.AutoParkLocationService.isMonitoringEnabled(this)) {
            com.example.service.AutoParkLocationService.startMonitoring(this)
        }
        if (com.example.util.WhatsNewManager.checkShouldShowAfterUpdate(this)) {
            viewModel.showWhatsNewWindow()
        }
    }

    override fun onStop() {
        super.onStop()
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        val isScreenLockedOrOff = (km?.isKeyguardLocked == true) || (pm?.isInteractive == false)
        val keepNavAlive = viewModel.isInAppMapNavigationActive.value && isScreenLockedOrOff
        updateNavigationLockscreenFlags(viewModel.isInAppMapNavigationActive.value, isDeviceLockedState.value || isScreenLockedOrOff)
        if (!isChangingConfigurations) {
            com.example.ui.components.CarBluetoothBannerSession.resetSession()
            viewModel.onAppBackgrounded(keepNavigationAliveForLockscreen = keepNavAlive)
        }
        if (!keepNavAlive) {
            com.example.ui.screens.MapTileEngine.clearMemoryCache()
            com.example.ui.screens.HighZoomVectorEngine.trimMemory(keepAll = false)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        lockStateReceiver?.let {
            runCatching { unregisterReceiver(it) }
        }
        lockStateReceiver = null
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            refreshKeyguardLockState()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun configureHighRefreshRate() {
        try {
            // On Android 11+ (API 30+), avoid pinning preferredDisplayModeId to a fixed 120Hz mode so LTPO OLED
            // panels can use native Variable Refresh Rate (ramping to 120Hz on touch/animations and dropping
            // to 10-60Hz when static for ~15-25% lower display power draw).
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val params = window.attributes
                if (params.preferredDisplayModeId != 0 || params.preferredRefreshRate != 0f) {
                    params.preferredDisplayModeId = 0
                    params.preferredRefreshRate = 0f
                    window.attributes = params
                }
            }
        } catch (_: Exception) {}
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val isLaunchedFromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        when (intent.getStringExtra("action")) {
            "open_radar" -> viewModel.selectTab(AppTab.COMPASS_RADAR)
            "open_home" -> viewModel.selectTab(AppTab.DASHBOARD)
            "timer_expired" -> {
                viewModel.selectTab(AppTab.DASHBOARD)
                viewModel.syncTimerStateFromPrefs()
            }
        }
        
        if (intent.action == android.service.quicksettings.TileService.ACTION_QS_TILE_PREFERENCES) {
            viewModel.handleQsTileLongPress()
        }

        if (isLaunchedFromHistory) {
            return
        }

        // Handle shared coordinates via Android Share Sheet (ACTION_SEND)
        if (intent.action == Intent.ACTION_SEND && !intent.getBooleanExtra("shared_coords_processed", false)) {
            val clip = intent.clipData
            val clipText = if (clip != null && clip.itemCount > 0) {
                (0 until clip.itemCount).mapNotNull { i ->
                    clip.getItemAt(i).text?.toString() ?: clip.getItemAt(i).uri?.toString()
                }.joinToString("\n")
            } else null

            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            val extraText = intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()

            val combined = listOfNotNull(subject, extraText, clipText, intent.dataString)
                .joinToString("\n")
                .trim()

            if (combined.isNotBlank()) {
                intent.putExtra("shared_coords_processed", true)
                viewModel.importSharedCoordinates(combined)
            }
        }

        // Handle opening coordinates/maps links directly (ACTION_VIEW)
        if (intent.action == Intent.ACTION_VIEW && !intent.getBooleanExtra("shared_coords_processed", false)) {
            val dataUri = intent.dataString ?: intent.data?.toString()
            val extraText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val combined = listOfNotNull(dataUri, extraText).joinToString("\n").trim()
            if (combined.isNotBlank()) {
                intent.putExtra("shared_coords_processed", true)
                viewModel.importSharedCoordinates(combined)
            }
        }
    }
}

@Composable
fun PixelParkingApp(viewModel: ParkingViewModel) {
    val context = LocalContext.current
    val drawer3dPalette = com.example.ui.components.rememberDrawer3dPalette()
    LaunchedEffect(drawer3dPalette) {
        delay(120L)
        com.example.ui.components.Drawer3dEngine.prewarm(drawer3dPalette)
    }
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val activeSpot by viewModel.activeSpot.collectAsStateWithLifecycle()
    val allSpots by viewModel.allSpots.collectAsStateWithLifecycle()
    val allDevices by viewModel.allDevices.collectAsStateWithLifecycle()
    val compassState by viewModel.compassState.collectAsStateWithLifecycle()
    val telemetry by viewModel.navigationTelemetry.collectAsStateWithLifecycle()
    val showTimerDialog by viewModel.showTimerDialog.collectAsStateWithLifecycle()
    val showWhatsNew by viewModel.showWhatsNew.collectAsStateWithLifecycle()
    val whatsNewMessage by viewModel.whatsNewMessage.collectAsStateWithLifecycle()
    val showVehicleSelection by viewModel.showVehicleSelection.collectAsStateWithLifecycle()
    val isVehicleSelectionFirstTime by viewModel.isVehicleSelectionFirstTime.collectAsStateWithLifecycle()
    val currentVehicleType by viewModel.vehicleType.collectAsStateWithLifecycle()
    val gpsSignalError by viewModel.gpsSignalErrorInfo.collectAsStateWithLifecycle()
    val isEditSpotSheetOpen by viewModel.isEditSpotSheetOpen.collectAsStateWithLifecycle()

    val blurRadius by animateDpAsState(
        targetValue = if (gpsSignalError != null || showWhatsNew || showVehicleSelection || selectedTab == AppTab.BLUETOOTH_AUTO || selectedTab == AppTab.ABOUT || isEditSpotSheetOpen) 20.dp else 0.dp,
        animationSpec = tween(durationMillis = 300),
        label = "screen_blur"
    )

    val coroutineScope = rememberCoroutineScope()
    val mainTabs = remember {
        listOf(
            AppTab.DASHBOARD,
            AppTab.COMPASS_RADAR,
            AppTab.HISTORY,
            AppTab.SETTINGS
        )
    }

    val pagerState = rememberPagerState(
        initialPage = mainTabs.indexOf(selectedTab).coerceAtLeast(0),
        pageCount = { mainTabs.size }
    )
    val latestSelectedTab by androidx.compose.runtime.rememberUpdatedState(selectedTab)

    // Listen for internal notification-bar dismiss events from lockscreen or notification tray
    DisposableEffect(Unit) {
        val filter = IntentFilter(ParkingAlarmDismissReceiver.ACTION_INTERNAL_DISMISS_ALARM)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                viewModel.dismissTimerAlarm()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
    }

    // Handle system device back button for GPS dialog, Vehicle Selection, What's New window, or screen navigation
    BackHandler(enabled = gpsSignalError != null || showVehicleSelection || showWhatsNew || viewModel.canNavigateBack || selectedTab != AppTab.DASHBOARD) {
        if (gpsSignalError != null) {
            viewModel.dismissGpsSignalErrorDialog(cleanupPendingPhotos = true)
        } else if (showVehicleSelection) {
            viewModel.dismissVehicleSelectionSheet()
        } else if (showWhatsNew) {
            viewModel.dismissWhatsNewWindow()
        } else {
            viewModel.navigateBack()
        }
    }

    var isNavBarVisible by rememberSaveable { mutableStateOf(true) }
    var isHistoryMapOpen by rememberSaveable { mutableStateOf(false) }
    var showHistoryTabMap by rememberSaveable { mutableStateOf(false) }
    val isAnyMapOverlayOpen = isHistoryMapOpen || showHistoryTabMap
    var waypointInteractionCounter by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isAnyMapOverlayOpen) {
        viewModel.setHistoryMapOpen(isAnyMapOverlayOpen)
        if (isAnyMapOverlayOpen) {
            isNavBarVisible = false
        } else {
            isNavBarVisible = true
        }
    }

    val isWaypointTabActive by remember {
        derivedStateOf {
            if (pagerState.isScrollInProgress) {
                mainTabs.getOrNull(pagerState.targetPage) == AppTab.COMPASS_RADAR
            } else {
                mainTabs.getOrNull(pagerState.currentPage) == AppTab.COMPASS_RADAR
            }
        }
    }

    fun registerWaypointInteraction() {
        isNavBarVisible = true
        waypointInteractionCounter++
    }

    // Auto-hide navigation bar after 3 seconds of the user not clicking anything while in Waypoint tab
    LaunchedEffect(isWaypointTabActive, waypointInteractionCounter) {
        if (isWaypointTabActive) {
            isNavBarVisible = true
            delay(3000L)
            isNavBarVisible = false
        } else {
            isNavBarVisible = true
        }
    }

    var scrollAccumulator by remember { mutableStateOf(0f) }
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isWaypointTabActive) {
                    registerWaypointInteraction()
                    return Offset.Zero
                }
                val delta = available.y
                // Accumulate scroll delta with hysteresis to avoid flickering and jitter during scrolling
                if (delta < 0f) {
                    // Scrolling downwards (content moves up)
                    if (scrollAccumulator > 0f) scrollAccumulator = 0f
                    scrollAccumulator += delta
                    if (scrollAccumulator < -80f && isNavBarVisible) {
                        isNavBarVisible = false
                        scrollAccumulator = 0f
                    }
                } else if (delta > 0f) {
                    // Scrolling upwards (content moves down)
                    if (scrollAccumulator < 0f) scrollAccumulator = 0f
                    scrollAccumulator += delta
                    if (scrollAccumulator > 60f && !isNavBarVisible) {
                        isNavBarVisible = true
                        scrollAccumulator = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    val pagerFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapPositionalThreshold = 0.30f,
        snapAnimationSpec = spring(
            dampingRatio = 0.88f,
            stiffness = 450f
        )
    )

    var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }

    // Sync pager when selectedTab is changed programmatically with smooth animation
    LaunchedEffect(selectedTab) {
        if (selectedTab != AppTab.HISTORY && showHistoryTabMap) {
            showHistoryTabMap = false
        }
        val targetIndex = mainTabs.indexOf(selectedTab)
        if (targetIndex < 0) {
            programmaticTargetPage = null
            return@LaunchedEffect
        }
        if (pagerState.currentPage != targetIndex || pagerState.settledPage != targetIndex) {
            programmaticTargetPage = targetIndex
            var cancelled = false
            try {
                pagerState.animateScrollToPage(
                    page = targetIndex,
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = 380f
                    )
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                cancelled = true
                throw e
            } catch (_: Throwable) {
                runCatching { pagerState.scrollToPage(targetIndex) }
            } finally {
                if (!cancelled && programmaticTargetPage == targetIndex) {
                    programmaticTargetPage = null
                }
            }
        } else if (programmaticTargetPage == targetIndex) {
            programmaticTargetPage = null
        }
    }

    // Sync ViewModel selectedTab when a user swipe or accessibility scroll settles onto a new main tab
    LaunchedEffect(pagerState) {
        launch {
            pagerState.interactionSource.interactions.collect { interaction ->
                if (interaction is androidx.compose.foundation.interaction.DragInteraction.Start) {
                    programmaticTargetPage = null
                }
            }
        }
        var isFirstEmission = true
        snapshotFlow { pagerState.settledPage }
            .collect { settledIndex ->
                if (isFirstEmission) {
                    isFirstEmission = false
                    return@collect
                }
                isNavBarVisible = true
                val settledTab = mainTabs.getOrNull(settledIndex)
                if (settledTab == AppTab.COMPASS_RADAR) {
                    registerWaypointInteraction()
                }
                val activeTarget = programmaticTargetPage
                if (activeTarget != null) {
                    if (activeTarget == settledIndex) {
                        programmaticTargetPage = null
                    }
                    // Ignore intermediate settledPage emissions during rapid programmatic tab animations
                    return@collect
                }
                val currentTab = latestSelectedTab
                if (settledTab != null && currentTab in mainTabs && currentTab != settledTab) {
                    viewModel.selectTab(settledTab)
                }
            }
    }

    // Request Required Permissions on launch
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.startLocationTracking()
        viewModel.refreshCurrentLocation()
        viewModel.syncSystemPairedDevices()
        if (com.example.service.AutoParkLocationService.isMonitoringEnabled(context)) {
            com.example.service.AutoParkLocationService.startMonitoring(context)
        }
        if (com.example.geofence.GeofenceManager.isWalkAwayEnabled(context)) {
            com.example.geofence.GeofenceManager.restoreOnStartup(context)
        }
    }

    LaunchedEffect(Unit) {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .nestedScroll(nestedScrollConnection)
        ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { mainTabs[it].name },
            beyondViewportPageCount = 0,
            userScrollEnabled = !isAnyMapOverlayOpen,
            flingBehavior = pagerFlingBehavior
        ) { pageIndex ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pageOffset = (
                            (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                        ).absoluteValue
                        if (pageOffset > 0.005f) {
                            alpha = (1f - 0.20f * pageOffset).coerceIn(0.80f, 1f)
                        } else {
                            alpha = 1f
                        }
                    }
            ) {
                when (mainTabs[pageIndex]) {
                    AppTab.DASHBOARD -> {
                        HomeScreen(
                            viewModel = viewModel,
                            activeSpot = activeSpot,
                            recentSpots = allSpots,
                            onNavigateTab = { viewModel.selectTab(it) }
                        )
                    }

                    AppTab.COMPASS_RADAR -> {
                        CompassRadarScreen(
                            viewModel = viewModel,
                            activeSpot = activeSpot,
                            telemetry = telemetry,
                            compassState = compassState,
                            isNavBarVisible = isNavBarVisible,
                            isTabSelected = (selectedTab == AppTab.COMPASS_RADAR),
                            onBack = { viewModel.selectTab(AppTab.DASHBOARD) },
                            onUserInteraction = { registerWaypointInteraction() },
                            onMapOpenChanged = { isOpen ->
                                isHistoryMapOpen = isOpen
                            }
                        )
                    }

                        AppTab.HISTORY -> {
                            HistoryScreen(
                                viewModel = viewModel,
                                spots = allSpots,
                                isNavBarVisible = isNavBarVisible,
                                onMapOpenChanged = { isOpen ->
                                    isHistoryMapOpen = isOpen
                                },
                                onOpenHistoryMap = {
                                    showHistoryTabMap = true
                                }
                            )
                        }

                        AppTab.SETTINGS -> {
                            SettingsScreen(
                                viewModel = viewModel,
                                onNavigateTab = { viewModel.selectTab(it) }
                            )
                        }

                        else -> Unit
                    }
                }
            }

            val currentNavTab by remember {
                derivedStateOf {
                    if (pagerState.isScrollInProgress) {
                        mainTabs.getOrElse(pagerState.targetPage) { selectedTab }
                    } else {
                        mainTabs.getOrElse(pagerState.currentPage) { selectedTab }
                    }
                }
            }

            AnimatedVisibility(
                visible = isNavBarVisible && !isAnyMapOverlayOpen,
                enter = slideInVertically(
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) { fullHeight -> fullHeight + 150 } + fadeIn(
                    animationSpec = spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = slideOutVertically(
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) { fullHeight -> fullHeight + 150 } + fadeOut(
                    animationSpec = tween(180)
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                PixelFloatingBottomNavBar(
                    selectedTab = currentNavTab,
                    onSelectTab = { tab ->
                        registerWaypointInteraction()
                        viewModel.selectTab(tab)
                    },
                    hasActiveSpot = activeSpot != null,
                    modifier = Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press) {
                                    registerWaypointInteraction()
                                }
                            }
                        }
                    }
                )
            }
        }

        if (selectedTab == AppTab.BLUETOOTH_AUTO) {
            BluetoothSettingsScreen(
                viewModel = viewModel,
                devices = allDevices,
                onBack = { viewModel.selectTab(AppTab.DASHBOARD) }
            )
        }

        if (selectedTab == AppTab.DEVELOPER_OPTIONS) {
            DeveloperOptionsScreen(
                viewModel = viewModel,
                onBack = { viewModel.selectTab(AppTab.DASHBOARD) }
            )
        }

        if (showHistoryTabMap) {
            HistoryHeatmapMapScreen(
                viewModel = viewModel,
                spots = allSpots,
                onBack = { showHistoryTabMap = false }
            )
        }

        if (selectedTab == AppTab.ABOUT) {
            AboutScreen(
                viewModel = viewModel,
                onBack = { viewModel.selectTab(AppTab.SETTINGS) }
            )
        }
    }

    val isDevFunSettingsIcons by viewModel.isDevFunSettingsIcons.collectAsStateWithLifecycle()
    if (showVehicleSelection) {
        com.example.ui.components.VehicleSelectionSheet(
            initialVehicleType = currentVehicleType,
            isFirstTimePrompt = isVehicleSelectionFirstTime,
            onConfirm = { chosenType -> viewModel.confirmVehicleType(chosenType) },
            onDismiss = { viewModel.dismissVehicleSelectionSheet() }
        )
    }

    if (showWhatsNew && !showVehicleSelection) {
        val strings = LocalAppStrings.current
        val activeWhatsNewMsg = remember(whatsNewMessage, strings) {
            com.example.util.WhatsNewManager.getActiveMessage(context, strings)
        }
        WhatsNewSheet(
            message = activeWhatsNewMsg,
            isFunIcons = isDevFunSettingsIcons,
            onDismiss = { viewModel.dismissWhatsNewWindow() }
        )
    }


    gpsSignalError?.let { errorInfo ->
        val dialogStrings = LocalAppStrings.current
        GpsSignalErrorDialog(
            errorInfo = errorInfo,
            onDismiss = { viewModel.dismissGpsSignalErrorDialog(cleanupPendingPhotos = true) },
            onTryAgain = {
                viewModel.dismissGpsSignalErrorDialog()
                viewModel.refreshCurrentLocation(forceFresh = true) {
                    viewModel.saveCurrentLocationAsParking(
                        spotName = errorInfo.spotName,
                        floorLevel = errorInfo.floorLevel,
                        note = errorInfo.note,
                        customAddress = errorInfo.customAddress,
                        photoUri = errorInfo.photoUri
                    )
                }
            },
            onSaveAnyway = {
                viewModel.dismissGpsSignalErrorDialog()
                val undergroundFallbackNote = if (
                    errorInfo.type == com.example.ui.viewmodel.GpsSignalErrorType.UNDERGROUND &&
                    !errorInfo.note.contains("Underground", ignoreCase = true) &&
                    !errorInfo.note.contains("Υπόγει", ignoreCase = true)
                ) {
                    val label = dialogStrings.undergroundFloorLevel
                    if (errorInfo.note.isBlank()) label else "${errorInfo.note} • $label"
                } else {
                    errorInfo.note
                }
                viewModel.saveCurrentLocationAsParking(
                    spotName = errorInfo.spotName,
                    floorLevel = errorInfo.floorLevel,
                    note = undergroundFallbackNote,
                    customLat = errorInfo.customLat,
                    customLng = errorInfo.customLng,
                    customAddress = errorInfo.customAddress,
                    forceSaveAnyway = true,
                    photoUri = errorInfo.photoUri
                )
            },
            onSaveEntrance = if (errorInfo.entranceLat != null && errorInfo.entranceLng != null) {
                {
                    viewModel.dismissGpsSignalErrorDialog()
                    val entranceTag = dialogStrings.gpsSignalSaveEntrance
                    val updatedNote = if (errorInfo.note.isBlank()) {
                        entranceTag
                    } else {
                        "${errorInfo.note} • $entranceTag"
                    }
                    viewModel.saveCurrentLocationAsParking(
                        spotName = errorInfo.spotName,
                        floorLevel = errorInfo.floorLevel,
                        note = updatedNote,
                        customLat = errorInfo.entranceLat,
                        customLng = errorInfo.entranceLng,
                        customAddress = errorInfo.customAddress,
                        forceSaveAnyway = true,
                        photoUri = errorInfo.photoUri
                    )
                }
            } else {
                null
            }
        )
    }
}

data class NavItem(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Clean hardware-accelerated drop shadow for the floating navigation components.
 */
private fun Modifier.navBarRealisticShadow(
    isDark: Boolean,
    elevation: Dp = 10.dp
): Modifier = this.shadow(
    elevation = elevation,
    shape = CircleShape,
    spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.40f),
    ambientColor = if (isDark) Color.Black.copy(alpha = 0.50f) else Color.Black.copy(alpha = 0.25f),
    clip = false
)

@Composable
fun PixelFloatingBottomNavBar(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    hasActiveSpot: Boolean,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isMotorcycleOnly = strings.vehicleType.isMotorcycleOnly
    val navItems = listOf(
        NavItem(
            AppTab.DASHBOARD,
            strings.tabHome,
            if (isMotorcycleOnly) Icons.Filled.TwoWheeler else Icons.Filled.DirectionsCar,
            if (isMotorcycleOnly) Icons.Outlined.TwoWheeler else Icons.Outlined.DirectionsCar,
            "nav_dashboard"
        ),
        NavItem(AppTab.COMPASS_RADAR, strings.tabRadar, Icons.Filled.NearMe, Icons.Outlined.NearMe, "nav_waypoint"),
        NavItem(AppTab.HISTORY, strings.tabHistory, Icons.Filled.History, Icons.Outlined.History, "nav_history")
    )

    val isSettingsSelected = selectedTab == AppTab.SETTINGS
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val isOled = isDark && MaterialTheme.colorScheme.background == Color(0xFF000000)

    val animTriggerDashboard = remember { mutableIntStateOf(0) }
    val animTriggerRadar = remember { mutableIntStateOf(0) }
    val animTriggerHistory = remember { mutableIntStateOf(0) }
    val animTriggerSettings = remember { mutableIntStateOf(0) }

    var previousTab by remember { mutableStateOf<AppTab?>(null) }
    LaunchedEffect(selectedTab) {
        if (previousTab != null && previousTab != selectedTab) {
            when (selectedTab) {
                AppTab.DASHBOARD -> animTriggerDashboard.intValue++
                AppTab.COMPASS_RADAR -> animTriggerRadar.intValue++
                AppTab.HISTORY -> animTriggerHistory.intValue++
                AppTab.SETTINGS -> animTriggerSettings.intValue++
                else -> {}
            }
        }
        previousTab = selectedTab
    }

    val navBarContainerBg = if (isOled) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceContainerHigh
    val navSelectedBg = MaterialTheme.colorScheme.primary
    val navSelectedContent = if (!isDark) Color(0xFF000000) else MaterialTheme.colorScheme.onPrimary
    val navUnselectedContent = MaterialTheme.colorScheme.onSurfaceVariant
    val navBorder = if (isDark) {
        if (isOled) BorderStroke(1.dp, Color(0xFF242424)) else null
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 12.dp, top = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.wrapContentWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Main Pill Capsule Container: Opaque background with smooth realistic drop shadow in light & dark mode
            Surface(
                shape = CircleShape,
                color = navBarContainerBg,
                border = navBorder,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .navBarRealisticShadow(isDark = isDark)
                    .wrapContentWidth()
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .wrapContentWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val stableNavRipple = remember(navSelectedBg) {
                        ripple(bounded = true, color = navSelectedBg)
                    }
                    navItems.forEach { item ->
                        val isSelected = selectedTab == item.tab
                        val interactionSource = remember { MutableInteractionSource() }

                        val animatedBgColor by animateColorAsState(
                            targetValue = if (isSelected) navSelectedBg else Color.Transparent,
                            animationSpec = tween(220),
                            label = "navItemBg_${item.label}"
                        )
                        val animatedContentColor by animateColorAsState(
                            targetValue = if (isSelected) navSelectedContent else navUnselectedContent,
                            animationSpec = tween(220),
                            label = "navItemContent_${item.label}"
                        )
                        val animatedScale by animateFloatAsState(
                            targetValue = if (isSelected) 1f else 0.94f,
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
                            label = "navItemScale_${item.label}"
                        )

                        Surface(
                            shape = CircleShape,
                            color = animatedBgColor,
                            modifier = Modifier
                                .height(38.dp)
                                .graphicsLayer {
                                    scaleX = animatedScale
                                    scaleY = animatedScale
                                }
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = stableNavRipple
                                ) {
                                    onSelectTab(item.tab)
                                }
                                .testTag(item.testTag)
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = if (isSelected) 14.dp else 10.dp,
                                    vertical = 6.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                val itemTriggerCount = when (item.tab) {
                                    AppTab.DASHBOARD -> animTriggerDashboard.intValue
                                    AppTab.COMPASS_RADAR -> animTriggerRadar.intValue
                                    AppTab.HISTORY -> animTriggerHistory.intValue
                                    else -> 0
                                }

                                val iconTint = if (item.tab == AppTab.COMPASS_RADAR && hasActiveSpot && !isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    animatedContentColor
                                }

                                AnimatedNavIcon(
                                    tab = item.tab,
                                    icon = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = iconTint,
                                    triggerCount = itemTriggerCount,
                                    size = 20.dp
                                )

                                AnimatedVisibility(
                                    visible = isSelected,
                                    enter = fadeIn(tween(160, delayMillis = 30)) + expandHorizontally(
                                        animationSpec = tween(220)
                                    ),
                                    exit = fadeOut(tween(100)) + shrinkHorizontally(
                                        animationSpec = tween(180)
                                    )
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = item.label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = animatedContentColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Standalone Detached Circular Settings Button: Animated background, icon tint and rotation
            val settingsBg by animateColorAsState(
                targetValue = if (isSettingsSelected) navSelectedBg else navBarContainerBg,
                animationSpec = tween(220),
                label = "settingsBgColor"
            )
            val settingsIconTint by animateColorAsState(
                targetValue = if (isSettingsSelected) navSelectedContent else navUnselectedContent,
                animationSpec = tween(220),
                label = "settingsIconTint"
            )
            val settingsInteractionSource = remember { MutableInteractionSource() }
            val settingsRipple = remember(navSelectedBg) {
                ripple(bounded = true, color = navSelectedBg)
            }
            Surface(
                shape = CircleShape,
                color = settingsBg,
                border = if (isSettingsSelected) null else navBorder,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .navBarRealisticShadow(isDark = isDark)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = settingsInteractionSource,
                        indication = settingsRipple
                    ) {
                        onSelectTab(AppTab.SETTINGS)
                    }
                    .testTag("nav_settings")
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedNavIcon(
                        tab = AppTab.SETTINGS,
                        icon = if (isSettingsSelected) Icons.Filled.Settings else Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = settingsIconTint,
                        triggerCount = animTriggerSettings.intValue,
                        size = 20.dp
                    )
                }
            }
        }
    }
}

