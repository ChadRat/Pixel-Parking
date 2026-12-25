package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.navigation.ComputedRoute
import com.example.navigation.LiveNavigationState
import com.example.navigation.NavGeoMath
import com.example.navigation.NavLatLng
import com.example.navigation.NavManeuverType
import com.example.navigation.NavTravelMode
import com.example.ui.screens.HighZoomVectorEngine
import kotlin.math.cos
import kotlin.math.sin

/**
 * Google Pixel 11-style Pure Black (#000000) OLED Contrast Lockscreen Navigation Overlay.
 *
 * Automatically activates when the user locks their phone during active in-app navigation and wakes
 * / taps the screen, keeping 90%+ of OLED pixels completely OFF while rendering ultra-high-contrast
 * monochrome turn-by-turn guidance and a heading-up minimalist vector road line.
 */
@Composable
fun PixelOledLockscreenNavOverlay(
    route: ComputedRoute,
    liveState: LiveNavigationState,
    isDeviceLocked: Boolean,
    isGreek: Boolean,
    onExitOledPreview: () -> Unit,
    onExitNavigation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeStep = route.steps.getOrNull(liveState.currentStepIndex) ?: route.steps.lastOrNull()
    val nextStep = route.steps.getOrNull(liveState.currentStepIndex + 1)
    val isTurnImminent = !liveState.hasArrived && liveState.distanceToNextTurnMeters <= 95.0

    val accentHighlight = if (isTurnImminent || liveState.hasArrived) Color(0xFF5CFFA8) else Color.White
    val secondaryWhite = Color(0xFFBDBDBD)
    val hairlineGray = Color(0xFF262626)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            // Consume background touches so the underlying map doesn't pan while locked
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("pixel_oled_lockscreen_nav_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. TOP ULTRA-HIGH-CONTRAST OLED MANEUVER HEADER
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (liveState.hasArrived) {
                            Icons.Default.CheckCircle
                        } else {
                            maneuverIconFor(activeStep?.maneuverType ?: NavManeuverType.STRAIGHT)
                        },
                        contentDescription = null,
                        tint = accentHighlight,
                        modifier = Modifier.size(54.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (liveState.hasArrived) {
                            if (isGreek) "Φτάσατε" else "Arrived"
                        } else {
                            NavGeoMath.formatNavDistance(liveState.distanceToNextTurnMeters, isGreek)
                        },
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentHighlight,
                        letterSpacing = (-0.8).sp,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (liveState.hasArrived) {
                            route.destinationTitle
                        } else {
                            activeStep?.streetName?.takeIf { it.isNotBlank() }
                                ?: activeStep?.instruction
                                ?: route.destinationTitle
                        },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Optional concise "Then" cue in pure high-contrast monochrome
            if (!liveState.hasArrived && nextStep != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isGreek) "Έπειτα" else "Then",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = secondaryWhite
                    )
                    Icon(
                        imageVector = maneuverIconFor(nextStep.maneuverType),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    if (nextStep.streetName.isNotBlank()) {
                        Text(
                            text = nextStep.streetName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = hairlineGray, thickness = 1.dp)

            // 2. CENTER PURE-BLACK HEADING-UP MINIMALIST VECTOR ROUTE CANVAS
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                OledMinimalVectorRouteCanvas(
                    route = route,
                    liveState = liveState,
                    nextTurnPoint = activeStep?.maneuverPoint,
                    isTurnImminent = isTurnImminent,
                    modifier = Modifier.fillMaxSize()
                )
            }

            HorizontalDivider(color = hairlineGray, thickness = 1.dp)
            Spacer(modifier = Modifier.height(16.dp))

            // 3. BOTTOM ULTRA-HIGH-CONTRAST OLED TELEMETRY STRIP
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (liveState.hasArrived) {
                            if (isGreek) "Άφιξη" else "Arrived"
                        } else {
                            NavGeoMath.formatNavDuration(liveState.remainingDurationSeconds, isGreek)
                        },
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = if (liveState.hasArrived) {
                            route.destinationTitle
                        } else {
                            val d = NavGeoMath.formatNavDistance(liveState.remainingDistanceMeters, isGreek)
                            val arr = NavGeoMath.formatArrivalClock(liveState.remainingDurationSeconds, isGreek)
                            "$d • $arr"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = secondaryWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (route.travelMode == NavTravelMode.DRIVING && !liveState.hasArrived) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${liveState.speedKmh}",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "km/h",
                                fontSize = 11.sp,
                                color = secondaryWhite
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 4. LOCK STATUS OR UNLOCKED OLED EXIT CONTROLS
            if (isDeviceLocked) {
                Surface(
                    shape = RoundedCornerShape(percent = 50),
                    color = Color.Black,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.testTag("oled_locked_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = secondaryWhite,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isGreek) "Λειτουργία OLED • Ξεκλειδώστε για πλήρη χάρτη" else "OLED Mode • Unlock for full map",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = secondaryWhite
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onExitNavigation,
                        shape = CircleShape,
                        color = Color.Black,
                        border = BorderStroke(1.5.dp, Color(0xFFFF5252)),
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("oled_nav_exit_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = if (isGreek) "Τερματισμός" else "Exit",
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onExitOledPreview,
                        shape = RoundedCornerShape(percent = 50),
                        color = Color.Black,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("oled_nav_full_map_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Map,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isGreek) "Πλήρης Χάρτης" else "Full Map",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pure-black heading-up minimalist vector route renderer for Pixel 11 OLED contrast mode.
 * Draws ONLY the crisp monochrome upcoming route line, subtle surrounding road wireframes (if cached),
 * upcoming turn indicator, and user chevron arrow with zero map tiles or background fills.
 */
@Composable
private fun OledMinimalVectorRouteCanvas(
    route: ComputedRoute,
    liveState: LiveNavigationState,
    nextTurnPoint: NavLatLng?,
    isTurnImminent: Boolean,
    modifier: Modifier = Modifier
) {
    val routePath = remember { Path() }
    val chevronPath = remember { Path() }

    Canvas(modifier = modifier) {
        val anchor = liveState.userSnappedPoint ?: route.origin
        val headingRad = Math.toRadians(liveState.headingDegrees.toDouble())
        val cosH = cos(headingRad)
        val sinH = sin(headingRad)
        val cosLat = cos(Math.toRadians(anchor.lat)).coerceAtLeast(0.1)

        // Position user chevron in the lower-third so the road ahead fills the pure black canvas
        val originScreenX = size.width * 0.5f
        val originScreenY = size.height * 0.74f

        // Dynamic OLED look-ahead scale (shows ~280m ahead in city, stretches up to ~900m on highways)
        val lookAheadMeters = (liveState.distanceToNextTurnMeters * 1.45).coerceIn(220.0, 950.0)
        val pxPerMeter = (size.height * 0.64f) / lookAheadMeters.toFloat()

        fun toHeadingUpScreen(lat: Double, lng: Double): Offset {
            val northM = (lat - anchor.lat) * 111_132.0
            val eastM = (lng - anchor.lng) * 111_320.0 * cosLat
            // Rotate world (east, north) into vehicle-heading-up frame
            val rightM = eastM * cosH - northM * sinH
            val forwardM = eastM * sinH + northM * cosH
            return Offset(
                x = originScreenX + (rightM * pxPerMeter).toFloat(),
                y = originScreenY - (forwardM * pxPerMeter).toFloat()
            )
        }

        // 1. Subtle monochrome wireframe context from cached local OSM roads (ultra-dim so OLED stays dark)
        val faintRoadColor = Color(0xFF282828)
        val faintStroke = 1.5.dp.toPx()
        var drawnContextSegs = 0
        for (cell in HighZoomVectorEngine.cellCache.values) {
            if (anchor.lat < cell.south - 0.008 || anchor.lat > cell.north + 0.008 ||
                anchor.lng < cell.west - 0.008 || anchor.lng > cell.east + 0.008
            ) continue
            for (road in cell.roads) {
                val n = minOf(road.lats.size, road.lngs.size)
                if (n < 2) continue
                for (i in 0 until n - 1) {
                    if (drawnContextSegs > 160) break
                    val p1 = toHeadingUpScreen(road.lats[i], road.lngs[i])
                    val p2 = toHeadingUpScreen(road.lats[i + 1], road.lngs[i + 1])
                    if ((p1.x in -40f..(size.width + 40f) && p1.y in -40f..(size.height + 40f)) ||
                        (p2.x in -40f..(size.width + 40f) && p2.y in -40f..(size.height + 40f))
                    ) {
                        drawLine(faintRoadColor, p1, p2, faintStroke, StrokeCap.Round)
                        drawnContextSegs++
                    }
                }
                if (drawnContextSegs > 160) break
            }
        }

        // 2. Crisp high-contrast upcoming route vector line
        val startIdx = liveState.traveledSegmentIndex.coerceIn(0, (route.polylinePoints.size - 1).coerceAtLeast(0))
        if (route.polylinePoints.size >= 2) {
            routePath.reset()
            val startPt = toHeadingUpScreen(anchor.lat, anchor.lng)
            routePath.moveTo(startPt.x, startPt.y)
            for (i in (startIdx + 1) until route.polylinePoints.size) {
                val pt = toHeadingUpScreen(route.polylinePoints[i].lat, route.polylinePoints[i].lng)
                routePath.lineTo(pt.x, pt.y)
            }
            val lineColor = if (isTurnImminent) Color(0xFF5CFFA8) else Color.White
            drawPath(
                path = routePath,
                color = lineColor,
                style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // 3. Upcoming maneuver turn node highlight ring
        nextTurnPoint?.let { tp ->
            val tPt = toHeadingUpScreen(tp.lat, tp.lng)
            if (tPt.x in 12f..(size.width - 12f) && tPt.y in 12f..(size.height - 12f)) {
                drawCircle(
                    color = Color.Black,
                    radius = 8.dp.toPx(),
                    center = tPt
                )
                drawCircle(
                    color = if (isTurnImminent) Color(0xFF5CFFA8) else Color.White,
                    radius = 7.dp.toPx(),
                    center = tPt,
                    style = Stroke(width = 2.6.dp.toPx())
                )
            }
        }

        // 4. Destination marker ring when visible on OLED viewport
        val destPt = toHeadingUpScreen(route.destination.lat, route.destination.lng)
        if (destPt.x in 0f..size.width && destPt.y in 0f..size.height) {
            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = destPt,
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = Color(0xFF5CFFA8),
                radius = 4.dp.toPx(),
                center = destPt
            )
        }

        // 5. Crisp pure-white heading-up user navigation chevron at lower-center
        val r = 13.dp.toPx()
        chevronPath.reset()
        chevronPath.moveTo(originScreenX, originScreenY - r)
        chevronPath.lineTo(originScreenX + r * 0.80f, originScreenY + r * 0.78f)
        chevronPath.lineTo(originScreenX, originScreenY + r * 0.30f)
        chevronPath.lineTo(originScreenX - r * 0.80f, originScreenY + r * 0.78f)
        chevronPath.close()

        // Pure black halo around chevron for unmistakable OLED separation
        drawPath(
            path = chevronPath,
            color = Color.Black,
            style = Stroke(width = 5.dp.toPx(), join = StrokeJoin.Round)
        )
        drawPath(
            path = chevronPath,
            color = Color.White
        )
    }
}
