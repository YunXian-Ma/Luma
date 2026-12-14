package com.luma.feature.gallery

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LocalMedia
import com.luma.core.model.media.MediaAsset
import com.luma.core.ui.ads.RewardGate
import com.luma.core.ui.ads.RewardSheet
import java.io.File

internal sealed interface Export {
    val assets: List<MediaAsset>
    data class Save(override val assets: List<MediaAsset>) : Export
    data class Share(override val assets: List<MediaAsset>, val intent: Intent) : Export
}

@Composable
internal fun <T : Export> ExportSheet(
    gate: RewardGate<T>,
    resolve: (String) -> File,
    onEarned: (T, (Boolean) -> Unit) -> Unit,
) {
    val export = gate.target ?: return
    val saving = export is Export.Save
    val count = export.assets.size
    RewardSheet(
        gate = gate,
        title = stringResource(if (saving) R.string.set_share_save else R.string.album_action_share),
        message = pluralStringResource(if (saving) R.plurals.reward_save else R.plurals.reward_share, count, count),
        watchLabel = stringResource(if (saving) R.string.watch_to_save else R.string.watch_to_share),
        applyingLabel = stringResource(if (saving) R.string.export_saving else R.string.export_sharing),
        preview = { ExportPreview(export.assets, resolve) },
        onEarned = onEarned,
    )
}

@Composable
private fun ExportPreview(assets: List<MediaAsset>, resolve: (String) -> File) {
    val rows = assets.take(4).chunked(2)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { asset ->
                    LocalMedia(resolve(asset.thumbnailPath ?: asset.storagePath), Modifier.weight(1f).fillMaxSize())
                }
            }
        }
    }
}
