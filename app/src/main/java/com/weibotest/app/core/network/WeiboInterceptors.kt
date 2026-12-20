package com.weibotest.app.core.network

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

sealed class WeiboApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class SessionExpired(message: String = "登录状态已失效，请重新登录") : WeiboApiException(message)
    class RiskControl(message: String = "请求受限或触发微博风控，请稍后再试") : WeiboApiException(message)
    class HttpError(val code: Int, message: String) : WeiboApiException(message)
    class ParseError(message: String, cause: Throwable? = null) : WeiboApiException(message, cause)
    class NetworkError(message: String, cause: Throwable? = null) : WeiboApiException(message, cause)
}

interface TokenCookieProvider {
    fun getCookiesForUrl(url: HttpUrl): List<Cookie>
    fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>)
    fun getXsrfToken(): String?
}

class CookieStoreAdapter(private val cookieStore: CookieStore) : TokenCookieProvider {
    override fun getCookiesForUrl(url: HttpUrl): List<Cookie> = cookieStore.getCookiesForUrl(url)
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) =
        cookieStore.saveFromResponse(url, cookies)

    override fun getXsrfToken(): String? = cookieStore.getXsrfToken()
}

class WeiboCookieJar(private val provider: TokenCookieProvider) : CookieJar {
    override fun loadForRequest(url: HttpUrl): List<Cookie> = provider.getCookiesForUrl(url)

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        provider.saveFromResponse(url, cookies)
    }
}

class WeiboAjaxHeadersInterceptor(
    private val provider: TokenCookieProvider,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()
            .header("User-Agent", WeiboSubdomains.DESKTOP_CHROME_UA)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .header("X-Requested-With", "XMLHttpRequest")

        if (original.header("Origin").isNullOrBlank()) {
            builder.header("Origin", WeiboSubdomains.WEIBO_ORIGIN)
        }

        if (original.header("Referer").isNullOrBlank()) {
            builder.header("Referer", WeiboSubdomains.REFERER_WEIBO_HOME)
        }

        val xsrf = provider.getXsrfToken()
        if (!xsrf.isNullOrBlank() && original.header("X-XSRF-TOKEN").isNullOrBlank()) {
            builder.header("X-XSRF-TOKEN", xsrf)
        }

        return chain.proceed(builder.build())
    }
}

/**
 * Prevents 403 hotlink blocks on sinaimg.cn and Weibo video CDNs.
 */
class MediaHeadersInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()
            .header("User-Agent", WeiboSubdomains.DESKTOP_CHROME_UA)
        if (original.header("Referer").isNullOrBlank()) {
            builder.header("Referer", WeiboSubdomains.REFERER_WEIBO_HOME)
        }
        return chain.proceed(builder.build())
    }
}

/**
 * Retries transient network errors once for idempotent media GET requests.
 */
class MediaRetryInterceptor(private val maxRetries: Int = 1) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var attempt = 0
        while (true) {
            try {
                return chain.proceed(request)
            } catch (e: IOException) {
                if (attempt >= maxRetries || !request.method.equals("GET", ignoreCase = true) || chain.call().isCanceled()) {
                    throw e
                }
                attempt++
            }
        }
    }
}
