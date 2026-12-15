package com.example.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "playback_progress",
    indices = [Index(value = ["lastWatchedAtEpochMs"])],
)
data class PlaybackProgressEntity(
    @PrimaryKey val clipId: String,
    val lastPositionMs: Long,
    val durationMs: Long,
    val replayCount: Int,
    val watchCount: Int,
    val completed: Boolean,
    val lastWatchedAtEpochMs: Long,
)

@Entity(
    tableName = "saved_cues",
    indices = [
        Index(value = ["clipId"]),
        Index(value = ["savedAtEpochMs"]),
    ],
)
data class SavedCueEntity(
    @PrimaryKey val cueId: String,
    val clipId: String,
    val clipTitle: String,
    val startMs: Long,
    val endMs: Long,
    val textEn: String,
    val textTr: String,
    val noteTr: String?,
    val savedAtEpochMs: Long,
)

@Entity(
    tableName = "saved_lexicon_items",
    indices = [
        Index(value = ["lexiconId"]),
        Index(value = ["savedAtEpochMs"]),
        Index(value = ["sourceClipId"]),
    ],
)
data class SavedLexiconEntity(
    @PrimaryKey val targetKey: String,
    val lexiconId: String?,
    val surface: String,
    val lemma: String,
    val tr: String,
    val pos: String?,
    val track: String?,
    val isPhrase: Boolean,
    val sourceClipId: String?,
    val sourceClipTitle: String?,
    val sourceCueId: String?,
    val sourceCueStartMs: Long?,
    val sourceSentenceEn: String?,
    val sourceSentenceTr: String?,
    val userNote: String?,
    val savedAtEpochMs: Long,
)

@Entity(
    tableName = "lexicon_review_states",
    indices = [
        Index(value = ["nextDueAtEpochMs"]),
        Index(value = ["selfReportStatus"]),
    ],
)
data class LexiconReviewStateEntity(
    @PrimaryKey val targetKey: String,
    val selfReportStatus: String,
    val reviewCount: Int,
    val rememberedCount: Int,
    val intervalDays: Int,
    val lastReviewedAtEpochMs: Long?,
    val nextDueAtEpochMs: Long,
)

// --- A4 Measured Learning Evidence & FSRS-6 Skill State (Room v3) ---

@Entity(
    tableName = "review_events",
    indices = [
        Index(value = ["targetKey"]),
        Index(value = ["skill"]),
        Index(value = ["createdAtEpochMs"]),
        Index(value = ["clipId"]),
    ],
)
data class ReviewEventEntity(
    @PrimaryKey val eventId: String,
    val targetKey: String,
    val skill: String,
    val taskType: String,
    val evidenceSource: String,
    val isCorrect: Boolean,
    val hintLevel: Int,
    val rating: Int,
    val latencyMs: Long,
    val createdAtEpochMs: Long,
    val clipId: String?,
    val contentVersion: String,
)

@Entity(
    tableName = "fsrs_review_states",
    primaryKeys = ["targetKey", "skill"],
    indices = [
        Index(value = ["nextDueAtEpochMs"]),
        Index(value = ["skill"]),
    ],
)
data class FsrsReviewStateEntity(
    val targetKey: String,
    val skill: String,
    val targetLabel: String,
    val targetMeaningTr: String,
    val sampleSentenceEn: String?,
    val sampleSentenceTr: String?,
    val clipId: String?,
    val stabilityDays: Double,
    val difficulty: Double,
    val reps: Int,
    val lapses: Int,
    val cardState: String,
    val lastReviewedAtEpochMs: Long?,
    val nextDueAtEpochMs: Long,
    val algorithmVersion: String,
    val lastEventId: String?,
)

