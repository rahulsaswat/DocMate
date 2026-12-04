package com.example.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.image.PassportFramingMode
import com.example.image.PassportPresets
import com.example.image.SizeUnit
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PassportPhotoWorkspace(
  modifier: Modifier = Modifier,
  viewModel: PassportPhotoViewModel = viewModel(),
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
    openImageLauncher.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("passport_photo_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    // Non-intrusive specification notice
    DocuMateHairlineCard(
      containerColor = MaterialTheme.colorScheme.surfaceVariant,
      modifier = Modifier.testTag("passport_spec_notice_card"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Icon(
          imageVector = Icons.Outlined.Info,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp).padding(top = 2.dp),
        )
        Text(
          text = stringResource(R.string.passport_spec_notice),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (uiState.sourceInfo == null && !uiState.isLoadingSource) {
      ImagePickerPromptCard(
        subtitle = stringResource(R.string.passport_pick_subtitle),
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
            text = stringResource(R.string.label_passport_presets),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PassportPresets.common.forEach { preset ->
              SegmentedChoicePill(
                label = stringResource(preset.labelRes),
                selected = uiState.selectedPresetId == preset.id,
                onClick = { viewModel.onPresetSelected(preset) },
                enabled = !uiState.isProcessing,
                modifier = Modifier.testTag("passport_preset_${preset.id}"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedTextField(
              value = uiState.widthInput,
              onValueChange = viewModel::onWidthChanged,
              label = { Text(stringResource(R.string.label_width_px)) },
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
              modifier = Modifier.weight(1f).testTag("passport_width_input"),
            )

            OutlinedTextField(
              value = uiState.heightInput,
              onValueChange = viewModel::onHeightChanged,
              label = { Text(stringResource(R.string.label_height_px)) },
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
              modifier = Modifier.weight(1f).testTag("passport_height_input"),
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = stringResource(R.string.label_framing_mode),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SegmentedChoicePill(
                label = stringResource(R.string.framing_center_crop),
                selected = uiState.framingMode == PassportFramingMode.CENTER_CROP,
                onClick = { viewModel.onFramingModeSelected(PassportFramingMode.CENTER_CROP) },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("framing_center_crop"),
              )
              SegmentedChoicePill(
                label = stringResource(R.string.framing_fit_white),
                selected = uiState.framingMode == PassportFramingMode.FIT_WHITE,
                onClick = { viewModel.onFramingModeSelected(PassportFramingMode.FIT_WHITE) },
                enabled = !uiState.isProcessing,
                modifier = Modifier.weight(1f).testTag("framing_fit_white"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.label_limit_file_size),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )

            Switch(
              checked = uiState.limitFileSize,
              onCheckedChange = viewModel::onLimitFileSizeToggled,
              enabled = !uiState.isProcessing,
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                  checkedTrackColor = MaterialTheme.colorScheme.primary,
                  uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
              modifier = Modifier.testTag("passport_limit_size_switch"),
            )
          }

          if (uiState.limitFileSize) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = uiState.targetSizeInput,
                onValueChange = viewModel::onTargetSizeChanged,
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
                modifier = Modifier.weight(1f).testTag("passport_target_size_input"),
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
                    modifier = Modifier.testTag("passport_size_unit_${unit.label.lowercase()}"),
                  )
                }
              }
            }
          }

          Button(
            onClick = viewModel::process,
            enabled = !uiState.isProcessing && !uiState.isSaving,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier =
              Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("passport_action_button"),
          ) {
            Text(
              text = stringResource(R.string.action_prepare_passport),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_preparing_passport))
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
        afterSizeLabel = stringResource(R.string.label_output_size),
        afterDimensionsLabel = stringResource(R.string.label_new_dimensions),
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
            afterSizeLabel = stringResource(R.string.label_output_size),
            afterDimensionsLabel = stringResource(R.string.label_new_dimensions),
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
