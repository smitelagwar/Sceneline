"""Unit & real FFmpeg fixture test suite for SceneLine A5 Content Factory CLI (`tools/content/`)."""

from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

CONTENT_DIR = Path(__file__).resolve().parent
REPO_ROOT = CONTENT_DIR.parent.parent
if str(CONTENT_DIR) not in sys.path:
    sys.path.insert(0, str(CONTENT_DIR))

import cli
from media_engine import compute_sha256, encode_licensed_clip, probe_media, validate_clip_qa
from models import QuarantineError, QaReport, RightsPolicyError, RightsRecord
from packager import build_pack_manifest, create_safe_pack_zip
from rights_gate import apply_revocation, assert_not_youtube_media_input, is_youtube_url, verify_rights
from subtitle_tools import (
    RawSubtitleCue,
    apply_linear_drift_correction,
    parse_srt_or_vtt,
    propose_meaningful_segments,
    validate_translation_payload,
)


def _approved_rights(source_id: str = "test_cc_by_movie", license_name: str = "CC BY 4.0") -> RightsRecord:
    return RightsRecord(
        sourceId=source_id,
        sourceTitle="Open Test Film",
        provider="LICENSED_MEDIA",
        license=license_name,
        licenseUrl="https://creativecommons.org/licenses/by/4.0/",
        attribution="Test Studio (CC BY 4.0)",
        sourceUrl="https://commons.wikimedia.org/wiki/File:Test.webm",
        evidenceUrl="https://commons.wikimedia.org/wiki/File:Test.webm",
        checkedAt="2026-12-11T00:00:00Z",
        state="APPROVED",
        canDownload=True,
        canAdapt=True,
        canDistribute=True,
        canTranslate=True,
    )


class RightsGateTests(unittest.TestCase):
    def test_approved_cc_by_passes(self) -> None:
        rec = _approved_rights()
        ok, reasons = verify_rights(rec)
        self.assertTrue(ok, reasons)
        self.assertEqual(rec.state, "APPROVED")

    def test_nc_nd_and_unverified_licenses_are_quarantined(self) -> None:
        for bad_lic in ("CC BY-NC 4.0", "CC BY-ND 4.0", "All Rights Reserved", "YouTube Standard"):
            rec = _approved_rights(license_name=bad_lic)
            ok, reasons = verify_rights(rec)
            self.assertFalse(ok)
            self.assertEqual(rec.state, "QUARANTINED")
            self.assertTrue(len(reasons) >= 1)

    def test_missing_evidence_or_attribution_blocks_publish(self) -> None:
        rec = _approved_rights()
        rec.evidenceUrl = ""
        rec.attribution = ""
        rec.canTranslate = False
        ok, reasons = verify_rights(rec)
        self.assertFalse(ok)
        self.assertEqual(rec.state, "REVIEW_REQUIRED")
        self.assertGreaterEqual(len(reasons), 3)

    def test_youtube_urls_strictly_blocked_from_media_pipeline(self) -> None:
        for url in (
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://m.youtube.com/shorts/abc123",
            "https://www.youtube-nocookie.com/embed/abc123",
        ):
            self.assertTrue(is_youtube_url(url))
            with self.assertRaises(RightsPolicyError):
                assert_not_youtube_media_input(url)

    def test_revocation_marks_source_and_clip_revoked(self) -> None:
        manifest = {
            "revokedSourceIds": [],
            "revokedClipIds": [],
            "attributions": [
                {"sourceId": "src_a", "state": "APPROVED"},
                {"sourceId": "src_b", "state": "APPROVED"},
            ],
            "clips": [
                {"clipId": "c1", "sourceId": "src_a", "rightsState": "APPROVED"},
                {"clipId": "c2", "sourceId": "src_b", "rightsState": "APPROVED"},
                {"clipId": "c3", "sourceId": "src_b", "rightsState": "APPROVED"},
            ],
        }
        updated = apply_revocation(manifest, revoked_source_ids={"src_a"}, revoked_clip_ids={"c3"})
        self.assertIn("src_a", updated["revokedSourceIds"])
        self.assertIn("c3", updated["revokedClipIds"])
        states = {c["clipId"]: c["rightsState"] for c in updated["clips"]}
        self.assertEqual(states, {"c1": "REVOKED", "c2": "APPROVED", "c3": "REVOKED"})


class SubtitleAndTranslationTests(unittest.TestCase):
    def test_parse_srt_and_vtt_sanitization_and_edge_cases(self) -> None:
        raw_vtt = (
            "\ufeffWEBVTT\r\n\r\n"
            "NOTE internal comment ignored\r\n\r\n"
            "STYLE\r\n::cue { color: yellow; }\r\n\r\n"
            "00:01.000 --> 00:03.200\r\n"
            "<i>Hello</i> <script>alert(1)</script>{\\an8}world!\r\n\r\n"
            "00:05.000 --> 00:04.000\r\n"
            "Invalid negative duration\r\n\r\n"
            "00:02.800 --> 00:05.500\r\n"
            "Overlapping &amp; clean text.\r\n"
        )
        cues, warnings = parse_srt_or_vtt(raw_vtt)
        self.assertEqual(len(cues), 2)
        self.assertEqual(cues[0].text, "Hello world!")
        self.assertEqual(cues[1].text, "Overlapping & clean text.")
        self.assertTrue(any("negative" in w.lower() or "non-positive" in w.lower() for w in warnings))
        self.assertTrue(any("overlap" in w.lower() for w in warnings))

    def test_meaningful_segmentation_and_profanity_screening(self) -> None:
        cues = [
            RawSubtitleCue(1, 1000, 3200, "We really need to protect this forest."),
            RawSubtitleCue(2, 3400, 6200, "Every single tree matters here."),
            RawSubtitleCue(3, 12000, 14500, "Wait what the fuck is happening right now?"),
        ]
        segs = propose_meaningful_segments(cues)
        self.assertEqual(len(segs), 2)
        self.assertEqual(segs[0].flags, [])
        self.assertIn("PROFANITY_SCREENED", segs[1].flags)

    def test_piecewise_linear_drift_correction_monotonic(self) -> None:
        cues = [
            RawSubtitleCue(1, 1000, 2000, "First."),
            RawSubtitleCue(2, 5000, 6000, "Second."),
        ]
        # Shift +200ms at t=1000 and +400ms at t=5000 -> a = 1.05, b = 150
        corrected = apply_linear_drift_correction(cues, anchors=[(1000, 1200), (5000, 5400)])
        self.assertEqual(corrected[0].startMs, 1200)
        self.assertEqual(corrected[1].startMs, 5400)
        self.assertLess(corrected[0].endMs, corrected[1].startMs)

        with self.assertRaises(ValueError):
            apply_linear_drift_correction(cues, anchors=[(5000, 5000), (1000, 6000)])

    def test_translation_payload_validation_and_span_en_check(self) -> None:
        en_cues = [{"cueId": "c1", "textEn": "We mustn't dilly-dally today."}]
        valid_tr = [
            {
                "id": "c1",
                "tr": "Bugün oyalanmamalıyız.",
                "notes": [{"spanEn": "dilly-dally", "noteTr": "oyalanmak"}],
            }
        ]
        ok, errs = validate_translation_payload(en_cues, valid_tr)
        self.assertTrue(ok, errs)

        bad_span = [
            {
                "id": "c1",
                "tr": "Bugün oyalanmamalıyız.",
                "notes": [{"spanEn": "not-in-sentence", "noteTr": "hatalı"}],
            }
        ]
        ok2, errs2 = validate_translation_payload(en_cues, bad_span)
        self.assertFalse(ok2)
        self.assertTrue(any("spanEn" in e for e in errs2))


class RealFfmpegMediaAndPackTests(unittest.TestCase):
    def _make_synthetic_source(self, out_path: Path, silent: bool = False) -> None:
        audio_input = "anullsrc=r=48000:cl=stereo" if silent else "sine=frequency=440:sample_rate=48000"
        subprocess.run(
            [
                "ffmpeg",
                "-y",
                "-hide_banner",
                "-loglevel",
                "error",
                "-f",
                "lavfi",
                "-i",
                "testsrc2=size=640x360:rate=24",
                "-f",
                "lavfi",
                "-i",
                audio_input,
                "-t",
                "5",
                "-c:v",
                "libx264",
                "-pix_fmt",
                "yuv420p",
                "-c:a",
                "aac",
                str(out_path),
            ],
            check=True,
        )

    def test_encode_qa_gate_quarantine_and_safe_zip_packaging(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            src_good = root / "src_good.mp4"
            src_silent = root / "src_silent.mp4"
            self._make_synthetic_source(src_good, silent=False)
            self._make_synthetic_source(src_silent, silent=True)

            rights = _approved_rights()

            # Block YouTube URL and cleartext HTTP at encode boundary
            with self.assertRaises(RightsPolicyError):
                encode_licensed_clip(
                    "https://www.youtube.com/watch?v=abc12345678",
                    rights,
                    0,
                    4000,
                    root / "blocked.mp4",
                    root / "blocked.jpg",
                )
            with self.assertRaises(RightsPolicyError):
                encode_licensed_clip(
                    "http://example.com/insecure.mp4",
                    rights,
                    0,
                    4000,
                    root / "blocked_http.mp4",
                    root / "blocked_http.jpg",
                )

            good_mp4 = root / "media" / "good.mp4"
            good_jpg = root / "thumbs" / "good.jpg"
            probe = encode_licensed_clip(str(src_good), rights, 500, 4500, good_mp4, good_jpg, max_height=480)
            self.assertEqual(probe.videoCodec, "h264")
            self.assertEqual(probe.pixFmt, "yuv420p")
            self.assertEqual(probe.audioCodec, "aac")
            self.assertTrue(probe.hasFaststartMoovFirst)
            self.assertIsNotNone(probe.meanVolumeDb)
            self.assertGreater(probe.meanVolumeDb, -30.0)

            clip_dict = {
                "clipId": "fixture_good_01",
                "sourceId": rights.sourceId,
                "title": "Good Clip",
                "cefrEstimate": "A2",
                "accent": "EN-US",
                "durationMs": probe.durationMs,
                "mediaAssetPath": "media/good.mp4",
                "mediaSha256": probe.sha256,
                "thumbAssetPath": "thumbs/good.jpg",
                "cues": [
                    {"cueId": "c1", "startMs": 200, "endMs": 3200, "textEn": "Hello there.", "textTr": "Merhaba."}
                ],
            }

            seen_ids: set[str] = set()
            seen_shas: set[str] = set()
            seen_sigs: set[str] = set()
            rep_good = validate_clip_qa(clip_dict, rights, good_mp4, good_jpg, seen_ids, seen_shas, seen_sigs)
            self.assertTrue(rep_good.passed, rep_good.errors)
            self.assertEqual(rep_good.qualityState, "PASS")

            # Duplicate detection quarantines second identical clip
            rep_dup = validate_clip_qa(clip_dict, rights, good_mp4, good_jpg, seen_ids, seen_shas, seen_sigs)
            self.assertFalse(rep_dup.passed)
            self.assertEqual(rep_dup.qualityState, "QUARANTINED")

            # Silent clip must be quarantined by dead-audio check
            silent_mp4 = root / "media" / "silent.mp4"
            silent_jpg = root / "thumbs" / "silent.jpg"
            probe_s = encode_licensed_clip(str(src_silent), rights, 0, 4000, silent_mp4, silent_jpg)
            clip_silent = dict(clip_dict)
            clip_silent["clipId"] = "fixture_silent_02"
            clip_silent["mediaSha256"] = probe_s.sha256
            clip_silent["cues"] = [
                {"cueId": "c2", "startMs": 200, "endMs": 3000, "textEn": "Quiet line.", "textTr": "Sessiz satır."}
            ]
            rep_silent = validate_clip_qa(clip_silent, rights, silent_mp4, silent_jpg, seen_ids, seen_shas, seen_sigs)
            self.assertFalse(rep_silent.passed)
            self.assertTrue(any("quiet/silent" in e for e in rep_silent.errors))

            # Publishing a quarantined clip MUST raise QuarantineError
            with self.assertRaises(QuarantineError):
                build_pack_manifest(
                    pack_id="bad_pack",
                    pack_version="1.0.0",
                    title="Bad",
                    description_tr="Bad",
                    assets_root=root,
                    catalog_rel_path="catalog.json",
                    clips=[clip_silent],
                    rights_by_source={rights.sourceId: rights},
                    qa_reports={clip_silent["clipId"]: rep_silent},
                )

            # Valid pack manifest + safe ZIP creation + path-traversal guard
            manifest = build_pack_manifest(
                pack_id="good_pack",
                pack_version="1.0.0",
                title="Good Pack",
                description_tr="Test paketi",
                assets_root=root,
                catalog_rel_path="catalog.json",
                clips=[clip_dict],
                rights_by_source={rights.sourceId: rights},
                qa_reports={clip_dict["clipId"]: rep_good},
            )
            zip_out = root / "good_pack.zip"
            zip_sha, zip_bytes = create_safe_pack_zip(manifest, root, zip_out)
            self.assertEqual(zip_sha, compute_sha256(zip_out))
            self.assertGreater(zip_bytes, 1000)
            with zipfile.ZipFile(zip_out, "r") as zf:
                names = set(zf.namelist())
                self.assertIn("pack_manifest.json", names)
                self.assertIn("media/good.mp4", names)

            # Path traversal entry in manifest must be blocked
            bad_manifest = dict(manifest)
            bad_manifest["files"] = [{"relativePath": "../escape.mp4", "sha256": "00", "bytes": 1, "kind": "MEDIA_MP4"}]
            with self.assertRaises(ValueError):
                create_safe_pack_zip(bad_manifest, root, root / "evil.zip")

    def test_real_bundled_12_clip_pilot_catalog_passes_cli_validate(self) -> None:
        catalog_path = REPO_ROOT / "app/src/main/assets/seed/pilot_catalog.v1.json"
        assets_root = REPO_ROOT / "app/src/main/assets"
        self.assertTrue(catalog_path.exists())
        data = json.loads(catalog_path.read_text(encoding="utf-8"))
        self.assertEqual(len(data["clips"]), 12)
        self.assertIn("blender_sprite_fright_2021", data["sourcesById"])
        self.assertIn("blender_tears_of_steel_2012", data["sourcesById"])

        rc = cli.main(["validate", "--catalog", str(catalog_path), "--assets-root", str(assets_root)])
        self.assertEqual(rc, 0)


if __name__ == "__main__":
    unittest.main()
