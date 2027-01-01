package io.github.makolay322.qr.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.qr.R
import io.github.makolay322.qr.domain.QrDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max

private const val RESCAN_DELAY_MS = 1_500L

@Composable
fun ScanScreen(
    scanningPaused: Boolean,
    onCodeScanned: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionRequested = true
        hasCameraPermission = granted
    }

    // Picks up a permission granted in system settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionRequested = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val noQrInImageText = stringResource(R.string.scan_gallery_not_found)
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) { decodeImageUri(context, uri) }
                if (decoded != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCodeScanned(decoded)
                } else {
                    Toast.makeText(context, noQrInImageText, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var minZoom by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(5f) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    // The code is usually still in view when the result closes; wait before reading again.
    var cooling by remember { mutableStateOf(false) }
    LaunchedEffect(scanningPaused) {
        if (scanningPaused) {
            cooling = true
            if (torchOn) {
                camera?.cameraControl?.enableTorch(false)
                torchOn = false
            }
        } else if (cooling) {
            delay(RESCAN_DELAY_MS)
            cooling = false
        }
    }

    ScanScreenContent(
        hasCameraPermission = hasCameraPermission,
        permissionRequested = permissionRequested,
        cameraError = cameraError,
        hasFlash = hasFlash,
        torchOn = torchOn,
        zoomRatio = zoomRatio,
        minZoom = minZoom,
        maxZoom = maxZoom,
        onToggleTorch = {
            val next = !torchOn
            torchOn = next
            camera?.cameraControl?.enableTorch(next)
        },
        onZoomChange = { next ->
            val clamped = next.coerceIn(minZoom, maxZoom)
            zoomRatio = clamped
            camera?.cameraControl?.setZoomRatio(clamped)
        },
        onOpenGallery = {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onRequestPermission = {
            if (!permissionRequested) {
                permissionRequested = true
                permissionLauncher.launch(Manifest.permission.CAMERA)
            } else {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
                context.startActivity(intent)
            }
        },
        onRetryCamera = { cameraError = null },
        cameraPreview = {
            CameraXPreview(
                scanningPaused = scanningPaused || cooling,
                onCameraReady = { cam ->
                    camera = cam
                    hasFlash = cam.cameraInfo.hasFlashUnit()
                    val zs = cam.cameraInfo.zoomState.value
                    minZoom = zs?.minZoomRatio ?: 1f
                    maxZoom = max(zs?.maxZoomRatio ?: 4f, minZoom + 0.5f)
                    zoomRatio = zs?.zoomRatio ?: 1f
                },
                onError = { msg -> cameraError = msg },
                onCode = { code ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCodeScanned(code)
                },
            )
        },
        modifier = modifier,
    )
}

@Composable
fun ScanScreenContent(
    hasCameraPermission: Boolean,
    permissionRequested: Boolean,
    cameraError: String?,
    hasFlash: Boolean,
    torchOn: Boolean,
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    onToggleTorch: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onOpenGallery: () -> Unit,
    onRequestPermission: () -> Unit,
    onRetryCamera: () -> Unit,
    cameraPreview: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    val currentZoom by rememberUpdatedState(zoomRatio)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.scan_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = k.ink,
                )
                Text(
                    text = stringResource(R.string.scan_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = k.ink3,
                )
            }
        }

        if (!hasCameraPermission) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(k.surface)
                    .border(1.dp, k.line, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    KolayEmptyState(
                        icon = KolayIcons.Camera,
                        title = stringResource(R.string.scan_permission_title),
                        message = stringResource(R.string.scan_permission_body),
                        actionLabel = stringResource(
                            if (permissionRequested) R.string.scan_permission_settings else R.string.scan_permission_grant,
                        ),
                        onAction = onRequestPermission,
                    )
                    KolayTonalButton(
                        text = stringResource(R.string.scan_from_gallery),
                        icon = KolayIcons.Gallery,
                        onClick = onOpenGallery,
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        } else if (cameraError != null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(k.surface)
                    .border(1.dp, k.line, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    KolayEmptyState(
                        icon = KolayIcons.Warning,
                        title = stringResource(R.string.scan_camera_error_title),
                        message = cameraError,
                        actionLabel = stringResource(R.string.scan_retry),
                        onAction = onRetryCamera,
                    )
                    KolayTonalButton(
                        text = stringResource(R.string.scan_from_gallery),
                        icon = KolayIcons.Gallery,
                        onClick = onOpenGallery,
                    )
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF141118),
                border = BorderStroke(1.dp, k.line),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(minZoom, maxZoom) {
                            detectTransformGestures { _, _, gestureZoom, _ ->
                                if (gestureZoom != 1f) {
                                    onZoomChange(currentZoom * gestureZoom)
                                }
                            }
                        },
                ) {
                    cameraPreview()
                    ViewfinderOverlay(modifier = Modifier.fillMaxSize())

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CameraOverlayButton(
                            modifier = Modifier.weight(1f, fill = false),
                            icon = KolayIcons.Gallery,
                            label = stringResource(R.string.scan_gallery_short),
                            active = false,
                            onClick = onOpenGallery,
                        )
                        if (hasFlash) {
                            CameraOverlayButton(
                                modifier = Modifier.weight(1f, fill = false),
                                icon = KolayIcons.Flash,
                                label = stringResource(R.string.scan_torch),
                                active = torchOn,
                                onClick = onToggleTorch,
                            )
                        }
                    }
                }
            }

            // Zoom slider card (flat, high-contrast, tabular zoom readout)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(k.surface)
                    .border(1.dp, k.line, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.scan_zoom_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = k.ink2,
                )
                Slider(
                    value = zoomRatio.coerceIn(minZoom, maxZoom),
                    onValueChange = onZoomChange,
                    valueRange = minZoom..maxZoom,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = k.primary,
                        activeTrackColor = k.primary,
                        inactiveTrackColor = k.surface2,
                    ),
                )
                Text(
                    text = String.format(Locale.US, "%.1f×", zoomRatio),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = k.ink,
                )
            }
        }
    }
}

@Composable
private fun CameraOverlayButton(
    modifier: Modifier,
    icon: io.github.makolay322.core.ui.icons.KolayIconSpec,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    val bg = if (active) k.primary else Color(0xCC1F1824)
    val fg = if (active) k.onPrimary else Color(0xFFF3EDF5)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KolayIcon(spec = icon, contentDescription = null, size = 24.dp, tint = fg)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
        )
    }
}

@Composable
private fun ViewfinderOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val side = minOf(size.width, size.height) * 0.64f
        val arm = side * 0.18f
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f
        val right = left + side
        val bottom = top + side
        val stroke = 4.dp.toPx()
        val color = Color.White

        // Four crisp corner brackets
        drawLine(color, Offset(left, top + arm), Offset(left, top), stroke, StrokeCap.Square)
        drawLine(color, Offset(left, top), Offset(left + arm, top), stroke, StrokeCap.Square)

        drawLine(color, Offset(right - arm, top), Offset(right, top), stroke, StrokeCap.Square)
        drawLine(color, Offset(right, top), Offset(right, top + arm), stroke, StrokeCap.Square)

        drawLine(color, Offset(right, bottom - arm), Offset(right, bottom), stroke, StrokeCap.Square)
        drawLine(color, Offset(right, bottom), Offset(right - arm, bottom), stroke, StrokeCap.Square)

        drawLine(color, Offset(left + arm, bottom), Offset(left, bottom), stroke, StrokeCap.Square)
        drawLine(color, Offset(left, bottom), Offset(left, bottom - arm), stroke, StrokeCap.Square)
    }
}

@Composable
private fun CameraXPreview(
    scanningPaused: Boolean,
    onCameraReady: (Camera) -> Unit,
    onError: (String) -> Unit,
    onCode: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pausedRef by rememberUpdatedState(scanningPaused)
    val onCodeRef by rememberUpdatedState(onCode)
    val onErrorRef by rememberUpdatedState(onError)
    val onCameraReadyRef by rememberUpdatedState(onCameraReady)
    val errCameraUnavailable = stringResource(R.string.scan_camera_unavailable)

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val decoder = QrDecoder()
        var provider: ProcessCameraProvider? = null
        var disposed = false

        cameraProviderFuture.addListener({
            // The screen may be gone already; binding now would leave the camera on.
            if (disposed) return@addListener
            try {
                provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                // The 640x480 default leaves under 2 px per module on dense (long text) codes.
                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1920, 1080),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { image ->
                    try {
                        if (!pausedRef) {
                            val decoded = decoder.decodeFrame(image)
                            if (!decoded.isNullOrEmpty()) {
                                mainExecutor.execute { onCodeRef(decoded) }
                            }
                        }
                    } catch (_: Exception) {
                        // Bad frame must never end scanning
                    } finally {
                        image.close()
                    }
                }
                provider?.unbindAll()
                val cam = provider?.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
                if (cam != null) {
                    onCameraReadyRef(cam)
                } else {
                    onErrorRef(errCameraUnavailable)
                }
            } catch (_: Exception) {
                onErrorRef(errCameraUnavailable)
            }
        }, mainExecutor)

        onDispose {
            disposed = true
            runCatching { provider?.unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize(),
    )
}

private fun decodeImageUri(context: Context, uri: Uri): String? {
    return try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > 2500) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        try {
            QrDecoder().decodeBitmap(bmp)
        } finally {
            bmp.recycle()
        }
    } catch (_: Exception) {
        null
    }
}
