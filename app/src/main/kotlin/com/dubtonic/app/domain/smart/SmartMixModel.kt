package com.dubtonic.app.domain.smart

import kotlinx.serialization.Serializable

/** Where a track lives. Derived per row, never stored. */
@Serializable
enum class SourceScope(val label: String) {
    ALL("All Sources"),
    LOCAL("Local"),
    SUBSONIC("Server"),
    HYBRID("Hybrid"),
}

/** Track origin as computed in SQL: LOCAL file, SUBSONIC stream, or HYBRID download of a server track. */
enum class Origin { LOCAL, SUBSONIC, HYBRID }

@Serializable
enum class MatchMode(val label: String) {
    ALL("ALL"),
    ANY("ANY"),
}

enum class FieldKind { TEXT, NUMBER }

@Serializable
enum class SmartOperator(val label: String, val kind: FieldKind?) {
    EQUALS("Equals", null),
    NOT_EQUALS("Does Not Equal", null),
    CONTAINS("Contains", FieldKind.TEXT),
    STARTS_WITH("Starts With", FieldKind.TEXT),
    ENDS_WITH("Ends With", FieldKind.TEXT),
    REGEX("Regex", FieldKind.TEXT),
    GREATER_THAN("Greater Than", FieldKind.NUMBER),
    LESS_THAN("Less Than", FieldKind.NUMBER),
    BETWEEN("Between", FieldKind.NUMBER),
}

@Serializable
data class SmartRule(
    val id: String,
    val field: SmartField,
    val operator: SmartOperator,
    val value: String,
    /** Upper bound for [SmartOperator.BETWEEN]. */
    val valueTo: String? = null,
)

@Serializable
data class SmartRuleGroup(
    val id: String,
    val match: MatchMode = MatchMode.ALL,
    val rules: List<SmartRule> = emptyList(),
)

/** Groups are OR-ed together; rules inside a group follow [SmartRuleGroup.match]. */
@Serializable
data class SmartMixDefinition(
    val name: String = "",
    val scope: SourceScope = SourceScope.ALL,
    /** Null means no cap. */
    val maxTracks: Int? = 50,
    val groups: List<SmartRuleGroup> = emptyList(),
) {
    val isEmpty: Boolean get() = groups.all { it.rules.isEmpty() }
}

val MAX_TRACK_CHOICES: List<Int?> = listOf(25, 50, 100, null)
