package com.luma.feature.settings

import android.os.SystemClock
import android.text.format.Formatter
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import coil3.SingletonImageLoader
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaType
import com.luma.core.storage.StorageUsage
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.core.content.pm.PackageInfoCompat
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.feature.settings.components.AboutSheet
import com.luma.feature.settings.components.LanguageSheet
import com.luma.feature.settings.components.RowDivider
import com.luma.feature.settings.components.SettingRow
import com.luma.feature.settings.components.StorageCard
import com.luma.feature.settings.components.paperCard
import kotlinx.coroutines.launch

/** 类似 Android 开发者选项：在规定时间窗口内连续点击版本胶囊 7 次即可打开隐藏模型实验室。 */
private const val LAB_TAPS = 7
private const val LAB_TAP_WINDOW_MS = 1_500L

@Composable
fun ProfileScreen(graph: LumaGraph) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val palette = LocalLumaPalette.current
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val remoteAiConsent by graph.remoteAiConsent.collectAsStateWithLifecycle()
    val profiles by graph.imageModelProfiles.collectAsStateWithLifecycle()
    val modelAvailable = profiles.active?.isConfigured == true
    val packageInfo = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0) }
    val version = packageInfo.versionName.orEmpty()
    val languages = remember(context) { SupportedLanguages.load(context) }
    val configuration = LocalConfiguration.current
    var currentTag by remember(configuration) {
        mutableStateOf(AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag())
    }
    val currentLanguage = languages.firstOrNull { it.matches(currentTag) }
    var usage by remember { mutableStateOf<StorageUsage?>(null) }
    var languageSheet by remember { mutableStateOf(false) }
    var storageOpen by rememberSaveable { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    var privacyOpen by remember { mutableStateOf(false) }
    var labOpen by remember { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }
    LaunchedEffect(storageOpen) {
        if (storageOpen) usage = graph.store.usage()
    }

    // 统计版本号连续点击次数，接近阈值时给出剩余步数提示
    fun onVersionTap() {
        val now = SystemClock.uptimeMillis()
        taps = if (now - lastTap > LAB_TAP_WINDOW_MS) 1 else taps + 1
        lastTap = now
        val left = LAB_TAPS - taps
        when {
            left <= 0 -> {
                taps = 0
                aboutOpen = false
                labOpen = true
                toast.show(resources.getString(R.string.profile_lab_open))
            }
            left <= 4 -> toast.show(resources.getString(R.string.profile_lab_steps, left))
        }
    }

    // 清理应用临时缓存及 Coil 内存/磁盘缓存，并刷新存储统计
    fun cleanCaches() {
        scope.launch {
            val before = usage?.total ?: graph.store.usage().total
            graph.store.clearCaches()
            withContext(Dispatchers.IO) {
                val loader = SingletonImageLoader.get(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
            val after = graph.store.usage()
            usage = after
            val freed = (before - after.total).coerceAtLeast(0)
            toast.show(
                if (freed > 0) resources.getString(R.string.profile_storage_cleaned, Formatter.formatShortFileSize(context, freed))
                else resources.getString(R.string.profile_storage_nothing),
            )
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 20.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.profile_title),
            style = LumaType.PageTitle.copy(fontSize = 28.sp),
            color = palette.ink,
            modifier = Modifier.padding(start = 22.dp, bottom = 4.dp),
        )
        Column(Modifier.padding(horizontal = 18.dp).fillMaxWidth().paperCard()) {
            SettingRow(
                icon = LumaIcon.Language,
                title = stringResource(R.string.app_info_language),
                value = currentLanguage?.nativeName ?: stringResource(R.string.app_info_language_system),
                onClick = { languageSheet = true },
            )
            RowDivider()
            SettingRow(LumaIcon.Storage, stringResource(R.string.profile_section_storage), onClick = { storageOpen = true })
            RowDivider()
            SettingRow(LumaIcon.Privacy, stringResource(R.string.profile_privacy), onClick = { privacyOpen = true })
            RowDivider()
            SettingRow(LumaIcon.Info, stringResource(R.string.app_info_title),
                version, onClick = { aboutOpen = true })
            if (profiles.entries.isNotEmpty()) {
                RowDivider()
                SettingRow(
                    icon = LumaIcon.Camera,
                    title = stringResource(R.string.profile_lab_title),
                    value = profiles.active?.let { it.label.ifBlank { it.model } }
                        ?: stringResource(R.string.profile_lab_empty),
                    onClick = { labOpen = true },
                )
            }
            if (modelAvailable || remoteAiConsent) {
                RowDivider()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LumaIconGlyph(LumaIcon.Camera, palette.mute, size = 20.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(R.string.profile_ai_consent), style = LumaType.Button.copy(fontSize = 14.sp), color = palette.ink)
                        Text(
                            stringResource(if (modelAvailable) R.string.profile_ai_description else R.string.profile_ai_unavailable),
                            style = LumaType.Caption.copy(lineHeight = 17.sp),
                            color = palette.mute,
                        )
                    }
                    Switch(
                        checked = remoteAiConsent,
                        enabled = modelAvailable || remoteAiConsent,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                if (!graph.updateRemoteAiConsent(enabled)) {
                                    toast.show(resources.getString(R.string.profile_ai_save_failed))
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.accent, checkedThumbColor = Color.White),
                    )
                }
            }
        }
    }

    if (storageOpen) {
        AlertDialog(
            onDismissRequest = { storageOpen = false },
            title = { Text(stringResource(R.string.profile_section_storage)) },
            text = { StorageCard(usage, ::cleanCaches) },
            confirmButton = { TextButton(onClick = { storageOpen = false }) { Text(stringResource(R.string.profile_privacy_ok)) } },
        )
    }
    if (aboutOpen) {
        AboutSheet(
            version = version,
            buildNumber = PackageInfoCompat.getLongVersionCode(packageInfo),
            onVersionTap = ::onVersionTap,
            onDismiss = { aboutOpen = false },
        )
    }
    if (languageSheet) {
        LanguageSheet(
            languages = languages,
            current = currentLanguage,
            onPick = { option ->
                languageSheet = false
                if (currentTag != option?.tag) {
                    currentTag = option?.tag
                    AppCompatDelegate.setApplicationLocales(
                        option?.let { LocaleListCompat.forLanguageTags(it.tag) } ?: LocaleListCompat.getEmptyLocaleList(),
                    )
                }
            },
            onDismiss = { languageSheet = false },
        )
    }
    if (privacyOpen) {
        AlertDialog(
            onDismissRequest = { privacyOpen = false },
            title = { Text(stringResource(R.string.profile_privacy)) },
            text = { Text(stringResource(R.string.profile_privacy_body), style = LumaType.Body) },
            confirmButton = { TextButton(onClick = { privacyOpen = false }) { Text(stringResource(R.string.profile_privacy_ok)) } },
        )
    }
    if (labOpen) {
        ModelLab(
            profiles = profiles,
            onSave = graph::updateImageModelProfiles,
            onClose = { labOpen = false },
        )
    }
}

/** 四角星芒图形，用作所有 AI 生成功能或内容的视觉标识。 */
@Composable
internal fun Sparkle(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f
        val waist = r * 0.22f
        val path = Path().apply {
            moveTo(c.x, c.y - r)
            quadraticTo(c.x + waist, c.y - waist, c.x + r, c.y)
            quadraticTo(c.x + waist, c.y + waist, c.x, c.y + r)
            quadraticTo(c.x - waist, c.y + waist, c.x - r, c.y)
            quadraticTo(c.x - waist, c.y - waist, c.x, c.y - r)
            close()
        }
        drawPath(path, color)
    }
}
