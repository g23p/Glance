package com.weibotest.app.core.ui.components

import android.content.Context
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.toBitmap
import com.weibotest.app.core.model.RichTextParser
import com.weibotest.app.core.model.WeiboArticleCard
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.model.WeiboVideo
import com.weibotest.app.core.model.WeiboVote
import java.util.Locale

private val CardCorner16 = RoundedCornerShape(16.dp)
private val CardCorner12 = RoundedCornerShape(12.dp)
private val CardCorner8 = RoundedCornerShape(8.dp)
private val CardCorner6 = RoundedCornerShape(6.dp)
private val CardCorner3 = RoundedCornerShape(3.dp)

internal fun resolveCachedAvatarBitmap(context: Context, user: WeiboUser): ImageBitmap? {
    val memCache = SingletonImageLoader.get(context).memoryCache ?: return null
    val candidateKeys = buildList {
        if (user.id.isNotBlank()) add("avatar_${user.id}")
        if (user.avatarUrl.isNotBlank()) add(user.avatarUrl)
    }
    for (key in candidateKeys) {
        val entry = memCache[MemoryCache.Key(key)]
            ?: memCache.keys.firstOrNull { it.key == key }?.let { memCache[it] }
            ?: continue
        val img = entry.image
        if (img is BitmapImage) {
            return img.bitmap.asImageBitmap()
        }
        val converted = runCatching { img.toBitmap().asImageBitmap() }.getOrNull()
        if (converted != null) return converted
    }
    return null
}

@Composable
fun WeiboAvatar(
    user: WeiboUser,
    sizeDp: Int = 40,
    onClick: (() -> Unit)? = null,
    sharedAvatarKey: String? = null,
    modifier: Modifier = Modifier,
) {
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val navEntryId = LocalNavEntryId.current
    val isHiddenForFlight by remember(boundsRegistry, sharedAvatarKey) {
        derivedStateOf { boundsRegistry?.isAvatarHidden(sharedAvatarKey) == true }
    }
    val boundsMod = if (!sharedAvatarKey.isNullOrBlank()) {
        Modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    boundsRegistry?.registerAvatarBounds(
                        key = sharedAvatarKey,
                        entryId = navEntryId,
                        rect = coords.boundsInWindow(),
                    )
                }
            }
            .graphicsLayer {
                alpha = if (isHiddenForFlight) 0f else 1f
            }
    } else {
        Modifier
    }
    val avatarBoxModifier = modifier
        .size(sizeDp.dp)
        .then(boundsMod)
        .clip(CircleShape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Box(
        modifier = avatarBoxModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (user.avatarUrl.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = user.screenName.take(1).ifBlank { "微" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        } else {
            val context = LocalContext.current
            val cachedBitmap = remember(user.id, user.avatarUrl, context) {
                resolveCachedAvatarBitmap(context, user)
            }
            if (cachedBitmap != null) {
                Image(
                    bitmap = cachedBitmap,
                    contentDescription = user.screenName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            WeiboNetworkImage(
                url = user.avatarUrl,
                contentDescription = user.screenName,
                targetSizePx = 256,
                memoryCacheKey = user.id.takeIf { it.isNotBlank() }?.let { "avatar_$it" },
                diskCacheKey = stableSinaDiskCacheKey(user.avatarUrl),
                placeholderColor = if (cachedBitmap != null) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun WeiboPostCard(
    post: WeiboPost,
    onPostClick: (WeiboPost) -> Unit,
    onAuthorClick: (WeiboUser) -> Unit,
    onImageClick: (List<WeiboImage>, Int) -> Unit,
    onVideoClick: (WeiboPost, WeiboVideo) -> Unit,
    onArticleClick: (WeiboArticleCard) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onExpandLongText: ((WeiboPost) -> Unit)? = null,
    showDivider: Boolean = true,
    isDetailMode: Boolean = false,
    onMoreClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = LocalNavAnimatedVisibilityScope.current
    val navEntryId = LocalNavEntryId.current
    val authorAvatarKey = post.author.id.takeIf { it.isNotBlank() }?.let { uid ->
        avatarSharedBoundsKey(
            scopeTag = navEntryId.ifBlank { if (isDetailMode) "pd" else "pl" },
            ownerId = "p_${post.id}",
            uid = uid,
        )
    }
    val openAuthorWithAvatar = {
        boundsRegistry?.activeSharedPostKey = null
        boundsRegistry?.activeSharedArticleKey = null
        boundsRegistry?.activeSharedCommentKey = null
        boundsRegistry?.activeSharedAvatarKey = authorAvatarKey
        onAuthorClick(post.author)
    }
    val postSharedKey = postSharedBoundsKey(
        ownerPostId = post.id,
        targetPostId = post.id,
        isDetailMode = isDetailMode,
        isRetweeted = false,
    )
    val isActiveSharedCard by remember(boundsRegistry, sharedScope, animScope, isDetailMode, postSharedKey) {
        derivedStateOf {
            !isDetailMode &&
                sharedScope != null &&
                animScope != null &&
                boundsRegistry?.activeSharedPostKey == postSharedKey
        }
    }
    val sharedModifier = if (isActiveSharedCard) {
        val exitHandOffMod = rememberExitBackHandOffModifier(postSharedKey, boundsRegistry)
        with(sharedScope!!) {
            val sharedContentState = rememberSharedContentState(key = postSharedKey)
            RegisterSourceSharedContentState(
                sharedKey = postSharedKey,
                sharedContentState = sharedContentState,
                boundsRegistry = boundsRegistry,
            )
            Modifier
                .sharedBounds(
                    sharedContentState = sharedContentState,
                    animatedVisibilityScope = animScope!!,
                    enter = SharedContainerEnterTransition,
                    exit = SharedContainerExitTransition,
                    boundsTransform = PostContainerBoundsTransform,
                    resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(
                        contentScale = ContentScale.FillWidth,
                        alignment = Alignment.TopCenter,
                    ),
                    clipInOverlayDuringTransition = OverlayClip(CardCorner16),
                )
                .then(exitHandOffMod)
                .background(MaterialTheme.colorScheme.surface)
        }
    } else {
        Modifier
    }
    val exitTopInsetMod = if (isActiveSharedCard) {
        rememberExitTopInsetModifier(postSharedKey, boundsRegistry)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(sharedModifier)
            .clickable(enabled = !isDetailMode) {
                boundsRegistry?.activeSharedArticleKey = null
                boundsRegistry?.activeSharedCommentKey = null
                boundsRegistry?.activeSharedAvatarKey = null
                boundsRegistry?.activeSharedPostKey = postSharedKey
                onPostClick(post)
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(exitTopInsetMod)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
        // Author header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeiboAvatar(
                user = post.author,
                sizeDp = 42,
                onClick = openAuthorWithAvatar,
                sharedAvatarKey = authorAvatarKey,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = post.author.screenName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = openAuthorWithAvatar),
                    )
                    if (post.author.verified) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "已认证",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                val baseMetaText = post.metaLine.ifBlank {
                    buildList {
                        if (post.createdAtDisplay.isNotBlank()) add(post.createdAtDisplay)
                        if (post.regionName.isNotBlank()) add("IP属地 ${post.regionName}")
                        if (post.source.isNotBlank()) add(post.source)
                    }.joinToString(" · ")
                }
                val metaText = if (isDetailMode && onMoreClick != null && post.editCount > 0) {
                    if (baseMetaText.isNotBlank()) "$baseMetaText · 已编辑" else "已编辑"
                } else {
                    baseMetaText
                }
                if (metaText.isNotBlank()) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isDetailMode && onMoreClick != null) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier
                        .size(42.dp)
                        .offset(x = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "更多选项",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (post.editCount > 0) {
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.secondaryContainer, CardCorner8)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "已编辑",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        // Body text (long-press copy enabled only in detail mode)
        val hasBodyText = post.segments.isNotEmpty() ||
            (post.isLongText && !post.isLongTextLoaded && onExpandLongText != null)
        if (hasBodyText) {
            Spacer(modifier = Modifier.height(10.dp))
            if (isDetailMode) {
                SelectionContainer {
                    WeiboRichText(
                        segments = post.segments,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = Int.MAX_VALUE,
                        showExpandLongText = post.isLongText && !post.isLongTextLoaded && onExpandLongText != null,
                        onExpandLongText = if (onExpandLongText != null) {
                            { onExpandLongText(post) }
                        } else {
                            null
                        },
                        onMentionClick = onMentionClick,
                        onTopicClick = onTopicClick,
                        onLinkClick = onLinkClick,
                    )
                }
            } else {
                WeiboRichText(
                    segments = post.segments,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 10,
                    showExpandLongText = post.isLongText && !post.isLongTextLoaded && onExpandLongText != null,
                    onExpandLongText = if (onExpandLongText != null) {
                        { onExpandLongText(post) }
                    } else {
                        null
                    },
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                    onLinkClick = onLinkClick,
                )
            }
        }

        // Images (feed caps at 9 with "+N" badge; detail displays all images)
        if (post.images.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            MediaGrid(
                images = post.images,
                maxVisibleCount = if (isDetailMode) Int.MAX_VALUE else 9,
                boundsScope = "${navEntryId.ifBlank { if (isDetailMode) "d" else "l" }}_m_${post.id}",
                onImageClick = { idx -> onImageClick(post.images, idx) },
            )
        }

        // Video card(s)
        val postVideos = post.allVideos
        if (postVideos.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            VideoMediaSection(
                videos = postVideos,
                onVideoClick = { video -> onVideoClick(post, video) },
            )
        }

        // Vote card
        if (post.vote != null) {
            Spacer(modifier = Modifier.height(10.dp))
            VoteCard(
                vote = post.vote,
                onOpenVotePage = onLinkClick,
            )
        }

        // Article card
        if (post.article != null) {
            Spacer(modifier = Modifier.height(10.dp))
            ArticlePreviewCard(
                article = post.article,
                sharedKey = articleSharedBoundsKey(
                    ownerPostId = post.id,
                    isDetailMode = isDetailMode,
                    isRetweeted = false,
                    articleId = post.article.articleId,
                ),
                onClick = { onArticleClick(post.article) },
            )
        }

        // Retweeted post box
        if (post.retweetedPost != null) {
            Spacer(modifier = Modifier.height(10.dp))
            RetweetedPostBox(
                ownerPostId = post.id,
                retweeted = post.retweetedPost,
                isDetailMode = isDetailMode,
                onClick = onPostClick,
                onAuthorClick = onAuthorClick,
                onImageClick = onImageClick,
                onVideoClick = onVideoClick,
                onArticleClick = onArticleClick,
                onMentionClick = onMentionClick,
                onTopicClick = onTopicClick,
                onLinkClick = onLinkClick,
            )
        }

        // Metrics row (read-only in V1)
        if (!isDetailMode) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PostMetricBadge(
                    icon = Icons.Outlined.Repeat,
                    label = post.repostsText,
                )
                PostMetricBadge(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = post.commentsText,
                )
                PostMetricBadge(
                    icon = Icons.Outlined.ThumbUp,
                    label = post.attitudesText,
                )
            }
        }
        }
    }

    if (showDivider) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        )
    }
}

@Composable
private fun PostMetricBadge(
    icon: ImageVector,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun RetweetedPostBox(
    ownerPostId: String,
    retweeted: WeiboPost,
    isDetailMode: Boolean,
    onClick: (WeiboPost) -> Unit,
    onAuthorClick: (WeiboUser) -> Unit,
    onImageClick: (List<WeiboImage>, Int) -> Unit,
    onVideoClick: (WeiboPost, WeiboVideo) -> Unit,
    onArticleClick: (WeiboArticleCard) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
) {
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = LocalNavAnimatedVisibilityScope.current
    val navEntryId = LocalNavEntryId.current
    val retweetSharedKey = postSharedBoundsKey(
        ownerPostId = ownerPostId,
        targetPostId = retweeted.id,
        isDetailMode = isDetailMode,
        isRetweeted = true,
    )
    val isActiveRetweetShared by remember(boundsRegistry, sharedScope, animScope, retweetSharedKey) {
        derivedStateOf {
            sharedScope != null &&
                animScope != null &&
                boundsRegistry?.activeSharedPostKey == retweetSharedKey
        }
    }
    val sharedModifier = if (isActiveRetweetShared) {
        val exitHandOffMod = rememberExitBackHandOffModifier(retweetSharedKey, boundsRegistry)
        with(sharedScope!!) {
            val sharedContentState = rememberSharedContentState(key = retweetSharedKey)
            RegisterSourceSharedContentState(
                sharedKey = retweetSharedKey,
                sharedContentState = sharedContentState,
                boundsRegistry = boundsRegistry,
            )
            Modifier
                .sharedBounds(
                    sharedContentState = sharedContentState,
                    animatedVisibilityScope = animScope!!,
                    enter = SharedContainerEnterTransition,
                    exit = SharedContainerExitTransition,
                    boundsTransform = PostContainerBoundsTransform,
                    resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(
                        contentScale = ContentScale.FillWidth,
                        alignment = Alignment.TopCenter,
                    ),
                    clipInOverlayDuringTransition = OverlayClip(CardCorner16),
                )
                .then(exitHandOffMod)
        }
    } else {
        Modifier
    }
    val exitTopInsetMod = if (isActiveRetweetShared) {
        rememberExitTopInsetModifier(retweetSharedKey, boundsRegistry)
    } else {
        Modifier
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = CardCorner16,
        modifier = Modifier
            .fillMaxWidth()
            .then(sharedModifier)
            .clickable {
                boundsRegistry?.activeSharedArticleKey = null
                boundsRegistry?.activeSharedCommentKey = null
                boundsRegistry?.activeSharedAvatarKey = null
                boundsRegistry?.activeSharedPostKey = retweetSharedKey
                onClick(retweeted)
            },
    ) {
        Column(
            modifier = Modifier
                .then(exitTopInsetMod)
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "转发自 @${retweeted.author.screenName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable {
                            boundsRegistry?.activeSharedAvatarKey = null
                            onAuthorClick(retweeted.author)
                        },
                    )
                    if (retweeted.createdAtDisplay.isNotBlank()) {
                        Text(
                            text = "· ${retweeted.createdAtDisplay}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                val retweetedVideos = retweeted.allVideos
                if (retweetedVideos.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, CardCorner6)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (retweetedVideos.size > 1) "${retweetedVideos.size}个原视频" else "原视频",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (isDetailMode) {
                SelectionContainer {
                    WeiboRichText(
                        segments = retweeted.segments,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = Int.MAX_VALUE,
                        onMentionClick = onMentionClick,
                        onTopicClick = onTopicClick,
                        onLinkClick = onLinkClick,
                    )
                }
            } else {
                WeiboRichText(
                    segments = retweeted.segments,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 6,
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                    onLinkClick = onLinkClick,
                )
            }
            if (retweeted.images.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                MediaGrid(
                    images = retweeted.images,
                    maxVisibleCount = if (isDetailMode) Int.MAX_VALUE else 9,
                    boundsScope = "${navEntryId.ifBlank { if (isDetailMode) "d" else "l" }}_rt_${ownerPostId}_${retweeted.id}",
                    onImageClick = { idx -> onImageClick(retweeted.images, idx) },
                )
            }
            val retweetedVideos = retweeted.allVideos
            if (retweetedVideos.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                VideoMediaSection(
                    videos = retweetedVideos,
                    onVideoClick = { video -> onVideoClick(retweeted, video) },
                )
            }
            if (retweeted.vote != null) {
                Spacer(modifier = Modifier.height(8.dp))
                VoteCard(
                    vote = retweeted.vote,
                    onOpenVotePage = onLinkClick,
                )
            }
            if (retweeted.article != null) {
                Spacer(modifier = Modifier.height(8.dp))
                ArticlePreviewCard(
                    article = retweeted.article,
                    sharedKey = articleSharedBoundsKey(
                        ownerPostId = ownerPostId,
                        isDetailMode = isDetailMode,
                        isRetweeted = true,
                        articleId = retweeted.article.articleId,
                    ),
                    onClick = { onArticleClick(retweeted.article) },
                )
            }
        }
    }
}

@Composable
internal fun VideoMediaSection(
    videos: List<WeiboVideo>,
    onVideoClick: (WeiboVideo) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (videos.isEmpty()) return
    if (videos.size == 1) {
        val single = videos.first()
        VideoPreviewCard(
            video = single,
            onClick = { onVideoClick(single) },
            modifier = modifier,
        )
        return
    }

    val columns = if (videos.size == 2 || videos.size == 4) 2 else 3
    val tileAspect = if (videos.size == 2 && videos.none { it.isVertical }) 4f / 3f else 1f
    val rows = videos.chunked(columns)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEach { rowVideos ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowVideos.forEach { video ->
                    VideoGridTile(
                        video = video,
                        onClick = { onVideoClick(video) },
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(tileAspect)
                            .clip(CardCorner12),
                    )
                }
                repeat(columns - rowVideos.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoGridTile(
    video: WeiboVideo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val mediaClient = LocalMediaOkHttpClient.current
    val onRequestSave = LocalOnRequestMediaSave.current
    val canSave = mediaClient != null &&
        onRequestSave != null &&
        video.playUrl.isNotBlank() &&
        !video.playUrl.startsWith("demo://")

    Box(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = if (canSave) {
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRequestSave?.invoke(MediaSaveRequest.Video(video))
                }
            } else {
                null
            },
        ),
    ) {
        if (video.coverUrl.isNotBlank()) {
            WeiboNetworkImage(
                url = video.coverUrl,
                contentDescription = video.title,
                targetSizePx = MEDIA_GRID_TILE_TARGET_PX,
                memoryCacheKey = videoCoverMemoryKey(video.coverUrl),
                diskCacheKey = stableSinaDiskCacheKey(video.coverUrl),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            DemoMediaArtwork(seed = "demo://video/${video.title}", modifier = Modifier.fillMaxSize())
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.22f)),
        )

        Box(
            modifier = Modifier
                .size(40.dp)
                .align(Alignment.Center)
                .background(Color.Black.copy(alpha = 0.62f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "播放视频",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }

        val badgeLabel = if (video.durationSeconds > 0) {
            val mins = video.durationSeconds / 60
            val secs = video.durationSeconds % 60
            String.format(Locale.US, "%02d:%02d", mins, secs)
        } else {
            "视频"
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .background(Color.Black.copy(alpha = 0.68f), CardCorner6)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoPreviewCard(
    video: WeiboVideo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val mediaClient = LocalMediaOkHttpClient.current
    val onRequestSave = LocalOnRequestMediaSave.current
    val canSave = mediaClient != null &&
        onRequestSave != null &&
        video.playUrl.isNotBlank() &&
        !video.playUrl.startsWith("demo://")

    val aspect = if (video.isVertical) 0.78f else 16f / 9f
    Box(
        modifier = modifier
            .fillMaxWidth(if (video.isVertical) 0.65f else 1f)
            .aspectRatio(aspect)
            .clip(CardCorner16)
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (canSave) {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRequestSave?.invoke(MediaSaveRequest.Video(video))
                    }
                } else {
                    null
                },
            ),
    ) {
        if (video.coverUrl.isNotBlank()) {
            WeiboNetworkImage(
                url = video.coverUrl,
                contentDescription = video.title,
                targetSizePx = MEDIA_GRID_SINGLE_TARGET_PX,
                memoryCacheKey = videoCoverMemoryKey(video.coverUrl),
                diskCacheKey = stableSinaDiskCacheKey(video.coverUrl),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            DemoMediaArtwork(seed = "demo://video/${video.title}", modifier = Modifier.fillMaxSize())
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.22f)),
        )

        Box(
            modifier = Modifier
                .size(52.dp)
                .align(Alignment.Center)
                .background(Color.Black.copy(alpha = 0.62f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "播放视频",
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (video.title.isNotBlank()) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            if (video.durationSeconds > 0) {
                val mins = video.durationSeconds / 60
                val secs = video.durationSeconds % 60
                Box(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.68f), CardCorner6)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = String.format("%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
internal fun VoteCard(
    vote: WeiboVote,
    onOpenVotePage: (String) -> Unit = {},
) {
    val canOpenPage = vote.pageUrl.isNotBlank()
    val sumVotes = vote.options.sumOf { it.votes }
    val participantCount = maxOf(vote.totalParticipants, sumVotes)
    val participantsLabel = vote.participantsText.ifBlank {
        if (participantCount > 0) "共 ${RichTextParser.formatCompactCount(participantCount)} 人参与" else ""
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = CardCorner16,
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardCorner16)
            .then(
                if (canOpenPage) {
                    Modifier.clickable { onOpenVotePage(vote.pageUrl) }
                } else {
                    Modifier
                },
            ),
    ) {
        if (vote.options.isEmpty()) {
            val subtitle = buildList {
                if (participantsLabel.isNotBlank()) add(participantsLabel)
                if (vote.endTimeText.isNotBlank()) add(vote.endTimeText)
            }.joinToString(" · ").ifBlank {
                if (canOpenPage) "点击前往原投票页查看或参与" else "微博投票"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CardCorner12)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Poll,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vote.title.ifBlank { "微博投票" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (canOpenPage) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "查看原投票",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            return@Surface
        }

        val hasVoteRatios = vote.options.any { it.ratio >= 0f }
        val hasVoteCounts = sumVotes > 0 || hasVoteRatios
        val denom = sumVotes.coerceAtLeast(1)
        val statusTag = when {
            vote.isEnded -> "已结束"
            vote.hasVoted -> "已投票"
            vote.choiceCount > 1 -> "多选"
            else -> ""
        }
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Poll,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = vote.title.ifBlank { "微博投票" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (statusTag.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, CardCorner6)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = statusTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            vote.options.forEach { option ->
                if (hasVoteCounts) {
                    val ratio = if (sumVotes > 0) {
                        option.votes.toFloat() / denom.toFloat()
                    } else {
                        option.ratio.coerceIn(0f, 1f)
                    }
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (option.voted) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (option.voted) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "已选",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${(ratio * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { ratio.coerceIn(0f, 1f) },
                            color = if (option.voted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CardCorner3),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(CardCorner8)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = option.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (option.voted) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (option.voted) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "已选",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            val footerMeta = buildList {
                if (participantsLabel.isNotBlank()) add(participantsLabel)
                if (vote.endTimeText.isNotBlank()) add(vote.endTimeText)
                if (!canOpenPage) add("只读展示")
            }.joinToString(" · ")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = footerMeta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (canOpenPage) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "原投票页",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ArticlePreviewCard(
    article: WeiboArticleCard,
    sharedKey: String,
    onClick: () -> Unit,
) {
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = LocalNavAnimatedVisibilityScope.current
    val isActiveSharedArticle by remember(boundsRegistry, sharedScope, animScope, sharedKey) {
        derivedStateOf {
            sharedScope != null &&
                animScope != null &&
                boundsRegistry?.activeSharedArticleKey == sharedKey
        }
    }
    val sharedModifier = if (isActiveSharedArticle) {
        val exitHandOffMod = rememberExitBackHandOffModifier(sharedKey, boundsRegistry)
        with(sharedScope!!) {
            val sharedContentState = rememberSharedContentState(key = sharedKey)
            RegisterSourceSharedContentState(
                sharedKey = sharedKey,
                sharedContentState = sharedContentState,
                boundsRegistry = boundsRegistry,
            )
            Modifier
                .sharedBounds(
                    sharedContentState = sharedContentState,
                    animatedVisibilityScope = animScope!!,
                    enter = SharedContainerEnterTransition,
                    exit = SharedContainerExitTransition,
                    boundsTransform = PostContainerBoundsTransform,
                    resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(
                        contentScale = ContentScale.FillWidth,
                        alignment = Alignment.TopCenter,
                    ),
                    clipInOverlayDuringTransition = OverlayClip(CardCorner16),
                )
                .then(exitHandOffMod)
        }
    } else {
        Modifier
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = CardCorner16,
        modifier = Modifier
            .fillMaxWidth()
            .then(sharedModifier)
            .clickable {
                boundsRegistry?.activeSharedPostKey = null
                boundsRegistry?.activeSharedCommentKey = null
                boundsRegistry?.activeSharedAvatarKey = null
                boundsRegistry?.activeSharedArticleKey = sharedKey
                onClick()
            },
    ) {
        Box(
            modifier = Modifier.padding(12.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
            if (article.coverUrl.isNotBlank()) {
                WeiboNetworkImage(
                    url = article.coverUrl,
                    contentDescription = article.title,
                    targetSizePx = 192,
                    diskCacheKey = stableSinaDiskCacheKey(article.coverUrl),
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CardCorner12),
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Article,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "头条文章",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (article.summary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = article.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        }
    }
}
