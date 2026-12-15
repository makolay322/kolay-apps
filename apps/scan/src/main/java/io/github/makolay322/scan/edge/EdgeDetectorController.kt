package io.github.makolay322.scan.edge

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import java.io.Closeable

/**
 * Hardware capability check and unified edge-detection entry point:
 * - When AI edge detection is enabled, tries [AiEdgeDetector] (LiteRT FairScan model) first and
 *   silently falls back to classic [QuadDetector] if model loading, inference, or quad validation fails.
 * - Defaults to OFF on weak devices (isLowRamDevice or total RAM <= 4 GB), otherwise ON.
 */
object DeviceEdgeCapability {
    private const val FOUR_GIB_BYTES = 4L * 1024L * 1024L * 1024L

    fun isWeakDevice(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        if (am.isLowRamDevice) return true
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return memInfo.totalMem in 1L..FOUR_GIB_BYTES
    }

    fun defaultAiEnabled(context: Context): Boolean = !isWeakDevice(context)
}

class EdgeDetectorController(context: Context) : Closeable {
    private val classic = QuadDetector()
    private val ai = AiEdgeDetector(context.applicationContext)
    private val lock = Any()
    private var consecutiveAiMisses = 0

    fun detectYuv(
        useAi: Boolean,
        yPlane: ByteArray,
        yStride: Int,
        uPlane: ByteArray?,
        vPlane: ByteArray?,
        uvRowStride: Int,
        uvPixelStride: Int,
        width: Int,
        height: Int,
    ): FloatArray? = synchronized(lock) {
        if (useAi) {
            val aiQuad = ai.detectYuv(yPlane, yStride, uPlane, vPlane, uvRowStride, uvPixelStride, width, height)
            if (aiQuad != null) {
                consecutiveAiMisses = 0
                return aiQuad
            }
            if (!ai.hasLoadFailed) {
                // Avoid ping-ponging between AI and classic on transient 1..4-frame misses.
                consecutiveAiMisses++
                if (consecutiveAiMisses < AI_FALLBACK_MISS_THRESHOLD) {
                    return null
                }
            }
        } else {
            consecutiveAiMisses = 0
        }
        val classicQuad = classic.detect(yPlane, yStride, uPlane, vPlane, uvRowStride, uvPixelStride, width, height)
        return if (QuadStabilizer.isPlausibleDocument(classicQuad, width, height)) classicQuad else null
    }

    fun detectStill(useAi: Boolean, bitmap: Bitmap, hint: FloatArray?): FloatArray? = synchronized(lock) {
        if (useAi) {
            val aiQuad = ai.detect(bitmap)
            if (aiQuad != null && QuadDetector.sane(aiQuad, bitmap.width, bitmap.height)) {
                return aiQuad
            }
        }
        return classic.detectStill(bitmap, hint)
    }

    fun detectImport(useAi: Boolean, bitmap: Bitmap): FloatArray = synchronized(lock) {
        if (useAi) {
            val aiQuad = ai.detect(bitmap)
            if (aiQuad != null && QuadDetector.sane(aiQuad, bitmap.width, bitmap.height)) {
                return aiQuad
            }
        }
        return classic.detectImport(bitmap)
    }

    override fun close() = synchronized(lock) {
        ai.close()
    }

    companion object {
        private const val AI_FALLBACK_MISS_THRESHOLD = 5
    }
}
