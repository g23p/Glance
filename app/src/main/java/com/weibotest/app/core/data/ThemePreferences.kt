package com.weibotest.app.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.themeDataStore by preferencesDataStore(name = "weibo_theme_prefs")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class VideoOpenMode {
    FULLSCREEN,
    MINI_WINDOW,
}

data class ThemeConfig(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val videoOpenMode: VideoOpenMode = VideoOpenMode.FULLSCREEN,
    val miniPlayerXFraction: Float = 1f,
    val miniPlayerYFraction: Float = 0.72f,
)

class ThemePreferences(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val keyMode = stringPreferencesKey("theme_mode")
    private val keyDynamic = booleanPreferencesKey("dynamic_color")
    private val keyVideoOpenMode = stringPreferencesKey("video_open_mode")
    private val keyMiniXFraction = floatPreferencesKey("mini_player_x_fraction")
    private val keyMiniYFraction = floatPreferencesKey("mini_player_y_fraction")

    val configFlow: Flow<ThemeConfig> = context.themeDataStore.data.map { prefs ->
        val mode = runCatching {
            ThemeMode.valueOf(prefs[keyMode] ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        val dynamic = prefs[keyDynamic] ?: true
        val videoMode = runCatching {
            VideoOpenMode.valueOf(prefs[keyVideoOpenMode] ?: VideoOpenMode.FULLSCREEN.name)
        }.getOrDefault(VideoOpenMode.FULLSCREEN)
        val miniX = (prefs[keyMiniXFraction] ?: 1f).coerceIn(0f, 1f)
        val miniY = (prefs[keyMiniYFraction] ?: 0.72f).coerceIn(0f, 1f)
        ThemeConfig(
            mode = mode,
            dynamicColorEnabled = dynamic,
            videoOpenMode = videoMode,
            miniPlayerXFraction = miniX,
            miniPlayerYFraction = miniY,
        )
    }

    val configState: StateFlow<ThemeConfig> = configFlow.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = ThemeConfig(),
    )

    suspend fun setThemeMode(mode: ThemeMode) {
        context.themeDataStore.edit { it[keyMode] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.themeDataStore.edit { it[keyDynamic] = enabled }
    }

    suspend fun setVideoOpenMode(mode: VideoOpenMode) {
        context.themeDataStore.edit { it[keyVideoOpenMode] = mode.name }
    }

    suspend fun setMiniPlayerPosition(xFraction: Float, yFraction: Float) {
        context.themeDataStore.edit { prefs ->
            prefs[keyMiniXFraction] = xFraction.coerceIn(0f, 1f)
            prefs[keyMiniYFraction] = yFraction.coerceIn(0f, 1f)
        }
    }
}
