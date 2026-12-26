package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Translucent Material 3 Expressive Liquid Glass tonal palette inspired by the frosted pastel
 * Expressive pills, morphing squircle controls, and floating split button bars in the reference video.
 */
@Immutable
internal data class ExpressiveNavPalette(
    val tonalGlassContainer: Color,
    val tonalGlassSelectedContainer: Color,
    val tonalGlassDeepContainer: Color,
    val tonalGlassContent: Color,
    val tonalGlassSelectedContent: Color,
    val tonalGlassDeepContent: Color,
    val errorGlassContainer: Color,
    val errorGlassContent: Color,
    val glassRimBrush: Brush,
    val glassSelectedRimBrush: Brush,
    val bannerContainer: Color,
    val bannerSubContainer: Color,
    val bannerBadgeContainer: Color,
    val bannerContent: Color,
    val sheetContainer: Color
)

@Composable
internal fun rememberExpressiveNavPalette(
    isDark: Boolean,
    isOled: Boolean
): ExpressiveNavPalette {
    val cs = MaterialTheme.colorScheme
    return remember(cs, isDark, isOled) {
        val tonalBase = cs.primaryContainer.copy(alpha = if (isDark) (if (isOled) 0.74f else 0.78f) else 0.80f)
        val tonalSelected = cs.primary.copy(alpha = 0.86f)
        val tonalDeep = cs.secondaryContainer.copy(alpha = if (isDark) (if (isOled) 0.80f else 0.84f) else 0.84f)
        val rimHighlight = if (isDark) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.52f),
                0.45f to Color.White.copy(alpha = 0.16f),
                1.0f to Color.White.copy(alpha = 0.30f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.88f),
                0.50f to Color.White.copy(alpha = 0.30f),
                1.0f to cs.primary.copy(alpha = 0.28f)
            )
        }
        val selectedRim = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.64f),
            0.55f to Color.White.copy(alpha = 0.22f),
            1.0f to Color.White.copy(alpha = 0.38f)
        )
        val bannerBg = cs.primaryContainer.copy(alpha = if (isDark) (if (isOled) 0.80f else 0.84f) else 0.84f)
        val bannerSubBg = cs.secondaryContainer.copy(alpha = if (isDark) (if (isOled) 0.78f else 0.82f) else 0.82f)
        val sheetBg = when {
            !isDark -> cs.surfaceContainerHigh.copy(alpha = 0.94f)
            isOled -> Color(0xFF0E0E11).copy(alpha = 0.94f)
            else -> cs.surfaceContainerHigh.copy(alpha = 0.94f)
        }
        ExpressiveNavPalette(
            tonalGlassContainer = tonalBase,
            tonalGlassSelectedContainer = tonalSelected,
            tonalGlassDeepContainer = tonalDeep,
            tonalGlassContent = cs.onPrimaryContainer,
            tonalGlassSelectedContent = cs.onPrimary,
            tonalGlassDeepContent = cs.onSecondaryContainer,
            errorGlassContainer = cs.errorContainer.copy(alpha = 0.84f),
            errorGlassContent = cs.onErrorContainer,
            glassRimBrush = rimHighlight,
            glassSelectedRimBrush = selectedRim,
            bannerContainer = bannerBg,
            bannerSubContainer = bannerSubBg,
            bannerBadgeContainer = cs.primary.copy(alpha = 0.24f),
            bannerContent = cs.onPrimaryContainer,
            sheetContainer = sheetBg
        )
    }
}

/**
 * Shared pressed-index tracker for Material 3 Expressive Button Groups so pressing one button
 * smoothly morphs & elongates it while adjacent siblings breathe subtly outward.
 */
@Composable
internal fun rememberExpressiveGroupPressState(): MutableIntState =
    remember { mutableIntStateOf(-1) }

/**
 * Material 3 Expressive Liquid Glass morphing icon button matching frames 00:01–00:06:
 * - Supports vertical stadium capsule proportions (`width` x `height`) or circular buttons.
 * - On press (`00:03`–`00:05`), stretches vertically taller (`pressScaleY = 1.13f`) and morphs
 *   its capsule corners into a crisp rounded rectangle (`11.dp`) with bouncy elastic spring!
 * - `backdropAlpha` cross-dissolves cleanly from an external AGSL metaball shader with zero
 *   opaque-surface flash.
 */
@Composable
internal fun ExpressiveMorphIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderBrush: Brush,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    size: Dp = 52.dp,
    width: Dp = size,
    height: Dp = size,
    iconSize: Dp = 22.dp,
    restCornerDp: Dp = 26.dp,
    selectedCornerDp: Dp = 16.dp,
    pressedCornerDp: Dp = 11.dp,
    pressScaleX: Float = 0.98f,
    pressScaleY: Float = 1.13f,
    shadowElevation: Dp = 6.dp,
    liveGlassEnabled: Boolean = true,
    liveTintAlpha: Float = 0.42f,
    backdropAlpha: Float = 1f,
    groupPressedIndexState: MutableIntState? = null,
    groupIndex: Int = -1,
    testTag: String? = null
) {
    val glassHost = LocalExpressiveLiquidGlassHost.current
    val hasLiveGlass = liveGlassEnabled &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        glassHost?.isEnabled == true &&
        glassHost.mapGraphicsLayer != null
    val safeBackdropAlpha = backdropAlpha.coerceIn(0f, 1f)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    if (groupPressedIndexState != null && groupIndex >= 0) {
        LaunchedEffect(isPressed) {
            if (isPressed) {
                groupPressedIndexState.intValue = groupIndex
            } else if (groupPressedIndexState.intValue == groupIndex) {
                groupPressedIndexState.intValue = -1
            }
        }
        androidx.compose.runtime.DisposableEffect(groupPressedIndexState, groupIndex) {
            onDispose {
                if (groupPressedIndexState.intValue == groupIndex) {
                    groupPressedIndexState.intValue = -1
                }
            }
        }
    }

    val activeGroupIdx = groupPressedIndexState?.intValue ?: -1
    val siblingPressed = activeGroupIdx >= 0 && groupIndex >= 0 && activeGroupIdx != groupIndex
    val siblingPushDir = if (siblingPressed) {
        if (groupIndex < activeGroupIdx) -1f else 1f
    } else 0f

    val targetCorner = when {
        isPressed -> pressedCornerDp
        isSelected -> selectedCornerDp
        else -> restCornerDp
    }
    val rawCornerRadius by animateDpAsState(
        targetValue = targetCorner,
        animationSpec = spring(
            dampingRatio = 0.50f,
            stiffness = 330f
        ),
        label = "expressive_icon_corner"
    )
    val cornerRadius = rawCornerRadius.coerceAtLeast(0.dp)
    val scaleXAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> pressScaleX
            siblingPressed -> 0.95f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = 0.50f,
            stiffness = 320f
        ),
        label = "expressive_icon_sx"
    )
    val scaleYAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> pressScaleY
            siblingPressed -> 0.98f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = 0.50f,
            stiffness = 320f
        ),
        label = "expressive_icon_sy"
    )
    val density = LocalDensity.current
    val pushShiftPx by animateFloatAsState(
        targetValue = with(density) { siblingPushDir * 4.dp.toPx() },
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 340f),
        label = "expressive_icon_push"
    )
    val animBg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(durationMillis = 180),
        label = "expressive_icon_bg"
    )
    val animFg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = tween(durationMillis = 180),
        label = "expressive_icon_fg"
    )

    val taggedModifier = (if (testTag != null) modifier.testTag(testTag) else modifier)
        .semantics {
            role = Role.Button
            selected = isSelected
        }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(cornerRadius),
        color = if (hasLiveGlass) Color.Transparent else animBg.copy(alpha = animBg.alpha * safeBackdropAlpha),
        border = if (hasLiveGlass || safeBackdropAlpha <= 0.05f) null else BorderStroke(1.dp, borderBrush),
        shadowElevation = if (hasLiveGlass || safeBackdropAlpha <= 0.5f) 0.dp else shadowElevation,
        modifier = taggedModifier
            .size(width = width.coerceAtLeast(48.dp), height = height.coerceAtLeast(48.dp))
            .graphicsLayer {
                scaleX = scaleXAnim
                scaleY = scaleYAnim
                translationX = pushShiftPx
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (hasLiveGlass && safeBackdropAlpha > 0.005f) {
                ExpressiveLiquidGlassBackdrop(
                    glassHost = glassHost,
                    topStart = cornerRadius,
                    topEnd = cornerRadius,
                    bottomEnd = cornerRadius,
                    bottomStart = cornerRadius,
                    glassTint = animBg,
                    fallbackColor = animBg,
                    borderBrush = borderBrush,
                    liveTintAlpha = if (isSelected) (liveTintAlpha + 0.14f).coerceAtMost(0.62f) else liveTintAlpha,
                    layerAlpha = safeBackdropAlpha
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = animFg,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Material 3 Expressive translucent frosted Liquid Glass tonal pill button matching frames
 * 00:08–00:10:
 * - Rest: full capsule (`26.dp` corner radius).
 * - Press (`00:10`): smoothly morphs corners to `12.dp` rounded rectangle + subtle elastic swell
 *   while adjacent stacked pills gently breathe outward!
 */
@Composable
internal fun ExpressiveTonalPillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderBrush: Brush,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    minWidth: Dp = 0.dp,
    height: Dp = 52.dp,
    shadowElevation: Dp = 6.dp,
    liveGlassEnabled: Boolean = true,
    liveTintAlpha: Float = 0.44f,
    backdropAlpha: Float = 1f,
    groupPressedIndexState: MutableIntState? = null,
    groupIndex: Int = -1,
    transformOrigin: TransformOrigin = TransformOrigin(1.0f, 0.5f),
    testTag: String? = null
) {
    val glassHost = LocalExpressiveLiquidGlassHost.current
    val hasLiveGlass = liveGlassEnabled &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        glassHost?.isEnabled == true &&
        glassHost.mapGraphicsLayer != null
    val safeBackdropAlpha = backdropAlpha.coerceIn(0f, 1f)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    if (groupPressedIndexState != null && groupIndex >= 0) {
        LaunchedEffect(isPressed) {
            if (isPressed) {
                groupPressedIndexState.intValue = groupIndex
            } else if (groupPressedIndexState.intValue == groupIndex) {
                groupPressedIndexState.intValue = -1
            }
        }
        androidx.compose.runtime.DisposableEffect(groupPressedIndexState, groupIndex) {
            onDispose {
                if (groupPressedIndexState.intValue == groupIndex) {
                    groupPressedIndexState.intValue = -1
                }
            }
        }
    }

    val activeGroupIdx = groupPressedIndexState?.intValue ?: -1
    val siblingPressed = activeGroupIdx >= 0 && groupIndex >= 0 && activeGroupIdx != groupIndex
    val siblingPushDir = if (siblingPressed) {
        if (groupIndex < activeGroupIdx) -1f else 1f
    } else 0f

    val targetCorner = when {
        isPressed -> 12.dp
        isSelected -> 16.dp
        else -> 26.dp
    }
    val rawCornerRadius by animateDpAsState(
        targetValue = targetCorner,
        animationSpec = spring(
            dampingRatio = 0.52f,
            stiffness = 340f
        ),
        label = "expressive_pill_corner"
    )
    val cornerRadius = rawCornerRadius.coerceAtLeast(0.dp)
    val scaleXAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.035f
            siblingPressed -> 0.975f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = 0.52f,
            stiffness = 340f
        ),
        label = "expressive_pill_sx"
    )
    val scaleYAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.045f
            siblingPressed -> 0.965f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = 0.52f,
            stiffness = 340f
        ),
        label = "expressive_pill_sy"
    )
    val density = LocalDensity.current
    val pushShiftY by animateFloatAsState(
        targetValue = with(density) { siblingPushDir * 3.dp.toPx() },
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 360f),
        label = "expressive_pill_push_y"
    )
    val animBg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(durationMillis = 180),
        label = "expressive_pill_bg"
    )
    val animFg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = tween(durationMillis = 180),
        label = "expressive_pill_fg"
    )

    val taggedModifier = (if (testTag != null) modifier.testTag(testTag) else modifier)
        .semantics {
            role = Role.Button
            selected = isSelected
        }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(cornerRadius),
        color = if (hasLiveGlass) Color.Transparent else animBg.copy(alpha = animBg.alpha * safeBackdropAlpha),
        border = if (hasLiveGlass || safeBackdropAlpha <= 0.05f) null else BorderStroke(1.dp, borderBrush),
        shadowElevation = if (hasLiveGlass || safeBackdropAlpha <= 0.5f) 0.dp else shadowElevation,
        modifier = taggedModifier
            .then(if (minWidth > 0.dp) Modifier.widthIn(min = minWidth) else Modifier)
            .heightIn(min = height.coerceAtLeast(48.dp))
            .graphicsLayer {
                scaleX = scaleXAnim
                scaleY = scaleYAnim
                translationY = pushShiftY
                this.transformOrigin = transformOrigin
            }
    ) {
        Box(contentAlignment = Alignment.CenterStart) {
            if (hasLiveGlass && safeBackdropAlpha > 0.005f) {
                ExpressiveLiquidGlassBackdrop(
                    glassHost = glassHost,
                    topStart = cornerRadius,
                    topEnd = cornerRadius,
                    bottomEnd = cornerRadius,
                    bottomStart = cornerRadius,
                    glassTint = animBg,
                    fallbackColor = animBg,
                    borderBrush = borderBrush,
                    liveTintAlpha = if (isSelected) (liveTintAlpha + 0.14f).coerceAtMost(0.64f) else liveTintAlpha,
                    layerAlpha = safeBackdropAlpha
                )
            }
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animFg,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = label,
                    fontSize = 14.5.sp,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = animFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Material 3 Expressive Liquid Glass morphing FAB Menu trigger button matching frames 00:07–00:12:
 * - Collapsed (`00:07` / `00:12`): frosted squircle (`58.dp`, `18.dp` corner) with `+` icon.
 * - Expanded (`00:08`–`00:10`): darker tinted frosted circle (`52.dp`, `26.dp` corner) with rotating `X`.
 * - Pressed (`00:11`): morphs cleanly into a rounded squircle (`13.dp` corner) with bouncy spring.
 */
@Composable
internal fun ExpressiveFabMenuTrigger(
    expanded: Boolean,
    onClick: () -> Unit,
    collapsedContainerColor: Color,
    expandedContainerColor: Color,
    collapsedContentColor: Color,
    expandedContentColor: Color,
    borderBrush: Brush,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp,
    backdropAlpha: Float = 1f,
    testTag: String? = null
) {
    val glassHost = LocalExpressiveLiquidGlassHost.current
    val hasLiveGlass = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        glassHost?.isEnabled == true &&
        glassHost.mapGraphicsLayer != null
    val safeBackdropAlpha = backdropAlpha.coerceIn(0f, 1f)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val visualSize by animateDpAsState(
        targetValue = when {
            isPressed -> 56.dp
            expanded -> 52.dp
            else -> size
        },
        animationSpec = spring(
            dampingRatio = 0.54f,
            stiffness = 320f
        ),
        label = "expressive_fab_size"
    )
    val targetCorner = when {
        isPressed -> 13.dp
        expanded -> 26.dp
        else -> 18.dp
    }
    val rawCornerRadius by animateDpAsState(
        targetValue = targetCorner,
        animationSpec = spring(
            dampingRatio = 0.54f,
            stiffness = 320f
        ),
        label = "expressive_fab_corner"
    )
    val cornerRadius = rawCornerRadius.coerceAtLeast(0.dp)
    val iconRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(
            dampingRatio = 0.54f,
            stiffness = 300f
        ),
        label = "expressive_fab_rotation"
    )
    val animBg by animateColorAsState(
        targetValue = if (expanded) expandedContainerColor else collapsedContainerColor,
        animationSpec = tween(durationMillis = 200),
        label = "expressive_fab_bg"
    )
    val animFg by animateColorAsState(
        targetValue = if (expanded) expandedContentColor else collapsedContentColor,
        animationSpec = tween(durationMillis = 200),
        label = "expressive_fab_fg"
    )

    val surfaceModifier = Modifier
        .size(visualSize.coerceAtLeast(48.dp))
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .semantics {
            role = Role.Button
        }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.defaultMinSize(minWidth = size.coerceAtLeast(48.dp), minHeight = size.coerceAtLeast(48.dp))
    ) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(cornerRadius),
            color = if (hasLiveGlass) Color.Transparent else animBg.copy(alpha = animBg.alpha * safeBackdropAlpha),
            border = if (hasLiveGlass || safeBackdropAlpha <= 0.05f) null else BorderStroke(1.dp, borderBrush),
            shadowElevation = if (hasLiveGlass || safeBackdropAlpha <= 0.5f) 0.dp else 8.dp,
            modifier = surfaceModifier
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (hasLiveGlass && safeBackdropAlpha > 0.005f) {
                    ExpressiveLiquidGlassBackdrop(
                        glassHost = glassHost,
                        topStart = cornerRadius,
                        topEnd = cornerRadius,
                        bottomEnd = cornerRadius,
                        bottomStart = cornerRadius,
                        glassTint = animBg,
                        fallbackColor = animBg,
                        borderBrush = borderBrush,
                        liveTintAlpha = if (expanded) 0.52f else 0.44f,
                        layerAlpha = safeBackdropAlpha
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = contentDescription,
                    tint = animFg,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer { rotationZ = iconRotation }
                )
            }
        }
    }
}

/**
 * Material 3 Expressive Liquid Glass center squircle / split-button segment matching frame 00:06:
 * - On press, swells elastically (`scaleX = 1.035f, scaleY = 1.07f`) and sharpens corners to `12.dp`
 *   while flanking buttons yield outward.
 * - Uses `backdropAlpha` for zero-flash cross-dissolve out of the unified AGSL metaball shader.
 */
@Composable
internal fun ExpressiveSplitSegment(
    onClick: () -> Unit,
    containerColor: Color,
    borderBrush: Brush,
    topStart: Dp,
    bottomStart: Dp,
    topEnd: Dp,
    bottomEnd: Dp,
    modifier: Modifier = Modifier,
    shadowElevation: Dp = 6.dp,
    liveGlassEnabled: Boolean = true,
    liveTintAlpha: Float = 0.42f,
    backdropAlpha: Float = 1f,
    groupPressedIndexState: MutableIntState? = null,
    groupIndex: Int = -1,
    testTag: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    val glassHost = LocalExpressiveLiquidGlassHost.current
    val hasLiveGlass = liveGlassEnabled &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        glassHost?.isEnabled == true &&
        glassHost.mapGraphicsLayer != null
    val safeBackdropAlpha = backdropAlpha.coerceIn(0f, 1f)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    if (groupPressedIndexState != null && groupIndex >= 0) {
        LaunchedEffect(isPressed) {
            if (isPressed) {
                groupPressedIndexState.intValue = groupIndex
            } else if (groupPressedIndexState.intValue == groupIndex) {
                groupPressedIndexState.intValue = -1
            }
        }
        androidx.compose.runtime.DisposableEffect(groupPressedIndexState, groupIndex) {
            onDispose {
                if (groupPressedIndexState.intValue == groupIndex) {
                    groupPressedIndexState.intValue = -1
                }
            }
        }
    }

    val activeGroupIdx = groupPressedIndexState?.intValue ?: -1
    val siblingPressed = activeGroupIdx >= 0 && groupIndex >= 0 && activeGroupIdx != groupIndex
    val siblingPushDir = if (siblingPressed) {
        if (groupIndex < activeGroupIdx) -1f else 1f
    } else 0f

    val rawTopStart by animateDpAsState(
        targetValue = if (isPressed) 12.dp else topStart,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 330f),
        label = "split_ts"
    )
    val rawBottomStart by animateDpAsState(
        targetValue = if (isPressed) 12.dp else bottomStart,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 330f),
        label = "split_bs"
    )
    val rawTopEnd by animateDpAsState(
        targetValue = if (isPressed) 12.dp else topEnd,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 330f),
        label = "split_te"
    )
    val rawBottomEnd by animateDpAsState(
        targetValue = if (isPressed) 12.dp else bottomEnd,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 330f),
        label = "split_be"
    )
    val animTopStart = rawTopStart.coerceAtLeast(0.dp)
    val animBottomStart = rawBottomStart.coerceAtLeast(0.dp)
    val animTopEnd = rawTopEnd.coerceAtLeast(0.dp)
    val animBottomEnd = rawBottomEnd.coerceAtLeast(0.dp)
    val scaleXAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.035f
            siblingPressed -> 0.97f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 320f),
        label = "split_sx"
    )
    val scaleYAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> 1.07f
            siblingPressed -> 0.985f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 320f),
        label = "split_sy"
    )
    val density = LocalDensity.current
    val pushShiftPx by animateFloatAsState(
        targetValue = with(density) { siblingPushDir * 3.5.dp.toPx() },
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 340f),
        label = "split_push"
    )
    val animBg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(durationMillis = 180),
        label = "split_bg"
    )

    val taggedModifier = (if (testTag != null) modifier.testTag(testTag) else modifier)
        .semantics {
            role = Role.Button
        }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(
            topStart = animTopStart,
            bottomStart = animBottomStart,
            topEnd = animTopEnd,
            bottomEnd = animBottomEnd
        ),
        color = if (hasLiveGlass) Color.Transparent else animBg.copy(alpha = animBg.alpha * safeBackdropAlpha),
        border = if (hasLiveGlass || safeBackdropAlpha <= 0.05f) null else BorderStroke(1.dp, borderBrush),
        shadowElevation = if (hasLiveGlass || safeBackdropAlpha <= 0.5f) 0.dp else shadowElevation,
        modifier = taggedModifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
            .graphicsLayer {
                scaleX = scaleXAnim
                scaleY = scaleYAnim
                translationX = pushShiftPx
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (hasLiveGlass && safeBackdropAlpha > 0.005f) {
                ExpressiveLiquidGlassBackdrop(
                    glassHost = glassHost,
                    topStart = animTopStart,
                    topEnd = animTopEnd,
                    bottomEnd = animBottomEnd,
                    bottomStart = animBottomStart,
                    glassTint = animBg,
                    fallbackColor = animBg,
                    borderBrush = borderBrush,
                    liveTintAlpha = liveTintAlpha,
                    layerAlpha = safeBackdropAlpha
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}
