package com.example.history

import com.example.domain.model.ToolId
import java.util.UUID

enum class HistoryStatus {
  PROCESSED,
  SAVED,
  SHARED,
}

data class HistoryEntry(
  val id: String,
  val toolId: ToolId,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val formattedSize: String,
  val status: HistoryStatus,
  val timestampMillis: Long,
  val safUriString: String? = null,
  val localFilePath: String? = null,
  val sourceTempKey: String? = null,
)

data class HistoryMergeResult(
  val entries: List<HistoryEntry>,
  val obsoleteLocalPaths: List<String>,
)

object HistoryStoreHelper {
  const val MAX_HISTORY_ENTRIES = 30

  fun upsertProcessed(
    existing: List<HistoryEntry>,
    incoming: List<HistoryEntry>,
    maxEntries: Int = MAX_HISTORY_ENTRIES,
  ): HistoryMergeResult {
    if (incoming.isEmpty()) return HistoryMergeResult(existing, emptyList())
    val incomingKeys = incoming.mapNotNull { it.sourceTempKey }.toSet()
    val obsoletePaths = mutableListOf<String>()

    val retained =
      existing.filter { entry ->
        val replaced = entry.sourceTempKey != null && entry.sourceTempKey in incomingKeys
        if (replaced && entry.localFilePath != null && incoming.none { it.localFilePath == entry.localFilePath }) {
          obsoletePaths.add(entry.localFilePath)
        }
        !replaced
      }

    val combined = (incoming.reversed() + retained).sortedByDescending { it.timestampMillis }
    val kept = combined.take(maxEntries)
    val evicted = combined.drop(maxEntries)
    evicted.mapNotNullTo(obsoletePaths) { it.localFilePath }

    return HistoryMergeResult(entries = kept, obsoleteLocalPaths = obsoletePaths.distinct())
  }

  fun markSaved(
    existing: List<HistoryEntry>,
    sourceTempKey: String?,
    toolId: ToolId,
    displayName: String,
    mimeType: String,
    sizeBytes: Long,
    formattedSize: String,
    safUriString: String,
    timestampMillis: Long,
    maxEntries: Int = MAX_HISTORY_ENTRIES,
  ): HistoryMergeResult {
    val obsoletePaths = mutableListOf<String>()
    val match =
      if (sourceTempKey != null) {
        existing.firstOrNull { it.sourceTempKey == sourceTempKey }
      } else {
        null
      }

    if (match?.localFilePath != null) {
      obsoletePaths.add(match.localFilePath)
    }

    val updatedEntry =
      HistoryEntry(
        id = match?.id ?: UUID.randomUUID().toString(),
        toolId = toolId,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        formattedSize = formattedSize,
        status = HistoryStatus.SAVED,
        timestampMillis = timestampMillis,
        safUriString = safUriString,
        localFilePath = null,
        sourceTempKey = sourceTempKey ?: match?.sourceTempKey,
      )

    val remaining =
      existing.filterNot { entry ->
        entry.id == updatedEntry.id ||
          (sourceTempKey != null && entry.sourceTempKey == sourceTempKey)
      }

    val combined = (listOf(updatedEntry) + remaining).sortedByDescending { it.timestampMillis }
    val kept = combined.take(maxEntries)
    combined.drop(maxEntries).mapNotNullTo(obsoletePaths) { it.localFilePath }

    return HistoryMergeResult(entries = kept, obsoleteLocalPaths = obsoletePaths.distinct())
  }

  fun markShared(
    existing: List<HistoryEntry>,
    entryId: String? = null,
    sourceTempKey: String? = null,
    fallbackEntry: HistoryEntry? = null,
    timestampMillis: Long,
    maxEntries: Int = MAX_HISTORY_ENTRIES,
  ): HistoryMergeResult {
    val obsoletePaths = mutableListOf<String>()
    val match =
      existing.firstOrNull { entry ->
        (entryId != null && entry.id == entryId) ||
          (sourceTempKey != null && entry.sourceTempKey == sourceTempKey)
      }

    val updatedEntry =
      if (match != null) {
        match.copy(
          status = if (match.status == HistoryStatus.SAVED) HistoryStatus.SAVED else HistoryStatus.SHARED,
          timestampMillis = timestampMillis,
        )
      } else if (fallbackEntry != null) {
        fallbackEntry.copy(
          status = HistoryStatus.SHARED,
          timestampMillis = timestampMillis,
        )
      } else {
        return HistoryMergeResult(existing, emptyList())
      }

    val remaining = existing.filterNot { it.id == updatedEntry.id }
    val combined = (listOf(updatedEntry) + remaining).sortedByDescending { it.timestampMillis }
    val kept = combined.take(maxEntries)
    combined.drop(maxEntries).mapNotNullTo(obsoletePaths) { it.localFilePath }

    return HistoryMergeResult(entries = kept, obsoleteLocalPaths = obsoletePaths.distinct())
  }
}

object HistoryJsonCodec {
  fun encode(entries: List<HistoryEntry>): String {
    val sb = StringBuilder()
    sb.append('[')
    entries.forEachIndexed { index, entry ->
      if (index > 0) sb.append(',')
      sb.append('{')
      appendStringField(sb, "id", entry.id)
      sb.append(',')
      appendStringField(sb, "toolId", entry.toolId.name)
      sb.append(',')
      appendStringField(sb, "displayName", entry.displayName)
      sb.append(',')
      appendStringField(sb, "mimeType", entry.mimeType)
      sb.append(',')
      appendLongField(sb, "sizeBytes", entry.sizeBytes)
      sb.append(',')
      appendStringField(sb, "formattedSize", entry.formattedSize)
      sb.append(',')
      appendStringField(sb, "status", entry.status.name)
      sb.append(',')
      appendLongField(sb, "timestampMillis", entry.timestampMillis)
      sb.append(',')
      appendNullableStringField(sb, "safUriString", entry.safUriString)
      sb.append(',')
      appendNullableStringField(sb, "localFilePath", entry.localFilePath)
      sb.append(',')
      appendNullableStringField(sb, "sourceTempKey", entry.sourceTempKey)
      sb.append('}')
    }
    sb.append(']')
    return sb.toString()
  }

  fun decode(rawJson: String): List<HistoryEntry> {
    if (rawJson.isBlank()) return emptyList()
    return try {
      val parser = JsonScanner(rawJson)
      parser.parseArray()
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun appendStringField(sb: StringBuilder, key: String, value: String) {
    sb.append('"')
    escapeJson(sb, key)
    sb.append("\":\"")
    escapeJson(sb, value)
    sb.append('"')
  }

  private fun appendNullableStringField(sb: StringBuilder, key: String, value: String?) {
    sb.append('"')
    escapeJson(sb, key)
    sb.append("\":")
    if (value == null) {
      sb.append("null")
    } else {
      sb.append('"')
      escapeJson(sb, value)
      sb.append('"')
    }
  }

  private fun appendLongField(sb: StringBuilder, key: String, value: Long) {
    sb.append('"')
    escapeJson(sb, key)
    sb.append("\":")
    sb.append(value)
  }

  private fun escapeJson(sb: StringBuilder, value: String) {
    for (ch in value) {
      when (ch) {
        '"' -> sb.append("\\\"")
        '\\' -> sb.append("\\\\")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        else -> {
          if (ch.code < 0x20) {
            sb.append("\\u")
            sb.append(ch.code.toString(16).padStart(4, '0'))
          } else {
            sb.append(ch)
          }
        }
      }
    }
  }

  private class JsonScanner(private val src: String) {
    private var pos = 0

    fun parseArray(): List<HistoryEntry> {
      skipWhitespace()
      if (peek() != '[') return emptyList()
      pos++
      val result = mutableListOf<HistoryEntry>()
      skipWhitespace()
      if (peek() == ']') {
        pos++
        return result
      }
      while (pos < src.length) {
        val obj = parseObject() ?: break
        toEntry(obj)?.let { result.add(it) }
        skipWhitespace()
        when (peek()) {
          ',' -> {
            pos++
            skipWhitespace()
          }
          ']' -> {
            pos++
            break
          }
          else -> break
        }
      }
      return result
    }

    private fun parseObject(): Map<String, String?>? {
      skipWhitespace()
      if (peek() != '{') return null
      pos++
      val map = HashMap<String, String?>()
      skipWhitespace()
      if (peek() == '}') {
        pos++
        return map
      }
      while (pos < src.length) {
        skipWhitespace()
        val key = parseString() ?: break
        skipWhitespace()
        if (peek() != ':') break
        pos++
        skipWhitespace()
        val value = parseScalarValue()
        map[key] = value
        skipWhitespace()
        when (peek()) {
          ',' -> {
            pos++
            skipWhitespace()
          }
          '}' -> {
            pos++
            break
          }
          else -> break
        }
      }
      return map
    }

    private fun parseScalarValue(): String? {
      skipWhitespace()
      return when (peek()) {
        '"' -> parseString()
        'n' -> {
          if (src.startsWith("null", pos)) {
            pos += 4
            null
          } else {
            null
          }
        }
        else -> parseNumberToken()
      }
    }

    private fun parseString(): String? {
      if (peek() != '"') return null
      pos++
      val sb = StringBuilder()
      while (pos < src.length) {
        val ch = src[pos++]
        when (ch) {
          '"' -> return sb.toString()
          '\\' -> {
            if (pos >= src.length) return sb.toString()
            val esc = src[pos++]
            when (esc) {
              '"' -> sb.append('"')
              '\\' -> sb.append('\\')
              '/' -> sb.append('/')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'u' -> {
                if (pos + 4 <= src.length) {
                  val hex = src.substring(pos, pos + 4)
                  val code = hex.toIntOrNull(16)
                  if (code != null) {
                    sb.append(code.toChar())
                    pos += 4
                  }
                }
              }
              else -> sb.append(esc)
            }
          }
          else -> sb.append(ch)
        }
      }
      return sb.toString()
    }

    private fun parseNumberToken(): String {
      val start = pos
      while (pos < src.length) {
        val ch = src[pos]
        if (ch == ',' || ch == '}' || ch == ']' || ch.isWhitespace()) break
        pos++
      }
      return src.substring(start, pos)
    }

    private fun skipWhitespace() {
      while (pos < src.length && src[pos].isWhitespace()) {
        pos++
      }
    }

    private fun peek(): Char? = if (pos < src.length) src[pos] else null

    private fun toEntry(fields: Map<String, String?>): HistoryEntry? {
      val id = fields["id"]?.takeIf { it.isNotBlank() } ?: return null
      val toolId =
        fields["toolId"]?.let { raw -> ToolId.entries.firstOrNull { it.name == raw } } ?: return null
      val displayName = fields["displayName"]?.takeIf { it.isNotBlank() } ?: return null
      val mimeType = fields["mimeType"]?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
      val sizeBytes = fields["sizeBytes"]?.toLongOrNull() ?: 0L
      val formattedSize = fields["formattedSize"] ?: ""
      val status =
        fields["status"]?.let { raw -> HistoryStatus.entries.firstOrNull { it.name == raw } }
          ?: HistoryStatus.PROCESSED
      val timestampMillis = fields["timestampMillis"]?.toLongOrNull() ?: 0L
      return HistoryEntry(
        id = id,
        toolId = toolId,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        formattedSize = formattedSize,
        status = status,
        timestampMillis = timestampMillis,
        safUriString = fields["safUriString"],
        localFilePath = fields["localFilePath"],
        sourceTempKey = fields["sourceTempKey"],
      )
    }
  }
}
