package io.github.makolay322.qr.domain

/**
 * Pure-Kotlin QR payload builders for Wi-Fi join strings and vCard 3.0 contacts.
 */
object QrPayload {
    enum class WifiSecurity { WPA, WEP, OPEN }

    private const val WIFI_SPECIAL = "\\;,:\""
    private const val VCARD_SPECIAL = "\\,;"

    /** ZXing/Android "WIFI:" format; \ ; , : " are backslash-escaped. */
    fun wifi(ssid: String, password: String, security: WifiSecurity, hidden: Boolean): String {
        val sb = StringBuilder("WIFI:T:")
            .append(if (security == WifiSecurity.OPEN) "nopass" else security.name)
            .append(";S:")
            .append(escape(ssid, WIFI_SPECIAL))
            .append(';')
        if (security != WifiSecurity.OPEN && password.isNotEmpty()) {
            sb.append("P:").append(escape(password, WIFI_SPECIAL)).append(';')
        }
        if (hidden) {
            sb.append("H:true;")
        }
        return sb.append(';').toString()
    }

    /**
     * Whether Android accepts these as a network suggestion: open, or WPA with an 8-63 character ASCII passphrase.
     * Anything else (WEP, non-ASCII) is rejected by the platform builder.
     */
    fun canSuggestWifi(security: WifiSecurity, password: String): Boolean = when (security) {
        WifiSecurity.OPEN -> true
        WifiSecurity.WPA -> password.length in 8..63 && password.all { it.code in 32..126 }
        WifiSecurity.WEP -> false
    }

    /** vCard 3.0 with name, phone, email, and organization; empty parts omitted. */
    fun vcard(name: String, phone: String, email: String, org: String): String {
        val trimmedName = name.trim()
        val sp = trimmedName.lastIndexOf(' ')
        val first = if (sp < 0) trimmedName else trimmedName.substring(0, sp).trim()
        val last = if (sp < 0) "" else trimmedName.substring(sp + 1)

        val sb = StringBuilder("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        sb.append("N:").append(escape(last, VCARD_SPECIAL)).append(';')
            .append(escape(first, VCARD_SPECIAL)).append(";;;\r\n")
        sb.append("FN:").append(escape(trimmedName, VCARD_SPECIAL)).append("\r\n")
        if (org.trim().isNotEmpty()) {
            sb.append("ORG:").append(escape(org.trim(), VCARD_SPECIAL)).append("\r\n")
        }
        val cleanPhone = phone.trim().replace(Regex("[^0-9+]"), "")
        if (cleanPhone.isNotEmpty()) {
            sb.append("TEL;TYPE=CELL:").append(cleanPhone).append("\r\n")
        }
        if (email.trim().isNotEmpty()) {
            sb.append("EMAIL:").append(escape(email.trim(), VCARD_SPECIAL)).append("\r\n")
        }
        return sb.append("END:VCARD").toString()
    }

    private fun escape(input: String, special: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch == '\n' -> sb.append("\\n")
                ch == '\r' -> Unit
                special.indexOf(ch) >= 0 -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
