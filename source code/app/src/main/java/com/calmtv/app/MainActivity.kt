package com.calmtv.app

import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calmtv.app.data.ThemeMode
import com.calmtv.app.ui.CalmTvApp
import com.calmtv.app.ui.theme.CalmTheme
import com.calmtv.app.ui.theme.isDark

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // Draw nothing until the chosen look is known, so the wrong theme never flashes up.
            val look by CalmApp.instance.look.collectAsStateWithLifecycle()
            look?.let { l ->
                val dark = l.mode.isDark()
                LaunchedEffect(dark) {
                    val clear = Color.TRANSPARENT
                    val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                    enableEdgeToEdge(style, style)
                }
                LaunchedEffect(l.mode) { tellSystem(l.mode) }
                CalmTheme(dark) { CalmTvApp(l) }
            }
        }
    }

    /** On Android 12+ the launch screen then also uses the theme picked in the app. */
    private fun tellSystem(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < 31) return
        getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (mode) {
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            },
        )
    }
}
