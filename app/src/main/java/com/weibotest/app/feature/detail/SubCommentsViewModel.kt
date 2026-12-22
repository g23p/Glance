package com.weibotest.app.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.WeiboComment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class SubCommentsUiState(
    val rootComment: WeiboComment? = null,
    val subComments: List<WeiboComment> = emptyList(),
    val totalCount: Int = 0,
    val nextCursor: String = "",
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val postAuthorUid: String = "",
)

class SubCommentsViewModel(
    private val rootCommentId: String,
    private val postAuthorUid: String,
    private val initialRoot: WeiboComment?,
    private val repository: WeiboRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SubCommentsUiState(
            rootComment = initialRoot,
            subComments = initialRoot?.subComments.orEmpty(),
            totalCount = initialRoot?.totalSubCountHint?.takeIf { it > 0 }
                ?: initialRoot?.subComments?.size
                ?: 0,
            isLoading = true,
            postAuthorUid = postAuthorUid,
        ),
    )
    val uiState: StateFlow<SubCommentsUiState> = _uiState.asStateFlow()

    private val enterTransitionGate = CompletableDeferred<Unit>()

    init {
        if (initialRoot == null) {
            enterTransitionGate.complete(Unit)
        }
        loadInitial()
    }

    fun onEnterTransitionFinished() {
        enterTransitionGate.complete(Unit)
    }

    private suspend fun awaitEnterTransitionReady() {
        withTimeoutOrNull(420L) {
            enterTransitionGate.await()
        }
    }

    private fun loadInitial() {
        viewModelScope.launch {
            val result = runCatching {
                repository.getComments(
                    targetId = rootCommentId,
                    authorUid = postAuthorUid,
                    flow = 1,
                    fetchLevel = 1,
                    maxId = "0",
                )
            }
            awaitEnterTransitionReady()
            result.onSuccess { page ->
                val resolved = if (page.comments.isNotEmpty()) {
                    page.comments
                } else {
                    initialRoot?.subComments.orEmpty()
                }
                _uiState.update { cur ->
                    cur.copy(
                        subComments = resolved,
                        totalCount = maxOf(page.totalNumber, resolved.size, cur.totalCount),
                        nextCursor = page.nextCursor,
                        hasMore = page.hasMore && page.nextCursor.isNotBlank() && page.nextCursor != "0",
                        isLoading = false,
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update { cur ->
                    cur.copy(
                        isLoading = false,
                        errorMessage = if (cur.subComments.isEmpty()) err.message ?: "加载回复失败" else null,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _uiState.value
        if (snapshot.isLoading ||
            snapshot.isLoadingMore ||
            !snapshot.hasMore ||
            snapshot.nextCursor.isBlank() ||
            snapshot.nextCursor == "0"
        ) {
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            runCatching {
                repository.getComments(
                    targetId = rootCommentId,
                    authorUid = postAuthorUid,
                    flow = 1,
                    fetchLevel = 1,
                    maxId = snapshot.nextCursor,
                )
            }.onSuccess { page ->
                _uiState.update { cur ->
                    val existingIds = cur.subComments.mapTo(HashSet()) { it.id }
                    val merged = cur.subComments + page.comments.filter { it.id !in existingIds }
                    cur.copy(
                        subComments = merged,
                        totalCount = maxOf(page.totalNumber, merged.size, cur.totalCount),
                        nextCursor = page.nextCursor,
                        hasMore = page.hasMore &&
                            page.nextCursor.isNotBlank() &&
                            page.nextCursor != "0" &&
                            page.nextCursor != snapshot.nextCursor,
                        isLoadingMore = false,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    class Factory(
        private val rootCommentId: String,
        private val postAuthorUid: String,
        private val initialRoot: WeiboComment?,
        private val repository: WeiboRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SubCommentsViewModel(
                rootCommentId = rootCommentId,
                postAuthorUid = postAuthorUid,
                initialRoot = initialRoot,
                repository = repository,
            ) as T
        }
    }
}
