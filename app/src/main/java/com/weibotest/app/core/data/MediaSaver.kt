package com.weibotest.app.core.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale

object MediaSaver {

    suspend fun saveImageToGallery(
        context: Context,
        okHttpClient: OkHttpClient,
        url: String,
        fallbackUrl: String = "",
        preferredName: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val trimmed = url.trim()
            if (trimmed.isBlank() || trimmed.startsWith("demo://")) {
                error("演示素材无法保存")
            }

            val candidates = buildList {
                add(trimmed)
                val fb = fallbackUrl.trim()
                if (fb.isNotBlank() && fb != trimmed && !fb.startsWith("demo://")) {
                    add(fb)
                }
            }

            var successResponse: Response? = null
            var chosenUrl = trimmed
            var lastError: Throwable? = null
            for (candidate in candidates) {
                try {
                    val req = Request.Builder().url(candidate).get().build()
                    val resp = okHttpClient.newCall(req).execute()
                    if (resp.isSuccessful && resp.body != null) {
                        successResponse = resp
                        chosenUrl = candidate
                        break
                    }
                    val code = resp.code
                    resp.close()
                    lastError = IOException("下载失败 (HTTP $code)")
                } catch (e: Throwable) {
                    lastError = e
                }
            }

            val resp = successResponse ?: throw (lastError ?: IOException("图片下载失败"))
            resp.use { response ->
                val contentType = response.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.lowercase(Locale.US)
                    .orEmpty()
                val (mimeType, ext) = resolveImageMimeAndExt(contentType, chosenUrl)
                val safeStem = sanitizeStem(preferredName).ifBlank { "image" }
                val fileName = "Glance_${System.currentTimeMillis()}_${safeStem}.$ext"

                val resolver = appCtx.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glance")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri: Uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法创建相册文件")
                try {
                    val body = response.body ?: error("响应内容为空")
                    resolver.openOutputStream(uri)?.use { out ->
                        body.byteStream().use { input ->
                            input.copyTo(out)
                        }
                    } ?: error("无法写入相册")

                    val completed = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(uri, completed, null, null)
                } catch (e: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
                "已保存到相册 Pictures/Glance"
            }
        }
    }

    suspend fun saveVideoToGallery(
        context: Context,
        okHttpClient: OkHttpClient,
        url: String,
        preferredName: String = "",
        onRefreshUrl: (suspend () -> String)? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            var targetUrl = url.trim()
            if (targetUrl.isBlank() || targetUrl.startsWith("demo://")) {
                error("当前演示视频无法保存")
            }

            var response = okHttpClient.newCall(Request.Builder().url(targetUrl).get().build()).execute()
            if (!response.isSuccessful && response.code in setOf(403, 404, 410) && onRefreshUrl != null) {
                response.close()
                val refreshed = runCatching { onRefreshUrl() }.getOrNull().orEmpty().trim()
                if (refreshed.isNotBlank() && refreshed != targetUrl && !refreshed.startsWith("demo://")) {
                    targetUrl = refreshed
                    response = okHttpClient.newCall(Request.Builder().url(targetUrl).get().build()).execute()
                } else {
                    error("视频链接已失效 (HTTP ${response.code})")
                }
            }

            if (!response.isSuccessful) {
                val code = response.code
                response.close()
                error("视频下载失败 (HTTP $code)")
            }

            response.use { resp ->
                val rawMime = resp.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.lowercase(Locale.US)
                    .orEmpty()
                val finalPathLower = resp.request.url.encodedPath.lowercase(Locale.US)
                val targetPathLower = targetUrl.substringBefore('?').lowercase(Locale.US)
                val isMov = finalPathLower.endsWith(".mov") || targetPathLower.endsWith(".mov")
                val mimeType = when {
                    rawMime.startsWith("video/") -> rawMime
                    isMov -> "video/quicktime"
                    else -> "video/mp4"
                }
                val ext = when {
                    mimeType.contains("webm") -> "webm"
                    mimeType.contains("quicktime") || isMov -> "mov"
                    else -> "mp4"
                }
                val safeStem = sanitizeStem(preferredName).ifBlank { "video" }
                val fileName = "Glance_${safeStem}_${System.currentTimeMillis()}.$ext"

                val resolver = appCtx.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Glance")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri: Uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法创建视频文件")
                try {
                    val body = resp.body ?: error("视频响应内容为空")
                    resolver.openOutputStream(uri)?.use { out ->
                        body.byteStream().use { input ->
                            input.copyTo(out)
                        }
                    } ?: error("无法写入视频文件")

                    val completed = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(uri, completed, null, null)
                } catch (e: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
                "视频已保存到 Movies/Glance"
            }
        }
    }

    private fun resolveImageMimeAndExt(contentType: String, url: String): Pair<String, String> {
        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return when {
            contentType == "image/gif" || cleanPath.endsWith(".gif") -> "image/gif" to "gif"
            contentType == "image/png" || cleanPath.endsWith(".png") -> "image/png" to "png"
            contentType == "image/webp" || cleanPath.endsWith(".webp") -> "image/webp" to "webp"
            contentType == "image/heic" || cleanPath.endsWith(".heic") -> "image/heic" to "heic"
            else -> "image/jpeg" to "jpg"
        }
    }

    private fun sanitizeStem(raw: String): String {
        return raw.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_').take(24)
    }
}