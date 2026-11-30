package com.luma.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.luma.core.data.di.LumaGraph
import com.luma.core.data.processor.WorkProcessor
import com.luma.core.data.repository.AlbumRepository
import com.luma.core.data.repository.CameraRepository
import com.luma.core.data.repository.MediaRepository
import com.luma.core.data.repository.PhotoSetRepository
import com.luma.core.data.repository.WorkRepository
import com.luma.core.database.LumaDatabase
import com.luma.core.database.dao.AlbumDao
import com.luma.core.database.dao.CameraProfileDao
import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.database.dao.MediaAssetDao
import com.luma.core.database.dao.PhotoSetDao
import com.luma.core.designsystem.lumaImageLoader
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.MediaExporter
import com.luma.service.worker.WorkManagerScheduler
import com.luma.service.worker.WorkerDependencies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container: one database, one file store, repositories shared by all features. */
class LumaApplication : Application(), LumaGraph, SingletonImageLoader.Factory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal val preferences by lazy { LumaPreferences(this) }

    override lateinit var store: LumaFileStore
        private set
    override lateinit var media: MediaRepository
        private set
    override lateinit var cameras: CameraRepository
        private set
    override lateinit var works: WorkRepository
        private set
    override lateinit var photoSets: PhotoSetRepository
        private set
    override lateinit var albums: AlbumRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val db = LumaDatabase.open(this)
        store = LumaFileStore(this)
        val mediaDao = MediaAssetDao(db)
        val workDao = CreativeWorkDao(db)
        val setDao = PhotoSetDao(db)
        media = MediaRepository(mediaDao, store, setDao)
        cameras = CameraRepository(CameraProfileDao(db))
        works = WorkRepository(workDao, setDao, media, store, MediaExporter(this), WorkManagerScheduler(this))
        photoSets = PhotoSetRepository(setDao, workDao, store)
        albums = AlbumRepository(AlbumDao(db))
        WorkerDependencies.processor = WorkProcessor(workDao, media, store)
        appScope.launch {
            // Housekeeping must never take the app down; a failed step simply runs again next start.
            runCatching { store.clearTemp() }
            runCatching { works.recoverInterrupted() }
            runCatching { media.cleanOrphanFiles() }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = lumaImageLoader(context)
}
