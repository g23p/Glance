package com.weibotest.app.feature.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.ArticleContentBlock
import com.weibotest.app.core.model.WeiboArticleDetail
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.ui.components.LocalTransitionBoundsRegistry
import com.weibotest.app.core.ui.components.WeiboAvatar
import com.weibotest.app.core.ui.components.WeiboNetworkImage
import com.weibotest.app.core.ui.components.imageBoundsKey

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleReaderScreen(
    articleId: String,
    repository: WeiboRepository,
    onBack: () -> Unit,
    pageUrl: String = "",
    onImageClick: (List<WeiboImage>, Int) -> Unit = { _, _ -> },
    onOpenExternal: (String) -> Unit = {},
) {
    var detail by remember { mutableStateOf<WeiboArticleDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fallbackUrl = remember(detail, pageUrl, articleId) {
        detail?.sourceUrl?.takeIf { it.startsWith("http") }
            ?: pageUrl.takeIf { it.startsWith("http") }
            ?: articleId.takeIf { it.isNotBlank() }?.let { "https://card.weibo.com/article/m/show/id/$it" }
            ?: ""
    }

    LaunchedEffect(articleId, pageUrl, reloadKey) {
        isLoading = true
        errorMsg = null
        runCatching { repository.getArticleDetail(articleId, pageUrl) }
            .onSuccess {
                detail = it
                isLoading = false
            }
            .onFailure {
                errorMsg = it.message ?: "头条文章加载失败"
                isLoading = false
            }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("头条文章") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (fallbackUrl.isNotBlank()) {
                        IconButton(onClick = { onOpenExternal(fallbackUrl) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "在浏览器中打开",
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            errorMsg != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { reloadKey++ }) {
                        Text("重试")
                    }
                    if (fallbackUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { onOpenExternal(fallbackUrl) }) {
                            Text("在浏览器中打开原文")
                        }
                    }
                }
            }

            detail != null -> {
                val article = detail!!
                val boundsRegistry = LocalTransitionBoundsRegistry.current
                val mergedBlocks = remember(article.blocks) {
                    buildList {
                        val pendingText = mutableListOf<String>()
                        fun flushText() {
                            if (pendingText.isNotEmpty()) {
                                add(ArticleContentBlock.Text(pendingText.joinToString("\n\n")))
                                pendingText.clear()
                            }
                        }
                        for (block in article.blocks) {
                            when (block) {
                                is ArticleContentBlock.Text -> {
                                    if (block.text.isNotBlank()) {
                                        pendingText += block.text
                                    }
                                }
                                is ArticleContentBlock.Image -> {
                                    flushText()
                                    add(block)
                                }
                            }
                        }
                        flushText()
                    }
                }
                val inlineImages = remember(mergedBlocks) {
                    mergedBlocks
                        .filterIsInstance<ArticleContentBlock.Image>()
                        .map { block ->
                            WeiboImage(
                                picId = "",
                                thumbUrl = block.url,
                                largeUrl = block.url,
                                width = 0,
                                height = 0,
                            )
                        }
                }
                val imageIndexByBlockIdx = remember(mergedBlocks) {
                    var imgCounter = 0
                    mergedBlocks.mapIndexedNotNull { idx, block ->
                        if (block is ArticleContentBlock.Image) idx to imgCounter++ else null
                    }.toMap()
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = padding.calculateTopPadding()),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 12.dp,
                        bottom = navBottom + 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (article.coverUrl.isNotBlank()) {
                        item(key = "cover") {
                            val coverImage = remember(article.coverUrl) {
                                WeiboImage(
                                    picId = "",
                                    thumbUrl = article.coverUrl,
                                    largeUrl = article.coverUrl,
                                    width = 0,
                                    height = 0,
                                )
                            }
                            val coverKey = remember(coverImage) { imageBoundsKey(coverImage) }
                            DisposableEffect(boundsRegistry, coverKey) {
                                onDispose {
                                    boundsRegistry?.unregisterImageBounds(coverKey)
                                }
                            }
                            WeiboNetworkImage(
                                url = article.coverUrl,
                                contentDescription = article.title,
                                memoryCacheKey = "img_${coverKey}_article",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .graphicsLayer {
                                        alpha = if (boundsRegistry?.hiddenImageKey == coverKey) 0f else 1f
                                    }
                                    .clip(RoundedCornerShape(18.dp))
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            boundsRegistry?.registerImageBounds(coverKey, coords.boundsInWindow())
                                        }
                                    }
                                    .clickable { onImageClick(listOf(coverImage), 0) },
                            )
                        }
                    }

                    item(key = "title") {
                        SelectionContainer {
                            Text(
                                text = article.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    item(key = "meta") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            article.author?.let { author ->
                                WeiboAvatar(user = author, sizeDp = 32)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = author.screenName,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            val meta = listOf(article.createdAt, article.readCount)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    itemsIndexed(mergedBlocks) { idx, block ->
                        when (block) {
                            is ArticleContentBlock.Text -> {
                                SelectionContainer {
                                    Text(
                                        text = block.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            is ArticleContentBlock.Image -> {
                                val imageIdx = imageIndexByBlockIdx[idx] ?: 0
                                val inlineImg = inlineImages.getOrNull(imageIdx)
                                val inlineKey = remember(inlineImg, block.url) {
                                    inlineImg?.let(::imageBoundsKey) ?: block.url
                                }
                                DisposableEffect(boundsRegistry, inlineKey) {
                                    onDispose {
                                        boundsRegistry?.unregisterImageBounds(inlineKey)
                                    }
                                }
                                WeiboNetworkImage(
                                    url = block.url,
                                    contentDescription = "文章插图",
                                    contentScale = ContentScale.FillWidth,
                                    memoryCacheKey = "img_${inlineKey}_article",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = if (boundsRegistry?.hiddenImageKey == inlineKey) 0f else 1f
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .onGloballyPositioned { coords ->
                                            if (coords.isAttached) {
                                                boundsRegistry?.registerImageBounds(inlineKey, coords.boundsInWindow())
                                            }
                                        }
                                        .clickable {
                                            if (inlineImages.isNotEmpty()) {
                                                onImageClick(inlineImages, imageIdx)
                                            }
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}
