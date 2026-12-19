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
 */
object SmartMixEvaluator {

    fun accepts(mix: SmartMixDefinition, row: SmartRow, nowMs: Long): Boolean {
        val active = mix.groups.filter { it.rules.isNotEmpty() }
        if (active.isEmpty()) return true
        return active.any { group ->
            val results = group.rules.asSequence().map { ruleMatches(it, row, nowMs) }
            if (group.match == MatchMode.ALL) results.all { it } else results.any { it }
        }
    }

    private fun ruleMatches(rule: SmartRule, row: SmartRow, nowMs: Long): Boolean {
        val field = rule.field
        val op = rule.operator
        if (op.kind != null && op.kind != field.kind) return false
        val raw = field.read(row, nowMs)

        return when (field.kind) {
            FieldKind.TEXT -> textMatches(op, raw as? String, rule)
            FieldKind.NUMBER -> numberMatches(op, (raw as? Number)?.toDouble(), rule)
        }
    }

    private fun textMatches(op: SmartOperator, raw: String?, rule: SmartRule): Boolean {
        if (op == SmartOperator.REGEX) {
            val pattern = runCatching { Regex(rule.value.trim(), RegexOption.IGNORE_CASE) }
                .getOrNull() ?: return false
            return pattern.containsMatchIn(raw.orEmpty())
        }
        val cell = normalizeText(raw.orEmpty())
        val value = normalizeText(rule.value.trim())
        return when (op) {
            SmartOperator.EQUALS -> cell == value
            SmartOperator.NOT_EQUALS -> cell != value
            SmartOperator.CONTAINS -> cell.contains(value)
            SmartOperator.STARTS_WITH -> cell.startsWith(value)
            SmartOperator.ENDS_WITH -> cell.endsWith(value)
            else -> false
        }
    }

    private fun numberMatches(op: SmartOperator, cell: Double?, rule: SmartRule): Boolean {
        if (cell == null) return false
        val from = SmartMixCompiler.parseNumber(rule.value) ?: return false
        return when (op) {
            SmartOperator.EQUALS -> cell == from
            SmartOperator.NOT_EQUALS -> cell != from
            SmartOperator.GREATER_THAN -> cell > from
            SmartOperator.LESS_THAN -> cell < from
            SmartOperator.BETWEEN -> {
                val to = SmartMixCompiler.parseNumber(rule.valueTo.orEmpty()) ?: return false
                cell >= minOf(from, to) && cell <= maxOf(from, to)
            }
            else -> false
        }
    }
}
