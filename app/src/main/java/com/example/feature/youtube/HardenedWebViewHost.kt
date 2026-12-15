package com.example.feature.youtube

import android.content.Context
import android.view.MotionEvent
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
 * Prevents three common Android Chromium WebView issues inside Compose:
 * 1. Wraps [WebView] inside a dedicated [FrameLayout] so frequent Compose recompositions and
 *    [androidx.compose.runtime.movableContentOf] reparenting (Portrait <-> Fullscreen) never
 *    desynchronize WebView's native layout bounds.
 * 2. Defers [onAttachWebView] (and therefore `loadUrl` / GPU surface allocation) until the
 *    [WebView] is genuinely attached to the Activity Window (`onViewAttachedToWindow` + `post`),
 *    avoiding Chromium renderer crashes (`aw_browser_terminator code -1`) triggered by booting a
 *    player on a detached 0x0 view.
 * 3. When [blockTouchInput] is true (default), blocks native Android touch/focus dispatch from
 *    leaking into the YouTube iframe so YouTube Mobile's built-in center pause (`||`) overlay
 *    never flashes unexpectedly during Compose swipes or taps.
 */
internal class WebViewHostContainer(
    context: Context,
    private val onAttachWebView: (WebView) -> Unit,
    private val onDetachWebView: (WebView) -> Unit,
    webViewFactory: ((Context) -> WebView)? = null,
    private val onReleaseWebView: ((WebView) -> Unit)? = null,
    private val blockTouchInput: Boolean = true,
) : FrameLayout(context) {

    val webView: WebView = (webViewFactory?.invoke(context) ?: WebView(context)).apply {
        runCatching { (parent as? ViewGroup)?.removeView(this) }
        layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        if (blockTouchInput) {
            isClickable = false
            isLongClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
        }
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
        if (blockTouchInput) {
            isClickable = false
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        addView(webView)
        webView.addOnAttachStateChangeListener(attachListener)
        if (webView.isAttachedToWindow) {
            scheduleAttachIfReady()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean =
        if (blockTouchInput) true else super.onInterceptTouchEvent(ev)

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean =
        if (blockTouchInput) false else super.dispatchTouchEvent(ev)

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
    blockTouchInput: Boolean = true,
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
                blockTouchInput = blockTouchInput,
            )
        },
        onRelease = { container ->
            container.releaseHost()
        },
    )
}
