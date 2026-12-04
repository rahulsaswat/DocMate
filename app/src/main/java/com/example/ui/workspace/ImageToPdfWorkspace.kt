package com.example.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.outlined.Image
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.pdf.PdfOrientationOption
import com.example.pdf.PdfPageSizeOption
import com.example.pdf.SelectedImageItem
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun ImageToPdfWorkspace(
  modifier: Modifier = Modifier,
  viewModel: ImageToPdfViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val pickImagesLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.onImagesAdded(uris)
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
    pickImagesLauncher.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("image_to_pdf_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.selectedImages.isEmpty() && !uiState.isLoadingImages) {
      ImagePickerPromptCard(
        subtitle = stringResource(R.string.image_to_pdf_pick_subtitle),
        onSelectImageClick = launchPicker,
      )
    }

    if (uiState.isLoadingImages) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_loading_files))
    }

    if (uiState.selectedImages.isNotEmpty()) {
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
              text = stringResource(R.string.label_selected_images_count, uiState.selectedImages.size),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedButton(
              onClick = launchPicker,
              enabled = !uiState.isProcessing && !uiState.isSaving && !uiState.isLoadingImages,
              shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
              border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.primary),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  contentColor = MaterialTheme.colorScheme.primary,
                ),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("add_more_images_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.action_add_images),
                modifier = Modifier.padding(start = 4.dp),
              )
            }
          }

          uiState.selectedImages.forEachIndexed { index, item ->
            SelectedImageOrderRow(
              index = index,
              totalCount = uiState.selectedImages.size,
              item = item,
              enabled = !uiState.isProcessing && !uiState.isSaving,
              onMoveUp = { viewModel.moveImage(index, index - 1) },
              onMoveDown = { viewModel.moveImage(index, index + 1) },
              onRemove = { viewModel.removeImage(index) },
            )
          }
        }
      }

      DocuMateHairlineCard(containerColor = MaterialTheme.colorScheme.surface) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = stringResource(R.string.label_page_size),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PdfPageSizeOption.entries.forEach { sizeOption ->
              val labelRes =
                when (sizeOption) {
                  PdfPageSizeOption.A4 -> R.string.page_size_a4
                  PdfPageSizeOption.LETTER -> R.string.page_size_letter
                  PdfPageSizeOption.FIT_IMAGE -> R.string.page_size_fit
                }
              SegmentedChoicePill(
                label = stringResource(labelRes),
                selected = uiState.pageSize == sizeOption,
                onClick = { viewModel.onPageSizeSelected(sizeOption) },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("page_size_${sizeOption.name.lowercase()}"),
              )
            }
          }

          if (uiState.pageSize != PdfPageSizeOption.FIT_IMAGE) {
            Text(
              text = stringResource(R.string.label_orientation),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              PdfOrientationOption.entries.forEach { orientationOption ->
                val labelRes =
                  when (orientationOption) {
                    PdfOrientationOption.PORTRAIT -> R.string.orientation_portrait
                    PdfOrientationOption.LANDSCAPE -> R.string.orientation_landscape
                  }
                SegmentedChoicePill(
                  label = stringResource(labelRes),
                  selected = uiState.orientation == orientationOption,
                  onClick = { viewModel.onOrientationSelected(orientationOption) },
                  enabled = !uiState.isProcessing,
                  modifier = Modifier.weight(1f).testTag("orientation_${orientationOption.name.lowercase()}"),
                )
              }
            }
          } else {
            Text(
              text = stringResource(R.string.label_fit_image_orientation_note),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Button(
            onClick = viewModel::createPdf,
            enabled = !uiState.isProcessing && !uiState.isSaving && !uiState.isLoadingImages,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("create_pdf_button"),
          ) {
            Text(
              text = stringResource(R.string.action_create_pdf),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_creating_pdf))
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
            outputFile = result,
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
    }
  }
}

@Composable
private fun SelectedImageOrderRow(
  index: Int,
  totalCount: Int,
  item: SelectedImageItem,
  enabled: Boolean,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onRemove: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("image_to_pdf_item_$index"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
      ) {
        if (item.thumbnail != null) {
          val imageBitmap = remember(item.thumbnail) { item.thumbnail.asImageBitmap() }
          Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp),
          )
        } else {
          Icon(
            imageVector = Icons.Outlined.Image,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
        }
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
          text = "${item.width} × ${item.height} px • ${item.metadata.formattedSize}",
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
