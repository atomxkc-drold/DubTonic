package com.dubtonic.app.domain.smart

import java.util.UUID

/**
 * Parses quick tokens such as `artist:^A format:FLAC year:1980..1989`.
 *
 * Value prefixes choose the operator:
 *  - `^x`  starts with      - `x$`  ends with       - `~x`  contains
 *  - `!x`  does not equal   - `>n`  greater than    - `<n`  less than
 *  - `a..b` between         - `/re/` regex          - `x`   equals
 *
 * Returns the rules plus a message for the first token that could not be read. Partial
 * input still produces rules for the valid tokens.
 */
data class ShorthandResult(
    val rules: List<SmartRule>,
    val error: String?,
)

fun parseShorthand(input: String): ShorthandResult {
    val tokens = input.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val rules = mutableListOf<SmartRule>()
    for (token in tokens) {
        val colon = token.indexOf(':')
        if (colon <= 0 || colon == token.lastIndex) {
            return ShorthandResult(rules, "“$token” should look like field:value")
        }
        val field = SmartField.byShorthand(token.substring(0, colon))
            ?: return ShorthandResult(rules, "Unknown field “${token.substring(0, colon)}”")
        val rule = ruleFor(field, token.substring(colon + 1))
            ?: return ShorthandResult(rules, "“$token” needs numbers for ${field.label}")
        rules += rule
    }
    return ShorthandResult(rules, null)
}

private fun ruleFor(field: SmartField, raw: String): SmartRule? {
    fun make(op: SmartOperator, value: String, upper: String? = null) = SmartRule(
        id = UUID.randomUUID().toString(),
        field = field,
        operator = op,
        value = value,
        valueTo = upper,
    )

    val isNumber = field.kind == FieldKind.NUMBER
    return when {
        raw.length >= 2 && raw.startsWith("/") && raw.endsWith("/") ->
            make(SmartOperator.REGEX, raw.substring(1, raw.lastIndex))
        raw.startsWith("!") -> make(SmartOperator.NOT_EQUALS, raw.drop(1))
        raw.startsWith("^") -> make(SmartOperator.STARTS_WITH, raw.drop(1))
        raw.endsWith("$") && raw.length > 1 -> make(SmartOperator.ENDS_WITH, raw.dropLast(1))
        raw.startsWith("~") -> make(SmartOperator.CONTAINS, raw.drop(1))
        raw.startsWith(">") && isNumber -> make(SmartOperator.GREATER_THAN, raw.drop(1))
        raw.startsWith("<") && isNumber -> make(SmartOperator.LESS_THAN, raw.drop(1))
        isNumber && raw.contains("..") -> {
            val (lo, hi) = raw.split("..", limit = 2)
            if (lo.toDoubleOrNull() == null || hi.toDoubleOrNull() == null) null
            else make(SmartOperator.BETWEEN, lo, hi)
        }
        isNumber && raw.toDoubleOrNull() == null -> null
        else -> make(SmartOperator.EQUALS, raw)
    }
}
