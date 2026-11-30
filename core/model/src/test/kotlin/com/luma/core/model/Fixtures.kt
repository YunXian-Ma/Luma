package com.luma.core.model

import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.work.CreativeWork
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets

fun asset(id: Long, createdAt: Long, kind: MediaKind = MediaKind.IMAGE, origin: OriginKind = OriginKind.CAMERA) = MediaAsset(
    id = id, kind = kind, origin = origin, storagePath = "p/$id", thumbnailPath = null, mimeType = "image/jpeg",
    widthPx = null, heightPx = null, durationMs = null, fileSizeBytes = null, capturedAt = null, createdAt = createdAt, photoSetId = 7,
)

fun work(
    id: Long,
    createdAt: Long,
    kind: WorkKind = WorkKind.AI_STILL,
    status: WorkStatus = WorkStatus.COMPLETED,
    inputs: List<MediaAsset> = emptyList(),
    outputs: List<MediaAsset> = emptyList(),
    viewedAt: Long? = 1,
) = WorkWithAssets(
    CreativeWork(
        id = id, kind = kind, status = status, cameraProfileId = 3, cameraNameSnapshot = null,
        cameraConfigSnapshotJson = "{}", parametersJson = "{}", errorMessage = null, attemptCount = 0,
        createdAt = createdAt, completedAt = null, viewedAt = viewedAt, photoSetId = 7,
    ),
    inputs, outputs,
)

fun camera(key: String, kind: CameraKind) = CameraProfile(
    id = 1, key = key, isUserCreated = false, kind = kind, name = key, description = null,
    baseProfileId = null, prompt = null, configJson = "{}", sortOrder = 0, isEnabled = true, isUnlocked = true,
)
