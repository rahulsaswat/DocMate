package com.example.history

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.model.ToolId
import com.example.storage.FileSizeFormatter
import com.example.storage.SafStorageHelper
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ProcessedHistoryInput(
  val tempFile: File,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val formattedSize: String,
  val extension: String,
)

class FileHistoryRepository private constructor(
  context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val appContext: Context = context.applicationContext
  private val safStorageHelper = SafStorageHelper(appContext, ioDispatcher)
  private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
  private val mutex = Mutex()

  private val historyJsonFile: File = File(appContext.filesDir, HISTORY_FILE_NAME)
  private val historySnapshotDir: File = File(appContext.cacheDir, HISTORY_SNAPSHOT_DIR_NAME)

  private val _entriesFlow = MutableStateFlow<List<HistoryEntry>>(emptyList())
  val entriesFlow: StateFlow<List<HistoryEntry>> = _entriesFlow.asStateFlow()

  init {
    scope.launch {
      loadFromDisk()
    }
  }

  private suspend fun loadFromDisk() {
    mutex.withLock {
      val decoded =
        if (historyJsonFile.exists()) {
          try {
            HistoryJsonCodec.decode(historyJsonFile.readText(Charsets.UTF_8))
          } catch (_: Exception) {
            emptyList()
          }
        } else {
          emptyList()
        }
      _entriesFlow.value = decoded.sortedByDescending { it.timestampMillis }.take(HistoryStoreHelper.MAX_HISTORY_ENTRIES)
    }
  }

  fun recordProcessedOutputs(
    toolId: ToolId,
    outputs: List<ProcessedHistoryInput>,
  ) {
    if (outputs.isEmpty()) return
    val baseTimestamp = System.currentTimeMillis()
    scope.launch {
      mutex.withLock {
        val current = ensureLoadedUnlocked()
        val createdEntries = mutableListOf<HistoryEntry>()
        outputs.take(MAX_BATCH_RECORD_COUNT).forEachIndexed { index, output ->
          val snapshotFile = copyTempSnapshot(output.tempFile, output.extension)
          createdEntries.add(
            HistoryEntry(
              id = UUID.randomUUID().toString(),
              toolId = toolId,
              displayName = output.displayName,
              mimeType = output.mimeType,
              sizeBytes = output.sizeBytes,
              formattedSize = output.formattedSize,
              status = HistoryStatus.PROCESSED,
              timestampMillis = baseTimestamp + index,
              safUriString = null,
              localFilePath = snapshotFile?.absolutePath,
              sourceTempKey = output.tempFile.absolutePath,
            ),
          )
        }
        val merged = HistoryStoreHelper.upsertProcessed(current, createdEntries)
        persistAndApplyUnlocked(merged)
      }
    }
  }

  fun recordSavedOutput(
    toolId: ToolId,
    sourceTempKey: String?,
    displayName: String,
    mimeType: String,
    sizeBytes: Long,
    formattedSize: String,
    safUri: Uri,
  ) {
    scope.launch {
      safStorageHelper.takePersistableReadPermissionSafely(safUri)
      val now = System.currentTimeMillis()
      mutex.withLock {
        val current = ensureLoadedUnlocked()
        val merged =
          HistoryStoreHelper.markSaved(
            existing = current,
            sourceTempKey = sourceTempKey,
            toolId = toolId,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            formattedSize = formattedSize,
            safUriString = safUri.toString(),
            timestampMillis = now,
          )
        persistAndApplyUnlocked(merged)
      }
    }
  }

  fun recordSharedOutput(
    toolId: ToolId,
    sourceTempFile: File?,
    displayName: String,
    mimeType: String,
    sizeBytes: Long,
    formattedSize: String,
    extension: String,
  ) {
    val sourceKey = sourceTempFile?.absolutePath
    val now = System.currentTimeMillis()
    scope.launch {
      mutex.withLock {
        val current = ensureLoadedUnlocked()
        val hasExisting = sourceKey != null && current.any { it.sourceTempKey == sourceKey }
        val fallback =
          if (!hasExisting) {
            val snapshot = sourceTempFile?.let { copyTempSnapshot(it, extension) }
            HistoryEntry(
              id = UUID.randomUUID().toString(),
              toolId = toolId,
              displayName = displayName,
              mimeType = mimeType,
              sizeBytes = sizeBytes,
              formattedSize = formattedSize.ifBlank { FileSizeFormatter.format(sizeBytes) },
              status = HistoryStatus.SHARED,
              timestampMillis = now,
              localFilePath = snapshot?.absolutePath,
              sourceTempKey = sourceKey,
            )
          } else {
            null
          }
        val merged =
          HistoryStoreHelper.markShared(
            existing = current,
            sourceTempKey = sourceKey,
            fallbackEntry = fallback,
            timestampMillis = now,
          )
        persistAndApplyUnlocked(merged)
      }
    }
  }

  fun markEntryShared(entryId: String) {
    val now = System.currentTimeMillis()
    scope.launch {
      mutex.withLock {
        val current = ensureLoadedUnlocked()
        val merged =
          HistoryStoreHelper.markShared(
            existing = current,
            entryId = entryId,
            timestampMillis = now,
          )
        persistAndApplyUnlocked(merged)
      }
    }
  }

  suspend fun resolveShareOrOpenUri(entry: HistoryEntry): Uri? =
    withContext(ioDispatcher) {
      val safRaw = entry.safUriString
      if (!safRaw.isNullOrBlank()) {
        val parsed =
          try {
            Uri.parse(safRaw)
          } catch (_: Exception) {
            null
          }
        if (parsed != null && safStorageHelper.isUriReadable(parsed)) {
          return@withContext parsed
        }
        return@withContext null
      }

      val localPath = entry.localFilePath
      if (!localPath.isNullOrBlank()) {
        val file = File(localPath)
        if (file.exists() && file.length() > 0L) {
          return@withContext try {
            FileProvider.getUriForFile(
              appContext,
              "${appContext.packageName}.fileprovider",
              file,
            )
          } catch (_: Exception) {
            null
          }
        }
      }
      null
    }

  fun clearHistory() {
    scope.launch {
      mutex.withLock {
        _entriesFlow.value = emptyList()
        writeJsonUnlocked(emptyList())
        if (historySnapshotDir.exists() && historySnapshotDir.isDirectory) {
          historySnapshotDir.listFiles()?.forEach { child ->
            if (child.isFile) {
              child.delete()
            }
          }
        }
      }
    }
  }

  private fun ensureLoadedUnlocked(): List<HistoryEntry> {
    val inMemory = _entriesFlow.value
    if (inMemory.isNotEmpty() || !historyJsonFile.exists()) {
      return inMemory
    }
    return try {
      HistoryJsonCodec.decode(historyJsonFile.readText(Charsets.UTF_8))
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun persistAndApplyUnlocked(merged: HistoryMergeResult) {
    _entriesFlow.value = merged.entries
    writeJsonUnlocked(merged.entries)
    merged.obsoleteLocalPaths.forEach { path ->
      try {
        val file = File(path)
        if (file.exists()) {
          file.delete()
        }
      } catch (_: Exception) {
      }
    }
  }

  private fun writeJsonUnlocked(entries: List<HistoryEntry>) {
    try {
      historyJsonFile.parentFile?.let { parent ->
        if (!parent.exists()) parent.mkdirs()
      }
      historyJsonFile.writeText(HistoryJsonCodec.encode(entries), Charsets.UTF_8)
    } catch (_: Exception) {
    }
  }

  private fun copyTempSnapshot(sourceFile: File, extension: String): File? {
    if (!sourceFile.exists() || sourceFile.length() <= 0L || sourceFile.length() > MAX_SNAPSHOT_BYTES) {
      return null
    }
    return try {
      if (!historySnapshotDir.exists() && !historySnapshotDir.mkdirs()) {
        return null
      }
      val cleanExt = extension.trim().trimStart('.').ifBlank { "bin" }
      val target = File(historySnapshotDir, "hist_${UUID.randomUUID()}.$cleanExt")
      FileInputStream(sourceFile).use { input ->
        FileOutputStream(target).use { output ->
          val buffer = ByteArray(IO_BUFFER_SIZE)
          while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
          }
          output.flush()
        }
      }
      target
    } catch (_: Exception) {
      null
    }
  }

  companion object {
    private const val HISTORY_FILE_NAME = "documate_history.json"
    private const val HISTORY_SNAPSHOT_DIR_NAME = "documate_history"
    private const val MAX_BATCH_RECORD_COUNT = 10
    private const val MAX_SNAPSHOT_BYTES = 50L * 1024L * 1024L
    private const val IO_BUFFER_SIZE = 8 * 1024

    @Volatile private var instance: FileHistoryRepository? = null

    fun getInstance(context: Context): FileHistoryRepository =
      instance
        ?: synchronized(this) {
          instance ?: FileHistoryRepository(context.applicationContext).also { instance = it }
        }
  }
}
