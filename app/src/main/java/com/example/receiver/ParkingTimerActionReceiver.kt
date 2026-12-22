package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

import com.example.notification.ParkingNotificationHelper

class ParkingTimerActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_RESUME_TIMER = "com.example.ACTION_RESUME_PARKING_TIMER"
        const val ACTION_INTERNAL_RESUME_TIMER = "com.example.ACTION_INTERNAL_RESUME_PARKING_TIMER"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_RESUME_TIMER) {
            ParkingNotificationHelper.dismissTimerStoppedNotification(context)
            ParkingTimerAlarmReceiver.resumePersistedTimer(context)
            // Notify in-app dynamic receivers only (never re-broadcast the manifest action)
            val broadcast = Intent(ACTION_INTERNAL_RESUME_TIMER).apply {
                setPackage(context.packageName)
            }
            context.sendBroadcast(broadcast)
        }
    }
}
