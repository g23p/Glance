package com.weibotest.app

import com.weibotest.app.core.model.RichTextParser
import com.weibotest.app.core.model.RichTextSegment
import com.weibotest.app.core.model.UrlStructDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextParserTest {

    @Test
    fun `parses mentions topics links emojis entities and strips trailing expand`() {
        val html = """
            Hello &amp; &lt;World&gt;&#39;s<br/>
            <a href="/n/Alice">@Alice</a> 推荐 <a href="https://s.weibo.com/weibo?q=%23Compose%23">#Compose#</a>
            <a href="http://t.cn/A6test">网页链接</a> [微笑]... <a href="/detail/1">展开</a>
        """.trimIndent()
        val urlStruct = listOf(
            UrlStructDto(
                urlTitle = "Android官网",
                shortUrl = "http://t.cn/A6test",
                longUrl = "https://developer.android.com/compose",
            ),
        )

        val segments = RichTextParser.parse(htmlText = html, urlStruct = urlStruct)
        assertTrue(segments.any { it == RichTextSegment.Mention("Alice") })
        assertTrue(segments.any { it == RichTextSegment.Topic("Compose") })
        assertTrue(
            segments.any {
                it == RichTextSegment.Link("Android官网", "https://developer.android.com/compose")
            },
        )
        assertTrue(segments.any { it == RichTextSegment.Emoji("[微笑]") })

        val plainJoined = segments.filterIsInstance<RichTextSegment.Plain>().joinToString("") { it.text }
        assertTrue(plainJoined.contains("Hello & <World>'s\n"))
        assertEquals(false, plainJoined.contains("展开"))
    }

    @Test
    fun `extracts emoji url from inline img tag regardless of attribute order`() {
        val html = """震惊 <img alt="[震惊]" src="//face.t.sinajs.cn/t4/appstyle/expression/ext/normal/43/2018new_zhenjing_org.png" /> 和 <img src="http://face.t.sinajs.cn/t4/aini.png" alt="[爱你]">"""
        val segments = RichTextParser.parse(htmlText = html)
        assertTrue(
            segments.any {
                it == RichTextSegment.Emoji(
                    code = "[震惊]",
                    url = "https://face.t.sinajs.cn/t4/appstyle/expression/ext/normal/43/2018new_zhenjing_org.png",
                )
            },
        )
        assertTrue(
            segments.any {
                it == RichTextSegment.Emoji(
                    code = "[爱你]",
                    url = "https://face.t.sinajs.cn/t4/aini.png",
                )
            },
        )
    }

    @Test
    fun `omits trailing weibo video anchor when omitVideoLinks is true and preserves normal links`() {
        val html = """
            今天新闻速览 <a href="http://t.cn/A6normal">新闻专题</a>
            <a target="_blank" href="https://video.weibo.com/show?fid=1034:5123456"><img class="icon-link" src="https://h5.sinaimg.cn/upload/2015/02/10/timeline_card_small_video_default.png"/>人民日报的微博视频</a>
        """.trimIndent()
        val urlStruct = listOf(
            UrlStructDto(
                urlTitle = "新闻专题",
                shortUrl = "http://t.cn/A6normal",
                longUrl = "https://news.example.com/report",
            ),
        )

        val omittedSegments = RichTextParser.parse(
            htmlText = html,
            urlStruct = urlStruct,
            omitVideoLinks = true,
        )
        assertFalse(omittedSegments.any { it is RichTextSegment.Link && it.label.contains("微博视频") })
        assertTrue(
            omittedSegments.any {
                it == RichTextSegment.Link("新闻专题", "https://news.example.com/report")
            },
        )

        val preservedSegments = RichTextParser.parse(
            htmlText = html,
            urlStruct = urlStruct,
            omitVideoLinks = false,
        )
        assertTrue(preservedSegments.any { it is RichTextSegment.Link && it.label == "人民日报的微博视频" })
    }

    @Test
    fun `omits plain-text video short url when urlStruct marks it as video`() {
        val rawText = "看看现场画面 http://t.cn/A6vid999 "
        val urlStruct = listOf(
            UrlStructDto(
                urlTitle = "人民日报的微博视频",
                shortUrl = "http://t.cn/A6vid999",
                longUrl = "https://weibo.com/tv/show/1034:5123456",
                urlTypePic = "https://h5.sinaimg.cn/upload/2015/02/10/timeline_card_small_video_default.png",
            ),
        )

        val segments = RichTextParser.parse(
            htmlText = "",
            rawText = rawText,
            urlStruct = urlStruct,
            omitVideoLinks = true,
        )
        assertFalse(segments.any { it is RichTextSegment.Link })
        val joinedPlain = segments.filterIsInstance<RichTextSegment.Plain>().joinToString("") { it.text }
        assertEquals("看看现场画面", joinedPlain)
    }

    @Test
    fun `resolves plain-text short url via urlStruct and falls back to oriUrl`() {
        val rawText = "看看这条微博 http://t.cn/A6post1 和这条 http://t.cn/A6post2"
        val urlStruct = listOf(
            UrlStructDto(
                urlTitle = "微博正文",
                shortUrl = "http://t.cn/A6post1",
                longUrl = "https://weibo.com/2213561393/RwEROvUsI",
            ),
            UrlStructDto(
                urlTitle = "转发链接",
                shortUrl = "http://t.cn/A6post2",
                longUrl = "http://t.cn/A6post2",
                oriUrl = "sinaweibo://detail?mblogid=RwEROvUsI",
            ),
        )

        val segments = RichTextParser.parse(htmlText = "", rawText = rawText, urlStruct = urlStruct)
        assertTrue(
            segments.any {
                it == RichTextSegment.Link("微博正文", "https://weibo.com/2213561393/RwEROvUsI")
            },
        )
        assertTrue(
            segments.any {
                it == RichTextSegment.Link("转发链接", "sinaweibo://detail?mblogid=RwEROvUsI")
            },
        )
    }
}
