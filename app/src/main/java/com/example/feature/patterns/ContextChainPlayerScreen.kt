package com.example.feature.patterns

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.snappyPressScale
import com.example.core.media.PlaybackPhase
import com.example.core.model.AnalyzedSentence
import com.example.core.model.SceneCue
import com.example.core.model.SubtitleMode
import com.example.domain.youtube.YouTubePlayerError
import com.example.feature.player.ActiveWordLookupState
import com.example.feature.player.AlignedTurkishSubtitleText
import com.example.feature.player.InteractiveEnglishSubtitleText
import com.example.feature.player.WordLookupBottomSheet
import com.example.feature.youtube.DarkStatusBarIconsEffect
import com.example.feature.youtube.FullscreenSystemBarsEffect
import com.example.feature.youtube.HardenedWebViewHost
import com.example.feature.youtube.KeepScreenOnEffect
import com.example.feature.youtube.horizontalCutoutSafePadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 2D Instagram Story × Instagram Reels × YouTube Fullscreen Cinema "Kalıplar" experience:
 *
 * - **Horizontal axis (Instagram Stories):** Swipe left/right, tap left/right screen edges, or tap
 *   any segment on the top progress bar to move instantaneously across the 5 distinct videos
 *   of the SAME expression.
 * - **Vertical axis (Instagram Reels):** Swipe up/down to jump seamlessly from one expression deck
 *   (`actually`) to the next (`of course` → `you know` → ...), remembering each deck's Story clip.
 * - **TikTok `2×` Speed Hold:** Press and hold anywhere on the stage for instant `2× Hızlı` boost.
 * - **Zero-Clutter Landscape & Tablet Cinema:** Rotating a phone/tablet OR tapping Fullscreen
 *   automatically enters full-bleed cinema (hides NavigationRail, BottomBar & system bars) with
 *   an auto-hiding YouTube-style top HUD while keeping 2D Story/Reels swipes & crisp subtitles live.
 */
@Composable
fun ContextChainScreen(
    viewModel: ContextChainViewModel,
    onCountWordInOtherScenes: suspend (phrase: String, excludeReferenceId: String?) -> Int,
    onFullscreenChange: (Boolean) -> Unit = {},
    canMountWebView: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.chromeUiState.collectAsStateWithLifecycle()
    val pickerState by viewModel.pickerUiState.collectAsStateWithLifecycle()
    val webViewEpoch by viewModel.webViewEpoch.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    var showPickerSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var hasSwipedVertically by rememberSaveable { mutableStateOf(false) }
    var isManualFullscreen by rememberSaveable { mutableStateOf(false) }
    var userExitedLandscapeImmersive by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.ensureReelsLoaded(autoPlay = true)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onHostResumed()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.onHostPaused()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onHostPaused()
            onFullscreenChange(false)
        }
    }

    // Single retained warm WebView instance moved cleanly to the settled 2D cell
    val persistentWebView = remember(viewModel) {
        movableContentOf<Int> { epoch ->
            key(epoch) {
                HardenedWebViewHost(
                    onAttachWebView = viewModel::attachWebView,
                    onDetachWebView = viewModel::detachWebView,
                    webViewFactory = viewModel::acquireWebView,
                    onReleaseWebView = viewModel::parkWebView,
                    blockTouchInput = true,
                )
            }
        }
    }

    val currentDeck = uiState.currentDeck
    val currentItem = uiState.currentItem
    val activeLookup = uiState.activeLookup

    if (showPickerSheet) {
        PatternPickerBottomSheet(
            pickerState = pickerState,
            activePatternKey = currentDeck?.patternKey,
            onSearchQueryChange = viewModel::onSearchQueryChanged,
            onSelectPattern = { phrase, meaningTr ->
                viewModel.openPhraseChain(
                    rawPhrase = phrase,
                    meaningTr = meaningTr,
                    autoPlay = true,
                )
            },
            onDismiss = {
                showPickerSheet = false
                viewModel.clearSearchQuery()
            },
        )
    }

    if (showSettingsSheet) {
        ReelsControlsBottomSheet(
            subtitleMode = uiState.subtitleMode,
            currentSpeed = uiState.playerState.playbackSpeed,
            supportedSpeeds = uiState.capabilities.supportedSpeeds,
            orderMode = uiState.orderMode,
            hasNextPattern = uiState.hasMultiplePatterns || uiState.isCustomFocusStream,
            isMuted = uiState.isMuted,
            loopSegment = uiState.loopSegment,
            autoAdvance = uiState.autoAdvance,
            onSelectSubtitleMode = viewModel::setSubtitleMode,
            onSelectSpeed = viewModel::setSpeed,
            onSelectOrderMode = { targetMode ->
                if (uiState.orderMode != targetMode) {
                    viewModel.toggleOrderMode(autoPlay = true)
                }
            },
            onToggleMute = viewModel::toggleMute,
            onToggleLoop = viewModel::toggleLoopSegment,
            onToggleAutoAdvance = viewModel::toggleAutoAdvance,
            onNextPattern = {
                hasSwipedVertically = true
                viewModel.skipToNextPattern(autoPlay = true)
            },
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (activeLookup != null) {
        val currentRefId = currentItem?.clip?.referenceId
        var otherScenesCount by remember(activeLookup.result.lemma, currentRefId) {
            mutableIntStateOf(0)
        }
        val lookupPhrase = activeLookup.result.lemma
        LaunchedEffect(lookupPhrase, currentRefId) {
            otherScenesCount = onCountWordInOtherScenes(lookupPhrase, currentRefId)
        }
        val isDifferentPhrase = currentDeck == null ||
            !ContextChainCatalog.normalizePhrase(lookupPhrase)
                .equals(currentDeck.patternKey, ignoreCase = true)
        WordLookupBottomSheet(
            result = activeLookup.result,
            isSaved = uiState.savedLexiconKeys.contains(activeLookup.result.targetKey),
            showInspectSingleWordOption = activeLookup.result.isPhrase,
            onToggleSave = viewModel::toggleSaveActiveLookup,
            onInspectSingleWord = viewModel::inspectSingleWordInActiveLookup,
            onReplaySceneCue = {
                viewModel.dismissWordLookup(resumeIfWasPlaying = false)
                viewModel.seekToCue(activeLookup.cue)
            },
            hearInOtherScenesCount = if (isDifferentPhrase) otherScenesCount else 0,
            onHearInOtherScenes = if (isDifferentPhrase && otherScenesCount >= 1) {
                {
                    viewModel.dismissWordLookup(resumeIfWasPlaying = false)
                    viewModel.openPhraseChain(
                        rawPhrase = lookupPhrase,
                        meaningTr = activeLookup.result.tr,
                        preferExcludeReferenceId = currentRefId,
                        autoPlay = true,
                    )
                }
            } else {
                null
            },
            onDismiss = { viewModel.dismissWordLookup(resumeIfWasPlaying = true) },
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ReelsObsidian)
            .testTag("patterns_reels_screen"),
    ) {
        val isLandscape = maxWidth > maxHeight
        // Automatically reset the landscape exit hatch whenever the device returns to portrait
        LaunchedEffect(isLandscape) {
            if (!isLandscape) {
                userExitedLandscapeImmersive = false
            }
        }

        val isImmersiveCinema = isManualFullscreen || (isLandscape && !userExitedLandscapeImmersive)
        val isLandscapeStage = isLandscape || isManualFullscreen
        val hasOpenModalSheet = showPickerSheet || showSettingsSheet || activeLookup != null

        LaunchedEffect(isImmersiveCinema) {
            onFullscreenChange(isImmersiveCinema)
        }

        val exitCinema: () -> Unit = {
            if (isManualFullscreen) {
                isManualFullscreen = false
            }
            if (isLandscape) {
                userExitedLandscapeImmersive = true
            }
        }

        val enterCinema: () -> Unit = {
            userExitedLandscapeImmersive = false
            if (!isLandscape) {
                isManualFullscreen = true
            }
        }

        FullscreenSystemBarsEffect(
            isFullscreen = isImmersiveCinema,
            onExitFullscreen = exitCinema,
            reassertImmersiveTrigger = !hasOpenModalSheet,
            lockLandscapeOrientation = isManualFullscreen,
        )

        DarkStatusBarIconsEffect(enabled = !isImmersiveCinema)

        KeepScreenOnEffect(
            keepAwake = uiState.playerState.phase == PlaybackPhase.PLAYING || isImmersiveCinema,
        )

        BackHandler(enabled = uiState.isCustomFocusStream && !isImmersiveCinema) {
            viewModel.exitCustomFocusStream(autoPlay = true)
        }

        when {
            uiState.isLoadingStream && uiState.patternDecks.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = ReelsAmberGlow,
                        strokeWidth = 2.5.dp,
                    )
                }
            }
            uiState.patternDecks.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = ReelsAmberGlow,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = uiState.streamError ?: stringResource(R.string.player_error_generic),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    Button(onClick = viewModel::retryActiveClip) {
                        Text(text = stringResource(R.string.player_error_retry))
                    }
                }
            }
            else -> {
                StoryByReels2DStage(
                    uiState = uiState,
                    webViewEpoch = webViewEpoch,
                    canMountWebView = canMountWebView,
                    isLandscapeStage = isLandscapeStage,
                    isImmersiveCinema = isImmersiveCinema,
                    hasOpenModalSheet = hasOpenModalSheet,
                    persistentWebView = persistentWebView,
                    playbackPositionMsFlow = viewModel.playbackPositionMs,
                    hasSwipedVertically = hasSwipedVertically,
                    onVerticalSwipeSeen = { hasSwipedVertically = true },
                    onSettledPattern = { pIdx -> viewModel.onUserSettledPattern(pIdx, autoPlay = true) },
                    onSettledClip = { pIdx, cIdx -> viewModel.onUserSettledClip(pIdx, cIdx, autoPlay = true) },
                    onStepNextStory = { viewModel.stepNextStoryClip(autoPlay = true) },
                    onStepPreviousStory = { viewModel.stepPreviousStoryClip(autoPlay = true) },
                    onJumpToSegment = { cIdx -> viewModel.jumpToStorySegment(cIdx, autoPlay = true) },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onHoldSpeedBoost = viewModel::setTemporarySpeedBoost,
                    onReplay = viewModel::replayCurrentClip,
                    onEnterFullscreen = enterCinema,
                    onExitFullscreen = exitCinema,
                    onOpenPicker = { showPickerSheet = true },
                    onOpenControls = { showSettingsSheet = true },
                    onExitCustomFocus = { viewModel.exitCustomFocusStream(autoPlay = true) },
                    onRetry = viewModel::retryActiveClip,
                    onWordTapped = { cue, wordIdx -> viewModel.onWordTappedInCue(cue, wordIdx) },
                )
            }
        }
    }
}

@Composable
private fun StoryByReels2DStage(
    uiState: ContextChainReelsUiState,
    webViewEpoch: Int,
    canMountWebView: Boolean,
    isLandscapeStage: Boolean,
    isImmersiveCinema: Boolean,
    hasOpenModalSheet: Boolean,
    persistentWebView: @Composable (Int) -> Unit,
    playbackPositionMsFlow: StateFlow<Long>,
    hasSwipedVertically: Boolean,
    onVerticalSwipeSeen: () -> Unit,
    onSettledPattern: (Int) -> Unit,
    onSettledClip: (Int, Int) -> Unit,
    onStepNextStory: () -> Unit,
    onStepPreviousStory: () -> Unit,
    onJumpToSegment: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onHoldSpeedBoost: (Boolean) -> Unit,
    onReplay: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
    onOpenPicker: () -> Unit,
    onOpenControls: () -> Unit,
    onExitCustomFocus: () -> Unit,
    onRetry: () -> Unit,
    onWordTapped: (SceneCue, Int) -> Unit,
) {
    val decks = uiState.patternDecks
    val motion = SceneTheme.motion
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    key(uiState.streamRevision) {
        val verticalPagerState = rememberPagerState(
            initialPage = uiState.activePatternIndex.coerceIn(0, (decks.size - 1).coerceAtLeast(0)),
            pageCount = { decks.size },
        )

        // Sync user vertical Reels swipes -> ViewModel when settled (zero feedback loop)
        LaunchedEffect(verticalPagerState) {
            snapshotFlow { verticalPagerState.settledPage }
                .distinctUntilChanged()
                .collect { settled ->
                    if (settled > 0) {
                        onVerticalSwipeSeen()
                    }
                    onSettledPattern(settled)
                }
        }

        // Programmatic vertical jumps (auto-advance at 5/5, Next Pattern, Picker sheet)
        LaunchedEffect(uiState.verticalScrollNonce) {
            if (uiState.verticalScrollNonce > 0) {
                val target = uiState.verticalScrollTarget.coerceIn(0, (decks.size - 1).coerceAtLeast(0))
                if (verticalPagerState.currentPage != target) {
                    val distance = abs(target - verticalPagerState.currentPage)
                    if (motion.reducedMotion || distance > 2) {
                        verticalPagerState.scrollToPage(target)
                    } else {
                        verticalPagerState.animateScrollToPage(
                            page = target,
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                        )
                    }
                }
            }
        }

        var holdSpeedBoostActive by remember { mutableStateOf(false) }
        var centerFeedback by remember { mutableStateOf<StageCenterFeedback?>(null) }
        var centerFeedbackNonce by remember { mutableIntStateOf(0) }
        var edgeTapSide by remember { mutableStateOf<StoryEdgeTapSide?>(null) }
        var edgeTapNonce by remember { mutableIntStateOf(0) }
        var landscapeHudVisible by remember { mutableStateOf(true) }
        var landscapeHudTouchNonce by remember { mutableIntStateOf(0) }

        val isPlaying = uiState.playerState.phase == PlaybackPhase.PLAYING
        val isExplicitlyPaused = uiState.playerState.phase == PlaybackPhase.PAUSED ||
            uiState.playerState.phase == PlaybackPhase.ENDED

        // YouTube-grade auto-hiding HUD in Landscape Cinema: fades away smoothly 3s after playback starts
        LaunchedEffect(isLandscapeStage, landscapeHudVisible, landscapeHudTouchNonce, isPlaying, hasOpenModalSheet) {
            if (isLandscapeStage && landscapeHudVisible && isPlaying && !hasOpenModalSheet) {
                delay(3_000L)
                landscapeHudVisible = false
            }
        }
        LaunchedEffect(isLandscapeStage, isExplicitlyPaused) {
            if (isLandscapeStage && isExplicitlyPaused) {
                landscapeHudVisible = true
            }
        }

        LaunchedEffect(centerFeedbackNonce) {
            if (centerFeedbackNonce > 0) {
                delay(340L)
                centerFeedback = null
            }
        }
        LaunchedEffect(edgeTapNonce) {
            if (edgeTapNonce > 0) {
                delay(180L)
                edgeTapSide = null
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // OUTER VERTICAL PAGER (Instagram Reels — jump across distinct patterns)
            VerticalPager(
                state = verticalPagerState,
                beyondViewportPageCount = 1,
                key = { idx -> decks.getOrNull(idx)?.deckKey ?: idx },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("patterns_vertical_pager"),
            ) { patternPage ->
                val deck = decks.getOrNull(patternPage) ?: return@VerticalPager
                val horizontalPagerState = rememberPagerState(
                    initialPage = uiState.savedClipIndexFor(patternPage),
                    pageCount = { deck.clips.size },
                )

                // Sync user horizontal Story swipes -> ViewModel when settled
                LaunchedEffect(horizontalPagerState, patternPage) {
                    snapshotFlow { horizontalPagerState.settledPage }
                        .distinctUntilChanged()
                        .collect { settledClip ->
                            onSettledClip(patternPage, settledClip)
                        }
                }

                // Programmatic horizontal Story jumps (edge taps, segment taps, auto-advance, picker)
                LaunchedEffect(uiState.horizontalScrollNonce, patternPage) {
                    if (uiState.horizontalScrollNonce > 0 &&
                        uiState.horizontalScrollTargetPattern == patternPage
                    ) {
                        val targetClip = uiState.horizontalScrollTargetClip
                            .coerceIn(0, (deck.clips.size - 1).coerceAtLeast(0))
                        if (horizontalPagerState.currentPage != targetClip) {
                            val dist = abs(targetClip - horizontalPagerState.currentPage)
                            val isActiveVertical = verticalPagerState.currentPage == patternPage
                            if (motion.reducedMotion || !isActiveVertical || dist > 1) {
                                horizontalPagerState.scrollToPage(targetClip)
                            } else {
                                horizontalPagerState.animateScrollToPage(
                                    page = targetClip,
                                    animationSpec = spring(dampingRatio = 0.95f, stiffness = 950f),
                                )
                            }
                        }
                    }
                }

                // INNER HORIZONTAL PAGER (Instagram Stories — 5 distinct videos of the SAME pattern)
                HorizontalPager(
                    state = horizontalPagerState,
                    beyondViewportPageCount = 1,
                    key = { cIdx -> deck.clipKeyAt(cIdx) },
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .graphicsLayer {
                            if (!motion.reducedMotion) {
                                val vOffset = ((verticalPagerState.currentPage - patternPage) +
                                    verticalPagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                                val scale = 1f - abs(vOffset) * 0.05f
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - abs(vOffset) * 0.28f
                            }
                        }
                        .testTag(
                            if (patternPage == verticalPagerState.currentPage) {
                                "patterns_horizontal_pager"
                            } else {
                                "patterns_horizontal_pager_$patternPage"
                            },
                        ),
                ) { clipPage ->
                    val clipItem = deck.clips.getOrNull(clipPage) ?: return@HorizontalPager
                    val isSettledActive = patternPage == verticalPagerState.settledPage &&
                        clipPage == horizontalPagerState.settledPage &&
                        patternPage == uiState.activePatternIndex &&
                        clipPage == uiState.activeClipIndex
                    val isPlayingActive = isSettledActive && uiState.playerState.phase == PlaybackPhase.PLAYING

                    StoryClipStageCanvas(
                        displayPhrase = deck.displayPhrase,
                        clipItem = clipItem,
                        isSettledActive = isSettledActive,
                        isPlayingActive = isPlayingActive,
                        isLandscapeStage = isLandscapeStage,
                        isImmersiveCinema = isImmersiveCinema,
                        phase = if (isSettledActive) uiState.playerState.phase else PlaybackPhase.IDLE,
                        playerError = if (isSettledActive) uiState.playerError else null,
                        canMountWebView = canMountWebView,
                        webViewEpoch = webViewEpoch,
                        persistentWebView = persistentWebView,
                        displayCue = if (isSettledActive) uiState.primaryDisplayCue else clipItem.matchedCue,
                        analyzedByCueId = if (isSettledActive) uiState.analyzedByCueId else emptyMap(),
                        activeLookup = if (isSettledActive) uiState.activeLookup else null,
                        subtitleMode = uiState.subtitleMode,
                        onTapPreviousEdge = {
                            if (isSettledActive) {
                                edgeTapSide = StoryEdgeTapSide.LEFT
                                edgeTapNonce += 1
                                onStepPreviousStory()
                            }
                        },
                        onTapNextEdge = {
                            if (isSettledActive) {
                                edgeTapSide = StoryEdgeTapSide.RIGHT
                                edgeTapNonce += 1
                                onStepNextStory()
                            }
                        },
                        onTapCenter = {
                            if (isSettledActive) {
                                if (isLandscapeStage) {
                                    // YouTube-style clean toggle in Landscape Cinema (if paused, tapping center resumes)
                                    if (uiState.playerState.phase == PlaybackPhase.PAUSED ||
                                        uiState.playerState.phase == PlaybackPhase.ENDED
                                    ) {
                                        centerFeedback = StageCenterFeedback.PLAY
                                        centerFeedbackNonce += 1
                                        onTogglePlayPause()
                                        landscapeHudVisible = true
                                        landscapeHudTouchNonce += 1
                                    } else {
                                        landscapeHudVisible = !landscapeHudVisible
                                        if (landscapeHudVisible) {
                                            landscapeHudTouchNonce += 1
                                        }
                                    }
                                } else {
                                    // TikTok / Instagram Reels direct play/pause in Portrait
                                    val willPlay = uiState.playerState.phase != PlaybackPhase.PLAYING
                                    if (willPlay) {
                                        centerFeedback = StageCenterFeedback.PLAY
                                        centerFeedbackNonce += 1
                                    }
                                    onTogglePlayPause()
                                }
                            }
                        },
                        onHoldSpeedBoostChange = { boosting ->
                            if (boosting) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            holdSpeedBoostActive = boosting
                            onHoldSpeedBoost(boosting)
                        },
                        onRetry = onRetry,
                        onWordTapped = onWordTapped,
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .graphicsLayer {
                                if (!motion.reducedMotion) {
                                    val hOffset = ((horizontalPagerState.currentPage - clipPage) +
                                        horizontalPagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                                    val hScale = 1f - abs(hOffset) * 0.045f
                                    scaleX = hScale
                                    scaleY = hScale
                                    alpha = 1f - abs(hOffset) * 0.22f
                                }
                            },
                    )
                }
            }

            // Subtle Story Left/Right edge light sweep feedback
            StoryEdgeGlowOverlay(side = edgeTapSide)

            // Clean centered Play button ONLY when genuinely paused (zero random || pause icon!)
            PausedCenterPlayOverlay(
                visible = isExplicitlyPaused && uiState.playerError == null && !hasOpenModalSheet,
                onResume = {
                    centerFeedback = StageCenterFeedback.PLAY
                    centerFeedbackNonce += 1
                    onTogglePlayPause()
                },
                modifier = Modifier.align(Alignment.Center),
            )

            // Fleeting glass center feedback ONLY on Play resume or Replay
            StageCenterFeedbackBadge(
                feedback = centerFeedback,
                modifier = Modifier.align(Alignment.Center),
            )

            // TikTok-style 2× Hızlı hold speed pill
            SpeedBoost2xPill(
                visible = holdSpeedBoostActive,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .then(if (!isImmersiveCinema) Modifier.statusBarsPadding() else Modifier)
                    .padding(top = if (isLandscapeStage) 18.dp else 94.dp),
            )

            // TOP HUD: Portrait (Story Bar + Phrase Pill) vs Landscape Cinema (Whisper Story Bar + Auto-Hiding YouTube Controls)
            val visibleDeck = decks.getOrNull(verticalPagerState.currentPage) ?: uiState.currentDeck
            if (visibleDeck != null) {
                val visibleClipIndex = if (verticalPagerState.currentPage == uiState.activePatternIndex) {
                    uiState.activeClipIndex
                } else {
                    uiState.savedClipIndexFor(verticalPagerState.currentPage)
                }

                if (isLandscapeStage) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .horizontalCutoutSafePadding(enabled = isImmersiveCinema)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Whisper-thin Story progress bar always visible cleanly at the top edge
                        StorySegmentedProgressBar(
                            activeSegmentIndex = visibleClipIndex,
                            segmentCount = visibleDeck.clips.size,
                            segmentStartMs = uiState.segmentStartMs,
                            segmentEndMs = uiState.segmentEndMs,
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            onSelectSegment = { seg ->
                                landscapeHudTouchNonce += 1
                                onJumpToSegment(seg)
                            },
                            barHeight = if (landscapeHudVisible) 3.5.dp else 2.5.dp,
                            touchHeight = 18.dp,
                            subtleAlpha = if (landscapeHudVisible) 1f else 0.62f,
                        )

                        // Auto-hiding YouTube-style translucent cinema header
                        AnimatedVisibility(
                            visible = landscapeHudVisible && !holdSpeedBoostActive,
                            enter = fadeIn(tween(140)),
                            exit = fadeOut(tween(200)),
                        ) {
                            LandscapeCinemaControlRow(
                                displayPhrase = visibleDeck.displayPhrase,
                                meaningTr = visibleDeck.meaningTr,
                                isPlaying = isPlaying,
                                isImmersiveCinema = isImmersiveCinema,
                                onToggleFullscreen = {
                                    if (isImmersiveCinema) onExitFullscreen() else onEnterFullscreen()
                                },
                                onOpenPicker = {
                                    landscapeHudTouchNonce += 1
                                    onOpenPicker()
                                },
                                onTogglePlayPause = {
                                    landscapeHudTouchNonce += 1
                                    onTogglePlayPause()
                                },
                                onReplay = {
                                    landscapeHudTouchNonce += 1
                                    centerFeedback = StageCenterFeedback.REPLAY
                                    centerFeedbackNonce += 1
                                    onReplay()
                                },
                                onOpenControls = {
                                    landscapeHudTouchNonce += 1
                                    onOpenControls()
                                },
                            )
                        }
                    }
                } else {
                    // PORTRAIT TOP SAFE-AREA HUD: Interactive Instagram Story Bar + Floating Phrase Pill
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(ReelsTopVignette)
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        StorySegmentedProgressBar(
                            activeSegmentIndex = visibleClipIndex,
                            segmentCount = visibleDeck.clips.size,
                            segmentStartMs = uiState.segmentStartMs,
                            segmentEndMs = uiState.segmentEndMs,
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            onSelectSegment = onJumpToSegment,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            if (uiState.isCustomFocusStream) {
                                val backInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = onExitCustomFocus,
                                    interactionSource = backInteraction,
                                    shape = CircleShape,
                                    color = ReelsGlassFill,
                                    border = BorderStroke(1.dp, ReelsGlassBorder),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .snappyPressScale(backInteraction, pressedScale = 0.94f)
                                        .testTag("patterns_exit_custom_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.patterns_back_to_stream),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                        )
                                    }
                                }
                            }

                            FloatingPhrasePill(
                                displayPhrase = visibleDeck.displayPhrase,
                                meaningTr = visibleDeck.meaningTr,
                                onClick = onOpenPicker,
                            )
                        }
                    }
                }
            }

            // PORTRAIT BOTTOM-RIGHT THUMB-ZONE GLASS ACTION RAIL (Consolidated to 3 clean buttons)
            if (!isLandscapeStage) {
                ReelsRightActionRail(
                    onReplay = {
                        centerFeedback = StageCenterFeedback.REPLAY
                        centerFeedbackNonce += 1
                        onReplay()
                    },
                    onEnterFullscreen = onEnterFullscreen,
                    onOpenControls = onOpenControls,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 26.dp),
                )
            }

            // Whisper first-visit vertical swipe cue in Portrait (disappears permanently after first vertical swipe)
            if (!isLandscapeStage && !hasSwipedVertically && decks.size > 1 && verticalPagerState.currentPage == 0) {
                FirstSwipeWhisperHint(
                    onTapNext = {
                        onVerticalSwipeSeen()
                        scope.launch {
                            verticalPagerState.animateScrollToPage(1)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun StoryClipStageCanvas(
    displayPhrase: String,
    clipItem: ContextChainClipItem,
    isSettledActive: Boolean,
    isPlayingActive: Boolean,
    isLandscapeStage: Boolean,
    isImmersiveCinema: Boolean,
    phase: PlaybackPhase,
    playerError: YouTubePlayerError?,
    canMountWebView: Boolean,
    webViewEpoch: Int,
    persistentWebView: @Composable (Int) -> Unit,
    displayCue: SceneCue?,
    analyzedByCueId: Map<String, AnalyzedSentence>,
    activeLookup: ActiveWordLookupState?,
    subtitleMode: SubtitleMode,
    onTapPreviousEdge: () -> Unit,
    onTapNextEdge: () -> Unit,
    onTapCenter: () -> Unit,
    onHoldSpeedBoostChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onWordTapped: (SceneCue, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clip = clipItem.clip
    val latestOnPrev by rememberUpdatedState(onTapPreviousEdge)
    val latestOnNext by rememberUpdatedState(onTapNextEdge)
    val latestOnCenter by rememberUpdatedState(onTapCenter)
    val latestOnBoost by rememberUpdatedState(onHoldSpeedBoostChange)
    val latestIsPlaying by rememberUpdatedState(isPlayingActive)
    val latestIsLandscape by rememberUpdatedState(isLandscapeStage)

    Box(
        modifier = modifier
            .drawWithCache {
                val glow = Brush.radialGradient(
                    colors = listOf(
                        Color(0x202A3B5A),
                        Color(0x10F5B749),
                        ReelsObsidian,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.44f),
                    radius = size.maxDimension * 0.68f,
                )
                onDrawBehind {
                    drawRect(color = ReelsObsidian)
                    if (!isLandscapeStage) {
                        drawRect(brush = glow)
                    }
                }
            },
    ) {
        // Exact mathematical 16:9 Cinema Stage — ZERO clipping in Landscape & Tablets, balanced in Portrait
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (isLandscapeStage) 0.dp else 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            val maxW = if (isLandscapeStage) maxWidth else minOf(maxWidth, 680.dp)
            val maxH = if (isLandscapeStage) maxHeight else maxHeight * 0.56f
            val stageW = minOf(maxW, maxH * (16f / 9f))
            val stageH = stageW * (9f / 16f)

            Box(
                modifier = Modifier
                    .size(width = stageW, height = stageH)
                    .background(Color.Black)
                    .testTag(if (isSettledActive) "patterns_youtube_viewport" else "patterns_poster_stage"),
                contentAlignment = Alignment.Center,
            ) {
                if (isSettledActive && canMountWebView && playerError == null) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        persistentWebView(webViewEpoch)
                    }
                }

                ReelPosterCurtain(
                    videoId = clip.videoId,
                    visible = !isPlayingActive,
                    modifier = Modifier.fillMaxSize(),
                )

                if (isSettledActive &&
                    playerError == null &&
                    (phase == PlaybackPhase.LOADING || phase == PlaybackPhase.BUFFERING)
                ) {
                    CircularProgressIndicator(
                        color = ReelsAmberGlow.copy(alpha = 0.9f),
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(32.dp),
                    )
                }

                if (isSettledActive && playerError != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xCC06080D))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = ReelsAmberGlow,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = playerError.titleTr,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(onClick = onRetry) {
                            Text(text = stringResource(R.string.player_error_retry))
                        }
                    }
                }
            }
        }

        // Full-stage zero-latency Instagram Story × Reels × TikTok gesture layer:
        // Left edge tap = Previous Story | Right edge tap = Next Story
        // Center tap = Play/Pause (Portrait) or Cinema HUD toggle (Landscape)
        // Long-press = 2× Hızlı TikTok speed boost
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isSettledActive) {
                    var holdingBoost = false
                    detectTapGestures(
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                if (holdingBoost) {
                                    holdingBoost = false
                                    latestOnBoost(false)
                                }
                            }
                        },
                        onLongPress = {
                            if (latestIsPlaying) {
                                holdingBoost = true
                                latestOnBoost(true)
                            }
                        },
                        onTap = { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val frac = offset.x / w
                            val edgeBand = if (latestIsLandscape) 0.22f else 0.26f
                            when {
                                frac < edgeBand -> latestOnPrev()
                                frac > (1f - edgeBand) -> latestOnNext()
                                else -> latestOnCenter()
                            }
                        },
                    )
                },
        )

        // Bottom atmospheric vignette + Hero Interactive Dual Subtitles (above tap layer so word taps never skip Story)
        Box(
            modifier = Modifier
                .align(if (isLandscapeStage) Alignment.BottomCenter else Alignment.BottomStart)
                .fillMaxWidth()
                .background(ReelsBottomVignette)
                .horizontalCutoutSafePadding(enabled = isImmersiveCinema)
                .padding(
                    start = if (isLandscapeStage) 32.dp else 18.dp,
                    end = if (isLandscapeStage) 32.dp else 76.dp,
                    top = if (isLandscapeStage) 28.dp else 44.dp,
                    bottom = if (isLandscapeStage) 18.dp else 30.dp,
                ),
            contentAlignment = if (isLandscapeStage) Alignment.BottomCenter else Alignment.BottomStart,
        ) {
            if (displayCue != null && subtitleMode != SubtitleMode.OFF) {
                val analyzed = analyzedByCueId[displayCue.cueId]
                val selectedIndices = if (activeLookup?.cue?.cueId == displayCue.cueId) {
                    activeLookup.result.selectedEnglishWordIndices
                } else {
                    emptySet()
                }
                val alignedTrIndices = if (activeLookup?.cue?.cueId == displayCue.cueId) {
                    activeLookup.result.alignedTurkishWordIndices
                } else {
                    emptySet()
                }
                val heroShadow = remember {
                    Shadow(
                        color = Color(0xD9000000),
                        offset = Offset(0f, 2f),
                        blurRadius = 9f,
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isLandscapeStage) 4.dp else 6.dp),
                    horizontalAlignment = if (isLandscapeStage) Alignment.CenterHorizontally else Alignment.Start,
                    modifier = Modifier
                        .widthIn(max = if (isLandscapeStage) 640.dp else 560.dp)
                        .testTag(
                            if (isSettledActive) "patterns_hero_subtitle" else "patterns_preview_subtitle",
                        ),
                ) {
                    InteractiveEnglishSubtitleText(
                        textEn = displayCue.textEn,
                        analyzed = analyzed,
                        selectedWordIndices = selectedIndices,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = if (isLandscapeStage) 19.sp else 21.sp,
                            lineHeight = if (isLandscapeStage) 25.sp else 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = if (isLandscapeStage) TextAlign.Center else TextAlign.Start,
                            shadow = heroShadow,
                        ),
                        color = Color.White,
                        onWordTap = if (isSettledActive) { wordIdx -> onWordTapped(displayCue, wordIdx) } else null,
                        highlightedPhrase = displayPhrase,
                    )
                    if (subtitleMode == SubtitleMode.EN_TR) {
                        AlignedTurkishSubtitleText(
                            textTr = displayCue.textTr,
                            alignedWordIndices = alignedTrIndices,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = if (isLandscapeStage) 14.sp else 15.sp,
                                lineHeight = if (isLandscapeStage) 19.sp else 21.sp,
                                textAlign = if (isLandscapeStage) TextAlign.Center else TextAlign.Start,
                                shadow = heroShadow,
                            ),
                            color = Color.White.copy(alpha = 0.76f),
                        )
                    }
                }
            }
        }
    }
}
