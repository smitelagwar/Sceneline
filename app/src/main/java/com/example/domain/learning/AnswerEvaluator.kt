package com.example.domain.learning

import com.example.core.model.DictationEvaluation
import com.example.core.model.DictationTokenDiff
import com.example.core.model.LessonChoiceOption
import com.example.core.model.TokenDiffKind
import java.text.Normalizer
import java.util.Locale

/**
 * Deterministic normalization, contraction equivalence, token-level Levenshtein alignment,
 * and unambiguous multiple-choice validation (06_ENGLISH_REPO_VE_OGRENME.md).
 */
object AnswerEvaluator {

    private val NON_ALNUM_REGEX = Regex("[^a-z0-9'\\s]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Accepted colloquial/standard English contractions mapped to canonical expanded forms
     * so "mustn't" and "must not" or "c'mon" and "come on" are fairly recognized in dictation/cloze.
     */
    private val CONTRACTION_EXPANSIONS: Map<String, String> = mapOf(
        "c'mon" to "come on",
        "mustn't" to "must not",
        "there's" to "there is",
        "that's" to "that is",
        "she's" to "she is",
        "he's" to "he is",
        "it's" to "it is",
        "we're" to "we are",
        "they're" to "they are",
        "you're" to "you are",
        "i'm" to "i am",
        "i've" to "i have",
        "we've" to "we have",
        "you've" to "you have",
        "they've" to "they have",
        "don't" to "do not",
        "doesn't" to "does not",
        "didn't" to "did not",
        "can't" to "cannot",
        "won't" to "will not",
        "wouldn't" to "would not",
        "shouldn't" to "should not",
        "couldn't" to "could not",
        "isn't" to "is not",
        "aren't" to "are not",
        "wasn't" to "was not",
        "weren't" to "were not",
        "let's" to "let us",
        "i'll" to "i will",
        "we'll" to "we will",
        "she'll" to "she will",
        "he'll" to "he will",
        "what's" to "what is",
        "who's" to "who is",
    )

    fun normalizeEnglishAnswer(raw: String, expandContractions: Boolean = true): String {
        val nfc = Normalizer.normalize(raw, Normalizer.Form.NFC)
        val unified = nfc
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .replace('\u201C', ' ')
            .replace('\u201D', ' ')
            .replace('\u2014', ' ') // em-dash
            .replace('\u2013', ' ') // en-dash
            .replace('-', ' ')
            .lowercase(Locale.ROOT)
        val cleaned = NON_ALNUM_REGEX.replace(unified, " ")
        val tokens = WHITESPACE_REGEX.split(cleaned.trim())
            .filter { it.isNotBlank() }
            .map { token -> token.trim('\'') }
            .filter { it.isNotBlank() }

        if (!expandContractions) {
            return tokens.joinToString(" ")
        }

        val expanded = buildList {
            for (token in tokens) {
                val mapped = CONTRACTION_EXPANSIONS[token]
                if (mapped != null) {
                    addAll(mapped.split(' '))
                } else if (token == "cant") {
                    add("cannot")
                } else if (token == "dont") {
                    addAll(listOf("do", "not"))
                } else if (token == "didnt") {
                    addAll(listOf("did", "not"))
                } else if (token == "mustnt") {
                    addAll(listOf("must", "not"))
                } else if (token == "cmon") {
                    addAll(listOf("come", "on"))
                } else if (token == "mr") {
                    add("mister")
                } else {
                    add(token)
                }
            }
        }
        return expanded.joinToString(" ")
    }

    fun tokenizeForAlignment(raw: String, expandContractions: Boolean = true): List<String> {
        val normalized = normalizeEnglishAnswer(raw, expandContractions = expandContractions)
        return if (normalized.isBlank()) emptyList() else normalized.split(' ')
    }

    /**
     * Checks a cloze answer against expected + accepted variants (contraction/case/punctuation safe).
     */
    fun isClozeAnswerCorrect(
        userInput: String,
        expected: String,
        acceptedVariants: List<String> = emptyList(),
    ): Boolean {
        val normalizedUser = normalizeEnglishAnswer(userInput, expandContractions = true)
        if (normalizedUser.isBlank()) return false
        val candidates = (listOf(expected) + acceptedVariants)
            .map { normalizeEnglishAnswer(it, expandContractions = true) }
            .filter { it.isNotBlank() }
            .toSet()
        return normalizedUser in candidates
    }

    /**
     * Evaluates dictation with token-level Levenshtein alignment (MATCH, SUBSTITUTION, INSERTION, DELETION)
     * across the primary transcript and all accepted variants, selecting the best-matching variant.
     */
    fun evaluateDictation(
        userInput: String,
        expected: String,
        acceptedVariants: List<String> = emptyList(),
    ): DictationEvaluation {
        val candidates = (listOf(expected) + acceptedVariants)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val actualTokens = tokenizeForAlignment(userInput, expandContractions = true)
        var bestEval: DictationEvaluation? = null

        for (candidate in candidates) {
            val expectedTokens = tokenizeForAlignment(candidate, expandContractions = true)
            val eval = alignTokens(
                expectedTokens = expectedTokens,
                actualTokens = actualTokens,
                variantLabel = candidate,
            )
            if (bestEval == null || eval.wordAccuracy > bestEval.wordAccuracy ||
                (eval.wordAccuracy == bestEval.wordAccuracy && eval.isAccepted && !bestEval.isAccepted)
            ) {
                bestEval = eval
            }
        }

        return bestEval ?: DictationEvaluation(
            isAccepted = false,
            exactNormalizedMatch = false,
            matchedVariant = expected,
            wordAccuracy = 0f,
            substitutions = 0,
            insertions = actualTokens.size,
            deletions = 0,
            diffs = actualTokens.map { DictationTokenDiff(TokenDiffKind.INSERTION, null, it) },
        )
    }

    private fun alignTokens(
        expectedTokens: List<String>,
        actualTokens: List<String>,
        variantLabel: String,
    ): DictationEvaluation {
        val n = expectedTokens.size
        val m = actualTokens.size
        val dp = Array(n + 1) { IntArray(m + 1) }

        for (i in 0..n) dp[i][0] = i
        for (j in 0..m) dp[0][j] = j

        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (expectedTokens[i - 1] == actualTokens[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,      // deletion
                    dp[i][j - 1] + 1,      // insertion
                    dp[i - 1][j - 1] + cost, // match or substitution
                )
            }
        }

        // Backtrack optimal token alignment
        val diffs = ArrayList<DictationTokenDiff>(n + m)
        var i = n
        var j = m
        var substitutions = 0
        var insertions = 0
        var deletions = 0

        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && expectedTokens[i - 1] == actualTokens[j - 1] && dp[i][j] == dp[i - 1][j - 1] -> {
                    diffs.add(DictationTokenDiff(TokenDiffKind.MATCH, expectedTokens[i - 1], actualTokens[j - 1]))
                    i--
                    j--
                }
                i > 0 && j > 0 && dp[i][j] == dp[i - 1][j - 1] + 1 -> {
                    diffs.add(DictationTokenDiff(TokenDiffKind.SUBSTITUTION, expectedTokens[i - 1], actualTokens[j - 1]))
                    substitutions++
                    i--
                    j--
                }
                i > 0 && dp[i][j] == dp[i - 1][j] + 1 -> {
                    diffs.add(DictationTokenDiff(TokenDiffKind.DELETION, expectedTokens[i - 1], null))
                    deletions++
                    i--
                }
                else -> {
                    diffs.add(DictationTokenDiff(TokenDiffKind.INSERTION, null, actualTokens[j - 1]))
                    insertions++
                    j--
                }
            }
        }
        diffs.reverse()

        val editDistance = dp[n][m]
        val denom = maxOf(1, n)
        val accuracy = (1f - editDistance.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
        val exact = editDistance == 0 && n > 0

        return DictationEvaluation(
            isAccepted = exact,
            exactNormalizedMatch = exact,
            matchedVariant = variantLabel,
            wordAccuracy = accuracy,
            substitutions = substitutions,
            insertions = insertions,
            deletions = deletions,
            diffs = diffs,
        )
    }

    /**
     * Validates that a multiple-choice exercise is unambiguous (06_ENGLISH_REPO_VE_OGRENME.md):
     * - At least 2 options
     * - Exact 1 matching correctOptionId
     * - Zero duplicate normalized option texts (prevents two correct answers)
     */
    fun validateMultipleChoiceOptions(
        options: List<LessonChoiceOption>,
        correctOptionId: String,
    ): Boolean {
        if (options.size < 2) return false
        val idSet = options.map { it.id }.toSet()
        if (idSet.size != options.size) return false
        if (options.count { it.id == correctOptionId } != 1) return false

        val normalizedTexts = options.map { opt ->
            opt.text.trim().lowercase(Locale.forLanguageTag("tr"))
                .replace(Regex("\\s+"), " ")
        }
        if (normalizedTexts.any { it.isBlank() }) return false
        return normalizedTexts.toSet().size == options.size
    }
}
