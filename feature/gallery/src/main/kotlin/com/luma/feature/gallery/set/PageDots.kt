package com.luma.feature.gallery.set

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import java.util.Locale

private const val MAX_DOTS = 10

/** Gradient pill for the current page; falls back to "3 / 24" for long sets. */
@Composable
internal fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    if (count <= 1) return
    if (count > MAX_DOTS) {
        Text(String.format(Locale.US, "%d / %d", current + 1, count), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = modifier)
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val width by animateDpAsState(if (i == current) 22.dp else 7.dp, label = "dot")
            Box(
                Modifier.width(width).height(7.dp).background(
                    if (i == current) Brush.horizontalGradient(listOf(LumaColors.PopMagenta, LumaColors.PopSunny))
                    else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.3f))),
                    LumaShapes.Pill,
                ),
            )
        }
    }
}
