package com.luma.core.ui.ads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.ui.R
import com.luma.core.ui.ads.RewardGate.Phase

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any> RewardSheet(
    gate: RewardGate<T>,
    title: String,
    message: String,
    watchLabel: String,
    applyingLabel: String,
    preview: @Composable () -> Unit,
    onEarned: (T, (Boolean) -> Unit) -> Unit,
) {
    if (gate.target == null) return
    val ads = LocalRewardedAds.current
    val phase = gate.phase
    val owner = LocalLifecycleOwner.current
    val action by rememberUpdatedState(onEarned)
    LaunchedEffect(phase, owner) {
        if (phase == Phase.EARNED) owner.lifecycle.withResumed { gate.applyReward(action) }
    }
    val applying = phase == Phase.EARNED || phase == Phase.APPLYING
    val busy = applying || phase == Phase.LOADING
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value ->
            value != SheetValue.Hidden || (gate.phase != Phase.EARNED && gate.phase != Phase.APPLYING)
        },
    )
    val palette = LocalLumaPalette.current
    val status = when (phase) {
        Phase.SKIPPED -> R.string.reward_skipped
        Phase.UNAVAILABLE -> R.string.reward_unavailable
        Phase.RETRY_ACTION -> R.string.reward_retry_action
        else -> null
    }
    val buttonLabel = when (phase) {
        Phase.CONFIRM -> watchLabel
        Phase.LOADING -> stringResource(R.string.reward_loading)
        Phase.SKIPPED -> stringResource(R.string.reward_watch_again)
        Phase.UNAVAILABLE -> stringResource(R.string.reward_reload)
        Phase.RETRY_ACTION -> stringResource(R.string.action_retry)
        Phase.EARNED, Phase.APPLYING -> applyingLabel
    }
    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = gate::dismiss,
        containerColor = palette.card,
        contentColor = palette.ink,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(76.dp).clip(LumaShapes.WorkCover).background(palette.background)) {
                    preview()
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = LumaType.PageTitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                        modifier = Modifier.semantics { heading() })
                    Text(message, style = LumaType.Body.copy(fontSize = 14.sp, lineHeight = 21.sp), color = palette.mute)
                }
            }
            if (status != null) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 16.dp)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LumaIconGlyph(LumaIcon.Info, palette.mute, size = 18.dp)
                    Text(stringResource(status), style = LumaType.Body, color = palette.ink)
                }
            }
            Button(
                onClick = { gate.confirm(ads) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = LumaShapes.Make,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent, contentColor = Color.White,
                    disabledContainerColor = palette.background, disabledContentColor = palette.ink,
                ),
            ) {
                when {
                    busy -> CircularProgressIndicator(Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                    phase == Phase.RETRY_ACTION || phase == Phase.UNAVAILABLE -> LumaIconGlyph(LumaIcon.Retry, Color.White, size = 18.dp)
                    else -> LumaIconGlyph(LumaIcon.Play, Color.White, size = 18.dp)
                }
                Text(buttonLabel, style = LumaType.TopBar,
                    modifier = Modifier.padding(start = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (!applying) {
                TextButton(onClick = gate::dismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_cancel), color = palette.mute, style = LumaType.Button)
                }
            }
        }
    }
}
