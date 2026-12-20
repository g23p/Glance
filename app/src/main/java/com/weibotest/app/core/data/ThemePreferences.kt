package com.weibotest.app.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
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
import java.util.Locale

const val DEFAULT_DISK_CACHE_LIMIT_MB = 1024
val DISK_CACHE_LIMIT_OPTIONS_MB = listOf(256, 512, 1024, 2048)

fun sanitizeDiskCacheLimitMb(value: Int): Int {
    if (value <= 0) return DEFAULT_DISK_CACHE_LIMIT_MB
    return value.coerceIn(256, 4096)
}

fun diskCacheLimitMbToBytes(limitMb: Int): Long =
    sanitizeDiskCacheLimitMb(limitMb).toLong() * 1024L * 1024L

fun formatCacheLimitLabel(limitMb: Int): String {
    val sanitized = sanitizeDiskCacheLimitMb(limitMb)
    return if (sanitized >= 1024 && sanitized % 1024 == 0) {
        "${sanitized / 1024} GB"
    } else {
        "$sanitized MB"
    }
}

fun formatCacheLimitShortLabel(limitMb: Int): String {
    val sanitized = sanitizeDiskCacheLimitMb(limitMb)
    return if (sanitized >= 1024 && sanitized % 1024 == 0) {
        "${sanitized / 1024}G"
    } else {
        "${sanitized}M"
    }
}

fun formatCacheSizeBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb < 0.1 -> "0.1 MB"
        mb < 1024.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}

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
    val diskCacheLimitMb: Int = DEFAULT_DISK_CACHE_LIMIT_MB,
)

class ThemePreferences(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncPrefs = context.getSharedPreferences("weibo_cache_limit_sync", Context.MODE_PRIVATE)
    private val keyMode = stringPreferencesKey("theme_mode")
    private val keyDynamic = booleanPreferencesKey("dynamic_color")
    private val keyVideoOpenMode = stringPreferencesKey("video_open_mode")
    private val keyMiniXFraction = floatPreferencesKey("mini_player_x_fraction")
    private val keyMiniYFraction = floatPreferencesKey("mini_player_y_fraction")
    private val keyDiskCacheLimitMb = intPreferencesKey("disk_cache_limit_mb")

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
        val cacheLimitMb = sanitizeDiskCacheLimitMb(
            prefs[keyDiskCacheLimitMb] ?: DEFAULT_DISK_CACHE_LIMIT_MB,
        )
        ThemeConfig(
            mode = mode,
            dynamicColorEnabled = dynamic,
            videoOpenMode = videoMode,
            miniPlayerXFraction = miniX,
            miniPlayerYFraction = miniY,
            diskCacheLimitMb = cacheLimitMb,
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

    fun getDiskCacheLimitMbSync(): Int =
        sanitizeDiskCacheLimitMb(
            syncPrefs.getInt("disk_cache_limit_mb", DEFAULT_DISK_CACHE_LIMIT_MB),
        )

    suspend fun setDiskCacheLimitMb(limitMb: Int) {
        val sanitized = sanitizeDiskCacheLimitMb(limitMb)
        syncPrefs.edit().putInt("disk_cache_limit_mb", sanitized).apply()
        context.themeDataStore.edit { prefs ->
            prefs[keyDiskCacheLimitMb] = sanitized
        }
    }
}
