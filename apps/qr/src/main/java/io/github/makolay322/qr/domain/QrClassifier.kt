package io.github.makolay322.qr.domain

import java.net.URLDecoder
import java.util.Locale

sealed interface QrContent {
    val raw: String

    data class WebLink(
        override val raw: String,
        val url: String,
        val host: String,
    ) : QrContent

    data class AppLink(
        override val raw: String,
        val destinationUri: String,
        val displayDestination: String,
        val packageName: String? = null,
        val browserFallbackUrl: String? = null,
        val isPlayStoreLink: Boolean = false,
        val isSanitizedIntent: Boolean = false,
    ) : QrContent

    data class BlockedLink(
        override val raw: String,
        val scheme: String,
    ) : QrContent

    data class Wifi(
        override val raw: String,
        val ssid: String,
        val password: String,
        val security: QrPayload.WifiSecurity,
        val hidden: Boolean,
    ) : QrContent

    data class Contact(
        override val raw: String,
        val name: String,
        val phone: String,
        val email: String,
        val org: String,
    ) : QrContent

    data class Phone(
        override val raw: String,
        val number: String,
    ) : QrContent

    data class Email(
        override val raw: String,
        val address: String,
        val subject: String = "",
        val body: String = "",
    ) : QrContent

    data class PlainText(
        override val raw: String,
    ) : QrContent
}

/**
 * Pure-Kotlin QR payload classifier and safety filter.
 * Blocks dangerous schemes (file:, content:, javascript:, data:) and sanitizes intent:// URIs
 * (stripping component, selector, and flags; requiring BROWSABLE).
 */
object QrClassifier {
    private val BLOCKED_SCHEMES = setOf("file", "content", "javascript", "data")
    private val SCHEME_REGEX = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):(.*)$", RegexOption.DOT_MATCHES_ALL)
    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val PHONE_ONLY_REGEX = Regex("^\\+?[0-9][0-9\\s().-]{5,20}$")

    fun classify(raw: String): QrContent {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return QrContent.PlainText(raw)

        // Strip leading control characters when checking schemes so obfuscated schemes cannot bypass filtering
        val normalized = trimmed.dropWhile { it.code < 0x20 }
        val lower = normalized.lowercase(Locale.ROOT)

        // 1. Wi-Fi
        if (lower.startsWith("wifi:")) {
            parseWifi(raw, normalized)?.let { return it }
        }

        // 2. Contact (vCard / MECARD)
        if (lower.startsWith("begin:vcard")) {
            return parseVcard(raw, normalized)
        }
        if (lower.startsWith("mecard:")) {
            return parseMecard(raw, normalized)
        }

        // 3. MATMSG email
        if (lower.startsWith("matmsg:")) {
            parseMatmsg(raw, normalized)?.let { return it }
        }

        // 4. Single-line URI schemes
        val hasWhitespace = normalized.any { it == ' ' || it == '\n' || it == '\r' || it == '\t' }
        val schemeMatch = SCHEME_REGEX.matchEntire(normalized)
        if (schemeMatch != null) {
            val scheme = schemeMatch.groupValues[1].lowercase(Locale.ROOT)
            val ssp = schemeMatch.groupValues[2]

            if (scheme in BLOCKED_SCHEMES) {
                return QrContent.BlockedLink(raw = raw, scheme = scheme)
            }

            if (scheme == "intent" && !hasWhitespace) {
                return parseAndSanitizeIntentUri(raw, normalized)
            }

            if (scheme == "tel" && !hasWhitespace) {
                val number = decodePercent(ssp).trim()
                if (number.isNotEmpty()) return QrContent.Phone(raw = raw, number = number)
            }

            if (scheme == "mailto" && !hasWhitespace) {
                return parseMailto(raw, ssp)
            }

            if (scheme == "market" && !hasWhitespace) {
                val pkg = extractQueryParam(normalized, "id")?.takeIf { PACKAGE_REGEX.matches(it) }
                val dest = if (pkg != null) "market://details?id=$pkg" else normalized
                return QrContent.AppLink(
                    raw = raw,
                    destinationUri = dest,
                    displayDestination = pkg?.let { "Google Play · $it" } ?: dest,
                    packageName = pkg,
                    browserFallbackUrl = pkg?.let { "https://play.google.com/store/apps/details?id=$it" },
                    isPlayStoreLink = true,
                )
            }

            if ((scheme == "https" || scheme == "http") && !hasWhitespace) {
                // Browsers read "\" as "/", so do the same before showing the user which host will open.
                val webUrl = normalizeSlashes(normalized)
                val host = extractHost(webUrl)
                if (host.isNotEmpty()) {
                    if (isPlayStoreAppUrl(host, normalized)) {
                        val pkg = extractQueryParam(normalized, "id")?.takeIf { PACKAGE_REGEX.matches(it) }
                        if (pkg != null) {
                            return QrContent.AppLink(
                                raw = raw,
                                destinationUri = "market://details?id=$pkg",
                                displayDestination = "Google Play · $pkg",
                                packageName = pkg,
                                browserFallbackUrl = "https://play.google.com/store/apps/details?id=$pkg",
                                isPlayStoreLink = true,
                            )
                        }
                    }
                    return QrContent.WebLink(raw = raw, url = webUrl, host = host)
                }
            }

            // Custom app URI schemes (e.g., spotify://, tg://, whatsapp://, geo:, sms:)
            if (!hasWhitespace && ssp.isNotEmpty() && isKnownOrAppScheme(scheme, ssp)) {
                return QrContent.AppLink(
                    raw = raw,
                    destinationUri = normalized,
                    displayDestination = normalized,
                )
            }
        }

        // 5. Bare phone number
        if (!normalized.contains('\n') && PHONE_ONLY_REGEX.matches(normalized)) {
            return QrContent.Phone(raw = raw, number = normalized)
        }

        return QrContent.PlainText(raw)
    }

    private fun isKnownOrAppScheme(scheme: String, ssp: String): Boolean {
        if (scheme == "http" || scheme == "https" || scheme == "wifi") return false
        // Require either `//...` authority or well-known non-authority app schemes
        if (ssp.startsWith("//") && ssp.length > 2) return true
        return scheme in setOf("geo", "sms", "smsto", "upi", "bitcoin", "ethereum", "otpauth")
    }

    /**
     * Parses and sanitizes an `intent://` URI:
     * - Strips `component`, `SEL;` selector blocks, `launchFlags`, and arbitrary `action` (only ACTION_VIEW allowed).
     * - Blocks dangerous inner schemes (`file`, `content`, `javascript`, `data`) and dangerous fallback URLs.
     * - Enforces BROWSABLE semantics (caller always adds Intent.CATEGORY_BROWSABLE and clears component/selector/flags).
     */
    fun parseAndSanitizeIntentUri(raw: String, uri: String): QrContent {
        val hashIdx = uri.indexOf("#Intent;")
        val bodyPart = if (hashIdx >= 0) uri.substring("intent:".length, hashIdx) else uri.substring("intent:".length)
        val fragmentPart = if (hashIdx >= 0) uri.substring(hashIdx + "#Intent;".length) else ""

        var scheme: String? = null
        var pkg: String? = null
        var fallbackUrl: String? = null

        val tokens = fragmentPart.split(';')
        var inSelector = false
        for (tok in tokens) {
            if (tok.isEmpty()) continue
            if (tok == "end") {
                if (inSelector) {
                    inSelector = false
                    continue
                } else {
                    break
                }
            }
            // Strip selector section completely
            if (tok == "SEL") {
                inSelector = true
                continue
            }
            if (inSelector) continue

            val eq = tok.indexOf('=')
            if (eq <= 0) continue
            val key = tok.substring(0, eq)
            val value = decodePercent(tok.substring(eq + 1))

            when (key) {
                // Explicitly stripped for security:
                "component", "launchFlags", "action", "category" -> Unit
                "scheme" -> scheme = value.trim().lowercase(Locale.ROOT)
                "package" -> {
                    val candidate = value.trim()
                    if (PACKAGE_REGEX.matches(candidate)) {
                        pkg = candidate
                    }
                }
                "S.browser_fallback_url" -> {
                    val fb = value.trim()
                    val fbScheme = SCHEME_REGEX.matchEntire(fb)?.groupValues?.get(1)?.lowercase(Locale.ROOT)
                    if (fbScheme == "https" || fbScheme == "http") {
                        fallbackUrl = fb
                    } else if (fbScheme in BLOCKED_SCHEMES) {
                        return QrContent.BlockedLink(raw = raw, scheme = fbScheme ?: "intent")
                    }
                }
            }
        }

        val resolvedScheme = scheme?.takeIf { it.isNotBlank() } ?: "https"
        if (resolvedScheme in BLOCKED_SCHEMES) {
            return QrContent.BlockedLink(raw = raw, scheme = resolvedScheme)
        }

        val cleanDestination = "$resolvedScheme:$bodyPart"
        val display = buildString {
            append(cleanDestination)
            if (pkg != null) {
                append(" (").append(pkg).append(')')
            }
        }

        return QrContent.AppLink(
            raw = raw,
            destinationUri = cleanDestination,
            displayDestination = display,
            packageName = pkg,
            browserFallbackUrl = fallbackUrl,
            isSanitizedIntent = true,
        )
    }

    private fun parseWifi(raw: String, normalized: String): QrContent.Wifi? {
        val body = normalized.substring(5)
        val fields = mutableMapOf<String, String>()
        var i = 0
        while (i < body.length) {
            if (body[i] == ';') {
                i++
                continue
            }
            val colon = body.indexOf(':', i)
            if (colon < 0) break
            val key = body.substring(i, colon).uppercase(Locale.ROOT)
            val value = StringBuilder()
            var j = colon + 1
            while (j < body.length) {
                val ch = body[j]
                if (ch == '\\' && j + 1 < body.length) {
                    value.append(body[j + 1])
                    j += 2
                } else if (ch == ';') {
                    j++
                    break
                } else {
                    value.append(ch)
                    j++
                }
            }
            fields[key] = value.toString()
            i = j
        }
        val ssid = fields["S"].orEmpty()
        if (ssid.isEmpty()) return null
        val sec = when (fields["T"]?.uppercase(Locale.ROOT)) {
            "WEP" -> QrPayload.WifiSecurity.WEP
            "NOPASS", "" -> QrPayload.WifiSecurity.OPEN
            else -> QrPayload.WifiSecurity.WPA
        }
        val pass = fields["P"].orEmpty()
        val hidden = fields["H"].equals("true", ignoreCase = true)
        return QrContent.Wifi(raw = raw, ssid = ssid, password = pass, security = sec, hidden = hidden)
    }

    private fun parseVcard(raw: String, normalized: String): QrContent.Contact {
        var fn = ""
        var n = ""
        var tel = ""
        var email = ""
        var org = ""
        for (line in normalized.lineSequence()) {
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val prop = line.substring(0, colon).uppercase(Locale.ROOT).substringBefore(';')
            val value = unescapeVcard(line.substring(colon + 1).trim())
            when (prop) {
                "FN" -> if (fn.isEmpty()) fn = value
                "N" -> if (n.isEmpty()) {
                    val parts = value.split(';')
                    val last = parts.getOrNull(0).orEmpty().trim()
                    val first = parts.getOrNull(1).orEmpty().trim()
                    n = listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ")
                }
                "TEL" -> if (tel.isEmpty()) tel = value
                "EMAIL" -> if (email.isEmpty()) email = value
                "ORG" -> if (org.isEmpty()) org = value.replace(';', ' ').trim()
            }
        }
        return QrContent.Contact(
            raw = raw,
            name = fn.ifEmpty { n },
            phone = tel,
            email = email,
            org = org,
        )
    }

    private fun parseMecard(raw: String, normalized: String): QrContent.Contact {
        val body = normalized.substring(7)
        val map = mutableMapOf<String, String>()
        for (part in body.split(';')) {
            val colon = part.indexOf(':')
            if (colon <= 0) continue
            val k = part.substring(0, colon).uppercase(Locale.ROOT)
            val v = part.substring(colon + 1).trim()
            if (k !in map && v.isNotEmpty()) map[k] = v
        }
        val rawName = map["N"].orEmpty()
        val name = if (',' in rawName) {
            val (last, first) = rawName.split(',', limit = 2)
            "${first.trim()} ${last.trim()}".trim()
        } else rawName
        return QrContent.Contact(
            raw = raw,
            name = name,
            phone = map["TEL"].orEmpty(),
            email = map["EMAIL"].orEmpty(),
            org = map["ORG"].orEmpty(),
        )
    }

    private fun parseMailto(raw: String, ssp: String): QrContent.Email {
        val qIdx = ssp.indexOf('?')
        val addr = decodePercent(if (qIdx >= 0) ssp.substring(0, qIdx) else ssp).trim()
        val query = if (qIdx >= 0) ssp.substring(qIdx + 1) else ""
        return QrContent.Email(
            raw = raw,
            address = addr,
            subject = extractQueryParamFromQuery(query, "subject").orEmpty(),
            body = extractQueryParamFromQuery(query, "body").orEmpty(),
        )
    }

    private fun parseMatmsg(raw: String, normalized: String): QrContent.Email? {
        val body = normalized.substring(7)
        val map = mutableMapOf<String, String>()
        for (part in body.split(';')) {
            val colon = part.indexOf(':')
            if (colon <= 0) continue
            map[part.substring(0, colon).uppercase(Locale.ROOT)] = part.substring(colon + 1)
        }
        val to = map["TO"].orEmpty().trim()
        if (to.isEmpty()) return null
        return QrContent.Email(
            raw = raw,
            address = to,
            subject = map["SUB"].orEmpty(),
            body = map["BODY"].orEmpty(),
        )
    }

    private fun isPlayStoreAppUrl(host: String, url: String): Boolean {
        val lowerHost = host.lowercase(Locale.ROOT)
        if (lowerHost != "play.google.com") return false
        return url.lowercase(Locale.ROOT).contains("/store/apps/details")
    }

    private fun extractHost(url: String): String {
        val afterScheme = url.substringAfter("://", "")
        if (afterScheme.isEmpty()) return ""
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val withoutUser = authority.substringAfterLast('@')
        if (withoutUser.startsWith("[") && ']' in withoutUser) return withoutUser.substringBefore(']') + "]"
        return withoutUser.substringBefore(':').trim()
    }

    private fun normalizeSlashes(url: String): String {
        val end = url.indexOfAny(charArrayOf('?', '#')).let { if (it < 0) url.length else it }
        return url.substring(0, end).replace('\\', '/') + url.substring(end)
    }

    private fun extractQueryParam(url: String, key: String): String? {
        val qIdx = url.indexOf('?')
        if (qIdx < 0) return null
        val query = url.substring(qIdx + 1).substringBefore('#')
        return extractQueryParamFromQuery(query, key)
    }

    private fun extractQueryParamFromQuery(query: String, key: String): String? {
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            if (pair.substring(0, eq).equals(key, ignoreCase = true)) {
                return decodePercent(pair.substring(eq + 1))
            }
        }
        return null
    }

    private fun unescapeVcard(s: String): String =
        s.replace("\\n", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")

    private fun decodePercent(s: String): String = try {
        URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    } catch (_: Exception) {
        s
    }
}
