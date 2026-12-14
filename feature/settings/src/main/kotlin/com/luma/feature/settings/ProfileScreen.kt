package com.luma.feature.settings

import android.content.Intent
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
import androidx.compose.runtime.collectAsState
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
import com.luma.core.model.work.StudioStats
import com.luma.core.storage.StorageUsage
import com.luma.feature.settings.components.AboutCard
import com.luma.feature.settings.components.BadgeWall
import com.luma.feature.settings.components.DarkroomHero
import com.luma.feature.settings.components.EmojiTile
import com.luma.feature.settings.components.LanguageSheet
import com.luma.feature.settings.components.ProfileBadge
import com.luma.feature.settings.components.RowDivider
import com.luma.feature.settings.components.SectionHeader
import com.luma.feature.settings.components.SettingRow
import com.luma.feature.settings.components.StorageCard
import com.luma.feature.settings.components.paperCard
import kotlinx.coroutines.launch

/** 类似 Android 开发者选项：在规定时间窗口内连续点击版本胶囊 7 次即可打开隐藏模型实验室。 */
private const val LAB_TAPS = 7
private const val LAB_TAP_WINDOW_MS = 1_500L

private val Amber = Color(0xFFE2A93B)
private val Coral = Color(0xFFE8735F)

/**
 * 个人/设置页主界面：
 * 展示暗房统计头图、成就勋章墙、语言与远程 AI 授权设置、本地存储占用分析、分享与隐私说明，
 * 以及带隐藏模型实验室入口的关于卡片。
 */
@Composable
fun ProfileScreen(graph: LumaGraph) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val palette = LocalLumaPalette.current
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val remoteAiConsent by graph.remoteAiConsent.collectAsState()
    val imageSettings by graph.imageModelSettings.collectAsState()
    val stats by remember(graph) { graph.works.observeStudioStats() }.collectAsState(initial = StudioStats())
    val cameras by remember(graph) { graph.cameras.observeAll() }.collectAsState(initial = emptyList())
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val languages = remember(context) { SupportedLanguages.load(context) }
    val currentTag = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
    val currentLanguage = languages.firstOrNull { it.matches(currentTag) }
    var usage by remember { mutableStateOf<StorageUsage?>(null) }
    var languageSheet by remember { mutableStateOf(false) }
    var privacyOpen by remember { mutableStateOf(false) }
    var labOpen by remember { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }
    // 进入页面时异步计算一次存储空间分布
    LaunchedEffect(Unit) { usage = graph.store.usage() }

    val owned = cameras.count { it.isUnlocked }
    // 根据摄影作品与相机解锁进度动态点亮勋章
    val badges = listOf(
        ProfileBadge("📸", R.string.badge_first_shot, R.string.badge_first_shot_hint, palette.accent, stats.photos >= 1),
        ProfileBadge("💯", R.string.badge_hundred, R.string.badge_hundred_hint, Coral, stats.photos >= 100),
        ProfileBadge("✨", R.string.badge_ai_first, R.string.badge_ai_first_hint, Color(0xFF8E6CE8), stats.aiWorks >= 1),
        ProfileBadge("🤖", R.string.badge_ai_ten, R.string.badge_ai_ten_hint, Color(0xFF4E7BE0), stats.aiWorks >= 10),
        ProfileBadge("🎞️", R.string.badge_gif, R.string.badge_gif_hint, Color(0xFFE5416F), stats.gifs >= 5),
        ProfileBadge("🗃️", R.string.badge_collector, R.string.badge_collector_hint, Amber, owned >= 8),
        ProfileBadge("🏆", R.string.badge_complete, R.string.badge_complete_hint, Color(0xFFC9932B), cameras.isNotEmpty() && owned == cameras.size),
    )

    // 统计版本号连续点击次数，接近阈值时给出剩余步数提示
    fun onVersionTap() {
        val now = SystemClock.uptimeMillis()
        taps = if (now - lastTap > LAB_TAP_WINDOW_MS) 1 else taps + 1
        lastTap = now
        val left = LAB_TAPS - taps
        when {
            left <= 0 -> {
                taps = 0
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
            SingletonImageLoader.get(context).run {
                memoryCache?.clear()
                diskCache?.clear()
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
        Column(Modifier.padding(horizontal = 18.dp)) {
            DarkroomHero(stats, owned, cameras.size)
        }
        SectionHeader(
            stringResource(R.string.profile_section_badges),
            stringResource(R.string.profile_badges_count, badges.count { it.earned }, badges.size),
        )
        BadgeWall(badges)

        SectionHeader(stringResource(R.string.profile_section_settings))
        Column(Modifier.padding(horizontal = 18.dp).fillMaxWidth().paperCard()) {
            SettingRow(
                emoji = "🌐",
                tint = palette.accent,
                title = stringResource(R.string.app_info_language),
                value = currentLanguage?.nativeName ?: stringResource(R.string.app_info_language_system),
                onClick = { languageSheet = true },
            )
            RowDivider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EmojiTile("✨", Color(0xFF8E6CE8))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(R.string.profile_ai_consent), style = LumaType.Button.copy(fontSize = 14.sp), color = palette.ink)
                    Text(
                        stringResource(if (imageSettings.isConfigured) R.string.profile_ai_description else R.string.profile_ai_unavailable),
                        style = LumaType.Caption.copy(lineHeight = 17.sp),
                        color = palette.mute,
                    )
                }
                Switch(
                    checked = remoteAiConsent,
                    enabled = imageSettings.isConfigured || remoteAiConsent,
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

        SectionHeader(stringResource(R.string.profile_section_storage))
        StorageCard(usage, ::cleanCaches)

        SectionHeader(stringResource(R.string.profile_section_more))
        Column(Modifier.padding(horizontal = 18.dp).fillMaxWidth().paperCard()) {
            val shareText = stringResource(R.string.profile_share_text)
            val shareTitle = stringResource(R.string.profile_share)
            SettingRow(
                emoji = "💌",
                tint = Coral,
                title = shareTitle,
                value = stringResource(R.string.profile_share_hint),
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
                    context.startActivity(Intent.createChooser(send, shareTitle))
                },
            )
            RowDivider()
            SettingRow(
                emoji = "🔒",
                tint = palette.accent,
                title = stringResource(R.string.profile_privacy),
                value = stringResource(R.string.profile_privacy_hint),
                onClick = { privacyOpen = true },
            )
        }

        Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
            AboutCard(version, ::onVersionTap)
        }
    }

    if (languageSheet) {
        LanguageSheet(
            languages = languages,
            current = currentLanguage,
            onPick = { option ->
                languageSheet = false
                AppCompatDelegate.setApplicationLocales(
                    option?.let { LocaleListCompat.forLanguageTags(it.tag) } ?: LocaleListCompat.getEmptyLocaleList(),
                )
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
            settings = imageSettings,
            onSave = { settings -> graph.updateImageModelSettings(settings) },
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
