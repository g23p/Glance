package com.weibotest.app

import com.weibotest.app.core.model.ChannelKind
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.network.FeedRouteSpec
import com.weibotest.app.core.network.FeedRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedRouterTest {
    private val router = FeedRouter("https://weibo.com")
    private val uid = "1234567890"

    @Test
    fun `10001 prefix routes to unreadfriendstimeline with since_id or max_id`() {
        val channel = FeedChannel("10001$uid", "全部关注", "默认分组", kind = ChannelKind.GROUP)

        val firstPage = router.buildRoute(channel, uid, cursor = "")
        assertEquals("/ajax/feed/unreadfriendstimeline", firstPage.url.encodedPath)
        assertEquals("10001$uid", firstPage.url.queryParameter("list_id"))
        assertEquals("0", firstPage.url.queryParameter("since_id"))
        assertNull(firstPage.url.queryParameter("max_id"))

        val nextPage = router.buildRoute(channel, uid, cursor = "5110009999999999999")
        assertEquals("5110009999999999999", nextPage.url.queryParameter("max_id"))
        assertNull(nextPage.url.queryParameter("since_id"))
    }

    @Test
    fun `11000 11001 11002 prefixes route to friendstimeline`() {
        listOf("11000$uid", "11001$uid", "11002$uid").forEach { gid ->
            val channel = FeedChannel(gid, "分组", "默认分组", kind = ChannelKind.GROUP)
            val firstRoute = router.buildRoute(channel, uid)
            assertEquals("/ajax/feed/friendstimeline", firstRoute.url.encodedPath)
            assertEquals(gid, firstRoute.url.queryParameter("list_id"))
            assertEquals(gid, firstRoute.url.queryParameter("fid"))
            assertEquals("4", firstRoute.url.queryParameter("refresh"))
            assertEquals("0", firstRoute.url.queryParameter("since_id"))

            val nextRoute = router.buildRoute(channel, uid, cursor = "5110008888888")
            assertEquals("0", nextRoute.url.queryParameter("refresh"))
            assertEquals("5110008888888", nextRoute.url.queryParameter("max_id"))
            assertNull(nextRoute.url.queryParameter("since_id"))
        }
    }

    @Test
    fun `10009 bilateral and custom groups route to groupstimeline`() {
        val bilateral = FeedChannel("10009$uid", "互相关注", "默认分组", kind = ChannelKind.GROUP)
        val biRoute = router.buildRoute(bilateral, uid)
        assertEquals("/ajax/feed/groupstimeline", biRoute.url.encodedPath)
        assertEquals("1", biRoute.url.queryParameter("fast_refresh"))
        assertEquals("https://weibo.com/mygroups?gid=10009$uid", biRoute.referer)

        val custom = FeedChannel("4891234567", "数码圈", "我的分组", kind = ChannelKind.GROUP)
        val firstCustom = router.buildRoute(custom, uid)
        assertEquals("4", firstCustom.url.queryParameter("refresh"))
        assertEquals("0", firstCustom.url.queryParameter("since_id"))

        val secondCustom = router.buildRoute(custom, uid, cursor = "9988776655")
        assertEquals("0", secondCustom.url.queryParameter("refresh"))
        assertEquals("9988776655", secondCustom.url.queryParameter("max_id"))
    }

    @Test
    fun `type 8888 hot channel routes to hottimeline`() {
        val hot = FeedChannel("102803", "热门", "频道", type = "8888", containerId = "102803", kind = ChannelKind.CHANNEL)
        val route = router.buildRoute(hot, uid)
        assertEquals("/ajax/feed/hottimeline", route.url.encodedPath)
        assertEquals("102803", route.url.queryParameter("group_id"))
        assertEquals("102803", route.url.queryParameter("containerid"))
        assertEquals("discover|new_feed", route.url.queryParameter("extparam"))
        assertEquals("0", route.url.queryParameter("max_id"))
    }

    @Test
    fun `favorites routes to all_fav with fav referer`() {
        val fav = FeedChannel("favorites_$uid", "我的收藏", "个人列表", kind = ChannelKind.FAVORITES)
        val route = router.buildRoute(fav, uid, page = 2)
        assertEquals("/ajax/favorites/all_fav", route.url.encodedPath)
        assertEquals("2", route.url.queryParameter("page"))
        assertEquals("https://weibo.com/fav", route.referer)
        assertEquals(FeedRouteSpec.ResponseShape.FAVORITES, route.responseShape)
    }

    @Test
    fun `liked routes to likelist with page-based shape`() {
        val liked = FeedChannel("liked_$uid", "我赞过的", "个人列表", kind = ChannelKind.LIKED)
        val route = router.buildRoute(liked, uid, page = 3)
        assertEquals("/ajax/statuses/likelist", route.url.encodedPath)
        assertEquals("3", route.url.queryParameter("page"))
        assertEquals(FeedRouteSpec.ResponseShape.PAGE_BASED_FEED, route.responseShape)
    }
}
