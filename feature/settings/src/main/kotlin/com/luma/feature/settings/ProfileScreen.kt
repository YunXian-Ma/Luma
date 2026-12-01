package com.luma.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.glass
import com.luma.core.data.di.LumaGraph
import kotlinx.coroutines.launch

private enum class AppLanguage(val tag: String?, val label: Int) {
    SYSTEM(null, R.string.app_info_language_system),
    ZH("zh", R.string.app_info_language_zh),
    EN("en", R.string.app_info_language_en),
}

@Composable
fun ProfileScreen(graph: LumaGraph) {
    val context = LocalContext.current
    val palette = LocalLumaPalette.current
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val remoteAiConsent by graph.remoteAiConsent.collectAsState()
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    val language = AppCompatDelegate.getApplicationLocales().get(0)?.language
    val current = AppLanguage.entries.firstOrNull { it.tag == language } ?: AppLanguage.SYSTEM

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().glass(LumaShapes.Sheet).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.profile_title), style = LumaType.PageTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold), color = palette.ink)
                Text(stringResource(R.string.profile_local), style = LumaType.Caption, color = palette.mute)
            }
            Box(Modifier.size(40.dp).background(palette.accent.copy(alpha = 0.14f), LumaShapes.Circle), contentAlignment = Alignment.Center) {
                LumaIconGlyph(LumaIcon.Person, palette.accent, size = 20.dp)
            }
        }
        Text(stringResource(R.string.app_info_language), style = LumaType.Caption, color = palette.mute, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        Column(Modifier.selectableGroup().glass(LumaShapes.Sheet)) {
            AppLanguage.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = option == current, role = Role.RadioButton) {
                            if (option != current) {
                                AppCompatDelegate.setApplicationLocales(
                                    option.tag?.let(LocaleListCompat::forLanguageTags) ?: LocaleListCompat.getEmptyLocaleList(),
                                )
                            }
                        }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(option.label), Modifier.weight(1f), color = palette.ink, style = LumaType.Button.copy(fontSize = 14.sp))
                    RadioButton(
                        selected = option == current, onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = palette.accent),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
        Text(stringResource(R.string.profile_ai_title), style = LumaType.Caption, color = palette.mute, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        Row(
            Modifier.fillMaxWidth().glass(LumaShapes.Sheet).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.profile_ai_consent), style = LumaType.Button.copy(fontSize = 14.sp), color = palette.ink)
                Text(
                    stringResource(if (graph.remoteAiAvailable) R.string.profile_ai_description else R.string.profile_ai_unavailable),
                    style = LumaType.Caption,
                    color = palette.mute,
                )
            }
            Switch(
                checked = remoteAiConsent,
                enabled = graph.remoteAiAvailable || remoteAiConsent,
                onCheckedChange = { enabled ->
                    scope.launch {
                        if (!graph.updateRemoteAiConsent(enabled)) {
                            toast.show(context.getString(R.string.profile_ai_save_failed))
                        }
                    }
                },
                colors = SwitchDefaults.colors(checkedTrackColor = palette.accent, checkedThumbColor = androidx.compose.ui.graphics.Color.White),
            )
        }
        Text(stringResource(R.string.app_info_title), style = LumaType.Caption, color = palette.mute, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        Column(
            Modifier.fillMaxWidth().glass(LumaShapes.Sheet).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            version?.let { Text(stringResource(R.string.app_info_version, it), style = LumaType.Button.copy(fontSize = 14.sp), color = palette.ink) }
            Text(stringResource(R.string.app_info_privacy), style = LumaType.Caption, color = palette.mute)
        }
    }
}
