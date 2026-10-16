package com.caffeine.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {

    private var hasNotificationPermission by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keepScreenAwakeAndVisible()
        enableEdgeToEdge()
        hideSystemBars()

        GlucoseRepository.loadPersistedReading(
            applicationContext.getSharedPreferences(DexcomNotificationListener.PREFS_NAME, Context.MODE_PRIVATE)
        )
        refreshPermissionAndScan()

        setContent {
            val reading by GlucoseRepository.currentReading.collectAsState()
            DrivingScreen(
                reading = reading,
                hasPermission = hasNotificationPermission,
                onRequestPermission = {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                onRefresh = {
                    DexcomNotificationListener.requestActiveScan(this)
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        keepScreenAwakeAndVisible()
        hideSystemBars()
        refreshPermissionAndScan()
    }

    private fun refreshPermissionAndScan() {
        hasNotificationPermission = DexcomNotificationListener.isPermissionGranted(this)
        if (hasNotificationPermission) {
            DexcomNotificationListener.requestActiveScan(this)
        }
    }

    private fun keepScreenAwakeAndVisible() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
