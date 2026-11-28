package com.luma.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.ui.R as UiR

/** Language choices; native names are intentionally not translated. */
private enum class AppLanguage(val tag: String?) { SYSTEM(null), ZH("zh"), EN("en") }

/** "⋯" on the camera page: version, privacy note and the in-app language switch. */
@Composable
fun AppInfoSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    val current = remember {
        val tag = AppCompatDelegate.getApplicationLocales().get(0)?.language
        AppLanguage.entries.firstOrNull { it.tag != null && it.tag == tag } ?: AppLanguage.SYSTEM
    }

    Column(
        Modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(LumaShapes.Sheet)
            .background(LumaColors.ModalCard)
            .border(1.dp, Color.White.copy(alpha = 0.2f), LumaShapes.Sheet)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.app_info_title), style = LumaType.PageTitle, color = Color.White)
                Text(
                    stringResource(R.string.app_info_version, version), style = LumaType.Caption,
                    color = Color.White.copy(alpha = 0.62f), modifier = Modifier.padding(top = 4.dp),
                )
            }
            LumaIconButton(LumaIcon.Close, stringResource(UiR.string.action_close), onClose, background = Color.White.copy(alpha = 0.1f))
        }
        Text(stringResource(R.string.app_info_privacy), style = LumaType.Body, color = Color.White.copy(alpha = 0.82f))
        Text(
            stringResource(R.string.app_info_language), style = LumaType.Section, color = Color.White,
            modifier = Modifier.padding(top = 6.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
                LanguageRow(
                    label = when (lang) {
                        AppLanguage.SYSTEM -> stringResource(R.string.app_info_language_system)
                        AppLanguage.ZH -> "简体中文"
                        AppLanguage.EN -> "English"
                    },
                    selected = lang == current,
                ) {
                    if (lang != current) {
                        // Recreates the activity in the chosen language; stored across launches.
                        AppCompatDelegate.setApplicationLocales(
                            lang.tag?.let { LocaleListCompat.forLanguageTags(it) } ?: LocaleListCompat.getEmptyLocaleList(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) LumaColors.AccentBlue.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
            .border(1.dp, if (selected) LumaColors.AccentBlue else Color.White.copy(alpha = 0.16f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = LumaType.Button, color = Color.White, modifier = Modifier.weight(1f))
        if (selected) {
            Box(Modifier.size(8.dp).background(LumaColors.AccentBlue, LumaShapes.Circle))
        }
    }
}
