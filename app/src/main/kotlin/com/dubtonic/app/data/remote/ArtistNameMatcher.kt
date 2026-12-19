package com.dubtonic.app.data.remote

import java.text.Normalizer
import java.util.Locale

/**
 * Name matching for TheAudioDB's single-result search.
 *
 * The free API answers one artist per query, so a wrong hit is worse than no hit: a portrait
 * of the wrong band is a bug you cannot see. Matching is therefore exact after folding the
 * things that never change identity (case, accents, punctuation, a leading "the", a
 * bracketed disambiguator like "Nirvana (US)").
 */
object ArtistNameMatcher {

    /** Names that describe a bucket of tracks rather than one artist. */
    private val GenericNames = setOf(
        "various artists",
        "various",
        "va",
        "unknown artist",
        "unknown",
        "compilation",
        "various artist",
        "soundtrack",
        "original soundtrack",
        "ost",
        "no artist",
        "artists",
    )

    private val Bracketed = Regex("\\([^)]*\\)|\\[[^\\]]*\\]")
    // Alternates arrive separated by semicolons or newlines. A slash is never a separator:
    // "AC/DC" is one artist, not two.
    private val Separators = Regex("[;\\n]+")
    private val NonAlphaNumeric = Regex("[^a-z0-9]+")
    private val CombiningMarks = Regex("\\p{M}+")

    fun normalize(name: String): String {
        val stripped = Bracketed.replace(name, " ")
        val folded = Normalizer.normalize(stripped, Normalizer.Form.NFD)
            .replace(CombiningMarks, "")
            .lowercase(Locale.ROOT)
            .replace("&", " and ")
        val flat = NonAlphaNumeric.replace(folded, " ").trim()
        return if (flat.startsWith("the ")) flat.removePrefix("the ").trim() else flat
    }

    fun isGeneric(name: String): Boolean {
        val key = normalize(name)
        if (key.isEmpty()) return true
        return key in GenericNames
    }

    /**
     * True when [localName] matches any of the source's spellings. Alternate names arrive as
     * one string with `;` between variants when the source holds more than one.
     */
    fun matches(localName: String, candidateNames: List<String?>): Boolean {
        val key = normalize(localName)
        if (key.isEmpty() || isGeneric(localName)) return false
        return candidateNames
            .filterNot { it.isNullOrBlank() }
            .flatMap { candidate -> candidate.orEmpty().split(Separators) }
            .map { normalize(it) }
            .any { it.isNotEmpty() && it == key }
    }
}
