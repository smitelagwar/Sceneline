"""SRT/VTT parsing, meaning-based segmentation, drift correction, and EN/TR JSON validation (04)."""

from __future__ import annotations

import html
import re
from dataclasses import dataclass
from typing import Any

from models import DEFAULT_SCREENED_TERMS

SRT_TIME_RE = re.compile(
    r"^\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})"
)
VTT_SHORT_TIME_RE = re.compile(
    r"^\s*(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(\d{2}):(\d{2})\.(\d{3})"
)
HTML_TAG_RE = re.compile(r"<[^>]+>")
SCRIPT_BLOCK_RE = re.compile(r"(?is)<(script|style)[^>]*>.*?</\1>")
KARAOKE_BRACE_RE = re.compile(r"\{\\[^}]*\}")
WHITESPACE_RE = re.compile(r"\s+")
WORD_RE = re.compile(r"[a-zA-Z']+")


@dataclass
class RawSubtitleCue:
    index: int
    startMs: int
    endMs: int
    text: str


@dataclass
class SegmentCandidate:
    originalStartMs: int
    originalEndMs: int
    cues: list[RawSubtitleCue]
    durationMs: int
    wordCount: int
    wordsPerMinute: float
    flags: list[str]


def _to_ms(h: int, m: int, s: int, ms: int) -> int:
    return ((h * 60 + m) * 60 + s) * 1000 + ms


def sanitize_subtitle_text(raw: str) -> str:
    """Strips script/style blocks, HTML/karaoke tags, and normalizes whitespace safely."""
    text = SCRIPT_BLOCK_RE.sub("", raw)
    text = KARAOKE_BRACE_RE.sub("", text)
    text = HTML_TAG_RE.sub("", text)
    text = html.unescape(text)
    text = WHITESPACE_RE.sub(" ", text).strip()
    return text


def parse_srt_or_vtt(raw_text: str) -> tuple[list[RawSubtitleCue], list[str]]:
    """
    Safely parses SRT or WebVTT content (UTF-8 BOM, CRLF, VTT NOTE/STYLE, HTML tags,
    negative/zero-duration rejection, overlap reporting).
    Returns (valid_cues, warnings).
    """
    cleaned = raw_text.lstrip("\ufeff").replace("\r\n", "\n").replace("\r", "\n")
    blocks = re.split(r"\n{2,}", cleaned.strip())
    cues: list[RawSubtitleCue] = []
    warnings: list[str] = []

    for block in blocks:
        lines = [ln.strip() for ln in block.split("\n") if ln.strip()]
        if not lines:
            continue
        head_upper = lines[0].upper()
        if head_upper.startswith("WEBVTT") or head_upper.startswith("NOTE") or head_upper.startswith("STYLE") or head_upper.startswith("REGION"):
            continue

        time_line_idx = -1
        start_ms = -1
        end_ms = -1
        for i, ln in enumerate(lines):
            m_full = SRT_TIME_RE.match(ln)
            if m_full:
                h1, m1, s1, ms1, h2, m2, s2, ms2 = map(int, m_full.groups())
                start_ms = _to_ms(h1, m1, s1, ms1)
                end_ms = _to_ms(h2, m2, s2, ms2)
                time_line_idx = i
                break
            m_short = VTT_SHORT_TIME_RE.match(ln)
            if m_short:
                m1, s1, ms1, m2, s2, ms2 = map(int, m_short.groups())
                start_ms = _to_ms(0, m1, s1, ms1)
                end_ms = _to_ms(0, m2, s2, ms2)
                time_line_idx = i
                break

        if time_line_idx < 0:
            warnings.append(f"Skipped non-cue block: {lines[0][:40]}")
            continue

        if start_ms < 0 or end_ms <= start_ms:
            warnings.append(f"Rejected invalid/non-positive cue duration: {start_ms}->{end_ms}")
            continue

        body = sanitize_subtitle_text(" ".join(lines[time_line_idx + 1 :]))
        if not body:
            warnings.append(f"Skipped empty cue at {start_ms}ms")
            continue

        cues.append(RawSubtitleCue(index=len(cues) + 1, startMs=start_ms, endMs=end_ms, text=body))

    cues.sort(key=lambda c: (c.startMs, c.endMs))
    for i in range(1, len(cues)):
        if cues[i].startMs < cues[i - 1].endMs:
            warnings.append(
                f"Overlap detected between cue {cues[i - 1].index} ({cues[i - 1].endMs}ms) "
                f"and cue {cues[i].index} ({cues[i].startMs}ms)"
            )
    return cues, warnings


def propose_meaningful_segments(
    cues: list[RawSubtitleCue],
    min_duration_ms: int = 3_500,
    max_duration_ms: int = 16_000,
    breath_pad_ms: int = 300,
    max_gap_ms: int = 2_200,
) -> list[SegmentCandidate]:
    """
    Groups consecutive cues into complete-thought learning clips (3.5–16s) with breath padding
    (150–350ms) and screens for profanity/high-WPM rather than blind fixed slicing (03 §3.5).
    """
    candidates: list[SegmentCandidate] = []
    n = len(cues)
    i = 0
    while i < n:
        group = [cues[i]]
        j = i + 1
        while j < n:
            gap = cues[j].startMs - group[-1].endMs
            projected_dur = (cues[j].endMs + breath_pad_ms) - max(0, group[0].startMs - breath_pad_ms)
            ends_sentence = group[-1].text.rstrip().endswith((".", "!", "?", "”", "\""))
            if gap > max_gap_ms or projected_dur > max_duration_ms:
                break
            if ends_sentence and (group[-1].endMs - group[0].startMs) >= min_duration_ms:
                break
            group.append(cues[j])
            j += 1

        orig_start = max(0, group[0].startMs - breath_pad_ms)
        orig_end = group[-1].endMs + breath_pad_ms
        dur_ms = orig_end - orig_start
        joined_text = " ".join(c.text for c in group)
        words = WORD_RE.findall(joined_text.lower())
        wpm = (len(words) / (dur_ms / 60_000.0)) if dur_ms > 0 else 0.0

        flags: list[str] = []
        if dur_ms < min_duration_ms:
            flags.append("TOO_SHORT")
        if dur_ms > max_duration_ms:
            flags.append("TOO_LONG")
        if any(w in DEFAULT_SCREENED_TERMS for w in words):
            flags.append("PROFANITY_SCREENED")
        if wpm > 220.0:
            flags.append("HIGH_SPEECH_RATE")
        if len(words) < 4:
            flags.append("LOW_DIALOGUE_DENSITY")

        candidates.append(
            SegmentCandidate(
                originalStartMs=orig_start,
                originalEndMs=orig_end,
                cues=group,
                durationMs=dur_ms,
                wordCount=len(words),
                wordsPerMinute=round(wpm, 1),
                flags=flags,
            )
        )
        i = j
    return candidates


def apply_linear_drift_correction(
    cues: list[RawSubtitleCue],
    anchors: list[tuple[int, int]],
    max_duration_ms: int | None = None,
) -> list[RawSubtitleCue]:
    """
    Applies monotonic linear or piecewise-linear drift correction `t_corrected = a * t + b`
    from anchor pairs `(source_subtitle_ms, reference_video_ms)` (04 §Manuel düzeltme ve drift).
    """
    if not anchors:
        return list(cues)

    sorted_anchors = sorted(anchors, key=lambda pair: pair[0])
    if len(sorted_anchors) == 1:
        offset = sorted_anchors[0][1] - sorted_anchors[0][0]

        def map_time(t: int) -> int:
            return t + offset
    else:
        # Verify strictly increasing anchors so mapping stays monotonic (a > 0)
        for k in range(1, len(sorted_anchors)):
            if sorted_anchors[k][0] <= sorted_anchors[k - 1][0] or sorted_anchors[k][1] <= sorted_anchors[k - 1][1]:
                raise ValueError("Drift correction anchors must be strictly increasing in both domains.")

        def map_time(t: int) -> int:
            if t <= sorted_anchors[0][0]:
                s1, v1 = sorted_anchors[0]
                s2, v2 = sorted_anchors[1]
            elif t >= sorted_anchors[-1][0]:
                s1, v1 = sorted_anchors[-2]
                s2, v2 = sorted_anchors[-1]
            else:
                s1, v1 = sorted_anchors[0]
                s2, v2 = sorted_anchors[1]
                for k in range(len(sorted_anchors) - 1):
                    if sorted_anchors[k][0] <= t <= sorted_anchors[k + 1][0]:
                        s1, v1 = sorted_anchors[k]
                        s2, v2 = sorted_anchors[k + 1]
                        break
            a = (v2 - v1) / float(s2 - s1)
            b = v1 - a * s1
            return int(round(a * t + b))

    corrected: list[RawSubtitleCue] = []
    for cue in cues:
        new_start = max(0, map_time(cue.startMs))
        new_end = max(new_start + 1, map_time(cue.endMs))
        if max_duration_ms is not None:
            new_start = min(new_start, max(0, max_duration_ms - 1))
            new_end = min(new_end, max_duration_ms)
            if new_end <= new_start:
                continue
        corrected.append(
            RawSubtitleCue(
                index=cue.index,
                startMs=new_start,
                endMs=new_end,
                text=cue.text,
            )
        )
    return corrected


def validate_translation_payload(
    en_cues: list[dict[str, Any]],
    tr_items: list[dict[str, Any]],
) -> tuple[bool, list[str]]:
    """
    Validates EN/TR translation JSON schema per 04_ALTYAZI_SENKRON_CEVIRI.md:
    - Exact ID set and order parity
    - Unique IDs
    - Non-empty TR text
    - Every note's `spanEn` actually appears in the source EN cue text (case-insensitive)
    """
    errors: list[str] = []
    en_ids = [c.get("cueId") or c.get("id") for c in en_cues]
    tr_ids = [t.get("id") or t.get("cueId") for t in tr_items]

    if len(set(en_ids)) != len(en_ids):
        errors.append("Duplicate EN cue IDs found.")
    if len(set(tr_ids)) != len(tr_ids):
        errors.append("Duplicate TR translation IDs found.")
    if en_ids != tr_ids:
        errors.append(f"ID parity/order mismatch between EN ({en_ids}) and TR ({tr_ids}).")
        return False, errors

    for en_cue, tr_item in zip(en_cues, tr_items):
        cid = tr_item.get("id") or tr_item.get("cueId")
        tr_text = (tr_item.get("tr") or tr_item.get("textTr") or "").strip()
        if not tr_text:
            errors.append(f"Empty TR translation for cue '{cid}'.")

        en_text = (en_cue.get("textEn") or en_cue.get("text") or "").lower()
        for note in tr_item.get("notes") or []:
            span_en = (note.get("spanEn") or "").strip()
            if not span_en:
                errors.append(f"Empty spanEn in note for cue '{cid}'.")
            elif span_en.lower() not in en_text:
                errors.append(f"Note spanEn '{span_en}' not found in EN cue '{cid}': '{en_text}'.")

    return len(errors) == 0, errors
