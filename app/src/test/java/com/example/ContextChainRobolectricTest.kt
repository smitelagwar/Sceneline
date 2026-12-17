package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.LexiconDatabase
import com.example.core.db.SceneCatalogDatabase
import com.example.core.db.SceneDatabase
import com.example.core.media.PlaybackPhase
import com.example.core.media.YouTubeScenePlayer
import com.example.core.network.NetworkQualityTier
import com.example.core.network.NetworkStatusProvider
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.lexicon.LexiconRepository
import com.example.domain.lexicon.PhraseChunkAnalyzer
import com.example.domain.lexicon.WordLookupService
import com.example.feature.patterns.ContextChainCatalog
import com.example.feature.patterns.ContextChainMatcher
import com.example.feature.patterns.ContextChainViewModel
import com.example.feature.patterns.ReelOrderMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

/**
 * Verifies the 2D Instagram Story × Instagram Reels Flicks engine against `sceneline_catalog.v9.db`:
 * - Strict per-source-family diversity (max 1 clip per movie/cartoon/creator inside every 5-clip Story deck)
 * - 2D deck matrix: 25 vertical Pattern Reels × 5 horizontal Story clips per pattern
 * - Horizontal Story navigation (`stepNextStoryClip`, `stepPreviousStoryClip`, `jumpToStorySegment`)
 *   including automatic vertical handoff at clip `5/5` -> next Pattern `1/5`
 * - Vertical Reels navigation (`onUserSettledPattern`, `skipToNextPattern`) remembering each pattern's Story clip
 * - 2D Priority Preloading simultaneously warming BOTH Story+1 `(P, C+1)` and Reel+1 `(P+1, 0)`
 * - Sequential ↔ Shuffled mode, custom search focus, and zero-recomposition 10 Hz playback ticks
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContextChainRobolectricTest {

    private lateinit var testDispatcher: kotlinx.coroutines.test.TestDispatcher
    private lateinit var context: Context
    private lateinit var sceneDb: SceneDatabase
    private lateinit var lexiconDb: LexiconDatabase
    private lateinit var lookupService: WordLookupService
    private lateinit var savedLexiconRepository: SavedLexiconRepository

    @Before
    fun setUp() {
        testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        sceneDb = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        lexiconDb = LexiconDatabase.create(context)
        lookupService = WordLookupService(LexiconRepository(lexiconDb))
        savedLexiconRepository = SavedLexiconRepository(sceneDb.sceneDao())
    }

    @After
    fun tearDown() {
        sceneDb.close()
        lexiconDb.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `ContextChainMatcher enforces whole-word boundaries, source family grouping, and cue anchoring`() {
        assertTrue(ContextChainMatcher.containsWholePhrase("Yes, yes of course!", "of course"))
        assertTrue(ContextChainMatcher.containsWholePhrase("I’m kind of in the middle here.", "kind of"))
        assertFalse(ContextChainMatcher.containsWholePhrase("Fresh water flows fast.", "at"))
        assertFalse(ContextChainMatcher.containsWholePhrase("He is actually a baker.", "act"))

        assertEquals("ted_ed", ContextChainMatcher.sourceFamilyOf("TED-Ed", "abc12345678"))
        assertEquals("nina_paley", ContextChainMatcher.sourceFamilyOf("Nina Paley (QuestionCopyright.org)", "def12345678"))
        assertEquals("fidias", ContextChainMatcher.sourceFamilyOf("Fidias", "ghi12345678"))
        assertNotEquals(
            ContextChainMatcher.sourceFamilyOf("Blender Studio", "_cMxraX_5RE"),
            ContextChainMatcher.sourceFamilyOf("Blender Studio", "R6MlUcmOul8"),
        )
        assertNotEquals(
            ContextChainMatcher.sourceFamilyOf("Classic Cinema: The Chase", "tXVMQ_gBVd4"),
            ContextChainMatcher.sourceFamilyOf("Classic Cinema: McLintock!", "hFdzvPToq1M"),
        )
        assertEquals(
            ContextChainMatcher.sourceFamilyOf("Classic Cinema: The Chase", "tXVMQ_gBVd4"),
            ContextChainMatcher.sourceFamilyOf("Cult Cinema Classics", "tXVMQ_gBVd4"),
        )
        assertEquals("blockbuster_movie_lotr", ContextChainMatcher.sourceFamilyOf("The Lord of the Rings", "lotr1234567"))
        assertEquals("blockbuster_movie_harry_potter", ContextChainMatcher.sourceFamilyOf("Harry Potter", "hp123456789"))
        assertEquals("blockbuster_series_got", ContextChainMatcher.sourceFamilyOf("Game of Thrones", "got12345678"))
        assertEquals("blockbuster_series_modern_family", ContextChainMatcher.sourceFamilyOf("Modern Family", "mf123456789"))
        assertEquals("blockbuster_anim_avatar", ContextChainMatcher.sourceFamilyOf("Avatar: The Last Airbender", "atla1234567"))
        assertEquals("blockbuster_anim_httyd", ContextChainMatcher.sourceFamilyOf("How to Train Your Dragon", "httyd123456"))
        assertEquals("blockbuster_movie_godfather", ContextChainMatcher.sourceFamilyOf("The Godfather", "gf123456789"))
        assertEquals(
            ContextChainMatcher.sourceFamilyOf("Shrek", "shrek111111"),
            ContextChainMatcher.sourceFamilyOf("Shrek 2", "shrek222222"),
        )
        assertNotEquals(
            ContextChainMatcher.sourceFamilyOf("The Lord of the Rings", "lotr1234567"),
            ContextChainMatcher.sourceFamilyOf("Harry Potter", "hp123456789"),
        )

        val tokens = PhraseChunkAnalyzer.tokenize("Well, of course you know that.")
        val highlighted = ContextChainMatcher.findHighlightedWordIndices(tokens, "of course")
        assertEquals(setOf(1, 2), highlighted)

        assertEquals(10, ContextChainMatcher.computeCueAnchorStartSeconds(11_500L, 10, 22))
        assertEquals(16, ContextChainMatcher.computeCueAnchorStartSeconds(17_200L, 10, 22))
    }

    @Test
    fun `all 50 curated patterns strictly span 5 completely distinct source families with zero same-source repeats`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            try {
                val repo = YouTubeCatalogRepository(catalogDb)
                assertEquals(50, ContextChainCatalog.featuredPatterns.size)
                for (spec in ContextChainCatalog.featuredPatterns) {
                    val chain = repo.resolveContextChain(
                        rawPhrase = spec.phraseEn,
                        meaningTr = spec.meaningTr,
                        maxItems = ContextChainCatalog.BURST_SIZE,
                        strictSinglePerSource = true,
                    )
                    assertNotNull("Expected resolved Story deck for '${spec.phraseEn}'", chain)
                    val resolved = chain!!
                    assertEquals(
                        "Pattern '${spec.phraseEn}' must resolve to exact 5 clips from 5 distinct sources",
                        ContextChainCatalog.BURST_SIZE,
                        resolved.items.size,
                    )
                    assertEquals(
                        "ZERO duplicate source families allowed inside '${spec.phraseEn}' Story deck",
                        ContextChainCatalog.BURST_SIZE,
                        resolved.distinctSourceCount,
                    )
                    assertEquals(
                        "ZERO duplicate videos allowed inside '${spec.phraseEn}' Story deck",
                        ContextChainCatalog.BURST_SIZE,
                        resolved.distinctVideoCount,
                    )
                    val families = resolved.items.map { it.sourceFamily }
                    assertEquals(
                        "Every clip in '${spec.phraseEn}' must come from a unique source family (got $families)",
                        families.size,
                        families.toSet().size,
                    )
                    for (item in resolved.items) {
                        assertTrue(item.matchedCue.textEn.isNotBlank())
                        assertTrue(item.matchedCue.textTr.isNotBlank())
                        assertTrue(ContextChainMatcher.containsWholePhrase(item.matchedCue.textEn, spec.phraseEn))
                        assertTrue(item.targetStartSeconds in item.clip.startSeconds..item.clip.endSeconds)
                    }
                    assertTrue(repo.isContextChainCached(spec.phraseEn))
                }

                // Dictionary count helper accurately excludes current scene (0 dead-end buttons)
                val actuallyChain = repo.resolveContextChain("actually", maxItems = 5, strictSinglePerSource = true)!!
                val totalCount = repo.countContextChainScenes("actually", excludeReferenceId = null)
                val otherCount = repo.countContextChainScenes(
                    "actually",
                    excludeReferenceId = actuallyChain.items.first().clip.referenceId,
                )
                assertEquals(totalCount - 1, otherCount)
                assertEquals(0, repo.countContextChainScenes("xyznotaword999"))
            } finally {
                catalogDb.close()
            }
        }
    }

    @Test
    fun `ContextChainViewModel delivers 2D Story x Reels navigation, remembered Story positions, 2D preloading, and 0-recomposition 10Hz ticks`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            val prefsFile = File(context.cacheDir, "context_chain_story_reels_${System.nanoTime()}.preferences_pb")
            val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = prefsScope) { prefsFile }
            val prefsRepo = UserPreferencesRepository(dataStore)
            val network = object : NetworkStatusProvider {
                private val online = MutableStateFlow(true)
                override val isOnline: StateFlow<Boolean> = online.asStateFlow()
                override fun checkNow(): Boolean = true
            }
            val player = YouTubeScenePlayer()
            val repo = YouTubeCatalogRepository(catalogDb)
            val vm = ContextChainViewModel(
                youtubeCatalogRepository = repo,
                networkStatusProvider = network,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
                shuffleRandom = Random(42),
            )
            try {
                // 1) Loads 50 Pattern Story Decks x 5 distinct-source clips each
                vm.ensureReelsLoaded(autoPlay = true)
                val loaded = withTimeout(5_000L) {
                    vm.chromeUiState.first { !it.isLoadingStream && it.patternDecks.isNotEmpty() }
                }
                assertEquals(50, loaded.patternDecks.size)
                assertTrue(loaded.patternDecks.all { it.clips.size == 5 })
                assertEquals("actually", loaded.currentDeck!!.patternKey)
                assertEquals(0, loaded.activePatternIndex)
                assertEquals(0, loaded.activeClipIndex)

                // 2) 2D Priority Preloading at (Pattern 0, Clip 0) simultaneously preloads:
                //    #1 (0,1) Story+1, #2 (1,0) Reel+1 Story 1, #3 (0,2) Story+2, #4 (1,1) Reel+1 Story 2!
                val preloadAtStart = vm.lastPreloadWindowForTest()
                assertTrue(preloadAtStart.size >= 4)
                assertEquals(
                    "First 2D preload priority must be horizontal Story+1 (Pattern 0, Clip 1)",
                    loaded.patternDecks[0].clips[1].clip.videoId,
                    preloadAtStart[0].videoId,
                )
                assertEquals(
                    "Second 2D preload priority must be vertical Reel+1 Story 1 (Pattern 1, Clip 0)",
                    loaded.patternDecks[1].clips[0].clip.videoId,
                    preloadAtStart[1].videoId,
                )
                assertEquals(
                    "Third 2D preload priority must be horizontal Story+2 (Pattern 0, Clip 2)",
                    loaded.patternDecks[0].clips[2].clip.videoId,
                    preloadAtStart[2].videoId,
                )
                assertEquals(
                    "Fourth 2D preload priority must be next pattern's Story 2 (Pattern 1, Clip 1) for instant swipe-down -> swipe-right",
                    loaded.patternDecks[1].clips[1].clip.videoId,
                    preloadAtStart[3].videoId,
                )

                // 3) Horizontal Story edge taps & segment bar jump inside Pattern 0 ("actually")
                vm.stepNextStoryClip(autoPlay = true)
                val story2 = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.activePatternIndex == 0 && it.activeClipIndex == 1 }
                }
                assertEquals("actually", story2.currentDeck!!.patternKey)

                vm.jumpToStorySegment(4, autoPlay = true)
                val story5 = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.activePatternIndex == 0 && it.activeClipIndex == 4 }
                }
                assertEquals(4, story5.activeClipIndex)

                // 4) Stepping past Story 5/5 seamlessly hands off vertically to Pattern 1 ("of course"), Clip 0!
                vm.stepNextStoryClip(autoPlay = true)
                val wrappedToPattern1 = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.activePatternIndex == 1 && it.activeClipIndex == 0 }
                }
                assertEquals("of course", wrappedToPattern1.currentDeck!!.patternKey)

                // 5) Vertical Reels swipe remembers each pattern's last Story clip index
                vm.onUserSettledClip(patternIndex = 1, clipIndex = 2, autoPlay = true)
                withTimeout(5_000L) {
                    vm.chromeUiState.first { it.activePatternIndex == 1 && it.activeClipIndex == 2 }
                }
                vm.onUserSettledPattern(patternIndex = 0, autoPlay = true)
                val backToPattern0 = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.activePatternIndex == 0 }
                }
                assertEquals(
                    "Returning vertically to Pattern 0 must remember its last Story clip (4)",
                    4,
                    backToPattern0.activeClipIndex,
                )
                vm.onUserSettledPattern(patternIndex = 1, autoPlay = true)
                val backToPattern1 = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.activePatternIndex == 1 }
                }
                assertEquals(
                    "Returning vertically to Pattern 1 must remember its last Story clip (2)",
                    2,
                    backToPattern1.activeClipIndex,
                )

                // 6) Previous Story edge tap inside clip 2 -> clip 1
                vm.stepPreviousStoryClip(autoPlay = true)
                val steppedBack = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.activePatternIndex == 1 && it.activeClipIndex == 1 }
                }
                assertEquals(1, steppedBack.activeClipIndex)

                // 7) skipToNextPattern jumps cleanly vertically to Pattern 2, Clip 0
                vm.skipToNextPattern(autoPlay = true)
                val pattern2 = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.activePatternIndex == 2 && it.activeClipIndex == 0 }
                }
                assertEquals(loaded.patternDecks[2].patternKey, pattern2.currentDeck!!.patternKey)

                // 8) toggleOrderMode switches SEQUENTIAL -> SHUFFLED with all 50 decks intact
                val sequentialKeys = loaded.patternDecks.map { it.patternKey }
                vm.toggleOrderMode(autoPlay = true)
                val shuffled = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.orderMode == ReelOrderMode.SHUFFLED }
                }
                val shuffledKeys = shuffled.patternDecks.map { it.patternKey }
                assertEquals(50, shuffled.patternDecks.size)
                assertNotEquals(sequentialKeys, shuffledKeys)
                assertEquals(sequentialKeys.toSet(), shuffledKeys.toSet())

                // 9) Custom search word enters focused horizontal Story deck and exits cleanly back to 50-pattern Reels
                vm.openPhraseChain("world", autoPlay = true)
                val customFocus = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.isCustomFocusStream && it.currentDeck?.patternKey == "world" }
                }
                assertEquals(1, customFocus.patternDecks.size)
                assertTrue(customFocus.currentDeck!!.clips.size >= 3)
                vm.exitCustomFocusStream(autoPlay = true)
                val backToMain = withTimeout(5_000L) {
                    vm.chromeUiState.first { !it.isCustomFocusStream && it.patternDecks.size == 50 }
                }
                assertEquals(50, backToMain.patternDecks.size)

                // 10) 10 Hz playback ticks inside the same cue emit ZERO redundant chromeUiState recompositions
                val cueInsideSec = backToMain.currentItem!!.matchedCue.startMs / 1000.0 + 0.1
                player.onBridgeReady()
                player.onBridgeStateChanged(1) // PLAYING
                player.onBridgeTimeUpdate(cueInsideSec, 12.0)

                val chromeEmissions = mutableListOf<Pair<Int, Int>>()
                val collectJob = launch(UnconfinedTestDispatcher()) {
                    vm.chromeUiState.collect { chromeEmissions.add(it.activePatternIndex to it.activeClipIndex) }
                }
                val baseline = chromeEmissions.size
                for (tick in 1..15) {
                    player.onBridgeTimeUpdate(cueInsideSec + tick * 0.01, 12.0)
                }
                assertEquals(
                    "10Hz position ticks within the same cue must NOT trigger chromeUiState recompositions",
                    baseline,
                    chromeEmissions.size,
                )
                // 11) TikTok-style 2.0× speed picker + press-and-hold 2.0× temporary speed boost & restore
                assertTrue(
                    "Kalıplar speed options must include 2.0×",
                    backToMain.capabilities.supportedSpeeds.contains(2.0f),
                )
                vm.setSpeed(1.25f)
                assertEquals(1.25f, player.state.value.playbackSpeed, 0.01f)
                vm.setTemporarySpeedBoost(true)
                assertEquals(2.0f, player.state.value.playbackSpeed, 0.01f)
                vm.setTemporarySpeedBoost(false)
                assertEquals(1.25f, player.state.value.playbackSpeed, 0.01f)
                vm.setSpeed(2.0f)
                assertEquals(2.0f, player.state.value.playbackSpeed, 0.01f)

                collectJob.cancel()
            } finally {
                player.release()
                catalogDb.close()
                prefsFile.delete()
            }
        }
    }

    @Test
    fun `ContextChainViewModel prewarms catalog silently without booting WebView and adapts live to NetworkQualityTier`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            val prefsFile = File(context.cacheDir, "context_chain_net_${System.nanoTime()}.preferences_pb")
            val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = prefsScope) { prefsFile }
            val prefsRepo = UserPreferencesRepository(dataStore)
            val qualityFlow = MutableStateFlow(NetworkQualityTier.HIGH)
            val onlineFlow = MutableStateFlow(true)
            val network = object : NetworkStatusProvider {
                override val isOnline: StateFlow<Boolean> = onlineFlow.asStateFlow()
                override val networkQuality: StateFlow<NetworkQualityTier> = qualityFlow.asStateFlow()
                override fun checkNow(): Boolean = onlineFlow.value
                override fun currentNetworkQualityNow(): NetworkQualityTier = qualityFlow.value
            }
            val player = YouTubeScenePlayer()
            val repo = YouTubeCatalogRepository(catalogDb)
            val vm = ContextChainViewModel(
                youtubeCatalogRepository = repo,
                networkStatusProvider = network,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
                shuffleRandom = Random(7),
            )
            try {
                // Live network tier propagates immediately
                assertEquals(NetworkQualityTier.HIGH, vm.currentNetworkQualityForTest())

                // Silent background prewarm populates all 50 decks WITHOUT touching YouTubeScenePlayer
                vm.prewarmCatalogSilently()
                val prewarmed = withTimeout(5_000L) {
                    vm.chromeUiState.first { !it.isLoadingStream && it.patternDecks.size == 50 }
                }
                assertEquals(50, prewarmed.patternDecks.size)
                assertEquals(
                    "Silent catalog prewarm must keep YouTubeScenePlayer IDLE (zero extra WebView boot)",
                    PlaybackPhase.IDLE,
                    player.state.value.phase,
                )

                // Switching live network tiers propagates dynamically to player deck budget
                qualityFlow.value = NetworkQualityTier.DATA_SAVER
                assertEquals(NetworkQualityTier.DATA_SAVER, vm.currentNetworkQualityForTest())
                qualityFlow.value = NetworkQualityTier.BALANCED
                assertEquals(NetworkQualityTier.BALANCED, vm.currentNetworkQualityForTest())

                // Opening Flicks after silent prewarm immediately prepares active clip with 0ms catalog wait
                vm.ensureReelsLoaded(autoPlay = true)
                assertEquals(PlaybackPhase.LOADING, player.state.value.phase)
                assertTrue(vm.lastPreloadWindowForTest().size >= 8)
            } finally {
                player.release()
                catalogDb.close()
                prefsFile.delete()
            }
        }
    }

    @Test
    fun `FlicksRetentionScheduler prevents back-to-back hook repeats, enforces tight 3-11s timing bounds, and puts entertainment hooks on Story 1`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            val prefsFile = File(context.cacheDir, "context_chain_retention_${System.nanoTime()}.preferences_pb")
            val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = prefsScope) { prefsFile }
            val prefsRepo = UserPreferencesRepository(dataStore)
            val network = object : NetworkStatusProvider {
                private val online = MutableStateFlow(true)
                override val isOnline: StateFlow<Boolean> = online.asStateFlow()
                override fun checkNow(): Boolean = true
            }
            val player = YouTubeScenePlayer()
            val repo = YouTubeCatalogRepository(catalogDb)
            val vm = ContextChainViewModel(
                youtubeCatalogRepository = repo,
                networkStatusProvider = network,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
                shuffleRandom = Random(123),
            )
            try {
                vm.ensureReelsLoaded(autoPlay = false)
                val loaded = withTimeout(5_000L) {
                    vm.chromeUiState.first { !it.isLoadingStream && it.patternDecks.size == 50 }
                }
                val decks = loaded.patternDecks
                assertEquals(50, decks.size)

                // 1) ZERO back-to-back hook sourceFamily or videoId repetition across all 50 vertical patterns!
                val hookFamilies = decks.map { it.clips.first().sourceFamily }
                val hookVideos = decks.map { it.clips.first().clip.videoId }
                for (i in 1 until decks.size) {
                    assertNotEquals(
                        "Consecutive patterns ${decks[i - 1].displayPhrase} -> ${decks[i].displayPhrase} must NOT share Story #1 sourceFamily (${hookFamilies[i]})",
                        hookFamilies[i - 1],
                        hookFamilies[i],
                    )
                    assertNotEquals(
                        "Consecutive patterns ${decks[i - 1].displayPhrase} -> ${decks[i].displayPhrase} must NOT share Story #1 videoId (${hookVideos[i]})",
                        hookVideos[i - 1],
                        hookVideos[i],
                    )
                }

                // 2) Broad visual diversity across Story #1 hooks (>= 30 completely distinct movies/series/cartoons!)
                assertTrue(
                    "Expected >= 30 distinct Story #1 hook source families across 50 patterns, got ${hookFamilies.toSet().size}: ${hookFamilies.toSet()}",
                    hookFamilies.toSet().size >= 30,
                )

                // 2b) Blockbuster movies, hit TV series, and iconic cartoons lead Story #1 hooks strongly (>= 42/50)!
                val blockbusterHookCount = hookFamilies.count { it.startsWith("blockbuster_") }
                assertTrue(
                    "Expected >= 42/50 Story #1 hooks to come from blockbuster movies, TV series, or animations, got $blockbusterHookCount ($hookFamilies)",
                    blockbusterHookCount >= 42,
                )

                // 3) Story #1 of EVERY pattern must be an entertainment hook (Blockbuster Movie/Series/Animation/Cartoon), NEVER TED-Ed/Wikipedia/NASA!
                for (deck in decks) {
                    val hookGenre = com.example.feature.patterns.FlicksRetentionScheduler.visualGenreOf(deck.clips.first().sourceFamily)
                    assertTrue(
                        "Pattern '${deck.displayPhrase}' Story #1 must be entertainment hook, got $hookGenre (${deck.clips.first().sourceFamily})",
                        hookGenre != com.example.feature.patterns.FlicksVisualGenre.EXPLAINER &&
                            hookGenre != com.example.feature.patterns.FlicksVisualGenre.TALK_DOC,
                    )
                }

                // 4) Every single active Flicks clip across all 50x5 = 250 clips has tight retention bounds (3..11s)
                //    with target phrase arriving promptly and ZERO duplicate sources within any deck!
                for (deck in decks) {
                    assertEquals(5, deck.clips.size)
                    assertEquals(5, deck.clips.map { it.sourceFamily }.toSet().size)
                    assertEquals(5, deck.clips.map { it.clip.videoId }.toSet().size)
                    for (item in deck.clips) {
                        val durSec = item.targetEndSeconds - item.targetStartSeconds
                        assertTrue(
                            "Clip ${item.clip.referenceId} in '${deck.displayPhrase}' must have tight 3..11s bounds, got ${durSec}s (${item.targetStartSeconds}-${item.targetEndSeconds}s)",
                            durSec in 3..11,
                        )
                        assertTrue(
                            "targetEndSeconds (${item.targetEndSeconds}) must stay within clip.endSeconds (${item.clip.endSeconds})",
                            item.targetEndSeconds <= item.clip.endSeconds,
                        )
                        val arrivalMs = (item.matchedCue.startMs - item.targetStartSeconds * 1_000L).coerceAtLeast(0L)
                        assertTrue(
                            "Target phrase in ${item.clip.referenceId} arrived too late (${arrivalMs}ms)",
                            arrivalMs <= 3_500L,
                        )
                    }
                }

                // 5) Anti-repetition ALSO holds after toggling Shuffled mode!
                vm.toggleOrderMode(autoPlay = false)
                val shuffled = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.orderMode == ReelOrderMode.SHUFFLED && it.patternDecks.size == 50 }
                }
                for (i in 1 until shuffled.patternDecks.size) {
                    assertNotEquals(
                        "Shuffled consecutive patterns must also avoid Story #1 sourceFamily repeat",
                        shuffled.patternDecks[i - 1].clips.first().sourceFamily,
                        shuffled.patternDecks[i].clips.first().sourceFamily,
                    )
                }
            } finally {
                player.release()
                catalogDb.close()
                prefsFile.delete()
            }
        }
    }

    @Test
    fun `Flicks activates vertical 9x16 Shorts mode automatically and recovers seamlessly from Error 150 and Error 100 without dead-ending`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            val prefsFile = File(context.cacheDir, "context_chain_vsh_err150_${System.nanoTime()}.preferences_pb")
            val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = prefsScope) { prefsFile }
            val prefsRepo = UserPreferencesRepository(dataStore)
            val network = object : NetworkStatusProvider {
                private val online = MutableStateFlow(true)
                override val isOnline: StateFlow<Boolean> = online.asStateFlow()
                override fun checkNow(): Boolean = true
            }
            val player = YouTubeScenePlayer()
            val repo = YouTubeCatalogRepository(catalogDb)
            val vm = ContextChainViewModel(
                youtubeCatalogRepository = repo,
                networkStatusProvider = network,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
                shuffleRandom = Random(99),
            )
            try {
                vm.ensureReelsLoaded(autoPlay = true)
                val loaded = withTimeout(5_000L) {
                    vm.chromeUiState.first { !it.isLoadingStream && it.patternDecks.size == 50 }
                }
                val decks = loaded.patternDecks

                // 1) Vertical 9:16 Shorts appear prominently across scheduled Flicks decks
                val allScheduledClips = decks.flatMap { it.clips }
                val verticalCount = allScheduledClips.count { it.clip.isVerticalShort }
                val decksWithVertical = decks.count { deck -> deck.clips.any { it.clip.isVerticalShort } }
                assertTrue(
                    "Expected >= 25 vertical 9:16 Shorts across scheduled Flicks decks, got $verticalCount",
                    verticalCount >= 25,
                )
                assertTrue(
                    "Expected >= 20 Flicks patterns to include vertical 9:16 Shorts, got $decksWithVertical",
                    decksWithVertical >= 20,
                )

                // 2) Aspect mode switches cleanly between vertical 9:16 Short (true) and widescreen 16:9 (false)
                val verticalPos = decks.withIndex().firstNotNullOf { (pIdx, deck) ->
                    val cIdx = deck.clips.indexOfFirst { it.clip.isVerticalShort }
                    if (cIdx >= 0) pIdx to cIdx else null
                }
                val horizontalPos = decks.withIndex().firstNotNullOf { (pIdx, deck) ->
                    val cIdx = deck.clips.indexOfFirst { !it.clip.isVerticalShort }
                    if (cIdx >= 0) pIdx to cIdx else null
                }

                vm.onUserSettledPattern(verticalPos.first, autoPlay = true)
                vm.onUserSettledClip(verticalPos.first, verticalPos.second, autoPlay = true)
                assertTrue(
                    "Active vertical 9:16 Short must enable player vertical aspect mode",
                    vm.isVerticalAspectModeForTest(),
                )

                vm.onUserSettledPattern(horizontalPos.first, autoPlay = true)
                vm.onUserSettledClip(horizontalPos.first, horizontalPos.second, autoPlay = true)
                assertFalse(
                    "Active widescreen 16:9 clip must disable player vertical aspect mode",
                    vm.isVerticalAspectModeForTest(),
                )

                // 3) Runtime Error 150 (EMBED_DISABLED_BY_OWNER) immediately quarantines the broken videoId
                //    and swaps/advances to a clean playable clip without trapping the user on an error card!
                vm.onUserSettledPattern(0, autoPlay = true)
                vm.onUserSettledClip(0, 0, autoPlay = true)
                val failedBefore150 = vm.chromeUiState.value.currentItem!!.clip.videoId
                vm.simulatePlayerErrorForTest(150)

                val recovered150 = withTimeout(5_000L) {
                    vm.chromeUiState.first {
                        it.playerError == null && it.currentItem?.clip?.videoId != failedBefore150
                    }
                }
                assertNotEquals(
                    "Error 150 must immediately swap/skip away from blocked videoId $failedBefore150",
                    failedBefore150,
                    recovered150.currentItem?.clip?.videoId,
                )
                assertEquals(
                    "Recovered clip must be in healthy LOADING/BUFFERING/PLAYING state, not ERROR",
                    PlaybackPhase.LOADING,
                    recovered150.playerState.phase,
                )

                // 4) Runtime Error 100 (VIDEO_NOT_FOUND_OR_PRIVATE) ALSO recovers seamlessly!
                val failedBefore100 = recovered150.currentItem!!.clip.videoId
                vm.simulatePlayerErrorForTest(100)
                val recovered100 = withTimeout(5_000L) {
                    vm.chromeUiState.first {
                        it.playerError == null && it.currentItem?.clip?.videoId != failedBefore100
                    }
                }
                assertNotEquals(failedBefore100, recovered100.currentItem?.clip?.videoId)
            } finally {
                player.release()
                catalogDb.close()
                prefsFile.delete()
            }
        }
    }
}
