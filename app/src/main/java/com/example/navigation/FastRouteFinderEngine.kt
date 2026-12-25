package com.example.navigation

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.PriorityQueue
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Real OpenStreetMap Live Bidirectional Street-Network Pathfinding Engine.
 *
 * Lifecycle (starts drawing on real roads immediately at t = 0 ms at ANY distance on Earth):
 * 1. Immediately inspects prewarmed/cached OSM datasets and local `HighZoomVectorEngine.cellCache`
 *    streets so the live blue road web begins spreading on Frame 1 (visual preview only when not
 *    a full verified cache hit).
 * 2. In parallel at t = 0 ms, races:
 *    - The full corridor Overpass mirror race (reusing any in-flight spot-tap prewarm!),
 *    - Real-road OSRM routing (for Driving highway-rule certification & long-distance corridor support).
 * 3. Executes admissible, consistent Bidirectional A* along actual OSM streets until the two fronts
 *    provably converge on the quickest legal route.
 * 4. Adapts and isolates the winning route according to travel mode:
 *    - [NavTravelMode.WALKING]: Keeps the exact quickest walkable route (ignoring car one-way rules,
 *      excluding motorways, utilizing pedestrian streets, footpaths, and steps).
 *    - [NavTravelMode.DRIVING]: Expands along legal drivable roads and enforces one-way streets,
 *      barriers, and turn restrictions.
 */
object FastRouteFinderEngine {
    private const val TAG = "FastRouteFinderEngine"
    private const val CONNECT_TIMEOUT_MS = 3200
    private const val READ_TIMEOUT_MS = 4500

    private data class BiSearchEntry(
        val nodeId: Long,
        val costSec: Double,
        val priority: Double,
        val viaWayId: Long
    ) : Comparable<BiSearchEntry> {
        override fun compareTo(other: BiSearchEntry): Int = priority.compareTo(other.priority)
    }

    suspend fun findQuickestRoute(
        origin: NavLatLng,
        destination: NavLatLng,
        destinationTitle: String,
        travelMode: NavTravelMode,
        isGreek: Boolean,
        originHeadingDegrees: Float? = null,
        liveBuffer: LiveStreetSearchBuffer? = null,
        onLiveUpdate: (() -> Unit)? = null
    ): ComputedRoute = withContext(Dispatchers.IO) {
        coroutineScope {
            liveBuffer?.reset()
            onLiveUpdate?.invoke()

            val distMeters = NavGeoMath.haversineMeters(origin.lat, origin.lng, destination.lat, destination.lng)
            val desiredHubCount = computeDesiredHubCount(distMeters)
            val snapRadiusMeters = when {
                distMeters <= 12_000.0 -> 380.0
                distMeters <= 60_000.0 -> 1_200.0
                else -> (distMeters * 0.04).coerceIn(2_500.0, 15_000.0)
            }

            val (instantDataset, isFullCache) = OsmStreetGraphEngine.peekInstantDataset(
                origin = origin,
                destination = destination,
                travelMode = travelMode
            )

            // Launch real-road OSRM immediately at t = 0 ms (~180-450 ms) with an explicit
            // connection reference so cancelling osrmDeferred immediately unblocks socket I/O.
            val osrmConnRef = AtomicReference<HttpURLConnection?>(null)
            val osrmDeferred: Deferred<OsrmParsedResult?> = async(Dispatchers.IO) {
                fetchOsrmFallbackRoute(
                    origin = origin,
                    destination = destination,
                    travelMode = travelMode,
                    isGreek = isGreek,
                    originHeadingDegrees = originHeadingDegrees,
                    connRef = osrmConnRef
                )
            }
            osrmDeferred.invokeOnCompletion {
                try {
                    osrmConnRef.getAndSet(null)?.disconnect()
                } catch (_: Throwable) {}
            }

            // For short direct trips (< 3.5 km, 0 hubs), start Overpass corridor immediately at t = 0 ms
            // (reusing any in-flight spot-tap prewarm!). For far trips (>= 3.5 km), wait briefly for
            // OSRM to give exact on-road relay hub coordinates before issuing the single hub-aware
            // Overpass query so every relay hub gets local streets AND zero duplicate Overpass calls!
            var fullDatasetDeferred: Deferred<OsmRawRoadDataset?>? = if (!isFullCache && desiredHubCount == 0) {
                async(Dispatchers.IO) {
                    OsmStreetGraphEngine.fetchOrLoadStreetDataset(
                        origin = origin,
                        destination = destination,
                        travelMode = travelMode,
                        relayHubs = emptyList()
                    )
                }
            } else {
                null
            }

            var relayHubs: List<NavLatLng> = emptyList()
            var osmSolved: ComputedRoute? = null

            // PHASE 1 (t = 0 ms):
            // - If we already have a FULL cached corridor covering the entire trip, run the real
            //   search immediately (sampling hubs from OSRM if already ready, or graph hubs).
            // - Otherwise, if local vector cache / partial cache has streets near origin/dest, spark
            //   a brief capped visual preview ONLY until OSRM / Overpass finishes — NEVER promoting
            //   tagless/restriction-less local map tiles to the final route!
            if (instantDataset != null && instantDataset.ways.size >= 4) {
                val localGraph = OsmStreetGraphEngine.buildRoutableGraph(instantDataset, travelMode, isGreek)
                liveBuffer?.isFetchingRoadNetwork = false
                onLiveUpdate?.invoke()

                if (isFullCache) {
                    if (desiredHubCount > 0) {
                        val quickOsrm = withTimeoutOrNull(450L) {
                            try {
                                osrmDeferred.await()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        }
                        relayHubs = if (quickOsrm != null && quickOsrm.polylinePoints.size >= 2) {
                            samplePolylineRelayHubs(quickOsrm.polylinePoints, desiredHubCount)
                        } else {
                            deriveFallbackGraphRelayHubs(localGraph, origin, destination, desiredHubCount)
                        }
                        if (relayHubs.isNotEmpty()) {
                            liveBuffer?.relayHubs = relayHubs
                            onLiveUpdate?.invoke()
                        }
                    }
                    val fullWaypoints = buildList {
                        add(origin)
                        addAll(relayHubs)
                        add(destination)
                    }
                    osmSolved = runMultiHubLiveStreetSearch(
                        graph = localGraph,
                        waypoints = fullWaypoints,
                        destinationTitle = destinationTitle,
                        isGreek = isGreek,
                        snapRadiusMeters = snapRadiusMeters,
                        originHeadingDegrees = originHeadingDegrees,
                        liveBuffer = liveBuffer,
                        onLiveUpdate = onLiveUpdate,
                        allowPartialSingleSide = false,
                        preemptWhenAnyReady = emptyList(),
                        isPreviewPhase = false,
                        previewCapPerFront = Int.MAX_VALUE
                    )
                } else {
                    val preemptTargets = if (desiredHubCount > 0) {
                        listOf(osrmDeferred)
                    } else {
                        listOfNotNull(fullDatasetDeferred)
                    }
                    // Tiny capped instant visual spark (~55-120 nodes) so streets bloom immediately
                    // at t=0ms; intentionally never promoted to final route.
                    val previewCap = if (desiredHubCount > 0) 55 else 130
                    runMultiHubLiveStreetSearch(
                        graph = localGraph,
                        waypoints = listOf(origin, destination),
                        destinationTitle = destinationTitle,
                        isGreek = isGreek,
                        snapRadiusMeters = snapRadiusMeters,
                        originHeadingDegrees = originHeadingDegrees,
                        liveBuffer = liveBuffer,
                        onLiveUpdate = onLiveUpdate,
                        allowPartialSingleSide = true,
                        preemptWhenAnyReady = preemptTargets,
                        isPreviewPhase = true,
                        previewCapPerFront = previewCap
                    )
                    // Clear any preview-phase meeting flashes before real verified search starts
                    liveBuffer?.clearMeetingPoints()
                }
            }

            // PHASE 2: For far-away routes (>= 3.5 km), extract real on-road midpoint relay hubs from
            // OSRM (fast ~200-450 ms, capped wait 950 ms), display the relay hub beacons on the map,
            // and dispatch the single ultra-lean hub-aware Overpass corridor fetch!
            var osrmEarlyResult: OsrmParsedResult? = null
            if (osmSolved == null && desiredHubCount > 0 && fullDatasetDeferred == null) {
                osrmEarlyResult = withTimeoutOrNull(950L) {
                    try {
                        osrmDeferred.await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
                if (osrmEarlyResult != null && osrmEarlyResult.polylinePoints.size >= 2) {
                    relayHubs = samplePolylineRelayHubs(osrmEarlyResult.polylinePoints, desiredHubCount)
                    if (relayHubs.isNotEmpty()) {
                        liveBuffer?.relayHubs = relayHubs
                        onLiveUpdate?.invoke()
                    }
                }
                fullDatasetDeferred = async(Dispatchers.IO) {
                    OsmStreetGraphEngine.fetchOrLoadStreetDataset(
                        origin = origin,
                        destination = destination,
                        travelMode = travelMode,
                        relayHubs = relayHubs
                    )
                }
            }

            // PHASE 3: Complete directional multi-hub corridor search until EVERY adjacent web
            // physically connects and meets across the entire route!
            if (osmSolved == null) {
                val fullDataset = if (fullDatasetDeferred != null) {
                    try {
                        fullDatasetDeferred.await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }

                // If OSRM finished while Overpass was running and we didn't have hubs yet, grab them now
                if (relayHubs.isEmpty() && desiredHubCount > 0 && osrmDeferred.isCompleted) {
                    val completedOsrm = try {
                        osrmDeferred.await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (completedOsrm != null && completedOsrm.polylinePoints.size >= 2) {
                        osrmEarlyResult = completedOsrm
                        relayHubs = samplePolylineRelayHubs(completedOsrm.polylinePoints, desiredHubCount)
                        if (relayHubs.isNotEmpty()) {
                            liveBuffer?.relayHubs = relayHubs
                            onLiveUpdate?.invoke()
                        }
                    }
                }

                val baseDataset = fullDataset ?: instantDataset?.takeIf { !it.isLocalVectorOnly }
                val shouldSkipOsmAndUseOsrm = distMeters > 35_000.0 || baseDataset == null || baseDataset.ways.size < 8

                if (!shouldSkipOsmAndUseOsrm && baseDataset != null) {
                    val fullGraph = OsmStreetGraphEngine.buildRoutableGraph(
                        dataset = baseDataset,
                        travelMode = travelMode,
                        isGreek = isGreek,
                        relayHubs = relayHubs
                    )
                    if (relayHubs.isEmpty() && desiredHubCount > 0) {
                        relayHubs = deriveFallbackGraphRelayHubs(fullGraph, origin, destination, desiredHubCount)
                        if (relayHubs.isNotEmpty()) {
                            liveBuffer?.relayHubs = relayHubs
                            onLiveUpdate?.invoke()
                        }
                    }
                    liveBuffer?.isFetchingRoadNetwork = false
                    liveBuffer?.clearMeetingPoints()
                    onLiveUpdate?.invoke()

                    val fullWaypoints = buildList {
                        add(origin)
                        addAll(relayHubs)
                        add(destination)
                    }
                    osmSolved = runMultiHubLiveStreetSearch(
                        graph = fullGraph,
                        waypoints = fullWaypoints,
                        destinationTitle = destinationTitle,
                        isGreek = isGreek,
                        snapRadiusMeters = snapRadiusMeters,
                        originHeadingDegrees = originHeadingDegrees,
                        liveBuffer = liveBuffer,
                        onLiveUpdate = onLiveUpdate,
                        allowPartialSingleSide = false,
                        preemptWhenAnyReady = emptyList(),
                        isPreviewPhase = false,
                        previewCapPerFront = Int.MAX_VALUE
                    )
                }

                // If long distance (> 35 km) OR OSM corridor had a gap/timeout, use the real OSRM
                // polyline directly (with live web streaming) instead of synthetic teleport bridges.
                if (osmSolved == null && baseDataset != null && baseDataset.ways.size >= 8 && distMeters <= 35_000.0) {
                    val osrmCorridor = osrmEarlyResult ?: try {
                        osrmDeferred.await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (osrmCorridor != null && osrmCorridor.polylinePoints.size >= 2) {
                        if (relayHubs.isEmpty() && desiredHubCount > 0) {
                            relayHubs = samplePolylineRelayHubs(osrmCorridor.polylinePoints, desiredHubCount)
                            if (relayHubs.isNotEmpty()) {
                                liveBuffer?.relayHubs = relayHubs
                                onLiveUpdate?.invoke()
                            }
                        }
                        val corridorPolylines = buildList {
                            add(osrmCorridor.polylinePoints)
                            addAll(osrmCorridor.alternativePolylines)
                        }
                        val stitchedGraph = OsmStreetGraphEngine.buildRoutableGraph(
                            dataset = baseDataset,
                            travelMode = travelMode,
                            isGreek = isGreek,
                            extraCorridorPolylines = corridorPolylines,
                            relayHubs = relayHubs
                        )
                        liveBuffer?.isFetchingRoadNetwork = false
                        liveBuffer?.clearMeetingPoints()
                        onLiveUpdate?.invoke()

                        val fullWaypoints = buildList {
                            add(origin)
                            addAll(relayHubs)
                            add(destination)
                        }
                        osmSolved = runMultiHubLiveStreetSearch(
                            graph = stitchedGraph,
                            waypoints = fullWaypoints,
                            destinationTitle = destinationTitle,
                            isGreek = isGreek,
                            snapRadiusMeters = max(snapRadiusMeters, 380.0),
                            originHeadingDegrees = originHeadingDegrees,
                            liveBuffer = liveBuffer,
                            onLiveUpdate = onLiveUpdate,
                            allowPartialSingleSide = false,
                            preemptWhenAnyReady = emptyList(),
                            isPreviewPhase = false,
                            previewCapPerFront = Int.MAX_VALUE
                        )
                    }
                }
            }

            liveBuffer?.isFetchingRoadNetwork = false
            onLiveUpdate?.invoke()

            if (osmSolved != null) {
                if (travelMode == NavTravelMode.WALKING) {
                    // Walking: keep the EXACT quickest walkable OSM route and cancel OSRM socket immediately
                    osrmConnRef.getAndSet(null)?.disconnect()
                    osrmDeferred.cancel()
                    return@coroutineScope osmSolved
                }

                // Driving: verify against OSRM on city/metro trips; if distances diverge significantly
                // (> 22%) or distance > 35 km, adopt the highway-verified OSRM route for legal safety.
                val highwayVerified = osrmEarlyResult ?: try {
                    osrmDeferred.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (highwayVerified != null && highwayVerified.polylinePoints.size >= 2) {
                    val distRatio = if (highwayVerified.distanceMeters > 1.0) {
                        osmSolved.totalDistanceMeters / highwayVerified.distanceMeters
                    } else {
                        1.0
                    }
                    val keepExactMetPath = distMeters <= 35_000.0 && distRatio in 0.80..1.22
                    if (!keepExactMetPath) {
                        return@coroutineScope ComputedRoute(
                            origin = origin,
                            destination = destination,
                            destinationTitle = destinationTitle,
                            travelMode = NavTravelMode.DRIVING,
                            polylinePoints = highwayVerified.polylinePoints,
                            steps = highwayVerified.steps,
                            totalDistanceMeters = highwayVerified.distanceMeters,
                            totalDurationSeconds = highwayVerified.durationSeconds,
                            exploredSegments = osmSolved.exploredSegments,
                            isOfflineFallback = false,
                            meetingPoint = highwayVerified.polylinePoints[highwayVerified.polylinePoints.size / 2]
                        )
                    }
                }
                return@coroutineScope osmSolved
            }

            // Fallback to live OSRM road routing if Overpass was unreachable or > 35 km:
            val osrmResult = osrmEarlyResult ?: try {
                osrmDeferred.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            if (osrmResult != null && osrmResult.polylinePoints.size >= 2) {
                if (relayHubs.isEmpty() && desiredHubCount > 0) {
                    relayHubs = samplePolylineRelayHubs(osrmResult.polylinePoints, desiredHubCount)
                    if (relayHubs.isNotEmpty()) {
                        liveBuffer?.relayHubs = relayHubs
                        onLiveUpdate?.invoke()
                    }
                }
                liveBuffer?.clearMeetingPoints()
                val streamedSegments = streamRealFallbackPolylines(
                    primary = osrmResult.polylinePoints,
                    alternatives = osrmResult.alternativePolylines,
                    hubCount = relayHubs.size,
                    liveBuffer = liveBuffer,
                    onLiveUpdate = onLiveUpdate
                )
                return@coroutineScope ComputedRoute(
                    origin = origin,
                    destination = destination,
                    destinationTitle = destinationTitle,
                    travelMode = travelMode,
                    polylinePoints = osrmResult.polylinePoints,
                    steps = osrmResult.steps,
                    totalDistanceMeters = osrmResult.distanceMeters,
                    totalDurationSeconds = osrmResult.durationSeconds,
                    exploredSegments = streamedSegments,
                    isOfflineFallback = false,
                    meetingPoint = osrmResult.polylinePoints[osrmResult.polylinePoints.size / 2]
                )
            }

            // Offline bearing-only fallback: NEVER fabricate fake street turns
            val fallbackPts = buildFallbackPolyline(origin, destination)
            val totalDuration = distMeters / travelMode.avgSpeedMetersPerSec
            ComputedRoute(
                origin = origin,
                destination = destination,
                destinationTitle = destinationTitle,
                travelMode = travelMode,
                polylinePoints = fallbackPts,
                steps = listOf(
                    NavStep(
                        instruction = if (isGreek) {
                            "Εκτός σύνδεσης • Ακολουθήστε τις πινακίδες κυκλοφορίας"
                        } else {
                            "Offline bearing only • Follow local road signs"
                        },
                        streetName = destinationTitle,
                        distanceMeters = distMeters,
                        durationSeconds = totalDuration,
                        maneuverType = NavManeuverType.DEPART,
                        maneuverPoint = origin,
                        startPolylineIndex = 0
                    ),
                    NavStep(
                        instruction = if (isGreek) "Φτάσατε στον προορισμό σας" else "Arrive at destination",
                        streetName = destinationTitle,
                        distanceMeters = 0.0,
                        durationSeconds = 0.0,
                        maneuverType = NavManeuverType.ARRIVE,
                        maneuverPoint = destination,
                        startPolylineIndex = fallbackPts.lastIndex
                    )
                ),
                totalDistanceMeters = distMeters,
                totalDurationSeconds = totalDuration,
                exploredSegments = emptyList(),
                isOfflineFallback = true,
                meetingPoint = null
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // REAL-ROAD MIDPOINT RELAY HUB HELPERS
    // ---------------------------------------------------------------------------------------------

    private fun computeDesiredHubCount(distMeters: Double): Int = when {
        distMeters < 3_500.0 -> 0
        distMeters < 10_500.0 -> 1
        distMeters < 38_000.0 -> 2
        else -> 3
    }

    /**
     * Samples [hubCount] evenly spaced intermediate points strictly along the real-road [polyline]
     * by cumulative arc-length so relay hubs ALWAYS sit on real land roads (never in water!).
     */
    private fun samplePolylineRelayHubs(polyline: List<NavLatLng>, hubCount: Int): List<NavLatLng> {
        if (hubCount <= 0 || polyline.size < 4) return emptyList()
        val cum = NavGeoMath.cumulativeDistances(polyline)
        val total = cum.lastOrNull() ?: 0.0
        if (total < 1_500.0) return emptyList()
        val hubs = ArrayList<NavLatLng>(hubCount)
        for (i in 1..hubCount) {
            val targetDist = total * (i.toDouble() / (hubCount + 1).toDouble())
            var idx = 1
            while (idx < cum.lastIndex && cum[idx] < targetDist) idx++
            val prevD = cum[idx - 1]
            val segD = (cum[idx] - prevD).coerceAtLeast(1e-3)
            val frac = ((targetDist - prevD) / segD).coerceIn(0.0, 1.0)
            val a = polyline[idx - 1]
            val b = polyline[idx]
            hubs.add(NavLatLng(a.lat + (b.lat - a.lat) * frac, a.lng + (b.lng - a.lng) * frac))
        }
        return hubs
    }

    private fun deriveFallbackGraphRelayHubs(
        graph: OsmRoutableGraph,
        origin: NavLatLng,
        destination: NavLatLng,
        hubCount: Int
    ): List<NavLatLng> {
        if (hubCount <= 0 || graph.nodes.isEmpty()) return emptyList()
        val hubs = ArrayList<NavLatLng>(hubCount)
        for (i in 1..hubCount) {
            val frac = i.toDouble() / (hubCount + 1).toDouble()
            val guess = NavLatLng(
                lat = origin.lat + (destination.lat - origin.lat) * frac,
                lng = origin.lng + (destination.lng - origin.lng) * frac
            )
            val node = findBestRelayHubNode(
                graph = graph,
                hubTarget = guess,
                prevPt = if (hubs.isEmpty()) origin else hubs.last(),
                nextPt = destination,
                maxRadiusMeters = 1_800.0
            )
            if (node != null) {
                hubs.add(NavLatLng(node.lat, node.lng))
            }
        }
        return hubs
    }

    /**
     * Picks a single shared bidirectional-connected road node for an interior relay hub so the
     * incoming leg arrives legally via `adjRev` and the outgoing leg departs legally via `adjFwd`
     * (preferring arterial avenues aligned with `prevPt -> nextPt` so divided one-ways never flip).
     */
    private fun findBestRelayHubNode(
        graph: OsmRoutableGraph,
        hubTarget: NavLatLng,
        prevPt: NavLatLng,
        nextPt: NavLatLng,
        maxRadiusMeters: Double
    ): OsmGraphNode? {
        val isDriving = graph.travelMode == NavTravelMode.DRIVING
        val degLatLim = (maxRadiusMeters / 111_000.0) * 1.45
        val cosLat = cos(Math.toRadians(hubTarget.lat)).coerceAtLeast(0.1)
        val degLngLim = degLatLim / cosLat
        val corrDx = (nextPt.lng - prevPt.lng) * cosLat
        val corrDy = nextPt.lat - prevPt.lat
        val corrLen = hypot(corrDx, corrDy).coerceAtLeast(1e-9)
        val corrUx = corrDx / corrLen
        val corrUy = corrDy / corrLen

        var bestNode: OsmGraphNode? = null
        var bestScore = Double.MAX_VALUE

        for (node in graph.nodes.values) {
            if (isDriving && node.id in graph.blockedCarNodeIds) continue
            if (abs(node.lat - hubTarget.lat) > degLatLim || abs(node.lng - hubTarget.lng) > degLngLim) continue
            val outEdges = graph.adjFwd[node.id]
            val inEdges = graph.adjRev[node.id]
            if (outEdges.isNullOrEmpty() || inEdges.isNullOrEmpty()) continue

            val dist = NavGeoMath.haversineMeters(hubTarget.lat, hubTarget.lng, node.lat, node.lng)
            if (dist > maxRadiusMeters) continue

            val roadClassAdj = outEdges.minOf { e ->
                when (e.highway) {
                    "primary", "primary_link", "secondary", "secondary_link", "trunk", "trunk_link" -> -45.0
                    "tertiary", "tertiary_link", "motorway", "motorway_link" -> -25.0
                    "service", "steps", "track" -> 120.0
                    else -> 0.0
                }
            }

            var dirPenalty = 0.0
            if (isDriving) {
                var bestOutDot = -1.0
                for (e in outEdges) {
                    val toN = graph.nodes[e.toId] ?: continue
                    val ex = (toN.lng - node.lng) * cosLat
                    val ey = toN.lat - node.lat
                    val elen = hypot(ex, ey)
                    if (elen > 1e-9) {
                        val dot = (ex * corrUx + ey * corrUy) / elen
                        if (dot > bestOutDot) bestOutDot = dot
                    }
                }
                var bestInDot = -1.0
                for (e in inEdges) {
                    val fromN = graph.nodes[e.fromId] ?: continue
                    val ex = (node.lng - fromN.lng) * cosLat
                    val ey = node.lat - fromN.lat
                    val elen = hypot(ex, ey)
                    if (elen > 1e-9) {
                        val dot = (ex * corrUx + ey * corrUy) / elen
                        if (dot > bestInDot) bestInDot = dot
                    }
                }
                if (bestOutDot < -0.25 || bestInDot < -0.25) {
                    dirPenalty = 360.0
                }
            }

            val score = dist + roadClassAdj + dirPenalty
            if (score < bestScore) {
                bestScore = score
                bestNode = node
            }
        }
        return bestNode
    }

    // ---------------------------------------------------------------------------------------------
    // REAL LIVE DIRECTIONAL MULTI-HUB BIDIRECTIONAL STREET SEARCH OVER OPENSTREETMAP ROADS
    // ---------------------------------------------------------------------------------------------

    private class LegSearchState(
        val legIndex: Int,
        val startPt: NavLatLng,
        val endPt: NavLatLng,
        val legDistMeters: Double,
        val heurSpeedMps: Double,
        val gFwd: HashMap<Long, Double> = HashMap(1024),
        val gBwd: HashMap<Long, Double> = HashMap(1024),
        val parentFwdEdge: HashMap<Long, OsmDirectedEdge> = HashMap(1024),
        val parentBwdEdge: HashMap<Long, OsmDirectedEdge> = HashMap(1024),
        val closedFwd: HashSet<Long> = HashSet(1024),
        val closedBwd: HashSet<Long> = HashSet(1024),
        val openFwd: PriorityQueue<BiSearchEntry> = PriorityQueue(),
        val openBwd: PriorityQueue<BiSearchEntry> = PriorityQueue(),
        var bestMeetNodeId: Long? = null,
        var bestMeetFwdEdge: OsmDirectedEdge? = null,
        var bestMeetBwdEdge: OsmDirectedEdge? = null,
        var bestTotalSec: Double = Double.MAX_VALUE,
        var fwdVisualCount: Int = 0,
        var bwdVisualCount: Int = 0,
        var isDone: Boolean = false
    )

    internal suspend fun runMultiHubLiveStreetSearch(
        graph: OsmRoutableGraph,
        waypoints: List<NavLatLng>,
        destinationTitle: String,
        isGreek: Boolean,
        snapRadiusMeters: Double,
        originHeadingDegrees: Float? = null,
        liveBuffer: LiveStreetSearchBuffer?,
        onLiveUpdate: (() -> Unit)?,
        allowPartialSingleSide: Boolean,
        preemptWhenAnyReady: List<Deferred<*>>,
        isPreviewPhase: Boolean,
        previewCapPerFront: Int
    ): ComputedRoute? {
        if (graph.nodes.isEmpty() || waypoints.size < 2) return null

        val origin = waypoints.first()
        val destination = waypoints.last()
        val isDriving = graph.travelMode == NavTravelMode.DRIVING
        val snapSpeedMps = if (isDriving) 6.0 else 1.38

        val startCandidates = findNearestRoutableNodes(
            graph = graph,
            target = origin,
            requireOutgoing = true,
            maxRadiusMeters = snapRadiusMeters,
            maxCount = 6,
            preferredHeadingDegrees = if (isDriving) originHeadingDegrees else null
        )
        val goalCandidates = findNearestRoutableNodes(
            graph = graph,
            target = destination,
            requireOutgoing = false,
            maxRadiusMeters = snapRadiusMeters,
            maxCount = 6,
            preferredHeadingDegrees = null
        )
        if (allowPartialSingleSide) {
            if (startCandidates.isEmpty() && goalCandidates.isEmpty()) return null
        } else {
            if (startCandidates.isEmpty() || goalCandidates.isEmpty()) return null
        }

        // Resolve each interior relay hub to ONE shared bidirectional-connected road node so
        // incoming leg (i-1) and outgoing leg (i) connect seamlessly on the exact same road!
        val resolvedHubPoints = ArrayList<NavLatLng>()
        val resolvedHubNodes = ArrayList<OsmGraphNode>()
        if (waypoints.size > 2 && !isPreviewPhase) {
            val hubRadius = max(snapRadiusMeters, 750.0)
            for (i in 1 until waypoints.lastIndex) {
                val prevPt = resolvedHubPoints.lastOrNull() ?: origin
                val nextPt = waypoints[i + 1]
                val hubNode = findBestRelayHubNode(graph, waypoints[i], prevPt, nextPt, hubRadius)
                if (hubNode != null && resolvedHubNodes.none { it.id == hubNode.id }) {
                    resolvedHubNodes.add(hubNode)
                    resolvedHubPoints.add(NavLatLng(hubNode.lat, hubNode.lng))
                }
            }
            if (resolvedHubPoints.isNotEmpty()) {
                liveBuffer?.relayHubs = resolvedHubPoints
                onLiveUpdate?.invoke()
            }
        }

        val activePoints = buildList {
            add(origin)
            addAll(resolvedHubPoints)
            add(destination)
        }
        val legCount = activePoints.size - 1

        // Strictly admissible & consistent A* heuristic: divide straight-line distance by the
        // true maximum possible edge speed in OsmStreetGraphEngine (30.0 m/s driving = 108 km/h,
        // 1.40 m/s walking) with weight 1.0 so the quickest route is provably optimal!
        val maxAdmissibleSpeedMps = if (isDriving) 30.0 else 1.40
        fun heuristicSec(node: OsmGraphNode, target: NavLatLng): Double {
            return NavGeoMath.haversineMeters(node.lat, node.lng, target.lat, target.lng) / maxAdmissibleSpeedMps
        }

        val legs = ArrayList<LegSearchState>(legCount)
        for (k in 0 until legCount) {
            val aPt = activePoints[k]
            val bPt = activePoints[k + 1]
            val legDist = NavGeoMath.haversineMeters(aPt.lat, aPt.lng, bPt.lat, bPt.lng)
            val leg = LegSearchState(k, aPt, bPt, legDist, maxAdmissibleSpeedMps)

            val legStarts: List<Pair<OsmGraphNode, Double>> = if (k == 0) {
                startCandidates
            } else {
                listOf(resolvedHubNodes[k - 1] to 0.0)
            }
            val legEnds: List<Pair<OsmGraphNode, Double>> = if (k == legCount - 1) {
                goalCandidates
            } else {
                listOf(resolvedHubNodes[k] to 0.0)
            }

            for ((node, distM) in legStarts) {
                val initCost = distM / snapSpeedMps
                leg.gFwd[node.id] = initCost
                leg.openFwd.add(BiSearchEntry(node.id, initCost, initCost + heuristicSec(node, bPt), 0L))
            }
            for ((node, distM) in legEnds) {
                val initCost = distM / snapSpeedMps
                leg.gBwd[node.id] = initCost
                leg.openBwd.add(BiSearchEntry(node.id, initCost, initCost + heuristicSec(node, aPt), 0L))
            }
            // Only allow zero-edge direct overlap when origin & destination are genuinely adjacent (<= 35 m)
            if (legDist <= 35.0) {
                for ((node, _) in legStarts) {
                    val gf = leg.gFwd[node.id] ?: continue
                    val gb = leg.gBwd[node.id] ?: continue
                    if (gf + gb < leg.bestTotalSec) {
                        leg.bestTotalSec = gf + gb
                        leg.bestMeetNodeId = node.id
                        leg.bestMeetFwdEdge = null
                        leg.bestMeetBwdEdge = null
                    }
                }
            }
            legs.add(leg)
        }

        val allExplored = ArrayList<ExploredRoadSegment>(2048)
        val pendingBatch = ArrayList<ExploredRoadSegment>(96)
        val visitedVisualEdges = HashSet<Long>(8192)

        val straightDistM = NavGeoMath.haversineMeters(origin.lat, origin.lng, destination.lat, destination.lng)
        val estimatedNodes = graph.nodes.size.coerceAtLeast(80)
        val steadyBatchSize = when {
            isPreviewPhase -> (estimatedNodes / 90).coerceIn(8, 28)
            straightDistM < 900.0 -> 6
            else -> (estimatedNodes / 65).coerceIn(10, 56)
        }
        var flushedFirstBurst = false
        val frameDelayMs = if (liveBuffer != null) 20L else 0L
        var stepCounter = 0

        fun edgeVisualKey(u: Long, v: Long): Long {
            val lo = min(u, v)
            val hi = max(u, v)
            return lo * 31_000_037L + hi
        }

        fun drainStaleHead(pq: PriorityQueue<BiSearchEntry>, gMap: HashMap<Long, Double>, closed: HashSet<Long>) {
            while (pq.isNotEmpty()) {
                val top = pq.peek() ?: break
                val curBest = gMap[top.nodeId] ?: Double.MAX_VALUE
                if (top.nodeId in closed || top.costSec > curBest + 1e-9) {
                    pq.poll()
                } else {
                    break
                }
            }
        }

        suspend fun flushBatchIfReady(force: Boolean = false) {
            if (liveBuffer == null) return
            val threshold = if (!flushedFirstBurst) 4 else steadyBatchSize
            if (!force && pendingBatch.size < threshold) return
            if (pendingBatch.isEmpty()) return
            val newlyAdded = liveBuffer.appendBatch(pendingBatch)
            pendingBatch.clear()
            if (newlyAdded > 0) {
                flushedFirstBurst = true
                onLiveUpdate?.invoke()
                if (frameDelayMs > 0L) {
                    delay(frameDelayMs)
                }
            }
        }

        val maxSettledPerFront = if (isPreviewPhase) previewCapPerFront else 28_000

        while (true) {
            if (!currentCoroutineContext().isActive) return null

            if (isPreviewPhase && preemptWhenAnyReady.isNotEmpty() && preemptWhenAnyReady.any { it.isCompleted }) {
                flushBatchIfReady(force = true)
                return null
            }

            // Pick the active front across ALL unmet legs with the fewest visual segments so
            // Origin, every Relay Hub (both directions), and Destination expand in lockstep!
            var chosenLeg: LegSearchState? = null
            var chosenForward = true
            var minVisual = Int.MAX_VALUE
            var anyUnmet = false

            for (leg in legs) {
                if (leg.isDone) continue
                drainStaleHead(leg.openFwd, leg.gFwd, leg.closedFwd)
                drainStaleHead(leg.openBwd, leg.gBwd, leg.closedBwd)

                if (leg.bestMeetNodeId != null) {
                    // With admissible consistent heuristics h_fwd / h_bwd:
                    // Any path crossing an unexpanded node u in openFwd has total cost >= f_fwd(u) >= topFwdPrio.
                    // Symmetrically for openBwd. Once either non-empty frontier's min f >= bestTotalSec
                    // (or both queues are exhausted), no unexpanded path can beat bestTotalSec!
                    val topFwdPrio = leg.openFwd.peek()?.priority
                    val topBwdPrio = leg.openBwd.peek()?.priority
                    val fwdProvesOptimal = topFwdPrio != null && topFwdPrio >= leg.bestTotalSec - 1e-9
                    val bwdProvesOptimal = topBwdPrio != null && topBwdPrio >= leg.bestTotalSec - 1e-9
                    val bothEmpty = topFwdPrio == null && topBwdPrio == null
                    if (fwdProvesOptimal || bwdProvesOptimal || bothEmpty) {
                        leg.isDone = true
                        continue
                    }
                }
                anyUnmet = true
                val canFwd = leg.openFwd.isNotEmpty() && leg.closedFwd.size < maxSettledPerFront
                val canBwd = leg.openBwd.isNotEmpty() && leg.closedBwd.size < maxSettledPerFront
                if (canFwd && leg.fwdVisualCount < minVisual) {
                    minVisual = leg.fwdVisualCount
                    chosenLeg = leg
                    chosenForward = true
                }
                if (canBwd && leg.bwdVisualCount < minVisual) {
                    minVisual = leg.bwdVisualCount
                    chosenLeg = leg
                    chosenForward = false
                }
            }

            if (!anyUnmet || chosenLeg == null) break

            val leg = chosenLeg

            if (chosenForward) {
                val cur = leg.openFwd.poll() ?: continue
                val knownBestG = leg.gFwd[cur.nodeId] ?: Double.MAX_VALUE
                if (cur.costSec > knownBestG + 1e-9) continue
                if (!leg.closedFwd.add(cur.nodeId)) continue
                val uNode = graph.nodes[cur.nodeId] ?: continue
                val prevEdge = leg.parentFwdEdge[cur.nodeId]
                val incomingWayId = prevEdge?.wayId ?: 0L
                val prevNodeId = prevEdge?.fromId ?: 0L

                // Respect car barriers (bollards/gates): allow arriving up to a dead-end barrier,
                // never transiting through it.
                if (isDriving && prevEdge != null && cur.nodeId in graph.blockedCarNodeIds) continue

                val outgoing = graph.adjFwd[cur.nodeId] ?: continue
                for (edge in outgoing) {
                    if (isDriving) {
                        if (edge.toId == prevNodeId && edge.wayId == incomingWayId && outgoing.size > 1) continue
                        if (!graph.isTurnAllowed(incomingWayId, cur.nodeId, edge.wayId)) continue
                    }
                    val vNode = graph.nodes[edge.toId] ?: continue
                    val turnPenalty = if (isDriving && prevEdge != null && edge.wayId != incomingWayId) {
                        computeDrivingTurnPenaltySec(graph, prevEdge, edge)
                    } else {
                        0.0
                    }
                    val tentative = cur.costSec + edge.travelSeconds + turnPenalty

                    if (edge.toId !in leg.closedFwd && tentative < (leg.gFwd[edge.toId] ?: Double.MAX_VALUE)) {
                        leg.gFwd[edge.toId] = tentative
                        leg.parentFwdEdge[edge.toId] = edge
                        val prio = tentative + heuristicSec(vNode, leg.endPt)
                        leg.openFwd.add(BiSearchEntry(edge.toId, tentative, prio, edge.wayId))

                        if (visitedVisualEdges.add(edgeVisualKey(uNode.id, vNode.id))) {
                            val seg = ExploredRoadSegment(
                                startLat = uNode.lat,
                                startLng = uNode.lng,
                                endLat = vNode.lat,
                                endLng = vNode.lng,
                                waveOrder = (stepCounter++).toFloat(),
                                fromDestination = false
                            )
                            leg.fwdVisualCount++
                            if (allExplored.size < LiveStreetSearchBuffer.MAX_VISUAL_SEGMENTS) {
                                allExplored.add(seg)
                            }
                            pendingBatch.add(seg)
                        }
                    }

                    // Test meeting even if edge.toId was already seen in backward search
                    val revCost = leg.gBwd[edge.toId]
                    if (revCost != null) {
                        val bwdNextEdge = leg.parentBwdEdge[edge.toId]
                        val blockedThroughBarrier = isDriving && bwdNextEdge != null && edge.toId in graph.blockedCarNodeIds
                        val isImmediateUTurn = isDriving && bwdNextEdge != null &&
                            edge.fromId == bwdNextEdge.toId && edge.wayId == bwdNextEdge.wayId
                        val meetingAllowed = !blockedThroughBarrier && !isImmediateUTurn &&
                            (!isDriving || bwdNextEdge == null ||
                                graph.isTurnAllowed(edge.wayId, edge.toId, bwdNextEdge.wayId))
                        if (meetingAllowed) {
                            val meetTurnPenalty = if (isDriving && bwdNextEdge != null && edge.wayId != bwdNextEdge.wayId) {
                                computeDrivingTurnPenaltySec(graph, edge, bwdNextEdge)
                            } else {
                                0.0
                            }
                            val totalCandidate = tentative + revCost + meetTurnPenalty
                            if (totalCandidate < leg.bestTotalSec) {
                                leg.bestTotalSec = totalCandidate
                                leg.bestMeetNodeId = edge.toId
                                leg.bestMeetFwdEdge = edge
                                leg.bestMeetBwdEdge = bwdNextEdge
                                liveBuffer?.addMeetingPoint(NavLatLng(vNode.lat, vNode.lng))
                            }
                        }
                    }
                }
            } else {
                val cur = leg.openBwd.poll() ?: continue
                val knownBestG = leg.gBwd[cur.nodeId] ?: Double.MAX_VALUE
                if (cur.costSec > knownBestG + 1e-9) continue
                if (!leg.closedBwd.add(cur.nodeId)) continue
                val vNode = graph.nodes[cur.nodeId] ?: continue
                val nextEdge = leg.parentBwdEdge[cur.nodeId]
                val outgoingWayId = nextEdge?.wayId ?: 0L
                val nextNodeId = nextEdge?.toId ?: 0L

                if (isDriving && nextEdge != null && cur.nodeId in graph.blockedCarNodeIds) continue

                val incoming = graph.adjRev[cur.nodeId] ?: continue
                for (edge in incoming) {
                    if (isDriving) {
                        if (edge.fromId == nextNodeId && edge.wayId == outgoingWayId && incoming.size > 1) continue
                        if (!graph.isTurnAllowed(edge.wayId, cur.nodeId, outgoingWayId)) continue
                    }
                    val uNode = graph.nodes[edge.fromId] ?: continue
                    val turnPenalty = if (isDriving && nextEdge != null && edge.wayId != outgoingWayId) {
                        computeDrivingTurnPenaltySec(graph, edge, nextEdge)
                    } else {
                        0.0
                    }
                    val tentative = cur.costSec + edge.travelSeconds + turnPenalty

                    if (edge.fromId !in leg.closedBwd && tentative < (leg.gBwd[edge.fromId] ?: Double.MAX_VALUE)) {
                        leg.gBwd[edge.fromId] = tentative
                        leg.parentBwdEdge[edge.fromId] = edge
                        val prio = tentative + heuristicSec(uNode, leg.startPt)
                        leg.openBwd.add(BiSearchEntry(edge.fromId, tentative, prio, edge.wayId))

                        if (visitedVisualEdges.add(edgeVisualKey(vNode.id, uNode.id))) {
                            val seg = ExploredRoadSegment(
                                startLat = vNode.lat,
                                startLng = vNode.lng,
                                endLat = uNode.lat,
                                endLng = uNode.lng,
                                waveOrder = (stepCounter++).toFloat(),
                                fromDestination = true
                            )
                            leg.bwdVisualCount++
                            if (allExplored.size < LiveStreetSearchBuffer.MAX_VISUAL_SEGMENTS) {
                                allExplored.add(seg)
                            }
                            pendingBatch.add(seg)
                        }
                    }

                    val fwdCost = leg.gFwd[edge.fromId]
                    if (fwdCost != null) {
                        val fwdPrevEdge = leg.parentFwdEdge[edge.fromId]
                        val blockedThroughBarrier = isDriving && fwdPrevEdge != null && edge.fromId in graph.blockedCarNodeIds
                        val isImmediateUTurn = isDriving && fwdPrevEdge != null &&
                            fwdPrevEdge.fromId == edge.toId && fwdPrevEdge.wayId == edge.wayId
                        val meetingAllowed = !blockedThroughBarrier && !isImmediateUTurn &&
                            (!isDriving || fwdPrevEdge == null ||
                                graph.isTurnAllowed(fwdPrevEdge.wayId, edge.fromId, edge.wayId))
                        if (meetingAllowed) {
                            val meetTurnPenalty = if (isDriving && fwdPrevEdge != null && fwdPrevEdge.wayId != edge.wayId) {
                                computeDrivingTurnPenaltySec(graph, fwdPrevEdge, edge)
                            } else {
                                0.0
                            }
                            val totalCandidate = fwdCost + tentative + meetTurnPenalty
                            if (totalCandidate < leg.bestTotalSec) {
                                leg.bestTotalSec = totalCandidate
                                leg.bestMeetNodeId = edge.fromId
                                leg.bestMeetFwdEdge = fwdPrevEdge
                                leg.bestMeetBwdEdge = edge
                                liveBuffer?.addMeetingPoint(NavLatLng(uNode.lat, uNode.lng))
                            }
                        }
                    }
                }
            }

            flushBatchIfReady(force = false)
        }

        flushBatchIfReady(force = true)

        // If any multi-hub leg failed (e.g. a hub snapped to an unreachable carriageway), retry
        // directly from origin -> destination without intermediate forced hubs!
        if (legs.any { it.bestMeetNodeId == null }) {
            if (waypoints.size > 2 && !isPreviewPhase) {
                liveBuffer?.clearMeetingPoints()
                return runMultiHubLiveStreetSearch(
                    graph = graph,
                    waypoints = listOf(origin, destination),
                    destinationTitle = destinationTitle,
                    isGreek = isGreek,
                    snapRadiusMeters = snapRadiusMeters,
                    originHeadingDegrees = originHeadingDegrees,
                    liveBuffer = liveBuffer,
                    onLiveUpdate = onLiveUpdate,
                    allowPartialSingleSide = allowPartialSingleSide,
                    preemptWhenAnyReady = preemptWhenAnyReady,
                    isPreviewPhase = false,
                    previewCapPerFront = previewCapPerFront
                )
            }
            return null
        }

        val primaryMeetId = legs[legs.size / 2].bestMeetNodeId ?: return null
        val primaryMeetNode = graph.nodes[primaryMeetId] ?: return null

        // Reconstruct and concatenate exact OSM directed edges across every contiguous leg using
        // snapshotted meeting edges so parent maps can never emit an illegal turn at a meeting node.
        val fullEdges = ArrayList<OsmDirectedEdge>(256)
        var totalBestSec = 0.0
        var hubJunctionIllegal = false
        for (leg in legs) {
            if (leg.bestMeetNodeId == null) return null
            totalBestSec += leg.bestTotalSec

            val fwdEdges = ArrayList<OsmDirectedEdge>(128)
            var fwdEdgeCursor: OsmDirectedEdge? = leg.bestMeetFwdEdge
            var guard = 0
            while (fwdEdgeCursor != null && guard < 15_000) {
                fwdEdges.add(fwdEdgeCursor)
                fwdEdgeCursor = leg.parentFwdEdge[fwdEdgeCursor.fromId]
                guard++
            }
            fwdEdges.reverse()

            val bwdEdges = ArrayList<OsmDirectedEdge>(128)
            var bwdEdgeCursor: OsmDirectedEdge? = leg.bestMeetBwdEdge
            guard = 0
            while (bwdEdgeCursor != null && guard < 15_000) {
                bwdEdges.add(bwdEdgeCursor)
                bwdEdgeCursor = leg.parentBwdEdge[bwdEdgeCursor.toId]
                guard++
            }

            // Validate driving legality & no U-turn across relay hub boundary
            val prevLast = fullEdges.lastOrNull()
            val nextFirst = fwdEdges.firstOrNull() ?: bwdEdges.firstOrNull()
            if (isDriving && prevLast != null && nextFirst != null) {
                val junctionNode = prevLast.toId
                val isUTurnAtHub = prevLast.fromId == nextFirst.toId && prevLast.wayId == nextFirst.wayId
                val allowedAtHub = !isUTurnAtHub && graph.isTurnAllowed(prevLast.wayId, junctionNode, nextFirst.wayId)
                if (!allowedAtHub) {
                    hubJunctionIllegal = true
                    break
                }
                if (prevLast.wayId != nextFirst.wayId) {
                    totalBestSec += computeDrivingTurnPenaltySec(graph, prevLast, nextFirst)
                }
            }

            fullEdges.addAll(fwdEdges)
            fullEdges.addAll(bwdEdges)
        }

        if (hubJunctionIllegal && waypoints.size > 2 && !isPreviewPhase) {
            liveBuffer?.clearMeetingPoints()
            return runMultiHubLiveStreetSearch(
                graph = graph,
                waypoints = listOf(origin, destination),
                destinationTitle = destinationTitle,
                isGreek = isGreek,
                snapRadiusMeters = snapRadiusMeters,
                originHeadingDegrees = originHeadingDegrees,
                liveBuffer = liveBuffer,
                onLiveUpdate = onLiveUpdate,
                allowPartialSingleSide = allowPartialSingleSide,
                preemptWhenAnyReady = preemptWhenAnyReady,
                isPreviewPhase = false,
                previewCapPerFront = previewCapPerFront
            )
        }

        if (liveBuffer != null && !isPreviewPhase) {
            for (leg in legs) {
                val mid = leg.bestMeetNodeId ?: continue
                graph.nodes[mid]?.let { mn ->
                    liveBuffer.addMeetingPoint(NavLatLng(mn.lat, mn.lng))
                }
            }
            liveBuffer.meetingPoint = NavLatLng(primaryMeetNode.lat, primaryMeetNode.lng)
            onLiveUpdate?.invoke()
            delay(280L)
        }

        val polyline = ArrayList<NavLatLng>(fullEdges.size + 4)
        polyline.add(origin)
        var originConnectorInserted = false
        var originConnectorDistM = 0.0
        var destConnectorDistM = 0.0
        if (fullEdges.isNotEmpty()) {
            graph.nodes[fullEdges.first().fromId]?.let { n0 ->
                val d0 = NavGeoMath.haversineMeters(origin.lat, origin.lng, n0.lat, n0.lng)
                if (d0 > 3.0) {
                    polyline.add(NavLatLng(n0.lat, n0.lng))
                    originConnectorInserted = true
                    originConnectorDistM = d0
                }
            }
            for (e in fullEdges) {
                graph.nodes[e.toId]?.let { nv ->
                    polyline.add(NavLatLng(nv.lat, nv.lng))
                }
            }
        } else {
            polyline.add(NavLatLng(primaryMeetNode.lat, primaryMeetNode.lng))
        }
        val dLast = NavGeoMath.haversineMeters(polyline.last().lat, polyline.last().lng, destination.lat, destination.lng)
        if (dLast > 3.0) {
            polyline.add(destination)
            destConnectorDistM = dLast
        }

        if (polyline.size < 2) return null

        val totalDist = polylineLengthMeters(polyline)
        val totalDuration = max(
            totalBestSec,
            if (graph.travelMode == NavTravelMode.WALKING) totalDist / 1.40 else 15.0
        )

        val steps = buildTurnByTurnStepsFromOsmEdges(
            graph = graph,
            edges = fullEdges,
            polyline = polyline,
            originConnectorInserted = originConnectorInserted,
            originConnectorDistM = originConnectorDistM,
            destConnectorDistM = destConnectorDistM,
            snapSpeedMps = snapSpeedMps,
            destinationTitle = destinationTitle,
            totalDistMeters = totalDist,
            totalDurationSec = totalDuration,
            isGreek = isGreek
        )

        val maxOrder = allExplored.lastOrNull()?.waveOrder?.coerceAtLeast(1f) ?: 1f
        val normalizedExplored = allExplored.map { seg ->
            seg.copy(waveOrder = (seg.waveOrder / maxOrder).coerceIn(0f, 1f))
        }

        return ComputedRoute(
            origin = origin,
            destination = destination,
            destinationTitle = destinationTitle,
            travelMode = graph.travelMode,
            polylinePoints = polyline,
            steps = steps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = totalDuration,
            exploredSegments = normalizedExplored,
            isOfflineFallback = false,
            meetingPoint = NavLatLng(primaryMeetNode.lat, primaryMeetNode.lng)
        )
    }

    private fun findNearestRoutableNodes(
        graph: OsmRoutableGraph,
        target: NavLatLng,
        requireOutgoing: Boolean,
        maxRadiusMeters: Double,
        maxCount: Int,
        preferredHeadingDegrees: Float? = null
    ): List<Pair<OsmGraphNode, Double>> {
        data class SnapCandidate(
            val node: OsmGraphNode,
            val distM: Double,
            val wayId: Long,
            val isMinorStub: Boolean,
            val headingPenaltyM: Double
        )

        val candidates = ArrayList<SnapCandidate>(48)
        val cosLat = cos(Math.toRadians(target.lat)).coerceAtLeast(0.1)
        val approxDegLatLimit = (maxRadiusMeters / 111_000.0) * 1.45
        val approxDegLngLimit = approxDegLatLimit / cosLat
        val fallbackMaxDist = max(2_000.0, maxRadiusMeters * 2.5)
        val fallbackDegLatLimit = (fallbackMaxDist / 111_000.0) * 1.45
        val fallbackDegLngLimit = fallbackDegLatLimit / cosLat
        var fallbackBest: Pair<OsmGraphNode, Double>? = null
        val validHeading = preferredHeadingDegrees?.takeIf { it.isFinite() }

        for (node in graph.nodes.values) {
            val edges = if (requireOutgoing) graph.adjFwd[node.id] else graph.adjRev[node.id]
            if (edges.isNullOrEmpty()) continue

            val dLat = abs(node.lat - target.lat)
            val dLng = abs(node.lng - target.lng)
            if (dLat > approxDegLatLimit || dLng > approxDegLngLimit) {
                if (dLat <= fallbackDegLatLimit && dLng <= fallbackDegLngLimit) {
                    val d = NavGeoMath.haversineMeters(target.lat, target.lng, node.lat, node.lng)
                    if (d <= fallbackMaxDist && (fallbackBest == null || d < fallbackBest.second)) {
                        fallbackBest = node to d
                    }
                }
                continue
            }
            val dist = NavGeoMath.haversineMeters(target.lat, target.lng, node.lat, node.lng)
            if (dist <= maxRadiusMeters) {
                // Inspect ALL incident edges instead of only edges[0] so intersections with a minor
                // service spur aren't misclassified as minor stubs.
                val nonMinorEdge = edges.firstOrNull {
                    it.highway != "service" && it.highway != "steps" && it.highway != "track"
                }
                val bestEdge = nonMinorEdge ?: edges[0]
                val isMinor = nonMinorEdge == null
                var headingPenalty = 0.0
                if (validHeading != null && requireOutgoing) {
                    var minAngleDiff = 180f
                    for (e in edges) {
                        val toN = graph.nodes[e.toId] ?: continue
                        val b = NavGeoMath.bearingDegrees(node.lat, node.lng, toN.lat, toN.lng)
                        val diff = abs(signedAngleDeltaDegrees(validHeading, b))
                        if (diff < minAngleDiff) minAngleDiff = diff
                    }
                    if (minAngleDiff > 105f) {
                        headingPenalty = 55.0
                    } else if (minAngleDiff > 65f) {
                        headingPenalty = 18.0
                    }
                }
                candidates.add(SnapCandidate(node, dist, bestEdge.wayId, isMinor, headingPenalty))
            } else if (dist <= fallbackMaxDist && (fallbackBest == null || dist < fallbackBest.second)) {
                fallbackBest = node to dist
            }
        }

        if (candidates.isEmpty()) {
            return if (fallbackBest != null && fallbackBest.second <= fallbackMaxDist) {
                listOf(fallbackBest)
            } else {
                emptyList()
            }
        }

        candidates.sortBy { it.distM + (if (it.isMinorStub) 45.0 else 0.0) + it.headingPenaltyM }
        val minDist = candidates.minOf { it.distM }
        val threshold = minDist + max(135.0, maxRadiusMeters * 0.35)
        val selected = ArrayList<Pair<OsmGraphNode, Double>>(maxCount)
        val usedWays = HashSet<Long>(maxCount * 2)

        for (c in candidates) {
            if (selected.size >= maxCount) break
            if (c.distM > threshold && selected.isNotEmpty()) continue
            if (usedWays.add(c.wayId)) {
                selected.add(c.node to c.distM)
            }
        }
        if (selected.isEmpty()) {
            selected.add(candidates.first().node to candidates.first().distM)
        }
        return selected
    }

    private fun computeDrivingTurnPenaltySec(
        graph: OsmRoutableGraph,
        prevEdge: OsmDirectedEdge,
        nextEdge: OsmDirectedEdge
    ): Double {
        val a = graph.nodes[prevEdge.fromId] ?: return 1.5
        val b = graph.nodes[prevEdge.toId] ?: return 1.5
        val c = graph.nodes[nextEdge.toId] ?: return 1.5
        val b1 = NavGeoMath.bearingDegrees(a.lat, a.lng, b.lat, b.lng)
        val b2 = NavGeoMath.bearingDegrees(b.lat, b.lng, c.lat, c.lng)
        val delta = signedAngleDeltaDegrees(b1, b2)
        val absDelta = abs(delta)
        return when {
            absDelta > 150f -> 18.0
            delta < -42f -> 4.2
            delta > 42f -> 2.2
            absDelta > 18f -> 0.8
            else -> 0.0
        }
    }

    private fun signedAngleDeltaDegrees(fromDeg: Float, toDeg: Float): Float {
        var diff = (toDeg - fromDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    private fun buildTurnByTurnStepsFromOsmEdges(
        graph: OsmRoutableGraph,
        edges: List<OsmDirectedEdge>,
        polyline: List<NavLatLng>,
        originConnectorInserted: Boolean,
        originConnectorDistM: Double,
        destConnectorDistM: Double,
        snapSpeedMps: Double,
        destinationTitle: String,
        totalDistMeters: Double,
        totalDurationSec: Double,
        isGreek: Boolean
    ): List<NavStep> {
        if (edges.isEmpty()) {
            return listOf(
                NavStep(
                    instruction = buildLocalizedInstruction(NavManeuverType.DEPART, destinationTitle, 0, isGreek),
                    streetName = destinationTitle,
                    distanceMeters = totalDistMeters,
                    durationSeconds = totalDurationSec,
                    maneuverType = NavManeuverType.DEPART,
                    maneuverPoint = polyline.first(),
                    startPolylineIndex = 0
                ),
                NavStep(
                    instruction = buildLocalizedInstruction(NavManeuverType.ARRIVE, destinationTitle, 0, isGreek),
                    streetName = destinationTitle,
                    distanceMeters = 0.0,
                    durationSeconds = 0.0,
                    maneuverType = NavManeuverType.ARRIVE,
                    maneuverPoint = polyline.last(),
                    startPolylineIndex = polyline.lastIndex
                )
            )
        }

        val steps = ArrayList<NavStep>(24)
        val offsetToEdgeIdx = if (originConnectorInserted) 1 else 0

        var currentStepType = NavManeuverType.DEPART
        var currentStepStreet = edges.first().streetName
        var currentStepStartPolyIdx = 0
        var currentStepPoint = polyline.first()
        var accDist = 0.0
        var accDur = 0.0
        var inRoundabout = false
        var roundaboutExitsPassed = 0

        fun flushCurrentStep() {
            val instruction = buildLocalizedInstruction(
                type = currentStepType,
                streetName = currentStepStreet,
                exitNum = if (currentStepType == NavManeuverType.ROUNDABOUT) max(1, roundaboutExitsPassed) else 0,
                isGreek = isGreek
            )
            steps.add(
                NavStep(
                    instruction = instruction,
                    streetName = currentStepStreet,
                    distanceMeters = accDist,
                    durationSeconds = accDur,
                    maneuverType = currentStepType,
                    maneuverPoint = currentStepPoint,
                    startPolylineIndex = currentStepStartPolyIdx.coerceIn(0, polyline.lastIndex)
                )
            )
        }

        for (i in edges.indices) {
            val e = edges[i]
            if (i == 0) {
                accDist = originConnectorDistM + e.lengthMeters
                accDur = (originConnectorDistM / snapSpeedMps) + e.travelSeconds
                inRoundabout = e.isRoundabout
                continue
            }

            val prev = edges[i - 1]
            val nA = graph.nodes[prev.fromId]
            val nB = graph.nodes[e.fromId]
            val nC = graph.nodes[e.toId]
            val polyIdx = (i + offsetToEdgeIdx).coerceIn(0, polyline.lastIndex)

            if (inRoundabout) {
                val outDeg = graph.adjFwd[e.fromId]?.count { !it.isRoundabout } ?: 0
                if (outDeg > 0) roundaboutExitsPassed++
                if (!e.isRoundabout) {
                    currentStepStreet = e.streetName.ifBlank { currentStepStreet }
                    flushCurrentStep()
                    inRoundabout = false
                    roundaboutExitsPassed = 0
                    currentStepType = NavManeuverType.STRAIGHT
                    currentStepStreet = e.streetName
                    currentStepStartPolyIdx = polyIdx
                    currentStepPoint = nB?.let { NavLatLng(it.lat, it.lng) } ?: polyline[polyIdx]
                    accDist = e.lengthMeters
                    accDur = e.travelSeconds
                    continue
                } else {
                    accDist += e.lengthMeters
                    accDur += e.travelSeconds
                    continue
                }
            }

            if (e.isRoundabout && !prev.isRoundabout) {
                flushCurrentStep()
                inRoundabout = true
                // Start at 0 so counting each exit node (including the taken exit) produces 1-based exit numbers
                roundaboutExitsPassed = 0
                currentStepType = NavManeuverType.ROUNDABOUT
                currentStepStreet = e.streetName
                currentStepStartPolyIdx = polyIdx
                currentStepPoint = nB?.let { NavLatLng(it.lat, it.lng) } ?: polyline[polyIdx]
                accDist = e.lengthMeters
                accDur = e.travelSeconds
                continue
            }

            val delta = if (nA != null && nB != null && nC != null) {
                val b1 = NavGeoMath.bearingDegrees(nA.lat, nA.lng, nB.lat, nB.lng)
                val b2 = NavGeoMath.bearingDegrees(nB.lat, nB.lng, nC.lat, nC.lng)
                signedAngleDeltaDegrees(b1, b2)
            } else {
                0f
            }
            val absDelta = abs(delta)
            // Exclude back-edge to prev.fromId so two-way street curves aren't mistaken for intersections
            val forwardChoices = graph.adjFwd[e.fromId]?.count { it.toId != prev.fromId } ?: 0
            val isRealIntersection = forwardChoices >= 2
            val streetChanged = e.streetName.isNotBlank() &&
                currentStepStreet.isNotBlank() &&
                !e.streetName.equals(currentStepStreet, ignoreCase = true)

            val shouldCreateTurn = when {
                absDelta >= 44f && isRealIntersection -> true
                absDelta >= 28f && streetChanged && accDist >= 18.0 -> true
                absDelta >= 68f && (e.wayId != prev.wayId || absDelta >= 125f) && accDist >= 12.0 -> true
                else -> false
            }

            if (shouldCreateTurn) {
                flushCurrentStep()
                currentStepType = when {
                    absDelta >= 152f -> NavManeuverType.UTURN
                    delta >= 115f -> NavManeuverType.SHARP_RIGHT
                    delta >= 42f -> NavManeuverType.RIGHT
                    delta >= 18f -> NavManeuverType.SLIGHT_RIGHT
                    delta <= -115f -> NavManeuverType.SHARP_LEFT
                    delta <= -42f -> NavManeuverType.LEFT
                    delta <= -18f -> NavManeuverType.SLIGHT_LEFT
                    else -> NavManeuverType.STRAIGHT
                }
                currentStepStreet = e.streetName
                currentStepStartPolyIdx = polyIdx
                currentStepPoint = nB?.let { NavLatLng(it.lat, it.lng) } ?: polyline[polyIdx]
                accDist = e.lengthMeters
                accDur = e.travelSeconds
            } else {
                if (currentStepStreet.isBlank() && e.streetName.isNotBlank()) {
                    currentStepStreet = e.streetName
                }
                accDist += e.lengthMeters
                accDur += e.travelSeconds
            }
        }

        if (destConnectorDistM > 0.0) {
            accDist += destConnectorDistM
            accDur += destConnectorDistM / snapSpeedMps
        }
        flushCurrentStep()

        steps.add(
            NavStep(
                instruction = buildLocalizedInstruction(NavManeuverType.ARRIVE, destinationTitle, 0, isGreek),
                streetName = destinationTitle,
                distanceMeters = 0.0,
                durationSeconds = 0.0,
                maneuverType = NavManeuverType.ARRIVE,
                maneuverPoint = polyline.last(),
                startPolylineIndex = polyline.lastIndex
            )
        )
        return steps
    }

    // ---------------------------------------------------------------------------------------------
    // HIGHWAY-RULE VERIFICATION & REAL-ROAD OSRM FALLBACK
    // ---------------------------------------------------------------------------------------------

    internal data class OsrmParsedResult(
        val polylinePoints: List<NavLatLng>,
        val alternativePolylines: List<List<NavLatLng>>,
        val steps: List<NavStep>,
        val distanceMeters: Double,
        val durationSeconds: Double
    )

    private suspend fun streamRealFallbackPolylines(
        primary: List<NavLatLng>,
        alternatives: List<List<NavLatLng>>,
        hubCount: Int,
        liveBuffer: LiveStreetSearchBuffer?,
        onLiveUpdate: (() -> Unit)?
    ): List<ExploredRoadSegment> {
        val allSegs = ArrayList<ExploredRoadSegment>(primary.size * 2)
        val n = primary.size
        val legsCount = (hubCount + 1).coerceAtLeast(1)
        val legFwd = IntArray(legsCount) { k -> (k * (n - 1)) / legsCount }
        val legBwd = IntArray(legsCount) { k -> ((k + 1) * (n - 1)) / legsCount }
        val legMet = BooleanArray(legsCount)
        var step = 0
        val batch = ArrayList<ExploredRoadSegment>(24)
        val batchThreshold = max(4, n / 42)

        while (legMet.any { !it }) {
            if (!currentCoroutineContext().isActive) break
            for (k in 0 until legsCount) {
                if (legMet[k]) continue
                if (legFwd[k] < legBwd[k]) {
                    val idx = legFwd[k]
                    if (idx + 1 < n) {
                        val seg = ExploredRoadSegment(
                            startLat = primary[idx].lat,
                            startLng = primary[idx].lng,
                            endLat = primary[idx + 1].lat,
                            endLng = primary[idx + 1].lng,
                            waveOrder = (step++).toFloat(),
                            fromDestination = false
                        )
                        allSegs.add(seg)
                        batch.add(seg)
                        legFwd[k]++
                    }
                    val bIdx = legBwd[k]
                    if (bIdx - 1 >= legFwd[k]) {
                        val seg = ExploredRoadSegment(
                            startLat = primary[bIdx].lat,
                            startLng = primary[bIdx].lng,
                            endLat = primary[bIdx - 1].lat,
                            endLng = primary[bIdx - 1].lng,
                            waveOrder = (step++).toFloat(),
                            fromDestination = true
                        )
                        allSegs.add(seg)
                        batch.add(seg)
                        legBwd[k]--
                    }
                }
                if (legFwd[k] >= legBwd[k]) {
                    legMet[k] = true
                    liveBuffer?.addMeetingPoint(primary[legFwd[k].coerceIn(0, n - 1)])
                }
            }
            if (liveBuffer != null && batch.size >= batchThreshold) {
                liveBuffer.appendBatch(batch)
                batch.clear()
                onLiveUpdate?.invoke()
                delay(18L)
            }
        }
        for (alt in alternatives) {
            for (i in 0 until alt.lastIndex) {
                val seg = ExploredRoadSegment(
                    startLat = alt[i].lat,
                    startLng = alt[i].lng,
                    endLat = alt[i + 1].lat,
                    endLng = alt[i + 1].lng,
                    waveOrder = (step++).toFloat(),
                    fromDestination = i > alt.size / 2
                )
                allSegs.add(seg)
                batch.add(seg)
            }
        }
        if (liveBuffer != null) {
            if (batch.isNotEmpty()) {
                liveBuffer.appendBatch(batch)
            }
            liveBuffer.addMeetingPoint(primary[n / 2])
            onLiveUpdate?.invoke()
            delay(260L)
        }
        val maxOrder = allExploredMaxOrder(allSegs)
        return allSegs.map { it.copy(waveOrder = (it.waveOrder / maxOrder).coerceIn(0f, 1f)) }
    }

    private fun allExploredMaxOrder(list: List<ExploredRoadSegment>): Float =
        list.lastOrNull()?.waveOrder?.coerceAtLeast(1f) ?: 1f

    private fun fetchOsrmFallbackRoute(
        origin: NavLatLng,
        destination: NavLatLng,
        travelMode: NavTravelMode,
        isGreek: Boolean,
        originHeadingDegrees: Float?,
        connRef: AtomicReference<HttpURLConnection?>? = null
    ): OsrmParsedResult? {
        // Note: router.project-osrm.org only hosts the car profile even on /foot URLs,
        // so walking mode exclusively uses the genuine pedestrian OSRM instance.
        val baseUrls = if (travelMode == NavTravelMode.WALKING) {
            listOf("https://routing.openstreetmap.de/routed-foot/route/v1/foot")
        } else {
            listOf(
                "https://routing.openstreetmap.de/routed-car/route/v1/driving",
                "https://router.project-osrm.org/route/v1/driving"
            )
        }
        for (baseUrl in baseUrls) {
            val result = executeOsrmRequest(baseUrl, origin, destination, travelMode, isGreek, originHeadingDegrees, connRef)
            if (result != null) return result
        }
        return null
    }

    private fun executeOsrmRequest(
        baseUrl: String,
        origin: NavLatLng,
        destination: NavLatLng,
        travelMode: NavTravelMode,
        isGreek: Boolean,
        originHeadingDegrees: Float?,
        connRef: AtomicReference<HttpURLConnection?>? = null
    ): OsrmParsedResult? {
        var conn: HttpURLConnection? = null
        return try {
            val coords = String.format(
                Locale.US,
                "%.6f,%.6f;%.6f,%.6f",
                origin.lng,
                origin.lat,
                destination.lng,
                destination.lat
            )
            val bearingsParam = if (
                travelMode == NavTravelMode.DRIVING &&
                originHeadingDegrees != null &&
                originHeadingDegrees.isFinite()
            ) {
                val h = (((originHeadingDegrees % 360f) + 360f) % 360f).toInt().coerceIn(0, 359)
                "&bearings=$h,50;"
            } else {
                ""
            }
            val continueStraight = if (travelMode == NavTravelMode.DRIVING) "&continue_straight=true" else ""
            val urlStr = "$baseUrl/$coords?overview=full&geometries=geojson&steps=true&alternatives=true$continueStraight$bearingsParam"
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "PixelParkingNav/1.2")
                setRequestProperty("Accept", "application/json")
            }
            connRef?.set(conn)
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                if (bearingsParam.isNotEmpty()) {
                    connRef?.compareAndSet(conn, null)
                    conn.disconnect()
                    return executeOsrmRequest(baseUrl, origin, destination, travelMode, isGreek, null, connRef)
                }
                return null
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
            parseOsrmJson(body, travelMode, isGreek)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "OSRM request failed on $baseUrl: ${e.message}")
            null
        } finally {
            connRef?.compareAndSet(conn, null)
            conn?.disconnect()
        }
    }

    internal fun parseOsrmJson(
        jsonBody: String,
        travelMode: NavTravelMode,
        isGreek: Boolean
    ): OsrmParsedResult? {
        val root = JSONObject(jsonBody)
        if (root.optString("code") != "Ok") return null
        val routes = root.optJSONArray("routes") ?: return null
        if (routes.length() == 0) return null

        var bestIdx = -1
        var bestDur = Double.MAX_VALUE
        var bestRawDur = 0.0
        val polylines = ArrayList<List<NavLatLng>>(routes.length())
        for (i in 0 until routes.length()) {
            val rObj = routes.getJSONObject(i)
            val poly = parseGeoJsonLine(rObj.optJSONObject("geometry"))
            polylines.add(poly)
            if (poly.size < 2) continue
            val rawDist = rObj.optDouble("distance", Double.NaN)
            val dist = if (rawDist.isFinite() && rawDist >= 0.0) rawDist else polylineLengthMeters(poly)
            val rawDurField = rObj.optDouble("duration", Double.NaN)
            val rawDur = if (rawDurField.isFinite() && rawDurField > 0.0) {
                rawDurField
            } else {
                dist / travelMode.avgSpeedMetersPerSec.coerceAtLeast(1.0)
            }
            val dur = if (travelMode == NavTravelMode.WALKING) {
                max(rawDur, dist / NavTravelMode.WALKING.avgSpeedMetersPerSec)
            } else {
                max(rawDur, 10.0)
            }
            if (bestIdx == -1 || dur < bestDur) {
                bestDur = dur
                bestRawDur = rawDur
                bestIdx = i
            }
        }
        if (bestIdx < 0) return null
        val primaryPolyline = polylines.getOrNull(bestIdx) ?: return null
        if (primaryPolyline.size < 2) return null

        val bestRoute = routes.getJSONObject(bestIdx)
        val rawBestDist = bestRoute.optDouble("distance", Double.NaN)
        val totalDist = if (rawBestDist.isFinite() && rawBestDist >= 0.0) rawBestDist else polylineLengthMeters(primaryPolyline)
        val safeBestDur = if (bestDur.isFinite() && bestDur < Double.MAX_VALUE) {
            bestDur
        } else {
            totalDist / travelMode.avgSpeedMetersPerSec.coerceAtLeast(1.0)
        }
        val durScale = if (bestRawDur > 1.0 && safeBestDur > bestRawDur) safeBestDur / bestRawDur else 1.0
        val altPolylines = polylines.filterIndexed { idx, p -> idx != bestIdx && p.size >= 2 }

        val cumDist = NavGeoMath.cumulativeDistances(primaryPolyline)
        val parsedSteps = mutableListOf<NavStep>()
        val legs = bestRoute.optJSONArray("legs")
        if (legs != null && legs.length() > 0) {
            val stepsArr = legs.getJSONObject(0).optJSONArray("steps")
            if (stepsArr != null) {
                var searchStartIdx = 0
                var prevStepDist = 0.0
                for (s in 0 until stepsArr.length()) {
                    val stepObj = stepsArr.getJSONObject(s)
                    val maneuver = stepObj.optJSONObject("maneuver") ?: continue
                    val type = maneuver.optString("type", "continue")
                    val modifier = maneuver.optString("modifier", "")
                    val exitNum = maneuver.optInt("exit", 0)
                    val locArr = maneuver.optJSONArray("location")
                    val mPoint = if (locArr != null && locArr.length() >= 2) {
                        NavLatLng(locArr.getDouble(1), locArr.getDouble(0))
                    } else {
                        primaryPolyline[searchStartIdx.coerceAtMost(primaryPolyline.lastIndex)]
                    }
                    val streetName = stepObj.optString("name", "").trim()
                    val stepDist = stepObj.optDouble("distance", 0.0).let { if (it.isFinite() && it >= 0.0) it else 0.0 }
                    val stepDur = stepObj.optDouble("duration", 0.0).let { if (it.isFinite() && it >= 0.0) it * durScale else 0.0 }
                    val maneuverType = mapOsrmManeuver(type, modifier)
                    val instruction = buildLocalizedInstruction(maneuverType, streetName, exitNum, isGreek)
                    val matchedIdx = if (s == stepsArr.length() - 1 && maneuverType == NavManeuverType.ARRIVE) {
                        primaryPolyline.lastIndex
                    } else {
                        findNearestPolylineIndexForward(
                            polyline = primaryPolyline,
                            cumDist = cumDist,
                            target = mPoint,
                            startFrom = searchStartIdx,
                            expectedAdvanceMeters = prevStepDist
                        )
                    }
                    searchStartIdx = matchedIdx
                    prevStepDist = stepDist

                    parsedSteps.add(
                        NavStep(
                            instruction = instruction,
                            streetName = streetName,
                            distanceMeters = stepDist,
                            durationSeconds = stepDur,
                            maneuverType = maneuverType,
                            maneuverPoint = mPoint,
                            startPolylineIndex = matchedIdx
                        )
                    )
                }
            }
        }

        return OsrmParsedResult(
            polylinePoints = primaryPolyline,
            alternativePolylines = altPolylines,
            steps = parsedSteps,
            distanceMeters = totalDist,
            durationSeconds = safeBestDur
        )
    }

    private fun parseGeoJsonLine(geometry: JSONObject?): List<NavLatLng> {
        val coords = geometry?.optJSONArray("coordinates") ?: return emptyList()
        val list = ArrayList<NavLatLng>(coords.length())
        for (i in 0 until coords.length()) {
            val pair = coords.optJSONArray(i) ?: continue
            if (pair.length() >= 2) {
                val lng = pair.optDouble(0, Double.NaN)
                val lat = pair.optDouble(1, Double.NaN)
                if (lat.isFinite() && lng.isFinite()) {
                    list.add(NavLatLng(lat, lng))
                }
            }
        }
        return list
    }

    private fun findNearestPolylineIndexForward(
        polyline: List<NavLatLng>,
        cumDist: DoubleArray,
        target: NavLatLng,
        startFrom: Int,
        expectedAdvanceMeters: Double
    ): Int {
        val startIdx = startFrom.coerceIn(0, polyline.lastIndex)
        val startCum = cumDist.getOrElse(startIdx) { 0.0 }
        val maxSearchCum = startCum + max(expectedAdvanceMeters * 1.45 + 120.0, 220.0)
        var bestIdx = startIdx
        var bestDistM = Double.MAX_VALUE
        var foundCloseMatch = false

        for (i in startIdx..polyline.lastIndex) {
            val p = polyline[i]
            val dM = NavGeoMath.haversineMeters(p.lat, p.lng, target.lat, target.lng)
            if (dM < bestDistM) {
                bestDistM = dM
                bestIdx = i
                if (dM <= 18.0) foundCloseMatch = true
            } else if (foundCloseMatch && dM > bestDistM + 35.0) {
                // Stop at the first close local minimum so looping/self-crossing routes never jump ahead
                break
            }
            if (foundCloseMatch && i < cumDist.size && cumDist[i] > maxSearchCum) {
                break
            }
        }
        return bestIdx
    }

    private fun mapOsrmManeuver(type: String, modifier: String): NavManeuverType {
        return when (type) {
            "depart" -> NavManeuverType.DEPART
            "arrive" -> NavManeuverType.ARRIVE
            "roundabout", "rotary", "exit roundabout", "exit rotary" -> NavManeuverType.ROUNDABOUT
            "merge" -> NavManeuverType.MERGE
            "on ramp", "off ramp" -> if (modifier.contains("left")) NavManeuverType.RAMP_LEFT else NavManeuverType.RAMP_RIGHT
            else -> when (modifier) {
                "uturn" -> NavManeuverType.UTURN
                "sharp right" -> NavManeuverType.SHARP_RIGHT
                "right" -> NavManeuverType.RIGHT
                "slight right" -> NavManeuverType.SLIGHT_RIGHT
                "sharp left" -> NavManeuverType.SHARP_LEFT
                "left" -> NavManeuverType.LEFT
                "slight left" -> NavManeuverType.SLIGHT_LEFT
                else -> NavManeuverType.STRAIGHT
            }
        }
    }

    private fun buildLocalizedInstruction(
        type: NavManeuverType,
        streetName: String,
        exitNum: Int,
        isGreek: Boolean
    ): String {
        val hasRoad = streetName.isNotBlank()
        return if (isGreek) {
            val onto = if (hasRoad) " στην $streetName" else ""
            when (type) {
                NavManeuverType.DEPART -> if (hasRoad) "Ξεκινήστε στην $streetName" else "Ξεκινήστε τη διαδρομή"
                NavManeuverType.STRAIGHT -> if (hasRoad) "Συνεχίστε ευθεία στην $streetName" else "Συνεχίστε ευθεία"
                NavManeuverType.SLIGHT_RIGHT -> "Κρατήστε ελαφρώς δεξιά$onto"
                NavManeuverType.RIGHT -> "Στρίψτε δεξιά$onto"
                NavManeuverType.SHARP_RIGHT -> "Στρίψτε απότομα δεξιά$onto"
                NavManeuverType.SLIGHT_LEFT -> "Κρατήστε ελαφρώς αριστερά$onto"
                NavManeuverType.LEFT -> "Στρίψτε αριστερά$onto"
                NavManeuverType.SHARP_LEFT -> "Στρίψτε απότομα αριστερά$onto"
                NavManeuverType.UTURN -> "Κάντε νόμιμη αναστροφή$onto"
                NavManeuverType.ROUNDABOUT -> if (exitNum > 0) {
                    "Στον κυκλικό κόμβο πάρτε την ${exitNum}η έξοδο$onto"
                } else {
                    "Μπείτε στον κυκλικό κόμβο$onto"
                }
                NavManeuverType.MERGE -> "Ενσωματωθείτε$onto"
                NavManeuverType.RAMP_RIGHT -> "Πάρτε τη δεξιά έξοδο$onto"
                NavManeuverType.RAMP_LEFT -> "Πάρτε την αριστερή έξοδο$onto"
                NavManeuverType.ARRIVE -> "Φτάσατε στον προορισμό σας"
            }
        } else {
            val onto = if (hasRoad) " onto $streetName" else ""
            when (type) {
                NavManeuverType.DEPART -> if (hasRoad) "Head onto $streetName" else "Start route"
                NavManeuverType.STRAIGHT -> if (hasRoad) "Continue straight$onto" else "Continue straight"
                NavManeuverType.SLIGHT_RIGHT -> "Keep slight right$onto"
                NavManeuverType.RIGHT -> "Turn right$onto"
                NavManeuverType.SHARP_RIGHT -> "Turn sharp right$onto"
                NavManeuverType.SLIGHT_LEFT -> "Keep slight left$onto"
                NavManeuverType.LEFT -> "Turn left$onto"
                NavManeuverType.SHARP_LEFT -> "Turn sharp left$onto"
                NavManeuverType.UTURN -> "Make a legal U-turn$onto"
                NavManeuverType.ROUNDABOUT -> if (exitNum > 0) {
                    "At the roundabout, take exit $exitNum$onto"
                } else {
                    "Enter roundabout$onto"
                }
                NavManeuverType.MERGE -> "Merge$onto"
                NavManeuverType.RAMP_RIGHT -> "Take ramp right$onto"
                NavManeuverType.RAMP_LEFT -> "Take ramp left$onto"
                NavManeuverType.ARRIVE -> "You have arrived"
            }
        }
    }

    private fun buildFallbackPolyline(origin: NavLatLng, destination: NavLatLng): List<NavLatLng> {
        val count = 16
        val pts = ArrayList<NavLatLng>(count + 1)
        for (i in 0..count) {
            val t = i.toDouble() / count.toDouble()
            pts.add(
                NavLatLng(
                    lat = origin.lat + (destination.lat - origin.lat) * t,
                    lng = origin.lng + (destination.lng - origin.lng) * t
                )
            )
        }
        return pts
    }

    private fun polylineLengthMeters(pts: List<NavLatLng>): Double {
        var total = 0.0
        for (i in 0 until pts.lastIndex) {
            total += NavGeoMath.haversineMeters(pts[i].lat, pts[i].lng, pts[i + 1].lat, pts[i + 1].lng)
        }
        return total
    }
}
