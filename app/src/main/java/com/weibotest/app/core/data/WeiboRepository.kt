package com.weibotest.app.core.data

import com.weibotest.app.core.model.ChannelKind
import com.weibotest.app.core.model.CommentPage
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.model.FeedPage
import com.weibotest.app.core.model.HotSearchItem
import com.weibotest.app.core.model.ImageWallItem
import com.weibotest.app.core.model.RichTextParser
import com.weibotest.app.core.model.UserProfileSummary
import com.weibotest.app.core.model.WeiboArticleDetail
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.network.WeiboApiService

class WeiboRepository(
    private val apiService: WeiboApiService,
    private val sessionManager: SessionManager,
) {
    private val isDemo: Boolean
        get() = sessionManager.isDemoMode

    suspend fun getChannels(): List<FeedChannel> {
        if (isDemo) return DemoWeiboData.demoChannels
        val uid = sessionManager.currentUid
        val remote = apiService.getAllGroups(uid)
        if (remote.isNotEmpty()) return remote
        return fallbackChannels(uid)
    }

    fun fallbackChannels(uid: String): List<FeedChannel> {
        val list = mutableListOf(
            FeedChannel("102803", "热门微博", "频道推荐", type = "8888", containerId = "102803", kind = ChannelKind.CHANNEL),
        )
        if (uid.isNotBlank()) {
            list.add(0, FeedChannel("11000$uid", "全部关注", "默认分组", kind = ChannelKind.GROUP))
            list += FeedChannel("favorites_$uid", "我的收藏", "个人列表", kind = ChannelKind.FAVORITES)
            list += FeedChannel("liked_$uid", "我赞过的", "个人列表", kind = ChannelKind.LIKED)
        }
        return list
    }

    suspend fun getFeed(
        channel: FeedChannel,
        cursor: String = "",
        page: Int = 1,
    ): FeedPage {
        if (isDemo) return DemoWeiboData.getFeedPage(channel)
        return apiService.fetchFeed(
            channel = channel,
            currentUid = sessionManager.currentUid,
            cursor = cursor,
            page = page,
        )
    }

    suspend fun getPostDetail(idOrMblogid: String): WeiboPost {
        if (isDemo) return DemoWeiboData.getPostById(idOrMblogid)
        return apiService.getStatusDetail(idOrMblogid)
    }

    suspend fun expandLongText(post: WeiboPost): WeiboPost {
        if (isDemo) return DemoWeiboData.getPostById(post.id)
        val longTextData = apiService.getLongTextData(post.id)
        if (longTextData.longTextContent.isBlank()) return post.copy(isLongTextLoaded = true)
        return post.copy(
            rawText = longTextData.longTextContent,
            segments = RichTextParser.parse(
                htmlText = longTextData.longTextContent,
                urlStruct = longTextData.urlStruct,
                omitVideoLinks = post.allVideos.isNotEmpty(),
            ),
            isLongTextLoaded = true,
        )
    }

    suspend fun refreshVideoUrl(postId: String, videoId: String = ""): String {
        if (isDemo) return ""
        val detail = apiService.getStatusDetail(postId)
        if (videoId.isNotBlank()) {
            detail.allVideos.firstOrNull { it.id == videoId }
                ?.playUrl
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        return detail.allVideos.firstOrNull()?.playUrl.orEmpty()
    }

    suspend fun getEditHistory(mid: String, page: Int = 1): List<WeiboPost> {
        if (isDemo) return if (page == 1) DemoWeiboData.getEditHistory(mid) else emptyList()
        return apiService.getEditHistory(mid, page)
    }

    suspend fun getComments(
        targetId: String,
        authorUid: String,
        flow: Int = 0,
        fetchLevel: Int = 0,
        maxId: String = "",
    ): CommentPage {
        if (isDemo) return DemoWeiboData.getComments(targetId)
        return apiService.getComments(
            targetId = targetId,
            authorUid = authorUid,
            flow = flow,
            fetchLevel = fetchLevel,
            maxId = maxId,
        )
    }

    suspend fun getReposts(idOrMblogid: String, page: Int = 1): List<WeiboPost> {
        if (isDemo) return DemoWeiboData.demoPosts.take(2)
        return apiService.getRepostTimeline(idOrMblogid, page)
    }

    suspend fun getLikes(idstr: String, page: Int = 1): List<WeiboUser> {
        if (isDemo) return DemoWeiboData.demoUsers
        return apiService.getLikeShow(idstr, page)
    }

    suspend fun getHotSearch(): List<HotSearchItem> {
        if (isDemo) return DemoWeiboData.demoHotSearch
        return apiService.getSearchBand()
    }

    suspend fun getSearchSuggestions(query: String): Pair<List<String>, List<WeiboUser>> {
        if (isDemo) {
            val q = DemoWeiboData.demoHotSearch
                .map { it.word }
                .filter { it.contains(query, ignoreCase = true) }
            val u = DemoWeiboData.demoUsers.filter { it.screenName.contains(query, ignoreCase = true) }
            return q to u
        }
        return apiService.getSearchSuggestions(query)
    }

    suspend fun searchStatuses(
        query: String,
        page: Int = 1,
        onlyFollowing: Boolean = false,
        onlyOriginal: Boolean = false,
    ): List<WeiboPost> {
        if (isDemo) {
            if (page > 1) return emptyList()
            return DemoWeiboData.demoPosts.filter { post ->
                val matchesQuery = post.rawText.contains(query, ignoreCase = true) ||
                    post.author.screenName.contains(query, ignoreCase = true) ||
                    query.isBlank()
                val matchesFollow = !onlyFollowing || post.author.following
                val matchesOri = !onlyOriginal || post.retweetedPost == null
                matchesQuery && matchesFollow && matchesOri
            }
        }
        return apiService.searchStatuses(query, page, onlyFollowing, onlyOriginal)
    }

    suspend fun searchUsers(query: String, page: Int = 1): List<WeiboUser> {
        if (isDemo) {
            if (page > 1) return emptyList()
            return DemoWeiboData.demoUsers.filter {
                it.screenName.contains(query, ignoreCase = true) ||
                    it.description.contains(query, ignoreCase = true)
            }
        }
        return apiService.searchUsers(query, page)
    }

    suspend fun getProfileSummary(uid: String = "", screenName: String = ""): UserProfileSummary {
        if (isDemo) return DemoWeiboData.getProfile(uid, screenName)
        val summary = apiService.getProfileSummary(uid, screenName)
        if (summary.user.id == sessionManager.currentUid) {
            sessionManager.updateAccountMeta(
                uid = summary.user.id,
                screenName = summary.user.screenName,
                avatarUrl = summary.user.avatarUrl,
            )
        }
        return summary
    }

    suspend fun getUserStatuses(
        uid: String,
        page: Int = 1,
        sinceId: String = "",
    ): Pair<List<WeiboPost>, String> {
        if (isDemo) {
            if (page > 1) return emptyList<WeiboPost>() to ""
            return DemoWeiboData.demoPosts.filter { it.author.id == uid }.ifEmpty { DemoWeiboData.demoPosts } to ""
        }
        return apiService.getUserStatuses(uid, page, sinceId)
    }

    suspend fun getUserImageWall(uid: String, sinceId: String = "0"): Pair<List<ImageWallItem>, String> {
        if (isDemo) return DemoWeiboData.getImageWall() to ""
        return apiService.getUserImageWall(uid, sinceId)
    }

    suspend fun getUserVideos(uid: String, cursor: String = ""): Pair<List<WeiboPost>, String> {
        if (isDemo) {
            val videoPosts = DemoWeiboData.demoPosts.filter { it.video != null || it.retweetedPost?.video != null }
            return videoPosts to ""
        }
        return apiService.getUserVideos(uid, cursor)
    }

    suspend fun getFriendsList(uid: String, page: Int = 1, fans: Boolean): List<WeiboUser> {
        if (isDemo) return if (page > 1) emptyList() else DemoWeiboData.demoUsers
        return apiService.getFriendsList(uid, page, fans)
    }

    suspend fun getArticleDetail(articleId: String, pageUrl: String = ""): WeiboArticleDetail {
        if (isDemo) return DemoWeiboData.getArticleDetail(articleId)
        return apiService.getArticleDetail(articleId, pageUrl)
    }

    suspend fun resolveShortUrl(shortUrl: String): String {
        if (isDemo) return shortUrl
        return apiService.resolveShortUrl(shortUrl)
    }
}
