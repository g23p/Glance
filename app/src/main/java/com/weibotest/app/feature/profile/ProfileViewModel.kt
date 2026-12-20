package com.weibotest.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.ImageWallItem
import com.weibotest.app.core.model.UserProfileSummary
import com.weibotest.app.core.model.WeiboPost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val summary: UserProfileSummary? = null,
    val isLoadingProfile: Boolean = true,
    val selectedTab: Int = 0, // 0 = 微博, 1 = 相册, 2 = 视频
    val posts: List<WeiboPost> = emptyList(),
    val postsPage: Int = 1,
    val isLoadingPosts: Boolean = false,
    val images: List<ImageWallItem> = emptyList(),
    val isLoadingImages: Boolean = false,
    val videoPosts: List<WeiboPost> = emptyList(),
    val isLoadingVideos: Boolean = false,
    val errorMessage: String? = null,
)

class ProfileViewModel(
    private val targetUid: String,
    private val targetScreenName: String,
    private val repository: WeiboRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        loadProfile()
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingProfile = true, errorMessage = null) }
            runCatching {
                repository.getProfileSummary(uid = targetUid, screenName = targetScreenName)
            }.onSuccess { summary ->
                _uiState.update { it.copy(summary = summary, isLoadingProfile = false) }
                loadPosts(summary.user.id, page = 1)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingProfile = false,
                        errorMessage = err.message ?: "加载用户主页失败",
                    )
                }
            }
        }
    }

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab) }
        val uid = _uiState.value.summary?.user?.id ?: return
        when (tab) {
            1 -> if (_uiState.value.images.isEmpty()) loadImageWall(uid)
            2 -> if (_uiState.value.videoPosts.isEmpty()) loadVideos(uid)
        }
    }

    fun loadMorePosts() {
        val state = _uiState.value
        val uid = state.summary?.user?.id ?: return
        if (state.isLoadingPosts) return
        loadPosts(uid, page = state.postsPage + 1)
    }

    private fun loadPosts(uid: String, page: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPosts = true) }
            runCatching {
                repository.getUserStatuses(uid, page)
            }.onSuccess { list ->
                _uiState.update { state ->
                    val merged = if (page == 1) {
                        list
                    } else {
                        val existing = state.posts.asSequence().map { it.id }.toHashSet()
                        state.posts + list.filterNot { it.id in existing }
                    }
                    state.copy(
                        posts = merged,
                        postsPage = page,
                        isLoadingPosts = false,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingPosts = false) }
            }
        }
    }

    private fun loadImageWall(uid: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImages = true) }
            runCatching { repository.getUserImageWall(uid) }
                .onSuccess { (items, _) ->
                    _uiState.update { it.copy(images = items, isLoadingImages = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingImages = false) }
                }
        }
    }

    private fun loadVideos(uid: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingVideos = true) }
            runCatching { repository.getUserVideos(uid) }
                .onSuccess { (items, _) ->
                    _uiState.update { it.copy(videoPosts = items, isLoadingVideos = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingVideos = false) }
                }
        }
    }

    class Factory(
        private val targetUid: String,
        private val targetScreenName: String,
        private val repository: WeiboRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(targetUid, targetScreenName, repository) as T
        }
    }
}
