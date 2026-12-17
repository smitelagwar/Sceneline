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
import com.example.core.network.NetworkStatusProvider
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.lexicon.LexiconRepository
import com.example.domain.lexicon.WordLookupService
import com.example.feature.home.HomeViewModel
import com.example.feature.patterns.ContextChainViewModel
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Verifies SceneLine's Netflix-style Home ("Anasayfa") showcase curation, zero-repetition rails,
 * clean clutter-free titles, zero auto-play on cold boot, and direct Home -> Feed / Flicks jumps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeShowcaseRobolectricTest {

    private lateinit var context: Context
    private lateinit var catalogDb: SceneCatalogDatabase
    private lateinit var catalogRepository: YouTubeCatalogRepository
    private lateinit var sceneDb: SceneDatabase
    private lateinit var lexiconDb: LexiconDatabase
    private lateinit var lookupService: WordLookupService
    private lateinit var savedLexiconRepository: SavedLexiconRepository
    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var tempPrefFile: File

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        catalogDb = SceneCatalogDatabase.create(context)
        catalogRepository = YouTubeCatalogRepository(catalogDb)
        sceneDb = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        lexiconDb = Room.inMemoryDatabaseBuilder(context, LexiconDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        lookupService = WordLookupService(LexiconRepository(lexiconDb))
        savedLexiconRepository = SavedLexiconRepository(sceneDb.sceneDao())
        tempPrefFile = File(context.cacheDir, "home_test_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { tempPrefFile },
        )
        prefsRepository = UserPreferencesRepository(dataStore)
    }

    @After
    fun tearDown() {
        catalogDb.close()
        sceneDb.close()
        lexiconDb.close()
        tempPrefFile.delete()
        Dispatchers.resetMain()
    }

    @Test
    fun homeShowcasePopulatesDiverseZeroRepetitionRailsAndCleanTitles() = runBlocking {
        val showcase = catalogRepository.loadHomeShowcase(shuffleSeed = 42L)

        assertNotNull("Home hero must be populated", showcase.hero)
        assertTrue("Expected >= 8 vertical Shorts on Home", showcase.verticalShorts.size >= 8)
        assertTrue("Expected >= 6 movies on Home", showcase.movies.size >= 6)
        assertTrue("Expected >= 6 series on Home", showcase.series.size >= 6)
        assertTrue("Expected >= 6 animations on Home", showcase.animations.size >= 6)
        assertEquals("Expected 10 curated patterns on Home", 10, showcase.featuredPatterns.size)
        assertTrue("Expected CEFR levels on Home", showcase.availableCefrLevels.isNotEmpty())

        // Every vertical Short card must carry isVerticalShort = true
        assertTrue(showcase.verticalShorts.all { it.isVerticalShort })

        // Verify zero duplicate videoId or sourceFamily inside every rail
        val rails = listOf(
            "verticalShorts" to showcase.verticalShorts,
            "movies" to showcase.movies,
            "series" to showcase.series,
            "animations" to showcase.animations,
        )
        for ((railName, cards) in rails) {
            assertEquals(
                "Duplicate videoId found in $railName",
                cards.size,
                cards.map { it.videoId }.distinct().size,
            )
            assertEquals(
                "Duplicate sourceFamily found in $railName",
                cards.size,
                cards.map { it.sourceFamily }.distinct().size,
            )
            for (card in cards) {
                assertTrue("Card title must not be blank", card.displayTitle.isNotBlank())
                assertFalse(
                    "Card title must not expose 'YouTube' label: ${card.displayTitle}",
                    card.displayTitle.contains("youtube", ignoreCase = true),
                )
            }
        }
    }

    @Test
    fun homeViewModelLoadsShowcaseAndRefreshesCleanly() = runBlocking {
        val viewModel = HomeViewModel(
            youtubeCatalogRepository = catalogRepository,
            initialSeed = 101L,
        )

        val loaded = withTimeout(5_000L) {
            viewModel.uiState.first { !it.isLoading }
        }
        assertTrue(loaded.showcase.hasOnlineContent)
        assertNotNull(loaded.showcase.hero)

        viewModel.refreshShowcase()
        val refreshed = withTimeout(5_000L) {
            viewModel.uiState.first { !it.isLoading && it.shuffleSeed != 101L }
        }
        assertTrue(refreshed.showcase.hasOnlineContent)
        assertNotNull(refreshed.showcase.hero)
    }

    @Test
    fun coldBootFeedDoesNotAutoPlayUntilOpenedFromHome() = runBlocking {
        val onlineProvider = object : NetworkStatusProvider {
            private val online = MutableStateFlow(true)
            override val isOnline: StateFlow<Boolean> = online.asStateFlow()
            override fun checkNow(): Boolean = true
        }
        val player = YouTubeScenePlayer()
        val feedVm = YouTubeFeedViewModel(
            youtubeCatalogRepository = catalogRepository,
            networkStatusProvider = onlineProvider,
            preferencesRepository = prefsRepository,
            wordLookupService = lookupService,
            savedLexiconRepository = savedLexiconRepository,
            youTubePlayer = player,
            initialAutoPlayAllowed = false,
        )

        val initial = withTimeout(5_000L) {
            feedVm.uiState.first { !it.isLoading && it.currentScene != null }
        }
        assertFalse(
            "Cold boot on Home must NOT auto-play video",
            initial.playerState.phase == PlaybackPhase.PLAYING,
        )

        val showcase = catalogRepository.loadHomeShowcase(shuffleSeed = 7L)
        val pickedMovie = showcase.movies.first()
        feedVm.openFromHome(referenceId = pickedMovie.referenceId)

        val opened = withTimeout(5_000L) {
            feedVm.uiState.first { it.currentScene?.referenceId == pickedMovie.referenceId }
        }
        assertEquals(pickedMovie.referenceId, opened.currentScene?.referenceId)
    }

    @Test
    fun verticalShortTapFromHomeOpensFullScreenVerticalDeckInFlicks() = runBlocking {
        val onlineProvider = object : NetworkStatusProvider {
            private val online = MutableStateFlow(true)
            override val isOnline: StateFlow<Boolean> = online.asStateFlow()
            override fun checkNow(): Boolean = true
        }
        val flicksVm = ContextChainViewModel(
            youtubeCatalogRepository = catalogRepository,
            networkStatusProvider = onlineProvider,
            preferencesRepository = prefsRepository,
            wordLookupService = lookupService,
            savedLexiconRepository = savedLexiconRepository,
        )

        val showcase = catalogRepository.loadHomeShowcase(shuffleSeed = 19L)
        val shortIds = showcase.verticalShorts.map { it.referenceId }
        val targetShortId = shortIds.first()

        flicksVm.openVerticalShortShowcase(
            startReferenceId = targetShortId,
            showcaseReferenceIds = shortIds,
            autoPlay = true,
        )

        val state = withTimeout(5_000L) {
            flicksVm.chromeUiState.first { !it.isLoadingStream && it.currentItem != null }
        }
        assertEquals(targetShortId, state.currentItem?.clip?.referenceId)
        assertTrue(state.currentItem?.clip?.isVerticalShort == true)
        assertTrue((state.currentDeck?.clips?.size ?: 0) >= 2)
        assertTrue(state.isCustomFocusStream)
    }
}
