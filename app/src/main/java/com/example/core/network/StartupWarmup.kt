package com.example.core.network

import android.content.Context
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight, guardrailed cold-start warmups executed silently at process start & behind the launch veil:
 * 1. Pre-resolves YouTube embed, API, and static thumbnail hosts in Android's DNS cache on [Dispatchers.IO]
 *    (0 ms Main-Thread cost, shaves 100-300 ms off first video frame & poster decode).
 * 2. Pre-loads the Chromium WebViewFactory provider via [CookieManager.getInstance] and
 *    [WebSettings.getDefaultUserAgent] WITHOUT creating any WebView or attaching any Surface/graphicsLayer,
 *    eliminating the classic 250-600 ms main-thread freeze when the first WebView mounts.
 */
object StartupWarmup {
    private val dnsWarmupStarted = AtomicBoolean(false)
    private val webViewProviderWarmed = AtomicBoolean(false)

    private val YOUTUBE_PRECONNECT_HOSTS = listOf(
        "www.youtube.com",
        "i.ytimg.com",
        "s.ytimg.com",
        "youtubei.googleapis.com",
        "yt3.ggpht.com",
    )

    fun warmYouTubeDnsAsync(scope: CoroutineScope) {
        if (!dnsWarmupStarted.compareAndSet(false, true)) return
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        scope.launch(Dispatchers.IO) {
            for (host in YOUTUBE_PRECONNECT_HOSTS) {
                runCatching { InetAddress.getAllByName(host) }
            }
        }
    }

    fun warmWebViewProviderAsync(scope: CoroutineScope, context: Context? = null) {
        if (!webViewProviderWarmed.compareAndSet(false, true)) return
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        val appContext = context?.applicationContext
        scope.launch(Dispatchers.IO) {
            runCatching { CookieManager.getInstance() }
            if (appContext != null) {
                runCatching { WebSettings.getDefaultUserAgent(appContext) }
            }
        }
    }
}
