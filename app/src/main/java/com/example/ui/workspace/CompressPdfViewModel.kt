package com.example.ui.workspace

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.model.ToolId
import com.example.history.FileHistoryRepository
import com.example.history.ProcessedHistoryInput
import com.example.pdf.PdfCompressionLevel
import com.example.pdf.PdfProcessor
import com.example.pdf.PdfSourceInfo
import com.example.pdf.ProcessedPdfOutputFile
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CompressPdfUiState(
  val sourceInfo: PdfSourceInfo? = null,
  val level: PdfCompressionLevel = PdfCompressionLevel.MEDIUM,
  val isLoadingSource: Boolean = false,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val result: ProcessedPdfOutputFile? = null,
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
)

class CompressPdfViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val pdfProcessor = PdfProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(CompressPdfUiState())
  val uiState: StateFlow<CompressPdfUiState> = _uiState.asStateFlow()

  fun onPdfSelected(uri: Uri) {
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
      pdfProcessor
        .loadPdfSourceInfo(uri)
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
                if (error is PdfProcessor.EncryptedPdfException) {
                  LocaleHelper.getLocalizedString(getApplication(), R.string.error_encrypted_pdf)
                } else {
                  error.localizedMessage ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_open_pdf)
                },
            )
          }
        }
    }
  }

  fun onCompressionLevelSelected(level: PdfCompressionLevel) {
    _uiState.update { it.copy(level = level, errorMessage = null) }
  }

  fun compressPdf() {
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
      pdfProcessor
        .compressPdf(
          sourceUri = source.metadata.uri,
          sourceDisplayName = source.metadata.displayName,
          level = current.level,
        )
        .onSuccess { output ->
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.COMPRESS_PDF,
            outputs =
              listOf(
                ProcessedHistoryInput(
                  tempFile = output.tempFile,
                  displayName = output.displayName,
                  mimeType = output.mimeType,
                  sizeBytes = output.sizeBytes,
                  formattedSize = output.formattedSize,
                  extension = output.outputExtension,
                ),
              ),
          )
          _uiState.update {
            it.copy(
              isProcessing = false,
              result = output,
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
                  ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_process_pdf_failed),
            )
          }
        }
    }
  }

  fun buildSuggestedSaveName(): String =
    _uiState.value.result?.displayName ?: "documate_compressed.pdf"

  fun saveToUri(destinationUri: Uri) {
    val current = _uiState.value
    val output = current.result ?: return
    val sourceUris = listOfNotNull(current.sourceInfo?.metadata?.uri)

    _uiState.update { it.copy(isSaving = true, errorMessage = null) }
    viewModelScope.launch {
      pdfProcessor
        .saveSingleToDestination(output, sourceUris, destinationUri)
        .onSuccess { saved ->
          historyRepository.recordSavedOutput(
            toolId = ToolId.COMPRESS_PDF,
            sourceTempKey = output.tempFile.absolutePath,
            displayName = saved.displayName,
            mimeType = output.mimeType,
            sizeBytes = saved.sizeBytes ?: output.sizeBytes,
            formattedSize = saved.formattedSize,
            safUri = destinationUri,
          )
          val notice =
            LocaleHelper.getLocalizedString(
              getApplication(),
              R.string.status_saved_success,
              saved.displayName,
              saved.formattedSize,
            )
          _uiState.update {
            it.copy(
              isSaving = false,
              savedDisplayName = saved.displayName,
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
    _uiState.value.result?.let { pdfProcessor.getShareContentUri(it.tempFile) }

  fun markShared() {
    val output = _uiState.value.result ?: return
    historyRepository.recordSharedOutput(
      toolId = ToolId.COMPRESS_PDF,
      sourceTempFile = output.tempFile,
      displayName = _uiState.value.savedDisplayName ?: output.displayName,
      mimeType = output.mimeType,
      sizeBytes = output.sizeBytes,
      formattedSize = output.formattedSize,
      extension = output.outputExtension,
    )
  }

  fun reportShareError() {
    _uiState.update {
      it.copy(errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_no_share_pdf_app))
    }
  }

  fun reportOpenError() {
    _uiState.update {
      it.copy(errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_no_open_app))
    }
  }

  fun resetTask() {
    deleteCurrentTempFile()
    _uiState.value = CompressPdfUiState()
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
