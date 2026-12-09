package com.ecoshare.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ecoshare.ai.ui.EcoShareApp
import com.ecoshare.ai.ui.theme.EcoShareTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EcoShareTheme {
                EcoShareApp()
            }
        }
    }
}
