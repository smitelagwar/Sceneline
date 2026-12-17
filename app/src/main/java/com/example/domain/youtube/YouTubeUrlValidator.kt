package com.example.domain.youtube

import java.net.URI
import java.util.Locale

/**
 * Strict validation and WebView navigation policy for the official YouTube IFrame adapter.
 * Permits official YouTube/Google HTML5 MSE playback resources (including blob:/data: media URIs
 * and Google CDN/consent/player hosts) while strictly blocking cleartext HTTP, file/content/intent
 * schemes, and untrusted third-party hosts.
 */
object YouTubeUrlValidator {

    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

    /**
     * Exact hostnames allowed to be loaded inside the embedded YouTube IFrame WebView.
     */
    private val ALLOWED_EXACT_HOSTS = setOf(
        "com.aistudio.sceneline.kxmrqv",
        "www.youtube.com",
        "youtube.com",
        "m.youtube.com",
        "youtu.be",
        "www.youtube-nocookie.com",
        "youtube-nocookie.com",
        "s.ytimg.com",
        "i.ytimg.com",
        "google.com",
        "www.google.com",
        "play.google.com",
        "accounts.google.com",
        "consent.google.com",
        "www.gstatic.com",
        "gstatic.com",
        "googleads.g.doubleclick.net",
        "jnn-pa.googleapis.com",
        "pagead2.googlesyndication.com",
    )

    /**
     * Trusted YouTube/Google infrastructure suffixes required by the official HTML5 IFrame player
     * (player JS, MSE video chunks, thumbnails, avatars, consent/botguard, and official ad assets).
     */
    private val ALLOWED_HOST_SUFFIXES = listOf(
        ".youtube.com",
        ".youtube-nocookie.com",
        ".youtu.be",
        ".yt.be",
        ".ytimg.com",
        ".ggpht.com",
        ".googlevideo.com",
        ".doubleclick.net",
        ".gstatic.com",
        ".googleapis.com",
        ".google.com",
        ".googlesyndication.com",
        ".googleusercontent.com",
        ".googleadservices.com",
        ".googletagmanager.com",
        ".googletagservices.com",
        ".withgoogle.com",
        ".gvt1.com",
        ".gvt2.com",
        ".2mdn.net",
    )

    /**
     * Permits regional Google country-code domains used by consent/cookie-sync redirects
     * (e.g. google.com.tr, accounts.google.com.tr, www.google.co.uk, accounts.google.de)
     * without matching untrusted lookalike domains (e.g. evil-google.com or google.com.evil.com).
     */
    private val REGIONAL_GOOGLE_HOST_REGEX =
        Regex("^([a-z0-9-]+\\.)*google\\.(com?\\.[a-z]{2}|[a-z]{2,3})$")

    fun isValidVideoId(videoId: String): Boolean = VIDEO_ID_REGEX.matches(videoId)

    /**
     * Canonical HTTPS watch link for external browser / YouTube app fallback.
     */
    fun buildExternalWatchUrl(videoId: String, startSeconds: Int = 0): String? {
        if (!isValidVideoId(videoId)) return null
        val safeStart = startSeconds.coerceAtLeast(0)
        return if (safeStart > 0) {
            "https://www.youtube.com/watch?v=$videoId&t=${safeStart}s"
        } else {
            "https://www.youtube.com/watch?v=$videoId"
        }
    }

    /**
     * Canonical HTTPS Shorts link for vertical 9:16 YouTube Shorts clips.
     */
    fun buildExternalShortsUrl(videoId: String): String? {
        if (!isValidVideoId(videoId)) return null
        return "https://www.youtube.com/shorts/$videoId"
    }

    /**
     * Evaluates whether a top-level (main-frame) URL navigation inside the WebView should be allowed,
     * delegated to the external browser, or blocked outright.
     */
    fun classifyMainFrameNavigation(rawUrl: String?, playerOriginHost: String): NavigationDecision {
        if (rawUrl.isNullOrBlank()) return NavigationDecision.BLOCK
        val trimmed = rawUrl.trim()
        if (trimmed.equals("about:blank", ignoreCase = true)) {
            return NavigationDecision.ALLOW_IN_WEBVIEW
        }
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return NavigationDecision.BLOCK
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return NavigationDecision.BLOCK
        if (scheme != "https") {
            // Never permit http:, javascript:, file:, content:, data:, intent:
            return NavigationDecision.BLOCK
        }
        val host = uri.host?.lowercase(Locale.ROOT) ?: return NavigationDecision.BLOCK
        val path = uri.path.orEmpty()

        // Allow only the local synthetic player origin and official YouTube embed frame URLs inside WebView.
        if (host == playerOriginHost.lowercase(Locale.ROOT)) {
            return NavigationDecision.ALLOW_IN_WEBVIEW
        }
        if ((host == "www.youtube.com" || host == "www.youtube-nocookie.com") &&
            path.startsWith("/embed/")
        ) {
            return NavigationDecision.ALLOW_IN_WEBVIEW
        }

        // Any other HTTPS link (e.g. user tapping YouTube logo, channel, watch page, or official ad CTA)
        // opens externally in the user's browser / YouTube app — never hijack the WebView.
        return NavigationDecision.OPEN_EXTERNALLY
    }

    /**
     * Evaluates child iframe (subframe) navigation so YouTube's internal embed/consent/ad iframes
     * are never hijacked or kicked out to the external browser, while unsafe schemes stay blocked.
     */
    fun isAllowedSubframeNavigation(rawUrl: String?, playerOriginHost: String): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        if (trimmed.equals("about:blank", ignoreCase = true)) return true
        return isAllowedSubresourceUrl(trimmed, playerOriginHost)
    }

    /**
     * Validates subresource requests (scripts, MSE blob: buffers, SVG/image data: URIs,
     * thumbnails, official video chunks, and Google player/ad assets) strictly against
     * safe schemes + YouTube/Google player allowlist.
     */
    fun isAllowedSubresourceUrl(rawUrl: String?, playerOriginHost: String): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        if (trimmed.equals("about:blank", ignoreCase = true)) return true

        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("blob:")) {
            // YouTube HTML5 MSE player uses blob:https://www.youtube.com/... for audio/video playback
            val inner = trimmed.substring(5)
            return isAllowedHttpsUrl(inner, playerOriginHost)
        }
        if (lower.startsWith("data:")) {
            // Permit safe non-HTML/non-JS data URIs (e.g. data:, data:image/..., data:font/..., data:text/css...)
            return lower == "data:," ||
                lower.startsWith("data:image/") ||
                lower.startsWith("data:font/") ||
                lower.startsWith("data:audio/") ||
                lower.startsWith("data:video/") ||
                lower.startsWith("data:text/css") ||
                lower.startsWith("data:application/octet-stream") ||
                lower.startsWith("data:application/font") ||
                lower.startsWith("data:application/x-font")
        }

        return isAllowedHttpsUrl(trimmed, playerOriginHost)
    }

    private fun isAllowedHttpsUrl(rawUrl: String, playerOriginHost: String): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "https") return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (host == playerOriginHost.lowercase(Locale.ROOT)) return true
        if (host in ALLOWED_EXACT_HOSTS) return true
        if (REGIONAL_GOOGLE_HOST_REGEX.matches(host)) return true
        return ALLOWED_HOST_SUFFIXES.any { suffix -> host.endsWith(suffix) }
    }
}

enum class NavigationDecision {
    ALLOW_IN_WEBVIEW,
    OPEN_EXTERNALLY,
    BLOCK,
}
