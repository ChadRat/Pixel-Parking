package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.SpotPhotoStorage

@Composable
fun rememberSpotImageBitmap(
    photoUri: String?,
    maxDimensionPx: Int = 720
): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(photoUri, maxDimensionPx) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(photoUri, maxDimensionPx) {
        bitmap = if (photoUri.isNullOrBlank()) {
            null
        } else {
            SpotPhotoStorage.decodeBitmapForDisplay(
                context = context,
                photoUriString = photoUri,
                maxDimensionPx = maxDimensionPx
            )?.asImageBitmap()
        }
    }
    return bitmap
}

/**
 * Compact rounded thumbnail for a spot's attached photos (1 to 3), displaying a crisp count badge
 * when multiple images are attached and opening the swipeable lightbox on tap.
 */
@Composable
fun SpotPhotoThumbnailBadge(
    encodedPhotoUri: String?,
    spotId: Long,
    testTagPrefix: String,
    thumbnailSize: Dp = 40.dp,
    cornerRadius: Dp = 12.dp,
    contentDescription: String = "Parking spot photo",
    modifier: Modifier = Modifier
) {
    val photoUris = remember(encodedPhotoUri) { SpotPhotoStorage.parsePhotoUris(encodedPhotoUri) }
    if (photoUris.isEmpty()) return

    var showPhotoViewer by remember(encodedPhotoUri) { mutableStateOf(false) }
    val thumbBitmap = rememberSpotImageBitmap(
        photoUri = photoUris.first(),
        maxDimensionPx = 256
    )

    if (thumbBitmap != null) {
        Box(
            modifier = modifier
                .size(thumbnailSize)
                .clip(RoundedCornerShape(cornerRadius))
                .clickable { showPhotoViewer = true }
                .testTag("${testTagPrefix}_${spotId}")
        ) {
            Image(
                bitmap = thumbBitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (photoUris.size > 1) {
                Surface(
                    shape = RoundedCornerShape(topStart = 8.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    Text(
                        text = "+${photoUris.size - 1}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }

    if (showPhotoViewer) {
        SpotPhotoLightboxDialog(
            photoUris = photoUris,
            initialIndex = 0,
            contentDescription = contentDescription,
            onDismiss = { showPhotoViewer = false }
        )
    }
}

/**
 * Backward-compatible single/encoded URI overload for [SpotPhotoLightboxDialog].
 */
@Composable
fun SpotPhotoLightboxDialog(
    photoUri: String,
    contentDescription: String = "Parking spot photo",
    onDismiss: () -> Unit
) {
    val parsed = remember(photoUri) { SpotPhotoStorage.parsePhotoUris(photoUri) }
    if (parsed.isNotEmpty()) {
        SpotPhotoLightboxDialog(
            photoUris = parsed,
            initialIndex = 0,
            contentDescription = contentDescription,
            onDismiss = onDismiss
        )
    }
}

/**
 * Full-screen dark lightbox viewer supporting 1 to 3 swipeable parking spot photos.
 */
@Composable
fun SpotPhotoLightboxDialog(
    photoUris: List<String>,
    initialIndex: Int = 0,
    contentDescription: String = "Parking spot photo",
    onDismiss: () -> Unit
) {
    if (photoUris.isEmpty()) return
    val clampedInitial = initialIndex.coerceIn(0, photoUris.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = clampedInitial,
        pageCount = { photoUris.size }
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss)
                .padding(20.dp)
                .testTag("spot_photo_lightbox"),
            contentAlignment = Alignment.Center
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val fullBitmap = rememberSpotImageBitmap(
                    photoUri = photoUris[page],
                    maxDimensionPx = 1800
                )
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (fullBitmap != null) {
                        Image(
                            bitmap = fullBitmap,
                            contentDescription = contentDescription,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                        )
                    }
                }
            }

            if (photoUris.size > 1) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 28.dp, start = 4.dp)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${photoUris.size}",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(photoUris.size) { index ->
                        val isSelected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 10.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) Color.White else Color.White.copy(alpha = 0.38f)
                                )
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 24.dp, end = 4.dp)
                    .size(48.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("spot_photo_lightbox_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close photo viewer",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
