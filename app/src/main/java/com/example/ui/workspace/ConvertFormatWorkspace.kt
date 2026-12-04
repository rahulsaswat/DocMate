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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.example.image.ImageOutputFormat
import com.example.image.ImageProcessor
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun ConvertFormatWorkspace(
  modifier: Modifier = Modifier,
  viewModel: ConvertFormatViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val openImageLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.onImageSelected(uri)
      }
    }

  val saveDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/*")) { uri ->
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
    openImageLauncher.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("convert_format_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.sourceInfo == null && !uiState.isLoadingSource) {
      ImagePickerPromptCard(
        subtitle = stringResource(R.string.convert_pick_subtitle),
        onSelectImageClick = launchPicker,
      )
    }

    if (uiState.isLoadingSource) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_loading_image))
    }

    uiState.sourceInfo?.let { source ->
      SourceImagePreviewCard(
        sourceInfo = source,
        onChangeImageClick = launchPicker,
        enabled = !uiState.isProcessing && !uiState.isSaving,
      )

      DocuMateHairlineCard(containerColor = MaterialTheme.colorScheme.surface) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          uiState.sourceFormat?.let { detected ->
            Text(
              text = stringResource(R.string.label_source_format, detected.label),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("convert_source_format_label"),
            )
          }

          Text(
            text = stringResource(R.string.label_target_format),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ImageOutputFormat.entries.forEach { format ->
              SegmentedChoicePill(
                label = format.label,
                selected = uiState.targetFormat == format,
                onClick = { viewModel.onTargetFormatSelected(format) },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("convert_target_${format.name.lowercase()}"),
              )
            }
          }

          if (uiState.targetFormat.supportsQuality) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = stringResource(R.string.label_conversion_quality, uiState.quality),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Slider(
                value = uiState.quality.toFloat(),
                onValueChange = viewModel::onQualityChanged,
                valueRange = ImageProcessor.MIN_JPEG_QUALITY.toFloat()..100f,
                enabled = !uiState.isProcessing,
                colors =
                  SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer,
                  ),
                modifier = Modifier.testTag("convert_quality_slider"),
              )
            }
          } else {
            Text(
              text = stringResource(R.string.label_png_lossless_note),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Button(
            onClick = viewModel::convert,
            enabled = !uiState.isProcessing && !uiState.isSaving,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier =
              Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("convert_action_button"),
          ) {
            Text(
              text = stringResource(R.string.action_convert_image),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_converting))
    }

    uiState.errorMessage?.let { error ->
      ErrorBannerCard(message = error)
    }

    val sourceInfo = uiState.sourceInfo
    val result = uiState.result
    if (sourceInfo != null && result != null) {
      val formatLabel = "${stringResource(R.string.label_converted_size)} (${result.outputExtension.uppercase()})"
      val outputFileName = uiState.savedDisplayName ?: viewModel.buildSuggestedSaveName()
      val onDownloadClick: () -> Unit = {
        saveDocumentLauncher.launch(viewModel.buildSuggestedSaveName())
      }
      val onShareClick: () -> Unit = {
        val shareUri = viewModel.getShareUri()
        if (shareUri != null && launchImageShareChooser(context, shareUri, result.mimeType, shareTitle)) {
          viewModel.markShared()
        } else {
          viewModel.reportShareError()
        }
      }
      val onPushOpenClick: () -> Unit = {
        val openUri = viewModel.getShareUri()
        if (openUri == null || !launchFileOpenOrPushChooser(context, openUri, result.mimeType, openPushTitle)) {
          viewModel.reportOpenError()
        }
      }
      val onStartFreshClick: () -> Unit = {
        showCompletionSheet = false
        viewModel.resetTask()
      }

      ProcessedImageResultCard(
        sourceInfo = sourceInfo,
        result = result,
        outputFileName = outputFileName,
        afterSizeLabel = formatLabel,
        afterDimensionsLabel = stringResource(R.string.label_original_dimensions),
        savedNotice = uiState.savedNotice,
        isSaving = uiState.isSaving,
        onSaveClick = onDownloadClick,
        onShareClick = onShareClick,
        onPushOpenClick = onPushOpenClick,
        onStartFreshClick = onStartFreshClick,
      )

      if (showCompletionSheet) {
        DocuMateCompletionSheet(onDismissRequest = { showCompletionSheet = false }) {
          ProcessedImageResultCard(
            sourceInfo = sourceInfo,
            result = result,
            outputFileName = outputFileName,
            afterSizeLabel = formatLabel,
            afterDimensionsLabel = stringResource(R.string.label_original_dimensions),
            savedNotice = uiState.savedNotice,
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
