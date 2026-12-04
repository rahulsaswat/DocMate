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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.pdf.PdfImageExportFormat
import com.example.pdf.PdfPageSelectionMode
import com.example.pdf.ProcessedPdfOutputFile
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun PdfToImageWorkspace(
  modifier: Modifier = Modifier,
  viewModel: PdfToImageViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val openPdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.onPdfSelected(uri)
      }
    }

  val saveSinglePngLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
      if (uri != null) {
        viewModel.saveSingleToUri(uri)
      }
    }

  val saveSingleJpgLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
      if (uri != null) {
        viewModel.saveSingleToUri(uri)
      }
    }

  val saveFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
      if (treeUri != null) {
        viewModel.saveAllToTreeUri(treeUri)
      }
    }

  val openPushTitle = stringResource(R.string.chooser_open_push_title)
  val shareTitle = stringResource(R.string.chooser_share_file_title)
  val currentResultKey =
    if (uiState.results.isEmpty()) null
    else "${uiState.results.size}:${uiState.results.first().tempFile.absolutePath}"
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
    modifier = modifier.fillMaxWidth().testTag("pdf_to_image_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.sourceInfo == null && !uiState.isLoadingSource) {
      PdfPickerPromptCard(
        title = stringResource(R.string.action_select_pdf),
        subtitle = stringResource(R.string.pdf_to_image_pick_subtitle),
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
            text = stringResource(R.string.label_render_pages),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SegmentedChoicePill(
              label = stringResource(R.string.mode_all_pages),
              selected = uiState.selectionMode == PdfPageSelectionMode.ALL_PAGES,
              onClick = { viewModel.onSelectionModeChanged(PdfPageSelectionMode.ALL_PAGES) },
              enabled = !uiState.isProcessing,
              modifier = Modifier.weight(1f).testTag("pdf_to_image_all_pages"),
            )
            SegmentedChoicePill(
              label = stringResource(R.string.mode_custom_pages),
              selected = uiState.selectionMode == PdfPageSelectionMode.CUSTOM_RANGE,
              onClick = { viewModel.onSelectionModeChanged(PdfPageSelectionMode.CUSTOM_RANGE) },
              enabled = !uiState.isProcessing,
              modifier = Modifier.weight(1f).testTag("pdf_to_image_custom_pages"),
            )
          }

          if (uiState.selectionMode == PdfPageSelectionMode.CUSTOM_RANGE) {
            OutlinedTextField(
              value = uiState.pageSelectionInput,
              onValueChange = viewModel::onPageSelectionInputChanged,
              label = { Text(stringResource(R.string.label_page_selection, source.pageCount)) },
              placeholder = { Text(stringResource(R.string.hint_page_selection)) },
              singleLine = true,
              enabled = !uiState.isProcessing,
              shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                  focusedLabelColor = MaterialTheme.colorScheme.primary,
                ),
              modifier = Modifier.fillMaxWidth().testTag("pdf_to_image_range_input"),
            )
          }

          Text(
            text = stringResource(R.string.label_output_image_format),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PdfImageExportFormat.entries.forEach { format ->
              SegmentedChoicePill(
                label = format.label,
                selected = uiState.outputFormat == format,
                onClick = { viewModel.onFormatSelected(format) },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("pdf_to_image_format_${format.extension}"),
              )
            }
          }

          Button(
            onClick = viewModel::renderImages,
            enabled = !uiState.isProcessing && !uiState.isSaving,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("convert_to_images_button"),
          ) {
            Text(
              text = stringResource(R.string.action_convert_to_images),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_rendering_pages))
    }

    uiState.errorMessage?.let { error ->
      ErrorBannerCard(message = error)
    }

    if (uiState.results.isNotEmpty()) {
      val singleResult = uiState.results.singleOrNull()
      val sharedMime = uiState.results.first().mimeType
      val onDownloadClick: () -> Unit = {
        if (singleResult != null) {
          val suggestedName = viewModel.buildSingleSuggestedSaveName()
          if (viewModel.getSingleSaveMimeType() == "image/jpeg") {
            saveSingleJpgLauncher.launch(suggestedName)
          } else {
            saveSinglePngLauncher.launch(suggestedName)
          }
        } else {
          saveFolderLauncher.launch(null)
        }
      }
      val onShareClick: () -> Unit = {
        val uris = viewModel.getAllShareUris()
        if (launchSingleOrMultipleShareChooser(context, uris, sharedMime, shareTitle)) {
          viewModel.markAllShared()
        } else {
          viewModel.reportShareError()
        }
      }
      val onShareItemClick: (ProcessedPdfOutputFile) -> Unit = { output ->
        val shareUri = viewModel.getShareUriFor(output)
        if (
          shareUri != null &&
            launchSingleOrMultipleShareChooser(context, listOf(shareUri), output.mimeType, shareTitle)
        ) {
          viewModel.markSharedFor(output)
        } else {
          viewModel.reportShareError()
        }
      }
      val onPushOpenItemClick: (ProcessedPdfOutputFile) -> Unit = { output ->
        val openUri = viewModel.getShareUriFor(output)
        if (
          openUri == null ||
            !launchFileOpenOrPushChooser(context, openUri, output.mimeType, openPushTitle)
        ) {
          viewModel.reportOpenError()
        }
      }
      val onPushOpenPrimaryClick: () -> Unit = {
        onPushOpenItemClick(uiState.results.first())
      }
      val onStartFreshClick: () -> Unit = {
        showCompletionSheet = false
        viewModel.resetTask()
      }

      PdfToImageResultCard(
        results = uiState.results,
        savedDisplayName = uiState.savedDisplayName,
        savedNotice = uiState.savedNotice,
        isSaving = uiState.isSaving,
        onDownloadClick = onDownloadClick,
        onShareClick = onShareClick,
        onPushOpenPrimaryClick = onPushOpenPrimaryClick,
        onShareItemClick = onShareItemClick,
        onPushOpenItemClick = onPushOpenItemClick,
        onStartFreshClick = onStartFreshClick,
      )

      if (showCompletionSheet) {
        DocuMateCompletionSheet(onDismissRequest = { showCompletionSheet = false }) {
          PdfToImageResultCard(
            results = uiState.results,
            savedDisplayName = uiState.savedDisplayName,
            savedNotice = uiState.savedNotice,
            isSaving = uiState.isSaving,
            onDownloadClick = onDownloadClick,
            onShareClick = onShareClick,
            onPushOpenPrimaryClick = onPushOpenPrimaryClick,
            onShareItemClick = onShareItemClick,
            onPushOpenItemClick = onPushOpenItemClick,
            onStartFreshClick = onStartFreshClick,
            useCardContainer = false,
            tagPrefix = "completion_sheet_",
          )
        }
      }
    }
  }
}
