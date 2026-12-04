package com.example.storage

import android.net.Uri

data class FileMetadata(
  val uri: Uri,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long?,
  val formattedSize: String = FileSizeFormatter.format(sizeBytes),
)
