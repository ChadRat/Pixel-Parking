package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MergeType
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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
    NavManeuverType.MERGE -> Icons.Default.MergeType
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
 * Compact sleek status pill displayed at top while the bidirectional A* wavefront search runs.
 */
@Composable
fun RouteSearchingStatusPill(
    isGreek: Boolean,
    isOled: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val bgColor = if (isOled) Color(0xFF0A0A0A) else colorScheme.surfaceContainerHigh
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = bgColor,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color(0xFF29B6F6).copy(alpha = 0.45f)),
        modifier = modifier
            .statusBarsPadding()
            .widthIn(max = 520.dp)
            .testTag("route_searching_pill")
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                strokeWidth = 2.4.dp,
                color = Color(0xFF00E676),
                trackColor = Color(0xFF29B6F6).copy(alpha = 0.25f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (isGreek) "Εύρεση ταχύτερης διαδρομής..." else "Finding quickest route...",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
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
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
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

                // Segmented Car & Walking Buttons: outer corners completely rounded (24dp),
                // inner corners less rounded (8dp) like Edit menu floor buttons, filled with color
                val leftModeShape = RoundedCornerShape(
                    topStart = 24.dp,
                    bottomStart = 24.dp,
                    topEnd = 8.dp,
                    bottomEnd = 8.dp
                )
                val rightModeShape = RoundedCornerShape(
                    topStart = 8.dp,
                    bottomStart = 8.dp,
                    topEnd = 24.dp,
                    bottomEnd = 24.dp
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TravelModeSegmentButton(
                        icon = Icons.Default.DirectionsCar,
                        contentDesc = if (isGreek) "Οδήγηση" else "Drive",
                        selected = travelMode == NavTravelMode.DRIVING,
                        shape = leftModeShape,
                        onClick = { onSelectTravelMode(NavTravelMode.DRIVING) },
                        testTag = "route_mode_drive_btn"
                    )
                    TravelModeSegmentButton(
                        icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                        contentDesc = if (isGreek) "Περπάτημα" else "Walk",
                        selected = travelMode == NavTravelMode.WALKING,
                        shape = rightModeShape,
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
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    testTag: String
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = animateColorAsState(
        targetValue = if (selected) {
            colorScheme.primary
        } else {
            colorScheme.primaryContainer
        },
        animationSpec = tween(durationMillis = 160),
        label = "travel_mode_seg_bg"
    ).value
    val contentColor = animateColorAsState(
        targetValue = if (selected) {
            colorScheme.onPrimary
        } else {
            colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "travel_mode_seg_icon"
    ).value

    Surface(
        onClick = onClick,
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .size(width = 52.dp, height = 48.dp)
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
 * Google Maps-style Top Turn-by-Turn Maneuver Banner.
 */
@Composable
fun ActiveNavigationTopBanner(
    route: ComputedRoute,
    liveState: LiveNavigationState,
    isGreek: Boolean,
    isOled: Boolean,
    modifier: Modifier = Modifier,
    isImperial: Boolean = false
) {
    val activeStep = route.steps.getOrNull(liveState.currentStepIndex) ?: route.steps.lastOrNull()
    val nextStep = route.steps.getOrNull(liveState.currentStepIndex + 1)

    val bannerBg = when {
        liveState.hasArrived -> Color(0xFF0E6B38)
        isOled -> Color(0xFF0B3B21)
        else -> Color(0xFF0F5323)
    }
    val subPillBg = if (isOled) Color(0xFF072615) else Color(0xFF0A3C19)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = bannerBg,
            shadowElevation = 12.dp,
            border = if (isOled) BorderStroke(1.dp, Color(0xFF1E7E45).copy(alpha = 0.55f)) else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_nav_maneuver_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (liveState.hasArrived) {
                                Icons.Default.CheckCircle
                            } else {
                                maneuverIconFor(activeStep?.maneuverType ?: NavManeuverType.STRAIGHT)
                            },
                            contentDescription = null,
                            tint = Color.White,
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
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isGreek) "Επαναϋπολογισμός..." else "Rerouting...",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (liveState.hasArrived) {
                        Text(
                            text = if (isGreek) "Φτάσατε!" else "You've Arrived!",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = route.destinationTitle,
                            fontSize = 13.5.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = NavGeoMath.formatNavDistance(liveState.distanceToNextTurnMeters, isGreek, isImperial),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeStep?.instruction ?: route.destinationTitle,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Secondary "Then..." upcoming maneuver chip
        if (!liveState.hasArrived && !liveState.isRerouting && nextStep != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = subPillBg,
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("active_nav_then_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isGreek) "Έπειτα" else "Then",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Icon(
                        imageVector = maneuverIconFor(nextStep.maneuverType),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    if (nextStep.streetName.isNotBlank()) {
                        Text(
                            text = nextStep.streetName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 180.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Right-side Google Maps-style floating circular controls (Voice Mute, Overview/Follow, Pixel OLED Mode)
 * plus bottom-left Re-center pill whenever the user pans away from the route.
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
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val btnBg = if (isOled) Color(0xFF0E0E0E) else colorScheme.surfaceContainerHigh
    val btnBorder = colorScheme.outlineVariant.copy(alpha = 0.35f)
    val iconTint = colorScheme.onSurface

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NavCircleControlButton(
            icon = if (isVoiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = if (isGreek) "Ήχος οδηγιών" else "Toggle voice guidance",
            bgColor = btnBg,
            borderColor = btnBorder,
            iconTint = if (isVoiceMuted) colorScheme.onSurfaceVariant else colorScheme.primary,
            onClick = onToggleVoiceMute,
            testTag = "active_nav_mute_btn"
        )

        NavCircleControlButton(
            icon = if (isOverviewMode) Icons.Default.MyLocation else Icons.Default.Explore,
            contentDescription = if (isGreek) "Επισκόπηση διαδρομής" else "Toggle route overview",
            bgColor = btnBg,
            borderColor = btnBorder,
            iconTint = if (isOverviewMode) colorScheme.primary else iconTint,
            onClick = onToggleOverview,
            testTag = "active_nav_overview_btn"
        )

        NavCircleControlButton(
            icon = Icons.Default.Contrast,
            contentDescription = if (isGreek) "Λειτουργία OLED" else "Pixel OLED contrast mode",
            bgColor = Color(0xFF000000),
            borderColor = Color.White.copy(alpha = 0.45f),
            iconTint = Color.White,
            onClick = onEnterOledMode,
            testTag = "active_nav_oled_mode_btn"
        )
    }
}

@Composable
private fun NavCircleControlButton(
    icon: ImageVector,
    contentDescription: String,
    bgColor: Color,
    borderColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 8.dp,
        modifier = Modifier
            .size(50.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Re-center floating pill shown when user manually drags/zooms the map during active navigation.
 */
@Composable
fun ActiveNavigationRecenterPill(
    isGreek: Boolean,
    isOled: Boolean,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onRecenter,
        shape = RoundedCornerShape(percent = 50),
        color = if (isOled) Color(0xFF0E0E0E) else colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("active_nav_recenter_btn")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (isGreek) "Επαναφορά" else "Re-center",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface
            )
        }
    }
}

/**
 * Google Maps-style Bottom Navigation Telemetry Bar with ETA, Distance, Arrival Time,
 * Speed badge, expandable Turn-by-Turn Steps Sheet, and Exit button.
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
    isImperial: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    val barBg = if (isOled) Color(0xFF0A0A0A) else colorScheme.surfaceContainer
    val etaStr = NavGeoMath.formatNavDuration(liveState.remainingDurationSeconds, isGreek)
    val distStr = NavGeoMath.formatNavDistance(liveState.remainingDistanceMeters, isGreek, isImperial)
    val arrivalStr = NavGeoMath.formatArrivalClock(liveState.remainingDurationSeconds, isGreek)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
    ) {
        AnimatedVisibility(
            visible = showStepsSheet,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = if (isOled) Color(0xFF0D0D0D) else colorScheme.surfaceContainerHigh,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .heightIn(max = 280.dp)
                    .testTag("active_nav_steps_list")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isGreek) "Βήματα διαδρομής" else "Route Steps",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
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
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(route.steps) { index, step: NavStep ->
                            val isCurrent = index == liveState.currentStepIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isCurrent) colorScheme.primaryContainer.copy(alpha = 0.35f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = maneuverIconFor(step.maneuverType),
                                    contentDescription = null,
                                    tint = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = step.instruction,
                                        fontSize = 13.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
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

        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = barBg,
            shadowElevation = 18.dp,
            border = if (isOled) BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.32f)) else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_nav_bottom_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Exit Red Pill / Circle Button (Google Maps X button)
                Surface(
                    onClick = onExitNavigation,
                    shape = CircleShape,
                    color = Color(0xFFD93025),
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("active_nav_exit_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isGreek) "Τερματισμός πλοήγησης" else "Exit navigation",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Live ETA + Distance + Arrival Time
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleStepsSheet)
                ) {
                    Text(
                        text = if (liveState.hasArrived) {
                            if (isGreek) "Άφιξη" else "Arrived"
                        } else {
                            etaStr
                        },
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF00C853),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (liveState.hasArrived) {
                            route.destinationTitle
                        } else {
                            "$distStr • $arrivalStr"
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Live Speedometer Badge (when moving or driving)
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
                        shape = RoundedCornerShape(14.dp),
                        color = if (isOled) Color(0xFF161616) else colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "$displaySpeed",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = speedUnit,
                                fontSize = 9.5.sp,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Steps List Toggle Button
                Surface(
                    onClick = onToggleStepsSheet,
                    shape = CircleShape,
                    color = if (showStepsSheet) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("active_nav_steps_toggle_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = if (isGreek) "Βήματα διαδρομής" else "Route steps",
                            tint = if (showStepsSheet) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }
}
