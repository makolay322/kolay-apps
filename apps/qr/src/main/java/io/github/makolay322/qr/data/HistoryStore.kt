package io.github.makolay322.qr.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class HistoryEntry(
    val id: String,
    val content: String,
    val timestampMs: Long,
)

/**
 * Local-only scan history stored inside noBackupFilesDir (never synced to cloud backups,
 * since entries may include Wi-Fi credentials or private tokens).
 */
class HistoryStore(context: Context) {
    private val file = File(context.applicationContext.noBackupFilesDir, "qr_history.json")
    private val json = Json { ignoreUnknownKeys = true }

    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<HistoryEntry>> = _items.asStateFlow()

    @Synchronized
    fun add(content: String, timestampMs: Long = System.currentTimeMillis()) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        val current = _items.value.toMutableList()
        // Move duplicate to top instead of spamming duplicates
        current.removeAll { it.content == trimmed }
        current.add(0, HistoryEntry(id = UUID.randomUUID().toString(), content = trimmed, timestampMs = timestampMs))
        val bounded = current.take(MAX_ITEMS)
        persist(bounded)
        _items.value = bounded
    }

    @Synchronized
    fun delete(id: String) {
        val next = _items.value.filterNot { it.id == id }
        persist(next)
        _items.value = next
    }

    @Synchronized
    fun clearAll() {
        runCatching { file.delete() }
        _items.value = emptyList()
    }

    private fun load(): List<HistoryEntry> {
        if (!file.isFile) return emptyList()
        return runCatching {
            json.decodeFromString<List<HistoryEntry>>(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    private fun persist(entries: List<HistoryEntry>) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(entries), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        private const val MAX_ITEMS = 200
    }
}
