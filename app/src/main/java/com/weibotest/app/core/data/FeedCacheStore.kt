package com.weibotest.app.core.data

import android.content.Context
import com.weibotest.app.core.model.FeedChannel
import com.weibotest.app.core.model.FeedGap
import com.weibotest.app.core.model.WeiboJson
import com.weibotest.app.core.model.WeiboPost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File

@Serializable
data class CachedFeedSnapshot(
    val ownerUid: String,
    val channels: List<FeedChannel>,
    val selectedChannelGid: String,
    val posts: List<WeiboPost>,
    val nextCursor: String,
    val hasMore: Boolean,
    val page: Int,
    val scrollIndex: Int = 0,
    val scrollOffsetPx: Int = 0,
    val gaps: List<FeedGap> = emptyList(),
    val savedAtMillis: Long = System.currentTimeMillis(),
)

class FeedCacheStore(context: Context) {
    private val filesDir = context.filesDir
    private val activeCacheFile = File(filesDir, "feed_cache_v1.json")
    private val scrollPrefs = context.getSharedPreferences("feed_scroll_positions_v1", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    suspend fun load(ownerUid: String): CachedFeedSnapshot? = withContext(Dispatchers.IO) {
        if (ownerUid.isBlank()) return@withContext null
        mutex.withLock {
            readSnapshotLocked(activeCacheFile, ownerUid)?.let { overlayScrollPref(ownerUid, it) }
        }
    }

    suspend fun loadChannel(ownerUid: String, channelGid: String): CachedFeedSnapshot? = withContext(Dispatchers.IO) {
        if (ownerUid.isBlank() || channelGid.isBlank()) return@withContext null
        mutex.withLock {
            val channelSnapshot = readSnapshotLocked(channelFile(ownerUid, channelGid), ownerUid)
            if (channelSnapshot != null && channelSnapshot.selectedChannelGid == channelGid) {
                return@withLock overlayScrollPref(ownerUid, channelSnapshot)
            }
            val active = readSnapshotLocked(activeCacheFile, ownerUid)
            active?.takeIf { it.selectedChannelGid == channelGid }?.let { overlayScrollPref(ownerUid, it) }
        }
    }

    suspend fun save(
        snapshot: CachedFeedSnapshot,
        makeActive: Boolean = true,
    ) = withContext(Dispatchers.IO) {
        if (snapshot.ownerUid.isBlank() || snapshot.posts.isEmpty()) return@withContext
        mutex.withLock {
            val cappedPosts = snapshot.posts.take(MAX_CACHED_POSTS)
            val validGapIds = if (cappedPosts.size >= 2) {
                cappedPosts.dropLast(1).mapTo(HashSet(cappedPosts.size)) { it.id }
            } else {
                emptySet()
            }
            val sanitized = snapshot.copy(
                posts = cappedPosts,
                gaps = snapshot.gaps.filter { it.afterPostId in validGapIds },
                savedAtMillis = System.currentTimeMillis(),
            )
            if (sanitized.selectedChannelGid.isNotBlank()) {
                saveScrollPref(
                    ownerUid = sanitized.ownerUid,
                    channelGid = sanitized.selectedChannelGid,
                    index = sanitized.scrollIndex,
                    offsetPx = sanitized.scrollOffsetPx,
                )
                writeSnapshotLocked(channelFile(sanitized.ownerUid, sanitized.selectedChannelGid), sanitized)
                pruneOldChannelFilesLocked()
            }
            if (makeActive) {
                writeSnapshotLocked(activeCacheFile, sanitized)
            }
        }
    }

    suspend fun updateScrollPosition(
        ownerUid: String,
        channelGid: String,
        index: Int,
        offsetPx: Int,
    ) {
        if (ownerUid.isBlank() || channelGid.isBlank()) return
        saveScrollPref(ownerUid, channelGid, index, offsetPx)
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            scrollPrefs.edit().clear().apply()
            runCatching { File(filesDir, "${activeCacheFile.name}.tmp").delete() }
            runCatching { activeCacheFile.delete() }
            filesDir.listFiles { file ->
                file.name.startsWith(CHANNEL_FILE_PREFIX)
            }?.forEach { file ->
                runCatching { file.delete() }
            }
        }
    }

    private fun scrollPrefKey(ownerUid: String, channelGid: String): String = "${ownerUid}_$channelGid"

    private fun saveScrollPref(ownerUid: String, channelGid: String, index: Int, offsetPx: Int) {
        if (ownerUid.isBlank() || channelGid.isBlank()) return
        scrollPrefs.edit()
            .putString(scrollPrefKey(ownerUid, channelGid), encodeScrollPosition(index, offsetPx))
            .apply()
    }

    private fun readScrollPref(ownerUid: String, channelGid: String): Pair<Int, Int>? {
        if (ownerUid.isBlank() || channelGid.isBlank()) return null
        return decodeScrollPosition(scrollPrefs.getString(scrollPrefKey(ownerUid, channelGid), null))
    }

    private fun overlayScrollPref(ownerUid: String, snapshot: CachedFeedSnapshot): CachedFeedSnapshot {
        val saved = readScrollPref(ownerUid, snapshot.selectedChannelGid) ?: return snapshot
        return if (snapshot.scrollIndex == saved.first && snapshot.scrollOffsetPx == saved.second) {
            snapshot
        } else {
            snapshot.copy(scrollIndex = saved.first, scrollOffsetPx = saved.second)
        }
    }

    private fun channelFile(ownerUid: String, channelGid: String): File {
        val safeUid = ownerUid.replace(SAFE_NAME_REGEX, "_")
        val safeGid = channelGid.replace(SAFE_NAME_REGEX, "_")
        return File(filesDir, "${CHANNEL_FILE_PREFIX}${safeUid}_$safeGid.json")
    }

    private fun readSnapshotLocked(file: File, ownerUid: String): CachedFeedSnapshot? {
        if (!file.exists()) return null
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val parsed = WeiboJson.decodeFromString<CachedFeedSnapshot>(raw)
            parsed.takeIf { it.ownerUid == ownerUid && it.posts.isNotEmpty() }
        }.getOrNull()
    }

    private fun pruneOldChannelFilesLocked() {
        val channelFiles = filesDir.listFiles { file ->
            file.isFile && file.name.startsWith(CHANNEL_FILE_PREFIX) && file.name.endsWith(".json")
        } ?: return
        if (channelFiles.size <= MAX_CHANNEL_FILES) return
        channelFiles
            .sortedByDescending { it.lastModified() }
            .drop(MAX_CHANNEL_FILES)
            .forEach { oldFile -> runCatching { oldFile.delete() } }
    }

    private fun writeSnapshotLocked(targetFile: File, snapshot: CachedFeedSnapshot) {
        runCatching {
            val encoded = WeiboJson.encodeToString(snapshot)
            val tempFile = File(filesDir, "${targetFile.name}.tmp")
            tempFile.writeText(encoded, Charsets.UTF_8)
            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                targetFile.writeText(encoded, Charsets.UTF_8)
                tempFile.delete()
            }
        }
    }

    companion object {
        private const val MAX_CACHED_POSTS = 200
        private const val MAX_CHANNEL_FILES = 8
        private const val CHANNEL_FILE_PREFIX = "feed_channel_"
        private val SAFE_NAME_REGEX = Regex("[^a-zA-Z0-9_-]")

        internal fun encodeScrollPosition(index: Int, offsetPx: Int): String =
            "${index.coerceAtLeast(0)}:${offsetPx.coerceAtLeast(0)}"

        internal fun decodeScrollPosition(raw: String?): Pair<Int, Int>? {
            if (raw.isNullOrBlank()) return null
            val sep = raw.indexOf(':')
            if (sep <= 0 || sep >= raw.lastIndex) return null
            val index = raw.substring(0, sep).toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val offset = raw.substring(sep + 1).toIntOrNull()?.takeIf { it >= 0 } ?: return null
            return index to offset
        }
    }
}
