#!/usr/bin/env python3
"""
SceneLine A5 Multi-Source Content Factory CLI (`tools/content/cli.py`).

Implements the 10-stage pipeline from docs/plan/03_MEDYA_TELIF_ICERIK_HATTI.md & 04_ALTYAZI_SENKRON_CEVIRI.md:
  discover | verify-rights | ingest | transcribe | segment | translate | encode | validate | publish | recheck
Plus:
  build-pilot — Idempotent end-to-end build & QA of the verified 12-clip CC BY pilot pack.
"""

from __future__ import annotations

import argparse
import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

# Ensure sibling imports work regardless of working directory
SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from media_engine import compute_sha256, encode_licensed_clip, probe_media, validate_clip_qa
from models import RightsRecord
from packager import build_pack_manifest, create_safe_pack_zip
from rights_gate import apply_revocation, assert_not_youtube_media_input, verify_rights
from subtitle_tools import (
    apply_linear_drift_correction,
    parse_srt_or_vtt,
    propose_meaningful_segments,
    validate_translation_payload,
)


def _load_rights_dict(raw: dict[str, Any]) -> RightsRecord:
    return RightsRecord(
        sourceId=raw["sourceId"],
        sourceTitle=raw["sourceTitle"],
        provider=raw.get("provider", "LICENSED_MEDIA"),
        license=raw["license"],
        licenseUrl=raw.get("licenseUrl", ""),
        attribution=raw.get("attribution", ""),
        sourceUrl=raw.get("sourceUrl", ""),
        evidenceUrl=raw.get("evidenceUrl") or raw.get("sourceUrl", ""),
        checkedAt=raw.get("checkedAt", ""),
        state=raw.get("state", "REVIEW_REQUIRED"),
        sourceSha1=raw.get("sourceSha1", ""),
        subtitleSourceUrl=raw.get("subtitleSourceUrl", ""),
        subtitleRevision=raw.get("subtitleRevision", ""),
        subtitleSha256=raw.get("subtitleSha256", ""),
        subtitleLicense=raw.get("subtitleLicense", raw["license"]),
        posterLicense=raw.get("posterLicense", raw["license"]),
        canDownload=bool(raw.get("canDownload", False)),
        canAdapt=bool(raw.get("canAdapt", False)),
        canDistribute=bool(raw.get("canDistribute", False)),
        canTranslate=bool(raw.get("canTranslate", False)),
        notes=raw.get("notes", ""),
    )


def cmd_discover(args: argparse.Namespace) -> int:
    rec = RightsRecord(
        sourceId=args.source_id,
        sourceTitle=args.title,
        provider=args.provider,
        license=args.license,
        licenseUrl=args.license_url,
        attribution=args.attribution,
        sourceUrl=args.source_url,
        evidenceUrl=args.evidence_url or args.source_url,
        checkedAt=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        state="DISCOVERED",
    )
    out = Path(args.output)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(rec.to_dict(), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"[discover] Wrote candidate manifest: {out} (state={rec.state})")
    return 0


def cmd_verify_rights(args: argparse.Namespace) -> int:
    path = Path(args.manifest)
    data = json.loads(path.read_text(encoding="utf-8"))
    records = data if isinstance(data, list) else data.get("sources", [data])
    all_ok = True
    for raw in records:
        rec = _load_rights_dict(raw)
        ok, reasons = verify_rights(rec)
        print(f"[verify-rights] {rec.sourceId}: {rec.state}" + ("" if ok else f" -> {reasons}"))
        if not ok:
            all_ok = False
    return 0 if all_ok else 2


def cmd_ingest(args: argparse.Namespace) -> int:
    assert_not_youtube_media_input(args.input)
    probe = probe_media(Path(args.input), run_volumedetect=True)
    print(json.dumps(probe.to_dict(), ensure_ascii=False, indent=2))
    return 0


def cmd_transcribe(args: argparse.Namespace) -> int:
    srt_path = Path(args.subtitle)
    cues, warnings = parse_srt_or_vtt(srt_path.read_text(encoding="utf-8"))
    payload = {
        "source": str(srt_path),
        "timingSource": "VTT" if srt_path.suffix.lower() == ".vtt" else "SRT",
        "cueCount": len(cues),
        "warnings": warnings,
        "cues": [
            {"index": c.index, "startMs": c.startMs, "endMs": c.endMs, "text": c.text}
            for c in cues
        ],
    }
    if args.output:
        Path(args.output).write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    else:
        print(json.dumps(payload, ensure_ascii=False, indent=2))
    return 0


def cmd_segment(args: argparse.Namespace) -> int:
    cues, _ = parse_srt_or_vtt(Path(args.subtitle).read_text(encoding="utf-8"))
    segments = propose_meaningful_segments(cues)
    clean = [s for s in segments if not s.flags]
    print(f"[segment] Total proposed={len(segments)}, clean_unflagged={len(clean)}")
    for idx, seg in enumerate(segments[: args.limit], start=1):
        preview = " / ".join(c.text for c in seg.cues)[:80]
        print(f"  #{idx:02d} {seg.originalStartMs}-{seg.originalEndMs}ms ({seg.durationMs}ms, {seg.wordsPerMinute}wpm) flags={seg.flags} :: {preview}")
    return 0


def cmd_translate(args: argparse.Namespace) -> int:
    en_data = json.loads(Path(args.en_json).read_text(encoding="utf-8"))
    tr_data = json.loads(Path(args.tr_json).read_text(encoding="utf-8"))
    ok, errors = validate_translation_payload(en_data, tr_data)
    if ok:
        print(f"[translate] Schema validation PASSED ({len(en_data)} cues).")
        return 0
    print(f"[translate] Schema validation FAILED: {errors}", file=sys.stderr)
    return 2


def cmd_encode(args: argparse.Namespace) -> int:
    rights_raw = json.loads(Path(args.rights).read_text(encoding="utf-8"))
    rights = _load_rights_dict(rights_raw)
    probe = encode_licensed_clip(
        input_source=args.input,
        rights=rights,
        start_ms=args.start_ms,
        end_ms=args.end_ms,
        output_mp4=Path(args.output_mp4),
        output_thumb=Path(args.output_thumb),
        max_height=args.max_height,
        crf=args.crf,
    )
    print(json.dumps(probe.to_dict(), ensure_ascii=False, indent=2))
    return 0


def cmd_validate(args: argparse.Namespace) -> int:
    catalog_path = Path(args.catalog)
    assets_root = Path(args.assets_root)
    catalog = json.loads(catalog_path.read_text(encoding="utf-8"))

    sources_map: dict[str, RightsRecord] = {}
    if "sourcesById" in catalog:
        for sid, sraw in catalog["sourcesById"].items():
            sources_map[sid] = _load_rights_dict(sraw)
    if "rightsSummary" in catalog:
        rs = _load_rights_dict(catalog["rightsSummary"])
        sources_map.setdefault(rs.sourceId, rs)

    seen_ids: set[str] = set()
    seen_shas: set[str] = set()
    seen_sigs: set[str] = set()
    reports = []
    all_passed = True

    for clip in catalog.get("clips", []):
        sid = clip.get("sourceId", "")
        rights = sources_map.get(sid)
        if rights is None:
            print(f"[validate] FAIL {clip.get('clipId')}: missing rights record for sourceId '{sid}'")
            all_passed = False
            continue
        rep = validate_clip_qa(
            clip=clip,
            rights=rights,
            media_path=assets_root / clip["mediaAssetPath"],
            thumb_path=assets_root / clip["thumbAssetPath"],
            seen_clip_ids=seen_ids,
            seen_sha256s=seen_shas,
            seen_cue_signatures=seen_sigs,
        )
        reports.append(rep.to_dict())
        status = "PASS" if rep.passed else f"QUARANTINED ({rep.errors})"
        print(
            f"[validate] {rep.clipId}: {status} "
            f"(dur={rep.metrics.get('durationMs')}ms, vol={rep.metrics.get('meanVolumeDb')}dB, "
            f"bytes={rep.metrics.get('bytesSize')})"
        )
        if not rep.passed:
            all_passed = False

    if args.report_out:
        out_path = Path(args.report_out)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(
            json.dumps(
                {
                    "validatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                    "catalogPath": str(catalog_path),
                    "totalClips": len(reports),
                    "passedClips": sum(1 for r in reports if r["passed"]),
                    "quarantinedClips": sum(1 for r in reports if not r["passed"]),
                    "reports": reports,
                },
                ensure_ascii=False,
                indent=2,
            )
            + "\n",
            encoding="utf-8",
        )
    return 0 if all_passed else 2


def cmd_publish(args: argparse.Namespace) -> int:
    catalog_path = Path(args.catalog)
    assets_root = Path(args.assets_root)
    catalog = json.loads(catalog_path.read_text(encoding="utf-8"))

    sources_map: dict[str, RightsRecord] = {}
    if "sourcesById" in catalog:
        for sid, sraw in catalog["sourcesById"].items():
            sources_map[sid] = _load_rights_dict(sraw)
    if "rightsSummary" in catalog:
        rs = _load_rights_dict(catalog["rightsSummary"])
        sources_map.setdefault(rs.sourceId, rs)

    seen_ids: set[str] = set()
    seen_shas: set[str] = set()
    seen_sigs: set[str] = set()
    qa_reports = {}
    for clip in catalog.get("clips", []):
        rights = sources_map[clip["sourceId"]]
        qa_reports[clip["clipId"]] = validate_clip_qa(
            clip=clip,
            rights=rights,
            media_path=assets_root / clip["mediaAssetPath"],
            thumb_path=assets_root / clip["thumbAssetPath"],
            seen_clip_ids=seen_ids,
            seen_sha256s=seen_shas,
            seen_cue_signatures=seen_sigs,
        )

    catalog_rel = str(catalog_path.resolve().relative_to(assets_root.resolve())).replace("\\", "/")
    manifest = build_pack_manifest(
        pack_id=args.pack_id,
        pack_version=args.pack_version,
        title=args.title,
        description_tr=args.description_tr,
        assets_root=assets_root,
        catalog_rel_path=catalog_rel,
        clips=catalog["clips"],
        rights_by_source=sources_map,
        qa_reports=qa_reports,
    )

    out_manifest = Path(args.output_manifest)
    out_manifest.parent.mkdir(parents=True, exist_ok=True)
    out_manifest.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(
        f"[publish] Wrote {out_manifest} "
        f"(clips={manifest['clipCount']}, totalBytes={manifest['totalBytes']})"
    )

    if args.output_zip:
        zip_sha, zip_bytes = create_safe_pack_zip(manifest, assets_root, Path(args.output_zip))
        print(f"[publish] Wrote ZIP {args.output_zip} (bytes={zip_bytes}, sha256={zip_sha[:16]}...)")
    return 0


def cmd_recheck(args: argparse.Namespace) -> int:
    manifest_path = Path(args.manifest)
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    rev_sources = set(args.revoke_source or [])
    rev_clips = set(args.revoke_clip or [])
    updated = apply_revocation(manifest, revoked_source_ids=rev_sources, revoked_clip_ids=rev_clips)
    out_path = Path(args.output or args.manifest)
    out_path.write_text(json.dumps(updated, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    revoked_count = sum(1 for c in updated.get("clips", []) if c.get("rightsState") == "REVOKED")
    print(f"[recheck] Updated {out_path} (revokedClips={revoked_count})")
    return 0


def cmd_build_pilot(args: argparse.Namespace) -> int:
    """
    Idempotent checkpointed pilot builder: reads a curated verified recipe JSON, verifies all
    rights first, encodes any missing MP4/JPG clips via FFmpeg, runs full QA validation, writes
    `pilot_catalog.v1.json`, `pack_manifest.v1.json`, and QA report.
    """
    recipe_path = Path(args.recipe)
    assets_root = Path(args.assets_root)
    recipe = json.loads(recipe_path.read_text(encoding="utf-8"))

    sources_map: dict[str, RightsRecord] = {}
    for sid, sraw in recipe["sourcesById"].items():
        rec = _load_rights_dict(sraw)
        ok, reasons = verify_rights(rec)
        if not ok:
            print(f"[build-pilot] BLOCKED source '{sid}': {reasons}", file=sys.stderr)
            return 2
        sources_map[sid] = rec

    cache_dir = Path(args.cache_dir) if args.cache_dir else None
    cached_sources: dict[str, Path] = {}

    def _resolve_input_source(source_id: str, download_url: str, expected_sha1: str) -> str:
        if cache_dir is None or not download_url.startswith("https://"):
            return download_url
        if source_id in cached_sources and cached_sources[source_id].exists():
            return str(cached_sources[source_id])
        assert_not_youtube_media_input(download_url)
        cache_dir.mkdir(parents=True, exist_ok=True)
        suffix = Path(download_url.split("?")[0]).suffix or ".webm"
        target = cache_dir / f"{source_id}{suffix}"
        if not target.exists():
            import hashlib
            import urllib.request

            print(f"[build-pilot] INGEST DOWNLOAD {source_id} -> {target}...")
            req = urllib.request.Request(
                download_url,
                headers={"User-Agent": "SceneLineContentFactory/1.0 (https://github.com/smitelagwar/english)"},
            )
            tmp = target.with_suffix(suffix + ".part")
            h = hashlib.sha1()
            with urllib.request.urlopen(req, timeout=180) as resp, tmp.open("wb") as out_f:
                while True:
                    chunk = resp.read(262144)
                    if not chunk:
                        break
                    out_f.write(chunk)
                    h.update(chunk)
            actual_sha1 = h.hexdigest()
            if expected_sha1 and actual_sha1.lower() != expected_sha1.lower():
                tmp.unlink(missing_ok=True)
                raise RuntimeError(
                    f"Source SHA-1 mismatch for {source_id}: expected {expected_sha1}, got {actual_sha1}"
                )
            tmp.replace(target)
            print(f"[build-pilot] INGEST VERIFIED {source_id} (sha1={actual_sha1[:12]}...)")
        cached_sources[source_id] = target
        return str(target)

    built_clips: list[dict[str, Any]] = []
    for spec in recipe["clips"]:
        clip_id = spec["clipId"]
        sid = spec["sourceId"]
        rights = sources_map[sid]
        media_rel = spec["mediaAssetPath"]
        thumb_rel = spec["thumbAssetPath"]
        media_abs = assets_root / media_rel
        thumb_abs = assets_root / thumb_rel

        if media_abs.exists() and thumb_abs.exists() and not args.force_reencode:
            probe = probe_media(media_abs, run_volumedetect=True)
            print(f"[build-pilot] CHECKPOINT HIT {clip_id} ({probe.bytesSize}B, {probe.durationMs}ms)")
        else:
            local_input = _resolve_input_source(sid, spec["downloadUrl"], rights.sourceSha1)
            print(f"[build-pilot] ENCODING {clip_id} from {sid} [{spec['originalStartMs']}..{spec['originalEndMs']}ms]...")
            probe = encode_licensed_clip(
                input_source=local_input,
                rights=rights,
                start_ms=spec["originalStartMs"],
                end_ms=spec["originalEndMs"],
                output_mp4=media_abs,
                output_thumb=thumb_abs,
                max_height=int(spec.get("maxHeight", 480)),
                crf=int(spec.get("crf", 24)),
            )
            print(f"[build-pilot] ENCODED {clip_id} ({probe.bytesSize}B, {probe.durationMs}ms, mean={probe.meanVolumeDb}dB)")

        clip_entry = {
            "clipId": clip_id,
            "sourceId": sid,
            "title": spec["title"],
            "subtitleTr": spec["subtitleTr"],
            "topic": spec["topic"],
            "accent": spec["accent"],
            "cefrEstimate": spec["cefrEstimate"],
            "durationMs": probe.durationMs,
            "originalStartMs": spec["originalStartMs"],
            "originalEndMs": spec["originalEndMs"],
            "mediaAssetPath": media_rel,
            "mediaSha256": probe.sha256,
            "mediaBytes": probe.bytesSize,
            "thumbAssetPath": thumb_rel,
            "qualityState": "READY",
            "hasWordTiming": False,
            "focusExpression": spec["focusExpression"],
            "focusNoteTr": spec["focusNoteTr"],
            "cues": spec["cues"],
        }
        built_clips.append(clip_entry)

    # Full QA validation gate before writing final catalog & pack manifest
    seen_ids: set[str] = set()
    seen_shas: set[str] = set()
    seen_sigs: set[str] = set()
    qa_reports = {}
    all_passed = True
    for clip in built_clips:
        rep = validate_clip_qa(
            clip=clip,
            rights=sources_map[clip["sourceId"]],
            media_path=assets_root / clip["mediaAssetPath"],
            thumb_path=assets_root / clip["thumbAssetPath"],
            seen_clip_ids=seen_ids,
            seen_sha256s=seen_shas,
            seen_cue_signatures=seen_sigs,
        )
        qa_reports[clip["clipId"]] = rep
        if not rep.passed:
            print(f"[build-pilot] QA QUARANTINED {clip['clipId']}: {rep.errors}", file=sys.stderr)
            all_passed = False

    if not all_passed:
        return 2

    primary_source = sources_map[recipe["primarySourceId"]]
    catalog_out = assets_root / recipe["catalogRelativePath"]
    catalog_payload = {
        "schemaVersion": 1,
        "catalogVersion": recipe["catalogVersion"],
        "rightsSummary": primary_source.to_dict(),
        "sourcesById": {sid: rec.to_dict() for sid, rec in sources_map.items()},
        "clips": built_clips,
    }
    catalog_out.write_text(json.dumps(catalog_payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    manifest = build_pack_manifest(
        pack_id=recipe["packId"],
        pack_version=recipe["packVersion"],
        title=recipe["packTitle"],
        description_tr=recipe["packDescriptionTr"],
        assets_root=assets_root,
        catalog_rel_path=recipe["catalogRelativePath"],
        clips=built_clips,
        rights_by_source=sources_map,
        qa_reports=qa_reports,
    )
    manifest_out = assets_root / recipe["packManifestRelativePath"]
    manifest_out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    if args.report_out:
        rep_out = Path(args.report_out)
        rep_out.parent.mkdir(parents=True, exist_ok=True)
        rep_out.write_text(
            json.dumps(
                {
                    "generatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                    "packId": recipe["packId"],
                    "packVersion": recipe["packVersion"],
                    "clipCount": len(built_clips),
                    "totalBytes": manifest["totalBytes"],
                    "allPassed": True,
                    "reports": [r.to_dict() for r in qa_reports.values()],
                },
                ensure_ascii=False,
                indent=2,
            )
            + "\n",
            encoding="utf-8",
        )

    print(
        f"[build-pilot] SUCCESS: {len(built_clips)} verified clips published -> "
        f"{catalog_out} & {manifest_out} (total={manifest['totalBytes'] / 1_048_576:.2f} MB)"
    )
    return 0


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(prog="sceneline-content", description="SceneLine A5 Content Factory CLI")
    sub = p.add_subparsers(dest="command", required=True)

    d = sub.add_parser("discover", help="Create DISCOVERED source candidate manifest")
    d.add_argument("--source-id", required=True)
    d.add_argument("--title", required=True)
    d.add_argument("--provider", default="LICENSED_MEDIA")
    d.add_argument("--license", required=True)
    d.add_argument("--license-url", default="")
    d.add_argument("--attribution", default="")
    d.add_argument("--source-url", required=True)
    d.add_argument("--evidence-url", default="")
    d.add_argument("--output", required=True)
    d.set_defaults(func=cmd_discover)

    vr = sub.add_parser("verify-rights", help="Run pre-publish rights and license gate")
    vr.add_argument("--manifest", required=True)
    vr.set_defaults(func=cmd_verify_rights)

    ing = sub.add_parser("ingest", help="Probe local licensed media with ffprobe + SHA-256")
    ing.add_argument("--input", required=True)
    ing.set_defaults(func=cmd_ingest)

    tr = sub.add_parser("transcribe", help="Parse and sanitize licensed SRT/VTT subtitle")
    tr.add_argument("--subtitle", required=True)
    tr.add_argument("--output")
    tr.set_defaults(func=cmd_transcribe)

    sg = sub.add_parser("segment", help="Propose meaning-based 3.5-16s learning segments from SRT/VTT")
    sg.add_argument("--subtitle", required=True)
    sg.add_argument("--limit", type=int, default=25)
    sg.set_defaults(func=cmd_segment)

    tl = sub.add_parser("translate", help="Validate EN/TR translation JSON schema and spanEn integrity")
    tl.add_argument("--en-json", required=True)
    tl.add_argument("--tr-json", required=True)
    tl.set_defaults(func=cmd_translate)

    enc = sub.add_parser("encode", help="Re-encode verified licensed clip via FFmpeg")
    enc.add_argument("--input", required=True)
    enc.add_argument("--rights", required=True)
    enc.add_argument("--start-ms", type=int, required=True)
    enc.add_argument("--end-ms", type=int, required=True)
    enc.add_argument("--output-mp4", required=True)
    enc.add_argument("--output-thumb", required=True)
    enc.add_argument("--max-height", type=int, default=480)
    enc.add_argument("--crf", type=int, default=24)
    enc.set_defaults(func=cmd_encode)

    val = sub.add_parser("validate", help="Run full QA gate (codec, loudness, hash, dupes, cues, rights)")
    val.add_argument("--catalog", required=True)
    val.add_argument("--assets-root", required=True)
    val.add_argument("--report-out")
    val.set_defaults(func=cmd_validate)

    pub = sub.add_parser("publish", help="Publish immutable versioned pack manifest (and optional safe ZIP)")
    pub.add_argument("--catalog", required=True)
    pub.add_argument("--assets-root", required=True)
    pub.add_argument("--pack-id", required=True)
    pub.add_argument("--pack-version", required=True)
    pub.add_argument("--title", required=True)
    pub.add_argument("--description-tr", required=True)
    pub.add_argument("--output-manifest", required=True)
    pub.add_argument("--output-zip")
    pub.set_defaults(func=cmd_publish)

    rc = sub.add_parser("recheck", help="Recheck rights and apply source/clip revocations")
    rc.add_argument("--manifest", required=True)
    rc.add_argument("--revoke-source", action="append")
    rc.add_argument("--revoke-clip", action="append")
    rc.add_argument("--output")
    rc.set_defaults(func=cmd_recheck)

    bp = sub.add_parser("build-pilot", help="Idempotently build & QA the curated verified pilot pack")
    bp.add_argument("--recipe", required=True)
    bp.add_argument("--assets-root", required=True)
    bp.add_argument("--report-out")
    bp.add_argument("--cache-dir", help="Optional temp cache dir for polite single-fetch ingest & SHA-1 check")
    bp.add_argument("--force-reencode", action="store_true")
    bp.set_defaults(func=cmd_build_pilot)

    return p


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    return int(args.func(args))


if __name__ == "__main__":
    raise SystemExit(main())
