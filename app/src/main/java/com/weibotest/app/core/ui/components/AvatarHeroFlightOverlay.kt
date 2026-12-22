package com.weibotest.app.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

@Composable
fun AvatarHeroFlightOverlay(
    flight: AvatarHeroFlight?,
    rootOffsetInWindow: Offset,
    boundsRegistry: TransitionBoundsRegistry?,
    onFinished: (Long) -> Unit,
) {
    if (flight == null) return
    val currentFlightId by rememberUpdatedState(flight.flightId)
    val progress = remember(flight.flightId) { Animatable(0f) }
    val clipPath = remember { Path() }

    LaunchedEffect(flight.flightId) {
        boundsRegistry?.setAvatarFlightHidden(flight.sourceBoundsKey, flight.targetBoundsKey)
        try {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (flight.isEntering) AVATAR_HERO_DURATION_MS else AVATAR_HERO_EXIT_DURATION_MS,
                    easing = ContainerTransformEasing,
                ),
            )
        } finally {
            if (currentFlightId == flight.flightId) {
                boundsRegistry?.clearAvatarFlightHidden()
                onFinished(flight.flightId)
            }
        }
    }

    val startLocal = flight.startRect.translate(-rootOffsetInWindow.x, -rootOffsetInWindow.y)
    val endLocal = flight.endRect.translate(-rootOffsetInWindow.x, -rootOffsetInWindow.y)
    val mediaAspect = if (flight.bitmap.height > 0) {
        flight.bitmap.width.toFloat() / flight.bitmap.height.toFloat()
    } else {
        1f
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val t = progress.value.coerceIn(0f, 1f)
        val curRect: Rect = lerpRect(startLocal, endLocal, t)
        val drawRect = computeCropDrawRect(curRect, mediaAspect)
        clipPath.rewind()
        clipPath.addOval(curRect)
        clipPath(clipPath) {
            drawImage(
                image = flight.bitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(flight.bitmap.width, flight.bitmap.height),
                dstOffset = IntOffset(drawRect.left.roundToInt(), drawRect.top.roundToInt()),
                dstSize = IntSize(
                    drawRect.width.roundToInt().coerceAtLeast(1),
                    drawRect.height.roundToInt().coerceAtLeast(1),
                ),
            )
        }
    }
}
