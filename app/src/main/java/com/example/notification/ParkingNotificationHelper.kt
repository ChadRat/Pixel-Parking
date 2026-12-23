package com.example.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.entity.ParkingSpot
import com.example.data.entity.isBluetoothEntry
import com.example.data.entity.isGeofenceEntry
import com.example.data.entity.isUndergroundFallback
import com.example.receiver.ParkingAlarmDismissReceiver
import com.example.receiver.ParkingTimerActionReceiver
import com.example.sensor.LocationHelper
import com.example.ui.i18n.getAppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

object ParkingNotificationHelper {

    const val CHANNEL_PARKING_ALERTS = "autopark_channel_alerts"
    const val CHANNEL_RADAR_SERVICE = "autopark_channel_radar"
    const val CHANNEL_TIMER_ALARM = "autopark_channel_timer_alarm_v2"
    private const val LEGACY_CHANNEL_TIMER_ALARM = "autopark_channel_timer_alarm"
    const val CHANNEL_TIMER_RUNNING = "autopark_channel_timer_running"
    const val CHANNEL_CAR_CONNECTION_WATCHER = "autopark_channel_connection_watcher"

    const val NOTIFICATION_ID_PARKED = 1001
    const val NOTIFICATION_ID_SERVICE = 1002
    const val NOTIFICATION_ID_GENERAL = 1003
    const val NOTIFICATION_ID_TIMER_ALARM = 1004
    const val NOTIFICATION_ID_TIMER_RUNNING = 1005
    const val NOTIFICATION_ID_TIMER_STOPPED = 1006
    const val NOTIFICATION_ID_AUTOPARK_SAVING = 1007
    const val NOTIFICATION_ID_CAR_WATCHER = 1008

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val strings = context.getAppStrings()

            // Remove legacy noisy alarm channel so audio/vibration is controlled exclusively by AlarmSoundHelper
            runCatching { notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_TIMER_ALARM) }

            val alertsChannel = NotificationChannel(
                CHANNEL_PARKING_ALERTS,
                strings.notificationChannelAlertsName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = strings.notificationChannelAlertsDesc
                enableLights(true)
                enableVibration(true)
                setShowBadge(true)
            }

            val serviceChannel = NotificationChannel(
                CHANNEL_RADAR_SERVICE,
                strings.notificationChannelRadarName,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = strings.notificationChannelRadarDesc
            }

            val isGreek = strings.languageSection == "Γλώσσα"
            val alarmChannel = NotificationChannel(
                CHANNEL_TIMER_ALARM,
                if (isGreek) "Συναγερμός Χρονόμετρου Στάθμευσης" else "Parking Timer Alarm",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = if (isGreek) {
                    "Ειδοποιήσεις όταν λήγει το χρονόμετρο στάθμευσης (ο ήχος ελέγχεται από την εφαρμογή)"
                } else {
                    "Alerts when parking meter timer expires (audio managed by app alarm)"
                }
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                enableLights(true)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
                setBypassDnd(true)
            }

            val timerRunningChannel = NotificationChannel(
                CHANNEL_TIMER_RUNNING,
                if (isGreek) "Ενεργό Χρονόμετρο Στάθμευσης" else "Ongoing Parking Timer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = if (isGreek) {
                    "Συνεχής κατάσταση ενεργού χρονόμετρου στάθμευσης"
                } else {
                    "Continuous status of active parking timer"
                }
                setShowBadge(false)
            }

            val watcherChannel = NotificationChannel(
                CHANNEL_CAR_CONNECTION_WATCHER,
                if (strings.languageSection == "Γλώσσα") "Παρακολούθηση σύνδεσης οχήματος" else "Vehicle Connection Watcher",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = if (strings.languageSection == "Γλώσσα") "Αθόρυβη παρακολούθηση που διατηρεί την εφαρμογή ενεργή κατά την οδήγηση" else "Silent monitor that keeps Pixel Parking alive while driving to save parking spot upon disconnect"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }

            notificationManager.createNotificationChannel(alertsChannel)
            notificationManager.createNotificationChannel(serviceChannel)
            notificationManager.createNotificationChannel(alarmChannel)
            notificationManager.createNotificationChannel(timerRunningChannel)
            notificationManager.createNotificationChannel(watcherChannel)
        }
    }

    fun buildCarConnectionNotification(context: Context, carName: String): android.app.Notification {
        createNotificationChannels(context)
        val strings = context.getAppStrings()
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingContentIntent = PendingIntent.getActivity(
            context,
            0,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val text = if (strings.languageSection == "Γλώσσα") {
            "Συνδέθηκε BT ($carName) • Αναμονή αποσύνδεσης BT"
        } else {
            "BT connected ($carName) • Waiting for BT disconnect"
        }

        return NotificationCompat.Builder(context, CHANNEL_CAR_CONNECTION_WATCHER)
            .setSmallIcon(R.drawable.ic_notification_car)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(pendingContentIntent)
            .build()
    }

    fun buildPersistentMonitorNotification(context: Context, carName: String? = null): android.app.Notification {
        createNotificationChannels(context)
        val strings = context.getAppStrings()
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingContentIntent = PendingIntent.getActivity(
            context,
            0,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val text = if (!carName.isNullOrBlank()) {
            if (strings.languageSection == "Γλώσσα") {
                "Συνδέθηκε BT ($carName) • Αναμονή αποσύνδεσης BT"
            } else {
                "BT connected ($carName) • Waiting for BT disconnect"
            }
        } else {
            if (strings.languageSection == "Γλώσσα") {
                "Αναμονή για σύνδεση BT"
            } else {
                "Waiting for BT connection"
            }
        }

        return NotificationCompat.Builder(context, CHANNEL_CAR_CONNECTION_WATCHER)
            .setSmallIcon(R.drawable.ic_notification_car)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(pendingContentIntent)
            .build()
    }

    fun showCarParkedNotification(context: Context, spot: ParkingSpot, isSilentUpdate: Boolean = false) {
        createNotificationChannels(context)
        val strings = context.getAppStrings()

        // Main Tap Intent -> Open App
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("spot_id", spot.id)
            putExtra("action", "view_spot")
        }
        val pendingContentIntent = PendingIntent.getActivity(
            context,
            0,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action 1: Navigate with Google Maps
        val mapUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${spot.latitude},${spot.longitude}&travelmode=walking")
        val mapIntent = Intent(Intent.ACTION_VIEW, mapUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pendingMapIntent = PendingIntent.getActivity(
            context,
            1,
            mapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action 2: Open Waypoint Direction in App
        val compassIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action", "open_radar")
            putExtra("spot_id", spot.id)
        }
        val pendingCompassIntent = PendingIntent.getActivity(
            context,
            2,
            compassIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val addressText = spot.address.ifBlank {
            LocationHelper.formatCoordinates(spot.latitude, spot.longitude)
        }
        val accMeters = spot.accuracyMeters.toInt().coerceAtLeast(1)

        val builder = NotificationCompat.Builder(context, CHANNEL_PARKING_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_car)
            .setPriority(if (isSilentUpdate) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(isSilentUpdate)
            .setSilent(isSilentUpdate)
            .setContentIntent(pendingContentIntent)
            .addAction(android.R.drawable.ic_dialog_map, strings.notificationActionGoogleMaps, pendingMapIntent)
            .addAction(android.R.drawable.ic_menu_compass, strings.notificationActionWaypointDirection, pendingCompassIntent)
        if (!isSilentUpdate) {
            builder.setDefaults(NotificationCompat.DEFAULT_ALL)
        }

        if (spot.isUndergroundFallback) {
            val undergroundBody = when {
                spot.isGeofenceEntry -> String.format(
                    strings.undergroundSavedWalkAwayMessage,
                    addressText,
                    accMeters
                )
                spot.isBluetoothEntry -> String.format(
                    strings.undergroundSavedBtMessage,
                    addressText,
                    accMeters,
                    spot.bluetoothDeviceName?.ifBlank { "Bluetooth" } ?: "Bluetooth"
                )
                else -> String.format(
                    strings.undergroundSavedManualMessage,
                    addressText,
                    accMeters
                )
            }
            builder
                .setContentTitle(strings.undergroundSavedNotificationTitle)
                .setContentText(undergroundBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(undergroundBody))
        } else {
            val savedHeader = if (!spot.bluetoothDeviceName.isNullOrBlank()) {
                "${spot.bluetoothDeviceName} • ${strings.notificationParkingLocationSaved}"
            } else {
                strings.notificationParkingLocationSaved
            }
            val combinedText = "$savedHeader • $addressText"
            builder
                .setContentText(combinedText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(combinedText))
        }

        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (notificationManager != null) {
                notificationManager.notify(NOTIFICATION_ID_PARKED, builder.build())
            } else {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_PARKED, builder.build())
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }

        // If the notification text is currently coordinates, check if a street name can be resolved to upgrade the notification silently
        if (!isSilentUpdate && LocationHelper.isCoordinatesString(spot.address) && (spot.latitude != 0.0 || spot.longitude != 0.0)) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val resolved = LocationHelper.getStreetNameOrCoordinates(context, spot.latitude, spot.longitude)
                    if (!LocationHelper.isCoordinatesString(resolved) && resolved != spot.address) {
                        val db = com.example.data.database.AppDatabase.getDatabase(context)
                        val repo = com.example.data.repository.ParkingRepository(db.parkingSpotDao(), db.bluetoothCarDeviceDao())
                        val updatedSpot = spot.copy(address = resolved)
                        repo.updateParkingSpot(updatedSpot)
                        try {
                            com.example.wear.WearDataLayerBridge.getInstance(context).syncParkingSpot(updatedSpot)
                        } catch (_: Throwable) {}
                        showCarParkedNotification(context, updatedSpot, isSilentUpdate = true)
                    }
                } catch (_: Throwable) {}
            }
        }
    }

    fun showSystemNotification(context: Context, message: String) {
        showSystemNotification(context, null, message)
    }

    fun showSystemNotification(context: Context, title: String?, message: String) {
        createNotificationChannels(context)
        val strings = context.getAppStrings()

        val fullMessage = when {
            title.isNullOrBlank() || title == "Pixel Parking" || title == strings.appName -> message
            else -> "$title • $message"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_PARKING_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_car)
            .setContentText(fullMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullMessage))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        try {
            NotificationManagerCompat.from(context).notify(System.currentTimeMillis().toInt(), builder.build())
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    /**
     * Continuous, non-dismissible system notification for ongoing timer with Open App action button.
     */
    fun showOngoingTimerNotification(context: Context, remainingSeconds: Long) {
        createNotificationChannels(context)
        val strings = context.getAppStrings()

        val hours = (remainingSeconds / 3600).toInt()
        val minutes = ((remainingSeconds % 3600) / 60).toInt()
        val secs = (remainingSeconds % 60).toInt()
        val formattedTime = if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, secs)
        }

        // Tap content -> bring app to Home Tab
        val appIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action", "open_home")
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            201,
            appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppBtnText = if (strings.languageSection == "Γλώσσα") "Άνοιγμα Εφαρμογής" else "Open App"
        val text = if (strings.languageSection == "Γλώσσα") "Χρονόμετρο στάθμευσης: $formattedTime" else "Parking timer remaining: $formattedTime"

        val builder = NotificationCompat.Builder(context, CHANNEL_TIMER_RUNNING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_directions,
                openAppBtnText,
                contentPendingIntent
            )

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_TIMER_RUNNING, builder.build())
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    fun dismissOngoingTimerNotification(context: Context) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(NOTIFICATION_ID_TIMER_RUNNING)
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    /**
     * System notification informing user that timer was stopped, with option to Continue Timer.
     */
    fun showTimerStoppedNotification(context: Context) {
        createNotificationChannels(context)
        val strings = context.getAppStrings()

        val appIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action", "open_home")
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            301,
            appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val continueIntent = Intent(context, ParkingTimerActionReceiver::class.java).apply {
            action = ParkingTimerActionReceiver.ACTION_RESUME_TIMER
        }
        val continuePendingIntent = PendingIntent.getBroadcast(
            context,
            302,
            continueIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = if (strings.languageSection == "Γλώσσα") "Το χρονόμετρο στάθμευσης έχει τεθεί σε παύση." else "The parking timer has been stopped."
        val continueLabel = if (strings.languageSection == "Γλώσσα") "Συνέχιση Χρονομέτρου" else "Continue Timer"

        val builder = NotificationCompat.Builder(context, CHANNEL_PARKING_ALERTS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_media_play,
                continueLabel,
                continuePendingIntent
            )

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_TIMER_STOPPED, builder.build())
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    fun dismissTimerStoppedNotification(context: Context) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(NOTIFICATION_ID_TIMER_STOPPED)
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    fun showTimerExpiredNotification(context: Context, title: String?, message: String) {
        createNotificationChannels(context)
        val strings = context.getAppStrings()

        val fullMessage = when {
            title.isNullOrBlank() || title == "Pixel Parking" || title == strings.appName -> "${strings.alarmExpiredTitle} • $message"
            else -> "$title • $message"
        }

        // Tap content -> bring app to front
        val appIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action", "timer_expired")
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            101,
            appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Dismiss action -> triggers broadcast receiver to silence alarm and dismiss notification
        val dismissIntent = Intent(context, ParkingAlarmDismissReceiver::class.java).apply {
            action = ParkingAlarmDismissReceiver.ACTION_DISMISS_ALARM
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            102,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_TIMER_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentText(fullMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullMessage))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC) // Shows on lockscreen
            .setOngoing(true) // Does NOT autohide while ringtone is ringing
            .setAutoCancel(false)
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(dismissPendingIntent)
            .setFullScreenIntent(contentPendingIntent, true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                strings.dismissAlarm,
                dismissPendingIntent
            )

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_TIMER_ALARM, builder.build())
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    fun dismissTimerExpiredNotification(context: Context) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(NOTIFICATION_ID_TIMER_ALARM)
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }
}
