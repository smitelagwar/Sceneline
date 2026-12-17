package com.example.feature.comprehension

import android.content.Context
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.media.PlaybackPhase
import com.example.core.media.SceneMediaSource
import com.example.core.media.YouTubePreloadSpec
import com.example.core.media.YouTubeScenePlayer
import com.example.core.network.NetworkStatusProvider
import com.example.core.network.YouTubePosterCache
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.ComprehensionCatalogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * ViewModel powering SceneLine's `Sahne Testi` (Subtitle-Free Cinema Listening Challenge).
 *
 * Core loop:
 * 1. Plays a curated 2–5 sentence popular Movie / Series / Animation clip cleanly with ZERO
 *    subtitles, ZERO hint panels, and ZERO time limits (`süresiz`).
 * 2. Presents 3 crafted English options (`A`, `B`, `C` in deterministic shuffled order) matching
 *    the exact spoken passage against two surgical English distractors.
 * 3. In landscape fullscreen, playback runs edge-to-edge and automatically reveals the untimed
 *    3-option overlay once the clip finishes (`hasClipEnded == true`), with 1-tap `Tekrar İzle`.
 * 4. Keeps the next upcoming scenes hot in `#player-deck` + `YouTubePosterCache` for instant
 *    `Sonraki Sahne` transitions, and isolates 10 Hz playback ticks into [playbackPositionMs].
 */
class ComprehensionViewModel(
    private val initialChallengeId: String?,
    private val catalogRepository: ComprehensionCatalogRepository,
    private val networkStatusProvider: NetworkStatusProvider,
    private val preferencesRepository: UserPreferencesRepository,
    onOpenExternalUrl: (String) -> Unit = {},
    private val initialAutoPlay: Boolean = true,
) : ViewModel() {

    private val player = YouTubeScenePlayer(onOpenExternalUrl = onOpenExternalUrl)

    private val _uiState = MutableStateFlow(
        ComprehensionUiState(
            isOnline = networkStatusProvider.isOnline.value,
        ),
    )
    val uiState: StateFlow<ComprehensionUiState> = _uiState.asStateFlow()

    /** Isolated 10 Hz playback position flow so option cards & chrome never recompose on ticks. */
    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private val failedChallengeIds = mutableSetOf<String>()
    private var consecutiveErrorSkips = 0
    private var shuffleSeed: Long = Random.nextLong()
    private var catalogLoaded = false
    private var pendingOpenRequest: Pair<String?, Boolean>? = null

    init {
        observePlayback()
        observeNetwork()
        observePersistence()
        loadCatalog()
    }

    private fun observePlayback() {
        viewModelScope.launch {
            player.state
                .map { it.toComprehensionChrome() }
                .distinctUntilChanged()
                .collect { chrome ->
                    _uiState.update { state ->
                        val endedNow = chrome.phase == PlaybackPhase.ENDED
                        val playingAgain = chrome.phase == PlaybackPhase.PLAYING
                        state.copy(
                            playbackChrome = chrome,
                            hasClipEnded = when {
                                endedNow -> true
                                playingAgain -> false
                                else -> state.hasClipEnded
                            },
                        )
                    }
                }
        }
        viewModelScope.launch {
            player.state
                .map { it.positionMs }
                .distinctUntilChanged()
                .collect { posMs ->
                    _playbackPositionMs.value = posMs
                    val challenge = _uiState.value.currentChallenge ?: return@collect
                    // Hard segment guard: pause cleanly right after the final spoken sentence
                    // and mark the clip ended so landscape reveals the untimed English choices.
                    if (player.state.value.isPlaying && posMs >= challenge.endMs + SEGMENT_END_GRACE_MS) {
                        player.pause()
                        _uiState.update { it.copy(hasClipEnded = true) }
                    }
                }
        }
        viewModelScope.launch {
            player.webViewEpoch.collect { epoch ->
                _uiState.update { it.copy(webViewEpoch = epoch) }
            }
        }
        viewModelScope.launch {
            player.lastError.collect { err ->
                if (err == null) return@collect
                val errorCode = err.code
                val isUnembeddable = errorCode == 100 || errorCode == 101 || errorCode == 150
                if (isUnembeddable && consecutiveErrorSkips < MAX_ERROR_SKIPS) {
                    val badId = _uiState.value.currentChallenge?.challengeId
                    if (badId != null) failedChallengeIds.add(badId)
                    consecutiveErrorSkips += 1
                    skipToNextHealthyChallenge(bannerTr = "Bu sahne oynatılamadı, sonraki sahneye geçildi.")
                }
            }
        }
    }

    private fun observeNetwork() {
        viewModelScope.launch {
            networkStatusProvider.isOnline.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
                if (!online) {
                    player.reportConnectivityLost()
                }
            }
        }
        player.updateNetworkQuality(networkStatusProvider.currentNetworkQualityNow())
        viewModelScope.launch {
            networkStatusProvider.networkQuality.collect { tier ->
                player.updateNetworkQuality(tier)
            }
        }
    }

    private fun observePersistence() {
        viewModelScope.launch {
            preferencesRepository.comprehensionProgress.collect { prog ->
                _uiState.update { it.copy(progress = prog) }
            }
        }
    }

    private fun loadCatalog() {
        viewModelScope.launch {
            val loaded = runCatching { catalogRepository.loadChallenges() }.getOrDefault(emptyList())
            val savedProgress = runCatching { preferencesRepository.comprehensionProgress.first() }
                .getOrDefault(_uiState.value.progress)
            if (loaded.isEmpty()) {
                catalogLoaded = true
                _uiState.update { it.copy(isLoading = false, progress = savedProgress) }
                return@launch
            }

            val pending = pendingOpenRequest
            pendingOpenRequest = null
            val requestedId = pending?.first ?: initialChallengeId
            val shouldAutoPlay = pending?.second ?: initialAutoPlay

            val startIdx = if (!requestedId.isNullOrBlank()) {
                loaded.indexOfFirst { it.challengeId == requestedId }.takeIf { it >= 0 } ?: 0
            } else {
                val solved = savedProgress.solvedIds
                loaded.indexOfFirst { it.challengeId !in solved }.takeIf { it >= 0 } ?: 0
            }

            catalogLoaded = true
            _uiState.update {
                it.copy(
                    allChallenges = loaded,
                    filteredChallenges = loaded,
                    currentIndex = startIdx,
                    progress = savedProgress,
                )
            }
            activateChallengeAt(index = startIdx, autoPlay = shouldAutoPlay)
        }
    }

    /**
     * Opens `Sahne Testi` from Home or deep links using the retained Activity-scoped ViewModel so
     * re-entering never tears down or cold-boots the WebView.
     */
    fun openChallenge(challengeId: String?, autoPlay: Boolean = true) {
        if (!catalogLoaded) {
            pendingOpenRequest = challengeId to autoPlay
            return
        }
        val state = _uiState.value
        if (state.allChallenges.isEmpty()) return
        if (!challengeId.isNullOrBlank()) {
            selectChallengeById(challengeId = challengeId, autoPlay = autoPlay)
            return
        }
        val current = state.currentChallenge
        if (current != null && !state.isAnswered) {
            if (autoPlay && !player.state.value.isPlaying && !state.hasClipEnded) {
                if (player.state.value.phase == PlaybackPhase.READY) {
                    player.play()
                } else {
                    activateChallengeAt(index = state.currentIndex, autoPlay = true)
                }
            }
            return
        }
        val solved = state.progress.solvedIds
        val targetIdx = state.filteredChallenges.indexOfFirst { it.challengeId !in solved }
            .takeIf { it >= 0 }
            ?: ((state.currentIndex + 1) % state.filteredChallenges.size)
        activateChallengeAt(index = targetIdx, autoPlay = autoPlay)
    }

    private fun activateChallengeAt(
        index: Int,
        autoPlay: Boolean,
        keepBanner: Boolean = false,
    ) {
        val list = _uiState.value.filteredChallenges
        val challenge = list.getOrNull(index) ?: return
        val presented = shuffleOptionsFor(challenge, shuffleSeed)

        _playbackPositionMs.value = challenge.startMs
        pushPreloadWindow(list = list, currentIndex = index)

        _uiState.update {
            it.copy(
                isLoading = false,
                currentIndex = index,
                presentedOptions = presented,
                selectedOptionId = null,
                hasClipEnded = false,
                statusBannerTr = if (keepBanner) it.statusBannerTr else null,
            )
        }

        val currentSpeed = _uiState.value.playbackChrome.playbackSpeed.coerceIn(0.5f, 1.5f)
        if (_uiState.value.isOnline) {
            player.setAspectMode(isVertical = false)
            player.prepare(
                source = SceneMediaSource.YouTubeReference(
                    clipId = challenge.challengeId,
                    videoId = challenge.videoId,
                    startSeconds = challenge.startSeconds,
                    endSeconds = challenge.endSeconds,
                    hasLicensedTranscript = true,
                ),
                initialSpeed = currentSpeed,
                autoPlay = autoPlay,
            )
        } else {
            player.reportOfflineBeforeLoad()
        }
    }

    private fun pushPreloadWindow(list: List<ComprehensionChallenge>, currentIndex: Int) {
        if (list.size <= 1) return
        val offsets = listOf(1, 2, -1, 3)
        val specs = buildList(offsets.size) {
            val seenKeys = mutableSetOf<String>()
            for (delta in offsets) {
                val target = list.getOrNull(currentIndex + delta) ?: continue
                if (target.challengeId in failedChallengeIds) continue
                if (seenKeys.add(target.challengeId)) {
                    add(
                        YouTubePreloadSpec(
                            sceneKey = target.challengeId,
                            videoId = target.videoId,
                            startSeconds = target.startSeconds,
                            endSeconds = target.endSeconds,
                        ),
                    )
                }
            }
        }
        player.updatePreloadWindow(specs)
        val posterIds = buildList(6) {
            list.getOrNull(currentIndex)?.videoId?.let(::add)
            specs.forEach { add(it.videoId) }
        }
        YouTubePosterCache.prefetch(posterIds, maxCount = 6)
    }

    private fun skipToNextHealthyChallenge(bannerTr: String) {
        val state = _uiState.value
        val list = state.filteredChallenges
        if (list.size <= 1) return
        for (step in 1 until list.size) {
            val candidateIdx = (state.currentIndex + step) % list.size
            if (list[candidateIdx].challengeId !in failedChallengeIds) {
                _uiState.update { it.copy(statusBannerTr = bannerTr) }
                activateChallengeAt(index = candidateIdx, autoPlay = true, keepBanner = true)
                return
            }
        }
    }

    // -------------------------------------------------------------------------
    // Public User Actions (Strictly Untimed / Süresiz)
    // -------------------------------------------------------------------------

    fun selectOption(optionId: String) {
        val state = _uiState.value
        if (state.isAnswered) return
        val challenge = state.currentChallenge ?: return
        if (state.presentedOptions.none { it.optionId == optionId }) return

        consecutiveErrorSkips = 0
        val isCorrect = optionId == challenge.correctOptionId
        _uiState.update {
            it.copy(
                selectedOptionId = optionId,
                statusBannerTr = null,
            )
        }
        viewModelScope.launch {
            preferencesRepository.recordComprehensionAttempt(
                challengeId = challenge.challengeId,
                isCorrect = isCorrect,
            )
        }
    }

    fun nextChallenge() {
        val state = _uiState.value
        val list = state.filteredChallenges
        if (list.isEmpty()) return
        consecutiveErrorSkips = 0
        val nextIdx = (state.currentIndex + 1) % list.size
        activateChallengeAt(index = nextIdx, autoPlay = true)
    }

    fun previousChallenge() {
        val state = _uiState.value
        val list = state.filteredChallenges
        if (list.isEmpty()) return
        consecutiveErrorSkips = 0
        val prevIdx = if (state.currentIndex <= 0) list.lastIndex else state.currentIndex - 1
        activateChallengeAt(index = prevIdx, autoPlay = true)
    }

    fun selectChallengeById(challengeId: String, autoPlay: Boolean = true) {
        val state = _uiState.value
        val idxInFiltered = state.filteredChallenges.indexOfFirst { it.challengeId == challengeId }
        if (idxInFiltered >= 0) {
            consecutiveErrorSkips = 0
            activateChallengeAt(index = idxInFiltered, autoPlay = autoPlay)
            return
        }
        val idxInAll = state.allChallenges.indexOfFirst { it.challengeId == challengeId }
        if (idxInAll >= 0) {
            consecutiveErrorSkips = 0
            _uiState.update {
                it.copy(
                    selectedCategory = ComprehensionCategory.ALL,
                    selectedCefr = null,
                    filteredChallenges = it.allChallenges,
                )
            }
            activateChallengeAt(index = idxInAll, autoPlay = autoPlay)
        }
    }

    fun setCategoryFilter(category: ComprehensionCategory) {
        applyFilters(
            category = category,
            cefr = _uiState.value.selectedCefr,
            prioritizeCategory = true,
        )
    }

    fun setCefrFilter(cefr: String?) {
        val normalized = cefr?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        applyFilters(
            category = _uiState.value.selectedCategory,
            cefr = normalized,
            prioritizeCategory = false,
        )
    }

    fun shuffleQueue() {
        val state = _uiState.value
        val list = state.filteredChallenges
        if (list.size <= 1) return
        shuffleSeed = Random.nextLong()
        val currentId = state.currentChallenge?.challengeId
        val shuffled = list.shuffled(Random(shuffleSeed)).let { items ->
            if (items.firstOrNull()?.challengeId == currentId && items.size > 1) {
                items.drop(1) + items.first()
            } else {
                items
            }
        }
        _uiState.update { it.copy(filteredChallenges = shuffled) }
        activateChallengeAt(index = 0, autoPlay = true)
    }

    private fun applyFilters(
        category: ComprehensionCategory,
        cefr: String?,
        prioritizeCategory: Boolean = true,
    ) {
        val all = _uiState.value.allChallenges
        if (all.isEmpty()) return

        var effectiveCategory = category
        var effectiveCefr = cefr
        var filtered = filterChallenges(all, effectiveCategory, effectiveCefr)

        if (filtered.isEmpty()) {
            if (prioritizeCategory && effectiveCefr != null) {
                effectiveCefr = null
                filtered = filterChallenges(all, effectiveCategory, null)
            } else if (!prioritizeCategory && effectiveCategory != ComprehensionCategory.ALL) {
                effectiveCategory = ComprehensionCategory.ALL
                filtered = filterChallenges(all, ComprehensionCategory.ALL, effectiveCefr)
            }
        }
        if (filtered.isEmpty()) {
            _uiState.update {
                it.copy(statusBannerTr = "Bu filtrede sahne bulunamadı.")
            }
            return
        }

        val currentId = _uiState.value.currentChallenge?.challengeId
        val preservedIndex = filtered.indexOfFirst { it.challengeId == currentId }
        _uiState.update {
            it.copy(
                selectedCategory = effectiveCategory,
                selectedCefr = effectiveCefr,
                filteredChallenges = filtered,
                statusBannerTr = null,
            )
        }
        if (preservedIndex >= 0) {
            _uiState.update { it.copy(currentIndex = preservedIndex) }
            pushPreloadWindow(filtered, preservedIndex)
        } else {
            activateChallengeAt(index = 0, autoPlay = true)
        }
    }

    private fun filterChallenges(
        all: List<ComprehensionChallenge>,
        category: ComprehensionCategory,
        cefr: String?,
    ): List<ComprehensionChallenge> = all.filter { item ->
        val catOk = category == ComprehensionCategory.ALL || item.category == category
        val cefrOk = cefr == null || item.cefrLevel.equals(cefr, ignoreCase = true)
        catOk && cefrOk
    }

    fun togglePlayPause() {
        val challenge = _uiState.value.currentChallenge ?: return
        val phase = player.state.value.phase
        if (_uiState.value.hasClipEnded || phase == PlaybackPhase.ENDED || _playbackPositionMs.value >= challenge.endMs - 250L) {
            replayClip()
        } else {
            player.togglePlayPause()
        }
    }

    fun replayClip() {
        val challenge = _uiState.value.currentChallenge ?: return
        _playbackPositionMs.value = challenge.startMs
        _uiState.update { it.copy(hasClipEnded = false) }
        player.replaySegmentStart()
    }

    fun seekToAbsoluteMs(positionMs: Long) {
        val challenge = _uiState.value.currentChallenge ?: return
        val clamped = positionMs.coerceIn(challenge.startMs, challenge.endMs)
        _playbackPositionMs.value = clamped
        if (clamped < challenge.endMs - 300L) {
            _uiState.update { it.copy(hasClipEnded = false) }
        }
        player.seekTo(clamped)
        if (!player.state.value.isPlaying) {
            player.play()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        player.setSpeed(speed.coerceIn(0.5f, 1.5f))
    }

    fun toggleMute() {
        player.toggleMute()
    }

    fun retryPlayback() {
        val idx = _uiState.value.currentIndex
        activateChallengeAt(index = idx, autoPlay = true)
    }

    // -------------------------------------------------------------------------
    // WebView Host Lifecycle Binding
    // -------------------------------------------------------------------------

    fun acquireRetainedWebView(context: Context): WebView = player.acquireRetainedWebView(context)
    fun attachWebView(webView: WebView) = player.attachWebView(webView)
    fun parkRetainedWebView(webView: WebView) = player.parkRetainedWebView(webView)
    fun detachWebView(webView: WebView) = player.detachWebView(webView)
    fun onHostPaused() = player.onHostPaused()
    fun onHostResumed() = player.onHostResumed()

    internal fun simulatePlaybackPositionForTest(positionMs: Long) {
        player.onBridgeTimeUpdate(positionMs / 1000.0, 120.0)
    }

    internal fun simulateClipEndedForTest() {
        _uiState.update { it.copy(hasClipEnded = true) }
    }

    internal fun simulateBridgeErrorForTest(code: Int) {
        player.onBridgeError(code)
    }

    internal fun lastPreloadWindowForTest(): List<YouTubePreloadSpec> =
        player.lastPreloadWindowForTest()

    override fun onCleared() {
        super.onCleared()
        player.release()
    }

    companion object {
        private const val SEGMENT_END_GRACE_MS = 350L
        private const val MAX_ERROR_SKIPS = 4

        internal fun shuffleOptionsFor(
            challenge: ComprehensionChallenge,
            seed: Long,
        ): List<ComprehensionOption> {
            val mixedSeed = seed xor challenge.challengeId.hashCode().toLong()
            return challenge.options.shuffled(Random(mixedSeed))
        }

        fun factory(
            initialChallengeId: String?,
            catalogRepository: ComprehensionCatalogRepository,
            networkStatusProvider: NetworkStatusProvider,
            preferencesRepository: UserPreferencesRepository,
            onOpenExternalUrl: (String) -> Unit,
            initialAutoPlay: Boolean = true,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ComprehensionViewModel(
                    initialChallengeId = initialChallengeId,
                    catalogRepository = catalogRepository,
                    networkStatusProvider = networkStatusProvider,
                    preferencesRepository = preferencesRepository,
                    onOpenExternalUrl = onOpenExternalUrl,
                    initialAutoPlay = initialAutoPlay,
                ) as T
            }
        }
    }
}
