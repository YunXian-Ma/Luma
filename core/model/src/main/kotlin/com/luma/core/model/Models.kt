package com.luma.core.model

data class MediaAsset(
    val id: Long,
    val kind: MediaKind,
    val origin: OriginKind,
    /** Relative path inside app-private storage; never a content:// URI. */
    val storagePath: String,
    val thumbnailPath: String?,
    val mimeType: String,
    val widthPx: Int?,
    val heightPx: Int?,
    val durationMs: Long?,
    val fileSizeBytes: Long?,
    val capturedAt: Long?,
    val createdAt: Long,
)

data class NewMediaAsset(
    val kind: MediaKind,
    val origin: OriginKind,
    val storagePath: String,
    val thumbnailPath: String? = null,
    val mimeType: String,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val durationMs: Long? = null,
    val fileSizeBytes: Long? = null,
    val capturedAt: Long? = null,
)

data class CameraProfile(
    val id: Long,
    val key: String,
    val isUserCreated: Boolean,
    val kind: CameraKind,
    val name: String,
    val description: String?,
    val baseProfileId: Long?,
    val prompt: String?,
    val configJson: String,
    val sortOrder: Int,
    val isEnabled: Boolean,
)

data class CreativeWork(
    val id: Long,
    val kind: WorkKind,
    val status: WorkStatus,
    val cameraProfileId: Long?,
    val cameraNameSnapshot: String?,
    val cameraConfigSnapshotJson: String,
    val parametersJson: String,
    val errorMessage: String?,
    val attemptCount: Int,
    val createdAt: Long,
    val completedAt: Long?,
    val viewedAt: Long?,
)

/** A work plus its ordered input/output media, used by the gallery and reveal screens. */
data class WorkWithAssets(
    val work: CreativeWork,
    val inputs: List<MediaAsset>,
    val outputs: List<MediaAsset>,
) {
    val isUnseen get() = work.status == WorkStatus.COMPLETED && work.viewedAt == null
    val displayName get() = work.cameraNameSnapshot ?: workKindName(work.kind)
}

data class AssetWithWorkCount(val asset: MediaAsset, val workCount: Int)

data class GalleryBadge(val processing: Int, val unseen: Int)

fun workKindName(kind: WorkKind): String = when (kind) {
    WorkKind.CAMERA_PHOTO -> "相机照片"
    WorkKind.GIF -> "GIF 动图"
    WorkKind.IMAGE_SPLIT -> "图片切块"
    WorkKind.VIDEO -> "视频"
    WorkKind.VIDEO_FRAMES -> "视频抽帧"
    WorkKind.ACTION_SEQUENCE -> "动作序列"
    WorkKind.AI_STILL, WorkKind.AI_MOTION -> "AI 作品"
}
