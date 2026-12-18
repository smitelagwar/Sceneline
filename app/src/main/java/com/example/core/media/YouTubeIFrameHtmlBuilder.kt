package com.example.core.media

import com.example.domain.youtube.YouTubeUrlValidator

/**
 * Generates minimal, strictly hardened HTML for the official YouTube IFrame Player API
 * featuring a memory-bounded, multi-slot pre-buffered scene deck (`±5` sliding window).
 *
 * Compliance & real-device reliability guarantees:
 * - Uses 100% official `https://www.youtube.com/iframe_api` and `new YT.Player(...)` instances.
 * - Never downloads, extracts, or stores YouTube media streams to disk.
 * - Valid HTTPS origin + `strict-origin-when-cross-origin` referrer policy prevent Error 153.
 * - Defines `window.onYouTubeIframeAPIReady` BEFORE dynamically injecting `iframe_api`.
 * - Inline `<link rel="icon" href="data:," />` prevents bogus DNS lookups on the synthetic origin.
 * - Strictly validates every `videoId` before interpolation in both Kotlin and JS.
 * - Keeps at most `MAX_POOL_SLOTS = 5` reusable `YT.Player` slots in a stacked DOM deck so
 *   switching to pre-buffered neighboring scenes crossfades in 150ms with zero black flash and
 *   zero iframe teardown/recreation while staying safely within Android MediaCodec limits.
 */
object YouTubeIFrameHtmlBuilder {

    const val PLAYER_ORIGIN_HOST = "com.aistudio.sceneline.kxmrqv"
    const val PLAYER_ORIGIN_URL = "https://$PLAYER_ORIGIN_HOST"
    const val PLAYER_BASE_URL = "$PLAYER_ORIGIN_URL/"
    const val PLAYER_PAGE_PATH = "/player.html"
    const val PLAYER_PAGE_URL = "$PLAYER_ORIGIN_URL$PLAYER_PAGE_PATH"
    const val JS_BRIDGE_NAME = "SceneLineYouTubeBridge"

    const val DEFAULT_MAX_POOL_SLOTS = 3
    const val DEFAULT_MAX_HOT_STANDBY = 1
    const val DATA_SAVER_MAX_POOL_SLOTS = 2
    const val DATA_SAVER_MAX_HOT_STANDBY = 1
    const val BALANCED_MAX_POOL_SLOTS = 4
    const val BALANCED_MAX_HOT_STANDBY = 2
    const val HIGH_MAX_POOL_SLOTS = 5
    const val HIGH_MAX_HOT_STANDBY = 3
    const val MAX_ALLOWED_POOL_SLOTS = 5
    const val SAFE_MAX_POOL_SLOTS = 1
    const val SAFE_MAX_HOT_STANDBY = 0
    const val DEFAULT_INITIAL_PRELOAD_DELAY_MS = 320
    const val DEFAULT_STANDBY_STEP_DELAY_MS = 220

    fun build(
        videoId: String,
        startSeconds: Int,
        endSeconds: Int,
        initialSpeed: Float = 1.0f,
        autoPlay: Boolean = true,
        showNativeControls: Boolean = false,
        initialSceneKey: String = "",
        maxPoolSlots: Int = DEFAULT_MAX_POOL_SLOTS,
        maxHotStandby: Int = DEFAULT_MAX_HOT_STANDBY,
        initialPreloadDelayMs: Int = DEFAULT_INITIAL_PRELOAD_DELAY_MS,
        standbyStepDelayMs: Int = DEFAULT_STANDBY_STEP_DELAY_MS,
        initialVerticalMode: Boolean = false,
        initialMuted: Boolean = false,
    ): String {
        require(YouTubeUrlValidator.isValidVideoId(videoId)) {
            "Invalid YouTube videoId: $videoId"
        }
        val safeStart = startSeconds.coerceAtLeast(0)
        val safeEnd = if (endSeconds > safeStart) endSeconds else 0
        val safeSpeed = initialSpeed.coerceIn(0.5f, 2.0f)
        val safePoolSlots = maxPoolSlots.coerceIn(1, MAX_ALLOWED_POOL_SLOTS)
        val safeHotStandby = maxHotStandby.coerceIn(0, (safePoolSlots - 1).coerceAtLeast(0))
        val safeInitialDelayMs = initialPreloadDelayMs.coerceIn(100, 1500)
        val safeStepDelayMs = standbyStepDelayMs.coerceIn(100, 1200)
        val endParamLine = if (safeEnd > 0) "end: $safeEnd," else ""
        val autoPlayFlag = if (autoPlay) 1 else 0
        val initialMuteFlag = if (initialMuted) 1 else 0
        val controlsFlag = if (showNativeControls) 1 else 0
        val fsFlag = if (showNativeControls) 1 else 0
        val disableKbFlag = if (showNativeControls) 0 else 1
        val sanitizedKey = initialSceneKey
            .replace(Regex("[^A-Za-z0-9_-]"), "")
            .ifBlank { "${videoId}_${safeStart}_${safeEnd}" }

        val slotIframeCss = if (showNativeControls) {
            """
                .yt-slot.active {
                  visibility: visible;
                  opacity: 1;
                  z-index: 2;
                  pointer-events: auto;
                }
                .yt-slot iframe {
                  width: 100%;
                  height: 100%;
                  border: 0;
                }
            """.trimIndent()
        } else {
            """
                .yt-slot.active {
                  visibility: visible;
                  z-index: 2;
                }
                .yt-slot.active.revealed {
                  opacity: 1;
                }
                .yt-slot iframe {
                  position: absolute !important;
                  left: 0 !important;
                  top: -220px !important;
                  width: 100% !important;
                  height: calc(100% + 440px) !important;
                  border: 0 !important;
                  pointer-events: none !important;
                }
            """.trimIndent()
        }

        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              <meta name="referrer" content="strict-origin-when-cross-origin" />
              <link rel="icon" href="data:," />
              <link rel="preconnect" href="https://www.youtube.com" crossorigin />
              <link rel="preconnect" href="https://youtubei.googleapis.com" crossorigin />
              <link rel="preconnect" href="https://i.ytimg.com" crossorigin />
              <link rel="preconnect" href="https://s.ytimg.com" crossorigin />
              <link rel="dns-prefetch" href="https://www.google.com" />
              <link rel="preload" href="https://www.youtube.com/iframe_api" as="script" crossorigin />
              <style>
                html, body {
                  margin: 0;
                  padding: 0;
                  width: 100%;
                  height: 100%;
                  background-color: #0B1018;
                  overflow: hidden;
                  display: flex;
                  align-items: center;
                  justify-content: center;
                  user-select: none;
                  -webkit-user-select: none;
                }
                #player-deck {
                  position: relative;
                  width: min(100vw, calc(100vh * 16 / 9));
                  height: min(100vh, calc(100vw * 9 / 16));
                  background-color: #0B1018;
                  overflow: hidden;
                  contain: strict;
                }
                #player-deck.vertical-mode {
                  width: 100%;
                  height: 100%;
                }
                .yt-slot {
                  position: absolute;
                  top: 0;
                  left: 0;
                  width: 100%;
                  height: 100%;
                  visibility: hidden;
                  opacity: 0;
                  z-index: 1;
                  overflow: hidden;
                  pointer-events: none;
                  background-color: #0B1018;
                  contain: strict;
                  transition: opacity 95ms cubic-bezier(0.2, 0, 0, 1);
                }
                $slotIframeCss
              </style>
            </head>
            <body>
              <div id="player-deck"${if (initialVerticalMode) " class=\"vertical-mode\"" else ""}>
                <div id="slot-0" class="yt-slot active"><div id="player"></div></div>
              </div>
              <script>
                (function() {
                  var MAX_POOL_SLOTS = $safePoolSlots;
                  var MAX_HOT_STANDBY = $safeHotStandby;
                  var INITIAL_PRELOAD_DELAY_MS = $safeInitialDelayMs;
                  var STANDBY_STEP_DELAY_MS = $safeStepDelayMs;
                  var WARM_TIMEOUT_MS = 2400;
                  var COLD_REVEAL_DELAY_MS = 520;
                  var HOT_REVEAL_DELAY_MS = 140;
                  var CLEAN_REVEAL_DELAY_MS = COLD_REVEAL_DELAY_MS;
                  var SHOW_NATIVE_CONTROLS = ${if (showNativeControls) "true" else "false"};

                  var ytPlayer = null;
                  var slots = [];
                  var activeSlotId = 'slot-0';
                  var nextSlotSeq = 1;
                  var warmingSlotId = null;
                  var preloadWindow = [];
                  var preloadTimer = null;
                  var thumbnailCache = {};
                  var hostPaused = false;
                  var globalMuted = ${if (initialMuted) "true" else "false"};
                  var activePlaybackStarted = false;

                  var pollTimer = null;
                  var initTimer = null;
                  var playerReady = false;
                  var targetSpeed = $safeSpeed;
                  var initialAutoPlay = ${if (autoPlay) "true" else "false"};
                  var currentVideoId = '$videoId';
                  var currentSceneKey = '$sanitizedKey';
                  var segStartSec = $safeStart;
                  var segEndSec = $safeEnd;
                  var endTriggeredForSegment = false;
                  var lastReportedSec = -1;
                  var lastReportedDur = -1;

                  function bridge() {
                    return window.$JS_BRIDGE_NAME || null;
                  }

                  function isValidVideoId(vid) {
                    return typeof vid === 'string' && /^[A-Za-z0-9_-]{11}$/.test(vid);
                  }

                  function clearInitTimer() {
                    if (initTimer !== null) {
                      window.clearTimeout(initTimer);
                      initTimer = null;
                    }
                  }

                  function clearPreloadTimer() {
                    if (preloadTimer !== null) {
                      window.clearTimeout(preloadTimer);
                      preloadTimer = null;
                    }
                  }

                  function clearWarmTimer(slot) {
                    if (slot && slot.warmTimer !== null) {
                      window.clearTimeout(slot.warmTimer);
                      slot.warmTimer = null;
                    }
                  }

                  function clearRevealTimer(slot) {
                    if (slot && slot.revealTimer !== null) {
                      window.clearTimeout(slot.revealTimer);
                      slot.revealTimer = null;
                    }
                  }

                  function hideSlotReveal(slot) {
                    if (!slot) return;
                    clearRevealTimer(slot);
                    if (slot.el) slot.el.classList.remove('revealed');
                  }

                  function revealSlotNow(slot) {
                    if (!slot) return;
                    clearRevealTimer(slot);
                    if (slot.id === activeSlotId && slot.el) {
                      slot.el.classList.add('revealed');
                    }
                  }

                  function scheduleSlotReveal(slot, delayMs) {
                    if (!slot || slot.id !== activeSlotId || !slot.el) return;
                    if (SHOW_NATIVE_CONTROLS || slot.el.classList.contains('revealed')) {
                      revealSlotNow(slot);
                      return;
                    }
                    clearRevealTimer(slot);
                    var waitMs = Math.max(0, Number(delayMs) || 0);
                    if (waitMs === 0) {
                      revealSlotNow(slot);
                      return;
                    }
                    slot.revealTimer = window.setTimeout(function() {
                      slot.revealTimer = null;
                      revealSlotNow(slot);
                    }, waitMs);
                  }

                  function findSlotById(id) {
                    for (var i = 0; i < slots.length; i++) {
                      if (slots[i].id === id) return slots[i];
                    }
                    return null;
                  }

                  function activeSlot() {
                    return findSlotById(activeSlotId);
                  }

                  function disableYouTubeCaptions(player) {
                    try {
                      if (player && typeof player.unloadModule === 'function') {
                        player.unloadModule('captions');
                        player.unloadModule('cc');
                      }
                    } catch (_) {}
                  }

                  function reportQuality(player) {
                    try {
                      if (!player) return;
                      var b = bridge();
                      if (!b || typeof b.onQualityChange !== 'function') return;
                      var active = (typeof player.getPlaybackQuality === 'function' && player.getPlaybackQuality()) || 'auto';
                      var levels = (typeof player.getAvailableQualityLevels === 'function' && player.getAvailableQualityLevels()) || [];
                      var csv = Array.isArray(levels) ? levels.join(',') : '';
                      b.onQualityChange(String(active), String(csv));
                    } catch (_) {}
                  }

                  function startPolling() {
                    stopPolling();
                    pollTimer = window.setInterval(function() {
                      if (!ytPlayer || typeof ytPlayer.getCurrentTime !== 'function') return;
                      var b = bridge();
                      if (!b) return;
                      var t = Number(ytPlayer.getCurrentTime()) || 0;
                      var d = Number(ytPlayer.getDuration()) || 0;
                      var curSlot = activeSlot();
                      var pState = (typeof ytPlayer.getPlayerState === 'function') ? Number(ytPlayer.getPlayerState()) : -1;
                      var revealThresholdSec = (curSlot && curSlot.warmed) ? 0.22 : 0.60;
                      if (curSlot && curSlot.el && !curSlot.el.classList.contains('revealed') && pState === 1 && t >= segStartSec + revealThresholdSec) {
                        revealSlotNow(curSlot);
                      }
                      if (Math.abs(t - lastReportedSec) >= 0.04 || Math.abs(d - lastReportedDur) >= 0.5) {
                        lastReportedSec = t;
                        lastReportedDur = d;
                        b.onTimeUpdate(t, d);
                      }
                      if (segEndSec > 0 && t >= segEndSec && !endTriggeredForSegment) {
                        endTriggeredForSegment = true;
                        stopPolling();
                        try {
                          if (typeof ytPlayer.pauseVideo === 'function') ytPlayer.pauseVideo();
                        } catch (_) {}
                        b.onStateChange(0);
                      }
                    }, 100);
                  }

                  function stopPolling() {
                    if (pollTimer !== null) {
                      window.clearInterval(pollTimer);
                      pollTimer = null;
                    }
                  }

                  function prefetchThumbnail(vid) {
                    if (!isValidVideoId(vid) || thumbnailCache[vid]) return;
                    try {
                      var img = new Image();
                      img.decoding = 'async';
                      img.referrerPolicy = 'strict-origin-when-cross-origin';
                      img.src = 'https://i.ytimg.com/vi/' + vid + '/hqdefault.jpg';
                      thumbnailCache[vid] = img;
                    } catch (_) {}
                  }

                  function finishSilentWarm(slot, succeeded) {
                    if (!slot) return;
                    clearWarmTimer(slot);
                    slot.warming = false;
                    if (warmingSlotId === slot.id) warmingSlotId = null;
                    if (slot.id === activeSlotId) return;
                    if (succeeded) {
                      slot.warmed = true;
                    }
                    try {
                      if (slot.player) {
                        if (typeof slot.player.mute === 'function') slot.player.mute();
                        if (typeof slot.player.pauseVideo === 'function') slot.player.pauseVideo();
                        if (succeeded && typeof slot.player.getCurrentTime === 'function' && typeof slot.player.seekTo === 'function') {
                          var ct = Number(slot.player.getCurrentTime()) || 0;
                          if (Math.abs(ct - slot.startSec) > 0.7) {
                            slot.player.seekTo(slot.startSec, true);
                          }
                        }
                      }
                    } catch (_) {}
                    schedulePreloadStep(STANDBY_STEP_DELAY_MS);
                  }

                  function startSilentWarm(slot) {
                    if (!slot || slot.id === activeSlotId || !slot.ready || slot.warmed || slot.warming) return;
                    if (hostPaused || warmingSlotId !== null) return;
                    warmingSlotId = slot.id;
                    slot.warming = true;
                    clearWarmTimer(slot);
                    slot.warmTimer = window.setTimeout(function() {
                      finishSilentWarm(slot, false);
                    }, WARM_TIMEOUT_MS);
                    try {
                      if (typeof slot.player.mute === 'function') slot.player.mute();
                      disableYouTubeCaptions(slot.player);
                      if (typeof slot.player.playVideo === 'function') {
                        slot.player.playVideo();
                      } else {
                        finishSilentWarm(slot, false);
                      }
                    } catch (_) {
                      finishSilentWarm(slot, false);
                    }
                  }

                  function createStandbySlot(item, wantsHot) {
                    if (!window.YT || !window.YT.Player) return null;
                    var deck = document.getElementById('player-deck');
                    if (!deck) return null;
                    var slotId = 'slot-' + (nextSlotSeq++);
                    var innerId = 'player-' + slotId;
                    var wrapper = document.createElement('div');
                    wrapper.id = slotId;
                    wrapper.className = 'yt-slot';
                    var inner = document.createElement('div');
                    inner.id = innerId;
                    wrapper.appendChild(inner);
                    deck.appendChild(wrapper);

                    var slot = {
                      id: slotId,
                      el: wrapper,
                      player: null,
                      ready: false,
                      sceneKey: item.key,
                      videoId: item.videoId,
                      startSec: item.startSec,
                      endSec: item.endSec,
                      wantsHot: Boolean(wantsHot),
                      warming: false,
                      warmed: false,
                      hasPlayed: false,
                      errored: false,
                      warmTimer: null,
                      revealTimer: null,
                      lastUsedAt: 0
                    };
                    slots.push(slot);

                    var vars = {
                      autoplay: 0,
                      mute: 1,
                      controls: $controlsFlag,
                      disablekb: $disableKbFlag,
                      cc_load_policy: 0,
                      iv_load_policy: 3,
                      enablejsapi: 1,
                      playsinline: 1,
                      rel: 0,
                      fs: $fsFlag,
                      start: item.startSec,
                      origin: '$PLAYER_ORIGIN_URL',
                      widget_referrer: '$PLAYER_BASE_URL'
                    };
                    if (item.endSec > item.startSec) {
                      vars.end = item.endSec;
                    }

                    try {
                      slot.player = new YT.Player(innerId, {
                        width: '100%',
                        height: '100%',
                        host: 'https://www.youtube.com',
                        videoId: item.videoId,
                        playerVars: vars,
                        events: {
                          onReady: function(event) {
                            slot.ready = true;
                            try {
                              var iframe = event.target.getIframe && event.target.getIframe();
                              if (iframe) {
                                iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
                              }
                              disableYouTubeCaptions(event.target);
                              if (slot.id === activeSlotId) {
                                ytPlayer = event.target;
                                if (globalMuted && typeof event.target.mute === 'function') event.target.mute();
                                else if (!globalMuted && typeof event.target.unMute === 'function') event.target.unMute();
                                if (targetSpeed !== 1.0 && typeof event.target.setPlaybackRate === 'function') {
                                  event.target.setPlaybackRate(targetSpeed);
                                }
                                if (typeof event.target.playVideo === 'function') event.target.playVideo();
                              } else {
                                if (typeof event.target.mute === 'function') event.target.mute();
                                if (slot.wantsHot && !hostPaused && warmingSlotId === null) {
                                  startSilentWarm(slot);
                                }
                                schedulePreloadStep(STANDBY_STEP_DELAY_MS);
                              }
                            } catch (_) {}
                          },
                          onStateChange: function(event) {
                            handleSlotStateChange(slot, event);
                          },
                          onPlaybackQualityChange: function(event) {
                            if (slot.id === activeSlotId) reportQuality(event.target);
                          },
                          onPlaybackRateChange: function(event) {
                            if (slot.id !== activeSlotId) return;
                            var rate = Number(event.data) || 1.0;
                            var b = bridge();
                            if (b) b.onPlaybackRateChange(rate);
                          },
                          onError: function(event) {
                            slot.errored = true;
                            slot.warmed = false;
                            slot.hasPlayed = false;
                            hideSlotReveal(slot);
                            if (slot.id === activeSlotId) {
                              stopPolling();
                              var code = Number(event.data) || -1;
                              var b = bridge();
                              if (b) b.onError(code);
                            } else {
                              slot.videoId = '';
                              slot.sceneKey = '';
                              finishSilentWarm(slot, false);
                            }
                          }
                        }
                      });
                    } catch (_) {
                      schedulePreloadStep(500);
                    }
                    return slot;
                  }

                  function handleSlotStateChange(slot, event) {
                    var state = Number(event.data);
                    if (slot.id !== activeSlotId) {
                      if (slot.warming && state === 1) {
                        slot.errored = false;
                        finishSilentWarm(slot, true);
                      } else if (state === 1) {
                        // Strict audio/background guard: standby slot must never keep playing
                        try {
                          if (typeof event.target.mute === 'function') event.target.mute();
                          if (typeof event.target.pauseVideo === 'function') event.target.pauseVideo();
                        } catch (_) {}
                      } else if (state === 5 && slot.wantsHot && !slot.warmed && !slot.warming && !slot.errored && !hostPaused) {
                        startSilentWarm(slot);
                      }
                      return;
                    }

                    if (state === 1 || state === 5) {
                      disableYouTubeCaptions(event.target);
                      reportQuality(event.target);
                    }
                    if (state === 1) {
                      var wasAlreadyWarm = Boolean(slot.warmed);
                      slot.errored = false;
                      slot.hasPlayed = true;
                      slot.warmed = true;
                      var isFirstActivePlay = !activePlaybackStarted;
                      activePlaybackStarted = true;
                      scheduleSlotReveal(slot, wasAlreadyWarm ? HOT_REVEAL_DELAY_MS : COLD_REVEAL_DELAY_MS);
                      startPolling();
                      schedulePreloadStep(isFirstActivePlay ? INITIAL_PRELOAD_DELAY_MS : STANDBY_STEP_DELAY_MS);
                    } else {
                      stopPolling();
                      if (!SHOW_NATIVE_CONTROLS && (state === 2 || state === 0)) {
                        hideSlotReveal(slot);
                      }
                    }
                    var b = bridge();
                    if (b) b.onStateChange(state);
                  }

                  function selectStandbyTargets() {
                    var maxStandby = Math.max(0, MAX_POOL_SLOTS - 1);
                    var targets = [];
                    var seenVideoIds = {};
                    seenVideoIds[currentVideoId] = true;
                    for (var i = 0; i < preloadWindow.length; i++) {
                      var item = preloadWindow[i];
                      if (!item || !isValidVideoId(item.videoId)) continue;
                      prefetchThumbnail(item.videoId);
                      if (targets.length >= maxStandby) continue;
                      if (seenVideoIds[item.videoId]) continue;
                      seenVideoIds[item.videoId] = true;
                      targets.push(item);
                    }
                    return targets;
                  }

                  function schedulePreloadStep(delayMs) {
                    if (hostPaused || !playerReady || preloadWindow.length === 0) return;
                    if (preloadTimer !== null) return;
                    var waitMs = Math.max(120, delayMs || STANDBY_STEP_DELAY_MS);
                    preloadTimer = window.setTimeout(function() {
                      preloadTimer = null;
                      pumpPreloadQueue();
                    }, waitMs);
                  }

                  function destroyStandbySlot(slot) {
                    if (!slot || slot.id === activeSlotId) return;
                    clearWarmTimer(slot);
                    clearRevealTimer(slot);
                    if (warmingSlotId === slot.id) warmingSlotId = null;
                    try {
                      if (slot.player && typeof slot.player.pauseVideo === 'function') slot.player.pauseVideo();
                      if (slot.player && typeof slot.player.destroy === 'function') slot.player.destroy();
                    } catch (_) {}
                    try {
                      if (slot.el && slot.el.parentNode) slot.el.parentNode.removeChild(slot.el);
                    } catch (_) {}
                    for (var i = slots.length - 1; i >= 0; i--) {
                      if (slots[i].id === slot.id) {
                        slots.splice(i, 1);
                        break;
                      }
                    }
                  }

                  function trimExcessStandbySlots() {
                    while (slots.length > MAX_POOL_SLOTS) {
                      var victim = null;
                      for (var i = 0; i < slots.length; i++) {
                        var cand = slots[i];
                        if (cand.id === activeSlotId || cand.warming) continue;
                        if (!victim || cand.lastUsedAt < victim.lastUsedAt) {
                          victim = cand;
                        }
                      }
                      if (!victim) break;
                      destroyStandbySlot(victim);
                    }
                  }

                  function pumpPreloadQueue() {
                    if (hostPaused || !playerReady || preloadWindow.length === 0) return;
                    trimExcessStandbySlots();
                    var targets = selectStandbyTargets();
                    if (MAX_POOL_SLOTS <= 1 || !activePlaybackStarted || targets.length === 0) return;

                    var targetVideoSet = {};
                    var hotVideoSet = {};
                    for (var k = 0; k < targets.length; k++) {
                      targetVideoSet[targets[k].videoId] = true;
                      if (k < MAX_HOT_STANDBY) {
                        hotVideoSet[targets[k].videoId] = true;
                      }
                    }

                    // Sync wantsHot flags so demoted slots never steal decoder cycles
                    for (var fIdx = 0; fIdx < slots.length; fIdx++) {
                      var fSlot = slots[fIdx];
                      if (fSlot.id !== activeSlotId) {
                        fSlot.wantsHot = Boolean(hotVideoSet[fSlot.videoId]);
                      }
                    }

                    // 1) Strictly 1-at-a-time serial silent warming for top-priority hot standby targets (Rule #8 crash-safe)
                    if (warmingSlotId === null) {
                      for (var h = 0; h < targets.length && h < MAX_HOT_STANDBY; h++) {
                        var hotTarget = targets[h];
                        var startedWarm = false;
                        for (var sIdx = 0; sIdx < slots.length; sIdx++) {
                          var st = slots[sIdx];
                          if (st.id === activeSlotId) continue;
                          if (st.videoId === hotTarget.videoId && st.ready && !st.warmed && !st.warming) {
                            startSilentWarm(st);
                            startedWarm = true;
                            break;
                          }
                        }
                        if (startedWarm) break;
                      }
                    }

                    // 2) Materialize or recycle ONE missing standby iframe shell (autoplay:0, zero extra video decoder)
                    var hasMoreMissing = false;
                    var materializedOne = false;
                    for (var tIdx = 0; tIdx < targets.length; tIdx++) {
                      var item = targets[tIdx];
                      var isHot = tIdx < MAX_HOT_STANDBY;
                      var exists = false;
                      for (var eIdx = 0; eIdx < slots.length; eIdx++) {
                        var ex = slots[eIdx];
                        if (ex.id !== activeSlotId && ex.videoId === item.videoId) {
                          exists = true;
                          break;
                        }
                      }
                      if (exists) continue;
                      if (materializedOne) {
                        hasMoreMissing = true;
                        break;
                      }

                      if (slots.length < MAX_POOL_SLOTS) {
                        createStandbySlot(item, isHot);
                        materializedOne = true;
                        continue;
                      }

                      // Recycle the standby slot outside the active standby videoId set (oldest first)
                      var victim = null;
                      for (var vIdx = 0; vIdx < slots.length; vIdx++) {
                        var cand = slots[vIdx];
                        if (cand.id === activeSlotId || cand.warming) continue;
                        if (!targetVideoSet[cand.videoId]) {
                          if (!victim || cand.lastUsedAt < victim.lastUsedAt) {
                            victim = cand;
                          }
                        }
                      }
                      if (victim && victim.ready && victim.player) {
                        victim.sceneKey = item.key;
                        victim.videoId = item.videoId;
                        victim.startSec = item.startSec;
                        victim.endSec = item.endSec;
                        victim.wantsHot = isHot;
                        victim.warmed = false;
                        victim.hasPlayed = false;
                        victim.errored = false;
                        victim.warming = false;
                        clearWarmTimer(victim);
                        try {
                          if (typeof victim.player.mute === 'function') victim.player.mute();
                          var cuePayload = { videoId: item.videoId, startSeconds: item.startSec };
                          if (item.endSec > item.startSec) cuePayload.endSeconds = item.endSec;
                          if (typeof victim.player.cueVideoById === 'function') {
                            victim.player.cueVideoById(cuePayload);
                          }
                        } catch (_) {}
                        materializedOne = true;
                      }
                    }

                    if (materializedOne || hasMoreMissing) {
                      schedulePreloadStep(STANDBY_STEP_DELAY_MS);
                    }
                  }

                  function createPlayer() {
                    if (ytPlayer) return;
                    var slot0El = document.getElementById('slot-0');
                    var slot0 = {
                      id: 'slot-0',
                      el: slot0El,
                      player: null,
                      ready: false,
                      sceneKey: currentSceneKey,
                      videoId: '$videoId',
                      startSec: $safeStart,
                      endSec: $safeEnd,
                      wantsHot: false,
                      warming: false,
                      warmed: false,
                      hasPlayed: false,
                      errored: false,
                      warmTimer: null,
                      revealTimer: null,
                      lastUsedAt: Date.now()
                    };
                    slots.push(slot0);
                    activeSlotId = 'slot-0';

                    try {
                      ytPlayer = new YT.Player('player', {
                        width: '100%',
                        height: '100%',
                        host: 'https://www.youtube.com',
                        videoId: '$videoId',
                        playerVars: {
                          autoplay: $autoPlayFlag,
                          mute: $initialMuteFlag,
                          controls: $controlsFlag,
                          disablekb: $disableKbFlag,
                          cc_load_policy: 0,
                          iv_load_policy: 3,
                          enablejsapi: 1,
                          playsinline: 1,
                          rel: 0,
                          fs: $fsFlag,
                          start: $safeStart,
                          $endParamLine
                          origin: '$PLAYER_ORIGIN_URL',
                          widget_referrer: '$PLAYER_BASE_URL'
                        },
                        events: {
                          onReady: function(event) {
                            slot0.ready = true;
                            slot0.player = event.target;
                            playerReady = true;
                            clearInitTimer();
                            try {
                              var iframe = event.target.getIframe && event.target.getIframe();
                              if (iframe) {
                                iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
                              }
                              disableYouTubeCaptions(event.target);
                              reportQuality(event.target);
                              if (targetSpeed !== 1.0 && typeof event.target.setPlaybackRate === 'function') {
                                event.target.setPlaybackRate(targetSpeed);
                              }
                              if (initialAutoPlay && typeof event.target.playVideo === 'function') {
                                event.target.playVideo();
                              } else if (SHOW_NATIVE_CONTROLS) {
                                revealSlotNow(slot0);
                              }
                            } catch (_) {}
                            var b = bridge();
                            if (b) b.onReady();
                            if (!initialAutoPlay) {
                              activePlaybackStarted = true;
                              schedulePreloadStep(INITIAL_PRELOAD_DELAY_MS);
                            }
                          },
                          onStateChange: function(event) {
                            handleSlotStateChange(slot0, event);
                          },
                          onPlaybackQualityChange: function(event) {
                            if (slot0.id === activeSlotId) reportQuality(event.target);
                          },
                          onPlaybackRateChange: function(event) {
                            if (slot0.id !== activeSlotId) return;
                            var rate = Number(event.data) || 1.0;
                            var b = bridge();
                            if (b) b.onPlaybackRateChange(rate);
                          },
                          onError: function(event) {
                            clearInitTimer();
                            slot0.errored = true;
                            slot0.warmed = false;
                            slot0.hasPlayed = false;
                            hideSlotReveal(slot0);
                            if (slot0.id === activeSlotId) {
                              stopPolling();
                              var code = Number(event.data) || -1;
                              var b = bridge();
                              if (b) b.onError(code);
                            } else {
                              slot0.videoId = '';
                              slot0.sceneKey = '';
                              finishSilentWarm(slot0, false);
                            }
                          }
                        }
                      });
                      slot0.player = ytPlayer;
                    } catch (e) {
                      clearInitTimer();
                      var b = bridge();
                      if (b) b.onError(5);
                    }
                  }

                  window.onYouTubeIframeAPIReady = function() {
                    createPlayer();
                  };

                  window.sceneLineSetAspectMode = function(isVertical) {
                    var deck = document.getElementById('player-deck');
                    if (!deck) return;
                    if (isVertical) {
                      deck.classList.add('vertical-mode');
                    } else {
                      deck.classList.remove('vertical-mode');
                    }
                  };

                  window.sceneLineSetDeckBudget = function(poolSlots, hotStandby, initDelayMs, stepDelayMs) {
                    var nextPool = Math.max(1, Math.min($MAX_ALLOWED_POOL_SLOTS, Math.floor(Number(poolSlots) || 1)));
                    var nextHot = Math.max(0, Math.min(nextPool - 1, Math.floor(Number(hotStandby) || 0)));
                    var nextInit = Math.max(100, Math.min(1500, Math.floor(Number(initDelayMs) || INITIAL_PRELOAD_DELAY_MS)));
                    var nextStep = Math.max(100, Math.min(1200, Math.floor(Number(stepDelayMs) || STANDBY_STEP_DELAY_MS)));
                    MAX_POOL_SLOTS = nextPool;
                    MAX_HOT_STANDBY = nextHot;
                    INITIAL_PRELOAD_DELAY_MS = nextInit;
                    STANDBY_STEP_DELAY_MS = nextStep;
                    trimExcessStandbySlots();
                    if (activePlaybackStarted && !hostPaused && MAX_POOL_SLOTS > 1 && preloadWindow.length > 0) {
                      clearPreloadTimer();
                      schedulePreloadStep(STANDBY_STEP_DELAY_MS);
                    }
                  };

                  window.sceneLineSetPreloadWindow = function(entries) {
                    if (!Array.isArray(entries)) return;
                    var clean = [];
                    for (var i = 0; i < entries.length && clean.length < 12; i++) {
                      var item = entries[i];
                      if (!item || !isValidVideoId(item.videoId)) continue;
                      var s = Math.max(0, Math.floor(Number(item.startSec) || 0));
                      var e = Math.floor(Number(item.endSec) || 0);
                      var key = (typeof item.key === 'string' && item.key.length > 0)
                        ? item.key
                        : (item.videoId + '_' + s + '_' + e);
                      clean.push({ key: key, videoId: item.videoId, startSec: s, endSec: e > s ? e : 0 });
                    }
                    preloadWindow = clean;
                    if (activePlaybackStarted && !hostPaused) {
                      clearPreloadTimer();
                      schedulePreloadStep(Math.min(180, STANDBY_STEP_DELAY_MS));
                    } else {
                      schedulePreloadStep(INITIAL_PRELOAD_DELAY_MS);
                    }
                  };

                  window.sceneLinePlay = function() {
                    hostPaused = false;
                    endTriggeredForSegment = false;
                    if (ytPlayer && typeof ytPlayer.playVideo === 'function') {
                      disableYouTubeCaptions(ytPlayer);
                      if (!globalMuted && typeof ytPlayer.unMute === 'function') ytPlayer.unMute();
                      if (segEndSec > segStartSec && typeof ytPlayer.getCurrentTime === 'function' && typeof ytPlayer.seekTo === 'function') {
                        var nowSec = Number(ytPlayer.getCurrentTime()) || 0;
                        if (nowSec >= segEndSec - 0.35 || nowSec < segStartSec - 0.5) {
                          ytPlayer.seekTo(segStartSec, true);
                        }
                      }
                      ytPlayer.playVideo();
                      if (typeof ytPlayer.getPlayerState === 'function' && ytPlayer.getPlayerState() === 1) {
                        var curSlot = activeSlot();
                        if (curSlot) scheduleSlotReveal(curSlot, 0);
                        startPolling();
                      }
                    }
                  };
                  window.sceneLinePause = function() {
                    if (!SHOW_NATIVE_CONTROLS) {
                      hideSlotReveal(activeSlot());
                    }
                    if (ytPlayer && typeof ytPlayer.pauseVideo === 'function') ytPlayer.pauseVideo();
                  };
                  window.sceneLinePauseAll = function() {
                    hostPaused = true;
                    clearPreloadTimer();
                    stopPolling();
                    warmingSlotId = null;
                    for (var i = 0; i < slots.length; i++) {
                      var sl = slots[i];
                      clearWarmTimer(sl);
                      sl.warming = false;
                      try {
                        if (sl.player && typeof sl.player.pauseVideo === 'function') sl.player.pauseVideo();
                      } catch (_) {}
                    }
                  };
                  window.sceneLineResumeHost = function() {
                    hostPaused = false;
                    schedulePreloadStep(360);
                  };
                  window.sceneLineSeekTo = function(sec) {
                    var s = Number(sec);
                    if (!isFinite(s) || s < 0) return;
                    lastReportedSec = -1;
                    if (segEndSec <= 0 || s < segEndSec) {
                      endTriggeredForSegment = false;
                    }
                    if (ytPlayer && typeof ytPlayer.seekTo === 'function') ytPlayer.seekTo(s, true);
                  };
                  window.sceneLineSetSpeed = function(rate) {
                    var r = Number(rate);
                    if (!isFinite(r) || r < 0.25 || r > 2.0) return;
                    targetSpeed = r;
                    if (ytPlayer && typeof ytPlayer.setPlaybackRate === 'function') ytPlayer.setPlaybackRate(r);
                  };
                  window.sceneLineSetMuted = function(muted) {
                    globalMuted = Boolean(muted);
                    if (!ytPlayer) return;
                    try {
                      if (globalMuted && typeof ytPlayer.mute === 'function') {
                        ytPlayer.mute();
                      } else if (!globalMuted && typeof ytPlayer.unMute === 'function') {
                        ytPlayer.unMute();
                      }
                      var b = bridge();
                      if (b && typeof b.onMuteChange === 'function') {
                        var nowMuted = (typeof ytPlayer.isMuted === 'function') ? Boolean(ytPlayer.isMuted()) : globalMuted;
                        b.onMuteChange(nowMuted);
                      }
                    } catch (_) {}
                  };
                  window.sceneLineSetQuality = function(quality) {
                    if (!ytPlayer || typeof quality !== 'string') return;
                    var allowed = ['auto', 'default', 'tiny', 'small', 'medium', 'large', 'hd720', 'hd1080', 'hd1440', 'hd2160', 'highres'];
                    if (allowed.indexOf(quality) === -1) return;
                    try {
                      var q = (quality === 'auto') ? 'default' : quality;
                      if (typeof ytPlayer.setPlaybackQualityRange === 'function') {
                        if (q === 'default') {
                          ytPlayer.setPlaybackQualityRange('small', 'highres');
                        } else {
                          ytPlayer.setPlaybackQualityRange(q, q);
                        }
                      }
                      if (typeof ytPlayer.setPlaybackQuality === 'function') {
                        ytPlayer.setPlaybackQuality(q);
                      }
                      window.setTimeout(function() { reportQuality(ytPlayer); }, 250);
                    } catch (_) {}
                  };

                  window.sceneLineLoadSegment = function(videoId, startSec, endSec, autoPlay, sceneKey) {
                    if (!ytPlayer) return;
                    if (!isValidVideoId(videoId)) return;
                    hostPaused = false;
                    clearPreloadTimer();

                    var s = Math.max(0, Math.floor(Number(startSec) || 0));
                    var e = Math.floor(Number(endSec) || 0);
                    var key = (typeof sceneKey === 'string' && sceneKey.length > 0)
                      ? sceneKey
                      : (videoId + '_' + s + '_' + e);
                    segStartSec = s;
                    segEndSec = e > s ? e : 0;
                    endTriggeredForSegment = false;
                    lastReportedSec = -1;
                    lastReportedDur = -1;
                    stopPolling();

                    var prevSlot = activeSlot();

                    // Priority 1: Exact pre-buffered / cued healthy standby slot match (instant zero-reload swap!)
                    var exactSlot = null;
                    for (var i = 0; i < slots.length; i++) {
                      var sl = slots[i];
                      if (sl.ready && !sl.errored && sl.player && sl.videoId === videoId && sl.startSec === s) {
                        if (sl.id !== activeSlotId || exactSlot === null) {
                          exactSlot = sl;
                          if (sl.warmed) break;
                        }
                      }
                    }

                    // Priority 2: Any ready healthy slot already holding this videoId (instant in-buffer seekTo!)
                    var sameVidSlot = null;
                    if (!exactSlot) {
                      for (var j = 0; j < slots.length; j++) {
                        var sv = slots[j];
                        if (sv.ready && !sv.errored && sv.player && sv.videoId === videoId) {
                          sameVidSlot = sv;
                          if (sv.id === activeSlotId) break;
                        }
                      }
                    }

                    var targetSlot = exactSlot || sameVidSlot || prevSlot;

                    // If switching to a DIFFERENT preloaded/warm slot in the deck, swap cleanly & hold reveal until PLAYING!
                    var switchedSlot = Boolean(targetSlot && prevSlot && targetSlot.id !== prevSlot.id);
                    if (switchedSlot) {
                      try {
                        if (prevSlot.player) {
                          if (typeof prevSlot.player.pauseVideo === 'function') prevSlot.player.pauseVideo();
                          if (typeof prevSlot.player.mute === 'function') prevSlot.player.mute();
                        }
                        hideSlotReveal(prevSlot);
                        if (prevSlot.el) prevSlot.el.classList.remove('active');
                        if (!prevSlot.errored && (prevSlot.warmed || prevSlot.hasPlayed)) {
                          prevSlot.warmed = true; // Keep genuinely played previous scene hot for instant "Önceki"!
                        }
                        prevSlot.lastUsedAt = Date.now();
                      } catch (_) {}

                      activeSlotId = targetSlot.id;
                      ytPlayer = targetSlot.player;
                      targetSlot.warming = false;
                      if (warmingSlotId === targetSlot.id) warmingSlotId = null;
                      clearWarmTimer(targetSlot);
                      hideSlotReveal(targetSlot);
                      targetSlot.lastUsedAt = Date.now();
                      if (targetSlot.el) targetSlot.el.classList.add('active');
                    }

                    var targetHealthy = Boolean(!targetSlot || !targetSlot.errored);
                    var isSameVideo = playerReady && targetHealthy && (
                      (targetSlot && targetSlot.ready && targetSlot.videoId === videoId) ||
                      currentVideoId === videoId
                    ) && typeof ytPlayer.seekTo === 'function';

                    currentVideoId = videoId;
                    currentSceneKey = key;

                    try {
                      disableYouTubeCaptions(ytPlayer);
                      if (globalMuted && typeof ytPlayer.mute === 'function') ytPlayer.mute();
                      else if (!globalMuted && typeof ytPlayer.unMute === 'function') ytPlayer.unMute();
                      if (targetSpeed !== 1.0 && typeof ytPlayer.setPlaybackRate === 'function') {
                        ytPlayer.setPlaybackRate(targetSpeed);
                      }

                      if (exactSlot && exactSlot.warmed) {
                        // Frame is ALREADY decoded at startSec: play immediately with 0ms reload!
                        exactSlot.sceneKey = key;
                        exactSlot.endSec = segEndSec;
                        if (typeof ytPlayer.getCurrentTime === 'function') {
                          var nowSec = Number(ytPlayer.getCurrentTime()) || 0;
                          if (Math.abs(nowSec - s) > 0.65) {
                            ytPlayer.seekTo(s, true);
                          }
                        }
                        if (autoPlay && typeof ytPlayer.playVideo === 'function') {
                          ytPlayer.playVideo();
                          startPolling();
                        } else if (!autoPlay && typeof ytPlayer.pauseVideo === 'function') {
                          ytPlayer.pauseVideo();
                          if (SHOW_NATIVE_CONTROLS) revealSlotNow(exactSlot);
                        }
                        var bHot = bridge();
                        if (bHot) {
                          bHot.onTimeUpdate(s, Math.max(1, e > s ? (e - s) : 1));
                          if (autoPlay && typeof ytPlayer.getPlayerState === 'function' && ytPlayer.getPlayerState() === 1) {
                            scheduleSlotReveal(exactSlot, HOT_REVEAL_DELAY_MS);
                            bHot.onStateChange(1);
                          }
                        }
                        schedulePreloadStep(STANDBY_STEP_DELAY_MS);
                        return;
                      }

                      if (isSameVideo) {
                        if (targetSlot) {
                          targetSlot.sceneKey = key;
                          targetSlot.startSec = s;
                          targetSlot.endSec = segEndSec;
                        }
                        // Skip redundant seekTo when an already-cued exact standby slot is sitting right at startSec
                        var needsSeek = true;
                        if (exactSlot && typeof ytPlayer.getCurrentTime === 'function') {
                          var cuedSec = Number(ytPlayer.getCurrentTime()) || 0;
                          if (Math.abs(cuedSec - s) <= 0.7) {
                            needsSeek = false;
                          }
                        }
                        if (needsSeek) {
                          ytPlayer.seekTo(s, true);
                        }
                        if (autoPlay && typeof ytPlayer.playVideo === 'function') {
                          ytPlayer.playVideo();
                          startPolling();
                        } else if (!autoPlay && typeof ytPlayer.pauseVideo === 'function') {
                          ytPlayer.pauseVideo();
                          if (SHOW_NATIVE_CONTROLS && targetSlot) revealSlotNow(targetSlot);
                        }
                        var bFast = bridge();
                        if (bFast) {
                          bFast.onTimeUpdate(s, Math.max(1, e > s ? (e - s) : 1));
                          if (autoPlay && typeof ytPlayer.getPlayerState === 'function' && ytPlayer.getPlayerState() === 1) {
                            if (targetSlot) scheduleSlotReveal(targetSlot, switchedSlot ? HOT_REVEAL_DELAY_MS : 0);
                            bFast.onStateChange(1);
                          }
                        }
                        schedulePreloadStep(STANDBY_STEP_DELAY_MS);
                        return;
                      }

                      if (targetSlot) {
                        hideSlotReveal(targetSlot);
                        targetSlot.sceneKey = key;
                        targetSlot.videoId = videoId;
                        targetSlot.startSec = s;
                        targetSlot.endSec = segEndSec;
                        targetSlot.warmed = false;
                        targetSlot.hasPlayed = false;
                        targetSlot.errored = false;
                      }
                      var payload = { videoId: videoId, startSeconds: s };
                      if (e > s) payload.endSeconds = e;
                      if (autoPlay && typeof ytPlayer.loadVideoById === 'function') {
                        ytPlayer.loadVideoById(payload);
                      } else if (typeof ytPlayer.cueVideoById === 'function') {
                        ytPlayer.cueVideoById(payload);
                        if (SHOW_NATIVE_CONTROLS && targetSlot) revealSlotNow(targetSlot);
                      }
                      var b = bridge();
                      if (b) b.onTimeUpdate(s, Math.max(1, e > s ? (e - s) : 1));
                      schedulePreloadStep(INITIAL_PRELOAD_DELAY_MS);
                    } catch (_) {}
                  };

                  window.sceneLineDestroy = function() {
                    clearInitTimer();
                    clearPreloadTimer();
                    stopPolling();
                    warmingSlotId = null;
                    for (var i = 0; i < slots.length; i++) {
                      var sl = slots[i];
                      clearWarmTimer(sl);
                      clearRevealTimer(sl);
                      try {
                        if (sl.player && typeof sl.player.pauseVideo === 'function') sl.player.pauseVideo();
                        if (sl.player && typeof sl.player.destroy === 'function') sl.player.destroy();
                      } catch (_) {}
                    }
                    slots = [];
                    ytPlayer = null;
                  };

                  // Inject YouTube IFrame API AFTER onYouTubeIframeAPIReady is registered (eliminates race condition)
                  initTimer = window.setTimeout(function() {
                    if (!playerReady) {
                      var b = bridge();
                      if (b && typeof b.onApiLoadError === 'function') {
                        b.onApiLoadError('YouTube IFrame API 10 saniye içinde yanıt vermedi');
                      }
                    }
                  }, 10000);

                  if (window.YT && window.YT.Player) {
                    createPlayer();
                  } else {
                    var apiScript = document.createElement('script');
                    apiScript.src = 'https://www.youtube.com/iframe_api';
                    apiScript.async = true;
                    apiScript.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
                    apiScript.onerror = function() {
                      clearInitTimer();
                      var b = bridge();
                      if (b && typeof b.onApiLoadError === 'function') {
                        b.onApiLoadError('youtube.com/iframe_api betiği indirilemedi (DNS/ağ/engel)');
                      }
                    };
                    document.head.appendChild(apiScript);
                  }
                })();
              </script>
            </body>
            </html>
        """.trimIndent()
    }
}
