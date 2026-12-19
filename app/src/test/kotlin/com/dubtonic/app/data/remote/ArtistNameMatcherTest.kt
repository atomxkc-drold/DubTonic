package com.dubtonic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistNameMatcherTest {

    @Test
    fun `normalize folds case accents punctuation and a leading the`() {
        assertEquals("radiohead", ArtistNameMatcher.normalize("Radiohead"))
        assertEquals("bjork", ArtistNameMatcher.normalize("Björk"))
        // Punctuation becomes a word break, so both sides of a comparison fold the same way.
        assertEquals("ac dc", ArtistNameMatcher.normalize("AC/DC"))
        assertEquals("beatles", ArtistNameMatcher.normalize("The Beatles"))
        assertEquals("nirvana", ArtistNameMatcher.normalize("Nirvana (US)"))
        assertEquals("simon and garfunkel", ArtistNameMatcher.normalize("Simon & Garfunkel"))
    }

    @Test
    fun `generic bucket names are recognised`() {
        assertTrue(ArtistNameMatcher.isGeneric("Various Artists"))
        assertTrue(ArtistNameMatcher.isGeneric("  "))
        assertTrue(ArtistNameMatcher.isGeneric("Unknown Artist"))
        assertFalse(ArtistNameMatcher.isGeneric("Radiohead"))
    }

    @Test
    fun `exact folded names match`() {
        assertTrue(ArtistNameMatcher.matches("The Beatles", listOf("Beatles")))
        assertTrue(ArtistNameMatcher.matches("Bjork", listOf("Björk")))
        assertTrue(ArtistNameMatcher.matches("AC/DC", listOf("AC/DC")))
        assertTrue(
            ArtistNameMatcher.matches(
                "Daft Punk",
                listOf("Daft Punk", "Daft Punk;Thomas Bangalter"),
            ),
        )
    }

    @Test
    fun `different artists with similar names are rejected`() {
        assertFalse(ArtistNameMatcher.matches("John Smith", listOf("Johnsmith")))
        assertFalse(ArtistNameMatcher.matches("Nirvana", listOf("Nirvana UK")))
        assertFalse(ArtistNameMatcher.matches("Love", listOf("The Loved Ones")))
    }

    @Test
    fun `a generic local name never matches even itself`() {
        assertFalse(ArtistNameMatcher.matches("Various Artists", listOf("Various Artists")))
    }
}
