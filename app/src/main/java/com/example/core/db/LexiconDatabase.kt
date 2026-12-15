package com.example.core.db

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.concurrent.atomic.AtomicBoolean

@Database(
    entities = [
        LexiconEntryEntity::class,
        LexiconEntryFtsEntity::class,
        LexiconExampleEntity::class,
        LexiconExpressionEntity::class,
        LexiconSupplementalEntity::class,
        LexiconMetaEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class LexiconDatabase : RoomDatabase() {
    abstract fun lexiconDao(): LexiconDao

    @Volatile
    var isFts5Enabled: Boolean = false
        private set

    private val fts5InitAttempted = AtomicBoolean(false)

    /**
     * Checks whether the host SQLite runtime supports FTS5 (`ENABLE_FTS5`) and builds
     * an external-content FTS5 index (`lexicon_entries_fts5`) with BM25 ranking once.
     * Devices without FTS5 fall back transparently to Room's `@Fts4` index.
     */
    fun ensureFts5AcceleratorReady() {
        if (!fts5InitAttempted.compareAndSet(false, true)) return
        val db = openHelper.writableDatabase
        try {
            val supportsFts5 = detectFts5Support(db)
            if (!supportsFts5) {
                isFts5Enabled = false
                return
            }
            val alreadyExists = db.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='lexicon_entries_fts5'",
            ).use { cursor -> cursor.moveToFirst() }

            if (!alreadyExists) {
                db.beginTransaction()
                try {
                    db.execSQL(
                        """
                        CREATE VIRTUAL TABLE IF NOT EXISTS lexicon_entries_fts5 USING fts5(
                            word,
                            wordNorm,
                            tr,
                            trNorm,
                            trFolded,
                            section,
                            tip,
                            content='lexicon_entries',
                            content_rowid='rowid',
                            tokenize='unicode61 remove_diacritics 2'
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "INSERT INTO lexicon_entries_fts5(lexicon_entries_fts5) VALUES('rebuild')",
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            isFts5Enabled = true
        } catch (t: Throwable) {
            Log.w(TAG, "FTS5 initialization unavailable; falling back to Room FTS4", t)
            isFts5Enabled = false
        }
    }

    private fun detectFts5Support(db: SupportSQLiteDatabase): Boolean {
        return runCatching {
            db.query("PRAGMA compile_options").use { cursor ->
                while (cursor.moveToNext()) {
                    val opt = cursor.getString(0) ?: continue
                    if (opt.equals("ENABLE_FTS5", ignoreCase = true)) {
                        return@use true
                    }
                }
                false
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "LexiconDatabase"
        const val DATABASE_NAME = "sceneline_lexicon_v1.db"
        const val ASSET_PATH = "lexicon/sceneline_lexicon.v1.db"

        fun create(context: Context): LexiconDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                LexiconDatabase::class.java,
                DATABASE_NAME,
            )
                .createFromAsset(ASSET_PATH)
                .addCallback(SqliteTurboPragmas.readOnlyCallback())
                .build()
    }
}
