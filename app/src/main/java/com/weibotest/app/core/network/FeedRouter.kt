package com.weibotest.app.core.network

import com.weibotest.app.core.model.ChannelKind
import com.weibotest.app.core.model.FeedChannel
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

data class FeedRouteSpec(
    val url: HttpUrl,
    val referer: String = WeiboSubdomains.REFERER_WEIBO_HOME,
    val responseShape: ResponseShape = ResponseShape.STANDARD_FEED,
) {
    enum class ResponseShape {
        STANDARD_FEED,
        PAGE_BASED_FEED,
        FAVORITES,
    }
}

/**
 * Pure feed endpoint router implementing verified Weibo PC Ajax routing rules:
 * - `10001*` -> `/ajax/feed/unreadfriendstimeline` (using groupstimeline causes HTTP 400!)
 * - `11000*` / `11001*` / `11002*` -> `/ajax/feed/friendstimeline`
 * - `type == "8888"` -> `/ajax/feed/hottimeline`
 * - `ChannelKind.FAVORITES` -> `/ajax/favorites/all_fav`
 * - `ChannelKind.LIKED` -> `/ajax/statuses/likelist`
 * - Other groups -> `/ajax/feed/groupstimeline`
 */
class FeedRouter(private val baseUrl: String = "https://weibo.com") {

    fun buildRoute(
        channel: FeedChannel,
        currentUid: String,
        cursor: String = "",
        page: Int = 1,
    ): FeedRouteSpec {
        val root = baseUrl.trimEnd('/')
        return when {
            channel.kind == ChannelKind.FAVORITES -> {
                val url = "$root/ajax/favorites/all_fav".toHttpUrl().newBuilder()
                    .addQueryParameter("uid", currentUid)
                    .addQueryParameter("page", page.toString())
                    .build()
                FeedRouteSpec(
                    url = url,
                    referer = "$root/fav",
                    responseShape = FeedRouteSpec.ResponseShape.FAVORITES,
                )
            }

            channel.kind == ChannelKind.LIKED -> {
                val url = "$root/ajax/statuses/likelist".toHttpUrl().newBuilder()
                    .addQueryParameter("uid", currentUid)
                    .addQueryParameter("relate", "fans")
                    .addQueryParameter("page", page.toString())
                    .build()
                FeedRouteSpec(
                    url = url,
                    referer = "$root/u/$currentUid",
                    responseShape = FeedRouteSpec.ResponseShape.PAGE_BASED_FEED,
                )
            }

            channel.kind == ChannelKind.CHANNEL || channel.type == "8888" -> {
                val url = "$root/ajax/feed/hottimeline".toHttpUrl().newBuilder()
                    .addQueryParameter("group_id", channel.gid)
                    .addQueryParameter("containerid", channel.containerId.ifBlank { channel.gid })
                    .addQueryParameter("extparam", "discover|new_feed")
                    .addQueryParameter("refresh", "0")
                    .addQueryParameter("count", "20")
                    .addQueryParameter("max_id", cursor.ifBlank { "0" })
                    .build()
                FeedRouteSpec(url = url, referer = "$root/hot")
            }

            channel.gid.startsWith("10001") -> {
                val isFirstPage = cursor.isBlank() || cursor == "0"
                val builder = "$root/ajax/feed/unreadfriendstimeline".toHttpUrl().newBuilder()
                    .addQueryParameter("list_id", channel.gid)
                    .addQueryParameter("refresh", if (isFirstPage) "4" else "0")
                    .addQueryParameter("count", "15")
                if (isFirstPage) {
                    builder.addQueryParameter("since_id", "0")
                } else {
                    builder.addQueryParameter("max_id", cursor)
                }
                FeedRouteSpec(url = builder.build(), referer = "$root/")
            }

            channel.gid.startsWith("11000") ||
                channel.gid.startsWith("11001") ||
                channel.gid.startsWith("11002") -> {
                val isFirstPage = cursor.isBlank() || cursor == "0"
                val builder = "$root/ajax/feed/friendstimeline".toHttpUrl().newBuilder()
                    .addQueryParameter("list_id", channel.gid)
                    .addQueryParameter("fid", channel.gid)
                    .addQueryParameter("refresh", if (isFirstPage) "4" else "0")
                    .addQueryParameter("count", "25")
                if (isFirstPage) {
                    builder.addQueryParameter("since_id", "0")
                } else {
                    builder.addQueryParameter("max_id", cursor)
                }
                FeedRouteSpec(url = builder.build(), referer = "$root/")
            }

            else -> {
                val isFirstPage = cursor.isBlank() || cursor == "0"
                val builder = "$root/ajax/feed/groupstimeline".toHttpUrl().newBuilder()
                    .addQueryParameter("list_id", channel.gid)
                    .addQueryParameter("refresh", if (isFirstPage) "4" else "0")
                    .addQueryParameter("count", "25")
                if (isFirstPage) {
                    builder.addQueryParameter("since_id", "0")
                } else {
                    builder.addQueryParameter("max_id", cursor)
                }
                if (channel.gid.startsWith("10009")) {
                    builder.addQueryParameter("fast_refresh", "1")
                }
                FeedRouteSpec(
                    url = builder.build(),
                    referer = "$root/mygroups?gid=${channel.gid}",
                )
            }
        }
    }
}
