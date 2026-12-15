package com.example.domain.lexicon

import com.example.core.model.TurkishAlignmentResult
import com.example.core.model.TurkishSentenceToken

/**
 * Ported from smitelagwar/english (`turkish-alignment.ts`):
 * Aligns a tapped English word or multi-word phrase (with its Turkish glosses)
 * against the Turkish subtitle line using Turkish vowel harmony, consonant softening,
 * nominal/verbal suffix chain validation, and strict confidence thresholds.
 */
object TurkishAlignmentEngine {

    private val TR_TOKEN_REGEX = Regex("[\\p{L}\\p{N}]+(?:['\u2019][\\p{L}\\p{N}]+)*|[^\\p{L}\\p{N}]+")

    private val BACK_VOWELS = setOf('a', 'ı', 'o', 'u')
    private val FRONT_VOWELS = setOf('e', 'i', 'ö', 'ü')
    private val ALL_VOWELS = BACK_VOWELS + FRONT_VOWELS

    private val TURKISH_STOPWORDS = setOf(
        "bir", "ve", "veya", "ile", "da", "de", "ki", "bu", "şu", "o", "mi", "mı", "mu", "mü",
        "en", "çok", "daha", "için", "gibi", "kadar", "olan", "olarak", "ama", "fakat", "ancak",
        "ya", "hem", "ne", "ise", "diye", "değil", "var", "yok",
    )

    private val GLOSS_META_WORDS = setOf(
        "birini", "bir şeyi", "birşey", "birsey", "birine", "birinin", "birinden", "birini",
        "mecaz", "günlük", "resmi", "argo", "kısaltma", "geçişsiz", "geçişli", "olumsuz",
        "çoğul", "tekil", "sıfat", "isim", "fiil", "zarf", "edat", "zamir", "bağlaç",
    )

    // Common Turkish nominal & verbal suffix chunks ordered longest-first for greedy validation
    private val TURKISH_SUFFIX_CHUNKS = listOf(
        "mamalıyız", "memeliyiz", "mamalı", "memeli",
        "üyordum", "uyordum", "ıyordum", "iyordum", "yordum", "yorsun", "yordu", "yoruz", "yorlar",
        "eceğim", "acağım", "eceksin", "acaksın", "eceğiz", "acağız", "ecek", "acak",
        "ebilir", "abilir", "ebilmek", "abilmek",
        "lerden", "lardan", "lerine", "larına", "lerini", "larını", "lerim", "larım",
        "lerimiz", "larımız", "leriniz", "larınız", "lerde", "larda",
        "mizin", "mızın", "muzun", "müzün", "imiz", "ımız", "umuz", "ümüz",
        "iniz", "ınız", "unuz", "ünüz", "leri", "ları", "ler", "lar",
        "deki", "daki", "teki", "taki", "nden", "ndan", "nden", "den", "dan", "ten", "tan",
        "nin", "nın", "nun", "nün", "in", "ın", "un", "ün",
        "nde", "nda", "de", "da", "te", "ta",
        "sine", "sına", "sine", "ine", "ına", "une", "üne", "ye", "ya", "ne", "na",
        "işine", "ışına", "uşuna", "üşüne", "işi", "ışı", "uşu", "üşü",
        "lik", "lık", "luk", "lük", "li", "lı", "lu", "lü", "siz", "sız", "suz", "süz",
        "mak", "mek", "yor", "miş", "mış", "muş", "müş", "di", "dı", "du", "dü", "ti", "tı", "tu", "tü",
        "im", "ım", "um", "üm", "sin", "sın", "sun", "sün", "iz", "ız", "uz", "üz",
        "si", "sı", "su", "sü", "ni", "nı", "nu", "nü", "yi", "yı", "yu", "yü",
        "e", "a", "i", "ı", "u", "ü", "m", "n", "k",
    )

    private val SOFTENED_STEM_PAIRS = mapOf(
        'p' to 'b',
        'ç' to 'c',
        't' to 'd',
        'k' to 'ğ',
    )

    fun tokenizeTurkishSentence(sentence: String): List<TurkishSentenceToken> {
        if (sentence.isEmpty()) return emptyList()
        val out = mutableListOf<TurkishSentenceToken>()
        var wordIdx = 0
        for (match in TR_TOKEN_REGEX.findAll(sentence)) {
            val raw = match.value
            val isWord = raw.any { it.isLetterOrDigit() }
            val norm = if (isWord) TextNormalizer.normalizeTurkish(raw) else ""
            val folded = if (isWord) TextNormalizer.foldTurkishAscii(norm) else ""
            out.add(
                TurkishSentenceToken(
                    text = raw,
                    normalized = norm,
                    folded = folded,
                    isWord = isWord,
                    wordIndex = if (isWord) wordIdx else -1,
                    startChar = match.range.first,
                    endChar = match.range.last + 1,
                ),
            )
            if (isWord) wordIdx++
        }
        return out
    }

    fun isVowelHarmonyCompatible(stem: String, suffix: String): Boolean {
        val lastStemVowel = stem.lastOrNull { it in ALL_VOWELS } ?: return true
        val firstSuffixVowel = suffix.firstOrNull { it in ALL_VOWELS } ?: return true
        // Loanword/invariant exceptions like -yor, -ken, -ki
        if (suffix.startsWith("yor") || suffix.startsWith("ken") || suffix.startsWith("ki")) return true
        val stemBack = lastStemVowel in BACK_VOWELS
        val suffixBack = firstSuffixVowel in BACK_VOWELS
        return stemBack == suffixBack
    }

    /**
     * Checks whether [remainder] after a Turkish stem forms a plausible Turkish
     * inflectional/derivational suffix chain (respecting vowel harmony).
     */
    fun isValidTurkishSuffixChain(stem: String, remainder: String): Boolean {
        if (remainder.isEmpty()) return true
        val cleanRem = remainder.removePrefix("'")
        if (cleanRem.isEmpty()) return true
        if (cleanRem.length > 14) return false

        var pos = 0
        var steps = 0
        var currentStem = stem
        while (pos < cleanRem.length && steps < 5) {
            val sub = cleanRem.substring(pos)
            val matched = TURKISH_SUFFIX_CHUNKS.firstOrNull { chunk ->
                sub.startsWith(chunk) && (steps > 0 || isVowelHarmonyCompatible(currentStem, chunk))
            } ?: return false
            currentStem += matched
            pos += matched.length
            steps++
        }
        return pos == cleanRem.length
    }

    private fun stemVariantsForGlossWord(word: String): List<String> {
        val norm = TextNormalizer.normalizeTurkish(word).trim('\'', '-', '.', ',', '?', '!')
        if (norm.length < 2) return emptyList()
        val variants = LinkedHashSet<String>()
        variants.add(norm)

        // Infinitive verb stem stripping ("oyalanmak" -> "oyalan", "düşünmek" -> "düşün", "gitmek" -> "git", "gid")
        if ((norm.endsWith("mek") || norm.endsWith("mak")) && norm.length >= 5) {
            val root = norm.dropLast(3)
            variants.add(root)
            // Present progressive narrow vowel drop ("oynamak" -> "oyn", "beklemek" -> "bekl")
            if (root.length >= 4 && (root.endsWith('a') || root.endsWith('e'))) {
                variants.add(root.dropLast(1))
            }
            // Consonant softening on root end ("git" -> "gid", "et" -> "ed", "yap" -> "yab")
            SOFTENED_STEM_PAIRS[root.last()]?.let { soft ->
                variants.add(root.dropLast(1) + soft)
            }
        } else if (norm.length >= 3) {
            SOFTENED_STEM_PAIRS[norm.last()]?.let { soft ->
                variants.add(norm.dropLast(1) + soft)
            }
        }
        return variants.toList()
    }

    private fun parseGlossCandidates(glosses: List<String>): List<List<String>> {
        val phrases = mutableListOf<List<String>>()
        val seen = HashSet<String>()
        for (rawGloss in glosses) {
            // Strip parenthetical hints before splitting clauses
            val stripped = rawGloss.replace(Regex("\\([^)]*\\)"), " ")
            val segments = stripped.split(',', ';', '/', '—', '–')
            for (seg in segments) {
                val words = TextNormalizer.normalizeTurkish(seg)
                    .split(Regex("[^\\p{L}\\p{N}]+"))
                    .filter { it.length >= 2 && it !in GLOSS_META_WORDS }
                if (words.isEmpty()) continue
                val key = words.joinToString(" ")
                if (seen.add(key)) {
                    phrases.add(words)
                }
                // Also add meaningful content words inside multi-word Turkish glosses
                for (w in words) {
                    if (w.length >= 3 && w !in TURKISH_STOPWORDS && seen.add(w)) {
                        phrases.add(listOf(w))
                    }
                }
            }
        }
        return phrases
    }

    private fun singleWordMatchScore(candidateWord: String, sentenceToken: TurkishSentenceToken): Float {
        if (candidateWord in TURKISH_STOPWORDS && sentenceToken.normalized != candidateWord) return 0f
        val tokNorm = sentenceToken.normalized.substringBefore('\'')
        if (tokNorm.isEmpty()) return 0f
        if (tokNorm == candidateWord) return 1.0f

        val variants = stemVariantsForGlossWord(candidateWord)
        for (stem in variants) {
            if (stem.length < 2) continue
            if (tokNorm == stem) return 0.96f
            if (stem.length >= 3 && tokNorm.startsWith(stem)) {
                val remainder = tokNorm.removePrefix(stem)
                if (isValidTurkishSuffixChain(stem, remainder)) {
                    val coverage = stem.length.toFloat() / tokNorm.length.toFloat()
                    return (0.78f + coverage * 0.16f).coerceAtMost(0.94f)
                }
            }
            // Folded fallback for rare diacritic mismatch (only for stems >= 4 chars)
            val stemFolded = TextNormalizer.foldTurkishAscii(stem)
            val tokFolded = sentenceToken.folded.substringBefore('\'')
            if (stemFolded.length >= 4 && tokFolded.startsWith(stemFolded)) {
                val rem = tokFolded.removePrefix(stemFolded)
                if (rem.length <= 8) {
                    return 0.72f
                }
            }
        }
        return 0f
    }

    /**
     * Aligns tapped English selection + its Turkish glosses onto the Turkish subtitle sentence.
     * Returns matched Turkish word indices ONLY when confidence >= 0.72 (no low-confidence guesses).
     */
    fun alignSelectionToTurkish(
        englishSurface: String,
        englishLemma: String,
        turkishGlosses: List<String>,
        turkishSentence: String,
    ): TurkishAlignmentResult {
        val tokens = tokenizeTurkishSentence(turkishSentence)
        val wordTokens = tokens.filter { it.isWord }
        if (wordTokens.isEmpty()) {
            return TurkishAlignmentResult(tokens = tokens, matchedWordIndices = emptySet(), confidence = 0f)
        }

        // 1) Direct proper noun / Latin / cognate match (e.g. "Cornu", "aspersum", "Latin" -> "Latince")
        val enNorm = TextNormalizer.cleanWordToken(englishSurface)
        val enFolded = TextNormalizer.foldTurkishAscii(enNorm)
        if (enFolded.length >= 4) {
            for (wt in wordTokens) {
                val baseFolded = wt.folded.substringBefore('\'')
                if (baseFolded == enFolded || (baseFolded.startsWith(enFolded) && baseFolded.length - enFolded.length <= 4)) {
                    return TurkishAlignmentResult(
                        tokens = tokens,
                        matchedWordIndices = setOf(wt.wordIndex),
                        confidence = 0.95f,
                    )
                }
            }
        }

        // 2) Match Turkish gloss candidates (preferring multi-word matches over single words)
        val candidates = parseGlossCandidates(turkishGlosses)
        var bestScore = 0f
        var bestIndices: Set<Int> = emptySet()

        for (candWords in candidates) {
            if (candWords.size >= 2) {
                // Sliding window for multi-word Turkish gloss (e.g. "zor durumda", "ekstra puan")
                val n = candWords.size
                for (i in 0..(wordTokens.size - n)) {
                    var sum = 0f
                    var allMatched = true
                    for (j in 0 until n) {
                        val s = singleWordMatchScore(candWords[j], wordTokens[i + j])
                        if (s < 0.70f) {
                            allMatched = false
                            break
                        }
                        sum += s
                    }
                    if (allMatched) {
                        val avg = (sum / n) + 0.12f
                        if (avg > bestScore) {
                            bestScore = avg
                            bestIndices = (i until i + n).map { wordTokens[it].wordIndex }.toSet()
                        }
                    }
                }
            } else {
                val single = candWords.first()
                for (wt in wordTokens) {
                    val s = singleWordMatchScore(single, wt)
                    if (s > bestScore) {
                        bestScore = s
                        bestIndices = setOf(wt.wordIndex)
                    }
                }
            }
        }

        // Strict threshold: never highlight weak/accidental matches
        return if (bestScore >= 0.72f) {
            TurkishAlignmentResult(
                tokens = tokens,
                matchedWordIndices = bestIndices,
                confidence = bestScore.coerceAtMost(1.0f),
            )
        } else {
            TurkishAlignmentResult(
                tokens = tokens,
                matchedWordIndices = emptySet(),
                confidence = 0f,
            )
        }
    }
}
