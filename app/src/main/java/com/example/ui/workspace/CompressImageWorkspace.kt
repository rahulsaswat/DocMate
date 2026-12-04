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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.image.CompressionMode
import com.example.image.ImageProcessor
import com.example.image.QualityPreset
import com.example.image.SizeUnit
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun CompressImageWorkspace(
  modifier: Modifier = Modifier,
  viewModel: CompressImageViewModel = viewModel(),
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
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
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
    openImageLauncher.launch(arrayOf("image/jpeg", "image/png"))
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("compress_image_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.sourceInfo == null && !uiState.isLoadingSource) {
      ImagePickerPromptCard(
        subtitle = stringResource(R.string.compress_pick_subtitle),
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
          Text(
            text = stringResource(R.string.label_compression_mode),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SegmentedChoicePill(
              label = stringResource(R.string.mode_quality),
              selected = uiState.mode == CompressionMode.QUALITY,
              onClick = { viewModel.onModeSelected(CompressionMode.QUALITY) },
              enabled = !uiState.isProcessing,
              modifier = Modifier.weight(1f).testTag("compress_mode_quality"),
            )
            SegmentedChoicePill(
              label = stringResource(R.string.mode_target_size),
              selected = uiState.mode == CompressionMode.TARGET_SIZE,
              onClick = { viewModel.onModeSelected(CompressionMode.TARGET_SIZE) },
              enabled = !uiState.isProcessing,
              modifier = Modifier.weight(1f).testTag("compress_mode_target"),
            )
          }

          if (uiState.mode == CompressionMode.QUALITY) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              QualityPreset.entries.forEach { preset ->
                val labelRes =
                  when (preset) {
                    QualityPreset.LOW -> R.string.preset_low
                    QualityPreset.MEDIUM -> R.string.preset_medium
                    QualityPreset.HIGH -> R.string.preset_high
                  }
                SegmentedChoicePill(
                  label = stringResource(labelRes),
                  selected = uiState.qualityValue == preset.quality,
                  onClick = { viewModel.onQualityPresetSelected(preset) },
                  enabled = !uiState.isProcessing,
                  modifier = Modifier.weight(1f).testTag("quality_preset_${preset.name.lowercase()}"),
                )
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = stringResource(R.string.label_fine_quality, uiState.qualityValue),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Slider(
                value = uiState.qualityValue.toFloat(),
                onValueChange = viewModel::onQualitySliderChanged,
                valueRange = ImageProcessor.MIN_JPEG_QUALITY.toFloat()..ImageProcessor.MAX_JPEG_QUALITY.toFloat(),
                enabled = !uiState.isProcessing,
                colors =
                  SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer,
                  ),
                modifier = Modifier.testTag("quality_slider"),
              )
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = uiState.targetSizeInput,
                onValueChange = viewModel::onTargetSizeInputChanged,
                label = { Text(stringResource(R.string.label_target_size_input)) },
                placeholder = { Text(stringResource(R.string.hint_target_size)) },
                singleLine = true,
                enabled = !uiState.isProcessing,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                  ),
                modifier = Modifier.weight(1f).testTag("target_size_input"),
              )

              Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                SizeUnit.entries.forEach { unit ->
                  SegmentedChoicePill(
                    label = unit.label,
                    selected = uiState.targetSizeUnit == unit,
                    onClick = { viewModel.onTargetSizeUnitSelected(unit) },
                    enabled = !uiState.isProcessing,
                    modifier = Modifier.testTag("size_unit_${unit.label.lowercase()}"),
                  )
                }
              }
            }
          }

          Button(
            onClick = viewModel::compress,
            enabled = !uiState.isProcessing && !uiState.isSaving,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier =
              Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("compress_action_button"),
          ) {
            Text(
              text = stringResource(R.string.action_compress_image),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_compressing))
    }

    uiState.errorMessage?.let { error ->
      ErrorBannerCard(message = error)
    }

    val sourceInfo = uiState.sourceInfo
    val result = uiState.result
    if (sourceInfo != null && result != null) {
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
        afterSizeLabel = stringResource(R.string.label_compressed_size),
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
            afterSizeLabel = stringResource(R.string.label_compressed_size),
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
