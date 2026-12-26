package com.dubtonic.app.feature.soundpulse

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.R
import com.dubtonic.app.feature.detail.DetailArtwork
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromePanel
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.SectionLabel
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.theme.PillShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The SoundPulse dashboard: listening time, the hours it happened in, obsessions and
 * forgotten favourites, the shape of the collection, and the leaders for the chosen window.
 * It is built from the same chrome, glass panels and mono labels as the rest of the app.
 */
@Composable
fun SoundPulseScreen(
    onBack: () -> Unit,
    onOpenSong: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: SoundPulseViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val chrome = LocalChrome.current

    LaunchedEffect(Unit) { viewModel.refresh() }

    val snapshot = state.snapshot

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        ChromeBackdrop(
            artwork = playback.artworkUri,
            parallaxPx = 0f,
            blurRadiusDp = 46,
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            ChromeTopBar(
                title = stringResource(R.string.soundpulse_title),
                kicker = stringResource(R.string.soundpulse_kicker),
                onBack = onBack,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            if (snapshot == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.soundpulse_loading),
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                return@Column
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    RangeTabs(
                        selected = state.range,
                        onSelect = viewModel::select,
                    )
                }

                item {
                    PulseHero(snapshot)
                }

                if (snapshot.plays == 0) {
                    item {
                        ChromePanel(contentAlpha = 0.07f) {
                            Text(
                                text = stringResource(R.string.soundpulse_empty_window),
                                color = chrome.muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                item {
                    SectionLabel(
                        index = "01",
                        title = stringResource(R.string.soundpulse_clock),
                        hint = snapshot.peakDay?.uppercase(),
                    )
                }
                item {
                    ChromePanel {
                        ClockChart(
                            values = snapshot.clock,
                            accent = chrome.accent,
                            ink = chrome.ink,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth()) {
                            listOf(
                                "12A" to TextAlign.Start,
                                "6A" to TextAlign.Center,
                                "12P" to TextAlign.Center,
                                "6P" to TextAlign.Center,
                                "12A" to TextAlign.End,
                            ).forEach { (label, align) ->
                                Text(
                                    text = label,
                                    color = chrome.muted.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f),
                                    textAlign = align,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            snapshot.peakHour?.let { peak ->
                                PulsePill(
                                    text = stringResource(
                                        R.string.soundpulse_peak,
                                        hourLabel(peak),
                                    ),
                                    accent = chrome.accent,
                                    ink = chrome.accentInk,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = when {
                                    !snapshot.hasTimeline ->
                                        stringResource(R.string.soundpulse_clock_hint)
                                    snapshot.activeDays == 0 ->
                                        stringResource(R.string.soundpulse_clock_window_hint)
                                    else -> pluralStringResource(
                                        R.plurals.soundpulse_active_days,
                                        snapshot.activeDays,
                                        snapshot.activeDays,
                                    )
                                },
                                color = chrome.muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                if (snapshot.dayParts.any { it.value > 0 }) {
                    item {
                        BreakdownPanel(
                            title = stringResource(R.string.soundpulse_time_of_day),
                            bars = snapshot.dayParts,
                        )
                    }
                }
                if (snapshot.weekdays.any { it.value > 0 }) {
                    item {
                        BreakdownPanel(
                            title = stringResource(R.string.soundpulse_weekdays),
                            bars = snapshot.weekdays,
                        )
                    }
                }

                snapshot.latest?.let { latest ->
                    item {
                        SectionLabel(
                            index = "02",
                            title = stringResource(R.string.soundpulse_latest),
                            hint = latest.headline.uppercase(),
                        )
                    }
                    item {
                        HighlightCard(
                            label = stringResource(R.string.soundpulse_last_played),
                            highlight = latest,
                            onClick = { onOpenSong(latest.track.id) },
                        )
                    }
                }

                if (snapshot.obsession != null || snapshot.forgotten != null) {
                    item {
                        SectionLabel(
                            index = "03",
                            title = stringResource(R.string.soundpulse_habits),
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            snapshot.obsession?.let { obsession ->
                                HighlightCard(
                                    label = stringResource(R.string.soundpulse_obsession),
                                    highlight = obsession,
                                    onClick = { onOpenSong(obsession.track.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            snapshot.forgotten?.let { forgotten ->
                                HighlightCard(
                                    label = stringResource(R.string.soundpulse_forgotten),
                                    highlight = forgotten,
                                    onClick = { onOpenSong(forgotten.track.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                item {
                    SectionLabel(
                        index = "04",
                        title = stringResource(R.string.soundpulse_dna),
                        hint = pluralStringResource(
                            R.plurals.soundpulse_library_tracks,
                            snapshot.librarySize,
                            snapshot.librarySize,
                        ),
                    )
                }
                item {
                    ChromePanel {
                        Text(
                            text = stringResource(R.string.soundpulse_profile),
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadarChart(
                                metrics = snapshot.radar,
                                accent = chrome.accent,
                                ink = chrome.ink,
                                modifier = Modifier.size(148.dp),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                snapshot.radar.forEach { metric ->
                                    MetricRow(
                                        metric = metric,
                                        accent = chrome.accent,
                                        ink = chrome.ink,
                                        muted = chrome.muted,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        DnaFactRow(
                            leftLabel = stringResource(R.string.soundpulse_avg_age),
                            leftValue = snapshot.avgTrackAgeYears
                                ?.let {
                                    pluralStringResource(
                                        R.plurals.soundpulse_age_years,
                                        it,
                                        it,
                                    )
                                }
                                ?: "—",
                            rightLabel = stringResource(R.string.soundpulse_peak_year),
                            rightValue = snapshot.peakYear?.toString() ?: "—",
                            accent = chrome.accent,
                            ink = chrome.ink,
                            muted = chrome.muted,
                        )
                    }
                }

                if (snapshot.decades.isNotEmpty()) {
                    item {
                        BreakdownPanel(
                            title = stringResource(R.string.soundpulse_decades),
                            bars = snapshot.decades,
                        )
                    }
                }
                if (snapshot.genres.isNotEmpty()) {
                    item {
                        BreakdownPanel(
                            title = stringResource(R.string.soundpulse_genres),
                            bars = snapshot.genres,
                        )
                    }
                }
                if (snapshot.formats.isNotEmpty()) {
                    item {
                        BreakdownPanel(
                            title = stringResource(R.string.soundpulse_formats),
                            bars = snapshot.formats,
                        )
                    }
                }

                item {
                    ChromePanel {
                        Text(
                            text = stringResource(R.string.soundpulse_quality),
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PulsePill(
                                text = stringResource(
                                    R.string.soundpulse_quality_value,
                                    stringResource(R.string.soundpulse_hi_res),
                                    snapshot.hiResPercent,
                                ),
                                accent = chrome.accent,
                                ink = chrome.accentInk,
                            )
                            PulsePill(
                                text = stringResource(
                                    R.string.soundpulse_quality_value,
                                    stringResource(R.string.soundpulse_lossless),
                                    snapshot.losslessPercent,
                                ),
                                accent = chrome.accent,
                                ink = chrome.accentInk,
                            )
                            snapshot.avgBitrateKbps?.let { bitrate ->
                                PulsePill(
                                    text = stringResource(R.string.soundpulse_kbps, bitrate),
                                    accent = chrome.ink.copy(alpha = 0.12f),
                                    ink = chrome.ink,
                                )
                            }
                        }
                    }
                }

                if (snapshot.topArtists.isNotEmpty()) {
                    item {
                        SectionLabel(
                            index = "05",
                            title = stringResource(R.string.soundpulse_top_artists),
                            hint = stringResource(R.string.soundpulse_count_hint, snapshot.artistCount),
                        )
                    }
                    item {
                        RankPanel(
                            ranks = snapshot.topArtists,
                            onOpen = { rank -> rank.targetId?.let(onOpenArtist) },
                        )
                    }
                }

                if (snapshot.topTracks.isNotEmpty()) {
                    item {
                        SectionLabel(
                            index = "06",
                            title = stringResource(R.string.soundpulse_top_tracks),
                            hint = stringResource(R.string.soundpulse_count_hint, snapshot.trackCount),
                        )
                    }
                    item {
                        RankPanel(
                            ranks = snapshot.topTracks,
                            onOpen = { rank -> rank.targetId?.let(onOpenSong) },
                        )
                    }
                }

                if (snapshot.topAlbums.isNotEmpty()) {
                    item {
                        SectionLabel(
                            index = "07",
                            title = stringResource(R.string.soundpulse_top_albums),
                            hint = stringResource(R.string.soundpulse_count_hint, snapshot.albumCount),
                        )
                    }
                    item {
                        RankPanel(
                            ranks = snapshot.topAlbums,
                            onOpen = { rank -> rank.targetId?.let(onOpenAlbum) },
                        )
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.soundpulse_footnote),
                        color = chrome.muted.copy(alpha = 0.65f),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun RangeTabs(selected: PulseRange, onSelect: (PulseRange) -> Unit) {
    val chrome = LocalChrome.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PulseRange.entries.forEach { range ->
            val active = range == selected
            val fill = if (active) chrome.accent else chrome.ink.copy(alpha = 0.07f)
            val ink = if (active) chrome.accentInk else chrome.ink
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(PillShape)
                    .background(fill)
                    
                    .clickable { onSelect(range) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        when (range) {
                            PulseRange.WEEK -> R.string.soundpulse_range_week
                            PulseRange.MONTH -> R.string.soundpulse_range_month
                            PulseRange.YEAR -> R.string.soundpulse_range_year
                            PulseRange.ALL -> R.string.soundpulse_range_all
                        }
                    ),
                    color = ink,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}

@Composable
private fun PulseHero(snapshot: SoundPulseSnapshot) {
    val chrome = LocalChrome.current
    ChromePanel(contentAlpha = 0.10f) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        when (snapshot.range) {
                            PulseRange.WEEK -> R.string.soundpulse_last_7
                            PulseRange.MONTH -> R.string.soundpulse_last_30
                            PulseRange.YEAR -> R.string.soundpulse_year_to_date
                            PulseRange.ALL -> R.string.soundpulse_all_time
                        }
                    ).uppercase(),
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatListeningTime(snapshot.minutes),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        brush = Brush.linearGradient(
                            listOf(chrome.ink, lerp(chrome.ink, chrome.accent, 0.65f)),
                        ),
                    ),
                )
                Text(
                    text = if (snapshot.minutes == 0L) {
                        stringResource(R.string.soundpulse_no_listening)
                    } else {
                        stringResource(
                            R.string.soundpulse_listening_days,
                            formatDays(snapshot.minutes),
                        )
                    },
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            snapshot.deltaPercent?.let { delta ->
                DeltaPill(delta)
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth()) {
            HeroStat(
                value = snapshot.plays.toString(),
                label = stringResource(R.string.soundpulse_stat_plays),
                modifier = Modifier.weight(1f),
            )
            HeroStat(
                value = snapshot.trackCount.toString(),
                label = stringResource(R.string.soundpulse_stat_tracks),
                modifier = Modifier.weight(1f),
            )
            HeroStat(
                value = snapshot.currentStreak.toString(),
                label = stringResource(R.string.soundpulse_stat_streak),
                modifier = Modifier.weight(1f),
            )
            HeroStat(
                value = snapshot.bestStreak.toString(),
                label = stringResource(R.string.soundpulse_stat_best),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DeltaPill(delta: Int) {
    val chrome = LocalChrome.current
    val up = delta >= 0
    val tint = if (up) chrome.accent else chrome.ink.copy(alpha = 0.12f)
    val ink = if (up) chrome.accentInk else chrome.ink
    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(tint.pillOpacity(LocalPillTransparency.current))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = if (up) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(
                if (up) R.string.soundpulse_delta else R.string.soundpulse_delta_down,
                kotlin.math.abs(delta),
            ),
            color = ink,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun HeroStat(value: String, label: String, modifier: Modifier = Modifier) {
    val chrome = LocalChrome.current
    Column(modifier) {
        Text(
            text = value,
            color = chrome.ink,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            color = chrome.muted.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun ClockChart(values: List<Int>, accent: Color, ink: Color) {
    val max = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Canvas(Modifier.fillMaxWidth().height(108.dp)) {
        val gap = 3.dp.toPx()
        val barWidth = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { index, value ->
            val fraction = value.toFloat() / max
            val height = (size.height * fraction)
                .coerceAtLeast(if (value > 0) 4.dp.toPx() else 2.dp.toPx())
            val left = index * (barWidth + gap)
            drawRoundRect(
                color = if (value > 0) {
                    accent.copy(alpha = 0.55f + 0.45f * fraction)
                } else {
                    ink.copy(alpha = 0.10f)
                },
                topLeft = Offset(left, size.height - height),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun RadarChart(
    metrics: List<PulseMetric>,
    accent: Color,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (metrics.size < 3) return@Canvas
        val centre = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f - 8.dp.toPx()
        val count = metrics.size
        fun point(index: Int, value: Float): Offset {
            val angle = -PI / 2 + (2 * PI * index) / count
            return Offset(
                centre.x + (radius * value * cos(angle)).toFloat(),
                centre.y + (radius * value * sin(angle)).toFloat(),
            )
        }

        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { ring ->
            val path = Path()
            for (index in 0 until count) {
                val p = point(index, ring)
                if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, ink.copy(alpha = 0.12f), style = Stroke(width = 1.dp.toPx()))
        }

        for (index in 0 until count) {
            val outer = point(index, 1f)
            drawLine(ink.copy(alpha = 0.10f), centre, outer, strokeWidth = 1.dp.toPx())
        }

        val values = Path()
        metrics.forEachIndexed { index, metric ->
            val p = point(index, (metric.value / 100f).coerceIn(0f, 1f))
            if (index == 0) values.moveTo(p.x, p.y) else values.lineTo(p.x, p.y)
        }
        values.close()
        drawPath(values, accent.copy(alpha = 0.26f))
        drawPath(values, accent, style = Stroke(width = 1.6.dp.toPx()))
        for (index in 0 until count) {
            val p = point(index, (metrics[index].value / 100f).coerceIn(0f, 1f))
            drawCircle(accent, radius = 2.4.dp.toPx(), center = p)
        }
    }
}

@Composable
private fun MetricRow(metric: PulseMetric, accent: Color, ink: Color, muted: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = metric.label,
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(84.dp),
        )
        Box(
            Modifier
                .weight(1f)
                .height(5.dp)
                .clip(PillShape)
                .background(ink.copy(alpha = 0.10f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((metric.value / 100f).coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(PillShape)
                    .background(accent),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = metric.value.toString(),
            color = ink,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.End,
            modifier = Modifier.width(24.dp),
        )
    }
}

@Composable
private fun DnaFactRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String,
    accent: Color,
    ink: Color,
    muted: Color,
) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(
                text = leftLabel,
                color = muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = leftValue,
                color = accent,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = rightLabel,
                color = muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = rightValue,
                color = ink,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun BreakdownPanel(title: String, bars: List<PulseBar>) {
    val chrome = LocalChrome.current
    ChromePanel {
        Text(
            text = title,
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            bars.forEach { bar ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = bar.label.uppercase(),
                            color = chrome.ink,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${bar.percent}%",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(PillShape)
                            .background(chrome.ink.copy(alpha = 0.10f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth((bar.percent / 100f).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(PillShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            chrome.accent.copy(alpha = 0.75f),
                                            chrome.accent,
                                        )
                                    )
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightCard(
    label: String,
    highlight: PulseHighlight,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    ChromePanel(
        modifier = modifier.clickable(onClick = onClick),
        contentAlpha = 0.08f,
    ) {
        Text(
            text = label,
            color = chrome.accent,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            DetailArtwork(
                uri = highlight.artUri,
                fallback = highlight.track.album.ifBlank { highlight.track.title },
                size = 56.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = highlight.track.title,
                    color = chrome.ink,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = highlight.detail,
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = highlight.headline.uppercase(),
                    color = chrome.accent,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}

@Composable
private fun RankPanel(ranks: List<PulseRank>, onOpen: (PulseRank) -> Unit) {
    ChromePanel(contentAlpha = 0.07f) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ranks.forEachIndexed { index, rank ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = rank.targetId != null) { onOpen(rank) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = (index + 1).toString().padStart(2, '0'),
                        color = LocalChrome.current.accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(26.dp),
                    )
                    DetailArtwork(
                        uri = rank.artUri,
                        fallback = rank.title,
                        size = 42.dp,
                        shape = RoundedCornerShape(11.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = rank.title,
                            color = LocalChrome.current.ink,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = rank.subtitle,
                            color = LocalChrome.current.muted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = rank.plays.toString(),
                        color = LocalChrome.current.ink,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }
}

@Composable
private fun PulsePill(text: String, accent: Color, ink: Color) {
    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(accent.pillOpacity(LocalPillTransparency.current))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = PlayerIcons.Waveform,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = text,
            color = ink,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
    }
}
