package com.weibotest.app.core.ui.components

import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.IntSize
import com.weibotest.app.core.model.WeiboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class BackdropSnapshot(
    val bitmap: ImageBitmap,
    val size: IntSize,
    val isDark: Boolean,
)

private data class PendingBackdropLayer(
    val layer: GraphicsLayer,
    val size: IntSize,
    val isDark: Boolean,
    val graphicsContext: GraphicsContext,
    val job: Job,
)

sealed interface ResolvedBackdrop {
    data class Bitmap(val snapshot: BackdropSnapshot) : ResolvedBackdrop
    data class LiveLayer(val layer: GraphicsLayer, val size: IntSize) : ResolvedBackdrop
}

data class PredictiveBackHandOff(
    val sharedKey: String,
    val swipeEdge: Int,
    val touchDeltaY: Float,
    val hostWidthPx: Float,
    val hostHeightPx: Float,
    val progress: Animatable<Float, AnimationVector1D>,
)

data class ExitTopInsetHandOff(
    val sharedKey: String,
    val initialFraction: Float,
    val fraction: Animatable<Float, AnimationVector1D>,
)

private data class AvatarBoundsEntry(
    val entryId: String,
    val rect: Rect,
)

private data class FrozenAvatarOrigin(
    val entryId: String,
    val rect: Rect,
    val rootWidthPx: Float,
)

data class AvatarHeroFlight(
    val flightId: Long,
    val sourceBoundsKey: String,
    val targetBoundsKey: String,
    val bitmap: ImageBitmap,
    val startRect: Rect,
    val endRect: Rect,
    val isEntering: Boolean,
)

/**
 * Coordinates visible image tiles in window space, gates which single post/article card
 * participates in Compose [SharedTransitionScope.sharedBounds] container transforms,
 * and caches on-demand rasterized [ImageBitmap] backdrop snapshots + exit hand-off state.
 */
@Stable
class TransitionBoundsRegistry {
    private val imageBounds = HashMap<String, Rect>()
    private val avatarBounds = HashMap<String, AvatarBoundsEntry>()
    private val frozenAvatarOrigins = HashMap<String, FrozenAvatarOrigin>()
    private val backdropSnapshots = HashMap<String, BackdropSnapshot>()
    private val pendingBackdropLayers = HashMap<String, PendingBackdropLayer>()
    private var pendingCaptureEntryId: String? = null
    private var committedPredictiveBackEntryId: String? = null

    var hiddenImageKey by mutableStateOf<String?>(null)
    var hiddenAvatarSourceKey by mutableStateOf<String?>(null)
        private set
    var hiddenAvatarTargetKey by mutableStateOf<String?>(null)
        private set
    var activeSharedPostKey by mutableStateOf<String?>(null)
    var activeSharedArticleKey by mutableStateOf<String?>(null)
    var activeSharedCommentKey by mutableStateOf<String?>(null)
    var activeSharedAvatarKey by mutableStateOf<String?>(null)
    var activeImageBoundsScope: String = ""
    var captureTrigger by mutableIntStateOf(0)
        private set
    var backdropVersion by mutableIntStateOf(0)
        private set
    var activeExitHandOff by mutableStateOf<PredictiveBackHandOff?>(null)
        private set
    var activeDetailTopInsetFraction: Float = 0f
    var activeExitTopInset by mutableStateOf<ExitTopInsetHandOff?>(null)
        private set

    fun registerImageBounds(key: String, rect: Rect) {
        if (key.isNotBlank() && !rect.isEmpty) {
            imageBounds[key] = rect
        }
    }

    fun unregisterImageBounds(key: String) {
        imageBounds.remove(key)
    }

    fun getImageBounds(key: String): Rect? = if (key.isBlank()) null else imageBounds[key]

    fun consumeActiveImageBoundsScope(): String =
        activeImageBoundsScope.also { activeImageBoundsScope = "" }

    fun registerAvatarBounds(key: String, entryId: String, rect: Rect) {
        if (key.isNotBlank() && !rect.isEmpty) {
            avatarBounds[key] = AvatarBoundsEntry(entryId = entryId, rect = rect)
        }
    }

    fun getAvatarBounds(key: String): Rect? = if (key.isBlank()) null else avatarBounds[key]?.rect

    fun saveFrozenAvatarOrigin(
        targetKey: String,
        sourceEntryId: String,
        rect: Rect,
        rootWidthPx: Float,
    ) {
        if (targetKey.isNotBlank() && !rect.isEmpty) {
            frozenAvatarOrigins[targetKey] = FrozenAvatarOrigin(
                entryId = sourceEntryId,
                rect = rect,
                rootWidthPx = rootWidthPx,
            )
        }
    }

    fun getFrozenAvatarOrigin(targetKey: String, currentRootWidthPx: Float): Rect? {
        if (targetKey.isBlank()) return null
        val entry = frozenAvatarOrigins[targetKey] ?: return null
        if (entry.rootWidthPx > 0f && currentRootWidthPx > 0f &&
            kotlin.math.abs(entry.rootWidthPx - currentRootWidthPx) > 1f
        ) {
            return null
        }
        return entry.rect
    }

    fun pruneAvatarBounds(activeEntryIds: Set<String>) {
        val iterator = avatarBounds.entries.iterator()
        while (iterator.hasNext()) {
            val (_, entry) = iterator.next()
            if (entry.entryId.isNotBlank() && entry.entryId !in activeEntryIds) {
                iterator.remove()
            }
        }
        val frozenIterator = frozenAvatarOrigins.entries.iterator()
        while (frozenIterator.hasNext()) {
            val (_, entry) = frozenIterator.next()
            if (entry.entryId.isNotBlank() && entry.entryId !in activeEntryIds) {
                frozenIterator.remove()
            }
        }
    }

    fun clearAllAvatarBounds() {
        avatarBounds.clear()
        frozenAvatarOrigins.clear()
        clearAvatarFlightHidden()
    }

    fun setAvatarFlightHidden(sourceKey: String?, targetKey: String?) {
        hiddenAvatarSourceKey = sourceKey?.takeIf { it.isNotBlank() }
        hiddenAvatarTargetKey = targetKey?.takeIf { it.isNotBlank() }
    }

    fun clearAvatarFlightHidden() {
        hiddenAvatarSourceKey = null
        hiddenAvatarTargetKey = null
    }

    fun isAvatarHidden(key: String?): Boolean =
        !key.isNullOrBlank() && (key == hiddenAvatarSourceKey || key == hiddenAvatarTargetKey)

    fun requestBackdropCapture(entryId: String?) {
        if (!entryId.isNullOrBlank()) {
            pendingCaptureEntryId = entryId
            captureTrigger++
        }
    }

    fun consumePendingCapture(entryId: String): Boolean {
        if (pendingCaptureEntryId == entryId) {
            pendingCaptureEntryId = null
            return true
        }
        return false
    }

    fun convertAndSaveBackdrop(
        entryId: String,
        layer: GraphicsLayer,
        size: IntSize,
        isDark: Boolean,
        graphicsContext: GraphicsContext,
        scope: CoroutineScope,
    ) {
        pendingBackdropLayers.remove(entryId)?.let { old ->
            old.job.cancel()
            if (!old.layer.isReleased) {
                old.graphicsContext.releaseGraphicsLayer(old.layer)
            }
        }
        val job = scope.launch {
            try {
                // Defer GPU->CPU readback past the container-transform expansion so frame 0-22 stay jank-free.
                delay(CONTAINER_TRANSFORM_DURATION_MS + 40L)
                if (!layer.isReleased) {
                    val bitmap = layer.toImageBitmap()
                    backdropSnapshots[entryId] = BackdropSnapshot(
                        bitmap = bitmap,
                        size = size,
                        isDark = isDark,
                    )
                    backdropVersion++
                }
            } catch (_: Throwable) {
                // Keep fallback scrim safe if hardware capture fails or coroutine cancels
            } finally {
                if (pendingBackdropLayers[entryId]?.layer === layer) {
                    pendingBackdropLayers.remove(entryId)
                }
                if (!layer.isReleased) {
                    graphicsContext.releaseGraphicsLayer(layer)
                }
            }
        }
        pendingBackdropLayers[entryId] = PendingBackdropLayer(
            layer = layer,
            size = size,
            isDark = isDark,
            graphicsContext = graphicsContext,
            job = job,
        )
    }

    fun getBackdrop(entryId: String?, currentSize: IntSize, isDark: Boolean): ResolvedBackdrop? {
        val snapshot = getBackdropSnapshot(entryId, currentSize, isDark)
        if (snapshot != null) return ResolvedBackdrop.Bitmap(snapshot)
        if (entryId == null) return null
        val pending = pendingBackdropLayers[entryId] ?: return null
        if (pending.isDark != isDark || pending.layer.isReleased) return null
        if (currentSize != IntSize.Zero) {
            val sameOrientation = (pending.size.width >= pending.size.height) ==
                (currentSize.width >= currentSize.height)
            if (!sameOrientation) return null
        }
        return ResolvedBackdrop.LiveLayer(pending.layer, pending.size)
    }

    fun getBackdropSnapshot(entryId: String?, currentSize: IntSize, isDark: Boolean): BackdropSnapshot? {
        if (entryId == null) return null
        val snapshot = backdropSnapshots[entryId] ?: return null
        if (snapshot.isDark != isDark) return null
        if (currentSize != IntSize.Zero) {
            val sameOrientation = (snapshot.size.width >= snapshot.size.height) ==
                (currentSize.width >= currentSize.height)
            if (!sameOrientation) return null
        }
        return snapshot
    }

    fun pruneBackdrops(activeEntryIds: Set<String>) {
        val iterator = backdropSnapshots.entries.iterator()
        while (iterator.hasNext()) {
            val (id, _) = iterator.next()
            if (id !in activeEntryIds) {
                iterator.remove()
            }
        }
        val pendingIterator = pendingBackdropLayers.entries.iterator()
        while (pendingIterator.hasNext()) {
            val (id, pending) = pendingIterator.next()
            if (id !in activeEntryIds) {
                pendingIterator.remove()
                pending.job.cancel()
                if (!pending.layer.isReleased) {
                    pending.graphicsContext.releaseGraphicsLayer(pending.layer)
                }
            }
        }
    }

    fun clearAllBackdrops() {
        backdropSnapshots.clear()
        val pendingList = pendingBackdropLayers.values.toList()
        pendingBackdropLayers.clear()
        for (pending in pendingList) {
            pending.job.cancel()
            if (!pending.layer.isReleased) {
                pending.graphicsContext.releaseGraphicsLayer(pending.layer)
            }
        }
    }

    fun startExitHandOff(
        sharedKey: String,
        initialProgress: Float,
        swipeEdge: Int,
        touchDeltaY: Float,
        hostWidthPx: Float,
        hostHeightPx: Float,
        scope: CoroutineScope,
    ) {
        if (initialProgress <= 0.001f || hostWidthPx <= 0f || hostHeightPx <= 0f) {
            activeExitHandOff = null
            return
        }
        val anim = Animatable(initialProgress)
        val handOff = PredictiveBackHandOff(
            sharedKey = sharedKey,
            swipeEdge = swipeEdge,
            touchDeltaY = touchDeltaY,
            hostWidthPx = hostWidthPx,
            hostHeightPx = hostHeightPx,
            progress = anim,
        )
        activeExitHandOff = handOff
        scope.launch {
            try {
                anim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = CONTAINER_TRANSFORM_DURATION_MS,
                        easing = ContainerTransformEasing,
                    ),
                )
            } finally {
                if (activeExitHandOff === handOff) {
                    activeExitHandOff = null
                }
            }
        }
    }

    fun startExitTopInset(
        sharedKey: String,
        initialFraction: Float,
        scope: CoroutineScope,
    ) {
        val initial = initialFraction.coerceIn(0f, 1f)
        if (initial <= 0.001f) {
            activeExitTopInset = null
            return
        }
        val anim = Animatable(initial)
        val handOff = ExitTopInsetHandOff(
            sharedKey = sharedKey,
            initialFraction = initial,
            fraction = anim,
        )
        activeExitTopInset = handOff
        scope.launch {
            try {
                anim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = CONTAINER_TRANSFORM_DURATION_MS,
                        easing = ContainerTransformEasing,
                    ),
                )
            } finally {
                if (activeExitTopInset === handOff) {
                    activeExitTopInset = null
                }
            }
        }
    }

    fun markPredictiveBackCommit(entryId: String) {
        if (entryId.isNotBlank()) {
            committedPredictiveBackEntryId = entryId
        }
    }

    fun isPredictiveBackCommit(entryId: String): Boolean =
        committedPredictiveBackEntryId == entryId

    fun clearExitHandOff() {
        activeExitHandOff = null
        activeExitTopInset = null
        committedPredictiveBackEntryId = null
    }
}

fun imageBoundsKey(image: WeiboImage): String =
    image.picId.ifBlank { image.thumbUrl.ifBlank { image.largeUrl } }

fun scopedImageBoundsKey(image: WeiboImage, scope: String): String {
    val base = imageBoundsKey(image)
    if (base.isBlank()) return ""
    return if (scope.isBlank()) base else "${scope}_$base"
}

fun postSharedBoundsKey(
    ownerPostId: String,
    targetPostId: String,
    isDetailMode: Boolean,
    isRetweeted: Boolean,
): String =
    "post_container_${if (isDetailMode) "d" else "l"}_${if (isRetweeted) "rt" else "m"}_${ownerPostId}_${targetPostId}"

fun articleSharedBoundsKey(
    ownerPostId: String,
    isDetailMode: Boolean,
    isRetweeted: Boolean,
    articleId: String,
): String =
    "article_container_${if (isDetailMode) "d" else "l"}_${if (isRetweeted) "rt" else "m"}_${ownerPostId}_${articleId}"

fun commentSharedBoundsKey(
    postId: String,
    commentId: String,
): String = "comment_container_${postId}_${commentId}"

fun avatarSharedBoundsKey(
    scopeTag: String,
    ownerId: String,
    uid: String,
): String = "avatar_hero_${scopeTag}_${ownerId}_${uid}"

fun profileTargetAvatarBoundsKey(sourceKey: String): String =
    "profile_target_$sourceKey"

internal fun computeProfileHeaderAvatarRect(
    rootWidthPx: Float,
    statusBarTopPx: Float,
    topAppBarHeightPx: Float,
    horizontalPaddingPx: Float,
    topPaddingPx: Float,
    avatarSizePx: Float,
    isRtl: Boolean = false,
): Rect {
    val left = if (isRtl) {
        (rootWidthPx - horizontalPaddingPx - avatarSizePx).coerceAtLeast(0f)
    } else {
        horizontalPaddingPx
    }
    val top = statusBarTopPx + topAppBarHeightPx + topPaddingPx
    return Rect(
        left = left,
        top = top,
        right = left + avatarSizePx,
        bottom = top + avatarSizePx,
    )
}

fun videoCoverMemoryKey(coverUrl: String): String =
    "vcover_${stableSinaDiskCacheKey(coverUrl)}"

data class PredictiveBackTransform(
    val scale: Float,
    val translationX: Float,
    val translationY: Float,
    val cornerRadiusPx: Float,
    val shadowElevationPx: Float,
)

private val PredictiveBackEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)
internal const val PREDICTIVE_BACK_MIN_SCALE = 0.91f

internal fun computePredictiveBackTransform(
    progress: Float,
    swipeEdge: Int,
    touchDeltaY: Float,
    widthPx: Float,
    heightPx: Float,
    minEdgeGapPx: Float,
    maxVerticalShiftPx: Float,
    maxCornerRadiusPx: Float,
    maxShadowElevationPx: Float,
    minScale: Float = PREDICTIVE_BACK_MIN_SCALE,
): PredictiveBackTransform {
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped <= 0f) {
        return PredictiveBackTransform(
            scale = 1f,
            translationX = 0f,
            translationY = 0f,
            cornerRadiusPx = 0f,
            shadowElevationPx = 0f,
        )
    }
    val eased = PredictiveBackEasing.transform(clamped)
    val scale = 1f - (1f - minScale) * eased
    val dirX = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
    val halfMarginX = widthPx * (1f - minScale) * 0.5f
    val maxShiftX = (halfMarginX - minEdgeGapPx).coerceAtLeast(0f)
    val translationX = dirX * maxShiftX * eased
    val normY = if (heightPx > 0f) (touchDeltaY / (heightPx * 0.35f)).coerceIn(-1f, 1f) else 0f
    val effectiveMaxY = (heightPx * (1f - minScale) * 0.5f - minEdgeGapPx)
        .coerceIn(0f, maxVerticalShiftPx)
    val translationY = normY * effectiveMaxY * eased
    val cornerRadiusPx = maxCornerRadiusPx * eased
    val shadowElevationPx = maxShadowElevationPx * eased
    return PredictiveBackTransform(
        scale = scale,
        translationX = translationX,
        translationY = translationY,
        cornerRadiusPx = cornerRadiusPx,
        shadowElevationPx = shadowElevationPx,
    )
}

internal fun lerpRect(start: Rect, stop: Rect, fraction: Float): Rect {
    val t = fraction.coerceIn(0f, 1f)
    return Rect(
        left = start.left + (stop.left - start.left) * t,
        top = start.top + (stop.top - start.top) * t,
        right = start.right + (stop.right - start.right) * t,
        bottom = start.bottom + (stop.bottom - start.bottom) * t,
    )
}

internal fun computeCropDrawRect(containerRect: Rect, mediaAspect: Float): Rect {
    if (mediaAspect <= 0f || containerRect.isEmpty) return containerRect
    val containerAspect = containerRect.width / containerRect.height
    return if (mediaAspect > containerAspect) {
        val drawW = containerRect.height * mediaAspect
        val halfW = drawW / 2f
        Rect(
            left = containerRect.center.x - halfW,
            top = containerRect.top,
            right = containerRect.center.x + halfW,
            bottom = containerRect.bottom,
        )
    } else {
        val drawH = containerRect.width / mediaAspect
        val halfH = drawH / 2f
        Rect(
            left = containerRect.left,
            top = containerRect.center.y - halfH,
            right = containerRect.right,
            bottom = containerRect.center.y + halfH,
        )
    }
}

internal fun computeFullscreenFitRects(
    viewportW: Float,
    viewportH: Float,
    mediaAspect: Float,
    allowLongImage: Boolean,
): Pair<Rect, Rect> {
    if (mediaAspect <= 0f || viewportW <= 0f || viewportH <= 0f) {
        val full = Rect(0f, 0f, viewportW.coerceAtLeast(1f), viewportH.coerceAtLeast(1f))
        return full to full
    }
    val fittedH = viewportW / mediaAspect
    if (allowLongImage && fittedH > viewportH * 1.12f) {
        return Rect(0f, 0f, viewportW, viewportH) to Rect(0f, 0f, viewportW, fittedH)
    }
    val viewportAspect = viewportW / viewportH
    val fitRect = if (mediaAspect > viewportAspect) {
        val top = (viewportH - fittedH) / 2f
        Rect(0f, top, viewportW, top + fittedH)
    } else {
        val fittedW = viewportH * mediaAspect
        val left = (viewportW - fittedW) / 2f
        Rect(left, 0f, left + fittedW, viewportH)
    }
    return fitRect to fitRect
}

internal fun computeVisibleDetailTopInsetFraction(
    enterProgress: Float,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffsetPx: Int,
    statusBarTopPx: Float,
): Float {
    if (firstVisibleItemIndex > 0 || statusBarTopPx <= 0f) return 0f
    return (enterProgress - firstVisibleItemScrollOffsetPx / statusBarTopPx).coerceIn(0f, 1f)
}

internal fun computeDetailEnterTranslationY(
    enterProgress: Float,
    statusBarTopPx: Float,
): Float = if (statusBarTopPx <= 0f) 0f else -statusBarTopPx * (1f - enterProgress.coerceIn(0f, 1f))

internal fun computeCardExitTopInsetTranslationY(
    exitFraction: Float,
    statusBarTopPx: Float,
): Float = if (statusBarTopPx <= 0f) 0f else statusBarTopPx * exitFraction.coerceIn(0f, 1f)

internal fun computeDetailExitTranslationY(
    initialFraction: Float,
    currentFraction: Float,
    statusBarTopPx: Float,
): Float = if (statusBarTopPx <= 0f) {
    0f
} else {
    -statusBarTopPx * (initialFraction.coerceIn(0f, 1f) - currentFraction.coerceIn(0f, 1f)).coerceAtLeast(0f)
}

internal fun computeTopAlignedPredictiveBackTranslationY(
    transform: PredictiveBackTransform,
    hostHeightPx: Float,
): Float = transform.translationY + (1f - transform.scale) * hostHeightPx * 0.5f

internal const val CONTAINER_TRANSFORM_DURATION_MS = 360
internal const val AVATAR_HERO_DURATION_MS = 300
internal val ContainerTransformEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

internal const val SHARED_AXIS_Z_ENTER_DURATION_MS = 300
internal const val SHARED_AXIS_Z_ENTER_FADE_MS = 180
internal const val SHARED_AXIS_Z_POP_DURATION_MS = 240
internal const val AVATAR_HERO_EXIT_DURATION_MS = SHARED_AXIS_Z_POP_DURATION_MS
internal const val SHARED_AXIS_Z_POP_FADE_MS = 180
internal const val SHARED_AXIS_Z_ENTER_INITIAL_SCALE = 0.92f
internal const val SHARED_AXIS_Z_POP_EXIT_TARGET_SCALE = 0.90f
internal const val SHARED_AXIS_Z_UNDERLYING_SCALE = 1.03f
internal const val SHARED_AXIS_Z_UNDERLYING_ALPHA = 0.86f
internal const val SHARED_AXIS_Z_PREDICTIVE_EXIT_SCALE_DELTA = 0.06f
internal const val SHARED_AXIS_Z_PREDICTIVE_EXIT_MIN_SCALE = 0.84f

internal data class SharedAxisPredictiveExitState(
    val scale: Float,
    val translationX: Float,
    val translationY: Float,
    val cornerRadiusPx: Float,
    val shadowElevationPx: Float,
    val alpha: Float,
)

internal fun computeSharedAxisPredictiveExit(
    base: PredictiveBackTransform,
    commitProgress: Float,
): SharedAxisPredictiveExitState {
    val t = commitProgress.coerceIn(0f, 1f)
    val scale = (base.scale - SHARED_AXIS_Z_PREDICTIVE_EXIT_SCALE_DELTA * t)
        .coerceAtLeast(SHARED_AXIS_Z_PREDICTIVE_EXIT_MIN_SCALE)
    val shadowElevationPx = base.shadowElevationPx * (1f - t)
    val alpha = (1f - t / 0.82f).coerceIn(0f, 1f)
    return SharedAxisPredictiveExitState(
        scale = scale,
        translationX = base.translationX,
        translationY = base.translationY,
        cornerRadiusPx = base.cornerRadiusPx,
        shadowElevationPx = shadowElevationPx,
        alpha = alpha,
    )
}

internal val SharedContainerEnterTransition: EnterTransition =
    fadeIn(tween(durationMillis = 80, easing = LinearEasing))
internal val SharedContainerExitTransition: ExitTransition =
    fadeOut(tween(durationMillis = 60, delayMillis = 20, easing = LinearEasing))

@OptIn(ExperimentalSharedTransitionApi::class)
val PostContainerBoundsTransform = BoundsTransform { _, _ ->
    tween(durationMillis = CONTAINER_TRANSFORM_DURATION_MS, easing = ContainerTransformEasing)
}

@OptIn(ExperimentalSharedTransitionApi::class)
val AvatarHeroBoundsTransform = BoundsTransform { _, _ ->
    tween(durationMillis = AVATAR_HERO_DURATION_MS, easing = ContainerTransformEasing)
}

val LocalNavEntryId = staticCompositionLocalOf { "" }

val LocalTransitionBoundsRegistry = staticCompositionLocalOf<TransitionBoundsRegistry?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
