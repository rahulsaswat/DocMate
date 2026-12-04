package com.example.ui.workspace

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.image.CropAspectRatio
import com.example.image.ImageProcessor
import com.example.image.NormalizedCropRect
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private enum class CropDragTarget {
  TOP_LEFT,
  TOP_RIGHT,
  BOTTOM_LEFT,
  BOTTOM_RIGHT,
  MOVE,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CropImageWorkspace(
  modifier: Modifier = Modifier,
  viewModel: CropImageViewModel = viewModel(),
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
    modifier = modifier.fillMaxWidth().testTag("crop_image_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.sourceInfo == null && !uiState.isLoadingSource) {
      ImagePickerPromptCard(
        subtitle = stringResource(R.string.crop_pick_subtitle),
        onSelectImageClick = launchPicker,
      )
    }

    if (uiState.isLoadingSource) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_loading_image))
    }

    uiState.sourceInfo?.let { source ->
      val pixelSelection =
        ImageProcessor.mapNormalizedCropToPixels(
          cropRect = uiState.cropRect,
          bitmapWidth = source.width,
          bitmapHeight = source.height,
        )

      DocuMateHairlineCard(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("crop_editor_card"),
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
                text = source.metadata.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${source.width} × ${source.height} px • ${source.metadata.formattedSize}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            TextButton(
              onClick = launchPicker,
              enabled = !uiState.isProcessing && !uiState.isSaving,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("change_image_button"),
            ) {
              Text(
                text = stringResource(R.string.action_change_image),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }

          source.previewBitmap?.let { bitmap ->
            InteractiveCropPreview(
              bitmap = bitmap,
              imageWidth = source.width,
              imageHeight = source.height,
              cropRect = uiState.cropRect,
              aspectRatio = uiState.aspectRatio.ratio,
              enabled = !uiState.isProcessing,
              onCropRectChanged = viewModel::onCropRectChanged,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                stringResource(
                  R.string.label_crop_selection_px,
                  pixelSelection.width,
                  pixelSelection.height,
                ),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag("crop_selection_dimensions"),
            )

            TextButton(
              onClick = viewModel::resetCrop,
              enabled = !uiState.isProcessing,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_crop_button"),
            ) {
              Text(
                text = stringResource(R.string.action_reset_crop),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }

          Text(
            text = stringResource(R.string.label_crop_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      DocuMateHairlineCard(containerColor = MaterialTheme.colorScheme.surface) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = stringResource(R.string.label_crop_aspect_ratio),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CropAspectRatio.entries.forEach { ratio ->
              SegmentedChoicePill(
                label = ratio.labelRes?.let { stringResource(it) } ?: ratio.label,
                selected = uiState.aspectRatio == ratio,
                onClick = { viewModel.onAspectRatioSelected(ratio) },
                enabled = !uiState.isProcessing,
                modifier = Modifier.testTag("crop_ratio_${ratio.name.lowercase()}"),
              )
            }
          }

          Button(
            onClick = viewModel::crop,
            enabled = !uiState.isProcessing && !uiState.isSaving,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier =
              Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("crop_action_button"),
          ) {
            Text(
              text = stringResource(R.string.action_crop_image),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_cropping))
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
        afterSizeLabel = stringResource(R.string.label_cropped_size),
        afterDimensionsLabel = stringResource(R.string.label_cropped_dimensions),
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
            afterSizeLabel = stringResource(R.string.label_cropped_size),
            afterDimensionsLabel = stringResource(R.string.label_cropped_dimensions),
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

@Composable
private fun InteractiveCropPreview(
  bitmap: Bitmap,
  imageWidth: Int,
  imageHeight: Int,
  cropRect: NormalizedCropRect,
  aspectRatio: Float?,
  enabled: Boolean,
  onCropRectChanged: (NormalizedCropRect) -> Unit,
) {
  val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
  val imageAspect =
    remember(imageWidth, imageHeight) {
      if (imageWidth > 0 && imageHeight > 0) imageWidth.toFloat() / imageHeight.toFloat() else 1f
    }
  val latestCrop by rememberUpdatedState(cropRect)
  val latestRatio by rememberUpdatedState(aspectRatio)
  val latestEnabled by rememberUpdatedState(enabled)
  val primaryColor = MaterialTheme.colorScheme.primary
  val handleHitRadiusPx = with(LocalDensity.current) { 30.dp.toPx() }
  val handleArmPx = with(LocalDensity.current) { 14.dp.toPx() }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(max = 310.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.aspectRatio(imageAspect, matchHeightConstraintsFirst = imageAspect < 1f)
          .fillMaxWidth()
          .testTag("crop_preview_canvas"),
    ) {
      Image(
        bitmap = imageBitmap,
        contentDescription = stringResource(R.string.cd_selected_image_preview),
        contentScale = ContentScale.FillBounds,
        modifier = Modifier.fillMaxSize(),
      )

      Canvas(
        modifier =
          Modifier.fillMaxSize().pointerInput(imageAspect) {
            var activeTarget: CropDragTarget? = null

            detectDragGestures(
              onDragStart = { startOffset ->
                if (!latestEnabled || size.width <= 0 || size.height <= 0) {
                  activeTarget = null
                  return@detectDragGestures
                }
                val r = latestCrop
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val tl = Offset(r.left * w, r.top * h)
                val tr = Offset(r.right * w, r.top * h)
                val bl = Offset(r.left * w, r.bottom * h)
                val br = Offset(r.right * w, r.bottom * h)

                val corners =
                  listOf(
                    CropDragTarget.TOP_LEFT to hypot(startOffset.x - tl.x, startOffset.y - tl.y),
                    CropDragTarget.TOP_RIGHT to hypot(startOffset.x - tr.x, startOffset.y - tr.y),
                    CropDragTarget.BOTTOM_LEFT to hypot(startOffset.x - bl.x, startOffset.y - bl.y),
                    CropDragTarget.BOTTOM_RIGHT to hypot(startOffset.x - br.x, startOffset.y - br.y),
                  )
                val nearest = corners.minByOrNull { it.second }
                activeTarget =
                  when {
                    nearest != null && nearest.second <= handleHitRadiusPx -> nearest.first
                    startOffset.x in tl.x..br.x && startOffset.y in tl.y..br.y -> CropDragTarget.MOVE
                    else -> null
                  }
              },
              onDragEnd = { activeTarget = null },
              onDragCancel = { activeTarget = null },
              onDrag = { change, dragAmount ->
                val target = activeTarget ?: return@detectDragGestures
                if (!latestEnabled || size.width <= 0 || size.height <= 0) return@detectDragGestures
                change.consume()

                val dx = dragAmount.x / size.width.toFloat()
                val dy = dragAmount.y / size.height.toFloat()
                val updated =
                  applyCropDrag(
                    current = latestCrop,
                    target = target,
                    dx = dx,
                    dy = dy,
                    imageAspect = imageAspect,
                    targetAspect = latestRatio,
                  )
                onCropRectChanged(updated)
              },
            )
          },
      ) {
        val w = size.width
        val h = size.height
        val left = cropRect.left * w
        val top = cropRect.top * h
        val right = cropRect.right * w
        val bottom = cropRect.bottom * h
        val rectW = right - left
        val rectH = bottom - top

        val scrim = Color.Black.copy(alpha = 0.48f)
        // Top scrim
        drawRect(scrim, Offset.Zero, Size(w, top))
        // Bottom scrim
        drawRect(scrim, Offset(0f, bottom), Size(w, h - bottom))
        // Left scrim
        drawRect(scrim, Offset(0f, top), Size(left, rectH))
        // Right scrim
        drawRect(scrim, Offset(right, top), Size(w - right, rectH))

        // Subtle rule-of-thirds grid
        val gridColor = Color.White.copy(alpha = 0.45f)
        val thirdW = rectW / 3f
        val thirdH = rectH / 3f
        for (i in 1..2) {
          drawLine(
            color = gridColor,
            start = Offset(left + thirdW * i, top),
            end = Offset(left + thirdW * i, bottom),
            strokeWidth = 1.dp.toPx(),
          )
          drawLine(
            color = gridColor,
            start = Offset(left, top + thirdH * i),
            end = Offset(right, top + thirdH * i),
            strokeWidth = 1.dp.toPx(),
          )
        }

        // White selection outline
        drawRect(
          color = Color.White,
          topLeft = Offset(left, top),
          size = Size(rectW, rectH),
          style = Stroke(width = 1.5.dp.toPx()),
        )

        // Red corner brackets
        val strokeW = 3.5.dp.toPx()
        val arm = min(handleArmPx, min(rectW, rectH) * 0.4f)
        // Top-left
        drawLine(primaryColor, Offset(left, top), Offset(left + arm, top), strokeW)
        drawLine(primaryColor, Offset(left, top), Offset(left, top + arm), strokeW)
        // Top-right
        drawLine(primaryColor, Offset(right - arm, top), Offset(right, top), strokeW)
        drawLine(primaryColor, Offset(right, top), Offset(right, top + arm), strokeW)
        // Bottom-left
        drawLine(primaryColor, Offset(left, bottom), Offset(left + arm, bottom), strokeW)
        drawLine(primaryColor, Offset(left, bottom - arm), Offset(left, bottom), strokeW)
        // Bottom-right
        drawLine(primaryColor, Offset(right - arm, bottom), Offset(right, bottom), strokeW)
        drawLine(primaryColor, Offset(right, bottom - arm), Offset(right, bottom), strokeW)
      }
    }
  }
}

private fun applyCropDrag(
  current: NormalizedCropRect,
  target: CropDragTarget,
  dx: Float,
  dy: Float,
  imageAspect: Float,
  targetAspect: Float?,
): NormalizedCropRect {
  val minSpan = 0.08f

  if (target == CropDragTarget.MOVE) {
    val width = current.right - current.left
    val height = current.bottom - current.top
    val newLeft = (current.left + dx).coerceIn(0f, 1f - width)
    val newTop = (current.top + dy).coerceIn(0f, 1f - height)
    return NormalizedCropRect(
      left = newLeft,
      top = newTop,
      right = newLeft + width,
      bottom = newTop + height,
    )
  }

  if (targetAspect == null) {
    var l = current.left
    var t = current.top
    var r = current.right
    var b = current.bottom

    when (target) {
      CropDragTarget.TOP_LEFT -> {
        l = (l + dx).coerceIn(0f, r - minSpan)
        t = (t + dy).coerceIn(0f, b - minSpan)
      }
      CropDragTarget.TOP_RIGHT -> {
        r = (r + dx).coerceIn(l + minSpan, 1f)
        t = (t + dy).coerceIn(0f, b - minSpan)
      }
      CropDragTarget.BOTTOM_LEFT -> {
        l = (l + dx).coerceIn(0f, r - minSpan)
        b = (b + dy).coerceIn(t + minSpan, 1f)
      }
      CropDragTarget.BOTTOM_RIGHT -> {
        r = (r + dx).coerceIn(l + minSpan, 1f)
        b = (b + dy).coerceIn(t + minSpan, 1f)
      }
      CropDragTarget.MOVE -> Unit
    }
    return NormalizedCropRect(l, t, r, b)
  }

  // Aspect-locked resizing anchored at the opposite corner
  val anchorX =
    when (target) {
      CropDragTarget.TOP_LEFT, CropDragTarget.BOTTOM_LEFT -> current.right
      CropDragTarget.TOP_RIGHT, CropDragTarget.BOTTOM_RIGHT -> current.left
      CropDragTarget.MOVE -> current.left
    }
  val anchorY =
    when (target) {
      CropDragTarget.TOP_LEFT, CropDragTarget.TOP_RIGHT -> current.bottom
      CropDragTarget.BOTTOM_LEFT, CropDragTarget.BOTTOM_RIGHT -> current.top
      CropDragTarget.MOVE -> current.top
    }

  val maxNormW =
    when (target) {
      CropDragTarget.TOP_LEFT, CropDragTarget.BOTTOM_LEFT -> anchorX
      CropDragTarget.TOP_RIGHT, CropDragTarget.BOTTOM_RIGHT -> 1f - anchorX
      CropDragTarget.MOVE -> 1f
    }
  val maxNormH =
    when (target) {
      CropDragTarget.TOP_LEFT, CropDragTarget.TOP_RIGHT -> anchorY
      CropDragTarget.BOTTOM_LEFT, CropDragTarget.BOTTOM_RIGHT -> 1f - anchorY
      CropDragTarget.MOVE -> 1f
    }

  val ratioFactor = imageAspect / targetAspect // normH = normW * ratioFactor
  val maxWidthByHeight = maxNormH / ratioFactor
  val maxAllowedW = min(maxNormW, maxWidthByHeight).coerceAtLeast(minSpan)

  val candidateX =
    when (target) {
      CropDragTarget.TOP_LEFT, CropDragTarget.BOTTOM_LEFT -> current.left + dx
      CropDragTarget.TOP_RIGHT, CropDragTarget.BOTTOM_RIGHT -> current.right + dx
      CropDragTarget.MOVE -> current.right
    }
  val rawW =
    when (target) {
      CropDragTarget.TOP_LEFT, CropDragTarget.BOTTOM_LEFT -> anchorX - candidateX
      CropDragTarget.TOP_RIGHT, CropDragTarget.BOTTOM_RIGHT -> candidateX - anchorX
      CropDragTarget.MOVE -> current.right - current.left
    }

  val normW = rawW.coerceIn(minSpan, maxAllowedW)
  val normH = (normW * ratioFactor).coerceAtMost(maxNormH)
  val finalW = normH / ratioFactor

  return when (target) {
    CropDragTarget.TOP_LEFT ->
      NormalizedCropRect(
        left = max(0f, anchorX - finalW),
        top = max(0f, anchorY - normH),
        right = anchorX,
        bottom = anchorY,
      )
    CropDragTarget.TOP_RIGHT ->
      NormalizedCropRect(
        left = anchorX,
        top = max(0f, anchorY - normH),
        right = min(1f, anchorX + finalW),
        bottom = anchorY,
      )
    CropDragTarget.BOTTOM_LEFT ->
      NormalizedCropRect(
        left = max(0f, anchorX - finalW),
        top = anchorY,
        right = anchorX,
        bottom = min(1f, anchorY + normH),
      )
    CropDragTarget.BOTTOM_RIGHT ->
      NormalizedCropRect(
        left = anchorX,
        top = anchorY,
        right = min(1f, anchorX + finalW),
        bottom = min(1f, anchorY + normH),
      )
    CropDragTarget.MOVE -> current
  }
}
