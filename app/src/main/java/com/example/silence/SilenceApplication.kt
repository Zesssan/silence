package com.example.silence

import android.app.Application
import com.example.silence.scheduler.SilenceController

class SilenceApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SilenceController.createChannel(this)
    }
}
