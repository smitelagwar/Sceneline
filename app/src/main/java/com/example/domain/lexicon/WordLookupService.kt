package com.example.domain.lexicon

import com.example.core.model.AnalyzedSentence
import com.example.core.model.LexiconEntry
import com.example.core.model.LexiconExample
import com.example.core.model.LexiconTrack
import com.example.core.model.SentenceChunkSpan
import com.example.core.model.WordComponentBreakdown
import com.example.core.model.WordLookupResult
import com.example.core.model.WordSense
import com.example.data.lexicon.LexiconRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections

/**
 * Orchestrates interactive subtitle tokenization, multi-word phrase detection,
 * English lemmatization, contextual POS ranking, example retrieval, and
 * English-to-Turkish subtitle alignment off the main thread.
 */
class WordLookupService(
    private val repository: LexiconRepository,
) {
    private val analyzedCache: MutableMap<String, AnalyzedSentence> = Collections.synchronizedMap(
        object : LinkedHashMap<String, AnalyzedSentence>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AnalyzedSentence>?): Boolean =
                size > 128
        },
    )

    suspend fun analyzeSentence(sentence: String): AnalyzedSentence {
        analyzedCache[sentence]?.let { return it }
        return withContext(Dispatchers.Default) {
            val tokens = PhraseChunkAnalyzer.tokenize(sentence)
            val candidateFirstWords = PhraseChunkAnalyzer.collectCandidateFirstWords(tokens)
            val expressions = if (candidateFirstWords.isNotEmpty()) {
                repository.findExpressionsByFirstWords(candidateFirstWords)
            } else {
                emptyList()
            }
            val analyzed = PhraseChunkAnalyzer.analyze(sentence, expressions)
            analyzedCache[sentence] = analyzed
            analyzed
        }
    }

    suspend fun lookupWordInCue(
        sentenceEn: String,
        sentenceTr: String,
        wordIndex: Int,
        preferSingleWord: Boolean = false,
    ): WordLookupResult = withContext(Dispatchers.Default) {
        val analyzed = analyzeSentence(sentenceEn)
        val wordTokens = analyzed.tokens.filter { it.isWord }
        val tapped = wordTokens.getOrNull(wordIndex)
            ?: return@withContext emptyNotFoundResult(sentenceEn, wordIndex)

        // 1) Multi-word chunk match if tapped word is part of a detected phrase/phrasal verb
        val chunk = if (!preferSingleWord) analyzed.chunkContainingWord(wordIndex) else null
        if (chunk != null) {
            return@withContext buildPhraseLookupResult(
                chunk = chunk,
                wordTokens = wordTokens,
                sentenceEn = sentenceEn,
                sentenceTr = sentenceTr,
            )
        }

        // 2) Single-word contextual lookup (exact -> contraction -> morphological lemma -> supplemental)
        val rawSurface = tapped.text
        val normWord = tapped.normalized
        val contraction = EnglishMorphology.expandContraction(rawSurface)
        val morphCandidates = EnglishMorphology.generateMorphologicalLemmas(rawSurface)
        val contextBias = EnglishMorphology.inferContextPosBias(
            words = wordTokens.map { it.normalized },
            wordIndex = wordIndex,
        )

        val candidateForms = LinkedHashSet<String>()
        candidateForms.add(normWord)
        if (contraction != null) {
            candidateForms.add(contraction.primaryLemma)
            contraction.secondaryLemma?.let { candidateForms.add(it) }
        }
        morphCandidates.forEach { candidateForms.add(it.lemma) }
        // Hyphenated word parts fallback (e.g. "dilly-dally" or "well-known")
        if ('-' in normWord) {
            normWord.split('-').filter { it.length >= 2 }.forEach { candidateForms.add(it) }
        }

        val dbEntries = repository.findEntriesByNormalizedWords(candidateForms.toList())
        val supplementalHits = repository.findSupplementalByWords(candidateForms.toList())

        // Rank all candidate senses using exactness, inflection priority, contextual POS fit, and CEFR track
        data class RankedCandidate(
            val lexiconId: String?,
            val lemma: String,
            val tr: String,
            val pos: String?,
            val track: String?,
            val isInflected: Boolean,
            val inflectionLabel: String?,
            val tip: String?,
            val score: Int,
        )

        val ranked = mutableListOf<RankedCandidate>()

        // Contraction explicit sense gets highest priority for contracted tokens like "didn't", "mustn't", "we're"
        if (contraction != null) {
            ranked.add(
                RankedCandidate(
                    lexiconId = null,
                    lemma = contraction.primaryLemma,
                    tr = contraction.glossTr,
                    pos = contraction.pos,
                    track = "A1",
                    isInflected = true,
                    inflectionLabel = contraction.label,
                    tip = null,
                    score = 1000,
                ),
            )
        }

        val lemmaLookupMap = morphCandidates.associateBy { it.lemma }

        for (entry in dbEntries) {
            val isExact = entry.wordClean == normWord || entry.wordNorm == normWord
            val morph = lemmaLookupMap[entry.wordClean] ?: lemmaLookupMap[entry.wordNorm]
            val posScore = EnglishMorphology.scoreContextFit(entry.pos, contextBias) * 18
            val expectedPosBonus = if (morph?.expectedPos != null &&
                entry.pos != null &&
                TextNormalizer.normalizeTurkish(entry.pos).contains(morph.expectedPos)
            ) {
                25
            } else {
                0
            }
            val trackBonus = (12 - LexiconTrack.priorityOf(entry.track)).coerceAtLeast(0) * 2
            val exactBonus = if (isExact) 140 else 95
            val singleWordBonus = if (!entry.wordClean.contains(' ')) 20 else 0

            ranked.add(
                RankedCandidate(
                    lexiconId = entry.id,
                    lemma = entry.word,
                    tr = entry.tr,
                    pos = entry.pos,
                    track = entry.track,
                    isInflected = !isExact,
                    inflectionLabel = if (isExact) null else morph?.inflectionLabel,
                    tip = entry.tip,
                    score = exactBonus + posScore + expectedPosBonus + trackBonus + singleWordBonus,
                ),
            )
        }

        for (supp in supplementalHits) {
            val isExact = supp.wordNorm == normWord
            val morph = lemmaLookupMap[supp.wordNorm]
            val posScore = EnglishMorphology.scoreContextFit(supp.pos, contextBias) * 16
            val baseScore = when (supp.kind) {
                "EXTRA_SENSE" -> if (isExact) 132 else 90
                "BUILTIN" -> if (isExact) 115 else 75
                else -> if (isExact) 110 else 72
            }
            ranked.add(
                RankedCandidate(
                    lexiconId = null,
                    lemma = supp.wordNorm,
                    tr = supp.tr,
                    pos = supp.pos,
                    track = supp.track,
                    isInflected = !isExact,
                    inflectionLabel = if (isExact) null else morph?.inflectionLabel,
                    tip = null,
                    score = baseScore + posScore,
                ),
            )
        }

        val sorted = ranked.sortedByDescending { it.score }
        val primary = sorted.firstOrNull() ?: run {
            val related = findRelatedDerivedEntry(normWord)
            if (related != null) {
                RankedCandidate(
                    lexiconId = related.first.id,
                    lemma = related.first.word,
                    tr = related.first.tr,
                    pos = related.first.pos,
                    track = related.first.track,
                    isInflected = true,
                    inflectionLabel = related.second,
                    tip = related.first.tip,
                    score = 50,
                )
            } else {
                return@withContext emptyNotFoundResult(rawSurface, wordIndex)
            }
        }

        val alternatives = sorted.drop(1)
            .distinctBy { TextNormalizer.normalizeTurkish(it.tr).take(32) }
            .take(3)
            .map {
                WordSense(
                    lexiconId = it.lexiconId,
                    tr = it.tr,
                    pos = it.pos,
                    track = it.track,
                )
            }

        val examples: List<LexiconExample> = primary.lexiconId?.let { id ->
            repository.getExamplesForEntry(id)
        } ?: emptyList()

        val allGlosses = buildList {
            add(primary.tr)
            alternatives.forEach { add(it.tr) }
        }
        val alignment = TurkishAlignmentEngine.alignSelectionToTurkish(
            englishSurface = rawSurface,
            englishLemma = primary.lemma,
            turkishGlosses = allGlosses,
            turkishSentence = sentenceTr,
        )

        WordLookupResult(
            targetKey = primary.lexiconId ?: "word:${TextNormalizer.normalizeEnglish(primary.lemma)}",
            lexiconId = primary.lexiconId,
            surface = rawSurface,
            lemma = primary.lemma,
            tr = primary.tr,
            pos = primary.pos,
            track = primary.track,
            isInflected = primary.isInflected,
            inflectionLabel = primary.inflectionLabel,
            isPhrase = false,
            phraseCategoryLabel = null,
            phraseNote = primary.tip,
            alternatives = alternatives,
            components = emptyList(),
            examples = examples,
            selectedEnglishWordIndices = setOf(wordIndex),
            alignedTurkishWordIndices = alignment.matchedWordIndices,
            found = true,
        )
    }

    private suspend fun buildPhraseLookupResult(
        chunk: SentenceChunkSpan,
        wordTokens: List<com.example.core.model.IndexedSentenceToken>,
        sentenceEn: String,
        sentenceTr: String,
    ): WordLookupResult {
        val surface = chunk.wordIndices.joinToString(
            separator = if (chunk.separable) " … " else " ",
        ) { idx -> wordTokens.getOrNull(idx)?.text.orEmpty() }

        val linkedEntry: LexiconEntry? = chunk.lexiconId?.let { id ->
            repository.getEntryDetail(id)?.entry
        }
        val examples: List<LexiconExample> = chunk.lexiconId?.let { id ->
            repository.getExamplesForEntry(id)
        } ?: emptyList()

        // Word-by-word component breakdown for the multi-word phrase
        val components = chunk.wordIndices.mapNotNull { wIdx ->
            val wt = wordTokens.getOrNull(wIdx) ?: return@mapNotNull null
            val single = lookupWordInCue(
                sentenceEn = sentenceEn,
                sentenceTr = "",
                wordIndex = wIdx,
                preferSingleWord = true,
            )
            if (!single.found) return@mapNotNull null
            WordComponentBreakdown(
                surface = wt.text,
                lemma = single.lemma,
                tr = single.tr,
                pos = single.pos,
                track = single.track,
                isInflected = single.isInflected,
                inflectionLabel = single.inflectionLabel,
            )
        }

        val alignment = TurkishAlignmentEngine.alignSelectionToTurkish(
            englishSurface = surface,
            englishLemma = chunk.phrase,
            turkishGlosses = listOf(chunk.tr) + components.map { it.tr },
            turkishSentence = sentenceTr,
        )

        return WordLookupResult(
            targetKey = chunk.lexiconId ?: "expr:${chunk.phraseKey}",
            lexiconId = chunk.lexiconId,
            surface = surface,
            lemma = chunk.phrase,
            tr = chunk.tr,
            pos = linkedEntry?.pos ?: chunk.categoryLabelTr,
            track = chunk.track ?: linkedEntry?.track,
            isInflected = TextNormalizer.normalizeEnglish(surface) != chunk.phraseKey,
            inflectionLabel = if (chunk.separable) "ayrılabilir kalıp" else null,
            isPhrase = true,
            phraseCategoryLabel = chunk.categoryLabelTr,
            phraseNote = chunk.note ?: linkedEntry?.tip,
            alternatives = emptyList(),
            components = components,
            examples = examples,
            selectedEnglishWordIndices = chunk.wordIndices.toSet(),
            alignedTurkishWordIndices = alignment.matchedWordIndices,
            found = true,
        )
    }

    private suspend fun findRelatedDerivedEntry(normWord: String): Pair<LexiconEntry, String>? {
        if (normWord.length < 5) return null
        val candidates = LinkedHashMap<String, String>()

        // Common English derivational prefixes
        val prefixes = listOf(
            "un" to "un- (olumsuz önek)",
            "re" to "re- (tekrar öneği)",
            "over" to "over- (aşırı öneği)",
            "under" to "under- (eksik öneği)",
            "mis" to "mis- (yanlış öneği)",
            "pre" to "pre- (önce öneği)",
            "non" to "non- (olumsuz önek)",
        )
        for ((prefix, label) in prefixes) {
            if (normWord.startsWith(prefix) && normWord.length - prefix.length >= 4) {
                candidates[normWord.removePrefix(prefix)] = label
            }
        }

        // Common derivational suffixes
        val suffixes = listOf(
            "ness" to "-ness (isimleştirme)",
            "ment" to "-ment (isimleştirme)",
            "ful" to "-ful (sıfat türetimi)",
            "less" to "-less (olumsuz sıfat)",
            "able" to "-able (yapılabilir)",
        )
        for ((suffix, label) in suffixes) {
            if (normWord.endsWith(suffix) && normWord.length - suffix.length >= 4) {
                val base = normWord.removeSuffix(suffix)
                candidates[base] = label
                if (base.endsWith("i")) {
                    candidates[base.dropLast(1) + "y"] = label
                }
            }
        }

        // Related participle/adjective stem in lexicon (e.g. "distress" -> "distressing")
        candidates["${normWord}ing"] = "ilgili sözlük biçimi"
        candidates["${normWord}ed"] = "ilgili sözlük biçimi"

        val hits = repository.findEntriesByNormalizedWords(candidates.keys.toList())
        val best = hits.minByOrNull { LexiconTrack.priorityOf(it.track) } ?: return null
        val label = candidates[best.wordClean] ?: candidates[best.wordNorm] ?: "türev kök"
        return best to label
    }

    private fun emptyNotFoundResult(surface: String, wordIndex: Int) = WordLookupResult(
        targetKey = "word:${TextNormalizer.cleanWordToken(surface)}",
        lexiconId = null,
        surface = surface,
        lemma = TextNormalizer.cleanWordToken(surface).ifEmpty { surface },
        tr = "Bu kelime/özel ad sözlükte bulunamadı.",
        pos = null,
        track = null,
        isInflected = false,
        inflectionLabel = null,
        isPhrase = false,
        phraseCategoryLabel = null,
        phraseNote = null,
        alternatives = emptyList(),
        components = emptyList(),
        examples = emptyList(),
        selectedEnglishWordIndices = setOf(wordIndex),
        alignedTurkishWordIndices = emptySet(),
        found = false,
    )
}
