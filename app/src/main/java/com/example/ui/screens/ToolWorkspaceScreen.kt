package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DocuTool
import com.example.domain.model.ToolId
import com.example.ui.theme.DocuMateTokens
import com.example.ui.workspace.CompressImageWorkspace
import com.example.ui.workspace.CompressPdfWorkspace
import com.example.ui.workspace.ConvertFormatWorkspace
import com.example.ui.workspace.CropImageWorkspace
import com.example.ui.workspace.ImageToPdfWorkspace
import com.example.ui.workspace.MergePdfWorkspace
import com.example.ui.workspace.PassportPhotoWorkspace
import com.example.ui.workspace.PdfToImageWorkspace
import com.example.ui.workspace.ResizeImageWorkspace
import com.example.ui.workspace.SignPdfWorkspace
import com.example.ui.workspace.SplitPdfWorkspace

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolWorkspaceScreen(
  tool: DocuTool,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier.fillMaxSize().testTag("tool_workspace_screen"),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      Column {
        TopAppBar(
          title = {
            Text(
              text = stringResource(tool.titleRes),
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.testTag("workspace_tool_title"),
            )
          },
          navigationIcon = {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier.testTag("workspace_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_navigate_back),
                tint = MaterialTheme.colorScheme.onBackground,
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background,
              titleContentColor = MaterialTheme.colorScheme.onBackground,
            ),
        )
        HorizontalDivider(
          thickness = DocuMateTokens.BorderWidth,
          color = MaterialTheme.colorScheme.outlineVariant,
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState()),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 640.dp)
            .padding(DocuMateTokens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(DocuMateTokens.ItemSpacing),
      ) {
        when (tool.id) {
          ToolId.IMAGE_TO_PDF -> ImageToPdfWorkspace()
          ToolId.COMPRESS_PDF -> CompressPdfWorkspace()
          ToolId.MERGE_PDF -> MergePdfWorkspace()
          ToolId.SPLIT_PDF -> SplitPdfWorkspace()
          ToolId.PDF_TO_IMAGE -> PdfToImageWorkspace()
          ToolId.SIGN_ON_PDF -> SignPdfWorkspace()
          ToolId.COMPRESS_IMAGE -> CompressImageWorkspace()
          ToolId.RESIZE_IMAGE -> ResizeImageWorkspace()
          ToolId.CROP_IMAGE -> CropImageWorkspace()
          ToolId.CONVERT_IMAGE_FORMAT -> ConvertFormatWorkspace()
          ToolId.PASSPORT_PHOTO_SIGNATURE -> PassportPhotoWorkspace()
        }
      }
    }
  }
}
