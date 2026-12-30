package com.miscalebridge.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.miscalebridge.app.ui.MainScreen
import com.miscalebridge.app.ui.theme.MiScaleBridgeTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as MiScaleApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MiScaleBridgeTheme {
                MainScreen(app)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.scanController.activityStarted()
    }

    override fun onStop() {
        super.onStop()
        app.scanController.activityStopped(recreating = isChangingConfigurations)
    }
}
