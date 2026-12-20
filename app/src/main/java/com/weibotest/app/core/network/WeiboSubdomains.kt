package com.weibotest.app.core.network

object WeiboSubdomains {
    const val DESKTOP_CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    const val WEIBO_ORIGIN = "https://weibo.com"
    const val REFERER_WEIBO_HOME = "https://weibo.com/"
    const val LOGIN_URL = "https://passport.weibo.cn/signin/login"

    val SYNC_DOMAINS: List<String> = listOf(
        "https://weibo.com/",
        "https://www.weibo.com/",
        "https://m.weibo.cn/",
        "https://s.weibo.com/",
        "https://picupload.weibo.com/",
        "https://card.weibo.com/",
        "https://passport.weibo.cn/",
        "https://vote.weibo.com/",
        "https://rm.api.weibo.com/",
    )
}
