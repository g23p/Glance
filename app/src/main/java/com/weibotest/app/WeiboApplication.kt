package com.weibotest.app

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.size.Precision
import com.weibotest.app.core.data.diskCacheLimitMbToBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath
import java.io.File

class WeiboApplication : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    private val imageLoaderMutex = Mutex()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val maxBytes = diskCacheLimitMbToBytes(container.themePreferences.getDiskCacheLimitMbSync())
        return buildImageLoader(context, maxBytes)
    }

    private fun imageCacheDir(context: Context): File = File(context.cacheDir, "image_cache")

    private fun buildImageLoader(context: PlatformContext, maxDiskCacheBytes: Long): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(imageCacheDir(this).toOkioPath())
                    .maxSizeBytes(maxDiskCacheBytes)
                    .build()
            }
            .precision(Precision.INEXACT)
            .crossfade(false)
            .allowRgb565(true)
            .allowHardware(true)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { container.mediaOkHttpClient }))
                add(AnimatedImageDecoder.Factory())
            }
            .build()
    }

    @OptIn(DelicateCoilApi::class)
    suspend fun applyDiskCacheLimitMb(limitMb: Int) = withContext(Dispatchers.IO) {
        imageLoaderMutex.withLock {
            val bytes = diskCacheLimitMbToBytes(limitMb)
            val previous = SingletonImageLoader.get(this@WeiboApplication)
            previous.shutdown()
            val updated = buildImageLoader(this@WeiboApplication, bytes)
            SingletonImageLoader.setUnsafe(updated)
        }
    }

    suspend fun measureImageCacheBytes(): Long = withContext(Dispatchers.IO) {
        runCatching {
            val dir = imageCacheDir(this@WeiboApplication)
            if (!dir.exists()) return@runCatching 0L
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    suspend fun clearImageCache() = withContext(Dispatchers.IO) {
        imageLoaderMutex.withLock {
            val loader = SingletonImageLoader.get(this@WeiboApplication)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
    }
}
