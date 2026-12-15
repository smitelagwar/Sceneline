"""Domain models and policy constants for the SceneLine A5 Content Factory CLI."""

from __future__ import annotations

from dataclasses import asdict, dataclass, field
from typing import Any

SCHEMA_VERSION = 1

# Only openly redistributable, adaptation-permitted licenses pass the automatic gate.
# ND / NC / commercial / unverified sources are quarantined by default (03 §1).
ALLOWED_OPEN_LICENSES = frozenset({
    "CC0 1.0",
    "CC BY 3.0",
    "CC BY 4.0",
    "CC BY-SA 3.0",
    "CC BY-SA 4.0",
    "PUBLIC DOMAIN",
})

FORBIDDEN_LICENSE_MARKERS = (
    "NC",
    "ND",
    "ALL RIGHTS RESERVED",
    "COPYRIGHT",
    "UNVERIFIED",
    "PROPRIETARY",
)

YOUTUBE_HOSTS = frozenset({
    "youtube.com",
    "www.youtube.com",
    "m.youtube.com",
    "youtu.be",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
    "googlevideo.com",
})

# Basic profanity / horror screening tokens for default study packs (03 §2, §3.5)
DEFAULT_SCREENED_TERMS = frozenset({
    "fuck",
    "fucking",
    "shit",
    "bitch",
    "bitches",
    "asshole",
    "bastard",
    "dick",
    "cunt",
    "shagged",
    "piss",
})


class RightsPolicyError(ValueError):
    """Raised when an operation violates copyright, license, or platform policy."""


class QuarantineError(ValueError):
    """Raised when a clip fails QA and must remain quarantined."""


@dataclass
class RightsRecord:
    sourceId: str
    sourceTitle: str
    provider: str  # LICENSED_MEDIA | ONLINE_YOUTUBE
    license: str
    licenseUrl: str
    attribution: str
    sourceUrl: str
    evidenceUrl: str
    checkedAt: str
    state: str = "REVIEW_REQUIRED"  # DISCOVERED | REVIEW_REQUIRED | APPROVED | QUARANTINED | REVOKED
    sourceSha1: str = ""
    subtitleSourceUrl: str = ""
    subtitleRevision: str = ""
    subtitleSha256: str = ""
    subtitleLicense: str = ""
    posterLicense: str = ""
    canDownload: bool = False
    canAdapt: bool = False
    canDistribute: bool = False
    canTranslate: bool = False
    notes: str = ""

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class CueRecord:
    cueId: str
    ordinal: int
    startMs: int
    endMs: int
    textEn: str
    textTr: str
    speaker: str | None = None
    timingSource: str = "SRT"
    noteTr: str | None = None

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class MediaProbeResult:
    durationMs: int
    width: int
    height: int
    videoCodec: str
    pixFmt: str
    audioCodec: str | None
    audioSampleRate: int | None
    hasAudio: bool
    bytesSize: int
    sha256: str
    meanVolumeDb: float | None = None
    maxVolumeDb: float | None = None
    hasFaststartMoovFirst: bool = False

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class QaReport:
    clipId: str
    passed: bool
    qualityState: str  # PASS | QUARANTINED
    checks: list[str] = field(default_factory=list)
    errors: list[str] = field(default_factory=list)
    warnings: list[str] = field(default_factory=list)
    metrics: dict[str, Any] = field(default_factory=dict)

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)
