package com.example.silence.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.silence.data.AppRepository
import com.example.silence.data.AppSettings
import com.example.silence.domain.ScheduleLogic
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

object SilenceScheduler {
    const val ACTION_ALARM = "com.example.silence.action.COURSE_BOUNDARY"
    private const val REQUEST_CODE = 730

    suspend fun scheduleNext(context: Context) {
        val appContext = context.applicationContext
        val repository = AppRepository(appContext)
        val snapshot = repository.snapshot()
        val settings = snapshot.settings
        val controller = SilenceController(appContext)
        val now = LocalDateTime.now()
        val zone = ZoneId.systemDefault()
        if (!settings.silenceEnabled) {
            cancel(appContext)
            if (settings.silenceActive) controller.restore(false)
            return
        }
        val occurrences = ScheduleLogic.occurrences(snapshot, LocalDate.now().minusDays(1), LocalDate.now().plusDays(92))
        data class Window(val key: String, val silenceAt: ZonedDateTime, val restoreAt: ZonedDateTime)
        val windows = occurrences.map { item ->
            val start = item.date.atTime(item.startMinute / 60, item.startMinute % 60)
            val end = item.date.atTime(item.endMinute / 60, item.endMinute % 60)
            Window(
                item.key,
                start.minusMinutes(settings.advanceMinutes.toLong()).atZone(zone),
                end.plusMinutes(settings.restoreDelayMinutes.toLong()).atZone(zone)
            )
        }.filter { it.restoreAt.toLocalDateTime() > now }
        val currentZone = now.atZone(zone)

        if (settings.silenceActive) {
            val ownWindow = windows.firstOrNull { it.key == settings.silenceKey }
            if (ownWindow == null) {
                controller.restore(false)
                scheduleNext(appContext)
                return
            }
            val end = ownWindow.restoreAt
            controller.enter(ownWindow.key, end.toInstant().toEpochMilli())
            val bridge = windows.filter { it.silenceAt <= end && it.restoreAt > end && it.key !in settings.skippedKeys }
                .minByOrNull { it.silenceAt }
            if (bridge != null && bridge.silenceAt <= currentZone) {
                controller.extend(bridge.restoreAt.toInstant().toEpochMilli())
                scheduleNext(appContext)
                return
            }
            if (end <= currentZone) {
                controller.restore(false)
                scheduleNext(appContext)
                return
            }
            val next = listOfNotNull(end, bridge?.silenceAt).filter { it > currentZone }.minOrNull() ?: end
            setAlarm(appContext, next.toInstant().toEpochMilli())
            return
        }

        val active = windows.filter {
            it.silenceAt <= currentZone && it.restoreAt > currentZone &&
                it.key !in settings.skippedKeys && it.key != settings.manualRestoreKey
        }.minByOrNull { it.restoreAt }
        if (active != null) {
            controller.enter(active.key, active.restoreAt.toInstant().toEpochMilli())
            setAlarm(appContext, active.restoreAt.toInstant().toEpochMilli())
            return
        }
        val next = windows.filter { it.silenceAt > currentZone && it.key !in settings.skippedKeys }
            .minByOrNull { it.silenceAt }
        if (next == null) cancel(appContext) else setAlarm(appContext, next.silenceAt.toInstant().toEpochMilli())
    }

    private fun setAlarm(context: Context, triggerAt: Long) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntent(context)
        val showIntent = PendingIntent.getActivity(
            context, REQUEST_CODE + 10, Intent(context, com.example.silence.MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val info = AlarmManager.AlarmClockInfo(triggerAt, showIntent)
        runCatching {
            if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
                manager.setAlarmClock(info, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }.onFailure {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, SilenceAlarmReceiver::class.java).setAction(ACTION_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
