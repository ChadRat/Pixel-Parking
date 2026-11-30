package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalUiScaleFactor = compositionLocalOf { 1f }
val LocalSmoothThemeTransition = compositionLocalOf { true }
val LocalFadeThemeTransition = compositionLocalOf { false }
val LocalDynamicArtworkEnabled = compositionLocalOf { true }
val LocalArtwork3dHueShiftEnabled = compositionLocalOf { true }
val LocalIsDarkTheme = compositionLocalOf { false }

/**
 * Calculates a proportional UI scale factor based on the user's screen dimensions in dp
 * (which accounts for both physical screen size and custom screen DPI / display zoom).
 *
 * Baseline design reference: 411dp short side x 860dp long side.
 * - Shrinks proportionally on compact screens or high-DPI display zoom so elements never overlap.
 * - Expands proportionally on larger screens or low-DPI settings so the UI scales up naturally.
 */
fun calculateResponsiveUiScale(
    screenWidthDp: Int,
    screenHeightDp: Int,
    referenceShortSideDp: Float = 411f,
    referenceLongSideDp: Float = 860f
): Float {
    val w = screenWidthDp.coerceAtLeast(200).toFloat()
    val h = screenHeightDp.coerceAtLeast(320).toFloat()
    val shortSide = minOf(w, h)
    val longSide = maxOf(w, h)

    val shortScale = shortSide / referenceShortSideDp
    val longScale = longSide / referenceLongSideDp

    val rawScale = if (shortScale < 1f || longScale < 1f) {
        minOf(shortScale, longScale)
    } else {
        (shortScale * 0.65f + longScale * 0.35f).coerceAtMost(shortScale)
    }

    return rawScale.coerceIn(0.55f, 1.50f)
}

/**
 * Wraps content (such as main screens, bottom sheets, or dialogs) with adaptive [LocalDensity]
 * so all `.dp` and `.sp` dimensions automatically shrink or grow according to screen size and DPI.
 */
@Composable
fun ProvideAdaptiveDimensions(
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val baseDensity = LocalDensity.current

    val uiScale = remember(configuration.screenWidthDp, configuration.screenHeightDp) {
        calculateResponsiveUiScale(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp
        )
    }

    val adaptiveDensity = remember(baseDensity.density, baseDensity.fontScale, uiScale) {
        Density(
            density = (baseDensity.density * uiScale).coerceAtLeast(0.75f),
            fontScale = baseDensity.fontScale.coerceIn(0.85f, 1.12f)
        )
    }

    CompositionLocalProvider(
        LocalDensity provides adaptiveDensity,
        LocalUiScaleFactor provides uiScale,
        content = content
    )
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

// Google Pixel Material 3 Expressive Light Color Scheme
private val PixelLightColorScheme = lightColorScheme(
    primary = PixelBluePrimary,
    onPrimary = PixelLightSurface,
    primaryContainer = PixelBlueContainerLight,
    onPrimaryContainer = PixelBlueOnContainerLight,
    secondary = PixelTealSecondary,
    onSecondary = PixelLightSurface,
    secondaryContainer = PixelTealContainerLight,
    onSecondaryContainer = PixelTealSecondary,
    tertiary = PixelCoralTertiary,
    onTertiary = PixelLightSurface,
    tertiaryContainer = PixelCoralContainerLight,
    onTertiaryContainer = PixelCoralTertiary,
    background = PixelLightBackground,
    onBackground = PixelTextPrimaryLight,
    surface = PixelLightSurface,
    onSurface = PixelTextPrimaryLight,
    surfaceVariant = PixelLightSurfaceContainer,
    onSurfaceVariant = PixelTextSecondaryLight,
    surfaceContainer = PixelLightSurfaceContainer,
    surfaceContainerHigh = PixelLightSurfaceContainerHigh,
    outline = PixelLightOutline,
    outlineVariant = PixelLightOutlineVariant,
    error = PixelError,
    onError = PixelLightSurface
)

// Google Pixel Material 3 Expressive Dark Color Scheme
private val PixelDarkColorScheme = darkColorScheme(
    primary = PixelBluePrimaryDark,
    onPrimary = PixelBlueOnContainerLight,
    primaryContainer = PixelBlueContainerDark,
    onPrimaryContainer = PixelBlueOnContainerDark,
    secondary = PixelTealSecondaryDark,
    onSecondary = PixelDarkBackground,
    secondaryContainer = PixelTealContainerDark,
    onSecondaryContainer = PixelTealSecondaryDark,
    tertiary = PixelCoralTertiaryDark,
    onTertiary = PixelDarkBackground,
    tertiaryContainer = PixelCoralContainerDark,
    onTertiaryContainer = PixelCoralTertiaryDark,
    background = PixelDarkBackground,
    onBackground = PixelTextPrimaryDark,
    surface = PixelDarkSurface,
    onSurface = PixelTextPrimaryDark,
    surfaceVariant = PixelDarkSurfaceVariant,
    onSurfaceVariant = PixelTextSecondaryDark,
    surfaceContainer = PixelDarkSurfaceContainer,
    surfaceContainerHigh = PixelDarkSurfaceContainerHigh,
    outline = PixelDarkOutline,
    outlineVariant = PixelDarkOutlineVariant,
    error = PixelError,
    onError = PixelDarkBackground
)

/**
 * Creates an OLED Pitch Black variant from any base ColorScheme (including dynamic wallpaper color scheme),
 * keeping all dynamic accent/brand colors intact and purely setting the background and main surfaces to true #000000.
 */
fun ColorScheme.toOledColorScheme(): ColorScheme {
    return this.copy(
        background = Color(0xFF000000),
        surface = Color(0xFF000000),
        surfaceDim = Color(0xFF000000),
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF080808),
        surfaceContainer = Color(0xFF101010),
        surfaceContainerHigh = Color(0xFF161616),
        surfaceContainerHighest = Color(0xFF202020)
    )
}

/**
 * Warms the light color scheme and infuses the wallpaper's dynamic palette into the background and surfaces.
 * Prevents sterile, harsh #FFFFFF backgrounds while creating a softer, warmer feel that adapts to wallpaper colors.
 */
fun ColorScheme.toWarmLightColorScheme(): ColorScheme {
    // Warm, welcoming foundation (soft organic cream/sand tone instead of harsh stark white)
    val warmBase = Color(0xFFF9F6F0)
    val warmSurface = Color(0xFFFFFDF9)
    val warmContainer = Color(0xFFF3EFE6)
    val warmContainerHigh = Color(0xFFECE7DC)
    val warmContainerHighest = Color(0xFFE5DFD2)

    // Wallpaper dynamic accent tint (extracted from the Material wallpaper dynamic theme)
    val wallpaperAccent = this.primary

    // Infuse a gentle tint of the wallpaper color into the warm base
    val dynamicWarmBackground = warmBase.blendWith(wallpaperAccent, 0.05f)
    val dynamicWarmSurface = warmSurface.blendWith(wallpaperAccent, 0.025f)
    val dynamicWarmContainer = warmContainer.blendWith(wallpaperAccent, 0.05f)
    val dynamicWarmContainerHigh = warmContainerHigh.blendWith(wallpaperAccent, 0.06f)
    val dynamicWarmContainerHighest = warmContainerHighest.blendWith(wallpaperAccent, 0.07f)

    return this.copy(
        background = dynamicWarmBackground,
        surface = dynamicWarmSurface,
        surfaceDim = dynamicWarmContainerHigh,
        surfaceBright = dynamicWarmSurface,
        surfaceContainerLowest = dynamicWarmSurface,
        surfaceContainerLow = dynamicWarmContainer,
        surfaceContainer = dynamicWarmContainer,
        surfaceContainerHigh = dynamicWarmContainerHigh,
        surfaceContainerHighest = dynamicWarmContainerHighest
    )
}

private fun Color.blendWith(other: Color, ratio: Float): Color {
    val r = this.red * (1f - ratio) + other.red * ratio
    val g = this.green * (1f - ratio) + other.green * ratio
    val b = this.blue * (1f - ratio) + other.blue * ratio
    return Color(red = r, green = g, blue = b, alpha = this.alpha)
}

// Material 3 Expressive Shape Tokens (organic pills, squircles & expressive rounded corners)
val PixelExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

// Expressive Shape Constants for components
val PixelPillShape = RoundedCornerShape(percent = 50)
val PixelSquircleCardShape = RoundedCornerShape(24.dp)
val PixelHeroCardShape = RoundedCornerShape(32.dp)
val PixelBadgeShape = RoundedCornerShape(16.dp)
val PixelChipShape = RoundedCornerShape(18.dp)

private val SmoothThemeEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
private fun animateThemeColor(target: Color, enabled: Boolean, label: String): Color {
    val spec = remember(enabled) {
        if (enabled) {
            tween<Color>(durationMillis = 420, easing = SmoothThemeEasing)
        } else {
            snap()
        }
    }
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = spec,
        label = label
    )
    return if (enabled) animated else target
}

@Composable
private fun animateColorScheme(target: ColorScheme, enabled: Boolean): ColorScheme {
    if (!enabled) return target
    return ColorScheme(
        primary = animateThemeColor(target.primary, true, "primary"),
        onPrimary = animateThemeColor(target.onPrimary, true, "onPrimary"),
        primaryContainer = animateThemeColor(target.primaryContainer, true, "primaryContainer"),
        onPrimaryContainer = animateThemeColor(target.onPrimaryContainer, true, "onPrimaryContainer"),
        inversePrimary = animateThemeColor(target.inversePrimary, true, "inversePrimary"),
        secondary = animateThemeColor(target.secondary, true, "secondary"),
        onSecondary = animateThemeColor(target.onSecondary, true, "onSecondary"),
        secondaryContainer = animateThemeColor(target.secondaryContainer, true, "secondaryContainer"),
        onSecondaryContainer = animateThemeColor(target.onSecondaryContainer, true, "onSecondaryContainer"),
        tertiary = animateThemeColor(target.tertiary, true, "tertiary"),
        onTertiary = animateThemeColor(target.onTertiary, true, "onTertiary"),
        tertiaryContainer = animateThemeColor(target.tertiaryContainer, true, "tertiaryContainer"),
        onTertiaryContainer = animateThemeColor(target.onTertiaryContainer, true, "onTertiaryContainer"),
        background = animateThemeColor(target.background, true, "background"),
        onBackground = animateThemeColor(target.onBackground, true, "onBackground"),
        surface = animateThemeColor(target.surface, true, "surface"),
        onSurface = animateThemeColor(target.onSurface, true, "onSurface"),
        surfaceVariant = animateThemeColor(target.surfaceVariant, true, "surfaceVariant"),
        onSurfaceVariant = animateThemeColor(target.onSurfaceVariant, true, "onSurfaceVariant"),
        surfaceTint = animateThemeColor(target.surfaceTint, true, "surfaceTint"),
        inverseSurface = animateThemeColor(target.inverseSurface, true, "inverseSurface"),
        inverseOnSurface = animateThemeColor(target.inverseOnSurface, true, "inverseOnSurface"),
        error = animateThemeColor(target.error, true, "error"),
        onError = animateThemeColor(target.onError, true, "onError"),
        errorContainer = animateThemeColor(target.errorContainer, true, "errorContainer"),
        onErrorContainer = animateThemeColor(target.onErrorContainer, true, "onErrorContainer"),
        outline = animateThemeColor(target.outline, true, "outline"),
        outlineVariant = animateThemeColor(target.outlineVariant, true, "outlineVariant"),
        scrim = animateThemeColor(target.scrim, true, "scrim"),
        surfaceBright = animateThemeColor(target.surfaceBright, true, "surfaceBright"),
        surfaceDim = animateThemeColor(target.surfaceDim, true, "surfaceDim"),
        surfaceContainer = animateThemeColor(target.surfaceContainer, true, "surfaceContainer"),
        surfaceContainerHigh = animateThemeColor(target.surfaceContainerHigh, true, "surfaceContainerHigh"),
        surfaceContainerHighest = animateThemeColor(target.surfaceContainerHighest, true, "surfaceContainerHighest"),
        surfaceContainerLow = animateThemeColor(target.surfaceContainerLow, true, "surfaceContainerLow"),
        surfaceContainerLowest = animateThemeColor(target.surfaceContainerLowest, true, "surfaceContainerLowest")
    )
}

private fun smoothStepRange(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun fadeBlackWhiteSlot(
    darkColor: Color,
    lightColor: Color,
    lightProgress: Float,
    veilColor: Color
): Color {
    val p = lightProgress.coerceIn(0f, 1f)
    if (p <= 0.001f) return darkColor
    if (p >= 0.999f) return lightColor
    return if (p < 0.5f) {
        val darkVisibility = 1f - smoothStepRange(0f, 0.46f, p)
        lerp(veilColor, darkColor, darkVisibility)
    } else {
        val lightVisibility = smoothStepRange(0.54f, 1f, p)
        lerp(veilColor, lightColor, lightVisibility)
    }
}

/**
 * Fade-in / fade-out theme transition where black fades out to fade in white (and vice versa).
 * As [lightProgress] moves from 0f (Dark) to 1f (Light), dark UI elements fade out into black,
 * the black backdrop fades out into white, and the light UI elements fade in from white.
 */
private fun fadeBlackWhiteColorScheme(
    darkScheme: ColorScheme,
    lightScheme: ColorScheme,
    lightProgress: Float
): ColorScheme {
    val p = lightProgress.coerceIn(0f, 1f)
    if (p <= 0.001f) return darkScheme
    if (p >= 0.999f) return lightScheme

    val blackBase = Color(0xFF000000)
    val whiteBase = Color(0xFFFFFFFF)
    val veil = lerp(blackBase, whiteBase, smoothStepRange(0.18f, 0.82f, p))

    return ColorScheme(
        primary = fadeBlackWhiteSlot(darkScheme.primary, lightScheme.primary, p, veil),
        onPrimary = fadeBlackWhiteSlot(darkScheme.onPrimary, lightScheme.onPrimary, p, veil),
        primaryContainer = fadeBlackWhiteSlot(darkScheme.primaryContainer, lightScheme.primaryContainer, p, veil),
        onPrimaryContainer = fadeBlackWhiteSlot(darkScheme.onPrimaryContainer, lightScheme.onPrimaryContainer, p, veil),
        inversePrimary = fadeBlackWhiteSlot(darkScheme.inversePrimary, lightScheme.inversePrimary, p, veil),
        secondary = fadeBlackWhiteSlot(darkScheme.secondary, lightScheme.secondary, p, veil),
        onSecondary = fadeBlackWhiteSlot(darkScheme.onSecondary, lightScheme.onSecondary, p, veil),
        secondaryContainer = fadeBlackWhiteSlot(darkScheme.secondaryContainer, lightScheme.secondaryContainer, p, veil),
        onSecondaryContainer = fadeBlackWhiteSlot(darkScheme.onSecondaryContainer, lightScheme.onSecondaryContainer, p, veil),
        tertiary = fadeBlackWhiteSlot(darkScheme.tertiary, lightScheme.tertiary, p, veil),
        onTertiary = fadeBlackWhiteSlot(darkScheme.onTertiary, lightScheme.onTertiary, p, veil),
        tertiaryContainer = fadeBlackWhiteSlot(darkScheme.tertiaryContainer, lightScheme.tertiaryContainer, p, veil),
        onTertiaryContainer = fadeBlackWhiteSlot(darkScheme.onTertiaryContainer, lightScheme.onTertiaryContainer, p, veil),
        background = fadeBlackWhiteSlot(darkScheme.background, lightScheme.background, p, veil),
        onBackground = fadeBlackWhiteSlot(darkScheme.onBackground, lightScheme.onBackground, p, veil),
        surface = fadeBlackWhiteSlot(darkScheme.surface, lightScheme.surface, p, veil),
        onSurface = fadeBlackWhiteSlot(darkScheme.onSurface, lightScheme.onSurface, p, veil),
        surfaceVariant = fadeBlackWhiteSlot(darkScheme.surfaceVariant, lightScheme.surfaceVariant, p, veil),
        onSurfaceVariant = fadeBlackWhiteSlot(darkScheme.onSurfaceVariant, lightScheme.onSurfaceVariant, p, veil),
        surfaceTint = fadeBlackWhiteSlot(darkScheme.surfaceTint, lightScheme.surfaceTint, p, veil),
        inverseSurface = fadeBlackWhiteSlot(darkScheme.inverseSurface, lightScheme.inverseSurface, p, veil),
        inverseOnSurface = fadeBlackWhiteSlot(darkScheme.inverseOnSurface, lightScheme.inverseOnSurface, p, veil),
        error = fadeBlackWhiteSlot(darkScheme.error, lightScheme.error, p, veil),
        onError = fadeBlackWhiteSlot(darkScheme.onError, lightScheme.onError, p, veil),
        errorContainer = fadeBlackWhiteSlot(darkScheme.errorContainer, lightScheme.errorContainer, p, veil),
        onErrorContainer = fadeBlackWhiteSlot(darkScheme.onErrorContainer, lightScheme.onErrorContainer, p, veil),
        outline = fadeBlackWhiteSlot(darkScheme.outline, lightScheme.outline, p, veil),
        outlineVariant = fadeBlackWhiteSlot(darkScheme.outlineVariant, lightScheme.outlineVariant, p, veil),
        scrim = fadeBlackWhiteSlot(darkScheme.scrim, lightScheme.scrim, p, veil),
        surfaceBright = fadeBlackWhiteSlot(darkScheme.surfaceBright, lightScheme.surfaceBright, p, veil),
        surfaceDim = fadeBlackWhiteSlot(darkScheme.surfaceDim, lightScheme.surfaceDim, p, veil),
        surfaceContainer = fadeBlackWhiteSlot(darkScheme.surfaceContainer, lightScheme.surfaceContainer, p, veil),
        surfaceContainerHigh = fadeBlackWhiteSlot(darkScheme.surfaceContainerHigh, lightScheme.surfaceContainerHigh, p, veil),
        surfaceContainerHighest = fadeBlackWhiteSlot(darkScheme.surfaceContainerHighest, lightScheme.surfaceContainerHighest, p, veil),
        surfaceContainerLow = fadeBlackWhiteSlot(darkScheme.surfaceContainerLow, lightScheme.surfaceContainerLow, p, veil),
        surfaceContainerLowest = fadeBlackWhiteSlot(darkScheme.surfaceContainerLowest, lightScheme.surfaceContainerLowest, p, veil)
    )
}

@Composable
fun MyApplicationTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    oledMode: Boolean = false,
    autoSunTheme: Boolean = false,
    isDaytime: Boolean = true,
    textWeight: Int = 400,
    smoothThemeTransition: Boolean = true,
    fadeThemeTransition: Boolean = false,
    dynamicArtworkEnabled: Boolean = true,
    artwork3dHueShiftEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemInDark = isSystemInDarkTheme()

    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> if (autoSunTheme) !isDaytime else systemInDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val rawDarkScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        PixelDarkColorScheme
    }
    val rawLightScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicLightColorScheme(context)
    } else {
        PixelLightColorScheme
    }

    val resolvedDarkScheme = if (oledMode) rawDarkScheme.toOledColorScheme() else rawDarkScheme
    val resolvedLightScheme = rawLightScheme.toWarmLightColorScheme()
    val targetColorScheme = if (isDark) resolvedDarkScheme else resolvedLightScheme

    val fadeLightProgress by animateFloatAsState(
        targetValue = if (isDark) 0f else 1f,
        animationSpec = if (smoothThemeTransition && fadeThemeTransition) {
            tween(durationMillis = 480, easing = SmoothThemeEasing)
        } else {
            snap()
        },
        label = "FadeBlackWhiteThemeProgress"
    )

    val animatedColorScheme = when {
        !smoothThemeTransition -> targetColorScheme
        fadeThemeTransition -> fadeBlackWhiteColorScheme(
            darkScheme = resolvedDarkScheme,
            lightScheme = resolvedLightScheme,
            lightProgress = fadeLightProgress
        )
        else -> animateColorScheme(
            target = targetColorScheme,
            enabled = true
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(isDark) {
            val activity = view.context as? Activity
            activity?.window?.let { window ->
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
            onDispose { }
        }
    }

    val appTypography = remember(textWeight) {
        createAppTypography(textWeight)
    }

    ProvideAdaptiveDimensions {
        CompositionLocalProvider(
            LocalAppTextWeight provides FontWeight(textWeight),
            LocalSmoothThemeTransition provides smoothThemeTransition,
            LocalFadeThemeTransition provides (smoothThemeTransition && fadeThemeTransition),
            LocalDynamicArtworkEnabled provides dynamicArtworkEnabled,
            LocalArtwork3dHueShiftEnabled provides artwork3dHueShiftEnabled,
            LocalIsDarkTheme provides isDark
        ) {
            MaterialTheme(
                colorScheme = animatedColorScheme,
                typography = appTypography,
                shapes = PixelExpressiveShapes,
                content = content
            )
        }
    }
}

/**
 * Converts an sRGB [Color] to HSL: [0] = Hue (0..360), [1] = Saturation (0..1), [2] = Lightness (0..1).
 */
fun colorToHsl(color: Color, outHsl: FloatArray = FloatArray(3)): FloatArray {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    val l = (max + min) / 2f
    var h = 0f
    var s = 0f
    if (d > 0.0001f) {
        s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        h = when (max) {
            r -> ((g - b) / d + if (g < b) 6f else 0f)
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } * 60f
    }
    outHsl[0] = (h % 360f + 360f) % 360f
    outHsl[1] = s.coerceIn(0f, 1f)
    outHsl[2] = l.coerceIn(0f, 1f)
    return outHsl
}

/**
 * Converts HSL values (Hue 0..360, Saturation 0..1, Lightness 0..1) back to a Compose [Color].
 */
fun hslToColor(h: Float, s: Float, l: Float, alpha: Float = 1f): Color {
    val hue = (h % 360f + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val light = l.coerceIn(0f, 1f)
    val c = (1f - kotlin.math.abs(2f * light - 1f)) * sat
    val x = c * (1f - kotlin.math.abs((hue / 60f) % 2f - 1f))
    val m = light - c / 2f
    val r1: Float
    val g1: Float
    val b1: Float
    when {
        hue < 60f -> { r1 = c; g1 = x; b1 = 0f }
        hue < 120f -> { r1 = x; g1 = c; b1 = 0f }
        hue < 180f -> { r1 = 0f; g1 = c; b1 = x }
        hue < 240f -> { r1 = 0f; g1 = x; b1 = c }
        hue < 300f -> { r1 = x; g1 = 0f; b1 = c }
        else -> { r1 = c; g1 = 0f; b1 = x }
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha.coerceIn(0f, 1f)
    )
}

/**
 * Shortest-arc circular interpolation between two hue angles in degrees [0..360).
 */
fun lerpHueDegrees(h1: Float, h2: Float, fraction: Float): Float {
    val diff = ((h2 - h1 + 540f) % 360f) - 180f
    return ((h1 + diff * fraction.coerceIn(0f, 1f)) % 360f + 360f) % 360f
}

/**
 * Harmonizes any vector artwork color into an elegant, scene-matched hue of the active [ColorScheme]
 * while preserving the original color's luminance hierarchy, contrast, and depth.
 */
fun harmonizeArtworkColorWithDynamicScheme(
    original: Color,
    scheme: ColorScheme,
    preserveWarmCharacters: Boolean = true,
    clockStyle3dHueShift: Boolean = false,
    lightnessDelta: Float = 0f
): Color {
    if (original.alpha <= 0.001f) return original

    val origHsl = colorToHsl(original)
    val h = origHsl[0]
    val s = origHsl[1]
    val l = origHsl[2]

    val primHsl = colorToHsl(scheme.primary)
    val secHsl = colorToHsl(scheme.secondary)
    val pHue = primHsl[0]
    val pSat = primHsl[1].coerceIn(if (clockStyle3dHueShift) 0.45f else 0.38f, 0.86f)
    val sHue = if (secHsl[1] > 0.08f) secHsl[0] else pHue

    // Preserve pure neutral greyscale strokes with a subtle dynamic tint
    if (s < 0.05f) {
        return hslToColor(pHue, pSat * 0.22f, (l + lightnessDelta).coerceIn(0.06f, 0.94f), original.alpha)
    }

    // Only preserve vivid crimson/rosy blush accents (e.g., Capybara pink blush cheeks or red brake lights)
    // while still blending them gently toward the dynamic theme
    if (preserveWarmCharacters && ((h in 0f..12f) || (h in 342f..360f)) && s > 0.62f) {
        val gentleHue = lerpHueDegrees(h, pHue, 0.30f)
        val gentleSat = (s * 0.80f + pSat * 0.20f).coerceIn(0.28f, 0.85f)
        return hslToColor(gentleHue, gentleSat, (l + lightnessDelta).coerceIn(0.06f, 0.94f), original.alpha)
    }

    // Reference sage-olive hue of the original Home artwork is ~98 degrees (with warm ivory/ochre accents at ~42 degrees).
    val referenceHue = if (h in 25f..65f) 42f else 98f
    val relativeOffset = (((h - referenceHue + 540f) % 360f) - 180f).coerceIn(-36f, 36f) *
        (if (clockStyle3dHueShift) 0.35f else 0.28f)
    val baseTargetHue = lerpHueDegrees(pHue, sHue, 0.18f)
    val targetHue = (baseTargetHue + relativeOffset + 360f) % 360f

    val targetSat = if (clockStyle3dHueShift) {
        when {
            l > 0.86f -> (s * 0.45f + pSat * 0.45f).coerceIn(0.22f, 0.60f)
            else -> (s * 0.42f + pSat * 0.58f).coerceIn(0.40f, 0.86f)
        }
    } else {
        when {
            l > 0.86f -> (s * 0.55f + pSat * 0.25f).coerceIn(0.12f, 0.45f)
            l > 0.58f -> (s * 0.45f + pSat * 0.55f).coerceIn(0.28f, 0.66f)
            l > 0.30f -> (s * 0.45f + pSat * 0.55f).coerceIn(0.30f, 0.72f)
            else -> (s * 0.48f + pSat * 0.52f).coerceIn(0.26f, 0.68f)
        }
    }

    return hslToColor(targetHue, targetSat, (l + lightnessDelta).coerceIn(0.06f, 0.94f), original.alpha)
}
