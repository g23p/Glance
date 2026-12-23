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
    val postsSinceId: String = "",
    val isLoadingPosts: Boolean = false,
    val isLoadingMorePosts: Boolean = false,
    val postsHasMore: Boolean = false,
    val postsLoadMoreError: String? = null,
    val images: List<ImageWallItem> = emptyList(),
    val imagesSinceId: String = "",
    val isLoadingImages: Boolean = false,
    val isLoadingMoreImages: Boolean = false,
    val imagesHasMore: Boolean = false,
    val imagesLoadMoreError: String? = null,
    val videoPosts: List<WeiboPost> = emptyList(),
    val videosCursor: String = "",
    val isLoadingVideos: Boolean = false,
    val isLoadingMoreVideos: Boolean = false,
    val videosHasMore: Boolean = false,
    val videosLoadMoreError: String? = null,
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
                    runCatching { repository.getUserStatuses(targetUid, page = 1, sinceId = "") }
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
                        .onSuccess { (list, rawNextSinceId) ->
                            val deduped = list.distinctBy { it.id }
                            val nextSinceId = normalizeSinceId(rawNextSinceId)
                            _uiState.update { state ->
                                state.copy(
                                    posts = deduped,
                                    postsPage = 1,
                                    postsSinceId = nextSinceId,
                                    postsHasMore = deduped.isNotEmpty() && nextSinceId.isNotBlank(),
                                    isLoadingPosts = false,
                                    isLoadingMorePosts = false,
                                    postsLoadMoreError = null,
                                )
                            }
                        }
                        .onFailure { err ->
                            if (err is CancellationException) throw err
                            _uiState.update {
                                it.copy(
                                    isLoadingPosts = false,
                                    isLoadingMorePosts = false,
                                    postsHasMore = false,
                                    postsLoadMoreError = err.message ?: "加载微博失败",
                                )
                            }
                        }
                } else {
                    prefetchedPosts?.cancel()
                    loadPosts(resolvedSummary.user.id, page = 1, sinceId = "")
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
            1 -> if (_uiState.value.images.isEmpty() && !_uiState.value.isLoadingImages) {
                loadImageWall(uid, sinceId = "0", append = false)
            }
            2 -> if (_uiState.value.videoPosts.isEmpty() && !_uiState.value.isLoadingVideos) {
                loadVideos(uid, cursor = "", append = false)
            }
        }
    }

    fun retryCurrentTab() {
        val state = _uiState.value
        val uid = state.summary?.user?.id?.takeIf { it.isNotBlank() } ?: run {
            loadProfile()
            return
        }
        when (state.selectedTab) {
            0 -> if (state.posts.isEmpty()) {
                loadPosts(uid, page = 1, sinceId = "")
            } else {
                loadMorePosts()
            }
            1 -> if (state.images.isEmpty()) {
                loadImageWall(uid, sinceId = "0", append = false)
            } else {
                loadMoreImages()
            }
            2 -> if (state.videoPosts.isEmpty()) {
                loadVideos(uid, cursor = "", append = false)
            } else {
                loadMoreVideos()
            }
        }
    }

    fun loadMorePosts() {
        val state = _uiState.value
        val uid = state.summary?.user?.id?.takeIf { it.isNotBlank() } ?: return
        if (state.isLoadingProfile || state.isLoadingPosts || state.isLoadingMorePosts || !state.postsHasMore) {
            return
        }
        loadPosts(uid, page = state.postsPage + 1, sinceId = state.postsSinceId)
    }

    fun loadMoreImages() {
        val state = _uiState.value
        val uid = state.summary?.user?.id?.takeIf { it.isNotBlank() } ?: return
        if (state.isLoadingImages || state.isLoadingMoreImages || !state.imagesHasMore || state.imagesSinceId.isBlank()) {
            return
        }
        loadImageWall(uid, sinceId = state.imagesSinceId, append = true)
    }

    fun loadMoreVideos() {
        val state = _uiState.value
        val uid = state.summary?.user?.id?.takeIf { it.isNotBlank() } ?: return
        if (state.isLoadingVideos || state.isLoadingMoreVideos || !state.videosHasMore || state.videosCursor.isBlank()) {
            return
        }
        loadVideos(uid, cursor = state.videosCursor, append = true)
    }

    private fun loadPosts(uid: String, page: Int, sinceId: String) {
        if (page == 1) {
            _uiState.update {
                it.copy(
                    isLoadingPosts = true,
                    isLoadingMorePosts = false,
                    postsLoadMoreError = null,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isLoadingMorePosts = true,
                    postsLoadMoreError = null,
                )
            }
        }
        viewModelScope.launch {
            runCatching {
                repository.getUserStatuses(uid, page, sinceId)
            }.onSuccess { (list, rawNextSinceId) ->
                val nextSinceId = normalizeSinceId(rawNextSinceId)
                _uiState.update { state ->
                    if (page == 1) {
                        val deduped = list.distinctBy { it.id }
                        state.copy(
                            posts = deduped,
                            postsPage = 1,
                            postsSinceId = nextSinceId,
                            postsHasMore = deduped.isNotEmpty() && nextSinceId.isNotBlank(),
                            isLoadingPosts = false,
                            isLoadingMorePosts = false,
                            postsLoadMoreError = null,
                        )
                    } else {
                        val existing = state.posts.asSequence().map { it.id }.toHashSet()
                        val newPosts = list.filter { existing.add(it.id) }
                        val validNext = nextSinceId.takeIf { it.isNotBlank() && it != sinceId }.orEmpty()
                        state.copy(
                            posts = state.posts + newPosts,
                            postsPage = page,
                            postsSinceId = validNext,
                            postsHasMore = newPosts.isNotEmpty() && validNext.isNotBlank(),
                            isLoadingMorePosts = false,
                            postsLoadMoreError = null,
                        )
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isLoadingPosts = false,
                        isLoadingMorePosts = false,
                        postsLoadMoreError = err.message ?: if (page == 1) "加载微博失败" else "加载更多失败",
                    )
                }
            }
        }
    }

    private fun loadImageWall(uid: String, sinceId: String, append: Boolean) {
        if (append) {
            _uiState.update {
                it.copy(
                    isLoadingMoreImages = true,
                    imagesLoadMoreError = null,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isLoadingImages = true,
                    isLoadingMoreImages = false,
                    imagesLoadMoreError = null,
                )
            }
        }
        viewModelScope.launch {
            runCatching { repository.getUserImageWall(uid, sinceId = sinceId) }
                .onSuccess { (items, rawNextSinceId) ->
                    val nextSinceId = normalizeSinceId(rawNextSinceId)
                    _uiState.update { state ->
                        if (!append) {
                            val deduped = items.distinctBy(::imageKey)
                            state.copy(
                                images = deduped,
                                imagesSinceId = nextSinceId,
                                imagesHasMore = deduped.isNotEmpty() && nextSinceId.isNotBlank(),
                                isLoadingImages = false,
                                isLoadingMoreImages = false,
                                imagesLoadMoreError = null,
                            )
                        } else {
                            val existing = state.images.asSequence().map(::imageKey).toHashSet()
                            val newItems = items.filter { existing.add(imageKey(it)) }
                            val validNext = nextSinceId.takeIf { it.isNotBlank() && it != sinceId }.orEmpty()
                            state.copy(
                                images = state.images + newItems,
                                imagesSinceId = validNext,
                                imagesHasMore = newItems.isNotEmpty() && validNext.isNotBlank(),
                                isLoadingMoreImages = false,
                                imagesLoadMoreError = null,
                            )
                        }
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(
                            isLoadingImages = false,
                            isLoadingMoreImages = false,
                            imagesLoadMoreError = err.message ?: if (append) "加载更多失败" else "加载相册失败",
                        )
                    }
                }
        }
    }

    private fun loadVideos(uid: String, cursor: String, append: Boolean) {
        if (append) {
            _uiState.update {
                it.copy(
                    isLoadingMoreVideos = true,
                    videosLoadMoreError = null,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isLoadingVideos = true,
                    isLoadingMoreVideos = false,
                    videosLoadMoreError = null,
                )
            }
        }
        viewModelScope.launch {
            runCatching { repository.getUserVideos(uid, cursor = cursor) }
                .onSuccess { (items, rawNextCursor) ->
                    val nextCursor = normalizeVideoCursor(rawNextCursor)
                    _uiState.update { state ->
                        if (!append) {
                            val deduped = items.distinctBy { it.id }
                            state.copy(
                                videoPosts = deduped,
                                videosCursor = nextCursor,
                                videosHasMore = deduped.isNotEmpty() && nextCursor.isNotBlank(),
                                isLoadingVideos = false,
                                isLoadingMoreVideos = false,
                                videosLoadMoreError = null,
                            )
                        } else {
                            val existing = state.videoPosts.asSequence().map { it.id }.toHashSet()
                            val newItems = items.filter { existing.add(it.id) }
                            val validNext = nextCursor.takeIf { it.isNotBlank() && it != cursor }.orEmpty()
                            state.copy(
                                videoPosts = state.videoPosts + newItems,
                                videosCursor = validNext,
                                videosHasMore = newItems.isNotEmpty() && validNext.isNotBlank(),
                                isLoadingMoreVideos = false,
                                videosLoadMoreError = null,
                            )
                        }
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(
                            isLoadingVideos = false,
                            isLoadingMoreVideos = false,
                            videosLoadMoreError = err.message ?: if (append) "加载更多失败" else "加载视频失败",
                        )
                    }
                }
        }
    }

    private fun normalizeSinceId(raw: String): String =
        raw.takeIf { it.isNotBlank() && it != "0" }.orEmpty()

    private fun normalizeVideoCursor(raw: String): String =
        raw.takeIf { it.isNotBlank() && it != "0" && it != "-1" }.orEmpty()

    private fun imageKey(item: ImageWallItem): String =
        item.pid.ifBlank { "${item.mid}_${item.thumbUrl}" }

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
