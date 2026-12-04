package com.example.pdf

import android.graphics.Bitmap
import com.example.storage.FileMetadata
import java.io.File

data class PdfSourceInfo(
  val metadata: FileMetadata,
  val pageCount: Int,
)

data class SelectedImageItem(
  val id: String,
  val metadata: FileMetadata,
  val width: Int,
  val height: Int,
  val thumbnail: Bitmap?,
)

enum class PdfPageSizeOption {
  A4,
  LETTER,
  FIT_IMAGE,
}

enum class PdfOrientationOption {
  PORTRAIT,
  LANDSCAPE,
}

enum class PdfCompressionLevel(
  val maxImageDimension: Int,
  val jpegQualityPercent: Int,
  val stripMetadata: Boolean,
) {
  LOW(maxImageDimension = 2200, jpegQualityPercent = 82, stripMetadata = false),
  MEDIUM(maxImageDimension = 1500, jpegQualityPercent = 58, stripMetadata = true),
  HIGH(maxImageDimension = 1000, jpegQualityPercent = 38, stripMetadata = true),
}

enum class SplitMode {
  EXTRACT_SINGLE_PDF,
  SPLIT_SEPARATE_FILES,
}

enum class PdfPageSelectionMode {
  ALL_PAGES,
  CUSTOM_RANGE,
}

enum class PdfImageExportFormat(
  val label: String,
  val mimeType: String,
  val extension: String,
) {
  PNG(label = "PNG", mimeType = "image/png", extension = "png"),
  JPG(label = "JPG", mimeType = "image/jpeg", extension = "jpg"),
}

data class ProcessedPdfOutputFile(
  val tempFile: File,
  val displayName: String,
  val pageCount: Int,
  val sizeBytes: Long,
  val formattedSize: String,
  val mimeType: String = "application/pdf",
  val outputExtension: String = "pdf",
  val previewBitmap: Bitmap? = null,
)

enum class SignatureInputMode {
  DRAW,
  UPLOAD_IMAGE,
}

data class SignaturePoint(
  val xNorm: Float,
  val yNorm: Float,
)

data class SignatureStroke(
  val points: List<SignaturePoint>,
  val colorArgb: Int,
  val strokeWidthFraction: Float = 0.014f,
)

data class PdfPagePreview(
  val pageNumber: Int,
  val bitmap: Bitmap,
  val width: Int,
  val height: Int,
)

data class SignaturePlacementBox(
  val leftNorm: Float,
  val topNorm: Float,
  val widthNorm: Float,
  val heightNorm: Float,
  val centerXNorm: Float,
  val centerYNorm: Float,
)

data class PdfMatrixCoefficients(
  val a: Float,
  val b: Float,
  val c: Float,
  val d: Float,
  val tx: Float,
  val ty: Float,
)
