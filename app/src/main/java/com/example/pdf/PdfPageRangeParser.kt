package com.example.pdf

object PdfPageRangeParser {

  enum class PageRangeErrorReason {
    NO_PAGES,
    EMPTY_INPUT,
    EMPTY_COMMA,
    INVALID_RANGE_FORMAT,
    INVALID_RANGE_NUMBERS,
    RANGE_OUT_OF_BOUNDS,
    RANGE_INVERTED,
    INVALID_PAGE_NUMBER,
    PAGE_OUT_OF_BOUNDS,
    EMPTY_SELECTION,
  }

  class PageRangeValidationException(
    val reason: PageRangeErrorReason,
    val token: String = "",
    val totalPages: Int = 0,
    message: String,
  ) : IllegalArgumentException(message)

  /**
   * Parses 1-based page numbers and inclusive ranges like `"1-3, 5, 8-10"` within [1..totalPages].
   * Preserves order of appearance while deduplicating repeated pages.
   */
  fun parse(rawInput: String, totalPages: Int): Result<List<Int>> {
    if (totalPages <= 0) {
      return Result.failure(
        PageRangeValidationException(
          reason = PageRangeErrorReason.NO_PAGES,
          totalPages = totalPages,
          message = "PDF has no readable pages.",
        ),
      )
    }
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return Result.failure(
        PageRangeValidationException(
          reason = PageRangeErrorReason.EMPTY_INPUT,
          totalPages = totalPages,
          message = "Enter at least one page number or range (e.g. 1-3, 5).",
        ),
      )
    }

    val tokens = trimmed.split(",")
    val selected = LinkedHashSet<Int>()

    for (rawToken in tokens) {
      val token = rawToken.trim()
      if (token.isEmpty()) {
        return Result.failure(
          PageRangeValidationException(
            reason = PageRangeErrorReason.EMPTY_COMMA,
            totalPages = totalPages,
            message = "Remove empty commas in the page selection.",
          ),
        )
      }

      if (token.contains("-")) {
        val parts = token.split("-")
        if (parts.size != 2) {
          return Result.failure(
            PageRangeValidationException(
              reason = PageRangeErrorReason.INVALID_RANGE_FORMAT,
              token = token,
              totalPages = totalPages,
              message = "Invalid range '$token'. Use start-end like 1-3.",
            ),
          )
        }
        val start = parts[0].trim().toIntOrNull()
        val end = parts[1].trim().toIntOrNull()
        if (start == null || end == null) {
          return Result.failure(
            PageRangeValidationException(
              reason = PageRangeErrorReason.INVALID_RANGE_NUMBERS,
              token = token,
              totalPages = totalPages,
              message = "Invalid page numbers in range '$token'.",
            ),
          )
        }
        if (start < 1 || end > totalPages) {
          return Result.failure(
            PageRangeValidationException(
              reason = PageRangeErrorReason.RANGE_OUT_OF_BOUNDS,
              token = token,
              totalPages = totalPages,
              message = "Range '$token' is out of bounds (1–$totalPages).",
            ),
          )
        }
        if (start > end) {
          return Result.failure(
            PageRangeValidationException(
              reason = PageRangeErrorReason.RANGE_INVERTED,
              token = token,
              totalPages = totalPages,
              message = "Range '$token' must start at or before its end page.",
            ),
          )
        }
        for (page in start..end) {
          selected.add(page)
        }
      } else {
        val singlePage = token.toIntOrNull()
          ?: return Result.failure(
            PageRangeValidationException(
              reason = PageRangeErrorReason.INVALID_PAGE_NUMBER,
              token = token,
              totalPages = totalPages,
              message = "Invalid page number '$token'.",
            ),
          )
        if (singlePage !in 1..totalPages) {
          return Result.failure(
            PageRangeValidationException(
              reason = PageRangeErrorReason.PAGE_OUT_OF_BOUNDS,
              token = singlePage.toString(),
              totalPages = totalPages,
              message = "Page $singlePage is out of bounds (1–$totalPages).",
            ),
          )
        }
        selected.add(singlePage)
      }
    }

    if (selected.isEmpty()) {
      return Result.failure(
        PageRangeValidationException(
          reason = PageRangeErrorReason.EMPTY_SELECTION,
          totalPages = totalPages,
          message = "Select at least one page.",
        ),
      )
    }

    return Result.success(selected.toList())
  }

  fun <T> moveItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) {
      return items
    }
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable.toList()
  }

  fun computeFitPagePoints(
    imageWidthPx: Int,
    imageHeightPx: Int,
    longestSidePt: Float = 842f,
  ): Pair<Float, Float> {
    val safeW = imageWidthPx.coerceAtLeast(1).toFloat()
    val safeH = imageHeightPx.coerceAtLeast(1).toFloat()
    val maxSide = maxOf(safeW, safeH)
    val scale = longestSidePt / maxSide
    return (safeW * scale).coerceAtLeast(72f) to (safeH * scale).coerceAtLeast(72f)
  }
}
