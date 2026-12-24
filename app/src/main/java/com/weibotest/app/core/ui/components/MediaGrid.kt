package com.weibotest.app.core.ui.components

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.Extras
import coil3.compose.AsyncImage
import coil3.gif.repeatCount
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.weibotest.app.core.data.MediaSaver
import com.weibotest.app.core.model.DtoMappers
import com.weibotest.app.core.model.MediaKind
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboVideo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlin.math.roundToInt

val LocalMediaOkHttpClient = staticCompositionLocalOf<OkHttpClient?> { null }
val LocalOnRequestMediaSave = staticCompositionLocalOf<((MediaSaveRequest) -> Unit)?> { null }

@Immutable
sealed interface MediaSaveRequest {
    data class Image(val image: WeiboImage) : MediaSaveRequest
    data class Video(val video: WeiboVideo) : MediaSaveRequest
}

private val GridSingleShape = RoundedCornerShape(14.dp)
private val GridTileShape = RoundedCornerShape(12.dp)
private val GridBadgeShape = RoundedCornerShape(6.dp)

private val RetryExtraKey = Extras.Key(default = 0)
private val sinaShardRegex = Regex("""https?://(tva|tvax|wx|ww|ws)\d*\.sinaimg\.cn/""", RegexOption.IGNORE_CASE)

fun stableSinaDiskCacheKey(url: String): String {
    if (url.isBlank()) return ""
    return if (url.contains("sinaimg.cn", ignoreCase = true)) {
        url.substringBefore('?').replace(sinaShardRegex, "https://sinaimg.cn/")
    } else {
        url
    }
}

@Composable
fun WeiboNetworkImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    animateGif: Boolean = false,
    targetSizePx: Int? = null,
    fallbackUrl: String? = null,
    memoryCacheKey: String? = null,
    diskCacheKey: String? = null,
) {
    if (url.startsWith("demo://")) {
        DemoMediaArtwork(seed = url, modifier = modifier)
    } else {
        val context = LocalContext.current
        var retryAttempt by remember(url, fallbackUrl) { mutableIntStateOf(0) }
        var failedAttempt by remember(url, fallbackUrl) { mutableIntStateOf(-1) }

        val activeUrl = if (retryAttempt >= 2 && !fallbackUrl.isNullOrBlank()) fallbackUrl else url
        val resolvedDiskKey = diskCacheKey ?: stableSinaDiskCacheKey(activeUrl)

        if (failedAttempt >= 0 && failedAttempt == retryAttempt && retryAttempt < 2) {
            LaunchedEffect(failedAttempt, url, fallbackUrl) {
                delay(if (retryAttempt == 0) 400L else 1200L)
                retryAttempt += 1
            }
        }

        val request = remember(
            activeUrl,
            animateGif,
            targetSizePx,
            memoryCacheKey,
            resolvedDiskKey,
            retryAttempt,
            context,
        ) {
            ImageRequest.Builder(context)
                .data(activeUrl)
                .crossfade(false)
                .apply {
                    if (targetSizePx != null) {
                        size(targetSizePx, targetSizePx)
                    }
                    if (!animateGif) {
                        repeatCount(0)
                    }
                    if (!memoryCacheKey.isNullOrBlank()) {
                        memoryCacheKey(memoryCacheKey)
                        placeholderMemoryCacheKey(memoryCacheKey)
                    }
                    if (resolvedDiskKey.isNotBlank()) {
                        diskCacheKey(resolvedDiskKey)
                    }
                    if (retryAttempt > 0) {
                        extras[RetryExtraKey] = retryAttempt
                    }
                }
                .build()
        }
        val baseModifier = if (placeholderColor != Color.Transparent) {
            modifier.background(placeholderColor)
        } else {
            modifier
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            onError = {
                if (retryAttempt < 2) {
                    failedAttempt = retryAttempt
                }
            },
            modifier = baseModifier,
        )
    }
}

@Composable
fun DemoMediaArtwork(
    seed: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val hash = seed.hashCode()
    val palette = when (Math.abs(hash) % 4) {
        0 -> listOf(scheme.primaryContainer, scheme.tertiaryContainer)
        1 -> listOf(scheme.secondaryContainer, scheme.primaryContainer)
        2 -> listOf(scheme.tertiaryContainer, scheme.secondaryContainer)
        else -> listOf(scheme.primary.copy(alpha = 0.28f), scheme.tertiary.copy(alpha = 0.25f))
    }

    Box(
        modifier = modifier.background(
            Brush.linearGradient(colors = palette),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(scheme.surface.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (seed.contains("palette")) Icons.Rounded.AutoAwesome else Icons.Rounded.Photo,
                contentDescription = null,
                tint = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

internal const val MEDIA_GRID_SINGLE_TARGET_PX = 720
internal const val MEDIA_GRID_TILE_TARGET_PX = 384

@Composable
fun MediaGrid(
    images: List<WeiboImage>,
    onImageClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    maxVisibleCount: Int = 9,
    boundsScope: String = "",
) {
    if (images.isEmpty()) return

    if (images.size == 1) {
        val img = images.first()
        val ratio = if (img.width > 0 && img.height > 0) {
            (img.width.toFloat() / img.height.toFloat()).coerceIn(0.58f, 1.85f)
        } else {
            1.33f
        }
        MediaGridTile(
            image = img,
            onClick = { onImageClick(0) },
            extraCount = 0,
            targetSizePx = MEDIA_GRID_SINGLE_TARGET_PX,
            boundsScope = boundsScope,
            modifier = modifier
                .layout { measurable, constraints ->
                    val maxWidthCapPx = 250.dp.roundToPx()
                    val availableW = if (constraints.hasBoundedWidth) {
                        constraints.maxWidth.coerceAtLeast(1)
                    } else {
                        maxWidthCapPx
                    }
                    val maxW = minOf((availableW * 0.67f).roundToInt(), maxWidthCapPx)
                        .coerceIn(1, availableW)
                    val maxH = 210.dp.roundToPx().let { cap ->
                        if (constraints.hasBoundedHeight) minOf(cap, constraints.maxHeight) else cap
                    }.coerceAtLeast(1)
                    val (targetW, targetH) = if (maxW.toFloat() / maxH.toFloat() > ratio) {
                        val h = maxH
                        val w = (h * ratio).roundToInt().coerceIn(1, maxW)
                        w to h
                    } else {
                        val w = maxW
                        val h = (w / ratio).roundToInt().coerceIn(1, maxH)
                        w to h
                    }
                    val placeable = measurable.measure(Constraints.fixed(targetW, targetH))
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .clip(GridSingleShape),
        )
        return
    }

    val visibleImages = if (maxVisibleCount == Int.MAX_VALUE) images else images.take(maxVisibleCount)
    val overflowCount = (images.size - visibleImages.size).coerceAtLeast(0)
    val columnsPerRow = if (visibleImages.size == 2 || visibleImages.size == 4) 2 else 3
    val gridSlots = 3
    val rows = visibleImages.chunked(columnsPerRow)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEachIndexed { rowIdx, rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowItems.forEachIndexed { colIdx, image ->
                    val globalIndex = rowIdx * columnsPerRow + colIdx
                    val isLastVisible = globalIndex == visibleImages.lastIndex
                    MediaGridTile(
                        image = image,
                        onClick = { onImageClick(globalIndex) },
                        extraCount = if (isLastVisible) overflowCount else 0,
                        targetSizePx = MEDIA_GRID_TILE_TARGET_PX,
                        boundsScope = boundsScope,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(GridTileShape),
                    )
                }
                repeat(gridSlots - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridTile(
    image: WeiboImage,
    onClick: () -> Unit,
    extraCount: Int,
    targetSizePx: Int,
    modifier: Modifier = Modifier,
    boundsScope: String = "",
) {
    val haptic = LocalHapticFeedback.current
    val mediaClient = LocalMediaOkHttpClient.current
    val onRequestSave = LocalOnRequestMediaSave.current
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val rawImageKey = remember(image.picId, image.thumbUrl, image.largeUrl) { imageBoundsKey(image) }
    val boundsKey = remember(rawImageKey, boundsScope) { scopedImageBoundsKey(image, boundsScope) }

    DisposableEffect(boundsRegistry, boundsKey) {
        onDispose {
            boundsRegistry?.unregisterImageBounds(boundsKey)
        }
    }

    val primaryUrl = image.thumbUrl.ifBlank { image.largeUrl }
    val memKey = remember(image.picId, rawImageKey, targetSizePx) {
        image.picId.takeIf { it.isNotBlank() }?.let { "img_${it}_$targetSizePx" }
            ?: rawImageKey.takeIf { it.isNotBlank() }?.let { "img_${it}_$targetSizePx" }
    }
    val canSave = mediaClient != null &&
        onRequestSave != null &&
        primaryUrl.isNotBlank() &&
        !primaryUrl.startsWith("demo://")

    Box(
        modifier = modifier
            .graphicsLayer {
                alpha = if (boundsRegistry?.hiddenImageKey == boundsKey) 0f else 1f
            }
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    boundsRegistry?.registerImageBounds(boundsKey, coords.boundsInWindow())
                }
            }
            .combinedClickable(
                onClick = {
                    boundsRegistry?.activeImageBoundsScope = boundsScope
                    onClick()
                },
                onLongClick = if (canSave) {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRequestSave?.invoke(MediaSaveRequest.Image(image))
                    }
                } else {
                    null
                },
            ),
    ) {
        WeiboNetworkImage(
            url = primaryUrl,
            fallbackUrl = image.largeUrl.takeIf { it.isNotBlank() && it != primaryUrl },
            contentDescription = null,
            targetSizePx = targetSizePx,
            memoryCacheKey = memKey,
            diskCacheKey = image.picId.takeIf { it.isNotBlank() }?.let { "img_thumb_$it" },
            modifier = Modifier.fillMaxSize(),
        )

        if (extraCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$extraCount",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        } else {
            val badge = when {
                image.kind == MediaKind.GIF -> "GIF"
                image.kind == MediaKind.LIVE_PHOTO -> "实况"
                image.isTallImage -> "长图"
                else -> null
            }

            if (badge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.62f), GridBadgeShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaSaveSheetHost(
    request: MediaSaveRequest?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaClient = LocalMediaOkHttpClient.current
    if (request == null || mediaClient == null) return

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            when (request) {
                is MediaSaveRequest.Image -> {
                    val image = request.image
                    ListItem(
                        headlineContent = { Text("保存原图到相册") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier.clickable {
                            onDismiss()
                            Toast.makeText(context, "正在保存图片...", Toast.LENGTH_SHORT).show()
                            scope.launch {
                                val res = MediaSaver.saveImageToGallery(
                                    context = context,
                                    okHttpClient = mediaClient,
                                    url = image.largeUrl.ifBlank { image.thumbUrl },
                                    fallbackUrl = image.thumbUrl,
                                    preferredName = image.picId,
                                )
                                val toastMsg = res.getOrElse { err ->
                                    "保存失败：${err.message ?: "请稍后重试"}"
                                }
                                Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    if (image.kind == MediaKind.LIVE_PHOTO && image.liveVideoUrl.isNotBlank()) {
                        ListItem(
                            headlineContent = { Text("保存实况视频到相册") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                )
                            },
                            modifier = Modifier.clickable {
                                onDismiss()
                                Toast.makeText(context, "正在保存实况视频...", Toast.LENGTH_SHORT).show()
                                scope.launch {
                                    val res = MediaSaver.saveVideoToGallery(
                                        context = context,
                                        okHttpClient = mediaClient,
                                        url = DtoMappers.normalizeLivePhotoVideoUrl(image.liveVideoUrl),
                                        preferredName = "${image.picId}_live",
                                        onRefreshUrl = {
                                            DtoMappers.buildLivePhotoPlayProxyUrl(image.liveVideoUrl).orEmpty()
                                        },
                                    )
                                    val toastMsg = res.getOrElse { err ->
                                        "保存失败：${err.message ?: "请稍后重试"}"
                                    }
                                    Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                }

                is MediaSaveRequest.Video -> {
                    val video = request.video
                    ListItem(
                        headlineContent = { Text("保存视频到相册") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier.clickable {
                            onDismiss()
                            Toast.makeText(context, "正在保存视频...", Toast.LENGTH_SHORT).show()
                            scope.launch {
                                val res = MediaSaver.saveVideoToGallery(
                                    context = context,
                                    okHttpClient = mediaClient,
                                    url = video.playUrl,
                                    preferredName = video.title.ifBlank { video.id },
                                )
                                val toastMsg = res.getOrElse { err ->
                                    "保存失败：${err.message ?: "请稍后重试"}"
                                }
                                Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Text("取消")
            }
        }
    }
}
