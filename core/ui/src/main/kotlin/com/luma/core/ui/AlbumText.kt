package com.luma.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary

/** 获取相册的本地化显示名称："全部"与"最近"在此处本地化，用户自定义相册直接返回其名称。 */
@Composable
fun AlbumSummary.localizedName(): String = when (ref) {
    AlbumRef.All -> stringResource(R.string.album_all)
    AlbumRef.Recent -> stringResource(R.string.album_recent)
    is AlbumRef.User -> name.orEmpty()
}
