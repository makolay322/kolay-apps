package io.github.makolay322.scan.edge

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Steadies live document outlines (normalised 8-float quads: TL, TR, BR, BL) using a per-coordinate
 * median across recent agreeing frames, cyclic corner alignment, brief hold across missed frames,
 * and automatic reset on sustained jumps.
 */
class QuadStabilizer {
    private val ring = Array(N) { FloatArray(8) }
    private val out = FloatArray(8)
    private val col = FloatArray(N)
    private val alignedBuf = FloatArray(8)
    private var count = 0
    private var next = 0
    private var misses = 0
    private var lastSeen = 0L

    fun update(quad: FloatArray?, nowMs: Long): FloatArray? {
        var q = quad
        if (q != null && count > 0) {
            align(q, out, alignedBuf)
            q = alignedBuf
        }
        if (q != null && count > 0 && dist(q, out) > JUMP && ++misses < 2) {
            q = null
        }
        if (q == null) {
            if (count > 0 && nowMs - lastSeen > HOLD_MS) reset()
            return shown()
        }
        if (misses >= 2) reset()
        misses = 0
        lastSeen = nowMs
        q.copyInto(ring[next], 0, 0, 8)
        next = (next + 1) % N
        if (count < N) count++
        for (i in 0 until 8) {
            for (k in 0 until count) {
                val v = ring[k][i]
                var j = k
                while (j > 0 && col[j - 1] > v) {
                    col[j] = col[j - 1]
                    j--
                }
                col[j] = v
            }
            out[i] = if ((count and 1) == 1) col[count / 2] else (col[count / 2 - 1] + col[count / 2]) / 2f
        }
        return shown()
    }

    fun reset() {
        count = 0
        next = 0
        misses = 0
        lastSeen = 0L
    }

    private fun shown(): FloatArray? = if (count >= MIN) out.copyOf() else null

    companion object {
        private const val N = 5
        private const val MIN = 3
        private const val HOLD_MS = 500L
        private const val JUMP = 0.08f

        fun align(q: FloatArray, ref: FloatArray, dst: FloatArray) {
            var best = 0
            var bestD = Float.MAX_VALUE
            for (s in 0 until 4) {
                var m = 0f
                for (i in 0 until 8) {
                    m = max(m, abs(q[(i + 2 * s) % 8] - ref[i]))
                }
                if (m < bestD) {
                    bestD = m
                    best = s
                }
            }
            for (i in 0 until 8) {
                dst[i] = q[(i + 2 * best) % 8]
            }
        }

        fun dist(a: FloatArray, b: FloatArray): Float {
            var best = Float.MAX_VALUE
            for (s in 0 until 4) {
                var m = 0f
                for (i in 0 until 8) {
                    m = max(m, abs(a[(i + 2 * s) % 8] - b[i]))
                }
                best = min(best, m)
            }
            return best
        }
    }
}

/**
 * Tracks auto-capture readiness from stabilised quads, frame motion, and gyroscope motion.
 */
class AutoCaptureTracker {
    private val stabilizer = QuadStabilizer()
    private val anchor = FloatArray(8)
    private val aligned = FloatArray(8)
    private var steadySince = 0L
    private var movedAt = 0L
    private var lastShotAt = 0L
    private var armed = true
    private var shotQuad: FloatArray? = null

    data class UpdateResult(
        val smoothQuad: FloatArray?,
        val steadyProgress: Float,
        val shouldCapture: Boolean,
        val armed: Boolean,
    )

    fun onGyroMotion(radPerSecSq: Float, nowMs: Long) {
        if (radPerSecSq > GYRO_MOTION * GYRO_MOTION) {
            movedAt = nowMs
        }
    }

    fun onFrame(
        rawQuad: FloatArray?,
        frameMotion: Float,
        autoEnabled: Boolean,
        shooting: Boolean,
        nowMs: Long,
    ): UpdateResult {
        if (frameMotion > FRAME_MOTION) {
            movedAt = nowMs
        }
        val smooth = stabilizer.update(rawQuad, nowMs)
        if (smooth == null) {
            steadySince = 0L
            armed = true
            return UpdateResult(null, 0f, shouldCapture = false, armed = true)
        }
        val lastShot = shotQuad
        if (!armed && lastShot != null && QuadStabilizer.dist(smooth, lastShot) > REARM) {
            armed = true
        }
        if (rawQuad != null) {
            QuadStabilizer.align(rawQuad, smooth, aligned)
            if (QuadStabilizer.dist(aligned, smooth) <= OUTLIER &&
                (steadySince == 0L || QuadStabilizer.dist(aligned, anchor) > STEADY_TOL)
            ) {
                steadySince = nowMs
                aligned.copyInto(anchor, 0, 0, 8)
            }
        }
        val steadyMs = if (steadySince == 0L) 0L else max(0L, nowMs - max(steadySince, movedAt))
        val progress = if (autoEnabled && armed && !shooting) {
            (steadyMs / STEADY_MS.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val shouldShoot = autoEnabled && armed && !shooting && rawQuad != null &&
            steadyMs >= STEADY_MS && (nowMs - lastShotAt) > COOLDOWN_MS
        return UpdateResult(smooth, progress, shouldShoot, armed)
    }

    fun markShotStarted(currentSmooth: FloatArray?, nowMs: Long) {
        armed = false
        steadySince = 0L
        lastShotAt = nowMs
        shotQuad = currentSmooth?.copyOf()
    }

    fun reset() {
        stabilizer.reset()
        steadySince = 0L
        movedAt = 0L
        armed = true
        shotQuad = null
    }

    companion object {
        const val STEADY_MS = 350L
        const val COOLDOWN_MS = 1500L
        const val STEADY_TOL = 0.02f
        const val FRAME_MOTION = 6f
        const val GYRO_MOTION = 0.25f
        const val REARM = 0.12f
        const val OUTLIER = 0.08f
    }
}
