package com.luma.core.data.creation

import android.graphics.Bitmap
import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.creation.architect.CameraArchitect
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationRequest
import com.luma.core.creation.sample.SamplePortrait
import com.luma.core.creation.tools.ToolContext
import com.luma.core.creation.tools.ToolDispatcher
import com.luma.core.creation.tools.ToolRegistry
import com.luma.core.data.repository.AssetManager
import com.luma.core.data.repository.CameraCreationRepository
import com.luma.core.data.repository.MediaRepository
import com.luma.core.image.BitmapLoader
import com.luma.core.image.workflow.MlKitSubjectSegmenter
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.image.workflow.WorkflowEngine
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private const val TRIAL_SOURCE_MAX_SIDE = 2048
private const val TRIAL_OUTPUT_MAX_SIDE = 1080
private const val SAMPLE_PORTRAIT_WIDTH = 1080
private const val SAMPLE_PORTRAIT_HEIGHT = 1440

/**
 * Orchestrates the camera-creation flow: designing a [CameraDesign] with [architect], trialing it
 * over a photo, and saving it as a custom camera through [repository].
 */
class CameraCreation(
    private val architect: CameraArchitect,
    private val registry: ToolRegistry,
    private val assets: AssetManager,
    private val repository: CameraCreationRepository,
    private val engineFactory: (SubjectSegmenter) -> WorkflowEngine,
    private val mediaRepository: MediaRepository,
) {
    /** A fresh key under which assets generated while designing are grouped until the camera is saved. */
    fun newDraftKey(): String = "draft-${UUID.randomUUID()}"

    fun design(request: CreationRequest, draftKey: String): Flow<CreationEvent> =
        architect.design(request, ToolDispatcher(registry), ToolContext(draftKey)).flowOn(Dispatchers.Default)

    /**
     * Renders [design] over the most recently captured photo, or a built-in sample portrait when
     * there is none yet. Runs off the main thread and returns a bitmap no larger than 1080 on its
     * long side.
     */
    suspend fun trial(design: CameraDesign): LumaResult<Bitmap> = runLuma {
        withContext(Dispatchers.Default) {
            val latest = mediaRepository.observeOriginalPhotos().first().firstOrNull()
            val (photo, segmenter) = if (latest != null) {
                BitmapLoader.load(mediaRepository.file(latest.asset), TRIAL_SOURCE_MAX_SIDE) to MlKitSubjectSegmenter
            } else {
                val sample = SamplePortrait(SAMPLE_PORTRAIT_WIDTH, SAMPLE_PORTRAIT_HEIGHT)
                sample.photo to SubjectSegmenter { sample.matte }
            }
            val rendered = engineFactory(segmenter).render(photo, design.workflow)
            downscale(rendered, TRIAL_OUTPUT_MAX_SIDE)
        }
    }

    suspend fun save(name: String, design: CameraDesign, userText: String, draftKey: String): LumaResult<Long> =
        repository.save(name, design, userText, draftKey)

    private fun downscale(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val scale = maxSide.toFloat() / longest
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}
