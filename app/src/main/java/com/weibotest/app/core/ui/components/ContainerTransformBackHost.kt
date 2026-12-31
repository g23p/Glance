package com.weibotest.app.core.ui.components

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val EmphasizedDecelerateEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val DetailContainerCorner = RoundedCornerShape(16.dp)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun BackdropCaptureHost(
    entryId: String,
    isDark: Boolean,
    captureScope: CoroutineScope,
    boundsRegistry: TransitionBoundsRegistry?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val graphicsContext = LocalGraphicsContext.current
    val sharedScope = LocalSharedTransitionScope.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithContent {
                val trigger = boundsRegistry?.captureTrigger ?: 0
                if (trigger >= 0 &&
                    boundsRegistry != null &&
                    boundsRegistry.consumePendingCapture(
                        entryId = entryId,
                        hasSharedScope = sharedScope != null,
                    )
                ) {
                    val intSize = IntSize(
                        width = size.width.roundToInt().coerceAtLeast(1),
                        height = size.height.roundToInt().coerceAtLeast(1),
                    )
                    val layer = graphicsContext.createGraphicsLayer()
                    layer.record(size = intSize) {
                        drawRect(surfaceColor)
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(layer)
                    boundsRegistry.convertAndSaveBackdrop(
                        entryId = entryId,
                        layer = layer,
                        size = intSize,
                        isDark = isDark,
                        graphicsContext = graphicsContext,
                        scope = captureScope,
                    )
                } else {
                    drawContent()
                }
            },
    ) {
        content()
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun RegisterSourceSharedContentState(
    sharedKey: String,
    sharedContentState: SharedTransitionScope.SharedContentState,
    boundsRegistry: TransitionBoundsRegistry?,
) {
    DisposableEffect(boundsRegistry, sharedKey, sharedContentState) {
        boundsRegistry?.registerSourceSharedContentState(sharedKey, sharedContentState)
        onDispose {
            boundsRegistry?.unregisterSourceSharedContentState(sharedKey, sharedContentState)
        }
    }
}

@Composable
fun rememberExitBackHandOffModifier(
    sharedKey: String,
    boundsRegistry: TransitionBoundsRegistry?,
): Modifier {
    val handOff = boundsRegistry?.activeExitHandOff
    if (handOff == null || handOff.sharedKey != sharedKey) {
        return Modifier
    }
    val density = LocalDensity.current
    val minEdgeGapPx = with(density) { 6.dp.toPx() }
    val maxVerticalShiftPx = with(density) { 18.dp.toPx() }
    val maxCornerRadiusPx = with(density) { 28.dp.toPx() }
    val maxShadowElevationPx = with(density) { 10.dp.toPx() }

    return Modifier.graphicsLayer {
        val raw = handOff.progress.value
        if (raw > 0.001f) {
            val transform = computePredictiveBackTransform(
                progress = raw,
                swipeEdge = handOff.swipeEdge,
                touchDeltaY = handOff.touchDeltaY,
                widthPx = handOff.hostWidthPx,
                heightPx = handOff.hostHeightPx,
                minEdgeGapPx = minEdgeGapPx,
                maxVerticalShiftPx = maxVerticalShiftPx,
                maxCornerRadiusPx = maxCornerRadiusPx,
                maxShadowElevationPx = maxShadowElevationPx,
            )
            scaleX = transform.scale
            scaleY = transform.scale
            transformOrigin = TransformOrigin(0.5f, 0f)
            translationX = transform.translationX
            translationY = computeTopAlignedPredictiveBackTranslationY(transform, handOff.hostHeightPx)
            shape = RoundedCornerShape(transform.cornerRadiusPx)
            clip = true
            shadowElevation = transform.shadowElevationPx
        }
    }
}

@Composable
fun rememberExitTopInsetModifier(
    sharedKey: String,
    boundsRegistry: TransitionBoundsRegistry?,
): Modifier {
    val insetHandOff = boundsRegistry?.activeExitTopInset
    if (insetHandOff == null || insetHandOff.sharedKey != sharedKey) {
        return Modifier
    }
    val statusBarTopPx = with(LocalDensity.current) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx()
    }
    if (statusBarTopPx <= 0f) return Modifier

    return Modifier.graphicsLayer {
        val ty = computeCardExitTopInsetTranslationY(
            exitFraction = insetHandOff.fraction.value,
            statusBarTopPx = statusBarTopPx,
        )
        if (ty > 0.01f) {
            translationY = ty
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ContainerTransformPredictiveBackHost(
    entryId: String,
    previousEntryId: String?,
    isTopEntry: Boolean,
    isDark: Boolean,
    sharedKey: String?,
    animatedVisibilityScope: AnimatedVisibilityScope,
    appScope: CoroutineScope,
    boundsRegistry: TransitionBoundsRegistry?,
    exitTopInsetFractionProvider: (() -> Float)? = null,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val scrimColor = if (isDark) Color.Black.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.08f)

    val backProgress = remember(entryId) { Animatable(0f) }
    val commitExitProgress = remember(entryId) { Animatable(0f) }
    var backSwipeEdge by remember(entryId) { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var initialTouchY by remember(entryId) { mutableFloatStateOf(Float.NaN) }
    var backTouchDeltaY by remember(entryId) { mutableFloatStateOf(0f) }
    var isCommittingBack by remember(entryId) { mutableStateOf(false) }
    var hasSharedAxisPredictiveCommit by remember(entryId) { mutableStateOf(false) }
    var commitStartProgress by remember(entryId) { mutableFloatStateOf(0f) }
    var commitSwipeEdge by remember(entryId) { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var commitTouchDeltaY by remember(entryId) { mutableFloatStateOf(0f) }
    var hostSize by remember(entryId) { mutableStateOf(IntSize.Zero) }

    val minEdgeGapPx = with(density) { 6.dp.toPx() }
    val maxVerticalShiftPx = with(density) { 18.dp.toPx() }
    val maxCornerRadiusPx = with(density) { 28.dp.toPx() }
    val maxShadowElevationPx = with(density) { 10.dp.toPx() }

    PredictiveBackHandler(enabled = isTopEntry && !isCommittingBack && previousEntryId != null) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                backSwipeEdge = backEvent.swipeEdge
                if (initialTouchY.isNaN()) {
                    initialTouchY = backEvent.touchY
                }
                backTouchDeltaY = backEvent.touchY - initialTouchY
                backProgress.snapTo(backEvent.progress)
            }
            val currentSharedKey = sharedKey
            if (sharedScope != null && !currentSharedKey.isNullOrBlank()) {
                if (exitTopInsetFractionProvider != null) {
                    boundsRegistry?.startExitTopInset(
                        sharedKey = currentSharedKey,
                        initialFraction = exitTopInsetFractionProvider(),
                        scope = appScope,
                    )
                }
                if (backProgress.value > 0.001f) {
                    boundsRegistry?.startExitHandOff(
                        sharedKey = currentSharedKey,
                        initialProgress = backProgress.value,
                        swipeEdge = backSwipeEdge,
                        touchDeltaY = backTouchDeltaY,
                        hostWidthPx = hostSize.width.toFloat(),
                        hostHeightPx = hostSize.height.toFloat(),
                        scope = appScope,
                    )
                }
                isCommittingBack = true
                onBack()
            } else if (backProgress.value > 0.001f) {
                commitStartProgress = backProgress.value
                commitSwipeEdge = backSwipeEdge
                commitTouchDeltaY = backTouchDeltaY
                hasSharedAxisPredictiveCommit = true
                boundsRegistry?.activeSharedAvatarKey = null
                boundsRegistry?.markPredictiveBackCommit(entryId)
                isCommittingBack = true
                animScope.launch {
                    commitExitProgress.snapTo(0f)
                    commitExitProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = SHARED_AXIS_Z_POP_DURATION_MS,
                            easing = EmphasizedDecelerateEasing,
                        ),
                    )
                }
                onBack()
            } else {
                isCommittingBack = true
                onBack()
            }
        } catch (_: CancellationException) {
            animScope.launch {
                backProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 220, easing = EmphasizedDecelerateEasing),
                )
                backTouchDeltaY = 0f
                initialTouchY = Float.NaN
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { hostSize = it },
    ) {
        if (!isCommittingBack && backProgress.value > 0.001f) {
            val version = boundsRegistry?.backdropVersion ?: 0
            val snapshot = if (version >= 0) {
                boundsRegistry?.getBackdropSnapshot(previousEntryId, hostSize, isDark)
            } else {
                null
            }
            val isSharedContainer = !sharedKey.isNullOrBlank()
            val targetScale = if (isSharedContainer) 0.96f else SHARED_AXIS_Z_UNDERLYING_SCALE
            val targetAlpha = if (isSharedContainer) 0.84f else SHARED_AXIS_Z_UNDERLYING_ALPHA
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(surfaceColor)
                if (snapshot != null) {
                    val dstSize = IntSize(
                        width = size.width.roundToInt().coerceAtLeast(1),
                        height = size.height.roundToInt().coerceAtLeast(1),
                    )
                    scale(scaleX = targetScale, scaleY = targetScale, pivot = center) {
                        drawImage(
                            image = snapshot.bitmap,
                            dstSize = dstSize,
                            alpha = targetAlpha,
                        )
                    }
                } else {
                    drawRect(scrimColor)
                }
            }
        }

        val activeKey = sharedKey?.takeIf { it.isNotBlank() }
        val sharedMod = if (activeKey != null && sharedScope != null) {
            with(sharedScope) {
                Modifier
                    .fillMaxSize()
                    .sharedBounds(
                        sharedContentState = rememberSharedContentState(key = activeKey),
                        animatedVisibilityScope = animatedVisibilityScope,
                        enter = SharedContainerEnterTransition,
                        exit = SharedContainerExitTransition,
                        boundsTransform = PostContainerBoundsTransform,
                        resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(
                            contentScale = ContentScale.FillWidth,
                            alignment = Alignment.TopCenter,
                        ),
                        clipInOverlayDuringTransition = OverlayClip(DetailContainerCorner),
                    )
            }
        } else {
            Modifier.fillMaxSize()
        }

        Box(
            modifier = sharedMod.graphicsLayer {
                if (isCommittingBack) {
                    if (activeKey == null && hasSharedAxisPredictiveCommit) {
                        val base = computePredictiveBackTransform(
                            progress = commitStartProgress,
                            swipeEdge = commitSwipeEdge,
                            touchDeltaY = commitTouchDeltaY,
                            widthPx = size.width,
                            heightPx = size.height,
                            minEdgeGapPx = minEdgeGapPx,
                            maxVerticalShiftPx = maxVerticalShiftPx,
                            maxCornerRadiusPx = maxCornerRadiusPx,
                            maxShadowElevationPx = maxShadowElevationPx,
                        )
                        val exitState = computeSharedAxisPredictiveExit(
                            base = base,
                            commitProgress = commitExitProgress.value,
                        )
                        scaleX = exitState.scale
                        scaleY = exitState.scale
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        translationX = exitState.translationX
                        translationY = computeTopAlignedPredictiveBackTranslationY(
                            transform = base.copy(
                                scale = exitState.scale,
                                translationY = exitState.translationY,
                            ),
                            hostHeightPx = size.height,
                        )
                        shape = RoundedCornerShape(exitState.cornerRadiusPx)
                        clip = true
                        shadowElevation = exitState.shadowElevationPx
                        alpha = exitState.alpha
                    } else {
                        val handOff = boundsRegistry?.activeExitHandOff
                            ?.takeIf { !activeKey.isNullOrBlank() && it.sharedKey == activeKey }
                        val raw = handOff?.progress?.value ?: 0f
                        if (handOff != null && raw > 0.001f) {
                            val transform = computePredictiveBackTransform(
                                progress = raw,
                                swipeEdge = handOff.swipeEdge,
                                touchDeltaY = handOff.touchDeltaY,
                                widthPx = handOff.hostWidthPx,
                                heightPx = handOff.hostHeightPx,
                                minEdgeGapPx = minEdgeGapPx,
                                maxVerticalShiftPx = maxVerticalShiftPx,
                                maxCornerRadiusPx = maxCornerRadiusPx,
                                maxShadowElevationPx = maxShadowElevationPx,
                            )
                            scaleX = transform.scale
                            scaleY = transform.scale
                            transformOrigin = TransformOrigin(0.5f, 0f)
                            translationX = transform.translationX
                            translationY = computeTopAlignedPredictiveBackTranslationY(
                                transform = transform,
                                hostHeightPx = handOff.hostHeightPx,
                            )
                            shape = RoundedCornerShape(transform.cornerRadiusPx)
                            clip = true
                            shadowElevation = transform.shadowElevationPx
                        }
                    }
                } else {
                    val raw = backProgress.value
                    if (raw > 0.001f) {
                        val transform = computePredictiveBackTransform(
                            progress = raw,
                            swipeEdge = backSwipeEdge,
                            touchDeltaY = backTouchDeltaY,
                            widthPx = size.width,
                            heightPx = size.height,
                            minEdgeGapPx = minEdgeGapPx,
                            maxVerticalShiftPx = maxVerticalShiftPx,
                            maxCornerRadiusPx = maxCornerRadiusPx,
                            maxShadowElevationPx = maxShadowElevationPx,
                        )
                        scaleX = transform.scale
                        scaleY = transform.scale
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        translationX = transform.translationX
                        translationY = computeTopAlignedPredictiveBackTranslationY(
                            transform = transform,
                            hostHeightPx = size.height,
                        )
                        shape = RoundedCornerShape(transform.cornerRadiusPx)
                        clip = true
                        shadowElevation = transform.shadowElevationPx
                    }
                }
            },
        ) {
            BackdropCaptureHost(
                entryId = entryId,
                isDark = isDark,
                captureScope = appScope,
                boundsRegistry = boundsRegistry,
            ) {
                content()
            }
        }
    }
}
