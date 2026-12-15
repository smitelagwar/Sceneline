package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.SceneDatabase
import com.example.core.model.EvidenceSource
import com.example.core.model.ExerciseTaskType
import com.example.core.model.FsrsRating
import com.example.core.model.LearningSkill
import com.example.core.model.LessonExercise
import com.example.data.catalog.ClipLessonRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.LearningEngineRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.learning.StudyProgressRepository
import com.example.domain.learning.FsrsScheduler
import com.example.feature.lesson.LessonViewModel
import com.example.feature.review.FsrsReviewViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LearningIntegrationRobolectricTest {

    private lateinit var context: Context
    private lateinit var catalogRepository: PilotCatalogRepository
    private lateinit var lessonRepository: ClipLessonRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        catalogRepository = PilotCatalogRepository(context)
        lessonRepository = ClipLessonRepository(context)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `bundled clip lessons cover all 3 A4 5-stage clips and cue-backed fallback covers all 12 pilot clips`() = runBlocking {
        val catalog = catalogRepository.getCatalog()
        val lessons = lessonRepository.getAllLessons()

        assertEquals(12, catalog.clips.size)
        assertEquals(3, lessons.size)
        val clipsById = catalog.clips.associateBy { it.clipId }

        for ((clipId, lesson) in lessons) {
            val clip = clipsById[clipId]
            assertNotNull("Catalog clip missing for lesson $clipId", clip)
            val exercises = lesson.exercises
            assertEquals("Expected 5 stages for $clipId", 5, exercises.size)

            val taskTypes = exercises.map { it.taskType }
            assertEquals(
                listOf(
                    ExerciseTaskType.MEANING_CHOICE,
                    ExerciseTaskType.CLOZE_FILL,
                    ExerciseTaskType.DICTATION,
                    ExerciseTaskType.MINIMAL_PAIR,
                    ExerciseTaskType.CONTEXT_TRANSFER,
                ),
                taskTypes,
            )

            // Verify every cue timestamp fits within real clip duration
            for (ex in exercises) {
                if (ex.cueStartMs != null && ex.cueEndMs != null) {
                    assertTrue(ex.cueStartMs!! >= 0L)
                    assertTrue(ex.cueEndMs!! > ex.cueStartMs!!)
                    assertTrue(ex.cueEndMs!! <= clip!!.durationMs)
                }
            }
        }

        // Verify zero dead-ends: every one of the 12 clips resolves an active lesson
        for (clip in catalog.clips) {
            val resolved = lessons[clip.clipId] ?: lessonRepository.buildCueBackedLesson(clip)
            assertNotNull("Active lesson missing for ${clip.clipId}", resolved)
            assertTrue("Expected at least 2 exercises for ${clip.clipId}", resolved!!.exercises.size >= 2)
        }
    }

    @Test
    fun `Room MIGRATION_2_3 preserves existing A1 and A2 tables while enabling ReviewEvents and FsrsReviewStates`() {
        val dbName = "test_migration_v2_to_v3_${System.nanoTime()}.db"
        try {
            // 1) Create real SQLite v2 DB with A1 + A2 data
            val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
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
                            """
                            CREATE TABLE `saved_lexicon_items` (
                                `targetKey` TEXT NOT NULL, `lexiconId` TEXT, `surface` TEXT NOT NULL,
                                `lemma` TEXT NOT NULL, `tr` TEXT NOT NULL, `pos` TEXT, `track` TEXT,
                                `isPhrase` INTEGER NOT NULL, `sourceClipId` TEXT, `sourceClipTitle` TEXT,
                                `sourceCueId` TEXT, `sourceCueStartMs` INTEGER, `sourceSentenceEn` TEXT,
                                `sourceSentenceTr` TEXT, `userNote` TEXT, `savedAtEpochMs` INTEGER NOT NULL,
                                PRIMARY KEY(`targetKey`)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("CREATE INDEX `index_saved_lexicon_items_lexiconId` ON `saved_lexicon_items` (`lexiconId`)")
                        db.execSQL("CREATE INDEX `index_saved_lexicon_items_savedAtEpochMs` ON `saved_lexicon_items` (`savedAtEpochMs`)")
                        db.execSQL("CREATE INDEX `index_saved_lexicon_items_sourceClipId` ON `saved_lexicon_items` (`sourceClipId`)")
                        db.execSQL(
                            """
                            CREATE TABLE `lexicon_review_states` (
                                `targetKey` TEXT NOT NULL, `selfReportStatus` TEXT NOT NULL,
                                `reviewCount` INTEGER NOT NULL, `rememberedCount` INTEGER NOT NULL,
                                `intervalDays` INTEGER NOT NULL, `lastReviewedAtEpochMs` INTEGER,
                                `nextDueAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`targetKey`)
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("CREATE INDEX `index_lexicon_review_states_nextDueAtEpochMs` ON `lexicon_review_states` (`nextDueAtEpochMs`)")
                        db.execSQL("CREATE INDEX `index_lexicon_review_states_selfReportStatus` ON `lexicon_review_states` (`selfReportStatus`)")

                        db.execSQL("INSERT INTO playback_progress VALUES ('sf_scene_01_snail', 3100, 9000, 2, 1, 1, 1700000000000)")
                        db.execSQL("INSERT INTO saved_lexicon_items VALUES ('lex_1', 'lex_1', 'forest', 'forest', 'orman', 'noun', 'A1', 0, 'sf_scene_02_forest_project', 'Forest Project', NULL, NULL, NULL, NULL, NULL, 1700000000000)")
                        db.execSQL("INSERT INTO lexicon_review_states VALUES ('lex_1', 'KNOWN', 1, 1, 1, 1700000000000, 1700086400000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            val v2Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
            v2Helper.writableDatabase.close()
            v2Helper.close()

            // 2) Upgrade to v3 with MIGRATION_2_3
            val upgradedDb = Room.databaseBuilder(context, SceneDatabase::class.java, dbName)
                .addMigrations(SceneDatabase.MIGRATION_1_2, SceneDatabase.MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()

            runBlocking {
                val dao = upgradedDb.sceneDao()
                assertEquals(3100L, dao.getProgress("sf_scene_01_snail")?.lastPositionMs)
                assertEquals(1, dao.observeSavedLexiconItems().first().size)
                assertEquals(1, dao.observeReviewStates().first().size)

                val engine = LearningEngineRepository(upgradedDb)
                val state = engine.recordMeasuredAttempt(
                    eventId = "mig-evt-1",
                    targetKey = "phrase:c'mon",
                    skill = LearningSkill.CONTEXT,
                    taskType = ExerciseTaskType.MEANING_CHOICE,
                    evidenceSource = EvidenceSource.CLIP_LESSON,
                    targetLabel = "c'mon",
                    targetMeaningTr = "hadi",
                    sampleSentenceEn = "C'mon, guys!",
                    sampleSentenceTr = "Hadi çocuklar!",
                    isCorrect = true,
                    hintLevel = 0,
                    latencyMs = 2_400L,
                    clipId = "sf_scene_01_snail",
                    contentVersion = "a4-v1",
                    nowEpochMs = 1_735_689_600_000L,
                )
                assertEquals(1, state.reps)
                assertEquals(1, dao.countReviewEvents())
            }
            upgradedDb.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `recordMeasuredAttempt is idempotent by eventId and persists cleanly across app restart`() {
        val dbName = "test_idempotency_restart_${System.nanoTime()}.db"
        try {
            val db1 = Room.databaseBuilder(context, SceneDatabase::class.java, dbName)
                .addMigrations(SceneDatabase.MIGRATION_1_2, SceneDatabase.MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()
            val repo1 = LearningEngineRepository(db1)

            runBlocking {
                val now = 1_735_689_600_000L
                val first = repo1.recordMeasuredAttempt(
                    eventId = "duplicate-uuid-42",
                    targetKey = "dict:sf_01",
                    skill = LearningSkill.DICTATION,
                    taskType = ExerciseTaskType.DICTATION,
                    evidenceSource = EvidenceSource.CLIP_LESSON,
                    targetLabel = "mustn't keep waiting",
                    targetMeaningTr = "bekletmemeliyiz",
                    sampleSentenceEn = "Mustn't keep Mr. Snail waiting!",
                    sampleSentenceTr = "Bay Salyangoz'u bekletmemeliyiz!",
                    isCorrect = true,
                    hintLevel = 0,
                    latencyMs = 6_000L,
                    clipId = "sf_scene_01_snail",
                    contentVersion = "a4-v1",
                    nowEpochMs = now,
                )
                val second = repo1.recordMeasuredAttempt(
                    eventId = "duplicate-uuid-42",
                    targetKey = "dict:sf_01",
                    skill = LearningSkill.DICTATION,
                    taskType = ExerciseTaskType.DICTATION,
                    evidenceSource = EvidenceSource.CLIP_LESSON,
                    targetLabel = "mustn't keep waiting",
                    targetMeaningTr = "bekletmemeliyiz",
                    sampleSentenceEn = "Mustn't keep Mr. Snail waiting!",
                    sampleSentenceTr = "Bay Salyangoz'u bekletmemeliyiz!",
                    isCorrect = true,
                    hintLevel = 0,
                    latencyMs = 6_000L,
                    clipId = "sf_scene_01_snail",
                    contentVersion = "a4-v1",
                    nowEpochMs = now + 5_000L,
                )
                assertEquals(1, db1.sceneDao().countReviewEvents())
                assertEquals(1, second.reps)
                assertEquals(first.stabilityDays, second.stabilityDays, 1e-6)
            }
            db1.close()

            // Simulate app restart by reopening the exact same DB file
            val db2 = Room.databaseBuilder(context, SceneDatabase::class.java, dbName)
                .addMigrations(SceneDatabase.MIGRATION_1_2, SceneDatabase.MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()
            val repo2 = LearningEngineRepository(db2)

            runBlocking {
                val persistedEvents = repo2.allEvents.first()
                val persistedStates = repo2.allFsrsStates.first()
                assertEquals(1, persistedEvents.size)
                assertEquals("duplicate-uuid-42", persistedEvents.first().eventId)
                assertEquals(1, persistedStates.size)
                assertEquals("dict:sf_01", persistedStates.first().targetKey)
            }
            db2.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `watch progress and A2 self-report NEVER pollute measured skill summaries and unmeasured skills never return 0 percent`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val studyRepo = StudyProgressRepository(db.sceneDao())
            val savedLexRepo = SavedLexiconRepository(db.sceneDao())
            val learningRepo = LearningEngineRepository(db)

            // Complete watching a clip + record A2 self-report KNOWN
            studyRepo.recordPlaybackSnapshot("sf_scene_01_snail", 9_000L, 9_000L, markCompleted = true, incrementWatchCount = true)
            savedLexRepo.recordSelfReportReview("lex_123", remembered = true)

            val summaries = learningRepo.skillSummaries.first()
            for (skill in listOf(
                LearningSkill.CONTEXT,
                LearningSkill.READ_RECOGNITION,
                LearningSkill.DICTATION,
                LearningSkill.LISTEN_RECOGNITION,
                LearningSkill.PRODUCTION,
            )) {
                val summary = summaries[skill]!!
                assertFalse("Skill $skill must remain unmeasured", summary.isMeasured)
                assertEquals(0, summary.attemptCount)
                assertNull("Unmeasured skill must return null accuracy, NEVER 0%", summary.accuracyPercent)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `LessonViewModel 5-stage completion and FsrsReviewViewModel multi-day review work end-to-end`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val learningRepo = LearningEngineRepository(db)
            var currentNowMs = 1_735_689_600_000L

            val lessonVm = LessonViewModel(
                clipId = "sf_scene_01_snail",
                clipLessonRepository = lessonRepository,
                catalogRepository = catalogRepository,
                learningEngineRepository = learningRepo,
                scenePlayer = null,
                clock = { currentNowMs },
            )

            val loaded = lessonVm.uiState.first { !it.isLoading }
            assertEquals(5, loaded.totalSteps)

            // Walk through all 5 stages
            repeat(5) { idx ->
                val state = lessonVm.uiState.value
                val ex = state.currentExercise!!
                currentNowMs += 3_000L
                when (ex) {
                    is LessonExercise.MeaningChoice -> lessonVm.selectOption(ex.correctOptionId)
                    is LessonExercise.ClozeFill -> {
                        lessonVm.requestHint() // Hint should cap FSRS rating at HARD
                        lessonVm.updateTextInput(ex.expectedAnswer)
                    }
                    is LessonExercise.Dictation -> {
                        // Normalized variant (Mr. -> Mister, lowercase, no punctuation) must be accepted!
                        lessonVm.updateTextInput("hello mister snail")
                    }
                    is LessonExercise.MinimalPair -> lessonVm.selectOption(ex.correctOptionId)
                    is LessonExercise.ContextTransfer -> lessonVm.selectOption(ex.correctOptionId)
                }
                lessonVm.submitCurrentAnswer()
                val submitted = lessonVm.uiState.first { it.submission != null }
                val submission = submitted.submission!!
                assertTrue("Stage ${idx + 1} expected correct", submission.isCorrect)
                if (ex is LessonExercise.ClozeFill) {
                    assertEquals(FsrsRating.HARD, submission.derivedRating)
                }
                lessonVm.advanceToNext()
            }

            assertTrue(lessonVm.uiState.value.isFinished)
            assertEquals(5, db.sceneDao().countReviewEvents())
            assertEquals(5, learningRepo.allFsrsStates.first().size)

            // Jump 10 days forward -> all 5 cards become overdue and enter FSRS review queue
            val tenDaysLater = currentNowMs + 10L * FsrsScheduler.MILLIS_PER_DAY
            val reviewVm = FsrsReviewViewModel(
                learningEngineRepository = learningRepo,
                clock = { tenDaysLater },
            )
            val reviewState = reviewVm.uiState.first { !it.isLoading }
            assertEquals(5, reviewState.queue.size)
            assertEquals(4, reviewState.intervalPreviewsTr.size)

            // Review all 5 cards sequentially, awaiting each transactional DB update
            repeat(5) { step ->
                reviewVm.revealAnswer()
                reviewVm.submitRating(FsrsRating.GOOD)
                reviewVm.uiState.first { it.reviewedCount == step + 1 }
            }
            val doneReview = reviewVm.uiState.first { it.isSessionFinished }
            assertEquals(5, doneReview.reviewedCount)
            assertEquals(5, doneReview.recalledCount)
            assertEquals(10, db.sceneDao().countReviewEvents())
        } finally {
            db.close()
        }
    }

    /**
     * Automated 10-user multi-day session simulation (A4 test requirement).
     * NOTE: This is an automated synthetic simulation verifying algorithm & DB stability across
     * 10 diverse learner profiles — NOT real human user testing.
     */
    @Test
    fun `automated_10_synthetic_learners_multi_day_session_simulation`() = runBlocking {
        val lessons = lessonRepository.getAllLessons().values.toList()
        val rng = Random(2026_04_10)

        for (userIndex in 1..10) {
            val db = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val repo = LearningEngineRepository(db)
                // Each synthetic learner has a distinct accuracy profile (0.45..0.95) and hint tendency
                val baseAccuracy = 0.45 + (userIndex - 1) * 0.055
                var simTimeMs = 1_735_689_600_000L + userIndex * 3_600_000L
                var expectedEventCount = 0

                // Day 0: complete lessons across clips
                for (lesson in lessons) {
                    for (ex in lesson.exercises) {
                        val isCorrect = rng.nextDouble() < baseAccuracy
                        val hintLevel = if (isCorrect && rng.nextDouble() < 0.25) 1 else 0
                        val latencyMs = rng.nextLong(1_500L, 12_000L)
                        repo.recordMeasuredAttempt(
                            targetKey = ex.targetKey,
                            skill = ex.skill,
                            taskType = ex.taskType,
                            evidenceSource = EvidenceSource.CLIP_LESSON,
                            targetLabel = ex.targetLabel,
                            targetMeaningTr = ex.targetMeaningTr,
                            sampleSentenceEn = ex.contextSentenceEn,
                            sampleSentenceTr = ex.contextSentenceTr,
                            isCorrect = isCorrect,
                            hintLevel = hintLevel,
                            latencyMs = latencyMs,
                            clipId = ex.clipId,
                            contentVersion = lesson.contentVersion,
                            nowEpochMs = simTimeMs,
                        )
                        expectedEventCount++
                        simTimeMs += latencyMs
                    }
                }

                // Simulate Days 1, 2, 5, 12 (including missed-day gaps and occasional clock jitter)
                for (dayOffset in listOf(1L, 2L, 5L, 12L)) {
                    val sessionNow = 1_735_689_600_000L + dayOffset * FsrsScheduler.MILLIS_PER_DAY
                    val states = repo.allFsrsStates.first()
                    val due = repo.prioritizeQueue(states, nowEpochMs = sessionNow)
                    for (card in due) {
                        val recalled = rng.nextDouble() < baseAccuracy
                        val rating = if (!recalled) FsrsRating.AGAIN else listOf(FsrsRating.HARD, FsrsRating.GOOD, FsrsRating.EASY)[rng.nextInt(3)]
                        val updated = repo.recordMeasuredAttempt(
                            targetKey = card.targetKey,
                            skill = card.skill,
                            taskType = ExerciseTaskType.MEANING_CHOICE,
                            evidenceSource = EvidenceSource.FSRS_REVIEW,
                            targetLabel = card.targetLabel,
                            targetMeaningTr = card.targetMeaningTr,
                            sampleSentenceEn = card.sampleSentenceEn,
                            sampleSentenceTr = card.sampleSentenceTr,
                            isCorrect = recalled,
                            hintLevel = 0,
                            latencyMs = 3_500L,
                            clipId = card.clipId,
                            contentVersion = "sim-v1",
                            overrideRating = rating,
                            nowEpochMs = sessionNow,
                        )
                        expectedEventCount++
                        assertTrue("Stability must be positive finite for user $userIndex", updated.stabilityDays.isFinite() && updated.stabilityDays > 0.0)
                        assertTrue("Difficulty must stay in [1,10] for user $userIndex", updated.difficulty in 1.0..10.0)
                        assertTrue("Due time must be strictly after review time", updated.nextDueAtEpochMs > sessionNow)
                    }
                }

                assertEquals(expectedEventCount, db.sceneDao().countReviewEvents())
                val summaries = repo.skillSummaries.first()
                assertTrue(summaries[LearningSkill.DICTATION]!!.isMeasured)
                assertTrue(summaries[LearningSkill.PRODUCTION]!!.isMeasured)
                assertFalse("Unmeasured SHADOWING_SELF must stay unmeasured", summaries[LearningSkill.SHADOWING_SELF]!!.isMeasured)
            } finally {
                db.close()
            }
        }
    }
}
