package com.example.util

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.regex.Pattern

data class ParsedCoordinates(
    val latitude: Double,
    val longitude: Double,
    val label: String? = null
)

object CoordinateParser {

    private val DMS_REGEX = Pattern.compile(
        """(\d{1,2})[°\u00BA\s]+(\d{1,2})['\u2032\u2019\s]+(\d{1,2}(?:\.\d+)?)["\u2033\u201D\s]*([NSns])\s*[,;\s]\s*(\d{1,3})[°\u00BA\s]+(\d{1,2})['\u2032\u2019\s]+(\d{1,2}(?:\.\d+)?)["\u2033\u201D\s]*([EWew])"""
    )

    // Strict decimal coordinates pattern for free-form text: requires boundaries and fractional digits on both coords
    // so street numbers, postal codes (e.g. "Athens 105 58"), and phone numbers are never misparsed.
    private val DECIMAL_REGEX = Pattern.compile(
        """(?<![\d.])([-+]?\d{1,2}\.\d{2,})\s*[,;\s]\s*([-+]?\d{1,3}\.\d{2,})(?![\d.])"""
    )

    // Fallback for explicit comma/semicolon-separated decimal/integer pairs (e.g. "37.7749, -122.4194" or "38, 23")
    private val EXPLICIT_PAIR_REGEX = Pattern.compile(
        """^\s*([-+]?\d{1,2}(?:\.\d+)?)\s*[,;]\s*([-+]?\d{1,3}(?:\.\d+)?)(?:\s*\(([^)]{1,60})\))?\s*$"""
    )

    // Exact Google Maps place pin coordinates in data protobuf parameter (!3d<lat>!4d<lng>)
    private val GOOGLE_DATA_COORDS_REGEX = Pattern.compile(
        """(?:!3d|%213d)([-+]?\d{1,2}(?:\.\d+)?)(?:!4d|%214d)([-+]?\d{1,3}(?:\.\d+)?)""",
        Pattern.CASE_INSENSITIVE
    )

    // Google Maps viewport/camera anchor (@lat,lng)
    private val AT_COORDS_REGEX = Pattern.compile(
        """@([-+]?\d{1,2}(?:\.\d+)?)(?:,|%2C)([-+]?\d{1,3}(?:\.\d+)?)""",
        Pattern.CASE_INSENSITIVE
    )

    // Google Maps place path coordinates (e.g. /place/lat,lng or /place/Name/lat,lng)
    private val PLACE_COORDS_REGEX = Pattern.compile(
        """place/(?:[^/@?#]+/)?([-+]?\d{1,2}(?:\.\d+)?)(?:[,+]|%2C|%20)([-+]?\d{1,3}(?:\.\d+)?)""",
        Pattern.CASE_INSENSITIVE
    )

    // Query parameters: q, query, destination, daddr, saddr, ll, center
    private val PARAM_COORDS_REGEX = Pattern.compile(
        """(?:[?&](?:q|query|destination|daddr|saddr|ll|center)=)(?:loc(?::|%3A))?([-+]?\d{1,2}(?:\.\d+)?)(?:[,+]|%2C|%20)+(?:%20|\+)?([-+]?\d{1,3}(?:\.\d+)?)""",
        Pattern.CASE_INSENSITIVE
    )

    // Direction destination path (e.g. /dir//lat,lng or /dir/Origin/lat,lng)
    private val DIR_PATH_COORDS_REGEX = Pattern.compile(
        """dir/[^/]*/([-+]?\d{1,2}(?:\.\d+)?)(?:[,+]|%2C|%20)([-+]?\d{1,3}(?:\.\d+)?)""",
        Pattern.CASE_INSENSITIVE
    )

    // Google Maps Place Name in path (e.g. /place/Place+Name/@...)
    private val PLACE_NAME_REGEX = Pattern.compile(
        """place/([^/@?#]+)"""
    )

    private val META_REFRESH_REGEX = Pattern.compile(
        """<meta[^>]+http-equiv\s*=\s*["']?refresh["']?[^>]+content\s*=\s*["'][^"']*url\s*=\s*([^"'>\s]+)""",
        Pattern.CASE_INSENSITIVE
    )

    private val CANONICAL_LINK_REGEX = Pattern.compile(
        """<link[^>]+rel\s*=\s*["']canonical["'][^>]+href\s*=\s*["']([^"']+)["']""",
        Pattern.CASE_INSENSITIVE
    )

    /**
     * Synchronous coordinate parser.
     * Parses standard decimal, DMS, geo: URIs, and full URLs that already contain coordinates.
     */
    fun parse(input: String?): ParsedCoordinates? {
        if (input.isNullOrBlank()) return null
        val trimmed = input.trim()

        // 1. Try geo: URI on raw un-decoded input so %20/+ inside labels does not split the URI
        if (trimmed.contains("geo:", ignoreCase = true)) {
            val parsedGeo = parseGeoUri(trimmed)
            if (parsedGeo != null) return parsedGeo
        }

        // 2. Try Google Maps / URL patterns on raw un-decoded input so +/%20 in /place/Name+Here/ does not truncate the URL
        if (trimmed.contains("http://", ignoreCase = true) || trimmed.contains("https://", ignoreCase = true)) {
            val parsedUrl = parseMapUrl(trimmed)
            if (parsedUrl != null) return parsedUrl
        }

        val decodedForText = try {
            URLDecoder.decode(trimmed, "UTF-8")
        } catch (_: Exception) {
            trimmed
        }

        // 3. Try DMS format (supports ASCII ' " and Unicode ′ ″ ’ ”)
        val dmsParsed = parseDms(decodedForText) ?: parseDms(trimmed)
        if (dmsParsed != null) return dmsParsed

        // 4. Try explicit full-string coordinate pair (allows integer coords like "38, 23")
        val explicitMatch = EXPLICIT_PAIR_REGEX.matcher(trimmed)
        if (explicitMatch.matches()) {
            val lat = explicitMatch.group(1)?.toDoubleOrNull()
            val lng = explicitMatch.group(2)?.toDoubleOrNull()
            val label = explicitMatch.group(3)?.trim()?.takeIf { it.isNotBlank() }
            if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                return ParsedCoordinates(lat, lng, label)
            }
        }

        // 5. Try strict decimal coordinates anywhere in string (avoids postal codes, street numbers, zoom levels)
        val decimalMatch = DECIMAL_REGEX.matcher(decodedForText)
        while (decimalMatch.find()) {
            val lat = decimalMatch.group(1)?.toDoubleOrNull()
            val lng = decimalMatch.group(2)?.toDoubleOrNull()
            if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                val label = extractLabel(decodedForText)
                return ParsedCoordinates(lat, lng, label)
            }
        }

        return null
    }

    private fun parseDms(text: String): ParsedCoordinates? {
        val dmsMatch = DMS_REGEX.matcher(text)
        if (dmsMatch.find()) {
            try {
                val latDeg = dmsMatch.group(1)!!.toDouble()
                val latMin = dmsMatch.group(2)!!.toDouble()
                val latSec = dmsMatch.group(3)!!.toDouble()
                val latHem = dmsMatch.group(4)!!
                var lat = latDeg + (latMin / 60.0) + (latSec / 3600.0)
                if (latHem.equals("S", ignoreCase = true)) lat = -lat

                val lngDeg = dmsMatch.group(5)!!.toDouble()
                val lngMin = dmsMatch.group(6)!!.toDouble()
                val lngSec = dmsMatch.group(7)!!.toDouble()
                val lngHem = dmsMatch.group(8)!!
                var lng = lngDeg + (lngMin / 60.0) + (lngSec / 3600.0)
                if (lngHem.equals("W", ignoreCase = true)) lng = -lng

                if (isValidLatLng(lat, lng)) {
                    val label = extractLabel(text)
                    return ParsedCoordinates(lat, lng, label)
                }
            } catch (_: Exception) {}
        }
        return null
    }

    /**
     * Asynchronous coordinate parser.
     * Resolves HTTP redirects for short URLs (such as maps.app.goo.gl and goo.gl/maps)
     * BEFORE falling back to free-text scanning so accompanying addresses/postal codes
     * never hijack a shared Maps link.
     */
    suspend fun parseSuspend(input: String?): ParsedCoordinates? = withContext(Dispatchers.IO) {
        if (input.isNullOrBlank()) return@withContext null
        val trimmed = input.trim()

        // 1. If a geo: URI is present, parse it directly
        if (trimmed.contains("geo:", ignoreCase = true)) {
            val parsedGeo = parseGeoUri(trimmed)
            if (parsedGeo != null) return@withContext parsedGeo
        }

        // 2. If an HTTP(S) URL is present, parse the URL and resolve short-link redirects BEFORE free-text fallback
        val urlCandidate = extractUrl(trimmed)
        if (urlCandidate != null) {
            val textLabel = extractTextLabel(trimmed, urlCandidate)

            val directFromUrl = parseMapUrl(urlCandidate)
            if (directFromUrl != null) {
                return@withContext if (directFromUrl.label.isNullOrBlank() && !textLabel.isNullOrBlank()) {
                    directFromUrl.copy(label = textLabel)
                } else {
                    directFromUrl
                }
            }

            // Follow HTTP redirects to unwrap shortened URLs (e.g. maps.app.goo.gl -> google.com/maps/place/...)
            val resolvedUrl = resolveRedirects(urlCandidate)
            val parsedFromResolved = parseMapUrl(resolvedUrl)
            if (parsedFromResolved != null) {
                return@withContext if (parsedFromResolved.label.isNullOrBlank() && !textLabel.isNullOrBlank()) {
                    parsedFromResolved.copy(label = textLabel)
                } else {
                    parsedFromResolved
                }
            }

            val fallbackFromResolved = parse(resolvedUrl)
            if (fallbackFromResolved != null) {
                return@withContext if (fallbackFromResolved.label.isNullOrBlank() && !textLabel.isNullOrBlank()) {
                    fallbackFromResolved.copy(label = textLabel)
                } else {
                    fallbackFromResolved
                }
            }
        }

        // 3. Fall back to synchronous free-text parsing (DMS / decimal coordinates)
        parse(trimmed)
    }

    private fun extractUrl(input: String): String? {
        val pattern = Pattern.compile("""https?://[^\s<>'"()]+""")
        val matcher = pattern.matcher(input)
        if (matcher.find()) {
            var url = matcher.group(0)!!
            // Clean trailing punctuation
            while (url.isNotEmpty() && (url.endsWith(".") || url.endsWith(",") || url.endsWith(")") || url.endsWith(";"))) {
                url = url.substring(0, url.length - 1)
            }
            return url.takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun extractTextLabel(fullText: String, url: String): String? {
        try {
            val textWithoutUrl = fullText.replace(url, "").trim()
            val lines = textWithoutUrl.lines().map { it.trim() }.filter { it.isNotBlank() }
            if (lines.isNotEmpty()) {
                val candidate = lines.first()
                if (!candidate.contains("http", ignoreCase = true) && candidate.length in 2..60) {
                    // Filter out generic phrases like "Dropped pin" if better line available
                    if (candidate.equals("Dropped pin", ignoreCase = true) && lines.size > 1) {
                        val second = lines[1]
                        if (second.length in 2..60) return second
                    }
                    return candidate
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun resolveRedirects(initialUrl: String): String {
        var currentUrl = initialUrl
        var hops = 0
        val maxHops = 6

        while (hops < maxHops) {
            hops++
            var conn: HttpURLConnection? = null
            try {
                val u = URL(currentUrl)
                conn = u.openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                conn.requestMethod = "GET"
                conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                )
                conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")

                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (!location.isNullOrBlank()) {
                        val nextUrl = if (location.startsWith("http://") || location.startsWith("https://")) {
                            location
                        } else {
                            URL(u, location).toString()
                        }
                        if (nextUrl == currentUrl) break
                        currentUrl = nextUrl

                        // Only return early if the URL actually parses into valid map coordinates
                        if (parseMapUrl(currentUrl) != null) {
                            return currentUrl
                        }
                        continue
                    }
                } else if (code == 200) {
                    val finalUrl = conn.url.toString()
                    if (parseMapUrl(finalUrl) != null) {
                        return finalUrl
                    }

                    // Read first 8KB of response to check for meta refresh or canonical link
                    val body = conn.inputStream.bufferedReader().use { reader ->
                        val sb = StringBuilder()
                        val buf = CharArray(2048)
                        var total = 0
                        while (total < 8192) {
                            val read = reader.read(buf, 0, buf.size)
                            if (read <= 0) break
                            sb.append(buf, 0, read)
                            total += read
                        }
                        sb.toString()
                    }

                    val metaMatch = META_REFRESH_REGEX.matcher(body)
                    val canonicalMatch = CANONICAL_LINK_REGEX.matcher(body)
                    val extractedRaw = when {
                        metaMatch.find() -> metaMatch.group(1)
                        canonicalMatch.find() -> canonicalMatch.group(1)
                        else -> null
                    }
                    if (!extractedRaw.isNullOrBlank()) {
                        val unescaped = extractedRaw.replace("&amp;", "&").trim()
                        val nextUrl = if (unescaped.startsWith("http://") || unescaped.startsWith("https://")) {
                            unescaped
                        } else {
                            URL(u, unescaped).toString()
                        }
                        if (parseMapUrl(nextUrl) != null) {
                            return nextUrl
                        }
                        if (nextUrl != currentUrl) {
                            currentUrl = nextUrl
                            continue
                        }
                    }

                    return finalUrl
                }
                break
            } catch (_: Exception) {
                break
            } finally {
                conn?.disconnect()
            }
        }
        return currentUrl
    }

    private fun parseGeoUri(input: String): ParsedCoordinates? {
        try {
            val geoIndex = input.indexOf("geo:", ignoreCase = true)
            val uriStr = if (geoIndex >= 0) input.substring(geoIndex).split(Regex("\\s+"))[0] else input
            val uri = Uri.parse(uriStr)

            // Check query param 'q' (e.g. geo:0,0?q=37.7749,-122.4194(My%20Car) or geo:0,0?q=loc:37.7749,-122.4194)
            val q = uri.getQueryParameter("q")
            if (!q.isNullOrBlank()) {
                val label = if (q.contains("(") && q.contains(")")) {
                    q.substringAfter("(").substringBefore(")").trim()
                } else null
                var coordsPart = if (q.contains("(")) q.substringBefore("(") else q
                if (coordsPart.startsWith("loc:", ignoreCase = true)) {
                    coordsPart = coordsPart.substring(4)
                }
                val parts = coordsPart.trim().split(Regex("[,+]"))
                if (parts.size >= 2) {
                    val lat = parts[0].trim().toDoubleOrNull()
                    val lng = parts[1].trim().toDoubleOrNull()
                    if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                        return ParsedCoordinates(lat, lng, label?.takeIf { it.isNotBlank() })
                    }
                }
            }

            // Check scheme specific part before '?' (e.g. geo:37.7749,-122.4194)
            val ssp = uri.schemeSpecificPart.substringBefore("?")
            val parts = ssp.split(",")
            if (parts.size >= 2) {
                val lat = parts[0].trim().toDoubleOrNull()
                val lng = parts[1].trim().toDoubleOrNull()
                if (lat != null && lng != null && isValidLatLng(lat, lng) && (lat != 0.0 || lng != 0.0)) {
                    return ParsedCoordinates(lat, lng)
                }
            }
        } catch (_: Exception) {}
        return null
    }

    fun parseMapUrl(input: String): ParsedCoordinates? {
        try {
            val urlStr = extractUrl(input) ?: run {
                val urlStart = input.indexOf("http", ignoreCase = true)
                if (urlStart < 0) return null
                input.substring(urlStart).split(Regex("\\s+"))[0]
            }

            // 1. Prioritize precise Google pin coordinates (!3d<lat>!4d<lng>)
            val dataMatch = GOOGLE_DATA_COORDS_REGEX.matcher(urlStr)
            if (dataMatch.find()) {
                val lat = dataMatch.group(1)!!.toDoubleOrNull()
                val lng = dataMatch.group(2)!!.toDoubleOrNull()
                if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                    val label = extractPlaceNameFromUrl(urlStr)
                    return ParsedCoordinates(lat, lng, label)
                }
            }

            // 2. Check query parameter matches (e.g. ?q=37.7749,-122.4194 or ?q=37.7749+-122.4194)
            val paramMatch = PARAM_COORDS_REGEX.matcher(urlStr)
            if (paramMatch.find()) {
                val lat = paramMatch.group(1)!!.toDoubleOrNull()
                val lng = paramMatch.group(2)!!.toDoubleOrNull()
                if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                    val label = extractPlaceNameFromUrl(urlStr)
                    return ParsedCoordinates(lat, lng, label)
                }
            }

            // 3. Check /@lat,lng pattern (camera anchor)
            val atMatch = AT_COORDS_REGEX.matcher(urlStr)
            if (atMatch.find()) {
                val lat = atMatch.group(1)!!.toDoubleOrNull()
                val lng = atMatch.group(2)!!.toDoubleOrNull()
                if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                    val label = extractPlaceNameFromUrl(urlStr)
                    return ParsedCoordinates(lat, lng, label)
                }
            }

            // 4. Check place/lat,lng path
            val placeMatch = PLACE_COORDS_REGEX.matcher(urlStr)
            if (placeMatch.find()) {
                val lat = placeMatch.group(1)!!.toDoubleOrNull()
                val lng = placeMatch.group(2)!!.toDoubleOrNull()
                if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                    val label = extractPlaceNameFromUrl(urlStr)
                    return ParsedCoordinates(lat, lng, label)
                }
            }

            // 5. Check dir//lat,lng path
            val dirMatch = DIR_PATH_COORDS_REGEX.matcher(urlStr)
            if (dirMatch.find()) {
                val lat = dirMatch.group(1)!!.toDoubleOrNull()
                val lng = dirMatch.group(2)!!.toDoubleOrNull()
                if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                    val label = extractPlaceNameFromUrl(urlStr)
                    return ParsedCoordinates(lat, lng, label)
                }
            }

            // 6. Generic Uri parsing fallback for query
            val uri = Uri.parse(urlStr)
            val q = uri.getQueryParameter("q") ?: uri.getQueryParameter("query")
            if (!q.isNullOrBlank()) {
                val match = DECIMAL_REGEX.matcher(q)
                if (match.find()) {
                    val lat = match.group(1)!!.toDoubleOrNull()
                    val lng = match.group(2)!!.toDoubleOrNull()
                    if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                        val label = extractPlaceNameFromUrl(urlStr) ?: extractLabel(q)
                        return ParsedCoordinates(lat, lng, label)
                    }
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun extractPlaceNameFromUrl(urlStr: String): String? {
        try {
            val match = PLACE_NAME_REGEX.matcher(urlStr)
            if (match.find()) {
                val raw = match.group(1)!!
                val decoded = URLDecoder.decode(raw.replace("+", " "), "UTF-8").trim()
                // Check that it's not raw coordinates
                if (!decoded.matches(Regex("""^[-+]?\d{1,2}(?:\.\d+)?[,\s]+(?:[-+]?\d{1,3}(?:\.\d+)?)$"""))) {
                    if (decoded.isNotBlank() && decoded.length in 2..60) {
                        return decoded
                    }
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun extractLabel(input: String): String? {
        if (input.contains("(") && input.contains(")")) {
            val label = input.substringAfter("(").substringBefore(")").trim()
            if (label.isNotBlank() && label.length <= 60) return label
        }
        return null
    }

    fun isValidLatLng(lat: Double, lng: Double): Boolean {
        return lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)
    }
}
