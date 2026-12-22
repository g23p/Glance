package com.weibotest.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.ImageWallItem
import com.weibotest.app.core.model.UserProfileSummary
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
    private val initialUser: WeiboUser? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProfileUiState(
            summary = initialUser?.let {
                UserProfileSummary(
                    user = it,
                    ipLocation = "",
                    joinedAt = "",
                    labels = emptyList(),
                )
            },
            isLoadingProfile = true,
            isLoadingPosts = initialUser != null,
        ),
    )
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val enterTransitionGate = CompletableDeferred<Unit>()

    init {
        if (initialUser == null) {
            enterTransitionGate.complete(Unit)
        }
        loadProfile()
    }

    fun onEnterTransitionFinished() {
        enterTransitionGate.complete(Unit)
    }

    private suspend fun awaitEnterTransitionReady() {
        withTimeoutOrNull(340L) {
            enterTransitionGate.await()
        }
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingProfile = true, errorMessage = null) }
            val prefetchedPosts = if (targetUid.isNotBlank()) {
                async {
                    runCatching { repository.getUserStatuses(targetUid, page = 1) }
                }
            } else {
                null
            }
            val profileResult = runCatching {
                repository.getProfileSummary(uid = targetUid, screenName = targetScreenName)
            }
            awaitEnterTransitionReady()

            profileResult.onSuccess { summary ->
                val resolvedSummary = if (
                    initialUser != null &&
                    summary.user.avatarUrl.isBlank() &&
                    initialUser.avatarUrl.isNotBlank() &&
                    (summary.user.id == initialUser.id || summary.user.screenName == initialUser.screenName)
                ) {
                    summary.copy(
                        user = summary.user.copy(
                            avatarUrl = initialUser.avatarUrl,
                            avatarHdUrl = initialUser.avatarHdUrl.ifBlank { initialUser.avatarUrl },
                        ),
                    )
                } else {
                    summary
                }
                _uiState.update { it.copy(summary = resolvedSummary, isLoadingProfile = false) }
                if (prefetchedPosts != null && resolvedSummary.user.id == targetUid) {
                    prefetchedPosts.await()
                        .onSuccess { list ->
                            _uiState.update { state ->
                                state.copy(
                                    posts = list,
                                    postsPage = 1,
                                    isLoadingPosts = false,
                                )
                            }
                        }
                        .onFailure { err ->
                            if (err is CancellationException) throw err
                            _uiState.update { it.copy(isLoadingPosts = false) }
                        }
                } else {
                    prefetchedPosts?.cancel()
                    loadPosts(resolvedSummary.user.id, page = 1)
                }
            }.onFailure { err ->
                prefetchedPosts?.cancel()
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isLoadingProfile = false,
                        isLoadingPosts = false,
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
        private val initialUser: WeiboUser? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(targetUid, targetScreenName, repository, initialUser) as T
        }
    }
}
