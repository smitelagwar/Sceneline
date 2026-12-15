package com.example.data.learning

import com.example.core.db.PlaybackProgressEntity
import com.example.core.db.SavedCueEntity
import com.example.core.db.SceneDao
import com.example.core.model.PlaybackProgress
import com.example.core.model.SavedCue
import com.example.core.model.SceneClip
import com.example.core.model.SceneCue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StudyProgressRepository(
    private val dao: SceneDao,
    private val clockNowMs: () -> Long = { System.currentTimeMillis() },
) {
    val allProgress: Flow<List<PlaybackProgress>> = dao.observeAllProgress().map { list ->
        list.map { it.toDomain() }
    }

    val savedCues: Flow<List<SavedCue>> = dao.observeSavedCues().map { list ->
        list.map { it.toDomain() }
    }

    fun observeClipProgress(clipId: String): Flow<PlaybackProgress?> =
        dao.observeProgress(clipId).map { it?.toDomain() }

    fun observeSavedCueIdsForClip(clipId: String): Flow<Set<String>> =
        dao.observeSavedCueIdsForClip(clipId).map { it.toSet() }

    suspend fun getClipProgress(clipId: String): PlaybackProgress? =
        dao.getProgress(clipId)?.toDomain()

    suspend fun recordPlaybackSnapshot(
        clipId: String,
        positionMs: Long,
        durationMs: Long,
        markCompleted: Boolean = false,
        incrementWatchCount: Boolean = false,
    ) {
        val existing = dao.getProgress(clipId)
        val safeDuration = durationMs.coerceAtLeast(1L)
        val clampedPos = positionMs.coerceIn(0L, safeDuration)
        val isCompleted = (existing?.completed == true) ||
            markCompleted ||
            (clampedPos >= (safeDuration * 0.88).toLong())

        dao.upsertProgress(
            PlaybackProgressEntity(
                clipId = clipId,
                lastPositionMs = clampedPos,
                durationMs = safeDuration,
                replayCount = existing?.replayCount ?: 0,
                watchCount = (existing?.watchCount ?: 0) + if (incrementWatchCount) 1 else 0,
                completed = isCompleted,
                lastWatchedAtEpochMs = clockNowMs(),
            ),
        )
    }

    suspend fun recordCueReplay(clipId: String, positionMs: Long, durationMs: Long) {
        val existing = dao.getProgress(clipId)
        val safeDuration = durationMs.coerceAtLeast(1L)
        dao.upsertProgress(
            PlaybackProgressEntity(
                clipId = clipId,
                lastPositionMs = positionMs.coerceIn(0L, safeDuration),
                durationMs = safeDuration,
                replayCount = (existing?.replayCount ?: 0) + 1,
                watchCount = (existing?.watchCount ?: 0).coerceAtLeast(1),
                completed = existing?.completed ?: false,
                lastWatchedAtEpochMs = clockNowMs(),
            ),
        )
    }

    suspend fun toggleSaveCue(clip: SceneClip, cue: SceneCue, currentlySaved: Boolean) {
        if (currentlySaved) {
            dao.deleteSavedCue(cue.cueId)
        } else {
            dao.upsertSavedCue(
                SavedCueEntity(
                    cueId = cue.cueId,
                    clipId = clip.clipId,
                    clipTitle = clip.title,
                    startMs = cue.startMs,
                    endMs = cue.endMs,
                    textEn = cue.textEn,
                    textTr = cue.textTr,
                    noteTr = cue.noteTr,
                    savedAtEpochMs = clockNowMs(),
                ),
            )
        }
    }

    suspend fun removeSavedCue(cueId: String) {
        dao.deleteSavedCue(cueId)
    }
}

private fun PlaybackProgressEntity.toDomain() = PlaybackProgress(
    clipId = clipId,
    lastPositionMs = lastPositionMs,
    durationMs = durationMs,
    replayCount = replayCount,
    watchCount = watchCount,
    completed = completed,
    lastWatchedAtEpochMs = lastWatchedAtEpochMs,
)

private fun SavedCueEntity.toDomain() = SavedCue(
    cueId = cueId,
    clipId = clipId,
    clipTitle = clipTitle,
    startMs = startMs,
    endMs = endMs,
    textEn = textEn,
    textTr = textTr,
    noteTr = noteTr,
    savedAtEpochMs = savedAtEpochMs,
)
