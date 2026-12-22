package com.weibotest.app.core.data

import com.weibotest.app.core.model.ChannelKind
import com.weibotest.app.core.model.CommentPage
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.model.FeedPage
import com.weibotest.app.core.model.HotSearchItem
import com.weibotest.app.core.model.ImageWallItem
import com.weibotest.app.core.model.MediaKind
import com.weibotest.app.core.model.RichTextParser
import com.weibotest.app.core.model.UserProfileSummary
import com.weibotest.app.core.model.WeiboArticleCard
import com.weibotest.app.core.model.WeiboArticleDetail
import com.weibotest.app.core.model.WeiboComment
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.model.WeiboVideo
import com.weibotest.app.core.model.WeiboVote
import com.weibotest.app.core.model.WeiboVoteOption

/**
 * Rich, clean-room local dataset used only when the user chooses Demo Preview Mode
 * so every Material Design 3 screen, layout, media grid, and interaction can be verified
 * without needing live credentials.
 */
object DemoWeiboData {
    const val DEMO_CURRENT_UID = "900001001"

    val demoUsers: List<WeiboUser> = listOf(
        WeiboUser(
            id = DEMO_CURRENT_UID,
            screenName = "莫奈设计观察",
            avatarUrl = "",
            avatarHdUrl = "",
            verified = true,
            verifiedReason = "Material Design 3 体验账号",
            description = "专注于原生 Android、Material You 动态取色与排版美学研究。",
            location = "上海",
            followersCount = 12840,
            followersCountText = "1.3万",
            friendsCount = 216,
            statusesCount = 438,
        ),
        WeiboUser(
            id = "900001002",
            screenName = "安卓开发者日记",
            avatarUrl = "",
            avatarHdUrl = "",
            verified = true,
            verifiedReason = "知名科技博主",
            description = "聊 Jetpack Compose、Android 15 可预测返回、Edge-to-Edge 与性能调优。",
            location = "北京",
            followersCount = 365000,
            followersCountText = "36.5万",
            friendsCount = 412,
            statusesCount = 2190,
            following = true,
        ),
        WeiboUser(
            id = "900001003",
            screenName = "数字胶片实验室",
            avatarUrl = "",
            avatarHdUrl = "",
            verified = false,
            description = "记录城市光线、街头摄影与实况照片日常。",
            location = "杭州",
            followersCount = 84200,
            followersCountText = "8.4万",
            friendsCount = 185,
            statusesCount = 910,
            following = true,
        ),
        WeiboUser(
            id = "900001004",
            screenName = "极客早报",
            avatarUrl = "",
            avatarHdUrl = "",
            verified = true,
            verifiedReason = "科技资讯账号",
            description = "每天精选 3 条值得关注的移动互联网与开源生态动态。",
            location = "深圳",
            followersCount = 1240000,
            followersCountText = "124万",
            friendsCount = 95,
            statusesCount = 5430,
            following = true,
        ),
    )

    val demoChannels: List<FeedChannel> = listOf(
        FeedChannel("11000$DEMO_CURRENT_UID", "全部关注", "默认分组", kind = ChannelKind.GROUP),
        FeedChannel("11001$DEMO_CURRENT_UID", "原创微博", "默认分组", kind = ChannelKind.GROUP),
        FeedChannel("10009$DEMO_CURRENT_UID", "互相关注", "默认分组", kind = ChannelKind.GROUP),
        FeedChannel("custom_tech", "技术与设计", "我的分组", kind = ChannelKind.GROUP),
        FeedChannel("102803", "热门微博", "频道推荐", type = "8888", containerId = "102803", kind = ChannelKind.CHANNEL),
        FeedChannel("favorites_$DEMO_CURRENT_UID", "我的收藏", "个人列表", kind = ChannelKind.FAVORITES),
        FeedChannel("liked_$DEMO_CURRENT_UID", "我赞过的", "个人列表", kind = ChannelKind.LIKED),
    )

    val demoPosts: List<WeiboPost> = listOf(
        WeiboPost(
            id = "51100010001",
            mblogid = "P5demo01",
            author = demoUsers[1],
            createdAtDisplay = "21:20",
            createdAtRaw = "Mon Dec 15 21:20:00 +0800 2026",
            source = "Pixel 9 Pro",
            regionName = "北京",
            segments = RichTextParser.parse(
                "Android 15 的 Edge-to-Edge 配合顶部状态栏渐隐（Gradient Fade）真的是阅读类应用质感分水岭！#MaterialYou# #JetpackCompose# 推荐搭配 @莫奈设计观察 一起看这套动态取色规范。",
            ),
            rawText = "Android 15 的 Edge-to-Edge 配合顶部状态栏渐隐（Gradient Fade）真的是阅读类应用质感分水岭！#MaterialYou# #JetpackCompose# 推荐搭配 @莫奈设计观察 一起看这套动态取色规范。",
            isLongText = true,
            repostsCount = 128,
            commentsCount = 46,
            attitudesCount = 692,
            editCount = 1,
            images = listOf(
                WeiboImage("demo_1", "demo://palette/1", "demo://palette/1", 1200, 900, MediaKind.IMAGE),
                WeiboImage("demo_2", "demo://palette/2", "demo://palette/2", 1200, 900, MediaKind.LIVE_PHOTO),
                WeiboImage("demo_3", "demo://palette/3", "demo://palette/3", 1200, 900, MediaKind.GIF),
                WeiboImage("demo_4", "demo://palette/4", "demo://palette/4", 1200, 900, MediaKind.IMAGE),
            ),
        ),
        WeiboPost(
            id = "51100010002",
            mblogid = "P5demo02",
            author = demoUsers[2],
            createdAtDisplay = "20:54",
            createdAtRaw = "Mon Dec 15 20:54:00 +0800 2026",
            source = "Glance",
            regionName = "浙江",
            segments = RichTextParser.parse(
                "冬日傍晚西湖边的冷暖光影，11图随手拍一组（信息流展示前9张，点进正文可看全部11张）。#街头摄影# #今日随拍#",
            ),
            rawText = "冬日傍晚西湖边的冷暖光影，11图随手拍一组（信息流展示前9张，点进正文可看全部11张）。#街头摄影# #今日随拍#",
            isLongText = false,
            repostsCount = 53,
            commentsCount = 21,
            attitudesCount = 418,
            images = (1..11).map { idx ->
                WeiboImage(
                    picId = "demo_grid_$idx",
                    thumbUrl = "demo://sunset/$idx",
                    largeUrl = "demo://sunset/$idx",
                    width = 1080,
                    height = 1080,
                    kind = if (idx == 2) MediaKind.LIVE_PHOTO else MediaKind.IMAGE,
                )
            },
        ),
        WeiboPost(
            id = "51100010003",
            mblogid = "P5demo03",
            author = demoUsers[3],
            createdAtDisplay = "19:30",
            createdAtRaw = "Mon Dec 15 19:30:00 +0800 2026",
            source = "微博网页版",
            regionName = "广东",
            segments = RichTextParser.parse(
                "今日话题投票：你在选择第三方微博客户端时，最看重哪一项原生体验？欢迎参与投票并在评论区聊聊你的想法 #Android设计#",
            ),
            rawText = "今日话题投票：你在选择第三方微博客户端时，最看重哪一项原生体验？",
            isLongText = false,
            repostsCount = 310,
            commentsCount = 189,
            attitudesCount = 1520,
            vote = WeiboVote(
                id = "vote_demo_1",
                title = "第三方客户端核心体验投票",
                totalParticipants = 4280,
                options = listOf(
                    WeiboVoteOption("1", "纯净无广告信息流与分组切换", 2140),
                    WeiboVoteOption("2", "原汁原味 Material You 动态取色", 1280),
                    WeiboVoteOption("3", "丝滑跟手动画与可预测返回", 860),
                ),
                pageUrl = "https://vote.weibo.com/h5/index/index?vote_id=vote_demo_1",
            ),
            article = WeiboArticleCard(
                articleId = "demo_article_1",
                title = "从零构建 Material Design 3 阅读体验：排版、留白与动态配色实践",
                summary = "探讨中文长短文本混排下的卡片信息密度与状态栏渐隐工程细节。",
                coverUrl = "demo://article/1",
                pageUrl = "https://card.weibo.com/article/m/show/id/demo_article_1",
            ),
        ),
        WeiboPost(
            id = "51100010004",
            mblogid = "P5demo04",
            author = demoUsers[0],
            createdAtDisplay = "18:10",
            createdAtRaw = "Mon Dec 15 18:10:00 +0800 2026",
            source = "Android 客户端",
            regionName = "上海",
            segments = RichTextParser.parse(
                "转发一条很棒的工程实践总结，嵌套转发卡片采用 MD3 `surfaceContainerLow` 圆角容器，视觉层次非常干净。",
            ),
            rawText = "转发一条很棒的工程实践总结，嵌套转发卡片采用 MD3 surfaceContainerLow 圆角容器，视觉层次非常干净。",
            isLongText = false,
            repostsCount = 19,
            commentsCount = 8,
            attitudesCount = 104,
            retweetedPost = WeiboPost(
                id = "51100009999",
                mblogid = "P5orig99",
                author = demoUsers[1],
                createdAtDisplay = "昨天 22:15",
                createdAtRaw = "Sun Dec 14 22:15:00 +0800 2026",
                source = "Pixel 8",
                regionName = "北京",
                segments = RichTextParser.parse(
                    "V1 只读核心收敛到单一 `weibo.com/ajax` JSON 协议后，分页游标统一用 `max_id_str` 避免 64 位精度丢失，图片请求注入 `Referer` 防盗链，整体稳定性提升非常明显。",
                ),
                rawText = "V1 只读核心收敛到单一 weibo.com/ajax JSON 协议后，分页游标统一用 max_id_str 避免 64 位精度丢失。",
                isLongText = false,
                repostsCount = 87,
                commentsCount = 34,
                attitudesCount = 512,
                video = WeiboVideo(
                    title = "Android 15 Predictive Back 转场演示",
                    coverUrl = "demo://video/1",
                    playUrl = "",
                    durationSeconds = 95,
                    isVertical = false,
                    qualityLabel = "1080P",
                ),
            ),
        ),
    )

    val demoHotSearch: List<HotSearchItem> = listOf(
        HotSearchItem(0, "Material Design 3 动态取色实战", "置顶", 3280000, "科技", isPinned = true),
        HotSearchItem(1, "Android 15 可预测返回手势", "热", 1984200, "数码"),
        HotSearchItem(2, "Jetpack Compose 性能最佳实践", "新", 1420500, "开发"),
        HotSearchItem(3, "杭州西湖冬日落日余晖", "暖", 1104800, "摄影"),
        HotSearchItem(4, "2026 移动端设计趋势", "", 874200, "设计"),
        HotSearchItem(5, "真全面屏 Edge-to-Edge 适配指南", "新", 652100, "Android"),
    )

    fun getFeedPage(channel: FeedChannel): FeedPage {
        val list = when (channel.kind) {
            ChannelKind.CHANNEL -> demoPosts.reversed()
            ChannelKind.FAVORITES -> listOf(demoPosts[0], demoPosts[2])
            ChannelKind.LIKED -> listOf(demoPosts[1], demoPosts[3])
            ChannelKind.GROUP -> demoPosts
        }
        return FeedPage(posts = list, nextCursor = "", hasMore = false)
    }

    fun getPostById(id: String): WeiboPost {
        val base = demoPosts.firstOrNull { it.id == id || it.mblogid == id } ?: demoPosts.first()
        return if (base.isLongText) {
            base.copy(
                isLongTextLoaded = true,
                segments = RichTextParser.parse(
                    "Android 15 的 Edge-to-Edge 配合顶部状态栏渐隐（Gradient Fade）真的是阅读类应用质感分水岭！\n\n在具体实现中：\n1. Activity 开启 enableEdgeToEdge() 并关闭导航栏对比度强制遮罩；\n2. 信息流 LazyColumn 使用 fillMaxSize() 铺满全屏，通过 contentPadding 避开顶底栏；\n3. 顶部叠加一层竖向渐变遮罩，让滚动出的文本优雅融入莫奈 surface 底色。\n\n#MaterialYou# #JetpackCompose# 欢迎和 @莫奈设计观察 交流！",
                ),
            )
        } else {
            base
        }
    }

    fun getComments(postId: String): CommentPage {
        val comments = listOf(
            WeiboComment(
                id = "cmt_1",
                rootId = "cmt_1",
                author = demoUsers[0],
                createdAtDisplay = "21:24",
                source = "来自上海",
                segments = RichTextParser.parse("这个状态栏渐变淡出细节做得很到位，浅色和深色莫奈主题下都很耐看！"),
                likeCount = 42,
                liked = false,
                likedByAuthor = true,
                subComments = listOf(
                    WeiboComment(
                        id = "cmt_1_sub_1",
                        rootId = "cmt_1",
                        author = demoUsers[1],
                        createdAtDisplay = "21:27",
                        source = "来自北京",
                        segments = RichTextParser.parse("是的，尤其配合动态壁纸取色之后整体非常协调。"),
                        likeCount = 11,
                        liked = false,
                        likedByAuthor = false,
                        replyToUser = demoUsers[0].screenName,
                    ),
                ),
                totalSubCountHint = 2,
            ),
            WeiboComment(
                id = "cmt_2",
                rootId = "cmt_2",
                author = demoUsers[2],
                createdAtDisplay = "21:17",
                source = "来自杭州",
                segments = RichTextParser.parse("九宫格和全屏大图的跟手返回手势体验很顺滑，期待后续更多细节打磨！"),
                likeCount = 19,
                liked = false,
                likedByAuthor = false,
            ),
        )
        return CommentPage(comments = comments, nextCursor = "", totalNumber = comments.size, hasMore = false)
    }

    fun getProfile(uid: String, screenName: String): UserProfileSummary {
        val user = demoUsers.firstOrNull {
            (uid.isNotBlank() && it.id == uid) ||
                (screenName.isNotBlank() && it.screenName == screenName)
        } ?: demoUsers.first()
        return UserProfileSummary(
            user = user,
            ipLocation = user.location,
            joinedAt = "2018-06-12",
            labels = listOf("Material Design 3", "Android 15"),
        )
    }

    fun getImageWall(): List<ImageWallItem> = (1..9).map { idx ->
        ImageWallItem(
            pid = "wall_$idx",
            mid = demoPosts[idx % demoPosts.size].id,
            thumbUrl = "demo://sunset/$idx",
            largeUrl = "demo://sunset/$idx",
            monthLabel = "2026-12",
        )
    }

    fun getArticleDetail(articleId: String): WeiboArticleDetail = WeiboArticleDetail(
        id = articleId,
        title = "从零构建 Material Design 3 阅读体验：排版、留白与动态配色实践",
        summary = "探讨中文长短文本混排下的卡片信息密度与状态栏渐隐工程细节。",
        paragraphs = listOf(
            "在 Android 15 上打造第三方信息流阅读客户端，核心在于让内容本身成为主角，同时保持系统级导航与视觉语言的高度一致。",
            "通过 Material You 动态取色，应用界面的主色调、卡片容器（surfaceContainerLow）与高亮标识可以随用户桌面壁纸自然变化，避免千篇一律的生硬配色。",
            "真全面屏（Edge-to-Edge）下，列表内容穿透状态栏与手势导航条下方滚动，并在状态栏区域铺设一层与 surface 同色的垂直渐变羽化层，既保留了全面屏的通透视野，又确保顶部时间与电量图标清晰可读。",
            "而在交互细节上，Android 15 的可预测返回（Predictive Back）让二级页面转场与全屏看图回落具备真实的物理跟手质感。",
        ),
        coverUrl = "demo://article/1",
        createdAt = "2026-12-15 19:00",
        readCount = "1.8万阅读",
        author = demoUsers[3],
    )

    fun getEditHistory(mid: String): List<WeiboPost> {
        val target = demoPosts.firstOrNull { it.id == mid && it.editCount > 0 } ?: return emptyList()
        val originalText = target.rawText.replace("真的是阅读类应用质感分水岭！", "确实很适合阅读类应用！")
        val original = target.copy(
            createdAtDisplay = "21:12",
            editedAtDisplay = "",
            rawText = originalText,
            segments = RichTextParser.parse(originalText),
        )
        val latest = target.copy(
            editedAtDisplay = "21:20",
        )
        return listOf(latest, original)
    }
}
