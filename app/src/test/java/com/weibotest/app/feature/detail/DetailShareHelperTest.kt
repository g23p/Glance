package com.weibotest.app.feature.detail

import androidx.lifecycle.Lifecycle
import com.weibotest.app.core.model.RichTextSegment
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailShareHelperTest {

    private fun samplePost(
        id: String = "5123456789",
        mblogid: String = "Pb123XyZ",
        uid: String = "1234567890",
        screenName: String = "测试博主",
        segments: List<RichTextSegment> = emptyList(),
        rawText: String = "",
    ) = WeiboPost(
        id = id,
        mblogid = mblogid,
        author = WeiboUser(
            id = uid,
            screenName = screenName,
            avatarUrl = "",
            avatarHdUrl = "",
        ),
        createdAtDisplay = "12:00",
        createdAtRaw = "",
        source = "",
        regionName = "",
        segments = segments,
        rawText = rawText,
        isLongText = false,
        repostsCount = 0,
        commentsCount = 0,
        attitudesCount = 0,
    )

    @Test
    fun `buildWeiboPostUrl prefers uid and mblogid`() {
        val post = samplePost(uid = "2213526752", mblogid = "RvW3oghMS", id = "999")
        assertEquals("https://weibo.com/2213526752/RvW3oghMS", buildWeiboPostUrl(post))
    }

    @Test
    fun `buildWeiboPostUrl falls back to detail id when uid or mblogid missing`() {
        val noMblogid = samplePost(uid = "2213526752", mblogid = "", id = "512345")
        assertEquals("https://weibo.com/detail/512345", buildWeiboPostUrl(noMblogid))

        val noUid = samplePost(uid = "", mblogid = "RvW3oghMS", id = "512345")
        assertEquals("https://weibo.com/detail/512345", buildWeiboPostUrl(noUid))
    }

    @Test
    fun `buildWeiboShareText combines author segments and url`() {
        val post = samplePost(
            uid = "1001",
            mblogid = "AbCd123",
            screenName = "人民日报",
            segments = listOf(
                RichTextSegment.Plain("你好 "),
                RichTextSegment.Mention("张三"),
                RichTextSegment.Plain(" "),
                RichTextSegment.Topic("早安"),
                RichTextSegment.Emoji("[太阳]"),
            ),
        )
        assertEquals(
            "@人民日报：你好 @张三 #早安#[太阳]\nhttps://weibo.com/1001/AbCd123",
            buildWeiboShareText(post),
        )
    }

    @Test
    fun `buildWeiboShareText truncates long body and handles media-only post`() {
        val longText = "a".repeat(150)
        val longPost = samplePost(
            segments = listOf(RichTextSegment.Plain(longText)),
        )
        assertEquals(
            "@测试博主：${"a".repeat(120)}…\nhttps://weibo.com/1234567890/Pb123XyZ",
            buildWeiboShareText(longPost),
        )

        val emptyBodyPost = samplePost(segments = emptyList(), rawText = "")
        assertEquals(
            "@测试博主 的微博\nhttps://weibo.com/1234567890/Pb123XyZ",
            buildWeiboShareText(emptyBodyPost),
        )
    }

    @Test
    fun `shouldShowDestinationModalSheet allows display only when top entry is resumed`() {
        assertTrue(shouldShowDestinationModalSheet(isTopEntry = true, lifecycleState = Lifecycle.State.RESUMED))
        assertFalse(shouldShowDestinationModalSheet(isTopEntry = false, lifecycleState = Lifecycle.State.RESUMED))
        assertFalse(shouldShowDestinationModalSheet(isTopEntry = true, lifecycleState = Lifecycle.State.STARTED))
        assertFalse(shouldShowDestinationModalSheet(isTopEntry = true, lifecycleState = Lifecycle.State.CREATED))
        assertFalse(shouldShowDestinationModalSheet(isTopEntry = false, lifecycleState = Lifecycle.State.STARTED))
    }
}
