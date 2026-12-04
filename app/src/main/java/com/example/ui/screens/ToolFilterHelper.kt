package com.example.ui.screens

import com.example.domain.model.DocuTool
import com.example.domain.model.DocuToolsCatalog
import com.example.domain.model.ToolCategory

enum class ToolFilterOption(val category: ToolCategory?) {
  ALL(null),
  PDF(ToolCategory.PDF),
  IMAGE(ToolCategory.IMAGE),
}

object ToolFilterHelper {
  fun filter(
    tools: List<DocuTool> = DocuToolsCatalog.allTools,
    query: String = "",
    filterOption: ToolFilterOption = ToolFilterOption.ALL,
    localizedTitleProvider: ((DocuTool) -> String)? = null,
  ): List<DocuTool> {
    val trimmedQuery = query.trim()
    return tools.filter { tool ->
      val matchesCategory =
        filterOption.category == null || tool.category == filterOption.category
      val localizedTitle = localizedTitleProvider?.invoke(tool)
      val matchesQuery =
        trimmedQuery.isEmpty() ||
          tool.title.contains(trimmedQuery, ignoreCase = true) ||
          (localizedTitle != null && localizedTitle.contains(trimmedQuery, ignoreCase = true))
      matchesCategory && matchesQuery
    }
  }
}
