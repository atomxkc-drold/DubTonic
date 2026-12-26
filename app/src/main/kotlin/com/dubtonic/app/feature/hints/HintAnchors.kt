package com.dubtonic.app.feature.hints

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live screen-space positions of the real controls hint bubbles can point at. Screens tag
 * their buttons with [hintAnchor]; the contextual hint host reads the bounds and draws the
 * glass bubble pointer/highlight directly on the actual control instead of guessing where
 * it is. Anchors are removed when their control leaves composition so hints for the screen
 * you just left never point at empty space.
 */
object HintAnchors {
    private val _anchors = MutableStateFlow<Map<String, Rect>>(emptyMap())
    val anchors: StateFlow<Map<String, Rect>> = _anchors.asStateFlow()

    fun update(id: String, rect: Rect) {
        val current = _anchors.value
        val existing = current[id]
        if (existing != null &&
            abs(existing.left - rect.left) < 0.5f &&
            abs(existing.top - rect.top) < 0.5f &&
            abs(existing.right - rect.right) < 0.5f &&
            abs(existing.bottom - rect.bottom) < 0.5f
        ) {
            return
        }
        _anchors.value = current + (id to rect)
    }

    fun remove(id: String) {
        val current = _anchors.value
        if (id in current) _anchors.value = current - id
    }
}

@Composable
fun Modifier.hintAnchor(id: String): Modifier {
    DisposableEffect(id) {
        onDispose { HintAnchors.remove(id) }
    }
    return onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            HintAnchors.update(id, coordinates.boundsInRoot())
        }
    }
}
