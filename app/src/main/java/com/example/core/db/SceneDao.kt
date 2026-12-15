package com.example.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SceneDao {
    @Query("SELECT * FROM playback_progress ORDER BY lastWatchedAtEpochMs DESC")
    fun observeAllProgress(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE clipId = :clipId LIMIT 1")
    fun observeProgress(clipId: String): Flow<PlaybackProgressEntity?>

    @Query("SELECT * FROM playback_progress WHERE clipId = :clipId LIMIT 1")
    suspend fun getProgress(clipId: String): PlaybackProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: PlaybackProgressEntity)

    @Query("SELECT * FROM saved_cues ORDER BY savedAtEpochMs DESC")
    fun observeSavedCues(): Flow<List<SavedCueEntity>>

    @Query("SELECT cueId FROM saved_cues WHERE clipId = :clipId")
    fun observeSavedCueIdsForClip(clipId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedCue(entity: SavedCueEntity)

    @Query("DELETE FROM saved_cues WHERE cueId = :cueId")
    suspend fun deleteSavedCue(cueId: String)

    // --- A2 Saved Lexicon & Simple Review ---

    @Query("SELECT * FROM saved_lexicon_items ORDER BY savedAtEpochMs DESC")
    fun observeSavedLexiconItems(): Flow<List<SavedLexiconEntity>>

    @Query("SELECT targetKey FROM saved_lexicon_items")
    fun observeSavedLexiconKeys(): Flow<List<String>>

    @Query("SELECT * FROM saved_lexicon_items WHERE targetKey = :targetKey LIMIT 1")
    suspend fun getSavedLexiconItem(targetKey: String): SavedLexiconEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedLexiconItem(entity: SavedLexiconEntity)

    @Query("DELETE FROM saved_lexicon_items WHERE targetKey = :targetKey")
    suspend fun deleteSavedLexiconItem(targetKey: String)

    @Query("SELECT * FROM lexicon_review_states")
    fun observeReviewStates(): Flow<List<LexiconReviewStateEntity>>

    @Query("SELECT * FROM lexicon_review_states WHERE targetKey = :targetKey LIMIT 1")
    suspend fun getReviewState(targetKey: String): LexiconReviewStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReviewState(entity: LexiconReviewStateEntity)

    @Query("DELETE FROM lexicon_review_states WHERE targetKey = :targetKey")
    suspend fun deleteReviewState(targetKey: String)

    // --- A4 Append-Only ReviewEvents & Skill-Scoped FSRS-6 States ---

    @Query("SELECT * FROM review_events WHERE eventId = :eventId LIMIT 1")
    suspend fun getReviewEventById(eventId: String): ReviewEventEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReviewEventIgnore(entity: ReviewEventEntity): Long

    @Query("SELECT * FROM review_events ORDER BY createdAtEpochMs DESC")
    fun observeAllReviewEvents(): Flow<List<ReviewEventEntity>>

    @Query("SELECT COUNT(*) FROM review_events")
    suspend fun countReviewEvents(): Int

    @Query("SELECT * FROM fsrs_review_states ORDER BY nextDueAtEpochMs ASC")
    fun observeAllFsrsStates(): Flow<List<FsrsReviewStateEntity>>

    @Query("SELECT * FROM fsrs_review_states WHERE targetKey = :targetKey AND skill = :skill LIMIT 1")
    suspend fun getFsrsState(targetKey: String, skill: String): FsrsReviewStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFsrsState(entity: FsrsReviewStateEntity)
}

