package com.weibotest.app.core.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect as AndroidRect
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.toBitmap
import com.weibotest.app.R
import com.weibotest.app.core.data.MediaSaver
import com.weibotest.app.core.data.VideoOpenMode
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class ActiveVideoSession(
    val sessionId: Long,
    val postId: String,
    val videoId: String,
    val initialUrl: String,
    val title: String,
    val coverUrl: String,
    val isVertical: Boolean,
    val initialMode: VideoOpenMode,
)

enum class VideoDisplayMode {
    FULLSCREEN,
    MINI_WINDOW,
}

private fun resolveCachedVideoCover(context: Context, coverUrl: String): ImageBitmap? {
    if (coverUrl.isBlank()) return null
    val memCache = SingletonImageLoader.get(context).memoryCache ?: return null
    val key = videoCoverMemoryKey(coverUrl)
    val entry = memCache[MemoryCache.Key(key)] ?: return null
    val img = entry.image
    if (img is BitmapImage) return img.bitmap.asImageBitmap()
    return runCatching { img.toBitmap().asImageBitmap() }.getOrNull()
}

internal fun clampPipAspectRatio(
    width: Int,
    height: Int,
    isVertical: Boolean,
): Pair<Int, Int> {
    val rawW = if (width > 0 && height > 0) width else if (isVertical) 9 else 16
    val rawH = if (width > 0 && height > 0) height else if (isVertical) 16 else 9
    val ratio = (rawW.toFloat() / rawH.toFloat()).coerceIn(0.42f, 2.38f)
    return (ratio * 1000f).roundToInt().coerceIn(420, 2380) to 1000
}

internal fun snapMiniPlayerXFraction(centerX: Float, viewportWidth: Float): Float {
    if (viewportWidth <= 0f) return 1f
    return if (centerX < viewportWidth / 2f) 0f else 1f
}

internal fun shouldSeekToStartBeforePlay(playbackState: Int): Boolean =
    playbackState == Player.STATE_ENDED

internal fun resolveEffectiveInsetPx(
    currentInsetPx: Float,
    lastKnownNonPipInsetPx: Float,
    isInPipMode: Boolean,
): Float = when {
    isInPipMode -> 0f
    currentInsetPx > 0f -> currentInsetPx
    else -> lastKnownNonPipInsetPx
}

private fun toggleVideoPlaybackOrReplay(player: Player) {
    if (player.isPlaying) {
        player.playWhenReady = false
        player.pause()
    } else {
        if (shouldSeekToStartBeforePlay(player.playbackState)) {
            player.seekTo(0L)
        } else if (player.playbackState == Player.STATE_IDLE) {
            player.prepare()
        }
        player.playWhenReady = true
        player.play()
    }
}

@SuppressLint("InflateParams", "ClickableViewAccessibility")
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloatingVideoPlayerOverlay(
    session: ActiveVideoSession,
    initialMiniXFraction: Float,
    initialMiniYFraction: Float,
    isInPipMode: Boolean,
    pipTogglePlayEvents: SharedFlow<Unit>,
    mediaOkHttpClient: OkHttpClient,
    onRefreshUrl: suspend (String, String) -> String,
    onMiniPositionChanged: (Float, Float) -> Unit,
    onFullscreenModeChanged: (Boolean) -> Unit,
    onPipStateChanged: (
        shouldAutoEnter: Boolean,
        sourceRectHint: AndroidRect?,
        aspectW: Int,
        aspectH: Int,
        isPlaying: Boolean,
    ) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var currentUrl by remember(session.sessionId) { mutableStateOf(session.initialUrl) }
    var errorMsg by remember(session.sessionId) { mutableStateOf<String?>(null) }
    var isRefreshing by remember(session.sessionId) { mutableStateOf(false) }
    var refreshedOnce by remember(session.sessionId) { mutableStateOf(false) }
    var showSaveSheet by remember(session.sessionId) { mutableStateOf(false) }
    var isSaving by remember(session.sessionId) { mutableStateOf(false) }
    var isPlaying by remember(session.sessionId) { mutableStateOf(session.initialUrl.isNotBlank()) }
    var hasRenderedFirstFrame by remember(session.sessionId) { mutableStateOf(false) }
    var videoWidth by remember(session.sessionId) { mutableIntStateOf(0) }
    var videoHeight by remember(session.sessionId) { mutableIntStateOf(0) }
    val coverBitmap = remember(session.sessionId) {
        resolveCachedVideoCover(context, session.coverUrl)
    }

    var displayMode by remember(session.sessionId) {
        mutableStateOf(
            if (session.initialMode == VideoOpenMode.MINI_WINDOW) {
                VideoDisplayMode.MINI_WINDOW
            } else {
                VideoDisplayMode.FULLSCREEN
            },
        )
    }
    var isClosing by remember(session.sessionId) { mutableStateOf(false) }
    var isDraggingMini by remember(session.sessionId) { mutableStateOf(false) }
    var showMiniControls by remember(session.sessionId) { mutableStateOf(true) }
    var miniControlsTouchNonce by remember(session.sessionId) { mutableIntStateOf(0) }
    var miniXFraction by remember(session.sessionId) {
        mutableFloatStateOf(initialMiniXFraction.coerceIn(0f, 1f))
    }
    var miniYFraction by remember(session.sessionId) {
        mutableFloatStateOf(initialMiniYFraction.coerceIn(0f, 1f))
    }

    val latestDisplayMode by rememberUpdatedState(displayMode)
    val latestIsInPipMode by rememberUpdatedState(isInPipMode)
    val latestOnLongPress by rememberUpdatedState {
        if (currentUrl.isNotBlank() && !latestIsInPipMode) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            showSaveSheet = true
        }
    }

    val exoPlayer = remember(context, mediaOkHttpClient, session.sessionId) {
        val dataSourceFactory = OkHttpDataSource.Factory(mediaOkHttpClient)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
    }

    DisposableEffect(exoPlayer, session.sessionId) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    if (latestDisplayMode == VideoDisplayMode.MINI_WINDOW && !latestIsInPipMode) {
                        showMiniControls = true
                        miniControlsTouchNonce++
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                if (!refreshedOnce && session.postId.isNotBlank()) {
                    refreshedOnce = true
                    isRefreshing = true
                    scope.launch {
                        val fresh = runCatching {
                            onRefreshUrl(session.postId, session.videoId)
                        }.getOrNull().orEmpty()
                        isRefreshing = false
                        if (fresh.isNotBlank() && fresh != currentUrl) {
                            currentUrl = fresh
                            errorMsg = null
                        } else {
                            errorMsg = "视频加载失败或链接已过期（演示/受限流）"
                        }
                    }
                } else {
                    errorMsg = "视频播放失败：${error.errorCodeName}"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            onFullscreenModeChanged(false)
            onPipStateChanged(false, null, 16, 9, false)
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !latestIsInPipMode) {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(pipTogglePlayEvents, exoPlayer) {
        pipTogglePlayEvents.collect {
            toggleVideoPlaybackOrReplay(exoPlayer)
        }
    }

    LaunchedEffect(currentUrl, session.sessionId) {
        if (currentUrl.isBlank()) {
            errorMsg = "当前演示视频无真实在线流地址"
            isPlaying = false
        } else {
            errorMsg = null
            exoPlayer.setMediaItem(MediaItem.fromUri(currentUrl))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(displayMode, isInPipMode) {
        onFullscreenModeChanged(displayMode == VideoDisplayMode.FULLSCREEN && !isInPipMode)
        if (displayMode == VideoDisplayMode.MINI_WINDOW) {
            showMiniControls = true
            miniControlsTouchNonce++
        }
    }

    LaunchedEffect(displayMode, showMiniControls, miniControlsTouchNonce, isDraggingMini) {
        if (displayMode == VideoDisplayMode.MINI_WINDOW && showMiniControls && !isDraggingMini) {
            delay(2_600L)
            showMiniControls = false
        }
    }

    var lastNonPipStatusBarTopPx by remember { mutableFloatStateOf(0f) }
    var lastNonPipNavBarBottomPx by remember { mutableFloatStateOf(0f) }
    val rawStatusBarTopPx = with(density) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx()
    }
    val rawNavBarBottomPx = with(density) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
    }
    if (!isInPipMode && rawStatusBarTopPx > 0f) {
        lastNonPipStatusBarTopPx = rawStatusBarTopPx
    }
    if (!isInPipMode && rawNavBarBottomPx > 0f) {
        lastNonPipNavBarBottomPx = rawNavBarBottomPx
    }
    val statusBarTopPx = resolveEffectiveInsetPx(rawStatusBarTopPx, lastNonPipStatusBarTopPx, isInPipMode)
    val navBarBottomPx = resolveEffectiveInsetPx(rawNavBarBottomPx, lastNonPipNavBarBottomPx, isInPipMode)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewportH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val effectiveVertical = if (videoWidth > 0 && videoHeight > 0) {
            videoHeight > videoWidth
        } else {
            session.isVertical
        }
        val miniW = with(density) {
            if (effectiveVertical) 124.dp.toPx() else 196.dp.toPx()
        }.coerceAtMost(viewportW * 0.52f)
        val miniH = with(density) {
            if (effectiveVertical) 200.dp.toPx() else 112.dp.toPx()
        }.coerceAtMost(viewportH * 0.42f)

        val marginH = with(density) { 12.dp.toPx() }
        val minLeft = marginH
        val maxLeft = (viewportW - marginH - miniW).coerceAtLeast(minLeft)
        val minTop = statusBarTopPx + with(density) { 12.dp.toPx() }
        val maxTop = (viewportH - navBarBottomPx - with(density) { 96.dp.toPx() } - miniH)
            .coerceAtLeast(minTop)
        val miniCornerPx = with(density) { 16.dp.toPx() }

        fun targetGeometryFor(mode: VideoDisplayMode, inPip: Boolean): FloatArray {
            return if (inPip || mode == VideoDisplayMode.FULLSCREEN) {
                floatArrayOf(0f, 0f, viewportW, viewportH, 0f, 1f)
            } else {
                val left = minLeft + (maxLeft - minLeft) * miniXFraction.coerceIn(0f, 1f)
                val top = minTop + (maxTop - minTop) * miniYFraction.coerceIn(0f, 1f)
                floatArrayOf(left, top, miniW, miniH, miniCornerPx, 0f)
            }
        }

        val initialGeom = remember(session.sessionId) {
            targetGeometryFor(displayMode, isInPipMode)
        }

        val animLeft = remember(session.sessionId) { Animatable(initialGeom[0]) }
        val animTop = remember(session.sessionId) { Animatable(initialGeom[1]) }
        val animW = remember(session.sessionId) { Animatable(initialGeom[2]) }
        val animH = remember(session.sessionId) { Animatable(initialGeom[3]) }
        val animCornerPx = remember(session.sessionId) { Animatable(initialGeom[4]) }
        val animBackdropAlpha = remember(session.sessionId) { Animatable(0f) }
        val animContentAlpha = remember(session.sessionId) { Animatable(0f) }

        LaunchedEffect(session.sessionId) {
            coroutineScope {
                launch {
                    animBackdropAlpha.animateTo(
                        targetValue = if (displayMode == VideoDisplayMode.FULLSCREEN && !isInPipMode) 1f else 0f,
                        animationSpec = tween(160),
                    )
                }
                launch {
                    animContentAlpha.animateTo(1f, tween(140))
                }
            }
        }

        fun closeAnimated() {
            if (isClosing) return
            isClosing = true
            exoPlayer.pause()
            onFullscreenModeChanged(false)
            onPipStateChanged(false, null, 16, 9, false)
            scope.launch {
                coroutineScope {
                    launch { animBackdropAlpha.animateTo(0f, tween(130)) }
                    launch { animContentAlpha.animateTo(0f, tween(130)) }
                }
                onClose()
            }
        }

        // Handle Back inside fullscreen video -> close directly (per user preference)
        BackHandler(enabled = displayMode == VideoDisplayMode.FULLSCREEN && !isInPipMode && !isClosing) {
            closeAnimated()
        }

        // Animate geometry cleanly between Fullscreen <-> Mini-Window <-> PiP
        LaunchedEffect(
            session.sessionId,
            displayMode,
            isInPipMode,
            miniXFraction,
            miniYFraction,
            miniW,
            miniH,
            minLeft,
            maxLeft,
            minTop,
            maxTop,
            viewportW,
            viewportH,
        ) {
            if (isDraggingMini || isClosing) return@LaunchedEffect
            val tgt = targetGeometryFor(displayMode, isInPipMode)
            if (isInPipMode) {
                animLeft.snapTo(tgt[0])
                animTop.snapTo(tgt[1])
                animW.snapTo(tgt[2])
                animH.snapTo(tgt[3])
                animCornerPx.snapTo(tgt[4])
                animBackdropAlpha.snapTo(tgt[5])
                animContentAlpha.snapTo(1f)
            } else {
                val spec = spring<Float>(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMedium,
                )
                coroutineScope {
                    launch { animLeft.animateTo(tgt[0], spec) }
                    launch { animTop.animateTo(tgt[1], spec) }
                    launch { animW.animateTo(tgt[2], spec) }
                    launch { animH.animateTo(tgt[3], spec) }
                    launch { animCornerPx.animateTo(tgt[4], spec) }
                    launch { animBackdropAlpha.animateTo(tgt[5], tween(200)) }
                }
            }
        }

        // Keep Android PiP params synced with current play state, orientation, and sourceRectHint
        LaunchedEffect(
            isPlaying,
            displayMode,
            isInPipMode,
            videoWidth,
            videoHeight,
            miniXFraction,
            miniYFraction,
            minLeft,
            maxLeft,
            minTop,
            maxTop,
            viewportW,
            viewportH,
            isClosing,
        ) {
            if (isClosing) {
                onPipStateChanged(false, null, 16, 9, false)
            } else {
                val (aspectW, aspectH) = clampPipAspectRatio(
                    width = videoWidth,
                    height = videoHeight,
                    isVertical = session.isVertical,
                )
                val hintGeom = if (isDraggingMini) {
                    floatArrayOf(animLeft.value, animTop.value, animW.value, animH.value)
                } else {
                    targetGeometryFor(displayMode, inPip = false)
                }
                val hint = AndroidRect(
                    hintGeom[0].roundToInt(),
                    hintGeom[1].roundToInt(),
                    (hintGeom[0] + hintGeom[2]).roundToInt(),
                    (hintGeom[1] + hintGeom[3]).roundToInt(),
                )
                onPipStateChanged(isPlaying, hint, aspectW, aspectH, isPlaying)
            }
        }

        val swipeThresholdPx = with(density) { 100.dp.toPx() }
        val latestOnFullscreenDragDelta by rememberUpdatedState { dy: Float ->
            if (!isClosing && latestDisplayMode == VideoDisplayMode.FULLSCREEN && !latestIsInPipMode) {
                val nextTop = (animTop.value + dy).coerceIn(0f, viewportH * 0.45f)
                val dragRatio = (nextTop / (viewportH * 0.45f)).coerceIn(0f, 1f)
                val targetW = viewportW - (viewportW - miniW) * dragRatio * 0.55f
                val targetH = viewportH - (viewportH - miniH) * dragRatio * 0.55f
                val targetLeft = (viewportW - targetW) / 2f
                scope.launch {
                    animTop.snapTo(nextTop)
                    animLeft.snapTo(targetLeft)
                    animW.snapTo(targetW)
                    animH.snapTo(targetH)
                    animCornerPx.snapTo(miniCornerPx * dragRatio)
                    animBackdropAlpha.snapTo((1f - dragRatio).coerceIn(0f, 1f))
                }
            }
        }
        val latestOnFullscreenDragEnd by rememberUpdatedState {
            if (!isClosing && latestDisplayMode == VideoDisplayMode.FULLSCREEN && !latestIsInPipMode) {
                if (animTop.value >= swipeThresholdPx) {
                    displayMode = VideoDisplayMode.MINI_WINDOW
                } else {
                    val tgt = targetGeometryFor(VideoDisplayMode.FULLSCREEN, inPip = false)
                    scope.launch {
                        val spec = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
                        coroutineScope {
                            launch { animLeft.animateTo(tgt[0], spec) }
                            launch { animTop.animateTo(tgt[1], spec) }
                            launch { animW.animateTo(tgt[2], spec) }
                            launch { animH.animateTo(tgt[3], spec) }
                            launch { animCornerPx.animateTo(tgt[4], spec) }
                            launch { animBackdropAlpha.animateTo(tgt[5], tween(180)) }
                        }
                    }
                }
            }
        }

        // Fullscreen backdrop scrim (zero touch capture in mini-window mode so feed remains scrollable)
        if (animBackdropAlpha.value > 0.01f && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = animBackdropAlpha.value.coerceIn(0f, 1f))),
            )
        }

        val currentLeft = animLeft.value.roundToInt()
        val currentTop = animTop.value.roundToInt()
        val currentW = with(density) { animW.value.coerceAtLeast(1f).toDp() }
        val currentH = with(density) { animH.value.coerceAtLeast(1f).toDp() }
        val currentCornerDp = with(density) { animCornerPx.value.coerceAtLeast(0f).toDp() }
        val boxShape = RoundedCornerShape(currentCornerDp)

        Box(
            modifier = Modifier
                .offset { IntOffset(currentLeft, currentTop) }
                .size(width = currentW, height = currentH)
                .graphicsLayer { alpha = animContentAlpha.value }
                .then(
                    if (displayMode == VideoDisplayMode.MINI_WINDOW && !isInPipMode) {
                        Modifier.shadow(elevation = 12.dp, shape = boxShape)
                    } else {
                        Modifier
                    },
                )
                .clip(boxShape)
                .background(Color.Black)
                .then(
                    if (displayMode == VideoDisplayMode.MINI_WINDOW && !isInPipMode) {
                        Modifier
                            .pointerInput(session.sessionId) {
                                detectTapGestures(
                                    onTap = {
                                        showMiniControls = !showMiniControls
                                        miniControlsTouchNonce++
                                    },
                                    onDoubleTap = {
                                        displayMode = VideoDisplayMode.FULLSCREEN
                                    },
                                    onLongPress = {
                                        latestOnLongPress()
                                    },
                                )
                            }
                            .pointerInput(session.sessionId, minLeft, maxLeft, minTop, maxTop) {
                                detectDragGestures(
                                    onDragStart = {
                                        isDraggingMini = true
                                    },
                                    onDragEnd = {
                                        isDraggingMini = false
                                        val centerX = animLeft.value + animW.value / 2f
                                        val snappedX = snapMiniPlayerXFraction(centerX, viewportW)
                                        val yRange = (maxTop - minTop).coerceAtLeast(1f)
                                        val clampedYFrac = ((animTop.value - minTop) / yRange).coerceIn(0f, 1f)
                                        miniXFraction = snappedX
                                        miniYFraction = clampedYFrac
                                        onMiniPositionChanged(snappedX, clampedYFrac)
                                    },
                                    onDragCancel = {
                                        isDraggingMini = false
                                        val yRange = (maxTop - minTop).coerceAtLeast(1f)
                                        val clampedYFrac = ((animTop.value - minTop) / yRange).coerceIn(0f, 1f)
                                        miniYFraction = clampedYFrac
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val nextL = (animLeft.value + dragAmount.x).coerceIn(minLeft, maxLeft)
                                        val nextT = (animTop.value + dragAmount.y).coerceIn(minTop, maxTop)
                                        scope.launch {
                                            animLeft.snapTo(nextL)
                                            animTop.snapTo(nextT)
                                        }
                                    },
                                )
                            }
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (currentUrl.isNotBlank() && errorMsg == null) {
                AndroidView(
                    factory = { ctx ->
                        val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop.toFloat()
                        (LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as PlayerView).apply {
                            player = exoPlayer
                            useController = (displayMode == VideoDisplayMode.FULLSCREEN && !isInPipMode)
                            var longPressTriggered = false
                            var draggingDown = false
                            var downX = 0f
                            var downY = 0f
                            var lastY = 0f

                            val detector = GestureDetector(
                                ctx,
                                object : GestureDetector.SimpleOnGestureListener() {
                                    override fun onLongPress(e: MotionEvent) {
                                        if (!draggingDown) {
                                            longPressTriggered = true
                                            latestOnLongPress()
                                        }
                                    }
                                },
                            )
                            setOnTouchListener { view, event ->
                                if (latestDisplayMode != VideoDisplayMode.FULLSCREEN || latestIsInPipMode) {
                                    return@setOnTouchListener false
                                }
                                detector.onTouchEvent(event)
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        longPressTriggered = false
                                        draggingDown = false
                                        downX = event.x
                                        downY = event.y
                                        lastY = event.y
                                        false
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        if (!draggingDown) {
                                            val dx = event.x - downX
                                            val dy = event.y - downY
                                            val inSeekbarZone = downY > view.height * 0.78f
                                            if (!inSeekbarZone && dy > touchSlop && abs(dy) > abs(dx) * 1.4f) {
                                                draggingDown = true
                                                hideController()
                                                latestOnFullscreenDragDelta(dy)
                                                lastY = event.y
                                                true
                                            } else {
                                                false
                                            }
                                        } else {
                                            val stepY = event.y - lastY
                                            lastY = event.y
                                            latestOnFullscreenDragDelta(stepY)
                                            true
                                        }
                                    }
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                        if (draggingDown) {
                                            draggingDown = false
                                            latestOnFullscreenDragEnd()
                                            true
                                        } else if (longPressTriggered) {
                                            longPressTriggered = false
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    else -> false
                                }
                            }
                        }
                    },
                    update = { playerView ->
                        playerView.useController =
                            (displayMode == VideoDisplayMode.FULLSCREEN && !isInPipMode)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (!hasRenderedFirstFrame && errorMsg == null && coverBitmap != null) {
                Image(
                    bitmap = coverBitmap,
                    contentDescription = null,
                    contentScale = if (displayMode == VideoDisplayMode.MINI_WINDOW) {
                        ContentScale.Crop
                    } else {
                        ContentScale.Fit
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                )
            }

            errorMsg?.let { msg ->
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(if (displayMode == VideoDisplayMode.MINI_WINDOW) 8.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = msg,
                        style = if (displayMode == VideoDisplayMode.MINI_WINDOW) {
                            MaterialTheme.typography.labelSmall
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (displayMode == VideoDisplayMode.FULLSCREEN) {
                        Button(onClick = { closeAnimated() }) {
                            Text("返回")
                        }
                    }
                }
            }

            // Fullscreen top bar overlay
            if (displayMode == VideoDisplayMode.FULLSCREEN && !isInPipMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { closeAnimated() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "关闭视频",
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = session.title.ifBlank { "视频播放" },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { displayMode = VideoDisplayMode.MINI_WINDOW }) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "缩小为小窗",
                            tint = Color.White,
                        )
                    }
                    if (currentUrl.isNotBlank()) {
                        IconButton(onClick = { showSaveSheet = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "保存视频",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }

            // Mini-window translucent controls overlay
            AnimatedVisibility(
                visible = displayMode == VideoDisplayMode.MINI_WINDOW && !isInPipMode && showMiniControls,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(160)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .padding(4.dp),
                ) {
                    IconButton(
                        onClick = { displayMode = VideoDisplayMode.FULLSCREEN },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .size(30.dp)
                            .background(Color.Black.copy(alpha = 0.56f), CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "全屏播放",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    IconButton(
                        onClick = { closeAnimated() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(30.dp)
                            .background(Color.Black.copy(alpha = 0.56f), CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭小窗",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    if (errorMsg == null) {
                        IconButton(
                            onClick = {
                                miniControlsTouchNonce++
                                toggleVideoPlaybackOrReplay(exoPlayer)
                            },
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(38.dp)
                                .background(Color.Black.copy(alpha = 0.62f), CircleShape),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "暂停" else "播放",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            if (isSaving && !isInPipMode) {
                val pillShape = RoundedCornerShape(24.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp)
                        .shadow(elevation = 4.dp, shape = pillShape)
                        .background(Color.Black.copy(alpha = 0.78f), pillShape)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "正在保存视频...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                }
            }
        }
    }

    if (showSaveSheet && !isInPipMode) {
        ModalBottomSheet(
            onDismissRequest = { showSaveSheet = false },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
            ) {
                ListItem(
                    headlineContent = { Text("保存视频到相册") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                        )
                    },
                    modifier = Modifier.clickable {
                        showSaveSheet = false
                        if (!isSaving && currentUrl.isNotBlank()) {
                            isSaving = true
                            scope.launch {
                                val res = MediaSaver.saveVideoToGallery(
                                    context = context,
                                    okHttpClient = mediaOkHttpClient,
                                    url = currentUrl,
                                    preferredName = session.title.ifBlank { session.videoId },
                                    onRefreshUrl = if (session.postId.isNotBlank()) {
                                        { onRefreshUrl(session.postId, session.videoId) }
                                    } else {
                                        null
                                    },
                                )
                                isSaving = false
                                val toastMsg = res.getOrElse { err ->
                                    "保存失败：${err.message ?: "请稍后重试"}"
                                }
                                Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                TextButton(
                    onClick = { showSaveSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Text("取消")
                }
            }
        }
    }
}
