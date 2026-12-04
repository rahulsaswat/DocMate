package com.example.ui.workspace

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.image.ImageSourceInfo
import com.example.image.ProcessedImageResult
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun ImagePickerPromptCard(
  subtitle: String,
  onSelectImageClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surfaceVariant,
    modifier = modifier.testTag("image_picker_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.AddPhotoAlternate,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
      }

      Text(
        text = stringResource(R.string.action_select_image),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Button(
        onClick = onSelectImageClick,
        shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("select_image_button"),
      ) {
        Text(
          text = stringResource(R.string.action_select_image),
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
  }
}

@Composable
fun SourceImagePreviewCard(
  sourceInfo: ImageSourceInfo,
  onChangeImageClick: () -> Unit,
  enabled: Boolean,
  modifier: Modifier = Modifier,
) {
  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = modifier.testTag("source_preview_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = sourceInfo.metadata.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${sourceInfo.width} × ${sourceInfo.height} px • ${sourceInfo.metadata.formattedSize}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        TextButton(
          onClick = onChangeImageClick,
          enabled = enabled,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("change_image_button"),
        ) {
          Text(
            text = stringResource(R.string.action_change_image),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      sourceInfo.previewBitmap?.let { bitmap ->
        PreviewBitmapBox(
          bitmap = bitmap,
          contentDescription = stringResource(R.string.cd_selected_image_preview),
        )
      }
    }
  }
}

@Composable
fun PreviewBitmapBox(
  bitmap: Bitmap,
  contentDescription: String,
  modifier: Modifier = Modifier,
) {
  val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = 120.dp, max = 210.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    contentAlignment = Alignment.Center,
  ) {
    Image(
      bitmap = imageBitmap,
      contentDescription = contentDescription,
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxWidth().heightIn(max = 210.dp).padding(8.dp),
    )
  }
}

@Composable
fun ProcessingIndicatorCard(
  message: String,
  modifier: Modifier = Modifier,
) {
  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surfaceVariant,
    modifier = modifier.testTag("processing_indicator_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CircularProgressIndicator(
        color = MaterialTheme.colorScheme.primary,
        strokeWidth = 3.dp,
        modifier = Modifier.size(24.dp),
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
fun ErrorBannerCard(
  message: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth().testTag("workspace_error_card"),
    shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
    color = MaterialTheme.colorScheme.primaryContainer,
    border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.primary),
  ) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onPrimaryContainer,
      modifier = Modifier.padding(14.dp),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocuMateCompletionSheet(
  onDismissRequest: () -> Unit,
  title: String = stringResource(R.string.completion_sheet_title),
  content: @Composable () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    modifier = Modifier.testTag("completion_sheet"),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 16.dp)
          .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Outlined.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        IconButton(
          onClick = onDismissRequest,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("completion_sheet_close_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.action_close),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(
        thickness = DocuMateTokens.BorderWidth,
        color = MaterialTheme.colorScheme.outlineVariant,
      )

      content()
    }
  }
}

@Composable
fun DownloadStatusBanner(
  isSaving: Boolean,
  isMultiple: Boolean,
  savedNotice: String?,
  modifier: Modifier = Modifier,
  tagPrefix: String = "",
) {
  when {
    isSaving -> {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth().testTag("${tagPrefix}downloading_sign_banner"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.primary,
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text =
                  stringResource(
                    if (isMultiple) R.string.status_downloading_all_outputs
                    else R.string.status_downloading_output,
                  ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = stringResource(R.string.status_downloading_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
          LinearProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
          )
        }
      }
    }

    savedNotice != null -> {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth().testTag("${tagPrefix}saved_notice_banner"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.status_downloaded_title),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = savedNotice,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
      }
    }
  }
}

@Composable
fun CompletionActionButtons(
  isSaving: Boolean,
  isDownloaded: Boolean,
  downloadLabel: String,
  shareLabel: String,
  onDownloadClick: () -> Unit,
  onShareClick: () -> Unit,
  onPushOpenClick: () -> Unit,
  onStartFreshClick: () -> Unit,
  modifier: Modifier = Modifier,
  tagPrefix: String = "",
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (isDownloaded) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onPushOpenClick,
          enabled = !isSaving,
          shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier =
            Modifier.weight(1f).minimumInteractiveComponentSize().testTag("${tagPrefix}push_open_output_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.action_push_open),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = 6.dp),
          )
        }

        OutlinedButton(
          onClick = onShareClick,
          enabled = !isSaving,
          shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
          border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.primary),
          colors =
            ButtonDefaults.outlinedButtonColors(
              contentColor = MaterialTheme.colorScheme.primary,
            ),
          modifier =
            Modifier.weight(1f).minimumInteractiveComponentSize().testTag("${tagPrefix}share_output_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Share,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = shareLabel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = 6.dp),
          )
        }
      }

      OutlinedButton(
        onClick = onStartFreshClick,
        enabled = !isSaving,
        shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
        border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
        colors =
          ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
          ),
        modifier =
          Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("${tagPrefix}start_fresh_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Refresh,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = stringResource(R.string.action_start_fresh),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(start = 6.dp),
        )
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onDownloadClick,
          enabled = !isSaving,
          shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier =
            Modifier.weight(1f).minimumInteractiveComponentSize().testTag("${tagPrefix}save_output_button"),
        ) {
          if (isSaving) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
          } else {
            Icon(
              imageVector = Icons.Outlined.Download,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
          Text(
            text = downloadLabel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = 6.dp),
          )
        }

        OutlinedButton(
          onClick = onShareClick,
          enabled = !isSaving,
          shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
          border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.primary),
          colors =
            ButtonDefaults.outlinedButtonColors(
              contentColor = MaterialTheme.colorScheme.primary,
            ),
          modifier =
            Modifier.weight(1f).minimumInteractiveComponentSize().testTag("${tagPrefix}share_output_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Share,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = shareLabel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = 6.dp),
          )
        }
      }

      TextButton(
        onClick = onStartFreshClick,
        enabled = !isSaving,
        modifier =
          Modifier.align(Alignment.CenterHorizontally)
            .minimumInteractiveComponentSize()
            .testTag("${tagPrefix}start_fresh_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Refresh,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = stringResource(R.string.action_start_fresh),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(start = 6.dp),
        )
      }
    }
  }
}

@Composable
fun ProcessedImageResultCard(
  sourceInfo: ImageSourceInfo,
  result: ProcessedImageResult,
  outputFileName: String,
  afterSizeLabel: String,
  afterDimensionsLabel: String?,
  savedNotice: String?,
  isSaving: Boolean,
  onSaveClick: () -> Unit,
  onShareClick: () -> Unit,
  onPushOpenClick: () -> Unit,
  onStartFreshClick: () -> Unit,
  modifier: Modifier = Modifier,
  useCardContainer: Boolean = true,
  tagPrefix: String = "",
) {
  val body: @Composable () -> Unit = {
    Column(
      modifier = Modifier.fillMaxWidth().let { if (useCardContainer) it.padding(16.dp) else it },
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(38.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Outlined.Image,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = outputFileName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("${tagPrefix}result_file_name"),
          )
          Text(
            text = "${result.outputExtension.uppercase()} • ${result.width} × ${result.height} px",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (savedNotice == null && !isSaving) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = stringResource(R.string.status_ready_to_download),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      result.previewBitmap?.let { preview ->
        PreviewBitmapBox(
          bitmap = preview,
          contentDescription = stringResource(R.string.cd_output_image_preview),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.label_original_size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = sourceInfo.metadata.formattedSize,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("${tagPrefix}result_before_size"),
          )
        }

        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = afterSizeLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = result.formattedSize,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("${tagPrefix}result_after_size"),
          )
        }
      }

      if (afterDimensionsLabel != null) {
        HorizontalDivider(
          thickness = DocuMateTokens.BorderWidth,
          color = MaterialTheme.colorScheme.outlineVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = afterDimensionsLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "${result.width} × ${result.height} px",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("${tagPrefix}result_dimensions"),
          )
        }
      }

      DownloadStatusBanner(
        isSaving = isSaving,
        isMultiple = false,
        savedNotice = savedNotice,
        tagPrefix = tagPrefix,
      )

      CompletionActionButtons(
        isSaving = isSaving,
        isDownloaded = savedNotice != null,
        downloadLabel = stringResource(R.string.action_download),
        shareLabel = stringResource(R.string.action_share),
        onDownloadClick = onSaveClick,
        onShareClick = onShareClick,
        onPushOpenClick = onPushOpenClick,
        onStartFreshClick = onStartFreshClick,
        tagPrefix = tagPrefix,
      )
    }
  }

  if (useCardContainer) {
    DocuMateHairlineCard(
      containerColor = MaterialTheme.colorScheme.surface,
      modifier = modifier.testTag("${tagPrefix}processed_result_card"),
    ) {
      body()
    }
  } else {
    Box(modifier = modifier.fillMaxWidth().testTag("${tagPrefix}processed_result_card")) {
      body()
    }
  }
}

@Composable
fun SegmentedChoicePill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier.minimumInteractiveComponentSize(),
    shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceVariant,
    border =
      BorderStroke(
        DocuMateTokens.BorderWidth,
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
      ),
    shadowElevation = 0.dp,
    tonalElevation = 0.dp,
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color =
          if (selected) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

fun launchImageShareChooser(
  context: Context,
  shareUri: Uri,
  mimeType: String,
  chooserTitle: String? = null,
): Boolean {
  val sendIntent =
    Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, shareUri)
      clipData = ClipData.newRawUri("DocuMate image", shareUri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  return try {
    context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
    true
  } catch (_: Exception) {
    false
  }
}

fun launchFileOpenOrPushChooser(
  context: Context,
  fileUri: Uri,
  mimeType: String,
  chooserTitle: String? = null,
): Boolean {
  val viewIntent =
    Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(fileUri, mimeType)
      clipData = ClipData.newRawUri("DocuMate output", fileUri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  return try {
    context.startActivity(Intent.createChooser(viewIntent, chooserTitle))
    true
  } catch (_: Exception) {
    false
  }
}

