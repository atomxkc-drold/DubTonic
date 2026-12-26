package com.dubtonic.app.feature.playlistmaker

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.smart.SavedSmartMix
import com.dubtonic.app.data.smart.SmartMixRepository
import com.dubtonic.app.data.smart.SmartRow
import com.dubtonic.app.domain.smart.MatchMode
import com.dubtonic.app.domain.smart.SMART_PRESETS
import com.dubtonic.app.domain.smart.SmartMixDefinition
import com.dubtonic.app.domain.smart.SmartOperator
import com.dubtonic.app.domain.smart.SmartPreset
import com.dubtonic.app.domain.smart.SmartRule
import com.dubtonic.app.domain.smart.SmartRuleGroup
import com.dubtonic.app.domain.smart.SourceScope
import com.dubtonic.app.domain.smart.SmartField
import com.dubtonic.app.domain.smart.parseShorthand
import com.dubtonic.app.feature.player.PlaybackConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the screen edits that is not part of the saved rule tree. */
data class MakerMeta(
    val editingId: String? = null,
    val shorthand: String = "",
    val shorthandError: String? = null,
    val message: String? = null,
    /** Shuffles the queue order when Preview Mix starts playing. */
    val shufflePreview: Boolean = false,
)

data class PlaylistMakerUiState(
    val definition: SmartMixDefinition = SmartMixDefinition(),
    val matches: List<SmartRow> = emptyList(),
    val meta: MakerMeta = MakerMeta(),
) {
    val matchCount: Int get() = matches.size
    val hasWarning: Boolean get() = matches.isEmpty()
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaylistMakerViewModel @Inject constructor(
    private val repository: SmartMixRepository,
    private val connection: PlaybackConnection,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val definition = MutableStateFlow(SmartMixDefinition(groups = listOf(newGroup())))
    private val meta = MutableStateFlow(MakerMeta())

    /**
     * Debounced so typing in the name or shorthand field does not query on every keystroke.
     * Each new definition cancels the previous live query.
     */
    private val matches: StateFlow<List<SmartRow>> = definition
        .debounce(LIVE_DEBOUNCE_MS)
        .distinctUntilChanged()
        .flatMapLatest { repository.observeMatches(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val state: StateFlow<PlaylistMakerUiState> = combine(definition, matches, meta) { def, rows, m ->
        PlaylistMakerUiState(definition = def, matches = rows, meta = m)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        PlaylistMakerUiState(definition = definition.value, meta = meta.value),
    )

    val presets: List<SmartPreset> = SMART_PRESETS

    /** Saves smart mixes, newest first, so the editor can reopen or delete them. */
    val savedMixes: StateFlow<List<SavedSmartMix>> = repository.observeSaved()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        savedState.get<String>(ARG_MIX_ID)?.let(::loadSaved)
    }

    // region Structure

    fun setName(name: String) = definition.update { it.copy(name = name) }

    fun setScope(scope: SourceScope) = definition.update { it.copy(scope = scope) }

    fun setMaxTracks(max: Int?) = definition.update { it.copy(maxTracks = max) }

    fun toggleShufflePreview() = meta.update { it.copy(shufflePreview = !it.shufflePreview) }

    fun newMix() {
        definition.value = SmartMixDefinition(groups = listOf(newGroup()))
        meta.value = MakerMeta()
    }

    fun loadSavedMix(saved: SavedSmartMix) {
        definition.value = saved.definition
        meta.update {
            it.copy(
                editingId = saved.id,
                shorthand = "",
                shorthandError = null,
                message = "Editing “${saved.definition.name}”",
            )
        }
    }

    fun deleteSavedMix(id: String) {
        viewModelScope.launch {
            repository.delete(id)
            if (meta.value.editingId == id) {
                meta.update { it.copy(editingId = null, message = "Deleted saved mix") }
            }
        }
    }

    fun addGroup() = definition.update { it.copy(groups = it.groups + newGroup()) }

    fun removeGroup(groupId: String) = definition.update { def ->
        def.copy(groups = def.groups.filterNot { it.id == groupId })
    }

    fun toggleGroupMatch(groupId: String) = mapGroup(groupId) { group ->
        group.copy(match = if (group.match == MatchMode.ALL) MatchMode.ANY else MatchMode.ALL)
    }

    fun addRule(groupId: String, rule: SmartRule) = mapGroup(groupId) { it.copy(rules = it.rules + rule) }

    fun updateRule(groupId: String, rule: SmartRule) = mapGroup(groupId) { group ->
        group.copy(rules = group.rules.map { if (it.id == rule.id) rule else it })
    }

    fun removeRule(groupId: String, ruleId: String) = mapGroup(groupId) { group ->
        group.copy(rules = group.rules.filterNot { it.id == ruleId })
    }

    fun addPreset(preset: SmartPreset) = definition.update { it.copy(groups = it.groups + preset.build()) }

    // endregion

    // region Shorthand

    fun setShorthand(text: String) = meta.update { it.copy(shorthand = text, shorthandError = null) }

    /** Adds the parsed tokens as a new ALL group, so they AND together and stay separate from other groups. */
    fun applyShorthand() {
        val result = parseShorthand(meta.value.shorthand)
        meta.update { it.copy(shorthandError = result.error) }
        if (result.rules.isEmpty()) return
        definition.update {
            it.copy(groups = it.groups + SmartRuleGroup(UUID.randomUUID().toString(), MatchMode.ALL, result.rules))
        }
        meta.update { it.copy(shorthand = "") }
    }

    // endregion

    // region Actions

    /** Loads the mix into the queue and starts playing it. Returns false when nothing matches. */
    fun previewMix(onStarted: () -> Unit) {
        viewModelScope.launch {
            val rows = repository.resolve(definition.value)
            if (rows.isEmpty()) {
                setMessage("Nothing matches yet")
                return@launch
            }
            val ordered = if (meta.value.shufflePreview) rows.shuffled() else rows
            connection.play(ordered.map { it.toTrack().toMediaItem() })
            onStarted()
        }
    }

    fun saveMix(onSaved: (String) -> Unit = {}) {
        viewModelScope.launch {
            val def = definition.value.let {
                if (it.name.isBlank()) it.copy(name = generateName(it)) else it
            }
            definition.update { def }
            val id = repository.save(meta.value.editingId, def)
            meta.update { it.copy(editingId = id, message = "Saved “${def.name}”") }
            onSaved(id)
        }
    }

    /** Builds a short descriptive title from the active filters. */
    fun rollName() {
        val current = definition.value
        definition.update { it.copy(name = generateName(current)) }
    }

    fun dismissMessage() = meta.update { it.copy(message = null) }

    // endregion

    private fun loadSaved(id: String) {
        viewModelScope.launch {
            val saved = repository.savedById(id) ?: return@launch
            definition.value = saved.definition
            meta.update { it.copy(editingId = saved.id) }
        }
    }

    private fun setMessage(text: String) = meta.update { it.copy(message = text) }

    private fun mapGroup(groupId: String, transform: (SmartRuleGroup) -> SmartRuleGroup) {
        definition.update { def ->
            def.copy(groups = def.groups.map { if (it.id == groupId) transform(it) else it })
        }
    }

    private fun generateName(def: SmartMixDefinition): String {
        val rules = def.groups.flatMap { it.rules }
        if (rules.isEmpty()) return def.scope.label + " mix"
        val parts = rules.take(2).map(::describe)
        val prefix = if (def.scope == SourceScope.ALL) "" else def.scope.label + " "
        return (prefix + parts.joinToString(" + ")).trim()
    }

    private fun describe(rule: SmartRule): String = when (rule.field) {
        SmartField.IS_LOSSLESS -> "Lossless"
        SmartField.IS_ALBUM_OPENER -> "Album Openers"
        SmartField.IS_ALBUM_CLOSER -> "Album Closers"
        SmartField.LEAP_YEAR -> "Leap Years"
        SmartField.YEAR -> if (rule.operator == SmartOperator.BETWEEN) "${rule.value}s" else rule.value
        SmartField.PLAY_COUNT -> "Unplayed".takeIf { rule.value == "0" } ?: "Played"
        else -> rule.operator.label + " " + rule.value.ifBlank { rule.field.label }
    }

    private fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setDurationMs(durationMs)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
        )
        .build()

    private companion object {
        const val ARG_MIX_ID = "mixId"
        const val LIVE_DEBOUNCE_MS = 150L

        fun newGroup() = SmartRuleGroup(id = UUID.randomUUID().toString())
    }
}
