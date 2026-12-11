package io.github.makolay322.scan.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.Closeable
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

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
 * On-device Tesseract OCR wrapper. One instance per recognition job (not thread-safe).
 */
class OcrEngine(
    tessManager: TessDataManager,
    languageCodes: List<String>,
) : Closeable {
    private var api: TessBaseAPI?

    init {
        val clean = languageCodes.distinct().filter { tessManager.isInstalled(it) }
        if (clean.isEmpty()) throw IOException("OCR language data is not installed")
        val combo = clean.joinToString("+")
        val tess = TessBaseAPI()
        if (!tess.init(tessManager.tessDataParent.absolutePath, combo)) {
            tess.recycle()
            throw IOException("Failed to initialize Tesseract for $combo")
        }
        tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
        tess.setVariable("user_defined_dpi", "300")
        api = tess
    }

    fun recognizePage(bitmap: Bitmap): OcrPage {
        val tess = api ?: throw IOException("OCR engine closed")
        val prepared = prepare(bitmap)
        try {
            tess.setImage(prepared)
            val fullText = tess.utF8Text?.trim().orEmpty()
            val words = mutableListOf<OcrWord>()
            val iter = tess.resultIterator
            if (iter != null) {
                try {
                    iter.begin()
                    do {
                        val word = iter.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim()
                        if (word.isNullOrEmpty()) continue
                        val rect = iter.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                        if (rect != null && rect.width() > 0 && rect.height() > 0) {
                            words.add(OcrWord(word, rect))
                        }
                    } while (iter.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
                } finally {
                    iter.delete()
                }
            }
            tess.clear()
            return OcrPage(
                text = fullText,
                words = words,
                width = prepared.width,
                height = prepared.height,
            )
        } finally {
            prepared.recycle()
        }
    }

    override fun close() {
        api?.recycle()
        api = null
    }

    companion object {
        const val MAX_SIDE = 2400

        fun prepare(src: Bitmap, maxSide: Int = MAX_SIDE): Bitmap {
            val m = max(src.width, src.height)
            val k = if (m > maxSide) maxSide / m.toFloat() else 1f
            val w = max(1, (src.width * k).roundToInt())
            val h = max(1, (src.height * k).roundToInt())
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cm = ColorMatrix().apply { setSaturation(0f) }
            val c = 1.25f
            val off = -(0.125f * 255f)
            cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, off,
                        0f, c, 0f, 0f, off,
                        0f, 0f, c, 0f, off,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(cm)
            }
            val cv = Canvas(out)
            cv.scale(w / src.width.toFloat(), h / src.height.toFloat())
            cv.drawBitmap(src, 0f, 0f, paint)
            return out
        }
    }
}
