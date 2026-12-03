package com.luma.feature.settings

import android.content.Intent
import android.os.SystemClock
import android.text.format.Formatter
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.os.LocaleListCompat
import coil3.SingletonImageLoader
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.work.StudioStats
import com.luma.core.storage.StorageUsage
import java.util.Calendar
import kotlinx.coroutines.launch

/** Taps on the version pill that open the hidden model lab, like Android's developer options. */
private const val LAB_TAPS = 7
private const val LAB_TAP_WINDOW_MS = 1_500L

private val CardShape = RoundedCornerShape(22.dp)
private val Amber = Color(0xFFE2A93B)
private val Coral = Color(0xFFE8735F)

/** One achievement: an emoji medal lit once [earned] says so. */
private class Badge(val emoji: String, val title: Int, val hint: Int, val tint: Color, val earned: Boolean)

@Composable
fun ProfileScreen(graph: LumaGraph) {
    val context = LocalContext.current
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
    LaunchedEffect(Unit) { usage = graph.store.usage() }

    val owned = cameras.count { it.isUnlocked }
    val badges = listOf(
        Badge("📸", R.string.badge_first_shot, R.string.badge_first_shot_hint, palette.accent, stats.photos >= 1),
        Badge("💯", R.string.badge_hundred, R.string.badge_hundred_hint, Coral, stats.photos >= 100),
        Badge("✨", R.string.badge_ai_first, R.string.badge_ai_first_hint, Color(0xFF8E6CE8), stats.aiWorks >= 1),
        Badge("🤖", R.string.badge_ai_ten, R.string.badge_ai_ten_hint, Color(0xFF4E7BE0), stats.aiWorks >= 10),
        Badge("🎞️", R.string.badge_gif, R.string.badge_gif_hint, Color(0xFFE5416F), stats.gifs >= 5),
        Badge("🗃️", R.string.badge_collector, R.string.badge_collector_hint, Amber, owned >= 8),
        Badge("🏆", R.string.badge_complete, R.string.badge_complete_hint, Color(0xFFC9932B), cameras.isNotEmpty() && owned == cameras.size),
    )

    fun onVersionTap() {
        val now = SystemClock.uptimeMillis()
        taps = if (now - lastTap > LAB_TAP_WINDOW_MS) 1 else taps + 1
        lastTap = now
        val left = LAB_TAPS - taps
        when {
            left <= 0 -> {
                taps = 0
                labOpen = true
                toast.show(context.getString(R.string.profile_lab_open))
            }
            left <= 4 -> toast.show(context.getString(R.string.profile_lab_steps, left))
        }
    }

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
                if (freed > 0) context.getString(R.string.profile_storage_cleaned, Formatter.formatShortFileSize(context, freed))
                else context.getString(R.string.profile_storage_nothing),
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
                                toast.show(context.getString(R.string.profile_ai_save_failed))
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

@Composable
private fun Modifier.paperCard(): Modifier {
    val palette = LocalLumaPalette.current
    return shadow(6.dp, CardShape, clip = false, ambientColor = palette.spot, spotColor = palette.spot)
        .clip(CardShape)
        .background(palette.card)
}

@Composable
private fun SectionHeader(title: String, trailing: String? = null) {
    val palette = LocalLumaPalette.current
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(
            title,
            style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 18.sp),
            color = palette.ink,
            modifier = Modifier.weight(1f),
        )
        trailing?.let { Text(it, style = LumaType.Tiny, color = palette.mute) }
    }
}

/** A darkroom: red safelight glow, lens rings and the photographer's tally in big serif numbers. */
@Composable
private fun DarkroomHero(stats: StudioStats, owned: Int, total: Int) {
    val palette = LocalLumaPalette.current
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..10 -> R.string.profile_greeting_morning
        in 11..17 -> R.string.profile_greeting_afternoon
        in 18..22 -> R.string.profile_greeting_evening
        else -> R.string.profile_greeting_night
    }
    Column(
        Modifier.fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(26.dp), clip = false, ambientColor = palette.spot, spotColor = palette.ink.copy(alpha = 0.35f))
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1A2E2B), palette.nightMid, Color(0xFF14262E))))
            .drawBehind {
                drawCircle(
                    Brush.radialGradient(listOf(Color(0x66E5533F), Color.Transparent), Offset(size.width * 0.08f, size.height * 0.05f), size.width * 0.55f),
                    size.width * 0.55f, Offset(size.width * 0.08f, size.height * 0.05f),
                )
                val lens = Offset(size.width * 0.92f, size.height * 0.2f)
                listOf(0.16f, 0.26f, 0.38f, 0.52f).forEachIndexed { index, ratio ->
                    drawCircle(Color.White.copy(alpha = 0.16f - index * 0.03f), size.width * ratio, lens, style = Stroke(1.dp.toPx()))
                }
            }
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.profile_overline),
            style = LumaType.Tiny.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp),
            color = Color(0xFFF2A38F),
        )
        Text(stringResource(greeting), style = LumaType.Caption, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(top = 8.dp))
        Text(
            stringResource(R.string.profile_hero_title),
            style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 34.sp),
            color = Color.White,
        )
        Text(stringResource(R.string.profile_local), style = LumaType.Caption, color = Color.White.copy(alpha = 0.6f))
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Stat("${stats.photos}", stringResource(R.string.profile_stat_photos), Modifier.weight(1f))
            StatDivider()
            Stat("${stats.aiWorks}", stringResource(R.string.profile_stat_ai), Modifier.weight(1f))
            StatDivider()
            Stat("$owned/$total", stringResource(R.string.profile_stat_cameras), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp), color = Color.White)
        Text(label, style = LumaType.Tiny, color = Color.White.copy(alpha = 0.6f))
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.width(1.dp).height(28.dp).background(Color.White.copy(alpha = 0.15f)))
}

/** Medals on a horizontal shelf: earned ones glow in their colour, the rest wait in grey. */
@Composable
private fun BadgeWall(badges: List<Badge>) {
    val palette = LocalLumaPalette.current
    val toast = LocalLumaToast.current
    val context = LocalContext.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(badges, key = { it.title }) { badge ->
            val glow by animateFloatAsState(if (badge.earned) 1f else 0f, tween(600), label = "badgeGlow")
            Column(
                Modifier.width(92.dp)
                    .shadow(4.dp, CardShape, clip = false, ambientColor = palette.spot, spotColor = palette.spot)
                    .clip(CardShape)
                    .background(palette.card)
                    .clickable {
                        val hint = context.getString(badge.hint)
                        toast.show(if (badge.earned) hint else "${context.getString(R.string.badge_locked)} · $hint")
                    }
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(52.dp)
                        .background(
                            Brush.radialGradient(listOf(badge.tint.copy(alpha = 0.35f * glow + 0.06f), badge.tint.copy(alpha = 0.08f * glow))),
                            LumaShapes.Circle,
                        )
                        .border(2.dp, badge.tint.copy(alpha = 0.15f + 0.6f * glow), LumaShapes.Circle),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(badge.emoji, fontSize = 24.sp, modifier = Modifier.alpha(0.25f + 0.75f * glow).graphicsLayer { scaleX = 0.85f + 0.15f * glow; scaleY = 0.85f + 0.15f * glow })
                }
                Text(
                    stringResource(badge.title),
                    style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold),
                    color = if (badge.earned) palette.ink else palette.mute,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EmojiTile(emoji: String, tint: Color) {
    Box(Modifier.size(38.dp).background(tint.copy(alpha = 0.13f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = 18.sp)
    }
}

@Composable
private fun SettingRow(emoji: String, tint: Color, title: String, value: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EmojiTile(emoji, tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = LumaType.Button.copy(fontSize = 14.sp), color = palette.ink)
            Text(value, style = LumaType.Caption, color = palette.mute, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Chevron(palette.mute)
    }
}

@Composable
private fun Chevron(color: Color) {
    Canvas(Modifier.size(14.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.35f, size.height * 0.2f)
            lineTo(size.width * 0.68f, size.height * 0.5f)
            lineTo(size.width * 0.35f, size.height * 0.8f)
        }
        drawPath(path, color, style = Stroke(size.width * 0.13f))
    }
}

@Composable
private fun RowDivider() {
    Box(Modifier.padding(start = 66.dp, end = 16.dp).fillMaxWidth().height(1.dp).background(LocalLumaPalette.current.spot))
}

/** Where Luma's space goes, as one stacked bar, plus a button that sweeps out the cache. */
@Composable
private fun StorageCard(usage: StorageUsage?, onClean: () -> Unit) {
    val palette = LocalLumaPalette.current
    val context = LocalContext.current
    val segments = listOf(
        Triple(R.string.profile_storage_originals, usage?.originals ?: 0L, palette.accent),
        Triple(R.string.profile_storage_creations, usage?.creations ?: 0L, Amber),
        Triple(R.string.profile_storage_packs, usage?.cameraPacks ?: 0L, Coral),
        Triple(R.string.profile_storage_other, usage?.other ?: 0L, Color(0xFFB9C4C1)),
    )
    val total = (usage?.total ?: 0L).coerceAtLeast(1L)
    Column(
        Modifier.padding(horizontal = 18.dp).fillMaxWidth().paperCard().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EmojiTile("💾", palette.accent)
            Text(
                usage?.let { stringResource(R.string.profile_storage_total, Formatter.formatShortFileSize(context, it.total)) } ?: "…",
                style = LumaType.Button.copy(fontSize = 15.sp),
                color = palette.ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.profile_storage_clean),
                style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold),
                color = palette.accent,
                modifier = Modifier.clip(LumaShapes.Pill).background(palette.accent.copy(alpha = 0.1f))
                    .clickable(role = Role.Button, onClick = onClean)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        Row(Modifier.fillMaxWidth().height(10.dp).clip(LumaShapes.Pill).background(palette.spot)) {
            segments.forEach { (_, bytes, color) ->
                val share by animateFloatAsState((bytes.toFloat() / total).coerceIn(0f, 1f), tween(700), label = "storageShare")
                if (share > 0.001f) Box(Modifier.weight(share).fillMaxSize().background(color))
            }
            val used = segments.sumOf { it.second }.toFloat() / total
            if (used < 0.999f) Spacer(Modifier.weight((1f - used).coerceAtLeast(0.001f)))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            segments.forEach { (label, bytes, color) ->
                Column(horizontalAlignment = Alignment.Start) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(7.dp).background(color, LumaShapes.Circle))
                        Text(stringResource(label), style = LumaType.Tiny, color = palette.mute)
                    }
                    Text(Formatter.formatShortFileSize(context, bytes), style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold), color = palette.ink)
                }
            }
        }
    }
}

/** Every shipped language listed by its own name, plus "follow system"; driven by locales_config. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSheet(
    languages: List<AppLanguageOption>,
    current: AppLanguageOption?,
    onPick: (AppLanguageOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    val uiLocale = LocalConfiguration.current.locales[0]
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.card,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp).selectableGroup()) {
            Text(
                stringResource(R.string.profile_language_sheet),
                style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 22.sp),
                color = palette.ink,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            LanguageOptionRow(stringResource(R.string.app_info_language_system), null, current == null) { onPick(null) }
            languages.forEach { option ->
                val subtitle = option.nameIn(uiLocale).takeIf { it != option.nativeName }
                LanguageOptionRow(option.nativeName, subtitle, option == current) { onPick(option) }
            }
            Text(
                stringResource(R.string.profile_language_hint),
                style = LumaType.Tiny,
                color = palette.mute,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun LanguageOptionRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = LumaType.Button.copy(fontSize = 16.sp), color = if (selected) palette.accent else palette.ink)
            subtitle?.let { Text(it, style = LumaType.Caption, color = palette.mute) }
        }
        if (selected) {
            Box(Modifier.size(26.dp).background(palette.accent, LumaShapes.Circle), contentAlignment = Alignment.Center) {
                LumaIconGlyph(LumaIcon.Check, Color.White, size = 14.dp)
            }
        }
    }
}

/** The app's card: icon, name and a version pill that quietly counts taps towards the lab. */
@Composable
private fun AboutCard(version: String, onVersionTap: () -> Unit) {
    val palette = LocalLumaPalette.current
    val context = LocalContext.current
    val icon = remember(context) {
        context.packageManager.getApplicationIcon(context.applicationInfo).toBitmap(192, 192).asImageBitmap()
    }
    Column(
        Modifier.fillMaxWidth().paperCard().padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(icon, contentDescription = null, modifier = Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)))
        Text(
            "Luma",
            style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 24.sp),
            color = palette.ink,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(stringResource(R.string.profile_about_tagline), style = LumaType.Caption, color = palette.mute, textAlign = TextAlign.Center)
        Text(
            "v$version",
            style = LumaType.Tiny.copy(fontFamily = FontFamily.Monospace),
            color = palette.accent,
            modifier = Modifier.padding(top = 4.dp).clip(LumaShapes.Pill)
                .background(palette.accent.copy(alpha = 0.1f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onVersionTap)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
        Text(
            stringResource(R.string.app_info_privacy),
            style = LumaType.Tiny.copy(fontWeight = FontWeight.Normal, lineHeight = 16.sp),
            color = palette.mute,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** A four-point sparkle, the mark of anything AI-generated. */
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
