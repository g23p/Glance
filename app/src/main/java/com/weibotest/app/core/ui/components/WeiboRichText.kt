package com.weibotest.app.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import coil3.gif.repeatCount
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.weibotest.app.core.model.RichTextSegment

val LocalWeiboEmojiMap = staticCompositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
fun WeiboRichText(
    segments: List<RichTextSegment>,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    maxLines: Int = Int.MAX_VALUE,
    showExpandLongText: Boolean = false,
    onExpandLongText: (() -> Unit)? = null,
    onMentionClick: (String) -> Unit = {},
    onTopicClick: (String) -> Unit = {},
    onLinkClick: (String) -> Unit = {},
) {
    val showExpand = showExpandLongText && onExpandLongText != null

    // Fast path for plain-only text without links/mentions/topics
    if (segments.size == 1 && segments[0] is RichTextSegment.Plain) {
        val plainText = (segments[0] as RichTextSegment.Plain).text
        if (!showExpand) {
            if (plainText.isNotEmpty()) {
                Text(
                    text = plainText,
                    style = style,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = modifier,
                )
            }
            return
        }
    }

    val hasEmoji = remember(segments) { segments.any { it is RichTextSegment.Emoji } }
    val emojiMap = if (hasEmoji) LocalWeiboEmojiMap.current else emptyMap()
    val primaryColor = MaterialTheme.colorScheme.primary
    val linkStyles = remember(primaryColor) {
        TextLinkStyles(
            style = SpanStyle(
                color = primaryColor,
                fontWeight = FontWeight.Medium,
            ),
        )
    }

    val (annotated, inlineContent) = remember(segments, primaryColor, linkStyles, emojiMap) {
        val inlineMap = mutableMapOf<String, InlineTextContent>()
        val str = buildAnnotatedString {
            segments.forEach { segment ->
                when (segment) {
                    is RichTextSegment.Plain -> append(segment.text)
                    is RichTextSegment.Emoji -> {
                        val resolvedUrl = segment.url.ifBlank { emojiMap[segment.code].orEmpty() }
                        if (resolvedUrl.isNotBlank()) {
                            val inlineId = "emoji:${segment.code}"
                            appendInlineContent(id = inlineId, alternateText = segment.code)
                            inlineMap.putIfAbsent(
                                inlineId,
                                InlineTextContent(
                                    Placeholder(
                                        width = 1.25.em,
                                        height = 1.25.em,
                                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                                    ),
                                ) {
                                    val context = LocalContext.current
                                    val emojiRequest = remember(resolvedUrl, segment.code, context) {
                                        ImageRequest.Builder(context)
                                            .data(resolvedUrl)
                                            .size(64, 64)
                                            .crossfade(false)
                                            .repeatCount(0)
                                            .memoryCacheKey("emoji_${segment.code}")
                                            .placeholderMemoryCacheKey("emoji_${segment.code}")
                                            .diskCacheKey(stableSinaDiskCacheKey(resolvedUrl))
                                            .build()
                                    }
                                    AsyncImage(
                                        model = emojiRequest,
                                        contentDescription = segment.code,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                },
                            )
                        } else {
                            append(segment.code)
                        }
                    }

                    is RichTextSegment.Mention -> {
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "mention:${segment.screenName}",
                                styles = linkStyles,
                                linkInteractionListener = { onMentionClick(segment.screenName) },
                            ),
                        ) {
                            append("@${segment.screenName}")
                        }
                    }

                    is RichTextSegment.Topic -> {
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "topic:${segment.tag}",
                                styles = linkStyles,
                                linkInteractionListener = { onTopicClick(segment.tag) },
                            ),
                        ) {
                            append("#${segment.tag}#")
                        }
                    }

                    is RichTextSegment.Link -> {
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "link:${segment.url}",
                                styles = linkStyles,
                                linkInteractionListener = { onLinkClick(segment.url) },
                            ),
                        ) {
                            append(segment.label)
                        }
                    }
                }
            }
        }
        str to inlineMap
    }

    if (!showExpand) {
        if (annotated.isNotEmpty()) {
            Text(
                text = annotated,
                inlineContent = inlineContent,
                style = style,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier,
            )
        }
    } else {
        Column(modifier = modifier) {
            if (annotated.isNotEmpty()) {
                Text(
                    text = annotated,
                    inlineContent = inlineContent,
                    style = style,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "展开全文",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clickable(onClick = onExpandLongText!!),
            )
        }
    }
}
