package com.dubtonic.app.feature.soundpulse

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class SoundPulseState(
    val loading: Boolean = true,
    val range: PulseRange = PulseRange.ALL,
    val snapshot: SoundPulseSnapshot? = null,
)

@HiltViewModel
class SoundPulseViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
) : ViewModel() {

    private val range = MutableStateFlow(PulseRange.ALL)

    /** Recomputes "now" when the page is shown again, so the streaks stay honest. */
    private val now = MutableStateFlow(System.currentTimeMillis())

    val state: StateFlow<SoundPulseState> = combine(
        repository.observeTracks(),
        repository.observePlayEvents(),
        repository.observePlayStats(),
        range,
        now,
    ) { tracks, events, stats, selected, moment ->
        SoundPulseState(
            loading = false,
            range = selected,
            snapshot = computeSoundPulse(
                tracks = tracks,
                events = events,
                stats = stats,
                range = selected,
                now = moment,
                artUri = ::artUri,
            ),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoundPulseState())

    fun select(value: PulseRange) {
        range.value = value
    }

    fun refresh() {
        now.value = System.currentTimeMillis()
    }

    private fun artUri(coverArtId: String?): Uri? = coverArtId
        ?.takeIf { it.isNotBlank() }
        ?.let { id -> runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull() }
}
