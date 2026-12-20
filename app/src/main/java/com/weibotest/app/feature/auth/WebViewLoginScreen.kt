package com.weibotest.app.feature.auth

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.weibotest.app.core.data.SessionManager
import com.weibotest.app.core.model.WeiboJson
import com.weibotest.app.core.network.CookieStore
import com.weibotest.app.core.network.WeiboApiService
import com.weibotest.app.core.network.WeiboSubdomains
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewLoginScreen(
    cookieStore: CookieStore,
    sessionManager: SessionManager,
    apiService: WeiboApiService,
    onLoginSuccess: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var progress by remember { mutableIntStateOf(0) }
    var isSyncing by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun attemptSync(webView: WebView?, manualTrigger: Boolean) {
        if (isSyncing) return
        val hasSub = cookieStore.syncFromWebViewCookieManager()
        if (!hasSub) {
            if (manualTrigger) {
                scope.launch {
                    snackbarHostState.showSnackbar("尚未检测到有效登录 Cookie（SUB），请先完成账号登录")
                }
            }
            return
        }
        isSyncing = true
        val js = """
            (function() {
                try {
                    var cfg = window.${'$'}CONFIG || {};
                    var u = cfg.user || {};
                    var hrefMatch = String(window.location.href || '').match(/\/u\/(\d{5,})/);
                    var uid = String(cfg.uid || u.idstr || u.id || (hrefMatch ? hrefMatch[1] : '') || '');
                    return JSON.stringify({
                        uid: uid,
                        screen_name: String(u.screen_name || ''),
                        avatar: String(u.avatar_large || u.profile_image_url || '')
                    });
                } catch (e) {
                    return '{}';
                }
            })();
        """.trimIndent()

        if (webView != null) {
            webView.evaluateJavascript(js) { rawResult ->
                scope.launch {
                    var uid = ""
                    var screenName = ""
                    var avatar = ""

                    val unquoted = rawResult?.trim()
                        ?.removeSurrounding("\"")
                        ?.replace("\\\"", "\"")
                        ?.replace("\\\\", "\\")
                        .orEmpty()
                    if (unquoted.startsWith("{")) {
                        runCatching {
                            val obj = WeiboJson.parseToJsonElement(unquoted) as? JsonObject
                            uid = obj?.get("uid")?.jsonPrimitive?.content.orEmpty()
                            screenName = obj?.get("screen_name")?.jsonPrimitive?.content.orEmpty()
                            avatar = obj?.get("avatar")?.jsonPrimitive?.content.orEmpty()
                        }
                    }

                    // Fallback: extract UID from raw /ajax/feed/allGroups (never call /ajax/config!)
                    if (uid.isBlank()) {
                        uid = runCatching { apiService.fetchCurrentUid() }.getOrDefault("")
                    }

                    if (uid.isNotBlank() && (screenName.isBlank() || avatar.isBlank())) {
                        runCatching { apiService.getProfileSummary(uid = uid).user }.onSuccess { profileUser ->
                            if (screenName.isBlank()) screenName = profileUser.screenName
                            if (avatar.isBlank()) avatar = profileUser.avatarUrl
                        }
                    }

                    if (uid.isNotBlank()) {
                        sessionManager.completeWebViewLogin(uid, screenName, avatar)
                        isSyncing = false
                        onLoginSuccess()
                    } else {
                        isSyncing = false
                        if (manualTrigger) {
                            snackbarHostState.showSnackbar("已检测到登录态但暂未读取到 UID，请跳转至微博首页后再试")
                        }
                    }
                }
            }
        } else {
            isSyncing = false
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("登录微博") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(
                        enabled = !isSyncing,
                        onClick = { attemptSync(webViewRef, manualTrigger = true) },
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Text("同步状态")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
        ) {
            if (progress in 1..99 || isSyncing) {
                LinearProgressIndicator(
                    progress = { if (isSyncing) 1f else progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            webViewRef = this
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.userAgentString = WeiboSubdomains.DESKTOP_CHROME_UA

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean = false

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    val host = url.orEmpty()
                                    if (host.contains("weibo.com") && !host.contains("passport")) {
                                        attemptSync(view, manualTrigger = false)
                                    }
                                }
                            }
                            loadUrl(WeiboSubdomains.LOGIN_URL)
                        }
                    },
                )
            }
        }
    }
}
