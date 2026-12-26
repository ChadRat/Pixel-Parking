package com.example.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.navigation.ComputedRoute
import com.example.navigation.LiveNavigationState
import com.example.navigation.NavGeoMath
import com.example.navigation.NavLatLng
import com.example.navigation.NavManeuverType
import com.example.ui.screens.HighZoomVectorEngine
import com.example.ui.screens.VectorRoadClass
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pixel Ultra Power Saving Pure-Black (#000000) OLED Navigation Mode with Material 3 Expressive controls.
 *
 * Keeps 90%+ of OLED pixels pitch black while rendering:
 * - Floating dark charcoal Primary Cue card with docked bottom-left "Then" tab
 * - Full-screen monochrome dark-gray vector road network + crisp pure-white active route polyline
 * - Floating in-map upcoming turn callout bubble anchored next to the turn vertex
 * - 3D-style dark oval navigation puck with pure-white forward chevron + current street pill
 * - Minimalist pure-black centered ETA footer flanked by Material 3 Expressive morphing buttons
 */
@Composable
fun PixelOledLockscreenNavOverlay(
    route: ComputedRoute,
    liveState: LiveNavigationState,
    isDeviceLocked: Boolean,
    isGreek: Boolean,
    onExitOledPreview: () -> Unit,
    onExitNavigation: () -> Unit,
    modifier: Modifier = Modifier,
    isImperial: Boolean = false,
    isVoiceMuted: Boolean = true,
    onToggleVoiceMute: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val activeStep = route.steps.getOrNull(liveState.currentStepIndex) ?: route.steps.lastOrNull()
    val nextStep = route.steps.getOrNull(liveState.currentStepIndex + 1)
    val prevStep = route.steps.getOrNull((liveState.currentStepIndex - 1).coerceAtLeast(0))

    // Subtle periodic pixel shift every 60s to prevent OLED burn-in on long drives
    var burnInPhase by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            burnInPhase = (burnInPhase + 1) % 4
        }
    }
    val (shiftX, shiftY) = when (burnInPhase) {
        1 -> 2.dp to 2.dp
        2 -> (-2).dp to 2.dp
        3 -> (-2).dp to (-2).dp
        else -> 0.dp to 0.dp
    }

    val cardBg = Color(0xFF141414)
    val cardBorder = Color(0xFF262626)
    val pillBg = Color(0xFF242424)
    val mutedWhite = Color(0xFFC8C8C8)
    val oledRimBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.30f),
            0.5f to Color.White.copy(alpha = 0.08f),
            1.0f to Color.White.copy(alpha = 0.16f)
        )
    }
    val oledExitRimBrush = remember {
        Brush.verticalGradient(
            0.0f to Color(0xFFFF8A80).copy(alpha = 0.55f),
            1.0f to Color(0xFFFF5252).copy(alpha = 0.22f)
        )
    }

    val currentRoadLabel = remember(prevStep, activeStep, liveState.currentStepIndex) {
        when {
            liveState.currentStepIndex > 0 && !prevStep?.streetName.isNullOrBlank() -> prevStep!!.streetName
            !activeStep?.streetName.isNullOrBlank() -> activeStep!!.streetName
            else -> null
        }
    }
    val upcomingTurnLabel = remember(activeStep, nextStep) {
        activeStep?.streetName?.takeIf { it.isNotBlank() }
            ?: nextStep?.streetName?.takeIf { it.isNotBlank() }
    }
    val upcomingTurnManeuver = activeStep?.maneuverType ?: NavManeuverType.STRAIGHT
    val upcomingTurnPoint = activeStep?.maneuverPoint

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("pixel_oled_lockscreen_nav_overlay")
    ) {
        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val shiftXPx = with(density) { shiftX.toPx() }
        val shiftYPx = with(density) { shiftY.toPx() }

        // Shared heading-up projection parameters so canvas route & floating turn callout align pixel-perfectly
        val anchor = liveState.userSnappedPoint ?: route.origin
        val safeHeading = if (liveState.headingDegrees.isFinite()) liveState.headingDegrees.toDouble() else 0.0
        val headingRad = Math.toRadians(safeHeading)
        val cosH = cos(headingRad)
        val sinH = sin(headingRad)
        val cosLat = cos(Math.toRadians(anchor.lat)).coerceAtLeast(0.1)
        val originScreenX = canvasW * 0.5f + shiftXPx
        // Reserve extra vertical room when locked so the taller "Tap to unlock" footer never overlaps the road pill or puck
        val originScreenY = (canvasH * (if (isDeviceLocked) 0.63f else 0.72f)) + shiftYPx
        val safeTurnDist = if (liveState.distanceToNextTurnMeters.isFinite()) liveState.distanceToNextTurnMeters else 200.0
        val lookAheadMeters = (safeTurnDist * 1.45).coerceIn(200.0, 900.0)
        val pxPerMeter = (canvasH * 0.54f) / lookAheadMeters.toFloat()

        fun projectHeadingUp(lat: Double, lng: Double): Offset {
            val northM = (lat - anchor.lat) * 111_132.0
            val eastM = (lng - anchor.lng) * 111_320.0 * cosLat
            val rightM = eastM * cosH - northM * sinH
            val forwardM = eastM * sinH + northM * cosH
            return Offset(
                x = originScreenX + (rightM * pxPerMeter).toFloat(),
                y = originScreenY - (forwardM * pxPerMeter).toFloat()
            )
        }

        // 1. FULL-SCREEN PURE-BLACK MONOCHROME VECTOR MAP CANVAS
        OledMinimalVectorRouteCanvas(
            route = route,
            liveState = liveState,
            anchor = anchor,
            cosH = cosH,
            sinH = sinH,
            cosLat = cosLat,
            originScreenX = originScreenX,
            originScreenY = originScreenY,
            pxPerMeter = pxPerMeter,
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        )

        // 2. IN-MAP FLOATING TURN CALLOUT BUBBLE ("↱ Marion St") ANCHORED TO NEXT TURN VERTEX
        if (!liveState.hasArrived && !liveState.isRerouting && upcomingTurnPoint != null && upcomingTurnLabel != null) {
            val turnPx = projectHeadingUp(upcomingTurnPoint.lat, upcomingTurnPoint.lng)
            val topSafePx = with(density) { 172.dp.toPx() }
            val botSafePx = originScreenY - with(density) { 64.dp.toPx() }
            val bubbleEstW = with(density) { 170.dp.toPx() }
            val bubbleEstH = with(density) { 42.dp.toPx() }
            val minMarginPx = with(density) { 12.dp.toPx() }
            val gapPx = with(density) { 10.dp.toPx() }
            val clampedCallout = computeOledCalloutClampedPosition(
                turnX = turnPx.x,
                turnY = turnPx.y,
                canvasW = canvasW,
                topSafePx = topSafePx,
                botSafePx = botSafePx,
                bubbleW = bubbleEstW,
                bubbleH = bubbleEstH,
                minMarginPx = minMarginPx,
                gapPx = gapPx
            )
            if (clampedCallout != null) {
                val (bubbleX, bubbleY) = clampedCallout
                val placeLeft = turnPx.x >= canvasW * 0.44f

                Surface(
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (placeLeft) 14.dp else 4.dp,
                        bottomEnd = if (placeLeft) 4.dp else 14.dp
                    ),
                    color = pillBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .offset { IntOffset(bubbleX.roundToInt(), bubbleY.roundToInt()) }
                        .widthIn(max = 196.dp)
                        .testTag("oled_turn_callout_bubble")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = maneuverIconFor(upcomingTurnManeuver),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = upcomingTurnLabel,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. CURRENT ROAD NAME PILL DIRECTLY BELOW THE OVAL NAVIGATION PUCK ("US-101 S")
        if (!liveState.hasArrived && !currentRoadLabel.isNullOrBlank()) {
            val pillTopPx = (originScreenY + with(density) { 30.dp.toPx() }).roundToInt()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(shiftXPx.roundToInt(), pillTopPx) },
                contentAlignment = Alignment.TopCenter
            ) {
                Surface(
                    shape = CircleShape,
                    color = pillBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.widthIn(max = 220.dp)
                ) {
                    Text(
                        text = currentRoadLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE0E0E0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // 4. TOP PIXEL OLED PRIMARY CUE CARD + FLUSH DOCKED "Then" TAB
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .statusBarsPadding()
                .offset(x = shiftX, y = shiftY)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.Start
        ) {
            val thenStep = if (!liveState.hasArrived && !liveState.isRerouting) nextStep else null
            Surface(
                shape = RoundedCornerShape(
                    topStart = 22.dp,
                    topEnd = 22.dp,
                    bottomStart = if (thenStep != null) 4.dp else 22.dp,
                    bottomEnd = 22.dp
                ),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Icon(
                        imageVector = when {
                            liveState.isRerouting -> Icons.Default.Refresh
                            liveState.hasArrived -> Icons.Default.CheckCircle
                            else -> maneuverIconFor(activeStep?.maneuverType ?: NavManeuverType.STRAIGHT)
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                liveState.isRerouting -> if (isGreek) "Επαναϋπολ..." else "Rerouting..."
                                liveState.hasArrived -> if (isGreek) "Φτάσατε" else "Arrived"
                                else -> NavGeoMath.formatNavDistance(
                                    liveState.distanceToNextTurnMeters,
                                    isGreek,
                                    isImperial
                                )
                            },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE6E6E6),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when {
                                liveState.isRerouting -> if (isGreek) "Εύρεση νέας διαδρομής..." else "Finding route..."
                                liveState.hasArrived -> route.destinationTitle
                                else -> activeStep?.streetName?.takeIf { it.isNotBlank() }
                                    ?: activeStep?.instruction
                                    ?: route.destinationTitle
                            },
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (thenStep != null) {
                Surface(
                    shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isGreek) "Έπειτα" else "Then",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE0E0E0)
                        )
                        Icon(
                            imageVector = maneuverIconFor(thenStep.maneuverType),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Optional Material 3 Expressive Voice Mute button on right edge when unlocked
        if (!isDeviceLocked && onToggleVoiceMute != null) {
            ExpressiveMorphIconButton(
                icon = if (isVoiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (isGreek) "Ήχος οδηγιών" else "Toggle voice guidance",
                onClick = onToggleVoiceMute,
                containerColor = if (isVoiceMuted) Color(0xFF282828) else Color(0xFF161616),
                contentColor = if (isVoiceMuted) Color(0xFFBDBDBD) else Color.White,
                borderBrush = oledRimBrush,
                isSelected = isVoiceMuted,
                restCornerDp = 24.dp,
                pressedCornerDp = 12.dp,
                shadowElevation = 0.dp,
                liveGlassEnabled = false,
                testTag = "oled_nav_mute_btn",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .offset(x = shiftX, y = shiftY)
                    .padding(end = 16.dp, bottom = 120.dp)
            )
        }

        // 5. BOTTOM PURE-BLACK CENTERED ETA FOOTER WITH MATERIAL 3 EXPRESSIVE BUTTONS
        // Outer pure-black container stays anchored to screen edges (no 2dp vector bleed); only inner content shifts
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Seamless fade from monochrome map into pure black OLED footer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            1.0f to Color.Black
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
                    .offset(x = shiftX, y = shiftY),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val etaText = if (liveState.hasArrived) {
                    if (isGreek) "Άφιξη" else "Arrived"
                } else {
                    NavGeoMath.formatNavDuration(liveState.remainingDurationSeconds, isGreek)
                }
                val subMetaText = if (liveState.hasArrived) {
                    route.destinationTitle
                } else {
                    val d = NavGeoMath.formatNavDistance(liveState.remainingDistanceMeters, isGreek, isImperial)
                    val arr = NavGeoMath.formatArrivalClock(liveState.remainingDurationSeconds, isGreek)
                    "$d  ·  $arr"
                }

                if (isDeviceLocked) {
                    Text(
                        text = etaText,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subMetaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = mutedWhite,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    ExpressiveTonalPillButton(
                        icon = Icons.Default.Lock,
                        label = if (isGreek) "Πατήστε για ξεκλείδωμα" else "Tap to unlock full map",
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                val act = context as? Activity
                                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                                if (act != null && km != null) {
                                    try {
                                        km.requestDismissKeyguard(act, null)
                                    } catch (_: Throwable) {}
                                }
                            }
                        },
                        containerColor = Color(0xFF181818),
                        contentColor = Color(0xFFE0E0E0),
                        borderBrush = oledRimBrush,
                        height = 48.dp,
                        shadowElevation = 0.dp,
                        liveGlassEnabled = false,
                        testTag = "oled_locked_status_pill"
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Material 3 Expressive Exit Navigation morphing button
                        ExpressiveMorphIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = if (isGreek) "Τερματισμός" else "Exit navigation",
                            onClick = onExitNavigation,
                            containerColor = Color(0xFF221414),
                            contentColor = Color(0xFFFF6E6E),
                            borderBrush = oledExitRimBrush,
                            size = 52.dp,
                            iconSize = 22.dp,
                            restCornerDp = 26.dp,
                            pressedCornerDp = 14.dp,
                            shadowElevation = 0.dp,
                            liveGlassEnabled = false,
                            testTag = "oled_nav_exit_btn"
                        )

                        // Centered pure-OLED ETA readout matching the exact reference screenshot
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = etaText,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = subMetaText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = mutedWhite,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Material 3 Expressive Full Map return morphing squircle button
                        ExpressiveMorphIconButton(
                            icon = Icons.Default.Map,
                            contentDescription = if (isGreek) "Πλήρης Χάρτης" else "Full Map",
                            onClick = onExitOledPreview,
                            containerColor = Color(0xFF1C1C1C),
                            contentColor = Color.White,
                            borderBrush = oledRimBrush,
                            isSelected = true,
                            size = 52.dp,
                            iconSize = 22.dp,
                            restCornerDp = 26.dp,
                            selectedCornerDp = 18.dp,
                            pressedCornerDp = 12.dp,
                            shadowElevation = 0.dp,
                            liveGlassEnabled = false,
                            testTag = "oled_nav_full_map_btn"
                        )
                    }
                }
            }
        }
    }
}

internal fun computeOledCalloutClampedPosition(
    turnX: Float,
    turnY: Float,
    canvasW: Float,
    topSafePx: Float,
    botSafePx: Float,
    bubbleW: Float,
    bubbleH: Float,
    minMarginPx: Float,
    gapPx: Float
): Pair<Float, Float>? {
    if (!turnX.isFinite() || !turnY.isFinite() || !canvasW.isFinite() ||
        !topSafePx.isFinite() || !botSafePx.isFinite() || !bubbleW.isFinite() ||
        !bubbleH.isFinite() || !minMarginPx.isFinite() || !gapPx.isFinite()
    ) return null
    val maxY = botSafePx - bubbleH
    if (maxY < topSafePx) return null
    if (turnX < -40f || turnX > canvasW + 40f || turnY < topSafePx - 30f || turnY > botSafePx + 20f) {
        return null
    }
    val placeLeft = turnX >= canvasW * 0.44f
    val rawX = if (placeLeft) turnX - bubbleW - gapPx else turnX + gapPx
    val maxX = (canvasW - bubbleW - minMarginPx).coerceAtLeast(minMarginPx)
    val bubbleX = rawX.coerceIn(minMarginPx, maxX)
    val bubbleY = (turnY - bubbleH - gapPx * 0.5f).coerceIn(topSafePx, maxY)
    return bubbleX to bubbleY
}

/**
 * Pure-black heading-up minimalist vector map renderer for Pixel Ultra Power Saving OLED mode:
 * - Pitch-black #000000 background
 * - Hierarchical monochrome dark-gray vector roads from cached OSM tiles
 * - Subtle gray traveled route stem behind user + crisp thick pure-white active route polyline
 * - 3D-style dark oval puck containing a pure-white upward directional chevron
 */
@Composable
private fun OledMinimalVectorRouteCanvas(
    route: ComputedRoute,
    liveState: LiveNavigationState,
    anchor: NavLatLng,
    cosH: Double,
    sinH: Double,
    cosLat: Double,
    originScreenX: Float,
    originScreenY: Float,
    pxPerMeter: Float,
    modifier: Modifier = Modifier
) {
    val routePath = remember { Path() }
    val traveledPath = remember { Path() }
    val chevronPath = remember { Path() }

    Canvas(modifier = modifier) {
        clipRect {
            fun toHeadingUpScreen(lat: Double, lng: Double): Offset {
                val northM = (lat - anchor.lat) * 111_132.0
                val eastM = (lng - anchor.lng) * 111_320.0 * cosLat
                val rightM = eastM * cosH - northM * sinH
                val forwardM = eastM * sinH + northM * cosH
                return Offset(
                    x = originScreenX + (rightM * pxPerMeter).toFloat(),
                    y = originScreenY - (forwardM * pxPerMeter).toFloat()
                )
            }

            // 1. Monochrome dark-gray vector street grid (hierarchical width & contrast like Pixel OLED)
            val margin = 48f
            var drawnContextSegs = 0
            for (cell in HighZoomVectorEngine.cellCache.values) {
                if (anchor.lat < cell.south - 0.010 || anchor.lat > cell.north + 0.010 ||
                    anchor.lng < cell.west - 0.010 || anchor.lng > cell.east + 0.010
                ) continue
                for (road in cell.roads) {
                    val n = minOf(road.lats.size, road.lngs.size)
                    if (n < 2) continue
                    val (roadColor, roadWidthDp) = when (road.roadClass) {
                        VectorRoadClass.MOTORWAY_PRIMARY -> Color(0xFF333333) to 5.2f
                        VectorRoadClass.SECONDARY -> Color(0xFF2A2A2A) to 3.8f
                        VectorRoadClass.TERTIARY -> Color(0xFF232323) to 2.8f
                        VectorRoadClass.RESIDENTIAL -> Color(0xFF1D1D1D) to 2.0f
                        else -> Color(0xFF171717) to 1.4f
                    }
                    val strokePx = roadWidthDp.dp.toPx()
                    for (i in 0 until n - 1) {
                        if (drawnContextSegs > 340) break
                        val p1 = toHeadingUpScreen(road.lats[i], road.lngs[i])
                        val p2 = toHeadingUpScreen(road.lats[i + 1], road.lngs[i + 1])
                        if (!p1.x.isFinite() || !p1.y.isFinite() || !p2.x.isFinite() || !p2.y.isFinite()) continue
                        if ((p1.x in -margin..(size.width + margin) && p1.y in -margin..(size.height + margin)) ||
                            (p2.x in -margin..(size.width + margin) && p2.y in -margin..(size.height + margin))
                        ) {
                            drawLine(roadColor, p1, p2, strokePx, StrokeCap.Round)
                            drawnContextSegs++
                        }
                    }
                    if (drawnContextSegs > 340) break
                }
            }

            val pts = route.polylinePoints
            val startIdx = liveState.traveledSegmentIndex.coerceIn(0, (pts.size - 1).coerceAtLeast(0))
            val routeAnchor = liveState.polylineSnapPoint ?: anchor

            // 2. Subtle dark-gray traveled road stem behind user chevron
            if (pts.size >= 2) {
                traveledPath.reset()
                val backStart = (startIdx - 24).coerceAtLeast(0)
                var startedBack = false
                for (i in backStart..startIdx) {
                    val pt = toHeadingUpScreen(pts[i].lat, pts[i].lng)
                    if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                    if (!startedBack) {
                        traveledPath.moveTo(pt.x, pt.y)
                        startedBack = true
                    } else {
                        traveledPath.lineTo(pt.x, pt.y)
                    }
                }
                val snapPt = toHeadingUpScreen(routeAnchor.lat, routeAnchor.lng)
                if (startedBack && snapPt.x.isFinite() && snapPt.y.isFinite()) {
                    traveledPath.lineTo(snapPt.x, snapPt.y)
                    drawPath(
                        path = traveledPath,
                        color = Color(0xFF5A5A5A),
                        style = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 3. Crisp thick pure-white upcoming route polyline
            if (pts.size >= 2) {
                routePath.reset()
                var hasStartedRoute = false
                val startPt = toHeadingUpScreen(routeAnchor.lat, routeAnchor.lng)
                if (startPt.x.isFinite() && startPt.y.isFinite()) {
                    routePath.moveTo(startPt.x, startPt.y)
                    hasStartedRoute = true
                }
                val maxAheadPx = size.height * 1.9f
                for (i in (startIdx + 1) until pts.size) {
                    val pt = toHeadingUpScreen(pts[i].lat, pts[i].lng)
                    if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                    if (!hasStartedRoute) {
                        routePath.moveTo(pt.x, pt.y)
                        hasStartedRoute = true
                    } else {
                        routePath.lineTo(pt.x, pt.y)
                    }
                    if (pt.y < -maxAheadPx) break
                }
                if (hasStartedRoute) {
                    drawPath(
                        path = routePath,
                        color = Color.White,
                        style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 4. Destination monochrome ring when visible in viewport
            val destPt = toHeadingUpScreen(route.destination.lat, route.destination.lng)
            if (destPt.x in 0f..size.width && destPt.y in 0f..size.height) {
                drawCircle(
                    color = Color.Black,
                    radius = 10.dp.toPx(),
                    center = destPt
                )
                drawCircle(
                    color = Color.White,
                    radius = 8.5.dp.toPx(),
                    center = destPt,
                    style = Stroke(width = 2.6.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.5.dp.toPx(),
                    center = destPt
                )
            }

            // 5. 3D-style dark charcoal oval navigation puck + crisp pure-white forward chevron
            val ovalW = 68.dp.toPx()
            val ovalH = 48.dp.toPx()
            val ovalTopLeft = Offset(originScreenX - ovalW * 0.5f, originScreenY - ovalH * 0.5f)
            drawOval(
                color = Color(0xFF1D1D1D),
                topLeft = ovalTopLeft,
                size = Size(ovalW, ovalH)
            )
            drawOval(
                color = Color(0xFF323232),
                topLeft = ovalTopLeft,
                size = Size(ovalW, ovalH),
                style = Stroke(width = 1.2.dp.toPx())
            )

            val r = 13.5.dp.toPx()
            chevronPath.reset()
            chevronPath.moveTo(originScreenX, originScreenY - r)
            chevronPath.lineTo(originScreenX + r * 0.82f, originScreenY + r * 0.78f)
            chevronPath.lineTo(originScreenX, originScreenY + r * 0.34f)
            chevronPath.lineTo(originScreenX - r * 0.82f, originScreenY + r * 0.78f)
            chevronPath.close()

            drawPath(
                path = chevronPath,
                color = Color.White
            )
        }
    }
}
