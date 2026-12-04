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
import com.example.pdf.SplitMode
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SplitPdfUiState(
  val sourceInfo: PdfSourceInfo? = null,
  val mode: SplitMode = SplitMode.EXTRACT_SINGLE_PDF,
  val pageSelectionInput: String = "1",
  val pagesPerFileInput: String = "1",
  val isLoadingSource: Boolean = false,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val results: List<ProcessedPdfOutputFile> = emptyList(),
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
)

class SplitPdfViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val pdfProcessor = PdfProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(SplitPdfUiState())
  val uiState: StateFlow<SplitPdfUiState> = _uiState.asStateFlow()

  fun onPdfSelected(uri: Uri) {
    deleteCurrentTempFiles()
    _uiState.update {
      it.copy(
        isLoadingSource = true,
        results = emptyList(),
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      pdfProcessor
        .loadPdfSourceInfo(uri)
        .onSuccess { info ->
          val defaultSelection = if (info.pageCount <= 1) "1" else "1-${info.pageCount.coerceAtMost(2)}"
          _uiState.update {
            it.copy(
              sourceInfo = info,
              pageSelectionInput = defaultSelection,
              pagesPerFileInput = "1",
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

  fun onModeSelected(mode: SplitMode) {
    _uiState.update { it.copy(mode = mode, errorMessage = null) }
  }

  fun onPageSelectionInputChanged(value: String) {
    val filtered = value.filter { it.isDigit() || it == '-' || it == ',' || it == ' ' }
    _uiState.update { it.copy(pageSelectionInput = filtered, errorMessage = null) }
  }

  fun applyQuickPagePreset(preset: String) {
    val totalPages = _uiState.value.sourceInfo?.pageCount ?: return
    val text =
      when (preset) {
        "ALL" -> if (totalPages == 1) "1" else "1-$totalPages"
        "ODD" -> (1..totalPages step 2).joinToString(", ")
        "EVEN" -> (2..totalPages step 2).joinToString(", ").ifEmpty { "1" }
        else -> return
      }
    _uiState.update { it.copy(pageSelectionInput = text, errorMessage = null) }
  }

  fun onPagesPerFileInputChanged(value: String) {
    val digits = value.filter { it.isDigit() }
    _uiState.update { it.copy(pagesPerFileInput = digits, errorMessage = null) }
  }

  fun onPagesPerFilePresetSelected(count: Int) {
    _uiState.update { it.copy(pagesPerFileInput = count.toString(), errorMessage = null) }
  }

  fun splitPdf() {
    val current = _uiState.value
    val source = current.sourceInfo ?: return
    if (current.isProcessing) return

    when (current.mode) {
      SplitMode.EXTRACT_SINGLE_PDF -> {
        val parsed = PdfPageRangeParser.parse(current.pageSelectionInput, source.pageCount)
        val pages =
          parsed.getOrElse { err ->
            _uiState.update { it.copy(errorMessage = resolveLocalizedPageRangeError(getApplication(), err)) }
            return
          }
        runSplit {
          pdfProcessor
            .splitExtractPages(
              sourceUri = source.metadata.uri,
              oneBasedPages = pages,
              sourceDisplayName = source.metadata.displayName,
            )
            .map { listOf(it) }
        }
      }
      SplitMode.SPLIT_SEPARATE_FILES -> {
        val pagesPerFile = current.pagesPerFileInput.toIntOrNull()
        if (pagesPerFile == null || pagesPerFile !in 1..source.pageCount) {
          _uiState.update {
            it.copy(
              errorMessage =
                LocaleHelper.getLocalizedString(
                  getApplication(),
                  R.string.error_invalid_pages_per_file,
                  source.pageCount,
                ),
            )
          }
          return
        }
        runSplit {
          pdfProcessor.splitIntoSeparateFiles(
            sourceUri = source.metadata.uri,
            pagesPerFile = pagesPerFile,
            sourceDisplayName = source.metadata.displayName,
          )
        }
      }
    }
  }

  private fun runSplit(action: suspend () -> Result<List<ProcessedPdfOutputFile>>) {
    deleteCurrentTempFiles()
    _uiState.update {
      it.copy(
        isProcessing = true,
        results = emptyList(),
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      action()
        .onSuccess { outputs ->
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.SPLIT_PDF,
            outputs =
              outputs.map { output ->
                ProcessedHistoryInput(
                  tempFile = output.tempFile,
                  displayName = output.displayName,
                  mimeType = output.mimeType,
                  sizeBytes = output.sizeBytes,
                  formattedSize = output.formattedSize,
                  extension = output.outputExtension,
                )
              },
          )
          _uiState.update {
            it.copy(
              isProcessing = false,
              results = outputs,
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

  fun buildSingleSuggestedSaveName(): String =
    _uiState.value.results.firstOrNull()?.displayName ?: "documate_split.pdf"

  fun saveSingleToUri(destinationUri: Uri) {
    val current = _uiState.value
    val output = current.results.firstOrNull() ?: return
    val sourceUris = listOfNotNull(current.sourceInfo?.metadata?.uri)

    _uiState.update { it.copy(isSaving = true, errorMessage = null) }
    viewModelScope.launch {
      pdfProcessor
        .saveSingleToDestination(output, sourceUris, destinationUri)
        .onSuccess { saved ->
          historyRepository.recordSavedOutput(
            toolId = ToolId.SPLIT_PDF,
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

  fun saveAllToTreeUri(treeUri: Uri) {
    val current = _uiState.value
    if (current.results.isEmpty()) return
    val sourceUris = listOfNotNull(current.sourceInfo?.metadata?.uri)

    _uiState.update { it.copy(isSaving = true, errorMessage = null) }
    viewModelScope.launch {
      pdfProcessor
        .saveMultipleToTreeUriDetailed(treeUri, current.results, sourceUris)
        .onSuccess { savedPairs ->
          savedPairs.forEach { (output, savedMeta) ->
            historyRepository.recordSavedOutput(
              toolId = ToolId.SPLIT_PDF,
              sourceTempKey = output.tempFile.absolutePath,
              displayName = savedMeta.displayName,
              mimeType = output.mimeType,
              sizeBytes = savedMeta.sizeBytes ?: output.sizeBytes,
              formattedSize = savedMeta.formattedSize,
              safUri = savedMeta.uri,
            )
          }
          val notice =
            LocaleHelper.getLocalizedString(
              getApplication(),
              R.string.status_saved_folder_success,
              savedPairs.size,
            )
          _uiState.update { it.copy(isSaving = false, savedNotice = notice) }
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

  fun getAllShareUris(): List<Uri> =
    _uiState.value.results.mapNotNull { pdfProcessor.getShareContentUri(it.tempFile) }

  fun getShareUriFor(output: ProcessedPdfOutputFile): Uri? =
    pdfProcessor.getShareContentUri(output.tempFile)

  fun markSharedFor(output: ProcessedPdfOutputFile) {
    historyRepository.recordSharedOutput(
      toolId = ToolId.SPLIT_PDF,
      sourceTempFile = output.tempFile,
      displayName = output.displayName,
      mimeType = output.mimeType,
      sizeBytes = output.sizeBytes,
      formattedSize = output.formattedSize,
      extension = output.outputExtension,
    )
  }

  fun markAllShared() {
    _uiState.value.results.forEach { output ->
      markSharedFor(output)
    }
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
    deleteCurrentTempFiles()
    _uiState.value = SplitPdfUiState()
  }

  private fun deleteCurrentTempFiles() {
    _uiState.value.results.forEach { output ->
      if (output.tempFile.exists()) {
        output.tempFile.delete()
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    deleteCurrentTempFiles()
  }
}
