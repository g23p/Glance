package com.weibotest.app.feature.search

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.weibotest.app.core.model.HotSearchItem
import com.weibotest.app.core.model.RichTextParser
import com.weibotest.app.core.model.WeiboArticleCard
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.model.WeiboVideo
import com.weibotest.app.core.ui.components.LocalNavEntryId
import com.weibotest.app.core.ui.components.LocalTransitionBoundsRegistry
import com.weibotest.app.core.ui.components.WeiboAvatar
import com.weibotest.app.core.ui.components.WeiboPostCard
import com.weibotest.app.core.ui.components.avatarSharedBoundsKey

internal fun shouldConsumeSearchScrollReset(currentSeq: Int, handledSeq: Int): Boolean =
    currentSeq != handledSeq

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    bottomBarInset: Dp,
    showBackButton: Boolean = false,
    onBack: () -> Unit = {},
    onPostClick: (WeiboPost) -> Unit,
    onAuthorClick: (WeiboUser) -> Unit,
    onImageClick: (List<WeiboImage>, Int) -> Unit,
    onVideoClick: (WeiboPost, WeiboVideo) -> Unit,
    onArticleClick: (WeiboArticleCard) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val statusListState = rememberLazyListState()
    val userListState = rememberLazyListState()

    var handledStatusScrollResetSeq by rememberSaveable { mutableIntStateOf(state.statusScrollResetSeq) }
    LaunchedEffect(state.statusScrollResetSeq) {
        if (shouldConsumeSearchScrollReset(state.statusScrollResetSeq, handledStatusScrollResetSeq)) {
            handledStatusScrollResetSeq = state.statusScrollResetSeq
            statusListState.scrollToItem(0)
        }
    }
    var handledUserScrollResetSeq by rememberSaveable { mutableIntStateOf(state.userScrollResetSeq) }
    LaunchedEffect(state.userScrollResetSeq) {
        if (shouldConsumeSearchScrollReset(state.userScrollResetSeq, handledUserScrollResetSeq)) {
            handledUserScrollResetSeq = state.userScrollResetSeq
            userListState.scrollToItem(0)
        }
    }

    val shouldLoadMoreStatuses by remember {
        derivedStateOf {
            val last = statusListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = statusListState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 3
        }
    }
    LaunchedEffect(
        state.selectedTab,
        shouldLoadMoreStatuses,
        state.hasMoreStatuses,
        state.isLoadingMoreStatuses,
        state.statusLoadMoreError,
    ) {
        if (state.selectedTab == 0 &&
            shouldLoadMoreStatuses &&
            state.hasMoreStatuses &&
            !state.isLoadingMoreStatuses &&
            state.statusLoadMoreError == null
        ) {
            viewModel.loadMoreStatuses()
        }
    }

    val shouldLoadMoreUsers by remember {
        derivedStateOf {
            val last = userListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = userListState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 4
        }
    }
    LaunchedEffect(
        state.selectedTab,
        shouldLoadMoreUsers,
        state.hasMoreUsers,
        state.isLoadingMoreUsers,
        state.userLoadMoreError,
    ) {
        if (state.selectedTab == 1 &&
            shouldLoadMoreUsers &&
            state.hasMoreUsers &&
            !state.isLoadingMoreUsers &&
            state.userLoadMoreError == null
        ) {
            viewModel.loadMoreUsers()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            DockedSearchBar(
                inputField = {
                    SearchBarDefaults.InputField(
                        query = state.query,
                        onQueryChange = { viewModel.onQueryChange(it) },
                        onSearch = { viewModel.submitSearch(it) },
                        expanded = state.isSearchExpanded,
                        onExpandedChange = { viewModel.setSearchExpanded(it) },
                        placeholder = { Text("搜索微博、话题或用户") },
                        leadingIcon = {
                            if (showBackButton) {
                                IconButton(onClick = onBack) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                                }
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                            }
                        },
                        trailingIcon = {
                            if (state.query.isNotEmpty() || state.submittedQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.clearSearch() }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清除")
                                }
                            }
                        },
                    )
                },
                expanded = state.isSearchExpanded,
                onExpandedChange = { viewModel.setSearchExpanded(it) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(state.suggestedQueries) { suggestion ->
                        ListItem(
                            headlineContent = { Text(suggestion) },
                            leadingContent = {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                            },
                            modifier = Modifier.clickable { viewModel.submitSearch(suggestion) },
                        )
                    }
                    items(state.suggestedUsers, key = { "sug_${it.id}" }) { user ->
                        ListItem(
                            headlineContent = { Text(user.screenName) },
                            supportingContent = {
                                if (user.description.isNotBlank()) {
                                    Text(user.description, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            leadingContent = { WeiboAvatar(user = user, sizeDp = 36) },
                            modifier = Modifier.clickable {
                                boundsRegistry?.activeSharedAvatarKey = null
                                viewModel.setSearchExpanded(false)
                                onAuthorClick(user)
                            },
                        )
                    }
                }
            }
        }

        if (state.submittedQuery.isBlank()) {
            // Hot Search list
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    bottom = bottomBarInset + navBarBottom + 16.dp,
                ),
            ) {
                item(key = "hot_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "微博热搜榜",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (state.isLoadingHot && state.hotItems.isEmpty()) {
                    item(key = "hot_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else {
                    items(state.hotItems, key = { "${it.rank}_${it.word}" }) { item ->
                        HotSearchRow(
                            item = item,
                            onClick = { viewModel.submitSearch(item.word) },
                        )
                    }
                }
            }
        } else {
            // Search results
            PrimaryTabRow(selectedTabIndex = state.selectedTab) {
                Tab(
                    selected = state.selectedTab == 0,
                    onClick = { viewModel.selectTab(0) },
                    text = { Text("实时微博") },
                )
                Tab(
                    selected = state.selectedTab == 1,
                    onClick = { viewModel.selectTab(1) },
                    text = { Text("用户") },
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
                        selected = state.onlyFollowing,
                        onClick = { viewModel.toggleOnlyFollowing() },
                        label = { Text("仅已关注") },
                    )
                    FilterChip(
                        selected = state.onlyOriginal,
                        onClick = { viewModel.toggleOnlyOriginal() },
                        label = { Text("仅原创") },
                    )
                }
            }

            when {
                state.isSearching -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                state.errorMessage != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(state.errorMessage.orEmpty())
                    }
                }

                state.selectedTab == 0 -> {
                    if (state.statusResults.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "未找到相关微博",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = statusListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = bottomBarInset + navBarBottom + 16.dp),
                        ) {
                            items(state.statusResults, key = { it.id }) { post ->
                                WeiboPostCard(
                                    post = post,
                                    onPostClick = onPostClick,
                                    onAuthorClick = onAuthorClick,
                                    onImageClick = onImageClick,
                                    onVideoClick = onVideoClick,
                                    onArticleClick = onArticleClick,
                                    onMentionClick = { name -> onAuthorClick(WeiboUser("", name, "", "")) },
                                    onTopicClick = onTopicClick,
                                    onLinkClick = onLinkClick,
                                )
                            }
                            item(key = "status_footer") {
                                when {
                                    state.isLoadingMoreStatuses -> {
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

                                    state.statusLoadMoreError != null -> {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            TextButton(onClick = viewModel::loadMoreStatuses) {
                                                Text("加载失败，点击重试")
                                            }
                                        }
                                    }

                                    !state.hasMoreStatuses && state.statusResults.isNotEmpty() -> {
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
                        }
                    }
                }

                else -> {
                    if (state.userResults.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "未找到相关用户",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = userListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = bottomBarInset + navBarBottom + 16.dp),
                        ) {
                            items(state.userResults, key = { it.id.ifBlank { it.screenName } }) { user ->
                                SearchUserRow(user = user, onClick = { onAuthorClick(user) })
                            }
                            item(key = "user_footer") {
                                when {
                                    state.isLoadingMoreUsers -> {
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

                                    state.userLoadMoreError != null -> {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            TextButton(onClick = viewModel::loadMoreUsers) {
                                                Text("加载失败，点击重试")
                                            }
                                        }
                                    }

                                    !state.hasMoreUsers && state.userResults.isNotEmpty() -> {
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
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun HotSearchRow(
    item: HotSearchItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val rankColor = when {
            item.isPinned -> MaterialTheme.colorScheme.primary
            item.rank in 1..3 -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(
            text = if (item.isPinned) "置" else item.rank.toString(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = rankColor,
            modifier = Modifier.width(28.dp),
        )
        Text(
            text = item.word,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (item.hotValue > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = RichTextParser.formatCompactCount(item.hotValue.toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (item.label.isNotBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    )
}

@Composable
private fun SearchUserRow(
    user: WeiboUser,
    onClick: () -> Unit,
) {
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val navEntryId = LocalNavEntryId.current
    val searchAvatarKey = user.id.takeIf { it.isNotBlank() }?.let { uid ->
        avatarSharedBoundsKey(
            scopeTag = navEntryId.ifBlank { "su" },
            ownerId = "su_$uid",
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
                boundsRegistry?.activeSharedAvatarKey = searchAvatarKey
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WeiboAvatar(
            user = user,
            sizeDp = 46,
            sharedAvatarKey = searchAvatarKey,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = user.screenName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (user.verified) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            if (user.description.isNotBlank()) {
                Text(
                    text = user.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (user.followersCountText.isNotBlank()) {
                Text(
                    text = "粉丝 ${user.followersCountText}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    )
}
