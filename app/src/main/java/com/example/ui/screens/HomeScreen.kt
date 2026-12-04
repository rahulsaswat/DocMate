package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DocuTool
import com.example.domain.model.DocuToolsCatalog
import com.example.domain.model.ToolId
import com.example.ui.components.DocuMateHairlineCard
import com.example.ui.components.DocuMateRedHeaderCard
import com.example.ui.components.DocuMateSearchBar
import com.example.ui.components.DocuMateSectionHeader
import com.example.ui.components.ToolGridCard
import com.example.ui.theme.DocuMateTokens

@Composable
fun HomeScreen(
  onToolClick: (ToolId) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var searchQuery by rememberSaveable { mutableStateOf("") }

  val matchingPdfTools =
    ToolFilterHelper.filter(
      tools = DocuToolsCatalog.pdfTools,
      query = searchQuery,
      filterOption = ToolFilterOption.PDF,
      localizedTitleProvider = { tool -> context.getString(tool.titleRes) },
    )
  val matchingImageTools =
    ToolFilterHelper.filter(
      tools = DocuToolsCatalog.imageTools,
      query = searchQuery,
      filterOption = ToolFilterOption.IMAGE,
      localizedTitleProvider = { tool -> context.getString(tool.titleRes) },
    )

  BoxWithConstraints(
    modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    val gridColumns =
      when {
        maxWidth < 330.dp -> 2
        maxWidth <= 540.dp -> 3
        else -> 4
      }
    val pdfRows = matchingPdfTools.chunked(gridColumns)
    val imageRows = matchingImageTools.chunked(gridColumns)

    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("home_screen"),
      contentPadding = PaddingValues(DocuMateTokens.ScreenPadding),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        HomeTopHeader(
          searchQuery = searchQuery,
          onSearchQueryChange = { searchQuery = it },
        )
      }

      item {
        HomeUtilityBannerCard()
      }

      if (matchingPdfTools.isEmpty() && matchingImageTools.isEmpty()) {
        item {
          EmptyToolsSearchCard(testTag = "home_empty_search")
        }
      } else {
        if (matchingPdfTools.isNotEmpty()) {
          item {
            DocuMateSectionHeader(
              icon = Icons.Outlined.PictureAsPdf,
              title = stringResource(R.string.home_section_pdf_tools),
              badgeText = stringResource(R.string.home_tools_count_format, matchingPdfTools.size),
              modifier = Modifier.testTag("home_section_pdf_tools"),
            )
          }
          items(items = pdfRows, key = { row -> "pdf_${row.first().id.name}" }) { rowTools ->
            ToolGridRow(
              rowTools = rowTools,
              columns = gridColumns,
              onToolClick = onToolClick,
            )
          }
        }

        if (matchingImageTools.isNotEmpty()) {
          item {
            DocuMateSectionHeader(
              icon = Icons.Outlined.Image,
              title = stringResource(R.string.home_section_image_tools),
              badgeText = stringResource(R.string.home_tools_count_format, matchingImageTools.size),
              modifier =
                Modifier.padding(top = if (matchingPdfTools.isNotEmpty()) 6.dp else 0.dp)
                  .testTag("home_section_image_tools"),
            )
          }
          items(items = imageRows, key = { row -> "image_${row.first().id.name}" }) { rowTools ->
            ToolGridRow(
              rowTools = rowTools,
              columns = gridColumns,
              onToolClick = onToolClick,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HomeTopHeader(
  searchQuery: String,
  onSearchQueryChange: (String) -> Unit,
) {
  DocuMateRedHeaderCard {
    Row(
      modifier = Modifier.fillMaxWidth().testTag("documate_header_mark"),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(11.dp),
        color = Color.White,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Image(
            painter = painterResource(id = R.drawable.ic_documate_mark),
            contentDescription = stringResource(R.string.cd_documate_logo),
            modifier = Modifier.size(26.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(R.string.home_header_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White.copy(alpha = 0.90f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    DocuMateSearchBar(
      query = searchQuery,
      onQueryChange = onSearchQueryChange,
      placeholder = stringResource(R.string.search_tools_placeholder),
      containerColor = MaterialTheme.colorScheme.surface,
      borderColor = Color.Transparent,
      modifier = Modifier.testTag("home_search_input"),
    )
  }
}

@Composable
private fun HomeUtilityBannerCard() {
  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surface,
    borderColor = MaterialTheme.colorScheme.outlineVariant,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(
            Brush.horizontalGradient(
              colors =
                listOf(
                  MaterialTheme.colorScheme.surface,
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                ),
            ),
          )
          .padding(horizontal = 14.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = stringResource(R.string.home_prompt_heading),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.testTag("home_prompt_heading"),
        )
        Text(
          text = stringResource(R.string.home_utility_banner_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Box(
        modifier =
          Modifier.size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.Description,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
      }
    }
  }
}

@Composable
fun EmptyToolsSearchCard(
  testTag: String,
  modifier: Modifier = Modifier,
) {
  DocuMateHairlineCard(
    containerColor = MaterialTheme.colorScheme.surfaceVariant,
    modifier = modifier.testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.SearchOff,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }
      Text(
        text = stringResource(R.string.no_matching_tools),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun ToolGridRow(
  rowTools: List<DocuTool>,
  columns: Int,
  onToolClick: (ToolId) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    rowTools.forEach { tool ->
      ToolGridCard(
        tool = tool,
        onClick = { onToolClick(tool.id) },
        modifier = Modifier.weight(1f),
      )
    }
    repeat((columns - rowTools.size).coerceAtLeast(0)) {
      Spacer(modifier = Modifier.weight(1f))
    }
  }
}
