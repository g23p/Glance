package com.weibotest.app.feature.profile

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.weibotest.app.BuildConfig
import com.weibotest.app.core.data.DISK_CACHE_LIMIT_OPTIONS_MB
import com.weibotest.app.core.data.ThemeConfig
import com.weibotest.app.core.data.ThemeMode
import com.weibotest.app.core.data.VideoOpenMode
import com.weibotest.app.core.data.formatCacheLimitShortLabel
import com.weibotest.app.core.data.formatCacheSizeBytes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.weibotest.app.core.model.WeiboArticleCard
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.model.WeiboVideo
import com.weibotest.app.core.ui.components.AVATAR_HERO_DURATION_MS
import com.weibotest.app.core.ui.components.WeiboAvatar
import com.weibotest.app.core.ui.components.WeiboNetworkImage
import com.weibotest.app.core.ui.components.WeiboPostCard

private const val GLANCE_GITHUB_URL = "https://github.com/g23p/Glance"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    isSelfTab: Boolean,
    isDemoMode: Boolean,
    themeConfig: ThemeConfig,
    bottomBarInset: Dp,
    onBack: () -> Unit,
    onPostClick: (WeiboPost) -> Unit,
    onAuthorClick: (WeiboUser) -> Unit,
    onImageClick: (List<WeiboImage>, Int) -> Unit,
    onVideoClick: (WeiboPost, WeiboVideo) -> Unit,
    onArticleClick: (WeiboArticleCard) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onOpenFriends: (uid: String, fans: Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onVideoOpenModeChange: (VideoOpenMode) -> Unit = {},
    onDiskCacheLimitChange: suspend (Int) -> Unit = {},
    onMeasureCacheBytes: suspend () -> Long = { 0L },
    onClearCache: suspend () -> Unit = {},
    onSwitchAccountOrLogin: () -> Unit,
    onLogout: () -> Unit,
    entryId: String = "",
    sharedAvatarKey: String? = null,
    animateAvatarOnEnter: Boolean = false,
    onHeaderAvatarVisibleChanged: (Boolean) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val avatarVisibleCutoffPx = with(LocalDensity.current) { 84.dp.toPx() }
    val isHeaderAvatarVisible by remember(listState, avatarVisibleCutoffPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset < avatarVisibleCutoffPx
        }
    }
    LaunchedEffect(isHeaderAvatarVisible) {
        onHeaderAvatarVisibleChanged(isHeaderAvatarVisible)
    }
    val shouldLoadMore by remember(listState) {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 2 && last >= total - 4
        }
    }
    LaunchedEffect(
        shouldLoadMore,
        state.selectedTab,
        state.posts.size,
        state.postsHasMore,
        state.isLoadingPosts,
        state.isLoadingMorePosts,
        state.postsLoadMoreError,
        state.images.size,
        state.imagesHasMore,
        state.isLoadingImages,
        state.isLoadingMoreImages,
        state.imagesLoadMoreError,
        state.videoPosts.size,
        state.videosHasMore,
        state.isLoadingVideos,
        state.isLoadingMoreVideos,
        state.videosLoadMoreError,
    ) {
        if (!shouldLoadMore) return@LaunchedEffect
        when (state.selectedTab) {
            0 -> if (
                state.posts.isNotEmpty() &&
                state.postsHasMore &&
                !state.isLoadingPosts &&
                !state.isLoadingMorePosts &&
                state.postsLoadMoreError == null
            ) {
                viewModel.loadMorePosts()
            }

            1 -> if (
                state.images.isNotEmpty() &&
                state.imagesHasMore &&
                !state.isLoadingImages &&
                !state.isLoadingMoreImages &&
                state.imagesLoadMoreError == null
            ) {
                viewModel.loadMoreImages()
            }

            2 -> if (
                state.videoPosts.isNotEmpty() &&
                state.videosHasMore &&
                !state.isLoadingVideos &&
                !state.isLoadingMoreVideos &&
                state.videosLoadMoreError == null
            ) {
                viewModel.loadMoreVideos()
            }
        }
    }
    LaunchedEffect(entryId, animateAvatarOnEnter) {
        if (animateAvatarOnEnter) {
            delay(AVATAR_HERO_DURATION_MS.toLong())
        }
        viewModel.onEnterTransitionFinished()
    }
    var showSettings by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(if (isSelfTab) "我的主页" else state.summary?.user?.screenName ?: "用户主页")
            },
            navigationIcon = {
                if (!isSelfTab) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                }
            },
            actions = {
                if (isSelfTab) {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置")
                    }
                }
            },
        )

        when {
            state.isLoadingProfile && state.summary == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            state.errorMessage != null && state.summary == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(state.errorMessage.orEmpty())
                }
            }

            else -> {
                val summary = state.summary ?: return@Column
                val user = summary.user
                val allWeiboImgs = remember(state.images) {
                    state.images.map { WeiboImage(it.pid, it.thumbUrl, it.largeUrl, 0, 0) }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomBarInset + navBarBottom + 24.dp),
                ) {
                    item(key = "profile_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                WeiboAvatar(
                                    user = user,
                                    sizeDp = 72,
                                    sharedAvatarKey = sharedAvatarKey.takeIf { !isSelfTab },
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 72.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = user.screenName,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (user.verified) {
                                            Icon(
                                                imageVector = Icons.Rounded.Verified,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    if (user.verifiedReason.isNotBlank()) {
                                        Text(
                                            text = user.verifiedReason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    val loc = summary.ipLocation.ifBlank { user.location }
                                    if (loc.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.LocationOn,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "IP属地：$loc",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            if (user.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = user.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    val showPlaceholderStats = state.isLoadingProfile &&
                                        user.friendsCount == 0L &&
                                        user.followersCount == 0L &&
                                        user.statusesCount == 0L
                                    StatColumn(
                                        value = if (showPlaceholderStats) "—" else user.friendsCount.toString(),
                                        label = "关注",
                                        onClick = { onOpenFriends(user.id, false) },
                                    )
                                    StatColumn(
                                        value = if (showPlaceholderStats) {
                                            "—"
                                        } else {
                                            user.followersCountText.ifBlank { user.followersCount.toString() }
                                        },
                                        label = "粉丝",
                                        onClick = { onOpenFriends(user.id, true) },
                                    )
                                    StatColumn(
                                        value = if (showPlaceholderStats) "—" else user.statusesCount.toString(),
                                        label = "微博",
                                        onClick = { viewModel.selectTab(0) },
                                    )
                                }
                            }
                        }
                    }

                    item(key = "profile_tabs") {
                        PrimaryTabRow(selectedTabIndex = state.selectedTab) {
                            Tab(
                                selected = state.selectedTab == 0,
                                onClick = { viewModel.selectTab(0) },
                                text = { Text("微博") },
                            )
                            Tab(
                                selected = state.selectedTab == 1,
                                onClick = { viewModel.selectTab(1) },
                                text = { Text("相册") },
                            )
                            Tab(
                                selected = state.selectedTab == 2,
                                onClick = { viewModel.selectTab(2) },
                                text = { Text("视频") },
                            )
                        }
                    }

                    when (state.selectedTab) {
                        0 -> {
                            if (state.isLoadingPosts && state.posts.isEmpty()) {
                                item(key = "posts_loading") { LoadingBox() }
                            } else if (!state.isLoadingPosts && state.posts.isEmpty() && (state.errorMessage != null || state.postsLoadMoreError != null)) {
                                item(key = "posts_error") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(40.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = state.postsLoadMoreError ?: state.errorMessage.orEmpty(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        FilledTonalButton(onClick = viewModel::retryCurrentTab) {
                                            Text("重试")
                                        }
                                    }
                                }
                            } else if (!state.isLoadingPosts && state.posts.isEmpty()) {
                                item(key = "posts_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(40.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "暂无微博",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                items(state.posts, key = { "u_${it.id}" }) { post ->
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
                                    )
                                }
                                item(key = "posts_footer") {
                                    ProfileListFooter(
                                        isLoadingMore = state.isLoadingMorePosts,
                                        hasMore = state.postsHasMore,
                                        hasItems = state.posts.isNotEmpty(),
                                        loadMoreError = state.postsLoadMoreError,
                                        onRetry = viewModel::loadMorePosts,
                                    )
                                }
                            }
                        }

                        1 -> {
                            if (state.isLoadingImages && state.images.isEmpty()) {
                                item(key = "img_loading") { LoadingBox() }
                            } else if (!state.isLoadingImages && state.images.isEmpty() && state.imagesLoadMoreError != null) {
                                item(key = "img_error") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(40.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = state.imagesLoadMoreError.orEmpty(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        FilledTonalButton(onClick = viewModel::retryCurrentTab) {
                                            Text("重试")
                                        }
                                    }
                                }
                            } else if (!state.isLoadingImages && state.images.isEmpty()) {
                                item(key = "img_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(40.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "暂无相册内容",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                val rows = state.images.chunked(3)
                                itemsIndexed(rows, key = { rowIdx, _ -> "img_row_$rowIdx" }) { rowIdx, rowItems ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        rowItems.forEachIndexed { idx, img ->
                                            val globalIdx = rowIdx * 3 + idx
                                            WeiboNetworkImage(
                                                url = img.thumbUrl,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onImageClick(allWeiboImgs, globalIdx) },
                                            )
                                        }
                                        repeat(3 - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                                item(key = "images_footer") {
                                    ProfileListFooter(
                                        isLoadingMore = state.isLoadingMoreImages,
                                        hasMore = state.imagesHasMore,
                                        hasItems = state.images.isNotEmpty(),
                                        loadMoreError = state.imagesLoadMoreError,
                                        onRetry = viewModel::loadMoreImages,
                                    )
                                }
                            }
                        }

                        2 -> {
                            if (state.isLoadingVideos && state.videoPosts.isEmpty()) {
                                item(key = "vid_loading") { LoadingBox() }
                            } else if (!state.isLoadingVideos && state.videoPosts.isEmpty() && state.videosLoadMoreError != null) {
                                item(key = "vid_error") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(40.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = state.videosLoadMoreError.orEmpty(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        FilledTonalButton(onClick = viewModel::retryCurrentTab) {
                                            Text("重试")
                                        }
                                    }
                                }
                            } else if (!state.isLoadingVideos && state.videoPosts.isEmpty()) {
                                item(key = "vid_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(40.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "暂无视频内容",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                items(state.videoPosts, key = { "v_${it.id}" }) { post ->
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
                                    )
                                }
                                item(key = "videos_footer") {
                                    ProfileListFooter(
                                        isLoadingMore = state.isLoadingMoreVideos,
                                        hasMore = state.videosHasMore,
                                        hasItems = state.videoPosts.isNotEmpty(),
                                        loadMoreError = state.videosLoadMoreError,
                                        onRetry = viewModel::loadMoreVideos,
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

    if (showSettings) {
        SettingsBottomSheet(
            isDemoMode = isDemoMode,
            themeConfig = themeConfig,
            onThemeModeChange = onThemeModeChange,
            onDynamicColorChange = onDynamicColorChange,
            onVideoOpenModeChange = onVideoOpenModeChange,
            onDiskCacheLimitChange = onDiskCacheLimitChange,
            onMeasureCacheBytes = onMeasureCacheBytes,
            onClearCache = onClearCache,
            onOpenUrl = { url ->
                showSettings = false
                onLinkClick(url)
            },
            onSwitchAccountOrLogin = {
                showSettings = false
                onSwitchAccountOrLogin()
            },
            onLogout = {
                showSettings = false
                onLogout()
            },
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun StatColumn(
    value: String,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LoadingBox() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ProfileListFooter(
    isLoadingMore: Boolean,
    hasMore: Boolean,
    hasItems: Boolean,
    loadMoreError: String?,
    onRetry: () -> Unit,
) {
    when {
        isLoadingMore -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp,
                )
            }
        }

        loadMoreError != null -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(onClick = onRetry) {
                    Text("加载失败，点击重试")
                }
            }
        }

        !hasMore && hasItems -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "没有更多了",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsBottomSheet(
    isDemoMode: Boolean,
    themeConfig: ThemeConfig,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onVideoOpenModeChange: (VideoOpenMode) -> Unit,
    onDiskCacheLimitChange: suspend (Int) -> Unit,
    onMeasureCacheBytes: suspend () -> Long,
    onClearCache: suspend () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSwitchAccountOrLogin: () -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var usedCacheBytes by remember { mutableLongStateOf(0L) }
    var isUpdatingCache by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        usedCacheBytes = onMeasureCacheBytes()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "设置",
                style = MaterialTheme.typography.titleLarge,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "深浅色模式",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                val modes = listOf(
                    ThemeMode.SYSTEM to "跟随系统",
                    ThemeMode.LIGHT to "浅色",
                    ThemeMode.DARK to "深色",
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = themeConfig.mode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "莫奈动态取色 (Material You)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "Android 12+ 自动提取系统壁纸色彩",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = themeConfig.dynamicColorEnabled,
                    onCheckedChange = onDynamicColorChange,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "视频默认打开方式",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                val videoModes = listOf(
                    VideoOpenMode.FULLSCREEN to "全屏播放",
                    VideoOpenMode.MINI_WINDOW to "应用内小窗",
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    videoModes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = themeConfig.videoOpenMode == mode,
                            onClick = { onVideoOpenModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = videoModes.size),
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "缓存大小上限",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "已用 ${formatCacheSizeBytes(usedCacheBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            enabled = !isUpdatingCache,
                            onClick = {
                                scope.launch {
                                    isUpdatingCache = true
                                    try {
                                        onClearCache()
                                        usedCacheBytes = onMeasureCacheBytes()
                                        Toast.makeText(context, "已清理缓存", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        isUpdatingCache = false
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("清理")
                        }
                    }
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DISK_CACHE_LIMIT_OPTIONS_MB.forEachIndexed { index, optionMb ->
                        SegmentedButton(
                            selected = themeConfig.diskCacheLimitMb == optionMb,
                            enabled = !isUpdatingCache,
                            onClick = {
                                if (themeConfig.diskCacheLimitMb != optionMb) {
                                    scope.launch {
                                        isUpdatingCache = true
                                        try {
                                            onDiskCacheLimitChange(optionMb)
                                            usedCacheBytes = onMeasureCacheBytes()
                                        } finally {
                                            isUpdatingCache = false
                                        }
                                    }
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = DISK_CACHE_LIMIT_OPTIONS_MB.size,
                            ),
                        ) {
                            Text(formatCacheLimitShortLabel(optionMb))
                        }
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "关于",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "当前版本",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUrl(GLANCE_GITHUB_URL) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "GitHub 主页",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = GLANCE_GITHUB_URL,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "打开 GitHub 主页",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = onSwitchAccountOrLogin,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isDemoMode) "登录真实微博账号" else "重新登录 / 切换账号")
                }
                FilledTonalButton(
                    onClick = onLogout,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isDemoMode) "退出演示模式" else "退出登录并清除 Cookie")
                }
            }
        }
    }
}
