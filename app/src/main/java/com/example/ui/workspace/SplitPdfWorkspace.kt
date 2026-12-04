package com.example.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.pdf.ProcessedPdfOutputFile
import com.example.pdf.SplitMode
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun SplitPdfWorkspace(
  modifier: Modifier = Modifier,
  viewModel: SplitPdfViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val openPdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.onPdfSelected(uri)
      }
    }

  val saveSingleLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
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
    modifier = modifier.fillMaxWidth().testTag("split_pdf_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.sourceInfo == null && !uiState.isLoadingSource) {
      PdfPickerPromptCard(
        title = stringResource(R.string.action_select_pdf),
        subtitle = stringResource(R.string.split_pdf_pick_subtitle),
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
            text = stringResource(R.string.label_split_mode),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SegmentedChoicePill(
              label = stringResource(R.string.split_mode_extract),
              selected = uiState.mode == SplitMode.EXTRACT_SINGLE_PDF,
              onClick = { viewModel.onModeSelected(SplitMode.EXTRACT_SINGLE_PDF) },
              enabled = !uiState.isProcessing,
              modifier = Modifier.weight(1f).testTag("split_mode_extract"),
            )
            SegmentedChoicePill(
              label = stringResource(R.string.split_mode_separate),
              selected = uiState.mode == SplitMode.SPLIT_SEPARATE_FILES,
              onClick = { viewModel.onModeSelected(SplitMode.SPLIT_SEPARATE_FILES) },
              enabled = !uiState.isProcessing,
              modifier = Modifier.weight(1f).testTag("split_mode_separate"),
            )
          }

          if (uiState.mode == SplitMode.EXTRACT_SINGLE_PDF) {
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
              modifier = Modifier.fillMaxWidth().testTag("split_page_range_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SegmentedChoicePill(
                label = stringResource(R.string.action_select_all),
                selected = false,
                onClick = { viewModel.applyQuickPagePreset("ALL") },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("split_preset_all"),
              )
              SegmentedChoicePill(
                label = stringResource(R.string.action_select_odd),
                selected = false,
                onClick = { viewModel.applyQuickPagePreset("ODD") },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("split_preset_odd"),
              )
              SegmentedChoicePill(
                label = stringResource(R.string.action_select_even),
                selected = false,
                onClick = { viewModel.applyQuickPagePreset("EVEN") },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("split_preset_even"),
              )
            }
          } else {
            OutlinedTextField(
              value = uiState.pagesPerFileInput,
              onValueChange = viewModel::onPagesPerFileInputChanged,
              label = { Text(stringResource(R.string.label_pages_per_file)) },
              placeholder = { Text(stringResource(R.string.hint_pages_per_file)) },
              singleLine = true,
              enabled = !uiState.isProcessing,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                  focusedLabelColor = MaterialTheme.colorScheme.primary,
                ),
              modifier = Modifier.fillMaxWidth().testTag("split_pages_per_file_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(1, 2, 5).filter { it <= source.pageCount || it == 1 }.forEach { chunk ->
                val chunkLabel =
                  if (chunk == 1) {
                    stringResource(R.string.split_chunk_single_page)
                  } else {
                    stringResource(R.string.split_chunk_multi_pages, chunk)
                  }
                SegmentedChoicePill(
                  label = chunkLabel,
                  selected = uiState.pagesPerFileInput == chunk.toString(),
                  onClick = { viewModel.onPagesPerFilePresetSelected(chunk) },
                  enabled = !uiState.isProcessing,
                  modifier = Modifier.weight(1f).testTag("split_chunk_$chunk"),
                )
              }
            }
          }

          Button(
            onClick = viewModel::splitPdf,
            enabled = !uiState.isProcessing && !uiState.isSaving,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("split_pdf_button"),
          ) {
            Text(
              text = stringResource(R.string.action_split_pdf),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_splitting_pdf))
    }

    uiState.errorMessage?.let { error ->
      ErrorBannerCard(message = error)
    }

    val onStartFreshClick: () -> Unit = {
      showCompletionSheet = false
      viewModel.resetTask()
    }

    if (uiState.results.size == 1) {
      val single = uiState.results.first()
      val displayFileName = uiState.savedDisplayName ?: single.displayName
      val onDownloadClick: () -> Unit = {
        saveSingleLauncher.launch(viewModel.buildSingleSuggestedSaveName())
      }
      val onShareClick: () -> Unit = {
        val uris = viewModel.getAllShareUris()
        if (launchSingleOrMultipleShareChooser(context, uris, single.mimeType, shareTitle)) {
          viewModel.markAllShared()
        } else {
          viewModel.reportShareError()
        }
      }
      val onPushOpenClick: () -> Unit = {
        val openUri = viewModel.getShareUriFor(single)
        if (openUri == null || !launchFileOpenOrPushChooser(context, openUri, single.mimeType, openPushTitle)) {
          viewModel.reportOpenError()
        }
      }

      SinglePdfResultCard(
        outputFile = single,
        primarySizeLabel = stringResource(R.string.label_output_size),
        originalSizeFormatted = null,
        savedNotice = uiState.savedNotice,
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
            outputFile = single,
            primarySizeLabel = stringResource(R.string.label_output_size),
            originalSizeFormatted = null,
            savedNotice = uiState.savedNotice,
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
    } else if (uiState.results.size > 1) {
      val onDownloadAllClick: () -> Unit = { saveFolderLauncher.launch(null) }
      val onShareAllClick: () -> Unit = {
        val uris = viewModel.getAllShareUris()
        if (launchSingleOrMultipleShareChooser(context, uris, "application/pdf", shareTitle)) {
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
      val onPushOpenFirstClick: () -> Unit = {
        onPushOpenItemClick(uiState.results.first())
      }

      SplitMultiResultCard(
        results = uiState.results,
        savedNotice = uiState.savedNotice,
        isSaving = uiState.isSaving,
        onSaveAllClick = onDownloadAllClick,
        onShareAllClick = onShareAllClick,
        onPushOpenFirstClick = onPushOpenFirstClick,
        onShareItemClick = onShareItemClick,
        onPushOpenItemClick = onPushOpenItemClick,
        onStartFreshClick = onStartFreshClick,
      )

      if (showCompletionSheet) {
        DocuMateCompletionSheet(onDismissRequest = { showCompletionSheet = false }) {
          SplitMultiResultCard(
            results = uiState.results,
            savedNotice = uiState.savedNotice,
            isSaving = uiState.isSaving,
            onSaveAllClick = onDownloadAllClick,
            onShareAllClick = onShareAllClick,
            onPushOpenFirstClick = onPushOpenFirstClick,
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
