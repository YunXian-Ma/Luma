package com.luma.feature.camera.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.localizedName
import com.luma.feature.camera.R

/** 相机包页面顶部标题栏：展示已解锁相机数量统计与“仅看已解锁”过滤开关。 */
@Composable
internal fun BagHeader(
    owned: Int,
    total: Int,
    unlockedOnly: Boolean,
    onToggleUnlockedOnly: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.camera_manage_title),
                style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 30.sp),
                color = palette.ink,
            )
            Text(
                stringResource(R.string.camera_manage_stat_owned, owned, total),
                style = LumaType.Tiny,
                color = palette.mute,
            )
        }
        Text(
            stringResource(R.string.camera_filter_unlocked_only),
            style = LumaType.Tiny.copy(fontSize = 12.sp, fontWeight = if (unlockedOnly) FontWeight.Bold else FontWeight.Medium),
            color = if (unlockedOnly) Color.White else palette.ink,
            modifier = Modifier
                .clip(LumaShapes.Pill)
                .background(if (unlockedOnly) palette.accent else palette.card)
                .border(1.dp, if (unlockedOnly) palette.accent else palette.ink.copy(alpha = 0.14f), LumaShapes.Pill)
                .clickable(role = Role.Switch, onClick = onToggleUnlockedOnly)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

/** 横向滚动的相机分类标签栏（“全部” + 各相机分类及数量统计）。 */
@Composable
internal fun CategoryTabs(
    categories: List<CameraCategory>,
    cameras: List<CameraProfile>,
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
) {
    val palette = LocalLumaPalette.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all") {
            CategoryPill(
                label = "${stringResource(R.string.camera_category_all)} ${cameras.size}",
                selected = selectedPage == 0,
                accent = palette.accent,
                cardBg = palette.card,
                ink = palette.ink,
                onClick = { onSelectPage(0) },
            )
        }
        itemsIndexed(categories, key = { _, cat -> cat.id }) { idx, cat ->
            val page = idx + 1
            val count = cameras.count { it.categoryId == cat.id }
            CategoryPill(
                label = "${cat.localizedName()} $count",
                selected = selectedPage == page,
                accent = palette.accent,
                cardBg = palette.card,
                ink = palette.ink,
                onClick = { onSelectPage(page) },
            )
        }
    }
}

/** 单个分类筛选胶囊按钮。 */
@Composable
private fun CategoryPill(
    label: String,
    selected: Boolean,
    accent: Color,
    cardBg: Color,
    ink: Color,
    onClick: () -> Unit,
) {
    Text(
        label,
        style = LumaType.Tiny.copy(fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
        color = if (selected) Color.White else ink,
        modifier = Modifier
            .clip(LumaShapes.Pill)
            .background(if (selected) accent else cardBg)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}
