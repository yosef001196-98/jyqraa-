package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.JyStoryApp
import com.example.ui.JyStoryViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: JyStoryViewModel by viewModels { JyStoryViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JyStoryApp(viewModel = viewModel)
        }
    }
}
