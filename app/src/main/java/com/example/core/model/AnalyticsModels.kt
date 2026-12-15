package com.example.core.model

/**
 * A7 personal lexicon coverage report for a licensed scene.
 * Strictly separates token counts, unique content lemmas, proper nouns,
 * and out-of-lexicon terms (02_URUN_UX_VE_RAKIPLER.md).
 */
data class ClipCoverageReport(
    val clipId: String,
    val totalWordTokens: Int,
    val uniqueContentLemmas: Int,
    val studiedLemmaCount: Int,
    val studiedTokenCount: Int,
    val properNounCount: Int,
    val outOfLexiconCount: Int,
    val cefrEstimate: String,
) {
    /**
     * Honest studied coverage percentage across unique content lemmas.
     * Null when the clip has no measurable content lemmas (never fabricates 0%).
     */
    val lemmaCoveragePercent: Int?
        get() = if (uniqueContentLemmas <= 0) null else (studiedLemmaCount * 100) / uniqueContentLemmas

    val tokenCoveragePercent: Int?
        get() = if (totalWordTokens <= 0) null else (studiedTokenCount * 100) / totalWordTokens

    val newLemmaCount: Int
        get() = (uniqueContentLemmas - studiedLemmaCount).coerceAtLeast(0)
}

/**
 * Single vocabulary or multi-word expression card in the Pre-Clip Preview Deck,
 * always grounded in an actual cue from the target clip.
 */
data class PreClipDeckItem(
    val targetKey: String,
    val lexiconId: String?,
    val termEn: String,
    val meaningTr: String,
    val track: String?,
    val pos: String?,
    val isPhrase: Boolean,
    val cueId: String,
    val cueStartMs: Long,
    val cueTextEn: String,
    val cueTextTr: String,
    val alreadyStudied: Boolean,
)

data class PreClipDeck(
    val clipId: String,
    val clipTitle: String,
    val coverage: ClipCoverageReport,
    val items: List<PreClipDeckItem>,
)

/**
 * Result of Word -> Scene search grounded in actual subtitle cues (exact or lemma match).
 */
data class SceneWordSearchMatch(
    val clip: SceneClip,
    val cue: SceneCue,
    val matchedSurface: String,
    val matchedViaLemma: Boolean,
)

/**
 * Single day bucket for the honest 7-day measured activity chart.
 */
data class DailyStudyPoint(
    val dayLabelTr: String,
    val measuredAttempts: Int,
    val correctAttempts: Int,
)

/**
 * Real breakdown of FSRS-6 scheduled cards (never mixes unmeasured watch counts).
 */
data class FsrsDistributionSummary(
    val totalCards: Int,
    val dueNowCount: Int,
    val learningCount: Int,
    val reviewCount: Int,
    val matureCount: Int,
)
