package com.weibotest.app.feature.detail

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.weibotest.app.core.model.RichTextSegment
import com.weibotest.app.core.model.WeiboArticleCard
import com.weibotest.app.core.model.WeiboComment
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.model.WeiboVideo
import com.weibotest.app.core.ui.components.CONTAINER_TRANSFORM_DURATION_MS
import com.weibotest.app.core.ui.components.ContainerTransformEasing
import com.weibotest.app.core.ui.components.LocalNavAnimatedVisibilityScope
import com.weibotest.app.core.ui.components.LocalNavEntryId
import com.weibotest.app.core.ui.components.LocalSharedTransitionScope
import com.weibotest.app.core.ui.components.LocalTransitionBoundsRegistry
import com.weibotest.app.core.ui.components.MEDIA_GRID_TILE_TARGET_PX
import com.weibotest.app.core.ui.components.MediaGrid
import com.weibotest.app.core.ui.components.PostContainerBoundsTransform
import com.weibotest.app.core.ui.components.RegisterSourceSharedContentState
import com.weibotest.app.core.ui.components.SharedContainerEnterTransition
import com.weibotest.app.core.ui.components.SharedContainerExitTransition
import com.weibotest.app.core.ui.components.StatusBarGradientFade
import com.weibotest.app.core.ui.components.WeiboAvatar
import com.weibotest.app.core.ui.components.WeiboNetworkImage
import com.weibotest.app.core.ui.components.WeiboPostCard
import com.weibotest.app.core.ui.components.WeiboRichText
import com.weibotest.app.core.ui.components.avatarSharedBoundsKey
import com.weibotest.app.core.ui.components.commentSharedBoundsKey
import com.weibotest.app.core.ui.components.computeDetailEnterTranslationY
import com.weibotest.app.core.ui.components.computeDetailExitTranslationY
import com.weibotest.app.core.ui.components.computeVisibleDetailTopInsetFraction
import com.weibotest.app.core.ui.components.imageBoundsKey
import com.weibotest.app.core.ui.components.rememberExitBackHandOffModifier
import com.weibotest.app.core.ui.components.rememberExitTopInsetModifier
import com.weibotest.app.core.ui.components.scopedImageBoundsKey

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    viewModel: DetailViewModel,
    entryId: String = "",
    sharedKey: String? = null,
    animateTopInsetOnEnter: Boolean = false,
    isTopEntry: Boolean = true,
    onPostClick: (WeiboPost) -> Unit,
    onAuthorClick: (WeiboUser) -> Unit,
    onImageClick: (List<WeiboImage>, Int) -> Unit,
    onVideoClick: (WeiboPost, WeiboVideo) -> Unit,
    onArticleClick: (WeiboArticleCard) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onOpenSubComments: (WeiboComment, String, String) -> Unit,
    onOpenEditHistory: (WeiboPost) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val density = LocalDensity.current
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val listState = rememberLazyListState()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val statusBarTopPx = with(density) { statusBarTop.toPx() }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val canShowModalSheets = shouldShowDestinationModalSheet(
        isTopEntry = isTopEntry,
        lifecycleState = lifecycleState,
    )
    var showMoreSheet by remember { mutableStateOf(false) }

    LaunchedEffect(canShowModalSheets) {
        if (!canShowModalSheets) {
            showMoreSheet = false
        }
    }

    var hasCompletedEnter by rememberSaveable(entryId) { mutableStateOf(!animateTopInsetOnEnter) }
    val enterInsetProgress = remember(entryId) { Animatable(if (hasCompletedEnter) 1f else 0f) }

    LaunchedEffect(entryId) {
        if (hasCompletedEnter) {
            viewModel.onEnterTransitionFinished()
        } else {
            try {
                enterInsetProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = CONTAINER_TRANSFORM_DURATION_MS,
                        easing = ContainerTransformEasing,
                    ),
                )
            } finally {
                hasCompletedEnter = true
                viewModel.onEnterTransitionFinished()
            }
        }
    }

    LaunchedEffect(boundsRegistry, listState, statusBarTopPx, entryId) {
        if (boundsRegistry != null) {
            snapshotFlow {
                computeVisibleDetailTopInsetFraction(
                    enterProgress = enterInsetProgress.value,
                    firstVisibleItemIndex = listState.firstVisibleItemIndex,
                    firstVisibleItemScrollOffsetPx = listState.firstVisibleItemScrollOffset,
                    statusBarTopPx = statusBarTopPx,
                )
            }.collect { fraction ->
                boundsRegistry.activeDetailTopInsetFraction = fraction
            }
        }
    }

    val shouldLoadMoreComments by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            state.selectedTab == 0 && total > 0 && last >= total - 3
        }
    }

    LaunchedEffect(shouldLoadMoreComments, state.commentsHasMore) {
        if (shouldLoadMoreComments && state.commentsHasMore) {
            viewModel.loadMoreComments()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.isLoadingPost && state.post == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.errorMessage != null && state.post == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }

                else -> {
                    val post = state.post ?: return@Box
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val exitHandOff = boundsRegistry?.activeExitTopInset
                                val ty = if (exitHandOff != null && !sharedKey.isNullOrBlank() && exitHandOff.sharedKey == sharedKey) {
                                    computeDetailExitTranslationY(
                                        initialFraction = exitHandOff.initialFraction,
                                        currentFraction = exitHandOff.fraction.value,
                                        statusBarTopPx = statusBarTopPx,
                                    )
                                } else {
                                    computeDetailEnterTranslationY(
                                        enterProgress = enterInsetProgress.value,
                                        statusBarTopPx = statusBarTopPx,
                                    )
                                }
                                if (ty != 0f) {
                                    translationY = ty
                                }
                            },
                        contentPadding = PaddingValues(top = statusBarTop, bottom = navBarBottom + 24.dp),
                    ) {
                        item(key = "detail_post") {
                            WeiboPostCard(
                                post = post,
                                onPostClick = onPostClick,
                                onAuthorClick = onAuthorClick,
                                onImageClick = onImageClick,
                                onVideoClick = onVideoClick,
                                onArticleClick = onArticleClick,
                                onMentionClick = onMentionClick,
                                onTopicClick = onTopicClick,
                                onLinkClick = onLinkClick,
                                showDivider = false,
                                isDetailMode = true,
                                onMoreClick = { showMoreSheet = true },
                            )
                        }

                        item(key = "detail_tabs") {
                            Column {
                                PrimaryTabRow(selectedTabIndex = state.selectedTab) {
                                    Tab(
                                        selected = state.selectedTab == 0,
                                        onClick = { viewModel.selectTab(0) },
                                        text = { Text("评论 ${post.commentsCount}") },
                                    )
                                    Tab(
                                        selected = state.selectedTab == 1,
                                        onClick = { viewModel.selectTab(1) },
                                        text = { Text("转发 ${post.repostsCount}") },
                                    )
                                    Tab(
                                        selected = state.selectedTab == 2,
                                        onClick = { viewModel.selectTab(2) },
                                        text = { Text("赞 ${post.attitudesCount}") },
                                    )
                                }

                                if (state.selectedTab == 0) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilterChip(
                                            selected = state.commentFlow == 0,
                                            onClick = { viewModel.switchCommentFlow(0) },
                                            label = { Text("按热度") },
                                        )
                                        FilterChip(
                                            selected = state.commentFlow == 1,
                                            onClick = { viewModel.switchCommentFlow(1) },
                                            label = { Text("按时间") },
                                        )
                                    }
                                }
                            }
                        }

                        when (state.selectedTab) {
                            0 -> {
                                if (state.isLoadingComments && state.comments.isEmpty()) {
                                    item(key = "cmt_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(32.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator()
                                        }
                                    }
                                } else if (state.comments.isEmpty()) {
                                    item(key = "cmt_empty") {
                                        EmptyTabHint("暂无评论")
                                    }
                                } else {
                                    items(state.comments, key = { it.id }) { comment ->
                                        val commentKey = commentSharedBoundsKey(post.id, comment.id)
                                        CommentItemRow(
                                            comment = comment,
                                            postAuthorUid = post.author.id,
                                            onAuthorClick = onAuthorClick,
                                            onMentionClick = onMentionClick,
                                            onTopicClick = onTopicClick,
                                            onLinkClick = onLinkClick,
                                            onOpenSubComments = {
                                                onOpenSubComments(comment, post.author.id, commentKey)
                                            },
                                            onImageTap = onImageClick,
                                            sharedBoundsKey = commentKey,
                                        )
                                    }
                                    if (state.isLoadingComments) {
                                        item(key = "cmt_loading_more") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                CircularProgressIndicator()
                                            }
                                        }
                                    }
                                }
                            }

                            1 -> {
                                if (state.isLoadingReposts) {
                                    item(key = "rep_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(32.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator()
                                        }
                                    }
                                } else if (state.reposts.isEmpty()) {
                                    item(key = "rep_empty") {
                                        EmptyTabHint("暂无转发记录")
                                    }
                                } else {
                                    items(state.reposts, key = { "rep_${it.id}" }) { repost ->
                                        RepostItemRow(
                                            repost = repost,
                                            onPostClick = {
                                                boundsRegistry?.activeSharedPostKey = null
                                                boundsRegistry?.activeSharedArticleKey = null
                                                boundsRegistry?.activeSharedCommentKey = null
                                                boundsRegistry?.activeSharedAvatarKey = null
                                                onPostClick(repost)
                                            },
                                            onAuthorClick = onAuthorClick,
                                            onMentionClick = onMentionClick,
                                            onTopicClick = onTopicClick,
                                            onLinkClick = onLinkClick,
                                        )
                                    }
                                }
                            }

                            2 -> {
                                if (state.isLoadingLikes) {
                                    item(key = "like_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(32.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator()
                                        }
                                    }
                                } else if (state.likes.isEmpty()) {
                                    item(key = "like_empty") {
                                        EmptyTabHint("暂无点赞用户")
                                    }
                                } else {
                                    items(state.likes, key = { "like_${it.id}" }) { user ->
                                        val navEntryId = LocalNavEntryId.current
                                        val likeAvatarKey = user.id.takeIf { it.isNotBlank() }?.let { uid ->
                                            avatarSharedBoundsKey(
                                                scopeTag = navEntryId.ifBlank { entryId.ifBlank { "like" } },
                                                ownerId = "lk_${post.id}_$uid",
                                                uid = uid,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    boundsRegistry?.activeSharedPostKey = null
                                                    boundsRegistry?.activeSharedArticleKey = null
                                                    boundsRegistry?.activeSharedCommentKey = null
                                                    boundsRegistry?.activeSharedAvatarKey = likeAvatarKey
                                                    onAuthorClick(user)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            WeiboAvatar(
                                                user = user,
                                                sizeDp = 40,
                                                sharedAvatarKey = likeAvatarKey,
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = user.screenName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                                if (user.description.isNotBlank()) {
                                                    Text(
                                                        text = user.description,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            StatusBarGradientFade(
                modifier = Modifier.align(Alignment.TopCenter),
                alphaProvider = { enterInsetProgress.value },
            )
        }
    }

    val activePost = state.post
    if (canShowModalSheets && showMoreSheet && activePost != null) {
        DetailPostMoreSheet(
            showEditHistory = activePost.editCount > 0,
            editCount = activePost.editCount,
            onDismiss = { showMoreSheet = false },
            onEditHistory = {
                showMoreSheet = false
                onOpenEditHistory(activePost)
            },
            onShare = {
                showMoreSheet = false
                val shareText = buildWeiboShareText(activePost)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                try {
                    context.startActivity(Intent.createChooser(sendIntent, "分享微博"))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "未找到可用的分享应用", Toast.LENGTH_SHORT).show()
                }
            },
            onCopyLink = {
                showMoreSheet = false
                val url = buildWeiboPostUrl(activePost)
                if (url.isNotBlank()) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("微博链接", url))
                    Toast.makeText(context, "已复制微博链接", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "无法生成微博链接", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

private val CommentCardCorner = RoundedCornerShape(16.dp)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun CommentItemRow(
    comment: WeiboComment,
    onAuthorClick: (WeiboUser) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onOpenSubComments: () -> Unit,
    onImageTap: (List<WeiboImage>, Int) -> Unit,
    isSubLevel: Boolean = false,
    sharedBoundsKey: String? = null,
    postAuthorUid: String = "",
) {
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = LocalNavAnimatedVisibilityScope.current
    val navEntryId = LocalNavEntryId.current
    val isPostAuthor = postAuthorUid.isNotBlank() && comment.author.id == postAuthorUid
    val commentAvatarKey = comment.author.id.takeIf { it.isNotBlank() }?.let { uid ->
        avatarSharedBoundsKey(
            scopeTag = navEntryId.ifBlank { if (isSubLevel) "sc" else "c" },
            ownerId = "c_${comment.id}",
            uid = uid,
        )
    }
    val openCommentAuthor = {
        boundsRegistry?.activeSharedPostKey = null
        boundsRegistry?.activeSharedArticleKey = null
        boundsRegistry?.activeSharedCommentKey = null
        boundsRegistry?.activeSharedAvatarKey = commentAvatarKey
        onAuthorClick(comment.author)
    }
    val isActiveSharedComment by remember(boundsRegistry, sharedScope, animScope, isSubLevel, sharedBoundsKey) {
        derivedStateOf {
            !isSubLevel &&
                !sharedBoundsKey.isNullOrBlank() &&
                sharedScope != null &&
                animScope != null &&
                boundsRegistry?.activeSharedCommentKey == sharedBoundsKey
        }
    }
    val sharedModifier = if (isActiveSharedComment) {
        val exitHandOffMod = rememberExitBackHandOffModifier(sharedBoundsKey!!, boundsRegistry)
        with(sharedScope!!) {
            val sharedContentState = rememberSharedContentState(key = sharedBoundsKey)
            RegisterSourceSharedContentState(
                sharedKey = sharedBoundsKey,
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
                    clipInOverlayDuringTransition = OverlayClip(CommentCardCorner),
                )
                .then(exitHandOffMod)
                .background(MaterialTheme.colorScheme.surface)
        }
    } else {
        Modifier
    }
    val exitTopInsetMod = if (isActiveSharedComment) {
        rememberExitTopInsetModifier(sharedBoundsKey!!, boundsRegistry)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(sharedModifier),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(exitTopInsetMod)
                .padding(
                    start = if (isSubLevel) 56.dp else 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                ),
        ) {
        Row(verticalAlignment = Alignment.Top) {
            WeiboAvatar(
                user = comment.author,
                sizeDp = if (isSubLevel) 30 else 36,
                onClick = openCommentAuthor,
                sharedAvatarKey = commentAvatarKey,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = comment.author.screenName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable(onClick = openCommentAuthor),
                        )
                        if (isPostAuthor) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = "博主",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        if (comment.likedByAuthor) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = "作者赞过",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ThumbUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        if (comment.likeCount > 0) {
                            Text(
                                text = comment.likeCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                WeiboRichText(
                    segments = comment.segments,
                    style = MaterialTheme.typography.bodyMedium,
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                    onLinkClick = onLinkClick,
                )

                val commentImages = comment.allImages
                val commentImageScope = "${navEntryId.ifBlank { if (isSubLevel) "sc" else "c" }}_cmt_${comment.id}"
                if (commentImages.size == 1) {
                    val img = commentImages.first()
                    val primaryUrl = img.thumbUrl.ifBlank { img.largeUrl }
                    val boundsRegistry = LocalTransitionBoundsRegistry.current
                    val rawImageKey = remember(img.picId, img.thumbUrl, img.largeUrl) { imageBoundsKey(img) }
                    val boundsKey = remember(rawImageKey, commentImageScope) {
                        scopedImageBoundsKey(img, commentImageScope)
                    }
                    DisposableEffect(boundsRegistry, boundsKey) {
                        onDispose {
                            boundsRegistry?.unregisterImageBounds(boundsKey)
                        }
                    }
                    val memKey = img.picId.takeIf { it.isNotBlank() }?.let { "img_${it}_$MEDIA_GRID_TILE_TARGET_PX" }
                        ?: rawImageKey.takeIf { it.isNotBlank() }?.let { "img_${it}_$MEDIA_GRID_TILE_TARGET_PX" }
                    Spacer(modifier = Modifier.height(6.dp))
                    WeiboNetworkImage(
                        url = primaryUrl,
                        fallbackUrl = img.largeUrl.takeIf { it.isNotBlank() && it != primaryUrl },
                        contentDescription = null,
                        targetSizePx = MEDIA_GRID_TILE_TARGET_PX,
                        memoryCacheKey = memKey,
                        diskCacheKey = img.picId.takeIf { it.isNotBlank() }?.let { "img_thumb_$it" },
                        modifier = Modifier
                            .size(120.dp)
                            .graphicsLayer {
                                alpha = if (boundsRegistry?.hiddenImageKey == boundsKey) 0f else 1f
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    boundsRegistry?.registerImageBounds(boundsKey, coords.boundsInWindow())
                                }
                            }
                            .clickable {
                                boundsRegistry?.activeImageBoundsScope = commentImageScope
                                onImageTap(commentImages, 0)
                            },
                    )
                } else if (commentImages.size > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    MediaGrid(
                        images = commentImages,
                        maxVisibleCount = 9,
                        boundsScope = commentImageScope,
                        onImageClick = { idx -> onImageTap(commentImages, idx) },
                    )
                }

                val meta = buildList {
                    if (comment.createdAtDisplay.isNotBlank()) add(comment.createdAtDisplay)
                    if (comment.source.isNotBlank()) add(comment.source)
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (!isSubLevel && comment.subComments.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                boundsRegistry?.activeSharedPostKey = null
                                boundsRegistry?.activeSharedArticleKey = null
                                boundsRegistry?.activeSharedAvatarKey = null
                                boundsRegistry?.activeSharedCommentKey = sharedBoundsKey
                                onOpenSubComments()
                            },
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            comment.subComments.take(2).forEach { sub ->
                                val isSubPostAuthor = postAuthorUid.isNotBlank() && sub.author.id == postAuthorUid
                                val body = sub.segments.joinToString("") { seg ->
                                    when (seg) {
                                        is com.weibotest.app.core.model.RichTextSegment.Plain -> seg.text
                                        is com.weibotest.app.core.model.RichTextSegment.Mention -> "@${seg.screenName}"
                                        is com.weibotest.app.core.model.RichTextSegment.Topic -> "#${seg.tag}#"
                                        is com.weibotest.app.core.model.RichTextSegment.Link -> seg.label
                                        is com.weibotest.app.core.model.RichTextSegment.Emoji -> seg.code
                                    }
                                }
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                        ) {
                                            append(sub.author.screenName)
                                        }
                                        if (isSubPostAuthor) {
                                            append(" ")
                                            withStyle(
                                                SpanStyle(
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                            ) {
                                                append("博主")
                                            }
                                        }
                                        append(": ")
                                        append(body)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                )
                            }
                            Text(
                                text = "查看全部回复",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
        }
    }
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    )
}

@Composable
private fun RepostItemRow(
    repost: WeiboPost,
    onPostClick: () -> Unit,
    onAuthorClick: (WeiboUser) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
) {
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val navEntryId = LocalNavEntryId.current
    val repostAvatarKey = repost.author.id.takeIf { it.isNotBlank() }?.let { uid ->
        avatarSharedBoundsKey(
            scopeTag = navEntryId.ifBlank { "rep" },
            ownerId = "r_${repost.id}",
            uid = uid,
        )
    }
    val openRepostAuthor = {
        boundsRegistry?.activeSharedPostKey = null
        boundsRegistry?.activeSharedArticleKey = null
        boundsRegistry?.activeSharedCommentKey = null
        boundsRegistry?.activeSharedAvatarKey = repostAvatarKey
        onAuthorClick(repost.author)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPostClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            WeiboAvatar(
                user = repost.author,
                sizeDp = 36,
                onClick = openRepostAuthor,
                sharedAvatarKey = repostAvatarKey,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = repost.author.screenName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = openRepostAuthor),
                    )
                    if (repost.attitudesCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ThumbUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = repost.attitudesCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                if (repost.segments.isNotEmpty()) {
                    WeiboRichText(
                        segments = repost.segments,
                        style = MaterialTheme.typography.bodyMedium,
                        onMentionClick = onMentionClick,
                        onTopicClick = onTopicClick,
                        onLinkClick = onLinkClick,
                    )
                } else {
                    Text(
                        text = repost.rawText.ifBlank { "转发微博" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                val meta = repost.metaLine.ifBlank {
                    buildList {
                        if (repost.createdAtDisplay.isNotBlank()) add(repost.createdAtDisplay)
                        if (repost.regionName.isNotBlank()) add(repost.regionName)
                        if (repost.source.isNotBlank()) add(repost.source)
                    }.joinToString(" · ")
                }
                if (meta.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    )
}

@Composable
private fun EmptyTabHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailPostMoreSheet(
    showEditHistory: Boolean = false,
    editCount: Int = 0,
    onDismiss: () -> Unit,
    onEditHistory: () -> Unit = {},
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            if (showEditHistory) {
                ListItem(
                    headlineContent = { Text("编辑历史") },
                    supportingContent = if (editCount > 0) {
                        { Text("共编辑 $editCount 次") }
                    } else {
                        null
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                        )
                    },
                    modifier = Modifier.clickable(onClick = onEditHistory),
                )
            }
            ListItem(
                headlineContent = { Text("分享微博") },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                    )
                },
                modifier = Modifier.clickable(onClick = onShare),
            )
            ListItem(
                headlineContent = { Text("复制微博链接") },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                    )
                },
                modifier = Modifier.clickable(onClick = onCopyLink),
            )
        }
    }
}

internal fun buildWeiboPostUrl(post: WeiboPost): String {
    val uid = post.author.id.trim()
    val mblogid = post.mblogid.trim()
    val id = post.id.trim()
    return when {
        uid.isNotBlank() && mblogid.isNotBlank() -> "https://weibo.com/$uid/$mblogid"
        id.isNotBlank() -> "https://weibo.com/detail/$id"
        mblogid.isNotBlank() -> "https://weibo.com/detail/$mblogid"
        else -> ""
    }
}

private val whitespaceCollapseRegex = Regex("""\s+""")

internal fun buildWeiboShareText(post: WeiboPost, maxBodyChars: Int = 120): String {
    val segmentText = post.segments.joinToString("") { segment ->
        when (segment) {
            is RichTextSegment.Plain -> segment.text
            is RichTextSegment.Mention -> "@${segment.screenName}"
            is RichTextSegment.Topic -> "#${segment.tag}#"
            is RichTextSegment.Link -> segment.label
            is RichTextSegment.Emoji -> segment.code
        }
    }
    val rawBody = segmentText.ifBlank { post.rawText }
        .replace(whitespaceCollapseRegex, " ")
        .trim()
    val snippet = if (rawBody.length > maxBodyChars) {
        rawBody.take(maxBodyChars).trimEnd() + "…"
    } else {
        rawBody
    }

    val author = post.author.screenName.trim()
    val headerLine = when {
        author.isNotBlank() && snippet.isNotBlank() -> "@$author：$snippet"
        author.isNotBlank() -> "@$author 的微博"
        else -> snippet
    }
    val url = buildWeiboPostUrl(post)
    return when {
        headerLine.isNotBlank() && url.isNotBlank() -> "$headerLine\n$url"
        headerLine.isNotBlank() -> headerLine
        else -> url
    }
}

internal fun shouldShowDestinationModalSheet(
    isTopEntry: Boolean,
    lifecycleState: Lifecycle.State,
): Boolean = isTopEntry && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
