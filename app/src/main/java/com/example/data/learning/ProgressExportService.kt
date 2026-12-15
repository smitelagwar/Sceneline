package com.example.data.learning

import com.example.core.model.FsrsReviewState
import com.example.core.model.PlaybackProgress
import com.example.core.model.ReviewEvent
import com.example.core.model.SavedLexiconItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class LocalProgressExportPayload(
    val schemaVersion: Int = 1,
    val appId: String = "com.aistudio.sceneline.kxmrqv",
    val exportedAtEpochMs: Long,
    val privacyNotice: String = "Includes only user learning progress and stable lexicon IDs. Excludes media files, licensed transcripts, and private voice recordings.",
    val playbackHistory: List<ExportedPlaybackRecord>,
    val savedLexiconIds: List<ExportedSavedLexiconRecord>,
    val fsrsStates: List<ExportedFsrsRecord>,
    val reviewEventCount: Int,
)

@Serializable
data class ExportedPlaybackRecord(
    val clipId: String,
    val lastPositionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val watchCount: Int,
    val replayCount: Int,
    val lastWatchedAtMs: Long,
)

@Serializable
data class ExportedSavedLexiconRecord(
    val targetKey: String,
    val lexiconId: String?,
    val lemma: String,
    val track: String?,
    val savedAtMs: Long,
)

@Serializable
data class ExportedFsrsRecord(
    val targetKey: String,
    val skill: String,
    val cardState: String,
    val stabilityDays: Double,
    val difficulty: Double,
    val reps: Int,
    val lapses: Int,
    val nextDueAtEpochMs: Long,
    val algorithmVersion: String,
)

/**
 * Generates a compact, user-controlled JSON backup of learning progress for Android SAF
 * (`CreateDocument`), strictly excluding third-party media, full transcripts, and private
 * shadowing voice recordings (05_ANDROID_MIMARI_VE_VERI.md).
 */
class ProgressExportService {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    suspend fun buildExportJson(
        playbackHistory: List<PlaybackProgress>,
        savedLexiconItems: List<SavedLexiconItem>,
        fsrsStates: List<FsrsReviewState>,
        reviewEvents: List<ReviewEvent>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): String = withContext(Dispatchers.Default) {
        val payload = LocalProgressExportPayload(
            exportedAtEpochMs = nowEpochMs,
            playbackHistory = playbackHistory.map { p ->
                ExportedPlaybackRecord(
                    clipId = p.clipId,
                    lastPositionMs = p.lastPositionMs,
                    durationMs = p.durationMs,
                    completed = p.completed,
                    watchCount = p.watchCount,
                    replayCount = p.replayCount,
                    lastWatchedAtMs = p.lastWatchedAtEpochMs,
                )
            },
            savedLexiconIds = savedLexiconItems.map { item ->
                ExportedSavedLexiconRecord(
                    targetKey = item.targetKey,
                    lexiconId = item.lexiconId,
                    lemma = item.lemma,
                    track = item.track,
                    savedAtMs = item.savedAtEpochMs,
                )
            },
            fsrsStates = fsrsStates.map { s ->
                ExportedFsrsRecord(
                    targetKey = s.targetKey,
                    skill = s.skill.storageKey,
                    cardState = s.cardState.storageKey,
                    stabilityDays = s.stabilityDays,
                    difficulty = s.difficulty,
                    reps = s.reps,
                    lapses = s.lapses,
                    nextDueAtEpochMs = s.nextDueAtEpochMs,
                    algorithmVersion = s.algorithmVersion,
                )
            },
            reviewEventCount = reviewEvents.size,
        )
        json.encodeToString(payload)
    }
}
