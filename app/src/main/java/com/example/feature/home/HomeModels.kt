package com.example.feature.home

import androidx.compose.runtime.Immutable
import com.example.core.db.CatalogQueueRow

@Immutable
enum class HomeSceneCategory {
    MOVIE,
    SERIES,
    ANIMATION,
    SHORT,
}

@Immutable
data class HomeSceneCard(
    val referenceId: String,
    val videoId: String,
    val displayTitle: String,
    val cefrLevel: String,
    val durationSeconds: Int,
    val category: HomeSceneCategory,
    val sourceFamily: String,
    val isVerticalShort: Boolean = false,
)

@Immutable
data class HomePatternCard(
    val normalizedKey: String,
    val phrase: String,
    val meaningTr: String,
)

@Immutable
data class HomeComprehensionCard(
    val challengeId: String,
    val videoId: String,
    val franchise: String,
    val cefrLevel: String,
    val sentenceCount: Int,
)

@Immutable
data class HomeShowcaseSnapshot(
    val hero: HomeSceneCard? = null,
    val verticalShorts: List<HomeSceneCard> = emptyList(),
    val movies: List<HomeSceneCard> = emptyList(),
    val series: List<HomeSceneCard> = emptyList(),
    val animations: List<HomeSceneCard> = emptyList(),
    val featuredPatterns: List<HomePatternCard> = emptyList(),
    val availableCefrLevels: List<String> = emptyList(),
) {
    val hasOnlineContent: Boolean
        get() = hero != null ||
            verticalShorts.isNotEmpty() ||
            movies.isNotEmpty() ||
            series.isNotEmpty() ||
            animations.isNotEmpty()
}

internal fun CatalogQueueRow.toHomeSceneCard(
    category: HomeSceneCategory,
    sourceFamily: String,
    isVerticalShort: Boolean = false,
): HomeSceneCard = HomeSceneCard(
    referenceId = referenceId,
    videoId = videoId,
    displayTitle = cleanHomeDisplayTitle(title),
    cefrLevel = cefrEstimate,
    durationSeconds = segmentDurationSeconds,
    category = category,
    sourceFamily = sourceFamily,
    isVerticalShort = isVerticalShort,
)

/**
 * Strips long scene suffixes after `—` / `–` / `|` so Netflix-style poster titles stay crisp,
 * scannable, and clutter-free (e.g. "The Lord of the Rings — You Shall Not Pass" -> "The Lord of the Rings").
 */
internal fun cleanHomeDisplayTitle(rawTitle: String): String {
    val trimmed = rawTitle.trim()
    if (trimmed.isEmpty()) return ""
    val separators = listOf(" — ", " – ", " | ", " - ")
    for (sep in separators) {
        val idx = trimmed.indexOf(sep)
        if (idx >= 3) {
            return trimmed.substring(0, idx).trim()
        }
    }
    return trimmed
}
