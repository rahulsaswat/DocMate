package com.example.domain.model

import androidx.annotation.StringRes
import com.example.R

enum class ToolCategory(val displayTitle: String) {
  PDF("PDF Tools"),
  IMAGE("Image Tools"),
}

enum class ToolId {
  // PDF Tools
  IMAGE_TO_PDF,
  COMPRESS_PDF,
  MERGE_PDF,
  SPLIT_PDF,
  PDF_TO_IMAGE,
  SIGN_ON_PDF,

  // Image Tools
  COMPRESS_IMAGE,
  RESIZE_IMAGE,
  CROP_IMAGE,
  CONVERT_IMAGE_FORMAT,
  PASSPORT_PHOTO_SIGNATURE,
}

data class DocuTool(
  val id: ToolId,
  val category: ToolCategory,
  val title: String,
  val shortDescription: String,
  @StringRes val titleRes: Int,
  @StringRes val descriptionRes: Int,
  val supportedInputMimeTypes: List<String>,
  val defaultOutputMimeType: String,
  val defaultOutputExtension: String,
  val allowsMultipleInputs: Boolean,
)

object DocuToolsCatalog {
  private val imageMimeTypes = listOf("image/jpeg", "image/png", "image/webp")
  private val pdfMimeTypes = listOf("application/pdf")

  val allTools: List<DocuTool> =
    listOf(
      // 6 PDF Tools
      DocuTool(
        id = ToolId.IMAGE_TO_PDF,
        category = ToolCategory.PDF,
        title = "Image to PDF",
        shortDescription = "Combine one or more local images into a PDF document.",
        titleRes = R.string.tool_image_to_pdf_title,
        descriptionRes = R.string.tool_image_to_pdf_desc,
        supportedInputMimeTypes = imageMimeTypes,
        defaultOutputMimeType = "application/pdf",
        defaultOutputExtension = "pdf",
        allowsMultipleInputs = true,
      ),
      DocuTool(
        id = ToolId.COMPRESS_PDF,
        category = ToolCategory.PDF,
        title = "Compress PDF",
        shortDescription = "Reduce PDF file size while keeping pages legible.",
        titleRes = R.string.tool_compress_pdf_title,
        descriptionRes = R.string.tool_compress_pdf_desc,
        supportedInputMimeTypes = pdfMimeTypes,
        defaultOutputMimeType = "application/pdf",
        defaultOutputExtension = "pdf",
        allowsMultipleInputs = false,
      ),
      DocuTool(
        id = ToolId.MERGE_PDF,
        category = ToolCategory.PDF,
        title = "Merge PDF",
        shortDescription = "Join multiple PDF files into a single ordered document.",
        titleRes = R.string.tool_merge_pdf_title,
        descriptionRes = R.string.tool_merge_pdf_desc,
        supportedInputMimeTypes = pdfMimeTypes,
        defaultOutputMimeType = "application/pdf",
        defaultOutputExtension = "pdf",
        allowsMultipleInputs = true,
      ),
      DocuTool(
        id = ToolId.SPLIT_PDF,
        category = ToolCategory.PDF,
        title = "Split PDF",
        shortDescription = "Extract specific pages or ranges into a new PDF.",
        titleRes = R.string.tool_split_pdf_title,
        descriptionRes = R.string.tool_split_pdf_desc,
        supportedInputMimeTypes = pdfMimeTypes,
        defaultOutputMimeType = "application/pdf",
        defaultOutputExtension = "pdf",
        allowsMultipleInputs = false,
      ),
      DocuTool(
        id = ToolId.PDF_TO_IMAGE,
        category = ToolCategory.PDF,
        title = "PDF to Image",
        shortDescription = "Render PDF pages as standalone image files.",
        titleRes = R.string.tool_pdf_to_image_title,
        descriptionRes = R.string.tool_pdf_to_image_desc,
        supportedInputMimeTypes = pdfMimeTypes,
        defaultOutputMimeType = "image/png",
        defaultOutputExtension = "png",
        allowsMultipleInputs = false,
      ),
      DocuTool(
        id = ToolId.SIGN_ON_PDF,
        category = ToolCategory.PDF,
        title = "Sign on PDF",
        shortDescription = "Draw or upload a signature and place it on any PDF page.",
        titleRes = R.string.tool_sign_on_pdf_title,
        descriptionRes = R.string.tool_sign_on_pdf_desc,
        supportedInputMimeTypes = pdfMimeTypes,
        defaultOutputMimeType = "application/pdf",
        defaultOutputExtension = "pdf",
        allowsMultipleInputs = false,
      ),

      // 5 Image Tools
      DocuTool(
        id = ToolId.COMPRESS_IMAGE,
        category = ToolCategory.IMAGE,
        title = "Compress Image",
        shortDescription = "Shrink image file size with adjustable quality.",
        titleRes = R.string.tool_compress_image_title,
        descriptionRes = R.string.tool_compress_image_desc,
        supportedInputMimeTypes = imageMimeTypes,
        defaultOutputMimeType = "image/jpeg",
        defaultOutputExtension = "jpg",
        allowsMultipleInputs = false,
      ),
      DocuTool(
        id = ToolId.RESIZE_IMAGE,
        category = ToolCategory.IMAGE,
        title = "Resize Image",
        shortDescription = "Scale image dimensions to exact pixels or presets.",
        titleRes = R.string.tool_resize_image_title,
        descriptionRes = R.string.tool_resize_image_desc,
        supportedInputMimeTypes = imageMimeTypes,
        defaultOutputMimeType = "image/jpeg",
        defaultOutputExtension = "jpg",
        allowsMultipleInputs = false,
      ),
      DocuTool(
        id = ToolId.CROP_IMAGE,
        category = ToolCategory.IMAGE,
        title = "Crop Image",
        shortDescription = "Trim image framing to custom or fixed aspect ratios.",
        titleRes = R.string.tool_crop_image_title,
        descriptionRes = R.string.tool_crop_image_desc,
        supportedInputMimeTypes = imageMimeTypes,
        defaultOutputMimeType = "image/png",
        defaultOutputExtension = "png",
        allowsMultipleInputs = false,
      ),
      DocuTool(
        id = ToolId.CONVERT_IMAGE_FORMAT,
        category = ToolCategory.IMAGE,
        title = "Convert Image Format",
        shortDescription = "Convert between JPEG, PNG, and WEBP locally.",
        titleRes = R.string.tool_convert_image_format_title,
        descriptionRes = R.string.tool_convert_image_format_desc,
        supportedInputMimeTypes = imageMimeTypes,
        defaultOutputMimeType = "image/png",
        defaultOutputExtension = "png",
        allowsMultipleInputs = false,
      ),
      DocuTool(
        id = ToolId.PASSPORT_PHOTO_SIGNATURE,
        category = ToolCategory.IMAGE,
        title = "Passport Photo & Signature",
        shortDescription = "Prepare standardized ID photo and signature cutouts.",
        titleRes = R.string.tool_passport_photo_signature_title,
        descriptionRes = R.string.tool_passport_photo_signature_desc,
        supportedInputMimeTypes = imageMimeTypes,
        defaultOutputMimeType = "image/jpeg",
        defaultOutputExtension = "jpg",
        allowsMultipleInputs = false,
      ),
    )

  val pdfTools: List<DocuTool> = allTools.filter { it.category == ToolCategory.PDF }

  val imageTools: List<DocuTool> = allTools.filter { it.category == ToolCategory.IMAGE }

  fun findById(id: ToolId): DocuTool =
    allTools.first { it.id == id }
}
