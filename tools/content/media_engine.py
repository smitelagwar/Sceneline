"""FFmpeg/FFprobe media ingestion, licensed re-encoding, loudness analysis, and QA validation (03 §3.3, §3.7, §3.8)."""

from __future__ import annotations

import hashlib
import json
import os
import re
import subprocess
from pathlib import Path
from typing import Any

from models import MediaProbeResult, QaReport, RightsPolicyError, RightsRecord
from rights_gate import assert_not_youtube_media_input, verify_rights

MEAN_VOL_RE = re.compile(r"mean_volume:\s*(-?\d+(?:\.\d+)?)\s*dB")
MAX_VOL_RE = re.compile(r"max_volume:\s*(-?\d+(?:\.\d+)?)\s*dB")


def compute_sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def check_mp4_moov_before_mdat(path: Path) -> bool:
    """Checks top-level MP4 boxes to confirm `+faststart` placed `moov` before `mdat`."""
    try:
        with path.open("rb") as f:
            size = os.fstat(f.fileno()).st_size
            pos = 0
            while pos + 8 <= size:
                f.seek(pos)
                header = f.read(8)
                if len(header) < 8:
                    break
                box_size = int.from_bytes(header[:4], "big")
                box_type = header[4:8].decode("latin1", errors="ignore")
                if box_type == "moov":
                    return True
                if box_type == "mdat":
                    return False
                if box_size == 1:
                    ext = f.read(8)
                    if len(ext) < 8:
                        break
                    box_size = int.from_bytes(ext, "big")
                elif box_size == 0:
                    break
                if box_size < 8:
                    break
                pos += box_size
    except OSError:
        return False
    return False


def measure_audio_loudness_db(media_path: Path) -> tuple[float | None, float | None]:
    """Runs ffmpeg `volumedetect` filter to measure real mean & max audio volume in dB."""
    cmd = [
        "ffmpeg",
        "-hide_banner",
        "-nostats",
        "-i",
        str(media_path),
        "-af",
        "volumedetect",
        "-f",
        "null",
        "-",
    ]
    proc = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    stderr = proc.stderr
    m_mean = MEAN_VOL_RE.search(stderr)
    m_max = MAX_VOL_RE.search(stderr)
    mean_db = float(m_mean.group(1)) if m_mean else None
    max_db = float(m_max.group(1)) if m_max else None
    return mean_db, max_db


def probe_media(media_path: Path, run_volumedetect: bool = True) -> MediaProbeResult:
    """Probes a local media file with ffprobe and optional audio loudness check."""
    if not media_path.exists():
        raise FileNotFoundError(f"Media file not found: {media_path}")

    cmd = [
        "ffprobe",
        "-v",
        "error",
        "-show_format",
        "-show_streams",
        "-of",
        "json",
        str(media_path),
    ]
    proc = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, check=True)
    data = json.loads(proc.stdout)

    streams = data.get("streams", [])
    v_stream = next((s for s in streams if s.get("codec_type") == "video"), None)
    a_stream = next((s for s in streams if s.get("codec_type") == "audio"), None)
    fmt = data.get("format", {})

    duration_sec = float(fmt.get("duration") or (v_stream or {}).get("duration") or 0.0)
    duration_ms = int(round(duration_sec * 1000))

    mean_db, max_db = (None, None)
    if run_volumedetect and a_stream is not None:
        mean_db, max_db = measure_audio_loudness_db(media_path)

    return MediaProbeResult(
        durationMs=duration_ms,
        width=int((v_stream or {}).get("width") or 0),
        height=int((v_stream or {}).get("height") or 0),
        videoCodec=str((v_stream or {}).get("codec_name") or ""),
        pixFmt=str((v_stream or {}).get("pix_fmt") or ""),
        audioCodec=str(a_stream.get("codec_name")) if a_stream else None,
        audioSampleRate=int(a_stream["sample_rate"]) if a_stream and a_stream.get("sample_rate") else None,
        hasAudio=a_stream is not None,
        bytesSize=media_path.stat().st_size,
        sha256=compute_sha256(media_path),
        meanVolumeDb=mean_db,
        maxVolumeDb=max_db,
        hasFaststartMoovFirst=check_mp4_moov_before_mdat(media_path),
    )


def encode_licensed_clip(
    input_source: str,
    rights: RightsRecord,
    start_ms: int,
    end_ms: int,
    output_mp4: Path,
    output_thumb: Path,
    max_height: int = 480,
    crf: int = 24,
    audio_bitrate: str = "96k",
    user_agent: str = "SceneLineContentFactory/1.0 (open-license educational pipeline)",
) -> MediaProbeResult:
    """
    Re-encodes a verified open-licensed segment with FFmpeg (H.264 yuv420p + AAC + faststart)
    and extracts a real frame thumbnail. Strictly blocks YouTube URLs and non-APPROVED rights.
    """
    assert_not_youtube_media_input(input_source)
    approved, reasons = verify_rights(rights)
    if not approved:
        raise RightsPolicyError(f"Rights gate rejected encoding for '{rights.sourceId}': {reasons}")
    if end_ms <= start_ms:
        raise ValueError(f"Invalid clip bounds: start_ms={start_ms}, end_ms={end_ms}")

    output_mp4.parent.mkdir(parents=True, exist_ok=True)
    output_thumb.parent.mkdir(parents=True, exist_ok=True)

    start_sec = f"{start_ms / 1000.0:.3f}"
    duration_sec = f"{(end_ms - start_ms) / 1000.0:.3f}"

    # No-upscaling filter safe for both landscape and portrait inputs (03 §3.7)
    scale_filter = f"scale='if(gte(iw,ih),-2,min({max_height},iw))':'if(gte(iw,ih),min({max_height},ih),-2)'"

    is_remote = input_source.startswith("http://") or input_source.startswith("https://")
    if input_source.startswith("http://"):
        raise RightsPolicyError("Cleartext HTTP input sources are forbidden; HTTPS required.")

    tmp_mp4 = output_mp4.with_suffix(".tmp.mp4")
    tmp_thumb = output_thumb.with_suffix(".tmp.jpg")

    cmd = ["ffmpeg", "-y", "-hide_banner", "-loglevel", "error"]
    if is_remote:
        cmd += [
            "-user_agent",
            user_agent,
            "-reconnect",
            "1",
            "-reconnect_streamed",
            "1",
            "-reconnect_delay_max",
            "2",
        ]

    cmd += [
        "-ss",
        start_sec,
        "-i",
        input_source,
        "-t",
        duration_sec,
        "-map",
        "0:v:0",
        "-map",
        "0:a:0",
        "-vf",
        scale_filter,
        "-c:v",
        "libx264",
        "-preset",
        "medium",
        "-crf",
        str(crf),
        "-pix_fmt",
        "yuv420p",
        "-c:a",
        "aac",
        "-b:a",
        audio_bitrate,
        "-ac",
        "2",
        "-movflags",
        "+faststart",
        str(tmp_mp4),
    ]

    last_exc: Exception | None = None
    attempts = 3 if is_remote else 1
    for attempt in range(attempts):
        try:
            subprocess.run(cmd, check=True)
            if not tmp_mp4.exists() or tmp_mp4.stat().st_size < 4096:
                raise RuntimeError(f"Encoded MP4 is empty or truncated: {tmp_mp4}")

            thumb_sec = f"{((end_ms - start_ms) * 0.35) / 1000.0:.3f}"
            thumb_cmd = [
                "ffmpeg",
                "-y",
                "-hide_banner",
                "-loglevel",
                "error",
                "-ss",
                thumb_sec,
                "-i",
                str(tmp_mp4),
                "-frames:v",
                "1",
                "-q:v",
                "4",
                str(tmp_thumb),
            ]
            subprocess.run(thumb_cmd, check=True)
            if not tmp_thumb.exists() or tmp_thumb.stat().st_size < 512:
                raise RuntimeError(f"Extracted thumbnail is empty: {tmp_thumb}")

            os.replace(tmp_mp4, output_mp4)
            os.replace(tmp_thumb, output_thumb)
            last_exc = None
            break
        except Exception as exc:
            last_exc = exc
            for leftover in (tmp_mp4, tmp_thumb):
                if leftover.exists():
                    leftover.unlink(missing_ok=True)
            if attempt + 1 < attempts:
                import time
                time.sleep(1.5 * (attempt + 1))

    if last_exc is not None:
        raise last_exc

    return probe_media(output_mp4, run_volumedetect=True)


def validate_clip_qa(
    clip: dict[str, Any],
    rights: RightsRecord,
    media_path: Path,
    thumb_path: Path,
    seen_clip_ids: set[str],
    seen_sha256s: set[str],
    seen_cue_signatures: set[str],
) -> QaReport:
    """
    Runs the full A5 QA gate on a single clip (03 §3.8, 04 §Kabul hedefleri, 07 §A5):
    - Rights approval check
    - Duplicate clipId / mediaSha256 / cue-text detection
    - Real ffprobe decode, codec (h264/yuv420p/aac), audio channel presence, faststart
    - Loudness check (rejects silent/dead-audio clips)
    - Cue bounds, non-empty EN/TR, zero negative duration
    """
    clip_id = str(clip.get("clipId") or "")
    checks: list[str] = []
    errors: list[str] = []
    warnings: list[str] = []
    metrics: dict[str, Any] = {}

    if not clip_id:
        errors.append("Missing clipId.")
    elif clip_id in seen_clip_ids:
        errors.append(f"Duplicate clipId detected: {clip_id}")
    else:
        seen_clip_ids.add(clip_id)
        checks.append("unique_clip_id")

    approved, rights_reasons = verify_rights(rights)
    if not approved:
        errors.extend([f"rights_gate: {r}" for r in rights_reasons])
    else:
        checks.append("rights_approved")

    if not media_path.exists():
        errors.append(f"Missing media file: {media_path}")
        return QaReport(clipId=clip_id, passed=False, qualityState="QUARANTINED", checks=checks, errors=errors)

    if not thumb_path.exists() or thumb_path.stat().st_size < 1024:
        errors.append(f"Missing or tiny thumbnail: {thumb_path}")
    else:
        checks.append("thumbnail_present")

    try:
        probe = probe_media(media_path, run_volumedetect=True)
    except Exception as exc:
        errors.append(f"ffprobe/decode failed: {exc}")
        return QaReport(clipId=clip_id, passed=False, qualityState="QUARANTINED", checks=checks, errors=errors)

    metrics.update(probe.to_dict())

    if probe.videoCodec != "h264":
        errors.append(f"Expected h264 video codec, got '{probe.videoCodec}'.")
    else:
        checks.append("codec_h264")

    if probe.pixFmt != "yuv420p":
        errors.append(f"Expected yuv420p pixel format, got '{probe.pixFmt}'.")
    else:
        checks.append("pix_fmt_yuv420p")

    if not probe.hasAudio or probe.audioCodec != "aac":
        errors.append(f"Audio channel required (AAC); got hasAudio={probe.hasAudio}, codec={probe.audioCodec}.")
    else:
        checks.append("audio_aac_present")

    if not probe.hasFaststartMoovFirst:
        warnings.append("MP4 moov atom is not before mdat (+faststart recommended).")
    else:
        checks.append("mp4_faststart")

    if probe.durationMs < 3_000 or probe.durationMs > 22_000:
        errors.append(f"Clip duration {probe.durationMs}ms outside learning window [3000, 22000].")
    else:
        checks.append("duration_window")

    # Silence / dead audio gate
    if probe.meanVolumeDb is None or probe.maxVolumeDb is None:
        errors.append("Audio loudness measurement unavailable.")
    elif probe.meanVolumeDb < -52.0 or probe.maxVolumeDb < -35.0:
        errors.append(
            f"Audio too quiet/silent (mean={probe.meanVolumeDb} dB, max={probe.maxVolumeDb} dB)."
        )
    else:
        checks.append("audio_loudness_ok")

    expected_sha = str(clip.get("mediaSha256") or "")
    if expected_sha and expected_sha != probe.sha256:
        errors.append(f"SHA-256 mismatch: manifest={expected_sha[:12]} vs actual={probe.sha256[:12]}.")
    else:
        checks.append("sha256_verified")

    if probe.sha256 in seen_sha256s:
        errors.append(f"Duplicate media binary SHA-256 detected: {probe.sha256[:16]}.")
    else:
        seen_sha256s.add(probe.sha256)
        checks.append("unique_media_hash")

    # Subtitle cues validation
    cues = clip.get("cues") or []
    if not cues:
        errors.append("Clip has zero cues.")
    else:
        cue_sig = "|".join(str(c.get("textEn", "")).strip().lower() for c in cues)
        if cue_sig in seen_cue_signatures:
            errors.append("Duplicate cue transcript content detected across clips.")
        else:
            seen_cue_signatures.add(cue_sig)

        prev_start = -1
        for cue in cues:
            cid = cue.get("cueId")
            s_ms = int(cue.get("startMs", -1))
            e_ms = int(cue.get("endMs", -1))
            text_en = str(cue.get("textEn", "")).strip()
            text_tr = str(cue.get("textTr", "")).strip()
            if s_ms < 0 or e_ms <= s_ms:
                errors.append(f"Invalid cue timing in '{cid}': {s_ms}->{e_ms}.")
            if e_ms > probe.durationMs + 500:
                errors.append(f"Cue '{cid}' endMs ({e_ms}) exceeds clip duration ({probe.durationMs}ms).")
            if s_ms < prev_start:
                errors.append(f"Cues not sorted by startMs at '{cid}'.")
            prev_start = s_ms
            if not text_en or not text_tr:
                errors.append(f"Missing EN or TR text in cue '{cid}'.")
        if not any("cue" in e.lower() for e in errors):
            checks.append("cues_valid")

    passed = len(errors) == 0
    return QaReport(
        clipId=clip_id,
        passed=passed,
        qualityState="PASS" if passed else "QUARANTINED",
        checks=checks,
        errors=errors,
        warnings=warnings,
        metrics=metrics,
    )
