package com.example.feature.player

import android.view.ViewGroup
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.snappyPressScale
import com.example.core.design.components.RecoverableErrorPanel
import com.example.core.media.PlaybackPhase
import com.example.core.model.AnalyzedSentence
import com.example.core.model.SceneClip
import com.example.core.model.SceneCue
import com.example.core.model.SubtitleMode
import com.example.feature.youtube.CinemaPlayerSettingsSheet
import com.example.feature.youtube.CinemaViewportState
import com.example.feature.youtube.CueNavigationPolicy
import com.example.feature.youtube.FullscreenSystemBarsEffect
import com.example.feature.youtube.SceneCinemaViewport
import com.example.feature.youtube.YouTubeSubtitlesSheet

/**
 * Offline Licensed Scene Player ("Media3ScenePlayer") rendered inside the exact same unified
 * [SceneCinemaViewport] used across online screens — spotless start, translucent bottom cue
 * scrubber, in-video EN+TR subtitles with tap-to-lookup, frosted HUD, and landscape fullscreen.
 */
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onStartLesson: (() -> Unit)? = null,
    onStartShadowing: ((cueId: String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onCountWordInOtherScenes: (suspend (phrase: String, excludeReferenceId: String?) -> Int)? = null,
    onOpenPhraseChain: ((phrase: String, meaningTr: String?, excludeReferenceId: String?) -> Unit)? = null,
) {
    val uiState by viewModel.chromeUiState.collectAsStateWithLifecycle()
    var showSubtitlesSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var isScreenLocked by rememberSaveable { mutableStateOf(false) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var lockFlashNonce by remember { mutableIntStateOf(0) }

    val clip = uiState.clip
    val hasMediaError = uiState.playerState.phase == PlaybackPhase.ERROR
    val anySheetOpen = showSubtitlesSheet || showSettingsSheet || uiState.activeLookup != null
    val effectiveFullscreen = isFullscreen && clip != null && !hasMediaError

    LaunchedEffect(hasMediaError) {
        if (hasMediaError && isFullscreen) {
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

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.setTemporarySpeedBoost(false)
        viewModel.onBackgrounded()
    }

    // Persistent Media3 surface moved seamlessly between portrait 16:9 and landscape Fullscreen.
    val persistentMediaSurface = remember(viewModel) {
        movableContentOf<ExoPlayer?> { exo ->
            OfflineVideoSurface(exoPlayer = exo)
        }
    }

    val activeLookup = uiState.activeLookup
    if (activeLookup != null) {
        var otherScenesCount by remember(activeLookup.result.lemma) {
            mutableIntStateOf(0)
        }
        val lookupLemma = activeLookup.result.lemma
        LaunchedEffect(lookupLemma, onCountWordInOtherScenes) {
            otherScenesCount = if (onCountWordInOtherScenes != null) {
                onCountWordInOtherScenes(lookupLemma, null)
            } else {
                0
            }
        }
        WordLookupBottomSheet(
            result = activeLookup.result,
            isSaved = uiState.savedLexiconKeys.contains(activeLookup.result.targetKey),
            showInspectSingleWordOption = activeLookup.result.isPhrase,
            onToggleSave = viewModel::toggleSaveActiveLookup,
            onInspectSingleWord = viewModel::inspectSingleWordFromActiveLookup,
            onReplaySceneCue = viewModel::replayCueFromLookup,
            hearInOtherScenesCount = otherScenesCount,
            onHearInOtherScenes = if (otherScenesCount >= 1 && onOpenPhraseChain != null) {
                {
                    viewModel.dismissWordLookup(resumeIfWasPlaying = false)
                    isFullscreen = false
                    onOpenPhraseChain(lookupLemma, activeLookup.result.tr, null)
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
            loopActive = uiState.isAnyLoopActive,
            onSelectSpeed = viewModel::setSpeed,
            onToggleMute = viewModel::toggleMute,
            onToggleLoop = viewModel::toggleClipLoop,
            onLockScreen = { isScreenLocked = true },
            onDismiss = { showSettingsSheet = false },
            showQualitySection = false,
            autoAdvanceActive = null,
            onToggleAutoAdvance = null,
        )
    }

    if (effectiveFullscreen) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("player_screen"),
        ) {
            OfflineCinemaViewportHost(
                clip = clip,
                uiState = uiState,
                isFullscreen = true,
                isScreenLocked = isScreenLocked,
                hasOpenOverlay = anySheetOpen,
                lockFlashNonce = lockFlashNonce,
                videoSurfaceSlot = { persistentMediaSurface(viewModel.exoPlayerOrNull) },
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
            .testTag("player_screen"),
    ) {
        OfflinePlayerTopBar(
            title = clip?.title ?: stringResource(R.string.player_loading_title),
            onBack = onBack,
            onStartShadowing = if (clip != null && onStartShadowing != null) {
                { onStartShadowing(uiState.primaryActiveCue?.cueId) }
            } else {
                null
            },
            onStartLesson = if (clip != null) onStartLesson else null,
        )

        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            uiState.loadError != null || clip == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SceneTheme.spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    RecoverableErrorPanel(
                        title = stringResource(R.string.player_error_title),
                        detail = uiState.loadError ?: stringResource(R.string.player_error_generic),
                        onRetry = viewModel::loadAndPrepare,
                    )
                }
            }

            else -> {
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
                                verticalArrangement = Arrangement.spacedBy(SceneTheme.spacing.sm),
                            ) {
                                OfflineViewportOrError(
                                    clip = clip,
                                    uiState = uiState,
                                    hasMediaError = hasMediaError,
                                    isScreenLocked = isScreenLocked,
                                    hasOpenOverlay = anySheetOpen,
                                    videoSurfaceSlot = { persistentMediaSurface(viewModel.exoPlayerOrNull) },
                                    viewModel = viewModel,
                                    onOpenSubtitlesSheet = { showSubtitlesSheet = true },
                                    onOpenSettingsSheet = { showSettingsSheet = true },
                                    onToggleScreenLock = { isScreenLocked = !isScreenLocked },
                                    onToggleFullscreen = { isFullscreen = true },
                                )
                            }
                            OfflineTranscriptList(
                                clip = clip,
                                activeCues = uiState.activeCues,
                                primaryActiveCueId = uiState.primaryActiveCue?.cueId,
                                analyzedByCueId = uiState.analyzedByCueId,
                                activeLookup = uiState.activeLookup,
                                subtitleMode = uiState.subtitleMode,
                                onCueClick = { cue -> viewModel.seekToCue(cue, playImmediately = true) },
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
                            OfflineViewportOrError(
                                clip = clip,
                                uiState = uiState,
                                hasMediaError = hasMediaError,
                                isScreenLocked = isScreenLocked,
                                hasOpenOverlay = anySheetOpen,
                                videoSurfaceSlot = { persistentMediaSurface(viewModel.exoPlayerOrNull) },
                                viewModel = viewModel,
                                onOpenSubtitlesSheet = { showSubtitlesSheet = true },
                                onOpenSettingsSheet = { showSettingsSheet = true },
                                onToggleScreenLock = { isScreenLocked = !isScreenLocked },
                                onToggleFullscreen = { isFullscreen = true },
                            )
                            OfflineTranscriptList(
                                clip = clip,
                                activeCues = uiState.activeCues,
                                primaryActiveCueId = uiState.primaryActiveCue?.cueId,
                                analyzedByCueId = uiState.analyzedByCueId,
                                activeLookup = uiState.activeLookup,
                                subtitleMode = uiState.subtitleMode,
                                onCueClick = { cue -> viewModel.seekToCue(cue, playImmediately = true) },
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
private fun OfflineViewportOrError(
    clip: SceneClip,
    uiState: PlayerScreenUiState,
    hasMediaError: Boolean,
    isScreenLocked: Boolean,
    hasOpenOverlay: Boolean,
    videoSurfaceSlot: @Composable () -> Unit,
    viewModel: PlayerViewModel,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onToggleScreenLock: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    if (hasMediaError) {
        RecoverableErrorPanel(
            title = stringResource(R.string.player_error_title),
            detail = uiState.playerState.errorMessage ?: stringResource(R.string.player_error_generic),
            onRetry = viewModel::loadAndPrepare,
        )
    } else {
        OfflineCinemaViewportHost(
            clip = clip,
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
private fun OfflineCinemaViewportHost(
    clip: SceneClip,
    uiState: PlayerScreenUiState,
    isFullscreen: Boolean,
    isScreenLocked: Boolean,
    hasOpenOverlay: Boolean,
    lockFlashNonce: Int,
    videoSurfaceSlot: @Composable () -> Unit,
    viewModel: PlayerViewModel,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onToggleScreenLock: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val viewportState = CinemaViewportState(
        sceneKey = clip.clipId,
        title = clip.title,
        metadataLine = "${clip.cefrEstimate} · ${clip.accent}",
        playerState = uiState.playerState,
        segmentStartMs = 0L,
        segmentEndMs = uiState.durationMs,
        cues = clip.cues,
        primaryDisplayCue = uiState.primaryDisplayCue,
        analyzedByCueId = uiState.analyzedByCueId,
        activeLookup = uiState.activeLookup,
        subtitleMode = uiState.subtitleMode,
        subtitleTextScale = uiState.subtitleTextScale,
        subtitleBackdropStyle = uiState.subtitleBackdropStyle,
        isMuted = uiState.isMuted,
        showQualityBadge = false,
        loopActive = uiState.isAnyLoopActive,
        autoAdvanceActive = false,
        hasOpenOverlay = hasOpenOverlay,
        hasPreviousCue = uiState.hasPreviousCue,
        hasNextCue = uiState.hasNextCue,
        activeCueOrdinal = uiState.activeCueOrdinal,
        totalCueCount = uiState.totalCueCount,
        sceneCounterLabel = null,
        viewportTestTag = "player_video_surface",
    )
    SceneCinemaViewport(
        state = viewportState,
        isFullscreen = isFullscreen,
        isScreenLocked = isScreenLocked,
        videoSurfaceSlot = videoSurfaceSlot,
        onTogglePlayPause = viewModel::togglePlayPause,
        onSeekToPositionMs = viewModel::seekTo,
        onPreviousCue = viewModel::jumpPreviousCue,
        onNextCue = viewModel::jumpNextCue,
        onReplayScene = viewModel::replayClip,
        onToggleMute = viewModel::toggleMute,
        onOpenSubtitlesSheet = onOpenSubtitlesSheet,
        onOpenSettingsSheet = onOpenSettingsSheet,
        onToggleScreenLock = onToggleScreenLock,
        onWordTapped = { cue, wordIdx -> viewModel.onWordTapped(cue, wordIdx) },
        onToggleFullscreen = onToggleFullscreen,
        lockFlashNonce = lockFlashNonce,
        onHoldSpeedBoostChange = viewModel::setTemporarySpeedBoost,
        playbackPositionMsFlow = viewModel.playbackPositionMs,
    )
}

@Composable
private fun OfflineVideoSurface(
    exoPlayer: ExoPlayer?,
    modifier: Modifier = Modifier,
) {
    if (exoPlayer == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(SceneTheme.colors.videoStageBackdrop),
        )
        return
    }
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                player = exoPlayer
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) {
                view.player = exoPlayer
            }
        },
    )
}

@Composable
private fun OfflinePlayerTopBar(
    title: String,
    onBack: () -> Unit,
    onStartShadowing: (() -> Unit)?,
    onStartLesson: (() -> Unit)?,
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
            modifier = Modifier.testTag("player_back_button"),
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

        if (onStartShadowing != null) {
            IconButton(
                onClick = onStartShadowing,
                modifier = Modifier.testTag("player_start_shadowing_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = stringResource(R.string.player_open_shadowing_cd),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (onStartLesson != null) {
            val lessonInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = onStartLesson,
                interactionSource = lessonInteraction,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .padding(end = SceneTheme.spacing.xs)
                    .snappyPressScale(lessonInteraction, pressedScale = 0.94f)
                    .testTag("player_start_lesson_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.player_start_lesson_short),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineTranscriptList(
    clip: SceneClip,
    activeCues: List<SceneCue>,
    primaryActiveCueId: String?,
    analyzedByCueId: Map<String, AnalyzedSentence>,
    activeLookup: ActiveWordLookupState?,
    subtitleMode: SubtitleMode,
    onCueClick: (SceneCue) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val motion = SceneTheme.motion
    val activeCueIdSet = remember(activeCues) { activeCues.map { it.cueId }.toSet() }

    LaunchedEffect(primaryActiveCueId) {
        if (primaryActiveCueId != null) {
            val idx = clip.cues.indexOfFirst { it.cueId == primaryActiveCueId }
            if (idx >= 0) {
                val targetIndex = (idx - 1).coerceAtLeast(0)
                if (motion.reducedMotion) {
                    listState.scrollToItem(index = targetIndex)
                } else {
                    listState.animateScrollToItem(index = targetIndex)
                }
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.testTag("player_transcript_list"),
        contentPadding = PaddingValues(top = 4.dp, bottom = SceneTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items = clip.cues, key = { it.cueId }, contentType = { "transcript_cue_row" }) { cue ->
            val isActive = cue.cueId in activeCueIdSet
            val matchedLookup = activeLookup?.takeIf { it.cue.cueId == cue.cueId }
            val cueInteraction = remember(cue.cueId) { MutableInteractionSource() }

            val containerColor by animateColorAsState(
                targetValue = if (isActive) {
                    SceneTheme.colors.activeCueSurface
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                animationSpec = motion.cueSpec(),
                label = "offline_cue_bg",
            )
            val borderColor by animateColorAsState(
                targetValue = if (isActive) {
                    SceneTheme.colors.activeCueAccent.copy(alpha = 0.55f)
                } else {
                    SceneTheme.colors.subtleDivider
                },
                animationSpec = motion.cueSpec(),
                label = "offline_cue_border",
            )
            val activeAccentScale by animateFloatAsState(
                targetValue = if (isActive) 1f else 0f,
                animationSpec = motion.cueSpec(),
                label = "offline_cue_accent_bar",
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
                    .testTag("cue_row_${cue.cueId}"),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (activeAccentScale > 0.01f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(vertical = 8.dp)
                                .width(3.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                                .graphicsLayer {
                                    scaleY = activeAccentScale
                                    alpha = activeAccentScale
                                }
                                .background(SceneTheme.colors.activeCueAccent),
                        )
                    }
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
                                text = CueNavigationPolicy.formatRelativeClipTime(cue.startMs),
                                style = TimecodeTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (subtitleMode == SubtitleMode.OFF) {
                            Text(
                                text = stringResource(R.string.feed_cue_hidden_tap_to_seek),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            InteractiveEnglishSubtitleText(
                                textEn = cue.textEn,
                                analyzed = analyzedByCueId[cue.cueId],
                                selectedWordIndices = matchedLookup?.result?.selectedEnglishWordIndices.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                onWordTap = null,
                            )
                            if (subtitleMode == SubtitleMode.EN_TR) {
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
        }
    }
}
