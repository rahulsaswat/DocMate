package com.example.ui.workspace

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.model.ToolId
import com.example.history.FileHistoryRepository
import com.example.history.ProcessedHistoryInput
import com.example.image.CompressionMode
import com.example.image.ImageProcessor
import com.example.image.ImageSourceInfo
import com.example.image.ProcessedImageResult
import com.example.image.QualityPreset
import com.example.image.SizeUnit
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CompressImageUiState(
  val sourceInfo: ImageSourceInfo? = null,
  val mode: CompressionMode = CompressionMode.QUALITY,
  val selectedPreset: QualityPreset = QualityPreset.MEDIUM,
  val qualityValue: Int = QualityPreset.MEDIUM.quality,
  val targetSizeInput: String = "200",
  val targetSizeUnit: SizeUnit = SizeUnit.KB,
  val isLoadingSource: Boolean = false,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val result: ProcessedImageResult? = null,
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
)

class CompressImageViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val imageProcessor = ImageProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(CompressImageUiState())
  val uiState: StateFlow<CompressImageUiState> = _uiState.asStateFlow()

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

  fun onModeSelected(mode: CompressionMode) {
    _uiState.update { it.copy(mode = mode, errorMessage = null) }
  }

  fun onQualityPresetSelected(preset: QualityPreset) {
    _uiState.update {
      it.copy(
        selectedPreset = preset,
        qualityValue = preset.quality,
        errorMessage = null,
      )
    }
  }

  fun onQualitySliderChanged(value: Float) {
    val rounded = value.roundToInt().coerceIn(ImageProcessor.MIN_JPEG_QUALITY, ImageProcessor.MAX_JPEG_QUALITY)
    _uiState.update {
      it.copy(
        qualityValue = rounded,
        errorMessage = null,
      )
    }
  }

  fun onTargetSizeInputChanged(raw: String) {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    if (filtered.count { it == '.' } <= 1) {
      _uiState.update { it.copy(targetSizeInput = filtered, errorMessage = null) }
    }
  }

  fun onTargetSizeUnitSelected(unit: SizeUnit) {
    _uiState.update { it.copy(targetSizeUnit = unit, errorMessage = null) }
  }

  fun compress() {
    val current = _uiState.value
    val source = current.sourceInfo ?: return
    if (current.isProcessing) return

    if (current.mode == CompressionMode.TARGET_SIZE) {
      val targetBytes = ImageProcessor.calculateTargetBytes(current.targetSizeInput, current.targetSizeUnit)
      if (targetBytes == null) {
        _uiState.update {
          it.copy(
            errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_invalid_target_size),
          )
        }
        return
      }
      runCompression {
        imageProcessor.compressToTargetSize(source.metadata.uri, targetBytes)
      }
    } else {
      runCompression {
        imageProcessor.compressByQuality(source.metadata.uri, current.qualityValue)
      }
    }
  }

  private fun runCompression(action: suspend () -> Result<ProcessedImageResult>) {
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
      action()
        .onSuccess { processed ->
          val displayName =
            safStorageHelper.buildSuggestedOutputName(
              _uiState.value.sourceInfo?.metadata?.displayName,
              "compressed",
              processed.outputExtension,
            )
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.COMPRESS_IMAGE,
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
    return safStorageHelper.buildSuggestedOutputName(sourceName, "compressed", "jpg")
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
            toolId = ToolId.COMPRESS_IMAGE,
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
      toolId = ToolId.COMPRESS_IMAGE,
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
    _uiState.value = CompressImageUiState()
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
