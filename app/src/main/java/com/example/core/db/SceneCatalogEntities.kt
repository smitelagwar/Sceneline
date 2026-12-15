package com.example.core.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Primary indexed scene record in the pre-packaged Room SQLite catalog database.
 *
 * Designed for constant O(1) memory and sub-10ms indexed queries across 10,000–100,000+ scenes:
 * - [sortOrder] preserves canonical A1 -> C2 ordering for instant OFFSET/LIMIT pagination.
 * - [cefrRank] + [cefrEstimate] composite indices power instant level filtering & COUNT/GROUP BY.
 * - [cueCount], [focusVocabCount], and [hasLicensedTranscript] avoid joins when scrolling lists.
 */
@Entity(
    tableName = "catalog_scenes",
    indices = [
        Index(value = ["sortOrder"], unique = true),
        Index(value = ["cefrRank", "sortOrder"]),
        Index(value = ["cefrEstimate", "sortOrder"]),
        Index(value = ["videoId"]),
        Index(value = ["topic"]),
    ],
)
data class CatalogSceneEntity(
    @PrimaryKey val referenceId: String,
    val sortOrder: Int,
    val cefrRank: Int,
    val cefrEstimate: String,
    val videoId: String,
    val title: String,
    val subtitleTr: String,
    val channelName: String,
    val channelUrl: String,
    val watchUrl: String,
    val oEmbedVerifiedAt: String,
    val startSeconds: Int,
    val endSeconds: Int,
    val topic: String,
    val accent: String,
    val transcriptLicenseState: String,
    val transcriptLicenseLabel: String?,
    val transcriptAttribution: String?,
    val transcriptSourceUrl: String?,
    val linkedOfflineClipId: String?,
    val originalStudyGuideTr: String,
    val listeningTipsJson: String,
    val cueCount: Int,
    val focusVocabCount: Int,
    val hasLicensedTranscript: Int,
    val searchText: String,
)

/**
 * External-content SQLite FTS4 index for instant prefix/full-text search across 10,000+ scenes
 * without loading catalog rows into RAM.
 */
@Fts4(
    contentEntity = CatalogSceneEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
)
@Entity(tableName = "catalog_scenes_fts")
data class CatalogSceneFtsEntity(
    val title: String,
    val subtitleTr: String,
    val channelName: String,
    val topic: String,
    val cefrEstimate: String,
    val searchText: String,
)

/**
 * Curated scene focus vocabulary items hydrated on demand ONLY for the active scene window.
 */
@Entity(
    tableName = "catalog_focus_vocab",
    primaryKeys = ["referenceId", "ordinal"],
    foreignKeys = [
        ForeignKey(
            entity = CatalogSceneEntity::class,
            parentColumns = ["referenceId"],
            childColumns = ["referenceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["referenceId"]),
    ],
)
data class CatalogFocusVocabEntity(
    val referenceId: String,
    val ordinal: Int,
    val term: String,
    val contextSentenceEn: String,
    val contextSentenceTr: String,
    val cefrHint: String,
    val noteTr: String,
)

/**
 * Verified open-license (CC BY / CC0 / Public Domain) cues hydrated on demand ONLY for active scenes.
 * Reference-only Hollywood clips have zero rows in this table.
 */
@Entity(
    tableName = "catalog_licensed_cues",
    primaryKeys = ["cueId"],
    foreignKeys = [
        ForeignKey(
            entity = CatalogSceneEntity::class,
            parentColumns = ["referenceId"],
            childColumns = ["referenceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["referenceId", "ordinal"]),
    ],
)
data class CatalogLicensedCueEntity(
    val cueId: String,
    val referenceId: String,
    val ordinal: Int,
    val startMs: Long,
    val endMs: Long,
    val textEn: String,
    val textTr: String,
    val speaker: String?,
    val noteTr: String?,
)

/**
 * Catalog provenance, schema version, and verification metadata.
 */
@Entity(tableName = "catalog_meta")
data class CatalogMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)
