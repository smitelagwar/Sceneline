package com.example.domain.timing

import com.example.core.model.TimingSource
import kotlin.math.roundToLong

data class ParsedSubtitleCue(
    val ordinal: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val timingSource: TimingSource,
)

/**
 * Defensive SRT and WebVTT parser adhering to 04_ALTYAZI_SENKRON_CEVIRI.md:
 * - Strips UTF-8 BOM and normalizes CRLF/CR line endings
 * - Ignores WebVTT headers, NOTE, STYLE, and REGION blocks
 * - Supports HH:MM:SS,mmm, HH:MM:SS.mmm, and MM:SS.mmm formats
 * - Sanitizes HTML-like tags and control characters as untrusted text
 * - Drops malformed or non-positive duration blocks without crashing
 * - Supports linear drift/offset correction (t_corrected = a * t + b, a > 0)
 */
object SubtitleParser {

    private val timingLineRegex = Regex(
        """^\s*(\d{1,2}:)?(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}:)?(\d{2}):(\d{2})[,.](\d{1,3}).*$""",
    )
    private val htmlTagRegex = Regex("""</?[^>]+>""")
    private val multiSpaceRegex = Regex("""[ \t]+""")

    fun parse(
        rawContent: String,
        sourceHint: TimingSource = TimingSource.SRT,
        offsetMs: Long = 0L,
        driftScale: Double = 1.0,
        clampMaxMs: Long? = null,
    ): List<ParsedSubtitleCue> {
        require(driftScale > 0.0) { "driftScale must be positive" }

        val cleaned = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")

        val isVtt = cleaned.trimStart().startsWith("WEBVTT", ignoreCase = true) ||
            sourceHint == TimingSource.VTT
        val detectedSource = if (isVtt) TimingSource.VTT else sourceHint

        val blocks = cleaned.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<ParsedSubtitleCue>()

        for (rawBlock in blocks) {
            val lines = rawBlock.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue

            val firstLine = lines.first().trim()
            if (firstLine.startsWith("WEBVTT", ignoreCase = true) ||
                firstLine.startsWith("NOTE", ignoreCase = true) ||
                firstLine.startsWith("STYLE", ignoreCase = true) ||
                firstLine.startsWith("REGION", ignoreCase = true)
            ) {
                continue
            }

            val timingIndex = lines.indexOfFirst { timingLineRegex.matches(it) }
            if (timingIndex < 0) continue

            val match = timingLineRegex.matchEntire(lines[timingIndex]) ?: continue
            val rawStart = parseTimestampMatch(match, groupOffset = 1) ?: continue
            val rawEnd = parseTimestampMatch(match, groupOffset = 5) ?: continue
            if (rawEnd <= rawStart) continue

            val textLines = lines.drop(timingIndex + 1)
                .map(::sanitizeTextLine)
                .filter { it.isNotBlank() }
            if (textLines.isEmpty()) continue

            val correctedStart = ((rawStart * driftScale).roundToLong() + offsetMs).coerceAtLeast(0L)
            var correctedEnd = ((rawEnd * driftScale).roundToLong() + offsetMs).coerceAtLeast(0L)
            if (clampMaxMs != null) {
                correctedEnd = correctedEnd.coerceAtMost(clampMaxMs)
            }
            if (correctedEnd <= correctedStart) continue

            cues += ParsedSubtitleCue(
                ordinal = cues.size + 1,
                startMs = correctedStart,
                endMs = correctedEnd,
                text = textLines.joinToString("\n"),
                timingSource = detectedSource,
            )
        }

        return cues.sortedWith(compareBy<ParsedSubtitleCue> { it.startMs }.thenBy { it.endMs })
            .mapIndexed { idx, cue -> cue.copy(ordinal = idx + 1) }
    }

    private fun parseTimestampMatch(match: MatchResult, groupOffset: Int): Long? {
        val hoursRaw = match.groupValues[groupOffset].removeSuffix(":")
        val hours = if (hoursRaw.isEmpty()) 0L else hoursRaw.toLongOrNull() ?: return null
        val minutes = match.groupValues[groupOffset + 1].toLongOrNull() ?: return null
        val seconds = match.groupValues[groupOffset + 2].toLongOrNull() ?: return null
        val millisRaw = match.groupValues[groupOffset + 3]
        val millis = millisRaw.padEnd(3, '0').take(3).toLongOrNull() ?: return null
        if (minutes !in 0..59 || seconds !in 0..59) return null
        return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
    }

    private fun sanitizeTextLine(line: String): String {
        val withoutTags = htmlTagRegex.replace(line, "")
        val withoutControl = buildString(withoutTags.length) {
            for (ch in withoutTags) {
                if (!ch.isISOControl() || ch == '\t') append(ch)
            }
        }
        return multiSpaceRegex.replace(withoutControl.trim(), " ")
    }
}
