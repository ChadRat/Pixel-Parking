package com.example.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.repository.ParkingRepository
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

enum class GoogleDriveAuthAction {
    CONNECT,
    BACKUP,
    RESTORE
}

data class GoogleDriveBackupStatus(
    val isConnected: Boolean = false,
    val accountEmail: String = "",
    val isAutoBackupEnabled: Boolean = true,
    val lastBackupTimestamp: Long = 0L,
    val lastBackupSizeBytes: Long = 0L,
    val lastBackupSpotsCount: Int = 0,
    val lastBackupPhotosCount: Int = 0,
    val needsReauthorization: Boolean = false
)

sealed class GoogleDriveAuthOutcome {
    data class Connected(
        val status: GoogleDriveBackupStatus,
        val accessToken: String,
        val hasExistingCloudBackup: Boolean = false
    ) : GoogleDriveAuthOutcome()

    data class NeedsResolution(
        val pendingIntent: PendingIntent
    ) : GoogleDriveAuthOutcome()

    data class Error(
        val message: String
    ) : GoogleDriveAuthOutcome()
}

private sealed class TokenAcquireResult {
    data class Ready(val accessToken: String) : TokenAcquireResult()
    data class NeedsResolution(val pendingIntent: PendingIntent) : TokenAcquireResult()
    data class Failed(val message: String, val requiresReconnect: Boolean = false) : TokenAcquireResult()
}

private sealed class TokenValidationResult {
    data object Valid : TokenValidationResult()
    data object Unauthorized : TokenValidationResult()
    data class Error(val message: String) : TokenValidationResult()
}

/**
 * Exclusive Google Drive backup & restore manager for Pixel Parking.
 *
 * Uses Google Identity Services AuthorizationClient strictly scoped to:
 * - https://www.googleapis.com/auth/drive.appdata (private app-only backup folder; no access to user's Drive files)
 * - https://www.googleapis.com/auth/userinfo.email (display connected account email)
 *
 * Automatically purges stale/revoked tokens from Google Play Services via GoogleAuthUtil.clearToken()
 * whenever HTTP 401 is encountered, ensuring reliable automatic and manual cloud backups.
 */
object GoogleDriveBackupManager {

    private const val PREFS_NAME = "pixel_parking_prefs"
    const val KEY_GDRIVE_CONNECTED = "gdrive_backup_connected"
    const val KEY_GDRIVE_EMAIL = "gdrive_backup_email"
    const val KEY_GDRIVE_AUTO_ENABLED = "gdrive_auto_backup_enabled"
    const val KEY_GDRIVE_LAST_BACKUP_TIME = "gdrive_last_backup_time"
    const val KEY_GDRIVE_LAST_BACKUP_SIZE = "gdrive_last_backup_size_bytes"
    const val KEY_GDRIVE_LAST_SPOTS_COUNT = "gdrive_last_backup_spots_count"
    const val KEY_GDRIVE_LAST_PHOTOS_COUNT = "gdrive_last_backup_photos_count"
    const val KEY_GDRIVE_NEEDS_REAUTH = "gdrive_needs_reauth"

    val PROTECTED_PREF_KEYS: Set<String> = setOf(
        KEY_GDRIVE_CONNECTED,
        KEY_GDRIVE_EMAIL,
        KEY_GDRIVE_AUTO_ENABLED,
        KEY_GDRIVE_LAST_BACKUP_TIME,
        KEY_GDRIVE_LAST_BACKUP_SIZE,
        KEY_GDRIVE_LAST_SPOTS_COUNT,
        KEY_GDRIVE_LAST_PHOTOS_COUNT,
        KEY_GDRIVE_NEEDS_REAUTH
    )

    private const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
    private const val SCOPE_USERINFO_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    private const val BACKUP_CLOUD_FILENAME = "PixelParking-CloudBackup-Latest.json.gz"
    private const val CONNECT_TIMEOUT_MS = 25_000
    private const val READ_TIMEOUT_MS = 120_000

    private val driveMutex = Mutex()
    private val disconnectGeneration = AtomicLong(0L)

    private fun buildAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(
                listOf(
                    Scope(SCOPE_DRIVE_APPDATA),
                    Scope(SCOPE_USERINFO_EMAIL)
                )
            )
            .build()
    }

    fun getStatus(context: Context): GoogleDriveBackupStatus {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val connected = prefs.getBoolean(KEY_GDRIVE_CONNECTED, false)
        return GoogleDriveBackupStatus(
            isConnected = connected,
            accountEmail = prefs.getString(KEY_GDRIVE_EMAIL, "") ?: "",
            isAutoBackupEnabled = prefs.getBoolean(KEY_GDRIVE_AUTO_ENABLED, true),
            lastBackupTimestamp = prefs.getLong(KEY_GDRIVE_LAST_BACKUP_TIME, 0L),
            lastBackupSizeBytes = prefs.getLong(KEY_GDRIVE_LAST_BACKUP_SIZE, 0L),
            lastBackupSpotsCount = prefs.getInt(KEY_GDRIVE_LAST_SPOTS_COUNT, 0),
            lastBackupPhotosCount = prefs.getInt(KEY_GDRIVE_LAST_PHOTOS_COUNT, 0),
            needsReauthorization = prefs.getBoolean(KEY_GDRIVE_NEEDS_REAUTH, false)
        )
    }

    fun isConnectedAndAutoEnabled(context: Context): Boolean {
        val status = getStatus(context)
        return status.isConnected && status.isAutoBackupEnabled
    }

    fun setAutoBackupEnabled(context: Context, enabled: Boolean): GoogleDriveBackupStatus {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_GDRIVE_AUTO_ENABLED, enabled).apply()
        return getStatus(context)
    }

    private fun clearCachedTokenSafely(context: Context, token: String?) {
        val clean = token?.trim().orEmpty()
        if (clean.isEmpty()) return
        runCatching {
            GoogleAuthUtil.clearToken(context.applicationContext, clean)
        }
    }

    /**
     * Validates that an OAuth2 access token is accepted by Google Drive appDataFolder.
     * Detects stale/revoked Play Services cached tokens (HTTP 401) immediately.
     */
    private fun validateTokenAgainstDrive(accessToken: String): TokenValidationResult {
        val cleanToken = accessToken.trim()
        if (cleanToken.isEmpty()) return TokenValidationResult.Unauthorized
        val url = URL("https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=1&fields=files(id)")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $cleanToken")
        }
        return try {
            val code = conn.responseCode
            when {
                code in 200..299 -> TokenValidationResult.Valid
                code == HttpURLConnection.HTTP_UNAUTHORIZED -> TokenValidationResult.Unauthorized
                else -> {
                    val errMsg = readGoogleApiError(conn)
                        ?: "Google Drive authorization error (HTTP $code)"
                    TokenValidationResult.Error(errMsg)
                }
            }
        } catch (e: Exception) {
            TokenValidationResult.Error(e.localizedMessage ?: "Network error contacting Google Drive")
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Acquires a verified, live OAuth2 access token from Google Play Services.
     * If Play Services hands back a stale or previously-revoked cached token (HTTP 401),
     * clears it via GoogleAuthUtil.clearToken() and retries once automatically.
     */
    private suspend fun acquireValidatedToken(
        context: Context,
        allowInteractiveResolution: Boolean
    ): TokenAcquireResult {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val client = Identity.getAuthorizationClient(context)

        for (attempt in 0..1) {
            val authResult = try {
                client.authorize(buildAuthorizationRequest()).await()
            } catch (e: Exception) {
                val raw = e.localizedMessage.orEmpty()
                val friendly = when {
                    raw.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) ->
                        "Google Drive OAuth client is still syncing or signing key mismatch. Wait a minute and try again."
                    raw.contains("NETWORK_ERROR", ignoreCase = true) ->
                        "Network unavailable. Check your internet connection and try again."
                    else -> raw.ifBlank { "Failed to authorize Google Drive" }
                }
                return TokenAcquireResult.Failed(friendly)
            }

            if (authResult.hasResolution()) {
                val pendingIntent = authResult.pendingIntent
                prefs.edit().putBoolean(KEY_GDRIVE_NEEDS_REAUTH, true).apply()
                return if (allowInteractiveResolution && pendingIntent != null) {
                    TokenAcquireResult.NeedsResolution(pendingIntent)
                } else {
                    TokenAcquireResult.Failed(
                        message = "Google Drive needs re-authorization",
                        requiresReconnect = true
                    )
                }
            }

            val token = authResult.accessToken?.trim()
            if (token.isNullOrEmpty()) {
                return TokenAcquireResult.Failed("Could not obtain Google Drive access token")
            }

            when (val check = validateTokenAgainstDrive(token)) {
                is TokenValidationResult.Valid -> {
                    prefs.edit().putBoolean(KEY_GDRIVE_NEEDS_REAUTH, false).apply()
                    return TokenAcquireResult.Ready(token)
                }
                is TokenValidationResult.Unauthorized -> {
                    // Purge the dead/revoked cached token from Play Services and retry
                    clearCachedTokenSafely(appContext, token)
                    if (attempt == 1) {
                        prefs.edit().putBoolean(KEY_GDRIVE_NEEDS_REAUTH, true).apply()
                        return TokenAcquireResult.Failed(
                            message = "Google Drive session expired. Please disconnect and connect Google Drive again.",
                            requiresReconnect = true
                        )
                    }
                }
                is TokenValidationResult.Error -> {
                    return TokenAcquireResult.Failed(check.message)
                }
            }
        }

        return TokenAcquireResult.Failed("Could not validate Google Drive access token")
    }

    /**
     * Initiates Google Drive authorization exclusively for writing backups.
     * Returns NeedsResolution if Google Play Services needs user consent or account selection.
     */
    suspend fun beginAuthorization(context: Context): GoogleDriveAuthOutcome = withContext(Dispatchers.IO) {
        when (val result = acquireValidatedToken(context, allowInteractiveResolution = true)) {
            is TokenAcquireResult.Ready -> {
                val (status, hasExistingBackup) = finalizeConnectionWithToken(context, result.accessToken)
                GoogleDriveAuthOutcome.Connected(
                    status = status,
                    accessToken = result.accessToken,
                    hasExistingCloudBackup = hasExistingBackup
                )
            }
            is TokenAcquireResult.NeedsResolution -> {
                GoogleDriveAuthOutcome.NeedsResolution(result.pendingIntent)
            }
            is TokenAcquireResult.Failed -> {
                GoogleDriveAuthOutcome.Error(result.message)
            }
        }
    }

    /**
     * Completes authorization after returning from Google's consent/account picker intent.
     * Validates the returned token and automatically clears + refreshes if Play Services returned a stale token.
     */
    suspend fun handleAuthorizationIntent(
        context: Context,
        resultIntent: Intent?
    ): GoogleDriveAuthOutcome = withContext(Dispatchers.IO) {
        try {
            val authResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(resultIntent)
            val rawToken = authResult.accessToken?.trim()
            if (rawToken.isNullOrEmpty()) {
                return@withContext GoogleDriveAuthOutcome.Error("Google Drive connection was cancelled")
            }

            val validToken = when (val check = validateTokenAgainstDrive(rawToken)) {
                is TokenValidationResult.Valid -> rawToken
                is TokenValidationResult.Unauthorized -> {
                    clearCachedTokenSafely(context, rawToken)
                    when (val refreshed = acquireValidatedToken(context, allowInteractiveResolution = true)) {
                        is TokenAcquireResult.Ready -> refreshed.accessToken
                        is TokenAcquireResult.NeedsResolution -> {
                            return@withContext GoogleDriveAuthOutcome.NeedsResolution(refreshed.pendingIntent)
                        }
                        is TokenAcquireResult.Failed -> {
                            return@withContext GoogleDriveAuthOutcome.Error(refreshed.message)
                        }
                    }
                }
                is TokenValidationResult.Error -> {
                    return@withContext GoogleDriveAuthOutcome.Error(check.message)
                }
            }

            val (status, hasExistingBackup) = finalizeConnectionWithToken(context, validToken)
            GoogleDriveAuthOutcome.Connected(
                status = status,
                accessToken = validToken,
                hasExistingCloudBackup = hasExistingBackup
            )
        } catch (e: Exception) {
            GoogleDriveAuthOutcome.Error(
                e.localizedMessage ?: "Google Drive authorization was cancelled"
            )
        }
    }

    /**
     * Obtains a fresh verified short-lived access token silently without UI (for scheduled background backups).
     */
    suspend fun acquireAccessTokenSilently(context: Context): String? = withContext(Dispatchers.IO) {
        when (val result = acquireValidatedToken(context, allowInteractiveResolution = false)) {
            is TokenAcquireResult.Ready -> result.accessToken
            else -> null
        }
    }

    /**
     * Disconnects Google Drive backup access, clearing the local Play Services token cache
     * BEFORE and AFTER revoking the token so reconnecting always issues a fresh valid token.
     */
    suspend fun disconnect(context: Context): GoogleDriveBackupStatus = withContext(Dispatchers.IO) {
        disconnectGeneration.incrementAndGet()
        driveMutex.withLock {
            val appContext = context.applicationContext
            val cachedToken = runCatching {
                val res = Identity.getAuthorizationClient(appContext)
                    .authorize(buildAuthorizationRequest())
                    .await()
                if (!res.hasResolution()) res.accessToken?.trim() else null
            }.getOrNull()

            if (!cachedToken.isNullOrEmpty()) {
                clearCachedTokenSafely(appContext, cachedToken)
                runCatching { revokeTokenBestEffort(cachedToken) }
                clearCachedTokenSafely(appContext, cachedToken)
            }

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean(KEY_GDRIVE_CONNECTED, false)
                .remove(KEY_GDRIVE_EMAIL)
                .putBoolean(KEY_GDRIVE_AUTO_ENABLED, false)
                .remove(KEY_GDRIVE_LAST_BACKUP_TIME)
                .remove(KEY_GDRIVE_LAST_BACKUP_SIZE)
                .remove(KEY_GDRIVE_LAST_SPOTS_COUNT)
                .remove(KEY_GDRIVE_LAST_PHOTOS_COUNT)
                .putBoolean(KEY_GDRIVE_NEEDS_REAUTH, false)
                .commit()
            getStatus(appContext)
        }
    }

    /**
     * Uploads a complete GZIP-compressed backup (all settings, vehicles, spots, and full images)
     * to the user's private Google Drive appDataFolder using Drive API v3 resumable upload.
     * Automatically clears stale tokens and retries once if HTTP 401 is encountered.
     */
    suspend fun uploadBackupToDrive(
        context: Context,
        repository: ParkingRepository,
        accessTokenOverride: String? = null,
        onNeedsReauthorization: ((PendingIntent) -> Unit)? = null
    ): BackupExportSummary = withContext(Dispatchers.IO) {
        val startGen = disconnectGeneration.get()
        driveMutex.withLock {
            if (disconnectGeneration.get() != startGen) {
                return@withLock BackupExportSummary(
                    success = false,
                    message = "Google Drive was disconnected"
                )
            }
            var tempGzipFile: File? = null
            try {
                var token = accessTokenOverride?.trim()?.takeIf { it.isNotEmpty() }
                if (token == null) {
                    when (val acquired = acquireValidatedToken(context, allowInteractiveResolution = onNeedsReauthorization != null)) {
                        is TokenAcquireResult.Ready -> token = acquired.accessToken
                        is TokenAcquireResult.NeedsResolution -> {
                            onNeedsReauthorization?.invoke(acquired.pendingIntent)
                            return@withLock BackupExportSummary(
                                success = false,
                                message = "Google Drive authorization needed — please confirm access"
                            )
                        }
                        is TokenAcquireResult.Failed -> {
                            return@withLock BackupExportSummary(
                                success = false,
                                message = acquired.message
                            )
                        }
                    }
                }

                // Stream complete backup JSON directly into a GZIP temp file (zero large heap allocations)
                val cacheDir = File(context.cacheDir, "gdrive_backups").apply { mkdirs() }
                tempGzipFile = File(cacheDir, "upload_${System.nanoTime()}.json.gz")
                val exportSummary = GZIPOutputStream(BufferedOutputStream(FileOutputStream(tempGzipFile))).use { gzOut ->
                    BackupRestoreManager.writeBackupJsonToStream(context, repository, gzOut)
                }
                if (!exportSummary.success || !tempGzipFile.exists() || tempGzipFile.length() <= 0L) {
                    return@withLock BackupExportSummary(
                        success = false,
                        message = exportSummary.message.ifBlank { "Failed to prepare backup archive" }
                    )
                }

                // Try upload; if HTTP 401 occurs, purge stale token and retry once with a fresh token
                var activeToken = token!!
                var lastError: String? = null
                var uploaded = false

                for (attempt in 0..1) {
                    val lookupResult = findLatestBackupFile(activeToken)
                    val existingFileId: String? = when (lookupResult) {
                        is DriveLookupResult.Found -> lookupResult.file.id
                        is DriveLookupResult.NotFound -> null
                        is DriveLookupResult.Unauthorized -> {
                            if (attempt == 0) {
                                clearCachedTokenSafely(context, activeToken)
                                when (val refreshed = acquireValidatedToken(context, allowInteractiveResolution = onNeedsReauthorization != null)) {
                                    is TokenAcquireResult.Ready -> {
                                        activeToken = refreshed.accessToken
                                        continue
                                    }
                                    is TokenAcquireResult.NeedsResolution -> {
                                        onNeedsReauthorization?.invoke(refreshed.pendingIntent)
                                        return@withLock BackupExportSummary(
                                            success = false,
                                            message = "Google Drive authorization needed — please confirm access"
                                        )
                                    }
                                    is TokenAcquireResult.Failed -> {
                                        return@withLock BackupExportSummary(
                                            success = false,
                                            message = refreshed.message
                                        )
                                    }
                                }
                            } else {
                                lastError = "Google Drive authorization expired"
                                break
                            }
                        }
                        is DriveLookupResult.Error -> {
                            // Do not proceed with existingFileId = null on transient lookup error,
                            // which would create duplicate cloud backup files
                            lastError = lookupResult.message
                            break
                        }
                    }

                    val sessionResult = initiateResumableUpload(
                        accessToken = activeToken,
                        existingFileId = existingFileId,
                        totalBytes = tempGzipFile.length()
                    )
                    if (sessionResult.httpCode == HttpURLConnection.HTTP_UNAUTHORIZED && attempt == 0) {
                        clearCachedTokenSafely(context, activeToken)
                        when (val refreshed = acquireValidatedToken(context, allowInteractiveResolution = onNeedsReauthorization != null)) {
                            is TokenAcquireResult.Ready -> {
                                activeToken = refreshed.accessToken
                                continue
                            }
                            is TokenAcquireResult.NeedsResolution -> {
                                onNeedsReauthorization?.invoke(refreshed.pendingIntent)
                                return@withLock BackupExportSummary(
                                    success = false,
                                    message = "Google Drive authorization needed — please confirm access"
                                )
                            }
                            is TokenAcquireResult.Failed -> {
                                return@withLock BackupExportSummary(
                                    success = false,
                                    message = refreshed.message
                                )
                            }
                        }
                    }

                    val uploadSessionUrl = sessionResult.locationUrl
                    if (uploadSessionUrl.isNullOrBlank()) {
                        lastError = sessionResult.errorMessage ?: "Could not start Google Drive upload session"
                        break
                    }

                    val putResult = streamFileToResumableUrl(
                        uploadUrl = uploadSessionUrl,
                        accessToken = activeToken,
                        file = tempGzipFile
                    )
                    if (putResult.httpCode == HttpURLConnection.HTTP_UNAUTHORIZED && attempt == 0) {
                        clearCachedTokenSafely(context, activeToken)
                        when (val refreshed = acquireValidatedToken(context, allowInteractiveResolution = onNeedsReauthorization != null)) {
                            is TokenAcquireResult.Ready -> {
                                activeToken = refreshed.accessToken
                                continue
                            }
                            is TokenAcquireResult.NeedsResolution -> {
                                onNeedsReauthorization?.invoke(refreshed.pendingIntent)
                                return@withLock BackupExportSummary(
                                    success = false,
                                    message = "Google Drive authorization needed — please confirm access"
                                )
                            }
                            is TokenAcquireResult.Failed -> {
                                return@withLock BackupExportSummary(
                                    success = false,
                                    message = refreshed.message
                                )
                            }
                        }
                    }

                    if (putResult.success) {
                        uploaded = true
                        break
                    } else {
                        lastError = putResult.errorMessage ?: "Google Drive upload failed"
                        break
                    }
                }

                if (!uploaded) {
                    return@withLock BackupExportSummary(
                        success = false,
                        message = lastError ?: "Google Drive upload failed"
                    )
                }

                // Abort writing connected status if disconnect() ran while uploading
                if (disconnectGeneration.get() != startGen) {
                    return@withLock BackupExportSummary(
                        success = false,
                        message = "Google Drive was disconnected"
                    )
                }

                // Also ensure account email is populated if it was empty before
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val existingEmail = prefs.getString(KEY_GDRIVE_EMAIL, "").orEmpty()
                val resolvedEmail = if (existingEmail.isBlank()) {
                    runCatching { fetchAccountEmail(activeToken) }.getOrNull().orEmpty()
                } else {
                    existingEmail
                }

                val now = System.currentTimeMillis()
                val fileSize = tempGzipFile.length()
                val editor = prefs.edit()
                    .putBoolean(KEY_GDRIVE_CONNECTED, true)
                    .putBoolean(KEY_GDRIVE_NEEDS_REAUTH, false)
                    .putLong(KEY_GDRIVE_LAST_BACKUP_TIME, now)
                    .putLong(KEY_GDRIVE_LAST_BACKUP_SIZE, fileSize)
                    .putInt(KEY_GDRIVE_LAST_SPOTS_COUNT, exportSummary.spotsCount)
                    .putInt(KEY_GDRIVE_LAST_PHOTOS_COUNT, exportSummary.photosCount)
                if (resolvedEmail.isNotBlank()) {
                    editor.putString(KEY_GDRIVE_EMAIL, resolvedEmail)
                }
                editor.commit()

                exportSummary.copy(
                    success = true,
                    fileName = BACKUP_CLOUD_FILENAME,
                    message = "Backed up ${exportSummary.spotsCount} spots (${exportSummary.photosCount} photos) to Google Drive"
                )
            } catch (e: Exception) {
                BackupExportSummary(
                    success = false,
                    message = e.localizedMessage ?: "Google Drive backup failed"
                )
            } finally {
                runCatching { tempGzipFile?.delete() }
            }
        }
    }

    /**
     * Downloads and restores the latest backup archive from Google Drive appDataFolder,
     * restoring all settings, Bluetooth vehicles, parking spots, and full images.
     * Retries once on HTTP 401 after clearing the cached token (or requests interactive re-auth).
     */
    suspend fun restoreLatestBackupFromDrive(
        context: Context,
        repository: ParkingRepository,
        mergeHistory: Boolean = false,
        accessTokenOverride: String? = null,
        onNeedsReauthorization: ((PendingIntent) -> Unit)? = null
    ): BackupRestoreSummary = withContext(Dispatchers.IO) {
        driveMutex.withLock {
            var tempDownloadFile: File? = null
            try {
                var token = accessTokenOverride?.trim()?.takeIf { it.isNotEmpty() }
                if (token == null) {
                    when (val acquired = acquireValidatedToken(context, allowInteractiveResolution = onNeedsReauthorization != null)) {
                        is TokenAcquireResult.Ready -> token = acquired.accessToken
                        is TokenAcquireResult.NeedsResolution -> {
                            onNeedsReauthorization?.invoke(acquired.pendingIntent)
                            return@withLock BackupRestoreSummary(
                                success = false,
                                message = "Google Drive authorization needed — please confirm access"
                            )
                        }
                        is TokenAcquireResult.Failed -> {
                            return@withLock BackupRestoreSummary(
                                success = false,
                                message = acquired.message
                            )
                        }
                    }
                }

                var activeToken = token!!
                val cacheDir = File(context.cacheDir, "gdrive_backups").apply { mkdirs() }
                tempDownloadFile = File(cacheDir, "download_${System.nanoTime()}.bin")

                var downloaded = false
                var lastError: String? = null

                for (attempt in 0..1) {
                    val latest = when (val lookup = findLatestBackupFile(activeToken)) {
                        is DriveLookupResult.Found -> lookup.file
                        is DriveLookupResult.NotFound -> {
                            return@withLock BackupRestoreSummary(
                                success = false,
                                message = "No Pixel Parking backup found in Google Drive"
                            )
                        }
                        is DriveLookupResult.Unauthorized -> {
                            if (attempt == 0) {
                                clearCachedTokenSafely(context, activeToken)
                                when (val refreshed = acquireValidatedToken(context, allowInteractiveResolution = onNeedsReauthorization != null)) {
                                    is TokenAcquireResult.Ready -> {
                                        activeToken = refreshed.accessToken
                                        continue
                                    }
                                    is TokenAcquireResult.NeedsResolution -> {
                                        onNeedsReauthorization?.invoke(refreshed.pendingIntent)
                                        return@withLock BackupRestoreSummary(
                                            success = false,
                                            message = "Google Drive authorization needed — please confirm access"
                                        )
                                    }
                                    is TokenAcquireResult.Failed -> {
                                        return@withLock BackupRestoreSummary(
                                            success = false,
                                            message = refreshed.message
                                        )
                                    }
                                }
                            } else {
                                lastError = "Google Drive session expired. Please reconnect Google Drive."
                                break
                            }
                        }
                        is DriveLookupResult.Error -> {
                            return@withLock BackupRestoreSummary(
                                success = false,
                                message = lookup.message
                            )
                        }
                    }

                    val downloadUrl = URL("https://www.googleapis.com/drive/v3/files/${URLEncoder.encode(latest.id, "UTF-8")}?alt=media")
                    val conn = (downloadUrl.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        setRequestProperty("Authorization", "Bearer $activeToken")
                    }
                    var shouldRetryAuth = false
                    try {
                        val code = conn.responseCode
                        if (code == HttpURLConnection.HTTP_UNAUTHORIZED && attempt == 0) {
                            shouldRetryAuth = true
                        } else if (code !in 200..299) {
                            if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
                                clearCachedTokenSafely(context, activeToken)
                            }
                            lastError = readGoogleApiError(conn)
                                ?: "Failed to download Google Drive backup (HTTP $code)"
                            break
                        } else {
                            BufferedInputStream(conn.inputStream).use { input ->
                                BufferedOutputStream(FileOutputStream(tempDownloadFile)).use { output ->
                                    input.copyTo(output, bufferSize = 32 * 1024)
                                    output.flush()
                                }
                            }
                            downloaded = true
                            break
                        }
                    } finally {
                        conn.disconnect()
                    }

                    if (shouldRetryAuth) {
                        clearCachedTokenSafely(context, activeToken)
                        when (val refreshed = acquireValidatedToken(context, allowInteractiveResolution = onNeedsReauthorization != null)) {
                            is TokenAcquireResult.Ready -> {
                                activeToken = refreshed.accessToken
                                continue
                            }
                            is TokenAcquireResult.NeedsResolution -> {
                                onNeedsReauthorization?.invoke(refreshed.pendingIntent)
                                return@withLock BackupRestoreSummary(
                                    success = false,
                                    message = "Google Drive authorization needed — please confirm access"
                                )
                            }
                            is TokenAcquireResult.Failed -> {
                                return@withLock BackupRestoreSummary(
                                    success = false,
                                    message = refreshed.message
                                )
                            }
                        }
                    }
                }

                if (!downloaded) {
                    return@withLock BackupRestoreSummary(
                        success = false,
                        message = lastError ?: "Failed to download Google Drive backup"
                    )
                }

                // Detect GZIP magic bytes (0x1f 0x8b) so both .json.gz and plain .json archives restore cleanly
                val isGzip = isGzipFile(tempDownloadFile)
                val restoreSummary = if (isGzip) {
                    GZIPInputStream(BufferedInputStream(FileInputStream(tempDownloadFile))).use { gzIn ->
                        BackupRestoreManager.importBackupFromStream(
                            context = context,
                            repository = repository,
                            inputStream = gzIn,
                            mergeHistory = mergeHistory
                        )
                    }
                } else {
                    BufferedInputStream(FileInputStream(tempDownloadFile)).use { rawIn ->
                        BackupRestoreManager.importBackupFromStream(
                            context = context,
                            repository = repository,
                            inputStream = rawIn,
                            mergeHistory = mergeHistory
                        )
                    }
                }

                restoreSummary
            } catch (e: Exception) {
                BackupRestoreSummary(
                    success = false,
                    message = e.localizedMessage ?: "Failed to restore backup from Google Drive"
                )
            } finally {
                runCatching { tempDownloadFile?.delete() }
            }
        }
    }

    /**
     * Refreshes metadata about the latest cloud backup stored in appDataFolder.
     */
    suspend fun refreshCloudBackupInfo(
        context: Context,
        accessTokenOverride: String? = null
    ): GoogleDriveBackupStatus = withContext(Dispatchers.IO) {
        val status = getStatus(context)
        if (!status.isConnected && accessTokenOverride == null) return@withContext status
        val token = accessTokenOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: acquireAccessTokenSilently(context)
            ?: return@withContext getStatus(context)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        var dirty = false

        if (status.accountEmail.isBlank()) {
            val email = runCatching { fetchAccountEmail(token) }.getOrNull().orEmpty()
            if (email.isNotBlank()) {
                editor.putString(KEY_GDRIVE_EMAIL, email)
                dirty = true
            }
        }

        val existing = (findLatestBackupFile(token) as? DriveLookupResult.Found)?.file
        if (existing != null) {
            if (existing.sizeBytes > 0L) {
                editor.putLong(KEY_GDRIVE_LAST_BACKUP_SIZE, existing.sizeBytes)
                dirty = true
            }
            if (existing.modifiedTimeMs > 0L && prefs.getLong(KEY_GDRIVE_LAST_BACKUP_TIME, 0L) <= 0L) {
                editor.putLong(KEY_GDRIVE_LAST_BACKUP_TIME, existing.modifiedTimeMs)
                dirty = true
            }
        }
        if (dirty) editor.commit()
        getStatus(context)
    }

    private fun finalizeConnectionWithToken(
        context: Context,
        accessToken: String
    ): Pair<GoogleDriveBackupStatus, Boolean> {
        val cleanToken = accessToken.trim()
        val email = runCatching { fetchAccountEmail(cleanToken) }.getOrNull().orEmpty()
        val existing = (findLatestBackupFile(cleanToken) as? DriveLookupResult.Found)?.file
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putBoolean(KEY_GDRIVE_CONNECTED, true)
            .putBoolean(KEY_GDRIVE_NEEDS_REAUTH, false)
            .putBoolean(KEY_GDRIVE_AUTO_ENABLED, true)
        if (email.isNotBlank()) {
            editor.putString(KEY_GDRIVE_EMAIL, email)
        }
        if (existing != null) {
            if (existing.sizeBytes > 0L) {
                editor.putLong(KEY_GDRIVE_LAST_BACKUP_SIZE, existing.sizeBytes)
            }
            if (existing.modifiedTimeMs > 0L) {
                editor.putLong(KEY_GDRIVE_LAST_BACKUP_TIME, existing.modifiedTimeMs)
            }
        }
        editor.commit()
        return Pair(getStatus(context), existing != null)
    }

    private fun fetchAccountEmail(accessToken: String): String? {
        val url = URL("https://www.googleapis.com/oauth2/v3/userinfo")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer ${accessToken.trim()}")
        }
        return try {
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                JSONObject(body).optString("email", "").takeIf { it.isNotBlank() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private data class DriveBackupFileInfo(
        val id: String,
        val name: String,
        val sizeBytes: Long,
        val modifiedTimeMs: Long
    )

    private sealed class DriveLookupResult {
        data class Found(val file: DriveBackupFileInfo) : DriveLookupResult()
        data object NotFound : DriveLookupResult()
        data object Unauthorized : DriveLookupResult()
        data class Error(val httpCode: Int, val message: String) : DriveLookupResult()
    }

    private data class UploadSessionResult(
        val locationUrl: String?,
        val httpCode: Int,
        val errorMessage: String?
    )

    private data class UploadPutResult(
        val success: Boolean,
        val httpCode: Int,
        val errorMessage: String?
    )

    private fun findLatestBackupFile(accessToken: String): DriveLookupResult {
        val query = URLEncoder.encode("name='$BACKUP_CLOUD_FILENAME' and trashed=false", "UTF-8")
        val fields = URLEncoder.encode("files(id,name,size,modifiedTime)", "UTF-8")
        val url = URL(
            "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=$query&orderBy=modifiedTime%20desc&pageSize=1&fields=$fields"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer ${accessToken.trim()}")
        }
        return try {
            val code = conn.responseCode
            when {
                code == HttpURLConnection.HTTP_UNAUTHORIZED -> DriveLookupResult.Unauthorized
                code !in 200..299 -> {
                    val err = readGoogleApiError(conn)
                        ?: "Failed to check Google Drive backup (HTTP $code)"
                    DriveLookupResult.Error(code, err)
                }
                else -> {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val files = JSONObject(body).optJSONArray("files")
                        ?: return DriveLookupResult.NotFound
                    if (files.length() == 0) return DriveLookupResult.NotFound
                    val first = files.optJSONObject(0) ?: return DriveLookupResult.NotFound
                    val id = first.optString("id", "").takeIf { it.isNotBlank() }
                        ?: return DriveLookupResult.NotFound
                    val name = first.optString("name", BACKUP_CLOUD_FILENAME)
                    val size = first.optString("size", "0").toLongOrNull() ?: 0L
                    val modTimeMs = parseRfc3339Millis(first.optString("modifiedTime", ""))
                    DriveLookupResult.Found(
                        DriveBackupFileInfo(id = id, name = name, sizeBytes = size, modifiedTimeMs = modTimeMs)
                    )
                }
            }
        } catch (e: Exception) {
            DriveLookupResult.Error(-1, e.localizedMessage ?: "Network error checking Google Drive backup")
        } finally {
            conn.disconnect()
        }
    }

    private fun initiateResumableUpload(
        accessToken: String,
        existingFileId: String?,
        totalBytes: Long
    ): UploadSessionResult {
        val endpoint = if (existingFileId != null) {
            "https://www.googleapis.com/upload/drive/v3/files/${URLEncoder.encode(existingFileId, "UTF-8")}?uploadType=resumable"
        } else {
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable"
        }
        val metadata = JSONObject().apply {
            put("name", BACKUP_CLOUD_FILENAME)
            put("mimeType", "application/gzip")
            if (existingFileId == null) {
                put("parents", JSONArray().put("appDataFolder"))
            }
        }
        val metadataBytes = metadata.toString().toByteArray(Charsets.UTF_8)

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            // Use POST + X-HTTP-Method-Override: PATCH when updating so Android HttpURLConnection never rejects PATCH
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = 30_000
            if (existingFileId != null) {
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
            }
            setRequestProperty("Authorization", "Bearer ${accessToken.trim()}")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Type", "application/gzip")
            setRequestProperty("X-Upload-Content-Length", totalBytes.toString())
            setFixedLengthStreamingMode(metadataBytes.size)
        }
        return try {
            conn.outputStream.use { it.write(metadataBytes) }
            val code = conn.responseCode
            if (code in 200..299) {
                UploadSessionResult(
                    locationUrl = conn.getHeaderField("Location"),
                    httpCode = code,
                    errorMessage = null
                )
            } else {
                UploadSessionResult(
                    locationUrl = null,
                    httpCode = code,
                    errorMessage = readGoogleApiError(conn) ?: "Google Drive upload rejected (HTTP $code)"
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun streamFileToResumableUrl(
        uploadUrl: String,
        accessToken: String,
        file: File
    ): UploadPutResult {
        val parsed = URL(uploadUrl)
        if (!parsed.protocol.equals("https", ignoreCase = true) ||
            !parsed.host.endsWith("googleapis.com", ignoreCase = true)
        ) {
            return UploadPutResult(false, 0, "Invalid Google Drive upload URL")
        }
        val totalLength = file.length()
        val conn = (parsed.openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer ${accessToken.trim()}")
            setRequestProperty("Content-Type", "application/gzip")
            setFixedLengthStreamingMode(totalLength)
        }
        return try {
            BufferedInputStream(FileInputStream(file)).use { input ->
                BufferedOutputStream(conn.outputStream).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                    output.flush()
                }
            }
            val code = conn.responseCode
            if (code in 200..299) {
                UploadPutResult(true, code, null)
            } else {
                UploadPutResult(
                    success = false,
                    httpCode = code,
                    errorMessage = readGoogleApiError(conn) ?: "Google Drive upload failed (HTTP $code)"
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readGoogleApiError(conn: HttpURLConnection): String? {
        val errBody = runCatching {
            conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        if (errBody.isBlank()) return null
        return runCatching {
            JSONObject(errBody).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun revokeTokenBestEffort(accessToken: String) {
        val body = "token=${URLEncoder.encode(accessToken.trim(), "UTF-8")}".toByteArray(Charsets.UTF_8)
        val conn = (URL("https://oauth2.googleapis.com/revoke").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setFixedLengthStreamingMode(body.size)
        }
        try {
            conn.outputStream.use { it.write(body) }
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    private fun isGzipFile(file: File): Boolean {
        return try {
            FileInputStream(file).use { fis ->
                val b0 = fis.read()
                val b1 = fis.read()
                b0 == 0x1f && b1 == 0x8b
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun parseRfc3339Millis(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Throwable) {
            }
        }
        return 0L
    }
}
