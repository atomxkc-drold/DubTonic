package com.dubtonic.app.feature.playlistmaker

import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillOpacity
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.smart.SmartRow
import com.dubtonic.app.domain.smart.MatchMode
import com.dubtonic.app.domain.smart.Origin
import com.dubtonic.app.domain.smart.SmartOperator
import com.dubtonic.app.domain.smart.SmartRule
import com.dubtonic.app.domain.smart.SmartRuleGroup
import com.dubtonic.app.feature.player.CodecQualityBadge
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.ChromePanel
import com.dubtonic.app.ui.chrome.LocalChrome

/** Compresses on press with a bouncy spring, then springs back. Replaces the Material ripple on pills. */
@Composable
fun Modifier.springPress(
    interaction: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "pillPress",
    )
    return this.scale(scale)
}

/** Capsule pill used for filters, scope toggles and limit selectors. */
@Composable
fun MakerPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    warning: Boolean = false,
) {
    val chrome = LocalChrome.current
    val interaction = remember { MutableInteractionSource() }
    val fill = when {
        warning -> BrandYellow.copy(alpha = 0.22f)
        selected -> chrome.accent
        else -> chrome.ink.copy(alpha = 0.07f)
    }
    val ink = if (selected && !warning) chrome.accentInk else chrome.ink
    Box(
        modifier = modifier
            .springPress(interaction)
            .height(36.dp)
            .clip(CircleShape)
            .pillBlur()
            .background(fill.pillOpacity(LocalPillTransparency.current))
            
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = ink,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** Filled capsule for the sticky dock: Preview Mix and Save Mix. */
@Composable
fun DockPill(
    label: String,
    onClick: () -> Unit,
    primary: Boolean,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .springPress(interaction)
            .height(52.dp)
            .clip(CircleShape)
            .background(
                (if (primary) chrome.accent else chrome.ink.copy(alpha = 0.10f))
                    .pillOpacity(LocalPillTransparency.current),
            )
            
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (primary) chrome.accentInk else chrome.ink,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Readable form of one rule, shown inside its pill. */
fun SmartRule.summary(): String {
    val op = when (operator) {
        SmartOperator.EQUALS -> "="
        SmartOperator.NOT_EQUALS -> "≠"
        SmartOperator.CONTAINS -> "contains"
        SmartOperator.STARTS_WITH -> "starts with"
        SmartOperator.ENDS_WITH -> "ends with"
        SmartOperator.REGEX -> "matches"
        SmartOperator.GREATER_THAN -> ">"
        SmartOperator.LESS_THAN -> "<"
        SmartOperator.BETWEEN -> "between"
    }
    val value = when (operator) {
        SmartOperator.BETWEEN -> "$value–${valueTo.orEmpty()}"
        SmartOperator.REGEX -> "/$value/"
        else -> value.ifBlank { "…" }
    }
    return "${field.label} $op $value"
}

/** Tap the body to edit; tap × to remove. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulePill(
    rule: SmartRule,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .springPress(interaction)
            .height(36.dp)
            .clip(CircleShape)
            .background(
                chrome.ink.copy(alpha = 0.08f)
                    .pillOpacity(LocalPillTransparency.current),
            )
            ,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = rule.summary(),
            color = chrome.ink,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clickable(interactionSource = interaction, indication = null, onClick = onEdit)
                .padding(start = 14.dp, end = 6.dp),
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove)
                .padding(end = 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Remove rule",
                tint = chrome.muted,
                modifier = Modifier.size(14.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
    }
}

/** One OR-branch of the mix. Its rules combine with the group's ALL / ANY toggle. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuleGroupCard(
    index: Int,
    group: SmartRuleGroup,
    onToggleMatch: () -> Unit,
    onRemoveGroup: () -> Unit,
    onEditRule: (SmartRule) -> Unit,
    onRemoveRule: (SmartRule) -> Unit,
    onAddCustom: () -> Unit,
    onAddPreset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    ChromePanel(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "GROUP ${index + 1}",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.weight(1f))
            MakerPill(
                label = "Match ${group.match.label}",
                selected = group.match == MatchMode.ANY,
                onClick = onToggleMatch,
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemoveGroup),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Remove group", tint = chrome.muted, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            group.rules.forEach { rule ->
                RulePill(
                    rule = rule,
                    onEdit = { onEditRule(rule) },
                    onRemove = { onRemoveRule(rule) },
                )
            }
            MakerPill(label = "+ Custom Rule", selected = false, onClick = onAddCustom)
            MakerPill(label = "+ Preset Filter", selected = false, onClick = onAddPreset)
        }
    }
}

/** Source tag: L = on-device file, S = Subsonic stream, H = Subsonic track with an offline copy. */
@Composable
fun SourceTag(origin: Origin) {
    val chrome = LocalChrome.current
    val letter = when (origin) {
        Origin.LOCAL -> "L"
        Origin.SUBSONIC -> "S"
        Origin.HYBRID -> "H"
    }
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(chrome.ink.copy(alpha = 0.10f))
            ,
        contentAlignment = Alignment.Center,
    ) {
        Text(text = letter, color = chrome.ink, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

fun SmartRow.originOrNull(): Origin = runCatching { Origin.valueOf(origin) }.getOrDefault(Origin.SUBSONIC)

/** One sample match: title, artist, format badge and source tag. */
@Composable
fun PreviewRow(row: SmartRow, modifier: Modifier = Modifier) {
    val chrome = LocalChrome.current
    val track: Track = row.toTrack()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SourceTag(row.originOrNull())
        Column(Modifier.weight(1f)) {
            Text(
                text = row.title,
                color = chrome.ink,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = row.artist,
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CodecQualityBadge(track = track)
    }
}
