package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.CocoAiRepository
import com.example.data.ImageAspectOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ImageCreatorViewModel"

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val bitmap: Bitmap, val prompt: String, val aspect: ImageAspectOption) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

data class GeneratedGalleryItem(
    val id: Long,
    val prompt: String,
    val bitmap: Bitmap
)

class ImageCreatorViewModel(
    private val aiRepository: CocoAiRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val uiState: StateFlow<ImageGenUiState> = _uiState.asStateFlow()

    private val _selectedAspect = MutableStateFlow(ImageAspectOption.SQUARE)
    val selectedAspect: StateFlow<ImageAspectOption> = _selectedAspect.asStateFlow()

    private val _gallery = MutableStateFlow<List<GeneratedGalleryItem>>(emptyList())
    val gallery: StateFlow<List<GeneratedGalleryItem>> = _gallery.asStateFlow()

    fun selectAspect(option: ImageAspectOption) {
        _selectedAspect.value = option
    }

    fun generate(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) {
            _uiState.value = ImageGenUiState.Error("Please describe the image you want COCO AI to create.")
            return
        }
        val aspect = _selectedAspect.value
        _uiState.value = ImageGenUiState.Loading

        viewModelScope.launch {
            try {
                val bitmap = aiRepository.generateImage(prompt, aspect)
                if (bitmap != null) {
                    _uiState.value = ImageGenUiState.Success(bitmap, prompt, aspect)
                    _gallery.update { current ->
                        (listOf(GeneratedGalleryItem(System.currentTimeMillis(), prompt, bitmap)) + current).take(6)
                    }
                } else {
                    _uiState.value = ImageGenUiState.Error("No image was returned by the model. Please try refining your prompt.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _uiState.value = ImageGenUiState.Error(aiRepository.friendlyAiError(e))
            }
        }
    }

    fun selectGalleryItem(item: GeneratedGalleryItem) {
        _uiState.value = ImageGenUiState.Success(item.bitmap, item.prompt, _selectedAspect.value)
    }

    fun resetError() {
        if (_uiState.value is ImageGenUiState.Error) {
            _uiState.value = ImageGenUiState.Idle
        }
    }

    companion object {
        fun provideFactory(aiRepository: CocoAiRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { ImageCreatorViewModel(aiRepository) }
            }
    }
}
