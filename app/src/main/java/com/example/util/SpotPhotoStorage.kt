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
import java.util.UUID
import kotlin.math.max

/**
 * Persists user-selected or camera-captured parking spot photos into app-private permanent storage
 * (filesDir/spot_photos) with EXIF orientation normalization and configurable 70% JPEG compression.
 * Supports up to [MAX_PHOTOS_PER_SPOT] photos per parking spot entry via newline-delimited URIs.
 */
object SpotPhotoStorage {
    const val PHOTOS_DIR = "spot_photos"
    const val MAX_PHOTOS_PER_SPOT = 3
    const val PREFS_NAME = "pixel_parking_prefs"
    const val KEY_IMAGE_COMPRESSION_ENABLED = "image_compression_enabled"
    const val DEFAULT_IMAGE_COMPRESSION_ENABLED = true
    const val JPEG_QUALITY_COMPRESSED = 70
    const val JPEG_QUALITY_ORIGINAL = 100

    private const val CAMERA_TMP_DIR = "camera_captures"
    private const val MAX_DIMENSION_COMPRESSED_PX = 2400
    private const val MAX_DIMENSION_UNCOMPRESSED_PX = 4096
    private const val URI_DELIMITER = "\n"

    /**
     * Parses a single or newline-delimited multi-photo URI field into a clean list (up to 3 URIs).
     * 100% backward-compatible with legacy single-URI entries.
     */
    fun parsePhotoUris(encoded: String?): List<String> {
        if (encoded.isNullOrBlank()) return emptyList()
        return encoded
            .split(URI_DELIMITER)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_PHOTOS_PER_SPOT)
    }

    /**
     * Encodes up to [MAX_PHOTOS_PER_SPOT] photo URIs into a single DB column string, or null if empty.
     */
    fun encodePhotoUris(uris: List<String>): String? {
        val cleaned = uris
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_PHOTOS_PER_SPOT)
        return if (cleaned.isEmpty()) null else cleaned.joinToString(URI_DELIMITER)
    }

    /**
     * Returns whether image compression (70% quality) is enabled in app preferences (default ON).
     */
    fun isImageCompressionEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_IMAGE_COMPRESSION_ENABLED, DEFAULT_IMAGE_COMPRESSION_ENABLED)
    }

    /**
     * Creates a temporary File + FileProvider content:// URI suitable for ActivityResultContracts.TakePicture().
     */
    fun createCameraCaptureTarget(context: Context): Pair<File, Uri> {
        val cacheSubDir = File(context.cacheDir, CAMERA_TMP_DIR)
        if (!cacheSubDir.exists()) cacheSubDir.mkdirs()
        val uniqueSuffix = UUID.randomUUID().toString().take(8)
        val tempFile = File(cacheSubDir, "capture_${System.currentTimeMillis()}_$uniqueSuffix.jpg")
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return tempFile to contentUri
    }

    /**
     * Imports a photo from a Photo Picker content:// URI into permanent app-private storage.
     * When [compressTo70Percent] is true, compresses the photo to 70% JPEG quality.
     * When false, preserves full original image quality.
     * Returns a permanent file:// URI string, or null on failure.
     */
    suspend fun persistPhotoFromUri(
        context: Context,
        sourceUri: Uri,
        compressTo70Percent: Boolean = isImageCompressionEnabled(context)
    ): String? = withContext(Dispatchers.IO) {
        try {
            val orientation = readExifOrientationFromUri(context, sourceUri)

            // When compression is disabled and no EXIF rotation is needed, preserve original bytes losslessly
            if (!compressTo70Percent && !needsExifTransform(orientation)) {
                val copied = copyStreamToPhotosDir(context, sourceUri)
                if (copied != null) return@withContext copied
            }

            val maxDim = if (compressTo70Percent) MAX_DIMENSION_COMPRESSED_PX else MAX_DIMENSION_UNCOMPRESSED_PX
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            saveNormalizedBitmap(
                context = context,
                decoded = decoded,
                orientation = orientation,
                compressTo70Percent = compressTo70Percent
            )
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Deletes app-owned photo files under filesDir/spot_photos matching the given URI strings.
     */
    fun deletePhotoFiles(context: Context, uris: Collection<String>) {
        if (uris.isEmpty()) return
        val photosDirCanonical = runCatching { File(context.filesDir, PHOTOS_DIR).canonicalFile }.getOrNull() ?: return
        val prefix = photosDirCanonical.path + File.separator
        for (raw in uris) {
            for (single in parsePhotoUris(raw)) {
                runCatching {
                    val parsed = Uri.parse(single)
                    val path = if (parsed.scheme == "file" || parsed.scheme == null) (parsed.path ?: single) else null
                    if (!path.isNullOrBlank()) {
                        val file = File(path).canonicalFile
                        if (file.path.startsWith(prefix) && file.isFile) {
                            file.delete()
                        }
                    }
                }
            }
        }
    }

    /**
     * Deletes any files inside filesDir/spot_photos that are not referenced by any remaining spot URI.
     */
    fun cleanupOrphanedPhotos(context: Context, referencedEncodedUris: Collection<String?>) {
        val photosDir = File(context.filesDir, PHOTOS_DIR)
        if (!photosDir.exists() || !photosDir.isDirectory) return
        val referencedCanonicalPaths = mutableSetOf<String>()
        for (encoded in referencedEncodedUris) {
            for (single in parsePhotoUris(encoded)) {
                runCatching {
                    val parsed = Uri.parse(single)
                    val path = if (parsed.scheme == "file" || parsed.scheme == null) (parsed.path ?: single) else null
                    if (!path.isNullOrBlank()) {
                        referencedCanonicalPaths.add(File(path).canonicalPath)
                    }
                }
            }
        }
        photosDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                runCatching {
                    if (!referencedCanonicalPaths.contains(file.canonicalPath)) {
                        file.delete()
                    }
                }
            }
        }
    }

    /**
     * Imports a newly captured camera File into permanent app-private storage, applies EXIF rotation,
     * applies 70% JPEG compression if enabled, and always deletes the temporary capture file.
     */
    suspend fun persistPhotoFromCameraFile(
        context: Context,
        tempFile: File,
        compressTo70Percent: Boolean = isImageCompressionEnabled(context)
    ): String? = withContext(Dispatchers.IO) {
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

            // When compression is disabled and no EXIF rotation is needed, move/copy original file losslessly
            if (!compressTo70Percent && !needsExifTransform(orientation)) {
                val photosDir = File(context.filesDir, PHOTOS_DIR)
                if (!photosDir.exists()) photosDir.mkdirs()
                val outFile = createUniqueSpotPhotoFile(photosDir, "jpg")
                tempFile.inputStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
                return@withContext Uri.fromFile(outFile).toString()
            }

            val maxDim = if (compressTo70Percent) MAX_DIMENSION_COMPRESSED_PX else MAX_DIMENSION_UNCOMPRESSED_PX
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                ?: return@withContext null

            saveNormalizedBitmap(
                context = context,
                decoded = decoded,
                orientation = orientation,
                compressTo70Percent = compressTo70Percent
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    /**
     * Loads a downsampled Bitmap for UI display (thumbnails or full-screen viewer).
     * Safely handles either a single URI or an encoded multi-URI string (uses first URI).
     */
    suspend fun decodeBitmapForDisplay(
        context: Context,
        photoUriString: String?,
        maxDimensionPx: Int = 900
    ): Bitmap? = withContext(Dispatchers.IO) {
        val singleUriString = parsePhotoUris(photoUriString).firstOrNull() ?: return@withContext null
        try {
            val uri = Uri.parse(singleUriString)
            when (uri.scheme) {
                "file", null -> {
                    val path = uri.path ?: singleUriString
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

    private fun copyStreamToPhotosDir(context: Context, sourceUri: Uri): String? {
        return try {
            val mime = context.contentResolver.getType(sourceUri)?.lowercase().orEmpty()
            val ext = when {
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                else -> "jpg"
            }
            val photosDir = File(context.filesDir, PHOTOS_DIR)
            if (!photosDir.exists()) photosDir.mkdirs()
            val outFile = createUniqueSpotPhotoFile(photosDir, ext)
            val copiedBytes = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    val count = input.copyTo(output)
                    output.flush()
                    count
                }
            } ?: 0L
            if (copiedBytes > 0L && outFile.exists()) {
                Uri.fromFile(outFile).toString()
            } else {
                runCatching { outFile.delete() }
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveNormalizedBitmap(
        context: Context,
        decoded: Bitmap,
        orientation: Int,
        compressTo70Percent: Boolean
    ): String? {
        var working = applyExifOrientation(decoded, orientation)
        val maxDim = if (compressTo70Percent) MAX_DIMENSION_COMPRESSED_PX else MAX_DIMENSION_UNCOMPRESSED_PX
        val longestSide = max(working.width, working.height)
        if (longestSide > maxDim) {
            val scale = maxDim.toFloat() / longestSide.toFloat()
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
        val outFile = createUniqueSpotPhotoFile(photosDir, "jpg")
        val jpegQuality = if (compressTo70Percent) JPEG_QUALITY_COMPRESSED else JPEG_QUALITY_ORIGINAL
        FileOutputStream(outFile).use { fos ->
            working.compress(Bitmap.CompressFormat.JPEG, jpegQuality, fos)
            fos.flush()
        }
        working.recycle()
        return Uri.fromFile(outFile).toString()
    }

    private fun createUniqueSpotPhotoFile(photosDir: File, ext: String): File {
        val uniqueSuffix = UUID.randomUUID().toString().take(8)
        return File(photosDir, "spot_${System.currentTimeMillis()}_$uniqueSuffix.$ext")
    }

    private fun needsExifTransform(orientation: Int): Boolean {
        return orientation != ExifInterface.ORIENTATION_NORMAL &&
            orientation != ExifInterface.ORIENTATION_UNDEFINED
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
