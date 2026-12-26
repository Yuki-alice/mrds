package com.app.mrds.core.media

import io.ktor.http.Url

/**
 * Public media origin and redirect helpers. CDNs rotate independently of page mirrors, so production
 * image loading must not pin two static hostnames; callers that pass an explicit allowlist keep strict checks.
 */

/** True for public DNS names and public IPv4 literals; rejects loopback, RFC1918, CGNAT, link-local and reserved TLDs. */
internal fun isPublicMediaHost(host: String): Boolean {
    val h = host.trim().lowercase().removeSuffix(".")
    if (h.isEmpty() || h == "localhost" || h.endsWith(".localhost") || ':' in h || '\\' in h) return false
    val parts = h.split('.')
    // IPv4 literal (never treat arbitrary 4-digit words as an IPv4 address unless all 4 parse as 0..255).
    if (parts.size == 4 && parts.all { it.isNotEmpty() && it.all(Char::isDigit) && it.length <= 3 }) {
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 0 || a == 10 || a == 127 -> false
            a == 169 && b == 254 -> false
            a == 172 && b in 16..31 -> false
            a == 192 && b == 168 -> false
            a == 100 && b in 64..127 -> false
            a == 198 && (b == 18 || b == 19) -> false
            else -> true
        }
    }
    // DNS name: at least two non-empty labels, valid label characters, non-reserved alphabetic/punycode TLD.
    if (parts.size < 2) return false
    if (parts.any { label ->
            label.isEmpty() || label.length > 63 || label.startsWith('-') || label.endsWith('-') ||
                !label.all { c -> c in 'a'..'z' || c in '0'..'9' || c == '-' }
        }
    ) {
        return false
    }
    val tld = parts.last()
    if (tld in setOf("invalid", "test", "example", "local", "internal")) return false
    return (tld.length >= 2 && tld.all { it in 'a'..'z' }) || (tld.length > 4 && tld.startsWith("xn--"))
}

/** Validates an image URL either against an explicit origin allowlist (fixtures) or public HTTPS:443 policy. */
internal fun validateImageAddress(address: String, origins: Set<String>?) {
    val url = Url(address)
    require(url.user == null && url.password == null && url.fragment.isEmpty()) { "Invalid image URL" }
    if (origins == null) {
        require(url.protocol.name.equals("https", ignoreCase = true) && url.port == 443 && isPublicMediaHost(url.host)) {
            "Unapproved image origin"
        }
        return
    }
    val secure = url.protocol.name.equals("https", ignoreCase = true) && url.port == 443
    val local = url.protocol.name.equals("http", ignoreCase = true) && url.host == "127.0.0.1"
    require(secure || local) { "Insecure image address" }
    val origin = if (local) "http://127.0.0.1:${url.port}" else "https://${url.host}"
    require(origin in origins) { "Unapproved image origin" }
}

private fun normalizeUrlPath(rawPath: String): String {
    val output = ArrayList<String>()
    for (segment in rawPath.split('/')) {
        when (segment) {
            "", "." -> Unit
            ".." -> if (output.isNotEmpty()) output.removeAt(output.lastIndex)
            else -> output.add(segment)
        }
    }
    val joined = output.joinToString(separator = "/", prefix = "/")
    return if (rawPath.endsWith('/') && joined != "/") "$joined/" else joined
}

/** Resolves HTTP Location values without java.net.URI so the policy stays in commonMain. */
internal fun resolveImageRedirectUrl(baseUrl: String, location: String): String? {
    val loc = location.trim()
    if (loc.isEmpty() || '\\' in loc || loc.any { it.isWhitespace() || it.isISOControl() }) return null
    if (loc.startsWith("https://", ignoreCase = true) || loc.startsWith("http://", ignoreCase = true)) {
        return loc.substringBefore('#').takeIf { it.isNotEmpty() }
    }
    val base = runCatching { Url(baseUrl) }.getOrNull() ?: return null
    val scheme = base.protocol.name.lowercase()
    if (loc.startsWith("//")) return "$scheme:${loc.substringBefore('#')}".takeIf { it.length > scheme.length + 3 }
    val defaultPort = (scheme == "https" && base.port == 443) || (scheme == "http" && base.port == 80)
    val portPart = if (defaultPort) "" else ":${base.port}"
    val authority = "$scheme://${base.host}$portPart"
    val withoutFragment = loc.substringBefore('#')
    val query = if ('?' in withoutFragment) "?" + withoutFragment.substringAfter('?') else ""
    val rawPath = withoutFragment.substringBefore('?')
    val resolvedPath = if (rawPath.startsWith('/')) {
        normalizeUrlPath(rawPath)
    } else {
        val baseDir = base.encodedPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "/" else "$it/" }
        normalizeUrlPath(baseDir + rawPath)
    }
    return authority + resolvedPath + query
}

/** Adds http_persistent=0 to mpv's demuxer-lavf-o list without clobbering caller-provided options. */
internal fun withHttpPersistentDisabled(existing: String?): String {
    val current = existing?.trim().orEmpty()
    return when {
        current.isEmpty() -> "http_persistent=0"
        "http_persistent" in current -> current
        else -> "$current,http_persistent=0"
    }
}
