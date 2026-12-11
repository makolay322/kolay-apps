package io.github.makolay322.scan.pdf

import io.github.makolay322.scan.ocr.OcrPage
import java.io.IOException
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.max

/**
 * Minimal streaming PDF 1.4 writer: embeds each page JPEG directly (DCTDecode) and optionally
 * writes an invisible OCR text layer (render mode 3) using a Type0 /Identity-H composite CIDFont
 * with a 2-byte ToUnicode CMap.
 *
 * Supports up to 65,534 distinct Unicode code points per document, preserving exact text extraction
 * for Latin, Turkish, Cyrillic, Arabic, Devanagari, Chinese (CJK), Japanese, and mixed scripts.
 */
class SearchablePdfWriter(private val out: OutputStream) {
    private var pos = 0L
    private val offsets = mutableListOf<Long>()
    private val pageIds = mutableListOf<Int>()
    private val codePointToCid = LinkedHashMap<Int, Int>()
    private var nextCid = 1

    init {
        repeat(RESERVED_OBJECTS) { offsets.add(0L) }
        raw("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n".toByteArray(StandardCharsets.ISO_8859_1))
    }

    private fun raw(bytes: ByteArray) {
        out.write(bytes)
        pos += bytes.size
    }

    private fun str(s: String) = raw(s.toByteArray(StandardCharsets.ISO_8859_1))

    private fun alloc(): Int {
        offsets.add(0L)
        return offsets.size
    }

    private fun begin(id: Int) {
        offsets[id - 1] = pos
        str("$id 0 obj\n")
    }

    private fun fmt(v: Float): String = String.format(Locale.ROOT, "%.2f", v)

    @Throws(IOException::class)
    fun addPage(jpeg: ByteArray, imgWidth: Int, imgHeight: Int, ocr: OcrPage? = null) {
        val k = LONG_SIDE_PT / max(1, max(imgWidth, imgHeight)).toFloat()
        val pw = imgWidth * k
        val ph = imgHeight * k
        val pageObj = alloc()
        val imgObj = alloc()
        val contentObj = alloc()
        pageIds.add(pageObj)

        begin(imgObj)
        str(
            "<< /Type /XObject /Subtype /Image /Width $imgWidth /Height $imgHeight" +
                " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n",
        )
        raw(jpeg)
        str("\nendstream\nendobj\n")

        val hasText = ocr != null && ocr.words.isNotEmpty() && ocr.width > 0 && ocr.height > 0
        val cs = StringBuilder()
        cs.append("q ").append(fmt(pw)).append(" 0 0 ").append(fmt(ph)).append(" 0 0 cm /Im0 Do Q\n")
        if (hasText) {
            val sx = pw / ocr.width.toFloat()
            val sy = ph / ocr.height.toFloat()
            cs.append("BT 3 Tr /F1 1 Tf\n")
            for (word in ocr.words) {
                val (hex, glyphCount) = encodeWord(word.text)
                if (glyphCount <= 0 || hex.isEmpty()) continue
                val bw = max(1f, word.width * sx)
                val bh = max(1f, word.height * sy)
                val x = word.left * sx
                val y = ph - word.bottom * sy + bh * 0.15f
                val hs = bw / (glyphCount * 0.5f)
                cs.append(fmt(hs)).append(" 0 0 ").append(fmt(bh)).append(' ')
                    .append(fmt(x)).append(' ').append(fmt(y))
                    .append(" Tm <").append(hex).append("> Tj\n")
            }
            cs.append("ET\n")
        }
        val contentBytes = cs.toString().toByteArray(StandardCharsets.ISO_8859_1)
        begin(contentObj)
        str("<< /Length ${contentBytes.size} >>\nstream\n")
        raw(contentBytes)
        str("\nendstream\nendobj\n")

        begin(pageObj)
        val fontEntry = if (hasText) " /Font << /F1 $FONT 0 R >>" else ""
        str(
            "<< /Type /Page /Parent $PAGES 0 R /MediaBox [0 0 ${fmt(pw)} ${fmt(ph)}]" +
                " /Resources << /XObject << /Im0 $imgObj 0 R >>$fontEntry >> /Contents $contentObj 0 R >>\nendobj\n",
        )
    }

    /**
     * Encodes [word] plus a trailing space as 2-byte big-endian CIDs (4 hex chars per code point).
     * Right-to-left runs (e.g. Arabic) are converted to visual LTR order using [java.text.Bidi] so
     * PDF viewers and text extractors align glyphs with the scanned word and recover logical order.
     * Returns (hexString, visibleGlyphCountExcludingTrailingSpace).
     */
    private fun encodeWord(word: String): Pair<String, Int> {
        val visualCps = toVisualCodePoints(word)
        val sb = StringBuilder()
        var glyphs = 0
        for (cp in visualCps) {
            val mappedCp = if (Character.isWhitespace(cp)) 0x20 else cp
            val cid = cidFor(mappedCp)
            sb.append(String.format(Locale.ROOT, "%04X", cid))
            glyphs++
        }
        if (glyphs > 0) {
            val spaceCid = cidFor(0x20)
            sb.append(String.format(Locale.ROOT, "%04X", spaceCid))
        }
        return sb.toString() to glyphs
    }

    private fun toVisualCodePoints(word: String): IntArray {
        var hasRtl = false
        for (i in word.indices) {
            val dir = Character.getDirectionality(word[i])
            if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
            ) {
                hasRtl = true
                break
            }
        }
        if (!hasRtl) return stringToCodePoints(word)
        val bidi = java.text.Bidi(word, java.text.Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT)
        val runCount = bidi.runCount
        val levels = ByteArray(runCount) { bidi.getRunLevel(it).toByte() }
        val runs = Array(runCount) { it }
        java.text.Bidi.reorderVisually(levels, 0, runs, 0, runCount)
        val out = ArrayList<Int>(word.length)
        for (runIdx in runs) {
            val start = bidi.getRunStart(runIdx)
            val limit = bidi.getRunLimit(runIdx)
            val cps = stringToCodePoints(word.substring(start, limit))
            if ((bidi.getRunLevel(runIdx) and 1) == 1) {
                for (i in cps.lastIndex downTo 0) out.add(cps[i])
            } else {
                for (cp in cps) out.add(cp)
            }
        }
        return IntArray(out.size) { out[it] }
    }

    private fun stringToCodePoints(s: String): IntArray {
        val out = ArrayList<Int>(s.length)
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            out.add(cp)
            i += Character.charCount(cp)
        }
        return IntArray(out.size) { out[it] }
    }

    private fun cidFor(codePoint: Int): Int {
        codePointToCid[codePoint]?.let { return it }
        if (nextCid <= 0xFFFE) {
            val cid = nextCid++
            codePointToCid[codePoint] = cid
            return cid
        }
        return codePointToCid[0x3F] ?: 0x0001
    }

    @Throws(IOException::class)
    fun finish() {
        if (pageIds.isEmpty()) throw IOException("No pages to write")

        begin(CATALOG)
        str("<< /Type /Catalog /Pages $PAGES 0 R >>\nendobj\n")

        val kids = pageIds.joinToString(" ") { "$it 0 R" }
        begin(PAGES)
        str("<< /Type /Pages /Count ${pageIds.size} /Kids [$kids] >>\nendobj\n")

        begin(FONT)
        str(
            "<< /Type /Font /Subtype /Type0 /BaseFont /KolayInvisible" +
                " /Encoding /Identity-H /DescendantFonts [$CIDFONT 0 R] /ToUnicode $TOUNICODE 0 R >>\nendobj\n",
        )

        begin(CIDFONT)
        str(
            "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /KolayInvisible" +
                " /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >>" +
                " /FontDescriptor $FONTDESC 0 R /DW 500 >>\nendobj\n",
        )

        begin(FONTDESC)
        str(
            "<< /Type /FontDescriptor /FontName /KolayInvisible /Flags 4" +
                " /FontBBox [0 -200 1000 800] /ItalicAngle 0 /Ascent 800 /Descent -200" +
                " /CapHeight 700 /StemV 80 >>\nendobj\n",
        )

        val entries = buildList {
            if (codePointToCid.isEmpty()) {
                add("<0001> <0020>")
            } else {
                for ((cp, cid) in codePointToCid) {
                    add(String.format(Locale.ROOT, "<%04X> <%s>", cid, toUtf16BeHex(cp)))
                }
            }
        }
        val cmap = StringBuilder()
        cmap.append("/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n")
            .append("/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n")
            .append("/CMapName /Adobe-Identity-UCS def\n/CMapType 2 def\n")
            .append("1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n")
        var idx = 0
        while (idx < entries.size) {
            val chunk = entries.subList(idx, minOf(entries.size, idx + 100))
            cmap.append(chunk.size).append(" beginbfchar\n")
            for (line in chunk) cmap.append(line).append('\n')
            cmap.append("endbfchar\n")
            idx += 100
        }
        cmap.append("endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend\n")
        val cmapBytes = cmap.toString().toByteArray(StandardCharsets.ISO_8859_1)
        begin(TOUNICODE)
        str("<< /Length ${cmapBytes.size} >>\nstream\n")
        raw(cmapBytes)
        str("\nendstream\nendobj\n")

        begin(INFO)
        str("<< /Producer (Kolay Scan) >>\nendobj\n")

        val xrefPos = pos
        val xref = StringBuilder()
        xref.append("xref\n0 ").append(offsets.size + 1).append("\n0000000000 65535 f \n")
        for (o in offsets) {
            xref.append(String.format(Locale.ROOT, "%010d 00000 n \n", o))
        }
        xref.append("trailer\n<< /Size ").append(offsets.size + 1)
            .append(" /Root ").append(CATALOG).append(" 0 R /Info ").append(INFO)
            .append(" 0 R >>\nstartxref\n").append(xrefPos).append("\n%%EOF\n")
        str(xref.toString())
        out.flush()
    }

    companion object {
        private const val LONG_SIDE_PT = 842f
        private const val CATALOG = 1
        private const val PAGES = 2
        private const val FONT = 3
        private const val CIDFONT = 4
        private const val FONTDESC = 5
        private const val TOUNICODE = 6
        private const val INFO = 7
        private const val RESERVED_OBJECTS = 7

        internal fun toUtf16BeHex(codePoint: Int): String {
            return if (codePoint <= 0xFFFF) {
                String.format(Locale.ROOT, "%04X", codePoint)
            } else {
                val chars = Character.toChars(codePoint)
                String.format(Locale.ROOT, "%04X%04X", chars[0].code, chars[1].code)
            }
        }
    }
}
