package com.luma.core.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import java.io.File

/** 蓝色状态圆点；任务处理中时呈现透明度脉冲，未读状态时常亮。 */
@Composable
fun StatusDot(pulsing: Boolean, modifier: Modifier = Modifier, size: Int = 10) {
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(1f, 0.25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dotAlpha")
    Box(modifier.size(size.dp).alpha(if (pulsing) a else 1f).background(LumaColors.AccentBlue, LumaShapes.Circle))
}

/** 通过 Coil 异步加载本地媒体文件（支持静态图片、GIF 动图或视频首帧）。 */
@Composable
fun LocalMedia(file: File?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val ctx = LocalContext.current
    AsyncImage(
        model = file?.let { ImageRequest.Builder(ctx).data(it).crossfade(true).build() },
        contentDescription = null,
        modifier = modifier,
        contentScale = contentScale,
    )
}

/** 主胶囊操作按钮，支持禁用态降透明度和主色/深色背景切换。 */
@Composable
fun PrimaryPillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, accent: Boolean = true) {
    Box(
        modifier
            .height(LumaDims.ActionBar)
            .clip(LumaShapes.Pill)
            .background(if (accent) LumaColors.AccentBlue else LumaColors.IconBgDark)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = LumaType.Button, color = Color.White) }
}

/** 浅色页面中的分节标题文本。 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = LumaType.Section, color = LumaColors.InkLight, modifier = modifier.padding(top = 18.dp, bottom = 8.dp))
}

/** 列表或区域为空时居中展示的提示文本。 */
@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = LumaType.Body, color = LumaColors.MuteLight, textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(vertical = 20.dp),
    )
}
