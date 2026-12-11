package io.github.makolay322.scan.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.scan.R
import io.github.makolay322.scan.export.DocumentExporter
import io.github.makolay322.scan.pdf.PdfEditorEngine
import io.github.makolay322.scan.pdf.PdfOpenError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class PdfToolPageItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val label: String,
    val ref: PdfEditorEngine.PageRef,
    val selected: Boolean = false,
    val thumb: Bitmap? = null,
)

@Composable
fun PdfToolsScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val k = KolayThemeTokens.colors

    val pages = remember { mutableStateListOf<PdfToolPageItem>() }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var lockedPdfFile by remember { mutableStateOf<Pair<File, String>?>(null) }
    var passwordInput by remember { mutableStateOf("") }
    var pendingSafRefs by remember { mutableStateOf<List<PdfEditorEngine.PageRef>>(emptyList()) }

    val tmpDir = remember(context) { File(context.cacheDir, "pdf_tmp").apply { mkdirs() } }
    val workDir = remember(context) { File(context.cacheDir, "pdf_work").apply { mkdirs() } }

    fun importPdfFile(file: File, displayName: String, password: String = "") {
        scope.launch {
            busy = true
            errorMsg = null
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    PdfEditorEngine.init(context)
                    val info = PdfEditorEngine.inspect(file, password, tmpDir)
                    val renderFile = if (password.isNotEmpty()) {
                        val dec = File(workDir, "dec_${UUID.randomUUID().toString().take(8)}.pdf")
                        PdfEditorEngine.decryptCopy(file, password, dec, tmpDir)
                        dec
                    } else {
                        file
                    }
                    (0 until info.pageCount).map { idx ->
                        val ref = PdfEditorEngine.PageRef.PdfPageRef(renderFile, idx, 0, "")
                        val thumb = PdfEditorEngine.renderThumb(ref, 220)
                        PdfToolPageItem(
                            label = "$displayName · ${idx + 1}",
                            ref = ref,
                            thumb = thumb,
                        )
                    }
                }
            }
            busy = false
            res.onSuccess { items ->
                pages.addAll(items)
            }.onFailure { err ->
                when (err) {
                    is PdfOpenError.Encrypted -> {
                        lockedPdfFile = file to displayName
                        passwordInput = ""
                        errorMsg = if (password.isNotEmpty()) context.getString(R.string.pdf_wrong_password) else null
                    }
                    is PdfOpenError.Corrupted -> {
                        errorMsg = context.getString(R.string.pdf_broken_error)
                    }
                    else -> {
                        errorMsg = err.message ?: context.getString(R.string.pdf_broken_error)
                    }
                }
            }
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            for (uri in uris) {
                val copied = withContext(Dispatchers.IO) { copyUriToFile(context, uri, workDir, "pdf") }
                if (copied != null) {
                    importPdfFile(copied.first, copied.second)
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val added = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val copied = copyUriToFile(context, uri, workDir, "img") ?: return@mapNotNull null
                    val ref = PdfEditorEngine.PageRef.ImagePageRef(copied.first)
                    val thumb = PdfEditorEngine.renderThumb(ref, 220)
                    PdfToolPageItem(label = copied.second, ref = ref, thumb = thumb)
                }
            }
            pages.addAll(added)
            busy = false
        }
    }

    val safCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri == null || pendingSafRefs.isEmpty()) return@rememberLauncherForActivityResult
        val refs = pendingSafRefs
        pendingSafRefs = emptyList()
        scope.launch {
            busy = true
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    PdfEditorEngine.init(context)
                    context.contentResolver.openOutputStream(uri, "w")?.use { os ->
                        PdfEditorEngine.buildPdf(refs, os, tmpDir)
                    } ?: error("Cannot open stream")
                }.isSuccess
            }
            busy = false
            Toast.makeText(
                context,
                if (ok) context.getString(R.string.export_saved) else context.getString(R.string.export_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun exportSelectedOrAll(share: Boolean) {
        val chosen = pages.filter { it.selected }.ifEmpty { pages.toList() }
        if (chosen.isEmpty()) return
        val refs = chosen.map { it.ref }
        val fileName = if (pages.any { it.selected }) "Split_PDF.pdf" else "Merged_PDF.pdf"

        scope.launch {
            busy = true
            errorMsg = null
            if (share) {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        PdfEditorEngine.init(context)
                        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val outFile = File(outDir, fileName)
                        FileOutputStream(outFile).use { fos ->
                            PdfEditorEngine.buildPdf(refs, fos, tmpDir)
                        }
                        DocumentExporter.buildShareIntent(context, listOf(outFile), "application/pdf")
                    }
                }
                busy = false
                res.onSuccess { intent ->
                    context.startActivity(Intent.createChooser(intent, fileName))
                }.onFailure { err ->
                    errorMsg = err.message ?: context.getString(R.string.export_failed)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        PdfEditorEngine.init(context)
                        val cr = context.contentResolver
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                            put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/Kolay Scan")
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                        val uri = runCatching {
                            cr.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                        }.getOrNull() ?: cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: error("Cannot create MediaStore PDF")
                        try {
                            cr.openOutputStream(uri, "w")?.use { os ->
                                PdfEditorEngine.buildPdf(refs, os, tmpDir)
                            } ?: error("Cannot write PDF")
                            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                        } catch (t: Throwable) {
                            runCatching { cr.delete(uri, null, null) }
                            throw t
                        }
                    }
                }
                busy = false
                Toast.makeText(
                    context,
                    if (res.isSuccess) context.getString(R.string.export_saved) else context.getString(R.string.export_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                busy = false
                pendingSafRefs = refs
                safCreateLauncher.launch(fileName)
            }
        }
    }

    PdfToolsContent(
        pages = pages,
        busy = busy,
        errorMsg = errorMsg,
        onAddPdfs = { pdfPicker.launch(arrayOf("application/pdf")) },
        onAddImages = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onToggleSelect = { idx ->
            pages[idx] = pages[idx].copy(selected = !pages[idx].selected)
        },
        onRotate = { idx ->
            val cur = pages[idx]
            val nextRef = when (val r = cur.ref) {
                is PdfEditorEngine.PageRef.PdfPageRef -> r.copy(rotationDeg = (r.rotationDeg + 90) % 360)
                is PdfEditorEngine.PageRef.ImagePageRef -> r.copy(rotationDeg = (r.rotationDeg + 90) % 360)
            }
            pages[idx] = cur.copy(ref = nextRef)
        },
        onMoveUp = { idx ->
            if (idx > 0) {
                val item = pages.removeAt(idx)
                pages.add(idx - 1, item)
            }
        },
        onMoveDown = { idx ->
            if (idx < pages.lastIndex) {
                val item = pages.removeAt(idx)
                pages.add(idx + 1, item)
            }
        },
        onDelete = { idx -> pages.removeAt(idx) },
        onClearAll = { pages.clear() },
        onSavePdf = { exportSelectedOrAll(share = false) },
        onSharePdf = { exportSelectedOrAll(share = true) },
        modifier = modifier,
    )

    val locked = lockedPdfFile
    if (locked != null) {
        KolayBottomSheet(onDismiss = { lockedPdfFile = null }) {
            Text(
                text = stringResource(R.string.pdf_password_title),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.pdf_password_body, locked.second),
                style = MaterialTheme.typography.bodyMedium,
                color = k.ink2,
            )
            Spacer(Modifier.height(12.dp))
            KolayTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = stringResource(R.string.pdf_password_label),
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KolayTonalButton(stringResource(R.string.action_cancel), { lockedPdfFile = null }, Modifier.weight(1f))
                KolayPrimaryButton(
                    text = stringResource(R.string.pdf_unlock),
                    enabled = passwordInput.isNotEmpty(),
                    onClick = {
                        val target = locked
                        val pw = passwordInput
                        lockedPdfFile = null
                        importPdfFile(target.first, target.second, pw)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun PdfToolsContent(
    pages: List<PdfToolPageItem>,
    busy: Boolean,
    errorMsg: String?,
    onAddPdfs: () -> Unit,
    onAddImages: () -> Unit,
    onToggleSelect: (Int) -> Unit,
    onRotate: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onClearAll: () -> Unit,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    val selectedCount = pages.count { it.selected }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.pdf_tools_title),
                style = MaterialTheme.typography.headlineSmall,
                color = k.ink,
                modifier = Modifier.padding(start = 4.dp),
            )
            if (pages.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(k.surface2)
                        .clickable(onClick = onClearAll)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.action_clear), style = MaterialTheme.typography.labelMedium, color = k.ink2)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KolayTonalButton(
                text = stringResource(R.string.pdf_add_files),
                icon = KolayIcons.PdfMerge,
                onClick = onAddPdfs,
                modifier = Modifier.weight(1f),
            )
            KolayTonalButton(
                text = stringResource(R.string.pdf_add_images),
                icon = KolayIcons.Gallery,
                onClick = onAddImages,
                modifier = Modifier.weight(1f),
            )
        }

        if (errorMsg != null) {
            Spacer(Modifier.height(10.dp))
            KolayCard(padding = PaddingValues(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KolayIcon(spec = KolayIcons.Warning, contentDescription = null, size = 18.dp, tint = k.danger)
                    Text(errorMsg, style = MaterialTheme.typography.bodyMedium, color = k.danger)
                }
            }
        }

        if (busy) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = k.primary)
            }
        }

        Spacer(Modifier.height(10.dp))

        if (pages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                KolayEmptyState(
                    icon = KolayIcons.PdfMerge,
                    title = stringResource(R.string.pdf_empty_title),
                    message = stringResource(R.string.pdf_empty_body),
                    actionLabel = stringResource(R.string.pdf_add_files),
                    onAction = onAddPdfs,
                )
            }
        } else {
            Text(
                text = if (selectedCount > 0) {
                    stringResource(R.string.pdf_split_hint, selectedCount)
                } else {
                    pluralStringResource(R.plurals.page_count, pages.size, pages.size)
                },
                style = MaterialTheme.typography.bodySmall,
                color = k.ink3,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                itemsIndexed(pages, key = { _, item -> item.id }) { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(k.surface)
                            .border(1.dp, if (item.selected) k.primary else k.line, RoundedCornerShape(16.dp))
                            .clickable { onToggleSelect(idx) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = item.selected,
                            onCheckedChange = { onToggleSelect(idx) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = k.primary,
                                checkmarkColor = k.onPrimary,
                                uncheckedColor = k.ink3,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 40.dp, height = 52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(k.surface2),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item.thumb != null) {
                                Image(
                                    bitmap = item.thumb.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                KolayIcon(spec = KolayIcons.Document, contentDescription = null, size = 18.dp, tint = k.ink3)
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = k.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                val rot = item.ref.rotationDeg
                                if (rot != 0) {
                                    Text(
                                        text = "$rot°",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = k.primary,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PdfMiniBtn(KolayIcons.Rotate, stringResource(R.string.tool_rotate), true) { onRotate(idx) }
                                PdfMiniBtn(KolayIcons.Back, stringResource(R.string.page_move_left), idx > 0, iconRotation = 90f) { onMoveUp(idx) }
                                PdfMiniBtn(KolayIcons.Forward, stringResource(R.string.page_move_right), idx < pages.lastIndex, iconRotation = 90f) { onMoveDown(idx) }
                                PdfMiniBtn(KolayIcons.Delete, stringResource(R.string.action_delete), true, tint = k.danger) { onDelete(idx) }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KolayTonalButton(
                    text = stringResource(R.string.action_share),
                    icon = KolayIcons.Share,
                    enabled = !busy,
                    onClick = onSharePdf,
                    modifier = Modifier.weight(1f),
                )
                KolayPrimaryButton(
                    text = if (selectedCount > 0) {
                        stringResource(R.string.pdf_extract_count, selectedCount)
                    } else {
                        stringResource(R.string.pdf_save_merged)
                    },
                    icon = KolayIcons.Download,
                    enabled = !busy,
                    onClick = onSavePdf,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PdfMiniBtn(
    icon: io.github.makolay322.core.ui.icons.KolayIconSpec,
    desc: String,
    enabled: Boolean,
    tint: androidx.compose.ui.graphics.Color = KolayThemeTokens.colors.ink2,
    iconRotation: Float = 0f,
    onClick: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(k.surface2)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        KolayIcon(
            spec = icon,
            contentDescription = desc,
            size = 15.dp,
            tint = if (enabled) tint else k.ink3.copy(alpha = 0.35f),
            modifier = if (iconRotation != 0f) Modifier.rotate(iconRotation) else Modifier,
        )
    }
}

private fun copyUriToFile(context: Context, uri: Uri, dir: File, prefix: String): Pair<File, String>? {
    return runCatching {
        val name = uri.lastPathSegment?.substringAfterLast('/')?.take(40) ?: "$prefix.bin"
        val out = File(dir, "${prefix}_${UUID.randomUUID().toString().take(8)}_${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(out).use { output ->
                input.copyTo(output)
            }
        } ?: return null
        out to name
    }.getOrNull()
}
