package com.example

import android.app.Application
import android.os.Build
import com.example.core.db.LexiconDatabase
import com.example.core.db.SceneCatalogDatabase
import com.example.core.db.SceneDatabase
import com.example.core.network.AndroidNetworkConnectivityMonitor
import com.example.core.network.NetworkStatusProvider
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.ClipLessonRepository
import com.example.data.catalog.ComprehensionCatalogRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.LearningEngineRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.learning.StudyProgressRepository
import com.example.data.lexicon.LexiconRepository
import com.example.core.speech.AndroidDeviceComputeMonitor
import com.example.core.speech.DeviceComputeMonitor
import com.example.data.pack.ContentPackManager
import com.example.data.speech.AsrModelManager
import com.example.data.speech.ShadowingRecordingStore
import com.example.core.network.StartupWarmup
import com.example.core.network.YouTubePosterCache
import com.example.domain.lexicon.WordLookupService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SceneLineContainer(application: Application) {
    val database: SceneDatabase by lazy { SceneDatabase.create(application) }
    val lexiconDatabase: LexiconDatabase by lazy { LexiconDatabase.create(application) }
    val sceneCatalogDatabase: SceneCatalogDatabase by lazy { SceneCatalogDatabase.create(application) }
    val catalogRepository: PilotCatalogRepository by lazy { PilotCatalogRepository(application) }
    val clipLessonRepository: ClipLessonRepository by lazy { ClipLessonRepository(application) }
    val comprehensionCatalogRepository: ComprehensionCatalogRepository by lazy {
        ComprehensionCatalogRepository(application)
    }
    val youtubeCatalogRepository: YouTubeCatalogRepository by lazy {
        YouTubeCatalogRepository(sceneCatalogDatabase)
    }
    val networkStatusProvider: NetworkStatusProvider by lazy {
        AndroidNetworkConnectivityMonitor(application)
    }
    val contentPackManager: ContentPackManager by lazy {
        ContentPackManager(
            context = application,
            networkStatusProvider = networkStatusProvider,
        )
    }
    val deviceComputeMonitor: DeviceComputeMonitor by lazy {
        AndroidDeviceComputeMonitor(application)
    }
    val shadowingRecordingStore: ShadowingRecordingStore by lazy {
        ShadowingRecordingStore(application)
    }
    val asrModelManager: AsrModelManager by lazy {
        AsrModelManager(
            context = application,
            networkStatusProvider = networkStatusProvider,
            computeMonitor = deviceComputeMonitor,
        )
    }
    val progressRepository: StudyProgressRepository by lazy {
        StudyProgressRepository(database.sceneDao())
    }
    val savedLexiconRepository: SavedLexiconRepository by lazy {
        SavedLexiconRepository(database.sceneDao())
    }
    val learningEngineRepository: LearningEngineRepository by lazy {
        LearningEngineRepository(database)
    }
    val lexiconRepository: LexiconRepository by lazy {
        LexiconRepository(lexiconDatabase)
    }
    val wordLookupService: WordLookupService by lazy {
        WordLookupService(lexiconRepository)
    }
    val personalCoverageAnalyzer: com.example.domain.analytics.PersonalCoverageAnalyzer by lazy {
        com.example.domain.analytics.PersonalCoverageAnalyzer(lexiconRepository)
    }
    val progressExportService: com.example.data.learning.ProgressExportService by lazy {
        com.example.data.learning.ProgressExportService()
    }
    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(application)
    }
}

class SceneLineApplication : Application() {
    lateinit var container: SceneLineContainer
        private set

    private val warmupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = SceneLineContainer(this)
        StartupWarmup.warmYouTubeDnsAsync(warmupScope)
        StartupWarmup.warmWebViewProviderAsync(warmupScope, this)
        prewarmInitialCatalogAndPosters()
    }

    private fun prewarmInitialCatalogAndPosters() {
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        warmupScope.launch(Dispatchers.IO) {
            runCatching {
                val ytRepo = container.youtubeCatalogRepository
                val homeShowcase = ytRepo.loadHomeShowcase(shuffleSeed = 0L)
                val comprehensionChallenges = runCatching {
                    container.comprehensionCatalogRepository.loadChallenges()
                }.getOrDefault(emptyList())

                val priorityIds = buildList(16) {
                    homeShowcase.hero?.videoId?.let(::add)
                    homeShowcase.verticalShorts.take(4).forEach { add(it.videoId) }
                    comprehensionChallenges.take(4).forEach { add(it.videoId) }
                    homeShowcase.movies.take(3).forEach { add(it.videoId) }
                    homeShowcase.series.take(2).forEach { add(it.videoId) }
                    homeShowcase.animations.take(2).forEach { add(it.videoId) }
                }.distinct()
                YouTubePosterCache.prefetch(priorityIds, maxCount = 14)

                // Keep Feed summary warm in background without blocking Home posters
                ytRepo.getDeckSummary()
            }
        }
    }
}
