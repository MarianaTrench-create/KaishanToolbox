package com.kaishantoolbox.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.kaishantoolbox.app.ui.KaishanApp
import com.kaishantoolbox.app.ui.theme.KaishanTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KaishanTheme {
                KaishanApp()
            }
        }
    }
}

