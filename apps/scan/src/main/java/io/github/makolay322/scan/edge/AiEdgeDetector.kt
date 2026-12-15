package io.github.makolay322.scan.edge

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * On-device LiteRT document edge detector using the GPL-3.0 FairScan segmentation model
 * (`fairscan-segmentation-model.tflite`, DeepLabV3Plus-MobileNetV2, 256x256 NHWC float32).
 *
 * Any load or inference error is caught and returns null so the caller falls back silently to
 * [QuadDetector].
 */
class AiEdgeDetector(private val context: Context) : Closeable {
    private var interpreter: Interpreter? = null
    @Volatile
    var hasLoadFailed: Boolean = false
        private set
    private var inputWidth = 256
    private var inputHeight = 256
    private var outputWidth = 256
    private var outputHeight = 256
    private var inputBuffer: ByteBuffer? = null
    private var outputBuffer: ByteBuffer? = null
    private var outputFloats: FloatArray? = null
    private var pixelRow: IntArray? = null
    private val lock = Any()

    private fun ensureLoaded(): Interpreter? {
        if (hasLoadFailed) return null
        interpreter?.let { return it }
        return try {
            val mapped = loadModelBuffer(context)
            val opts = Interpreter.Options().apply {
                setNumThreads(2)
            }
            val interp = Interpreter(mapped, opts)
            val inShape = interp.getInputTensor(0).shape() // [1, H, W, 3]
            val outShape = interp.getOutputTensor(0).shape() // [1, H, W, 1]
            if (inShape.size >= 4) {
                inputHeight = inShape[1]
                inputWidth = inShape[2]
            }
            if (outShape.size >= 3) {
                outputHeight = outShape[1]
                outputWidth = outShape[2]
            }
            inputBuffer = ByteBuffer.allocateDirect(4 * inputWidth * inputHeight * 3)
                .order(ByteOrder.nativeOrder())
            outputBuffer = ByteBuffer.allocateDirect(4 * outputWidth * outputHeight)
                .order(ByteOrder.nativeOrder())
            outputFloats = FloatArray(outputWidth * outputHeight)
            pixelRow = IntArray(inputWidth * inputHeight)
            interpreter = interp
            interp
        } catch (_: Throwable) {
            hasLoadFailed = true
            null
        }
    }

    /**
     * Detects document corners on [bitmap]. Returns normalised 8-float quad [TL, TR, BR, BL], or
     * null on any model error or when no plausible document is segmented.
     */
    fun detect(bitmap: Bitmap): FloatArray? = synchronized(lock) {
        val interp = ensureLoaded() ?: return null
        val inBuf = inputBuffer ?: return null
        val outBuf = outputBuffer ?: return null
        val outArr = outputFloats ?: return null
        val px = pixelRow ?: return null
        return try {
            val scaled = if (bitmap.width == inputWidth && bitmap.height == inputHeight) {
                bitmap
            } else {
                Bitmap.createScaledBitmap(bitmap, inputWidth, inputHeight, true)
            }
            try {
                scaled.getPixels(px, 0, inputWidth, 0, 0, inputWidth, inputHeight)
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
            inBuf.rewind()
            for (i in px.indices) {
                val c = px[i]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                inBuf.putFloat((r - MEAN_R) / STD_R)
                inBuf.putFloat((g - MEAN_G) / STD_G)
                inBuf.putFloat((b - MEAN_B) / STD_B)
            }
            inBuf.rewind()
            outBuf.rewind()
            interp.run(inBuf, outBuf)
            outBuf.rewind()
            outBuf.asFloatBuffer().get(outArr)
            MaskToQuad.extractQuad(
                outArr,
                outputWidth,
                outputHeight,
                threshold = 0f,
                frameWidth = bitmap.width,
                frameHeight = bitmap.height,
            )
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Detects document corners directly from CameraX YUV_420_888 planes without allocating an
     * intermediate full-frame ARGB bitmap.
     */
    fun detectYuv(
        yPlane: ByteArray,
        yStride: Int,
        uPlane: ByteArray?,
        vPlane: ByteArray?,
        uvRowStride: Int,
        uvPixelStride: Int,
        width: Int,
        height: Int,
    ): FloatArray? = synchronized(lock) {
        val interp = ensureLoaded() ?: return null
        val inBuf = inputBuffer ?: return null
        val outBuf = outputBuffer ?: return null
        val outArr = outputFloats ?: return null
        return try {
            inBuf.rewind()
            val hasUv = uPlane != null && vPlane != null && uvRowStride > 0 && uvPixelStride > 0
            for (dy in 0 until inputHeight) {
                val sy = (dy * height) / inputHeight
                val yRow = sy * yStride
                val uvRow = (sy / 2) * uvRowStride
                for (dx in 0 until inputWidth) {
                    val sx = (dx * width) / inputWidth
                    val yVal = (yPlane[yRow + sx].toInt() and 0xFF).toFloat()
                    val r: Float
                    val g: Float
                    val b: Float
                    if (hasUv) {
                        val uvIdx = uvRow + (sx / 2) * uvPixelStride
                        val uVal = (uPlane!![uvIdx].toInt() and 0xFF) - 128f
                        val vVal = (vPlane!![uvIdx].toInt() and 0xFF) - 128f
                        r = ((yVal + 1.402f * vVal).coerceIn(0f, 255f)) / 255f
                        g = ((yVal - 0.344136f * uVal - 0.714136f * vVal).coerceIn(0f, 255f)) / 255f
                        b = ((yVal + 1.772f * uVal).coerceIn(0f, 255f)) / 255f
                    } else {
                        val lum = yVal / 255f
                        r = lum
                        g = lum
                        b = lum
                    }
                    inBuf.putFloat((r - MEAN_R) / STD_R)
                    inBuf.putFloat((g - MEAN_G) / STD_G)
                    inBuf.putFloat((b - MEAN_B) / STD_B)
                }
            }
            inBuf.rewind()
            outBuf.rewind()
            interp.run(inBuf, outBuf)
            outBuf.rewind()
            outBuf.asFloatBuffer().get(outArr)
            MaskToQuad.extractQuad(
                outArr,
                outputWidth,
                outputHeight,
                threshold = 0f,
                frameWidth = width,
                frameHeight = height,
            )
        } catch (_: Throwable) {
            null
        }
    }

    override fun close() = synchronized(lock) {
        runCatching { interpreter?.close() }
        interpreter = null
    }

    companion object {
        const val MODEL_ASSET_NAME = "fairscan-segmentation-model.tflite"
        private const val MEAN_R = 0.485f
        private const val MEAN_G = 0.456f
        private const val MEAN_B = 0.406f
        private const val STD_R = 0.229f
        private const val STD_G = 0.224f
        private const val STD_B = 0.225f

        private fun loadModelBuffer(context: Context): MappedByteBuffer {
            context.assets.openFd(MODEL_ASSET_NAME).use { afd ->
                FileInputStream(afd.fileDescriptor).use { fis ->
                    return fis.channel.map(
                        FileChannel.MapMode.READ_ONLY,
                        afd.startOffset,
                        afd.declaredLength,
                    )
                }
            }
        }
    }
}
