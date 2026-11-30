package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

/**
 * Identifies how an underground parking entry was recorded so its icon displays
 * the matching symbol beneath the straight underground floor line:
 * - MANUAL: Front-view car (matching manual entry icon) under a straight floor line
 * - WALK_AWAY: Walking figure (matching Walk Away icon) under a straight floor line
 * - BLUETOOTH: Bluetooth symbol (matching BT disconnect icon) under a straight floor line
 */
enum class UndergroundEntrySource {
    MANUAL,
    WALK_AWAY,
    BLUETOOTH
}

/**
 * Clean Material 3 underground parking entry icon featuring a crisp straight horizontal
 * floor line on top with the entry's corresponding icon (car, walk-away figure, or Bluetooth)
 * positioned directly beneath it.
 */
@Composable
fun UndergroundParkingIcon(
    modifier: Modifier = Modifier.size(22.dp),
    tint: Color = MaterialTheme.colorScheme.primary,
    source: UndergroundEntrySource = UndergroundEntrySource.MANUAL,
    contentDescription: String? = when (source) {
        UndergroundEntrySource.WALK_AWAY -> "Underground Walk Away Entry"
        UndergroundEntrySource.BLUETOOTH -> "Underground Bluetooth Entry"
        UndergroundEntrySource.MANUAL -> "Underground Manual Entry"
    }
) {
    val subIcon = when (source) {
        UndergroundEntrySource.WALK_AWAY -> Icons.AutoMirrored.Filled.DirectionsWalk
        UndergroundEntrySource.BLUETOOTH -> Icons.Default.Bluetooth
        UndergroundEntrySource.MANUAL -> Icons.Default.DirectionsCar
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter
    ) {
        val boxMin = if (maxWidth < maxHeight) maxWidth else maxHeight
        // Draw the crisp straight horizontal floor line along the top
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val floorY = h * 0.14f
            val strokeW = (minOf(w, h) * 0.095f).coerceIn(2.0f, 5.0f)
            drawLine(
                color = tint,
                start = Offset(w * 0.07f, floorY),
                end = Offset(w * 0.93f, floorY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }

        // Draw the matching source icon cleanly beneath the straight floor line
        val iconScale = when (source) {
            UndergroundEntrySource.MANUAL -> 0.76f
            UndergroundEntrySource.WALK_AWAY -> 0.74f
            UndergroundEntrySource.BLUETOOTH -> 0.72f
        }
        Icon(
            imageVector = subIcon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(boxMin * iconScale)
                .offset(y = (boxMin * 0.03f))
        )
    }
}
