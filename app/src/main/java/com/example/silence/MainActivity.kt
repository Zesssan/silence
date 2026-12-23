package com.example.silence

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.silence.data.AppRepository
import com.example.silence.scheduler.SilenceScheduler
import com.example.silence.ui.SilenceApp
import com.example.silence.ui.theme.SilenceTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SilenceTheme {
                SilenceApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            val repository = AppRepository(applicationContext)
            if (repository.settingsStore.current().initialized) SilenceScheduler.scheduleNext(applicationContext)
        }
    }
}
