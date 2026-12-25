package com.example.ui.components

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.HapticHelper
import kotlin.math.ceil

object BetaNavDisclaimerPrefs {
    private const val PREFS_NAME = "pixel_parking_prefs"
    private const val KEY_ACKNOWLEDGED = "beta_map_nav_disclaimer_acknowledged_v1"

    fun isAcknowledged(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACKNOWLEDGED, false)
    }

    fun markAcknowledged(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACKNOWLEDGED, true)
            .apply()
    }
}

/**
 * One-time Beta Navigation Safety Disclaimer Dialog styled after the Waypoint tab's M3 alert popup.
 *
 * Warns the user that in-app map navigation is in Beta, can make mistakes, must not be trusted
 * blindly, and that road signs and the local Highway Code must always be obeyed.
 * The "Acknowledge" button stays strictly locked for 10 full seconds while filling smoothly
 * left-to-right with the exact two-tone horizontal wipe animation.
 */
@Composable
fun BetaNavigationDisclaimerDialog(
    isGreek: Boolean,
    isOled: Boolean,
    onAcknowledge: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val colorScheme = MaterialTheme.colorScheme

    var fillProgress by remember { mutableFloatStateOf(0f) }
    var remainingSeconds by remember { mutableIntStateOf(10) }
    var isUnlocked by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Drive both the horizontal wipe and countdown from a single monotonic wall-clock source
        // so developer animator duration scale (0x / 0.5x / 2x) never desynchronizes them.
        val durationMs = 10_000L
        val startMs = SystemClock.elapsedRealtime()
        while (true) {
            val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
            fillProgress = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val remSec = ceil((durationMs - elapsedMs).coerceAtLeast(0L) / 1000.0).toInt()
            if (remSec != remainingSeconds) {
                remainingSeconds = remSec
            }
            if (elapsedMs >= durationMs) break
            withFrameNanos { }
        }
        fillProgress = 1f
        remainingSeconds = 0
        isUnlocked = true
        HapticHelper.performFloorButtonClick(context)
    }

    val unlockedScale by animateFloatAsState(
        targetValue = if (isUnlocked) 1f else 0.99f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "beta_ack_scale"
    )

    val pillShape = RoundedCornerShape(22.dp)
    val baseTrackColor = if (isDark) Color(0xFF8B1D19) else Color(0xFFA5231E)
    val progressFillColor by animateColorAsState(
        targetValue = when {
            isUnlocked -> if (isDark) Color(0xFFD57E78) else Color(0xFFD14B45)
            else -> if (isDark) Color(0xFFC97874) else Color(0xFFE08C87)
        },
        animationSpec = tween(durationMillis = 280),
        label = "beta_ack_fill_color"
    )

    val containerBg = if (isOled) Color(0xFF0E0E0E) else colorScheme.surfaceContainerHigh
    val iconCircleBg = if (isDark) Color(0xFF4A1B18) else Color(0xFFFCE2E0)
    val iconTint = if (isDark) Color(0xFFFFB4AB) else Color(0xFFB3261E)

    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        ),
        shape = RoundedCornerShape(28.dp),
        containerColor = containerBg,
        modifier = Modifier
            .then(
                if (isOled) {
                    Modifier.border(
                        1.dp,
                        colorScheme.outlineVariant.copy(alpha = 0.35f),
                        RoundedCornerShape(28.dp)
                    )
                } else Modifier
            )
            .testTag("beta_nav_disclaimer_dialog"),
        icon = {
            Surface(
                shape = CircleShape,
                color = iconCircleBg,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = if (isGreek) {
                    "Προειδοποίηση Πλοήγησης (Beta)"
                } else {
                    "Beta Navigation Warning"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = if (isGreek) {
                            "Η πλοήγηση στον χάρτη βρίσκεται ακόμη σε δοκιμαστική έκδοση (Beta) και ενδέχεται να κάνει λάθη. Μην εμπιστεύεστε τυφλά τις οδηγίες — κρατάτε πάντα τα μάτια σας στον δρόμο, προσέχετε τις πινακίδες κυκλοφορίας και ακολουθείτε αυστηρά τον Κώδικα Οδικής Κυκλοφορίας (Κ.Ο.Κ.) της περιοχής σας."
                        } else {
                            "In-app map navigation is still in Beta and may make mistakes. Do not trust guidance blindly — always keep your eyes on the road, watch all road signs and one-way restrictions, and strictly follow the Highway Code of your location."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 21.sp,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // 10-Second Horizontal Wipe Progress Fill Acknowledge Button
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .graphicsLayer {
                            scaleX = unlockedScale
                            scaleY = unlockedScale
                        }
                        .clip(pillShape)
                        .then(
                            if (isUnlocked) {
                                Modifier.border(
                                    BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    pillShape
                                )
                            } else Modifier
                        )
                        .clickable(
                            enabled = isUnlocked && !submitted,
                            interactionSource = interactionSource,
                            indication = ripple(color = Color.White),
                            onClick = {
                                if (!submitted) {
                                    submitted = true
                                    HapticHelper.performVehicleConfirmHaptic(context)
                                    onAcknowledge()
                                }
                            }
                        )
                        .testTag("beta_nav_acknowledge_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Deep crimson base pill background
                        drawRect(
                            color = baseTrackColor,
                            topLeft = Offset.Zero,
                            size = size
                        )
                        // Sharp left-to-right lighter progress fill bar sweeping smoothly over 10 seconds
                        val fillWidth = (size.width * fillProgress.coerceIn(0f, 1f))
                        if (fillWidth > 0f) {
                            drawRect(
                                color = progressFillColor,
                                topLeft = Offset.Zero,
                                size = Size(width = fillWidth, height = size.height)
                            )
                        }
                    }

                    Text(
                        text = if (isUnlocked) {
                            if (isGreek) "Αποδοχή" else "Acknowledge"
                        } else {
                            if (isGreek) "Αποδοχή (${remainingSeconds}δ)" else "Acknowledge (${remainingSeconds}s)"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("beta_nav_cancel_btn")
                ) {
                    Text(
                        text = if (isGreek) "Ακύρωση" else "Cancel",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {}
    )
}
