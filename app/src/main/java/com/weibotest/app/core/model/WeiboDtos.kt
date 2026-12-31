@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.weibotest.app.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object FlexibleArticleCoverSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> element.contentOrNull ?: ""
            is JsonObject -> {
                val fullUrl = (element["full_image"] as? JsonObject)?.get("url") as? JsonPrimitive
                val imageUrl = (element["image"] as? JsonObject)?.get("url") as? JsonPrimitive
                val directUrl = element["url"] as? JsonPrimitive
                fullUrl?.contentOrNull
                    ?: imageUrl?.contentOrNull
                    ?: directUrl?.contentOrNull
                    ?: ""
            }
            else -> ""
        }
    }

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}

object TolerantUserSerializer : TolerantNullableObjectSerializer<UserDto>({ UserDto.serializer() })
object TolerantPageInfoSerializer : TolerantNullableObjectSerializer<PageInfoDto>({ PageInfoDto.serializer() })
object TolerantStatusSerializer : TolerantNullableObjectSerializer<StatusDto>({ StatusDto.serializer() })
object TolerantMediaInfoSerializer : TolerantNullableObjectSerializer<MediaInfoDto>({ MediaInfoDto.serializer() })
object TolerantVoteObjectSerializer : TolerantNullableObjectSerializer<VoteObjectDto>({ VoteObjectDto.serializer() })
object FlexibleVoteOptionListSerializer : TolerantListSerializer<VoteOptionDto>({ VoteOptionDto.serializer() })
object TolerantCardInfoSerializer : TolerantNullableObjectSerializer<CardInfoDto>({ CardInfoDto.serializer() })
object FlexiblePageCardItemListSerializer : TolerantListSerializer<PageCardItemDto>({ PageCardItemDto.serializer() })
object TolerantActionLogSerializer : TolerantNullableObjectSerializer<ActionLogDto>({ ActionLogDto.serializer() })
object FlexibleUrlStructListSerializer : TolerantListSerializer<UrlStructDto>({ UrlStructDto.serializer() })
object FlexiblePlaybackListSerializer : TolerantListSerializer<PlaybackItemDto>({ PlaybackItemDto.serializer() })
object TolerantMixMediaInfoSerializer : TolerantNullableObjectSerializer<MixMediaInfoDto>({ MixMediaInfoDto.serializer() })
object FlexibleMixMediaItemsSerializer : TolerantListSerializer<MixMediaItemDto>({ MixMediaItemDto.serializer() })
object TolerantCommentPicSerializer : TolerantNullableObjectSerializer<CommentPicDto>({ CommentPicDto.serializer() })

object FlexiblePicInfosSerializer : KSerializer<Map<String, PicInfoDto>> {
    private val delegate = MapSerializer(String.serializer(), PicInfoDto.serializer())
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): Map<String, PicInfoDto> {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val obj = jsonDecoder.decodeJsonElement() as? JsonObject ?: return emptyMap()
        val result = LinkedHashMap<String, PicInfoDto>(obj.size)
        for ((key, value) in obj) {
            runCatching { jsonDecoder.json.decodeFromJsonElement(PicInfoDto.serializer(), value) }
                .getOrNull()
                ?.let { result[key] = it }
        }
        return result
    }

    override fun serialize(encoder: Encoder, value: Map<String, PicInfoDto>) {
        delegate.serialize(encoder, value)
    }
}

@Serializable
data class FeedResponseDto(
    @Serializable(with = FlexibleIntSerializer::class)
    val ok: Int = 0,
    val statuses: List<StatusDto> = emptyList(),
    @SerialName("total_number")
    @Serializable(with = FlexibleIntSerializer::class)
    val totalNumber: Int = 0,
    @SerialName("since_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val sinceId: String = "",
    @SerialName("since_id_str")
    @Serializable(with = FlexibleStringSerializer::class)
    val sinceIdStr: String = "",
    @SerialName("max_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val maxId: String = "",
    @SerialName("max_id_str")
    @Serializable(with = FlexibleStringSerializer::class)
    val maxIdStr: String = "",
    @SerialName("next_cursor")
    @Serializable(with = FlexibleStringSerializer::class)
    val nextCursor: String = "",
) {
    fun nextMaxIdCursor(): String {
        if (maxIdStr.isNotBlank() && maxIdStr != "0") return maxIdStr
        if (maxId.isNotBlank() && maxId != "0") return maxId
        if (nextCursor.isNotBlank() && nextCursor != "0") return nextCursor
        val lastStatus = statuses.lastOrNull() ?: return ""
        return lastStatus.idstr.ifBlank {
            lastStatus.mid.ifBlank { if (lastStatus.id > 0L) lastStatus.id.toString() else "" }
        }
    }
}

@Serializable
data class StatusDto(
    @Serializable(with = FlexibleLongSerializer::class)
    val id: Long = 0L,
    @Serializable(with = FlexibleStringSerializer::class)
    val idstr: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val mid: String = "",
    val mblogid: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val source: String = "",
    @SerialName("region_name") val regionName: String = "",
    val text: String = "",
    @SerialName("text_raw") val textRaw: String = "",
    @Serializable(with = FlexibleBooleanSerializer::class)
    val isLongText: Boolean = false,
    @Serializable(with = FlexibleBooleanSerializer::class)
    val favorited: Boolean = false,
    @SerialName("attitudes_status")
    @Serializable(with = FlexibleIntSerializer::class)
    val attitudesStatus: Int = 0,
    @SerialName("reposts_count")
    @Serializable(with = FlexibleIntSerializer::class)
    val repostsCount: Int = 0,
    @SerialName("comments_count")
    @Serializable(with = FlexibleIntSerializer::class)
    val commentsCount: Int = 0,
    @SerialName("attitudes_count")
    @Serializable(with = FlexibleIntSerializer::class)
    val attitudesCount: Int = 0,
    @SerialName("edit_count")
    @Serializable(with = FlexibleIntSerializer::class)
    val editCount: Int = 0,
    @SerialName("edit_at")
    @Serializable(with = FlexibleStringSerializer::class)
    val editAt: String = "",
    @SerialName("is_vote")
    @Serializable(with = FlexibleBooleanSerializer::class)
    val isVote: Boolean = false,
    @SerialName("vote_object")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteObject: VoteObjectDto? = null,
    @SerialName("card_info")
    @Serializable(with = TolerantCardInfoSerializer::class)
    val cardInfo: CardInfoDto? = null,
    @Serializable(with = FlexibleBooleanSerializer::class)
    val isAd: Boolean = false,
    @Serializable(with = TolerantUserSerializer::class)
    val user: UserDto? = null,
    @SerialName("pic_ids")
    @Serializable(with = FlexibleStringListSerializer::class)
    val picIds: List<String> = emptyList(),
    @SerialName("pic_num")
    @Serializable(with = FlexibleIntSerializer::class)
    val picNum: Int = 0,
    @SerialName("pic_infos")
    @Serializable(with = FlexiblePicInfosSerializer::class)
    val picInfos: Map<String, PicInfoDto> = emptyMap(),
    @SerialName("page_info")
    @Serializable(with = TolerantPageInfoSerializer::class)
    val pageInfo: PageInfoDto? = null,
    @SerialName("mix_media_info")
    @Serializable(with = TolerantMixMediaInfoSerializer::class)
    val mixMediaInfo: MixMediaInfoDto? = null,
    @SerialName("retweeted_status")
    @Serializable(with = TolerantStatusSerializer::class)
    val retweetedStatus: StatusDto? = null,
    @SerialName("url_struct")
    @Serializable(with = FlexibleUrlStructListSerializer::class)
    val urlStruct: List<UrlStructDto> = emptyList(),
)

@Serializable
data class UrlStructDto(
    @SerialName("url_title") val urlTitle: String = "",
    @SerialName("short_url") val shortUrl: String = "",
    @SerialName("long_url") val longUrl: String = "",
    @SerialName("ori_url") val oriUrl: String = "",
    @SerialName("url_type_pic") val urlTypePic: String = "",
    @SerialName("pic_ids")
    @Serializable(with = FlexibleStringListSerializer::class)
    val picIds: List<String> = emptyList(),
    @SerialName("pic_infos")
    @Serializable(with = FlexiblePicInfosSerializer::class)
    val picInfos: Map<String, PicInfoDto> = emptyMap(),
    @SerialName("vip_gif") val vipGif: JsonElement? = null,
    @SerialName("page_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val pageId: String = "",
    @SerialName("object_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val objectId: String = "",
    @SerialName("object_type")
    @Serializable(with = FlexibleStringSerializer::class)
    val objectType: String = "",
    @Serializable(with = TolerantActionLogSerializer::class)
    val actionlog: ActionLogDto? = null,
    @SerialName("vote_object")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteObject: VoteObjectDto? = null,
    @SerialName("card_info")
    @Serializable(with = TolerantCardInfoSerializer::class)
    val cardInfo: CardInfoDto? = null,
)

@Serializable
data class UserDto(
    @Serializable(with = FlexibleLongSerializer::class)
    val id: Long = 0L,
    @Serializable(with = FlexibleStringSerializer::class)
    val idstr: String = "",
    @SerialName("screen_name") val screenName: String = "",
    @SerialName("profile_image_url") val profileImageUrl: String = "",
    @SerialName("avatar_large") val avatarLarge: String = "",
    @SerialName("avatar_hd") val avatarHd: String = "",
    @Serializable(with = FlexibleBooleanSerializer::class)
    val verified: Boolean = false,
    @SerialName("verified_type")
    @Serializable(with = FlexibleIntSerializer::class)
    val verifiedType: Int = -1,
    @SerialName("verified_reason") val verifiedReason: String = "",
    val description: String = "",
    val location: String = "",
    val gender: String = "",
    @SerialName("followers_count")
    @Serializable(with = FlexibleLongSerializer::class)
    val followersCount: Long = 0L,
    @SerialName("followers_count_str") val followersCountStr: String = "",
    @SerialName("friends_count")
    @Serializable(with = FlexibleLongSerializer::class)
    val friendsCount: Long = 0L,
    @SerialName("statuses_count")
    @Serializable(with = FlexibleLongSerializer::class)
    val statusesCount: Long = 0L,
    @Serializable(with = FlexibleBooleanSerializer::class)
    val following: Boolean = false,
    @SerialName("follow_me")
    @Serializable(with = FlexibleBooleanSerializer::class)
    val followMe: Boolean = false,
    @Serializable(with = FlexibleIntSerializer::class)
    val mbrank: Int = 0,
    @Serializable(with = FlexibleIntSerializer::class)
    val svip: Int = 0,
    @Serializable(with = FlexibleIntSerializer::class)
    val vvip: Int = 0,
    @SerialName("cover_image_phone") val coverImagePhone: String = "",
)

@Serializable
data class PicInfoDto(
    @SerialName("pic_id") val picId: String = "",
    val type: String = "pic",
    @Serializable(with = FlexibleStringSerializer::class)
    val video: String = "",
    @SerialName("videoSrc")
    @Serializable(with = FlexibleStringSerializer::class)
    val videoSrc: String = "",
    @SerialName("video_src")
    @Serializable(with = FlexibleStringSerializer::class)
    val videoSrcSnake: String = "",
    @SerialName("video_hd")
    @Serializable(with = FlexibleStringSerializer::class)
    val videoHd: String = "",
    val thumbnail: PicVariantDto? = null,
    val bmiddle: PicVariantDto? = null,
    val large: PicVariantDto? = null,
    val original: PicVariantDto? = null,
    val largest: PicVariantDto? = null,
    val mw2000: PicVariantDto? = null,
    val woriginal: PicVariantDto? = null,
    val largecover: PicVariantDto? = null,
)

@Serializable
data class PicVariantDto(
    @Serializable(with = FlexibleStringSerializer::class)
    val url: String = "",
    @Serializable(with = FlexibleIntSerializer::class)
    val width: Int = 0,
    @Serializable(with = FlexibleIntSerializer::class)
    val height: Int = 0,
)

@Serializable
data class PageInfoDto(
    @Serializable(with = FlexibleStringSerializer::class)
    val type: String = "",
    @SerialName("page_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val pageId: String = "",
    @SerialName("object_type")
    @Serializable(with = FlexibleStringSerializer::class)
    val objectType: String = "",
    @SerialName("object_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val objectId: String = "",
    @SerialName("page_pic")
    @Serializable(with = FlexibleStringSerializer::class)
    val pagePic: String = "",
    @SerialName("page_title")
    @Serializable(with = FlexibleStringSerializer::class)
    val pageTitle: String = "",
    @SerialName("page_url")
    @Serializable(with = FlexibleStringSerializer::class)
    val pageUrl: String = "",
    @SerialName("page_desc")
    @Serializable(with = FlexibleStringSerializer::class)
    val pageDesc: String = "",
    @SerialName("h5_target_url")
    @Serializable(with = FlexibleStringSerializer::class)
    val h5TargetUrl: String = "",
    @SerialName("action_url")
    @Serializable(with = FlexibleStringSerializer::class)
    val actionUrl: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val content1: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val content2: String = "",
    @SerialName("media_info")
    @Serializable(with = TolerantMediaInfoSerializer::class)
    val mediaInfo: MediaInfoDto? = null,
    @SerialName("vote_object")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteObject: VoteObjectDto? = null,
    @SerialName("vote_info")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteInfo: VoteObjectDto? = null,
    @SerialName("card_info")
    @Serializable(with = TolerantCardInfoSerializer::class)
    val cardInfo: CardInfoDto? = null,
    @Serializable(with = FlexiblePageCardItemListSerializer::class)
    val cards: List<PageCardItemDto> = emptyList(),
)

@Serializable
data class MixMediaInfoDto(
    @Serializable(with = FlexibleMixMediaItemsSerializer::class)
    val items: List<MixMediaItemDto> = emptyList(),
)

@Serializable
data class MixMediaItemDto(
    @Serializable(with = FlexibleStringSerializer::class)
    val type: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val id: String = "",
    val data: JsonElement? = null,
)

@Serializable
data class MediaInfoDto(
    @SerialName("stream_url") val streamUrl: String = "",
    @SerialName("stream_url_hd") val streamUrlHd: String = "",
    @SerialName("mp4_sd_url") val mp4SdUrl: String = "",
    @SerialName("mp4_hd_url") val mp4HdUrl: String = "",
    @SerialName("mp4_720p_mp4") val mp4720pMp4: String = "",
    @SerialName("h265_mp4_hd") val h265Mp4Hd: String = "",
    @Serializable(with = FlexibleDoubleSerializer::class)
    val duration: Double = 0.0,
    @SerialName("video_orientation") val videoOrientation: String = "",
    @SerialName("playback_list")
    @Serializable(with = FlexiblePlaybackListSerializer::class)
    val playbackList: List<PlaybackItemDto> = emptyList(),
    @SerialName("vote_object")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteObject: VoteObjectDto? = null,
)

@Serializable
data class PlaybackItemDto(
    @SerialName("play_info") val playInfo: PlayInfoDto? = null,
)

@Serializable
data class PlayInfoDto(
    val url: String = "",
    val mime: String = "",
    val protocol: String = "",
    val label: String = "",
    @Serializable(with = FlexibleIntSerializer::class)
    val width: Int = 0,
    @Serializable(with = FlexibleIntSerializer::class)
    val height: Int = 0,
    @Serializable(with = FlexibleLongSerializer::class)
    val bitrate: Long = 0L,
    @SerialName("quality_label") val qualityLabel: String = "",
    @SerialName("quality_class") val qualityClass: String = "",
)

@Serializable
data class ActionLogDto(
    @Serializable(with = FlexibleStringSerializer::class)
    val oid: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val ext: String = "",
)

@Serializable
data class CardInfoDto(
    @SerialName("card_type")
    @Serializable(with = FlexibleIntSerializer::class)
    val cardType: Int = 0,
    @SerialName("vote_object")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteObject: VoteObjectDto? = null,
    @SerialName("vote_info")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteInfo: VoteObjectDto? = null,
    @SerialName("page_title")
    @Serializable(with = FlexibleStringSerializer::class)
    val pageTitle: String = "",
    @SerialName("page_url")
    @Serializable(with = FlexibleStringSerializer::class)
    val pageUrl: String = "",
    @SerialName("h5_target_url")
    @Serializable(with = FlexibleStringSerializer::class)
    val h5TargetUrl: String = "",
)

@Serializable
data class PageCardItemDto(
    @SerialName("card_type")
    @Serializable(with = FlexibleIntSerializer::class)
    val cardType: Int = 0,
    @SerialName("vote_object")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteObject: VoteObjectDto? = null,
    @SerialName("vote_info")
    @Serializable(with = TolerantVoteObjectSerializer::class)
    val voteInfo: VoteObjectDto? = null,
    @SerialName("card_info")
    @Serializable(with = TolerantCardInfoSerializer::class)
    val cardInfo: CardInfoDto? = null,
)

@Serializable
data class VoteObjectDto(
    @SerialName("id")
    @JsonNames("vote_id", "object_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val id: String = "",
    @JsonNames("content", "name")
    @Serializable(with = FlexibleStringSerializer::class)
    val title: String = "",
    @SerialName("part_num")
    @JsonNames("part_info", "total_count", "part_num_str", "vote_num")
    @Serializable(with = FlexibleStringSerializer::class)
    val partNumRaw: String = "",
    @SerialName("end_time")
    @JsonNames("expire_date")
    @Serializable(with = FlexibleLongSerializer::class)
    val endTime: Long = 0L,
    @SerialName("end_time_desc")
    @JsonNames("state_desc", "time_desc")
    @Serializable(with = FlexibleStringSerializer::class)
    val endTimeDesc: String = "",
    @SerialName("choice_cnt")
    @JsonNames("max_select")
    @Serializable(with = FlexibleIntSerializer::class)
    val choiceCnt: Int = 1,
    @SerialName("is_multi_select")
    @Serializable(with = FlexibleBooleanSerializer::class)
    val isMultiSelect: Boolean = false,
    @Serializable(with = FlexibleIntSerializer::class)
    val state: Int = 0,
    @SerialName("is_vote")
    @JsonNames("is_voted", "voted")
    @Serializable(with = FlexibleBooleanSerializer::class)
    val isVoted: Boolean = false,
    @SerialName("url")
    @JsonNames("h5_url", "target_url")
    @Serializable(with = FlexibleStringSerializer::class)
    val url: String = "",
    @SerialName("items")
    @JsonNames("options", "vote_items", "vote_list")
    @Serializable(with = FlexibleVoteOptionListSerializer::class)
    val items: List<VoteOptionDto> = emptyList(),
)

@Serializable
data class VoteOptionDto(
    @SerialName("id")
    @JsonNames("item_id", "v_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val id: String = "",
    @SerialName("content")
    @JsonNames("title", "name", "text")
    @Serializable(with = FlexibleStringSerializer::class)
    val content: String = "",
    @SerialName("num")
    @JsonNames("count", "vote_num", "part_num")
    @Serializable(with = FlexibleStringSerializer::class)
    val numRaw: String = "",
    @SerialName("part_ratio")
    @Serializable(with = FlexibleDoubleSerializer::class)
    val partRatio: Double = -1.0,
    @SerialName("selected")
    @JsonNames("is_selected", "voted", "is_voted")
    @Serializable(with = FlexibleBooleanSerializer::class)
    val selected: Boolean = false,
    @SerialName("pic")
    @JsonNames("pic_url", "img")
    @Serializable(with = FlexibleStringSerializer::class)
    val picUrl: String = "",
)

@Serializable
data class AllGroupsResponseDto(
    val ok: Int = 0,
    val groups: List<GroupCategoryDto> = emptyList(),
)

@Serializable
data class GroupCategoryDto(
    val title: String = "",
    val group: List<GroupItemDto> = emptyList(),
)

@Serializable
data class GroupItemDto(
    @Serializable(with = FlexibleStringSerializer::class)
    val gid: String = "",
    val title: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val type: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val containerid: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val uid: String = "",
)

@Serializable
data class LongTextResponseDto(
    val ok: Int = 0,
    val data: LongTextDataDto? = null,
)

@Serializable
data class LongTextDataDto(
    val longTextContent: String = "",
    @SerialName("url_struct")
    @Serializable(with = FlexibleUrlStructListSerializer::class)
    val urlStruct: List<UrlStructDto> = emptyList(),
)

@Serializable
data class CommentsResponseDto(
    @Serializable(with = FlexibleIntSerializer::class)
    val ok: Int = 0,
    val data: List<CommentDto> = emptyList(),
    @SerialName("total_number")
    @Serializable(with = FlexibleIntSerializer::class)
    val totalNumber: Int = 0,
    @SerialName("max_id")
    @Serializable(with = FlexibleLongSerializer::class)
    val maxId: Long = 0L,
    @SerialName("max_id_str")
    @Serializable(with = FlexibleStringSerializer::class)
    val maxIdStr: String = "",
    @SerialName("tip_msg") val tipMsg: String = "",
) {
    fun nextMaxIdCursor(): String {
        if (maxIdStr.isNotBlank() && maxIdStr != "0") return maxIdStr
        if (maxId > 0L) return maxId.toString()
        return ""
    }
}

@Serializable
data class CommentDto(
    @Serializable(with = FlexibleLongSerializer::class)
    val id: Long = 0L,
    @Serializable(with = FlexibleStringSerializer::class)
    val idstr: String = "",
    @Serializable(with = FlexibleLongSerializer::class)
    val rootid: Long = 0L,
    @Serializable(with = FlexibleStringSerializer::class)
    val rootidstr: String = "",
    @SerialName("floor_number")
    @Serializable(with = FlexibleIntSerializer::class)
    val floorNumber: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    val source: String = "",
    val text: String = "",
    @SerialName("text_raw") val textRaw: String = "",
    @Serializable(with = TolerantUserSerializer::class)
    val user: UserDto? = null,
    @Serializable(with = FlexibleBooleanSerializer::class)
    val liked: Boolean = false,
    @SerialName("like_counts")
    @Serializable(with = FlexibleIntSerializer::class)
    val likeCounts: Int = 0,
    @Serializable(with = FlexibleBooleanSerializer::class)
    val isLikedByMblogAuthor: Boolean = false,
    @Serializable(with = TolerantCommentPicSerializer::class)
    val pic: CommentPicDto? = null,
    @SerialName("pic_num")
    @Serializable(with = FlexibleIntSerializer::class)
    val picNum: Int = -1,
    @SerialName("pic_ids")
    @Serializable(with = FlexibleStringListSerializer::class)
    val picIds: List<String> = emptyList(),
    @SerialName("pic_infos")
    @Serializable(with = FlexiblePicInfosSerializer::class)
    val picInfos: Map<String, PicInfoDto> = emptyMap(),
    @SerialName("url_struct")
    @Serializable(with = FlexibleUrlStructListSerializer::class)
    val urlStruct: List<UrlStructDto> = emptyList(),
    val comments: List<CommentDto> = emptyList(),
    @SerialName("reply_comment") val replyComment: CommentDto? = null,
)

@Serializable
data class CommentPicDto(
    @Serializable(with = FlexibleStringSerializer::class)
    val pid: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val url: String = "",
    val thumbnail: PicVariantDto? = null,
    val bmiddle: PicVariantDto? = null,
    val large: PicVariantDto? = null,
    val largest: PicVariantDto? = null,
    val original: PicVariantDto? = null,
    val woriginal: PicVariantDto? = null,
)

@Serializable
data class RepostTimelineResponseDto(
    val ok: Int = 0,
    val data: List<StatusDto> = emptyList(),
    val statuses: List<StatusDto> = emptyList(),
    @SerialName("total_number") val totalNumber: Int = 0,
)

@Serializable
data class LikeShowResponseDto(
    val ok: Int = 0,
    val data: List<LikeShowItemDto> = emptyList(),
    @SerialName("total_number") val totalNumber: Int = 0,
)

@Serializable
data class LikeShowItemDto(
    val user: UserDto? = null,
    val attitude: Int = 0,
)

@Serializable
data class SearchBandResponseDto(
    val ok: Int = 0,
    val data: SearchBandDataDto? = null,
)

@Serializable
data class SearchBandDataDto(
    val realtime: List<HotBandItemDto> = emptyList(),
    val hotgov: HotBandItemDto? = null,
    val hotgovs: List<HotBandItemDto> = emptyList(),
)

@Serializable
data class HotBandItemDto(
    val word: String = "",
    @SerialName("word_scheme") val wordScheme: String = "",
    val note: String = "",
    @Serializable(with = FlexibleLongSerializer::class)
    val num: Long = 0L,
    @Serializable(with = FlexibleIntSerializer::class)
    val rank: Int = 0,
    @SerialName("label_name") val labelName: String = "",
    @SerialName("icon_desc") val iconDesc: String = "",
    val category: String = "",
    @SerialName("is_ad")
    @Serializable(with = FlexibleIntSerializer::class)
    val isAd: Int = 0,
)

@Serializable
data class SearchSuggestResponseDto(
    val ok: Int = 0,
    val data: SearchSuggestDataDto? = null,
)

@Serializable
data class SearchSuggestDataDto(
    @SerialName("query_relates") val queryRelates: List<SearchQueryRelateDto> = emptyList(),
    val users: List<UserDto> = emptyList(),
)

@Serializable
data class SearchQueryRelateDto(
    val query: String = "",
    val word: String = "",
)

@Serializable
data class SearchStatusesResponseDto(
    val ok: Int = 0,
    val statuses: List<StatusDto> = emptyList(),
    val data: SearchStatusesDataDto? = null,
    @SerialName("total_number")
    @Serializable(with = FlexibleIntSerializer::class)
    val totalNumber: Int = 0,
)

@Serializable
data class SearchStatusesDataDto(
    val statuses: List<StatusDto> = emptyList(),
    val list: List<StatusDto> = emptyList(),
    @SerialName("total_number")
    @Serializable(with = FlexibleIntSerializer::class)
    val totalNumber: Int = 0,
)

@Serializable
data class SearchUsersResponseDto(
    val ok: Int = 0,
    val users: List<UserDto> = emptyList(),
    val data: SearchUsersDataDto? = null,
    @SerialName("total_number")
    @Serializable(with = FlexibleIntSerializer::class)
    val totalNumber: Int = 0,
)

@Serializable
data class SearchUsersDataDto(
    val users: List<UserDto> = emptyList(),
    @SerialName("total_number")
    @Serializable(with = FlexibleIntSerializer::class)
    val totalNumber: Int = 0,
)

@Serializable
data class ProfileInfoResponseDto(
    val ok: Int = 0,
    val data: ProfileInfoDataDto? = null,
)

@Serializable
data class ProfileInfoDataDto(
    val user: UserDto? = null,
    val blockText: String = "",
)

@Serializable
data class ProfileDetailResponseDto(
    val ok: Int = 0,
    val data: ProfileDetailDataDto? = null,
)

@Serializable
data class ProfileDetailDataDto(
    @SerialName("ip_location") val ipLocation: String = "",
    val birthday: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val description: String = "",
    val label_desc: List<ProfileLabelDto> = emptyList(),
)

@Serializable
data class ProfileLabelDto(
    val name: String = "",
)

@Serializable
data class UserTimelineResponseDto(
    val ok: Int = 0,
    val statuses: List<StatusDto> = emptyList(),
    val data: UserTimelineDataDto? = null,
)

@Serializable
data class UserTimelineDataDto(
    val list: List<StatusDto> = emptyList(),
    @SerialName("since_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val sinceId: String = "",
    @Serializable(with = FlexibleIntSerializer::class)
    val total: Int = 0,
)

@Serializable
data class FavoritesResponseDto(
    val ok: Int = 0,
    val statuses: List<StatusDto> = emptyList(),
    val data: JsonElement? = null,
    @SerialName("total_number") val totalNumber: Int = 0,
)

@Serializable
data class ImageWallResponseDto(
    val ok: Int = 0,
    val data: ImageWallDataDto? = null,
)

@Serializable
data class ImageWallDataDto(
    val list: List<ImageWallItemDto> = emptyList(),
    @SerialName("since_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val sinceId: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val sinceid: String = "",
)

@Serializable
data class ImageWallItemDto(
    @Serializable(with = FlexibleStringSerializer::class)
    val pid: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val mid: String = "",
    @SerialName("timeline_month")
    @Serializable(with = FlexibleStringSerializer::class)
    val timelineMonth: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val url: String = "",
)

@Serializable
data class WaterFallResponseDto(
    val ok: Int = 0,
    val data: WaterFallDataDto? = null,
)

@Serializable
data class WaterFallDataDto(
    val list: List<StatusDto> = emptyList(),
    @Serializable(with = FlexibleStringSerializer::class)
    val next_cursor: String = "",
    @SerialName("since_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val sinceId: String = "",
)

@Serializable
data class FriendsListResponseDto(
    val ok: Int = 0,
    val users: List<UserDto> = emptyList(),
    @SerialName("total_number")
    @Serializable(with = FlexibleIntSerializer::class)
    val totalNumber: Int = 0,
    @SerialName("next_cursor")
    @Serializable(with = FlexibleIntSerializer::class)
    val nextCursor: Int = 0,
)

@Serializable
data class ArticleDetailResponseDto(
    @Serializable(with = FlexibleIntSerializer::class)
    val code: Int = 0,
    @Serializable(with = FlexibleIntSerializer::class)
    val ok: Int = 0,
    val msg: String = "",
    val data: ArticleDetailDataDto? = null,
)

@Serializable
data class ArticleDetailDataDto(
    @Serializable(with = FlexibleStringSerializer::class)
    val id: String = "",
    @SerialName("object_id")
    @Serializable(with = FlexibleStringSerializer::class)
    val objectId: String = "",
    val title: String = "",
    val summary: String = "",
    val content: String = "",
    @SerialName("cover_img")
    @Serializable(with = FlexibleArticleCoverSerializer::class)
    val coverImg: String = "",
    @SerialName("create_at")
    @Serializable(with = FlexibleStringSerializer::class)
    val createAt: String = "",
    @SerialName("complete_create_at")
    @Serializable(with = FlexibleStringSerializer::class)
    val completeCreateAt: String = "",
    @SerialName("read_count")
    @Serializable(with = FlexibleStringSerializer::class)
    val readCount: String = "",
    @Serializable(with = FlexibleStringSerializer::class)
    val url: String = "",
    @Serializable(with = TolerantUserSerializer::class)
    val userinfo: UserDto? = null,
)

@Serializable
data class EditHistoryResponseDto(
    val ok: Int = 0,
    val statuses: List<StatusDto> = emptyList(),
)
