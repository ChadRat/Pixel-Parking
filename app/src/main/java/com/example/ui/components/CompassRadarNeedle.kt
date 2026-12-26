package com.example.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import android.os.SystemClock
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.util.HapticHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs

/**
 * Pixel Precision Waypoint Radar Visual
 * Recreates the Google Find My Device scalloped flower proximity badge.
 * - Outer boundary: 12-lobed scalloped stroke contour
 * - Inner shape: 12-lobed scalloped fill that expands as the user approaches the vehicle
 * - Directional arrow: Fixed-size rounded navigation arrow centered inside, pointing towards the target
 */
@Composable
fun CompassRadarNeedle(
    relativeArrowAngle: Float,
    compassAzimuth: Float,
    distanceMeters: Float,
    isAlignedWithTarget: Boolean,
    hasActiveTarget: Boolean = true,
    distanceCoveredProgress: Float? = null,
    isBtProximityMode: Boolean = false,
    polarSectorStrengths: List<Float>? = null,
    hasSignalLock: Boolean = true,
    accentColorOverride: Color? = null,
    hapticsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val safeRelativeAngle = if (relativeArrowAngle.isFinite()) relativeArrowAngle else 0f
    val safeAzimuth = if (compassAzimuth.isFinite()) compassAzimuth else 0f
    val safeDistance = if (distanceMeters.isFinite()) distanceMeters else 0f

    val canVibrate = hapticsEnabled && isLifecycleResumed && hasActiveTarget && (!isBtProximityMode || hasSignalLock)

    // Navigation tactile haptic feedback:
    // 1. Strong tactile click for every degree that the internal compass meets
    // 2. Bouncy strong click when the arrow points straight ahead, repeating with a bigger gap while staying straight
    val normalizedRelative = ((safeRelativeAngle % 360f + 540f) % 360f) - 180f
    val isStraightAhead = abs(normalizedRelative) <= 3.0f

    // Bouncy strong click loop when staying straight ahead (repeats with a bigger gap)
    LaunchedEffect(canVibrate, isStraightAhead) {
        if (!canVibrate || !isStraightAhead) return@LaunchedEffect
        while (isActive) {
            HapticHelper.performWaypointStraightAheadHaptic(context)
            delay(1350L) // Bigger gap in between when user stays on the straight
        }
    }

    // Strong tactile click for every 2 degrees that the internal compass meets when turning
    var lastHapticAngle by remember { mutableStateOf<Float?>(null) }
    var lastHapticTime by remember { mutableStateOf(0L) }

    LaunchedEffect(canVibrate, safeAzimuth, isStraightAhead) {
        if (!canVibrate || isStraightAhead) {
            lastHapticAngle = null
            return@LaunchedEffect
        }

        val now = SystemClock.uptimeMillis()
        val prevAngle = lastHapticAngle
        if (prevAngle == null) {
            lastHapticAngle = safeAzimuth
        } else {
            val diff = (safeAzimuth - prevAngle) % 360f
            val shortestDiff = (diff + 540f) % 360f - 180f
            if (abs(shortestDiff) >= 2.0f) {
                if (now - lastHapticTime >= 20L) {
                    HapticHelper.performWaypointDegreeClick(context)
                    lastHapticTime = now
                    lastHapticAngle = safeAzimuth
                }
            }
        }
    }

    // Prevent the 360-degree backflip when crossing the 0-degree boundary (and recover from any NaN)
    var continuousAngle by remember { mutableFloatStateOf(safeRelativeAngle) }

    LaunchedEffect(relativeArrowAngle) {
        if (!relativeArrowAngle.isFinite()) return@LaunchedEffect
        if (!continuousAngle.isFinite()) {
            continuousAngle = relativeArrowAngle
            return@LaunchedEffect
        }
        val diff = (relativeArrowAngle - continuousAngle) % 360f
        val shortestDiff = (diff + 540f) % 360f - 180f
        if (shortestDiff.isFinite()) {
            continuousAngle += shortestDiff
        }
    }

    // Smooth rotation animation for the directional arrow
    val animatedAngle by animateFloatAsState(
        targetValue = if (continuousAngle.isFinite()) continuousAngle else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "radarArrowAngle"
    )

    // Calculate proximity scale: fills outer boundary as user gets closer to the parked car
    // according to the percentage of distance that the user has covered.
    // 0% covered: 0.28f (base inner size) -> 100% covered: 1.0f (completely fills outer boundary)
    var maxObservedDistance by remember(hasActiveTarget) { mutableFloatStateOf(safeDistance) }
    if (safeDistance > maxObservedDistance) {
        maxObservedDistance = safeDistance
    }
    val fallbackProgress = if (maxObservedDistance <= 2.5f || safeDistance <= 2.5f) {
        1.0f
    } else {
        val effectiveMax = maxOf(maxObservedDistance, 15f)
        ((effectiveMax - safeDistance.coerceAtLeast(2.5f)) / (effectiveMax - 2.5f)).coerceIn(0f, 1f)
    }
    val progress = distanceCoveredProgress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: fallbackProgress

    val targetScale = if (!hasActiveTarget) {
        0.28f
    } else {
        0.28f + 0.72f * progress
    }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "scallopFillScale"
    )

    // Proximity fill ratio: 0f (far) to 1f (completely filled)
    val fillRatio = ((animatedScale - 0.28f) / (1.0f - 0.28f)).coerceIn(0f, 1f)

    // Slower, ultra-gentle rotation speeds (degrees per second):
    // Standard slow spin: 2.0 deg/sec (~180 seconds per revolution)
    // Even slower spin when filled up: 0.8 deg/sec (~450 seconds per revolution)
    val baseSpeed = 2.0f
    val filledSpeed = 0.8f

    // Outer target speed: spins clockwise (+), slows down even more when filled up
    val outerTargetSpeed = if (fillRatio >= 0.85f) {
        val slowDown = ((fillRatio - 0.85f) / 0.15f).coerceIn(0f, 1f)
        val smoothSlowDown = slowDown * slowDown * (3f - 2f * slowDown)
        baseSpeed - (baseSpeed - filledSpeed) * smoothSlowDown
    } else {
        baseSpeed
    }

    // Inner target speed:
    // - Counter-clockwise (-baseSpeed) when separated
    // - As shapes get closer and start to fill up (fillRatio: 0.35f -> 0.75f), smoothly transitions
    //   so that it rotates the same way and speed as the outer shape (+baseSpeed)
    // - Once filled up (fillRatio >= 0.85f), slows down rotation even more to filledSpeed (+0.8f)
    val innerTargetSpeed = when {
        fillRatio < 0.35f -> -baseSpeed
        fillRatio < 0.75f -> {
            val t = ((fillRatio - 0.35f) / 0.40f).coerceIn(0f, 1f)
            val smoothT = t * t * (3f - 2f * t)
            -baseSpeed + (2f * baseSpeed) * smoothT
        }
        fillRatio < 0.85f -> baseSpeed
        else -> {
            val slowDown = ((fillRatio - 0.85f) / 0.15f).coerceIn(0f, 1f)
            val smoothSlowDown = slowDown * slowDown * (3f - 2f * slowDown)
            baseSpeed - (baseSpeed - filledSpeed) * smoothSlowDown
        }
    }

    val smoothEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)

    val animatedOuterSpeed by animateFloatAsState(
        targetValue = outerTargetSpeed,
        animationSpec = if (fillRatio >= 0.75f) tween(durationMillis = 600, easing = smoothEasing) else tween(durationMillis = 2800, easing = smoothEasing),
        label = "outerBadgeRotationSpeed"
    )

    val animatedInnerSpeed by animateFloatAsState(
        targetValue = innerTargetSpeed,
        animationSpec = if (fillRatio >= 0.75f) tween(durationMillis = 600, easing = smoothEasing) else tween(durationMillis = 3200, easing = smoothEasing),
        label = "innerBadgeRotationSpeed"
    )

    // Continuous smooth angular phase integration
    var outerRotationAngle by remember { mutableStateOf(0f) }
    var innerRotationAngle by remember { mutableStateOf(0f) }

    val currentOuterSpeed by rememberUpdatedState(animatedOuterSpeed)
    val currentInnerSpeed by rememberUpdatedState(animatedInnerSpeed)
    val currentFillRatio by rememberUpdatedState(fillRatio)

    LaunchedEffect(isLifecycleResumed) {
        if (!isLifecycleResumed) return@LaunchedEffect
        var lastTimeNanos = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { nowNanos ->
                val dt = (nowNanos - lastTimeNanos) / 1_000_000_000f
                lastTimeNanos = nowNanos
                val safeDt = dt.coerceIn(0f, 0.1f)

                val newOuter = (outerRotationAngle + currentOuterSpeed * safeDt) % 360f

                // Lobe alignment synchronization (12 lobes = 30° period)
                // When starting to fill up (fillRatio >= 0.40f), gently guide inner angle into matching lobe phase
                val syncFactor = ((currentFillRatio - 0.40f) / 0.40f).coerceIn(0f, 1f)
                val smoothSync = syncFactor * syncFactor * (3f - 2f * syncFactor)
                val phaseError = if (smoothSync > 0f) {
                    val rawDiff = (newOuter - innerRotationAngle) % 30f
                    (rawDiff + 45f) % 30f - 15f
                } else {
                    0f
                }

                // Dynamic, responsive phase correction:
                // Gentle pull during early expansion, accelerating to immediate lock-in when close/arrived
                val phaseRate = if (currentFillRatio >= 0.75f) {
                    8.0f + 16.0f * ((currentFillRatio - 0.75f) / 0.25f).coerceIn(0f, 1f)
                } else {
                    1.5f + 4.5f * smoothSync
                }
                val phaseNudge = phaseError * phaseRate * smoothSync

                val newInner = (innerRotationAngle + (currentInnerSpeed + phaseNudge) * safeDt) % 360f

                outerRotationAngle = if (newOuter < 0f) newOuter + 360f else newOuter
                innerRotationAngle = if (newInner < 0f) newInner + 360f else newInner
            }
        }
    }

    val baseAccent = accentColorOverride ?: MaterialTheme.colorScheme.primary
    val animatedAccent by androidx.compose.animation.animateColorAsState(
        targetValue = baseAccent,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "radarAccentColor"
    )
    val outerStrokeColor = animatedAccent.copy(alpha = 0.35f)
    val innerFillColor = animatedAccent
    val arrowColor = MaterialTheme.colorScheme.onPrimary

    // Gentle expanding sonar wave while acquiring Bluetooth signal lock
    var sonarPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isLifecycleResumed, isBtProximityMode, hasSignalLock) {
        if (!isLifecycleResumed || !isBtProximityMode || hasSignalLock) {
            sonarPhase = 0f
            return@LaunchedEffect
        }
        var lastNanos = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now ->
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNanos = now
                sonarPhase = (sonarPhase + dt * 0.62f) % 1f
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .testTag("compass_radar_needle"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.minDimension <= 1f) return@Canvas
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxRadius = size.minDimension / 2f * (if (isBtProximityMode) 0.84f else 0.88f)
            val canvasScale = (size.minDimension / 280.dp.toPx()).coerceIn(0.55f, 1.35f)
            val strokeWidthPx = 3.5.dp.toPx() * canvasScale

            // 0. Bluetooth 12-Sector 360° Body-Shadowing Polar Signal Heat Ring
            if (isBtProximityMode && polarSectorStrengths != null && polarSectorStrengths.size == 12) {
                val ringRadius = size.minDimension / 2f * 0.94f
                val ringStroke = 5.5.dp.toPx() * canvasScale
                val arcRect = androidx.compose.ui.geometry.Size(ringRadius * 2f, ringRadius * 2f)
                val arcTopLeft = Offset(cx - ringRadius, cy - ringRadius)
                for (i in 0 until 12) {
                    val strength = polarSectorStrengths[i].coerceIn(0f, 1f)
                    val sectorWorldDeg = i * 30f
                    // Canvas 0° is 3 o'clock, North (0° azimuth) is 12 o'clock (-90°)
                    val startAngle = (sectorWorldDeg - safeAzimuth) - 90f - 12f
                    val alpha = if (strength > 0.02f) {
                        (0.14f + 0.78f * strength * strength).coerceIn(0f, 0.92f)
                    } else {
                        0.08f
                    }
                    drawArc(
                        color = animatedAccent.copy(alpha = alpha),
                        startAngle = startAngle,
                        sweepAngle = 24f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcRect,
                        style = Stroke(
                            width = if (strength > 0.7f) ringStroke * 1.25f else ringStroke,
                            cap = StrokeCap.Round
                        )
                    )
                }
            }

            // 0.5. Sonar ping rings while searching for initial Bluetooth packet lock
            if (isBtProximityMode && !hasSignalLock) {
                val ping1 = sonarPhase
                val ping2 = (sonarPhase + 0.5f) % 1f
                for (p in listOf(ping1, ping2)) {
                    val r = maxRadius * (0.28f + 0.78f * p)
                    val a = (1f - p) * (1f - p) * 0.42f
                    drawCircle(
                        color = animatedAccent.copy(alpha = a),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5.dp.toPx() * canvasScale)
                    )
                }
            }

            // 1. Draw outer 12-lobed scalloped boundary stroke (spins clockwise very slowly)
            rotate(degrees = outerRotationAngle, pivot = Offset(cx, cy)) {
                val outerPath = buildScallopPath(cx, cy, maxRadius)

                // Lobe phase alignment (each lobe is 30 degrees = 360 / 12)
                val rawDiff = (innerRotationAngle - outerRotationAngle) % 30f
                val lobePhaseOffset = (rawDiff + 45f) % 30f - 15f

                // As inner shape fills outer badge (fillRatio: 0.70 -> 0.95),
                // smoothly eliminate any remaining lobe phase discrepancy so petals perfectly align
                val alignProgress = ((fillRatio - 0.70f) / 0.25f).coerceIn(0f, 1f)
                val smoothAlign = alignProgress * alignProgress * (3f - 2f * alignProgress)
                val effectiveInnerOffset = lobePhaseOffset * (1f - smoothAlign)

                // 2. Draw inner expanding 12-lobed scalloped filled shape:
                // Strictly clipped to outerPath so the inner filler NEVER overlaps or exceeds the outer boundary
                clipPath(path = outerPath) {
                    rotate(degrees = effectiveInnerOffset, pivot = Offset(cx, cy)) {
                        val fillRadius = (maxRadius * animatedScale + (strokeWidthPx / 2f) * animatedScale).coerceAtLeast(maxRadius * 0.25f)
                        val innerPath = buildScallopPath(cx, cy, fillRadius)
                        drawPath(
                            path = innerPath,
                            color = innerFillColor,
                            style = Fill
                        )
                    }
                }

                // Draw outer boundary stroke on top of the fill
                drawPath(
                    path = outerPath,
                    color = outerStrokeColor,
                    style = Stroke(
                        width = strokeWidthPx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // 3. Draw proportional rounded navigation arrow centered inside
            // Stays constant relative size while the surrounding scalloped shape expands
            val arrowWidth = 32.dp.toPx() * canvasScale
            val arrowHeight = 44.dp.toPx() * canvasScale
            val arrowPath = buildDirectionalArrowPath(cx, cy, arrowWidth, arrowHeight)

            rotate(degrees = animatedAngle, pivot = Offset(cx, cy)) {
                drawPath(
                    path = arrowPath,
                    color = arrowColor,
                    style = Fill
                )
            }
        }
    }
}

/**
 * Constructs a 12-lobed smoothed scalloped flower path matching Material 3 Find My Device badge.
 * High-density angular sampling (720 steps) ensures buttery smooth curves without modifying the shape.
 */
private fun buildScallopPath(cx: Float, cy: Float, radius: Float): Path {
    val path = Path()
    val lobeCount = 12
    val steps = 720
    val twoPi = (2.0 * Math.PI).toFloat()

    for (i in 0 until steps) {
        val theta = i * (twoPi / steps)
        // Fourier modulation for organic rounded petals with bulbs (mountain tops) made a bit less tall
        val modulation = 1f + 0.075f * kotlin.math.cos(lobeCount * theta) - 0.012f * kotlin.math.cos(2 * lobeCount * theta)
        val r = radius * modulation
        val x = cx + r * kotlin.math.cos(theta)
        val y = cy + r * kotlin.math.sin(theta)
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.lineTo(x, y)
        }
    }
    path.close()
    return path
}

/**
 * Constructs the solid filled directional navigation arrow with rounded tips and stem.
 * Faithful reproduction of the reference arrow geometry.
 */
private fun buildDirectionalArrowPath(
    cx: Float,
    cy: Float,
    width: Float,
    height: Float
): Path {
    val path = Path()
    val halfW = width / 2f
    val halfH = height / 2f

    val topY = cy - halfH
    val bottomY = cy + halfH
    val stemHalfW = width * 0.16f
    val wingDropY = topY + height * 0.44f
    val barbInY = topY + height * 0.35f

    val apexRadius = width * 0.10f
    val wingRadius = width * 0.11f
    val stemRadius = stemHalfW

    // Start at right side of stem above bottom cap
    path.moveTo(cx + stemHalfW, bottomY - stemRadius)

    // Semicircular bottom rounded cap
    path.arcTo(
        rect = Rect(
            left = cx - stemHalfW,
            top = bottomY - 2 * stemRadius,
            right = cx + stemHalfW,
            bottom = bottomY
        ),
        startAngleDegrees = 0f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false
    )

    // Up left side of stem to underbarb
    path.lineTo(cx - stemHalfW, barbInY)

    // Outward along underside to left wing corner
    path.lineTo(cx - halfW + wingRadius * 0.5f, wingDropY)

    // Left wing rounded tip
    path.quadraticTo(
        cx - halfW, wingDropY - wingRadius * 0.5f,
        cx - halfW + wingRadius * 0.4f, wingDropY - wingRadius
    )

    // Up left slope towards apex
    val apexDx = apexRadius * 0.7f
    val apexDy = apexRadius * 0.9f
    path.lineTo(cx - apexDx, topY + apexDy)

    // Apex rounded cap
    path.quadraticTo(
        cx, topY,
        cx + apexDx, topY + apexDy
    )

    // Down right slope to right wing tip
    path.lineTo(cx + halfW - wingRadius * 0.4f, wingDropY - wingRadius)

    // Right wing rounded tip
    path.quadraticTo(
        cx + halfW, wingDropY - wingRadius * 0.5f,
        cx + halfW - wingRadius * 0.5f, wingDropY
    )

    // Inward along underside of right barb to stem
    path.lineTo(cx + stemHalfW, barbInY)

    // Down right side of stem to bottom
    path.lineTo(cx + stemHalfW, bottomY - stemRadius)

    path.close()
    return path
}

