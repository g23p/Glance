package com.weibotest.app.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboLinkRouterTest {

    @Test
    fun `resolveTarget extracts mblogid from desktop and mobile post urls`() {
        assertEquals(
            WeiboLinkTarget.Post("RwEROvUsI"),
            WeiboLinkRouter.resolveTarget("https://weibo.com/2213561393/RwEROvUsI"),
        )
        assertEquals(
            WeiboLinkTarget.Post("RwEROvUsI"),
            WeiboLinkRouter.resolveTarget("http://www.weibo.com/2213561393/RwEROvUsI?type=comment#top"),
        )
        assertEquals(
            WeiboLinkTarget.Post("RwEROvUsI"),
            WeiboLinkRouter.resolveTarget("https://m.weibo.cn/2213561393/RwEROvUsI"),
        )
    }

    @Test
    fun `resolveTarget extracts id from detail status and app scheme urls`() {
        assertEquals(
            WeiboLinkTarget.Post("5123456789"),
            WeiboLinkRouter.resolveTarget("https://m.weibo.cn/status/5123456789"),
        )
        assertEquals(
            WeiboLinkTarget.Post("5123456789"),
            WeiboLinkRouter.resolveTarget("https://weibo.com/detail/5123456789"),
        )
        assertEquals(
            WeiboLinkTarget.Post("RwEROvUsI"),
            WeiboLinkRouter.resolveTarget("sinaweibo://detail?mblogid=RwEROvUsI"),
        )
        assertEquals(
            WeiboLinkTarget.Post("5123456789"),
            WeiboLinkRouter.resolveTarget("https://share.api.weibo.cn/share/123.html?weibo_id=5123456789"),
        )
    }

    @Test
    fun `resolveTarget extracts articles and ignores non-post or external urls`() {
        val articleUrl = "https://card.weibo.com/article/m/show/id/2309404590415423603126"
        assertEquals(
            WeiboLinkTarget.Article("2309404590415423603126", articleUrl),
            WeiboLinkRouter.resolveTarget(articleUrl),
        )
        assertNull(WeiboLinkRouter.resolveTarget("https://weibo.com/u/2213561393"))
        assertNull(WeiboLinkRouter.resolveTarget("https://weibo.com/2213561393/profile"))
        assertNull(WeiboLinkRouter.resolveTarget("https://weibo.com/tv/show/1034:5123456"))
        assertNull(WeiboLinkRouter.resolveTarget("https://example.com/2213561393/RwEROvUsI"))
    }

    @Test
    fun `isWeiboShortUrl identifies t cn links only`() {
        assertTrue(WeiboLinkRouter.isWeiboShortUrl("http://t.cn/A6test12"))
        assertTrue(WeiboLinkRouter.isWeiboShortUrl("https://t.cn/A6test12"))
        assertFalse(WeiboLinkRouter.isWeiboShortUrl("https://t.cn/"))
        assertFalse(WeiboLinkRouter.isWeiboShortUrl("https://weibo.com/2213561393/RwEROvUsI"))
    }
}
