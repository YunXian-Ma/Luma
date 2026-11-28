package com.luma.feature.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LightGallerySurface
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.ui.R as UiR

/** Temporary shell while the photo-set gallery is rebuilt (Task 7 replaces it). */
@Composable
fun GalleryScreen(graph: LumaGraph, onBack: () -> Unit) {
    LightGallerySurface {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                Text("  " + stringResource(R.string.gallery_title), style = LumaType.PageTitle, color = LumaColors.InkLight)
            }
        }
    }
}
