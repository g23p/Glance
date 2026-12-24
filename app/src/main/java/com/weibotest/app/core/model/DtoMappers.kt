package com.weibotest.app.core.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

object DtoMappers {

    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val inlineDataPidRegex = Regex("""data-pid\s*=\s*["']?([A-Za-z0-9]+)["']?""", RegexOption.IGNORE_CASE)
    private val commentPicOwnerRegex = Regex("""compic_id/1022:232975(\d+)""")
    private val articleNumericIdRegex = Regex("""(?:^|[^0-9])(23\d{14,})(?:$|[^0-9])""")
    private val articleUrlIdRegex = Regex(
        pattern = """(?:[?&#/]|^)id[=/]((?:1022:)?[A-Za-z0-9_]+)""",
        options = setOf(RegexOption.IGNORE_CASE),
    )
    private val compactNumberRegex = Regex("""(\d+(?:\.\d+)?)""")
    private val voteIdQueryRegex = Regex("""(?:[?&]|^)vote_id=([^&]+)""", RegexOption.IGNORE_CASE)
    private val voteObjectIdRegex = Regex("""231716([A-Za-z0-9_-]+)""")
    private val voteWebUrlRegex = Regex("""https?://vote\.weibo\.com/[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val wrappedUrlParamRegex = Regex("""(?:[?&])url=([^&]+)""", RegexOption.IGNORE_CASE)
    private val tcnUrlRegex = Regex("""https?://t\.cn/[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)
    private val weiboDateParser = ThreadLocal.withInitial {
        // Example: "Mon Dec 15 18:20:30 +0800 2026"
        SimpleDateFormat("EEE MMM dd HH:mm:ss Z yyyy", Locale.ENGLISH)
    }
    private val HH_MM_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
    private val MONTH_DAY_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)
    private val YEAR_MONTH_DAY_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.CHINA)

    fun sanitizeHttpsUrl(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> "https://${trimmed.removePrefix("http://")}"
            else -> trimmed
        }
    }

    fun UserDto.toDomain(): WeiboUser {
        val uid = idstr.ifBlank { if (id > 0L) id.toString() else "" }
        val avatar = sanitizeHttpsUrl(avatarLarge.ifBlank { profileImageUrl.ifBlank { avatarHd } })
        val hd = sanitizeHttpsUrl(avatarHd.ifBlank { avatarLarge.ifBlank { profileImageUrl } })
        return WeiboUser(
            id = uid,
            screenName = screenName.ifBlank { "微博用户" },
            avatarUrl = avatar,
            avatarHdUrl = hd,
            verified = verified,
            verifiedType = verifiedType,
            verifiedReason = verifiedReason,
            description = description,
            location = location,
            gender = gender,
            followersCount = followersCount,
            followersCountText = followersCountStr.ifBlank {
                if (followersCount >= 10_000) RichTextParser.formatCompactCount(followersCount.toInt())
                else followersCount.toString()
            },
            friendsCount = friendsCount,
            statusesCount = statusesCount,
            following = following,
            followMe = followMe,
            coverImageUrl = sanitizeHttpsUrl(coverImagePhone),
        )
    }

    fun StatusDto.toDomain(forceHasVideo: Boolean = false): WeiboPost {
        val postId = idstr.ifBlank { mid.ifBlank { if (id > 0L) id.toString() else mblogid } }
        val resolvedImages = mapImages()
        val rawVideos = mapVideos()
        val rawVote = mapVote()
        val rawArticle = mapArticle()
        val baseRetweeted = retweetedStatus?.takeIf { !it.isAd }?.toDomain()

        // Avoid duplicate video/vote/article cards when outer repost mirrors retweeted_status page_info
        val retweeted = if (baseRetweeted != null && baseRetweeted.allVideos.isEmpty() && rawVideos.isNotEmpty()) {
            retweetedStatus!!.toDomain(forceHasVideo = true).copy(video = rawVideos.first(), videos = rawVideos)
        } else {
            baseRetweeted
        }
        val resolvedVideos = if (retweeted != null) emptyList() else rawVideos
        val resolvedVideo = resolvedVideos.firstOrNull()
        val resolvedVote = if (retweeted?.vote != null) null else rawVote
        val resolvedArticle = if (retweeted?.article != null) null else rawArticle

        val cleanSource = RichTextParser.decodeEntities(htmlTagRegex.replace(source, "")).trim()
        val cleanRegion = regionName.removePrefix("发布于").trim()
        val createdDisplay = formatRelativeTime(createdAt)
        val editedDisplay = if (editAt.isNotBlank()) formatRelativeTime(editAt) else ""
        val metaLine = buildList {
            if (createdDisplay.isNotBlank()) add(createdDisplay)
            if (cleanRegion.isNotBlank()) add("IP属地 $cleanRegion")
            if (cleanSource.isNotBlank()) add(cleanSource)
        }.joinToString(" · ")
        val segments = RichTextParser.parse(
            htmlText = text,
            rawText = textRaw,
            urlStruct = urlStruct,
            omitVideoLinks = forceHasVideo || resolvedVideos.isNotEmpty(),
        )
        val typeKey = buildString {
            append(if (resolvedImages.isNotEmpty()) "I${resolvedImages.size.coerceAtMost(9)}" else "I0")
            append(if (resolvedVideos.isNotEmpty()) "_V${resolvedVideos.size.coerceAtMost(9)}" else "")
            append(if (resolvedVote != null) "_P" else "")
            append(if (resolvedArticle != null) "_A" else "")
            append(if (retweeted != null) "_R" else "")
        }

        return WeiboPost(
            id = postId,
            mblogid = mblogid.ifBlank { postId },
            author = user?.toDomain() ?: WeiboUser(
                id = "",
                screenName = "未知用户",
                avatarUrl = "",
                avatarHdUrl = "",
            ),
            createdAtDisplay = createdDisplay,
            createdAtRaw = createdAt,
            source = cleanSource,
            regionName = cleanRegion,
            segments = segments,
            rawText = textRaw.ifBlank { RichTextParser.stripToPlainText(text, textRaw) },
            isLongText = isLongText,
            isLongTextLoaded = false,
            repostsCount = repostsCount,
            commentsCount = commentsCount,
            attitudesCount = attitudesCount,
            editCount = editCount,
            editedAtDisplay = editedDisplay,
            favorited = favorited,
            liked = attitudesStatus > 0,
            images = resolvedImages,
            video = resolvedVideo,
            videos = resolvedVideos,
            vote = resolvedVote,
            article = resolvedArticle,
            retweetedPost = retweeted,
            metaLine = metaLine,
            repostsText = RichTextParser.formatCompactCount(repostsCount).ifBlank { "转发" },
            commentsText = RichTextParser.formatCompactCount(commentsCount).ifBlank { "评论" },
            attitudesText = RichTextParser.formatCompactCount(attitudesCount).ifBlank { "赞" },
            contentTypeKey = typeKey,
        )
    }

    private fun StatusDto.mapImages(): List<WeiboImage> {
        val candidates = mutableListOf<WeiboImage>()
        candidates += mapPicMap(picIds = picIds, picInfos = picInfos)
        for (item in mixMediaInfo?.items.orEmpty()) {
            if (isMixVideoItem(item)) continue
            val dataObj = item.data as? JsonObject ?: continue
            val picDto = runCatching {
                WeiboJson.decodeFromJsonElement(PicInfoDto.serializer(), dataObj)
            }.getOrNull() ?: continue
            mapPicInfo(item.id, picDto)?.let { candidates += it }
        }
        for (struct in urlStruct) {
            if (struct.picIds.isNotEmpty() || struct.picInfos.isNotEmpty()) {
                candidates += mapPicMap(picIds = struct.picIds, picInfos = struct.picInfos)
            }
        }
        if (candidates.isEmpty() &&
            text.contains("data-pid", ignoreCase = true) &&
            text.contains("查看图片")
        ) {
            val pids = inlineDataPidRegex.findAll(text)
                .mapNotNull { it.groupValues.getOrNull(1)?.takeIf(String::isNotBlank) }
                .distinct()
            for (pid in pids) {
                candidates += WeiboImage(
                    picId = pid,
                    thumbUrl = "https://wx1.sinaimg.cn/bmiddle/$pid.jpg",
                    largeUrl = "https://wx1.sinaimg.cn/large/$pid.jpg",
                    width = 0,
                    height = 0,
                )
            }
        }
        if (candidates.isEmpty()) return emptyList()
        val seenIds = HashSet<String>(candidates.size)
        val seenUrls = HashSet<String>(candidates.size)
        return buildList {
            for (img in candidates) {
                if (img.picId.isNotBlank() && !seenIds.add(img.picId)) continue
                if (img.picId.isBlank() && img.largeUrl.isNotBlank() && !seenUrls.add(img.largeUrl)) continue
                if (img.largeUrl.isNotBlank()) seenUrls.add(img.largeUrl)
                add(img)
            }
        }
    }

    private fun mapPicMap(
        picIds: List<String>,
        picInfos: Map<String, PicInfoDto>,
    ): List<WeiboImage> {
        val orderedIds = when {
            picIds.isNotEmpty() -> picIds
            picInfos.isNotEmpty() -> picInfos.keys.toList()
            else -> return emptyList()
        }
        return orderedIds.mapNotNull { pid ->
            if (pid.isBlank()) return@mapNotNull null
            val info = picInfos[pid]
            if (info == null) {
                // Timeline JSON may omit pic_infos entries for images beyond index 9
                WeiboImage(
                    picId = pid,
                    thumbUrl = "https://wx1.sinaimg.cn/orj360/$pid.jpg",
                    largeUrl = "https://wx1.sinaimg.cn/large/$pid.jpg",
                    width = 0,
                    height = 0,
                )
            } else {
                mapPicInfo(pid, info)
            }
        }
    }

    private fun mapPicInfo(pid: String, info: PicInfoDto): WeiboImage? {
        val thumb = info.bmiddle?.takeIf { it.url.isNotBlank() }
            ?: info.thumbnail?.takeIf { it.url.isNotBlank() }
            ?: info.large
        val large = info.largest?.takeIf { it.url.isNotBlank() }
            ?: info.mw2000?.takeIf { it.url.isNotBlank() }
            ?: info.woriginal?.takeIf { it.url.isNotBlank() }
            ?: info.original?.takeIf { it.url.isNotBlank() }
            ?: info.large?.takeIf { it.url.isNotBlank() }
            ?: thumb
        val thumbUrl = sanitizeHttpsUrl(thumb?.url.orEmpty())
        val resolvedLargeUrl = sanitizeHttpsUrl(large?.url.orEmpty()).ifBlank { thumbUrl }
        if (thumbUrl.isBlank() && resolvedLargeUrl.isBlank()) return null

        val previewCandidate = info.original?.takeIf { it.url.isNotBlank() }
            ?: info.large?.takeIf { it.url.isNotBlank() }
        val resolvedPreviewUrl = sanitizeHttpsUrl(previewCandidate?.url.orEmpty())
            .takeIf { it.isNotBlank() && it != resolvedLargeUrl }
            .orEmpty()

        val rawLiveVideo = listOf(info.video, info.videoSrc, info.videoSrcSnake, info.videoHd)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val lowerType = info.type.lowercase(Locale.US)
        val kind = when {
            lowerType == "gif" -> MediaKind.GIF
            lowerType == "livephoto" || lowerType == "live_photo" ||
                rawLiveVideo.contains("livephoto", ignoreCase = true) -> MediaKind.LIVE_PHOTO
            else -> MediaKind.IMAGE
        }
        return WeiboImage(
            picId = info.picId.ifBlank { pid },
            thumbUrl = thumbUrl.ifBlank { resolvedLargeUrl },
            largeUrl = resolvedLargeUrl,
            width = (large?.width ?: thumb?.width ?: 0),
            height = (large?.height ?: thumb?.height ?: 0),
            kind = kind,
            liveVideoUrl = if (kind == MediaKind.LIVE_PHOTO) {
                normalizeLivePhotoVideoUrl(rawLiveVideo)
            } else {
                sanitizeHttpsUrl(rawLiveVideo)
            },
            previewUrl = resolvedPreviewUrl,
        )
    }

    fun normalizeLivePhotoVideoUrl(rawUrl: String): String {
        val url = sanitizeHttpsUrl(rawUrl)
        if (url.isBlank()) return ""
        val host = extractHostLower(url)
        val isLivePhotoHost = host.startsWith("livephoto") && host.endsWith(".sinaimg.cn")
        if (!isLivePhotoHost) return url
        val query = url.substringAfter('?', "").lowercase(Locale.US)
        val hasSignature = query.contains("ssig=") || query.contains("expires=")
        return if (hasSignature) {
            url
        } else {
            "https://video.weibo.com/media/play?livephoto=${URLEncoder.encode(url, "UTF-8")}"
        }
    }

    fun buildLivePhotoPlayProxyUrl(rawUrl: String): String? {
        val url = sanitizeHttpsUrl(rawUrl)
        if (url.isBlank()) return null
        val host = extractHostLower(url)
        if (!(host.startsWith("livephoto") && host.endsWith(".sinaimg.cn"))) return null
        val baseUrl = url.substringBefore('?')
        return "https://video.weibo.com/media/play?livephoto=${URLEncoder.encode(baseUrl, "UTF-8")}"
    }

    private fun extractHostLower(url: String): String =
        runCatching { URI(url).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")

    private fun isMixVideoItem(item: MixMediaItemDto): Boolean {
        if (item.type.equals("video", ignoreCase = true)) return true
        val dataObj = item.data as? JsonObject ?: return false
        val objectType = (dataObj["object_type"] as? JsonPrimitive)?.contentOrNull
        return objectType.equals("video", ignoreCase = true) || dataObj["media_info"] is JsonObject
    }

    private fun extractMixVideoCover(dataObj: JsonObject): String {
        fun urlFromPicMap(picObj: JsonObject?): String? {
            if (picObj == null) return null
            for (key in listOf("pic_big", "pic_middle", "pic_small")) {
                val nested = picObj[key] as? JsonObject ?: continue
                val url = (nested["url"] as? JsonPrimitive)?.contentOrNull
                if (!url.isNullOrBlank()) return url
            }
            return null
        }
        val fromPicInfo = urlFromPicMap(dataObj["pic_info"] as? JsonObject)
        if (!fromPicInfo.isNullOrBlank()) return fromPicInfo
        val mediaInfo = dataObj["media_info"] as? JsonObject
        return urlFromPicMap(mediaInfo?.get("big_pic_info") as? JsonObject).orEmpty()
    }

    private fun StatusDto.mapVideos(): List<WeiboVideo> {
        val collected = mutableListOf<WeiboVideo>()
        val seenIds = HashSet<String>()
        val seenUrls = HashSet<String>()

        fun addIfUnique(video: WeiboVideo?) {
            if (video == null) return
            if (video.id.isNotBlank() && !seenIds.add(video.id)) return
            if (video.id.isBlank() && video.playUrl.isNotBlank() && !seenUrls.add(video.playUrl)) return
            if (video.playUrl.isNotBlank()) seenUrls.add(video.playUrl)
            collected.add(video)
        }

        for (item in mixMediaInfo?.items.orEmpty()) {
            if (!isMixVideoItem(item)) continue
            val dataObj = item.data as? JsonObject ?: continue
            val page = runCatching {
                WeiboJson.decodeFromJsonElement(PageInfoDto.serializer(), dataObj)
            }.getOrNull() ?: continue
            val fallbackCover = extractMixVideoCover(dataObj)
            addIfUnique(
                mapVideoFromPage(
                    page = page,
                    fallbackId = item.id,
                    fallbackCoverUrl = fallbackCover,
                ),
            )
        }

        pageInfo?.let { addIfUnique(mapVideoFromPage(it)) }
        return collected
    }

    private fun mapVideoFromPage(
        page: PageInfoDto,
        fallbackId: String = "",
        fallbackCoverUrl: String = "",
    ): WeiboVideo? {
        if (!page.objectType.equals("video", ignoreCase = true) && page.mediaInfo == null) {
            return null
        }
        val media = page.mediaInfo ?: return null
        val playbackCandidate = media.playbackList
            .mapNotNull { it.playInfo }
            .filter { info ->
                info.url.isNotBlank() &&
                    (info.mime.isBlank() || info.mime.startsWith("video/", ignoreCase = true)) &&
                    !info.label.contains("scrubber", ignoreCase = true) &&
                    !info.protocol.equals("dash", ignoreCase = true)
            }
            .sortedByDescending { it.bitrate }
            .firstOrNull()

        val bestUrl = sanitizeHttpsUrl(
            playbackCandidate?.url?.ifBlank { null }
                ?: media.mp4720pMp4.ifBlank { null }
                ?: media.mp4HdUrl.ifBlank { null }
                ?: media.streamUrlHd.ifBlank { null }
                ?: media.streamUrl.ifBlank { null }
                ?: media.mp4SdUrl.ifBlank { null }
                ?: media.h265Mp4Hd
        )
        if (bestUrl.isBlank()) return null

        return WeiboVideo(
            id = fallbackId.ifBlank { page.objectId.ifBlank { page.pageId } },
            title = page.pageTitle.ifBlank { page.content1 },
            coverUrl = sanitizeHttpsUrl(page.pagePic.ifBlank { fallbackCoverUrl }),
            playUrl = bestUrl,
            durationSeconds = media.duration.toInt().coerceAtLeast(0),
            isVertical = media.videoOrientation.equals("vertical", ignoreCase = true),
            qualityLabel = playbackCandidate?.qualityLabel.orEmpty(),
        )
    }

    internal fun parseCompactCount(raw: String): Int {
        val cleaned = raw.replace(",", "").trim()
        if (cleaned.isEmpty()) return 0
        val value = compactNumberRegex.find(cleaned)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return 0
        val scaled = when {
            cleaned.contains("亿") -> value * 100_000_000.0
            cleaned.contains("万") -> value * 10_000.0
            else -> value
        }
        return scaled.coerceIn(0.0, Int.MAX_VALUE.toDouble()).toInt()
    }

    private fun decodeUrlLenient(raw: String): String =
        if (raw.contains('%')) {
            runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        } else {
            raw
        }

    internal fun extractVotePageUrl(vararg candidates: String): String {
        for (raw in candidates) {
            if (raw.isBlank()) continue
            val direct = voteWebUrlRegex.find(raw)?.value
            if (!direct.isNullOrBlank()) return sanitizeHttpsUrl(direct)
            val wrappedParam = wrappedUrlParamRegex.find(raw)?.groupValues?.getOrNull(1)
            if (!wrappedParam.isNullOrBlank()) {
                val decodedParam = decodeUrlLenient(wrappedParam)
                val nested = voteWebUrlRegex.find(decodedParam)?.value
                if (!nested.isNullOrBlank()) return sanitizeHttpsUrl(nested)
            }
            val decoded = decodeUrlLenient(raw)
            if (decoded != raw) {
                val found = voteWebUrlRegex.find(decoded)?.value
                if (!found.isNullOrBlank()) return sanitizeHttpsUrl(found)
            }
        }
        return ""
    }

    internal fun extractVoteId(vararg candidates: String): String {
        val expanded = candidates.flatMap { raw ->
            if (raw.isBlank()) {
                emptyList()
            } else {
                val decoded = decodeUrlLenient(raw)
                if (decoded != raw) listOf(raw, decoded) else listOf(raw)
            }
        }
        for (raw in expanded) {
            voteIdQueryRegex.find(raw)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        for (raw in expanded) {
            voteObjectIdRegex.find(raw)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return ""
    }

    private fun CardInfoDto.findVoteObject(): VoteObjectDto? = voteObject ?: voteInfo

    private fun PageCardItemDto.findVoteObject(): VoteObjectDto? =
        voteObject ?: voteInfo ?: cardInfo?.findVoteObject()

    private fun formatVoteEndTime(
        endTimeSec: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val endMillis = endTimeSec * 1000L
        if (endMillis <= nowMillis) return "已结束"
        val endZdt = Instant.ofEpochMilli(endMillis).atZone(zoneId)
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val formatted = if (endZdt.year == nowZdt.year) {
            endZdt.format(MONTH_DAY_TIME_FORMATTER)
        } else {
            endZdt.format(YEAR_MONTH_DAY_TIME_FORMATTER)
        }
        return "截止 $formatted"
    }

    private fun StatusDto.mapVote(): WeiboVote? {
        val page = pageInfo
        val voteObj = page?.cardInfo?.findVoteObject()
            ?: page?.voteObject
            ?: page?.voteInfo
            ?: page?.mediaInfo?.voteObject
            ?: page?.cards?.firstNotNullOfOrNull { it.findVoteObject() }
            ?: voteObject
            ?: cardInfo?.findVoteObject()
            ?: urlStruct.firstNotNullOfOrNull { it.voteObject ?: it.cardInfo?.findVoteObject() }
        val voteStruct = urlStruct.firstOrNull { u ->
            u.voteObject != null ||
                u.cardInfo?.findVoteObject() != null ||
                u.objectType.equals("hudongvote", ignoreCase = true) ||
                u.objectType.equals("vote", ignoreCase = true) ||
                u.pageId.contains("231716") ||
                u.objectId.contains("231716") ||
                u.actionlog?.oid?.contains("231716") == true ||
                u.urlTypePic.contains("vote", ignoreCase = true) ||
                extractVotePageUrl(u.longUrl, u.oriUrl).isNotBlank()
        }
        val isVotePage = page != null && (
            page.objectType.equals("hudongvote", ignoreCase = true) ||
                page.objectType.equals("vote", ignoreCase = true) ||
                page.type.equals("vote", ignoreCase = true) ||
                page.pageId.contains("231716") ||
                page.objectId.contains("231716") ||
                page.cardInfo?.cardType == 122 ||
                extractVotePageUrl(
                    page.cardInfo?.h5TargetUrl.orEmpty(),
                    page.cardInfo?.pageUrl.orEmpty(),
                    page.h5TargetUrl,
                    page.pageUrl,
                    page.actionUrl,
                ).isNotBlank()
            )
        if (voteObj != null || isVotePage || voteStruct != null) {
            val urlCandidates = arrayOf(
                voteObj?.url.orEmpty(),
                page?.cardInfo?.h5TargetUrl.orEmpty(),
                page?.cardInfo?.pageUrl.orEmpty(),
                page?.h5TargetUrl.orEmpty(),
                page?.pageUrl.orEmpty(),
                page?.actionUrl.orEmpty(),
                voteStruct?.longUrl.orEmpty(),
                voteStruct?.oriUrl.orEmpty(),
                voteStruct?.shortUrl.orEmpty(),
            )
            val extractedId = voteObj?.id?.takeIf { it.isNotBlank() }
                ?: extractVoteId(
                    *urlCandidates,
                    page?.objectId.orEmpty(),
                    page?.pageId.orEmpty(),
                    voteStruct?.objectId.orEmpty(),
                    voteStruct?.pageId.orEmpty(),
                    voteStruct?.actionlog?.oid.orEmpty(),
                )
            val resolvedPageUrl = extractVotePageUrl(*urlCandidates)
                .ifBlank {
                    extractedId.takeIf { it.contains("_") }
                        ?.let { "https://vote.weibo.com/h5/index/index?vote_id=$it" }
                        .orEmpty()
                }
                .ifBlank { sanitizeHttpsUrl(voteStruct?.shortUrl.orEmpty()) }
            val options = voteObj?.items.orEmpty()
                .filter { it.content.isNotBlank() }
                .mapIndexed { index, opt ->
                    WeiboVoteOption(
                        id = opt.id.ifBlank { index.toString() },
                        title = opt.content,
                        votes = parseCompactCount(opt.numRaw),
                        voted = opt.selected,
                        picUrl = sanitizeHttpsUrl(opt.picUrl),
                        ratio = if (opt.partRatio in 0.0..1.0) opt.partRatio.toFloat() else -1f,
                    )
                }
            val rawPartStr = voteObj?.partNumRaw.orEmpty()
                .ifBlank {
                    page?.content1?.takeIf { it.contains("参与") || it.contains("票") }.orEmpty()
                }
            val totalParticipants = parseCompactCount(rawPartStr)
            val participantsText = if (rawPartStr.contains("万") || rawPartStr.contains("亿")) {
                rawPartStr.trim()
            } else {
                ""
            }
            val endTimeText = voteObj?.endTimeDesc.orEmpty()
                .ifBlank { page?.content2?.takeIf { it.isNotBlank() && it != page.content1 }.orEmpty() }
                .ifBlank { if ((voteObj?.endTime ?: 0L) > 0L) formatVoteEndTime(voteObj!!.endTime) else "" }
            val isEnded = (voteObj?.state == 2) ||
                ((voteObj?.endTime ?: 0L) > 0L && voteObj!!.endTime * 1000L < System.currentTimeMillis()) ||
                endTimeText.contains("已结束")
            val title = voteObj?.title.orEmpty()
                .ifBlank { page?.cardInfo?.pageTitle.orEmpty() }
                .ifBlank { page?.pageTitle.orEmpty() }
                .ifBlank { page?.pageDesc.orEmpty() }
                .ifBlank { voteStruct?.urlTitle?.takeIf { it != "网页链接" }.orEmpty() }
                .ifBlank { "微博投票" }
            val choiceCount = maxOf(voteObj?.choiceCnt ?: 1, if (voteObj?.isMultiSelect == true) 2 else 1)
            return WeiboVote(
                id = extractedId,
                title = title,
                totalParticipants = totalParticipants,
                options = options,
                pageUrl = resolvedPageUrl,
                participantsText = participantsText,
                endTimeText = endTimeText,
                choiceCount = choiceCount,
                isEnded = isEnded,
                hasVoted = (voteObj?.isVoted == true) || options.any { it.voted },
            )
        }
        if (isVote && retweetedStatus == null) {
            val fallbackShortUrl = urlStruct.lastOrNull { it.shortUrl.contains("t.cn/", ignoreCase = true) }?.shortUrl
                ?: tcnUrlRegex.findAll(text.ifBlank { textRaw }).lastOrNull()?.value
            if (!fallbackShortUrl.isNullOrBlank()) {
                return WeiboVote(
                    id = "",
                    title = "微博投票",
                    totalParticipants = 0,
                    options = emptyList(),
                    pageUrl = sanitizeHttpsUrl(fallbackShortUrl),
                )
            }
        }
        return null
    }

    private fun StatusDto.mapArticle(): WeiboArticleCard? {
        val page = pageInfo ?: return null
        if (!page.objectType.equals("article", ignoreCase = true) &&
            !page.type.equals("article", ignoreCase = true) &&
            !page.pageUrl.contains("card.weibo.com/article", ignoreCase = true) &&
            !page.pageUrl.contains("weibo.com/ttarticle", ignoreCase = true)
        ) {
            return null
        }
        val articleId = extractArticleId(page.objectId, page.pageUrl, page.pageId) ?: return null
        return WeiboArticleCard(
            articleId = articleId,
            title = page.pageTitle.ifBlank { page.content1.ifBlank { "头条文章" } },
            summary = page.content2,
            coverUrl = sanitizeHttpsUrl(page.pagePic),
            pageUrl = sanitizeHttpsUrl(page.pageUrl),
        )
    }

    fun extractArticleId(
        objectId: String,
        pageUrl: String,
        pageId: String = "",
    ): String? {
        for (candidate in listOf(objectId, pageId)) {
            val canonical = articleNumericIdRegex.find(candidate)?.groupValues?.getOrNull(1)
            if (!canonical.isNullOrBlank()) return canonical
        }
        val urlParamId = articleUrlIdRegex.find(pageUrl)
            ?.groupValues
            ?.getOrNull(1)
            ?.substringAfter(':')
            ?.takeIf { it.isNotBlank() }
        if (urlParamId != null) return urlParamId
        val fallbackUrlNumeric = articleNumericIdRegex.find(pageUrl)?.groupValues?.getOrNull(1)
        if (!fallbackUrlNumeric.isNullOrBlank()) return fallbackUrlNumeric
        val fromObjectId = objectId.substringAfter(':', objectId).trim()
        if (fromObjectId.isNotBlank()) return fromObjectId
        return pageId.substringAfter(':', pageId).trim().takeIf { it.isNotBlank() }
    }

    private fun UrlStructDto.belongsToComment(commentId: String): Boolean {
        if (commentId.isBlank()) return true
        val vipGifCommentId = (vipGif as? JsonObject)
            ?.get("comment_id")
            ?.let { (it as? JsonPrimitive)?.contentOrNull }
            ?.takeIf { it.isNotBlank() && it != "0" }
        if (vipGifCommentId != null && vipGifCommentId != commentId) {
            return false
        }
        val urlOwnerCommentId = (commentPicOwnerRegex.find(longUrl) ?: commentPicOwnerRegex.find(oriUrl))
            ?.groupValues
            ?.getOrNull(1)
        if (urlOwnerCommentId != null && urlOwnerCommentId != commentId) {
            return false
        }
        return true
    }

    private fun CommentDto.mapCommentImages(commentId: String): List<WeiboImage> {
        val candidates = mutableListOf<WeiboImage>()
        candidates += mapPicMap(picIds = picIds, picInfos = picInfos)
        if (picNum != 0) {
            for (struct in urlStruct) {
                if ((struct.picIds.isNotEmpty() || struct.picInfos.isNotEmpty()) &&
                    struct.belongsToComment(commentId)
                ) {
                    candidates += mapPicMap(picIds = struct.picIds, picInfos = struct.picInfos)
                }
            }
        }
        pic?.let { legacyPic ->
            val thumb = legacyPic.bmiddle?.takeIf { it.url.isNotBlank() }
                ?: legacyPic.thumbnail?.takeIf { it.url.isNotBlank() }
            val large = legacyPic.largest?.takeIf { it.url.isNotBlank() }
                ?: legacyPic.woriginal?.takeIf { it.url.isNotBlank() }
                ?: legacyPic.original?.takeIf { it.url.isNotBlank() }
                ?: legacyPic.large?.takeIf { it.url.isNotBlank() }
                ?: thumb
            val thumbUrl = sanitizeHttpsUrl(
                thumb?.url?.ifBlank { null }
                    ?: legacyPic.url.ifBlank { null }
                    ?: large?.url.orEmpty(),
            )
            val largeUrl = sanitizeHttpsUrl(large?.url ?: legacyPic.url)
            if (thumbUrl.isNotBlank() || largeUrl.isNotBlank()) {
                candidates += WeiboImage(
                    picId = legacyPic.pid,
                    thumbUrl = thumbUrl.ifBlank { largeUrl },
                    largeUrl = largeUrl.ifBlank { thumbUrl },
                    width = large?.width ?: thumb?.width ?: 0,
                    height = large?.height ?: thumb?.height ?: 0,
                )
            }
        }
        val seenIds = HashSet<String>(candidates.size)
        val seenUrls = HashSet<String>(candidates.size)
        return buildList {
            for (img in candidates) {
                if (img.picId.isNotBlank() && !seenIds.add(img.picId)) continue
                if (img.picId.isBlank() && img.largeUrl.isNotBlank() && !seenUrls.add(img.largeUrl)) continue
                if (img.largeUrl.isNotBlank()) seenUrls.add(img.largeUrl)
                add(img)
            }
        }
    }

    fun CommentDto.toDomain(): WeiboComment {
        val cid = idstr.ifBlank { if (id > 0L) id.toString() else "" }
        val rId = rootidstr.ifBlank { if (rootid > 0L) rootid.toString() else cid }
        val cleanSource = RichTextParser.decodeEntities(htmlTagRegex.replace(source, "")).trim()
        val resolvedImages = mapCommentImages(cid)
        val imgUrl = resolvedImages.firstOrNull()?.thumbUrl.orEmpty()
        val replyName = replyComment?.user?.screenName.orEmpty()
        return WeiboComment(
            id = cid,
            rootId = rId,
            author = user?.toDomain() ?: WeiboUser(
                id = "",
                screenName = "微博用户",
                avatarUrl = "",
                avatarHdUrl = "",
            ),
            createdAtDisplay = formatRelativeTime(createdAt),
            source = cleanSource,
            segments = RichTextParser.parse(text, textRaw),
            likeCount = likeCounts,
            liked = liked,
            likedByAuthor = isLikedByMblogAuthor,
            imageUrl = imgUrl,
            images = resolvedImages,
            subComments = comments.map { it.toDomain() },
            replyToUser = replyName,
            totalSubCountHint = comments.size,
        )
    }

    fun AllGroupsResponseDto.toChannels(currentUid: String): List<FeedChannel> {
        val list = mutableListOf<FeedChannel>()
        groups.forEach { cat ->
            cat.group.forEach { item ->
                val gid = item.gid.ifBlank { item.containerid }
                // Drop Weibo's algorithmic 10001* "全部关注" and promote 11000* chronological feed as "全部关注"
                if (gid.isNotBlank() && item.title.isNotBlank() && !gid.startsWith("10001")) {
                    val kind = if (item.type == "8888") ChannelKind.CHANNEL else ChannelKind.GROUP
                    val normalizedTitle = if (gid.startsWith("11000")) "全部关注" else item.title
                    list += FeedChannel(
                        gid = gid,
                        title = normalizedTitle,
                        category = cat.title.ifBlank { "分组" },
                        type = item.type,
                        containerId = item.containerid.ifBlank { gid },
                        kind = kind,
                    )
                }
            }
        }
        if (currentUid.isNotBlank()) {
            list += FeedChannel(
                gid = "favorites_$currentUid",
                title = "我的收藏",
                category = "个人列表",
                kind = ChannelKind.FAVORITES,
            )
            list += FeedChannel(
                gid = "liked_$currentUid",
                title = "我赞过的",
                category = "个人列表",
                kind = ChannelKind.LIKED,
            )
        }
        val deduped = list.distinctBy { it.gid }
        val defaultIdx = deduped.indexOfFirst { it.gid.startsWith("11000") }
        return if (defaultIdx > 0) {
            listOf(deduped[defaultIdx]) + deduped.filterIndexed { idx, _ -> idx != defaultIdx }
        } else {
            deduped
        }
    }

    fun formatRelativeTime(
        createdAt: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (createdAt.isBlank()) return ""
        val parsedDate: Date = try {
            weiboDateParser.get()?.parse(createdAt)
        } catch (_: Exception) {
            null
        } ?: return createdAt

        val postZdt = parsedDate.toInstant().atZone(zoneId)
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val postDate = postZdt.toLocalDate()
        val today = nowZdt.toLocalDate()
        val yesterday = today.minusDays(1)

        return when {
            postDate == today -> postZdt.format(HH_MM_FORMATTER)
            postDate == yesterday -> "昨天 ${postZdt.format(HH_MM_FORMATTER)}"
            postDate.year == today.year -> postZdt.format(MONTH_DAY_TIME_FORMATTER)
            else -> postZdt.format(YEAR_MONTH_DAY_TIME_FORMATTER)
        }
    }

    fun refreshTimeDisplay(
        post: WeiboPost,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): WeiboPost {
        val refreshedCreated = if (post.createdAtRaw.isNotBlank()) {
            formatRelativeTime(post.createdAtRaw, nowMillis, zoneId)
        } else {
            post.createdAtDisplay
        }
        val refreshedMeta = buildList {
            if (refreshedCreated.isNotBlank()) add(refreshedCreated)
            if (post.regionName.isNotBlank()) add("IP属地 ${post.regionName}")
            if (post.source.isNotBlank()) add(post.source)
        }.joinToString(" · ")
        return post.copy(
            createdAtDisplay = refreshedCreated,
            metaLine = refreshedMeta,
            retweetedPost = post.retweetedPost?.let { refreshTimeDisplay(it, nowMillis, zoneId) },
        )
    }
}
