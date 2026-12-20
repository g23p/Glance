package com.weibotest.app.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Observes post-scroll deltas without stealing pre-scroll input so the feed tracks
 * the user's finger 1:1 while the top header (including status-bar background) and
 * bottom NavigationBar slide out and back in smoothly together.
 */
@Stable
class FeedChromeScrollController(
    initialTopBarHeightPx: Float,
    initialBottomBarHeightPx: Float,
    private val scope: CoroutineScope,
) {
    private var topBarHeightPx = initialTopBarHeightPx.coerceAtLeast(1f)
    private var bottomBarHeightPx = initialBottomBarHeightPx.coerceAtLeast(1f)
    private var snapJob: Job? = null

    var collapseFraction by mutableFloatStateOf(0f)
        private set

    val topBarOffsetPx: Float
        get() = -collapseFraction * topBarHeightPx

    val bottomBarOffsetPx: Float
        get() = collapseFraction * bottomBarHeightPx

    fun updateHeights(topPx: Float, bottomPx: Float) {
        topBarHeightPx = topPx.coerceAtLeast(1f)
        bottomBarHeightPx = bottomPx.coerceAtLeast(1f)
    }

    fun resetVisible() {
        snapJob?.cancel()
        collapseFraction = 0f
    }

    fun animateHidden() {
        if (collapseFraction >= 0.999f) {
            snapJob?.cancel()
            collapseFraction = 1f
            return
        }
        val start = collapseFraction
        snapJob?.cancel()
        snapJob = scope.launch {
            val anim = Animatable(start)
            anim.animateTo(1f, tween(durationMillis = 180)) {
                collapseFraction = value
            }
        }
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput) {
                snapJob?.cancel()
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            val travelPx = maxOf(topBarHeightPx, bottomBarHeightPx, 1f)
            if (consumed.y != 0f) {
                collapseFraction = (collapseFraction - consumed.y / travelPx).coerceIn(0f, 1f)
            } else if (available.y > 0f && collapseFraction > 0f) {
                collapseFraction = (collapseFraction - available.y / travelPx).coerceIn(0f, 1f)
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val current = collapseFraction
            if (current in 0.02f..0.98f) {
                val target = if (current >= 0.45f) 1f else 0f
                snapJob?.cancel()
                snapJob = scope.launch {
                    val anim = Animatable(current)
                    anim.animateTo(target, tween(durationMillis = 180)) {
                        collapseFraction = value
                    }
                }
            }
            return Velocity.Zero
        }
    }
}

@Composable
fun rememberFeedChromeScrollController(
    topBarHeightPx: Float,
    bottomBarHeightPx: Float,
): FeedChromeScrollController {
    val scope = rememberCoroutineScope()
    return remember(scope) {
        FeedChromeScrollController(
            initialTopBarHeightPx = topBarHeightPx,
            initialBottomBarHeightPx = bottomBarHeightPx,
            scope = scope,
        )
    }.apply {
        updateHeights(topBarHeightPx, bottomBarHeightPx)
    }
}
