package com.luma.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.luma.core.creation.architect.RecipeBook
import com.luma.core.creation.architect.ScriptedArchitect
import com.luma.core.creation.assets.ProceduralAssetService
import com.luma.core.creation.prompt.AssetPromptSource
import com.luma.core.creation.prompt.Prompts
import com.luma.core.creation.provider.ConsentAwareAssetProcessingService
import com.luma.core.creation.provider.ImageModelAssetProcessingService
import com.luma.core.creation.provider.ModelEndpointSettings
import com.luma.core.creation.provider.OpenAiCompatibleChatClient
import com.luma.core.creation.provider.InlineReferenceImageClient
import com.luma.core.creation.remote.ConsentAwareCameraArchitect
import com.luma.core.creation.remote.LocalReferenceImageDataSource
import com.luma.core.creation.remote.RemoteCameraArchitect
import com.luma.core.creation.tools.GenerateAssetTool
import com.luma.core.creation.tools.ListAssetsTool
import com.luma.core.creation.tools.ToolRegistry
import com.luma.core.data.creation.CameraCreation
import com.luma.core.data.di.LumaGraph
import com.luma.core.data.processor.WorkProcessor
import com.luma.core.data.repository.AlbumRepository
import com.luma.core.data.repository.AssetManager
import com.luma.core.data.repository.CameraCreationRepository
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
import com.luma.core.image.workflow.MlKitSubjectSegmenter
import com.luma.core.image.workflow.WorkflowEngine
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
    private val textEndpoint by lazy {
        ModelEndpointSettings(BuildConfig.AI_TEXT_BASE_URL, BuildConfig.AI_TEXT_API_KEY, BuildConfig.AI_TEXT_MODEL)
    }
    private val imageEndpoint by lazy {
        ModelEndpointSettings(BuildConfig.AI_IMAGE_BASE_URL, BuildConfig.AI_IMAGE_API_KEY, BuildConfig.AI_IMAGE_MODEL)
    }
    override val remoteAiAvailable: Boolean
        get() = textEndpoint.isConfigured && imageEndpoint.isConfigured
    override val remoteAiConsent
        get() = preferences.remoteAiConsent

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
    override lateinit var creation: CameraCreation
        private set
    override lateinit var assets: AssetManager
        private set

    override suspend fun updateRemoteAiConsent(enabled: Boolean): Boolean {
        if (enabled && !remoteAiAvailable) return false
        return preferences.updateRemoteAiConsent(enabled)
    }

    override fun onCreate() {
        super.onCreate()
        val db = LumaDatabase.open(this)
        store = LumaFileStore(this)
        val mediaDao = MediaAssetDao(db)
        val workDao = CreativeWorkDao(db)
        val setDao = PhotoSetDao(db)
        val cameraDao = CameraProfileDao(db)
        val assetDao = CameraAssetDao(db)
        media = MediaRepository(mediaDao, store, setDao)
        cameras = CameraRepository(cameraDao)
        works = WorkRepository(workDao, setDao, media, store, MediaExporter(this), WorkManagerScheduler(this))
        photoSets = PhotoSetRepository(setDao, workDao, store)
        albums = AlbumRepository(AlbumDao(db))
        assets = AssetManager(assetDao, store)

        val prompts = Prompts(AssetPromptSource(this))
        val book = RecipeBook.load(AssetPromptSource(this))
        val fallback = book.recipes.first { it.id == "fallback" }
        val remoteConsentEnabled = { remoteAiAvailable && preferences.remoteAiConsent.value }
        val remoteTextClient = if (remoteAiAvailable) OpenAiCompatibleChatClient(textEndpoint) else null
        val remoteImageClient = if (remoteAiAvailable) InlineReferenceImageClient(imageEndpoint) else null
        val localAssetService = ProceduralAssetService()
        val remoteAssetService = remoteImageClient?.let(::ImageModelAssetProcessingService)
        val assetService = ConsentAwareAssetProcessingService(localAssetService, remoteAssetService, remoteConsentEnabled)
        val architect = ConsentAwareCameraArchitect(
            local = ScriptedArchitect(book, fallback),
            remote = remoteTextClient?.let { RemoteCameraArchitect(it, prompts, LocalReferenceImageDataSource(store)) },
            remoteConsentEnabled = remoteConsentEnabled,
        )
        val registry = ToolRegistry(listOf(GenerateAssetTool(prompts, assetService, assets), ListAssetsTool(prompts, assets)))
        val creationRepository = CameraCreationRepository(cameraDao, assetDao)
        creation = CameraCreation(architect, registry, assets, creationRepository, { segmenter -> WorkflowEngine(segmenter, assets) }, media)

        val finalRenderer = remoteImageClient?.let { imageClient ->
            val encoder = LocalWorkflowImageEncoder(assets)
            RemoteWorkflowImageRenderer(imageClient, prompts, encoder, encoder)
        }
        WorkerDependencies.processor = WorkProcessor(
            workDao,
            media,
            store,
            WorkflowEngine(MlKitSubjectSegmenter, assets),
            remoteWorkflowRenderer = finalRenderer,
            remoteProcessingEnabled = remoteConsentEnabled,
        )
        appScope.launch {
            // Housekeeping must never take the app down; a failed step simply runs again next start.
            runCatching { store.clearTemp() }
            runCatching { works.recoverInterrupted() }
            runCatching { assets.cleanUnused() }
            runCatching { media.cleanOrphanFiles(assetDao.knownPaths()) }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = lumaImageLoader(context)
}

