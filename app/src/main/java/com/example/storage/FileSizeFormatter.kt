package com.example.storage

import java.util.Locale

object FileSizeFormatter {
  private const val BYTES_PER_KB = 1024L
  private const val BYTES_PER_MB = BYTES_PER_KB * 1024L

  fun format(sizeBytes: Long?): String {
    if (sizeBytes == null || sizeBytes < 0L) {
      return "Unknown size"
    }
    return when {
      sizeBytes < BYTES_PER_KB -> "$sizeBytes B"
      sizeBytes < BYTES_PER_MB -> {
        val kb = sizeBytes.toDouble() / BYTES_PER_KB
        String.format(Locale.US, "%.1f KB", kb)
      }
      else -> {
        val mb = sizeBytes.toDouble() / BYTES_PER_MB
        String.format(Locale.US, "%.2f MB", mb)
      }
    }
  }
}
