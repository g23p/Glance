package com.weibotest.app.feature.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.ui.components.CONTAINER_TRANSFORM_DURATION_MS
import com.weibotest.app.core.ui.components.ContainerTransformEasing
import com.weibotest.app.core.ui.components.LocalTransitionBoundsRegistry
import com.weibotest.app.core.ui.components.StatusBarGradientFade
import com.weibotest.app.core.ui.components.computeDetailEnterTranslationY
import com.weibotest.app.core.ui.components.computeDetailExitTranslationY
import com.weibotest.app.core.ui.components.computeVisibleDetailTopInsetFraction

@Composable
fun SubCommentsScreen(
    viewModel: SubCommentsViewModel,
    entryId: String = "",
    sharedKey: String? = null,
    animateTopInsetOnEnter: Boolean = false,
    onAuthorClick: (WeiboUser) -> Unit,
    onImageClick: (List<WeiboImage>, Int) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val listState = rememberLazyListState()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val statusBarTopPx = with(density) { statusBarTop.toPx() }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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

    val shouldLoadMore by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 3
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasMore) {
        if (shouldLoadMore && state.hasMore) {
            viewModel.loadMore()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val root = state.rootComment
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val exitHandOff = boundsRegistry?.activeExitTopInset
                        val ty = if (exitHandOff != null &&
                            !sharedKey.isNullOrBlank() &&
                            exitHandOff.sharedKey == sharedKey
                        ) {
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
                if (root != null) {
                    item(key = "sub_root_${root.id}") {
                        CommentItemRow(
                            comment = root.copy(subComments = emptyList()),
                            onAuthorClick = onAuthorClick,
                            onMentionClick = onMentionClick,
                            onTopicClick = onTopicClick,
                            onLinkClick = onLinkClick,
                            onOpenSubComments = {},
                            onImageTap = onImageClick,
                            postAuthorUid = state.postAuthorUid,
                        )
                    }
                }

                item(key = "sub_header") {
                    val count = maxOf(state.totalCount, state.subComments.size)
                    Text(
                        text = if (count > 0) "共 $count 条回复" else "全部回复",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    )
                }

                when {
                    state.isLoading && state.subComments.isEmpty() -> {
                        item(key = "sub_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    state.errorMessage != null && state.subComments.isEmpty() -> {
                        item(key = "sub_error") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp, horizontal = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    state.subComments.isEmpty() -> {
                        item(key = "sub_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "暂无更多回复",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    else -> {
                        items(state.subComments, key = { "sub_${it.id}" }) { sub ->
                            CommentItemRow(
                                comment = sub,
                                onAuthorClick = onAuthorClick,
                                onMentionClick = onMentionClick,
                                onTopicClick = onTopicClick,
                                onLinkClick = onLinkClick,
                                onOpenSubComments = {},
                                onImageTap = onImageClick,
                                isSubLevel = true,
                                postAuthorUid = state.postAuthorUid,
                            )
                        }
                    }
                }

                if (state.isLoadingMore) {
                    item(key = "sub_loading_more") {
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

            StatusBarGradientFade(
                modifier = Modifier.align(Alignment.TopCenter),
                alphaProvider = { enterInsetProgress.value },
            )
        }
    }
}
