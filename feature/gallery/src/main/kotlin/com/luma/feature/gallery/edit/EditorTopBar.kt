package com.luma.feature.gallery.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.feature.gallery.R
import com.luma.core.ui.R as UiR

/** 照片编辑器顶部操作栏：关闭、重置（有修改时显示）、原图对比切换及保存按钮。 */
@Composable
internal fun EditorTopBar(
    canReset: Boolean,
    saving: Boolean,
    comparingOriginal: Boolean,
    onBack: () -> Unit,
    onReset: () -> Unit,
    onToggleCompare: () -> Unit,
    onSave: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LumaIconButton(LumaIcon.Close, stringResource(UiR.string.action_back), onBack)
        Spacer(Modifier.weight(1f))
        if (canReset) {
            Text(
                stringResource(R.string.editor_reset),
                style = LumaType.Button,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .clip(LumaShapes.Pill)
                    .clickable(onClick = onReset)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Text(
            stringResource(R.string.editor_compare),
            style = LumaType.Button,
            color = if (comparingOriginal) LumaColors.Brass else Color.White.copy(alpha = 0.85f),
            modifier = Modifier
                .clip(LumaShapes.Pill)
                .background(if (comparingOriginal) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                .clickable(onClick = onToggleCompare)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (saving) stringResource(R.string.editor_saving) else stringResource(R.string.editor_save),
            style = LumaType.Button.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            modifier = Modifier
                .clip(LumaShapes.Pill)
                .background(palette.accent)
                .clickable(enabled = !saving, onClick = onSave)
                .padding(horizontal = 18.dp, vertical = 8.dp),
        )
    }
}
