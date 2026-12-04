package com.example.image

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.example.R
import com.example.storage.FileMetadata
import java.io.File

enum class CompressionMode {
  QUALITY,
  TARGET_SIZE,
}

enum class QualityPreset(val quality: Int) {
  LOW(35),
  MEDIUM(65),
  HIGH(85),
}

enum class SizeUnit(val label: String, val multiplierBytes: Long) {
  KB("KB", 1024L),
  MB("MB", 1024L * 1024L),
}

data class ResizePreset(
  val label: String,
  @StringRes val labelRes: Int,
  val width: Int,
  val height: Int,
)

object ResizePresets {
  val common: List<ResizePreset> =
    listOf(
      ResizePreset("Passport (600×600)", R.string.resize_preset_passport, 600, 600),
      ResizePreset("Signature (300×100)", R.string.resize_preset_signature, 300, 100),
      ResizePreset("HD (1280×720)", R.string.resize_preset_hd, 1280, 720),
      ResizePreset("Full HD (1920×1080)", R.string.resize_preset_full_hd, 1920, 1080),
    )
}

enum class CropAspectRatio(
  val label: String,
  val ratio: Float?,
  @StringRes val labelRes: Int? = null,
) {
  FREE("Free", null, R.string.crop_ratio_free),
  SQUARE("1:1", 1f),
  PORTRAIT_3_4("3:4", 3f / 4f),
  LANDSCAPE_4_3("4:3", 4f / 3f),
  WIDE_16_9("16:9", 16f / 9f),
}

data class NormalizedCropRect(
  val left: Float = 0.1f,
  val top: Float = 0.1f,
  val right: Float = 0.9f,
  val bottom: Float = 0.9f,
)

enum class ImageOutputFormat(
  val label: String,
  val mimeType: String,
  val extension: String,
  val supportsQuality: Boolean,
) {
  JPG("JPG", "image/jpeg", "jpg", true),
  PNG("PNG", "image/png", "png", false),
  WEBP("WebP", "image/webp", "webp", true),
}

enum class PassportFramingMode {
  CENTER_CROP,
  FIT_WHITE,
}

data class PassportPreset(
  val id: String,
  val label: String,
  @StringRes val labelRes: Int,
  val width: Int,
  val height: Int,
  val framingMode: PassportFramingMode,
  val suggestedMaxKb: Int? = null,
)

object PassportPresets {
  val common: List<PassportPreset> =
    listOf(
      PassportPreset(
        id = "passport_square",
        label = "Passport (600×600)",
        labelRes = R.string.passport_preset_square,
        width = 600,
        height = 600,
        framingMode = PassportFramingMode.CENTER_CROP,
        suggestedMaxKb = 200,
      ),
      PassportPreset(
        id = "id_35x45",
        label = "ID Photo (413×531)",
        labelRes = R.string.passport_preset_id,
        width = 413,
        height = 531,
        framingMode = PassportFramingMode.CENTER_CROP,
        suggestedMaxKb = 100,
      ),
      PassportPreset(
        id = "stamp_20x25",
        label = "Stamp Photo (236×295)",
        labelRes = R.string.passport_preset_stamp,
        width = 236,
        height = 295,
        framingMode = PassportFramingMode.CENTER_CROP,
        suggestedMaxKb = 50,
      ),
      PassportPreset(
        id = "signature_standard",
        label = "Signature (300×100)",
        labelRes = R.string.passport_preset_signature,
        width = 300,
        height = 100,
        framingMode = PassportFramingMode.FIT_WHITE,
        suggestedMaxKb = 50,
      ),
      PassportPreset(
        id = "signature_compact",
        label = "Compact Sign (256×64)",
        labelRes = R.string.passport_preset_compact_sign,
        width = 256,
        height = 64,
        framingMode = PassportFramingMode.FIT_WHITE,
        suggestedMaxKb = 30,
      ),
    )
}

data class ImageSourceInfo(
  val metadata: FileMetadata,
  val width: Int,
  val height: Int,
  val previewBitmap: Bitmap?,
)

data class ProcessedImageResult(
  val tempFile: File,
  val mimeType: String,
  val outputExtension: String,
  val width: Int,
  val height: Int,
  val sizeBytes: Long,
  val formattedSize: String,
  val previewBitmap: Bitmap?,
  val appliedQuality: Int? = null,
)
