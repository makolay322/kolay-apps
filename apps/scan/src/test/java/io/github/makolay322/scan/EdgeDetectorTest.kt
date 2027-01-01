package io.github.makolay322.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import io.github.makolay322.scan.edge.AutoCaptureTracker
import io.github.makolay322.scan.edge.MaskToQuad
import io.github.makolay322.scan.edge.QuadDetector
import io.github.makolay322.scan.edge.QuadStabilizer
import io.github.makolay322.scan.imaging.PageFilter
import io.github.makolay322.scan.imaging.PageImaging
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class EdgeDetectorTest {

    private fun syntheticDeskBitmap(w: Int = 600, h: Int = 800): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(Color.rgb(65, 48, 38))
        val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 243, 238) }
        val path = Path().apply {
            moveTo(w * 0.18f, h * 0.15f)
            lineTo(w * 0.84f, h * 0.18f)
            lineTo(w * 0.80f, h * 0.86f)
            lineTo(w * 0.16f, h * 0.83f)
            close()
        }
        cv.drawPath(path, paper)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 40, 46)
            strokeWidth = 4f
        }
        for (row in 0 until 12) {
            val y = h * (0.24f + row * 0.045f)
            cv.drawLine(w * 0.25f, y, w * 0.74f, y + 6f, ink)
        }
        return bmp
    }

    @Test
    fun classicQuadDetectorFindsSyntheticTiltedPage() {
        val bmp = syntheticDeskBitmap()
        val detector = QuadDetector()
        val quad = detector.detect(bmp)
        assertNotNull("Expected QuadDetector to find synthetic document", quad)
        val q = quad!!
        assertTrue("Quad must be sane", QuadDetector.sane(q, bmp.width, bmp.height))
        // Expected normalised corners: TL(0.18,0.15) TR(0.84,0.18) BR(0.80,0.86) BL(0.16,0.83)
        val expected = floatArrayOf(0.18f, 0.15f, 0.84f, 0.18f, 0.80f, 0.86f, 0.16f, 0.83f)
        for (i in 0 until 8) {
            assertTrue(
                "Corner coord $i off: got=${q[i]} expected=${expected[i]}",
                abs(q[i] - expected[i]) < 0.06f,
            )
        }
        bmp.recycle()
    }

    @Test
    fun classicQuadDetectorWorksOnRawLumaPlane() {
        val w = 360
        val h = 480
        val luma = ByteArray(w * h) { 50.toByte() }
        for (y in 80 until 410) {
            for (x in 60 until 300) {
                luma[y * w + x] = 240.toByte()
            }
        }
        val quad = QuadDetector().detect(luma, w, w, h)
        assertNotNull(quad)
        assertTrue(QuadDetector.sane(quad!!, w, h))
        assertEquals(60f / w, quad[0], 0.05f)
        assertEquals(80f / h, quad[1], 0.05f)
        assertEquals(300f / w, quad[4], 0.05f)
        assertEquals(410f / h, quad[5], 0.05f)
    }

    @Test
    fun maskToQuadExtractsCornersFromSegmentationLogits() {
        val w = 256
        val h = 256
        val logits = FloatArray(w * h) { -10f }
        // Fill tilted quad matching FairScan model output logits (+10 inside, -10 outside)
        val pts = arrayOf(50f to 38f, 212f to 46f, 204f to 218f, 42f to 210f)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var inside = true
                for (i in 0 until 4) {
                    val (x1, y1) = pts[i]
                    val (x2, y2) = pts[(i + 1) % 4]
                    if ((x2 - x1) * (y - y1) - (y2 - y1) * (x - x1) < 0f) {
                        inside = false
                        break
                    }
                }
                if (inside) logits[y * w + x] = 10f
            }
        }
        val quad = MaskToQuad.extractQuad(logits, w, h, threshold = 0f)
        assertNotNull("MaskToQuad must extract a valid quad", quad)
        val q = quad!!
        assertEquals(50f / w, q[0], 0.03f)
        assertEquals(38f / h, q[1], 0.03f)
        assertEquals(212f / w, q[2], 0.03f)
        assertEquals(46f / h, q[3], 0.03f)
        assertEquals(204f / w, q[4], 0.03f)
        assertEquals(218f / h, q[5], 0.03f)
        assertEquals(42f / w, q[6], 0.03f)
        assertEquals(210f / h, q[7], 0.03f)
    }

    @Test
    fun stabilizerAndAutoCaptureReachSteadyAndTrigger() {
        val tracker = AutoCaptureTracker()
        val q = floatArrayOf(0.15f, 0.15f, 0.85f, 0.15f, 0.85f, 0.85f, 0.15f, 0.85f)
        var t = 10_000L
        // First two frames warm up stabilizer (MIN=3)
        assertFalse(tracker.onFrame(q, 1f, autoEnabled = true, shooting = false, nowMs = t).shouldCapture)
        t += 50
        assertFalse(tracker.onFrame(q, 1f, autoEnabled = true, shooting = false, nowMs = t).shouldCapture)
        t += 50
        val r3 = tracker.onFrame(q, 1f, autoEnabled = true, shooting = false, nowMs = t)
        assertNotNull(r3.smoothQuad)
        assertFalse(r3.shouldCapture)
        // After STEADY_MS with low motion, auto-capture fires
        t += AutoCaptureTracker.STEADY_MS + 50
        val rReady = tracker.onFrame(q, 1f, autoEnabled = true, shooting = false, nowMs = t)
        assertTrue("Expected auto-capture to fire after steady period", rReady.shouldCapture)
        // After marking shot started, same quad does not re-trigger
        tracker.markShotStarted(rReady.smoothQuad, t)
        t += AutoCaptureTracker.COOLDOWN_MS + 500
        assertFalse(tracker.onFrame(q, 1f, autoEnabled = true, shooting = false, nowMs = t).shouldCapture)
        // Cyclic shift distance is 0
        val shifted = floatArrayOf(0.85f, 0.15f, 0.85f, 0.85f, 0.15f, 0.85f, 0.15f, 0.15f)
        assertEquals(0f, QuadStabilizer.dist(q, shifted), 1e-5f)
    }

    @Test
    fun autoCaptureDoesNotRepeatAPageWhoseOutlineFlickers() {
        val tracker = AutoCaptureTracker()
        val page = floatArrayOf(0.15f, 0.15f, 0.85f, 0.15f, 0.85f, 0.65f, 0.15f, 0.65f)
        val flicker = floatArrayOf(0.15f, 0.15f, 0.85f, 0.15f, 0.85f, 0.65f, 0.15f, 0.76f)
        var t = 10_000L
        var shots = 0
        fun frame(quad: FloatArray?) {
            val r = tracker.onFrame(quad, 1f, autoEnabled = true, shooting = false, nowMs = t)
            if (r.shouldCapture) {
                shots++
                tracker.markShotStarted(r.smoothQuad, t)
            }
            t += 100
        }
        repeat(20) { frame(page) }
        assertEquals(1, shots)
        // Alternating edges drop the outline lock while the same page stays in view.
        repeat(60) { frame(if (it % 2 == 0) flicker else page) }
        repeat(30) { frame(flicker) }
        repeat(30) { frame(page) }
        assertEquals(1, shots)
        // Page removed, then the next one laid in the same place.
        repeat(20) { frame(null) }
        repeat(20) { frame(page) }
        assertEquals(2, shots)
    }

    @Test
    fun idCardCompositionAndAllFiltersWork() {
        val front = Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(220, 230, 240)) }
        val back = Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(235, 225, 215)) }
        val a4 = PageImaging.composeIdCardA4(front, back, pageWidth = 400, pageHeight = 566)
        assertEquals(400, a4.width)
        assertEquals(566, a4.height)
        assertEquals(Color.WHITE, a4.getPixel(5, 5))
        for (filter in PageFilter.entries) {
            val copy = a4.copy(Bitmap.Config.ARGB_8888, true)
            PageImaging.applyFilter(copy, filter)
            copy.recycle()
        }
        a4.recycle()
        front.recycle()
        back.recycle()
    }

    @Test
    fun stabilizerSuppressesJitterRejectsSpikesAndHoldsDropouts() {
        val stabilizer = QuadStabilizer()
        // Realistic portrait A4 quad inside a 3:4 portrait frame (aspect = 0.75)
        val base = floatArrayOf(0.14f, 0.12f, 0.86f, 0.13f, 0.85f, 0.88f, 0.15f, 0.87f)
        val rng = java.util.Random(42L)
        var t = 1_000L
        val outputs = mutableListOf<FloatArray>()

        // 40 frames of noisy detections (±0.014 jitter), cyclic corner rotations, brief dropouts, and single-frame spikes
        for (frame in 0 until 40) {
            t += 33L
            val input: FloatArray? = when {
                frame in listOf(12, 13, 25) -> null // transient dropouts: must stay locked
                frame in listOf(18, 30) -> floatArrayOf(0.05f, 0.05f, 0.55f, 0.06f, 0.54f, 0.55f, 0.06f, 0.54f) // sudden jump spike
                else -> {
                    val noisy = FloatArray(8) { i -> base[i] + (rng.nextFloat() * 2f - 1f) * 0.014f }
                    // Randomly rotate corner order cyclically on every 3rd frame to test order consistency
                    if (frame % 3 == 0) {
                        val shift = (frame % 4) * 2
                        FloatArray(8) { i -> noisy[(i + shift) % 8] }
                    } else {
                        noisy
                    }
                }
            }
            val out = stabilizer.update(input, t, frameAspect = 0.75f)
            if (frame >= 2) {
                assertNotNull("Stabilizer must stay locked on frame $frame", out)
                outputs.add(out!!)
            }
        }

        // Measure frame-to-frame step magnitude & coordinate standard deviation
        var maxStep = 0f
        var sumSqDiff = 0.0
        var nSamples = 0
        for (k in 1 until outputs.size) {
            val step = QuadStabilizer.dist(outputs[k], outputs[k - 1])
            if (step > maxStep) maxStep = step
        }
        val means = DoubleArray(8)
        for (q in outputs) for (i in 0 until 8) means[i] += q[i]
        for (i in 0 until 8) means[i] /= outputs.size
        for (q in outputs) {
            for (i in 0 until 8) {
                val d = q[i] - means[i]
                sumSqDiff += d * d
                nSamples++
            }
        }
        val stdDev = kotlin.math.sqrt(sumSqDiff / nSamples)

        assertTrue("Max frame-to-frame jump too large: $maxStep", maxStep < 0.015f)
        assertTrue("Output coordinate stdDev too high: $stdDev", stdDev < 0.008)
        // Output corners remain close to true base quad
        for (i in 0 until 8) {
            assertTrue(
                "Corner $i drifted from base: mean=${means[i]} base=${base[i]}",
                abs(means[i] - base[i]) < 0.025,
            )
        }
    }

    @Test
    fun stabilizerValidatesDocumentAspectRatioAndConvexity() {
        // Plausible portrait A4 inside 3:4 portrait frame
        val a4 = floatArrayOf(0.12f, 0.10f, 0.88f, 0.10f, 0.88f, 0.90f, 0.12f, 0.90f)
        assertTrue(QuadStabilizer.isPlausibleDocument(a4, frameAspect = 0.75f))

        // Implausible narrow sliver (~4.5:1 aspect ratio) must be rejected
        val sliver = floatArrayOf(0.42f, 0.05f, 0.58f, 0.05f, 0.58f, 0.95f, 0.42f, 0.95f)
        assertFalse(QuadStabilizer.isPlausibleDocument(sliver, frameAspect = 0.75f))

        // Non-convex bow-tie / self-intersecting quad must be rejected
        val bowtie = floatArrayOf(0.15f, 0.15f, 0.85f, 0.85f, 0.85f, 0.15f, 0.15f, 0.85f)
        assertFalse(QuadStabilizer.isPlausibleDocument(bowtie, frameAspect = 0.75f))

        // Tiny quad (<8% area) must be rejected
        val tiny = floatArrayOf(0.40f, 0.40f, 0.60f, 0.40f, 0.60f, 0.60f, 0.40f, 0.60f)
        assertFalse(QuadStabilizer.isPlausibleDocument(tiny, frameAspect = 0.75f))
    }

    @Test
    fun stabilizerRelocatesSmoothlyOnSustainedMoveAndDropsAfterHold() {
        val stabilizer = QuadStabilizer()
        val pageA = floatArrayOf(0.15f, 0.15f, 0.85f, 0.15f, 0.85f, 0.85f, 0.15f, 0.85f)
        val pageB = floatArrayOf(0.08f, 0.08f, 0.68f, 0.08f, 0.68f, 0.72f, 0.08f, 0.72f)
        var t = 5_000L
        repeat(4) {
            t += 40L
            stabilizer.update(pageA, t)
        }
        val lockedA = stabilizer.update(pageA, t + 40L)
        assertNotNull(lockedA)

        // Single jump frame is rejected
        t += 80L
        val afterSpike = stabilizer.update(pageB, t)
        assertNotNull(afterSpike)
        assertTrue(QuadStabilizer.dist(afterSpike!!, pageA) < 0.02f)

        // Sustained 4 frames at pageB smoothly relocates without returning null
        var last: FloatArray? = null
        repeat(4) {
            t += 40L
            last = stabilizer.update(pageB, t)
            assertNotNull("Must not blink to null during relocation", last)
        }
        assertTrue("Expected relocation to pageB", QuadStabilizer.dist(last!!, pageB) < 0.02f)

        // Prolonged absence past HOLD_MS unlocks to null
        t += 700L
        val lost = stabilizer.update(null, t)
        assertEquals(null, lost)
    }
}
