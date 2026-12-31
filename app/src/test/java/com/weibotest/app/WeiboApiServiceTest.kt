package com.weibotest.app

import com.weibotest.app.core.model.ArticleContentBlock
import com.weibotest.app.core.model.ChannelKind
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.network.TokenCookieProvider
import com.weibotest.app.core.network.WeiboAjaxHeadersInterceptor
import com.weibotest.app.core.network.WeiboApiException
import com.weibotest.app.core.network.WeiboApiService
import com.weibotest.app.core.network.WeiboCookieJar
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class WeiboApiServiceTest {
    private lateinit var server: MockWebServer
    private lateinit var service: WeiboApiService

    private val fakeCookieProvider = object : TokenCookieProvider {
        override fun getCookiesForUrl(url: HttpUrl): List<Cookie> = emptyList()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = Unit
        override fun getXsrfToken(): String = "decoded-xsrf-token-123"
    }

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val client = OkHttpClient.Builder()
            .cookieJar(WeiboCookieJar(fakeCookieProvider))
            .addInterceptor(WeiboAjaxHeadersInterceptor(fakeCookieProvider))
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val baseUrl = server.url("/").toString().trimEnd('/')
        service = WeiboApiService(client, baseUrl = baseUrl, cardBaseUrl = baseUrl)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `injects X-XSRF-TOKEN header and parses valid json`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":1,"statuses":[],"max_id_str":"0"}"""),
        )
        val channel = FeedChannel("10001123", "全部关注", "默认", kind = ChannelKind.GROUP)
        val page = service.fetchFeed(channel, "123")
        assertEquals(0, page.posts.size)

        val recorded = server.takeRequest()
        assertEquals("decoded-xsrf-token-123", recorded.getHeader("X-XSRF-TOKEN"))
        assertEquals("XMLHttpRequest", recorded.getHeader("X-Requested-With"))
    }

    @Test
    fun `http 302 throws SessionExpired`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "https://passport.weibo.cn/signin/login"),
        )
        try {
            service.getAllGroups("123")
            fail("Expected SessionExpired")
        } catch (_: WeiboApiException.SessionExpired) {
            // Expected
        }
    }

    @Test
    fun `html login response throws SessionExpired`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("<!DOCTYPE html><html><body>Login</body></html>"),
        )
        try {
            service.getAllGroups("123")
            fail("Expected SessionExpired")
        } catch (_: WeiboApiException.SessionExpired) {
            // Expected
        }
    }

    @Test
    fun `ok zero throws RiskControl`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":0,"msg":"blocked"}"""),
        )
        try {
            service.getAllGroups("123")
            fail("Expected RiskControl")
        } catch (_: WeiboApiException.RiskControl) {
            // Expected
        }
    }

    @Test
    fun `fetchCurrentUid extracts uid from 10001 even though toChannels filters it out`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "ok": 1,
                      "groups": [
                        {
                          "title": "默认分组",
                          "group": [
                            { "gid": "1000178901234", "title": "全部关注", "type": "10001" },
                            { "gid": "1100078901234", "title": "最新微博", "type": "11000" }
                          ]
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )
        assertEquals("78901234", service.fetchCurrentUid())
    }

    @Test
    fun `fetchCurrentUid falls back to 11000 or 11001 when 10001 is absent`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "ok": 1,
                      "groups": [
                        {
                          "title": "默认分组",
                          "group": [
                            { "gid": "1100155667788", "title": "特别关注", "type": "11001" }
                          ]
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )
        assertEquals("55667788", service.fetchCurrentUid())
    }

    @Test
    fun `getEmoticonMap parses nested statuses config emoji entries`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "ok": 1,
                      "data": {
                        "emoticon": {
                          "norm": {
                            "默认": [
                              { "phrase": "[震惊]", "url": "//face.t.sinajs.cn/t4/zhenjing.png" },
                              { "phrase": "[爱你]", "icon": "http://face.t.sinajs.cn/t4/aini.png" }
                            ]
                          }
                        }
                      }
                    }
                    """.trimIndent(),
                ),
        )
        val map = service.getEmoticonMap()
        assertEquals("https://face.t.sinajs.cn/t4/zhenjing.png", map["[震惊]"])
        assertEquals("https://face.t.sinajs.cn/t4/aini.png", map["[爱你]"])
    }

    @Test
    fun `fetchFeed filters isAd 1 and tolerates a malformed status entry`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "ok": 1,
                      "max_id_str": "5110000888",
                      "statuses": [
                        {
                          "idstr": "101",
                          "isAd": 1,
                          "text": "广告微博",
                          "user": { "idstr": "10", "screen_name": "Ad" }
                        },
                        "malformed-entry",
                        {
                          "idstr": "102",
                          "isAd": 0,
                          "text": "正常微博正文",
                          "pic_infos": [],
                          "user": { "idstr": "20", "screen_name": "Alice", "verified": 1 }
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )
        val channel = FeedChannel("11000123", "全部关注", "默认", kind = ChannelKind.GROUP)
        val page = service.fetchFeed(channel, "123")
        assertEquals(1, page.posts.size)
        assertEquals("102", page.posts.first().id)
        assertEquals("5110000888", page.nextCursor)
        assertEquals(true, page.hasMore)
    }

    @Test
    fun `getArticleDetail parses string code nested cover_img object and inline images`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "code": "100000",
                      "msg": "success",
                      "data": {
                        "object_id": "1022:2309404590415423603126",
                        "title": "设计海报特辑",
                        "summary": "摘要文本",
                        "cover_img": {
                          "image": { "url": "//wx1.sinaimg.cn/large/cover_small.jpg" },
                          "full_image": { "url": "http://wx2.sinaimg.cn/large/cover_full.jpg" }
                        },
                        "create_at": "2026-12-16",
                        "complete_create_at": "2026-12-16 10:00:00",
                        "read_count": "21354",
                        "url": "https://weibo.com/ttarticle/p/show?id=2309404590415423603126",
                        "userinfo": { "id": 2344909147, "screen_name": "测试编辑部" },
                        "content": "<p>第一段正文</p><p><img src=\"//wx1.sinaimg.cn/large/pic1.jpg\"></p><p>第二段正文</p>"
                      }
                    }
                    """.trimIndent(),
                ),
        )

        val detail = service.getArticleDetail("2309404590415423603126")
        assertEquals("设计海报特辑", detail.title)
        assertEquals("https://wx2.sinaimg.cn/large/cover_full.jpg", detail.coverUrl)
        assertEquals("测试编辑部", detail.author?.screenName)
        assertEquals(listOf("第一段正文", "第二段正文"), detail.paragraphs)
        assertEquals(
            listOf(
                ArticleContentBlock.Text("第一段正文"),
                ArticleContentBlock.Image("https://wx1.sinaimg.cn/large/pic1.jpg"),
                ArticleContentBlock.Text("第二段正文"),
            ),
            detail.blocks,
        )
    }

    @Test
    fun `getArticleDetail resolves canonical id via redirect fallback after 100002`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"code":100002,"msg":"不是有效的文章对象Id","data":{"article_version":2}}"""),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/article/m/show/id/2309404590415423603126"),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "code": "100000",
                      "data": {
                        "id": "2309404590415423603126",
                        "title": "重定向后成功加载",
                        "content": "<p>正文内容</p>"
                      }
                    }
                    """.trimIndent(),
                ),
        )

        val pageUrl = server.url("/short/article").toString()
        val detail = service.getArticleDetail("bad_page_id", pageUrl = pageUrl)
        assertEquals("重定向后成功加载", detail.title)
        assertEquals(listOf("正文内容"), detail.paragraphs)
    }

    @Test
    fun `getArticleDetail surfaces server msg on code 100002 when no redirect exists`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"code":100002,"msg":"不是有效的文章对象Id"}"""),
        )
        try {
            service.getArticleDetail("invalid_id")
            fail("Expected RiskControl")
        } catch (e: WeiboApiException.RiskControl) {
            assertTrue(e.message.orEmpty().contains("100002"))
            assertTrue(e.message.orEmpty().contains("不是有效的文章对象Id"))
        }
    }

    @Test
    fun `resolveRedirectUrl follows redirect hops to target post url`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "https://weibo.com/2213561393/RwEROvUsI"),
        )
        val startUrl = server.url("/short").toString()
        val resolved = service.resolveRedirectUrl(
            url = startUrl,
            maxHops = 3,
            shouldFollow = { it.startsWith(server.url("/").toString()) },
        )
        assertEquals("https://weibo.com/2213561393/RwEROvUsI", resolved)
    }

    @Test
    fun `getEditHistory parses statuses nested data statuses and direct data array`() = runTest {
        val itemJson = """{"idstr":"5001","text":"版本内容","created_at":"Mon Dec 15 20:00:00 +0800 2026","edit_at":"Mon Dec 15 20:10:00 +0800 2026","user":{"idstr":"10","screen_name":"作者"}}"""

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":1,"statuses":[$itemJson]}"""))
        val topLevel = service.getEditHistory("5001", page = 1)
        val req = server.takeRequest()
        assertTrue(req.path.orEmpty().contains("/ajax/statuses/editHistory?mid=5001&page=1"))
        assertTrue(req.getHeader("Referer").orEmpty().endsWith("/detail/5001"))
        assertEquals(1, topLevel.size)
        assertTrue(topLevel[0].editedAtDisplay.isNotBlank())

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":1,"data":{"statuses":[$itemJson]}}"""))
        assertEquals(1, service.getEditHistory("5001", page = 1).size)

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":1,"data":[$itemJson]}"""))
        assertEquals(1, service.getEditHistory("5001", page = 1).size)
    }

    @Test
    fun `friends searchStatuses and searchUsers pass page params and accept string totals`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":1,"users":[{"idstr":"u2","screen_name":"B"}],"total_number":"50","next_cursor":"20"}"""),
        )
        val fans = service.getFriendsList("123", page = 2, fans = true)
        val fansReq = server.takeRequest()
        assertTrue(fansReq.path.orEmpty().contains("page=2"))
        assertTrue(fansReq.path.orEmpty().contains("relate=fans"))
        assertEquals(1, fans.size)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":1,"statuses":[{"idstr":"s2","text":"hi","user":{"idstr":"u1","screen_name":"A"}}],"total_number":"99"}"""),
        )
        val statuses = service.searchStatuses("compose", page = 3, onlyFollowing = true, onlyOriginal = false)
        val statusReq = server.takeRequest()
        assertTrue(statusReq.path.orEmpty().contains("page=3"))
        assertTrue(statusReq.path.orEmpty().contains("atten=1"))
        assertEquals(1, statuses.size)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":1,"users":[{"idstr":"u3","screen_name":"C"}],"total_number":"42"}"""),
        )
        val users = service.searchUsers("compose", page = 2)
        val userReq = server.takeRequest()
        assertTrue(userReq.path.orEmpty().contains("page=2"))
        assertEquals(1, users.size)
    }

    @Test
    fun `getUserStatuses sends since_id and normalizes terminal cursors`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"ok":1,"data":{"list":[{"idstr":"p1","text":"first","user":{"idstr":"u1","screen_name":"A"}}],"since_id":"5208675585099111kp2","total":"120"}}""",
                ),
        )
        val (page1Posts, page1Cursor) = service.getUserStatuses("u1", page = 1)
        val req1 = server.takeRequest()
        assertTrue(req1.path.orEmpty().contains("/ajax/statuses/mymblog"))
        assertTrue(req1.path.orEmpty().contains("uid=u1"))
        assertTrue(req1.path.orEmpty().contains("page=1"))
        assertTrue(req1.path.orEmpty().contains("feature=0"))
        assertTrue(!req1.path.orEmpty().contains("since_id="))
        assertEquals(1, page1Posts.size)
        assertEquals("5208675585099111kp2", page1Cursor)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"ok":1,"data":{"list":[{"idstr":"p2","text":"second","user":{"idstr":"u1","screen_name":"A"}}],"since_id":"0","total":120}}""",
                ),
        )
        val (page2Posts, page2Cursor) = service.getUserStatuses("u1", page = 2, sinceId = page1Cursor)
        val req2 = server.takeRequest()
        assertTrue(req2.path.orEmpty().contains("page=2"))
        assertTrue(req2.path.orEmpty().contains("since_id=5208675585099111kp2"))
        assertEquals(1, page2Posts.size)
        assertEquals("", page2Cursor)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{"ok":1,"data":{"list":[],"since_id":""}}""",
                ),
        )
        val (_, emptyCursor) = service.getUserStatuses("u1", page = 3, sinceId = "abc")
        assertEquals("", emptyCursor)
    }

    @Test
    fun `getUserImageWall and getUserVideos pass cursors and normalize terminal values`() = runTest {
        val realCursor = "4983950777909567_4983152500801576|1034:4982881450393669_20231228_-1"
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":1,"data":{"list":[{"pid":"pic1","mid":12345,"timeline_month":"01"}],"since_id":"$realCursor"}}"""),
        )
        val (page1Images, page1Cursor) = service.getUserImageWall("u1", sinceId = "0")
        val page1Req = server.takeRequest()
        assertTrue(page1Req.path.orEmpty().contains("sinceid=0"))
        assertTrue(page1Req.path.orEmpty().contains("has_album=true"))
        assertEquals(1, page1Images.size)
        assertEquals(realCursor, page1Cursor)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":1,"data":{"list":[{"pid":"pic2","mid":"m2","url":"https://wx1.sinaimg.cn/orj360/pic2.jpg"}],"since_id":0}}"""),
        )
        val (page2Images, page2Cursor) = service.getUserImageWall("u1", sinceId = page1Cursor)
        val page2Req = server.takeRequest()
        assertTrue(page2Req.path.orEmpty().contains("sinceid="))
        assertTrue(!page2Req.path.orEmpty().contains("has_album=true"))
        assertEquals(1, page2Images.size)
        assertEquals("", page2Cursor)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":1,"data":{"list":[{"pid":"pic3","mid":"m3"}],"sinceid":"legacy_cursor"}}"""),
        )
        val (_, legacyCursor) = service.getUserImageWall("u1", sinceId = "prev")
        server.takeRequest()
        assertEquals("legacy_cursor", legacyCursor)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":1,"data":{"list":[{"idstr":"v1","text":"video","user":{"idstr":"u1","screen_name":"A"}}],"next_cursor":"-1"}}"""),
        )
        val (videos, nextVidCursor) = service.getUserVideos("u1", cursor = "vidCursor9")
        val vidReq = server.takeRequest()
        assertTrue(vidReq.path.orEmpty().contains("cursor=vidCursor9"))
        assertEquals(1, videos.size)
        assertEquals("", nextVidCursor)
    }
}
