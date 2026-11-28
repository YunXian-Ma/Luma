package com.luma.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.luma.core.designsystem.LumaTheme
import com.luma.core.designsystem.LumaToastHost
import com.luma.core.designsystem.ToastState

/** AppCompat is required for the per-app language setting below Android 13. */
class MainActivity : AppCompatActivity() {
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
