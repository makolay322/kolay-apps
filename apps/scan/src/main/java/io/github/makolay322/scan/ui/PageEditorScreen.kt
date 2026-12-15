package io.github.makolay322.scan.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySegmentedControl
import io.github.makolay322.core.ui.components.KolaySwitchRow
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIconSpec
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.scan.R
import io.github.makolay322.scan.data.EditorPage
import io.github.makolay322.scan.edge.EdgeDetectorController
import io.github.makolay322.scan.edge.QuadDetector
import io.github.makolay322.scan.export.DocumentExporter
import io.github.makolay322.scan.export.ExportFormat
import io.github.makolay322.scan.export.ExportPageInput
import io.github.makolay322.scan.export.ExportQuality
import io.github.makolay322.scan.imaging.PageFilter
import io.github.makolay322.scan.imaging.PageImaging
import io.github.makolay322.scan.ocr.OcrEngine
import io.github.makolay322.scan.ocr.OcrLanguage
import io.github.makolay322.scan.ocr.OcrPage
import io.github.makolay322.scan.ocr.OcrQualityMode
import io.github.makolay322.scan.ocr.TessDataManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

enum class EditorTool { PREVIEW, CROP, FILTER }

@Composable
fun PageEditorScreen(
    onDesk: ((String, String) -> Unit)?,
    initialTitle: String,
    pages: List<EditorPage>,
    aiEdgeEnabled: Boolean,
    tessManager: TessDataManager,
    onPagesChanged: (List<EditorPage>) -> Unit,
    onAddFromCamera: () -> Unit,
    onAddFromGallery: () -> Unit,
    onSaveToLibrary: (title: String, pages: List<EditorPage>) -> Unit,
    onBack: () -> Unit,
    ocrQualityMode: OcrQualityMode = OcrQualityMode.AUTO,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val k = KolayThemeTokens.colors

    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var selectedIdx by remember { mutableIntStateOf(0) }
    var activeTool by remember { mutableStateOf(EditorTool.PREVIEW) }
    var showRenameSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showOcrResultSheet by remember { mutableStateOf(false) }
    var deskDownload by remember { mutableStateOf(false) }
    var showOcrLangSuggestSheet by remember { mutableStateOf(false) }
    var showOcrManagerSheet by remember { mutableStateOf(false) }

    var ocrRunning by remember { mutableStateOf(false) }
    var ocrProgressText by remember { mutableStateOf("") }
    var ocrJob by remember { mutableStateOf<Job?>(null) }
    var activeOcrEngine by remember { mutableStateOf<OcrEngine?>(null) }
    var ocrResultsByPageId by remember { mutableStateOf<Map<String, OcrPage>>(emptyMap()) }

    fun cancelOcr() {
        activeOcrEngine?.cancel()
        ocrJob?.cancel()
    }

    DisposableEffect(Unit) {
        onDispose { cancelOcr() }
    }
    var exporting by remember { mutableStateOf(false) }
    var pendingSafQuality by remember { mutableStateOf(ExportQuality.MEDIUM) }
    var pendingSafSearchable by remember { mutableStateOf(true) }

    val safeIndex = selectedIdx.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val currentPage = pages.getOrNull(safeIndex)

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rawCropBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(
        currentPage?.id,
        currentPage?.sourceFile?.absolutePath,
        currentPage?.rotationDeg,
        currentPage?.filter,
        currentPage?.quad?.contentHashCode(),
        activeTool,
    ) {
        val p = currentPage ?: return@LaunchedEffect
        if (activeTool == EditorTool.CROP) {
            rawCropBitmap = withContext(Dispatchers.Default) {
                runCatching { PageImaging.decode(p.sourceFile, PageImaging.PREVIEW_PIXELS) }.getOrNull()
            }
        } else {
            previewBitmap = withContext(Dispatchers.Default) {
                runCatching {
                    PageImaging.render(p.sourceFile, p.quad, p.rotationDeg, p.filter, PageImaging.PREVIEW_PIXELS)
                }.getOrNull()
            }
        }
    }

    val safPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            exporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val inputs = pages.map { p ->
                        ExportPageInput(
                            sourceFile = p.sourceFile,
                            quad = p.quad,
                            rotationDeg = p.rotationDeg,
                            filter = p.filter,
                            ocrPage = if (pendingSafSearchable) ocrResultsByPageId[p.id] else null,
                        )
                    }
                    context.contentResolver.openOutputStream(uri, "w")?.use { os ->
                        DocumentExporter.writePdfToStream(inputs, pendingSafQuality, os)
                    } ?: error("Cannot open output stream")
                }
            }
            exporting = false
            Toast.makeText(
                context,
                if (res.isSuccess) context.getString(R.string.export_saved) else context.getString(R.string.export_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun updateCurrentPage(transform: (EditorPage) -> EditorPage) {
        if (safeIndex !in pages.indices) return
        val next = pages.toMutableList()
        next[safeIndex] = transform(next[safeIndex])
        onPagesChanged(next)
    }

    fun runOcrAllPages(langCodes: List<String>, forDesk: Boolean = false) {
        if (ocrRunning || pages.isEmpty()) return
        ocrJob = scope.launch {
            ocrRunning = true
            val recognized = LinkedHashMap<String, OcrPage>()
            val updatedPages = pages.toMutableList()
            val result = try {
                withContext(Dispatchers.Default) {
                    OcrEngine(tessManager, langCodes, ocrQualityMode).use { engine ->
                        activeOcrEngine = engine
                        try {
                            pages.forEachIndexed { idx, pg ->
                                ensureActive()
                                val pageNum = idx + 1
                                val totalPages = pages.size
                                withContext(Dispatchers.Main.immediate) {
                                    ocrProgressText = "$pageNum / $totalPages"
                                }
                                // Render without display filter (ORIGINAL) to avoid redundant pixel passes and
                                // harsh BW clipping; OcrEngine applies its own OCR-optimal preprocessing.
                                val bmp = PageImaging.render(pg.sourceFile, pg.quad, pg.rotationDeg, PageFilter.ORIGINAL, 4_500_000L)
                                try {
                                    val res = engine.recognizePage(bmp) { passIdx, passCount ->
                                        val label = if (passCount > 1) {
                                            context.getString(R.string.ocr_pass_progress, pageNum, totalPages, passIdx, passCount)
                                        } else {
                                            "$pageNum / $totalPages"
                                        }
                                        scope.launch(Dispatchers.Main.immediate) {
                                            if (ocrRunning) ocrProgressText = label
                                        }
                                    }
                                    recognized[pg.id] = res
                                    updatedPages[idx] = pg.copy(ocrText = res.text)
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        } finally {
                            activeOcrEngine = null
                        }
                    }
                }
                Result.success(Unit)
            } catch (ce: CancellationException) {
                Result.failure(ce)
            } catch (t: Throwable) {
                Result.failure(t)
            }
            ocrRunning = false
            ocrProgressText = ""
            ocrJob = null
            if (result.isSuccess && forDesk) {
                onDesk?.invoke(title, updatedPages.joinToString("\n\n") { it.ocrText })
            } else if (result.isSuccess) {
                ocrResultsByPageId = recognized
                onPagesChanged(updatedPages)
                onSaveToLibrary(title, updatedPages)
                showOcrResultSheet = true
            } else if (result.exceptionOrNull() is CancellationException) {
                Toast.makeText(
                    context,
                    context.getString(R.string.ocr_cancelled),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.ocr_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun leave() {
        if (pages.isNotEmpty()) onSaveToLibrary(title, pages)
        onBack()
    }

    BackHandler {
        when {
            ocrRunning -> cancelOcr()
            activeTool != EditorTool.PREVIEW -> activeTool = EditorTool.PREVIEW
            else -> leave()
        }
    }

    PageEditorContent(
        title = title,
        pages = pages,
        selectedIndex = safeIndex,
        activeTool = activeTool,
        previewBitmap = previewBitmap,
        rawCropBitmap = rawCropBitmap,
        ocrRunning = ocrRunning,
        ocrProgressText = ocrProgressText,
        onCancelOcr = ::cancelOcr,
        onBack = { leave() },
        onTapTitle = { showRenameSheet = true },
        onSelectPage = { selectedIdx = it },
        onMovePageLeft = {
            if (safeIndex > 0) {
                val next = pages.toMutableList()
                val item = next.removeAt(safeIndex)
                next.add(safeIndex - 1, item)
                onPagesChanged(next)
                selectedIdx = safeIndex - 1
            }
        },
        onMovePageRight = {
            if (safeIndex < pages.lastIndex) {
                val next = pages.toMutableList()
                val item = next.removeAt(safeIndex)
                next.add(safeIndex + 1, item)
                onPagesChanged(next)
                selectedIdx = safeIndex + 1
            }
        },
        onDeletePage = {
            if (pages.size <= 1) {
                onBack()
            } else {
                val next = pages.toMutableList().apply { removeAt(safeIndex) }
                onPagesChanged(next)
                selectedIdx = safeIndex.coerceAtMost(next.lastIndex)
            }
        },
        onAddCamera = onAddFromCamera,
        onAddGallery = onAddFromGallery,
        onSelectTool = { activeTool = it },
        onQuadChange = { newQuad -> updateCurrentPage { it.copy(quad = newQuad) } },
        onResetQuadFull = { updateCurrentPage { it.copy(quad = QuadDetector.full()) } },
        onAutoDetectQuad = {
            val bmp = rawCropBitmap ?: return@PageEditorContent
            scope.launch {
                val detected = withContext(Dispatchers.Default) {
                    EdgeDetectorController(context).use { ctrl ->
                        ctrl.detectImport(aiEdgeEnabled, bmp)
                    }
                }
                updateCurrentPage { it.copy(quad = detected) }
            }
        },
        onRotate = { updateCurrentPage { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) } },
        onSelectFilter = { filter -> updateCurrentPage { it.copy(filter = filter) } },
        onApplyFilterToAll = {
            val f = currentPage?.filter ?: return@PageEditorContent
            onPagesChanged(pages.map { it.copy(filter = f) })
            Toast.makeText(context, context.getString(R.string.editor_filter_applied_all), Toast.LENGTH_SHORT).show()
        },
        onTapDesk = if (onDesk == null || ocrRunning || pages.isEmpty()) null else ({
            if (tessManager.isInstalled("deu")) {
                runOcrAllPages(listOf("deu"), forDesk = true)
            } else {
                deskDownload = true
                showOcrLangSuggestSheet = true
            }
        }),
        onTapOcr = {
            deskDownload = false
            val installed = tessManager.installedCodes()
            if (installed.isEmpty()) {
                showOcrLangSuggestSheet = true
            } else if (pages.any { it.ocrText.isNotBlank() } && ocrResultsByPageId.isNotEmpty()) {
                showOcrResultSheet = true
            } else {
                runOcrAllPages(installed.take(2))
            }
        },
        onTapExport = {
            if (pages.isNotEmpty()) onSaveToLibrary(title, pages)
            showExportSheet = true
        },
    )

    if (showRenameSheet) {
        var draft by remember(title) { mutableStateOf(title) }
        KolayBottomSheet(onDismiss = { showRenameSheet = false }) {
            Text(
                text = stringResource(R.string.doc_rename_title),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            KolayTextField(
                value = draft,
                onValueChange = { draft = it },
                label = stringResource(R.string.doc_name_label),
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KolayTonalButton(stringResource(R.string.action_cancel), { showRenameSheet = false }, Modifier.weight(1f))
                KolayPrimaryButton(
                    text = stringResource(R.string.action_save),
                    enabled = draft.isNotBlank(),
                    onClick = {
                        title = draft.trim()
                        onSaveToLibrary(title, pages)
                        showRenameSheet = false
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showOcrLangSuggestSheet) {
        val suggested = if (deskDownload) requireNotNull(OcrLanguage.byCode("deu")) else OcrLanguage.suggestForLocale()
        var downloading by remember { mutableStateOf(false) }
        var progress by remember { mutableStateOf(0f) }
        var errMsg by remember { mutableStateOf<String?>(null) }

        KolayBottomSheet(onDismiss = { if (!downloading) showOcrLangSuggestSheet = false }) {
            Text(
                text = stringResource(R.string.ocr_first_title),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    if (deskDownload) R.string.desk_pack else R.string.ocr_first_body,
                    suggested.nativeName,
                    String.format(java.util.Locale.ROOT, "%.1f MB", suggested.sizeBytes / (1024f * 1024f)),
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = k.ink2,
            )
            if (downloading) {
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = k.primary,
                    trackColor = k.surface2,
                )
            }
            if (errMsg != null) {
                Spacer(Modifier.height(8.dp))
                Text(errMsg!!, style = MaterialTheme.typography.bodyMedium, color = k.danger)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KolayTonalButton(
                    text = stringResource(R.string.ocr_all_languages),
                    enabled = !downloading,
                    onClick = {
                        showOcrLangSuggestSheet = false
                        showOcrManagerSheet = true
                    },
                    modifier = Modifier.weight(1f),
                )
                KolayPrimaryButton(
                    text = stringResource(R.string.action_download),
                    enabled = !downloading,
                    icon = KolayIcons.Download,
                    onClick = {
                        scope.launch {
                            downloading = true
                            errMsg = null
                            val dl = tessManager.download(suggested) { p ->
                                scope.launch(Dispatchers.Main.immediate) { progress = p }
                            }
                            downloading = false
                            if (dl.isSuccess) {
                                showOcrLangSuggestSheet = false
                                runOcrAllPages(listOf(suggested.code), forDesk = deskDownload)
                            } else {
                                errMsg = dl.exceptionOrNull()?.message ?: context.getString(R.string.ocr_download_failed)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showOcrManagerSheet) {
        OcrLanguagesSheet(
            tessManager = tessManager,
            onDismiss = { showOcrManagerSheet = false },
        )
    }

    if (showOcrResultSheet) {
        val combinedText = pages.mapNotNull { it.ocrText.takeIf { t -> t.isNotBlank() } }.joinToString("\n\n")
        KolayBottomSheet(onDismiss = { showOcrResultSheet = false }) {
            Text(
                text = stringResource(R.string.ocr_result_title),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(k.surface2)
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = combinedText.ifBlank { stringResource(R.string.ocr_no_text) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = k.ink,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KolayTonalButton(
                    text = stringResource(R.string.action_copy),
                    icon = KolayIcons.Copy,
                    enabled = combinedText.isNotBlank(),
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("OCR", combinedText))
                        Toast.makeText(context, context.getString(R.string.copied_notice), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                )
                KolayPrimaryButton(
                    text = stringResource(R.string.action_share),
                    icon = KolayIcons.Share,
                    enabled = combinedText.isNotBlank(),
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, combinedText)
                        }
                        context.startActivity(Intent.createChooser(send, title))
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showExportSheet) {
        var format by remember { mutableStateOf(ExportFormat.PDF) }
        var quality by remember { mutableStateOf(ExportQuality.MEDIUM) }
        var searchable by remember { mutableStateOf(ocrResultsByPageId.isNotEmpty()) }
        val estKb = pages.size * quality.approxKbPerPage
        val estLabel = if (estKb >= 1024) String.format(java.util.Locale.ROOT, "~%.1f MB", estKb / 1024f) else "~$estKb KB"

        KolayBottomSheet(onDismiss = { if (!exporting) showExportSheet = false }) {
            Text(
                text = stringResource(R.string.export_title),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
            )
            Spacer(Modifier.height(12.dp))
            KolaySegmentedControl(
                options = listOf("PDF", "JPEG"),
                selectedIndex = if (format == ExportFormat.PDF) 0 else 1,
                onSelect = { format = if (it == 0) ExportFormat.PDF else ExportFormat.JPEG },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "${stringResource(R.string.export_size_label)} ($estLabel)",
                style = MaterialTheme.typography.labelMedium,
                color = k.ink2,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            KolaySegmentedControl(
                options = listOf(
                    stringResource(R.string.export_size_small),
                    stringResource(R.string.export_size_medium),
                    stringResource(R.string.export_size_high),
                ),
                selectedIndex = quality.ordinal,
                onSelect = { quality = ExportQuality.entries[it] },
            )
            if (format == ExportFormat.PDF && ocrResultsByPageId.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                KolaySwitchRow(
                    title = stringResource(R.string.export_searchable_pdf),
                    subtitle = stringResource(R.string.export_searchable_pdf_sub),
                    checked = searchable,
                    onCheckedChange = { searchable = it },
                    leadingIcon = KolayIcons.Ocr,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KolayTonalButton(
                    text = stringResource(R.string.action_share),
                    icon = KolayIcons.Share,
                    enabled = !exporting && pages.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            exporting = true
                            val inputs = pages.map { p ->
                                ExportPageInput(
                                    p.sourceFile,
                                    p.quad,
                                    p.rotationDeg,
                                    p.filter,
                                    if (searchable) ocrResultsByPageId[p.id] else null,
                                )
                            }
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    if (format == ExportFormat.PDF) {
                                        val f = DocumentExporter.exportPdfToCache(context, title, inputs, quality)
                                        DocumentExporter.buildShareIntent(context, listOf(f), "application/pdf")
                                    } else {
                                        val files = DocumentExporter.exportJpegsToCache(context, title, inputs, quality)
                                        DocumentExporter.buildShareIntent(context, files, "image/jpeg")
                                    }
                                }
                            }
                            exporting = false
                            showExportSheet = false
                            res.onSuccess { intent ->
                                context.startActivity(Intent.createChooser(intent, title))
                            }.onFailure {
                                Toast.makeText(context, context.getString(R.string.export_failed), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                KolayPrimaryButton(
                    text = stringResource(R.string.action_save),
                    icon = KolayIcons.Download,
                    enabled = !exporting && pages.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            exporting = true
                            val inputs = pages.map { p ->
                                ExportPageInput(
                                    p.sourceFile,
                                    p.quad,
                                    p.rotationDeg,
                                    p.filter,
                                    if (searchable) ocrResultsByPageId[p.id] else null,
                                )
                            }
                            val saved = withContext(Dispatchers.IO) {
                                runCatching {
                                    if (format == ExportFormat.PDF) {
                                        DocumentExporter.savePdfToMediaStoreApi29(context, title, inputs, quality)
                                    } else {
                                        DocumentExporter.saveJpegsToMediaStoreApi29(context, title, inputs, quality)
                                    }
                                }
                            }
                            exporting = false
                            val value = saved.getOrNull()
                            if (value == null && format == ExportFormat.PDF) {
                                // API 26-28 fallback: SAF CreateDocument (zero storage permissions)
                                pendingSafQuality = quality
                                pendingSafSearchable = searchable
                                showExportSheet = false
                                safPdfLauncher.launch(DocumentExporter.sanitizeFileName(title) + ".pdf")
                            } else {
                                showExportSheet = false
                                Toast.makeText(
                                    context,
                                    if (saved.isSuccess && value != null) {
                                        context.getString(R.string.export_saved)
                                    } else {
                                        context.getString(R.string.export_failed)
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun PageEditorContent(
    title: String,
    pages: List<EditorPage>,
    selectedIndex: Int,
    activeTool: EditorTool,
    previewBitmap: Bitmap?,
    rawCropBitmap: Bitmap?,
    ocrRunning: Boolean,
    ocrProgressText: String,
    onBack: () -> Unit,
    onTapTitle: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onMovePageLeft: () -> Unit,
    onMovePageRight: () -> Unit,
    onDeletePage: () -> Unit,
    onAddCamera: () -> Unit,
    onAddGallery: () -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onQuadChange: (FloatArray) -> Unit,
    onResetQuadFull: () -> Unit,
    onAutoDetectQuad: () -> Unit,
    onRotate: () -> Unit,
    onSelectFilter: (PageFilter) -> Unit,
    onApplyFilterToAll: () -> Unit,
    onTapOcr: () -> Unit,
    onTapExport: () -> Unit,
    modifier: Modifier = Modifier,
    onTapDesk: (() -> Unit)? = null,
    onCancelOcr: (() -> Unit)? = null,
) {
    val k = KolayThemeTokens.colors
    val currentPage = pages.getOrNull(selectedIndex)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(k.surface2)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(spec = KolayIcons.Back, contentDescription = stringResource(R.string.action_back), size = 18.dp, tint = k.ink)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onTapTitle)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = k.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${selectedIndex + 1} / ${pages.size.coerceAtLeast(1)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = k.ink3,
                )
            }
            KolayPrimaryButton(
                text = stringResource(R.string.action_export),
                icon = KolayIcons.Export,
                onClick = onTapExport,
            )
        }

        // Main page stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(k.surface2)
                .border(1.dp, k.line, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                ocrRunning -> {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = k.primary)
                        Text(
                            text = "${stringResource(R.string.ocr_running)} $ocrProgressText",
                            style = MaterialTheme.typography.bodyLarge,
                            color = k.ink,
                        )
                        if (onCancelOcr != null) {
                            KolayTonalButton(
                                text = stringResource(R.string.action_cancel),
                                onClick = onCancelOcr,
                            )
                        }
                    }
                }
                activeTool == EditorTool.CROP && currentPage != null && rawCropBitmap != null -> {
                    CropQuadCanvas(
                        bitmap = rawCropBitmap,
                        quad = currentPage.quad,
                        onQuadChange = onQuadChange,
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                    )
                }
                previewBitmap != null -> {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                    )
                }
                else -> {
                    KolayIcon(spec = KolayIcons.Document, contentDescription = null, size = 40.dp, tint = k.ink3)
                }
            }
        }

        // Context sub-bar for Crop or Filter
        if (activeTool == EditorTool.CROP) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KolayTonalButton(stringResource(R.string.crop_auto), onAutoDetectQuad, Modifier.weight(1f))
                KolayTonalButton(stringResource(R.string.crop_full), onResetQuadFull, Modifier.weight(1f))
                KolayPrimaryButton(stringResource(R.string.action_done), { onSelectTool(EditorTool.PREVIEW) }, Modifier.weight(1f))
            }
        } else if (activeTool == EditorTool.FILTER && currentPage != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(PageFilter.entries) { _, f ->
                        val active = currentPage.filter == f
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) k.primary else k.surface)
                                .border(1.dp, if (active) k.primary else k.line, CircleShape)
                                .clickable { onSelectFilter(f) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = filterLabel(f),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) k.onPrimary else k.ink,
                            )
                        }
                    }
                }
                if (pages.size > 1) {
                    KolayTonalButton(
                        text = stringResource(R.string.editor_apply_all),
                        onClick = onApplyFilterToAll,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                    )
                }
            }
        }

        if (onTapDesk != null && activeTool == EditorTool.PREVIEW) {
            KolayTonalButton(
                stringResource(R.string.desk_send), onTapDesk,
                Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            )
        }

        // Page reorder / add / delete strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(pages, key = { _, p -> p.id }) { idx, _ ->
                    val sel = idx == selectedIndex
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 38.dp, minHeight = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) k.primary else k.surface)
                            .border(1.dp, if (sel) k.primary else k.line, RoundedCornerShape(10.dp))
                            .clickable { onSelectPage(idx) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (sel) k.onPrimary else k.ink,
                        )
                    }
                }
                item {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(k.primarySoft)
                            .clickable(onClick = onAddCamera),
                        contentAlignment = Alignment.Center,
                    ) {
                        KolayIcon(spec = KolayIcons.Add, contentDescription = stringResource(R.string.action_add_page), size = 16.dp, tint = k.onPrimarySoft)
                    }
                }
                item {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(k.surface)
                            .border(1.dp, k.line, RoundedCornerShape(10.dp))
                            .clickable(onClick = onAddGallery),
                        contentAlignment = Alignment.Center,
                    ) {
                        KolayIcon(spec = KolayIcons.Gallery, contentDescription = stringResource(R.string.action_import_gallery), size = 16.dp, tint = k.ink2)
                    }
                }
            }
            if (pages.size > 1) {
                MiniIconBtn(KolayIcons.Back, stringResource(R.string.page_move_left), enabled = selectedIndex > 0, onClick = onMovePageLeft)
                MiniIconBtn(KolayIcons.Forward, stringResource(R.string.page_move_right), enabled = selectedIndex < pages.lastIndex, onClick = onMovePageRight)
            }
            MiniIconBtn(KolayIcons.Delete, stringResource(R.string.action_delete), enabled = pages.isNotEmpty(), tint = k.danger, onClick = onDeletePage)
        }

        // Bottom editor actions bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(k.surface)
                .border(1.dp, k.line)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            EditorActionTab(
                label = stringResource(R.string.tool_crop),
                icon = KolayIcons.Crop,
                active = activeTool == EditorTool.CROP,
                onClick = { onSelectTool(if (activeTool == EditorTool.CROP) EditorTool.PREVIEW else EditorTool.CROP) },
            )
            EditorActionTab(
                label = stringResource(R.string.tool_rotate),
                icon = KolayIcons.Rotate,
                active = false,
                onClick = onRotate,
            )
            EditorActionTab(
                label = stringResource(R.string.tool_filter),
                icon = KolayIcons.Filter,
                active = activeTool == EditorTool.FILTER,
                onClick = { onSelectTool(if (activeTool == EditorTool.FILTER) EditorTool.PREVIEW else EditorTool.FILTER) },
            )
            EditorActionTab(
                label = stringResource(R.string.tool_ocr),
                icon = KolayIcons.Ocr,
                active = false,
                onClick = onTapOcr,
            )
        }
    }
}

/**
 * Interactive 4-corner crop canvas with a circular magnifier loupe while dragging a corner.
 */
@Composable
fun CropQuadCanvas(
    bitmap: Bitmap,
    quad: FloatArray,
    onQuadChange: (FloatArray) -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    val imgBmp = remember(bitmap) { bitmap.asImageBitmap() }
    var activeCorner by remember { mutableIntStateOf(-1) }
    var workingQuad by remember(quad) { mutableStateOf(quad.copyOf()) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }
        val scale = min(boxW / bitmap.width.toFloat(), boxH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val ox = (boxW - drawW) / 2f
        val oy = (boxH - drawH) / 2f

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bitmap, drawW, drawH) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            var best = -1
                            var bestD = with(density) { 44.dp.toPx() }
                            for (i in 0 until 4) {
                                val cx = ox + workingQuad[i * 2] * drawW
                                val cy = oy + workingQuad[i * 2 + 1] * drawH
                                val d = hypot(pos.x - cx, pos.y - cy)
                                if (d < bestD) {
                                    bestD = d
                                    best = i
                                }
                            }
                            activeCorner = best
                        },
                        onDragEnd = {
                            if (activeCorner >= 0) {
                                onQuadChange(workingQuad.copyOf())
                                activeCorner = -1
                            }
                        },
                        onDragCancel = { activeCorner = -1 },
                        onDrag = { change, dragAmount ->
                            if (activeCorner >= 0) {
                                change.consume()
                                val next = workingQuad.copyOf()
                                val idx = activeCorner * 2
                                next[idx] = ((next[idx] * drawW + dragAmount.x) / drawW).coerceIn(0f, 1f)
                                next[idx + 1] = ((next[idx + 1] * drawH + dragAmount.y) / drawH).coerceIn(0f, 1f)
                                workingQuad = next
                            }
                        },
                    )
                },
        ) {
            drawImage(
                image = imgBmp,
                dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
            )
            val path = Path().apply {
                moveTo(ox + workingQuad[0] * drawW, oy + workingQuad[1] * drawH)
                lineTo(ox + workingQuad[2] * drawW, oy + workingQuad[3] * drawH)
                lineTo(ox + workingQuad[4] * drawW, oy + workingQuad[5] * drawH)
                lineTo(ox + workingQuad[6] * drawW, oy + workingQuad[7] * drawH)
                close()
            }
            drawPath(path, color = k.primary.copy(alpha = 0.16f))
            drawPath(path, color = k.primary, style = Stroke(width = 2.5.dp.toPx()))
            for (i in 0 until 4) {
                val cx = ox + workingQuad[i * 2] * drawW
                val cy = oy + workingQuad[i * 2 + 1] * drawH
                drawCircle(color = k.surface, radius = 11.dp.toPx(), center = Offset(cx, cy))
                drawCircle(
                    color = if (i == activeCorner) k.accent else k.primary,
                    radius = 11.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx()),
                )
            }

            // Magnifier loupe while dragging a corner
            if (activeCorner >= 0) {
                val u = workingQuad[activeCorner * 2]
                val v = workingQuad[activeCorner * 2 + 1]
                val loupeR = 52.dp.toPx()
                val margin = 14.dp.toPx()
                val lx = if (u < 0.5f) size.width - loupeR - margin else loupeR + margin
                val ly = loupeR + margin
                val srcPxW = (bitmap.width * 0.22f).roundToInt().coerceAtLeast(48)
                val srcPxH = (bitmap.height * 0.22f).roundToInt().coerceAtLeast(48)
                val sx = (u * bitmap.width - srcPxW / 2f).roundToInt().coerceIn(0, (bitmap.width - srcPxW).coerceAtLeast(0))
                val sy = (v * bitmap.height - srcPxH / 2f).roundToInt().coerceIn(0, (bitmap.height - srcPxH).coerceAtLeast(0))

                val circlePath = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(lx - loupeR, ly - loupeR, lx + loupeR, ly + loupeR))
                }
                clipPath(circlePath) {
                    drawRect(Color.Black, topLeft = Offset(lx - loupeR, ly - loupeR), size = androidx.compose.ui.geometry.Size(loupeR * 2, loupeR * 2))
                    drawImage(
                        image = imgBmp,
                        srcOffset = IntOffset(sx, sy),
                        srcSize = IntSize(srcPxW.coerceAtMost(bitmap.width - sx), srcPxH.coerceAtMost(bitmap.height - sy)),
                        dstOffset = IntOffset((lx - loupeR).roundToInt(), (ly - loupeR).roundToInt()),
                        dstSize = IntSize((loupeR * 2).roundToInt(), (loupeR * 2).roundToInt()),
                    )
                    // Crosshair inside loupe
                    drawLine(k.accent, Offset(lx - 14.dp.toPx(), ly), Offset(lx + 14.dp.toPx(), ly), strokeWidth = 2.dp.toPx())
                    drawLine(k.accent, Offset(lx, ly - 14.dp.toPx()), Offset(lx, ly + 14.dp.toPx()), strokeWidth = 2.dp.toPx())
                }
                drawCircle(color = k.primary, radius = loupeR, center = Offset(lx, ly), style = Stroke(width = 3.dp.toPx()))
            }
        }
    }
}

@Composable
private fun filterLabel(filter: PageFilter): String = when (filter) {
    PageFilter.ORIGINAL -> stringResource(R.string.filter_original)
    PageFilter.AUTO -> stringResource(R.string.filter_auto)
    PageFilter.GRAY -> stringResource(R.string.filter_gray)
    PageFilter.BW -> stringResource(R.string.filter_bw)
    PageFilter.SHADOW -> stringResource(R.string.filter_shadow)
}

@Composable
private fun MiniIconBtn(
    icon: KolayIconSpec,
    desc: String,
    enabled: Boolean,
    tint: Color = KolayThemeTokens.colors.ink2,
    onClick: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(k.surface)
            .border(1.dp, k.line, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        KolayIcon(spec = icon, contentDescription = desc, size = 16.dp, tint = if (enabled) tint else k.ink3.copy(alpha = 0.4f))
    }
}

@Composable
private fun EditorActionTab(
    label: String,
    icon: KolayIconSpec,
    active: Boolean,
    onClick: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 68.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) k.primarySoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        KolayIcon(
            spec = icon,
            contentDescription = null,
            size = 20.dp,
            tint = if (active) k.primary else k.ink2,
            accentActive = active,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (active) k.primary else k.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
