package com.weibotest.app.core.network

import android.content.Context
import android.webkit.CookieManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.weibotest.app.core.model.WeiboJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.Cookie
import okhttp3.HttpUrl
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

private val Context.secureCookieDataStore by preferencesDataStore(name = "weibo_secure_prefs")

@Serializable
data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAt: Long = Long.MAX_VALUE,
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
)

class CookieStore(private val context: Context) {
    private val keyEncryptedCookies = stringPreferencesKey("encrypted_cookies_v1")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // domainKey -> (cookieName -> StoredCookie)
    private val memoryStore = ConcurrentHashMap<String, ConcurrentHashMap<String, StoredCookie>>()

    @Volatile
    private var loaded = false

    suspend fun initialize() {
        if (loaded) return
        val prefs = context.secureCookieDataStore.data.first()
        val encrypted = prefs[keyEncryptedCookies].orEmpty()
        if (encrypted.isNotBlank()) {
            val decrypted = CryptoHelper.decrypt(encrypted)
            if (!decrypted.isNullOrBlank()) {
                try {
                    val map = WeiboJson.decodeFromString<Map<String, List<StoredCookie>>>(decrypted)
                    memoryStore.clear()
                    map.forEach { (domain, cookies) ->
                        val inner = ConcurrentHashMap<String, StoredCookie>()
                        cookies.forEach { inner[it.name] = it }
                        memoryStore[domain] = inner
                    }
                    syncToWebViewCookieManager()
                } catch (_: Exception) {
                    // Corrupted store resets cleanly
                }
            }
        }
        loaded = true
    }

    fun getCookiesForUrl(url: HttpUrl): List<Cookie> {
        val host = url.host.lowercase()
        val now = System.currentTimeMillis()
        val result = linkedMapOf<String, Cookie>()

        memoryStore.forEach { (domain, cookieMap) ->
            if (domainMatches(host, domain)) {
                cookieMap.values.forEach { stored ->
                    if (stored.expiresAt > now) {
                        val builder = Cookie.Builder()
                            .name(stored.name)
                            .value(stored.value)
                            .path(stored.path.ifBlank { "/" })
                            .expiresAt(stored.expiresAt)
                            .domain(domain.trimStart('.'))
                        if (stored.secure) builder.secure()
                        if (stored.httpOnly) builder.httpOnly()
                        result[stored.name] = builder.build()
                    }
                }
            }
        }
        return result.values.toList()
    }

    fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val now = System.currentTimeMillis()
        cookies.forEach { cookie ->
            val domainKey = normalizeDomain(cookie.domain.ifBlank { url.host })
            val bucket = memoryStore.getOrPut(domainKey) { ConcurrentHashMap() }
            if (cookie.expiresAt <= now || cookie.value.isEmpty()) {
                bucket.remove(cookie.name)
            } else {
                bucket[cookie.name] = StoredCookie(
                    name = cookie.name,
                    value = cookie.value,
                    domain = domainKey,
                    path = cookie.path,
                    expiresAt = cookie.expiresAt,
                    secure = cookie.secure,
                    httpOnly = cookie.httpOnly,
                )
            }
        }
        persistAsync()
    }

    fun syncFromWebViewCookieManager(): Boolean {
        val cm = CookieManager.getInstance()
        cm.flush()
        var foundSub = false
        WeiboSubdomains.SYNC_DOMAINS.forEach { domainUrl ->
            val rawHeader = cm.getCookie(domainUrl).orEmpty()
            if (rawHeader.isNotBlank()) {
                val host = extractHost(domainUrl)
                val domainKey = rootDomainForHost(host)
                val bucket = memoryStore.getOrPut(domainKey) { ConcurrentHashMap() }
                rawHeader.split(";").forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val name = pair.substring(0, idx).trim()
                        val value = pair.substring(idx + 1).trim()
                        if (name.isNotEmpty() && value.isNotEmpty()) {
                            if (name == "SUB" && host.endsWith("weibo.com")) {
                                foundSub = true
                            }
                            bucket[name] = StoredCookie(
                                name = name,
                                value = value,
                                domain = domainKey,
                            )
                        }
                    }
                }
            }
        }
        persistAsync()
        return foundSub || hasValidSubCookie()
    }

    fun syncToWebViewCookieManager() {
        try {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            WeiboSubdomains.SYNC_DOMAINS.forEach { domainUrl ->
                val host = extractHost(domainUrl)
                memoryStore.forEach { (domain, bucket) ->
                    if (domainMatches(host, domain)) {
                        bucket.values.forEach { stored ->
                            cm.setCookie(domainUrl, "${stored.name}=${stored.value}; Path=/; Domain=$domain")
                        }
                    }
                }
            }
            cm.flush()
        } catch (_: Exception) {
            // Safe ignore in unit tests where WebView isn't initialized
        }
    }

    fun hasValidSubCookie(): Boolean {
        val sub = findCookieValue(host = "weibo.com", name = "SUB")
        return !sub.isNullOrBlank()
    }

    fun getXsrfToken(): String? {
        val raw = findCookieValue(host = "weibo.com", name = "XSRF-TOKEN") ?: return null
        return try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (_: Exception) {
            raw
        }
    }

    suspend fun clearAll() {
        memoryStore.clear()
        context.secureCookieDataStore.edit { it.remove(keyEncryptedCookies) }
        try {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        } catch (_: Exception) {
        }
    }

    private fun findCookieValue(host: String, name: String): String? {
        val now = System.currentTimeMillis()
        for ((domain, bucket) in memoryStore) {
            if (domainMatches(host, domain)) {
                val found = bucket[name]
                if (found != null && found.expiresAt > now && found.value.isNotBlank()) {
                    return found.value
                }
            }
        }
        return null
    }

    private fun persistAsync() {
        scope.launch {
            val snapshot = memoryStore.mapValues { (_, bucket) -> bucket.values.toList() }
            val json = WeiboJson.encodeToString(snapshot)
            val encrypted = CryptoHelper.encrypt(json)
            context.secureCookieDataStore.edit { prefs ->
                prefs[keyEncryptedCookies] = encrypted
            }
        }
    }

    private fun domainMatches(host: String, domain: String): Boolean {
        val cleanHost = host.lowercase()
        val cleanDomain = domain.lowercase().trimStart('.')
        return cleanHost == cleanDomain || cleanHost.endsWith(".$cleanDomain")
    }

    private fun normalizeDomain(domain: String): String =
        domain.lowercase().trimStart('.')

    private fun rootDomainForHost(host: String): String {
        val clean = host.lowercase()
        return when {
            clean.endsWith("weibo.com") -> "weibo.com"
            clean.endsWith("weibo.cn") -> "weibo.cn"
            else -> clean
        }
    }

    private fun extractHost(url: String): String =
        url.removePrefix("https://").removePrefix("http://").substringBefore('/')
}
