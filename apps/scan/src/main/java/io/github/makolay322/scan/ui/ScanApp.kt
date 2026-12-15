package io.github.makolay322.scan.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.components.KolayBottomBar
import io.github.makolay322.core.ui.components.KolayNavItem
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.scan.R
import io.github.makolay322.scan.data.DocumentLibraryStore
import io.github.makolay322.scan.data.EditorPage
import io.github.makolay322.scan.data.ScanPreferences
import io.github.makolay322.scan.edge.EdgeDetectorController
import io.github.makolay322.scan.edge.QuadDetector
import io.github.makolay322.scan.imaging.PageFilter
import io.github.makolay322.scan.imaging.PageImaging
import io.github.makolay322.scan.ocr.TessDataManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class ScanTab(val id: String) {
    DOCUMENTS("documents"),
    PDF_TOOLS("pdf_tools"),
    SETTINGS("settings"),
}

private sealed class ActiveFlow {
    data object None : ActiveFlow()
    data class Camera(val mode: CameraScanMode, val appendToEditor: Boolean = false) : ActiveFlow()
    data class Editor(
        val docId: String?,
        val title: String,
        val pages: List<EditorPage>,
    ) : ActiveFlow()
    data object NetScan : ActiveFlow()
}

@Composable
internal fun ScanApp(
    desk: DeskModel,
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    scanPrefs: ScanPreferences,
    docStore: DocumentLibraryStore,
    tessManager: TessDataManager,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val k = KolayThemeTokens.colors

    var selectedTab by rememberSaveable { mutableStateOf(ScanTab.DOCUMENTS.id) }
    var activeFlow by remember { mutableStateOf<ActiveFlow>(ActiveFlow.None) }
    val scanSettings by scanPrefs.state.collectAsState()
    val documents by docStore.documents.collectAsState()

    var galleryTargetEditor by remember { mutableStateOf<ActiveFlow.Editor?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = withContext(Dispatchers.Default) {
                val dir = File(context.cacheDir, "imports").apply { mkdirs() }
                EdgeDetectorController(context).use { detector ->
                    uris.mapNotNull { uri ->
                        runCatching {
                            val f = File(dir, "imp_${UUID.randomUUID().toString().take(8)}.jpg")
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                FileOutputStream(f).use { output -> input.copyTo(output) }
                            } ?: return@mapNotNull null
                            val bmp = runCatching { PageImaging.decode(f, PageImaging.PREVIEW_PIXELS) }.getOrNull()
                            val quad = if (bmp != null) {
                                try {
                                    detector.detectImport(scanSettings.aiEdgeEnabled, bmp)
                                } finally {
                                    bmp.recycle()
                                }
                            } else {
                                QuadDetector.full()
                            }
                            EditorPage(sourceFile = f, quad = quad, filter = PageFilter.AUTO)
                        }.getOrNull()
                    }
                }
            }
            if (imported.isEmpty()) return@launch
            val existing = galleryTargetEditor
            galleryTargetEditor = null
            activeFlow = if (existing != null) {
                existing.copy(pages = existing.pages + imported)
            } else {
                ActiveFlow.Editor(
                    docId = null,
                    title = docStore.defaultTitle(),
                    pages = imported,
                )
            }
        }
    }

    DeskDialog(desk)

    when (val flow = activeFlow) {
        is ActiveFlow.Camera -> {
            CameraScanScreen(
                initialMode = flow.mode,
                aiEdgeEnabled = scanSettings.aiEdgeEnabled,
                autoCaptureEnabled = scanSettings.autoCaptureEnabled,
                onToggleAutoCapture = scanPrefs::setAutoCaptureEnabled,
                autoCropEnabled = scanSettings.autoCropEnabled,
                onToggleAutoCrop = scanPrefs::setAutoCropEnabled,
                onOpenGallery = {
                    // While adding to an open document the picked images must join it, not replace it.
                    if (!flow.appendToEditor) galleryTargetEditor = null
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onFinishedPages = { newPages ->
                    val prev = galleryTargetEditor
                    activeFlow = if (flow.appendToEditor && prev != null) {
                        galleryTargetEditor = null
                        prev.copy(pages = prev.pages + newPages)
                    } else {
                        ActiveFlow.Editor(
                            docId = null,
                            title = docStore.defaultTitle(),
                            pages = newPages,
                        )
                    }
                },
                onClose = {
                    val prev = galleryTargetEditor
                    activeFlow = if (flow.appendToEditor && prev != null) {
                        galleryTargetEditor = null
                        prev
                    } else {
                        ActiveFlow.None
                    }
                },
            )
        }

        is ActiveFlow.Editor -> {
            PageEditorScreen(
                onDesk = if (desk.address != null) desk::preview else null,
                initialTitle = flow.title,
                pages = flow.pages,
                aiEdgeEnabled = scanSettings.aiEdgeEnabled,
                ocrQualityMode = scanSettings.ocrQualityMode,
                tessManager = tessManager,
                onPagesChanged = { updated ->
                    activeFlow = flow.copy(pages = updated)
                },
                onAddFromCamera = {
                    galleryTargetEditor = flow
                    activeFlow = ActiveFlow.Camera(CameraScanMode.DOCUMENT, appendToEditor = true)
                },
                onAddFromGallery = {
                    galleryTargetEditor = flow
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onSaveToLibrary = { saveTitle, savePages ->
                    // Fix the document id before the background save so a second quick save
                    // (rename, export, back) updates the same document instead of creating a copy.
                    val current = activeFlow as? ActiveFlow.Editor ?: flow
                    val saveId = current.docId ?: UUID.randomUUID().toString()
                    if (current.docId == null) activeFlow = current.copy(docId = saveId)
                    scope.launch(Dispatchers.IO) {
                        // A full disk or a purged cache file must not crash the app.
                        val saved = runCatching { docStore.saveDocument(saveId, saveTitle, savePages) }.getOrNull()
                        withContext(Dispatchers.Main) {
                            if (saved == null) {
                                Toast.makeText(context, R.string.export_failed, Toast.LENGTH_SHORT).show()
                                return@withContext
                            }
                            val cur = activeFlow
                            if (cur is ActiveFlow.Editor) {
                                activeFlow = cur.copy(docId = saved.id, title = saved.title)
                            }
                        }
                    }
                },
                onBack = { activeFlow = ActiveFlow.None },
            )
        }

        is ActiveFlow.NetScan -> {
            NetScanScreen(
                onPagesScanned = { pages ->
                    activeFlow = ActiveFlow.Editor(
                        docId = null,
                        title = docStore.defaultTitle("WiFi"),
                        pages = pages,
                    )
                },
                onClose = { activeFlow = ActiveFlow.None },
            )
        }

        ActiveFlow.None -> {
            val navItems = listOf(
                KolayNavItem(ScanTab.DOCUMENTS.id, stringResource(R.string.nav_documents), KolayIcons.Document),
                KolayNavItem(ScanTab.PDF_TOOLS.id, stringResource(R.string.nav_pdf_tools), KolayIcons.PdfMerge),
                KolayNavItem(ScanTab.SETTINGS.id, stringResource(R.string.nav_settings), KolayIcons.Settings),
            )
            BackHandler(enabled = selectedTab != ScanTab.DOCUMENTS.id) { selectedTab = ScanTab.DOCUMENTS.id }
            Scaffold(
                containerColor = k.bg,
                bottomBar = {
                    KolayBottomBar(
                        items = navItems,
                        selectedId = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(k.bg)
                        .padding(innerPadding),
                ) {
                    when (selectedTab) {
                        ScanTab.DOCUMENTS.id -> DocumentsScreen(
                            documents = documents,
                            thumbProvider = docStore::thumbFile,
                            onStartScan = { idCard ->
                                galleryTargetEditor = null
                                activeFlow = ActiveFlow.Camera(
                                    if (idCard) CameraScanMode.ID_CARD else CameraScanMode.DOCUMENT,
                                )
                            },
                            onImportGallery = {
                                galleryTargetEditor = null
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onOpenWifiScanner = { activeFlow = ActiveFlow.NetScan },
                            onOpenDocument = { doc ->
                                val loaded = docStore.loadEditorPages(doc)
                                if (loaded.isNotEmpty()) {
                                    activeFlow = ActiveFlow.Editor(doc.id, doc.title, loaded)
                                }
                            },
                            onRenameDocument = { doc, newName -> docStore.rename(doc.id, newName) },
                            onDeleteDocument = { doc -> docStore.delete(doc.id) },
                        )

                        ScanTab.PDF_TOOLS.id -> PdfToolsScreen()

                        ScanTab.SETTINGS.id -> ScanSettingsScreen(
                            deskAddress = desk.address,
                            onDesk = desk::settings,
                            appearance = appearance,
                            onSelectPreset = onSelectPreset,
                            onSelectDarkMode = onSelectDarkMode,
                            currentLanguageTag = currentLanguageTag,
                            onSelectLanguage = onSelectLanguage,
                            scanSettings = scanSettings,
                            onToggleAiEdge = scanPrefs::setAiEdgeEnabled,
                            onSelectOcrQuality = scanPrefs::setOcrQualityMode,
                            tessManager = tessManager,
                            installedOcrCount = tessManager.installedCodes().size,
                            installedOcrBytes = tessManager.totalInstalledBytes(),
                        )
                    }
                }
            }
        }
    }
}
