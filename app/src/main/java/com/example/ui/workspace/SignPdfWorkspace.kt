package com.example.ui.workspace

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.pdf.PdfSignaturePlacementHelper
import com.example.pdf.SignatureInputMode
import com.example.pdf.SignaturePoint
import com.example.pdf.SignatureStroke
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.theme.DocuMateTokens
import kotlin.math.roundToInt

@Composable
fun SignPdfWorkspace(
  modifier: Modifier = Modifier,
  viewModel: SignPdfViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val openPdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.onPdfSelected(uri)
      }
    }

  val openSignatureImageLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.onSignatureImageSelected(uri)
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

  val launchPdfPicker: () -> Unit = {
    openPdfLauncher.launch(arrayOf("application/pdf"))
  }
  val launchSignatureImagePicker: () -> Unit = {
    openSignatureImageLauncher.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("sign_pdf_workspace"),
    verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
  ) {
    if (uiState.sourceInfo == null && !uiState.isLoadingSource) {
      PdfPickerPromptCard(
        title = stringResource(R.string.action_select_pdf),
        subtitle = stringResource(R.string.sign_pdf_pick_subtitle),
        buttonLabel = stringResource(R.string.action_select_pdf),
        onSelectClick = launchPdfPicker,
      )
    }

    if (uiState.isLoadingSource) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_loading_pdf))
    }

    uiState.sourceInfo?.let { source ->
      PdfSourceSummaryCard(
        sourceInfo = source,
        onChangePdfClick = launchPdfPicker,
        enabled = !uiState.isProcessing && !uiState.isSaving,
      )

      // Signature Input Card (Draw or Upload Image)
      DocuMateHairlineCard(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("signature_input_card"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = stringResource(R.string.label_signature_input_mode),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SegmentedChoicePill(
              label = stringResource(R.string.sign_mode_draw),
              selected = uiState.signatureMode == SignatureInputMode.DRAW,
              onClick = { viewModel.onSignatureModeSelected(SignatureInputMode.DRAW) },
              enabled = !uiState.isProcessing && !uiState.isSaving,
              modifier = Modifier.weight(1f).testTag("sign_mode_draw_pill"),
            )
            SegmentedChoicePill(
              label = stringResource(R.string.sign_mode_upload),
              selected = uiState.signatureMode == SignatureInputMode.UPLOAD_IMAGE,
              onClick = { viewModel.onSignatureModeSelected(SignatureInputMode.UPLOAD_IMAGE) },
              enabled = !uiState.isProcessing && !uiState.isSaving,
              modifier = Modifier.weight(1f).testTag("sign_mode_upload_pill"),
            )
          }

          if (uiState.signatureMode == SignatureInputMode.DRAW) {
            SignatureDrawingPad(
              strokes = uiState.strokes,
              inkColorArgb = uiState.inkColorArgb,
              enabled = !uiState.isProcessing && !uiState.isSaving,
              onStrokeComplete = viewModel::onStrokeAdded,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                InkColorSwatch(
                  colorArgb = SignatureInkPresets.BLACK,
                  selected = uiState.inkColorArgb == SignatureInkPresets.BLACK,
                  label = stringResource(R.string.ink_color_black),
                  enabled = !uiState.isProcessing,
                  onClick = { viewModel.onInkColorSelected(SignatureInkPresets.BLACK) },
                  modifier = Modifier.testTag("ink_swatch_black"),
                )
                InkColorSwatch(
                  colorArgb = SignatureInkPresets.NAVY_BLUE,
                  selected = uiState.inkColorArgb == SignatureInkPresets.NAVY_BLUE,
                  label = stringResource(R.string.ink_color_blue),
                  enabled = !uiState.isProcessing,
                  onClick = { viewModel.onInkColorSelected(SignatureInkPresets.NAVY_BLUE) },
                  modifier = Modifier.testTag("ink_swatch_blue"),
                )
                InkColorSwatch(
                  colorArgb = SignatureInkPresets.RED,
                  selected = uiState.inkColorArgb == SignatureInkPresets.RED,
                  label = stringResource(R.string.ink_color_red),
                  enabled = !uiState.isProcessing,
                  onClick = { viewModel.onInkColorSelected(SignatureInkPresets.RED) },
                  modifier = Modifier.testTag("ink_swatch_red"),
                )
              }

              Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                TextButton(
                  onClick = viewModel::undoLastStroke,
                  enabled = uiState.strokes.isNotEmpty() && !uiState.isProcessing,
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("signature_undo_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.action_undo),
                    modifier = Modifier.padding(start = 4.dp),
                  )
                }

                TextButton(
                  onClick = viewModel::clearDrawnSignature,
                  enabled = uiState.strokes.isNotEmpty() && !uiState.isProcessing,
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("signature_clear_button"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.action_clear),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp),
                  )
                }
              }
            }
          } else {
            if (uiState.isLoadingSignatureImage) {
              ProcessingIndicatorCard(message = stringResource(R.string.status_loading_image))
            } else if (uiState.pickedSignatureBitmap != null) {
              PreviewBitmapBox(
                bitmap = uiState.pickedSignatureBitmap!!,
                contentDescription = stringResource(R.string.cd_signature_image_preview),
              )
              TextButton(
                onClick = launchSignatureImagePicker,
                enabled = !uiState.isProcessing && !uiState.isSaving,
                modifier =
                  Modifier.align(Alignment.End)
                    .minimumInteractiveComponentSize()
                    .testTag("change_signature_image_button"),
              ) {
                Text(
                  text = stringResource(R.string.action_change_signature_image),
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            } else {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(16.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.AddPhotoAlternate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                  )
                  Text(
                    text = stringResource(R.string.sign_image_pick_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Button(
                    onClick = launchSignatureImagePicker,
                    enabled = !uiState.isProcessing && !uiState.isSaving,
                    shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                      ),
                    modifier =
                      Modifier.fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("pick_signature_image_button"),
                  ) {
                    Text(
                      text = stringResource(R.string.action_pick_signature_image),
                      style = MaterialTheme.typography.titleMedium,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Page Selection, Visual Placement Preview, Scale & Apply Card
      DocuMateHairlineCard(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("signature_placement_card"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.label_target_page),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              if (source.pageCount > 1) {
                IconButton(
                  onClick = { viewModel.onPageSelected(uiState.selectedPage - 1) },
                  enabled = uiState.selectedPage > 1 && !uiState.isProcessing,
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("sign_prev_page_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_previous_page),
                  )
                }
              }

              Text(
                text =
                  stringResource(
                    R.string.label_page_of_total,
                    uiState.selectedPage,
                    source.pageCount,
                  ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("sign_selected_page_label"),
              )

              if (source.pageCount > 1) {
                IconButton(
                  onClick = { viewModel.onPageSelected(uiState.selectedPage + 1) },
                  enabled = uiState.selectedPage < source.pageCount && !uiState.isProcessing,
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("sign_next_page_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_next_page),
                  )
                }
              }
            }
          }

          if (uiState.isLoadingPagePreview) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(220.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                CircularProgressIndicator(
                  color = MaterialTheme.colorScheme.primary,
                  strokeWidth = 2.5.dp,
                  modifier = Modifier.size(28.dp),
                )
                Text(
                  text = stringResource(R.string.status_loading_page_preview),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          } else {
            uiState.pagePreview?.let { preview ->
              InteractivePdfSignatureOverlay(
                pagePreviewBitmap = preview.bitmap,
                pageWidth = preview.width,
                pageHeight = preview.height,
                signatureBitmap = uiState.activeSignatureBitmap,
                centerXNorm = uiState.centerXNorm,
                centerYNorm = uiState.centerYNorm,
                widthFraction = uiState.widthFraction,
                enabled = !uiState.isProcessing && !uiState.isSaving,
                onDragDelta = viewModel::onPositionDragDelta,
                onTapPosition = { tapX, tapY ->
                  viewModel.onPositionDragDelta(
                    dxNorm = tapX - uiState.centerXNorm,
                    dyNorm = tapY - uiState.centerYNorm,
                  )
                },
              )
            }
          }

          Text(
            text = stringResource(R.string.label_signature_placement_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text =
                stringResource(
                  R.string.label_signature_size,
                  (uiState.widthFraction * 100f).roundToInt(),
                ),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Slider(
              value = uiState.widthFraction,
              onValueChange = viewModel::onWidthFractionChanged,
              valueRange = 0.12f..0.75f,
              enabled = !uiState.isProcessing && !uiState.isSaving,
              colors =
                SliderDefaults.colors(
                  thumbColor = MaterialTheme.colorScheme.primary,
                  activeTrackColor = MaterialTheme.colorScheme.primary,
                  inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
              modifier = Modifier.fillMaxWidth().testTag("signature_size_slider"),
            )
          }

          Button(
            onClick = viewModel::applySignature,
            enabled = !uiState.isProcessing && !uiState.isSaving,
            shape = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier =
              Modifier.fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("apply_signature_button"),
          ) {
            Text(
              text = stringResource(R.string.action_apply_signature),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }

    if (uiState.isProcessing) {
      ProcessingIndicatorCard(message = stringResource(R.string.status_applying_signature))
    }

    uiState.errorMessage?.let { error ->
      ErrorBannerCard(message = error)
    }

    val sourceInfo = uiState.sourceInfo
    val result = uiState.result
    if (sourceInfo != null && result != null) {
      val displayFileName = uiState.savedDisplayName ?: result.displayName
      val statusNote = stringResource(R.string.label_signed_page_note, uiState.selectedPage)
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
        primarySizeLabel = stringResource(R.string.label_signed_pdf_size),
        originalSizeFormatted = sourceInfo.metadata.formattedSize,
        savedNotice = uiState.savedNotice,
        statusNote = statusNote,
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
            primarySizeLabel = stringResource(R.string.label_signed_pdf_size),
            originalSizeFormatted = sourceInfo.metadata.formattedSize,
            savedNotice = uiState.savedNotice,
            statusNote = statusNote,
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
private fun SignatureDrawingPad(
  strokes: List<SignatureStroke>,
  inkColorArgb: Int,
  enabled: Boolean,
  onStrokeComplete: (SignatureStroke) -> Unit,
) {
  val activePoints = remember { mutableStateListOf<SignaturePoint>() }
  val latestColor by rememberUpdatedState(inkColorArgb)
  val latestEnabled by rememberUpdatedState(enabled)
  val baselineColor = MaterialTheme.colorScheme.outlineVariant

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .height(170.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(Color.White)
        .border(
          DocuMateTokens.BorderWidth,
          MaterialTheme.colorScheme.outlineVariant,
          RoundedCornerShape(10.dp),
        )
        .testTag("signature_drawing_pad"),
  ) {
    if (strokes.isEmpty() && activePoints.isEmpty()) {
      Text(
        text = stringResource(R.string.label_draw_signature_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = Color(0xFF757575),
        modifier = Modifier.align(Alignment.Center),
      )
    }

    Canvas(
      modifier =
        Modifier.fillMaxSize().pointerInput(Unit) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!latestEnabled || size.width <= 0 || size.height <= 0) return@awaitEachGesture
            down.consume()

            activePoints.clear()
            activePoints.add(
              SignaturePoint(
                xNorm = (down.position.x / size.width.toFloat()).coerceIn(0f, 1f),
                yNorm = (down.position.y / size.height.toFloat()).coerceIn(0f, 1f),
              ),
            )

            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull() ?: break
              if (!change.pressed) {
                change.consume()
                break
              }
              change.consume()
              val pt =
                SignaturePoint(
                  xNorm = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f),
                  yNorm = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f),
                )
              val prev = activePoints.lastOrNull()
              if (prev == null || kotlin.math.hypot(pt.xNorm - prev.xNorm, pt.yNorm - prev.yNorm) > 0.004f) {
                activePoints.add(pt)
              }
            }

            val completed = activePoints.toList()
            activePoints.clear()
            if (completed.isNotEmpty()) {
              onStrokeComplete(
                SignatureStroke(
                  points = completed,
                  colorArgb = latestColor,
                ),
              )
            }
          }
        },
    ) {
      val w = size.width
      val h = size.height
      // Subtle baseline signing guide
      drawLine(
        color = baselineColor.copy(alpha = 0.6f),
        start = Offset(w * 0.08f, h * 0.78f),
        end = Offset(w * 0.92f, h * 0.78f),
        strokeWidth = 1.dp.toPx(),
      )

      val renderStroke: (List<SignaturePoint>, Int, Float) -> Unit = { pts, argb, widthFrac ->
        val color = Color(argb)
        val strokePx = (widthFrac * h).coerceIn(3f, 14f)
        if (pts.size == 1) {
          drawCircle(
            color = color,
            radius = strokePx / 2f,
            center = Offset(pts.first().xNorm * w, pts.first().yNorm * h),
          )
        } else if (pts.size > 1) {
          val path = Path()
          pts.forEachIndexed { idx, pt ->
            val px = pt.xNorm * w
            val py = pt.yNorm * h
            if (idx == 0) {
              path.moveTo(px, py)
            } else {
              val prev = pts[idx - 1]
              val prevX = prev.xNorm * w
              val prevY = prev.yNorm * h
              path.quadraticTo(prevX, prevY, (prevX + px) / 2f, (prevY + py) / 2f)
            }
          }
          path.lineTo(pts.last().xNorm * w, pts.last().yNorm * h)
          drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }
      }

      strokes.forEach { stroke ->
        renderStroke(stroke.points, stroke.colorArgb, stroke.strokeWidthFraction)
      }
      if (activePoints.isNotEmpty()) {
        renderStroke(activePoints, latestColor, 0.014f)
      }
    }
  }
}

@Composable
private fun InkColorSwatch(
  colorArgb: Int,
  selected: Boolean,
  label: String,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ringColor =
    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .clickable(enabled = enabled, onClick = onClick)
        .semantics { contentDescription = label }
        .padding(6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(28.dp)
          .clip(CircleShape)
          .border(width = if (selected) 2.5.dp else 1.dp, color = ringColor, shape = CircleShape)
          .padding(4.dp)
          .clip(CircleShape)
          .background(Color(colorArgb)),
    )
  }
}

@Composable
private fun InteractivePdfSignatureOverlay(
  pagePreviewBitmap: Bitmap,
  pageWidth: Int,
  pageHeight: Int,
  signatureBitmap: Bitmap?,
  centerXNorm: Float,
  centerYNorm: Float,
  widthFraction: Float,
  enabled: Boolean,
  onDragDelta: (dxNorm: Float, dyNorm: Float) -> Unit,
  onTapPosition: (xNorm: Float, yNorm: Float) -> Unit,
) {
  val pageImageBitmap = remember(pagePreviewBitmap) { pagePreviewBitmap.asImageBitmap() }
  val pageAspect =
    remember(pageWidth, pageHeight) {
      pageWidth.toFloat().coerceAtLeast(1f) / pageHeight.toFloat().coerceAtLeast(1f)
    }
  val sigImageBitmap = remember(signatureBitmap) { signatureBitmap?.asImageBitmap() }
  val latestEnabled by rememberUpdatedState(enabled)

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(max = 360.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(8.dp),
    contentAlignment = Alignment.Center,
  ) {
    BoxWithConstraints(
      modifier =
        Modifier.aspectRatio(pageAspect, matchHeightConstraintsFirst = pageAspect < 1f)
          .fillMaxWidth()
          .background(Color.White)
          .border(DocuMateTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant)
          .pointerInput(signatureBitmap != null) {
            detectTapGestures { offset ->
              if (!latestEnabled || size.width <= 0 || size.height <= 0) return@detectTapGestures
              onTapPosition(
                (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                (offset.y / size.height.toFloat()).coerceIn(0f, 1f),
              )
            }
          }
          .testTag("sign_pdf_page_preview_box"),
    ) {
      val density = LocalDensity.current
      val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
      val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

      Image(
        bitmap = pageImageBitmap,
        contentDescription = stringResource(R.string.cd_pdf_page_preview),
        contentScale = ContentScale.FillBounds,
        modifier = Modifier.fillMaxSize(),
      )

      if (signatureBitmap != null && sigImageBitmap != null) {
        val sigAspect =
          signatureBitmap.width.toFloat().coerceAtLeast(1f) /
            signatureBitmap.height.toFloat().coerceAtLeast(1f)
        val box =
          PdfSignaturePlacementHelper.computeVisualPlacementBox(
            centerXNorm = centerXNorm,
            centerYNorm = centerYNorm,
            widthFraction = widthFraction,
            signatureAspectRatio = sigAspect,
            pageAspectRatio = pageAspect,
          )
        val boxPxW = (box.widthNorm * containerW).roundToInt().coerceAtLeast(12)
        val boxPxH = (box.heightNorm * containerH).roundToInt().coerceAtLeast(12)
        val boxDpW = with(density) { boxPxW.toDp() }
        val boxDpH = with(density) { boxPxH.toDp() }
        val offsetPxX = (box.leftNorm * containerW).roundToInt()
        val offsetPxY = (box.topNorm * containerH).roundToInt()

        Box(
          modifier =
            Modifier.offset { IntOffset(offsetPxX, offsetPxY) }
              .size(width = boxDpW, height = boxDpH)
              .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
              .background(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f),
                RoundedCornerShape(4.dp),
              )
              .pointerInput(containerW, containerH) {
                detectDragGestures { change, dragAmount ->
                  if (!latestEnabled) return@detectDragGestures
                  change.consume()
                  onDragDelta(dragAmount.x / containerW, dragAmount.y / containerH)
                }
              }
              .testTag("signature_drag_overlay"),
        ) {
          Image(
            bitmap = sigImageBitmap,
            contentDescription = stringResource(R.string.cd_signature_image_preview),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}
