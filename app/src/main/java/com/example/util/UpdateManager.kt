package com.example.util

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import com.example.receiver.AlarmReceiver
import com.example.receiver.UpdateReceiver
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.getAppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ui.i18n.getSavedAppLanguage
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val downloadUrl: String,
        val releaseNotes: String
    ) : UpdateCheckResult()

    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String,
        val downloadUrl: String?
    ) : UpdateCheckResult()

    data class Error(val message: String) : UpdateCheckResult()
}

object UpdateManager {

    private const val TAG = "UpdateManager"
    private const val GITHUB_API_URL = "https://api.github.com/repos/ChadRat/Pixel-Parking/releases/latest"
    const val NOTIFICATION_CHANNEL_ID = "update_channel"
    // Dedicated non-overlapping notification ID range (ParkingNotificationHelper uses 1001..1008)
    const val NOTIFICATION_ID_UPDATE_ALERT = 3001
    const val NOTIFICATION_ID_PROGRESS = 3002
    const val NOTIFICATION_ID_COMPLETED = 3003

    private val updateScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val isDownloading = java.util.concurrent.atomic.AtomicBoolean(false)

    fun isTrustedUpdateUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return try {
            val parsed = URL(url.trim())
            val scheme = parsed.protocol.lowercase()
            val host = parsed.host.lowercase()
            val path = parsed.path
            scheme == "https" && (
                (host == "github.com" && path.startsWith("/ChadRat/Pixel-Parking/", ignoreCase = true)) ||
                    host == "objects.githubusercontent.com" ||
                    host == "release-assets.githubusercontent.com" ||
                    host.endsWith(".githubusercontent.com")
                )
        } catch (_: Exception) {
            false
        }
    }

    fun isInsideUpdateDir(context: Context, file: File): Boolean {
        return try {
            if (!file.name.endsWith(".apk", ignoreCase = true)) return false
            val canonicalFile = file.canonicalFile
            val allowedDirs = listOfNotNull(
                context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                context.applicationContext.cacheDir
            ).map { it.canonicalPath + File.separator }
            allowedDirs.any { canonicalFile.path.startsWith(it) }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Picks the phone APK from GitHub release assets:
     * - Strictly requires `.apk` extension (never falls back to `.zip`/`.sha256`/`.aab`)
     * - Excludes Wear OS APKs (`wear` in filename)
     * - Prefers phone-named APKs (`app` / `pixel`) when multiple APKs exist
     */
    fun selectPhoneApkDownloadUrl(assets: org.json.JSONArray?): String {
        if (assets == null || assets.length() == 0) return ""
        val candidates = mutableListOf<Pair<String, String>>()
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "").trim()
            val url = asset.optString("browser_download_url", "").trim()
            if (name.endsWith(".apk", ignoreCase = true) &&
                url.isNotEmpty() &&
                !name.contains("wear", ignoreCase = true)
            ) {
                candidates.add(name to url)
            }
        }
        if (candidates.isEmpty()) return ""
        val preferred = candidates.firstOrNull { (name, _) ->
            name.contains("pixel", ignoreCase = true) || name.contains("app", ignoreCase = true)
        }
        return (preferred ?: candidates.first()).second
    }

    fun checkForUpdates(
        context: Context,
        isAutomatic: Boolean = false,
        language: AppLanguage,
        onResult: ((UpdateCheckResult) -> Unit)? = null
    ) {
        updateScope.launch {
            val isGreek = language == AppLanguage.GREEK
            var connection: HttpURLConnection? = null
            try {
                val url = URL(GITHUB_API_URL)
                connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/vnd.github.v3+json")
                connection.setRequestProperty("User-Agent", "PixelParking/${BuildConfig.VERSION_NAME}")
                connection.connectTimeout = 15000
                connection.readTimeout = 15000

                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    val response = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(response)
                    val tagName = json.optString("tag_name", "")
                    val releaseNotes = json.optString("body", "")
                    val assets = json.optJSONArray("assets")

                    val downloadUrl = selectPhoneApkDownloadUrl(assets)

                    val latestVersion = stripVersionPrefix(tagName)
                    val currentVersion = stripVersionPrefix(BuildConfig.VERSION_NAME)

                    if (downloadUrl.isNotEmpty() && isNewerVersion(currentVersion, latestVersion)) {
                        withContext(Dispatchers.Main) {
                            showUpdateNotification(context, downloadUrl, latestVersion, language)
                            if (!isAutomatic) {
                                Toast.makeText(
                                    context,
                                    if (isGreek) {
                                        "Βρέθηκε ενημέρωση (v$latestVersion)! Δείτε τις ειδοποιήσεις ή πατήστε Λήψη."
                                    } else {
                                        "Update found (v$latestVersion)! Check notifications or tap download."
                                    },
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            onResult?.invoke(
                                UpdateCheckResult.UpdateAvailable(
                                    latestVersion = latestVersion,
                                    downloadUrl = downloadUrl,
                                    releaseNotes = releaseNotes
                                )
                            )
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            if (!isAutomatic) {
                                Toast.makeText(
                                    context,
                                    if (isGreek) {
                                        "Έχετε την τελευταία έκδοση (v$currentVersion)"
                                    } else {
                                        "You are on the latest version (v$currentVersion)"
                                    },
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            onResult?.invoke(
                                UpdateCheckResult.UpToDate(
                                    currentVersion = currentVersion,
                                    latestVersion = latestVersion.ifEmpty { currentVersion },
                                    downloadUrl = downloadUrl.ifEmpty { null }
                                )
                            )
                        }
                    }
                } else {
                    val errorMsg = "HTTP ${connection.responseCode}"
                    Log.w(TAG, "Update check failed: $errorMsg")
                    withContext(Dispatchers.Main) {
                        if (!isAutomatic) {
                            Toast.makeText(
                                context,
                                if (isGreek) "Αποτυχία ελέγχου ενημερώσεων ($errorMsg)" else "Failed to check for updates ($errorMsg)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        onResult?.invoke(UpdateCheckResult.Error(errorMsg))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception checking for updates", e)
                withContext(Dispatchers.Main) {
                    if (!isAutomatic) {
                        Toast.makeText(
                            context,
                            if (isGreek) "Σφάλμα ελέγχου ενημερώσεων: ${e.localizedMessage}" else "Error checking for updates: ${e.localizedMessage}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    onResult?.invoke(UpdateCheckResult.Error(e.localizedMessage ?: if (isGreek) "Άγνωστο σφάλμα δικτύου" else "Unknown network error"))
                }
            } finally {
                try { connection?.disconnect() } catch (_: Exception) {}
            }
        }
    }

    private fun stripVersionPrefix(version: String): String {
        val trimmed = version.trim()
        return if (trimmed.startsWith("v", ignoreCase = true)) {
            trimmed.substring(1).trim()
        } else {
            trimmed
        }
    }

    fun isNewerVersion(current: String, latest: String): Boolean {
        return try {
            val curClean = stripVersionPrefix(current).substringBefore("-").trim()
            val latClean = stripVersionPrefix(latest).substringBefore("-").trim()

            if (curClean.isEmpty() || latClean.isEmpty()) return false
            if (curClean.equals(latClean, ignoreCase = true)) return false

            val curParts = curClean.split(".")
            val latParts = latClean.split(".")

            // 1. Direct decimal comparison when both are 2-part versions (e.g. 0.7 vs 0.65, 0.8 vs 0.75)
            if (curParts.size == 2 && latParts.size == 2) {
                val curDouble = curClean.toDoubleOrNull()
                val latDouble = latClean.toDoubleOrNull()
                if (curDouble != null && latDouble != null) {
                    return latDouble > curDouble
                }
            }

            // 2. Multi-part comparison (handles mixed 2-part like 0.8 vs 3-part like 0.75.1 cleanly)
            val maxLen = maxOf(curParts.size, latParts.size)
            val hasTwoPartDecimal = (curParts.size == 2 || latParts.size == 2) &&
                curParts.firstOrNull() == "0" && latParts.firstOrNull() == "0"

            for (i in 0 until maxLen) {
                val curRaw = curParts.getOrNull(i) ?: "0"
                val latRaw = latParts.getOrNull(i) ?: "0"

                val curNum = curRaw.toIntOrNull()
                val latNum = latRaw.toIntOrNull()

                if (curNum != null && latNum != null) {
                    val normalizedCur: Int
                    val normalizedLat: Int
                    if (hasTwoPartDecimal && i == 1 && curRaw.length != latRaw.length) {
                        val maxDigits = maxOf(curRaw.length, latRaw.length)
                        normalizedCur = curRaw.padEnd(maxDigits, '0').toIntOrNull() ?: curNum
                        normalizedLat = latRaw.padEnd(maxDigits, '0').toIntOrNull() ?: latNum
                    } else {
                        normalizedCur = curNum
                        normalizedLat = latNum
                    }

                    if (normalizedLat > normalizedCur) return true
                    if (normalizedLat < normalizedCur) return false
                } else {
                    val comp = latRaw.compareTo(curRaw, ignoreCase = true)
                    if (comp > 0) return true
                    if (comp < 0) return false
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    fun showUpdateNotification(
        context: Context,
        downloadUrl: String,
        versionName: String = "",
        language: AppLanguage
    ) {
        if (!isTrustedUpdateUrl(downloadUrl)) {
            Log.w(TAG, "Refusing to show update notification for untrusted URL: $downloadUrl")
            return
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val strings = getAppStrings(language)
        val isGreek = language == AppLanguage.GREEK

        ensureNotificationChannel(context, language)

        // PendingIntent to start in-app download
        val downloadIntent = Intent(context, UpdateReceiver::class.java).apply {
            action = "com.example.ACTION_DOWNLOAD_UPDATE"
            putExtra("EXTRA_DOWNLOAD_URL", downloadUrl)
            putExtra("EXTRA_VERSION", versionName)
            setPackage(context.packageName)
        }
        val downloadPendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            downloadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Secondary action to open download directly in browser
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val browserPendingIntent = PendingIntent.getActivity(
            context,
            1,
            browserIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val versionSuffix = if (versionName.isNotEmpty()) " (v$versionName)" else ""
        val browserLabel = if (isGreek) "Πρόγραμμα περιήγησης" else "Browser"
        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_car)
            .setContentTitle(strings.appName)
            .setContentText("${strings.updateAvailable}$versionSuffix")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(downloadPendingIntent)
            .addAction(android.R.drawable.stat_sys_download, strings.download, downloadPendingIntent)
            .addAction(android.R.drawable.ic_menu_view, browserLabel, browserPendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_UPDATE_ALERT, notification)
    }

    fun startDownload(
        context: Context,
        downloadUrl: String,
        language: AppLanguage = context.getSavedAppLanguage(),
        launchInstallerImmediately: Boolean = true
    ) {
        updateScope.launch {
            downloadUpdateSuspend(context, downloadUrl, language, launchInstallerImmediately)
        }
    }

    suspend fun downloadUpdateSuspend(
        context: Context,
        downloadUrl: String,
        language: AppLanguage = context.getSavedAppLanguage(),
        launchInstallerImmediately: Boolean = true
    ) {
        val appContext = context.applicationContext
        val strings = getAppStrings(language)
        val isGreek = language == AppLanguage.GREEK

        if (!isTrustedUpdateUrl(downloadUrl)) {
            Log.w(TAG, "Blocked untrusted update download URL: $downloadUrl")
            return
        }

        if (!isDownloading.compareAndSet(false, true)) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    appContext,
                    if (isGreek) "Η λήψη ενημέρωσης είναι ήδη σε εξέλιξη..." else "Update download already in progress...",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }

        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel(appContext, language)

        withContext(Dispatchers.Main) {
            Toast.makeText(
                appContext,
                if (isGreek) "Λήψη ενημέρωσης στο παρασκήνιο..." else "Downloading update in background...",
                Toast.LENGTH_SHORT
            ).show()
        }

        var connection: HttpURLConnection? = null
        var apkFile: File? = null
        try {
            val progressBuilder = NotificationCompat.Builder(appContext, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(strings.appName)
                .setContentText(if (isGreek) "Λήψη ενημέρωσης..." else "Downloading update...")
                .setProgress(100, 0, true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)

            notificationManager.notify(NOTIFICATION_ID_PROGRESS, progressBuilder.build())

            connection = openConnectionWithRedirects(downloadUrl)
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("Server returned HTTP $responseCode")
            }

            val contentLength = connection.contentLength.toLong()
            val downloadDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: appContext.cacheDir
            if (!downloadDir.exists()) {
                downloadDir.mkdirs()
            }

            val targetApk = File(downloadDir, "PixelParking_update.apk")
            apkFile = targetApk
            if (targetApk.exists()) {
                targetApk.delete()
            }

            connection.inputStream.use { inputStream ->
                FileOutputStream(targetApk).use { outputStream ->
                    val buffer = ByteArray(16384)
                    var bytesRead: Int
                    var totalBytesRead = 0L
                    var lastProgressUpdate = System.currentTimeMillis()

                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        outputStream.write(buffer, 0, bytesRead)
                        totalBytesRead += bytesRead

                        val now = System.currentTimeMillis()
                        if (now - lastProgressUpdate > 350) {
                            lastProgressUpdate = now
                            if (contentLength > 0) {
                                val progress = (totalBytesRead * 100 / contentLength).toInt().coerceIn(0, 100)
                                val mbDownloaded = totalBytesRead / (1024 * 1024)
                                val mbTotal = contentLength / (1024 * 1024)
                                val progressLabel = if (isGreek) {
                                    "Λήψη: $progress% ($mbDownloaded MB / $mbTotal MB)"
                                } else {
                                    "Downloading: $progress% ($mbDownloaded MB / $mbTotal MB)"
                                }
                                progressBuilder.setProgress(100, progress, false)
                                    .setContentText(progressLabel)
                            } else {
                                val progressLabel = if (isGreek) {
                                    "Λήψη: ${totalBytesRead / (1024 * 1024)} MB"
                                } else {
                                    "Downloading: ${totalBytesRead / (1024 * 1024)} MB"
                                }
                                progressBuilder.setProgress(100, 0, true)
                                    .setContentText(progressLabel)
                            }
                            notificationManager.notify(NOTIFICATION_ID_PROGRESS, progressBuilder.build())
                        }
                    }

                    outputStream.flush()
                }
            }

            notificationManager.cancel(NOTIFICATION_ID_PROGRESS)

            if (targetApk.exists() && targetApk.length() > 500_000L) {
                Log.i(TAG, "Update APK downloaded successfully: ${targetApk.absolutePath} (${targetApk.length()} bytes)")
                withContext(Dispatchers.Main) {
                    showCompletedNotification(appContext, targetApk, language)
                    if (launchInstallerImmediately) {
                        installApk(appContext, targetApk, language)
                    }
                }
            } else {
                throw IllegalStateException("Downloaded file is incomplete or corrupt (${targetApk.length()} bytes)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Direct APK download failed, falling back to browser", e)
            runCatching { apkFile?.delete() }
            notificationManager.cancel(NOTIFICATION_ID_PROGRESS)

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    appContext,
                    if (isGreek) "Σφάλμα λήψης, άνοιγμα στο πρόγραμμα περιήγησης..." else "Download error, opening in browser...",
                    Toast.LENGTH_LONG
                ).show()
                if (launchInstallerImmediately) {
                    openInBrowser(appContext, downloadUrl)
                }
            }
        } finally {
            isDownloading.set(false)
            try {
                connection?.disconnect()
            } catch (_: Exception) {}
        }
    }

    private fun openConnectionWithRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        var redirectCount = 0

        while (redirectCount < 6) {
            if (!isTrustedUpdateUrl(currentUrl)) {
                throw SecurityException("Untrusted update redirect URL: $currentUrl")
            }
            val url = URL(currentUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 20000
            conn.readTimeout = 40000
            conn.setRequestProperty("User-Agent", "PixelParking/${BuildConfig.VERSION_NAME}")
            conn.setRequestProperty("Accept", "application/octet-stream, application/vnd.android.package-archive, */*")

            val status = conn.responseCode
            if (status == HttpURLConnection.HTTP_MOVED_TEMP ||
                status == HttpURLConnection.HTTP_MOVED_PERM ||
                status == HttpURLConnection.HTTP_SEE_OTHER ||
                status == 307 || status == 308) {
                val newUrl = conn.getHeaderField("Location")
                conn.disconnect()
                if (newUrl != null) {
                    currentUrl = newUrl
                    redirectCount++
                    continue
                }
            }
            return conn
        }
        throw IllegalStateException("Too many HTTP redirects from server")
    }

    private fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val authority = "${context.packageName}.fileprovider"
        val apkUri = FileProvider.getUriForFile(context, authority, apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
    }

    fun installApk(context: Context, apkFile: File, language: AppLanguage = context.getSavedAppLanguage()) {
        val isGreek = language == AppLanguage.GREEK
        try {
            if (!isInsideUpdateDir(context, apkFile) || !apkFile.exists() || apkFile.length() < 100_000L) {
                Log.e(TAG, "Cannot install: invalid or untrusted APK file")
                return
            }

            val installIntent = buildInstallIntent(context, apkFile)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(
                            context,
                            if (isGreek) {
                                "Παρακαλώ παραχωρήστε άδεια εγκατάστασης ενημερώσεων όταν ζητηθεί"
                            } else {
                                "Please grant permission to install updates when prompted"
                            },
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            context.startActivity(installIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch installer", e)
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(
                    context,
                    if (isGreek) "Αδυναμία ανοίγματος εγκαταστάτη: ${e.localizedMessage}" else "Could not open installer: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun showCompletedNotification(context: Context, apkFile: File, language: AppLanguage = context.getSavedAppLanguage()) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val strings = getAppStrings(language)
        val isGreek = language == AppLanguage.GREEK
        ensureNotificationChannel(context, language)

        // Direct Activity PendingIntent (no BroadcastReceiver trampoline, compliant with Android 12+ / targetSdk 36)
        val installIntent = buildInstallIntent(context, apkFile)
        val installPendingIntent = PendingIntent.getActivity(
            context,
            2,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completedBody = if (isGreek) "Η λήψη ολοκληρώθηκε! Πατήστε για εγκατάσταση." else "Download complete! Tap to install."
        val installActionLabel = if (isGreek) "Εγκατάσταση" else "Install"
        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(strings.appName)
            .setContentText(completedBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(installPendingIntent)
            .addAction(android.R.drawable.ic_menu_upload, installActionLabel, installPendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_COMPLETED, notification)
    }

    fun openInBrowser(context: Context, url: String) {
        if (!isTrustedUpdateUrl(url)) {
            Log.w(TAG, "Blocked opening untrusted update URL in browser: $url")
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open browser", e)
        }
    }

    fun ensureNotificationChannel(context: Context, language: AppLanguage = context.getSavedAppLanguage()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val strings = getAppStrings(language)
            val isGreek = language == AppLanguage.GREEK
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                strings.notificationChannelUpdatesName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = if (isGreek) {
                    "Ειδοποιήσεις για νέες ενημερώσεις του Pixel Parking και πρόοδο λήψης"
                } else {
                    "Notifications for new Pixel Parking updates and download progress"
                }
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private const val UNIQUE_DAILY_UPDATE_WORK_NAME = "PixelParkingDailyUpdateCheck"

    fun scheduleDailyUpdateCheck(context: Context) {
        val appCtx = context.applicationContext
        // 1. Cancel any legacy AlarmManager.RTC_WAKEUP repeating alarm from older versions
        try {
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val legacyIntent = Intent(appCtx, AlarmReceiver::class.java).apply {
                action = "com.example.ACTION_DAILY_UPDATE_CHECK"
            }
            val legacyPi = PendingIntent.getBroadcast(
                appCtx,
                0,
                legacyIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (legacyPi != null) {
                alarmManager?.cancel(legacyPi)
                legacyPi.cancel()
            }
        } catch (_: Throwable) {}

        // 2. Schedule Doze-friendly WorkManager periodic check (only when connected & battery not low)
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val workRequest = PeriodicWorkRequestBuilder<DailyUpdateCheckWorker>(
                24, TimeUnit.HOURS,
                3, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                UNIQUE_DAILY_UPDATE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to schedule WorkManager daily update check: ${e.message}")
        }
    }
}

class DailyUpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val language = ctx.getSavedAppLanguage()
        withTimeoutOrNull(25_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                UpdateManager.checkForUpdates(
                    context = ctx,
                    isAutomatic = true,
                    language = language
                ) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
        return Result.success()
    }
}

