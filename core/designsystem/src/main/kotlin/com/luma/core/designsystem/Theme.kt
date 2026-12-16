package com.luma.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

// 基础浅色 Material 3 配色方案，运行时会与 StudioPalette 合并
private val LumaScheme = lightColorScheme(
    primary = LumaColors.AccentBlue,
    onPrimary = LumaColors.SurfaceLight,
    background = LumaColors.BgLight,
    onBackground = LumaColors.InkLight,
    surface = LumaColors.SurfaceLight,
    onSurface = LumaColors.InkLight,
    onSurfaceVariant = LumaColors.MuteLight,
    outline = LumaColors.LineLight,
    error = LumaColors.ErrorCoral,
)

/**
 * Luma 应用级主题容器，向子树提供 [LocalLumaPalette] 与定制化的 MaterialTheme。
 */
@Composable
fun LumaTheme(content: @Composable () -> Unit) {
    val palette = StudioPalette
    val scheme = remember {
        LumaScheme.copy(
            primary = palette.accent,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            onSurfaceVariant = palette.mute,
        )
    }
    CompositionLocalProvider(LocalLumaPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = LumaTypography, content = content)
    }
}

/** 提供全局轻提示状态 [ToastState] 的 CompositionLocal。 */
val LocalLumaToast = staticCompositionLocalOf<ToastState> { ToastState() }

/** 相机、详情与成片展示页使用的深色沉浸式背景容器。 */
@Composable
fun DarkCameraSurface(modifier: Modifier = Modifier, black: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(if (black) LumaColors.PureBlack else LumaColors.CameraBg), content = content)
}

/** 图库与工作室页面使用的冷色调纸感背景容器。 */
@Composable
fun LightGallerySurface(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(LumaColors.BgLight), content = content)
}

/**
 * 注入 [LocalLumaToast] 并在最上层渲染 [ToastOverlay] 的宿主容器。
 */
@Composable
fun LumaToastHost(state: ToastState, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLumaToast provides state) {
        Box(Modifier.fillMaxSize()) {
            content()
            ToastOverlay(state)
        }
    }
}
