package com.luma.feature.settings.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.work.StudioStats
import com.luma.feature.settings.R
import java.util.Calendar

/** 个人页成就勋章数据模型。 */
internal class ProfileBadge(
    val emoji: String,
    val title: Int,
    val hint: Int,
    val tint: Color,
    val earned: Boolean,
)

/**
 * 暗房主题顶部头图卡片：包含红色安全灯光晕、镜头同心圆装饰，以及大号衬线体摄影统计数字。
 */
@Composable
internal fun DarkroomHero(stats: StudioStats, owned: Int, total: Int) {
    val palette = LocalLumaPalette.current
    // 根据当前小时数展示对应时段问候语
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..10 -> R.string.profile_greeting_morning
        in 11..17 -> R.string.profile_greeting_afternoon
        in 18..22 -> R.string.profile_greeting_evening
        else -> R.string.profile_greeting_night
    }
    Column(
        Modifier.fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(26.dp), clip = false, ambientColor = palette.spot, spotColor = palette.ink.copy(alpha = 0.35f))
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1A2E2B), palette.nightMid, Color(0xFF14262E))))
            .drawBehind {
                // 左上角暗房安全灯红光与右上角镜头光学环纹
                drawCircle(
                    Brush.radialGradient(listOf(Color(0x66E5533F), Color.Transparent), Offset(size.width * 0.08f, size.height * 0.05f), size.width * 0.55f),
                    size.width * 0.55f, Offset(size.width * 0.08f, size.height * 0.05f),
                )
                val lens = Offset(size.width * 0.92f, size.height * 0.2f)
                listOf(0.16f, 0.26f, 0.38f, 0.52f).forEachIndexed { index, ratio ->
                    drawCircle(Color.White.copy(alpha = 0.16f - index * 0.03f), size.width * ratio, lens, style = Stroke(1.dp.toPx()))
                }
            }
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.profile_overline),
            style = LumaType.Tiny.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp),
            color = Color(0xFFF2A38F),
        )
        Text(stringResource(greeting), style = LumaType.Caption, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(top = 8.dp))
        Text(
            stringResource(R.string.profile_hero_title),
            style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 34.sp),
            color = Color.White,
        )
        Text(stringResource(R.string.profile_local), style = LumaType.Caption, color = Color.White.copy(alpha = 0.6f))
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Stat("${stats.photos}", stringResource(R.string.profile_stat_photos), Modifier.weight(1f))
            StatDivider()
            Stat("${stats.aiWorks}", stringResource(R.string.profile_stat_ai), Modifier.weight(1f))
            StatDivider()
            Stat("$owned/$total", stringResource(R.string.profile_stat_cameras), Modifier.weight(1f))
        }
    }
}

/** 单项统计数字与标签列。 */
@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp), color = Color.White)
        Text(label, style = LumaType.Tiny, color = Color.White.copy(alpha = 0.6f))
    }
}

/** 统计项之间的半透明竖向分割线。 */
@Composable
private fun StatDivider() {
    Box(Modifier.width(1.dp).height(28.dp).background(Color.White.copy(alpha = 0.15f)))
}

/** 横向滚动的勋章陈列架：已解锁的勋章呈现专属主题色光晕，未解锁的保持低饱和灰态。 */
@Composable
internal fun BadgeWall(badges: List<ProfileBadge>) {
    val palette = LocalLumaPalette.current
    val toast = LocalLumaToast.current
    val resources = LocalResources.current
    val cardShape = RoundedCornerShape(22.dp)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(badges, key = { it.title }) { badge ->
            val glow by animateFloatAsState(if (badge.earned) 1f else 0f, tween(600), label = "badgeGlow")
            Column(
                Modifier.width(92.dp)
                    .shadow(4.dp, cardShape, clip = false, ambientColor = palette.spot, spotColor = palette.spot)
                    .clip(cardShape)
                    .background(palette.card)
                    .clickable {
                        val hint = resources.getString(badge.hint)
                        toast.show(if (badge.earned) hint else "${resources.getString(R.string.badge_locked)} · $hint")
                    }
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(52.dp)
                        .background(
                            Brush.radialGradient(listOf(badge.tint.copy(alpha = 0.35f * glow + 0.06f), badge.tint.copy(alpha = 0.08f * glow))),
                            LumaShapes.Circle,
                        )
                        .border(2.dp, badge.tint.copy(alpha = 0.15f + 0.6f * glow), LumaShapes.Circle),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        badge.emoji,
                        fontSize = 24.sp,
                        modifier = Modifier
                            .alpha(0.25f + 0.75f * glow)
                            .graphicsLayer { scaleX = 0.85f + 0.15f * glow; scaleY = 0.85f + 0.15f * glow },
                    )
                }
                Text(
                    stringResource(badge.title),
                    style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold),
                    color = if (badge.earned) palette.ink else palette.mute,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
