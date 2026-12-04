package com.example.ui.workspace

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.model.ToolId
import com.example.history.FileHistoryRepository
import com.example.history.ProcessedHistoryInput
import com.example.image.ImageOutputFormat
import com.example.image.ImageProcessor
import com.example.image.ImageSourceInfo
import com.example.image.ProcessedImageResult
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConvertFormatUiState(
  val sourceInfo: ImageSourceInfo? = null,
  val sourceFormat: ImageOutputFormat? = null,
  val targetFormat: ImageOutputFormat = ImageOutputFormat.PNG,
  val quality: Int = 90,
  val isLoadingSource: Boolean = false,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val result: ProcessedImageResult? = null,
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
)

class ConvertFormatViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val imageProcessor = ImageProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(ConvertFormatUiState())
  val uiState: StateFlow<ConvertFormatUiState> = _uiState.asStateFlow()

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
          val detected =
            ImageProcessor.detectOutputFormat(
              mimeType = info.metadata.mimeType,
              displayName = info.metadata.displayName,
            )
          val defaultTarget =
            when (detected) {
              ImageOutputFormat.JPG -> ImageOutputFormat.PNG
              ImageOutputFormat.PNG -> ImageOutputFormat.JPG
              ImageOutputFormat.WEBP -> ImageOutputFormat.JPG
            }
          _uiState.update {
            it.copy(
              sourceInfo = info,
              sourceFormat = detected,
              targetFormat = defaultTarget,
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

  fun onTargetFormatSelected(format: ImageOutputFormat) {
    _uiState.update { it.copy(targetFormat = format, errorMessage = null) }
  }

  fun onQualityChanged(value: Float) {
    val rounded = value.roundToInt().coerceIn(ImageProcessor.MIN_JPEG_QUALITY, 100)
    _uiState.update { it.copy(quality = rounded, errorMessage = null) }
  }

  fun convert() {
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
        .convertImageFormat(
          sourceUri = source.metadata.uri,
          targetFormat = current.targetFormat,
          quality = current.quality,
        )
        .onSuccess { processed ->
          val displayName =
            safStorageHelper.buildSuggestedOutputName(
              source.metadata.displayName,
              "converted",
              processed.outputExtension,
            )
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.CONVERT_IMAGE_FORMAT,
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
    val extension = _uiState.value.result?.outputExtension ?: _uiState.value.targetFormat.extension
    return safStorageHelper.buildSuggestedOutputName(sourceName, "converted", extension)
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
            toolId = ToolId.CONVERT_IMAGE_FORMAT,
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
      toolId = ToolId.CONVERT_IMAGE_FORMAT,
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
    _uiState.value = ConvertFormatUiState()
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
