package com.example.domain.timing

import com.example.core.model.SceneCue
import com.example.core.model.TimingSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CueTimelineIndexTest {

    private fun cue(id: String, ordinal: Int, start: Long, end: Long) = SceneCue(
        cueId = id,
        clipId = "clip_1",
        ordinal = ordinal,
        startMs = start,
        endMs = end,
        textEn = "Line $id",
        textTr = "Satır $id",
        speaker = null,
        timingSource = TimingSource.SRT,
        noteTr = null,
    )

    @Test
    fun `returns all overlapping cues without missing longer enclosing intervals`() {
        val index = CueTimelineIndex(
            listOf(
                cue("long", 1, 1_000L, 10_000L),
                cue("short1", 2, 2_000L, 4_000L),
                cue("short2", 3, 5_000L, 7_000L),
            ),
        )

        val activeAt3000 = index.activeCuesAt(3_000L).map { it.cueId }
        assertEquals(listOf("long", "short1"), activeAt3000)

        val activeAt6000 = index.activeCuesAt(6_000L).map { it.cueId }
        assertEquals(listOf("long", "short2"), activeAt6000)

        assertNull(index.primaryActiveCue(10_000L)) // endMs is exclusive
        assertEquals("long", index.primaryActiveCue(1_000L)?.cueId) // startMs is inclusive
    }

    @Test
    fun `previous and next cue navigation respects 1_2s restart threshold`() {
        val index = CueTimelineIndex(
            listOf(
                cue("c1", 1, 500L, 3_000L),
                cue("c2", 2, 3_000L, 6_000L),
                cue("c3", 3, 6_500L, 9_000L),
            ),
        )

        // Deep inside c2 (>1200ms after 3000) -> restarts c2
        assertEquals("c2", index.previousCue(4_500L)?.cueId)
        // Near start of c2 (<=1200ms after 3000) -> jumps to c1
        assertEquals("c1", index.previousCue(3_500L)?.cueId)
        // Next cue from c2 -> c3
        assertEquals("c3", index.nextCue(4_000L)?.cueId)
        // Next cue in gap between c2 and c3 -> c3
        assertEquals("c3", index.nextCue(6_200L)?.cueId)
    }

    @Test
    fun `formats tabular timecode and short duration deterministically`() {
        assertEquals("00:00.0", CueTimelineIndex.formatTimecode(0L))
        assertEquals("00:17.3", CueTimelineIndex.formatTimecode(17_375L))
        assertEquals("01:05.9", CueTimelineIndex.formatTimecode(65_950L))
        assertEquals("9 sn", CueTimelineIndex.formatShortDuration(9_000L))
        assertEquals("14 sn", CueTimelineIndex.formatShortDuration(14_334L))
    }
}
