package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.AutoParkApplication
import com.example.BuildConfig
import com.example.data.entity.BluetoothCarDevice
import com.example.data.entity.ParkingSpot
import com.example.data.repository.ParkingRepository
import com.example.geofence.GeofenceManager
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

enum class AutoBackupFrequency(val intervalMs: Long, val intervalDays: Long) {
    OFF(0L, 0L),
    DAILY(24L * 60L * 60L * 1000L, 1L),
    WEEKLY(7L * 24L * 60L * 60L * 1000L, 7L),
    MONTHLY(30L * 24L * 60L * 60L * 1000L, 30L)
}

class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? AutoParkApplication ?: return Result.success()
            val summary = BackupRestoreManager.performScheduledAutoBackup(applicationContext, app.repository)
            if (summary.success) Result.success() else Result.retry()
        } catch (_: Throwable) {
            Result.retry()
        }
    }
}

data class BackupExportSummary(
    val success: Boolean,
    val message: String,
    val spotsCount: Int = 0,
    val photosCount: Int = 0,
    val settingsCount: Int = 0,
    val devicesCount: Int = 0,
    val fileName: String = "",
    val driveSynced: Boolean = false
)

data class BackupRestoreSummary(
    val success: Boolean,
    val message: String,
    val spotsRestored: Int = 0,
    val photosRestored: Int = 0,
    val settingsRestored: Int = 0,
    val devicesRestored: Int = 0
)

/**
 * Full-fidelity streaming Backup & Restore manager for Pixel Parking.
 *
 * Reliably exports and imports:
 * 1. All application settings across all SharedPreferences stores with exact data types.
 * 2. All ParkingSpot history records with 100% complete, uncropped, full-resolution attached images
 *    (streamed directly via JsonWriter/JsonReader with SHA-256 verification and no 2MB truncation).
 * 3. All configured/monitored BluetoothCarDevice records.
 * 4. Automatic cloud sync to Google Drive appDataFolder when connected for automatic backups.
 */
object BackupRestoreManager {

    const val BACKUP_FORMAT_ID = "PIXEL_PARKING_BACKUP"
    const val CURRENT_SCHEMA_VERSION = 2
    const val KEY_AUTO_BACKUP_FREQUENCY = "auto_backup_frequency"
    const val KEY_LAST_AUTO_BACKUP_TIME = "last_auto_backup_timestamp"
    private const val AUTO_BACKUP_WORK_NAME = "pixel_parking_periodic_auto_backup"
    private const val MAX_PHOTO_BYTES = 32 * 1024 * 1024 // 32 MB per full-resolution image

    private val backupMutex = Mutex()

    private val PREF_FILE_NAMES = listOf(
        "pixel_parking_prefs",
        "pixel_parking_badge_prefs",
        GeofenceManager.PREFS_NAME,
        "autopark_prefs",
        "parking_app_prefs",
        "pixel_parking_whats_new"
    )

    private val ALLOWED_PREF_SET: Set<String> = PREF_FILE_NAMES.toSet()

    fun getSavedAutoBackupFrequency(context: Context): AutoBackupFrequency {
        val prefs = context.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_AUTO_BACKUP_FREQUENCY, AutoBackupFrequency.OFF.name) ?: AutoBackupFrequency.OFF.name
        return try {
            AutoBackupFrequency.valueOf(raw)
        } catch (_: Exception) {
            AutoBackupFrequency.OFF
        }
    }

    fun getLastAutoBackupTimestamp(context: Context): Long {
        val prefs = context.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)
        return prefs.getLong(KEY_LAST_AUTO_BACKUP_TIME, 0L)
    }

    fun scheduleOrCancelAutoBackup(context: Context, frequency: AutoBackupFrequency) {
        try {
            val workManager = WorkManager.getInstance(context)
            if (frequency == AutoBackupFrequency.OFF) {
                workManager.cancelUniqueWork(AUTO_BACKUP_WORK_NAME)
            } else {
                val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(
                    frequency.intervalDays,
                    TimeUnit.DAYS
                ).build()
                workManager.enqueueUniquePeriodicWork(
                    AUTO_BACKUP_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            }
        } catch (_: Throwable) {
            // Ignore if WorkManager is not initialized in unit test environments
        }
    }

    /**
     * Checks on app startup whether an automatic backup is due according to the user's schedule,
     * and executes it if the interval has elapsed (including Google Drive auto-sync when connected).
     */
    suspend fun checkAndRunAutoBackupOnStartup(
        context: Context,
        repository: ParkingRepository
    ) {
        val frequency = getSavedAutoBackupFrequency(context)
        scheduleOrCancelAutoBackup(context, frequency)
        if (frequency == AutoBackupFrequency.OFF) return

        val lastRun = getLastAutoBackupTimestamp(context)
        val now = System.currentTimeMillis()
        if (lastRun <= 0L || (now - lastRun) >= frequency.intervalMs) {
            performScheduledAutoBackup(context, repository)
        } else if (GoogleDriveBackupManager.isConnectedAndAutoEnabled(context)) {
            val driveStatus = GoogleDriveBackupManager.getStatus(context)
            if (driveStatus.lastBackupTimestamp <= 0L || (now - driveStatus.lastBackupTimestamp) >= frequency.intervalMs) {
                GoogleDriveBackupManager.uploadBackupToDrive(context, repository)
            }
        }
    }

    /**
     * Executes an automatic backup, writing to internal auto_backups storage, Downloads,
     * and Google Drive appDataFolder (when Google Drive automatic backup is connected & enabled).
     */
    suspend fun performScheduledAutoBackup(
        context: Context,
        repository: ParkingRepository
    ): BackupExportSummary {
        val localSummary = backupMutex.withLock {
            var tempFile: File? = null
            try {
                // 1. Stream directly to app-local auto_backups directory (always reliable without permissions)
                val autoDir = File(context.filesDir, "auto_backups").apply { mkdirs() }
                tempFile = File(autoDir, "PixelParking-AutoBackup-${System.nanoTime()}.tmp")
                val latestFile = File(autoDir, "PixelParking-AutoBackup-Latest.json")

                val summary = BufferedOutputStream(FileOutputStream(tempFile)).use { out ->
                    writeBackupJsonToStream(context, repository, out)
                }
                if (!summary.success) {
                    return@withLock summary
                }
                if (latestFile.exists()) latestFile.delete()
                if (!tempFile.renameTo(latestFile)) {
                    tempFile.copyTo(latestFile, overwrite = true)
                    runCatching { tempFile.delete() }
                }

                // Commit last-run timestamp only AFTER local backup succeeded
                val prefs = context.getSharedPreferences("pixel_parking_prefs", Context.MODE_PRIVATE)
                prefs.edit().putLong(KEY_LAST_AUTO_BACKUP_TIME, System.currentTimeMillis()).commit()

                // 2. Also export to Downloads folder for easy user access (streaming copy from latestFile)
                copyBackupFileToDownloads(context, latestFile, summary.fileName)
                summary
            } catch (e: Exception) {
                BackupExportSummary(
                    success = false,
                    message = e.localizedMessage ?: "Automatic backup failed"
                )
            } finally {
                runCatching { if (tempFile?.exists() == true) tempFile.delete() }
            }
        }

        if (!localSummary.success) return localSummary

        // 3. If Google Drive is connected for automatic backups, upload outside backupMutex
        //    (preserving strict driveMutex -> backupMutex lock ordering)
        var driveSynced = false
        if (GoogleDriveBackupManager.isConnectedAndAutoEnabled(context)) {
            val driveSummary = GoogleDriveBackupManager.uploadBackupToDrive(context, repository)
            driveSynced = driveSummary.success
        }

        return localSummary.copy(
            success = true,
            fileName = "PixelParking-AutoBackup-Latest.json",
            driveSynced = driveSynced,
            message = if (driveSynced) {
                "Automatic backup saved locally & to Google Drive"
            } else {
                "Automatic backup completed"
            }
        )
    }

    fun generateDefaultBackupFileName(timestampMs: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US)
        val dateStr = formatter.format(Date(timestampMs))
        return "PixelParking-Backup-$dateStr.json"
    }

    /**
     * Streams all app settings, parking history with complete full-resolution images,
     * and monitored Bluetooth vehicles directly into [outputStream] using JsonWriter
     * so even large multi-photo archives never exhaust memory.
     */
    suspend fun writeBackupJsonToStream(
        context: Context,
        repository: ParkingRepository,
        outputStream: OutputStream
    ): BackupExportSummary {
        val now = System.currentTimeMillis()
        var totalSettingsCount = 0
        var totalPhotosCount = 0

        val allSpots = repository.getAllSpotsDirect()
        val allDevices = repository.getAllDevicesDirect()

        val writer = JsonWriter(OutputStreamWriter(outputStream, Charsets.UTF_8))
        writer.beginObject()
        writer.name("backupFormat").value(BACKUP_FORMAT_ID)
        writer.name("schemaVersion").value(CURRENT_SCHEMA_VERSION)
        writer.name("appVersionName").value(BuildConfig.VERSION_NAME)
        writer.name("appVersionCode").value(BuildConfig.VERSION_CODE)
        writer.name("exportedAtTimestamp").value(now)

        // 1. Export all SharedPreferences files with exact value types
        writer.name("preferences").beginObject()
        for (prefName in PREF_FILE_NAMES) {
            val prefs = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            val allEntries = prefs.all
            writer.name(prefName).beginObject()
            for ((key, value) in allEntries) {
                if (key.isNullOrBlank() || value == null) continue
                if (prefName == "pixel_parking_prefs" && key in GoogleDriveBackupManager.PROTECTED_PREF_KEYS) {
                    continue
                }
                when (value) {
                    is Boolean -> {
                        writer.name(key).beginObject()
                        writer.name("type").value("boolean")
                        writer.name("value").value(value)
                        writer.endObject()
                        totalSettingsCount++
                    }
                    is Int -> {
                        writer.name(key).beginObject()
                        writer.name("type").value("int")
                        writer.name("value").value(value)
                        writer.endObject()
                        totalSettingsCount++
                    }
                    is Long -> {
                        writer.name(key).beginObject()
                        writer.name("type").value("long")
                        writer.name("value").value(value)
                        writer.endObject()
                        totalSettingsCount++
                    }
                    is Float -> {
                        writer.name(key).beginObject()
                        writer.name("type").value("float")
                        writer.name("value").value(value.toDouble())
                        writer.endObject()
                        totalSettingsCount++
                    }
                    is String -> {
                        writer.name(key).beginObject()
                        writer.name("type").value("string")
                        writer.name("value").value(value)
                        writer.endObject()
                        totalSettingsCount++
                    }
                    is Set<*> -> {
                        writer.name(key).beginObject()
                        writer.name("type").value("string_set")
                        writer.name("value").beginArray()
                        value.filterIsInstance<String>().forEach { writer.value(it) }
                        writer.endArray()
                        writer.endObject()
                        totalSettingsCount++
                    }
                }
            }
            writer.endObject()
        }
        writer.endObject()

        // 2. Export all ParkingSpot records with COMPLETE full-resolution images + SHA-256 verification
        writer.name("parkingSpots").beginArray()
        for (spot in allSpots) {
            writer.beginObject()
            writer.name("id").value(spot.id)
            writer.name("latitude").value(spot.latitude)
            writer.name("longitude").value(spot.longitude)
            writer.name("altitude").value(spot.altitude)
            writer.name("accuracyMeters").value(spot.accuracyMeters.toDouble())
            writer.name("address").value(spot.address)
            writer.name("spotName").value(spot.spotName)
            writer.name("floorLevel").value(spot.floorLevel)
            writer.name("note").value(spot.note)

            val spotPhotoUris = SpotPhotoStorage.parsePhotoUris(spot.photoUri)
            if (spotPhotoUris.isNotEmpty()) {
                writer.name("photoUri").value(spot.photoUri)
                writer.name("photos").beginArray()
                for (uriStr in spotPhotoUris) {
                    val payload = readCompletePhotoBytes(context, uriStr)
                    writer.beginObject()
                    writer.name("uri").value(uriStr)
                    if (payload != null && payload.bytes.isNotEmpty()) {
                        writer.name("base64").value(Base64.encodeToString(payload.bytes, Base64.NO_WRAP))
                        writer.name("mimeType").value(payload.mimeType)
                        writer.name("ext").value(payload.extension)
                        writer.name("sizeBytes").value(payload.bytes.size.toLong())
                        writer.name("sha256").value(sha256Hex(payload.bytes))
                        totalPhotosCount++
                    }
                    writer.endObject()
                }
                writer.endArray()
            } else {
                writer.name("photoUri").nullValue()
            }

            writer.name("timestamp").value(spot.timestamp)
            writer.name("isAutoSaved").value(spot.isAutoSaved)
            if (spot.bluetoothDeviceName != null) {
                writer.name("bluetoothDeviceName").value(spot.bluetoothDeviceName)
            } else {
                writer.name("bluetoothDeviceName").nullValue()
            }
            if (spot.bluetoothDeviceAddress != null) {
                writer.name("bluetoothDeviceAddress").value(spot.bluetoothDeviceAddress)
            } else {
                writer.name("bluetoothDeviceAddress").nullValue()
            }
            if (spot.meterExpiryTimestamp != null) {
                writer.name("meterExpiryTimestamp").value(spot.meterExpiryTimestamp)
            } else {
                writer.name("meterExpiryTimestamp").nullValue()
            }
            writer.name("isActive").value(spot.isActive)
            writer.endObject()
        }
        writer.endArray()

        // 3. Export all BluetoothCarDevice records
        writer.name("bluetoothDevices").beginArray()
        for (dev in allDevices) {
            writer.beginObject()
            writer.name("address").value(dev.address)
            writer.name("name").value(dev.name)
            writer.name("isMonitoredCar").value(dev.isMonitoredCar)
            writer.name("lastConnectedTimestamp").value(dev.lastConnectedTimestamp)
            writer.name("deviceType").value(dev.deviceType)
            writer.name("isCustomRenamed").value(dev.isCustomRenamed)
            writer.name("originalName").value(dev.originalName)
            writer.endObject()
        }
        writer.endArray()

        writer.endObject()
        writer.flush()

        return BackupExportSummary(
            success = true,
            message = "Backup created",
            spotsCount = allSpots.size,
            photosCount = totalPhotosCount,
            settingsCount = totalSettingsCount,
            devicesCount = allDevices.size,
            fileName = generateDefaultBackupFileName(now)
        )
    }

    /**
     * Convenience wrapper producing a UTF-8 JSON string (kept for unit tests and compatibility).
     */
    suspend fun createBackupJson(
        context: Context,
        repository: ParkingRepository
    ): Pair<String, BackupExportSummary> {
        val baos = ByteArrayOutputStream()
        val summary = writeBackupJsonToStream(context, repository, baos)
        return Pair(baos.toString(Charsets.UTF_8.name()), summary)
    }

    /**
     * Streams the full backup JSON directly to a user-selected SAF document [targetUri].
     */
    suspend fun exportBackupToUri(
        context: Context,
        repository: ParkingRepository,
        targetUri: Uri
    ): BackupExportSummary = backupMutex.withLock {
        try {
            val outStream = context.contentResolver.openOutputStream(targetUri, "wt")
                ?: context.contentResolver.openOutputStream(targetUri)
                ?: return@withLock BackupExportSummary(
                    success = false,
                    message = "Could not open selected destination file"
                )
            val summary = BufferedOutputStream(outStream).use { buffered ->
                val result = writeBackupJsonToStream(context, repository, buffered)
                buffered.flush()
                result
            }
            summary.copy(
                success = true,
                message = "Backup exported (${summary.spotsCount} spots, ${summary.photosCount} photos, ${summary.settingsCount} settings)"
            )
        } catch (e: Exception) {
            BackupExportSummary(
                success = false,
                message = e.localizedMessage ?: "Failed to export backup"
            )
        }
    }

    /**
     * Saves the full backup file directly into the device's public Downloads folder using streaming I/O.
     */
    suspend fun exportBackupToDownloads(
        context: Context,
        repository: ParkingRepository
    ): BackupExportSummary = backupMutex.withLock {
        var tempFile: File? = null
        try {
            val backupDir = File(context.cacheDir, "backups").apply { mkdirs() }
            tempFile = File(backupDir, "downloads_export_${System.nanoTime()}.json")
            val summary = BufferedOutputStream(FileOutputStream(tempFile)).use { out ->
                writeBackupJsonToStream(context, repository, out)
            }
            if (!summary.success) {
                return@withLock summary
            }
            val savedOk = copyBackupFileToDownloads(context, tempFile, summary.fileName)
            if (!savedOk) {
                return@withLock BackupExportSummary(false, "Could not save backup file to Downloads")
            }
            summary.copy(
                success = true,
                message = "Saved to Downloads: ${summary.fileName}"
            )
        } catch (e: Exception) {
            BackupExportSummary(
                success = false,
                message = e.localizedMessage ?: "Failed to save backup to Downloads"
            )
        } finally {
            runCatching { tempFile?.delete() }
        }
    }

    private fun copyBackupFileToDownloads(context: Context, sourceFile: File, fileName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return false

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        BufferedInputStream(FileInputStream(sourceFile)).use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                        out.flush()
                    } ?: run {
                        runCatching { resolver.delete(uri, null, null) }
                        return false
                    }

                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                    true
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                downloadsDir.mkdirs()
                val targetFile = File(downloadsDir, fileName)
                BufferedInputStream(FileInputStream(sourceFile)).use { input ->
                    BufferedOutputStream(FileOutputStream(targetFile)).use { out ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                        out.flush()
                    }
                }
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Shares the backup file via the Android system share sheet so the user can save it to Drive, Email, etc.
     */
    suspend fun shareBackupFile(
        context: Context,
        repository: ParkingRepository
    ): BackupExportSummary = backupMutex.withLock {
        try {
            val backupDir = File(context.cacheDir, "backups").apply { mkdirs() }
            val fileName = generateDefaultBackupFileName()
            val cacheFile = File(backupDir, fileName)
            val summary = BufferedOutputStream(FileOutputStream(cacheFile)).use { out ->
                writeBackupJsonToStream(context, repository, out)
            }
            if (!summary.success) return@withLock summary

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                cacheFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Pixel Parking Backup ($fileName)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Export Pixel Parking Backup").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            summary.copy(fileName = fileName)
        } catch (e: Exception) {
            BackupExportSummary(
                success = false,
                message = e.localizedMessage ?: "Failed to share backup file"
            )
        }
    }

    /**
     * Imports and restores all settings, parking history (with full images), and Bluetooth vehicles from [sourceUri].
     * Transparently supports both plain `.json` and GZIP-compressed `.json.gz` backup files.
     */
    suspend fun importBackupFromUri(
        context: Context,
        repository: ParkingRepository,
        sourceUri: Uri,
        mergeHistory: Boolean = false
    ): BackupRestoreSummary = backupMutex.withLock {
        try {
            val rawStream = context.contentResolver.openInputStream(sourceUri)
                ?: return@withLock BackupRestoreSummary(
                    success = false,
                    message = "Could not read selected backup file"
                )
            val buffered = BufferedInputStream(rawStream, 64 * 1024)
            val effectiveStream: InputStream = try {
                buffered.mark(4)
                val b0 = buffered.read()
                val b1 = buffered.read()
                buffered.reset()
                if (b0 == 0x1f && b1 == 0x8b) {
                    GZIPInputStream(buffered)
                } else {
                    buffered
                }
            } catch (t: Throwable) {
                runCatching { buffered.close() }
                throw t
            }
            effectiveStream.use { stream ->
                importBackupFromStreamUnlocked(
                    context = context,
                    repository = repository,
                    inputStream = stream,
                    mergeHistory = mergeHistory
                )
            }
        } catch (e: Exception) {
            BackupRestoreSummary(
                success = false,
                message = e.localizedMessage ?: "Invalid or corrupted backup file"
            )
        }
    }

    /**
     * Parses a backup JSON string and restores all SharedPreferences, ParkingSpots, photos, and BluetoothCarDevices.
     */
    suspend fun importBackupFromJson(
        context: Context,
        repository: ParkingRepository,
        jsonString: String,
        mergeHistory: Boolean = false
    ): BackupRestoreSummary = backupMutex.withLock {
        val trimmed = jsonString.trim()
        if (trimmed.isEmpty()) {
            return@withLock BackupRestoreSummary(false, "Backup file is empty")
        }
        importBackupFromStreamUnlocked(
            context = context,
            repository = repository,
            inputStream = trimmed.byteInputStream(Charsets.UTF_8),
            mergeHistory = mergeHistory
        )
    }

    /**
     * Streaming JSON restore via JsonReader so archives containing dozens of full-resolution images
     * restore reliably with minimal RAM usage and complete SHA-256 verification.
     */
    suspend fun importBackupFromStream(
        context: Context,
        repository: ParkingRepository,
        inputStream: InputStream,
        mergeHistory: Boolean = false
    ): BackupRestoreSummary = backupMutex.withLock {
        importBackupFromStreamUnlocked(
            context = context,
            repository = repository,
            inputStream = inputStream,
            mergeHistory = mergeHistory
        )
    }

    private sealed class StagedPrefValue {
        data class BoolVal(val v: Boolean) : StagedPrefValue()
        data class IntVal(val v: Int) : StagedPrefValue()
        data class LongVal(val v: Long) : StagedPrefValue()
        data class FloatVal(val v: Float) : StagedPrefValue()
        data class StringVal(val v: String) : StagedPrefValue()
        data class StringSetVal(val v: Set<String>) : StagedPrefValue()
    }

    private suspend fun importBackupFromStreamUnlocked(
        context: Context,
        repository: ParkingRepository,
        inputStream: InputStream,
        mergeHistory: Boolean
    ): BackupRestoreSummary {
        val createdPhotoFiles = mutableListOf<File>()
        return try {
            var format = ""
            var hasPrefs = false
            var hasSpots = false
            var photosRestored = 0
            val stagedPrefs = linkedMapOf<String, LinkedHashMap<String, StagedPrefValue>>()
            val spotsList = mutableListOf<ParkingSpot>()
            val devicesList = mutableListOf<BluetoothCarDevice>()

            val reader = JsonReader(InputStreamReader(inputStream, Charsets.UTF_8))
            reader.isLenient = true
            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                return BackupRestoreSummary(false, "Backup file is empty or malformed")
            }

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "backupFormat" -> format = readNullableString(reader).orEmpty()
                    "preferences" -> {
                        if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            hasPrefs = true
                            parsePreferencesStaged(reader, stagedPrefs)
                        } else {
                            reader.skipValue()
                        }
                    }
                    "parkingSpots" -> {
                        if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                            hasSpots = true
                            val (parsedSpots, restoredPhotos) = parseParkingSpotsArray(context, reader, createdPhotoFiles)
                            spotsList.addAll(parsedSpots)
                            photosRestored += restoredPhotos
                        } else {
                            reader.skipValue()
                        }
                    }
                    "bluetoothDevices" -> {
                        if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                            devicesList.addAll(parseBluetoothDevicesArray(reader))
                        } else {
                            reader.skipValue()
                        }
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            if (format != BACKUP_FORMAT_ID && !hasPrefs && !hasSpots) {
                createdPhotoFiles.forEach { runCatching { it.delete() } }
                return BackupRestoreSummary(
                    success = false,
                    message = "Unrecognized backup file format"
                )
            }

            val idMap = repository.restoreBackupData(
                spots = spotsList,
                devices = devicesList,
                mergeWithExisting = mergeHistory
            )
            if (!mergeHistory) {
                val remainingUris = repository.getAllSpotsDirect().map { it.photoUri }
                SpotPhotoStorage.cleanupOrphanedPhotos(context, remainingUris)
            }

            // Commit staged preferences ONLY after the JSON parsed cleanly and DB restore succeeded,
            // remapping spot-ID-indexed preferences (pinned_spot_ids, max_dist_spot_*) using idMap.
            val settingsRestored = commitStagedPreferences(
                context = context,
                stagedPrefs = stagedPrefs,
                spotIdMap = idMap,
                mergeHistory = mergeHistory
            )

            BackupRestoreSummary(
                success = true,
                message = "Restored ${spotsList.size} spots ($photosRestored photos) and $settingsRestored settings",
                spotsRestored = spotsList.size,
                photosRestored = photosRestored,
                settingsRestored = settingsRestored,
                devicesRestored = devicesList.size
            )
        } catch (e: Exception) {
            createdPhotoFiles.forEach { runCatching { it.delete() } }
            BackupRestoreSummary(
                success = false,
                message = e.localizedMessage ?: "Failed to restore backup file"
            )
        }
    }

    private fun parsePreferencesStaged(
        reader: JsonReader,
        outStaged: MutableMap<String, LinkedHashMap<String, StagedPrefValue>>
    ) {
        reader.beginObject()
        while (reader.hasNext()) {
            val prefFileName = reader.nextName()
            if (prefFileName.isNullOrBlank() || prefFileName !in ALLOWED_PREF_SET || reader.peek() != JsonToken.BEGIN_OBJECT) {
                reader.skipValue()
                continue
            }
            val fileMap = outStaged.getOrPut(prefFileName) { linkedMapOf() }
            reader.beginObject()
            while (reader.hasNext()) {
                val key = reader.nextName()
                if (key.isNullOrBlank() || (prefFileName == "pixel_parking_prefs" && key in GoogleDriveBackupManager.PROTECTED_PREF_KEYS)) {
                    reader.skipValue()
                    continue
                }
                when (reader.peek()) {
                    JsonToken.BEGIN_OBJECT -> {
                        var entryType: String? = null
                        var boolVal: Boolean? = null
                        var longVal: Long? = null
                        var doubleVal: Double? = null
                        var strVal: String? = null
                        var setVal: MutableSet<String>? = null
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "type" -> entryType = readNullableString(reader)
                                "value" -> {
                                    when (reader.peek()) {
                                        JsonToken.BOOLEAN -> boolVal = reader.nextBoolean()
                                        JsonToken.NUMBER -> {
                                            val rawNum = reader.nextString()
                                            longVal = rawNum.toLongOrNull()
                                            doubleVal = rawNum.toDoubleOrNull()
                                        }
                                        JsonToken.STRING -> strVal = reader.nextString()
                                        JsonToken.BEGIN_ARRAY -> {
                                            val s = mutableSetOf<String>()
                                            reader.beginArray()
                                            while (reader.hasNext()) {
                                                val item = readNullableString(reader)
                                                if (item != null) s.add(item)
                                            }
                                            reader.endArray()
                                            setVal = s
                                        }
                                        else -> reader.skipValue()
                                    }
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        when (entryType) {
                            "boolean" -> if (boolVal != null) fileMap[key] = StagedPrefValue.BoolVal(boolVal)
                            "int" -> {
                                val v = longVal?.toInt() ?: doubleVal?.toInt()
                                if (v != null) fileMap[key] = StagedPrefValue.IntVal(v)
                            }
                            "long" -> {
                                val v = longVal ?: doubleVal?.toLong()
                                if (v != null) fileMap[key] = StagedPrefValue.LongVal(v)
                            }
                            "float" -> {
                                val v = doubleVal?.toFloat() ?: longVal?.toFloat()
                                if (v != null) fileMap[key] = StagedPrefValue.FloatVal(v)
                            }
                            "string" -> if (strVal != null) fileMap[key] = StagedPrefValue.StringVal(strVal)
                            "string_set" -> if (setVal != null) fileMap[key] = StagedPrefValue.StringSetVal(setVal)
                        }
                    }
                    JsonToken.BOOLEAN -> fileMap[key] = StagedPrefValue.BoolVal(reader.nextBoolean())
                    JsonToken.NUMBER -> {
                        val rawNum = reader.nextString()
                        val asLong = rawNum.toLongOrNull()
                        if (asLong != null && asLong in Int.MIN_VALUE..Int.MAX_VALUE) {
                            fileMap[key] = StagedPrefValue.IntVal(asLong.toInt())
                        } else if (asLong != null) {
                            fileMap[key] = StagedPrefValue.LongVal(asLong)
                        } else {
                            rawNum.toFloatOrNull()?.let { fileMap[key] = StagedPrefValue.FloatVal(it) }
                        }
                    }
                    JsonToken.STRING -> fileMap[key] = StagedPrefValue.StringVal(reader.nextString())
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
        reader.endObject()
    }

    private fun commitStagedPreferences(
        context: Context,
        stagedPrefs: Map<String, Map<String, StagedPrefValue>>,
        spotIdMap: Map<Long, Long>,
        mergeHistory: Boolean
    ): Int {
        var count = 0
        for ((prefFileName, entries) in stagedPrefs) {
            val prefs = context.getSharedPreferences(prefFileName, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            val isMainPrefs = prefFileName == "pixel_parking_prefs"

            // In replace mode, clear stale max_dist_spot_* keys before writing remapped ones
            if (isMainPrefs && !mergeHistory) {
                prefs.all.keys
                    .filter { it.startsWith("max_dist_spot_") }
                    .forEach { editor.remove(it) }
            }

            for ((key, value) in entries) {
                if (isMainPrefs && key == "pinned_spot_ids" && value is StagedPrefValue.StringSetVal) {
                    val remapped = value.v.mapNotNull { idStr ->
                        val oldId = idStr.toLongOrNull()
                        if (oldId != null) {
                            (spotIdMap[oldId] ?: oldId).toString()
                        } else {
                            idStr
                        }
                    }.toMutableSet()
                    if (mergeHistory) {
                        val existingPinned = prefs.getStringSet("pinned_spot_ids", emptySet()).orEmpty()
                        remapped.addAll(existingPinned)
                    }
                    editor.putStringSet(key, remapped)
                    count++
                    continue
                }

                if (isMainPrefs && key.startsWith("max_dist_spot_")) {
                    val oldId = key.removePrefix("max_dist_spot_").toLongOrNull()
                    val targetKey = if (oldId != null && spotIdMap.containsKey(oldId)) {
                        "max_dist_spot_${spotIdMap[oldId]}"
                    } else {
                        key
                    }
                    when (value) {
                        is StagedPrefValue.FloatVal -> {
                            editor.putFloat(targetKey, value.v)
                            count++
                        }
                        is StagedPrefValue.IntVal -> {
                            editor.putFloat(targetKey, value.v.toFloat())
                            count++
                        }
                        is StagedPrefValue.LongVal -> {
                            editor.putFloat(targetKey, value.v.toFloat())
                            count++
                        }
                        else -> Unit
                    }
                    continue
                }

                when (value) {
                    is StagedPrefValue.BoolVal -> {
                        editor.putBoolean(key, value.v)
                        count++
                    }
                    is StagedPrefValue.IntVal -> {
                        editor.putInt(key, value.v)
                        count++
                    }
                    is StagedPrefValue.LongVal -> {
                        editor.putLong(key, value.v)
                        count++
                    }
                    is StagedPrefValue.FloatVal -> {
                        editor.putFloat(key, value.v)
                        count++
                    }
                    is StagedPrefValue.StringVal -> {
                        editor.putString(key, value.v)
                        count++
                    }
                    is StagedPrefValue.StringSetVal -> {
                        editor.putStringSet(key, value.v)
                        count++
                    }
                }
            }
            editor.commit()
        }
        return count
    }

    private fun parseParkingSpotsArray(
        context: Context,
        reader: JsonReader,
        createdPhotoFiles: MutableList<File>
    ): Pair<List<ParkingSpot>, Int> {
        val spots = mutableListOf<ParkingSpot>()
        var restoredPhotosCount = 0
        var spotIndex = 0
        reader.beginArray()
        while (reader.hasNext()) {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                reader.skipValue()
                continue
            }
            var id = 0L
            var lat = Double.NaN
            var lng = Double.NaN
            var altitude = 0.0
            var accuracyMeters = 0f
            var address = "Unknown Address"
            var spotName = "Parked Car"
            var floorLevel = ""
            var note = ""
            var rawPhotoUri: String? = null
            var photoBase64: String? = null
            var photoExt: String? = null
            var photoSha256: String? = null
            var timestamp = System.currentTimeMillis()
            var isAutoSaved = false
            var btName: String? = null
            var btAddr: String? = null
            var meterExpiry: Long? = null
            var isActive = false
            val embeddedPhotos = mutableListOf<EmbeddedPhotoRecord>()

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = readNullableLong(reader) ?: 0L
                    "latitude" -> lat = readNullableDouble(reader) ?: Double.NaN
                    "longitude" -> lng = readNullableDouble(reader) ?: Double.NaN
                    "altitude" -> altitude = readNullableDouble(reader) ?: 0.0
                    "accuracyMeters" -> accuracyMeters = (readNullableDouble(reader) ?: 0.0).toFloat()
                    "address" -> address = readNullableString(reader) ?: "Unknown Address"
                    "spotName" -> spotName = readNullableString(reader) ?: "Parked Car"
                    "floorLevel" -> floorLevel = readNullableString(reader) ?: ""
                    "note" -> note = readNullableString(reader) ?: ""
                    "photoUri" -> rawPhotoUri = readNullableString(reader)?.takeIf { it.isNotBlank() }
                    "photoBase64" -> photoBase64 = readNullableString(reader)?.takeIf { it.isNotBlank() }
                    "photoExt" -> photoExt = readNullableString(reader)?.takeIf { it.isNotBlank() }
                    "photoSha256" -> photoSha256 = readNullableString(reader)?.takeIf { it.isNotBlank() }
                    "photos" -> {
                        if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                                    reader.skipValue()
                                    continue
                                }
                                var pUri: String? = null
                                var pBase64: String? = null
                                var pExt: String? = null
                                var pSha256: String? = null
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    when (reader.nextName()) {
                                        "uri" -> pUri = readNullableString(reader)?.takeIf { it.isNotBlank() }
                                        "base64" -> pBase64 = readNullableString(reader)?.takeIf { it.isNotBlank() }
                                        "ext" -> pExt = readNullableString(reader)?.takeIf { it.isNotBlank() }
                                        "sha256" -> pSha256 = readNullableString(reader)?.takeIf { it.isNotBlank() }
                                        else -> reader.skipValue()
                                    }
                                }
                                reader.endObject()
                                if (!pUri.isNullOrBlank() || !pBase64.isNullOrBlank()) {
                                    embeddedPhotos.add(EmbeddedPhotoRecord(pUri, pBase64, pExt, pSha256))
                                }
                            }
                            reader.endArray()
                        } else {
                            reader.skipValue()
                        }
                    }
                    "timestamp" -> timestamp = readNullableLong(reader) ?: System.currentTimeMillis()
                    "isAutoSaved" -> isAutoSaved = readNullableBoolean(reader) ?: false
                    "bluetoothDeviceName" -> btName = readNullableString(reader)?.takeIf { it.isNotBlank() }
                    "bluetoothDeviceAddress" -> btAddr = readNullableString(reader)?.takeIf { it.isNotBlank() }
                    "meterExpiryTimestamp" -> meterExpiry = readNullableLong(reader)
                    "isActive" -> isActive = readNullableBoolean(reader) ?: false
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            if (lat.isNaN() || lng.isNaN()) continue

            val resolvedPhotoUri: String? = if (embeddedPhotos.isNotEmpty()) {
                val restoredList = mutableListOf<String>()
                embeddedPhotos.take(SpotPhotoStorage.MAX_PHOTOS_PER_SPOT).forEachIndexed { photoIdx, record ->
                    val (restoredUri, wasRestored) = restoreCompletePhoto(
                        context = context,
                        spotId = id,
                        spotIndex = spotIndex * 10 + photoIdx,
                        rawPhotoUri = record.uri,
                        photoBase64 = record.base64,
                        photoExt = record.ext,
                        expectedSha256 = record.sha256,
                        createdPhotoFiles = createdPhotoFiles
                    )
                    if (!restoredUri.isNullOrBlank()) {
                        restoredList.add(restoredUri)
                    }
                    if (wasRestored) {
                        restoredPhotosCount++
                    }
                }
                SpotPhotoStorage.encodePhotoUris(restoredList)
            } else {
                val singleRawUri = SpotPhotoStorage.parsePhotoUris(rawPhotoUri).firstOrNull()
                val (restoredUri, photoWasRestored) = restoreCompletePhoto(
                    context = context,
                    spotId = id,
                    spotIndex = spotIndex,
                    rawPhotoUri = singleRawUri,
                    photoBase64 = photoBase64,
                    photoExt = photoExt,
                    expectedSha256 = photoSha256,
                    createdPhotoFiles = createdPhotoFiles
                )
                if (photoWasRestored) {
                    restoredPhotosCount++
                }
                restoredUri
            }
            spotIndex++

            spots.add(
                ParkingSpot(
                    id = id,
                    latitude = lat,
                    longitude = lng,
                    altitude = altitude,
                    accuracyMeters = accuracyMeters,
                    address = address,
                    spotName = spotName,
                    floorLevel = floorLevel,
                    note = note,
                    photoUri = resolvedPhotoUri,
                    timestamp = timestamp,
                    isAutoSaved = isAutoSaved,
                    bluetoothDeviceName = btName,
                    bluetoothDeviceAddress = btAddr,
                    meterExpiryTimestamp = meterExpiry,
                    isActive = isActive
                )
            )
        }
        reader.endArray()
        return Pair(spots, restoredPhotosCount)
    }

    private fun parseBluetoothDevicesArray(reader: JsonReader): List<BluetoothCarDevice> {
        val devices = mutableListOf<BluetoothCarDevice>()
        reader.beginArray()
        while (reader.hasNext()) {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                reader.skipValue()
                continue
            }
            var address = ""
            var name = "Car Bluetooth"
            var isMonitoredCar = true
            var lastConnectedTimestamp = System.currentTimeMillis()
            var deviceType = "Car Audio / Infotainment"
            var isCustomRenamed = false
            var originalName = ""

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "address" -> address = readNullableString(reader)?.trim().orEmpty()
                    "name" -> name = readNullableString(reader) ?: "Car Bluetooth"
                    "isMonitoredCar" -> isMonitoredCar = readNullableBoolean(reader) ?: true
                    "lastConnectedTimestamp" -> lastConnectedTimestamp = readNullableLong(reader) ?: System.currentTimeMillis()
                    "deviceType" -> deviceType = readNullableString(reader) ?: "Car Audio / Infotainment"
                    "isCustomRenamed" -> isCustomRenamed = readNullableBoolean(reader) ?: false
                    "originalName" -> originalName = readNullableString(reader) ?: ""
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            if (address.isEmpty()) continue
            devices.add(
                BluetoothCarDevice(
                    address = address,
                    name = name,
                    isMonitoredCar = isMonitoredCar,
                    lastConnectedTimestamp = lastConnectedTimestamp,
                    deviceType = deviceType,
                    isCustomRenamed = isCustomRenamed,
                    originalName = originalName
                )
            )
        }
        reader.endArray()
        return devices
    }

    private fun readNullableString(reader: JsonReader): String? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.STRING -> reader.nextString()
            JsonToken.NUMBER -> reader.nextString()
            JsonToken.BOOLEAN -> reader.nextBoolean().toString()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readNullableLong(reader: JsonReader): Long? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.NUMBER, JsonToken.STRING -> {
                val s = reader.nextString()
                s.toLongOrNull() ?: s.toDoubleOrNull()?.toLong()
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readNullableDouble(reader: JsonReader): Double? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.NUMBER, JsonToken.STRING -> reader.nextString().toDoubleOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readNullableBoolean(reader: JsonReader): Boolean? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.BOOLEAN -> reader.nextBoolean()
            JsonToken.STRING -> reader.nextString().toBooleanStrictOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private data class FullPhotoPayload(
        val bytes: ByteArray,
        val mimeType: String,
        val extension: String
    )

    private data class EmbeddedPhotoRecord(
        val uri: String?,
        val base64: String?,
        val ext: String?,
        val sha256: String?
    )

    /**
     * Reads the complete, full-resolution raw image bytes from [photoUriStr] without any 2MB cutoff.
     * Also checks app-private spot_photos / restored_spot_photos directories by filename if a path moved.
     */
    private fun readCompletePhotoBytes(context: Context, photoUriStr: String): FullPhotoPayload? {
        return try {
            val uri = Uri.parse(photoUriStr)
            val rawBytes: ByteArray? = when (uri.scheme) {
                "file", null -> {
                    val directPath = uri.path ?: photoUriStr
                    val directFile = File(directPath)
                    val resolvedFile = when {
                        directFile.exists() && directFile.length() in 1L..MAX_PHOTO_BYTES -> directFile
                        else -> findPhotoByNameInAppDirs(context, directFile.name)
                    }
                    if (resolvedFile != null && resolvedFile.exists() && resolvedFile.length() in 1L..MAX_PHOTO_BYTES) {
                        readStreamFully(FileInputStream(resolvedFile), MAX_PHOTO_BYTES)
                    } else {
                        null
                    }
                }
                "content" -> {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        readStreamFully(stream, MAX_PHOTO_BYTES)
                    }
                }
                else -> null
            }
            if (rawBytes == null || rawBytes.isEmpty()) return null
            val (mime, ext) = detectImageMimeAndExtension(rawBytes, photoUriStr)
            FullPhotoPayload(bytes = rawBytes, mimeType = mime, extension = ext)
        } catch (_: Throwable) {
            null
        }
    }

    private fun findPhotoByNameInAppDirs(context: Context, fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        val candidates = listOf(
            File(File(context.filesDir, SpotPhotoStorage.PHOTOS_DIR), fileName),
            File(File(context.filesDir, "restored_spot_photos"), fileName)
        )
        return candidates.firstOrNull { it.exists() && it.length() > 0L }
    }

    private fun readStreamFully(input: InputStream, maxBytes: Int): ByteArray? {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(32 * 1024)
        var total = 0
        BufferedInputStream(input).use { bis ->
            while (true) {
                val read = bis.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                baos.write(buf, 0, read)
            }
        }
        return if (total > 0) baos.toByteArray() else null
    }

    private fun detectImageMimeAndExtension(bytes: ByteArray, uriHint: String): Pair<String, String> {
        if (bytes.size >= 4) {
            // PNG: 89 50 4E 47
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) {
                return "image/png" to "png"
            }
            // JPEG: FF D8 FF
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
                return "image/jpeg" to "jpg"
            }
            // WEBP: RIFF....WEBP
            if (bytes.size >= 12 &&
                bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) {
                return "image/webp" to "webp"
            }
        }
        val lower = uriHint.lowercase(Locale.US)
        return when {
            lower.endsWith(".png") -> "image/png" to "png"
            lower.endsWith(".webp") -> "image/webp" to "webp"
            lower.endsWith(".heic") || lower.endsWith(".heif") -> "image/heic" to "heic"
            else -> "image/jpeg" to "jpg"
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    /**
     * Restores the complete full-resolution image into permanent app-private `filesDir/spot_photos`.
     * Returns Pair(resolvedFileUriString, didHaveAccessiblePhoto).
     */
    private fun restoreCompletePhoto(
        context: Context,
        spotId: Long,
        spotIndex: Int,
        rawPhotoUri: String?,
        photoBase64: String?,
        photoExt: String?,
        expectedSha256: String?,
        createdPhotoFiles: MutableList<File>
    ): Pair<String?, Boolean> {
        if (rawPhotoUri.isNullOrBlank() && photoBase64.isNullOrBlank()) return Pair(null, false)

        // 1. If the original local app-private file already exists intact on this device AND matches hash, keep it
        if (!rawPhotoUri.isNullOrBlank()) {
            try {
                val uri = Uri.parse(rawPhotoUri)
                if (uri.scheme == "file" || uri.scheme == null) {
                    val f = File(uri.path ?: rawPhotoUri)
                    if (f.exists() && f.length() > 0L) {
                        val matchesBackup = expectedSha256.isNullOrBlank() ||
                            photoBase64.isNullOrBlank() ||
                            (f.length() <= MAX_PHOTO_BYTES && sha256Hex(f.readBytes()).equals(expectedSha256, ignoreCase = true))
                        if (matchesBackup) {
                            return Pair(Uri.fromFile(f).toString(), true)
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }

        // 2. Always prefer restoring embedded full-resolution Base64 into permanent app-private spot_photos
        if (!photoBase64.isNullOrBlank()) {
            try {
                val bytes = Base64.decode(photoBase64, Base64.DEFAULT)
                if (bytes.isNotEmpty()) {
                    val actualHash = sha256Hex(bytes)
                    if (!expectedSha256.isNullOrBlank() && !actualHash.equals(expectedSha256, ignoreCase = true)) {
                        android.util.Log.w(
                            "BackupRestoreManager",
                            "Skipping corrupted backup photo for spot=$spotId (SHA-256 mismatch)"
                        )
                        return Pair(null, false)
                    }
                    val safeExt = when (photoExt?.lowercase(Locale.US)) {
                        "png" -> "png"
                        "webp" -> "webp"
                        "heic" -> "heic"
                        else -> detectImageMimeAndExtension(bytes, rawPhotoUri.orEmpty()).second
                    }
                    val photosDir = File(context.filesDir, SpotPhotoStorage.PHOTOS_DIR).apply { mkdirs() }
                    val safeSpotId = spotId.coerceAtLeast(0L)
                    val fileName = "restored_spot_${safeSpotId}_${spotIndex}_${actualHash.take(10)}.$safeExt"
                    val outFile = File(photosDir, fileName)
                    val canonicalDir = photosDir.canonicalPath + File.separator
                    if (outFile.canonicalPath.startsWith(canonicalDir)) {
                        val existedBefore = outFile.exists()
                        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                            bos.write(bytes)
                            bos.flush()
                        }
                        if (outFile.exists() && outFile.length() == bytes.size.toLong()) {
                            if (!existedBefore) createdPhotoFiles.add(outFile)
                            return Pair(Uri.fromFile(outFile).toString(), true)
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }

        // 3. Fallback: if rawPhotoUri is a still-readable content:// URI, persist a permanent local copy
        if (!rawPhotoUri.isNullOrBlank()) {
            try {
                val uri = Uri.parse(rawPhotoUri)
                if (uri.scheme == "content") {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                        readStreamFully(stream, MAX_PHOTO_BYTES)
                    }
                    if (bytes != null && bytes.isNotEmpty()) {
                        val (_, ext) = detectImageMimeAndExtension(bytes, rawPhotoUri)
                        val photosDir = File(context.filesDir, SpotPhotoStorage.PHOTOS_DIR).apply { mkdirs() }
                        val outFile = File(photosDir, "restored_spot_${spotId.coerceAtLeast(0L)}_${spotIndex}_${sha256Hex(bytes).take(10)}.$ext")
                        val existedBefore = outFile.exists()
                        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                            bos.write(bytes)
                            bos.flush()
                        }
                        if (!existedBefore) createdPhotoFiles.add(outFile)
                        return Pair(Uri.fromFile(outFile).toString(), true)
                    }
                }
            } catch (_: Throwable) {
            }
        }

        return Pair(rawPhotoUri, false)
    }
}
