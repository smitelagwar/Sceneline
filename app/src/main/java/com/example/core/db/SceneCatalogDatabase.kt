package com.example.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Pre-packaged read-only Room SQLite database for SceneLine's YouTube Scene Catalog.
 *
 * Scales to 10,000–100,000+ scenes with constant O(1) RAM and sub-10ms indexed queries
 * (cefrRank/sortOrder pagination + SQLite FTS4 unicode61 full-text search).
 *
 * Schema is versioned in `app/schemas/com.example.core.db.SceneCatalogDatabase/1.json`.
 * Destructive fallback migrations are strictly forbidden.
 */
@Database(
    entities = [
        CatalogSceneEntity::class,
        CatalogSceneFtsEntity::class,
        CatalogFocusVocabEntity::class,
        CatalogLicensedCueEntity::class,
        CatalogMetaEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class SceneCatalogDatabase : RoomDatabase() {
    abstract fun sceneCatalogDao(): SceneCatalogDao

    companion object {
        private val LEGACY_DATABASE_NAMES = listOf(
            "sceneline_catalog_v1.db",
            "sceneline_catalog_v2.db",
            "sceneline_catalog_v3.db",
            "sceneline_catalog_v4.db",
            "sceneline_catalog_v5.db",
            "sceneline_catalog_v6.db",
            "sceneline_catalog_v7.db",
            "sceneline_catalog_v8.db",
            "sceneline_catalog_v9.db",
            "sceneline_catalog_v10.db",
        )
        const val DATABASE_NAME = "sceneline_catalog_v11.db"
        const val ASSET_PATH = "catalog/sceneline_catalog.v11.db"

        fun create(context: Context): SceneCatalogDatabase {
            val appContext = context.applicationContext
            // Clean up legacy read-only v1..v10 asset caches on upgrade (zero user data lives here).
            for (legacyName in LEGACY_DATABASE_NAMES) {
                runCatching {
                    val legacyFile = appContext.getDatabasePath(legacyName)
                    if (legacyFile.exists()) {
                        appContext.deleteDatabase(legacyName)
                    }
                }
            }
            return Room.databaseBuilder(
                appContext,
                SceneCatalogDatabase::class.java,
                DATABASE_NAME,
            )
                .createFromAsset(ASSET_PATH)
                .addCallback(SqliteTurboPragmas.readOnlyCallback())
                .build()
        }

        fun createInMemoryForTest(context: Context): SceneCatalogDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                SceneCatalogDatabase::class.java,
            )
                .addCallback(SqliteTurboPragmas.readOnlyCallback())
                .allowMainThreadQueries()
                .build()
        }
    }
}
