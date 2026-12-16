package com.luma.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import com.luma.core.ui.ads.LocalRewardedAds
import androidx.core.view.WindowCompat
import com.luma.core.designsystem.LumaTheme
import com.luma.core.designsystem.LumaToastHost
import com.luma.core.designsystem.ToastState

/** 应用单 Activity 入口；继承 [AppCompatActivity] 以支持在 Android 13 以下版本实现应用内独立语言切换。 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val app = application as LumaApplication
        setContent {
            LumaTheme {
                CompositionLocalProvider(LocalRewardedAds provides remember { GoogleRewardedAds(this@MainActivity) }) {
                    LumaToastHost(remember { ToastState() }) {
                        LumaNavHost(app) { lightStatus, lightNavigation ->
                            bars.isAppearanceLightStatusBars = lightStatus
                            bars.isAppearanceLightNavigationBars = lightNavigation
                        }
                    }
                }
            }
        }
    }
}
