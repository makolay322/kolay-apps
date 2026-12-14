package io.github.makolay322.scan.data

import android.content.Context
import android.graphics.Bitmap
import io.github.makolay322.scan.edge.QuadDetector
import io.github.makolay322.scan.imaging.PageFilter
import io.github.makolay322.scan.imaging.PageImaging
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Serializable
data class SavedPageMeta(
    val id: String,
    val sourceFileName: String,
    val quad: List<Float>,
    val rotationDeg: Int = 0,
    val filterKey: String = PageFilter.AUTO.key,
    val ocrText: String = "",
)

@Serializable
data class SavedDocument(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pages: List<SavedPageMeta>,
    val thumbFileName: String? = null,
) {
    val combinedOcrText: String
        get() = pages.mapNotNull { it.ocrText.takeIf { t -> t.isNotBlank() } }.joinToString("\n")

    fun matchesQuery(query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return true
        if (title.lowercase(Locale.ROOT).contains(q)) return true
        return pages.any { it.ocrText.lowercase(Locale.ROOT).contains(q) }
    }
}

@Serializable
private data class DocumentLibraryIndex(
    val documents: List<SavedDocument> = emptyList(),
)

/**
 * Local-only document library persisted under `filesDir/scan_docs/`.
 * Supports thumbnails, rename, delete (with undo snapshot support), and search by title + OCR text.
 */
class DocumentLibraryStore(private val rootDir: File) {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, "scan_docs"))

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }
    private val indexFile = File(rootDir, "documents.json")
    private val tmpFile = File(rootDir, "documents.json.tmp")
    private val _documents = MutableStateFlow<List<SavedDocument>>(emptyList())
    val documents: StateFlow<List<SavedDocument>> = _documents.asStateFlow()

    init {
        rootDir.mkdirs()
        _documents.value = readIndex()
    }

    fun docDir(docId: String): File = File(rootDir, docId).apply { mkdirs() }

    fun pageFile(docId: String, fileName: String): File = File(docDir(docId), fileName)

    fun thumbFile(doc: SavedDocument): File? {
        val name = doc.thumbFileName ?: return null
        return File(docDir(doc.id), name).takeIf { it.isFile }
    }

    fun defaultTitle(prefix: String = "Scan"): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "${prefix}_$stamp"
    }

    @Synchronized
    fun saveDocument(
        docId: String? = null,
        title: String,
        pages: List<EditorPage>,
    ): SavedDocument {
        val id = docId ?: UUID.randomUUID().toString()
        val dir = docDir(id)
        val now = System.currentTimeMillis()
        val existing = _documents.value.firstOrNull { it.id == id }
        val savedPages = mutableListOf<SavedPageMeta>()

        pages.forEachIndexed { idx, p ->
            val fileName = "page_${p.id}.jpg"
            val dst = File(dir, fileName)
            if (p.sourceFile.absolutePath != dst.absolutePath) {
                p.sourceFile.copyTo(dst, overwrite = true)
            }
            savedPages.add(
                SavedPageMeta(
                    id = p.id,
                    sourceFileName = fileName,
                    quad = p.quad.toList(),
                    rotationDeg = p.rotationDeg,
                    filterKey = p.filter.key,
                    ocrText = p.ocrText,
                ),
            )
            if (idx == 0) {
                runCatching {
                    val bmp = PageImaging.render(dst, p.quad, p.rotationDeg, p.filter, PageImaging.THUMB_PIXELS)
                    try {
                        FileOutputStream(File(dir, "thumb.jpg")).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        }

        // Clean up orphan page files inside this document folder.
        val keepNames = savedPages.map { it.sourceFileName }.toSet() + "thumb.jpg"
        dir.listFiles()?.forEach { f ->
            if (f.name !in keepNames) f.delete()
        }

        val doc = SavedDocument(
            id = id,
            title = title.trim().ifEmpty { defaultTitle() },
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now,
            pages = savedPages,
            thumbFileName = if (File(dir, "thumb.jpg").isFile) "thumb.jpg" else null,
        )
        val next = listOf(doc) + _documents.value.filterNot { it.id == id }
        writeIndex(next)
        _documents.value = next
        return doc
    }

    fun loadEditorPages(doc: SavedDocument): List<EditorPage> {
        return doc.pages.mapNotNull { meta ->
            val file = pageFile(doc.id, meta.sourceFileName)
            if (!file.isFile) return@mapNotNull null
            val q = if (meta.quad.size == 8) meta.quad.toFloatArray() else QuadDetector.full()
            EditorPage(
                id = meta.id,
                sourceFile = file,
                quad = q,
                rotationDeg = meta.rotationDeg,
                filter = PageFilter.fromKey(meta.filterKey),
                ocrText = meta.ocrText,
            )
        }
    }

    @Synchronized
    fun rename(docId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val next = _documents.value.map {
            if (it.id == docId) it.copy(title = clean, updatedAtMs = now) else it
        }
        writeIndex(next)
        _documents.value = next
    }

    @Synchronized
    fun delete(docId: String) {
        val next = _documents.value.filterNot { it.id == docId }
        writeIndex(next)
        _documents.value = next
        File(rootDir, docId).deleteRecursively()
    }

    private fun readIndex(): List<SavedDocument> {
        // A crash between writing the temp file and the rename leaves only the temp file behind.
        val source = indexFile.takeIf { it.isFile } ?: tmpFile.takeIf { it.isFile } ?: return emptyList()
        val parsed = runCatching {
            json.decodeFromString<DocumentLibraryIndex>(source.readText(Charsets.UTF_8)).documents
        }.getOrNull()
        if (parsed != null) return parsed.sortedByDescending { it.updatedAtMs }
        // Never let the next save overwrite an unreadable index: keep a copy and list the folders instead.
        preserveCorrupt(source)
        // Persist at once: otherwise the next launch finds no index and shows an empty library.
        return recoverFromFolders().also { runCatching { writeIndex(it) } }
    }

    private fun preserveCorrupt(source: File) {
        val backup = File(rootDir, "documents.corrupt-${System.currentTimeMillis()}.json")
        if (!source.renameTo(backup)) runCatching { source.copyTo(backup, overwrite = false) }
    }

    /** Rebuilds minimal entries (pages in capture order, full-frame crop) from the document folders. */
    private fun recoverFromFolders(): List<SavedDocument> {
        val dirs = rootDir.listFiles { f -> f.isDirectory }.orEmpty()
        return dirs.mapNotNull { dir ->
            val pageFiles = dir.listFiles { f -> f.isFile && f.name.startsWith("page_") && f.name.endsWith(".jpg") }
                .orEmpty()
                .sortedWith(compareBy<File>({ it.lastModified() }, { it.name }))
            if (pageFiles.isEmpty()) return@mapNotNull null
            val stamp = pageFiles.maxOf { it.lastModified() }
            SavedDocument(
                id = dir.name,
                title = "Recovered_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(stamp)),
                createdAtMs = pageFiles.minOf { it.lastModified() },
                updatedAtMs = stamp,
                pages = pageFiles.map { f ->
                    SavedPageMeta(
                        id = f.name.removePrefix("page_").removeSuffix(".jpg"),
                        sourceFileName = f.name,
                        quad = QuadDetector.full().toList(),
                    )
                },
                thumbFileName = if (File(dir, "thumb.jpg").isFile) "thumb.jpg" else null,
            )
        }.sortedByDescending { it.updatedAtMs }
    }

    private fun writeIndex(docs: List<SavedDocument>) {
        rootDir.mkdirs()
        FileOutputStream(tmpFile).use { out ->
            out.write(json.encodeToString(DocumentLibraryIndex(docs)).toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (!tmpFile.renameTo(indexFile)) throw IOException("Could not replace ${indexFile.name}")
    }
}

data class EditorPage(
    val id: String = UUID.randomUUID().toString().take(8),
    val sourceFile: File,
    val quad: FloatArray = QuadDetector.full(),
    val rotationDeg: Int = 0,
    val filter: PageFilter = PageFilter.AUTO,
    val ocrText: String = "",
)
