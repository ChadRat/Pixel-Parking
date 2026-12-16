package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.ui.model.VehicleType
import com.example.ui.theme.LocalArtwork3dHueShiftEnabled
import com.example.ui.theme.LocalDynamicArtworkEnabled
import com.example.ui.theme.LocalFadeThemeTransition
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalSmoothThemeTransition
import com.example.ui.theme.colorToHsl
import com.example.ui.theme.hslToColor
import com.example.ui.theme.lerpHueDegrees
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shifts a scene artwork color into a harmonious hue of the active dynamic color scheme
 * while preserving its exact luminance depth, atmospheric layering, and optional 3D lightness delta.
 */
private fun harmonizeSceneColor(
    baseColor: Color,
    referenceHue: Float,
    targetHue: Float,
    targetSaturation: Float,
    saturationWeight: Float = 0.55f,
    minSat: Float = 0.18f,
    maxSat: Float = 0.72f,
    lightnessDelta: Float = 0f,
    dynamicEnabled: Boolean = true
): Color {
    val hsl = colorToHsl(baseColor)
    if (!dynamicEnabled) {
        return hslToColor(hsl[0], hsl[1], (hsl[2] + lightnessDelta).coerceIn(0.05f, 0.96f), baseColor.alpha)
    }
    var hueOffset = (hsl[0] - referenceHue) % 360f
    if (hueOffset > 180f) hueOffset -= 360f
    if (hueOffset < -180f) hueOffset += 360f

    val newHue = (targetHue + hueOffset * 0.35f + 360f) % 360f
    val blendedSat = (hsl[1] * (1f - saturationWeight) + targetSaturation * saturationWeight)
        .coerceIn(minSat, maxSat)
    val adjustedL = (hsl[2] + lightnessDelta).coerceIn(0.05f, 0.96f)
    return hslToColor(newHue, blendedSat, adjustedL, baseColor.alpha)
}

/**
 * Tracks whether the 3D car parking animation in the Car Bluetooth banner has already played
 * during the current app session. Resets when the app is closed/stopped and reopened.
 */
object CarBluetoothBannerSession {
    private var hasPlayedInSession: Boolean = false

    fun consumeFirstOpenTrigger(): Boolean {
        return if (!hasPlayedInSession) {
            hasPlayedInSession = true
            true
        } else {
            false
        }
    }

    fun resetSession() {
        hasPlayedInSession = false
    }
}

@Composable
fun CarBluetoothArtworkBanner(
    modifier: Modifier = Modifier,
    vehicleType: VehicleType = VehicleType.CAR,
    bottomOverlay: (@Composable BoxScope.() -> Unit)? = null
) {
    val isDark = LocalIsDarkTheme.current
    val smoothTransitionEnabled = LocalSmoothThemeTransition.current
    val fadeTransitionEnabled = LocalFadeThemeTransition.current
    val dynamicArtworkEnabled = LocalDynamicArtworkEnabled.current
    val is3dHueShift = LocalArtwork3dHueShiftEnabled.current
    val colorScheme = MaterialTheme.colorScheme

    val dayProgress by animateFloatAsState(
        targetValue = if (isDark) 0f else 1f,
        animationSpec = if (smoothTransitionEnabled) {
            tween(
                durationMillis = if (fadeTransitionEnabled) 480 else 420,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
            )
        } else {
            snap()
        },
        label = "CarBtLandscapeDayNightProgress"
    )

    // Only animate the vehicle(s) on the first time the user opens the Bluetooth menu after opening the app.
    // Subsequent opens within the same app session keep the vehicle(s) at their parked rest position (1f).
    val shouldAnimateOnThisOpen = remember(vehicleType) { CarBluetoothBannerSession.consumeFirstOpenTrigger() }
    val carDriveProgress = remember(vehicleType) { Animatable(if (shouldAnimateOnThisOpen) 0f else 1f) }
    val motoDriveProgress = remember(vehicleType) { Animatable(if (shouldAnimateOnThisOpen) 0f else 1f) }

    LaunchedEffect(shouldAnimateOnThisOpen, vehicleType) {
        val driveEasing = CubicBezierEasing(0.14f, 0.82f, 0.22f, 1.0f)
        val driveDurationMs = 3500
        if (shouldAnimateOnThisOpen) {
            when (vehicleType) {
                VehicleType.CAR -> {
                    carDriveProgress.snapTo(0f)
                    carDriveProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = driveDurationMs, easing = driveEasing)
                    )
                }
                VehicleType.MOTORCYCLE -> {
                    motoDriveProgress.snapTo(0f)
                    motoDriveProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = driveDurationMs, easing = driveEasing)
                    )
                }
                VehicleType.BOTH -> {
                    carDriveProgress.snapTo(0f)
                    motoDriveProgress.snapTo(0f)
                    // Launch car immediately, and begin motorcycle entrance ~200ms before the car comes to a stop
                    val carJob = launch {
                        carDriveProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = driveDurationMs, easing = driveEasing)
                        )
                    }
                    delay((driveDurationMs - 200).toLong())
                    motoDriveProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = driveDurationMs, easing = driveEasing)
                    )
                    carJob.join()
                }
            }
        } else {
            carDriveProgress.snapTo(1f)
            motoDriveProgress.snapTo(1f)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "BtArtworkSealTransition")
    val badgeRotation by infiniteTransition.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)),
            repeatMode = RepeatMode.Reverse
        ),
        label = "BadgeGentleRocking"
    )

    // Extract dynamic hues from the active Material 3 ColorScheme for harmonious scene tinting
    val primaryHsl = remember(colorScheme.primary) { colorToHsl(colorScheme.primary) }
    val secondaryHsl = remember(colorScheme.secondary) { colorToHsl(colorScheme.secondary) }
    val tertiaryHsl = remember(colorScheme.tertiary) { colorToHsl(colorScheme.tertiary) }

    val dynPrimaryHue = primaryHsl[0]
    val dynPrimarySat = primaryHsl[1].coerceIn(if (is3dHueShift) 0.42f else 0.28f, 0.85f)
    val dynSecondaryHue = if (secondaryHsl[1] > 0.08f) secondaryHsl[0] else dynPrimaryHue
    val dynTertiaryHue = if (tertiaryHsl[1] > 0.08f) tertiaryHsl[0] else (dynPrimaryHue + 32f) % 360f

    val nightTargetHue = dynPrimaryHue
    val dayTargetHue = lerpHueDegrees(dynPrimaryHue, dynSecondaryHue, 0.30f)
    val dayFoliageHue = lerpHueDegrees(142f, dynPrimaryHue, 0.62f)
    val carAccentHue = lerpHueDegrees(dynPrimaryHue, dynTertiaryHue, 0.45f)

    val satWeight = if (is3dHueShift) 0.58f else 0.55f

    fun nightTone(c: Color, minS: Float = 0.22f, maxS: Float = if (is3dHueShift) 0.76f else 0.60f, lDelta: Float = 0f): Color =
        harmonizeSceneColor(
            baseColor = c,
            referenceHue = 207f,
            targetHue = nightTargetHue,
            targetSaturation = dynPrimarySat,
            saturationWeight = satWeight,
            minSat = minS,
            maxSat = maxS,
            lightnessDelta = lDelta,
            dynamicEnabled = dynamicArtworkEnabled
        )

    fun dayTone(c: Color, minS: Float = 0.24f, maxS: Float = if (is3dHueShift) 0.82f else 0.68f, lDelta: Float = 0f): Color =
        harmonizeSceneColor(
            baseColor = c,
            referenceHue = 24f,
            targetHue = dayTargetHue,
            targetSaturation = dynPrimarySat,
            saturationWeight = satWeight,
            minSat = minS,
            maxSat = maxS,
            lightnessDelta = lDelta,
            dynamicEnabled = dynamicArtworkEnabled
        )

    fun dayFoliageTone(c: Color, lDelta: Float = 0f): Color =
        harmonizeSceneColor(
            baseColor = c,
            referenceHue = 142f,
            targetHue = dayFoliageHue,
            targetSaturation = dynPrimarySat,
            saturationWeight = satWeight,
            minSat = 0.22f,
            maxSat = if (is3dHueShift) 0.68f else 0.56f,
            lightnessDelta = lDelta,
            dynamicEnabled = dynamicArtworkEnabled
        )

    // Extended landscape height (184.dp) with generous bottom ground area so the pill sits lower with breathing room
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(184.dp)
            .clip(RoundedCornerShape(22.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val rawT = dayProgress.coerceIn(0f, 1f)
            val t = if (fadeTransitionEnabled) {
                if (rawT < 0.5f) 0f else 1f
            } else {
                rawT
            }
            val driveP = carDriveProgress.value.coerceIn(0f, 1f)

            // 1. Sky Gradient (smoothly morphs between Nocturnal Dark and Warm Daytime)
            val skyTop = lerp(nightTone(Color(0xFF0F2236)), dayTone(Color(0xFFFCE1C5), minS = 0.30f, maxS = 0.72f), t)
            val skyMid = lerp(nightTone(Color(0xFF16324D)), dayTone(Color(0xFFF9D0A8), minS = 0.30f, maxS = 0.72f), t)
            val skyBottom = lerp(nightTone(Color(0xFF1E4162)), dayTone(Color(0xFFFFE7D4), minS = 0.30f, maxS = 0.75f), t)

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(skyTop, skyMid, skyBottom)
                )
            )

            // Subtle rising/setting sun glow in sky during transition & daytime
            if (t > 0.01f) {
                val sunY = h * (0.50f - 0.31f * t)
                val sunCenter = Offset(w * 0.86f, sunY)
                val sunCoreColor = if (dynamicArtworkEnabled) {
                    hslToColor((dayTargetHue + 18f) % 360f, 0.75f, 0.95f, 0.85f * t)
                } else {
                    Color(0xFFFFF9E6).copy(alpha = 0.85f * t)
                }
                val sunHaloColor = if (dynamicArtworkEnabled) {
                    hslToColor(dayTargetHue, 0.68f, 0.82f, 0.40f * t)
                } else {
                    Color(0xFFFFE0A8).copy(alpha = 0.40f * t)
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            sunCoreColor,
                            sunHaloColor,
                            Color.Transparent
                        ),
                        center = sunCenter,
                        radius = h * 0.36f
                    ),
                    radius = h * 0.36f,
                    center = sunCenter
                )
            }

            // 2. Distant Soft Mountain Ridges (Whole mountain scene shifted left + extended with additional peaks on the right)
            val farMountainPath = Path().apply {
                moveTo(w * 0.21f, h * 0.70f)
                lineTo(w * 0.41f, h * 0.28f)
                lineTo(w * 0.53f, h * 0.43f)
                lineTo(w * 0.68f, h * 0.24f)
                lineTo(w * 0.80f, h * 0.41f)
                lineTo(w * 0.92f, h * 0.27f)
                lineTo(w * 1.05f, h * 0.49f)
                lineTo(w * 1.05f, h)
                lineTo(w * 0.21f, h)
                close()
            }
            if (is3dHueShift) {
                val farTop = lerp(nightTone(Color(0xFF477296), lDelta = 0.05f), dayTone(Color(0xFFDE9E74), lDelta = 0.05f), t)
                val farMid = lerp(nightTone(Color(0xFF477296)), dayTone(Color(0xFFDE9E74)), t)
                val farBot = lerp(nightTone(Color(0xFF477296), lDelta = -0.05f), dayTone(Color(0xFFDE9E74), lDelta = -0.05f), t)
                drawPath(
                    path = farMountainPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(farTop, farMid, farBot),
                        startY = h * 0.24f,
                        endY = h * 0.72f
                    )
                )
            } else {
                val farMountainColor = lerp(nightTone(Color(0xFF477296)), dayTone(Color(0xFFDE9E74)), t)
                drawPath(farMountainPath, color = farMountainColor)
            }

            // 3. Midground Mountain Peaks (Shifted left + extended on the right side)
            val midMountainPath = Path().apply {
                moveTo(w * 0.26f, h * 0.72f)
                lineTo(w * 0.49f, h * 0.33f)
                lineTo(w * 0.61f, h * 0.51f)
                lineTo(w * 0.75f, h * 0.35f)
                lineTo(w * 0.86f, h * 0.52f)
                lineTo(w * 0.96f, h * 0.38f)
                lineTo(w * 1.05f, h * 0.57f)
                lineTo(w * 1.05f, h)
                lineTo(w * 0.26f, h)
                close()
            }
            if (is3dHueShift) {
                val midTop = lerp(nightTone(Color(0xFF2C5578), lDelta = 0.05f), dayTone(Color(0xFFC7784E), lDelta = 0.05f), t)
                val midMid = lerp(nightTone(Color(0xFF2C5578)), dayTone(Color(0xFFC7784E)), t)
                val midBot = lerp(nightTone(Color(0xFF2C5578), lDelta = -0.05f), dayTone(Color(0xFFC7784E), lDelta = -0.05f), t)
                drawPath(
                    path = midMountainPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(midTop, midMid, midBot),
                        startY = h * 0.33f,
                        endY = h * 0.74f
                    )
                )
            } else {
                val midMountainColor = lerp(nightTone(Color(0xFF2C5578)), dayTone(Color(0xFFC7784E)), t)
                drawPath(midMountainPath, color = midMountainColor)
            }

            // 4. Foreground Foothills (Shifted left + extended across the right side)
            val foregroundHill = Path().apply {
                moveTo(w * 0.23f, h * 0.73f)
                cubicTo(
                    w * 0.37f, h * 0.53f,
                    w * 0.53f, h * 0.50f,
                    w * 0.70f, h * 0.55f
                )
                cubicTo(
                    w * 0.82f, h * 0.58f,
                    w * 0.92f, h * 0.51f,
                    w * 1.05f, h * 0.57f
                )
                lineTo(w * 1.05f, h)
                lineTo(w * 0.23f, h)
                close()
            }
            if (is3dHueShift) {
                val hillTop = lerp(nightTone(Color(0xFF1B3D5C), lDelta = 0.045f), dayTone(Color(0xFFA55A34), lDelta = 0.045f), t)
                val hillMid = lerp(nightTone(Color(0xFF1B3D5C)), dayTone(Color(0xFFA55A34)), t)
                val hillBot = lerp(nightTone(Color(0xFF1B3D5C), lDelta = -0.045f), dayTone(Color(0xFFA55A34), lDelta = -0.045f), t)
                drawPath(
                    path = foregroundHill,
                    brush = Brush.verticalGradient(
                        colors = listOf(hillTop, hillMid, hillBot),
                        startY = h * 0.50f,
                        endY = h * 0.78f
                    )
                )
            } else {
                val foregroundHillColor = lerp(nightTone(Color(0xFF1B3D5C)), dayTone(Color(0xFFA55A34)), t)
                drawPath(foregroundHill, color = foregroundHillColor)
            }

            // 5. Pine Trees Silhouettes (Original cluster shifted left + additional pine trees extending the right side)
            val trunkColor = lerp(nightTone(Color(0xFF0E1D2B)), dayTone(Color(0xFF4A2511)), t)
            drawPineTree(
                x = w * 0.41f,
                groundY = h * 0.635f,
                treeHeight = h * 0.23f,
                foliageColor = lerp(nightTone(Color(0xFF214262)), dayFoliageTone(Color(0xFF3B7A50)), t),
                trunkColor = trunkColor,
                is3dShaded = is3dHueShift
            )
            drawPineTree(
                x = w * 0.48f,
                groundY = h * 0.615f,
                treeHeight = h * 0.30f,
                foliageColor = lerp(nightTone(Color(0xFF193652)), dayFoliageTone(Color(0xFF2C5E3D)), t),
                trunkColor = trunkColor,
                is3dShaded = is3dHueShift
            )
            // Central bigger tree (shifted left so the whole mountain scene sits further left)
            drawPineTree(
                x = w * 0.58f,
                groundY = h * 0.625f,
                treeHeight = h * 0.38f,
                foliageColor = lerp(nightTone(Color(0xFF152E46)), dayFoliageTone(Color(0xFF234F32)), t),
                trunkColor = trunkColor,
                is3dShaded = is3dHueShift
            )
            drawPineTree(
                x = w * 0.68f,
                groundY = h * 0.635f,
                treeHeight = h * 0.33f,
                foliageColor = lerp(nightTone(Color(0xFF1A3854)), dayFoliageTone(Color(0xFF336B45)), t),
                trunkColor = trunkColor,
                is3dShaded = is3dHueShift
            )
            drawPineTree(
                x = w * 0.77f,
                groundY = h * 0.645f,
                treeHeight = h * 0.28f,
                foliageColor = lerp(nightTone(Color(0xFF142C44)), dayFoliageTone(Color(0xFF1E452B)), t),
                trunkColor = trunkColor,
                is3dShaded = is3dHueShift
            )
            // Added right-side pine trees extending the mountain forest to the right edge
            drawPineTree(
                x = w * 0.86f,
                groundY = h * 0.635f,
                treeHeight = h * 0.32f,
                foliageColor = lerp(nightTone(Color(0xFF193652)), dayFoliageTone(Color(0xFF2C5E3D)), t),
                trunkColor = trunkColor,
                is3dShaded = is3dHueShift
            )
            drawPineTree(
                x = w * 0.94f,
                groundY = h * 0.655f,
                treeHeight = h * 0.25f,
                foliageColor = lerp(nightTone(Color(0xFF214262)), dayFoliageTone(Color(0xFF3B7A50)), t),
                trunkColor = trunkColor,
                is3dShaded = is3dHueShift
            )

            // 6. Extended Foreground Ground Base (generous bottom space so the Selected Vehicles pill sits lower)
            val groundPath = Path().apply {
                moveTo(0f, h * 0.71f)
                cubicTo(
                    w * 0.28f, h * 0.66f,
                    w * 0.58f, h * 0.62f,
                    w, h * 0.67f
                )
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            if (is3dHueShift) {
                val gTop = lerp(nightTone(Color(0xFF122233), lDelta = 0.035f), dayTone(Color(0xFF6E381E), lDelta = 0.035f), t)
                val gMid = lerp(nightTone(Color(0xFF122233)), dayTone(Color(0xFF6E381E)), t)
                val gBot = lerp(nightTone(Color(0xFF122233), lDelta = -0.035f), dayTone(Color(0xFF6E381E), lDelta = -0.035f), t)
                drawPath(
                    path = groundPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(gTop, gMid, gBot),
                        startY = h * 0.62f,
                        endY = h
                    )
                )
            } else {
                val groundColor = lerp(nightTone(Color(0xFF122233)), dayTone(Color(0xFF6E381E)), t)
                drawPath(groundPath, color = groundColor)
            }

            // 7. Vehicle(s) smoothly driving in from the right edge and calming to a parked stop
            val motoP = motoDriveProgress.value.coerceIn(0f, 1f)

            if (vehicleType.includesCar) {
                val carParkXFraction = if (vehicleType == VehicleType.BOTH) 0.56f else 0.63f
                val currentCarX = w * (1.15f - (1.15f - carParkXFraction) * driveP)
                val currentCarY = h * (0.675f - 0.015f * driveP)
                // Subtle, natural suspension pitch as the car gently brakes and settles at rest
                val brakeSettlePitch = -0.75f * sin(driveP * PI.toFloat()) * (1f - driveP * 0.35f)
                val wheelRotationDegrees = -(1f - driveP) * 640f

                drawSmall3dCarSmooth(
                    carX = currentCarX,
                    carY = currentCarY,
                    dayProgress = t,
                    pitchDegrees = brakeSettlePitch,
                    wheelRotationDegrees = wheelRotationDegrees,
                    dynamicArtworkEnabled = dynamicArtworkEnabled,
                    nightHue = nightTargetHue,
                    dayHue = carAccentHue,
                    targetSat = dynPrimarySat,
                    is3dShaded = is3dHueShift
                )
            }

            if (vehicleType.includesMotorcycle && (vehicleType == VehicleType.MOTORCYCLE || motoP > 0.001f)) {
                val motoParkXFraction = if (vehicleType == VehicleType.BOTH) 0.725f else 0.63f
                val currentMotoX = w * (1.15f - (1.15f - motoParkXFraction) * motoP)
                val currentMotoY = h * ((if (vehicleType == VehicleType.BOTH) 0.682f else 0.675f) - 0.015f * motoP)
                // Same smooth braking physics with realistic motorcycle front-fork dive & settle
                val motoBrakePitch = -1.65f * sin(motoP * PI.toFloat()) * (1f - motoP * 0.35f)
                val motoWheelRotationDegrees = -(1f - motoP) * 720f

                drawSmall3dMotorcycleWithRider(
                    motoX = currentMotoX,
                    motoY = currentMotoY,
                    dayProgress = t,
                    pitchDegrees = motoBrakePitch,
                    wheelRotationDegrees = motoWheelRotationDegrees,
                    dynamicArtworkEnabled = dynamicArtworkEnabled,
                    nightHue = nightTargetHue,
                    dayHue = carAccentHue,
                    targetSat = dynPrimarySat,
                    is3dShaded = is3dHueShift
                )
            }

            // 8. Smaller Floating Scalloped Badge positioned further to the left side
            val badgeCx = w * 0.145f
            val badgeCy = h * 0.34f
            val badgeRadius = h * 0.185f
            val badgeFillColor = lerp(
                nightTone(Color(0xFF436E92), minS = 0.28f, maxS = if (is3dHueShift) 0.78f else 0.62f),
                dayTone(Color(0xFFC7784E), minS = 0.32f, maxS = if (is3dHueShift) 0.82f else 0.68f),
                t
            )
            val badgeIconTint = lerp(
                nightTone(Color(0xFFF0F6FC), minS = 0.12f, maxS = 0.35f),
                dayTone(Color(0xFFFFF8F0), minS = 0.15f, maxS = 0.40f),
                t
            )

            rotate(degrees = badgeRotation, pivot = Offset(badgeCx, badgeCy)) {
                val sealPath = buildSmoothSealPath(badgeCx, badgeCy, badgeRadius, 12)
                if (is3dHueShift) {
                    val badgeTop = lerp(
                        nightTone(Color(0xFF436E92), minS = 0.32f, maxS = 0.80f, lDelta = 0.06f),
                        dayTone(Color(0xFFC7784E), minS = 0.36f, maxS = 0.84f, lDelta = 0.06f),
                        t
                    )
                    val badgeBot = lerp(
                        nightTone(Color(0xFF436E92), minS = 0.32f, maxS = 0.80f, lDelta = -0.06f),
                        dayTone(Color(0xFFC7784E), minS = 0.36f, maxS = 0.84f, lDelta = -0.06f),
                        t
                    )
                    drawPath(
                        path = sealPath,
                        brush = Brush.linearGradient(
                            colors = listOf(badgeTop, badgeFillColor, badgeBot),
                            start = Offset(badgeCx - badgeRadius * 0.75f, badgeCy - badgeRadius * 0.75f),
                            end = Offset(badgeCx + badgeRadius * 0.75f, badgeCy + badgeRadius * 0.75f)
                        ),
                        style = Fill
                    )
                } else {
                    drawPath(sealPath, color = badgeFillColor, style = Fill)
                }
            }

            // 9. Clean, Geometrically Exact Bluetooth Icon with Breeze Lines inside the smaller Badge
            drawBadgeBluetoothWithSignalWaves(
                cx = badgeCx,
                cy = badgeCy,
                radius = badgeRadius * 0.62f,
                tint = badgeIconTint
            )

            // 10. Optional Fade-In / Fade-Out Black-to-White Transition Veil
            if (fadeTransitionEnabled && rawT > 0.001f && rawT < 0.999f) {
                val veilBlend = ((rawT - 0.18f) / 0.64f).coerceIn(0f, 1f).let { s -> s * s * (3f - 2f * s) }
                val veilColor = lerp(Color.Black, Color.White, veilBlend)
                val veilAlpha = if (rawT < 0.5f) {
                    val u = (rawT / 0.46f).coerceIn(0f, 1f)
                    u * u * (3f - 2f * u)
                } else {
                    val u = ((rawT - 0.54f) / 0.46f).coerceIn(0f, 1f)
                    1f - u * u * (3f - 2f * u)
                }
                drawRect(color = veilColor.copy(alpha = veilAlpha))
            }
        }

        if (bottomOverlay != null) {
            bottomOverlay()
        }
    }
}

/**
 * Builds a smooth 12-lobed scalloped seal path using polar cosine wave modulation.
 */
private fun buildSmoothSealPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    lobes: Int
): Path {
    val path = Path()
    val steps = 360
    val amplitude = baseRadius * 0.11f
    val twoPi = (2.0 * Math.PI).toFloat()

    for (i in 0 until steps) {
        val theta = i * (twoPi / steps)
        val r = baseRadius + amplitude * cos(lobes * theta)
        val px = cx + r * cos(theta)
        val py = cy + r * sin(theta)
        if (i == 0) {
            path.moveTo(px, py)
        } else {
            path.lineTo(px, py)
        }
    }
    path.close()
    return path
}

/**
 * Draws a layered flat-vector pine tree silhouette at [x], rooted at [groundY].
 */
private fun DrawScope.drawPineTree(
    x: Float,
    groundY: Float,
    treeHeight: Float,
    foliageColor: Color,
    trunkColor: Color,
    is3dShaded: Boolean = false
) {
    val halfWidth = treeHeight * 0.34f
    val topY = groundY - treeHeight

    // Trunk
    val trunkW = halfWidth * 0.22f
    val trunkH = treeHeight * 0.20f
    drawRect(
        color = trunkColor,
        topLeft = Offset(x - trunkW / 2f, groundY - trunkH),
        size = Size(trunkW, trunkH)
    )

    val foliageHighlight = lerp(foliageColor, Color.White, 0.08f)
    val foliageShadow = lerp(foliageColor, Color.Black, 0.14f)

    // Tier 1 (Top)
    val tier1 = Path().apply {
        moveTo(x, topY)
        lineTo(x - halfWidth * 0.62f, topY + treeHeight * 0.34f)
        lineTo(x + halfWidth * 0.62f, topY + treeHeight * 0.34f)
        close()
    }
    if (is3dShaded) {
        drawPath(
            path = tier1,
            brush = Brush.verticalGradient(
                colors = listOf(foliageHighlight, foliageColor, foliageShadow),
                startY = topY,
                endY = topY + treeHeight * 0.34f
            )
        )
    } else {
        drawPath(tier1, color = foliageColor)
    }

    // Tier 2 (Middle)
    val tier2 = Path().apply {
        moveTo(x, topY + treeHeight * 0.20f)
        lineTo(x - halfWidth * 0.84f, topY + treeHeight * 0.58f)
        lineTo(x + halfWidth * 0.84f, topY + treeHeight * 0.58f)
        close()
    }
    if (is3dShaded) {
        drawPath(
            path = tier2,
            brush = Brush.verticalGradient(
                colors = listOf(foliageHighlight, foliageColor, foliageShadow),
                startY = topY + treeHeight * 0.20f,
                endY = topY + treeHeight * 0.58f
            )
        )
    } else {
        drawPath(tier2, color = foliageColor)
    }

    // Tier 3 (Bottom)
    val tier3 = Path().apply {
        moveTo(x, topY + treeHeight * 0.42f)
        lineTo(x - halfWidth, groundY - trunkH * 0.7f)
        lineTo(x + halfWidth, groundY - trunkH * 0.7f)
        close()
    }
    if (is3dShaded) {
        drawPath(
            path = tier3,
            brush = Brush.verticalGradient(
                colors = listOf(foliageHighlight, foliageColor, foliageShadow),
                startY = topY + treeHeight * 0.42f,
                endY = groundY - trunkH * 0.7f
            )
        )
    } else {
        drawPath(tier3, color = foliageColor)
    }
}

/**
 * Draws a small 3D-styled car matching the flat landscape artwork, sitting just right and below
 * the central bigger tree, smoothly interpolating colors, headlight glow, and gentle parking kinematics.
 */
private fun DrawScope.drawSmall3dCarSmooth(
    carX: Float,
    carY: Float,
    dayProgress: Float,
    pitchDegrees: Float = 0f,
    wheelRotationDegrees: Float = 0f,
    dynamicArtworkEnabled: Boolean = false,
    nightHue: Float = 207f,
    dayHue: Float = 16f,
    targetSat: Float = 0.55f,
    is3dShaded: Boolean = false
) {
    val w = size.width * 0.095f
    val h = w * 0.44f
    val t = dayProgress.coerceIn(0f, 1f)
    val headlightIntensity = (1f - t).coerceIn(0f, 1f)

    fun carNight(c: Color, minS: Float = 0.25f, maxS: Float = if (is3dShaded) 0.78f else 0.62f, lDelta: Float = 0f): Color =
        harmonizeSceneColor(
            c,
            referenceHue = 207f,
            targetHue = nightHue,
            targetSaturation = targetSat,
            minSat = minS,
            maxSat = maxS,
            lightnessDelta = lDelta,
            dynamicEnabled = dynamicArtworkEnabled
        )

    fun carDay(c: Color, minS: Float = 0.28f, maxS: Float = if (is3dShaded) 0.84f else 0.72f, lDelta: Float = 0f): Color =
        harmonizeSceneColor(
            c,
            referenceHue = 16f,
            targetHue = dayHue,
            targetSaturation = targetSat,
            minSat = minS,
            maxSat = maxS,
            lightnessDelta = lDelta,
            dynamicEnabled = dynamicArtworkEnabled
        )

    // Soft ground shadow under car
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.28f),
        topLeft = Offset(carX - w * 0.54f, carY - h * 0.08f),
        size = Size(w * 1.08f, h * 0.22f),
        cornerRadius = CornerRadius(h * 0.12f, h * 0.12f)
    )

    // 3D Car colors smoothly interpolating between Night and Daytime
    val bodySideColor = lerp(carNight(Color(0xFF284E6E)), carDay(Color(0xFFD96B43)), t)
    val bodyFrontColor = lerp(carNight(Color(0xFF35648A)), carDay(Color(0xFFE8825A)), t)
    val roofColor = lerp(carNight(Color(0xFF467CA6)), carDay(Color(0xFFF29B76)), t)
    val windowColor = lerp(carNight(Color(0xFF15293B), minS = 0.20f, maxS = 0.48f), carDay(Color(0xFF3E2723), minS = 0.20f, maxS = 0.45f), t)
    val wheelColor = lerp(carNight(Color(0xFF0B1520), minS = 0.15f, maxS = 0.35f), carDay(Color(0xFF261710), minS = 0.15f, maxS = 0.35f), t)
    val rimColor = lerp(carNight(Color(0xFF567E9E), minS = 0.20f, maxS = 0.50f), carDay(Color(0xFFC29B82), minS = 0.20f, maxS = 0.50f), t)

    val wheelRadius = h * 0.23f

    // 1. Far-side front-left wheel (tucked slightly behind for 3D perspective)
    drawCircle(
        color = wheelColor,
        radius = wheelRadius * 0.9f,
        center = Offset(carX - w * 0.34f, carY - wheelRadius * 0.65f)
    )

    // Apply subtle suspension pitch to the car body while braking/settling
    rotate(degrees = pitchDegrees, pivot = Offset(carX, carY - wheelRadius * 0.55f)) {
        // 2. 3D Front Hood / Grille Bumper Plane (facing slightly left-forward)
        val frontFacePath = Path().apply {
            moveTo(carX - w * 0.50f, carY - h * 0.15f)
            lineTo(carX - w * 0.50f, carY - h * 0.52f)
            lineTo(carX - w * 0.18f, carY - h * 0.56f)
            lineTo(carX - w * 0.18f, carY - h * 0.12f)
            close()
        }
        if (is3dShaded) {
            val frontTop = lerp(carNight(Color(0xFF35648A), lDelta = 0.06f), carDay(Color(0xFFE8825A), lDelta = 0.06f), t)
            val frontBot = lerp(carNight(Color(0xFF35648A), lDelta = -0.06f), carDay(Color(0xFFE8825A), lDelta = -0.06f), t)
            drawPath(
                path = frontFacePath,
                brush = Brush.verticalGradient(
                    colors = listOf(frontTop, bodyFrontColor, frontBot),
                    startY = carY - h * 0.56f,
                    endY = carY - h * 0.12f
                )
            )
        } else {
            drawPath(frontFacePath, color = bodyFrontColor)
        }

        // 3. 3D Side Body Panel
        val sideBodyPath = Path().apply {
            moveTo(carX - w * 0.20f, carY - h * 0.12f)
            lineTo(carX - w * 0.20f, carY - h * 0.56f)
            lineTo(carX + w * 0.48f, carY - h * 0.54f)
            lineTo(carX + w * 0.50f, carY - h * 0.14f)
            close()
        }
        if (is3dShaded) {
            val sideTop = lerp(carNight(Color(0xFF284E6E), lDelta = 0.06f), carDay(Color(0xFFD96B43), lDelta = 0.06f), t)
            val sideBot = lerp(carNight(Color(0xFF284E6E), lDelta = -0.06f), carDay(Color(0xFFD96B43), lDelta = -0.06f), t)
            drawPath(
                path = sideBodyPath,
                brush = Brush.verticalGradient(
                    colors = listOf(sideTop, bodySideColor, sideBot),
                    startY = carY - h * 0.56f,
                    endY = carY - h * 0.12f
                )
            )
        } else {
            drawPath(sideBodyPath, color = bodySideColor)
        }

        // 4. 3D Cabin / Greenhouse Roof
        val cabinPath = Path().apply {
            moveTo(carX - w * 0.26f, carY - h * 0.54f)
            lineTo(carX - w * 0.10f, carY - h * 0.95f)
            lineTo(carX + w * 0.32f, carY - h * 0.93f)
            lineTo(carX + w * 0.42f, carY - h * 0.53f)
            close()
        }
        if (is3dShaded) {
            val roofTop = lerp(carNight(Color(0xFF467CA6), lDelta = 0.06f), carDay(Color(0xFFF29B76), lDelta = 0.06f), t)
            val roofBot = lerp(carNight(Color(0xFF467CA6), lDelta = -0.05f), carDay(Color(0xFFF29B76), lDelta = -0.05f), t)
            drawPath(
                path = cabinPath,
                brush = Brush.verticalGradient(
                    colors = listOf(roofTop, roofColor, roofBot),
                    startY = carY - h * 0.95f,
                    endY = carY - h * 0.53f
                )
            )
        } else {
            drawPath(cabinPath, color = roofColor)
        }

        // 5. Windshield & Side Windows (3D split)
        val windshieldPath = Path().apply {
            moveTo(carX - w * 0.22f, carY - h * 0.56f)
            lineTo(carX - w * 0.09f, carY - h * 0.88f)
            lineTo(carX + w * 0.04f, carY - h * 0.88f)
            lineTo(carX - w * 0.06f, carY - h * 0.56f)
            close()
        }
        drawPath(windshieldPath, color = windowColor)

        val sideWindowPath = Path().apply {
            moveTo(carX - w * 0.01f, carY - h * 0.56f)
            lineTo(carX + w * 0.08f, carY - h * 0.87f)
            lineTo(carX + w * 0.28f, carY - h * 0.86f)
            lineTo(carX + w * 0.35f, carY - h * 0.55f)
            close()
        }
        drawPath(sideWindowPath, color = windowColor)

        // 7. Headlights on the 3D front face (smoothly fade on in dark mode, off in daytime, NO beams)
        val hlRadius = h * 0.11f
        val leftHlCenter = Offset(carX - w * 0.44f, carY - h * 0.36f)
        val rightHlCenter = Offset(carX - w * 0.27f, carY - h * 0.34f)

        // Unlit lamp base
        drawCircle(
            color = Color(0xFF5A6875),
            radius = hlRadius * 0.88f,
            center = leftHlCenter
        )
        drawCircle(
            color = Color(0xFF5A6875),
            radius = hlRadius * 0.88f,
            center = rightHlCenter
        )

        if (headlightIntensity > 0.01f) {
            // Subtle local halo around the bulb only (no light beams)
            drawCircle(
                color = Color(0xFFFFEA79).copy(alpha = 0.38f * headlightIntensity),
                radius = hlRadius * 1.65f,
                center = leftHlCenter
            )
            drawCircle(
                color = Color(0xFFFFEA79).copy(alpha = 0.38f * headlightIntensity),
                radius = hlRadius * 1.65f,
                center = rightHlCenter
            )
            // Crisp warm yellow lamp circles
            drawCircle(
                color = Color(0xFFFFDF4D).copy(alpha = headlightIntensity),
                radius = hlRadius,
                center = leftHlCenter
            )
            drawCircle(
                color = Color(0xFFFFDF4D).copy(alpha = headlightIntensity),
                radius = hlRadius,
                center = rightHlCenter
            )
        }
    }

    // 6. Foreground Wheels (Front-right & Rear-right) with subtle rolling rotation
    val frontWheelCenter = Offset(carX - w * 0.16f, carY - wheelRadius * 0.55f)
    val rearWheelCenter = Offset(carX + w * 0.30f, carY - wheelRadius * 0.55f)

    listOf(frontWheelCenter, rearWheelCenter).forEach { wheelCenter ->
        drawCircle(color = wheelColor, radius = wheelRadius, center = wheelCenter)
        drawCircle(color = rimColor, radius = wheelRadius * 0.46f, center = wheelCenter)
        rotate(degrees = wheelRotationDegrees, pivot = wheelCenter) {
            drawLine(
                color = wheelColor.copy(alpha = 0.55f),
                start = Offset(wheelCenter.x - wheelRadius * 0.38f, wheelCenter.y),
                end = Offset(wheelCenter.x + wheelRadius * 0.38f, wheelCenter.y),
                strokeWidth = 1.2f
            )
            drawLine(
                color = wheelColor.copy(alpha = 0.55f),
                start = Offset(wheelCenter.x, wheelCenter.y - wheelRadius * 0.38f),
                end = Offset(wheelCenter.x, wheelCenter.y + wheelRadius * 0.38f),
                strokeWidth = 1.2f
            )
        }
    }
}

/**
 * Draws a small 3D-styled motorcycle with a realistic seated rider matching the exact artwork style,
 * proportions, day/night dynamic color harmonization, headlight glow, and braking kinematics of the car.
 */
private fun DrawScope.drawSmall3dMotorcycleWithRider(
    motoX: Float,
    motoY: Float,
    dayProgress: Float,
    pitchDegrees: Float = 0f,
    wheelRotationDegrees: Float = 0f,
    dynamicArtworkEnabled: Boolean = false,
    nightHue: Float = 207f,
    dayHue: Float = 16f,
    targetSat: Float = 0.55f,
    is3dShaded: Boolean = false
) {
    // Same visual footprint as the car (car is 0.095w x 0.0418w)
    val w = size.width * 0.092f
    val h = w * 0.50f
    val t = dayProgress.coerceIn(0f, 1f)
    val headlightIntensity = (1f - t).coerceIn(0f, 1f)

    fun motoNight(c: Color, minS: Float = 0.25f, maxS: Float = if (is3dShaded) 0.78f else 0.62f, lDelta: Float = 0f): Color =
        harmonizeSceneColor(
            c,
            referenceHue = 207f,
            targetHue = nightHue,
            targetSaturation = targetSat,
            minSat = minS,
            maxSat = maxS,
            lightnessDelta = lDelta,
            dynamicEnabled = dynamicArtworkEnabled
        )

    fun motoDay(c: Color, minS: Float = 0.28f, maxS: Float = if (is3dShaded) 0.84f else 0.72f, lDelta: Float = 0f): Color =
        harmonizeSceneColor(
            c,
            referenceHue = 16f,
            targetHue = dayHue,
            targetSaturation = targetSat,
            minSat = minS,
            maxSat = maxS,
            lightnessDelta = lDelta,
            dynamicEnabled = dynamicArtworkEnabled
        )

    // Exact same paint palette as the car in CarBluetoothArtworkBanner
    val bodySideColor = lerp(motoNight(Color(0xFF284E6E)), motoDay(Color(0xFFD96B43)), t)
    val bodyFrontColor = lerp(motoNight(Color(0xFF35648A)), motoDay(Color(0xFFE8825A)), t)
    val highlightColor = lerp(motoNight(Color(0xFF467CA6)), motoDay(Color(0xFFF29B76)), t)
    val darkFrameColor = lerp(motoNight(Color(0xFF15293B), minS = 0.20f, maxS = 0.48f), motoDay(Color(0xFF3E2723), minS = 0.20f, maxS = 0.45f), t)
    val wheelColor = lerp(motoNight(Color(0xFF0B1520), minS = 0.15f, maxS = 0.35f), motoDay(Color(0xFF261710), minS = 0.15f, maxS = 0.35f), t)
    val rimColor = lerp(motoNight(Color(0xFF567E9E), minS = 0.20f, maxS = 0.50f), motoDay(Color(0xFFC29B82), minS = 0.20f, maxS = 0.50f), t)
    val riderJacketColor = lerp(darkFrameColor, bodySideColor, 0.34f)
    val riderJacketHighlight = lerp(bodyFrontColor, Color.White, 0.14f)
    val riderPantsColor = lerp(wheelColor, darkFrameColor, 0.55f)
    val visorColor = lerp(Color(0xFF0B131E), Color(0xFF231712), t)

    val wheelRadius = h * 0.25f
    val frontWheelCenter = Offset(motoX - w * 0.33f, motoY - wheelRadius * 0.85f)
    val rearWheelCenter = Offset(motoX + w * 0.32f, motoY - wheelRadius * 0.85f)

    // 1. Soft ground shadow beneath the motorcycle
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.28f),
        topLeft = Offset(motoX - w * 0.52f, motoY - h * 0.08f),
        size = Size(w * 1.04f, h * 0.20f),
        cornerRadius = CornerRadius(h * 0.10f, h * 0.10f)
    )

    // 2. Spinning Front & Rear Tires with Metallic Rims, Rotors & Spokes
    listOf(frontWheelCenter, rearWheelCenter).forEach { wheelCenter ->
        drawCircle(color = wheelColor, radius = wheelRadius, center = wheelCenter)
        drawCircle(color = rimColor, radius = wheelRadius * 0.56f, center = wheelCenter)
        drawCircle(color = darkFrameColor, radius = wheelRadius * 0.32f, center = wheelCenter)
        rotate(degrees = wheelRotationDegrees, pivot = wheelCenter) {
            for (angle in listOf(0f, 60f, 120f)) {
                val rad = Math.toRadians(angle.toDouble()).toFloat()
                val dx = cos(rad) * wheelRadius * 0.52f
                val dy = sin(rad) * wheelRadius * 0.52f
                drawLine(
                    color = wheelColor.copy(alpha = 0.65f),
                    start = Offset(wheelCenter.x - dx, wheelCenter.y - dy),
                    end = Offset(wheelCenter.x + dx, wheelCenter.y + dy),
                    strokeWidth = 1.25f
                )
            }
        }
        drawCircle(color = rimColor, radius = wheelRadius * 0.14f, center = wheelCenter)
    }

    // 3. Motorcycle Chassis, Fairings, Engine & Realistic Seated Rider (pitched gently on braking)
    rotate(degrees = pitchDegrees, pivot = Offset(motoX - w * 0.04f, motoY - wheelRadius * 0.85f)) {
        // Rear swingarm connecting engine pivot to rear axle
        drawLine(
            color = rimColor,
            start = Offset(motoX + w * 0.06f, motoY - h * 0.27f),
            end = rearWheelCenter,
            strokeWidth = h * 0.085f,
            cap = StrokeCap.Round
        )

        // Engine casing & cylinder block between wheels
        val enginePath = Path().apply {
            moveTo(motoX - w * 0.13f, motoY - h * 0.52f)
            lineTo(motoX + w * 0.12f, motoY - h * 0.52f)
            lineTo(motoX + w * 0.14f, motoY - h * 0.21f)
            lineTo(motoX - w * 0.10f, motoY - h * 0.21f)
            close()
        }
        drawPath(enginePath, color = darkFrameColor)
        drawCircle(
            color = rimColor.copy(alpha = 0.72f),
            radius = h * 0.095f,
            center = Offset(motoX + w * 0.02f, motoY - h * 0.30f)
        )

        // Swept-up sport exhaust muffler on the right side
        val exhaustPath = Path().apply {
            moveTo(motoX - w * 0.02f, motoY - h * 0.24f)
            lineTo(motoX + w * 0.14f, motoY - h * 0.24f)
            lineTo(motoX + w * 0.39f, motoY - h * 0.42f)
            lineTo(motoX + w * 0.41f, motoY - h * 0.34f)
            lineTo(motoX + w * 0.16f, motoY - h * 0.18f)
            lineTo(motoX - w * 0.02f, motoY - h * 0.19f)
            close()
        }
        drawPath(exhaustPath, color = rimColor)

        // Telescopic front fork tubes (angled from headstock to front axle)
        val headstockPos = Offset(motoX - w * 0.17f, motoY - h * 0.70f)
        drawLine(
            color = rimColor,
            start = headstockPos,
            end = frontWheelCenter,
            strokeWidth = h * 0.09f,
            cap = StrokeCap.Round
        )

        // Front mudguard fender arching over front wheel
        val frontFenderPath = Path().apply {
            moveTo(frontWheelCenter.x - wheelRadius * 0.85f, frontWheelCenter.y - wheelRadius * 0.55f)
            quadraticTo(
                frontWheelCenter.x - wheelRadius * 0.05f, frontWheelCenter.y - wheelRadius * 1.38f,
                frontWheelCenter.x + wheelRadius * 0.78f, frontWheelCenter.y - wheelRadius * 0.72f
            )
            lineTo(frontWheelCenter.x + wheelRadius * 0.58f, frontWheelCenter.y - wheelRadius * 0.50f)
            quadraticTo(
                frontWheelCenter.x - wheelRadius * 0.04f, frontWheelCenter.y - wheelRadius * 1.04f,
                frontWheelCenter.x - wheelRadius * 0.65f, frontWheelCenter.y - wheelRadius * 0.40f
            )
            close()
        }
        drawPath(frontFenderPath, color = bodyFrontColor)

        // Sculpted tail fairing & rear cowl
        val tailCowlPath = Path().apply {
            moveTo(motoX + w * 0.12f, motoY - h * 0.55f)
            lineTo(motoX + w * 0.44f, motoY - h * 0.69f)
            lineTo(motoX + w * 0.48f, motoY - h * 0.60f)
            lineTo(motoX + w * 0.22f, motoY - h * 0.46f)
            close()
        }
        drawPath(tailCowlPath, color = bodySideColor)

        // Sporty sculpted fuel tank & front side fairing (matching car paint & 3D shading)
        val tankFairingPath = Path().apply {
            moveTo(motoX - w * 0.34f, motoY - h * 0.58f)
            quadraticTo(
                motoX - w * 0.25f, motoY - h * 0.78f,
                motoX - w * 0.06f, motoY - h * 0.74f
            )
            quadraticTo(
                motoX + w * 0.08f, motoY - h * 0.72f,
                motoX + w * 0.14f, motoY - h * 0.54f
            )
            lineTo(motoX - w * 0.12f, motoY - h * 0.44f)
            lineTo(motoX - w * 0.27f, motoY - h * 0.45f)
            close()
        }
        if (is3dShaded) {
            val tankTop = lerp(motoNight(Color(0xFF467CA6), lDelta = 0.06f), motoDay(Color(0xFFF29B76), lDelta = 0.06f), t)
            val tankBot = lerp(motoNight(Color(0xFF284E6E), lDelta = -0.05f), motoDay(Color(0xFFD96B43), lDelta = -0.05f), t)
            drawPath(
                path = tankFairingPath,
                brush = Brush.verticalGradient(
                    colors = listOf(tankTop, bodyFrontColor, tankBot),
                    startY = motoY - h * 0.78f,
                    endY = motoY - h * 0.44f
                )
            )
        } else {
            drawPath(tankFairingPath, color = bodyFrontColor)
        }

        // Top fuel tank highlight ridge (exact roofColor accent)
        val tankCrestPath = Path().apply {
            moveTo(motoX - w * 0.23f, motoY - h * 0.69f)
            quadraticTo(
                motoX - w * 0.09f, motoY - h * 0.77f,
                motoX + w * 0.07f, motoY - h * 0.65f
            )
            lineTo(motoX + w * 0.02f, motoY - h * 0.60f)
            quadraticTo(
                motoX - w * 0.10f, motoY - h * 0.69f,
                motoX - w * 0.20f, motoY - h * 0.63f
            )
            close()
        }
        drawPath(tankCrestPath, color = highlightColor)

        // Small tinted sport windscreen at front nose
        val windscreenPath = Path().apply {
            moveTo(motoX - w * 0.28f, motoY - h * 0.70f)
            quadraticTo(
                motoX - w * 0.22f, motoY - h * 0.85f,
                motoX - w * 0.15f, motoY - h * 0.83f
            )
            lineTo(motoX - w * 0.19f, motoY - h * 0.68f)
            close()
        }
        drawPath(windscreenPath, color = darkFrameColor)

        // Rider seat saddle
        val seatPath = Path().apply {
            moveTo(motoX + w * 0.04f, motoY - h * 0.57f)
            quadraticTo(
                motoX + w * 0.18f, motoY - h * 0.54f,
                motoX + w * 0.34f, motoY - h * 0.64f
            )
            lineTo(motoX + w * 0.30f, motoY - h * 0.55f)
            lineTo(motoX + w * 0.06f, motoY - h * 0.50f)
            close()
        }
        drawPath(seatPath, color = wheelColor)

        // Handlebar clip-on
        val gripPos = Offset(motoX - w * 0.11f, motoY - h * 0.75f)
        drawLine(
            color = rimColor,
            start = Offset(motoX - w * 0.18f, motoY - h * 0.72f),
            end = gripPos,
            strokeWidth = h * 0.065f,
            cap = StrokeCap.Round
        )

        // Front Headlight (identical dark/day glow behavior as car headlights)
        val hlRadius = h * 0.095f
        val hlCenter = Offset(motoX - w * 0.32f, motoY - h * 0.61f)
        drawCircle(color = Color(0xFF5A6875), radius = hlRadius * 0.88f, center = hlCenter)
        if (headlightIntensity > 0.01f) {
            drawCircle(
                color = Color(0xFFFFEA79).copy(alpha = 0.40f * headlightIntensity),
                radius = hlRadius * 1.75f,
                center = hlCenter
            )
            drawCircle(
                color = Color(0xFFFFDF4D).copy(alpha = headlightIntensity),
                radius = hlRadius,
                center = hlCenter
            )
        }

        // === REALISTIC SEATED MOTORCYCLE RIDER (facing left, natural sport-street tuck) ===
        val hipPos = Offset(motoX + w * 0.16f, motoY - h * 0.62f)
        val kneePos = Offset(motoX - w * 0.01f, motoY - h * 0.51f)
        val footPos = Offset(motoX + w * 0.08f, motoY - h * 0.28f)
        val shoulderPos = Offset(motoX + w * 0.04f, motoY - h * 0.92f)
        val elbowPos = Offset(motoX - w * 0.01f, motoY - h * 0.76f)
        val headCenter = Offset(motoX - w * 0.04f, motoY - h * 1.07f)

        // Rider thigh & shin (riding pants)
        drawLine(
            color = riderPantsColor,
            start = hipPos,
            end = kneePos,
            strokeWidth = h * 0.17f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = riderPantsColor,
            start = kneePos,
            end = footPos,
            strokeWidth = h * 0.13f,
            cap = StrokeCap.Round
        )
        // Riding boot planted cleanly on footpeg
        val bootPath = Path().apply {
            moveTo(footPos.x - w * 0.05f, footPos.y + h * 0.04f)
            lineTo(footPos.x + w * 0.06f, footPos.y + h * 0.04f)
            lineTo(footPos.x + w * 0.04f, footPos.y - h * 0.06f)
            lineTo(footPos.x - w * 0.04f, footPos.y - h * 0.03f)
            close()
        }
        drawPath(bootPath, color = wheelColor)

        // Rider leaning torso / sculpted leather-style riding jacket
        val torsoPath = Path().apply {
            moveTo(hipPos.x - w * 0.06f, hipPos.y + h * 0.02f)
            quadraticTo(
                motoX + w * 0.02f, motoY - h * 0.77f,
                shoulderPos.x - w * 0.06f, shoulderPos.y - h * 0.01f
            )
            quadraticTo(
                shoulderPos.x + w * 0.06f, shoulderPos.y - h * 0.05f,
                shoulderPos.x + w * 0.11f, shoulderPos.y + h * 0.06f
            )
            quadraticTo(
                motoX + w * 0.21f, motoY - h * 0.76f,
                hipPos.x + w * 0.07f, hipPos.y - h * 0.01f
            )
            close()
        }
        drawPath(torsoPath, color = riderJacketColor)

        // Crisp jacket shoulder & back contour highlight
        drawLine(
            color = riderJacketHighlight.copy(alpha = 0.55f),
            start = Offset(shoulderPos.x + w * 0.05f, shoulderPos.y + h * 0.02f),
            end = Offset(hipPos.x + w * 0.04f, hipPos.y - h * 0.07f),
            strokeWidth = h * 0.055f,
            cap = StrokeCap.Round
        )

        // Rider upper arm, forearm & gloved hand gripping the handlebar
        drawLine(
            color = riderJacketColor,
            start = shoulderPos,
            end = elbowPos,
            strokeWidth = h * 0.125f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = riderJacketColor,
            start = elbowPos,
            end = gripPos,
            strokeWidth = h * 0.105f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = wheelColor,
            radius = h * 0.062f,
            center = gripPos
        )

        // Full-face aerodynamic motorcycle helmet matching the motorcycle's harmonized paint
        val helmetRx = h * 0.165f
        val helmetRy = h * 0.148f
        drawOval(
            color = highlightColor,
            topLeft = Offset(headCenter.x - helmetRx, headCenter.y - helmetRy),
            size = Size(helmetRx * 2f, helmetRy * 2f)
        )
        // Chin guard extending slightly forward-left
        val chinGuardPath = Path().apply {
            moveTo(headCenter.x - helmetRx * 0.98f, headCenter.y + helmetRy * 0.18f)
            lineTo(headCenter.x - helmetRx * 0.15f, headCenter.y + helmetRy * 0.88f)
            lineTo(headCenter.x + helmetRx * 0.30f, headCenter.y + helmetRy * 0.65f)
            lineTo(headCenter.x - helmetRx * 0.45f, headCenter.y + helmetRy * 0.05f)
            close()
        }
        drawPath(chinGuardPath, color = bodyFrontColor)

        // Dark tinted full-face visor facing left
        val visorPath = Path().apply {
            moveTo(headCenter.x - helmetRx * 0.96f, headCenter.y - helmetRy * 0.15f)
            quadraticTo(
                headCenter.x - helmetRx * 0.55f, headCenter.y - helmetRy * 0.45f,
                headCenter.x - helmetRx * 0.12f, headCenter.y - helmetRy * 0.08f
            )
            lineTo(headCenter.x - helmetRx * 0.25f, headCenter.y + helmetRy * 0.36f)
            quadraticTo(
                headCenter.x - helmetRx * 0.68f, headCenter.y + helmetRy * 0.38f,
                headCenter.x - helmetRx * 0.94f, headCenter.y + helmetRy * 0.14f
            )
            close()
        }
        drawPath(visorPath, color = visorColor)

        // Subtle specular reflection strip across top of helmet
        drawLine(
            color = Color.White.copy(alpha = 0.35f),
            start = Offset(headCenter.x - helmetRx * 0.28f, headCenter.y - helmetRy * 0.62f),
            end = Offset(headCenter.x + helmetRx * 0.38f, headCenter.y - helmetRy * 0.50f),
            strokeWidth = h * 0.036f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Draws a crisp, mathematically symmetric Bluetooth icon with three horizontal breeze lines on the left,
 * matching the exact artistic style of the original moon & breeze badge illustration.
 */
private fun DrawScope.drawBadgeBluetoothWithSignalWaves(
    cx: Float,
    cy: Float,
    radius: Float,
    tint: Color
) {
    val breezeStroke = 2.4.dp.toPx()
    val btStroke = 3.0.dp.toPx()

    // 1. Three horizontal breeze lines on the left (right-aligned, middle line extends further LEFT)
    val breezeRightX = cx - radius * 0.28f
    val shortLen = radius * 0.34f
    val longLen = radius * 0.48f
    val spacing = radius * 0.27f

    // Top wave line
    drawLine(
        color = tint,
        start = Offset(breezeRightX - shortLen, cy - spacing),
        end = Offset(breezeRightX, cy - spacing),
        strokeWidth = breezeStroke,
        cap = StrokeCap.Round
    )

    // Middle wave line (longer to the left, aligned on the right)
    drawLine(
        color = tint,
        start = Offset(breezeRightX - longLen, cy),
        end = Offset(breezeRightX, cy),
        strokeWidth = breezeStroke,
        cap = StrokeCap.Round
    )

    // Bottom wave line
    drawLine(
        color = tint,
        start = Offset(breezeRightX - shortLen, cy + spacing),
        end = Offset(breezeRightX, cy + spacing),
        strokeWidth = breezeStroke,
        cap = StrokeCap.Round
    )

    // 2. Canonical, Geometrically Exact Bluetooth Rune on the right
    val btCx = cx + radius * 0.22f
    val halfH = radius * 0.64f
    val wingW = halfH * 0.54f
    val wingY = halfH * 0.50f
    // Using the exact same scale for X and Y on the left tails guarantees the diagonals
    // intersect the vertical spine at the exact center point (btCx, cy).
    val tailScale = 0.78f

    val btPath = Path().apply {
        // Start at top-left tail
        moveTo(btCx - wingW * tailScale, cy - wingY * tailScale)
        // Diagonal down-right through exact center (btCx, cy) to bottom-right vertex
        lineTo(btCx + wingW, cy + wingY)
        // Close bottom triangle to bottom spine apex
        lineTo(btCx, cy + halfH)
        // Straight up vertical spine through (btCx, cy) to top spine apex
        lineTo(btCx, cy - halfH)
        // Upper-right edge to top-right vertex
        lineTo(btCx + wingW, cy - wingY)
        // Diagonal down-left through exact center (btCx, cy) to bottom-left tail
        lineTo(btCx - wingW * tailScale, cy + wingY * tailScale)
    }

    drawPath(
        path = btPath,
        color = tint,
        style = Stroke(
            width = btStroke,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

/**
 * Unique smooth badge generator for each Bluetooth device on the list.
 * Incorporates all the expressive shape families from the Settings menu and What's New window
 * (wavy flowers, 4-leaf clovers, rounded pentagons, 12-point starburst seals, diamond quatrefoils,
 * rounded arch shields, 8-point soft stars, 10-lobe cookies, rounded hexagons, 5-petal blossoms,
 * 3-lobe trefoils, heptagon waves, and lotus rosettes) with zero rough or sharp edges.
 */
@Composable
fun BluetoothScallopBadge(
    badgeColor: Color,
    icon: ImageVector,
    iconColor: Color,
    modifier: Modifier = Modifier,
    variantIndex: Int = 0,
    badgeSize: Dp = 44.dp
) {
    Box(
        modifier = modifier.size(badgeSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val minDim = min(size.width, size.height)
            val twoPi = (2.0 * PI).toFloat()
            val halfPi = (PI / 2.0).toFloat()

            // 14 distinct smooth shape families from Settings, What's New, and organic harmonics
            val variant = ((variantIndex % 14) + 14) % 14

            val badgePath = when (variant) {
                0 -> {
                    // 6-lobed wavy flower (from Settings & What's New)
                    buildSmoothPolarPath(cx, cy, minDim * 0.45f) { theta ->
                        1f + 0.095f * cos(6f * (theta + halfPi)) - 0.012f * cos(12f * (theta + halfPi))
                    }
                }
                1 -> {
                    // 4-lobed pinched pillow / clover with 4 diagonal lobes (from Settings & What's New)
                    buildSmoothPolarPath(cx, cy, minDim * 0.45f) { theta ->
                        1f - 0.125f * cos(4f * theta) + 0.018f * cos(8f * theta)
                    }
                }
                2 -> {
                    // Rounded Pentagon with smooth quadratic Bezier rounded corners (from Settings & What's New)
                    val r = minDim * 0.51f
                    val vertices = List(5) { i ->
                        val angle = -halfPi + i * (twoPi / 5f)
                        Offset(cx + r * cos(angle), cy + r * sin(angle))
                    }
                    buildSmoothRoundedPolygonPath(vertices, cornerFraction = 0.28f)
                }
                3 -> {
                    // 12-pointed scalloped seal / starburst (from Settings & What's New)
                    buildSmoothPolarPath(cx, cy, minDim * 0.44f) { theta ->
                        1f + 0.120f * cos(12f * (theta + halfPi)) - 0.018f * cos(24f * (theta + halfPi))
                    }
                }
                4 -> {
                    // 4-pointed rounded diamond quatrefoil (from Settings & What's New)
                    buildSmoothPolarPath(cx, cy, minDim * 0.445f) { theta ->
                        1f + 0.125f * cos(4f * theta) - 0.018f * cos(8f * theta)
                    }
                }
                5 -> {
                    // Rounded Arch Shield Dome with smooth Bezier corners (from Settings & What's New)
                    val r = minDim * 0.495f
                    val vertices = listOf(
                        Offset(cx, cy - r * 0.98f),
                        Offset(cx + r * 0.88f, cy - r * 0.32f),
                        Offset(cx + r * 0.96f, cy + r * 0.68f),
                        Offset(cx, cy + r * 0.96f),
                        Offset(cx - r * 0.96f, cy + r * 0.68f),
                        Offset(cx - r * 0.88f, cy - r * 0.32f)
                    )
                    buildSmoothRoundedPolygonPath(vertices, cornerFraction = 0.30f)
                }
                6 -> {
                    // 8-pointed soft rounded star badge (from Settings & What's New)
                    buildSmoothPolarPath(cx, cy, minDim * 0.44f) { theta ->
                        1f + 0.128f * cos(8f * (theta + halfPi)) - 0.020f * cos(16f * (theta + halfPi))
                    }
                }
                7 -> {
                    // 10-lobed soft wavy scalloped cookie (from Settings & What's New)
                    buildSmoothPolarPath(cx, cy, minDim * 0.455f) { theta ->
                        1f + 0.082f * cos(10f * (theta + halfPi)) - 0.010f * cos(20f * (theta + halfPi))
                    }
                }
                8 -> {
                    // Rounded Hexagon with smooth quadratic Bezier corners
                    val r = minDim * 0.50f
                    val vertices = List(6) { i ->
                        val angle = -halfPi + i * (twoPi / 6f)
                        Offset(cx + r * cos(angle), cy + r * sin(angle))
                    }
                    buildSmoothRoundedPolygonPath(vertices, cornerFraction = 0.28f)
                }
                9 -> {
                    // 5-lobed plump sakura blossom flower
                    buildSmoothPolarPath(cx, cy, minDim * 0.445f) { theta ->
                        1f + 0.118f * cos(5f * (theta + halfPi)) - 0.016f * cos(10f * (theta + halfPi))
                    }
                }
                10 -> {
                    // 3-lobed soft rounded trefoil cloud
                    buildSmoothPolarPath(cx, cy, minDim * 0.445f) { theta ->
                        1f + 0.110f * cos(3f * (theta - halfPi)) - 0.016f * cos(6f * (theta - halfPi))
                    }
                }
                11 -> {
                    // 7-lobed organic heptagon flower
                    buildSmoothPolarPath(cx, cy, minDim * 0.45f) { theta ->
                        1f + 0.105f * cos(7f * (theta + halfPi)) - 0.014f * cos(14f * (theta + halfPi))
                    }
                }
                12 -> {
                    // Soft cushion squircle / rounded octagon
                    val r = minDim * 0.495f
                    val vertices = List(8) { i ->
                        val angle = -halfPi + (twoPi / 16f) + i * (twoPi / 8f)
                        Offset(cx + r * cos(angle), cy + r * sin(angle))
                    }
                    buildSmoothRoundedPolygonPath(vertices, cornerFraction = 0.34f)
                }
                else -> {
                    // 9-lobed lotus rosette
                    buildSmoothPolarPath(cx, cy, minDim * 0.45f) { theta ->
                        1f + 0.095f * cos(9f * (theta + halfPi)) - 0.012f * cos(18f * (theta + halfPi))
                    }
                }
            }

            drawPath(path = badgePath, color = badgeColor, style = Fill)
        }

        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(badgeSize * 0.48f)
        )
    }
}

private inline fun buildSmoothPolarPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    steps: Int = 360,
    modulation: (theta: Float) -> Float
): Path {
    val path = Path()
    val twoPi = (2.0 * PI).toFloat()
    for (i in 0 until steps) {
        val theta = i * (twoPi / steps)
        val r = baseRadius * modulation(theta)
        val x = cx + r * cos(theta)
        val y = cy + r * sin(theta)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun buildSmoothRoundedPolygonPath(
    vertices: List<Offset>,
    cornerFraction: Float
): Path {
    val path = Path()
    val n = vertices.size
    if (n < 3) return path

    val frac = cornerFraction.coerceIn(0.08f, 0.45f)
    for (i in 0 until n) {
        val prev = vertices[(i - 1 + n) % n]
        val curr = vertices[i]
        val next = vertices[(i + 1) % n]

        val toPrev = Offset(prev.x - curr.x, prev.y - curr.y)
        val toNext = Offset(next.x - curr.x, next.y - curr.y)
        val lenPrev = sqrt(toPrev.x * toPrev.x + toPrev.y * toPrev.y).coerceAtLeast(1f)
        val lenNext = sqrt(toNext.x * toNext.x + toNext.y * toNext.y).coerceAtLeast(1f)
        val cutDist = min(lenPrev, lenNext) * frac

        val startPt = Offset(
            curr.x + (toPrev.x / lenPrev) * cutDist,
            curr.y + (toPrev.y / lenPrev) * cutDist
        )
        val endPt = Offset(
            curr.x + (toNext.x / lenNext) * cutDist,
            curr.y + (toNext.y / lenNext) * cutDist
        )

        if (i == 0) {
            path.moveTo(startPt.x, startPt.y)
        } else {
            path.lineTo(startPt.x, startPt.y)
        }
        path.quadraticTo(curr.x, curr.y, endPt.x, endPt.y)
    }
    path.close()
    return path
}
