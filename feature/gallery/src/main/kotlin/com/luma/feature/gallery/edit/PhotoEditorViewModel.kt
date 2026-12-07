package com.luma.feature.gallery.edit

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.image.BitmapLoader
import com.luma.core.image.edit.PhotoEditRenderer
import com.luma.core.model.edit.CropAspect
import com.luma.core.model.edit.EditBlurMode
import com.luma.core.model.edit.EditFilterPreset
import com.luma.core.model.edit.PhotoEditParams
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class EditorTab {
    CROP,
    ADJUST,
    FILTER,
    BLUR,
    PORTRAIT,
}

enum class PortraitBlurState {
    IDLE,
    DETECTING,
    READY,
    NO_PERSON,
}

class PhotoEditorViewModel(
    private val graph: LumaGraph,
    private val setId: Long,
    private val assetId: Long,
) : ViewModel() {

    private val _params = MutableStateFlow(PhotoEditParams())
    val params: StateFlow<PhotoEditParams> = _params.asStateFlow()

    private val _activeTab = MutableStateFlow(EditorTab.ADJUST)
    val activeTab: StateFlow<EditorTab> = _activeTab.asStateFlow()

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val _originalBitmap = MutableStateFlow<Bitmap?>(null)
    val originalBitmap: StateFlow<Bitmap?> = _originalBitmap.asStateFlow()

    private val _loadFailed = MutableStateFlow(false)
    val loadFailed: StateFlow<Boolean> = _loadFailed.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _portraitState = MutableStateFlow(PortraitBlurState.IDLE)
    val portraitState: StateFlow<PortraitBlurState> = _portraitState.asStateFlow()

    private var sourceFile: File? = null
    private var basePreview: Bitmap? = null
    private var cachedMatte: Bitmap? = null
    private var cachedMatteGeomKey: String? = null
    private var renderJob: Job? = null
    private var matteJob: Job? = null

    init {
        loadSource()
    }

    private fun loadSource() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val asset = graph.media.get(assetId) ?: return@withContext null
                val file = graph.media.file(asset)
                if (!file.isFile) return@withContext null
                sourceFile = file
                runCatching { BitmapLoader.load(file, PREVIEW_MAX_SIDE) }.getOrNull()
            }
            if (loaded == null) {
                _loadFailed.value = true
                return@launch
            }
            basePreview = loaded
            _originalBitmap.value = loaded
            scheduleRender()
        }
    }

    fun selectTab(tab: EditorTab) {
        _activeTab.value = tab
        if (tab == EditorTab.PORTRAIT && _params.value.blurMode != EditBlurMode.PORTRAIT_BG) {
            updateParams { it.copy(blurMode = EditBlurMode.PORTRAIT_BG) }
        }
        scheduleRender()
    }

    fun updateParams(transform: (PhotoEditParams) -> PhotoEditParams) {
        _params.update(transform)
        val current = _params.value
        if (current.blurMode == EditBlurMode.PORTRAIT_BG) {
            ensurePortraitMatte(current)
        }
        scheduleRender()
    }

    fun setCropAspect(aspect: CropAspect) {
        val src = basePreview ?: return
        val turns = (_params.value.rotationQuarterTurns % 4 + 4) % 4
        val imgW = if (turns % 2 == 0) src.width.toFloat() else src.height.toFloat()
        val imgH = if (turns % 2 == 0) src.height.toFloat() else src.width.toFloat()
        val targetRatio = aspect.ratio
        if (targetRatio == null) {
            updateParams { it.copy(cropAspect = aspect) }
            return
        }
        val currentRatio = imgW / imgH
        val (cw, ch) = if (currentRatio > targetRatio) {
            (targetRatio / currentRatio).coerceIn(0.15f, 1f) to 1f
        } else {
            1f to (currentRatio / targetRatio).coerceIn(0.15f, 1f)
        }
        val left = ((1f - cw) / 2f).coerceIn(0f, 1f)
        val top = ((1f - ch) / 2f).coerceIn(0f, 1f)
        updateParams {
            it.copy(
                cropAspect = aspect,
                cropLeft = left,
                cropTop = top,
                cropRight = (left + cw).coerceIn(0f, 1f),
                cropBottom = (top + ch).coerceIn(0f, 1f),
            )
        }
    }

    fun rotate90() {
        updateParams {
            it.copy(
                rotationQuarterTurns = (it.rotationQuarterTurns + 1) % 4,
                cropLeft = 0f,
                cropTop = 0f,
                cropRight = 1f,
                cropBottom = 1f,
            )
        }
    }

    fun toggleFlip() {
        updateParams { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun selectFilter(preset: EditFilterPreset) {
        updateParams { it.copy(filterPreset = preset) }
    }

    fun setBlurMode(mode: EditBlurMode) {
        updateParams { it.copy(blurMode = mode) }
    }

    fun reset() {
        _params.value = PhotoEditParams()
        _portraitState.value = if (cachedMatte != null) PortraitBlurState.READY else PortraitBlurState.IDLE
        scheduleRender()
    }

    private fun geometryKey(p: PhotoEditParams, includeCrop: Boolean): String = buildString {
        append(p.rotationQuarterTurns).append('|')
        append(p.flipHorizontal).append('|')
        append((p.straightenDeg * 10).toInt()).append('|')
        append((p.perspectiveVertical * 100).toInt()).append('|')
        append((p.perspectiveHorizontal * 100).toInt())
        if (includeCrop) {
            append('|').append((p.cropLeft * 1000).toInt())
            append(',').append((p.cropTop * 1000).toInt())
            append(',').append((p.cropRight * 1000).toInt())
            append(',').append((p.cropBottom * 1000).toInt())
        }
    }

    private fun ensurePortraitMatte(p: PhotoEditParams) {
        val base = basePreview ?: return
        val includeCrop = _activeTab.value != EditorTab.CROP
        val key = geometryKey(p, includeCrop)
        if (cachedMatte != null && cachedMatteGeomKey == key) {
            _portraitState.value = PortraitBlurState.READY
            return
        }
        matteJob?.cancel()
        _portraitState.value = PortraitBlurState.DETECTING
        matteJob = viewModelScope.launch {
            val geomParams = if (includeCrop) {
                p
            } else {
                p.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
            }
            val matte = withContext(Dispatchers.Default) {
                val geom = PhotoEditRenderer.applyGeometry(base, geomParams)
                try {
                    runCatching { graph.subjectSegmenter.matte(geom) }
                        .onFailure { err ->
                            if (err is LumaException && err.error == LumaError.NO_PERSON) {
                                _portraitState.value = PortraitBlurState.NO_PERSON
                            }
                        }
                        .getOrNull()
                } finally {
                    if (geom !== base) geom.recycle()
                }
            }
            if (matte != null) {
                cachedMatte?.recycle()
                cachedMatte = matte
                cachedMatteGeomKey = key
                _portraitState.value = PortraitBlurState.READY
                scheduleRender()
            }
        }
    }

    private fun scheduleRender() {
        val base = basePreview ?: return
        val currentParams = _params.value
        val inCropTab = _activeTab.value == EditorTab.CROP
        val renderParams = if (inCropTab) {
            currentParams.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
        } else {
            currentParams
        }
        val key = geometryKey(currentParams, !inCropTab)
        val matte = if (renderParams.blurMode == EditBlurMode.PORTRAIT_BG && cachedMatteGeomKey == key) {
            cachedMatte
        } else {
            null
        }

        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            delay(16)
            val rendered = withContext(Dispatchers.Default) {
                PhotoEditRenderer.render(base, renderParams, portraitMatte = matte)
            }
            val previous = _previewBitmap.value
            _previewBitmap.value = rendered
            if (previous != null && previous !== base && previous !== rendered) {
                previous.recycle()
            }
        }
    }

    fun save(onResult: (LumaResult<Long>) -> Unit) {
        if (_saving.value) return
        val file = sourceFile ?: return
        val currentParams = _params.value
        _saving.value = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val fullSource = BitmapLoader.load(file, EXPORT_MAX_SIDE)
                    var fullMatte: Bitmap? = null
                    var fullOutput: Bitmap? = null
                    try {
                        if (currentParams.blurMode == EditBlurMode.PORTRAIT_BG) {
                            val geom = PhotoEditRenderer.applyGeometry(fullSource, currentParams)
                            try {
                                fullMatte = runCatching { graph.subjectSegmenter.matte(geom) }.getOrNull()
                            } finally {
                                if (geom !== fullSource) geom.recycle()
                            }
                        }
                        fullOutput = PhotoEditRenderer.render(fullSource, currentParams, portraitMatte = fullMatte)
                        graph.works.saveEditedPhoto(setId, assetId, fullOutput, currentParams)
                    } finally {
                        fullMatte?.recycle()
                        if (fullOutput !== fullSource) fullOutput?.recycle()
                        fullSource.recycle()
                    }
                }.getOrElse { LumaResult.Err(LumaError.EXPORT_FAILED, it) }
            }
            _saving.value = false
            onResult(result)
        }
    }

    override fun onCleared() {
        renderJob?.cancel()
        matteJob?.cancel()
        val preview = _previewBitmap.value
        val base = basePreview
        _previewBitmap.value = null
        _originalBitmap.value = null
        basePreview = null
        if (preview != null && preview !== base) preview.recycle()
        base?.recycle()
        cachedMatte?.recycle()
        cachedMatte = null
    }

    class Factory(
        private val graph: LumaGraph,
        private val setId: Long,
        private val assetId: Long,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PhotoEditorViewModel(graph, setId, assetId) as T
    }

    private companion object {
        const val PREVIEW_MAX_SIDE = 1080
        const val EXPORT_MAX_SIDE = 3072
    }
}
