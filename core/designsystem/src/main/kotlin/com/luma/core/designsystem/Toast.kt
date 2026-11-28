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

/** Lightweight in-app toast matching the prototype's white pill. */
class ToastState {
    var message by mutableStateOf<String?>(null)
        private set
    private var token by mutableStateOf(0)

    fun show(text: String) {
        message = text
        token++
    }

    internal suspend fun autoDismiss() {
        val t = token
        delay(1800)
        if (t == token) message = null
    }

    internal val key get() = token
}

@Composable
internal fun ToastOverlay(state: ToastState) {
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
