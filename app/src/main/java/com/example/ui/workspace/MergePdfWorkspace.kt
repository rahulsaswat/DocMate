package com.example.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.pdf.PdfSourceInfo
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun MergePdfWorkspace(
  modifier: Modifier = Modifier,
  viewModel: MergePdfViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val pickPdfsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.onPdfsAdded(uris)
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
    pickPdfsLauncher.launch(arrayOf("application/pdf"))
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("merge_pdf_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.selectedPdfs.isEmpty() && !uiState.isLoadingFiles) {
      PdfPickerPromptCard(
        title = stringResource(R.string.action_select_pdfs),
        subtitle = stringResource(R.string.merge_pdf_pick_subtitle),
        buttonLabel = stringResource(R.string.action_select_pdfs),
        onSelectClick = launchPicker,
      )
    }

    if (uiState.isLoadingFiles) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_loading_files))
    }

    if (uiState.selectedPdfs.isNotEmpty()) {
      DocuMateHairlineCard(containerColor = MaterialTheme.colorScheme.surface) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.label_selected_pdfs_count, uiState.selectedPdfs.size),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedButton(
              onClick = launchPicker,
              enabled = !uiState.isProcessing && !uiState.isSaving && !uiState.isLoadingFiles,
              shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
              border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.primary),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  contentColor = MaterialTheme.colorScheme.primary,
                ),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("add_more_pdfs_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.action_add_pdfs),
                modifier = Modifier.padding(start = 4.dp),
              )
            }
          }

          uiState.selectedPdfs.forEachIndexed { index, pdfInfo ->
            SelectedPdfOrderRow(
              index = index,
              totalCount = uiState.selectedPdfs.size,
              item = pdfInfo,
              enabled = !uiState.isProcessing && !uiState.isSaving,
              onMoveUp = { viewModel.movePdf(index, index - 1) },
              onMoveDown = { viewModel.movePdf(index, index + 1) },
              onRemove = { viewModel.removePdf(index) },
            )
          }

          if (uiState.selectedPdfs.size < 2) {
            Text(
              text = stringResource(R.string.error_merge_minimum_two),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Button(
            onClick = viewModel::mergePdfs,
            enabled =
              uiState.selectedPdfs.size >= 2 &&
                !uiState.isProcessing &&
                !uiState.isSaving &&
                !uiState.isLoadingFiles,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("merge_pdfs_button"),
          ) {
            Text(
              text = stringResource(R.string.action_merge_pdfs),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_merging_pdfs))
    }

    uiState.errorMessage?.let { error ->
      ErrorBannerCard(message = error)
    }

    uiState.result?.let { result ->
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
        primarySizeLabel = stringResource(R.string.label_merged_pdf_size),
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
            outputFile = result,
            primarySizeLabel = stringResource(R.string.label_merged_pdf_size),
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
    }
  }
}

@Composable
private fun SelectedPdfOrderRow(
  index: Int,
  totalCount: Int,
  item: PdfSourceInfo,
  enabled: Boolean,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onRemove: () -> Unit,
) {
  val pageText =
    if (item.pageCount == 1) {
      stringResource(R.string.label_single_page)
    } else {
      stringResource(R.string.label_page_count_format, item.pageCount)
    }

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("merge_pdf_item_$index"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.PictureAsPdf,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${index + 1}. ${item.metadata.displayName}",
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "$pageText • ${item.metadata.formattedSize}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onMoveUp,
          enabled = enabled && index > 0,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.ArrowUpward,
            contentDescription = stringResource(R.string.cd_move_up),
          )
        }
        IconButton(
          onClick = onMoveDown,
          enabled = enabled && index < totalCount - 1,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.ArrowDownward,
            contentDescription = stringResource(R.string.cd_move_down),
          )
        }
        IconButton(
          onClick = onRemove,
          enabled = enabled,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.cd_remove_item),
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}
