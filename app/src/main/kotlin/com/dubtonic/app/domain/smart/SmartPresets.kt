package com.dubtonic.app.domain.smart

import java.util.UUID

enum class PresetCategory(val label: String) {
    ODDBALL("Oddball"),
    TECHNICAL("Audiophile"),
    LISTENING("Listening"),
    CATALOG("Catalog"),
}

/** A ready-made rule group. [build] creates fresh rule ids each time it is applied. */
data class SmartPreset(
    val label: String,
    val category: PresetCategory,
    val match: MatchMode = MatchMode.ALL,
    val rules: List<Triple<SmartField, SmartOperator, Pair<String, String?>>>,
) {
    fun build(): SmartRuleGroup = SmartRuleGroup(
        id = UUID.randomUUID().toString(),
        match = match,
        rules = rules.map { (field, op, values) ->
            SmartRule(
                id = UUID.randomUUID().toString(),
                field = field,
                operator = op,
                value = values.first,
                valueTo = values.second,
            )
        },
    )
}

private fun rule(
    field: SmartField,
    op: SmartOperator,
    value: String,
    upper: String? = null,
) = Triple(field, op, value to upper)

val SMART_PRESETS: List<SmartPreset> = listOf(
    SmartPreset(
        "Artist starts with A", PresetCategory.ODDBALL,
        rules = listOf(rule(SmartField.ARTIST, SmartOperator.STARTS_WITH, "a")),
    ),
    SmartPreset(
        "Title has a number", PresetCategory.ODDBALL,
        rules = listOf(rule(SmartField.TITLE, SmartOperator.REGEX, "\\d")),
    ),
    SmartPreset(
        "Single-word titles", PresetCategory.ODDBALL,
        rules = listOf(rule(SmartField.TITLE, SmartOperator.REGEX, "^\\S+$")),
    ),
    SmartPreset(
        "Live, remix or feat", PresetCategory.ODDBALL, match = MatchMode.ANY,
        rules = listOf(rule(SmartField.TITLE, SmartOperator.REGEX, "\\b(live|remix|feat)\\b")),
    ),
    SmartPreset(
        "Parenthetical titles", PresetCategory.ODDBALL,
        rules = listOf(rule(SmartField.TITLE, SmartOperator.REGEX, "[(\\[]")),
    ),
    SmartPreset(
        "Album openers", PresetCategory.ODDBALL,
        rules = listOf(rule(SmartField.IS_ALBUM_OPENER, SmartOperator.EQUALS, "1")),
    ),
    SmartPreset(
        "Album closers", PresetCategory.ODDBALL,
        rules = listOf(rule(SmartField.IS_ALBUM_CLOSER, SmartOperator.EQUALS, "1")),
    ),
    SmartPreset(
        "Micro tracks under 60s", PresetCategory.ODDBALL,
        rules = listOf(rule(SmartField.DURATION_SECONDS, SmartOperator.LESS_THAN, "60")),
    ),
    SmartPreset(
        "Epics over 6 minutes", PresetCategory.ODDBALL,
        rules = listOf(rule(SmartField.DURATION_SECONDS, SmartOperator.GREATER_THAN, "360")),
    ),
    SmartPreset(
        "1980s", PresetCategory.CATALOG,
        rules = listOf(rule(SmartField.YEAR, SmartOperator.BETWEEN, "1980", "1989")),
    ),
    SmartPreset(
        "Leap-year releases", PresetCategory.CATALOG,
        rules = listOf(rule(SmartField.LEAP_YEAR, SmartOperator.EQUALS, "1")),
    ),
    SmartPreset(
        "Ten-year anniversaries", PresetCategory.CATALOG,
        rules = listOf(rule(SmartField.YEARS_SINCE_RELEASE, SmartOperator.EQUALS, "10")),
    ),
    SmartPreset(
        "Mid-album tracks", PresetCategory.CATALOG,
        rules = listOf(rule(SmartField.IS_MID_ALBUM, SmartOperator.EQUALS, "1")),
    ),
    SmartPreset(
        "Lossless", PresetCategory.TECHNICAL,
        rules = listOf(rule(SmartField.IS_LOSSLESS, SmartOperator.EQUALS, "1")),
    ),
    SmartPreset(
        "24-bit hi-res", PresetCategory.TECHNICAL,
        rules = listOf(rule(SmartField.BIT_DEPTH, SmartOperator.GREATER_THAN, "23")),
    ),
    SmartPreset(
        "Never played", PresetCategory.LISTENING,
        rules = listOf(rule(SmartField.PLAY_COUNT, SmartOperator.EQUALS, "0")),
    ),
    SmartPreset(
        "Not in any playlist", PresetCategory.LISTENING,
        rules = listOf(rule(SmartField.PLAYLIST_COUNT, SmartOperator.EQUALS, "0")),
    ),
    SmartPreset(
        "Neglected favourites", PresetCategory.LISTENING,
        rules = listOf(
            rule(SmartField.PLAY_COUNT, SmartOperator.GREATER_THAN, "5"),
            rule(SmartField.DAYS_SINCE_PLAYED, SmartOperator.GREATER_THAN, "180"),
        ),
    ),
)
