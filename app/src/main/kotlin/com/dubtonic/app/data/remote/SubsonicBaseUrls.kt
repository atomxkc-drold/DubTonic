package com.dubtonic.app.data.remote

/**
 * Normalizes a user-typed Subsonic base URL.
 *
 * Hosts that look like a LAN box default to http:// (Navidrome on a NAS).
 * Everything else defaults to https://. An explicit scheme is never rewritten.
 */
object SubsonicBaseUrls {

    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    fun normalize(value: String): String {
        val normalized = value.trim().trimEnd('/')
        if (normalized.isEmpty()) return normalized
        if (normalized.startsWith("http://", ignoreCase = true) ||
            normalized.startsWith("https://", ignoreCase = true)
        ) {
            return normalized
        }
        return if (isLocalHost(normalized)) "http://$normalized" else "https://$normalized"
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
