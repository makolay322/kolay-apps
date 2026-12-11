package io.github.makolay322.scan.edge

import kotlin.math.abs

/**
 * Pure Kotlin mask-to-quadrilateral extractor for neural document segmentation masks (no OpenCV).
 * Finds the largest foreground connected component, builds its monotone-chain convex hull from
 * row extremes, thins the hull to at most 12 vertices, picks the maximum-area quadrilateral,
 * and returns normalised (0..1) ordered corners [TL, TR, BR, BL], or null if implausible.
 */
object MaskToQuad {

    /**
     * @param logitsOrProbs row-major mask values of length [width] * [height].
     * @param threshold foreground threshold (0f for raw logits where sigmoid(0)=0.5; 0.5f for probabilities).
     */
    fun extractQuad(
        logitsOrProbs: FloatArray,
        width: Int,
        height: Int,
        threshold: Float = 0f,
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

        val raw = floatArrayOf(
            hx[base + b0].toFloat(), hy[base + b0].toFloat(),
            hx[base + b1].toFloat(), hy[base + b1].toFloat(),
            hx[base + b2].toFloat(), hy[base + b2].toFloat(),
            hx[base + b3].toFloat(), hy[base + b3].toFloat(),
        )
        val ordered = QuadDetector.order(raw)
        for (i in 0 until 8 step 2) {
            ordered[i] = ((ordered[i] + 0.5f) / width).coerceIn(0f, 1f)
            ordered[i + 1] = ((ordered[i + 1] + 0.5f) / height).coerceIn(0f, 1f)
        }
        return if (QuadDetector.sane(ordered, width, height)) ordered else null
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
