package com.weibotest.app.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.CachedFeedSnapshot
import com.weibotest.app.core.data.FeedCacheMerger
import com.weibotest.app.core.data.FeedCacheStore
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.ChannelKind
import com.weibotest.app.core.model.DtoMappers
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.model.FeedGap
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.network.WeiboApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedUiState(
    val channels: List<FeedChannel> = emptyList(),
    val selectedChannel: FeedChannel? = null,
    val posts: List<WeiboPost> = emptyList(),
    val gaps: List<FeedGap> = emptyList(),
    val fillingGapAfterId: String? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val nextCursor: String = "",
    val page: Int = 1,
    val pendingScrollRestore: Pair<Int, Int>? = null,
    val pendingScrollToTopSeq: Long? = null,
    val loadMoreError: String? = null,
    val errorMessage: String? = null,
    val sessionExpired: Boolean = false,
)

class FeedViewModel(
    private val repository: WeiboRepository,
    private val feedCacheStore: FeedCacheStore,
    private val currentUidProvider: () -> String,
    private val isDemoProvider: () -> Boolean,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private var latestScrollIndex: Int = 0
    private var latestScrollOffsetPx: Int = 0
    private var scrollToTopCounter: Long = 0L
    private var lastViewportSyncAtMs: Long = 0L
    private val channelMemoryCache = LinkedHashMap<String, CachedFeedSnapshot>()
    private val stalePostIds = HashSet<String>()
    private var feedJob: Job? = null
    private var loadMoreJob: Job? = null
    private var gapFillJob: Job? = null
    private var viewportSyncJob: Job? = null

    init {
        initializeFeed()
    }

    private fun initializeFeed() {
        viewModelScope.launch {
            if (!isDemoProvider()) {
                val uid = currentUidProvider()
                val snapshot = feedCacheStore.load(uid)
                if (snapshot != null && snapshot.posts.isNotEmpty()) {
                    val active = snapshot.channels.firstOrNull { it.gid == snapshot.selectedChannelGid }
                        ?: snapshot.channels.firstOrNull { it.gid.startsWith("11000") }
                        ?: snapshot.channels.firstOrNull()
                    latestScrollIndex = snapshot.scrollIndex
                    latestScrollOffsetPx = snapshot.scrollOffsetPx
                    val refreshedPosts = snapshot.posts.map { DtoMappers.refreshTimeDisplay(it) }
                    val restoredSnapshot = snapshot.copy(posts = refreshedPosts)
                    if (active != null) {
                        channelMemoryCache[active.gid] = restoredSnapshot
                    }
                    stalePostIds.clear()
                    refreshedPosts.forEach { stalePostIds.add(it.id) }
                    _uiState.update {
                        it.copy(
                            channels = snapshot.channels,
                            selectedChannel = active,
                            posts = refreshedPosts,
                            gaps = snapshot.gaps,
                            fillingGapAfterId = null,
                            isLoading = false,
                            isRefreshing = false,
                            hasMore = snapshot.hasMore,
                            nextCursor = snapshot.nextCursor,
                            page = snapshot.page,
                            pendingScrollRestore = snapshot.scrollIndex to snapshot.scrollOffsetPx,
                            errorMessage = null,
                            sessionExpired = false,
                        )
                    }
                    if (snapshot.channels.isEmpty()) {
                        runCatching { repository.getChannels() }.onSuccess { remoteChannels ->
                            _uiState.update { state ->
                                state.copy(
                                    channels = remoteChannels,
                                    selectedChannel = state.selectedChannel
                                        ?: remoteChannels.firstOrNull { it.gid.startsWith("11000") }
                                        ?: remoteChannels.firstOrNull(),
                                )
                            }
                        }
                    }
                    return@launch
                }
            }
            loadChannelsAndFirstFeed()
        }
    }

    fun loadChannelsAndFirstFeed(
        userTriggered: Boolean = false,
        scrollToTopOnSuccess: Boolean = false,
    ) {
        gapFillJob?.cancel()
        viewportSyncJob?.cancel()
        loadMoreJob?.cancel()
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.posts.isEmpty(),
                    isRefreshing = userTriggered && it.posts.isNotEmpty(),
                    isLoadingMore = false,
                    loadMoreError = null,
                    errorMessage = null,
                    sessionExpired = false,
                )
            }
            runCatching {
                repository.getChannels()
            }.onSuccess { channels ->
                val active = channels.firstOrNull { it.gid.startsWith("11000") } ?: channels.firstOrNull()
                _uiState.update { it.copy(channels = channels, selectedChannel = active) }
                if (active != null) {
                    fetchChannelFeedInternal(
                        channel = active,
                        refresh = true,
                        userTriggered = userTriggered,
                        scrollToTopOnSuccess = scrollToTopOnSuccess,
                    )
                } else {
                    _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
                    if (userTriggered) {
                        _toastEvents.tryEmit("暂无可刷新的关注分组")
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                handleError(err)
                if (userTriggered) {
                    _toastEvents.tryEmit("刷新失败：${err.message ?: "请检查网络后重试"}")
                }
            }
        }
    }

    fun selectChannel(channel: FeedChannel) {
        val prevState = _uiState.value
        val prevGid = prevState.selectedChannel?.gid.orEmpty()
        if (channel.gid == prevGid && prevState.posts.isNotEmpty()) {
            return
        }
        if (!isDemoProvider() && prevGid.isNotBlank() && prevState.posts.isNotEmpty()) {
            buildSnapshot(prevState)?.let { prevSnapshot ->
                channelMemoryCache[prevGid] = prevSnapshot
                viewModelScope.launch {
                    feedCacheStore.save(prevSnapshot, makeActive = false)
                }
            }
        }

        gapFillJob?.cancel()
        viewportSyncJob?.cancel()
        loadMoreJob?.cancel()
        feedJob?.cancel()
        stalePostIds.clear()

        val memoryCached = if (!isDemoProvider()) channelMemoryCache[channel.gid] else null
        if (memoryCached != null && memoryCached.posts.isNotEmpty()) {
            restoreCachedChannel(channel = channel, snapshot = memoryCached)
            return
        }

        latestScrollIndex = 0
        latestScrollOffsetPx = 0
        _uiState.update {
            it.copy(
                selectedChannel = channel,
                posts = emptyList(),
                gaps = emptyList(),
                fillingGapAfterId = null,
                nextCursor = "",
                page = 1,
                hasMore = false,
                pendingScrollRestore = null,
                pendingScrollToTopSeq = null,
                loadMoreError = null,
                errorMessage = null,
            )
        }
        if (!isDemoProvider()) {
            val uid = currentUidProvider()
            feedJob = viewModelScope.launch {
                val diskCached = feedCacheStore.loadChannel(uid, channel.gid)
                if (diskCached != null && diskCached.posts.isNotEmpty()) {
                    restoreCachedChannel(channel = channel, snapshot = diskCached)
                } else {
                    fetchChannelFeedInternal(channel = channel, refresh = true, userTriggered = false)
                }
            }
        } else {
            loadFeedForChannel(channel, refresh = true, userTriggered = false)
        }
    }

    private fun restoreCachedChannel(channel: FeedChannel, snapshot: CachedFeedSnapshot) {
        val refreshedPosts = snapshot.posts.map { DtoMappers.refreshTimeDisplay(it) }
        latestScrollIndex = snapshot.scrollIndex
        latestScrollOffsetPx = snapshot.scrollOffsetPx
        stalePostIds.clear()
        refreshedPosts.forEach { stalePostIds.add(it.id) }
        val updatedSnapshot = snapshot.copy(
            channels = _uiState.value.channels.ifEmpty { snapshot.channels },
            selectedChannelGid = channel.gid,
            posts = refreshedPosts,
        )
        channelMemoryCache[channel.gid] = updatedSnapshot
        _uiState.update {
            it.copy(
                selectedChannel = channel,
                posts = refreshedPosts,
                gaps = snapshot.gaps,
                fillingGapAfterId = null,
                isLoading = false,
                isRefreshing = false,
                isLoadingMore = false,
                hasMore = snapshot.hasMore,
                nextCursor = snapshot.nextCursor,
                page = snapshot.page,
                pendingScrollRestore = snapshot.scrollIndex to snapshot.scrollOffsetPx,
                pendingScrollToTopSeq = null,
                loadMoreError = null,
                errorMessage = null,
                sessionExpired = false,
            )
        }
        viewModelScope.launch {
            feedCacheStore.save(updatedSnapshot, makeActive = true)
        }
    }

    fun refresh(scrollToTopOnSuccess: Boolean = false) {
        val current = _uiState.value.selectedChannel
        if (current == null) {
            loadChannelsAndFirstFeed(
                userTriggered = true,
                scrollToTopOnSuccess = scrollToTopOnSuccess,
            )
            return
        }
        latestScrollIndex = 0
        latestScrollOffsetPx = 0
        loadFeedForChannel(
            channel = current,
            refresh = true,
            userTriggered = true,
            scrollToTopOnSuccess = scrollToTopOnSuccess,
        )
    }

    fun loadMore() {
        val currentState = _uiState.value
        val channel = currentState.selectedChannel ?: return
        if (currentState.isLoadingMore || currentState.isLoading || currentState.isRefreshing || !currentState.hasMore) {
            return
        }

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            val nextPage = currentState.page + 1
            runCatching {
                repository.getFeed(
                    channel = channel,
                    cursor = currentState.nextCursor,
                    page = nextPage,
                )
            }.onSuccess { result ->
                val freshIdSet = result.posts.mapTo(HashSet(result.posts.size)) { it.id }
                stalePostIds.removeAll(freshIdSet)
                _uiState.update { state ->
                    val existingById = state.posts.associateBy { it.id }
                    val appended = result.posts
                        .filterNot { it.id in existingById }
                    val merged = state.posts + appended
                    val cursorAdvanced = result.nextCursor.isNotBlank() && result.nextCursor != currentState.nextCursor
                    val nextHasMore = if (merged.size == state.posts.size && !cursorAdvanced) {
                        false
                    } else {
                        result.hasMore
                    }
                    state.copy(
                        posts = merged,
                        isLoadingMore = false,
                        loadMoreError = null,
                        hasMore = nextHasMore,
                        nextCursor = result.nextCursor.ifBlank { state.nextCursor },
                        page = nextPage,
                    )
                }
                persistCurrentSnapshot()
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val expired = err is WeiboApiException.SessionExpired
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        sessionExpired = expired || it.sessionExpired,
                        loadMoreError = err.message ?: "加载失败，点击重试",
                    )
                }
            }
        }
    }

    fun fillGap(gap: FeedGap) {
        val currentState = _uiState.value
        val channel = currentState.selectedChannel ?: return
        if (currentState.fillingGapAfterId != null || currentState.isLoading || currentState.isRefreshing) {
            return
        }
        viewportSyncJob?.cancel()
        gapFillJob?.cancel()
        gapFillJob = viewModelScope.launch {
            _uiState.update { it.copy(fillingGapAfterId = gap.afterPostId) }
            runCatching {
                repository.getFeed(channel = channel, cursor = gap.cursor, page = 1)
            }.onSuccess { result ->
                stalePostIds.removeAll(result.posts.map { it.id }.toSet())
                _uiState.update { state ->
                    if (state.selectedChannel?.gid != channel.gid) {
                        state.copy(fillingGapAfterId = null)
                    } else {
                        val filled = FeedCacheMerger.mergeGapFill(
                            currentPosts = state.posts,
                            currentGaps = state.gaps,
                            gap = gap,
                            filledPosts = result.posts,
                            filledNextCursor = result.nextCursor,
                            filledHasMore = result.hasMore,
                        )
                        state.copy(
                            posts = filled.posts,
                            gaps = filled.gaps,
                            fillingGapAfterId = null,
                        )
                    }
                }
                persistCurrentSnapshot()
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update { it.copy(fillingGapAfterId = null) }
                _toastEvents.tryEmit("加载中间微博失败：${err.message ?: "请稍后重试"}")
            }
        }
    }

    fun onVisiblePostIdsChanged(visibleIds: List<String>) {
        if (isDemoProvider() || visibleIds.isEmpty() || stalePostIds.isEmpty()) return
        val currentState = _uiState.value
        val channel = currentState.selectedChannel ?: return
        if (channel.kind != ChannelKind.GROUP) return
        if (currentState.isLoading || currentState.isRefreshing || currentState.fillingGapAfterId != null) return
        if (viewportSyncJob?.isActive == true) return
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastViewportSyncAtMs < BACKGROUND_SYNC_COOLDOWN_MS) return

        val posts = currentState.posts
        if (posts.isEmpty()) return
        val visibleSet = visibleIds.toHashSet()
        val firstVisibleIdx = posts.indexOfFirst { it.id in visibleSet }.takeIf { it >= 0 } ?: return
        val lastVisibleIdx = posts.indexOfLast { it.id in visibleSet }.coerceAtLeast(firstVisibleIdx)
        val lookaheadEnd = minOf(lastVisibleIdx + 5, posts.lastIndex)
        var firstStaleIdx = -1
        for (idx in firstVisibleIdx..lookaheadEnd) {
            if (posts[idx].id in stalePostIds) {
                firstStaleIdx = idx
                break
            }
        }
        if (firstStaleIdx < 0) return

        val syncCursor = if (firstStaleIdx == 0) "" else posts[firstStaleIdx - 1].id
        val windowIds = posts
            .subList(firstStaleIdx, minOf(firstStaleIdx + 20, posts.size))
            .map { it.id }

        viewportSyncJob = viewModelScope.launch {
            lastViewportSyncAtMs = System.currentTimeMillis()
            runCatching {
                repository.getFeed(channel = channel, cursor = syncCursor, page = 1)
            }.onSuccess { result ->
                if (_uiState.value.selectedChannel?.gid != channel.gid) return@onSuccess
                stalePostIds.removeAll(windowIds.toSet())
                stalePostIds.removeAll(result.posts.map { it.id }.toSet())
                var updatedAny = false
                _uiState.update { state ->
                    val (updatedPosts, changedCount) = FeedCacheMerger.overlayBackgroundSync(
                        currentPosts = state.posts,
                        serverPosts = result.posts,
                    )
                    if (changedCount > 0) {
                        updatedAny = true
                        state.copy(posts = updatedPosts)
                    } else {
                        state
                    }
                }
                if (updatedAny) {
                    persistCurrentSnapshot()
                }
            }
        }
    }

    fun expandLongText(post: WeiboPost) {
        viewModelScope.launch {
            runCatching {
                repository.expandLongText(post)
            }.onSuccess { expanded ->
                _uiState.update { state ->
                    state.copy(
                        posts = state.posts.map { if (it.id == expanded.id) expanded else it },
                    )
                }
                persistCurrentSnapshot()
            }
        }
    }

    fun saveScrollPosition(index: Int, offsetPx: Int) {
        latestScrollIndex = index.coerceAtLeast(0)
        latestScrollOffsetPx = offsetPx.coerceAtLeast(0)
        if (isDemoProvider()) return
        val uid = currentUidProvider()
        val channelGid = _uiState.value.selectedChannel?.gid.orEmpty()
        if (uid.isBlank() || channelGid.isBlank() || _uiState.value.posts.isEmpty()) return
        viewModelScope.launch {
            feedCacheStore.updateScrollPosition(
                ownerUid = uid,
                channelGid = channelGid,
                index = latestScrollIndex,
                offsetPx = latestScrollOffsetPx,
            )
        }
    }

    fun consumeScrollRestore() {
        _uiState.update { it.copy(pendingScrollRestore = null) }
    }

    fun consumeScrollToTop(seq: Long) {
        _uiState.update { state ->
            if (state.pendingScrollToTopSeq == seq) {
                state.copy(pendingScrollToTopSeq = null)
            } else {
                state
            }
        }
    }

    private fun loadFeedForChannel(
        channel: FeedChannel,
        refresh: Boolean,
        userTriggered: Boolean,
        scrollToTopOnSuccess: Boolean = false,
    ) {
        gapFillJob?.cancel()
        viewportSyncJob?.cancel()
        loadMoreJob?.cancel()
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            fetchChannelFeedInternal(
                channel = channel,
                refresh = refresh,
                userTriggered = userTriggered,
                scrollToTopOnSuccess = scrollToTopOnSuccess,
            )
        }
    }

    private suspend fun fetchChannelFeedInternal(
        channel: FeedChannel,
        refresh: Boolean,
        userTriggered: Boolean,
        scrollToTopOnSuccess: Boolean = false,
    ) {
        gapFillJob?.cancel()
        viewportSyncJob?.cancel()
        val preRequestState = _uiState.value
        val previousFirstId = preRequestState.posts.firstOrNull()?.id
        _uiState.update {
            it.copy(
                isLoading = it.posts.isEmpty(),
                isRefreshing = refresh && it.posts.isNotEmpty(),
                isLoadingMore = false,
                fillingGapAfterId = null,
                loadMoreError = null,
                errorMessage = null,
                sessionExpired = false,
            )
        }
        runCatching {
            repository.getFeed(channel = channel, cursor = "", page = 1)
        }.onSuccess { result ->
            val currentState = _uiState.value
            val sameChannel = currentState.selectedChannel?.gid == channel.gid
            val previousIds = if (sameChannel) {
                currentState.posts.asSequence().map { it.id }.toHashSet()
            } else {
                emptySet()
            }
            val mergeResult = FeedCacheMerger.mergeRefresh(
                existingPosts = if (sameChannel) currentState.posts else emptyList(),
                existingGaps = if (sameChannel) currentState.gaps else emptyList(),
                existingCursor = if (sameChannel) currentState.nextCursor else "",
                existingHasMore = if (sameChannel) currentState.hasMore else false,
                existingPage = if (sameChannel) currentState.page else 1,
                freshPosts = result.posts,
                freshCursor = result.nextCursor,
                freshHasMore = result.hasMore,
                preserveOlderTail = refresh && sameChannel && channel.kind == ChannelKind.GROUP,
            )
            stalePostIds.removeAll(result.posts.map { it.id }.toSet())

            val shouldScrollToTop = refresh && mergeResult.posts.isNotEmpty() && (
                scrollToTopOnSuccess ||
                    mergeResult.newCount > 0 ||
                    previousIds.isEmpty() ||
                    mergeResult.posts.first().id != previousFirstId
                )
            if (shouldScrollToTop) {
                latestScrollIndex = 0
                latestScrollOffsetPx = 0
            }
            _uiState.update { state ->
                val nextScrollSeq = if (shouldScrollToTop) {
                    ++scrollToTopCounter
                } else {
                    state.pendingScrollToTopSeq
                }
                state.copy(
                    posts = mergeResult.posts,
                    gaps = mergeResult.gaps,
                    fillingGapAfterId = null,
                    isLoading = false,
                    isRefreshing = false,
                    loadMoreError = null,
                    hasMore = mergeResult.hasMore,
                    nextCursor = mergeResult.nextCursor.ifBlank { state.nextCursor },
                    page = mergeResult.page,
                    pendingScrollRestore = if (shouldScrollToTop) null else state.pendingScrollRestore,
                    pendingScrollToTopSeq = nextScrollSeq,
                    errorMessage = null,
                )
            }
            if (mergeResult.posts.isNotEmpty()) {
                persistCurrentSnapshot()
            }
            if (userTriggered) {
                val toastText = when {
                    result.posts.isEmpty() || (previousIds.isNotEmpty() && mergeResult.newCount == 0) -> "已是最新内容，暂无新微博"
                    previousIds.isNotEmpty() -> "刷新成功，加载了 ${mergeResult.newCount} 条新内容"
                    else -> "刷新成功，加载了 ${result.posts.size} 条微博"
                }
                _toastEvents.tryEmit(toastText)
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            handleError(err)
            if (userTriggered) {
                _toastEvents.tryEmit("刷新失败：${err.message ?: "请检查网络后重试"}")
            }
        }
    }

    private fun buildSnapshot(state: FeedUiState): CachedFeedSnapshot? {
        if (isDemoProvider()) return null
        val uid = currentUidProvider()
        val selectedGid = state.selectedChannel?.gid.orEmpty()
        if (uid.isBlank() || selectedGid.isBlank() || state.posts.isEmpty()) return null
        return CachedFeedSnapshot(
            ownerUid = uid,
            channels = state.channels,
            selectedChannelGid = selectedGid,
            posts = state.posts,
            nextCursor = state.nextCursor,
            hasMore = state.hasMore,
            page = state.page,
            scrollIndex = latestScrollIndex,
            scrollOffsetPx = latestScrollOffsetPx,
            gaps = state.gaps,
        )
    }

    private fun persistCurrentSnapshot() {
        val state = _uiState.value
        val snapshot = buildSnapshot(state) ?: return
        channelMemoryCache[snapshot.selectedChannelGid] = snapshot
        viewModelScope.launch {
            feedCacheStore.save(snapshot, makeActive = true)
        }
    }

    companion object {
        private const val BACKGROUND_SYNC_COOLDOWN_MS = 2_500L
    }

    private fun handleError(err: Throwable) {
        val expired = err is WeiboApiException.SessionExpired
        _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = false,
                isLoadingMore = false,
                sessionExpired = expired,
                errorMessage = err.message ?: "加载失败，请稍后重试",
            )
        }
    }

    class Factory(
        private val repository: WeiboRepository,
        private val feedCacheStore: FeedCacheStore,
        private val currentUidProvider: () -> String,
        private val isDemoProvider: () -> Boolean,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FeedViewModel(
                repository = repository,
                feedCacheStore = feedCacheStore,
                currentUidProvider = currentUidProvider,
                isDemoProvider = isDemoProvider,
            ) as T
        }
    }
}
