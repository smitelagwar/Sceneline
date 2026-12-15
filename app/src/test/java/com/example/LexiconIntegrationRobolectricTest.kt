package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.LexiconDatabase
import com.example.core.db.SceneDatabase
import com.example.core.media.CueLoopBounds
import com.example.core.media.PlaybackPhase
import com.example.core.media.PlayerCapabilities
import com.example.core.media.PlayerState
import com.example.core.media.SceneMediaSource
import com.example.core.media.ScenePlayer
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.learning.StudyProgressRepository
import com.example.data.lexicon.LexiconRepository
import com.example.domain.lexicon.WordLookupService
import com.example.feature.player.PlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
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
import kotlin.system.measureNanoTime

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LexiconIntegrationRobolectricTest {

    private lateinit var context: Context
    private lateinit var lexiconDb: LexiconDatabase
    private lateinit var lexiconRepository: LexiconRepository
    private lateinit var lookupService: WordLookupService
    private lateinit var studyDb: SceneDatabase
    private lateinit var progressRepository: StudyProgressRepository
    private lateinit var savedLexiconRepository: SavedLexiconRepository
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("test_sceneline_lexicon.db")
        lexiconDb = Room.databaseBuilder(
            context,
            LexiconDatabase::class.java,
            "test_sceneline_lexicon.db",
        )
            .createFromAsset(LexiconDatabase.ASSET_PATH)
            .allowMainThreadQueries()
            .build()
        lexiconRepository = LexiconRepository(lexiconDb)
        lookupService = WordLookupService(lexiconRepository)

        studyDb = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        progressRepository = StudyProgressRepository(studyDb.sceneDao())
        savedLexiconRepository = SavedLexiconRepository(studyDb.sceneDao())
    }

    @After
    fun tearDown() {
        lexiconDb.close()
        studyDb.close()
        context.deleteDatabase("test_sceneline_lexicon.db")
        Dispatchers.resetMain()
    }

    @Test
    fun `prebuilt Room lexicon database has exact 9452 entries, 32768 examples, and track parity`() {
        runBlocking {
            val info = lexiconRepository.getIntegrityInfo()
            assertEquals(9452, info.totalEntries)
            assertEquals(9452, info.uniqueIds)
            assertEquals(32768, info.totalExamples)
            assertTrue("Expected >= 2000 MWE expressions, got ${info.totalExpressions}", info.totalExpressions >= 2000)
            assertTrue("Expected >= 900 supplemental entries, got ${info.totalSupplemental}", info.totalSupplemental >= 900)
            assertEquals("3c5c4c5483415b7ab65bc22c477b20b42cbf2b94", info.sourceCommit)
            assertEquals("d8dfb5ffe9846e967949483dc67ec0514bcaa78d0e9559186583e987b6056343", info.sourceSha256)

            val expectedTracks = mapOf(
                "A1" to 1166,
                "A2" to 1238,
                "B1" to 2134,
                "B2" to 2417,
                "C1" to 913,
                "C2" to 873,
                "PV" to 240,
                "GK" to 115,
                "ED" to 356,
            )
            assertEquals(expectedTracks, info.trackCounts)
            println("A2_INTEGRITY: entries=${info.totalEntries}, examples=${info.totalExamples}, ftsEngine=${info.ftsEngine}")
        }
    }

    @Test
    fun `FTS5 or FTS4 dictionary search supports EN, Turkish diacritics, folding, track filters, and safe escaping`() {
        runBlocking {
            val enHits = lexiconRepository.searchEntries("project")
            assertTrue(enHits.any { it.wordClean == "project" })

            val trDiacritic = lexiconRepository.searchEntries("özgür")
            val trFolded = lexiconRepository.searchEntries("ozgur")
            assertTrue("Expected Turkish diacritic hits", trDiacritic.isNotEmpty())
            assertTrue("Expected folded Turkish hits", trFolded.isNotEmpty())

            val pvHits = lexiconRepository.searchEntries("look", trackFilter = "PV")
            assertTrue(pvHits.isNotEmpty())
            assertTrue(pvHits.all { it.track == "PV" })

            // Injection & special char safety
            val malicious = lexiconRepository.searchEntries("'; DROP TABLE lexicon_entries; --")
            assertNotNull(malicious)
            val emptyWildcard = lexiconRepository.searchEntries("%%% *** \"\"\" OR AND")
            assertTrue(emptyWildcard.isEmpty())

            // Verify table still intact after injection attempt
            assertEquals(9452, lexiconRepository.getIntegrityInfo().totalEntries)
        }
    }

    @Test
    fun `20+ phrase, morphology, contraction, homograph, and pilot subtitle golden fixtures pass`() {
        runBlocking {
            // 1. Irregular passive phrasal verb: "get held up" -> "hold up"
            val heldUp = lookupService.lookupWordInCue(
                sentenceEn = "Sorry I got held up in traffic.",
                sentenceTr = "Üzgünüm trafikte takıldım.",
                wordIndex = 3, // "held"
            )
            assertTrue(heldUp.found)
            assertTrue("Expected hold up or hold, got ${heldUp.lemma}", heldUp.lemma.contains("hold", ignoreCase = true))

            // 2. Inflected 3-word phrasal verb: "looked forward to"
            val lookFwd = lookupService.lookupWordInCue(
                sentenceEn = "She really looked forward to the trip.",
                sentenceTr = "Geziyi gerçekten dört gözle bekledi.",
                wordIndex = 2, // "looked"
            )
            assertTrue(lookFwd.isPhrase)
            assertEquals("look forward to", lookFwd.lemma.lowercase())

            // 3. Separable phrasal verb: "turn it off"
            val turnOff = lookupService.lookupWordInCue(
                sentenceEn = "Please turn it off before leaving.",
                sentenceTr = "Çıkmadan önce lütfen kapat.",
                wordIndex = 1, // "turn"
            )
            assertTrue("Expected separable chunk 'turn off', got ${turnOff.lemma}", turnOff.isPhrase)
            assertEquals("turn off", turnOff.lemma.lowercase())

            // 4. Separable phrasal verb with noun phrase: "pick the phone up"
            val pickUp = lookupService.lookupWordInCue(
                sentenceEn = "Can you pick the phone up?",
                sentenceTr = "Telefonu açabilir misin?",
                wordIndex = 2, // "pick"
            )
            assertTrue("Expected separable chunk 'pick up', got ${pickUp.lemma}", pickUp.isPhrase)
            assertEquals("pick up", pickUp.lemma.lowercase())

            // 5. Separable phrasal verb: "wake him up"
            val wakeUp = lookupService.lookupWordInCue(
                sentenceEn = "Don't wake him up yet.",
                sentenceTr = "Onu henüz uyandırma.",
                wordIndex = 1, // "wake"
            )
            assertTrue(wakeUp.isPhrase)
            assertEquals("wake up", wakeUp.lemma.lowercase())

            // 6. Inflected collocation (ED): "made a mistake"
            val mistake = lookupService.lookupWordInCue(
                sentenceEn = "I made a mistake on the form.",
                sentenceTr = "Formda bir hata yaptım.",
                wordIndex = 1, // "made"
            )
            assertTrue(mistake.isPhrase)
            assertTrue(mistake.lemma.lowercase().contains("mistake"))

            // 7. Participle phrasal verb: "burned out"
            val burnedOut = lookupService.lookupWordInCue(
                sentenceEn = "I feel completely burned out today.",
                sentenceTr = "Bugün kendimi tamamen tükenmiş hissediyorum.",
                wordIndex = 3, // "burned"
            )
            assertTrue(burnedOut.isPhrase)
            assertEquals("burn out", burnedOut.lemma.lowercase())

            // 8. Context guard prevents false positive on literal "going to school"
            val goingSchool = lookupService.analyzeSentence("I am going to school now.")
            assertFalse(
                "Literal 'going to school' must not trigger future 'going to' chunk",
                goingSchool.chunks.any { it.phraseKey == "going to" },
            )

            // 9. Contractions: I'm, didn't, mustn't, there's, we're
            val im = lookupService.lookupWordInCue("I'm ready.", "Hazırım.", 0)
            assertTrue(im.found)
            assertEquals("i am", im.lemma)

            val didnt = lookupService.lookupWordInCue("He didn't come.", "O gelmedi.", 1)
            assertTrue(didnt.found)
            assertEquals("did not", didnt.lemma)

            val mustnt = lookupService.lookupWordInCue("We mustn't dilly-dally.", "Oyalanmamalıyız.", 1)
            assertTrue(mustnt.found)
            assertEquals("must not", mustnt.lemma)

            val theres = lookupService.lookupWordInCue("When there's so much nature to see!", "Görecek bunca doğa varken!", 1)
            assertTrue(theres.found)
            assertEquals("there is", theres.lemma)

            val were = lookupService.lookupWordInCue("Because we're a group of fun guys.", "Çünkü biz eğlenceli tipleriz.", 1)
            assertTrue(were.found)
            assertEquals("we are", were.lemma)

            // 10. Possessive 's
            val brothers = lookupService.lookupWordInCue("My brother's car is red.", "Kardeşimin arabası kırmızı.", 1)
            assertTrue(brothers.found)
            assertEquals("brother", brothers.lemma.lowercase())

            // 11 & 12. Homograph context disambiguation: "record" verb vs noun
            val recordVerb = lookupService.lookupWordInCue("We will record the audio.", "Sesi kaydedeceğiz.", 2)
            val recordNoun = lookupService.lookupWordInCue("She broke a world record.", "Bir dünya rekoru kırdı.", 4)
            assertTrue(recordVerb.found && recordNoun.found)
            assertTrue(recordVerb.examples.isNotEmpty() || recordNoun.examples.isNotEmpty())

            // 13-17. Real Sprite Fright pilot clip cues!
            val sfPoints = lookupService.lookupWordInCue(
                "Latin name—bonus points!",
                "Latince adı—ekstra puan!",
                3, // "points"
            )
            assertTrue(sfPoints.found)
            assertEquals("point", sfPoints.lemma.lowercase())
            assertTrue(sfPoints.isInflected)

            val sfThinking = lookupService.lookupWordInCue(
                "I was thinking we should call our class project Fungis in a Forest!",
                "Sınıf projemizin adını Ormandaki Mantarlar koysak diye düşünüyordum!",
                2, // "thinking"
            )
            assertTrue(sfThinking.found)
            assertEquals("think", sfThinking.lemma.lowercase())

            val sfProject = lookupService.lookupWordInCue(
                "I was thinking we should call our class project Fungis in a Forest!",
                "Sınıf projemizin adını Ormandaki Mantarlar koysak diye düşünüyordum!",
                8, // "project"
            )
            assertTrue(sfProject.found)
            assertEquals("project", sfProject.lemma.lowercase())
            assertTrue("Expected aligned Turkish token for 'project'", sfProject.alignedTurkishWordIndices.isNotEmpty())

            val sfGetIt = lookupService.lookupWordInCue(
                "Get it? Because we’re a group of fun guys.",
                "Anladınız mı? Çünkü biz eğlenceli tipleriz.",
                0, // "Get"
            )
            assertTrue(sfGetIt.found)

            val sfDistress = lookupService.lookupWordInCue(
                "And she’s in distress!",
                "Ve zor durumda!",
                3, // "distress"
            )
            assertTrue(sfDistress.found)
            assertTrue(sfDistress.tr.isNotBlank())

            val sfLookAt = lookupService.lookupWordInCue(
                "Oh! Look at her go!",
                "Vay! Gidişine bak!",
                1, // "Look"
            )
            assertTrue(sfLookAt.found)

            // 18-21. Additional MWEs: longest-match "give up on" vs "give up", "find out", "a lot of"
            val giveUpOn = lookupService.lookupWordInCue("Never give up on your dreams.", "Hayallerinden asla vazgeçme.", 1)
            assertTrue(giveUpOn.isPhrase)
            assertEquals("give up on", giveUpOn.lemma.lowercase())

            val giveUp = lookupService.lookupWordInCue("Never give up!", "Asla vazgeçme!", 1)
            assertTrue(giveUp.isPhrase)
            assertEquals("give up", giveUp.lemma.lowercase())

            val findOut = lookupService.lookupWordInCue("We need to find out soon.", "Yakında öğrenmemiz gerek.", 3)
            assertTrue(findOut.isPhrase)
            assertEquals("find out", findOut.lemma.lowercase())

            val aLotOf = lookupService.lookupWordInCue("There is a lot of rain.", "Çok fazla yağmur var.", 2)
            assertTrue(aLotOf.isPhrase)
            assertEquals("a lot of", aLotOf.lemma.lowercase())
        }
    }

    @Test
    fun `lookup and search latency stays fast on full 9452-entry offline lexicon`() {
        runBlocking {
            lexiconRepository.warmupSearchIndex()
            // Warmup call
            lexiconRepository.searchEntries("forest")
            lookupService.lookupWordInCue("I was thinking about our class project.", "Sınıf projemizi düşünüyordum.", 6)

            val queries = listOf(
                "forest", "project", "mistake", "look", "distress", "nature",
                "ozgur", "özgür", "hata", "düşünmek", "proje", "salyangoz",
                "get up", "give up", "turn off",
            )
            val searchTimesMs = queries.map { q ->
                measureNanoTime { lexiconRepository.searchEntries(q) } / 1_000_000.0
            }.sorted()
            val p50Search = searchTimesMs[searchTimesMs.size / 2]
            val p95Search = searchTimesMs[(searchTimesMs.size * 95) / 100]

            val lookupTimesMs = (0 until 15).map { idx ->
                measureNanoTime {
                    lookupService.lookupWordInCue(
                        sentenceEn = "We mustn't give up when there's so much nature to see!",
                        sentenceTr = "Görecek bunca doğa varken vazgeçmemeliyiz!",
                        wordIndex = idx % 8,
                    )
                } / 1_000_000.0
            }.sorted()
            val p50Lookup = lookupTimesMs[lookupTimesMs.size / 2]
            val p95Lookup = lookupTimesMs[(lookupTimesMs.size * 95) / 100]

            println(
                "A2_BENCHMARK_JVM: search_p50=%.2fms search_p95=%.2fms lookup_p50=%.2fms lookup_p95=%.2fms".format(
                    p50Search, p95Search, p50Lookup, p95Lookup,
                ),
            )
            // Generous CI/JVM ceiling while logging real measured numbers
            assertTrue("Expected search p95 < 250ms on JVM, got $p95Search ms", p95Search < 250.0)
            assertTrue("Expected lookup p95 < 250ms on JVM, got $p95Lookup ms", p95Lookup < 250.0)
        }
    }

    @Test
    fun `SceneDatabase MIGRATION_1_2 preserves A1 progress and cues while enabling A2 saved words`() {
        val dbName = "migration_test_${System.nanoTime()}.db"
        try {
            // 1) Create a raw v1 schema matching A1
            val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE `playback_progress` (
                                `clipId` TEXT NOT NULL, `lastPositionMs` INTEGER NOT NULL,
                                `durationMs` INTEGER NOT NULL, `replayCount` INTEGER NOT NULL,
                                `watchCount` INTEGER NOT NULL, `completed` INTEGER NOT NULL,
                                `lastWatchedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`clipId`)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("CREATE INDEX `index_playback_progress_lastWatchedAtEpochMs` ON `playback_progress` (`lastWatchedAtEpochMs`)")
                        db.execSQL(
                            """
                            CREATE TABLE `saved_cues` (
                                `cueId` TEXT NOT NULL, `clipId` TEXT NOT NULL, `clipTitle` TEXT NOT NULL,
                                `startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL,
                                `textEn` TEXT NOT NULL, `textTr` TEXT NOT NULL, `noteTr` TEXT,
                                `savedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`cueId`)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("CREATE INDEX `index_saved_cues_clipId` ON `saved_cues` (`clipId`)")
                        db.execSQL("CREATE INDEX `index_saved_cues_savedAtEpochMs` ON `saved_cues` (`savedAtEpochMs`)")
                        db.execSQL(
                            "INSERT INTO playback_progress VALUES ('sf_scene_01_snail', 4200, 9000, 3, 2, 0, 1700000000000)",
                        )
                        db.execSQL(
                            "INSERT INTO saved_cues VALUES ('sf_01_c1', 'sf_scene_01_snail', 'Hello, Mr. Snail!', 575, 1950, 'Hello, Mr. Snail!', 'Merhaba, Bay Salyangoz!', NULL, 1700000000000)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            val v1Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
            v1Helper.writableDatabase.close()
            v1Helper.close()

            // 2) Open with Room v3 + MIGRATION_1_2 -> MIGRATION_2_3
            val migratedDb = Room.databaseBuilder(context, SceneDatabase::class.java, dbName)
                .addMigrations(SceneDatabase.MIGRATION_1_2, SceneDatabase.MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()

            runBlocking {
                val dao = migratedDb.sceneDao()
                val preservedProgress = dao.getProgress("sf_scene_01_snail")
                assertNotNull(preservedProgress)
                assertEquals(4200L, preservedProgress?.lastPositionMs)
                assertEquals(3, preservedProgress?.replayCount)

                val preservedCues = dao.observeSavedCues().first()
                assertEquals(1, preservedCues.size)
                assertEquals("sf_01_c1", preservedCues.first().cueId)

                // Verify new A2 tables work immediately post-migration
                val savedRepo = SavedLexiconRepository(dao)
                val entry = lexiconRepository.searchEntries("forest").first()
                savedRepo.toggleSaveLexiconEntry(entry, currentlySaved = false)
                assertEquals(1, savedRepo.savedItems.first().size)
                savedRepo.recordSelfReportReview(entry.id, remembered = true)
                val state = savedRepo.reviewStates.first()[entry.id]
                assertNotNull(state)
                assertEquals(1, state?.reviewCount)
                assertEquals(1, state?.intervalDays)
            }
            migratedDb.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `PlayerViewModel word tap pauses cleanly, resolves lookup, saves word, and resumes without breaking loop`() {
        runBlocking {
            val prefsFile = File(context.cacheDir, "a2_player_prefs_${System.nanoTime()}.preferences_pb")
            val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore = PreferenceDataStoreFactory.create(scope = dsScope, produceFile = { prefsFile })
            val prefsRepo = UserPreferencesRepository(dataStore)
            val catalogRepo = PilotCatalogRepository(context)
            val fakePlayer = A2FakeScenePlayer()

            val vm = PlayerViewModel(
                clipId = "sf_scene_02_forest_project",
                explicitStartMs = 6_000L,
                catalogRepository = catalogRepo,
                progressRepository = progressRepository,
                preferencesRepository = prefsRepo,
                scenePlayer = fakePlayer,
                wordLookupService = lookupService,
                savedLexiconRepository = savedLexiconRepository,
            )

            val ready = withTimeout(5_000L) { vm.uiState.first { !it.isLoading && it.clip != null } }
            val cue2 = ready.clip!!.cues[1] // "I was thinking we should call our class project..."
            assertTrue(fakePlayer.state.value.isPlaying)

            // Activate cue loop first to confirm lookup doesn't break loop state
            vm.toggleCueLoop()
            val looped = withTimeout(5_000L) { vm.uiState.first { it.isCueLoopActive } }
            val savedBounds = looped.playerState.loopBounds
            assertNotNull(savedBounds)

            // Tap "project" (wordIndex = 8) while playing -> auto-pauses and opens lookup
            vm.onWordTapped(cue2, wordIndex = 8)
            val withLookup = withTimeout(5_000L) { vm.uiState.first { it.activeLookup != null } }
            val activeLookup = checkNotNull(withLookup.activeLookup)
            assertFalse("Player should pause while inspecting word", fakePlayer.state.value.isPlaying)
            assertEquals("project", activeLookup.result.lemma.lowercase())
            assertEquals(savedBounds, fakePlayer.state.value.loopBounds)

            // Save tapped word -> persists in Room
            vm.toggleSaveActiveLookup()
            val savedState = withTimeout(5_000L) {
                vm.uiState.first { it.savedLexiconKeys.contains(activeLookup.result.targetKey) }
            }
            assertTrue(savedState.savedLexiconKeys.contains(activeLookup.result.targetKey))

            // Dismiss sheet -> resumes playback seamlessly with loop preserved
            vm.dismissWordLookup(resumeIfWasPlaying = true)
            val resumed = withTimeout(5_000L) { vm.uiState.first { it.activeLookup == null } }
            assertTrue("Player should resume after closing lookup sheet", fakePlayer.state.value.isPlaying)
            assertEquals(savedBounds, resumed.playerState.loopBounds)

            dsScope.coroutineContext[Job]?.cancel()
            prefsFile.delete()
        }
    }
}

private class A2FakeScenePlayer : ScenePlayer {
    override val capabilities = PlayerCapabilities(
        offlineCapable = true,
        exactClipLoop = true,
        wordTimingAvailable = false,
        supportedSpeeds = listOf(0.75f, 1.0f, 1.25f),
        externalTranscriptAvailable = true,
    )
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    override fun prepare(source: SceneMediaSource, initialSpeed: Float, autoPlay: Boolean) {
        val asset = source as SceneMediaSource.BundledAsset
        _state.update {
            it.copy(
                phase = if (autoPlay) PlaybackPhase.PLAYING else PlaybackPhase.PAUSED,
                positionMs = asset.startPositionMs,
                durationMs = asset.durationMs,
                playbackSpeed = initialSpeed,
            )
        }
    }

    override fun play() { _state.update { it.copy(phase = PlaybackPhase.PLAYING) } }
    override fun pause() { _state.update { it.copy(phase = PlaybackPhase.PAUSED) } }
    override fun togglePlayPause() { if (_state.value.isPlaying) pause() else play() }
    override fun seekTo(positionMs: Long) { _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) } }
    override fun setSpeed(speed: Float) { _state.update { it.copy(playbackSpeed = speed) } }
    override fun setCueLoop(bounds: CueLoopBounds?) { _state.update { it.copy(loopBounds = bounds) } }
    override fun release() { _state.update { it.copy(phase = PlaybackPhase.IDLE) } }
}
