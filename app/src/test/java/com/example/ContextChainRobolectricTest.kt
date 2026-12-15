package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.LexiconDatabase
import com.example.core.db.SceneCatalogDatabase
import com.example.core.db.SceneDatabase
import com.example.core.media.YouTubeScenePlayer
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
 * Verifies the 2D Instagram Story × Instagram Reels "Kalıplar" engine against `sceneline_catalog.v6.db`:
 * - Strict per-source-family diversity (max 1 clip per creator/channel inside every 5-clip Story deck)
 * - 2D deck matrix: 13 vertical Pattern Reels × 5 horizontal Story clips per pattern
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

        val tokens = PhraseChunkAnalyzer.tokenize("Well, of course you know that.")
        val highlighted = ContextChainMatcher.findHighlightedWordIndices(tokens, "of course")
        assertEquals(setOf(1, 2), highlighted)

        assertEquals(10, ContextChainMatcher.computeCueAnchorStartSeconds(11_500L, 10, 22))
        assertEquals(16, ContextChainMatcher.computeCueAnchorStartSeconds(17_200L, 10, 22))
    }

    @Test
    fun `all 13 curated patterns strictly span 5 completely distinct source families with zero same-source repeats`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            try {
                val repo = YouTubeCatalogRepository(catalogDb)
                assertEquals(13, ContextChainCatalog.featuredPatterns.size)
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
                // 1) Loads 13 Pattern Story Decks x 5 distinct-source clips each
                vm.ensureReelsLoaded(autoPlay = true)
                val loaded = withTimeout(5_000L) {
                    vm.chromeUiState.first { !it.isLoadingStream && it.patternDecks.isNotEmpty() }
                }
                assertEquals(13, loaded.patternDecks.size)
                assertTrue(loaded.patternDecks.all { it.clips.size == 5 })
                assertEquals("actually", loaded.currentDeck!!.patternKey)
                assertEquals(0, loaded.activePatternIndex)
                assertEquals(0, loaded.activeClipIndex)

                // 2) 2D Priority Preloading at (Pattern 0, Clip 0) simultaneously preloads Story+1 (0,1) AND Reel+1 (1,0)!
                val preloadAtStart = vm.lastPreloadWindowForTest()
                assertTrue(preloadAtStart.size >= 2)
                assertEquals(
                    "First 2D preload priority must be horizontal Story+1 (Pattern 0, Clip 1)",
                    loaded.patternDecks[0].clips[1].clip.videoId,
                    preloadAtStart[0].videoId,
                )
                assertEquals(
                    "Second 2D preload priority must be vertical Reel+1 (Pattern 1, Clip 0)",
                    loaded.patternDecks[1].clips[0].clip.videoId,
                    preloadAtStart[1].videoId,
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

                // 8) toggleOrderMode switches SEQUENTIAL -> SHUFFLED with all 13 decks intact
                val sequentialKeys = loaded.patternDecks.map { it.patternKey }
                vm.toggleOrderMode(autoPlay = true)
                val shuffled = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.orderMode == ReelOrderMode.SHUFFLED }
                }
                val shuffledKeys = shuffled.patternDecks.map { it.patternKey }
                assertEquals(13, shuffled.patternDecks.size)
                assertNotEquals(sequentialKeys, shuffledKeys)
                assertEquals(sequentialKeys.toSet(), shuffledKeys.toSet())

                // 9) Custom search word enters focused horizontal Story deck and exits cleanly back to 13-pattern Reels
                vm.openPhraseChain("world", autoPlay = true)
                val customFocus = withTimeout(5_000L) {
                    vm.chromeUiState.first { it.isCustomFocusStream && it.currentDeck?.patternKey == "world" }
                }
                assertEquals(1, customFocus.patternDecks.size)
                assertTrue(customFocus.currentDeck!!.clips.size >= 3)
                vm.exitCustomFocusStream(autoPlay = true)
                val backToMain = withTimeout(5_000L) {
                    vm.chromeUiState.first { !it.isCustomFocusStream && it.patternDecks.size == 13 }
                }
                assertEquals(13, backToMain.patternDecks.size)

                // 10) 10 Hz playback ticks inside the same cue emit ZERO redundant chromeUiState recompositions
                val anchorSec = backToMain.currentItem!!.targetStartSeconds.toDouble()
                player.onBridgeReady()
                player.onBridgeStateChanged(1) // PLAYING
                player.onBridgeTimeUpdate(anchorSec + 0.1, 12.0)

                val chromeEmissions = mutableListOf<Pair<Int, Int>>()
                val collectJob = launch(UnconfinedTestDispatcher()) {
                    vm.chromeUiState.collect { chromeEmissions.add(it.activePatternIndex to it.activeClipIndex) }
                }
                val baseline = chromeEmissions.size
                for (tick in 1..15) {
                    player.onBridgeTimeUpdate(anchorSec + 0.1 + tick * 0.01, 12.0)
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
}
