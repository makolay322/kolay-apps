package io.github.makolay322.scan.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySectionTitle
import io.github.makolay322.core.ui.components.KolaySegmentedControl
import io.github.makolay322.core.ui.components.KolaySheetContent
import io.github.makolay322.core.ui.components.KolayStatusTag
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.scan.R
import io.github.makolay322.scan.data.EditorPage
import io.github.makolay322.scan.edge.QuadDetector
import io.github.makolay322.scan.imaging.PageFilter
import io.github.makolay322.scan.netscan.EsclClient
import io.github.makolay322.scan.netscan.EsclProtocol
import io.github.makolay322.scan.netscan.LanAddress
import io.github.makolay322.scan.netscan.NetScanStore
import io.github.makolay322.scan.netscan.ScannerDevice
import io.github.makolay322.scan.netscan.ScannerDiscovery
import io.github.makolay322.scan.netscan.TofuTrustManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@Composable
fun NetScanScreen(
    onPagesScanned: (List<EditorPage>) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val k = KolayThemeTokens.colors

    val discovery = remember(context) { ScannerDiscovery(context) }
    val store = remember(context) { NetScanStore(context) }
    val discovered by discovery.devices.collectAsState()
    var manualDevices by remember { mutableStateOf(store.manualHosts()) }
    var manualInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var activeClient by remember { mutableStateOf<EsclClient?>(null) }
    var activeCaps by remember { mutableStateOf<EsclProtocol.Capabilities?>(null) }
    var connecting by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var scannedCount by remember { mutableIntStateOf(0) }
    var trustWarning by remember { mutableStateOf<Pair<ScannerDevice, EsclClient.TrustProblemException>?>(null) }

    // Scan options
    var sourceIndex by remember { mutableIntStateOf(0) } // 0=Platen, 1=ADF, 2=ADF Duplex
    var colorIndex by remember { mutableIntStateOf(0) } // 0=Color, 1=Gray
    var dpiIndex by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        discovery.start()
        onDispose {
            discovery.stop()
            activeClient?.cancel()
        }
    }

    BackHandler {
        when {
            scanning -> activeClient?.cancel()
            activeClient != null -> {
                activeClient = null
                activeCaps = null
            }
            else -> onClose()
        }
    }

    fun connectDevice(device: ScannerDevice) {
        scope.launch {
            connecting = true
            errorMsg = null
            activeClient?.cancel()
            val client = EsclClient(device, store)
            val res = withContext(Dispatchers.IO) {
                runCatching { client.connect() }
            }
            connecting = false
            res.onSuccess { caps ->
                activeClient = client
                activeCaps = caps
                sourceIndex = if (caps.platen != null) 0 else if (caps.adf != null) 1 else 0
                colorIndex = 0
                dpiIndex = 0
            }.onFailure { err ->
                when (err) {
                    is EsclClient.TrustProblemException -> trustWarning = device to err
                    is LanAddress.NotLanException -> errorMsg = context.getString(R.string.netscan_not_lan)
                    else -> errorMsg = err.message ?: context.getString(R.string.netscan_connect_failed)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(k.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(k.surface2)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(spec = KolayIcons.Back, contentDescription = stringResource(R.string.action_back), size = 18.dp, tint = k.ink)
            }
            Text(
                text = stringResource(R.string.netscan_title),
                style = MaterialTheme.typography.headlineSmall,
                color = k.ink,
                modifier = Modifier.weight(1f),
            )
        }

        val caps = activeCaps
        val client = activeClient
        if (caps != null && client != null) {
            // Connected scanner controls
            KolayCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = caps.model.ifBlank { client.device.name },
                            style = MaterialTheme.typography.titleMedium,
                            color = k.ink,
                        )
                        Text(
                            text = client.device.host,
                            style = MaterialTheme.typography.bodySmall,
                            color = k.ink3,
                        )
                    }
                    KolayStatusTag(
                        icon = if (client.isSecure()) KolayIcons.Lock else KolayIcons.Wifi,
                        text = if (client.isSecure()) "HTTPS" else "LAN HTTP",
                        color = if (client.isSecure()) k.ok else k.warn,
                    )
                }

                Spacer(Modifier.height(14.dp))

                val sources = buildList {
                    if (caps.platen != null) add(Triple(stringResource(R.string.netscan_source_flatbed), caps.platen!!, Pair(false, false)))
                    if (caps.adf != null) add(Triple(stringResource(R.string.netscan_source_adf), caps.adf!!, Pair(true, false)))
                    caps.duplexInput()?.let {
                        add(Triple(stringResource(R.string.netscan_source_duplex), it, Pair(true, true)))
                    }
                }.ifEmpty {
                    listOf(Triple(stringResource(R.string.netscan_source_flatbed), EsclProtocol.InputCaps(), Pair(false, false)))
                }
                val safeSrc = sourceIndex.coerceIn(0, sources.lastIndex)
                val selectedInput = sources[safeSrc].second
                val (isFeeder, isDuplex) = sources[safeSrc].third

                if (sources.size > 1) {
                    Text(stringResource(R.string.netscan_source_label), style = MaterialTheme.typography.labelMedium, color = k.ink2)
                    Spacer(Modifier.height(6.dp))
                    KolaySegmentedControl(
                        options = sources.map { it.first },
                        selectedIndex = safeSrc,
                        onSelect = { sourceIndex = it },
                    )
                    Spacer(Modifier.height(12.dp))
                }

                Text(stringResource(R.string.netscan_color_label), style = MaterialTheme.typography.labelMedium, color = k.ink2)
                Spacer(Modifier.height(6.dp))
                KolaySegmentedControl(
                    options = listOf(stringResource(R.string.netscan_color), stringResource(R.string.netscan_gray)),
                    selectedIndex = colorIndex,
                    onSelect = { colorIndex = it },
                )
                Spacer(Modifier.height(12.dp))

                val dpis = remember(selectedInput) { selectedInput.supportedDpis() }
                val safeDpi = dpiIndex.coerceIn(0, dpis.lastIndex)
                Text("DPI", style = MaterialTheme.typography.labelMedium, color = k.ink2)
                Spacer(Modifier.height(6.dp))
                KolaySegmentedControl(
                    options = dpis.map { "$it" },
                    selectedIndex = safeDpi,
                    onSelect = { dpiIndex = it },
                )
                Spacer(Modifier.height(16.dp))

                if (scanning) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = k.primary, strokeWidth = 2.5.dp)
                        Text(
                            text = stringResource(R.string.netscan_scanning_progress, scannedCount),
                            style = MaterialTheme.typography.bodyLarge,
                            color = k.ink,
                            modifier = Modifier.weight(1f),
                        )
                        KolayTonalButton(
                            text = stringResource(R.string.action_cancel),
                            onClick = { client.cancel() },
                        )
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KolayTonalButton(
                            text = stringResource(R.string.netscan_change_scanner),
                            onClick = {
                                activeClient = null
                                activeCaps = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        KolayPrimaryButton(
                            text = stringResource(R.string.action_scan),
                            icon = KolayIcons.Scanner,
                            onClick = {
                                scope.launch {
                                    scanning = true
                                    scannedCount = 0
                                    errorMsg = null
                                    val colorMode = if (colorIndex == 0) EsclProtocol.COLOR_RGB else EsclProtocol.COLOR_GRAY
                                    val xml = EsclProtocol.buildScanSettings(
                                        caps = caps,
                                        input = selectedInput,
                                        feeder = isFeeder,
                                        duplex = isDuplex,
                                        colorMode = colorMode,
                                        dpi = dpis[safeDpi],
                                    )
                                    val workDir = File(context.cacheDir, "netscan").apply { mkdirs() }
                                    val resultPages = mutableListOf<EditorPage>()
                                    val scanRes = withContext(Dispatchers.IO) {
                                        runCatching {
                                            client.scan(
                                                xml,
                                                isFeeder,
                                                object : EsclClient.PageSink {
                                                    override fun createFile(): File =
                                                        File(workDir, "ns_${UUID.randomUUID().toString().take(8)}.bin")

                                                    override fun onDocument(file: File, contentType: String?) {
                                                        val isPdf = contentType?.lowercase()?.contains("pdf") == true
                                                        if (isPdf) {
                                                            // Rasterise PDF pages from scanner into JPEG page files
                                                            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                                                            pfd.use { fd ->
                                                                PdfRenderer(fd).use { r ->
                                                                    for (i in 0 until r.pageCount) {
                                                                        r.openPage(i).use { pg ->
                                                                            val bmp = Bitmap.createBitmap(pg.width * 2, pg.height * 2, Bitmap.Config.ARGB_8888)
                                                                            bmp.eraseColor(Color.WHITE)
                                                                            pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                                                            val jpg = File(workDir, "ns_pdf_${UUID.randomUUID().toString().take(8)}.jpg")
                                                                            try {
                                                                                FileOutputStream(jpg).use { os ->
                                                                                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, os)
                                                                                }
                                                                            } finally {
                                                                                bmp.recycle()
                                                                            }
                                                                            resultPages.add(EditorPage(sourceFile = jpg, quad = QuadDetector.full(), filter = PageFilter.ORIGINAL))
                                                                            scannedCount = resultPages.size
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            file.delete()
                                                        } else {
                                                            val jpg = File(workDir, "ns_${UUID.randomUUID().toString().take(8)}.jpg")
                                                            file.renameTo(jpg)
                                                            resultPages.add(EditorPage(sourceFile = jpg, quad = QuadDetector.full(), filter = PageFilter.ORIGINAL))
                                                            scannedCount = resultPages.size
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                    scanning = false
                                    scanRes.onSuccess {
                                        if (resultPages.isNotEmpty()) {
                                            onPagesScanned(resultPages)
                                        } else {
                                            errorMsg = context.getString(R.string.netscan_no_pages)
                                        }
                                    }.onFailure { err ->
                                        errorMsg = err.message ?: context.getString(R.string.netscan_scan_failed)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else {
            // Discovery + manual entry
            KolayCard {
                KolayTextField(
                    value = manualInput,
                    onValueChange = { manualInput = it },
                    label = stringResource(R.string.netscan_manual_label),
                    placeholder = "192.168.1.20",
                )
                Spacer(Modifier.height(10.dp))
                KolayPrimaryButton(
                    text = stringResource(R.string.netscan_connect),
                    enabled = manualInput.isNotBlank() && !connecting,
                    onClick = {
                        val parsed = ScannerDevice.parseManual(manualInput)
                        if (parsed == null) {
                            errorMsg = context.getString(R.string.netscan_invalid_address)
                        } else {
                            store.addManualHost(parsed)
                            manualDevices = store.manualHosts()
                            connectDevice(parsed)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (connecting) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = k.primary, strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text(stringResource(R.string.netscan_connecting), style = MaterialTheme.typography.bodyMedium, color = k.ink2)
                }
            }

            KolaySectionTitle(stringResource(R.string.netscan_discovered_section))
            if (discovered.isEmpty()) {
                Text(
                    text = stringResource(R.string.netscan_searching),
                    style = MaterialTheme.typography.bodyMedium,
                    color = k.ink3,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else {
                discovered.forEach { dev ->
                    KolayListRow(
                        title = dev.name,
                        subtitle = dev.host,
                        leadingIcon = KolayIcons.Scanner,
                        leadingAccent = true,
                        onClick = { connectDevice(dev) },
                    )
                }
            }

            if (manualDevices.isNotEmpty()) {
                KolaySectionTitle(stringResource(R.string.netscan_saved_section))
                manualDevices.forEach { dev ->
                    KolayListRow(
                        title = dev.name,
                        subtitle = dev.spec(),
                        leadingIcon = KolayIcons.Wifi,
                        onClick = { connectDevice(dev) },
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        store.removeManualHost(dev)
                                        manualDevices = store.manualHosts()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                KolayIcon(spec = KolayIcons.Delete, contentDescription = stringResource(R.string.action_delete), size = 16.dp, tint = k.danger)
                            }
                        },
                    )
                }
            }
        }

        if (errorMsg != null) {
            KolayCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KolayIcon(spec = KolayIcons.Warning, contentDescription = null, size = 20.dp, tint = k.danger)
                    Text(errorMsg!!, style = MaterialTheme.typography.bodyMedium, color = k.danger, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    val trust = trustWarning
    if (trust != null) {
        val (device, err) = trust
        val fpText = err.seenFingerprint?.let { TofuTrustManager.pretty(it) } ?: "—"
        KolayBottomSheet(onDismiss = { trustWarning = null }) {
            KolaySheetContent(
                title = stringResource(R.string.netscan_trust_title),
                body = if (err.mismatch) {
                    stringResource(R.string.netscan_trust_changed, device.name, fpText)
                } else {
                    stringResource(R.string.netscan_trust_https_missing, device.name)
                },
                confirmLabel = stringResource(R.string.netscan_trust_reset),
                dismissLabel = stringResource(R.string.action_cancel),
                destructive = true,
                icon = KolayIcons.Lock,
                onConfirm = {
                    store.clear(device.key)
                    trustWarning = null
                    connectDevice(device)
                },
                onDismiss = { trustWarning = null },
            )
        }
    }
}
