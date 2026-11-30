package com.luma.core.model.album

import com.luma.core.model.media.MediaAsset

/** What an album card needs: its identity, how many sets it holds and up to three covers (newest first). */
data class AlbumSummary(
    val ref: AlbumRef,
    /** The album name for [AlbumRef.User]; null for All and Recent (the UI localizes those). */
    val name: String?,
    val count: Int,
    val covers: List<MediaAsset>,
)
