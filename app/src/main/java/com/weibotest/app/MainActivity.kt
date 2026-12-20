package com.weibotest.app

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect as AndroidRect
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.weibotest.app.core.data.SessionState
import com.weibotest.app.core.ui.components.LocalMediaOkHttpClient
import com.weibotest.app.core.ui.components.LocalOnRequestMediaSave
import com.weibotest.app.core.ui.components.LocalTransitionBoundsRegistry
import com.weibotest.app.core.ui.components.LocalWeiboEmojiMap
import com.weibotest.app.core.ui.components.MediaSaveRequest
import com.weibotest.app.core.ui.components.MediaSaveSheetHost
import com.weibotest.app.core.ui.components.TransitionBoundsRegistry
import com.weibotest.app.core.ui.theme.WeiboTheme
import com.weibotest.app.navigation.AppRoot
import com.weibotest.app.navigation.applyInitialWindowChrome
import com.weibotest.app.navigation.applyWeiboSystemBars
import com.weibotest.app.navigation.isSystemNightMode
import com.weibotest.app.navigation.resolveUseDark
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val isInPipModeFlow = MutableStateFlow(false)
    private val pipTogglePlayEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    private var shouldAutoEnterPip: Boolean = false
    private var latestPipParams: PictureInPictureParams? = null
    private val pipActionName: String by lazy { "$packageName.ACTION_PIP_TOGGLE_PLAY" }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == pipActionName) {
                pipTogglePlayEvents.tryEmit(Unit)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            IntentFilter(pipActionName),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val container = (application as WeiboApplication).container
        val initialUseDark = resolveUseDark(
            mode = container.themePreferences.configState.value.mode,
            systemDark = isSystemNightMode(),
        )
        applyInitialWindowChrome(initialUseDark)

        setContent {
            val themeConfig by container.themePreferences.configState.collectAsStateWithLifecycle()
            val sessionState by container.sessionManager.state.collectAsStateWithLifecycle()
            val emojiMap by container.emojiRepository.emojiMap.collectAsStateWithLifecycle()
            val isInPipMode by isInPipModeFlow.collectAsStateWithLifecycle()
            var isVideoFullscreen by remember { mutableStateOf(false) }

            val systemDark = isSystemInDarkTheme()
            val useDark = resolveUseDark(themeConfig.mode, systemDark)

            DisposableEffect(useDark, isVideoFullscreen) {
                applyWeiboSystemBars(useDark || isVideoFullscreen)
                onDispose {}
            }

            LaunchedEffect(Unit) {
                container.sessionManager.initialize()
            }

            LaunchedEffect(sessionState) {
                if (sessionState is SessionState.LoggedIn) {
                    container.emojiRepository.ensureLoaded()
                }
            }

            WeiboTheme(
                themeMode = themeConfig.mode,
                dynamicColor = themeConfig.dynamicColorEnabled,
            ) {
                var pendingMediaSave by remember { mutableStateOf<MediaSaveRequest?>(null) }
                val requestMediaSave = remember { { req: MediaSaveRequest -> pendingMediaSave = req } }
                val boundsRegistry = remember { TransitionBoundsRegistry() }

                CompositionLocalProvider(
                    LocalWeiboEmojiMap provides emojiMap,
                    LocalMediaOkHttpClient provides container.mediaOkHttpClient,
                    LocalOnRequestMediaSave provides requestMediaSave,
                    LocalTransitionBoundsRegistry provides boundsRegistry,
                ) {
                    AppRoot(
                        container = container,
                        themeConfig = themeConfig,
                        isInPipMode = isInPipMode,
                        pipTogglePlayEvents = pipTogglePlayEvents,
                        onFullscreenVideoChanged = { isVideoFullscreen = it },
                        onPipStateChanged = ::updatePipParams,
                    )
                    if (!isInPipMode) {
                        MediaSaveSheetHost(
                            request = pendingMediaSave,
                            onDismiss = { pendingMediaSave = null },
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && shouldAutoEnterPip) {
            val params = latestPipParams
            if (params != null && !isInPictureInPictureMode) {
                runCatching { enterPictureInPictureMode(params) }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeFlow.value = isInPictureInPictureMode
    }

    private fun updatePipParams(
        shouldAutoEnter: Boolean,
        sourceRectHint: AndroidRect?,
        aspectW: Int,
        aspectH: Int,
        isPlaying: Boolean,
    ) {
        shouldAutoEnterPip = shouldAutoEnter
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            0,
            Intent(pipActionName).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleAction = RemoteAction(
            AndroidIcon.createWithResource(
                this,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            ),
            if (isPlaying) "暂停" else "播放",
            if (isPlaying) "暂停视频" else "播放视频",
            pendingIntent,
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(aspectW, aspectH))
            .setActions(listOf(toggleAction))
        if (sourceRectHint != null && !sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(shouldAutoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        val params = builder.build()
        latestPipParams = params
        runCatching { setPictureInPictureParams(params) }
    }
}
