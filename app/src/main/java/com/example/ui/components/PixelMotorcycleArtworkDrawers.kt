package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

// =============================================================================
// 1. MATERIAL MOTORCYCLES (Clean rounded flat vector side profiles)
// =============================================================================

/**
 * Draws a clean Material 3 side-profile motorcycle tailored to each of the 4 badge slots:
 * - Slot 0: Classic Street / Naked Motorcycle (matches the Select Vehicle hero bike)
 * - Slot 1: Sleek Sportbike
 * - Slot 2: Low-Slung Retro Cruiser
 * - Slot 3: Friendly Urban Scooter
 */
internal fun DrawScope.drawMaterialMotorcycleBadge(
    center: Offset,
    containerWidth: Float,
    containerHeight: Float,
    containerPath: Path,
    slot: Int,
    scaleMultiplier: Float = 1f
) {
    val p = badgePaletteForSlot(slot)
    drawPath(path = containerPath, color = p.containerBg)

    val cx = center.x
    val cy = center.y + containerHeight * 0.06f
    val w = containerWidth * 0.78f * scaleMultiplier
    val h = containerHeight * 0.48f * scaleMultiplier

    val wheelY = cy + h * 0.28f
    val rearWheelX = cx - w * 0.30f
    val frontWheelX = cx + w * 0.30f
    val wheelR = if (slot == 3) h * 0.21f else h * 0.24f

    // Ground road strip touching bottom of tires
    drawRoundRect(
        color = p.roadColor,
        topLeft = Offset(cx - w * 0.55f, wheelY + wheelR),
        size = Size(w * 1.10f, h * 0.14f),
        cornerRadius = CornerRadius(4f, 4f)
    )

    when (slot) {
        // Slot 0: Classic Street / Naked bike
        0 -> drawMaterialStreetBike(cx, cy, w, h, rearWheelX, frontWheelX, wheelY, wheelR, p)
        // Slot 1: Sportbike
        1 -> drawMaterialSportBike(cx, cy, w, h, rearWheelX, frontWheelX, wheelY, wheelR, p)
        // Slot 2: Cruiser / Roadster
        2 -> drawMaterialCruiserBike(cx, cy, w, h, rearWheelX, frontWheelX, wheelY, wheelR, p)
        // Slot 3: Retro Scooter
        else -> drawMaterialScooter(cx, cy, w, h, rearWheelX, frontWheelX, wheelY, wheelR, p)
    }
}

private fun DrawScope.drawMaterialBikeWheels(
    rearX: Float,
    frontX: Float,
    wheelY: Float,
    wheelR: Float,
    tireColor: Color,
    rimColor: Color,
    hubColor: Color
) {
    for (wx in floatArrayOf(rearX, frontX)) {
        drawCircle(color = tireColor, radius = wheelR, center = Offset(wx, wheelY))
        drawCircle(color = rimColor, radius = wheelR * 0.58f, center = Offset(wx, wheelY))
        drawCircle(color = hubColor, radius = wheelR * 0.22f, center = Offset(wx, wheelY))
    }
}

private fun DrawScope.drawMaterialStreetBike(
    cx: Float, cy: Float, w: Float, h: Float,
    rearX: Float, frontX: Float, wheelY: Float, wheelR: Float,
    p: BadgePalette
) {
    // Tires & rims
    drawMaterialBikeWheels(rearX, frontX, wheelY, wheelR, p.darkAccent, p.rimColor, p.darkAccent)

    // Front telescopic fork & rear swingarm
    drawLine(p.darkAccent, Offset(cx + w * 0.18f, cy - h * 0.34f), Offset(frontX, wheelY), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
    drawLine(p.darkAccent, Offset(rearX, wheelY), Offset(cx - w * 0.04f, cy + h * 0.14f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)

    // Engine core block
    drawRoundRect(
        color = p.bodyShadow,
        topLeft = Offset(cx - w * 0.14f, cy - h * 0.04f),
        size = Size(w * 0.26f, h * 0.30f),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // Clean angled exhaust muffler
    drawLine(
        color = p.rimColor,
        start = Offset(cx - w * 0.02f, cy + h * 0.24f),
        end = Offset(cx - w * 0.36f, cy + h * 0.06f),
        strokeWidth = w * 0.065f,
        cap = StrokeCap.Round
    )

    // Sculpted teardrop fuel tank & stepped seat tail
    val tankAndTail = Path().apply {
        moveTo(cx - w * 0.44f, cy - h * 0.14f) // Tail tip
        lineTo(cx - w * 0.22f, cy - h * 0.14f) // Rear passenger seat
        cubicTo(cx - w * 0.14f, cy - h * 0.06f, cx - w * 0.04f, cy - h * 0.06f, cx + w * 0.02f, cy - h * 0.14f) // Rider dip
        cubicTo(cx + w * 0.06f, cy - h * 0.30f, cx + w * 0.18f, cy - h * 0.32f, cx + w * 0.24f, cy - h * 0.18f) // Rounded tank
        lineTo(cx + w * 0.16f, cy - h * 0.02f)
        lineTo(cx - w * 0.26f, cy - h * 0.02f)
        close()
    }
    drawPath(tankAndTail, color = p.bodyColor)

    // Handlebar & round classic headlamp
    drawLine(p.darkAccent, Offset(cx + w * 0.18f, cy - h * 0.34f), Offset(cx + w * 0.10f, cy - h * 0.44f), strokeWidth = w * 0.042f, cap = StrokeCap.Round)
    drawCircle(color = p.lightAccent, radius = h * 0.11f, center = Offset(cx + w * 0.27f, cy - h * 0.26f))
    drawCircle(color = p.darkAccent, radius = h * 0.11f, center = Offset(cx + w * 0.27f, cy - h * 0.26f), style = Stroke(width = 1.8f))
}

private fun DrawScope.drawMaterialSportBike(
    cx: Float, cy: Float, w: Float, h: Float,
    rearX: Float, frontX: Float, wheelY: Float, wheelR: Float,
    p: BadgePalette
) {
    drawMaterialBikeWheels(rearX, frontX, wheelY, wheelR, p.darkAccent, p.rimColor, p.darkAccent)

    // Fork & swingarm
    drawLine(p.darkAccent, Offset(cx + w * 0.20f, cy - h * 0.26f), Offset(frontX, wheelY), strokeWidth = w * 0.052f, cap = StrokeCap.Round)
    drawLine(p.darkAccent, Offset(rearX, wheelY), Offset(cx - w * 0.04f, cy + h * 0.16f), strokeWidth = w * 0.052f, cap = StrokeCap.Round)

    // Upswept racing muffler
    drawLine(p.rimColor, Offset(cx - w * 0.06f, cy + h * 0.24f), Offset(cx - w * 0.36f, cy - h * 0.04f), strokeWidth = w * 0.058f, cap = StrokeCap.Round)

    // Full aerodynamic sport fairing & sharp upswept tail
    val fairing = Path().apply {
        moveTo(cx - w * 0.45f, cy - h * 0.26f) // Sharp high tail
        lineTo(cx - w * 0.22f, cy - h * 0.14f)
        cubicTo(cx - w * 0.12f, cy - h * 0.06f, cx - w * 0.04f, cy - h * 0.06f, cx + w * 0.02f, cy - h * 0.16f)
        cubicTo(cx + w * 0.10f, cy - h * 0.30f, cx + w * 0.24f, cy - h * 0.34f, cx + w * 0.36f, cy - h * 0.18f) // Nose cone
        lineTo(cx + w * 0.28f, cy + h * 0.06f) // Side fairing
        lineTo(cx + w * 0.10f, cy + h * 0.26f) // Belly pan
        lineTo(cx - w * 0.14f, cy + h * 0.22f)
        lineTo(cx - w * 0.24f, cy - h * 0.02f)
        close()
    }
    drawPath(fairing, color = p.bodyColor)

    // Tinted sport windscreen bubble
    val screen = Path().apply {
        moveTo(cx + w * 0.16f, cy - h * 0.30f)
        cubicTo(cx + w * 0.22f, cy - h * 0.44f, cx + w * 0.30f, cy - h * 0.38f, cx + w * 0.34f, cy - h * 0.22f)
        close()
    }
    drawPath(screen, color = p.windowColor)

    // Sharp sport headlight slit
    drawLine(p.lightAccent, Offset(cx + w * 0.29f, cy - h * 0.15f), Offset(cx + w * 0.36f, cy - h * 0.17f), strokeWidth = 3f, cap = StrokeCap.Round)
}

private fun DrawScope.drawMaterialCruiserBike(
    cx: Float, cy: Float, w: Float, h: Float,
    rearX: Float, frontX: Float, wheelY: Float, wheelR: Float,
    p: BadgePalette
) {
    drawMaterialBikeWheels(rearX - w * 0.02f, frontX + w * 0.03f, wheelY, wheelR, p.darkAccent, p.rimColor, p.darkAccent)

    // Long raked front cruiser fork
    drawLine(p.rimColor, Offset(cx + w * 0.14f, cy - h * 0.36f), Offset(frontX + w * 0.03f, wheelY), strokeWidth = w * 0.052f, cap = StrokeCap.Round)

    // V-twin engine silhouette
    drawRoundRect(p.bodyShadow, Offset(cx - w * 0.13f, cy - h * 0.02f), Size(w * 0.26f, h * 0.28f), CornerRadius(6f, 6f))

    // Low horizontal twin cruiser exhaust pipe
    drawLine(p.lightAccent, Offset(cx + w * 0.04f, cy + h * 0.24f), Offset(cx - w * 0.38f, cy + h * 0.24f), strokeWidth = w * 0.058f, cap = StrokeCap.Round)

    // Swept rear fender + low solo saddle + teardrop peanut tank
    val cruiserBody = Path().apply {
        moveTo(cx - w * 0.44f, cy + h * 0.02f)
        cubicTo(cx - w * 0.38f, cy - h * 0.10f, cx - w * 0.24f, cy - h * 0.10f, cx - w * 0.16f, cy + h * 0.04f)
        lineTo(cx - w * 0.04f, cy + h * 0.04f) // Low saddle
        cubicTo(cx + w * 0.02f, cy - h * 0.24f, cx + w * 0.16f, cy - h * 0.30f, cx + w * 0.22f, cy - h * 0.14f) // Peanut tank
        lineTo(cx + w * 0.10f, cy + h * 0.06f)
        lineTo(cx - w * 0.34f, cy + h * 0.06f)
        close()
    }
    drawPath(cruiserBody, color = p.bodyColor)

    // Swept-back cruiser bars & chrome bullet headlamp
    drawLine(p.rimColor, Offset(cx + w * 0.14f, cy - h * 0.36f), Offset(cx + w * 0.02f, cy - h * 0.44f), strokeWidth = w * 0.042f, cap = StrokeCap.Round)
    drawCircle(p.lightAccent, radius = h * 0.11f, center = Offset(cx + w * 0.24f, cy - h * 0.24f))
}

private fun DrawScope.drawMaterialScooter(
    cx: Float, cy: Float, w: Float, h: Float,
    rearX: Float, frontX: Float, wheelY: Float, wheelR: Float,
    p: BadgePalette
) {
    drawMaterialBikeWheels(rearX, frontX, wheelY, wheelR, p.darkAccent, p.rimColor, p.darkAccent)

    // Classic Vespa-style rounded step-through scooter silhouette
    val scooterBody = Path().apply {
        moveTo(cx - w * 0.42f, cy + h * 0.14f)
        // Rounded retro rear cowl
        cubicTo(cx - w * 0.46f, cy - h * 0.10f, cx - w * 0.32f, cy - h * 0.22f, cx - w * 0.10f, cy - h * 0.18f)
        // Step-through curve down to floorboard
        lineTo(cx - w * 0.04f, cy + h * 0.12f)
        lineTo(cx + w * 0.14f, cy + h * 0.12f)
        // Upright curved front leg shield
        cubicTo(cx + w * 0.16f, cy - h * 0.08f, cx + w * 0.18f, cy - h * 0.26f, cx + w * 0.22f, cy - h * 0.38f)
        lineTo(cx + w * 0.28f, cy - h * 0.38f)
        // Front apron + fender
        cubicTo(cx + w * 0.32f, cy - h * 0.14f, cx + w * 0.34f, cy + h * 0.06f, cx + w * 0.28f, cy + h * 0.22f)
        lineTo(cx - w * 0.14f, cy + h * 0.22f)
        close()
    }
    drawPath(scooterBody, color = p.bodyColor)

    // Soft rounded seat pad
    drawRoundRect(
        color = p.darkAccent,
        topLeft = Offset(cx - w * 0.34f, cy - h * 0.24f),
        size = Size(w * 0.28f, h * 0.10f),
        cornerRadius = CornerRadius(6f, 6f)
    )
    // Round retro headlamp & handlebar stem
    drawCircle(p.lightAccent, radius = h * 0.10f, center = Offset(cx + w * 0.29f, cy - h * 0.36f))
    drawLine(p.darkAccent, Offset(cx + w * 0.20f, cy - h * 0.36f), Offset(cx + w * 0.12f, cy - h * 0.42f), strokeWidth = w * 0.042f, cap = StrokeCap.Round)
}

// =============================================================================
// 2. CINEMATIC MOTORCYCLES (Dynamic action motorcycles with speed streaks & depth)
// =============================================================================

internal fun DrawScope.drawCinematicMotorcycleBadge(
    center: Offset,
    containerWidth: Float,
    containerHeight: Float,
    containerPath: Path,
    slot: Int,
    scaleMultiplier: Float = 1f
) {
    val p = badgePaletteForSlot(slot)
    drawPath(path = containerPath, color = p.containerBg)

    val cx = center.x
    val cy = center.y + containerHeight * 0.06f
    val w = containerWidth * 0.84f * scaleMultiplier
    val h = containerHeight * 0.48f * scaleMultiplier

    val wheelY = cy + h * 0.28f
    val rearWheelX = cx - w * 0.29f
    val frontWheelX = cx + w * 0.29f
    val wheelR = h * 0.24f

    // Ground strip
    drawRoundRect(
        color = p.roadColor,
        topLeft = Offset(cx - w * 0.56f, wheelY + wheelR),
        size = Size(w * 1.12f, h * 0.14f),
        cornerRadius = CornerRadius(4f, 4f)
    )

    // Dynamic Cinematic Speed Streaks behind the speeding bike
    drawLine(p.lightAccent.copy(alpha = 0.85f), Offset(cx - w * 0.54f, cy - h * 0.46f), Offset(cx + w * 0.10f, cy - h * 0.46f), strokeWidth = 2.8f, cap = StrokeCap.Round)
    drawLine(p.lightAccent.copy(alpha = 0.55f), Offset(cx - w * 0.52f, cy - h * 0.24f), Offset(cx - w * 0.22f, cy - h * 0.24f), strokeWidth = 2.2f, cap = StrokeCap.Round)
    drawLine(p.darkAccent.copy(alpha = 0.35f), Offset(cx - w * 0.50f, cy + h * 0.42f), Offset(cx - w * 0.12f, cy + h * 0.42f), strokeWidth = 2.2f, cap = StrokeCap.Round)

    // Detailed wheels with brake discs
    for (wx in floatArrayOf(rearWheelX, frontWheelX)) {
        drawCircle(color = p.darkAccent, radius = wheelR, center = Offset(wx, wheelY))
        drawCircle(color = p.rimColor, radius = wheelR * 0.62f, center = Offset(wx, wheelY))
        drawCircle(color = p.darkAccent, radius = wheelR * 0.48f, center = Offset(wx, wheelY))
        drawCircle(color = p.lightAccent.copy(alpha = 0.7f), radius = wheelR * 0.32f, center = Offset(wx, wheelY), style = Stroke(width = 1.6f))
        drawCircle(color = p.rimColor, radius = wheelR * 0.16f, center = Offset(wx, wheelY))
    }

    // Headlight beam cone (dynamic cinematic flare!)
    val beam = Path().apply {
        moveTo(cx + w * 0.34f, cy - h * 0.22f)
        lineTo(cx + w * 0.58f, cy - h * 0.32f)
        lineTo(cx + w * 0.58f, cy - h * 0.08f)
        close()
    }
    drawPath(beam, color = p.lightAccent.copy(alpha = 0.28f))

    // Draw distinct dynamic bike silhouette per slot with layered highlights
    when (slot) {
        0 -> drawMaterialStreetBike(cx, cy, w, h, rearWheelX, frontWheelX, wheelY, wheelR, p)
        1 -> drawMaterialSportBike(cx, cy, w, h, rearWheelX, frontWheelX, wheelY, wheelR, p)
        2 -> {
            // Adventure / Touring bike: tall beak + windscreen + rear rack
            drawMaterialStreetBike(cx, cy, w, h, rearWheelX, frontWheelX, wheelY, wheelR, p)
            // Tall adventure windscreen & front beak
            drawLine(p.windowColor, Offset(cx + w * 0.22f, cy - h * 0.28f), Offset(cx + w * 0.16f, cy - h * 0.48f), strokeWidth = 3.2f, cap = StrokeCap.Round)
            drawLine(p.bodyHighlight, Offset(cx + w * 0.24f, cy - h * 0.14f), Offset(cx + w * 0.42f, cy - h * 0.10f), strokeWidth = 3.4f, cap = StrokeCap.Round)
            // Compact top box on tail
            drawRoundRect(p.bodyShadow, Offset(cx - w * 0.45f, cy - h * 0.36f), Size(w * 0.18f, h * 0.18f), CornerRadius(4f, 4f))
        }
        else -> {
            // Cafe racer: sculpted racer hump tail + low clip-on cowl
            drawMaterialSportBike(cx, cy, w, h, rearWheelX, frontWheelX, wheelY, wheelR, p)
            drawCircle(p.lightAccent, radius = h * 0.095f, center = Offset(cx + w * 0.34f, cy - h * 0.20f))
        }
    }

    // Crisp specular highlight streak across tank/fairing
    drawLine(
        color = p.bodyHighlight,
        start = Offset(cx - w * 0.02f, cy - h * 0.20f),
        end = Offset(cx + w * 0.20f, cy - h * 0.24f),
        strokeWidth = 2.6f,
        cap = StrokeCap.Round
    )
}

// =============================================================================
// 3. CAPY MOTORCYCLES (True-color Capybaras riding 4 fun motorcycles!)
// =============================================================================

internal fun DrawScope.drawCapyMotorcycleBadge(
    center: Offset,
    containerWidth: Float,
    containerHeight: Float,
    containerPath: Path,
    slot: Int,
    scaleMultiplier: Float = 1f
) {
    val dynamicScope = this as? DynamicArtworkDrawScope
    val bgColor = when (slot) {
        0 -> Color(0xFFB4C8A2)
        1 -> Color(0xFFBAC5B0)
        2 -> Color(0xFF3F542A)
        else -> dynamicScope?.contrastSafeBackdrop(Color(0xFFFAF2DC), avoidHueDegrees = 212f)
            ?: Color(0xFFFAF2DC)
    }
    val roadColor = when (slot) {
        0 -> Color(0xFFA2B88F)
        1 -> Color(0xFFA8B49E)
        2 -> Color(0xFF2C3E1C)
        else -> dynamicScope?.contrastSafeBackdrop(Color(0xFFE8DFC8), avoidHueDegrees = 212f)
            ?: Color(0xFFE8DFC8)
    }

    // Harmonized container & ground road
    drawPath(path = containerPath, color = bgColor)

    val cx = center.x
    val cy = center.y + containerHeight * 0.09f
    val w = containerWidth * 0.80f * scaleMultiplier
    val h = containerHeight * 0.44f * scaleMultiplier

    val wheelY = cy + h * 0.28f
    val rearX = cx - w * 0.29f
    val frontX = cx + w * 0.29f
    val wheelR = h * 0.23f

    drawRoundRect(
        color = roadColor,
        topLeft = Offset(cx - w * 0.54f, wheelY + wheelR),
        size = Size(w * 1.08f, h * 0.16f),
        cornerRadius = CornerRadius(4f, 4f)
    )

    // Render Capybara + Motorcycle in exact crisp true colors
    val trueColorScope = dynamicScope?.withoutDynamicColor() ?: this
    with(trueColorScope) {
        val (bikePrimary, bikeDark, bikeAccent) = when (slot) {
            0 -> Triple(Color(0xFFE53935), Color(0xFFB71C1C), Color(0xFFFFF8E1)) // Red retro scooter/roadster
            1 -> Triple(Color(0xFFFFC107), Color(0xFFF57F17), Color(0xFFFFFDE7)) // Yellow sportbike
            2 -> Triple(Color(0xFF263238), Color(0xFF102027), Color(0xFFCFD8DC)) // Dark luxury cruiser
            else -> Triple(Color(0xFF1E88E5), Color(0xFF0D47A1), Color(0xFFE3F2FD)) // Blue streetfighter
        }

        // Cheerful breeze / smoke effects
        if (slot == 3) {
            // Little turbo exhaust puffs behind the blue streetfighter!
            drawCircle(Color(0xFFF5F5F5).copy(alpha = 0.88f), h * 0.11f, Offset(cx - w * 0.46f, cy + h * 0.14f))
            drawCircle(Color(0xFFF5F5F5).copy(alpha = 0.72f), h * 0.08f, Offset(cx - w * 0.54f, cy + h * 0.04f))
        } else {
            drawLine(Color(0xFFFAF4EB).copy(alpha = 0.80f), Offset(cx - w * 0.48f, cy - h * 0.62f), Offset(cx - w * 0.14f, cy - h * 0.62f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawLine(Color(0xFFFAF4EB).copy(alpha = 0.55f), Offset(cx - w * 0.44f, cy - h * 0.44f), Offset(cx - w * 0.24f, cy - h * 0.44f), strokeWidth = 2f, cap = StrokeCap.Round)
        }

        // Wheels
        for (wx in floatArrayOf(rearX, frontX)) {
            drawCircle(Color(0xFF1C1C1C), wheelR, Offset(wx, wheelY))
            drawCircle(Color(0xFFCFD8DC), wheelR * 0.54f, Offset(wx, wheelY))
            drawCircle(Color(0xFF263238), wheelR * 0.20f, Offset(wx, wheelY))
        }

        // Fork, swingarm, engine & exhaust
        drawLine(Color(0xFF90A4AE), Offset(cx + w * 0.18f, cy - h * 0.28f), Offset(frontX, wheelY), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
        drawLine(Color(0xFF455A64), Offset(rearX, wheelY), Offset(cx - w * 0.04f, cy + h * 0.16f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
        drawRoundRect(Color(0xFF37474F), Offset(cx - w * 0.14f, cy - h * 0.02f), Size(w * 0.26f, h * 0.26f), CornerRadius(5f, 5f))
        drawLine(Color(0xFFCFD8DC), Offset(cx - w * 0.02f, cy + h * 0.22f), Offset(cx - w * 0.36f, cy + h * 0.08f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)

        // Colorful motorcycle body & fuel tank
        val bikeBody = Path().apply {
            moveTo(cx - w * 0.42f, cy - h * 0.10f)
            lineTo(cx - w * 0.18f, cy - h * 0.12f)
            lineTo(cx + w * 0.04f, cy - h * 0.12f)
            cubicTo(cx + w * 0.08f, cy - h * 0.28f, cx + w * 0.20f, cy - h * 0.30f, cx + w * 0.26f, cy - h * 0.14f)
            lineTo(cx + w * 0.16f, cy + h * 0.04f)
            lineTo(cx - w * 0.28f, cy + h * 0.04f)
            close()
        }
        drawPath(bikeBody, color = bikePrimary)
        drawPath(bikeBody, color = bikeDark, style = Stroke(width = 1.6f, join = StrokeJoin.Round))

        // Seat & glowing round headlight
        drawRoundRect(Color(0xFF212121), Offset(cx - w * 0.28f, cy - h * 0.17f), Size(w * 0.28f, h * 0.08f), CornerRadius(4f, 4f))
        drawCircle(bikeAccent, h * 0.10f, Offset(cx + w * 0.28f, cy - h * 0.22f))
        drawLine(Color(0xFF37474F), Offset(cx + w * 0.18f, cy - h * 0.28f), Offset(cx + w * 0.11f, cy - h * 0.38f), strokeWidth = w * 0.042f, cap = StrokeCap.Round)

        // ADORABLE CAPYBARA RIDER sitting proudly on the bike facing right!
        drawCapybaraMotoRider(
            cx = cx - w * 0.02f,
            cy = cy - h * 0.42f,
            w = w,
            h = h,
            wearingGlasses = slot == 1,
            hasYuzu = slot == 0 || slot == 2
        )
    }
}

/**
 * Draws the cute golden-brown Capybara riding a motorcycle (facing right, little paws holding handlebars).
 */
private fun DrawScope.drawCapybaraMotoRider(
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    wearingGlasses: Boolean,
    hasYuzu: Boolean
) {
    // Chubby seated Capybara body
    drawRoundRect(
        color = Color(0xFFA06535),
        topLeft = Offset(cx - w * 0.16f, cy + h * 0.04f),
        size = Size(w * 0.24f, h * 0.28f),
        cornerRadius = CornerRadius(10f, 10f)
    )
    // Little paw reaching forward to the handlebar
    drawLine(
        color = Color(0xFF8D5529),
        start = Offset(cx + w * 0.02f, cy + h * 0.14f),
        end = Offset(cx + w * 0.14f, cy + h * 0.05f),
        strokeWidth = w * 0.055f,
        cap = StrokeCap.Round
    )

    // Cupped ear on top-rear of head
    val ear = Path().apply {
        moveTo(cx - w * 0.08f, cy - h * 0.16f)
        cubicTo(cx - w * 0.13f, cy - h * 0.28f, cx - w * 0.04f, cy - h * 0.28f, cx - w * 0.02f, cy - h * 0.16f)
        close()
    }
    drawPath(ear, color = Color(0xFF7A4A28))
    drawCircle(Color(0xFFF48FB1), h * 0.028f, Offset(cx - w * 0.065f, cy - h * 0.20f))

    // Signature flat-top blocky Capybara head facing right
    val head = Path().apply {
        moveTo(cx - w * 0.10f, cy - h * 0.18f) // Rear skull
        lineTo(cx + w * 0.05f, cy - h * 0.18f) // Flat top
        lineTo(cx + w * 0.16f, cy - h * 0.09f) // Snout bridge
        lineTo(cx + w * 0.17f, cy + h * 0.05f) // Blunt nose front
        cubicTo(cx + w * 0.15f, cy + h * 0.12f, cx + w * 0.04f, cy + h * 0.14f, cx - w * 0.06f, cy + h * 0.10f)
        close()
    }
    drawPath(head, color = Color(0xFFB87843))

    // Darker snout muzzle
    val muzzle = Path().apply {
        moveTo(cx + w * 0.05f, cy - h * 0.06f)
        lineTo(cx + w * 0.16f, cy - h * 0.09f)
        lineTo(cx + w * 0.17f, cy + h * 0.05f)
        cubicTo(cx + w * 0.14f, cy + h * 0.11f, cx + w * 0.06f, cy + h * 0.12f, cx + w * 0.03f, cy + h * 0.06f)
        close()
    }
    drawPath(muzzle, color = Color(0xFF754522))

    // Dark rodent nose & gentle smile
    drawRoundRect(Color(0xFF24140A), Offset(cx + w * 0.14f, cy - h * 0.06f), Size(w * 0.035f, h * 0.065f), CornerRadius(2f, 2f))
    val smile = Path().apply {
        moveTo(cx + w * 0.16f, cy + h * 0.04f)
        quadraticTo(cx + w * 0.10f, cy + h * 0.08f, cx + w * 0.06f, cy + h * 0.04f)
    }
    drawPath(smile, color = Color(0xFF24140A), style = Stroke(width = 2f, cap = StrokeCap.Round))

    // Rosy cheek blush
    drawCircle(Color(0xFFFF8A80).copy(alpha = 0.60f), h * 0.042f, Offset(cx + w * 0.03f, cy + h * 0.03f))

    // Eyes OR Cool Sunglasses
    if (wearingGlasses) {
        drawRoundRect(Color(0xFF111111), Offset(cx - w * 0.03f, cy - h * 0.14f), Size(w * 0.11f, h * 0.09f), CornerRadius(3f, 3f))
        drawLine(Color(0xFF111111), Offset(cx - w * 0.09f, cy - h * 0.12f), Offset(cx - w * 0.03f, cy - h * 0.11f), strokeWidth = 2f)
        drawLine(Color.White.copy(alpha = 0.75f), Offset(cx - w * 0.01f, cy - h * 0.12f), Offset(cx + w * 0.04f, cy - h * 0.07f), strokeWidth = 1.6f, cap = StrokeCap.Round)
    } else {
        val eye = Path().apply {
            moveTo(cx - w * 0.02f, cy - h * 0.09f)
            quadraticTo(cx + w * 0.01f, cy - h * 0.13f, cx + w * 0.04f, cy - h * 0.09f)
        }
        drawPath(eye, color = Color(0xFF24140A), style = Stroke(width = 2.2f, cap = StrokeCap.Round))
    }

    // Iconic little golden Yuzu fruit balanced on head
    if (hasYuzu) {
        val yuzuCenter = Offset(cx - w * 0.01f, cy - h * 0.25f)
        drawCircle(Color(0xFFFFB300), h * 0.068f, yuzuCenter)
        drawCircle(Color(0xFF24140A), h * 0.068f, yuzuCenter, style = Stroke(width = 1.4f))
        drawLine(Color(0xFF4CAF50), Offset(yuzuCenter.x, yuzuCenter.y - h * 0.06f), Offset(yuzuCenter.x + w * 0.04f, yuzuCenter.y - h * 0.11f), strokeWidth = 2.4f, cap = StrokeCap.Round)
    }
}
