package io.github.makolay322.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.makolay322.core.ui.components.KolayBottomBar
import io.github.makolay322.core.ui.components.KolayNavItem
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.scan.data.EditorPage
import io.github.makolay322.scan.data.SavedDocument
import io.github.makolay322.scan.data.SavedPageMeta
import io.github.makolay322.scan.data.ScanSettingsState
import io.github.makolay322.scan.imaging.PageFilter
import io.github.makolay322.scan.pdf.PdfEditorEngine
import io.github.makolay322.scan.ui.CameraScanContent
import io.github.makolay322.scan.ui.CameraScanMode
import io.github.makolay322.scan.ui.DocumentsScreen
import io.github.makolay322.scan.ui.EditorTool
import io.github.makolay322.scan.ui.PageEditorContent
import io.github.makolay322.scan.ui.PdfToolPageItem
import io.github.makolay322.scan.ui.PdfToolsContent
import io.github.makolay322.scan.ui.ScanSettingsScreen
import io.github.makolay322.scan.ui.ScanTab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class ScanScreenshotTest {

    // ui-test-manifest is debug-only. Register the host in Robolectric for release tests too.
    init {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(app.packageManager)
            .addActivityIfNotPresent(android.content.ComponentName(app, ComponentActivity::class.java))
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shotFile(name: String): File {
        val dir = File(System.getProperty("kolay.shots.dir") ?: "build/outputs/roborazzi")
        dir.mkdirs()
        return File(dir, "$name.png")
    }

    private fun samplePageBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(360, 480, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(Color.rgb(248, 247, 244))
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(35, 25, 42); strokeWidth = 10f }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(120, 115, 130); strokeWidth = 5f }
        cv.drawLine(40f, 60f, 220f, 60f, title)
        for (i in 0 until 10) {
            val y = 110f + i * 32f
            cv.drawLine(40f, y, if (i % 3 == 2) 250f else 320f, y, line)
        }
        return bmp
    }

    private fun capture(
        name: String,
        dark: Boolean,
        rtl: Boolean = false,
        selectedTab: ScanTab? = null,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            val dir = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                KolayTheme(
                    preset = ThemePreset.SYSTEM,
                    darkMode = if (dark) DarkModeChoice.DARK else DarkModeChoice.LIGHT,
                ) {
                    if (selectedTab != null) {
                        val navItems = listOf(
                            KolayNavItem(ScanTab.DOCUMENTS.id, stringResource(R.string.nav_documents), KolayIcons.Document),
                            KolayNavItem(ScanTab.PDF_TOOLS.id, stringResource(R.string.nav_pdf_tools), KolayIcons.PdfMerge),
                            KolayNavItem(ScanTab.SETTINGS.id, stringResource(R.string.nav_settings), KolayIcons.Settings),
                        )
                        Scaffold(
                            containerColor = KolayThemeTokens.colors.bg,
                            bottomBar = {
                                KolayBottomBar(items = navItems, selectedId = selectedTab.id, onSelect = {})
                            },
                        ) { pad ->
                            Box(Modifier.fillMaxSize().padding(pad)) {
                                content()
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize().background(KolayThemeTokens.colors.bg)) {
                            content()
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            file = shotFile(name),
            roborazziOptions = RoborazziOptions(
                recordOptions = RoborazziOptions.RecordOptions(resizeScale = 1.0),
            ),
        )
    }

    @Test
    fun documentsLight() {
        var idMode: Boolean? = null
        renderDocs("docs_light", dark = false, onStartScan = { idMode = it })
        val activity = composeRule.activity
        val idCard = activity.getString(R.string.action_id_card)
        composeRule.onNodeWithText(idCard).assertDoesNotExist()
        composeRule.onNodeWithText(activity.getString(R.string.scan_document)).performClick()
        org.junit.Assert.assertEquals(false, idMode)
        composeRule.onNodeWithContentDescription(activity.getString(R.string.docs_actions)).performClick()
        composeRule.onNodeWithText(idCard).assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(true, idMode)
    }

    @Test
    fun documentsDark() = renderDocs("docs_dark", dark = true)

    @Test
    @Config(sdk = [34], qualifiers = "ar-ldrtl-w360dp-h780dp-xhdpi")
    fun documentsArabicRtl() = renderDocs("docs_ar_rtl", dark = false, rtl = true)

    private fun renderDocs(name: String, dark: Boolean, rtl: Boolean = false, onStartScan: (Boolean) -> Unit = {}) {
        val docs = listOf(
            SavedDocument(
                id = "1",
                title = "Lease Agreement 2026",
                createdAtMs = 1733840000000L,
                updatedAtMs = 1733840000000L,
                pages = listOf(
                    SavedPageMeta("p1", "p1.jpg", listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f), ocrText = "Monthly rent"),
                    SavedPageMeta("p2", "p2.jpg", listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)),
                ),
            ),
            SavedDocument(
                id = "2",
                title = "Receipt_20261211",
                createdAtMs = 1733753600000L,
                updatedAtMs = 1733753600000L,
                pages = listOf(
                    SavedPageMeta("p3", "p3.jpg", listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)),
                ),
            ),
        )
        capture(name, dark = dark, rtl = rtl, selectedTab = ScanTab.DOCUMENTS) {
            DocumentsScreen(
                documents = docs,
                thumbProvider = { null },
                onStartScan = onStartScan,
                onImportGallery = {},
                onOpenWifiScanner = {},
                onOpenDocument = {},
                onRenameDocument = { _, _ -> },
                onDeleteDocument = {},
            )
        }
    }

    @Test
    fun cameraLight() = renderCamera("camera_light", dark = false)

    @Test
    fun cameraDark() = renderCamera("camera_dark", dark = true)

    private fun renderCamera(name: String, dark: Boolean) {
        val sampleThumb = samplePageBitmap()
        capture(name, dark = dark) {
            CameraScanContent(
                hasCameraPermission = true,
                cameraError = null,
                mode = CameraScanMode.DOCUMENT,
                idStep = 0,
                autoCaptureEnabled = true,
                autoCropEnabled = true,
                hasFlash = true,
                torchOn = false,
                liveQuad = floatArrayOf(0.14f, 0.16f, 0.86f, 0.19f, 0.82f, 0.84f, 0.16f, 0.81f),
                steadyProgress = 0.65f,
                capturedThumbs = listOf(sampleThumb, sampleThumb),
                capturedCount = 2,
                shooting = false,
                onSelectMode = {},
                onToggleAutoCapture = {},
                onToggleAutoCrop = {},
                onToggleTorch = {},
                onShutter = {},
                onOpenGallery = {},
                onDone = {},
                onClose = {},
                onRequestPermission = {},
                cameraPreview = {
                    Box(Modifier.fillMaxSize().background(ComposeColor(0xFF2B2420)))
                },
            )
        }
    }

    @Test
    fun editorLight() = renderEditor("editor_light", dark = false)

    @Test
    fun editorDark() = renderEditor("editor_dark", dark = true)

    private fun renderEditor(name: String, dark: Boolean) {
        val sample = samplePageBitmap()
        val pages = listOf(
            EditorPage(id = "1", sourceFile = File("a.jpg"), filter = PageFilter.AUTO),
            EditorPage(id = "2", sourceFile = File("b.jpg"), filter = PageFilter.SHADOW),
        )
        capture(name, dark = dark) {
            PageEditorContent(
                title = "Scan_20261211",
                pages = pages,
                selectedIndex = 0,
                activeTool = EditorTool.FILTER,
                previewBitmap = sample,
                rawCropBitmap = sample,
                ocrRunning = false,
                ocrProgressText = "",
                onBack = {},
                onTapTitle = {},
                onSelectPage = {},
                onMovePageLeft = {},
                onMovePageRight = {},
                onDeletePage = {},
                onAddCamera = {},
                onAddGallery = {},
                onSelectTool = {},
                onQuadChange = {},
                onResetQuadFull = {},
                onAutoDetectQuad = {},
                onRotate = {},
                onSelectFilter = {},
                onApplyFilterToAll = {},
                onTapOcr = {},
                onTapExport = {},
            )
        }
    }

    @Test
    fun pdfToolsLight() = renderPdfTools("pdftools_light", dark = false)

    @Test
    fun pdfToolsDark() = renderPdfTools("pdftools_dark", dark = true)

    private fun renderPdfTools(name: String, dark: Boolean) {
        val sample = samplePageBitmap()
        val items = listOf(
            PdfToolPageItem("1", "contract.pdf · 1", PdfEditorEngine.PageRef.PdfPageRef(File("c.pdf"), 0), selected = true, thumb = sample),
            PdfToolPageItem("2", "contract.pdf · 2", PdfEditorEngine.PageRef.PdfPageRef(File("c.pdf"), 1), selected = false, thumb = sample),
            PdfToolPageItem("3", "annex_photo.jpg", PdfEditorEngine.PageRef.ImagePageRef(File("p.jpg"), 90), selected = true, thumb = sample),
        )
        capture(name, dark = dark, selectedTab = ScanTab.PDF_TOOLS) {
            PdfToolsContent(
                pages = items,
                busy = false,
                errorMsg = null,
                onAddPdfs = {},
                onAddImages = {},
                onToggleSelect = {},
                onRotate = {},
                onMoveUp = {},
                onMoveDown = {},
                onDelete = {},
                onClearAll = {},
                onSavePdf = {},
                onSharePdf = {},
            )
        }
    }

    @Test
    fun settingsLight() = renderSettings("settings_light", dark = false)

    @Test
    fun settingsDark() = renderSettings("settings_dark", dark = true)

    @Test
    @Config(sdk = [34], qualifiers = "ar-ldrtl-w360dp-h780dp-xhdpi")
    fun settingsArabicRtl() = renderSettings("settings_ar_rtl", dark = false, rtl = true)

    private fun renderSettings(name: String, dark: Boolean, rtl: Boolean = false) {
        capture(name, dark = dark, rtl = rtl, selectedTab = ScanTab.SETTINGS) {
            ScanSettingsScreen(
                appearance = AppearanceSettings(
                    preset = ThemePreset.SYSTEM,
                    darkMode = if (dark) DarkModeChoice.DARK else DarkModeChoice.LIGHT,
                ),
                onSelectPreset = {},
                onSelectDarkMode = {},
                currentLanguageTag = if (rtl) "ar" else "en",
                onSelectLanguage = {},
                scanSettings = ScanSettingsState(
                    aiEdgeEnabled = true,
                    isWeakDevice = false,
                    autoCaptureEnabled = true,
                    autoCropEnabled = true,
                ),
                onToggleAiEdge = {},
                tessManager = null,
                installedOcrCount = 2,
                installedOcrBytes = 8_663_642L,
            )
        }
    }
}
