package com.luma.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.delay

/** 与原型中白色胶囊弹窗一致的轻量级应用内轻提示（Toast）状态管理器。 */
class ToastState {
    var message by mutableStateOf<String?>(null)
        private set
    // 每次调用 show 时递增令牌，防止旧的定时协程误关闭新提示
    private var token by mutableStateOf(0)

    /** 展示一条新的轻提示文本并刷新自动消失计时。 */
    fun show(text: String) {
        message = text
        token++
    }

    /** 延迟 1.8 秒后自动隐藏提示，仅当期间未触发新提示时生效。 */
    internal suspend fun autoDismiss() {
        val t = token
        delay(1800)
        if (t == token) message = null
    }

    internal val key get() = token
}

/**
 * 渲染在窗口底部上方的轻提示浮层，随 [ToastState.key] 变化触发自动隐藏。
 */
@Composable
internal fun ToastOverlay(state: ToastState) {
    // 每当提示令牌更新且消息非空时重新启动自动消失倒计时
    androidx.compose.runtime.LaunchedEffect(state.key) {
        if (state.message != null) state.autoDismiss()
    }
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 120.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible = state.message != null, enter = fadeIn(), exit = fadeOut()) {
            Text(
                text = state.message.orEmpty(),
                style = LumaType.Button.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal),
                color = LumaColors.InkLight,
                modifier = Modifier
                    .shadow(12.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.18f))
                    .background(LumaColors.SurfaceLight, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}
