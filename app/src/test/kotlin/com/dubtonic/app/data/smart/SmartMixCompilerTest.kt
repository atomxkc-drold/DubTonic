package com.dubtonic.app.data.smart

import com.dubtonic.app.domain.smart.MatchMode
import com.dubtonic.app.domain.smart.SmartField
import com.dubtonic.app.domain.smart.SmartMixDefinition
import com.dubtonic.app.domain.smart.SmartOperator
import com.dubtonic.app.domain.smart.SmartRule
import com.dubtonic.app.domain.smart.SmartRuleGroup
import com.dubtonic.app.domain.smart.SourceScope
import com.dubtonic.app.domain.smart.parseShorthand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartMixCompilerTest {

    private val now = 1_800_000_000_000L

    private fun rule(field: SmartField, op: SmartOperator, value: String, to: String? = null) =
        SmartRule(id = "${field.name}-${op.name}-$value", field = field, operator = op, value = value, valueTo = to)

    private fun mix(vararg groups: SmartRuleGroup, scope: SourceScope = SourceScope.ALL, max: Int? = 50) =
        SmartMixDefinition(name = "t", scope = scope, maxTracks = max, groups = groups.toList())

    private fun row(
        title: String = "Plain Song",
        artist: String = "Artist",
        year: Int? = 1985,
        trackNumber: Int? = 3,
        albumMaxTrack: Int? = 10,
        playCount: Int = 0,
        lastPlayedAtMs: Long? = null,
        playlistCount: Int = 0,
        origin: String = "SUBSONIC",
        format: String? = "mp3",
        durationMs: Long = 200_000,
    ) = SmartRow(
        id = title, title = title, artist = artist, album = "Album", genre = null, format = format,
        year = year, durationMs = durationMs, trackNumber = trackNumber, sampleRateHz = null,
        bitsPerSample = null, bitrateKbps = 320, localUri = null, origin = origin,
        playCount = playCount, lastPlayedAtMs = lastPlayedAtMs, playlistCount = playlistCount,
        albumMaxTrack = albumMaxTrack, albumTrackCount = 10,
    )

    private fun placeholders(sql: String): Int = sql.count { it == '?' }

    @Test
    fun placeholdersMatchBoundArgumentsForEveryRuleKind() {
        val complex = mix(
            SmartRuleGroup("a", MatchMode.ALL, listOf(
                rule(SmartField.ARTIST, SmartOperator.STARTS_WITH, "A"),
                rule(SmartField.TITLE, SmartOperator.CONTAINS, "100%_live"),
                rule(SmartField.DAYS_SINCE_PLAYED, SmartOperator.GREATER_THAN, "180"),
                rule(SmartField.YEARS_SINCE_RELEASE, SmartOperator.EQUALS, "10"),
            )),
            SmartRuleGroup("b", MatchMode.ANY, listOf(
                rule(SmartField.YEAR, SmartOperator.BETWEEN, "1980", "1989"),
                rule(SmartField.FORMAT, SmartOperator.NOT_EQUALS, "FLAC"),
                rule(SmartField.DURATION_SECONDS, SmartOperator.LESS_THAN, "60"),
            )),
            scope = SourceScope.LOCAL,
        )
        val compiled = SmartMixCompiler.compile(complex, now)
        assertEquals(placeholders(compiled.query.sql), compiled.query.argCount)
        assertFalse(compiled.needsKotlinFilter)
        assertTrue(compiled.query.sql.contains("LIMIT 50"))
    }

    @Test
    fun invalidNumberNeverLeavesOrphanArguments() {
        val broken = mix(
            SmartRuleGroup("a", MatchMode.ALL, listOf(
                rule(SmartField.DAYS_SINCE_PLAYED, SmartOperator.EQUALS, "soon"),
                rule(SmartField.YEAR, SmartOperator.BETWEEN, "1990", "x"),
                rule(SmartField.TITLE, SmartOperator.EQUALS, "ok"),
            )),
        )
        val compiled = SmartMixCompiler.compile(broken, now)
        assertEquals(placeholders(compiled.query.sql), compiled.query.argCount)
    }

    @Test
    fun regexRulesRequireKotlinFilterAndDropTheCapFromSql() {
        val regex = mix(
            SmartRuleGroup("a", MatchMode.ALL, listOf(rule(SmartField.TITLE, SmartOperator.REGEX, "\\(")))
        )
        val compiled = SmartMixCompiler.compile(regex, now)
        assertTrue(compiled.needsKotlinFilter)
        assertFalse(compiled.query.sql.contains("LIMIT"))
        assertEquals(placeholders(compiled.query.sql), compiled.query.argCount)
    }

    @Test
    fun evaluatorNormalisesTextAndRejectsMissingNumbers() {
        val live = mix(SmartRuleGroup("a", MatchMode.ALL, listOf(rule(SmartField.TITLE, SmartOperator.REGEX, "\\(live\\)"))))
        assertTrue(SmartMixEvaluator.accepts(live, row(title = "Song (Live)"), now))
        assertFalse(SmartMixEvaluator.accepts(live, row(title = "Song"), now))

        val equals = mix(SmartRuleGroup("a", MatchMode.ALL, listOf(rule(SmartField.TITLE, SmartOperator.EQUALS, "dont stop"))))
        assertTrue(SmartMixEvaluator.accepts(equals, row(title = "Don't Stop"), now))

        val oldSongs = mix(
            SmartRuleGroup("a", MatchMode.ALL, listOf(rule(SmartField.YEAR, SmartOperator.LESS_THAN, "2000"))),
            SmartRuleGroup("b", MatchMode.ALL, listOf(rule(SmartField.TITLE, SmartOperator.REGEX, "^x"))),
        )
        assertFalse(SmartMixEvaluator.accepts(oldSongs, row(year = null, title = "Nope"), now))
    }

    @Test
    fun originIsDerivedFromLocalUriAndIdentity() {
        assertTrue(SmartMixCompiler.BASE_SQL.contains("WHEN t.localUri = t.id THEN 'LOCAL'"))
        assertTrue(SmartMixCompiler.BASE_SQL.contains("ELSE 'HYBRID'"))
    }

    @Test
    fun shorthandParsesOperatorsFromPrefixes() {
        val result = parseShorthand("artist:^A format:FLAC year:1980..1989 title:/\\d/ plays:>2")
        assertEquals(null, result.error)
        assertEquals(
            listOf(
                SmartOperator.STARTS_WITH,
                SmartOperator.EQUALS,
                SmartOperator.BETWEEN,
                SmartOperator.REGEX,
                SmartOperator.GREATER_THAN,
            ),
            result.rules.map { it.operator },
        )
        assertEquals("1989", result.rules[2].valueTo)
    }

    @Test
    fun shorthandReportsBadTokensButKeepsGoodOnes() {
        val result = parseShorthand("artist:A bogus:1 year:soon")
        assertEquals(1, result.rules.size)
        assertTrue(result.error!!.contains("bogus"))
    }
}
