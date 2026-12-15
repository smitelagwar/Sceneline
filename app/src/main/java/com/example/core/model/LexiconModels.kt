package com.example.core.model

import androidx.compose.runtime.Immutable

enum class LexiconTrack(val code: String, val labelTr: String) {
    A1("A1", "A1 Başlangıç"),
    A2("A2", "A2 Temel"),
    B1("B1", "B1 Orta"),
    B2("B2", "B2 Üst Orta"),
    C1("C1", "C1 İleri"),
    C2("C2", "C2 Uzman"),
    PV("PV", "Deyimsel Fiil"),
    GK("GK", "Gündelik Kalıp"),
    ED("ED", "Eşdizim"),
    ;

    companion object {
        fun fromCode(code: String?): LexiconTrack? =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) }

        fun priorityOf(code: String?): Int = when (code?.uppercase()) {
            "A1" -> 1
            "A2" -> 2
            "B1" -> 3
            "B2" -> 4
            "C1" -> 5
            "C2" -> 6
            "PV" -> 7
            "GK" -> 8
            "ED" -> 9
            else -> 20
        }
    }
}

@Immutable
data class LexiconExample(
    val exampleId: Long,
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

@Immutable
data class LexiconEntry(
    val id: String,
    val track: String,
    val code: String,
    val word: String,
    val wordNorm: String,
    val wordClean: String,
    val tr: String,
    val pos: String?,
    val section: String,
    val primaryExEn: String,
    val primaryExTr: String,
    val tip: String?,
    val particle: String?,
    val tags: String?,
)

@Immutable
data class LexiconEntryDetail(
    val entry: LexiconEntry,
    val examples: List<LexiconExample>,
)

@Immutable
data class LexiconExpression(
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
) {
    val categoryLabelTr: String
        get() = when (category) {
            "phrasal_verb" -> "deyimsel fiil"
            "idiom" -> "deyim / kalıp"
            "collocation" -> "doğal eşdizim"
            "connector" -> "bağlaç / edat kalıbı"
            "grammar_chunk" -> "dilbilgisi kalıbı"
            "compound" -> "bileşik kavram"
            else -> "ifade"
        }
}

data class LexiconIntegrityInfo(
    val totalEntries: Int,
    val uniqueIds: Int,
    val totalExamples: Int,
    val totalExpressions: Int,
    val totalSupplemental: Int,
    val trackCounts: Map<String, Int>,
    val sourceCommit: String,
    val sourceSha256: String,
    val ftsEngine: String,
)

@Immutable
data class IndexedSentenceToken(
    val text: String,
    val normalized: String,
    val isWord: Boolean,
    val tokenIndex: Int,
    val wordIndex: Int,
    val startChar: Int,
    val endChar: Int,
)

@Immutable
data class SentenceChunkSpan(
    val id: String,
    val phraseKey: String,
    val phrase: String,
    val tr: String,
    val category: String,
    val categoryLabelTr: String,
    val track: String?,
    val lexiconId: String?,
    val tokenIndices: List<Int>,
    val wordIndices: List<Int>,
    val separable: Boolean,
    val note: String?,
)

@Immutable
data class AnalyzedSentence(
    val sentence: String,
    val tokens: List<IndexedSentenceToken>,
    val chunks: List<SentenceChunkSpan>,
) {
    fun chunkContainingWord(wordIndex: Int): SentenceChunkSpan? =
        chunks.firstOrNull { wordIndex in it.wordIndices }
}

@Immutable
data class WordSense(
    val lexiconId: String?,
    val tr: String,
    val pos: String?,
    val track: String?,
)

@Immutable
data class WordComponentBreakdown(
    val surface: String,
    val lemma: String,
    val tr: String,
    val pos: String?,
    val track: String?,
    val isInflected: Boolean,
    val inflectionLabel: String?,
)

data class TurkishSentenceToken(
    val text: String,
    val normalized: String,
    val folded: String,
    val isWord: Boolean,
    val wordIndex: Int,
    val startChar: Int,
    val endChar: Int,
)

data class TurkishAlignmentResult(
    val tokens: List<TurkishSentenceToken>,
    val matchedWordIndices: Set<Int>,
    val confidence: Float,
)

@Immutable
data class WordLookupResult(
    val targetKey: String,
    val lexiconId: String?,
    val surface: String,
    val lemma: String,
    val tr: String,
    val pos: String?,
    val track: String?,
    val isInflected: Boolean,
    val inflectionLabel: String?,
    val isPhrase: Boolean,
    val phraseCategoryLabel: String?,
    val phraseNote: String?,
    val alternatives: List<WordSense>,
    val components: List<WordComponentBreakdown>,
    val examples: List<LexiconExample>,
    val selectedEnglishWordIndices: Set<Int>,
    val alignedTurkishWordIndices: Set<Int>,
    val found: Boolean,
)

enum class SelfReportStatus(val storageKey: String, val labelTr: String) {
    NEW("NEW", "Yeni"),
    LEARNING("LEARNING", "Tekrar Gerekli"),
    KNOWN("KNOWN", "Hatırladım"),
    ;

    companion object {
        fun fromStorage(raw: String?): SelfReportStatus =
            entries.firstOrNull { it.storageKey == raw } ?: NEW
    }
}

@Immutable
data class SavedLexiconItem(
    val targetKey: String,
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

@Immutable
data class LexiconReviewState(
    val targetKey: String,
    val selfReportStatus: SelfReportStatus,
    val reviewCount: Int,
    val rememberedCount: Int,
    val intervalDays: Int,
    val lastReviewedAtEpochMs: Long?,
    val nextDueAtEpochMs: Long,
)
