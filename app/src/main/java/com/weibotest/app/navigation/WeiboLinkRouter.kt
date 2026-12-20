package com.weibotest.app.navigation

import com.weibotest.app.core.model.DtoMappers
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

sealed interface WeiboLinkTarget {
    data class Post(val idOrMblogid: String) : WeiboLinkTarget
    data class Article(val articleId: String, val pageUrl: String) : WeiboLinkTarget
}

object WeiboLinkRouter {
    private val postIdRegex = Regex("""^[A-Za-z0-9]{6,22}$""")
    private val uidRegex = Regex("""^\d{5,15}$""")

    private val weiboHosts = setOf(
        "weibo.com",
        "www.weibo.com",
        "m.weibo.com",
        "m.weibo.cn",
        "weibo.cn",
        "share.api.weibo.cn",
    )

    private val reservedProfileSubpaths = setOf(
        "profile",
        "info",
        "follow",
        "fans",
        "album",
        "home",
        "manage",
        "super_index",
        "friends",
        "photos",
        "videos",
    )

    private val excludedPrefixes = listOf(
        "/tv/",
        "/ttarticle/",
        "/u/",
        "/n/",
        "/p/",
    )

    fun isWeiboShortUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        val uri = parseUri(trimmed) ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        val path = uri.rawPath.orEmpty().trim('/')
        return host == "t.cn" && path.isNotEmpty()
    }

    fun resolveTarget(url: String): WeiboLinkTarget? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null

        val lower = trimmed.lowercase(Locale.US)
        if (lower.contains("card.weibo.com/article") ||
            lower.contains("weibo.com/ttarticle") ||
            lower.startsWith("sinaweibo://article")
        ) {
            val articleId = DtoMappers.extractArticleId(objectId = "", pageUrl = trimmed)
            return articleId?.takeIf { it.isNotBlank() }?.let {
                WeiboLinkTarget.Article(articleId = it, pageUrl = trimmed)
            }
        }

        val uri = parseUri(trimmed) ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        val query = parseQueryParams(uri.rawQuery)

        if (scheme == "sinaweibo" && host == "detail") {
            val candidate = query["mblogid"] ?: query["id"] ?: query["mid"]
            return candidate?.takeIf { postIdRegex.matches(it) }?.let { WeiboLinkTarget.Post(it) }
        }

        if ((scheme != "http" && scheme != "https") || host !in weiboHosts) {
            return null
        }

        val rawPath = uri.rawPath.orEmpty()
        val lowerPath = rawPath.lowercase(Locale.US)
        if (excludedPrefixes.any { lowerPath.startsWith(it) }) {
            return null
        }

        val segments = rawPath.split('/').filter { it.isNotBlank() }
        if (segments.size >= 2) {
            val first = segments[0].lowercase(Locale.US)
            val second = segments[1]
            if ((first == "detail" || first == "status" || first == "statuses") &&
                postIdRegex.matches(second)
            ) {
                return WeiboLinkTarget.Post(second)
            }
            if (uidRegex.matches(segments[0]) &&
                postIdRegex.matches(second) &&
                second.lowercase(Locale.US) !in reservedProfileSubpaths
            ) {
                return WeiboLinkTarget.Post(second)
            }
        }

        val queryPostId = query["weibo_id"] ?: query["mblogid"] ?: query["status_id"]
        if (queryPostId != null && postIdRegex.matches(queryPostId)) {
            return WeiboLinkTarget.Post(queryPostId)
        }

        return null
    }

    private fun parseUri(raw: String): URI? = runCatching { URI(raw) }.getOrNull()

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val rawKey = if (idx >= 0) pair.substring(0, idx) else pair
            val rawVal = if (idx >= 0) pair.substring(idx + 1) else ""
            val key = decodeQueryComponent(rawKey).lowercase(Locale.US)
            val value = decodeQueryComponent(rawVal).trim()
            if (key.isNotBlank() && value.isNotBlank()) {
                map[key] = value
            }
        }
        return map
    }

    private fun decodeQueryComponent(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)
}
