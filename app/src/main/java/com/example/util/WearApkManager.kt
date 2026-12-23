package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.BuildConfig
import java.io.File
import java.io.FileOutputStream

object WearApkManager {

    private const val ASSET_FILE_NAME = "wear-release.apk"
    const val DEFAULT_WEAR_APP_VERSION = "1.2"

    @Volatile
    private var cachedWearVersion: String? = null

    fun getWearAppVersion(context: Context): String {
        cachedWearVersion?.let { return it }
        val resolved = try {
            val wearCacheDir = File(context.cacheDir, "wear_temp")
            wearCacheDir.mkdirs()
            val tempFile = File(wearCacheDir, "temp_version_check.apk")
            try {
                context.assets.open(ASSET_FILE_NAME).use { input ->
                    FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                }
                val packageInfo = context.packageManager.getPackageArchiveInfo(tempFile.absolutePath, 0)
                packageInfo?.versionName ?: DEFAULT_WEAR_APP_VERSION
            } finally {
                runCatching { tempFile.delete() }
            }
        } catch (_: Exception) {
            DEFAULT_WEAR_APP_VERSION
        }
        cachedWearVersion = resolved
        return resolved
    }

    fun getExportFileName(context: Context): String {
        val version = getWearAppVersion(context)
        return "PixelParking-Wear-v$version.apk"
    }

    /**
     * Checks if the wear-release.apk asset is bundled in the app.
     */
    fun isAssetAvailable(context: Context): Boolean {
        return try {
            context.assets.open(ASSET_FILE_NAME).use { true }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Gets formatted size string of the wear APK.
     */
    fun getApkSizeString(context: Context): String {
        return try {
            context.assets.openFd(ASSET_FILE_NAME).use { fd ->
                String.format("%.1f MB", fd.length.toDouble() / (1024 * 1024))
            }
        } catch (_: Exception) {
            try {
                context.assets.open(ASSET_FILE_NAME).use { stream ->
                    val bytes = stream.available()
                    String.format("%.1f MB", bytes.toDouble() / (1024 * 1024))
                }
            } catch (_: Exception) {
                "~16 MB"
            }
        }
    }

    /**
     * Exports the Wear OS APK directly into the user's public Downloads directory.
     */
    fun exportApkToDownloads(context: Context): Pair<Boolean, String> {
        return try {
            val fileName = getExportFileName(context)
            context.assets.open(ASSET_FILE_NAME).use { inputStream ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resolver = context.contentResolver
                    val contentValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }

                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                        ?: return Pair(false, "Could not create file in Downloads")

                    try {
                        val out = resolver.openOutputStream(uri)
                        if (out == null) {
                            runCatching { resolver.delete(uri, null, null) }
                            return Pair(false, "Could not write to Downloads")
                        }
                        out.use { outputStream ->
                            inputStream.copyTo(outputStream)
                        }

                        contentValues.clear()
                        contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, contentValues, null, null)
                        Pair(true, "Saved to Downloads: $fileName")
                    } catch (e: Exception) {
                        runCatching { resolver.delete(uri, null, null) }
                        throw e
                    }
                } else {
                    val hasLegacyWritePerm = androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    val downloadsDir = if (hasLegacyWritePerm) {
                        @Suppress("DEPRECATION")
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    } else {
                        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir
                    }
                    downloadsDir.mkdirs()
                    val targetFile = File(downloadsDir, fileName)

                    FileOutputStream(targetFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                    Pair(true, "Saved to: ${targetFile.absolutePath}")
                }
            }
        } catch (e: Exception) {
            Pair(false, e.localizedMessage ?: "Failed to export APK")
        }
    }

    /**
     * Extracts the Wear OS APK to cache (safe to run on Dispatchers.IO) and returns the chooser Intent.
     */
    fun prepareShareChooserIntent(context: Context): Intent {
        val version = getWearAppVersion(context)
        val fileName = "PixelParking-Wear-v$version.apk"
        val wearCacheDir = File(context.cacheDir, "wear")
        wearCacheDir.mkdirs()
        val cacheFile = File(wearCacheDir, fileName)

        context.assets.open(ASSET_FILE_NAME).use { input ->
            FileOutputStream(cacheFile).use { output ->
                input.copyTo(output)
            }
        }

        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Pixel Parking Wear OS APK (v$version)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        return Intent.createChooser(shareIntent, "Sideload Wear OS APK via...").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Prepares the Wear OS APK in the app's cache and opens the Android Share sheet
     * so it can be sent directly to Easy Fire Tools, Bugjaeger, GeminiMan, Drive, etc.
     */
    fun shareApkForSideload(context: Context) {
        try {
            val chooser = prepareShareChooserIntent(context)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Error sharing APK: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }
}
