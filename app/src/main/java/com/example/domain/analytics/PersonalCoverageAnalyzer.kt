package com.example.domain.analytics

import com.example.core.model.ClipCoverageReport
import com.example.core.model.DailyStudyPoint
import com.example.core.model.EvidenceSource
import com.example.core.model.FsrsCardState
import com.example.core.model.FsrsDistributionSummary
import com.example.core.model.FsrsReviewState
import com.example.core.model.LexiconTrack
import com.example.core.model.PreClipDeck
import com.example.core.model.PreClipDeckItem
import com.example.core.model.ReviewEvent
import com.example.core.model.SceneClip
import com.example.core.model.SceneWordSearchMatch
import com.example.data.lexicon.LexiconRepository
import com.example.domain.lexicon.EnglishMorphology
import com.example.domain.lexicon.PhraseChunkAnalyzer
import com.example.domain.lexicon.TextNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

/**
 * Computes honest personal lexicon coverage, Pre-Clip Preview Decks, lemma-aware
 * Word -> Scene search, and real 7-day measured review analytics (02 & 07 A7).
 */
class PersonalCoverageAnalyzer(
    private val lexiconRepository: LexiconRepository,
) {
    suspend fun analyzeClipCoverage(
        clip: SceneClip,
        knownTargetKeys: Set<String>,
        knownNormalizedLemmas: Set<String>,
    ): ClipCoverageReport = withContext(Dispatchers.Default) {
        val allWordTokens = mutableListOf<Triple<String, String, Boolean>>() // (raw, norm, isSentenceStart)
        for (cue in clip.cues) {
            val tokens = PhraseChunkAnalyzer.tokenize(cue.textEn).filter { it.isWord }
            tokens.forEachIndexed { idx, tok ->
                allWordTokens.add(Triple(tok.text, tok.normalized, idx == 0))
            }
        }
        if (allWordTokens.isEmpty()) {
            return@withContext ClipCoverageReport(
                clipId = clip.clipId,
                totalWordTokens = 0,
                uniqueContentLemmas = 0,
                studiedLemmaCount = 0,
                studiedTokenCount = 0,
                properNounCount = 0,
                outOfLexiconCount = 0,
                cefrEstimate = clip.cefrEstimate,
            )
        }

        // Batch-collect all candidate normalized & lemmatized forms for a single Room query
        val candidateForms = LinkedHashSet<String>()
        val tokenLemmaCandidates = allWordTokens.map { (raw, norm, _) ->
            val forms = LinkedHashSet<String>()
            forms.add(norm)
            EnglishMorphology.expandContraction(raw)?.let { c ->
                forms.add(c.primaryLemma)
                c.secondaryLemma?.let { forms.add(it) }
            }
            EnglishMorphology.generateMorphologicalLemmas(raw).forEach { forms.add(it.lemma) }
            candidateForms.addAll(forms)
            forms
        }

        val lexiconEntries = lexiconRepository.findEntriesByNormalizedWords(candidateForms.toList())
        val entryByForm = HashMap<String, com.example.core.model.LexiconEntry>(lexiconEntries.size * 2)
        for (entry in lexiconEntries) {
            entryByForm.putIfAbsent(entry.wordClean, entry)
            entryByForm.putIfAbsent(entry.wordNorm, entry)
        }

        val uniqueContentLemmas = LinkedHashSet<String>()
        val studiedContentLemmas = LinkedHashSet<String>()
        var studiedTokenCount = 0
        var properNounCount = 0
        var outOfLexiconCount = 0

        allWordTokens.forEachIndexed { index, (raw, norm, isSentenceStart) ->
            val forms = tokenLemmaCandidates[index]
            val matchedEntry = forms.firstNotNullOfOrNull { entryByForm[it] }

            val looksLikeProperNoun = !isSentenceStart &&
                raw.length >= 2 &&
                raw[0].isUpperCase() &&
                raw.drop(1).any { it.isLowerCase() } &&
                matchedEntry == null

            if (looksLikeProperNoun) {
                properNounCount++
                return@forEachIndexed
            }

            if (matchedEntry == null) {
                if (norm in BASIC_FUNCTION_WORDS || norm.length <= 1) {
                    // Function word not needed as separate content lemma; keep honest count
                } else {
                    outOfLexiconCount++
                }
                return@forEachIndexed
            }

            val canonicalLemma = matchedEntry.wordClean.ifEmpty { norm }
            val isKnown = matchedEntry.id in knownTargetKeys ||
                canonicalLemma in knownNormalizedLemmas ||
                norm in knownNormalizedLemmas ||
                "word:$canonicalLemma" in knownTargetKeys

            if (isKnown) {
                studiedTokenCount++
            }

            if (canonicalLemma !in BASIC_FUNCTION_WORDS && canonicalLemma.length >= 2) {
                uniqueContentLemmas.add(canonicalLemma)
                if (isKnown) {
                    studiedContentLemmas.add(canonicalLemma)
                }
            }
        }

        ClipCoverageReport(
            clipId = clip.clipId,
            totalWordTokens = allWordTokens.size,
            uniqueContentLemmas = uniqueContentLemmas.size,
            studiedLemmaCount = studiedContentLemmas.size,
            studiedTokenCount = studiedTokenCount,
            properNounCount = properNounCount,
            outOfLexiconCount = outOfLexiconCount,
            cefrEstimate = clip.cefrEstimate,
        )
    }

    /**
     * Builds a Pre-Clip Preview Deck containing up to [maxItems] real expressions & content
     * words present in the clip's cues, prioritizing unstudied phrases and B1/B2/A2 vocabulary.
     */
    suspend fun buildPreClipDeck(
        clip: SceneClip,
        knownTargetKeys: Set<String>,
        knownNormalizedLemmas: Set<String>,
        maxItems: Int = 6,
    ): PreClipDeck = withContext(Dispatchers.Default) {
        val coverage = analyzeClipCoverage(clip, knownTargetKeys, knownNormalizedLemmas)
        val deckItems = mutableListOf<PreClipDeckItem>()
        val seenTerms = HashSet<String>()

        // 1. Multi-word phrases/phrasal verbs actually occurring in the clip's cues
        for (cue in clip.cues) {
            val tokens = PhraseChunkAnalyzer.tokenize(cue.textEn)
            val firstWords = PhraseChunkAnalyzer.collectCandidateFirstWords(tokens)
            if (firstWords.isEmpty()) continue
            val expressions = lexiconRepository.findExpressionsByFirstWords(firstWords)
            val analyzed = PhraseChunkAnalyzer.analyze(cue.textEn, expressions)
            for (chunk in analyzed.chunks) {
                val key = chunk.phraseKey
                if (seenTerms.add(key)) {
                    val targetKey = chunk.lexiconId ?: "expr:$key"
                    val studied = targetKey in knownTargetKeys || key in knownNormalizedLemmas
                    deckItems.add(
                        PreClipDeckItem(
                            targetKey = targetKey,
                            lexiconId = chunk.lexiconId,
                            termEn = chunk.phrase,
                            meaningTr = chunk.tr,
                            track = chunk.track,
                            pos = chunk.categoryLabelTr,
                            isPhrase = true,
                            cueId = cue.cueId,
                            cueStartMs = cue.startMs,
                            cueTextEn = cue.textEn,
                            cueTextTr = cue.textTr,
                            alreadyStudied = studied,
                        ),
                    )
                }
            }
        }

        // 2. High-value single content words from cues backed by the 9,452-entry lexicon
        val cueTokenPairs = clip.cues.flatMap { cue ->
            PhraseChunkAnalyzer.tokenize(cue.textEn)
                .filter { it.isWord && it.normalized.length >= 3 && it.normalized !in BASIC_FUNCTION_WORDS }
                .map { token -> cue to token }
        }
        val allLookupForms = LinkedHashSet<String>()
        cueTokenPairs.forEach { (_, tok) ->
            allLookupForms.add(tok.normalized)
            EnglishMorphology.generateMorphologicalLemmas(tok.text).forEach { allLookupForms.add(it.lemma) }
        }
        val entries = lexiconRepository.findEntriesByNormalizedWords(allLookupForms.toList())
        val entryByForm = HashMap<String, com.example.core.model.LexiconEntry>(entries.size * 2)
        for (e in entries) {
            entryByForm.putIfAbsent(e.wordClean, e)
            entryByForm.putIfAbsent(e.wordNorm, e)
        }

        val wordCandidates = mutableListOf<Pair<Int, PreClipDeckItem>>()
        for ((cue, tok) in cueTokenPairs) {
            val forms = buildList {
                add(tok.normalized)
                EnglishMorphology.generateMorphologicalLemmas(tok.text).forEach { add(it.lemma) }
            }
            val entry = forms.firstNotNullOfOrNull { entryByForm[it] } ?: continue
            val normLemma = entry.wordClean.ifEmpty { tok.normalized }
            if (normLemma in BASIC_FUNCTION_WORDS || !seenTerms.add(normLemma)) continue

            val studied = entry.id in knownTargetKeys || normLemma in knownNormalizedLemmas
            // Prioritize unstudied + richer CEFR levels (B1/B2/A2 > A1)
            val levelWeight = when (entry.track.uppercase(Locale.ROOT)) {
                "B2" -> 50
                "B1" -> 45
                "C1" -> 42
                "A2" -> 35
                "PHRASAL" -> 55
                else -> 20
            }
            val score = levelWeight + (if (!studied) 40 else 0) + (entry.word.length.coerceAtMost(10))
            wordCandidates.add(
                score to PreClipDeckItem(
                    targetKey = entry.id,
                    lexiconId = entry.id,
                    termEn = entry.word,
                    meaningTr = entry.tr,
                    track = entry.track,
                    pos = entry.pos,
                    isPhrase = false,
                    cueId = cue.cueId,
                    cueStartMs = cue.startMs,
                    cueTextEn = cue.textEn,
                    cueTextTr = cue.textTr,
                    alreadyStudied = studied,
                ),
            )
        }

        val sortedPhrases = deckItems.sortedWith(
            compareBy<PreClipDeckItem> { it.alreadyStudied }
                .thenByDescending { LexiconTrack.priorityOf(it.track ?: "A2") },
        )
        val sortedWords = wordCandidates.sortedByDescending { it.first }.map { it.second }
        val combined = (sortedPhrases + sortedWords).take(maxItems)

        PreClipDeck(
            clipId = clip.clipId,
            clipTitle = clip.title,
            coverage = coverage,
            items = combined,
        )
    }

    companion object {
        private val BASIC_FUNCTION_WORDS = setOf(
            "a", "an", "the", "and", "or", "but", "if", "so", "to", "of", "in", "on", "at",
            "for", "with", "by", "from", "as", "is", "am", "are", "was", "were", "be", "been",
            "being", "it", "its", "this", "that", "these", "those", "i", "you", "he", "she",
            "we", "they", "me", "him", "her", "us", "them", "my", "your", "his", "our", "their",
            "do", "does", "did", "have", "has", "had", "not", "no", "yes", "oh", "ah", "um",
            "uh", "ok", "okay", "hey", "hi", "just", "all", "can", "will", "would", "could",
            "what", "who", "how", "why", "when", "where", "there", "here", "up", "out", "now",
        )

        /**
         * Word -> Scene search across licensed clips (02_URUN_UX_VE_RAKIPLER.md).
         * Matches exact word/phrase OR English morphological lemma (e.g., querying "hold up"
         * finds "held up"; querying "go" finds "went") strictly within actual clip cues.
         * Never tags a clip unless an actual cue contains the match.
         */
        fun searchScenesByWordOrLemma(
            clips: List<SceneClip>,
            rawQuery: String,
        ): List<SceneWordSearchMatch> {
            val trimmed = rawQuery.trim()
            if (trimmed.length < 2) return emptyList()
            val normQueryEn = TextNormalizer.normalizeEnglish(trimmed)
            val normQueryTr = TextNormalizer.normalizeTurkish(trimmed)
            val queryTokens = normQueryEn.split(' ').filter { it.isNotBlank() }
            if (queryTokens.isEmpty()) return emptyList()

            val queryLemmas = LinkedHashSet<String>().apply {
                add(queryTokens.first())
                EnglishMorphology.generateMorphologicalLemmas(queryTokens.first()).forEach { add(it.lemma) }
            }

            val results = mutableListOf<SceneWordSearchMatch>()
            for (clip in clips) {
                var matchedForClip: SceneWordSearchMatch? = null
                for (cue in clip.cues) {
                    val cueEnNorm = TextNormalizer.normalizeEnglish(cue.textEn)
                    val cueTrNorm = TextNormalizer.normalizeTurkish(cue.textTr)

                    // 1) Exact substring / phrase match in EN or TR cue
                    if (cueEnNorm.contains(normQueryEn) || cueTrNorm.contains(normQueryTr)) {
                        matchedForClip = SceneWordSearchMatch(
                            clip = clip,
                            cue = cue,
                            matchedSurface = trimmed,
                            matchedViaLemma = false,
                        )
                        break
                    }

                    // 2) Lemma / inflected form match in EN cue tokens
                    val cueWords = PhraseChunkAnalyzer.tokenize(cue.textEn).filter { it.isWord }
                    if (queryTokens.size == 1) {
                        val hit = cueWords.firstOrNull { w ->
                            w.normalized in queryLemmas ||
                                EnglishMorphology.generateMorphologicalLemmas(w.text)
                                    .any { it.lemma in queryLemmas }
                        }
                        if (hit != null) {
                            matchedForClip = SceneWordSearchMatch(
                                clip = clip,
                                cue = cue,
                                matchedSurface = hit.text,
                                matchedViaLemma = true,
                            )
                            break
                        }
                    } else {
                        // Multi-word phrase with inflected head verb (e.g., "hold up" -> "held up")
                        val tailTokens = queryTokens.drop(1)
                        val headHitIndex = cueWords.indices.firstOrNull { idx ->
                            val head = cueWords[idx]
                            val headMatches = head.normalized in queryLemmas ||
                                EnglishMorphology.generateMorphologicalLemmas(head.text)
                                    .any { it.lemma in queryLemmas }
                            if (!headMatches) return@firstOrNull false
                            // Check remaining tokens appear in order within a short window (allows separable phrasal verbs)
                            var cursor = idx + 1
                            tailTokens.all { needed ->
                                val windowEnd = (cursor + 3).coerceAtMost(cueWords.size)
                                val foundAt = (cursor until windowEnd).firstOrNull { j ->
                                    cueWords[j].normalized == needed
                                }
                                if (foundAt != null) {
                                    cursor = foundAt + 1
                                    true
                                } else {
                                    false
                                }
                            }
                        }
                        if (headHitIndex != null) {
                            val surfaceSpan = cueWords
                                .subList(headHitIndex, (headHitIndex + queryTokens.size + 1).coerceAtMost(cueWords.size))
                                .joinToString(" ") { it.text }
                            matchedForClip = SceneWordSearchMatch(
                                clip = clip,
                                cue = cue,
                                matchedSurface = surfaceSpan,
                                matchedViaLemma = true,
                            )
                            break
                        }
                    }
                }
                if (matchedForClip != null) {
                    results.add(matchedForClip)
                }
            }
            return results
        }

        /**
         * Groups ONLY real measured [ReviewEvent] records (excluding [EvidenceSource.SELF_REPORT])
         * into the trailing 7 calendar days. Zero fabricated activity.
         */
        fun computeWeeklyMeasuredActivity(
            events: List<ReviewEvent>,
            nowEpochMs: Long = System.currentTimeMillis(),
        ): List<DailyStudyPoint> {
            val measured = events.filter { it.evidenceSource != EvidenceSource.SELF_REPORT }
            val dayNames = listOf("Paz", "Pzt", "Sal", "Çar", "Per", "Cum", "Cmt")
            val cal = Calendar.getInstance()
            cal.timeInMillis = nowEpochMs
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val todayStartMs = cal.timeInMillis
            val dayMs = 24L * 60L * 60L * 1000L

            return (6 downTo 0).map { daysAgo ->
                val start = todayStartMs - daysAgo * dayMs
                val end = start + dayMs
                val bucket = measured.filter { it.createdAtEpochMs in start until end }
                val dayCal = Calendar.getInstance().apply { timeInMillis = start }
                val label = if (daysAgo == 0) {
                    "Bugün"
                } else {
                    dayNames[(dayCal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
                }
                DailyStudyPoint(
                    dayLabelTr = label,
                    measuredAttempts = bucket.size,
                    correctAttempts = bucket.count { it.isCorrect },
                )
            }
        }

        fun computeFsrsDistribution(
            states: List<FsrsReviewState>,
            nowEpochMs: Long = System.currentTimeMillis(),
        ): FsrsDistributionSummary {
            val dueNow = states.count { it.nextDueAtEpochMs <= nowEpochMs }
            val mature = states.count { it.stabilityDays >= 21.0 && it.cardState == FsrsCardState.REVIEW }
            val learning = states.count {
                it.cardState == FsrsCardState.NEW ||
                    it.cardState == FsrsCardState.LEARNING ||
                    it.cardState == FsrsCardState.RELEARNING
            }
            val review = states.count { it.cardState == FsrsCardState.REVIEW && it.stabilityDays < 21.0 }
            return FsrsDistributionSummary(
                totalCards = states.size,
                dueNowCount = dueNow,
                learningCount = learning,
                reviewCount = review,
                matureCount = mature,
            )
        }
    }
}
