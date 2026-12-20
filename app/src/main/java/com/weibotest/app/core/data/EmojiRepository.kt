package com.weibotest.app.core.data

import android.content.Context
import com.weibotest.app.core.model.WeiboJson
import com.weibotest.app.core.network.WeiboApiService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File

@Serializable
data class CachedEmojiMap(
    val fetchedAtMillis: Long = 0L,
    val map: Map<String, String> = emptyMap(),
)

/**
 * Persists Weibo's phrase -> image URL mapping locally (7-day TTL) while Coil caches
 * actual emoji icons on demand as posts render.
 */
class EmojiRepository(
    context: Context,
    private val apiService: WeiboApiService,
) {
    private val cacheFile = File(context.filesDir, "weibo_emoji_map_v1.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _emojiMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val emojiMap: StateFlow<Map<String, String>> = _emojiMap.asStateFlow()

    @Volatile
    private var fetchedAtMillis: Long = 0L

    @Volatile
    private var diskLoaded: Boolean = false

    init {
        scope.launch { loadFromDiskIfNeeded() }
    }

    suspend fun ensureLoaded() {
        loadFromDiskIfNeeded()
        val now = System.currentTimeMillis()
        val current = _emojiMap.value
        val stale = current.isEmpty() || (now - fetchedAtMillis) > CACHE_TTL_MILLIS
        if (!stale) return

        mutex.withLock {
            val rechecked = _emojiMap.value
            val stillStale = rechecked.isEmpty() || (System.currentTimeMillis() - fetchedAtMillis) > CACHE_TTL_MILLIS
            if (!stillStale) return@withLock

            runCatching { apiService.getEmoticonMap() }
                .onSuccess { remoteMap ->
                    if (remoteMap.isNotEmpty()) {
                        val stamp = System.currentTimeMillis()
                        _emojiMap.value = remoteMap
                        fetchedAtMillis = stamp
                        writeToDisk(CachedEmojiMap(fetchedAtMillis = stamp, map = remoteMap))
                    }
                }
        }
    }

    private suspend fun loadFromDiskIfNeeded() {
        if (diskLoaded) return
        mutex.withLock {
            if (diskLoaded) return@withLock
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    if (!cacheFile.exists()) return@runCatching null
                    WeiboJson.decodeFromString<CachedEmojiMap>(cacheFile.readText())
                }.getOrNull()
            }
            if (loaded != null && loaded.map.isNotEmpty()) {
                _emojiMap.value = loaded.map
                fetchedAtMillis = loaded.fetchedAtMillis
            }
            diskLoaded = true
        }
    }

    private suspend fun writeToDisk(snapshot: CachedEmojiMap) {
        withContext(Dispatchers.IO) {
            runCatching {
                val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                tmp.writeText(WeiboJson.encodeToString(snapshot))
                if (!tmp.renameTo(cacheFile)) {
                    tmp.copyTo(cacheFile, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }

    private companion object {
        const val CACHE_TTL_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}
