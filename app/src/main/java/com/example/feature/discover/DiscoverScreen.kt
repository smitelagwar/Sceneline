package com.example.feature.discover

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.db.CatalogQueueRow
import com.example.core.design.SceneTheme
import com.example.core.design.components.EmptyStatePanel
import com.example.core.design.shimmerBackdrop
import com.example.core.design.snappyPressScale
import com.example.core.model.SceneClip
import com.example.core.model.SceneWordSearchMatch
import com.example.core.network.YouTubePosterCache
import com.example.domain.analytics.PersonalCoverageAnalyzer
import com.example.domain.timing.CueTimelineIndex
import com.example.feature.main.DiscoverYouTubeUiState
import com.example.feature.main.MainAppUiState
import com.example.core.design.components.CompactSceneRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.random.Random

@Immutable
internal sealed interface DiscoverFeedItem {
    val stableKey: String

    @Immutable
    data class OnlineScene(val row: CatalogQueueRow) : DiscoverFeedItem {
        override val stableKey: String get() = "online_${row.referenceId}"
    }

    @Immutable
    data class OfflineScene(
        val clip: SceneClip,
        val match: SceneWordSearchMatch?,
    ) : DiscoverFeedItem {
        override val stableKey: String get() = "offline_${clip.clipId}"
    }
}

private val DiscoverPosterFallbackBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF1A2234), Color(0xFF101624)),
)

private val DiscoverPosterScrimBrush = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f)),
)

@Composable
fun DiscoverScreen(
    uiState: MainAppUiState,
    onOpenClip: (clipId: String, startMs: Long?) -> Unit,
    onOpenYouTubeReference: (referenceId: String) -> Unit,
    onOpenPreClipDeck: ((SceneClip) -> Unit)? = null,
    discoverYouTubeState: DiscoverYouTubeUiState = DiscoverYouTubeUiState(
        availableLevels = uiState.youtubeCefrLevels,
    ),
    onEnsureYouTubeCatalogLoaded: () -> Unit = {},
    onYouTubeFilterChanged: (query: String, level: String?) -> Unit = { _, _ -> },
    onLoadMoreYouTube: () -> Unit = {},
    onReshuffleDiscover: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var offlineOnly by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedLevel by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val motion = SceneTheme.motion
    val shuffleIconRotation = remember { Animatable(0f) }

    // Immediately load the randomized online catalog when Discover opens so online & offline scenes mix right away.
    LaunchedEffect(Unit) {
        onEnsureYouTubeCatalogLoaded()
    }

    LaunchedEffect(query, selectedLevel) {
        onYouTubeFilterChanged(query, selectedLevel)
    }

    // Prefetch crisp scene poster thumbnails for the first visible online scenes off the main thread.
    LaunchedEffect(discoverYouTubeState.items, discoverYouTubeState.shuffleSeed, offlineOnly, uiState.isOnline) {
        if (!offlineOnly && uiState.isOnline && discoverYouTubeState.items.isNotEmpty()) {
            val videoIds = discoverYouTubeState.items
                .asSequence()
                .map { it.videoId }
                .filter { it.isNotBlank() }
                .distinct()
                .take(8)
                .toList()
            YouTubePosterCache.prefetch(videoIds, maxCount = 8)
        }
    }

    LaunchedEffect(
        listState,
        offlineOnly,
        discoverYouTubeState.items.size,
        discoverYouTubeState.hasMore,
        discoverYouTubeState.isLoadingMore,
    ) {
        if (offlineOnly || !discoverYouTubeState.hasMore || discoverYouTubeState.isLoadingMore) {
            return@LaunchedEffect
        }
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val totalLayoutItems = listState.layoutInfo.totalItemsCount
                if (totalLayoutItems > 0 && lastVisible >= totalLayoutItems - 8) {
                    onLoadMoreYouTube()
                }
            }
    }

    val availableLevels = remember(uiState.clips, uiState.youtubeCefrLevels, discoverYouTubeState.availableLevels, offlineOnly) {
        val onlineLevels = discoverYouTubeState.availableLevels.ifEmpty { uiState.youtubeCefrLevels }
        val offlineLevels = uiState.clips.map { it.cefrEstimate }
        val combined = if (offlineOnly) offlineLevels else onlineLevels + offlineLevels
        combined
            .map { it.uppercase(Locale.ROOT) }
            .distinct()
            .sortedBy(::cefrSortRank)
    }

    val lemmaMatchesByClipId: Map<String, SceneWordSearchMatch> by produceState(
        initialValue = emptyMap(),
        key1 = uiState.clips,
        key2 = query,
    ) {
        val trimmed = query.trim()
        value = if (trimmed.length >= 2) {
            withContext(Dispatchers.Default) {
                PersonalCoverageAnalyzer.searchScenesByWordOrLemma(uiState.clips, trimmed)
                    .associateBy { it.clip.clipId }
            }
        } else {
            emptyMap()
        }
    }

    val filteredOfflineClips = remember(uiState.clips, query, selectedLevel, lemmaMatchesByClipId) {
        val normalizedQuery = query.trim().lowercase(Locale.ROOT)
        uiState.clips.filter { clip ->
            val levelMatches = selectedLevel == null || clip.cefrEstimate.equals(selectedLevel, ignoreCase = true)
            val queryMatches = normalizedQuery.isEmpty() ||
                clip.clipId in lemmaMatchesByClipId ||
                clip.title.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                clip.subtitleTr.lowercase(Locale.forLanguageTag("tr")).contains(normalizedQuery) ||
                clip.topic.lowercase(Locale.forLanguageTag("tr")).contains(normalizedQuery) ||
                clip.focusExpression.lowercase(Locale.ROOT).contains(normalizedQuery)
            levelMatches && queryMatches
        }
    }

    val mixedItems = remember(
        discoverYouTubeState.items,
        discoverYouTubeState.shuffleSeed,
        filteredOfflineClips,
        lemmaMatchesByClipId,
        offlineOnly,
    ) {
        buildMixedDiscoverFeed(
            onlineRows = if (offlineOnly) emptyList() else discoverYouTubeState.items,
            offlineClips = filteredOfflineClips,
            lemmaMatchesByClipId = lemmaMatchesByClipId,
            shuffleSeed = discoverYouTubeState.shuffleSeed,
        )
    }

    val totalMatchingScenes = if (offlineOnly) {
        filteredOfflineClips.size
    } else {
        discoverYouTubeState.totalMatchingCount + filteredOfflineClips.size
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        val useTwoColumnGrid = maxWidth >= 840.dp
        val contentMaxWidth = if (useTwoColumnGrid) 1040.dp else 720.dp

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = contentMaxWidth)
                .testTag("discover_list"),
            contentPadding = PaddingValues(
                horizontal = SceneTheme.spacing.screenHorizontal,
                vertical = SceneTheme.spacing.lg,
            ),
            verticalArrangement = Arrangement.spacedBy(SceneTheme.spacing.md),
        ) {
            item(key = "discover_header", contentType = "discover_header") {
                val shuffleInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.discover_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.discover_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            onReshuffleDiscover()
                            coroutineScope.launch {
                                if (!motion.reducedMotion) {
                                    shuffleIconRotation.snapTo(0f)
                                    shuffleIconRotation.animateTo(
                                        targetValue = 180f,
                                        animationSpec = tween(durationMillis = 240, easing = motion.emphasizedDecelerate),
                                    )
                                    shuffleIconRotation.snapTo(0f)
                                }
                                listState.scrollToItem(0)
                            }
                        },
                        interactionSource = shuffleInteraction,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .snappyPressScale(shuffleInteraction, pressedScale = 0.95f)
                            .testTag("discover_shuffle_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = stringResource(R.string.discover_shuffle_cd),
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = shuffleIconRotation.value },
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.discover_shuffle_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            item(key = "discover_search", contentType = "discover_search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discover_search_input"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.discover_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.testTag("discover_search_clear"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.discover_clear_filter),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = SceneTheme.colors.subtleDivider,
                    ),
                )
            }

            item(key = "discover_filters", contentType = "discover_filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item(key = "filter_all", contentType = "filter_chip") {
                        FilterChip(
                            selected = selectedLevel == null && !offlineOnly,
                            onClick = {
                                selectedLevel = null
                                offlineOnly = false
                            },
                            label = { Text(text = stringResource(R.string.discover_filter_all)) },
                            modifier = Modifier.testTag("discover_filter_all"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                    item(key = "filter_offline_only", contentType = "filter_chip") {
                        FilterChip(
                            selected = offlineOnly,
                            onClick = { offlineOnly = !offlineOnly },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.OfflineBolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(text = stringResource(R.string.discover_filter_offline_only)) },
                            modifier = Modifier.testTag("discover_filter_offline_only"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        )
                    }
                    items(availableLevels, key = { "level_$it" }, contentType = { "filter_chip" }) { level ->
                        FilterChip(
                            selected = selectedLevel == level,
                            onClick = {
                                selectedLevel = if (selectedLevel == level) null else level
                            },
                            label = { Text(text = level) },
                            modifier = Modifier.testTag("discover_filter_$level"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            if (!uiState.isOnline && !offlineOnly) {
                item(key = "discover_offline_banner", contentType = "offline_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.50f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discover_offline_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.discover_offline_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            when {
                !offlineOnly && discoverYouTubeState.isLoadingInitial && mixedItems.isEmpty() -> {
                    item(key = "discover_loading", contentType = "loading_spinner") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                mixedItems.isEmpty() -> {
                    item(key = "discover_empty", contentType = "empty_state") {
                        EmptyStatePanel(
                            icon = Icons.Outlined.SearchOff,
                            title = stringResource(R.string.discover_empty_title),
                            body = stringResource(R.string.discover_empty_body),
                            actionLabel = stringResource(R.string.discover_clear_filter),
                            actionTestTag = "discover_reset_filters_button",
                            onAction = {
                                query = ""
                                selectedLevel = null
                                offlineOnly = false
                            },
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }

                else -> {
                    item(key = "discover_count", contentType = "section_count") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (offlineOnly) {
                                    stringResource(R.string.discover_offline_count_label, totalMatchingScenes)
                                } else {
                                    stringResource(R.string.discover_mixed_count_label, totalMatchingScenes)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (lemmaMatchesByClipId.isNotEmpty()) {
                                Text(
                                    text = "Kök/replik eşleşmesi etkin",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (useTwoColumnGrid) {
                        val rows = mixedItems.chunked(2)
                        items(
                            items = rows,
                            key = { pair -> pair.joinToString("__") { it.stableKey } },
                            contentType = { "discover_mixed_pair" },
                        ) { pair ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (motion.reducedMotion) {
                                            Modifier
                                        } else {
                                            Modifier.animateItem(
                                                fadeInSpec = motion.hudEnterSpec(),
                                                placementSpec = motion.springCrispSettle(),
                                                fadeOutSpec = motion.hudExitSpec(),
                                            )
                                        },
                                    ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { item ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        DiscoverMixedItemCard(
                                            item = item,
                                            uiState = uiState,
                                            onOpenClip = onOpenClip,
                                            onOpenYouTubeReference = onOpenYouTubeReference,
                                            onOpenPreClipDeck = onOpenPreClipDeck,
                                        )
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(
                            items = mixedItems,
                            key = { it.stableKey },
                            contentType = { item ->
                                when (item) {
                                    is DiscoverFeedItem.OnlineScene -> "discover_online_row"
                                    is DiscoverFeedItem.OfflineScene -> "discover_offline_row"
                                }
                            },
                        ) { item ->
                            Box(
                                modifier = if (motion.reducedMotion) {
                                    Modifier
                                } else {
                                    Modifier.animateItem(
                                        fadeInSpec = motion.hudEnterSpec(),
                                        placementSpec = motion.springCrispSettle(),
                                        fadeOutSpec = motion.hudExitSpec(),
                                    )
                                },
                            ) {
                                DiscoverMixedItemCard(
                                    item = item,
                                    uiState = uiState,
                                    onOpenClip = onOpenClip,
                                    onOpenYouTubeReference = onOpenYouTubeReference,
                                    onOpenPreClipDeck = onOpenPreClipDeck,
                                )
                            }
                        }
                    }

                    if (!offlineOnly && discoverYouTubeState.isLoadingMore) {
                        item(key = "discover_loading_more", contentType = "loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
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
private fun DiscoverMixedItemCard(
    item: DiscoverFeedItem,
    uiState: MainAppUiState,
    onOpenClip: (clipId: String, startMs: Long?) -> Unit,
    onOpenYouTubeReference: (referenceId: String) -> Unit,
    onOpenPreClipDeck: ((SceneClip) -> Unit)?,
) {
    when (item) {
        is DiscoverFeedItem.OnlineScene -> {
            DiscoverOnlineSceneCard(
                reference = item.row,
                isOnline = uiState.isOnline,
                onClick = { onOpenYouTubeReference(item.row.referenceId) },
            )
        }

        is DiscoverFeedItem.OfflineScene -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactSceneRow(
                    clip = item.clip,
                    progress = uiState.progressByClipId[item.clip.clipId],
                    coverage = uiState.coverageByClipId[item.clip.clipId],
                    onClick = { onOpenClip(item.clip.clipId, item.match?.cue?.startMs) },
                    onOpenPreClipDeck = onOpenPreClipDeck?.let { cb -> { cb(item.clip) } },
                )
                if (item.match != null) {
                    WordMatchCueHint(match = item.match)
                }
            }
        }
    }
}

@Composable
private fun DiscoverOnlineSceneCard(
    reference: CatalogQueueRow,
    isOnline: Boolean,
    onClick: () -> Unit,
) {
    val motion = SceneTheme.motion
    val cardInteraction = remember(reference.referenceId) { MutableInteractionSource() }
    val cachedInitially = remember(reference.videoId) { YouTubePosterCache.getCached(reference.videoId) }
    val posterBitmap by produceState<ImageBitmap?>(
        initialValue = cachedInitially,
        key1 = reference.videoId,
        key2 = isOnline,
    ) {
        if (value == null && isOnline && reference.videoId.isNotBlank()) {
            value = YouTubePosterCache.getOrFetch(reference.videoId)
        }
    }
    val posterAlpha = remember(reference.videoId) {
        Animatable(if (cachedInitially != null || motion.reducedMotion) 1f else 0f)
    }
    LaunchedEffect(reference.videoId, posterBitmap != null, motion.reducedMotion) {
        if (posterBitmap != null && posterAlpha.value < 1f) {
            if (motion.reducedMotion) {
                posterAlpha.snapTo(1f)
            } else {
                posterAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 140, easing = motion.emphasizedDecelerate),
                )
            }
        }
    }

    Surface(
        onClick = onClick,
        interactionSource = cardInteraction,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
        modifier = Modifier
            .fillMaxWidth()
            .snappyPressScale(cardInteraction, pressedScale = 0.98f)
            .testTag("discover_online_card_${reference.referenceId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 92.dp, height = 58.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DiscoverPosterFallbackBrush)
                    .shimmerBackdrop(
                        active = posterBitmap == null && isOnline,
                        baseColor = Color(0xFF151C28),
                        highlightColor = Color(0xFF232E42),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = posterBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = posterAlpha.value },
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DiscoverPosterScrimBrush),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = if (bmp != null) 0.52f else 0.32f),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = reference.cefrEstimate,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.feed_clip_duration_sec, reference.segmentDurationSeconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (isOnline) {
                            stringResource(R.string.discover_badge_online)
                        } else {
                            stringResource(R.string.discover_badge_requires_internet)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOnline) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = reference.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = reference.subtitleTr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WordMatchCueHint(match: SceneWordSearchMatch) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .testTag("discover_match_hint_${match.clip.clipId}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (match.matchedViaLemma) {
                    "Kök (${match.matchedSurface})"
                } else {
                    CueTimelineIndex.formatTimecode(match.cue.startMs)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "“${match.cue.textEn}”",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Shuffles offline clips deterministically with [shuffleSeed] and interleaves them seamlessly
 * throughout the seeded-random online scenes so Discover presents a fresh, varied mix on every load/shuffle.
 */
internal fun buildMixedDiscoverFeed(
    onlineRows: List<CatalogQueueRow>,
    offlineClips: List<SceneClip>,
    lemmaMatchesByClipId: Map<String, SceneWordSearchMatch>,
    shuffleSeed: Long,
): List<DiscoverFeedItem> {
    val rng = Random(shuffleSeed xor 0x5A17_C11FL)
    val shuffledOffline = if (offlineClips.size <= 1) {
        offlineClips
    } else {
        offlineClips.shuffled(rng)
    }

    if (onlineRows.isEmpty()) {
        return shuffledOffline.map { clip ->
            DiscoverFeedItem.OfflineScene(clip = clip, match = lemmaMatchesByClipId[clip.clipId])
        }
    }
    if (shuffledOffline.isEmpty()) {
        return onlineRows.map { DiscoverFeedItem.OnlineScene(it) }
    }

    val result = ArrayList<DiscoverFeedItem>(onlineRows.size + shuffledOffline.size)
    var onlineIdx = 0
    var offlineIdx = 0
    // Place the first offline clip within the first 0..3 items, then space naturally every 2..5 online scenes.
    var nextOfflineCountdown = rng.nextInt(0, 4)

    while (onlineIdx < onlineRows.size) {
        if (offlineIdx < shuffledOffline.size && nextOfflineCountdown <= 0) {
            val clip = shuffledOffline[offlineIdx++]
            result.add(DiscoverFeedItem.OfflineScene(clip = clip, match = lemmaMatchesByClipId[clip.clipId]))
            nextOfflineCountdown = rng.nextInt(2, 6)
        } else {
            result.add(DiscoverFeedItem.OnlineScene(onlineRows[onlineIdx++]))
            nextOfflineCountdown -= 1
        }
    }

    while (offlineIdx < shuffledOffline.size) {
        val clip = shuffledOffline[offlineIdx++]
        result.add(DiscoverFeedItem.OfflineScene(clip = clip, match = lemmaMatchesByClipId[clip.clipId]))
    }

    return result
}

private fun cefrSortRank(level: String): Int = when (level.uppercase(Locale.ROOT)) {
    "A1" -> 1
    "A2" -> 2
    "B1" -> 3
    "B2" -> 4
    "C1" -> 5
    "C2" -> 6
    else -> 99
}
