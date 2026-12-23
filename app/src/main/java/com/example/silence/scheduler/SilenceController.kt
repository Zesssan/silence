package com.example.silence.scheduler

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.silence.MainActivity
import com.example.silence.R
import com.example.silence.data.SettingsStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SilenceController(private val context: Context) {
    private val store = SettingsStore(context)
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    suspend fun enter(key: String, endMillis: Long) {
        val current = store.current()
        if (current.silenceActive) {
            extend(endMillis)
            applySilence(current.silenceMode)
            return
        }
        val previousFilter = if (notifications.isNotificationPolicyAccessGranted) notifications.currentInterruptionFilter else null
        store.savePreviousState(audio.ringerMode, previousFilter, key, endMillis)
        applySilence(current.silenceMode)
        showNotification(endMillis)
    }

    suspend fun extend(endMillis: Long) {
        store.edit {
            it[androidx.datastore.preferences.core.longPreferencesKey("silence_end")] = endMillis
        }
        showNotification(endMillis)
    }

    suspend fun restore(manual: Boolean) {
        val state = store.current()
        if (!state.silenceActive) return
        runCatching { state.previousRingerMode?.let { audio.ringerMode = it } }
        runCatching {
            if (notifications.isNotificationPolicyAccessGranted) {
                notifications.setInterruptionFilter(state.previousInterruptionFilter
                    ?: NotificationManager.INTERRUPTION_FILTER_ALL)
            }
        }
        store.markRestored(manual)
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    suspend fun skipCurrent() {
        val key = store.current().silenceKey
        if (key.isBlank()) return
        restore(true)
        store.skip(key)
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun applySilence(mode: String) {
        runCatching {
            if (notifications.isNotificationPolicyAccessGranted) {
                notifications.setInterruptionFilter(if (mode == "silent") {
                    NotificationManager.INTERRUPTION_FILTER_NONE
                } else {
                    NotificationManager.INTERRUPTION_FILTER_ALL
                })
            }
            audio.ringerMode = if (mode == "silent") AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_VIBRATE
        }
    }

    @SuppressLint("MissingPermission")
    fun showNotification(endMillis: Long) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        createChannel(context)
        val restoreIntent = PendingIntent.getBroadcast(
            context, 731,
            Intent(context, SilenceActionReceiver::class.java).setAction(ACTION_RESTORE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val skipIntent = PendingIntent.getBroadcast(
            context, 732,
            Intent(context, SilenceActionReceiver::class.java).setAction(ACTION_SKIP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = PendingIntent.getActivity(
            context, 733, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val end = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(endMillis))
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("已进入上课静音")
            .setContentText("预计 $end 恢复")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "立即恢复", restoreIntent)
            .addAction(0, "本次跳过", skipIntent)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val CHANNEL_ID = "course_silence"
        const val NOTIFICATION_ID = 2026
        const val ACTION_RESTORE = "com.example.silence.action.RESTORE"
        const val ACTION_SKIP = "com.example.silence.action.SKIP"

        fun createChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "上课静音", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "显示课程静音状态和恢复时间"
                }
            )
        }
    }
}
