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

val LocalLumaToast = staticCompositionLocalOf<ToastState> { ToastState() }

/** Dark immersive container used by camera, detail and reveal pages. */
@Composable
fun DarkCameraSurface(modifier: Modifier = Modifier, black: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(if (black) LumaColors.PureBlack else LumaColors.CameraBg), content = content)
}

/** Cool paper container used by the gallery and studio pages. */
@Composable
fun LightGallerySurface(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(LumaColors.BgLight), content = content)
}

@Composable
fun LumaToastHost(state: ToastState, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLumaToast provides state) {
        Box(Modifier.fillMaxSize()) {
            content()
            ToastOverlay(state)
        }
    }
}
