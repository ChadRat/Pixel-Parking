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
            seenEdgeKeys.clear()
            meetingPoints = emptyList()
        }
        meetingPoint = null
        relayHubs = emptyList()
        isFetchingRoadNetwork = true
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
    val traveledSegmentIndex: Int = 0,
    val headingDegrees: Float = 0f,
    val isOffRoute: Boolean = false,
    val isRerouting: Boolean = false,
    val hasArrived: Boolean = false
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

    fun projectPointOntoPolyline(
        userLat: Double,
        userLng: Double,
        polyline: List<NavLatLng>,
        cumDist: DoubleArray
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
        var bestDistSq = Double.MAX_VALUE
        var bestSeg = 0
        var bestT = 0.0
        var bestLat = polyline[0].lat
        var bestLng = polyline[0].lng

        for (i in 0 until polyline.lastIndex) {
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
            val distSq = px * px + py * py
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestSeg = i
                bestT = t
                bestLat = a.lat + (b.lat - a.lat) * t
                bestLng = a.lng + (b.lng - a.lng) * t
            }
        }

        val crossTrack = haversineMeters(userLat, userLng, bestLat, bestLng)
        val segLen = if (bestSeg + 1 < cumDist.size) cumDist[bestSeg + 1] - cumDist[bestSeg] else 0.0
        val traveled = (cumDist.getOrElse(bestSeg) { 0.0 } + segLen * bestT).coerceAtLeast(0.0)
        val total = cumDist.lastOrNull() ?: 0.0
        val remaining = (total - traveled).coerceAtLeast(0.0)
        val segStart = polyline[bestSeg]
        val segEnd = polyline[(bestSeg + 1).coerceAtMost(polyline.lastIndex)]
        val segBearing = bearingDegrees(segStart.lat, segStart.lng, segEnd.lat, segEnd.lng)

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
        horizontalPaddingPx: Float
    ): Triple<Double, Double, Float> {
        if (points.isEmpty()) return Triple(39.6650, 20.8537, 15f)
        var minLat = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        var minLng = Double.MAX_VALUE
        var maxLng = -Double.MAX_VALUE
        for (p in points) {
            if (p.lat < minLat) minLat = p.lat
            if (p.lat > maxLat) maxLat = p.lat
            if (p.lng < minLng) minLng = p.lng
            if (p.lng > maxLng) maxLng = p.lng
        }

        val usableW = (viewportWidthPx - horizontalPaddingPx * 2f).coerceAtLeast(180f)
        val usableH = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(220f)

        fun mercatorY(lat: Double): Double {
            val rad = lat.coerceIn(-85.0, 85.0) * PI / 180.0
            return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
        }

        val lngSpan = max(absDiff(maxLng, minLng), 0.0012)
        val yMin = mercatorY(maxLat)
        val yMax = mercatorY(minLat)
        val ySpan = max(absDiff(yMax, yMin), 0.0000035)

        val zoomX = ln((usableW / 256.0) / (lngSpan / 360.0)) / ln(2.0)
        val zoomY = ln((usableH / 256.0) / ySpan) / ln(2.0)
        val zoom = min(zoomX, zoomY).toFloat().coerceIn(2.5f, 18.2f)

        val centerLat = (minLat + maxLat) * 0.5
        val centerLng = (minLng + maxLng) * 0.5
        return Triple(centerLat, centerLng, zoom)
    }

    private fun absDiff(a: Double, b: Double): Double = if (a >= b) a - b else b - a

    fun formatNavDistance(meters: Double, isGreek: Boolean): String {
        val m = meters.coerceAtLeast(0.0)
        return when {
            m < 1000.0 -> {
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
        val totalMin = max(1, Math.round(seconds / 60.0).toInt())
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return when {
            hrs == 0 -> if (isGreek) "$mins λεπ." else "$mins min"
            mins == 0 -> if (isGreek) "$hrs ώρ." else "$hrs hr"
            else -> if (isGreek) "${hrs}ώ ${mins}λ" else "${hrs}h ${mins}m"
        }
    }

    fun formatArrivalClock(remainingSeconds: Double, isGreek: Boolean): String {
        val arrivalMs = System.currentTimeMillis() + (remainingSeconds.coerceAtLeast(0.0) * 1000.0).toLong()
        val pattern = if (isGreek) "HH:mm" else "HH:mm"
        return SimpleDateFormat(pattern, if (isGreek) Locale("el", "GR") else Locale.US).format(Date(arrivalMs))
    }

    fun computeLiveNavigationState(
        location: Location,
        compassAzimuthDeg: Float,
        route: ComputedRoute,
        cumDist: DoubleArray,
        previousState: LiveNavigationState
    ): LiveNavigationState {
        val snap = projectPointOntoPolyline(location.latitude, location.longitude, route.polylinePoints, cumDist)
        val distToDest = haversineMeters(
            location.latitude,
            location.longitude,
            route.destination.lat,
            route.destination.lng
        )
        val hasArrived = distToDest <= 26.0 || snap.remainingDistanceMeters <= 20.0

        // Find active upcoming maneuver step based on polyline progress
        var activeStepIdx = previousState.currentStepIndex.coerceIn(0, (route.steps.size - 1).coerceAtLeast(0))
        if (route.steps.isNotEmpty()) {
            // Advance past completed steps whose maneuver index is behind current segment
            for (i in route.steps.indices) {
                val step = route.steps[i]
                if (step.startPolylineIndex > snap.segmentIndex) {
                    activeStepIdx = i
                    break
                }
                if (i == route.steps.lastIndex) {
                    activeStepIdx = i
                }
            }
        }

        val nextStep = route.steps.getOrNull(activeStepIdx)
        val distToTurn = if (nextStep != null) {
            val stepIdxClamped = nextStep.startPolylineIndex.coerceIn(0, (cumDist.size - 1).coerceAtLeast(0))
            val alongRoute = (cumDist.getOrElse(stepIdxClamped) { snap.traveledDistanceMeters } - snap.traveledDistanceMeters)
            if (alongRoute > 5.0) alongRoute else haversineMeters(
                location.latitude,
                location.longitude,
                nextStep.maneuverPoint.lat,
                nextStep.maneuverPoint.lng
            )
        } else {
            snap.remainingDistanceMeters
        }

        val totalRouteDist = route.totalDistanceMeters.coerceAtLeast(1.0)
        val fractionRemaining = (snap.remainingDistanceMeters / totalRouteDist).coerceIn(0.0, 1.0)
        val remainingDuration = (route.totalDurationSeconds * fractionRemaining).coerceAtLeast(
            snap.remainingDistanceMeters / route.travelMode.avgSpeedMetersPerSec.coerceAtLeast(1.0)
        )

        val speedMps = if (location.hasSpeed() && location.speed.isFinite() && location.speed >= 0f) {
            location.speed
        } else {
            0f
        }
        val speedKmh = (speedMps * 3.6f).toInt().coerceIn(0, 240)

        // Prefer GPS bearing when moving (> 1.4 m/s), otherwise route tangent or compass azimuth
        val heading = when {
            location.hasBearing() && speedMps > 1.4f -> location.bearing
            compassAzimuthDeg.isFinite() -> compassAzimuthDeg
            else -> snap.routeBearingDegrees
        }

        val isOffRoute = !hasArrived && snap.crossTrackMeters > 48.0

        return previousState.copy(
            currentStepIndex = activeStepIdx,
            distanceToNextTurnMeters = distToTurn.coerceAtLeast(0.0),
            remainingDistanceMeters = if (hasArrived) 0.0 else snap.remainingDistanceMeters,
            remainingDurationSeconds = if (hasArrived) 0.0 else remainingDuration,
            speedKmh = speedKmh,
            userSnappedPoint = if (snap.crossTrackMeters < 35.0) snap.snappedPoint else NavLatLng(location.latitude, location.longitude),
            traveledSegmentIndex = snap.segmentIndex,
            headingDegrees = heading,
            isOffRoute = isOffRoute,
            hasArrived = hasArrived
        )
    }
}
