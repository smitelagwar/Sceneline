package com.example.core.media

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.core.network.NetworkQualityTier
import com.example.domain.youtube.NavigationDecision
import com.example.domain.youtube.YouTubeErrorMapper
import com.example.domain.youtube.YouTubePlayerError
import com.example.domain.youtube.YouTubeUrlValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayInputStream
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.roundToLong

/**
 * Hardened official YouTube IFrame Player API adapter implementing [ScenePlayer].
 *
 * Strictly isolated from offline [Media3ScenePlayer]:
 * - `offlineCapable = false`, `exactClipLoop = false`, `wordTimingAvailable = false`.
 * - Never extracts streams, never downloads YouTube media, never hides ads/controls.
 * - Pauses cleanly on lifecycle pause/stop and resumes the WebView container on ON_RESUME
 *   without auto-starting playback.
 */
class YouTubeScenePlayer(
    private val onOpenExternalUrl: (String) -> Unit = {},
) : ScenePlayer {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var attachedWebView: WebView? = null
    private var retainedWebView: WebView? = null
    private var retainedContextWrapper: MutableContextWrapper? = null
    private var currentSource: SceneMediaSource.YouTubeReference? = null
    private var pendingPreloadWindow: List<YouTubePreloadSpec> = emptyList()
    private var pendingSpeed: Float = 1.0f
    private var pendingMuted: Boolean = false
    private var pendingAutoPlay: Boolean = true
    private var pendingVerticalMode: Boolean = false
    private var isPlayerReady: Boolean = false
    private var hasLoadedHtml: Boolean = false
    private var pendingSwitchAfterReady: Boolean = false
    private var released: Boolean = false
    private val destroyedWebViews: MutableSet<WebView> =
        Collections.newSetFromMap(WeakHashMap())
    private var consecutiveRendererCrashes: Int = 0
    private var safeSingleSlotFallback: Boolean = false
    private var currentNetworkTier: NetworkQualityTier = NetworkQualityTier.BALANCED
    @Volatile
    private var pendingPlayerHtmlBytes: ByteArray = ByteArray(0)
    private var loadSequence: Long = 0L

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _telemetry = MutableStateFlow(YouTubeMediaTelemetry())
    val telemetry: StateFlow<YouTubeMediaTelemetry> = _telemetry.asStateFlow()

    private val _webViewEpoch = MutableStateFlow(0)
    val webViewEpoch: StateFlow<Int> = _webViewEpoch.asStateFlow()

    private val _lastError = MutableStateFlow<YouTubePlayerError?>(null)
    val lastError: StateFlow<YouTubePlayerError?> = _lastError.asStateFlow()

    override var capabilities: PlayerCapabilities = defaultCapabilities(hasLicensedTranscript = false)
        private set

    private val jsBridge = YouTubeJsBridge()

    /**
     * Returns a retained, already-booted [WebView] across top-level tab switches so returning to
     * Sahne Akışı takes <2 ms instead of destroying Chromium and re-downloading YouTube IFrame API.
     * Uses [MutableContextWrapper] so the Activity context is swapped to `applicationContext` while
     * parked (zero Activity leak).
     */
    fun acquireRetainedWebView(context: Context): WebView {
        val existing = retainedWebView
        if (!released && existing != null && existing !in destroyedWebViews) {
            retainedContextWrapper?.baseContext = context
            runCatching { (existing.parent as? ViewGroup)?.removeView(existing) }
            return existing
        }
        val wrapper = MutableContextWrapper(context)
        val created = WebView(wrapper)
        retainedContextWrapper = wrapper
        retainedWebView = created
        return created
    }

    /**
     * Parks the retained [WebView] when leaving the feed tab: pauses all YouTube slots + timers
     * (zero background playback), removes it from its view parent, and swaps the context wrapper
     * to `applicationContext` to guarantee zero Activity retention.
     */
    fun parkRetainedWebView(webView: WebView) {
        runOnMain {
            if (released || webView in destroyedWebViews) {
                safelyDestroyWebView(webView, notifyJsDestroy = true)
                return@runOnMain
            }
            if (retainedWebView === webView) {
                evaluateJsOn(
                    webView,
                    "window.sceneLinePauseAll ? window.sceneLinePauseAll() : (window.sceneLinePause && window.sceneLinePause());",
                )
                runCatching { webView.onPause() }
                runCatching { (webView.parent as? ViewGroup)?.removeView(webView) }
                retainedContextWrapper?.baseContext = webView.context.applicationContext
                _state.update { current ->
                    if (current.phase == PlaybackPhase.PLAYING || current.phase == PlaybackPhase.BUFFERING) {
                        current.copy(phase = PlaybackPhase.PAUSED)
                    } else {
                        current
                    }
                }
            } else {
                detachWebView(webView)
            }
        }
    }

    internal fun hasRetainedWebViewForTest(): Boolean =
        retainedWebView != null && retainedWebView !in destroyedWebViews

    fun attachWebView(webView: WebView) {
        runOnMain {
            if (released || webView in destroyedWebViews) return@runOnMain
            if (attachedWebView === webView) {
                // Re-attaching a parked retained WebView: unfreeze rendering & timers immediately
                // without reloading HTML or restarting the YouTube IFrame API.
                runCatching { webView.onResume() }
                runCatching { webView.resumeTimers() }
                evaluateJsOn(webView, "window.sceneLineResumeHost && window.sceneLineResumeHost();")
                return@runOnMain
            }
            attachedWebView = webView
            hasLoadedHtml = false
            isPlayerReady = false
            pendingSwitchAfterReady = false
            configureHardenedWebView(webView)
            currentSource?.let { loadIntoWebView(webView, it, pendingSpeed, pendingAutoPlay) }
        }
    }

    fun detachWebView(webView: WebView) {
        runOnMain {
            if (attachedWebView === webView) {
                attachedWebView = null
                isPlayerReady = false
                hasLoadedHtml = false
                pendingSwitchAfterReady = false
            }
            if (retainedWebView === webView) {
                retainedWebView = null
                retainedContextWrapper = null
            }
            safelyDestroyWebView(webView, notifyJsDestroy = true)
        }
    }

    /**
     * Updates the `±5` neighboring scene preload window (ordered by proximity: +1, -1, +2, -2, ...).
     * Validated entries are pushed to the multi-slot YouTube deck so upcoming and previous scenes
     * stay hot/warm in memory for zero-delay transitions.
     */
    fun updatePreloadWindow(entries: List<YouTubePreloadSpec>) {
        val sanitized = entries
            .asSequence()
            .filter { YouTubeUrlValidator.isValidVideoId(it.videoId) }
            .map { spec ->
                val safeStart = spec.startSeconds.coerceAtLeast(0)
                val safeEnd = if (spec.endSeconds > safeStart) spec.endSeconds else 0
                val safeKey = sanitizeSceneKey(spec.sceneKey, spec.videoId, safeStart, safeEnd)
                YouTubePreloadSpec(
                    sceneKey = safeKey,
                    videoId = spec.videoId,
                    startSeconds = safeStart,
                    endSeconds = safeEnd,
                )
            }
            .take(MAX_PRELOAD_WINDOW_SIZE)
            .toList()
        pendingPreloadWindow = sanitized
        runOnMain {
            if (isPlayerReady && hasLoadedHtml) {
                pushPreloadWindowToJs(sanitized)
            }
        }
    }

    internal fun lastPreloadWindowForTest(): List<YouTubePreloadSpec> = pendingPreloadWindow

    internal fun isSafeSingleSlotFallbackForTest(): Boolean = safeSingleSlotFallback

    internal fun currentNetworkQualityForTest(): NetworkQualityTier = currentNetworkTier

    internal fun isVerticalModeForTest(): Boolean = pendingVerticalMode

    internal fun isDeckWarmForTest(): Boolean = isPlayerReady && hasLoadedHtml

    /**
     * Switches `#player-deck` between `16:9` cinema mode (`false`) and full-bleed `9:16` vertical
     * Shorts mode (`true`) in <1 ms via CSS class toggle with ZERO iframe reload or detach.
     */
    fun setAspectMode(isVertical: Boolean) {
        pendingVerticalMode = isVertical
        runOnMain {
            if (released || !hasLoadedHtml) return@runOnMain
            evaluateJs("window.sceneLineSetAspectMode && window.sceneLineSetAspectMode($isVertical);")
        }
    }

    /**
     * Dynamically adapts the multi-slot YouTube preload deck budget to live network conditions
     * (`HIGH` Wi-Fi/5G → 5 slots / 3 hot, `BALANCED` 4G → 4 / 2, `DATA_SAVER` → 2 / 1,
     * constrained/emulator/low-RAM/post-crash → `SAFE` 1 / 0) without reloading the WebView.
     */
    fun updateNetworkQuality(tier: NetworkQualityTier) {
        currentNetworkTier = tier
        runOnMain {
            if (released || !hasLoadedHtml) return@runOnMain
            val wv = attachedWebView ?: return@runOnMain
            if (wv in destroyedWebViews) return@runOnMain
            pushDeckBudgetToJs(resolveDeckBudget(wv.context, tier))
        }
    }

    /**
     * Mandatory host lifecycle pause: pauses ALL YouTube deck slots (active + standby pre-warmers)
     * AND freezes WebView timers/rendering so ZERO background audio/video can continue.
     */
    fun onHostPaused() {
        runOnMain {
            evaluateJs("window.sceneLinePauseAll ? window.sceneLinePauseAll() : (window.sceneLinePause && window.sceneLinePause());")
            attachedWebView?.onPause()
            _state.update { current ->
                if (current.phase == PlaybackPhase.PLAYING || current.phase == PlaybackPhase.BUFFERING) {
                    current.copy(phase = PlaybackPhase.PAUSED)
                } else {
                    current
                }
            }
        }
    }

    /**
     * Restores WebView rendering & JS timer scheduling when host returns to foreground
     * WITHOUT automatically starting video playback.
     */
    fun onHostResumed() {
        runOnMain {
            if (released) return@runOnMain
            val wv = attachedWebView ?: return@runOnMain
            if (wv in destroyedWebViews) return@runOnMain
            wv.onResume()
            wv.resumeTimers()
            evaluateJs("window.sceneLineResumeHost && window.sceneLineResumeHost();")
        }
    }

    override fun prepare(source: SceneMediaSource, initialSpeed: Float, autoPlay: Boolean) {
        require(source is SceneMediaSource.YouTubeReference) {
            "YouTubeScenePlayer only supports SceneMediaSource.YouTubeReference."
        }
        val clampedSpeed = initialSpeed.coerceIn(0.5f, 2.0f)
        val previousVideoId = currentSource?.videoId
        currentSource = source
        pendingSpeed = clampedSpeed
        pendingAutoPlay = autoPlay
        capabilities = defaultCapabilities(hasLicensedTranscript = source.hasLicensedTranscript)
        consecutiveRendererCrashes = 0
        _lastError.value = null

        if (!YouTubeUrlValidator.isValidVideoId(source.videoId)) {
            reportError(YouTubeErrorMapper.fromIFrameErrorCode(2), invalidateDeck = false)
            return
        }

        val segmentDurationMs = ((source.endSeconds - source.startSeconds).coerceAtLeast(1)) * 1000L
        val canSwitchInPlace = isPlayerReady && hasLoadedHtml && attachedWebView != null
        val isBootInFlight = !isPlayerReady && hasLoadedHtml && attachedWebView != null && _state.value.phase == PlaybackPhase.LOADING
        val isSameVideo = previousVideoId != null && previousVideoId == source.videoId

        if (canSwitchInPlace) {
            pendingSwitchAfterReady = false
            val nextPhase = when {
                !autoPlay -> PlaybackPhase.READY
                isSameVideo && _state.value.phase == PlaybackPhase.PLAYING -> PlaybackPhase.PLAYING
                else -> PlaybackPhase.BUFFERING
            }
            _state.value = PlayerState(
                phase = nextPhase,
                positionMs = source.startSeconds * 1000L,
                durationMs = segmentDurationMs,
                playbackSpeed = clampedSpeed,
                isMuted = pendingMuted,
                loopBounds = null,
                errorMessage = null,
            )
            runOnMain {
                attachedWebView?.onResume()
                attachedWebView?.resumeTimers()
                val safeKey = sanitizeSceneKey(source.clipId, source.videoId, source.startSeconds, source.endSeconds)
                evaluateJs(
                    "window.sceneLineSetSpeed && window.sceneLineSetSpeed($clampedSpeed);" +
                        "window.sceneLineLoadSegment && window.sceneLineLoadSegment(" +
                        "'${source.videoId}', ${source.startSeconds}, ${source.endSeconds}, $autoPlay, '$safeKey');",
                )
            }
        } else if (isBootInFlight) {
            // IFrame API boot is already in-flight; coalesce to latest target without aborting/restarting loadUrl.
            pendingSwitchAfterReady = true
            _state.value = PlayerState(
                phase = PlaybackPhase.LOADING,
                positionMs = source.startSeconds * 1000L,
                durationMs = segmentDurationMs,
                playbackSpeed = clampedSpeed,
                isMuted = pendingMuted,
                loopBounds = null,
                errorMessage = null,
            )
        } else {
            isPlayerReady = false
            pendingSwitchAfterReady = false
            _state.value = PlayerState(
                phase = PlaybackPhase.LOADING,
                positionMs = source.startSeconds * 1000L,
                durationMs = segmentDurationMs,
                playbackSpeed = clampedSpeed,
                isMuted = pendingMuted,
                loopBounds = null,
                errorMessage = null,
            )
            runOnMain {
                attachedWebView?.let { webView ->
                    loadIntoWebView(webView, source, clampedSpeed, autoPlay)
                }
            }
        }
    }

    fun enablePendingAutoPlay() {
        pendingAutoPlay = true
    }

    override fun play() {
        runOnMain {
            if (!isPlayerReady) return@runOnMain
            attachedWebView?.onResume()
            attachedWebView?.resumeTimers()
            evaluateJs("window.sceneLinePlay && window.sceneLinePlay();")
        }
    }

    override fun pause() {
        runOnMain {
            evaluateJs("window.sceneLinePause && window.sceneLinePause();")
            _state.update { current ->
                if (current.phase == PlaybackPhase.PLAYING || current.phase == PlaybackPhase.BUFFERING) {
                    current.copy(phase = PlaybackPhase.PAUSED)
                } else {
                    current
                }
            }
        }
    }

    override fun togglePlayPause() {
        when (_state.value.phase) {
            PlaybackPhase.PLAYING, PlaybackPhase.BUFFERING -> pause()
            PlaybackPhase.ENDED -> replaySegmentStart()
            else -> play()
        }
    }

    override fun seekTo(positionMs: Long) {
        val sec = (positionMs.coerceAtLeast(0L) / 1000.0)
        runOnMain {
            if (!isPlayerReady) return@runOnMain
            evaluateJs("window.sceneLineSeekTo && window.sceneLineSeekTo($sec);")
            _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        }
    }

    fun replaySegmentStart() {
        val source = currentSource ?: return
        if (!YouTubeUrlValidator.isValidVideoId(source.videoId)) return
        if (_state.value.phase == PlaybackPhase.ERROR || !isPlayerReady || !hasLoadedHtml) {
            prepare(source, initialSpeed = pendingSpeed, autoPlay = true)
            return
        }
        if (attachedWebView != null) {
            runOnMain {
                attachedWebView?.onResume()
                attachedWebView?.resumeTimers()
                val safeKey = sanitizeSceneKey(source.clipId, source.videoId, source.startSeconds, source.endSeconds)
                evaluateJs(
                    "window.sceneLineLoadSegment && window.sceneLineLoadSegment(" +
                        "'${source.videoId}', ${source.startSeconds}, ${source.endSeconds}, true, '$safeKey');",
                )
                _state.update {
                    it.copy(
                        phase = if (it.phase == PlaybackPhase.PLAYING) PlaybackPhase.PLAYING else PlaybackPhase.BUFFERING,
                        positionMs = source.startSeconds * 1000L,
                    )
                }
            }
        } else {
            seekTo(source.startSeconds * 1000L)
            play()
        }
    }

    override fun setSpeed(speed: Float) {
        val safe = speed.coerceIn(0.5f, 2.0f)
        pendingSpeed = safe
        runOnMain {
            evaluateJs("window.sceneLineSetSpeed && window.sceneLineSetSpeed($safe);")
            _state.update { it.copy(playbackSpeed = safe) }
        }
    }

    override fun setMuted(muted: Boolean) {
        pendingMuted = muted
        runOnMain {
            evaluateJs("window.sceneLineSetMuted && window.sceneLineSetMuted($muted);")
            _telemetry.update { it.copy(isMuted = muted) }
            _state.update { it.copy(isMuted = muted) }
        }
    }

    fun toggleMute() {
        setMuted(!_telemetry.value.isMuted)
    }

    fun setPreferredQuality(quality: String) {
        val normalized = quality.trim().lowercase()
        if (normalized !in ALLOWED_QUALITY_TOKENS) return
        runOnMain {
            evaluateJs("window.sceneLineSetQuality && window.sceneLineSetQuality('$normalized');")
            _telemetry.update { it.copy(preferredQuality = normalized) }
        }
    }

    /**
     * Exact millisecond A-B loop is intentionally unsupported on ONLINE_YOUTUBE
     * (official IFrame API is subject to ads and coarse seek boundaries).
     */
    override fun setCueLoop(bounds: CueLoopBounds?) {
        _state.update { it.copy(loopBounds = null) }
    }

    override fun release() {
        released = true
        runOnMain {
            val wv = attachedWebView
            val retained = retainedWebView
            attachedWebView = null
            retainedWebView = null
            retainedContextWrapper = null
            isPlayerReady = false
            hasLoadedHtml = false
            pendingSwitchAfterReady = false
            if (wv != null) {
                safelyDestroyWebView(wv, notifyJsDestroy = true)
            }
            if (retained != null && retained !== wv) {
                safelyDestroyWebView(retained, notifyJsDestroy = true)
            }
            _state.update { it.copy(phase = PlaybackPhase.IDLE, loopBounds = null) }
        }
    }

    /**
     * Exposed internally for deterministic JVM/Robolectric unit tests verifying the IFrame state machine.
     */
    internal fun onBridgeReady() {
        isPlayerReady = true
        hasLoadedHtml = true
        consecutiveRendererCrashes = 0
        _lastError.value = null
        _state.update { current ->
            if (current.phase == PlaybackPhase.LOADING || current.phase == PlaybackPhase.IDLE) {
                current.copy(phase = PlaybackPhase.READY, errorMessage = null)
            } else {
                current
            }
        }
        attachedWebView?.let { wv ->
            if (wv !in destroyedWebViews) {
                pushDeckBudgetToJs(resolveDeckBudget(wv.context, currentNetworkTier))
            }
        }
        evaluateJs("window.sceneLineSetAspectMode && window.sceneLineSetAspectMode($pendingVerticalMode);")
        if (pendingSpeed != 1.0f) {
            evaluateJs("window.sceneLineSetSpeed && window.sceneLineSetSpeed($pendingSpeed);")
        }
        if (pendingMuted) {
            evaluateJs("window.sceneLineSetMuted && window.sceneLineSetMuted(true);")
        }
        val queued = pendingPreloadWindow
        if (queued.isNotEmpty()) {
            pushPreloadWindowToJs(queued)
        }
        if (pendingSwitchAfterReady) {
            pendingSwitchAfterReady = false
            val target = currentSource
            if (target != null && YouTubeUrlValidator.isValidVideoId(target.videoId)) {
                val safeKey = sanitizeSceneKey(target.clipId, target.videoId, target.startSeconds, target.endSeconds)
                evaluateJs(
                    "window.sceneLineLoadSegment && window.sceneLineLoadSegment(" +
                        "'${target.videoId}', ${target.startSeconds}, ${target.endSeconds}, $pendingAutoPlay, '$safeKey');",
                )
            }
        }
    }

    internal fun onBridgeStateChanged(ytStateCode: Int) {
        val mappedPhase = when (ytStateCode) {
            -1 -> PlaybackPhase.READY      // UNSTARTED
            0 -> PlaybackPhase.ENDED       // ENDED
            1 -> PlaybackPhase.PLAYING     // PLAYING
            2 -> PlaybackPhase.PAUSED      // PAUSED
            3 -> PlaybackPhase.BUFFERING   // BUFFERING
            5 -> PlaybackPhase.READY       // VIDEO CUED
            else -> return
        }
        _state.update { it.copy(phase = mappedPhase, errorMessage = null) }
    }

    internal fun onBridgeTimeUpdate(currentSeconds: Double, durationSeconds: Double) {
        if (!currentSeconds.isFinite() || currentSeconds < 0.0) return
        val posMs = (currentSeconds * 1000.0).roundToLong()
        val current = _state.value
        val durMs = if (durationSeconds.isFinite() && durationSeconds > 0.0) {
            (durationSeconds * 1000.0).roundToLong()
        } else {
            current.durationMs
        }
        if (posMs == current.positionMs && durMs == current.durationMs) return
        _state.update { it.copy(positionMs = posMs, durationMs = durMs) }
    }

    internal fun onBridgePlaybackRateChanged(rate: Double) {
        if (!rate.isFinite() || rate < 0.25 || rate > 2.0) return
        _state.update { it.copy(playbackSpeed = rate.toFloat()) }
    }

    internal fun onBridgeQualityChanged(activeQuality: String, availableCsv: String) {
        val cleanActive = activeQuality.trim().lowercase().takeIf { it in ALLOWED_QUALITY_TOKENS } ?: "auto"
        val cleanLevels = availableCsv
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it in ALLOWED_QUALITY_TOKENS && it != "default" && it != "auto" }
            .distinct()
        _telemetry.update { current ->
            current.copy(
                activeQuality = cleanActive,
                availableQualities = if (cleanLevels.isNotEmpty()) cleanLevels else current.availableQualities,
            )
        }
    }

    internal fun onBridgeMuteChanged(muted: Boolean) {
        pendingMuted = muted
        _telemetry.update { it.copy(isMuted = muted) }
        _state.update { it.copy(isMuted = muted) }
    }

    internal fun onBridgeError(errorCode: Int) {
        // Single-video IFrame error (100/101/150/5/2): keep the warm multi-slot deck alive so
        // Retry or Next Scene executes in-place (<150ms) without cold-reloading the WebView.
        reportError(YouTubeErrorMapper.fromIFrameErrorCode(errorCode), invalidateDeck = false)
    }

    internal fun onBridgeApiLoadError(reason: String) {
        reportError(YouTubeErrorMapper.webViewLoadError(detail = reason), invalidateDeck = true)
    }

    fun reportConnectivityLost() {
        pause()
        reportError(YouTubeErrorMapper.connectionLostError(), invalidateDeck = !isPlayerReady)
    }

    fun reportOfflineBeforeLoad() {
        reportError(YouTubeErrorMapper.offlineError(), invalidateDeck = !isPlayerReady)
    }

    private fun reportError(error: YouTubePlayerError, invalidateDeck: Boolean = true) {
        if (invalidateDeck) {
            isPlayerReady = false
            hasLoadedHtml = false
            pendingSwitchAfterReady = false
        }
        _state.update {
            it.copy(
                phase = PlaybackPhase.ERROR,
                errorMessage = error.messageTr,
            )
        }
        _lastError.value = error
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureHardenedWebView(webView: WebView) {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            // Hardened WebView file/scheme rules:
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            @Suppress("DEPRECATION")
            databaseEnabled = false
            @Suppress("DEPRECATION")
            saveFormData = false
            // Allow standard HTTP JS/CSS cache so YouTube player scripts load reliably on mobile data
            // (WebView never downloads or exports YouTube video files)
            cacheMode = WebSettings.LOAD_DEFAULT
            // Initial boot uses autoplay:0; allowing programmatic play lets Next/Replay/Auto-Advance play cleanly
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(false)
            useWideViewPort = true
            loadWithOverviewMode = true
        }

        // Enable cookies + third-party cookies so YouTube's embedded iframe initializes cleanly on Android WebView
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)
        }

        // Keep default View.LAYER_TYPE_NONE: Activity window is already hardware-accelerated,
        // and forcing LAYER_TYPE_HARDWARE allocates an extra FBO texture layer that can crash
        // Chromium's GPU/renderer process (aw_browser_terminator code -1) during video decode.
        // Keep waivedWhenNotVisible = false so sheets/overlays never demote the renderer to WAIVED
        // (LMKD kill target); onHostPaused() still pauses JS/WebView cleanly on ON_PAUSE/ON_STOP.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                webView.setRendererPriorityPolicy(
                    WebView.RENDERER_PRIORITY_IMPORTANT,
                    false,
                )
            }
        }

        webView.setBackgroundColor(android.graphics.Color.parseColor("#0B1018"))
        webView.removeJavascriptInterface(YouTubeIFrameHtmlBuilder.JS_BRIDGE_NAME)
        webView.addJavascriptInterface(jsBridge, YouTubeIFrameHtmlBuilder.JS_BRIDGE_NAME)
        webView.webChromeClient = object : WebChromeClient() {
            override fun getDefaultVideoPoster(): Bitmap = DEFAULT_VIDEO_POSTER
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString()
                // CRITICAL: Do NOT hijack child iframe (subframe) navigations inside YouTube's player!
                if (request != null && !request.isForMainFrame) {
                    return !YouTubeUrlValidator.isAllowedSubframeNavigation(
                        rawUrl = url,
                        playerOriginHost = YouTubeIFrameHtmlBuilder.PLAYER_ORIGIN_HOST,
                    )
                }
                return when (
                    YouTubeUrlValidator.classifyMainFrameNavigation(
                        rawUrl = url,
                        playerOriginHost = YouTubeIFrameHtmlBuilder.PLAYER_ORIGIN_HOST,
                    )
                ) {
                    NavigationDecision.ALLOW_IN_WEBVIEW -> false
                    NavigationDecision.OPEN_EXTERNALLY -> {
                        if (!url.isNullOrBlank()) onOpenExternalUrl(url)
                        true
                    }
                    NavigationDecision.BLOCK -> true
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val uri = request?.url
                val url = uri?.toString()

                // Serve our official IFrame wrapper HTML directly on our synthetic HTTPS origin
                // (WebViewAssetLoader pattern): guarantees a genuine HTTPS origin + Referer header
                // with zero DNS lookup and zero data:text/html interception issues.
                if (uri?.host.equals(YouTubeIFrameHtmlBuilder.PLAYER_ORIGIN_HOST, ignoreCase = true)) {
                    val path = uri?.path.orEmpty()
                    if (path.isEmpty() || path == "/" || path == YouTubeIFrameHtmlBuilder.PLAYER_PAGE_PATH) {
                        val htmlBytes = pendingPlayerHtmlBytes
                        if (htmlBytes.isNotEmpty()) {
                            return WebResourceResponse(
                                "text/html",
                                "UTF-8",
                                200,
                                "OK",
                                mapOf(
                                    "Cache-Control" to "no-store",
                                    "Referrer-Policy" to "strict-origin-when-cross-origin",
                                ),
                                ByteArrayInputStream(htmlBytes),
                            )
                        }
                    }
                    // Never let Chromium perform a DNS lookup on other synthetic-origin paths (e.g. /favicon.ico)
                    return WebResourceResponse(
                        "text/plain",
                        "UTF-8",
                        204,
                        "No Content",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0)),
                    )
                }

                // Defense-in-depth: never block Chromium's internal main-frame data:text/html document load
                if (request?.isForMainFrame == true && url?.startsWith("data:text/html", ignoreCase = true) == true) {
                    return super.shouldInterceptRequest(view, request)
                }

                if (!YouTubeUrlValidator.isAllowedSubresourceUrl(url, YouTubeIFrameHtmlBuilder.PLAYER_ORIGIN_HOST)) {
                    return WebResourceResponse(
                        "text/plain",
                        "UTF-8",
                        403,
                        "Forbidden",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0)),
                    )
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame != true) return
                // Ignore synthetic local origin or cancelled navigation errors
                val host = request.url?.host
                if (host.equals(YouTubeIFrameHtmlBuilder.PLAYER_ORIGIN_HOST, ignoreCase = true)) return
                val errorCode = error?.errorCode ?: WebViewClient.ERROR_UNKNOWN
                if (errorCode == WebViewClient.ERROR_UNKNOWN) return
                val description = error?.description?.toString()
                reportError(YouTubeErrorMapper.webViewLoadError(detail = description, code = errorCode))
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?,
            ) {
                // Never blindly proceed on TLS failure; cancel and surface honest diagnostic error
                handler?.cancel()
                reportError(
                    YouTubeErrorMapper.webViewLoadError(
                        detail = "SSL/TLS doğrulaması başarısız (cihaz tarih/saatini veya ağ bağlantısını kontrol edin)",
                    ),
                )
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.didCrash() ?: true
                } else {
                    true
                }
                return handleRenderProcessGone(view, didCrash)
            }
        }
    }

    /**
     * Handles Chromium renderer process termination gracefully so Android NEVER kills the app process.
     * Destroys the dead WebView and automatically recreates a fresh WebView via [webViewEpoch] up to
     * [MAX_AUTO_RENDERER_RECOVERIES] times before surfacing an honest recoverable error.
     */
    internal fun handleRenderProcessGone(view: WebView?, didCrash: Boolean): Boolean {
        runOnMain {
            if (view != null) {
                if (attachedWebView === view) {
                    attachedWebView = null
                }
                if (retainedWebView === view) {
                    retainedWebView = null
                    retainedContextWrapper = null
                }
                safelyDestroyWebView(view, notifyJsDestroy = false)
            } else {
                attachedWebView = null
                retainedWebView = null
                retainedContextWrapper = null
            }
            isPlayerReady = false
            hasLoadedHtml = false
            pendingSwitchAfterReady = false

            if (released) return@runOnMain

            consecutiveRendererCrashes += 1
            // Permanently latch single-slot safe mode for this session so the replacement WebView
            // never spawns concurrent standby YouTube iframes/decoders after a renderer kill.
            safeSingleSlotFallback = true
            if (consecutiveRendererCrashes <= MAX_AUTO_RENDERER_RECOVERIES) {
                _lastError.value = null
                _state.update { it.copy(phase = PlaybackPhase.LOADING, errorMessage = null) }
                // Unwind Chromium's native onRenderProcessGone JNI callback frame before Compose
                // allocates the replacement WebView host.
                mainHandler.post {
                    if (!released) {
                        _webViewEpoch.update { it + 1 }
                    }
                }
            } else {
                val reason = if (didCrash) {
                    "Video oluşturucu beklenmedik şekilde kapandı (Renderer crash). Tekrar dene veya çevrimdışı sahneye geç."
                } else {
                    "Sistem belleği video oluşturucuyu kapattı. Tekrar dene."
                }
                reportError(YouTubeErrorMapper.webViewLoadError(detail = reason))
            }
        }
        return true
    }

    private fun safelyDestroyWebView(webView: WebView, notifyJsDestroy: Boolean) {
        if (retainedWebView === webView) {
            retainedWebView = null
            retainedContextWrapper = null
        }
        if (!destroyedWebViews.add(webView)) return
        if (notifyJsDestroy) {
            runCatching {
                webView.evaluateJavascript("window.sceneLineDestroy && window.sceneLineDestroy();", null)
            }
        }
        runCatching { webView.stopLoading() }
        runCatching { webView.onPause() }
        if (notifyJsDestroy) {
            runCatching { webView.loadUrl("about:blank") }
        }
        runCatching { webView.removeJavascriptInterface(YouTubeIFrameHtmlBuilder.JS_BRIDGE_NAME) }
        runCatching { webView.webChromeClient = null }
        runCatching { webView.webViewClient = WebViewClient() }
        runCatching { webView.removeAllViews() }
        runCatching { (webView.parent as? ViewGroup)?.removeView(webView) }
        runCatching { webView.destroy() }
    }

    private fun loadIntoWebView(
        webView: WebView,
        source: SceneMediaSource.YouTubeReference,
        speed: Float,
        autoPlay: Boolean,
    ) {
        if (released || webView in destroyedWebViews) return
        val budget = resolveDeckBudget(webView.context, currentNetworkTier)
        val html = YouTubeIFrameHtmlBuilder.build(
            videoId = source.videoId,
            startSeconds = source.startSeconds,
            endSeconds = source.endSeconds,
            initialSpeed = speed,
            autoPlay = autoPlay,
            showNativeControls = false,
            initialSceneKey = source.clipId,
            maxPoolSlots = budget.maxPoolSlots,
            maxHotStandby = budget.maxHotStandby,
            initialPreloadDelayMs = budget.initialPreloadDelayMs,
            standbyStepDelayMs = budget.standbyStepDelayMs,
            initialVerticalMode = pendingVerticalMode,
            initialMuted = pendingMuted,
        )
        pendingPlayerHtmlBytes = html.toByteArray(Charsets.UTF_8)
        loadSequence += 1L
        hasLoadedHtml = true
        webView.onResume()
        webView.resumeTimers()
        // Loading over our intercepted HTTPS synthetic origin gives Chromium a genuine HTTPS document
        // URL & Referer header (prevents Error 153 and avoids data:text/html;base64 quirks entirely).
        webView.loadUrl("${YouTubeIFrameHtmlBuilder.PLAYER_PAGE_URL}?v=$loadSequence")
    }

    internal data class DeckBudget(
        val maxPoolSlots: Int,
        val maxHotStandby: Int,
        val initialPreloadDelayMs: Int,
        val standbyStepDelayMs: Int,
    )

    private fun resolveDeckBudget(
        context: Context,
        tier: NetworkQualityTier = currentNetworkTier,
    ): DeckBudget = resolveDeckBudgetInternal(
        tier = tier,
        constrained = safeSingleSlotFallback || isConstrainedRuntime(context),
        highRam = isHighRamDevice(context),
    )

    internal fun resolveDeckBudgetForTest(
        tier: NetworkQualityTier,
        constrained: Boolean,
        highRam: Boolean,
    ): DeckBudget = resolveDeckBudgetInternal(
        tier = tier,
        constrained = safeSingleSlotFallback || constrained,
        highRam = highRam,
    )

    private fun resolveDeckBudgetInternal(
        tier: NetworkQualityTier,
        constrained: Boolean,
        highRam: Boolean,
    ): DeckBudget {
        if (constrained || tier == NetworkQualityTier.OFFLINE) {
            return DeckBudget(
                maxPoolSlots = YouTubeIFrameHtmlBuilder.SAFE_MAX_POOL_SLOTS,
                maxHotStandby = YouTubeIFrameHtmlBuilder.SAFE_MAX_HOT_STANDBY,
                initialPreloadDelayMs = 700,
                standbyStepDelayMs = 500,
            )
        }
        return when (tier) {
            NetworkQualityTier.DATA_SAVER -> DeckBudget(
                maxPoolSlots = YouTubeIFrameHtmlBuilder.DATA_SAVER_MAX_POOL_SLOTS,
                maxHotStandby = YouTubeIFrameHtmlBuilder.DATA_SAVER_MAX_HOT_STANDBY,
                initialPreloadDelayMs = 550,
                standbyStepDelayMs = 450,
            )
            NetworkQualityTier.BALANCED -> DeckBudget(
                maxPoolSlots = YouTubeIFrameHtmlBuilder.BALANCED_MAX_POOL_SLOTS,
                maxHotStandby = YouTubeIFrameHtmlBuilder.BALANCED_MAX_HOT_STANDBY,
                initialPreloadDelayMs = 280,
                standbyStepDelayMs = 220,
            )
            NetworkQualityTier.HIGH -> if (highRam) {
                DeckBudget(
                    maxPoolSlots = YouTubeIFrameHtmlBuilder.HIGH_MAX_POOL_SLOTS,
                    maxHotStandby = YouTubeIFrameHtmlBuilder.HIGH_MAX_HOT_STANDBY,
                    initialPreloadDelayMs = 180,
                    standbyStepDelayMs = 140,
                )
            } else {
                DeckBudget(
                    maxPoolSlots = YouTubeIFrameHtmlBuilder.BALANCED_MAX_POOL_SLOTS,
                    maxHotStandby = YouTubeIFrameHtmlBuilder.BALANCED_MAX_HOT_STANDBY,
                    initialPreloadDelayMs = 240,
                    standbyStepDelayMs = 180,
                )
            }
            NetworkQualityTier.OFFLINE -> DeckBudget(
                maxPoolSlots = YouTubeIFrameHtmlBuilder.SAFE_MAX_POOL_SLOTS,
                maxHotStandby = YouTubeIFrameHtmlBuilder.SAFE_MAX_HOT_STANDBY,
                initialPreloadDelayMs = 700,
                standbyStepDelayMs = 500,
            )
        }
    }

    private fun pushDeckBudgetToJs(budget: DeckBudget) {
        if (released) return
        evaluateJs(
            "window.sceneLineSetDeckBudget && window.sceneLineSetDeckBudget(" +
                "${budget.maxPoolSlots}, ${budget.maxHotStandby}, " +
                "${budget.initialPreloadDelayMs}, ${budget.standbyStepDelayMs});",
        )
    }

    private fun isConstrainedRuntime(context: Context): Boolean {
        if (isSoftwareEmulatorEnvironment()) return true
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        if (am.isLowRamDevice) return true
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am.getMemoryInfo(memInfo) }
        return memInfo.totalMem in 1L until LOW_RAM_MULTI_SLOT_THRESHOLD_BYTES
    }

    private fun isHighRamDevice(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return true
        if (am.isLowRamDevice) return false
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am.getMemoryInfo(memInfo) }
        return memInfo.totalMem == 0L || memInfo.totalMem >= HIGH_RAM_MULTI_SLOT_THRESHOLD_BYTES
    }

    private fun isSoftwareEmulatorEnvironment(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
        if (fingerprint == "robolectric") return false
        val hardware = Build.HARDWARE.orEmpty().lowercase()
        val model = Build.MODEL.orEmpty().lowercase()
        val product = Build.PRODUCT.orEmpty().lowercase()
        val device = Build.DEVICE.orEmpty().lowercase()
        return hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            hardware.contains("cutf_cvm") ||
            hardware.contains("vsoc") ||
            fingerprint.startsWith("generic") ||
            fingerprint.contains("emulator") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator") ||
            product.contains("vbox86") ||
            device.startsWith("emulator") ||
            device.startsWith("vsoc")
    }

    private fun pushPreloadWindowToJs(entries: List<YouTubePreloadSpec>) {
        if (released) return
        val jsonArray = entries.joinToString(prefix = "[", postfix = "]") { item ->
            "{key:'${item.sceneKey}',videoId:'${item.videoId}',startSec:${item.startSeconds},endSec:${item.endSeconds}}"
        }
        evaluateJs("window.sceneLineSetPreloadWindow && window.sceneLineSetPreloadWindow($jsonArray);")
    }

    private fun sanitizeSceneKey(
        rawKey: String,
        videoId: String,
        startSec: Int,
        endSec: Int,
    ): String {
        val cleaned = rawKey.replace(SCENE_KEY_SANITIZE_REGEX, "")
        return cleaned.ifBlank { "${videoId}_${startSec}_${endSec}" }
    }

    private fun evaluateJs(script: String) {
        val wv = attachedWebView ?: return
        evaluateJsOn(wv, script)
    }

    private fun evaluateJsOn(webView: WebView, script: String) {
        if (webView in destroyedWebViews) return
        runCatching {
            webView.evaluateJavascript(script, null)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    /**
     * Narrow, primitive-typed JS bridge. Exposes ZERO file, DB, token, or navigation methods to WebView.
     */
    private inner class YouTubeJsBridge {
        @JavascriptInterface
        fun onReady() {
            mainHandler.post { onBridgeReady() }
        }

        @JavascriptInterface
        fun onStateChange(stateCode: Int) {
            mainHandler.post { onBridgeStateChanged(stateCode) }
        }

        @JavascriptInterface
        fun onTimeUpdate(currentSeconds: Double, durationSeconds: Double) {
            mainHandler.post { onBridgeTimeUpdate(currentSeconds, durationSeconds) }
        }

        @JavascriptInterface
        fun onPlaybackRateChange(rate: Double) {
            mainHandler.post { onBridgePlaybackRateChanged(rate) }
        }

        @JavascriptInterface
        fun onError(errorCode: Int) {
            mainHandler.post { onBridgeError(errorCode) }
        }

        @JavascriptInterface
        fun onApiLoadError(reason: String) {
            mainHandler.post { onBridgeApiLoadError(reason) }
        }

        @JavascriptInterface
        fun onQualityChange(activeQuality: String, availableCsv: String) {
            mainHandler.post { onBridgeQualityChanged(activeQuality, availableCsv) }
        }

        @JavascriptInterface
        fun onMuteChange(muted: Boolean) {
            mainHandler.post { onBridgeMuteChanged(muted) }
        }
    }

    companion object {
        internal const val MAX_AUTO_RENDERER_RECOVERIES = 2
        internal const val MAX_PRELOAD_WINDOW_SIZE = 12
        private const val LOW_RAM_MULTI_SLOT_THRESHOLD_BYTES = 3_500_000_000L
        private const val HIGH_RAM_MULTI_SLOT_THRESHOLD_BYTES = 5_000_000_000L
        private val SCENE_KEY_SANITIZE_REGEX = Regex("[^A-Za-z0-9_-]")

        private val DEFAULT_VIDEO_POSTER: Bitmap by lazy {
            Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                eraseColor(android.graphics.Color.parseColor("#0B1018"))
            }
        }

        private val ALLOWED_QUALITY_TOKENS = setOf(
            "auto",
            "default",
            "tiny",
            "small",
            "medium",
            "large",
            "hd720",
            "hd1080",
            "hd1440",
            "hd2160",
            "highres",
        )

        fun defaultCapabilities(hasLicensedTranscript: Boolean) = PlayerCapabilities(
            offlineCapable = false,
            exactClipLoop = false,
            wordTimingAvailable = false,
            supportedSpeeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f),
            externalTranscriptAvailable = hasLicensedTranscript,
        )
    }
}

@Immutable
data class YouTubePreloadSpec(
    val sceneKey: String,
    val videoId: String,
    val startSeconds: Int,
    val endSeconds: Int,
)

@Immutable
data class YouTubeMediaTelemetry(
    val isMuted: Boolean = false,
    val activeQuality: String = "auto",
    val preferredQuality: String = "auto",
    val availableQualities: List<String> = emptyList(),
)
