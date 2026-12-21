package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * Shared soft-shaded Material 3 car palette matching the 4 reference Material badge cars.
 * Every color uses the olive-sage luminance hierarchy so [DynamicArtworkDrawScope] harmonizes
 * each stop seamlessly into the active Material You wallpaper hue (e.g. crisp icy-top to
 * periwinkle-bottom with deep navy windows/tires and bright white-tinted hubs).
 */
private data class MaterialCarColors(
    val bodyTop: Color,
    val bodyMid: Color,
    val bodyBottom: Color,
    val detailAccent: Color,
    val windowDark: Color,
    val tireDark: Color,
    val hubLight: Color,
    val headlight: Color,
    val groundShadow: Color
)

private fun DrawScope.resolveMaterialCarColors(): MaterialCarColors {
    fun resolve(base: Color): Color {
        val dyn = this as? DynamicArtworkDrawScope
        return dyn?.resolveColor(base) ?: base
    }
    return MaterialCarColors(
        bodyTop = resolve(Color(0xFFE6F1DA)),      // l ~ 0.90 -> icy pale highlight at roof/hood
        bodyMid = resolve(Color(0xFFC0D9A7)),      // l ~ 0.75 -> smooth soft mid-body
        bodyBottom = resolve(Color(0xFF83A264)),   // l ~ 0.51 -> shaded lower door & bumper sill
        detailAccent = resolve(Color(0xFF5A763E)), // l ~ 0.35 -> mirror, door line, handle, lower trim
        windowDark = resolve(Color(0xFF233517)),   // l ~ 0.15 -> deep navy/forest glasshouse
        tireDark = resolve(Color(0xFF1D2D13)),     // l ~ 0.13 -> deep dark tires & wheel wells
        hubLight = resolve(Color(0xFFF2F7EC)),     // l ~ 0.95 -> crisp bright circular hubs
        headlight = resolve(Color(0xFFF8FBF5)),    // l ~ 0.97 -> bright headlight lens
        groundShadow = resolve(Color(0xFF1D2D13)).copy(alpha = 0.38f)
    )
}

private fun DrawScope.drawMaterialCarGroundShadow(
    cx: Float,
    shadowY: Float,
    halfWidth: Float,
    shadowHeight: Float,
    color: Color
) {
    drawOval(
        color = color,
        topLeft = Offset(cx - halfWidth, shadowY - shadowHeight / 2f),
        size = Size(halfWidth * 2f, shadowHeight)
    )
}

private fun DrawScope.drawMaterialCarWheel(
    center: Offset,
    radius: Float,
    tireColor: Color,
    hubColor: Color
) {
    drawCircle(color = tireColor, radius = radius, center = center)
    drawCircle(color = hubColor, radius = radius * 0.48f, center = center)
}

/**
 * 1. Top-Left Squircle — Sleek Material Sports Coupe (fastback GT coupe facing right).
 */
internal fun DrawScope.drawMaterialSportsCoupeBadge(
    center: Offset,
    width: Float,
    height: Float,
    containerPath: Path
) {
    val containerBg = badgePaletteForSlot(0).containerBg
    drawPath(path = containerPath, color = containerBg)

    val c = resolveMaterialCarColors()
    val raw = (this as? DynamicArtworkDrawScope)?.withoutDynamicColor() ?: this

    val cx = center.x
    val cy = center.y + height * 0.04f
    val w = width * 0.76f
    val h = height * 0.32f

    val wheelY = cy + h * 0.35f
    val rearWheelX = cx - w * 0.31f
    val frontWheelX = cx + w * 0.29f
    val wheelR = h * 0.185f

    with(raw) {
        // Soft elliptical ground shadow under tires
        drawMaterialCarGroundShadow(cx, wheelY + wheelR * 1.05f, w * 0.48f, h * 0.16f, c.groundShadow)

        // Sleek low fastback GT coupe body facing right
        val body = Path().apply {
            // Lower rear bumper
            moveTo(cx - w * 0.47f, cy + h * 0.36f)
            // Rear bumper up to subtle ducktail lip
            cubicTo(cx - w * 0.51f, cy + h * 0.18f, cx - w * 0.51f, cy - h * 0.10f, cx - w * 0.47f, cy - h * 0.24f)
            // Subtle integrated rear spoiler ducktail
            lineTo(cx - w * 0.42f, cy - h * 0.22f)
            // Smooth sweeping fastback roof arc
            cubicTo(cx - w * 0.26f, cy - h * 0.62f, cx - w * 0.04f, cy - h * 0.64f, cx + w * 0.08f, cy - h * 0.48f)
            // Raked windshield descending to long low hood
            lineTo(cx + w * 0.20f, cy - h * 0.20f)
            // Long smooth sports hood
            cubicTo(cx + w * 0.34f, cy - h * 0.18f, cx + w * 0.48f, cy - h * 0.06f, cx + w * 0.50f, cy + h * 0.12f)
            // Front splitter chin
            cubicTo(cx + w * 0.50f, cy + h * 0.28f, cx + w * 0.46f, cy + h * 0.38f, cx + w * 0.38f, cy + h * 0.38f)
            lineTo(cx - w * 0.47f, cy + h * 0.36f)
            close()
        }
        drawPath(
            path = body,
            brush = Brush.verticalGradient(
                colors = listOf(c.bodyTop, c.bodyMid, c.bodyBottom),
                startY = cy - h * 0.64f,
                endY = cy + h * 0.38f
            )
        )

        // Subtle lower dark sill highlight / aero side skirt line
        drawLine(
            color = c.detailAccent,
            start = Offset(cx - w * 0.18f, cy + h * 0.28f),
            end = Offset(cx + w * 0.16f, cy + h * 0.28f),
            strokeWidth = (h * 0.065f).coerceAtLeast(1.4f),
            cap = StrokeCap.Round
        )

        // Sweeping teardrop coupe side glasshouse
        val glass = Path().apply {
            moveTo(cx - w * 0.24f, cy - h * 0.22f)
            cubicTo(cx - w * 0.16f, cy - h * 0.50f, cx - w * 0.02f, cy - h * 0.52f, cx + w * 0.05f, cy - h * 0.42f)
            lineTo(cx + w * 0.17f, cy - h * 0.18f)
            cubicTo(cx + w * 0.02f, cy - h * 0.16f, cx - w * 0.14f, cy - h * 0.18f, cx - w * 0.24f, cy - h * 0.22f)
            close()
        }
        drawPath(glass, color = c.windowDark)

        // Crisp body-colored thin A/B pillar divider inside glasshouse
        drawLine(
            color = c.bodyTop,
            start = Offset(cx + w * 0.02f, cy - h * 0.49f),
            end = Offset(cx + w * 0.12f, cy - h * 0.17f),
            strokeWidth = (w * 0.022f).coerceAtLeast(1.4f)
        )

        // Subtle curved door shut line & side mirror
        val doorLine = Path().apply {
            moveTo(cx - w * 0.14f, cy - h * 0.12f)
            cubicTo(cx - w * 0.17f, cy + h * 0.04f, cx - w * 0.14f, cy + h * 0.20f, cx - w * 0.08f, cy + h * 0.26f)
        }
        drawPath(doorLine, color = c.detailAccent.copy(alpha = 0.7f), style = Stroke(width = 1.4f, cap = StrokeCap.Round))
        drawRoundRect(c.detailAccent, Offset(cx + w * 0.09f, cy - h * 0.22f), Size(w * 0.055f, h * 0.11f), CornerRadius(3f, 3f))

        // Bright angled sports headlight & dark lower chin vent
        val headlight = Path().apply {
            moveTo(cx + w * 0.37f, cy - h * 0.08f)
            cubicTo(cx + w * 0.44f, cy - h * 0.06f, cx + w * 0.49f, cy + h * 0.02f, cx + w * 0.48f, cy + h * 0.10f)
            lineTo(cx + w * 0.40f, cy + h * 0.07f)
            close()
        }
        drawPath(headlight, color = c.headlight)
        drawRoundRect(c.windowDark, Offset(cx + w * 0.42f, cy + h * 0.16f), Size(w * 0.075f, h * 0.14f), CornerRadius(3f, 3f))

        // Small rear taillight accent
        drawRoundRect(c.detailAccent, Offset(cx - w * 0.50f, cy - h * 0.14f), Size(w * 0.06f, h * 0.14f), CornerRadius(3f, 3f))

        // Crisp circular wheel arches & dark tires with bright hubs
        drawCircle(c.windowDark, wheelR * 1.04f, Offset(rearWheelX, wheelY))
        drawCircle(c.windowDark, wheelR * 1.04f, Offset(frontWheelX, wheelY))
        drawMaterialCarWheel(Offset(rearWheelX, wheelY), wheelR, c.tireDark, c.hubLight)
        drawMaterialCarWheel(Offset(frontWheelX, wheelY), wheelR, c.tireDark, c.hubLight)
    }
}

/**
 * 2. Bottom-Left 8-Lobed Wavy Scallop — Cute Compact City Micro-Hatch (facing right).
 */
internal fun DrawScope.drawMaterialCityHatchBadge(
    center: Offset,
    radius: Float,
    containerPath: Path
) {
    val containerBg = badgePaletteForSlot(1).containerBg
    drawPath(path = containerPath, color = containerBg)

    val c = resolveMaterialCarColors()
    val raw = (this as? DynamicArtworkDrawScope)?.withoutDynamicColor() ?: this

    val cx = center.x
    val cy = center.y + radius * 0.04f
    val w = radius * 1.24f
    val h = radius * 0.72f

    val wheelY = cy + h * 0.29f
    val rearWheelX = cx - w * 0.30f
    val frontWheelX = cx + w * 0.28f
    val wheelR = h * 0.135f

    with(raw) {
        drawMaterialCarGroundShadow(cx, wheelY + wheelR * 1.06f, w * 0.46f, h * 0.10f, c.groundShadow)

        // Adorable rounded bubble micro-hatch body facing right
        val body = Path().apply {
            moveTo(cx - w * 0.44f, cy + h * 0.28f)
            // Rounded upright rear tail
            cubicTo(cx - w * 0.50f, cy + h * 0.08f, cx - w * 0.46f, cy - h * 0.28f, cx - w * 0.32f, cy - h * 0.46f)
            // Tall cute dome roof
            cubicTo(cx - w * 0.18f, cy - h * 0.56f, cx + w * 0.04f, cy - h * 0.54f, cx + w * 0.16f, cy - h * 0.40f)
            // Steep rounded windshield flowing into short cute nose
            cubicTo(cx + w * 0.26f, cy - h * 0.28f, cx + w * 0.34f, cy - h * 0.14f, cx + w * 0.42f, cy - h * 0.08f)
            // Soft stubby front bumper
            cubicTo(cx + w * 0.50f, cy - h * 0.02f, cx + w * 0.50f, cy + h * 0.24f, cx + w * 0.42f, cy + h * 0.30f)
            lineTo(cx - w * 0.44f, cy + h * 0.28f)
            close()
        }
        drawPath(
            path = body,
            brush = Brush.verticalGradient(
                colors = listOf(c.bodyTop, c.bodyMid, c.bodyBottom),
                startY = cy - h * 0.56f,
                endY = cy + h * 0.30f
            )
        )

        // Small dark rear quarter window sliver on far left
        val rearCornerGlass = Path().apply {
            moveTo(cx - w * 0.41f, cy - h * 0.14f)
            cubicTo(cx - w * 0.40f, cy - h * 0.30f, cx - w * 0.36f, cy - h * 0.40f, cx - w * 0.31f, cy - h * 0.42f)
            lineTo(cx - w * 0.34f, cy - h * 0.14f)
            close()
        }
        drawPath(rearCornerGlass, color = c.windowDark)

        // Big friendly rounded dome side window
        val mainGlass = Path().apply {
            moveTo(cx - w * 0.26f, cy - h * 0.14f)
            cubicTo(cx - w * 0.26f, cy - h * 0.38f, cx - w * 0.16f, cy - h * 0.46f, cx + w * 0.02f, cy - h * 0.44f)
            cubicTo(cx + w * 0.12f, cy - h * 0.42f, cx + w * 0.22f, cy - h * 0.26f, cx + w * 0.29f, cy - h * 0.12f)
            lineTo(cx - w * 0.26f, cy - h * 0.12f)
            close()
        }
        drawPath(mainGlass, color = c.windowDark)

        // Crisp body-colored slim A-pillar divider
        drawLine(
            color = c.bodyTop,
            start = Offset(cx + w * 0.08f, cy - h * 0.44f),
            end = Offset(cx + w * 0.22f, cy - h * 0.11f),
            strokeWidth = (w * 0.032f).coerceAtLeast(1.8f)
        )

        // Cute curved door seam + handle dot + oval side mirror
        val doorSeam = Path().apply {
            moveTo(cx - w * 0.16f, cy - h * 0.10f)
            cubicTo(cx - w * 0.19f, cy + h * 0.04f, cx - w * 0.14f, cy + h * 0.18f, cx - w * 0.06f, cy + h * 0.24f)
        }
        drawPath(doorSeam, color = c.detailAccent.copy(alpha = 0.72f), style = Stroke(width = 1.4f, cap = StrokeCap.Round))
        drawRoundRect(c.detailAccent, Offset(cx - w * 0.11f, cy - h * 0.02f), Size(w * 0.065f, h * 0.055f), CornerRadius(3f, 3f))
        drawRoundRect(c.detailAccent, Offset(cx + w * 0.18f, cy - h * 0.16f), Size(w * 0.065f, h * 0.08f), CornerRadius(4f, 4f))

        // Bright cute oval front headlight & small rear taillight
        drawOval(
            color = c.headlight,
            topLeft = Offset(cx + w * 0.38f, cy - h * 0.06f),
            size = Size(w * 0.10f, h * 0.15f)
        )
        drawRoundRect(c.detailAccent, Offset(cx - w * 0.47f, cy - h * 0.04f), Size(w * 0.05f, h * 0.13f), CornerRadius(3f, 3f))

        // Wheels
        drawCircle(c.windowDark, wheelR * 1.04f, Offset(rearWheelX, wheelY))
        drawCircle(c.windowDark, wheelR * 1.04f, Offset(frontWheelX, wheelY))
        drawMaterialCarWheel(Offset(rearWheelX, wheelY), wheelR, c.tireDark, c.hubLight)
        drawMaterialCarWheel(Offset(frontWheelX, wheelY), wheelR, c.tireDark, c.hubLight)
    }
}

/**
 * 3. Top-Right Organic Pebble — Boxy Off-Road SUV with roof rack & rear spare tire (facing right).
 */
internal fun DrawScope.drawMaterialOffroadSuvBadge(
    center: Offset,
    width: Float,
    height: Float,
    containerPath: Path
) {
    val containerBg = badgePaletteForSlot(2).containerBg
    drawPath(path = containerPath, color = containerBg)

    val c = resolveMaterialCarColors()
    val raw = (this as? DynamicArtworkDrawScope)?.withoutDynamicColor() ?: this

    val cx = center.x
    val cy = center.y + height * 0.04f
    val w = width * 0.74f
    val h = height * 0.40f

    val wheelY = cy + h * 0.28f
    val rearWheelX = cx - w * 0.29f
    val frontWheelX = cx + w * 0.29f
    val wheelR = h * 0.215f

    with(raw) {
        drawMaterialCarGroundShadow(cx, wheelY + wheelR * 1.06f, w * 0.48f, h * 0.12f, c.groundShadow)

        // Signature rear-mounted spare tire on upright tailgate (far left)
        drawRoundRect(
            color = c.tireDark,
            topLeft = Offset(cx - w * 0.52f, cy - h * 0.22f),
            size = Size(w * 0.10f, h * 0.40f),
            cornerRadius = CornerRadius(5f, 5f)
        )

        // Signature roof rack rail floating on top of boxy roof
        val rackY = cy - h * 0.60f
        drawLine(c.bodyTop, Offset(cx - w * 0.34f, rackY), Offset(cx + w * 0.04f, rackY), strokeWidth = (h * 0.06f).coerceAtLeast(1.8f), cap = StrokeCap.Round)
        drawLine(c.bodyTop, Offset(cx - w * 0.28f, rackY), Offset(cx - w * 0.28f, cy - h * 0.48f), strokeWidth = 1.8f)
        drawLine(c.bodyTop, Offset(cx - w * 0.02f, rackY), Offset(cx - w * 0.02f, cy - h * 0.48f), strokeWidth = 1.8f)

        // Classic boxy off-road SUV body facing right
        val body = Path().apply {
            moveTo(cx - w * 0.45f, cy + h * 0.28f)
            // Upright vertical rear tailgate
            lineTo(cx - w * 0.45f, cy - h * 0.20f)
            lineTo(cx - w * 0.38f, cy - h * 0.48f)
            // Flat boxy SUV roofline
            lineTo(cx + w * 0.08f, cy - h * 0.48f)
            // Crisp SUV windshield
            lineTo(cx + w * 0.22f, cy - h * 0.18f)
            // Flat blocky front hood
            lineTo(cx + w * 0.44f, cy - h * 0.14f)
            // Upright square SUV grille & front bumper
            cubicTo(cx + w * 0.49f, cy - h * 0.12f, cx + w * 0.50f, cy + h * 0.04f, cx + w * 0.49f, cy + h * 0.24f)
            lineTo(cx + w * 0.44f, cy + h * 0.30f)
            lineTo(cx - w * 0.45f, cy + h * 0.28f)
            close()
        }
        drawPath(
            path = body,
            brush = Brush.verticalGradient(
                colors = listOf(c.bodyTop, c.bodyMid, c.bodyBottom),
                startY = cy - h * 0.48f,
                endY = cy + h * 0.30f
            )
        )

        // 3 crisp rectangular dark-navy SUV windows (rear cargo, rear door, front door)
        // Rear cargo window
        drawRoundRect(c.windowDark, Offset(cx - w * 0.36f, cy - h * 0.41f), Size(w * 0.14f, h * 0.23f), CornerRadius(3f, 3f))
        // Middle door window
        drawRoundRect(c.windowDark, Offset(cx - w * 0.18f, cy - h * 0.41f), Size(w * 0.15f, h * 0.23f), CornerRadius(3f, 3f))
        // Front door window (angled A-pillar)
        val frontGlass = Path().apply {
            moveTo(cx + w * 0.01f, cy - h * 0.41f)
            lineTo(cx + w * 0.08f, cy - h * 0.41f)
            lineTo(cx + w * 0.19f, cy - h * 0.18f)
            lineTo(cx + w * 0.01f, cy - h * 0.18f)
            close()
        }
        drawPath(frontGlass, color = c.windowDark)

        // Side mirror & horizontal body rub strip
        drawRoundRect(c.bodyTop, Offset(cx + w * 0.14f, cy - h * 0.23f), Size(w * 0.06f, h * 0.09f), CornerRadius(3f, 3f))
        drawLine(c.detailAccent, Offset(cx - w * 0.18f, cy + h * 0.20f), Offset(cx + w * 0.16f, cy + h * 0.20f), strokeWidth = 2f, cap = StrokeCap.Round)

        // Bright boxy SUV headlight & rear tail lamp
        drawRoundRect(c.headlight, Offset(cx + w * 0.40f, cy - h * 0.09f), Size(w * 0.085f, h * 0.13f), CornerRadius(3f, 3f))
        drawRoundRect(c.detailAccent, Offset(cx - w * 0.46f, cy - h * 0.08f), Size(w * 0.05f, h * 0.14f), CornerRadius(2.5f, 2.5f))

        // Crisp wheel wells & dark tires with bright hubs
        drawCircle(c.windowDark, wheelR * 1.08f, Offset(rearWheelX, wheelY))
        drawCircle(c.windowDark, wheelR * 1.08f, Offset(frontWheelX, wheelY))
        drawMaterialCarWheel(Offset(rearWheelX, wheelY), wheelR, c.tireDark, c.hubLight)
        drawMaterialCarWheel(Offset(frontWheelX, wheelY), wheelR, c.tireDark, c.hubLight)
    }
}

/**
 * 4. Bottom-Right 4-Petal Clover — Sporty Winged Hot-Hatch (facing right).
 */
internal fun DrawScope.drawMaterialHotHatchBadge(
    center: Offset,
    radius: Float,
    containerPath: Path
) {
    val containerBg = badgePaletteForSlot(3).containerBg
    drawPath(path = containerPath, color = containerBg)

    val c = resolveMaterialCarColors()
    val raw = (this as? DynamicArtworkDrawScope)?.withoutDynamicColor() ?: this

    val cx = center.x
    val cy = center.y + radius * 0.06f
    val w = radius * 1.32f
    val h = radius * 0.62f

    val wheelY = cy + h * 0.28f
    val rearWheelX = cx - w * 0.30f
    val frontWheelX = cx + w * 0.29f
    val wheelR = h * 0.150f

    with(raw) {
        drawMaterialCarGroundShadow(cx, wheelY + wheelR * 1.06f, w * 0.48f, h * 0.11f, c.groundShadow)

        // Iconic aggressive angled rear roof/rally wing spoiler (upper-left)
        val wing = Path().apply {
            moveTo(cx - w * 0.36f, cy - h * 0.26f)
            lineTo(cx - w * 0.49f, cy - h * 0.56f)
            lineTo(cx - w * 0.38f, cy - h * 0.54f)
            lineTo(cx - w * 0.29f, cy - h * 0.36f)
            close()
        }
        drawPath(
            path = wing,
            brush = Brush.verticalGradient(
                colors = listOf(c.bodyTop, c.detailAccent),
                startY = cy - h * 0.56f,
                endY = cy - h * 0.26f
            )
        )

        // Sleek sporty hot-hatch body facing right
        val body = Path().apply {
            moveTo(cx - w * 0.46f, cy + h * 0.26f)
            // Compact aggressive rear bumper & sloped hatch
            cubicTo(cx - w * 0.49f, cy + h * 0.08f, cx - w * 0.46f, cy - h * 0.14f, cx - w * 0.34f, cy - h * 0.40f)
            // Sporty gently arched hatchback roof
            cubicTo(cx - w * 0.20f, cy - h * 0.52f, cx + w * 0.02f, cy - h * 0.50f, cx + w * 0.12f, cy - h * 0.38f)
            // Steep raked windshield
            lineTo(cx + w * 0.27f, cy - h * 0.14f)
            // Low aggressive sloping hood
            cubicTo(cx + w * 0.38f, cy - h * 0.12f, cx + w * 0.48f, cy - h * 0.02f, cx + w * 0.49f, cy + h * 0.14f)
            lineTo(cx + w * 0.47f, cy + h * 0.28f)
            lineTo(cx - w * 0.46f, cy + h * 0.26f)
            close()
        }
        drawPath(
            path = body,
            brush = Brush.verticalGradient(
                colors = listOf(c.bodyTop, c.bodyMid, c.bodyBottom),
                startY = cy - h * 0.52f,
                endY = cy + h * 0.28f
            )
        )

        // Sporty dark lower side skirt & front chin splitter bar
        drawLine(
            color = c.windowDark,
            start = Offset(cx - w * 0.46f, cy + h * 0.26f),
            end = Offset(cx + w * 0.48f, cy + h * 0.27f),
            strokeWidth = (h * 0.075f).coerceAtLeast(1.8f),
            cap = StrokeCap.Round
        )

        // Tapered sporty 2-pane dark side glasshouse
        val glass = Path().apply {
            moveTo(cx - w * 0.30f, cy - h * 0.14f)
            cubicTo(cx - w * 0.26f, cy - h * 0.36f, cx - w * 0.12f, cy - h * 0.44f, cx + w * 0.06f, cy - h * 0.40f)
            lineTo(cx + w * 0.23f, cy - h * 0.13f)
            close()
        }
        drawPath(glass, color = c.windowDark)

        // Slim B-pillar & tiny front mirror
        drawLine(c.bodyTop, Offset(cx - w * 0.04f, cy - h * 0.42f), Offset(cx - w * 0.02f, cy - h * 0.12f), strokeWidth = (w * 0.026f).coerceAtLeast(1.6f))
        drawRoundRect(c.detailAccent, Offset(cx + w * 0.13f, cy - h * 0.18f), Size(w * 0.06f, h * 0.08f), CornerRadius(3f, 3f))

        // Subtle sporty side door crease
        drawLine(c.detailAccent.copy(alpha = 0.72f), Offset(cx - w * 0.18f, cy + h * 0.08f), Offset(cx + w * 0.12f, cy + h * 0.02f), strokeWidth = 1.5f, cap = StrokeCap.Round)

        // Sharp swept white headlight & dark rear taillight notch
        val headlight = Path().apply {
            moveTo(cx + w * 0.35f, cy - h * 0.08f)
            lineTo(cx + w * 0.48f, cy + h * 0.01f)
            lineTo(cx + w * 0.45f, cy + h * 0.09f)
            lineTo(cx + w * 0.37f, cy + h * 0.03f)
            close()
        }
        drawPath(headlight, color = c.headlight)
        drawRoundRect(c.windowDark, Offset(cx - w * 0.47f, cy - h * 0.14f), Size(w * 0.06f, h * 0.12f), CornerRadius(3f, 3f))

        // Wheels
        drawCircle(c.windowDark, wheelR * 1.04f, Offset(rearWheelX, wheelY))
        drawCircle(c.windowDark, wheelR * 1.04f, Offset(frontWheelX, wheelY))
        drawMaterialCarWheel(Offset(rearWheelX, wheelY), wheelR, c.tireDark, c.hubLight)
        drawMaterialCarWheel(Offset(frontWheelX, wheelY), wheelR, c.tireDark, c.hubLight)
    }
}
