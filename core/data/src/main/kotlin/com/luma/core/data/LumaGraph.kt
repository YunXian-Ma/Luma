package com.luma.core.data

import com.luma.core.storage.LumaFileStore

/** Dependency graph handed from :app to feature screens (manual DI; features never see :app). */
interface LumaGraph {
    val media: MediaRepository
    val cameras: CameraRepository
    val works: WorkRepository
    val store: LumaFileStore
}
