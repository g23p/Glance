package com.weibotest.app.core.network

import com.weibotest.app.core.model.AllGroupsResponseDto
import com.weibotest.app.core.model.ArticleContentBlock
import com.weibotest.app.core.model.ArticleDetailResponseDto
import com.weibotest.app.core.model.CommentPage
import com.weibotest.app.core.model.CommentsResponseDto
import com.weibotest.app.core.model.DtoMappers
import com.weibotest.app.core.model.DtoMappers.toChannels
import com.weibotest.app.core.model.DtoMappers.toDomain
import com.weibotest.app.core.model.FavoritesResponseDto
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.model.FeedPage
import com.weibotest.app.core.model.FriendsListResponseDto
import com.weibotest.app.core.model.HotSearchItem
import com.weibotest.app.core.model.ImageWallItem
import com.weibotest.app.core.model.ImageWallResponseDto
import com.weibotest.app.core.model.LikeShowResponseDto
import com.weibotest.app.core.model.LongTextResponseDto
import com.weibotest.app.core.model.ProfileDetailResponseDto
import com.weibotest.app.core.model.ProfileInfoResponseDto
import com.weibotest.app.core.model.RepostTimelineResponseDto
import com.weibotest.app.core.model.RichTextParser
import com.weibotest.app.core.model.SearchBandResponseDto
import com.weibotest.app.core.model.SearchStatusesResponseDto
import com.weibotest.app.core.model.SearchSuggestResponseDto
import com.weibotest.app.core.model.SearchUsersResponseDto
import com.weibotest.app.core.model.StatusDto
import com.weibotest.app.core.model.UserProfileSummary
import com.weibotest.app.core.model.UserTimelineResponseDto
import com.weibotest.app.core.model.WaterFallResponseDto
import com.weibotest.app.core.model.WeiboArticleDetail
import com.weibotest.app.core.model.WeiboJson
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.navigation.WeiboLinkRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class WeiboApiService(
    private val client: OkHttpClient,
    private val baseUrl: String = "https://weibo.com",
    private val cardBaseUrl: String = "https://card.weibo.com",
) {
    private val feedRouter = FeedRouter(baseUrl)
    private val rootUrl = baseUrl.trimEnd('/')
    private val cardRoot = cardBaseUrl.trimEnd('/')

    suspend fun getAllGroups(currentUid: String): List<FeedChannel> {
        val url = "$rootUrl/ajax/feed/allGroups".toHttpUrl().newBuilder()
            .addQueryParameter("is_new_segment", "1")
            .addQueryParameter("fetch_hot", "1")
            .build()
        val request = Request.Builder().url(url).get().build()
        val dto = executeJson<AllGroupsResponseDto>(request)
        return dto.toChannels(currentUid)
    }

    suspend fun fetchCurrentUid(): String {
        val url = "$rootUrl/ajax/feed/allGroups".toHttpUrl().newBuilder()
            .addQueryParameter("is_new_segment", "1")
            .addQueryParameter("fetch_hot", "1")
            .build()
        val request = Request.Builder().url(url).get().build()
        val dto = executeJson<AllGroupsResponseDto>(request)
        val items = dto.groups.flatMap { it.group }
        val prefixes = listOf("10001", "11000", "11001", "11002")
        for (prefix in prefixes) {
            for (item in items) {
                for (rawId in listOf(item.gid, item.containerid)) {
                    if (rawId.startsWith(prefix)) {
                        val candidate = rawId.removePrefix(prefix)
                        if (candidate.length >= 5 && candidate.all { it.isDigit() }) {
                            return candidate
                        }
                    }
                }
            }
        }
        return ""
    }

    suspend fun fetchFeed(
        channel: FeedChannel,
        currentUid: String,
        cursor: String = "",
        page: Int = 1,
    ): FeedPage {
        val route = feedRouter.buildRoute(
            channel = channel,
            currentUid = currentUid,
            cursor = cursor,
            page = page,
        )
        val request = Request.Builder()
            .url(route.url)
            .header("Referer", route.referer)
            .get()
            .build()

        return when (route.responseShape) {
            FeedRouteSpec.ResponseShape.STANDARD_FEED -> {
                val rootObj = executeJson<JsonObject>(request)
                decodeFeedPageResiliently(rootObj = rootObj, isPageBased = false, page = page)
            }

            FeedRouteSpec.ResponseShape.PAGE_BASED_FEED -> {
                val rootObj = executeJson<JsonObject>(request)
                decodeFeedPageResiliently(rootObj = rootObj, isPageBased = true, page = page)
            }

            FeedRouteSpec.ResponseShape.FAVORITES -> {
                val dto = executeJson<FavoritesResponseDto>(request)
                val statusList = mutableListOf<StatusDto>()
                if (dto.statuses.isNotEmpty()) {
                    statusList += dto.statuses
                } else if (dto.data is JsonArray) {
                    dto.data.forEach { elem ->
                        val obj = elem.jsonObject
                        val inner = obj["status"] ?: elem
                        runCatching { WeiboJson.decodeFromJsonElement<StatusDto>(inner) }
                            .getOrNull()
                            ?.let { statusList += it }
                    }
                }
                val posts = statusList.filterNot { it.isAd }.map { it.toDomain() }
                FeedPage(
                    posts = posts,
                    nextCursor = (page + 1).toString(),
                    hasMore = posts.isNotEmpty(),
                )
            }
        }
    }

    private fun decodeFeedPageResiliently(
        rootObj: JsonObject,
        isPageBased: Boolean,
        page: Int,
    ): FeedPage {
        val rawStatuses = rootObj["statuses"] as? JsonArray ?: JsonArray(emptyList())
        val decodedStatuses = ArrayList<StatusDto>(rawStatuses.size)
        var firstError: Throwable? = null
        rawStatuses.forEach { elem ->
            runCatching { WeiboJson.decodeFromJsonElement<StatusDto>(elem) }
                .onSuccess { decodedStatuses += it }
                .onFailure { if (firstError == null) firstError = it }
        }
        if (rawStatuses.isNotEmpty() && decodedStatuses.isEmpty()) {
            throw WeiboApiException.ParseError("数据模型解析失败：${firstError?.message}", firstError)
        }
        val posts = decodedStatuses.filterNot { it.isAd }.map { it.toDomain() }
        if (isPageBased) {
            return FeedPage(
                posts = posts,
                nextCursor = (page + 1).toString(),
                hasMore = rawStatuses.isNotEmpty(),
            )
        }
        val lastDecodedCursor = decodedStatuses.lastOrNull()?.let { last ->
            last.idstr.ifBlank {
                last.mid.ifBlank { if (last.id > 0L) last.id.toString() else "" }
            }
        }.orEmpty()
        val lastRawCursor = (rawStatuses.lastOrNull() as? JsonObject)?.let { lastObj ->
            lastObj.primitiveString("idstr")
                .ifBlank { lastObj.primitiveString("mid") }
                .ifBlank { lastObj.primitiveString("id").takeIf { it != "0" }.orEmpty() }
        }.orEmpty()
        val nextCursor = rootObj.primitiveString("max_id_str").takeIf { it.isNotBlank() && it != "0" }
            ?: rootObj.primitiveString("max_id").takeIf { it.isNotBlank() && it != "0" }
            ?: rootObj.primitiveString("next_cursor").takeIf { it.isNotBlank() && it != "0" }
            ?: lastDecodedCursor.ifBlank { lastRawCursor }
        return FeedPage(
            posts = posts,
            nextCursor = nextCursor,
            hasMore = nextCursor.isNotBlank() && rawStatuses.isNotEmpty(),
        )
    }

    private fun JsonObject.primitiveString(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    suspend fun getStatusDetail(idOrMblogid: String): WeiboPost {
        val url = "$rootUrl/ajax/statuses/show".toHttpUrl().newBuilder()
            .addQueryParameter("id", idOrMblogid)
            .addQueryParameter("isGetLongText", "1")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Referer", "$rootUrl/detail/$idOrMblogid")
            .get()
            .build()
        val dto = executeJson<StatusDto>(request)
        return dto.toDomain().copy(isLongTextLoaded = true)
    }

    suspend fun getLongText(idOrMblogid: String): String {
        return getLongTextData(idOrMblogid).longTextContent
    }

    suspend fun getLongTextData(idOrMblogid: String): com.weibotest.app.core.model.LongTextDataDto {
        val url = "$rootUrl/ajax/statuses/longtext".toHttpUrl().newBuilder()
            .addQueryParameter("id", idOrMblogid)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Referer", "$rootUrl/detail/$idOrMblogid")
            .get()
            .build()
        val dto = runCatching { executeJson<LongTextResponseDto>(request) }.getOrNull()
        val data = dto?.data
        if (data != null && data.longTextContent.isNotBlank()) return data
        // Fallback to statuses/show?isGetLongText=1 as documented in mapping
        return com.weibotest.app.core.model.LongTextDataDto(
            longTextContent = getStatusDetail(idOrMblogid).rawText,
        )
    }

    suspend fun getEditHistory(mid: String, page: Int = 1): List<WeiboPost> {
        val url = "$rootUrl/ajax/statuses/editHistory".toHttpUrl().newBuilder()
            .addQueryParameter("mid", mid)
            .addQueryParameter("page", page.toString())
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Referer", "$rootUrl/detail/$mid")
            .get()
            .build()
        val rootObj = executeJson<JsonObject>(request)
        val rawStatuses = (rootObj["statuses"] as? JsonArray)
            ?: ((rootObj["data"] as? JsonObject)?.get("statuses") as? JsonArray)
            ?: (rootObj["data"] as? JsonArray)
            ?: JsonArray(emptyList())
        val decoded = ArrayList<StatusDto>(rawStatuses.size)
        var firstError: Throwable? = null
        rawStatuses.forEach { elem ->
            runCatching { WeiboJson.decodeFromJsonElement<StatusDto>(elem) }
                .onSuccess { decoded += it }
                .onFailure { if (firstError == null) firstError = it }
        }
        if (rawStatuses.isNotEmpty() && decoded.isEmpty()) {
            throw WeiboApiException.ParseError("编辑历史解析失败：${firstError?.message}", firstError)
        }
        return decoded.map { it.toDomain() }
    }

    suspend fun getRepostTimeline(idOrMblogid: String, page: Int = 1): List<WeiboPost> {
        val url = "$rootUrl/ajax/statuses/repostTimeline".toHttpUrl().newBuilder()
            .addQueryParameter("id", idOrMblogid)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("moduleID", "feed")
            .addQueryParameter("count", "20")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Referer", "$rootUrl/detail/$idOrMblogid")
            .get()
            .build()
        val dto = executeJson<RepostTimelineResponseDto>(request)
        val raw = dto.data.ifEmpty { dto.statuses }
        return raw.filterNot { it.isAd }.map { it.toDomain() }
    }

    suspend fun getLikeShow(idstr: String, page: Int = 1): List<WeiboUser> {
        val url = "$rootUrl/ajax/statuses/likeShow".toHttpUrl().newBuilder()
            .addQueryParameter("id", idstr)
            .addQueryParameter("attitude_type", "0")
            .addQueryParameter("attitude_enable", "1")
            .addQueryParameter("page", page.toString())
            .addQueryParameter("count", "20")
            .build()
        val request = Request.Builder().url(url).get().build()
        val dto = executeJson<LikeShowResponseDto>(request)
        return dto.data.mapNotNull { it.user?.toDomain() }
    }

    suspend fun getComments(
        targetId: String,
        authorUid: String,
        flow: Int = 0,
        fetchLevel: Int = 0,
        maxId: String = "",
    ): CommentPage {
        val builder = "$rootUrl/ajax/statuses/buildComments".toHttpUrl().newBuilder()
            .addQueryParameter("id", targetId)
            .addQueryParameter("uid", authorUid)
            .addQueryParameter("flow", flow.toString())
            .addQueryParameter("is_reload", if (maxId.isBlank() || maxId == "0") "1" else "0")
            .addQueryParameter("is_show_bulletin", "2")
            .addQueryParameter("is_mix", if (fetchLevel == 1) "1" else "0")
            .addQueryParameter("fetch_level", fetchLevel.toString())
            .addQueryParameter("count", "20")
            .addQueryParameter("locale", "zh-CN")
        if (maxId.isNotBlank() && maxId != "0") {
            builder.addQueryParameter("max_id", maxId)
        } else if (fetchLevel == 1) {
            builder.addQueryParameter("max_id", "0")
        }
        val request = Request.Builder()
            .url(builder.build())
            .header("Referer", "$rootUrl/detail/$targetId")
            .get()
            .build()
        val dto = executeJson<CommentsResponseDto>(request)
        val comments = dto.data.map { it.toDomain() }
        val next = dto.nextMaxIdCursor()
        return CommentPage(
            comments = comments,
            nextCursor = next,
            totalNumber = dto.totalNumber,
            hasMore = next.isNotBlank() && comments.isNotEmpty(),
        )
    }

    suspend fun getSearchBand(): List<HotSearchItem> {
        val url = "$rootUrl/ajax/side/searchBand".toHttpUrl().newBuilder()
            .addQueryParameter("last_tab", "hot")
            .build()
        val request = Request.Builder().url(url).get().build()
        val dto = executeJson<SearchBandResponseDto>(request)
        val result = mutableListOf<HotSearchItem>()
        val gov = dto.data?.hotgov ?: dto.data?.hotgovs?.firstOrNull()
        if (gov != null && gov.word.isNotBlank()) {
            result += HotSearchItem(
                rank = 0,
                word = gov.word,
                label = gov.iconDesc.ifBlank { "置顶" },
                hotValue = gov.num,
                category = gov.category,
                isPinned = true,
            )
        }
        dto.data?.realtime
            ?.filter { it.isAd == 0 && it.word.isNotBlank() }
            ?.forEachIndexed { idx, item ->
                result += HotSearchItem(
                    rank = if (item.rank > 0) item.rank else idx + 1,
                    word = item.word,
                    label = item.labelName.ifBlank { item.iconDesc },
                    hotValue = item.num,
                    category = item.category,
                )
            }
        return result
    }

    suspend fun getSearchSuggestions(query: String): Pair<List<String>, List<WeiboUser>> {
        val url = "$rootUrl/ajax/side/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .build()
        val request = Request.Builder().url(url).get().build()
        val dto = executeJson<SearchSuggestResponseDto>(request)
        val queries = dto.data?.queryRelates
            ?.mapNotNull { it.query.ifBlank { it.word }.takeIf(String::isNotBlank) }
            .orEmpty()
        val users = dto.data?.users?.map { it.toDomain() }.orEmpty()
        return queries to users
    }

    suspend fun searchStatuses(
        query: String,
        page: Int = 1,
        onlyFollowing: Boolean = false,
        onlyOriginal: Boolean = false,
    ): List<WeiboPost> {
        val builder = "$rootUrl/ajax/statuses/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("count", "10")
        if (onlyFollowing) builder.addQueryParameter("atten", "1")
        if (onlyOriginal) builder.addQueryParameter("scope", "ori")
        val request = Request.Builder().url(builder.build()).get().build()
        val dto = executeJson<SearchStatusesResponseDto>(request)
        val raw = dto.statuses.ifEmpty {
            dto.data?.statuses.orEmpty().ifEmpty { dto.data?.list.orEmpty() }
        }
        return raw.filterNot { it.isAd }.map { it.toDomain() }
    }

    suspend fun searchUsers(query: String, page: Int = 1): List<WeiboUser> {
        val url = "$rootUrl/ajax/setting/searchUsers".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("count", "20")
            .build()
        val request = Request.Builder().url(url).get().build()
        val dto = executeJson<SearchUsersResponseDto>(request)
        val raw = dto.users.ifEmpty { dto.data?.users.orEmpty() }
        return raw.map { it.toDomain() }
    }

    suspend fun getProfileSummary(uid: String = "", screenName: String = ""): UserProfileSummary {
        val infoBuilder = "$rootUrl/ajax/profile/info".toHttpUrl().newBuilder()
        if (uid.isNotBlank()) {
            infoBuilder.addQueryParameter("uid", uid)
        } else {
            infoBuilder.addQueryParameter("screen_name", screenName)
            infoBuilder.addQueryParameter("scene", "profile")
        }
        val infoDto = executeJson<ProfileInfoResponseDto>(
            Request.Builder().url(infoBuilder.build()).get().build(),
        )
        val user = infoDto.data?.user?.toDomain()
            ?: throw WeiboApiException.ParseError("无法读取用户主页信息")

        val detailDto = if (user.id.isNotBlank()) {
            runCatching {
                val detailUrl = "$rootUrl/ajax/profile/detail".toHttpUrl().newBuilder()
                    .addQueryParameter("uid", user.id)
                    .build()
                executeJson<ProfileDetailResponseDto>(
                    Request.Builder()
                        .url(detailUrl)
                        .header("Referer", "$rootUrl/u/${user.id}")
                        .get()
                        .build(),
                )
            }.getOrNull()
        } else {
            null
        }

        return UserProfileSummary(
            user = user,
            ipLocation = detailDto?.data?.ipLocation.orEmpty(),
            joinedAt = detailDto?.data?.createdAt.orEmpty(),
            labels = detailDto?.data?.label_desc?.mapNotNull { it.name.takeIf(String::isNotBlank) }.orEmpty(),
        )
    }

    suspend fun getUserStatuses(
        uid: String,
        page: Int = 1,
        sinceId: String = "",
    ): Pair<List<WeiboPost>, String> {
        val builder = "$rootUrl/ajax/statuses/mymblog".toHttpUrl().newBuilder()
            .addQueryParameter("uid", uid)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("feature", "0")
        if (sinceId.isNotBlank() && sinceId != "0") {
            builder.addQueryParameter("since_id", sinceId)
        }
        val request = Request.Builder()
            .url(builder.build())
            .header("Referer", "$rootUrl/u/$uid")
            .get()
            .build()
        val dto = executeJson<UserTimelineResponseDto>(request)
        val list = dto.data?.list.orEmpty().ifEmpty { dto.statuses }
        val posts = list.filterNot { it.isAd }.map { it.toDomain() }
        val nextSinceId = dto.data?.sinceId.orEmpty()
            .takeIf { it.isNotBlank() && it != "0" }
            .orEmpty()
        return posts to nextSinceId
    }

    suspend fun getUserImageWall(uid: String, sinceId: String = "0"): Pair<List<ImageWallItem>, String> {
        val builder = "$rootUrl/ajax/profile/getImageWall".toHttpUrl().newBuilder()
            .addQueryParameter("uid", uid)
            .addQueryParameter("sinceid", sinceId.ifBlank { "0" })
        if (sinceId.isBlank() || sinceId == "0") {
            builder.addQueryParameter("has_album", "true")
        }
        val request = Request.Builder()
            .url(builder.build())
            .header("Referer", "$rootUrl/u/$uid?tabtype=album")
            .get()
            .build()
        val dto = executeJson<ImageWallResponseDto>(request)
        val items = dto.data?.list.orEmpty().mapNotNull { item ->
            val rawUrl = item.url.ifBlank {
                if (item.pid.isNotBlank()) "https://wx1.sinaimg.cn/orj360/${item.pid}.jpg" else ""
            }
            if (rawUrl.isBlank()) return@mapNotNull null
            val largeUrl = if (item.pid.isNotBlank()) {
                "https://wx1.sinaimg.cn/large/${item.pid}.jpg"
            } else {
                rawUrl
            }
            ImageWallItem(
                pid = item.pid,
                mid = item.mid,
                thumbUrl = rawUrl,
                largeUrl = largeUrl,
                monthLabel = item.timelineMonth,
            )
        }
        val rawCursor = dto.data?.sinceId.orEmpty().ifBlank { dto.data?.sinceid.orEmpty() }
        val nextSinceId = rawCursor
            .takeIf { it.isNotBlank() && it != "0" && it != "-1" }
            .orEmpty()
        return items to nextSinceId
    }

    suspend fun getUserVideos(uid: String, cursor: String = ""): Pair<List<WeiboPost>, String> {
        val builder = "$rootUrl/ajax/profile/getWaterFallContent".toHttpUrl().newBuilder()
            .addQueryParameter("uid", uid)
        if (cursor.isNotBlank()) {
            builder.addQueryParameter("cursor", cursor)
        }
        val request = Request.Builder()
            .url(builder.build())
            .header("Referer", "$rootUrl/u/$uid?tabtype=video")
            .get()
            .build()
        val dto = executeJson<WaterFallResponseDto>(request)
        val posts = dto.data?.list.orEmpty().filterNot { it.isAd }.map { it.toDomain() }
        val rawCursor = dto.data?.next_cursor.orEmpty().ifBlank { dto.data?.sinceId.orEmpty() }
        val nextCursor = rawCursor
            .takeIf { it.isNotBlank() && it != "0" && it != "-1" }
            .orEmpty()
        return posts to nextCursor
    }

    suspend fun getFriendsList(uid: String, page: Int = 1, fans: Boolean): List<WeiboUser> {
        val builder = "$rootUrl/ajax/friendships/friends".toHttpUrl().newBuilder()
            .addQueryParameter("uid", uid)
            .addQueryParameter("page", page.toString())
        if (fans) {
            builder.addQueryParameter("relate", "fans")
            builder.addQueryParameter("count", "20")
            builder.addQueryParameter("type", "fans")
            builder.addQueryParameter("fansSortType", "followTime")
        }
        val request = Request.Builder()
            .url(builder.build())
            .header("Referer", "$rootUrl/u/$uid")
            .get()
            .build()
        val dto = executeJson<FriendsListResponseDto>(request)
        return dto.users.map { it.toDomain() }
    }

    suspend fun getArticleDetail(articleId: String, pageUrl: String = ""): WeiboArticleDetail {
        val primaryId = DtoMappers.extractArticleId(objectId = articleId, pageUrl = pageUrl)
            ?: articleId.substringAfter(':', articleId).trim()
        if (primaryId.isBlank()) {
            throw WeiboApiException.ParseError("头条文章 ID 无效")
        }
        val firstAttempt = runCatching { fetchArticleDetailById(primaryId, pageUrl) }
        firstAttempt.onSuccess { return it }
        val primaryError = firstAttempt.exceptionOrNull()!!
        if (pageUrl.startsWith("http", ignoreCase = true)) {
            val resolvedId = resolveArticleIdByRedirect(pageUrl)
            if (!resolvedId.isNullOrBlank() && resolvedId != primaryId) {
                return fetchArticleDetailById(resolvedId, pageUrl)
            }
        }
        throw primaryError
    }

    private suspend fun fetchArticleDetailById(
        id: String,
        fallbackPageUrl: String,
    ): WeiboArticleDetail {
        val url = "$cardRoot/article/m/aj/detail".toHttpUrl().newBuilder()
            .addQueryParameter("id", id)
            .addQueryParameter("_t", System.currentTimeMillis().toString())
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Referer", "$cardRoot/article/m/show/id/$id")
            .header("Origin", cardRoot)
            .get()
            .build()
        val dto = executeJson<ArticleDetailResponseDto>(request)
        val data = dto.data ?: throw WeiboApiException.ParseError("头条文章内容为空")
        val blocks = parseArticleContentBlocks(data.content)
        val paragraphs = blocks.filterIsInstance<ArticleContentBlock.Text>().map { it.text }
        return WeiboArticleDetail(
            id = data.id.ifBlank { data.objectId.substringAfter(':', id) }.ifBlank { id },
            title = data.title,
            summary = data.summary,
            paragraphs = paragraphs,
            coverUrl = DtoMappers.sanitizeHttpsUrl(data.coverImg),
            createdAt = data.completeCreateAt.ifBlank { data.createAt },
            readCount = data.readCount,
            author = data.userinfo?.toDomain(),
            blocks = blocks,
            sourceUrl = DtoMappers.sanitizeHttpsUrl(data.url)
                .ifBlank { DtoMappers.sanitizeHttpsUrl(fallbackPageUrl) }
                .ifBlank { "$cardRoot/article/m/show/id/$id" },
        )
    }

    private suspend fun resolveArticleIdByRedirect(startUrl: String): String? =
        withContext(Dispatchers.IO) {
            var currentUrl = startUrl
            repeat(3) {
                val request = Request.Builder()
                    .url(currentUrl)
                    .header("Referer", WeiboSubdomains.REFERER_WEIBO_HOME)
                    .get()
                    .build()
                val location = runCatching {
                    client.newCall(request).execute().use { res ->
                        res.header("Location")
                    }
                }.getOrNull().orEmpty()
                if (location.isBlank()) return@withContext null
                val nextUrl = runCatching {
                    currentUrl.toHttpUrl().resolve(location)?.toString() ?: location
                }.getOrDefault(location)
                val extracted = ARTICLE_CANONICAL_ID_REGEX.find(nextUrl)?.groupValues?.getOrNull(1)
                if (!extracted.isNullOrBlank()) return@withContext extracted
                currentUrl = nextUrl
            }
            null
        }

    private fun parseArticleContentBlocks(rawHtml: String): List<ArticleContentBlock> {
        if (rawHtml.isBlank()) return emptyList()
        val blocks = mutableListOf<ArticleContentBlock>()
        var cursor = 0
        ARTICLE_IMG_TAG_REGEX.findAll(rawHtml).forEach { match ->
            if (match.range.first > cursor) {
                appendTextParagraphs(rawHtml.substring(cursor, match.range.first), blocks)
            }
            val attrs = match.groupValues.getOrNull(1).orEmpty()
            val dataSrc = ARTICLE_DATA_SRC_REGEX.find(attrs)?.groupValues?.getOrNull(1).orEmpty()
            val src = ARTICLE_SRC_REGEX.find(attrs)?.groupValues?.getOrNull(1).orEmpty()
            val chosen = listOf(dataSrc, src)
                .firstOrNull { candidate ->
                    val trimmed = candidate.trim()
                    trimmed.isNotBlank() && !trimmed.startsWith("data:", ignoreCase = true)
                }
                ?.let { DtoMappers.sanitizeHttpsUrl(it) }
            if (!chosen.isNullOrBlank() && chosen.startsWith("https://")) {
                blocks += ArticleContentBlock.Image(chosen)
            }
            cursor = match.range.last + 1
        }
        if (cursor < rawHtml.length) {
            appendTextParagraphs(rawHtml.substring(cursor), blocks)
        }
        return blocks
    }

    private fun appendTextParagraphs(htmlSlice: String, out: MutableList<ArticleContentBlock>) {
        val cleaned = RichTextParser.decodeEntities(
            htmlSlice
                .replace(ARTICLE_BLOCK_BREAK_REGEX, "\n")
                .replace(ARTICLE_ANY_TAG_REGEX, ""),
        )
        cleaned.lines()
            .map { it.replace("\u200B", "").trim() }
            .filter { it.isNotEmpty() }
            .forEach { out += ArticleContentBlock.Text(it) }
    }

    suspend fun getEmoticonMap(): Map<String, String> {
        val url = "$rootUrl/ajax/statuses/config".toHttpUrl()
        val request = Request.Builder().url(url).get().build()
        val root = executeJson<JsonObject>(request)
        val result = LinkedHashMap<String, String>(512)
        extractEmoticons(root, result)
        return result
    }

    private fun extractEmoticons(element: JsonElement, out: MutableMap<String, String>) {
        when (element) {
            is JsonObject -> {
                val phrase = element["phrase"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawUrl = element["url"]?.jsonPrimitive?.contentOrNull
                    ?: element["icon"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (phrase.startsWith("[") && phrase.endsWith("]") && rawUrl.isNotBlank()) {
                    out.putIfAbsent(phrase, DtoMappers.sanitizeHttpsUrl(rawUrl))
                }
                element.values.forEach { child -> extractEmoticons(child, out) }
            }
            is JsonArray -> {
                element.forEach { child -> extractEmoticons(child, out) }
            }
            else -> Unit
        }
    }

    private suspend inline fun <reified T> executeJson(request: Request): T =
        withContext(Dispatchers.IO) {
            val response = try {
                client.newCall(request).execute()
            } catch (e: IOException) {
                throw WeiboApiException.NetworkError("网络连接异常：${e.message}", e)
            }

            response.use { res ->
                val code = res.code
                val bodyString = res.body?.string().orEmpty()
                val trimmed = bodyString.trimStart()

                if (code in 300..399 || code == 401) {
                    throw WeiboApiException.SessionExpired("登录会话已过期 (HTTP $code)")
                }
                if (trimmed.startsWith("<")) {
                    throw WeiboApiException.SessionExpired("会话已失效或被重定向至登录页")
                }
                if (code == 403) {
                    throw WeiboApiException.SessionExpired("访问受限 (HTTP 403)，请重新登录或稍后再试")
                }
                if (code !in 200..299) {
                    throw WeiboApiException.HttpError(code, "请求失败 (HTTP $code)")
                }

                val rootObj = try {
                    WeiboJson.parseToJsonElement(bodyString) as? JsonObject
                } catch (e: Exception) {
                    throw WeiboApiException.ParseError("响应 JSON 解析失败", e)
                } ?: throw WeiboApiException.ParseError("响应格式非 JSON 对象")

                val msgHint = (rootObj["msg"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                val okVal = rootObj["ok"]?.jsonPrimitive?.intOrNull
                if (okVal != null && okVal <= 0) {
                    val urlHint = rootObj["url"]?.jsonPrimitive?.content.orEmpty()
                    if (urlHint.contains("login", ignoreCase = true) ||
                        urlHint.contains("passport", ignoreCase = true)
                    ) {
                        throw WeiboApiException.SessionExpired("登录状态已过期，请重新登录")
                    }
                    val suffix = msgHint?.let { "：$it" } ?: "，可能触发风控或参数失效"
                    throw WeiboApiException.RiskControl("接口返回异常 (ok=$okVal)$suffix")
                }

                val codeVal = rootObj["code"]?.jsonPrimitive?.intOrNull
                if (okVal == null && codeVal != null && codeVal != 100000 && codeVal != 1) {
                    val suffix = msgHint?.let { "：$it" } ?: ""
                    throw WeiboApiException.RiskControl("接口返回异常 (code=$codeVal)$suffix")
                }

                try {
                    WeiboJson.decodeFromJsonElement<T>(rootObj)
                } catch (e: Exception) {
                    throw WeiboApiException.ParseError("数据模型解析失败：${e.message}", e)
                }
            }
        }

    suspend fun resolveShortUrl(shortUrl: String, maxHops: Int = 3): String {
        return resolveRedirectUrl(
            url = shortUrl,
            maxHops = maxHops,
            shouldFollow = WeiboLinkRouter::isWeiboShortUrl,
        )
    }

    internal suspend fun resolveRedirectUrl(
        url: String,
        maxHops: Int = 3,
        shouldFollow: (String) -> Boolean,
    ): String = withContext(Dispatchers.IO) {
        val noRedirectClient = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        var current = url.trim()
        repeat(maxHops.coerceAtLeast(0)) {
            if (!shouldFollow(current)) return@withContext current
            val baseHttpUrl = runCatching { current.toHttpUrl() }.getOrNull() ?: return@withContext current
            val location = runCatching {
                val headReq = Request.Builder().url(baseHttpUrl).head().build()
                val fromHead = noRedirectClient.newCall(headReq).execute().use { resp ->
                    if (resp.isRedirect) resp.header("Location") else null
                }
                if (!fromHead.isNullOrBlank()) {
                    fromHead
                } else {
                    val getReq = Request.Builder()
                        .url(baseHttpUrl)
                        .header("Range", "bytes=0-0")
                        .get()
                        .build()
                    noRedirectClient.newCall(getReq).execute().use { resp ->
                        if (resp.isRedirect) resp.header("Location") else null
                    }
                }
            }.getOrNull() ?: return@withContext current
            val resolved = baseHttpUrl.resolve(location)?.toString().orEmpty()
            if (resolved.isBlank() || resolved == current) return@withContext current
            current = resolved
        }
        current
    }

    private companion object {
        val ARTICLE_CANONICAL_ID_REGEX = Regex("""(?:^|[^0-9])(23\d{14,})(?:$|[^0-9])""")
        val ARTICLE_IMG_TAG_REGEX = Regex("""<img\b([^>]*)>""", setOf(RegexOption.IGNORE_CASE))
        val ARTICLE_DATA_SRC_REGEX = Regex("""\bdata-src\s*=\s*["']([^"']+)["']""", setOf(RegexOption.IGNORE_CASE))
        val ARTICLE_SRC_REGEX = Regex("""\bsrc\s*=\s*["']([^"']+)["']""", setOf(RegexOption.IGNORE_CASE))
        val ARTICLE_BLOCK_BREAK_REGEX = Regex("""</p>|</div>|<br\s*/?>""", setOf(RegexOption.IGNORE_CASE))
        val ARTICLE_ANY_TAG_REGEX = Regex("""<[^>]+>""")
    }
}
