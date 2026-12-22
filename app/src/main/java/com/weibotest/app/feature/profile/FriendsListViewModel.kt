package com.weibotest.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.WeiboUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FriendsListUiState(
    val users: List<WeiboUser> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val errorMessage: String? = null,
    val loadMoreError: String? = null,
)

class FriendsListViewModel(
    private val uid: String,
    private val fans: Boolean,
    private val repository: WeiboRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FriendsListUiState())
    val uiState: StateFlow<FriendsListUiState> = _uiState.asStateFlow()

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
                loadMoreError = null,
            )
        }
        loadJob = viewModelScope.launch {
            runCatching { repository.getFriendsList(uid, page = 1, fans = fans) }
                .onSuccess { list ->
                    val deduped = list.distinctBy(::userKey)
                    _uiState.value = FriendsListUiState(
                        users = deduped,
                        isLoading = false,
                        isLoadingMore = false,
                        hasMore = deduped.isNotEmpty(),
                        errorMessage = null,
                        loadMoreError = null,
                    )
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = err.message ?: "加载失败",
                        )
                    }
                }
        }
    }

    fun loadMore() {
        val snapshot = _uiState.value
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasMore) return
        val nextPage = currentPage + 1
        _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
        loadJob = viewModelScope.launch {
            runCatching { repository.getFriendsList(uid, page = nextPage, fans = fans) }
                .onSuccess { fetched ->
                    val existingKeys = _uiState.value.users.map(::userKey).toHashSet()
                    val newUsers = fetched.filter { existingKeys.add(userKey(it)) }
                    currentPage = nextPage
                    _uiState.update { cur ->
                        cur.copy(
                            users = cur.users + newUsers,
                            isLoadingMore = false,
                            hasMore = newUsers.isNotEmpty(),
                            loadMoreError = null,
                        )
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(
                            isLoadingMore = false,
                            loadMoreError = err.message ?: "加载更多失败",
                        )
                    }
                }
        }
    }

    private fun userKey(user: WeiboUser): String = user.id.ifBlank { user.screenName }

    class Factory(
        private val uid: String,
        private val fans: Boolean,
        private val repository: WeiboRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FriendsListViewModel(uid = uid, fans = fans, repository = repository) as T
        }
    }
}
