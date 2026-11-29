package com.acpdk.obdnex

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.connection.ConnectionState
import com.acpdk.obdnex.ui.App
import com.acpdk.obdnex.ui.Display
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.ThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as ObdApplication
        val settings = app.settings
        setContent {
            val mode by settings.theme.collectAsStateWithLifecycle()
            val awake by settings.awake.collectAsStateWithLifecycle()
            val connection by app.connection.state.collectAsStateWithLifecycle()
            val capture by app.recorder.capture.collectAsStateWithLifecycle()
            val view = LocalView.current
            val on = awake && (connection is ConnectionState.Connected || connection == ConnectionState.Connecting || capture != null)
            DisposableEffect(view, on) {
                view.keepScreenOn = on
                onDispose { view.keepScreenOn = false }
            }
            val units by settings.units.collectAsStateWithLifecycle()
            SideEffect { Display.units = units }
            val dark = mode == ThemeMode.Dark || mode == ThemeMode.System && isSystemInDarkTheme()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            DkTheme(mode) { App() }
        }
    }
}
