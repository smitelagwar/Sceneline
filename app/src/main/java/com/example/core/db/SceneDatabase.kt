package com.example.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaybackProgressEntity::class,
        SavedCueEntity::class,
        SavedLexiconEntity::class,
        LexiconReviewStateEntity::class,
        ReviewEventEntity::class,
        FsrsReviewStateEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class SceneDatabase : RoomDatabase() {
    abstract fun sceneDao(): SceneDao

    companion object {
        const val DATABASE_NAME = "sceneline_study.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_lexicon_items` (
                        `targetKey` TEXT NOT NULL,
                        `lexiconId` TEXT,
                        `surface` TEXT NOT NULL,
                        `lemma` TEXT NOT NULL,
                        `tr` TEXT NOT NULL,
                        `pos` TEXT,
                        `track` TEXT,
                        `isPhrase` INTEGER NOT NULL,
                        `sourceClipId` TEXT,
                        `sourceClipTitle` TEXT,
                        `sourceCueId` TEXT,
                        `sourceCueStartMs` INTEGER,
                        `sourceSentenceEn` TEXT,
                        `sourceSentenceTr` TEXT,
                        `userNote` TEXT,
                        `savedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`targetKey`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_lexicon_items_lexiconId` ON `saved_lexicon_items` (`lexiconId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_lexicon_items_savedAtEpochMs` ON `saved_lexicon_items` (`savedAtEpochMs`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_lexicon_items_sourceClipId` ON `saved_lexicon_items` (`sourceClipId`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lexicon_review_states` (
                        `targetKey` TEXT NOT NULL,
                        `selfReportStatus` TEXT NOT NULL,
                        `reviewCount` INTEGER NOT NULL,
                        `rememberedCount` INTEGER NOT NULL,
                        `intervalDays` INTEGER NOT NULL,
                        `lastReviewedAtEpochMs` INTEGER,
                        `nextDueAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`targetKey`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_lexicon_review_states_nextDueAtEpochMs` ON `lexicon_review_states` (`nextDueAtEpochMs`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_lexicon_review_states_selfReportStatus` ON `lexicon_review_states` (`selfReportStatus`)",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `review_events` (
                        `eventId` TEXT NOT NULL,
                        `targetKey` TEXT NOT NULL,
                        `skill` TEXT NOT NULL,
                        `taskType` TEXT NOT NULL,
                        `evidenceSource` TEXT NOT NULL,
                        `isCorrect` INTEGER NOT NULL,
                        `hintLevel` INTEGER NOT NULL,
                        `rating` INTEGER NOT NULL,
                        `latencyMs` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `clipId` TEXT,
                        `contentVersion` TEXT NOT NULL,
                        PRIMARY KEY(`eventId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_events_targetKey` ON `review_events` (`targetKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_events_skill` ON `review_events` (`skill`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_events_createdAtEpochMs` ON `review_events` (`createdAtEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_events_clipId` ON `review_events` (`clipId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fsrs_review_states` (
                        `targetKey` TEXT NOT NULL,
                        `skill` TEXT NOT NULL,
                        `targetLabel` TEXT NOT NULL,
                        `targetMeaningTr` TEXT NOT NULL,
                        `sampleSentenceEn` TEXT,
                        `sampleSentenceTr` TEXT,
                        `clipId` TEXT,
                        `stabilityDays` REAL NOT NULL,
                        `difficulty` REAL NOT NULL,
                        `reps` INTEGER NOT NULL,
                        `lapses` INTEGER NOT NULL,
                        `cardState` TEXT NOT NULL,
                        `lastReviewedAtEpochMs` INTEGER,
                        `nextDueAtEpochMs` INTEGER NOT NULL,
                        `algorithmVersion` TEXT NOT NULL,
                        `lastEventId` TEXT,
                        PRIMARY KEY(`targetKey`, `skill`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fsrs_review_states_nextDueAtEpochMs` ON `fsrs_review_states` (`nextDueAtEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fsrs_review_states_skill` ON `fsrs_review_states` (`skill`)")
            }
        }

        fun create(context: Context): SceneDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                SceneDatabase::class.java,
                DATABASE_NAME,
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(SqliteTurboPragmas.writableWalCallback())
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
