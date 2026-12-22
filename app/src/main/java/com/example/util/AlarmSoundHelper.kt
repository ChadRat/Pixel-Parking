package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object AlarmSoundHelper {

    private const val TAG = "AlarmSoundHelper"
    private const val PREFS_NAME = "pixel_parking_prefs"
    private const val KEY_ALARM_URI = "timer_alarm_sound_uri"

    private var mediaPlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null
    @Volatile
    private var isPlaying = false
    private var previewJob: Job? = null

    fun getAlarmUri(context: Context): Uri {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedUriString = prefs.getString(KEY_ALARM_URI, null)
        if (!savedUriString.isNullOrBlank()) {
            try {
                return Uri.parse(savedUriString)
            } catch (e: Exception) {
                Log.e(TAG, "Failed parsing saved alarm URI", e)
            }
        }
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    }

    fun saveAlarmUri(context: Context, uri: Uri) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ALARM_URI, uri.toString()).apply()
    }

    fun getAlarmTitle(context: Context, uri: Uri = getAlarmUri(context)): String {
        return try {
            val ringtone = RingtoneManager.getRingtone(context, uri)
            ringtone?.getTitle(context) ?: "Device Alarm"
        } catch (e: Exception) {
            "Default Device Alarm"
        }
    }

    private fun startAlarmVibration(context: Context) {
        val vibrator = HapticHelper.getVibrator(context)
        if (vibrator != null && vibrator.hasVibrator()) {
            val timings = longArrayOf(0, 700, 300, 700, 300, 1000)
            val amplitudes = intArrayOf(0, 255, 0, 255, 0, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, 1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, 1)
            }
        }
    }

    @Synchronized
    fun playAlarm(context: Context) {
        stopAlarm(context)
        val appContext = context.applicationContext
        var mp: MediaPlayer? = null
        try {
            val alarmUri = getAlarmUri(appContext)
            mp = MediaPlayer().apply {
                setDataSource(appContext, alarmUri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = mp
            isPlaying = true
            startAlarmVibration(appContext)
        } catch (e: Exception) {
            runCatching { mp?.release() }
            mediaPlayer = null
            Log.e(TAG, "Failed playing alarm with MediaPlayer, trying Ringtone fallback", e)
            try {
                val ringtone = RingtoneManager.getRingtone(appContext, getAlarmUri(appContext))
                if (ringtone != null) {
                    ringtone.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        ringtone.isLooping = true
                    }
                    ringtone.play()
                    activeRingtone = ringtone
                    isPlaying = true
                    startAlarmVibration(appContext)
                }
            } catch (ex: Exception) {
                Log.e(TAG, "Ringtone fallback failed", ex)
            }
        }
    }

    @Synchronized
    fun stopAlarm(context: Context? = null) {
        previewJob?.cancel()
        previewJob = null

        try {
            mediaPlayer?.let {
                if (it.isPlaying) {
                    it.stop()
                }
                it.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping mediaPlayer", e)
        } finally {
            mediaPlayer = null
        }

        try {
            activeRingtone?.let {
                if (it.isPlaying) {
                    it.stop()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping activeRingtone", e)
        } finally {
            activeRingtone = null
            isPlaying = false
        }

        context?.let { ctx ->
            val vibrator = HapticHelper.getVibrator(ctx)
            vibrator?.cancel()
        }
    }

    fun isAlarmActive(): Boolean = isPlaying

    fun previewAlarm(context: Context, onFinish: () -> Unit = {}) {
        playAlarm(context)
        previewJob = CoroutineScope(Dispatchers.Main).launch {
            delay(3500)
            stopAlarm(context)
            onFinish()
        }
    }
}
