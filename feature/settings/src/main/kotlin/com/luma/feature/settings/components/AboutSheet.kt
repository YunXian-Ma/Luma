package com.luma.feature.settings.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaType
import com.luma.feature.settings.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutSheet(version: String, buildNumber: Long, onVersionTap: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalLumaPalette.current
    val context = LocalContext.current
    val icon = remember(context) {
        context.packageManager.getApplicationIcon(context.applicationInfo).toBitmap(160, 160).asImageBitmap()
    }
    val appName = context.applicationInfo.loadLabel(context.packageManager).toString()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.card,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Image(icon, contentDescription = null, modifier = Modifier.size(56.dp))
                Column {
                    Text(appName, style = LumaType.PageTitle.copy(fontSize = 30.sp, fontWeight = FontWeight.SemiBold),
                        color = palette.ink, modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.about_category), style = LumaType.Body, color = palette.mute)
                }
            }
            Text(stringResource(R.string.about_originals), color = palette.mute, style = LumaType.Body.copy(lineHeight = 22.sp),
                modifier = Modifier.padding(vertical = 20.dp))
            HorizontalDivider(color = palette.spot)
            AboutValue(stringResource(R.string.about_version), version, Modifier.clickable(role = Role.Button, onClick = onVersionTap))
            HorizontalDivider(color = palette.spot)
            AboutValue(stringResource(R.string.about_build), buildNumber.toString())
        }
    }
}

@Composable
private fun AboutValue(label: String, value: String, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = LumaType.Body, color = palette.ink)
        Text(value, style = LumaType.Body.copy(fontFamily = FontFamily.Monospace), color = palette.mute)
    }
}
