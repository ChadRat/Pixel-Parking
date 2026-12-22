package com.example.ui.components

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.ui.theme.colorToHsl
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared color palette for each of the 4 companion badge containers.
 * Every color harmonizes seamlessly through [DynamicArtworkDrawScope] when Dynamic Color is enabled.
 */
internal data class BadgePalette(
    val containerBg: Color,
    val roadColor: Color,
    val bodyColor: Color,
    val bodyHighlight: Color,
    val bodyShadow: Color,
    val windowColor: Color,
    val darkAccent: Color,
    val rimColor: Color,
    val lightAccent: Color
)

internal fun DrawScope.badgePaletteForSlot(slot: Int): BadgePalette {
    val isDynamic = (this as? DynamicArtworkDrawScope)?.dynamicEnabled == true
    return when (slot) {
        // Slot 0: Top-Left Squircle (Soft sage green)
        0 -> BadgePalette(
            containerBg = Color(0xFFB4C8A2),
            roadColor = Color(0xFFA2B88F),
            bodyColor = Color(0xFF4C5E35),
            bodyHighlight = Color(0xFF6B814E),
            bodyShadow = Color(0xFF384725),
            windowColor = Color(0xFFF7F4EB),
            darkAccent = Color(0xFF283B1D),
            rimColor = Color(0xFFD4E3C7),
            lightAccent = Color(0xFFFAF4EB)
        )
        // Slot 1: Bottom-Left 8-Lobed Wavy Scallop (Pale sage grey)
        1 -> BadgePalette(
            containerBg = Color(0xFFBAC5B0),
            roadColor = Color(0xFFA8B49E),
            bodyColor = Color(0xFF3B4F27),
            bodyHighlight = Color(0xFF566E3D),
            bodyShadow = Color(0xFF2B3B1C),
            windowColor = Color(0xFFFAF3DE),
            darkAccent = Color(0xFF222F17),
            rimColor = Color(0xFFD5DEC8),
            lightAccent = Color(0xFFFAF3DE)
        )
        // Slot 2: Top-Right Organic Pebble (Deep forest olive)
        2 -> BadgePalette(
            containerBg = Color(0xFF3F542A),
            roadColor = Color(0xFF2C3E1C),
            bodyColor = Color(0xFFCBD8BF),
            bodyHighlight = Color(0xFFE6F0DC),
            bodyShadow = Color(0xFF9EB58D),
            windowColor = Color(0xFF223015),
            darkAccent = Color(0xFF192310),
            rimColor = Color(0xFFE6F0DC),
            lightAccent = Color(0xFFFAF4EB)
        )
        // Slot 3: Bottom-Right 4-Petal Clover (Warm cream default, harmonized sage when Dynamic)
        else -> if (isDynamic) {
            BadgePalette(
                containerBg = Color(0xFFB4C8A2),
                roadColor = Color(0xFFA2B88F),
                bodyColor = Color(0xFF3B4F27),
                bodyHighlight = Color(0xFF566E3D),
                bodyShadow = Color(0xFF2B3B1C),
                windowColor = Color(0xFFFAF3DE),
                darkAccent = Color(0xFF222F17),
                rimColor = Color(0xFFD5DEC8),
                lightAccent = Color(0xFFFAF3DE)
            )
        } else {
            BadgePalette(
                containerBg = Color(0xFFFAF2DC),
                roadColor = Color(0xFFE8DFC8),
                bodyColor = Color(0xFF7A5C1E),
                bodyHighlight = Color(0xFF9E7B30),
                bodyShadow = Color(0xFF5A4213),
                windowColor = Color(0xFF76846B),
                darkAccent = Color(0xFF242C1E),
                rimColor = Color(0xFFE8DFC8),
                lightAccent = Color(0xFFFAF2DC)
            )
        }
    }
}

/**
 * Computes a luminance-preserving hue rotation [ColorFilter] so the periwinkle-blue (~225 deg)
 * Material & Realistic car artwork matches the active Material You / theme palette seamlessly.
 * When the active palette is already periwinkle blue, returns null for pixel-exact rendering.
 */
internal fun buildVehicleBitmapColorFilter(
    colorScheme: ColorScheme,
    dynamicArtworkEnabled: Boolean
): ColorFilter? {
    val targetHue = if (dynamicArtworkEnabled) {
        val hsl = colorToHsl(colorScheme.primary)
        // Neutral/monochrome scheme: keep crisp original periwinkle-neutral look
        if (hsl[1] < 0.08f) return null
        hsl[0]
    } else {
        // Default olive-sage theme hue
        95f
    }

    val sourceHue = 225f
    val deltaDeg = ((targetHue - sourceHue + 540f) % 360f) - 180f
    if (abs(deltaDeg) < 15f) return null

    val rad = deltaDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()

    // Standard luminance-preserving RGB hue rotation matrix
    val lumR = 0.213f
    val lumG = 0.715f
    val lumB = 0.072f

    val m00 = lumR + cosA * (1f - lumR) + sinA * (-lumR)
    val m01 = lumG + cosA * (-lumG) + sinA * (-lumG)
    val m02 = lumB + cosA * (-lumB) + sinA * (1f - lumB)

    val m10 = lumR + cosA * (-lumR) + sinA * 0.143f
    val m11 = lumG + cosA * (1f - lumG) + sinA * 0.140f
    val m12 = lumB + cosA * (-lumB) + sinA * (-0.283f)

    val m20 = lumR + cosA * (-lumR) + sinA * (-(1f - lumR))
    val m21 = lumG + cosA * (-lumG) + sinA * lumG
    val m22 = lumB + cosA * (1f - lumB) + sinA * lumB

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
 * Draws a rotating badge container filled with its harmonized Material palette, renders a
 * perspective-matched ground contact shadow directly beneath the vehicle's wheelbase (including
 * a luminous center lift + deep obsidian shadow on the dark Top-Right pebble so it stays crisp),
 * and draws the ultra-smooth isolated vehicle [ImageBitmap] centered on top — clipped cleanly to
 * the rotating shape border when [clipToContainer] is true.
 */
internal fun DrawScope.drawBadgeVehicleBitmap(
    center: Offset,
    containerPath: Path,
    slot: Int,
    bitmap: ImageBitmap,
    targetWidthPx: Float,
    verticalOffsetPx: Float = 0f,
    colorFilter: ColorFilter? = null,
    clipToContainer: Boolean = true
) {
    val palette = badgePaletteForSlot(slot)
    // Rotating background badge shape (harmonized by DynamicArtworkDrawScope)
    drawPath(path = containerPath, color = palette.containerBg)

    val aspect = bitmap.height.toFloat() / bitmap.width.toFloat().coerceAtLeast(1f)
    val dstW = targetWidthPx.roundToInt().coerceAtLeast(1)
    val dstH = (targetWidthPx * aspect).roundToInt().coerceAtLeast(1)
    val dstLeft = (center.x - dstW / 2f).roundToInt()
    val dstTop = (center.y + verticalOffsetPx - dstH / 2f).roundToInt()

    val drawShadowAndCar: DrawScope.() -> Unit = {
        val rawScope = (this as? DynamicArtworkDrawScope)?.withoutDynamicColor() ?: this
        val shadowPivot = Offset(dstLeft + dstW * 0.495f, dstTop + dstH * 0.92f)

        if (slot == 2) {
            // Slot 2 (Top-Right dark organic pebble): add a gentle luminous radial backdrop lift
            // so the dark pebble has natural 3D depth AND the deep obsidian ground shadow beneath
            // the Suzuki Swift's tires stands out unmistakably in every theme.
            with(rawScope) {
                val glowCenter = Offset(center.x, center.y + dstH * 0.14f)
                val glowRadius = (dstW * 0.78f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.22f),
                            0.55f to Color.White.copy(alpha = 0.09f),
                            1.0f to Color.Transparent
                        ),
                        center = glowCenter,
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = glowCenter
                )

                // Layered deep obsidian perspective contact shadow beneath all 4 wheels
                rotate(degrees = 2.6f, pivot = shadowPivot) {
                    val outerW = dstW * 1.00f
                    val outerH = dstH * 0.30f
                    drawOval(
                        color = Color(0xFF03060E).copy(alpha = 0.56f),
                        topLeft = Offset(shadowPivot.x - outerW / 2f, shadowPivot.y - outerH / 2f),
                        size = Size(outerW, outerH)
                    )
                    val midW = dstW * 0.88f
                    val midH = dstH * 0.21f
                    drawOval(
                        color = Color(0xFF02040A).copy(alpha = 0.74f),
                        topLeft = Offset(shadowPivot.x - midW / 2f, shadowPivot.y - midH * 0.46f),
                        size = Size(midW, midH)
                    )
                    val coreW = dstW * 0.74f
                    val coreH = dstH * 0.125f
                    drawOval(
                        color = Color(0xFF000000).copy(alpha = 0.88f),
                        topLeft = Offset(shadowPivot.x - coreW / 2f, shadowPivot.y - coreH * 0.42f),
                        size = Size(coreW, coreH)
                    )
                }
            }
        } else {
            // Light slots (0, 1, 3): soft theme-harmonized ambient shadow + tight tire-contact core
            rotate(degrees = 2.6f, pivot = shadowPivot) {
                val outerW = dstW * 0.98f
                val outerH = dstH * 0.28f
                drawOval(
                    color = palette.darkAccent.copy(alpha = 0.26f),
                    topLeft = Offset(shadowPivot.x - outerW / 2f, shadowPivot.y - outerH / 2f),
                    size = Size(outerW, outerH)
                )
                val innerW = dstW * 0.84f
                val innerH = dstH * 0.175f
                drawOval(
                    color = palette.darkAccent.copy(alpha = 0.46f),
                    topLeft = Offset(shadowPivot.x - innerW / 2f, shadowPivot.y - innerH * 0.44f),
                    size = Size(innerW, innerH)
                )
            }
            with(rawScope) {
                rotate(degrees = 2.6f, pivot = shadowPivot) {
                    val coreW = dstW * 0.68f
                    val coreH = dstH * 0.105f
                    drawOval(
                        color = Color(0xFF0C1222).copy(alpha = 0.26f),
                        topLeft = Offset(shadowPivot.x - coreW / 2f, shadowPivot.y - coreH * 0.40f),
                        size = Size(coreW, coreH)
                    )
                }
            }
        }

        with(rawScope) {
            drawImage(
                image = bitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(bitmap.width, bitmap.height),
                dstOffset = IntOffset(dstLeft, dstTop),
                dstSize = IntSize(dstW, dstH),
                colorFilter = colorFilter,
                filterQuality = FilterQuality.High
            )
        }
    }

    if (clipToContainer) {
        clipPath(containerPath) {
            drawShadowAndCar()
        }
    } else {
        drawShadowAndCar()
    }
}
