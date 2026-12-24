package com.weibotest.app

import com.weibotest.app.core.data.CachedFeedSnapshot
import com.weibotest.app.core.model.AllGroupsResponseDto
import com.weibotest.app.core.model.ChannelKind
import com.weibotest.app.core.model.CommentsResponseDto
import com.weibotest.app.core.model.DtoMappers
import com.weibotest.app.core.model.DtoMappers.toChannels
import com.weibotest.app.core.model.DtoMappers.toDomain
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.model.FeedGap
import com.weibotest.app.core.model.FeedResponseDto
import com.weibotest.app.core.model.MediaKind
import com.weibotest.app.core.model.RichTextSegment
import com.weibotest.app.core.model.StatusDto
import com.weibotest.app.core.model.WeiboJson
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class WeiboParsingTest {

    @Test
    fun `feed response filters ads preserves 64bit max_id_str and maps media vote retweet`() {
        val rawJson = """
            {
              "ok": 1,
              "max_id": 5110000987654321000,
              "max_id_str": "5110000987654321098",
              "statuses": [
                {
                  "idstr": "999",
                  "isAd": true,
                  "text": "广告内容",
                  "user": { "idstr": "1", "screen_name": "AdAccount" }
                },
                {
                  "id": 5110000987654321099,
                  "idstr": "5110000987654321099",
                  "mblogid": "P5abc12",
                  "created_at": "Mon Dec 15 20:00:00 +0800 2026",
                  "source": "<a href=\"https://weibo.com\">Android客户端</a>",
                  "region_name": "发布于 上海",
                  "text": "测试正文 #话题# @测试号",
                  "isLongText": true,
                  "reposts_count": 12,
                  "comments_count": 34,
                  "attitudes_count": 56,
                  "user": {
                    "idstr": "10086",
                    "screen_name": "作者A",
                    "avatar_large": "//tvax1.sinaimg.cn/crop.jpg"
                  },
                  "pic_ids": ["p1", "p2"],
                  "pic_infos": {
                    "p1": {
                      "pic_id": "p1",
                      "type": "livephoto",
                      "video": "https://video.weibo.com/live.mp4",
                      "bmiddle": { "url": "http://wx1.sinaimg.cn/bmiddle/p1.jpg", "width": 800, "height": 1000 },
                      "largest": { "url": "https://wx1.sinaimg.cn/large/p1.jpg", "width": 1600, "height": 2000 }
                    },
                    "p2": {
                      "pic_id": "p2",
                      "type": "gif",
                      "bmiddle": { "url": "https://wx2.sinaimg.cn/bmiddle/p2.gif", "width": 400, "height": 400 }
                    }
                  },
                  "page_info": {
                    "object_type": "video",
                    "page_title": "演示视频",
                    "page_pic": "https://wx1.sinaimg.cn/cover.jpg",
                    "media_info": {
                      "stream_url": "https://f.video.weibocdn.com/sd.mp4",
                      "mp4_720p_mp4": "https://f.video.weibocdn.com/720p.mp4",
                      "duration": 65.4,
                      "video_orientation": "vertical"
                    },
                    "vote_object": {
                      "id": "v1",
                      "title": "你喜欢MD3吗",
                      "part_num": 100,
                      "items": [
                        { "id": "opt1", "content": "喜欢", "num": 80 },
                        { "id": "opt2", "content": "一般", "num": 20 }
                      ]
                    }
                  },
                  "retweeted_status": {
                    "idstr": "5110000111",
                    "text": "被转发原博",
                    "user": { "idstr": "20000", "screen_name": "原作者" }
                  }
                }
              ]
            }
        """.trimIndent()

        val dto = WeiboJson.decodeFromString<FeedResponseDto>(rawJson)
        assertEquals("5110000987654321098", dto.nextMaxIdCursor())

        val posts = dto.statuses.filterNot { it.isAd }.map { it.toDomain() }
        assertEquals(1, posts.size)
        val post = posts.first()
        assertEquals("5110000987654321099", post.id)
        assertEquals("Android客户端", post.source)
        assertEquals("上海", post.regionName)
        assertEquals("https://tvax1.sinaimg.cn/crop.jpg", post.author.avatarUrl)
        assertEquals(2, post.images.size)
        assertEquals(MediaKind.LIVE_PHOTO, post.images[0].kind)
        assertEquals("https://wx1.sinaimg.cn/bmiddle/p1.jpg", post.images[0].thumbUrl)
        assertEquals(MediaKind.GIF, post.images[1].kind)
        assertNull(post.video)
        assertNotNull(post.retweetedPost?.video)
        assertEquals("https://f.video.weibocdn.com/720p.mp4", post.retweetedPost?.video?.playUrl)
        assertTrue(post.retweetedPost?.video?.isVertical == true)
        assertNotNull(post.vote)
        assertEquals(2, post.vote?.options?.size)
        assertEquals("原作者", post.retweetedPost?.author?.screenName)
    }

    @Test
    fun `allGroups drops 10001 promotes 11000 as all-following at index 0 and appends favorites and liked`() {
        val rawJson = """
            {
              "ok": 1,
              "groups": [
                {
                  "title": "频道推荐",
                  "group": [
                    { "gid": "102803", "title": "热门", "type": "8888", "containerid": "102803" }
                  ]
                },
                {
                  "title": "默认分组",
                  "group": [
                    { "gid": "1000112345", "title": "全部关注", "type": "10001" },
                    { "gid": "1100012345", "title": "最新微博", "type": "11000" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val dto = WeiboJson.decodeFromString<AllGroupsResponseDto>(rawJson)
        val channels = dto.toChannels("12345")
        assertEquals(4, channels.size)
        assertEquals("1100012345", channels[0].gid)
        assertEquals("全部关注", channels[0].title)
        assertEquals(ChannelKind.GROUP, channels[0].kind)
        assertEquals(ChannelKind.CHANNEL, channels[1].kind)
        assertEquals(ChannelKind.FAVORITES, channels[2].kind)
        assertEquals(ChannelKind.LIKED, channels[3].kind)
        assertTrue(channels.none { it.gid.startsWith("10001") })
    }

    @Test
    fun `maps more than 9 images when pic_infos omits items beyond 9 and deduplicates retweet video`() {
        val rawJson = """
            {
              "idstr": "511999",
              "text": "转发视频并带11图",
              "pic_ids": ["p1","p2","p3","p4","p5","p6","p7","p8","p9","p10","p11"],
              "pic_infos": {
                "p1": { "pic_id": "p1", "bmiddle": { "url": "https://wx1.sinaimg.cn/bmiddle/p1.jpg" } }
              },
              "page_info": {
                "object_type": "video",
                "page_title": "外层重复视频",
                "media_info": { "mp4_720p_mp4": "https://f.video.weibocdn.com/dup.mp4" }
              },
              "retweeted_status": {
                "idstr": "511888",
                "text": "原视频微博",
                "user": { "idstr": "200", "screen_name": "原博主" },
                "page_info": {
                  "object_type": "video",
                  "page_title": "原视频",
                  "media_info": { "mp4_720p_mp4": "https://f.video.weibocdn.com/orig.mp4" }
                }
              }
            }
        """.trimIndent()

        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        assertEquals(11, post.images.size)
        assertEquals("https://wx1.sinaimg.cn/orj360/p10.jpg", post.images[9].thumbUrl)
        assertEquals("https://wx1.sinaimg.cn/large/p11.jpg", post.images[10].largeUrl)
        assertNull(post.video)
        assertNotNull(post.retweetedPost?.video)
        assertEquals("https://f.video.weibocdn.com/orig.mp4", post.retweetedPost?.video?.playUrl)
    }

    @Test
    fun `buildComments parses level 0 and nested subcomments`() {
        val rawJson = """
            {
              "ok": 1,
              "total_number": 12,
              "max_id_str": "778899001122",
              "data": [
                {
                  "idstr": "c1",
                  "rootidstr": "c1",
                  "text": "一级评论",
                  "like_counts": 15,
                  "isLikedByMblogAuthor": true,
                  "user": { "idstr": "u1", "screen_name": "评论者" },
                  "comments": [
                    {
                      "idstr": "c2",
                      "rootidstr": "c1",
                      "text": "楼中楼回复",
                      "user": { "idstr": "u2", "screen_name": "回复者" },
                      "reply_comment": {
                        "idstr": "c1",
                        "user": { "idstr": "u1", "screen_name": "评论者" }
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val dto = WeiboJson.decodeFromString<CommentsResponseDto>(rawJson)
        assertEquals("778899001122", dto.nextMaxIdCursor())
        val comment = dto.data.first().toDomain()
        assertTrue(comment.likedByAuthor)
        assertEquals(1, comment.subComments.size)
        assertEquals("评论者", comment.subComments.first().replyToUser)
    }

    @Test
    fun `cached feed snapshot round-trip preserves posts segments and scroll position`() {
        val statusJson = """
            {
              "idstr": "512000",
              "text": "缓存测试 <a href='/n/Alice'>@Alice</a> #Android#",
              "user": { "idstr": "100", "screen_name": "测试用户" },
              "pic_ids": ["picA"],
              "pic_infos": {
                "picA": { "pic_id": "picA", "bmiddle": { "url": "https://wx1.sinaimg.cn/bmiddle/picA.jpg" } }
              }
            }
        """.trimIndent()
        val post = WeiboJson.decodeFromString<StatusDto>(statusJson).toDomain()
        val snapshot = CachedFeedSnapshot(
            ownerUid = "12345",
            channels = listOf(FeedChannel("1100012345", "全部关注", "默认分组")),
            selectedChannelGid = "1100012345",
            posts = listOf(post),
            nextCursor = "511999",
            hasMore = true,
            page = 2,
            scrollIndex = 7,
            scrollOffsetPx = 312,
            gaps = listOf(FeedGap(afterPostId = "512000", cursor = "511999")),
        )

        val encoded = WeiboJson.encodeToString(snapshot)
        val decoded = WeiboJson.decodeFromString<CachedFeedSnapshot>(encoded)
        assertEquals("12345", decoded.ownerUid)
        assertEquals(1, decoded.posts.size)
        assertEquals("512000", decoded.posts.first().id)
        assertEquals(7, decoded.scrollIndex)
        assertEquals(312, decoded.scrollOffsetPx)
        assertEquals(1, decoded.gaps.size)
        assertEquals("511999", decoded.gaps.first().cursor)
        assertEquals(post.segments, decoded.posts.first().segments)
    }

    @Test
    fun `formatRelativeTime formats today yesterday same-year and cross-year exact times`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val nowDec16 = ZonedDateTime.of(2026, 12, 16, 15, 0, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals(
            "13:50",
            DtoMappers.formatRelativeTime("Wed Dec 16 13:50:12 +0800 2026", nowDec16, zone),
        )
        assertEquals(
            "昨天 13:50",
            DtoMappers.formatRelativeTime("Tue Dec 15 13:50:12 +0800 2026", nowDec16, zone),
        )
        assertEquals(
            "12月14日 13:50",
            DtoMappers.formatRelativeTime("Mon Dec 14 13:50:12 +0800 2026", nowDec16, zone),
        )
        assertEquals(
            "2025年12月14日 13:50",
            DtoMappers.formatRelativeTime("Sun Dec 14 13:50:12 +0800 2025", nowDec16, zone),
        )

        val nowJan1 = ZonedDateTime.of(2026, 1, 1, 0, 10, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            "昨天 23:50",
            DtoMappers.formatRelativeTime("Wed Dec 31 23:50:00 +0800 2025", nowJan1, zone),
        )
    }

    @Test
    fun `nextMaxIdCursor parses string max_id and falls back to last status idstr`() {
        val stringMaxIdJson = """{"ok":1,"max_id":"51100001234567890","statuses":[]}"""
        val stringDto = WeiboJson.decodeFromString<FeedResponseDto>(stringMaxIdJson)
        assertEquals("51100001234567890", stringDto.nextMaxIdCursor())

        val omittedCursorJson = """
            {
              "ok": 1,
              "statuses": [
                { "idstr": "51100000000000002", "text": "first" },
                { "idstr": "51100000000000001", "text": "last" }
              ]
            }
        """.trimIndent()
        val fallbackDto = WeiboJson.decodeFromString<FeedResponseDto>(omittedCursorJson)
        assertEquals("51100000000000001", fallbackDto.nextMaxIdCursor())
    }

    @Test
    fun `tolerant serializers accept numeric booleans php empty arrays and object page_pic`() {
        val rawJson = """
            {
              "ok": 1,
              "max_id_str": "5110000999",
              "statuses": [
                {
                  "idstr": "9001",
                  "isAd": 1,
                  "text": "广告数字标记1",
                  "user": { "idstr": "1", "screen_name": "Ad1" }
                },
                {
                  "idstr": "9002",
                  "isAd": "1",
                  "text": "广告字符串标记1",
                  "user": { "idstr": "2", "screen_name": "Ad2" }
                },
                {
                  "idstr": "9003",
                  "isAd": 0,
                  "isLongText": 1,
                  "reposts_count": "",
                  "text": "正常微博带兼容字段",
                  "user": {
                    "idstr": "10010",
                    "screen_name": "测试博主",
                    "verified": 1,
                    "following": 0
                  },
                  "pic_ids": ["p1"],
                  "pic_infos": [],
                  "page_info": {
                    "object_type": "video",
                    "page_pic": { "url": "https://wx1.sinaimg.cn/cover.jpg" },
                    "media_info": [],
                    "vote_object": []
                  }
                }
              ]
            }
        """.trimIndent()

        val dto = WeiboJson.decodeFromString<FeedResponseDto>(rawJson)
        assertEquals(3, dto.statuses.size)
        val nonAds = dto.statuses.filterNot { it.isAd }.map { it.toDomain() }
        assertEquals(1, nonAds.size)
        val post = nonAds.first()
        assertEquals("9003", post.id)
        assertTrue(post.isLongText)
        assertTrue(post.author.verified)
        assertTrue(post.images.size == 1)
        assertNull(post.video)
        assertNull(post.vote)
    }

    @Test
    fun `extractArticleId ignores uid fid cid prefixes and prefers canonical object_id`() {
        assertEquals(
            "2309404590415423603126",
            DtoMappers.extractArticleId(
                objectId = "",
                pageUrl = "https://weibo.com/ttarticle/p/show?lfid=100103&id=2309404590415423603126",
            ),
        )
        assertEquals(
            "2309404590415423603126",
            DtoMappers.extractArticleId(
                objectId = "1022:2309404590415423603126",
                pageUrl = "https://card.weibo.com/article/m/show?uid=7895466905",
            ),
        )
        assertEquals(
            "2309404590415423603126",
            DtoMappers.extractArticleId(
                objectId = "1022:2309404590415423603126",
                pageUrl = "https://weibo.com/ttarticle/p/show#cid=100160",
            ),
        )
        assertEquals(
            "2309404590415423603126",
            DtoMappers.extractArticleId(
                objectId = "",
                pageUrl = "https://weibo.com/ttarticle/p/show?fid=2302831234567890&id=2309404590415423603126",
            ),
        )
        assertEquals(
            "demo_article_1",
            DtoMappers.extractArticleId(
                objectId = "",
                pageUrl = "https://card.weibo.com/article/m/show/id/demo_article_1",
            ),
        )
    }

    @Test
    fun `parses multi-video mix_media_info like RvW3oghMS and ignores scrubber_hd jpeg`() {
        val rawJson = """
            {
              "idstr": "5376113303881626",
              "mblogid": "RvW3oghMS",
              "text": "两个视频的微博",
              "pic_ids": [],
              "pic_num": 2,
              "user": { "idstr": "2213526752", "screen_name": "视角_日本" },
              "mix_media_info": {
                "items": [
                  {
                    "type": "video",
                    "id": "1034:5376033294319687",
                    "data": {
                      "object_type": "video",
                      "object_id": "1034:5376033294319687",
                      "page_id": "2304445376033294319687",
                      "page_title": "水豚泡澡1",
                      "page_pic": "https://wx3.sinaimg.cn/orj480/cover1.jpg",
                      "media_info": {
                        "duration": 18,
                        "video_orientation": "horizontal",
                        "mp4_hd_url": "http://f.video.weibocdn.com/v1_480p.mp4",
                        "playback_list": [
                          {
                            "play_info": {
                              "mime": "image/jpeg",
                              "label": "scrubber_hd",
                              "url": "https://wx2.sinaimg.cn/large/scrubber1.jpg",
                              "bitrate": 9999999
                            }
                          },
                          {
                            "play_info": {
                              "mime": "video/mp4",
                              "protocol": "general",
                              "label": "mp4_720p",
                              "url": "https://f.video.weibocdn.com/v1_720p.mp4",
                              "bitrate": 957422,
                              "quality_label": "720p"
                            }
                          },
                          {
                            "play_info": {
                              "mime": "video/mp4",
                              "protocol": "general",
                              "label": "mp4_hd",
                              "url": "https://f.video.weibocdn.com/v1_480p.mp4",
                              "bitrate": 610873,
                              "quality_label": "480p"
                            }
                          }
                        ]
                      }
                    }
                  },
                  {
                    "type": "video",
                    "id": "1034:5376033294057586",
                    "data": {
                      "object_type": "video",
                      "object_id": "1034:5376033294057586",
                      "page_title": "水豚泡澡2",
                      "page_pic": "",
                      "pic_info": {
                        "pic_big": { "url": "https://wx2.sinaimg.cn/orj480/cover2.jpg" }
                      },
                      "media_info": {
                        "duration": 120,
                        "video_orientation": "vertical",
                        "mp4_720p_mp4": "http://f.video.weibocdn.com/v2_720p.mp4"
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        assertEquals(0, post.images.size)
        assertEquals(2, post.videos.size)
        assertEquals(2, post.allVideos.size)
        assertEquals(post.videos[0], post.video)

        assertEquals("1034:5376033294319687", post.videos[0].id)
        assertEquals("https://wx3.sinaimg.cn/orj480/cover1.jpg", post.videos[0].coverUrl)
        assertEquals("https://f.video.weibocdn.com/v1_720p.mp4", post.videos[0].playUrl)
        assertEquals(18, post.videos[0].durationSeconds)
        assertEquals("720p", post.videos[0].qualityLabel)

        assertEquals("1034:5376033294057586", post.videos[1].id)
        assertEquals("https://wx2.sinaimg.cn/orj480/cover2.jpg", post.videos[1].coverUrl)
        assertEquals("https://f.video.weibocdn.com/v2_720p.mp4", post.videos[1].playUrl)
        assertEquals(120, post.videos[1].durationSeconds)
        assertTrue(post.videos[1].isVertical)
    }

    @Test
    fun `parses mixed pic and video items in mix_media_info and round-trips snapshot`() {
        val rawJson = """
            {
              "idstr": "5376119999999999",
              "text": "图+视频混发",
              "user": { "idstr": "100", "screen_name": "混发作者" },
              "mix_media_info": {
                "items": [
                  {
                    "type": "pic",
                    "id": "mixPic1",
                    "data": {
                      "pic_id": "mixPic1",
                      "bmiddle": { "url": "https://wx1.sinaimg.cn/bmiddle/mixPic1.jpg", "width": 600, "height": 800 },
                      "largest": { "url": "https://wx1.sinaimg.cn/large/mixPic1.jpg", "width": 1200, "height": 1600 }
                    }
                  },
                  {
                    "type": "video",
                    "id": "1034:999888777",
                    "data": {
                      "object_type": "video",
                      "page_title": "混发视频",
                      "page_pic": "https://wx4.sinaimg.cn/orj480/mixVideoCover.jpg",
                      "media_info": {
                        "duration": 42,
                        "mp4_hd_url": "https://f.video.weibocdn.com/mix_video.mp4"
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        assertEquals(1, post.images.size)
        assertEquals("mixPic1", post.images[0].picId)
        assertEquals(1, post.videos.size)
        assertEquals("1034:999888777", post.videos[0].id)
        assertEquals("https://f.video.weibocdn.com/mix_video.mp4", post.videos[0].playUrl)

        val snapshot = CachedFeedSnapshot(
            ownerUid = "12345",
            channels = listOf(FeedChannel("1100012345", "全部关注", "默认分组")),
            selectedChannelGid = "1100012345",
            posts = listOf(post),
            nextCursor = "5376119999999998",
            hasMore = true,
            page = 1,
        )
        val encoded = WeiboJson.encodeToString(snapshot)
        val decoded = WeiboJson.decodeFromString<CachedFeedSnapshot>(encoded)
        assertEquals(1, decoded.posts.size)
        assertEquals(1, decoded.posts[0].images.size)
        assertEquals(1, decoded.posts[0].videos.size)
        assertEquals("https://f.video.weibocdn.com/mix_video.mp4", decoded.posts[0].videos[0].playUrl)
    }

    @Test
    fun `buildComments parses comment images inside url_struct pic_infos and woriginal`() {
        val rawJson = """
            {
              "ok": 1,
              "total_number": 5,
              "data": [
                {
                  "idstr": "5376846616337851",
                  "rootidstr": "5376846616337851",
                  "text": "这不赶巧了吗 取餐",
                  "like_counts": 3,
                  "user": { "idstr": "7081476174", "screen_name": "评论图作者" },
                  "url_struct": [
                    {
                      "url_title": "查看图片",
                      "short_url": "http://t.cn/AXQViYlI",
                      "long_url": "https://photo.weibo.com/h5/comment/compic_id/1022:2329755376846616337851",
                      "pic_ids": ["008JFYBRgy1ik2zevzdfnj30x80x8qcn"],
                      "pic_infos": {
                        "008JFYBRgy1ik2zevzdfnj30x80x8qcn": {
                          "thumbnail": { "url": "http://wx1.sinaimg.cn/thumbnail/008JFYBRgy1ik2zevzdfnj30x80x8qcn.jpg", "width": 120, "height": 120 },
                          "bmiddle": { "url": "http://wx1.sinaimg.cn/bmiddle/008JFYBRgy1ik2zevzdfnj30x80x8qcn.jpg", "width": 440, "height": 440 },
                          "large": { "url": "http://wx1.sinaimg.cn/large/008JFYBRgy1ik2zevzdfnj30x80x8qcn.jpg", "width": "1196", "height": "1196" },
                          "woriginal": { "url": "http://wx1.sinaimg.cn/woriginal/008JFYBRgy1ik2zevzdfnj30x80x8qcn.jpg", "width": "1196", "height": "1196" }
                        }
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val dto = WeiboJson.decodeFromString<CommentsResponseDto>(rawJson)
        val comment = dto.data.first().toDomain()
        assertEquals(1, comment.allImages.size)
        assertEquals(1, comment.images.size)
        assertEquals("008JFYBRgy1ik2zevzdfnj30x80x8qcn", comment.images[0].picId)
        assertEquals(
            "https://wx1.sinaimg.cn/bmiddle/008JFYBRgy1ik2zevzdfnj30x80x8qcn.jpg",
            comment.images[0].thumbUrl,
        )
        assertEquals(
            "https://wx1.sinaimg.cn/woriginal/008JFYBRgy1ik2zevzdfnj30x80x8qcn.jpg",
            comment.images[0].largeUrl,
        )
        assertEquals(1196, comment.images[0].width)
        assertEquals(1196, comment.images[0].height)
        assertTrue(comment.imageUrl.isNotBlank())
    }

    @Test
    fun `buildComments tolerates php empty pic array and deduplicates subcomment url_struct images`() {
        val rawJson = """
            {
              "ok": 1,
              "data": [
                {
                  "idstr": "7001",
                  "rootidstr": "7001",
                  "text": "带旧版pic的评论",
                  "pic": {
                    "pid": "legacy1",
                    "url": "http://wx2.sinaimg.cn/bmiddle/legacy1.jpg",
                    "large": { "url": "http://wx2.sinaimg.cn/large/legacy1.jpg", "width": 800, "height": 600 }
                  },
                  "user": { "idstr": "1", "screen_name": "用户1" },
                  "comments": [
                    {
                      "idstr": "7002",
                      "rootidstr": "7001",
                      "text": "楼中楼带图",
                      "pic": [],
                      "user": { "idstr": "2", "screen_name": "用户2" },
                      "url_struct": [
                        {
                          "url_title": "查看图片",
                          "pic_ids": ["subpic1"],
                          "pic_infos": {
                            "subpic1": {
                              "bmiddle": { "url": "https://wx3.sinaimg.cn/bmiddle/subpic1.jpg" },
                              "large": { "url": "https://wx3.sinaimg.cn/large/subpic1.jpg" }
                            }
                          }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val comment = WeiboJson.decodeFromString<CommentsResponseDto>(rawJson).data.first().toDomain()
        assertEquals(1, comment.allImages.size)
        assertEquals("legacy1", comment.images[0].picId)
        assertEquals("https://wx2.sinaimg.cn/bmiddle/legacy1.jpg", comment.images[0].thumbUrl)
        assertEquals("https://wx2.sinaimg.cn/large/legacy1.jpg", comment.images[0].largeUrl)

        assertEquals(1, comment.subComments.size)
        val sub = comment.subComments.first()
        assertEquals(1, sub.allImages.size)
        assertEquals("subpic1", sub.images[0].picId)
        assertEquals("https://wx3.sinaimg.cn/large/subpic1.jpg", sub.images[0].largeUrl)
    }

    @Test
    fun `buildComments ignores parent url_struct images echoed onto replies`() {
        val parentUrlStructJson = """
            {
              "url_title": "查看图片",
              "ori_url": "https://photo.weibo.com/h5/comment/compic_id/1022:2329755376846616337851",
              "long_url": "https://photo.weibo.com/h5/comment/compic_id/1022:2329755376846616337851",
              "pic_ids": ["parentPic1", "parentPic2"],
              "pic_infos": {
                "parentPic1": { "bmiddle": { "url": "https://wx1.sinaimg.cn/bmiddle/parentPic1.jpg" } },
                "parentPic2": { "bmiddle": { "url": "https://wx1.sinaimg.cn/bmiddle/parentPic2.jpg" } }
              },
              "vip_gif": {
                "comment_id": 5376846616337851
              }
            }
        """.trimIndent()
        val rawJson = """
            {
              "ok": 1,
              "data": [
                {
                  "idstr": "5376846616337851",
                  "rootidstr": "5376846616337851",
                  "pic_num": 2,
                  "text": "主评论带两张图",
                  "user": { "idstr": "1", "screen_name": "层主" },
                  "url_struct": [ $parentUrlStructJson ],
                  "comments": [
                    {
                      "idstr": "5376848569565839",
                      "rootidstr": "5376846616337851",
                      "pic_num": 0,
                      "text": "纯文字回复",
                      "user": { "idstr": "2", "screen_name": "回复者A" },
                      "url_struct": [ $parentUrlStructJson ]
                    },
                    {
                      "idstr": "5376848569569999",
                      "rootidstr": "5376846616337851",
                      "pic_num": 1,
                      "text": "我也配一张自己的图",
                      "user": { "idstr": "3", "screen_name": "回复者B" },
                      "url_struct": [
                        $parentUrlStructJson,
                        {
                          "url_title": "查看图片",
                          "long_url": "https://photo.weibo.com/h5/comment/compic_id/1022:2329755376848569569999",
                          "pic_ids": ["ownSubPic1"],
                          "pic_infos": {
                            "ownSubPic1": {
                              "bmiddle": { "url": "https://wx2.sinaimg.cn/bmiddle/ownSubPic1.jpg" },
                              "large": { "url": "https://wx2.sinaimg.cn/large/ownSubPic1.jpg" }
                            }
                          }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val root = WeiboJson.decodeFromString<CommentsResponseDto>(rawJson).data.first().toDomain()
        assertEquals(2, root.allImages.size)

        val subTextOnly = root.subComments[0]
        assertTrue(subTextOnly.allImages.isEmpty())
        assertEquals("", subTextOnly.imageUrl)

        val subWithOwnPic = root.subComments[1]
        assertEquals(1, subWithOwnPic.allImages.size)
        assertEquals("ownSubPic1", subWithOwnPic.images[0].picId)
    }

    @Test
    fun `repost with url_struct attached image parses image and strips查看图片 link`() {
        val rawJson = """
            {
              "idstr": "5377425581019591",
              "mblogid": "RwubY4hf1",
              "pic_ids": [],
              "pic_num": 0,
              "text": "<img alt=\"[卡皮巴拉]\" src=\"https://face.t.sinajs.cn/t4/appstyle/expression/ext/normal/e3/2025_kapibala_mobile.png\" /> <a target=\"_blank\" data-pid=83f04431ly1ik4twdaa1ij20ws12qng9 href=\"https://wx3.sinaimg.cn/large/83f04431ly1ik4twdaa1ij20ws12qng9.jpg\"><img class=\"icon-link\" title=\"http://t.cn/AXQXMWuj\" src=\"https://h5.sinaimg.cn/upload/2015/01/21/20/timeline_card_small_photo_default.png\"/>查看图片</a>",
              "text_raw": "[卡皮巴拉] http://t.cn/AXQXMWuj",
              "url_struct": [
                {
                  "url_title": "查看图片",
                  "short_url": "http://t.cn/AXQXMWuj",
                  "long_url": "https://photo.weibo.com/h5/repost/reppic_id/1022:230796e8cad1408d991edc2cf451e3c0ea608a",
                  "ori_url": "https://photo.weibo.com/h5/repost/reppic_id/1022:230796e8cad1408d991edc2cf451e3c0ea608a",
                  "pic_ids": ["83f04431ly1ik4twdaa1ij20ws12qng9"],
                  "pic_infos": {
                    "83f04431ly1ik4twdaa1ij20ws12qng9": {
                      "thumbnail": { "url": "http://wx3.sinaimg.cn/thumbnail/83f04431ly1ik4twdaa1ij20ws12qng9.jpg", "width": 101, "height": 120 },
                      "bmiddle": { "url": "http://wx3.sinaimg.cn/bmiddle/83f04431ly1ik4twdaa1ij20ws12qng9.jpg", "width": 440, "height": 519 },
                      "large": { "url": "http://wx3.sinaimg.cn/large/83f04431ly1ik4twdaa1ij20ws12qng9.jpg", "width": "1180", "height": "1394" },
                      "woriginal": { "url": "http://wx3.sinaimg.cn/woriginal/83f04431ly1ik4twdaa1ij20ws12qng9.jpg", "width": "1180", "height": "1394" }
                    }
                  }
                }
              ],
              "user": { "idstr": "2213561393", "screen_name": "魔法师蛋小丁" },
              "retweeted_status": {
                "idstr": "5377400000000001",
                "text": "原博正文",
                "user": { "idstr": "1001", "screen_name": "原作者" }
              }
            }
        """.trimIndent()

        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        assertNotNull(post.retweetedPost)
        assertEquals(1, post.images.size)
        val img = post.images[0]
        assertEquals("83f04431ly1ik4twdaa1ij20ws12qng9", img.picId)
        assertEquals("https://wx3.sinaimg.cn/bmiddle/83f04431ly1ik4twdaa1ij20ws12qng9.jpg", img.thumbUrl)
        assertEquals("https://wx3.sinaimg.cn/woriginal/83f04431ly1ik4twdaa1ij20ws12qng9.jpg", img.largeUrl)
        assertEquals("https://wx3.sinaimg.cn/large/83f04431ly1ik4twdaa1ij20ws12qng9.jpg", img.previewUrl)
        assertEquals(1180, img.width)
        assertEquals(1394, img.height)

        assertTrue(post.segments.any { it is RichTextSegment.Emoji && it.code == "[卡皮巴拉]" })
        assertFalse(post.segments.any { it is RichTextSegment.Link && it.label == "查看图片" })
    }

    @Test
    fun `picInfo separates previewUrl from higher resolution largest original url`() {
        val rawJson = """
            {
              "idstr": "9001",
              "text": "图",
              "pic_ids": ["picHd1"],
              "pic_infos": {
                "picHd1": {
                  "bmiddle": { "url": "https://wx1.sinaimg.cn/bmiddle/picHd1.jpg", "width": 440, "height": 660 },
                  "large": { "url": "https://wx1.sinaimg.cn/orj960/picHd1.jpg", "width": 960, "height": 1440 },
                  "original": { "url": "https://wx1.sinaimg.cn/orj1080/picHd1.jpg", "width": 1080, "height": 1620 },
                  "largest": { "url": "https://wx1.sinaimg.cn/large/picHd1.jpg", "width": 2400, "height": 3600 }
                }
              },
              "user": { "idstr": "1", "screen_name": "测试" }
            }
        """.trimIndent()

        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        val img = post.images.single()
        assertEquals("https://wx1.sinaimg.cn/bmiddle/picHd1.jpg", img.thumbUrl)
        assertEquals("https://wx1.sinaimg.cn/orj1080/picHd1.jpg", img.previewUrl)
        assertEquals("https://wx1.sinaimg.cn/large/picHd1.jpg", img.largeUrl)
    }

    @Test
    fun `video post strips trailing clickable video link while keeping video card`() {
        val rawJson = """
            {
              "idstr": "9002",
              "text": "最新报道：城市更新一线见闻 <a target=\"_blank\" href=\"https://video.weibo.com/show?fid=1034:500001\"><img class=\"icon-link\" src=\"https://h5.sinaimg.cn/upload/2015/02/10/timeline_card_small_video_default.png\"/>人民日报的微博视频</a> ",
              "user": { "idstr": "2803301701", "screen_name": "人民日报" },
              "page_info": {
                "object_type": "video",
                "object_id": "1034:500001",
                "page_title": "城市更新一线见闻",
                "media_info": {
                  "mp4_hd_url": "https://f.video.weibocdn.com/hd.mp4",
                  "duration": 42
                },
                "page_pic": { "url": "https://wx1.sinaimg.cn/large/vidcover.jpg" }
              }
            }
        """.trimIndent()

        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        assertNotNull(post.video)
        assertEquals("1034:500001", post.video?.id)
        assertFalse(post.segments.any { it is RichTextSegment.Link && it.label.contains("微博视频") })
        val plain = post.segments.filterIsInstance<RichTextSegment.Plain>().joinToString("") { it.text }
        assertEquals("最新报道：城市更新一线见闻", plain)
    }

    @Test
    fun `hudongvote page_info without inline options maps to link-only vote`() {
        val rawJson = """
            {
              "idstr": "9101",
              "text": "参与投票吧",
              "user": { "idstr": "100", "screen_name": "投票君" },
              "page_info": {
                "type": "23",
                "page_id": "2317162026_123456_-_abcdef",
                "object_type": "hudongvote",
                "object_id": "1022:2317162026_123456_-_abcdef",
                "page_title": "你最喜欢的主题颜色？",
                "content1": "1.2万人参与",
                "content2": "进行中",
                "h5_target_url": "https://vote.weibo.com/h5/index/index?vote_id=2026_123456_-_abcdef&from=1FFFF"
              }
            }
        """.trimIndent()
        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        val vote = post.vote
        assertNotNull(vote)
        assertEquals("2026_123456_-_abcdef", vote!!.id)
        assertEquals("你最喜欢的主题颜色？", vote.title)
        assertEquals(12000, vote.totalParticipants)
        assertEquals("1.2万人参与", vote.participantsText)
        assertEquals("进行中", vote.endTimeText)
        assertTrue(vote.options.isEmpty())
        assertTrue(vote.pageUrl.startsWith("https://vote.weibo.com/h5/index/index?vote_id=2026_123456_-_abcdef"))
    }

    @Test
    fun `nested media_info vote_object with vote_list and compact count maps cleanly`() {
        val rawJson = """
            {
              "idstr": "9102",
              "text": "多选投票",
              "edit_at": "Mon Dec 15 20:30:00 +0800 2026",
              "edit_count": 2,
              "user": { "idstr": "101", "screen_name": "测试者" },
              "page_info": {
                "object_type": "hudongvote",
                "media_info": {
                  "vote_object": {
                    "vote_id": "v_nested",
                    "title": "最期待的新特性",
                    "part_num": "1.2万",
                    "choice_cnt": 2,
                    "is_vote": true,
                    "vote_list": [
                      { "item_id": "1", "name": "编辑历史", "vote_num": "8000", "selected": true },
                      { "item_id": "2", "name": "投票卡片", "vote_num": "4000", "selected": false }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        assertEquals(2, post.editCount)
        assertTrue(post.editedAtDisplay.isNotBlank())
        val vote = post.vote
        assertNotNull(vote)
        assertEquals("v_nested", vote!!.id)
        assertEquals(12000, vote.totalParticipants)
        assertEquals(2, vote.choiceCount)
        assertTrue(vote.hasVoted)
        assertEquals(2, vote.options.size)
        assertTrue(vote.options[0].voted)
        assertEquals(8000, vote.options[0].votes)
    }

    @Test
    fun `retweeted post vote stays on retweetedPost and clears outer duplicate`() {
        val rawJson = """
            {
              "idstr": "9103",
              "text": "转发投票",
              "user": { "idstr": "102", "screen_name": "转发者" },
              "page_info": {
                "object_type": "hudongvote",
                "page_title": "原博投票",
                "page_url": "https://vote.weibo.com/h5/index/index?vote_id=2026_1_-_aaa"
              },
              "retweeted_status": {
                "idstr": "9104",
                "text": "发起投票",
                "user": { "idstr": "103", "screen_name": "原博" },
                "page_info": {
                  "object_type": "hudongvote",
                  "page_title": "原博投票",
                  "page_url": "https://vote.weibo.com/h5/index/index?vote_id=2026_1_-_aaa"
                }
              }
            }
        """.trimIndent()
        val post = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain()
        assertNull(post.vote)
        assertNotNull(post.retweetedPost?.vote)
        assertEquals("2026_1_-_aaa", post.retweetedPost?.vote?.id)
    }

    @Test
    fun `page_info card_info vote_object with card_type 122 part_info and part_ratio maps cleanly`() {
        val rawJson = """
            {
              "idstr": "9201",
              "text": "互动投票",
              "user": { "idstr": "200", "screen_name": "博主" },
              "page_info": {
                "card_info": {
                  "card_type": 122,
                  "vote_object": {
                    "id": "2026_999_-_bbb",
                    "content": "你最喜欢的颜色",
                    "target_url": "https://vote.weibo.com/h5/index/index?vote_id=2026_999_-_bbb",
                    "part_info": 2944,
                    "is_multi_select": 1,
                    "expire_date": 1900000000,
                    "vote_list": [
                      { "id": "1", "content": "蓝色", "part_num": "0", "part_ratio": 0.65 },
                      { "id": "2", "content": "绿色", "part_num": "0", "part_ratio": 0.35 }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val vote = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain().vote
        assertNotNull(vote)
        assertEquals("2026_999_-_bbb", vote!!.id)
        assertEquals("你最喜欢的颜色", vote.title)
        assertEquals(2944, vote.totalParticipants)
        assertEquals(2, vote.choiceCount)
        assertEquals(2, vote.options.size)
        assertEquals(0.65f, vote.options[0].ratio, 1e-4f)
        assertEquals(0.35f, vote.options[1].ratio, 1e-4f)
    }

    @Test
    fun `url_struct with encoded sinaweibo browser vote url and 231716 actionlog maps without page_info`() {
        val rawJson = """
            {
              "idstr": "9202",
              "text": "来投票",
              "user": { "idstr": "201", "screen_name": "用户" },
              "url_struct": [
                {
                  "url_title": "投票标题",
                  "short_url": "http://t.cn/AXQnckej",
                  "ori_url": "sinaweibo://browser?url=https%3A%2F%2Fvote.weibo.com%2Fh5%2Findex%2Findex%3Fvote_id%3D2026_12328912_-_dad025",
                  "page_id": "2317162026_12328912_-_dad025",
                  "actionlog": { "oid": "1022:2317162026_12328912_-_dad025" }
                }
              ]
            }
        """.trimIndent()
        val vote = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain().vote
        assertNotNull(vote)
        assertEquals("2026_12328912_-_dad025", vote!!.id)
        assertEquals("投票标题", vote.title)
        assertEquals(
            "https://vote.weibo.com/h5/index/index?vote_id=2026_12328912_-_dad025",
            vote.pageUrl,
        )
    }

    @Test
    fun `is_vote flag without page_info falls back to trailing tcn vote link`() {
        val rawJson = """
            {
              "idstr": "5378979961770449",
              "is_vote": 1,
              "text": "今日任务做完打卡 <a href=\"https://weibo.com/8282915075/5377975660842888\">网页链接</a> <a href=\"http://t.cn/AXQnckej\">网页链接</a>",
              "user": { "idstr": "6322615842", "screen_name": "猫偶尔犯困" }
            }
        """.trimIndent()
        val vote = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain().vote
        assertNotNull(vote)
        assertEquals("微博投票", vote!!.title)
        assertEquals("https://t.cn/AXQnckej", vote.pageUrl)
        assertTrue(vote.options.isEmpty())
    }

    @Test
    fun `normalizeLivePhotoVideoUrl and buildLivePhotoPlayProxyUrl wrap unsigned sinaimg mov urls`() {
        val rawMov = "https://livephoto.us.sinaimg.cn/002GMWJ6gx08Dn951Vvq0f0f0100KAMu0k01.mov"
        val expectedWrapped =
            "https://video.weibo.com/media/play?livephoto=https%3A%2F%2Flivephoto.us.sinaimg.cn%2F002GMWJ6gx08Dn951Vvq0f0f0100KAMu0k01.mov"
        assertEquals(expectedWrapped, DtoMappers.normalizeLivePhotoVideoUrl(rawMov))
        assertEquals(expectedWrapped, DtoMappers.normalizeLivePhotoVideoUrl(expectedWrapped))

        val signedMov = "$rawMov?Expires=1798107353&ssig=QM8AXDy%2F54&KID=unistore,video"
        assertEquals(signedMov, DtoMappers.normalizeLivePhotoVideoUrl(signedMov))
        assertEquals(expectedWrapped, DtoMappers.buildLivePhotoPlayProxyUrl(signedMov))
        assertEquals(null, DtoMappers.buildLivePhotoPlayProxyUrl("https://video.weibo.com/live.mp4"))
    }

    @Test
    fun `pic_infos maps livephoto video and mobile videoSrc fields to normalized play urls`() {
        val rawMov = "https://livephoto.us.sinaimg.cn/002GMWJ6gx08Dn951Vvq0f0f0100KAMu0k01.mov"
        val expectedWrapped =
            "https://video.weibo.com/media/play?livephoto=https%3A%2F%2Flivephoto.us.sinaimg.cn%2F002GMWJ6gx08Dn951Vvq0f0f0100KAMu0k01.mov"
        val rawJson = """
            {
              "idstr": "5379419812141648",
              "text": "实况测试",
              "user": { "idstr": "7960845788", "screen_name": "测试用户" },
              "pic_ids": ["lp1", "lp2"],
              "pic_infos": {
                "lp1": {
                  "pic_id": "lp1",
                  "type": "livephoto",
                  "video": "$rawMov",
                  "bmiddle": { "url": "https://wx3.sinaimg.cn/orj360/lp1.jpg", "width": 360, "height": 479 },
                  "largest": { "url": "https://wx3.sinaimg.cn/mw2000/lp1.jpg", "width": 2048, "height": 2730 }
                },
                "lp2": {
                  "pic_id": "lp2",
                  "type": "pic",
                  "videoSrc": "$expectedWrapped",
                  "bmiddle": { "url": "https://wx3.sinaimg.cn/orj360/lp2.jpg", "width": 360, "height": 479 },
                  "largest": { "url": "https://wx3.sinaimg.cn/mw2000/lp2.jpg", "width": 2048, "height": 2730 }
                }
              }
            }
        """.trimIndent()
        val images = WeiboJson.decodeFromString<StatusDto>(rawJson).toDomain().images
        assertEquals(2, images.size)
        assertEquals(MediaKind.LIVE_PHOTO, images[0].kind)
        assertEquals(expectedWrapped, images[0].liveVideoUrl)
        assertEquals(MediaKind.LIVE_PHOTO, images[1].kind)
        assertEquals(expectedWrapped, images[1].liveVideoUrl)
    }
}
