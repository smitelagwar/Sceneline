package com.example.feature.youtube

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.snappyPressScale
import com.example.core.design.components.RecoverableErrorPanel
import com.example.core.model.SceneCue
import com.example.core.model.SubtitleMode
import com.example.core.model.YouTubeReferenceClip
import com.example.domain.youtube.YouTubePlayerError
import com.example.feature.player.AlignedTurkishSubtitleText
import com.example.feature.player.InteractiveEnglishSubtitleText
import com.example.feature.player.WordLookupBottomSheet

/**
 * Online Scene Study screen (opened from Explore / "Keşfet").
 * Runs inside the exact same unified [SceneCinemaViewport] used across Feed & Offline Player,
 * stripped of redundant policy/metadata clutter for maximum clarity and focus.
 */
@Composable
fun YouTubeStudyScreen(
    viewModel: YouTubeStudyViewModel,
    onBack: () -> Unit,
    onOpenOfflineClip: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCountWordInOtherScenes: (suspend (phrase: String, excludeReferenceId: String?) -> Int)? = null,
    onOpenPhraseChain: ((phrase: String, meaningTr: String?, excludeReferenceId: String?) -> Unit)? = null,
) {
    val uiState by viewModel.chromeUiState.collectAsStateWithLifecycle()
    val webViewEpoch by viewModel.webViewEpoch.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showSubtitlesSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var isScreenLocked by rememberSaveable { mutableStateOf(false) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var lockFlashNonce by remember { mutableIntStateOf(0) }

    val ref = uiState.reference
    val anySheetOpen = showSubtitlesSheet || showSettingsSheet || uiState.activeLookup != null
    val effectiveFullscreen = isFullscreen && ref != null && uiState.playerError == null

    LaunchedEffect(uiState.playerError != null) {
        if (uiState.playerError != null && isFullscreen) {
            isScreenLocked = false
            isFullscreen = false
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

    val persistentWebView = remember(viewModel) {
        movableContentOf<Int> { epoch ->
            key(epoch) {
                HardenedWebViewHost(
                    onAttachWebView = viewModel::attachWebView,
                    onDetachWebView = viewModel::detachWebView,
                )
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onHostResumed()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    viewModel.setTemporarySpeedBoost(false)
                    viewModel.onHostPaused()
                }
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

    val activeLookup = uiState.activeLookup
    if (activeLookup != null) {
        var otherScenesCount by remember(activeLookup.result.lemma, ref?.referenceId) {
            mutableIntStateOf(0)
        }
        val lookupLemma = activeLookup.result.lemma
        val currentRefId = ref?.referenceId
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
            onReplaySceneCue = if (ref?.hasLicensedTranscript == true) {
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
        CinemaPlayerSettingsSheet(
            supportedSpeeds = uiState.capabilities.supportedSpeeds,
            currentSpeed = uiState.playerState.playbackSpeed,
            isMuted = uiState.isMuted,
            loopActive = uiState.loopSegment,
            onSelectSpeed = viewModel::setSpeed,
            onToggleMute = viewModel::toggleMute,
            onToggleLoop = viewModel::toggleLoopSegment,
            onLockScreen = { isScreenLocked = true },
            onDismiss = { showSettingsSheet = false },
            showQualitySection = true,
            activeQuality = uiState.activeQuality,
            preferredQuality = uiState.preferredQuality,
            availableQualities = uiState.availableQualities,
            onSelectQuality = viewModel::setPreferredQuality,
            autoAdvanceActive = null,
            onToggleAutoAdvance = null,
        )
    }

    if (effectiveFullscreen) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("youtube_study_screen"),
        ) {
            StudyCinemaViewportHost(
                reference = ref,
                uiState = uiState,
                isFullscreen = true,
                isScreenLocked = isScreenLocked,
                hasOpenOverlay = anySheetOpen,
                lockFlashNonce = lockFlashNonce,
                videoSurfaceSlot = { persistentWebView(webViewEpoch) },
                viewModel = viewModel,
                onOpenSubtitlesSheet = { showSubtitlesSheet = true },
                onOpenSettingsSheet = { showSettingsSheet = true },
                onToggleScreenLock = { isScreenLocked = !isScreenLocked },
                onToggleFullscreen = {
                    isScreenLocked = false
                    isFullscreen = false
                },
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("youtube_study_screen"),
    ) {
        StudyTopBar(
            title = ref?.title ?: stringResource(R.string.player_loading_title),
            onBack = onBack,
        )

        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            uiState.loadError != null || ref == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SceneTheme.spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    RecoverableErrorPanel(
                        title = stringResource(R.string.youtube_load_error_title),
                        detail = uiState.loadError ?: stringResource(R.string.youtube_load_error_body),
                        onRetry = viewModel::loadAndPrepare,
                    )
                }
            }

            else -> {
                val playerError = uiState.playerError
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWideLayout = maxWidth >= 820.dp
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
                            ) {
                                StudyViewportOrFallback(
                                    reference = ref,
                                    uiState = uiState,
                                    playerError = playerError,
                                    isScreenLocked = isScreenLocked,
                                    hasOpenOverlay = anySheetOpen,
                                    videoSurfaceSlot = { persistentWebView(webViewEpoch) },
                                    viewModel = viewModel,
                                    onOpenExternal = { openExternalUrl(ref.watchUrl) },
                                    onOpenOfflineAlternative = {
                                        val offlineId = ref.linkedOfflineClipId
                                        if (offlineId != null) onOpenOfflineClip(offlineId) else onBack()
                                    },
                                    onOpenSubtitlesSheet = { showSubtitlesSheet = true },
                                    onOpenSettingsSheet = { showSettingsSheet = true },
                                    onToggleScreenLock = { isScreenLocked = !isScreenLocked },
                                    onToggleFullscreen = { isFullscreen = true },
                                )
                            }
                            StudyTranscriptList(
                                reference = ref,
                                uiState = uiState,
                                onCueClick = viewModel::seekToCue,
                                onFocusVocabTapped = viewModel::onFocusVocabTapped,
                                modifier = Modifier
                                    .weight(0.9f)
                                    .fillMaxHeight(),
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = SceneTheme.spacing.md),
                            verticalArrangement = Arrangement.spacedBy(SceneTheme.spacing.sm),
                        ) {
                            StudyViewportOrFallback(
                                reference = ref,
                                uiState = uiState,
                                playerError = playerError,
                                isScreenLocked = isScreenLocked,
                                hasOpenOverlay = anySheetOpen,
                                videoSurfaceSlot = { persistentWebView(webViewEpoch) },
                                viewModel = viewModel,
                                onOpenExternal = { openExternalUrl(ref.watchUrl) },
                                onOpenOfflineAlternative = {
                                    val offlineId = ref.linkedOfflineClipId
                                    if (offlineId != null) onOpenOfflineClip(offlineId) else onBack()
                                },
                                onOpenSubtitlesSheet = { showSubtitlesSheet = true },
                                onOpenSettingsSheet = { showSettingsSheet = true },
                                onToggleScreenLock = { isScreenLocked = !isScreenLocked },
                                onToggleFullscreen = { isFullscreen = true },
                            )
                            StudyTranscriptList(
                                reference = ref,
                                uiState = uiState,
                                onCueClick = viewModel::seekToCue,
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

@Composable
private fun StudyTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SceneTheme.spacing.xs, vertical = SceneTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("youtube_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.player_back_cd),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StudyViewportOrFallback(
    reference: YouTubeReferenceClip,
    uiState: YouTubeStudyUiState,
    playerError: YouTubePlayerError?,
    isScreenLocked: Boolean,
    hasOpenOverlay: Boolean,
    videoSurfaceSlot: @Composable () -> Unit,
    viewModel: YouTubeStudyViewModel,
    onOpenExternal: () -> Unit,
    onOpenOfflineAlternative: () -> Unit,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onToggleScreenLock: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    if (playerError != null) {
        YouTubeFallbackCard(
            error = playerError,
            hasOfflineAlternative = reference.linkedOfflineClipId != null,
            onRetry = { viewModel.retryLoad(forceAttempt = true) },
            onOpenExternal = onOpenExternal,
            onOpenOfflineAlternative = onOpenOfflineAlternative,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        StudyCinemaViewportHost(
            reference = reference,
            uiState = uiState,
            isFullscreen = false,
            isScreenLocked = isScreenLocked,
            hasOpenOverlay = hasOpenOverlay,
            lockFlashNonce = 0,
            videoSurfaceSlot = videoSurfaceSlot,
            viewModel = viewModel,
            onOpenSubtitlesSheet = onOpenSubtitlesSheet,
            onOpenSettingsSheet = onOpenSettingsSheet,
            onToggleScreenLock = onToggleScreenLock,
            onToggleFullscreen = onToggleFullscreen,
        )
    }
}

@Composable
private fun StudyCinemaViewportHost(
    reference: YouTubeReferenceClip,
    uiState: YouTubeStudyUiState,
    isFullscreen: Boolean,
    isScreenLocked: Boolean,
    hasOpenOverlay: Boolean,
    lockFlashNonce: Int,
    videoSurfaceSlot: @Composable () -> Unit,
    viewModel: YouTubeStudyViewModel,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onToggleScreenLock: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val viewportState = CinemaViewportState(
        sceneKey = reference.referenceId,
        title = reference.title,
        metadataLine = "${reference.cefrEstimate} · ${reference.accent}",
        playerState = uiState.playerState,
        segmentStartMs = uiState.segmentStartMs,
        segmentEndMs = uiState.segmentEndMs,
        cues = reference.licensedCues,
        primaryDisplayCue = uiState.primaryDisplayCue,
        analyzedByCueId = uiState.analyzedByCueId,
        activeLookup = uiState.activeLookup,
        subtitleMode = uiState.subtitleMode,
        subtitleTextScale = uiState.subtitleTextScale,
        subtitleBackdropStyle = uiState.subtitleBackdropStyle,
        isMuted = uiState.isMuted,
        activeQuality = uiState.activeQuality,
        showQualityBadge = true,
        loopActive = uiState.loopSegment,
        autoAdvanceActive = false,
        hasOpenOverlay = hasOpenOverlay,
        hasPreviousCue = uiState.hasPreviousCue,
        hasNextCue = uiState.hasNextCue,
        activeCueOrdinal = uiState.activeCueOrdinal,
        totalCueCount = uiState.totalCueCount,
        sceneCounterLabel = null,
        posterVideoId = reference.videoId,
        viewportTestTag = "youtube_iframe_viewport",
    )
    SceneCinemaViewport(
        state = viewportState,
        isFullscreen = isFullscreen,
        isScreenLocked = isScreenLocked,
        videoSurfaceSlot = videoSurfaceSlot,
        onTogglePlayPause = viewModel::togglePlayPause,
        onSeekToPositionMs = viewModel::seekToPositionMs,
        onPreviousCue = viewModel::jumpToPreviousCue,
        onNextCue = viewModel::jumpToNextCue,
        onReplayScene = viewModel::replaySegmentStart,
        onToggleMute = viewModel::toggleMute,
        onOpenSubtitlesSheet = onOpenSubtitlesSheet,
        onOpenSettingsSheet = onOpenSettingsSheet,
        onToggleScreenLock = onToggleScreenLock,
        onWordTapped = { cue, idx -> viewModel.onWordTappedInCue(cue, idx) },
        onToggleFullscreen = onToggleFullscreen,
        lockFlashNonce = lockFlashNonce,
        onHoldSpeedBoostChange = viewModel::setTemporarySpeedBoost,
        playbackPositionMsFlow = viewModel.playbackPositionMs,
    )
}

@Composable
private fun StudyTranscriptList(
    reference: YouTubeReferenceClip,
    uiState: YouTubeStudyUiState,
    onCueClick: (SceneCue) -> Unit,
    onFocusVocabTapped: (com.example.core.model.YouTubeFocusVocab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val activeCueId = uiState.activeCues.firstOrNull()?.cueId

    LaunchedEffect(activeCueId) {
        if (activeCueId != null) {
            val idx = reference.licensedCues.indexOfFirst { it.cueId == activeCueId }
            if (idx >= 0) {
                listState.animateScrollToItem(index = (idx - 1).coerceAtLeast(0))
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.testTag("youtube_study_content_pane"),
        contentPadding = PaddingValues(top = 4.dp, bottom = SceneTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (reference.hasLicensedTranscript) {
            items(items = reference.licensedCues, key = { it.cueId }, contentType = { "study_cue_row" }) { cue ->
            val isActive = uiState.activeCues.any { it.cueId == cue.cueId }
            val matchedLookup = uiState.activeLookup?.takeIf { it.cue.cueId == cue.cueId }
            val cueInteraction = remember(cue.cueId) { MutableInteractionSource() }
            val relStartMs = CueNavigationPolicy.relativeCueOffsetMs(
                cueStartMs = cue.startMs,
                segmentStartMs = uiState.segmentStartMs,
                segmentEndMs = uiState.segmentEndMs,
            )

            val containerColor by animateColorAsState(
                targetValue = if (isActive) {
                    SceneTheme.colors.activeCueSurface
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                label = "study_cue_bg",
            )
            val borderColor by animateColorAsState(
                targetValue = if (isActive) {
                    SceneTheme.colors.activeCueAccent.copy(alpha = 0.55f)
                } else {
                    SceneTheme.colors.subtleDivider
                },
                label = "study_cue_border",
            )

            Surface(
                onClick = { onCueClick(cue) },
                interactionSource = cueInteraction,
                shape = RoundedCornerShape(14.dp),
                color = containerColor,
                border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .snappyPressScale(cueInteraction, pressedScale = 0.98f)
                    .testTag("youtube_cue_row_${cue.cueId}"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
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
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = CueNavigationPolicy.formatRelativeClipTime(relStartMs),
                            style = TimecodeTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (uiState.subtitleMode == SubtitleMode.OFF) {
                        Text(
                            text = stringResource(R.string.feed_cue_hidden_tap_to_seek),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        InteractiveEnglishSubtitleText(
                            textEn = cue.textEn,
                            analyzed = uiState.analyzedByCueId[cue.cueId],
                            selectedWordIndices = matchedLookup?.result?.selectedEnglishWordIndices.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            onWordTap = null,
                        )
                        if (uiState.subtitleMode == SubtitleMode.EN_TR) {
                            AlignedTurkishSubtitleText(
                                textTr = cue.textTr,
                                alignedWordIndices = matchedLookup?.result?.alignedTurkishWordIndices.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            }
        } else {
            if (reference.originalStudyGuideTr.isNotBlank()) {
                item(key = "study_ref_guide_${reference.referenceId}", contentType = "study_guide_card") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = reference.originalStudyGuideTr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                        )
                    }
                }
            }
            items(
                items = reference.focusVocab,
                key = { vocab -> "${reference.referenceId}_study_fv_${vocab.term}" },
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

@Composable
internal fun YouTubeFallbackCard(
    error: YouTubePlayerError,
    hasOfflineAlternative: Boolean,
    onRetry: () -> Unit,
    onOpenExternal: () -> Unit,
    onOpenOfflineAlternative: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("youtube_error_fallback_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SceneTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = error.titleTr,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = error.messageTr,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (error.canRetryInApp) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.testTag("youtube_retry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.player_error_retry))
                    }
                }
                if (error.offerExternalWatchLink) {
                    OutlinedButton(
                        onClick = onOpenExternal,
                        modifier = Modifier.testTag("youtube_fallback_external_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.youtube_open_external_cta))
                    }
                }
            }

            TextButton(
                onClick = onOpenOfflineAlternative,
                modifier = Modifier.testTag("youtube_go_offline_alternative"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.OfflineBolt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (hasOfflineAlternative) {
                        stringResource(R.string.youtube_open_offline_twin_cta)
                    } else {
                        stringResource(R.string.youtube_return_offline_scenes_cta)
                    },
                )
            }
        }
    }
}

internal fun openExternalHttpsUrl(context: Context, rawUrl: String) {
    val parsed = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return
    if (!parsed.scheme.equals("https", ignoreCase = true)) return
    val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
