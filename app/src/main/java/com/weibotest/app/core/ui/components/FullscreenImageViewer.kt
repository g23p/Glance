package com.weibotest.app.core.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.BitmapImage
import coil3.Extras
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size
import coil3.toBitmap
import com.weibotest.app.R
import com.weibotest.app.core.data.MediaSaver
import com.weibotest.app.core.model.DtoMappers
import com.weibotest.app.core.model.MediaKind
import com.weibotest.app.core.model.WeiboImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val ViewerRetryExtraKey = Extras.Key(default = 0)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private data class ImagePageTransformState(
    var scale: Float = 1f,
    var offsetX: Float = 0f,
    var offsetY: Float = 0f,
)

private val ViewerHeroEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private enum class HeroFlightPhase {
    ENTERING,
    SETTLED,
    EXITING,
}

private data class HeroFlightState(
    val bitmap: ImageBitmap,
    val originRect: Rect,
    val originCornerPx: Float,
    val startClipRect: Rect,
    val startDrawRect: Rect,
    val startCornerPx: Float,
    val mediaAspect: Float,
    val startDragProgress: Float,
    val startBackProgress: Float,
)

private fun resolveCachedImageBitmap(context: Context, image: WeiboImage): ImageBitmap? {
    val memCache = SingletonImageLoader.get(context).memoryCache ?: return null
    val picId = image.picId
    val bKey = imageBoundsKey(image)
    val candidateKeys = buildList {
        if (picId.isNotBlank()) {
            add("img_orig_$picId")
            add("img_preview_$picId")
            add("img_${picId}_$MEDIA_GRID_SINGLE_TARGET_PX")
            add("img_${picId}_$MEDIA_GRID_TILE_TARGET_PX")
        }
        if (bKey.isNotBlank()) {
            add("img_preview_$bKey")
            add("img_${bKey}_$MEDIA_GRID_SINGLE_TARGET_PX")
            add("img_${bKey}_$MEDIA_GRID_TILE_TARGET_PX")
            add("img_${bKey}_article")
        }
    }
    for (key in candidateKeys) {
        val entry = memCache[MemoryCache.Key(key)] ?: continue
        val img = entry.image
        if (img is BitmapImage) {
            return img.bitmap.asImageBitmap()
        }
        val converted = runCatching { img.toBitmap().asImageBitmap() }.getOrNull()
        if (converted != null) return converted
    }
    return null
}

private fun captureCurrentFullscreenRects(
    viewportW: Float,
    viewportH: Float,
    mediaAspect: Float,
    pageState: ImagePageTransformState?,
    outerScale: Float,
    outerShiftX: Float,
    outerShiftY: Float,
): Pair<Rect, Rect> {
    if (viewportW <= 0f || viewportH <= 0f || mediaAspect <= 0f) {
        val full = Rect(0f, 0f, viewportW.coerceAtLeast(1f), viewportH.coerceAtLeast(1f))
        return full to full
    }

    fun transformOuter(x: Float, y: Float): Pair<Float, Float> {
        val ox = viewportW / 2f + (x - viewportW / 2f) * outerScale + outerShiftX
        val oy = viewportH / 2f + (y - viewportH / 2f) * outerScale + outerShiftY
        return ox to oy
    }

    val pScale = pageState?.scale ?: 1f
    val pOffsetX = pageState?.offsetX ?: 0f
    val pOffsetY = pageState?.offsetY ?: 0f

    val fittedH = viewportW / mediaAspect
    val isLongImage = fittedH > viewportH * 1.12f

    return if (isLongImage) {
        val w1 = viewportW * pScale
        val h1 = fittedH * pScale
        val l1 = viewportW / 2f - w1 / 2f + pOffsetX
        val t1 = pOffsetY
        val (dl, dt) = transformOuter(l1, t1)
        val (dr, db) = transformOuter(l1 + w1, t1 + h1)
        val (cl, ct) = transformOuter(0f, 0f)
        val (cr, cb) = transformOuter(viewportW, viewportH)
        Rect(cl, ct, cr, cb) to Rect(dl, dt, dr, db)
    } else {
        val fitRect = computeFullscreenFitRects(viewportW, viewportH, mediaAspect, allowLongImage = false).second
        val cx1 = viewportW / 2f + (fitRect.center.x - viewportW / 2f) * pScale + pOffsetX
        val cy1 = viewportH / 2f + (fitRect.center.y - viewportH / 2f) * pScale + pOffsetY
        val w1 = fitRect.width * pScale
        val h1 = fitRect.height * pScale
        val (dl, dt) = transformOuter(cx1 - w1 / 2f, cy1 - h1 / 2f)
        val (dr, db) = transformOuter(cx1 + w1 / 2f, cy1 + h1 / 2f)
        val (cl, ct) = transformOuter(0f, 0f)
        val (cr, cb) = transformOuter(viewportW, viewportH)
        val drawRect = Rect(dl, dt, dr, db)
        val vpRect = Rect(cl, ct, cr, cb)
        val clipRect = Rect(
            left = maxOf(drawRect.left, vpRect.left),
            top = maxOf(drawRect.top, vpRect.top),
            right = minOf(drawRect.right, vpRect.right).coerceAtLeast(maxOf(drawRect.left, vpRect.left) + 1f),
            bottom = minOf(drawRect.bottom, vpRect.bottom).coerceAtLeast(maxOf(drawRect.top, vpRect.top) + 1f),
        )
        clipRect to drawRect
    }
}

@Composable
fun FullscreenImageViewerDialog(
    images: List<WeiboImage>,
    initialIndex: Int,
    boundsScope: String = "",
    originBoundsProvider: ((WeiboImage) -> Rect?)? = null,
    onDismiss: () -> Unit,
) {
    if (images.isEmpty()) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            if (dialogWindow != null) {
                dialogWindow.setDimAmount(0f)
                dialogWindow.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
                dialogWindow.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    dialogWindow.attributes = dialogWindow.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                val controller = WindowCompat.getInsetsController(dialogWindow, dialogView)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
            onDispose {}
        }
        FullscreenImageViewer(
            images = images,
            initialIndex = initialIndex,
            boundsScope = boundsScope,
            originBoundsProvider = originBoundsProvider,
            onDismiss = onDismiss,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullscreenImageViewer(
    images: List<WeiboImage>,
    initialIndex: Int,
    boundsScope: String = "",
    originBoundsProvider: ((WeiboImage) -> Rect?)? = null,
    onDismiss: () -> Unit,
) {
    if (images.isEmpty()) return

    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val mediaClient = LocalMediaOkHttpClient.current
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 120.dp.toPx() } }
    val originCornerPx = remember(density, images.size) {
        with(density) { (if (images.size == 1) 14.dp else 12.dp).toPx() }
    }

    fun resolveOrigin(image: WeiboImage): Rect? =
        originBoundsProvider?.invoke(image)
            ?: boundsRegistry?.getImageBounds(scopedImageBoundsKey(image, boundsScope))
            ?: boundsRegistry?.getImageBounds(imageBoundsKey(image))

    val initialSafeIndex = initialIndex.coerceIn(0, images.lastIndex)
    val initialImage = images[initialSafeIndex]
    val enterRect = remember(images, initialSafeIndex) { resolveOrigin(initialImage) }
    val enterBitmap = remember(images, initialSafeIndex) {
        if (enterRect != null) resolveCachedImageBitmap(context, initialImage) else null
    }
    val hasEnterFlight = enterRect != null && enterBitmap != null

    var flightPhase by remember(images, initialSafeIndex) {
        mutableStateOf(if (hasEnterFlight) HeroFlightPhase.ENTERING else HeroFlightPhase.SETTLED)
    }
    var activeFlight by remember(images, initialSafeIndex) {
        mutableStateOf(
            if (enterRect != null && enterBitmap != null) {
                val aspect = if (enterBitmap.height > 0) {
                    enterBitmap.width.toFloat() / enterBitmap.height.toFloat()
                } else {
                    1f
                }
                HeroFlightState(
                    bitmap = enterBitmap,
                    originRect = enterRect,
                    originCornerPx = originCornerPx,
                    startClipRect = enterRect,
                    startDrawRect = enterRect,
                    startCornerPx = 0f,
                    mediaAspect = aspect,
                    startDragProgress = 0f,
                    startBackProgress = 0f,
                )
            } else {
                null
            },
        )
    }

    val heroProgress = remember { Animatable(if (hasEnterFlight) 0f else 1f) }
    val openAnim = remember { Animatable(if (hasEnterFlight) 1f else 0f) }
    val backProgressAnim = remember { Animatable(0f) }
    var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var initialBackTouchY by remember { mutableFloatStateOf(Float.NaN) }
    var backTouchDeltaY by remember { mutableFloatStateOf(0f) }
    val backMinEdgeGapPx = with(density) { 8.dp.toPx() }
    val backMaxVerticalShiftPx = with(density) { 28.dp.toPx() }
    val backMaxCornerRadiusPx = with(density) { 28.dp.toPx() }
    val dragDismissY = remember { Animatable(0f) }

    fun currentBackTransform(progress: Float, w: Float, h: Float): PredictiveBackTransform =
        computePredictiveBackTransform(
            progress = progress,
            swipeEdge = backSwipeEdge,
            touchDeltaY = backTouchDeltaY,
            widthPx = w,
            heightPx = h,
            minEdgeGapPx = backMinEdgeGapPx,
            maxVerticalShiftPx = backMaxVerticalShiftPx,
            maxCornerRadiusPx = backMaxCornerRadiusPx,
            maxShadowElevationPx = 0f,
            minScale = 0.86f,
        )
    val pageStates = remember(images) { mutableMapOf<Int, ImagePageTransformState>() }
    val originalRequestedPages = remember(images) { mutableStateMapOf<Int, Boolean>() }
    val originalLoadedPages = remember(images) { mutableStateMapOf<Int, Boolean>() }
    var isDismissing by remember { mutableStateOf(false) }
    var isLiveMuted by remember { mutableStateOf(false) }
    var saveSheetPage by remember { mutableStateOf<Int?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var lastViewportW by remember { mutableFloatStateOf(0f) }
    var lastViewportH by remember { mutableFloatStateOf(0f) }
    val clipPath = remember { Path() }

    val pagerState = rememberPagerState(
        initialPage = initialSafeIndex,
        pageCount = { images.size },
    )

    // Hide the active source thumbnail immediately so there is no ghost duplicate during flight or viewing
    DisposableEffect(boundsRegistry, images, boundsScope) {
        boundsRegistry?.hiddenImageKey = scopedImageBoundsKey(images[initialSafeIndex], boundsScope)
        onDispose {
            boundsRegistry?.hiddenImageKey = null
        }
    }

    LaunchedEffect(pagerState.currentPage, boundsRegistry, images, boundsScope) {
        val current = images[pagerState.currentPage.coerceIn(0, images.lastIndex)]
        boundsRegistry?.hiddenImageKey = scopedImageBoundsKey(current, boundsScope)
    }

    // Ensure status bar icons stay white over the pure-black viewer even in light mode
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
            ?: view.context.findActivity()?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        if (controller != null) {
            controller.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (controller != null && prevLightStatus != null) {
                controller.isAppearanceLightStatusBars = prevLightStatus
            }
        }
    }

    LaunchedEffect(Unit) {
        if (hasEnterFlight) {
            heroProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = ViewerHeroEasing),
            )
            flightPhase = HeroFlightPhase.SETTLED
        } else {
            openAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = ViewerHeroEasing),
            )
        }
    }

    // slideDirection: 1 = slide down out, -1 = slide up out, 0 = scale/fade or fly back to origin
    fun dismissAnimated(slideDirection: Int = 0) {
        if (isDismissing) return
        isDismissing = true
        val currentIdx = pagerState.currentPage.coerceIn(0, images.lastIndex)
        val currentImage = images[currentIdx]
        val exitRect = resolveOrigin(currentImage)
        val exitBitmap = if (exitRect != null) resolveCachedImageBitmap(context, currentImage) else null

        if (exitRect != null && exitBitmap != null && lastViewportW > 0f && lastViewportH > 0f) {
            val aspect = if (currentImage.width > 0 && currentImage.height > 0) {
                currentImage.width.toFloat() / currentImage.height.toFloat()
            } else if (exitBitmap.height > 0) {
                exitBitmap.width.toFloat() / exitBitmap.height.toFloat()
            } else {
                1f
            }
            val dragProgressNow = (abs(dragDismissY.value) / (dismissThresholdPx * 2.5f)).coerceIn(0f, 1f)
            val backNow = backProgressAnim.value
            val backTransformNow = currentBackTransform(backNow, lastViewportW, lastViewportH)
            val outerScale = minOf(backTransformNow.scale, 1f - dragProgressNow * 0.18f)
            val outerShiftX = backTransformNow.translationX
            val outerShiftY = dragDismissY.value + backTransformNow.translationY
            val (startClip, startDraw) = if (flightPhase == HeroFlightPhase.ENTERING) {
                val t = heroProgress.value.coerceIn(0f, 1f)
                val (dstClip, dstDraw) = computeFullscreenFitRects(
                    viewportW = lastViewportW,
                    viewportH = lastViewportH,
                    mediaAspect = aspect,
                    allowLongImage = true,
                )
                val srcDraw = computeCropDrawRect(exitRect, aspect)
                lerpRect(exitRect, dstClip, t) to lerpRect(srcDraw, dstDraw, t)
            } else {
                captureCurrentFullscreenRects(
                    viewportW = lastViewportW,
                    viewportH = lastViewportH,
                    mediaAspect = aspect,
                    pageState = pageStates[currentIdx],
                    outerScale = outerScale,
                    outerShiftX = outerShiftX,
                    outerShiftY = outerShiftY,
                )
            }
            val startCorner = maxOf(
                backTransformNow.cornerRadiusPx,
                with(density) { (dragProgressNow * 24f).dp.toPx() },
            )
            activeFlight = HeroFlightState(
                bitmap = exitBitmap,
                originRect = exitRect,
                originCornerPx = originCornerPx,
                startClipRect = startClip,
                startDrawRect = startDraw,
                startCornerPx = startCorner,
                mediaAspect = aspect,
                startDragProgress = dragProgressNow,
                startBackProgress = backNow,
            )
            flightPhase = HeroFlightPhase.EXITING
            scope.launch {
                heroProgress.snapTo(1f)
                heroProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 260, easing = ViewerHeroEasing),
                )
                onDismiss()
            }
            return
        }

        flightPhase = HeroFlightPhase.SETTLED
        scope.launch {
            if (slideDirection != 0) {
                coroutineScope {
                    launch {
                        dragDismissY.animateTo(
                            targetValue = dragDismissY.value + slideDirection * 520f,
                            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        openAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        )
                    }
                }
            } else {
                openAnim.animateTo(0f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
            }
            onDismiss()
        }
    }

    // Keep enabled unconditionally so setting isDismissing inside onBack never cancels the exit animation
    PredictiveBackHandler(enabled = true) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                if (!isDismissing) {
                    backSwipeEdge = backEvent.swipeEdge
                    if (initialBackTouchY.isNaN()) {
                        initialBackTouchY = backEvent.touchY
                    }
                    backTouchDeltaY = backEvent.touchY - initialBackTouchY
                    backProgressAnim.snapTo(backEvent.progress)
                }
            }
            dismissAnimated(slideDirection = 0)
        } catch (_: CancellationException) {
            if (!isDismissing) {
                scope.launch {
                    backProgressAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                    backTouchDeltaY = 0f
                    initialBackTouchY = Float.NaN
                }
            }
        }
    }

    val open = openAnim.value
    val heroT = heroProgress.value.coerceIn(0f, 1f)
    val back = backProgressAnim.value
    val dragProgress = (abs(dragDismissY.value) / (dismissThresholdPx * 2.5f)).coerceIn(0f, 1f)
    val backdropAlpha = when (flightPhase) {
        HeroFlightPhase.ENTERING -> heroT
        HeroFlightPhase.EXITING -> {
            val f = activeFlight
            val startFade = 1f - maxOf(f?.startBackProgress ?: 0f, f?.startDragProgress ?: 0f) * 0.65f
            (heroT * startFade).coerceIn(0f, 1f)
        }
        HeroFlightPhase.SETTLED -> (open * (1f - maxOf(back, dragProgress) * 0.65f)).coerceIn(0f, 1f)
    }
    val topBarAlpha = when (flightPhase) {
        HeroFlightPhase.ENTERING -> ((heroT - 0.55f) / 0.45f).coerceIn(0f, 1f)
        HeroFlightPhase.EXITING -> 0f
        HeroFlightPhase.SETTLED -> (open * (1f - dragProgress * 2.5f)).coerceIn(0f, 1f)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha)),
    ) {
        val viewportW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewportH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        lastViewportW = viewportW
        lastViewportH = viewportH
        val backTransform = currentBackTransform(back, viewportW, viewportH)
        val dragScaleFactor = minOf(backTransform.scale, 1f - dragProgress * 0.18f)
        val cornerPx = maxOf(
            backTransform.cornerRadiusPx,
            with(density) { (dragProgress * 24f).dp.toPx() },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val contentScale = (0.86f + 0.14f * open) * dragScaleFactor
                    scaleX = contentScale
                    scaleY = contentScale
                    translationX = backTransform.translationX
                    translationY = dragDismissY.value + backTransform.translationY + (1f - open) * 40f
                    alpha = if (flightPhase == HeroFlightPhase.SETTLED) open else 0f
                    clip = back > 0.01f || abs(dragDismissY.value) > 1f
                    shape = RoundedCornerShape(cornerPx)
                },
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = true,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val img = images[page]
                val pageState = pageStates.getOrPut(page) { ImagePageTransformState() }
                ZoomableImagePage(
                    image = img,
                    isActivePage = pagerState.currentPage == page,
                    isViewerSettled = flightPhase == HeroFlightPhase.SETTLED && !isDismissing,
                    overlayAlpha = topBarAlpha,
                    isLiveMuted = isLiveMuted,
                    onToggleLiveMuted = { isLiveMuted = !isLiveMuted },
                    isOriginalRequested = originalRequestedPages[page] == true,
                    onOriginalLoaded = { originalLoadedPages[page] = true },
                    pageState = pageState,
                    onTapExit = { dismissAnimated(slideDirection = 0) },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        saveSheetPage = page
                    },
                    onDragDismissDelta = { deltaY ->
                        if (!isDismissing) {
                            scope.launch {
                                dragDismissY.snapTo(dragDismissY.value + deltaY)
                            }
                        }
                    },
                    onDragDismissEnd = {
                        if (!isDismissing) {
                            if (abs(dragDismissY.value) >= dismissThresholdPx) {
                                val dir = if (dragDismissY.value >= 0f) 1 else -1
                                dismissAnimated(slideDirection = dir)
                            } else {
                                scope.launch {
                                    dragDismissY.animateTo(
                                        0f,
                                        spring(stiffness = Spring.StiffnessMediumLow),
                                    )
                                }
                            }
                        }
                    },
                )
            }

            // Keep HorizontalPager mounted underneath so HD preview loads silently during enter flight
        }

        // Zero-flash synchronous Crop<->Fit flying layer during ENTERING and EXITING
        val flight = activeFlight
        if (flightPhase != HeroFlightPhase.SETTLED && flight != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val srcRect = flight.originRect
                val srcDrawRect = computeCropDrawRect(srcRect, flight.mediaAspect)
                val (endClipRect, endDrawRect) = if (flightPhase == HeroFlightPhase.ENTERING) {
                    computeFullscreenFitRects(
                        viewportW = size.width,
                        viewportH = size.height,
                        mediaAspect = flight.mediaAspect,
                        allowLongImage = true,
                    )
                } else {
                    flight.startClipRect to flight.startDrawRect
                }
                val endCorner = if (flightPhase == HeroFlightPhase.ENTERING) 0f else flight.startCornerPx
                val curClip = lerpRect(srcRect, endClipRect, heroT)
                val curDraw = lerpRect(srcDrawRect, endDrawRect, heroT)
                val curCorner = flight.originCornerPx + (endCorner - flight.originCornerPx) * heroT

                clipPath.rewind()
                clipPath.addRoundRect(RoundRect(curClip, CornerRadius(curCorner, curCorner)))
                clipPath(clipPath) {
                    drawImage(
                        image = flight.bitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(flight.bitmap.width, flight.bitmap.height),
                        dstOffset = IntOffset(curDraw.left.roundToInt(), curDraw.top.roundToInt()),
                        dstSize = IntSize(
                            curDraw.width.roundToInt().coerceAtLeast(1),
                            curDraw.height.roundToInt().coerceAtLeast(1),
                        ),
                    )
                }
            }
        }

        // Top bar overlay sits above the flying canvas so it fades in smoothly during enter flight
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .graphicsLayer { alpha = topBarAlpha },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.52f),
                shape = RoundedCornerShape(16.dp),
            ) {
                val currentPage = pagerState.currentPage
                val current = images[currentPage]
                val origTag = if (originalLoadedPages[currentPage] == true) " · 原图" else ""
                val tag = when (current.kind) {
                    MediaKind.LIVE_PHOTO -> " · 实况"
                    MediaKind.GIF -> " · GIF"
                    MediaKind.IMAGE -> ""
                }
                Text(
                    text = "${currentPage + 1} / ${images.size}$origTag$tag",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            IconButton(onClick = { dismissAnimated(slideDirection = 0) }) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭大图",
                    tint = Color.White,
                )
            }
        }

        if (isSaving) {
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
                    text = "正在保存...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
        }
    }

    val sheetPage = saveSheetPage
    val sheetTarget = sheetPage?.let { images.getOrNull(it) }
    if (sheetPage != null && sheetTarget != null) {
        val isCurrentOriginalLoaded = originalLoadedPages[sheetPage] == true
        val isCurrentOriginalRequested = originalRequestedPages[sheetPage] == true
        ModalBottomSheet(
            onDismissRequest = { saveSheetPage = null },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
            ) {
                when {
                    isCurrentOriginalLoaded -> {
                        ListItem(
                            headlineContent = { Text("已加载原图") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                        )
                    }

                    isCurrentOriginalRequested -> {
                        ListItem(
                            headlineContent = { Text("正在加载原图...") },
                            leadingContent = {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                )
                            },
                        )
                    }

                    else -> {
                        ListItem(
                            headlineContent = { Text("加载原图") },
                            supportingContent = { Text("查看最高清晰度完整原图") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Hd,
                                    contentDescription = null,
                                )
                            },
                            modifier = Modifier.clickable {
                                originalRequestedPages[sheetPage] = true
                                saveSheetPage = null
                            },
                        )
                    }
                }
                ListItem(
                    headlineContent = { Text("保存原图到相册") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                        )
                    },
                    modifier = Modifier.clickable {
                        val client = mediaClient
                        saveSheetPage = null
                        if (client == null) {
                            Toast.makeText(context, "媒体下载组件未就绪", Toast.LENGTH_SHORT).show()
                            return@clickable
                        }
                        if (!isSaving) {
                            isSaving = true
                            scope.launch {
                                val res = MediaSaver.saveImageToGallery(
                                    context = context,
                                    okHttpClient = client,
                                    url = sheetTarget.largeUrl.ifBlank { sheetTarget.thumbUrl },
                                    fallbackUrl = sheetTarget.thumbUrl,
                                    preferredName = sheetTarget.picId,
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
                if (sheetTarget.kind == MediaKind.LIVE_PHOTO && sheetTarget.liveVideoUrl.isNotBlank()) {
                    ListItem(
                        headlineContent = { Text("保存实况视频到相册") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier.clickable {
                            val client = mediaClient
                            saveSheetPage = null
                            if (client == null) {
                                Toast.makeText(context, "媒体下载组件未就绪", Toast.LENGTH_SHORT).show()
                                return@clickable
                            }
                            if (!isSaving) {
                                isSaving = true
                                scope.launch {
                                    val res = MediaSaver.saveVideoToGallery(
                                        context = context,
                                        okHttpClient = client,
                                        url = DtoMappers.normalizeLivePhotoVideoUrl(sheetTarget.liveVideoUrl),
                                        preferredName = "${sheetTarget.picId}_live",
                                        onRefreshUrl = {
                                            DtoMappers.buildLivePhotoPlayProxyUrl(sheetTarget.liveVideoUrl).orEmpty()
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
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                TextButton(
                    onClick = { saveSheetPage = null },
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

private enum class ViewerDragLock {
    NONE,
    VERTICAL_DISMISS,
    VERTICAL_SCROLL,
    HORIZONTAL_PAGER,
}

internal data class PanBounds(
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
)

private fun computeFittedContentSize(
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    naturalWidthPx: Float,
    naturalHeightPx: Float,
): Pair<Float, Float> {
    if (viewportWidthPx > 0f && viewportHeightPx > 0f && naturalWidthPx > 0f && naturalHeightPx > 0f) {
        val mediaAspect = naturalWidthPx / naturalHeightPx
        val viewportAspect = viewportWidthPx / viewportHeightPx
        return if (mediaAspect >= viewportAspect) {
            viewportWidthPx to (viewportWidthPx / mediaAspect)
        } else {
            (viewportHeightPx * mediaAspect) to viewportHeightPx
        }
    }
    return viewportWidthPx to viewportHeightPx
}

internal fun computePanBounds(
    scale: Float,
    isLongImage: Boolean,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    fittedHeightPx: Float,
    naturalWidthPx: Float = 0f,
    naturalHeightPx: Float = 0f,
): PanBounds {
    return if (isLongImage) {
        val maxX = ((viewportWidthPx * scale - viewportWidthPx) / 2f).coerceAtLeast(0f)
        val minY = (viewportHeightPx - fittedHeightPx * scale).coerceAtMost(0f)
        PanBounds(maxX = maxX, minY = minY, maxY = 0f)
    } else {
        val (baseW, baseH) = computeFittedContentSize(
            viewportWidthPx = viewportWidthPx,
            viewportHeightPx = viewportHeightPx,
            naturalWidthPx = naturalWidthPx,
            naturalHeightPx = naturalHeightPx,
        )
        val maxX = ((baseW * scale - viewportWidthPx) / 2f).coerceAtLeast(0f)
        val maxY = ((baseH * scale - viewportHeightPx) / 2f).coerceAtLeast(0f)
        PanBounds(maxX = maxX, minY = -maxY, maxY = maxY)
    }
}

internal fun computeMaxZoomScale(
    isLongImage: Boolean,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    naturalWidthPx: Float,
    naturalHeightPx: Float,
): Float {
    if (isLongImage ||
        viewportWidthPx <= 0f ||
        viewportHeightPx <= 0f ||
        naturalWidthPx <= 0f ||
        naturalHeightPx <= 0f
    ) {
        return 4f
    }
    val (baseW, baseH) = computeFittedContentSize(
        viewportWidthPx = viewportWidthPx,
        viewportHeightPx = viewportHeightPx,
        naturalWidthPx = naturalWidthPx,
        naturalHeightPx = naturalHeightPx,
    )
    val fillScale = maxOf(
        viewportWidthPx / baseW.coerceAtLeast(1f),
        viewportHeightPx / baseH.coerceAtLeast(1f),
    )
    return maxOf(4f, (fillScale * 1.35f).coerceAtMost(8f))
}

private class LivePhotoPlayerState(
    val exoPlayer: ExoPlayer,
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasRenderedFirstFrame: Boolean,
    liveFailed: Boolean,
    private val onReplay: () -> Unit,
    private val onPause: () -> Unit,
    private val onRetry: () -> Unit,
) {
    var isPlaying by mutableStateOf(isPlaying)
    var isBuffering by mutableStateOf(isBuffering)
    var hasRenderedFirstFrame by mutableStateOf(hasRenderedFirstFrame)
    var liveFailed by mutableStateOf(liveFailed)

    fun replay() = onReplay()
    fun pause() = onPause()
    fun retry() = onRetry()
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun rememberLivePhotoPlayerState(
    picId: String,
    initialLiveUrl: String,
    isViewerSettled: Boolean,
    isZoomed: Boolean,
    isLiveMuted: Boolean,
): LivePhotoPlayerState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mediaClient = LocalMediaOkHttpClient.current

    var activeLiveUrl by remember(picId, initialLiveUrl) { mutableStateOf(initialLiveUrl) }
    var retriedWithProxy by remember(picId, initialLiveUrl) { mutableStateOf(false) }
    var hasAutoPlayed by remember(picId, initialLiveUrl) { mutableStateOf(false) }
    var hasPrepared by remember(picId, initialLiveUrl) { mutableStateOf(false) }

    val exoPlayer = remember(context, mediaClient, picId, initialLiveUrl) {
        val httpClient = mediaClient ?: OkHttpClient()
        val dataSourceFactory = OkHttpDataSource.Factory(httpClient)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
    }

    val state = remember(exoPlayer, picId, initialLiveUrl) {
        lateinit var holder: LivePhotoPlayerState
        holder = LivePhotoPlayerState(
            exoPlayer = exoPlayer,
            isPlaying = false,
            isBuffering = false,
            hasRenderedFirstFrame = false,
            liveFailed = false,
            onReplay = {
                holder.liveFailed = false
                if (!hasPrepared || exoPlayer.playbackState == Player.STATE_IDLE) {
                    holder.hasRenderedFirstFrame = false
                    holder.isBuffering = true
                    hasPrepared = true
                    exoPlayer.setMediaItem(MediaItem.fromUri(activeLiveUrl))
                    exoPlayer.prepare()
                } else {
                    holder.isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING
                    exoPlayer.seekTo(0L)
                }
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            },
            onPause = {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                holder.isPlaying = false
                holder.isBuffering = false
            },
            onRetry = {
                holder.liveFailed = false
                holder.hasRenderedFirstFrame = false
                holder.isBuffering = true
                hasPrepared = true
                exoPlayer.setMediaItem(MediaItem.fromUri(activeLiveUrl))
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            },
        )
        holder
    }

    LaunchedEffect(exoPlayer, isLiveMuted) {
        exoPlayer.volume = if (isLiveMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer, picId, initialLiveUrl) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                state.hasRenderedFirstFrame = true
                state.isBuffering = false
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> state.isBuffering = exoPlayer.playWhenReady
                    Player.STATE_READY -> state.isBuffering = false
                    Player.STATE_ENDED -> {
                        state.isPlaying = false
                        state.isBuffering = false
                    }
                    else -> Unit
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                state.isPlaying = playing
                if (playing) {
                    state.isBuffering = false
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val proxy = if (!retriedWithProxy) {
                    DtoMappers.buildLivePhotoPlayProxyUrl(activeLiveUrl)
                } else {
                    null
                }
                if (proxy != null && proxy != activeLiveUrl) {
                    retriedWithProxy = true
                    activeLiveUrl = proxy
                    state.liveFailed = false
                    state.hasRenderedFirstFrame = false
                    state.isBuffering = true
                    hasPrepared = true
                    exoPlayer.setMediaItem(MediaItem.fromUri(proxy))
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    state.liveFailed = true
                    state.isPlaying = false
                    state.isBuffering = false
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                state.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isViewerSettled, isZoomed, exoPlayer, picId, initialLiveUrl) {
        if (!isViewerSettled || isZoomed) {
            state.pause()
        } else if (!hasAutoPlayed) {
            hasAutoPlayed = true
            state.liveFailed = false
            state.hasRenderedFirstFrame = false
            state.isBuffering = true
            hasPrepared = true
            exoPlayer.setMediaItem(MediaItem.fromUri(activeLiveUrl))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    return state
}

@Composable
private fun ZoomableImagePage(
    image: WeiboImage,
    isActivePage: Boolean,
    isViewerSettled: Boolean,
    overlayAlpha: Float,
    isLiveMuted: Boolean,
    onToggleLiveMuted: () -> Unit,
    isOriginalRequested: Boolean,
    onOriginalLoaded: () -> Unit,
    pageState: ImagePageTransformState,
    onTapExit: () -> Unit,
    onLongPress: () -> Unit,
    onDragDismissDelta: (Float) -> Unit,
    onDragDismissEnd: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val context = LocalContext.current

    var naturalWidth by remember(image.picId) { mutableFloatStateOf(image.width.toFloat()) }
    var naturalHeight by remember(image.picId) { mutableFloatStateOf(image.height.toFloat()) }
    val scaleAnim = remember(image.picId, pageState) { Animatable(pageState.scale) }
    val offsetXAnim = remember(image.picId, pageState) { Animatable(pageState.offsetX) }
    val offsetYAnim = remember(image.picId, pageState) { Animatable(pageState.offsetY) }
    var flingJob by remember(image.picId) { mutableStateOf<Job?>(null) }
    var zoomAnimJob by remember(image.picId) { mutableStateOf<Job?>(null) }

    LaunchedEffect(scaleAnim.value, offsetXAnim.value, offsetYAnim.value, pageState) {
        pageState.scale = scaleAnim.value
        pageState.offsetX = offsetXAnim.value
        pageState.offsetY = offsetYAnim.value
    }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            flingJob?.cancel()
            flingJob = null
        }
    }

    val initialLiveUrl = remember(image.picId, image.liveVideoUrl, image.kind) {
        if (image.kind == MediaKind.LIVE_PHOTO) {
            DtoMappers.normalizeLivePhotoVideoUrl(image.liveVideoUrl)
        } else {
            ""
        }
    }
    val hasLivePhotoVideo = initialLiveUrl.isNotBlank() && !initialLiveUrl.startsWith("demo://")
    val isZoomed = scaleAnim.value > 1.05f
    var playRequestedAfterUnzoom by remember(image.picId) { mutableStateOf(false) }

    val liveState = if (hasLivePhotoVideo && isActivePage) {
        rememberLivePhotoPlayerState(
            picId = image.picId,
            initialLiveUrl = initialLiveUrl,
            isViewerSettled = isViewerSettled,
            isZoomed = isZoomed,
            isLiveMuted = isLiveMuted,
        )
    } else {
        null
    }

    LaunchedEffect(isZoomed, playRequestedAfterUnzoom, liveState) {
        if (!isZoomed && playRequestedAfterUnzoom && liveState != null) {
            playRequestedAfterUnzoom = false
            liveState.replay()
        }
    }

    val showLiveVideoLayer = liveState != null &&
        liveState.isPlaying &&
        liveState.hasRenderedFirstFrame &&
        isViewerSettled &&
        !isZoomed &&
        !liveState.liveFailed
    val liveSurfaceAlpha by animateFloatAsState(
        targetValue = if (showLiveVideoLayer) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "live_photo_alpha",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val viewportWidthPx = constraints.maxWidth.toFloat()
        val viewportHeightPx = constraints.maxHeight.toFloat()
        val fittedHeightPx = if (naturalWidth > 0f && naturalHeight > 0f && viewportWidthPx > 0f) {
            viewportWidthPx * (naturalHeight / naturalWidth)
        } else {
            0f
        }
        val isLongImage = viewportWidthPx > 0f &&
            viewportHeightPx > 0f &&
            fittedHeightPx > viewportHeightPx * 1.12f

        val latestIsLong by rememberUpdatedState(isLongImage)
        val latestViewportW by rememberUpdatedState(viewportWidthPx)
        val latestViewportH by rememberUpdatedState(viewportHeightPx)
        val latestFittedH by rememberUpdatedState(fittedHeightPx)
        val latestNaturalW by rememberUpdatedState(naturalWidth)
        val latestNaturalH by rememberUpdatedState(naturalHeight)
        val latestTapExit by rememberUpdatedState(onTapExit)
        val latestLongPress by rememberUpdatedState(onLongPress)
        val latestDismissDelta by rememberUpdatedState(onDragDismissDelta)
        val latestDismissEnd by rememberUpdatedState(onDragDismissEnd)

        val originalUrl = image.largeUrl.ifBlank { image.thumbUrl }
        val previewUrl = image.previewUrl.ifBlank { originalUrl }
        val thumbUrl = image.thumbUrl.takeIf { it.isNotBlank() && it != previewUrl }
        var isPreviewLoaded by remember(image.picId, originalUrl) { mutableStateOf(false) }
        var isOriginalLoaded by remember(image.picId, originalUrl) { mutableStateOf(false) }
        var loadFailed by remember(image.picId, originalUrl) { mutableStateOf(false) }
        var retryNonce by remember(image.picId, originalUrl) { mutableIntStateOf(0) }

        LaunchedEffect(isOriginalRequested) {
            if (isOriginalRequested) {
                loadFailed = false
            }
        }

        val cachedThumbMemoryKey = remember(image.picId, context) {
            if (image.picId.isBlank()) return@remember null
            val memCache = SingletonImageLoader.get(context).memoryCache ?: return@remember null
            listOf(
                "img_${image.picId}_$MEDIA_GRID_SINGLE_TARGET_PX",
                "img_${image.picId}_$MEDIA_GRID_TILE_TARGET_PX",
            ).firstOrNull { memCache[MemoryCache.Key(it)] != null }
        }

        val thumbRequest = remember(thumbUrl, image.picId, cachedThumbMemoryKey, context) {
            if (thumbUrl == null) {
                null
            } else {
                ImageRequest.Builder(context)
                    .data(thumbUrl)
                    .crossfade(false)
                    .apply {
                        if (cachedThumbMemoryKey != null) {
                            memoryCacheKey(cachedThumbMemoryKey)
                            placeholderMemoryCacheKey(cachedThumbMemoryKey)
                        }
                        if (image.picId.isNotBlank()) {
                            diskCacheKey("img_thumb_${image.picId}")
                        }
                    }
                    .build()
            }
        }

        val previewMemKey = remember(image.picId, previewUrl, thumbUrl) {
            image.picId.takeIf { it.isNotBlank() }?.let { "img_preview_$it" }
                ?: imageBoundsKey(image).takeIf { it.isNotBlank() }?.let { "img_preview_$it" }
        }

        val previewRequest = remember(
            previewUrl,
            thumbUrl,
            cachedThumbMemoryKey,
            previewMemKey,
            isLongImage,
            viewportWidthPx,
            fittedHeightPx,
            naturalWidth,
            naturalHeight,
            retryNonce,
            context,
        ) {
            ImageRequest.Builder(context)
                .data(previewUrl)
                .crossfade(false)
                .apply {
                    if (thumbUrl == null && cachedThumbMemoryKey != null) {
                        placeholderMemoryCacheKey(cachedThumbMemoryKey)
                    }
                    if (isLongImage && viewportWidthPx > 0f && fittedHeightPx > 0f) {
                        size(
                            viewportWidthPx.toInt().coerceAtLeast(1),
                            fittedHeightPx.toInt().coerceIn(1, 8192),
                        )
                        precision(Precision.EXACT)
                    } else if (naturalWidth <= 0f || naturalHeight <= 0f) {
                        size(Size.ORIGINAL)
                    }
                    if (!previewMemKey.isNullOrBlank()) {
                        memoryCacheKey(previewMemKey)
                    }
                    diskCacheKey(
                        if (image.picId.isNotBlank()) "img_preview_${image.picId}" else stableSinaDiskCacheKey(previewUrl),
                    )
                    if (retryNonce > 0) {
                        extras[ViewerRetryExtraKey] = retryNonce
                    }
                }
                .build()
        }

        val originalRequest = remember(
            isOriginalRequested,
            originalUrl,
            isLongImage,
            viewportWidthPx,
            fittedHeightPx,
            naturalWidth,
            naturalHeight,
            retryNonce,
            context,
        ) {
            if (!isOriginalRequested) {
                null
            } else {
                ImageRequest.Builder(context)
                    .data(originalUrl)
                    .crossfade(false)
                    .allowRgb565(false)
                    .apply {
                        if (isLongImage && viewportWidthPx > 0f && fittedHeightPx > 0f) {
                            val reqW = maxOf(viewportWidthPx.toInt(), 1440)
                            val reqH = fittedHeightPx.toInt().coerceIn(1, 8192)
                            size(reqW, reqH)
                            precision(Precision.INEXACT)
                        } else if (naturalWidth > 0f && naturalHeight > 0f) {
                            val maxEdge = maxOf(naturalWidth, naturalHeight)
                            if (maxEdge <= 4096f) {
                                size(Size.ORIGINAL)
                            } else {
                                val factor = 4096f / maxEdge
                                size(
                                    (naturalWidth * factor).roundToInt().coerceAtLeast(1),
                                    (naturalHeight * factor).roundToInt().coerceAtLeast(1),
                                )
                                precision(Precision.EXACT)
                            }
                        } else {
                            size(4096, 4096)
                            precision(Precision.INEXACT)
                        }
                        diskCacheKey(
                            if (image.picId.isNotBlank()) "img_orig_${image.picId}" else stableSinaDiskCacheKey(originalUrl),
                        )
                        if (image.picId.isNotBlank()) {
                            memoryCacheKey("img_orig_${image.picId}")
                        }
                        if (retryNonce > 0) {
                            extras[ViewerRetryExtraKey] = retryNonce
                        }
                    }
                    .build()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(image.picId) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            flingJob?.cancel()
                            flingJob = null
                            zoomAnimJob?.cancel()

                            val curScale = scaleAnim.value
                            val targetScale = if (curScale > 1.1f) 1f else 2.4f
                            val longImg = latestIsLong
                            val vw = latestViewportW
                            val vh = latestViewportH
                            val fh = latestFittedH
                            val bounds = computePanBounds(
                                scale = targetScale,
                                isLongImage = longImg,
                                viewportWidthPx = vw,
                                viewportHeightPx = vh,
                                fittedHeightPx = fh,
                                naturalWidthPx = latestNaturalW,
                                naturalHeightPx = latestNaturalH,
                            )

                            val targetX: Float
                            val targetY: Float
                            if (longImg) {
                                val pivotX = vw / 2f
                                val curX = offsetXAnim.value
                                val curY = offsetYAnim.value
                                val imgX = (tapOffset.x - pivotX - curX) / curScale
                                val imgY = (tapOffset.y - curY) / curScale
                                targetX = (tapOffset.x - pivotX - imgX * targetScale)
                                    .coerceIn(-bounds.maxX, bounds.maxX)
                                targetY = (tapOffset.y - imgY * targetScale)
                                    .coerceIn(bounds.minY, bounds.maxY)
                            } else if (targetScale <= 1.02f) {
                                targetX = 0f
                                targetY = 0f
                            } else {
                                val pivotX = vw / 2f
                                val pivotY = vh / 2f
                                targetX = (-(tapOffset.x - pivotX) * (targetScale - 1f))
                                    .coerceIn(-bounds.maxX, bounds.maxX)
                                targetY = (-(tapOffset.y - pivotY) * (targetScale - 1f))
                                    .coerceIn(bounds.minY, bounds.maxY)
                            }

                            zoomAnimJob = scope.launch {
                                offsetYAnim.updateBounds(lowerBound = null, upperBound = null)
                                coroutineScope {
                                    launch {
                                        scaleAnim.animateTo(
                                            targetValue = targetScale,
                                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                                        )
                                    }
                                    launch {
                                        offsetXAnim.animateTo(
                                            targetValue = targetX,
                                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                                        )
                                    }
                                    launch {
                                        offsetYAnim.animateTo(
                                            targetValue = targetY,
                                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                                        )
                                    }
                                }
                            }
                        },
                        onTap = {
                            if (scaleAnim.value <= 1.05f) {
                                latestTapExit()
                            }
                        },
                        onLongPress = {
                            latestLongPress()
                        },
                    )
                }
                .pointerInput(image.picId) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        flingJob?.cancel()
                        flingJob = null
                        zoomAnimJob?.cancel()
                        zoomAnimJob = null
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(firstDown.uptimeMillis, firstDown.position)

                        var dragLock = ViewerDragLock.NONE
                        var wasPinching = false
                        var accumDx = 0f
                        var accumDy = 0f

                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                if (dragLock == ViewerDragLock.VERTICAL_DISMISS) {
                                    dragLock = ViewerDragLock.NONE
                                    latestDismissEnd()
                                }
                                wasPinching = true
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val curScale = scaleAnim.value
                                val vw = latestViewportW
                                val vh = latestViewportH
                                val fh = latestFittedH
                                val longImg = latestIsLong
                                val natW = latestNaturalW
                                val natH = latestNaturalH
                                val maxSettleScale = computeMaxZoomScale(
                                    isLongImage = longImg,
                                    viewportWidthPx = vw,
                                    viewportHeightPx = vh,
                                    naturalWidthPx = natW,
                                    naturalHeightPx = natH,
                                )
                                val nextScale = (curScale * zoom).coerceIn(0.78f, maxSettleScale * 1.15f)
                                val pivotX = vw / 2f
                                val pivotY = if (longImg) 0f else vh / 2f

                                val curX = offsetXAnim.value
                                val curY = offsetYAnim.value
                                val rawNextX: Float
                                val rawNextY: Float
                                if (centroid.isSpecified) {
                                    val prevCx = centroid.x - pan.x
                                    val prevCy = centroid.y - pan.y
                                    val localX = (prevCx - pivotX - curX) / curScale
                                    val localY = (prevCy - pivotY - curY) / curScale
                                    rawNextX = centroid.x - pivotX - localX * nextScale
                                    rawNextY = centroid.y - pivotY - localY * nextScale
                                } else {
                                    rawNextX = curX + pan.x
                                    rawNextY = curY + pan.y
                                }

                                val clampScale = nextScale.coerceAtLeast(1f)
                                val bounds = computePanBounds(
                                    scale = clampScale,
                                    isLongImage = longImg,
                                    viewportWidthPx = vw,
                                    viewportHeightPx = vh,
                                    fittedHeightPx = fh,
                                    naturalWidthPx = natW,
                                    naturalHeightPx = natH,
                                )
                                val nextX = rawNextX.coerceIn(-bounds.maxX, bounds.maxX)
                                val nextY = rawNextY.coerceIn(bounds.minY, bounds.maxY)

                                scope.launch {
                                    scaleAnim.snapTo(nextScale)
                                    offsetXAnim.snapTo(nextX)
                                    offsetYAnim.updateBounds(lowerBound = null, upperBound = null)
                                    offsetYAnim.snapTo(nextY)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pressedCount == 1 && !wasPinching && scaleAnim.value > 1.02f) {
                                val pan = event.calculatePan()
                                if (pan != Offset.Zero) {
                                    val bounds = computePanBounds(
                                        scale = scaleAnim.value,
                                        isLongImage = latestIsLong,
                                        viewportWidthPx = latestViewportW,
                                        viewportHeightPx = latestViewportH,
                                        fittedHeightPx = latestFittedH,
                                        naturalWidthPx = latestNaturalW,
                                        naturalHeightPx = latestNaturalH,
                                    )
                                    val curX = offsetXAnim.value
                                    val atHorizontalEdge = (curX <= -bounds.maxX + 1f && pan.x < 0f) ||
                                        (curX >= bounds.maxX - 1f && pan.x > 0f)
                                    val mainlyHorizontal = abs(pan.x) > abs(pan.y)
                                    if (!(atHorizontalEdge && mainlyHorizontal)) {
                                        val nextX = (curX + pan.x).coerceIn(-bounds.maxX, bounds.maxX)
                                        val nextY = (offsetYAnim.value + pan.y).coerceIn(bounds.minY, bounds.maxY)
                                        scope.launch {
                                            offsetXAnim.snapTo(nextX)
                                            offsetYAnim.updateBounds(lowerBound = null, upperBound = null)
                                            offsetYAnim.snapTo(nextY)
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } else if (pressedCount == 1 && !wasPinching && scaleAnim.value <= 1.02f) {
                                val primaryChange = event.changes.firstOrNull { it.pressed }
                                if (primaryChange != null) {
                                    velocityTracker.addPosition(primaryChange.uptimeMillis, primaryChange.position)
                                }
                                val pan = event.calculatePan()
                                val bounds = computePanBounds(
                                    scale = 1f,
                                    isLongImage = latestIsLong,
                                    viewportWidthPx = latestViewportW,
                                    viewportHeightPx = latestViewportH,
                                    fittedHeightPx = latestFittedH,
                                    naturalWidthPx = latestNaturalW,
                                    naturalHeightPx = latestNaturalH,
                                )

                                if (dragLock == ViewerDragLock.NONE) {
                                    accumDx += pan.x
                                    accumDy += pan.y
                                    val dist = hypot(accumDx, accumDy)
                                    if (dist > touchSlop) {
                                        if (abs(accumDy) > abs(accumDx) * 1.15f) {
                                            if (latestIsLong) {
                                                val atTop = offsetYAnim.value >= -1f
                                                val atBottom = offsetYAnim.value <= bounds.minY + 1f
                                                if ((accumDy > 0f && atTop) || (accumDy < 0f && atBottom)) {
                                                    dragLock = ViewerDragLock.VERTICAL_DISMISS
                                                    latestDismissDelta(accumDy)
                                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                                } else {
                                                    dragLock = ViewerDragLock.VERTICAL_SCROLL
                                                    val nextY = (offsetYAnim.value + accumDy).coerceIn(bounds.minY, bounds.maxY)
                                                    scope.launch {
                                                        offsetYAnim.updateBounds(lowerBound = null, upperBound = null)
                                                        offsetYAnim.snapTo(nextY)
                                                    }
                                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                                }
                                            } else {
                                                dragLock = ViewerDragLock.VERTICAL_DISMISS
                                                latestDismissDelta(accumDy)
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                        } else {
                                            dragLock = ViewerDragLock.HORIZONTAL_PAGER
                                        }
                                    }
                                } else if (dragLock == ViewerDragLock.VERTICAL_DISMISS) {
                                    if (pan.y != 0f) {
                                        latestDismissDelta(pan.y)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else if (dragLock == ViewerDragLock.VERTICAL_SCROLL) {
                                    if (pan.y != 0f) {
                                        val nextY = (offsetYAnim.value + pan.y).coerceIn(bounds.minY, bounds.maxY)
                                        scope.launch {
                                            offsetYAnim.updateBounds(lowerBound = null, upperBound = null)
                                            offsetYAnim.snapTo(nextY)
                                        }
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (wasPinching) {
                            val maxSettleScale = computeMaxZoomScale(
                                isLongImage = latestIsLong,
                                viewportWidthPx = latestViewportW,
                                viewportHeightPx = latestViewportH,
                                naturalWidthPx = latestNaturalW,
                                naturalHeightPx = latestNaturalH,
                            )
                            val clampedScale = scaleAnim.value.coerceIn(1f, maxSettleScale)
                            val bounds = computePanBounds(
                                scale = clampedScale,
                                isLongImage = latestIsLong,
                                viewportWidthPx = latestViewportW,
                                viewportHeightPx = latestViewportH,
                                fittedHeightPx = latestFittedH,
                                naturalWidthPx = latestNaturalW,
                                naturalHeightPx = latestNaturalH,
                            )
                            val targetX = offsetXAnim.value.coerceIn(-bounds.maxX, bounds.maxX)
                            val targetY = if (!latestIsLong && clampedScale <= 1.02f) {
                                0f
                            } else {
                                offsetYAnim.value.coerceIn(bounds.minY, bounds.maxY)
                            }
                            zoomAnimJob = scope.launch {
                                val settleSpec = spring<Float>(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                )
                                offsetYAnim.updateBounds(lowerBound = null, upperBound = null)
                                coroutineScope {
                                    launch { scaleAnim.animateTo(clampedScale, settleSpec) }
                                    launch { offsetXAnim.animateTo(targetX, settleSpec) }
                                    launch { offsetYAnim.animateTo(targetY, settleSpec) }
                                }
                            }
                        } else {
                            when (dragLock) {
                                ViewerDragLock.VERTICAL_DISMISS -> latestDismissEnd()
                                ViewerDragLock.VERTICAL_SCROLL -> {
                                    val bounds = computePanBounds(
                                        scale = scaleAnim.value,
                                        isLongImage = latestIsLong,
                                        viewportWidthPx = latestViewportW,
                                        viewportHeightPx = latestViewportH,
                                        fittedHeightPx = latestFittedH,
                                        naturalWidthPx = latestNaturalW,
                                        naturalHeightPx = latestNaturalH,
                                    )
                                    val velocityY = velocityTracker.calculateVelocity().y
                                    if (abs(velocityY) > 60f) {
                                        flingJob = scope.launch {
                                            try {
                                                offsetYAnim.updateBounds(
                                                    lowerBound = bounds.minY,
                                                    upperBound = bounds.maxY,
                                                )
                                                offsetYAnim.animateDecay(
                                                    initialVelocity = velocityY,
                                                    animationSpec = exponentialDecay(frictionMultiplier = 1.4f),
                                                )
                                            } finally {
                                                offsetYAnim.updateBounds(lowerBound = null, upperBound = null)
                                            }
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                },
            contentAlignment = if (isLongImage) Alignment.TopCenter else Alignment.Center,
        ) {
            val imageModifier = if (isLongImage) {
                Modifier
                    .layout { measurable, layoutConstraints ->
                        val targetW = layoutConstraints.maxWidth
                        val targetH = fittedHeightPx.roundToInt().coerceAtLeast(layoutConstraints.maxHeight)
                        val placeable = measurable.measure(Constraints.fixed(width = targetW, height = targetH))
                        layout(layoutConstraints.maxWidth, layoutConstraints.maxHeight) {
                            placeable.place(0, 0)
                        }
                    }
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        translationX = offsetXAnim.value
                        translationY = offsetYAnim.value
                    }
            } else {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin.Center
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        translationX = offsetXAnim.value
                        translationY = offsetYAnim.value
                    }
            }

            if (originalUrl.startsWith("demo://")) {
                DemoMediaArtwork(
                    seed = originalUrl,
                    modifier = imageModifier,
                )
            } else {
                if (!isPreviewLoaded && !isOriginalLoaded && thumbRequest != null) {
                    AsyncImage(
                        model = thumbRequest,
                        contentDescription = null,
                        alignment = if (isLongImage) Alignment.TopCenter else Alignment.Center,
                        contentScale = if (isLongImage) ContentScale.FillWidth else ContentScale.Fit,
                        onSuccess = { state ->
                            if (naturalWidth <= 0f || naturalHeight <= 0f) {
                                val intrinsic = state.painter.intrinsicSize
                                if (intrinsic.isSpecified && intrinsic.width > 0f && intrinsic.height > 0f) {
                                    naturalWidth = intrinsic.width
                                    naturalHeight = intrinsic.height
                                }
                            }
                        },
                        modifier = imageModifier,
                    )
                }
                if (!isOriginalLoaded) {
                    AsyncImage(
                        model = previewRequest,
                        contentDescription = null,
                        alignment = if (isLongImage) Alignment.TopCenter else Alignment.Center,
                        contentScale = if (isLongImage) ContentScale.FillWidth else ContentScale.Fit,
                        onSuccess = { state ->
                            isPreviewLoaded = true
                            if (!isOriginalRequested) {
                                loadFailed = false
                            }
                            val intrinsic = state.painter.intrinsicSize
                            if (intrinsic.isSpecified && intrinsic.width > 0f && intrinsic.height > 0f) {
                                naturalWidth = intrinsic.width
                                naturalHeight = intrinsic.height
                            }
                        },
                        onError = {
                            if (!isOriginalRequested) {
                                loadFailed = true
                            }
                        },
                        modifier = imageModifier,
                    )
                }
                if (originalRequest != null) {
                    AsyncImage(
                        model = originalRequest,
                        contentDescription = null,
                        alignment = if (isLongImage) Alignment.TopCenter else Alignment.Center,
                        contentScale = if (isLongImage) ContentScale.FillWidth else ContentScale.Fit,
                        onSuccess = { state ->
                            isOriginalLoaded = true
                            loadFailed = false
                            onOriginalLoaded()
                            val intrinsic = state.painter.intrinsicSize
                            if (intrinsic.isSpecified && intrinsic.width > 0f && intrinsic.height > 0f) {
                                naturalWidth = intrinsic.width
                                naturalHeight = intrinsic.height
                            }
                        },
                        onError = {
                            loadFailed = true
                        },
                        modifier = imageModifier,
                    )
                }
            }

            if (liveState != null) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null, false) as PlayerView).apply {
                            player = liveState.exoPlayer
                            useController = false
                            controllerAutoShow = false
                            setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                            setBackgroundColor(AndroidColor.TRANSPARENT)
                            setKeepContentOnPlayerReset(false)
                            isClickable = false
                            isLongClickable = false
                            isFocusable = false
                            setOnTouchListener { _, _ -> false }
                        }
                    },
                    update = { playerView ->
                        if (playerView.player !== liveState.exoPlayer) {
                            playerView.player = liveState.exoPlayer
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = liveSurfaceAlpha
                            transformOrigin = TransformOrigin.Center
                            scaleX = scaleAnim.value
                            scaleY = scaleAnim.value
                            translationX = offsetXAnim.value
                            translationY = offsetYAnim.value
                        },
                )
            }
        }

        if (liveState != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, bottom = 24.dp)
                    .graphicsLayer { alpha = overlayAlpha },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.56f),
                    shape = RoundedCornerShape(20.dp),
                    onClick = {
                        when {
                            liveState.liveFailed -> liveState.retry()
                            liveState.isPlaying -> liveState.pause()
                            liveState.isBuffering -> Unit
                            isZoomed -> {
                                flingJob?.cancel()
                                flingJob = null
                                zoomAnimJob?.cancel()
                                playRequestedAfterUnzoom = true
                                zoomAnimJob = scope.launch {
                                    offsetYAnim.updateBounds(lowerBound = null, upperBound = null)
                                    coroutineScope {
                                        launch {
                                            scaleAnim.animateTo(
                                                1f,
                                                tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                            )
                                        }
                                        launch {
                                            offsetXAnim.animateTo(
                                                0f,
                                                tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                            )
                                        }
                                        launch {
                                            offsetYAnim.animateTo(
                                                0f,
                                                tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                            )
                                        }
                                    }
                                }
                            }
                            else -> liveState.replay()
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when {
                            liveState.isBuffering -> {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "实况加载中",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                )
                            }
                            liveState.liveFailed -> {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "实况重试",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                )
                            }
                            liveState.isPlaying -> {
                                Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "实况播放中",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "播放实况",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.56f),
                    shape = CircleShape,
                    onClick = onToggleLiveMuted,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isLiveMuted) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = if (isLiveMuted) "取消静音" else "静音",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        val isDemo = originalUrl.startsWith("demo://")
        val isLoadingInitial = !isDemo && !isOriginalRequested && !isPreviewLoaded && !loadFailed
        val isLoadingOriginal = !isDemo && isOriginalRequested && !isOriginalLoaded && !loadFailed
        var showInitialSpinner by remember(image.picId, originalUrl) { mutableStateOf(false) }

        LaunchedEffect(isLoadingInitial) {
            if (isLoadingInitial) {
                delay(120L)
                showInitialSpinner = true
            } else {
                showInitialSpinner = false
            }
        }

        if (showInitialSpinner) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.56f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        if (isLoadingOriginal) {
            val pillShape = RoundedCornerShape(24.dp)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp)
                    .shadow(elevation = 4.dp, shape = pillShape)
                    .background(Color.Black.copy(alpha = 0.72f), pillShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "正在加载原图...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
        }

        if (loadFailed) {
            val retryShape = RoundedCornerShape(24.dp)
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .shadow(elevation = 4.dp, shape = retryShape)
                    .background(Color.Black.copy(alpha = 0.74f), retryShape)
                    .clickable {
                        loadFailed = false
                        retryNonce++
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isOriginalRequested) "原图加载失败，点击重试" else "图片加载失败，点击重试",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
        }
    }
}
