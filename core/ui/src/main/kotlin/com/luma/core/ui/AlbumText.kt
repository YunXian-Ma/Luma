package com.luma.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary

/** "All" and "Recent" are localized here; user albums show their own name. */
@Composable
fun AlbumSummary.localizedName(): String = when (ref) {
    AlbumRef.All -> stringResource(R.string.album_all)
    AlbumRef.Recent -> stringResource(R.string.album_recent)
    is AlbumRef.User -> name.orEmpty()
}
