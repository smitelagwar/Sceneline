"""Strict pre-publish copyright, license, platform policy, and revocation gate (03 §1, §3.2, §3.10)."""

from __future__ import annotations

from datetime import datetime, timezone
from urllib.parse import urlparse

from models import (
    ALLOWED_OPEN_LICENSES,
    FORBIDDEN_LICENSE_MARKERS,
    YOUTUBE_HOSTS,
    RightsPolicyError,
    RightsRecord,
)


def is_youtube_url(url: str | None) -> bool:
    """Returns True if the URL points to YouTube or googlevideo media hosts."""
    if not url:
        return False
    parsed = urlparse(url.strip())
    host = (parsed.hostname or "").lower()
    if host in YOUTUBE_HOSTS:
        return True
    return any(host.endswith("." + h) for h in YOUTUBE_HOSTS)


def assert_not_youtube_media_input(url_or_path: str) -> None:
    """Hard runtime barrier: FFmpeg/ingest must NEVER receive a YouTube URL (03 §3)."""
    if is_youtube_url(url_or_path):
        raise RightsPolicyError(
            f"POLICY BLOCK: YouTube URLs cannot be downloaded, ingested, or encoded ({url_or_path}). "
            "Use ONLINE_YOUTUBE official IFrame reference mode instead."
        )


def _normalize_license(raw: str) -> str:
    return " ".join(raw.strip().upper().split())


def verify_rights(record: RightsRecord) -> tuple[bool, list[str]]:
    """
    Evaluates a RightsRecord against SceneLine's strict pre-publish gate.
    Returns (approved, reasons). Mutates `record.state` to APPROVED, REVIEW_REQUIRED, or QUARANTINED.
    """
    reasons: list[str] = []

    if record.state == "REVOKED":
        reasons.append("Source rights have been explicitly REVOKED.")
        return False, reasons

    if record.provider == "ONLINE_YOUTUBE":
        # YouTube references never grant download/adapt/distribute permissions
        if record.canDownload or record.canAdapt or record.canDistribute:
            record.state = "QUARANTINED"
            reasons.append("ONLINE_YOUTUBE entries cannot set canDownload/canAdapt/canDistribute=true.")
            return False, reasons
        if not record.evidenceUrl or not record.checkedAt:
            record.state = "REVIEW_REQUIRED"
            reasons.append("ONLINE_YOUTUBE reference missing evidenceUrl or checkedAt.")
            return False, reasons
        record.state = "APPROVED"
        return True, reasons

    if record.provider != "LICENSED_MEDIA":
        record.state = "QUARANTINED"
        reasons.append(f"Unsupported provider type: {record.provider}")
        return False, reasons

    # Block YouTube URLs masquerading as LICENSED_MEDIA
    if is_youtube_url(record.sourceUrl) or is_youtube_url(record.evidenceUrl):
        record.state = "QUARANTINED"
        reasons.append("YouTube URLs cannot be approved as LICENSED_MEDIA download sources.")
        return False, reasons

    # Evidence URL and timestamp are mandatory (03 §3.2)
    if not record.evidenceUrl or not record.evidenceUrl.startswith("https://"):
        reasons.append("Missing valid HTTPS evidenceUrl proving license.")
    if not record.checkedAt:
        reasons.append("Missing checkedAt ISO-8601 verification timestamp.")
    else:
        try:
            datetime.fromisoformat(record.checkedAt.replace("Z", "+00:00"))
        except ValueError:
            reasons.append(f"Invalid checkedAt ISO-8601 timestamp: {record.checkedAt}")

    if not record.attribution or len(record.attribution.strip()) < 8:
        reasons.append("Missing meaningful attribution text.")

    norm_lic = _normalize_license(record.license)
    if any(marker in norm_lic for marker in FORBIDDEN_LICENSE_MARKERS):
        record.state = "QUARANTINED"
        reasons.append(f"License '{record.license}' contains forbidden restriction (NC/ND/Unverified).")
        return False, reasons

    if norm_lic not in ALLOWED_OPEN_LICENSES:
        record.state = "REVIEW_REQUIRED"
        reasons.append(f"License '{record.license}' is not in automatic open-license allowlist.")
        return False, reasons

    # Separate capability flags must all be explicitly true for clip cutting, translation & distribution
    if not (record.canDownload and record.canAdapt and record.canDistribute and record.canTranslate):
        reasons.append(
            "All capability flags (canDownload, canAdapt, canDistribute, canTranslate) must be true for LICENSED_MEDIA."
        )

    # Subtitle license check when subtitle URL is supplied
    if record.subtitleSourceUrl:
        sub_lic = _normalize_license(record.subtitleLicense or record.license)
        if sub_lic not in ALLOWED_OPEN_LICENSES:
            reasons.append(f"Subtitle license '{sub_lic}' is not approved.")

    if reasons:
        record.state = "QUARANTINED" if "forbidden" in " ".join(reasons).lower() else "REVIEW_REQUIRED"
        return False, reasons

    record.state = "APPROVED"
    return True, []


def apply_revocation(
    pack_manifest: dict,
    revoked_source_ids: set[str] | None = None,
    revoked_clip_ids: set[str] | None = None,
) -> dict:
    """
    Applies rights revocation to a pack manifest (03 §3.10):
    Marks affected clips/sources as REVOKED so clients invalidate local media/text
    while strictly preserving user learning progress.
    """
    rev_sources = set(pack_manifest.get("revokedSourceIds", [])) | (revoked_source_ids or set())
    rev_clips = set(pack_manifest.get("revokedClipIds", [])) | (revoked_clip_ids or set())

    updated = dict(pack_manifest)
    updated["revokedSourceIds"] = sorted(rev_sources)
    updated["revokedClipIds"] = sorted(rev_clips)
    updated["recheckedAt"] = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

    new_clips = []
    for clip in updated.get("clips", []):
        c = dict(clip)
        if c.get("sourceId") in rev_sources or c.get("clipId") in rev_clips:
            c["rightsState"] = "REVOKED"
            c["qualityState"] = "REVOKED"
        new_clips.append(c)
    updated["clips"] = new_clips
    return updated
