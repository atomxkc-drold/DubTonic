package com.dubtonic.app.feature.playlistmaker

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.smart.FieldKind
import com.dubtonic.app.domain.smart.MAX_TRACK_CHOICES
import com.dubtonic.app.domain.smart.PresetCategory
import com.dubtonic.app.domain.smart.SMART_PRESETS
import com.dubtonic.app.domain.smart.SmartField
import com.dubtonic.app.domain.smart.SmartOperator
import com.dubtonic.app.domain.smart.SmartPreset
import com.dubtonic.app.domain.smart.SmartRule
import com.dubtonic.app.domain.smart.SourceScope
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromePanel
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.SectionLabel
import com.dubtonic.app.ui.chrome.chromeFieldColors
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.feature.library.CompactListRow
import com.dubtonic.app.feature.library.DetailedListRow
import com.dubtonic.app.feature.library.ListCard
import com.dubtonic.app.feature.library.ListDetailedCard
import com.dubtonic.app.feature.library.ListGridTile
import com.dubtonic.app.feature.library.listGridColumnsFor
import com.dubtonic.app.feature.library.listLayoutFor
import com.dubtonic.app.feature.library.listLayoutItems
import java.util.UUID

private class EditorTarget(val groupId: String, val rule: SmartRule?)

/**
 * Playlist Maker: builds a rule tree over the library and previews or saves it. The live
 * query and all state sit in [PlaylistMakerViewModel]; this file only renders and routes.
 */
@Composable
fun PlaylistMakerScreen(
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    viewModel: PlaylistMakerViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val savedMixes by viewModel.savedMixes.collectAsStateWithLifecycle()
    val chrome = LocalChrome.current
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    var presetsOpen by remember { mutableStateOf(false) }
    var savedOpen by remember { mutableStateOf(false) }
    val def = state.definition

    Box(modifier = Modifier.fillMaxSize()) {
        ChromeBackdrop(modifier = Modifier.fillMaxSize())

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ChromeTopBar(
                    title = "Smart Mix",
                    kicker = "On-device rules",
                    onBack = onBack,
                    action = { MatchCountBadge(count = state.matchCount) },
                )
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = def.name,
                        onValueChange = viewModel::setName,
                        placeholder = { Text("Name this mix") },
                        singleLine = true,
                        shape = CircleShape,
                        colors = chromeFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(
                                chrome.ink.copy(alpha = 0.08f)
                                    .pillOpacity(LocalPillTransparency.current),
                            )
                            
                            .clickable(onClick = viewModel::rollName),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Generate a name", tint = chrome.ink)
                    }
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MakerPill(
                        label = "Saved mixes (${savedMixes.size})",
                        selected = false,
                        onClick = { savedOpen = true },
                    )
                    if (state.meta.editingId != null) {
                        MakerPill(
                            label = "New mix",
                            selected = false,
                            onClick = viewModel::newMix,
                        )
                    }
                }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SourceScope.entries.forEach { scope ->
                        MakerPill(
                            label = scope.label,
                            selected = def.scope == scope,
                            onClick = { viewModel.setScope(scope) },
                        )
                    }
                }
            }

            item { GroupsHeader() }

            itemsIndexed(def.groups) { index, group ->
                RuleGroupCard(
                    index = index,
                    group = group,
                    onToggleMatch = { viewModel.toggleGroupMatch(group.id) },
                    onRemoveGroup = { viewModel.removeGroup(group.id) },
                    onEditRule = { rule -> editor = EditorTarget(group.id, rule) },
                    onRemoveRule = { rule -> viewModel.removeRule(group.id, rule.id) },
                    onAddCustom = { editor = EditorTarget(group.id, null) },
                    onAddPreset = { presetsOpen = true },
                )
            }

            item {
                MakerPill(
                    label = "+ Add group (OR)",
                    selected = false,
                    onClick = viewModel::addGroup,
                )
            }

            item {
                SectionLabel(
                    index = "02",
                    title = "Quick rules",
                    hint = "Shorthand · limit · order",
                )
            }

            item {
                ShorthandField(
                    value = state.meta.shorthand,
                    error = state.meta.shorthandError,
                    onChange = viewModel::setShorthand,
                    onApply = viewModel::applyShorthand,
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "LIMIT",
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.2.sp,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MAX_TRACK_CHOICES.forEach { choice ->
                            MakerPill(
                                label = choice?.toString() ?: "All",
                                selected = def.maxTracks == choice,
                                onClick = { viewModel.setMaxTracks(choice) },
                            )
                        }
                        MakerPill(
                            label = if (state.meta.shufflePreview) "Shuffle preview · On"
                            else "Shuffle preview · Off",
                            selected = state.meta.shufflePreview,
                            onClick = viewModel::toggleShufflePreview,
                        )
                    }
                }
            }

            item {
                SectionLabel(
                    index = "03",
                    title = "Live preview",
                    hint = if (state.matchCount == 0) "No matches"
                    else trackCountLabel(state.matchCount),
                )
            }

            if (state.matches.isEmpty()) {
                item {
                    Text(
                        text = "Nothing matches yet. Loosen a rule or switch a group to ANY.",
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                item {
                    ChromePanel(shape = RoundedCornerShape(24.dp)) {
                        state.matches.take(PREVIEW_ROWS).forEach { row ->
                            PreviewRow(row = row)
                        }
                        if (state.matchCount > PREVIEW_ROWS) {
                            Text(
                                text = "+ ${state.matchCount - PREVIEW_ROWS} more",
                                color = chrome.muted,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        BottomDock(
            modifier = Modifier.align(Alignment.BottomCenter),
            message = state.meta.message,
            onDismissMessage = viewModel::dismissMessage,
            onPreview = { viewModel.previewMix(onStarted = onOpenPlayer) },
            onSave = { viewModel.saveMix() },
        )
    }

    editor?.let { target ->
        RuleEditorSheet(
            initial = target.rule,
            onDismiss = { editor = null },
            onDone = { rule ->
                if (target.rule == null) viewModel.addRule(target.groupId, rule)
                else viewModel.updateRule(target.groupId, rule)
                editor = null
            },
        )
    }

    if (presetsOpen) {
        PresetSheet(
            onDismiss = { presetsOpen = false },
            onPick = { preset ->
                viewModel.addPreset(preset)
                presetsOpen = false
            },
        )
    }

    if (savedOpen) {
        SavedMixesSheet(
            mixes = savedMixes,
            editingId = state.meta.editingId,
            onDismiss = { savedOpen = false },
            onPick = { saved ->
                viewModel.loadSavedMix(saved)
                savedOpen = false
            },
            onDelete = viewModel::deleteSavedMix,
        )
    }
}

private fun trackCountLabel(count: Int): String =
    if (count == 1) "1 track" else "$count tracks"

private const val PREVIEW_ROWS = 6

@Composable
private fun GroupsHeader() {
    SectionLabel(index = "01", title = "Rule groups", hint = "Groups OR together")
}

@Composable
private fun MatchCountBadge(count: Int) {
    val chrome = LocalChrome.current
    val warning = count == 0
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                (if (warning) BrandYellow.copy(alpha = 0.22f) else chrome.ink.copy(alpha = 0.08f))
                    .pillOpacity(LocalPillTransparency.current),
            )
            
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = trackCountLabel(count),
            color = if (warning) BrandYellow else chrome.ink,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ShorthandField(
    value: String,
    error: String?,
    onChange: (String) -> Unit,
    onApply: () -> Unit,
) {
    val chrome = LocalChrome.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                placeholder = { Text("artist:^A format:FLAC year:1980..1989", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = CircleShape,
                colors = chromeFieldColors(),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            MakerPill(label = "Add", selected = true, onClick = onApply)
        }
        if (error != null) {
            Text(text = error, color = BrandYellow, style = MaterialTheme.typography.labelMedium)
        } else {
            Text(
                text = "Tokens: ^start  end$  ~contains  !not  >n  <n  a..b  /regex/",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun BottomDock(
    message: String?,
    onDismissMessage: () -> Unit,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (message != null) {
            Text(
                text = message,
                color = chrome.ink,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        chrome.ink.copy(alpha = 0.10f)
                            .pillOpacity(LocalPillTransparency.current),
                    )
                    .clickable(onClick = onDismissMessage)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DockPill(label = "Preview Mix", onClick = onPreview, primary = false, modifier = Modifier.weight(1f))
            DockPill(label = "Save Mix", onClick = onSave, primary = true, modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RuleEditorSheet(
    initial: SmartRule?,
    onDismiss: () -> Unit,
    onDone: (SmartRule) -> Unit,
) {
    val chrome = LocalChrome.current
    var field by remember { mutableStateOf(initial?.field ?: SmartField.TITLE) }
    var operator by remember {
        mutableStateOf(initial?.operator?.takeIf { allowedOperators(field).contains(it) } ?: allowedOperators(field).first())
    }
    var value by remember { mutableStateOf(initial?.value.orEmpty()) }
    var valueTo by remember { mutableStateOf(initial?.valueTo.orEmpty()) }
    val validationError = remember(field, operator, value, valueTo) {
        ruleValidationError(field, operator, value, valueTo)
    }

    fun changeField(next: SmartField) {
        field = next
        if (operator !in allowedOperators(next)) operator = allowedOperators(next).first()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Field", color = chrome.muted, style = MaterialTheme.typography.labelSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SmartField.entries.forEach { option ->
                    MakerPill(label = option.label, selected = option == field, onClick = { changeField(option) })
                }
            }

            Text("Operator", color = chrome.muted, style = MaterialTheme.typography.labelSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                allowedOperators(field).forEach { op ->
                    MakerPill(label = op.label, selected = op == operator, onClick = { operator = op })
                }
            }

            Text("Value", color = chrome.muted, style = MaterialTheme.typography.labelSmall)
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = operator != SmartOperator.REGEX,
                shape = RoundedCornerShape(20.dp),
                colors = chromeFieldColors(),
                placeholder = { Text(valuePlaceholder(field, operator)) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (operator == SmartOperator.BETWEEN) {
                OutlinedTextField(
                    value = valueTo,
                    onValueChange = { valueTo = it },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    colors = chromeFieldColors(),
                    placeholder = { Text("Upper bound") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (validationError != null) {
                Text(
                    text = validationError,
                    color = BrandYellow,
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            DockPill(
                label = if (validationError == null) "Done" else "Fix the value first",
                primary = validationError == null,
                onClick = {
                    if (validationError == null) {
                        onDone(
                            SmartRule(
                                id = initial?.id ?: UUID.randomUUID().toString(),
                                field = field,
                                operator = operator,
                                value = value.trim(),
                                valueTo = valueTo.trim()
                                    .takeIf { operator == SmartOperator.BETWEEN },
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetSheet(
    onDismiss: () -> Unit,
    onPick: (SmartPreset) -> Unit,
) {
    val chrome = LocalChrome.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PresetCategory.entries.forEach { category ->
                val presets = SMART_PRESETS.filter { it.category == category }
                if (presets.isEmpty()) return@forEach
                item(key = category.name) {
                    Text(
                        text = category.label.uppercase(),
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(presets, key = { it.label }) { preset ->
                    MakerPill(
                        label = preset.label,
                        selected = false,
                        onClick = { onPick(preset) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedMixesSheet(
    mixes: List<com.dubtonic.app.data.smart.SavedSmartMix>,
    editingId: String?,
    onDismiss: () -> Unit,
    onPick: (com.dubtonic.app.data.smart.SavedSmartMix) -> Unit,
    onDelete: (String) -> Unit,
) {
    val chrome = LocalChrome.current
    val layout = listLayoutFor(AppListCategory.MIXES)
    val gridColumns = listGridColumnsFor(AppListCategory.MIXES)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    text = "SAVED MIXES",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.2.sp,
                )
            }
            if (mixes.isEmpty()) {
                item {
                    Text(
                        text = "No saved mixes yet. Build rules and tap Save Mix.",
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (layout == AppListLayout.PILLS) {
                items(mixes, key = { it.id }) { saved ->
                    val def = saved.definition
                    val ruleCount = def.groups.sumOf { it.rules.size }
                    val groupCount = def.groups.size
                    val current = saved.id == editingId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                (if (current) chrome.accent.copy(alpha = 0.16f)
                                else chrome.ink.copy(alpha = 0.07f))
                                    .pillOpacity(LocalPillTransparency.current),
                            )
                            .clickable { onPick(saved) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = def.name.ifBlank { "Untitled mix" },
                                color = chrome.ink,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${def.scope.label} · ${
                                    if (groupCount == 1) "1 group" else "$groupCount groups"
                                } · ${
                                    if (ruleCount == 1) "1 rule" else "$ruleCount rules"
                                } · ${
                                    def.maxTracks?.let { "max $it" } ?: "unlimited"
                                }",
                                color = chrome.muted,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { onDelete(saved.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Delete saved mix",
                                tint = chrome.muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            } else {
                listLayoutItems(
                    items = mixes,
                    layout = layout,
                    gridColumns = gridColumns,
                    itemKey = { it.id },
                ) { saved, itemLayout ->
                    val def = saved.definition
                    val ruleCount = def.groups.sumOf { it.rules.size }
                    val groupCount = def.groups.size
                    val title = def.name.ifBlank { "Untitled mix" }
                    val subtitle = "${def.scope.label} · ${
                        if (groupCount == 1) "1 group" else "$groupCount groups"
                    } · ${
                        if (ruleCount == 1) "1 rule" else "$ruleCount rules"
                    }"
                    val detail = "${subtitle} · ${
                        def.maxTracks?.let { "max $it" } ?: "unlimited"
                    }"
                    val deleteButton: @Composable () -> Unit = {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { onDelete(saved.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Delete saved mix",
                                tint = chrome.muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    when (itemLayout) {
                        AppListLayout.PILLS -> Unit
                        AppListLayout.COMPACT_LIST -> CompactListRow(
                            title = title,
                            subtitle = subtitle,
                            onClick = { onPick(saved) },
                            leading = { MixGlyph(Modifier.fillMaxSize(), 9.dp) },
                            trailing = { deleteButton() },
                        )
                        AppListLayout.DETAILED_LIST -> DetailedListRow(
                            title = title,
                            subtitle = subtitle,
                            detail = detail,
                            onClick = { onPick(saved) },
                            leading = { MixGlyph(Modifier.fillMaxSize(), 14.dp) },
                            trailing = { deleteButton() },
                        )
                        AppListLayout.CARDS -> ListCard(
                            title = title,
                            subtitle = "${def.scope.label} · ${
                                if (groupCount == 1) "1 group" else "$groupCount groups"
                            }",
                            onClick = { onPick(saved) },
                            art = { modifier -> MixGlyph(modifier, 16.dp) },
                        )
                        AppListLayout.DETAILED_CARDS -> ListDetailedCard(
                            title = title,
                            subtitle = subtitle,
                            detail = detail,
                            onClick = { onPick(saved) },
                            leading = { MixGlyph(Modifier.fillMaxSize(), 18.dp) },
                            trailing = { deleteButton() },
                        )
                        AppListLayout.GRID -> ListGridTile(
                            title = title,
                            subtitle = "${def.scope.label} · ${
                                if (groupCount == 1) "1 group" else "$groupCount groups"
                            }",
                            onClick = { onPick(saved) },
                            showSubtitle = gridColumns <= 3,
                            art = { modifier -> MixGlyph(modifier, 14.dp) },
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun MixGlyph(modifier: Modifier = Modifier, radius: androidx.compose.ui.unit.Dp = 14.dp) {
    val chrome = LocalChrome.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius))
            .background(chrome.accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = chrome.accent,
            modifier = Modifier.size(22.dp),
        )
    }
}

private fun ruleValidationError(
    field: SmartField,
    operator: SmartOperator,
    value: String,
    valueTo: String,
): String? {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return "Enter a value."
    if (operator == SmartOperator.REGEX) {
        return runCatching { Regex(trimmed) }.exceptionOrNull()?.let { "Invalid regex: ${it.message}" }
    }
    if (field.kind == FieldKind.NUMBER) {
        val lower = trimmed.toDoubleOrNull() ?: return "Enter a number."
        if (operator == SmartOperator.BETWEEN) {
            val upper = valueTo.trim().toDoubleOrNull() ?: return "Enter an upper bound number."
            if (upper < lower) return "Upper bound must be at least the lower bound."
        }
    }
    return null
}

private fun allowedOperators(field: SmartField): List<SmartOperator> =
    SmartOperator.entries.filter { op ->
        op.kind == null || op.kind == field.kind
    }.let { ops ->
        if (field.kind == FieldKind.TEXT) ops else ops.filterNot { it == SmartOperator.REGEX }
    }

private fun valuePlaceholder(field: SmartField, op: SmartOperator): String = when {
    op == SmartOperator.REGEX -> "Regular expression, e.g. \\(|\\["
    field.kind == FieldKind.NUMBER -> "Number"
    else -> "Text"
}
