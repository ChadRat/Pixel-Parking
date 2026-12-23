package com.PixelParking.wear.presentation.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import com.PixelParking.wear.util.WearHapticHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pixel Watch OS asymmetric stadium-bowl shape for the bottom button:
 * - Flat horizontal top edge spanning the middle
 * - Perfectly rounded convex pill shoulders on top-left and top-right (semi-circle caps)
 * - Deep circular arc curvature across the bottom that conforms to the round watch face chin
 */
val PixelWatchBowlShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val rTop = h * 0.28f

    // Start at top-left shoulder
    moveTo(rTop * 1.5f, 0f)
    lineTo(w - (rTop * 1.5f), 0f)

    // Top-right rounded shoulder into side curve
    cubicTo(
        w - (rTop * 0.4f), 0f,
        w, rTop * 0.35f,
        w, rTop * 1.15f
    )

    // Right side smoothly flowing down into deep circular bottom bowl arc
    cubicTo(
        w, h * 0.72f,
        w * 0.76f, h,
        w * 0.50f, h
    )

    // Bottom center flowing up into left side curve
    cubicTo(
        w * 0.24f, h,
        0f, h * 0.72f,
        0f, rTop * 1.15f
    )

    // Top-left side flowing back into flat top edge
    cubicTo(
        0f, rTop * 0.35f,
        rTop * 0.4f, 0f,
        rTop * 1.5f, 0f
    )

    close()
}

/**
 * Dynamic Action Bottom Button:
 * - Dynamically turns into "Found Car" button when the user is very close to the car.
 * - User can manually switch between Google Maps and Found Car mode anytime by pressing and holding for 500ms.
 * - Displays vector Map icon or Checkmark icon (not emojis).
 * - Delivers strong enhanced haptic feedback on hold switch and found car confirmation.
 */
@Composable
fun WearGoogleMapsButton(
    latitude: Double,
    longitude: Double,
    hasActiveTarget: Boolean,
    isVeryClose: Boolean,
    scrollProgress: Float,
    onMarkCarFound: () -> Unit,
    modifier: Modifier = Modifier,
    mapsContainerColor: Color = Color(0xFFD4BFFF),
    mapsContentColor: Color = Color(0xFF381E72),
    foundContainerColor: Color = Color(0xFF00E676),
    foundContentColor: Color = Color(0xFF00391F)
) {
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    // Internal state: track whether user manually toggled mode
    var manualModeOverride by remember { mutableStateOf<Boolean?>(null) }
    var isPressedDown by remember { mutableStateOf(false) }

    // When proximity changes significantly (or target changes), reset manual override if needed
    LaunchedEffect(isVeryClose, hasActiveTarget) {
        if (!hasActiveTarget) {
            manualModeOverride = null
        }
    }

    // Effective mode: manual override takes priority, otherwise auto-detect based on proximity (isVeryClose)
    val isFoundCarMode = manualModeOverride ?: isVeryClose
    val latestIsFoundCarMode by rememberUpdatedState(isFoundCarMode)
    val latestHasActiveTarget by rememberUpdatedState(hasActiveTarget)
    val latestLat by rememberUpdatedState(latitude)
    val latestLng by rememberUpdatedState(longitude)
    val latestOnMarkCarFound by rememberUpdatedState(onMarkCarFound)

    val progress = scrollProgress.coerceIn(0f, 1f)
    // Slower, gentler reveal curve (duration extended via cubic-bezier / ease-out)
    val easedProgress = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f).transform(progress)

    val animatedWidth = lerp(48.dp, 162.dp, easedProgress)
    val animatedHeight = lerp(22.dp, 68.dp, easedProgress)

    val contentAlpha = ((easedProgress - 0.28f) / 0.72f).coerceIn(0f, 1f)
    val contentScale = 0.70f + (0.30f * contentAlpha)

    val targetBgColor = if (isFoundCarMode) foundContainerColor else mapsContainerColor
    val targetFgColor = if (isFoundCarMode) foundContentColor else mapsContentColor

    val currentContainerColor by animateColorAsState(
        targetValue = if (isPressedDown) targetBgColor.copy(alpha = 0.82f) else targetBgColor,
        animationSpec = tween(durationMillis = 380),
        label = "action_btn_bg"
    )

    val currentContentColor by animateColorAsState(
        targetValue = targetFgColor,
        animationSpec = tween(durationMillis = 380),
        label = "action_btn_fg"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressedDown) 0.93f else 1.0f,
        animationSpec = tween(100),
        label = "action_press_scale"
    )

    Box(
        modifier = modifier
            .width(animatedWidth)
            .height(animatedHeight)
            .scale(pressScale)
            .clip(PixelWatchBowlShape)
            .background(currentContainerColor)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressedDown = true
                        var holdToggled = false
                        val pressedMode = latestIsFoundCarMode

                        val holdJob = coroutineScope.launch {
                            delay(500)
                            // 500ms hold elapsed -> toggle mode manually with strong haptics
                            holdToggled = true
                            manualModeOverride = !pressedMode

                            try {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                WearHapticHelper.performModeSwitchHaptic(context)
                            } catch (_: Exception) {}
                        }

                        val released = try {
                            tryAwaitRelease()
                        } finally {
                            isPressedDown = false
                            holdJob.cancel()
                        }

                        if (released && !holdToggled) {
                            // Quick tap released (< 500ms)
                            WearHapticHelper.performClickHaptic(context)
                            if (pressedMode) {
                                // Mark car as found with strong celebration haptic feedback
                                WearHapticHelper.performCarFoundHaptic(context)
                                latestOnMarkCarFound()
                            } else {
                                // Launch Google Maps
                                if (latestHasActiveTarget && (latestLat != 0.0 || latestLng != 0.0)) {
                                    launchGoogleMaps(context, latestLat, latestLng)
                                } else {
                                    Toast.makeText(
                                        context,
                                        context.getString(com.PixelParking.wear.R.string.no_coords_synced),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (contentAlpha > 0.01f) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .alpha(contentAlpha)
                    .scale(contentScale)
            ) {
                if (isFoundCarMode) {
                    WearScallopCheckMarkIcon(
                        containerColor = currentContentColor,
                        checkColor = currentContainerColor,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = WearMapIcon,
                        contentDescription = null,
                        tint = currentContentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isFoundCarMode) {
                        context.getString(com.PixelParking.wear.R.string.found_car)
                    } else {
                        context.getString(com.PixelParking.wear.R.string.google_maps_short)
                    },
                    color = currentContentColor,
                    fontFamily = com.PixelParking.wear.theme.WearHeavyRoundFont,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun launchGoogleMaps(context: Context, lat: Double, lng: Double) {
    try {
        val navUri = Uri.parse("google.navigation:q=$lat,$lng&mode=w")
        val mapIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
            setPackage("com.google.android.apps.maps")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        if (mapIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(mapIntent)
            return
        }
    } catch (_: Exception) {}

    try {
        val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(Parked Car)")
        val fallbackIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(fallbackIntent)
    } catch (_: Exception) {
        Toast.makeText(
            context,
            context.getString(com.PixelParking.wear.R.string.google_maps_unavailable),
            Toast.LENGTH_SHORT
        ).show()
    }
}

private val WearMapIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "WearMap",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(20.5f, 3f)
            lineToRelative(-0.16f, 0.03f)
            lineTo(15f, 5.1f)
            lineTo(9f, 3f)
            lineTo(3.36f, 4.9f)
            curveToRelative(-0.21f, 0.07f, -0.36f, 0.25f, -0.36f, 0.48f)
            verticalLineTo(20.5f)
            curveToRelative(0f, 0.28f, 0.22f, 0.5f, 0.5f, 0.5f)
            lineToRelative(0.16f, -0.03f)
            lineTo(9f, 18.9f)
            lineToRelative(6f, 2.1f)
            lineToRelative(5.64f, -1.9f)
            curveToRelative(0.21f, -0.07f, 0.36f, -0.25f, 0.36f, -0.48f)
            verticalLineTo(3.5f)
            curveToRelative(0f, -0.28f, -0.22f, -0.5f, -0.5f, -0.5f)
            close()
            moveTo(15f, 19f)
            lineToRelative(-6f, -2.11f)
            verticalLineTo(5f)
            lineToRelative(6f, 2.11f)
            verticalLineTo(19f)
            close()
        }
    }.build()
}

