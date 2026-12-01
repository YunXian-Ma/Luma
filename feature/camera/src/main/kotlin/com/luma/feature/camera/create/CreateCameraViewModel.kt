package com.luma.feature.camera.create

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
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

/**
 * Sends one user brief and optional reference photo to the AI architect, then saves its reusable
 * generation prompt as a custom camera.
 */
class CreateCameraViewModel(private val graph: LumaGraph) : ViewModel() {
    private val draftKey = graph.creation.newDraftKey()

    private val _state = MutableStateFlow(CreateState())
    val state: StateFlow<CreateState> = _state.asStateFlow()

    private val _referenceImagePath = MutableStateFlow<String?>(null)
    val referenceImagePath: StateFlow<String?> = _referenceImagePath.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** The request being turned into one reusable generation prompt. */
    private var originalText: String? = null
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
        if (trimmed.isEmpty() || _state.value.stage != Stage.IDLE) return
        _state.update { CreateReducer.onSend(it, trimmed) }
        originalText = trimmed
        startDesign(trimmed)
    }

    private fun startDesign(text: String) {
        designJob?.cancel()
        val request = CreationRequest(
            text = text,
            locale = Locale.getDefault().toLanguageTag(),
            referenceImagePath = referenceImagePath.value,
        )
        designJob = viewModelScope.launch {
            graph.creation.design(request).collect { event ->
                _state.update { CreateReducer.onEvent(it, event) }
            }
        }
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
