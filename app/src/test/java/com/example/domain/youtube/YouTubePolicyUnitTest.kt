package com.example.domain.youtube

import com.example.core.media.YouTubeIFrameHtmlBuilder
import com.example.core.model.SceneCue
import com.example.core.model.TimingSource
import com.example.feature.youtube.CueNavigationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubePolicyUnitTest {

    @Test
    fun `videoId validation accepts valid 11-char IDs and rejects XSS or malformed payloads`() {
        assertTrue(YouTubeUrlValidator.isValidVideoId("_cMxraX_5RE"))
        assertTrue(YouTubeUrlValidator.isValidVideoId("R6MlUcmOul8"))
        assertTrue(YouTubeUrlValidator.isValidVideoId("Y-rmzh0PI3c"))
        assertTrue(YouTubeUrlValidator.isValidVideoId("eRsGyueVLvQ"))

        assertFalse(YouTubeUrlValidator.isValidVideoId(""))
        assertFalse(YouTubeUrlValidator.isValidVideoId("short"))
        assertFalse(YouTubeUrlValidator.isValidVideoId("toolongvideoid123"))
        assertFalse(YouTubeUrlValidator.isValidVideoId("abc'alert(1)"))
        assertFalse(YouTubeUrlValidator.isValidVideoId("../../etc/pw"))
        assertFalse(YouTubeUrlValidator.isValidVideoId("abc def ghi"))

        assertEquals(
            "https://www.youtube.com/watch?v=_cMxraX_5RE&t=16s",
            YouTubeUrlValidator.buildExternalWatchUrl("_cMxraX_5RE", 16),
        )
        assertNull(YouTubeUrlValidator.buildExternalWatchUrl("bad<script>", 10))
    }

    @Test
    fun `IFrame HTML enforces Error 153 origin and Referer, keeps official controls, and rejects injection`() {
        val html = YouTubeIFrameHtmlBuilder.build(
            videoId = "_cMxraX_5RE",
            startSeconds = 16,
            endSeconds = 26,
            initialSpeed = 1.0f,
        )

        // Error 153 client identity / Referer requirements
        assertTrue(html.contains("strict-origin-when-cross-origin"))
        assertTrue(html.contains("origin: '${YouTubeIFrameHtmlBuilder.PLAYER_ORIGIN_URL}'"))
        assertTrue(html.contains("widget_referrer: '${YouTubeIFrameHtmlBuilder.PLAYER_BASE_URL}'"))
        assertTrue(html.contains("https://www.youtube.com/iframe_api"))

        // Custom SceneLine player mode: native YouTube chrome/captions off, autoplay on
        assertTrue(html.contains("controls: 0"))
        assertTrue(html.contains("autoplay: 1"))
        assertTrue(html.contains("cc_load_policy: 0"))
        assertTrue(html.contains("iv_load_policy: 3"))
        assertTrue(html.contains("fs: 0"))
        assertTrue(html.contains("disablekb: 1"))
        assertTrue(html.contains("unloadModule('captions')"))
        assertTrue(html.contains("start: 16"))
        assertTrue(html.contains("end: 26"))

        // Optional native-controls / non-autoplay build mode still works when requested
        val nativeHtml = YouTubeIFrameHtmlBuilder.build(
            videoId = "_cMxraX_5RE",
            startSeconds = 16,
            endSeconds = 26,
            initialSpeed = 1.0f,
            autoPlay = false,
            showNativeControls = true,
        )
        assertTrue(nativeHtml.contains("controls: 1"))
        assertTrue(nativeHtml.contains("autoplay: 0"))
        assertTrue(nativeHtml.contains("fs: 1"))

        // Seamless in-place switching, same-video instant seek fast path, & cinema player mute/quality hooks
        assertTrue(html.contains("window.sceneLineLoadSegment"))
        assertTrue(html.contains("var currentVideoId = '_cMxraX_5RE'"))
        assertTrue(html.contains("currentVideoId === videoId"))
        assertTrue(html.contains("ytPlayer.seekTo(s, true)"))
        assertTrue(html.contains("endTriggeredForSegment"))
        assertTrue(html.contains("window.sceneLineSetMuted"))
        assertTrue(html.contains("window.sceneLineSetQuality"))
        assertTrue(html.contains("onPlaybackQualityChange"))
        assertTrue(html.contains("reportQuality"))
        assertTrue(html.contains("ytPlayer.loadVideoById"))
        assertTrue(html.contains("ytPlayer.cueVideoById"))
        assertTrue(html.contains("/^[A-Za-z0-9_-]{11}\$/"))
        assertTrue(html.contains("onApiLoadError"))
        // Multi-slot ±5 + random preloaded YouTube deck & clean cinema framing guarantees
        assertTrue(html.contains("id=\"player-deck\""))
        assertTrue(html.contains("#player-deck.vertical-mode"))
        assertTrue(html.contains("window.sceneLineSetAspectMode"))
        assertTrue(html.contains("class=\"yt-slot active\""))
        val verticalHtml = YouTubeIFrameHtmlBuilder.build(
            videoId = "_cMxraX_5RE",
            startSeconds = 16,
            endSeconds = 26,
            initialVerticalMode = true,
        )
        assertTrue(verticalHtml.contains("id=\"player-deck\" class=\"vertical-mode\""))
        assertTrue(html.contains("width: min(100vw, calc(100vh * 16 / 9));"))
        assertTrue(html.contains("height: min(100vh, calc(100vw * 9 / 16));"))
        assertTrue(html.contains("top: -220px !important;"))
        assertTrue(html.contains("height: calc(100% + 440px) !important;"))
        assertTrue(html.contains("pointer-events: none !important;"))
        assertTrue(html.contains(".yt-slot.active.revealed"))
        assertTrue(html.contains("scheduleSlotReveal"))
        assertTrue(html.contains("revealSlotNow"))
        assertTrue(html.contains("clean.length < 12"))
        assertFalse(nativeHtml.contains("top: -220px !important;"))
        assertTrue(html.contains("MAX_POOL_SLOTS = 3"))
        assertTrue(html.contains("MAX_HOT_STANDBY = 1"))
        assertTrue(html.contains("INITIAL_PRELOAD_DELAY_MS = 320"))
        assertTrue(html.contains("STANDBY_STEP_DELAY_MS = 220"))
        assertTrue(html.contains("window.sceneLineSetDeckBudget"))
        assertTrue(html.contains("trimExcessStandbySlots"))
        assertTrue(html.contains("destroyStandbySlot"))
        assertTrue(html.contains("activePlaybackStarted"))
        assertTrue(html.contains("seenVideoIds"))
        assertTrue(html.contains("visibility: hidden;"))
        assertTrue(html.contains("visibility: visible;"))
        assertFalse(html.contains("will-change: opacity"))
        assertTrue(html.contains("contain: strict;"))
        assertTrue(html.contains("COLD_REVEAL_DELAY_MS = 520"))
        assertTrue(html.contains("HOT_REVEAL_DELAY_MS = 140"))
        assertTrue(html.contains("hideSlotReveal(activeSlot())"))
        assertTrue(html.contains("state === 2 || state === 0"))
        assertTrue(html.contains("var revealThresholdSec = (curSlot && curSlot.warmed) ? 0.22 : 0.60;"))
        assertTrue(html.contains("pState === 1 && t >= segStartSec + revealThresholdSec"))
        assertTrue(html.contains("transition: opacity 95ms"))
        assertTrue(html.contains("lastReportedSec"))
        assertTrue(html.contains("window.sceneLineSetPreloadWindow"))
        assertTrue(html.contains("window.sceneLinePauseAll"))
        assertTrue(html.contains("startSilentWarm"))
        assertTrue(html.contains("rel=\"preconnect\" href=\"https://www.youtube.com\""))

        val fastHtml = YouTubeIFrameHtmlBuilder.build(
            videoId = "_cMxraX_5RE",
            startSeconds = 16,
            endSeconds = 26,
            initialSpeed = 2.0f,
        )
        assertTrue(fastHtml.contains("var targetSpeed = 2.0;"))

        // High-speed Wi-Fi/5G deck budget unlocks 5 slots / 3 hot standby with 180ms/140ms cadence
        val highTierHtml = YouTubeIFrameHtmlBuilder.build(
            videoId = "_cMxraX_5RE",
            startSeconds = 16,
            endSeconds = 26,
            maxPoolSlots = YouTubeIFrameHtmlBuilder.HIGH_MAX_POOL_SLOTS,
            maxHotStandby = YouTubeIFrameHtmlBuilder.HIGH_MAX_HOT_STANDBY,
            initialPreloadDelayMs = 180,
            standbyStepDelayMs = 140,
        )
        assertTrue(highTierHtml.contains("MAX_POOL_SLOTS = 5"))
        assertTrue(highTierHtml.contains("MAX_HOT_STANDBY = 3"))
        assertTrue(highTierHtml.contains("INITIAL_PRELOAD_DELAY_MS = 180"))
        assertTrue(highTierHtml.contains("STANDBY_STEP_DELAY_MS = 140"))

        // Safe single-slot fallback mode (emulators, low-RAM devices, post-crash recovery) keeps clean framing
        val safeHtml = YouTubeIFrameHtmlBuilder.build(
            videoId = "_cMxraX_5RE",
            startSeconds = 16,
            endSeconds = 26,
            maxPoolSlots = YouTubeIFrameHtmlBuilder.SAFE_MAX_POOL_SLOTS,
            maxHotStandby = YouTubeIFrameHtmlBuilder.SAFE_MAX_HOT_STANDBY,
        )
        assertTrue(safeHtml.contains("MAX_POOL_SLOTS = 1"))
        assertTrue(safeHtml.contains("MAX_HOT_STANDBY = 0"))
        assertTrue(safeHtml.contains("top: -220px !important;"))
        assertTrue(safeHtml.contains("height: calc(100% + 440px) !important;"))

        // Prevent fast-load race condition: onYouTubeIframeAPIReady MUST be registered before iframe_api script injection
        val readyIdx = html.indexOf("window.onYouTubeIframeAPIReady")
        val scriptIdx = html.lastIndexOf("https://www.youtube.com/iframe_api")
        assertTrue("onYouTubeIframeAPIReady must be defined before injecting iframe_api", readyIdx in 1 until scriptIdx)

        // Prevent synthetic origin DNS error on /favicon.ico
        assertTrue(html.contains("<link rel=\"icon\" href=\"data:,\" />"))

        // Reject invalid videoId before template interpolation
        var threw = false
        try {
            YouTubeIFrameHtmlBuilder.build("';alert(1);//", 0, 10)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected IllegalArgumentException on malicious videoId", threw)
    }

    @Test
    fun `WebView navigation policy blocks unsafe schemes and delegates external URLs`() {
        val origin = YouTubeIFrameHtmlBuilder.PLAYER_ORIGIN_HOST

        // Allowed in WebView
        assertEquals(
            NavigationDecision.ALLOW_IN_WEBVIEW,
            YouTubeUrlValidator.classifyMainFrameNavigation("https://$origin/", origin),
        )
        assertEquals(
            NavigationDecision.ALLOW_IN_WEBVIEW,
            YouTubeUrlValidator.classifyMainFrameNavigation("https://www.youtube.com/embed/_cMxraX_5RE", origin),
        )

        // Delegated to external browser / YouTube app
        assertEquals(
            NavigationDecision.OPEN_EXTERNALLY,
            YouTubeUrlValidator.classifyMainFrameNavigation("https://www.youtube.com/watch?v=_cMxraX_5RE", origin),
        )
        assertEquals(
            NavigationDecision.OPEN_EXTERNALLY,
            YouTubeUrlValidator.classifyMainFrameNavigation("https://studio.blender.org/", origin),
        )

        // Strictly blocked unsafe or cleartext schemes
        assertEquals(
            NavigationDecision.BLOCK,
            YouTubeUrlValidator.classifyMainFrameNavigation("http://www.youtube.com/embed/_cMxraX_5RE", origin),
        )
        assertEquals(
            NavigationDecision.BLOCK,
            YouTubeUrlValidator.classifyMainFrameNavigation("javascript:alert(1)", origin),
        )
        assertEquals(
            NavigationDecision.BLOCK,
            YouTubeUrlValidator.classifyMainFrameNavigation("file:///etc/passwd", origin),
        )
        assertEquals(
            NavigationDecision.BLOCK,
            YouTubeUrlValidator.classifyMainFrameNavigation("content://com.example.provider/secret", origin),
        )
        assertEquals(
            NavigationDecision.BLOCK,
            YouTubeUrlValidator.classifyMainFrameNavigation("intent://scan/#Intent;end", origin),
        )

        // Subresource allowlist permits official YouTube/Google MSE blob/data/CDN assets and blocks untrusted hosts
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://www.youtube.com/iframe_api", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://s.ytimg.com/yts/jsbin/player.js", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://rr1---sn.googlevideo.com/videoplayback", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://googleads.g.doubleclick.net/pagead/ads", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://play.google.com/log?format=json", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://yt3.googleusercontent.com/avatar.jpg", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://pagead2.googlesyndication.com/pagead/js/r.js", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://www.googletagmanager.com/gtag/js", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://www.google.com.tr/pagead/1p-user-list/", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://accounts.google.com.tr/RotateCookiesPage", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://consent.google.com.tr/m", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://www.google.co.uk/generate_204", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("https://accounts.google.de/ServiceLogin", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("blob:https://www.youtube.com/12345678-1234-1234-1234-1234567890ab", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("data:image/svg+xml;base64,PHN2Zz4=", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubresourceUrl("about:blank", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubframeNavigation("https://www.youtube.com/embed/_cMxraX_5RE", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubframeNavigation("https://accounts.google.com/RotateCookiesPage", origin))
        assertTrue(YouTubeUrlValidator.isAllowedSubframeNavigation("https://accounts.google.com.tr/RotateCookiesPage", origin))
        assertFalse(YouTubeUrlValidator.isAllowedSubframeNavigation("javascript:alert(1)", origin))
        assertFalse(YouTubeUrlValidator.isAllowedSubresourceUrl("data:text/html,<script>alert(1)</script>", origin))
        assertFalse(YouTubeUrlValidator.isAllowedSubresourceUrl("blob:https://evil.example.com/1234", origin))
        assertFalse(YouTubeUrlValidator.isAllowedSubresourceUrl("http://s.ytimg.com/yts/jsbin/player.js", origin))
        assertFalse(YouTubeUrlValidator.isAllowedSubresourceUrl("https://evil.example.com/steal.js", origin))
        assertFalse(YouTubeUrlValidator.isAllowedSubresourceUrl("https://evil-google.com.tr/steal.js", origin))
        assertFalse(YouTubeUrlValidator.isAllowedSubresourceUrl("https://google.com.evil.com/steal.js", origin))
    }

    @Test
    fun `error mapper covers IFrame codes 2, 5, 100, 101, 150, 153 and offline states cleanly`() {
        val e101 = YouTubeErrorMapper.fromIFrameErrorCode(101)
        val e150 = YouTubeErrorMapper.fromIFrameErrorCode(150)
        val e153 = YouTubeErrorMapper.fromIFrameErrorCode(153)
        val e100 = YouTubeErrorMapper.fromIFrameErrorCode(100)
        val e2 = YouTubeErrorMapper.fromIFrameErrorCode(2)
        val e5 = YouTubeErrorMapper.fromIFrameErrorCode(5)
        val offline = YouTubeErrorMapper.offlineError()
        val lost = YouTubeErrorMapper.connectionLostError()

        assertEquals(YouTubeErrorKind.EMBED_DISABLED_BY_OWNER, e101.kind)
        assertEquals(YouTubeErrorKind.EMBED_DISABLED_BY_OWNER, e150.kind)
        assertFalse(e101.canRetryInApp)
        assertTrue(e101.offerExternalWatchLink)

        assertEquals(YouTubeErrorKind.PLAYER_CONFIGURATION_ERROR, e153.kind)
        assertTrue(e153.offerExternalWatchLink)
        assertTrue(e153.titleTr.contains("153"))

        assertEquals(YouTubeErrorKind.VIDEO_NOT_FOUND_OR_PRIVATE, e100.kind)
        assertEquals(YouTubeErrorKind.INVALID_PARAMETER, e2.kind)
        assertEquals(YouTubeErrorKind.HTML5_PLAYER_ERROR, e5.kind)

        assertEquals(YouTubeErrorKind.OFFLINE, offline.kind)
        assertTrue(offline.canRetryInApp)
        assertEquals(YouTubeErrorKind.CONNECTION_LOST, lost.kind)
        assertNotNull(lost.messageTr)
    }

    @Test
    fun `CueNavigationPolicy computes standalone relative clip times from 0-00 and exact cue-to-cue jumps`() {
        // Clip sits at 23:56..24:07 in source YouTube video (11 seconds long)
        val segStartMs = (23 * 60 + 56) * 1_000L // 1_436_000 ms
        val segEndMs = segStartMs + 11_000L      // 1_447_000 ms

        val cues = listOf(
            SceneCue("c1", "clip", 0, segStartMs + 500L, segStartMs + 3_500L, "Hello there.", "Merhaba.", null, TimingSource.MANUAL, null),
            SceneCue("c2", "clip", 1, segStartMs + 4_000L, segStartMs + 7_500L, "How are you?", "Nasılsın?", null, TimingSource.MANUAL, null),
            SceneCue("c3", "clip", 2, segStartMs + 8_000L, segStartMs + 10_800L, "I am fine.", "İyiyim.", null, TimingSource.MANUAL, null),
        )

        // Relative time MUST start at 0:00 and end at 0:11 (NEVER expose 23:56)
        assertEquals(0L, CueNavigationPolicy.relativeClipPositionMs(segStartMs, segStartMs, segEndMs))
        assertEquals("0:00", CueNavigationPolicy.formatRelativeClipTime(0L))
        assertEquals("0:05", CueNavigationPolicy.formatRelativeClipTime(CueNavigationPolicy.relativeClipPositionMs(segStartMs + 5_000L, segStartMs, segEndMs)))
        assertEquals("0:11", CueNavigationPolicy.formatRelativeClipTime(CueNavigationPolicy.relativeClipPositionMs(segEndMs + 4_000L, segStartMs, segEndMs)))
        assertEquals("0:00", CueNavigationPolicy.formatRelativeClipTime(CueNavigationPolicy.relativeClipPositionMs(0L, segStartMs, segEndMs)))

        // Next cue jumps c1 -> c2 -> c3 -> null
        assertEquals(cues[1].startMs, CueNavigationPolicy.nextCueTargetMs(cues, cues[0].startMs + 200L))
        assertEquals(cues[2].startMs, CueNavigationPolicy.nextCueTargetMs(cues, cues[1].startMs + 1_000L))
        assertNull(CueNavigationPolicy.nextCueTargetMs(cues, cues[2].startMs + 100L))

        // Previous cue: >1.2s into c2 restarts c2; <=1.2s into c2 jumps back to c1
        assertEquals(cues[1].startMs, CueNavigationPolicy.previousCueTargetMs(cues, cues[1].startMs + 2_000L, segStartMs))
        assertEquals(cues[0].startMs, CueNavigationPolicy.previousCueTargetMs(cues, cues[1].startMs + 400L, segStartMs))
        assertEquals(cues[0].startMs, CueNavigationPolicy.previousCueTargetMs(cues, cues[0].startMs + 200L, segStartMs))

        // Live scrub cue lookup
        assertEquals("c1", CueNavigationPolicy.cueAtPosition(cues, segStartMs + 100L)?.cueId)
        assertEquals("c2", CueNavigationPolicy.cueAtPosition(cues, segStartMs + 5_000L)?.cueId)
        assertEquals("c2", CueNavigationPolicy.cueAtPosition(cues, segStartMs + 7_700L)?.cueId)
        assertEquals("c3", CueNavigationPolicy.cueAtPosition(cues, segStartMs + 10_000L)?.cueId)
        assertNull(CueNavigationPolicy.cueAtPosition(emptyList(), segStartMs))

        // Quality badges & labels
        assertTrue(CueNavigationPolicy.isHdQuality("hd1080"))
        assertTrue(CueNavigationPolicy.isHdQuality("hd720"))
        assertFalse(CueNavigationPolicy.isHdQuality("medium"))
        assertEquals("1080p HD", CueNavigationPolicy.qualityShortBadge("hd1080"))
        assertEquals("4K", CueNavigationPolicy.qualityShortBadge("hd2160"))
        assertEquals("Otomatik (Önerilen)", CueNavigationPolicy.qualityDisplayLabel("auto"))
    }

    @Test
    fun `UpNextCountdownState formats 3-2-1 ceiling seconds and clamped progress fraction accurately`() {
        val full = com.example.feature.youtube.UpNextCountdownState(
            forSceneId = "s1",
            nextSceneId = "s2",
            nextSceneTitle = "Next Scene",
            nextSceneMetadata = "B1 · 15 sn",
            totalMs = 3_000L,
            remainingMs = 3_000L,
        )
        assertEquals(3, full.remainingSecondsCeil)
        assertEquals(1.0f, full.progressFraction, 0.001f)

        val mid = full.copy(remainingMs = 1_500L)
        assertEquals(2, mid.remainingSecondsCeil)
        assertEquals(0.5f, mid.progressFraction, 0.001f)

        val lastMoment = full.copy(remainingMs = 250L)
        assertEquals(1, lastMoment.remainingSecondsCeil)
        assertTrue(lastMoment.progressFraction in 0.05f..0.12f)
    }
}
