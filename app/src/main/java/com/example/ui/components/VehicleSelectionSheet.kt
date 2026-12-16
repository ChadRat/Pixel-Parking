package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.model.VehicleType
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.HapticHelper
import kotlinx.coroutines.delay

private val HERO_CAR_DRAWABLES = intArrayOf(
    R.drawable.vehicle_hero_car_0, // Suzuki Swift
    R.drawable.vehicle_hero_car_1, // Compact Hatchback
    R.drawable.vehicle_hero_car_2, // Toyota Yaris
    R.drawable.vehicle_hero_car_3, // Mitsubishi Lancer Evo X
    R.drawable.vehicle_hero_car_4, // Mitsubishi Lancer Evo IX
    R.drawable.vehicle_hero_car_5, // Toyota Auris
    R.drawable.vehicle_hero_car_6  // Mitsubishi Colt
)

private val CARD_CAR_DRAWABLES = intArrayOf(
    R.drawable.vehicle_card_car_0, // Suzuki Swift
    R.drawable.vehicle_card_car_1, // Compact Hatchback
    R.drawable.vehicle_card_car_2, // Toyota Yaris
    R.drawable.vehicle_card_car_3, // Mitsubishi Lancer Evo X
    R.drawable.vehicle_card_car_4, // Mitsubishi Lancer Evo IX
    R.drawable.vehicle_card_car_5, // Toyota Auris
    R.drawable.vehicle_card_car_6  // Mitsubishi Colt
)

/**
 * Vehicle Type Selection Bottom Sheet.
 * Matches the exact hero banner, cycling car showcase (cycles every 3 seconds through all 7 cars
 * in lockstep between the hero banner and the Car card), dual Car / Motorcycle multi-select cards
 * (allowing Car only, Motorcycle only, or Both), and strong tactile/engine haptics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleSelectionSheet(
    initialVehicleType: VehicleType,
    isFirstTimePrompt: Boolean,
    onConfirm: (VehicleType) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isDark = LocalIsDarkTheme.current
    val isGreek = strings.languageSection == "Γλώσσα"
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // On very first prompt, start with both unselected so a single tap picks Car or Motorcycle,
    // and tapping both selects Both seamlessly. When reopened from Settings, pre-populate saved choice.
    var carSelected by remember(initialVehicleType, isFirstTimePrompt) {
        mutableStateOf(if (isFirstTimePrompt) false else initialVehicleType.includesCar)
    }
    var motorcycleSelected by remember(initialVehicleType, isFirstTimePrompt) {
        mutableStateOf(if (isFirstTimePrompt) false else initialVehicleType.includesMotorcycle)
    }

    // Synchronized 3-second showcase cycle through all 7 cars, looping smoothly back to index 0
    var activeCarIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000L)
            activeCarIndex = (activeCarIndex + 1) % HERO_CAR_DRAWABLES.size
        }
    }

    val hasAnySelection = carSelected || motorcycleSelected
    val smoothEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    // Exact deep indigo pill matching the hero artwork in dark mode, harmonized with theme in light mode
    val heroPillColor = if (isDark) Color(0xFF2B3863) else MaterialTheme.colorScheme.primaryContainer
    val heroPillTextColor = if (isDark) Color(0xFFE6ECFF) else MaterialTheme.colorScheme.onPrimaryContainer

    ModalBottomSheet(
        onDismissRequest = {
            HapticHelper.performFloorButtonClick(context)
            onDismiss()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vehicle_selection_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Wavy Hero Banner with synchronized 3-second car cycling & overlapping localized pill
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .widthIn(max = 264.dp)
                    .aspectRatio(560f / 355f),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = activeCarIndex,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(520, easing = smoothEase)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(520, easing = smoothEase)))
                            .togetherWith(
                                fadeOut(animationSpec = tween(420, easing = smoothEase)) +
                                    scaleOut(targetScale = 0.99f, animationSpec = tween(420, easing = smoothEase))
                            )
                    },
                    label = "vehicle_hero_car_cycle"
                ) { carIdx ->
                    Image(
                        painter = painterResource(id = HERO_CAR_DRAWABLES[carIdx]),
                        contentDescription = strings.vehicleSelectionPill,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Localized pill overlay sitting flush on the exact bottom pill position of the hero banner
                Surface(
                    shape = RoundedCornerShape(percent = 50),
                    color = heroPillColor,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.69f)
                        .height(38.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.vehicleSelectionPill,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = heroPillTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 2. Title & Subtitle matching the exact reference layout
            Text(
                text = strings.vehicleSelectionTitle,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = strings.vehicleSelectionSubtitle,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // 3. Dual Vehicle Selection Cards (Car | Motorcycle) — supports choosing Car, Motorcycle, or Both
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VehicleChoiceCard(
                    title = if (isGreek) "Αυτοκίνητο" else "Car",
                    isSelected = carSelected,
                    onClick = {
                        val nextState = !carSelected
                        carSelected = nextState
                        if (nextState) {
                            // Sports car engine ignition + rev sound translated into tactile vibration!
                            HapticHelper.performSportsCarEngineHaptic(context)
                        } else {
                            HapticHelper.performFloorButtonClick(context)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vehicle_choice_car_card")
                ) {
                    AnimatedContent(
                        targetState = activeCarIndex,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(520, easing = smoothEase)) +
                                slideInHorizontally(
                                    animationSpec = tween(520, easing = smoothEase),
                                    initialOffsetX = { fullWidth -> (fullWidth * 0.14f).toInt() }
                                ) +
                                scaleIn(initialScale = 0.96f, animationSpec = tween(520, easing = smoothEase)))
                                .togetherWith(
                                    fadeOut(animationSpec = tween(420, easing = smoothEase)) +
                                        slideOutHorizontally(
                                            animationSpec = tween(420, easing = smoothEase),
                                            targetOffsetX = { fullWidth -> -(fullWidth * 0.14f).toInt() }
                                        ) +
                                        scaleOut(targetScale = 0.96f, animationSpec = tween(420, easing = smoothEase))
                                )
                        },
                        label = "vehicle_card_car_cycle"
                    ) { carIdx ->
                        Image(
                            painter = painterResource(id = CARD_CAR_DRAWABLES[carIdx]),
                            contentDescription = if (isGreek) "Αυτοκίνητο" else "Car",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                VehicleChoiceCard(
                    title = if (isGreek) "Μοτοσυκλέτα" else "Motorcycle",
                    isSelected = motorcycleSelected,
                    onClick = {
                        val nextState = !motorcycleSelected
                        motorcycleSelected = nextState
                        if (nextState) {
                            HapticHelper.performMotorcycleEngineHaptic(context)
                        } else {
                            HapticHelper.performFloorButtonClick(context)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vehicle_choice_moto_card")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.vehicle_card_moto),
                        contentDescription = if (isGreek) "Μοτοσυκλέτα" else "Motorcycle",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Subtle helper pill when both are selected (or compact hint that both can be picked)
            AnimatedContent(
                targetState = carSelected && motorcycleSelected,
                transitionSpec = {
                    fadeIn(tween(260)) togetherWith fadeOut(tween(200))
                },
                label = "vehicle_both_hint"
            ) { bothActive ->
                Text(
                    text = if (bothActive) {
                        strings.vehicleSelectionBothSelectedHint
                    } else {
                        strings.vehicleSelectionMultiSelectHint
                    },
                    fontSize = 12.sp,
                    fontWeight = if (bothActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (bothActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    },
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 4. Bottom Action Row: Cancel (dark neutral pill) + Confirm (primary filled pill)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        HapticHelper.performFloorButtonClick(context)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("vehicle_selection_cancel_btn")
                ) {
                    Text(
                        text = strings.cancel,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = {
                        val resolved = if (hasAnySelection) {
                            VehicleType.fromSelection(carSelected, motorcycleSelected)
                        } else {
                            VehicleType.CAR
                        }
                        HapticHelper.performVehicleConfirmHaptic(context)
                        onConfirm(resolved)
                    },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.38f)
                        .height(54.dp)
                        .testTag("vehicle_selection_confirm_btn")
                ) {
                    Text(
                        text = strings.confirm,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun VehicleChoiceCard(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artwork: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.955f
            isSelected -> 1.015f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "vehicle_card_scale"
    )

    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(durationMillis = 260),
        label = "vehicle_card_bg"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
        },
        animationSpec = tween(durationMillis = 240),
        label = "vehicle_card_border"
    )

    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.2.dp else 1.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "vehicle_card_border_w"
    )

    val shape = RoundedCornerShape(22.dp)

    Surface(
        shape = shape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp),
                    contentAlignment = Alignment.Center
                ) {
                    artwork()
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            // Crisp animated selection badge in top-right corner
            AnimatedVisibility(
                visible = isSelected,
                enter = fadeIn(tween(180)) + scaleIn(
                    initialScale = 0.6f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.6f),
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
