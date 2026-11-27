package com.luma.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.luma.core.designsystem.LumaTheme
import com.luma.core.designsystem.LumaToastHost
import com.luma.core.designsystem.ToastState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val app = application as LumaApplication
        setContent {
            LumaTheme {
                LumaToastHost(androidx.compose.runtime.remember { ToastState() }) {
                    LumaNavHost(app)
                }
            }
        }
    }
}
