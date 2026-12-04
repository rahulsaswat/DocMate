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
import com.example.image.PassportFramingMode
import com.example.image.PassportPreset
import com.example.image.PassportPresets
import com.example.image.ProcessedImageResult
import com.example.image.SizeUnit
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PassportPhotoUiState(
  val sourceInfo: ImageSourceInfo? = null,
  val selectedPresetId: String? = PassportPresets.common.first().id,
  val widthInput: String = PassportPresets.common.first().width.toString(),
  val heightInput: String = PassportPresets.common.first().height.toString(),
  val framingMode: PassportFramingMode = PassportPresets.common.first().framingMode,
  val limitFileSize: Boolean = false,
  val targetSizeInput: String = "100",
  val targetSizeUnit: SizeUnit = SizeUnit.KB,
  val isLoadingSource: Boolean = false,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val result: ProcessedImageResult? = null,
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
)

class PassportPhotoViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val imageProcessor = ImageProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(PassportPhotoUiState())
  val uiState: StateFlow<PassportPhotoUiState> = _uiState.asStateFlow()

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
          _uiState.update {
            it.copy(
              sourceInfo = info,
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

  fun onPresetSelected(preset: PassportPreset) {
    _uiState.update { current ->
      current.copy(
        selectedPresetId = preset.id,
        widthInput = preset.width.toString(),
        heightInput = preset.height.toString(),
        framingMode = preset.framingMode,
        targetSizeInput = preset.suggestedMaxKb?.toString() ?: current.targetSizeInput,
        targetSizeUnit = if (preset.suggestedMaxKb != null) SizeUnit.KB else current.targetSizeUnit,
        errorMessage = null,
      )
    }
  }

  fun onWidthChanged(raw: String) {
    val digits = raw.filter { it.isDigit() }.take(5)
    _uiState.update {
      it.copy(
        widthInput = digits,
        selectedPresetId = null,
        errorMessage = null,
      )
    }
  }

  fun onHeightChanged(raw: String) {
    val digits = raw.filter { it.isDigit() }.take(5)
    _uiState.update {
      it.copy(
        heightInput = digits,
        selectedPresetId = null,
        errorMessage = null,
      )
    }
  }

  fun onFramingModeSelected(mode: PassportFramingMode) {
    _uiState.update { it.copy(framingMode = mode, errorMessage = null) }
  }

  fun onLimitFileSizeToggled(enabled: Boolean) {
    _uiState.update { it.copy(limitFileSize = enabled, errorMessage = null) }
  }

  fun onTargetSizeChanged(raw: String) {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    if (filtered.count { it == '.' } <= 1) {
      _uiState.update { it.copy(targetSizeInput = filtered, errorMessage = null) }
    }
  }

  fun onTargetSizeUnitSelected(unit: SizeUnit) {
    _uiState.update { it.copy(targetSizeUnit = unit, errorMessage = null) }
  }

  fun process() {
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
        it.copy(errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_invalid_dimensions))
      }
      return
    }

    val targetBytes =
      if (current.limitFileSize) {
        val parsed = ImageProcessor.calculateTargetBytes(current.targetSizeInput, current.targetSizeUnit)
        if (parsed == null) {
          _uiState.update {
            it.copy(
              errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_invalid_target_size),
            )
          }
          return
        }
        parsed
      } else {
        null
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
        .preparePassportOrSignature(
          sourceUri = source.metadata.uri,
          targetWidth = targetWidth,
          targetHeight = targetHeight,
          framingMode = current.framingMode,
          targetBytes = targetBytes,
        )
        .onSuccess { processed ->
          val displayName =
            safStorageHelper.buildSuggestedOutputName(
              source.metadata.displayName,
              "prepared",
              processed.outputExtension,
            )
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.PASSPORT_PHOTO_SIGNATURE,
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
    return safStorageHelper.buildSuggestedOutputName(sourceName, "prepared", "jpg")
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
            toolId = ToolId.PASSPORT_PHOTO_SIGNATURE,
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
      toolId = ToolId.PASSPORT_PHOTO_SIGNATURE,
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
    _uiState.value = PassportPhotoUiState()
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
