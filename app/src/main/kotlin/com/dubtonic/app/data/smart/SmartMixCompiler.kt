package com.dubtonic.app.data.smart

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.dubtonic.app.domain.smart.FieldKind
import com.dubtonic.app.domain.smart.MatchMode
import com.dubtonic.app.domain.smart.SmartMixDefinition
import com.dubtonic.app.domain.smart.SmartOperator
import com.dubtonic.app.domain.smart.SmartRule
import com.dubtonic.app.domain.smart.SourceScope
import com.dubtonic.app.domain.smart.SqlBinder
import com.dubtonic.app.domain.smart.normalizeText

/**
 * Turns a [SmartMixDefinition] into a parameterised SQLite query. Every user value is bound
 * as an argument, never concatenated, so a rule value cannot change the query's shape.
 *
 * SQLite has no REGEXP function on Android, so regex rules compile to a permissive `1` and
 * [CompiledSmartQuery.needsKotlinFilter] tells the repository to apply the exact match in
 * Kotlin. Every other predicate is monotone (no negated sub-trees), so replacing a regex
 * with `1` only widens the result, never drops a real match.
 */
data class CompiledSmartQuery(
    val query: SupportSQLiteQuery,
    val needsKotlinFilter: Boolean,
    /** Cap to apply after filtering. Null when there is none. */
    val maxTracks: Int?,
)

object SmartMixCompiler {

    /** Derived per-track columns. Aliases here are what [SmartRow] and the fields read. */
    const val BASE_SQL = """
        SELECT t.id AS id,
               t.title AS title,
               t.artist AS artist,
               t.album AS album,
               t.genre AS genre,
               t.format AS format,
               t.year AS year,
               t.durationMs AS durationMs,
               t.trackNumber AS trackNumber,
               t.sampleRateHz AS sampleRateHz,
               t.bitsPerSample AS bitsPerSample,
               t.bitrateKbps AS bitrateKbps,
               t.localUri AS localUri,
               CASE WHEN t.localUri IS NULL THEN 'SUBSONIC'
                    WHEN t.localUri = t.id THEN 'LOCAL'
                    ELSE 'HYBRID' END AS origin,
               COALESCE(s.playCount, 0) AS playCount,
               s.lastPlayedAtMs AS lastPlayedAtMs,
               (SELECT COUNT(*) FROM playlist_entries pe WHERE pe.trackId = t.id) AS playlistCount,
               (SELECT MAX(a.trackNumber) FROM tracks a WHERE a.albumId = t.albumId) AS albumMaxTrack,
               (SELECT COUNT(*) FROM tracks a WHERE a.albumId = t.albumId) AS albumTrackCount
        FROM tracks t
        LEFT JOIN play_stats s ON s.trackId = t.id
    """

    private const val ORDER_SQL =
        " ORDER BY r.artist COLLATE NOCASE, r.album COLLATE NOCASE, r.trackNumber"

    fun compile(mix: SmartMixDefinition, nowMs: Long): CompiledSmartQuery {
        val binder = SqlBinder(nowMs)
        val clauses = mutableListOf<String>()

        scopeClause(mix.scope)?.let(clauses::add)

        val activeGroups = mix.groups.filter { group -> group.rules.isNotEmpty() }
        if (activeGroups.isNotEmpty()) {
            val groupSql = activeGroups.map { group ->
                val joiner = if (group.match == MatchMode.ALL) " AND " else " OR "
                val rules = group.rules.joinToString(joiner) { rule -> ruleSql(rule, binder) }
                "($rules)"
            }
            clauses += "(" + groupSql.joinToString(" OR ") + ")"
        }

        val needsKotlin = mix.groups.any { group ->
            group.rules.any { it.operator == SmartOperator.REGEX }
        }
        val cap = mix.maxTracks?.takeIf { it > 0 }

        val sql = buildString {
            append("SELECT * FROM (").append(BASE_SQL.trimIndent()).append(") r")
            if (clauses.isNotEmpty()) append(" WHERE ").append(clauses.joinToString(" AND "))
            append(ORDER_SQL)
            if (!needsKotlin && cap != null) append(" LIMIT ").append(cap)
        }

        return CompiledSmartQuery(
            query = SimpleSQLiteQuery(sql, binder.args.toTypedArray()),
            needsKotlinFilter = needsKotlin,
            maxTracks = cap,
        )
    }

    private fun scopeClause(scope: SourceScope): String? = when (scope) {
        SourceScope.ALL -> null
        SourceScope.LOCAL -> "r.origin = 'LOCAL'"
        SourceScope.SUBSONIC -> "r.origin = 'SUBSONIC'"
        SourceScope.HYBRID -> "r.origin = 'HYBRID'"
    }

    private fun ruleSql(rule: SmartRule, binder: SqlBinder): String {
        val field = rule.field
        val op = rule.operator
        val kindOk = op.kind == null || op.kind == field.kind
        if (!kindOk) return "0"
        if (op == SmartOperator.REGEX) return "1"
        // Validate before binding anything: a column expression may bind arguments of its own.
        if (field.kind == FieldKind.NUMBER && !isValidNumberRule(rule)) return "0"

        val column = field.sql(binder)
        return when (field.kind) {
            FieldKind.TEXT -> textRule(column, op, rule.value, binder)
            FieldKind.NUMBER -> numberRule(column, op, rule, binder)
        }
    }

    private fun textRule(column: String, op: SmartOperator, raw: String, binder: SqlBinder): String {
        val value = normalizeText(raw.trim())
        return when (op) {
            SmartOperator.EQUALS -> "$column = ${binder.bind(value)}"
            SmartOperator.NOT_EQUALS -> "$column <> ${binder.bind(value)}"
            SmartOperator.CONTAINS -> "$column LIKE '%' || ${binder.bind(escapeLike(value))} || '%' ESCAPE '\\'"
            SmartOperator.STARTS_WITH -> "$column LIKE ${binder.bind(escapeLike(value))} || '%' ESCAPE '\\'"
            SmartOperator.ENDS_WITH -> "$column LIKE '%' || ${binder.bind(escapeLike(value))} ESCAPE '\\'"
            else -> "0"
        }
    }

    private fun isValidNumberRule(rule: SmartRule): Boolean = when (rule.operator) {
        SmartOperator.BETWEEN ->
            parseNumber(rule.value) != null && parseNumber(rule.valueTo.orEmpty()) != null
        else -> parseNumber(rule.value) != null
    }

    private fun numberRule(column: String, op: SmartOperator, rule: SmartRule, binder: SqlBinder): String {
        val from = parseNumber(rule.value) ?: return "0"
        return when (op) {
            SmartOperator.EQUALS -> "$column = ${binder.bind(from)}"
            SmartOperator.NOT_EQUALS -> "$column <> ${binder.bind(from)}"
            SmartOperator.GREATER_THAN -> "$column > ${binder.bind(from)}"
            SmartOperator.LESS_THAN -> "$column < ${binder.bind(from)}"
            SmartOperator.BETWEEN -> {
                val to = parseNumber(rule.valueTo.orEmpty()) ?: return "0"
                "$column BETWEEN ${binder.bind(minOf(from, to))} AND ${binder.bind(maxOf(from, to))}"
            }
            else -> "0"
        }
    }

    /** Escapes LIKE wildcards so a value like `100%` matches literally. */
    private fun escapeLike(value: String): String =
        value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    /** Shared with the Kotlin evaluator so both paths read a number the same way. */
    fun parseNumber(value: String): Double? = value.trim().toDoubleOrNull()
}
