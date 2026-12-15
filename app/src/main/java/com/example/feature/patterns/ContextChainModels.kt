package com.example.feature.patterns

import androidx.compose.runtime.Immutable
import com.example.core.model.IndexedSentenceToken
import com.example.core.model.SceneCue
import com.example.core.model.YouTubeReferenceClip
import java.util.Locale

/**
 * Data-driven definition for a curated spoken expression in the "Kalıplar" experience.
 * Every pattern is verified against `sceneline_catalog.v6.db` to span 5–8+ completely distinct
 * source families (movies, animations, YouTubers, sci-fi shorts, games, talks, documentaries).
 */
@Immutable
data class FeaturedPatternSpec(
    val id: String,
    val phraseEn: String,
    val meaningTr: String,
)

/**
 * Minimal picker option shown inside the dark-glass Pattern Picker sheet.
 */
@Immutable
data class PatternPickerOption(
    val id: String,
    val normalizedKey: String,
    val phraseEn: String,
    val meaningTr: String,
    val clipCount: Int,
)

/**
 * A single clip anchored to the exact cue where the target phrase is spoken.
 */
@Immutable
data class ContextChainClipItem(
    val clip: YouTubeReferenceClip,
    val matchedCue: SceneCue,
    val targetStartSeconds: Int,
    val isDistinctVideoPrimary: Boolean,
    val sourceFamily: String = ContextChainMatcher.sourceFamilyOf(clip.channelName, clip.videoId),
)

/**
 * Fully resolved, memory-cacheable Context Chain for a phrase/word.
 */
@Immutable
data class ResolvedContextChain(
    val normalizedKey: String,
    val displayPhrase: String,
    val meaningTr: String?,
    val items: List<ContextChainClipItem>,
    val distinctVideoCount: Int,
    val distinctSourceCount: Int,
    val totalSceneCount: Int,
)

/**
 * A vertical Reels page representing ONE spoken pattern containing its horizontal Story clips
 * (e.g., 5 clips from 5 completely different movies, animations, YouTubers, games, talks, or docs).
 *
 * - Vertical axis (`VerticalPager`): switches between [PatternStoryDeck]s (`actually` ↔ `of course` ↔ ...).
 * - Horizontal axis (`HorizontalPager` + Story edge taps): moves across [clips] inside the same pattern.
 */
@Immutable
data class PatternStoryDeck(
    val deckKey: String,
    val patternKey: String,
    val displayPhrase: String,
    val meaningTr: String?,
    val clips: List<ContextChainClipItem>,
    val isCustomFocus: Boolean = false,
) {
    fun clipKeyAt(clipIndex: Int): String {
        val clip = clips.getOrNull(clipIndex) ?: return "${deckKey}_$clipIndex"
        return "${patternKey}_${clip.clip.referenceId}"
    }
}

enum class ReelOrderMode {
    SEQUENTIAL,
    SHUFFLED,
}

/**
 * Curated catalog of 13 high-frequency everyday spoken English expressions verified against
 * `sceneline_catalog.v6.db` to span 5–8 completely distinct source families each.
 */
object ContextChainCatalog {
    const val BURST_SIZE: Int = 5

    val featuredPatterns: List<FeaturedPatternSpec> = listOf(
        FeaturedPatternSpec(
            id = "pat_actually",
            phraseEn = "actually",
            meaningTr = "Aslında",
        ),
        FeaturedPatternSpec(
            id = "pat_of_course",
            phraseEn = "of course",
            meaningTr = "Tabii ki",
        ),
        FeaturedPatternSpec(
            id = "pat_you_know",
            phraseEn = "you know",
            meaningTr = "Bilirsin · Yani",
        ),
        FeaturedPatternSpec(
            id = "pat_kind_of",
            phraseEn = "kind of",
            meaningTr = "Bir nevi · Gibi",
        ),
        FeaturedPatternSpec(
            id = "pat_come_on",
            phraseEn = "come on",
            meaningTr = "Hadi · Yapma",
        ),
        FeaturedPatternSpec(
            id = "pat_i_mean",
            phraseEn = "I mean",
            meaningTr = "Yani · Demek istediğim",
        ),
        FeaturedPatternSpec(
            id = "pat_have_to",
            phraseEn = "have to",
            meaningTr = "Zorunda olmak",
        ),
        FeaturedPatternSpec(
            id = "pat_so_much",
            phraseEn = "so much",
            meaningTr = "Çok fazla",
        ),
        FeaturedPatternSpec(
            id = "pat_want_to",
            phraseEn = "want to",
            meaningTr = "İstemek",
        ),
        FeaturedPatternSpec(
            id = "pat_right_now",
            phraseEn = "right now",
            meaningTr = "Şu anda",
        ),
        FeaturedPatternSpec(
            id = "pat_going_to",
            phraseEn = "going to",
            meaningTr = "Yapacak · -ecek",
        ),
        FeaturedPatternSpec(
            id = "pat_really",
            phraseEn = "really",
            meaningTr = "Gerçekten",
        ),
        FeaturedPatternSpec(
            id = "pat_i_think",
            phraseEn = "I think",
            meaningTr = "Bence · Sanırım",
        ),
    )

    private val meaningByNormalizedPhrase: Map<String, String> =
        featuredPatterns.associate { normalizePhrase(it.phraseEn) to it.meaningTr }

    fun normalizePhrase(raw: String): String =
        raw.trim()
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .replace(Regex("\\s+"), " ")
            .lowercase(Locale.ROOT)

    fun knownMeaningTr(rawPhrase: String): String? =
        meaningByNormalizedPhrase[normalizePhrase(rawPhrase)]
}

/**
 * Pure, allocation-light whole-word & multi-word phrase matcher plus strict per-source-family
 * diversity classification used by Room post-filtering and in-video subtitle highlighting.
 */
object ContextChainMatcher {
    private val WORD_TOKEN_REGEX = Regex("[a-z0-9]+(?:'[a-z0-9]+)?")

    /**
     * Groups clips belonging to the same creator/channel/series into one canonical source family
     * so a single phrase burst NEVER shows two TED-Ed, two Nina Paley, or two Fidias clips.
     * Each distinct Blender open film is treated as its own movie family via `videoId`.
     */
    fun sourceFamilyOf(channelName: String, videoId: String): String {
        val norm = channelName.trim().lowercase(Locale.ROOT)
        return when {
            "ted-ed" in norm -> "ted_ed"
            "nina paley" in norm -> "nina_paley"
            "fidias" in norm -> "fidias"
            "tedx" in norm -> "tedx"
            "wiki" in norm -> "wikipedia"
            "age of empires" in norm -> "age_of_empires"
            "nasa" in norm -> "nasa"
            "blender" in norm -> "blender_${videoId.trim().lowercase(Locale.ROOT)}"
            norm.isEmpty() -> "video_${videoId.trim().lowercase(Locale.ROOT)}"
            else -> norm
        }
    }

    /**
     * Assigns a genre-variety bucket so bursts naturally interleave cinema, animation, YouTubers,
     * sci-fi shorts, games, talks, and documentaries instead of stacking one format first.
     */
    fun genreDiversityOrder(sourceFamily: String): Int = when {
        sourceFamily == "fidias" -> 0
        sourceFamily.startsWith("blender_") -> 1
        "classic" in sourceFamily || "public domain" in sourceFamily || "movie" in sourceFamily || "cinema" in sourceFamily -> 2
        "mrklay" in sourceFamily || "mira" in sourceFamily || "short" in sourceFamily -> 3
        sourceFamily == "age_of_empires" -> 4
        sourceFamily == "nina_paley" -> 5
        sourceFamily == "tedx" -> 6
        "engineer" in sourceFamily || "tor" in sourceFamily || "weusecoins" in sourceFamily -> 7
        sourceFamily == "nasa" || "eso" in sourceFamily || "aarhus" in sourceFamily -> 8
        sourceFamily == "wikipedia" -> 9
        sourceFamily == "ted_ed" -> 10
        else -> 4
    }

    fun tokenizeNormalizedWords(text: String): List<String> {
        val folded = text
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .lowercase(Locale.ROOT)
        return WORD_TOKEN_REGEX.findAll(folded).map { it.value }.toList()
    }

    /**
     * Returns `true` iff [textEn] contains [rawPhrase] as a contiguous sequence of whole words
     * (case-insensitive, smart-apostrophe normalized). Prevents false positives like `"at"` matching `"water"`.
     */
    fun containsWholePhrase(textEn: String, rawPhrase: String): Boolean {
        val needleWords = tokenizeNormalizedWords(rawPhrase)
        if (needleWords.isEmpty()) return false
        val haystackWords = tokenizeNormalizedWords(textEn)
        if (haystackWords.size < needleWords.size) return false
        val lastStart = haystackWords.size - needleWords.size
        for (i in 0..lastStart) {
            var matched = true
            for (j in needleWords.indices) {
                if (haystackWords[i + j] != needleWords[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
        }
        return false
    }

    /**
     * Computes exact [IndexedSentenceToken.wordIndex] indices matching [rawPhrase] inside tokenized subtitles
     * so the target expression glows subtly in amber inside the hero subtitle overlay.
     */
    fun findHighlightedWordIndices(tokens: List<IndexedSentenceToken>, rawPhrase: String?): Set<Int> {
        if (rawPhrase.isNullOrBlank() || tokens.isEmpty()) return emptySet()
        val needleWords = tokenizeNormalizedWords(rawPhrase)
        if (needleWords.isEmpty()) return emptySet()
        val wordTokens = tokens.filter { it.isWord && it.wordIndex >= 0 }
        if (wordTokens.size < needleWords.size) return emptySet()

        val normalizedHaystack = wordTokens.map { tok ->
            tok.text
                .replace('\u2019', '\'')
                .replace('\u2018', '\'')
                .lowercase(Locale.ROOT)
                .trim { !it.isLetterOrDigit() && it != '\'' }
        }
        val hits = HashSet<Int>(needleWords.size * 2)
        val lastStart = normalizedHaystack.size - needleWords.size
        for (i in 0..lastStart) {
            var matched = true
            for (j in needleWords.indices) {
                if (normalizedHaystack[i + j] != needleWords[j]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                for (j in needleWords.indices) {
                    hits.add(wordTokens[i + j].wordIndex)
                }
            }
        }
        return hits
    }

    /**
     * Calculates the cleanest start second for a matched cue inside its clip segment:
     * if the cue starts within 2 seconds of the clip start, begins cleanly at [clipStartSeconds]
     * so the speaker isn't cut off; otherwise jumps straight to 1 second before the cue (lead-in)
     * so the user hears the phrase immediately without waiting through earlier dialogue.
     */
    fun computeCueAnchorStartSeconds(
        cueStartMs: Long,
        clipStartSeconds: Int,
        clipEndSeconds: Int,
    ): Int {
        val safeStart = clipStartSeconds.coerceAtLeast(0)
        val safeEnd = clipEndSeconds.coerceAtLeast(safeStart + 1)
        val cueSec = (cueStartMs / 1_000L).toInt()
        if (cueSec <= safeStart + 2) return safeStart
        return (cueSec - 1).coerceIn(safeStart, (safeEnd - 1).coerceAtLeast(safeStart))
    }
}
