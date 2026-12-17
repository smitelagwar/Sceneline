package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.CatalogFocusVocabEntity
import com.example.core.db.CatalogMetaEntity
import com.example.core.db.CatalogSceneEntity
import com.example.core.db.LexiconDatabase
import com.example.core.db.SceneCatalogDatabase
import com.example.core.db.SceneDatabase
import com.example.core.media.YouTubeScenePlayer
import com.example.core.network.NetworkStatusProvider
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.learning.StudyProgressRepository
import com.example.data.lexicon.LexiconRepository
import com.example.domain.lexicon.WordLookupService
import com.example.feature.discover.DiscoverFeedItem
import com.example.feature.discover.buildMixedDiscoverFeed
import com.example.feature.main.MainAppViewModel
import com.example.feature.youtube.YouTubeFeedViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.system.measureTimeMillis

/**
 * Verifies SceneLine's indexed pre-packaged Room SQLite catalog database (`sceneline_catalog.v11.db`),
 * 100% EN+TR subtitle guarantee, FTS4 prefix search, paginated queue/discover streaming, and
 * constant-RAM scaling at 10,000+ scenes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SceneCatalogRoomRobolectricTest {

    private lateinit var context: Context
    private lateinit var sceneDb: SceneDatabase
    private lateinit var lexiconDb: LexiconDatabase
    private lateinit var lookupService: WordLookupService
    private lateinit var savedLexiconRepository: SavedLexiconRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        sceneDb = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        lexiconDb = LexiconDatabase.create(context)
        val lexiconRepo = LexiconRepository(lexiconDb)
        lookupService = WordLookupService(lexiconRepo)
        savedLexiconRepository = SavedLexiconRepository(sceneDb.sceneDao())
    }

    @After
    fun tearDown() {
        sceneDb.close()
        lexiconDb.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `pre-packaged SceneCatalogDatabase validates schema, serves indexed CEFR counts, FTS4 search, and 40-row pagination`() {
        runBlocking {
            val catalogDb = SceneCatalogDatabase.create(context)
            try {
                val repo = YouTubeCatalogRepository(catalogDb)

                // 1) Deck summary via indexed GROUP BY (zero full-table hydration)
                val summary = repo.getDeckSummary()
                assertEquals(999, summary.totalCount)
                assertEquals(listOf("A1", "A2", "B1", "B2", "C1", "C2"), summary.orderedCefrLevels)
                assertEquals(999, summary.cefrCounts.values.sum())
                assertTrue("Expected >= 270 curated A1 scenes, got ${summary.cefrCounts["A1"]}", (summary.cefrCounts["A1"] ?: 0) >= 270)
                assertTrue("Expected >= 220 curated A2 scenes, got ${summary.cefrCounts["A2"]}", (summary.cefrCounts["A2"] ?: 0) >= 220)
                assertTrue("Expected >= 220 curated B1 scenes, got ${summary.cefrCounts["B1"]}", (summary.cefrCounts["B1"] ?: 0) >= 220)
                assertEquals("Zero scenes should be hydrated by summary query", 0, repo.hydratedCacheSizeForTest())

                // 1b) ABSOLUTE RED LINE: 100% of scenes MUST have synced EN + TR subtitles (0 exceptions)
                val readable = catalogDb.openHelper.readableDatabase
                val unsubtitledCount = readable.query(
                    "SELECT COUNT(*) FROM catalog_scenes WHERE hasLicensedTranscript != 1 OR cueCount < 1 OR transcriptLicenseState != 'VERIFIED_OPEN_LICENSE'",
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else -1 }
                assertEquals("ZERO unsubtitled scenes may exist in sceneline_catalog.v11.db", 0, unsubtitledCount)

                val verticalShortsCount = readable.query(
                    "SELECT COUNT(*) FROM catalog_scenes WHERE watchUrl LIKE '%/shorts/%'",
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else -1 }
                assertEquals("Expected 78 verified 9:16 vertical YouTube Shorts in sceneline_catalog.v11.db", 78, verticalShortsCount)

                val bannedIdsCount = readable.query(
                    "SELECT COUNT(*) FROM catalog_scenes WHERE videoId IN ('EDicZrBgB_M','5929JJPZi9Y','DoxI_3RhVUg','I9FS8rqW0wY','X1UmHfWCw-4','hUdhok2zsoU','n763OrLl6og','v_voUsw9Pc4','ykAdJt2vhAk')",
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else -1 }
                assertEquals("ZERO globally UNPLAYABLE or Error-150 quarantined videoIds allowed", 0, bannedIdsCount)

                val blankCueCount = readable.query(
                    "SELECT COUNT(*) FROM catalog_licensed_cues WHERE TRIM(textEn) = '' OR TRIM(textTr) = '' OR endMs <= startMs",
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else -1 }
                assertEquals("ZERO blank or invalid EN/TR subtitle cues allowed", 0, blankCueCount)

                val totalCueCount = readable.query("SELECT COUNT(*) FROM catalog_licensed_cues").use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
                assertTrue("Expected >= 1950 synced EN+TR cues in catalog DB, got $totalCueCount", totalCueCount >= 1950)

                // 2) Sliding window hydrates ONLY <= 11 scenes
                val midWindow = repo.getSceneWindow(cefr = null, centerOffset = 120, radius = 5)
                assertEquals(999, midWindow.totalCount)
                assertEquals(11, midWindow.scenesByOffset.size)
                assertNotNull(midWindow.activeScene)
                assertTrue("LRU cache stays strictly bounded", repo.hydratedCacheSizeForTest() <= 11)

                // 3) Paginated queue returns clean non-overlapping 40-row slices
                val page0 = repo.getQueuePage(cefr = null, query = "", limit = 40, offset = 0)
                val page1 = repo.getQueuePage(cefr = null, query = "", limit = 40, offset = 40)
                assertEquals(40, page0.items.size)
                assertEquals(40, page1.items.size)
                assertEquals(999, page0.totalMatchingCount)
                assertTrue(page0.hasMore)
                assertTrue(page1.hasMore)
                val overlap = page0.items.map { it.referenceId }.intersect(page1.items.map { it.referenceId }.toSet())
                assertTrue("Consecutive pages must never overlap", overlap.isEmpty())
                assertTrue("Page 1 sortOrder must strictly follow page 0", page1.items.first().sortOrder > page0.items.last().sortOrder)

                // 4) FTS4 prefix & Turkish-folded search across verified 100%-subtitled cinema, series & cartoon catalog
                val sita = repo.getQueuePage(cefr = null, query = "Sita", limit = 40, offset = 0)
                assertTrue("Expected Sita Sings the Blues matches via FTS4, got ${sita.totalMatchingCount}", sita.totalMatchingCount >= 40)
                val psych2go = repo.getQueuePage(cefr = null, query = "Psych2Go", limit = 40, offset = 0)
                assertTrue("Expected Psych2Go 2D animation matches via FTS4, got ${psych2go.totalMatchingCount}", psych2go.totalMatchingCount >= 5)
                val mclintock = repo.getQueuePage(cefr = null, query = "McLintock", limit = 40, offset = 0)
                assertTrue("Expected McLintock! feature film matches via FTS4, got ${mclintock.totalMatchingCount}", mclintock.totalMatchingCount >= 10)
                val sintel = repo.getQueuePage(cefr = null, query = "Sintel", limit = 40, offset = 0)
                assertTrue("Expected Sintel matches via FTS4, got ${sintel.totalMatchingCount}", sintel.totalMatchingCount >= 5)
                val lotr = repo.getQueuePage(cefr = null, query = "Lord of the Rings", limit = 40, offset = 0)
                assertTrue("Expected Lord of the Rings matches via FTS4, got ${lotr.totalMatchingCount}", lotr.totalMatchingCount >= 8)
                val potter = repo.getQueuePage(cefr = null, query = "Harry Potter", limit = 40, offset = 0)
                assertTrue("Expected Harry Potter matches via FTS4, got ${potter.totalMatchingCount}", potter.totalMatchingCount >= 8)
                val got = repo.getQueuePage(cefr = null, query = "Game of Thrones", limit = 40, offset = 0)
                assertTrue("Expected Game of Thrones matches via FTS4, got ${got.totalMatchingCount}", got.totalMatchingCount >= 3)
                val shrek = repo.getQueuePage(cefr = null, query = "Shrek", limit = 40, offset = 0)
                assertTrue("Expected Shrek matches via FTS4, got ${shrek.totalMatchingCount}", shrek.totalMatchingCount >= 8)
                val friends = repo.getQueuePage(cefr = null, query = "Friends", limit = 40, offset = 0)
                assertTrue("Expected Friends matches via FTS4, got ${friends.totalMatchingCount}", friends.totalMatchingCount >= 10)
                val office = repo.getQueuePage(cefr = null, query = "The Office", limit = 40, offset = 0)
                assertTrue("Expected The Office matches via FTS4, got ${office.totalMatchingCount}", office.totalMatchingCount >= 12)
                val rickMorty = repo.getQueuePage(cefr = null, query = "Rick and Morty", limit = 40, offset = 0)
                assertTrue("Expected Rick and Morty matches via FTS4, got ${rickMorty.totalMatchingCount}", rickMorty.totalMatchingCount >= 5)
                val modernFamily = repo.getQueuePage(cefr = null, query = "Modern Family", limit = 40, offset = 0)
                assertTrue("Expected Modern Family matches via FTS4, got ${modernFamily.totalMatchingCount}", modernFamily.totalMatchingCount >= 5)
                val avatar = repo.getQueuePage(cefr = null, query = "Avatar", limit = 40, offset = 0)
                assertTrue("Expected Avatar matches via FTS4, got ${avatar.totalMatchingCount}", avatar.totalMatchingCount >= 2)
                val httyd = repo.getQueuePage(cefr = null, query = "How to Train Your Dragon", limit = 40, offset = 0)
                assertTrue("Expected How to Train Your Dragon matches via FTS4, got ${httyd.totalMatchingCount}", httyd.totalMatchingCount >= 4)
                val simpsons = repo.getQueuePage(cefr = null, query = "Simpsons", limit = 40, offset = 0)
                assertTrue("Expected The Simpsons matches via FTS4, got ${simpsons.totalMatchingCount}", simpsons.totalMatchingCount >= 5)
                val bttf = repo.getQueuePage(cefr = null, query = "Back to the Future", limit = 40, offset = 0)
                assertTrue("Expected Back to the Future matches via FTS4, got ${bttf.totalMatchingCount}", bttf.totalMatchingCount >= 4)
                val tedLasso = repo.getQueuePage(cefr = null, query = "Ted Lasso", limit = 40, offset = 0)
                assertTrue("Expected Ted Lasso vertical Shorts via FTS4, got ${tedLasso.totalMatchingCount}", tedLasso.totalMatchingCount >= 3)
                val veritasium = repo.getQueuePage(cefr = null, query = "Veritasium", limit = 40, offset = 0)
                assertTrue("Expected Veritasium vertical Shorts via FTS4, got ${veritasium.totalMatchingCount}", veritasium.totalMatchingCount >= 3)

                // 5) Malformed FTS punctuation must never crash SQLite
                val punctuation = repo.getQueuePage(cefr = null, query = "\"***(((:::", limit = 40, offset = 0)
                assertEquals(0, punctuation.totalMatchingCount)
                assertTrue(punctuation.items.isEmpty())
                assertFalse(punctuation.hasMore)

                // 6) Seeded-random Discover pagination covers all 148 scenes with 0 duplicates, real videoIds,
                //    mixes CEFR levels on page 0, and yields a brand-new order on a different seed
                val seed1 = 123_456_789L
                val seed2 = 987_654_321L
                val shuffledAll = mutableListOf<String>()
                var offset = 0
                var firstPageCefrs: Set<String> = emptySet()
                while (true) {
                    val page = repo.getQueuePage(
                        cefr = null,
                        query = "",
                        limit = 40,
                        offset = offset,
                        shuffleSeed = seed1,
                    )
                    if (offset == 0) {
                        firstPageCefrs = page.items.map { it.cefrEstimate }.toSet()
                        assertTrue("Every CatalogQueueRow must include non-blank videoId", page.items.all { it.videoId.isNotBlank() })
                    }
                    shuffledAll.addAll(page.items.map { it.referenceId })
                    if (!page.hasMore) break
                    offset += page.items.size
                }
                assertEquals("All 999 scenes must be visited across seeded-random pages", 999, shuffledAll.size)
                assertEquals("Seeded-random pagination must have 0 duplicates across pages", 999, shuffledAll.toSet().size)
                assertTrue("Page 0 of random Discover should mix multiple CEFR levels, got $firstPageCefrs", firstPageCefrs.size >= 3)

                val altPage0 = repo.getQueuePage(cefr = null, query = "", limit = 40, offset = 0, shuffleSeed = seed2)
                assertNotEquals(
                    "Different shuffle seeds must produce different Discover page orders",
                    shuffledAll.take(40),
                    altPage0.items.map { it.referenceId },
                )

                // 7) Mixed online + offline Discover interleaving mixes both sources without duplicates
                val offlineClips = PilotCatalogRepository(context).getCatalog().clips
                val mixed1 = buildMixedDiscoverFeed(
                    onlineRows = altPage0.items,
                    offlineClips = offlineClips,
                    lemmaMatchesByClipId = emptyMap(),
                    shuffleSeed = seed1,
                )
                val mixed2 = buildMixedDiscoverFeed(
                    onlineRows = altPage0.items,
                    offlineClips = offlineClips,
                    lemmaMatchesByClipId = emptyMap(),
                    shuffleSeed = seed2,
                )
                assertEquals(altPage0.items.size + offlineClips.size, mixed1.size)
                assertEquals(mixed1.size, mixed1.map { it.stableKey }.toSet().size)
                assertTrue("Mixed feed must contain online scenes", mixed1.any { it is DiscoverFeedItem.OnlineScene })
                assertTrue("Mixed feed must contain offline scenes", mixed1.any { it is DiscoverFeedItem.OfflineScene })
                assertTrue(
                    "First 6 Discover items should include at least one offline scene mixed among online scenes",
                    mixed1.take(6).any { it is DiscoverFeedItem.OfflineScene } && mixed1.take(6).any { it is DiscoverFeedItem.OnlineScene },
                )
                assertNotEquals(
                    "Different seeds must shuffle offline clips & interleaving positions",
                    mixed1.map { it.stableKey },
                    mixed2.map { it.stableKey },
                )
            } finally {
                catalogDb.close()
            }
        }
    }

    @Test
    fun `10,000-scene Room SQLite stress test proves constant-RAM feed window, fast indexed pagination, and FTS4 search`() {
        runBlocking {
            val scaleDb = SceneCatalogDatabase.createInMemoryForTest(context)
            val prefsFile = File(context.cacheDir, "scale10k_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = ScaleTestNetworkProvider()
            val player = YouTubeScenePlayer()

            try {
                // Bulk-seed 10,000 indexed scenes across A1..C2 (250 batches of 40) + rebuild FTS4
                val dao = scaleDb.sceneCatalogDao()
                val cefrLevels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
                val franchises = listOf(
                    "Lord of the Rings",
                    "Harry Potter",
                    "Spider-Man",
                    "Avengers",
                    "Interstellar",
                    "Inception",
                    "The Dark Knight",
                    "Star Wars",
                    "The Matrix",
                    "Jurassic Park",
                )
                val totalScenes = 10_000
                val batchSize = 500
                for (batchStart in 0 until totalScenes step batchSize) {
                    val batchEnd = minOf(batchStart + batchSize, totalScenes)
                    val sceneBatch = ArrayList<CatalogSceneEntity>(batchEnd - batchStart)
                    val vocabBatch = ArrayList<CatalogFocusVocabEntity>(batchEnd - batchStart)
                    for (i in batchStart until batchEnd) {
                        val cefrRank = (i * cefrLevels.size) / totalScenes
                        val cefr = cefrLevels[cefrRank]
                        val franchise = franchises[i % franchises.size]
                        val refId = "scale_scene_%05d".format(i)
                        val title = "$franchise — Scene #%05d".format(i)
                        val subtitleTr = "$franchise ikonik sahne #$i ($cefr)"
                        sceneBatch.add(
                            CatalogSceneEntity(
                                referenceId = refId,
                                sortOrder = i,
                                cefrRank = cefrRank,
                                cefrEstimate = cefr,
                                videoId = "dQw4w9WgXcQ",
                                title = title,
                                subtitleTr = subtitleTr,
                                channelName = "Official Studio",
                                channelUrl = "https://www.youtube.com/@studio",
                                watchUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=${(i % 120) + 5}s",
                                oEmbedVerifiedAt = "2026-12-13",
                                startSeconds = (i % 120) + 5,
                                endSeconds = (i % 120) + 25,
                                topic = "Sinema",
                                accent = "US",
                                transcriptLicenseState = "REFERENCE_ONLY_NO_TRANSCRIPT",
                                transcriptLicenseLabel = null,
                                transcriptAttribution = null,
                                transcriptSourceUrl = null,
                                linkedOfflineClipId = null,
                                originalStudyGuideTr = "Sahne #$i dinleme rehberi.",
                                listeningTipsJson = """["Doğal hızda dinle"]""",
                                cueCount = 0,
                                focusVocabCount = 1,
                                hasLicensedTranscript = 0,
                                searchText = "${title.lowercase()} ${subtitleTr.lowercase()} sinema ${cefr.lowercase()} courage",
                            ),
                        )
                        vocabBatch.add(
                            CatalogFocusVocabEntity(
                                referenceId = refId,
                                ordinal = 0,
                                term = "courage",
                                contextSentenceEn = "It takes courage to stand up.",
                                contextSentenceTr = "Ayağa kalkmak cesaret ister.",
                                cefrHint = cefr,
                                noteTr = "Cesaret",
                            ),
                        )
                    }
                    dao.insertScenes(sceneBatch)
                    dao.insertFocusVocab(vocabBatch)
                }
                dao.insertMeta(
                    listOf(
                        CatalogMetaEntity("schema_version", "1"),
                        CatalogMetaEntity("catalog_version", "10k-stress"),
                        CatalogMetaEntity("verified_at", "2026-12-13"),
                    ),
                )
                dao.rebuildFtsIndex()

                val repo = YouTubeCatalogRepository(scaleDb)

                // Benchmark indexed queries at 10,000 rows
                var summaryCount = 0
                val summaryMs = measureTimeMillis {
                    summaryCount = repo.getDeckSummary().totalCount
                }
                assertEquals(10_000, summaryCount)
                assertTrue("10,000-row summary should be fast (< 250ms in Robolectric), took ${summaryMs}ms", summaryMs < 250L)

                var deepWindowSize = 0
                val windowMs = measureTimeMillis {
                    val window = repo.getSceneWindow(cefr = null, centerOffset = 7_500, radius = 5)
                    deepWindowSize = window.scenesByOffset.size
                    assertEquals("scale_scene_07500", window.activeScene?.referenceId)
                }
                assertEquals(11, deepWindowSize)
                assertTrue("10,000-row deep offset window should be fast (< 250ms), took ${windowMs}ms", windowMs < 250L)

                var ftsCount = 0
                val ftsMs = measureTimeMillis {
                    val ftsPage = repo.getQueuePage(cefr = null, query = "Interstellar", limit = 40, offset = 0)
                    ftsCount = ftsPage.totalMatchingCount
                    assertEquals(40, ftsPage.items.size)
                    assertTrue(ftsPage.hasMore)
                }
                assertEquals(1_000, ftsCount)
                assertTrue("10,000-row FTS4 search should be fast (< 250ms), took ${ftsMs}ms", ftsMs < 250L)

                // Verify YouTubeFeedViewModel stays strictly constant-RAM over 10,000 scenes
                val feedVm = YouTubeFeedViewModel(
                    youtubeCatalogRepository = repo,
                    networkStatusProvider = fakeNetwork,
                    preferencesRepository = prefsRepo,
                    wordLookupService = lookupService,
                    savedLexiconRepository = savedLexiconRepository,
                    youTubePlayer = player,
                )
                val ready = withTimeout(5_000L) { feedVm.uiState.first { !it.isLoading && it.currentScene != null } }
                assertEquals(10_000, ready.totalSceneCount)
                assertEquals(10_000, ready.filteredSceneCount)
                assertTrue("Feed sliding window MUST stay <= 11 rows at 10,000 scenes", feedVm.windowSizeForTest() <= 11)
                assertTrue(
                    "Repository hydrated LRU cache MUST stay <= ${YouTubeCatalogRepository.MAX_HYDRATED_CACHE_SIZE} at 10,000 scenes",
                    repo.hydratedCacheSizeForTest() <= YouTubeCatalogRepository.MAX_HYDRATED_CACHE_SIZE,
                )

                // Deep jump to scene #7500 via indexed SQL offset
                feedVm.selectSceneById("scale_scene_07500", autoPlay = false)
                val jumped = withTimeout(5_000L) { feedVm.uiState.first { it.currentScene?.referenceId == "scale_scene_07500" } }
                assertEquals(7_500, jumped.activeIndex)
                assertTrue(feedVm.windowSizeForTest() <= 11)

                // Queue sheet paginates 40 -> 80 rows cleanly and searches FTS4
                feedVm.openQueueSheet()
                val qPage0 = withTimeout(5_000L) { feedVm.queueUiState.first { !it.isLoadingInitial && it.items.size == 40 } }
                assertEquals(10_000, qPage0.totalMatchingCount)
                assertTrue(qPage0.hasMore)

                feedVm.loadNextQueuePage()
                val qPage1 = withTimeout(5_000L) { feedVm.queueUiState.first { !it.isLoadingMore && it.items.size == 80 } }
                assertEquals(80, qPage1.items.size)
                assertEquals(10_000, qPage1.totalMatchingCount)

                feedVm.onQueueSearchQueryChanged("Interstellar")
                val qSearch = withTimeout(5_000L) {
                    feedVm.queueUiState.first {
                        it.searchQuery == "Interstellar" && !it.isLoadingInitial && it.totalMatchingCount == 1_000
                    }
                }
                assertEquals(40, qSearch.items.size)
                assertTrue(qSearch.items.all { it.title.contains("Interstellar") })

                // MainAppViewModel Discover YouTube pagination stays bounded too
                val mainVm = MainAppViewModel(
                    catalogRepository = PilotCatalogRepository(context),
                    youtubeCatalogRepository = repo,
                    networkStatusProvider = fakeNetwork,
                    progressRepository = StudyProgressRepository(sceneDb.sceneDao()),
                    savedLexiconRepository = savedLexiconRepository,
                    preferencesRepository = prefsRepo,
                )
                val mainReady = withTimeout(5_000L) { mainVm.uiState.first { it.totalYouTubeSceneCount == 10_000 } }
                assertEquals(listOf("A1", "A2", "B1", "B2", "C1", "C2"), mainReady.youtubeCefrLevels)

                mainVm.ensureDiscoverYouTubeLoaded()
                val discoverPage0 = withTimeout(5_000L) {
                    mainVm.discoverYouTubeState.first { !it.isLoadingInitial && it.items.size == 40 }
                }
                assertEquals(10_000, discoverPage0.totalMatchingCount)
                assertTrue(discoverPage0.hasMore)

                mainVm.loadMoreDiscoverYouTube()
                val discoverPage1 = withTimeout(5_000L) {
                    mainVm.discoverYouTubeState.first { !it.isLoadingMore && it.items.size == 80 }
                }
                assertEquals(80, discoverPage1.items.size)

                mainVm.onDiscoverYouTubeFilterChanged(query = "Avengers", level = "B2")
                val discoverFiltered = withTimeout(5_000L) {
                    mainVm.discoverYouTubeState.first {
                        it.searchQuery == "Avengers" && it.selectedLevel == "B2" && !it.isLoadingInitial && it.items.isNotEmpty()
                    }
                }
                assertTrue(discoverFiltered.items.all { it.cefrEstimate == "B2" && it.title.contains("Avengers") })

                // Reshuffle changes seed & order while preserving active filter
                val beforeSeed = discoverFiltered.shuffleSeed
                val beforeIds = discoverFiltered.items.map { it.referenceId }
                mainVm.reshuffleDiscover()
                val reshuffled = withTimeout(5_000L) {
                    mainVm.discoverYouTubeState.first {
                        it.shuffleSeed != beforeSeed && !it.isLoadingInitial && it.items.isNotEmpty()
                    }
                }
                assertTrue(reshuffled.items.all { it.cefrEstimate == "B2" && it.title.contains("Avengers") })
                assertNotEquals("reshuffleDiscover must produce a fresh order", beforeIds, reshuffled.items.map { it.referenceId })
                assertTrue(
                    "Hydrated LRU cache must remain strictly bounded <= 48 after all 10k operations",
                    repo.hydratedCacheSizeForTest() <= YouTubeCatalogRepository.MAX_HYDRATED_CACHE_SIZE,
                )
            } finally {
                player.release()
                scaleDb.close()
                dsScope.coroutineContext[Job]?.cancel()
                prefsFile.delete()
            }
        }
    }
}

private class ScaleTestNetworkProvider : NetworkStatusProvider {
    private val _isOnline = MutableStateFlow(true)
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()
    override fun checkNow(): Boolean = true
}
