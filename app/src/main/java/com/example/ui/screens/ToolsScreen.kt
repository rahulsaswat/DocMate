package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DocuToolsCatalog
import com.example.domain.model.ToolCategory
import com.example.domain.model.ToolId
import com.example.ui.components.DocuMateRedHeaderCard
import com.example.ui.components.DocuMateSearchBar
import com.example.ui.components.DocuMateSectionHeader
import com.example.ui.components.ToolListCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun ToolsScreen(
  onToolClick: (ToolId) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var selectedFilter by rememberSaveable { mutableStateOf(ToolFilterOption.ALL) }

  val filteredTools =
    ToolFilterHelper.filter(
      tools = DocuToolsCatalog.allTools,
      query = searchQuery,
      filterOption = selectedFilter,
      localizedTitleProvider = { tool -> context.getString(tool.titleRes) },
    )
  val pdfMatches = filteredTools.filter { it.category == ToolCategory.PDF }
  val imageMatches = filteredTools.filter { it.category == ToolCategory.IMAGE }

  Box(
    modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("tools_screen"),
      contentPadding = PaddingValues(DocuMateTokens.ScreenPadding),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        DocuMateRedHeaderCard {
          Text(
            text = stringResource(R.string.tools_screen_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
          )
          DocuMateSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = stringResource(R.string.search_tools_placeholder),
            containerColor = MaterialTheme.colorScheme.surface,
            borderColor = Color.Transparent,
            modifier = Modifier.testTag("tools_search_input"),
          )
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ToolFilterOption.entries.forEach { option ->
            val labelRes =
              when (option) {
                ToolFilterOption.ALL -> R.string.filter_all
                ToolFilterOption.PDF -> R.string.filter_pdf
                ToolFilterOption.IMAGE -> R.string.filter_image
              }
            CategoryFilterChip(
              label = stringResource(labelRes),
              selected = selectedFilter == option,
              onClick = { selectedFilter = option },
              modifier = Modifier.testTag("filter_chip_${option.name.lowercase()}"),
            )
          }
        }
      }

      if (filteredTools.isEmpty()) {
        item {
          EmptyToolsSearchCard(testTag = "tools_empty_search")
        }
      } else {
        if (pdfMatches.isNotEmpty()) {
          item {
            DocuMateSectionHeader(
              icon = Icons.Outlined.PictureAsPdf,
              title = stringResource(R.string.section_pdf_tools),
              badgeText = stringResource(R.string.home_tools_count_format, pdfMatches.size),
            )
          }
          items(items = pdfMatches, key = { it.id.name }) { tool ->
            ToolListCard(tool = tool, onClick = { onToolClick(tool.id) })
          }
        }

        if (imageMatches.isNotEmpty()) {
          item {
            DocuMateSectionHeader(
              icon = Icons.Outlined.Image,
              title = stringResource(R.string.section_image_tools),
              badgeText = stringResource(R.string.home_tools_count_format, imageMatches.size),
              modifier = Modifier.padding(top = if (pdfMatches.isNotEmpty()) 6.dp else 0.dp),
            )
          }
          items(items = imageMatches, key = { it.id.name }) { tool ->
            ToolListCard(tool = tool, onClick = { onToolClick(tool.id) })
          }
        }
      }
    }
  }
}

@Composable
private fun CategoryFilterChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val containerColor =
    if (selected) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.surface
    }
  val borderColor =
    if (selected) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.outlineVariant
    }
  val contentColor =
    if (selected) {
      MaterialTheme.colorScheme.onPrimary
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize(),
    shape = RoundedCornerShape(999.dp),
    color = containerColor,
    border = BorderStroke(DocuMateTokens.BorderWidth, borderColor),
    shadowElevation = 0.dp,
    tonalElevation = 0.dp,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      color = contentColor,
      modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
    )
  }
}
