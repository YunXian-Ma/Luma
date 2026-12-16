package com.luma.core.designsystem

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** 设计系统统一圆角形状定义。 */
object LumaShapes {
    val Tile = RoundedCornerShape(10.dp)
    val WorkCard = RoundedCornerShape(18.dp)
    val WorkCover = RoundedCornerShape(12.dp)
    val Make = RoundedCornerShape(14.dp)
    val Record = RoundedCornerShape(14.dp)
    val Pill = RoundedCornerShape(22.dp)
    val Sheet = RoundedCornerShape(20.dp)
    val Circle = CircleShape
}

/** 设计系统统一尺寸常量定义。 */
object LumaDims {
    val IconButton = 40.dp
    val Icon = 20.dp
    // 弧形镜头转盘选项尺寸
    val ArcItem = 68.dp
    val ArcActiveOuter = 100.dp
    val ArcActiveRing = 78.dp
    val ArcActiveCore = 62.dp
    val ActionBar = 44.dp
}
