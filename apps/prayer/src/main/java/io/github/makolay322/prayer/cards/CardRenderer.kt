package io.github.makolay322.prayer.cards

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import java.util.Locale
import kotlin.math.max
import io.github.makolay322.core.ui.R as CoreR

/** What the card celebrates; [topics] steer the hadith choice. */
enum class Occasion(val topics: List<String>) {
    FRIDAY(listOf("friday", "salawat", "quran")),
    RAMADAN(listOf("ramadan", "fasting", "qadr")),
    KANDIL(listOf("repentance", "night_prayer", "dua", "salawat")),
    EVE(listOf("dua", "charity", "fasting")),
    EID(listOf("eid", "charity", "kindness", "parents")),
    GENERAL(listOf("general", "kindness")),
}

data class CardContent(
    val occasion: Occasion,
    val title: String,
    /** Translation; empty when the card is Arabic only. */
    val text: String,
    /** Arabic original; empty to leave it out. */
    val arabic: String,
    /** "Bukhari 6018" */
    val source: String,
    val locale: Locale,
)

/**
 * Greeting cards drawn with flat shapes only (no gradients, glow or shadows), built from the design
 * alphabet: arch, bowl, ring, dot, quarter. The same seed gives the same colours.
 * The header, body and footer each have a fixed area on the landscape canvas.
 */
object CardRenderer {
    const val WIDTH = 1800
    const val HEIGHT = 1200

    private const val MARGIN = 72f
    private const val PANEL_PAD = 56f
    private const val MAX_TEXT = 62f
    private const val MIN_TEXT = 14f
    private const val HEADER = 320f
    private const val FOOTER = 166f

    private class Scheme(val bg: Int, val shape: Int, val accent: Int, val panel: Int, val ink: Int, val title: Int)

    private fun c(v: Long) = v.toInt()

    private val schemes = listOf(
        Scheme(c(0xFF3F1D40), c(0xFF572A57), c(0xFFF7D178), c(0xFFF6F1E8), c(0xFF2A2119), c(0xFFF6F1E8)),
        Scheme(c(0xFF1F6149), c(0xFF2F8062), c(0xFFF7D178), c(0xFFF6F1E8), c(0xFF2A2119), c(0xFFF6F1E8)),
        Scheme(c(0xFF27538F), c(0xFF376FB8), c(0xFFF7D178), c(0xFFF6F1E8), c(0xFF2A2119), c(0xFFF6F1E8)),
        Scheme(c(0xFF12616E), c(0xFF1C8090), c(0xFFF7D178), c(0xFFF6F1E8), c(0xFF2A2119), c(0xFFF6F1E8)),
        Scheme(c(0xFF912C38), c(0xFFBC3F4C), c(0xFFF7D178), c(0xFFF6F1E8), c(0xFF2A2119), c(0xFFF6F1E8)),
        Scheme(c(0xFFF7D178), c(0xFFE2A42B), c(0xFF3F1D40), c(0xFFFFFDF8), c(0xFF2A2119), c(0xFF3F1D40)),
    )

    private class Block(val layout: StaticLayout, val gapAfter: Float)

    fun render(context: Context, content: CardContent, seed: Long): Bitmap {
        val scheme = schemes[Math.floorMod(seed, schemes.size.toLong()).toInt()]
        val textWidth = (WIDTH - 2 * MARGIN - 2 * PANEL_PAD).toInt()
        val sora = runCatching { ResourcesCompat.getFont(context, CoreR.font.sora_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = scheme.title
            textLocale = content.locale
            // Sora has Latin glyphs only; other scripts use the system's bold face.
            typeface = if (content.title.all { it.code < 0x250 || it.isWhitespace() || it in "’‘'-" }) sora else Typeface.DEFAULT_BOLD
        }
        val title = fitTitle(content.title, titlePaint, (WIDTH - 2 * MARGIN).toInt())

        val sourcePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = scheme.ink
            alpha = 190
            textSize = 32f
            textLocale = content.locale
        }
        val source = layout(content.source, sourcePaint, textWidth, 1.1f)

        val panelTop = HEADER
        val available = HEIGHT - panelTop - FOOTER - 2 * PANEL_PAD - source.height - 40f
        var size = MAX_TEXT
        var blocks = blocks(content, size, textWidth, scheme)
        while (size > MIN_TEXT && height(blocks) > available) {
            size -= 2f
            blocks = blocks(content, size, textWidth, scheme)
        }
        val textHeight = height(blocks)
        val scale = minOf(1f, available / textHeight.coerceAtLeast(1f))

        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(scheme.bg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        canvas.save()
        canvas.scale(0.7f, 0.7f, WIDTH / 2f, 0f)
        drawMotif(canvas, paint, content.occasion, scheme)
        canvas.restore()
        canvas.save()
        canvas.translate(MARGIN, 232f - title.height / 2f)
        title.draw(canvas)
        canvas.restore()

        val panel = RectF(MARGIN, panelTop, WIDTH - MARGIN, HEIGHT - FOOTER)
        paint.color = scheme.panel
        canvas.drawRoundRect(panel, 48f, 48f, paint)

        // Text block centred in the panel above the source line.
        canvas.save()
        canvas.translate(WIDTH / 2f, panel.top + PANEL_PAD + max(0f, (available - scale * textHeight) / 2f))
        canvas.scale(scale, scale)
        canvas.translate(-textWidth / 2f, 0f)
        for (block in blocks) {
            block.layout.draw(canvas)
            canvas.translate(0f, block.layout.height + block.gapAfter)
        }
        canvas.restore()
        canvas.save()
        canvas.translate(MARGIN + PANEL_PAD, panel.bottom - PANEL_PAD - source.height)
        source.draw(canvas)
        canvas.restore()

        drawFooter(canvas, paint, HEIGHT.toFloat(), scheme)
        return bitmap
    }

    private fun fitTitle(text: String, paint: TextPaint, width: Int): StaticLayout {
        var size = 76f
        while (true) {
            paint.textSize = size
            val l = layout(text, paint, width, 1.05f)
            if (size <= 12f || (l.lineCount <= 2 && l.height <= 144)) return l
            size -= 4f
        }
    }

    private fun blocks(content: CardContent, size: Float, width: Int, scheme: Scheme): List<Block> {
        val out = mutableListOf<Block>()
        if (content.arabic.isNotBlank()) {
            val alone = content.text.isBlank()
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = scheme.ink
                textLocale = Locale.forLanguageTag("ar")
                textSize = if (alone) size * 1.1f else size * 0.92f
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            }
            out += Block(layout(content.arabic, paint, width, 1.15f), if (alone) 0f else size * 0.8f)
        }
        if (content.text.isNotBlank()) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = scheme.ink
                textLocale = content.locale
                textSize = size
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            }
            out += Block(layout(content.text, paint, width, 1.12f), 0f)
        }
        return out
    }

    private fun height(blocks: List<Block>) = blocks.sumOf { (it.layout.height + it.gapAfter).toDouble() }.toFloat()

    /** Centred; direction follows the first strong character, so Arabic is laid out right to left. */
    private fun layout(text: String, paint: TextPaint, width: Int, spacing: Float): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(0f, spacing)
            .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setIncludePad(true)
            .build()

    private fun crescent(canvas: Canvas, paint: Paint, cx: Float, cy: Float, r: Float, color: Int) {
        val outer = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val inner = Path().apply { addCircle(cx + r * 0.45f, cy - r * 0.25f, r * 0.8f, Path.Direction.CW) }
        outer.op(inner, Path.Op.DIFFERENCE)
        paint.color = color
        canvas.drawPath(outer, paint)
    }

    private fun arch(canvas: Canvas, paint: Paint, left: Float, top: Float, width: Float, bottom: Float) {
        val path = Path().apply {
            moveTo(left, bottom)
            lineTo(left, top + width / 2)
            arcTo(RectF(left, top, left + width, top + width), 180f, 180f)
            lineTo(left + width, bottom)
            close()
        }
        canvas.drawPath(path, paint)
    }

    /** One sign per occasion in the header, mirrored about the centre line. */
    private fun drawMotif(canvas: Canvas, paint: Paint, occasion: Occasion, s: Scheme) {
        val cx = WIDTH / 2f
        when (occasion) {
            Occasion.FRIDAY -> {
                paint.color = s.shape
                arch(canvas, paint, cx - 190f, 90f, 100f, 200f)
                arch(canvas, paint, cx + 90f, 90f, 100f, 200f)
                paint.color = s.accent
                arch(canvas, paint, cx - 70f, 52f, 140f, 200f)
            }
            Occasion.RAMADAN -> {
                crescent(canvas, paint, cx - 14f, 126f, 82f, s.accent)
                paint.color = s.accent
                canvas.drawCircle(cx + 68f, 92f, 20f, paint)
            }
            Occasion.KANDIL -> {
                // Five lamps: dots under arches, the middle one lit.
                for (i in -2..2) {
                    val x = cx + i * 120f
                    val top = 70f + kotlin.math.abs(i) * 18f
                    paint.color = s.shape
                    arch(canvas, paint, x - 40f, top, 80f, top + 110f)
                    paint.color = s.accent
                    canvas.drawCircle(x, top + 62f, if (i == 0) 24f else 16f, paint)
                }
            }
            Occasion.EVE, Occasion.EID -> {
                crescent(canvas, paint, cx, 128f, 76f, s.accent)
                paint.color = s.shape
                for (side in listOf(-1, 1)) {
                    canvas.drawCircle(cx + side * 170f, 128f, 34f, paint)
                    canvas.drawCircle(cx + side * 270f, 128f, 22f, paint)
                }
            }
            Occasion.GENERAL -> {
                // Four quarters around a gap.
                val r = 64f
                val g = 10f
                paint.color = s.accent
                canvas.drawArc(RectF(cx - g - r, 128f - g - r, cx - g + r, 128f - g + r), 180f, 90f, true, paint)
                canvas.drawArc(RectF(cx + g - r, 128f + g - r, cx + g + r, 128f + g + r), 0f, 90f, true, paint)
                paint.color = s.shape
                canvas.drawArc(RectF(cx + g - r, 128f - g - r, cx + g + r, 128f - g + r), 270f, 90f, true, paint)
                canvas.drawArc(RectF(cx - g - r, 128f + g - r, cx - g + r, 128f + g + r), 90f, 90f, true, paint)
            }
        }
    }

    /** A plain skyline: dome between two minarets, standing on the bottom edge. */
    private fun drawFooter(canvas: Canvas, paint: Paint, bottom: Float, s: Scheme) {
        val cx = WIDTH / 2f
        paint.color = s.shape
        canvas.drawRect(0f, bottom - 36f, WIDTH.toFloat(), bottom, paint)
        arch(canvas, paint, cx - 70f, bottom - 120f, 140f, bottom)
        arch(canvas, paint, cx - 170f, bottom - 80f, 80f, bottom)
        arch(canvas, paint, cx + 90f, bottom - 80f, 80f, bottom)
        arch(canvas, paint, cx - 252f, bottom - 118f, 28f, bottom)
        arch(canvas, paint, cx + 224f, bottom - 118f, 28f, bottom)
        paint.color = s.accent
        canvas.drawCircle(cx, bottom - 133f, 9f, paint)
    }
}
