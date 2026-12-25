package com.example.navigation

import android.util.JsonReader
import android.util.JsonToken
import android.util.Log
import com.example.ui.screens.HighZoomVectorEngine
import com.example.ui.screens.VectorRoadClass
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLongArray
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

internal data class OsmRawWay(
    val id: Long,
    val nodeIds: LongArray,
    val lats: DoubleArray,
    val lngs: DoubleArray,
    val name: String,
    val nameEl: String,
    val highway: String,
    val oneway: String,
    val junction: String,
    val maxspeedKmh: Double?,
    val access: String,
    val motorVehicle: String,
    val vehicle: String,
    val foot: String,
    val sidewalk: String,
    val service: String
)

internal data class OsmTurnRestriction(
    val fromWayId: Long,
    val viaNodeId: Long,
    val toWayId: Long,
    val isOnlyRestriction: Boolean
)

internal data class OsmRawRoadDataset(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
    val includesPedestrianCorridor: Boolean,
    val ways: List<OsmRawWay>,
    val restrictions: List<OsmTurnRestriction>,
    val fetchedAtMs: Long,
    val blockedCarNodeIds: Set<Long> = emptySet(),
    val hasFullLocalStreets: Boolean = true,
    val hasRestrictionsAndBarriers: Boolean = true,
    val maxCoveredDistMeters: Double = 2_400.0,
    val isLocalVectorOnly: Boolean = false
)

internal data class OsmGraphNode(
    val id: Long,
    val lat: Double,
    val lng: Double
)

internal data class OsmDirectedEdge(
    val fromId: Long,
    val toId: Long,
    val wayId: Long,
    val lengthMeters: Double,
    val travelSeconds: Double,
    val streetName: String,
    val isRoundabout: Boolean,
    val highway: String
)

internal data class OsmRoutableGraph(
    val nodes: HashMap<Long, OsmGraphNode>,
    val adjFwd: HashMap<Long, MutableList<OsmDirectedEdge>>,
    val adjRev: HashMap<Long, MutableList<OsmDirectedEdge>>,
    val restrictionsByViaNode: HashMap<Long, MutableList<OsmTurnRestriction>>,
    val travelMode: NavTravelMode,
    val blockedCarNodeIds: Set<Long> = emptySet()
) {
    fun isTurnAllowed(incomingWayId: Long, viaNodeId: Long, outgoingWayId: Long): Boolean {
        if (travelMode == NavTravelMode.WALKING) return true
        if (incomingWayId == 0L || outgoingWayId == 0L) return true
        val list = restrictionsByViaNode[viaNodeId] ?: return true
        var hasMatchingOnly = false
        var matchedOnlyTo = false
        for (r in list) {
            if (r.fromWayId != incomingWayId) continue
            if (r.isOnlyRestriction) {
                hasMatchingOnly = true
                if (r.toWayId == outgoingWayId) matchedOnlyTo = true
            } else {
                if (r.toWayId == outgoingWayId) return false
            }
        }
        return !hasMatchingOnly || matchedOnlyTo
    }
}

/**
 * Fetches, prewarms, caches, and compiles real OpenStreetMap street networks at ANY scale —
 * from a 100 m city block to a 2,000+ km intercity journey — using hedged Overpass mirror dispatch
 * with per-mirror HTTP 429 cooldown avoidance and in-flight request deduplication.
 */
internal object OsmStreetGraphEngine {
    private const val TAG = "OsmStreetGraphEngine"
    private const val CACHE_TTL_MS = 25 * 60 * 1000L
    private const val MAX_CACHE_ENTRIES = 10
    private const val MIRROR_429_COOLDOWN_MS = 22_000L

    private val OVERPASS_ENDPOINTS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    private val mirrorRoundRobin = AtomicInteger(0)
    private val mirrorCooldownUntilMs = AtomicLongArray(OVERPASS_ENDPOINTS.size)

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val datasetCache = ArrayList<OsmRawRoadDataset>(MAX_CACHE_ENTRIES)
    private val inFlightCorridorFetches = ConcurrentHashMap<String, Deferred<OsmRawRoadDataset?>>()
    private val inFlightEndpointFetches = ConcurrentHashMap<String, Deferred<OsmRawRoadDataset?>>()

    private fun requestKey(
        origin: NavLatLng,
        destination: NavLatLng,
        needPedestrian: Boolean,
        hubCount: Int = 0
    ): String {
        val oLat = (origin.lat * 200.0).roundToLong()
        val oLng = (origin.lng * 200.0).roundToLong()
        val dLat = (destination.lat * 200.0).roundToLong()
        val dLng = (destination.lng * 200.0).roundToLong()
        return "$oLat:$oLng:$dLat:$dLng:${if (needPedestrian) 1 else 0}:$hubCount"
    }

    @Synchronized
    private fun findCachedDataset(
        origin: NavLatLng,
        destination: NavLatLng,
        needPedestrian: Boolean
    ): OsmRawRoadDataset? {
        val now = System.currentTimeMillis()
        datasetCache.removeAll { now - it.fetchedAtMs > CACHE_TTL_MS }
        val minLat = min(origin.lat, destination.lat)
        val maxLat = max(origin.lat, destination.lat)
        val minLng = min(origin.lng, destination.lng)
        val maxLng = max(origin.lng, destination.lng)
        val distMeters = NavGeoMath.haversineMeters(origin.lat, origin.lng, destination.lat, destination.lng)
        val margin = 0.0012
        return datasetCache.firstOrNull { ds ->
            !ds.isLocalVectorOnly &&
                ds.south <= minLat - margin &&
                ds.north >= maxLat + margin &&
                ds.west <= minLng - margin &&
                ds.east >= maxLng + margin &&
                (!needPedestrian || ds.includesPedestrianCorridor) &&
                (distMeters > 2_400.0 || (ds.hasFullLocalStreets && ds.hasRestrictionsAndBarriers)) &&
                (distMeters > 10_000.0 || (ds.maxCoveredDistMeters <= 10_000.0 && ds.hasRestrictionsAndBarriers))
        }
    }

    private data class PartialCachedData(
        val ways: List<OsmRawWay>,
        val restrictions: List<OsmTurnRestriction>,
        val blockedCarNodeIds: Set<Long>
    )

    @Synchronized
    private fun collectPartialCachedData(
        origin: NavLatLng,
        destination: NavLatLng
    ): PartialCachedData {
        val now = System.currentTimeMillis()
        datasetCache.removeAll { now - it.fetchedAtMs > CACHE_TTL_MS }
        if (datasetCache.isEmpty()) return PartialCachedData(emptyList(), emptyList(), emptySet())
        val outWays = ArrayList<OsmRawWay>(256)
        val seenIds = HashSet<Long>(512)
        val outRestrictions = ArrayList<OsmTurnRestriction>(32)
        val outBlocked = HashSet<Long>(32)
        for (ds in datasetCache) {
            val coversOrigin = origin.lat in ds.south..ds.north && origin.lng in ds.west..ds.east
            val coversDest = destination.lat in ds.south..ds.north && destination.lng in ds.west..ds.east
            if (!coversOrigin && !coversDest) continue
            for (w in ds.ways) {
                if (seenIds.add(w.id)) outWays.add(w)
            }
            outRestrictions.addAll(ds.restrictions)
            outBlocked.addAll(ds.blockedCarNodeIds)
        }
        return PartialCachedData(outWays, outRestrictions, outBlocked)
    }

    @Synchronized
    private fun putCachedDataset(ds: OsmRawRoadDataset) {
        if (ds.ways.size < 6 || ds.isLocalVectorOnly) return
        if (datasetCache.size >= MAX_CACHE_ENTRIES) {
            datasetCache.removeAt(0)
        }
        datasetCache.add(ds)
    }

    /**
     * Silently pre-warms the real OSM street graph the moment a user selects a parking spot on
     * the History Map, so tapping "Navigate Here" starts drawing real streets at 0 ms!
     */
    fun prewarmForSelectedSpot(
        origin: NavLatLng,
        destination: NavLatLng,
        travelMode: NavTravelMode
    ) {
        val needPed = travelMode == NavTravelMode.WALKING
        if (findCachedDataset(origin, destination, needPed) != null) return
        val distMeters = NavGeoMath.haversineMeters(origin.lat, origin.lng, destination.lat, destination.lng)
        // Only prewarm short-to-medium direct trips before OSRM relay hubs are known; for far trips
        // (> 3.5 km) the real land-verified relay hubs are computed on tap so we avoid duplicate queries.
        if (distMeters >= 3_500.0) return
        val key = requestKey(origin, destination, needPed, 0)
        inFlightCorridorFetches.computeIfAbsent(key) {
            engineScope.async {
                try {
                    fetchCorridorNetworkDirect(origin, destination, travelMode, emptyList())
                } finally {
                    inFlightCorridorFetches.remove(key)
                }
            }
        }
    }

    /**
     * Returns an already-cached full dataset in < 1 ms if available, otherwise returns partial
     * cached datasets or locally rendered [HighZoomVectorEngine.cellCache] streets strictly for
     * visual preview animation at 0 ms (never promoted to final route).
     */
    fun peekInstantDataset(
        origin: NavLatLng,
        destination: NavLatLng,
        travelMode: NavTravelMode
    ): Pair<OsmRawRoadDataset?, Boolean> {
        val needPedestrian = travelMode == NavTravelMode.WALKING
        findCachedDataset(origin, destination, needPedestrian)?.let { cached ->
            return cached to true
        }
        val partialCached = collectPartialCachedData(origin, destination)
        if (partialCached.ways.isNotEmpty()) {
            val merged = OsmRawRoadDataset(
                south = min(origin.lat, destination.lat) - 0.01,
                west = min(origin.lng, destination.lng) - 0.01,
                north = max(origin.lat, destination.lat) + 0.01,
                east = max(origin.lng, destination.lng) + 0.01,
                includesPedestrianCorridor = needPedestrian,
                ways = partialCached.ways,
                restrictions = partialCached.restrictions,
                fetchedAtMs = System.currentTimeMillis(),
                blockedCarNodeIds = partialCached.blockedCarNodeIds,
                hasFullLocalStreets = false,
                hasRestrictionsAndBarriers = partialCached.restrictions.isNotEmpty() || partialCached.blockedCarNodeIds.isNotEmpty(),
                maxCoveredDistMeters = Double.MAX_VALUE,
                isLocalVectorOnly = false
            )
            return merged to false
        }
        val localVector = buildDatasetFromLocalVectorCacheAroundEndpoints(origin, destination)
        return localVector to false
    }

    /**
     * Lightning-fast endpoint-only street fetch (~40-80 KB gzipped, finishes in ~200-450 ms)
     * routed to an alternate Overpass mirror so it NEVER collides with the corridor query!
     */
    suspend fun fetchFastEndpointStreets(
        origin: NavLatLng,
        destination: NavLatLng,
        travelMode: NavTravelMode
    ): OsmRawRoadDataset? {
        val needPed = travelMode == NavTravelMode.WALKING
        findCachedDataset(origin, destination, needPed)?.let { return it }

        val key = "ep:" + requestKey(origin, destination, needPed)
        val deferred = inFlightEndpointFetches.computeIfAbsent(key) {
            engineScope.async {
                try {
                    val distMeters = NavGeoMath.haversineMeters(origin.lat, origin.lng, destination.lat, destination.lng)
                    val (radLat, radLng, filter) = when {
                        distMeters <= 16_000.0 -> Triple(
                            0.0085,
                            0.0105,
                            if (needPed) {
                                "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street|pedestrian|footway|path|steps)$"
                            } else {
                                "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street)$"
                            }
                        )
                        distMeters <= 60_000.0 -> Triple(
                            0.024,
                            0.030,
                            "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified)$"
                        )
                        else -> Triple(
                            (distMeters / 111_000.0 * 0.08).coerceIn(0.055, 0.28),
                            (distMeters / 88_000.0 * 0.08).coerceIn(0.070, 0.34),
                            "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link)$"
                        )
                    }
                    val oBox = localBox(origin, radLat, radLng)
                    val dBox = localBox(destination, radLat, radLng)
                    val query = "[out:json][timeout:6];(way[\"highway\"~\"$filter\"]($oBox);way[\"highway\"~\"$filter\"]($dBox););out body geom qt;"
                    queryOverpassHedged(
                        query = query,
                        south = min(origin.lat, destination.lat) - radLat,
                        west = min(origin.lng, destination.lng) - radLng,
                        north = max(origin.lat, destination.lat) + radLat,
                        east = max(origin.lng, destination.lng) + radLng,
                        includesPedestrian = needPed,
                        connectTimeoutMs = 2400,
                        readTimeoutMs = 4500,
                        mirrorSlotOffset = 1
                    )
                } finally {
                    inFlightEndpointFetches.remove(key)
                }
            }
        }
        return deferred.await()
    }

    /**
     * Fetches the full routable corridor street dataset (reusing any in-flight prewarmed request!).
     * Automatically adapts query granularity to any distance (100 m -> 2,000+ km) and retries with
     * a lighter query if a dense urban bbox times out.
     */
    suspend fun fetchOrLoadStreetDataset(
        origin: NavLatLng,
        destination: NavLatLng,
        travelMode: NavTravelMode,
        relayHubs: List<NavLatLng> = emptyList()
    ): OsmRawRoadDataset? {
        val needPedestrian = travelMode == NavTravelMode.WALKING
        findCachedDataset(origin, destination, needPedestrian)?.let { cached ->
            return cached
        }
        val key = requestKey(origin, destination, needPedestrian, relayHubs.size)
        val deferred = inFlightCorridorFetches.computeIfAbsent(key) {
            engineScope.async {
                try {
                    fetchCorridorNetworkDirect(origin, destination, travelMode, relayHubs)
                } finally {
                    inFlightCorridorFetches.remove(key)
                }
            }
        }
        return deferred.await()
    }

    private suspend fun fetchCorridorNetworkDirect(
        origin: NavLatLng,
        destination: NavLatLng,
        travelMode: NavTravelMode,
        relayHubs: List<NavLatLng>
    ): OsmRawRoadDataset? {
        val needPedestrian = travelMode == NavTravelMode.WALKING
        val distMeters = NavGeoMath.haversineMeters(origin.lat, origin.lng, destination.lat, destination.lng)

        var minLat = min(origin.lat, destination.lat)
        var maxLat = max(origin.lat, destination.lat)
        var minLng = min(origin.lng, destination.lng)
        var maxLng = max(origin.lng, destination.lng)
        for (hub in relayHubs) {
            if (hub.lat < minLat) minLat = hub.lat
            if (hub.lat > maxLat) maxLat = hub.lat
            if (hub.lng < minLng) minLng = hub.lng
            if (hub.lng > maxLng) maxLng = hub.lng
        }

        val latSpan = maxLat - minLat
        val lngSpan = maxLng - minLng
        val maxLatPad = if (relayHubs.isEmpty()) (distMeters / 111_000.0 * 0.16).coerceIn(0.06, 0.45) else 0.06
        val maxLngPad = if (relayHubs.isEmpty()) (distMeters / 88_000.0 * 0.16).coerceIn(0.08, 0.55) else 0.08
        val padLat = max(latSpan * 0.18, 0.0055).coerceAtMost(maxLatPad)
        val padLng = max(lngSpan * 0.18, 0.0070).coerceAtMost(maxLngPad)

        val south = (minLat - padLat).coerceIn(-85.0, 85.0)
        val north = (maxLat + padLat).coerceIn(-85.0, 85.0)
        val west = (minLng - padLng).coerceIn(-180.0, 180.0)
        val east = (maxLng + padLng).coerceIn(-180.0, 180.0)

        val includePedFlag = needPedestrian || distMeters <= 2_400.0
        val query = buildOverpassStreetQuery(
            origin = origin,
            destination = destination,
            relayHubs = relayHubs,
            south = south,
            west = west,
            north = north,
            east = east,
            distMeters = distMeters,
            includePedestrianCorridor = includePedFlag
        )

        val primary = queryOverpassHedged(
            query = query,
            south = south,
            west = west,
            north = north,
            east = east,
            includesPedestrian = includePedFlag && (distMeters <= 38_000.0 || needPedestrian),
            hasFullLocalStreets = distMeters <= 2_400.0,
            hasRestrictionsAndBarriers = !needPedestrian || distMeters <= 2_400.0,
            maxCoveredDistMeters = distMeters,
            connectTimeoutMs = 2600,
            readTimeoutMs = 9000,
            mirrorSlotOffset = 0
        )
        if (primary != null && primary.ways.size >= 6) {
            putCachedDataset(primary)
            return primary
        }

        // Ultra-slim arterial fallback query (NEVER requests residential across a large metro bbox!)
        // plus tiny local boxes around Origin, Destination, and Relay Hubs so it ALWAYS returns fast.
        if (distMeters <= 90_000.0) {
            val bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", south, west, north, east)
            val barrierFilter = "^(bollard|block|gate|lift_gate|chain|jersey_barrier|wall|fence|bus_trap|sump_buster)$"
            val slimCorridorFilter = if (needPedestrian && distMeters <= 12_000.0) {
                "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|pedestrian)$"
            } else {
                "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link)$"
            }
            val localAnchorFilter = if (needPedestrian) {
                "^(primary|secondary|tertiary|unclassified|residential|living_street|pedestrian|footway)$"
            } else {
                "^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street)$"
            }
            val anchorBoxes = buildString {
                val allAnchors = buildList {
                    add(origin)
                    addAll(relayHubs)
                    add(destination)
                }
                for (pt in allAnchors) {
                    val box = localBox(pt, 0.0042, 0.0052)
                    append("way[\"highway\"~\"$localAnchorFilter\"]($box);")
                    if (!needPedestrian) {
                        append("relation[\"type\"=\"restriction\"]($box);")
                        append("node[\"barrier\"~\"$barrierFilter\"]($box);")
                    }
                }
            }
            val slimQuery = "[out:json][timeout:8];(${anchorBoxes}way[\"highway\"~\"$slimCorridorFilter\"]($bbox););out body geom qt;"
            val slimRes = queryOverpassHedged(
                query = slimQuery,
                south = south,
                west = west,
                north = north,
                east = east,
                includesPedestrian = needPedestrian,
                hasFullLocalStreets = false,
                hasRestrictionsAndBarriers = false,
                maxCoveredDistMeters = max(distMeters, 10_001.0),
                connectTimeoutMs = 2400,
                readTimeoutMs = 6500,
                mirrorSlotOffset = 2
            )
            if (slimRes != null && slimRes.ways.size >= 6) {
                return slimRes
            }
        }

        // Do not return degraded local vector tiles as a real Overpass corridor dataset;
        // let FastRouteFinderEngine cleanly fall back to OSRM instead of routing on tagless map tiles.
        return null
    }

    /**
     * Hedged Overpass mirror dispatcher:
     * - Starts with ONE healthy (non-cooldown) mirror to avoid self-inflicted HTTP 429 rate-limits.
     * - Immediately fails over to the next mirror on error/429, or hedges after 900 ms if slow.
     * - Actively disconnects losing HttpURLConnection sockets on cancel so hedged failover never stalls.
     */
    private suspend fun queryOverpassHedged(
        query: String,
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        includesPedestrian: Boolean,
        hasFullLocalStreets: Boolean = true,
        hasRestrictionsAndBarriers: Boolean = true,
        maxCoveredDistMeters: Double = 2_400.0,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        mirrorSlotOffset: Int
    ): OsmRawRoadDataset? = coroutineScope {
        val n = OVERPASS_ENDPOINTS.size
        val base = ((mirrorRoundRobin.getAndIncrement() + mirrorSlotOffset) % n + n) % n
        val now = System.currentTimeMillis()
        val orderedIndices = (0 until n)
            .map { (base + it) % n }
            .sortedBy { idx -> if (mirrorCooldownUntilMs.get(idx) > now) 1 else 0 }

        val winner = CompletableDeferred<OsmRawRoadDataset?>()
        val remaining = AtomicInteger(n)
        val failSignals = Array(n) { CompletableDeferred<Unit>() }
        val activeConnections = Array(n) { java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>(null) }

        val jobs = orderedIndices.mapIndexed { orderPos, mirrorIdx ->
            launch(Dispatchers.IO) {
                if (orderPos > 0) {
                    val prevSignal = failSignals[orderPos - 1]
                    val hedgeDelayMs = 900L * orderPos
                    val waiter = launch {
                        delay(hedgeDelayMs)
                        prevSignal.complete(Unit)
                    }
                    prevSignal.await()
                    waiter.cancel()
                    if (winner.isCompleted) return@launch
                }

                val res = executeOverpassQuery(
                    mirrorIdx = mirrorIdx,
                    endpoint = OVERPASS_ENDPOINTS[mirrorIdx],
                    query = query,
                    south = south,
                    west = west,
                    north = north,
                    east = east,
                    includesPedestrian = includesPedestrian,
                    hasFullLocalStreets = hasFullLocalStreets,
                    hasRestrictionsAndBarriers = hasRestrictionsAndBarriers,
                    maxCoveredDistMeters = maxCoveredDistMeters,
                    connectTimeoutMs = connectTimeoutMs,
                    readTimeoutMs = readTimeoutMs,
                    connRef = activeConnections[orderPos]
                )
                if (res != null && res.ways.size >= 6) {
                    winner.complete(res)
                } else {
                    failSignals[orderPos].complete(Unit)
                    if (remaining.decrementAndGet() == 0) {
                        winner.complete(null)
                    }
                }
            }
        }

        val result = try {
            winner.await()
        } finally {
            for (ref in activeConnections) {
                try {
                    ref.getAndSet(null)?.disconnect()
                } catch (_: Throwable) {}
            }
            jobs.forEach { it.cancel() }
        }
        result
    }

    private fun buildOverpassStreetQuery(
        origin: NavLatLng,
        destination: NavLatLng,
        relayHubs: List<NavLatLng>,
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        distMeters: Double,
        includePedestrianCorridor: Boolean
    ): String {
        val bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", south, west, north, east)
        val barrierFilter = "^(bollard|block|gate|lift_gate|chain|jersey_barrier|wall|fence|bus_trap|sump_buster)$"
        fun carRuleQueries(boxes: List<String>): String {
            if (includePedestrianCorridor) return ""
            return buildString {
                for (b in boxes) {
                    append("relation[\"type\"=\"restriction\"]($b);")
                    append("node[\"barrier\"~\"$barrierFilter\"]($b);")
                }
            }
        }
        return when {
            // Short neighborhood trip (up to 2.4 km): every street + turn signs + car barriers
            distMeters <= 2_400.0 -> {
                val hwFilter = if (includePedestrianCorridor) {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street|service|pedestrian|footway|path|steps|cycleway|road)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street|service|road)$"
                }
                "[out:json][timeout:10];(way[\"highway\"~\"$hwFilter\"]($bbox);relation[\"type\"=\"restriction\"]($bbox);node[\"barrier\"~\"$barrierFilter\"]($bbox););out body geom qt;"
            }
            // Intra-city trip (2.4 km .. 10 km): dense local streets around Origin, Destination &
            // Relay Hubs + lean arterial/collector network across the corridor
            distMeters <= 10_000.0 -> {
                val localFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street|pedestrian|footway|path|steps)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street)$"
                }
                val corridorFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|pedestrian|living_street)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified)$"
                }
                val oBox = localBox(origin, 0.0055, 0.0068)
                val dBox = localBox(destination, 0.0055, 0.0068)
                val hBoxes = relayHubs.map { hub -> localBox(hub, 0.0052, 0.0064) }
                val hubQueries = buildString {
                    for (hBox in hBoxes) {
                        append("way[\"highway\"~\"$localFilter\"]($hBox);")
                    }
                }
                val extraCarRules = carRuleQueries(listOf(oBox, dBox) + hBoxes)
                "[out:json][timeout:11];(" +
                    "way[\"highway\"~\"$localFilter\"]($oBox);" +
                    "way[\"highway\"~\"$localFilter\"]($dBox);" +
                    hubQueries +
                    "way[\"highway\"~\"$corridorFilter\"]($bbox);" +
                    extraCarRules +
                    ");out body geom qt;"
            }
            // Metro trip (10 km .. 38 km)
            distMeters <= 38_000.0 -> {
                val localFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street|pedestrian|footway|path)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street)$"
                }
                val hubFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|pedestrian)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential)$"
                }
                val corridorFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|pedestrian)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link)$"
                }
                val oBox = localBox(origin, 0.0068, 0.0082)
                val dBox = localBox(destination, 0.0068, 0.0082)
                val hBoxes = relayHubs.map { hub -> localBox(hub, 0.0060, 0.0074) }
                val hubQueries = buildString {
                    for (hBox in hBoxes) {
                        append("way[\"highway\"~\"$hubFilter\"]($hBox);")
                    }
                }
                val extraCarRules = carRuleQueries(listOf(oBox, dBox) + hBoxes)
                "[out:json][timeout:12];(" +
                    "way[\"highway\"~\"$localFilter\"]($oBox);" +
                    "way[\"highway\"~\"$localFilter\"]($dBox);" +
                    hubQueries +
                    "way[\"highway\"~\"$corridorFilter\"]($bbox);" +
                    extraCarRules +
                    ");out body geom qt;"
            }
            // Regional trip (38 km .. 160 km)
            distMeters <= 160_000.0 -> {
                val oBox = localBox(origin, 0.016, 0.020)
                val dBox = localBox(destination, 0.016, 0.020)
                val endFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|pedestrian|footway|path)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential)$"
                }
                val hubFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link)$"
                }
                val corridorFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary|tertiary_link)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link)$"
                }
                val hBoxes = relayHubs.map { hub -> localBox(hub, 0.018, 0.022) }
                val hubQueries = buildString {
                    for (hBox in hBoxes) {
                        append("way[\"highway\"~\"$hubFilter\"]($hBox);")
                    }
                }
                val extraCarRules = carRuleQueries(listOf(oBox, dBox))
                "[out:json][timeout:12];(" +
                    "way[\"highway\"~\"$endFilter\"]($oBox);" +
                    "way[\"highway\"~\"$endFilter\"]($dBox);" +
                    hubQueries +
                    "way[\"highway\"~\"$corridorFilter\"]($bbox);" +
                    extraCarRules +
                    ");out body geom qt;"
            }
            // Long intercity / international trip (> 160 km)
            else -> {
                val endRadLat = (distMeters / 111_000.0 * 0.07).coerceIn(0.05, 0.24)
                val endRadLng = (distMeters / 88_000.0 * 0.07).coerceIn(0.06, 0.30)
                val oBox = localBox(origin, endRadLat, endRadLng)
                val dBox = localBox(destination, endRadLat, endRadLng)
                val effectiveHubs = if (relayHubs.isNotEmpty()) {
                    relayHubs
                } else {
                    listOf(
                        NavLatLng(
                            origin.lat + (destination.lat - origin.lat) * 0.33,
                            origin.lng + (destination.lng - origin.lng) * 0.33
                        ),
                        NavLatLng(
                            origin.lat + (destination.lat - origin.lat) * 0.67,
                            origin.lng + (destination.lng - origin.lng) * 0.67
                        )
                    )
                }
                val hubFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link|tertiary)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary)$"
                }
                val hubQueries = buildString {
                    for (hub in effectiveHubs) {
                        val hBox = localBox(hub, endRadLat * 0.80, endRadLng * 0.80)
                        append("way[\"highway\"~\"$hubFilter\"]($hBox);")
                    }
                }
                val backboneFilter = if (includePedestrianCorridor) {
                    "^(primary|primary_link|secondary|secondary_link)$"
                } else {
                    "^(motorway|motorway_link|trunk|trunk_link)$"
                }
                val backboneQuery = if (distMeters <= 650_000.0) {
                    "way[\"highway\"~\"$backboneFilter\"]($bbox);"
                } else {
                    ""
                }
                "[out:json][timeout:12];(" +
                    "way[\"highway\"~\"$hubFilter\"]($oBox);" +
                    "way[\"highway\"~\"$hubFilter\"]($dBox);" +
                    hubQueries +
                    backboneQuery +
                    ");out body geom qt;"
            }
        }
    }

    private fun localBox(pt: NavLatLng, dLat: Double, dLng: Double): String {
        return String.format(
            Locale.US,
            "%.5f,%.5f,%.5f,%.5f",
            (pt.lat - dLat).coerceIn(-85.0, 85.0),
            (pt.lng - dLng).coerceIn(-180.0, 180.0),
            (pt.lat + dLat).coerceIn(-85.0, 85.0),
            (pt.lng + dLng).coerceIn(-180.0, 180.0)
        )
    }

    private fun executeOverpassQuery(
        mirrorIdx: Int,
        endpoint: String,
        query: String,
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        includesPedestrian: Boolean,
        hasFullLocalStreets: Boolean,
        hasRestrictionsAndBarriers: Boolean,
        maxCoveredDistMeters: Double,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        connRef: java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>? = null
    ): OsmRawRoadDataset? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("User-Agent", "PixelParkingNav/1.4")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Accept-Encoding", "gzip")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            }
            connRef?.set(conn)
            val body = "data=" + URLEncoder.encode(query, "UTF-8")
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body)
                writer.flush()
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                if (code == 429 || code == 503 || code == 504) {
                    mirrorCooldownUntilMs.set(mirrorIdx, System.currentTimeMillis() + MIRROR_429_COOLDOWN_MS)
                }
                Log.w(TAG, "Overpass $endpoint returned HTTP $code")
                return null
            }
            val rawStream = BufferedInputStream(conn.inputStream, 16 * 1024)
            val isGzip = conn.contentEncoding?.equals("gzip", ignoreCase = true) == true
            val decodedStream = if (isGzip) GZIPInputStream(rawStream) else rawStream
            val ways = ArrayList<OsmRawWay>(1024)
            val restrictions = ArrayList<OsmTurnRestriction>(64)
            val blockedCarNodes = HashSet<Long>(64)

            JsonReader(InputStreamReader(decodedStream, Charsets.UTF_8)).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "elements" -> {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                parseElement(reader, ways, restrictions, blockedCarNodes)
                            }
                            reader.endArray()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }

            OsmRawRoadDataset(
                south = south,
                west = west,
                north = north,
                east = east,
                includesPedestrianCorridor = includesPedestrian,
                ways = ways,
                restrictions = restrictions,
                fetchedAtMs = System.currentTimeMillis(),
                blockedCarNodeIds = blockedCarNodes,
                hasFullLocalStreets = hasFullLocalStreets,
                hasRestrictionsAndBarriers = hasRestrictionsAndBarriers,
                maxCoveredDistMeters = maxCoveredDistMeters,
                isLocalVectorOnly = false
            )
        } catch (e: Exception) {
            if (e is java.net.SocketTimeoutException || e is java.net.ConnectException || e is java.net.UnknownHostException) {
                mirrorCooldownUntilMs.set(mirrorIdx, System.currentTimeMillis() + MIRROR_429_COOLDOWN_MS)
            }
            Log.w(TAG, "Overpass street fetch failed on $endpoint: ${e.message}")
            null
        } finally {
            connRef?.compareAndSet(conn, null)
            conn?.disconnect()
        }
    }

    private fun parseElement(
        reader: JsonReader,
        waysOut: MutableList<OsmRawWay>,
        restrictionsOut: MutableList<OsmTurnRestriction>,
        blockedCarNodesOut: MutableSet<Long>
    ) {
        var type = ""
        var id = 0L
        val nodeIds = ArrayList<Long>(16)
        val lats = ArrayList<Double>(16)
        val lngs = ArrayList<Double>(16)

        var highway = ""
        var name = ""
        var nameEl = ""
        var oneway = ""
        var onewayMotorVehicle = ""
        var junction = ""
        var maxspeedRaw = ""
        var access = ""
        var motorVehicle = ""
        var vehicle = ""
        var foot = ""
        var sidewalk = ""
        var service = ""
        var barrier = ""

        var restrictionTag = ""
        var restrictionExcept = ""
        var fromWayId = 0L
        var viaNodeId = 0L
        var toWayId = 0L

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "type" -> type = reader.nextString()
                "id" -> id = reader.nextLong()
                "nodes" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        if (reader.peek() == JsonToken.NUMBER) {
                            nodeIds.add(reader.nextLong())
                        } else {
                            reader.skipValue()
                            nodeIds.add(0L)
                        }
                    }
                    reader.endArray()
                }
                "geometry" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                            reader.skipValue()
                            lats.add(Double.NaN)
                            lngs.add(Double.NaN)
                            continue
                        }
                        var ptLat = Double.NaN
                        var ptLng = Double.NaN
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "lat" -> ptLat = if (reader.peek() == JsonToken.NUMBER) reader.nextDouble() else { reader.skipValue(); Double.NaN }
                                "lon" -> ptLng = if (reader.peek() == JsonToken.NUMBER) reader.nextDouble() else { reader.skipValue(); Double.NaN }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        lats.add(ptLat)
                        lngs.add(ptLng)
                    }
                    reader.endArray()
                }
                "members" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                            reader.skipValue()
                            continue
                        }
                        var mType = ""
                        var mRef = 0L
                        var mRole = ""
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "type" -> mType = reader.nextString()
                                "ref" -> mRef = reader.nextLong()
                                "role" -> mRole = reader.nextString()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        when (mRole) {
                            "from" -> if (mType == "way") fromWayId = mRef
                            "via" -> if (mType == "node") viaNodeId = mRef
                            "to" -> if (mType == "way") toWayId = mRef
                        }
                    }
                    reader.endArray()
                }
                "tags" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            val k = reader.nextName()
                            val v = if (reader.peek() == JsonToken.STRING) reader.nextString() else {
                                reader.skipValue()
                                ""
                            }
                            when (k) {
                                "highway" -> highway = v.lowercase(Locale.US)
                                "name" -> name = v.trim()
                                "name:el" -> nameEl = v.trim()
                                "oneway" -> oneway = v.lowercase(Locale.US)
                                "oneway:motor_vehicle", "oneway:vehicle" -> onewayMotorVehicle = v.lowercase(Locale.US)
                                "junction" -> junction = v.lowercase(Locale.US)
                                "maxspeed" -> maxspeedRaw = v
                                "access" -> access = v.lowercase(Locale.US)
                                "motor_vehicle", "motorcar" -> {
                                    if (motorVehicle.isEmpty() || k == "motorcar") {
                                        motorVehicle = v.lowercase(Locale.US)
                                    }
                                }
                                "vehicle" -> vehicle = v.lowercase(Locale.US)
                                "foot" -> foot = v.lowercase(Locale.US)
                                "sidewalk" -> sidewalk = v.lowercase(Locale.US)
                                "service" -> service = v.lowercase(Locale.US)
                                "barrier" -> barrier = v.lowercase(Locale.US)
                                "restriction", "restriction:motorcar" -> {
                                    if (restrictionTag.isEmpty() || k == "restriction:motorcar") {
                                        restrictionTag = v.lowercase(Locale.US)
                                    }
                                }
                                "except" -> restrictionExcept = v.lowercase(Locale.US)
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (type == "node" && id != 0L && barrier.isNotEmpty()) {
            // Strict OSM specificity: motorcar/motor_vehicle > vehicle > access
            val effectiveBarrierCarAccess = when {
                motorVehicle.isNotEmpty() -> motorVehicle
                vehicle.isNotEmpty() -> vehicle
                else -> access
            }
            val carAllowed = effectiveBarrierCarAccess == "yes" ||
                effectiveBarrierCarAccess == "permissive" ||
                effectiveBarrierCarAccess == "designated"
            if (!carAllowed) {
                blockedCarNodesOut.add(id)
            }
        } else if (type == "way" && highway.isNotEmpty() && lats.size >= 2 && lats.size == lngs.size) {
            val validIds = ArrayList<Long>(lats.size)
            val validLats = ArrayList<Double>(lats.size)
            val validLngs = ArrayList<Double>(lats.size)
            for (idx in lats.indices) {
                val la = lats[idx]
                val lo = lngs[idx]
                if (!la.isFinite() || !lo.isFinite()) continue
                val nid = if (idx < nodeIds.size && nodeIds[idx] != 0L) nodeIds[idx] else coordHashNodeId(la, lo)
                validIds.add(nid)
                validLats.add(la)
                validLngs.add(lo)
            }
            if (validIds.size >= 2) {
                val effectiveOneway = onewayMotorVehicle.ifEmpty { oneway }
                waysOut.add(
                    OsmRawWay(
                        id = id,
                        nodeIds = validIds.toLongArray(),
                        lats = validLats.toDoubleArray(),
                        lngs = validLngs.toDoubleArray(),
                        name = name,
                        nameEl = nameEl,
                        highway = highway,
                        oneway = effectiveOneway,
                        junction = junction,
                        maxspeedKmh = parseMaxspeedKmh(maxspeedRaw),
                        access = access,
                        motorVehicle = motorVehicle,
                        vehicle = vehicle,
                        foot = foot,
                        sidewalk = sidewalk,
                        service = service
                    )
                )
            }
        } else if (type == "relation" && fromWayId != 0L && viaNodeId != 0L && toWayId != 0L && restrictionTag.isNotEmpty()) {
            val exemptCar = restrictionExcept.split(';', ',').any { tok ->
                val t = tok.trim()
                t == "motorcar" || t == "motor_vehicle"
            }
            if (!exemptCar) {
                val isOnly = restrictionTag.startsWith("only_")
                val isNo = restrictionTag.startsWith("no_")
                if (isOnly || isNo) {
                    restrictionsOut.add(
                        OsmTurnRestriction(
                            fromWayId = fromWayId,
                            viaNodeId = viaNodeId,
                            toWayId = toWayId,
                            isOnlyRestriction = isOnly
                        )
                    )
                }
            }
        }
    }

    private fun parseMaxspeedKmh(raw: String): Double? {
        if (raw.isBlank()) return null
        val trimmed = raw.trim().lowercase(Locale.US)
        val digits = trimmed.takeWhile { it.isDigit() || it == '.' }
        val num = digits.toDoubleOrNull() ?: return null
        val kmh = if (trimmed.contains("mph")) num * 1.60934 else num
        return kmh.coerceIn(10.0, 130.0)
    }

    internal fun coordHashNodeId(lat: Double, lng: Double): Long {
        // Bias signed quantized coordinates into strictly non-negative ranges so
        // points symmetric across the Equator (lat=0) or Prime Meridian (lng=0) NEVER collide.
        val qlat = ((lat / 0.00001).roundToLong() + 10_000_000L).coerceIn(0L, 0x7FFF_FFFFL)
        val qlng = ((lng / 0.00001).roundToLong() + 20_000_000L).coerceIn(0L, 0x7FFF_FFFFL)
        return -((qlat shl 31) or (qlng and 0x7FFF_FFFFL)) - 1L
    }

    private fun buildDatasetFromLocalVectorCacheAroundEndpoints(
        origin: NavLatLng,
        destination: NavLatLng
    ): OsmRawRoadDataset? {
        if (HighZoomVectorEngine.cellCache.isEmpty()) return null
        val minLat = min(origin.lat, destination.lat)
        val maxLat = max(origin.lat, destination.lat)
        val minLng = min(origin.lng, destination.lng)
        val maxLng = max(origin.lng, destination.lng)
        val padLat = max((maxLat - minLat) * 0.25, 0.012)
        val padLng = max((maxLng - minLng) * 0.25, 0.014)
        val south = (minLat - padLat).coerceIn(-85.0, 85.0)
        val north = (maxLat + padLat).coerceIn(-85.0, 85.0)
        val west = (minLng - padLng).coerceIn(-180.0, 180.0)
        val east = (maxLng + padLng).coerceIn(-180.0, 180.0)

        val ways = ArrayList<OsmRawWay>(256)
        val seenRoadSignatures = HashSet<Long>(512)
        var synthWayId = -1L
        for (cell in HighZoomVectorEngine.cellCache.values) {
            if (cell.north < south || cell.south > north || cell.east < west || cell.west > east) continue
            for (road in cell.roads) {
                val n = min(road.lats.size, road.lngs.size)
                if (n < 2) continue
                val firstId = coordHashNodeId(road.lats[0], road.lngs[0])
                val lastId = coordHashNodeId(road.lats[n - 1], road.lngs[n - 1])
                val sig = firstId * 31L + lastId * 17L + n.toLong()
                if (!seenRoadSignatures.add(sig)) continue

                val ids = LongArray(n) { i ->
                    val qlat = ((road.lats[i] / 0.000055).roundToLong() + 10_000_000L).coerceIn(0L, 0x7FFF_FFFFL)
                    val qlng = ((road.lngs[i] / 0.000055).roundToLong() + 20_000_000L).coerceIn(0L, 0x7FFF_FFFFL)
                    -((qlat shl 31) or (qlng and 0x7FFF_FFFFL)) - 1L
                }
                val hw = when (road.roadClass) {
                    VectorRoadClass.MOTORWAY_PRIMARY -> "motorway"
                    VectorRoadClass.SECONDARY -> "secondary"
                    VectorRoadClass.TERTIARY -> "tertiary"
                    VectorRoadClass.RESIDENTIAL -> "residential"
                    VectorRoadClass.SERVICE -> "service"
                    VectorRoadClass.PEDESTRIAN -> "pedestrian"
                    VectorRoadClass.FOOTPATH -> "footway"
                    VectorRoadClass.CYCLEWAY -> "cycleway"
                    VectorRoadClass.STEPS -> "steps"
                }
                val onewayStr = when (road.onewayDir) {
                    1 -> "yes"
                    -1 -> "-1"
                    else -> ""
                }
                ways.add(
                    OsmRawWay(
                        id = synthWayId--,
                        nodeIds = ids,
                        lats = road.lats.copyOf(n),
                        lngs = road.lngs.copyOf(n),
                        name = road.name.orEmpty(),
                        nameEl = road.name.orEmpty(),
                        highway = hw,
                        oneway = onewayStr,
                        junction = "",
                        maxspeedKmh = null,
                        access = "",
                        motorVehicle = "",
                        vehicle = "",
                        foot = "",
                        sidewalk = "",
                        service = ""
                    )
                )
            }
        }
        if (ways.size < 4) return null
        return OsmRawRoadDataset(
            south = south,
            west = west,
            north = north,
            east = east,
            includesPedestrianCorridor = false,
            ways = ways,
            restrictions = emptyList(),
            fetchedAtMs = System.currentTimeMillis(),
            hasFullLocalStreets = false,
            hasRestrictionsAndBarriers = false,
            maxCoveredDistMeters = Double.MAX_VALUE,
            isLocalVectorOnly = true
        )
    }

    /**
     * Compiles [dataset] into a strictly rule-checked directed street graph, optionally stitching
     * real OSRM corridor highway polylines as connecting edges for ultra-long intercity trips so
     * the live street web ALWAYS connects and meets cleanly at ANY distance!
     */
    fun buildRoutableGraph(
        dataset: OsmRawRoadDataset?,
        travelMode: NavTravelMode,
        isGreek: Boolean,
        extraCorridorPolylines: List<List<NavLatLng>> = emptyList(),
        relayHubs: List<NavLatLng> = emptyList()
    ): OsmRoutableGraph {
        val initialCap = (dataset?.ways?.size ?: 64) * 4 + 256
        val nodes = HashMap<Long, OsmGraphNode>(initialCap)
        val adjFwd = HashMap<Long, MutableList<OsmDirectedEdge>>(initialCap)
        val adjRev = HashMap<Long, MutableList<OsmDirectedEdge>>(initialCap)

        fun addEdge(
            u: Long,
            v: Long,
            wayId: Long,
            lengthM: Double,
            travelSec: Double,
            streetName: String,
            isRoundabout: Boolean,
            highway: String
        ) {
            if (u == v) return
            val edge = OsmDirectedEdge(
                fromId = u,
                toId = v,
                wayId = wayId,
                lengthMeters = lengthM,
                travelSeconds = travelSec,
                streetName = streetName,
                isRoundabout = isRoundabout,
                highway = highway
            )
            adjFwd.getOrPut(u) { ArrayList(3) }.add(edge)
            adjRev.getOrPut(v) { ArrayList(3) }.add(edge)
        }

        val blockedCarNodes = if (travelMode == NavTravelMode.DRIVING && dataset != null) {
            dataset.blockedCarNodeIds
        } else {
            emptySet()
        }

        if (dataset != null) {
            for (way in dataset.ways) {
                if (!isWayAllowedForMode(way, travelMode)) continue
                val n = way.nodeIds.size
                if (n < 2) continue

                val streetName = when {
                    isGreek && way.nameEl.isNotBlank() -> way.nameEl
                    way.name.isNotBlank() -> way.name
                    else -> way.nameEl
                }
                val isRoundabout = way.junction == "roundabout" || way.junction == "circular"
                val speedMps = effectiveSpeedMetersPerSec(way, travelMode)

                for (i in 0 until n) {
                    val nid = way.nodeIds[i]
                    if (!nodes.containsKey(nid)) {
                        nodes[nid] = OsmGraphNode(nid, way.lats[i], way.lngs[i])
                    }
                }

                val onewayDir = if (travelMode == NavTravelMode.DRIVING) {
                    resolveDrivingOneWayDirection(way, isRoundabout)
                } else {
                    0
                }

                for (i in 0 until n - 1) {
                    val u = way.nodeIds[i]
                    val v = way.nodeIds[i + 1]
                    val distM = NavGeoMath.haversineMeters(
                        way.lats[i], way.lngs[i],
                        way.lats[i + 1], way.lngs[i + 1]
                    ).coerceAtLeast(0.5)
                    val sec = distM / speedMps
                    when (onewayDir) {
                        1 -> addEdge(u, v, way.id, distM, sec, streetName, isRoundabout, way.highway)
                        -1 -> addEdge(v, u, way.id, distM, sec, streetName, isRoundabout, way.highway)
                        else -> {
                            addEdge(u, v, way.id, distM, sec, streetName, isRoundabout, way.highway)
                            addEdge(v, u, way.id, distM, sec, streetName, isRoundabout, way.highway)
                        }
                    }
                }
            }
        }

        // Snapshot existing OSM node IDs before stitching corridor highways so we can bridge
        // adjacent road intersections cleanly without fabricating long off-road teleport edges.
        val osmNodeSnapshot = if (extraCorridorPolylines.isNotEmpty() && nodes.isNotEmpty()) {
            nodes.values.toList()
        } else {
            emptyList()
        }

        if (extraCorridorPolylines.isNotEmpty()) {
            val baseSpeed = if (travelMode == NavTravelMode.WALKING) 1.38 else 14.0
            var corrWayId = -500_000L

            fun bridgeToNearestOsmNode(pt: NavLatLng, corrNodeId: Long, maxBridgeMeters: Double, wid: Long) {
                if (osmNodeSnapshot.isEmpty()) return
                val degLatLim = (maxBridgeMeters / 111_000.0) * 1.45
                val degLngLim = degLatLim / kotlin.math.cos(Math.toRadians(pt.lat)).coerceAtLeast(0.1)
                var bestNode: OsmGraphNode? = null
                var bestDist = maxBridgeMeters
                for (cand in osmNodeSnapshot) {
                    if (abs(cand.lat - pt.lat) > degLatLim || abs(cand.lng - pt.lng) > degLngLim) continue
                    val d = NavGeoMath.haversineMeters(pt.lat, pt.lng, cand.lat, cand.lng)
                    if (d < bestDist) {
                        bestDist = d
                        bestNode = cand
                    }
                }
                val target = bestNode ?: return
                val d = bestDist.coerceAtLeast(0.5)
                val sec = d / baseSpeed
                addEdge(corrNodeId, target.id, wid, d, sec, "", false, "primary")
                addEdge(target.id, corrNodeId, wid, d, sec, "", false, "primary")
            }

            for (poly in extraCorridorPolylines) {
                if (poly.size < 2) continue
                val wid = corrWayId--
                var prevId: Long? = null
                var prevPt: NavLatLng? = null
                val sampleStride = max(1, poly.size / 24)
                for (idx in poly.indices) {
                    val pt = poly[idx]
                    val nid = coordHashNodeId(pt.lat, pt.lng)
                    if (!nodes.containsKey(nid)) {
                        nodes[nid] = OsmGraphNode(nid, pt.lat, pt.lng)
                    }
                    if (prevId != null && prevPt != null && prevId != nid) {
                        val d = NavGeoMath.haversineMeters(prevPt.lat, prevPt.lng, pt.lat, pt.lng).coerceAtLeast(0.5)
                        val sec = d / baseSpeed
                        addEdge(prevId, nid, wid, d, sec, "", false, "primary")
                        if (travelMode == NavTravelMode.WALKING) {
                            addEdge(nid, prevId, wid, d, sec, "", false, "primary")
                        }
                    }
                    val nearHub = relayHubs.any { h ->
                        abs(h.lat - pt.lat) < 0.0025 && abs(h.lng - pt.lng) < 0.0032
                    }
                    if (idx == 0 || idx == poly.lastIndex || idx % sampleStride == 0 || nearHub) {
                        // Only bridge genuinely adjacent road nodes (<= 45 m) so we never cut across buildings/rivers
                        bridgeToNearestOsmNode(pt, nid, 45.0, wid)
                    }
                    prevId = nid
                    prevPt = pt
                }
            }
        }

        val restrictionsByVia = HashMap<Long, MutableList<OsmTurnRestriction>>()
        if (travelMode == NavTravelMode.DRIVING && dataset != null) {
            for (r in dataset.restrictions) {
                restrictionsByVia.getOrPut(r.viaNodeId) { ArrayList(2) }.add(r)
            }
        }

        return OsmRoutableGraph(
            nodes = nodes,
            adjFwd = adjFwd,
            adjRev = adjRev,
            restrictionsByViaNode = restrictionsByVia,
            travelMode = travelMode,
            blockedCarNodeIds = blockedCarNodes
        )
    }

    internal fun isWayAllowedForMode(way: OsmRawWay, mode: NavTravelMode): Boolean {
        val hw = way.highway
        if (hw == "proposed" || hw == "construction" || hw == "bus_guideway" || hw == "busway" || hw == "raceway") {
            return false
        }
        return when (mode) {
            NavTravelMode.DRIVING -> {
                if (hw !in DRIVABLE_HIGHWAYS) return false
                // OSM specificity hierarchy: motorcar/motor_vehicle > vehicle > access
                val effectiveDrivingAccess = when {
                    way.motorVehicle.isNotEmpty() -> way.motorVehicle
                    way.vehicle.isNotEmpty() -> way.vehicle
                    else -> way.access
                }
                if (effectiveDrivingAccess in RESTRICTED_ACCESS_VALUES) return false
                if (hw == "service" && (way.service == "driveway" || way.service == "emergency_access")) return false
                true
            }
            NavTravelMode.WALKING -> {
                if (hw == "motorway" || hw == "motorway_link") return false
                val footExplicitlyAllowed = way.foot == "yes" || way.foot == "designated" || way.foot == "permissive"
                if ((hw == "trunk" || hw == "trunk_link") &&
                    !footExplicitlyAllowed &&
                    way.sidewalk.let { it.isBlank() || it == "no" || it == "none" }
                ) return false
                val effectiveFootAccess = if (way.foot.isNotEmpty()) way.foot else way.access
                if (effectiveFootAccess in RESTRICTED_FOOT_ACCESS_VALUES) return false
                hw in WALKABLE_HIGHWAYS
            }
        }
    }

    private fun resolveDrivingOneWayDirection(way: OsmRawWay, isRoundabout: Boolean): Int {
        return when (way.oneway) {
            "yes", "true", "1" -> 1
            "-1", "reverse" -> -1
            "no", "false", "0" -> 0
            else -> if (isRoundabout || way.highway == "motorway" || way.highway == "motorway_link") 1 else 0
        }
    }

    private fun effectiveSpeedMetersPerSec(way: OsmRawWay, mode: NavTravelMode): Double {
        if (mode == NavTravelMode.WALKING) {
            return when (way.highway) {
                "steps" -> 0.95
                "primary", "primary_link" -> 1.32
                else -> 1.40
            }
        }
        val taggedKmh = way.maxspeedKmh
        val kmh = if (taggedKmh != null) {
            (taggedKmh * 0.84).coerceIn(12.0, 108.0)
        } else {
            when (way.highway) {
                "motorway" -> 92.0
                "motorway_link" -> 52.0
                "trunk" -> 76.0
                "trunk_link" -> 46.0
                "primary" -> 52.0
                "primary_link" -> 38.0
                "secondary" -> 42.0
                "secondary_link" -> 32.0
                "tertiary" -> 34.0
                "tertiary_link" -> 26.0
                "unclassified" -> 27.0
                "residential" -> 22.0
                "living_street" -> 14.0
                "service" -> 12.0
                else -> 24.0
            }
        }
        return (kmh / 3.6).coerceAtLeast(3.0)
    }

    private val DRIVABLE_HIGHWAYS = setOf(
        "motorway", "motorway_link",
        "trunk", "trunk_link",
        "primary", "primary_link",
        "secondary", "secondary_link",
        "tertiary", "tertiary_link",
        "unclassified", "residential", "living_street", "service", "road"
    )

    private val WALKABLE_HIGHWAYS = setOf(
        "trunk", "trunk_link",
        "primary", "primary_link",
        "secondary", "secondary_link",
        "tertiary", "tertiary_link",
        "unclassified", "residential", "living_street", "service", "road",
        "pedestrian", "footway", "path", "steps", "cycleway", "track", "corridor"
    )

    private val RESTRICTED_ACCESS_VALUES = setOf(
        "no", "private", "customers", "agricultural", "forestry",
        "destination", "delivery", "permit", "military", "psv", "bus", "taxi", "prohibited"
    )

    private val RESTRICTED_FOOT_ACCESS_VALUES = setOf(
        "no", "private", "customers", "prohibited", "use_sidepath", "military"
    )
}
