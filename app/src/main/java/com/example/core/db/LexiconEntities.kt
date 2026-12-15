package com.example.core.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "lexicon_entries",
    indices = [
        Index(value = ["track"]),
        Index(value = ["wordNorm"]),
        Index(value = ["wordClean"]),
        Index(value = ["section"]),
    ],
)
data class LexiconEntryEntity(
    @PrimaryKey val id: String,
    val track: String,
    val code: String,
    val word: String,
    val wordNorm: String,
    val wordClean: String,
    val tr: String,
    val trNorm: String,
    val trFolded: String,
    val pos: String?,
    val section: String,
    val primaryExEn: String,
    val primaryExTr: String,
    val tip: String?,
    val particle: String?,
    val tags: String?,
    val sourceVersion: Int,
)

@Fts4(
    contentEntity = LexiconEntryEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
)
@Entity(tableName = "lexicon_entries_fts")
data class LexiconEntryFtsEntity(
    val word: String,
    val wordNorm: String,
    val tr: String,
    val trNorm: String,
    val trFolded: String,
    val section: String,
    val tip: String?,
)

@Entity(
    tableName = "lexicon_examples",
    foreignKeys = [
        ForeignKey(
            entity = LexiconEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["entryId", "ordinal"]),
        Index(value = ["kind"]),
    ],
)
data class LexiconExampleEntity(
    @PrimaryKey(autoGenerate = true) val exampleId: Long = 0L,
    val entryId: String,
    val ordinal: Int,
    val kind: String,
    val en: String,
    val tr: String,
    val label: String?,
    val note: String?,
    val bad: String?,
    val good: String?,
)

@Entity(
    tableName = "lexicon_expressions",
    indices = [
        Index(value = ["phraseKey"]),
        Index(value = ["firstWord"]),
        Index(value = ["lexiconId"]),
    ],
)
data class LexiconExpressionEntity(
    @PrimaryKey(autoGenerate = true) val exprId: Long = 0L,
    val phraseKey: String,
    val phrase: String,
    val firstWord: String,
    val wordCount: Int,
    val tr: String,
    val category: String,
    val track: String?,
    val lexiconId: String?,
    val verbInflect: Boolean,
    val nounPlural: Boolean,
    val separable: Boolean,
    val participleTr: String?,
    val note: String?,
    val guardMode: String?,
)

@Entity(
    tableName = "lexicon_supplemental",
    indices = [
        Index(value = ["wordNorm"]),
        Index(value = ["kind"]),
    ],
)
data class LexiconSupplementalEntity(
    @PrimaryKey(autoGenerate = true) val suppId: Long = 0L,
    val wordNorm: String,
    val kind: String,
    val tr: String,
    val pos: String?,
    val track: String?,
)

@Entity(tableName = "lexicon_meta")
data class LexiconMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)
