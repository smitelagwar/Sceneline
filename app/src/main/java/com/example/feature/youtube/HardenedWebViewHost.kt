package com.example.feature.youtube

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Container-isolated [WebView] host for Jetpack Compose.
 *
 * Prevents two common Android Chromium WebView crash triggers inside Compose:
 * 1. Wraps [WebView] inside a dedicated [FrameLayout] so frequent Compose recompositions and
 *    [androidx.compose.runtime.movableContentOf] reparenting (Portrait <-> Fullscreen) never
 *    desynchronize WebView's native layout bounds.
 * 2. Defers [onAttachWebView] (and therefore `loadUrl` / GPU surface allocation) until the
 *    [WebView] is genuinely attached to the Activity Window (`onViewAttachedToWindow` + `post`),
 *    avoiding Chromium renderer crashes (`aw_browser_terminator code -1`) triggered by booting a
 *    player on a detached 0x0 view.
 */
internal class WebViewHostContainer(
    context: Context,
    private val onAttachWebView: (WebView) -> Unit,
    private val onDetachWebView: (WebView) -> Unit,
    webViewFactory: ((Context) -> WebView)? = null,
    private val onReleaseWebView: ((WebView) -> Unit)? = null,
) : FrameLayout(context) {

    val webView: WebView = (webViewFactory?.invoke(context) ?: WebView(context)).apply {
        runCatching { (parent as? ViewGroup)?.removeView(this) }
        layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
    }

    private var attachRequested = false
    private var released = false

    private val attachListener = object : OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            scheduleAttachIfReady()
        }

        override fun onViewDetachedFromWindow(v: View) {
            // Do NOT destroy on transient detach (e.g. movableContentOf Portrait <-> Fullscreen move);
            // full teardown or parking is triggered exclusively by AndroidView.onRelease -> releaseHost().
        }
    }

    init {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        clipChildren = true
        clipToPadding = true
        addView(webView)
        webView.addOnAttachStateChangeListener(attachListener)
        if (webView.isAttachedToWindow) {
            scheduleAttachIfReady()
        }
    }

    private fun scheduleAttachIfReady() {
        if (attachRequested || released) return
        attachRequested = true
        webView.post {
            if (!released && webView.isAttachedToWindow) {
                onAttachWebView(webView)
            } else if (!released) {
                attachRequested = false
            }
        }
    }

    fun releaseHost() {
        if (released) return
        released = true
        webView.removeOnAttachStateChangeListener(attachListener)
        removeAllViews()
        val releaseAction = onReleaseWebView ?: onDetachWebView
        releaseAction(webView)
    }
}

@Composable
internal fun HardenedWebViewHost(
    onAttachWebView: (WebView) -> Unit,
    onDetachWebView: (WebView) -> Unit,
    modifier: Modifier = Modifier,
    webViewFactory: ((Context) -> WebView)? = null,
    onReleaseWebView: ((WebView) -> Unit)? = null,
) {
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            WebViewHostContainer(
                context = ctx,
                onAttachWebView = onAttachWebView,
                onDetachWebView = onDetachWebView,
                webViewFactory = webViewFactory,
                onReleaseWebView = onReleaseWebView,
            )
        },
        onRelease = { container ->
            container.releaseHost()
        },
    )
}
