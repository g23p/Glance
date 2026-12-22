package com.weibotest.app.feature.detail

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.weibotest.app.core.model.WeiboArticleCard
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboVideo
import com.weibotest.app.core.ui.components.LocalNavEntryId
import com.weibotest.app.core.ui.components.MediaGrid
import com.weibotest.app.core.ui.components.VideoMediaSection
import com.weibotest.app.core.ui.components.VoteCard
import com.weibotest.app.core.ui.components.WeiboRichText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditHistoryScreen(
    viewModel: EditHistoryViewModel,
    editCountHint: Int = 0,
    onBack: () -> Unit,
    onImageClick: (List<WeiboImage>, Int) -> Unit,
    onVideoClick: (WeiboPost, WeiboVideo) -> Unit,
    onArticleClick: (WeiboArticleCard) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val navEntryId = LocalNavEntryId.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val shouldLoadMore by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 2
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
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("编辑历史") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    },
                )
            },
        ) { padding ->
            when {
                state.isLoading && state.versions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.errorMessage != null && state.versions.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FilledTonalButton(onClick = viewModel::refresh) {
                            Text("重试")
                        }
                    }
                }

                state.versions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "暂无编辑记录",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = padding.calculateTopPadding()),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = navBottom + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "eh_summary") {
                            val summaryText = if (editCountHint > 0 && state.hasMore) {
                                "已编辑 $editCountHint 次"
                            } else {
                                "共 ${state.versions.size} 个版本"
                            }
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }

                        itemsIndexed(
                            items = state.versions,
                            key = { idx, v -> "eh_${idx}_${v.id}_${v.createdAtRaw.hashCode()}" },
                        ) { idx, version ->
                            val isLatest = idx == 0
                            val isOriginal = !state.hasMore && state.versions.size > 1 && idx == state.versions.lastIndex
                            val badgeLabel = when {
                                isLatest -> "最新版本"
                                isOriginal -> "原始版本"
                                else -> "历史版本 #${state.versions.size - idx}"
                            }
                            val badgeBg = when {
                                isLatest -> MaterialTheme.colorScheme.primaryContainer
                                isOriginal -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                            val badgeFg = when {
                                isLatest -> MaterialTheme.colorScheme.onPrimaryContainer
                                isOriginal -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val metaText = buildList {
                                val ts = version.editedAtDisplay.ifBlank { version.createdAtDisplay }
                                if (ts.isNotBlank()) add(ts)
                                if (version.source.isNotBlank()) add(version.source)
                            }.joinToString(" · ")

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            color = badgeBg,
                                            shape = RoundedCornerShape(6.dp),
                                        ) {
                                            Text(
                                                text = badgeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = badgeFg,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                        if (metaText.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = metaText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (version.segments.isNotEmpty() || version.rawText.isNotBlank()) {
                                        SelectionContainer {
                                            WeiboRichText(
                                                segments = version.segments,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = Int.MAX_VALUE,
                                                onMentionClick = onMentionClick,
                                                onTopicClick = onTopicClick,
                                                onLinkClick = onLinkClick,
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "（无正文内容）",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    if (version.images.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        MediaGrid(
                                            images = version.images,
                                            maxVisibleCount = Int.MAX_VALUE,
                                            boundsScope = "${navEntryId.ifBlank { "eh" }}_v${idx}_${version.id}",
                                            onImageClick = { imgIdx -> onImageClick(version.images, imgIdx) },
                                        )
                                    }

                                    val videos = version.allVideos
                                    if (videos.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        VideoMediaSection(
                                            videos = videos,
                                            onVideoClick = { video -> onVideoClick(version, video) },
                                        )
                                    }

                                    if (version.vote != null) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        VoteCard(
                                            vote = version.vote,
                                            onOpenVotePage = onLinkClick,
                                        )
                                    }

                                    if (version.article != null) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onArticleClick(version.article) },
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Article,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = version.article.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (state.isLoadingMore) {
                            item(key = "eh_loading_more") {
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
            }
        }
    }
}
