package com.example.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.MainActivity
import com.example.notification.ParkingNotificationHelper
import com.example.ui.i18n.getAppStrings
import com.example.util.AlarmSoundHelper

/**
 * Reliable background AlarmManager receiver & scheduler for the Parking Timer.
 * Ensures expiration alarms and early reminders fire even when the app is backgrounded,
 * in Doze mode, or killed by the OS, and reschedules active timers after device reboot.
 */
class ParkingTimerAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ParkingTimerAlarmRcvr"
        const val PREFS_NAME = "pixel_parking_prefs"

        const val KEY_TIMER_END_TIMESTAMP = "parking_timer_end_timestamp"
        const val KEY_TIMER_TOTAL_SECONDS = "parking_timer_total_seconds"
        const val KEY_TIMER_REMAINING_SECONDS = "parking_timer_remaining_seconds"
        const val KEY_TIMER_IS_RUNNING = "parking_timer_is_running"
        const val KEY_TIMER_IS_PAUSED = "parking_timer_is_paused"
        const val KEY_TIMER_IS_STOPPED = "parking_timer_is_stopped"
        const val KEY_TIMER_ALARM_ACTIVE = "parking_timer_alarm_active"
        const val KEY_TIMER_TRIGGERED_ALERTS = "parking_timer_triggered_alerts"
        const val KEY_TIMER_REMINDERS = "parking_timer_reminders"
        private const val KEY_SCHEDULED_REMINDER_MINS = "parking_timer_scheduled_reminder_mins"

        const val ACTION_TIMER_EXPIRED = "com.example.ACTION_PARKING_TIMER_EXPIRED"
        const val ACTION_TIMER_REMINDER = "com.example.ACTION_PARKING_TIMER_REMINDER"
        const val ACTION_INTERNAL_TIMER_EXPIRED = "com.example.ACTION_INTERNAL_PARKING_TIMER_EXPIRED"

        private const val EXTRA_REMINDER_MINUTES = "reminder_minutes"
        private const val REQUEST_CODE_EXPIRED = 4100
        private const val REQUEST_CODE_REMINDER_BASE = 4200

        fun getTriggeredAlertMinutes(context: Context): MutableSet<Int> {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_TIMER_TRIGGERED_ALERTS, "").orEmpty()
            return raw.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .toMutableSet()
        }

        fun saveTriggeredAlertMinutes(context: Context, triggered: Set<Int>) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_TIMER_TRIGGERED_ALERTS, triggered.sorted().joinToString(","))
                .apply()
        }

        fun markAlertTriggeredIfNew(context: Context, alertMinutes: Int): Boolean {
            synchronized(this) {
                val triggered = getTriggeredAlertMinutes(context)
                if (alertMinutes in triggered) return false
                triggered.add(alertMinutes)
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit()
                    .putString(KEY_TIMER_TRIGGERED_ALERTS, triggered.sorted().joinToString(","))
                    .commit()
                return true
            }
        }

        fun clearAlarmActiveFlag(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_TIMER_ALARM_ACTIVE, false).apply()
        }

        fun scheduleAlarms(
            context: Context,
            endTimestampMs: Long,
            reminderMinutes: List<Int>,
            alreadyTriggeredMinutes: Set<Int>
        ) {
            val appContext = context.applicationContext
            cancelAllAlarms(appContext)
            val now = System.currentTimeMillis()
            if (endTimestampMs <= now) return

            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

            // 1. Schedule timer expiration alarm
            val expireIntent = Intent(appContext, ParkingTimerAlarmReceiver::class.java).apply {
                action = ACTION_TIMER_EXPIRED
            }
            val expirePendingIntent = PendingIntent.getBroadcast(
                appContext,
                REQUEST_CODE_EXPIRED,
                expireIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleSafe(
                appContext = appContext,
                alarmManager = alarmManager,
                triggerAtMs = endTimestampMs,
                operation = expirePendingIntent,
                useAlarmClock = true
            )

            // 2. Schedule early reminder alarms
            val scheduledMins = mutableSetOf<Int>()
            reminderMinutes
                .filter { it > 0 && it !in alreadyTriggeredMinutes }
                .distinct()
                .forEach { min ->
                    val triggerAt = endTimestampMs - min * 60_000L
                    if (triggerAt > now + 1_000L) {
                        val remIntent = Intent(appContext, ParkingTimerAlarmReceiver::class.java).apply {
                            action = ACTION_TIMER_REMINDER
                            putExtra(EXTRA_REMINDER_MINUTES, min)
                        }
                        val remPi = PendingIntent.getBroadcast(
                            appContext,
                            REQUEST_CODE_REMINDER_BASE + min,
                            remIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        scheduleSafe(
                            appContext = appContext,
                            alarmManager = alarmManager,
                            triggerAtMs = triggerAt,
                            operation = remPi,
                            useAlarmClock = false
                        )
                        scheduledMins.add(min)
                    }
                }

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_SCHEDULED_REMINDER_MINS, scheduledMins.joinToString(","))
                .apply()
        }

        fun cancelAllAlarms(context: Context) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

            val expireIntent = Intent(appContext, ParkingTimerAlarmReceiver::class.java).apply {
                action = ACTION_TIMER_EXPIRED
            }
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_CODE_EXPIRED,
                expireIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )?.let { pi ->
                alarmManager.cancel(pi)
                pi.cancel()
            }

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedMins = prefs.getString(KEY_SCHEDULED_REMINDER_MINS, "").orEmpty()
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
            val allMinsToCancel = (savedMins + listOf(5, 10, 15, 20, 30, 45, 60)).toSet()

            allMinsToCancel.forEach { min ->
                val remIntent = Intent(appContext, ParkingTimerAlarmReceiver::class.java).apply {
                    action = ACTION_TIMER_REMINDER
                    putExtra(EXTRA_REMINDER_MINUTES, min)
                }
                PendingIntent.getBroadcast(
                    appContext,
                    REQUEST_CODE_REMINDER_BASE + min,
                    remIntent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )?.let { pi ->
                    alarmManager.cancel(pi)
                    pi.cancel()
                }
            }
            prefs.edit().remove(KEY_SCHEDULED_REMINDER_MINS).apply()
        }

        const val DEFAULT_TIMER_REMINDERS = "60,30,15"

        fun rescheduleFromPrefs(context: Context) {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isRunning = prefs.getBoolean(KEY_TIMER_IS_RUNNING, false)
            val endTimestamp = prefs.getLong(KEY_TIMER_END_TIMESTAMP, 0L)
            if (!isRunning || endTimestamp <= 0L) return

            val now = System.currentTimeMillis()
            if (endTimestamp > now) {
                val remindersRaw = prefs.getString(KEY_TIMER_REMINDERS, DEFAULT_TIMER_REMINDERS) ?: DEFAULT_TIMER_REMINDERS
                val reminders = remindersRaw.split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                    .filter { it in 0..180 }
                val triggered = getTriggeredAlertMinutes(appContext)
                scheduleAlarms(appContext, endTimestamp, reminders, triggered)
                val remainingSecs = ((endTimestamp - now) / 1000L).coerceAtLeast(1L)
                ParkingNotificationHelper.showOngoingTimerNotification(appContext, remainingSecs)
            } else if ((now - endTimestamp) < 24L * 60L * 60L * 1000L) {
                triggerTimerExpiration(appContext)
            } else {
                prefs.edit()
                    .putBoolean(KEY_TIMER_IS_RUNNING, false)
                    .putLong(KEY_TIMER_END_TIMESTAMP, 0L)
                    .putLong(KEY_TIMER_REMAINING_SECONDS, 0L)
                    .apply()
            }
        }

        fun resumePersistedTimer(context: Context): Boolean {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isRunning = prefs.getBoolean(KEY_TIMER_IS_RUNNING, false)
            if (isRunning) return true
            val remainingSeconds = prefs.getLong(KEY_TIMER_REMAINING_SECONDS, 0L)
            if (remainingSeconds <= 0L) return false

            val endTimestamp = System.currentTimeMillis() + remainingSeconds * 1000L
            val remindersRaw = prefs.getString(KEY_TIMER_REMINDERS, DEFAULT_TIMER_REMINDERS) ?: DEFAULT_TIMER_REMINDERS
            val reminders = remindersRaw.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 0..180 }
            val triggered = reminders.filter { it > 0 && remainingSeconds <= it * 60L }.toSet()

            prefs.edit()
                .putLong(KEY_TIMER_END_TIMESTAMP, endTimestamp)
                .putBoolean(KEY_TIMER_IS_RUNNING, true)
                .putBoolean(KEY_TIMER_IS_PAUSED, false)
                .putBoolean(KEY_TIMER_IS_STOPPED, false)
                .putString(KEY_TIMER_TRIGGERED_ALERTS, triggered.sorted().joinToString(","))
                .commit()

            scheduleAlarms(appContext, endTimestamp, reminders, triggered)
            ParkingNotificationHelper.dismissTimerStoppedNotification(appContext)
            ParkingNotificationHelper.showOngoingTimerNotification(appContext, remainingSeconds)
            return true
        }

        fun triggerTimerExpiration(context: Context) {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val wasRunning = prefs.getBoolean(KEY_TIMER_IS_RUNNING, false)
            if (!wasRunning && prefs.getBoolean(KEY_TIMER_ALARM_ACTIVE, false)) {
                // Already expired & ringing
                return
            }

            cancelAllAlarms(appContext)
            prefs.edit()
                .putBoolean(KEY_TIMER_IS_RUNNING, false)
                .putBoolean(KEY_TIMER_IS_PAUSED, false)
                .putBoolean(KEY_TIMER_IS_STOPPED, false)
                .putLong(KEY_TIMER_END_TIMESTAMP, 0L)
                .putLong(KEY_TIMER_REMAINING_SECONDS, 0L)
                .putBoolean(KEY_TIMER_ALARM_ACTIVE, true)
                .commit()

            ParkingNotificationHelper.dismissOngoingTimerNotification(appContext)
            ParkingNotificationHelper.dismissTimerStoppedNotification(appContext)

            val strings = appContext.getAppStrings()
            AlarmSoundHelper.playAlarm(appContext)
            ParkingNotificationHelper.showTimerExpiredNotification(
                appContext,
                strings.alarmExpiredTitle,
                strings.alarmExpiredMessage
            )

            // Notify active in-app UI (dynamic receiver only — never declared in manifest)
            val expiredBroadcast = Intent(ACTION_INTERNAL_TIMER_EXPIRED).apply {
                setPackage(appContext.packageName)
            }
            appContext.sendBroadcast(expiredBroadcast)
        }

        private fun scheduleSafe(
            appContext: Context,
            alarmManager: AlarmManager,
            triggerAtMs: Long,
            operation: PendingIntent,
            useAlarmClock: Boolean
        ) {
            try {
                val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alarmManager.canScheduleExactAlarms()
                } else {
                    true
                }
                if (canExact) {
                    if (useAlarmClock && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        val showIntent = Intent(appContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra("action", "timer_expired")
                        }
                        val showPi = PendingIntent.getActivity(
                            appContext,
                            REQUEST_CODE_EXPIRED + 1,
                            showIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        alarmManager.setAlarmClock(
                            AlarmManager.AlarmClockInfo(triggerAtMs, showPi),
                            operation
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
                    } else {
                        alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
                    }
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
                    } else {
                        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
                    }
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm denied, falling back to setAndAllowWhileIdle", e)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule parking timer alarm", e)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isRunning = prefs.getBoolean(KEY_TIMER_IS_RUNNING, false)

        when (action) {
            ACTION_TIMER_EXPIRED -> {
                if (!isRunning) return
                triggerTimerExpiration(context)
            }
            ACTION_TIMER_REMINDER -> {
                if (!isRunning) return
                val alertMin = intent.getIntExtra(EXTRA_REMINDER_MINUTES, 0)
                if (alertMin <= 0) return
                if (!markAlertTriggeredIfNew(context, alertMin)) return

                val strings = context.getAppStrings()
                ParkingNotificationHelper.showSystemNotification(
                    context,
                    strings.notificationTimerAlertTitle,
                    String.format(strings.notificationTimerAlertBody, alertMin)
                )
            }
        }
    }
}
