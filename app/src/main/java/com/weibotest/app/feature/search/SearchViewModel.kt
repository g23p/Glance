package com.weibotest.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.HotSearchItem
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val submittedQuery: String = "",
    val isSearchExpanded: Boolean = false,
    val hotItems: List<HotSearchItem> = emptyList(),
    val isLoadingHot: Boolean = false,
    val suggestedQueries: List<String> = emptyList(),
    val suggestedUsers: List<WeiboUser> = emptyList(),
    val selectedTab: Int = 0, // 0 = 实时微博, 1 = 用户
    val onlyFollowing: Boolean = false,
    val onlyOriginal: Boolean = false,
    val statusResults: List<WeiboPost> = emptyList(),
    val statusPage: Int = 1,
    val isLoadingMoreStatuses: Boolean = false,
    val hasMoreStatuses: Boolean = false,
    val statusLoadMoreError: String? = null,
    val userResults: List<WeiboUser> = emptyList(),
    val userPage: Int = 1,
    val isLoadingMoreUsers: Boolean = false,
    val hasMoreUsers: Boolean = false,
    val userLoadMoreError: String? = null,
    val statusScrollResetSeq: Int = 0,
    val userScrollResetSeq: Int = 0,
    val isSearching: Boolean = false,
    val errorMessage: String? = null,
)

class SearchViewModel(
    private val repository: WeiboRepository,
    initialQuery: String = "",
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState(query = initialQuery))
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var suggestJob: Job? = null
    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var loadedStatusKey: String = ""
    private var loadedUserKey: String = ""

    init {
        loadHotSearch()
        if (initialQuery.isNotBlank()) {
            submitSearch(initialQuery)
        }
    }

    fun loadHotSearch() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHot = true) }
            runCatching { repository.getHotSearch() }
                .onSuccess { items ->
                    _uiState.update { it.copy(hotItems = items, isLoadingHot = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingHot = false) }
                }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        suggestJob?.cancel()
        if (newQuery.isBlank()) {
            _uiState.update {
                it.copy(
                    suggestedQueries = emptyList(),
                    suggestedUsers = emptyList(),
                )
            }
            return
        }
        suggestJob = viewModelScope.launch {
            delay(250)
            runCatching { repository.getSearchSuggestions(newQuery) }
                .onSuccess { (queries, users) ->
                    _uiState.update {
                        it.copy(suggestedQueries = queries, suggestedUsers = users)
                    }
                }
        }
    }

    fun setSearchExpanded(expanded: Boolean) {
        _uiState.update { it.copy(isSearchExpanded = expanded) }
    }

    fun clearSearch() {
        searchJob?.cancel()
        loadMoreJob?.cancel()
        loadedStatusKey = ""
        loadedUserKey = ""
        _uiState.update {
            it.copy(
                query = "",
                submittedQuery = "",
                isSearchExpanded = false,
                statusResults = emptyList(),
                statusPage = 1,
                isLoadingMoreStatuses = false,
                hasMoreStatuses = false,
                statusLoadMoreError = null,
                userResults = emptyList(),
                userPage = 1,
                isLoadingMoreUsers = false,
                hasMoreUsers = false,
                userLoadMoreError = null,
                statusScrollResetSeq = it.statusScrollResetSeq + 1,
                userScrollResetSeq = it.userScrollResetSeq + 1,
                suggestedQueries = emptyList(),
                suggestedUsers = emptyList(),
                isSearching = false,
                errorMessage = null,
            )
        }
    }

    fun submitSearch(rawQuery: String = _uiState.value.query) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        loadMoreJob?.cancel()
        val prev = _uiState.value
        val isNewQuery = q != prev.submittedQuery
        if (isNewQuery) {
            loadedStatusKey = ""
            loadedUserKey = ""
        }
        val activeTab = prev.selectedTab
        val onlyFollowing = prev.onlyFollowing
        val onlyOriginal = prev.onlyOriginal
        val resetStatusScroll = activeTab == 0 || isNewQuery
        val resetUserScroll = activeTab == 1 || isNewQuery
        _uiState.update {
            it.copy(
                query = q,
                submittedQuery = q,
                isSearchExpanded = false,
                isSearching = true,
                errorMessage = null,
                statusResults = if (isNewQuery) emptyList() else it.statusResults,
                statusPage = if (activeTab == 0 || isNewQuery) 1 else it.statusPage,
                isLoadingMoreStatuses = false,
                hasMoreStatuses = if (activeTab == 0 || isNewQuery) false else it.hasMoreStatuses,
                statusLoadMoreError = if (activeTab == 0 || isNewQuery) null else it.statusLoadMoreError,
                statusScrollResetSeq = if (resetStatusScroll) it.statusScrollResetSeq + 1 else it.statusScrollResetSeq,
                userResults = if (isNewQuery) emptyList() else it.userResults,
                userPage = if (activeTab == 1 || isNewQuery) 1 else it.userPage,
                isLoadingMoreUsers = false,
                hasMoreUsers = if (activeTab == 1 || isNewQuery) false else it.hasMoreUsers,
                userLoadMoreError = if (activeTab == 1 || isNewQuery) null else it.userLoadMoreError,
                userScrollResetSeq = if (resetUserScroll) it.userScrollResetSeq + 1 else it.userScrollResetSeq,
            )
        }
        searchJob = viewModelScope.launch {
            if (activeTab == 0) {
                runCatching {
                    repository.searchStatuses(
                        query = q,
                        page = 1,
                        onlyFollowing = onlyFollowing,
                        onlyOriginal = onlyOriginal,
                    )
                }.onSuccess { posts ->
                    val deduped = posts.distinctBy { it.id }
                    loadedStatusKey = statusQueryKey(q, onlyFollowing, onlyOriginal)
                    _uiState.update {
                        it.copy(
                            statusResults = deduped,
                            statusPage = 1,
                            isLoadingMoreStatuses = false,
                            hasMoreStatuses = deduped.isNotEmpty(),
                            statusLoadMoreError = null,
                            isSearching = false,
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(isSearching = false, errorMessage = err.message ?: "搜索失败")
                    }
                }
            } else {
                runCatching {
                    repository.searchUsers(query = q, page = 1)
                }.onSuccess { users ->
                    val deduped = users.distinctBy(::userKey)
                    loadedUserKey = q
                    _uiState.update {
                        it.copy(
                            userResults = deduped,
                            userPage = 1,
                            isLoadingMoreUsers = false,
                            hasMoreUsers = deduped.isNotEmpty(),
                            userLoadMoreError = null,
                            isSearching = false,
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(isSearching = false, errorMessage = err.message ?: "搜索用户失败")
                    }
                }
            }
        }
    }

    fun loadMoreStatuses() {
        val state = _uiState.value
        val q = state.submittedQuery
        if (q.isBlank() || state.isSearching || state.isLoadingMoreStatuses || !state.hasMoreStatuses) return
        val onlyFollowing = state.onlyFollowing
        val onlyOriginal = state.onlyOriginal
        val requestKey = statusQueryKey(q, onlyFollowing, onlyOriginal)
        val nextPage = state.statusPage + 1
        _uiState.update { it.copy(isLoadingMoreStatuses = true, statusLoadMoreError = null) }
        loadMoreJob = viewModelScope.launch {
            runCatching {
                repository.searchStatuses(
                    query = q,
                    page = nextPage,
                    onlyFollowing = onlyFollowing,
                    onlyOriginal = onlyOriginal,
                )
            }.onSuccess { fetched ->
                val cur = _uiState.value
                if (statusQueryKey(cur.submittedQuery, cur.onlyFollowing, cur.onlyOriginal) != requestKey) {
                    return@onSuccess
                }
                val existingIds = cur.statusResults.asSequence().map { it.id }.toHashSet()
                val newPosts = fetched.filter { existingIds.add(it.id) }
                _uiState.update {
                    it.copy(
                        statusResults = it.statusResults + newPosts,
                        statusPage = nextPage,
                        isLoadingMoreStatuses = false,
                        hasMoreStatuses = newPosts.isNotEmpty(),
                        statusLoadMoreError = null,
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isLoadingMoreStatuses = false,
                        statusLoadMoreError = err.message ?: "加载更多失败",
                    )
                }
            }
        }
    }

    fun loadMoreUsers() {
        val state = _uiState.value
        val q = state.submittedQuery
        if (q.isBlank() || state.isSearching || state.isLoadingMoreUsers || !state.hasMoreUsers) return
        val nextPage = state.userPage + 1
        _uiState.update { it.copy(isLoadingMoreUsers = true, userLoadMoreError = null) }
        loadMoreJob = viewModelScope.launch {
            runCatching {
                repository.searchUsers(query = q, page = nextPage)
            }.onSuccess { fetched ->
                val cur = _uiState.value
                if (cur.submittedQuery != q) return@onSuccess
                val existingKeys = cur.userResults.asSequence().map(::userKey).toHashSet()
                val newUsers = fetched.filter { existingKeys.add(userKey(it)) }
                _uiState.update {
                    it.copy(
                        userResults = it.userResults + newUsers,
                        userPage = nextPage,
                        isLoadingMoreUsers = false,
                        hasMoreUsers = newUsers.isNotEmpty(),
                        userLoadMoreError = null,
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isLoadingMoreUsers = false,
                        userLoadMoreError = err.message ?: "加载更多失败",
                    )
                }
            }
        }
    }

    fun selectTab(tabIndex: Int) {
        if (_uiState.value.selectedTab == tabIndex) return
        loadMoreJob?.cancel()
        _uiState.update {
            it.copy(
                selectedTab = tabIndex,
                isLoadingMoreStatuses = false,
                isLoadingMoreUsers = false,
                errorMessage = null,
            )
        }
        val state = _uiState.value
        val q = state.submittedQuery
        if (q.isNotBlank()) {
            val needsLoad = if (tabIndex == 0) {
                loadedStatusKey != statusQueryKey(q, state.onlyFollowing, state.onlyOriginal)
            } else {
                loadedUserKey != q
            }
            if (needsLoad) {
                submitSearch(q)
            }
        }
    }

    private fun statusQueryKey(query: String, onlyFollowing: Boolean, onlyOriginal: Boolean): String =
        "$query|$onlyFollowing|$onlyOriginal"

    private fun userKey(user: WeiboUser): String = user.id.ifBlank { user.screenName }

    fun toggleOnlyFollowing() {
        _uiState.update { it.copy(onlyFollowing = !it.onlyFollowing) }
        if (_uiState.value.submittedQuery.isNotBlank()) submitSearch()
    }

    fun toggleOnlyOriginal() {
        _uiState.update { it.copy(onlyOriginal = !it.onlyOriginal) }
        if (_uiState.value.submittedQuery.isNotBlank()) submitSearch()
    }

    class Factory(
        private val repository: WeiboRepository,
        private val initialQuery: String = "",
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SearchViewModel(repository, initialQuery) as T
        }
    }
}
