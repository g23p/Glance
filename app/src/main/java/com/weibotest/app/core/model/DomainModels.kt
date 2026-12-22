package com.weibotest.app.core.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class ChannelKind {
    GROUP,
    CHANNEL,
    FAVORITES,
    LIKED,
}

@Immutable
@Serializable
data class FeedChannel(
    val gid: String,
    val title: String,
    val category: String,
    val type: String = "",
    val containerId: String = "",
    val kind: ChannelKind = ChannelKind.GROUP,
)

@Immutable
@Serializable
data class WeiboUser(
    val id: String,
    val screenName: String,
    val avatarUrl: String,
    val avatarHdUrl: String,
    val verified: Boolean = false,
    val verifiedType: Int = -1,
    val verifiedReason: String = "",
    val description: String = "",
    val location: String = "",
    val gender: String = "",
    val followersCount: Long = 0L,
    val followersCountText: String = "",
    val friendsCount: Long = 0L,
    val statusesCount: Long = 0L,
    val following: Boolean = false,
    val followMe: Boolean = false,
    val coverImageUrl: String = "",
)

@Serializable
enum class MediaKind {
    IMAGE,
    GIF,
    LIVE_PHOTO,
}

@Immutable
@Serializable
data class WeiboImage(
    val picId: String,
    val thumbUrl: String,
    val largeUrl: String,
    val width: Int,
    val height: Int,
    val kind: MediaKind = MediaKind.IMAGE,
    val liveVideoUrl: String = "",
    val previewUrl: String = "",
) {
    val isTallImage: Boolean
        get() = width > 0 && height > 0 && height.toFloat() / width.toFloat() >= 2.2f
}

@Immutable
@Serializable
data class WeiboVideo(
    val id: String = "",
    val title: String,
    val coverUrl: String,
    val playUrl: String,
    val durationSeconds: Int,
    val isVertical: Boolean = false,
    val qualityLabel: String = "",
)

@Immutable
@Serializable
data class WeiboVoteOption(
    val id: String,
    val title: String,
    val votes: Int,
    val voted: Boolean = false,
    val picUrl: String = "",
    val ratio: Float = -1f,
)

@Immutable
@Serializable
data class WeiboVote(
    val id: String,
    val title: String,
    val totalParticipants: Int,
    val options: List<WeiboVoteOption>,
    val pageUrl: String = "",
    val participantsText: String = "",
    val endTimeText: String = "",
    val choiceCount: Int = 1,
    val isEnded: Boolean = false,
    val hasVoted: Boolean = false,
)

@Immutable
@Serializable
data class WeiboArticleCard(
    val articleId: String,
    val title: String,
    val summary: String,
    val coverUrl: String,
    val pageUrl: String,
)

@Immutable
@Serializable
data class WeiboPost(
    val id: String,
    val mblogid: String,
    val author: WeiboUser,
    val createdAtDisplay: String,
    val createdAtRaw: String,
    val source: String,
    val regionName: String,
    val segments: List<RichTextSegment>,
    val rawText: String,
    val isLongText: Boolean,
    val isLongTextLoaded: Boolean = false,
    val repostsCount: Int,
    val commentsCount: Int,
    val attitudesCount: Int,
    val editCount: Int = 0,
    val editedAtDisplay: String = "",
    val favorited: Boolean = false,
    val liked: Boolean = false,
    val images: List<WeiboImage> = emptyList(),
    val video: WeiboVideo? = null,
    val videos: List<WeiboVideo> = emptyList(),
    val vote: WeiboVote? = null,
    val article: WeiboArticleCard? = null,
    val retweetedPost: WeiboPost? = null,
    val metaLine: String = "",
    val repostsText: String = "转发",
    val commentsText: String = "评论",
    val attitudesText: String = "赞",
    val contentTypeKey: String = "text",
) {
    val allVideos: List<WeiboVideo>
        get() = when {
            videos.isNotEmpty() -> videos
            video != null -> listOf(video)
            else -> emptyList()
        }
}

@Immutable
@Serializable
data class FeedGap(
    val afterPostId: String,
    val cursor: String,
)

@Immutable
data class FeedPage(
    val posts: List<WeiboPost>,
    val nextCursor: String,
    val hasMore: Boolean,
)

@Immutable
data class WeiboComment(
    val id: String,
    val rootId: String,
    val author: WeiboUser,
    val createdAtDisplay: String,
    val source: String,
    val segments: List<RichTextSegment>,
    val likeCount: Int,
    val liked: Boolean,
    val likedByAuthor: Boolean,
    val imageUrl: String = "",
    val images: List<WeiboImage> = emptyList(),
    val subComments: List<WeiboComment> = emptyList(),
    val replyToUser: String = "",
    val totalSubCountHint: Int = 0,
) {
    val allImages: List<WeiboImage>
        get() = when {
            images.isNotEmpty() -> images
            imageUrl.isNotBlank() -> listOf(
                WeiboImage(
                    picId = "cmt_$id",
                    thumbUrl = imageUrl,
                    largeUrl = imageUrl,
                    width = 0,
                    height = 0,
                ),
            )
            else -> emptyList()
        }
}

@Immutable
data class CommentPage(
    val comments: List<WeiboComment>,
    val nextCursor: String,
    val totalNumber: Int,
    val hasMore: Boolean,
)

@Immutable
data class HotSearchItem(
    val rank: Int,
    val word: String,
    val label: String,
    val hotValue: Long,
    val category: String,
    val isPinned: Boolean = false,
)

@Immutable
data class UserProfileSummary(
    val user: WeiboUser,
    val ipLocation: String,
    val joinedAt: String,
    val labels: List<String>,
)

@Immutable
sealed interface ArticleContentBlock {
    @Immutable data class Text(val text: String) : ArticleContentBlock
    @Immutable data class Image(val url: String) : ArticleContentBlock
}

@Immutable
data class WeiboArticleDetail(
    val id: String,
    val title: String,
    val summary: String,
    val paragraphs: List<String>,
    val coverUrl: String,
    val createdAt: String,
    val readCount: String,
    val author: WeiboUser?,
    val blocks: List<ArticleContentBlock> = paragraphs.map { ArticleContentBlock.Text(it) },
    val sourceUrl: String = "",
)

@Immutable
data class ImageWallItem(
    val pid: String,
    val mid: String,
    val thumbUrl: String,
    val largeUrl: String,
    val monthLabel: String,
)
