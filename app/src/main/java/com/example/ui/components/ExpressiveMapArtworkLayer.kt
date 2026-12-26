package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.ui.screens.HighZoomVectorEngine
import com.example.ui.screens.VectorPoiCategory
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/**
 * Hand-illustrated warm Mediterranean Expressive Maps overlay layer.
 *
 * Renders:
 * 1. Delicate hand-drawn white sea-wave ripples (`~~`) over coastal waters.
 * 2. Ink-outlined 3D miniature illustrated landmarks (White Tower, Rotunda, Arch of Galerius /
 *    Kamara, Church of Agios Dimitrios, Roman Forum / Ancient Agora, Byzantine Walls,
 *    Heptapyrgion Fortress, Aristotelous Square, Zongolopoulos Umbrellas, Alexander Statue,
 *    OTE Tower, Port of Thessaloniki, Aristotle University) with crisp bilingual halo labels.
 * 3. Global OSM illustrated POI badges (warm amber restaurant cutlery circles, miniature
 *    churches, monuments, and round-canopy park trees) anywhere in the world!
 */
internal object ExpressiveMapArtworkLayer {

    private enum class LandmarkArt {
        WHITE_TOWER,
        ROTUNDA,
        KAMARA,
        AGIOS_DIMITRIOS,
        ROMAN_FORUM,
        BYZANTINE_WALLS,
        HEPTAPYRGION,
        ARISTOTELOUS_SQUARE,
        UMBRELLAS,
        ALEXANDER_STATUE,
        OTE_TOWER,
        PORT_FERRY,
        UNIVERSITY
    }

    private data class ExpressiveLandmark(
        val id: String,
        val lat: Double,
        val lng: Double,
        val titleEn: String,
        val titleEl: String,
        val art: LandmarkArt,
        val minZoom: Float,
        val priority: Int,
        val labelBelow: Boolean = true,
        val labelOffsetXdp: Float = 0f,
        val labelOffsetYdp: Float = 0f
    )

    private val SHOWCASE_LANDMARKS = listOf(
        ExpressiveLandmark(
            id = "white_tower",
            lat = 40.6264, lng = 22.9484,
            titleEn = "White Tower", titleEl = "Λευκός Πύργος",
            art = LandmarkArt.WHITE_TOWER, minZoom = 10.6f, priority = 100
        ),
        ExpressiveLandmark(
            id = "aristotelous",
            lat = 40.6323, lng = 22.9408,
            titleEn = "Aristotelous Square", titleEl = "Πλατεία Αριστοτέλους",
            art = LandmarkArt.ARISTOTELOUS_SQUARE, minZoom = 10.8f, priority = 96
        ),
        ExpressiveLandmark(
            id = "kamara",
            lat = 40.6322, lng = 22.9517,
            titleEn = "Arch of Galerius (Kamara)", titleEl = "Καμάρα",
            art = LandmarkArt.KAMARA, minZoom = 12.2f, priority = 94
        ),
        ExpressiveLandmark(
            id = "rotunda",
            lat = 40.6332, lng = 22.9528,
            titleEn = "Rotunda", titleEl = "Ροτόντα",
            art = LandmarkArt.ROTUNDA, minZoom = 11.4f, priority = 92
        ),
        ExpressiveLandmark(
            id = "agios_dimitrios",
            lat = 40.6388, lng = 22.9477,
            titleEn = "Church of Agios Dimitrios", titleEl = "Άγιος Δημήτριος",
            art = LandmarkArt.AGIOS_DIMITRIOS, minZoom = 12.0f, priority = 90
        ),
        ExpressiveLandmark(
            id = "roman_forum",
            lat = 40.6378, lng = 22.9457,
            titleEn = "Roman Forum / Ancient Agora", titleEl = "Ρωμαϊκή Αγορά",
            art = LandmarkArt.ROMAN_FORUM, minZoom = 12.4f, priority = 88
        ),
        ExpressiveLandmark(
            id = "heptapyrgion",
            lat = 40.6442, lng = 22.9617,
            titleEn = "Heptapyrgion Fortress", titleEl = "Επταπύργιο",
            art = LandmarkArt.HEPTAPYRGION, minZoom = 10.6f, priority = 86
        ),
        ExpressiveLandmark(
            id = "byzantine_walls",
            lat = 40.6406, lng = 22.9502,
            titleEn = "Byzantine Walls", titleEl = "Βυζαντινά Τείχη",
            art = LandmarkArt.BYZANTINE_WALLS, minZoom = 12.5f, priority = 84
        ),
        ExpressiveLandmark(
            id = "ote_tower",
            lat = 40.6264, lng = 22.9547,
            titleEn = "OTE Tower", titleEl = "Πύργος ΟΤΕ",
            art = LandmarkArt.OTE_TOWER, minZoom = 10.6f, priority = 82
        ),
        ExpressiveLandmark(
            id = "umbrellas",
            lat = 40.6219, lng = 22.9516,
            titleEn = "Zongolopoulos Umbrellas", titleEl = "Ομπρέλες",
            art = LandmarkArt.UMBRELLAS, minZoom = 11.0f, priority = 80
        ),
        ExpressiveLandmark(
            id = "alexander",
            lat = 40.6238, lng = 22.9501,
            titleEn = "Alexander the Great Statue", titleEl = "Μέγας Αλέξανδρος",
            art = LandmarkArt.ALEXANDER_STATUE, minZoom = 11.4f, priority = 78
        ),
        ExpressiveLandmark(
            id = "port",
            lat = 40.6338, lng = 22.9278,
            titleEn = "Port of Thessaloniki", titleEl = "Λιμάνι",
            art = LandmarkArt.PORT_FERRY, minZoom = 10.6f, priority = 85
        ),
        ExpressiveLandmark(
            id = "university",
            lat = 40.6308, lng = 22.9592,
            titleEn = "Aristotle University", titleEl = "Α.Π.Θ.",
            art = LandmarkArt.UNIVERSITY, minZoom = 10.8f, priority = 76
        )
    ).sortedByDescending { it.priority }

    // Stylized coastal sea-wave ripple coordinates across Thermaikos Gulf (matches Image 2)
    private val SEA_RIPPLES = listOf(
        40.6215 to 22.9185,
        40.6140 to 22.9310,
        40.6065 to 22.9055,
        40.6285 to 22.9010,
        40.6020 to 22.9365,
        40.6180 to 22.9420,
        40.6265 to 22.9340
    )

    // Ink & Mediterranean watercolor palette matching the 3 reference screenshots
    private val INK = Color(0xFF4A3525)
    private val STONE_LIGHT = Color(0xFFF3DEC1)
    private val STONE_MID = Color(0xFFDDBA92)
    private val STONE_DARK = Color(0xFFC2956B)
    private val TERRACOTTA = Color(0xFFD27D52)
    private val TERRACOTTA_DARK = Color(0xFFB3603A)
    private val TREE_LIGHT = Color(0xFF83C269)
    private val TREE_DARK = Color(0xFF538E47)
    private val TRUNK = Color(0xFF6B4C35)
    private val SHADOW = Color(0x364A3525)
    private val METAL_BLUE = Color(0xFF7B9EB0)
    private val BRONZE = Color(0xFF566066)
    private val AMBER_BADGE = Color(0xFFD97A28)
    private val CREAM_HALO = Color(0xFFFDF8EE)
    private val TEXT_INK = Color(0xFF231B14)
    private val SUBTEXT_INK = Color(0xFF4F4135)

    // Reusable Paints & Paths (zero per-frame heap allocations on the UI draw thread)
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        color = TEXT_INK.toArgb()
    }
    private val titleHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = CREAM_HALO.toArgb()
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        color = SUBTEXT_INK.toArgb()
    }
    private val subHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = CREAM_HALO.toArgb()
    }
    private val workPath = Path()
    private val placedRects = ArrayList<Rect>(64)

    private fun latToMercatorY(lat: Double): Double {
        val clamped = lat.coerceIn(-85.0511, 85.0511)
        val rad = clamped * PI / 180.0
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) * 0.5
    }

    private fun lngToMercatorX(lng: Double): Double = (lng + 180.0) / 360.0

    private fun overlapsAnyPlaced(rect: Rect): Boolean {
        for (i in 0 until placedRects.size) {
            if (placedRects[i].overlaps(rect)) return true
        }
        return false
    }

    fun DrawScope.drawExpressiveArtworkOverlay(
        centerLat: Double,
        centerLng: Double,
        zoom: Float,
        viewportCenterX: Float,
        viewportCenterY: Float,
        isGreek: Boolean
    ) {
        if (!zoom.isFinite() || !centerLat.isFinite() || !centerLng.isFinite() ||
            !size.width.isFinite() || !size.height.isFinite() ||
            size.width < 1f || size.height < 1f || zoom < 10.2f
        ) return
        val clampedZoom = zoom.coerceIn(10.2f, 22.0f)
        val safeCenterLat = centerLat.coerceIn(-85.0511, 85.0511)
        val worldSize = 256.0 * 2.0.pow(clampedZoom.toDouble())
        val centerMx = lngToMercatorX(centerLng)
        val centerMy = latToMercatorY(safeCenterLat)

        fun project(lat: Double, lng: Double): Offset = Offset(
            x = viewportCenterX + ((lngToMercatorX(lng) - centerMx) * worldSize).toFloat(),
            y = viewportCenterY + ((latToMercatorY(lat) - centerMy) * worldSize).toFloat()
        )

        val d = density
        placedRects.clear()

        // 1. Delicate white hand-drawn watercolor sea ripples (overview & mid zoom)
        if (clampedZoom in 10.2f..15.8f) {
            val rippleAlpha = when {
                clampedZoom < 11.0f -> ((clampedZoom - 10.2f) / 0.8f).coerceIn(0f, 1f) * 0.48f
                clampedZoom > 14.5f -> (1f - ((clampedZoom - 14.5f) / 1.3f).coerceIn(0f, 1f)) * 0.48f
                else -> 0.48f
            }
            if (rippleAlpha > 0.04f) {
                for (i in SEA_RIPPLES.indices) {
                    val pair = SEA_RIPPLES[i]
                    val pt = project(pair.first, pair.second)
                    if (pt.x.isFinite() && pt.y.isFinite() &&
                        pt.x in -60f..(size.width + 60f) && pt.y in -60f..(size.height + 60f)
                    ) {
                        drawSeaRipple(pt, scale = (0.75f + (clampedZoom - 10.5f) * 0.08f).coerceIn(0.7f, 1.2f), alpha = rippleAlpha)
                    }
                }
            }
        }

        // 2. Illustrated 3D Miniature Landmarks FIRST (priority-sorted) so flagship landmarks
        // and bilingual labels always claim placement rects before generic OSM cafe/POI badges
        val artScale = when {
            zoom < 12.2f -> 0.72f
            zoom < 14.2f -> 0.72f + (zoom - 12.2f) * 0.14f
            zoom < 16.5f -> 1.00f + (zoom - 14.2f) * 0.12f
            else -> 1.28f
        }
        val titleSp = (if (zoom < 13.0f) 10.8f else 12.2f) * d
        val subSp = (if (zoom < 13.0f) 9.2f else 10.4f) * d
        titlePaint.textSize = titleSp
        titleHaloPaint.textSize = titleSp
        titleHaloPaint.strokeWidth = 3.2f * d
        subPaint.textSize = subSp
        subHaloPaint.textSize = subSp
        subHaloPaint.strokeWidth = 2.8f * d

        val native = drawContext.canvas.nativeCanvas

        for (lm in SHOWCASE_LANDMARKS) {
            if (clampedZoom < lm.minZoom) continue
            val pt = project(lm.lat, lm.lng)
            if (!pt.x.isFinite() || !pt.y.isFinite() ||
                pt.x !in -90f..(size.width + 90f) || pt.y !in -90f..(size.height + 90f)
            ) continue

            val boxHalfW = 30f * d * artScale
            val boxHalfH = 26f * d * artScale
            val iconRect = Rect(pt.x - boxHalfW, pt.y - boxHalfH, pt.x + boxHalfW, pt.y + boxHalfH)

            if (overlapsAnyPlaced(iconRect) && clampedZoom < 15.6f) continue
            placedRects.add(iconRect)

            // Draw the bespoke hand-illustrated 3D miniature building
            when (lm.art) {
                LandmarkArt.WHITE_TOWER -> drawWhiteTowerArt(pt, artScale)
                LandmarkArt.ROTUNDA -> drawRotundaArt(pt, artScale)
                LandmarkArt.KAMARA -> drawKamaraArt(pt, artScale)
                LandmarkArt.AGIOS_DIMITRIOS -> drawAgiosDimitriosArt(pt, artScale)
                LandmarkArt.ROMAN_FORUM -> drawRomanForumArt(pt, artScale)
                LandmarkArt.BYZANTINE_WALLS -> drawByzantineWallsArt(pt, artScale)
                LandmarkArt.HEPTAPYRGION -> drawHeptapyrgionArt(pt, artScale)
                LandmarkArt.ARISTOTELOUS_SQUARE -> drawAristotelousSquareArt(pt, artScale)
                LandmarkArt.UMBRELLAS -> drawUmbrellasArt(pt, artScale)
                LandmarkArt.ALEXANDER_STATUE -> drawAlexanderStatueArt(pt, artScale)
                LandmarkArt.OTE_TOWER -> drawOteTowerArt(pt, artScale)
                LandmarkArt.PORT_FERRY -> drawPortFerryArt(pt, artScale)
                LandmarkArt.UNIVERSITY -> drawUniversityArt(pt, artScale)
            }

            // Crisp bilingual label directly beneath illustration
            val primaryLabel = if (isGreek) lm.titleEl else lm.titleEn
            val secondaryLabel = if (isGreek) lm.titleEn else lm.titleEl
            val labelX = pt.x + lm.labelOffsetXdp * d
            val labelY = pt.y + (23f * artScale + 10f) * d + lm.labelOffsetYdp * d

            val approxW = titlePaint.measureText(primaryLabel).coerceAtLeast(subPaint.measureText(secondaryLabel))
            val labelRect = Rect(
                left = labelX - approxW * 0.52f,
                top = labelY - titleSp,
                right = labelX + approxW * 0.52f,
                bottom = labelY + subSp * 1.35f
            )
            var labelBlocked = false
            for (i in 0 until placedRects.size - 1) {
                if (labelRect.overlaps(placedRects[i])) {
                    labelBlocked = true
                    break
                }
            }
            if (!labelBlocked) {
                placedRects.add(labelRect)
                native.drawText(primaryLabel, labelX, labelY, titleHaloPaint)
                native.drawText(primaryLabel, labelX, labelY, titlePaint)
                native.drawText(secondaryLabel, labelX, labelY + subSp * 1.18f, subHaloPaint)
                native.drawText(secondaryLabel, labelX, labelY + subSp * 1.18f, subPaint)
            }
        }

        // 3. Global OSM Expressive POI Badges (viewport-culled O(1) linear projection, zero per-POI trig!)
        if (clampedZoom >= 14.8f && HighZoomVectorEngine.cellCache.isNotEmpty()) {
            drawGlobalExpressivePoiAccents(
                safeCenterLat = safeCenterLat,
                centerLng = centerLng,
                worldSize = worldSize,
                zoom = clampedZoom,
                viewportCenterX = viewportCenterX,
                viewportCenterY = viewportCenterY
            )
        }
    }

    private fun DrawScope.drawGlobalExpressivePoiAccents(
        safeCenterLat: Double,
        centerLng: Double,
        worldSize: Double,
        zoom: Float,
        viewportCenterX: Float,
        viewportCenterY: Float
    ) {
        val cosCenterLat = cos(safeCenterLat * PI / 180.0).coerceAtLeast(0.01)
        val pxPerDegLng = worldSize / 360.0
        val pxPerDegLat = pxPerDegLng / cosCenterLat

        // Strict viewport cell culling so we NEVER iterate cached cells outside the screen
        val viewHalfDegLng = ((size.width * 0.62) / pxPerDegLng).coerceAtLeast(0.001)
        val viewHalfDegLat = ((size.height * 0.62) / pxPerDegLat).coerceAtLeast(0.001)
        val viewSouth = safeCenterLat - viewHalfDegLat
        val viewNorth = safeCenterLat + viewHalfDegLat
        val viewWest = centerLng - viewHalfDegLng
        val viewEast = centerLng + viewHalfDegLng

        val d = density
        val badgeR = (if (zoom >= 17.5f) 10.5f else 9.0f) * d
        var diningDrawn = 0
        var monumentDrawn = 0
        var inspectedPois = 0

        for (cell in HighZoomVectorEngine.cellCache.values) {
            if (cell.north < viewSouth || cell.south > viewNorth ||
                cell.east < viewWest || cell.west > viewEast
            ) continue

            val pois = cell.pois
            for (pIdx in 0 until pois.size) {
                if (diningDrawn >= 14 && monumentDrawn >= 6) return
                val poi = pois[pIdx]
                val cat = poi.category
                if (cat != VectorPoiCategory.FOOD_CAFE &&
                    cat != VectorPoiCategory.WORSHIP &&
                    cat != VectorPoiCategory.HISTORIC_MONUMENT &&
                    cat != VectorPoiCategory.LANDMARK_TOURISM
                ) continue

                val px = viewportCenterX + ((poi.lng - centerLng) * pxPerDegLng).toFloat()
                val py = viewportCenterY - ((poi.lat - safeCenterLat) * pxPerDegLat).toFloat()
                if (!px.isFinite() || !py.isFinite() ||
                    px !in -24f..(size.width + 24f) || py !in -24f..(size.height + 24f)
                ) continue
                if (++inspectedPois > 600) return
                val pt = Offset(px, py)

                when (cat) {
                    VectorPoiCategory.FOOD_CAFE -> {
                        if (diningDrawn >= 14) continue
                        val rect = Rect(px - badgeR * 1.6f, py - badgeR * 1.6f, px + badgeR * 1.6f, py + badgeR * 1.6f)
                        if (overlapsAnyPlaced(rect)) continue
                        placedRects.add(rect)
                        diningDrawn++
                        // Warm amber circular dining badge (matches Ladadika in Image 3!)
                        drawCircle(color = SHADOW, radius = badgeR + 1.2f * d, center = Offset(px + 1f * d, py + 1.5f * d))
                        drawCircle(color = Color.White, radius = badgeR + 1.1f * d, center = pt)
                        drawCircle(color = AMBER_BADGE, radius = badgeR, center = pt)
                        // Crisp white fork & knife icon
                        val s = badgeR * 0.48f
                        val sw = 1.25f * d
                        drawLine(Color.White, Offset(px - s * 0.55f, py - s * 0.9f), Offset(px - s * 0.55f, py + s * 0.9f), sw, StrokeCap.Round)
                        drawLine(Color.White, Offset(px - s * 0.85f, py - s * 0.9f), Offset(px - s * 0.85f, py - s * 0.15f), sw * 0.85f, StrokeCap.Round)
                        drawLine(Color.White, Offset(px - s * 0.25f, py - s * 0.9f), Offset(px - s * 0.25f, py - s * 0.15f), sw * 0.85f, StrokeCap.Round)
                        drawLine(Color.White, Offset(px - s * 0.85f, py - s * 0.15f), Offset(px - s * 0.25f, py - s * 0.15f), sw * 0.85f, StrokeCap.Round)
                        drawLine(Color.White, Offset(px + s * 0.55f, py - s * 0.9f), Offset(px + s * 0.55f, py + s * 0.9f), sw * 1.1f, StrokeCap.Round)
                    }
                    VectorPoiCategory.WORSHIP -> {
                        if (monumentDrawn >= 6) continue
                        var nearShowcase = false
                        for (sIdx in SHOWCASE_LANDMARKS.indices) {
                            val lm = SHOWCASE_LANDMARKS[sIdx]
                            if (kotlin.math.abs(lm.lat - poi.lat) < 0.0012 && kotlin.math.abs(lm.lng - poi.lng) < 0.0015) {
                                nearShowcase = true
                                break
                            }
                        }
                        if (nearShowcase) continue
                        val rect = Rect(px - 16f * d, py - 16f * d, px + 16f * d, py + 16f * d)
                        if (overlapsAnyPlaced(rect)) continue
                        placedRects.add(rect)
                        monumentDrawn++
                        drawAgiosDimitriosArt(pt, scale = 0.56f)
                    }
                    VectorPoiCategory.HISTORIC_MONUMENT, VectorPoiCategory.LANDMARK_TOURISM -> {
                        if (monumentDrawn >= 6) continue
                        var nearShowcase = false
                        for (sIdx in SHOWCASE_LANDMARKS.indices) {
                            val lm = SHOWCASE_LANDMARKS[sIdx]
                            if (kotlin.math.abs(lm.lat - poi.lat) < 0.0015 && kotlin.math.abs(lm.lng - poi.lng) < 0.0018) {
                                nearShowcase = true
                                break
                            }
                        }
                        if (nearShowcase) continue
                        val rect = Rect(px - 16f * d, py - 16f * d, px + 16f * d, py + 16f * d)
                        if (overlapsAnyPlaced(rect)) continue
                        placedRects.add(rect)
                        monumentDrawn++
                        drawRomanForumArt(pt, scale = 0.55f)
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun DrawScope.drawSeaRipple(center: Offset, scale: Float, alpha: Float) {
        val d = density * scale
        val waveColor = Color.White.copy(alpha = alpha)
        val stroke = Stroke(width = 1.35f * d, cap = StrokeCap.Round, join = StrokeJoin.Round)
        for (row in 0..1) {
            val yOff = (row - 0.5f) * 5.2f * d
            val xShift = row * 3.5f * d
            val w = 18f * d
            workPath.reset()
            workPath.moveTo(center.x - w * 0.5f + xShift, center.y + yOff)
            workPath.quadraticTo(center.x - w * 0.25f + xShift, center.y + yOff - 2.6f * d, center.x + xShift, center.y + yOff)
            workPath.quadraticTo(center.x + w * 0.25f + xShift, center.y + yOff + 2.6f * d, center.x + w * 0.5f + xShift, center.y + yOff)
            drawPath(workPath, color = waveColor, style = stroke)
        }
    }

    private fun DrawScope.drawMiniTree(x: Float, y: Float, r: Float, inkW: Float) {
        drawOval(color = SHADOW, topLeft = Offset(x - r * 0.9f, y + r * 0.55f), size = Size(r * 1.8f, r * 0.65f))
        drawLine(TRUNK, Offset(x, y + r * 0.2f), Offset(x, y + r * 0.9f), strokeWidth = (r * 0.34f).coerceAtLeast(1f), cap = StrokeCap.Round)
        drawCircle(color = TREE_DARK, radius = r, center = Offset(x, y))
        drawCircle(color = TREE_LIGHT, radius = r * 0.78f, center = Offset(x - r * 0.16f, y - r * 0.16f))
        drawCircle(color = INK, radius = r, center = Offset(x, y), style = Stroke(width = inkW * 0.75f))
    }

    private fun DrawScope.drawWhiteTowerArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.25f * u, join = StrokeJoin.Round, cap = StrokeCap.Round)
        // Lush park oval & shadow
        drawOval(color = Color(0xFFA9D88E), topLeft = Offset(c.x - 21f * u, c.y + 4f * u), size = Size(42f * u, 16f * u))
        drawOval(color = SHADOW, topLeft = Offset(c.x - 13f * u, c.y + 8f * u), size = Size(28f * u, 9f * u))
        // Cylindrical stone tower body
        val bw = 20f * u
        val bh = 25f * u
        val left = c.x - bw * 0.5f
        val top = c.y - 14f * u
        drawRoundRect(color = STONE_LIGHT, topLeft = Offset(left, top), size = Size(bw, bh), cornerRadius = CornerRadius(3f * u, 3f * u))
        // Shaded right half for 3D cylindrical volume
        drawRect(color = STONE_MID, topLeft = Offset(c.x + 1f * u, top + 1f * u), size = Size(bw * 0.45f, bh - 2f * u))
        drawRoundRect(color = INK, topLeft = Offset(left, top), size = Size(bw, bh), cornerRadius = CornerRadius(3f * u, 3f * u), style = ink)
        // Top crenellated parapet ring
        val topW = 22f * u
        drawOval(color = STONE_MID, topLeft = Offset(c.x - topW * 0.5f, top - 4.5f * u), size = Size(topW, 8f * u))
        drawOval(color = INK, topLeft = Offset(c.x - topW * 0.5f, top - 4.5f * u), size = Size(topW, 8f * u), style = ink)
        // Turret cap + Greek flag
        drawRect(color = STONE_LIGHT, topLeft = Offset(c.x - 5f * u, top - 8f * u), size = Size(10f * u, 6.5f * u))
        drawRect(color = INK, topLeft = Offset(c.x - 5f * u, top - 8f * u), size = Size(10f * u, 6.5f * u), style = ink)
        drawLine(INK, Offset(c.x, top - 8f * u), Offset(c.x, top - 19f * u), strokeWidth = 1.2f * u)
        // Blue & white Greek flag
        drawRect(color = Color(0xFF1F6FD6), topLeft = Offset(c.x, top - 19f * u), size = Size(9.5f * u, 6f * u))
        drawLine(Color.White, Offset(c.x, top - 17f * u), Offset(c.x + 9.5f * u, top - 17f * u), strokeWidth = 1.1f * u)
        drawLine(Color.White, Offset(c.x, top - 15f * u), Offset(c.x + 9.5f * u, top - 15f * u), strokeWidth = 1.1f * u)
        drawRect(color = INK, topLeft = Offset(c.x, top - 19f * u), size = Size(9.5f * u, 6f * u), style = Stroke(0.75f * u))
        // Tiny arched windows
        for (wx in listOf(-5f, 0f, 5f)) {
            drawRoundRect(color = INK, topLeft = Offset(c.x + wx * u - 1.2f * u, top + 8f * u), size = Size(2.4f * u, 4.2f * u), cornerRadius = CornerRadius(1.2f * u, 1.2f * u))
            drawRoundRect(color = INK, topLeft = Offset(c.x + wx * u - 1.2f * u, top + 16f * u), size = Size(2.4f * u, 4.2f * u), cornerRadius = CornerRadius(1.2f * u, 1.2f * u))
        }
        // Surrounding park trees
        drawMiniTree(c.x - 14f * u, c.y + 8f * u, 4.2f * u, 1.1f * u)
        drawMiniTree(c.x + 14.5f * u, c.y + 7f * u, 4.0f * u, 1.1f * u)
        drawMiniTree(c.x - 7f * u, c.y + 13f * u, 3.6f * u, 1.0f * u)
    }

    private fun DrawScope.drawRotundaArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.2f * u, join = StrokeJoin.Round)
        drawOval(color = SHADOW, topLeft = Offset(c.x - 16f * u, c.y + 7f * u), size = Size(34f * u, 10f * u))
        // Cylindrical Roman brick drum
        val w = 28f * u
        val h = 15f * u
        val left = c.x - w * 0.5f
        val top = c.y - 3f * u
        drawRoundRect(color = STONE_MID, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(5f * u, 5f * u))
        drawRect(color = STONE_DARK, topLeft = Offset(c.x + 2f * u, top + 1f * u), size = Size(w * 0.42f, h - 2f * u))
        drawRoundRect(color = INK, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(5f * u, 5f * u), style = ink)
        // Terracotta stepped dome
        drawOval(color = TERRACOTTA, topLeft = Offset(c.x - 14f * u, top - 7f * u), size = Size(28f * u, 11f * u))
        drawOval(color = INK, topLeft = Offset(c.x - 14f * u, top - 7f * u), size = Size(28f * u, 11f * u), style = ink)
        drawOval(color = TERRACOTTA_DARK, topLeft = Offset(c.x - 10f * u, top - 11f * u), size = Size(20f * u, 9f * u))
        drawOval(color = INK, topLeft = Offset(c.x - 10f * u, top - 11f * u), size = Size(20f * u, 9f * u), style = ink)
        // Arched entrance & windows
        for (ax in listOf(-8f, 0f, 8f)) {
            drawRoundRect(color = INK, topLeft = Offset(c.x + ax * u - 1.8f * u, top + 6f * u), size = Size(3.6f * u, 6.5f * u), cornerRadius = CornerRadius(1.8f * u, 1.8f * u))
        }
    }

    private fun DrawScope.drawKamaraArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.2f * u, join = StrokeJoin.Round)
        drawOval(color = SHADOW, topLeft = Offset(c.x - 19f * u, c.y + 8f * u), size = Size(38f * u, 8f * u))
        // Triumphal arch body with 3 piers & central arch cutout
        val left = c.x - 17f * u
        val top = c.y - 11f * u
        val totalW = 34f * u
        val totalH = 22f * u
        // Upper attic cornice
        drawRect(color = TERRACOTTA, topLeft = Offset(left - 1f * u, top - 2.5f * u), size = Size(totalW + 2f * u, 4.5f * u))
        drawRect(color = INK, topLeft = Offset(left - 1f * u, top - 2.5f * u), size = Size(totalW + 2f * u, 4.5f * u), style = ink)
        // Main piers & arch
        drawRect(color = STONE_MID, topLeft = Offset(left, top + 2f * u), size = Size(totalW, 8.5f * u))
        drawRect(color = STONE_LIGHT, topLeft = Offset(left, top + 10f * u), size = Size(9.5f * u, 12f * u))
        drawRect(color = STONE_LIGHT, topLeft = Offset(c.x + 7.5f * u, top + 10f * u), size = Size(9.5f * u, 12f * u))
        // Central arched opening (sunlit ground showing through)
        drawRoundRect(
            color = Color(0xFFFBF4E7),
            topLeft = Offset(c.x - 6.5f * u, top + 6f * u),
            size = Size(13f * u, 16.5f * u),
            cornerRadius = CornerRadius(6.5f * u, 6.5f * u)
        )
        drawRoundRect(
            color = INK,
            topLeft = Offset(c.x - 6.5f * u, top + 6f * u),
            size = Size(13f * u, 16.5f * u),
            cornerRadius = CornerRadius(6.5f * u, 6.5f * u),
            style = ink
        )
        // Outer ink outline
        drawRect(color = INK, topLeft = Offset(left, top + 2f * u), size = Size(totalW, totalH - 2f * u), style = ink)
        // Sculpted stone frieze lines on piers
        drawLine(INK, Offset(left + 2f * u, top + 14f * u), Offset(left + 7.5f * u, top + 14f * u), 0.9f * u)
        drawLine(INK, Offset(left + 2f * u, top + 18f * u), Offset(left + 7.5f * u, top + 18f * u), 0.9f * u)
        drawLine(INK, Offset(c.x + 9.5f * u, top + 14f * u), Offset(c.x + 15f * u, top + 14f * u), 0.9f * u)
        drawLine(INK, Offset(c.x + 9.5f * u, top + 18f * u), Offset(c.x + 15f * u, top + 18f * u), 0.9f * u)
    }

    private fun DrawScope.drawAgiosDimitriosArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.15f * u, join = StrokeJoin.Round)
        drawOval(color = SHADOW, topLeft = Offset(c.x - 20f * u, c.y + 8f * u), size = Size(40f * u, 8f * u))
        // Main basilica nave wall
        drawRect(color = STONE_MID, topLeft = Offset(c.x - 11f * u, c.y - 4f * u), size = Size(26f * u, 15f * u))
        drawRect(color = INK, topLeft = Offset(c.x - 11f * u, c.y - 4f * u), size = Size(26f * u, 15f * u), style = ink)
        // Pitched terracotta gable roof
        workPath.reset()
        workPath.moveTo(c.x - 13f * u, c.y - 4f * u)
        workPath.lineTo(c.x + 2f * u, c.y - 13f * u)
        workPath.lineTo(c.x + 17f * u, c.y - 4f * u)
        workPath.close()
        drawPath(workPath, color = TERRACOTTA, style = Fill)
        drawPath(workPath, color = INK, style = ink)
        // Left campanile bell tower
        drawRect(color = STONE_LIGHT, topLeft = Offset(c.x - 19f * u, c.y - 14f * u), size = Size(8.5f * u, 25f * u))
        drawRect(color = INK, topLeft = Offset(c.x - 19f * u, c.y - 14f * u), size = Size(8.5f * u, 25f * u), style = ink)
        workPath.reset()
        workPath.moveTo(c.x - 20f * u, c.y - 14f * u)
        workPath.lineTo(c.x - 14.75f * u, c.y - 19f * u)
        workPath.lineTo(c.x - 9.5f * u, c.y - 14f * u)
        workPath.close()
        drawPath(workPath, color = TERRACOTTA_DARK, style = Fill)
        drawPath(workPath, color = INK, style = ink)
        // Arched windows
        for (i in 0..3) {
            val wx = c.x - 7.5f * u + i * 5.8f * u
            drawRoundRect(color = INK, topLeft = Offset(wx, c.y + 1f * u), size = Size(2.8f * u, 5.5f * u), cornerRadius = CornerRadius(1.4f * u, 1.4f * u))
        }
        drawRoundRect(color = INK, topLeft = Offset(c.x - 16.2f * u, c.y - 10f * u), size = Size(3f * u, 5.5f * u), cornerRadius = CornerRadius(1.5f * u, 1.5f * u))
    }

    private fun DrawScope.drawRomanForumArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.1f * u, join = StrokeJoin.Round)
        // Isometric paved marble court
        workPath.reset()
        workPath.moveTo(c.x, c.y - 11f * u)
        workPath.lineTo(c.x + 19f * u, c.y + 1f * u)
        workPath.lineTo(c.x, c.y + 13f * u)
        workPath.lineTo(c.x - 19f * u, c.y + 1f * u)
        workPath.close()
        drawPath(workPath, color = STONE_LIGHT, style = Fill)
        drawPath(workPath, color = INK, style = ink)
        // Stepped odeon arcs inside
        for (step in 1..3) {
            val r = step * 3.2f * u
            drawOval(color = STONE_MID, topLeft = Offset(c.x - r, c.y - r * 0.55f + 2f * u), size = Size(r * 2f, r * 1.1f), style = Stroke(1.1f * u))
        }
        // Classical marble columns along back edge
        for (i in 0..4) {
            val colX = c.x - 11f * u + i * 4.5f * u
            val colY = c.y - 4f * u - (2 - kotlin.math.abs(i - 2)) * 2.2f * u
            drawRect(color = Color(0xFFFFFBF2), topLeft = Offset(colX - 1.3f * u, colY - 11f * u), size = Size(2.6f * u, 11f * u))
            drawRect(color = INK, topLeft = Offset(colX - 1.3f * u, colY - 11f * u), size = Size(2.6f * u, 11f * u), style = Stroke(0.85f * u))
        }
        // Broken entablature bar
        drawLine(INK, Offset(c.x - 12.5f * u, c.y - 16f * u), Offset(c.x + 8.5f * u, c.y - 16f * u), strokeWidth = 2.0f * u, cap = StrokeCap.Round)
    }

    private fun DrawScope.drawByzantineWallsArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.15f * u, join = StrokeJoin.Round)
        // Diagonal fortified stone wall segment
        workPath.reset()
        workPath.moveTo(c.x - 18f * u, c.y - 8f * u)
        workPath.lineTo(c.x + 14f * u, c.y + 4f * u)
        workPath.lineTo(c.x + 14f * u, c.y + 12f * u)
        workPath.lineTo(c.x - 18f * u, c.y)
        workPath.close()
        drawPath(workPath, color = STONE_MID, style = Fill)
        drawPath(workPath, color = INK, style = ink)
        // Left & right crenellated corner towers
        for ((tx, ty) in listOf(-17f to -13f, 11f to -3f)) {
            drawRect(color = STONE_DARK, topLeft = Offset(c.x + tx * u, c.y + ty * u), size = Size(9f * u, 15f * u))
            drawRect(color = INK, topLeft = Offset(c.x + tx * u, c.y + ty * u), size = Size(9f * u, 15f * u), style = ink)
            // Crenellations
            drawRect(color = STONE_LIGHT, topLeft = Offset(c.x + tx * u - 1f * u, c.y + ty * u - 2.5f * u), size = Size(11f * u, 3f * u))
            drawRect(color = INK, topLeft = Offset(c.x + tx * u - 1f * u, c.y + ty * u - 2.5f * u), size = Size(11f * u, 3f * u), style = ink)
        }
    }

    private fun DrawScope.drawHeptapyrgionArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.15f * u, join = StrokeJoin.Round)
        drawOval(color = Color(0xFFB3DC96), topLeft = Offset(c.x - 24f * u, c.y - 4f * u), size = Size(48f * u, 20f * u))
        // Fortress curtain walls
        workPath.reset()
        workPath.moveTo(c.x - 17f * u, c.y - 5f * u)
        workPath.lineTo(c.x + 2f * u, c.y - 12f * u)
        workPath.lineTo(c.x + 18f * u, c.y - 4f * u)
        workPath.lineTo(c.x + 18f * u, c.y + 6f * u)
        workPath.lineTo(c.x + 1f * u, c.y + 12f * u)
        workPath.lineTo(c.x - 17f * u, c.y + 5f * u)
        workPath.close()
        drawPath(workPath, color = STONE_MID, style = Fill)
        drawPath(workPath, color = INK, style = ink)
        // Corner towers
        for ((tx, ty) in listOf(-19f to -10f, -1f to -16f, 14f to -9f, -2f to 2f)) {
            drawRect(color = STONE_LIGHT, topLeft = Offset(c.x + tx * u, c.y + ty * u), size = Size(7f * u, 12f * u))
            drawRect(color = INK, topLeft = Offset(c.x + tx * u, c.y + ty * u), size = Size(7f * u, 12f * u), style = ink)
        }
        drawMiniTree(c.x + 21f * u, c.y + 6f * u, 3.5f * u, 1.0f * u)
    }

    private fun DrawScope.drawAristotelousSquareArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.1f * u, join = StrokeJoin.Round)
        // Sunlit stone plaza with green courtyard
        drawRoundRect(color = Color(0xFFF6E9D2), topLeft = Offset(c.x - 18f * u, c.y - 8f * u), size = Size(36f * u, 20f * u), cornerRadius = CornerRadius(6f * u, 6f * u))
        drawOval(color = Color(0xFFC0E2A4), topLeft = Offset(c.x - 9f * u, c.y - 2f * u), size = Size(18f * u, 11f * u))
        // Twin curved neoclassical arcade wings with terracotta roofs
        for (side in listOf(-1f, 1f)) {
            val wx = if (side < 0f) c.x - 20f * u else c.x + 10f * u
            drawRoundRect(color = STONE_LIGHT, topLeft = Offset(wx, c.y - 10f * u), size = Size(10f * u, 20f * u), cornerRadius = CornerRadius(3f * u, 3f * u))
            drawRoundRect(color = TERRACOTTA, topLeft = Offset(wx + 1.5f * u, c.y - 12f * u), size = Size(7f * u, 18f * u), cornerRadius = CornerRadius(2.5f * u, 2.5f * u))
            drawRoundRect(color = INK, topLeft = Offset(wx, c.y - 10f * u), size = Size(10f * u, 20f * u), cornerRadius = CornerRadius(3f * u, 3f * u), style = ink)
        }
        drawMiniTree(c.x - 4f * u, c.y + 3f * u, 3.0f * u, 0.9f * u)
        drawMiniTree(c.x + 4f * u, c.y + 3f * u, 3.0f * u, 0.9f * u)
    }

    private fun DrawScope.drawUmbrellasArt(c: Offset, scale: Float) {
        val u = density * scale
        val poleStroke = 1.15f * u
        val spots = listOf(
            Triple(-7f, -12f, -3f),
            Triple(0f, -17f, 0f),
            Triple(7f, -11f, 3f),
            Triple(-3f, -6f, -1f),
            Triple(4f, -5f, 2f)
        )
        for ((ox, oy, tilt) in spots) {
            drawLine(METAL_BLUE, Offset(c.x + ox * u * 0.6f, c.y + 10f * u), Offset(c.x + ox * u, c.y + oy * u), poleStroke)
            workPath.reset()
            workPath.moveTo(c.x + (ox - 4.5f) * u, c.y + (oy + 1.5f) * u)
            workPath.quadraticTo(c.x + (ox + tilt * 0.4f) * u, c.y + (oy - 4.2f) * u, c.x + (ox + 4.5f) * u, c.y + (oy + 1.5f) * u)
            drawPath(workPath, color = Color(0xFFD6EBF2), style = Fill)
            drawPath(workPath, color = Color(0xFF4F7A8E), style = Stroke(1.05f * u, cap = StrokeCap.Round))
        }
    }

    private fun DrawScope.drawAlexanderStatueArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.0f * u, join = StrokeJoin.Round)
        // Pedestal
        drawRect(color = STONE_LIGHT, topLeft = Offset(c.x - 7f * u, c.y + 3f * u), size = Size(14f * u, 7f * u))
        drawRect(color = INK, topLeft = Offset(c.x - 7f * u, c.y + 3f * u), size = Size(14f * u, 7f * u), style = ink)
        // Stylized rearing equestrian bronze silhouette
        workPath.reset()
        workPath.moveTo(c.x - 4f * u, c.y + 3f * u)
        workPath.lineTo(c.x - 2f * u, c.y - 4f * u)
        workPath.lineTo(c.x + 5f * u, c.y - 10f * u)
        workPath.lineTo(c.x + 7f * u, c.y - 6f * u)
        workPath.lineTo(c.x + 2f * u, c.y - 1f * u)
        workPath.lineTo(c.x + 4f * u, c.y + 3f * u)
        workPath.close()
        drawPath(workPath, color = BRONZE, style = Fill)
        drawPath(workPath, color = INK, style = ink)
        // Rider torso & head
        drawCircle(color = BRONZE, radius = 2.6f * u, center = Offset(c.x - 0.5f * u, c.y - 10.5f * u))
        drawCircle(color = INK, radius = 2.6f * u, center = Offset(c.x - 0.5f * u, c.y - 10.5f * u), style = Stroke(0.85f * u))
    }

    private fun DrawScope.drawOteTowerArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.1f * u, join = StrokeJoin.Round)
        drawOval(color = SHADOW, topLeft = Offset(c.x - 8f * u, c.y + 8f * u), size = Size(16f * u, 5f * u))
        // Spire needle
        drawLine(INK, Offset(c.x, c.y - 14f * u), Offset(c.x, c.y - 23f * u), strokeWidth = 1.25f * u, cap = StrokeCap.Round)
        // Tapered tower shaft
        workPath.reset()
        workPath.moveTo(c.x - 2.4f * u, c.y - 14f * u)
        workPath.lineTo(c.x + 2.4f * u, c.y - 14f * u)
        workPath.lineTo(c.x + 5.5f * u, c.y + 10f * u)
        workPath.lineTo(c.x - 5.5f * u, c.y + 10f * u)
        workPath.close()
        drawPath(workPath, color = Color(0xFFD5E3E8), style = Fill)
        drawPath(workPath, color = INK, style = ink)
        // Rotating observation pod
        drawRoundRect(color = METAL_BLUE, topLeft = Offset(c.x - 6.5f * u, c.y - 14f * u), size = Size(13f * u, 5.5f * u), cornerRadius = CornerRadius(2.5f * u, 2.5f * u))
        drawRoundRect(color = INK, topLeft = Offset(c.x - 6.5f * u, c.y - 14f * u), size = Size(13f * u, 5.5f * u), cornerRadius = CornerRadius(2.5f * u, 2.5f * u), style = ink)
    }

    private fun DrawScope.drawPortFerryArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.1f * u, join = StrokeJoin.Round)
        // White ferry hull + blue waterline
        workPath.reset()
        workPath.moveTo(c.x - 16f * u, c.y + 2f * u)
        workPath.lineTo(c.x + 17f * u, c.y + 2f * u)
        workPath.lineTo(c.x + 13f * u, c.y + 8f * u)
        workPath.lineTo(c.x - 14f * u, c.y + 8f * u)
        workPath.close()
        drawPath(workPath, color = Color(0xFF426D8C), style = Fill)
        drawPath(workPath, color = INK, style = ink)
        // Cabin deck
        drawRoundRect(color = Color.White, topLeft = Offset(c.x - 11f * u, c.y - 4f * u), size = Size(22f * u, 6.5f * u), cornerRadius = CornerRadius(2f * u, 2f * u))
        drawRoundRect(color = INK, topLeft = Offset(c.x - 11f * u, c.y - 4f * u), size = Size(22f * u, 6.5f * u), cornerRadius = CornerRadius(2f * u, 2f * u), style = ink)
        // Funnel
        drawRect(color = TERRACOTTA, topLeft = Offset(c.x - 4f * u, c.y - 8.5f * u), size = Size(4.5f * u, 4.8f * u))
        drawRect(color = INK, topLeft = Offset(c.x - 4f * u, c.y - 8.5f * u), size = Size(4.5f * u, 4.8f * u), style = ink)
    }

    private fun DrawScope.drawUniversityArt(c: Offset, scale: Float) {
        val u = density * scale
        val ink = Stroke(width = 1.1f * u, join = StrokeJoin.Round)
        drawRect(color = STONE_LIGHT, topLeft = Offset(c.x - 14f * u, c.y - 4f * u), size = Size(28f * u, 13f * u))
        drawRect(color = INK, topLeft = Offset(c.x - 14f * u, c.y - 4f * u), size = Size(28f * u, 13f * u), style = ink)
        // Classical pediment
        workPath.reset()
        workPath.moveTo(c.x - 16f * u, c.y - 4f * u)
        workPath.lineTo(c.x, c.y - 12f * u)
        workPath.lineTo(c.x + 16f * u, c.y - 4f * u)
        workPath.close()
        drawPath(workPath, color = TERRACOTTA, style = Fill)
        drawPath(workPath, color = INK, style = ink)
        for (px in listOf(-9f, -3f, 3f, 9f)) {
            drawLine(INK, Offset(c.x + px * u, c.y - 3f * u), Offset(c.x + px * u, c.y + 8f * u), strokeWidth = 1.2f * u)
        }
    }
}
