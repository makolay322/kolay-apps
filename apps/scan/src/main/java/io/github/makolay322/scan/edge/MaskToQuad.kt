package io.github.makolay322.scan.edge

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Pure Kotlin mask-to-quadrilateral extractor for neural document segmentation masks (no OpenCV).
 * Finds the largest foreground connected component, builds its monotone-chain convex hull from
 * row extremes, thins the hull to at most 12 vertices, picks the maximum-area quadrilateral,
 * refines its four edges via straight-line fitting on boundary pixels (eliminating rounded-corner
 * vertex jumping), checks solidity & document geometry, and returns normalised (0..1) ordered
 * corners [TL, TR, BR, BL], or null if implausible.
 */
object MaskToQuad {

    /**
     * @param logitsOrProbs row-major mask values of length [width] * [height].
     * @param threshold foreground threshold (0f for raw logits where sigmoid(0)=0.5; 0.5f for probabilities).
     * @param frameWidth original frame width for true aspect-ratio validation (defaults to [width]).
     * @param frameHeight original frame height for true aspect-ratio validation (defaults to [height]).
     */
    fun extractQuad(
        logitsOrProbs: FloatArray,
        width: Int,
        height: Int,
        threshold: Float = 0f,
        frameWidth: Int = width,
        frameHeight: Int = height,
    ): FloatArray? {
        val n = width * height
        if (width < 8 || height < 8 || logitsOrProbs.size < n) return null

        val mask = ByteArray(n)
        for (i in 0 until n) {
            mask[i] = if (logitsOrProbs[i] > threshold) 1 else 0
        }

        val stack = IntArray(n)
        var bestSize = 0
        var bestSeed = -1
        for (i in 0 until n) {
            if (mask[i] != 1.toByte()) continue
            val sz = floodFill(mask, stack, width, height, i, 1, 2)
            if (sz > bestSize) {
                bestSize = sz
                bestSeed = i
            }
        }
        // Require at least 6% of frame area to be foreground document.
        if (bestSeed < 0 || bestSize < (n * 0.06f).toInt()) return null
        floodFill(mask, stack, width, height, bestSeed, 2, 3)

        val hx = IntArray(4 * height + 4)
        val hy = IntArray(4 * height + 4)
        var np = 0
        for (y in 0 until height) {
            var left = -1
            var right = -1
            val rowOff = y * width
            for (x in 0 until width) {
                if (mask[rowOff + x] == 3.toByte()) {
                    if (left < 0) left = x
                    right = x
                }
            }
            if (left < 0) continue
            hx[np] = left
            hy[np] = y
            np++
            if (right != left) {
                hx[np] = right
                hy[np] = y
                np++
            }
        }
        if (np < 4) return null

        val base = 2 * height + 1
        var k = 0
        for (i in 0 until np) {
            while (k >= 2 && turn(hx, hy, base + k - 2, base + k - 1, hx[i], hy[i]) <= 0L) k--
            hx[base + k] = hx[i]
            hy[base + k] = hy[i]
            k++
        }
        val lo = k + 1
        for (i in np - 2 downTo 0) {
            while (k >= lo && turn(hx, hy, base + k - 2, base + k - 1, hx[i], hy[i]) <= 0L) k--
            hx[base + k] = hx[i]
            hy[base + k] = hy[i]
            k++
        }
        var m = k - 1
        if (m < 4) return null

        while (m > 12) {
            var drop = 0
            var minTri = Long.MAX_VALUE
            for (i in 0 until m) {
                val tri = abs(area2(hx, hy, base + (i + m - 1) % m, base + i, base + (i + 1) % m))
                if (tri < minTri) {
                    minTri = tri
                    drop = i
                }
            }
            System.arraycopy(hx, base + drop + 1, hx, base + drop, m - drop - 1)
            System.arraycopy(hy, base + drop + 1, hy, base + drop, m - drop - 1)
            m--
        }

        var bestArea = 0L
        var b0 = 0
        var b1 = 1
        var b2 = 2
        var b3 = 3
        for (a in 0 until m) {
            for (b in a + 1 until m) {
                for (c in b + 1 until m) {
                    for (d in c + 1 until m) {
                        val ar = abs(area2(hx, hy, base + a, base + b, base + c) + area2(hx, hy, base + a, base + c, base + d))
                        if (ar > bestArea) {
                            bestArea = ar
                            b0 = a
                            b1 = b
                            b2 = c
                            b3 = d
                        }
                    }
                }
            }
        }
        if (bestArea <= 0L) return null

        // Solidity check: foreground component must fill at least 55% of the extracted quad
        val quadPxArea = bestArea * 0.5f
        val fillRatio = bestSize / max(1f, quadPxArea)
        if (fillRatio < 0.55f || fillRatio > 1.35f) return null

        val raw = floatArrayOf(
            hx[base + b0].toFloat(), hy[base + b0].toFloat(),
            hx[base + b1].toFloat(), hy[base + b1].toFloat(),
            hx[base + b2].toFloat(), hy[base + b2].toFloat(),
            hx[base + b3].toFloat(), hy[base + b3].toFloat(),
        )
        val orderedPx = QuadStabilizer.canonicalize(QuadDetector.order(raw))
        val refinedPx = refineEdgesFromMask(mask, width, height, orderedPx)
        val finalPx = QuadStabilizer.canonicalize(refinedPx)

        val norm = FloatArray(8)
        for (i in 0 until 8 step 2) {
            norm[i] = ((finalPx[i] + 0.5f) / width).coerceIn(0f, 1f)
            norm[i + 1] = ((finalPx[i + 1] + 0.5f) / height).coerceIn(0f, 1f)
        }
        val vw = if (frameWidth > 0) frameWidth else width
        val vh = if (frameHeight > 0) frameHeight else height
        return if (QuadDetector.sane(norm, vw, vh) && QuadStabilizer.isPlausibleDocument(norm, vw, vh)) {
            norm
        } else {
            null
        }
    }

    /**
     * Fits a straight line to boundary pixels of component `3` along the middle 15%..85% of each
     * initial quad side and intersects adjacent lines to obtain sharp, temporally stable corners.
     * Falls back to [initPx] if any side lacks support or an intersection diverges.
     */
    private fun refineEdgesFromMask(mask: ByteArray, w: Int, h: Int, initPx: FloatArray): FloatArray {
        val bx = FloatArray(2 * (w + h) + 64)
        val by = FloatArray(2 * (w + h) + 64)
        var nb = 0
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (mask[row + x] != 3.toByte()) continue
                val isBorder = x == 0 || x == w - 1 || y == 0 || y == h - 1 ||
                    mask[row + x - 1] != 3.toByte() ||
                    mask[row + x + 1] != 3.toByte() ||
                    mask[row - w + x] != 3.toByte() ||
                    mask[row + w + x] != 3.toByte()
                if (isBorder && nb < bx.size) {
                    bx[nb] = x.toFloat()
                    by[nb] = y.toFloat()
                    nb++
                }
            }
        }
        if (nb < 16) return initPx

        val band = max(3f, max(w, h) * 0.035f)
        // Each fitted line is stored as (px, py, dx, dy)
        val lines = FloatArray(16)
        val sx = FloatArray(nb)
        val sy = FloatArray(nb)

        for (side in 0 until 4) {
            val a = side * 2
            val b = ((side + 1) % 4) * 2
            val ax = initPx[a]
            val ay = initPx[a + 1]
            val ex = initPx[b] - ax
            val ey = initPx[b + 1] - ay
            val len = hypot(ex, ey)
            if (len < 8f) return initPx
            val ux = ex / len
            val uy = ey / len

            var cnt = 0
            for (i in 0 until nb) {
                val dx = bx[i] - ax
                val dy = by[i] - ay
                val proj = dx * ux + dy * uy
                if (proj < len * 0.15f || proj > len * 0.85f) continue
                val perp = abs(dx * uy - dy * ux)
                if (perp <= band) {
                    sx[cnt] = bx[i]
                    sy[cnt] = by[i]
                    cnt++
                }
            }
            if (cnt >= 6 && fitLineTls(sx, sy, cnt, band * 0.5f, lines, side * 4)) {
                // Keep direction roughly aligned with original side
                if (lines[side * 4 + 2] * ux + lines[side * 4 + 3] * uy < 0f) {
                    lines[side * 4 + 2] = -lines[side * 4 + 2]
                    lines[side * 4 + 3] = -lines[side * 4 + 3]
                }
            } else {
                lines[side * 4] = ax
                lines[side * 4 + 1] = ay
                lines[side * 4 + 2] = ux
                lines[side * 4 + 3] = uy
            }
        }

        val maxShift = max(w, h) * 0.10f
        val out = FloatArray(8)
        for (i in 0 until 4) {
            val p = ((i + 3) % 4) * 4
            val q = i * 4
            val d1x = lines[p + 2]
            val d1y = lines[p + 3]
            val d2x = lines[q + 2]
            val d2y = lines[q + 3]
            val det = d1x * d2y - d1y * d2x
            if (abs(det) < 0.25f) return initPx
            val t = ((lines[q] - lines[p]) * d2y - (lines[q + 1] - lines[p + 1]) * d2x) / det
            val cx = lines[p] + d1x * t
            val cy = lines[p + 1] + d1y * t
            if (!cx.isFinite() || !cy.isFinite()) return initPx
            if (hypot(cx - initPx[i * 2], cy - initPx[i * 2 + 1]) > maxShift) return initPx
            out[i * 2] = cx.coerceIn(0f, (w - 1).toFloat())
            out[i * 2 + 1] = cy.coerceIn(0f, (h - 1).toFloat())
        }
        return out
    }

    private fun fitLineTls(x: FloatArray, y: FloatArray, n: Int, trimTol: Float, out: FloatArray, off: Int): Boolean {
        val active = BooleanArray(n) { true }
        for (pass in 0..1) {
            var mx = 0.0
            var my = 0.0
            var cnt = 0
            for (i in 0 until n) {
                if (active[i]) {
                    mx += x[i]
                    my += y[i]
                    cnt++
                }
            }
            if (cnt < 4) return false
            mx /= cnt
            my /= cnt
            var sxx = 0.0
            var syy = 0.0
            var sxy = 0.0
            for (i in 0 until n) {
                if (active[i]) {
                    val ex = x[i] - mx
                    val ey = y[i] - my
                    sxx += ex * ex
                    syy += ey * ey
                    sxy += ex * ey
                }
            }
            val ang = 0.5 * atan2(2.0 * sxy, sxx - syy)
            val dx = cos(ang).toFloat()
            val dy = sin(ang).toFloat()
            out[off] = mx.toFloat()
            out[off + 1] = my.toFloat()
            out[off + 2] = dx
            out[off + 3] = dy
            if (pass == 1) break
            var kept = 0
            for (i in 0 until n) {
                val dist = abs((x[i] - out[off]) * dy - (y[i] - out[off + 1]) * dx)
                if (dist > trimTol) {
                    active[i] = false
                } else {
                    kept++
                }
            }
            if (kept < n / 2) break
        }
        return true
    }

    private fun floodFill(
        mask: ByteArray,
        stack: IntArray,
        w: Int,
        h: Int,
        seed: Int,
        from: Byte,
        to: Byte,
    ): Int {
        var sp = 0
        var size = 0
        mask[seed] = to
        stack[sp++] = seed
        val total = w * h
        while (sp > 0) {
            val i = stack[--sp]
            val x = i % w
            size++
            if (x > 0 && mask[i - 1] == from) {
                mask[i - 1] = to
                stack[sp++] = i - 1
            }
            if (x < w - 1 && mask[i + 1] == from) {
                mask[i + 1] = to
                stack[sp++] = i + 1
            }
            if (i >= w && mask[i - w] == from) {
                mask[i - w] = to
                stack[sp++] = i - w
            }
            if (i + w < total && mask[i + w] == from) {
                mask[i + w] = to
                stack[sp++] = i + w
            }
        }
        return size
    }

    private fun area2(hx: IntArray, hy: IntArray, a: Int, b: Int, c: Int): Long =
        (hx[b] - hx[a]).toLong() * (hy[c] - hy[a]).toLong() -
            (hy[b] - hy[a]).toLong() * (hx[c] - hx[a]).toLong()

    private fun turn(hx: IntArray, hy: IntArray, a: Int, b: Int, px: Int, py: Int): Long =
        (hx[b] - hx[a]).toLong() * (py - hy[a]).toLong() -
            (hy[b] - hy[a]).toLong() * (px - hx[a]).toLong()
}
