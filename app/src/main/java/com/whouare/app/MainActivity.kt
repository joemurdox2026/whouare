package com.whouare.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.whouare.app.ui.screens.CameraScanScreen
import com.whouare.app.ui.theme.WhoUAreTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WhoUAreTheme {
                CameraScanScreen()
            }
        }
    }
}
