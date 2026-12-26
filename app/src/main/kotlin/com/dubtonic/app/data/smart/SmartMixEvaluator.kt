package com.dubtonic.app.data.smart

import com.dubtonic.app.domain.smart.FieldKind
import com.dubtonic.app.domain.smart.MatchMode
import com.dubtonic.app.domain.smart.SmartMixDefinition
import com.dubtonic.app.domain.smart.SmartOperator
import com.dubtonic.app.domain.smart.SmartRule
import com.dubtonic.app.domain.smart.normalizeText

/**
 * Exact in-memory evaluation of a mix. Used only for the regex post-filter, so it mirrors
 * the SQL semantics in [SmartMixCompiler]: normalised text comparisons, NULL text as empty,
 * NULL numbers never matching. Regex runs on the raw text, because punctuation is what
 * parenthetical patterns look for.
 *
 * Rules are prepared once per pass (regex compiled, normalised target text, numeric bounds
 * parsed) instead of once per track, so a regex mix over a large library does not recompile
 * the same pattern thousands of times.
 */
object SmartMixEvaluator {

    fun filterRows(
        mix: SmartMixDefinition,
        rows: List<SmartRow>,
        nowMs: Long,
    ): List<SmartRow> {
        val active = mix.groups.filter { it.rules.isNotEmpty() }
        if (active.isEmpty()) return rows
        val groups = active.map { group ->
            PreparedGroup(group.match, group.rules.map(::PreparedRule))
        }
        return rows.filter { row -> groups.any { it.matches(row, nowMs) } }
    }

    fun accepts(mix: SmartMixDefinition, row: SmartRow, nowMs: Long): Boolean {
        val active = mix.groups.filter { it.rules.isNotEmpty() }
        if (active.isEmpty()) return true
        return active.any { group ->
            val prepared = group.rules.map(::PreparedRule)
            if (group.match == MatchMode.ALL) {
                prepared.all { it.matches(row, nowMs) }
            } else {
                prepared.any { it.matches(row, nowMs) }
            }
        }
    }

    private class PreparedGroup(
        val match: MatchMode,
        val rules: List<PreparedRule>,
    ) {
        fun matches(row: SmartRow, nowMs: Long): Boolean =
            if (match == MatchMode.ALL) {
                rules.all { it.matches(row, nowMs) }
            } else {
                rules.any { it.matches(row, nowMs) }
            }
    }

    private class PreparedRule(val rule: SmartRule) {
        private val field = rule.field
        private val op = rule.operator
        private val kindOk = op.kind == null || op.kind == field.kind
        private val pattern: Regex? = if (kindOk && op == SmartOperator.REGEX) {
            runCatching { Regex(rule.value.trim(), RegexOption.IGNORE_CASE) }.getOrNull()
        } else {
            null
        }
        private val normalizedValue: String = if (kindOk && field.kind == FieldKind.TEXT &&
            op != SmartOperator.REGEX
        ) {
            normalizeText(rule.value.trim())
        } else {
            ""
        }
        private val from: Double? = if (kindOk && field.kind == FieldKind.NUMBER) {
            SmartMixCompiler.parseNumber(rule.value)
        } else {
            null
        }
        private val to: Double? = if (kindOk && op == SmartOperator.BETWEEN) {
            SmartMixCompiler.parseNumber(rule.valueTo.orEmpty())
        } else {
            null
        }

        fun matches(row: SmartRow, nowMs: Long): Boolean {
            if (!kindOk) return false
            val raw = field.read(row, nowMs)
            return when (field.kind) {
                FieldKind.TEXT -> textMatches(raw as? String)
                FieldKind.NUMBER -> numberMatches((raw as? Number)?.toDouble())
            }
        }

        private fun textMatches(raw: String?): Boolean {
            if (op == SmartOperator.REGEX) {
                return pattern?.containsMatchIn(raw.orEmpty()) == true
            }
            val cell = normalizeText(raw.orEmpty())
            val value = normalizedValue
            return when (op) {
                SmartOperator.EQUALS -> cell == value
                SmartOperator.NOT_EQUALS -> cell != value
                SmartOperator.CONTAINS -> cell.contains(value)
                SmartOperator.STARTS_WITH -> cell.startsWith(value)
                SmartOperator.ENDS_WITH -> cell.endsWith(value)
                else -> false
            }
        }

        private fun numberMatches(cell: Double?): Boolean {
            if (cell == null) return false
            val start = from ?: return false
            return when (op) {
                SmartOperator.EQUALS -> cell == start
                SmartOperator.NOT_EQUALS -> cell != start
                SmartOperator.GREATER_THAN -> cell > start
                SmartOperator.LESS_THAN -> cell < start
                SmartOperator.BETWEEN -> {
                    val end = to ?: return false
                    cell >= minOf(start, end) && cell <= maxOf(start, end)
                }
                else -> false
            }
        }
    }
}
