package com.example.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.storage.FileSizeFormatter
import com.example.storage.SafStorageHelper
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ImageProcessor(
  context: Context,
  private val safStorageHelper: SafStorageHelper,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val appContext: Context = context.applicationContext

  suspend fun loadImageSource(uri: Uri): Result<ImageSourceInfo> =
    runSafely {
      val metadata = safStorageHelper.readFileMetadata(uri).getOrThrow()
      val bounds = readImageBounds(uri)
      val preview = decodeBoundedBitmap(uri, maxDimension = PREVIEW_MAX_DIMENSION)

      ImageSourceInfo(
        metadata = metadata,
        width = bounds.width,
        height = bounds.height,
        previewBitmap = preview,
      )
    }

  suspend fun compressByQuality(
    sourceUri: Uri,
    quality: Int,
  ): Result<ProcessedImageResult> =
    runSafely {
      withContext(ioDispatcher) {
        val clampedQuality = quality.coerceIn(MIN_JPEG_QUALITY, MAX_JPEG_QUALITY)
        val decoded = decodeBoundedBitmap(sourceUri, maxDimension = PROCESSING_MAX_DIMENSION)
        val jpegReady = ensureOpaqueForJpeg(decoded)
        if (jpegReady !== decoded) {
          decoded.recycle()
        }

        val tempFile = safStorageHelper.createUniqueTempFile("compressed", "jpg").getOrThrow()
        try {
          FileOutputStream(tempFile).use { fos ->
            if (!jpegReady.compress(Bitmap.CompressFormat.JPEG, clampedQuality, fos)) {
              throw IOException("Failed to compress image.")
            }
            fos.flush()
          }
          val resultWidth = jpegReady.width
          val resultHeight = jpegReady.height
          jpegReady.recycle()

          val preview = decodeBoundedFileBitmap(tempFile, PREVIEW_MAX_DIMENSION)
          val sizeBytes = tempFile.length()

          ProcessedImageResult(
            tempFile = tempFile,
            mimeType = "image/jpeg",
            outputExtension = "jpg",
            width = resultWidth,
            height = resultHeight,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            previewBitmap = preview,
            appliedQuality = clampedQuality,
          )
        } catch (t: Throwable) {
          if (!jpegReady.isRecycled) jpegReady.recycle()
          tempFile.delete()
          throw t
        }
      }
    }

  suspend fun compressToTargetSize(
    sourceUri: Uri,
    targetBytes: Long,
  ): Result<ProcessedImageResult> =
    runSafely {
      require(targetBytes > 0L) { "Target file size must be greater than zero." }

      withContext(ioDispatcher) {
        val decoded = decodeBoundedBitmap(sourceUri, maxDimension = PROCESSING_MAX_DIMENSION)
        var workingBitmap = ensureOpaqueForJpeg(decoded)
        if (workingBitmap !== decoded) {
          decoded.recycle()
        }

        val tempFile = safStorageHelper.createUniqueTempFile("compressed_target", "jpg").getOrThrow()
        try {
          var bestBytes: ByteArray? = null
          var bestQuality = MIN_JPEG_QUALITY
          var bestWidth = workingBitmap.width
          var bestHeight = workingBitmap.height

          for (scaleStep in 0..MAX_SCALE_STEPS) {
            val searchResult = binarySearchQuality(workingBitmap, targetBytes)
            if (searchResult != null) {
              bestBytes = searchResult.bytes
              bestQuality = searchResult.quality
              bestWidth = workingBitmap.width
              bestHeight = workingBitmap.height
              break
            }

            val lowestAtStep = compressToByteArray(workingBitmap, MIN_JPEG_QUALITY)
            if (bestBytes == null || lowestAtStep.size < bestBytes.size) {
              bestBytes = lowestAtStep
              bestQuality = MIN_JPEG_QUALITY
              bestWidth = workingBitmap.width
              bestHeight = workingBitmap.height
            }

            val nextWidth = (workingBitmap.width * SCALE_DOWN_FACTOR).roundToInt()
            val nextHeight = (workingBitmap.height * SCALE_DOWN_FACTOR).roundToInt()
            if (nextWidth < MIN_SCALED_DIMENSION || nextHeight < MIN_SCALED_DIMENSION) {
              break
            }

            val scaled = Bitmap.createScaledBitmap(workingBitmap, nextWidth, nextHeight, true)
            if (scaled !== workingBitmap) {
              workingBitmap.recycle()
              workingBitmap = scaled
            }
          }

          if (!workingBitmap.isRecycled) {
            workingBitmap.recycle()
          }

          val finalBytes = bestBytes ?: throw IOException("Unable to compress image.")
          FileOutputStream(tempFile).use { fos ->
            fos.write(finalBytes)
            fos.flush()
          }

          val preview = decodeBoundedFileBitmap(tempFile, PREVIEW_MAX_DIMENSION)
          val sizeBytes = tempFile.length()

          ProcessedImageResult(
            tempFile = tempFile,
            mimeType = "image/jpeg",
            outputExtension = "jpg",
            width = bestWidth,
            height = bestHeight,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            previewBitmap = preview,
            appliedQuality = bestQuality,
          )
        } catch (t: Throwable) {
          if (!workingBitmap.isRecycled) {
            workingBitmap.recycle()
          }
          tempFile.delete()
          throw t
        }
      }
    }

  suspend fun resizeImage(
    sourceUri: Uri,
    targetWidth: Int,
    targetHeight: Int,
    sourceMimeType: String,
  ): Result<ProcessedImageResult> =
    runSafely {
      require(targetWidth in 1..MAX_RESIZE_DIMENSION && targetHeight in 1..MAX_RESIZE_DIMENSION) {
        "Target dimensions must be between 1 and $MAX_RESIZE_DIMENSION pixels."
      }

      withContext(ioDispatcher) {
        val desiredDecodeMax = max(max(targetWidth, targetHeight) * 2, PREVIEW_MAX_DIMENSION)
          .coerceAtMost(PROCESSING_MAX_DIMENSION)
        val sourceBitmap = decodeBoundedBitmap(sourceUri, maxDimension = desiredDecodeMax)
        val scaledBitmap =
          if (sourceBitmap.width == targetWidth && sourceBitmap.height == targetHeight) {
            sourceBitmap
          } else {
            Bitmap.createScaledBitmap(sourceBitmap, targetWidth, targetHeight, true).also {
              if (it !== sourceBitmap) {
                sourceBitmap.recycle()
              }
            }
          }

        val formatSpec = resolveOutputFormat(sourceMimeType)
        val outputBitmap =
          if (formatSpec.compressFormat == Bitmap.CompressFormat.JPEG) {
            ensureOpaqueForJpeg(scaledBitmap).also { opaque ->
              if (opaque !== scaledBitmap) {
                scaledBitmap.recycle()
              }
            }
          } else {
            scaledBitmap
          }

        val tempFile =
          safStorageHelper.createUniqueTempFile("resized", formatSpec.extension).getOrThrow()

        try {
          FileOutputStream(tempFile).use { fos ->
            if (!outputBitmap.compress(formatSpec.compressFormat, formatSpec.quality, fos)) {
              throw IOException("Failed to encode resized image.")
            }
            fos.flush()
          }
          outputBitmap.recycle()

          val preview = decodeBoundedFileBitmap(tempFile, PREVIEW_MAX_DIMENSION)
          val sizeBytes = tempFile.length()

          ProcessedImageResult(
            tempFile = tempFile,
            mimeType = formatSpec.mimeType,
            outputExtension = formatSpec.extension,
            width = targetWidth,
            height = targetHeight,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            previewBitmap = preview,
            appliedQuality = null,
          )
        } catch (t: Throwable) {
          if (!outputBitmap.isRecycled) outputBitmap.recycle()
          tempFile.delete()
          throw t
        }
      }
    }

  suspend fun cropImage(
    sourceUri: Uri,
    cropRect: NormalizedCropRect,
    sourceMimeType: String,
  ): Result<ProcessedImageResult> =
    runSafely {
      withContext(ioDispatcher) {
        val sourceBitmap = decodeBoundedBitmap(sourceUri, maxDimension = PROCESSING_MAX_DIMENSION)
        val pixelBounds =
          mapNormalizedCropToPixels(
            cropRect = cropRect,
            bitmapWidth = sourceBitmap.width,
            bitmapHeight = sourceBitmap.height,
          )

        val croppedBitmap =
          Bitmap.createBitmap(
            sourceBitmap,
            pixelBounds.x,
            pixelBounds.y,
            pixelBounds.width,
            pixelBounds.height,
          )

        if (croppedBitmap !== sourceBitmap && !sourceBitmap.isRecycled) {
          sourceBitmap.recycle()
        }

        val formatSpec = resolveOutputFormat(sourceMimeType)
        val outputBitmap =
          if (formatSpec.compressFormat == Bitmap.CompressFormat.JPEG) {
            ensureOpaqueForJpeg(croppedBitmap).also { opaque ->
              if (opaque !== croppedBitmap) {
                croppedBitmap.recycle()
              }
            }
          } else {
            croppedBitmap
          }

        val tempFile =
          safStorageHelper.createUniqueTempFile("cropped", formatSpec.extension).getOrThrow()

        try {
          FileOutputStream(tempFile).use { fos ->
            if (!outputBitmap.compress(formatSpec.compressFormat, formatSpec.quality, fos)) {
              throw IOException("Failed to encode cropped image.")
            }
            fos.flush()
          }
          val outWidth = outputBitmap.width
          val outHeight = outputBitmap.height
          outputBitmap.recycle()

          val preview = decodeBoundedFileBitmap(tempFile, PREVIEW_MAX_DIMENSION)
          val sizeBytes = tempFile.length()

          ProcessedImageResult(
            tempFile = tempFile,
            mimeType = formatSpec.mimeType,
            outputExtension = formatSpec.extension,
            width = outWidth,
            height = outHeight,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            previewBitmap = preview,
            appliedQuality = null,
          )
        } catch (t: Throwable) {
          if (!outputBitmap.isRecycled) outputBitmap.recycle()
          tempFile.delete()
          throw t
        }
      }
    }

  suspend fun convertImageFormat(
    sourceUri: Uri,
    targetFormat: ImageOutputFormat,
    quality: Int = 90,
  ): Result<ProcessedImageResult> =
    runSafely {
      withContext(ioDispatcher) {
        val clampedQuality =
          if (targetFormat.supportsQuality) {
            quality.coerceIn(MIN_JPEG_QUALITY, 100)
          } else {
            100
          }
        val decoded = decodeBoundedBitmap(sourceUri, maxDimension = PROCESSING_MAX_DIMENSION)
        val outputBitmap =
          if (targetFormat == ImageOutputFormat.JPG) {
            ensureOpaqueForJpeg(decoded).also { opaque ->
              if (opaque !== decoded) {
                decoded.recycle()
              }
            }
          } else {
            decoded
          }

        val compressFormat =
          when (targetFormat) {
            ImageOutputFormat.JPG -> Bitmap.CompressFormat.JPEG
            ImageOutputFormat.PNG -> Bitmap.CompressFormat.PNG
            ImageOutputFormat.WEBP -> webpCompressFormat()
          }

        val tempFile =
          safStorageHelper.createUniqueTempFile("converted", targetFormat.extension).getOrThrow()

        try {
          FileOutputStream(tempFile).use { fos ->
            if (!outputBitmap.compress(compressFormat, clampedQuality, fos)) {
              throw IOException("Failed to convert image to ${targetFormat.label}.")
            }
            fos.flush()
          }
          val outWidth = outputBitmap.width
          val outHeight = outputBitmap.height
          outputBitmap.recycle()

          val preview = decodeBoundedFileBitmap(tempFile, PREVIEW_MAX_DIMENSION)
          val sizeBytes = tempFile.length()

          ProcessedImageResult(
            tempFile = tempFile,
            mimeType = targetFormat.mimeType,
            outputExtension = targetFormat.extension,
            width = outWidth,
            height = outHeight,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            previewBitmap = preview,
            appliedQuality = if (targetFormat.supportsQuality) clampedQuality else null,
          )
        } catch (t: Throwable) {
          if (!outputBitmap.isRecycled) outputBitmap.recycle()
          tempFile.delete()
          throw t
        }
      }
    }

  suspend fun preparePassportOrSignature(
    sourceUri: Uri,
    targetWidth: Int,
    targetHeight: Int,
    framingMode: PassportFramingMode,
    targetBytes: Long?,
  ): Result<ProcessedImageResult> =
    runSafely {
      require(targetWidth in 1..MAX_RESIZE_DIMENSION && targetHeight in 1..MAX_RESIZE_DIMENSION) {
        "Target dimensions must be between 1 and $MAX_RESIZE_DIMENSION pixels."
      }
      if (targetBytes != null) {
        require(targetBytes > 0L) { "Target file size must be greater than zero." }
      }

      withContext(ioDispatcher) {
        val desiredDecodeMax = max(max(targetWidth, targetHeight) * 2, PREVIEW_MAX_DIMENSION)
          .coerceAtMost(PROCESSING_MAX_DIMENSION)
        val sourceBitmap = decodeBoundedBitmap(sourceUri, maxDimension = desiredDecodeMax)
        val framedBitmap =
          renderFramedBitmap(
            source = sourceBitmap,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            framingMode = framingMode,
          )
        if (framedBitmap !== sourceBitmap && !sourceBitmap.isRecycled) {
          sourceBitmap.recycle()
        }

        val tempFile = safStorageHelper.createUniqueTempFile("passport_ready", "jpg").getOrThrow()
        try {
          val encoded =
            if (targetBytes != null) {
              val search = binarySearchQuality(framedBitmap, targetBytes)
              if (search != null) {
                search
              } else {
                QualitySearchResult(
                  bytes = compressToByteArray(framedBitmap, MIN_JPEG_QUALITY),
                  quality = MIN_JPEG_QUALITY,
                )
              }
            } else {
              QualitySearchResult(
                bytes = compressToByteArray(framedBitmap, DEFAULT_PASSPORT_QUALITY),
                quality = DEFAULT_PASSPORT_QUALITY,
              )
            }

          framedBitmap.recycle()

          FileOutputStream(tempFile).use { fos ->
            fos.write(encoded.bytes)
            fos.flush()
          }

          val preview = decodeBoundedFileBitmap(tempFile, PREVIEW_MAX_DIMENSION)
          val sizeBytes = tempFile.length()

          ProcessedImageResult(
            tempFile = tempFile,
            mimeType = "image/jpeg",
            outputExtension = "jpg",
            width = targetWidth,
            height = targetHeight,
            sizeBytes = sizeBytes,
            formattedSize = FileSizeFormatter.format(sizeBytes),
            previewBitmap = preview,
            appliedQuality = encoded.quality,
          )
        } catch (t: Throwable) {
          if (!framedBitmap.isRecycled) framedBitmap.recycle()
          tempFile.delete()
          throw t
        }
      }
    }

  suspend fun saveToDestination(
    processedFile: File,
    originalSourceUri: Uri?,
    destinationUri: Uri,
  ): Result<com.example.storage.FileMetadata> {
    if (!processedFile.exists() || processedFile.length() <= 0L) {
      return Result.failure(
        FileNotFoundException("Processed output is no longer available. Please run the tool again."),
      )
    }
    val sources = listOfNotNull(originalSourceUri)
    return safStorageHelper.writeToNewDocument(
      targetUri = destinationUri,
      sourceUris = sources,
    ) { outputStream ->
      FileInputStream(processedFile).use { inputStream ->
        val buffer = ByteArray(IO_BUFFER_SIZE)
        while (true) {
          val read = inputStream.read(buffer)
          if (read < 0) break
          outputStream.write(buffer, 0, read)
        }
      }
    }
  }

  fun getShareContentUri(processedFile: File): Uri? {
    if (!processedFile.exists() || processedFile.length() <= 0L) return null
    return try {
      FileProvider.getUriForFile(
        appContext,
        "${appContext.packageName}.fileprovider",
        processedFile,
      )
    } catch (_: Exception) {
      null
    }
  }

  private fun renderFramedBitmap(
    source: Bitmap,
    targetWidth: Int,
    targetHeight: Int,
    framingMode: PassportFramingMode,
  ): Bitmap {
    val output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(Color.WHITE)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val srcWidth = source.width.toFloat()
    val srcHeight = source.height.toFloat()
    val dstWidth = targetWidth.toFloat()
    val dstHeight = targetHeight.toFloat()

    when (framingMode) {
      PassportFramingMode.CENTER_CROP -> {
        val scale = max(dstWidth / srcWidth, dstHeight / srcHeight)
        val cropW = (dstWidth / scale).roundToInt().coerceIn(1, source.width)
        val cropH = (dstHeight / scale).roundToInt().coerceIn(1, source.height)
        val cropX = ((source.width - cropW) / 2).coerceIn(0, source.width - cropW)
        val cropY = ((source.height - cropH) / 2).coerceIn(0, source.height - cropH)
        val srcRect = Rect(cropX, cropY, cropX + cropW, cropY + cropH)
        val dstRect = RectF(0f, 0f, dstWidth, dstHeight)
        canvas.drawBitmap(source, srcRect, dstRect, paint)
      }
      PassportFramingMode.FIT_WHITE -> {
        val scale = min(dstWidth / srcWidth, dstHeight / srcHeight)
        val drawnW = srcWidth * scale
        val drawnH = srcHeight * scale
        val left = (dstWidth - drawnW) / 2f
        val top = (dstHeight - drawnH) / 2f
        val dstRect = RectF(left, top, left + drawnW, top + drawnH)
        canvas.drawBitmap(source, null, dstRect, paint)
      }
    }
    return output
  }

  private suspend fun readImageBounds(uri: Uri): ImageBounds {
    val orientation = readExifOrientation(uri)
    val options =
      safStorageHelper
        .withInputStream(uri) { stream ->
          BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            BitmapFactory.decodeStream(stream, null, this)
          }
        }
        .getOrThrow()

    val rawWidth = options.outWidth
    val rawHeight = options.outHeight
    if (rawWidth <= 0 || rawHeight <= 0) {
      throw IOException("Selected file is not a valid readable image.")
    }

    val swapAxes =
      orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == ExifInterface.ORIENTATION_TRANSVERSE

    return if (swapAxes) {
      ImageBounds(width = rawHeight, height = rawWidth, orientation = orientation)
    } else {
      ImageBounds(width = rawWidth, height = rawHeight, orientation = orientation)
    }
  }

  private suspend fun decodeBoundedBitmap(uri: Uri, maxDimension: Int): Bitmap {
    val bounds = readRawImageBounds(uri)
    val orientation = readExifOrientation(uri)
    var sampleSize = calculateInSampleSize(bounds.first, bounds.second, maxDimension)

    for (attempt in 0..3) {
      try {
        val decoded =
          safStorageHelper
            .withInputStream(uri) { stream ->
              val decodeOptions =
                BitmapFactory.Options().apply {
                  inSampleSize = sampleSize
                  inPreferredConfig =
                    if (attempt >= 2) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                }
              BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
            .getOrThrow()
            ?: throw IOException("Unable to decode image bitmap.")

        return applyExifOrientation(decoded, orientation)
      } catch (_: OutOfMemoryError) {
        sampleSize *= 2
      }
    }
    throw IOException("Image is too large to process safely in memory.")
  }

  private suspend fun readRawImageBounds(uri: Uri): Pair<Int, Int> {
    val options =
      safStorageHelper
        .withInputStream(uri) { stream ->
          BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            BitmapFactory.decodeStream(stream, null, this)
          }
        }
        .getOrThrow()

    if (options.outWidth <= 0 || options.outHeight <= 0) {
      throw IOException("Selected file is not a valid image.")
    }
    return options.outWidth to options.outHeight
  }

  private suspend fun readExifOrientation(uri: Uri): Int =
    safStorageHelper
      .withInputStream(uri) { stream ->
        try {
          ExifInterface(stream).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
          )
        } catch (_: Exception) {
          ExifInterface.ORIENTATION_NORMAL
        }
      }
      .getOrDefault(ExifInterface.ORIENTATION_NORMAL)

  private fun decodeBoundedFileBitmap(file: File, maxDimension: Int): Bitmap? {
    val bounds =
      BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.absolutePath, this)
      }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
    return BitmapFactory.Options().run {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
      BitmapFactory.decodeFile(file.absolutePath, this)
    }
  }

  private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.preScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.preScale(-1f, 1f)
      }
      else -> return bitmap
    }

    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (rotated !== bitmap) {
      bitmap.recycle()
    }
    return rotated
  }

  private fun ensureOpaqueForJpeg(bitmap: Bitmap): Bitmap {
    if (!bitmap.hasAlpha()) return bitmap
    val opaque = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(opaque)
    canvas.drawColor(Color.WHITE)
    canvas.drawBitmap(bitmap, 0f, 0f, null)
    return opaque
  }

  private fun binarySearchQuality(bitmap: Bitmap, targetBytes: Long): QualitySearchResult? {
    val maxQualityBytes = compressToByteArray(bitmap, MAX_JPEG_QUALITY)
    if (maxQualityBytes.size.toLong() <= targetBytes) {
      return QualitySearchResult(maxQualityBytes, MAX_JPEG_QUALITY)
    }

    var low = MIN_JPEG_QUALITY
    var high = MAX_JPEG_QUALITY
    var bestMatch: QualitySearchResult? = null

    while (low <= high) {
      val mid = (low + high) / 2
      val encoded = compressToByteArray(bitmap, mid)
      if (encoded.size.toLong() <= targetBytes) {
        bestMatch = QualitySearchResult(encoded, mid)
        low = mid + 1
      } else {
        high = mid - 1
      }
    }
    return bestMatch
  }

  private fun compressToByteArray(bitmap: Bitmap, quality: Int): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
    return out.toByteArray()
  }

  private fun webpCompressFormat(): Bitmap.CompressFormat =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Bitmap.CompressFormat.WEBP_LOSSY
    } else {
      @Suppress("DEPRECATION")
      Bitmap.CompressFormat.WEBP
    }

  private fun resolveOutputFormat(sourceMimeType: String): OutputFormatSpec =
    when (sourceMimeType.lowercase()) {
      "image/png" -> OutputFormatSpec(Bitmap.CompressFormat.PNG, "image/png", "png", 100)
      "image/webp" -> OutputFormatSpec(webpCompressFormat(), "image/webp", "webp", 92)
      else -> OutputFormatSpec(Bitmap.CompressFormat.JPEG, "image/jpeg", "jpg", 92)
    }

  private inline fun <T> runSafely(block: () -> T): Result<T> =
    try {
      Result.success(block())
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (t: Throwable) {
      Result.failure(t)
    }

  data class PixelCropBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
  )

  private data class ImageBounds(val width: Int, val height: Int, val orientation: Int)

  private data class QualitySearchResult(val bytes: ByteArray, val quality: Int)

  private data class OutputFormatSpec(
    val compressFormat: Bitmap.CompressFormat,
    val mimeType: String,
    val extension: String,
    val quality: Int,
  )

  companion object {
    const val MIN_JPEG_QUALITY = 5
    const val MAX_JPEG_QUALITY = 95
    const val MAX_RESIZE_DIMENSION = 8192
    const val DEFAULT_PASSPORT_QUALITY = 92
    private const val PREVIEW_MAX_DIMENSION = 1024
    private const val PROCESSING_MAX_DIMENSION = 4096
    private const val MIN_SCALED_DIMENSION = 128
    private const val SCALE_DOWN_FACTOR = 0.75f
    private const val MAX_SCALE_STEPS = 6
    private const val IO_BUFFER_SIZE = 8 * 1024

    fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, reqMaxDimension: Int): Int {
      if (rawWidth <= 0 || rawHeight <= 0 || reqMaxDimension <= 0) return 1
      var inSampleSize = 1
      val largest = max(rawWidth, rawHeight)
      while (largest / (inSampleSize * 2) >= reqMaxDimension) {
        inSampleSize *= 2
      }
      return max(1, inSampleSize)
    }

    fun calculateAspectHeight(newWidth: Int, originalWidth: Int, originalHeight: Int): Int {
      if (newWidth <= 0 || originalWidth <= 0 || originalHeight <= 0) return max(1, newWidth)
      return max(1, (newWidth.toDouble() * originalHeight / originalWidth).roundToInt())
    }

    fun calculateAspectWidth(newHeight: Int, originalWidth: Int, originalHeight: Int): Int {
      if (newHeight <= 0 || originalWidth <= 0 || originalHeight <= 0) return max(1, newHeight)
      return max(1, (newHeight.toDouble() * originalWidth / originalHeight).roundToInt())
    }

    fun calculateTargetBytes(rawInput: String, unit: SizeUnit): Long? {
      val parsed = rawInput.trim().toDoubleOrNull() ?: return null
      if (!parsed.isFinite() || parsed <= 0.0) return null
      val exactLong = (parsed * unit.multiplierBytes.toDouble())
      if (exactLong > Long.MAX_VALUE.toDouble() / 2.0) return null
      return exactLong.toLong().coerceAtLeast(1L)
    }

    fun mapNormalizedCropToPixels(
      cropRect: NormalizedCropRect,
      bitmapWidth: Int,
      bitmapHeight: Int,
    ): PixelCropBounds {
      val safeW = max(1, bitmapWidth)
      val safeH = max(1, bitmapHeight)
      val left = (cropRect.left.coerceIn(0f, 1f) * safeW).roundToInt().coerceIn(0, safeW - 1)
      val top = (cropRect.top.coerceIn(0f, 1f) * safeH).roundToInt().coerceIn(0, safeH - 1)
      val right = (cropRect.right.coerceIn(0f, 1f) * safeW).roundToInt().coerceIn(left + 1, safeW)
      val bottom = (cropRect.bottom.coerceIn(0f, 1f) * safeH).roundToInt().coerceIn(top + 1, safeH)
      return PixelCropBounds(
        x = left,
        y = top,
        width = max(1, right - left),
        height = max(1, bottom - top),
      )
    }

    fun fitCenteredAspectCrop(
      imageWidth: Int,
      imageHeight: Int,
      targetAspectRatio: Float?,
    ): NormalizedCropRect {
      if (targetAspectRatio == null || imageWidth <= 0 || imageHeight <= 0) {
        return NormalizedCropRect(0.08f, 0.08f, 0.92f, 0.92f)
      }
      val imageAspect = imageWidth.toFloat() / imageHeight.toFloat()
      val normWidth: Float
      val normHeight: Float
      if (targetAspectRatio > imageAspect) {
        normWidth = 0.88f
        normHeight = (normWidth * imageAspect / targetAspectRatio).coerceIn(0.1f, 0.88f)
      } else {
        normHeight = 0.88f
        normWidth = (normHeight * targetAspectRatio / imageAspect).coerceIn(0.1f, 0.88f)
      }
      val left = (1f - normWidth) / 2f
      val top = (1f - normHeight) / 2f
      return NormalizedCropRect(
        left = left,
        top = top,
        right = left + normWidth,
        bottom = top + normHeight,
      )
    }

    fun detectOutputFormat(mimeType: String, displayName: String?): ImageOutputFormat {
      val normalizedMime = mimeType.lowercase()
      return when {
        normalizedMime.contains("png") || displayName?.endsWith(".png", ignoreCase = true) == true ->
          ImageOutputFormat.PNG
        normalizedMime.contains("webp") || displayName?.endsWith(".webp", ignoreCase = true) == true ->
          ImageOutputFormat.WEBP
        else -> ImageOutputFormat.JPG
      }
    }
  }
}
