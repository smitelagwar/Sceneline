package com.example.feature.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.SceneLineContainer
import com.example.core.design.SceneTheme
import com.example.feature.comprehension.ComprehensionScreen
import com.example.feature.comprehension.ComprehensionViewModel
import com.example.feature.discover.DiscoverScreen
import com.example.feature.home.HomeScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.library.DictionaryViewModel
import com.example.feature.library.LibraryScreen
import com.example.feature.main.MainAppViewModel
import android.content.Intent
import android.net.Uri
import com.example.feature.lesson.LessonScreen
import com.example.feature.lesson.LessonViewModel
import com.example.feature.player.PlayerScreen
import com.example.feature.player.PlayerViewModel
import com.example.feature.progress.ProgressScreen
import com.example.feature.review.FsrsReviewScreen
import com.example.feature.review.FsrsReviewViewModel
import com.example.feature.settings.SettingsSheet
import com.example.feature.shadowing.ShadowingScreen
import com.example.feature.shadowing.ShadowingViewModel
import com.example.feature.patterns.ContextChainScreen
import com.example.feature.patterns.ContextChainViewModel
import com.example.feature.youtube.YouTubeFeedScreen
import com.example.feature.youtube.YouTubeFeedViewModel
import com.example.feature.youtube.YouTubeStudyScreen
import com.example.feature.youtube.YouTubeStudyViewModel
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object FeedRoute
@Serializable data object ContextChainRoute
@Serializable data object DiscoverRoute
@Serializable data object LibraryRoute
@Serializable data object ProgressRoute
@Serializable data class PlayerRoute(val clipId: String, val startMs: Long = -1L)
@Serializable data class YouTubeStudyRoute(val referenceId: String)
@Serializable data class LessonRoute(val clipId: String)
@Serializable data class ShadowingRoute(val clipId: String, val cueId: String? = null)
@Serializable data object ReviewRoute
@Serializable data class ComprehensionRoute(val challengeId: String? = null)

private data class TopDestination(
    val route: Any,
    val labelRes: Int,
    @DrawableRes val selectedIconRes: Int,
    @DrawableRes val unselectedIconRes: Int,
    val testTag: String,
)

private val TopDestinations = listOf(
    TopDestination(
        route = HomeRoute,
        labelRes = R.string.nav_home,
        selectedIconRes = R.drawable.ic_nav_home_filled,
        unselectedIconRes = R.drawable.ic_nav_home_outline,
        testTag = "nav_home",
    ),
    TopDestination(
        route = ContextChainRoute,
        labelRes = R.string.nav_patterns,
        selectedIconRes = R.drawable.ic_nav_patterns_filled,
        unselectedIconRes = R.drawable.ic_nav_patterns_outline,
        testTag = "nav_patterns",
    ),
    TopDestination(
        route = DiscoverRoute,
        labelRes = R.string.nav_discover,
        selectedIconRes = R.drawable.ic_nav_discover_filled,
        unselectedIconRes = R.drawable.ic_nav_discover_outline,
        testTag = "nav_discover",
    ),
    TopDestination(
        route = LibraryRoute,
        labelRes = R.string.nav_library,
        selectedIconRes = R.drawable.ic_nav_library_filled,
        unselectedIconRes = R.drawable.ic_nav_library_outline,
        testTag = "nav_library",
    ),
    TopDestination(
        route = ProgressRoute,
        labelRes = R.string.nav_progress,
        selectedIconRes = R.drawable.ic_nav_progress_filled,
        unselectedIconRes = R.drawable.ic_nav_progress_outline,
        testTag = "nav_progress",
    ),
)

private fun NavDestination?.topTabIndex(): Int = when {
    this == null -> -1
    hasRoute<HomeRoute>() -> 0
    hasRoute<ContextChainRoute>() -> 1
    hasRoute<DiscoverRoute>() -> 2
    hasRoute<LibraryRoute>() -> 3
    hasRoute<ProgressRoute>() -> 4
    else -> -1
}

private fun NavDestination?.hostsLiveWebView(): Boolean = when {
    this == null -> false
    hasRoute<ContextChainRoute>() -> true
    hasRoute<FeedRoute>() -> true
    hasRoute<ComprehensionRoute>() -> true
    hasRoute<YouTubeStudyRoute>() -> true
    else -> false
}

@Composable
fun SceneLineApp(
    container: SceneLineContainer,
    mainViewModel: MainAppViewModel,
    canAutoPlayFeed: Boolean = true,
    canMountWebView: Boolean = true,
) {
    val navController = rememberNavController()
    val activeDeck by mainViewModel.activePreClipDeckFlow.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isInFeed = currentDestination?.hasRoute<FeedRoute>() == true
    val isInPlayer = currentDestination?.hasRoute<PlayerRoute>() == true ||
        currentDestination?.hasRoute<YouTubeStudyRoute>() == true ||
        currentDestination?.hasRoute<LessonRoute>() == true ||
        currentDestination?.hasRoute<ShadowingRoute>() == true ||
        currentDestination?.hasRoute<ReviewRoute>() == true ||
        currentDestination?.hasRoute<ComprehensionRoute>() == true
    var isFeedFullscreen by remember { mutableStateOf(false) }
    var isPatternsFullscreen by remember { mutableStateOf(false) }
    val hideChrome = isInPlayer ||
        isInFeed ||
        (isPatternsFullscreen && currentDestination?.hasRoute<ContextChainRoute>() == true)
    var showSettings by remember { mutableStateOf(false) }

    val motion = SceneTheme.motion
    val appContext = LocalContext.current.applicationContext

    val openHttpsExternal: (String) -> Unit = remember(appContext) {
        { url ->
            val parsed = runCatching { Uri.parse(url) }.getOrNull()
            if (parsed != null && parsed.scheme.equals("https", ignoreCase = true)) {
                val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { appContext.startActivity(intent) }
            }
        }
    }

    // Hoisted to Activity scope so Home ("Anasayfa") keeps curated rails and prefetched posters warm.
    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(
            youtubeCatalogRepository = container.youtubeCatalogRepository,
            comprehensionCatalogRepository = container.comprehensionCatalogRepository,
        ),
    )

    // Hoisted to Activity scope with initialAutoPlayAllowed = false so cold boot lands silently
    // on Home ("Anasayfa") with ZERO auto-playing video until the user taps a scene or mode.
    val feedViewModel: YouTubeFeedViewModel = viewModel(
        factory = YouTubeFeedViewModel.factory(
            youtubeCatalogRepository = container.youtubeCatalogRepository,
            networkStatusProvider = container.networkStatusProvider,
            preferencesRepository = container.preferencesRepository,
            wordLookupService = container.wordLookupService,
            savedLexiconRepository = container.savedLexiconRepository,
            onOpenExternalUrl = openHttpsExternal,
            initialAutoPlayAllowed = false,
        ),
    )
    // Hoisted to Activity scope so Flicks keeps resolved chains, posters, and retained WebView warm
    // across tab switches, AND supports instant deep-links from Home and WordLookupBottomSheet.
    val contextChainViewModel: ContextChainViewModel = viewModel(
        factory = ContextChainViewModel.factory(
            youtubeCatalogRepository = container.youtubeCatalogRepository,
            networkStatusProvider = container.networkStatusProvider,
            preferencesRepository = container.preferencesRepository,
            wordLookupService = container.wordLookupService,
            savedLexiconRepository = container.savedLexiconRepository,
            onOpenExternalUrl = openHttpsExternal,
        ),
    )
    // Hoisted to Activity scope with initialAutoPlay = false so cold boot remains silent on Home
    // while re-entering Sahne Testi keeps the retained WebView and catalog instant (< 2 ms).
    val comprehensionViewModel: ComprehensionViewModel = viewModel(
        factory = ComprehensionViewModel.factory(
            initialChallengeId = null,
            catalogRepository = container.comprehensionCatalogRepository,
            networkStatusProvider = container.networkStatusProvider,
            preferencesRepository = container.preferencesRepository,
            onOpenExternalUrl = openHttpsExternal,
            initialAutoPlay = false,
        ),
    )
    LaunchedEffect(canAutoPlayFeed) {
        if (canAutoPlayFeed) {
            delay(450L)
            contextChainViewModel.prewarmCatalogSilently()
        }
    }

    if (showSettings) {
        val settingsState by mainViewModel.uiState.collectAsStateWithLifecycle()
        SettingsSheet(
            preferences = settingsState.preferences,
            onSelectTheme = mainViewModel::setThemePreference,
            onSelectDefaultSpeed = mainViewModel::setDefaultSpeed,
            onSelectSubtitleMode = mainViewModel::setDefaultSubtitleMode,
            onToggleReducedMotion = mainViewModel::setReducedMotion,
            onDismiss = { showSettings = false },
            onToggleWifiOnly = mainViewModel::setWifiOnlyDownloads,
            onSelectStorageQuotaMb = mainViewModel::setStorageQuotaMb,
            bundledPackBytes = settingsState.packOverview.bundledManifest?.totalBytes ?: 0L,
            recordingStats = settingsState.recordingStats,
            onDeleteAllRecordings = mainViewModel::deleteAllShadowingRecordings,
            onBuildExportJson = mainViewModel::buildProgressExportJson,
        )
    }

    val currentDeck = activeDeck
    if (currentDeck != null) {
        com.example.feature.discover.PreClipDeckSheet(
            deck = currentDeck,
            onSaveItem = mainViewModel::savePreClipDeckItem,
            onStartScene = { clipId ->
                navController.navigate(PlayerRoute(clipId = clipId, startMs = -1L)) {
                    launchSingleTop = true
                }
            },
            onDismiss = mainViewModel::dismissPreClipDeck,
        )
    }

    val openClip: (String, Long?) -> Unit = remember(navController) {
        { clipId, startMs ->
            navController.navigate(PlayerRoute(clipId = clipId, startMs = startMs ?: -1L)) {
                launchSingleTop = true
            }
        }
    }

    val openLesson: (String) -> Unit = remember(navController) {
        { clipId ->
            navController.navigate(LessonRoute(clipId = clipId)) {
                launchSingleTop = true
            }
        }
    }

    val openShadowing: (String, String?) -> Unit = remember(navController) {
        { clipId, cueId ->
            navController.navigate(ShadowingRoute(clipId = clipId, cueId = cueId)) {
                launchSingleTop = true
            }
        }
    }

    val openFsrsReview: () -> Unit = remember(navController) {
        {
            navController.navigate(ReviewRoute) {
                launchSingleTop = true
            }
        }
    }

    val openYouTubeReference: (String) -> Unit = remember(navController) {
        { referenceId ->
            navController.navigate(YouTubeStudyRoute(referenceId = referenceId)) {
                launchSingleTop = true
            }
        }
    }

    val selectTopTab: (Any) -> Unit = remember(navController) {
        { targetRoute ->
            if (navController.currentDestination?.hasRoute(targetRoute::class) != true) {
                navController.navigate(targetRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    val countWordInOtherScenes: suspend (String, String?) -> Int = remember(container) {
        { phrase, excludeRefId ->
            container.youtubeCatalogRepository.countContextChainScenes(
                rawPhrase = phrase,
                excludeReferenceId = excludeRefId,
            )
        }
    }

    val openPhraseChainFromAnywhere: (String, String?, String?) -> Unit =
        remember(contextChainViewModel, selectTopTab) {
            { phrase, meaningTr, excludeRefId ->
                isFeedFullscreen = false
                contextChainViewModel.openPhraseChain(
                    rawPhrase = phrase,
                    meaningTr = meaningTr,
                    preferExcludeReferenceId = excludeRefId,
                    autoPlay = true,
                )
                selectTopTab(ContextChainRoute)
            }
        }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val selectedTabIndex = currentDestination.topTabIndex()
        val isHomeEdgeToEdge = currentDestination?.hasRoute<HomeRoute>() == true
        val isPatternsEdgeToEdge = currentDestination?.hasRoute<ContextChainRoute>() == true
        val isFeedFullscreenActive = isInFeed && isFeedFullscreen
        val useZeroContentInsets = isInPlayer ||
            isHomeEdgeToEdge ||
            isPatternsEdgeToEdge ||
            isFeedFullscreenActive

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = if (isPatternsEdgeToEdge) {
                androidx.compose.ui.graphics.Color(0xFF06080D)
            } else {
                MaterialTheme.colorScheme.background
            },
            contentWindowInsets = if (useZeroContentInsets) {
                WindowInsets(0, 0, 0, 0)
            } else {
                WindowInsets.safeDrawing
            },
            bottomBar = {
                if (!hideChrome && !useNavRail) {
                    SceneBottomNavBar(
                        selectedTabIndex = selectedTabIndex,
                        onSelectTab = selectTopTab,
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (!hideChrome && useNavRail) {
                    SceneNavRail(
                        selectedTabIndex = selectedTabIndex,
                        onSelectTab = selectTopTab,
                    )
                }

                val tabEnterFade = if (motion.reducedMotion) {
                    snap<Float>()
                } else {
                    tween<Float>(durationMillis = 90, easing = motion.emphasizedDecelerate)
                }
                val tabExitFade = if (motion.reducedMotion) {
                    snap<Float>()
                } else {
                    tween<Float>(durationMillis = 65, easing = motion.standardEasing)
                }
                val depthScaleIn = if (motion.reducedMotion) {
                    snap<Float>()
                } else {
                    tween<Float>(durationMillis = 155, easing = motion.emphasizedDecelerate)
                }
                val fastExitFloat = if (motion.reducedMotion) {
                    snap<Float>()
                } else {
                    tween<Float>(durationMillis = 95, easing = motion.standardEasing)
                }
                val enterSlideSpec = if (motion.reducedMotion) {
                    snap<androidx.compose.ui.unit.IntOffset>()
                } else {
                    tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = motion.screenTransitionMs,
                        easing = motion.emphasizedDecelerate,
                    )
                }
                val exitSlideSpec = if (motion.reducedMotion) {
                    snap<androidx.compose.ui.unit.IntOffset>()
                } else {
                    tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = 115,
                        easing = motion.standardEasing,
                    )
                }
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = Modifier.weight(1f),
                    enterTransition = {
                        if (motion.reducedMotion) {
                            fadeIn(snap())
                        } else {
                            val fromTab = initialState.destination.topTabIndex()
                            val toTab = targetState.destination.topTabIndex()
                            val targetHasWebView = targetState.destination.hostsLiveWebView()
                            when {
                                // Never scale/translate live WebView routes; pure GPU alpha crossfade keeps Chromium zero-jank
                                targetHasWebView -> fadeIn(tabEnterFade)
                                fromTab >= 0 && toTab >= 0 -> fadeIn(tabEnterFade) + scaleIn(depthScaleIn, initialScale = 0.985f)
                                toTab < 0 -> slideInHorizontally(enterSlideSpec) { it / 9 } + fadeIn(motion.screenSpec())
                                else -> fadeIn(tabEnterFade) + scaleIn(depthScaleIn, initialScale = 0.985f)
                            }
                        }
                    },
                    exitTransition = {
                        if (motion.reducedMotion) {
                            fadeOut(snap())
                        } else {
                            val fromTab = initialState.destination.topTabIndex()
                            val toTab = targetState.destination.topTabIndex()
                            val sourceHasWebView = initialState.destination.hostsLiveWebView()
                            when {
                                sourceHasWebView -> fadeOut(tabExitFade)
                                fromTab >= 0 && toTab >= 0 -> fadeOut(tabExitFade)
                                toTab < 0 -> scaleOut(fastExitFloat, targetScale = 0.975f) + fadeOut(fastExitFloat)
                                else -> fadeOut(fastExitFloat)
                            }
                        }
                    },
                    popEnterTransition = {
                        if (motion.reducedMotion) {
                            fadeIn(snap())
                        } else if (targetState.destination.hostsLiveWebView()) {
                            fadeIn(tabEnterFade)
                        } else {
                            scaleIn(depthScaleIn, initialScale = 0.975f) + fadeIn(tabEnterFade)
                        }
                    },
                    popExitTransition = {
                        if (motion.reducedMotion) {
                            fadeOut(snap())
                        } else {
                            val fromTab = initialState.destination.topTabIndex()
                            val sourceHasWebView = initialState.destination.hostsLiveWebView()
                            when {
                                sourceHasWebView -> fadeOut(fastExitFloat)
                                fromTab < 0 -> slideOutHorizontally(exitSlideSpec) { it / 9 } + fadeOut(fastExitFloat)
                                else -> fadeOut(tabExitFade)
                            }
                        }
                    },
                ) {
                    composable<HomeRoute> {
                        val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                        val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()
                        val navigateToFeed = remember(navController) {
                            {
                                navController.navigate(FeedRoute) {
                                    launchSingleTop = true
                                }
                            }
                        }
                        val onOpenSceneFromHome: (String) -> Unit = remember(feedViewModel, navigateToFeed) {
                            { referenceId ->
                                feedViewModel.openFromHome(referenceId = referenceId)
                                navigateToFeed()
                            }
                        }
                        val onOpenFeedFromHome: () -> Unit = remember(feedViewModel, navigateToFeed) {
                            {
                                feedViewModel.openFromHome()
                                navigateToFeed()
                            }
                        }
                        val onOpenRandomFromHome: () -> Unit = remember(feedViewModel, navigateToFeed) {
                            {
                                feedViewModel.openFromHome(startRandom = true)
                                navigateToFeed()
                            }
                        }
                        val onOpenLevelFromHome: (String) -> Unit = remember(feedViewModel, navigateToFeed) {
                            { cefr ->
                                feedViewModel.openFromHome(cefrFilter = cefr)
                                navigateToFeed()
                            }
                        }
                        val onOpenFlicksFromHome: () -> Unit = remember(contextChainViewModel, selectTopTab) {
                            {
                                contextChainViewModel.exitCustomFocusStream()
                                selectTopTab(ContextChainRoute)
                            }
                        }
                        val onOpenVerticalShortFromHome: (String, List<String>) -> Unit =
                            remember(contextChainViewModel, selectTopTab) {
                                { refId, allIds ->
                                    contextChainViewModel.openVerticalShortShowcase(
                                        startReferenceId = refId,
                                        showcaseReferenceIds = allIds,
                                        autoPlay = true,
                                    )
                                    selectTopTab(ContextChainRoute)
                                }
                            }
                        val onOpenPatternFromHome: (String, String?) -> Unit =
                            remember(openPhraseChainFromAnywhere) {
                                { phrase, meaningTr ->
                                    openPhraseChainFromAnywhere(phrase, meaningTr, null)
                                }
                            }
                        val onOpenSearchFromHome: () -> Unit = remember(selectTopTab) {
                            { selectTopTab(DiscoverRoute) }
                        }
                        val onOpenLibraryFromHome: () -> Unit = remember(selectTopTab) {
                            { selectTopTab(LibraryRoute) }
                        }
                        val onOpenSettingsFromHome: () -> Unit = remember(mainViewModel) {
                            {
                                mainViewModel.refreshRecordingStats()
                                showSettings = true
                            }
                        }
                        val onOpenComprehensionFromHome: (String?) -> Unit =
                            remember(navController, comprehensionViewModel, canAutoPlayFeed) {
                                { challengeId ->
                                    comprehensionViewModel.openChallenge(
                                        challengeId = challengeId,
                                        autoPlay = canAutoPlayFeed,
                                    )
                                    navController.navigate(ComprehensionRoute(challengeId = challengeId)) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        HomeScreen(
                            homeUiState = homeState,
                            mainUiState = mainState,
                            onOpenScene = onOpenSceneFromHome,
                            onOpenFeed = onOpenFeedFromHome,
                            onOpenRandomScene = onOpenRandomFromHome,
                            onOpenLevel = onOpenLevelFromHome,
                            onOpenFlicks = onOpenFlicksFromHome,
                            onOpenVerticalShort = onOpenVerticalShortFromHome,
                            onOpenPattern = onOpenPatternFromHome,
                            onOpenOfflineClip = openClip,
                            onOpenSearch = onOpenSearchFromHome,
                            onOpenLibrary = onOpenLibraryFromHome,
                            onOpenFsrsReview = openFsrsReview,
                            onOpenSettings = onOpenSettingsFromHome,
                            onOpenComprehension = onOpenComprehensionFromHome,
                        )
                    }

                    composable<FeedRoute> {
                        val onOpenSettingsFromFeed = remember(mainViewModel) {
                            {
                                mainViewModel.refreshRecordingStats()
                                showSettings = true
                            }
                        }
                        val onSwitchToOffline = remember(selectTopTab) {
                            {
                                isFeedFullscreen = false
                                selectTopTab(DiscoverRoute)
                            }
                        }
                        val onOpenOfflineFromFeed: (String) -> Unit = remember(openClip) {
                            { offlineClipId ->
                                isFeedFullscreen = false
                                openClip(offlineClipId, null)
                            }
                        }
                        val onFullscreenToggle: (Boolean) -> Unit = remember {
                            { fullscreen -> isFeedFullscreen = fullscreen }
                        }
                        val onBackFromFeed: () -> Unit = remember(navController) {
                            {
                                isFeedFullscreen = false
                                navController.popBackStack()
                            }
                        }
                        YouTubeFeedScreen(
                            viewModel = feedViewModel,
                            onOpenSettings = onOpenSettingsFromFeed,
                            onSwitchToOfflineCatalog = onSwitchToOffline,
                            onOpenOfflineClip = onOpenOfflineFromFeed,
                            onFullscreenChange = onFullscreenToggle,
                            canMountWebView = canMountWebView,
                            onCountWordInOtherScenes = countWordInOtherScenes,
                            onOpenPhraseChain = openPhraseChainFromAnywhere,
                            onBack = onBackFromFeed,
                        )
                    }

                    composable<ContextChainRoute> {
                        val onPatternsFullscreenToggle: (Boolean) -> Unit = remember {
                            { fullscreen -> isPatternsFullscreen = fullscreen }
                        }
                        ContextChainScreen(
                            viewModel = contextChainViewModel,
                            onCountWordInOtherScenes = countWordInOtherScenes,
                            onFullscreenChange = onPatternsFullscreenToggle,
                            canMountWebView = canMountWebView,
                        )
                    }

                    composable<DiscoverRoute> {
                        val discoverState by mainViewModel.uiState.collectAsStateWithLifecycle()
                        val discoverYouTubeState by mainViewModel.discoverYouTubeState.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) {
                            mainViewModel.ensureOfflineCoverageLoaded()
                        }
                        DiscoverScreen(
                            uiState = discoverState,
                            onOpenClip = openClip,
                            onOpenYouTubeReference = openYouTubeReference,
                            onOpenPreClipDeck = mainViewModel::openPreClipDeck,
                            discoverYouTubeState = discoverYouTubeState,
                            onEnsureYouTubeCatalogLoaded = mainViewModel::ensureDiscoverYouTubeLoaded,
                            onYouTubeFilterChanged = mainViewModel::onDiscoverYouTubeFilterChanged,
                            onLoadMoreYouTube = mainViewModel::loadMoreDiscoverYouTube,
                            onReshuffleDiscover = mainViewModel::reshuffleDiscover,
                        )
                    }

                    composable<LibraryRoute> {
                        val libraryState by mainViewModel.uiState.collectAsStateWithLifecycle()
                        val dictionaryViewModel: DictionaryViewModel = viewModel(
                            factory = DictionaryViewModel.factory(
                                lexiconRepository = container.lexiconRepository,
                                savedLexiconRepository = container.savedLexiconRepository,
                            ),
                        )
                        LibraryScreen(
                            uiState = libraryState,
                            dictionaryViewModel = dictionaryViewModel,
                            onOpenClipAt = { clipId, startMs -> openClip(clipId, startMs) },
                            onRemoveSavedCue = mainViewModel::removeSavedCue,
                            onRemoveSavedWord = mainViewModel::removeSavedWord,
                            onRecordWordReview = mainViewModel::recordWordReview,
                            onVerifyPackIntegrity = mainViewModel::verifyBundledPackIntegrity,
                            onToggleWifiOnlyDownloads = mainViewModel::setWifiOnlyDownloads,
                        )
                    }

                    composable<ProgressRoute> {
                        val progressState by mainViewModel.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) {
                            mainViewModel.ensureOfflineCoverageLoaded()
                        }
                        ProgressScreen(
                            uiState = progressState,
                            onOpenClip = openClip,
                            onOpenFsrsReview = openFsrsReview,
                        )
                    }

                    composable<PlayerRoute> { entry ->
                        val args = entry.toRoute<PlayerRoute>()
                        val appContext = LocalContext.current.applicationContext
                        val playerViewModel: PlayerViewModel = viewModel(
                            key = "player_${args.clipId}_${args.startMs}",
                            factory = PlayerViewModel.factory(
                                context = appContext,
                                clipId = args.clipId,
                                explicitStartMs = args.startMs.takeIf { it >= 0L },
                                catalogRepository = container.catalogRepository,
                                progressRepository = container.progressRepository,
                                preferencesRepository = container.preferencesRepository,
                                wordLookupService = container.wordLookupService,
                                savedLexiconRepository = container.savedLexiconRepository,
                            ),
                        )
                        PlayerScreen(
                            viewModel = playerViewModel,
                            onBack = { navController.popBackStack() },
                            onStartLesson = { openLesson(args.clipId) },
                            onStartShadowing = { cueId -> openShadowing(args.clipId, cueId) },
                            onCountWordInOtherScenes = countWordInOtherScenes,
                            onOpenPhraseChain = openPhraseChainFromAnywhere,
                        )
                    }

                    composable<ShadowingRoute> { entry ->
                        val args = entry.toRoute<ShadowingRoute>()
                        val appContext = LocalContext.current.applicationContext
                        val shadowingViewModel: ShadowingViewModel = viewModel(
                            key = "shadowing_${args.clipId}_${args.cueId ?: "first"}",
                            factory = ShadowingViewModel.factory(
                                context = appContext,
                                clipId = args.clipId,
                                initialCueId = args.cueId,
                                catalogRepository = container.catalogRepository,
                                learningEngineRepository = container.learningEngineRepository,
                                recordingStore = container.shadowingRecordingStore,
                                asrModelManager = container.asrModelManager,
                            ),
                        )
                        ShadowingScreen(
                            viewModel = shadowingViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable<LessonRoute> { entry ->
                        val args = entry.toRoute<LessonRoute>()
                        val appContext = LocalContext.current.applicationContext
                        val lessonViewModel: LessonViewModel = viewModel(
                            key = "lesson_${args.clipId}",
                            factory = LessonViewModel.factory(
                                context = appContext,
                                clipId = args.clipId,
                                clipLessonRepository = container.clipLessonRepository,
                                catalogRepository = container.catalogRepository,
                                learningEngineRepository = container.learningEngineRepository,
                            ),
                        )
                        LessonScreen(
                            viewModel = lessonViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenFsrsReview = {
                                navController.popBackStack()
                                openFsrsReview()
                            },
                        )
                    }

                    composable<ReviewRoute> {
                        val reviewViewModel: FsrsReviewViewModel = viewModel(
                            factory = FsrsReviewViewModel.factory(
                                learningEngineRepository = container.learningEngineRepository,
                            ),
                        )
                        FsrsReviewScreen(
                            viewModel = reviewViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenClipLesson = { clipId -> openLesson(clipId) },
                        )
                    }

                    composable<YouTubeStudyRoute> { entry ->
                        val args = entry.toRoute<YouTubeStudyRoute>()
                        val appContext = LocalContext.current.applicationContext
                        val ytViewModel: YouTubeStudyViewModel = viewModel(
                            key = "yt_${args.referenceId}",
                            factory = YouTubeStudyViewModel.factory(
                                referenceId = args.referenceId,
                                youtubeCatalogRepository = container.youtubeCatalogRepository,
                                networkStatusProvider = container.networkStatusProvider,
                                preferencesRepository = container.preferencesRepository,
                                wordLookupService = container.wordLookupService,
                                savedLexiconRepository = container.savedLexiconRepository,
                                onOpenExternalUrl = { url ->
                                    val parsed = runCatching { Uri.parse(url) }.getOrNull()
                                    if (parsed != null && parsed.scheme.equals("https", ignoreCase = true)) {
                                        val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        runCatching { appContext.startActivity(intent) }
                                    }
                                },
                            ),
                        )
                        YouTubeStudyScreen(
                            viewModel = ytViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenOfflineClip = { offlineClipId -> openClip(offlineClipId, null) },
                            onCountWordInOtherScenes = countWordInOtherScenes,
                            onOpenPhraseChain = openPhraseChainFromAnywhere,
                        )
                    }

                    composable<ComprehensionRoute> {
                        ComprehensionScreen(
                            viewModel = comprehensionViewModel,
                            onBack = {
                                comprehensionViewModel.onHostPaused()
                                navController.popBackStack()
                            },
                            canMountWebView = canMountWebView,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SceneBottomNavBar(
    selectedTabIndex: Int,
    onSelectTab: (Any) -> Unit,
) {
    val motion = SceneTheme.motion
    val liftPx = with(LocalDensity.current) { (-2).dp.toPx() }
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        windowInsets = WindowInsets.navigationBars,
    ) {
        TopDestinations.forEachIndexed { index, dest ->
            val selected = index == selectedTabIndex
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1.12f else 1.0f,
                animationSpec = motion.springBouncyPop(),
                label = "nav_bar_icon_scale_${dest.testTag}",
            )
            val iconLift by animateFloatAsState(
                targetValue = if (selected && !motion.reducedMotion) liftPx else 0f,
                animationSpec = motion.springBouncyPop(),
                label = "nav_bar_icon_lift_${dest.testTag}",
            )
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(dest.route) },
                icon = {
                    Icon(
                        painter = painterResource(
                            id = if (selected) dest.selectedIconRes else dest.unselectedIconRes,
                        ),
                        contentDescription = stringResource(dest.labelRes),
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                            translationY = iconLift
                        },
                    )
                },
                label = {
                    Text(
                        text = stringResource(dest.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                modifier = Modifier.testTag(dest.testTag),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun SceneNavRail(
    selectedTabIndex: Int,
    onSelectTab: (Any) -> Unit,
) {
    val motion = SceneTheme.motion
    val liftPx = with(LocalDensity.current) { (-2).dp.toPx() }
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        TopDestinations.forEachIndexed { index, dest ->
            val selected = index == selectedTabIndex
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1.12f else 1.0f,
                animationSpec = motion.springBouncyPop(),
                label = "nav_rail_icon_scale_${dest.testTag}",
            )
            val iconLift by animateFloatAsState(
                targetValue = if (selected && !motion.reducedMotion) liftPx else 0f,
                animationSpec = motion.springBouncyPop(),
                label = "nav_rail_icon_lift_${dest.testTag}",
            )
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(dest.route) },
                icon = {
                    Icon(
                        painter = painterResource(
                            id = if (selected) dest.selectedIconRes else dest.unselectedIconRes,
                        ),
                        contentDescription = stringResource(dest.labelRes),
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                            translationY = iconLift
                        },
                    )
                },
                label = {
                    Text(
                        text = stringResource(dest.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                modifier = Modifier.testTag(dest.testTag),
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
