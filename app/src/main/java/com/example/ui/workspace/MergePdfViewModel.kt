package com.example.ui.workspace

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.model.ToolId
import com.example.history.FileHistoryRepository
import com.example.history.ProcessedHistoryInput
import com.example.pdf.PdfPageRangeParser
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

data class MergePdfUiState(
  val selectedPdfs: List<PdfSourceInfo> = emptyList(),
  val isLoadingFiles: Boolean = false,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val result: ProcessedPdfOutputFile? = null,
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
)

class MergePdfViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val pdfProcessor = PdfProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(MergePdfUiState())
  val uiState: StateFlow<MergePdfUiState> = _uiState.asStateFlow()

  fun onPdfsAdded(uris: List<Uri>) {
    if (uris.isEmpty()) return
    deleteCurrentTempFile()
    _uiState.update {
      it.copy(
        isLoadingFiles = true,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      val loaded = mutableListOf<PdfSourceInfo>()
      var firstError: Throwable? = null
      for (uri in uris) {
        pdfProcessor
          .loadPdfSourceInfo(uri)
          .onSuccess { loaded.add(it) }
          .onFailure { if (firstError == null) firstError = it }
      }

      _uiState.update { state ->
        state.copy(
          selectedPdfs = state.selectedPdfs + loaded,
          isLoadingFiles = false,
          errorMessage =
            firstError?.let { error ->
              if (error is PdfProcessor.EncryptedPdfException) {
                LocaleHelper.getLocalizedString(getApplication(), R.string.error_encrypted_pdf)
              } else {
                error.localizedMessage ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_open_pdf)
              }
            },
        )
      }
    }
  }

  fun movePdf(fromIndex: Int, toIndex: Int) {
    deleteCurrentTempFile()
    _uiState.update { state ->
      state.copy(
        selectedPdfs = PdfPageRangeParser.moveItem(state.selectedPdfs, fromIndex, toIndex),
        result = null,
        savedDisplayName = null,
        savedNotice = null,
      )
    }
  }

  fun removePdf(index: Int) {
    if (index !in _uiState.value.selectedPdfs.indices) return
    deleteCurrentTempFile()
    _uiState.update { state ->
      state.copy(
        selectedPdfs = state.selectedPdfs.filterIndexed { i, _ -> i != index },
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }
  }

  fun mergePdfs() {
    val current = _uiState.value
    if (current.isProcessing) return
    if (current.selectedPdfs.size < 2) {
      _uiState.update {
        it.copy(errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_merge_minimum_two))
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
      pdfProcessor
        .mergePdfs(
          sourceUris = current.selectedPdfs.map { it.metadata.uri },
          firstDisplayName = current.selectedPdfs.first().metadata.displayName,
        )
        .onSuccess { output ->
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.MERGE_PDF,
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
    _uiState.value.result?.displayName ?: "documate_merged.pdf"

  fun saveToUri(destinationUri: Uri) {
    val current = _uiState.value
    val output = current.result ?: return
    val sourceUris = current.selectedPdfs.map { it.metadata.uri }

    _uiState.update { it.copy(isSaving = true, errorMessage = null) }
    viewModelScope.launch {
      pdfProcessor
        .saveSingleToDestination(output, sourceUris, destinationUri)
        .onSuccess { saved ->
          historyRepository.recordSavedOutput(
            toolId = ToolId.MERGE_PDF,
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
      toolId = ToolId.MERGE_PDF,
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
    _uiState.value = MergePdfUiState()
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
