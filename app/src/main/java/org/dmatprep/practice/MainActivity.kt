package org.dmatprep.practice

import android.content.Intent
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import org.dmatprep.practice.data.ColorMode
import org.dmatprep.practice.ui.PrepApp

class MainActivity : ComponentActivity() {
    private val model by viewModels<PrepViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
        ))
        if (savedInstanceState == null && intent.action == OPEN_CHAT) model.openChat()
        setContent {
            val systemDark = isSystemInDarkTheme()
            val color = model.settings.color
            val dark = color.isDark(systemDark)
            SideEffect {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = color != ColorMode.PITCH_BLACK
                }
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            PrepApp(model)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == OPEN_CHAT) model.openChat()
    }

    override fun onStart() {
        super.onStart()
        model.foreground(true)
    }

    override fun onStop() {
        model.foreground(false)
        super.onStop()
    }

    companion object {
        internal const val OPEN_CHAT = "org.dmatprep.practice.OPEN_CHAT"
    }
}
