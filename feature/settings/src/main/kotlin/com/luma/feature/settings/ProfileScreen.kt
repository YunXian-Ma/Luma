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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.ui.R as UiR

private enum class AppLanguage(val tag: String?, val label: Int) {
    SYSTEM(null, R.string.app_info_language_system),
    ZH("zh", R.string.app_info_language_zh),
    EN("en", R.string.app_info_language_en),
}

@Composable
fun ProfileScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalLumaPalette.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    val language = AppCompatDelegate.getApplicationLocales().get(0)?.language
    val current = AppLanguage.entries.firstOrNull { it.tag == language } ?: AppLanguage.SYSTEM

    Column(
        Modifier.fillMaxSize().background(palette.background).statusBarsPadding()
            .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().background(palette.card, LumaShapes.Sheet).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LumaIconButton(
                LumaIcon.Back,
                stringResource(UiR.string.action_back),
                onBack,
                background = palette.background,
                tint = palette.ink,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.profile_title), style = LumaType.PageTitle.copy(fontSize = 30.sp, fontWeight = FontWeight.Black), color = palette.ink)
                Text(stringResource(R.string.profile_local), style = LumaType.Body, color = palette.mute)
            }
            Box(Modifier.size(52.dp).background(palette.background, LumaShapes.Circle), contentAlignment = Alignment.Center) {
                LumaIconGlyph(LumaIcon.Person, palette.accent, size = 25.dp)
            }
        }
        Text(stringResource(R.string.app_info_language), style = LumaType.Section, color = palette.ink)
        Column(Modifier.selectableGroup().background(palette.card, LumaShapes.Sheet)) {
            AppLanguage.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().clip(LumaShapes.Sheet)
                        .selectable(selected = option == current, role = Role.RadioButton) {
                            if (option != current) {
                                AppCompatDelegate.setApplicationLocales(
                                    option.tag?.let(LocaleListCompat::forLanguageTags) ?: LocaleListCompat.getEmptyLocaleList(),
                                )
                            }
                        }.padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(option.label), Modifier.weight(1f), color = palette.ink, style = LumaType.Button)
                    RadioButton(selected = option == current, onClick = null)
                }
            }
        }
        Text(stringResource(R.string.app_info_title), style = LumaType.Section, color = palette.ink)
        Column(
            Modifier.fillMaxWidth().background(palette.card, LumaShapes.Sheet).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            version?.let { Text(stringResource(R.string.app_info_version, it), style = LumaType.Button, color = palette.ink) }
            Text(stringResource(R.string.app_info_privacy), style = LumaType.Body, color = palette.mute)
        }
    }
}
