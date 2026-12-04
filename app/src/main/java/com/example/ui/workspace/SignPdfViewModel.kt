package com.example.ui.workspace

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.domain.model.ToolId
import com.example.history.FileHistoryRepository
import com.example.history.ProcessedHistoryInput
import com.example.pdf.PdfPagePreview
import com.example.pdf.PdfProcessor
import com.example.pdf.PdfSignaturePlacementHelper
import com.example.pdf.PdfSourceInfo
import com.example.pdf.ProcessedPdfOutputFile
import com.example.pdf.SignatureInputMode
import com.example.pdf.SignatureStroke
import com.example.settings.LocaleHelper
import com.example.storage.SafStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object SignatureInkPresets {
  const val BLACK: Int = 0xFF1A1A1A.toInt()
  const val NAVY_BLUE: Int = 0xFF153B7D.toInt()
  const val RED: Int = 0xFFC62828.toInt()
}

data class SignPdfUiState(
  val sourceInfo: PdfSourceInfo? = null,
  val selectedPage: Int = 1,
  val pagePreview: PdfPagePreview? = null,
  val isLoadingSource: Boolean = false,
  val isLoadingPagePreview: Boolean = false,
  val signatureMode: SignatureInputMode = SignatureInputMode.DRAW,
  val strokes: List<SignatureStroke> = emptyList(),
  val inkColorArgb: Int = SignatureInkPresets.BLACK,
  val drawnSignatureBitmap: Bitmap? = null,
  val pickedSignatureUri: Uri? = null,
  val pickedSignatureBitmap: Bitmap? = null,
  val isLoadingSignatureImage: Boolean = false,
  val centerXNorm: Float = 0.72f,
  val centerYNorm: Float = 0.80f,
  val widthFraction: Float = 0.28f,
  val isProcessing: Boolean = false,
  val isSaving: Boolean = false,
  val result: ProcessedPdfOutputFile? = null,
  val savedDisplayName: String? = null,
  val savedNotice: String? = null,
  val errorMessage: String? = null,
) {
  val activeSignatureBitmap: Bitmap?
    get() =
      when (signatureMode) {
        SignatureInputMode.DRAW -> drawnSignatureBitmap
        SignatureInputMode.UPLOAD_IMAGE -> pickedSignatureBitmap
      }
}

class SignPdfViewModel(application: Application) : AndroidViewModel(application) {
  private val safStorageHelper = SafStorageHelper(application)
  private val pdfProcessor = PdfProcessor(application, safStorageHelper)
  private val historyRepository = FileHistoryRepository.getInstance(application)

  private val _uiState = MutableStateFlow(SignPdfUiState())
  val uiState: StateFlow<SignPdfUiState> = _uiState.asStateFlow()

  private var pagePreviewJob: Job? = null
  private var strokeRenderJob: Job? = null

  fun onPdfSelected(uri: Uri) {
    deleteCurrentTempFile()
    pagePreviewJob?.cancel()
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
              selectedPage = 1,
              pagePreview = null,
              isLoadingSource = false,
              errorMessage = null,
            )
          }
          loadPagePreview(uri, 1)
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isLoadingSource = false,
              errorMessage =
                if (error is PdfProcessor.EncryptedPdfException) {
                  LocaleHelper.getLocalizedString(getApplication(), R.string.error_encrypted_pdf)
                } else {
                  error.localizedMessage
                    ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_open_pdf)
                },
            )
          }
        }
    }
  }

  fun onPageSelected(oneBasedPage: Int) {
    val source = _uiState.value.sourceInfo ?: return
    val clamped = oneBasedPage.coerceIn(1, source.pageCount)
    if (clamped == _uiState.value.selectedPage && _uiState.value.pagePreview != null) return

    _uiState.update {
      it.copy(
        selectedPage = clamped,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }
    loadPagePreview(source.metadata.uri, clamped)
  }

  private fun loadPagePreview(uri: Uri, oneBasedPage: Int) {
    pagePreviewJob?.cancel()
    _uiState.update { it.copy(isLoadingPagePreview = true) }
    pagePreviewJob =
      viewModelScope.launch {
        pdfProcessor
          .renderPdfPagePreview(uri, oneBasedPage)
          .onSuccess { preview ->
            _uiState.update {
              it.copy(
                pagePreview = preview,
                isLoadingPagePreview = false,
              )
            }
          }
          .onFailure { error ->
            _uiState.update {
              it.copy(
                isLoadingPagePreview = false,
                errorMessage =
                  error.localizedMessage
                    ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_open_pdf),
              )
            }
          }
      }
  }

  fun onSignatureModeSelected(mode: SignatureInputMode) {
    if (_uiState.value.signatureMode == mode) return
    _uiState.update {
      it.copy(
        signatureMode = mode,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }
  }

  fun onInkColorSelected(colorArgb: Int) {
    val updatedStrokes =
      _uiState.value.strokes.map { stroke ->
        stroke.copy(colorArgb = colorArgb)
      }
    _uiState.update {
      it.copy(
        inkColorArgb = colorArgb,
        strokes = updatedStrokes,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }
    if (updatedStrokes.isNotEmpty()) {
      rerenderDrawnStrokes(updatedStrokes)
    }
  }

  fun onStrokeAdded(stroke: SignatureStroke) {
    if (stroke.points.isEmpty()) return
    val updatedStrokes = _uiState.value.strokes + stroke
    _uiState.update {
      it.copy(
        strokes = updatedStrokes,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }
    rerenderDrawnStrokes(updatedStrokes)
  }

  fun undoLastStroke() {
    val current = _uiState.value.strokes
    if (current.isEmpty()) return
    val updatedStrokes = current.dropLast(1)
    _uiState.update {
      it.copy(
        strokes = updatedStrokes,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }
    rerenderDrawnStrokes(updatedStrokes)
  }

  fun clearDrawnSignature() {
    strokeRenderJob?.cancel()
    _uiState.update {
      it.copy(
        strokes = emptyList(),
        drawnSignatureBitmap = null,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }
  }

  private fun rerenderDrawnStrokes(strokes: List<SignatureStroke>) {
    strokeRenderJob?.cancel()
    if (strokes.isEmpty()) {
      _uiState.update { it.copy(drawnSignatureBitmap = null) }
      return
    }
    strokeRenderJob =
      viewModelScope.launch {
        val rendered =
          withContext(Dispatchers.Default) {
            PdfProcessor.renderStrokesToBitmap(strokes)
          }
        _uiState.update { it.copy(drawnSignatureBitmap = rendered) }
      }
  }

  fun onSignatureImageSelected(uri: Uri) {
    _uiState.update {
      it.copy(
        isLoadingSignatureImage = true,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
        errorMessage = null,
      )
    }
    viewModelScope.launch {
      pdfProcessor
        .loadSignatureBitmap(uri)
        .onSuccess { bitmap ->
          _uiState.update {
            it.copy(
              signatureMode = SignatureInputMode.UPLOAD_IMAGE,
              pickedSignatureUri = uri,
              pickedSignatureBitmap = bitmap,
              isLoadingSignatureImage = false,
              errorMessage = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isLoadingSignatureImage = false,
              errorMessage =
                error.localizedMessage
                  ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_open_image),
            )
          }
        }
    }
  }

  fun onPositionDragDelta(dxNorm: Float, dyNorm: Float) {
    val state = _uiState.value
    val sig = state.activeSignatureBitmap ?: return
    val preview = state.pagePreview ?: return
    val pageAspect = preview.width.toFloat() / preview.height.coerceAtLeast(1).toFloat()
    val sigAspect = sig.width.toFloat() / sig.height.coerceAtLeast(1).toFloat()

    val box =
      PdfSignaturePlacementHelper.computeVisualPlacementBox(
        centerXNorm = state.centerXNorm + dxNorm,
        centerYNorm = state.centerYNorm + dyNorm,
        widthFraction = state.widthFraction,
        signatureAspectRatio = sigAspect,
        pageAspectRatio = pageAspect,
      )

    _uiState.update {
      it.copy(
        centerXNorm = box.centerXNorm,
        centerYNorm = box.centerYNorm,
        result = null,
        savedDisplayName = null,
        savedNotice = null,
      )
    }
  }

  fun onWidthFractionChanged(widthFraction: Float) {
    val state = _uiState.value
    val sig = state.activeSignatureBitmap
    val preview = state.pagePreview
    val clampedWidth = widthFraction.coerceIn(0.08f, 0.90f)
    if (sig != null && preview != null) {
      val pageAspect = preview.width.toFloat() / preview.height.coerceAtLeast(1).toFloat()
      val sigAspect = sig.width.toFloat() / sig.height.coerceAtLeast(1).toFloat()
      val box =
        PdfSignaturePlacementHelper.computeVisualPlacementBox(
          centerXNorm = state.centerXNorm,
          centerYNorm = state.centerYNorm,
          widthFraction = clampedWidth,
          signatureAspectRatio = sigAspect,
          pageAspectRatio = pageAspect,
        )
      _uiState.update {
        it.copy(
          centerXNorm = box.centerXNorm,
          centerYNorm = box.centerYNorm,
          widthFraction = box.widthNorm,
          result = null,
          savedDisplayName = null,
          savedNotice = null,
        )
      }
    } else {
      _uiState.update {
        it.copy(
          widthFraction = clampedWidth,
          result = null,
          savedDisplayName = null,
          savedNotice = null,
        )
      }
    }
  }

  fun applySignature() {
    val current = _uiState.value
    val source = current.sourceInfo ?: return
    if (current.isProcessing) return

    val signatureBitmap =
      current.activeSignatureBitmap
        ?: run {
          _uiState.update {
            it.copy(
              errorMessage =
                LocaleHelper.getLocalizedString(getApplication(), R.string.error_no_signature_provided),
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
      pdfProcessor
        .signPdf(
          sourceUri = source.metadata.uri,
          sourceDisplayName = source.metadata.displayName,
          oneBasedPage = current.selectedPage,
          signatureBitmap = signatureBitmap,
          centerXNorm = current.centerXNorm,
          centerYNorm = current.centerYNorm,
          widthFraction = current.widthFraction,
        )
        .onSuccess { output ->
          historyRepository.recordProcessedOutputs(
            toolId = ToolId.SIGN_ON_PDF,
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
    _uiState.value.result?.displayName ?: "documate_signed.pdf"

  fun saveToUri(destinationUri: Uri) {
    val current = _uiState.value
    val output = current.result ?: return
    val sourceUris = listOfNotNull(current.sourceInfo?.metadata?.uri, current.pickedSignatureUri)

    _uiState.update { it.copy(isSaving = true, errorMessage = null) }
    viewModelScope.launch {
      pdfProcessor
        .saveSingleToDestination(output, sourceUris, destinationUri)
        .onSuccess { saved ->
          historyRepository.recordSavedOutput(
            toolId = ToolId.SIGN_ON_PDF,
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
                error.localizedMessage
                  ?: LocaleHelper.getLocalizedString(getApplication(), R.string.error_save_failed),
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
      toolId = ToolId.SIGN_ON_PDF,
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
      it.copy(
        errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_no_share_pdf_app),
      )
    }
  }

  fun reportOpenError() {
    _uiState.update {
      it.copy(
        errorMessage = LocaleHelper.getLocalizedString(getApplication(), R.string.error_no_open_app),
      )
    }
  }

  fun resetTask() {
    pagePreviewJob?.cancel()
    strokeRenderJob?.cancel()
    deleteCurrentTempFile()
    _uiState.value = SignPdfUiState()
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
    pagePreviewJob?.cancel()
    strokeRenderJob?.cancel()
    deleteCurrentTempFile()
  }
}
