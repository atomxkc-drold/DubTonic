package com.dubtonic.app.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dubtonic.app.R
import com.dubtonic.app.core.model.ServerHealth
import com.dubtonic.app.core.model.ServerHealthGrade
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.statusBad
import com.dubtonic.app.ui.theme.statusFair
import com.dubtonic.app.ui.theme.statusGood

/** Shared colour for every connection indicator, theme-aware on the glass chrome. */
@Composable
fun connectionColor(health: ServerHealth): Color {
    val dark = LocalChrome.current.dark
    return when (health.grade) {
        ServerHealthGrade.GOOD -> statusGood(dark)
        ServerHealthGrade.FAIR -> statusFair(dark)
        ServerHealthGrade.POOR, ServerHealthGrade.OFFLINE -> statusBad(dark)
        ServerHealthGrade.DISABLED, ServerHealthGrade.UNKNOWN -> LocalChrome.current.muted
    }
}

@Composable
fun ConnectionDot(
    health: ServerHealth,
    modifier: Modifier = Modifier,
    size: Dp = 7.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(connectionColor(health)),
    )
}

/**
 * Compact ping chip for Now Playing. Text stays white because the player backdrop is
 * always dark; only the dot carries the health colour.
 */
@Composable
fun ConnectionPing(
    health: ServerHealth,
    modifier: Modifier = Modifier,
) {
    val label = when {
        health.millis != null -> "${health.millis} ms"
        health.grade == ServerHealthGrade.OFFLINE -> stringResource(R.string.connection_offline)
        health.grade == ServerHealthGrade.DISABLED -> stringResource(R.string.connection_private)
        else -> stringResource(R.string.connection_checking)
    }
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(Color.Black.copy(alpha = 0.22f))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ConnectionDot(health = health)
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}
