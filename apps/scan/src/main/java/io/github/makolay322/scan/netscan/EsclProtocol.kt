package io.github.makolay322.scan.netscan

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.Locale

/**
 * eSCL (AirScan / Mopria) XML parser and ScanSettings request builder.
 * Matches elements by local name with a namespace-aware XmlPullParser.
 */
object EsclProtocol {
    const val MIME_JPEG = "image/jpeg"
    const val MIME_PDF = "application/pdf"
    const val COLOR_RGB = "RGB24"
    const val COLOR_GRAY = "Grayscale8"
    // A4 in 300ths of an inch (8.27" x 11.69")
    const val A4_W_300 = 2480
    const val A4_H_300 = 3508

    data class InputCaps(
        val modes: MutableSet<String> = LinkedHashSet(),
        val formats: MutableSet<String> = LinkedHashSet(),
        var formatExt: Boolean = false,
        val dpis: MutableList<Int> = mutableListOf(),
        val ranges: MutableList<IntArray> = mutableListOf(),
        var maxW: Int = 0,
        var maxH: Int = 0,
    ) {
        fun supportsDpi(d: Int): Boolean {
            if (d in dpis) return true
            return ranges.any { r -> d >= r[0] && d <= r[1] && (r[2] <= 1 || (d - r[0]) % r[2] == 0) }
        }

        fun preferredFormat(): String? = when {
            formats.isEmpty() || MIME_JPEG in formats -> MIME_JPEG
            MIME_PDF in formats -> MIME_PDF
            else -> null
        }

        fun supportedDpis(candidates: List<Int> = listOf(150, 200, 300, 600)): List<Int> {
            val found = candidates.filter { supportsDpi(it) }
            return found.ifEmpty { dpis.sorted().ifEmpty { listOf(300) } }
        }
    }

    data class Capabilities(
        var version: String = "2.0",
        var model: String = "",
        var platen: InputCaps? = null,
        var adf: InputCaps? = null,
        var duplex: InputCaps? = null,
        var duplexOption: Boolean = false,
    ) {
        fun duplexInput(): InputCaps? = duplex ?: if (duplexOption) adf else null
    }

    data class Status(
        var state: String = "",
        var adfState: String = "",
    ) {
        fun isAdfEmpty(): Boolean = adfState == "ScannerAdfEmpty"
    }

    @Throws(IOException::class)
    private fun newParser(xml: ByteArray): XmlPullParser {
        return try {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            factory.newPullParser().apply { setInput(ByteArrayInputStream(xml), null) }
        } catch (e: XmlPullParserException) {
            throw IOException("Cannot parse eSCL XML", e)
        }
    }

    @Throws(IOException::class)
    fun parseCapabilities(xml: ByteArray): Capabilities {
        val c = Capabilities()
        val p = newParser(xml)
        var cur: InputCaps? = null
        var dx = 0
        var dy = 0
        var range: IntArray? = null
        var sawRoot = false
        try {
            var ev = p.next()
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.END_TAG) {
                    when (p.name) {
                        "PlatenInputCaps", "AdfSimplexInputCaps", "AdfDuplexInputCaps" -> cur = null
                        "DiscreteResolution" -> if (cur != null && dx > 0 && dx == dy && dx !in cur.dpis) cur.dpis.add(dx)
                        "XResolutionRange" -> {
                            val r = range
                            if (cur != null && r != null && r[0] > 0 && r[1] >= r[0]) cur.ranges.add(r)
                            range = null
                        }
                    }
                } else if (ev == XmlPullParser.START_TAG) {
                    val name = p.name
                    val depth = p.depth
                    when (name) {
                        "ScannerCapabilities" -> sawRoot = true
                        "PlatenInputCaps" -> { cur = InputCaps(); c.platen = cur }
                        "AdfSimplexInputCaps" -> { cur = InputCaps(); c.adf = cur }
                        "AdfDuplexInputCaps" -> { cur = InputCaps(); c.duplex = cur }
                        "Version" -> if (depth == 2) c.version = p.nextText().trim()
                        "MakeAndModel" -> if (depth == 2) c.model = p.nextText().trim()
                        "AdfOption" -> if (p.nextText().trim() == "Duplex") c.duplexOption = true
                        "DiscreteResolution" -> { dx = 0; dy = 0 }
                        "XResolutionRange" -> range = intArrayOf(0, 0, 1)
                        else -> if (cur != null) {
                            when (name) {
                                "ColorMode" -> cur.modes.add(p.nextText().trim())
                                "DocumentFormat" -> cur.formats.add(p.nextText().trim().lowercase(Locale.ROOT))
                                "DocumentFormatExt" -> {
                                    cur.formats.add(p.nextText().trim().lowercase(Locale.ROOT))
                                    cur.formatExt = true
                                }
                                "MaxWidth" -> cur.maxW = maxOf(cur.maxW, parseIntSafe(p.nextText()))
                                "MaxHeight" -> cur.maxH = maxOf(cur.maxH, parseIntSafe(p.nextText()))
                                "XResolution" -> dx = parseIntSafe(p.nextText())
                                "YResolution" -> dy = parseIntSafe(p.nextText())
                                "Min" -> range?.set(0, parseIntSafe(p.nextText()))
                                "Max" -> range?.set(1, parseIntSafe(p.nextText()))
                                "Step" -> range?.set(2, parseIntSafe(p.nextText()))
                            }
                        }
                    }
                }
                ev = p.next()
            }
        } catch (e: XmlPullParserException) {
            throw IOException("Invalid ScannerCapabilities XML", e)
        }
        if (!sawRoot) throw IOException("Missing ScannerCapabilities root")
        if (!Regex("\\d{1,2}\\.\\d{1,3}").matches(c.version)) c.version = "2.0"
        return c
    }

    @Throws(IOException::class)
    fun parseStatus(xml: ByteArray): Status {
        val s = Status()
        val p = newParser(xml)
        try {
            var ev = p.next()
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && p.depth == 2) {
                    when (p.name) {
                        "State" -> s.state = p.nextText().trim()
                        "AdfState" -> s.adfState = p.nextText().trim()
                    }
                }
                ev = p.next()
            }
        } catch (e: XmlPullParserException) {
            throw IOException("Invalid ScannerStatus XML", e)
        }
        return s
    }

    fun buildScanSettings(
        caps: Capabilities,
        input: InputCaps,
        feeder: Boolean,
        duplex: Boolean,
        colorMode: String,
        dpi: Int,
        width300: Int = A4_W_300,
        height300: Int = A4_H_300,
    ): String {
        val w = if (input.maxW > 0) minOf(width300, input.maxW) else width300
        val h = if (input.maxH > 0) minOf(height300, input.maxH) else height300
        val fmt = input.preferredFormat() ?: MIME_JPEG
        val sb = StringBuilder(800)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            .append("<scan:ScanSettings xmlns:scan=\"http://schemas.hp.com/imaging/escl/2011/05/03\" xmlns:pwg=\"http://www.pwg.org/schemas/2010/12/sm\">\n")
            .append("  <pwg:Version>").append(caps.version).append("</pwg:Version>\n")
            .append("  <pwg:ScanRegions>\n    <pwg:ScanRegion>\n")
            .append("      <pwg:ContentRegionUnits>escl:ThreeHundredthsOfInches</pwg:ContentRegionUnits>\n")
            .append("      <pwg:XOffset>0</pwg:XOffset>\n      <pwg:YOffset>0</pwg:YOffset>\n")
            .append("      <pwg:Width>").append(w).append("</pwg:Width>\n")
            .append("      <pwg:Height>").append(h).append("</pwg:Height>\n")
            .append("    </pwg:ScanRegion>\n  </pwg:ScanRegions>\n")
            .append("  <pwg:InputSource>").append(if (feeder) "Feeder" else "Platen").append("</pwg:InputSource>\n")
        if (feeder) sb.append("  <scan:Duplex>").append(duplex).append("</scan:Duplex>\n")
        sb.append("  <scan:ColorMode>").append(colorMode).append("</scan:ColorMode>\n")
            .append("  <scan:XResolution>").append(dpi).append("</scan:XResolution>\n")
            .append("  <scan:YResolution>").append(dpi).append("</scan:YResolution>\n")
            .append("  <pwg:DocumentFormat>").append(fmt).append("</pwg:DocumentFormat>\n")
        if (input.formatExt) sb.append("  <scan:DocumentFormatExt>").append(fmt).append("</scan:DocumentFormatExt>\n")
        sb.append("</scan:ScanSettings>\n")
        return sb.toString()
    }

    private fun parseIntSafe(s: String): Int = s.trim().toIntOrNull() ?: 0
}
