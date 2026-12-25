package com.example.navigation

import android.location.Location
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class NavLatLng(
    val lat: Double,
    val lng: Double
)

enum class NavTravelMode(val osrmProfile: String, val avgSpeedMetersPerSec: Double) {
    DRIVING("driving", 11.5),
    WALKING("foot", 1.38)
}

enum class NavManeuverType {
    DEPART,
    STRAIGHT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    SLIGHT_LEFT,
    LEFT,
    SHARP_LEFT,
    UTURN,
    ROUNDABOUT,
    MERGE,
    RAMP_RIGHT,
    RAMP_LEFT,
    ARRIVE
}

data class NavStep(
    val instruction: String,
    val streetName: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val maneuverType: NavManeuverType,
    val maneuverPoint: NavLatLng,
    val startPolylineIndex: Int
)

/**
 * Single road edge visited during bidirectional A* / Dijkstra road-network exploration.
 * [waveOrder] is normalized 0f..1f representing chronological order in the search wavefront.
 */
data class ExploredRoadSegment(
    val startLat: Double,
    val startLng: Double,
    val endLat: Double,
    val endLng: Double,
    val waveOrder: Float,
    val fromDestination: Boolean
)

data class ComputedRoute(
    val origin: NavLatLng,
    val destination: NavLatLng,
    val destinationTitle: String,
    val travelMode: NavTravelMode,
    val polylinePoints: List<NavLatLng>,
    val steps: List<NavStep>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val exploredSegments: List<ExploredRoadSegment>,
    val isOfflineFallback: Boolean = false,
    val meetingPoint: NavLatLng? = null
)

/**
 * High-performance zero-GC flat primitive buffer that stores REAL OpenStreetMap street segments
 * pre-projected into normalized Web Mercator world coordinates (0.0..1.0) as Bidirectional A*
 * explores from both origin and destination.
 *
 * - Eliminates per-batch `ArrayList` copies and per-frame `tan/cos/ln` trig on the UI thread.
 * - Deduplicates road segments across Phase 1 -> Phase 2 -> Phase 3 transitions so streets are
 *   never drawn twice.
 * - Caps visual segments cleanly at [MAX_VISUAL_SEGMENTS] so even dense megacity searches render
 *   effortlessly at 120 FPS with zero device lag.
 */
class LiveStreetSearchBuffer {
    companion object {
        const val MAX_VISUAL_SEGMENTS = 24_000

        fun lngToNormX(lng: Double): Double = (lng + 180.0) / 360.0

        fun latToNormY(lat: Double): Double {
            val rad = lat.coerceIn(-85.05112878, 85.05112878) * PI / 180.0
            return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) * 0.5
        }
    }

    private val lock = Any()
    private val seenEdgeKeys = HashSet<Long>(8192)

    // Pre-allocated flat Mercator coordinate storage (double precision for crisp zoom up to z=22)
    val x1 = DoubleArray(MAX_VISUAL_SEGMENTS)
    val y1 = DoubleArray(MAX_VISUAL_SEGMENTS)
    val x2 = DoubleArray(MAX_VISUAL_SEGMENTS)
    val y2 = DoubleArray(MAX_VISUAL_SEGMENTS)
    val fromDest = BooleanArray(MAX_VISUAL_SEGMENTS)

    @Volatile
    var count: Int = 0
        private set

    @Volatile
    var generation: Long = 0L
        private set

    @Volatile
    var meetingPoint: NavLatLng? = null

    @Volatile
    var meetingPoints: List<NavLatLng> = emptyList()

    @Volatile
    var relayHubs: List<NavLatLng> = emptyList()

    @Volatile
    var isFetchingRoadNetwork: Boolean = true

    fun reset() {
        synchronized(lock) {
            count = 0
            generation++
            seenEdgeKeys.clear()
            meetingPoints = emptyList()
        }
        meetingPoint = null
        relayHubs = emptyList()
        isFetchingRoadNetwork = true
    }

    fun clearMeetingPoints() {
        synchronized(lock) {
            meetingPoints = emptyList()
        }
        meetingPoint = null
    }

    fun addMeetingPoint(pt: NavLatLng) {
        meetingPoint = pt
        synchronized(lock) {
            val existing = meetingPoints
            if (existing.none { NavGeoMath.haversineMeters(it.lat, it.lng, pt.lat, pt.lng) < 35.0 }) {
                meetingPoints = existing + pt
            }
        }
    }

    /**
     * Appends a batch of newly explored real street segments (deduplicated by quantized geometry key
     * so overlapping phases never duplicate streets on screen). Returns the number of segments added.
     */
    fun appendBatch(batch: List<ExploredRoadSegment>): Int {
        if (batch.isEmpty()) return 0
        var added = 0
        synchronized(lock) {
            var idx = count
            if (idx >= MAX_VISUAL_SEGMENTS) return 0
            for (i in batch.indices) {
                if (idx >= MAX_VISUAL_SEGMENTS) break
                val seg = batch[i]
                val key = quantizedSegmentKey(seg.startLat, seg.startLng, seg.endLat, seg.endLng)
                if (!seenEdgeKeys.add(key)) continue
                x1[idx] = lngToNormX(seg.startLng)
                y1[idx] = latToNormY(seg.startLat)
                x2[idx] = lngToNormX(seg.endLng)
                y2[idx] = latToNormY(seg.endLat)
                fromDest[idx] = seg.fromDestination
                idx++
                added++
            }
            count = idx
        }
        return added
    }

    fun size(): Int = count

    private fun quantizedSegmentKey(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Long {
        val aLat = Math.round(lat1 * 20_000.0)
        val aLng = Math.round(lng1 * 20_000.0)
        val bLat = Math.round(lat2 * 20_000.0)
        val bLng = Math.round(lng2 * 20_000.0)
        val h1 = aLat * 1_000_003L xor aLng
        val h2 = bLat * 1_000_003L xor bLng
        val lo = min(h1, h2)
        val hi = max(h1, h2)
        return lo * 31_000_037L + hi
    }
}

enum class InAppNavigationPhase {
    IDLE,
    SEARCHING_ROUTE,
    ROUTE_PREVIEW,
    NAVIGATING,
    ARRIVED
}

data class PolylineSnapResult(
    val snappedPoint: NavLatLng,
    val segmentIndex: Int,
    val segmentFraction: Double,
    val crossTrackMeters: Double,
    val remainingDistanceMeters: Double,
    val traveledDistanceMeters: Double,
    val routeBearingDegrees: Float
)

data class LiveNavigationState(
    val currentStepIndex: Int = 0,
    val distanceToNextTurnMeters: Double = 0.0,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Double = 0.0,
    val speedKmh: Int = 0,
    val userSnappedPoint: NavLatLng? = null,
    val polylineSnapPoint: NavLatLng? = null,
    val traveledSegmentIndex: Int = 0,
    val headingDegrees: Float = 0f,
    val isOffRoute: Boolean = false,
    val isRerouting: Boolean = false,
    val hasArrived: Boolean = false,
    val consecutiveOffRouteSamples: Int = 0
)

object NavGeoMath {
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLng / 2.0) * sin(dLng / 2.0)
        val c = 2.0 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1.0 - a).coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_M * c
    }

    fun bearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLng = Math.toRadians(lng2 - lng1)
        val y = sin(dLng) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLng)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg + 360.0) % 360.0).toFloat()
    }

    fun cumulativeDistances(points: List<NavLatLng>): DoubleArray {
        val out = DoubleArray(points.size)
        var acc = 0.0
        for (i in 1 until points.size) {
            acc += haversineMeters(points[i - 1].lat, points[i - 1].lng, points[i].lat, points[i].lng)
            out[i] = acc
        }
        return out
    }

    private fun angularDiffDeg(a: Float, b: Float): Float {
        var d = ((a - b) % 360f + 540f) % 360f - 180f
        if (d < 0f) d = -d
        return d
    }

    fun projectPointOntoPolyline(
        userLat: Double,
        userLng: Double,
        polyline: List<NavLatLng>,
        cumDist: DoubleArray,
        hintSegmentIndex: Int? = null,
        movingBearingDeg: Float? = null
    ): PolylineSnapResult {
        if (polyline.isEmpty()) {
            return PolylineSnapResult(
                snappedPoint = NavLatLng(userLat, userLng),
                segmentIndex = 0,
                segmentFraction = 0.0,
                crossTrackMeters = 0.0,
                remainingDistanceMeters = 0.0,
                traveledDistanceMeters = 0.0,
                routeBearingDegrees = 0f
            )
        }
        if (polyline.size == 1) {
            val d = haversineMeters(userLat, userLng, polyline[0].lat, polyline[0].lng)
            return PolylineSnapResult(
                snappedPoint = polyline[0],
                segmentIndex = 0,
                segmentFraction = 0.0,
                crossTrackMeters = d,
                remainingDistanceMeters = d,
                traveledDistanceMeters = 0.0,
                routeBearingDegrees = bearingDegrees(userLat, userLng, polyline[0].lat, polyline[0].lng)
            )
        }

        val cosLat = cos(Math.toRadians(userLat)).coerceAtLeast(0.1)
        val lastSeg = polyline.lastIndex - 1
        val validBearing = movingBearingDeg?.takeIf { it.isFinite() }

        fun scanRange(startSeg: Int, endSeg: Int): Pair<Int, Triple<Double, Double, Double>> {
            var bestScore = Double.MAX_VALUE
            var bestSeg = startSeg
            var bestT = 0.0
            var bestLat = polyline[startSeg].lat
            var bestLng = polyline[startSeg].lng

            for (i in startSeg..endSeg) {
                val a = polyline[i]
                val b = polyline[i + 1]
                val ax = (a.lng - userLng) * cosLat
                val ay = a.lat - userLat
                val bx = (b.lng - userLng) * cosLat
                val by = b.lat - userLat
                val dx = bx - ax
                val dy = by - ay
                val lenSq = dx * dx + dy * dy
                val t = if (lenSq < 1e-18) 0.0 else ((-(ax * dx + ay * dy)) / lenSq).coerceIn(0.0, 1.0)
                val px = ax + dx * t
                val py = ay + dy * t
                val distDeg = sqrt(px * px + py * py)
                var penaltyDeg = 0.0
                if (validBearing != null && lenSq >= 1e-18) {
                    val segB = bearingDegrees(a.lat, a.lng, b.lat, b.lng)
                    val angleDiff = angularDiffDeg(validBearing, segB)
                    if (angleDiff > 125f) {
                        // Penalize opposite-direction carriageway by ~30 m so divided avenues don't jump lanes
                        penaltyDeg = 30.0 / 111_000.0
                    }
                }
                val score = distDeg + penaltyDeg
                if (score < bestScore) {
                    bestScore = score
                    bestSeg = i
                    bestT = t
                    bestLat = a.lat + (b.lat - a.lat) * t
                    bestLng = a.lng + (b.lng - a.lng) * t
                }
            }
            return bestSeg to Triple(bestT, bestLat, bestLng)
        }

        var (bestSeg, bestTriple) = if (hintSegmentIndex != null && lastSeg >= 0) {
            val winStart = (hintSegmentIndex - 3).coerceIn(0, lastSeg)
            val winEnd = (hintSegmentIndex + 45).coerceIn(winStart, lastSeg)
            val localRes = scanRange(winStart, winEnd)
            val localCross = haversineMeters(userLat, userLng, localRes.second.second, localRes.second.third)
            if (localCross <= 42.0) {
                localRes
            } else {
                scanRange(0, lastSeg)
            }
        } else {
            scanRange(0, lastSeg)
        }

        val bestT = bestTriple.first
        val bestLat = bestTriple.second
        val bestLng = bestTriple.third

        val crossTrack = haversineMeters(userLat, userLng, bestLat, bestLng)
        val segLen = if (bestSeg + 1 < cumDist.size) cumDist[bestSeg + 1] - cumDist[bestSeg] else 0.0
        val traveled = (cumDist.getOrElse(bestSeg) { 0.0 } + segLen * bestT).coerceAtLeast(0.0)
        val total = cumDist.lastOrNull() ?: 0.0
        val remaining = (total - traveled).coerceAtLeast(0.0)

        // Find non-degenerate bearing by scanning forward to next distinct vertex if needed
        val segStart = polyline[bestSeg]
        var endIdx = (bestSeg + 1).coerceAtMost(polyline.lastIndex)
        while (endIdx < polyline.lastIndex &&
            haversineMeters(segStart.lat, segStart.lng, polyline[endIdx].lat, polyline[endIdx].lng) < 0.5
        ) {
            endIdx++
        }
        val segEnd = polyline[endIdx]
        val segBearing = if (haversineMeters(segStart.lat, segStart.lng, segEnd.lat, segEnd.lng) >= 0.5) {
            bearingDegrees(segStart.lat, segStart.lng, segEnd.lat, segEnd.lng)
        } else {
            0f
        }

        return PolylineSnapResult(
            snappedPoint = NavLatLng(bestLat, bestLng),
            segmentIndex = bestSeg,
            segmentFraction = bestT,
            crossTrackMeters = crossTrack,
            remainingDistanceMeters = remaining,
            traveledDistanceMeters = traveled,
            routeBearingDegrees = segBearing
        )
    }

    /**
     * Computes ideal Mercator camera center (lat, lng) and zoom level so all [points] fit comfortably
     * inside the visible map area between [topPaddingPx] and [bottomPaddingPx].
     */
    fun computeRouteCameraBounds(
        points: List<NavLatLng>,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        topPaddingPx: Float,
        bottomPaddingPx: Float,
        horizontalPaddingPx: Float,
        cameraCenterYPx: Float = viewportHeightPx * 0.5f
    ): Triple<Double, Double, Float> {
        if (points.isEmpty()) return Triple(39.6650, 20.8537, 15f)
        var minLat = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        var minLng = Double.MAX_VALUE
        var maxLng = -Double.MAX_VALUE
        for (p in points) {
            if (!p.lat.isFinite() || !p.lng.isFinite()) continue
            if (p.lat < minLat) minLat = p.lat
            if (p.lat > maxLat) maxLat = p.lat
            if (p.lng < minLng) minLng = p.lng
            if (p.lng > maxLng) maxLng = p.lng
        }
        if (minLat == Double.MAX_VALUE) return Triple(39.6650, 20.8537, 15f)

        val usableW = (viewportWidthPx - horizontalPaddingPx * 2f).coerceAtLeast(180f)
        val usableH = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(220f)

        fun mercatorY(lat: Double): Double {
            val rad = lat.coerceIn(-85.0, 85.0) * PI / 180.0
            return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
        }

        fun inverseMercatorLat(mercY: Double): Double {
            val clampedY = mercY.coerceIn(0.001, 0.999)
            val n = PI * (1.0 - 2.0 * clampedY)
            return Math.toDegrees(kotlin.math.atan(kotlin.math.sinh(n))).coerceIn(-85.0, 85.0)
        }

        val lngSpan = max(absDiff(maxLng, minLng), 0.0012)
        val yMin = mercatorY(maxLat)
        val yMax = mercatorY(minLat)
        val ySpan = max(absDiff(yMax, yMin), 0.0000035)

        val zoomX = ln((usableW / 256.0) / (lngSpan / 360.0)) / ln(2.0)
        val zoomY = ln((usableH / 256.0) / ySpan) / ln(2.0)
        val zoom = min(zoomX, zoomY).toFloat().coerceIn(2.5f, 18.2f)

        // Compensate for asymmetric top/bottom overlays relative to cameraCenterYPx so the route
        // sits centered inside the unobstructed viewport between topPaddingPx and bottomPaddingPx.
        val worldSizePx = 256.0 * kotlin.math.exp(zoom.toDouble() * ln(2.0))
        val targetVisibleCenterY = topPaddingPx + usableH * 0.5f
        val routeMidMercY = (yMin + yMax) * 0.5
        val shiftedCameraMercY = routeMidMercY + (cameraCenterYPx - targetVisibleCenterY) / worldSizePx

        val centerLat = inverseMercatorLat(shiftedCameraMercY)
        val centerLng = (minLng + maxLng) * 0.5
        return Triple(centerLat, centerLng, zoom)
    }

    private fun absDiff(a: Double, b: Double): Double = if (a >= b) a - b else b - a

    fun formatNavDistance(meters: Double, isGreek: Boolean, isImperial: Boolean = false): String {
        val m = if (meters.isFinite()) meters.coerceAtLeast(0.0) else 0.0
        if (isImperial && !isGreek) {
            val feet = m * 3.28084
            val miles = m / 1609.344
            return when {
                feet < 8.0 -> "0 ft"
                feet < 500.0 -> {
                    val rounded = (Math.round(feet / 10.0) * 10).coerceAtLeast(10)
                    "$rounded ft"
                }
                miles < 10.0 -> String.format(Locale.US, "%.1f mi", miles)
                else -> "${Math.round(miles)} mi"
            }
        }
        return when {
            m < 2.5 -> if (isGreek) "0 μ." else "0 m"
            m < 975.0 -> {
                val rounded = when {
                    m < 50.0 -> (Math.round(m / 5.0) * 5).coerceAtLeast(5)
                    m < 250.0 -> Math.round(m / 10.0) * 10
                    else -> Math.round(m / 50.0) * 50
                }
                if (isGreek) "$rounded μ." else "$rounded m"
            }
            m < 10_000.0 -> {
                val km = m / 1000.0
                val formatted = String.format(if (isGreek) Locale("el", "GR") else Locale.US, "%.1f", km)
                if (isGreek) "$formatted χλμ." else "$formatted km"
            }
            else -> {
                val km = Math.round(m / 1000.0)
                if (isGreek) "$km χλμ." else "$km km"
            }
        }
    }

    fun formatNavDuration(seconds: Double, isGreek: Boolean): String {
        val safeSec = if (seconds.isFinite()) seconds.coerceAtLeast(0.0) else 0.0
        val totalMin = max(1, Math.round(safeSec / 60.0).toInt())
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return when {
            hrs == 0 -> if (isGreek) "$mins λεπ." else "$mins min"
            mins == 0 -> if (isGreek) "$hrs ώρ." else "$hrs hr"
            else -> if (isGreek) "${hrs}ώ ${mins}λ" else "${hrs}h ${mins}m"
        }
    }

    fun formatSpokenDuration(seconds: Double, isGreek: Boolean): String {
        val safeSec = if (seconds.isFinite()) seconds.coerceAtLeast(0.0) else 0.0
        val totalMin = max(1, Math.round(safeSec / 60.0).toInt())
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return if (isGreek) {
            val hrWord = if (hrs == 1) "1 ώρα" else "$hrs ώρες"
            val minWord = if (mins == 1) "1 λεπτό" else "$mins λεπτά"
            when {
                hrs == 0 -> minWord
                mins == 0 -> hrWord
                else -> "$hrWord και $minWord"
            }
        } else {
            val hrWord = if (hrs == 1) "1 hour" else "$hrs hours"
            val minWord = if (mins == 1) "1 minute" else "$mins minutes"
            when {
                hrs == 0 -> minWord
                mins == 0 -> hrWord
                else -> "$hrWord and $minWord"
            }
        }
    }

    fun formatArrivalClock(remainingSeconds: Double, isGreek: Boolean): String {
        val safeSec = if (remainingSeconds.isFinite()) remainingSeconds.coerceAtLeast(0.0) else 0.0
        val arrivalMs = System.currentTimeMillis() + (safeSec * 1000.0).toLong()
        return SimpleDateFormat("HH:mm", if (isGreek) Locale("el", "GR") else Locale.US).format(Date(arrivalMs))
    }

    fun computeLiveNavigationState(
        location: Location,
        compassAzimuthDeg: Float,
        route: ComputedRoute,
        cumDist: DoubleArray,
        previousState: LiveNavigationState
    ): LiveNavigationState {
        val speedMps = if (location.hasSpeed() && location.speed.isFinite() && location.speed >= 0f) {
            location.speed
        } else {
            0f
        }
        val movingBearing = if (location.hasBearing() && location.bearing.isFinite() && speedMps > 1.4f) {
            location.bearing
        } else {
            null
        }
        val hintSeg = if (previousState.userSnappedPoint != null) previousState.traveledSegmentIndex else null
        val snap = projectPointOntoPolyline(
            userLat = location.latitude,
            userLng = location.longitude,
            polyline = route.polylinePoints,
            cumDist = cumDist,
            hintSegmentIndex = hintSeg,
            movingBearingDeg = movingBearing
        )
        val distToDest = haversineMeters(
            location.latitude,
            location.longitude,
            route.destination.lat,
            route.destination.lng
        )
        // Require being actually near the polyline (<= 30 m cross-track) for remainingDistance arrival
        // so passing far from the destination on a parallel highway triggers reroute instead of false arrival.
        val hasArrived = distToDest <= 26.0 || (
            route.polylinePoints.size >= 2 &&
                cumDist.isNotEmpty() &&
                snap.remainingDistanceMeters <= 20.0 &&
                snap.crossTrackMeters <= 30.0
            )

        // Advance upcoming maneuver step monotonically with completion buffer so GPS jitter
        // never flips completed steps backward or skips consecutive maneuvers.
        val completionBufferM = if (route.travelMode == NavTravelMode.DRIVING) 12.0 else 8.0
        var activeStepIdx = previousState.currentStepIndex.coerceIn(0, (route.steps.size - 1).coerceAtLeast(0))
        if (route.steps.isNotEmpty()) {
            if (hasArrived) {
                activeStepIdx = route.steps.lastIndex
            } else {
                // Allow backward reset only if user moved significantly backward (> 65 m) behind previous step
                if (activeStepIdx > 0) {
                    val prevStepPolyIdx = route.steps[activeStepIdx - 1].startPolylineIndex
                        .coerceIn(0, (cumDist.size - 1).coerceAtLeast(0))
                    val prevStepDistM = cumDist.getOrElse(prevStepPolyIdx) { 0.0 }
                    if (snap.traveledDistanceMeters < prevStepDistM - 65.0) {
                        activeStepIdx = 0
                    }
                }
                while (activeStepIdx < route.steps.lastIndex) {
                    val step = route.steps[activeStepIdx]
                    val stepPolyIdx = step.startPolylineIndex.coerceIn(0, (cumDist.size - 1).coerceAtLeast(0))
                    val stepDistM = cumDist.getOrElse(stepPolyIdx) { 0.0 }
                    val passed = if (activeStepIdx == 0 && step.maneuverType == NavManeuverType.DEPART) {
                        snap.traveledDistanceMeters > stepDistM + 6.0 || snap.segmentIndex > step.startPolylineIndex
                    } else {
                        snap.traveledDistanceMeters > stepDistM + completionBufferM
                    }
                    if (passed) {
                        activeStepIdx++
                    } else {
                        break
                    }
                }
            }
        }

        val nextStep = route.steps.getOrNull(activeStepIdx)
        val distToTurn = if (hasArrived) {
            0.0
        } else if (nextStep != null) {
            val stepIdxClamped = nextStep.startPolylineIndex.coerceIn(0, (cumDist.size - 1).coerceAtLeast(0))
            val alongRoute = cumDist.getOrElse(stepIdxClamped) { snap.traveledDistanceMeters } - snap.traveledDistanceMeters
            if (alongRoute > 5.0) alongRoute else haversineMeters(
                location.latitude,
                location.longitude,
                nextStep.maneuverPoint.lat,
                nextStep.maneuverPoint.lng
            )
        } else {
            snap.remainingDistanceMeters
        }

        // Compute proportional remaining duration from route's real total duration without capping
        // highway speeds down to urban avgSpeedMetersPerSec!
        val cumTotal = cumDist.lastOrNull()?.takeIf { it > 1.0 } ?: route.totalDistanceMeters.coerceAtLeast(1.0)
        val fractionRemaining = (snap.remainingDistanceMeters / cumTotal).coerceIn(0.0, 1.0)
        val remainingDuration = if (route.totalDurationSeconds.isFinite() && route.totalDurationSeconds > 0.0) {
            route.totalDurationSeconds * fractionRemaining
        } else {
            snap.remainingDistanceMeters / route.travelMode.avgSpeedMetersPerSec.coerceAtLeast(1.0)
        }

        val speedKmh = (speedMps * 3.6f).toInt().coerceIn(0, 240)

        // Prefer finite GPS bearing when moving (> 1.4 m/s), otherwise compass azimuth or route tangent
        val heading = when {
            movingBearing != null -> movingBearing
            compassAzimuthDeg.isFinite() -> compassAzimuthDeg
            else -> snap.routeBearingDegrees
        }

        // Gate off-route detection on reasonable GPS accuracy (<= 35 m) and require 3 consecutive
        // off-route samples before declaring isOffRoute so single urban-canyon spikes don't thrash.
        val accurateFix = !location.hasAccuracy() || (location.accuracy.isFinite() && location.accuracy <= 35f)
        val nextOffRouteSamples = when {
            hasArrived -> 0
            !accurateFix -> previousState.consecutiveOffRouteSamples
            snap.crossTrackMeters > 48.0 -> (previousState.consecutiveOffRouteSamples + 1).coerceAtMost(10)
            snap.crossTrackMeters <= 42.0 -> 0
            else -> previousState.consecutiveOffRouteSamples
        }
        val isOffRoute = !hasArrived && nextOffRouteSamples >= 3

        return previousState.copy(
            currentStepIndex = activeStepIdx,
            distanceToNextTurnMeters = distToTurn.coerceAtLeast(0.0),
            remainingDistanceMeters = if (hasArrived) 0.0 else snap.remainingDistanceMeters,
            remainingDurationSeconds = if (hasArrived) 0.0 else remainingDuration,
            speedKmh = speedKmh,
            userSnappedPoint = if (snap.crossTrackMeters < 35.0) snap.snappedPoint else NavLatLng(location.latitude, location.longitude),
            polylineSnapPoint = snap.snappedPoint,
            traveledSegmentIndex = snap.segmentIndex,
            headingDegrees = heading,
            isOffRoute = isOffRoute,
            isRerouting = if (hasArrived) false else previousState.isRerouting,
            hasArrived = hasArrived,
            consecutiveOffRouteSamples = nextOffRouteSamples
        )
    }
}
