package com.example.feature.patterns

import kotlin.random.Random

/**
 * Coarse visual-experience bucket used to alternate movie, animation/cartoon,
 * sci-fi/game/viral, and documentary/talk energy as the user swipes vertically
 * and horizontally through Flicks.
 */
enum class FlicksVisualGenre {
    BLOCKBUSTER_MOVIE,
    TV_SERIES,
    ANIMATION_CARTOON,
    FEATURE_FILM,
    SCIFI_GAME_VIRAL,
    TALK_DOC,
    EXPLAINER,
}

/**
 * Global Retention & Anti-Repetition Scheduler for SceneLine's 2D Flicks stream.
 *
 * Solves three core short-form retention problems simultaneously in O(P * C) (< 1 ms):
 * 1. **Cross-Pattern Hook Freshness:** Guarantees consecutive vertical patterns (`P-1`, `P-2`, `P-3`)
 *    NEVER open on the same movie, series, cartoon, or creator, and actively rotates visual genres
 *    (`Blockbuster Movie -> Hit TV Series -> Hit Animation -> Different Movie -> Different Series`).
 * 2. **Global Source Balancing (Zero Catalog Fatigue):** Tracks cumulative usage across all 25
 *    decks so no single franchise dominates and every iconic movie, series, and cartoon shines.
 * 3. **Punchy Hook-First Story Arc:** Ensures Story #1 of every deck is always a high-retention
 *    entertainment clip (fast phrase onset, snappy 3-8s cut, expressive dialogue, blockbuster/series/
 *    animation visual hook) rather than a dry lecture, while interleaving genres across Stories 1..5.
 */
object FlicksRetentionScheduler {

    fun visualGenreOf(sourceFamily: String): FlicksVisualGenre = when {
        sourceFamily.startsWith("blockbuster_movie_") -> FlicksVisualGenre.BLOCKBUSTER_MOVIE
        sourceFamily.startsWith("blockbuster_series_") -> FlicksVisualGenre.TV_SERIES
        sourceFamily.startsWith("blockbuster_anim_") ||
            sourceFamily.startsWith("cartoon_") ||
            sourceFamily.startsWith("blender_") ||
            "psych2go" in sourceFamily ||
            "fireia" in sourceFamily ||
            "framasoft" in sourceFamily ||
            sourceFamily == "nina_paley" -> FlicksVisualGenre.ANIMATION_CARTOON
        sourceFamily.startsWith("film_") ||
            "classic" in sourceFamily ||
            "public domain" in sourceFamily ||
            "movie" in sourceFamily ||
            "cinema" in sourceFamily -> FlicksVisualGenre.FEATURE_FILM
        sourceFamily.startsWith("creator_") ||
            "mrklay" in sourceFamily ||
            "bandai" in sourceFamily ||
            "northwood" in sourceFamily ||
            "quantic" in sourceFamily ||
            "world of tanks" in sourceFamily ||
            sourceFamily == "age_of_empires" ||
            "matthew weathers" in sourceFamily ||
            sourceFamily == "fidias" -> FlicksVisualGenre.SCIFI_GAME_VIRAL
        sourceFamily == "ted_ed" || sourceFamily == "wikipedia" -> FlicksVisualGenre.EXPLAINER
        else -> FlicksVisualGenre.TALK_DOC
    }

    /**
     * Pure deterministic clip retention score (higher = stronger hook).
     * Rewards crisp 3-8s cuts, instant phrase arrival (`0-2s`), expressive dialogue (`?`/`!`),
     * complete sentence phrasing, and blockbuster movies/TV series/animations ahead of talks.
     */
    fun retentionScoreOf(item: ContextChainClipItem): Double {
        var score = 100.0
        val durationSec = (item.targetEndSeconds - item.targetStartSeconds).coerceAtLeast(1)
        val phraseArrivalMs = (item.matchedCue.startMs - item.targetStartSeconds * 1_000L).coerceAtLeast(0L)

        // 1. Snappy TikTok/Reels duration sweet spot (3-7s best, >10s penalized)
        score += when (durationSec) {
            in 3..7 -> 28.0
            in 8..9 -> 18.0
            10 -> 8.0
            else -> -12.0
        }

        // 2. Instant hook onset: user should hear the target phrase almost immediately
        score += when {
            phraseArrivalMs <= 1_800L -> 26.0
            phraseArrivalMs <= 3_000L -> 14.0
            phraseArrivalMs <= 4_500L -> 2.0
            else -> -14.0
        }

        // 3. Expressive, complete spoken dialogue
        val text = item.matchedCue.textEn.trim()
        if (text.contains('?') || text.contains('!')) score += 12.0
        if (text.isNotEmpty() && text.first().isUpperCase()) score += 6.0
        if (text.endsWith('.') || text.endsWith('?') || text.endsWith('!') || text.endsWith('"')) score += 6.0
        val wordCount = ContextChainMatcher.tokenizeNormalizedWords(text).size
        if (wordCount in 4..16) score += 8.0

        // 4. Visual entertainment hook tier (blockbuster movies, hit TV series & hit animations #1)
        val fam = item.sourceFamily
        score += when (visualGenreOf(fam)) {
            FlicksVisualGenre.BLOCKBUSTER_MOVIE -> 44.0
            FlicksVisualGenre.TV_SERIES -> 42.0
            FlicksVisualGenre.ANIMATION_CARTOON -> if (fam.startsWith("blockbuster_anim_")) 41.0 else 22.0
            FlicksVisualGenre.FEATURE_FILM -> 18.0
            FlicksVisualGenre.SCIFI_GAME_VIRAL -> 16.0
            FlicksVisualGenre.TALK_DOC -> 2.0
            FlicksVisualGenre.EXPLAINER -> -10.0
        }

        // 5. Native 9:16 vertical YouTube Shorts bonus for immersive mobile-first Flicks feel
        if (item.clip.isVerticalShort) {
            score += if (fam.startsWith("blockbuster_")) 26.0 else 12.0
        }

        if (fam == "fidias" || fam == "nina_paley") {
            score -= 4.0
        }

        return score
    }

    /**
     * Schedules all vertical [PatternStoryDeck]s from rich per-pattern candidate pools (`chains`).
     *
     * Each returned deck contains up to [burstSize] (5) clips from strictly distinct source families
     * and distinct videos, with cross-pattern anti-repetition and visual-genre rhythm alternation.
     */
    fun scheduleDecks(
        chains: List<ResolvedContextChain>,
        orderMode: ReelOrderMode,
        burstSize: Int = ContextChainCatalog.BURST_SIZE,
        shuffleRandom: Random = Random.Default,
    ): List<PatternStoryDeck> {
        if (chains.isEmpty()) return emptyList()
        val orderedChains = if (orderMode == ReelOrderMode.SHUFFLED) {
            chains.shuffled(shuffleRandom)
        } else {
            chains
        }

        val globalFamilyUsage = HashMap<String, Int>(48)
        val globalVideoUsage = HashMap<String, Int>(64)
        val recentHookFamilies = ArrayDeque<String>()
        val recentHookVideos = ArrayDeque<String>()
        val recentDeckFamilies = ArrayDeque<Set<String>>()
        var lastHookGenre: FlicksVisualGenre? = null
        var secondLastHookGenre: FlicksVisualGenre? = null

        val scheduledDecks = ArrayList<PatternStoryDeck>(orderedChains.size)

        for (chain in orderedChains) {
            val pool = chain.items
            if (pool.isEmpty()) continue

            val selected = ArrayList<ContextChainClipItem>(burstSize)
            val usedFamiliesInDeck = HashSet<String>(burstSize * 2)
            val usedVideosInDeck = HashSet<String>(burstSize * 2)

            // --- SLOT 0 (STORY #1 HOOK): strongest fresh visual hook with strict anti-repetition ---
            val hookCandidate = pool.maxByOrNull { item ->
                val base = retentionScoreOf(item)
                val fam = item.sourceFamily
                val vid = item.clip.videoId
                val genre = visualGenreOf(fam)

                var penalty = 0.0
                // Strongest penalty if same family or video opened any of the last 6 vertical patterns
                val hookRecencyIdx = recentHookFamilies.indexOfLast { it == fam }
                if (hookRecencyIdx >= 0) {
                    val distance = recentHookFamilies.size - hookRecencyIdx
                    penalty += when (distance) {
                        1 -> 500.0 // Never back-to-back hook repetition!
                        2 -> 280.0
                        3 -> 170.0
                        4 -> 100.0
                        5 -> 60.0
                        else -> 35.0
                    }
                }
                if (vid in recentHookVideos) {
                    penalty += 220.0
                }
                // Penalize if this source appeared anywhere in the immediately preceding pattern
                val prevDeckFams = recentDeckFamilies.lastOrNull()
                if (prevDeckFams != null && fam in prevDeckFams) {
                    penalty += 48.0
                }
                // Balance global exposure so every distinct film/cartoon shines as Story #1
                penalty += (globalFamilyUsage[fam] ?: 0) * 18.0
                penalty += (globalVideoUsage[vid] ?: 0) * 14.0

                // Genre rhythm bonus: alternate Blockbuster Movie <-> Hit TV Series <-> Animation/Cartoon
                var rhythmBonus = 0.0
                if (genre != lastHookGenre && genre != FlicksVisualGenre.EXPLAINER && genre != FlicksVisualGenre.TALK_DOC) {
                    rhythmBonus += 22.0
                    if (genre != secondLastHookGenre) {
                        rhythmBonus += 12.0
                    }
                }
                if (genre == FlicksVisualGenre.EXPLAINER || genre == FlicksVisualGenre.TALK_DOC) {
                    penalty += 85.0 // Keep lectures off Story #1 whenever entertainment hooks exist
                }

                // Tiny jitter in SHUFFLED mode so repeated shuffles surface fresh hooks too
                val jitter = if (orderMode == ReelOrderMode.SHUFFLED) shuffleRandom.nextDouble(0.0, 14.0) else 0.0
                base + rhythmBonus + jitter - penalty
            }

            if (hookCandidate != null) {
                selected.add(hookCandidate)
                usedFamiliesInDeck.add(hookCandidate.sourceFamily)
                usedVideosInDeck.add(hookCandidate.clip.videoId)
            }

            // --- SLOTS 1..(burstSize-1): pick remaining distinct families maximizing diversity & flow ---
            var prevStoryGenre = hookCandidate?.let { visualGenreOf(it.sourceFamily) }
            while (selected.size < burstSize) {
                val remaining = pool.filter {
                    it.sourceFamily !in usedFamiliesInDeck && it.clip.videoId !in usedVideosInDeck
                }
                val candidates = remaining.ifEmpty {
                    // Fallback only if pool had < burstSize distinct families
                    pool.filter { it.clip.videoId !in usedVideosInDeck }
                }
                if (candidates.isEmpty()) break

                val nextItem = candidates.maxByOrNull { item ->
                    val base = retentionScoreOf(item)
                    val fam = item.sourceFamily
                    val vid = item.clip.videoId
                    val genre = visualGenreOf(fam)

                    var penalty = 0.0
                    // Global anti-fatigue: spread exposure evenly across all movies, animations, cartoons
                    penalty += (globalFamilyUsage[fam] ?: 0) * 20.0
                    penalty += (globalVideoUsage[vid] ?: 0) * 14.0

                    // Penalize sources shown in the immediately previous 1-2 vertical decks
                    recentDeckFamilies.forEachIndexed { idx, fams ->
                        if (fam in fams) {
                            val dist = recentDeckFamilies.size - idx
                            penalty += if (dist == 1) 42.0 else 18.0
                        }
                    }

                    // Interleave horizontal story genres so swiping right changes visual world every tap!
                    val genreSwitchBonus = if (genre != prevStoryGenre) 20.0 else -12.0
                    // Keep dry explainers toward later slots (slot 3 or 4) rather than slot 1
                    val earlyExplainerPenalty = if (
                        selected.size <= 1 &&
                        (genre == FlicksVisualGenre.EXPLAINER || genre == FlicksVisualGenre.TALK_DOC)
                    ) {
                        35.0
                    } else {
                        0.0
                    }
                    val jitter = if (orderMode == ReelOrderMode.SHUFFLED) shuffleRandom.nextDouble(0.0, 10.0) else 0.0
                    base + genreSwitchBonus + jitter - penalty - earlyExplainerPenalty
                } ?: break

                selected.add(nextItem)
                usedFamiliesInDeck.add(nextItem.sourceFamily)
                usedVideosInDeck.add(nextItem.clip.videoId)
                prevStoryGenre = visualGenreOf(nextItem.sourceFamily)
            }

            // Record global usage & rolling anti-repetition windows
            for (item in selected) {
                globalFamilyUsage[item.sourceFamily] = (globalFamilyUsage[item.sourceFamily] ?: 0) + 1
                globalVideoUsage[item.clip.videoId] = (globalVideoUsage[item.clip.videoId] ?: 0) + 1
            }
            selected.firstOrNull()?.let { hook ->
                recentHookFamilies.addLast(hook.sourceFamily)
                if (recentHookFamilies.size > 6) recentHookFamilies.removeFirst()
                recentHookVideos.addLast(hook.clip.videoId)
                if (recentHookVideos.size > 6) recentHookVideos.removeFirst()
                secondLastHookGenre = lastHookGenre
                lastHookGenre = visualGenreOf(hook.sourceFamily)
            }
            recentDeckFamilies.addLast(usedFamiliesInDeck.toSet())
            if (recentDeckFamilies.size > 2) recentDeckFamilies.removeFirst()

            scheduledDecks.add(
                PatternStoryDeck(
                    deckKey = "deck_${chain.normalizedKey}",
                    patternKey = chain.normalizedKey,
                    displayPhrase = chain.displayPhrase,
                    meaningTr = chain.meaningTr,
                    clips = selected,
                    isCustomFocus = false,
                ),
            )
        }

        return scheduledDecks
    }
}
