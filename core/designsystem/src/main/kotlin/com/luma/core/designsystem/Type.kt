package com.luma.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 排版令牌定义。遵循原型规范，字间距统一保持为 0。 */
object LumaType {
    private fun s(size: Int, weight: FontWeight, lh: Float? = null) = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = size.sp,
        fontWeight = weight,
        letterSpacing = 0.sp,
        lineHeight = lh?.let { (size * it).sp } ?: TextStyle.Default.lineHeight,
    )

    val CamName = s(22, FontWeight.Bold)
    val PageTitle = s(18, FontWeight.Bold)
    val TopBar = s(15, FontWeight.SemiBold)
    val Section = s(14, FontWeight.Bold)
    val Button = s(14, FontWeight.SemiBold)
    val Body = s(13, FontWeight.Normal, 1.5f)
    val Caption = s(12, FontWeight.Normal)
    val Tiny = s(11, FontWeight.Medium)
    // 录像计时器启用等宽数字特性（tabular figures），避免数字跳动
    val Timer = s(15, FontWeight.SemiBold).copy(fontFeatureSettings = "tnum")
}

/** 映射至 Material 3 的默认排版配置。 */
internal val LumaTypography = Typography(
    titleLarge = LumaType.PageTitle,
    titleMedium = LumaType.Section,
    bodyMedium = LumaType.Body,
    labelLarge = LumaType.Button,
)
