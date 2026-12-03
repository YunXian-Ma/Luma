package com.luma.feature.settings

import android.os.SystemClock
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.os.LocaleListCompat
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import java.util.Calendar
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private enum class AppLanguage(val tag: String?, val label: Int) {
    SYSTEM(null, R.string.app_info_language_system),
    ZH("zh", R.string.app_info_language_zh),
    EN("en", R.string.app_info_language_en),
}

/** Taps on the version pill that open the hidden model lab, like Android's developer options. */
private const val LAB_TAPS = 7
private const val LAB_TAP_WINDOW_MS = 1_500L

private val CardShape = RoundedCornerShape(22.dp)

@Composable
fun ProfileScreen(graph: LumaGraph) {
    val context = LocalContext.current
    val palette = LocalLumaPalette.current
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val remoteAiConsent by graph.remoteAiConsent.collectAsState()
    val imageSettings by graph.imageModelSettings.collectAsState()
    val photoCount by remember(graph) { graph.media.observeOriginalPhotos().map { it.size } }.collectAsState(initial = 0)
    val cameras by remember(graph) { graph.cameras.observeAll() }.collectAsState(initial = emptyList())
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val language = AppCompatDelegate.getApplicationLocales().get(0)?.language
    val current = AppLanguage.entries.firstOrNull { it.tag == language } ?: AppLanguage.SYSTEM
    var labOpen by remember { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }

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

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 20.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DarkroomHero(
            photos = photoCount,
            owned = cameras.count { it.isUnlocked },
            total = cameras.size,
            onDial = cameras.count { it.isUnlocked && it.isEnabled },
        )
        SectionLabel(stringResource(R.string.app_info_language))
        LanguagePicker(current) { option ->
            if (option != current) {
                AppCompatDelegate.setApplicationLocales(
                    option.tag?.let(LocaleListCompat::forLanguageTags) ?: LocaleListCompat.getEmptyLocaleList(),
                )
            }
        }
        SectionLabel(stringResource(R.string.profile_ai_title))
        Row(
            Modifier.fillMaxWidth().paperCard().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Sparkle(
                if (imageSettings.isConfigured) palette.accent else palette.mute,
                Modifier.size(38.dp).background(palette.accent.copy(alpha = 0.12f), LumaShapes.Circle).padding(9.dp),
            )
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
        SectionLabel(stringResource(R.string.app_info_title))
        AboutCard(version, ::onVersionTap)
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
private fun SectionLabel(text: String) {
    Text(
        text,
        style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
        color = LocalLumaPalette.current.mute,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
    )
}

/** A darkroom: red safelight glow, lens rings and the photographer's tally in big serif numbers. */
@Composable
private fun DarkroomHero(photos: Int, owned: Int, total: Int, onDial: Int) {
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
            Stat("$photos", stringResource(R.string.profile_stat_photos), Modifier.weight(1f))
            StatDivider()
            Stat("$owned/$total", stringResource(R.string.profile_stat_cameras), Modifier.weight(1f))
            StatDivider()
            Stat("$onDial", stringResource(R.string.profile_stat_dial), Modifier.weight(1f))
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

@Composable
private fun LanguagePicker(current: AppLanguage, onPick: (AppLanguage) -> Unit) {
    val palette = LocalLumaPalette.current
    Row(Modifier.fillMaxWidth().paperCard().padding(5.dp).selectableGroup()) {
        AppLanguage.entries.forEach { option ->
            val selected = option == current
            val fill by animateColorAsState(if (selected) palette.accent else Color.Transparent, label = "languageFill")
            val ink by animateColorAsState(if (selected) Color.White else palette.ink, label = "languageInk")
            Box(
                Modifier.weight(1f).height(38.dp).clip(LumaShapes.Pill).background(fill)
                    .selectable(selected = selected, role = Role.RadioButton) { onPick(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(option.label), style = LumaType.Button.copy(fontSize = 13.sp), color = ink, maxLines = 1)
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
