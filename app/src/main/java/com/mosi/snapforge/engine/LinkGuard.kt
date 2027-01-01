package com.mosi.snapforge.engine

import java.util.Locale

/**
 * Pure (no Android imports, JVM-testable) guards for links that arrive from
 * outside the user's own typing: WebView navigations, shared/pasted links.
 *
 * Two jobs:
 *  1. Classify a WebView navigation: load in the WebView, ask the user
 *     before handing it to another app, or block it outright (file/content/
 *     javascript/data/... schemes must never leave the WebView).
 *  2. Reject local/private addresses (localhost, *.local, RFC1918, loopback,
 *     link-local, CGNAT, IPv6 loopback/ULA/link-local, IPv4-mapped IPv6 and
 *     inet_aton-style obfuscations such as 2130706433 / 0x7f000001 /
 *     0177.0.0.1) so a shared/pasted link cannot point yt-dlp at the LAN.
 *
 * Limit: this checks the literal host only. A public hostname that resolves
 * (or redirects) to a private address is not caught here; that would need
 * resolution-time checks inside yt-dlp, which we do not control.
 */
object LinkGuard {

    enum class Navigation { LOAD_IN_WEBVIEW, CONFIRM_EXTERNAL, BLOCK }

    /** Schemes that must never be handed to another app or loaded. */
    private val DANGEROUS_SCHEMES = setOf(
        "file", "content", "javascript", "data", "blob", "vbscript",
        "view-source", "filesystem", "chrome", "chrome-extension",
        "moz-extension", "android-app", "android.resource", "res", "jar",
        "ws", "wss", "ftp", "snapforge",
    )

    private val SCHEME_REGEX = Regex("^([A-Za-z][A-Za-z0-9+.-]*):")

    fun schemeOf(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return SCHEME_REGEX.find(url.trim())?.groupValues?.get(1)?.lowercase(Locale.US)
    }

    fun isDangerousScheme(scheme: String?): Boolean =
        scheme != null && scheme.lowercase(Locale.US) in DANGEROUS_SCHEMES

    /**
     * How a WebView navigation to [url] must be handled. http(s) loads in
     * place; `intent://` and other app deep links (tel:, mailto:, market:,
     * tg:, ...) need explicit user confirmation first; dangerous schemes
     * are blocked. Callers must still sanitize an `intent://` URI before
     * launching it (strip component/extras/flags) even after confirmation.
     */
    fun navigationFor(url: String?): Navigation {
        if (url.isNullOrBlank()) return Navigation.BLOCK
        val trimmed = url.trim()
        if (trimmed.equals("about:blank", ignoreCase = true)) {
            return Navigation.LOAD_IN_WEBVIEW
        }
        return when (val scheme = schemeOf(trimmed)) {
            "http", "https" -> Navigation.LOAD_IN_WEBVIEW
            null -> Navigation.BLOCK
            else -> if (isDangerousScheme(scheme) || scheme == "about") {
                Navigation.BLOCK
            } else {
                // Includes "intent": confirm + sanitize, never launch raw.
                Navigation.CONFIRM_EXTERNAL
            }
        }
    }

    /** Host part of an http(s)-style URL, or null when there is none. */
    fun hostOf(url: String?): String? {
        if (url.isNullOrBlank()) return null
        var rest = url.trim()
        val schemeEnd = rest.indexOf("://")
        rest = when {
            schemeEnd >= 0 -> rest.substring(schemeEnd + 3)
            rest.startsWith("//") -> rest.substring(2)
            else -> return null
        }
        val authority = rest.takeWhile { it != '/' && it != '?' && it != '#' }
        if (authority.isEmpty()) return null
        val hostPort = authority.substringAfterLast('@')
        val host = if (hostPort.startsWith("[")) {
            hostPort.substringAfter('[').substringBefore(']')
        } else {
            hostPort.substringBefore(':')
        }
        return host.takeIf { it.isNotBlank() }?.let { cleanHost(it) }
    }

    /**
     * True when [url] is an http(s) URL whose host is local/private, or has
     * no usable host at all. Non-http(s) input returns false (callers reject
     * those separately); use [isPrivateOrLocalHost] for a bare host.
     */
    fun isPrivateOrLocalUrl(url: String?): Boolean {
        val scheme = schemeOf(url)
        if (scheme != "http" && scheme != "https") return false
        val host = hostOf(url) ?: return true
        return isPrivateOrLocalHost(host)
    }

    fun isPrivateOrLocalHost(rawHost: String?): Boolean {
        if (rawHost.isNullOrBlank()) return true
        val host = cleanHost(rawHost)
        if (host.isEmpty()) return true
        if (host == "localhost" || host.endsWith(".localhost")) return true
        if (host == "local" || host.endsWith(".local")) return true
        if (host.contains(':')) return isPrivateIpv6(host)
        parseIpv4(host)?.let { return isPrivateIpv4(it) }
        // IP-looking but unparseable (e.g. 999.1.1.1): fail closed, it is
        // not a real public hostname either.
        if (looksLikeIpv4(host)) return true
        return false
    }

    /**
     * Pasted text without a scheme that is still clearly a local/private
     * address ("192.168.1.5:8080/x", "localhost:9000/v", "nas.local/x"),
     * so it is rejected instead of being sent to web search / yt-dlp.
     * A bare search word ("localhost" alone) is not flagged.
     */
    fun looksLikePrivateAddressInput(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val text = raw.trim()
        if (text.contains(' ') || text.contains('\n')) return false
        if (schemeOf(text) == "http" || schemeOf(text) == "https") {
            return isPrivateOrLocalUrl(text)
        }
        val authority = text.takeWhile { it != '/' && it != '?' && it != '#' }
        val host = if (authority.startsWith("[")) {
            authority.substringAfter('[').substringBefore(']')
        } else {
            authority.substringBefore(':')
        }
        val addressLike = host.contains('.') || host.contains(':') ||
            text.contains('/') || text.contains(':')
        return addressLike && isPrivateOrLocalHost(host)
    }

    // ------------------------------------------------------------------

    private fun cleanHost(raw: String): String {
        var host = raw.trim().lowercase(Locale.US)
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length - 1)
        }
        // IPv6 zone id: fe80::1%25eth0 / fe80::1%eth0
        val zone = host.indexOf('%')
        if (zone >= 0 && host.contains(':')) host = host.substring(0, zone)
        host = percentDecode(host)
        return host.trimEnd('.')
    }

    private fun percentDecode(text: String): String {
        if (!text.contains('%')) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val hex = if (text[i] == '%' && i + 2 < text.length) {
                text.substring(i + 1, i + 3).toIntOrNull(16)
            } else {
                null
            }
            if (hex != null && hex in 32..126) {
                out.append(hex.toChar())
                i += 3
            } else {
                out.append(text[i])
                i += 1
            }
        }
        return out.toString()
    }

    private fun looksLikeIpv4(host: String): Boolean {
        if (!host.contains('.') && !host.startsWith("0x")) return false
        return host.split('.').all { part ->
            part.isNotEmpty() &&
                (part.all { it.isDigit() } ||
                    (part.startsWith("0x") && part.length > 2 &&
                        part.substring(2).all { it.isDigit() || it in 'a'..'f' }))
        }
    }

    /**
     * Parses an IPv4 host the way inet_aton does: 1-4 numeric parts, each
     * decimal, octal (leading 0) or hex (0x), with the last part covering
     * the remaining bytes. Returns the 32-bit address, or null when [host]
     * is not a numeric IPv4 form at all.
     */
    private fun parseIpv4(host: String): Long? {
        val parts = host.split('.')
        if (parts.size > 4 || parts.any { it.isEmpty() }) return null
        val values = ArrayList<Long>(parts.size)
        for (part in parts) {
            val value = parseIpPart(part) ?: return null
            values += value
        }
        // All parts but the last are single bytes; the last covers the rest.
        for (i in 0 until values.size - 1) {
            if (values[i] > 255L) return null
        }
        val lastBits = 8 * (5 - values.size)
        if (values.last() >= (1L shl lastBits)) return null
        var address = values.last()
        for (i in 0 until values.size - 1) {
            address = address or (values[i] shl (24 - 8 * i))
        }
        return address
    }

    private fun parseIpPart(part: String): Long? {
        val lower = part.lowercase(Locale.US)
        return when {
            lower.startsWith("0x") ->
                lower.substring(2).takeIf { it.isNotEmpty() }?.toLongOrNull(16)
            lower.length > 1 && lower.startsWith("0") && lower.all { it.isDigit() } ->
                lower.toLongOrNull(8)
            lower.all { it.isDigit() } && lower.isNotEmpty() -> lower.toLongOrNull(10)
            else -> null
        }
    }

    private fun isPrivateIpv4(address: Long): Boolean {
        val a = (address shr 24) and 0xFF
        val b = (address shr 16) and 0xFF
        return when {
            a == 0L -> true // 0.0.0.0/8 "this host"
            a == 10L -> true // RFC1918
            a == 127L -> true // loopback
            a == 169L && b == 254L -> true // link-local
            a == 172L && b in 16L..31L -> true // RFC1918
            a == 192L && b == 168L -> true // RFC1918
            a == 100L && b in 64L..127L -> true // CGNAT shared space
            a == 198L && (b == 18L || b == 19L) -> true // benchmarking
            a >= 224L -> true // multicast / reserved / broadcast
            else -> false
        }
    }

    private fun isPrivateIpv6(host: String): Boolean {
        val groups = parseIpv6(host) ?: return true // malformed literal: fail closed
        if (groups.all { it == 0 }) return true // :: unspecified
        if (groups.dropLast(1).all { it == 0 } && groups.last() == 1) return true // ::1
        val first = groups[0]
        if (first in 0xFE80..0xFEBF) return true // fe80::/10 link-local
        if (first and 0xFE00 == 0xFC00) return true // fc00::/7 unique-local
        if (first == 0xFF00 || first and 0xFF00 == 0xFF00) return true // multicast
        // IPv4-mapped ::ffff:a.b.c.d (also written ::ffff:7f00:1)
        if (groups.subList(0, 5).all { it == 0 } && groups[5] == 0xFFFF) {
            val v4 = (groups[6].toLong() shl 16) or groups[7].toLong()
            return isPrivateIpv4(v4)
        }
        // NAT64 well-known prefix 64:ff9b::/96 embedding an IPv4 address
        if (groups[0] == 0x64 && groups[1] == 0xFF9B &&
            groups.subList(2, 6).all { it == 0 }
        ) {
            val v4 = (groups[6].toLong() shl 16) or groups[7].toLong()
            return isPrivateIpv4(v4)
        }
        return false
    }

    /** Expands an IPv6 literal to its 8 groups, or null when malformed. */
    private fun parseIpv6(host: String): List<Int>? {
        var text = host
        // Embedded IPv4 tail, e.g. ::ffff:127.0.0.1
        if (text.contains('.')) {
            val colon = text.lastIndexOf(':')
            if (colon < 0) return null
            val v4 = parseIpv4(text.substring(colon + 1)) ?: return null
            val hi = ((v4 shr 16) and 0xFFFF).toString(16)
            val lo = (v4 and 0xFFFF).toString(16)
            text = text.substring(0, colon + 1) + hi + ":" + lo
        }
        val halves = text.split("::")
        if (halves.size > 2) return null
        fun side(s: String): List<Int>? {
            if (s.isEmpty()) return emptyList()
            val parts = s.split(':')
            if (parts.any { it.isEmpty() || it.length > 4 }) return null
            return parts.map { it.toIntOrNull(16) ?: return null }
        }
        return if (halves.size == 1) {
            side(halves[0])?.takeIf { it.size == 8 }
        } else {
            val left = side(halves[0]) ?: return null
            val right = side(halves[1]) ?: return null
            val missing = 8 - left.size - right.size
            if (missing < 1) return null
            left + List(missing) { 0 } + right
        }
    }
}
