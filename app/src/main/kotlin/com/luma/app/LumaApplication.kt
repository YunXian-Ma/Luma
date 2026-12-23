package com.luma.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.luma.core.creation.prompt.AssetPromptSource
import com.luma.core.creation.prompt.Prompts
import com.luma.core.creation.provider.ModelEndpointSettings
import com.luma.core.creation.provider.ImageModelProfiles
import com.luma.core.creation.provider.InlineReferenceImageClient
import com.luma.core.creation.provider.SettingsBackedImageModelClient
import com.luma.core.data.di.LumaGraph
import com.luma.core.data.processor.WorkProcessor
import com.luma.core.data.repository.AlbumRepository
import com.luma.core.data.repository.AssetManager
import com.luma.core.data.repository.CameraPackUnlocker
import com.luma.core.data.repository.CameraRepository
import com.luma.core.data.repository.MediaRepository
import com.luma.core.data.repository.PhotoSetRepository
import com.luma.core.data.repository.WorkRepository
import com.luma.core.data.processor.LocalWorkflowImageEncoder
import com.luma.core.data.processor.RemoteWorkflowImageRenderer
import com.luma.core.database.LumaDatabase
import com.luma.core.database.dao.AlbumDao
import com.luma.core.database.dao.CameraAssetDao
import com.luma.core.database.dao.CameraProfileDao
import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.database.dao.MediaAssetDao
import com.luma.core.database.dao.PhotoSetDao
import com.luma.core.designsystem.lumaImageLoader
import com.luma.core.image.workflow.MediaPipeSubjectSegmenter
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.image.workflow.WorkflowEngine
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.MediaExporter
import com.luma.service.worker.WorkManagerScheduler
import com.luma.service.worker.WorkerDependencies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 手动依赖注入容器：统一持有单一数据库、私有文件存储及供所有 Feature 共享的 Repository 实例。 */
class LumaApplication : Application(), LumaGraph, SingletonImageLoader.Factory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal val preferences by lazy { LumaPreferences(this) }
    override val remoteAiAvailable: Boolean
        get() = preferences.imageModelProfiles.value.active?.isConfigured == true
    override val remoteAiConsent
        get() = preferences.remoteAiConsent
    override val imageModelProfiles
        get() = preferences.imageModelProfiles

    override lateinit var store: LumaFileStore
        private set
    override lateinit var media: MediaRepository
        private set
    override lateinit var cameras: CameraRepository
        private set
    override lateinit var cameraPackUnlocker: CameraPackUnlocker
        private set
    override lateinit var works: WorkRepository
        private set
    override lateinit var photoSets: PhotoSetRepository
        private set
    override lateinit var albums: AlbumRepository
        private set
    override lateinit var assets: AssetManager
        private set
    override lateinit var subjectSegmenter: SubjectSegmenter
        private set
    internal lateinit var cameraResourcePackInstaller: CameraResourcePackInstaller
        private set

    override suspend fun updateRemoteAiConsent(enabled: Boolean): Boolean {
        if (enabled && !remoteAiAvailable) return false
        return preferences.updateRemoteAiConsent(enabled)
    }

    override suspend fun updateImageModelProfiles(previous: ImageModelProfiles, next: ImageModelProfiles): Boolean =
        preferences.updateImageModelProfiles(previous, next)

    override fun onCreate() {
        super.onCreate()
        // 1. 初始化数据库、文件存储与各层 DAO / Repository
        val db = LumaDatabase.open(this)
        store = LumaFileStore(this)
        val assetDao = CameraAssetDao(db)
        val cameraDao = CameraProfileDao(db)
        cameraResourcePackInstaller = CameraResourcePackInstaller(
            source = MockCameraResourcePackSource(this),
            store = store,
            assetLookup = { cameraKey ->
                cameraDao.getByKey(cameraKey)?.let { camera -> assetDao.getForCameraProfile(camera.id) }
            },
        )
        val referencePrompts = CameraPackPromptSource(store)
        val mediaDao = MediaAssetDao(db)
        val workDao = CreativeWorkDao(db)
        val setDao = PhotoSetDao(db)
        media = MediaRepository(mediaDao, store, setDao)
        cameras = CameraRepository(cameraDao)
        cameraPackUnlocker = CameraPackUnlocker(
            installPack = cameraResourcePackInstaller::install,
            markUnlocked = cameras::unlock,
        )
        works = WorkRepository(workDao, setDao, media, store, MediaExporter(this), WorkManagerScheduler(this))
        photoSets = PhotoSetRepository(setDao, workDao, store)
        albums = AlbumRepository(AlbumDao(db))
        assets = AssetManager(assetDao, store)

        // 2. 装配本地工作流引擎、主体分割器及远程 AI 渲染管线，并注入给 WorkManager Worker
        val prompts = Prompts(AssetPromptSource(this))
        val remoteConsentEnabled = { remoteAiAvailable && preferences.remoteAiConsent.value }
        val imageClient = SettingsBackedImageModelClient(
            currentSettings = {
                preferences.imageModelProfiles.value.active?.takeIf { preferences.remoteAiConsent.value }
                    ?: ModelEndpointSettings("", "", "")
            },
            clientFactory = ::InlineReferenceImageClient,
        )
        val encoder = LocalWorkflowImageEncoder(assets)
        val segmenter = MediaPipeSubjectSegmenter(
            this,
            MediaPipeSubjectSegmenter.MODEL_ASSET_PATH,
        )
        subjectSegmenter = segmenter
        val finalRenderer = RemoteWorkflowImageRenderer(
            imageClient = imageClient,
            prompts = prompts,
            imageEncoder = encoder,
            assetImages = encoder,
            scenePrompts = referencePrompts,
            faceLocator = segmenter,
            subjectSegmenter = segmenter,
        )
        val workflowEngine = WorkflowEngine(segmenter, assets)
        WorkerDependencies.processor = WorkProcessor(
            workDao,
            media,
            store,
            workflowEngine,
            segmenter,
            remoteWorkflowRenderer = finalRenderer,
            remoteProcessingEnabled = remoteConsentEnabled,
        )
        appScope.launch {
            // 3. 后台例行清理与恢复任务绝不能导致应用崩溃；单步失败将在下次启动时重试
            runCatching { store.clearTemp() }
            runCatching { works.recoverInterrupted() }
            runCatching { assets.cleanUnused() }
            // 应用升级可能更新内置相机包，启动时重装已解锁的包以应用最新模板与提示词
            runCatching { cameraResourcePackInstaller.refreshInstalled(cameraDao.unlockedPackKeys()) }
            runCatching { media.cleanOrphanFiles(assetDao.knownPaths()) }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = lumaImageLoader(context)
}

