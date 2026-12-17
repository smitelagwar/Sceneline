package com.example.feature.patterns

import androidx.compose.runtime.Immutable
import com.example.core.model.IndexedSentenceToken
import com.example.core.model.SceneCue
import com.example.core.model.YouTubeReferenceClip
import java.util.Locale

/**
 * Data-driven definition for a curated spoken expression in the Flicks experience.
 * Every pattern is verified against `sceneline_catalog.v7.db` to span 5–11+ completely distinct
 * source families (feature films, 2D/3D cartoons, animations, viral hits, sci-fi shorts, games, talks, docs).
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
    val targetEndSeconds: Int = clip.endSeconds.coerceAtLeast(targetStartSeconds + 1),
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
 * Curated catalog of 50 high-frequency everyday spoken English expressions verified against
 * `sceneline_catalog.v11.db` to span 5–20+ completely distinct source families each (blockbuster
 * movies, hit TV series, 2D/3D cartoons, anime, animations, vertical 9:16 Shorts, games & docs).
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
            id = "pat_dont_know",
            phraseEn = "don't know",
            meaningTr = "Bilmiyorum",
        ),
        FeaturedPatternSpec(
            id = "pat_let_me",
            phraseEn = "let me",
            meaningTr = "İzin ver · Bir bakayım",
        ),
        FeaturedPatternSpec(
            id = "pat_i_mean",
            phraseEn = "I mean",
            meaningTr = "Yani · Demek istediğim",
        ),
        FeaturedPatternSpec(
            id = "pat_right_now",
            phraseEn = "right now",
            meaningTr = "Şu anda",
        ),
        FeaturedPatternSpec(
            id = "pat_all_right",
            phraseEn = "all right",
            meaningTr = "Pekâlâ · Tamam",
        ),
        FeaturedPatternSpec(
            id = "pat_have_to",
            phraseEn = "have to",
            meaningTr = "Zorunda olmak",
        ),
        FeaturedPatternSpec(
            id = "pat_look_at",
            phraseEn = "look at",
            meaningTr = "Şuna bak",
        ),
        FeaturedPatternSpec(
            id = "pat_so_much",
            phraseEn = "so much",
            meaningTr = "Çok fazla",
        ),
        FeaturedPatternSpec(
            id = "pat_find_out",
            phraseEn = "find out",
            meaningTr = "Öğrenmek · Ortaya çıkarmak",
        ),
        FeaturedPatternSpec(
            id = "pat_want_to",
            phraseEn = "want to",
            meaningTr = "İstemek",
        ),
        FeaturedPatternSpec(
            id = "pat_a_lot_of",
            phraseEn = "a lot of",
            meaningTr = "Bir sürü · Çok fazla",
        ),
        FeaturedPatternSpec(
            id = "pat_going_to",
            phraseEn = "going to",
            meaningTr = "Yapacak · -ecek",
        ),
        FeaturedPatternSpec(
            id = "pat_used_to",
            phraseEn = "used to",
            meaningTr = "Eskiden yapardı",
        ),
        FeaturedPatternSpec(
            id = "pat_really",
            phraseEn = "really",
            meaningTr = "Gerçekten",
        ),
        FeaturedPatternSpec(
            id = "pat_thank_you",
            phraseEn = "thank you",
            meaningTr = "Teşekkür ederim",
        ),
        FeaturedPatternSpec(
            id = "pat_i_think",
            phraseEn = "I think",
            meaningTr = "Bence · Sanırım",
        ),
        FeaturedPatternSpec(
            id = "pat_at_least",
            phraseEn = "at least",
            meaningTr = "En azından",
        ),
        FeaturedPatternSpec(
            id = "pat_try_to",
            phraseEn = "try to",
            meaningTr = "Denemek · Çalışmak",
        ),
        FeaturedPatternSpec(
            id = "pat_get_out",
            phraseEn = "get out",
            meaningTr = "Dışarı çık · Kurtulmak",
        ),
        FeaturedPatternSpec(
            id = "pat_take_care",
            phraseEn = "take care",
            meaningTr = "İlgilenmek · Kendine iyi bak",
        ),
        // --- 25 Expanded High-Frequency Spoken Patterns (v10 Mega Diversity Pack) ---
        FeaturedPatternSpec(
            id = "pat_need_to",
            phraseEn = "need to",
            meaningTr = "Gerekmek · İhtiyacı olmak",
        ),
        FeaturedPatternSpec(
            id = "pat_talking_about",
            phraseEn = "talking about",
            meaningTr = "Hakkında konuşmak",
        ),
        FeaturedPatternSpec(
            id = "pat_tell_me",
            phraseEn = "tell me",
            meaningTr = "Bana söyle",
        ),
        FeaturedPatternSpec(
            id = "pat_supposed_to",
            phraseEn = "supposed to",
            meaningTr = "Gerekir · Yapması beklenir",
        ),
        FeaturedPatternSpec(
            id = "pat_what_if",
            phraseEn = "what if",
            meaningTr = "Ya ... olursa · Peki ya",
        ),
        FeaturedPatternSpec(
            id = "pat_i_guess",
            phraseEn = "I guess",
            meaningTr = "Sanırım · Galiba",
        ),
        FeaturedPatternSpec(
            id = "pat_listen_to",
            phraseEn = "listen to",
            meaningTr = "Dinlemek",
        ),
        FeaturedPatternSpec(
            id = "pat_dont_worry",
            phraseEn = "don't worry",
            meaningTr = "Merak etme · Endişelenme",
        ),
        FeaturedPatternSpec(
            id = "pat_excuse_me",
            phraseEn = "excuse me",
            meaningTr = "Affedersiniz · Pardon",
        ),
        FeaturedPatternSpec(
            id = "pat_come_back",
            phraseEn = "come back",
            meaningTr = "Geri gel · Geri dön",
        ),
        FeaturedPatternSpec(
            id = "pat_how_about",
            phraseEn = "how about",
            meaningTr = "Ne dersin · Peki ya",
        ),
        FeaturedPatternSpec(
            id = "pat_make_sure",
            phraseEn = "make sure",
            meaningTr = "Emin ol · Garantile",
        ),
        FeaturedPatternSpec(
            id = "pat_get_back",
            phraseEn = "get back",
            meaningTr = "Geri dön · Geri çekil",
        ),
        FeaturedPatternSpec(
            id = "pat_i_promise",
            phraseEn = "I promise",
            meaningTr = "Söz veriyorum",
        ),
        FeaturedPatternSpec(
            id = "pat_go_ahead",
            phraseEn = "go ahead",
            meaningTr = "Devam et · Buyur",
        ),
        FeaturedPatternSpec(
            id = "pat_no_way",
            phraseEn = "no way",
            meaningTr = "İmkânsız · Olamaz",
        ),
        FeaturedPatternSpec(
            id = "pat_dont_care",
            phraseEn = "don't care",
            meaningTr = "Umurumda değil",
        ),
        FeaturedPatternSpec(
            id = "pat_trust_me",
            phraseEn = "trust me",
            meaningTr = "Bana güven",
        ),
        FeaturedPatternSpec(
            id = "pat_hold_on",
            phraseEn = "hold on",
            meaningTr = "Bekle · Bir saniye",
        ),
        FeaturedPatternSpec(
            id = "pat_right_here",
            phraseEn = "right here",
            meaningTr = "Tam burada",
        ),
        FeaturedPatternSpec(
            id = "pat_thats_why",
            phraseEn = "that's why",
            meaningTr = "İşte bu yüzden",
        ),
        FeaturedPatternSpec(
            id = "pat_in_fact",
            phraseEn = "in fact",
            meaningTr = "Aslında · Gerçekte",
        ),
        FeaturedPatternSpec(
            id = "pat_what_happened",
            phraseEn = "what happened",
            meaningTr = "Ne oldu",
        ),
        FeaturedPatternSpec(
            id = "pat_wait_a_minute",
            phraseEn = "wait a minute",
            meaningTr = "Bir dakika bekle",
        ),
        FeaturedPatternSpec(
            id = "pat_wake_up",
            phraseEn = "wake up",
            meaningTr = "Uyan · Kendine gel",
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
     * so a single phrase burst NEVER shows two TED-Ed, two Nina Paley, two Fidias, or two clips
     * from the same movie. Each distinct Blender open film and each classic movie/cartoon title
     * gets its own unique family key via `videoId`.
     */
    fun sourceFamilyOf(channelName: String, videoId: String): String {
        val norm = channelName.trim().lowercase(Locale.ROOT)
        val vid = videoId.trim().lowercase(Locale.ROOT)
        return when {
            // Iconic Blockbuster Movies (one canonical family per franchise — never repeated in same Story deck)
            "lord of the rings" in norm || "hobbit" in norm -> "blockbuster_movie_lotr"
            "harry potter" in norm -> "blockbuster_movie_harry_potter"
            "avengers" in norm || "iron man" in norm || "ant-man" in norm || "black panther" in norm || "marvel" in norm -> "blockbuster_movie_marvel"
            "spider-man" in norm || "spiderman" in norm -> "blockbuster_movie_spiderman"
            "batman vs" in norm -> "blockbuster_anim_batman_tmnt"
            "dark knight" in norm || "joker" in norm || "batman" in norm -> "blockbuster_movie_dark_knight"
            "star wars" in norm -> "blockbuster_movie_star_wars"
            "interstellar" in norm -> "blockbuster_movie_interstellar"
            "matrix" in norm -> "blockbuster_movie_matrix"
            "pirates of the caribbean" in norm -> "blockbuster_movie_pirates"
            "gladiator" in norm -> "blockbuster_movie_gladiator"
            "mad max" in norm -> "blockbuster_movie_mad_max"
            "léon" in norm || "leon:" in norm -> "blockbuster_movie_leon"
            "karate kid" in norm -> "blockbuster_movie_karate_kid"
            "godfather" in norm -> "blockbuster_movie_godfather"
            "indiana jones" in norm -> "blockbuster_movie_indiana_jones"
            "fast & furious" in norm || "fast and the furious" in norm -> "blockbuster_movie_fast_furious"
            "terminator" in norm -> "blockbuster_movie_terminator"
            "rocky" in norm -> "blockbuster_movie_rocky"
            "back to the future" in norm -> "blockbuster_movie_bttf"
            "star trek: strange new worlds" in norm -> "blockbuster_series_star_trek_tv"
            "star trek" in norm -> "blockbuster_movie_star_trek"
            "zombieland" in norm -> "blockbuster_movie_zombieland"
            "legally blonde" in norm -> "blockbuster_movie_legally_blonde"
            "scream" in norm -> "blockbuster_movie_scream"
            "500) days of summer" in norm -> "blockbuster_movie_500_days"
            "diary of a wimpy kid" in norm -> "blockbuster_movie_diary_wimpy"
            "wonder" in norm -> "blockbuster_movie_wonder"
            "adam project" in norm -> "blockbuster_movie_adam_project"
            "burn after reading" in norm -> "blockbuster_movie_burn_after_reading"
            "knocked up" in norm -> "blockbuster_movie_knocked_up"
            "some like it hot" in norm -> "blockbuster_movie_some_like_it_hot"
            "falling down" in norm -> "blockbuster_movie_falling_down"
            "chronicle" in norm -> "blockbuster_movie_chronicle"
            "dinner for schmucks" in norm -> "blockbuster_movie_dinner_schmucks"
            "scary movie" in norm -> "blockbuster_movie_scary_movie"
            "definitely, maybe" in norm -> "blockbuster_movie_definitely_maybe"
            "fatal attraction" in norm -> "blockbuster_movie_fatal_attraction"
            "clerks" in norm -> "blockbuster_movie_clerks"
            "nerve" in norm -> "blockbuster_movie_nerve"
            "stronger" in norm -> "blockbuster_movie_stronger"
            "covenant" in norm -> "blockbuster_movie_covenant"
            "patton" in norm -> "blockbuster_movie_patton"
            "titanic" in norm -> "blockbuster_movie_titanic"
            "charlie's angels" in norm -> "blockbuster_movie_charlies_angels"
            // Iconic Hit TV Series
            "game of thrones" in norm -> "blockbuster_series_got"
            "smiling friends" in norm -> "blockbuster_anim_smiling_friends"
            "spidey and his amazing" in norm -> "blockbuster_anim_spidey"
            "friends" in norm -> "blockbuster_series_friends"
            "the office" in norm -> "blockbuster_series_office"
            "brooklyn nine-nine" in norm -> "blockbuster_series_b99"
            "breaking bad" in norm -> "blockbuster_series_breaking_bad"
            "seinfeld" in norm -> "blockbuster_series_seinfeld"
            "how i met your mother" in norm -> "blockbuster_series_himym"
            "big bang theory" in norm || "young sheldon" in norm -> "blockbuster_series_big_bang"
            "modern family" in norm -> "blockbuster_series_modern_family"
            "mr. bean" in norm || "mr bean" in norm -> "blockbuster_series_mr_bean"
            "schitt's creek" in norm -> "blockbuster_series_schitts_creek"
            "reacher" in norm -> "blockbuster_series_reacher"
            "ted lasso" in norm -> "blockbuster_series_ted_lasso"
            "everybody loves raymond" in norm -> "blockbuster_series_raymond"
            "sanford and son" in norm -> "blockbuster_series_sanford_son"
            "freaks and geeks" in norm -> "blockbuster_series_freaks_geeks"
            "prime video" in norm -> "blockbuster_series_prime_video"
            "studio c" in norm -> "blockbuster_series_studio_c"
            // Iconic Animated Movies, Cartoons & Anime
            "how to train your dragon" in norm -> "blockbuster_anim_httyd"
            "despicable me" in norm -> "blockbuster_anim_despicable_me"
            "moana" in norm -> "blockbuster_anim_moana"
            "tangled" in norm -> "blockbuster_anim_tangled"
            "aladdin" in norm -> "blockbuster_anim_aladdin"
            "lion king" in norm -> "blockbuster_anim_lion_king"
            "madagascar" in norm -> "blockbuster_anim_madagascar"
            "ice age" in norm -> "blockbuster_anim_ice_age"
            "captain underpants" in norm -> "blockbuster_anim_captain_underpants"
            "shrek" in norm -> "blockbuster_anim_shrek"
            "frozen" in norm -> "blockbuster_anim_frozen"
            "toy story" in norm || "pixar" in norm || "lightyear" in norm -> "blockbuster_anim_pixar"
            "spongebob" in norm -> "blockbuster_anim_spongebob"
            "avatar: the last airbender" in norm -> "blockbuster_anim_avatar"
            "simpsons" in norm -> "blockbuster_anim_simpsons"
            "south park" in norm -> "blockbuster_anim_south_park"
            "american dad" in norm -> "blockbuster_anim_american_dad"
            "animaniacs" in norm -> "blockbuster_anim_animaniacs"
            "curious george" in norm -> "blockbuster_anim_curious_george"
            "disney princess" in norm -> "blockbuster_anim_disney_princess"
            "anime classics" in norm -> "blockbuster_anim_anime"
            "rick and morty" in norm -> "blockbuster_anim_rick_morty"
            "family guy" in norm -> "blockbuster_anim_family_guy"
            "hotel transylvania" in norm -> "blockbuster_anim_hotel_transylvania"
            "peabody" in norm -> "blockbuster_anim_peabody"
            "paw patrol" in norm || "nick jr" in norm -> "blockbuster_anim_paw_patrol"
            "spider-verse" in norm || "circletoonshd" in norm -> "blockbuster_anim_spiderverse"
            // Top Viral English Shorts Creators
            "veritasium" in norm -> "creator_veritasium"
            "nilered" in norm -> "creator_nilered"
            "vsauce" in norm -> "creator_vsauce"
            "marques brownlee" in norm -> "creator_mkbhd"
            "slow mo guys" in norm -> "creator_slowmoguys"
            "national geographic" in norm -> "creator_natgeo"
            "ign" in norm -> "creator_ign_godofwar"
            "history" in norm -> "creator_history"
            "sofie dossi" in norm -> "creator_sofiedossi"
            "tasty" in norm -> "creator_tasty"
            // Existing diverse catalog families
            "ted-ed" in norm -> "ted_ed"
            "nina paley" in norm -> "nina_paley"
            "fidias" in norm -> "fidias"
            "tedx" in norm -> "tedx"
            "wiki" in norm -> "wikipedia"
            "age of empires" in norm -> "age_of_empires"
            "nasa" in norm -> "nasa"
            "eso" in norm -> "eso"
            "blender" in norm -> "blender_$vid"
            "classic cartoon" in norm -> "cartoon_$vid"
            "classic cinema" in norm ||
                "cult cinema" in norm ||
                "pizzaflix" in norm ||
                "western" in norm ||
                "foxhole" in norm ||
                "film detective" in norm -> "film_$vid"
            norm.isEmpty() -> "video_$vid"
            else -> norm
        }
    }

    /**
     * Assigns a genre-variety priority so Flicks bursts showcase iconic blockbuster movies,
     * hit TV series, and popular animations/cartoons FIRST before indie shorts, games & talks.
     */
    fun genreDiversityOrder(sourceFamily: String): Int = when {
        sourceFamily.startsWith("blockbuster_movie_") -> 0
        sourceFamily.startsWith("blockbuster_series_") -> 1
        sourceFamily.startsWith("blockbuster_anim_") -> 2
        sourceFamily.startsWith("cartoon_") || "psych2go" in sourceFamily || "fireia" in sourceFamily || "framasoft" in sourceFamily -> 3
        sourceFamily.startsWith("blender_") -> 4
        sourceFamily.startsWith("film_") -> 5
        "mrklay" in sourceFamily || "bandai" in sourceFamily || "northwood" in sourceFamily || "quantic" in sourceFamily || "world of tanks" in sourceFamily || sourceFamily == "age_of_empires" -> 6
        "matthew weathers" in sourceFamily || sourceFamily == "fidias" -> 7
        sourceFamily == "nina_paley" -> 8
        "classic" in sourceFamily || "public domain" in sourceFamily || "movie" in sourceFamily || "cinema" in sourceFamily -> 5
        sourceFamily == "tedx" -> 9
        "engineer" in sourceFamily || "tor" in sourceFamily || "weusecoins" in sourceFamily -> 10
        sourceFamily == "nasa" || sourceFamily == "eso" || "aarhus" in sourceFamily -> 11
        sourceFamily == "wikipedia" -> 12
        sourceFamily == "ted_ed" -> 13
        else -> 7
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

    /**
     * Computes tight, retention-grade `[startSeconds, endSeconds]` playback bounds around [matchedCue]
     * inside a clip segment:
     * - Starts cleanly at `clipStartSeconds` if the matched phrase arrives within 2s, or jumps right
     *   before the cue (`cueStart - 1s`) so the viewer hears the target expression immediately.
     * - Ends cleanly right after the matched sentence finishes (+700ms natural audio tail), including
     *   one immediate continuation cue if the matched cue ends mid-sentence, eliminating 15-40s of
     *   trailing dead air on longer movie/animation clips.
     */
    fun computeCueAnchorBounds(
        matchedCue: SceneCue,
        allCues: List<SceneCue>,
        clipStartSeconds: Int,
        clipEndSeconds: Int,
    ): Pair<Int, Int> {
        val safeStart = clipStartSeconds.coerceAtLeast(0)
        val safeEnd = clipEndSeconds.coerceAtLeast(safeStart + 1)
        val targetStart = computeCueAnchorStartSeconds(
            cueStartMs = matchedCue.startMs,
            clipStartSeconds = safeStart,
            clipEndSeconds = safeEnd,
        )

        // If the entire source clip is already crisp (<= 9s from targetStart), keep its exact curated end.
        if (safeEnd - targetStart <= 9) {
            return targetStart to safeEnd
        }

        // Otherwise, trim trailing unrelated dialogue cleanly around the matched sentence!
        var effectiveEndMs = matchedCue.endMs.coerceAtLeast(matchedCue.startMs + 1_200L)
        val trimmedText = matchedCue.textEn.trim()
        val endsSentence = trimmedText.endsWith('.') ||
            trimmedText.endsWith('?') ||
            trimmedText.endsWith('!') ||
            trimmedText.endsWith('"') ||
            trimmedText.endsWith('\u2026')

        if (!endsSentence && allCues.size > 1) {
            val matchedIdx = allCues.indexOfFirst { it.cueId == matchedCue.cueId }
            if (matchedIdx >= 0 && matchedIdx + 1 < allCues.size) {
                val nextCue = allCues[matchedIdx + 1]
                val gapMs = nextCue.startMs - matchedCue.endMs
                val extendedDurMs = nextCue.endMs - (targetStart * 1_000L)
                if (gapMs in 0L..1_400L && extendedDurMs <= 10_500L) {
                    effectiveEndMs = nextCue.endMs
                }
            }
        }

        val paddedEndSec = ((effectiveEndMs + 700L + 999L) / 1_000L).toInt()
        val minEnd = (targetStart + 3).coerceAtMost(safeEnd)
        val maxEnd = (targetStart + 11).coerceAtMost(safeEnd)
        val targetEnd = paddedEndSec.coerceIn(minEnd, maxEnd.coerceAtLeast(minEnd))
        return targetStart to targetEnd
    }

    /**
     * Ranks candidate cue hits inside the SAME source family so Flicks always selects the
     * punchiest, fastest-hook, crispest-timed scene instead of a random hash pick.
     */
    fun scoreCueHitForRetention(
        cueStartMs: Long,
        cueEndMs: Long,
        textEn: String,
        clipStartSeconds: Int,
        clipEndSeconds: Int,
    ): Double {
        val anchorStart = computeCueAnchorStartSeconds(cueStartMs, clipStartSeconds, clipEndSeconds)
        val cueDurMs = (cueEndMs - cueStartMs).coerceAtLeast(500L)
        val rawSegDur = (clipEndSeconds - anchorStart).coerceAtLeast(1)
        val arrivalMs = (cueStartMs - anchorStart * 1_000L).coerceAtLeast(0L)

        var score = 100.0
        // Prefer clips where the spoken cue itself is crisp (2.0-6.5s) and segment is tight (<= 8s)
        score += when {
            rawSegDur in 3..7 -> 26.0
            rawSegDur in 8..9 -> 16.0
            rawSegDur <= 11 -> 6.0
            else -> -8.0
        }
        score += if (cueDurMs in 1_800L..6_500L) 14.0 else 4.0
        score += when {
            arrivalMs <= 1_800L -> 24.0
            arrivalMs <= 3_000L -> 12.0
            else -> -10.0
        }
        val trimmed = textEn.trim()
        if (trimmed.contains('?') || trimmed.contains('!')) score += 12.0
        if (trimmed.isNotEmpty() && trimmed.first().isUpperCase()) score += 6.0
        if (trimmed.endsWith('.') || trimmed.endsWith('?') || trimmed.endsWith('!')) score += 6.0
        val wc = tokenizeNormalizedWords(trimmed).size
        if (wc in 4..16) score += 8.0
        return score
    }
}
