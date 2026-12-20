package com.weibotest.app.core.model

import androidx.compose.runtime.Immutable
import com.weibotest.app.navigation.WeiboLinkRouter
import kotlinx.serialization.Serializable
import java.util.Locale

@Immutable
@Serializable
sealed interface RichTextSegment {
    @Immutable @Serializable data class Plain(val text: String) : RichTextSegment
    @Immutable @Serializable data class Mention(val screenName: String) : RichTextSegment
    @Immutable @Serializable data class Topic(val tag: String) : RichTextSegment
    @Immutable @Serializable data class Link(val label: String, val url: String) : RichTextSegment
    @Immutable @Serializable data class Emoji(val code: String, val url: String = "") : RichTextSegment
}

/**
 * Clean-room parser turning Weibo's HTML-annotated `text` (or fallback `textRaw`)
 * into structured segments for clickable Jetpack Compose AnnotatedString rendering.
 */
object RichTextParser {
    private val anchorRegex = Regex(
        pattern = """<a\b([^>]*)>(.*?)</a>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val imgTagRegex = Regex(
        pattern = """<img\b([^>]*)>""",
        options = setOf(RegexOption.IGNORE_CASE),
    )
    private val altAttrRegex = Regex("""\balt\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val srcAttrRegex = Regex("""\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val brRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val anyTagRegex = Regex("""<[^>]+>""")
    private val hrefRegex = Regex("""href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val inlineTokenRegex = Regex("""(@[\p{L}\p{N}_\-]+|#[^#\n]{1,60}#|https?://[^\s<>"]+|\[[^\[\]\n]{1,16}\])""")
    private val expandSuffixRegex = Regex("""(\.\.\.|…)?\s*展开\s*$""")

    fun parse(
        htmlText: String,
        rawText: String = "",
        urlStruct: List<UrlStructDto> = emptyList(),
        omitVideoLinks: Boolean = false,
    ): List<RichTextSegment> {
        val source = htmlText.ifBlank { rawText }
        if (source.isBlank()) return emptyList()

        val inlinePhotoStructs = urlStruct.filter { it.picIds.isNotEmpty() || it.picInfos.isNotEmpty() }
        val inlineVideoStructs = if (omitVideoLinks) {
            urlStruct.filter(::isVideoUrlStruct)
        } else {
            emptyList()
        }
        val omittedShortUrls = buildSet {
            for (item in inlinePhotoStructs) {
                if (item.shortUrl.isNotBlank()) add(item.shortUrl)
            }
            for (item in inlineVideoStructs) {
                if (item.shortUrl.isNotBlank()) add(item.shortUrl)
            }
        }
        val hasInlinePhotoStruct = inlinePhotoStructs.isNotEmpty()
        val urlTitleMap = urlStruct
            .filter {
                it.shortUrl.isNotBlank() &&
                    (it.longUrl.isNotBlank() || it.oriUrl.isNotBlank() || it.urlTitle.isNotBlank())
            }
            .associateBy { it.shortUrl }

        // Fast path when there are no HTML tags
        if (!source.contains('<')) {
            val plainSegs = tokenizePlain(
                text = decodeEntities(source),
                urlTitleMap = urlTitleMap,
                omittedShortUrls = omittedShortUrls,
                omitVideoLinks = omitVideoLinks,
            )
            return if (omittedShortUrls.isNotEmpty() || omitVideoLinks) {
                trimTrailingWhitespaceAfterOmission(mergeAdjacentPlain(plainSegs))
            } else {
                plainSegs
            }
        }

        // Normalize <br> and emoji <img alt="[微笑]" src="//face.t.sinajs.cn/...">
        val inlineEmojiUrls = mutableMapOf<String, String>()
        var normalized = brRegex.replace(source, "\n")
        normalized = imgTagRegex.replace(normalized) { match ->
            val attrs = match.groupValues[1]
            val alt = altAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.let(::decodeEntities).orEmpty()
            val src = srcAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.let(::decodeEntities).orEmpty()
            if (alt.isNotBlank() && src.isNotBlank()) {
                val resolved = resolveHref(src)
                inlineEmojiUrls[alt] = if (resolved.startsWith("http://", ignoreCase = true)) {
                    "https://${resolved.substring(7)}"
                } else {
                    resolved
                }
            }
            alt
        }

        val segments = mutableListOf<RichTextSegment>()
        var cursor = 0
        var omittedInlineMedia = false

        for (match in anchorRegex.findAll(normalized)) {
            if (match.range.first > cursor) {
                val before = stripTagsAndDecode(normalized.substring(cursor, match.range.first))
                if (before.isNotEmpty()) {
                    segments += tokenizePlain(before, inlineEmojiUrls, urlTitleMap, omittedShortUrls, omitVideoLinks)
                }
            }

            val attrs = match.groupValues[1]
            val rawInner = match.groupValues[2]
            val innerText = stripTagsAndDecode(rawInner).trim()
            val href = hrefRegex.find(attrs)?.groupValues?.getOrNull(1)?.let(::decodeEntities).orEmpty()
            val mapped = urlTitleMap[href] ?: urlTitleMap[innerText]
            val resolvedUrl = if (mapped != null) {
                resolveUrlStructTarget(mapped, href)
            } else {
                resolveHref(href)
            }
            val label = mapped?.urlTitle?.takeIf { it.isNotBlank() }
                ?: innerText.ifBlank { "网页链接" }

            val isInlinePhotoLink = innerText == "查看图片" && (
                attrs.contains("data-pid", ignoreCase = true) ||
                    hasInlinePhotoStruct ||
                    href.contains("sinaimg.cn", ignoreCase = true)
                )
            val isInlineVideoLink = omitVideoLinks && (
                isWeiboVideoLabel(innerText) ||
                    isWeiboVideoLabel(label) ||
                    rawInner.contains("timeline_card_small_video", ignoreCase = true) ||
                    (mapped != null && isVideoUrlStruct(mapped)) ||
                    isWeiboVideoUrl(href) ||
                    isWeiboVideoUrl(resolvedUrl)
                )

            when {
                isInlinePhotoLink || isInlineVideoLink -> {
                    // Omit redundant inline media anchor when the post already renders a dedicated card
                    omittedInlineMedia = true
                }
                innerText == "展开" || innerText == "全文" -> {
                    // Omit redundant inline expand marker; UI renders dedicated expand affordance
                }
                innerText.startsWith("@") && innerText.length > 1 -> {
                    segments += RichTextSegment.Mention(innerText.removePrefix("@"))
                }
                innerText.startsWith("#") && innerText.endsWith("#") && innerText.length > 2 -> {
                    segments += RichTextSegment.Topic(innerText.removeSurrounding("#"))
                }
                innerText.isNotBlank() -> {
                    segments += RichTextSegment.Link(label = label, url = resolvedUrl)
                }
            }
            cursor = match.range.last + 1
        }

        if (cursor < normalized.length) {
            val tail = stripTagsAndDecode(normalized.substring(cursor))
            if (tail.isNotEmpty()) {
                segments += tokenizePlain(tail, inlineEmojiUrls, urlTitleMap, omittedShortUrls, omitVideoLinks)
            }
        }

        val merged = mergeAdjacentPlain(trimTrailingExpand(segments))
        return if (omittedInlineMedia || omittedShortUrls.isNotEmpty()) {
            trimTrailingWhitespaceAfterOmission(merged)
        } else {
            merged
        }
    }

    fun stripToPlainText(htmlText: String, rawText: String = ""): String {
        val parsed = parse(htmlText, rawText)
        return buildString {
            for (seg in parsed) {
                when (seg) {
                    is RichTextSegment.Plain -> append(seg.text)
                    is RichTextSegment.Mention -> append("@${seg.screenName}")
                    is RichTextSegment.Topic -> append("#${seg.tag}#")
                    is RichTextSegment.Link -> append(seg.label)
                    is RichTextSegment.Emoji -> append(seg.code)
                }
            }
        }.trim()
    }

    private fun tokenizePlain(
        text: String,
        emojiUrls: Map<String, String> = emptyMap(),
        urlTitleMap: Map<String, UrlStructDto> = emptyMap(),
        omittedShortUrls: Set<String> = emptySet(),
        omitVideoLinks: Boolean = false,
    ): List<RichTextSegment> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<RichTextSegment>()
        var cursor = 0
        for (match in inlineTokenRegex.findAll(text)) {
            if (match.range.first > cursor) {
                result += RichTextSegment.Plain(text.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("@") && token.length > 1 -> {
                    result += RichTextSegment.Mention(token.removePrefix("@"))
                }
                token.startsWith("#") && token.endsWith("#") && token.length > 2 -> {
                    result += RichTextSegment.Topic(token.removeSurrounding("#"))
                }
                token.startsWith("http://", ignoreCase = true) ||
                    token.startsWith("https://", ignoreCase = true) -> {
                    val mapped = urlTitleMap[token]
                    val resolvedUrl = if (mapped != null) {
                        resolveUrlStructTarget(mapped, token)
                    } else {
                        token
                    }
                    val label = mapped?.urlTitle?.takeIf { it.isNotBlank() } ?: "网页链接"
                    if (token !in omittedShortUrls && !(omitVideoLinks && isWeiboVideoUrl(resolvedUrl))) {
                        result += RichTextSegment.Link(label = label, url = resolvedUrl)
                    }
                }
                token.startsWith("[") && token.endsWith("]") -> {
                    result += RichTextSegment.Emoji(token, emojiUrls[token].orEmpty())
                }
                else -> result += RichTextSegment.Plain(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            result += RichTextSegment.Plain(text.substring(cursor))
        }
        return result
    }

    private fun isWeiboVideoLabel(label: String): Boolean {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return false
        return trimmed == "微博视频" ||
            trimmed == "秒拍视频" ||
            trimmed.endsWith("的微博视频") ||
            trimmed.endsWith("的秒拍视频") ||
            trimmed.endsWith("的小视频")
    }

    private fun isWeiboVideoUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase(Locale.US)
        return lower.contains("video.weibo.com/show") ||
            lower.contains("weibo.com/tv/show/") ||
            lower.contains("weibo.com/tv/v/") ||
            lower.contains("miaopai.com/show/") ||
            lower.contains("fid=1034:") ||
            lower.contains("sinaweibo://multimedia")
    }

    private fun isVideoUrlStruct(dto: UrlStructDto): Boolean {
        return isWeiboVideoLabel(dto.urlTitle) ||
            dto.urlTypePic.contains("timeline_card_small_video", ignoreCase = true) ||
            isWeiboVideoUrl(dto.longUrl) ||
            isWeiboVideoUrl(dto.oriUrl)
    }

    private fun trimTrailingWhitespaceAfterOmission(segments: List<RichTextSegment>): List<RichTextSegment> {
        if (segments.isEmpty()) return segments
        val last = segments.last()
        if (last is RichTextSegment.Plain) {
            val trimmed = last.text.trimEnd()
            return if (trimmed.isEmpty()) {
                segments.dropLast(1)
            } else if (trimmed.length != last.text.length) {
                segments.dropLast(1) + RichTextSegment.Plain(trimmed)
            } else {
                segments
            }
        }
        return segments
    }

    private fun trimTrailingExpand(segments: List<RichTextSegment>): List<RichTextSegment> {
        if (segments.isEmpty()) return segments
        val last = segments.last()
        if (last is RichTextSegment.Plain && expandSuffixRegex.containsMatchIn(last.text)) {
            val cleaned = expandSuffixRegex.replace(last.text, "…").trimEnd()
            return if (cleaned.isEmpty() || cleaned == "…") {
                segments.dropLast(1)
            } else {
                segments.dropLast(1) + RichTextSegment.Plain(cleaned)
            }
        }
        return segments
    }

    private fun mergeAdjacentPlain(segments: List<RichTextSegment>): List<RichTextSegment> {
        val merged = mutableListOf<RichTextSegment>()
        for (seg in segments) {
            val prev = merged.lastOrNull()
            if (prev is RichTextSegment.Plain && seg is RichTextSegment.Plain) {
                merged[merged.lastIndex] = RichTextSegment.Plain(prev.text + seg.text)
            } else {
                merged += seg
            }
        }
        return merged
    }

    private fun resolveUrlStructTarget(dto: UrlStructDto, fallbackHref: String): String {
        val longUrl = dto.longUrl.trim()
        val oriUrl = dto.oriUrl.trim()
        return when {
            longUrl.isNotBlank() && !WeiboLinkRouter.isWeiboShortUrl(longUrl) -> longUrl
            oriUrl.isNotBlank() && (
                WeiboLinkRouter.resolveTarget(oriUrl) != null ||
                    oriUrl.startsWith("http://", ignoreCase = true) ||
                    oriUrl.startsWith("https://", ignoreCase = true)
                ) -> oriUrl
            longUrl.isNotBlank() -> longUrl
            else -> resolveHref(fallbackHref)
        }
    }

    private fun resolveHref(href: String): String {
        if (href.isBlank()) return ""
        if (href.startsWith("//")) return "https:$href"
        if (href.startsWith("/")) return "https://weibo.com$href"
        return href
    }

    private fun stripTagsAndDecode(raw: String): String {
        val noTags = anyTagRegex.replace(raw, "")
        return decodeEntities(noTags)
    }

    fun decodeEntities(input: String): String {
        if (!input.contains('&')) return input
        return input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&#x27;", "'")
            .replace("&#x2F;", "/")
            .let { str ->
                // Decode numeric decimal entities like &#12345;
                Regex("""&#(\d+);""").replace(str) { m ->
                    val code = m.groupValues[1].toIntOrNull()
                    if (code != null && code in 32..0x10FFFF) {
                        String(Character.toChars(code))
                    } else {
                        m.value
                    }
                }
            }
            .let { str ->
                Regex("""&#x([0-9a-fA-F]+);""").replace(str) { m ->
                    val code = m.groupValues[1].toIntOrNull(16)
                    if (code != null && code in 32..0x10FFFF) {
                        String(Character.toChars(code))
                    } else {
                        m.value
                    }
                }
            }
    }

    fun formatCompactCount(count: Int): String {
        return when {
            count <= 0 -> ""
            count >= 100_000_000 -> String.format(Locale.US, "%.1f亿", count / 100_000_000.0)
            count >= 10_000 -> String.format(Locale.US, "%.1f万", count / 10_000.0)
            else -> count.toString()
        }
    }
}
