package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.RampLeft
import androidx.compose.material.icons.filled.RampRight
import androidx.compose.material.icons.filled.RoundaboutRight
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.ParkingSpot
import com.example.navigation.ComputedRoute
import com.example.navigation.LiveNavigationState
import com.example.navigation.NavGeoMath
import com.example.navigation.NavManeuverType
import com.example.navigation.NavStep
import com.example.navigation.NavTravelMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun maneuverIconFor(type: NavManeuverType): ImageVector = when (type) {
    NavManeuverType.DEPART -> Icons.Default.Navigation
    NavManeuverType.STRAIGHT -> Icons.Default.Straight
    NavManeuverType.SLIGHT_RIGHT -> Icons.Default.TurnSlightRight
    NavManeuverType.RIGHT -> Icons.Default.TurnRight
    NavManeuverType.SHARP_RIGHT -> Icons.Default.TurnSharpRight
    NavManeuverType.SLIGHT_LEFT -> Icons.Default.TurnSlightLeft
    NavManeuverType.LEFT -> Icons.Default.TurnLeft
    NavManeuverType.SHARP_LEFT -> Icons.Default.TurnSharpLeft
    NavManeuverType.UTURN -> Icons.Default.UTurnLeft
    NavManeuverType.ROUNDABOUT -> Icons.Default.RoundaboutRight
    NavManeuverType.MERGE -> Icons.AutoMirrored.Filled.MergeType
    NavManeuverType.RAMP_RIGHT -> Icons.Default.RampRight
    NavManeuverType.RAMP_LEFT -> Icons.Default.RampLeft
    NavManeuverType.ARRIVE -> Icons.Default.Flag
}

/**
 * Floating card shown when the user clicks an entry inside the History Map.
 * Styled to match the History Map's rounded 28dp M3 / OLED card language, offering
 * one-tap In-App Navigation (launching the quickest-route search & confirmation flow).
 */
@Composable
fun HistoryMapSelectedSpotNavCard(
    spot: ParkingSpot,
    distanceFromUserMeters: Double?,
    isGreek: Boolean,
    isDark: Boolean = true,
    isOled: Boolean,
    isFunIcons: Boolean,
    onStartInAppRouteSearch: () -> Unit,
    onOpenWaypointRadar: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isImperial: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    // Match the exact History Map bottom entry sheet palette with NO outline
    val outerColor = when {
        !isDark -> Color(0xFFFBF7F0)
        isOled -> Color(0xFF000000)
        else -> Color(0xFF1A1410)
    }
    val innerColor = when {
        !isDark -> Color(0xFFF4EFE6)
        isOled -> Color(0xFF0C0A08)
        else -> Color(0xFF241C16)
    }
    val iconBoxColor = when {
        !isDark -> Color(0xFFEAE2D6)
        isOled -> Color(0xFF1C1611)
        else -> Color(0xFF332920)
    }
    val tonalBtnBg = when {
        !isDark -> Color(0xFFE8DDD0)
        isOled -> Color(0xFF1C1611)
        else -> Color(0xFF382D24)
    }
    val titleColor = if (!isDark) Color(0xFF1F1914) else Color(0xFFF6EFE8)
    val subtitleColor = if (!isDark) Color(0xFF6B5E52) else Color(0xFFD6CBC0)
    val handleColor = if (!isDark) Color(0xFFB5A899) else Color(0xFF8E8276)

    val displayTitle = remember(spot.address, spot.spotName, spot.latitude, spot.longitude) {
        when {
            spot.address.isNotBlank() &&
                spot.address != "Fetching address..." &&
                spot.address != "Address not found" -> spot.address
            !com.example.ui.i18n.isDefaultSpotName(spot.spotName) -> spot.spotName
            else -> String.format(Locale.US, "%.5f, %.5f", spot.latitude, spot.longitude)
        }
    }
    val timeLabel = remember(spot.timestamp, isGreek) {
        val locale = if (isGreek) Locale("el", "GR") else Locale.US
        SimpleDateFormat("MMM d • HH:mm", locale).format(Date(spot.timestamp))
    }
    val distLabel = remember(distanceFromUserMeters, isGreek, isImperial) {
        distanceFromUserMeters?.let { NavGeoMath.formatNavDistance(it, isGreek, isImperial) }
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = outerColor,
        shadowElevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .testTag("history_map_selected_spot_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(4.5.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(handleColor)
            )

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = innerColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = getSettingsIconContainerShapeForIndex(
                            enabled = isFunIcons,
                            index = 1,
                            defaultCornerDp = 12
                        ),
                        color = iconBoxColor,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = if (distLabel != null) "$timeLabel • $distLabel" else timeLabel
                        Text(
                            text = meta,
                            fontSize = 12.sp,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("history_map_selected_spot_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isGreek) "Κλείσιμο" else "Dismiss",
                            tint = subtitleColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenWaypointRadar,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tonalBtnBg,
                        contentColor = titleColor
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .heightIn(min = 48.dp)
                        .testTag("history_map_selected_waypoint_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.NearMe,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isGreek) "Πυξίδα" else "Radar",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onStartInAppRouteSearch,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 48.dp)
                        .testTag("history_map_find_quickest_route_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Navigation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = if (isGreek) "Πλοήγηση εδώ" else "Navigate Here",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Compact sleek Material 3 Expressive Liquid Glass status pill displayed at top while route search runs.
 */
@Composable
fun RouteSearchingStatusPill(
    isGreek: Boolean,
    isOled: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = true
) {
    val palette = rememberExpressiveNavPalette(isDark = isDark, isOled = isOled)
    val glassHost = LocalExpressiveLiquidGlassHost.current
    val hasLiveGlass = glassHost?.isEnabled == true && glassHost.mapGraphicsLayer != null
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = if (hasLiveGlass) Color.Transparent else palette.tonalGlassContainer,
        shadowElevation = if (hasLiveGlass) 0.dp else 8.dp,
        border = if (hasLiveGlass) null else BorderStroke(1.dp, palette.glassRimBrush),
        modifier = modifier
            .statusBarsPadding()
            .widthIn(max = 520.dp)
            .testTag("route_searching_pill")
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (hasLiveGlass) {
                ExpressiveLiquidGlassBackdrop(
                    glassHost = glassHost,
                    topStart = 28.dp,
                    topEnd = 28.dp,
                    bottomEnd = 28.dp,
                    bottomStart = 28.dp,
                    glassTint = palette.tonalGlassContainer,
                    fallbackColor = palette.tonalGlassContainer,
                    borderBrush = palette.glassRimBrush,
                    liveTintAlpha = 0.34f
                )
            }
            Row(
                modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    strokeWidth = 2.6.dp,
                    color = palette.tonalGlassContent,
                    trackColor = palette.tonalGlassContent.copy(alpha = 0.22f),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isGreek) "Εύρεση ταχύτερης διαδρομής..." else "Finding quickest route...",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.tonalGlassContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("route_searching_cancel_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = if (isGreek) "Ακύρωση" else "Cancel",
                        tint = palette.tonalGlassContent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Confirmation bottom sheet styled directly after the History Map entry sheet (no outline,
 * matching warm/AMOLED surface palette, divider, and entry card geometry) with no green
 * "Quickest Route" header and filled color-segmented Car/Walking buttons matching the Edit
 * menu floor selector (completely rounded outer corners, gently rounded inner corners).
 */
@Composable
fun RouteConfirmationSheetCard(
    route: ComputedRoute,
    travelMode: NavTravelMode,
    isGreek: Boolean,
    isDark: Boolean = true,
    isOled: Boolean,
    isFunIcons: Boolean = false,
    onSelectTravelMode: (NavTravelMode) -> Unit,
    onCancel: () -> Unit,
    onConfirmStart: () -> Unit,
    modifier: Modifier = Modifier,
    isImperial: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    // Exact History Map entry sheet palette — zero border/outline
    val sheetBgColor = when {
        !isDark -> Color(0xFFFBF7F0)
        isOled -> Color(0xFF000000)
        else -> Color(0xFF1A1410)
    }
    val sheetDividerColor = when {
        !isDark -> Color(0xFFE4DDD3)
        isOled -> Color(0xFF1F1B17)
        else -> Color(0xFF332A22)
    }
    val sheetTitleColor = if (!isDark) Color(0xFF1F1914) else Color(0xFFF6EFE8)
    val sheetSubtitleColor = if (!isDark) Color(0xFF6B5E52) else Color(0xFFD6CBC0)
    val sheetHandleColor = if (!isDark) Color(0xFFB5A899) else Color(0xFF8E8276)
    val entryCardBg = when {
        !isDark -> Color(0xFFF4EFE6)
        isOled -> Color(0xFF0C0A08)
        else -> Color(0xFF241C16)
    }
    val iconBoxBg = when {
        !isDark -> Color(0xFFEAE2D6)
        isOled -> Color(0xFF1C1611)
        else -> Color(0xFF332920)
    }
    val tonalBtnBg = when {
        !isDark -> Color(0xFFE8DDD0)
        isOled -> Color(0xFF1C1611)
        else -> Color(0xFF382D24)
    }

    // Tick once every 30s so arrival clock stays current if the user lingers on the preview sheet
    var minuteTick by remember { mutableLongStateOf(System.currentTimeMillis() / 30_000L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            minuteTick = System.currentTimeMillis() / 30_000L
        }
    }

    val etaLabel = remember(route.totalDurationSeconds, isGreek) {
        NavGeoMath.formatNavDuration(route.totalDurationSeconds, isGreek)
    }
    val distLabel = remember(route.totalDistanceMeters, isGreek, isImperial) {
        NavGeoMath.formatNavDistance(route.totalDistanceMeters, isGreek, isImperial)
    }
    val arrivalClock = remember(route.totalDurationSeconds, isGreek, minuteTick) {
        NavGeoMath.formatArrivalClock(route.totalDurationSeconds, isGreek)
    }

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = sheetBgColor,
        shadowElevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .testTag("route_confirmation_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Drag handle pill matching History Map entry sheet
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(4.5.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(sheetHandleColor)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Destination + Segmented Car / Walking Mode Switcher (no green "Quickest Route" text!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = getSettingsIconContainerShapeForIndex(
                        enabled = isFunIcons,
                        index = 1,
                        defaultCornerDp = 14
                    ),
                    color = iconBoxBg,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = route.destinationTitle,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = sheetTitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = if (route.isOfflineFallback) {
                        if (isGreek) "Εκτός σύνδεσης • Ακολουθήστε πινακίδες" else "Offline • Follow road signs"
                    } else if (travelMode == NavTravelMode.WALKING) {
                        if (isGreek) "Περπάτημα • Άφιξη στις $arrivalClock" else "Walking • Arrive $arrivalClock"
                    } else {
                        if (isGreek) "Οδήγηση • Άφιξη στις $arrivalClock" else "Driving • Arrive $arrivalClock"
                    }
                    Text(
                        text = subtitle,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = sheetSubtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Segmented Car & Walking Buttons: fluid sibling-squeeze & Liquid Glass morphing
                val modeGroupPress = rememberExpressiveGroupPressState()
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TravelModeSegmentButton(
                        icon = Icons.Default.DirectionsCar,
                        contentDesc = if (isGreek) "Οδήγηση" else "Drive",
                        selected = travelMode == NavTravelMode.DRIVING,
                        topStart = 24.dp,
                        bottomStart = 24.dp,
                        topEnd = 8.dp,
                        bottomEnd = 8.dp,
                        groupPressedIndexState = modeGroupPress,
                        groupIndex = 0,
                        onClick = { onSelectTravelMode(NavTravelMode.DRIVING) },
                        testTag = "route_mode_drive_btn"
                    )
                    TravelModeSegmentButton(
                        icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                        contentDesc = if (isGreek) "Περπάτημα" else "Walk",
                        selected = travelMode == NavTravelMode.WALKING,
                        topStart = 8.dp,
                        bottomStart = 8.dp,
                        topEnd = 24.dp,
                        bottomEnd = 24.dp,
                        groupPressedIndexState = modeGroupPress,
                        groupIndex = 1,
                        onClick = { onSelectTravelMode(NavTravelMode.WALKING) },
                        testTag = "route_mode_walk_btn"
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            HorizontalDivider(
                color = sheetDividerColor,
                thickness = 1.dp,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Inner Route Summary Card styled identically to History Map entry cards
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = entryCardBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = etaLabel,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isGreek) "Άφιξη στις $arrivalClock" else "Arrive $arrivalClock",
                                fontSize = 12.5.sp,
                                color = sheetSubtitleColor,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = tonalBtnBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.AltRoute,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = distLabel,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = sheetTitleColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Bottom Action Row matching the History Map entry card (no borders, filled tonal + primary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onCancel,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tonalBtnBg,
                            contentColor = sheetTitleColor
                        ),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 50.dp)
                            .testTag("route_confirm_cancel_btn")
                    ) {
                        Text(
                            text = if (isGreek) "Ακύρωση" else "Cancel",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = onConfirmStart,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 50.dp)
                            .testTag("route_confirm_start_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Navigation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isGreek) "Έναρξη" else "Start",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TravelModeSegmentButton(
    icon: ImageVector,
    contentDesc: String,
    selected: Boolean,
    topStart: androidx.compose.ui.unit.Dp,
    bottomStart: androidx.compose.ui.unit.Dp,
    topEnd: androidx.compose.ui.unit.Dp,
    bottomEnd: androidx.compose.ui.unit.Dp,
    groupPressedIndexState: androidx.compose.runtime.MutableIntState,
    groupIndex: Int,
    onClick: () -> Unit,
    testTag: String
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(isPressed) {
        if (isPressed) {
            groupPressedIndexState.intValue = groupIndex
        } else if (groupPressedIndexState.intValue == groupIndex) {
            groupPressedIndexState.intValue = -1
        }
    }
    val activeIdx = groupPressedIndexState.intValue
    val siblingPressed = activeIdx >= 0 && activeIdx != groupIndex
    val siblingDir = if (siblingPressed) (if (groupIndex < activeIdx) -1f else 1f) else 0f

    val ts by animateDpAsState(if (isPressed) 11.dp else topStart, spring(0.56f, 380f), label = "tms_ts")
    val bs by animateDpAsState(if (isPressed) 11.dp else bottomStart, spring(0.56f, 380f), label = "tms_bs")
    val te by animateDpAsState(if (isPressed) 11.dp else topEnd, spring(0.56f, 380f), label = "tms_te")
    val be by animateDpAsState(if (isPressed) 11.dp else bottomEnd, spring(0.56f, 380f), label = "tms_be")

    val scaleXAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.09f
            siblingPressed -> 0.92f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 360f),
        label = "travel_mode_seg_sx"
    )
    val scaleYAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.05f
            siblingPressed -> 0.97f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 360f),
        label = "travel_mode_seg_sy"
    )
    val density = LocalDensity.current
    val pushShiftPx by animateFloatAsState(
        targetValue = with(density) { siblingDir * 3.dp.toPx() },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
        label = "travel_mode_seg_push"
    )
    val containerColor = animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.primaryContainer,
        animationSpec = tween(durationMillis = 160),
        label = "travel_mode_seg_bg"
    ).value
    val contentColor = animateColorAsState(
        targetValue = if (selected) colorScheme.onPrimary else colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
        animationSpec = tween(durationMillis = 160),
        label = "travel_mode_seg_icon"
    ).value

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(topStart = ts, bottomStart = bs, topEnd = te, bottomEnd = be),
        color = containerColor,
        modifier = Modifier
            .size(width = 52.dp, height = 48.dp)
            .graphicsLayer {
                scaleX = scaleXAnim
                scaleY = scaleYAnim
                translationX = pushShiftPx
            }
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Material 3 Expressive Liquid Glass Top Turn-by-Turn Maneuver Banner with horizontal
 * liquid-mitosis split reveal for its connected "Then" chip.
 */
@Composable
fun ActiveNavigationTopBanner(
    route: ComputedRoute,
    liveState: LiveNavigationState,
    isGreek: Boolean,
    isOled: Boolean,
    modifier: Modifier = Modifier,
    isImperial: Boolean = false,
    isDark: Boolean = true
) {
    val activeStep = route.steps.getOrNull(liveState.currentStepIndex) ?: route.steps.lastOrNull()
    val nextStep = route.steps.getOrNull(liveState.currentStepIndex + 1)
    val palette = rememberExpressiveNavPalette(isDark = isDark, isOled = isOled)
    val colorScheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val glassHost = LocalExpressiveLiquidGlassHost.current
    val hasLiveGlass = glassHost?.isEnabled == true && glassHost.mapGraphicsLayer != null

    val bannerBg = if (liveState.hasArrived) {
        colorScheme.primary.copy(alpha = 0.88f)
    } else {
        palette.bannerContainer
    }
    val bannerFg = if (liveState.hasArrived) {
        colorScheme.onPrimary
    } else {
        palette.bannerContent
    }
    val badgeBg = if (liveState.hasArrived) {
        colorScheme.onPrimary.copy(alpha = 0.22f)
    } else {
        palette.bannerBadgeContainer
    }

    val thenSplitAnim = remember { Animatable(0f) }
    LaunchedEffect(nextStep?.instruction, nextStep?.streetName) {
        if (nextStep != null) {
            thenSplitAnim.snapTo(0f)
            delay(120L)
            thenSplitAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.60f,
                    stiffness = 140f
                )
            )
        }
    }
    val thenBridgeOut = remember { Path() }
    val thenBridgeTop = remember { Path() }
    val thenBridgeBot = remember { Path() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = if (hasLiveGlass) Color.Transparent else bannerBg,
            shadowElevation = if (hasLiveGlass) 0.dp else 10.dp,
            border = if (hasLiveGlass) null else BorderStroke(1.dp, palette.glassRimBrush),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_nav_maneuver_banner")
        ) {
            Box(contentAlignment = Alignment.CenterStart) {
                if (hasLiveGlass) {
                    ExpressiveLiquidGlassBackdrop(
                        glassHost = glassHost,
                        topStart = 28.dp,
                        topEnd = 28.dp,
                        bottomEnd = 28.dp,
                        bottomStart = 28.dp,
                        glassTint = bannerBg,
                        fallbackColor = bannerBg,
                        borderBrush = palette.glassRimBrush,
                        liveTintAlpha = 0.42f
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Material 3 Expressive squircle maneuver vessel
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = badgeBg,
                        border = BorderStroke(1.dp, palette.glassRimBrush),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (liveState.hasArrived) {
                                    Icons.Default.CheckCircle
                                } else {
                                    maneuverIconFor(activeStep?.maneuverType ?: NavManeuverType.STRAIGHT)
                                },
                                contentDescription = null,
                                tint = bannerFg,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        if (liveState.isRerouting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.4.dp,
                                    color = bannerFg,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = if (isGreek) "Επαναϋπολογισμός..." else "Rerouting...",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = bannerFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (liveState.hasArrived) {
                            Text(
                                text = if (isGreek) "Φτάσατε!" else "You've Arrived!",
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = bannerFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = route.destinationTitle,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = bannerFg.copy(alpha = 0.86f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = NavGeoMath.formatNavDistance(liveState.distanceToNextTurnMeters, isGreek, isImperial),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = bannerFg,
                                letterSpacing = (-0.4).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeStep?.instruction ?: route.destinationTitle,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = bannerFg.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Secondary "Then..." connected Liquid Glass split chip with true AGSL metaball mitosis reveal
        if (!liveState.hasArrived && !liveState.isRerouting && nextStep != null) {
            Spacer(modifier = Modifier.height(6.dp))
            val splitP = thenSplitAnim.value.coerceIn(0f, 1.15f)
            val splitClamped = splitP.coerceIn(0f, 1f)
            val hasStreet = nextStep.streetName.isNotBlank()
            val streetPullPx = with(density) { (1f - splitClamped) * 32.dp.toPx() }
            var chipBoxSize by remember { mutableStateOf(IntSize.Zero) }
            val metaballActive = hasStreet && splitClamped < 0.96f
            val metaballAlpha = if (!metaballActive) 0f else (1f - ((splitClamped - 0.76f) / 0.20f).coerceIn(0f, 1f))
            val individualGlassAlpha = if (!hasStreet || !hasLiveGlass || splitClamped >= 0.96f) {
                1f
            } else {
                ((splitClamped - 0.70f) / 0.24f).coerceIn(0f, 1f)
            }

            Box(
                modifier = Modifier
                    .onSizeChanged { chipBoxSize = it }
                    .testTag("active_nav_then_chip")
            ) {
                if (metaballActive && hasLiveGlass && chipBoxSize.width > 0 && chipBoxSize.height > 0) {
                    val wPx = chipBoxSize.width.toFloat()
                    val hPx = chipBoxSize.height.toFloat()
                    val cy = hPx * 0.5f
                    val halfH = hPx * 0.5f
                    val leftHalfW = with(density) { 44.dp.toPx() }.coerceAtMost(wPx * 0.36f)
                    val rightHalfW = ((wPx - leftHalfW * 2f) * 0.5f).coerceAtLeast(with(density) { 28.dp.toPx() })
                    val leftCx = leftHalfW
                    val settledRightCx = wPx - rightHalfW
                    val mergedRightCx = (leftCx + with(density) { 12.dp.toPx() }).coerceAtMost(settledRightCx)
                    val curRightCx = mergedRightCx + (settledRightCx - mergedRightCx) * splitClamped
                    val smoothK = with(density) { 26.dp.toPx() } * (1f - splitClamped).toDouble().pow(0.85).toFloat()

                    ExpressiveMetaballLiquidGlass(
                        glassHost = glassHost,
                        glassTint = palette.tonalGlassContainer,
                        liveTintAlpha = 0.42f,
                        smoothK = smoothK,
                        c0x = leftCx, c0y = cy, hw0 = leftHalfW, hh0 = halfH, r0 = halfH,
                        c1x = curRightCx, c1y = cy, hw1 = rightHalfW, hh1 = halfH, r1 = halfH,
                        layerAlpha = metaballAlpha
                    )
                } else if (hasStreet && splitClamped > 0.02f && splitClamped < 0.92f) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val h = size.height
                        val r = h * 0.45f
                        val leftAnchorX = size.width * 0.34f
                        val rightAnchorX = (leftAnchorX + 26.dp.toPx() * splitClamped).coerceAtMost(size.width - r)
                        drawHorizontalLiquidSplitBridge(
                            leftCenter = Offset(leftAnchorX, h * 0.5f),
                            leftRadius = r,
                            rightCenter = Offset(rightAnchorX, h * 0.5f),
                            rightRadius = r,
                            tintColor = palette.tonalGlassContainer,
                            isDark = isDark,
                            strength = (1f - splitClamped).coerceIn(0f, 1f),
                            outPath = thenBridgeOut,
                            topEdgePath = thenBridgeTop,
                            botEdgePath = thenBridgeBot
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val leftEndR = if (hasStreet) 6.dp else 20.dp
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 20.dp,
                            bottomStart = 20.dp,
                            topEnd = leftEndR,
                            bottomEnd = leftEndR
                        ),
                        color = if (hasLiveGlass) Color.Transparent else palette.bannerSubContainer,
                        border = if (hasLiveGlass) null else BorderStroke(1.dp, palette.glassRimBrush),
                        shadowElevation = if (hasLiveGlass) 0.dp else 6.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (hasLiveGlass && individualGlassAlpha > 0.01f) {
                                ExpressiveLiquidGlassBackdrop(
                                    glassHost = glassHost,
                                    topStart = 20.dp,
                                    topEnd = leftEndR,
                                    bottomEnd = leftEndR,
                                    bottomStart = 20.dp,
                                    glassTint = palette.bannerSubContainer,
                                    fallbackColor = palette.bannerSubContainer,
                                    borderBrush = palette.glassRimBrush,
                                    liveTintAlpha = 0.42f,
                                    layerAlpha = individualGlassAlpha
                                )
                            }
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isGreek) "Έπειτα" else "Then",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.tonalGlassDeepContent.copy(alpha = 0.85f)
                                )
                                Icon(
                                    imageVector = maneuverIconFor(nextStep.maneuverType),
                                    contentDescription = null,
                                    tint = palette.tonalGlassDeepContent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    if (hasStreet) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 6.dp,
                                bottomStart = 6.dp,
                                topEnd = 20.dp,
                                bottomEnd = 20.dp
                            ),
                            color = if (hasLiveGlass) Color.Transparent else palette.tonalGlassContainer,
                            border = if (hasLiveGlass) null else BorderStroke(1.dp, palette.glassRimBrush),
                            shadowElevation = if (hasLiveGlass) 0.dp else 6.dp,
                            modifier = Modifier.graphicsLayer {
                                translationX = -streetPullPx
                                alpha = splitP.coerceIn(0f, 1f)
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (hasLiveGlass && individualGlassAlpha > 0.01f) {
                                    ExpressiveLiquidGlassBackdrop(
                                        glassHost = glassHost,
                                        topStart = 6.dp,
                                        topEnd = 20.dp,
                                        bottomEnd = 20.dp,
                                        bottomStart = 6.dp,
                                        glassTint = palette.tonalGlassContainer,
                                        fallbackColor = palette.tonalGlassContainer,
                                        borderBrush = palette.glassRimBrush,
                                        liveTintAlpha = 0.42f,
                                        layerAlpha = individualGlassAlpha
                                    )
                                }
                                Text(
                                    text = nextStep.streetName,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.tonalGlassContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                        .widthIn(max = 190.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Right-side Material 3 Expressive Expanding Liquid Glass FAB Speed-Dial Menu matching frames
 * 00:07–00:12 of the video:
 * - Collapsed (`00:07`, `00:12`): `58.dp` frosted squircle (`+`).
 * - Expanding / Collapsing (`00:07`→`00:09`, `00:11`→`00:12`): a unified 4-shape AGSL Liquid
 *   Glass metaball seamlessly extrudes/melts all 3 wide pills (`182.dp x 52.dp`, `5.dp` gap)
 *   straight out of / back into the FAB with zero opaque flash!
 * - Settled (`00:09`–`00:10`): 3 frosted Liquid Glass capsule pills that morph to `12.dp` rounded
 *   rectangles on press above the `52.dp` darker frosted circular `X` FAB (`13.dp` press squircle).
 */
@Composable
fun ActiveNavigationSideControls(
    isVoiceMuted: Boolean,
    isOverviewMode: Boolean,
    isGreek: Boolean,
    isOled: Boolean,
    onToggleVoiceMute: () -> Unit,
    onToggleOverview: () -> Unit,
    onEnterOledMode: () -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = true,
    menuExpanded: Boolean? = null,
    onMenuExpandedChange: ((Boolean) -> Unit)? = null
) {
    val palette = rememberExpressiveNavPalette(isDark = isDark, isOled = isOled)
    val density = LocalDensity.current
    val glassHost = LocalExpressiveLiquidGlassHost.current
    val hasLiveGlass = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        glassHost?.isEnabled == true &&
        glassHost.mapGraphicsLayer != null

    var internalMenuExpanded by remember { mutableStateOf(false) }
    val isMenuExpanded = menuExpanded ?: internalMenuExpanded
    val setMenuExpanded: (Boolean) -> Unit = { next ->
        if (onMenuExpandedChange != null) onMenuExpandedChange(next) else internalMenuExpanded = next
    }
    val menuGroupPress = rememberExpressiveGroupPressState()

    // Staggered elastic spring animatables: pBot emerges first (closest to FAB), then pMid, then pTop
    val pBotAnim = remember { Animatable(if (menuExpanded == true) 1f else 0f) }
    val pMidAnim = remember { Animatable(if (menuExpanded == true) 1f else 0f) }
    val pTopAnim = remember { Animatable(if (menuExpanded == true) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (menuExpanded == null) {
            delay(180L)
            internalMenuExpanded = true
        }
    }

    LaunchedEffect(isMenuExpanded) {
        if (isMenuExpanded) {
            launch {
                pBotAnim.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 200f))
            }
            launch {
                delay(55L)
                pMidAnim.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 200f))
            }
            launch {
                delay(110L)
                pTopAnim.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 200f))
            }
        } else {
            launch {
                pTopAnim.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = 310f))
            }
            launch {
                delay(45L)
                pMidAnim.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = 310f))
            }
            launch {
                delay(90L)
                pBotAnim.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = 310f))
            }
        }
    }

    val pTop = pTopAnim.value
    val pMid = pMidAnim.value
    val pBot = pBotAnim.value
    val cTop = pTop.coerceIn(0f, 1f)
    val cMid = pMid.coerceIn(0f, 1f)
    val cBot = pBot.coerceIn(0f, 1f)
    val maxP = max(cTop, max(cMid, cBot))
    val minP = min(cTop, min(cMid, cBot))

    val showPills = isMenuExpanded || maxP > 0.005f
    var menuBoxSize by remember { mutableStateOf(IntSize.Zero) }
    val defaultPillW = with(density) { 182.dp.toPx() }
    var pill0WidthPx by remember { mutableStateOf(defaultPillW) }
    var pill1WidthPx by remember { mutableStateOf(defaultPillW) }
    var pill2WidthPx by remember { mutableStateOf(defaultPillW) }

    val metaballActive = hasLiveGlass && showPills && maxP > 0.01f && minP < 0.96f
    val metaballAlpha = if (!metaballActive) {
        0f
    } else {
        val settleFade = 1f - ((minP - 0.74f) / 0.22f).coerceIn(0f, 1f)
        val startRamp = (maxP / 0.07f).coerceIn(0f, 1f)
        (settleFade * startRamp).coerceIn(0f, 1f)
    }
    val fabBackdropAlpha = if (!hasLiveGlass) 1f else (1f - metaballAlpha).coerceIn(0f, 1f)
    val pillBackdropAlpha = if (!hasLiveGlass || minP >= 0.96f) {
        1f
    } else {
        ((minP - 0.72f) / 0.24f).coerceIn(0f, 1f)
    }

    val fabBoxPx = with(density) { 58.dp.toPx() }
    val pillHPx = with(density) { 52.dp.toPx() }
    val pillGapPx = with(density) { 5.dp.toPx() }
    val stackToFabGapPx = with(density) { 10.dp.toPx() }

    val distBotToFab = stackToFabGapPx + pillHPx * 0.5f + fabBoxPx * 0.5f
    val distMidToFab = distBotToFab + pillHPx + pillGapPx
    val distTopToFab = distMidToFab + pillHPx + pillGapPx

    Box(
        modifier = modifier.onSizeChanged { menuBoxSize = it },
        contentAlignment = Alignment.BottomEnd
    ) {
        // Unified 4-shape AGSL Liquid Glass Metaball during vertical speed-dial emergence/collapse (00:07–00:12)
        if (metaballActive && menuBoxSize.width > 0 && menuBoxSize.height > 0) {
            val wPx = menuBoxSize.width.toFloat()
            val hPx = menuBoxSize.height.toFloat()
            val fabCx = wPx - fabBoxPx * 0.5f
            val fabCy = hPx - fabBoxPx * 0.5f
            val fabHalf = with(density) { (29f - 3f * cBot).dp.toPx() }
            val fabRad = with(density) { (18f + 8f * cBot).dp.toPx() }

            val settledY2 = fabCy - distBotToFab
            val settledY1 = fabCy - distMidToFab
            val settledY0 = fabCy - distTopToFab

            val minSx2 = (fabBoxPx / pill2WidthPx.coerceAtLeast(fabBoxPx)).coerceIn(0.28f, 1f)
            val minSx1 = (fabBoxPx / pill1WidthPx.coerceAtLeast(fabBoxPx)).coerceIn(0.28f, 1f)
            val minSx0 = (fabBoxPx / pill0WidthPx.coerceAtLeast(fabBoxPx)).coerceIn(0.28f, 1f)

            val sx2 = (minSx2 + (1f - minSx2) * pBot).coerceAtLeast(0.20f)
            val sx1 = (minSx1 + (1f - minSx1) * pMid).coerceAtLeast(0.20f)
            val sx0 = (minSx0 + (1f - minSx0) * pTop).coerceAtLeast(0.20f)

            val sy2 = (0.86f + 0.14f * pBot).coerceAtLeast(0.20f)
            val sy1 = (0.86f + 0.14f * pMid).coerceAtLeast(0.20f)
            val sy0 = (0.86f + 0.14f * pTop).coerceAtLeast(0.20f)

            val hw2 = (pill2WidthPx * sx2 * 0.5f).coerceAtLeast(fabHalf * 0.8f)
            val hw1 = (pill1WidthPx * sx1 * 0.5f).coerceAtLeast(fabHalf * 0.8f)
            val hw0 = (pill0WidthPx * sx0 * 0.5f).coerceAtLeast(fabHalf * 0.8f)

            val hh2 = (pillHPx * sy2 * 0.5f).coerceAtLeast(10f)
            val hh1 = (pillHPx * sy1 * 0.5f).coerceAtLeast(10f)
            val hh0 = (pillHPx * sy0 * 0.5f).coerceAtLeast(10f)

            val cy2 = settledY2 + (1f - pBot) * distBotToFab
            val cy1 = settledY1 + (1f - pMid) * distMidToFab
            val cy0 = settledY0 + (1f - pTop) * distTopToFab

            val cx2 = wPx - hw2
            val cx1 = wPx - hw1
            val cx0 = wPx - hw0

            val smoothK = with(density) { 26.dp.toPx() } * (1f - minP).toDouble().pow(0.85).toFloat()

            ExpressiveMetaballLiquidGlass(
                glassHost = glassHost,
                glassTint = palette.tonalGlassContainer,
                liveTintAlpha = 0.44f,
                smoothK = smoothK,
                c0x = fabCx, c0y = fabCy, hw0 = fabHalf, hh0 = fabHalf, r0 = fabRad,
                c1x = cx2, c1y = cy2, hw1 = if (cBot > 0.01f) hw2 else 0f, hh1 = if (cBot > 0.01f) hh2 else 0f, r1 = hh2,
                c2x = cx1, c2y = cy1, hw2 = if (cMid > 0.01f) hw1 else 0f, hh2 = if (cMid > 0.01f) hh1 else 0f, r2 = hh1,
                c3x = cx0, c3y = cy0, hw3 = if (cTop > 0.01f) hw0 else 0f, hh3 = if (cTop > 0.01f) hh0 else 0f, r3 = hh0,
                layerAlpha = metaballAlpha
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End
        ) {
            if (showPills) {
                // Uniform wide frosted Liquid Glass pills (`5.dp` tight gap matching frames 00:08–00:10)
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    val minSx0 = (fabBoxPx / pill0WidthPx.coerceAtLeast(fabBoxPx)).coerceIn(0.28f, 1f)
                    ExpressiveTonalPillButton(
                        icon = Icons.Default.Contrast,
                        label = if (isGreek) "Εξοικονόμηση" else "Power Saving",
                        onClick = onEnterOledMode,
                        containerColor = palette.tonalGlassContainer,
                        contentColor = palette.tonalGlassContent,
                        borderBrush = palette.glassRimBrush,
                        isSelected = false,
                        minWidth = 182.dp,
                        height = 52.dp,
                        liveTintAlpha = 0.44f,
                        backdropAlpha = pillBackdropAlpha,
                        groupPressedIndexState = menuGroupPress,
                        groupIndex = 0,
                        testTag = "active_nav_oled_mode_btn",
                        modifier = Modifier
                            .onSizeChanged { if (it.width > 0) pill0WidthPx = it.width.toFloat() }
                            .graphicsLayer {
                                translationY = (1f - pTop) * distTopToFab
                                scaleX = (minSx0 + (1f - minSx0) * pTop).coerceAtLeast(0.20f)
                                scaleY = (0.86f + 0.14f * pTop).coerceAtLeast(0.20f)
                                transformOrigin = TransformOrigin(1f, 0.5f)
                                alpha = if (hasLiveGlass) {
                                    ((cTop - 0.16f) / 0.52f).coerceIn(0f, 1f)
                                } else {
                                    cTop
                                }
                            }
                    )

                    val minSx1 = (fabBoxPx / pill1WidthPx.coerceAtLeast(fabBoxPx)).coerceIn(0.28f, 1f)
                    ExpressiveTonalPillButton(
                        icon = if (isOverviewMode) Icons.Default.MyLocation else Icons.Default.Explore,
                        label = if (isOverviewMode) {
                            if (isGreek) "Εστίαση" else "Follow"
                        } else {
                            if (isGreek) "Επισκόπηση" else "Overview"
                        },
                        onClick = onToggleOverview,
                        containerColor = if (isOverviewMode) palette.tonalGlassSelectedContainer else palette.tonalGlassContainer,
                        contentColor = if (isOverviewMode) palette.tonalGlassSelectedContent else palette.tonalGlassContent,
                        borderBrush = if (isOverviewMode) palette.glassSelectedRimBrush else palette.glassRimBrush,
                        isSelected = isOverviewMode,
                        minWidth = 182.dp,
                        height = 52.dp,
                        liveTintAlpha = 0.44f,
                        backdropAlpha = pillBackdropAlpha,
                        groupPressedIndexState = menuGroupPress,
                        groupIndex = 1,
                        testTag = "active_nav_overview_btn",
                        modifier = Modifier
                            .onSizeChanged { if (it.width > 0) pill1WidthPx = it.width.toFloat() }
                            .graphicsLayer {
                                translationY = (1f - pMid) * distMidToFab
                                scaleX = (minSx1 + (1f - minSx1) * pMid).coerceAtLeast(0.20f)
                                scaleY = (0.86f + 0.14f * pMid).coerceAtLeast(0.20f)
                                transformOrigin = TransformOrigin(1f, 0.5f)
                                alpha = if (hasLiveGlass) {
                                    ((cMid - 0.16f) / 0.52f).coerceIn(0f, 1f)
                                } else {
                                    cMid
                                }
                            }
                    )

                    val minSx2 = (fabBoxPx / pill2WidthPx.coerceAtLeast(fabBoxPx)).coerceIn(0.28f, 1f)
                    ExpressiveTonalPillButton(
                        icon = if (isVoiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        label = if (isVoiceMuted) {
                            if (isGreek) "Σίγαση" else "Muted"
                        } else {
                            if (isGreek) "Φωνή" else "Voice On"
                        },
                        onClick = onToggleVoiceMute,
                        containerColor = if (!isVoiceMuted) palette.tonalGlassDeepContainer else palette.tonalGlassContainer,
                        contentColor = if (!isVoiceMuted) palette.tonalGlassDeepContent else palette.tonalGlassContent,
                        borderBrush = palette.glassRimBrush,
                        isSelected = !isVoiceMuted,
                        minWidth = 182.dp,
                        height = 52.dp,
                        liveTintAlpha = 0.44f,
                        backdropAlpha = pillBackdropAlpha,
                        groupPressedIndexState = menuGroupPress,
                        groupIndex = 2,
                        testTag = "active_nav_mute_btn",
                        modifier = Modifier
                            .onSizeChanged { if (it.width > 0) pill2WidthPx = it.width.toFloat() }
                            .graphicsLayer {
                                translationY = (1f - pBot) * distBotToFab
                                scaleX = (minSx2 + (1f - minSx2) * pBot).coerceAtLeast(0.20f)
                                scaleY = (0.86f + 0.14f * pBot).coerceAtLeast(0.20f)
                                transformOrigin = TransformOrigin(1f, 0.5f)
                                alpha = if (hasLiveGlass) {
                                    ((cBot - 0.16f) / 0.52f).coerceIn(0f, 1f)
                                } else {
                                    cBot
                                }
                            }
                    )
                }
            }

            // Morphing Material 3 Expressive Liquid Glass FAB Trigger: 58dp Squircle <-> 52dp Circle X
            ExpressiveFabMenuTrigger(
                expanded = isMenuExpanded,
                onClick = { setMenuExpanded(!isMenuExpanded) },
                collapsedContainerColor = palette.tonalGlassContainer,
                expandedContainerColor = palette.tonalGlassDeepContainer,
                collapsedContentColor = palette.tonalGlassContent,
                expandedContentColor = palette.tonalGlassDeepContent,
                borderBrush = palette.glassRimBrush,
                contentDescription = if (isMenuExpanded) {
                    if (isGreek) "Κλείσιμο μενού" else "Collapse controls"
                } else {
                    if (isGreek) "Εργαλεία πλοήγησης" else "Navigation controls"
                },
                size = 58.dp,
                backdropAlpha = fabBackdropAlpha,
                testTag = "active_nav_fab_menu_toggle_btn"
            )
        }
    }
}

/**
 * Re-center floating Material 3 Expressive translucent tonal pill shown when the user drags/zooms the map.
 */
@Composable
fun ActiveNavigationRecenterPill(
    isGreek: Boolean,
    isOled: Boolean,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = true
) {
    val palette = rememberExpressiveNavPalette(isDark = isDark, isOled = isOled)
    ExpressiveTonalPillButton(
        icon = Icons.Default.MyLocation,
        label = if (isGreek) "Επαναφορά" else "Re-center",
        onClick = onRecenter,
        containerColor = palette.tonalGlassSelectedContainer,
        contentColor = palette.tonalGlassSelectedContent,
        borderBrush = palette.glassSelectedRimBrush,
        height = 48.dp,
        testTag = "active_nav_recenter_btn",
        modifier = modifier
    )
}

/**
 * Material 3 Expressive Floating Liquid Glass Bar matching frames 00:00–00:06 of the video:
 * - Reveal (`00:00`–`00:02`): starts coalesced as one horizontal frosted peanut metaball at center,
 *   then splits fluidly outward into `[Vertical Stadium Exit] [Squircle ETA/Distance] [Vertical Stadium Steps]`
 *   with thick refracting liquid necks and zero opaque flash!
 * - Press (`00:03`–`00:06`): holding either side stadium stretches it vertically taller (`scaleY = 1.13f`)
 *   and flattens its ends to `11.dp` rounded corners; holding the center squircle swells it while
 *   flanking pills yield outward.
 */
@Composable
fun ActiveNavigationBottomBar(
    route: ComputedRoute,
    liveState: LiveNavigationState,
    showStepsSheet: Boolean,
    isGreek: Boolean,
    isOled: Boolean,
    onToggleStepsSheet: () -> Unit,
    onExitNavigation: () -> Unit,
    modifier: Modifier = Modifier,
    isImperial: Boolean = false,
    isDark: Boolean = true
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = rememberExpressiveNavPalette(isDark = isDark, isOled = isOled)
    val density = LocalDensity.current
    val glassHost = LocalExpressiveLiquidGlassHost.current
    val hasLiveGlass = glassHost?.isEnabled == true && glassHost.mapGraphicsLayer != null
    val etaStr = NavGeoMath.formatNavDuration(liveState.remainingDurationSeconds, isGreek)
    val distStr = NavGeoMath.formatNavDistance(liveState.remainingDistanceMeters, isGreek, isImperial)
    val arrivalStr = NavGeoMath.formatArrivalClock(liveState.remainingDurationSeconds, isGreek)

    // True AGSL Smooth-Union Liquid Glass Metaball split reveal (matching frames 00:00–00:02)
    val splitAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(140L)
        splitAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.60f,
                stiffness = 120f
            )
        )
    }
    val splitP = splitAnim.value
    val splitClamped = splitP.coerceIn(0f, 1f)
    var barBoxSize by remember { mutableStateOf(IntSize.Zero) }
    val metaballActive = splitClamped < 0.96f
    val metaballAlpha = if (!metaballActive) 0f else (1f - ((splitClamped - 0.74f) / 0.22f).coerceIn(0f, 1f))
    val individualGlassAlpha = if (!hasLiveGlass || splitClamped >= 0.96f) {
        1f
    } else {
        ((splitClamped - 0.68f) / 0.26f).coerceIn(0f, 1f)
    }

    val sideHalfWPx = with(density) { 27.dp.toPx() }
    val coalesceOffsetPx = with(density) { 36.dp.toPx() }
    val barWidthPx = barBoxSize.width.toFloat()
    val maxTuckPx = if (barWidthPx > 0f) {
        (barWidthPx * 0.5f - coalesceOffsetPx - sideHalfWPx).coerceAtLeast(with(density) { 34.dp.toPx() })
    } else {
        with(density) { 52.dp.toPx() }
    }
    val leftTuckPx = (1f - splitP) * maxTuckPx
    val rightTuckPx = -(1f - splitP) * maxTuckPx

    val bottomGroupPress = rememberExpressiveGroupPressState()
    val leftBridgePath = remember { Path() }
    val leftBridgeTop = remember { Path() }
    val leftBridgeBot = remember { Path() }
    val rightBridgePath = remember { Path() }
    val rightBridgeTop = remember { Path() }
    val rightBridgeBot = remember { Path() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Expandable translucent Material 3 Expressive Route Steps card
        AnimatedVisibility(
            visible = showStepsSheet,
            enter = slideInVertically { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically { it / 2 } + fadeOut(tween(140))
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = palette.sheetContainer,
                border = BorderStroke(1.dp, palette.glassRimBrush),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .testTag("active_nav_steps_list")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isGreek) "Βήματα διαδρομής" else "Route Steps",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colorScheme.onSurface
                        )
                        IconButton(onClick = onToggleStepsSheet) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = if (isGreek) "Κλείσιμο" else "Close",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.25f))
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(route.steps) { index, step: NavStep ->
                            val isCurrent = index == liveState.currentStepIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (isCurrent) palette.tonalGlassContainer.copy(alpha = 0.55f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrent) colorScheme.primary else colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = maneuverIconFor(step.maneuverType),
                                            contentDescription = null,
                                            tint = if (isCurrent) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = step.instruction,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (step.distanceMeters > 0.0) {
                                        Text(
                                            text = NavGeoMath.formatNavDistance(step.distanceMeters, isGreek, isImperial),
                                            fontSize = 11.5.sp,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Material 3 Expressive Liquid Glass 3-Button Bar: [Stadium Exit] [Squircle ETA] [Stadium Steps]
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { barBoxSize = it }
        ) {
            // Single cohesive 3-shape AGSL Smooth-Union Liquid Glass Metaball during peanut-to-3-pill split (00:00–00:02)
            if (metaballActive && hasLiveGlass && barBoxSize.width > 0 && barBoxSize.height > 0) {
                val wPx = barBoxSize.width.toFloat()
                val hPx = barBoxSize.height.toFloat()
                val cy = hPx * 0.5f
                val halfH = with(density) { 30.dp.toPx() }.coerceAtMost(hPx * 0.5f)
                val gap8 = with(density) { 8.dp.toPx() }
                val centerHalfW = ((wPx - sideHalfWPx * 4f - gap8 * 2f) * 0.5f).coerceAtLeast(halfH)
                val settledLeftCx = sideHalfWPx
                val settledCenterCx = wPx * 0.5f
                val settledRightCx = wPx - sideHalfWPx

                val curLeftCx = (settledLeftCx + leftTuckPx).coerceIn(sideHalfWPx, settledCenterCx)
                val curRightCx = (settledRightCx + rightTuckPx).coerceIn(settledCenterCx, settledRightCx)
                val curCenterHalfW = (halfH * 0.96f) + (centerHalfW - halfH * 0.96f) * splitClamped
                val smoothK = with(density) { 36.dp.toPx() } * (1f - splitClamped).toDouble().pow(0.82).toFloat()

                ExpressiveMetaballLiquidGlass(
                    glassHost = glassHost,
                    glassTint = palette.tonalGlassContainer,
                    liveTintAlpha = 0.42f,
                    smoothK = smoothK,
                    c0x = settledCenterCx, c0y = cy, hw0 = curCenterHalfW, hh0 = halfH, r0 = with(density) { 20.dp.toPx() },
                    c1x = curLeftCx, c1y = cy, hw1 = sideHalfWPx, hh1 = halfH, r1 = sideHalfWPx,
                    c2x = curRightCx, c2y = cy, hw2 = sideHalfWPx, hh2 = halfH, r2 = sideHalfWPx,
                    layerAlpha = metaballAlpha
                )
            } else if (splitClamped < 0.90f && splitP > 0.02f) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val cy = size.height * 0.5f
                    val r = 24.dp.toPx()
                    val leftCircleX = (sideHalfWPx + leftTuckPx).coerceIn(r, size.width - r)
                    val centerLeftX = (leftCircleX + 34.dp.toPx() * splitClamped).coerceAtMost(size.width * 0.45f)
                    val bridgeAlpha = (1f - splitClamped).coerceIn(0f, 1f)

                    drawHorizontalLiquidSplitBridge(
                        leftCenter = Offset(leftCircleX, cy),
                        leftRadius = r,
                        rightCenter = Offset(centerLeftX, cy),
                        rightRadius = r,
                        tintColor = palette.tonalGlassContainer,
                        isDark = isDark,
                        strength = bridgeAlpha,
                        outPath = leftBridgePath,
                        topEdgePath = leftBridgeTop,
                        botEdgePath = leftBridgeBot
                    )

                    val rightCircleX = (size.width - sideHalfWPx + rightTuckPx).coerceIn(r, size.width - r)
                    val centerRightX = (rightCircleX - 36.dp.toPx() * splitClamped).coerceAtLeast(size.width * 0.55f)
                    drawHorizontalLiquidSplitBridge(
                        leftCenter = Offset(centerRightX, cy),
                        leftRadius = r,
                        rightCenter = Offset(rightCircleX, cy),
                        rightRadius = r,
                        tintColor = palette.tonalGlassContainer,
                        isDark = isDark,
                        strength = bridgeAlpha,
                        outPath = rightBridgePath,
                        topEdgePath = rightBridgeTop,
                        botEdgePath = rightBridgeBot
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("active_nav_bottom_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Left Vertical Stadium Liquid Glass Exit Button (stretches taller + flattens corners on press!)
                ExpressiveMorphIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = if (isGreek) "Τερματισμός πλοήγησης" else "Exit navigation",
                    onClick = onExitNavigation,
                    containerColor = palette.errorGlassContainer,
                    contentColor = palette.errorGlassContent,
                    borderBrush = palette.glassRimBrush,
                    width = 54.dp,
                    height = 60.dp,
                    iconSize = 24.dp,
                    restCornerDp = 27.dp,
                    selectedCornerDp = 16.dp,
                    pressedCornerDp = 11.dp,
                    pressScaleX = 0.98f,
                    pressScaleY = 1.13f,
                    liveGlassEnabled = true,
                    liveTintAlpha = 0.42f,
                    backdropAlpha = individualGlassAlpha,
                    groupPressedIndexState = bottomGroupPress,
                    groupIndex = 0,
                    testTag = "active_nav_exit_btn",
                    modifier = Modifier.graphicsLayer {
                        translationX = leftTuckPx
                        val s = (0.86f + 0.14f * splitP).coerceAtLeast(0.2f)
                        scaleX = s
                        scaleY = s
                        alpha = if (hasLiveGlass) {
                            (0.35f + 0.65f * splitClamped)
                        } else {
                            splitClamped
                        }
                    }
                )

                // Center Squircle Liquid Glass ETA + Distance + Speed Segment (swells on press matching 00:06!)
                ExpressiveSplitSegment(
                    onClick = onToggleStepsSheet,
                    containerColor = palette.tonalGlassContainer,
                    borderBrush = palette.glassRimBrush,
                    topStart = 20.dp,
                    bottomStart = 20.dp,
                    topEnd = 20.dp,
                    bottomEnd = 20.dp,
                    liveGlassEnabled = true,
                    liveTintAlpha = 0.42f,
                    backdropAlpha = individualGlassAlpha,
                    groupPressedIndexState = bottomGroupPress,
                    groupIndex = 1,
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .graphicsLayer {
                                alpha = ((splitClamped - 0.18f) / 0.56f).coerceIn(0f, 1f)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (liveState.hasArrived) {
                                    if (isGreek) "Άφιξη" else "Arrived"
                                } else {
                                    etaStr
                                },
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.tonalGlassContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (liveState.hasArrived) {
                                    route.destinationTitle
                                } else {
                                    "$distStr · $arrivalStr"
                                },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.tonalGlassContent.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (route.travelMode == NavTravelMode.DRIVING && !liveState.hasArrived) {
                            val displaySpeed = if (isImperial) {
                                (liveState.speedKmh * 0.621371).roundToInt()
                            } else {
                                liveState.speedKmh
                            }
                            val speedUnit = when {
                                isImperial -> "mph"
                                isGreek -> "χλμ/ώ"
                                else -> "km/h"
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.tonalGlassDeepContainer,
                                border = BorderStroke(1.dp, palette.glassRimBrush)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "$displaySpeed",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.tonalGlassDeepContent
                                    )
                                    Text(
                                        text = speedUnit,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.tonalGlassDeepContent.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Right Vertical Stadium Liquid Glass Route Steps Button (stretches taller + flattens corners on press!)
                ExpressiveMorphIconButton(
                    icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                    contentDescription = if (isGreek) "Βήματα διαδρομής" else "Route steps",
                    onClick = onToggleStepsSheet,
                    containerColor = if (showStepsSheet) palette.tonalGlassSelectedContainer else palette.tonalGlassContainer,
                    contentColor = if (showStepsSheet) palette.tonalGlassSelectedContent else palette.tonalGlassContent,
                    borderBrush = if (showStepsSheet) palette.glassSelectedRimBrush else palette.glassRimBrush,
                    isSelected = showStepsSheet,
                    width = 54.dp,
                    height = 60.dp,
                    iconSize = 22.dp,
                    restCornerDp = 27.dp,
                    selectedCornerDp = 16.dp,
                    pressedCornerDp = 11.dp,
                    pressScaleX = 0.98f,
                    pressScaleY = 1.13f,
                    liveGlassEnabled = true,
                    liveTintAlpha = 0.42f,
                    backdropAlpha = individualGlassAlpha,
                    groupPressedIndexState = bottomGroupPress,
                    groupIndex = 2,
                    testTag = "active_nav_steps_toggle_btn",
                    modifier = Modifier.graphicsLayer {
                        translationX = rightTuckPx
                        val s = (0.86f + 0.14f * splitP).coerceAtLeast(0.2f)
                        scaleX = s
                        scaleY = s
                        alpha = if (hasLiveGlass) {
                            (0.35f + 0.65f * splitClamped)
                        } else {
                            splitClamped
                        }
                    }
                )
            }
        }
    }
}
