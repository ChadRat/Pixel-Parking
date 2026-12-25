package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.model.VehicleType
import com.example.ui.theme.LocalArtwork3dHueShiftEnabled
import com.example.ui.theme.LocalDynamicArtworkEnabled
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.colorToHsl
import com.example.ui.theme.hslToColor
import com.example.ui.theme.lerpHueDegrees
import com.example.util.HapticHelper
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Ultra-HD (1120x704) Dark-Mode hero banners with exact side-profile cars & minimal motorcycle. */
private val HD_HERO_DARK_DRAWABLES = intArrayOf(
    R.drawable.vehicle_hero_car_0, // Suzuki Swift
    R.drawable.vehicle_hero_car_1, // Simple Hatchback (Minimal Car)
    R.drawable.vehicle_hero_car_2, // Toyota Yaris
    R.drawable.vehicle_hero_car_3, // Mitsubishi Lancer Evo X
    R.drawable.vehicle_hero_car_4, // Mitsubishi Lancer Evo IX
    R.drawable.vehicle_hero_car_5, // Toyota Auris
    R.drawable.vehicle_hero_car_6, // Mitsubishi Colt
    R.drawable.vehicle_hero_car_7, // Toyota Corolla
    R.drawable.vehicle_hero_car_8, // Hyundai i20
    R.drawable.vehicle_hero_car_9  // VW Polo
)

/** Ultra-HD (1120x704) Light-Mode hero banners with exact side-profile cars & minimal motorcycle. */
private val HD_HERO_LIGHT_DRAWABLES = intArrayOf(
    R.drawable.vehicle_hero_car_light_0, // Suzuki Swift
    R.drawable.vehicle_hero_car_light_1, // Simple Hatchback (Minimal Car)
    R.drawable.vehicle_hero_car_light_2, // Toyota Yaris
    R.drawable.vehicle_hero_car_light_3, // Mitsubishi Lancer Evo X
    R.drawable.vehicle_hero_car_light_4, // Mitsubishi Lancer Evo IX
    R.drawable.vehicle_hero_car_light_5, // Toyota Auris
    R.drawable.vehicle_hero_car_light_6, // Mitsubishi Colt
    R.drawable.vehicle_hero_car_light_7, // Toyota Corolla
    R.drawable.vehicle_hero_car_light_8, // Hyundai i20
    R.drawable.vehicle_hero_car_light_9  // VW Polo
)

/** Ultra-HD (1120x704) Dark-Mode hero banners pairing each car with the Honda motorcycle. */
private val HD_HERO_HONDA_DARK_DRAWABLES = intArrayOf(
    R.drawable.vehicle_hero_honda_0, // Suzuki Swift + Honda
    R.drawable.vehicle_hero_car_1,   // Minimal Car always pairs with Minimal Motorcycle
    R.drawable.vehicle_hero_honda_2, // Toyota Yaris + Honda
    R.drawable.vehicle_hero_honda_3, // Mitsubishi Lancer Evo X + Honda
    R.drawable.vehicle_hero_honda_4, // Mitsubishi Lancer Evo IX + Honda
    R.drawable.vehicle_hero_honda_5, // Toyota Auris + Honda
    R.drawable.vehicle_hero_honda_6, // Mitsubishi Colt + Honda
    R.drawable.vehicle_hero_honda_7, // Toyota Corolla + Honda
    R.drawable.vehicle_hero_honda_8, // Hyundai i20 + Honda
    R.drawable.vehicle_hero_honda_9  // VW Polo + Honda
)

/** Ultra-HD (1120x704) Light-Mode hero banners pairing each car with the Honda motorcycle. */
private val HD_HERO_HONDA_LIGHT_DRAWABLES = intArrayOf(
    R.drawable.vehicle_hero_honda_light_0, // Suzuki Swift + Honda
    R.drawable.vehicle_hero_car_light_1,   // Minimal Car always pairs with Minimal Motorcycle
    R.drawable.vehicle_hero_honda_light_2, // Toyota Yaris + Honda
    R.drawable.vehicle_hero_honda_light_3, // Mitsubishi Lancer Evo X + Honda
    R.drawable.vehicle_hero_honda_light_4, // Mitsubishi Lancer Evo IX + Honda
    R.drawable.vehicle_hero_honda_light_5, // Toyota Auris + Honda
    R.drawable.vehicle_hero_honda_light_6, // Mitsubishi Colt + Honda
    R.drawable.vehicle_hero_honda_light_7, // Toyota Corolla + Honda
    R.drawable.vehicle_hero_honda_light_8, // Hyundai i20 + Honda
    R.drawable.vehicle_hero_honda_light_9  // VW Polo + Honda
)

/**
 * 20-step synchronized showcase schedule (two passes of the 10-car order) advancing every 3 seconds:
 * Order: Minimal Car -> Mitsubishi Colt -> Toyota Auris -> Toyota Corolla -> Suzuki Swift ->
 *        Hyundai i20 -> Toyota Yaris -> Mitsubishi Lancer Evo X -> Mitsubishi Lancer Evo IX -> VW Polo.
 * - Opens on Minimal Car + Minimal Motorcycle, followed immediately by Mitsubishi Colt + Honda Motorcycle.
 * - Hyundai i20 appears 6th in line (index 5 in each pass).
 * - Pass 1 strictly alternates Minimal / Honda every 3 seconds across all 10 vehicles.
 * - Pass 2 keeps the exact same car order while showing the alternate motorcycle on non-locked cars.
 * - Minimal Car (index 1) always pairs with the Minimal motorcycle; Mitsubishi Colt (index 6) always pairs
 *   with the Honda motorcycle.
 */
private val SYNC_CYCLE_CAR_INDICES = intArrayOf(
    1, // Step 0  (Minimal) - Minimal Car + Minimal Motorcycle
    6, // Step 1  (Honda)   - Mitsubishi Colt + Honda Motorcycle
    5, // Step 2  (Minimal) - Toyota Auris
    7, // Step 3  (Honda)   - Toyota Corolla
    0, // Step 4  (Minimal) - Suzuki Swift
    8, // Step 5  (Honda)   - Hyundai i20 (6th in line)
    2, // Step 6  (Minimal) - Toyota Yaris
    3, // Step 7  (Honda)   - Mitsubishi Lancer Evo X
    4, // Step 8  (Minimal) - Mitsubishi Lancer Evo IX
    9, // Step 9  (Honda)   - VW Polo
    1, // Step 10 (Minimal) - Minimal Car + Minimal Motorcycle
    6, // Step 11 (Honda)   - Mitsubishi Colt + Honda Motorcycle
    5, // Step 12 (Honda)   - Toyota Auris
    7, // Step 13 (Minimal) - Toyota Corolla
    0, // Step 14 (Honda)   - Suzuki Swift
    8, // Step 15 (Minimal) - Hyundai i20 (6th in line)
    2, // Step 16 (Honda)   - Toyota Yaris
    3, // Step 17 (Minimal) - Mitsubishi Lancer Evo X
    4, // Step 18 (Honda)   - Mitsubishi Lancer Evo IX
    9  // Step 19 (Minimal) - VW Polo
)

private val SYNC_CYCLE_IS_HONDA = booleanArrayOf(
    false, // Step 0  - Minimal Car + Minimal
    true,  // Step 1  - Colt + Honda
    false, // Step 2  - Auris + Minimal
    true,  // Step 3  - Corolla + Honda
    false, // Step 4  - Swift + Minimal
    true,  // Step 5  - Hyundai i20 + Honda
    false, // Step 6  - Yaris + Minimal
    true,  // Step 7  - Evo X + Honda
    false, // Step 8  - Evo IX + Minimal
    true,  // Step 9  - VW Polo + Honda
    false, // Step 10 - Minimal Car + Minimal
    true,  // Step 11 - Colt + Honda
    true,  // Step 12 - Auris + Honda
    false, // Step 13 - Corolla + Minimal
    true,  // Step 14 - Swift + Honda
    false, // Step 15 - Hyundai i20 + Minimal
    true,  // Step 16 - Yaris + Honda
    false, // Step 17 - Evo X + Minimal
    true,  // Step 18 - Evo IX + Honda
    false  // Step 19 - VW Polo + Minimal
)

/** High-resolution (764-1122px) 3/4 transparent cutouts for the Car Choice Card. */
private val HD_CARD_CAR_DRAWABLES = intArrayOf(
    R.drawable.vehicle_card_car_0, // Suzuki Swift
    R.drawable.vehicle_card_car_1, // Simple Hatchback
    R.drawable.vehicle_card_car_2, // Toyota Yaris
    R.drawable.vehicle_card_car_3, // Mitsubishi Lancer Evo X
    R.drawable.vehicle_card_car_4, // Mitsubishi Lancer Evo IX
    R.drawable.vehicle_card_car_5, // Toyota Auris
    R.drawable.vehicle_card_car_6, // Mitsubishi Colt
    R.drawable.vehicle_card_car_7, // Toyota Corolla
    R.drawable.vehicle_card_car_8, // Hyundai i20
    R.drawable.vehicle_card_car_9  // VW Polo
)

/**
 * Exact organic wavy cloud silhouette fitted to the original Vehicle Selection hero banner.
 * Clipped mathematically via cubic Bezier curves at native GPU DPI for silky anti-aliased edges
 * in both Dark Mode and Light Mode, with zero edge roughness.
 */
private val HeroWavyBannerShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(0.245f * w, 0.002f * h)
    // Top-left dome -> gentle center valley
    cubicTo(0.355f * w, 0.002f * h, 0.420f * w, 0.038f * h, 0.500f * w, 0.038f * h)
    // Center valley -> top-right dome
    cubicTo(0.580f * w, 0.038f * h, 0.645f * w, 0.001f * h, 0.755f * w, 0.001f * h)
    // Full rounded right cheek down to mid-right
    cubicTo(0.922f * w, 0.001f * h, 1.000f * w, 0.175f * h, 1.000f * w, 0.425f * h)
    // Right lower cheek tucking cleanly behind the Vehicle Selection pill
    cubicTo(1.000f * w, 0.700f * h, 0.922f * w, 0.868f * h, 0.785f * w, 0.878f * h)
    // Bottom curve hidden behind the pill
    cubicTo(0.620f * w, 0.892f * h, 0.380f * w, 0.892f * h, 0.215f * w, 0.878f * h)
    // Left lower cheek sweeping up to mid-left
    cubicTo(0.078f * w, 0.868f * h, 0.000f * w, 0.700f * h, 0.000f * w, 0.425f * h)
    // Full rounded left cheek back to top-left dome
    cubicTo(0.000f * w, 0.175f * h, 0.078f * w, 0.002f * h, 0.245f * w, 0.002f * h)
    close()
}

private fun harmonizeHeroTone(
    baseColor: Color,
    targetHue: Float,
    targetSat: Float,
    dynamicEnabled: Boolean,
    satWeight: Float = 0.50f
): Color {
    if (!dynamicEnabled || targetSat < 0.06f) return baseColor
    val hsl = colorToHsl(baseColor)
    var hueOffset = (hsl[0] - 225f) % 360f
    if (hueOffset > 180f) hueOffset -= 360f
    if (hueOffset < -180f) hueOffset += 360f
    val newHue = (targetHue + hueOffset * 0.30f + 360f) % 360f
    val newSat = (hsl[1] * (1f - satWeight) + targetSat * satWeight).coerceIn(0.14f, 0.72f)
    return hslToColor(newHue, newSat, hsl[2], baseColor.alpha)
}

/**
 * Light-mode luminance-preserving hue rotation + chroma harmonization [ColorFilter] that mirrors
 * the exact daytime color palette & Material You hue shift of [CarBluetoothArtworkBanner]:
 * - When Dynamic Color Artwork is OFF: shifts the ~217 deg Light Mode base artwork into the BT menu's
 *   warm daytime peach/terracotta palette (24 deg, matching sky #FCE1C5 & warm espresso outlines).
 * - When Dynamic Color Artwork is ON: shifts into `dayTargetHue = lerpHueDegrees(primaryHue, secondaryHue, 0.30f)`
 *   with matching [is3dHueShift] vibrancy, while keeping pure white dashes & stars untouched.
 */
private fun buildLightModeBtMatchedColorFilter(
    colorScheme: ColorScheme,
    dynamicArtworkEnabled: Boolean,
    is3dHueShift: Boolean
): ColorFilter? {
    val primaryHsl = colorToHsl(colorScheme.primary)
    val secondaryHsl = colorToHsl(colorScheme.secondary)
    val dynPrimaryHue = primaryHsl[0]
    val dynPrimarySat = primaryHsl[1].coerceIn(if (is3dHueShift) 0.42f else 0.28f, 0.85f)
    val dynSecondaryHue = if (secondaryHsl[1] > 0.08f) secondaryHsl[0] else dynPrimaryHue

    val targetHue = if (dynamicArtworkEnabled) {
        if (primaryHsl[1] < 0.08f) return null
        lerpHueDegrees(dynPrimaryHue, dynSecondaryHue, 0.30f)
    } else {
        24f
    }

    val satScale = if (!dynamicArtworkEnabled) {
        1.28f
    } else if (is3dHueShift) {
        (1.10f + dynPrimarySat * 0.22f).coerceIn(1.08f, 1.30f)
    } else {
        (1.02f + dynPrimarySat * 0.12f).coerceIn(1.00f, 1.16f)
    }

    val sourceHue = 217f
    val deltaDeg = ((targetHue - sourceHue + 540f) % 360f) - 180f
    if (abs(deltaDeg) < 2f && abs(satScale - 1f) < 0.02f) return null

    val rad = deltaDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()

    val lumR = 0.213f
    val lumG = 0.715f
    val lumB = 0.072f

    // 1. Luminance-preserving RGB hue rotation matrix H
    val h00 = lumR + cosA * (1f - lumR) + sinA * (-lumR)
    val h01 = lumG + cosA * (-lumG) + sinA * (-lumG)
    val h02 = lumB + cosA * (-lumB) + sinA * (1f - lumB)

    val h10 = lumR + cosA * (-lumR) + sinA * 0.143f
    val h11 = lumG + cosA * (1f - lumG) + sinA * 0.140f
    val h12 = lumB + cosA * (-lumB) + sinA * (-0.283f)

    val h20 = lumR + cosA * (-lumR) + sinA * (-(1f - lumR))
    val h21 = lumG + cosA * (-lumG) + sinA * lumG
    val h22 = lumB + cosA * (1f - lumB) + sinA * lumB

    // 2. Luminance-preserving saturation scaling matrix S (keeps pure whites & greys exact)
    val sr = lumR * (1f - satScale)
    val sg = lumG * (1f - satScale)
    val sb = lumB * (1f - satScale)

    val s00 = sr + satScale; val s01 = sg; val s02 = sb
    val s10 = sr; val s11 = sg + satScale; val s12 = sb
    val s20 = sr; val s21 = sg; val s22 = sb + satScale

    // 3. Combined matrix M = S * H
    val m00 = s00 * h00 + s01 * h10 + s02 * h20
    val m01 = s00 * h01 + s01 * h11 + s02 * h21
    val m02 = s00 * h02 + s01 * h12 + s02 * h22

    val m10 = s10 * h00 + s11 * h10 + s12 * h20
    val m11 = s10 * h01 + s11 * h11 + s12 * h21
    val m12 = s10 * h02 + s11 * h12 + s12 * h22

    val m20 = s20 * h00 + s21 * h10 + s22 * h20
    val m21 = s20 * h01 + s21 * h11 + s22 * h21
    val m22 = s20 * h02 + s21 * h12 + s22 * h22

    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                m00, m01, m02, 0f, 0f,
                m10, m11, m12, 0f, 0f,
                m20, m21, m22, 0f, 0f,
                0f,  0f,  0f,  1f, 0f
            )
        )
    )
}

/**
 * Vehicle Type Selection Bottom Sheet.
 * Features the exact wavy hero banner (at 1120x704 HD in both Dark Mode and Light Mode, clipped
 * cleanly at native vector DPI with Material You harmonization), synchronized 3-second car cycling
 * (with tap-to-cycle on the hero banner), HD vehicle choice cards, and automatic saving as soon as
 * the sheet is dismissed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleSelectionSheet(
    initialVehicleType: VehicleType,
    isFirstTimePrompt: Boolean,
    onConfirm: (VehicleType) -> Unit,
    onDismiss: () -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isDark = LocalIsDarkTheme.current
    val dynamicArtworkEnabled = LocalDynamicArtworkEnabled.current
    val is3dHueShift = LocalArtwork3dHueShiftEnabled.current
    val colorScheme = MaterialTheme.colorScheme
    val isGreek = strings.languageSection == "Γλώσσα"
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var carSelected by rememberSaveable(initialVehicleType, isFirstTimePrompt) {
        mutableStateOf(if (isFirstTimePrompt) false else initialVehicleType.includesCar)
    }
    var motorcycleSelected by rememberSaveable(initialVehicleType, isFirstTimePrompt) {
        mutableStateOf(if (isFirstTimePrompt) false else initialVehicleType.includesMotorcycle)
    }

    // Synchronized 3-second showcase cycle keeping Car, Motorcycle, and Hero Banner in exact lockstep.
    // Keyed on cycleStep so manually tapping the hero banner resets the 3-second timer cleanly.
    var cycleStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(cycleStep) {
        delay(3000L)
        cycleStep = (cycleStep + 1) % SYNC_CYCLE_CAR_INDICES.size
    }
    val activeCarIndex = SYNC_CYCLE_CAR_INDICES[cycleStep]
    val isHondaMoto = SYNC_CYCLE_IS_HONDA[cycleStep]

    val hasAnySelection = carSelected || motorcycleSelected
    val smoothEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    // Dark Mode keeps its existing periwinkle/Material You filter; Light Mode mirrors the BT menu's
    // daytime artwork palette (warm terracotta/peach when non-dynamic, primary/secondary dayTargetHue when dynamic).
    val vehicleColorFilter = remember(isDark, colorScheme.primary, colorScheme.secondary, dynamicArtworkEnabled, is3dHueShift) {
        if (isDark) {
            if (dynamicArtworkEnabled) {
                buildVehicleBitmapColorFilter(colorScheme, dynamicArtworkEnabled = true)
            } else {
                null
            }
        } else {
            buildLightModeBtMatchedColorFilter(
                colorScheme = colorScheme,
                dynamicArtworkEnabled = dynamicArtworkEnabled,
                is3dHueShift = is3dHueShift
            )
        }
    }

    val primaryHsl = remember(colorScheme.primary) { colorToHsl(colorScheme.primary) }
    val secondaryHsl = remember(colorScheme.secondary) { colorToHsl(colorScheme.secondary) }
    val lightDayTargetHue = remember(primaryHsl, secondaryHsl, dynamicArtworkEnabled) {
        if (dynamicArtworkEnabled) {
            val secHue = if (secondaryHsl[1] > 0.08f) secondaryHsl[0] else primaryHsl[0]
            lerpHueDegrees(primaryHsl[0], secHue, 0.30f)
        } else {
            24f
        }
    }
    val lightShadowTint = remember(lightDayTargetHue, primaryHsl, dynamicArtworkEnabled) {
        if (dynamicArtworkEnabled) {
            hslToColor(lightDayTargetHue, primaryHsl[1].coerceIn(0.18f, 0.48f), 0.24f, 1f)
        } else {
            Color(0xFF4A2511)
        }
    }
    val lightAccentPrimary = remember(colorScheme.primary, dynamicArtworkEnabled) {
        if (dynamicArtworkEnabled) colorScheme.primary else Color(0xFFB55D35)
    }
    val lightAccentContainer = remember(colorScheme.primaryContainer, dynamicArtworkEnabled) {
        if (dynamicArtworkEnabled) colorScheme.primaryContainer else Color(0xFFFCE1C5)
    }

    val heroPillColor = if (isDark) {
        harmonizeHeroTone(Color(0xFF33416B), primaryHsl[0], primaryHsl[1], dynamicArtworkEnabled)
    } else {
        lightAccentPrimary
    }
    val heroPillTextColor = if (isDark) {
        Color(0xFFE6ECFF)
    } else {
        if (dynamicArtworkEnabled) colorScheme.onPrimary else Color.White
    }

    ModalBottomSheet(
        onDismissRequest = {
            // Auto-save the user's preference immediately on dismiss
            val resolved = when {
                hasAnySelection -> VehicleType.fromSelection(carSelected, motorcycleSelected)
                isFirstTimePrompt -> VehicleType.CAR
                else -> initialVehicleType
            }
            if (resolved != initialVehicleType || isFirstTimePrompt) {
                HapticHelper.performVehicleConfirmHaptic(context)
            } else {
                HapticHelper.performFloorButtonClick(context)
            }
            onConfirm(resolved)
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = if (isDark) colorScheme.surfaceContainer else colorScheme.surfaceContainerLowest,
        scrimColor = Color.Black.copy(alpha = if (isDark) 0.65f else 0.30f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = if (isDark) {
                    colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                } else {
                    colorScheme.onSurfaceVariant.copy(alpha = 0.60f)
                },
                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vehicle_selection_sheet")
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Exact Wavy Hero Banner (1120x704 HD Dark/Light + silky native vector wavy clip)
            val heroInteractionSource = remember { MutableInteractionSource() }
            val isHeroPressed by heroInteractionSource.collectIsPressedAsState()
            val heroScale by animateFloatAsState(
                targetValue = if (isHeroPressed) 0.965f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "vehicle_hero_scale"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.70f)
                    .widthIn(max = 272.dp)
                    .aspectRatio(1120f / 704f)
                    .graphicsLayer {
                        scaleX = heroScale
                        scaleY = heroScale
                    }
                    .testTag("vehicle_hero_banner")
                    .clickable(
                        interactionSource = heroInteractionSource,
                        indication = null,
                        onClick = {
                            HapticHelper.performFloorButtonClick(context)
                            cycleStep = (cycleStep + 1) % SYNC_CYCLE_CAR_INDICES.size
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = cycleStep,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(520, easing = smoothEase)) togetherWith
                            fadeOut(animationSpec = tween(420, easing = smoothEase))
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(HeroWavyBannerShape)
                        .indication(
                            interactionSource = heroInteractionSource,
                            indication = androidx.compose.material3.ripple()
                        ),
                    label = "vehicle_hero_car_cycle"
                ) { step ->
                    val stepCarIdx = SYNC_CYCLE_CAR_INDICES[step]
                    val stepIsHonda = SYNC_CYCLE_IS_HONDA[step]
                    val heroDrawableRes = when {
                        stepIsHonda && isDark -> HD_HERO_HONDA_DARK_DRAWABLES[stepCarIdx]
                        stepIsHonda && !isDark -> HD_HERO_HONDA_LIGHT_DRAWABLES[stepCarIdx]
                        isDark -> HD_HERO_DARK_DRAWABLES[stepCarIdx]
                        else -> HD_HERO_LIGHT_DRAWABLES[stepCarIdx]
                    }
                    Image(
                        painter = painterResource(id = heroDrawableRes),
                        contentDescription = strings.vehicleSelectionPill,
                        contentScale = ContentScale.FillBounds,
                        colorFilter = vehicleColorFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Localized pill overlay sitting flush on the bottom of the wavy hero banner
                Surface(
                    shape = RoundedCornerShape(percent = 50),
                    color = heroPillColor,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.68f)
                        .height(38.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.vehicleSelectionPill,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = heroPillTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 2. Title & Subtitle
            Text(
                text = strings.vehicleSelectionTitle,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = strings.vehicleSelectionSubtitle,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 3. Dual HD Vehicle Selection Cards (Car | Motorcycle) — auto-saved on sheet close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VehicleChoiceCard(
                    title = if (isGreek) "Αυτοκίνητο" else "Car",
                    isSelected = carSelected,
                    isDark = isDark,
                    lightAccentPrimary = lightAccentPrimary,
                    lightAccentContainer = lightAccentContainer,
                    onClick = {
                        val nextState = !carSelected
                        carSelected = nextState
                        if (nextState) {
                            HapticHelper.performSportsCarEngineHaptic(context)
                        } else {
                            HapticHelper.performFloorButtonClick(context)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vehicle_choice_car_card")
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        VehicleCardGroundShadow(
                            isMotorcycle = false,
                            isDark = isDark,
                            shadowTint = if (isDark) {
                                harmonizeHeroTone(
                                    Color(0xFF1F2B52),
                                    primaryHsl[0],
                                    primaryHsl[1],
                                    dynamicArtworkEnabled
                                )
                            } else {
                                lightShadowTint
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        AnimatedContent(
                            targetState = activeCarIndex,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(520, easing = smoothEase)) +
                                    slideInHorizontally(
                                        animationSpec = tween(520, easing = smoothEase),
                                        initialOffsetX = { fullWidth -> (fullWidth * 0.14f).toInt() }
                                    ) +
                                    scaleIn(initialScale = 0.96f, animationSpec = tween(520, easing = smoothEase)))
                                    .togetherWith(
                                        fadeOut(animationSpec = tween(420, easing = smoothEase)) +
                                            slideOutHorizontally(
                                                animationSpec = tween(420, easing = smoothEase),
                                                targetOffsetX = { fullWidth -> -(fullWidth * 0.14f).toInt() }
                                            ) +
                                            scaleOut(targetScale = 0.96f, animationSpec = tween(420, easing = smoothEase))
                                    )
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(0.95f)
                                .fillMaxHeight(0.86f)
                                .padding(bottom = 12.dp),
                            label = "vehicle_card_car_cycle"
                        ) { carIdx ->
                            Image(
                                painter = painterResource(id = HD_CARD_CAR_DRAWABLES[carIdx]),
                                contentDescription = if (isGreek) "Αυτοκίνητο" else "Car",
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomCenter,
                                colorFilter = vehicleColorFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                VehicleChoiceCard(
                    title = if (isGreek) "Μοτοσυκλέτα" else "Motorcycle",
                    isSelected = motorcycleSelected,
                    isDark = isDark,
                    lightAccentPrimary = lightAccentPrimary,
                    lightAccentContainer = lightAccentContainer,
                    onClick = {
                        val nextState = !motorcycleSelected
                        motorcycleSelected = nextState
                        if (nextState) {
                            HapticHelper.performMotorcycleEngineHaptic(context)
                        } else {
                            HapticHelper.performFloorButtonClick(context)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vehicle_choice_moto_card")
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        VehicleCardGroundShadow(
                            isMotorcycle = true,
                            isDark = isDark,
                            shadowTint = if (isDark) {
                                harmonizeHeroTone(
                                    Color(0xFF1F2B52),
                                    primaryHsl[0],
                                    primaryHsl[1],
                                    dynamicArtworkEnabled
                                )
                            } else {
                                lightShadowTint
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        AnimatedContent(
                            targetState = isHondaMoto,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(520, easing = smoothEase)) +
                                    slideInHorizontally(
                                        animationSpec = tween(520, easing = smoothEase),
                                        initialOffsetX = { fullWidth -> (fullWidth * 0.14f).toInt() }
                                    ) +
                                    scaleIn(initialScale = 0.96f, animationSpec = tween(520, easing = smoothEase)))
                                    .togetherWith(
                                        fadeOut(animationSpec = tween(420, easing = smoothEase)) +
                                            slideOutHorizontally(
                                                animationSpec = tween(420, easing = smoothEase),
                                                targetOffsetX = { fullWidth -> -(fullWidth * 0.14f).toInt() }
                                            ) +
                                            scaleOut(targetScale = 0.96f, animationSpec = tween(420, easing = smoothEase))
                                    )
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(0.92f)
                                .fillMaxHeight(0.90f)
                                .padding(bottom = 12.dp),
                            label = "vehicle_card_moto_cycle"
                        ) { showHonda ->
                            Image(
                                painter = painterResource(
                                    id = if (showHonda) R.drawable.vehicle_card_moto_honda else R.drawable.vehicle_card_moto
                                ),
                                contentDescription = if (isGreek) "Μοτοσυκλέτα" else "Motorcycle",
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomCenter,
                                colorFilter = vehicleColorFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pure native Compose vector ground contact shadow for the Car & Motorcycle choice cards.
 * Aligned precisely with Alignment.BottomCenter + 12.dp bottom inset so tires sit flush on shadow.
 */
@Composable
private fun VehicleCardGroundShadow(
    isMotorcycle: Boolean,
    isDark: Boolean,
    shadowTint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val base = if (isDark) Color(0xFF080D1F) else shadowTint
        val outerAlpha = if (isDark) 0.50f else 0.13f
        val innerAlpha = if (isDark) 0.72f else 0.24f
        val tireLineY = h - 12.dp.toPx()

        if (isMotorcycle) {
            val cy = tireLineY - 2.dp.toPx()
            drawOval(
                color = base.copy(alpha = outerAlpha),
                topLeft = Offset(w * 0.13f, cy - h * 0.050f),
                size = Size(w * 0.74f, h * 0.100f)
            )
            drawOval(
                color = base.copy(alpha = innerAlpha),
                topLeft = Offset(w * 0.19f, cy - h * 0.026f),
                size = Size(w * 0.62f, h * 0.052f)
            )
        } else {
            val pivot = Offset(w * 0.50f, tireLineY - 5.dp.toPx())
            rotate(degrees = 2.2f, pivot = pivot) {
                drawOval(
                    color = base.copy(alpha = outerAlpha),
                    topLeft = Offset(pivot.x - w * 0.44f, pivot.y - h * 0.078f),
                    size = Size(w * 0.88f, h * 0.156f)
                )
                drawOval(
                    color = base.copy(alpha = innerAlpha),
                    topLeft = Offset(pivot.x - w * 0.36f, pivot.y - h * 0.044f),
                    size = Size(w * 0.72f, h * 0.088f)
                )
            }
        }
    }
}

@Composable
private fun VehicleChoiceCard(
    title: String,
    isSelected: Boolean,
    isDark: Boolean,
    lightAccentPrimary: Color,
    lightAccentContainer: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artwork: @Composable () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.955f
            isSelected -> 1.015f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "vehicle_card_scale"
    )

    val containerColor by animateColorAsState(
        targetValue = if (isDark) {
            if (isSelected) {
                colorScheme.primaryContainer.copy(alpha = 0.28f)
            } else {
                colorScheme.surfaceContainerHigh
            }
        } else {
            if (isSelected) {
                lerp(colorScheme.surfaceContainerLowest, lightAccentContainer, 0.22f)
            } else {
                lerp(colorScheme.surfaceContainerLowest, colorScheme.surfaceContainerLow, 0.65f)
            }
        },
        animationSpec = tween(durationMillis = 260),
        label = "vehicle_card_bg"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isDark) {
            if (isSelected) {
                colorScheme.primary
            } else {
                colorScheme.outlineVariant.copy(alpha = 0.22f)
            }
        } else {
            if (isSelected) {
                lerp(lightAccentContainer, lightAccentPrimary, 0.62f)
            } else {
                colorScheme.outlineVariant.copy(alpha = 0.42f)
            }
        },
        animationSpec = tween(durationMillis = 240),
        label = "vehicle_card_border"
    )

    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.2.dp else 1.2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "vehicle_card_border_w"
    )

    val shape = RoundedCornerShape(22.dp)

    Surface(
        shape = shape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    contentAlignment = Alignment.Center
                ) {
                    artwork()
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) {
                        if (isDark) colorScheme.primary else lightAccentPrimary
                    } else {
                        colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
