package com.example.feature.youtube

import com.example.core.model.SceneCue

enum class SubtitleTextScale {
    SMALL,
    MEDIUM,
    LARGE,
}

enum class SubtitleBackdropStyle {
    CINEMA_DARK,
    HIGH_CONTRAST,
    MINIMAL,
}

/**
 * Pure, deterministic helpers for sentence-by-sentence (cue-to-cue) navigation,
 * standalone relative clip timing (`0:00` -> clip duration, never raw YouTube offsets),
 * and honest YouTube quality label formatting.
 */
object CueNavigationPolicy {

    /**
     * Zero-allocation fast path: returns [cues] as-is (exact identity) when already sorted by
     * non-decreasing [SceneCue.startMs], avoiding per-tick List copies during playback & scrubbing.
     */
    internal fun orderedByStart(cues: List<SceneCue>): List<SceneCue> {
        if (cues.size <= 1) return cues
        for (i in 1 until cues.size) {
            if (cues[i - 1].startMs > cues[i].startMs) {
                return cues.sortedBy { it.startMs }
            }
        }
        return cues
    }

    /**
     * If the user is more than [restartThresholdMs] into the current sentence,
     * tapping "Previous Sentence" restarts the current sentence cleanly; otherwise
     * it jumps directly to the start of the preceding sentence (or clip start `0:00`).
     */
    fun previousCueTargetMs(
        cues: List<SceneCue>,
        currentPositionMs: Long,
        segmentStartMs: Long,
        restartThresholdMs: Long = 1_200L,
    ): Long {
        if (cues.isEmpty()) return segmentStartMs
        val ordered = orderedByStart(cues)
        val activeIdx = ordered.indexOfLast { currentPositionMs >= it.startMs - 120L }
        if (activeIdx <= 0) {
            return ordered.first().startMs.coerceAtLeast(segmentStartMs)
        }
        val currentCue = ordered[activeIdx]
        return if (currentPositionMs - currentCue.startMs > restartThresholdMs) {
            currentCue.startMs.coerceAtLeast(segmentStartMs)
        } else {
            ordered[activeIdx - 1].startMs.coerceAtLeast(segmentStartMs)
        }
    }

    /**
     * Returns the start timestamp (absolute ms) of the next sentence after [currentPositionMs],
     * or `null` if the user is already on the final sentence of the clip.
     */
    fun nextCueTargetMs(
        cues: List<SceneCue>,
        currentPositionMs: Long,
    ): Long? {
        if (cues.isEmpty()) return null
        val ordered = orderedByStart(cues)
        val nextCue = ordered.firstOrNull { it.startMs > currentPositionMs + 150L }
        return nextCue?.startMs
    }

    /**
     * Returns 1-based ordinal of the currently active (or closest started) sentence inside the clip.
     */
    fun activeCueOrdinalOneBased(
        cues: List<SceneCue>,
        activeCues: List<SceneCue>,
        currentPositionMs: Long,
    ): Int {
        if (cues.isEmpty()) return 0
        val ordered = orderedByStart(cues)
        val activeId = activeCues.firstOrNull()?.cueId
        if (activeId != null) {
            val idx = ordered.indexOfFirst { it.cueId == activeId }
            if (idx >= 0) return idx + 1
        }
        val startedIdx = ordered.indexOfLast { currentPositionMs >= it.startMs - 120L }
        return if (startedIdx >= 0) startedIdx + 1 else 1
    }

    /**
     * Returns the spoken cue active at (or immediately preceding) [positionMs] for live scrub previews.
     */
    fun cueAtPosition(
        cues: List<SceneCue>,
        positionMs: Long,
    ): SceneCue? {
        if (cues.isEmpty()) return null
        val ordered = orderedByStart(cues)
        ordered.firstOrNull { positionMs in it.startMs..it.endMs }?.let { return it }
        return ordered.lastOrNull { positionMs >= it.startMs - 120L } ?: ordered.first()
    }

    /**
     * Converts an absolute YouTube playback timestamp into a standalone clip-relative timestamp
     * clamped strictly within `[0, segmentDurationMs]`.
     */
    fun relativeClipPositionMs(
        absolutePositionMs: Long,
        segmentStartMs: Long,
        segmentEndMs: Long,
    ): Long {
        val durationMs = (segmentEndMs - segmentStartMs).coerceAtLeast(1_000L)
        return (absolutePositionMs - segmentStartMs).coerceIn(0L, durationMs)
    }

    /**
     * Converts an individual cue's absolute YouTube timestamp into its clip-relative offset (`0:00`..duration).
     */
    fun relativeCueOffsetMs(
        cueStartMs: Long,
        segmentStartMs: Long,
        segmentEndMs: Long,
    ): Long = relativeClipPositionMs(cueStartMs, segmentStartMs, segmentEndMs)

    /**
     * Formats clip-relative milliseconds as `0:00` (or `h:mm:ss` if ever >= 1 hour).
     */
    fun formatRelativeClipTime(relativeMs: Long): String {
        val totalSec = (relativeMs.coerceAtLeast(0L) / 1_000L).toInt()
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        return if (hours > 0) {
            "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
        } else {
            "$minutes:${seconds.toString().padStart(2, '0')}"
        }
    }

    fun isHdQuality(rawQuality: String): Boolean = when (rawQuality.lowercase()) {
        "hd720", "hd1080", "hd1440", "hd2160", "highres" -> true
        else -> false
    }

    fun qualityShortBadge(rawQuality: String): String? = when (rawQuality.lowercase()) {
        "hd2160", "highres" -> "4K"
        "hd1440" -> "1440p"
        "hd1080" -> "1080p HD"
        "hd720" -> "720p HD"
        "large" -> "480p"
        "medium" -> "360p"
        "small" -> "240p"
        else -> null
    }

    fun qualityDisplayLabel(rawQuality: String): String = when (rawQuality.lowercase()) {
        "auto", "default", "unknown", "" -> "Otomatik (Önerilen)"
        "hd2160", "highres" -> "4K Ultra HD"
        "hd1440" -> "1440p QHD"
        "hd1080" -> "1080p Full HD"
        "hd720" -> "720p HD"
        "large" -> "480p SD"
        "medium" -> "360p"
        "small" -> "240p"
        "tiny" -> "144p"
        else -> rawQuality
    }
}
