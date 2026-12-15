package com.example.core.db

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Shared SQLite runtime PRAGMA tuning for SceneLine's Room databases.
 *
 * Uses `db.query("PRAGMA ...").use { it.moveToFirst() }` instead of `execSQL(...)` because
 * Android SQLite throws `SQLiteException` when `execSQL` is called with PRAGMAs that return a row
 * (`mmap_size`, `synchronous`, `temp_store`, `cache_size`). Every statement is safely guarded so
 * restricted OEM SQLite builds degrade cleanly without ever failing database open.
 */
object SqliteTurboPragmas {

    private const val READ_ONLY_MMAP_BYTES = 33_554_432L // 32 MB virtual mmap window
    private const val READ_ONLY_CACHE_KB = -4_000        // ~4 MB page cache in RAM
    private const val WRITABLE_CACHE_KB = -2_000         // ~2 MB page cache in RAM

    /**
     * Optimizes pre-packaged read-only asset databases ([SceneCatalogDatabase], [LexiconDatabase]):
     * - Memory-maps pages via OS page cache (`mmap_size = 32 MB`) to eliminate `read()` syscalls.
     * - Keeps FTS4/FTS5/ORDER BY temporary B-trees strictly in RAM (`temp_store = MEMORY`).
     * - Enlarges SQLite's hot page cache to 4 MB.
     */
    fun readOnlyCallback(): RoomDatabase.Callback = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            super.onOpen(db)
            applyReadOnly(db)
        }
    }

    /**
     * Optimizes writable user-study database ([SceneDatabase]):
     * - Paired with Room WAL mode, `synchronous = NORMAL` eliminates redundant fsync stalls while
     *   preserving crash durability on Android WAL journals.
     * - Keeps temporary sort/join B-trees in RAM (`temp_store = MEMORY`).
     */
    fun writableWalCallback(): RoomDatabase.Callback = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            super.onOpen(db)
            applyWritableWal(db)
        }
    }

    internal fun applyReadOnly(db: SupportSQLiteDatabase) {
        execPragma(db, "PRAGMA temp_store = MEMORY")
        execPragma(db, "PRAGMA mmap_size = $READ_ONLY_MMAP_BYTES")
        execPragma(db, "PRAGMA cache_size = $READ_ONLY_CACHE_KB")
    }

    internal fun applyWritableWal(db: SupportSQLiteDatabase) {
        execPragma(db, "PRAGMA synchronous = NORMAL")
        execPragma(db, "PRAGMA temp_store = MEMORY")
        execPragma(db, "PRAGMA cache_size = $WRITABLE_CACHE_KB")
    }

    internal fun queryIntPragma(db: SupportSQLiteDatabase, pragmaName: String): Int? = runCatching {
        db.query("PRAGMA $pragmaName").use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else null
        }
    }.getOrNull()

    private fun execPragma(db: SupportSQLiteDatabase, sql: String) {
        runCatching {
            db.query(sql).use { cursor -> cursor.moveToFirst() }
        }
    }
}
