package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Persists user-selected or camera-captured parking spot photos into app-private permanent storage
 * (filesDir/spot_photos) with EXIF orientation normalization while preserving full crisp detail
 * for reliable display and complete full-image backups.
 */
object SpotPhotoStorage {
    const val PHOTOS_DIR = "spot_photos"
    private const val CAMERA_TMP_DIR = "camera_captures"
    private const val MAX_DIMENSION_PX = 2400
    private const val JPEG_QUALITY = 92

    /**
     * Creates a temporary File + FileProvider content:// URI suitable for ActivityResultContracts.TakePicture().
     */
    fun createCameraCaptureTarget(context: Context): Pair<File, Uri> {
        val cacheSubDir = File(context.cacheDir, CAMERA_TMP_DIR)
        if (!cacheSubDir.exists()) cacheSubDir.mkdirs()
        val tempFile = File(cacheSubDir, "capture_${System.currentTimeMillis()}.jpg")
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return tempFile to contentUri
    }

    /**
     * Imports a photo from a Photo Picker content:// URI into permanent app-private storage.
     * Returns a permanent file:// URI string, or null on failure.
     */
    suspend fun persistPhotoFromUri(context: Context, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val orientation = readExifOrientationFromUri(context, sourceUri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            saveNormalizedBitmap(context, decoded, orientation)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Imports a newly captured camera File into permanent app-private storage, applies EXIF rotation,
     * and deletes the temporary capture file.
     */
    suspend fun persistPhotoFromCameraFile(context: Context, tempFile: File): String? = withContext(Dispatchers.IO) {
        try {
            if (!tempFile.exists() || tempFile.length() <= 0L) return@withContext null
            val orientation = try {
                ExifInterface(tempFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } catch (_: Throwable) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                ?: return@withContext null

            val result = saveNormalizedBitmap(context, decoded, orientation)
            runCatching { tempFile.delete() }
            result
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Loads a downsampled Bitmap for UI display (thumbnails or full-screen viewer).
     */
    suspend fun decodeBitmapForDisplay(
        context: Context,
        photoUriString: String?,
        maxDimensionPx: Int = 900
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (photoUriString.isNullOrBlank()) return@withContext null
        try {
            val uri = Uri.parse(photoUriString)
            when (uri.scheme) {
                "file", null -> {
                    val path = uri.path ?: photoUriString
                    val file = File(path)
                    if (!file.exists() || file.length() <= 0L) return@withContext null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
                    }
                    val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@withContext null
                    val orientation = runCatching {
                        ExifInterface(file.absolutePath).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                    applyExifOrientation(bmp, orientation)
                }
                "content" -> {
                    val orientation = readExifOrientationFromUri(context, uri)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, bounds)
                    }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
                    }
                    val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    } ?: return@withContext null
                    applyExifOrientation(bmp, orientation)
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveNormalizedBitmap(context: Context, decoded: Bitmap, orientation: Int): String? {
        var working = applyExifOrientation(decoded, orientation)
        val longestSide = max(working.width, working.height)
        if (longestSide > MAX_DIMENSION_PX) {
            val scale = MAX_DIMENSION_PX.toFloat() / longestSide.toFloat()
            val targetW = (working.width * scale).toInt().coerceAtLeast(1)
            val targetH = (working.height * scale).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(working, targetW, targetH, true)
            if (scaled !== working) {
                working.recycle()
                working = scaled
            }
        }

        val photosDir = File(context.filesDir, PHOTOS_DIR)
        if (!photosDir.exists()) photosDir.mkdirs()
        val outFile = File(photosDir, "spot_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            working.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            fos.flush()
        }
        working.recycle()
        return Uri.fromFile(outFile).toString()
    }

    private fun readExifOrientationFromUri(context: Context, uri: Uri): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } else {
                ExifInterface.ORIENTATION_NORMAL
            }
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) {
                bitmap.recycle()
            }
            rotated
        } catch (_: Throwable) {
            bitmap
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var halfW = width / 2
        var halfH = height / 2
        while (halfW / inSampleSize >= maxDim || halfH / inSampleSize >= maxDim) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
