package com.example.ui.workspace

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.model.ToolId
import com.example.history.FileHistoryRepository
import com.example.history.ProcessedHistoryInput
import com.example.image.ImageProcessor
import com.example.image.ImageSourceInfo
import com.example.image.ProcessedImageResult
import com.example.image.ResizePreset
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ResizeImageUiState(
  val sourceInfo: ImageSourceInfo? = null,
  val widthInput: String = "",
  val heightInput: String = "",
  val isAspectLocked: Boolean = true,
  val selectedPresetLabel: String? = null,
  val isLoadingSource: Boolean = false,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val result: ProcessedImageResult? = null,
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
)

class ResizeImageViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val imageProcessor = ImageProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(ResizeImageUiState())
  val uiState: StateFlow<ResizeImageUiState> = _uiState.asStateFlow()

  fun onImageSelected(uri: Uri) {
    deleteCurrentTempFile()
    _uiState.update {
      it.copy(
        isLoadingSource = true,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        selectedPresetLabel = null,
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      imageProcessor
        .loadImageSource(uri)
        .onSuccess { info ->
          _uiState.update {
            it.copy(
              sourceInfo = info,
              widthInput = info.width.toString(),
              heightInput = info.height.toString(),
              isAspectLocked = true,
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

  fun onWidthChanged(raw: String) {
    val digits = raw.filter { it.isDigit() }.take(5)
    _uiState.update { current ->
      val source = current.sourceInfo
      val updatedHeight =
        if (current.isAspectLocked && source != null && digits.isNotEmpty()) {
          val parsedWidth = digits.toIntOrNull()
          if (parsedWidth != null && parsedWidth > 0) {
            ImageProcessor.calculateAspectHeight(parsedWidth, source.width, source.height).toString()
          } else {
            current.heightInput
          }
        } else {
          current.heightInput
        }

      current.copy(
        widthInput = digits,
        heightInput = updatedHeight,
        selectedPresetLabel = null,
        errorMessage = null,
      )
    }
  }

  fun onHeightChanged(raw: String) {
    val digits = raw.filter { it.isDigit() }.take(5)
    _uiState.update { current ->
      val source = current.sourceInfo
      val updatedWidth =
        if (current.isAspectLocked && source != null && digits.isNotEmpty()) {
          val parsedHeight = digits.toIntOrNull()
          if (parsedHeight != null && parsedHeight > 0) {
            ImageProcessor.calculateAspectWidth(parsedHeight, source.width, source.height).toString()
          } else {
            current.widthInput
          }
        } else {
          current.widthInput
        }

      current.copy(
        widthInput = updatedWidth,
        heightInput = digits,
        selectedPresetLabel = null,
        errorMessage = null,
      )
    }
  }

  fun onAspectLockToggled(locked: Boolean) {
    _uiState.update { current ->
      val source = current.sourceInfo
      val syncedHeight =
        if (locked && source != null) {
          val parsedWidth = current.widthInput.toIntOrNull()
          if (parsedWidth != null && parsedWidth > 0) {
            ImageProcessor.calculateAspectHeight(parsedWidth, source.width, source.height).toString()
          } else {
            current.heightInput
          }
        } else {
          current.heightInput
        }
      current.copy(
        isAspectLocked = locked,
        heightInput = syncedHeight,
        selectedPresetLabel = null,
        errorMessage = null,
      )
    }
  }

  fun onPresetSelected(preset: ResizePreset) {
    _uiState.update { current ->
      val source = current.sourceInfo
      val matchesSourceRatio =
        source != null &&
          ImageProcessor.calculateAspectHeight(preset.width, source.width, source.height) ==
            preset.height
      current.copy(
        widthInput = preset.width.toString(),
        heightInput = preset.height.toString(),
        isAspectLocked = matchesSourceRatio,
        selectedPresetLabel = preset.label,
        errorMessage = null,
      )
    }
  }

  fun resize() {
    val current = _uiState.value
    val source = current.sourceInfo ?: return
    if (current.isProcessing) return

    val targetWidth = current.widthInput.toIntOrNull()
    val targetHeight = current.heightInput.toIntOrNull()
    if (
      targetWidth == null ||
        targetHeight == null ||
        targetWidth !in 1..ImageProcessor.MAX_RESIZE_DIMENSION ||
        targetHeight !in 1..ImageProcessor.MAX_RESIZE_DIMENSION
    ) {
      _uiState.update {
        it.copy(
          errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_invalid_dimensions),
        )
      }
      return
    }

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
        .resizeImage(
          sourceUri = source.metadata.uri,
          targetWidth = targetWidth,
          targetHeight = targetHeight,
          sourceMimeType = source.metadata.mimeType,
        )
        .onSuccess { processed ->
          val displayName =
            safStorageHelper.buildSuggestedOutputName(
              source.metadata.displayName,
              "resized",
              processed.outputExtension,
            )
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.RESIZE_IMAGE,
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
    val extension = _uiState.value.result?.outputExtension ?: "jpg"
    return safStorageHelper.buildSuggestedOutputName(sourceName, "resized", extension)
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
            toolId = ToolId.RESIZE_IMAGE,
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
      toolId = ToolId.RESIZE_IMAGE,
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
    _uiState.value = ResizeImageUiState()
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
