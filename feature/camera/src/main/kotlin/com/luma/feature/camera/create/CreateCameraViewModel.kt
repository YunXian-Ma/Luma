package com.luma.feature.camera.create

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationRequest
import com.luma.core.data.di.LumaGraph
import com.luma.core.storage.StoreDir
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How the trial render for the settled [CameraDesign] is coming along. */
sealed interface TrialState {
    data object Idle : TrialState
    data object Loading : TrialState
    data class Ready(val bitmap: Bitmap) : TrialState
    data class Failed(val error: LumaError) : TrialState
}

/**
 * Drives the conversational camera-creation chat: sends the user's messages (and any reference
 * photo) to [LumaGraph.creation], folds its [CreationEvent] stream through [CreateReducer], renders
 * a trial shot once the architect settles on a design, and saves it as a custom camera.
 */
class CreateCameraViewModel(private val graph: LumaGraph) : ViewModel() {
    private val draftKey = graph.creation.newDraftKey()

    private val _state = MutableStateFlow(CreateState())
    val state: StateFlow<CreateState> = _state.asStateFlow()

    private val _trial = MutableStateFlow<TrialState>(TrialState.Idle)
    val trial: StateFlow<TrialState> = _trial.asStateFlow()

    private val _referenceImagePath = MutableStateFlow<String?>(null)
    val referenceImagePath: StateFlow<String?> = _referenceImagePath.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** The first message the user sent; every later message is an [answers] entry for the same request. */
    private var originalText: String? = null
    private val answers = mutableListOf<String>()
    private var designJob: Job? = null

    /** Copies a picker [uri] into app-private temp storage; only its path is ever kept. */
    fun attachReferenceImage(uri: Uri, onFailure: (LumaError) -> Unit) {
        viewModelScope.launch {
            when (val result = runLuma { graph.store.importUri(uri, StoreDir.TEMP) }) {
                is LumaResult.Ok -> _referenceImagePath.value = result.value.relativePath
                is LumaResult.Err -> onFailure(result.error)
            }
        }
    }

    fun removeReferenceImage() {
        graph.store.delete(_referenceImagePath.value)
        _referenceImagePath.value = null
    }

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _state.value.stage == Stage.WORKING) return
        _state.update { CreateReducer.onSend(it, trimmed) }
        val first = originalText
        if (first == null) originalText = trimmed else answers += trimmed
        startDesign()
    }

    private fun startDesign() {
        designJob?.cancel()
        val request = CreationRequest(
            text = originalText.orEmpty(),
            locale = Locale.getDefault().toLanguageTag(),
            referenceImagePath = referenceImagePath.value,
            answers = answers.toList(),
        )
        designJob = viewModelScope.launch {
            graph.creation.design(request, draftKey).collect { event ->
                _state.update { CreateReducer.onEvent(it, event) }
                if (event is CreationEvent.Final) loadTrial(event.design)
            }
        }
    }

    private fun loadTrial(design: CameraDesign) {
        _trial.value = TrialState.Loading
        viewModelScope.launch {
            _trial.value = when (val result = graph.creation.trial(design)) {
                is LumaResult.Ok -> TrialState.Ready(result.value)
                is LumaResult.Err -> TrialState.Failed(result.error)
            }
        }
    }

    /** Retries the trial render after a failure, without re-running the architect. */
    fun retryTrial() {
        state.value.design?.let(::loadTrial)
    }

    fun save(name: String, onSaved: () -> Unit, onFailure: (LumaError) -> Unit) {
        if (_saving.value) return
        val design = state.value.design ?: return
        _saving.value = true
        viewModelScope.launch {
            try {
                when (val result = graph.creation.save(name, design, originalText.orEmpty(), draftKey)) {
                    is LumaResult.Ok -> {
                        _state.update(CreateReducer::onSaved)
                        onSaved()
                    }
                    is LumaResult.Err -> onFailure(result.error)
                }
            } finally {
                _saving.value = false
            }
        }
    }

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CreateCameraViewModel(graph) as T
    }
}
