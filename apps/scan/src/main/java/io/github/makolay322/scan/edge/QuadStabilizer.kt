package io.github.makolay322.scan.edge

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * Steadies live document outlines (normalised 8-float quads: TL, TR, BR, BL) using:
 * - Geometry validation (convexity, area, interior angles, opposite-side balance, A4-compatible aspect)
 * - Canonical clockwise corner ordering & cyclic alignment to prevent corner spinning
 * - Lock/loss hysteresis (requires sustained agreement to lock; holds steady across brief dropouts)
 * - Outlier/jump rejection (ignores 1..3-frame spikes; smoothly relocates only on sustained moves)
 * - Per-coordinate One-Euro adaptive low-pass filtering (heavy smoothing when still, responsive on move)
 * - Per-corner deadzone to eliminate sub-percent micro-shimmer when held steady
 */
class QuadStabilizer {
    private val filtered = FloatArray(8)
    private val displayed = FloatArray(8)
    private val prevRaw = FloatArray(8)
    private val deriv = FloatArray(8)
    private val alignedBuf = FloatArray(8)

    private val acquireBuf = FloatArray(8)
    private var acquireCount = 0

    private val jumpBuf = FloatArray(8)
    private var jumpCount = 0

    private var locked = false
    private var missFrames = 0
    private var lastSeenMs = 0L
    private var lastFilterMs = 0L

    fun update(quad: FloatArray?, nowMs: Long, frameAspect: Float = 0f): FloatArray? {
        val valid = if (quad != null && isPlausibleDocument(quad, frameAspect)) {
            canonicalize(quad)
        } else {
            null
        }

        if (!locked) {
            if (valid == null) {
                acquireCount = 0
                return null
            }
            if (acquireCount == 0) {
                valid.copyInto(acquireBuf, 0, 0, 8)
                acquireCount = 1
                lastSeenMs = nowMs
                return null
            }
            align(valid, acquireBuf, alignedBuf)
            if (dist(alignedBuf, acquireBuf) <= ACQUIRE_TOL) {
                // Blend candidate smoothly during warm-up
                val w = 1f / (acquireCount + 1)
                for (i in 0 until 8) {
                    acquireBuf[i] += (alignedBuf[i] - acquireBuf[i]) * w
                }
                acquireCount++
                lastSeenMs = nowMs
                if (acquireCount >= LOCK_FRAMES) {
                    lockOnto(acquireBuf, nowMs)
                    return displayed.copyOf()
                }
            } else {
                // Restart acquisition on new candidate
                valid.copyInto(acquireBuf, 0, 0, 8)
                acquireCount = 1
                lastSeenMs = nowMs
            }
            return null
        }

        // Currently locked
        if (valid == null) {
            missFrames++
            jumpCount = 0
            val elapsed = nowMs - lastSeenMs
            if (elapsed > HOLD_MS || missFrames >= LOSS_FRAMES) {
                reset()
                return null
            }
            return displayed.copyOf()
        }

        align(valid, filtered, alignedBuf)
        val delta = dist(alignedBuf, filtered)

        if (delta > JUMP_THRESHOLD) {
            // Sudden jump: reject spike, only relocate if sustained across JUMP_CONFIRM_FRAMES
            if (jumpCount == 0) {
                alignedBuf.copyInto(jumpBuf, 0, 0, 8)
                jumpCount = 1
            } else {
                val jumpAligned = FloatArray(8)
                align(valid, jumpBuf, jumpAligned)
                if (dist(jumpAligned, jumpBuf) <= JUMP_AGREE_TOL) {
                    val w = 1f / (jumpCount + 1)
                    for (i in 0 until 8) {
                        jumpBuf[i] += (jumpAligned[i] - jumpBuf[i]) * w
                    }
                    jumpCount++
                } else {
                    alignedBuf.copyInto(jumpBuf, 0, 0, 8)
                    jumpCount = 1
                }
            }
            if (jumpCount >= JUMP_CONFIRM_FRAMES) {
                // Sustained move to a new page/position: re-lock directly without blinking to null
                lockOnto(canonicalize(jumpBuf), nowMs)
                return displayed.copyOf()
            }
            // Hold current steady output while spike is unconfirmed
            if (nowMs - lastSeenMs > HOLD_MS) {
                reset()
                return null
            }
            return displayed.copyOf()
        }

        // Valid inlier frame
        missFrames = 0
        jumpCount = 0
        val dtSec = ((nowMs - lastFilterMs) / 1000f).coerceIn(MIN_DT_SEC, MAX_DT_SEC)
        lastSeenMs = nowMs
        lastFilterMs = nowMs

        // One-Euro adaptive low-pass filter per coordinate
        val aD = smoothingAlpha(dtSec, D_CUTOFF)
        for (i in 0 until 8) {
            val raw = alignedBuf[i]
            val dRaw = (raw - prevRaw[i]) / dtSec
            val dHat = aD * dRaw + (1f - aD) * deriv[i]
            deriv[i] = dHat
            prevRaw[i] = raw
            val cutoff = MIN_CUTOFF + BETA * abs(dHat)
            val a = smoothingAlpha(dtSec, cutoff)
            filtered[i] = a * raw + (1f - a) * filtered[i]
        }

        // Per-corner deadzone with smooth exit ramp (zero shimmer when steady, zero static lag on move)
        for (c in 0 until 4) {
            val ix = c * 2
            val iy = ix + 1
            val dx = filtered[ix] - displayed[ix]
            val dy = filtered[iy] - displayed[iy]
            val move = hypot(dx, dy)
            if (move > DEADZONE) {
                val blend = ((move - DEADZONE) / (DEADZONE_FULL - DEADZONE)).coerceIn(0f, 1f)
                displayed[ix] += dx * blend
                displayed[iy] += dy * blend
            }
        }
        return displayed.copyOf()
    }

    private fun lockOnto(quad: FloatArray, nowMs: Long) {
        quad.copyInto(filtered, 0, 0, 8)
        quad.copyInto(displayed, 0, 0, 8)
        quad.copyInto(prevRaw, 0, 0, 8)
        deriv.fill(0f)
        locked = true
        acquireCount = 0
        missFrames = 0
        jumpCount = 0
        lastSeenMs = nowMs
        lastFilterMs = nowMs
    }

    fun reset() {
        locked = false
        acquireCount = 0
        missFrames = 0
        jumpCount = 0
        lastSeenMs = 0L
        lastFilterMs = 0L
        deriv.fill(0f)
    }

    companion object {
        private const val LOCK_FRAMES = 3
        private const val LOSS_FRAMES = 8
        private const val HOLD_MS = 600L
        private const val ACQUIRE_TOL = 0.065f
        private const val JUMP_THRESHOLD = 0.075f
        private const val JUMP_AGREE_TOL = 0.05f
        private const val JUMP_CONFIRM_FRAMES = 4

        // One-Euro filter tuning (normalised 0..1 coordinates)
        private const val MIN_CUTOFF = 0.65f
        private const val BETA = 4.5f
        private const val D_CUTOFF = 1.0f
        private const val MIN_DT_SEC = 0.016f
        private const val MAX_DT_SEC = 0.25f

        // Per-corner deadzone (normalised screen fraction)
        private const val DEADZONE = 0.008f
        private const val DEADZONE_FULL = 0.024f

        // Document geometry bounds (A4 ≈ 1.414, Letter ≈ 1.294, ID-1 ≈ 1.586, with perspective margin)
        private const val MIN_AREA_FRAC = 0.08f
        private const val MAX_ANGLE_COS = 0.82f // ~35°..145°
        private const val MAX_SIDE_ASYMMETRY = 2.2f
        private const val MAX_DOC_ASPECT = 2.35f
        private const val MAX_NORM_ASPECT = 2.6f

        private fun smoothingAlpha(dt: Float, cutoffHz: Float): Float {
            val tau = (1.0 / (2.0 * PI * cutoffHz)).toFloat()
            return (1f / (1f + tau / dt)).coerceIn(0.01f, 1f)
        }

        /**
         * Returns a clockwise-wound quad starting at the canonical top-left corner (smallest x + y
         * relative to centroid, with deterministic tie-breaking).
         */
        fun canonicalize(q: FloatArray): FloatArray {
            if (q.size != 8) return q.copyOf()
            var area = 0f
            for (i in 0 until 4) {
                val a = i * 2
                val b = ((i + 1) % 4) * 2
                area += q[a] * q[b + 1] - q[b] * q[a + 1]
            }
            val cw = FloatArray(8)
            for (i in 0 until 4) {
                val src = if (area >= 0f) i else (4 - i) % 4
                cw[i * 2] = q[src * 2]
                cw[i * 2 + 1] = q[src * 2 + 1]
            }
            val mx = (cw[0] + cw[2] + cw[4] + cw[6]) * 0.25f
            val my = (cw[1] + cw[3] + cw[5] + cw[7]) * 0.25f
            var start = 0
            var bestScore = Float.MAX_VALUE
            for (i in 0 until 4) {
                val dx = cw[i * 2] - mx
                val dy = cw[i * 2 + 1] - my
                val score = dx + dy
                if (score < bestScore - 1e-4f || (abs(score - bestScore) <= 1e-4f && dy < cw[start * 2 + 1] - my)) {
                    bestScore = score
                    start = i
                }
            }
            val out = FloatArray(8)
            for (i in 0 until 4) {
                val k = (start + i) % 4
                out[i * 2] = cw[k * 2]
                out[i * 2 + 1] = cw[k * 2 + 1]
            }
            return out
        }

        /**
         * Validates that [q] is a plausible convex document quadrilateral (A4 / Letter / ID card
         * compatible aspect ratio, reasonable perspective angles, non-degenerate area and sides).
         * When [frameAspect] > 0 (width / height of the frame), aspect ratio is checked in true
         * image pixel proportions.
         */
        fun isPlausibleDocument(q: FloatArray?, frameAspect: Float = 0f): Boolean {
            if (q == null || q.size != 8) return false
            for (v in q) {
                if (!v.isFinite() || v < -0.05f || v > 1.05f) return false
            }
            val sx = if (frameAspect > 0.05f) frameAspect else 1f
            val px = FloatArray(8)
            for (i in 0 until 8 step 2) {
                px[i] = q[i] * sx
                px[i + 1] = q[i + 1]
            }
            var windingSign = 0f
            var area2 = 0f
            val sideLens = FloatArray(4)
            for (i in 0 until 4) {
                val a = i * 2
                val b = ((i + 1) % 4) * 2
                val c = ((i + 2) % 4) * 2
                val ux = px[b] - px[a]
                val uy = px[b + 1] - px[a + 1]
                val vx = px[c] - px[b]
                val vy = px[c + 1] - px[b + 1]
                val lu = hypot(ux, uy)
                val lv = hypot(vx, vy)
                if (lu < 0.05f || lv < 0.05f) return false
                sideLens[i] = lu
                val cross = ux * vy - uy * vx
                if (abs(cross) < 1e-6f) return false
                val s = sign(cross)
                if (windingSign == 0f) {
                    windingSign = s
                } else if (s != windingSign) {
                    return false
                }
                val cos = (ux * vx + uy * vy) / (lu * lv)
                if (abs(cos) > MAX_ANGLE_COS) return false
                area2 += px[a] * px[b + 1] - px[b] * px[a + 1]
            }
            val areaFrac = abs(area2) * 0.5f / sx
            if (areaFrac < MIN_AREA_FRAC) return false

            // Reject extreme wedges where one opposite edge is >2.2x the other
            val topBotRatio = max(sideLens[0], sideLens[2]) / max(1e-5f, min(sideLens[0], sideLens[2]))
            val leftRightRatio = max(sideLens[1], sideLens[3]) / max(1e-5f, min(sideLens[1], sideLens[3]))
            if (topBotRatio > MAX_SIDE_ASYMMETRY || leftRightRatio > MAX_SIDE_ASYMMETRY) return false

            // Check A4/document-compatible aspect ratio
            val ow = (sideLens[0] + sideLens[2]) * 0.5f
            val oh = (sideLens[1] + sideLens[3]) * 0.5f
            val ratio = max(ow, oh) / max(1e-5f, min(ow, oh))
            val maxRatio = if (frameAspect > 0.05f) MAX_DOC_ASPECT else MAX_NORM_ASPECT
            return ratio <= maxRatio
        }

        fun isPlausibleDocument(q: FloatArray?, frameWidth: Int, frameHeight: Int): Boolean {
            val aspect = if (frameWidth > 0 && frameHeight > 0) frameWidth.toFloat() / frameHeight.toFloat() else 0f
            return isPlausibleDocument(q, aspect)
        }

        /**
         * Cyclically aligns [q] (and ensures matching winding) to minimise total corner distance to [ref].
         */
        fun align(q: FloatArray, ref: FloatArray, dst: FloatArray) {
            var bestShift = 0
            var bestReverse = false
            var bestCost = Float.MAX_VALUE
            for (rev in 0..1) {
                for (s in 0 until 4) {
                    var cost = 0f
                    for (c in 0 until 4) {
                        val srcIdx = if (rev == 0) (c + s) % 4 else (4 - c + s) % 4
                        val dx = q[srcIdx * 2] - ref[c * 2]
                        val dy = q[srcIdx * 2 + 1] - ref[c * 2 + 1]
                        cost += dx * dx + dy * dy
                    }
                    if (cost < bestCost) {
                        bestCost = cost
                        bestShift = s
                        bestReverse = (rev == 1)
                    }
                }
            }
            for (c in 0 until 4) {
                val srcIdx = if (!bestReverse) (c + bestShift) % 4 else (4 - c + bestShift) % 4
                dst[c * 2] = q[srcIdx * 2]
                dst[c * 2 + 1] = q[srcIdx * 2 + 1]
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
    private var awaySince = 0L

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
        frameAspect: Float = 0f,
    ): UpdateResult {
        if (frameMotion > FRAME_MOTION) {
            movedAt = nowMs
        }
        val smooth = stabilizer.update(rawQuad, nowMs, frameAspect)
        if (!armed) rearmIfPageChanged(rawQuad, smooth, nowMs)
        if (smooth == null) {
            steadySince = 0L
            return UpdateResult(null, 0f, shouldCapture = false, armed = armed)
        }
        if (rawQuad != null) {
            QuadStabilizer.align(rawQuad, smooth, aligned)
            if (QuadStabilizer.dist(aligned, smooth) <= OUTLIER) {
                if (steadySince == 0L || QuadStabilizer.dist(smooth, anchor) > STEADY_TOL) {
                    steadySince = nowMs
                    smooth.copyInto(anchor, 0, 0, 8)
                }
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

    /**
     * The outline lock can drop while the captured page is still in front of the camera (the detector
     * flickering between two edges), so a lost lock alone must not take the same page again. Re-arm when
     * the outline moves elsewhere, or the captured one has not been detected for a while.
     */
    private fun rearmIfPageChanged(rawQuad: FloatArray?, smooth: FloatArray?, nowMs: Long) {
        val shot = shotQuad
        if (smooth != null && shot != null && QuadStabilizer.dist(smooth, shot) > REARM) {
            armed = true
        } else if (rawQuad == null || shot == null || QuadStabilizer.dist(rawQuad, shot) > REARM) {
            if (awaySince == 0L) awaySince = nowMs
            if (nowMs - awaySince >= REARM_AWAY_MS) armed = true
        } else {
            awaySince = 0L
        }
    }

    fun markShotStarted(currentSmooth: FloatArray?, nowMs: Long) {
        armed = false
        steadySince = 0L
        lastShotAt = nowMs
        shotQuad = currentSmooth?.copyOf()
        awaySince = 0L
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
        const val REARM_AWAY_MS = 500L
        const val OUTLIER = 0.08f
    }
}
