package com.weibotest.app

import com.weibotest.app.core.data.FeedCacheMerger
import com.weibotest.app.core.data.FeedCacheStore
import com.weibotest.app.core.model.FeedGap
import com.weibotest.app.core.model.RichTextSegment
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedCacheMergerTest {

    private fun samplePost(
        id: String,
        reposts: Int = 1,
        comments: Int = 2,
        attitudes: Int = 3,
        editCount: Int = 0,
        rawText: String = "正文 $id",
        isLongText: Boolean = false,
        isLongTextLoaded: Boolean = false,
        retweetedPost: WeiboPost? = null,
    ): WeiboPost = WeiboPost(
        id = id,
        mblogid = "m$id",
        author = WeiboUser(
            id = "u1",
            screenName = "用户1",
            avatarUrl = "https://tvax1.sinaimg.cn/a.jpg",
            avatarHdUrl = "",
        ),
        createdAtDisplay = "12:00",
        createdAtRaw = "",
        source = "微博网页版",
        regionName = "北京",
        segments = listOf(RichTextSegment.Plain(rawText)),
        rawText = rawText,
        isLongText = isLongText,
        isLongTextLoaded = isLongTextLoaded,
        repostsCount = reposts,
        commentsCount = comments,
        attitudesCount = attitudes,
        editCount = editCount,
        retweetedPost = retweetedPost,
        repostsText = reposts.toString(),
        commentsText = comments.toString(),
        attitudesText = attitudes.toString(),
    )

    @Test
    fun `mergeRefresh with overlap seamlessly stitches older tail updates counts and preserves expanded long text`() {
        val existing = listOf(
            samplePost(
                id = "3",
                reposts = 1,
                comments = 1,
                attitudes = 1,
                rawText = "完整长微博正文...",
                isLongText = true,
                isLongTextLoaded = true,
            ),
            samplePost(id = "2", reposts = 2, comments = 2, attitudes = 2),
            samplePost(id = "1", reposts = 5, comments = 6, attitudes = 7),
        )
        val fresh = listOf(
            samplePost(id = "4", reposts = 10, comments = 20, attitudes = 30),
            samplePost(
                id = "3",
                reposts = 99,
                comments = 88,
                attitudes = 77,
                rawText = "截断预览...",
                isLongText = true,
                isLongTextLoaded = false,
            ),
        )

        val result = FeedCacheMerger.mergeRefresh(
            existingPosts = existing,
            existingGaps = emptyList(),
            existingCursor = "cursor_old_tail",
            existingHasMore = true,
            existingPage = 3,
            freshPosts = fresh,
            freshCursor = "cursor_fresh_only",
            freshHasMore = true,
            preserveOlderTail = true,
        )

        assertEquals(listOf("4", "3", "2", "1"), result.posts.map { it.id })
        assertTrue(result.gaps.isEmpty())
        assertEquals(1, result.newCount)
        assertEquals("cursor_old_tail", result.nextCursor)
        assertTrue(result.hasMore)
        assertEquals(3, result.page)

        val mergedPost3 = result.posts[1]
        assertEquals(99, mergedPost3.repostsCount)
        assertEquals(88, mergedPost3.commentsCount)
        assertEquals(77, mergedPost3.attitudesCount)
        assertTrue(mergedPost3.isLongTextLoaded)
        assertEquals("完整长微博正文...", mergedPost3.rawText)
    }

    @Test
    fun `mergeRefresh without overlap prepends fresh posts and inserts a gap node`() {
        val existing = listOf(
            samplePost("2"),
            samplePost("1"),
        )
        val fresh = listOf(
            samplePost("10"),
            samplePost("9"),
        )

        val result = FeedCacheMerger.mergeRefresh(
            existingPosts = existing,
            existingGaps = emptyList(),
            existingCursor = "cursor_1",
            existingHasMore = true,
            existingPage = 2,
            freshPosts = fresh,
            freshCursor = "cursor_9",
            freshHasMore = true,
            preserveOlderTail = true,
        )

        assertEquals(listOf("10", "9", "2", "1"), result.posts.map { it.id })
        assertEquals(2, result.newCount)
        assertEquals(listOf(FeedGap(afterPostId = "9", cursor = "cursor_9")), result.gaps)
        assertEquals("cursor_1", result.nextCursor)
        assertEquals(2, result.page)
    }

    @Test
    fun `mergeGapFill bridges into older cached tail and removes resolved gap`() {
        val current = listOf(
            samplePost("10"),
            samplePost("9"),
            samplePost("4", attitudes = 1),
            samplePost("1"),
        )
        val gap = FeedGap(afterPostId = "9", cursor = "cursor_9")
        val filled = listOf(
            samplePost("8"),
            samplePost("6"),
            samplePost("4", attitudes = 44),
        )

        val result = FeedCacheMerger.mergeGapFill(
            currentPosts = current,
            currentGaps = listOf(gap),
            gap = gap,
            filledPosts = filled,
            filledNextCursor = "cursor_4",
            filledHasMore = true,
        )

        assertEquals(listOf("10", "9", "8", "6", "4", "1"), result.posts.map { it.id })
        assertTrue(result.gaps.isEmpty())
        assertEquals(44, result.posts.first { it.id == "4" }.attitudesCount)
    }

    @Test
    fun `mergeGapFill partial fill advances gap cursor to last newly filled post`() {
        val current = listOf(
            samplePost("10"),
            samplePost("9"),
            samplePost("2"),
            samplePost("1"),
        )
        val gap = FeedGap(afterPostId = "9", cursor = "cursor_9")
        val filled = listOf(
            samplePost("8"),
            samplePost("7"),
        )

        val result = FeedCacheMerger.mergeGapFill(
            currentPosts = current,
            currentGaps = listOf(gap),
            gap = gap,
            filledPosts = filled,
            filledNextCursor = "cursor_7",
            filledHasMore = true,
        )

        assertEquals(listOf("10", "9", "8", "7", "2", "1"), result.posts.map { it.id })
        assertEquals(listOf(FeedGap(afterPostId = "7", cursor = "cursor_7")), result.gaps)
    }

    @Test
    fun `overlayBackgroundSync updates engagement metrics in-place without reordering and preserves references when unchanged`() {
        val post1 = samplePost(
            id = "1",
            reposts = 2,
            comments = 3,
            attitudes = 4,
            rawText = "已展开全文",
            isLongText = true,
            isLongTextLoaded = true,
        )
        val post2 = samplePost(id = "2", reposts = 5, comments = 6, attitudes = 7)
        val current = listOf(post1, post2)

        val unchanged = FeedCacheMerger.overlayBackgroundSync(
            currentPosts = current,
            serverPosts = listOf(
                samplePost(
                    id = "1",
                    reposts = 2,
                    comments = 3,
                    attitudes = 4,
                    rawText = "截断预览",
                    isLongText = true,
                    isLongTextLoaded = false,
                ),
            ),
        )
        assertEquals(0, unchanged.second)
        assertSame(current, unchanged.first)

        val updated = FeedCacheMerger.overlayBackgroundSync(
            currentPosts = current,
            serverPosts = listOf(
                samplePost(id = "999", reposts = 100), // not in current -> must NOT be inserted
                samplePost(
                    id = "1",
                    reposts = 12,
                    comments = 33,
                    attitudes = 44,
                    editCount = 0,
                    rawText = "截断预览",
                    isLongText = true,
                    isLongTextLoaded = false,
                ),
            ),
        )
        assertEquals(1, updated.second)
        assertEquals(listOf("1", "2"), updated.first.map { it.id })
        assertEquals(12, updated.first[0].repostsCount)
        assertEquals(33, updated.first[0].commentsCount)
        assertEquals(44, updated.first[0].attitudesCount)
        assertEquals("已展开全文", updated.first[0].rawText)
        assertFalse(updated.first[0].editCount > 0)
        assertSame(post2, updated.first[1])
    }

    @Test
    fun `scrollPosition encode and decode handles valid and malformed values`() {
        val encoded = FeedCacheStore.encodeScrollPosition(index = 14, offsetPx = 328)
        assertEquals("14:328", encoded)
        assertEquals(14 to 328, FeedCacheStore.decodeScrollPosition(encoded))
        assertEquals("0:0", FeedCacheStore.encodeScrollPosition(index = -5, offsetPx = -10))
        assertNull(FeedCacheStore.decodeScrollPosition(null))
        assertNull(FeedCacheStore.decodeScrollPosition(""))
        assertNull(FeedCacheStore.decodeScrollPosition("14"))
        assertNull(FeedCacheStore.decodeScrollPosition("-1:20"))
        assertNull(FeedCacheStore.decodeScrollPosition("abc:20"))
    }
}
