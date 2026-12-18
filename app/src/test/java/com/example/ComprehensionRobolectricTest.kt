package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.SceneCatalogDatabase
import com.example.core.design.SceneLineTheme
import com.example.core.network.NetworkStatusProvider
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.ComprehensionCatalogRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.domain.youtube.YouTubeUrlValidator
import com.example.feature.comprehension.ComprehensionCategory
import com.example.feature.comprehension.ComprehensionScreen
import com.example.feature.comprehension.ComprehensionViewModel
import com.example.feature.home.HomeViewModel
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Verifies SceneLine's `Sahne Testi` (Subtitle-Free Multi-Sentence English Listening Challenge):
 * - 42-scene live-verified catalog integrity (Movie / Series / Animation balance, 3 authentic
 *   English options matching spoken sentences, zero Turkish diacritics, anti-length-bias)
 * - Subtitle-free, hint-free, untimed (`süresiz`) gameplay loop + DataStore streak persistence
 * - YouTube-style `⋮` three-dot overflow sheet (speed 0.5x–1.5x, mute, shuffle, queue/filters)
 * - Landscape fullscreen pure playback -> automatic post-video English choice overlay on clip end
 * - Home showcase `Sahne Testi` rail integration
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ComprehensionRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var comprehensionRepo: ComprehensionCatalogRepository
    private lateinit var youtubeCatalogDb: SceneCatalogDatabase
    private lateinit var youtubeCatalogRepo: YouTubeCatalogRepository
    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var tempPrefFile: File
    private var viewModelStore = ViewModelStore()
    private var vmCounter = 0

    private val onlineProvider = object : NetworkStatusProvider {
        private val online = MutableStateFlow(true)
        override val isOnline: StateFlow<Boolean> = online.asStateFlow()
        override fun checkNow(): Boolean = true
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        comprehensionRepo = ComprehensionCatalogRepository(context)
        youtubeCatalogDb = SceneCatalogDatabase.create(context)
        youtubeCatalogRepo = YouTubeCatalogRepository(youtubeCatalogDb)
        tempPrefFile = File(context.cacheDir, "comprehension_test_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { tempPrefFile },
        )
        prefsRepository = UserPreferencesRepository(dataStore)
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        viewModelStore = ViewModelStore()
        youtubeCatalogDb.close()
        tempPrefFile.delete()
        Dispatchers.resetMain()
    }

    @Test
    fun bundledComprehensionCatalogValidatesAll42ScenesEnglishOptionsAndCues() = runBlocking {
        val challenges = comprehensionRepo.loadChallenges()
        val turkishChars = Regex("[çğışöüÇĞİŞÖÜ]")

        assertEquals(42, challenges.size)
        assertEquals(14, challenges.count { it.category == ComprehensionCategory.MOVIE })
        assertEquals(14, challenges.count { it.category == ComprehensionCategory.SERIES })
        assertEquals(14, challenges.count { it.category == ComprehensionCategory.ANIMATION })

        val cefrs = challenges.map { it.cefrLevel }.toSet()
        assertTrue(cefrs.containsAll(setOf("A2", "B1", "B2", "C1")))
        assertEquals(challenges.size, challenges.map { it.challengeId }.distinct().size)

        for (item in challenges) {
            assertTrue(
                "Invalid videoId on ${item.challengeId}: ${item.videoId}",
                YouTubeUrlValidator.isValidVideoId(item.videoId),
            )
            assertTrue("endMs > startMs on ${item.challengeId}", item.endMs > item.startMs)
            assertTrue("Expected 2..6 cues on ${item.challengeId}", item.cues.size in 2..6)
            assertEquals("Expected 3 English options on ${item.challengeId}", 3, item.options.size)
            assertEquals(
                "Options must have unique English text on ${item.challengeId}",
                3,
                item.options.map { it.textEn.trim() }.distinct().size,
            )
            val correctOpt = item.options.firstOrNull { it.optionId == item.correctOptionId }
            assertNotNull("correctOptionId must match one option on ${item.challengeId}", correctOpt)

            // Every option must strictly be English (no Turkish diacritics)
            for (opt in item.options) {
                assertFalse(
                    "Option must be English on ${item.challengeId}: ${opt.textEn}",
                    turkishChars.containsMatchIn(opt.textEn),
                )
            }

            // Correct option must reflect the actual spoken English sentences from the clip
            val expectedSpokenEn = item.cues.joinToString(" ") { it.textEn.trim() }
            assertEquals(
                "Correct option must match spoken English passage on ${item.challengeId}",
                expectedSpokenEn,
                correctOpt!!.textEn.trim(),
            )

            assertFalse(
                "UI franchise must never expose YouTube branding: ${item.franchise}",
                item.franchise.contains("youtube", ignoreCase = true),
            )

            val lengths = item.options.map { it.textEn.length }
            assertTrue(
                "Option length spread too wide on ${item.challengeId}: $lengths",
                lengths.max() - lengths.min() <= 32,
            )

            val lastCueEnd = item.cues.maxOf { it.endMs }
            assertTrue(
                "Clip cuts off final spoken cue on ${item.challengeId}",
                item.endMs >= lastCueEnd + 300L,
            )
            for (g in 0 until item.cues.lastIndex) {
                val gapMs = item.cues[g + 1].startMs - item.cues[g].endMs
                assertTrue("Dead silence gap ${gapMs}ms in ${item.challengeId}", gapMs <= 5_000L)
            }
        }

        // Anti-length-bias check
        val longestCorrect = challenges.count { item ->
            val correctLen = item.options.first { it.optionId == item.correctOptionId }.textEn.length
            val maxDistractorLen = item.options.filter { it.optionId != item.correctOptionId }.maxOf { it.textEn.length }
            correctLen > maxDistractorLen
        }
        val shortestCorrect = challenges.count { item ->
            val correctLen = item.options.first { it.optionId == item.correctOptionId }.textEn.length
            val minDistractorLen = item.options.filter { it.optionId != item.correctOptionId }.minOf { it.textEn.length }
            correctLen < minDistractorLen
        }
        assertTrue("Length bias (longest): $longestCorrect/${challenges.size}", longestCorrect <= (challenges.size * 0.45).toInt())
        assertTrue("Length bias (shortest): $shortestCorrect/${challenges.size}", shortestCorrect <= (challenges.size * 0.45).toInt())
    }

    @Test
    fun subtitleFreeGradingSpeedControlAndPreloadWorkCleanly() = runBlocking {
        val viewModel = createViewModel()
        val initial = withTimeout(5_000L) {
            viewModel.uiState.first { !it.isLoading && it.currentChallenge != null }
        }
        val firstChallenge = initial.currentChallenge!!

        assertFalse("Starts unanswered", initial.isAnswered)
        assertFalse("Clip not ended initially", initial.hasClipEnded)
        assertEquals(3, initial.presentedOptions.size)
        assertTrue(
            "Preload window must pre-warm upcoming scenes",
            viewModel.lastPreloadWindowForTest().isNotEmpty(),
        )

        // Speed selector via 3-dot sheet supports 0.5x..1.5x
        viewModel.setPlaybackSpeed(0.75f)
        val slowed = withTimeout(3_000L) {
            viewModel.uiState.first { it.playbackChrome.playbackSpeed < 0.8f }
        }
        assertEquals(0.75f, slowed.playbackChrome.playbackSpeed, 0.01f)

        viewModel.setPlaybackSpeed(1.25f)
        val faster = withTimeout(3_000L) {
            viewModel.uiState.first { it.playbackChrome.playbackSpeed > 1.2f }
        }
        assertEquals(1.25f, faster.playbackChrome.playbackSpeed, 0.01f)

        // Pick correct English option -> graded, locked, persisted to DataStore
        viewModel.selectOption(firstChallenge.correctOptionId)
        val afterCorrect = withTimeout(5_000L) {
            viewModel.uiState.first {
                it.isAnswered && it.progress.correctCount == 1 && firstChallenge.challengeId in it.progress.solvedIds
            }
        }
        assertEquals(true, afterCorrect.isAnswerCorrect)
        assertEquals(1, afterCorrect.progress.attemptCount)
        assertEquals(1, afterCorrect.progress.currentStreak)
        assertEquals(1, afterCorrect.progress.bestStreak)

        // Answer locked after selection
        val wrongOptionId = firstChallenge.options.first { it.optionId != firstChallenge.correctOptionId }.optionId
        viewModel.selectOption(wrongOptionId)
        assertEquals(firstChallenge.correctOptionId, viewModel.uiState.value.selectedOptionId)

        // Next scene -> resets round + clipEnded, keeps user speed, streak resets on wrong answer
        viewModel.nextChallenge()
        val second = withTimeout(5_000L) {
            viewModel.uiState.first {
                it.currentChallenge != null && it.currentChallenge!!.challengeId != firstChallenge.challengeId
            }
        }
        assertFalse(second.isAnswered)
        assertFalse(second.hasClipEnded)

        val secondChallenge = second.currentChallenge!!
        val secondWrongId = secondChallenge.options.first { it.optionId != secondChallenge.correctOptionId }.optionId
        viewModel.selectOption(secondWrongId)

        val afterWrong = withTimeout(5_000L) {
            viewModel.uiState.first { it.progress.attemptCount == 2 }
        }
        assertEquals(false, afterWrong.isAnswerCorrect)
        assertEquals(1, afterWrong.progress.correctCount)
        assertEquals(0, afterWrong.progress.currentStreak)
        assertEquals(1, afterWrong.progress.bestStreak)
    }

    @Test
    fun filtersQueueJumpAndPlaybackErrorStaysCalmlyOnSameSceneWithoutAutoSkip() = runBlocking {
        val viewModel = createViewModel()
        withTimeout(5_000L) {
            viewModel.uiState.first { !it.isLoading && it.currentChallenge != null }
        }

        viewModel.setCategoryFilter(ComprehensionCategory.ANIMATION)
        val animState = withTimeout(5_000L) {
            viewModel.uiState.first { it.selectedCategory == ComprehensionCategory.ANIMATION }
        }
        assertEquals(14, animState.filteredChallenges.size)
        assertTrue(animState.filteredChallenges.all { it.category == ComprehensionCategory.ANIMATION })

        viewModel.setCefrFilter("B1")
        val animB1 = viewModel.uiState.value
        assertTrue(animB1.filteredChallenges.isNotEmpty())
        assertTrue(animB1.filteredChallenges.all { it.cefrLevel == "B1" })

        val movieChallenge = animB1.allChallenges.first { it.category == ComprehensionCategory.MOVIE }
        viewModel.selectChallengeById(movieChallenge.challengeId)
        val jumped = viewModel.uiState.value
        assertEquals(movieChallenge.challengeId, jumped.currentChallenge?.challengeId)
        assertEquals(ComprehensionCategory.ALL, jumped.selectedCategory)
        assertEquals(null, jumped.selectedCefr)

        // Error 150 must NOT auto-skip to another scene; stays stably on the current scene
        val failingId = jumped.currentChallenge!!.challengeId
        viewModel.simulateBridgeErrorForTest(150)
        val errored = withTimeout(5_000L) {
            viewModel.uiState.first { it.playbackChrome.errorMessage != null }
        }
        assertEquals(
            "Playback error must keep current scene instead of auto-skipping",
            failingId,
            errored.currentChallenge?.challengeId,
        )
        assertEquals(null, errored.statusBannerTr)
    }

    @Test
    fun offlineShowsSimpleVideoUnavailableAndAutoRecoversWhenOnline() {
        val onlineFlow = MutableStateFlow(false)
        val toggleNetwork = object : NetworkStatusProvider {
            override val isOnline: StateFlow<Boolean> = onlineFlow.asStateFlow()
            override fun checkNow(): Boolean = onlineFlow.value
        }
        val viewModel = createViewModel(networkProvider = toggleNetwork)
        val initial = runBlocking {
            withTimeout(5_000L) {
                viewModel.uiState.first { !it.isLoading && it.currentChallenge != null }
            }
        }
        val initialId = initial.currentChallenge!!.challengeId
        assertFalse(initial.isOnline)

        composeRule.setContent {
            SceneLineTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 820.dp)) {
                    ComprehensionScreen(
                        viewModel = viewModel,
                        onBack = {},
                        canMountWebView = false,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comprehension_video_unavailable_text")
            .assertIsDisplayed()
            .assertTextEquals("Video oynatılamıyor")

        // When internet returns, Sahne Testi recovers the exact same scene cleanly
        onlineFlow.value = true
        val recovered = runBlocking {
            withTimeout(5_000L) {
                viewModel.uiState.first { it.isOnline && it.playbackChrome.errorMessage == null }
            }
        }
        assertEquals(initialId, recovered.currentChallenge?.challengeId)
    }

    @Test
    fun homeViewModelLoadsBalancedComprehensionRail() = runBlocking {
        val homeVm = HomeViewModel(
            youtubeCatalogRepository = youtubeCatalogRepo,
            comprehensionCatalogRepository = comprehensionRepo,
            initialSeed = 77L,
        )

        val loaded = withTimeout(5_000L) {
            homeVm.uiState.first { !it.isLoading }
        }
        val rail = loaded.comprehensionCards
        val byId = comprehensionRepo.loadChallenges().associateBy { it.challengeId }
        assertEquals("Home Sahne Testi rail should feature 12 scenes", 12, rail.size)
        assertEquals(rail.size, rail.map { it.challengeId }.distinct().size)
        assertTrue(rail.any { byId[it.challengeId]?.category == ComprehensionCategory.MOVIE })
        assertTrue(rail.any { byId[it.challengeId]?.category == ComprehensionCategory.SERIES })
        assertTrue(rail.any { byId[it.challengeId]?.category == ComprehensionCategory.ANIMATION })
        assertTrue(rail.all { it.sentenceCount >= 2 })
        assertTrue(rail.none { it.franchise.contains("youtube", ignoreCase = true) })
    }

    @Test
    fun portraitScreenHasNoSubtitlesNoHintsAndOpensThreeDotMenu() {
        val viewModel = createViewModel()
        runBlocking {
            withTimeout(5_000L) {
                viewModel.uiState.first { !it.isLoading && it.currentChallenge != null }
            }
        }

        composeRule.setContent {
            SceneLineTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 820.dp)) {
                    ComprehensionScreen(
                        viewModel = viewModel,
                        onBack = {},
                        canMountWebView = false,
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comprehension_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_more_button").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_fullscreen_button").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_prompt_header").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_option_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_option_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_option_2").performScrollTo().assertIsDisplayed()

        // Strictly zero subtitles, zero hint button, zero "Kilit İfade" proof panel
        composeRule.onNodeWithTag("comprehension_video_subtitle_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("comprehension_hint_button").assertDoesNotExist()
        composeRule.onNodeWithTag("comprehension_proof_panel").assertDoesNotExist()

        // Tap first English option -> reveals Next + Replay CTA, still zero subtitles/proof
        composeRule.onNodeWithTag("comprehension_option_0").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("comprehension_next_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_post_answer_replay_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_video_subtitle_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("comprehension_proof_panel").assertDoesNotExist()

        // Tap 3-dot menu -> opens YouTube-style overflow sheet with speed, mute, shuffle, queue
        composeRule.onNodeWithTag("comprehension_more_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comprehension_more_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_more_shuffle").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_more_queue").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w840dp-h390dp-land")
    fun landscapePlaysPureVideoThenRevealsUntimedEnglishOptionsWhenClipEnds() {
        val viewModel = createViewModel()
        runBlocking {
            withTimeout(5_000L) {
                viewModel.uiState.first { !it.isLoading && it.currentChallenge != null }
            }
        }

        composeRule.setContent {
            SceneLineTheme {
                ComprehensionScreen(
                    viewModel = viewModel,
                    onBack = {},
                    canMountWebView = false,
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comprehension_landscape_stage").assertIsDisplayed()
        // While watching in landscape, options stay hidden so the video is 100% pure cinema
        composeRule.onNodeWithTag("comprehension_landscape_options_overlay").assertDoesNotExist()

        // Video finishes -> untimed 3-option English overlay automatically appears
        viewModel.simulateClipEndedForTest()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("comprehension_landscape_options_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_landscape_replay_button").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_option_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_option_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_option_2").performScrollTo().assertIsDisplayed()

        // Tapping Replay hides overlay so user can re-watch full-screen (untimed!)
        composeRule.onNodeWithTag("comprehension_landscape_replay_button").performClick()
        composeRule.waitForIdle()
        assertFalse(viewModel.uiState.value.hasClipEnded)
        composeRule.onNodeWithTag("comprehension_landscape_options_overlay").assertDoesNotExist()

        // Finish again -> pick an option -> Next button appears inside landscape overlay
        viewModel.simulateClipEndedForTest()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comprehension_option_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comprehension_next_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun returningUserResumesAtFirstUnsolvedChallengeFromDataStore() = runBlocking {
        val all = comprehensionRepo.loadChallenges()
        assertTrue(all.size >= 2)
        prefsRepository.recordComprehensionAttempt(
            challengeId = all[0].challengeId,
            isCorrect = true,
        )

        val viewModel = createViewModel(initialChallengeId = null)
        val loaded = withTimeout(5_000L) {
            viewModel.uiState.first { !it.isLoading && it.currentChallenge != null }
        }
        assertEquals(
            "Returning user must start on first unsolved challenge",
            all[1].challengeId,
            loaded.currentChallenge?.challengeId,
        )
    }

    @Test
    fun emptyFilterNeverDesyncsStateAndErrorOverlayOffersSkipNext() {
        val viewModel = createViewModel()
        runBlocking {
            withTimeout(5_000L) {
                viewModel.uiState.first { !it.isLoading && it.currentChallenge != null }
            }
        }

        // Nonexistent CEFR must NOT corrupt selectedCefr or empty filteredChallenges
        viewModel.setCefrFilter("C2")
        assertEquals(null, viewModel.uiState.value.selectedCefr)
        assertTrue(viewModel.uiState.value.filteredChallenges.isNotEmpty())

        // Non-150 playback error surfaces BOTH Retry and Skip Next controls
        viewModel.simulateBridgeErrorForTest(5)
        runBlocking {
            withTimeout(5_000L) {
                viewModel.uiState.first { it.playbackChrome.errorMessage != null }
            }
        }

        composeRule.setContent {
            SceneLineTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 820.dp)) {
                    ComprehensionScreen(
                        viewModel = viewModel,
                        onBack = {},
                        canMountWebView = false,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comprehension_video_unavailable_text")
            .assertIsDisplayed()
            .assertTextEquals("Video oynatılamıyor")
        composeRule.onNodeWithTag("comprehension_retry_button").assertIsDisplayed()
        composeRule.onNodeWithTag("comprehension_error_skip_button").assertIsDisplayed()
    }

    private fun createViewModel(
        initialChallengeId: String? = null,
        networkProvider: NetworkStatusProvider = onlineProvider,
    ): ComprehensionViewModel {
        val factory = ComprehensionViewModel.factory(
            initialChallengeId = initialChallengeId,
            catalogRepository = comprehensionRepo,
            networkStatusProvider = networkProvider,
            preferencesRepository = prefsRepository,
            onOpenExternalUrl = {},
            initialAutoPlay = false,
        )
        return ViewModelProvider(viewModelStore, factory)["vm_${vmCounter++}", ComprehensionViewModel::class.java]
    }
}
