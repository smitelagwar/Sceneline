package com.example.data.learning

import com.example.core.db.LexiconReviewStateEntity
import com.example.core.db.SavedLexiconEntity
import com.example.core.db.SceneDao
import com.example.core.model.LexiconEntry
import com.example.core.model.LexiconReviewState
import com.example.core.model.SavedLexiconItem
import com.example.core.model.SceneClip
import com.example.core.model.SceneCue
import com.example.core.model.SelfReportStatus
import com.example.core.model.WordLookupResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SavedLexiconRepository(
    private val dao: SceneDao,
) {
    val savedItems: Flow<List<SavedLexiconItem>> = dao.observeSavedLexiconItems().map { list ->
        list.map { it.toDomain() }
    }

    val savedKeys: Flow<Set<String>> = dao.observeSavedLexiconKeys().map { it.toSet() }

    val reviewStates: Flow<Map<String, LexiconReviewState>> = dao.observeReviewStates().map { list ->
        list.associate { it.targetKey to it.toDomain() }
    }

    suspend fun toggleSaveLookupResult(
        result: WordLookupResult,
        clip: SceneClip?,
        cue: SceneCue?,
        currentlySaved: Boolean,
    ) {
        toggleSaveLookupResult(
            result = result,
            sourceClipId = clip?.clipId,
            sourceClipTitle = clip?.title,
            cue = cue,
            currentlySaved = currentlySaved,
        )
    }

    suspend fun toggleSaveLookupResult(
        result: WordLookupResult,
        sourceClipId: String?,
        sourceClipTitle: String?,
        cue: SceneCue?,
        currentlySaved: Boolean,
    ) {
        if (currentlySaved) {
            dao.deleteSavedLexiconItem(result.targetKey)
            return
        }
        val now = System.currentTimeMillis()
        dao.upsertSavedLexiconItem(
            SavedLexiconEntity(
                targetKey = result.targetKey,
                lexiconId = result.lexiconId,
                surface = result.surface,
                lemma = result.lemma,
                tr = result.tr,
                pos = result.pos,
                track = result.track,
                isPhrase = result.isPhrase,
                sourceClipId = sourceClipId,
                sourceClipTitle = sourceClipTitle,
                sourceCueId = cue?.cueId,
                sourceCueStartMs = cue?.startMs,
                sourceSentenceEn = cue?.textEn,
                sourceSentenceTr = cue?.textTr,
                userNote = result.phraseNote,
                savedAtEpochMs = now,
            ),
        )
        if (dao.getReviewState(result.targetKey) == null) {
            dao.upsertReviewState(
                LexiconReviewStateEntity(
                    targetKey = result.targetKey,
                    selfReportStatus = SelfReportStatus.NEW.storageKey,
                    reviewCount = 0,
                    rememberedCount = 0,
                    intervalDays = 0,
                    lastReviewedAtEpochMs = null,
                    nextDueAtEpochMs = now,
                ),
            )
        }
    }

    suspend fun toggleSaveLexiconEntry(
        entry: LexiconEntry,
        currentlySaved: Boolean,
    ) {
        if (currentlySaved) {
            dao.deleteSavedLexiconItem(entry.id)
            return
        }
        val now = System.currentTimeMillis()
        dao.upsertSavedLexiconItem(
            SavedLexiconEntity(
                targetKey = entry.id,
                lexiconId = entry.id,
                surface = entry.word,
                lemma = entry.word,
                tr = entry.tr,
                pos = entry.pos,
                track = entry.track,
                isPhrase = entry.track in setOf("PV", "GK", "ED") || entry.wordClean.contains(' '),
                sourceClipId = null,
                sourceClipTitle = null,
                sourceCueId = null,
                sourceCueStartMs = null,
                sourceSentenceEn = entry.primaryExEn.takeIf { it.isNotBlank() },
                sourceSentenceTr = entry.primaryExTr.takeIf { it.isNotBlank() },
                userNote = entry.tip,
                savedAtEpochMs = now,
            ),
        )
        if (dao.getReviewState(entry.id) == null) {
            dao.upsertReviewState(
                LexiconReviewStateEntity(
                    targetKey = entry.id,
                    selfReportStatus = SelfReportStatus.NEW.storageKey,
                    reviewCount = 0,
                    rememberedCount = 0,
                    intervalDays = 0,
                    lastReviewedAtEpochMs = null,
                    nextDueAtEpochMs = now,
                ),
            )
        }
    }

    suspend fun saveItem(
        targetKey: String,
        lexiconId: String?,
        surface: String,
        lemma: String,
        tr: String,
        pos: String?,
        track: String?,
        isPhrase: Boolean,
        sourceClipId: String?,
        sourceClipTitle: String? = null,
        sourceCueId: String? = null,
        sourceCueStartMs: Long? = null,
        contextSentenceEn: String? = null,
        contextSentenceTr: String? = null,
        userNote: String? = null,
    ) {
        val now = System.currentTimeMillis()
        dao.upsertSavedLexiconItem(
            SavedLexiconEntity(
                targetKey = targetKey,
                lexiconId = lexiconId,
                surface = surface,
                lemma = lemma,
                tr = tr,
                pos = pos,
                track = track,
                isPhrase = isPhrase,
                sourceClipId = sourceClipId,
                sourceClipTitle = sourceClipTitle,
                sourceCueId = sourceCueId,
                sourceCueStartMs = sourceCueStartMs,
                sourceSentenceEn = contextSentenceEn,
                sourceSentenceTr = contextSentenceTr,
                userNote = userNote,
                savedAtEpochMs = now,
            ),
        )
        if (dao.getReviewState(targetKey) == null) {
            dao.upsertReviewState(
                LexiconReviewStateEntity(
                    targetKey = targetKey,
                    selfReportStatus = SelfReportStatus.NEW.storageKey,
                    reviewCount = 0,
                    rememberedCount = 0,
                    intervalDays = 0,
                    lastReviewedAtEpochMs = null,
                    nextDueAtEpochMs = now,
                ),
            )
        }
    }

    suspend fun removeSavedItem(targetKey: String) {
        dao.deleteSavedLexiconItem(targetKey)
    }

    /**
     * Records a simple A2 self-report review (remembered vs needs repeat) with deterministic
     * due-date scheduling (`1 -> 3 -> 7 -> 14 -> 30` days; reset to `1` day on repeat).
     * Clearly kept distinct from measured mastery (A4 FSRS upgrade path).
     */
    suspend fun recordSelfReportReview(
        targetKey: String,
        remembered: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        val prev = dao.getReviewState(targetKey)
        val nextIntervalDays = if (remembered) {
            when (prev?.intervalDays ?: 0) {
                0 -> 1
                1 -> 3
                in 2..4 -> 7
                in 5..10 -> 14
                else -> 30
            }
        } else {
            1
        }
        val nextDue = if (remembered) {
            nowEpochMs + nextIntervalDays * MILLIS_PER_DAY
        } else {
            // Re-queue soon (10 minutes) for gentle same-session reinforcement
            nowEpochMs + 10L * 60L * 1000L
        }
        val status = if (remembered) SelfReportStatus.KNOWN else SelfReportStatus.LEARNING
        dao.upsertReviewState(
            LexiconReviewStateEntity(
                targetKey = targetKey,
                selfReportStatus = status.storageKey,
                reviewCount = (prev?.reviewCount ?: 0) + 1,
                rememberedCount = (prev?.rememberedCount ?: 0) + if (remembered) 1 else 0,
                intervalDays = nextIntervalDays,
                lastReviewedAtEpochMs = nowEpochMs,
                nextDueAtEpochMs = nextDue,
            ),
        )
    }

    private fun SavedLexiconEntity.toDomain() = SavedLexiconItem(
        targetKey = targetKey,
        lexiconId = lexiconId,
        surface = surface,
        lemma = lemma,
        tr = tr,
        pos = pos,
        track = track,
        isPhrase = isPhrase,
        sourceClipId = sourceClipId,
        sourceClipTitle = sourceClipTitle,
        sourceCueId = sourceCueId,
        sourceCueStartMs = sourceCueStartMs,
        sourceSentenceEn = sourceSentenceEn,
        sourceSentenceTr = sourceSentenceTr,
        userNote = userNote,
        savedAtEpochMs = savedAtEpochMs,
    )

    private fun LexiconReviewStateEntity.toDomain() = LexiconReviewState(
        targetKey = targetKey,
        selfReportStatus = SelfReportStatus.fromStorage(selfReportStatus),
        reviewCount = reviewCount,
        rememberedCount = rememberedCount,
        intervalDays = intervalDays,
        lastReviewedAtEpochMs = lastReviewedAtEpochMs,
        nextDueAtEpochMs = nextDueAtEpochMs,
    )

    companion object {
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    }
}
