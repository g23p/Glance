package com.weibotest.app.navigation

import android.graphics.Rect as AndroidRect
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.weibotest.app.AppContainer
import com.weibotest.app.WeiboApplication
import com.weibotest.app.core.data.SessionState
import com.weibotest.app.core.data.ThemeConfig
import com.weibotest.app.core.data.ThemeMode
import com.weibotest.app.core.data.VideoOpenMode
import com.weibotest.app.core.model.WeiboImage
import com.weibotest.app.core.ui.components.ActiveVideoSession
import com.weibotest.app.core.ui.components.AvatarHeroFlight
import com.weibotest.app.core.ui.components.AvatarHeroFlightOverlay
import com.weibotest.app.core.ui.components.BackdropCaptureHost
import com.weibotest.app.core.ui.components.ContainerTransformPredictiveBackHost
import com.weibotest.app.core.ui.components.FloatingVideoPlayerOverlay
import com.weibotest.app.core.ui.components.FullscreenImageViewer
import com.weibotest.app.core.ui.components.LocalNavAnimatedVisibilityScope
import com.weibotest.app.core.ui.components.LocalNavEntryId
import com.weibotest.app.core.ui.components.LocalSharedTransitionScope
import com.weibotest.app.core.ui.components.LocalTransitionBoundsRegistry
import com.weibotest.app.core.ui.components.SHARED_AXIS_Z_ENTER_DURATION_MS
import com.weibotest.app.core.ui.components.SHARED_AXIS_Z_ENTER_FADE_MS
import com.weibotest.app.core.ui.components.SHARED_AXIS_Z_ENTER_INITIAL_SCALE
import com.weibotest.app.core.ui.components.SHARED_AXIS_Z_POP_DURATION_MS
import com.weibotest.app.core.ui.components.SHARED_AXIS_Z_POP_EXIT_TARGET_SCALE
import com.weibotest.app.core.ui.components.SHARED_AXIS_Z_POP_FADE_MS
import com.weibotest.app.core.ui.components.SHARED_AXIS_Z_UNDERLYING_ALPHA
import com.weibotest.app.core.ui.components.SHARED_AXIS_Z_UNDERLYING_SCALE
import com.weibotest.app.core.ui.components.computeProfileHeaderAvatarRect
import com.weibotest.app.core.ui.components.imageBoundsKey
import com.weibotest.app.core.ui.components.profileTargetAvatarBoundsKey
import com.weibotest.app.core.ui.components.rememberFeedChromeScrollController
import com.weibotest.app.core.ui.components.resolveCachedAvatarBitmap
import com.weibotest.app.core.ui.components.scopedImageBoundsKey
import com.weibotest.app.feature.auth.WebViewLoginScreen
import com.weibotest.app.feature.auth.WelcomeLoginScreen
import com.weibotest.app.feature.detail.ArticleReaderScreen
import com.weibotest.app.feature.detail.DetailScreen
import com.weibotest.app.feature.detail.DetailViewModel
import com.weibotest.app.feature.detail.EditHistoryScreen
import com.weibotest.app.feature.detail.EditHistoryViewModel
import com.weibotest.app.feature.detail.SubCommentsScreen
import com.weibotest.app.feature.detail.SubCommentsViewModel
import com.weibotest.app.feature.feed.FeedScreen
import com.weibotest.app.feature.feed.FeedViewModel
import com.weibotest.app.feature.profile.FriendsListScreen
import com.weibotest.app.feature.profile.FriendsListViewModel
import com.weibotest.app.feature.profile.ProfileScreen
import com.weibotest.app.feature.profile.ProfileViewModel
import com.weibotest.app.feature.search.SearchScreen
import com.weibotest.app.feature.search.SearchViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object RouteWelcome
@Serializable data object RouteFeed
@Serializable data object RouteDiscover
@Serializable data object RouteMe
@Serializable data class RouteDetail(
    val postId: String,
    val sharedKey: String = "",
)
@Serializable data class RouteEditHistory(
    val postId: String,
    val editCount: Int = 0,
)
@Serializable data class RouteSubComments(
    val rootCommentId: String,
    val postAuthorUid: String,
    val sharedKey: String = "",
)
@Serializable data class RouteProfile(
    val uid: String,
    val screenName: String,
    val sharedAvatarKey: String = "",
)
@Serializable data class RouteFriendsList(val uid: String, val fans: Boolean)
@Serializable data class RouteTopicSearch(val query: String)
@Serializable data class RouteArticle(
    val articleId: String,
    val pageUrl: String = "",
    val sharedKey: String = "",
)
@Serializable data object RouteWebViewLogin

enum class HomeTabAction {
    SCROLL_TO_TOP,
    SCROLL_TO_TOP_AND_REFRESH,
}

private val EmphasizedDecelerate = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
private fun rememberPreviousEntryId(
    entryId: String,
    isTopEntry: Boolean,
    navController: NavHostController,
): String? {
    var previousEntryId by remember(entryId) {
        mutableStateOf(
            navController.previousBackStackEntry?.id?.takeIf { it != entryId },
        )
    }
    LaunchedEffect(isTopEntry, entryId) {
        if (isTopEntry && previousEntryId == null) {
            previousEntryId = navController.previousBackStackEntry?.id
                ?.takeIf { it != entryId }
        }
    }
    return previousEntryId
}

@Composable
fun AppRoot(
    container: AppContainer,
    themeConfig: ThemeConfig,
    isInPipMode: Boolean,
    pipTogglePlayEvents: SharedFlow<Unit>,
    onFullscreenVideoChanged: (Boolean) -> Unit,
    onPipStateChanged: (
        shouldAutoEnter: Boolean,
        sourceRectHint: AndroidRect?,
        aspectW: Int,
        aspectH: Int,
        isPlaying: Boolean,
    ) -> Unit,
) {
    val sessionState by container.sessionManager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    when (sessionState) {
        SessionState.Loading -> {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        else -> {
            val isLoggedInOrDemo = sessionState is SessionState.LoggedIn || sessionState is SessionState.DemoMode
            val startDestination: Any = if (isLoggedInOrDemo) RouteFeed else RouteWelcome

            MainNavHost(
                container = container,
                themeConfig = themeConfig,
                sessionState = sessionState,
                startDestination = startDestination,
                isInPipMode = isInPipMode,
                pipTogglePlayEvents = pipTogglePlayEvents,
                onThemeModeChange = { mode ->
                    scope.launch { container.themePreferences.setThemeMode(mode) }
                },
                onDynamicColorChange = { enabled ->
                    scope.launch { container.themePreferences.setDynamicColorEnabled(enabled) }
                },
                onVideoOpenModeChange = { mode ->
                    scope.launch { container.themePreferences.setVideoOpenMode(mode) }
                },
                onDiskCacheLimitChange = { limitMb ->
                    container.themePreferences.setDiskCacheLimitMb(limitMb)
                    (container.appContext as? WeiboApplication)?.applyDiskCacheLimitMb(limitMb)
                },
                onMeasureCacheBytes = {
                    (container.appContext as? WeiboApplication)?.measureImageCacheBytes() ?: 0L
                },
                onClearCache = {
                    (container.appContext as? WeiboApplication)?.clearImageCache()
                },
                onMiniPlayerPositionChanged = { xFrac, yFrac ->
                    scope.launch { container.themePreferences.setMiniPlayerPosition(xFrac, yFrac) }
                },
                onFullscreenVideoChanged = onFullscreenVideoChanged,
                onPipStateChanged = onPipStateChanged,
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MainNavHost(
    container: AppContainer,
    themeConfig: ThemeConfig,
    sessionState: SessionState,
    startDestination: Any,
    isInPipMode: Boolean,
    pipTogglePlayEvents: SharedFlow<Unit>,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onVideoOpenModeChange: (VideoOpenMode) -> Unit,
    onDiskCacheLimitChange: suspend (Int) -> Unit,
    onMeasureCacheBytes: suspend () -> Long,
    onClearCache: suspend () -> Unit,
    onMiniPlayerPositionChanged: (Float, Float) -> Unit,
    onFullscreenVideoChanged: (Boolean) -> Unit,
    onPipStateChanged: (
        shouldAutoEnter: Boolean,
        sourceRectHint: AndroidRect?,
        aspectW: Int,
        aspectH: Int,
        isPlaying: Boolean,
    ) -> Unit,
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val boundsRegistry = LocalTransitionBoundsRegistry.current
    val isDark = resolveUseDark(themeConfig.mode, isSystemInDarkTheme())

    DisposableEffect(boundsRegistry) {
        onDispose {
            boundsRegistry?.clearAllBackdrops()
            boundsRegistry?.clearAllAvatarBounds()
            boundsRegistry?.clearExitHandOff()
        }
    }

    var imageViewerState by remember { mutableStateOf<ImageViewerState?>(null) }
    val openImageViewer: (List<WeiboImage>, Int) -> Unit = { imgs, idx ->
        imageViewerState = ImageViewerState(
            images = imgs,
            initialIndex = idx,
            boundsScope = boundsRegistry?.consumeActiveImageBoundsScope().orEmpty(),
        )
    }
    var activeVideoSession by remember { mutableStateOf<ActiveVideoSession?>(null) }
    var videoSessionCounter by remember { mutableLongStateOf(0L) }
    var rootOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableFloatStateOf(0f) }
    var activeAvatarFlight by remember { mutableStateOf<AvatarHeroFlight?>(null) }
    var avatarFlightCounter by remember { mutableLongStateOf(0L) }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val computeTargetAvatarRect = {
        val statusBarTopPx = with(density) { statusBarHeight.toPx() }
        val topAppBarHeightPx = with(density) { 64.dp.toPx() }
        val horizontalPaddingPx = with(density) { 20.dp.toPx() }
        val topPaddingPx = with(density) { 12.dp.toPx() }
        val avatarSizePx = with(density) { 72.dp.toPx() }
        computeProfileHeaderAvatarRect(
            rootWidthPx = rootWidthPx,
            statusBarTopPx = statusBarTopPx,
            topAppBarHeightPx = topAppBarHeightPx,
            horizontalPaddingPx = horizontalPaddingPx,
            topPaddingPx = topPaddingPx,
            avatarSizePx = avatarSizePx,
            isRtl = layoutDirection == LayoutDirection.Rtl,
        ).translate(rootOffsetInWindow.x, rootOffsetInWindow.y)
    }

    val currentSurfaceArgb by rememberUpdatedState(MaterialTheme.colorScheme.surface.toArgb())
    val currentIsDark by rememberUpdatedState(isDark)
    val currentComputeTargetAvatarRect by rememberUpdatedState(computeTargetAvatarRect)

    val navigator = remember(context, navController, container, scope, boundsRegistry) {
        AppNavigationActions(
            context = context,
            navController = navController,
            container = container,
            scope = scope,
            boundsRegistry = boundsRegistry,
            toolbarColorProvider = { currentSurfaceArgb },
            isDarkProvider = { currentIsDark },
            onStartAvatarEnterFlight = { sourceKey, user ->
                val originRect = boundsRegistry?.getAvatarBounds(sourceKey)
                val bitmap = resolveCachedAvatarBitmap(context, user)
                if (originRect != null && bitmap != null) {
                    val targetKey = profileTargetAvatarBoundsKey(sourceKey)
                    boundsRegistry?.saveFrozenAvatarOrigin(
                        targetKey = targetKey,
                        sourceEntryId = navController.currentBackStackEntry?.id.orEmpty(),
                        rect = originRect,
                        rootWidthPx = rootWidthPx,
                    )
                    avatarFlightCounter += 1L
                    boundsRegistry?.setAvatarFlightHidden(sourceKey, targetKey)
                    activeAvatarFlight = AvatarHeroFlight(
                        flightId = avatarFlightCounter,
                        sourceBoundsKey = sourceKey,
                        targetBoundsKey = targetKey,
                        bitmap = bitmap,
                        startRect = originRect,
                        endRect = currentComputeTargetAvatarRect(),
                        isEntering = true,
                    )
                }
            },
            onOpenVideo = { post, video ->
                val liveConfig = container.themePreferences.configState.value
                videoSessionCounter += 1L
                activeVideoSession = ActiveVideoSession(
                    sessionId = videoSessionCounter,
                    postId = post.id,
                    videoId = video.id,
                    initialUrl = video.playUrl,
                    title = video.title,
                    coverUrl = video.coverUrl,
                    isVertical = video.isVertical,
                    initialMode = liveConfig.videoOpenMode,
                )
            },
        )
    }

    val homeTabEvents = remember { MutableSharedFlow<HomeTabAction>(extraBufferCapacity = 2) }
    var lastHomeTapTimeMs by remember { mutableLongStateOf(0L) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isTopLevelTab = currentDest?.hasRoute<RouteFeed>() == true ||
        currentDest?.hasRoute<RouteDiscover>() == true ||
        currentDest?.hasRoute<RouteMe>() == true

    val topLevelBottomBarHeight = 80.dp
    val isDemoMode = sessionState is SessionState.DemoMode

    val topBarHeightPx = with(density) { (statusBarHeight + 56.dp).toPx() }
    val bottomBarHeightPx = with(density) { (80.dp + navBarBottom).toPx() }
    val chromeController = rememberFeedChromeScrollController(
        topBarHeightPx = topBarHeightPx,
        bottomBarHeightPx = bottomBarHeightPx,
    )

    LaunchedEffect(currentDest?.route) {
        if (currentDest?.hasRoute<RouteDiscover>() == true ||
            currentDest?.hasRoute<RouteMe>() == true
        ) {
            chromeController.resetVisible()
        }
    }

    LaunchedEffect(sessionState, currentDest?.route) {
        if (sessionState is SessionState.LoggedIn && currentDest?.hasRoute<RouteWelcome>() == true) {
            navController.navigate(RouteFeed) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    val isTopLevelDestination: (androidx.navigation.NavDestination?) -> Boolean = { dest ->
        dest?.hasRoute<RouteFeed>() == true ||
            dest?.hasRoute<RouteDiscover>() == true ||
            dest?.hasRoute<RouteMe>() == true
    }
    val isContainerTransformEntry: (androidx.navigation.NavBackStackEntry) -> Boolean = { entry ->
        val dest = entry.destination
        when {
            dest.hasRoute<RouteDetail>() ->
                runCatching { entry.toRoute<RouteDetail>().sharedKey.isNotBlank() }.getOrDefault(false)
            dest.hasRoute<RouteArticle>() ->
                runCatching { entry.toRoute<RouteArticle>().sharedKey.isNotBlank() }.getOrDefault(false)
            dest.hasRoute<RouteSubComments>() ->
                runCatching { entry.toRoute<RouteSubComments>().sharedKey.isNotBlank() }.getOrDefault(false)
            else -> false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootOffsetInWindow = coords.positionInWindow()
                rootWidthPx = coords.size.width.toFloat()
            },
    ) {
        SharedTransitionLayout {
            val sharedScope = this@SharedTransitionLayout
            val isTransitionActive = sharedScope.isTransitionActive

            var prevTransitionActive by remember { mutableStateOf(false) }

            LaunchedEffect(backStackEntry?.id, isTransitionActive) {
                if (isTransitionActive) {
                    prevTransitionActive = true
                    return@LaunchedEffect
                }
                val justFinishedTransition = prevTransitionActive
                prevTransitionActive = false
                if (!justFinishedTransition) {
                    // Allow SharedTransitionLayout to compose/lay out the returning card and flip
                    // isTransitionActive = true before clearing/restoring shared keys or hand-off state.
                    delay(380L)
                }
                when {
                    currentDest?.hasRoute<RouteDetail>() == true -> {
                        val settledPostKey = runCatching {
                            backStackEntry?.toRoute<RouteDetail>()?.sharedKey
                        }.getOrNull()
                        boundsRegistry?.activeSharedArticleKey = null
                        boundsRegistry?.activeSharedCommentKey = null
                        boundsRegistry?.activeSharedAvatarKey = null
                        boundsRegistry?.activeSharedPostKey = settledPostKey?.takeIf { it.isNotBlank() }
                    }
                    currentDest?.hasRoute<RouteArticle>() == true -> {
                        val settledArticleKey = runCatching {
                            backStackEntry?.toRoute<RouteArticle>()?.sharedKey
                        }.getOrNull()
                        boundsRegistry?.activeSharedPostKey = null
                        boundsRegistry?.activeSharedCommentKey = null
                        boundsRegistry?.activeSharedAvatarKey = null
                        boundsRegistry?.activeSharedArticleKey = settledArticleKey?.takeIf { it.isNotBlank() }
                    }
                    currentDest?.hasRoute<RouteSubComments>() == true -> {
                        val settledCommentKey = runCatching {
                            backStackEntry?.toRoute<RouteSubComments>()?.sharedKey
                        }.getOrNull()
                        boundsRegistry?.activeSharedPostKey = null
                        boundsRegistry?.activeSharedArticleKey = null
                        boundsRegistry?.activeSharedAvatarKey = null
                        boundsRegistry?.activeSharedCommentKey = settledCommentKey?.takeIf { it.isNotBlank() }
                    }
                    currentDest?.hasRoute<RouteProfile>() == true -> {
                        val settledAvatarKey = runCatching {
                            backStackEntry?.toRoute<RouteProfile>()?.sharedAvatarKey
                        }.getOrNull()
                        boundsRegistry?.activeSharedPostKey = null
                        boundsRegistry?.activeSharedArticleKey = null
                        boundsRegistry?.activeSharedCommentKey = null
                        boundsRegistry?.activeSharedAvatarKey = settledAvatarKey?.takeIf { it.isNotBlank() }
                    }
                    else -> {
                        boundsRegistry?.activeSharedPostKey = null
                        boundsRegistry?.activeSharedArticleKey = null
                        boundsRegistry?.activeSharedCommentKey = null
                        boundsRegistry?.activeSharedAvatarKey = null
                    }
                }
                val activeIds = navController.currentBackStack.value.mapTo(HashSet()) { it.id }
                boundsRegistry?.pruneBackdrops(activeIds)
                boundsRegistry?.pruneAvatarBounds(activeIds)
                boundsRegistry?.clearExitHandOff()
            }

            CompositionLocalProvider(LocalSharedTransitionScope provides sharedScope) {
                // Keep NavHost always composed (even during PiP) so LazyColumn scroll state is never lost
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (isInPipMode) 0f else 1f
                        },
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        enterTransition = {
                            when {
                                isTopLevelDestination(initialState.destination) &&
                                    isTopLevelDestination(targetState.destination) ->
                                    fadeIn(tween(180))
                                isContainerTransformEntry(targetState) ->
                                    EnterTransition.None
                                else ->
                                    scaleIn(
                                        animationSpec = tween(
                                            SHARED_AXIS_Z_ENTER_DURATION_MS,
                                            easing = EmphasizedDecelerate,
                                        ),
                                        initialScale = SHARED_AXIS_Z_ENTER_INITIAL_SCALE,
                                    ) +
                                        fadeIn(tween(SHARED_AXIS_Z_ENTER_FADE_MS, easing = LinearEasing))
                            }
                        },
                        exitTransition = {
                            when {
                                isTopLevelDestination(initialState.destination) &&
                                    isTopLevelDestination(targetState.destination) ->
                                    fadeOut(tween(160))
                                isContainerTransformEntry(targetState) ->
                                    fadeOut(tween(320), targetAlpha = 0.84f) +
                                        scaleOut(
                                            animationSpec = tween(320, easing = EmphasizedDecelerate),
                                            targetScale = 0.96f,
                                        )
                                else ->
                                    scaleOut(
                                        animationSpec = tween(
                                            SHARED_AXIS_Z_ENTER_DURATION_MS,
                                            easing = EmphasizedDecelerate,
                                        ),
                                        targetScale = SHARED_AXIS_Z_UNDERLYING_SCALE,
                                    ) +
                                        fadeOut(
                                            tween(240, easing = LinearEasing),
                                            targetAlpha = SHARED_AXIS_Z_UNDERLYING_ALPHA,
                                        )
                            }
                        },
                        popEnterTransition = {
                            when {
                                isTopLevelDestination(initialState.destination) &&
                                    isTopLevelDestination(targetState.destination) ->
                                    fadeIn(tween(180))
                                isContainerTransformEntry(initialState) ->
                                    fadeIn(tween(300), initialAlpha = 0.84f) +
                                        scaleIn(
                                            animationSpec = tween(300, easing = EmphasizedDecelerate),
                                            initialScale = 0.96f,
                                        )
                                else ->
                                    scaleIn(
                                        animationSpec = tween(
                                            SHARED_AXIS_Z_POP_DURATION_MS,
                                            easing = EmphasizedDecelerate,
                                        ),
                                        initialScale = SHARED_AXIS_Z_UNDERLYING_SCALE,
                                    ) +
                                        fadeIn(
                                            tween(200, easing = LinearEasing),
                                            initialAlpha = SHARED_AXIS_Z_UNDERLYING_ALPHA,
                                        )
                            }
                        },
                        popExitTransition = {
                            when {
                                isTopLevelDestination(initialState.destination) &&
                                    isTopLevelDestination(targetState.destination) ->
                                    fadeOut(tween(160))
                                isContainerTransformEntry(initialState) ->
                                    ExitTransition.None
                                boundsRegistry?.isPredictiveBackCommit(initialState.id) == true ->
                                    fadeOut(
                                        tween(SHARED_AXIS_Z_POP_DURATION_MS, easing = LinearEasing),
                                        targetAlpha = 0.999f,
                                    )
                                else ->
                                    scaleOut(
                                        animationSpec = tween(
                                            SHARED_AXIS_Z_POP_DURATION_MS,
                                            easing = EmphasizedDecelerate,
                                        ),
                                        targetScale = SHARED_AXIS_Z_POP_EXIT_TARGET_SCALE,
                                    ) +
                                        fadeOut(tween(SHARED_AXIS_Z_POP_FADE_MS, easing = LinearEasing))
                            }
                        },
                    ) {
                        composable<RouteWelcome> {
                            WelcomeLoginScreen(
                                onLoginClick = navigator::openLogin,
                            )
                        }

                        composable<RouteFeed> { entry ->
                            val vm: FeedViewModel = viewModel(
                                factory = FeedViewModel.Factory(
                                    repository = container.repository,
                                    feedCacheStore = container.feedCacheStore,
                                    currentUidProvider = { container.sessionManager.currentUid },
                                    isDemoProvider = { container.sessionManager.isDemoMode },
                                ),
                            )
                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                BackdropCaptureHost(
                                    entryId = entry.id,
                                    isDark = isDark,
                                    captureScope = scope,
                                    boundsRegistry = boundsRegistry,
                                ) {
                                    FeedScreen(
                                        viewModel = vm,
                                        chromeController = chromeController,
                                        homeTabEvents = homeTabEvents,
                                        isDemoMode = isDemoMode,
                                        bottomBarInset = topLevelBottomBarHeight,
                                        onPostClick = navigator::openPost,
                                        onAuthorClick = navigator::openAuthor,
                                        onImageClick = openImageViewer,
                                        onVideoClick = navigator::openVideo,
                                        onArticleClick = navigator::openArticle,
                                        onMentionClick = navigator::openMention,
                                        onTopicClick = navigator::openTopic,
                                        onLinkClick = navigator::openLink,
                                        onReloginClick = navigator::openLogin,
                                    )
                                }
                            }
                        }

                        composable<RouteDiscover> { entry ->
                            val vm: SearchViewModel = viewModel(
                                factory = SearchViewModel.Factory(container.repository),
                            )
                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                BackdropCaptureHost(
                                    entryId = entry.id,
                                    isDark = isDark,
                                    captureScope = scope,
                                    boundsRegistry = boundsRegistry,
                                ) {
                                    SearchScreen(
                                        viewModel = vm,
                                        bottomBarInset = topLevelBottomBarHeight,
                                        onPostClick = navigator::openPost,
                                        onAuthorClick = navigator::openAuthor,
                                        onImageClick = openImageViewer,
                                        onVideoClick = navigator::openVideo,
                                        onArticleClick = navigator::openArticle,
                                        onTopicClick = navigator::openTopic,
                                        onLinkClick = navigator::openLink,
                                    )
                                }
                            }
                        }

                        composable<RouteMe> { entry ->
                            val selfUid = container.sessionManager.currentUid
                            val vm: ProfileViewModel = viewModel(
                                key = "self_$selfUid",
                                factory = ProfileViewModel.Factory(selfUid, "", container.repository),
                            )
                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                BackdropCaptureHost(
                                    entryId = entry.id,
                                    isDark = isDark,
                                    captureScope = scope,
                                    boundsRegistry = boundsRegistry,
                                ) {
                                    ProfileScreen(
                                        viewModel = vm,
                                        isSelfTab = true,
                                        isDemoMode = isDemoMode,
                                        themeConfig = themeConfig,
                                        bottomBarInset = topLevelBottomBarHeight,
                                        onBack = {},
                                        onPostClick = navigator::openPost,
                                        onAuthorClick = navigator::openAuthor,
                                        onImageClick = openImageViewer,
                                        onVideoClick = navigator::openVideo,
                                        onArticleClick = navigator::openArticle,
                                        onMentionClick = navigator::openMention,
                                        onTopicClick = navigator::openTopic,
                                        onLinkClick = navigator::openLink,
                                        onOpenFriends = navigator::openFriends,
                                        onThemeModeChange = onThemeModeChange,
                                        onDynamicColorChange = onDynamicColorChange,
                                        onVideoOpenModeChange = onVideoOpenModeChange,
                                        onDiskCacheLimitChange = onDiskCacheLimitChange,
                                        onMeasureCacheBytes = onMeasureCacheBytes,
                                        onClearCache = onClearCache,
                                        onSwitchAccountOrLogin = navigator::openLogin,
                                        onLogout = {
                                            scope.launch {
                                                container.sessionManager.logout()
                                                navController.navigate(RouteWelcome) {
                                                    popUpTo(0) { inclusive = true }
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        composable<RouteDetail> { entry ->
                            val route = entry.toRoute<RouteDetail>()
                            val vm: DetailViewModel = viewModel(
                                factory = DetailViewModel.Factory(
                                    postId = route.postId,
                                    initialPost = container.getCachedPost(route.postId),
                                    repository = container.repository,
                                ),
                            )
                            val isTopEntry = backStackEntry?.id == entry.id
                            val previousEntryId = rememberPreviousEntryId(entry.id, isTopEntry, navController)
                            val sharedKey = route.sharedKey.takeIf {
                                it.isNotBlank() && boundsRegistry?.activeSharedPostKey == it
                            }
                            val animateTopInsetOnEnter = remember(entry.id) { sharedKey != null }

                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                ContainerTransformPredictiveBackHost(
                                    entryId = entry.id,
                                    previousEntryId = previousEntryId,
                                    isTopEntry = isTopEntry,
                                    isDark = isDark,
                                    sharedKey = sharedKey,
                                    animatedVisibilityScope = this@composable,
                                    appScope = scope,
                                    boundsRegistry = boundsRegistry,
                                    exitTopInsetFractionProvider = {
                                        boundsRegistry?.activeDetailTopInsetFraction ?: 0f
                                    },
                                    onBack = { navController.popBackStack() },
                                ) {
                                    DetailScreen(
                                        viewModel = vm,
                                        entryId = entry.id,
                                        sharedKey = sharedKey,
                                        animateTopInsetOnEnter = animateTopInsetOnEnter,
                                        isTopEntry = isTopEntry,
                                        onPostClick = navigator::openPost,
                                        onAuthorClick = navigator::openAuthor,
                                        onImageClick = openImageViewer,
                                        onVideoClick = navigator::openVideo,
                                        onArticleClick = navigator::openArticle,
                                        onMentionClick = navigator::openMention,
                                        onTopicClick = navigator::openTopic,
                                        onLinkClick = navigator::openLink,
                                        onOpenSubComments = navigator::openSubComments,
                                        onOpenEditHistory = navigator::openEditHistory,
                                    )
                                }
                            }
                        }

                        composable<RouteSubComments> { entry ->
                            val route = entry.toRoute<RouteSubComments>()
                            val vm: SubCommentsViewModel = viewModel(
                                factory = SubCommentsViewModel.Factory(
                                    rootCommentId = route.rootCommentId,
                                    postAuthorUid = route.postAuthorUid,
                                    initialRoot = container.getCachedComment(route.rootCommentId),
                                    repository = container.repository,
                                ),
                            )
                            val isTopEntry = backStackEntry?.id == entry.id
                            val previousEntryId = rememberPreviousEntryId(entry.id, isTopEntry, navController)
                            val sharedKey = route.sharedKey.takeIf {
                                it.isNotBlank() && boundsRegistry?.activeSharedCommentKey == it
                            }
                            val animateTopInsetOnEnter = remember(entry.id) { sharedKey != null }

                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                ContainerTransformPredictiveBackHost(
                                    entryId = entry.id,
                                    previousEntryId = previousEntryId,
                                    isTopEntry = isTopEntry,
                                    isDark = isDark,
                                    sharedKey = sharedKey,
                                    animatedVisibilityScope = this@composable,
                                    appScope = scope,
                                    boundsRegistry = boundsRegistry,
                                    exitTopInsetFractionProvider = {
                                        boundsRegistry?.activeDetailTopInsetFraction ?: 0f
                                    },
                                    onBack = { navController.popBackStack() },
                                ) {
                                    SubCommentsScreen(
                                        viewModel = vm,
                                        entryId = entry.id,
                                        sharedKey = sharedKey,
                                        animateTopInsetOnEnter = animateTopInsetOnEnter,
                                        onAuthorClick = navigator::openAuthor,
                                        onImageClick = openImageViewer,
                                        onMentionClick = navigator::openMention,
                                        onTopicClick = navigator::openTopic,
                                        onLinkClick = navigator::openLink,
                                    )
                                }
                            }
                        }

                        composable<RouteProfile> { entry ->
                            val route = entry.toRoute<RouteProfile>()
                            val initialUser = remember(entry.id) {
                                container.getCachedUser(route.uid, route.screenName)
                            }
                            val vm: ProfileViewModel = viewModel(
                                key = "profile_${route.uid}_${route.screenName}",
                                factory = ProfileViewModel.Factory(
                                    targetUid = route.uid,
                                    targetScreenName = route.screenName,
                                    repository = container.repository,
                                    initialUser = initialUser,
                                ),
                            )
                            val isTopEntry = backStackEntry?.id == entry.id
                            val previousEntryId = rememberPreviousEntryId(entry.id, isTopEntry, navController)
                            val profileTargetKey = route.sharedAvatarKey
                                .takeIf { it.isNotBlank() }
                                ?.let(::profileTargetAvatarBoundsKey)
                            val animateAvatarOnEnter = remember(entry.id) { route.sharedAvatarKey.isNotBlank() }
                            var isHeaderAvatarVisible by remember(entry.id) { mutableStateOf(true) }
                            val handleProfileBack = {
                                val isPredictiveCommit = boundsRegistry?.isPredictiveBackCommit(entry.id) == true
                                if (!isPredictiveCommit &&
                                    isHeaderAvatarVisible &&
                                    route.sharedAvatarKey.isNotBlank() &&
                                    profileTargetKey != null
                                ) {
                                    val endRect = boundsRegistry?.getFrozenAvatarOrigin(profileTargetKey, rootWidthPx)
                                        ?: boundsRegistry?.getAvatarBounds(route.sharedAvatarKey)
                                    val startRect = boundsRegistry?.getAvatarBounds(profileTargetKey)
                                        ?: computeTargetAvatarRect()
                                    val userForBitmap = vm.uiState.value.summary?.user ?: initialUser
                                    val bitmap = userForBitmap?.let { resolveCachedAvatarBitmap(context, it) }
                                    if (endRect != null && bitmap != null) {
                                        avatarFlightCounter += 1L
                                        boundsRegistry?.setAvatarFlightHidden(route.sharedAvatarKey, profileTargetKey)
                                        activeAvatarFlight = AvatarHeroFlight(
                                            flightId = avatarFlightCounter,
                                            sourceBoundsKey = route.sharedAvatarKey,
                                            targetBoundsKey = profileTargetKey,
                                            bitmap = bitmap,
                                            startRect = startRect,
                                            endRect = endRect,
                                            isEntering = false,
                                        )
                                    }
                                } else {
                                    boundsRegistry?.activeSharedAvatarKey = null
                                }
                                navController.popBackStack()
                                Unit
                            }
                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                ContainerTransformPredictiveBackHost(
                                    entryId = entry.id,
                                    previousEntryId = previousEntryId,
                                    isTopEntry = isTopEntry,
                                    isDark = isDark,
                                    sharedKey = null,
                                    animatedVisibilityScope = this@composable,
                                    appScope = scope,
                                    boundsRegistry = boundsRegistry,
                                    onBack = handleProfileBack,
                                ) {
                                    ProfileScreen(
                                        viewModel = vm,
                                        isSelfTab = false,
                                        isDemoMode = isDemoMode,
                                        themeConfig = themeConfig,
                                        bottomBarInset = 0.dp,
                                        onBack = handleProfileBack,
                                        onPostClick = navigator::openPost,
                                        onAuthorClick = navigator::openAuthor,
                                        onImageClick = openImageViewer,
                                        onVideoClick = navigator::openVideo,
                                        onArticleClick = navigator::openArticle,
                                        onMentionClick = navigator::openMention,
                                        onTopicClick = navigator::openTopic,
                                        onLinkClick = navigator::openLink,
                                        onOpenFriends = navigator::openFriends,
                                        onThemeModeChange = onThemeModeChange,
                                        onDynamicColorChange = onDynamicColorChange,
                                        onVideoOpenModeChange = onVideoOpenModeChange,
                                        onDiskCacheLimitChange = onDiskCacheLimitChange,
                                        onMeasureCacheBytes = onMeasureCacheBytes,
                                        onClearCache = onClearCache,
                                        onSwitchAccountOrLogin = navigator::openLogin,
                                        onLogout = {},
                                        entryId = entry.id,
                                        sharedAvatarKey = profileTargetKey,
                                        animateAvatarOnEnter = animateAvatarOnEnter,
                                        onHeaderAvatarVisibleChanged = { isHeaderAvatarVisible = it },
                                    )
                                }
                            }
                        }

                        composable<RouteFriendsList> { entry ->
                            val route = entry.toRoute<RouteFriendsList>()
                            val isTopEntry = backStackEntry?.id == entry.id
                            val previousEntryId = rememberPreviousEntryId(entry.id, isTopEntry, navController)
                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                ContainerTransformPredictiveBackHost(
                                    entryId = entry.id,
                                    previousEntryId = previousEntryId,
                                    isTopEntry = isTopEntry,
                                    isDark = isDark,
                                    sharedKey = null,
                                    animatedVisibilityScope = this@composable,
                                    appScope = scope,
                                    boundsRegistry = boundsRegistry,
                                    onBack = { navController.popBackStack() },
                                ) {
                                    val vm: FriendsListViewModel = viewModel(
                                        key = "friends_${route.uid}_${route.fans}",
                                        factory = FriendsListViewModel.Factory(
                                            uid = route.uid,
                                            fans = route.fans,
                                            repository = container.repository,
                                        ),
                                    )
                                    FriendsListScreen(
                                        viewModel = vm,
                                        fans = route.fans,
                                        onBack = { navController.popBackStack() },
                                        onUserClick = navigator::openAuthor,
                                    )
                                }
                            }
                        }

                        composable<RouteTopicSearch> { entry ->
                            val route = entry.toRoute<RouteTopicSearch>()
                            val vm: SearchViewModel = viewModel(
                                key = "topic_${route.query}",
                                factory = SearchViewModel.Factory(container.repository, route.query),
                            )
                            val isTopEntry = backStackEntry?.id == entry.id
                            val previousEntryId = rememberPreviousEntryId(entry.id, isTopEntry, navController)
                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                ContainerTransformPredictiveBackHost(
                                    entryId = entry.id,
                                    previousEntryId = previousEntryId,
                                    isTopEntry = isTopEntry,
                                    isDark = isDark,
                                    sharedKey = null,
                                    animatedVisibilityScope = this@composable,
                                    appScope = scope,
                                    boundsRegistry = boundsRegistry,
                                    onBack = { navController.popBackStack() },
                                ) {
                                    SearchScreen(
                                        viewModel = vm,
                                        bottomBarInset = 0.dp,
                                        showBackButton = true,
                                        onBack = { navController.popBackStack() },
                                        onPostClick = navigator::openPost,
                                        onAuthorClick = navigator::openAuthor,
                                        onImageClick = openImageViewer,
                                        onVideoClick = navigator::openVideo,
                                        onArticleClick = navigator::openArticle,
                                        onTopicClick = navigator::openTopic,
                                        onLinkClick = navigator::openLink,
                                    )
                                }
                            }
                        }

                        composable<RouteArticle> { entry ->
                            val route = entry.toRoute<RouteArticle>()
                            val isTopEntry = backStackEntry?.id == entry.id
                            val previousEntryId = rememberPreviousEntryId(entry.id, isTopEntry, navController)
                            val sharedKey = route.sharedKey.takeIf {
                                it.isNotBlank() && boundsRegistry?.activeSharedArticleKey == it
                            }

                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                ContainerTransformPredictiveBackHost(
                                    entryId = entry.id,
                                    previousEntryId = previousEntryId,
                                    isTopEntry = isTopEntry,
                                    isDark = isDark,
                                    sharedKey = sharedKey,
                                    animatedVisibilityScope = this@composable,
                                    appScope = scope,
                                    boundsRegistry = boundsRegistry,
                                    onBack = { navController.popBackStack() },
                                ) {
                                    ArticleReaderScreen(
                                        articleId = route.articleId,
                                        pageUrl = route.pageUrl,
                                        repository = container.repository,
                                        onBack = { navController.popBackStack() },
                                        onImageClick = openImageViewer,
                                        onOpenExternal = navigator::openExternalUrl,
                                    )
                                }
                            }
                        }

                        composable<RouteEditHistory> { entry ->
                            val route = entry.toRoute<RouteEditHistory>()
                            val vm: EditHistoryViewModel = viewModel(
                                factory = EditHistoryViewModel.Factory(
                                    postId = route.postId,
                                    repository = container.repository,
                                ),
                            )
                            val isTopEntry = backStackEntry?.id == entry.id
                            val previousEntryId = rememberPreviousEntryId(entry.id, isTopEntry, navController)
                            CompositionLocalProvider(
                                LocalNavAnimatedVisibilityScope provides this,
                                LocalNavEntryId provides entry.id,
                            ) {
                                ContainerTransformPredictiveBackHost(
                                    entryId = entry.id,
                                    previousEntryId = previousEntryId,
                                    isTopEntry = isTopEntry,
                                    isDark = isDark,
                                    sharedKey = null,
                                    animatedVisibilityScope = this@composable,
                                    appScope = scope,
                                    boundsRegistry = boundsRegistry,
                                    onBack = { navController.popBackStack() },
                                ) {
                                    EditHistoryScreen(
                                        viewModel = vm,
                                        editCountHint = route.editCount,
                                        onBack = { navController.popBackStack() },
                                        onImageClick = openImageViewer,
                                        onVideoClick = navigator::openVideo,
                                        onArticleClick = navigator::openArticle,
                                        onMentionClick = navigator::openMention,
                                        onTopicClick = navigator::openTopic,
                                        onLinkClick = navigator::openLink,
                                    )
                                }
                            }
                        }

                        composable<RouteWebViewLogin> {
                            WebViewLoginScreen(
                                cookieStore = container.cookieStore,
                                sessionManager = container.sessionManager,
                                apiService = container.apiService,
                                onLoginSuccess = {
                                    navController.navigate(RouteFeed) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isTopLevelTab && !isInPipMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    val isNonFeedTopTab = currentDest?.hasRoute<RouteDiscover>() == true ||
                        currentDest?.hasRoute<RouteMe>() == true
                    translationY = if (isNonFeedTopTab) {
                        0f
                    } else {
                        chromeController.bottomBarOffsetPx
                    }
                },
        ) {
            NavigationBar {
                val navItems = listOf(
                    Triple(RouteFeed, "首页", Icons.Rounded.Home to Icons.Outlined.Home),
                    Triple(RouteDiscover, "发现", Icons.Rounded.Explore to Icons.Outlined.Explore),
                    Triple(RouteMe, "我的", Icons.Rounded.Person to Icons.Outlined.Person),
                )
                navItems.forEach { (route, label, icons) ->
                    val selected = when (route) {
                        RouteFeed -> currentDest?.hasRoute<RouteFeed>() == true
                        RouteDiscover -> currentDest?.hasRoute<RouteDiscover>() == true
                        RouteMe -> currentDest?.hasRoute<RouteMe>() == true
                        else -> false
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (route == RouteFeed && currentDest?.hasRoute<RouteFeed>() == true) {
                                val now = SystemClock.uptimeMillis()
                                chromeController.resetVisible()
                                if (now - lastHomeTapTimeMs <= 380L) {
                                    lastHomeTapTimeMs = 0L
                                    homeTabEvents.tryEmit(HomeTabAction.SCROLL_TO_TOP_AND_REFRESH)
                                } else {
                                    lastHomeTapTimeMs = now
                                    homeTabEvents.tryEmit(HomeTabAction.SCROLL_TO_TOP)
                                }
                            } else {
                                lastHomeTapTimeMs = 0L
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) icons.first else icons.second,
                                contentDescription = label,
                            )
                        },
                        label = { Text(label) },
                    )
                }
            }
        }

        if (!isInPipMode) {
            AvatarHeroFlightOverlay(
                flight = activeAvatarFlight,
                rootOffsetInWindow = rootOffsetInWindow,
                boundsRegistry = boundsRegistry,
                onFinished = { finishedId ->
                    if (activeAvatarFlight?.flightId == finishedId) {
                        activeAvatarFlight = null
                    }
                },
            )
            imageViewerState?.let { viewer ->
                FullscreenImageViewer(
                    images = viewer.images,
                    initialIndex = viewer.initialIndex,
                    boundsScope = viewer.boundsScope,
                    originBoundsProvider = { img ->
                        boundsRegistry?.getImageBounds(scopedImageBoundsKey(img, viewer.boundsScope))
                            ?: boundsRegistry?.getImageBounds(imageBoundsKey(img))
                    },
                    onDismiss = { imageViewerState = null },
                )
            }
        }

        activeVideoSession?.let { videoSession ->
            FloatingVideoPlayerOverlay(
                session = videoSession,
                initialMiniXFraction = themeConfig.miniPlayerXFraction,
                initialMiniYFraction = themeConfig.miniPlayerYFraction,
                isInPipMode = isInPipMode,
                pipTogglePlayEvents = pipTogglePlayEvents,
                mediaOkHttpClient = container.mediaOkHttpClient,
                onRefreshUrl = { pid, vid -> container.repository.refreshVideoUrl(pid, vid) },
                onMiniPositionChanged = onMiniPlayerPositionChanged,
                onFullscreenModeChanged = onFullscreenVideoChanged,
                onPipStateChanged = onPipStateChanged,
                onClose = { activeVideoSession = null },
            )
        }
    }
}
