package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.notification.ParkingNotificationHelper
import com.example.util.AlarmSoundHelper

class ParkingAlarmDismissReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_DISMISS_ALARM = "com.example.ACTION_DISMISS_PARKING_ALARM"
        const val ACTION_INTERNAL_DISMISS_ALARM = "com.example.ACTION_INTERNAL_DISMISS_PARKING_ALARM"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DISMISS_ALARM) return
        AlarmSoundHelper.stopAlarm(context)
        ParkingNotificationHelper.dismissTimerExpiredNotification(context)
        ParkingTimerAlarmReceiver.clearAlarmActiveFlag(context)

        // Notify in-app dynamic receivers only (never re-broadcast the manifest action)
        val dismissIntent = Intent(ACTION_INTERNAL_DISMISS_ALARM).apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(dismissIntent)
    }
}
