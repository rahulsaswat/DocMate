package com.example.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.pdf.PdfCompressionLevel
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun CompressPdfWorkspace(
  modifier: Modifier = Modifier,
  viewModel: CompressPdfViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val openPdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.onPdfSelected(uri)
      }
    }

  val saveDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      if (uri != null) {
        viewModel.saveToUri(uri)
      }
    }

  val openPushTitle = stringResource(R.string.chooser_open_push_title)
  val shareTitle = stringResource(R.string.chooser_share_file_title)
  val currentResultKey = uiState.result?.tempFile?.absolutePath
  var lastPromptedResultKey by rememberSaveable { mutableStateOf<String?>(null) }
  var showCompletionSheet by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(currentResultKey) {
    if (currentResultKey == null) {
      showCompletionSheet = false
      lastPromptedResultKey = null
    } else if (currentResultKey != lastPromptedResultKey) {
      lastPromptedResultKey = currentResultKey
      showCompletionSheet = true
    }
  }

  val launchPicker: () -> Unit = {
    openPdfLauncher.launch(arrayOf("application/pdf"))
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("compress_pdf_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.sourceInfo == null && !uiState.isLoadingSource) {
      PdfPickerPromptCard(
        title = stringResource(R.string.action_select_pdf),
        subtitle = stringResource(R.string.compress_pdf_pick_subtitle),
        buttonLabel = stringResource(R.string.action_select_pdf),
        onSelectClick = launchPicker,
      )
    }

    if (uiState.isLoadingSource) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_loading_pdf))
    }

    uiState.sourceInfo?.let { source ->
      PdfSourceSummaryCard(
        sourceInfo = source,
        onChangePdfClick = launchPicker,
        enabled = !uiState.isProcessing && !uiState.isSaving,
      )

      DocuMateHairlineCard(containerColor = MaterialTheme.colorScheme.surface) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = stringResource(R.string.label_pdf_compression_level),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PdfCompressionLevel.entries.forEach { level ->
              val labelRes =
                when (level) {
                  PdfCompressionLevel.LOW -> R.string.preset_low
                  PdfCompressionLevel.MEDIUM -> R.string.preset_medium
                  PdfCompressionLevel.HIGH -> R.string.preset_high
                }
              SegmentedChoicePill(
                label = stringResource(labelRes),
                selected = uiState.level == level,
                onClick = { viewModel.onCompressionLevelSelected(level) },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("compress_pdf_level_${level.name.lowercase()}"),
              )
            }
          }

          val hintRes =
            when (uiState.level) {
              PdfCompressionLevel.LOW -> R.string.compress_pdf_low_hint
              PdfCompressionLevel.MEDIUM -> R.string.compress_pdf_medium_hint
              PdfCompressionLevel.HIGH -> R.string.compress_pdf_high_hint
            }
          Text(
            text = stringResource(hintRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Button(
            onClick = viewModel::compressPdf,
            enabled = !uiState.isProcessing && !uiState.isSaving,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("compress_pdf_button"),
          ) {
            Text(
              text = stringResource(R.string.action_compress_pdf),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_compressing_pdf))
    }

    uiState.errorMessage?.let { error ->
      ErrorBannerCard(message = error)
    }

    val sourceInfo = uiState.sourceInfo
    val result = uiState.result
    if (sourceInfo != null && result != null) {
      val origBytes = sourceInfo.metadata.sizeBytes
      val statusNote =
        if (origBytes != null && result.sizeBytes >= origBytes) {
          stringResource(R.string.label_pdf_already_optimized_note)
        } else {
          null
        }
      val displayFileName = uiState.savedDisplayName ?: result.displayName
      val onDownloadClick: () -> Unit = {
        saveDocumentLauncher.launch(viewModel.buildSuggestedSaveName())
      }
      val onShareClick: () -> Unit = {
        val shareUri = viewModel.getShareUri()
        if (
          shareUri != null &&
            launchSingleOrMultipleShareChooser(context, listOf(shareUri), result.mimeType, shareTitle)
        ) {
          viewModel.markShared()
        } else {
          viewModel.reportShareError()
        }
      }
      val onPushOpenClick: () -> Unit = {
        val openUri = viewModel.getShareUri()
        if (
          openUri == null ||
            !launchFileOpenOrPushChooser(context, openUri, result.mimeType, openPushTitle)
        ) {
          viewModel.reportOpenError()
        }
      }
      val onStartFreshClick: () -> Unit = {
        showCompletionSheet = false
        viewModel.resetTask()
      }

      SinglePdfResultCard(
        outputFile = result,
        primarySizeLabel = stringResource(R.string.label_compressed_pdf_size),
        originalSizeFormatted = sourceInfo.metadata.formattedSize,
        savedNotice = uiState.savedNotice,
        statusNote = statusNote,
        displayFileName = displayFileName,
        isSaving = uiState.isSaving,
        onSaveClick = onDownloadClick,
        onShareClick = onShareClick,
        onPushOpenClick = onPushOpenClick,
        onStartFreshClick = onStartFreshClick,
      )

      if (showCompletionSheet) {
        DocuMateCompletionSheet(onDismissRequest = { showCompletionSheet = false }) {
          SinglePdfResultCard(
            outputFile = result,
            primarySizeLabel = stringResource(R.string.label_compressed_pdf_size),
            originalSizeFormatted = sourceInfo.metadata.formattedSize,
            savedNotice = uiState.savedNotice,
            statusNote = statusNote,
            displayFileName = displayFileName,
            isSaving = uiState.isSaving,
            onSaveClick = onDownloadClick,
            onShareClick = onShareClick,
            onPushOpenClick = onPushOpenClick,
            onStartFreshClick = onStartFreshClick,
            useCardContainer = false,
            tagPrefix = "completion_sheet_",
          )
        }
      }
    }
  }
}
