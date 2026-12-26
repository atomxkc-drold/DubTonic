package com.dubtonic.app.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Normalizes a user-typed Subsonic base URL.
 *
 * Hosts that look like a LAN box default to http:// (Navidrome on a NAS).
 * Everything else defaults to https://. An explicit scheme is never rewritten.
 */
object SubsonicBaseUrls {

    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    fun normalize(value: String): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return ""
        val explicitScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        if (explicitScheme) {
            val separator = trimmed.indexOf("://")
            val scheme = trimmed.substring(0, separator)
            val hostAndPath = trimmed.substring(separator + 3).trimEnd('/')
            return if (hostAndPath.isEmpty()) "" else "$scheme://$hostAndPath"
        }
        val hostAndPath = trimmed.trimEnd('/')
        if (hostAndPath.isEmpty()) return ""
        return if (isLocalHost(hostAndPath)) "http://$hostAndPath" else "https://$hostAndPath"
    }

    /** True when [value] normalizes to a well-formed http(s) URL with a host. */
    fun isValid(value: String): Boolean {
        val normalized = normalize(value)
        val url = normalized.toHttpUrlOrNull() ?: return false
        return (url.scheme == "http" || url.scheme == "https") && url.host.isNotBlank()
    }

    fun isLocalHost(value: String): Boolean {
        val authority = value.substringBefore('/').substringAfter("//")
        if (authority.startsWith("[")) return true
        val host = (if (authority.contains(':')) authority.substringBefore(':') else authority)
            .lowercase()
        return when {
            host.isEmpty() -> false
            host == "localhost" || host == "127.0.0.1" -> true
            IPV4.matches(host) -> true
            !host.contains('.') -> true
            host.endsWith(".local") || host.endsWith(".lan") ||
                host.endsWith(".internal") || host.endsWith(".home") -> true
            else -> false
        }
    }
}
