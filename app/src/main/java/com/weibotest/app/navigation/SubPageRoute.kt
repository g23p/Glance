package com.weibotest.app.navigation

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.navigation.NavHostController
import com.weibotest.app.AppContainer
import com.weibotest.app.core.data.ThemeMode
import com.weibotest.app.core.model.DtoMappers
import com.weibotest.app.core.model.WeiboArticleCard
import com.weibotest.app.core.model.WeiboComment
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.model.WeiboVideo
import com.weibotest.app.core.ui.components.TransitionBoundsRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal data class ImageViewerState(
    val images: List<WeiboImage>,
    val initialIndex: Int,
    val boundsScope: String = "",
)

class AppNavigationActions(
    private val context: Context,
    private val navController: NavHostController,
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val boundsRegistry: TransitionBoundsRegistry? = null,
    private val toolbarColorProvider: () -> Int = { 0xFFFEF7FF.toInt() },
    private val isDarkProvider: () -> Boolean = { false },
    private val onStartAvatarEnterFlight: (sourceKey: String, user: WeiboUser) -> Unit = { _, _ -> },
    private val onOpenVideo: (WeiboPost, WeiboVideo) -> Unit,
) {
    private var resolvingShortUrl = false

    private tailrec fun Context.findHostActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findHostActivity()
        else -> null
    }

    private fun captureBackdropForCurrentEntry(awaitSharedKey: String? = null) {
        val entryId = navController.currentBackStackEntry?.id ?: return
        val animatorsEnabled = ValueAnimator.areAnimatorsEnabled()
        val effectiveAwaitSharedKey = awaitSharedKey?.takeIf { it.isNotBlank() && animatorsEnabled }
        boundsRegistry?.requestBackdropCapture(
            entryId = entryId,
            awaitSharedKey = effectiveAwaitSharedKey,
        )
        if (!animatorsEnabled) {
            val window = context.findHostActivity()?.window ?: return
            val decorView = window.decorView
            val w = decorView.width
            val h = decorView.height
            if (w <= 0 || h <= 0) return
            val isDark = isDarkProvider()
            runCatching {
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                PixelCopy.request(
                    window,
                    bitmap,
                    { result ->
                        if (result == PixelCopy.SUCCESS) {
                            boundsRegistry?.saveBackdropSnapshot(
                                entryId = entryId,
                                bitmap = bitmap.asImageBitmap(),
                                size = IntSize(w, h),
                                isDark = isDark,
                            )
                        } else {
                            bitmap.recycle()
                        }
                    },
                    Handler(Looper.getMainLooper()),
                )
            }
        }
    }

    fun openPost(post: WeiboPost) {
        container.putCachedPost(post)
        boundsRegistry?.activeSharedAvatarKey = null
        val sharedKey = boundsRegistry?.activeSharedPostKey
            ?.takeIf { it.isNotBlank() && it.endsWith("_${post.id}") }
            .orEmpty()
        captureBackdropForCurrentEntry(awaitSharedKey = sharedKey)
        navController.navigate(RouteDetail(postId = post.id, sharedKey = sharedKey))
    }

    private fun openPostById(idOrMblogid: String) {
        if (idOrMblogid.isBlank()) return
        boundsRegistry?.activeSharedPostKey = null
        boundsRegistry?.activeSharedArticleKey = null
        boundsRegistry?.activeSharedCommentKey = null
        boundsRegistry?.activeSharedAvatarKey = null
        captureBackdropForCurrentEntry()
        navController.navigate(RouteDetail(postId = idOrMblogid, sharedKey = ""))
    }

    fun openSubComments(rootComment: WeiboComment, postAuthorUid: String, sharedKey: String) {
        if (rootComment.id.isBlank()) return
        container.putCachedComment(rootComment)
        boundsRegistry?.activeSharedPostKey = null
        boundsRegistry?.activeSharedArticleKey = null
        boundsRegistry?.activeSharedAvatarKey = null
        boundsRegistry?.activeSharedCommentKey = sharedKey.takeIf { it.isNotBlank() }
        captureBackdropForCurrentEntry(awaitSharedKey = sharedKey)
        navController.navigate(
            RouteSubComments(
                rootCommentId = rootComment.id,
                postAuthorUid = postAuthorUid,
                sharedKey = sharedKey,
            ),
        )
    }

    fun openAuthor(user: WeiboUser) {
        if (user.id.isBlank() && user.screenName.isBlank()) return
        container.putCachedUser(user)
        val sharedAvatarKey = boundsRegistry?.activeSharedAvatarKey
            ?.takeIf { it.isNotBlank() && user.id.isNotBlank() && it.endsWith("_${user.id}") }
            .orEmpty()
        if (sharedAvatarKey.isBlank()) {
            boundsRegistry?.activeSharedAvatarKey = null
        } else {
            onStartAvatarEnterFlight(sharedAvatarKey, user)
        }
        captureBackdropForCurrentEntry()
        navController.navigate(
            RouteProfile(
                uid = user.id,
                screenName = user.screenName,
                sharedAvatarKey = sharedAvatarKey,
            ),
        )
    }

    fun openMention(name: String) {
        if (name.isBlank()) return
        boundsRegistry?.activeSharedAvatarKey = null
        captureBackdropForCurrentEntry()
        navController.navigate(RouteProfile(uid = "", screenName = name))
    }

    fun openTopic(topic: String) {
        val normalized = topic.trim()
        if (normalized.isBlank()) return
        boundsRegistry?.activeSharedAvatarKey = null
        captureBackdropForCurrentEntry()
        navController.navigate(RouteTopicSearch(query = "#$normalized#"))
    }

    fun openArticle(article: WeiboArticleCard) {
        if (article.articleId.isBlank()) return
        boundsRegistry?.activeSharedAvatarKey = null
        val sharedKey = boundsRegistry?.activeSharedArticleKey.orEmpty()
        captureBackdropForCurrentEntry(awaitSharedKey = sharedKey)
        navController.navigate(
            RouteArticle(
                articleId = article.articleId,
                pageUrl = article.pageUrl,
                sharedKey = sharedKey,
            ),
        )
    }

    fun openVideo(post: WeiboPost, video: WeiboVideo) {
        onOpenVideo(post, video)
    }

    fun openFriends(uid: String, fans: Boolean) {
        if (uid.isBlank()) return
        boundsRegistry?.activeSharedAvatarKey = null
        captureBackdropForCurrentEntry()
        navController.navigate(RouteFriendsList(uid = uid, fans = fans))
    }

    fun openEditHistory(post: WeiboPost) {
        if (post.id.isBlank()) return
        boundsRegistry?.activeSharedPostKey = null
        boundsRegistry?.activeSharedArticleKey = null
        boundsRegistry?.activeSharedCommentKey = null
        boundsRegistry?.activeSharedAvatarKey = null
        captureBackdropForCurrentEntry()
        navController.navigate(RouteEditHistory(postId = post.id, editCount = post.editCount))
    }

    fun openLogin() {
        navController.navigate(RouteWebViewLogin) {
            launchSingleTop = true
        }
    }

    fun openLink(url: String) {
        if (WeiboLinkRouter.resolveTarget(url) != null) {
            routeResolvedLink(url)
            return
        }
        if (WeiboLinkRouter.isWeiboShortUrl(url)) {
            if (resolvingShortUrl) return
            resolvingShortUrl = true
            scope.launch {
                try {
                    val resolved = runCatching { container.repository.resolveShortUrl(url) }
                        .getOrDefault(url)
                    routeResolvedLink(resolved)
                } finally {
                    resolvingShortUrl = false
                }
            }
            return
        }
        openExternalUrl(url)
    }

    private fun routeResolvedLink(url: String) {
        when (val target = WeiboLinkRouter.resolveTarget(url)) {
            is WeiboLinkTarget.Post -> openPostById(target.idOrMblogid)
            is WeiboLinkTarget.Article -> {
                boundsRegistry?.activeSharedPostKey = null
                boundsRegistry?.activeSharedArticleKey = null
                boundsRegistry?.activeSharedCommentKey = null
                boundsRegistry?.activeSharedAvatarKey = null
                captureBackdropForCurrentEntry()
                navController.navigate(
                    RouteArticle(
                        articleId = target.articleId,
                        pageUrl = target.pageUrl,
                        sharedKey = "",
                    ),
                )
            }
            null -> openExternalUrl(url)
        }
    }

    fun openExternalUrl(url: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val uri = Uri.parse(url)
        val customTabsIntent = buildCustomTabsIntent(
            toolbarColorArgb = toolbarColorProvider(),
            isDark = isDarkProvider(),
        )
        if (context !is Activity) {
            customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            customTabsIntent.launchUrl(context, uri)
        }.onFailure {
            runCatching {
                val viewIntent = Intent(Intent.ACTION_VIEW, uri)
                if (context !is Activity) {
                    viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewIntent)
            }
        }
    }
}

internal fun buildCustomTabsIntent(
    toolbarColorArgb: Int,
    isDark: Boolean,
): CustomTabsIntent {
    val colorSchemeParams = CustomTabColorSchemeParams.Builder()
        .setToolbarColor(toolbarColorArgb)
        .build()
    return CustomTabsIntent.Builder()
        .setColorScheme(
            if (isDark) CustomTabsIntent.COLOR_SCHEME_DARK else CustomTabsIntent.COLOR_SCHEME_LIGHT,
        )
        .setDefaultColorSchemeParams(colorSchemeParams)
        .setShowTitle(true)
        .setUrlBarHidingEnabled(true)
        .setShareState(CustomTabsIntent.SHARE_STATE_ON)
        .build()
}

fun resolveUseDark(mode: ThemeMode, systemDark: Boolean): Boolean {
    return when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

fun ComponentActivity.isSystemNightMode(): Boolean {
    return (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

fun ComponentActivity.applyWeiboSystemBars(useDark: Boolean) {
    val barStyle = if (useDark) {
        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
    } else {
        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
    }
    enableEdgeToEdge(
        statusBarStyle = barStyle,
        navigationBarStyle = barStyle,
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
    }
}

fun ComponentActivity.applyInitialWindowChrome(useDark: Boolean) {
    val bgColor = if (useDark) 0xFF1E2025.toInt() else 0xFFFEF7FF.toInt()
    window.setBackgroundDrawable(ColorDrawable(bgColor))
    applyWeiboSystemBars(useDark)
    requestHighestRefreshRate()
}

private fun ComponentActivity.requestHighestRefreshRate() {
    runCatching {
        val currentDisplay = display ?: return
        val currentMode = currentDisplay.mode ?: return
        val bestMode = currentDisplay.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate }
            ?: return
        if (bestMode.modeId != currentMode.modeId && bestMode.refreshRate > currentMode.refreshRate) {
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = bestMode.modeId
            }
        }
    }
}
