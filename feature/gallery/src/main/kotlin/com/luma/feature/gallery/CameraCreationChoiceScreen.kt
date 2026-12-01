package com.luma.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LightGallerySurface
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.ui.R as UiR

@Composable
fun CameraCreationChoiceScreen(
    onBack: () -> Unit,
    onCreateAi: () -> Unit,
    onCreateSticker: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    LightGallerySurface {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LumaIconButton(
                    LumaIcon.Back,
                    stringResource(UiR.string.action_back),
                    onBack,
                    background = palette.card,
                    tint = palette.ink,
                )
                Text(
                    stringResource(R.string.create_camera_choice_title),
                    style = LumaType.PageTitle,
                    color = palette.ink,
                )
            }
            Text(
                stringResource(R.string.create_camera_choice_intro),
                style = LumaType.Body,
                color = palette.mute,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            CameraCreationOption(
                title = stringResource(R.string.create_camera_choice_ai_title),
                description = stringResource(R.string.create_camera_choice_ai_body),
                onClick = onCreateAi,
            )
            CameraCreationOption(
                title = stringResource(R.string.create_camera_choice_sticker_title),
                description = stringResource(R.string.create_camera_choice_sticker_body),
                onClick = onCreateSticker,
            )
        }
    }
}

@Composable
private fun CameraCreationOption(title: String, description: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = LumaType.Section, color = palette.ink)
        Text(description, style = LumaType.Body, color = palette.mute)
    }
}
