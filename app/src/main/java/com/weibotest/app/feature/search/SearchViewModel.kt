package com.weibotest.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.HotSearchItem
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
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
    val userResults: List<WeiboUser> = emptyList(),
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
        _uiState.update {
            it.copy(
                query = "",
                submittedQuery = "",
                isSearchExpanded = false,
                statusResults = emptyList(),
                userResults = emptyList(),
                suggestedQueries = emptyList(),
                suggestedUsers = emptyList(),
                errorMessage = null,
            )
        }
    }

    fun submitSearch(rawQuery: String = _uiState.value.query) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return
        _uiState.update {
            it.copy(
                query = q,
                submittedQuery = q,
                isSearchExpanded = false,
                isSearching = true,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            val state = _uiState.value
            if (state.selectedTab == 0) {
                runCatching {
                    repository.searchStatuses(
                        query = q,
                        page = 1,
                        onlyFollowing = state.onlyFollowing,
                        onlyOriginal = state.onlyOriginal,
                    )
                }.onSuccess { posts ->
                    _uiState.update { it.copy(statusResults = posts, isSearching = false) }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(isSearching = false, errorMessage = err.message ?: "搜索失败")
                    }
                }
            } else {
                runCatching {
                    repository.searchUsers(query = q, page = 1)
                }.onSuccess { users ->
                    _uiState.update { it.copy(userResults = users, isSearching = false) }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(isSearching = false, errorMessage = err.message ?: "搜索用户失败")
                    }
                }
            }
        }
    }

    fun selectTab(tabIndex: Int) {
        _uiState.update { it.copy(selectedTab = tabIndex) }
        val q = _uiState.value.submittedQuery
        if (q.isNotBlank()) {
            submitSearch(q)
        }
    }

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
