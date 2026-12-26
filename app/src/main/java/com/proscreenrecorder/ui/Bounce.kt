package com.proscreenrecorder.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private class BounceConnection(private val scope: CoroutineScope) : NestedScrollConnection {
    val offset = mutableFloatStateOf(0f)
    private var settling: Job? = null

    private fun settle(velocity: Float) {
        settling?.cancel()
        settling = scope.launch {
            animate(
                offset.floatValue, 0f, velocity,
                spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
            ) { value, _ -> offset.floatValue = value }
        }
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val current = offset.floatValue
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        settling?.cancel()
        // Dragging back first takes up the stretch, then scrolls.
        if (current == 0f || sign(available.y) == sign(current)) return Offset.Zero
        val next = current + available.y
        offset.floatValue = if (sign(next) != sign(current)) 0f else next
        return Offset(0f, offset.floatValue - current)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
        offset.floatValue += available.y * 0.45f
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (offset.floatValue == 0f) return Velocity.Zero
        settle(available.y * 0.45f)
        return available
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // A fast scroll that reaches the end carries on a little and jumps back.
        if (available.y != 0f) settle(available.y * 0.25f)
        return available
    }
}

/** Elastic "rubber band" at both ends of whatever scrolls inside. */
@Composable
fun Modifier.bounce(): Modifier {
    val scope = rememberCoroutineScope()
    val connection = remember { BounceConnection(scope) }
    return nestedScroll(connection).graphicsLayer { translationY = connection.offset.floatValue }
}
