package com.example.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SafStorageHelper(
  context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val appContext: Context = context.applicationContext
  private val contentResolver: ContentResolver = appContext.contentResolver

  /**
   * Queries display name, MIME type, and byte size for [uri] on [ioDispatcher] without reading
   * file contents into memory.
   */
  suspend fun readFileMetadata(uri: Uri): Result<FileMetadata> =
    runSafCatching {
      withContext(ioDispatcher) {
        var displayName: String? = null
        var sizeBytes: Long? = null

        contentResolver
          .query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
          )
          ?.use { cursor ->
            if (cursor.moveToFirst()) {
              val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
              if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                displayName = cursor.getString(nameIndex)?.takeIf { it.isNotBlank() }
              }
              val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
              if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                val rawSize = cursor.getLong(sizeIndex)
                if (rawSize >= 0L) {
                  sizeBytes = rawSize
                }
              }
            }
          }

        if (sizeBytes == null) {
          sizeBytes = queryAssetLengthSafely(uri)
        }

        val resolvedName =
          displayName
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "document"

        val resolvedMimeType = resolveMimeType(uri, resolvedName)

        FileMetadata(
          uri = uri,
          displayName = resolvedName,
          mimeType = resolvedMimeType,
          sizeBytes = sizeBytes,
          formattedSize = FileSizeFormatter.format(sizeBytes),
        )
      }
    }

  /**
   * Opens an [InputStream] for [uri] on [ioDispatcher] and guarantees stream closure after [block].
   */
  suspend fun <T> withInputStream(uri: Uri, block: (InputStream) -> T): Result<T> =
    runSafCatching {
      withContext(ioDispatcher) {
        val stream =
          contentResolver.openInputStream(uri)
            ?: throw FileNotFoundException("Unable to open input stream for Uri: $uri")
        stream.use(block)
      }
    }

  /**
   * Writes generated output to a newly created SAF [targetUri] on [ioDispatcher], guaranteeing
   * [targetUri] does not match any [sourceUris] so original source files are never overwritten.
   */
  suspend fun writeToNewDocument(
    targetUri: Uri,
    sourceUris: Collection<Uri> = emptyList(),
    writer: suspend (OutputStream) -> Unit,
  ): Result<FileMetadata> =
    runSafCatching {
      require(targetUri !in sourceUris) {
        "Refusing to overwrite original source document: $targetUri"
      }

      withContext(ioDispatcher) {
        val outputStream =
          openTruncatingOutputStream(targetUri)
            ?: throw IOException("Unable to open output stream for Uri: $targetUri")

        outputStream.use { stream ->
          writer(stream)
          stream.flush()
        }
      }

      readFileMetadata(targetUri).getOrThrow()
    }

  /**
   * Streams bytes from [sourceUri] to a distinct [targetUri] using a fixed-size buffer so large
   * files are never buffered wholly in memory.
   */
  suspend fun copyToNewDocument(
    sourceUri: Uri,
    targetUri: Uri,
    bufferSize: Int = DEFAULT_BUFFER_SIZE_BYTES,
  ): Result<Long> =
    runSafCatching {
      require(sourceUri != targetUri) {
        "Target Uri must be distinct from source Uri to avoid overwriting the original file."
      }
      require(bufferSize > 0) { "Buffer size must be positive." }

      withContext(ioDispatcher) {
        val input =
          contentResolver.openInputStream(sourceUri)
            ?: throw FileNotFoundException("Unable to open source stream for Uri: $sourceUri")
        input.use { inStream ->
          val output =
            openTruncatingOutputStream(targetUri)
              ?: throw IOException("Unable to open target stream for Uri: $targetUri")
          output.use { outStream ->
            val buffer = ByteArray(bufferSize)
            var totalBytes = 0L
            while (true) {
              val read = inStream.read(buffer)
              if (read < 0) break
              outStream.write(buffer, 0, read)
              totalBytes += read
            }
            outStream.flush()
            totalBytes
          }
        }
      }
    }

  /**
   * Creates a unique temporary file in the app's private cache workspace for intermediate tool
   * execution without touching original user documents.
   */
  suspend fun createUniqueTempFile(prefix: String, extension: String): Result<File> =
    runSafCatching {
      withContext(ioDispatcher) {
        val workDir = File(appContext.cacheDir, WORKSPACE_DIR_NAME)
        if (!workDir.exists() && !workDir.mkdirs()) {
          throw IOException("Unable to create cache workspace directory: ${workDir.absolutePath}")
        }
        val safePrefix =
          prefix.replace(Regex("[^A-Za-z0-9_-]"), "_").let {
            if (it.length < 3) "${it}_doc" else it
          }
        val cleanExtension = extension.trim().trimStart('.').ifBlank { "tmp" }
        File.createTempFile("${safePrefix}_", ".$cleanExtension", workDir)
      }
    }

  /**
   * Builds a non-destructive output filename (e.g. `invoice_compressed.pdf`) from a source name.
   */
  fun buildSuggestedOutputName(
    sourceDisplayName: String?,
    suffix: String,
    outputExtension: String,
  ): String = formatOutputFileName(sourceDisplayName, suffix, outputExtension)

  /**
   * Deletes orphaned temporary files from previous app sessions inside the private workspace
   * directory without affecting active files created during the current session.
   */
  suspend fun cleanupStaleTempFiles(cutoffMillis: Long = sessionCutoffMillis()): Result<Int> =
    runSafCatching {
      withContext(ioDispatcher) {
        val workDir = File(appContext.cacheDir, WORKSPACE_DIR_NAME)
        if (!workDir.exists() || !workDir.isDirectory) {
          return@withContext 0
        }
        var deletedCount = 0
        workDir.listFiles()?.forEach { child ->
          if (child.isFile && shouldDeleteStaleFile(child.lastModified(), cutoffMillis)) {
            if (child.delete()) {
              deletedCount++
            }
          }
        }
        deletedCount
      }
    }

  fun takePersistableReadPermissionSafely(uri: Uri) {
    try {
      contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    } catch (_: Exception) {
    }
  }

  suspend fun isUriReadable(uri: Uri): Boolean =
    withContext(ioDispatcher) {
      try {
        contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
      } catch (_: Exception) {
        false
      }
    }

  private fun queryAssetLengthSafely(uri: Uri): Long? =
    try {
      contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
        descriptor.length.takeIf { it >= 0L }
      }
    } catch (_: Exception) {
      null
    }

  private fun resolveMimeType(uri: Uri, displayName: String): String {
    val fromProvider = contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
    if (fromProvider != null) return fromProvider

    val extension =
      displayName.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.US)
    if (extension.isNotBlank()) {
      MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?.let { return it }
    }
    return DEFAULT_MIME_TYPE
  }

  private fun openTruncatingOutputStream(uri: Uri): OutputStream? =
    try {
      contentResolver.openOutputStream(uri, "wt")
    } catch (_: IllegalArgumentException) {
      contentResolver.openOutputStream(uri)
    }

  private inline fun <T> runSafCatching(block: () -> T): Result<T> =
    try {
      Result.success(block())
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (t: Throwable) {
      Result.failure(t)
    }

  companion object {
    private const val DEFAULT_BUFFER_SIZE_BYTES = 8 * 1024
    private const val DEFAULT_MIME_TYPE = "application/octet-stream"
    private const val WORKSPACE_DIR_NAME = "documate_work"
    private const val STALE_GRACE_MILLIS = 30_000L

    private val SESSION_START_MILLIS: Long = System.currentTimeMillis()

    fun sessionCutoffMillis(): Long = (SESSION_START_MILLIS - STALE_GRACE_MILLIS).coerceAtLeast(0L)

    fun shouldDeleteStaleFile(lastModifiedMillis: Long, cutoffMillis: Long): Boolean =
      lastModifiedMillis < cutoffMillis

    fun formatOutputFileName(
      sourceDisplayName: String?,
      suffix: String,
      outputExtension: String,
    ): String {
      val cleanExt = outputExtension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "bin" }
      val cleanSuffix = suffix.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
      val baseName =
        sourceDisplayName
          ?.substringAfterLast('/')
          ?.substringBeforeLast('.')
          ?.trim()
          ?.takeIf { it.isNotBlank() }
          ?: "documate_output"

      return if (cleanSuffix.isBlank()) {
        "$baseName.$cleanExt"
      } else {
        "${baseName}_${cleanSuffix}.$cleanExt"
      }
    }
  }
}
