package com.example.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.network.YouTubePosterCache
import com.example.data.catalog.ComprehensionCatalogRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.feature.comprehension.ComprehensionCategory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val showcase: HomeShowcaseSnapshot = HomeShowcaseSnapshot(),
    val comprehensionCards: List<HomeComprehensionCard> = emptyList(),
    val shuffleSeed: Long = 0L,
)

/**
 * Activity-scoped ViewModel powering SceneLine's Netflix-style Home showcase ("Anasayfa").
 *
 * Strictly zero WebView instantiation and zero auto-play video on cold start: loads only
 * lightweight indexed SQLite showcase rows + prefetches top visible posters into RAM off Main Thread.
 */
class HomeViewModel(
    private val youtubeCatalogRepository: YouTubeCatalogRepository,
    private val comprehensionCatalogRepository: ComprehensionCatalogRepository? = null,
    initialSeed: Long = Random.nextLong(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(shuffleSeed = initialSeed))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadShowcase(seed = initialSeed)
    }

    fun refreshShowcase() {
        val nextSeed = Random.nextLong()
        loadShowcase(seed = nextSeed)
    }

    private fun loadShowcase(seed: Long) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val snapshot = runCatching {
                youtubeCatalogRepository.loadHomeShowcase(shuffleSeed = seed)
            }.getOrElse { HomeShowcaseSnapshot() }

            val comprehensionRail = runCatching {
                val all = comprehensionCatalogRepository?.loadChallenges().orEmpty()
                if (all.isEmpty()) {
                    emptyList()
                } else {
                    val rng = Random(seed)
                    val movies = all.filter { it.category == ComprehensionCategory.MOVIE }.shuffled(rng)
                    val series = all.filter { it.category == ComprehensionCategory.SERIES }.shuffled(rng)
                    val animations = all.filter { it.category == ComprehensionCategory.ANIMATION }.shuffled(rng)
                    // Interleave Movie / Series / Animation so the Home rail feels maximally diverse
                    buildList(12) {
                        val seenFranchise = mutableSetOf<String>()
                        for (i in 0 until 6) {
                            listOfNotNull(
                                movies.getOrNull(i),
                                series.getOrNull(i),
                                animations.getOrNull(i),
                            ).forEach { item ->
                                if (size < 12 && seenFranchise.add(item.franchise)) {
                                    add(
                                        HomeComprehensionCard(
                                            challengeId = item.challengeId,
                                            videoId = item.videoId,
                                            franchise = item.franchise,
                                            cefrLevel = item.cefrLevel,
                                            sentenceCount = item.sentenceCount,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }.getOrDefault(emptyList())

            _uiState.value = HomeUiState(
                isLoading = false,
                showcase = snapshot,
                comprehensionCards = comprehensionRail,
                shuffleSeed = seed,
            )

            // Prefetch hero + immediately visible rail posters into RAM so carousels paint with zero flicker
            val priorityVideoIds = buildList(22) {
                snapshot.hero?.videoId?.let(::add)
                snapshot.verticalShorts.take(5).forEach { add(it.videoId) }
                comprehensionRail.take(4).forEach { add(it.videoId) }
                snapshot.movies.take(4).forEach { add(it.videoId) }
                snapshot.series.take(3).forEach { add(it.videoId) }
                snapshot.animations.take(3).forEach { add(it.videoId) }
            }
            YouTubePosterCache.prefetch(priorityVideoIds, maxCount = 18)
        }
    }

    companion object {
        fun factory(
            youtubeCatalogRepository: YouTubeCatalogRepository,
            comprehensionCatalogRepository: ComprehensionCatalogRepository? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(
                    youtubeCatalogRepository = youtubeCatalogRepository,
                    comprehensionCatalogRepository = comprehensionCatalogRepository,
                ) as T
            }
        }
    }
}
