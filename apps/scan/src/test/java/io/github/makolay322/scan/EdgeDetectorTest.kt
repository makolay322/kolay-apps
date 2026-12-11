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
}
