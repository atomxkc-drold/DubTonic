package com.dubtonic.app.data.canonical

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * Identity helpers for merging the two playable libraries.
 *
 * Matching is intentionally conservative: normalized artist + title, a ±2 s duration
 * window and album as a tie-breaker. Anything ambiguous keeps two canonical rows, and the
 * persisted link table (or an explicit link key) can force them together later.
 */
object CanonicalKeys {

    const val ID_PREFIX: String = "canon-"
    const val DURATION_BUCKET_MS: Long = 2_000L
    const val DURATION_TOLERANCE_MS: Long = 2_000L

    private val bracketTag = Regex("[\\[(][^\\])]*[\\])]")
    private val featured = Regex("\\b(feat|ft|featuring)\\b.*$")
    private val versionTags = Regex(
        "\\b(remaster(ed)?|remix|live|edit|version|deluxe|bonus|mono|stereo|explicit)\\b"
    )
    private val nonAlphanumeric = Regex("[^a-z0-9]+")
    private val combiningMarks = Regex("\\p{M}+")
    private val multipleSpaces = Regex("\\s+")
    private val hex = "0123456789abcdef".toCharArray()
    private val digest = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }

    /** Lowercase, accent-folded, punctuation- and version-tag-free text for matching. */
    fun normalize(value: String?): String {
        if (value.isNullOrBlank()) return ""
        val decomposed = runCatching {
            Normalizer.normalize(value, Normalizer.Form.NFD)
        }.getOrDefault(value)
        var text = combiningMarks.replace(decomposed, "").lowercase(Locale.ROOT)
        text = bracketTag.replace(text, " ")
        text = featured.replace(text, " ")
        text = versionTags.replace(text, " ")
        text = nonAlphanumeric.replace(text, " ")
        return multipleSpaces.replace(text.trim(), " ")
    }

    fun normalizeLinkKey(value: String?): String = normalize(value)

    /** True when two durations are close enough to describe the same recording. */
    fun durationsCompatible(firstMs: Long, secondMs: Long): Boolean {
        if (firstMs <= 0L && secondMs <= 0L) return true
        if (firstMs <= 0L || secondMs <= 0L) return false
        return kotlin.math.abs(firstMs - secondMs) <= DURATION_TOLERANCE_MS
    }

    fun durationBucket(durationMs: Long): Long =
        if (durationMs <= 0L) 0L else durationMs / DURATION_BUCKET_MS

    /** Deterministic id for a song that has no canonical row yet. */
    fun canonicalIdFor(artist: String, title: String, durationMs: Long): String {
        val material = listOf(
            normalize(artist),
            normalize(title),
            durationBucket(durationMs).toString(),
        ).joinToString("|")
        return ID_PREFIX + hash(material)
    }

    /** Deterministic id for a user-forced link key (for example "live:radio-edit"). */
    fun linkedIdFor(linkKey: String): String =
        ID_PREFIX + hash("explicit|" + normalizeLinkKey(linkKey))

    fun hash(value: String): String {
        val bytes = digest.get()!!.apply { reset() }.digest(value.toByteArray(Charsets.UTF_8))
        val out = CharArray(24)
        for (index in 0 until 12) {
            val byte = bytes[index].toInt() and 0xFF
            out[index * 2] = hex[byte ushr 4]
            out[index * 2 + 1] = hex[byte and 0x0F]
        }
        return String(out)
    }
}
