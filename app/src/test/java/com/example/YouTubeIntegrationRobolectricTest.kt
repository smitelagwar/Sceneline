package com.example

import android.content.Context
import android.net.Uri
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.LexiconDatabase
import com.example.core.db.SceneCatalogDatabase
import com.example.core.db.SceneDatabase
import com.example.core.media.PlaybackPhase
import com.example.core.media.SceneMediaSource
import com.example.core.media.YouTubeScenePlayer
import com.example.core.model.MediaProvider
import com.example.core.model.SubtitleMode
import com.example.core.model.TranscriptLicenseState
import com.example.core.network.NetworkStatusProvider
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.lexicon.LexiconRepository
import com.example.domain.lexicon.WordLookupService
import com.example.domain.youtube.YouTubeErrorKind
import com.example.domain.youtube.YouTubeUrlValidator
import com.example.feature.youtube.SubtitleBackdropStyle
import com.example.feature.youtube.SubtitleTextScale
import com.example.feature.youtube.YouTubeFeedViewModel
import com.example.feature.youtube.YouTubeStudyViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YouTubeIntegrationRobolectricTest {

    private lateinit var context: Context
    private lateinit var sceneDb: SceneDatabase
    private lateinit var lexiconDb: LexiconDatabase
    private lateinit var catalogDb: SceneCatalogDatabase
    private lateinit var lexiconRepository: LexiconRepository
    private lateinit var lookupService: WordLookupService
    private lateinit var savedLexiconRepository: SavedLexiconRepository
    private lateinit var youtubeCatalogRepository: YouTubeCatalogRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        sceneDb = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        lexiconDb = LexiconDatabase.create(context)
        catalogDb = SceneCatalogDatabase.create(context)
        lexiconRepository = LexiconRepository(lexiconDb)
        lookupService = WordLookupService(lexiconRepository)
        savedLexiconRepository = SavedLexiconRepository(sceneDb.sceneDao())
        youtubeCatalogRepository = YouTubeCatalogRepository(catalogDb)
    }

    @After
    fun tearDown() {
        sceneDb.close()
        lexiconDb.close()
        catalogDb.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `verified YouTube reference catalog enforces strict videoIds, A1-C2 ordering, and 100 percent EN+TR subtitles with zero exceptions`() {
        runBlocking {
            val catalog = youtubeCatalogRepository.loadCatalog()
            assertTrue("Expected >= 950 fully subtitled EN+TR YouTube scenes, got ${catalog.clips.size}", catalog.clips.size >= 950)
            assertEquals("Expected exact 999 verified 100%-subtitled scenes", 999, catalog.clips.size)

            val flicksCinemaPack = catalog.clips.filter { it.referenceId.startsWith("yt_flk_") }
            assertEquals("Expected 87 verified Flicks cinema & cartoon clips", 87, flicksCinemaPack.size)
            assertTrue(
                "All Flicks cinema & cartoon clips must be crisp 3..13s windows",
                flicksCinemaPack.all { (it.endSeconds - it.startSeconds) in 3..13 },
            )
            assertTrue(
                "Flicks cinema & cartoon clips must span >= 15 distinct verified movies/cartoons/videos",
                flicksCinemaPack.map { it.videoId }.toSet().size >= 15,
            )

            val blockbusterPackV1 = catalog.clips.filter { it.referenceId.startsWith("yt_bb_") }
            assertEquals("Expected 114 live-verified v1 blockbuster movie, TV series & animation clips", 114, blockbusterPackV1.size)
            assertTrue(
                "All v1 blockbuster clips must be crisp 3..10s windows",
                blockbusterPackV1.all { (it.endSeconds - it.startSeconds) in 3..10 },
            )
            assertTrue(
                "v1 blockbuster clips must span >= 60 distinct verified YouTube videos, got ${blockbusterPackV1.map { it.videoId }.toSet().size}",
                blockbusterPackV1.map { it.videoId }.toSet().size >= 60,
            )

            val blockbusterPackV2 = catalog.clips.filter { it.referenceId.startsWith("yt_bb2_") }
            assertEquals("Expected 204 live-verified v2 mega-diversity movie, TV series, cartoon & anime clips", 204, blockbusterPackV2.size)
            assertTrue(
                "All v2 blockbuster clips must be crisp 3..10s windows",
                blockbusterPackV2.all { (it.endSeconds - it.startSeconds) in 3..10 },
            )
            assertTrue(
                "v2 blockbuster clips must span >= 90 distinct verified YouTube videos, got ${blockbusterPackV2.map { it.videoId }.toSet().size}",
                blockbusterPackV2.map { it.videoId }.toSet().size >= 90,
            )

            val verticalShortsPack = catalog.clips.filter { it.referenceId.startsWith("yt_vsh_") }
            assertEquals("Expected 78 verified 9:16 vertical YouTube Shorts clips", 78, verticalShortsPack.size)
            assertTrue(
                "Every yt_vsh_ clip MUST report isVerticalShort == true via /shorts/ watchUrl",
                verticalShortsPack.all { it.isVerticalShort },
            )
            assertTrue(
                "All vertical Shorts clips must be crisp 3..11s windows",
                verticalShortsPack.all { (it.endSeconds - it.startSeconds) in 3..11 },
            )
            assertTrue(
                "Vertical Shorts must span >= 45 distinct live-embeddable Shorts videos, got ${verticalShortsPack.map { it.videoId }.toSet().size}",
                verticalShortsPack.map { it.videoId }.toSet().size >= 45,
            )

            val licensedClips = catalog.clips.filter { it.transcriptLicenseState == TranscriptLicenseState.VERIFIED_OPEN_LICENSE }
            val referenceClips = catalog.clips.filter { it.transcriptLicenseState == TranscriptLicenseState.REFERENCE_ONLY_NO_TRANSCRIPT }
            assertEquals("ZERO unsubtitled scenes allowed in catalog (mandatory EN+TR red line)", 0, referenceClips.size)
            assertEquals("100% of scenes MUST have verified open-license EN+TR subtitles", catalog.clips.size, licensedClips.size)

            // Verify 100 newly curated 3-15s A1 clips exist with real EN+TR cues & wide channel diversity
            val curatedA1 = catalog.clips.filter { it.referenceId.startsWith("yt_a1_") }
            assertEquals("Expected 100 newly curated A1 clips", 100, curatedA1.size)
            assertTrue("All 100 curated A1 clips must be graded A1", curatedA1.all { it.cefrEstimate == "A1" })
            assertTrue(
                "All 100 curated A1 clips must be 3..15 seconds",
                curatedA1.all { (it.endSeconds - it.startSeconds) in 3..15 },
            )
            assertTrue(
                "Curated 100 A1 clips must span >= 60 distinct verified YouTube videos, got ${curatedA1.map { it.videoId }.toSet().size}",
                curatedA1.map { it.videoId }.toSet().size >= 60,
            )

            // Verify 100 newly curated 3-15s A2 clips exist with real EN+TR cues & wide channel diversity
            val curatedA2 = catalog.clips.filter { it.referenceId.startsWith("yt_a2_") }
            assertEquals("Expected 100 newly curated A2 clips", 100, curatedA2.size)
            assertTrue("All 100 curated A2 clips must be graded A2", curatedA2.all { it.cefrEstimate == "A2" })
            assertTrue(
                "All 100 curated A2 clips must be 3..15 seconds",
                curatedA2.all { (it.endSeconds - it.startSeconds) in 3..15 },
            )
            assertTrue(
                "Curated 100 A2 clips must span >= 60 distinct verified YouTube videos, got ${curatedA2.map { it.videoId }.toSet().size}",
                curatedA2.map { it.videoId }.toSet().size >= 60,
            )

            // Verify 100 newly curated 3-15s B1 clips exist with real EN+TR cues & wide channel diversity
            val curatedB1 = catalog.clips.filter { it.referenceId.startsWith("yt_b1_") }
            assertEquals("Expected 100 newly curated B1 clips", 100, curatedB1.size)
            assertTrue("All 100 curated B1 clips must be graded B1", curatedB1.all { it.cefrEstimate == "B1" })
            assertTrue(
                "All 100 curated B1 clips must be 3..15 seconds",
                curatedB1.all { (it.endSeconds - it.startSeconds) in 3..15 },
            )
            assertTrue(
                "Curated 100 B1 clips must span >= 55 distinct verified YouTube videos, got ${curatedB1.map { it.videoId }.toSet().size}",
                curatedB1.map { it.videoId }.toSet().size >= 55,
            )

            val uniqueIds = catalog.clips.map { it.referenceId }.toSet()
            assertEquals("All referenceIds must be unique", catalog.clips.size, uniqueIds.size)

            val distinctVideoIds = catalog.clips.map { it.videoId }.toSet()
            assertTrue("Expected >= 190 distinct live-verified open-license YouTube videos, got ${distinctVideoIds.size}", distinctVideoIds.size >= 190)

            // Core verified open-license cinema & TED-Ed works with paired EN+TR subtitles must all be represented
            val titlesLower = catalog.clips.map { "${it.title} ${it.subtitleTr}".lowercase() }
            for (film in listOf(
                "lord of the rings",
                "harry potter",
                "game of thrones",
                "friends",
                "the office",
                "shrek",
                "frozen",
                "star wars",
                "ted-ed",
                "sita sings the blues",
                "sintel",
            )) {
                assertTrue("Expected verified EN+TR source '$film' in catalog", titlesLower.any { it.contains(film) })
            }

            // Full A1 -> C2 CEFR progression strictly non-decreasing
            val cefrOrder = listOf("A1", "A2", "B1", "B2", "C1", "C2")
            val cefrLevels = catalog.clips.map { it.cefrEstimate }.toSet()
            assertTrue("Expected full A1–C2 CEFR spread, got $cefrLevels", cefrLevels.containsAll(cefrOrder))
            var prevRank = 0
            for (clip in catalog.clips) {
                val rank = cefrOrder.indexOf(clip.cefrEstimate.uppercase())
                assertTrue("Unknown CEFR level ${clip.cefrEstimate} on ${clip.referenceId}", rank >= 0)
                assertTrue(
                    "Catalog must be ordered A1->C2, but ${clip.referenceId} (${clip.cefrEstimate}) followed rank $prevRank",
                    rank >= prevRank,
                )
                prevRank = rank
            }

            val allCueIds = licensedClips.flatMap { clip -> clip.licensedCues.map { it.cueId } }
            assertEquals("All cueIds across catalog must be globally unique", allCueIds.size, allCueIds.toSet().size)
            assertTrue("Expected >= 700 real synced EN+TR cues across catalog, got ${allCueIds.size}", allCueIds.size >= 700)

            for (clip in catalog.clips) {
                assertEquals(MediaProvider.ONLINE_YOUTUBE, clip.provider)
                assertTrue("Valid 11-char videoId required for ${clip.referenceId}", YouTubeUrlValidator.isValidVideoId(clip.videoId))
                assertTrue(clip.endSeconds > clip.startSeconds)
                assertTrue(
                    "Unexpected watchUrl for ${clip.referenceId}: ${clip.watchUrl}",
                    if (clip.isVerticalShort) {
                        clip.watchUrl == "https://www.youtube.com/shorts/${clip.videoId}"
                    } else {
                        clip.watchUrl.startsWith("https://www.youtube.com/watch?v=${clip.videoId}")
                    },
                )
                assertTrue("Original study guide required", clip.originalStudyGuideTr.isNotBlank())
                assertTrue("Focus vocabulary linked to offline lexicon required", clip.focusVocab.isNotEmpty())
                assertEquals(TranscriptLicenseState.VERIFIED_OPEN_LICENSE, clip.transcriptLicenseState)
                assertTrue("Every scene MUST report hasLicensedTranscript == true (${clip.referenceId})", clip.hasLicensedTranscript)
                assertNotNull(clip.transcriptAttribution)
                assertNotNull(clip.transcriptSourceUrl)
                assertTrue("Every scene MUST carry synced EN+TR cues (${clip.referenceId})", clip.licensedCues.isNotEmpty())
                for (cue in clip.licensedCues) {
                    assertTrue("Cue endMs must exceed startMs for ${cue.cueId}", cue.endMs > cue.startMs)
                    assertTrue("Cue textEn must be non-blank for ${cue.cueId}", cue.textEn.isNotBlank())
                    assertTrue("Cue textTr must be non-blank for ${cue.cueId}", cue.textTr.isNotBlank())
                }
            }

            // O(1) lookup by ID returns exact scene
            val sampleId = catalog.clips.last().referenceId
            assertEquals(sampleId, youtubeCatalogRepository.getReferenceById(sampleId)?.referenceId)

            // Policy gate invariant: REFERENCE_ONLY_NO_TRANSCRIPT MUST never report hasLicensedTranscript == true
            val syntheticRefOnly = licensedClips.first().copy(
                transcriptLicenseState = TranscriptLicenseState.REFERENCE_ONLY_NO_TRANSCRIPT,
            )
            assertFalse(syntheticRefOnly.hasLicensedTranscript)
        }
    }

    @Test
    fun `YouTubeScenePlayer enforces WebView security hardening, non-offline capabilities, and zero caching`() {
        val player = YouTubeScenePlayer()
        val webView = WebView(context)
        player.attachWebView(webView)
        player.prepare(
            source = SceneMediaSource.YouTubeReference(
                clipId = "yt_sf_snail",
                videoId = "_cMxraX_5RE",
                startSeconds = 16,
                endSeconds = 26,
                hasLicensedTranscript = true,
            ),
            initialSpeed = 1.0f,
            autoPlay = false,
        )

        // Capabilities MUST stay strictly separated from offline Media3ScenePlayer
        assertFalse(player.capabilities.offlineCapable)
        assertFalse(player.capabilities.exactClipLoop)
        assertFalse(player.capabilities.wordTimingAvailable)
        assertTrue(player.capabilities.externalTranscriptAvailable)

        // Hardened WebView settings compatible with real-device YouTube MSE & programmatic Next/Replay
        val settings = webView.settings
        assertTrue(settings.javaScriptEnabled)
        assertTrue(settings.domStorageEnabled)
        assertFalse(settings.allowFileAccess)
        assertFalse(settings.allowContentAccess)
        assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, settings.mixedContentMode)
        assertEquals(WebSettings.LOAD_DEFAULT, settings.cacheMode)
        assertFalse(settings.mediaPlaybackRequiresUserGesture)
        // Must NOT force LAYER_TYPE_HARDWARE (allocates redundant FBO causing Chromium renderer code -1 crash)
        assertEquals(View.LAYER_TYPE_NONE, webView.layerType)

        // Exact cue loop must remain disabled on YouTube
        player.setCueLoop(com.example.core.media.CueLoopBounds("c1", 16800, 19100))
        assertNull(player.state.value.loopBounds)

        player.release()
    }

    @Test
    fun `YouTubeScenePlayer WebViewClient serves player HTML with HTTP 200 and never blocks main frame or YouTube subresources`() {
        val openedExternalUrls = mutableListOf<String>()
        val player = YouTubeScenePlayer(onOpenExternalUrl = { openedExternalUrls.add(it) })
        val webView = WebView(context)
        player.attachWebView(webView)
        player.prepare(
            source = SceneMediaSource.YouTubeReference(
                clipId = "yt_sf_snail",
                videoId = "_cMxraX_5RE",
                startSeconds = 16,
                endSeconds = 26,
                hasLicensedTranscript = true,
            ),
            initialSpeed = 1.0f,
            autoPlay = false,
        )
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val lastLoadedUrl = org.robolectric.Shadows.shadowOf(webView).lastLoadedUrl
        assertNotNull(lastLoadedUrl)
        assertTrue(
            "Expected WebView to load synthetic HTTPS player page, got $lastLoadedUrl",
            lastLoadedUrl!!.startsWith("${com.example.core.media.YouTubeIFrameHtmlBuilder.PLAYER_PAGE_URL}?v="),
        )

        val client = webView.webViewClient
        assertNotNull(client)

        // 1) Synthetic HTTPS player page MUST be served with HTTP 200 text/html (NEVER 403 or 204)
        val playerPageResp = client.shouldInterceptRequest(
            webView,
            fakeWebRequest(lastLoadedUrl, isMainFrame = true),
        )
        assertNotNull("Synthetic HTTPS player page must be intercepted in-memory", playerPageResp)
        assertEquals(200, playerPageResp!!.statusCode)
        assertEquals("text/html", playerPageResp.mimeType)
        assertEquals("strict-origin-when-cross-origin", playerPageResp.responseHeaders["Referrer-Policy"])
        val servedHtml = playerPageResp.data.bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertTrue(servedHtml.contains("window.onYouTubeIframeAPIReady"))
        assertTrue(servedHtml.contains("videoId: '_cMxraX_5RE'"))

        // 2) Favicon on synthetic origin returns 204 (zero DNS error)
        val faviconResp = client.shouldInterceptRequest(
            webView,
            fakeWebRequest("https://com.aistudio.sceneline.kxmrqv/favicon.ico", isMainFrame = false),
        )
        assertNotNull(faviconResp)
        assertEquals(204, faviconResp!!.statusCode)

        // 3) Defense-in-depth: main-frame data:text/html is NEVER blocked with 403
        val dataMainFrameResp = client.shouldInterceptRequest(
            webView,
            fakeWebRequest("data:text/html;charset=utf-8;base64,PGh0bWw+PC9odG1sPg==", isMainFrame = true),
        )
        assertNull("Main-frame data:text/html must never be intercepted with 403", dataMainFrameResp)

        // 4) Official YouTube/Google player & regional Turkey (google.com.tr) requests pass through (return null)
        val allowedUrls = listOf(
            "https://www.youtube.com/iframe_api",
            "https://www.youtube.com/embed/_cMxraX_5RE?enablejsapi=1&controls=1",
            "https://s.ytimg.com/yts/jsbin/player.js",
            "https://rr1---sn.googlevideo.com/videoplayback?id=123",
            "https://accounts.google.com.tr/RotateCookiesPage",
            "https://www.google.com.tr/pagead/1p-user-list/",
            "blob:https://www.youtube.com/12345678-1234-1234-1234-1234567890ab",
        )
        for (allowedUrl in allowedUrls) {
            val resp = client.shouldInterceptRequest(webView, fakeWebRequest(allowedUrl, isMainFrame = false))
            assertNull("Expected allowed YouTube resource to pass through unmodified: $allowedUrl", resp)
        }

        // 5) Untrusted hosts, cleartext HTTP, and subresource data:text/html stay strictly blocked with 403
        val blockedUrls = listOf(
            "https://evil.example.com/steal.js",
            "http://s.ytimg.com/yts/jsbin/player.js",
            "data:text/html,<script>alert(1)</script>",
        )
        for (blockedUrl in blockedUrls) {
            val resp = client.shouldInterceptRequest(webView, fakeWebRequest(blockedUrl, isMainFrame = false))
            assertNotNull("Expected blocked resource to return 403: $blockedUrl", resp)
            assertEquals("Expected HTTP 403 for $blockedUrl", 403, resp!!.statusCode)
        }

        // 6) Subframe (child iframe) navigations stay inside WebView; main-frame YouTube watch link opens externally
        assertFalse(
            client.shouldOverrideUrlLoading(
                webView,
                fakeWebRequest("https://www.youtube.com/embed/_cMxraX_5RE", isMainFrame = false),
            ),
        )
        assertFalse(
            client.shouldOverrideUrlLoading(
                webView,
                fakeWebRequest("https://accounts.google.com.tr/RotateCookiesPage", isMainFrame = false),
            ),
        )
        assertTrue(
            client.shouldOverrideUrlLoading(
                webView,
                fakeWebRequest("https://www.youtube.com/watch?v=_cMxraX_5RE", isMainFrame = true),
            ),
        )
        assertEquals(listOf("https://www.youtube.com/watch?v=_cMxraX_5RE"), openedExternalUrls)

        // Unsafe main-frame scheme is blocked without opening external browser
        assertTrue(
            client.shouldOverrideUrlLoading(
                webView,
                fakeWebRequest("javascript:alert(1)", isMainFrame = true),
            ),
        )
        assertEquals(1, openedExternalUrls.size)

        player.release()
    }

    @Test
    fun `YouTubeStudyViewModel handles offline start, reconnect, mid-stream drop, IFrame 101-150-153, and pause on background`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "a3_yt_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = false)

            val vm = YouTubeStudyViewModel(
                referenceId = "yt_sf_project",
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = YouTubeScenePlayer(),
            )

            // 1) Offline startup -> graceful OFFLINE fallback without crashing
            val offlineState = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.reference != null } }
            assertFalse(offlineState.isOnline)
            assertEquals(YouTubeErrorKind.OFFLINE, offlineState.playerError?.kind)
            assertEquals(PlaybackPhase.ERROR, offlineState.playerState.phase)

            // 2) Network restored -> retry loads official player cleanly
            fakeNetwork.setOnline(true)
            vm.retryLoad()
            val loadingState = withTimeout(5_000L) { vm.uiState.first { it.playerError == null && it.isOnline } }
            assertEquals(PlaybackPhase.LOADING, loadingState.playerState.phase)

            // 3) Bridge reports Ready -> Playing -> host goes to background -> pauses cleanly (NO background play)
            vm.simulatePlayerReadyForTest()
            vm.simulatePlayerStateForTest(1) // YT.PlayerState.PLAYING
            val playingState = withTimeout(5_000L) { vm.uiState.first { it.playerState.isPlaying } }
            assertTrue(playingState.playerState.isPlaying)

            vm.onHostPaused()
            val pausedState = withTimeout(5_000L) { vm.uiState.first { !it.playerState.isPlaying } }
            assertEquals(PlaybackPhase.PAUSED, pausedState.playerState.phase)

            // 4) Official IFrame errors 101, 150, 153 map accurately with external watch fallback
            vm.simulatePlayerErrorForTest(101)
            assertEquals(YouTubeErrorKind.EMBED_DISABLED_BY_OWNER, withTimeout(5_000L) { vm.uiState.first { it.playerError?.code == 101 } }.playerError?.kind)
            vm.simulatePlayerErrorForTest(150)
            assertEquals(YouTubeErrorKind.EMBED_DISABLED_BY_OWNER, withTimeout(5_000L) { vm.uiState.first { it.playerError?.code == 150 } }.playerError?.kind)
            vm.simulatePlayerErrorForTest(153)
            val err153 = withTimeout(5_000L) { vm.uiState.first { it.playerError?.code == 153 } }.playerError
            assertEquals(YouTubeErrorKind.PLAYER_CONFIGURATION_ERROR, err153?.kind)
            assertTrue(err153?.offerExternalWatchLink == true)

            // 5) Mid-session connectivity drop -> CONNECTION_LOST fallback
            vm.retryLoad()
            withTimeout(5_000L) { vm.uiState.first { it.playerError == null } }
            fakeNetwork.setOnline(false)
            val dropped = withTimeout(5_000L) { vm.uiState.first { it.playerError?.kind == YouTubeErrorKind.CONNECTION_LOST } }
            assertEquals(YouTubeErrorKind.CONNECTION_LOST, dropped.playerError?.kind)

            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTube reference focus vocab lookup works offline and native LICENSED_MEDIA catalog stays unaffected`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "a3_yt_vocab_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = false)

            // Opened while offline: verified Cosmos Laundromat scene
            val vm = YouTubeStudyViewModel(
                referenceId = "yt_cl_excuse_me",
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = YouTubeScenePlayer(),
            )
            val state = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.reference != null } }
            val ref = checkNotNull(state.reference)
            assertTrue(ref.hasLicensedTranscript)

            // Even offline, tapping focus vocab ("come on") resolves via our 9,452-entry offline lexicon & saves to Room
            val comeOnVocab = ref.focusVocab.first { it.term == "come on" }
            vm.onFocusVocabTapped(comeOnVocab)
            val withLookup = withTimeout(5_000L) { vm.uiState.first { it.activeLookup != null } }
            val lookup = checkNotNull(withLookup.activeLookup)
            assertTrue(lookup.result.found)
            assertTrue(lookup.result.isPhrase)

            vm.toggleSaveActiveLookup()
            val saved = withTimeout(5_000L) {
                vm.uiState.first { it.savedLexiconKeys.contains(lookup.result.targetKey) }
            }
            assertTrue(saved.savedLexiconKeys.contains(lookup.result.targetKey))

            // Verify native offline LICENSED_MEDIA catalog and lexicon remain 100% intact while offline
            val offlineCatalog = PilotCatalogRepository(context).getCatalog()
            assertEquals(12, offlineCatalog.clips.size)
            assertTrue(offlineCatalog.clips.all { it.provider == MediaProvider.LICENSED_MEDIA })
            assertEquals(9452, lexiconRepository.getIntegrityInfo().totalEntries)

            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTubeFeedViewModel streams 24 scenes sequentially with in-place switch, live cue sync, loop, auto-next, and word save`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "feed_yt_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = true)

            val player = YouTubeScenePlayer()
            val webView = WebView(context)
            val vm = YouTubeFeedViewModel(
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
            )
            vm.attachWebView(webView)

            val initial = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.currentScene != null } }
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val allClips = youtubeCatalogRepository.loadCatalog().clips
            assertTrue("Expected >= 140 fully subtitled scenes in feed", initial.totalSceneCount >= 140)
            assertEquals(allClips.size, initial.totalSceneCount)
            assertEquals(allClips.size, initial.filteredSceneCount)
            assertTrue("Sliding window must stay bounded in RAM (<= 11)", vm.windowSizeForTest() <= 11)
            assertEquals(listOf("A1", "A2", "B1", "B2", "C1", "C2"), initial.availableCefrLevels)
            assertEquals(0, initial.activeIndex)
            assertFalse(initial.hasPrevious)
            assertTrue(initial.hasNext)
            val firstScene = checkNotNull(initial.currentScene)
            val expectedSecondScene = allClips[1]
            assertTrue("Opening A1 scene should have full verified cues", firstScene.licensedCues.size >= 2)

            // Mark player ready and advance time to Cue #2 -> verifies live active subtitle sync
            vm.simulatePlayerReadyForTest()
            vm.simulatePlayerStateForTest(1) // PLAYING
            val secondCue = firstScene.licensedCues[1]
            vm.simulatePlayerTimeForTest((secondCue.startMs + 200L) / 1000.0, firstScene.segmentDurationSeconds.toDouble())
            val synced = withTimeout(5_000L) {
                vm.uiState.first { it.activeCues.any { cue -> cue.cueId == secondCue.cueId } }
            }
            assertTrue(synced.isShowingLiveActiveCue)
            assertEquals(secondCue.cueId, synced.primaryDisplayCue?.cueId)

            // Next scene switches in-place with forward direction (+1) & pre-warmed NLP cache
            vm.nextScene(autoPlay = true)
            val secondState = withTimeout(5_000L) { vm.uiState.first { it.activeIndex == 1 } }
            assertEquals(expectedSecondScene.referenceId, secondState.currentScene?.referenceId)
            assertTrue(secondState.hasPrevious)
            assertEquals(1, secondState.sceneTransitionDirection)
            assertTrue(secondState.sceneTransitionNonce >= 1)
            assertTrue(
                "In-place scene switch should be BUFFERING or fast same-video PLAYING, was ${secondState.playerState.phase}",
                secondState.playerState.phase == PlaybackPhase.BUFFERING || secondState.playerState.phase == PlaybackPhase.PLAYING,
            )

            // Previous scene returns to index 0 with backward direction (-1) & warm cached NLP map
            val firstCachedBeforeReturn = withTimeout(5_000L) {
                while (!vm.isSceneAnalysisCachedForTest(firstScene.referenceId)) {
                    kotlinx.coroutines.delay(15L)
                }
                true
            }
            assertTrue(firstCachedBeforeReturn)
            vm.previousScene(autoPlay = false)
            val backToFirst = withTimeout(5_000L) { vm.uiState.first { it.activeIndex == 0 } }
            assertEquals(firstScene.referenceId, backToFirst.currentScene?.referenceId)
            assertEquals(-1, backToFirst.sceneTransitionDirection)
            assertEquals(PlaybackPhase.READY, backToFirst.playerState.phase)
            assertTrue(backToFirst.analyzedByCueId.isNotEmpty())

            // Auto-advance is ON by default with a 3-second cancelable countdown -> confirm immediately via playUpNextNow()
            assertTrue(backToFirst.autoAdvance)
            vm.simulatePlayerStateForTest(1)
            withTimeout(5_000L) { vm.uiState.first { it.playerState.phase == PlaybackPhase.PLAYING } }
            vm.simulatePlayerStateForTest(0) // ENDED
            val countdownState = withTimeout(5_000L) { vm.uiState.first { it.upNextCountdown != null } }
            assertEquals(expectedSecondScene.referenceId, countdownState.upNextCountdown?.nextSceneId)
            assertEquals(YouTubeFeedViewModel.DEFAULT_UP_NEXT_COUNTDOWN_MS, countdownState.upNextCountdown?.totalMs)
            vm.playUpNextNow()
            val autoAdvanced = withTimeout(5_000L) { vm.uiState.first { it.activeIndex == 1 && it.upNextCountdown == null } }
            assertEquals(1, autoAdvanced.activeIndex)

            // Subtitle mode cycles EN_TR -> EN_ONLY -> OFF -> EN_TR
            assertEquals(SubtitleMode.EN_TR, autoAdvanced.subtitleMode)
            vm.cycleSubtitleMode()
            assertEquals(SubtitleMode.EN_ONLY, withTimeout(5_000L) { vm.uiState.first { it.subtitleMode == SubtitleMode.EN_ONLY } }.subtitleMode)
            vm.cycleSubtitleMode()
            assertEquals(SubtitleMode.OFF, withTimeout(5_000L) { vm.uiState.first { it.subtitleMode == SubtitleMode.OFF } }.subtitleMode)
            vm.cycleSubtitleMode()
            assertEquals(SubtitleMode.EN_TR, withTimeout(5_000L) { vm.uiState.first { it.subtitleMode == SubtitleMode.EN_TR } }.subtitleMode)

            // CEFR filter narrows queue to B1 scenes
            vm.selectCefrFilter("B1")
            val b1State = withTimeout(5_000L) { vm.uiState.first { it.selectedCefr == "B1" } }
            assertTrue(b1State.filteredSceneCount > 0)
            assertEquals("B1", b1State.currentScene?.cefrEstimate)

            // Tapping a word (cue or focus vocab) pauses playback & resolves offline lexicon
            vm.simulatePlayerStateForTest(1)
            val b1Current = checkNotNull(b1State.currentScene)
            if (b1Current.licensedCues.isNotEmpty()) {
                vm.onWordTappedInCue(b1Current.licensedCues.first(), wordIndex = 0)
            } else {
                vm.onFocusVocabTapped(b1Current.focusVocab.first())
            }
            val lookupState = withTimeout(5_000L) { vm.uiState.first { it.activeLookup != null } }
            assertEquals(PlaybackPhase.PAUSED, lookupState.playerState.phase)

            // Custom HUD controls: seekToPositionMs & seekByDeltaMs clamp strictly within active scene segment bounds
            val activeScene = checkNotNull(lookupState.currentScene)
            val segStartMs = activeScene.startSeconds * 1000L
            val segEndMs = activeScene.endSeconds * 1000L
            vm.seekToPositionMs(segStartMs + 2_000L)
            assertEquals(segStartMs + 2_000L, withTimeout(5_000L) { vm.uiState.first { it.playerState.positionMs == segStartMs + 2_000L } }.playerState.positionMs)
            vm.seekByDeltaMs(-99_000L)
            assertEquals(segStartMs, withTimeout(5_000L) { vm.uiState.first { it.playerState.positionMs == segStartMs } }.playerState.positionMs)
            vm.seekByDeltaMs(999_000L)
            assertEquals(segEndMs, withTimeout(5_000L) { vm.uiState.first { it.playerState.positionMs == segEndMs } }.playerState.positionMs)

            // Custom HUD togglePlayPause pauses cleanly when playing
            vm.simulatePlayerStateForTest(1)
            withTimeout(5_000L) { vm.uiState.first { it.playerState.isPlaying } }
            vm.togglePlayPause()
            assertEquals(PlaybackPhase.PAUSED, withTimeout(5_000L) { vm.uiState.first { it.playerState.phase == PlaybackPhase.PAUSED } }.playerState.phase)

            // Host background pause enforces zero hidden playback
            vm.simulatePlayerStateForTest(1)
            vm.onHostPaused()
            val pausedOnBg = withTimeout(5_000L) { vm.uiState.first { it.playerState.phase == PlaybackPhase.PAUSED } }
            assertFalse(pausedOnBg.playerState.isPlaying)

            vm.detachWebView(webView)
            player.release()
            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTubeFeedViewModel auto-recovers on reconnect, lets explicit Retry bypass false-offline, and surfaces API load diagnostics`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "feed_recover_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = false)

            val player = YouTubeScenePlayer()
            val vm = YouTubeFeedViewModel(
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
            )

            // 1) Starts offline -> shows OFFLINE error
            val offlineState = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.playerError != null } }
            assertEquals(YouTubeErrorKind.OFFLINE, offlineState.playerError?.kind)

            // 2) Even if ConnectivityManager falsely stays false, explicit Retry forces WebView connection attempt
            vm.retryLoad(forceAttempt = true)
            val forcedLoading = withTimeout(5_000L) { vm.uiState.first { it.playerError == null } }
            assertEquals(PlaybackPhase.LOADING, forcedLoading.playerState.phase)

            // 3) If iframe_api script genuinely fails to download, diagnostic error surfaces honestly
            player.onBridgeApiLoadError("youtube.com/iframe_api betiği indirilemedi")
            val apiErrorState = withTimeout(5_000L) { vm.uiState.first { it.playerError != null } }
            assertTrue(apiErrorState.playerError?.messageTr?.contains("iframe_api") == true)

            // 4) When ConnectivityManager transitions false -> true, feed auto-recovers without extra tap
            fakeNetwork.setOnline(true)
            val autoRecovered = withTimeout(5_000L) { vm.uiState.first { it.isOnline && it.playerError == null } }
            assertEquals(PlaybackPhase.LOADING, autoRecovered.playerState.phase)

            // 5) Pause + Resume keeps playback paused (no background auto-play) while unfreezing WebView
            vm.simulatePlayerReadyForTest()
            vm.simulatePlayerStateForTest(1) // PLAYING
            vm.onHostPaused()
            val paused = withTimeout(5_000L) { vm.uiState.first { it.playerState.phase == PlaybackPhase.PAUSED } }
            assertFalse(paused.playerState.isPlaying)
            vm.onHostResumed()
            assertFalse(vm.uiState.value.playerState.isPlaying)

            player.release()
            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTubeFeedViewModel supports sentence-to-sentence cue jumps, relative 0-00 clip timing, HD quality, mute, and subtitle styling`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "feed_cinema_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = true)

            val player = YouTubeScenePlayer()
            val vm = YouTubeFeedViewModel(
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
            )

            val initial = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.currentScene != null } }
            val allClips = youtubeCatalogRepository.loadCatalog().clips
            val licensedScene = allClips.first {
                it.referenceId != initial.currentScene?.referenceId &&
                    it.hasLicensedTranscript &&
                    it.licensedCues.size >= 3 &&
                    it.startSeconds > 0
            }
            assertTrue(initial.totalSceneCount >= 140)
            vm.selectSceneById(licensedScene.referenceId, autoPlay = false)
            val selected = withTimeout(5_000L) { vm.uiState.first { it.currentScene?.referenceId == licensedScene.referenceId } }
            val scene = checkNotNull(selected.currentScene)
            assertTrue("Target scene must have >= 3 cues", scene.licensedCues.size >= 3)
            val segStartMs = scene.startSeconds * 1_000L
            assertTrue("Test clip should have non-zero YouTube start offset", segStartMs > 0L)

            // Relative clip position starts at 0 ms (0:00), NOT raw YouTube offset (e.g. 16s)
            vm.simulatePlayerReadyForTest()
            vm.simulatePlayerTimeForTest(scene.startSeconds.toDouble(), (scene.endSeconds - scene.startSeconds).toDouble())
            val atStart = withTimeout(5_000L) { vm.uiState.first { it.playerState.positionMs == segStartMs } }
            assertEquals(0L, atStart.relativePositionMs)
            assertEquals(1, atStart.activeCueOrdinal)
            assertTrue(atStart.hasNextCue)

            // Jump to next spoken sentence -> seeks to Cue #2 cleanly
            val cue0 = scene.licensedCues[0]
            val cue1 = scene.licensedCues[1]
            vm.seekToPositionMs(cue0.startMs + 200L)
            withTimeout(5_000L) { vm.uiState.first { it.playerState.positionMs == cue0.startMs + 200L } }
            assertTrue(vm.jumpToNextCue())
            val atCue1 = withTimeout(5_000L) { vm.uiState.first { it.playerState.positionMs == cue1.startMs } }
            assertEquals(2, atCue1.activeCueOrdinal)

            // Jump to previous spoken sentence right after Cue #2 starts -> returns to Cue #1
            vm.jumpToPreviousCue()
            val backAtCue0 = withTimeout(5_000L) { vm.uiState.first { it.playerState.positionMs == cue0.startMs } }
            assertEquals(1, backAtCue0.activeCueOrdinal)

            // HD quality & mute telemetry sync cleanly
            vm.setPreferredQuality("hd1080")
            vm.simulatePlayerQualityForTest("hd1080", "hd1080,hd720,large,medium")
            val hdState = withTimeout(5_000L) { vm.uiState.first { it.activeQuality == "hd1080" } }
            assertEquals("hd1080", hdState.preferredQuality)
            assertEquals(listOf("hd1080", "hd720", "large", "medium"), hdState.availableQualities)

            vm.toggleMute()
            assertTrue(withTimeout(5_000L) { vm.uiState.first { it.isMuted } }.isMuted)
            vm.toggleMute()
            assertFalse(withTimeout(5_000L) { vm.uiState.first { !it.isMuted } }.isMuted)

            // Subtitle customization menu options update immediately
            vm.setSubtitleMode(SubtitleMode.EN_ONLY)
            vm.setSubtitleTextScale(SubtitleTextScale.LARGE)
            vm.setSubtitleBackdropStyle(SubtitleBackdropStyle.HIGH_CONTRAST)
            val styled = withTimeout(5_000L) {
                vm.uiState.first {
                    it.subtitleMode == SubtitleMode.EN_ONLY &&
                        it.subtitleTextScale == SubtitleTextScale.LARGE &&
                        it.subtitleBackdropStyle == SubtitleBackdropStyle.HIGH_CONTRAST
                }
            }
            assertEquals(SubtitleTextScale.LARGE, styled.subtitleTextScale)
            assertEquals(SubtitleBackdropStyle.HIGH_CONTRAST, styled.subtitleBackdropStyle)

            player.release()
            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTubeScenePlayer handles WebView onRenderProcessGone without crashing app, auto-recreates WebView, and falls back after repeated crashes`() {
        val player = YouTubeScenePlayer()
        val firstWebView = WebView(context)
        player.attachWebView(firstWebView)
        player.prepare(
            source = SceneMediaSource.YouTubeReference(
                clipId = "yt_sf_snail",
                videoId = "_cMxraX_5RE",
                startSeconds = 16,
                endSeconds = 26,
                hasLicensedTranscript = true,
            ),
            initialSpeed = 1.0f,
            autoPlay = true,
        )
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(0, player.webViewEpoch.value)

        @Suppress("DEPRECATION")
        val crashDetail = object : RenderProcessGoneDetail() {
            override fun didCrash(): Boolean = true
            override fun rendererPriorityAtExit(): Int = WebView.RENDERER_PRIORITY_IMPORTANT
        }

        // Crash #1: MUST return true (app stays alive), latch safe single-slot mode, and increment webViewEpoch 0 -> 1
        assertFalse(player.isSafeSingleSlotFallbackForTest())
        val handled1 = firstWebView.webViewClient.onRenderProcessGone(firstWebView, crashDetail)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue("onRenderProcessGone MUST return true to prevent Chromium from killing the app", handled1)
        assertTrue("Renderer crash must latch single-slot safe mode for replacement WebView", player.isSafeSingleSlotFallbackForTest())
        assertEquals(1, player.webViewEpoch.value)
        assertEquals(PlaybackPhase.LOADING, player.state.value.phase)
        assertNull(player.lastError.value)

        // New WebView attaches cleanly and serves safe single-slot HTML (MAX_POOL_SLOTS = 1, MAX_HOT_STANDBY = 0)
        val secondWebView = WebView(context)
        player.attachWebView(secondWebView)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val recoveryUrl = org.robolectric.Shadows.shadowOf(secondWebView).lastLoadedUrl
        assertNotNull(recoveryUrl)
        val recoveryResp = secondWebView.webViewClient.shouldInterceptRequest(
            secondWebView,
            fakeWebRequest(recoveryUrl!!, isMainFrame = true),
        )
        assertNotNull(recoveryResp)
        val recoveryHtml = recoveryResp!!.data.bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertTrue("Recovered WebView must run in safe single-slot mode", recoveryHtml.contains("MAX_POOL_SLOTS = 1"))
        assertTrue("Recovered WebView must disable hot standby decoders", recoveryHtml.contains("MAX_HOT_STANDBY = 0"))

        // Crash #2: still auto-recovers (epoch 1 -> 2)
        val handled2 = secondWebView.webViewClient.onRenderProcessGone(secondWebView, crashDetail)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(handled2)
        assertEquals(2, player.webViewEpoch.value)
        assertNull(player.lastError.value)

        // Crash #3: exceeds MAX_AUTO_RENDERER_RECOVERIES -> stops looping and surfaces honest recoverable error
        val thirdWebView = WebView(context)
        player.attachWebView(thirdWebView)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val handled3 = thirdWebView.webViewClient.onRenderProcessGone(thirdWebView, crashDetail)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(handled3)
        assertEquals(2, player.webViewEpoch.value)
        assertEquals(PlaybackPhase.ERROR, player.state.value.phase)
        assertNotNull(player.lastError.value)
        assertTrue(player.lastError.value!!.canRetryInApp)

        player.release()
    }

    @Test
    fun `WebViewHostContainer wraps WebView in FrameLayout, defers attach until window mount, and detaches on releaseHost`() {
        var attachCount = 0
        var detachCount = 0
        val container = com.example.feature.youtube.WebViewHostContainer(
            context = context,
            onAttachWebView = { attachCount += 1 },
            onDetachWebView = { detachCount += 1 },
        )
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        // While detached from any window, WebView MUST NOT start Chromium attach/loadUrl prematurely
        assertEquals(1, container.childCount)
        assertEquals(0, attachCount)
        assertEquals(0, detachCount)

        // Attach to a real Robolectric Activity window -> schedules attach cleanly on main looper
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java)
            .create()
            .start()
            .resume()
            .visible()
            .get()
        activity.setContentView(container)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(1, attachCount)
        assertEquals(0, detachCount)

        // Touch & focus isolation: prevents YouTube Mobile's center (||) pause overlay from firing on Compose gestures
        val tapEvent = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, 50f, 50f, 0)
        try {
            assertFalse("WebViewHostContainer must block touch dispatch into WebView", container.dispatchTouchEvent(tapEvent))
            assertTrue("WebViewHostContainer must intercept touch events", container.onInterceptTouchEvent(tapEvent))
        } finally {
            tapEvent.recycle()
        }
        assertFalse(container.webView.isClickable)
        assertFalse(container.webView.isLongClickable)
        assertFalse(container.webView.isFocusable)
        assertEquals(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS, container.descendantFocusability)

        // Release tears down container & invokes detach exactly once
        container.releaseHost()
        assertEquals(0, container.childCount)
        assertEquals(1, detachCount)
    }

    @Test
    fun `YouTubeFeedViewModel preloads previous 5 and next 5 scenes in proximity order for instant deck switching`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "feed_preload5_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = true)

            val player = YouTubeScenePlayer()
            val vm = YouTubeFeedViewModel(
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
            )

            val initial = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.currentScene != null } }
            val all = youtubeCatalogRepository.loadCatalog().clips
            assertTrue("Expected >= 140 scenes, got ${initial.totalSceneCount}", initial.totalSceneCount >= 140)
            assertTrue("Feed window must stay bounded in RAM (<= 11)", vm.windowSizeForTest() <= 11)

            // At index 0: preload window holds the next 5 scenes (+1..+5) plus pre-warmed upcomingRandomId
            val atStartWindowKeys = player.lastPreloadWindowForTest().map { it.sceneKey }
            val expectedStartNeighbors = listOf(
                all[1].referenceId, all[2].referenceId, all[3].referenceId, all[4].referenceId, all[5].referenceId,
            )
            assertTrue("Expected all +1..+5 neighbors in start preload window", atStartWindowKeys.containsAll(expectedStartNeighbors))
            assertEquals("+1 must be first preload slot", all[1].referenceId, atStartWindowKeys.first())
            val startRandomId = vm.peekUpcomingRandomSceneIdForTest()
            assertNotNull("Upcoming random scene must be prepared", startRandomId)
            assertTrue("Upcoming random scene must be pre-warmed in start preload window", atStartWindowKeys.contains(startRandomId))

            // Jump to a middle scene surrounded by ±5 neighbors (with at least one licensed-subtitle neighbor)
            val midIndex = (5..(all.lastIndex - 5)).first { idx ->
                ((idx - 5)..(idx + 5)).any { n -> n != idx && all[n].hasLicensedTranscript }
            }
            vm.simulatePlayerReadyForTest()
            vm.selectSceneById(all[midIndex].referenceId, autoPlay = true)
            withTimeout(5_000L) { vm.uiState.first { it.activeIndex == midIndex } }

            val midWindowKeys = player.lastPreloadWindowForTest().map { it.sceneKey }
            val expectedNeighbors = listOf(
                all[midIndex + 1].referenceId, all[midIndex - 1].referenceId,
                all[midIndex + 2].referenceId, all[midIndex - 2].referenceId,
                all[midIndex + 3].referenceId, all[midIndex - 3].referenceId,
                all[midIndex + 4].referenceId, all[midIndex - 4].referenceId,
                all[midIndex + 5].referenceId, all[midIndex - 5].referenceId,
            )
            val midRandomId = vm.peekUpcomingRandomSceneIdForTest()
            assertNotNull(midRandomId)
            assertTrue("Expected all ±5 neighbors (10 scenes) in preload window", midWindowKeys.containsAll(expectedNeighbors))
            assertTrue("Expected upcomingRandomId pre-warmed in preload window", midWindowKeys.contains(midRandomId))
            assertEquals("+1 must remain priority slot 0", all[midIndex + 1].referenceId, midWindowKeys[0])
            assertEquals("-1 must remain priority slot 1", all[midIndex - 1].referenceId, midWindowKeys[1])
            assertTrue("Window size must be 10 (random inside ±5) or 11 (random outside ±5)", midWindowKeys.size in 10..11)

            // Verify all surrounding licensed-subtitle scenes' NLP analyses pre-warm into RAM cache
            val licensedNeighborKeys = midWindowKeys.filter { key ->
                all.firstOrNull { it.referenceId == key }?.hasLicensedTranscript == true
            }
            assertTrue(licensedNeighborKeys.isNotEmpty())
            val allCached = withTimeout(5_000L) {
                while (!licensedNeighborKeys.all { vm.isSceneAnalysisCachedForTest(it) }) {
                    kotlinx.coroutines.delay(15L)
                }
                true
            }
            assertTrue(allCached)

            // Invalid videoIds passed directly to updatePreloadWindow are strictly filtered out
            player.updatePreloadWindow(
                listOf(
                    com.example.core.media.YouTubePreloadSpec("bad", "';alert(1);//", 0, 10),
                    com.example.core.media.YouTubePreloadSpec("good_scene", "_cMxraX_5RE", 17, 26),
                ),
            )
            assertEquals(1, player.lastPreloadWindowForTest().size)
            assertEquals("good_scene", player.lastPreloadWindowForTest().first().sceneKey)

            player.release()
            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTubeFeedViewModel randomScene jumps to pre-warmed scene without immediate repeat and refills cleanly`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "feed_random_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = true)

            val player = YouTubeScenePlayer()
            val vm = YouTubeFeedViewModel(
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
            )

            val initial = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.currentScene != null } }
            vm.simulatePlayerReadyForTest()
            val startId = checkNotNull(initial.currentScene).referenceId

            // Filter to B2 (25 verified subtitled scenes) and verify non-repeating pre-warmed shuffle jumps
            vm.selectCefrFilter("B2")
            val c2State = withTimeout(5_000L) { vm.uiState.first { it.selectedCefr == "B2" && it.currentScene != null } }
            assertTrue("Expected >= 20 B2 subtitled scenes, got ${c2State.filteredSceneCount}", c2State.filteredSceneCount >= 20)

            val visited = mutableListOf(checkNotNull(c2State.currentScene).referenceId)
            var lastNonce = c2State.sceneTransitionNonce
            repeat(12) {
                val expectedNext = withTimeout(5_000L) {
                    while (vm.peekUpcomingRandomSceneIdForTest() == null) {
                        kotlinx.coroutines.delay(10L)
                    }
                    checkNotNull(vm.peekUpcomingRandomSceneIdForTest())
                }
                withTimeout(5_000L) {
                    while (player.lastPreloadWindowForTest().none { it.sceneKey == expectedNext }) {
                        kotlinx.coroutines.delay(10L)
                    }
                }
                assertTrue(
                    "Upcoming random scene must already be in preload window before tap",
                    player.lastPreloadWindowForTest().any { it.sceneKey == expectedNext },
                )
                vm.randomScene(autoPlay = true)
                val nextState = withTimeout(5_000L) {
                    vm.uiState.first { it.sceneTransitionNonce > lastNonce }
                }
                lastNonce = nextState.sceneTransitionNonce
                val jumpedId = checkNotNull(nextState.currentScene).referenceId
                assertEquals("randomScene must open the pre-warmed upcoming random scene", expectedNext, jumpedId)
                assertTrue("randomScene must never immediately repeat the same scene", jumpedId != visited.last())
                visited.add(jumpedId)
            }
            // All 13 scenes visited (start + 12 random taps) must be unique within the bounded 64-ID history ring
            assertEquals(13, visited.toSet().size)
            assertTrue("Initial scene ID was non-empty", startId.isNotEmpty())

            player.release()
            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTubeScenePlayer deduplicates identical time updates and YouTubeFeedViewModel preserves cached filteredScenes and activeCues references`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "feed_perf_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = true)

            val player = YouTubeScenePlayer()
            val vm = YouTubeFeedViewModel(
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
            )

            val initial = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.currentScene != null } }
            val scene = checkNotNull(initial.currentScene)
            vm.simulatePlayerReadyForTest()
            vm.simulatePlayerStateForTest(1)

            // 1) Identical position+duration bridge tick MUST preserve the exact PlayerState instance (no redundant emission)
            val firstCue = scene.licensedCues.first()
            val cueMidSec = (firstCue.startMs + 100L) / 1000.0
            player.onBridgeTimeUpdate(cueMidSec, 10.0)
            val stateAfterFirstTick = player.state.value
            player.onBridgeTimeUpdate(cueMidSec, 10.0)
            assertTrue(
                "Duplicate time update should be deduplicated without allocating a new PlayerState",
                stateAfterFirstTick === player.state.value,
            )

            // 2) Advancing within the same cue keeps cached cefrCounts and activeCues references intact
            val uiAtTick1 = withTimeout(5_000L) { vm.uiState.first { it.activeCues.any { c -> c.cueId == firstCue.cueId } } }
            val cachedCefrCountsRef = uiAtTick1.cefrCounts
            val cachedActiveCuesRef = uiAtTick1.activeCues

            val cueMid2Ms = (firstCue.startMs + 250L).coerceAtMost(firstCue.endMs - 50L)
            vm.simulatePlayerTimeForTest(cueMid2Ms / 1000.0, 10.0)
            val uiAtTick2 = withTimeout(5_000L) { vm.uiState.first { it.playerState.positionMs == cueMid2Ms } }
            assertTrue("cefrCounts reference should stay cached across playback ticks", uiAtTick2.cefrCounts === cachedCefrCountsRef)
            assertTrue("activeCues reference should stay cached when active cue IDs are unchanged", uiAtTick2.activeCues === cachedActiveCuesRef)

            player.release()
            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTubeFeedViewModel runs 3s cancelable Up Next countdown, honors Cancel and word lookup auto-cancel, and restores 1-5x hold speed boost`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "feed_upnext_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = true)

            val player = YouTubeScenePlayer()
            val vm = YouTubeFeedViewModel(
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
                upNextCountdownMs = 260L,
                upNextTickMs = 25L,
            )

            val initial = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.currentScene != null } }
            val allClips = youtubeCatalogRepository.loadCatalog().clips
            assertTrue("Auto-advance with cancelable countdown must be enabled by default", initial.autoAdvance)
            assertEquals(0, initial.activeIndex)
            val firstScene = checkNotNull(initial.currentScene)
            val expectedSecondSceneId = allClips[1].referenceId

            // 1) Scene ends -> Up Next countdown appears; tapping Cancel keeps user on scene 0!
            vm.simulatePlayerReadyForTest()
            vm.simulatePlayerStateForTest(1) // PLAYING
            withTimeout(5_000L) { vm.uiState.first { it.playerState.phase == PlaybackPhase.PLAYING } }
            vm.simulatePlayerStateForTest(0) // ENDED
            val activeCountdown = withTimeout(5_000L) { vm.uiState.first { it.upNextCountdown != null } }
            assertEquals(expectedSecondSceneId, activeCountdown.upNextCountdown?.nextSceneId)

            vm.cancelUpNextCountdown()
            val afterCancel = withTimeout(5_000L) { vm.uiState.first { it.upNextCountdown == null } }
            kotlinx.coroutines.delay(350L)
            assertEquals("Cancelled countdown must keep user on scene 0", 0, vm.uiState.value.activeIndex)
            assertNull(afterCancel.upNextCountdown)

            // 2) Tapping a word during Up Next countdown automatically cancels countdown
            vm.simulatePlayerStateForTest(1)
            withTimeout(5_000L) { vm.uiState.first { it.playerState.phase == PlaybackPhase.PLAYING } }
            vm.simulatePlayerStateForTest(0)
            withTimeout(5_000L) { vm.uiState.first { it.upNextCountdown != null } }
            vm.onWordTappedInCue(firstScene.licensedCues.first(), wordIndex = 0)
            val afterWordTap = withTimeout(5_000L) { vm.uiState.first { it.activeLookup != null && it.upNextCountdown == null } }
            assertNull(afterWordTap.upNextCountdown)
            kotlinx.coroutines.delay(320L)
            assertEquals("Word lookup must prevent auto-advance", 0, vm.uiState.value.activeIndex)
            vm.dismissWordLookup(resumeIfWasPlaying = false)

            // 3) Letting countdown expire naturally auto-advances smoothly to scene 1
            vm.simulatePlayerStateForTest(1)
            withTimeout(5_000L) { vm.uiState.first { it.playerState.phase == PlaybackPhase.PLAYING } }
            vm.simulatePlayerStateForTest(0)
            val autoAdvanced = withTimeout(5_000L) { vm.uiState.first { it.activeIndex == 1 } }
            assertEquals(expectedSecondSceneId, autoAdvanced.currentScene?.referenceId)
            assertNull(autoAdvanced.upNextCountdown)

            // 4) Temporary press-and-hold 1.5x speed boost restores exact previous speed (0.75x) on release
            vm.setSpeed(0.75f)
            assertEquals(0.75f, withTimeout(5_000L) { vm.uiState.first { kotlin.math.abs(it.playerState.playbackSpeed - 0.75f) < 0.01f } }.playerState.playbackSpeed, 0.01f)
            vm.setTemporarySpeedBoost(true)
            assertEquals(1.5f, withTimeout(5_000L) { vm.uiState.first { kotlin.math.abs(it.playerState.playbackSpeed - 1.5f) < 0.01f } }.playerState.playbackSpeed, 0.01f)
            vm.setTemporarySpeedBoost(false)
            assertEquals(0.75f, withTimeout(5_000L) { vm.uiState.first { kotlin.math.abs(it.playerState.playbackSpeed - 0.75f) < 0.01f } }.playerState.playbackSpeed, 0.01f)

            // 5) Selecting a deep subtitled scene enables cue navigation and offline dictionary focus vocab lookup
            val deepScene = allClips.last { it.hasLicensedTranscript && it.focusVocab.isNotEmpty() && it.licensedCues.size >= 2 }
            vm.selectSceneById(deepScene.referenceId, autoPlay = true)
            val deepState = withTimeout(5_000L) { vm.uiState.first { it.currentScene?.referenceId == deepScene.referenceId } }
            assertTrue("Next cue control must stay usable on subtitled scenes", deepState.hasNextCue)
            assertTrue(vm.jumpToNextCue())
            vm.onFocusVocabTapped(deepScene.focusVocab.first())
            val vocabLookup = withTimeout(5_000L) { vm.uiState.first { it.activeLookup != null } }
            assertNotNull(vocabLookup.activeLookup)

            player.release()
            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `chromeUiState suppresses 10Hz mid-cue playback recompositions while playbackPositionMs tracks every tick`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "feed_chrome_iso_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val fakeNetwork = FakeNetworkStatusProvider(initialOnline = true)

            val player = YouTubeScenePlayer()
            val vm = YouTubeFeedViewModel(
                youtubeCatalogRepository = youtubeCatalogRepository,
                networkStatusProvider = fakeNetwork,
                preferencesRepository = prefsRepo,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
                youTubePlayer = player,
            )

            val initial = withTimeout(5_000L) { vm.chromeUiState.first { !it.isLoading && it.currentScene != null } }
            val scene = checkNotNull(initial.currentScene)
            val firstCue = scene.licensedCues.first()
            vm.simulatePlayerReadyForTest()
            vm.simulatePlayerStateForTest(1) // PLAYING

            val baseMs = firstCue.startMs + 60L
            val clipDurationSec = (scene.endSeconds + 10).toDouble()
            vm.simulatePlayerTimeForTest(baseMs / 1000.0, clipDurationSec)
            withTimeout(5_000L) {
                vm.chromeUiState.first {
                    it.playerState.phase == PlaybackPhase.PLAYING &&
                        it.activeCues.any { c -> c.cueId == firstCue.cueId } &&
                        it.analyzedByCueId.containsKey(firstCue.cueId)
                }
            }
            withTimeout(5_000L) { vm.playbackPositionMs.first { it == baseMs } }

            var chromeEmissions = 0
            val collectJob = launch {
                vm.chromeUiState.collect { chromeEmissions += 1 }
            }
            kotlinx.coroutines.delay(40L)
            val baselineEmissions = chromeEmissions

            // Simulate 20 rapid playback ticks strictly inside the SAME cue (staying clear of the 150ms cue-boundary guard band)
            val cueSpan = (firstCue.endMs - baseMs - 200L).coerceAtLeast(200L)
            var lastExpectedMs = baseMs
            for (step in 1..20) {
                val nextMs = baseMs + ((cueSpan * step) / 21L)
                lastExpectedMs = nextMs
                vm.simulatePlayerTimeForTest(nextMs / 1000.0, clipDurationSec)
            }
            withTimeout(5_000L) { vm.playbackPositionMs.first { it == lastExpectedMs } }
            kotlinx.coroutines.delay(50L)

            assertEquals(
                "chromeUiState MUST emit 0 times during 20 mid-cue playback position ticks",
                baselineEmissions,
                chromeEmissions,
            )

            collectJob.cancel()
            player.release()
            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }

    @Test
    fun `YouTubeScenePlayer retained WebView parks without destroying, releases Activity context, and reattaches cleanly`() {
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java)
            .create()
            .start()
            .resume()
            .visible()
            .get()
        val player = YouTubeScenePlayer()
        val source = SceneMediaSource.YouTubeReference(
            clipId = "yt_retained_test",
            videoId = "_cMxraX_5RE",
            startSeconds = 10,
            endSeconds = 20,
            hasLicensedTranscript = true,
        )
        player.prepare(source, initialSpeed = 1.0f, autoPlay = true)

        val firstWebView = player.acquireRetainedWebView(activity)
        assertTrue(player.hasRetainedWebViewForTest())
        player.attachWebView(firstWebView)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        player.onBridgeReady()
        player.onBridgeStateChanged(1) // PLAYING
        assertEquals(PlaybackPhase.PLAYING, player.state.value.phase)

        // Park on tab switch -> pauses playback, swaps MutableContextWrapper to applicationContext, keeps WebView alive
        player.parkRetainedWebView(firstWebView)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue("Parked WebView must stay retained for instant return", player.hasRetainedWebViewForTest())
        assertEquals("Parking WebView must pause active playback", PlaybackPhase.PAUSED, player.state.value.phase)
        val wrapper = firstWebView.context as android.content.MutableContextWrapper
        org.junit.Assert.assertSame(
            "Parked WebView MUST drop Activity context reference to prevent leaks",
            activity.applicationContext,
            wrapper.baseContext,
        )

        // Reacquire on returning to Feed tab -> exact same WebView instance, Activity context restored
        val secondWebView = player.acquireRetainedWebView(activity)
        org.junit.Assert.assertSame("Returning to feed tab must reuse the retained WebView instance", firstWebView, secondWebView)
        org.junit.Assert.assertSame(activity, wrapper.baseContext)

        // Full release destroys retained WebView cleanly
        player.release()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse("release() must tear down retained WebView", player.hasRetainedWebViewForTest())
    }

    @Test
    fun `YouTubePosterCache rejects invalid videoIds and stays non-blocking in Robolectric`() {
        assertNull(com.example.core.network.YouTubePosterCache.getCached("not-valid-id!!"))
        assertNull(com.example.core.network.YouTubePosterCache.getCached("_cMxraX_5RE"))
        com.example.core.network.YouTubePosterCache.prefetch(listOf("bad", "_cMxraX_5RE"))
        val fetched = runBlocking {
            com.example.core.network.YouTubePosterCache.getOrFetch("_cMxraX_5RE")
        }
        assertNull("Robolectric short-circuit avoids real network I/O during JVM tests", fetched)
    }
}

private class FakeNetworkStatusProvider(initialOnline: Boolean) : NetworkStatusProvider {
    private val _isOnline = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    override fun checkNow(): Boolean = _isOnline.value

    fun setOnline(online: Boolean) {
        _isOnline.value = online
    }
}

private fun fakeWebRequest(
    rawUrl: String,
    isMainFrame: Boolean,
): WebResourceRequest = object : WebResourceRequest {
    override fun getUrl(): Uri = Uri.parse(rawUrl)
    override fun isForMainFrame(): Boolean = isMainFrame
    override fun isRedirect(): Boolean = false
    override fun hasGesture(): Boolean = false
    override fun getMethod(): String = "GET"
    override fun getRequestHeaders(): MutableMap<String, String> = mutableMapOf()
}
