package io.github.makolay322.scan.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySegmentedControl
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.scan.R
import io.github.makolay322.scan.data.EditorPage
import io.github.makolay322.scan.edge.AutoCaptureTracker
import io.github.makolay322.scan.edge.EdgeDetectorController
import io.github.makolay322.scan.edge.QuadDetector
import io.github.makolay322.scan.imaging.PageFilter
import io.github.makolay322.scan.imaging.PageImaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.abs

enum class CameraScanMode { DOCUMENT, ID_CARD }

data class CapturedThumb(
    val page: EditorPage,
    val preview: Bitmap?,
)

@Composable
fun CameraScanScreen(
    initialMode: CameraScanMode,
    aiEdgeEnabled: Boolean,
    autoCaptureEnabled: Boolean,
    onToggleAutoCapture: (Boolean) -> Unit,
    autoCropEnabled: Boolean,
    onToggleAutoCrop: (Boolean) -> Unit,
    onOpenGallery: () -> Unit,
    onFinishedPages: (List<EditorPage>) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        permissionDenied = !granted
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

    var mode by remember { mutableStateOf(initialMode) }
    var idStep by remember { mutableIntStateOf(0) } // 0 = front, 1 = back
    var idFrontFile by remember { mutableStateOf<File?>(null) }
    var idFrontQuad by remember { mutableStateOf<FloatArray?>(null) }

    var cameraError by remember { mutableStateOf<String?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var shooting by remember { mutableStateOf(false) }
    var liveQuad by remember { mutableStateOf<FloatArray?>(null) }
    var steadyProgress by remember { mutableFloatStateOf(0f) }

    val captured = remember { mutableStateListOf<CapturedThumb>() }
    val detector = remember(context) { EdgeDetectorController(context) }
    val tracker = remember { AutoCaptureTracker() }
    val analysisExec = remember { Executors.newSingleThreadExecutor() }

    val binding = remember { CameraBinding() }
    // The analyzer is created once, so it must read the current switch values through state.
    val autoCapture by rememberUpdatedState(autoCaptureEnabled)
    val useAiEdge by rememberUpdatedState(aiEdgeEnabled)
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gyro = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = e.values[0]
                val y = e.values[1]
                val z = e.values[2]
                tracker.onGyroMotion(x * x + y * y + z * z, SystemClock.uptimeMillis())
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (gyro != null) {
            sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            if (gyro != null) sm.unregisterListener(listener)
            // The camera is bound to the activity, so leaving this screen has to release it.
            binding.disposed = true
            runCatching { binding.provider?.unbindAll() }
            // Close after a frame that is still being analysed.
            analysisExec.execute { detector.close() }
            analysisExec.shutdown()
        }
    }

    fun triggerCapture() {
        val cap = imageCapture ?: return
        if (shooting) return
        shooting = true
        val hintQuad = liveQuad?.copyOf()
        val cropOn = autoCropEnabled
        view.display?.let { cap.targetRotation = it.rotation }
        tracker.markShotStarted(hintQuad, SystemClock.uptimeMillis())
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)

        val workDir = File(context.cacheDir, "captures").apply { mkdirs() }
        val outFile = File(workDir, "cap_${UUID.randomUUID().toString().take(8)}.jpg")
        val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
        cap.takePicture(
            opts,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    scope.launch {
                        val processed = withContext(Dispatchers.Default) {
                            val bmp = runCatching { PageImaging.decode(outFile, PageImaging.PREVIEW_PIXELS) }.getOrNull()
                            val detected = if (!cropOn) {
                                bmp?.recycle()
                                QuadDetector.full()
                            } else if (bmp != null) {
                                try {
                                    detector.detectStill(aiEdgeEnabled, bmp, hintQuad) ?: QuadDetector.full()
                                } finally {
                                    bmp.recycle()
                                }
                            } else {
                                hintQuad ?: QuadDetector.full()
                            }
                            detected
                        }

                        if (mode == CameraScanMode.ID_CARD) {
                            if (idStep == 0) {
                                idFrontFile = outFile
                                idFrontQuad = processed
                                idStep = 1
                                shooting = false
                            } else {
                                val frontF = idFrontFile
                                val frontQ = idFrontQuad ?: QuadDetector.full()
                                if (frontF != null) {
                                    // A decode/OOM/disk failure must not crash; keep the front so only the back is retaken.
                                    val composedFile = withContext(Dispatchers.Default) {
                                        runCatching { composeIdCard(frontF, frontQ, outFile, processed, workDir) }.getOrNull()
                                    }
                                    shooting = false
                                    if (composedFile == null) {
                                        outFile.delete()
                                        Toast.makeText(context, R.string.cam_id_merge_failed, Toast.LENGTH_SHORT).show()
                                        return@launch
                                    }
                                    onFinishedPages(
                                        listOf(
                                            EditorPage(
                                                sourceFile = composedFile,
                                                quad = QuadDetector.full(),
                                                filter = PageFilter.AUTO,
                                            ),
                                        ),
                                    )
                                } else {
                                    shooting = false
                                }
                            }
                        } else {
                            val page = EditorPage(
                                sourceFile = outFile,
                                quad = processed,
                                filter = PageFilter.AUTO,
                            )
                            val thumb = withContext(Dispatchers.Default) {
                                runCatching {
                                    PageImaging.render(outFile, processed, 0, PageFilter.AUTO, PageImaging.THUMB_PIXELS)
                                }.getOrNull()
                            }
                            captured.add(CapturedThumb(page, thumb))
                            shooting = false
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    outFile.delete()
                    shooting = false
                }
            },
        )
    }

    var prevFrameSample by remember { mutableStateOf<IntArray?>(null) }

    // System back must not leave the app: undo the ID card front, keep shot pages, or close.
    BackHandler {
        when {
            mode == CameraScanMode.ID_CARD && idStep == 1 -> {
                idStep = 0
                idFrontFile = null
                idFrontQuad = null
                tracker.reset()
            }
            captured.isNotEmpty() -> onFinishedPages(captured.map { it.page })
            else -> onClose()
        }
    }

    CameraScanContent(
        hasCameraPermission = hasCameraPermission,
        cameraError = cameraError,
        mode = mode,
        idStep = idStep,
        autoCaptureEnabled = autoCaptureEnabled,
        autoCropEnabled = autoCropEnabled,
        hasFlash = hasFlash,
        torchOn = torchOn,
        liveQuad = liveQuad,
        steadyProgress = steadyProgress,
        capturedThumbs = captured.map { it.preview },
        capturedCount = captured.size,
        shooting = shooting,
        onSelectMode = {
            mode = it
            idStep = 0
            idFrontFile = null
            idFrontQuad = null
            tracker.reset()
        },
        onToggleAutoCapture = {
            onToggleAutoCapture(!autoCaptureEnabled)
            tracker.reset()
        },
        onToggleAutoCrop = { onToggleAutoCrop(!autoCropEnabled) },
        onToggleTorch = {
            val next = !torchOn
            torchOn = next
            boundCamera?.cameraControl?.enableTorch(next)
        },
        onShutter = { triggerCapture() },
        onOpenGallery = onOpenGallery,
        onDone = {
            if (captured.isNotEmpty()) {
                onFinishedPages(captured.map { it.page })
            }
        },
        onClose = onClose,
        onRequestPermission = {
            val activity = context as? Activity
            val blocked = permissionDenied && activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            if (blocked) {
                // Android no longer shows the dialog; only settings can grant it.
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        },
        cameraPreview = {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val pv = PreviewView(ctx).apply {
                        keepScreenOn = true
                        scaleType = PreviewView.ScaleType.FIT_CENTER
                    }
                    val future = ProcessCameraProvider.getInstance(ctx)
                    future.addListener(
                        {
                            if (!binding.disposed) runCatching {
                                val provider = future.get()
                                binding.provider = provider
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = pv.surfaceProvider
                                }
                                val cap = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                analysis.setAnalyzer(analysisExec) { image: ImageProxy ->
                                    try {
                                        val (quad, motion) = analyzeFrame(
                                            image = image,
                                            detector = detector,
                                            useAi = useAiEdge,
                                            prevSample = prevFrameSample,
                                            onNewSample = { prevFrameSample = it },
                                        )
                                        val now = SystemClock.uptimeMillis()
                                        val rotDeg = image.imageInfo.rotationDegrees
                                        val rotated = QuadDetector.rotate(quad, rotDeg)
                                        val uprightW = if (rotDeg % 180 != 0) image.height else image.width
                                        val uprightH = if (rotDeg % 180 != 0) image.width else image.height
                                        val uprightAspect = if (uprightH > 0) uprightW.toFloat() / uprightH.toFloat() else 0f
                                        val res = tracker.onFrame(
                                            rawQuad = rotated,
                                            frameMotion = motion,
                                            autoEnabled = autoCapture && mode == CameraScanMode.DOCUMENT,
                                            shooting = shooting,
                                            nowMs = now,
                                            frameAspect = uprightAspect,
                                        )
                                        pv.post {
                                            // The activity is not recreated on rotation; follow the display.
                                            pv.display?.let { analysis.targetRotation = it.rotation }
                                            liveQuad = res.smoothQuad
                                            steadyProgress = res.steadyProgress
                                            if (res.shouldCapture) {
                                                triggerCapture()
                                            }
                                        }
                                    } finally {
                                        image.close()
                                    }
                                }
                                provider.unbindAll()
                                val cam = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    cap,
                                    analysis,
                                )
                                boundCamera = cam
                                imageCapture = cap
                                hasFlash = cam.cameraInfo.hasFlashUnit()
                                cameraError = null
                            }.onFailure { err ->
                                cameraError = err.message ?: "Camera unavailable"
                            }
                        },
                        ContextCompat.getMainExecutor(ctx),
                    )
                    pv
                },
            )
        },
    )
}

private class CameraBinding {
    var provider: ProcessCameraProvider? = null
    var disposed = false
}

private fun analyzeFrame(
    image: ImageProxy,
    detector: EdgeDetectorController,
    useAi: Boolean,
    prevSample: IntArray?,
    onNewSample: (IntArray) -> Unit,
): Pair<FloatArray?, Float> {
    val planes = image.planes
    if (planes.isEmpty()) return null to 0f
    val yBuf = planes[0].buffer
    val yBytes = ByteArray(yBuf.remaining())
    yBuf.get(yBytes)
    val yStride = planes[0].rowStride
    val w = image.width
    val h = image.height

    // Coarse 8x8 luma grid for frame-to-frame motion estimate
    val sample = IntArray(64)
    var motion = 0f
    var idx = 0
    for (gy in 0 until 8) {
        val py = (gy * h) / 8
        for (gx in 0 until 8) {
            val px = (gx * w) / 8
            val pos = py * yStride + px
            val v = if (pos in yBytes.indices) yBytes[pos].toInt() and 0xFF else 0
            sample[idx] = v
            if (prevSample != null) motion += abs(v - prevSample[idx])
            idx++
        }
    }
    if (prevSample != null) motion /= 64f
    onNewSample(sample)

    var uBytes: ByteArray? = null
    var vBytes: ByteArray? = null
    var uvRowStride = 0
    var uvPixelStride = 0
    if (planes.size >= 3) {
        val ub = planes[1].buffer
        val vb = planes[2].buffer
        uBytes = ByteArray(ub.remaining()).also { ub.get(it) }
        vBytes = ByteArray(vb.remaining()).also { vb.get(it) }
        uvRowStride = planes[1].rowStride
        uvPixelStride = planes[1].pixelStride
    }
    val quad = detector.detectYuv(
        useAi = useAi,
        yPlane = yBytes,
        yStride = yStride,
        uPlane = uBytes,
        vPlane = vBytes,
        uvRowStride = uvRowStride,
        uvPixelStride = uvPixelStride,
        width = w,
        height = h,
    )
    return quad to motion
}

@Composable
fun CameraScanContent(
    hasCameraPermission: Boolean,
    cameraError: String?,
    mode: CameraScanMode,
    idStep: Int,
    autoCaptureEnabled: Boolean,
    autoCropEnabled: Boolean,
    hasFlash: Boolean,
    torchOn: Boolean,
    liveQuad: FloatArray?,
    steadyProgress: Float,
    capturedThumbs: List<Bitmap?>,
    capturedCount: Int,
    shooting: Boolean,
    onSelectMode: (CameraScanMode) -> Unit,
    onToggleAutoCapture: () -> Unit,
    onToggleAutoCrop: () -> Unit,
    onToggleTorch: () -> Unit,
    onShutter: () -> Unit,
    onOpenGallery: () -> Unit,
    onDone: () -> Unit,
    onClose: () -> Unit,
    onRequestPermission: () -> Unit,
    cameraPreview: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top bar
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
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(spec = KolayIcons.Close, contentDescription = stringResource(R.string.action_close), size = 18.dp, tint = k.ink)
            }
            Box(modifier = Modifier.weight(1f)) {
                KolaySegmentedControl(
                    options = listOf(
                        stringResource(R.string.cam_mode_document),
                        stringResource(R.string.cam_mode_id_card),
                    ),
                    selectedIndex = if (mode == CameraScanMode.DOCUMENT) 0 else 1,
                    onSelect = { onSelectMode(if (it == 0) CameraScanMode.DOCUMENT else CameraScanMode.ID_CARD) },
                )
            }
        }

        // Camera stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF141218)),
        ) {
            when {
                !hasCameraPermission -> {
                    Box(Modifier.fillMaxSize().background(k.surface), contentAlignment = Alignment.Center) {
                        KolayEmptyState(
                            icon = KolayIcons.Camera,
                            title = stringResource(R.string.cam_permission_title),
                            message = stringResource(R.string.cam_permission_body),
                            actionLabel = stringResource(R.string.cam_permission_grant),
                            onAction = onRequestPermission,
                        )
                    }
                }
                cameraError != null -> {
                    Box(Modifier.fillMaxSize().background(k.surface), contentAlignment = Alignment.Center) {
                        KolayEmptyState(
                            icon = KolayIcons.Warning,
                            title = stringResource(R.string.cam_error_title),
                            message = cameraError,
                            actionLabel = stringResource(R.string.action_import_gallery),
                            onAction = onOpenGallery,
                        )
                    }
                }
                else -> {
                    cameraPreview()

                    // Live quad + auto-capture steady ring overlay
                    val primaryColor = k.primary
                    val okColor = k.ok
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val q = liveQuad
                        if (q != null && q.size == 8) {
                            val path = Path().apply {
                                moveTo(q[0] * size.width, q[1] * size.height)
                                lineTo(q[2] * size.width, q[3] * size.height)
                                lineTo(q[4] * size.width, q[5] * size.height)
                                lineTo(q[6] * size.width, q[7] * size.height)
                                close()
                            }
                            val strokeColor = if (steadyProgress >= 0.25f) okColor else primaryColor
                            drawPath(path, color = strokeColor.copy(alpha = 0.20f))
                            drawPath(
                                path,
                                color = strokeColor,
                                style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round),
                            )
                            if (steadyProgress > 0.05f) {
                                val cx = ((q[0] + q[2] + q[4] + q[6]) / 4f) * size.width
                                val cy = ((q[1] + q[3] + q[5] + q[7]) / 4f) * size.height
                                val r = 22.dp.toPx()
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.35f),
                                    radius = r,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 4.dp.toPx()),
                                )
                                drawArc(
                                    color = okColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * steadyProgress,
                                    useCenter = false,
                                    topLeft = Offset(cx - r, cy - r),
                                    size = Size(r * 2f, r * 2f),
                                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                        } else if (mode == CameraScanMode.ID_CARD) {
                            // Subtle ID card framing guide (ISO/IEC 7810 ID-1 ratio ~1.586:1)
                            val cardW = size.width * 0.80f
                            val cardH = cardW / 1.586f
                            val left = (size.width - cardW) / 2f
                            val top = (size.height - cardH) / 2f
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.85f),
                                topLeft = Offset(left, top),
                                size = Size(cardW, cardH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
                                style = Stroke(width = 2.5.dp.toPx()),
                            )
                        }
                    }

                    // Auto capture chip (top start)
                    if (mode == CameraScanMode.DOCUMENT) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                                .clip(CircleShape)
                                .background(if (autoCaptureEnabled) k.primary else Color(0xAA000000))
                                .clickable(onClick = onToggleAutoCapture)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = if (autoCaptureEnabled) {
                                    stringResource(R.string.cam_auto_on)
                                } else {
                                    stringResource(R.string.cam_auto_off)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (autoCaptureEnabled) k.onPrimary else Color.White,
                            )
                        }
                    }

                    // Auto crop chip (below auto capture chip)
                    if (mode == CameraScanMode.DOCUMENT) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 12.dp, top = 56.dp)
                                .clip(CircleShape)
                                .background(if (autoCropEnabled) k.primary else Color(0xAA000000))
                                .clickable(onClick = onToggleAutoCrop)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = if (autoCropEnabled) {
                                    stringResource(R.string.cam_crop_on)
                                } else {
                                    stringResource(R.string.cam_crop_off)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (autoCropEnabled) k.onPrimary else Color.White,
                            )
                        }
                    }

                    // Status hint (bottom start)
                    val hintText = when {
                        shooting -> stringResource(R.string.cam_hint_capturing)
                        mode == CameraScanMode.ID_CARD && idStep == 0 -> stringResource(R.string.cam_id_front_hint)
                        mode == CameraScanMode.ID_CARD -> stringResource(R.string.cam_id_back_hint)
                        liveQuad != null && autoCaptureEnabled -> stringResource(R.string.cam_hint_hold_steady)
                        liveQuad != null -> stringResource(R.string.cam_hint_found)
                        else -> stringResource(R.string.cam_hint_searching)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 14.dp, end = 72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xAA000000))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Torch toggle (bottom end)
                    if (hasFlash) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (torchOn) k.primary else Color(0xAA000000))
                                .clickable(onClick = onToggleTorch),
                            contentAlignment = Alignment.Center,
                        ) {
                            KolayIcon(
                                spec = KolayIcons.Flash,
                                contentDescription = stringResource(R.string.cam_torch),
                                size = 20.dp,
                                tint = if (torchOn) k.onPrimary else Color.White,
                            )
                        }
                    }
                }
            }
        }

        // Batch thumbnail strip
        if (capturedCount > 0) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, start = 14.dp, end = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(capturedThumbs) { idx, bmp ->
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 58.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(k.surface2)
                            .border(1.dp, k.line, RoundedCornerShape(10.dp))
                            .clickable(onClick = onDone),
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xAA000000))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }

        // Footer controls: gallery | shutter | Done (N)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(k.surface)
                    .border(1.dp, k.line, CircleShape)
                    .clickable(onClick = onOpenGallery),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(spec = KolayIcons.Gallery, contentDescription = stringResource(R.string.action_import_gallery), size = 22.dp, tint = k.ink)
            }

            // Shutter button (ring + filled disc)
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .border(4.dp, k.primary, CircleShape)
                    .clickable(enabled = hasCameraPermission && cameraError == null && !shooting, onClick = onShutter)
                    .padding(7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(if (shooting) k.primarySoft else k.primary),
                )
            }

            KolayPrimaryButton(
                text = if (capturedCount > 0) {
                    stringResource(R.string.cam_done_count, capturedCount)
                } else {
                    stringResource(R.string.action_done)
                },
                enabled = capturedCount > 0,
                onClick = onDone,
                modifier = Modifier.defaultMinSize(minWidth = 88.dp),
            )
        }
    }
}

/** Renders both ID card sides onto one A4 page; every bitmap is recycled even when a step fails. */
private fun composeIdCard(front: File, frontQuad: FloatArray, back: File, backQuad: FloatArray, workDir: File): File {
    val fb = PageImaging.render(front, frontQuad, 0, PageFilter.ORIGINAL, 2_000_000L)
    val page = try {
        val bb = PageImaging.render(back, backQuad, 0, PageFilter.ORIGINAL, 2_000_000L)
        try {
            PageImaging.composeIdCardA4(fb, bb)
        } finally {
            bb.recycle()
        }
    } finally {
        fb.recycle()
    }
    val merged = File(workDir, "id_${UUID.randomUUID().toString().take(8)}.jpg")
    try {
        FileOutputStream(merged).use { fos ->
            check(page.compress(Bitmap.CompressFormat.JPEG, 92, fos)) { "JPEG encode failed" }
        }
    } catch (e: Throwable) {
        merged.delete()
        throw e
    } finally {
        page.recycle()
    }
    return merged
}
