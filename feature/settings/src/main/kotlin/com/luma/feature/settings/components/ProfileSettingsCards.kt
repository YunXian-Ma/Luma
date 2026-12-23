package com.luma.feature.settings.components

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.storage.StorageUsage
import com.luma.feature.settings.AppLanguageOption
import com.luma.feature.settings.R

private val CardShape = RoundedCornerShape(16.dp)
private val Amber = Color(0xFFE2A93B)
private val Coral = Color(0xFFE8735F)

/** 为容器应用统一的纸张卡片阴影、圆角与背景色。 */
@Composable
internal fun Modifier.paperCard(): Modifier {
    val palette = LocalLumaPalette.current
    return border(1.dp, palette.spot, CardShape).clip(CardShape)
        .background(palette.card)
}

@Composable
internal fun SettingRow(icon: LumaIcon, title: String, value: String? = null, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LumaIconGlyph(icon, palette.mute, size = 20.dp)
        Text(title, style = LumaType.Body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
            color = palette.ink, modifier = Modifier.weight(1f))
        value?.let {
            Text(
                it,
                style = LumaType.Body,
                color = palette.mute,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
        Chevron(palette.mute)
    }
}

/** 右侧小箭头指示器。 */
@Composable
private fun Chevron(color: Color) {
    Canvas(Modifier.size(14.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.35f, size.height * 0.2f)
            lineTo(size.width * 0.68f, size.height * 0.5f)
            lineTo(size.width * 0.35f, size.height * 0.8f)
        }
        drawPath(path, color, style = Stroke(size.width * 0.13f))
    }
}

/** 与图标左边缘对齐的列表行分割线。 */
@Composable
internal fun RowDivider() {
    Box(Modifier.padding(start = 52.dp, end = 16.dp).fillMaxWidth().height(1.dp).background(LocalLumaPalette.current.spot))
}

/** 本地存储空间卡片：以堆叠进度条展示各类文件占用，并提供一键清理缓存按钮。 */
@Composable
internal fun StorageCard(usage: StorageUsage?, onClean: () -> Unit) {
    val palette = LocalLumaPalette.current
    val context = LocalContext.current
    val segments = listOf(
        Triple(R.string.profile_storage_originals, usage?.originals ?: 0L, palette.accent),
        Triple(R.string.profile_storage_creations, usage?.creations ?: 0L, Amber),
        Triple(R.string.profile_storage_packs, usage?.cameraPacks ?: 0L, Coral),
        Triple(R.string.profile_storage_other, usage?.other ?: 0L, Color(0xFFB9C4C1)),
    )
    val total = (usage?.total ?: 0L).coerceAtLeast(1L)
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LumaIconGlyph(LumaIcon.Storage, palette.mute, size = 20.dp)
            Text(
                usage?.let { stringResource(R.string.profile_storage_total, Formatter.formatShortFileSize(context, it.total)) } ?: "…",
                style = LumaType.Button.copy(fontSize = 15.sp),
                color = palette.ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.profile_storage_clean),
                style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold),
                color = palette.accent,
                modifier = Modifier.clip(LumaShapes.Pill).background(palette.accent.copy(alpha = 0.1f))
                    .clickable(role = Role.Button, onClick = onClean)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        Row(Modifier.fillMaxWidth().height(10.dp).clip(LumaShapes.Pill).background(palette.spot)) {
            segments.forEach { (_, bytes, color) ->
                val share by animateFloatAsState((bytes.toFloat() / total).coerceIn(0f, 1f), tween(700), label = "storageShare")
                if (share > 0.001f) Box(Modifier.weight(share).fillMaxSize().background(color))
            }
            val used = segments.sumOf { it.second }.toFloat() / total
            if (used < 0.999f) Spacer(Modifier.weight((1f - used).coerceAtLeast(0.001f)))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            segments.forEach { (label, bytes, color) ->
                Column(horizontalAlignment = Alignment.Start) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(7.dp).background(color, LumaShapes.Circle))
                        Text(stringResource(label), style = LumaType.Tiny, color = palette.mute)
                    }
                    Text(Formatter.formatShortFileSize(context, bytes), style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold), color = palette.ink)
                }
            }
        }
    }
}

/**
 * 底部语言选择弹窗：按各语言自身名称及“跟随系统”列出所有已配置语言，数据由 `locales_config` 驱动。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanguageSheet(
    languages: List<AppLanguageOption>,
    current: AppLanguageOption?,
    onPick: (AppLanguageOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    val uiLocale = LocalConfiguration.current.locales[0]
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.card,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp).selectableGroup()) {
            Text(
                stringResource(R.string.profile_language_sheet),
                style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 22.sp),
                color = palette.ink,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            LanguageOptionRow(stringResource(R.string.app_info_language_system), null, current == null) { onPick(null) }
            languages.forEach { option ->
                val subtitle = option.nameIn(uiLocale).takeIf { it != option.nativeName }
                LanguageOptionRow(option.nativeName, subtitle, option == current) { onPick(option) }
            }

        }
    }
}

/** 单条语言单选行，选中时在右侧显示主题色对勾圆标。 */
@Composable
private fun LanguageOptionRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = LumaType.Button.copy(fontSize = 16.sp), color = if (selected) palette.accent else palette.ink)
            subtitle?.let { Text(it, style = LumaType.Caption, color = palette.mute) }
        }
        if (selected) {
            Box(Modifier.size(26.dp).background(palette.accent, LumaShapes.Circle), contentAlignment = Alignment.Center) {
                LumaIconGlyph(LumaIcon.Check, Color.White, size = 14.dp)
            }
        }
    }
}
