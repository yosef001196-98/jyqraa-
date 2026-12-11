package com.example

import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.JyStoryApp
import com.example.ui.JyStoryViewModel
import com.example.util.CrashLog

class MainActivity : ComponentActivity() {

    private val viewModel: JyStoryViewModel by viewModels { JyStoryViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Measured on his phone: this is what "it takes ages to open" can be checked against.
        CrashLog.crumb(
            "cold start: ${SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()}ms to onCreate",
        )
        // If the previous run died, offer its stack trace so it can be sent in one tap.
        CrashLog.showPendingCrash(this)
        enableEdgeToEdge()
        setContent {
            JyStoryApp(viewModel = viewModel)
        }
    }
}
