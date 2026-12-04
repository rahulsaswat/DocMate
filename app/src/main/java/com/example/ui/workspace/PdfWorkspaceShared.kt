package com.example.ui.workspace

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.pdf.PdfPageRangeParser
import com.example.pdf.PdfSourceInfo
import com.example.pdf.ProcessedPdfOutputFile
import com.example.settings.LocaleHelper
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun PdfPickerPromptCard(
  title: String,
  subtitle: String,
  buttonLabel: String,
  onSelectClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surfaceVariant,
    modifier = modifier.testTag("pdf_picker_card"),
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
          imageVector = Icons.Outlined.PictureAsPdf,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
      }

      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Button(
        onClick = onSelectClick,
        shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("select_pdf_button"),
      ) {
        Text(
          text = buttonLabel,
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
  }
}

@Composable
fun PdfSourceSummaryCard(
  sourceInfo: PdfSourceInfo,
  onChangePdfClick: () -> Unit,
  enabled: Boolean,
  modifier: Modifier = Modifier,
) {
  val pageText =
    if (sourceInfo.pageCount == 1) {
      stringResource(R.string.label_single_page)
    } else {
      stringResource(R.string.label_page_count_format, sourceInfo.pageCount)
    }

  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = modifier.testTag("pdf_source_summary_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.PictureAsPdf,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = sourceInfo.metadata.displayName,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "$pageText • ${sourceInfo.metadata.formattedSize}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("pdf_source_meta_text"),
        )
      }

      TextButton(
        onClick = onChangePdfClick,
        enabled = enabled,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("change_pdf_button"),
      ) {
        Text(
          text = stringResource(R.string.action_change_pdf),
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
fun SinglePdfResultCard(
  outputFile: ProcessedPdfOutputFile,
  primarySizeLabel: String,
  originalSizeFormatted: String?,
  savedNotice: String?,
  statusNote: String? = null,
  displayFileName: String = outputFile.displayName,
  isSaving: Boolean,
  onSaveClick: () -> Unit,
  onShareClick: () -> Unit,
  onPushOpenClick: () -> Unit,
  onStartFreshClick: () -> Unit,
  modifier: Modifier = Modifier,
  useCardContainer: Boolean = true,
  tagPrefix: String = "",
) {
  val pageText =
    if (outputFile.pageCount == 1) {
      stringResource(R.string.label_single_page)
    } else {
      stringResource(R.string.label_page_count_format, outputFile.pageCount)
    }

  val body: @Composable () -> Unit = {
    Column(
      modifier = Modifier.fillMaxWidth().let { if (useCardContainer) it.padding(16.dp) else it },
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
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
            imageVector = Icons.Outlined.PictureAsPdf,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = displayFileName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("${tagPrefix}pdf_result_file_name"),
          )
          Text(
            text = "PDF • $pageText",
            style = MaterialTheme.typography.bodyMedium,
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

      HorizontalDivider(
        thickness = DocuMateTokens.BorderWidth,
        color = MaterialTheme.colorScheme.outlineVariant,
      )

      if (originalSizeFormatted != null) {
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
              text = originalSizeFormatted,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag("${tagPrefix}pdf_result_before_size"),
            )
          }

          Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = primarySizeLabel,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = outputFile.formattedSize,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("${tagPrefix}pdf_result_after_size"),
            )
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = primarySizeLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = outputFile.formattedSize,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("${tagPrefix}pdf_result_after_size"),
          )
        }
      }

      if (statusNote != null) {
        Text(
          text = statusNote,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
      modifier = modifier.testTag("${tagPrefix}single_pdf_result_card"),
    ) {
      body()
    }
  } else {
    Box(modifier = modifier.fillMaxWidth().testTag("${tagPrefix}single_pdf_result_card")) {
      body()
    }
  }
}

@Composable
fun SplitMultiResultCard(
  results: List<ProcessedPdfOutputFile>,
  savedNotice: String?,
  isSaving: Boolean,
  onSaveAllClick: () -> Unit,
  onShareAllClick: () -> Unit,
  onPushOpenFirstClick: () -> Unit,
  onShareItemClick: (ProcessedPdfOutputFile) -> Unit,
  onPushOpenItemClick: (ProcessedPdfOutputFile) -> Unit,
  onStartFreshClick: () -> Unit,
  modifier: Modifier = Modifier,
  useCardContainer: Boolean = true,
  tagPrefix: String = "",
) {
  val body: @Composable () -> Unit = {
    Column(
      modifier = Modifier.fillMaxWidth().let { if (useCardContainer) it.padding(16.dp) else it },
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.label_output_files_count, results.size),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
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

      results.forEachIndexed { index, output ->
        val pageText =
          if (output.pageCount == 1) {
            stringResource(R.string.label_single_page)
          } else {
            stringResource(R.string.label_page_count_format, output.pageCount)
          }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}split_result_item_$index"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Outlined.PictureAsPdf,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = output.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "$pageText • ${output.formattedSize}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { onPushOpenItemClick(output) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = stringResource(R.string.cd_open_push_item),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { onShareItemClick(output) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = stringResource(R.string.action_share),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      DownloadStatusBanner(
        isSaving = isSaving,
        isMultiple = true,
        savedNotice = savedNotice,
        tagPrefix = tagPrefix,
      )

      CompletionActionButtons(
        isSaving = isSaving,
        isDownloaded = savedNotice != null,
        downloadLabel = stringResource(R.string.action_download_all),
        shareLabel = stringResource(R.string.action_share_all),
        onDownloadClick = onSaveAllClick,
        onShareClick = onShareAllClick,
        onPushOpenClick = onPushOpenFirstClick,
        onStartFreshClick = onStartFreshClick,
        tagPrefix = tagPrefix,
      )
    }
  }

  if (useCardContainer) {
    DocuMateHairlineCard(
      containerColor = MaterialTheme.colorScheme.surface,
      modifier = modifier.testTag("${tagPrefix}split_multi_result_card"),
    ) {
      body()
    }
  } else {
    Box(modifier = modifier.fillMaxWidth().testTag("${tagPrefix}split_multi_result_card")) {
      body()
    }
  }
}

@Composable
fun PdfToImageResultCard(
  results: List<ProcessedPdfOutputFile>,
  savedDisplayName: String?,
  savedNotice: String?,
  isSaving: Boolean,
  onDownloadClick: () -> Unit,
  onShareClick: () -> Unit,
  onPushOpenPrimaryClick: () -> Unit,
  onShareItemClick: (ProcessedPdfOutputFile) -> Unit,
  onPushOpenItemClick: (ProcessedPdfOutputFile) -> Unit,
  onStartFreshClick: () -> Unit,
  modifier: Modifier = Modifier,
  useCardContainer: Boolean = true,
  tagPrefix: String = "",
) {
  val singleResult = results.singleOrNull()
  val isMultiple = singleResult == null

  val body: @Composable () -> Unit = {
    Column(
      modifier = Modifier.fillMaxWidth().let { if (useCardContainer) it.padding(16.dp) else it },
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.label_rendered_images_count, results.size),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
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

      if (singleResult?.previewBitmap != null) {
        PreviewBitmapBox(
          bitmap = singleResult.previewBitmap,
          contentDescription = stringResource(R.string.cd_output_image_preview),
        )
      }

      results.forEachIndexed { index, output ->
        val displayTitle =
          if (singleResult != null && savedDisplayName != null) savedDisplayName else output.displayName
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}pdf_to_image_item_$index"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.size(44.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(MaterialTheme.colorScheme.surface),
              contentAlignment = Alignment.Center,
            ) {
              if (output.previewBitmap != null) {
                val bmp = remember(output.previewBitmap) { output.previewBitmap.asImageBitmap() }
                Image(
                  bitmap = bmp,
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

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = displayTitle,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${output.outputExtension.uppercase()} • ${output.formattedSize}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            if (isMultiple) {
              IconButton(
                onClick = { onPushOpenItemClick(output) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                  contentDescription = stringResource(R.string.cd_open_push_item),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(
                onClick = { onShareItemClick(output) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Share,
                  contentDescription = stringResource(R.string.action_share),
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      DownloadStatusBanner(
        isSaving = isSaving,
        isMultiple = isMultiple,
        savedNotice = savedNotice,
        tagPrefix = tagPrefix,
      )

      CompletionActionButtons(
        isSaving = isSaving,
        isDownloaded = savedNotice != null,
        downloadLabel =
          stringResource(if (isMultiple) R.string.action_download_all else R.string.action_download),
        shareLabel =
          stringResource(if (isMultiple) R.string.action_share_all else R.string.action_share),
        onDownloadClick = onDownloadClick,
        onShareClick = onShareClick,
        onPushOpenClick = onPushOpenPrimaryClick,
        onStartFreshClick = onStartFreshClick,
        tagPrefix = tagPrefix,
      )
    }
  }

  if (useCardContainer) {
    DocuMateHairlineCard(
      containerColor = MaterialTheme.colorScheme.surface,
      modifier = modifier.testTag("${tagPrefix}pdf_to_image_result_card"),
    ) {
      body()
    }
  } else {
    Box(modifier = modifier.fillMaxWidth().testTag("${tagPrefix}pdf_to_image_result_card")) {
      body()
    }
  }
}

fun launchSingleOrMultipleShareChooser(
  context: Context,
  shareUris: List<Uri>,
  mimeType: String,
  chooserTitle: String? = null,
): Boolean {
  if (shareUris.isEmpty()) return false
  val sendIntent =
    if (shareUris.size == 1) {
      Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, shareUris.first())
        clipData = ClipData.newRawUri("DocuMate file", shareUris.first())
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    } else {
      val clip = ClipData.newRawUri("DocuMate outputs", shareUris.first()).apply {
        for (index in 1 until shareUris.size) {
          addItem(ClipData.Item(shareUris[index]))
        }
      }
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = mimeType
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(shareUris))
        clipData = clip
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }

  return try {
    context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
    true
  } catch (_: Exception) {
    false
  }
}

fun resolveLocalizedPageRangeError(context: Context, error: Throwable): String {
  if (error !is PdfPageRangeParser.PageRangeValidationException) {
    return LocaleHelper.getLocalizedString(context, R.string.error_invalid_page_selection)
  }
  return when (error.reason) {
    PdfPageRangeParser.PageRangeErrorReason.NO_PAGES ->
      LocaleHelper.getLocalizedString(context, R.string.error_page_range_no_pages)
    PdfPageRangeParser.PageRangeErrorReason.EMPTY_INPUT,
    PdfPageRangeParser.PageRangeErrorReason.EMPTY_SELECTION ->
      LocaleHelper.getLocalizedString(context, R.string.error_page_range_empty)
    PdfPageRangeParser.PageRangeErrorReason.EMPTY_COMMA ->
      LocaleHelper.getLocalizedString(context, R.string.error_page_range_empty_comma)
    PdfPageRangeParser.PageRangeErrorReason.INVALID_RANGE_FORMAT ->
      LocaleHelper.getLocalizedString(context, R.string.error_page_range_invalid_format, error.token)
    PdfPageRangeParser.PageRangeErrorReason.INVALID_RANGE_NUMBERS ->
      LocaleHelper.getLocalizedString(context, R.string.error_page_range_invalid_numbers, error.token)
    PdfPageRangeParser.PageRangeErrorReason.RANGE_OUT_OF_BOUNDS ->
      LocaleHelper.getLocalizedString(
        context,
        R.string.error_page_range_out_of_bounds,
        error.token,
        error.totalPages,
      )
    PdfPageRangeParser.PageRangeErrorReason.RANGE_INVERTED ->
      LocaleHelper.getLocalizedString(context, R.string.error_page_range_inverted, error.token)
    PdfPageRangeParser.PageRangeErrorReason.INVALID_PAGE_NUMBER ->
      LocaleHelper.getLocalizedString(context, R.string.error_page_range_invalid_number, error.token)
    PdfPageRangeParser.PageRangeErrorReason.PAGE_OUT_OF_BOUNDS ->
      LocaleHelper.getLocalizedString(
        context,
        R.string.error_page_range_page_out_of_bounds,
        error.token,
        error.totalPages,
      )
  }
}
