package com.example.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.core.design.SceneLaunchPalette
import com.example.core.design.SceneTheme
import com.example.core.design.components.SceneLineLogoMark
import com.example.feature.main.MainAppUiState

/**
 * Minimal, visual-first Netflix-style landing showcase ("Anasayfa").
 *
 * Replaces cold-start auto-play video with a clean curated visual hub showing the app's core
 * experiences (Flicks, Sahne Akışı, Tekrar/Sözlük, Çevrimdışı) and diverse cinema rails
 * (Dikey Flicks, Kalıplar, Filmler, Diziler, Animasyon, Seviyeler, Çevrimdışı) without text clutter.
 */
@Composable
fun HomeScreen(
    homeUiState: HomeUiState,
    mainUiState: MainAppUiState,
    onOpenScene: (referenceId: String) -> Unit,
    onOpenFeed: () -> Unit,
    onOpenRandomScene: () -> Unit,
    onOpenLevel: (cefr: String) -> Unit,
    onOpenFlicks: () -> Unit,
    onOpenVerticalShort: (referenceId: String, showcaseIds: List<String>) -> Unit,
    onOpenPattern: (phrase: String, meaningTr: String?) -> Unit,
    onOpenOfflineClip: (clipId: String, startMs: Long?) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenFsrsReview: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenComprehension: (challengeId: String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    val listState = rememberLazyListState()
    val isScrolledPastHero by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 140
        }
    }
    val topBarColor by animateColorAsState(
        targetValue = if (isScrolledPastHero) {
            MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
        } else {
            Color.Transparent
        },
        animationSpec = motion.hudEnterSpec(),
        label = "home_top_bar_bg",
    )
    val topBarInk by animateColorAsState(
        targetValue = if (isScrolledPastHero) {
            MaterialTheme.colorScheme.onBackground
        } else {
            SceneLaunchPalette.lowerCueIvory
        },
        animationSpec = motion.hudEnterSpec(),
        label = "home_top_bar_ink",
    )
    val topBarDividerAlpha by animateFloatAsState(
        targetValue = if (isScrolledPastHero) 1f else 0f,
        animationSpec = motion.hudEnterSpec(),
        label = "home_top_bar_divider",
    )

    // Keep system status bar clock/icons crisp white over the dark hero billboard even in Light Theme,
    // and cleanly restore the original theme polarity when scrolled past the hero or leaving Home.
    val hostView = LocalView.current
    DisposableEffect(hostView, isScrolledPastHero) {
        var ctx = hostView.context
        while (ctx is ContextWrapper && ctx !is Activity) {
            ctx = ctx.baseContext
        }
        val window = (ctx as? Activity)?.window
        val controller = if (window != null) {
            WindowInsetsControllerCompat(window, hostView)
        } else {
            null
        }
        val previousLightBars = controller?.isAppearanceLightStatusBars
        if (controller != null && !isScrolledPastHero) {
            controller.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (controller != null && previousLightBars != null) {
                controller.isAppearanceLightStatusBars = previousLightBars
            }
        }
    }

    val showcase = homeUiState.showcase
    val offlineClips = mainUiState.clips
    val continueProgress = mainUiState.progressHistory.firstOrNull()
    val continueClip = remember(continueProgress, offlineClips) {
        continueProgress?.let { prog -> offlineClips.firstOrNull { it.clipId == prog.clipId } }
    }
    val dueFsrsCount = remember(mainUiState.fsrsStates) { mainUiState.dueFsrsCount() }
    val verticalShortIds = remember(showcase.verticalShorts) {
        showcase.verticalShorts.map { it.referenceId }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 960.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                item(key = "hero_billboard", contentType = "hero") {
                    HomeHeroBillboard(
                        hero = showcase.hero,
                        offlineFallbackClip = offlineClips.firstOrNull(),
                        isOnline = mainUiState.isOnline,
                        scrollOffsetPxProvider = {
                            if (listState.firstVisibleItemIndex == 0) {
                                listState.firstVisibleItemScrollOffset
                            } else {
                                400
                            }
                        },
                        onPlayHero = {
                            val hero = showcase.hero
                            when {
                                hero != null && mainUiState.isOnline -> {
                                    if (hero.isVerticalShort) {
                                        onOpenVerticalShort(hero.referenceId, verticalShortIds)
                                    } else {
                                        onOpenScene(hero.referenceId)
                                    }
                                }

                                offlineClips.isNotEmpty() -> {
                                    onOpenOfflineClip(offlineClips.first().clipId, null)
                                }

                                hero != null -> onOpenScene(hero.referenceId)
                                else -> onOpenFeed()
                            }
                        },
                        onPlayRandom = {
                            if (mainUiState.isOnline) {
                                onOpenRandomScene()
                            } else if (offlineClips.isNotEmpty()) {
                                onOpenOfflineClip(offlineClips.random().clipId, null)
                            } else {
                                onOpenRandomScene()
                            }
                        },
                    )
                }

                item(key = "quick_modes", contentType = "quick_modes") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "mode_comprehension", contentType = "mode") {
                            HomeQuickModeChip(
                                label = stringResource(R.string.home_quick_comprehension),
                                accentColor = MaterialTheme.colorScheme.secondary,
                                iconRes = R.drawable.ic_scene_comprehension,
                                onClick = { onOpenComprehension(null) },
                                testTag = "home_quick_comprehension",
                            )
                        }
                        item(key = "mode_flicks", contentType = "mode") {
                            HomeQuickModeChip(
                                label = stringResource(R.string.home_quick_flicks),
                                accentColor = MaterialTheme.colorScheme.primary,
                                iconRes = R.drawable.ic_nav_patterns_filled,
                                onClick = onOpenFlicks,
                                testTag = "home_quick_flicks",
                            )
                        }
                        item(key = "mode_feed", contentType = "mode") {
                            HomeQuickModeChip(
                                label = stringResource(R.string.home_quick_feed),
                                accentColor = MaterialTheme.colorScheme.secondary,
                                iconVector = Icons.Rounded.PlayArrow,
                                onClick = onOpenFeed,
                                testTag = "home_quick_feed",
                            )
                        }
                        item(key = "mode_review_or_dict", contentType = "mode") {
                            if (dueFsrsCount > 0) {
                                HomeQuickModeChip(
                                    label = stringResource(R.string.home_quick_review, dueFsrsCount),
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    iconVector = Icons.Rounded.Replay,
                                    onClick = onOpenFsrsReview,
                                    testTag = "home_quick_review_or_dict",
                                )
                            } else {
                                HomeQuickModeChip(
                                    label = stringResource(R.string.home_quick_dictionary),
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    iconRes = R.drawable.ic_nav_library_filled,
                                    onClick = onOpenLibrary,
                                    testTag = "home_quick_review_or_dict",
                                )
                            }
                        }
                        if (offlineClips.isNotEmpty()) {
                            item(key = "mode_offline", contentType = "mode") {
                                HomeQuickModeChip(
                                    label = stringResource(R.string.home_quick_offline),
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    iconVector = Icons.Outlined.OfflineBolt,
                                    onClick = { onOpenOfflineClip(offlineClips.first().clipId, null) },
                                    testTag = "home_quick_offline",
                                )
                            }
                        }
                    }
                }

                if (continueClip != null && continueProgress != null) {
                    item(key = "continue_watching", contentType = "continue") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeSectionHeader(
                                title = stringResource(R.string.home_section_continue),
                            )
                            HomeContinueCard(
                                clip = continueClip,
                                progress = continueProgress,
                                onClick = {
                                    onOpenOfflineClip(
                                        continueClip.clipId,
                                        continueProgress.lastPositionMs.takeIf { it > 0L },
                                    )
                                },
                            )
                        }
                    }
                }

                if (homeUiState.comprehensionCards.isNotEmpty()) {
                    item(key = "rail_comprehension", contentType = "rail_comprehension") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeSectionHeader(
                                title = stringResource(R.string.home_section_comprehension),
                                actionLabel = stringResource(R.string.home_see_all),
                                onActionClick = { onOpenComprehension(null) },
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.testTag("home_comprehension_rail"),
                            ) {
                                items(
                                    items = homeUiState.comprehensionCards,
                                    key = { it.challengeId },
                                    contentType = { "comprehension_card" },
                                ) { card ->
                                    HomeComprehensionPosterCard(
                                        card = card,
                                        onClick = { onOpenComprehension(card.challengeId) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (showcase.verticalShorts.isNotEmpty()) {
                    item(key = "rail_vertical_shorts", contentType = "rail_shorts") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeSectionHeader(
                                title = stringResource(R.string.home_section_vertical_shorts),
                                actionLabel = stringResource(R.string.home_see_all),
                                onActionClick = onOpenFlicks,
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.testTag("home_shorts_rail"),
                            ) {
                                items(
                                    items = showcase.verticalShorts,
                                    key = { it.referenceId },
                                    contentType = { "short_card" },
                                ) { card ->
                                    HomeVerticalShortCard(
                                        card = card,
                                        onClick = { onOpenVerticalShort(card.referenceId, verticalShortIds) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (showcase.featuredPatterns.isNotEmpty()) {
                    item(key = "rail_patterns", contentType = "rail_patterns") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeSectionHeader(
                                title = stringResource(R.string.home_section_patterns),
                                actionLabel = stringResource(R.string.home_see_all),
                                onActionClick = onOpenFlicks,
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.testTag("home_patterns_rail"),
                            ) {
                                itemsIndexed(
                                    items = showcase.featuredPatterns,
                                    key = { _, item -> item.normalizedKey },
                                    contentType = { _, _ -> "pattern_tile" },
                                ) { idx, pattern ->
                                    HomePatternTile(
                                        pattern = pattern,
                                        index = idx,
                                        onClick = { onOpenPattern(pattern.phrase, pattern.meaningTr) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (showcase.movies.isNotEmpty()) {
                    item(key = "rail_movies", contentType = "rail_widescreen") {
                        HomeWidescreenRail(
                            title = stringResource(R.string.home_section_movies),
                            cards = showcase.movies,
                            railTestTag = "home_movies_rail",
                            onSeeAll = onOpenFeed,
                            onSelectCard = { onOpenScene(it.referenceId) },
                        )
                    }
                }

                if (showcase.series.isNotEmpty()) {
                    item(key = "rail_series", contentType = "rail_widescreen") {
                        HomeWidescreenRail(
                            title = stringResource(R.string.home_section_series),
                            cards = showcase.series,
                            railTestTag = "home_series_rail",
                            onSeeAll = onOpenFeed,
                            onSelectCard = { onOpenScene(it.referenceId) },
                        )
                    }
                }

                if (showcase.animations.isNotEmpty()) {
                    item(key = "rail_animations", contentType = "rail_widescreen") {
                        HomeWidescreenRail(
                            title = stringResource(R.string.home_section_animation),
                            cards = showcase.animations,
                            railTestTag = "home_animations_rail",
                            onSeeAll = onOpenFeed,
                            onSelectCard = { onOpenScene(it.referenceId) },
                        )
                    }
                }

                if (showcase.availableCefrLevels.isNotEmpty()) {
                    item(key = "rail_levels", contentType = "rail_levels") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeSectionHeader(
                                title = stringResource(R.string.home_section_levels),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.testTag("home_levels_rail"),
                            ) {
                                items(
                                    items = showcase.availableCefrLevels,
                                    key = { it },
                                    contentType = { "level_tile" },
                                ) { level ->
                                    HomeLevelTile(
                                        cefrLevel = level,
                                        onClick = { onOpenLevel(level) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (offlineClips.isNotEmpty()) {
                    item(key = "rail_offline", contentType = "rail_offline") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeSectionHeader(
                                title = stringResource(R.string.home_section_offline),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.testTag("home_offline_rail"),
                            ) {
                                items(
                                    items = offlineClips,
                                    key = { it.clipId },
                                    contentType = { "offline_card" },
                                ) { clip ->
                                    HomeOfflineSceneCard(
                                        clip = clip,
                                        onClick = { onOpenOfflineClip(clip.clipId, null) },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            HomeTopOverlayBar(
                containerColor = topBarColor,
                contentInk = topBarInk,
                dividerAlpha = topBarDividerAlpha,
                onSearchClick = onOpenSearch,
                onSettingsClick = onOpenSettings,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 960.dp),
            )
        }
    }
}

@Composable
private fun HomeWidescreenRail(
    title: String,
    cards: List<HomeSceneCard>,
    railTestTag: String,
    onSeeAll: () -> Unit,
    onSelectCard: (HomeSceneCard) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HomeSectionHeader(
            title = title,
            actionLabel = stringResource(R.string.home_see_all),
            onActionClick = onSeeAll,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag(railTestTag),
        ) {
            items(
                items = cards,
                key = { it.referenceId },
                contentType = { "widescreen_card" },
            ) { card ->
                HomeWidescreenPosterCard(
                    card = card,
                    onClick = { onSelectCard(card) },
                )
            }
        }
    }
}

@Composable
private fun HomeTopOverlayBar(
    containerColor: Color,
    contentInk: Color,
    dividerAlpha: Float,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SceneLineLogoMark(
                    size = 26.dp,
                    lowerColor = contentInk,
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentInk,
                    maxLines = 1,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("home_search_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.home_search_cd),
                        tint = contentInk,
                    )
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("home_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.settings_cd),
                        tint = contentInk,
                    )
                }
            }
        }
        if (dividerAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = dividerAlpha * 0.55f)),
            )
        }
    }
}
