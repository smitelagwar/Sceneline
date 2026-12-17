package com.example.core.db

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * Lightweight list projection for paginated Queue Sheet & Discover browsing.
 * Excludes heavy cues, study guides, and listening tips so scrolling 10,000+ scenes
 * uses constant memory.
 */
@Immutable
data class CatalogQueueRow(
    val referenceId: String,
    val sortOrder: Int,
    val videoId: String = "",
    val title: String,
    val subtitleTr: String,
    val channelName: String,
    val cefrEstimate: String,
    val startSeconds: Int,
    val endSeconds: Int,
    val accent: String,
    val topic: String,
    val cueCount: Int,
    val focusVocabCount: Int,
    val hasLicensedTranscript: Int,
) {
    val segmentDurationSeconds: Int
        get() = (endSeconds - startSeconds).coerceAtLeast(1)

    val hasLicensedTranscriptBool: Boolean
        get() = hasLicensedTranscript == 1
}

/**
 * Indexed CEFR level count tuple returned by a single GROUP BY query.
 */
data class CatalogCefrCountRow(
    val cefrEstimate: String,
    val cefrRank: Int,
    val sceneCount: Int,
)

/**
 * Lightweight cue-level projection for instant Context Chain ("Aynı Kalıbı Farklı Sahnelerde Duy") lookup.
 */
@Immutable
data class CatalogCuePhraseHit(
    val referenceId: String,
    val cueId: String,
    val ordinal: Int,
    val startMs: Long,
    val endMs: Long,
    val textEn: String,
    val textTr: String,
    val videoId: String,
    val title: String,
    val channelName: String,
    val cefrEstimate: String,
    val cefrRank: Int,
    val sortOrder: Int,
    val startSeconds: Int,
    val endSeconds: Int,
)

@Dao
interface SceneCatalogDao {

    @Query("SELECT * FROM catalog_meta")
    suspend fun getMetaAll(): List<CatalogMetaEntity>

    @Query("SELECT COUNT(*) FROM catalog_scenes")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM catalog_scenes WHERE cefrEstimate = :cefr")
    suspend fun countByCefr(cefr: String): Int

    @Query(
        """
        SELECT cefrEstimate, cefrRank, COUNT(*) AS sceneCount
        FROM catalog_scenes
        GROUP BY cefrEstimate, cefrRank
        ORDER BY cefrRank ASC
        """,
    )
    suspend fun getCefrCounts(): List<CatalogCefrCountRow>

    @Query("SELECT * FROM catalog_scenes WHERE referenceId = :referenceId LIMIT 1")
    suspend fun getSceneById(referenceId: String): CatalogSceneEntity?

    @Query("SELECT * FROM catalog_scenes WHERE referenceId IN (:referenceIds)")
    suspend fun getScenesByIds(referenceIds: List<String>): List<CatalogSceneEntity>

    @Query(
        """
        SELECT c.referenceId, c.cueId, c.ordinal, c.startMs, c.endMs, c.textEn, c.textTr,
               s.videoId, s.title, s.channelName, s.cefrEstimate, s.cefrRank, s.sortOrder,
               s.startSeconds, s.endSeconds
        FROM catalog_licensed_cues c
        INNER JOIN catalog_scenes s ON s.referenceId = c.referenceId
        WHERE LOWER(c.textEn) LIKE '%' || LOWER(:needle) || '%'
        ORDER BY s.cefrRank ASC, s.sortOrder ASC, c.ordinal ASC
        LIMIT :limit
        """,
    )
    suspend fun findCuePhraseCandidates(needle: String, limit: Int = 240): List<CatalogCuePhraseHit>

    @Query("SELECT COUNT(*) FROM catalog_scenes WHERE sortOrder < :sortOrder")
    suspend fun getOffsetInAll(sortOrder: Int): Int

    @Query("SELECT COUNT(*) FROM catalog_scenes WHERE cefrEstimate = :cefr AND sortOrder < :sortOrder")
    suspend fun getOffsetInCefr(cefr: String, sortOrder: Int): Int

    @Query("SELECT * FROM catalog_scenes ORDER BY sortOrder ASC LIMIT :limit OFFSET :offset")
    suspend fun getSceneWindowAll(limit: Int, offset: Int): List<CatalogSceneEntity>

    @Query(
        """
        SELECT * FROM catalog_scenes
        WHERE cefrEstimate = :cefr
        ORDER BY sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getSceneWindowByCefr(cefr: String, limit: Int, offset: Int): List<CatalogSceneEntity>

    @Query("SELECT referenceId FROM catalog_scenes ORDER BY sortOrder ASC LIMIT 1 OFFSET :offset")
    suspend fun getReferenceIdAtOffsetAll(offset: Int): String?

    @Query(
        """
        SELECT referenceId FROM catalog_scenes
        WHERE cefrEstimate = :cefr
        ORDER BY sortOrder ASC
        LIMIT 1 OFFSET :offset
        """,
    )
    suspend fun getReferenceIdAtOffsetByCefr(cefr: String, offset: Int): String?

    @Query(
        """
        SELECT * FROM catalog_focus_vocab
        WHERE referenceId IN (:referenceIds)
        ORDER BY referenceId ASC, ordinal ASC
        """,
    )
    suspend fun getFocusVocabForScenes(referenceIds: List<String>): List<CatalogFocusVocabEntity>

    @Query(
        """
        SELECT * FROM catalog_licensed_cues
        WHERE referenceId IN (:referenceIds)
        ORDER BY referenceId ASC, ordinal ASC
        """,
    )
    suspend fun getLicensedCuesForScenes(referenceIds: List<String>): List<CatalogLicensedCueEntity>

    // --- Paginated Queue & Discover Lightweight Projections ---

    @Query(
        """
        SELECT referenceId, sortOrder, videoId, title, subtitleTr, channelName, cefrEstimate,
               startSeconds, endSeconds, accent, topic, cueCount, focusVocabCount, hasLicensedTranscript
        FROM catalog_scenes
        ORDER BY sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getQueuePageAll(limit: Int, offset: Int): List<CatalogQueueRow>

    @Query(
        """
        SELECT referenceId, sortOrder, videoId, title, subtitleTr, channelName, cefrEstimate,
               startSeconds, endSeconds, accent, topic, cueCount, focusVocabCount, hasLicensedTranscript
        FROM catalog_scenes
        WHERE cefrEstimate = :cefr
        ORDER BY sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getQueuePageByCefr(cefr: String, limit: Int, offset: Int): List<CatalogQueueRow>

    @Query(
        """
        SELECT referenceId, sortOrder, videoId, title, subtitleTr, channelName, cefrEstimate,
               startSeconds, endSeconds, accent, topic, cueCount, focusVocabCount, hasLicensedTranscript
        FROM catalog_scenes
        ORDER BY (((sortOrder * :seedA) + :seedB) & 2147483647) ASC, sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getRandomQueuePageAll(seedA: Long, seedB: Long, limit: Int, offset: Int): List<CatalogQueueRow>

    @Query(
        """
        SELECT referenceId, sortOrder, videoId, title, subtitleTr, channelName, cefrEstimate,
               startSeconds, endSeconds, accent, topic, cueCount, focusVocabCount, hasLicensedTranscript
        FROM catalog_scenes
        WHERE cefrEstimate = :cefr
        ORDER BY (((sortOrder * :seedA) + :seedB) & 2147483647) ASC, sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getRandomQueuePageByCefr(
        cefr: String,
        seedA: Long,
        seedB: Long,
        limit: Int,
        offset: Int,
    ): List<CatalogQueueRow>

    @Query(
        """
        SELECT s.referenceId, s.sortOrder, s.videoId, s.title, s.subtitleTr, s.channelName, s.cefrEstimate,
               s.startSeconds, s.endSeconds, s.accent, s.topic, s.cueCount, s.focusVocabCount, s.hasLicensedTranscript
        FROM catalog_scenes s
        JOIN catalog_scenes_fts fts ON s.rowid = fts.docid
        WHERE catalog_scenes_fts MATCH :ftsQuery
        ORDER BY s.sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun searchQueueFtsAll(ftsQuery: String, limit: Int, offset: Int): List<CatalogQueueRow>

    @Query(
        """
        SELECT s.referenceId, s.sortOrder, s.videoId, s.title, s.subtitleTr, s.channelName, s.cefrEstimate,
               s.startSeconds, s.endSeconds, s.accent, s.topic, s.cueCount, s.focusVocabCount, s.hasLicensedTranscript
        FROM catalog_scenes s
        JOIN catalog_scenes_fts fts ON s.rowid = fts.docid
        WHERE catalog_scenes_fts MATCH :ftsQuery
          AND s.cefrEstimate = :cefr
        ORDER BY s.sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun searchQueueFtsByCefr(ftsQuery: String, cefr: String, limit: Int, offset: Int): List<CatalogQueueRow>

    @Query(
        """
        SELECT s.referenceId, s.sortOrder, s.videoId, s.title, s.subtitleTr, s.channelName, s.cefrEstimate,
               s.startSeconds, s.endSeconds, s.accent, s.topic, s.cueCount, s.focusVocabCount, s.hasLicensedTranscript
        FROM catalog_scenes s
        JOIN catalog_scenes_fts fts ON s.rowid = fts.docid
        WHERE catalog_scenes_fts MATCH :ftsQuery
        ORDER BY (((s.sortOrder * :seedA) + :seedB) & 2147483647) ASC, s.sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun searchRandomQueueFtsAll(
        ftsQuery: String,
        seedA: Long,
        seedB: Long,
        limit: Int,
        offset: Int,
    ): List<CatalogQueueRow>

    @Query(
        """
        SELECT s.referenceId, s.sortOrder, s.videoId, s.title, s.subtitleTr, s.channelName, s.cefrEstimate,
               s.startSeconds, s.endSeconds, s.accent, s.topic, s.cueCount, s.focusVocabCount, s.hasLicensedTranscript
        FROM catalog_scenes s
        JOIN catalog_scenes_fts fts ON s.rowid = fts.docid
        WHERE catalog_scenes_fts MATCH :ftsQuery
          AND s.cefrEstimate = :cefr
        ORDER BY (((s.sortOrder * :seedA) + :seedB) & 2147483647) ASC, s.sortOrder ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun searchRandomQueueFtsByCefr(
        ftsQuery: String,
        cefr: String,
        seedA: Long,
        seedB: Long,
        limit: Int,
        offset: Int,
    ): List<CatalogQueueRow>

    @Query(
        """
        SELECT COUNT(*)
        FROM catalog_scenes s
        JOIN catalog_scenes_fts fts ON s.rowid = fts.docid
        WHERE catalog_scenes_fts MATCH :ftsQuery
        """,
    )
    suspend fun countSearchQueueFtsAll(ftsQuery: String): Int

    @Query(
        """
        SELECT COUNT(*)
        FROM catalog_scenes s
        JOIN catalog_scenes_fts fts ON s.rowid = fts.docid
        WHERE catalog_scenes_fts MATCH :ftsQuery
          AND s.cefrEstimate = :cefr
        """,
    )
    suspend fun countSearchQueueFtsByCefr(ftsQuery: String, cefr: String): Int

    @Query(
        """
        SELECT referenceId, sortOrder, videoId, title, subtitleTr, channelName, cefrEstimate,
               startSeconds, endSeconds, accent, topic, cueCount, focusVocabCount, hasLicensedTranscript
        FROM catalog_scenes
        WHERE watchUrl LIKE '%/shorts/%'
        ORDER BY sortOrder ASC
        LIMIT :limit
        """,
    )
    suspend fun getVerticalShortsShowcase(limit: Int = 78): List<CatalogQueueRow>

    @Query(
        """
        SELECT referenceId, sortOrder, videoId, title, subtitleTr, channelName, cefrEstimate,
               startSeconds, endSeconds, accent, topic, cueCount, focusVocabCount, hasLicensedTranscript
        FROM catalog_scenes
        WHERE (referenceId LIKE 'yt_bb_%' OR referenceId LIKE 'yt_bb2_%' OR referenceId LIKE 'yt_flk_%')
          AND watchUrl NOT LIKE '%/shorts/%'
        ORDER BY sortOrder ASC
        LIMIT :limit
        """,
    )
    suspend fun getBlockbusterShowcase(limit: Int = 260): List<CatalogQueueRow>

    // --- Full Scan Helpers (compatibility / verification tests only) ---

    @Query("SELECT * FROM catalog_scenes ORDER BY sortOrder ASC")
    suspend fun getAllScenes(): List<CatalogSceneEntity>

    @Query("SELECT * FROM catalog_focus_vocab ORDER BY referenceId ASC, ordinal ASC")
    suspend fun getAllFocusVocab(): List<CatalogFocusVocabEntity>

    @Query("SELECT * FROM catalog_licensed_cues ORDER BY referenceId ASC, ordinal ASC")
    suspend fun getAllLicensedCues(): List<CatalogLicensedCueEntity>

    // --- Write Helpers (used by 10,000+ scene Robolectric scale tests & future local pack imports) ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScenes(scenes: List<CatalogSceneEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFocusVocab(items: List<CatalogFocusVocabEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLicensedCues(cues: List<CatalogLicensedCueEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeta(meta: List<CatalogMetaEntity>)

    @Query("INSERT INTO catalog_scenes_fts(catalog_scenes_fts) VALUES('rebuild')")
    suspend fun rebuildFtsIndex()
}
