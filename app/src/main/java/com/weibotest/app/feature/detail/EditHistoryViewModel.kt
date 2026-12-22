package com.weibotest.app.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.WeiboPost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditHistoryUiState(
    val versions: List<WeiboPost> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
)

class EditHistoryViewModel(
    private val postId: String,
    private val repository: WeiboRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditHistoryUiState())
    val uiState: StateFlow<EditHistoryUiState> = _uiState.asStateFlow()

    private var currentPage = 1
    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        currentPage = 1
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                errorMessage = null,
            )
        }
        loadJob = viewModelScope.launch {
            runCatching { repository.getEditHistory(postId, page = 1) }
                .onSuccess { list ->
                    _uiState.value = EditHistoryUiState(
                        versions = list,
                        isLoading = false,
                        isLoadingMore = false,
                        hasMore = list.size >= PAGE_SIZE_HINT,
                        errorMessage = null,
                    )
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = err.message ?: "加载编辑历史失败",
                        )
                    }
                }
        }
    }

    fun loadMore() {
        val snapshot = _uiState.value
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasMore) return
        val nextPage = currentPage + 1
        _uiState.update { it.copy(isLoadingMore = true) }
        loadJob = viewModelScope.launch {
            runCatching { repository.getEditHistory(postId, page = nextPage) }
                .onSuccess { fetched ->
                    val existingKeys = _uiState.value.versions.map(::versionDedupKey).toHashSet()
                    val newItems = fetched.filter { existingKeys.add(versionDedupKey(it)) }
                    currentPage = nextPage
                    _uiState.update { cur ->
                        cur.copy(
                            versions = cur.versions + newItems,
                            isLoadingMore = false,
                            hasMore = newItems.isNotEmpty() && fetched.size >= PAGE_SIZE_HINT,
                        )
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
        }
    }

    private fun versionDedupKey(post: WeiboPost): String =
        "${post.id}_${post.editedAtDisplay}_${post.createdAtRaw}_${post.rawText.hashCode()}"

    private companion object {
        const val PAGE_SIZE_HINT = 10
    }

    class Factory(
        private val postId: String,
        private val repository: WeiboRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditHistoryViewModel(postId = postId, repository = repository) as T
        }
    }
}
