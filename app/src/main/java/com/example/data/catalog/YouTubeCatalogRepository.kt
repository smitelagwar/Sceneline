package com.example.data.catalog

import android.content.Context
import com.example.core.db.CatalogFocusVocabEntity
import com.example.core.db.CatalogLicensedCueEntity
import com.example.core.db.CatalogQueueRow
import com.example.core.db.CatalogSceneEntity
import com.example.core.db.SceneCatalogDao
import com.example.core.db.SceneCatalogDatabase
import com.example.core.model.SceneCue
import com.example.core.model.TimingSource
import com.example.core.model.TranscriptLicenseState
import com.example.core.model.YouTubeFocusVocab
import com.example.core.model.YouTubeReferenceCatalog
import com.example.core.model.YouTubeReferenceClip
import com.example.domain.youtube.YouTubeUrlValidator
import com.example.feature.home.HomePatternCard
import com.example.feature.home.HomeSceneCard
import com.example.feature.home.HomeSceneCategory
import com.example.feature.home.HomeShowcaseSnapshot
import com.example.feature.home.toHomeSceneCard
import com.example.feature.patterns.ContextChainCatalog
import com.example.feature.patterns.ContextChainClipItem
import com.example.feature.patterns.ContextChainMatcher
import com.example.feature.patterns.FlicksRetentionScheduler
import com.example.feature.patterns.FlicksVisualGenre
import com.example.feature.patterns.ResolvedContextChain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight summary metadata returned from indexed SQL COUNT/GROUP BY queries.
 * Uses constant O(1) memory even with 100,000+ scenes in SQLite.
 */
data class CatalogDeckSummary(
    val totalCount: Int,
    val cefrCounts: Map<String, Int>,
    val orderedCefrLevels: List<String>,
    val schemaVersion: Int,
    val catalogVersion: String,
    val verifiedAt: String,
)

/**
 * Bounded ±radius sliding window of hydrated scenes around [centerOffset].
 */
data class SceneWindowResult(
    val totalCount: Int,
    val centerOffset: Int,
    val windowStartOffset: Int,
    val scenesByOffset: Map<Int, YouTubeReferenceClip>,
) {
    val activeScene: YouTubeReferenceClip?
        get() = scenesByOffset[centerOffset]
}

/**
 * Single page of lightweight queue/discover rows fetched directly from Room SQLite.
 */
data class CatalogQueuePage(
    val items: List<CatalogQueueRow>,
    val totalMatchingCount: Int,
    val offset: Int,
    val hasMore: Boolean,
)

/**
 * Room SQLite-backed repository for SceneLine's YouTube Scene Catalog.
 *
 * Engineered for 10,000–100,000+ scenes with constant RAM:
 * - Feed playback only hydrates the active scene and its bounded ±5 neighbor window via indexed
 *   `ORDER BY sortOrder ASC LIMIT/OFFSET` queries + a bounded 48-entry LRU cache.
 * - Queue & Discover browsing stream lightweight [CatalogQueueRow] pages (`PAGE_SIZE = 40`) with
 *   instant SQLite FTS4 (`unicode61`) search and zero heavy cue/study-guide hydration.
 * - Strictly enforces `videoId` validation and open-license cue gating on every hydrated scene.
 */
class YouTubeCatalogRepository(
    private val catalogDatabase: SceneCatalogDatabase,
) {
    constructor(context: Context) : this(SceneCatalogDatabase.create(context))

    private val dao: SceneCatalogDao get() = catalogDatabase.sceneCatalogDao()
    private val json = Json { ignoreUnknownKeys = true }
    private val stringListSerializer = ListSerializer(String.serializer())

    private val lruLock = Any()
    private val hydratedLruCache = object : LinkedHashMap<String, YouTubeReferenceClip>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, YouTubeReferenceClip>?): Boolean {
            return size > MAX_HYDRATED_CACHE_SIZE
        }
    }

    private val chainCacheLock = Any()
    private val resolvedChainLruCache = object : LinkedHashMap<String, ResolvedContextChain>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedContextChain>?): Boolean {
            return size > MAX_CHAIN_CACHE_SIZE
        }
    }
    private val phraseDistinctSceneCountCache = ConcurrentHashMap<String, Int>()

    @Volatile
    private var cachedDeckSummary: CatalogDeckSummary? = null

    /**
     * Fetches total scene count, per-CEFR counts, and catalog metadata using indexed SQL queries.
     * Takes < 1ms and constant RAM even at 100,000 scenes.
     */
    suspend fun getDeckSummary(forceRefresh: Boolean = false): CatalogDeckSummary {
        if (!forceRefresh) {
            cachedDeckSummary?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            val cefrRows = dao.getCefrCounts()
            val metaMap = dao.getMetaAll().associate { it.key to it.value }
            val counts = LinkedHashMap<String, Int>(cefrRows.size)
            val orderedLevels = ArrayList<String>(cefrRows.size)
            var total = 0
            for (row in cefrRows) {
                val level = row.cefrEstimate.uppercase(Locale.ROOT)
                counts[level] = row.sceneCount
                orderedLevels.add(level)
                total += row.sceneCount
            }
            val summary = CatalogDeckSummary(
                totalCount = total,
                cefrCounts = counts,
                orderedCefrLevels = orderedLevels,
                schemaVersion = metaMap["schema_version"]?.toIntOrNull() ?: 1,
                catalogVersion = metaMap["catalog_version"] ?: "1.0.0",
                verifiedAt = metaMap["verified_at"].orEmpty(),
            )
            cachedDeckSummary = summary
            summary
        }
    }

    /**
     * Loads ONLY the active scene plus its bounded ±[radius] neighbors (`<= 2*radius + 1` rows)
     * from SQLite using indexed `sortOrder` offset pagination.
     */
    suspend fun getSceneWindow(
        cefr: String?,
        centerOffset: Int,
        radius: Int = DEFAULT_WINDOW_RADIUS,
    ): SceneWindowResult = withContext(Dispatchers.IO) {
        val normalizedCefr = cefr?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val total = if (normalizedCefr == null) dao.countAll() else dao.countByCefr(normalizedCefr)
        if (total <= 0) {
            return@withContext SceneWindowResult(
                totalCount = 0,
                centerOffset = 0,
                windowStartOffset = 0,
                scenesByOffset = emptyMap(),
            )
        }

        val safeCenter = centerOffset.coerceIn(0, total - 1)
        val safeRadius = radius.coerceIn(0, 10)
        val windowStart = (safeCenter - safeRadius).coerceAtLeast(0)
        val windowEnd = (safeCenter + safeRadius).coerceAtMost(total - 1)
        val limit = (windowEnd - windowStart + 1).coerceAtLeast(1)

        val entities = if (normalizedCefr == null) {
            dao.getSceneWindowAll(limit = limit, offset = windowStart)
        } else {
            dao.getSceneWindowByCefr(cefr = normalizedCefr, limit = limit, offset = windowStart)
        }
        val hydrated = hydrateEntities(entities)
        val byOffset = LinkedHashMap<Int, YouTubeReferenceClip>(hydrated.size)
        for ((idx, clip) in hydrated.withIndex()) {
            byOffset[windowStart + idx] = clip
        }
        SceneWindowResult(
            totalCount = total,
            centerOffset = safeCenter,
            windowStartOffset = windowStart,
            scenesByOffset = byOffset,
        )
    }

    /**
     * O(1) primary-key lookup of a single scene by [referenceId].
     */
    suspend fun getReferenceById(referenceId: String): YouTubeReferenceClip? {
        synchronized(lruLock) {
            hydratedLruCache[referenceId]?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            val entity = dao.getSceneById(referenceId) ?: return@withContext null
            hydrateEntities(listOf(entity)).firstOrNull()
        }
    }

    /**
     * Resolves the 0-based position of [referenceId] within either the full catalog (`cefr == null`)
     * or a specific CEFR filter using an indexed `COUNT(*) WHERE sortOrder < ?` query.
     * Returns `null` if [referenceId] does not exist or does not match [cefr].
     */
    suspend fun getOffsetForReference(referenceId: String, cefr: String?): Int? = withContext(Dispatchers.IO) {
        val entity = dao.getSceneById(referenceId) ?: return@withContext null
        val normalizedCefr = cefr?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        if (normalizedCefr != null && !entity.cefrEstimate.equals(normalizedCefr, ignoreCase = true)) {
            return@withContext null
        }
        if (normalizedCefr == null) {
            dao.getOffsetInAll(entity.sortOrder)
        } else {
            dao.getOffsetInCefr(normalizedCefr, entity.sortOrder)
        }
    }

    /**
     * Picks a non-repeating random scene inside [cefr] using O(1) SQL offset lookup —
     * never materializes a full-catalog shuffle bag in RAM.
     */
    suspend fun pickRandomScene(
        cefr: String?,
        excludeIds: Set<String>,
        currentId: String?,
        rng: kotlin.random.Random,
    ): Pair<Int, YouTubeReferenceClip>? = withContext(Dispatchers.IO) {
        val normalizedCefr = cefr?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val total = if (normalizedCefr == null) dao.countAll() else dao.countByCefr(normalizedCefr)
        if (total <= 1) return@withContext null

        val maxAttempts = minOf(16, total * 2)
        var chosenOffset = -1
        var chosenId: String? = null

        // Phase 1: Try to avoid the entire recent ring buffer (`excludeIds`)
        for (attempt in 0 until maxAttempts) {
            val candidateOffset = rng.nextInt(total)
            val candidateId = if (normalizedCefr == null) {
                dao.getReferenceIdAtOffsetAll(candidateOffset)
            } else {
                dao.getReferenceIdAtOffsetByCefr(normalizedCefr, candidateOffset)
            } ?: continue
            if (candidateId !in excludeIds && candidateId != currentId) {
                chosenOffset = candidateOffset
                chosenId = candidateId
                break
            }
        }

        // Phase 2: If filter pool is small or saturated, guarantee non-immediate-repeat (`!= currentId`)
        if (chosenId == null) {
            val startOffset = rng.nextInt(total)
            for (step in 0 until total) {
                val candidateOffset = (startOffset + step) % total
                val candidateId = if (normalizedCefr == null) {
                    dao.getReferenceIdAtOffsetAll(candidateOffset)
                } else {
                    dao.getReferenceIdAtOffsetByCefr(normalizedCefr, candidateOffset)
                } ?: continue
                if (candidateId != currentId) {
                    chosenOffset = candidateOffset
                    chosenId = candidateId
                    break
                }
            }
        }

        val resolvedId = chosenId ?: return@withContext null
        val clip = getReferenceById(resolvedId) ?: return@withContext null
        chosenOffset to clip
    }

    /**
     * Fetches a single lightweight page of [CatalogQueueRow] items for Queue Sheet or Discover tab.
     * Uses indexed SQL `LIMIT/OFFSET` when browsing and SQLite FTS4 (`unicode61`) when searching.
     * When [shuffleSeed] is non-null, returns a deterministic, non-repeating random permutation
     * across pages using an odd-multiplier affine hash over `sortOrder` (constant RAM at 100k+ scenes).
     */
    suspend fun getQueuePage(
        cefr: String?,
        query: String,
        limit: Int = DEFAULT_QUEUE_PAGE_SIZE,
        offset: Int = 0,
        shuffleSeed: Long? = null,
    ): CatalogQueuePage = withContext(Dispatchers.IO) {
        val normalizedCefr = cefr?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        val trimmedQuery = query.trim()
        val shuffleParams = shuffleSeed?.let(::deriveSqlShuffleParams)

        if (trimmedQuery.isEmpty()) {
            val total = if (normalizedCefr == null) dao.countAll() else dao.countByCefr(normalizedCefr)
            val rows = when {
                safeOffset >= total -> emptyList()
                shuffleParams != null && normalizedCefr == null -> dao.getRandomQueuePageAll(
                    seedA = shuffleParams.first,
                    seedB = shuffleParams.second,
                    limit = safeLimit,
                    offset = safeOffset,
                )
                shuffleParams != null -> dao.getRandomQueuePageByCefr(
                    cefr = normalizedCefr!!,
                    seedA = shuffleParams.first,
                    seedB = shuffleParams.second,
                    limit = safeLimit,
                    offset = safeOffset,
                )
                normalizedCefr == null -> dao.getQueuePageAll(limit = safeLimit, offset = safeOffset)
                else -> dao.getQueuePageByCefr(cefr = normalizedCefr, limit = safeLimit, offset = safeOffset)
            }
            return@withContext CatalogQueuePage(
                items = rows,
                totalMatchingCount = total,
                offset = safeOffset,
                hasMore = safeOffset + rows.size < total,
            )
        }

        val ftsQuery = buildFtsMatchQuery(trimmedQuery)
        if (ftsQuery.isEmpty()) {
            return@withContext CatalogQueuePage(
                items = emptyList(),
                totalMatchingCount = 0,
                offset = safeOffset,
                hasMore = false,
            )
        }

        val total = if (normalizedCefr == null) {
            dao.countSearchQueueFtsAll(ftsQuery)
        } else {
            dao.countSearchQueueFtsByCefr(ftsQuery, normalizedCefr)
        }
        val rows = when {
            safeOffset >= total -> emptyList()
            shuffleParams != null && normalizedCefr == null -> dao.searchRandomQueueFtsAll(
                ftsQuery = ftsQuery,
                seedA = shuffleParams.first,
                seedB = shuffleParams.second,
                limit = safeLimit,
                offset = safeOffset,
            )
            shuffleParams != null -> dao.searchRandomQueueFtsByCefr(
                ftsQuery = ftsQuery,
                cefr = normalizedCefr!!,
                seedA = shuffleParams.first,
                seedB = shuffleParams.second,
                limit = safeLimit,
                offset = safeOffset,
            )
            normalizedCefr == null -> dao.searchQueueFtsAll(ftsQuery = ftsQuery, limit = safeLimit, offset = safeOffset)
            else -> dao.searchQueueFtsByCefr(
                ftsQuery = ftsQuery,
                cefr = normalizedCefr,
                limit = safeLimit,
                offset = safeOffset,
            )
        }
        CatalogQueuePage(
            items = rows,
            totalMatchingCount = total,
            offset = safeOffset,
            hasMore = safeOffset + rows.size < total,
        )
    }

    private fun deriveSqlShuffleParams(shuffleSeed: Long): Pair<Long, Long> {
        val rng = kotlin.random.Random(shuffleSeed)
        // Odd multiplier coprime to 2^31 yields a strict 1-to-1 permutation with zero 64-bit overflow.
        val seedA = (rng.nextInt(50_000, 500_000_000).toLong() * 2L) + 1L
        val seedB = rng.nextInt(1, 1_000_000_000).toLong()
        return seedA to seedB
    }

    /**
     * Builds a diverse, zero-repetition Netflix-style Home showcase directly from lightweight
     * indexed SQLite rows (< 5 ms, zero full-catalog cue hydration).
     */
    suspend fun loadHomeShowcase(shuffleSeed: Long): HomeShowcaseSnapshot = withContext(Dispatchers.IO) {
        val rng = kotlin.random.Random(shuffleSeed)
        val summary = getDeckSummary()
        val verticalRows = dao.getVerticalShortsShowcase(limit = 78)
        val showcaseRows = dao.getBlockbusterShowcase(limit = 260)

        fun pickDistinctRail(
            rows: List<CatalogQueueRow>,
            category: HomeSceneCategory,
            isVertical: Boolean,
            maxItems: Int,
            excludeVideoIds: Set<String> = emptySet(),
            excludeFamilies: Set<String> = emptySet(),
        ): List<HomeSceneCard> {
            val shuffled = rows.shuffled(rng)
            val usedFamilies = HashSet<String>(excludeFamilies)
            val usedVideos = HashSet<String>(excludeVideoIds)
            val picked = ArrayList<HomeSceneCard>(maxItems)
            for (row in shuffled) {
                if (picked.size >= maxItems) break
                if (row.videoId in usedVideos) continue
                val family = ContextChainMatcher.sourceFamilyOf(row.channelName, row.videoId)
                if (family in usedFamilies) continue
                usedFamilies.add(family)
                usedVideos.add(row.videoId)
                picked.add(
                    row.toHomeSceneCard(
                        category = category,
                        sourceFamily = family,
                        isVerticalShort = isVertical,
                    ),
                )
            }
            return picked
        }

        val movieCandidates = ArrayList<CatalogQueueRow>()
        val seriesCandidates = ArrayList<CatalogQueueRow>()
        val animationCandidates = ArrayList<CatalogQueueRow>()
        for (row in showcaseRows) {
            val family = ContextChainMatcher.sourceFamilyOf(row.channelName, row.videoId)
            when (FlicksRetentionScheduler.visualGenreOf(family)) {
                FlicksVisualGenre.BLOCKBUSTER_MOVIE,
                FlicksVisualGenre.FEATURE_FILM,
                -> movieCandidates.add(row)
                FlicksVisualGenre.TV_SERIES -> seriesCandidates.add(row)
                FlicksVisualGenre.ANIMATION_CARTOON -> animationCandidates.add(row)
                else -> Unit
            }
        }

        // Pick one standout blockbuster movie/series hero billboard
        val heroPool = (movieCandidates.filter { it.referenceId.startsWith("yt_bb") } +
            seriesCandidates.filter { it.referenceId.startsWith("yt_bb") })
            .ifEmpty { movieCandidates + seriesCandidates + animationCandidates }
        val heroRow = heroPool.shuffled(rng).firstOrNull()
        val heroCard = heroRow?.let { row ->
            val family = ContextChainMatcher.sourceFamilyOf(row.channelName, row.videoId)
            val genre = FlicksRetentionScheduler.visualGenreOf(family)
            val cat = when (genre) {
                FlicksVisualGenre.TV_SERIES -> HomeSceneCategory.SERIES
                FlicksVisualGenre.ANIMATION_CARTOON -> HomeSceneCategory.ANIMATION
                else -> HomeSceneCategory.MOVIE
            }
            row.toHomeSceneCard(category = cat, sourceFamily = family, isVerticalShort = false)
        }

        val heroVideoExcl = heroCard?.let { setOf(it.videoId) }.orEmpty()
        val heroFamilyExcl = heroCard?.let { setOf(it.sourceFamily) }.orEmpty()

        // Prefer blockbuster movie/series/cartoon vertical Shorts first in the vertical rail
        val prioritizedShorts = verticalRows.sortedBy { row ->
            val family = ContextChainMatcher.sourceFamilyOf(row.channelName, row.videoId)
            if (family.startsWith("blockbuster_")) 0 else 1
        }
        val blockbusterShorts = prioritizedShorts.filter {
            ContextChainMatcher.sourceFamilyOf(it.channelName, it.videoId).startsWith("blockbuster_")
        }
        val otherShorts = prioritizedShorts.filterNot {
            ContextChainMatcher.sourceFamilyOf(it.channelName, it.videoId).startsWith("blockbuster_")
        }
        val verticalShortsRail = (
            pickDistinctRail(
                rows = blockbusterShorts,
                category = HomeSceneCategory.SHORT,
                isVertical = true,
                maxItems = 8,
                excludeVideoIds = heroVideoExcl,
            ) + pickDistinctRail(
                rows = otherShorts,
                category = HomeSceneCategory.SHORT,
                isVertical = true,
                maxItems = 4,
                excludeVideoIds = heroVideoExcl,
            )
            ).distinctBy { it.videoId }.take(12)

        val moviesRail = pickDistinctRail(
            rows = movieCandidates,
            category = HomeSceneCategory.MOVIE,
            isVertical = false,
            maxItems = 12,
            excludeVideoIds = heroVideoExcl,
            excludeFamilies = heroFamilyExcl,
        )
        val seriesRail = pickDistinctRail(
            rows = seriesCandidates,
            category = HomeSceneCategory.SERIES,
            isVertical = false,
            maxItems = 12,
            excludeVideoIds = heroVideoExcl,
            excludeFamilies = heroFamilyExcl,
        )
        val animationsRail = pickDistinctRail(
            rows = animationCandidates,
            category = HomeSceneCategory.ANIMATION,
            isVertical = false,
            maxItems = 12,
            excludeVideoIds = heroVideoExcl,
            excludeFamilies = heroFamilyExcl,
        )

        val patterns = ContextChainCatalog.featuredPatterns
            .shuffled(rng)
            .take(10)
            .map { spec ->
                HomePatternCard(
                    normalizedKey = ContextChainCatalog.normalizePhrase(spec.phraseEn),
                    phrase = spec.phraseEn,
                    meaningTr = spec.meaningTr,
                )
            }

        HomeShowcaseSnapshot(
            hero = heroCard,
            verticalShorts = verticalShortsRail,
            movies = moviesRail,
            series = seriesRail,
            animations = animationsRail,
            featuredPatterns = patterns,
            availableCefrLevels = summary.orderedCefrLevels,
        )
    }

    /**
     * Full catalog read backed directly by Room SQLite (kept for verification tests and explicit full-scan callers).
     * Runtime Feed, Queue, and Discover UI paths use [getDeckSummary], [getSceneWindow], and [getQueuePage]
     * to maintain constant RAM at 10,000+ scenes.
     */
    suspend fun loadCatalog(): YouTubeReferenceCatalog = withContext(Dispatchers.IO) {
        val metaMap = dao.getMetaAll().associate { it.key to it.value }
        val scenes = dao.getAllScenes()
        val vocabByRef = dao.getAllFocusVocab().groupBy { it.referenceId }
        val cuesByRef = dao.getAllLicensedCues().groupBy { it.referenceId }
        val domainClips = scenes.mapNotNull { entity ->
            entity.toDomainOrNull(
                vocabEntities = vocabByRef[entity.referenceId].orEmpty(),
                cueEntities = cuesByRef[entity.referenceId].orEmpty(),
            )
        }
        YouTubeReferenceCatalog(
            schemaVersion = metaMap["schema_version"]?.toIntOrNull() ?: 1,
            catalogVersion = metaMap["catalog_version"] ?: "1.0.0",
            verifiedAt = metaMap["verified_at"].orEmpty(),
            clips = domainClips,
        )
    }

    /**
     * Resolves a full Context Chain ("Aynı Kalıbı Farklı Sahnelerde Duy") for [rawPhrase] directly
     * from Room SQLite cues, strictly prioritizing DISTINCT source families (different movies,
     * animations, YouTubers, games, talks, documentaries — max 1 clip per source family first)
     * and caching the resolved deck in memory so re-entering a phrase is instantaneous (< 1 ms).
     */
    suspend fun resolveContextChain(
        rawPhrase: String,
        meaningTr: String? = null,
        maxItems: Int = MAX_CONTEXT_CHAIN_ITEMS,
        strictSinglePerSource: Boolean = false,
    ): ResolvedContextChain? {
        val normalized = ContextChainCatalog.normalizePhrase(rawPhrase)
        if (normalized.length < 2) return null

        val safeMax = maxItems.coerceIn(1, 40)
        val cacheKey = "$normalized|$safeMax|$strictSinglePerSource"

        synchronized(chainCacheLock) {
            resolvedChainLruCache[cacheKey]?.let { cached ->
                return if (meaningTr != null && cached.meaningTr == null) {
                    cached.copy(meaningTr = meaningTr).also { resolvedChainLruCache[cacheKey] = it }
                } else {
                    cached
                }
            }
        }

        return withContext(Dispatchers.IO) {
            val candidates = dao.findCuePhraseCandidates(needle = normalized, limit = 450)
            if (candidates.isEmpty()) return@withContext null

            // Exact whole-word / multi-word boundary filter + 1 best cue per scene
            val bestHitByScene = LinkedHashMap<String, com.example.core.db.CatalogCuePhraseHit>()
            for (hit in candidates) {
                if (hit.referenceId in bestHitByScene) continue
                if (ContextChainMatcher.containsWholePhrase(hit.textEn, normalized)) {
                    bestHitByScene[hit.referenceId] = hit
                }
            }
            if (bestHitByScene.isEmpty()) return@withContext null

            // Group hits by canonical source family (TED-Ed, Nina Paley, Fidias, each distinct film, etc.)
            // so a phrase burst NEVER shows two clips from the same creator/channel when diverse sources exist.
            val hitsByFamily = LinkedHashMap<String, MutableList<com.example.core.db.CatalogCuePhraseHit>>()
            for (hit in bestHitByScene.values) {
                val family = ContextChainMatcher.sourceFamilyOf(hit.channelName, hit.videoId)
                hitsByFamily.getOrPut(family) { ArrayList() }.add(hit)
            }

            // Order distinct source families keeping high-retention entertainment genres (cartoons,
            // 3D animations, feature films, sci-fi shorts, games, viral hits) strictly ahead of
            // dry talks/explainers — NEVER rotating TED-Ed/Wikipedia/NASA onto Clip #1!
            val phraseSeed = normalized.hashCode() and Int.MAX_VALUE
            val orderedFamilies = hitsByFamily.keys.sortedWith(
                compareBy<String> { ContextChainMatcher.genreDiversityOrder(it) }
                    .thenBy { family -> ((family.hashCode() xor phraseSeed) and Int.MAX_VALUE) },
            )

            val primaryFamilyHits = ArrayList<com.example.core.db.CatalogCuePhraseHit>(orderedFamilies.size)
            val secondaryDistinctVideoHits = ArrayList<com.example.core.db.CatalogCuePhraseHit>()
            val seenVideos = HashSet<String>(orderedFamilies.size * 2)

            for (family in orderedFamilies) {
                val familyList = hitsByFamily[family].orEmpty()
                if (familyList.isEmpty()) continue
                // Always pick the highest-retention, punchiest, fastest-hook clip inside this source family!
                val rankedFamilyHits = familyList.sortedByDescending { hit ->
                    ContextChainMatcher.scoreCueHitForRetention(
                        cueStartMs = hit.startMs,
                        cueEndMs = hit.endMs,
                        textEn = hit.textEn,
                        clipStartSeconds = hit.startSeconds,
                        clipEndSeconds = hit.endSeconds,
                    )
                }
                val chosen = rankedFamilyHits.first()
                primaryFamilyHits.add(chosen)
                seenVideos.add(chosen.videoId)
                for (extra in rankedFamilyHits) {
                    if (extra.referenceId != chosen.referenceId && seenVideos.add(extra.videoId)) {
                        secondaryDistinctVideoHits.add(extra)
                    }
                }
            }

            val orderedHits = if (strictSinglePerSource || primaryFamilyHits.size >= safeMax) {
                primaryFamilyHits.take(safeMax)
            } else {
                (primaryFamilyHits + secondaryDistinctVideoHits).take(safeMax)
            }

            val sceneEntities = dao.getScenesByIds(orderedHits.map { it.referenceId })
            val hydratedById = hydrateEntities(sceneEntities).associateBy { it.referenceId }

            val items = ArrayList<ContextChainClipItem>(orderedHits.size)
            val primaryRefIds = primaryFamilyHits.mapTo(HashSet(primaryFamilyHits.size)) { it.referenceId }
            for (hit in orderedHits) {
                val clip = hydratedById[hit.referenceId] ?: continue
                val matchedCue = clip.licensedCues.firstOrNull { it.cueId == hit.cueId }
                    ?: clip.licensedCues.firstOrNull { ContextChainMatcher.containsWholePhrase(it.textEn, normalized) }
                    ?: continue
                val (anchorStartSec, anchorEndSec) = ContextChainMatcher.computeCueAnchorBounds(
                    matchedCue = matchedCue,
                    allCues = clip.licensedCues,
                    clipStartSeconds = clip.startSeconds,
                    clipEndSeconds = clip.endSeconds,
                )
                items.add(
                    ContextChainClipItem(
                        clip = clip,
                        matchedCue = matchedCue,
                        targetStartSeconds = anchorStartSec,
                        isDistinctVideoPrimary = hit.referenceId in primaryRefIds,
                        sourceFamily = ContextChainMatcher.sourceFamilyOf(clip.channelName, clip.videoId),
                        targetEndSeconds = anchorEndSec,
                    ),
                )
            }
            if (items.isEmpty()) return@withContext null

            val resolved = ResolvedContextChain(
                normalizedKey = normalized,
                displayPhrase = rawPhrase.trim(),
                meaningTr = meaningTr ?: ContextChainCatalog.knownMeaningTr(normalized),
                items = items,
                distinctVideoCount = items.mapTo(HashSet()) { it.clip.videoId }.size,
                distinctSourceCount = items.mapTo(HashSet()) { it.sourceFamily }.size,
                totalSceneCount = bestHitByScene.size,
            )
            synchronized(chainCacheLock) {
                resolvedChainLruCache[cacheKey] = resolved
            }
            phraseDistinctSceneCountCache[normalized] = resolved.totalSceneCount
            resolved
        }
    }

    /**
     * Fast check used by [WordLookupBottomSheet] to decide whether to show
     * "Diğer sahnelerde duy (N sahne)" — guarantees ZERO dead-end buttons.
     */
    suspend fun countContextChainScenes(
        rawPhrase: String,
        excludeReferenceId: String? = null,
    ): Int {
        val normalized = ContextChainCatalog.normalizePhrase(rawPhrase)
        if (normalized.length < 2) return 0

        if (excludeReferenceId == null) {
            phraseDistinctSceneCountCache[normalized]?.let { return it }
        }

        return withContext(Dispatchers.IO) {
            val candidates = dao.findCuePhraseCandidates(needle = normalized, limit = 200)
            val matchedRefIds = LinkedHashSet<String>()
            for (hit in candidates) {
                if (hit.referenceId !in matchedRefIds && ContextChainMatcher.containsWholePhrase(hit.textEn, normalized)) {
                    matchedRefIds.add(hit.referenceId)
                }
            }
            if (phraseDistinctSceneCountCache.size > MAX_COUNT_CACHE_SIZE) {
                phraseDistinctSceneCountCache.clear()
            }
            phraseDistinctSceneCountCache[normalized] = matchedRefIds.size
            if (excludeReferenceId != null && excludeReferenceId in matchedRefIds) {
                (matchedRefIds.size - 1).coerceAtLeast(0)
            } else {
                matchedRefIds.size
            }
        }
    }

    fun isContextChainCached(rawPhrase: String): Boolean {
        val normalized = ContextChainCatalog.normalizePhrase(rawPhrase)
        val prefix = "$normalized|"
        return synchronized(chainCacheLock) {
            resolvedChainLruCache.keys.any { it == normalized || it.startsWith(prefix) }
        }
    }

    /**
     * Clears in-memory LRU and summary caches (useful after local catalog updates or in tests).
     */
    fun clearMemoryCaches() {
        cachedDeckSummary = null
        synchronized(lruLock) {
            hydratedLruCache.clear()
        }
        synchronized(chainCacheLock) {
            resolvedChainLruCache.clear()
        }
        phraseDistinctSceneCountCache.clear()
    }

    internal fun hydratedCacheSizeForTest(): Int = synchronized(lruLock) { hydratedLruCache.size }

    private suspend fun hydrateEntities(entities: List<CatalogSceneEntity>): List<YouTubeReferenceClip> {
        if (entities.isEmpty()) return emptyList()

        val cachedHits = HashMap<String, YouTubeReferenceClip>(entities.size)
        val missingEntities = ArrayList<CatalogSceneEntity>(entities.size)
        synchronized(lruLock) {
            for (entity in entities) {
                val hit = hydratedLruCache[entity.referenceId]
                if (hit != null) {
                    cachedHits[entity.referenceId] = hit
                } else {
                    missingEntities.add(entity)
                }
            }
        }

        if (missingEntities.isNotEmpty()) {
            val missingIds = missingEntities.map { it.referenceId }
            val vocabByRef = dao.getFocusVocabForScenes(missingIds).groupBy { it.referenceId }
            val cuesByRef = dao.getLicensedCuesForScenes(missingIds).groupBy { it.referenceId }
            synchronized(lruLock) {
                for (entity in missingEntities) {
                    val clip = entity.toDomainOrNull(
                        vocabEntities = vocabByRef[entity.referenceId].orEmpty(),
                        cueEntities = cuesByRef[entity.referenceId].orEmpty(),
                    )
                    if (clip != null) {
                        hydratedLruCache[entity.referenceId] = clip
                        cachedHits[entity.referenceId] = clip
                    }
                }
            }
        }

        return entities.mapNotNull { cachedHits[it.referenceId] }
    }

    private fun CatalogSceneEntity.toDomainOrNull(
        vocabEntities: List<CatalogFocusVocabEntity>,
        cueEntities: List<CatalogLicensedCueEntity>,
    ): YouTubeReferenceClip? {
        if (!YouTubeUrlValidator.isValidVideoId(videoId)) return null
        val licenseState = runCatching {
            TranscriptLicenseState.valueOf(transcriptLicenseState)
        }.getOrDefault(TranscriptLicenseState.REFERENCE_ONLY_NO_TRANSCRIPT)

        // Policy gate: NEVER expose cues unless licenseState is VERIFIED_OPEN_LICENSE with non-blank source attribution
        val approvedCues = if (
            licenseState == TranscriptLicenseState.VERIFIED_OPEN_LICENSE &&
            !transcriptLicenseLabel.isNullOrBlank() &&
            !transcriptSourceUrl.isNullOrBlank()
        ) {
            cueEntities.map { cue ->
                SceneCue(
                    cueId = cue.cueId,
                    clipId = referenceId,
                    ordinal = cue.ordinal,
                    startMs = cue.startMs,
                    endMs = cue.endMs,
                    textEn = cue.textEn,
                    textTr = cue.textTr,
                    speaker = cue.speaker,
                    timingSource = TimingSource.SRT,
                    noteTr = cue.noteTr,
                )
            }
        } else {
            emptyList()
        }

        val canonicalWatchUrl = if (watchUrl.contains("/shorts/")) {
            YouTubeUrlValidator.buildExternalShortsUrl(videoId)
        } else {
            YouTubeUrlValidator.buildExternalWatchUrl(videoId, startSeconds)
        } ?: return null

        val tips = runCatching {
            if (listeningTipsJson.isBlank()) {
                emptyList()
            } else {
                json.decodeFromString(stringListSerializer, listeningTipsJson)
            }
        }.getOrDefault(emptyList())

        return YouTubeReferenceClip(
            referenceId = referenceId,
            videoId = videoId,
            title = title,
            subtitleTr = subtitleTr,
            channelName = channelName,
            channelUrl = channelUrl,
            watchUrl = canonicalWatchUrl,
            oEmbedVerifiedAt = oEmbedVerifiedAt,
            startSeconds = startSeconds.coerceAtLeast(0),
            endSeconds = endSeconds.coerceAtLeast(startSeconds + 1),
            cefrEstimate = cefrEstimate,
            topic = topic,
            accent = accent,
            transcriptLicenseState = if (approvedCues.isNotEmpty()) {
                TranscriptLicenseState.VERIFIED_OPEN_LICENSE
            } else {
                TranscriptLicenseState.REFERENCE_ONLY_NO_TRANSCRIPT
            },
            transcriptLicenseLabel = transcriptLicenseLabel,
            transcriptAttribution = transcriptAttribution,
            transcriptSourceUrl = transcriptSourceUrl,
            linkedOfflineClipId = linkedOfflineClipId,
            originalStudyGuideTr = originalStudyGuideTr,
            listeningTipsTr = tips,
            focusVocab = vocabEntities.map {
                YouTubeFocusVocab(
                    term = it.term,
                    contextSentenceEn = it.contextSentenceEn,
                    contextSentenceTr = it.contextSentenceTr,
                    cefrHint = it.cefrHint,
                    noteTr = it.noteTr,
                )
            },
            licensedCues = approvedCues,
        )
    }

    companion object {
        const val ASSET_PATH = SceneCatalogDatabase.ASSET_PATH
        const val DEFAULT_WINDOW_RADIUS = 5
        const val DEFAULT_QUEUE_PAGE_SIZE = 40
        const val MAX_HYDRATED_CACHE_SIZE = 48
        const val MAX_CHAIN_CACHE_SIZE = 32
        const val MAX_COUNT_CACHE_SIZE = 256
        const val MAX_CONTEXT_CHAIN_ITEMS = 24

        /**
         * Converts arbitrary user text into a safe SQLite FTS4 prefix query (`tok1* tok2*`).
         * Folds Turkish diacritics and strips FTS4 syntax characters so malformed queries can never crash SQLite.
         */
        fun buildFtsMatchQuery(rawQuery: String): String {
            val folded = foldTurkishForSearch(rawQuery.trim())
            val tokens = Regex("[a-z0-9]+")
                .findAll(folded)
                .map { it.value }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(8)
                .toList()
            if (tokens.isEmpty()) return ""
            return tokens.joinToString(" ") { "$it*" }
        }

        private fun foldTurkishForSearch(input: String): String {
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    'ç', 'Ç' -> sb.append('c')
                    'ğ', 'Ğ' -> sb.append('g')
                    'ı', 'İ', 'I' -> sb.append('i')
                    'ö', 'Ö' -> sb.append('o')
                    'ş', 'Ş' -> sb.append('s')
                    'ü', 'Ü' -> sb.append('u')
                    else -> sb.append(ch.lowercaseChar())
                }
            }
            return sb.toString()
        }
    }
}
