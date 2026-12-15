package com.example.domain.timing

import com.example.core.model.TimingSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleParserTest {

    @Test
    fun `parses UTF-8 BOM, CRLF, Turkish characters, and strips HTML tags safely`() {
        val raw = "\uFEFF1\r\n" +
            "00:00:17,375 --> 00:00:19,458\r\n" +
            "Hello, Mr. Snail!\r\n\r\n" +
            "2\r\n" +
            "00:00:19,458 --> 00:00:22,333\r\n" +
            "Aw, you cute little <i>Cornu aspersum</i>.\r\n" +
            "<script>alert(1)</script>Şeker ğüçöİı\r\n"

        val cues = SubtitleParser.parse(raw)
        assertEquals(2, cues.size)
        assertEquals(17_375L, cues[0].startMs)
        assertEquals(19_458L, cues[0].endMs)
        assertEquals("Hello, Mr. Snail!", cues[0].text)
        assertEquals("Aw, you cute little Cornu aspersum.\nalert(1)Şeker ğüçöİı", cues[1].text)
        assertEquals(TimingSource.SRT, cues[0].timingSource)
    }

    @Test
    fun `parses WebVTT ignoring NOTE, STYLE, and short MM SS timestamps`() {
        val vtt = """
            WEBVTT

            NOTE This is a comment block
            and should be skipped

            STYLE
            ::cue { color: white; }

            00:01.200 --> 00:03.500 align:start
            Look at her go!

            00:03.500 --> 00:03.500
            Zero duration should be dropped

            00:05.000 --> 00:04.000
            Negative duration should be dropped

            00:04.000 --> 00:06.250
            Wow!
        """.trimIndent()

        val cues = SubtitleParser.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals(TimingSource.VTT, cues[0].timingSource)
        assertEquals(1_200L, cues[0].startMs)
        assertEquals(3_500L, cues[0].endMs)
        assertEquals("Look at her go!", cues[0].text)
        assertEquals(4_000L, cues[1].startMs)
        assertEquals(6_250L, cues[1].endMs)
        assertEquals("Wow!", cues[1].text)
    }

    @Test
    fun `applies offset and 24 to 25 fps drift scale with timeline clamp`() {
        val srt = """
            1
            00:00:10,000 --> 00:00:12,000
            Easy, guys.
        """.trimIndent()

        val cues = SubtitleParser.parse(
            rawContent = srt,
            offsetMs = -2_000L,
            driftScale = 24.0 / 25.0,
            clampMaxMs = 9_000L,
        )
        assertEquals(1, cues.size)
        assertEquals(7_600L, cues[0].startMs)
        assertEquals(9_000L, cues[0].endMs)
    }

    @Test
    fun `returns empty list on malformed input without throwing`() {
        val cues = SubtitleParser.parse("not a subtitle\n99:99:99,999 --> bad\nhello")
        assertTrue(cues.isEmpty())
    }
}
