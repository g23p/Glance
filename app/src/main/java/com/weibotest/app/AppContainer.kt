package com.weibotest.app

import android.content.Context
import com.weibotest.app.core.data.EmojiRepository
import com.weibotest.app.core.data.FeedCacheStore
import com.weibotest.app.core.data.SessionManager
import com.weibotest.app.core.data.ThemePreferences
import com.weibotest.app.core.data.WeiboRepository
import com.weibotest.app.core.model.WeiboComment
import com.weibotest.app.core.model.WeiboPost
import com.weibotest.app.core.model.WeiboUser
import com.weibotest.app.core.network.CookieStore
import com.weibotest.app.core.network.CookieStoreAdapter
import com.weibotest.app.core.network.MediaHeadersInterceptor
import com.weibotest.app.core.network.MediaRetryInterceptor
import com.weibotest.app.core.network.WeiboAjaxHeadersInterceptor
import com.weibotest.app.core.network.WeiboApiService
import com.weibotest.app.core.network.WeiboCookieJar
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val cookieStore = CookieStore(appContext)
    private val cookieAdapter = CookieStoreAdapter(cookieStore)

    val ajaxOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(WeiboCookieJar(cookieAdapter))
        .addInterceptor(WeiboAjaxHeadersInterceptor(cookieAdapter))
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            },
        )
        .cookieJar(WeiboCookieJar(cookieAdapter))
        .addInterceptor(MediaHeadersInterceptor())
        .addInterceptor(MediaRetryInterceptor(maxRetries = 1))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val postCache = object : LinkedHashMap<String, WeiboPost>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WeiboPost>?): Boolean {
            return size > 200
        }
    }

    private val commentCache = object : LinkedHashMap<String, WeiboComment>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WeiboComment>?): Boolean {
            return size > 64
        }
    }

    private val userCache = object : LinkedHashMap<String, WeiboUser>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WeiboUser>?): Boolean {
            return size > 64
        }
    }

    fun putCachedPost(post: WeiboPost) {
        synchronized(postCache) {
            postCache[post.id] = post
            if (post.mblogid.isNotBlank()) {
                postCache[post.mblogid] = post
            }
            post.retweetedPost?.let { retweeted ->
                postCache[retweeted.id] = retweeted
                if (retweeted.mblogid.isNotBlank()) {
                    postCache[retweeted.mblogid] = retweeted
                }
            }
        }
    }

    fun getCachedPost(postId: String): WeiboPost? {
        return synchronized(postCache) { postCache[postId] }
    }

    fun putCachedComment(comment: WeiboComment) {
        if (comment.id.isBlank()) return
        synchronized(commentCache) {
            commentCache[comment.id] = comment
        }
    }

    fun getCachedComment(commentId: String): WeiboComment? {
        return synchronized(commentCache) { commentCache[commentId] }
    }

    fun putCachedUser(user: WeiboUser) {
        if (user.id.isBlank() && user.screenName.isBlank()) return
        synchronized(userCache) {
            if (user.id.isNotBlank()) {
                userCache["uid:${user.id}"] = user
            }
            if (user.screenName.isNotBlank()) {
                userCache["name:${user.screenName}"] = user
            }
        }
    }

    fun getCachedUser(uid: String, screenName: String): WeiboUser? {
        return synchronized(userCache) {
            if (uid.isNotBlank()) {
                userCache["uid:$uid"]
            } else if (screenName.isNotBlank()) {
                userCache["name:$screenName"]
            } else {
                null
            }
        }
    }

    fun clearPostCache() {
        synchronized(postCache) {
            postCache.clear()
        }
        synchronized(commentCache) {
            commentCache.clear()
        }
        synchronized(userCache) {
            userCache.clear()
        }
    }

    val feedCacheStore = FeedCacheStore(appContext)
    val apiService = WeiboApiService(ajaxOkHttpClient)
    val emojiRepository = EmojiRepository(appContext, apiService)
    val sessionManager = SessionManager(
        context = appContext,
        cookieStore = cookieStore,
        onClearSession = {
            feedCacheStore.clear()
            clearPostCache()
        },
    )
    val themePreferences = ThemePreferences(appContext)
    val repository = WeiboRepository(apiService, sessionManager)
}
