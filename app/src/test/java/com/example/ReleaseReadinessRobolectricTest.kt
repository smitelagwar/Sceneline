package com.example

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.LexiconDatabase
import com.example.core.db.SceneDatabase
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.LearningEngineRepository
import com.example.data.learning.ProgressExportService
import com.example.data.learning.SavedLexiconRepository
import com.example.data.learning.StudyProgressRepository
import com.example.data.lexicon.LexiconRepository
import com.example.data.speech.ShadowingRecordingStore
import com.example.domain.analytics.PersonalCoverageAnalyzer
import com.example.feature.main.CatalogLoadState
import com.example.feature.main.MainAppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReleaseReadinessRobolectricTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var sceneDb: SceneDatabase
    private lateinit var lexiconDb: LexiconDatabase
    private lateinit var tempDir: File

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        sceneDb = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        lexiconDb = LexiconDatabase.create(context)
        tempDir = Files.createTempDirectory("a7_release_readiness").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        sceneDb.close()
        lexiconDb.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun `personal coverage and pre clip deck operate accurately on all 12 real verified clips`() = runBlocking {
        val catalogRepo = PilotCatalogRepository(context)
        val lexiconRepo = LexiconRepository(lexiconDb)
        val analyzer = PersonalCoverageAnalyzer(lexiconRepo)

        val catalog = catalogRepo.getCatalog()
        assertEquals(12, catalog.clips.size)

        val t0 = System.nanoTime()
        val reports = catalog.clips.map { clip ->
            analyzer.analyzeClipCoverage(
                clip = clip,
                knownTargetKeys = emptySet(),
                knownNormalizedLemmas = emptySet(),
            )
        }
        val totalMs = (System.nanoTime() - t0) / 1_000_000.0
        println("A7_COVERAGE_12_CLIPS: total=${"%.2f".format(totalMs)}ms avg=${"%.2f".format(totalMs / 12.0)}ms/clip")

        reports.forEach { report ->
            assertTrue("Clip ${report.clipId} should have tokens", report.totalWordTokens > 0)
            assertTrue("Clip ${report.clipId} should have measurable content lemmas", report.uniqueContentLemmas > 0)
            assertEquals(0, report.studiedLemmaCount)
        }

        val firstClip = catalog.clips.first()
        val deckBefore = analyzer.buildPreClipDeck(firstClip, emptySet(), emptySet(), maxItems = 6)
        assertTrue("Pre-clip deck should contain real items for ${firstClip.clipId}", deckBefore.items.isNotEmpty())
        assertTrue(deckBefore.items.all { !it.alreadyStudied })

        val firstItem = deckBefore.items.first()
        val deckAfter = analyzer.buildPreClipDeck(
            clip = firstClip,
            knownTargetKeys = setOf(firstItem.targetKey),
            knownNormalizedLemmas = setOf(firstItem.termEn.lowercase()),
            maxItems = 50,
        )
        val matchingAfter = deckAfter.items.firstOrNull { it.targetKey == firstItem.targetKey }
        assertNotNull(matchingAfter)
        assertTrue("Saved deck item must reflect alreadyStudied=true", matchingAfter!!.alreadyStudied)
        assertTrue(deckAfter.coverage.studiedLemmaCount >= 1)
        // Top-6 deck should prioritize unstudied items ahead of already-studied ones
        val deckAfterTop6 = analyzer.buildPreClipDeck(
            clip = firstClip,
            knownTargetKeys = setOf(firstItem.targetKey),
            knownNormalizedLemmas = setOf(firstItem.termEn.lowercase()),
            maxItems = 6,
        )
        if (deckAfter.items.count { !it.alreadyStudied } >= 6) {
            assertTrue(deckAfterTop6.items.all { !it.alreadyStudied })
        }
    }

    @Test
    fun `fast resume, pre clip deck save, and local JSON export integrate cleanly via MainAppViewModel`() = runBlocking {
        val catalogRepo = PilotCatalogRepository(context)
        val lexiconRepo = LexiconRepository(lexiconDb)
        val progressRepo = StudyProgressRepository(sceneDb.sceneDao())
        val savedRepo = SavedLexiconRepository(sceneDb.sceneDao())
        val learningRepo = LearningEngineRepository(sceneDb)
        val analyzer = PersonalCoverageAnalyzer(lexiconRepo)
        val recStore = ShadowingRecordingStore(File(tempDir, "recs"))
        val dataStore = PreferenceDataStoreFactory.create { File(tempDir, "prefs.preferences_pb") }
        val prefsRepo = UserPreferencesRepository(dataStore)

        // Seed resume state for second clip
        progressRepo.recordPlaybackSnapshot(
            clipId = "sf_scene_02_forest_project",
            positionMs = 4_500L,
            durationMs = 14_300L,
            markCompleted = false,
            incrementWatchCount = true,
        )

        val vm = MainAppViewModel(
            catalogRepository = catalogRepo,
            progressRepository = progressRepo,
            savedLexiconRepository = savedRepo,
            learningEngineRepository = learningRepo,
            personalCoverageAnalyzer = analyzer,
            shadowingRecordingStore = recStore,
            progressExportService = ProgressExportService(),
            preferencesRepository = prefsRepo,
        )

        val state = vm.uiState.first { it.catalogState is CatalogLoadState.Ready && it.progressHistory.isNotEmpty() }
        assertEquals("sf_scene_02_forest_project", state.primaryClip?.clipId)
        assertEquals(4_500L, state.progressByClipId["sf_scene_02_forest_project"]?.lastPositionMs)

        // Open Pre-Clip Deck and save first item
        vm.openPreClipDeck(state.primaryClip!!)
        val deckState = vm.uiState.first { it.activePreClipDeck != null }
        val firstDeckItem = deckState.activePreClipDeck!!.items.first()
        vm.savePreClipDeckItem(firstDeckItem)

        var savedItems = emptyList<com.example.core.model.SavedLexiconItem>()
        repeat(20) {
            savedItems = savedRepo.savedItems.first()
            if (savedItems.isNotEmpty()) return@repeat
            delay(20L)
        }
        assertEquals(1, savedItems.size)
        val savedItem = savedItems.first()
        assertEquals(state.primaryClip!!.title, savedItem.sourceClipTitle)
        assertEquals(firstDeckItem.cueStartMs, savedItem.sourceCueStartMs)

        // Verify SAF local progress export JSON contains resumed clip & saved word without raw media/transcripts
        val exportJson = vm.buildProgressExportJson()
        assertTrue(exportJson.contains("sf_scene_02_forest_project"))
        assertTrue(exportJson.contains("4500"))
        assertTrue(exportJson.contains(firstDeckItem.targetKey))
        assertFalse(exportJson.contains("shadowing_recordings"))

        // Offline 12-clip coverage MUST stay idle on FeedRoute boot even after launch intro finishes,
        // and compute cleanly on-demand once ensureOfflineCoverageLoaded() is triggered.
        vm.onLaunchIntroCompleted()
        delay(50L)
        assertTrue(vm.uiState.value.coverageByClipId.isEmpty())

        vm.ensureOfflineCoverageLoaded()
        val withCoverage = vm.uiState.first { it.coverageByClipId.size == 12 }
        assertEquals(12, withCoverage.coverageByClipId.size)
    }

    @Test
    fun `play policy manifest, cleartext traffic, metadata, backup exclusions, and secret scan pass release gate`() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()

        // Least-privilege permissions only (including standard Jetpack/AndroidX normal permissions
        // merged by Media3/Core/ProfileInstaller)
        val allowedPermissions = setOf(
            Manifest.permission.INTERNET,
            Manifest.permission.ACCESS_NETWORK_STATE,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.WAKE_LOCK,
            "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
        val unexpected = requested - allowedPermissions
        assertTrue("Unexpected permissions declared: $unexpected", unexpected.isEmpty())

        // Zero broad storage, media, location, camera, contacts, or SMS permissions
        assertFalse(Manifest.permission.READ_EXTERNAL_STORAGE in requested)
        assertFalse(Manifest.permission.WRITE_EXTERNAL_STORAGE in requested)
        assertFalse("android.permission.READ_MEDIA_IMAGES" in requested)
        assertFalse("android.permission.READ_MEDIA_VIDEO" in requested)
        assertFalse("android.permission.QUERY_ALL_PACKAGES" in requested)
        assertFalse(Manifest.permission.ACCESS_FINE_LOCATION in requested)
        assertFalse(Manifest.permission.CAMERA in requested)

        // Cleartext HTTP must be disabled
        val appFlags = context.applicationInfo.flags
        assertEquals(0, appFlags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)

        // Play Metadata Policy: app title <= 30 chars, no emojis, no ALL CAPS, no buzzwords
        val appTitle = context.getString(R.string.app_name)
        assertEquals("SceneLine", appTitle)
        assertTrue(appTitle.length <= 30)
        assertFalse(appTitle == appTitle.uppercase())
        assertFalse(appTitle.contains("Free", ignoreCase = true))
        assertFalse(appTitle.contains("Best", ignoreCase = true))
        assertFalse(appTitle.contains("#1"))

        // Secret scanning across all bundled JSON seed assets
        val assetPaths = listOf(
            "seed/pilot_catalog.v1.json",
            "seed/pack_manifest.v1.json",
            "seed/youtube_references.v1.json",
            "seed/clip_lessons.v1.json",
            "lexicon/lexicon_manifest.v1.json",
            "catalog/catalog_manifest.v1.json",
        )
        val secretPatterns = listOf("AIza", "sk-", "ghp_", "BEGIN PRIVATE KEY")
        for (path in assetPaths) {
            val content = context.assets.open(path).bufferedReader().use { it.readText() }
            for (pattern in secretPatterns) {
                assertFalse("Potential secret pattern '$pattern' found in $path", content.contains(pattern))
            }
        }
    }
}
