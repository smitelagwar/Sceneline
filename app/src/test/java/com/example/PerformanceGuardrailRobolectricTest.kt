package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.LexiconDatabase
import com.example.core.db.SceneCatalogDatabase
import com.example.core.db.SceneDatabase
import com.example.core.media.SceneMediaSource
import com.example.core.media.YouTubeIFrameHtmlBuilder
import com.example.core.media.YouTubeScenePlayer
import com.example.core.model.SceneCue
import com.example.core.model.TimingSource
import com.example.core.network.NetworkQualityTier
import com.example.core.network.NetworkStatusProvider
import com.example.core.network.YouTubePosterCache
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.lexicon.LexiconRepository
import com.example.domain.lexicon.WordLookupService
import com.example.feature.youtube.CueNavigationPolicy
import com.example.feature.youtube.YouTubeFeedViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Permanent performance guardrails protecting SceneLine against future latency,
 * allocation, SQLite tuning, Compose stability, and scene-switch regressions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerformanceGuardrailRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun readIntPragma(db: SupportSQLiteDatabase, pragma: String): Int =
        db.query("PRAGMA $pragma").use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else -1
        }

    @Test
    fun `all three Room SQLite databases apply turbo PRAGMAs cleanly and serve indexed queries`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            val lexiconDb = LexiconDatabase.create(context)
            val userDb = SceneDatabase.create(context)
            try {
                // Force open via real queries
                val catalogCount = YouTubeCatalogRepository(catalogDb).getDeckSummary().totalCount
                val lexiconCount = lexiconDb.lexiconDao().countEntries()
                val savedCount = userDb.sceneDao().observeSavedCues().first().size

                assertEquals(999, catalogCount)
                assertTrue("Lexicon should contain bundled entries", lexiconCount >= 9_000)
                assertTrue(savedCount >= 0)

                // Verify PRAGMA temp_store = MEMORY (2) applied safely on all three SQLite connections
                assertEquals(
                    "SceneCatalogDatabase must keep temp_store in MEMORY",
                    2,
                    readIntPragma(catalogDb.openHelper.readableDatabase, "temp_store"),
                )
                assertEquals(
                    "LexiconDatabase must keep temp_store in MEMORY",
                    2,
                    readIntPragma(lexiconDb.openHelper.readableDatabase, "temp_store"),
                )
                assertEquals(
                    "SceneDatabase must keep temp_store in MEMORY",
                    2,
                    readIntPragma(userDb.openHelper.writableDatabase, "temp_store"),
                )
            } finally {
                catalogDb.close()
                lexiconDb.close()
                userDb.close()
            }
        }
    }

    @Test
    fun `CueNavigationPolicy orderedByStart is zero-allocation on sorted cues and accurately sorts unsorted cues`() {
        val sortedCues = listOf(
            SceneCue(
                cueId = "c1",
                clipId = "clip_1",
                ordinal = 0,
                startMs = 1_000L,
                endMs = 3_000L,
                textEn = "One",
                textTr = "Bir",
                speaker = null,
                timingSource = TimingSource.MANUAL,
                noteTr = null,
            ),
            SceneCue(
                cueId = "c2",
                clipId = "clip_1",
                ordinal = 1,
                startMs = 3_500L,
                endMs = 6_000L,
                textEn = "Two",
                textTr = "İki",
                speaker = null,
                timingSource = TimingSource.MANUAL,
                noteTr = null,
            ),
            SceneCue(
                cueId = "c3",
                clipId = "clip_1",
                ordinal = 2,
                startMs = 6_500L,
                endMs = 9_000L,
                textEn = "Three",
                textTr = "Üç",
                speaker = null,
                timingSource = TimingSource.MANUAL,
                noteTr = null,
            ),
        )
        // Exact same reference returned -> 0 list copy / 0 GC pressure
        val fastPath = CueNavigationPolicy.orderedByStart(sortedCues)
        assertSame(sortedCues, fastPath)

        val unsorted = listOf(sortedCues[2], sortedCues[0], sortedCues[1])
        val repaired = CueNavigationPolicy.orderedByStart(unsorted)
        assertEquals(listOf("c1", "c2", "c3"), repaired.map { it.cueId })
        assertEquals("Input list must remain unmutated", listOf("c3", "c1", "c2"), unsorted.map { it.cueId })
    }

    @Test
    fun `Compose compiler stability config exists and declares hot-path stable contracts`() {
        val candidates = listOf(
            File("compose_compiler_config.conf"),
            File("app/compose_compiler_config.conf"),
        )
        val configFile = candidates.firstOrNull { it.exists() }
        assertNotNull("app/compose_compiler_config.conf must exist for strong-skipping stability", configFile)
        val content = configFile!!.readText()
        assertTrue(content.contains("com.example.SceneLineContainer"))
        assertTrue(content.contains("androidx.lifecycle.ViewModel"))
        assertTrue(content.contains("com.example.feature.youtube.YouTubeFeedViewModel"))
        assertTrue(content.contains("kotlinx.coroutines.flow.StateFlow"))
        assertTrue(content.contains("com.example.core.media.ScenePlayer"))
        assertTrue(content.contains("androidx.media3.exoplayer.ExoPlayer"))
        assertTrue(content.contains("androidx.navigation.NavDestination"))
        assertTrue(content.contains("com.example.core.model.*"))
    }

    @Test
    fun `YouTubeIFrameHtmlBuilder includes Chromium preload scanner, strict CSS containment, and T-14 chrome hiding`() {
        val html = YouTubeIFrameHtmlBuilder.build(
            videoId = "_cMxraX_5RE",
            startSeconds = 16,
            endSeconds = 26,
            showNativeControls = false,
        )
        assertTrue(html.contains("""<link rel="preload" href="https://www.youtube.com/iframe_api" as="script" crossorigin />"""))
        assertTrue(html.contains("""<link rel="preconnect" href="https://youtubei.googleapis.com" crossorigin />"""))
        assertTrue(html.contains("contain: strict;"))
        assertTrue(!html.contains("will-change: opacity"))
        // Guardrail: T-14 chrome crop & Guardrail #8 pool budget remain strictly intact
        assertTrue(html.contains("top: -220px !important;"))
        assertTrue(html.contains("height: calc(100% + 440px) !important;"))
        assertEquals(3, YouTubeIFrameHtmlBuilder.DEFAULT_MAX_POOL_SLOTS)
        assertEquals(1, YouTubeIFrameHtmlBuilder.DEFAULT_MAX_HOT_STANDBY)
    }

    @Test
    fun `ART Baseline Profile and Startup Profile exist and target cold-start hot classes`() {
        val baselineFile = listOf(
            File("src/main/baseline-prof.txt"),
            File("app/src/main/baseline-prof.txt"),
        ).firstOrNull { it.exists() }
        val startupFile = listOf(
            File("src/main/baselineProfiles/startup-prof.txt"),
            File("app/src/main/baselineProfiles/startup-prof.txt"),
        ).firstOrNull { it.exists() }
        assertNotNull("baseline-prof.txt must exist", baselineFile)
        assertNotNull("baselineProfiles/startup-prof.txt must exist for R8 DEX layout optimization", startupFile)
        val startupContent = startupFile!!.readText()
        assertTrue(startupContent.contains("Lcom/example/SceneLineApplication;"))
        assertTrue(startupContent.contains("Lcom/example/MainActivity;"))
        assertTrue(startupContent.contains("Lcom/example/feature/youtube/YouTubeFeedScreenKt;"))
        assertTrue(startupContent.contains("Lcom/example/core/db/SceneCatalogDatabase;"))
    }

    @Test
    fun `YouTubeFeedViewModel switches consecutive scenes smoothly inside sliding RAM window`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            val lexiconDb = LexiconDatabase.create(context)
            val userDb = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val prefsFile = File(context.cacheDir, "perf_guardrail_${System.nanoTime()}.preferences_pb")
            val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val prefsRepo = UserPreferencesRepository(
                PreferenceDataStoreFactory.create(scope = prefsScope, produceFile = { prefsFile }),
            )
            val onlineNetwork = object : NetworkStatusProvider {
                private val online = MutableStateFlow(true)
                override val isOnline: StateFlow<Boolean> = online.asStateFlow()
                override fun checkNow(): Boolean = true
            }
            val player = YouTubeScenePlayer()
            try {
                val repo = YouTubeCatalogRepository(catalogDb)
                val lookup = WordLookupService(LexiconRepository(lexiconDb))
                val savedRepo = SavedLexiconRepository(userDb.sceneDao())
                val vm = YouTubeFeedViewModel(
                    youtubeCatalogRepository = repo,
                    networkStatusProvider = onlineNetwork,
                    preferencesRepository = prefsRepo,
                    wordLookupService = lookup,
                    savedLexiconRepository = savedRepo,
                    youTubePlayer = player,
                    initialAutoPlayAllowed = false,
                )

                val firstState = withTimeout(5_000L) {
                    vm.uiState.first { !it.isLoading && it.currentScene != null && it.totalSceneCount == 999 }
                }
                val firstId = firstState.currentScene!!.referenceId
                val visited = mutableListOf(firstId)

                repeat(4) {
                    vm.nextScene()
                    val nextId = vm.uiState.value.currentScene!!.referenceId
                    assertNotEquals("Each nextScene() step must advance immediately", visited.last(), nextId)
                    visited.add(nextId)
                }

                // Backtrack one step synchronously from RAM window
                vm.previousScene()
                assertEquals(visited[visited.lastIndex - 1], vm.uiState.value.currentScene!!.referenceId)
            } finally {
                player.release()
                catalogDb.close()
                lexiconDb.close()
                userDb.close()
                prefsFile.delete()
            }
        }
    }

    @Test
    fun `Transcript subtitle cards omit bookmark icon and use tap-to-seek without word-tap interception across all 3 players`() {
        fun locate(relPath: String): File {
            return listOf(File(relPath), File("app/$relPath")).firstOrNull { it.exists() }
                ?: error("Expected source file not found: $relPath")
        }

        val playerScreen = locate("src/main/java/com/example/feature/player/PlayerScreen.kt").readText()
        val feedScreen = locate("src/main/java/com/example/feature/youtube/YouTubeFeedScreen.kt").readText()
        val studyScreen = locate("src/main/java/com/example/feature/youtube/YouTubeStudyScreen.kt").readText()

        // T-25 Red Line: No bookmark ("yer imi ekle") button on stacked subtitle cards
        assertTrue("PlayerScreen transcript cards must not render bookmark buttons", !playerScreen.contains("save_cue_button_"))
        assertTrue("PlayerScreen must not use BookmarkBorder icon", !playerScreen.contains("BookmarkBorder"))
        assertTrue("PlayerScreen must not use Icons.Rounded.Bookmark", !playerScreen.contains("Icons.Rounded.Bookmark"))
        assertTrue("YouTubeFeedScreen must not render bookmark buttons on cue cards", !feedScreen.contains("save_cue_button_"))
        assertTrue("YouTubeStudyScreen must not render bookmark buttons on cue cards", !studyScreen.contains("save_cue_button_"))

        // T-25 Tap-to-Seek: Transcript cue cards must pass onWordTap = null so tapping anywhere jumps to cue.startMs
        assertTrue("OfflineTranscriptList must pass onWordTap = null", playerScreen.contains("onWordTap = null"))
        assertTrue("FeedTranscriptPane must pass onWordTap = null", feedScreen.contains("onWordTap = null"))
        assertTrue("StudyTranscriptList must pass onWordTap = null", studyScreen.contains("onWordTap = null"))
    }

    @Test
    fun `YouTubeScenePlayer DeckBudget adapts across network tiers and ALWAYS forces SAFE 1-0 on constrained devices`() {
        val player = YouTubeScenePlayer()
        try {
            val highBigRam = player.resolveDeckBudgetForTest(NetworkQualityTier.HIGH, constrained = false, highRam = true)
            assertEquals(YouTubeIFrameHtmlBuilder.HIGH_MAX_POOL_SLOTS, highBigRam.maxPoolSlots)
            assertEquals(YouTubeIFrameHtmlBuilder.HIGH_MAX_HOT_STANDBY, highBigRam.maxHotStandby)
            assertEquals(180, highBigRam.initialPreloadDelayMs)
            assertEquals(140, highBigRam.standbyStepDelayMs)

            val highMidRam = player.resolveDeckBudgetForTest(NetworkQualityTier.HIGH, constrained = false, highRam = false)
            assertEquals(YouTubeIFrameHtmlBuilder.BALANCED_MAX_POOL_SLOTS, highMidRam.maxPoolSlots)
            assertEquals(YouTubeIFrameHtmlBuilder.BALANCED_MAX_HOT_STANDBY, highMidRam.maxHotStandby)

            val balanced = player.resolveDeckBudgetForTest(NetworkQualityTier.BALANCED, constrained = false, highRam = true)
            assertEquals(YouTubeIFrameHtmlBuilder.BALANCED_MAX_POOL_SLOTS, balanced.maxPoolSlots)
            assertEquals(YouTubeIFrameHtmlBuilder.BALANCED_MAX_HOT_STANDBY, balanced.maxHotStandby)

            val dataSaver = player.resolveDeckBudgetForTest(NetworkQualityTier.DATA_SAVER, constrained = false, highRam = true)
            assertEquals(YouTubeIFrameHtmlBuilder.DATA_SAVER_MAX_POOL_SLOTS, dataSaver.maxPoolSlots)
            assertEquals(YouTubeIFrameHtmlBuilder.DATA_SAVER_MAX_HOT_STANDBY, dataSaver.maxHotStandby)

            val offline = player.resolveDeckBudgetForTest(NetworkQualityTier.OFFLINE, constrained = false, highRam = true)
            assertEquals(YouTubeIFrameHtmlBuilder.SAFE_MAX_POOL_SLOTS, offline.maxPoolSlots)
            assertEquals(YouTubeIFrameHtmlBuilder.SAFE_MAX_HOT_STANDBY, offline.maxHotStandby)

            // Guardrail #8: Constrained/emulator/low-RAM/post-crash MUST ALWAYS stay SAFE (1 slot / 0 hot) even on HIGH Wi-Fi!
            val constrainedHigh = player.resolveDeckBudgetForTest(NetworkQualityTier.HIGH, constrained = true, highRam = true)
            assertEquals(YouTubeIFrameHtmlBuilder.SAFE_MAX_POOL_SLOTS, constrainedHigh.maxPoolSlots)
            assertEquals(YouTubeIFrameHtmlBuilder.SAFE_MAX_HOT_STANDBY, constrainedHigh.maxHotStandby)
        } finally {
            player.release()
        }
    }

    @Test
    fun `Flicks player permanently keeps WebView on Layer 0 outside pagers, commits on currentPage, and debounces spinner`() {
        fun locate(relPath: String): File {
            return listOf(File(relPath), File("app/$relPath")).firstOrNull { it.exists() }
                ?: error("Expected source file not found: $relPath")
        }

        val flicksScreen = locate("src/main/java/com/example/feature/patterns/ContextChainPlayerScreen.kt").readText()
        val flicksChrome = locate("src/main/java/com/example/feature/patterns/ContextChainStoryChrome.kt").readText()

        // Guardrail #14A: persistentWebView(webViewEpoch) MUST be mounted on Layer 0 BEFORE key(streamRevision) & VerticalPager
        val webViewCallIdx = flicksScreen.indexOf("persistentWebView(webViewEpoch)")
        val streamRevisionKeyIdx = flicksScreen.indexOf("key(uiState.streamRevision)")
        val verticalPagerIdx = flicksScreen.indexOf("VerticalPager(")
        val horizontalPagerIdx = flicksScreen.indexOf("HorizontalPager(")
        assertTrue("persistentWebView(webViewEpoch) must exist in ContextChainPlayerScreen", webViewCallIdx > 0)
        assertTrue(
            "Flicks WebView MUST sit on Layer 0 BEFORE key(uiState.streamRevision) so mode toggles never detach Chromium",
            webViewCallIdx < streamRevisionKeyIdx,
        )
        assertTrue(
            "Flicks WebView MUST sit on Layer 0 OUTSIDE VerticalPager/HorizontalPager so swipes NEVER detach/pause Chromium",
            webViewCallIdx < verticalPagerIdx && webViewCallIdx < horizontalPagerIdx,
        )
        assertEquals(
            "Flicks must mount persistentWebView(webViewEpoch) exactly ONCE (Layer 0 only)",
            webViewCallIdx,
            flicksScreen.lastIndexOf("persistentWebView(webViewEpoch)"),
        )

        // Guardrail #14B: Pagers MUST commit immediately on currentPage (NEVER stall 300ms for settledPage)
        assertTrue("VerticalPager must commit on currentPage", flicksScreen.contains("snapshotFlow { verticalPagerState.currentPage }"))
        assertTrue("HorizontalPager must commit on currentPage", flicksScreen.contains("horizontalPagerState.currentPage"))
        assertTrue("Flicks must NOT stall swipe commits on verticalPagerState.settledPage", !flicksScreen.contains("verticalPagerState.settledPage"))
        assertTrue("Flicks must NOT stall swipe commits on horizontalPagerState.settledPage", !flicksScreen.contains("horizontalPagerState.settledPage"))

        // Guardrail #14C: Loading spinner MUST be debounced >= 400ms & poster curtain MUST snap instantly on drag/pause
        assertTrue("Loading spinner must be debounced by 450ms", flicksScreen.contains("LOADING_SPINNER_DEBOUNCE_MS = 450L"))
        assertTrue("ReelPosterCurtain must snap instantly with EnterTransition.None", flicksChrome.contains("enter = EnterTransition.None"))
    }

    @Test
    fun `T-44 motion and speed guardrails lock zero-recomposition progress bar, cold-start Home profile, and WebView-safe nav`() {
        fun locate(relPath: String): File {
            return listOf(File(relPath), File("app/$relPath")).firstOrNull { it.exists() }
                ?: error("Expected source file not found: $relPath")
        }

        val flicksChrome = locate("src/main/java/com/example/feature/patterns/ContextChainStoryChrome.kt").readText()
        val navScreen = locate("src/main/java/com/example/feature/navigation/SceneNavigation.kt").readText()
        val startupProfile = locate("src/main/baselineProfiles/startup-prof.txt").readText()
        val compilerConfig = locate("compose_compiler_config.conf").readText()

        // Zero 10 Hz recomposition leak in Flicks StorySegmentedProgressBar
        assertTrue(
            "StorySegmentedProgressBar must NOT collect 10Hz flow via collectAsStateWithLifecycle()",
            !flicksChrome.contains("collectAsStateWithLifecycle()"),
        )
        assertTrue(
            "StorySegmentedProgressBar must drive smooth draw-phase interpolation",
            flicksChrome.contains("val smoothFraction = remember"),
        )

        // WebView-hosting routes must stay pure crossfade (never scaled or translated horizontally)
        assertTrue("SceneNavigation must guard WebView routes with hostsLiveWebView()", navScreen.contains("hostsLiveWebView()"))

        // Cold-start ART startup profile + Compose compiler stability must cover Home, Flicks & Sahne Testi
        assertTrue(startupProfile.contains("Lcom/example/feature/home/HomeScreenKt;"))
        assertTrue(startupProfile.contains("Lcom/example/feature/home/HomeViewModel;"))
        assertTrue(startupProfile.contains("Lcom/example/feature/comprehension/ComprehensionScreenKt;"))
        assertTrue(startupProfile.contains("Lcom/example/feature/patterns/ContextChainPlayerScreenKt;"))
        assertTrue(compilerConfig.contains("com.example.feature.home.HomeViewModel"))
        assertTrue(compilerConfig.contains("com.example.feature.patterns.ContextChainViewModel"))
        assertTrue(compilerConfig.contains("com.example.feature.comprehension.ComprehensionViewModel"))

        // Expanded RAM poster cache capacity
        assertTrue(YouTubePosterCache.MAX_CACHED_POSTERS >= 72)
    }

    @Test
    fun `T-46 YouTubeScenePlayer preserves warm deck on single-video errors and keeps muted state across prepare`() {
        val player = YouTubeScenePlayer()
        try {
            player.onBridgeReady()
            assertTrue("Deck should be warm after onBridgeReady()", player.isDeckWarmForTest())

            // Single-video IFrame error (150 / 5) must NOT invalidate the warm deck
            player.onBridgeError(150)
            assertTrue(
                "Single-video Error 150 must keep warm deck alive for instant in-place Retry/Next",
                player.isDeckWarmForTest(),
            )
            player.onBridgeError(5)
            assertTrue(
                "Single-video Error 5 must keep warm deck alive",
                player.isDeckWarmForTest(),
            )

            // Mute state must survive scene switches via prepare()
            player.setMuted(true)
            player.prepare(
                source = SceneMediaSource.YouTubeReference(
                    clipId = "clip_warm_mute",
                    videoId = "_cMxraX_5RE",
                    startSeconds = 12,
                    endSeconds = 24,
                    hasLicensedTranscript = true,
                ),
                initialSpeed = 1.0f,
                autoPlay = false,
            )
            assertTrue("PlayerState.isMuted must remain true across prepare()", player.state.value.isMuted)

            // API load failure DOES invalidate the deck so next prepare cleanly reloads HTML
            player.onBridgeApiLoadError("timeout")
            assertTrue("API load failure must invalidate deck", !player.isDeckWarmForTest())

            val mutedHtml = YouTubeIFrameHtmlBuilder.build(
                videoId = "_cMxraX_5RE",
                startSeconds = 12,
                endSeconds = 24,
                initialMuted = true,
            )
            assertTrue(mutedHtml.contains("var globalMuted = true;"))
            assertTrue(mutedHtml.contains("mute: 1,"))
            assertTrue(mutedHtml.contains("slot.errored = true;"))
        } finally {
            player.release()
        }
    }
}
