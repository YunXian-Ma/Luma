package com.luma.app

import android.app.Application
import com.luma.core.ads.RewardedExportGate
import com.luma.core.ads.SimulatedRewardedExportGate
import com.luma.core.data.CameraRepository
import com.luma.core.data.LumaGraph
import com.luma.core.data.MediaRepository
import com.luma.core.data.WorkProcessor
import com.luma.core.data.WorkRepository
import com.luma.core.database.CameraProfileDao
import com.luma.core.database.CreativeWorkDao
import com.luma.core.database.LumaDatabase
import com.luma.core.database.MediaAssetDao
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.MediaExporter
import com.luma.core.worker.WorkManagerScheduler
import com.luma.core.worker.WorkerDependencies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container: one database, one file store, repositories shared by all features. */
class LumaApplication : Application(), LumaGraph {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override lateinit var store: LumaFileStore
        private set
    override lateinit var media: MediaRepository
        private set
    override lateinit var cameras: CameraRepository
        private set
    override lateinit var works: WorkRepository
        private set
    lateinit var gate: RewardedExportGate
        private set

    override fun onCreate() {
        super.onCreate()
        val db = LumaDatabase.open(this)
        store = LumaFileStore(this)
        val mediaDao = MediaAssetDao(db)
        val workDao = CreativeWorkDao(db)
        media = MediaRepository(mediaDao, store)
        cameras = CameraRepository(CameraProfileDao(db))
        works = WorkRepository(workDao, media, store, MediaExporter(this), WorkManagerScheduler(this))
        gate = SimulatedRewardedExportGate()
        WorkerDependencies.processor = WorkProcessor(workDao, media, store)
        appScope.launch {
            store.clearTemp()
            works.recoverInterrupted()
        }
    }
}
