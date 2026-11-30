package com.example.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Expressive Material 3 icon container shapes used when the "Fun settings icons"
 * developer option is enabled, as well as in the Background Auto-Save Setup card.
 *
 * Ordered so consecutive entries belong to completely different geometric families
 * (flower, pinched clover, starburst gear, flat-edged pentagon, 8-point star,
 * arch shield, 10-lobe cookie, 4-point diamond quatrefoil).
 */
enum class FunSettingsIconShapeType {
    WAVY_FLOWER_6,
    CLOVER_4,
    STARBURST_12,
    ROUNDED_PENTAGON,
    OCTAGRAM_STAR_8,
    ROUNDED_SHIELD_ARCH,
    WAVY_COOKIE_10,
    DIAMOND_QUATREFOIL
}

/**
 * Returns the expressive [Shape] for a given sequential [index] so that two items
 * one above the other never share the same shape.
 */
fun getSettingsIconContainerShapeForIndex(
    enabled: Boolean,
    index: Int,
    defaultCornerDp: Int = 18
): Shape {
    if (!enabled) {
        return RoundedCornerShape(defaultCornerDp.dp)
    }
    val values = FunSettingsIconShapeType.entries
    val safeIndex = ((index % values.size) + values.size) % values.size
    return FunSettingsGeometricShape(values[safeIndex])
}

/**
 * Returns the expressive [Shape] when [enabled] is true, or the default [RoundedCornerShape]
 * when [enabled] is false.
 */
fun getSettingsIconContainerShape(
    enabled: Boolean,
    shapeType: FunSettingsIconShapeType,
    defaultCornerDp: Int = 18
): Shape {
    if (!enabled) {
        return RoundedCornerShape(defaultCornerDp.dp)
    }
    return FunSettingsGeometricShape(shapeType)
}

private class FunSettingsGeometricShape(
    private val shapeType: FunSettingsIconShapeType
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = buildFunSettingsShapePath(shapeType, size)
        return Outline.Generic(path)
    }
}

private fun buildFunSettingsShapePath(
    shapeType: FunSettingsIconShapeType,
    size: Size
): Path {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val minDim = min(size.width, size.height)
    val twoPi = (2.0 * PI).toFloat()
    val halfPi = (PI / 2.0).toFloat()

    return when (shapeType) {
        FunSettingsIconShapeType.WAVY_FLOWER_6 -> {
            // 6-lobed wavy scalloped flower ("Home and navigation" / "Συνδρομές")
            buildPolarModulatedPath(
                cx = cx,
                cy = cy,
                baseRadius = minDim * 0.45f,
                steps = 360
            ) { theta ->
                1f + 0.095f * cos(6f * (theta + halfPi)) - 0.012f * cos(12f * (theta + halfPi))
            }
        }

        FunSettingsIconShapeType.CLOVER_4 -> {
            // 4-lobed pinched pillow / clover with 4 diagonal corner lobes and concave sides ("Video feed")
            buildPolarModulatedPath(
                cx = cx,
                cy = cy,
                baseRadius = minDim * 0.45f,
                steps = 360
            ) { theta ->
                1f - 0.125f * cos(4f * theta) + 0.018f * cos(8f * theta)
            }
        }

        FunSettingsIconShapeType.STARBURST_12 -> {
            // 12-pointed scalloped seal / gear starburst ("Gestures and feedback")
            buildPolarModulatedPath(
                cx = cx,
                cy = cy,
                baseRadius = minDim * 0.435f,
                steps = 360
            ) { theta ->
                1f + 0.128f * cos(12f * (theta + halfPi)) - 0.022f * cos(24f * (theta + halfPi))
            }
        }

        FunSettingsIconShapeType.ROUNDED_PENTAGON -> {
            // Regular 5-sided pentagon with flat edges and rounded corners ("Display size")
            val r = minDim * 0.515f
            val vertices = List(5) { i ->
                val angle = -halfPi + i * (twoPi / 5f)
                Offset(
                    x = cx + r * cos(angle),
                    y = cy + r * sin(angle)
                )
            }
            buildRoundedPolygonPath(vertices, cornerFraction = 0.25f)
        }

        FunSettingsIconShapeType.OCTAGRAM_STAR_8 -> {
            // 8-pointed soft rounded star badge ("App icon")
            buildPolarModulatedPath(
                cx = cx,
                cy = cy,
                baseRadius = minDim * 0.44f,
                steps = 360
            ) { theta ->
                1f + 0.132f * cos(8f * (theta + halfPi)) - 0.022f * cos(16f * (theta + halfPi))
            }
        }

        FunSettingsIconShapeType.ROUNDED_SHIELD_ARCH -> {
            // 5-vertex arch/shield dome ("Περιεχόμενο και ροές")
            val r = minDim * 0.50f
            val vertices = listOf(
                Offset(cx, cy - r * 0.98f),              // Top peak
                Offset(cx + r * 0.88f, cy - r * 0.32f),  // Upper-right shoulder
                Offset(cx + r * 0.96f, cy + r * 0.68f),  // Lower-right base
                Offset(cx, cy + r * 0.96f),              // Bottom center
                Offset(cx - r * 0.96f, cy + r * 0.68f),  // Lower-left base
                Offset(cx - r * 0.88f, cy - r * 0.32f)   // Upper-left shoulder
            )
            buildRoundedPolygonPath(vertices, cornerFraction = 0.28f)
        }

        FunSettingsIconShapeType.WAVY_COOKIE_10 -> {
            // 10-lobed soft wavy scalloped cookie ("Theme and colors")
            buildPolarModulatedPath(
                cx = cx,
                cy = cy,
                baseRadius = minDim * 0.455f,
                steps = 360
            ) { theta ->
                1f + 0.075f * cos(10f * (theta + halfPi))
            }
        }

        FunSettingsIconShapeType.DIAMOND_QUATREFOIL -> {
            // 4-pointed rounded diamond / quatrefoil oriented vertically & horizontally
            buildPolarModulatedPath(
                cx = cx,
                cy = cy,
                baseRadius = minDim * 0.445f,
                steps = 360
            ) { theta ->
                1f + 0.125f * cos(4f * theta) - 0.018f * cos(8f * theta)
            }
        }
    }
}

private inline fun buildPolarModulatedPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    steps: Int,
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

private fun buildRoundedPolygonPath(
    vertices: List<Offset>,
    cornerFraction: Float
): Path {
    val path = Path()
    val n = vertices.size
    if (n < 3) return path

    val frac = cornerFraction.coerceIn(0.05f, 0.45f)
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

private const val MORPH_PROFILE_SAMPLES = 120

/**
 * Precomputed normalized polar radius profiles (in [0, 2*PI)) for centered, rotationally-symmetric
 * Material 3 Expressive shapes from [FunSettingsIconShapeType].
 *
 * Every profile is:
 * - Sampled via exact analytical formula or exact 2D ray-segment intersection (zero angle-gap spikes),
 * - Centered exactly on the origin (zero rotational wobble around the center dot), and
 * - Normalized to unit RMS radius so every shape has consistent visual weight during morphing.
 */
private val SETTINGS_SHAPE_POLAR_PROFILES: Array<FloatArray> by lazy {
    val twoPi = (2.0 * PI).toFloat()
    val halfPi = (PI / 2.0).toFloat()

    fun normalizeRms(profile: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in profile) {
            sumSq += (v * v).toDouble()
        }
        val rms = sqrt((sumSq / profile.size).coerceAtLeast(1e-6)).toFloat()
        return FloatArray(profile.size) { k -> profile[k] / rms }
    }

    fun sampleAnalytical(modulation: (Float) -> Float): FloatArray {
        val raw = FloatArray(MORPH_PROFILE_SAMPLES) { k ->
            val theta = k * (twoPi / MORPH_PROFILE_SAMPLES)
            modulation(theta)
        }
        return normalizeRms(raw)
    }

    fun sampleRoundedPolygonExact(vertices: List<Offset>, cornerFraction: Float): FloatArray {
        val n = vertices.size
        // Recenter polygon vertices around their exact centroid so rotation never wobbles
        var meanX = 0f
        var meanY = 0f
        for (v in vertices) {
            meanX += v.x
            meanY += v.y
        }
        meanX /= n
        meanY /= n
        val centered = vertices.map { Offset(it.x - meanX, it.y - meanY) }

        val frac = cornerFraction.coerceIn(0.05f, 0.45f)
        val startPts = Array(n) { Offset.Zero }
        val endPts = Array(n) { Offset.Zero }

        for (i in 0 until n) {
            val prev = centered[(i - 1 + n) % n]
            val curr = centered[i]
            val next = centered[(i + 1) % n]
            val toPrev = Offset(prev.x - curr.x, prev.y - curr.y)
            val toNext = Offset(next.x - curr.x, next.y - curr.y)
            val lenPrev = sqrt(toPrev.x * toPrev.x + toPrev.y * toPrev.y).coerceAtLeast(1e-4f)
            val lenNext = sqrt(toNext.x * toNext.x + toNext.y * toNext.y).coerceAtLeast(1e-4f)
            val cutDist = min(lenPrev, lenNext) * frac
            startPts[i] = Offset(
                curr.x + (toPrev.x / lenPrev) * cutDist,
                curr.y + (toPrev.y / lenPrev) * cutDist
            )
            endPts[i] = Offset(
                curr.x + (toNext.x / lenNext) * cutDist,
                curr.y + (toNext.y / lenNext) * cutDist
            )
        }

        val perimPoints = ArrayList<Offset>(n * 48)
        val segSteps = 24
        for (i in 0 until n) {
            val p0 = startPts[i]
            val ctrl = centered[i]
            val p2 = endPts[i]
            // Quadratic Bezier rounded corner
            for (s in 0 until segSteps) {
                val t = s.toFloat() / segSteps
                val omt = 1f - t
                val x = omt * omt * p0.x + 2f * omt * t * ctrl.x + t * t * p2.x
                val y = omt * omt * p0.y + 2f * omt * t * ctrl.y + t * t * p2.y
                perimPoints.add(Offset(x, y))
            }
            // Straight edge to next corner start
            val nextStart = startPts[(i + 1) % n]
            for (s in 0 until segSteps) {
                val t = s.toFloat() / segSteps
                val x = p2.x + (nextStart.x - p2.x) * t
                val y = p2.y + (nextStart.y - p2.y) * t
                perimPoints.add(Offset(x, y))
            }
        }

        // Exact 2D ray-segment intersection from origin (0,0) in direction (cos(theta), sin(theta)):
        // Zero floating-point angle-gap spikes!
        val profile = FloatArray(MORPH_PROFILE_SAMPLES)
        val totalPts = perimPoints.size
        for (k in 0 until MORPH_PROFILE_SAMPLES) {
            val theta = k * (twoPi / MORPH_PROFILE_SAMPLES)
            val dx = cos(theta)
            val dy = sin(theta)
            var hitRadius = -1f

            for (idx in 0 until totalPts) {
                val a = perimPoints[idx]
                val b = perimPoints[(idx + 1) % totalPts]
                val ex = b.x - a.x
                val ey = b.y - a.y
                // Solve r * (dx, dy) = a + u * (ex, ey)  =>  cross((dx, dy), (ex, ey)) = dx*ey - dy*ex
                val denom = dx * ey - dy * ex
                if (kotlin.math.abs(denom) < 1e-7f) continue
                val r = (a.x * ey - a.y * ex) / denom
                val u = (a.x * dy - a.y * dx) / denom
                if (r > 0f && u >= -1e-4f && u <= 1.0001f) {
                    if (hitRadius < 0f || r > hitRadius) {
                        hitRadius = r
                    }
                }
            }
            profile[k] = if (hitRadius > 0f) hitRadius else 1f
        }
        return normalizeRms(profile)
    }

    val pentagonVertices = List(5) { i ->
        val angle = -halfPi + i * (twoPi / 5f)
        Offset(cos(angle), sin(angle))
    }

    arrayOf(
        // 1. 6-lobed scalloped flower
        sampleAnalytical { theta ->
            1f + 0.095f * cos(6f * (theta + halfPi)) - 0.010f * cos(12f * (theta + halfPi))
        },
        // 2. 4-lobed pinched clover
        sampleAnalytical { theta ->
            1f - 0.118f * cos(4f * theta) + 0.014f * cos(8f * theta)
        },
        // 3. 8-pointed soft rounded star
        sampleAnalytical { theta ->
            1f + 0.115f * cos(8f * (theta + halfPi)) - 0.016f * cos(16f * (theta + halfPi))
        },
        // 4. Regular 5-sided rounded pentagon (exact ray-sampled)
        sampleRoundedPolygonExact(pentagonVertices, cornerFraction = 0.28f),
        // 5. 10-lobed wavy scalloped cookie
        sampleAnalytical { theta ->
            1f + 0.082f * cos(10f * (theta + halfPi))
        },
        // 6. 12-pointed soft scalloped seal
        sampleAnalytical { theta ->
            1f + 0.105f * cos(12f * (theta + halfPi)) - 0.014f * cos(24f * (theta + halfPi))
        },
        // 7. 4-pointed rounded diamond quatrefoil
        sampleAnalytical { theta ->
            1f + 0.118f * cos(4f * theta) - 0.014f * cos(8f * theta)
        }
    )
}

/**
 * Builds a smooth C1-continuous [Path] centered at [center] with base [radius] that cycles through
 * perfectly centered, rotationally-symmetric Material 3 Expressive shapes.
 *
 * Kinematics:
 * - Holds each shape cleanly for `holdDurationSec` while rotating gently (`slowSpeedDegPerSec`),
 * - Smoothly morphs into the next shape over `morphDurationSec` while accelerating rotation up to
 *   `fastPeakSpeedDegPerSec`, softly rounding mid-transition harmonics to eliminate lumpy interference,
 *   and easing smoothly back down as the new shape settles.
 */
fun buildCyclingMorphingSettingsShapePath(
    center: Offset,
    radius: Float,
    elapsedSec: Float,
    outPath: Path = Path()
): Path {
    outPath.reset()
    val profiles = SETTINGS_SHAPE_POLAR_PROFILES
    val shapeCount = profiles.size

    val holdDurationSec = 1.25f
    val morphDurationSec = 0.85f
    val stepDurationSec = holdDurationSec + morphDurationSec

    val slowSpeedDegPerSec = 42f
    val fastPeakSpeedDegPerSec = 275f

    val safeT = elapsedSec.coerceAtLeast(0f)
    val stepIndex = (safeT / stepDurationSec).toInt()
    val localT = safeT - stepIndex * stepDurationSec

    val fromIndex = ((stepIndex % shapeCount) + shapeCount) % shapeCount
    val toIndex = (fromIndex + 1) % shapeCount

    val morphProgress: Float
    val transitionRoundness: Float
    val stepAngleDeg: Float
    val twoPi = (2.0 * PI).toFloat()

    if (localT <= holdDurationSec) {
        morphProgress = 0f
        transitionRoundness = 0f
        stepAngleDeg = localT * slowSpeedDegPerSec
    } else {
        val u = ((localT - holdDurationSec) / morphDurationSec).coerceIn(0f, 1f)
        // Quintic C2 smoothstep for ultra-smooth shape morphing
        morphProgress = u * u * u * (u * (u * 6f - 15f) + 10f)
        // Gentle mid-spin circular easing prevents harmonic beat-interference lumpiness between mismatched lobe counts
        val s = sin(PI.toFloat() * u)
        transitionRoundness = 0.36f * s * s
        // Exact integral of omega(u) = slow + (fast - slow) * sin^2(pi * u)
        val integralSinSq = 0.5f * u - sin(twoPi * u) / (2f * twoPi)
        val morphAngle = morphDurationSec * (
            slowSpeedDegPerSec * u + (fastPeakSpeedDegPerSec - slowSpeedDegPerSec) * integralSinSq
        )
        stepAngleDeg = holdDurationSec * slowSpeedDegPerSec + morphAngle
    }

    val anglePerStepDeg = holdDurationSec * slowSpeedDegPerSec +
        morphDurationSec * 0.5f * (slowSpeedDegPerSec + fastPeakSpeedDegPerSec)
    val totalRotationRad = Math.toRadians(((stepIndex * anglePerStepDeg + stepAngleDeg) % 360f).toDouble()).toFloat()

    val profileFrom = profiles[fromIndex]
    val profileTo = profiles[toIndex]
    val oneMinusM = 1f - morphProgress
    val keepFactor = 1f - transitionRoundness

    // Compute smooth closed quadratic Bezier contour through midpoints so the small pin & outline never facet
    val xs = FloatArray(MORPH_PROFILE_SAMPLES)
    val ys = FloatArray(MORPH_PROFILE_SAMPLES)
    for (k in 0 until MORPH_PROFILE_SAMPLES) {
        val baseTheta = k * (twoPi / MORPH_PROFILE_SAMPLES)
        val rotatedTheta = baseTheta + totalRotationRad
        val blended = profileFrom[k] * oneMinusM + profileTo[k] * morphProgress
        val mod = blended * keepFactor + transitionRoundness
        val r = radius * mod
        xs[k] = center.x + r * cos(rotatedTheta)
        ys[k] = center.y + r * sin(rotatedTheta)
    }

    val firstMidX = 0.5f * (xs[MORPH_PROFILE_SAMPLES - 1] + xs[0])
    val firstMidY = 0.5f * (ys[MORPH_PROFILE_SAMPLES - 1] + ys[0])
    outPath.moveTo(firstMidX, firstMidY)
    for (k in 0 until MORPH_PROFILE_SAMPLES) {
        val next = (k + 1) % MORPH_PROFILE_SAMPLES
        val midX = 0.5f * (xs[k] + xs[next])
        val midY = 0.5f * (ys[k] + ys[next])
        outPath.quadraticTo(xs[k], ys[k], midX, midY)
    }
    outPath.close()
    return outPath
}

