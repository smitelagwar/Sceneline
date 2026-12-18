package com.example.feature.comprehension

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.example.core.design.snappyPressScale
import com.example.core.design.staggeredEntrance
import com.example.feature.youtube.DarkStatusBarIconsEffect
import com.example.feature.youtube.FullscreenSystemBarsEffect
import com.example.feature.youtube.HardenedWebViewHost
import com.example.feature.youtube.KeepScreenOnEffect
import com.example.feature.youtube.horizontalCutoutSafePadding

private val OPTION_LETTERS = listOf("A", "B", "C")

/**
 * Subtitle-free, untimed (`süresiz`) Cinema Listening Challenge screen ("Sahne Testi").
 *
 * - **Zero subtitles, zero hint badges, zero "Kilit İfade", zero timers.**
 * - **Portrait:** Minimal YouTube-style header (`←`, movie name, `⋮` 3-dot settings), pure 16:9
 *   video with fullscreen toggle, and 3 authentic English dialogue options (`A`, `B`, `C`).
 * - **Landscape / Fullscreen:** Edge-to-edge cinema playback (manual Fullscreen button OR natural
 *   device rotation); once the clip finishes (`hasClipEnded`), an untimed frosted overlay glides
 *   in over the scene with the 3 English options, `Tekrar İzle`, `⋮`, and `Sonraki Sahne →`.
 * - **Zero WebView Reload:** Single hoisted `movableContentOf` [HardenedWebViewHost] survives
 *   every portrait ↔ landscape switch instantaneously without reloading Chromium or YouTube.
 */
@Composable
fun ComprehensionScreen(
    viewModel: ComprehensionViewModel,
    onBack: () -> Unit,
    canMountWebView: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    var showMoreSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var isManualFullscreen by rememberSaveable { mutableStateOf(false) }
    var manualExitNaturalLandscape by rememberSaveable { mutableStateOf(false) }
    var manualOpenLandscapeOptions by remember(uiState.currentChallenge?.challengeId) {
        mutableStateOf(false)
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.onHostPaused()
                Lifecycle.Event.ON_RESUME -> viewModel.onHostResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onHostPaused()
        }
    }

    // Hoisted ONCE above the Portrait / Landscape branch so rotating or toggling Fullscreen
    // NEVER destroys or reloads Chromium / YouTube IFrame (Guardrail #5).
    val movableWebViewHost = remember(viewModel, uiState.webViewEpoch) {
        movableContentOf {
            key(uiState.webViewEpoch) {
                HardenedWebViewHost(
                    onAttachWebView = viewModel::attachWebView,
                    onDetachWebView = viewModel::detachWebView,
                    webViewFactory = viewModel::acquireRetainedWebView,
                    onReleaseWebView = viewModel::parkRetainedWebView,
                    blockTouchInput = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (showMoreSheet) {
        ComprehensionMoreSheet(
            currentSpeed = uiState.playbackChrome.playbackSpeed,
            isMuted = uiState.playbackChrome.isMuted,
            progress = uiState.progress,
            totalChallenges = uiState.allChallenges.size,
            onSelectSpeed = viewModel::setPlaybackSpeed,
            onToggleMute = viewModel::toggleMute,
            onShuffle = {
                manualOpenLandscapeOptions = false
                viewModel.shuffleQueue()
            },
            onOpenQueue = { showQueueSheet = true },
            onDismiss = { showMoreSheet = false },
        )
    }

    if (showQueueSheet) {
        ComprehensionQueueSheet(
            allChallenges = uiState.allChallenges,
            filteredChallenges = uiState.filteredChallenges,
            currentChallengeId = uiState.currentChallenge?.challengeId,
            selectedCategory = uiState.selectedCategory,
            selectedCefr = uiState.selectedCefr,
            solvedIds = uiState.progress.solvedIds,
            onSelectCategory = viewModel::setCategoryFilter,
            onSelectCefr = viewModel::setCefrFilter,
            onSelectChallenge = { id ->
                manualOpenLandscapeOptions = false
                viewModel.selectChallengeById(id)
            },
            onDismiss = { showQueueSheet = false },
        )
    }

    KeepScreenOnEffect(keepAwake = uiState.playbackChrome.isPlaying)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("comprehension_screen"),
    ) {
        val isNaturalLandscape = maxWidth > maxHeight
        LaunchedEffect(isNaturalLandscape) {
            if (!isNaturalLandscape) {
                manualExitNaturalLandscape = false
            }
        }

        val challenge = uiState.currentChallenge
        val effectiveFullscreen = challenge != null &&
            !uiState.isLoading &&
            (isManualFullscreen || (isNaturalLandscape && !manualExitNaturalLandscape))

        FullscreenSystemBarsEffect(
            isFullscreen = effectiveFullscreen,
            lockLandscapeOrientation = isManualFullscreen,
            reassertImmersiveTrigger = showMoreSheet || showQueueSheet,
            onExitFullscreen = {
                if (isManualFullscreen) {
                    isManualFullscreen = false
                } else {
                    onBack()
                }
            },
        )

        DarkStatusBarIconsEffect(enabled = effectiveFullscreen)

        if (uiState.isLoading || challenge == null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp,
                    )
                }
            }
            return@BoxWithConstraints
        }

        val toggleFullscreen = {
            if (isManualFullscreen) {
                isManualFullscreen = false
            } else if (isNaturalLandscape) {
                manualExitNaturalLandscape = !manualExitNaturalLandscape
            } else {
                isManualFullscreen = true
            }
        }

        if (effectiveFullscreen) {
            // Landscape Fullscreen: pure edge-to-edge video while playing;
            // untimed 3-option English overlay glides in once clip finishes (`hasClipEnded`).
            val showLandscapeOptions = uiState.isOnline &&
                uiState.playbackChrome.errorMessage == null &&
                (uiState.hasClipEnded || uiState.isAnswered || manualOpenLandscapeOptions)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF06080D))
                    .testTag("comprehension_landscape_stage"),
            ) {
                ComprehensionVideoViewport(
                    challenge = challenge,
                    currentIndex = uiState.currentIndex,
                    totalCount = uiState.filteredChallenges.size,
                    playbackChrome = uiState.playbackChrome,
                    playbackPositionFlow = viewModel.playbackPositionMs,
                    isOnline = uiState.isOnline,
                    hasClipEnded = uiState.hasClipEnded,
                    isFullscreen = true,
                    suppressHud = showLandscapeOptions,
                    canMountWebView = canMountWebView,
                    webViewHost = movableWebViewHost,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onReplay = {
                        manualOpenLandscapeOptions = false
                        viewModel.replayClip()
                    },
                    onSeekToAbsoluteMs = viewModel::seekToAbsoluteMs,
                    onToggleFullscreen = toggleFullscreen,
                    onOpenMore = { showMoreSheet = true },
                    onOpenLandscapeOptions = {
                        viewModel.pausePlayback()
                        manualOpenLandscapeOptions = true
                    },
                    onRetry = viewModel::retryPlayback,
                    onSkipNext = {
                        manualOpenLandscapeOptions = false
                        viewModel.nextChallenge()
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                val motion = SceneTheme.motion
                AnimatedVisibility(
                    visible = showLandscapeOptions,
                    enter = fadeIn(motion.screenSpec()) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = motion.springCrispSettle(),
                    ),
                    exit = fadeOut(motion.hudExitSpec()) + scaleOut(
                        targetScale = 0.98f,
                        animationSpec = motion.hudExitSpec(),
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LandscapeOptionsOverlay(
                        uiState = uiState,
                        challenge = challenge,
                        onSelectOption = viewModel::selectOption,
                        onReplay = {
                            manualOpenLandscapeOptions = false
                            viewModel.replayClip()
                        },
                        onNextChallenge = {
                            manualOpenLandscapeOptions = false
                            viewModel.nextChallenge()
                        },
                        onOpenMore = { showMoreSheet = true },
                        onExitFullscreen = toggleFullscreen,
                    )
                }
            }
        } else {
            val cutoutHorizontal = WindowInsets.displayCutout
                .only(WindowInsetsSides.Horizontal)
                .asPaddingValues()

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(cutoutHorizontal),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ComprehensionMinimalTopBar(
                        franchise = challenge.franchise,
                        currentIndex = uiState.currentIndex,
                        totalCount = uiState.filteredChallenges.size,
                        onBack = onBack,
                        onOpenMore = { showMoreSheet = true },
                        modifier = Modifier.widthIn(max = 760.dp),
                    )

                    val scrollState = rememberScrollState()
                    LaunchedEffect(challenge.challengeId) {
                        scrollState.scrollTo(0)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 760.dp)
                            .verticalScroll(scrollState),
                    ) {
                        ComprehensionVideoViewport(
                            challenge = challenge,
                            currentIndex = uiState.currentIndex,
                            totalCount = uiState.filteredChallenges.size,
                            playbackChrome = uiState.playbackChrome,
                            playbackPositionFlow = viewModel.playbackPositionMs,
                            isOnline = uiState.isOnline,
                            hasClipEnded = uiState.hasClipEnded,
                            isFullscreen = false,
                            suppressHud = false,
                            canMountWebView = canMountWebView,
                            webViewHost = movableWebViewHost,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onReplay = viewModel::replayClip,
                            onSeekToAbsoluteMs = viewModel::seekToAbsoluteMs,
                            onToggleFullscreen = toggleFullscreen,
                            onOpenMore = { showMoreSheet = true },
                            onRetry = viewModel::retryPlayback,
                            onSkipNext = viewModel::nextChallenge,
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            uiState.statusBannerTr?.let { banner ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = banner,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }

                            ComprehensionOptionsSection(
                                uiState = uiState,
                                challenge = challenge,
                                onSelectOption = viewModel::selectOption,
                                onReplay = viewModel::replayClip,
                                onNextChallenge = viewModel::nextChallenge,
                                darkGlassStyle = false,
                            )

                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComprehensionMinimalTopBar(
    franchise: String,
    currentIndex: Int,
    totalCount: Int,
    onBack: () -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("comprehension_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.close_cd),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = franchise,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (totalCount > 0) {
                Text(
                    text = "${currentIndex + 1} / $totalCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        IconButton(
            onClick = onOpenMore,
            modifier = Modifier.testTag("comprehension_more_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.comprehension_more_cd),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

/**
 * Untimed (`süresiz`) dark-glass landscape overlay that glides over the finished clip with all
 * 3 English options, 1-tap `Tekrar İzle`, `⋮` overflow settings, and `Sonraki Sahne →`.
 */
@Composable
private fun LandscapeOptionsOverlay(
    uiState: ComprehensionUiState,
    challenge: ComprehensionChallenge,
    onSelectOption: (String) -> Unit,
    onReplay: () -> Unit,
    onNextChallenge: () -> Unit,
    onOpenMore: () -> Unit,
    onExitFullscreen: () -> Unit,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(challenge.challengeId) {
        scrollState.scrollTo(0)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE8070B12))
            .horizontalCutoutSafePadding(enabled = true)
            .testTag("comprehension_landscape_options_overlay"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Compact landscape header: movie title + counter + Tekrar İzle + ⋮ + Exit Fullscreen
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = challenge.franchise,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (uiState.filteredChallenges.isNotEmpty()) {
                        Text(
                            text = "${uiState.currentIndex + 1} / ${uiState.filteredChallenges.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                        )
                    }
                }

                val replayInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = onReplay,
                    interactionSource = replayInteraction,
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .snappyPressScale(replayInteraction)
                        .testTag("comprehension_landscape_replay_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = stringResource(R.string.comprehension_replay),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }

                IconButton(
                    onClick = onOpenMore,
                    modifier = Modifier.testTag("comprehension_more_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.comprehension_more_cd),
                        tint = Color.White,
                    )
                }

                IconButton(
                    onClick = onExitFullscreen,
                    modifier = Modifier.testTag("comprehension_fullscreen_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = stringResource(R.string.patterns_exit_fullscreen_cd),
                        tint = Color.White,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ComprehensionOptionsSection(
                    uiState = uiState,
                    challenge = challenge,
                    onSelectOption = onSelectOption,
                    onReplay = onReplay,
                    onNextChallenge = onNextChallenge,
                    darkGlassStyle = true,
                    showSecondaryReplayWithNext = false,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ComprehensionOptionsSection(
    uiState: ComprehensionUiState,
    challenge: ComprehensionChallenge,
    onSelectOption: (String) -> Unit,
    onReplay: () -> Unit,
    onNextChallenge: () -> Unit,
    darkGlassStyle: Boolean,
    showSecondaryReplayWithNext: Boolean = true,
) {
    val motion = SceneTheme.motion
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val headerText = when (uiState.isAnswerCorrect) {
            true -> stringResource(R.string.comprehension_correct_title)
            false -> stringResource(R.string.comprehension_wrong_title)
            null -> stringResource(R.string.comprehension_question_prompt)
        }
        val headerColor by animateColorAsState(
            targetValue = when (uiState.isAnswerCorrect) {
                true -> SceneTheme.colors.success
                false -> SceneTheme.colors.error
                null -> if (darkGlassStyle) Color.White else MaterialTheme.colorScheme.onBackground
            },
            animationSpec = motion.hudEnterSpec(),
            label = "comp_prompt_header_color",
        )

        Text(
            text = headerText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = headerColor,
            modifier = Modifier.testTag("comprehension_prompt_header"),
        )

        uiState.presentedOptions.forEachIndexed { idx, option ->
            ComprehensionOptionCard(
                badgeLetter = OPTION_LETTERS.getOrElse(idx) { "${idx + 1}" },
                option = option,
                isAnswered = uiState.isAnswered,
                isSelected = uiState.selectedOptionId == option.optionId,
                isCorrectOption = option.optionId == challenge.correctOptionId,
                onSelect = { onSelectOption(option.optionId) },
                testTag = "comprehension_option_$idx",
                darkGlassStyle = darkGlassStyle,
                modifier = Modifier.staggeredEntrance(
                    index = idx,
                    triggerKey = challenge.challengeId,
                    stepDelayMs = 28,
                    slideDp = 9f,
                    durationMs = 170,
                ),
            )
        }

        AnimatedVisibility(
            visible = uiState.isAnswered,
            enter = fadeIn(motion.hudEnterSpec()) + expandVertically(motion.springCrispSettle()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showSecondaryReplayWithNext) {
                    val replayInteraction = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = onReplay,
                        interactionSource = replayInteraction,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .snappyPressScale(replayInteraction)
                            .testTag("comprehension_post_answer_replay_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.comprehension_replay),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                val nextInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onNextChallenge,
                    interactionSource = nextInteraction,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .snappyPressScale(nextInteraction)
                        .testTag("comprehension_next_button"),
                ) {
                    Text(
                        text = stringResource(R.string.comprehension_next_scene),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
