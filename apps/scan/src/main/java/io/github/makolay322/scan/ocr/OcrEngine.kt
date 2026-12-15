package io.github.makolay322.scan.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class OcrWord(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    constructor(text: String, rect: Rect) : this(text, rect.left, rect.top, rect.right, rect.bottom)
}

data class OcrPage(
    val text: String,
    val words: List<OcrWord>,
    val width: Int,
    val height: Int,
)

/**
 * On-device Tesseract OCR wrapper (always using `tessdata_fast` models). One instance per
 * recognition job (not thread-safe).
 *
 * Always runs deskew (±15°/0.1°) + anchor shadow-normalized preprocessing (`bg2400`).
 * In [OcrQualityMode.AUTO], if the anchor pass mean word confidence is below
 * [MULTI_PASS_CONFIDENCE_THRESHOLD], additional passes (`gray3000`, `gray2400`, `adaptSoft2400`)
 * are executed and combined via [OcrVoting] while preserving anchor word boxes.
 * In [OcrQualityMode.FAST], recognition always finishes after the single anchor pass.
 */
class OcrEngine(
    tessDataParent: File,
    languageCodes: List<String>,
    private val qualityMode: OcrQualityMode = OcrQualityMode.AUTO,
) : Closeable {

    constructor(
        tessManager: TessDataManager,
        languageCodes: List<String>,
        qualityMode: OcrQualityMode = OcrQualityMode.AUTO,
    ) : this(
        tessDataParent = tessManager.tessDataParent,
        languageCodes = languageCodes.distinct().filter { tessManager.isInstalled(it) },
        qualityMode = qualityMode,
    )

    @Volatile
    private var cancelled = false
    private var api: TessBaseAPI?

    init {
        val clean = languageCodes.distinct()
        if (clean.isEmpty()) throw IOException("OCR language data is not installed")
        val combo = clean.joinToString("+")
        val tess = TessBaseAPI()
        if (!tess.init(tessDataParent.absolutePath, combo)) {
            tess.recycle()
            throw IOException("Failed to initialize Tesseract for $combo")
        }
        tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
        tess.setVariable("user_defined_dpi", "300")
        // Avoid wasted inverted-block re-scans on light-paper scans; keeps OCR faster and cleaner.
        tess.setVariable("tessedit_do_invert", "0")
        api = tess
    }

    /**
     * Signals cooperative cancellation and aborts any in-flight native Tesseract recognition.
     * Safe to invoke from the UI thread while [recognizePage] runs on a background dispatcher.
     */
    fun cancel() {
        cancelled = true
        runCatching { api?.stop() }
    }

    fun recognizePage(
        bitmap: Bitmap,
        onPassProgress: (passIndex: Int, passCount: Int) -> Unit = { _, _ -> },
    ): OcrPage {
        val tess = api ?: throw IOException("OCR engine closed")
        if (cancelled) throw CancellationException("OCR cancelled")

        // Estimate document skew once so every pass shares the exact same deskew angle,
        // keeping word boxes aligned across passes and preserving searchable PDF text alignment.
        val sharedSkewDeg = estimatePageSkew(bitmap)

        // Pass 1 (anchor): always bg2400 with deskew + shadow normalization.
        onPassProgress(1, 1)
        val anchorPrepared = try {
            prepareVariant(bitmap, ANCHOR_VARIANT, sharedSkewDeg)
        } catch (_: OutOfMemoryError) {
            prepareVariant(bitmap, ANCHOR_VARIANT, 0f, maxSideOverride = 1800)
        }
        val anchorResult = try {
            recognizeSingleBitmap(tess, anchorPrepared)
        } finally {
            anchorPrepared.bitmap.recycle()
        }
        if (cancelled) throw CancellationException("OCR cancelled")

        val anchorMeanConf = meanWordConfidence(anchorResult)
        if (!shouldRunExtraPasses(qualityMode, anchorMeanConf)) {
            return OcrVoting.vote(listOf(anchorResult), addMissingMinVotes = 2)
        }

        val totalPasses = 1 + EXTRA_VARIANTS.size
        val passResults = ArrayList<OcrVoting.PassResult>(totalPasses).apply {
            add(anchorResult)
        }
        for (idx in EXTRA_VARIANTS.indices) {
            if (cancelled) throw CancellationException("OCR cancelled")
            onPassProgress(idx + 2, totalPasses)
            val variant = EXTRA_VARIANTS[idx]
            val prepared = try {
                prepareVariant(bitmap, variant, sharedSkewDeg)
            } catch (_: OutOfMemoryError) {
                continue
            }
            val result = try {
                recognizeSingleBitmap(tess, prepared)
            } finally {
                prepared.bitmap.recycle()
            }
            if (cancelled) throw CancellationException("OCR cancelled")
            passResults.add(result)
        }

        return OcrVoting.vote(passResults, addMissingMinVotes = 2)
    }

    private fun recognizeSingleBitmap(tess: TessBaseAPI, prep: PreparedPage): OcrVoting.PassResult {
        val prepared = prep.bitmap
        tess.setImage(prepared)
        val fullText = tess.utF8Text?.trim().orEmpty()
        if (cancelled) {
            tess.clear()
            throw CancellationException("OCR cancelled")
        }
        val words = ArrayList<OcrVoting.PassWord>()
        val iter = tess.resultIterator
        if (iter != null) {
            try {
                iter.begin()
                var paraIdx = 0
                var lineIdx = 0
                var first = true
                do {
                    if (!first) {
                        if (iter.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_PARA)) {
                            paraIdx++
                            lineIdx++
                        } else if (iter.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)) {
                            lineIdx++
                        }
                    }
                    first = false
                    val word = iter.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim()
                    if (word.isNullOrEmpty()) continue
                    val conf = iter.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    // Drop low-confidence stray single-symbol speckles while preserving real text & punctuation.
                    if (conf < MIN_SYMBOL_CONF && word.length == 1 && !word[0].isLetterOrDigit()) continue
                    val rawRect = iter.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    if (rawRect != null && rawRect.width() > 0 && rawRect.height() > 0) {
                        val rect = if (abs(prep.skewDeg) >= MIN_SKEW_DEG) {
                            unrotateRect(rawRect, prep.skewDeg, prepared.width, prepared.height)
                        } else {
                            rawRect
                        }
                        if (rect.width() > 0 && rect.height() > 0) {
                            words.add(
                                OcrVoting.PassWord(
                                    text = word,
                                    confidence = conf,
                                    left = rect.left,
                                    top = rect.top,
                                    right = rect.right,
                                    bottom = rect.bottom,
                                    paraIndex = paraIdx,
                                    lineIndex = lineIdx,
                                ),
                            )
                        }
                    }
                } while (iter.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
            } finally {
                iter.delete()
            }
        }
        tess.clear()
        return OcrVoting.PassResult(
            words = words,
            width = prepared.width,
            height = prepared.height,
            rawText = fullText,
        )
    }

    override fun close() {
        api?.recycle()
        api = null
    }

    internal data class PreparedPage(
        val bitmap: Bitmap,
        val skewDeg: Float,
    )

    internal enum class PassVariant(val maxSide: Int, val maxUpscale: Float) {
        BG_NORM_2400(MAX_SIDE, MAX_UPSCALE),
        GRAY_3000(HIGH_RES_SIDE, MAX_UPSCALE_HI),
        GRAY_2400(MAX_SIDE, MAX_UPSCALE),
        ADAPT_SOFT_2400(MAX_SIDE, MAX_UPSCALE),
    }

    companion object {
        const val MAX_SIDE = 2400
        const val HIGH_RES_SIDE = 3000
        const val MULTI_PASS_CONFIDENCE_THRESHOLD = 80f
        private const val MAX_UPSCALE = 2.25f
        private const val MAX_UPSCALE_HI = 2.75f
        private const val BAND = 64
        private const val BG_TARGET = 360
        private const val MIN_SKEW_DEG = 0.5f
        private const val MAX_SKEW_DEG = 15.0f
        private const val MIN_SKEW_GAIN = 1.06
        private const val MIN_SYMBOL_CONF = 35f
        private const val UNSHARP_THRESHOLD = 5
        private const val UNSHARP_NUM = 4
        private const val UNSHARP_DEN = 10

        internal val ANCHOR_VARIANT = PassVariant.BG_NORM_2400
        internal val EXTRA_VARIANTS = listOf(
            PassVariant.GRAY_3000,
            PassVariant.GRAY_2400,
            PassVariant.ADAPT_SOFT_2400,
        )

        internal fun meanWordConfidence(pass: OcrVoting.PassResult): Float {
            if (pass.words.isEmpty()) return 0f
            var sum = 0f
            for (w in pass.words) {
                sum += w.confidence
            }
            return sum / pass.words.size
        }

        internal fun shouldRunExtraPasses(
            mode: OcrQualityMode,
            anchorMeanConfidence: Float,
        ): Boolean = mode == OcrQualityMode.AUTO && anchorMeanConfidence < MULTI_PASS_CONFIDENCE_THRESHOLD

        internal fun resolvePassPlan(
            mode: OcrQualityMode,
            anchorMeanConfidence: Float,
        ): List<PassVariant> = if (shouldRunExtraPasses(mode, anchorMeanConfidence)) {
            listOf(ANCHOR_VARIANT) + EXTRA_VARIANTS
        } else {
            listOf(ANCHOR_VARIANT)
        }

        /**
         * Prepares [src] for Tesseract LSTM recognition (anchor shadow-normalized variant):
         * 1. Resolution/DPI normalisation (upscales small scans up to [MAX_UPSCALE]x toward [maxSide],
         *    downscales oversized scans to [maxSide]).
         * 2. Single-pass banded local background (shadow) normalisation + gentle percentile contrast stretch
         *    keeping smooth anti-aliased greyscale strokes optimal for LSTM.
         * 3. Horizontal projection-profile deskew (up to ±15°, 0.1° precision).
         */
        fun prepare(src: Bitmap, maxSide: Int = MAX_SIDE): Bitmap =
            prepareForOcr(src, maxSide).bitmap

        internal fun prepareForOcr(src: Bitmap, maxSide: Int = MAX_SIDE): PreparedPage =
            prepareVariant(src, PassVariant.BG_NORM_2400, precomputedSkewDeg = null, maxSideOverride = maxSide)

        private fun estimatePageSkew(src: Bitmap): Float {
            val f = max(1, max(src.width, src.height) / BG_TARGET)
            val sw = (src.width + f - 1) / f
            val sh = (src.height + f - 1) / f
            val smallLuma = downsampleLuma(src, f, sw, sh)
            val bg = boxMean(dilate(smallLuma, sw, sh, 3), sw, sh, 5)
            val normSm = IntArray(sw * sh)
            for (i in smallLuma.indices) {
                normSm[i] = min(255, (smallLuma[i] * 255) / max(32, bg[i]))
            }
            return estimateSkewDegrees(normSm, sw, sh)
        }

        internal fun prepareVariant(
            src: Bitmap,
            variant: PassVariant,
            precomputedSkewDeg: Float? = null,
            maxSideOverride: Int? = null,
        ): PreparedPage {
            val maxSide = maxSideOverride ?: variant.maxSide
            val longSide = max(src.width, src.height)
            val scale = when {
                longSide > maxSide -> maxSide / longSide.toFloat()
                longSide < maxSide -> min(variant.maxUpscale, maxSide / longSide.toFloat())
                else -> 1f
            }
            val w = max(1, (src.width * scale).roundToInt())
            val h = max(1, (src.height * scale).roundToInt())
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(out)
            cv.drawColor(Color.WHITE)
            val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)
            cv.scale(w / src.width.toFloat(), h / src.height.toFloat())
            cv.drawBitmap(src, 0f, 0f, scalePaint)

            val skewDeg = when (variant) {
                PassVariant.GRAY_2400, PassVariant.GRAY_3000 -> {
                    convertToGrayscaleInPlace(out)
                    precomputedSkewDeg ?: estimatePageSkew(out)
                }

                PassVariant.BG_NORM_2400 -> {
                    applyShadowNormAndUnsharp(out, precomputedSkewDeg, localAdaptiveSoft = false)
                }

                PassVariant.ADAPT_SOFT_2400 -> {
                    applyShadowNormAndUnsharp(out, precomputedSkewDeg, localAdaptiveSoft = true)
                }
            }

            if (abs(skewDeg) < MIN_SKEW_DEG) {
                return PreparedPage(out, 0f)
            }

            val deskewed = try {
                val rot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val rcv = Canvas(rot)
                rcv.drawColor(Color.WHITE)
                val m = Matrix().apply {
                    postRotate(-skewDeg, w * 0.5f, h * 0.5f)
                }
                rcv.drawBitmap(out, m, Paint(Paint.FILTER_BITMAP_FLAG))
                rot
            } catch (_: OutOfMemoryError) {
                return PreparedPage(out, 0f)
            }
            out.recycle()
            return PreparedPage(deskewed, skewDeg)
        }

        private fun convertToGrayscaleInPlace(bmp: Bitmap) {
            val w = bmp.width
            val h = bmp.height
            val buf = IntArray(w * min(BAND, h))
            var y = 0
            while (y < h) {
                val rows = min(BAND, h - y)
                bmp.getPixels(buf, 0, w, 0, y, w, rows)
                val count = rows * w
                for (i in 0 until count) {
                    val v = luma(buf[i])
                    buf[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                }
                bmp.setPixels(buf, 0, w, 0, y, w, rows)
                y += rows
            }
        }

        private fun applyShadowNormAndUnsharp(
            out: Bitmap,
            precomputedSkewDeg: Float?,
            localAdaptiveSoft: Boolean,
        ): Float {
            val w = out.width
            val h = out.height
            val f = max(1, max(w, h) / BG_TARGET)
            val sw = (w + f - 1) / f
            val sh = (h + f - 1) / f
            val smallLuma = downsampleLuma(out, f, sw, sh)
            val bg = if (localAdaptiveSoft) {
                // Tighter local illumination estimate to lift faint text in uneven shadows
                boxMean(smallLuma, sw, sh, 3)
            } else {
                boxMean(dilate(smallLuma, sw, sh, 3), sw, sh, 5)
            }

            var minBg = 255
            var maxBg = 0
            val normSm = IntArray(sw * sh)
            val hist = IntArray(256)
            for (i in smallLuma.indices) {
                val b = bg[i]
                if (b < minBg) minBg = b
                if (b > maxBg) maxBg = b
                val nv = min(255, (smallLuma[i] * 255) / max(32, b))
                normSm[i] = nv
                hist[nv]++
            }
            val bgUniform = !localAdaptiveSoft && minBg >= 235 && (maxBg - minBg) <= 20
            val lut = if (localAdaptiveSoft) {
                buildSoftSigmoidalLut()
            } else {
                buildGentleLut(hist, normSm.size.toLong())
            }

            val inBand = IntArray(w * BAND)
            val outBand = IntArray(w * BAND)
            val up = if (!bgUniform) UpSampler(w, f, sw, sh) else null
            var prevLuma = IntArray(w)
            var currLuma = IntArray(w)
            var nextLuma = IntArray(w)

            fun fillLumaRow(srcPx: IntArray, srcOff: Int, rowY: Int, dst: IntArray) {
                if (up != null) {
                    up.row(rowY)
                    for (x in 0 until w) {
                        val l = luma(srcPx[srcOff + x])
                        val base = max(32, up.at(bg, x))
                        dst[x] = lut[min(255, (l * 255) / base)]
                    }
                } else {
                    for (x in 0 until w) {
                        dst[x] = lut[luma(srcPx[srcOff + x])]
                    }
                }
            }

            fun writeRow(dstPx: IntArray, dstOff: Int, isEdgeRow: Boolean) {
                if (localAdaptiveSoft || isEdgeRow || w < 3) {
                    for (x in 0 until w) {
                        val v = currLuma[x]
                        dstPx[dstOff + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                    }
                    return
                }
                val v0 = currLuma[0]
                dstPx[dstOff] = (0xFF shl 24) or (v0 shl 16) or (v0 shl 8) or v0
                val last = w - 1
                for (x in 1 until last) {
                    val c = currLuma[x]
                    val avg = (
                        prevLuma[x - 1] + prevLuma[x] + prevLuma[x + 1] +
                            currLuma[x - 1] + c + currLuma[x + 1] +
                            nextLuma[x - 1] + nextLuma[x] + nextLuma[x + 1]
                        ) / 9
                    val diff = c - avg
                    val v = if (abs(diff) > UNSHARP_THRESHOLD) {
                        (c + (diff * UNSHARP_NUM) / UNSHARP_DEN).coerceIn(0, 255)
                    } else {
                        c
                    }
                    dstPx[dstOff + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                }
                val vl = currLuma[last]
                dstPx[dstOff + last] = (0xFF shl 24) or (vl shl 16) or (vl shl 8) or vl
            }

            if (h > 0) {
                var bandStart = 0
                var bandRows = min(BAND, h)
                out.getPixels(inBand, 0, w, 0, 0, w, bandRows)
                fillLumaRow(inBand, 0, 0, currLuma)
                currLuma.copyInto(prevLuma)

                var outRowCount = 0
                var outBandStart = 0
                for (y in 0 until h) {
                    val ny = y + 1
                    if (ny < h) {
                        if (ny >= bandStart + bandRows) {
                            if (outRowCount > 0) {
                                out.setPixels(outBand, 0, w, 0, outBandStart, w, outRowCount)
                                outBandStart += outRowCount
                                outRowCount = 0
                            }
                            bandStart = ny
                            bandRows = min(BAND, h - bandStart)
                            out.getPixels(inBand, 0, w, 0, bandStart, w, bandRows)
                        }
                        fillLumaRow(inBand, (ny - bandStart) * w, ny, nextLuma)
                    } else {
                        currLuma.copyInto(nextLuma)
                    }
                    writeRow(outBand, outRowCount * w, isEdgeRow = (y == 0 || y == h - 1))
                    outRowCount++
                    if (outRowCount == BAND) {
                        out.setPixels(outBand, 0, w, 0, outBandStart, w, outRowCount)
                        outBandStart += outRowCount
                        outRowCount = 0
                    }
                    val tmpRow = prevLuma
                    prevLuma = currLuma
                    currLuma = nextLuma
                    nextLuma = tmpRow
                }
                if (outRowCount > 0) {
                    out.setPixels(outBand, 0, w, 0, outBandStart, w, outRowCount)
                }
            }

            return precomputedSkewDeg ?: estimateSkewDegrees(normSm, sw, sh)
        }

        /**
         * Estimates document skew angle in degrees (positive = text slopes downward left-to-right,
         * requiring rotation by `-angle` to level) using 3-stage coarse-to-fine (±15°, 0.1° step)
         * horizontal projection-profile gradient energy.
         */
        internal fun estimateSkewDegrees(gray: IntArray, w: Int, h: Int): Float {
            if (w < 32 || h < 32 || gray.size < w * h) return 0f
            val mx0 = (w * 0.06f).toInt()
            val mx1 = (w * 0.94f).toInt()
            val my0 = (h * 0.06f).toInt()
            val my1 = (h * 0.94f).toInt()
            if (mx1 <= mx0 + 8 || my1 <= my0 + 8) return 0f

            val hist = IntArray(256)
            var sampled = 0
            var y = my0
            while (y < my1) {
                val rowOff = y * w
                var x = mx0
                while (x < mx1) {
                    hist[gray[rowOff + x].coerceIn(0, 255)]++
                    sampled++
                    x += 2
                }
                y += 2
            }
            if (sampled < 64) return 0f
            var paper = 220
            var run = 0
            val target = (sampled * 0.15).toInt()
            for (v in 255 downTo 0) {
                run += hist[v]
                if (run >= target) {
                    paper = v
                    break
                }
            }
            val thresh = max(40, paper - 45)

            val maxPts = (mx1 - mx0) * (my1 - my0)
            val px = FloatArray(maxPts)
            val py = FloatArray(maxPts)
            val pw = IntArray(maxPts)
            var np = 0
            val cx = w * 0.5f
            val cy = h * 0.5f
            for (yy in my0 until my1) {
                val rowOff = yy * w
                for (xx in mx0 until mx1) {
                    val v = gray[rowOff + xx]
                    if (v < thresh) {
                        px[np] = xx - cx
                        py[np] = yy - cy
                        pw[np] = thresh - v
                        np++
                    }
                }
            }
            if (np < 80) return 0f

            val diagPad = (max(w, h) * 0.30f).toInt() + 48
            val bins = LongArray(h + diagPad * 2)
            val off = h / 2 + diagPad

            fun energy(deg: Float): Double {
                bins.fill(0L)
                val rad = deg * (PI / 180.0)
                val ca = cos(rad).toFloat()
                val sa = sin(rad).toFloat()
                for (i in 0 until np) {
                    val r = (py[i] * ca - px[i] * sa).roundToInt() + off
                    if (r in bins.indices) bins[r] += pw[i]
                }
                var sum = 0.0
                for (i in 1 until bins.size) {
                    val d = (bins[i] - bins[i - 1]).toDouble()
                    sum += d * d
                }
                return sum
            }

            val zeroEnergy = energy(0f)
            if (zeroEnergy <= 0.0) return 0f
            var bestDeg = 0f
            var bestEnergy = zeroEnergy

            // Stage 1: Coarse 1° sweep over ±15°
            val maxCoarse = MAX_SKEW_DEG.toInt()
            for (d in -maxCoarse..maxCoarse) {
                if (d == 0) continue
                val e = energy(d.toFloat())
                if (e > bestEnergy) {
                    bestEnergy = e
                    bestDeg = d.toFloat()
                }
            }
            // Stage 2: Medium 0.25° sweep around best coarse angle
            val midCenter = bestDeg
            val midSteps = floatArrayOf(-0.75f, -0.5f, -0.25f, 0.25f, 0.5f, 0.75f)
            for (step in midSteps) {
                val cand = midCenter + step
                if (abs(cand) > MAX_SKEW_DEG) continue
                val e = energy(cand)
                if (e > bestEnergy) {
                    bestEnergy = e
                    bestDeg = cand
                }
            }
            // Stage 3: Fine 0.1° sweep around best medium angle
            val fineCenter = bestDeg
            val fineSteps = floatArrayOf(-0.2f, -0.1f, 0.1f, 0.2f)
            for (step in fineSteps) {
                val cand = fineCenter + step
                if (abs(cand) > MAX_SKEW_DEG) continue
                val e = energy(cand)
                if (e > bestEnergy) {
                    bestEnergy = e
                    bestDeg = cand
                }
            }

            return if (abs(bestDeg) >= MIN_SKEW_DEG && bestEnergy >= zeroEnergy * MIN_SKEW_GAIN) {
                bestDeg
            } else {
                0f
            }
        }

        /**
         * Maps a word bounding box detected on a bitmap rotated by `-skewDeg` back into the
         * un-rotated coordinate space so searchable PDF overlays remain aligned with the page image.
         */
        internal fun unrotateRect(rect: Rect, skewDeg: Float, width: Int, height: Int): Rect {
            val cx = width * 0.5f
            val cy = height * 0.5f
            val rad = skewDeg * (PI / 180.0)
            val ca = cos(rad).toFloat()
            val sa = sin(rad).toFloat()
            val rcx = (rect.left + rect.right) * 0.5f - cx
            val rcy = (rect.top + rect.bottom) * 0.5f - cy
            val origCx = cx + rcx * ca - rcy * sa
            val origCy = cy + rcx * sa + rcy * ca
            val hw = rect.width() * 0.5f
            val hh = rect.height() * 0.5f
            val l = (origCx - hw).roundToInt().coerceIn(0, max(0, width - 1))
            val t = (origCy - hh).roundToInt().coerceIn(0, max(0, height - 1))
            val r = (origCx + hw).roundToInt().coerceIn(l, width)
            val b = (origCy + hh).roundToInt().coerceIn(t, height)
            return Rect(l, t, r, b)
        }

        private fun luma(c: Int): Int =
            (((c ushr 16) and 0xFF) * 77 + ((c ushr 8) and 0xFF) * 150 + (c and 0xFF) * 29) ushr 8

        /**
         * Smooth sigmoidal contrast curve centered at 65% luminance (contrast=6.0) matching the
         * measured soft adaptive pass; boosts faded ink separation while keeping anti-aliased edges.
         */
        private fun buildSoftSigmoidalLut(): IntArray {
            val alpha = 6.0
            val beta = 0.65
            fun sig(x: Double): Double = 1.0 / (1.0 + exp(alpha * (beta - x)))
            val s0 = sig(0.0)
            val s1 = sig(1.0)
            val span = s1 - s0
            return IntArray(256) { v ->
                val norm = (sig(v / 255.0) - s0) / span
                (norm * 255.0).roundToInt().coerceIn(0, 255)
            }
        }

        private fun buildGentleLut(hist: IntArray, total: Long): IntArray {
            val lut = IntArray(256) { it }
            if (total <= 0L) return lut
            fun pct(p: Double): Int {
                val target = (total * p).toLong()
                var run = 0L
                for (v in 0 until 256) {
                    run += hist[v]
                    if (run > target) return v
                }
                return 255
            }
            val lo = pct(0.03).coerceAtMost(110)
            val hi = pct(0.95).coerceAtLeast(180)
            if (hi - lo < 40) return lut
            for (v in 0 until 256) {
                lut[v] = ((v - lo) * 255 / (hi - lo)).coerceIn(0, 255)
            }
            return lut
        }

        private fun downsampleLuma(b: Bitmap, f: Int, sw: Int, sh: Int): IntArray {
            val w = b.width
            val h = b.height
            val sum = IntArray(sw * sh)
            val cnt = IntArray(sw * sh)
            val px = IntArray(w * BAND)
            var y = 0
            while (y < h) {
                val rows = min(BAND, h - y)
                b.getPixels(px, 0, w, 0, y, w, rows)
                for (r in 0 until rows) {
                    val so = ((y + r) / f) * sw
                    val po = r * w
                    for (x in 0 until w) {
                        val k = so + x / f
                        sum[k] += luma(px[po + x])
                        cnt[k]++
                    }
                }
                y += BAND
            }
            for (i in sum.indices) sum[i] = if (cnt[i] == 0) 255 else sum[i] / cnt[i]
            return sum
        }

        private fun dilate(a: IntArray, w: Int, h: Int, r: Int): IntArray {
            val t = IntArray(w * h)
            val out = IntArray(w * h)
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    var m = 0
                    val end = min(w - 1, x + r)
                    for (k in max(0, x - r)..end) m = max(m, a[row + k])
                    t[row + x] = m
                }
            }
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var m = 0
                    val end = min(h - 1, y + r)
                    for (k in max(0, y - r)..end) m = max(m, t[k * w + x])
                    out[y * w + x] = m
                }
            }
            return out
        }

        private fun boxMean(a: IntArray, w: Int, h: Int, r: Int): IntArray {
            val ii = IntArray((w + 1) * (h + 1))
            for (y in 0 until h) {
                var rs = 0
                for (x in 0 until w) {
                    rs += a[y * w + x]
                    ii[(y + 1) * (w + 1) + x + 1] = ii[y * (w + 1) + x + 1] + rs
                }
            }
            val out = IntArray(w * h)
            for (y in 0 until h) {
                val y0 = max(0, y - r)
                val y1 = min(h, y + r + 1)
                for (x in 0 until w) {
                    val x0 = max(0, x - r)
                    val x1 = min(w, x + r + 1)
                    val s = ii[y1 * (w + 1) + x1] - ii[y0 * (w + 1) + x1] - ii[y1 * (w + 1) + x0] + ii[y0 * (w + 1) + x0]
                    out[y * w + x] = s / ((y1 - y0) * (x1 - x0))
                }
            }
            return out
        }

        private class UpSampler(w: Int, private val f: Int, private val sw: Int, private val sh: Int) {
            private val x0 = IntArray(w)
            private val x1 = IntArray(w)
            private val wx = IntArray(w)
            private var ry0 = 0
            private var ry1 = 0
            private var wy = 0

            init {
                for (x in 0 until w) {
                    val s = (x + 0.5f) / f - 0.5f
                    val i = floor(s).toInt()
                    wx[x] = ((s - i) * 256f).roundToInt()
                    x0[x] = i.coerceIn(0, sw - 1)
                    x1[x] = (i + 1).coerceIn(0, sw - 1)
                }
            }

            fun row(y: Int) {
                val s = (y + 0.5f) / f - 0.5f
                val i = floor(s).toInt()
                wy = ((s - i) * 256f).roundToInt()
                ry0 = i.coerceIn(0, sh - 1) * sw
                ry1 = (i + 1).coerceIn(0, sh - 1) * sw
            }

            fun at(m: IntArray, x: Int): Int {
                val a = m[ry0 + x0[x]]
                val b = m[ry0 + x1[x]]
                val c = m[ry1 + x0[x]]
                val d = m[ry1 + x1[x]]
                val top = a * 256 + (b - a) * wx[x]
                val bot = c * 256 + (d - c) * wx[x]
                return (top * 256 + (bot - top) * wy) shr 16
            }
        }
    }
}
