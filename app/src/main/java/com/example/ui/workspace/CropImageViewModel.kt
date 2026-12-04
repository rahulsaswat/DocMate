package com.example.ui.workspace

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.model.ToolId
import com.example.history.FileHistoryRepository
import com.example.history.ProcessedHistoryInput
import com.example.image.CropAspectRatio
import com.example.image.ImageProcessor
import com.example.image.ImageSourceInfo
import com.example.image.NormalizedCropRect
import com.example.image.ProcessedImageResult
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CropImageUiState(
  val sourceInfo: ImageSourceInfo? = null,
  val aspectRatio: CropAspectRatio = CropAspectRatio.FREE,
  val cropRect: NormalizedCropRect = NormalizedCropRect(),
  val isLoadingSource: Boolean = false,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val result: ProcessedImageResult? = null,
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
)

class CropImageViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val imageProcessor = ImageProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(CropImageUiState())
  val uiState: StateFlow<CropImageUiState> = _uiState.asStateFlow()

  fun onImageSelected(uri: Uri) {
    deleteCurrentTempFile()
    _uiState.update {
      it.copy(
        isLoadingSource = true,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      imageProcessor
        .loadImageSource(uri)
        .onSuccess { info ->
          val initialCrop =
            ImageProcessor.fitCenteredAspectCrop(
              imageWidth = info.width,
              imageHeight = info.height,
              targetAspectRatio = _uiState.value.aspectRatio.ratio,
            )
          _uiState.update {
            it.copy(
              sourceInfo = info,
              cropRect = initialCrop,
              isLoadingSource = false,
              errorMessage = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isLoadingSource = false,
              errorMessage =
                error.localizedMessage ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_open_image),
            )
          }
        }
    }
  }

  fun onAspectRatioSelected(aspectRatio: CropAspectRatio) {
    _uiState.update { current ->
      val source = current.sourceInfo
      val fittedCrop =
        if (source != null) {
          ImageProcessor.fitCenteredAspectCrop(source.width, source.height, aspectRatio.ratio)
        } else {
          current.cropRect
        }
      current.copy(
        aspectRatio = aspectRatio,
        cropRect = fittedCrop,
        errorMessage = null,
      )
    }
  }

  fun onCropRectChanged(newRect: NormalizedCropRect) {
    _uiState.update { it.copy(cropRect = newRect, errorMessage = null) }
  }

  fun resetCrop() {
    val current = _uiState.value
    val source = current.sourceInfo ?: return
    _uiState.update {
      it.copy(
        cropRect =
          ImageProcessor.fitCenteredAspectCrop(
            source.width,
            source.height,
            current.aspectRatio.ratio,
          ),
        errorMessage = null,
      )
    }
  }

  fun crop() {
    val current = _uiState.value
    val source = current.sourceInfo ?: return
    if (current.isProcessing) return

    deleteCurrentTempFile()
    _uiState.update {
      it.copy(
        isProcessing = true,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      imageProcessor
        .cropImage(
          sourceUri = source.metadata.uri,
          cropRect = current.cropRect,
          sourceMimeType = source.metadata.mimeType,
        )
        .onSuccess { processed ->
          val displayName =
            safStorageHelper.buildSuggestedOutputName(
              source.metadata.displayName,
              "cropped",
              processed.outputExtension,
            )
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.CROP_IMAGE,
            outputs =
              listOf(
                ProcessedHistoryInput(
                  tempFile = processed.tempFile,
                  displayName = displayName,
                  mimeType = processed.mimeType,
                  sizeBytes = processed.sizeBytes,
                  formattedSize = processed.formattedSize,
                  extension = processed.outputExtension,
                ),
              ),
          )
          _uiState.update {
            it.copy(
              isProcessing = false,
              result = processed,
              errorMessage = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isProcessing = false,
              errorMessage =
                error.localizedMessage
                  ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_process_image_failed),
            )
          }
        }
    }
  }

  fun buildSuggestedSaveName(): String {
    val sourceName = _uiState.value.sourceInfo?.metadata?.displayName
    val ext = _uiState.value.result?.outputExtension ?: "png"
    return safStorageHelper.buildSuggestedOutputName(sourceName, "cropped", ext)
  }

  fun saveToUri(destinationUri: Uri) {
    val current = _uiState.value
    val processed = current.result ?: return
    val sourceUri = current.sourceInfo?.metadata?.uri

    _uiState.update { it.copy(isSaving = true, errorMessage = null) }
    viewModelScope.launch {
      imageProcessor
        .saveToDestination(processed.tempFile, sourceUri, destinationUri)
        .onSuccess { savedMetadata ->
          historyRepository.recordSavedOutput(
            toolId = ToolId.CROP_IMAGE,
            sourceTempKey = processed.tempFile.absolutePath,
            displayName = savedMetadata.displayName,
            mimeType = processed.mimeType,
            sizeBytes = savedMetadata.sizeBytes ?: processed.sizeBytes,
            formattedSize = savedMetadata.formattedSize,
            safUri = destinationUri,
          )
          val notice =
            LocaleHelper.getLocalizedString(
              getApplication(),
              R.string.status_saved_success,
              savedMetadata.displayName,
              savedMetadata.formattedSize,
            )
          _uiState.update {
            it.copy(
              isSaving = false,
              savedDisplayName = savedMetadata.displayName,
              savedNotice = notice,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSaving = false,
              errorMessage =
                error.localizedMessage ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_save_failed),
            )
          }
        }
    }
  }

  fun getShareUri(): Uri? =
    _uiState.value.result?.let { imageProcessor.getShareContentUri(it.tempFile) }

  fun markShared() {
    val processed = _uiState.value.result ?: return
    historyRepository.recordSharedOutput(
      toolId = ToolId.CROP_IMAGE,
      sourceTempFile = processed.tempFile,
      displayName = _uiState.value.savedDisplayName ?: buildSuggestedSaveName(),
      mimeType = processed.mimeType,
      sizeBytes = processed.sizeBytes,
      formattedSize = processed.formattedSize,
      extension = processed.outputExtension,
    )
  }

  fun reportShareError() {
    _uiState.update {
      it.copy(errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_no_share_app))
    }
  }

  fun reportOpenError() {
    _uiState.update {
      it.copy(errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_no_open_app))
    }
  }

  fun resetTask() {
    deleteCurrentTempFile()
    _uiState.value = CropImageUiState()
  }

  private fun deleteCurrentTempFile() {
    _uiState.value.result?.tempFile?.let { file ->
      if (file.exists()) {
        file.delete()
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    deleteCurrentTempFile()
  }
}
