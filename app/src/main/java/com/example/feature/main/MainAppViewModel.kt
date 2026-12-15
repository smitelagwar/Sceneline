package com.example.feature.main

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.db.CatalogQueueRow
import com.example.core.design.ThemePreference
import com.example.core.design.components.LaunchIntroPhase
import com.example.core.model.ClipCoverageReport
import com.example.core.model.ContentPackManifest
import com.example.core.model.DailyStudyPoint
import com.example.core.model.FsrsDistributionSummary
import com.example.core.model.FsrsReviewState
import com.example.core.model.LearningSkill
import com.example.core.model.LexiconReviewState
import com.example.core.model.PackAuditResult
import com.example.core.model.PilotCatalog
import com.example.core.model.PlaybackProgress
import com.example.core.model.PreClipDeck
import com.example.core.model.PreClipDeckItem
import com.example.core.model.SavedCue
import com.example.core.model.SavedLexiconItem
import com.example.core.model.SceneClip
import com.example.core.model.SelfReportStatus
import com.example.core.model.SkillEvidenceSummary
import com.example.core.model.SubtitleMode
import com.example.core.model.UserPreferences
import com.example.core.network.NetworkStatusProvider
import com.example.core.network.StartupWarmup
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.LearningEngineRepository
import com.example.data.learning.ProgressExportService
import com.example.data.learning.SavedLexiconRepository
import com.example.data.learning.StudyProgressRepository
import com.example.data.pack.ContentPackManager
import com.example.data.speech.RecordingStorageStats
import com.example.data.speech.ShadowingRecordingStore
import com.example.domain.analytics.PersonalCoverageAnalyzer
import com.example.domain.lexicon.TextNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class AppShellChromeState(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val reducedMotion: Boolean = false,
    val catalogLoaded: Boolean = false,
    val feedCatalogReady: Boolean = false,
)

@Immutable
sealed interface CatalogLoadState {
    data object Loading : CatalogLoadState
    @Immutable
    data class Ready(val catalog: PilotCatalog) : CatalogLoadState
    @Immutable
    data class Error(val message: String) : CatalogLoadState
}

@Immutable
data class PackOverviewState(
    val bundledManifest: ContentPackManifest? = null,
    val lastAudit: PackAuditResult? = null,
    val isAuditing: Boolean = false,
    val installedExtraBytes: Long = 0L,
)

@Immutable
data class A7AnalyticsSlice(
    val coverageByClipId: Map<String, ClipCoverageReport> = emptyMap(),
    val activePreClipDeck: PreClipDeck? = null,
    val isLoadingPreClipDeck: Boolean = false,
    val recordingStats: RecordingStorageStats = RecordingStorageStats(0, 0L),
)

@Immutable
data class DiscoverYouTubeUiState(
    val items: List<CatalogQueueRow> = emptyList(),
    val totalMatchingCount: Int = 0,
    val availableLevels: List<String> = emptyList(),
    val selectedLevel: String? = null,
    val searchQuery: String = "",
    val shuffleSeed: Long = 0L,
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
)

@Immutable
data class MainAppUiState(
    val catalogState: CatalogLoadState = CatalogLoadState.Loading,
    val totalYouTubeSceneCount: Int = 0,
    val youtubeCefrLevels: List<String> = emptyList(),
    val isOnline: Boolean = true,
    val progressByClipId: Map<String, PlaybackProgress> = emptyMap(),
    val progressHistory: List<PlaybackProgress> = emptyList(),
    val savedCues: List<SavedCue> = emptyList(),
    val savedLexiconItems: List<SavedLexiconItem> = emptyList(),
    val reviewStatesByKey: Map<String, LexiconReviewState> = emptyMap(),
    val fsrsStates: List<FsrsReviewState> = emptyList(),
    val skillSummaries: Map<LearningSkill, SkillEvidenceSummary> = emptyMap(),
    val shadowingSelfEvalCount: Int = 0,
    val weeklyMeasuredActivity: List<DailyStudyPoint> = emptyList(),
    val fsrsDistribution: FsrsDistributionSummary = FsrsDistributionSummary(0, 0, 0, 0, 0),
    val coverageByClipId: Map<String, ClipCoverageReport> = emptyMap(),
    val activePreClipDeck: PreClipDeck? = null,
    val isLoadingPreClipDeck: Boolean = false,
    val recordingStats: RecordingStorageStats = RecordingStorageStats(0, 0L),
    val packOverview: PackOverviewState = PackOverviewState(),
    val preferences: UserPreferences = UserPreferences(),
) {
    val clips: List<SceneClip>
        get() = (catalogState as? CatalogLoadState.Ready)?.catalog?.clips.orEmpty()

    val primaryClip: SceneClip?
        get() {
            val allClips = clips
            if (allClips.isEmpty()) return null
            val lastWatchedId = progressHistory.firstOrNull()?.clipId
            return allClips.firstOrNull { it.clipId == lastWatchedId } ?: allClips.first()
        }

    val totalReplays: Int
        get() = progressHistory.sumOf { it.replayCount }

    val completedClipCount: Int
        get() = progressHistory.count { it.completed }

    val watchedClipCount: Int
        get() = progressHistory.size

    val savedWordCount: Int
        get() = savedLexiconItems.size

    val selfReportedKnownWordCount: Int
        get() = reviewStatesByKey.values.count { it.selfReportStatus == SelfReportStatus.KNOWN }

    fun dueFsrsCount(nowEpochMs: Long = System.currentTimeMillis()): Int =
        fsrsStates.count { it.nextDueAtEpochMs <= nowEpochMs }

    val totalMeasuredAttempts: Int
        get() = skillSummaries.values.sumOf { it.attemptCount }
}

class MainAppViewModel(
    private val catalogRepository: PilotCatalogRepository,
    private val youtubeCatalogRepository: YouTubeCatalogRepository? = null,
    private val networkStatusProvider: NetworkStatusProvider? = null,
    private val progressRepository: StudyProgressRepository,
    private val savedLexiconRepository: SavedLexiconRepository,
    private val learningEngineRepository: LearningEngineRepository? = null,
    private val contentPackManager: ContentPackManager? = null,
    private val personalCoverageAnalyzer: PersonalCoverageAnalyzer? = null,
    private val shadowingRecordingStore: ShadowingRecordingStore? = null,
    private val progressExportService: ProgressExportService? = null,
    private val preferencesRepository: UserPreferencesRepository,
    private val onIdleWarmup: (suspend () -> Unit)? = null,
) : ViewModel() {

    private val catalogState = MutableStateFlow<CatalogLoadState>(CatalogLoadState.Loading)
    private val youtubeSummaryFlow = MutableStateFlow(0 to emptyList<String>())
    private val _discoverYouTubeState = MutableStateFlow(
        DiscoverYouTubeUiState(shuffleSeed = nextDiscoverShuffleSeed()),
    )
    val discoverYouTubeState: StateFlow<DiscoverYouTubeUiState> = _discoverYouTubeState.asStateFlow()
    private var discoverYouTubeLoadedOnce = false
    private var discoverQueryJob: Job? = null
    private var discoverLoadMoreJob: Job? = null
    private val onlineFlow: StateFlow<Boolean> = networkStatusProvider?.isOnline ?: MutableStateFlow(false)
    private val fsrsStatesFlow = learningEngineRepository?.allFsrsStates ?: MutableStateFlow(emptyList())
    private val allReviewEventsFlow = learningEngineRepository?.allEvents ?: MutableStateFlow(emptyList())
    private val skillSummariesFlow = learningEngineRepository?.skillSummaries ?: MutableStateFlow(emptyMap())
    private val shadowingSelfEvalCountFlow = learningEngineRepository?.shadowingSelfEvalCount ?: MutableStateFlow(0)
    private val packOverviewFlow = MutableStateFlow(PackOverviewState())
    private val a7SliceFlow = MutableStateFlow(A7AnalyticsSlice())
    private val _launchIntroPhase = MutableStateFlow(LaunchIntroPhase.PLAYING)
    val launchIntroPhase: StateFlow<LaunchIntroPhase> = _launchIntroPhase.asStateFlow()
    private val feedCatalogSettledFlow = MutableStateFlow(youtubeCatalogRepository == null)
    private val offlineCoverageRequested = MutableStateFlow(false)
    private var idleWarmupScheduled = false

    /**
     * Narrow 1-field flow for the Pre-Clip Deck modal sheet so [com.example.feature.navigation.SceneLineApp]
     * does NOT need to collect the full 14-source [uiState] at the root Scaffold during launch or Feed playback.
     */
    val activePreClipDeckFlow: StateFlow<PreClipDeck?> = a7SliceFlow
        .map { it.activePreClipDeck }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = null,
        )

    /**
     * Narrow shell chrome flow for [com.example.MainActivity] so Room/stats/network
     * emissions never trigger root Activity recomposition or interrupt animations.
     */
    val appShellChromeState: StateFlow<AppShellChromeState> = combine(
        catalogState.map { it !is CatalogLoadState.Loading }.distinctUntilChanged(),
        feedCatalogSettledFlow,
        preferencesRepository.preferences.map { it.themePreference to it.reducedMotion }.distinctUntilChanged(),
    ) { loaded, feedReady, (theme, reducedMotion) ->
        AppShellChromeState(
            themePreference = theme,
            reducedMotion = reducedMotion,
            catalogLoaded = loaded,
            feedCatalogReady = feedReady,
        )
    }.distinctUntilChanged().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppShellChromeState(feedCatalogReady = youtubeCatalogRepository == null),
    )

    private val progressSummaryFlow = progressRepository.allProgress
        .distinctUntilChanged()
        .map { list -> list to list.associateBy { it.clipId } }
        .flowOn(Dispatchers.Default)

    private val weeklyActivityFlow = allReviewEventsFlow
        .distinctUntilChanged()
        .map { events -> PersonalCoverageAnalyzer.computeWeeklyMeasuredActivity(events, System.currentTimeMillis()) }
        .flowOn(Dispatchers.Default)

    private val fsrsSummaryFlow = fsrsStatesFlow
        .distinctUntilChanged()
        .map { list -> list to PersonalCoverageAnalyzer.computeFsrsDistribution(list, System.currentTimeMillis()) }
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<MainAppUiState> = combine(
        catalogState,
        youtubeSummaryFlow,
        onlineFlow,
        progressSummaryFlow,
        progressRepository.savedCues,
        savedLexiconRepository.savedItems,
        savedLexiconRepository.reviewStates,
        fsrsSummaryFlow,
        weeklyActivityFlow,
        skillSummariesFlow,
        shadowingSelfEvalCountFlow,
        packOverviewFlow,
        a7SliceFlow,
        preferencesRepository.preferences,
    ) { values ->
        val catalog = values[0] as CatalogLoadState
        @Suppress("UNCHECKED_CAST")
        val ytSummary = values[1] as Pair<Int, List<String>>
        val online = values[2] as Boolean
        @Suppress("UNCHECKED_CAST")
        val progressPair = values[3] as Pair<List<PlaybackProgress>, Map<String, PlaybackProgress>>
        @Suppress("UNCHECKED_CAST")
        val savedCues = values[4] as List<SavedCue>
        @Suppress("UNCHECKED_CAST")
        val savedWords = values[5] as List<SavedLexiconItem>
        @Suppress("UNCHECKED_CAST")
        val reviewStates = values[6] as Map<String, LexiconReviewState>
        @Suppress("UNCHECKED_CAST")
        val fsrsPair = values[7] as Pair<List<FsrsReviewState>, FsrsDistributionSummary>
        @Suppress("UNCHECKED_CAST")
        val weeklyActivity = values[8] as List<DailyStudyPoint>
        @Suppress("UNCHECKED_CAST")
        val summaries = values[9] as Map<LearningSkill, SkillEvidenceSummary>
        val shadowingCount = values[10] as Int
        val packOverview = values[11] as PackOverviewState
        val a7Slice = values[12] as A7AnalyticsSlice
        val prefs = values[13] as UserPreferences

        MainAppUiState(
            catalogState = catalog,
            totalYouTubeSceneCount = ytSummary.first,
            youtubeCefrLevels = ytSummary.second,
            isOnline = online,
            progressByClipId = progressPair.second,
            progressHistory = progressPair.first,
            savedCues = savedCues,
            savedLexiconItems = savedWords,
            reviewStatesByKey = reviewStates,
            fsrsStates = fsrsPair.first,
            skillSummaries = summaries,
            shadowingSelfEvalCount = shadowingCount,
            weeklyMeasuredActivity = weeklyActivity,
            fsrsDistribution = fsrsPair.second,
            coverageByClipId = a7Slice.coverageByClipId,
            activePreClipDeck = a7Slice.activePreClipDeck,
            isLoadingPreClipDeck = a7Slice.isLoadingPreClipDeck,
            recordingStats = a7Slice.recordingStats,
            packOverview = packOverview,
            preferences = prefs,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainAppUiState(),
    )

    init {
        StartupWarmup.warmYouTubeDnsAsync(viewModelScope)
        loadCatalog()
        observeCoverageInputs()
        viewModelScope.launch {
            delay(280L)
            refreshRecordingStats()
        }
    }

    fun onLaunchIntroPoisedHold() {
        StartupWarmup.warmWebViewProviderAsync(viewModelScope)
    }

    fun onLaunchIntroDissolving() {
        if (_launchIntroPhase.value == LaunchIntroPhase.PLAYING) {
            _launchIntroPhase.value = LaunchIntroPhase.DISSOLVING
        }
    }

    fun onLaunchIntroCompleted() {
        _launchIntroPhase.value = LaunchIntroPhase.COMPLETED
        scheduleIdleWarmupIfNeeded()
    }

    private fun scheduleIdleWarmupIfNeeded() {
        val warmup = onIdleWarmup ?: return
        if (idleWarmupScheduled) return
        if (android.os.Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) return
        idleWarmupScheduled = true
        viewModelScope.launch(Dispatchers.IO) {
            delay(2_500L)
            runCatching { warmup() }
        }
    }

    /**
     * Enables offline 12-clip personal coverage analysis on demand when the user visits
     * Bugün, Keşfet, or İlerleme — avoiding heavy SQLite/NLP RAM spikes while the opening
     * Sahne Akışı WebView renderer is booting.
     */
    fun ensureOfflineCoverageLoaded() {
        offlineCoverageRequested.value = true
    }

    private fun observeCoverageInputs() {
        val analyzer = personalCoverageAnalyzer ?: return
        viewModelScope.launch {
            _launchIntroPhase.first { it == LaunchIntroPhase.COMPLETED }
            offlineCoverageRequested.first { it }
            combine(
                catalogState,
                savedLexiconRepository.savedItems,
                fsrsStatesFlow,
            ) { catalog, savedItems, fsrsStates ->
                Triple(catalog, savedItems, fsrsStates)
            }.collect { (catalog, savedItems, fsrsStates) ->
                val clips = (catalog as? CatalogLoadState.Ready)?.catalog?.clips.orEmpty()
                if (clips.isEmpty()) return@collect
                val map = withContext(Dispatchers.Default) {
                    val (keys, lemmas) = buildKnownSets(savedItems, fsrsStates)
                    val computed = LinkedHashMap<String, ClipCoverageReport>(clips.size)
                    for (clip in clips) {
                        runCatching {
                            analyzer.analyzeClipCoverage(
                                clip = clip,
                                knownTargetKeys = keys,
                                knownNormalizedLemmas = lemmas,
                            )
                        }.onSuccess { report ->
                            computed[clip.clipId] = report
                        }
                    }
                    computed
                }
                a7SliceFlow.value = a7SliceFlow.value.copy(coverageByClipId = map)
            }
        }
    }

    private fun buildKnownSets(
        savedItems: List<SavedLexiconItem>,
        fsrsStates: List<FsrsReviewState>,
    ): Pair<Set<String>, Set<String>> {
        val keys = HashSet<String>(savedItems.size + fsrsStates.size)
        val lemmas = HashSet<String>(savedItems.size + fsrsStates.size)
        savedItems.forEach { item ->
            keys.add(item.targetKey)
            item.lexiconId?.let { keys.add(it) }
            lemmas.add(TextNormalizer.normalizeEnglish(item.lemma))
        }
        fsrsStates.filter { it.reps > 0 }.forEach { state ->
            keys.add(state.targetKey)
            lemmas.add(TextNormalizer.normalizeEnglish(state.targetLabel))
        }
        return keys to lemmas
    }

    fun openPreClipDeck(clip: SceneClip) {
        val analyzer = personalCoverageAnalyzer ?: return
        viewModelScope.launch {
            a7SliceFlow.value = a7SliceFlow.value.copy(isLoadingPreClipDeck = true)
            val savedItems = savedLexiconRepository.savedItems.first()
            val fsrsStates = fsrsStatesFlow.first()
            val (keys, lemmas) = buildKnownSets(savedItems, fsrsStates)
            val deck = runCatching {
                analyzer.buildPreClipDeck(
                    clip = clip,
                    knownTargetKeys = keys,
                    knownNormalizedLemmas = lemmas,
                )
            }.getOrNull()
            a7SliceFlow.value = a7SliceFlow.value.copy(
                activePreClipDeck = deck,
                isLoadingPreClipDeck = false,
            )
        }
    }

    fun dismissPreClipDeck() {
        a7SliceFlow.value = a7SliceFlow.value.copy(
            activePreClipDeck = null,
            isLoadingPreClipDeck = false,
        )
    }

    fun savePreClipDeckItem(item: PreClipDeckItem) {
        viewModelScope.launch {
            val activeDeck = a7SliceFlow.value.activePreClipDeck
            savedLexiconRepository.saveItem(
                targetKey = item.targetKey,
                lexiconId = item.lexiconId,
                surface = item.termEn,
                lemma = item.termEn,
                tr = item.meaningTr,
                pos = item.pos,
                track = item.track,
                isPhrase = item.isPhrase,
                sourceClipId = activeDeck?.clipId,
                sourceClipTitle = activeDeck?.clipTitle,
                sourceCueId = item.cueId,
                sourceCueStartMs = item.cueStartMs,
                contextSentenceEn = item.cueTextEn,
                contextSentenceTr = item.cueTextTr,
            )
            // Update active deck UI state immediately
            if (activeDeck != null) {
                val updatedItems = activeDeck.items.map {
                    if (it.targetKey == item.targetKey) it.copy(alreadyStudied = true) else it
                }
                a7SliceFlow.value = a7SliceFlow.value.copy(
                    activePreClipDeck = activeDeck.copy(items = updatedItems),
                )
            }
        }
    }

    fun loadCatalog() {
        // Priority 1: Indexed SQLite COUNT/GROUP BY summary settles in < 1ms with O(1) RAM
        if (youtubeCatalogRepository != null) {
            viewModelScope.launch {
                runCatching { youtubeCatalogRepository.getDeckSummary() }
                    .onSuccess { summary ->
                        youtubeSummaryFlow.value = summary.totalCount to summary.orderedCefrLevels
                        _discoverYouTubeState.value = _discoverYouTubeState.value.copy(
                            availableLevels = summary.orderedCefrLevels,
                        )
                    }
                feedCatalogSettledFlow.value = true
            }
        } else {
            feedCatalogSettledFlow.value = true
        }
        viewModelScope.launch {
            catalogState.value = CatalogLoadState.Loading
            runCatching { catalogRepository.getCatalog() }
                .onSuccess { catalog ->
                    catalogState.value = CatalogLoadState.Ready(catalog)
                }
                .onFailure { error ->
                    catalogState.value = CatalogLoadState.Error(
                        error.localizedMessage ?: "Pilot katalog yüklenemedi.",
                    )
                }
        }
        if (contentPackManager != null) {
            viewModelScope.launch {
                delay(280L)
                runCatching { contentPackManager.loadBundledPackManifest() }
                    .onSuccess { manifest ->
                        packOverviewFlow.value = packOverviewFlow.value.copy(
                            bundledManifest = manifest,
                            installedExtraBytes = contentPackManager.calculateInstalledPackBytes(),
                        )
                    }
            }
        }
    }

    fun refreshRecordingStats() {
        val store = shadowingRecordingStore ?: return
        viewModelScope.launch {
            val stats = runCatching { store.getStorageStats() }.getOrDefault(RecordingStorageStats(0, 0L))
            a7SliceFlow.value = a7SliceFlow.value.copy(recordingStats = stats)
        }
    }

    fun deleteAllShadowingRecordings() {
        val store = shadowingRecordingStore ?: return
        viewModelScope.launch {
            runCatching { store.deleteAllRecordings() }
            refreshRecordingStats()
        }
    }

    suspend fun buildProgressExportJson(): String {
        val exporter = progressExportService ?: ProgressExportService()
        val progress = progressRepository.allProgress.first()
        val saved = savedLexiconRepository.savedItems.first()
        val fsrs = fsrsStatesFlow.first()
        val events = allReviewEventsFlow.first()
        return exporter.buildExportJson(
            playbackHistory = progress,
            savedLexiconItems = saved,
            fsrsStates = fsrs,
            reviewEvents = events,
        )
    }

    fun verifyBundledPackIntegrity() {
        val manager = contentPackManager ?: return
        if (packOverviewFlow.value.isAuditing) return
        viewModelScope.launch {
            packOverviewFlow.value = packOverviewFlow.value.copy(isAuditing = true)
            val result = runCatching { manager.verifyBundledPackIntegrity() }.getOrNull()
            packOverviewFlow.value = packOverviewFlow.value.copy(
                lastAudit = result,
                isAuditing = false,
                installedExtraBytes = manager.calculateInstalledPackBytes(),
            )
        }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch { preferencesRepository.setThemePreference(theme) }
    }

    fun setDefaultSpeed(speed: Float) {
        viewModelScope.launch { preferencesRepository.setDefaultSpeed(speed) }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setReducedMotion(enabled) }
    }

    fun setDefaultSubtitleMode(mode: SubtitleMode) {
        viewModelScope.launch { preferencesRepository.setDefaultSubtitleMode(mode) }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setWifiOnlyDownloads(enabled) }
    }

    fun setStorageQuotaMb(quotaMb: Int) {
        viewModelScope.launch { preferencesRepository.setStorageQuotaMb(quotaMb) }
    }

    fun removeSavedCue(cueId: String) {
        viewModelScope.launch { progressRepository.removeSavedCue(cueId) }
    }

    fun removeSavedWord(targetKey: String) {
        viewModelScope.launch { savedLexiconRepository.removeSavedItem(targetKey) }
    }

    fun recordWordReview(targetKey: String, remembered: Boolean) {
        viewModelScope.launch {
            savedLexiconRepository.recordSelfReportReview(targetKey = targetKey, remembered = remembered)
        }
    }

    // --- Paginated Seeded-Random Room FTS4 Discover Feed ---

    fun ensureDiscoverYouTubeLoaded() {
        if (youtubeCatalogRepository == null) return
        if (discoverYouTubeLoadedOnce && _discoverYouTubeState.value.items.isNotEmpty()) return
        discoverYouTubeLoadedOnce = true
        val current = _discoverYouTubeState.value
        queryDiscoverYouTubePageZero(
            query = current.searchQuery,
            level = current.selectedLevel,
            shuffleSeed = current.shuffleSeed,
            debounceMs = 0L,
        )
    }

    fun reshuffleDiscover() {
        val prev = _discoverYouTubeState.value
        val newSeed = nextDiscoverShuffleSeed(exclude = prev.shuffleSeed)
        discoverYouTubeLoadedOnce = true
        _discoverYouTubeState.value = prev.copy(
            shuffleSeed = newSeed,
            isLoadingInitial = youtubeCatalogRepository != null,
            isLoadingMore = false,
        )
        if (youtubeCatalogRepository != null) {
            queryDiscoverYouTubePageZero(
                query = prev.searchQuery,
                level = prev.selectedLevel,
                shuffleSeed = newSeed,
                debounceMs = 0L,
            )
        }
    }

    fun onDiscoverYouTubeFilterChanged(query: String, level: String?) {
        val normalizedLevel = level?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val prev = _discoverYouTubeState.value
        if (prev.searchQuery == query && prev.selectedLevel == normalizedLevel && discoverYouTubeLoadedOnce) {
            return
        }
        discoverYouTubeLoadedOnce = true
        _discoverYouTubeState.value = prev.copy(
            searchQuery = query,
            selectedLevel = normalizedLevel,
            isLoadingInitial = true,
            isLoadingMore = false,
        )
        val debounce = if (query == prev.searchQuery || query.isBlank()) 0L else 120L
        queryDiscoverYouTubePageZero(
            query = query,
            level = normalizedLevel,
            shuffleSeed = prev.shuffleSeed,
            debounceMs = debounce,
        )
    }

    fun loadMoreDiscoverYouTube() {
        val repo = youtubeCatalogRepository ?: return
        val current = _discoverYouTubeState.value
        if (current.isLoadingInitial || current.isLoadingMore || !current.hasMore) return

        val query = current.searchQuery
        val level = current.selectedLevel
        val seed = current.shuffleSeed
        val nextOffset = current.items.size

        discoverLoadMoreJob?.cancel()
        discoverLoadMoreJob = viewModelScope.launch {
            _discoverYouTubeState.value = _discoverYouTubeState.value.copy(isLoadingMore = true)
            val page = runCatching {
                repo.getQueuePage(
                    cefr = level,
                    query = query,
                    limit = YouTubeCatalogRepository.DEFAULT_QUEUE_PAGE_SIZE,
                    offset = nextOffset,
                    shuffleSeed = seed,
                )
            }.getOrNull()

            if (page == null) {
                _discoverYouTubeState.value = _discoverYouTubeState.value.copy(isLoadingMore = false)
                return@launch
            }
            val latest = _discoverYouTubeState.value
            if (latest.searchQuery != query || latest.selectedLevel != level || latest.shuffleSeed != seed) return@launch
            val existing = latest.items.mapTo(HashSet(latest.items.size)) { it.referenceId }
            val merged = ArrayList<CatalogQueueRow>(latest.items.size + page.items.size).apply {
                addAll(latest.items)
                for (row in page.items) {
                    if (existing.add(row.referenceId)) add(row)
                }
            }
            _discoverYouTubeState.value = latest.copy(
                items = merged,
                totalMatchingCount = page.totalMatchingCount,
                isLoadingMore = false,
                hasMore = page.hasMore,
            )
        }
    }

    private fun queryDiscoverYouTubePageZero(
        query: String,
        level: String?,
        shuffleSeed: Long,
        debounceMs: Long,
    ) {
        val repo = youtubeCatalogRepository ?: return
        discoverQueryJob?.cancel()
        discoverLoadMoreJob?.cancel()
        discoverQueryJob = viewModelScope.launch(Dispatchers.Default) {
            if (debounceMs > 0L) delay(debounceMs)
            _discoverYouTubeState.value = _discoverYouTubeState.value.copy(
                isLoadingInitial = true,
                isLoadingMore = false,
            )
            val summary = runCatching { repo.getDeckSummary() }.getOrNull()
            val page = runCatching {
                repo.getQueuePage(
                    cefr = level,
                    query = query,
                    limit = YouTubeCatalogRepository.DEFAULT_QUEUE_PAGE_SIZE,
                    offset = 0,
                    shuffleSeed = shuffleSeed,
                )
            }.getOrNull()
            val latest = _discoverYouTubeState.value
            if (latest.searchQuery != query || latest.selectedLevel != level || latest.shuffleSeed != shuffleSeed) {
                return@launch
            }
            _discoverYouTubeState.value = latest.copy(
                items = page?.items.orEmpty(),
                totalMatchingCount = page?.totalMatchingCount ?: 0,
                availableLevels = summary?.orderedCefrLevels ?: latest.availableLevels,
                isLoadingInitial = false,
                isLoadingMore = false,
                hasMore = page?.hasMore == true,
            )
        }
    }

    private fun nextDiscoverShuffleSeed(exclude: Long = 0L): Long {
        var candidate = kotlin.random.Random.nextLong(1L, Long.MAX_VALUE)
        while (candidate == exclude) {
            candidate = kotlin.random.Random.nextLong(1L, Long.MAX_VALUE)
        }
        return candidate
    }

    companion object {
        fun factory(
            catalogRepository: PilotCatalogRepository,
            youtubeCatalogRepository: YouTubeCatalogRepository? = null,
            networkStatusProvider: NetworkStatusProvider? = null,
            progressRepository: StudyProgressRepository,
            savedLexiconRepository: SavedLexiconRepository,
            learningEngineRepository: LearningEngineRepository? = null,
            contentPackManager: ContentPackManager? = null,
            personalCoverageAnalyzer: PersonalCoverageAnalyzer? = null,
            shadowingRecordingStore: ShadowingRecordingStore? = null,
            progressExportService: ProgressExportService? = null,
            preferencesRepository: UserPreferencesRepository,
            onIdleWarmup: (suspend () -> Unit)? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainAppViewModel(
                    catalogRepository = catalogRepository,
                    youtubeCatalogRepository = youtubeCatalogRepository,
                    networkStatusProvider = networkStatusProvider,
                    progressRepository = progressRepository,
                    savedLexiconRepository = savedLexiconRepository,
                    learningEngineRepository = learningEngineRepository,
                    contentPackManager = contentPackManager,
                    personalCoverageAnalyzer = personalCoverageAnalyzer,
                    shadowingRecordingStore = shadowingRecordingStore,
                    progressExportService = progressExportService,
                    preferencesRepository = preferencesRepository,
                    onIdleWarmup = onIdleWarmup,
                ) as T
            }
        }
    }
}
