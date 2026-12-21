package com.weibotest.app.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.WeiboComment
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class DetailUiState(
    val post: WeiboPost? = null,
    val isLoadingPost: Boolean = true,
    val selectedTab: Int = 0, // 0 = 评论, 1 = 转发, 2 = 赞
    val commentFlow: Int = 0, // 0 = 热度, 1 = 时间
    val comments: List<WeiboComment> = emptyList(),
    val commentsTotal: Int = 0,
    val commentsNextCursor: String = "",
    val commentsHasMore: Boolean = false,
    val isLoadingComments: Boolean = false,
    val reposts: List<WeiboPost> = emptyList(),
    val isLoadingReposts: Boolean = false,
    val likes: List<WeiboUser> = emptyList(),
    val isLoadingLikes: Boolean = false,
    val errorMessage: String? = null,
)

class DetailViewModel(
    private val postId: String,
    private val initialPost: WeiboPost?,
    private val repository: WeiboRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DetailUiState(
            post = initialPost,
            isLoadingPost = initialPost == null,
            isLoadingComments = true,
        ),
    )
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val enterTransitionGate = CompletableDeferred<Unit>()
    private var commentsJob: Job? = null

    init {
        if (initialPost == null) {
            enterTransitionGate.complete(Unit)
        }
        loadDetailAndComments()
    }

    fun onEnterTransitionFinished() {
        enterTransitionGate.complete(Unit)
    }

    private suspend fun awaitEnterTransitionReady() {
        withTimeoutOrNull(420L) {
            enterTransitionGate.await()
        }
    }

    private fun loadDetailAndComments() {
        viewModelScope.launch {
            val prefetchedComments = initialPost
                ?.takeIf { it.id.isNotBlank() && it.author.id.isNotBlank() }
                ?.let { cached ->
                    async {
                        runCatching {
                            repository.getComments(
                                targetId = cached.id,
                                authorUid = cached.author.id,
                                flow = 0,
                                fetchLevel = 0,
                                maxId = "",
                            )
                        }
                    }
                }
            val detailResult = runCatching { repository.getPostDetail(postId) }
            awaitEnterTransitionReady()

            detailResult.onSuccess { fullPost ->
                val resolvedPost = if (
                    initialPost != null &&
                    fullPost.author.id == initialPost.author.id &&
                    fullPost.author.avatarUrl.isBlank()
                ) {
                    fullPost.copy(
                        author = fullPost.author.copy(
                            avatarUrl = initialPost.author.avatarUrl,
                            avatarHdUrl = initialPost.author.avatarHdUrl,
                        ),
                    )
                } else {
                    fullPost
                }
                _uiState.update { it.copy(post = resolvedPost, isLoadingPost = false) }

                if (prefetchedComments != null && resolvedPost.id == initialPost.id && _uiState.value.commentFlow == 0) {
                    val commentsResult = prefetchedComments.await()
                    commentsResult.onSuccess { page ->
                        _uiState.update { state ->
                            if (state.commentFlow != 0) {
                                state
                            } else {
                                state.copy(
                                    comments = page.comments,
                                    commentsTotal = page.totalNumber.coerceAtLeast(page.comments.size),
                                    commentsNextCursor = page.nextCursor,
                                    commentsHasMore = page.hasMore,
                                    isLoadingComments = false,
                                )
                            }
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        _uiState.update { state ->
                            if (state.commentFlow != 0) state else state.copy(isLoadingComments = false)
                        }
                    }
                } else {
                    prefetchedComments?.cancel()
                    loadComments(resolvedPost.id, resolvedPost.author.id, refresh = true)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val fallback = _uiState.value.post
                _uiState.update {
                    it.copy(
                        isLoadingPost = false,
                        isLoadingComments = if (fallback == null) false else it.isLoadingComments,
                        errorMessage = if (fallback == null) err.message ?: "加载详情失败" else null,
                    )
                }
                if (fallback != null && prefetchedComments != null && _uiState.value.commentFlow == 0) {
                    prefetchedComments.await().onSuccess { page ->
                        _uiState.update { state ->
                            if (state.commentFlow != 0) {
                                state
                            } else {
                                state.copy(
                                    comments = page.comments,
                                    commentsTotal = page.totalNumber.coerceAtLeast(page.comments.size),
                                    commentsNextCursor = page.nextCursor,
                                    commentsHasMore = page.hasMore,
                                    isLoadingComments = false,
                                )
                            }
                        }
                    }.onFailure { cErr ->
                        if (cErr is CancellationException) throw cErr
                        _uiState.update { state ->
                            if (state.commentFlow != 0) state else state.copy(isLoadingComments = false)
                        }
                    }
                } else if (fallback != null) {
                    prefetchedComments?.cancel()
                    loadComments(fallback.id, fallback.author.id, refresh = true)
                } else {
                    prefetchedComments?.cancel()
                }
            }
        }
    }

    fun selectTab(tabIndex: Int) {
        _uiState.update { it.copy(selectedTab = tabIndex) }
        val post = _uiState.value.post ?: return
        when (tabIndex) {
            1 -> if (_uiState.value.reposts.isEmpty()) loadReposts(post.mblogid.ifBlank { post.id })
            2 -> if (_uiState.value.likes.isEmpty()) loadLikes(post.id)
        }
    }

    fun switchCommentFlow(flow: Int) {
        if (_uiState.value.commentFlow == flow) return
        commentsJob?.cancel()
        _uiState.update {
            it.copy(
                commentFlow = flow,
                comments = emptyList(),
                commentsNextCursor = "",
                commentsHasMore = false,
                isLoadingComments = true,
            )
        }
        val post = _uiState.value.post ?: return
        loadComments(post.id, post.author.id, refresh = true)
    }

    fun loadMoreComments() {
        val state = _uiState.value
        val post = state.post ?: return
        if (state.isLoadingComments || !state.commentsHasMore) return
        loadComments(post.id, post.author.id, refresh = false)
    }

    private fun loadComments(targetId: String, authorUid: String, refresh: Boolean) {
        if (refresh) {
            commentsJob?.cancel()
        }
        val requestedFlow = _uiState.value.commentFlow
        val cursor = if (refresh) "" else _uiState.value.commentsNextCursor
        commentsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingComments = true) }
            runCatching {
                repository.getComments(
                    targetId = targetId,
                    authorUid = authorUid,
                    flow = requestedFlow,
                    fetchLevel = 0,
                    maxId = cursor,
                )
            }.onSuccess { page ->
                if (_uiState.value.commentFlow != requestedFlow) return@onSuccess
                _uiState.update { state ->
                    val merged = if (refresh) {
                        page.comments
                    } else {
                        val existing = state.comments.asSequence().map { it.id }.toHashSet()
                        state.comments + page.comments.filterNot { it.id in existing }
                    }
                    state.copy(
                        comments = merged,
                        commentsTotal = page.totalNumber.coerceAtLeast(merged.size),
                        commentsNextCursor = page.nextCursor,
                        commentsHasMore = page.hasMore,
                        isLoadingComments = false,
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                if (_uiState.value.commentFlow != requestedFlow) return@onFailure
                _uiState.update { it.copy(isLoadingComments = false) }
            }
        }
    }

    private fun loadReposts(idOrMblogid: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingReposts = true) }
            runCatching {
                repository.getReposts(idOrMblogid)
            }.onSuccess { list ->
                _uiState.update { it.copy(reposts = list, isLoadingReposts = false) }
            }.onFailure {
                _uiState.update { it.copy(isLoadingReposts = false) }
            }
        }
    }

    private fun loadLikes(idstr: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLikes = true) }
            runCatching {
                repository.getLikes(idstr)
            }.onSuccess { list ->
                _uiState.update { it.copy(likes = list, isLoadingLikes = false) }
            }.onFailure {
                _uiState.update { it.copy(isLoadingLikes = false) }
            }
        }
    }

    class Factory(
        private val postId: String,
        private val initialPost: WeiboPost?,
        private val repository: WeiboRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DetailViewModel(postId, initialPost, repository) as T
        }
    }
}
