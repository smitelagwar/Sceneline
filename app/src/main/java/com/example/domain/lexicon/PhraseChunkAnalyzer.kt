package com.example.domain.lexicon

import com.example.core.model.AnalyzedSentence
import com.example.core.model.IndexedSentenceToken
import com.example.core.model.LexiconExpression
import com.example.core.model.SentenceChunkSpan

/**
 * Ported from smitelagwar/english (`phrase-chunks.ts`):
 * Tokenizes English subtitles with exact UTF-16 character offsets and identifies
 * multi-word expressions (phrasal verbs, idioms, collocations, grammar chunks)
 * with longest-match priority, inflection matching, separable phrasal verb support,
 * and context false-positive guards.
 */
object PhraseChunkAnalyzer {

    private val TOKEN_REGEX = Regex("[A-Za-z]+(?:['\u2019][A-Za-z]+)*(?:-[A-Za-z]+)*|[^A-Za-z]+")

    private val FUTURE_GOING_TO_BLOCKERS = setOf(
        "the", "a", "an", "my", "your", "his", "her", "our", "their", "this", "that",
        "school", "work", "home", "bed", "town", "city", "hospital", "church", "jail",
        "prison", "college", "university", "london", "paris", "istanbul", "ankara", "europe",
    )

    private val MODAL_HAVE_TO_BLOCKERS = setOf(
        "the", "a", "an", "my", "your", "his", "her", "our", "their", "this", "that",
    )

    private val SEPARABLE_CLAUSE_BREAKERS = setOf(
        "and", "or", "but", "because", "if", "when", "while", "before", "after", "that",
        "which", "who", "where", "although", "though", "until", "unless", "since",
    )

    private val SEPARABLE_OBJECT_ALLOWED_WORDS = setOf(
        "me", "you", "him", "her", "it", "us", "them", "myself", "yourself", "himself", "herself",
        "itself", "ourselves", "themselves", "this", "that", "these", "those", "the", "a", "an",
        "my", "your", "his", "our", "their", "some", "any", "all", "everything", "something", "nothing",
    )

    private val INTRANSITIVE_PARTICLE_ALLOWED_NEXT = setOf(
        "", "and", "or", "but", "because", "if", "when", "while", "before", "after",
        "early", "late", "quickly", "slowly", "again", "today", "tomorrow", "tonight",
        "now", "then", "here", "there", "together", "alone", "soon", "well", "too",
    )

    private val PUNCTUATION_BREAK_REGEX = Regex("[,.;:!?—–()\"“”]")

    fun tokenize(sentence: String): List<IndexedSentenceToken> {
        if (sentence.isEmpty()) return emptyList()
        val tokens = mutableListOf<IndexedSentenceToken>()
        var tokenIdx = 0
        var wordIdx = 0
        for (match in TOKEN_REGEX.findAll(sentence)) {
            val raw = match.value
            val isWord = raw.any { it.isLetter() }
            val normalized = if (isWord) TextNormalizer.cleanWordToken(raw) else ""
            tokens.add(
                IndexedSentenceToken(
                    text = raw,
                    normalized = normalized,
                    isWord = isWord,
                    tokenIndex = tokenIdx,
                    wordIndex = if (isWord) wordIdx else -1,
                    startChar = match.range.first,
                    endChar = match.range.last + 1,
                ),
            )
            tokenIdx++
            if (isWord) wordIdx++
        }
        return tokens
    }

    /**
     * Collects all normalized verb/noun root candidates for every word in the sentence so
     * Room can fetch only matching `lexicon_expressions` by indexed `firstWord` in a single query.
     */
    fun collectCandidateFirstWords(tokens: List<IndexedSentenceToken>): List<String> {
        val candidates = LinkedHashSet<String>()
        for (tok in tokens) {
            if (!tok.isWord || tok.normalized.isEmpty()) continue
            candidates.add(tok.normalized)
            for (v in EnglishMorphology.getVerbBaseCandidates(tok.normalized)) {
                candidates.add(v)
            }
            for (n in EnglishMorphology.getNounBaseCandidates(tok.normalized)) {
                candidates.add(n)
            }
            // Handle passive/get+past-participle like "held" -> "hold" (already in getVerbBaseCandidates)
        }
        return candidates.toList()
    }

    fun analyze(
        sentence: String,
        candidateExpressions: List<LexiconExpression>,
    ): AnalyzedSentence {
        val tokens = tokenize(sentence)
        val wordTokens = tokens.filter { it.isWord }
        if (wordTokens.size < 2 || candidateExpressions.isEmpty()) {
            return AnalyzedSentence(sentence = sentence, tokens = tokens, chunks = emptyList())
        }

        val byFirstWord = candidateExpressions.groupBy { it.firstWord }

        data class MatchCandidate(
            val expr: LexiconExpression,
            val wordIndices: List<Int>,
            val tokenIndices: List<Int>,
            val score: Int,
        )

        val allMatches = mutableListOf<MatchCandidate>()

        for (wIdx in wordTokens.indices) {
            val tok = wordTokens[wIdx]
            val firstCandidates = LinkedHashSet<String>()
            firstCandidates.add(tok.normalized)
            firstCandidates.addAll(EnglishMorphology.getVerbBaseCandidates(tok.normalized))
            firstCandidates.addAll(EnglishMorphology.getNounBaseCandidates(tok.normalized))

            val possibleExprs = firstCandidates.flatMap { byFirstWord[it].orEmpty() }.distinctBy { it.phraseKey to it.lexiconId }
            if (possibleExprs.isEmpty()) continue

            for (expr in possibleExprs) {
                val phraseWords = expr.phraseKey.split(" ").filter { it.isNotEmpty() }
                if (phraseWords.size < 2) continue

                // 1) Try contiguous match starting at wIdx
                if (wIdx + phraseWords.size <= wordTokens.size) {
                    val contiguousMatch = matchesContiguous(wordTokens, tokens, wIdx, phraseWords, expr)
                    if (contiguousMatch && passesContextGuard(wordTokens, tokens, wIdx, wIdx + phraseWords.size - 1, expr)) {
                        val matchedWordIndices = (wIdx until wIdx + phraseWords.size).toList()
                        val matchedTokenIndices = matchedWordIndices.map { wordTokens[it].tokenIndex }
                        val priorityBonus = (if (expr.lexiconId != null) 6 else 0) +
                            (if (expr.category == "phrasal_verb" || expr.category == "idiom") 4 else 0)
                        val score = phraseWords.size * 100 + priorityBonus
                        allMatches.add(MatchCandidate(expr, matchedWordIndices, matchedTokenIndices, score))
                        continue
                    }
                }

                // 2) Try separable 2-word phrasal verb match (e.g. "turn it off", "pick the phone up")
                if (expr.separable && phraseWords.size == 2) {
                    val headMatched = tokenMatchesWord(tok.normalized, phraseWords[0], allowVerbInflect = true, allowNounPlural = false)
                    if (headMatched) {
                        val particle = phraseWords[1]
                        val maxGap = minOf(3, wordTokens.size - 1 - wIdx)
                        for (gap in 1..maxGap) {
                            val particleWordIdx = wIdx + gap + 1
                            if (particleWordIdx >= wordTokens.size) break
                            if (hasHardPunctuationBetween(tokens, wordTokens[wIdx].tokenIndex, wordTokens[particleWordIdx].tokenIndex)) {
                                break
                            }
                            val middleWords = (wIdx + 1 until particleWordIdx).map { wordTokens[it].normalized }
                            if (middleWords.any { it in SEPARABLE_CLAUSE_BREAKERS }) break
                            // Require short natural NP or pronoun in the gap
                            val validGap = middleWords.size == 1 ||
                                middleWords.first() in SEPARABLE_OBJECT_ALLOWED_WORDS
                            if (!validGap) continue

                            if (wordTokens[particleWordIdx].normalized == particle) {
                                if (passesContextGuard(wordTokens, tokens, wIdx, particleWordIdx, expr)) {
                                    val matchedWordIndices = listOf(wIdx, particleWordIdx)
                                    val matchedTokenIndices = matchedWordIndices.map { wordTokens[it].tokenIndex }
                                    val score = 190 + (if (expr.lexiconId != null) 6 else 0) - gap
                                    allMatches.add(MatchCandidate(expr, matchedWordIndices, matchedTokenIndices, score))
                                    break
                                }
                            }
                        }
                    }
                }
            }
        }

        // Greedy longest-match non-overlapping selection
        val sorted = allMatches.sortedWith(
            compareByDescending<MatchCandidate> { it.score }
                .thenBy { it.wordIndices.first() },
        )
        val claimedWords = HashSet<Int>()
        val selected = mutableListOf<SentenceChunkSpan>()

        for ((idx, candidate) in sorted.withIndex()) {
            if (candidate.wordIndices.any { it in claimedWords }) continue
            claimedWords.addAll(candidate.wordIndices)
            val expr = candidate.expr
            val resolvedTr = resolveContextualPhraseTr(wordTokens, candidate.wordIndices, expr)
            selected.add(
                SentenceChunkSpan(
                    id = "chunk_${idx}_${expr.phraseKey}",
                    phraseKey = expr.phraseKey,
                    phrase = expr.phrase,
                    tr = resolvedTr,
                    category = expr.category,
                    categoryLabelTr = expr.categoryLabelTr,
                    track = expr.track,
                    lexiconId = expr.lexiconId,
                    tokenIndices = candidate.tokenIndices,
                    wordIndices = candidate.wordIndices,
                    separable = expr.separable && candidate.wordIndices.last() - candidate.wordIndices.first() > 1,
                    note = expr.note,
                ),
            )
        }

        selected.sortBy { it.wordIndices.first() }
        return AnalyzedSentence(sentence = sentence, tokens = tokens, chunks = selected)
    }

    private fun matchesContiguous(
        wordTokens: List<IndexedSentenceToken>,
        allTokens: List<IndexedSentenceToken>,
        startWordIdx: Int,
        phraseWords: List<String>,
        expr: LexiconExpression,
    ): Boolean {
        val endWordIdx = startWordIdx + phraseWords.size - 1
        if (hasHardPunctuationBetween(allTokens, wordTokens[startWordIdx].tokenIndex, wordTokens[endWordIdx].tokenIndex)) {
            return false
        }
        for (i in phraseWords.indices) {
            val surface = wordTokens[startWordIdx + i].normalized
            val target = phraseWords[i]
            val allowVerb = (i == 0 && (expr.verbInflect || expr.category == "phrasal_verb"))
            val allowNoun = (i == phraseWords.lastIndex && expr.nounPlural)
            if (!tokenMatchesWord(surface, target, allowVerbInflect = allowVerb, allowNounPlural = allowNoun)) {
                return false
            }
        }
        return true
    }

    private fun tokenMatchesWord(
        surface: String,
        target: String,
        allowVerbInflect: Boolean,
        allowNounPlural: Boolean,
    ): Boolean {
        if (surface == target) return true
        if (allowVerbInflect && target in EnglishMorphology.getVerbBaseCandidates(surface)) return true
        if (allowNounPlural && target in EnglishMorphology.getNounBaseCandidates(surface)) return true
        return false
    }

    private fun hasHardPunctuationBetween(
        tokens: List<IndexedSentenceToken>,
        startTokenIdx: Int,
        endTokenIdx: Int,
    ): Boolean {
        for (i in (startTokenIdx + 1) until endTokenIdx) {
            val tok = tokens[i]
            if (!tok.isWord && PUNCTUATION_BREAK_REGEX.containsMatchIn(tok.text)) {
                return true
            }
        }
        return false
    }

    private fun passesContextGuard(
        wordTokens: List<IndexedSentenceToken>,
        allTokens: List<IndexedSentenceToken>,
        startWordIdx: Int,
        endWordIdx: Int,
        expr: LexiconExpression,
    ): Boolean {
        val nextWord = wordTokens.getOrNull(endWordIdx + 1)?.normalized ?: ""
        val nextPunctuation = allTokens.getOrNull(wordTokens[endWordIdx].tokenIndex + 1)?.let {
            !it.isWord && PUNCTUATION_BREAK_REGEX.containsMatchIn(it.text)
        } ?: true

        return when (expr.guardMode) {
            "future_going_to" -> nextWord.isNotEmpty() && nextWord !in FUTURE_GOING_TO_BLOCKERS
            "modal_have_to" -> nextWord.isNotEmpty() && nextWord !in MODAL_HAVE_TO_BLOCKERS
            "intransitive_particle" -> nextPunctuation || nextWord in INTRANSITIVE_PARTICLE_ALLOWED_NEXT
            else -> true
        }
    }

    private fun resolveContextualPhraseTr(
        wordTokens: List<IndexedSentenceToken>,
        wordIndices: List<Int>,
        expr: LexiconExpression,
    ): String {
        val participleTr = expr.participleTr
        if (participleTr.isNullOrBlank()) return expr.tr
        val firstIdx = wordIndices.first()
        val prev = wordTokens.getOrNull(firstIdx - 1)?.normalized
        val firstSurface = wordTokens[firstIdx].normalized
        val looksParticiple = firstSurface.endsWith("ed") || firstSurface.endsWith("en") || firstSurface == "burnt"
        val afterBeOrFeeling = prev in setOf("am", "is", "are", "was", "were", "feel", "felt", "feeling", "get", "got", "very", "so", "really", "completely", "totally")
        return if (looksParticiple && afterBeOrFeeling) participleTr else expr.tr
    }
}
