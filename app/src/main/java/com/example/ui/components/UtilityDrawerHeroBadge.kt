package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin

import com.example.ui.theme.colorToHsl
import com.example.ui.theme.hslToColor
import com.example.ui.theme.lerpHueDegrees

/**
 * Shifts an original 3D stopwatch clock color from its reference blue hue (~225°) into a harmonious
 * hue of the active dynamic [ColorScheme] while strictly preserving its 3D specular highlight,
 * midtone, recessed shadow lightness hierarchy, and rich chroma.
 */
private fun tint3dStopwatchColor(
    baseBlueColor: Color,
    targetHue: Float,
    targetSat: Float,
    lightnessDelta: Float = 0f
): Color {
    val hsl = colorToHsl(baseBlueColor)
    val hueOffset = (((hsl[0] - 225f + 540f) % 360f) - 180f) * 0.35f
    val h = (targetHue + hueOffset + 360f) % 360f
    val s = (hsl[1] * 0.42f + targetSat * 0.58f).coerceIn(0.42f, 0.86f)
    val l = (hsl[2] + lightnessDelta).coerceIn(0.08f, 0.92f)
    return hslToColor(h, s, l, baseBlueColor.alpha)
}

/**
 * Draws the stopwatch / timer icon with custom tint color options (blue, dynamic 3D theme, or red for stopped state):
 * - Top pusher: deep horizontal capsule/pill with neck centered at 12 o'clock
 * - Side pusher: rounded tab angled outward at ~60° (2 o'clock position)
 * - Outer casing: solid circular shell with radial 3D shading
 * - Inner dial face: inset circle with top-left to bottom-right 3D linear gradient
 * - Clock hands: Starting at 10:10 (Hour hand at 10 o'clock, Minute hand at 10 minutes / 2 o'clock)
 *   with smooth slow rotation for both hands.
 */
fun DrawScope.drawExactStopwatchClock(
    center: Offset,
    radius: Float = 19f,
    needleRotationDegrees: Float = 0f,
    minuteHandRotationDegrees: Float = needleRotationDegrees * 12f,
    isRedStopped: Boolean = false,
    colorScheme: ColorScheme? = null
) {
    val cx = center.x
    val cy = center.y

    val dynHue: Float
    val dynSat: Float
    if (colorScheme != null) {
        val primHsl = colorToHsl(colorScheme.primary)
        val secHsl = colorToHsl(colorScheme.secondary)
        val sHue = if (secHsl[1] > 0.08f) secHsl[0] else primHsl[0]
        dynHue = lerpHueDegrees(primHsl[0], sHue, 0.18f)
        dynSat = primHsl[1].coerceIn(0.45f, 0.85f)
    } else {
        dynHue = 225f
        dynSat = 0.88f
    }

    // Color palettes: preserve the exact 3D gradient lightness steps when following MaterialTheme
    val sidePusherGradient = if (isRedStopped) {
        listOf(Color(0xFFFF8A80), Color(0xFFEA4335), Color(0xFFD93025))
    } else if (colorScheme != null) {
        listOf(
            tint3dStopwatchColor(Color(0xFF5CA4FC), dynHue, dynSat, lightnessDelta = 0.03f),
            tint3dStopwatchColor(Color(0xFF388DF8), dynHue, dynSat),
            tint3dStopwatchColor(Color(0xFF2676E8), dynHue, dynSat, lightnessDelta = -0.03f)
        )
    } else {
        listOf(Color(0xFF5CA4FC), Color(0xFF388DF8), Color(0xFF2676E8))
    }

    val neckColor = if (isRedStopped) {
        Color(0xFFB71C1C)
    } else if (colorScheme != null) {
        tint3dStopwatchColor(Color(0xFF274DE0), dynHue, dynSat, lightnessDelta = -0.07f)
    } else {
        Color(0xFF274DE0)
    }

    val topBtnGradient = if (isRedStopped) {
        listOf(Color(0xFFEF5350), Color(0xFFD32F2F), Color(0xFFB71C1C))
    } else if (colorScheme != null) {
        listOf(
            tint3dStopwatchColor(Color(0xFF3B67F6), dynHue, dynSat, lightnessDelta = 0.04f),
            tint3dStopwatchColor(Color(0xFF2850E2), dynHue, dynSat),
            tint3dStopwatchColor(Color(0xFF1E3FD0), dynHue, dynSat, lightnessDelta = -0.04f)
        )
    } else {
        listOf(Color(0xFF3B67F6), Color(0xFF2850E2), Color(0xFF1E3FD0))
    }

    val casingGradient = if (isRedStopped) {
        listOf(Color(0xFFEF5350), Color(0xFFE53935), Color(0xFFC62828))
    } else if (colorScheme != null) {
        listOf(
            tint3dStopwatchColor(Color(0xFF3E70F8), dynHue, dynSat, lightnessDelta = 0.02f),
            tint3dStopwatchColor(Color(0xFF3262F0), dynHue, dynSat, lightnessDelta = -0.02f),
            tint3dStopwatchColor(Color(0xFF254FE0), dynHue, dynSat, lightnessDelta = -0.06f)
        )
    } else {
        listOf(Color(0xFF3E70F8), Color(0xFF3262F0), Color(0xFF254FE0))
    }

    val dialGradient = if (isRedStopped) {
        listOf(
            Color(0xFFFF8A80),
            Color(0xFFE53935),
            Color(0xFFB71C1C)
        )
    } else if (colorScheme != null) {
        listOf(
            tint3dStopwatchColor(Color(0xFF7B8CF8), dynHue, dynSat, lightnessDelta = 0.04f),
            tint3dStopwatchColor(Color(0xFF5572F6), dynHue, dynSat),
            tint3dStopwatchColor(Color(0xFF2E57EE), dynHue, dynSat, lightnessDelta = -0.04f)
        )
    } else {
        listOf(
            Color(0xFF7B8CF8),
            Color(0xFF5572F6),
            Color(0xFF2E57EE)
        )
    }

    val handColor = if (isRedStopped) {
        Color(0xFF4A0007)
    } else if (colorScheme != null) {
        tint3dStopwatchColor(Color(0xFF142054), dynHue, dynSat, lightnessDelta = -0.02f)
    } else {
        Color(0xFF142054)
    }

    // 1. Minutes Tab / Pusher (positioned at the 10th minute: 60° from 12 o'clock)
    val minutesTabAngle = 60f
    val minutesTabWidth = radius * 0.38f
    val minutesTabLength = radius * 0.34f
    withTransform({
        rotate(minutesTabAngle, center)
    }) {
        val btnLeft = cx - minutesTabWidth / 2f
        val btnTop = cy - radius - minutesTabLength + 1.2f
        val btnRight = cx + minutesTabWidth / 2f
        val btnBottom = cy - radius + 1.8f
        val minutesTabPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = btnLeft,
                    top = btnTop,
                    right = btnRight,
                    bottom = btnBottom,
                    cornerRadius = CornerRadius(radius * 0.12f, radius * 0.12f)
                )
            )
        }
        drawPath(
            path = minutesTabPath,
            brush = Brush.verticalGradient(
                colors = sidePusherGradient,
                startY = btnTop,
                endY = btnBottom
            )
        )
    }

    // 2. Top Pusher / Crown (12 o'clock)
    // Connecting neck
    val neckW = radius * 0.36f
    val neckH = radius * 0.16f
    drawRoundRect(
        color = neckColor,
        topLeft = Offset(cx - neckW / 2f, cy - radius - neckH * 0.6f),
        size = Size(neckW, neckH),
        cornerRadius = CornerRadius(neckW * 0.2f, neckW * 0.2f)
    )

    // Main top button pill / capsule
    val topBtnW = radius * 0.82f
    val topBtnH = radius * 0.34f
    val topBtnTop = cy - radius - topBtnH * 0.95f
    val topBtnPath = Path().apply {
        addRoundRect(
            RoundRect(
                left = cx - topBtnW / 2f,
                top = topBtnTop,
                right = cx + topBtnW / 2f,
                bottom = topBtnTop + topBtnH,
                cornerRadius = CornerRadius(topBtnH / 2f, topBtnH / 2f)
            )
        )
    }
    drawPath(
        path = topBtnPath,
        brush = Brush.verticalGradient(
            colors = topBtnGradient,
            startY = topBtnTop,
            endY = topBtnTop + topBtnH
        )
    )

    // 3. Outer Circular Body / Casing
    drawCircle(
        brush = Brush.radialGradient(
            colors = casingGradient,
            center = Offset(cx - radius * 0.15f, cy - radius * 0.15f),
            radius = radius * 1.25f
        ),
        radius = radius,
        center = center
    )

    // 4. Dial Face (Inset circular region)
    val rDial = radius * 0.84f
    val dialPath = Path().apply {
        addOval(Rect(cx - rDial, cy - rDial, cx + rDial, cy + rDial))
    }

    clipPath(dialPath) {
        drawCircle(
            brush = Brush.linearGradient(
                colors = dialGradient,
                start = Offset(cx - rDial * 0.4f, cy - rDial * 0.9f),
                end = Offset(cx + rDial * 0.6f, cy + rDial * 0.9f)
            ),
            radius = rDial,
            center = center
        )

        // Starting point: 10:10 on the clock
        // Hour hand pointing at 10 o'clock (215° in Cartesian, top-left direction)
        val hourBaseAngleDeg = 215.0 + needleRotationDegrees
        val hourAngleRad = Math.toRadians(hourBaseAngleDeg).toFloat()
        val hdx = cos(hourAngleRad)
        val hdy = sin(hourAngleRad)

        val hourLen = rDial * 0.52f
        val hourStroke = rDial * 0.20f

        val hourStartOffset = Offset(cx - hdx * 1.5f, cy - hdy * 1.5f)
        val hourEndOffset = Offset(cx + hdx * hourLen, cy + hdy * hourLen)

        drawLine(
            color = handColor,
            start = hourStartOffset,
            end = hourEndOffset,
            strokeWidth = hourStroke,
            cap = StrokeCap.Round
        )

        // Minute hand pointing at 10-minute position (2 o'clock mark, 330° in Cartesian, top-right direction)
        val minuteBaseAngleDeg = 330.0 + minuteHandRotationDegrees
        val minuteAngleRad = Math.toRadians(minuteBaseAngleDeg).toFloat()
        val mdx = cos(minuteAngleRad)
        val mdy = sin(minuteAngleRad)

        val minuteLen = rDial * 0.72f
        val minuteStroke = rDial * 0.15f

        val minuteStartOffset = Offset(cx - mdx * 1.5f, cy - mdy * 1.5f)
        val minuteEndOffset = Offset(cx + mdx * minuteLen, cy + mdy * minuteLen)

        drawLine(
            color = handColor,
            start = minuteStartOffset,
            end = minuteEndOffset,
            strokeWidth = minuteStroke,
            cap = StrokeCap.Round
        )

        // Rounded Center Pivot Cap
        drawCircle(
            color = handColor,
            radius = hourStroke * 0.70f,
            center = center
        )
    }
}

/**
 * Computes and remembers the active [Drawer3dPalette] for the current MaterialTheme & artwork settings.
 * Shared between [MainActivity] background pre-warming and [UtilityDrawerHeroBadge] so Frame 0
 * renders instantly with zero blank flash.
 */
@Composable
fun rememberDrawer3dPalette(): Drawer3dPalette {
    val colorScheme = MaterialTheme.colorScheme
    val dynamicArtworkEnabled = com.example.ui.theme.LocalDynamicArtworkEnabled.current
    val is3dHueShift = com.example.ui.theme.LocalArtwork3dHueShiftEnabled.current
    val isDark = colorScheme.surface.luminance() < 0.5f

    val primHsl = remember(colorScheme.primary) { colorToHsl(colorScheme.primary) }
    val secHsl = remember(colorScheme.secondary) { colorToHsl(colorScheme.secondary) }
    val sHue = if (secHsl[1] > 0.08f) secHsl[0] else primHsl[0]
    val dynHue = if (dynamicArtworkEnabled) lerpHueDegrees(primHsl[0], sHue, 0.18f) else 225f
    val dynSat = if (dynamicArtworkEnabled) primHsl[1].coerceIn(0.45f, 0.85f) else 0.75f

    val baseDresserRef = if (isDark) Color(0xFF2B365C) else Color(0xFF2B56DC)
    val baseCloudRef = if (isDark) Color(0xFF8EA4F8) else Color(0xFFC2D0FC)
    val baseIconRef = if (isDark) Color(0xFF141B38) else Color(0xFF18275C)

    val colorDresser = if (is3dHueShift) {
        tint3dStopwatchColor(baseDresserRef, dynHue, dynSat * 0.96f, lightnessDelta = -0.02f)
    } else if (dynamicArtworkEnabled) {
        if (isDark) colorScheme.primaryContainer else colorScheme.primary
    } else {
        Color(0xFF363B4E)
    }
    val colorKnob = if (is3dHueShift) {
        tint3dStopwatchColor(baseCloudRef, dynHue, dynSat * 0.92f)
    } else if (dynamicArtworkEnabled) {
        if (isDark) colorScheme.primary else colorScheme.primaryContainer
    } else {
        Color(0xFFCDD1F8)
    }
    val colorBadgeCloud = if (is3dHueShift) {
        tint3dStopwatchColor(baseCloudRef, dynHue, dynSat * 0.92f)
    } else if (dynamicArtworkEnabled) {
        if (isDark) colorScheme.primary else colorScheme.primaryContainer
    } else {
        Color(0xFFCDD1F8)
    }
    val colorBadgeIcon = if (is3dHueShift) {
        tint3dStopwatchColor(baseIconRef, dynHue, dynSat * 0.78f)
    } else if (dynamicArtworkEnabled) {
        if (isDark) colorScheme.onPrimary else colorScheme.onPrimaryContainer
    } else {
        Color(0xFF1E2440)
    }

    return remember(
        isDark,
        is3dHueShift,
        dynamicArtworkEnabled,
        dynHue,
        dynSat,
        colorDresser,
        colorKnob,
        colorBadgeCloud,
        colorBadgeIcon
    ) {
        val dresserTopHighlight = if (is3dHueShift) {
            tint3dStopwatchColor(baseDresserRef, dynHue, dynSat * 0.92f, lightnessDelta = 0.055f)
        } else {
            lerp(colorDresser, Color.White, if (isDark) 0.11f else 0.08f)
        }
        val dresserMid = if (is3dHueShift) {
            tint3dStopwatchColor(baseDresserRef, dynHue, dynSat * 0.96f, lightnessDelta = -0.02f)
        } else {
            colorDresser
        }
        val dresserSideShadow = if (is3dHueShift) {
            tint3dStopwatchColor(baseDresserRef, dynHue, dynSat * 0.94f, lightnessDelta = -0.125f)
        } else {
            lerp(colorDresser, Color.Black, if (isDark) 0.28f else 0.24f)
        }
        val dresserGroove = if (is3dHueShift) {
            tint3dStopwatchColor(baseDresserRef, dynHue, dynSat * 0.88f, lightnessDelta = -0.215f)
        } else {
            lerp(colorDresser, Color.Black, if (isDark) 0.46f else 0.38f)
        }

        val knobHighlight = if (is3dHueShift) {
            tint3dStopwatchColor(baseCloudRef, dynHue, dynSat * 0.88f, lightnessDelta = 0.06f)
        } else {
            lerp(colorKnob, Color.White, if (isDark) 0.22f else 0.26f)
        }
        val knobShadow = if (is3dHueShift) {
            tint3dStopwatchColor(baseCloudRef, dynHue, dynSat * 0.86f, lightnessDelta = -0.105f)
        } else {
            lerp(colorKnob, Color.Black, if (isDark) 0.24f else 0.20f)
        }

        val badgeHighlight = if (is3dHueShift) {
            tint3dStopwatchColor(baseCloudRef, dynHue, dynSat * 0.90f, lightnessDelta = 0.035f)
        } else {
            lerp(colorBadgeCloud, Color.White, if (isDark) 0.14f else 0.14f)
        }
        val badgeShadow = if (is3dHueShift) {
            tint3dStopwatchColor(baseCloudRef, dynHue, dynSat * 0.88f, lightnessDelta = -0.105f)
        } else {
            lerp(colorBadgeCloud, Color.Black, if (isDark) 0.20f else 0.16f)
        }

        val clockCasingHighlight = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF3E70F8), dynHue, dynSat, lightnessDelta = 0.02f)
        } else {
            Color(0xFF3E70F8)
        }
        val clockCasingColor = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF3262F0), dynHue, dynSat, lightnessDelta = -0.02f)
        } else {
            Color(0xFF3262F0)
        }
        val clockCasingShadow = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF254FE0), dynHue, dynSat, lightnessDelta = -0.06f)
        } else {
            Color(0xFF254FE0)
        }
        val clockTopBtnHighlight = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF3B67F6), dynHue, dynSat, lightnessDelta = 0.04f)
        } else {
            Color(0xFF3B67F6)
        }
        val clockTopBtnColor = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF2850E2), dynHue, dynSat)
        } else {
            Color(0xFF2850E2)
        }
        val clockTopBtnShadow = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF1E3FD0), dynHue, dynSat, lightnessDelta = -0.04f)
        } else {
            Color(0xFF1E3FD0)
        }
        val clockNeckColor = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF274DE0), dynHue, dynSat, lightnessDelta = -0.07f)
        } else {
            Color(0xFF274DE0)
        }
        val clockSideBtnHighlight = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF5CA4FC), dynHue, dynSat, lightnessDelta = 0.03f)
        } else {
            Color(0xFF5CA4FC)
        }
        val clockSideBtnColor = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF388DF8), dynHue, dynSat)
        } else {
            Color(0xFF388DF8)
        }
        val clockSideBtnShadow = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF2676E8), dynHue, dynSat, lightnessDelta = -0.03f)
        } else {
            Color(0xFF2676E8)
        }
        val clockDialTop = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF7B8CF8), dynHue, dynSat, lightnessDelta = 0.04f)
        } else {
            Color(0xFF7B8CF8)
        }
        val clockDialMid = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF5572F6), dynHue, dynSat)
        } else {
            Color(0xFF5572F6)
        }
        val clockDialBottom = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF2E57EE), dynHue, dynSat, lightnessDelta = -0.04f)
        } else {
            Color(0xFF2E57EE)
        }
        val clockHandColor = if (dynamicArtworkEnabled) {
            tint3dStopwatchColor(Color(0xFF142054), dynHue, dynSat, lightnessDelta = -0.02f)
        } else {
            Color(0xFF142054)
        }

        Drawer3dPalette(
            isDark = isDark,
            dresserTopHighlight = dresserTopHighlight,
            dresserMid = dresserMid,
            dresserSideShadow = dresserSideShadow,
            dresserGroove = dresserGroove,
            knobColor = colorKnob,
            knobHighlight = knobHighlight,
            knobShadow = knobShadow,
            badgeColor = colorBadgeCloud,
            badgeHighlight = badgeHighlight,
            badgeShadow = badgeShadow,
            badgeIconColor = colorBadgeIcon,
            clockCasingColor = clockCasingColor,
            clockCasingHighlight = clockCasingHighlight,
            clockCasingShadow = clockCasingShadow,
            clockTopBtnHighlight = clockTopBtnHighlight,
            clockTopBtnColor = clockTopBtnColor,
            clockTopBtnShadow = clockTopBtnShadow,
            clockNeckColor = clockNeckColor,
            clockSideBtnHighlight = clockSideBtnHighlight,
            clockSideBtnColor = clockSideBtnColor,
            clockSideBtnShadow = clockSideBtnShadow,
            clockDialTop = clockDialTop,
            clockDialMid = clockDialMid,
            clockDialBottom = clockDialBottom,
            clockHandColor = clockHandColor
        )
    }
}

/**
 * Utility Drawer Hero Graphic
 * True interactive OpenGL ES 3D cabinet & 3D stopwatch clock with instant Frame-0 pre-warmed
 * snapshot presentation and zero-recomposition imperative yaw updates.
 */
@Composable
fun UtilityDrawerHeroBadge(
    modifier: Modifier = Modifier.size(width = 250.dp, height = 180.dp)
) {
    val palette = rememberDrawer3dPalette()
    val cachedSnapshot by Drawer3dEngine.snapshotFlow.collectAsStateWithLifecycle()
    val matchingSnapshot = remember(cachedSnapshot, palette) {
        cachedSnapshot?.takeIf { it.palette == palette }
    }

    val coroutineScope = rememberCoroutineScope()
    val hapticFeedback = LocalHapticFeedback.current
    val yawAnim = remember { Animatable(0f) }
    val maxRestYaw = 42f
    val maxOvershootYaw = 52f

    var isLiveSurfaceReady by remember { mutableStateOf(false) }
    val textureViewRef = remember { mutableStateOf<Drawer3dTextureView?>(null) }

    // Push animated yaw values directly to the GL TextureView without triggering Compose recompositions
    LaunchedEffect(Unit) {
        snapshotFlow { yawAnim.value }.collect { yaw ->
            textureViewRef.value?.updateYaw(yaw)
        }
    }

    LaunchedEffect(palette) {
        textureViewRef.value?.updatePalette(palette)
        Drawer3dEngine.prewarm(palette)
    }

    val interactiveModifier = modifier
        .testTag("utility_drawer_hero_badge")
        .semantics {
            contentDescription = "Interactive 3D drawer illustration. Drag left or right to rotate and view either side, or tap to recenter."
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val target = if (abs(yawAnim.value) > 5f) 0f else 28f
                    coroutineScope.launch {
                        if (target == 0f) {
                            // Strictly monotonic smooth ease straight to 0° — zero overshoot across 0°, zero badge jitter!
                            yawAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = 360,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        } else {
                            yawAnim.animateTo(
                                targetValue = target,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 240f
                                )
                            )
                        }
                    }
                }
            )
        }
        .pointerInput(Unit) {
            val velocityTracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = {
                    velocityTracker.resetTracking()
                    coroutineScope.launch { yawAnim.stop() }
                },
                onDragEnd = {
                    val velocityPxPerSec = velocityTracker.calculateVelocity().x
                    val projected = yawAnim.value + velocityPxPerSec * 0.032f
                    val clamped = projected.coerceIn(-maxRestYaw, maxRestYaw)
                    val settled = if (abs(clamped) < 4.5f && abs(velocityPxPerSec) < 220f) 0f else clamped
                    coroutineScope.launch {
                        if (settled == 0f) {
                            yawAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = 280,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        } else {
                            yawAnim.animateTo(
                                targetValue = settled,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 260f
                                )
                            )
                        }
                    }
                },
                onDragCancel = {
                    val clamped = yawAnim.value.coerceIn(-maxRestYaw, maxRestYaw)
                    coroutineScope.launch {
                        yawAnim.animateTo(
                            targetValue = clamped,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 260f
                            )
                        )
                    }
                },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val prevYaw = yawAnim.value
                    val resistance = if (abs(prevYaw) > maxRestYaw && sign(dragAmount) == sign(prevYaw)) 0.28f else 1f
                    val nextYaw = (prevYaw + dragAmount * 0.34f * resistance).coerceIn(-maxOvershootYaw, maxOvershootYaw)
                    if ((prevYaw < 0f && nextYaw >= 0f) || (prevYaw > 0f && nextYaw <= 0f)) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    // Push directly to GL engine for 0-frame drag latency while keeping Animatable synced
                    textureViewRef.value?.updateYaw(nextYaw)
                    coroutineScope.launch {
                        yawAnim.snapTo(nextYaw)
                    }
                }
            )
        }

    Box(modifier = interactiveModifier) {
        // Keep TextureView non-zero alpha (0.01f) while warming so HWUI never culls SurfaceTexture updates,
        // then reveal seamlessly at alpha = 1f on the exact frame the first GPU frame is presented.
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (isLiveSurfaceReady || matchingSnapshot == null) 1f else 0.01f
                },
            factory = { ctx ->
                Drawer3dTextureView(ctx).apply {
                    textureViewRef.value = this
                    setOnFirstFramePresented {
                        isLiveSurfaceReady = true
                    }
                    updateState(yawAnim.value, palette)
                }
            },
            update = { view ->
                textureViewRef.value = view
                view.updatePalette(palette)
            }
        )

        // Instant Frame-0 pre-rendered OpenGL ES 0° snapshot eliminates any blank gap on sheet open
        if (!isLiveSurfaceReady && matchingSnapshot != null) {
            Image(
                bitmap = matchingSnapshot.imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Standalone Composable for the exact Stopwatch / Timer Icon matching the reference image.
 * Smoothly accelerates its hands into rotation when [animateHands] starts and gracefully
 * decelerates/eases back when stopped, reading animated angles strictly in the draw phase
 * with zero idle frame callbacks or Compose recomposition overhead.
 */
@Composable
fun ExactStopwatchClockIcon(
    modifier: Modifier = Modifier.size(36.dp),
    animateHands: Boolean = false,
    isRedStopped: Boolean = false
) {
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isLifecycleResumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                isLifecycleResumed = true
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                isLifecycleResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldAnimate = animateHands && !isRedStopped && isLifecycleResumed
    val hourAngleState = remember { mutableFloatStateOf(0f) }
    val minuteAngleState = remember { mutableFloatStateOf(0f) }
    val spinRampState = remember { mutableFloatStateOf(0f) } // normalized [0f..1f] speed ramp

    LaunchedEffect(shouldAnimate, isRedStopped, isLifecycleResumed) {
        val hourTargetDps = 6f      // 360 deg / 60s
        val minuteTargetDps = 24f   // 360 deg / 15s
        val rampUpDurationSec = 0.70f
        val rampDownDurationSec = 0.45f
        var lastNanos = 0L

        if (shouldAnimate) {
            while (true) {
                val nowNanos = System.nanoTime()
                val dt = if (lastNanos == 0L) 0f
                else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNanos = nowNanos

                if (dt > 0f) {
                    val nextRamp = (spinRampState.floatValue + dt / rampUpDurationSec).coerceAtMost(1f)
                    spinRampState.floatValue = nextRamp
                    // Smoothstep S-curve acceleration from standstill to cruise speed
                    val easedSpeed = nextRamp * nextRamp * (3f - 2f * nextRamp)
                    hourAngleState.floatValue = (hourAngleState.floatValue + hourTargetDps * easedSpeed * dt) % 360f
                    minuteAngleState.floatValue = (minuteAngleState.floatValue + minuteTargetDps * easedSpeed * dt) % 360f
                }
                kotlinx.coroutines.delay(34L) // ~29fps: visually smooth for 36dp clock while letting LTPO/GPU rest
            }
        } else if (isLifecycleResumed) {
            // Smoothly decelerate spinning hands to a gentle stop (zero sudden freeze/snap)
            while (spinRampState.floatValue > 0f) {
                val nowNanos = System.nanoTime()
                val dt = if (lastNanos == 0L) 0f
                else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNanos = nowNanos

                if (dt > 0f) {
                    val nextRamp = (spinRampState.floatValue - dt / rampDownDurationSec).coerceAtLeast(0f)
                    spinRampState.floatValue = nextRamp
                    val easedSpeed = nextRamp * nextRamp * (3f - 2f * nextRamp)
                    hourAngleState.floatValue = (hourAngleState.floatValue + hourTargetDps * easedSpeed * dt) % 360f
                    minuteAngleState.floatValue = (minuteAngleState.floatValue + minuteTargetDps * easedSpeed * dt) % 360f
                }
                kotlinx.coroutines.delay(34L)
            }

            // When reset/idle (not paused red), smoothly ease hands back to default 10:10 (0°)
            if (!isRedStopped && (hourAngleState.floatValue != 0f || minuteAngleState.floatValue != 0f)) {
                val startH = hourAngleState.floatValue
                val startM = minuteAngleState.floatValue
                val deltaH = if (startH > 180f) 360f - startH else -startH
                val deltaM = if (startM > 180f) 360f - startM else -startM
                val returnDurationSec = 0.42f
                var elapsed = 0f
                lastNanos = 0L

                while (elapsed < returnDurationSec) {
                    withFrameNanos { nowNanos ->
                        val dt = if (lastNanos == 0L) 0f
                        else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        lastNanos = nowNanos
                        elapsed = (elapsed + dt).coerceAtMost(returnDurationSec)
                        val t = (elapsed / returnDurationSec).coerceIn(0f, 1f)
                        val eased = t * t * (3f - 2f * t)
                        hourAngleState.floatValue = ((startH + deltaH * eased) % 360f + 360f) % 360f
                        minuteAngleState.floatValue = ((startM + deltaM * eased) % 360f + 360f) % 360f
                    }
                }
                hourAngleState.floatValue = 0f
                minuteAngleState.floatValue = 0f
            }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val dynamicArtworkEnabled = com.example.ui.theme.LocalDynamicArtworkEnabled.current

    Canvas(modifier = modifier) {
        val minDim = minOf(size.width, size.height)
        val radius = minDim * 0.38f
        val center = Offset(size.width / 2f, size.height / 2f + minDim * 0.04f)
        drawExactStopwatchClock(
            center = center,
            radius = radius,
            needleRotationDegrees = hourAngleState.floatValue,
            minuteHandRotationDegrees = minuteAngleState.floatValue,
            isRedStopped = isRedStopped,
            colorScheme = if (dynamicArtworkEnabled) colorScheme else null
        )
    }
}

/**
 * Computes the active highlight color that matches the exact color hue of [ExactStopwatchClockIcon].
 */
@Composable
fun rememberStopwatchClockHighlightColor(): Color {
    val colorScheme = MaterialTheme.colorScheme
    val dynamicArtworkEnabled = com.example.ui.theme.LocalDynamicArtworkEnabled.current
    return remember(colorScheme.primary, colorScheme.secondary, dynamicArtworkEnabled) {
        if (dynamicArtworkEnabled) {
            val primHsl = colorToHsl(colorScheme.primary)
            val secHsl = colorToHsl(colorScheme.secondary)
            val sHue = if (secHsl[1] > 0.08f) secHsl[0] else primHsl[0]
            val dynHue = lerpHueDegrees(primHsl[0], sHue, 0.18f)
            val dynSat = primHsl[1].coerceIn(0.45f, 0.85f)
            tint3dStopwatchColor(Color(0xFF3262F0), dynHue, dynSat, lightnessDelta = -0.03f)
        } else {
            Color(0xFF1A73E8)
        }
    }
}

