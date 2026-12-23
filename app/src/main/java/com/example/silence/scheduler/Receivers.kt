package com.example.silence.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class SilenceAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try { SilenceScheduler.scheduleNext(context) } finally { pending.finish() }
        }
    }
}

class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                val autoStartEnabled = com.example.silence.data.SettingsStore(context).current().autoStartEnabled
                if (intent.action == Intent.ACTION_BOOT_COMPLETED && !autoStartEnabled) {
                    SilenceScheduler.cancel(context)
                    SilenceController(context).restore(false)
                } else {
                    SilenceScheduler.scheduleNext(context)
                }
            } finally { pending.finish() }
        }
    }
}

class SilenceActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                val controller = SilenceController(context)
                when (intent.action) {
                    SilenceController.ACTION_RESTORE -> controller.restore(true)
                    SilenceController.ACTION_SKIP -> controller.skipCurrent()
                }
                SilenceScheduler.scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }
}
