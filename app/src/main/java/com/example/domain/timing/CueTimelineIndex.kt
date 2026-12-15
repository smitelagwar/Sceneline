package com.example.domain.timing

import com.example.core.model.SceneCue
import java.util.Locale

/**
 * Interval-indexed cue timeline supporting overlapping cues via prefix maxEnd tracking,
 * deterministic prev/next cue navigation, and tabular timecode formatting.
 */
class CueTimelineIndex(rawCues: List<SceneCue>) {

    val cues: List<SceneCue> = rawCues.sortedWith(
        compareBy<SceneCue> { it.startMs }.thenBy { it.endMs }.thenBy { it.ordinal },
    )

    private val prefixMaxEnd: LongArray = LongArray(cues.size).also { arr ->
        var runningMax = Long.MIN_VALUE
        for (i in cues.indices) {
            if (cues[i].endMs > runningMax) runningMax = cues[i].endMs
            arr[i] = runningMax
        }
    }

    /**
     * Returns all cues active at [positionMs] (inclusive start, exclusive end),
     * correctly preserving overlapping cues.
     */
    fun activeCuesAt(positionMs: Long): List<SceneCue> {
        if (cues.isEmpty() || positionMs < 0L) return emptyList()

        // Binary search for the rightmost cue with startMs <= positionMs
        var lo = 0
        var hi = cues.lastIndex
        var upperIdx = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cues[mid].startMs <= positionMs) {
                upperIdx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (upperIdx < 0) return emptyList()

        val result = mutableListOf<SceneCue>()
        var idx = upperIdx
        while (idx >= 0 && prefixMaxEnd[idx] > positionMs) {
            val cue = cues[idx]
            if (positionMs >= cue.startMs && positionMs < cue.endMs) {
                result.add(cue)
            }
            idx--
        }
        return result.asReversed()
    }

    fun primaryActiveCue(positionMs: Long): SceneCue? = activeCuesAt(positionMs).lastOrNull()

    fun previousCue(positionMs: Long): SceneCue? {
        if (cues.isEmpty()) return null
        val active = primaryActiveCue(positionMs)
        if (active != null) {
            // If user is more than 1.2s into current cue, restart current cue; otherwise jump to previous
            if (positionMs - active.startMs > 1200L) return active
            val activeIdx = cues.indexOfFirst { it.cueId == active.cueId }
            return if (activeIdx > 0) cues[activeIdx - 1] else cues.first()
        }
        return cues.lastOrNull { it.startMs < positionMs } ?: cues.first()
    }

    fun nextCue(positionMs: Long): SceneCue? {
        if (cues.isEmpty()) return null
        val active = primaryActiveCue(positionMs)
        if (active != null) {
            val activeIdx = cues.indexOfFirst { it.cueId == active.cueId }
            return if (activeIdx in 0 until cues.lastIndex) cues[activeIdx + 1] else cues.last()
        }
        return cues.firstOrNull { it.startMs > positionMs } ?: cues.last()
    }

    companion object {
        fun formatTimecode(ms: Long): String {
            val safeMs = ms.coerceAtLeast(0L)
            val totalSeconds = safeMs / 1000L
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            val tenths = (safeMs % 1000L) / 100L
            return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
        }

        fun formatShortDuration(ms: Long): String {
            val safeSeconds = ((ms.coerceAtLeast(0L) + 500L) / 1000L)
            val minutes = safeSeconds / 60L
            val seconds = safeSeconds % 60L
            return if (minutes > 0) {
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            } else {
                "${seconds} sn"
            }
        }

        /**
         * Returns the active 0-based word ordinal inside [cue] at [positionMs] ONLY when
         * the cue carries verified word-level timestamps (FORCED_ALIGNMENT or MANUAL).
         * Returns null when real word timestamps are absent — never fabricates even-split karaoke.
         */
        fun activeWordOrdinalAt(cue: SceneCue, positionMs: Long): Int? {
            if (!cue.hasVerifiedWordTimings) return null
            if (positionMs < cue.startMs || positionMs >= cue.endMs) return null
            val hit = cue.wordTimings.firstOrNull { wt ->
                wt.hasValidRange && positionMs >= wt.startMs!! && positionMs < wt.endMs!!
            }
            return hit?.ordinal
        }
    }
}
