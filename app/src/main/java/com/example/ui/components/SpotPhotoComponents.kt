package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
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
 * Full-screen dark lightbox viewer for inspecting an attached parking spot photo.
 */
@Composable
fun SpotPhotoLightboxDialog(
    photoUri: String,
    contentDescription: String = "Parking spot photo",
    onDismiss: () -> Unit
) {
    val fullBitmap = rememberSpotImageBitmap(photoUri = photoUri, maxDimensionPx = 1800)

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
