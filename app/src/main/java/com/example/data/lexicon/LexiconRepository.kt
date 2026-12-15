package com.example.data.lexicon

import androidx.sqlite.db.SimpleSQLiteQuery
import com.example.core.db.LexiconDatabase
import com.example.core.db.LexiconEntryEntity
import com.example.core.db.LexiconExampleEntity
import com.example.core.db.LexiconExpressionEntity
import com.example.core.db.LexiconSupplementalEntity
import com.example.core.model.LexiconEntry
import com.example.core.model.LexiconEntryDetail
import com.example.core.model.LexiconExample
import com.example.core.model.LexiconExpression
import com.example.core.model.LexiconIntegrityInfo
import com.example.core.model.LexiconTrack
import com.example.domain.lexicon.TextNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SupplementalLookupHit(
    val wordNorm: String,
    val kind: String,
    val tr: String,
    val pos: String?,
    val track: String?,
)

class LexiconRepository(
    private val database: LexiconDatabase,
) {
    private val dao = database.lexiconDao()

    suspend fun warmupSearchIndex() = withContext(Dispatchers.IO) {
        database.ensureFts5AcceleratorReady()
    }

    suspend fun getEntryDetail(entryId: String): LexiconEntryDetail? = withContext(Dispatchers.IO) {
        val entry = dao.getEntryById(entryId)?.toDomain() ?: return@withContext null
        val examples = dao.getExamplesForEntry(entryId).map { it.toDomain() }
        LexiconEntryDetail(entry = entry, examples = examples)
    }

    suspend fun getExamplesForEntry(entryId: String): List<LexiconExample> = withContext(Dispatchers.IO) {
        dao.getExamplesForEntry(entryId).map { it.toDomain() }
    }

    suspend fun findEntriesByNormalizedWords(norms: List<String>): List<LexiconEntry> = withContext(Dispatchers.IO) {
        val clean = norms.map { TextNormalizer.normalizeEnglish(it) }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return@withContext emptyList()
        dao.findEntriesByNormalizedWords(clean).map { it.toDomain() }
    }

    suspend fun findExpressionsByFirstWords(firstWords: List<String>): List<LexiconExpression> = withContext(Dispatchers.IO) {
        val clean = firstWords.map { TextNormalizer.normalizeEnglish(it) }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return@withContext emptyList()
        dao.findExpressionsByFirstWords(clean).map { it.toDomain() }
    }

    suspend fun findSupplementalByWords(norms: List<String>): List<SupplementalLookupHit> = withContext(Dispatchers.IO) {
        val clean = norms.map { TextNormalizer.normalizeEnglish(it) }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return@withContext emptyList()
        dao.findSupplementalByWords(clean).map { it.toDomain() }
    }

    /**
     * Searches the 9,452-entry lexicon using SQLite FTS5 BM25 ranking when supported
     * by the host SQLite build, falling back transparently to Room's `@Fts4` index.
     */
    suspend fun searchEntries(
        query: String,
        trackFilter: String? = null,
        limit: Int = 50,
    ): List<LexiconEntry> = withContext(Dispatchers.IO) {
        val normalizedTrack = trackFilter?.takeIf { it.isNotBlank() && it != "ALL" }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            val browsed = if (normalizedTrack != null) {
                dao.browseByTrack(normalizedTrack, limit, 0)
            } else {
                dao.browseAll(limit, 0)
            }
            return@withContext browsed.map { it.toDomain() }
        }

        database.ensureFts5AcceleratorReady()
        val ftsQuery = TextNormalizer.buildSafeFtsPrefixQuery(trimmed) ?: return@withContext emptyList()

        val rawHits: List<LexiconEntryEntity> = if (database.isFts5Enabled) {
            runCatching {
                val sql = buildString {
                    append(
                        """
                        SELECT e.*
                        FROM lexicon_entries_fts5 f
                        JOIN lexicon_entries e ON e.rowid = f.rowid
                        WHERE lexicon_entries_fts5 MATCH ?
                        """.trimIndent(),
                    )
                    if (normalizedTrack != null) {
                        append(" AND e.track = ?")
                    }
                    append(" ORDER BY bm25(lexicon_entries_fts5, 10.0, 8.0, 5.0, 4.0, 3.0, 1.0, 1.0) LIMIT ?")
                }
                val args: Array<Any> = if (normalizedTrack != null) {
                    arrayOf(ftsQuery, normalizedTrack, limit)
                } else {
                    arrayOf(ftsQuery, limit)
                }
                dao.searchEntriesRaw(SimpleSQLiteQuery(sql, args))
            }.getOrElse {
                queryFts4Fallback(ftsQuery, normalizedTrack, limit)
            }
        } else {
            queryFts4Fallback(ftsQuery, normalizedTrack, limit)
        }

        // Boost exact English or Turkish headword hits to the very top
        val enNorm = TextNormalizer.normalizeEnglish(trimmed)
        val trFolded = TextNormalizer.foldTurkishAscii(trimmed)
        rawHits
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<LexiconEntryEntity> { entity ->
                    when {
                        entity.wordClean == enNorm || entity.wordNorm == enNorm -> 100
                        entity.wordClean.startsWith(enNorm) -> 60
                        entity.trFolded.startsWith(trFolded) -> 45
                        else -> 0
                    }
                }.thenBy { LexiconTrack.priorityOf(it.track) },
            )
            .map { it.toDomain() }
    }

    private suspend fun queryFts4Fallback(
        ftsQuery: String,
        track: String?,
        limit: Int,
    ): List<LexiconEntryEntity> {
        return if (track != null) {
            dao.searchEntriesFts4ByTrack(ftsQuery, track, limit)
        } else {
            dao.searchEntriesFts4(ftsQuery, limit)
        }
    }

    suspend fun getIntegrityInfo(): LexiconIntegrityInfo = withContext(Dispatchers.IO) {
        database.ensureFts5AcceleratorReady()
        val meta = dao.getAllMetadata().associate { it.key to it.value }
        val tracks = dao.countEntriesByTrack().associate { it.track to it.count }
        LexiconIntegrityInfo(
            totalEntries = dao.countEntries(),
            uniqueIds = dao.countDistinctEntryIds(),
            totalExamples = dao.countExamples(),
            totalExpressions = dao.countExpressions(),
            totalSupplemental = dao.countSupplemental(),
            trackCounts = tracks,
            sourceCommit = meta["source_commit"].orEmpty(),
            sourceSha256 = meta["source_sha256"].orEmpty(),
            ftsEngine = if (database.isFts5Enabled) "SQLite FTS5 (BM25)" else "Room FTS4 (unicode61)",
        )
    }

    private fun LexiconEntryEntity.toDomain() = LexiconEntry(
        id = id,
        track = track,
        code = code,
        word = word,
        wordNorm = wordNorm,
        wordClean = wordClean,
        tr = tr,
        pos = pos,
        section = section,
        primaryExEn = primaryExEn,
        primaryExTr = primaryExTr,
        tip = tip,
        particle = particle,
        tags = tags,
    )

    private fun LexiconExampleEntity.toDomain() = LexiconExample(
        exampleId = exampleId,
        entryId = entryId,
        ordinal = ordinal,
        kind = kind,
        en = en,
        tr = tr,
        label = label,
        note = note,
        bad = bad,
        good = good,
    )

    private fun LexiconExpressionEntity.toDomain() = LexiconExpression(
        phraseKey = phraseKey,
        phrase = phrase,
        firstWord = firstWord,
        wordCount = wordCount,
        tr = tr,
        category = category,
        track = track,
        lexiconId = lexiconId,
        verbInflect = verbInflect,
        nounPlural = nounPlural,
        separable = separable,
        participleTr = participleTr,
        note = note,
        guardMode = guardMode,
    )

    private fun LexiconSupplementalEntity.toDomain() = SupplementalLookupHit(
        wordNorm = wordNorm,
        kind = kind,
        tr = tr,
        pos = pos,
        track = track,
    )
}
