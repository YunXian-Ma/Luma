package com.luma.core.model.work

import com.luma.core.model.media.MediaAsset

/** A work plus its ordered input/output media, used by the gallery and reveal screens. */
data class WorkWithAssets(
    val work: CreativeWork,
    val inputs: List<MediaAsset>,
    val outputs: List<MediaAsset>,
) {
    val isUnseen get() = work.status == WorkStatus.COMPLETED && work.viewedAt == null
    val displayName get() = work.cameraNameSnapshot ?: workKindName(work.kind)
}
