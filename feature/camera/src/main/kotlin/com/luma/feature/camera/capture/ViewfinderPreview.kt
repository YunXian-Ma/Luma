package com.luma.feature.camera.capture

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.image.EffectRenderer
import com.luma.core.model.camera.EffectConfig
import com.luma.feature.camera.R

/** 沿 ContextWrapper 链向上查找宿主 Activity，用于配置前置屏幕补光窗口。 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 实时 CameraX 取景预览组件：支持双指捏合变焦与基于色彩矩阵的实时滤镜调色。
 */
@Composable
internal fun ViewfinderPreview(
    controller: LifecycleCameraController,
    effectConfig: EffectConfig?,
    onPreviewViewCreated: (PreviewView) -> Unit,
    onPinchZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier.pointerInput(Unit) {
            detectTransformGestures { _, _, zoomChange, _ ->
                if (zoomChange != 1f) onPinchZoom(zoomChange)
            }
        },
        factory = { context ->
            PreviewView(context).apply {
                // 使用 COMPATIBLE (TextureView) 模式以便应用硬件层 ColorMatrix 滤镜并支持截取预览帧
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                this.controller = controller
                context.findActivity()?.window?.let(::setScreenFlashWindow)
                onPreviewViewCreated(this)
            }
        },
        update = { view ->
            // 当存在效果配置时启用硬件离屏层并应用颜色矩阵，否则恢复默认渲染模式
            val paint = effectConfig?.let {
                Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(EffectRenderer.colorMatrix(it))) }
            }
            view.setLayerType(if (paint != null) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE, paint)
        },
    )
}

/** 未授予相机权限时显示的居中授权引导占位视图。 */
@Composable
internal fun CameraPermissionPrompt(
    uprightRotation: Float,
    onRequestPermission: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer { rotationZ = uprightRotation },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.camera_permission_needed), style = LumaType.Body, color = Color.White)
        Box(
            Modifier
                .padding(top = 14.dp)
                .clip(LumaShapes.Pill)
                .background(LumaColors.AccentBlue)
                .clickable(onClick = onRequestPermission)
                .padding(horizontal = 22.dp, vertical = 11.dp),
        ) {
            Text(stringResource(R.string.camera_permission_grant), style = LumaType.Button, color = Color.White)
        }
    }
}
