package io.github.makolay322.scan.ocr

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin multi-pass OCR word-box alignment, weighted majority voting, missing-word recovery,
 * and line-aware text reconstruction. Anchor bounding boxes are always preserved so searchable PDF
 * invisible text layers remain aligned with the page image.
 */
internal object OcrVoting {

    data class PassWord(
        val text: String,
        val confidence: Float,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val paraIndex: Int = 0,
        val lineIndex: Int = 0,
    ) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    data class PassResult(
        val words: List<PassWord>,
        val width: Int,
        val height: Int,
        val rawText: String = "",
    )

    private data class NormWord(
        val word: PassWord,
        val nx0: Float,
        val ny0: Float,
        val nx1: Float,
        val ny1: Float,
        val passIndex: Int,
    )

    private const val MATCH_IOU_THRESHOLD = 0.35f
    private const val EXTRA_OVERLAP_LIMIT = 0.25f
    private const val EXTRA_MIN_CONFIDENCE = 80f
    private const val MAJORITY_BONUS = 18f
    private const val MEAN_CONF_WEIGHT = 0.15f
    private const val CLEAN_BONUS = 4f
    private const val GARBAGE_PENALTY = 30f

    private val GARBAGE_CHARS = setOf('|', '~', '`', '^', '_', '\\', '{', '}', '<', '>', '§', '©', '®', '™', '¦', '¬', '±')

    fun isGarbageToken(text: String): Boolean {
        if (text.isEmpty()) return true
        if (text.length == 1 && !text[0].isLetterOrDigit()) return true
        var hasAlnum = false
        for (ch in text) {
            if (ch in GARBAGE_CHARS) return true
            if (ch.isLetterOrDigit()) hasAlnum = true
        }
        return !hasAlnum
    }

    fun isCleanToken(text: String): Boolean {
        if (text.length < 2) return false
        if (!text[0].isLetterOrDigit()) return false
        for (ch in text) {
            if (ch.isLetterOrDigit()) continue
            if (ch == '.' || ch == ',' || ch == ':' || ch == '/' || ch == '-' ||
                ch == '(' || ch == ')' || ch == '%' || ch == '+' || ch == '\'' || ch == '’'
            ) continue
            return false
        }
        return true
    }

    fun boxIoU(
        ax0: Float, ay0: Float, ax1: Float, ay1: Float,
        bx0: Float, by0: Float, bx1: Float, by1: Float,
    ): Float {
        val ix0 = max(ax0, bx0)
        val iy0 = max(ay0, by0)
        val ix1 = min(ax1, bx1)
        val iy1 = min(ay1, by1)
        if (ix1 <= ix0 || iy1 <= iy0) return 0f
        val inter = (ix1 - ix0) * (iy1 - iy0)
        val aArea = (ax1 - ax0) * (ay1 - ay0)
        val bArea = (bx1 - bx0) * (by1 - by0)
        val union = aArea + bArea - inter
        return if (union > 0f) inter / union else 0f
    }

    /**
     * Votes across one or more recognition passes.
     * [passes][0] acts as the anchor pass whose coordinate system and word boxes are preserved.
     */
    fun vote(passes: List<PassResult>, addMissingMinVotes: Int = 2): OcrPage {
        if (passes.isEmpty()) return OcrPage("", emptyList(), 0, 0)
        val anchor = passes[0]
        if (passes.size == 1) {
            val words = anchor.words.map { OcrWord(it.text, it.left, it.top, it.right, it.bottom) }
            val text = anchor.rawText.ifBlank { assembleText(anchor.words) }
            return OcrPage(text = text, words = words, width = anchor.width, height = anchor.height)
        }

        val aw = max(1, anchor.width).toFloat()
        val ah = max(1, anchor.height).toFloat()
        val anchorNorm = anchor.words.map { w ->
            NormWord(w, w.left / aw, w.top / ah, w.right / aw, w.bottom / ah, 0)
        }
        val candidatesPerAnchor = Array(anchorNorm.size) { idx ->
            ArrayList<PassWord>(passes.size).apply { add(anchorNorm[idx].word) }
        }
        val extraPool = ArrayList<NormWord>()

        for (pi in 1 until passes.size) {
            val pass = passes[pi]
            val pw = max(1, pass.width).toFloat()
            val ph = max(1, pass.height).toFloat()
            val matchedBestByAnchor = HashMap<Int, PassWord>()
            val usedOther = BooleanArray(pass.words.size)

            for (oi in pass.words.indices) {
                val ow = pass.words[oi]
                val ox0 = ow.left / pw
                val oy0 = ow.top / ph
                val ox1 = ow.right / pw
                val oy1 = ow.bottom / ph
                val ocy = (oy0 + oy1) * 0.5f
                val oh = max(1e-6f, oy1 - oy0)

                var bestBi = -1
                var bestIou = 0f
                for (bi in anchorNorm.indices) {
                    val bw = anchorNorm[bi]
                    val bcy = (bw.ny0 + bw.ny1) * 0.5f
                    val bh = max(1e-6f, bw.ny1 - bw.ny0)
                    if (abs(ocy - bcy) > max(oh, bh) * 1.2f) continue
                    val iou = boxIoU(bw.nx0, bw.ny0, bw.nx1, bw.ny1, ox0, oy0, ox1, oy1)
                    if (iou >= MATCH_IOU_THRESHOLD && iou > bestIou) {
                        bestIou = iou
                        bestBi = bi
                    }
                }
                if (bestBi >= 0) {
                    usedOther[oi] = true
                    val prev = matchedBestByAnchor[bestBi]
                    if (prev == null || ow.confidence > prev.confidence) {
                        matchedBestByAnchor[bestBi] = ow
                    }
                }
            }

            for ((bi, ow) in matchedBestByAnchor) {
                candidatesPerAnchor[bi].add(ow)
            }

            if (passes.size >= 3 && addMissingMinVotes > 0) {
                for (oi in pass.words.indices) {
                    if (usedOther[oi]) continue
                    val ow = pass.words[oi]
                    if (ow.confidence >= EXTRA_MIN_CONFIDENCE && !isGarbageToken(ow.text)) {
                        extraPool.add(NormWord(ow, ow.left / pw, ow.top / ph, ow.right / pw, ow.bottom / ph, pi))
                    }
                }
            }
        }

        val votedWords = ArrayList<PassWord>(anchorNorm.size + 16)
        val outNorms = ArrayList<NormWord>(anchorNorm.size + 16)

        for (bi in anchorNorm.indices) {
            val bw = anchorNorm[bi]
            val cands = candidatesPerAnchor[bi]
            val chosen = chooseBestText(cands)
            val updated = bw.word.copy(text = chosen.first, confidence = chosen.second)
            votedWords.add(updated)
            outNorms.add(bw.copy(word = updated))
        }

        // Recover words completely missed by the anchor when >= addMissingMinVotes secondary passes agree.
        if (passes.size >= 3 && addMissingMinVotes > 0 && extraPool.isNotEmpty()) {
            val clusters = ArrayList<MutableList<NormWord>>()
            for (ew in extraPool) {
                var placed = false
                for (cl in clusters) {
                    val rep = cl[0]
                    if (boxIoU(rep.nx0, rep.ny0, rep.nx1, rep.ny1, ew.nx0, ew.ny0, ew.nx1, ew.ny1) >= MATCH_IOU_THRESHOLD) {
                        cl.add(ew)
                        placed = true
                        break
                    }
                }
                if (!placed) clusters.add(mutableListOf(ew))
            }

            for (cl in clusters) {
                val rep = cl.maxByOrNull { it.word.confidence } ?: continue
                val overlapsExisting = outNorms.any { ex ->
                    boxIoU(rep.nx0, rep.ny0, rep.nx1, rep.ny1, ex.nx0, ex.ny0, ex.nx1, ex.ny1) >= EXTRA_OVERLAP_LIMIT
                }
                if (overlapsExisting) continue

                val distinctPasses = cl.map { it.passIndex }.toSet().size
                if (distinctPasses < addMissingMinVotes) continue

                val byText = HashMap<String, MutableList<Float>>()
                for (item in cl) {
                    byText.getOrPut(item.word.text) { mutableListOf() }.add(item.word.confidence)
                }
                val bestEntry = byText.entries.maxWithOrNull(
                    compareBy<Map.Entry<String, MutableList<Float>>> { it.value.size }
                        .thenBy { it.value.maxOrNull() ?: 0f },
                ) ?: continue

                if (bestEntry.value.size >= addMissingMinVotes && isCleanToken(bestEntry.key)) {
                    val l = (rep.nx0 * aw).roundToInt().coerceIn(0, max(0, anchor.width - 1))
                    val t = (rep.ny0 * ah).roundToInt().coerceIn(0, max(0, anchor.height - 1))
                    val r = (rep.nx1 * aw).roundToInt().coerceIn(l + 1, max(l + 1, anchor.width))
                    val b = (rep.ny1 * ah).roundToInt().coerceIn(t + 1, max(t + 1, anchor.height))
                    val (paraIdx, lineIdx) = inferLineIndices(votedWords, t, b)
                    val added = PassWord(
                        text = bestEntry.key,
                        confidence = bestEntry.value.maxOrNull() ?: rep.word.confidence,
                        left = l,
                        top = t,
                        right = r,
                        bottom = b,
                        paraIndex = paraIdx,
                        lineIndex = lineIdx,
                    )
                    votedWords.add(added)
                    outNorms.add(rep.copy(word = added))
                }
            }
        }

        val orderedForText = orderWordsForReading(votedWords)
        val ocrWords = orderedForText.map { OcrWord(it.text, it.left, it.top, it.right, it.bottom) }
        val text = assembleText(orderedForText)
        return OcrPage(
            text = text,
            words = ocrWords,
            width = anchor.width,
            height = anchor.height,
        )
    }

    internal fun chooseBestText(candidates: List<PassWord>): Pair<String, Float> {
        val groups = LinkedHashMap<String, MutableList<Float>>()
        for (c in candidates) {
            groups.getOrPut(c.text) { mutableListOf() }.add(c.confidence)
        }
        var bestText = candidates[0].text
        var bestConf = candidates[0].confidence
        var bestScore = Float.NEGATIVE_INFINITY
        for ((txt, confs) in groups) {
            var maxC = Float.NEGATIVE_INFINITY
            var sumC = 0f
            for (c in confs) {
                if (c > maxC) maxC = c
                sumC += c
            }
            val meanC = sumC / confs.size
            var score = maxC + (confs.size - 1) * MAJORITY_BONUS + meanC * MEAN_CONF_WEIGHT
            if (isGarbageToken(txt)) {
                score -= GARBAGE_PENALTY
            } else if (isCleanToken(txt)) {
                score += CLEAN_BONUS
            }
            if (score > bestScore) {
                bestScore = score
                bestText = txt
                bestConf = maxC
            }
        }
        return bestText to bestConf
    }

    private fun inferLineIndices(existing: List<PassWord>, top: Int, bottom: Int): Pair<Int, Int> {
        val cy = (top + bottom) * 0.5f
        val h = max(1, bottom - top).toFloat()
        var bestMatch: PassWord? = null
        var bestDy = Float.MAX_VALUE
        for (w in existing) {
            val wcy = (w.top + w.bottom) * 0.5f
            val dy = abs(cy - wcy)
            if (dy < max(h, w.height.toFloat()) * 0.7f && dy < bestDy) {
                bestDy = dy
                bestMatch = w
            }
        }
        if (bestMatch != null) return bestMatch.paraIndex to bestMatch.lineIndex
        val maxPara = existing.maxOfOrNull { it.paraIndex } ?: 0
        val maxLine = existing.maxOfOrNull { it.lineIndex } ?: 0
        return (maxPara + 1) to (maxLine + 1)
    }

    private fun orderWordsForReading(words: List<PassWord>): List<PassWord> {
        if (words.size <= 1) return words
        return words.sortedWith(
            compareBy<PassWord> { it.paraIndex }
                .thenBy { it.lineIndex }
                .thenBy { it.left },
        )
    }

    /**
     * Reconstructs readable plain text from line-grouped words, joining unambiguous line-end
     * hyphenations within the same paragraph (e.g. "Unter-\nsuchung" -> "Untersuchung") without
     * altering PDF word bounding boxes.
     */
    internal fun assembleText(words: List<PassWord>): String {
        if (words.isEmpty()) return ""
        data class LineBucket(val paraIndex: Int, val lineIndex: Int, val tokens: MutableList<String>)
        val lines = ArrayList<LineBucket>()
        for (w in words) {
            val last = lines.lastOrNull()
            if (last != null && last.paraIndex == w.paraIndex && last.lineIndex == w.lineIndex) {
                last.tokens.add(w.text)
            } else {
                lines.add(LineBucket(w.paraIndex, w.lineIndex, mutableListOf(w.text)))
            }
        }

        val sb = StringBuilder()
        var i = 0
        while (i < lines.size) {
            val cur = lines[i]
            if (i > 0) {
                val prev = lines[i - 1]
                if (cur.paraIndex != prev.paraIndex) {
                    sb.append("\n\n")
                } else {
                    sb.append('\n')
                }
            }
            var j = 0
            while (j < cur.tokens.size) {
                if (j > 0) sb.append(' ')
                val tok = cur.tokens[j]
                val isLastInLine = j == cur.tokens.lastIndex
                if (isLastInLine && i + 1 < lines.size && lines[i + 1].paraIndex == cur.paraIndex &&
                    shouldDeHyphenate(tok, lines[i + 1].tokens.firstOrNull())
                ) {
                    // Join across line break by stripping trailing hyphen and pulling next line's first token
                    sb.append(tok.dropLast(1))
                    val nextLine = lines[i + 1]
                    sb.append(nextLine.tokens.removeAt(0))
                    if (nextLine.tokens.isEmpty()) {
                        lines.removeAt(i + 1)
                    }
                } else {
                    sb.append(tok)
                }
                j++
            }
            i++
        }
        return sb.toString().trim()
    }

    internal fun shouldDeHyphenate(lineEndWord: String, nextLineFirstWord: String?): Boolean {
        if (nextLineFirstWord.isNullOrEmpty()) return false
        if (lineEndWord.length < 3) return false
        val last = lineEndWord.last()
        if (last != '-' && last != '\u00AD') return false
        val beforeHyphen = lineEndWord[lineEndWord.length - 2]
        if (!beforeHyphen.isLetter()) return false
        val nextFirst = nextLineFirstWord[0]
        return nextFirst.isLetter() && nextFirst.isLowerCase()
    }
}
