package com.example.core.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery

data class TrackCountTuple(
    val track: String,
    val count: Int,
)

@Dao
interface LexiconDao {
    @Query("SELECT * FROM lexicon_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: String): LexiconEntryEntity?

    @Query("SELECT * FROM lexicon_entries WHERE wordNorm IN (:norms) OR wordClean IN (:norms)")
    suspend fun findEntriesByNormalizedWords(norms: List<String>): List<LexiconEntryEntity>

    @Query("SELECT * FROM lexicon_entries WHERE track = :track ORDER BY id ASC LIMIT :limit OFFSET :offset")
    suspend fun browseByTrack(track: String, limit: Int, offset: Int): List<LexiconEntryEntity>

    @Query("SELECT * FROM lexicon_entries ORDER BY id ASC LIMIT :limit OFFSET :offset")
    suspend fun browseAll(limit: Int, offset: Int): List<LexiconEntryEntity>

    @Query("SELECT * FROM lexicon_examples WHERE entryId = :entryId ORDER BY ordinal ASC")
    suspend fun getExamplesForEntry(entryId: String): List<LexiconExampleEntity>

    @Query("SELECT * FROM lexicon_expressions WHERE firstWord IN (:firstWords)")
    suspend fun findExpressionsByFirstWords(firstWords: List<String>): List<LexiconExpressionEntity>

    @Query("SELECT * FROM lexicon_expressions WHERE phraseKey = :phraseKey LIMIT 5")
    suspend fun findExpressionsByPhraseKey(phraseKey: String): List<LexiconExpressionEntity>

    @Query("SELECT * FROM lexicon_supplemental WHERE wordNorm IN (:norms)")
    suspend fun findSupplementalByWords(norms: List<String>): List<LexiconSupplementalEntity>

    @Query(
        """
        SELECT lexicon_entries.*
        FROM lexicon_entries
        JOIN lexicon_entries_fts ON lexicon_entries.rowid = lexicon_entries_fts.docid
        WHERE lexicon_entries_fts MATCH :ftsQuery
        LIMIT :limit
        """,
    )
    suspend fun searchEntriesFts4(ftsQuery: String, limit: Int): List<LexiconEntryEntity>

    @Query(
        """
        SELECT lexicon_entries.*
        FROM lexicon_entries
        JOIN lexicon_entries_fts ON lexicon_entries.rowid = lexicon_entries_fts.docid
        WHERE lexicon_entries_fts MATCH :ftsQuery AND lexicon_entries.track = :track
        LIMIT :limit
        """,
    )
    suspend fun searchEntriesFts4ByTrack(
        ftsQuery: String,
        track: String,
        limit: Int,
    ): List<LexiconEntryEntity>

    @RawQuery
    suspend fun searchEntriesRaw(query: SupportSQLiteQuery): List<LexiconEntryEntity>

    @Query("SELECT COUNT(*) FROM lexicon_entries")
    suspend fun countEntries(): Int

    @Query("SELECT COUNT(DISTINCT id) FROM lexicon_entries")
    suspend fun countDistinctEntryIds(): Int

    @Query("SELECT COUNT(*) FROM lexicon_examples")
    suspend fun countExamples(): Int

    @Query("SELECT COUNT(*) FROM lexicon_expressions")
    suspend fun countExpressions(): Int

    @Query("SELECT COUNT(*) FROM lexicon_supplemental")
    suspend fun countSupplemental(): Int

    @Query("SELECT track, COUNT(*) AS count FROM lexicon_entries GROUP BY track")
    suspend fun countEntriesByTrack(): List<TrackCountTuple>

    @Query("SELECT * FROM lexicon_meta")
    suspend fun getAllMetadata(): List<LexiconMetaEntity>
}
