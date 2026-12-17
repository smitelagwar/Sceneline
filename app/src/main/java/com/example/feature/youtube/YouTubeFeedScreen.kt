package com.example.feature.youtube

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.snappyPressScale
import com.example.core.design.components.RecoverableErrorPanel
import com.example.core.design.components.SceneLineLogoMark
import com.example.core.model.AnalyzedSentence
import com.example.core.model.SceneCue
import com.example.core.model.SubtitleMode
import com.example.core.model.YouTubeFocusVocab
import com.example.core.model.YouTubeReferenceClip
import com.example.feature.player.ActiveWordLookupState
import com.example.feature.player.AlignedTurkishSubtitleText
import com.example.feature.player.InteractiveEnglishSubtitleText
import com.example.feature.player.WordLookupBottomSheet

/**
 * Opening screen: Sequential Online Scene Feed ("Sahne Akışı").
 *
 * Uses the unified [SceneCinemaViewport] over our persistent `±5` + Random preloaded YouTube
 * multi-slot deck, stripped of all redundant chips and verbose text for instant focus and clarity.
 */
@Composable
fun YouTubeFeedScreen(
    viewModel: YouTubeFeedViewModel,
    onOpenSettings: () -> Unit,
    onSwitchToOfflineCatalog: () -> Unit,
    onOpenOfflineClip: (String) -> Unit,
    modifier: Modifier = Modifier,
    onFullscreenChange: (Boolean) -> Unit = {},
    canMountWebView: Boolean = true,
    externalWebViewSlot: (@Composable () -> Unit)? = null,
    onCountWordInOtherScenes: (suspend (phrase: String, excludeReferenceId: String?) -> Int)? = null,
    onOpenPhraseChain: ((phrase: String, meaningTr: String?, excludeReferenceId: String?) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val uiState by viewModel.chromeUiState.collectAsStateWithLifecycle()
    val webViewEpoch by viewModel.webViewEpoch.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSubtitlesSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var isScreenLocked by rememberSaveable { mutableStateOf(false) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var lockFlashNonce by remember { mutableIntStateOf(0) }

    val anySheetOpen = showQueueSheet || showSubtitlesSheet || showSettingsSheet || uiState.activeLookup != null
    val effectiveFullscreen = isFullscreen && uiState.playerError == null && uiState.currentScene != null

    // If a playback error happens while in fullscreen, exit fullscreen cleanly so Retry never jars orientation
    LaunchedEffect(uiState.playerError != null) {
        if (uiState.playerError != null && isFullscreen) {
            isScreenLocked = false
            isFullscreen = false
        }
    }

    // Never auto-advance behind an open Subtitles, Settings, Queue, or Word Lookup sheet
    LaunchedEffect(anySheetOpen) {
        if (anySheetOpen && uiState.hasActiveUpNextCountdown) {
            viewModel.cancelUpNextCountdown()
        }
    }

    FullscreenSystemBarsEffect(
        isFullscreen = effectiveFullscreen,
        isScreenLocked = isScreenLocked,
        reassertImmersiveTrigger = anySheetOpen,
        onExitFullscreen = {
            isScreenLocked = false
            isFullscreen = false
        },
        onBackBlockedByLock = {
            lockFlashNonce += 1
        },
    )

    LaunchedEffect(effectiveFullscreen) {
        onFullscreenChange(effectiveFullscreen)
    }

    DisposableEffect(Unit) {
        onDispose {
            onFullscreenChange(false)
        }
    }

    // Single persistent hardened YouTube WebView moved seamlessly between portrait 16:9 and
    // landscape Fullscreen with ZERO reload. When hosted by SceneNavigation, externalWebViewSlot
    // keeps the same WebView alive across top-level tab switches so returning to Feed is instant.
    val localPersistentWebView = remember(viewModel) {
        movableContentOf<Int> { epoch ->
            key(epoch) {
                HardenedWebViewHost(
                    onAttachWebView = viewModel::attachWebView,
                    onDetachWebView = viewModel::detachWebView,
                    webViewFactory = viewModel::acquireWebView,
                    onReleaseWebView = viewModel::parkWebView,
                )
            }
        }
    }
    val currentWebViewSlot: @Composable () -> Unit = remember(externalWebViewSlot, canMountWebView, webViewEpoch) {
        {
            if (externalWebViewSlot != null) {
                externalWebViewSlot()
            } else if (canMountWebView) {
                localPersistentWebView(webViewEpoch)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SceneTheme.colors.videoStageBackdrop),
                )
            }
        }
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
        }
    }

    val openExternalUrl: (String) -> Unit = remember(context) {
        { url -> openExternalHttpsUrl(context, url) }
    }
    val onPreviousSceneClick = remember(viewModel) { { viewModel.previousScene(autoPlay = true) } }
    val onNextSceneClick = remember(viewModel) { { viewModel.nextScene(autoPlay = true) } }
    val onRandomSceneClick = remember(viewModel) { { viewModel.randomScene(autoPlay = true) } }
    val onOpenQueueClick = remember(viewModel) {
        {
            viewModel.openQueueSheet()
            showQueueSheet = true
        }
    }
    val onOpenSubtitlesClick = remember { { showSubtitlesSheet = true } }
    val onOpenSettingsClick = remember { { showSettingsSheet = true } }
    val onToggleScreenLockClick = remember { { isScreenLocked = !isScreenLocked } }
    val onEnterFullscreenClick = remember { { isFullscreen = true } }
    val onExitFullscreenClick = remember {
        {
            isScreenLocked = false
            isFullscreen = false
        }
    }

    val activeLookup = uiState.activeLookup
    if (activeLookup != null) {
        var otherScenesCount by remember(activeLookup.result.lemma, uiState.currentScene?.referenceId) {
            mutableIntStateOf(0)
        }
        val lookupLemma = activeLookup.result.lemma
        val currentRefId = uiState.currentScene?.referenceId
        LaunchedEffect(lookupLemma, currentRefId, onCountWordInOtherScenes) {
            otherScenesCount = if (onCountWordInOtherScenes != null) {
                onCountWordInOtherScenes(lookupLemma, currentRefId)
            } else {
                0
            }
        }
        WordLookupBottomSheet(
            result = activeLookup.result,
            isSaved = uiState.savedLexiconKeys.contains(activeLookup.result.targetKey),
            showInspectSingleWordOption = activeLookup.result.isPhrase,
            onToggleSave = viewModel::toggleSaveActiveLookup,
            onInspectSingleWord = viewModel::inspectSingleWordInActiveLookup,
            onReplaySceneCue = if (uiState.currentScene?.hasLicensedTranscript == true) {
                {
                    viewModel.dismissWordLookup(resumeIfWasPlaying = false)
                    viewModel.seekToCue(activeLookup.cue)
                }
            } else {
                null
            },
            hearInOtherScenesCount = otherScenesCount,
            onHearInOtherScenes = if (otherScenesCount >= 1 && onOpenPhraseChain != null) {
                {
                    viewModel.dismissWordLookup(resumeIfWasPlaying = false)
                    isFullscreen = false
                    onOpenPhraseChain(lookupLemma, activeLookup.result.tr, currentRefId)
                }
            } else {
                null
            },
            onDismiss = { viewModel.dismissWordLookup(resumeIfWasPlaying = true) },
        )
    }

    if (showQueueSheet && uiState.filteredSceneCount > 0) {
        val queueState by viewModel.queueUiState.collectAsStateWithLifecycle()
        YouTubeSceneQueueSheet(
            queueState = queueState,
            activeReferenceId = uiState.currentScene?.referenceId,
            onSearchQueryChanged = viewModel::onQueueSearchQueryChanged,
            onLoadNextPage = viewModel::loadNextQueuePage,
            onSelectScene = { id -> viewModel.selectSceneById(id, autoPlay = true) },
            onDismiss = {
                showQueueSheet = false
                viewModel.closeQueueSheet()
            },
        )
    }

    if (showSubtitlesSheet) {
        YouTubeSubtitlesSheet(
            subtitleMode = uiState.subtitleMode,
            textScale = uiState.subtitleTextScale,
            backdropStyle = uiState.subtitleBackdropStyle,
            onSelectSubtitleMode = viewModel::setSubtitleMode,
            onSelectTextScale = viewModel::setSubtitleTextScale,
            onSelectBackdropStyle = viewModel::setSubtitleBackdropStyle,
            onDismiss = { showSubtitlesSheet = false },
        )
    }

    if (showSettingsSheet) {
        YouTubePlayerSettingsSheet(
            uiState = uiState,
            onSelectQuality = viewModel::setPreferredQuality,
            onSelectSpeed = viewModel::setSpeed,
            onToggleMute = viewModel::toggleMute,
            onToggleLoop = viewModel::toggleLoopSegment,
            onToggleAutoAdvance = viewModel::toggleAutoAdvance,
            onLockScreen = { isScreenLocked = true },
            onDismiss = { showSettingsSheet = false },
        )
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("youtube_feed_screen"),
        color = MaterialTheme.colorScheme.background,
    ) {
        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            uiState.loadError != null || uiState.currentScene == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SceneTheme.spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    RecoverableErrorPanel(
                        title = stringResource(R.string.feed_load_error_title),
                        detail = uiState.loadError ?: stringResource(R.string.feed_load_error_body),
                        onRetry = viewModel::loadFeed,
                    )
                }
            }

            else -> {
                val scene = uiState.currentScene!!
                if (effectiveFullscreen) {
                    YouTubeCinemaViewport(
                        scene = scene,
                        uiState = uiState,
                        isFullscreen = true,
                        isScreenLocked = isScreenLocked,
                        webViewSlot = currentWebViewSlot,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeekToPositionMs = viewModel::seekToPositionMs,
                        onPreviousCue = viewModel::jumpToPreviousCue,
                        onNextCue = viewModel::jumpToNextCue,
                        onReplayScene = viewModel::replayCurrentScene,
                        onPreviousScene = onPreviousSceneClick,
                        onNextScene = onNextSceneClick,
                        onRandomScene = onRandomSceneClick,
                        onToggleMute = viewModel::toggleMute,
                        onOpenSubtitlesSheet = onOpenSubtitlesClick,
                        onOpenSettingsSheet = onOpenSettingsClick,
                        onToggleScreenLock = onToggleScreenLockClick,
                        onWordTapped = viewModel::onWordTappedInCue,
                        onToggleFullscreen = onExitFullscreenClick,
                        hasOpenOverlay = anySheetOpen,
                        lockFlashNonce = lockFlashNonce,
                        onOpenQueueSheet = onOpenQueueClick,
                        onCancelUpNext = viewModel::cancelUpNextCountdown,
                        onPlayUpNextNow = viewModel::playUpNextNow,
                        onHoldSpeedBoostChange = viewModel::setTemporarySpeedBoost,
                        playbackPositionMsFlow = viewModel.playbackPositionMs,
                        upNextCountdownFlow = viewModel.upNextCountdownState,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isWideLayout = maxWidth >= 840.dp
                        if (isWideLayout) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = SceneTheme.spacing.md, vertical = SceneTheme.spacing.sm),
                                horizontalArrangement = Arrangement.spacedBy(SceneTheme.spacing.md),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .fillMaxHeight(),
                                    verticalArrangement = Arrangement.spacedBy(SceneTheme.spacing.sm),
                                ) {
                                    FeedHeaderBar(
                                        isOnline = uiState.isOnline,
                                        activeIndex = uiState.activeIndex,
                                        filteredCount = uiState.filteredSceneCount,
                                        onOpenQueue = onOpenQueueClick,
                                        onOpenSettings = onOpenSettings,
                                        onBack = onBack,
                                    )
                                    FeedCefrFilterRow(
                                        selectedCefr = uiState.selectedCefr,
                                        totalSceneCount = uiState.totalSceneCount,
                                        availableCefrLevels = uiState.availableCefrLevels,
                                        onSelectCefr = viewModel::selectCefrFilter,
                                    )
                                    FeedYouTubeViewportOrFallback(
                                        scene = scene,
                                        uiState = uiState,
                                        isScreenLocked = isScreenLocked,
                                        hasOpenOverlay = anySheetOpen,
                                        viewModel = viewModel,
                                        webViewSlot = currentWebViewSlot,
                                        onPreviousScene = onPreviousSceneClick,
                                        onNextScene = onNextSceneClick,
                                        onRandomScene = onRandomSceneClick,
                                        onToggleFullscreen = onEnterFullscreenClick,
                                        onOpenSubtitlesSheet = onOpenSubtitlesClick,
                                        onOpenSettingsSheet = onOpenSettingsClick,
                                        onToggleScreenLock = onToggleScreenLockClick,
                                        onOpenExternal = { openExternalUrl(scene.watchUrl) },
                                        onSwitchToOffline = {
                                            scene.linkedOfflineClipId?.let(onOpenOfflineClip) ?: onSwitchToOfflineCatalog()
                                        },
                                    )
                                    SequentialSceneStepperBar(
                                        canControlPlayer = uiState.playerError == null,
                                        hasPrevious = uiState.hasPrevious,
                                        hasNext = uiState.hasNext,
                                        canRandom = uiState.canRandom,
                                        onPrevious = onPreviousSceneClick,
                                        onRandom = onRandomSceneClick,
                                        onReplay = viewModel::replayCurrentScene,
                                        onNext = onNextSceneClick,
                                    )
                                }

                                FeedTranscriptPane(
                                    scene = scene,
                                    sceneTransitionDirection = uiState.sceneTransitionDirection,
                                    activeCues = uiState.activeCues,
                                    analyzedByCueId = uiState.analyzedByCueId,
                                    activeLookup = uiState.activeLookup,
                                    subtitleMode = uiState.subtitleMode,
                                    onCueSelected = viewModel::seekToCue,
                                    onFocusVocabTapped = viewModel::onFocusVocabTapped,
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .fillMaxHeight(),
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                FeedHeaderBar(
                                    isOnline = uiState.isOnline,
                                    activeIndex = uiState.activeIndex,
                                    filteredCount = uiState.filteredSceneCount,
                                    onOpenQueue = onOpenQueueClick,
                                    onOpenSettings = onOpenSettings,
                                    onBack = onBack,
                                    modifier = Modifier.padding(horizontal = SceneTheme.spacing.md, vertical = 6.dp),
                                )
                                FeedCefrFilterRow(
                                    selectedCefr = uiState.selectedCefr,
                                    totalSceneCount = uiState.totalSceneCount,
                                    availableCefrLevels = uiState.availableCefrLevels,
                                    onSelectCefr = viewModel::selectCefrFilter,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                                FeedYouTubeViewportOrFallback(
                                    scene = scene,
                                    uiState = uiState,
                                    isScreenLocked = isScreenLocked,
                                    hasOpenOverlay = anySheetOpen,
                                    viewModel = viewModel,
                                    webViewSlot = currentWebViewSlot,
                                    onPreviousScene = onPreviousSceneClick,
                                    onNextScene = onNextSceneClick,
                                    onRandomScene = onRandomSceneClick,
                                    onToggleFullscreen = onEnterFullscreenClick,
                                    onOpenSubtitlesSheet = onOpenSubtitlesClick,
                                    onOpenSettingsSheet = onOpenSettingsClick,
                                    onToggleScreenLock = onToggleScreenLockClick,
                                    onOpenExternal = { openExternalUrl(scene.watchUrl) },
                                    onSwitchToOffline = {
                                        scene.linkedOfflineClipId?.let(onOpenOfflineClip) ?: onSwitchToOfflineCatalog()
                                    },
                                    modifier = Modifier.padding(horizontal = SceneTheme.spacing.md),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                SequentialSceneStepperBar(
                                    canControlPlayer = uiState.playerError == null,
                                    hasPrevious = uiState.hasPrevious,
                                    hasNext = uiState.hasNext,
                                    canRandom = uiState.canRandom,
                                    onPrevious = onPreviousSceneClick,
                                    onRandom = onRandomSceneClick,
                                    onReplay = viewModel::replayCurrentScene,
                                    onNext = onNextSceneClick,
                                    modifier = Modifier.padding(horizontal = SceneTheme.spacing.md),
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                FeedTranscriptPane(
                                    scene = scene,
                                    sceneTransitionDirection = uiState.sceneTransitionDirection,
                                    activeCues = uiState.activeCues,
                                    analyzedByCueId = uiState.analyzedByCueId,
                                    activeLookup = uiState.activeLookup,
                                    subtitleMode = uiState.subtitleMode,
                                    onCueSelected = viewModel::seekToCue,
                                    onFocusVocabTapped = viewModel::onFocusVocabTapped,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedHeaderBar(
    isOnline: Boolean,
    activeIndex: Int,
    filteredCount: Int,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("feed_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.player_back_cd),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        SceneLineLogoMark(size = 28.dp)

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.feed_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isOnline) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = stringResource(R.string.youtube_offline_status_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val queueInteraction = remember { MutableInteractionSource() }
        Surface(
            onClick = onOpenQueue,
            interactionSource = queueInteraction,
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .snappyPressScale(queueInteraction, pressedScale = 0.94f)
                .testTag("feed_queue_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = stringResource(R.string.feed_queue_cd),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${activeIndex + 1} / $filteredCount",
                    style = TimecodeTextStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("feed_settings_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = stringResource(R.string.settings_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FeedCefrFilterRow(
    selectedCefr: String?,
    totalSceneCount: Int,
    availableCefrLevels: List<String>,
    onSelectCefr: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Fixed small chip set (<= 7 items): horizontalScroll Row avoids LazyRow SubcomposeLayout & prefetch overhead.
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = SceneTheme.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val allInteraction = remember { MutableInteractionSource() }
        FilterChip(
            selected = selectedCefr == null,
            onClick = { onSelectCefr(null) },
            interactionSource = allInteraction,
            label = {
                Text(
                    text = stringResource(R.string.feed_filter_all_count, totalSceneCount),
                    style = MaterialTheme.typography.labelMedium,
                )
            },
            modifier = Modifier
                .snappyPressScale(allInteraction, pressedScale = 0.94f)
                .testTag("feed_filter_all"),
        )
        for (level in availableCefrLevels) {
            key(level) {
                val levelInteraction = remember(level) { MutableInteractionSource() }
                FilterChip(
                    selected = selectedCefr == level,
                    onClick = { onSelectCefr(level) },
                    interactionSource = levelInteraction,
                    label = { Text(text = level, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier
                        .snappyPressScale(levelInteraction, pressedScale = 0.94f)
                        .testTag("feed_filter_$level"),
                )
            }
        }
    }
}

@Composable
private fun FeedYouTubeViewportOrFallback(
    scene: YouTubeReferenceClip,
    uiState: YouTubeFeedUiState,
    isScreenLocked: Boolean,
    hasOpenOverlay: Boolean,
    viewModel: YouTubeFeedViewModel,
    webViewSlot: @Composable () -> Unit,
    onPreviousScene: () -> Unit,
    onNextScene: () -> Unit,
    onRandomScene: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onToggleScreenLock: () -> Unit,
    onOpenExternal: () -> Unit,
    onSwitchToOffline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val error = uiState.playerError
    if (error != null) {
        YouTubeFallbackCard(
            error = error,
            hasOfflineAlternative = scene.linkedOfflineClipId != null,
            onRetry = { viewModel.retryLoad(forceAttempt = true) },
            onOpenExternal = onOpenExternal,
            onOpenOfflineAlternative = onSwitchToOffline,
            modifier = modifier.fillMaxWidth(),
        )
    } else {
        YouTubeCinemaViewport(
            scene = scene,
            uiState = uiState,
            isFullscreen = false,
            isScreenLocked = isScreenLocked,
            webViewSlot = webViewSlot,
            onTogglePlayPause = viewModel::togglePlayPause,
            onSeekToPositionMs = viewModel::seekToPositionMs,
            onPreviousCue = viewModel::jumpToPreviousCue,
            onNextCue = viewModel::jumpToNextCue,
            onReplayScene = viewModel::replayCurrentScene,
            onPreviousScene = onPreviousScene,
            onNextScene = onNextScene,
            onRandomScene = onRandomScene,
            onToggleMute = viewModel::toggleMute,
            onOpenSubtitlesSheet = onOpenSubtitlesSheet,
            onOpenSettingsSheet = onOpenSettingsSheet,
            onToggleScreenLock = onToggleScreenLock,
            onWordTapped = viewModel::onWordTappedInCue,
            onToggleFullscreen = onToggleFullscreen,
            hasOpenOverlay = hasOpenOverlay,
            onCancelUpNext = viewModel::cancelUpNextCountdown,
            onPlayUpNextNow = viewModel::playUpNextNow,
            onHoldSpeedBoostChange = viewModel::setTemporarySpeedBoost,
            playbackPositionMsFlow = viewModel.playbackPositionMs,
            upNextCountdownFlow = viewModel.upNextCountdownState,
            modifier = modifier,
        )
    }
}

@Composable
private fun SequentialSceneStepperBar(
    canControlPlayer: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    canRandom: Boolean,
    onPrevious: () -> Unit,
    onRandom: () -> Unit,
    onReplay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    val coroutineScope = rememberCoroutineScope()
    val prevInteraction = remember { MutableInteractionSource() }
    val randomInteraction = remember { MutableInteractionSource() }
    val replayInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }
    val replaySpin = remember { Animatable(0f) }
    val randomTilt = remember { Animatable(0f) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onPrevious,
            enabled = hasPrevious,
            interactionSource = prevInteraction,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .snappyPressScale(prevInteraction, enabled = hasPrevious, pressedScale = 0.94f)
                .testTag("feed_prev_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.feed_prev_scene_cta),
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.feed_prev_scene_cta),
                maxLines = 1,
            )
        }

        OutlinedButton(
            onClick = {
                if (!motion.reducedMotion) {
                    coroutineScope.launch {
                        randomTilt.snapTo(20f)
                        randomTilt.animateTo(0f, animationSpec = motion.snappySpring())
                    }
                }
                onRandom()
            },
            enabled = canRandom,
            interactionSource = randomInteraction,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .snappyPressScale(randomInteraction, enabled = canRandom, pressedScale = 0.92f)
                .testTag("feed_random_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.feed_random_scene_cd),
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = randomTilt.value },
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.feed_random_scene_cta),
                maxLines = 1,
            )
        }

        OutlinedButton(
            onClick = {
                if (!motion.reducedMotion) {
                    coroutineScope.launch {
                        replaySpin.snapTo(0f)
                        replaySpin.animateTo(
                            targetValue = -360f,
                            animationSpec = tween(durationMillis = 240, easing = motion.emphasizedDecelerate),
                        )
                    }
                }
                onReplay()
            },
            enabled = canControlPlayer,
            interactionSource = replayInteraction,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .snappyPressScale(replayInteraction, enabled = canControlPlayer, pressedScale = 0.92f)
                .testTag("feed_replay_button"),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Replay,
                contentDescription = stringResource(R.string.feed_replay_scene_cd),
                modifier = Modifier
                    .size(19.dp)
                    .graphicsLayer { rotationZ = replaySpin.value },
            )
        }

        Button(
            onClick = onNext,
            enabled = hasNext,
            interactionSource = nextInteraction,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .snappyPressScale(nextInteraction, enabled = hasNext, pressedScale = 0.95f)
                .testTag("feed_next_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = stringResource(R.string.feed_next_scene_cta),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun FeedTranscriptPane(
    scene: YouTubeReferenceClip,
    sceneTransitionDirection: Int,
    activeCues: List<SceneCue>,
    analyzedByCueId: Map<String, AnalyzedSentence>,
    activeLookup: ActiveWordLookupState?,
    subtitleMode: SubtitleMode,
    onCueSelected: (SceneCue) -> Unit,
    onFocusVocabTapped: (YouTubeFocusVocab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    val listState = rememberLazyListState()
    val activeCueIds = remember(activeCues) {
        activeCues.map { it.cueId }.toSet()
    }
    val firstActiveCueId = activeCues.firstOrNull()?.cueId

    // Lightweight single-pass GPU slide/fade when switching scenes (avoids keeping TWO LazyColumns
    // simultaneously composed & measured during AnimatedContent transitions!)
    val enterShiftPx = remember { Animatable(0f) }
    val enterAlpha = remember { Animatable(1f) }
    LaunchedEffect(scene.referenceId) {
        listState.scrollToItem(0)
        if (!motion.reducedMotion) {
            enterShiftPx.snapTo(sceneTransitionDirection * 24f)
            enterAlpha.snapTo(0.72f)
            launch {
                enterShiftPx.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = motion.sceneSwitchMs, easing = motion.emphasizedDecelerate),
                )
            }
            enterAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = motion.sceneSwitchMs, easing = motion.emphasizedDecelerate),
            )
        } else {
            enterShiftPx.snapTo(0f)
            enterAlpha.snapTo(1f)
        }
    }

    LaunchedEffect(scene.referenceId, firstActiveCueId) {
        if (firstActiveCueId != null) {
            val cueIdx = scene.licensedCues.indexOfFirst { it.cueId == firstActiveCueId }
            if (cueIdx >= 0) {
                val targetListIndex = cueIdx + 1 // 0: compact title header
                val isVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetListIndex }
                if (!isVisible) {
                    if (motion.reducedMotion) {
                        listState.scrollToItem(targetListIndex)
                    } else {
                        listState.animateScrollToItem(targetListIndex)
                    }
                }
            }
        }
    }

    val segStartMs = scene.startSeconds * 1_000L
    val segEndMs = (scene.endSeconds * 1_000L).coerceAtLeast(segStartMs + 1_000L)

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = enterShiftPx.value
                alpha = enterAlpha.value
            }
            .testTag("feed_transcript_pane"),
        contentPadding = PaddingValues(
            start = SceneTheme.spacing.md,
            end = SceneTheme.spacing.md,
            top = 4.dp,
            bottom = SceneTheme.spacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "scene_meta_${scene.referenceId}", contentType = "feed_scene_meta") {
            val durationSec = (scene.endSeconds - scene.startSeconds).coerceAtLeast(1)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = scene.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = "${scene.cefrEstimate} · ${stringResource(R.string.feed_clip_duration_sec, durationSec)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        if (scene.hasLicensedTranscript) {
            items(scene.licensedCues, key = { it.cueId }, contentType = { "feed_cue_row" }) { cue ->
                val isActive = cue.cueId in activeCueIds
                val analyzed = analyzedByCueId[cue.cueId]
                val selectedIndices = if (activeLookup?.cue?.cueId == cue.cueId) {
                    activeLookup.result.selectedEnglishWordIndices
                } else {
                    emptySet()
                }
                val alignedTurkishIndices = if (activeLookup?.cue?.cueId == cue.cueId) {
                    activeLookup.result.alignedTurkishWordIndices
                } else {
                    emptySet()
                }
                val cardBgColor = if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
                val cardBorderColor = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    SceneTheme.colors.subtleDivider
                }
                val relativeCueLabel = remember(cue.cueId, cue.startMs, segStartMs, segEndMs) {
                    val relativeCueMs = CueNavigationPolicy.relativeCueOffsetMs(
                        cueStartMs = cue.startMs,
                        segmentStartMs = segStartMs,
                        segmentEndMs = segEndMs,
                    )
                    CueNavigationPolicy.formatRelativeClipTime(relativeCueMs)
                }

                val cueInteraction = remember(cue.cueId) { MutableInteractionSource() }
                Surface(
                    onClick = { onCueSelected(cue) },
                    interactionSource = cueInteraction,
                    shape = RoundedCornerShape(12.dp),
                    color = cardBgColor,
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = cardBorderColor,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .snappyPressScale(cueInteraction, pressedScale = 0.98f)
                        .testTag("feed_cue_${cue.cueId}"),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(vertical = 8.dp)
                                    .width(3.dp)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        Column(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = cue.speaker ?: "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = relativeCueLabel,
                                    style = TimecodeTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            if (subtitleMode != SubtitleMode.OFF) {
                                InteractiveEnglishSubtitleText(
                                    textEn = cue.textEn,
                                    analyzed = analyzed,
                                    selectedWordIndices = selectedIndices,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    onWordTap = null,
                                )
                                if (subtitleMode == SubtitleMode.EN_TR) {
                                    AlignedTurkishSubtitleText(
                                        textTr = cue.textTr,
                                        alignedWordIndices = alignedTurkishIndices,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.feed_cue_hidden_tap_to_seek),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (scene.originalStudyGuideTr.isNotBlank()) {
                item(key = "study_guide_${scene.referenceId}", contentType = "feed_study_guide") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("feed_study_guide_card"),
                    ) {
                        Text(
                            text = scene.originalStudyGuideTr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                        )
                    }
                }
            }
            if (scene.focusVocab.isNotEmpty()) {
                item(key = "focus_vocab_header_${scene.referenceId}", contentType = "section_heading") {
                    Text(
                        text = stringResource(R.string.feed_focus_vocab_header),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    )
                }
                items(
                    items = scene.focusVocab,
                    key = { vocab -> "${scene.referenceId}_fv_${vocab.term}" },
                    contentType = { "focus_vocab_card" },
                ) { vocab ->
                    FocusVocabStudyCard(
                        vocab = vocab,
                        onClick = { onFocusVocabTapped(vocab) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun FocusVocabStudyCard(
    vocab: YouTubeFocusVocab,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember(vocab.term) { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
        modifier = modifier
            .fillMaxWidth()
            .snappyPressScale(interaction, pressedScale = 0.98f)
            .testTag("feed_focus_vocab_${vocab.term}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = vocab.term,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ) {
                        Text(
                            text = vocab.cefrHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.feed_focus_vocab_tap_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = vocab.noteTr,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = vocab.contextSentenceEn,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = vocab.contextSentenceTr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
