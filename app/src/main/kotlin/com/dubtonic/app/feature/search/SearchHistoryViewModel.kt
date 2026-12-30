package com.dubtonic.app.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.R
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.LocalChrome
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Shared recent-search history for every search bar (global search, Library, Smart
 * Library, YouTube Music, add-to-playlist). Backed by the same saved
 * [AppSettings.ui.searchHistory][com.dubtonic.app.domain.settings.UiSettings] list the
 * global Search screen already uses, so a term typed in one bar is available in all
 * of them.
 */
@HiltViewModel
class SearchHistoryViewModel @Inject constructor(
    private val settings: SettingsRepository,
) : ViewModel() {

    val history: StateFlow<List<String>> = settings.settings
        .map { it.ui.searchHistory }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, settings.settings.value.ui.searchHistory)

    fun remember(term: String) {
        val query = term.trim()
        if (query.isEmpty()) return
        viewModelScope.launch {
            settings.update { saved ->
                val history = (listOf(query) + saved.ui.searchHistory)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(MAX_HISTORY)
                saved.copy(ui = saved.ui.copy(searchHistory = history))
            }
        }
    }

    fun clear() {
        viewModelScope.launch {
            settings.update { it.copy(ui = it.ui.copy(searchHistory = emptyList())) }
        }
    }

    private companion object {
        const val MAX_HISTORY = 12
    }
}

/** Recent-search chips shown under any search field while its query is empty. */
@Composable
fun SearchHistoryStrip(
    history: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 0.dp,
) {
    if (history.isEmpty()) return
    val chrome = LocalChrome.current
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.search_history_title),
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.search_history_clear),
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = horizontalPadding, end = horizontalPadding, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            history.forEach { term ->
                ChromeChip(
                    label = term,
                    selected = false,
                    onClick = { onPick(term) },
                )
            }
        }
    }
}
