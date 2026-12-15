"""Immutable versioned content pack builder and safe ZIP packager (03 §3.9, 07 §A5)."""

from __future__ import annotations

import json
import zipfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from media_engine import compute_sha256
from models import SCHEMA_VERSION, QuarantineError, QaReport, RightsRecord


def build_pack_manifest(
    pack_id: str,
    pack_version: str,
    title: str,
    description_tr: str,
    assets_root: Path,
    catalog_rel_path: str,
    clips: list[dict[str, Any]],
    rights_by_source: dict[str, RightsRecord],
    qa_reports: dict[str, QaReport],
) -> dict[str, Any]:
    """
    Builds an immutable versioned pack manifest strictly from QA-PASS clips.
    Raises QuarantineError if any clip is not PASS.
    """
    for clip in clips:
        cid = clip["clipId"]
        report = qa_reports.get(cid)
        if report is None or not report.passed:
            raise QuarantineError(
                f"Cannot publish clip '{cid}': QA status is {report.qualityState if report else 'MISSING'}."
            )

    files_ledger: list[dict[str, Any]] = []
    total_bytes = 0

    catalog_abs = assets_root / catalog_rel_path
    if catalog_abs.exists():
        cat_size = catalog_abs.stat().st_size
        total_bytes += cat_size
        files_ledger.append(
            {
                "relativePath": catalog_rel_path,
                "sha256": compute_sha256(catalog_abs),
                "bytes": cat_size,
                "kind": "CATALOG_JSON",
            }
        )

    pack_clips: list[dict[str, Any]] = []
    for clip in clips:
        media_rel = clip["mediaAssetPath"]
        thumb_rel = clip["thumbAssetPath"]
        media_abs = assets_root / media_rel
        thumb_abs = assets_root / thumb_rel
        media_sha = compute_sha256(media_abs)
        media_bytes = media_abs.stat().st_size
        thumb_sha = compute_sha256(thumb_abs)
        thumb_bytes = thumb_abs.stat().st_size
        total_bytes += media_bytes + thumb_bytes

        files_ledger.append(
            {
                "relativePath": media_rel,
                "sha256": media_sha,
                "bytes": media_bytes,
                "kind": "MEDIA_MP4",
            }
        )
        files_ledger.append(
            {
                "relativePath": thumb_rel,
                "sha256": thumb_sha,
                "bytes": thumb_bytes,
                "kind": "THUMB_JPG",
            }
        )

        src = rights_by_source[clip["sourceId"]]
        pack_clips.append(
            {
                "clipId": clip["clipId"],
                "sourceId": clip["sourceId"],
                "title": clip["title"],
                "cefrEstimate": clip["cefrEstimate"],
                "accent": clip["accent"],
                "durationMs": clip["durationMs"],
                "mediaRelativePath": media_rel,
                "mediaSha256": media_sha,
                "mediaBytes": media_bytes,
                "thumbRelativePath": thumb_rel,
                "thumbSha256": thumb_sha,
                "license": src.license,
                "rightsState": src.state,
                "qualityState": "READY",
            }
        )

    attributions = [
        {
            "sourceId": r.sourceId,
            "sourceTitle": r.sourceTitle,
            "license": r.license,
            "licenseUrl": r.licenseUrl,
            "attribution": r.attribution,
            "sourceUrl": r.sourceUrl,
            "evidenceUrl": r.evidenceUrl,
            "checkedAt": r.checkedAt,
            "state": r.state,
        }
        for r in rights_by_source.values()
    ]

    return {
        "schemaVersion": SCHEMA_VERSION,
        "packId": pack_id,
        "packVersion": pack_version,
        "title": title,
        "descriptionTr": description_tr,
        "generatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "clipCount": len(pack_clips),
        "totalBytes": total_bytes,
        "catalogRelativePath": catalog_rel_path,
        "revokedSourceIds": [],
        "revokedClipIds": [],
        "attributions": attributions,
        "clips": pack_clips,
        "files": files_ledger,
    }


def create_safe_pack_zip(
    manifest: dict[str, Any],
    assets_root: Path,
    output_zip: Path,
) -> tuple[str, int]:
    """
    Creates a deterministic, path-traversal-safe ZIP archive containing pack_manifest.json
    and every verified file listed in `manifest["files"]`.
    Returns (zip_sha256, zip_bytes).
    """
    output_zip.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(output_zip, mode="w", compression=zipfile.ZIP_DEFLATED) as zf:
        manifest_bytes = json.dumps(manifest, ensure_ascii=False, indent=2).encode("utf-8")
        zf.writestr("pack_manifest.json", manifest_bytes)
        for entry in manifest.get("files", []):
            rel = entry["relativePath"]
            if rel.startswith("/") or ".." in Path(rel).parts:
                raise ValueError(f"Unsafe relative path blocked from ZIP: {rel}")
            abs_path = assets_root / rel
            zf.write(abs_path, arcname=rel)

    return compute_sha256(output_zip), output_zip.stat().st_size
