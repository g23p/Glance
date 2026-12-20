package com.weibotest.app.feature.feed

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.gif.repeatCount
import coil3.request.ImageRequest
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.model.FeedGap
import com.weibotest.app.core.model.WeiboArticleCard
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.model.WeiboVideo
import com.weibotest.app.core.ui.components.FeedChromeScrollController
import com.weibotest.app.core.ui.components.MEDIA_GRID_SINGLE_TARGET_PX
import com.weibotest.app.core.ui.components.MEDIA_GRID_TILE_TARGET_PX
import com.weibotest.app.core.ui.components.StatusBarGradientFade
import com.weibotest.app.core.ui.components.WeiboPostCard
import com.weibotest.app.core.ui.components.stableSinaDiskCacheKey
import com.weibotest.app.core.ui.components.videoCoverMemoryKey
import com.weibotest.app.navigation.HomeTabAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.withContext

@Immutable
private sealed interface FeedRowItem {
    val key: String
    val contentType: String

    data class PostRow(val post: WeiboPost) : FeedRowItem {
        override val key: String get() = post.id
        override val contentType: String get() = post.contentTypeKey
    }

    data class GapRow(val gap: FeedGap) : FeedRowItem {
        override val key: String get() = "gap_${gap.afterPostId}"
        override val contentType: String get() = "feed_gap"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    viewModel: FeedViewModel,
    chromeController: FeedChromeScrollController,
    homeTabEvents: SharedFlow<HomeTabAction>,
    isDemoMode: Boolean,
    bottomBarInset: Dp,
    onPostClick: (WeiboPost) -> Unit,
    onAuthorClick: (WeiboUser) -> Unit,
    onImageClick: (List<WeiboImage>, Int) -> Unit,
    onVideoClick: (WeiboPost, WeiboVideo) -> Unit,
    onArticleClick: (WeiboArticleCard) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onReloginClick: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    var showChannelSheet by remember { mutableStateOf(false) }
    val onExpandLongText = remember(viewModel) {
        { post: WeiboPost -> viewModel.expandLongText(post) }
    }
    val handlePostClick = remember(onPostClick, chromeController, listState) {
        { post: WeiboPost ->
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset >= 8) {
                chromeController.animateHidden()
            }
            onPostClick(post)
        }
    }
    val handleArticleClick = remember(onArticleClick, chromeController, listState) {
        { article: WeiboArticleCard ->
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset >= 8) {
                chromeController.animateHidden()
            }
            onArticleClick(article)
        }
    }

    // Restore exact cached scroll offset when reopening the app
    LaunchedEffect(state.pendingScrollRestore, state.posts.size) {
        val target = state.pendingScrollRestore
        if (target != null && state.posts.isNotEmpty()) {
            val safeIndex = target.first.coerceIn(0, (state.posts.size - 1).coerceAtLeast(0))
            listState.scrollToItem(safeIndex, target.second.coerceAtLeast(0))
            viewModel.consumeScrollRestore()
        }
    }

    // Persist scroll position once scrolling settles and when leaving the feed screen
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                viewModel.saveScrollPosition(
                    index = listState.firstVisibleItemIndex,
                    offsetPx = listState.firstVisibleItemScrollOffset,
                )
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.saveScrollPosition(
                index = listState.firstVisibleItemIndex,
                offsetPx = listState.firstVisibleItemScrollOffset,
            )
        }
    }

    // Single-tap Home tab scrolls to top; double-tap Home tab cancels scroll anim, jumps to top, and refreshes
    LaunchedEffect(homeTabEvents) {
        homeTabEvents.collectLatest { action ->
            chromeController.resetVisible()
            when (action) {
                HomeTabAction.SCROLL_TO_TOP -> {
                    if (listState.firstVisibleItemIndex > 8) {
                        listState.scrollToItem(0, 0)
                    } else {
                        listState.animateScrollToItem(0)
                    }
                }
                HomeTabAction.SCROLL_TO_TOP_AND_REFRESH -> {
                    listState.scrollToItem(0, 0)
                    viewModel.refresh(scrollToTopOnSuccess = true)
                }
            }
        }
    }

    // Deterministically jump to top after LazyColumn recomposes refreshed posts
    LaunchedEffect(state.pendingScrollToTopSeq) {
        val seq = state.pendingScrollToTopSeq ?: return@LaunchedEffect
        chromeController.resetVisible()
        withFrameNanos {}
        listState.scrollToItem(0, 0)
        withFrameNanos {}
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            listState.scrollToItem(0, 0)
        }
        viewModel.saveScrollPosition(0, 0)
        viewModel.consumeScrollToTop(seq)
    }

    // Prefetch avatars and upcoming thumbnails ahead of the viewport (debounced during fast flings)
    LaunchedEffect(listState, state.posts) {
        if (state.posts.isEmpty()) return@LaunchedEffect
        val imageLoader = SingletonImageLoader.get(context)
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collectLatest { firstIdx ->
                if (listState.isScrollInProgress) {
                    delay(70L)
                }
                withContext(Dispatchers.Default) {
                    val start = (firstIdx + 1).coerceAtLeast(0)
                    val end = (firstIdx + 3).coerceAtMost(state.posts.size)
                    for (idx in start until end) {
                        val post = state.posts[idx]
                        val avatar = post.author.avatarUrl
                        if (avatar.startsWith("https://")) {
                            val avatarMemKey = post.author.id.takeIf { it.isNotBlank() }?.let { "avatar_$it" }
                            imageLoader.enqueue(
                                ImageRequest.Builder(context)
                                    .data(avatar)
                                    .size(128, 128)
                                    .repeatCount(0)
                                    .apply {
                                        if (avatarMemKey != null) {
                                            memoryCacheKey(avatarMemKey)
                                        }
                                        val dk = stableSinaDiskCacheKey(avatar)
                                        if (dk.isNotBlank()) {
                                            diskCacheKey(dk)
                                        }
                                    }
                                    .build(),
                            )
                        }
                        val targetSize = if (post.images.size == 1) {
                            MEDIA_GRID_SINGLE_TARGET_PX
                        } else {
                            MEDIA_GRID_TILE_TARGET_PX
                        }
                        post.images.take(3).forEach { img ->
                            val url = img.thumbUrl.ifBlank { img.largeUrl }
                            if (url.startsWith("https://")) {
                                imageLoader.enqueue(
                                    ImageRequest.Builder(context)
                                        .data(url)
                                        .size(targetSize, targetSize)
                                        .repeatCount(0)
                                        .apply {
                                            if (img.picId.isNotBlank()) {
                                                memoryCacheKey("img_${img.picId}_$targetSize")
                                                diskCacheKey("img_thumb_${img.picId}")
                                            }
                                        }
                                        .build(),
                                )
                            }
                        }
                        val coverUrl = post.allVideos.firstOrNull()?.coverUrl.orEmpty()
                        if (coverUrl.startsWith("https://")) {
                            imageLoader.enqueue(
                                ImageRequest.Builder(context)
                                    .data(coverUrl)
                                    .size(MEDIA_GRID_SINGLE_TARGET_PX, MEDIA_GRID_SINGLE_TARGET_PX)
                                    .repeatCount(0)
                                    .apply {
                                        memoryCacheKey(videoCoverMemoryKey(coverUrl))
                                        val dk = stableSinaDiskCacheKey(coverUrl)
                                        if (dk.isNotBlank()) {
                                            diskCacheKey(dk)
                                        }
                                    }
                                    .build(),
                            )
                        }
                    }
                }
            }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 6
        }
    }

    // Trigger silent Stale-While-Revalidate without allocating layout lists on every scroll frame
    LaunchedEffect(listState, state.selectedChannel?.gid) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.isScrollInProgress }
            .distinctUntilChanged()
            .collectLatest { (_, scrolling) ->
                if (scrolling) delay(220L)
                val visibleKeys = listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
                if (visibleKeys.isNotEmpty()) {
                    viewModel.onVisiblePostIdsChanged(visibleKeys)
                }
            }
    }

    LaunchedEffect(
        shouldLoadMore,
        state.hasMore,
        state.isLoadingMore,
        state.isRefreshing,
        state.posts.size,
        state.loadMoreError,
    ) {
        if (shouldLoadMore &&
            state.hasMore &&
            !state.isLoadingMore &&
            !state.isRefreshing &&
            state.loadMoreError == null
        ) {
            viewModel.loadMore()
        }
    }

    val isAtTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 8
        }
    }

    LaunchedEffect(isAtTop) {
        if (isAtTop) {
            chromeController.resetVisible()
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarHeight = 56.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(chromeController.nestedScrollConnection),
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh() },
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = state.isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarTop + 48.dp),
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoading && state.posts.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                state.errorMessage != null && state.posts.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        if (state.sessionExpired) {
                            Button(onClick = onReloginClick) {
                                Text("重新登录微博")
                            }
                        } else {
                            Button(onClick = { viewModel.refresh() }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("重试")
                            }
                        }
                    }
                }

                else -> {
                    val feedRows = remember(state.posts, state.gaps) {
                        val gapByAfterId = if (state.gaps.isEmpty()) {
                            emptyMap()
                        } else {
                            state.gaps.associateBy { it.afterPostId }
                        }
                        buildList(state.posts.size + gapByAfterId.size) {
                            state.posts.forEach { post ->
                                add(FeedRowItem.PostRow(post))
                                gapByAfterId[post.id]?.let { gap ->
                                    add(FeedRowItem.GapRow(gap))
                                }
                            }
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = statusBarTop + topBarHeight,
                            bottom = bottomBarInset + navBarBottom + 16.dp,
                        ),
                    ) {
                        if (isDemoMode) {
                            item(key = "demo_banner") {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "本地演示模式 · 预览 Material You 界面",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = onReloginClick) {
                                            Text("登录真号")
                                        }
                                    }
                                }
                            }
                        }

                        if (state.sessionExpired && state.posts.isNotEmpty()) {
                            item(key = "relogin_banner") {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "登录会话已失效，请重新登录以获取最新内容",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = onReloginClick) {
                                            Text("去登录")
                                        }
                                    }
                                }
                            }
                        }

                        items(
                            items = feedRows,
                            key = { it.key },
                            contentType = { it.contentType },
                        ) { row ->
                            when (row) {
                                is FeedRowItem.PostRow -> {
                                    WeiboPostCard(
                                        post = row.post,
                                        onPostClick = handlePostClick,
                                        onAuthorClick = onAuthorClick,
                                        onImageClick = onImageClick,
                                        onVideoClick = onVideoClick,
                                        onArticleClick = handleArticleClick,
                                        onMentionClick = onMentionClick,
                                        onTopicClick = onTopicClick,
                                        onLinkClick = onLinkClick,
                                        onExpandLongText = onExpandLongText,
                                    )
                                }

                                is FeedRowItem.GapRow -> {
                                    FeedGapCard(
                                        isLoading = state.fillingGapAfterId == row.gap.afterPostId,
                                        onClick = { viewModel.fillGap(row.gap) },
                                    )
                                }
                            }
                        }

                        when {
                            state.isLoadingMore -> {
                                item(key = "loading_more") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 20.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "正在加载更多...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            state.loadMoreError != null -> {
                                item(key = "load_more_error") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        TextButton(onClick = { viewModel.loadMore() }) {
                                            Text("加载失败，点击重试")
                                        }
                                        val reason = state.loadMoreError.orEmpty()
                                        if (reason.isNotBlank() && reason != "加载失败，点击重试") {
                                            Text(
                                                text = reason,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            state.hasMore && state.posts.isNotEmpty() -> {
                                item(key = "load_more_trigger") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TextButton(onClick = { viewModel.loadMore() }) {
                                            Text("加载更多")
                                        }
                                    }
                                }
                            }

                            !state.hasMore && state.posts.isNotEmpty() -> {
                                item(key = "no_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 18.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "没有更多内容了",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Translucent-free floating top header that scrolls cleanly off-screen with the status bar background
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = chromeController.topBarOffsetPx
                    alpha = (1f - chromeController.collapseFraction * 1.15f).coerceIn(0f, 1f)
                }
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topBarHeight)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showChannelSheet = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.selectedChannel?.title ?: "全部关注",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "切换分组",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Feather-soft status bar fade only appears once the header scrolls away (drawn without recomposing FeedScreen)
        StatusBarGradientFade(
            alphaProvider = { chromeController.collapseFraction },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        FeedToastOverlay(
            toastEvents = viewModel.toastEvents,
            bottomPadding = bottomBarInset + navBarBottom + 20.dp,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (showChannelSheet) {
        ChannelPickerSheet(
            channels = state.channels,
            selectedGid = state.selectedChannel?.gid.orEmpty(),
            onSelect = { channel ->
                showChannelSheet = false
                viewModel.selectChannel(channel)
            },
            onDismiss = { showChannelSheet = false },
        )
    }
}

@Composable
private fun FeedToastOverlay(
    toastEvents: SharedFlow<String>,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    var activeToast by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var lastToastText by remember { mutableStateOf("") }

    LaunchedEffect(toastEvents) {
        toastEvents.collect { msg ->
            lastToastText = msg
            activeToast = SystemClock.uptimeMillis() to msg
        }
    }

    LaunchedEffect(activeToast?.first) {
        if (activeToast != null) {
            delay(5_000L)
            activeToast = null
        }
    }

    AnimatedVisibility(
        visible = activeToast != null,
        enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
        exit = fadeOut(tween(220)),
        modifier = modifier.padding(
            start = 24.dp,
            end = 24.dp,
            bottom = bottomPadding,
        ),
    ) {
        val toastShape = RoundedCornerShape(24.dp)
        Box(
            modifier = Modifier
                .shadow(elevation = 6.dp, shape = toastShape)
                .background(MaterialTheme.colorScheme.inverseSurface, toastShape)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Text(
                text = activeToast?.second ?: lastToastText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FeedGapCard(
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !isLoading, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "正在加载中间未读微博...",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.UnfoldMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "点击加载中间未读微博",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelPickerSheet(
    channels: List<FeedChannel>,
    selectedGid: String,
    onSelect: (FeedChannel) -> Unit,
    onDismiss: () -> Unit,
) {
    val grouped = remember(channels) { channels.groupBy { it.category } }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "信息流分组与频道",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            grouped.forEach { (category, items) ->
                Text(
                    text = category,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                )
                items.forEach { channel ->
                    val selected = channel.gid == selectedGid
                    Surface(
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(channel) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = channel.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "已选中",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
