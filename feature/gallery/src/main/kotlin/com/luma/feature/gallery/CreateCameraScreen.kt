package com.luma.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LightGallerySurface
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.PrimaryPillButton
import com.luma.core.designsystem.SectionTitle
import com.luma.core.model.Limits
import com.luma.core.model.camera.CameraKind
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.core.ui.R as UiR

/** Custom camera: pick a built-in base, name it. The AI prompt is stored but AI cameras stay disabled in V1.0. */
@Composable
fun CreateCameraScreen(graph: LumaGraph, onBack: () -> Unit, onCreated: () -> Unit) {
    val toast = LocalLumaToast.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cameras by graph.cameras.observeAll().collectAsState(initial = emptyList())
    val bases = cameras.filter { it.isUnlocked && !it.isUserCreated && (it.kind == CameraKind.EFFECT || it.kind == CameraKind.STANDARD) }
    var baseId by remember { mutableStateOf<Long?>(null) }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    LightGallerySurface {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                Text("  " + stringResource(R.string.create_camera_title), style = LumaType.PageTitle, color = LumaColors.InkLight)
            }
            SectionTitle(stringResource(R.string.create_camera_base))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                bases.forEach { b ->
                    val sel = (baseId ?: bases.firstOrNull()?.id) == b.id
                    Box(
                        Modifier.fillMaxWidth().clip(LumaShapes.Make).background(LumaColors.SurfaceLight)
                            .border(if (sel) 2.dp else 0.dp, if (sel) LumaColors.AccentBlue else LumaColors.SurfaceLight, LumaShapes.Make)
                            .clickable { baseId = b.id }.padding(14.dp),
                    ) { Text(b.localizedName(), style = LumaType.Button, color = LumaColors.InkLight) }
                }
            }
            SectionTitle(stringResource(R.string.create_camera_name))
            Field(name, { if (it.length <= Limits.CAMERA_NAME_MAX) name = it }, stringResource(R.string.create_camera_name_hint, Limits.CAMERA_NAME_MAX))
            SectionTitle(stringResource(R.string.create_camera_desc))
            Field(desc, { if (it.length <= Limits.PROMPT_MAX) desc = it }, stringResource(R.string.create_camera_desc_hint))
            PrimaryPillButton(stringResource(R.string.create_camera_action), modifier = Modifier.fillMaxWidth().padding(top = 24.dp), onClick = {
                val base = bases.firstOrNull { it.id == (baseId ?: bases.firstOrNull()?.id) } ?: return@PrimaryPillButton
                scope.launch {
                    when (val r = graph.cameras.createCustom(name, desc.ifBlank { null }, base, null)) {
                        is LumaResult.Ok -> { toast.show(ctx.getString(R.string.create_camera_done)); onCreated() }
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            })
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String) {
    Box(Modifier.fillMaxWidth().clip(LumaShapes.Make).background(LumaColors.SurfaceLight).padding(14.dp)) {
        if (value.isEmpty()) Text(hint, style = LumaType.Body, color = LumaColors.MuteLight)
        BasicTextField(value, onChange, textStyle = LumaType.Body.copy(color = LumaColors.InkLight), modifier = Modifier.fillMaxWidth())
    }
}
