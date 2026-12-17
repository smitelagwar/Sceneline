#!/usr/bin/env python3
"""
Builds SceneLine's pre-packaged, indexed Room SQLite scene catalog database
(`app/src/main/assets/catalog/sceneline_catalog.v1.db`) directly from:
  1. Canonical catalog JSON (`app/src/main/assets/seed/youtube_references.v1.json`)
  2. Room exported schema JSON (`app/schemas/com.example.core.db.SceneCatalogDatabase/1.json`)

Designed to scale cleanly to 10,000–100,000+ scenes with:
- Exact Room schema DDL, indices, content-sync triggers, and `room_master_table` identity_hash
- SQLite FTS4 (`unicode61`) index for millisecond search across tens of thousands of scenes
- Turkish diacritic-folded searchText so both "yüzük" and "yuzuk" match instantly
- Strict videoId validation, A1 -> C2 CEFR rank verification, and open-license cue gating
"""

from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import re
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_SOURCE_JSON = ROOT / "app/src/main/assets/seed/youtube_references.v1.json"
DEFAULT_SCHEMA_JSON = ROOT / "app/schemas/com.example.core.db.SceneCatalogDatabase/1.json"
DEFAULT_OUT_DB = ROOT / "app/src/main/assets/catalog/sceneline_catalog.v11.db"
DEFAULT_OUT_MANIFEST = ROOT / "app/src/main/assets/catalog/catalog_manifest.v1.json"

CEFR_ORDER = {"A1": 0, "A2": 1, "B1": 2, "B2": 3, "C1": 4, "C2": 5}
VIDEO_ID_RE = re.compile(r"^[A-Za-z0-9_-]{11}$")

TR_FOLD_MAP = str.maketrans({
    "ç": "c", "Ç": "c",
    "ğ": "g", "Ğ": "g",
    "ı": "i", "İ": "i",
    "ö": "o", "Ö": "o",
    "ş": "s", "Ş": "s",
    "ü": "u", "Ü": "u",
})


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def fold_search_text(parts: list[str]) -> str:
    joined = " ".join(p.strip() for p in parts if p and p.strip())
    lowered = joined.lower()
    folded = lowered.translate(TR_FOLD_MAP)
    if folded == lowered:
        return lowered
    return f"{lowered} {folded}"


def execute_room_schema(conn: sqlite3.Connection, schema_json_path: Path) -> tuple[str, int]:
    schema = json.loads(schema_json_path.read_text(encoding="utf-8"))
    db_spec = schema["database"]
    identity_hash = db_spec["identityHash"]
    version = int(db_spec["version"])

    for entity in db_spec["entities"]:
        table_name = entity["tableName"]
        create_sql = entity["createSql"].replace("${TABLE_NAME}", table_name)
        conn.execute(create_sql)
        for idx in entity.get("indices", []):
            idx_sql = idx["createSql"].replace("${TABLE_NAME}", table_name)
            conn.execute(idx_sql)
        for trig in entity.get("contentSyncTriggers", []):
            conn.execute(trig)

    for stmt in db_spec.get("setupQueries", []):
        conn.execute(stmt)

    conn.execute(f"PRAGMA user_version = {version}")
    return identity_hash, version


def main() -> int:
    parser = argparse.ArgumentParser(description="Build SceneLine pre-packaged Room scene catalog DB.")
    parser.add_argument("--source-json", type=Path, default=DEFAULT_SOURCE_JSON)
    parser.add_argument("--schema-json", type=Path, default=DEFAULT_SCHEMA_JSON)
    parser.add_argument("--out-db", type=Path, default=DEFAULT_OUT_DB)
    parser.add_argument("--out-manifest", type=Path, default=DEFAULT_OUT_MANIFEST)
    args = parser.parse_args()

    if not args.source_json.exists():
        print(f"ERROR: Missing source JSON: {args.source_json}", file=sys.stderr)
        return 1
    if not args.schema_json.exists():
        print(f"ERROR: Missing Room schema JSON: {args.schema_json}", file=sys.stderr)
        return 1

    source_sha256 = sha256_file(args.source_json)
    payload = json.loads(args.source_json.read_text(encoding="utf-8"))
    clips = payload.get("clips", [])
    if not clips:
        print("ERROR: Source catalog contains zero clips.", file=sys.stderr)
        return 1

    args.out_db.parent.mkdir(parents=True, exist_ok=True)
    if args.out_db.exists():
        args.out_db.unlink()

    conn = sqlite3.connect(str(args.out_db))
    conn.execute("PRAGMA journal_mode = OFF")
    conn.execute("PRAGMA synchronous = OFF")
    conn.execute("PRAGMA foreign_keys = ON")

    identity_hash, room_version = execute_room_schema(conn, args.schema_json)

    scene_rows: list[tuple] = []
    vocab_rows: list[tuple] = []
    cue_rows: list[tuple] = []

    seen_ref_ids: set[str] = set()
    seen_cue_ids: set[str] = set()
    cefr_counts: dict[str, int] = {k: 0 for k in CEFR_ORDER}
    licensed_count = 0
    reference_only_count = 0
    distinct_videos: set[str] = set()
    prev_rank = 0

    for sort_order, clip in enumerate(clips):
        ref_id = str(clip["referenceId"]).strip()
        if not ref_id or ref_id in seen_ref_ids:
            print(f"ERROR: Duplicate or empty referenceId: {ref_id!r}", file=sys.stderr)
            return 1
        seen_ref_ids.add(ref_id)

        video_id = str(clip["videoId"]).strip()
        if not VIDEO_ID_RE.match(video_id):
            print(f"ERROR: Invalid 11-char videoId {video_id!r} on {ref_id}", file=sys.stderr)
            return 1
        distinct_videos.add(video_id)

        cefr = str(clip["cefrEstimate"]).strip().upper()
        if cefr not in CEFR_ORDER:
            print(f"ERROR: Unknown CEFR level {cefr!r} on {ref_id}", file=sys.stderr)
            return 1
        cefr_rank = CEFR_ORDER[cefr]
        if cefr_rank < prev_rank:
            print(f"ERROR: Non-monotonic CEFR order on {ref_id} ({cefr} after rank {prev_rank})", file=sys.stderr)
            return 1
        prev_rank = cefr_rank
        cefr_counts[cefr] += 1

        start_sec = max(0, int(clip["startSeconds"]))
        end_sec = max(start_sec + 1, int(clip["endSeconds"]))
        raw_watch_url = str(clip.get("watchUrl", "")).strip()
        if "/shorts/" in raw_watch_url:
            watch_url = f"https://www.youtube.com/shorts/{video_id}"
        else:
            watch_url = f"https://www.youtube.com/watch?v={video_id}&t={start_sec}s" if start_sec > 0 else f"https://www.youtube.com/watch?v={video_id}"

        raw_license_state = str(clip.get("transcriptLicenseState", "REFERENCE_ONLY_NO_TRANSCRIPT")).strip()
        license_label = clip.get("transcriptLicenseLabel")
        license_attr = clip.get("transcriptAttribution")
        license_url = clip.get("transcriptSourceUrl")
        raw_cues = clip.get("licensedCues") or []

        is_open_licensed = (
            raw_license_state == "VERIFIED_OPEN_LICENSE"
            and bool(license_label and str(license_label).strip())
            and bool(license_url and str(license_url).strip())
            and len(raw_cues) > 0
        )
        if not is_open_licensed:
            print(
                f"ERROR: Scene {ref_id} violates mandatory 100% EN+TR subtitle rule "
                f"(state={raw_license_state}, cues={len(raw_cues)})",
                file=sys.stderr,
            )
            return 1

        for cue in raw_cues:
            if not str(cue.get("textEn", "")).strip() or not str(cue.get("textTr", "")).strip():
                print(
                    f"ERROR: Scene {ref_id} has blank EN/TR cue ({cue.get('cueId')})",
                    file=sys.stderr,
                )
                return 1

        approved_cues: list[dict] = raw_cues
        licensed_count += 1
        effective_license_state = "VERIFIED_OPEN_LICENSE"

        raw_vocab = clip.get("focusVocab") or []
        vocab_terms: list[str] = []
        for idx, v in enumerate(raw_vocab):
            term = str(v["term"]).strip()
            vocab_terms.append(term)
            vocab_rows.append((
                ref_id,
                idx,
                term,
                str(v["contextSentenceEn"]).strip(),
                str(v["contextSentenceTr"]).strip(),
                str(v["cefrHint"]).strip(),
                str(v["noteTr"]).strip(),
            ))

        for idx, cue in enumerate(approved_cues):
            cue_id = str(cue["cueId"]).strip()
            if not cue_id or cue_id in seen_cue_ids:
                print(f"ERROR: Duplicate or empty cueId: {cue_id!r}", file=sys.stderr)
                return 1
            seen_cue_ids.add(cue_id)
            cue_rows.append((
                cue_id,
                ref_id,
                int(cue.get("ordinal", idx)),
                int(cue["startMs"]),
                int(cue["endMs"]),
                str(cue["textEn"]).strip(),
                str(cue["textTr"]).strip(),
                cue.get("speaker"),
                cue.get("noteTr"),
            ))

        title = str(clip["title"]).strip()
        subtitle_tr = str(clip["subtitleTr"]).strip()
        channel_name = str(clip["channelName"]).strip()
        topic = str(clip["topic"]).strip()
        listening_tips = clip.get("listeningTipsTr") or []
        search_text = fold_search_text([title, subtitle_tr, channel_name, topic, cefr, *vocab_terms])

        scene_rows.append((
            ref_id,
            sort_order,
            cefr_rank,
            cefr,
            video_id,
            title,
            subtitle_tr,
            channel_name,
            str(clip.get("channelUrl", "")).strip(),
            watch_url,
            str(clip.get("oEmbedVerifiedAt", "")).strip(),
            start_sec,
            end_sec,
            topic,
            str(clip.get("accent", "")).strip(),
            effective_license_state,
            license_label,
            license_attr,
            license_url,
            clip.get("linkedOfflineClipId"),
            str(clip.get("originalStudyGuideTr", "")).strip(),
            json.dumps(listening_tips, ensure_ascii=False),
            len(approved_cues),
            len(raw_vocab),
            1 if is_open_licensed else 0,
            search_text,
        ))

    built_at = datetime.datetime.now(datetime.timezone.utc).isoformat()
    meta_rows = [
        ("schema_version", str(payload.get("schemaVersion", 1))),
        ("catalog_version", str(payload.get("catalogVersion", "1.0.0"))),
        ("verified_at", str(payload.get("verifiedAt", ""))),
        ("built_at", built_at),
        ("source_json_sha256", source_sha256),
        ("room_version", str(room_version)),
        ("room_identity_hash", identity_hash),
        ("total_scenes", str(len(scene_rows))),
        ("licensed_scenes", str(licensed_count)),
        ("reference_only_scenes", str(reference_only_count)),
        ("distinct_videos", str(len(distinct_videos))),
        ("total_focus_vocab", str(len(vocab_rows))),
        ("total_licensed_cues", str(len(cue_rows))),
    ]

    with conn:
        conn.executemany(
            """
            INSERT INTO catalog_scenes (
                referenceId, sortOrder, cefrRank, cefrEstimate, videoId,
                title, subtitleTr, channelName, channelUrl, watchUrl, oEmbedVerifiedAt,
                startSeconds, endSeconds, topic, accent,
                transcriptLicenseState, transcriptLicenseLabel, transcriptAttribution, transcriptSourceUrl,
                linkedOfflineClipId, originalStudyGuideTr, listeningTipsJson,
                cueCount, focusVocabCount, hasLicensedTranscript, searchText
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            scene_rows,
        )
        conn.executemany(
            """
            INSERT INTO catalog_focus_vocab (
                referenceId, ordinal, term, contextSentenceEn, contextSentenceTr, cefrHint, noteTr
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            vocab_rows,
        )
        conn.executemany(
            """
            INSERT INTO catalog_licensed_cues (
                cueId, referenceId, ordinal, startMs, endMs, textEn, textTr, speaker, noteTr
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            cue_rows,
        )
        conn.executemany(
            "INSERT OR REPLACE INTO catalog_meta (key, value) VALUES (?, ?)",
            meta_rows,
        )
        # Synchronize and optimize FTS4 inverted index
        conn.execute("INSERT INTO catalog_scenes_fts(catalog_scenes_fts) VALUES('rebuild')")
        conn.execute("INSERT INTO catalog_scenes_fts(catalog_scenes_fts) VALUES('optimize')")

    integrity = conn.execute("PRAGMA integrity_check").fetchone()
    if not integrity or integrity[0] != "ok":
        print(f"ERROR: SQLite integrity_check failed: {integrity}", file=sys.stderr)
        return 1

    conn.execute("ANALYZE")
    conn.execute("VACUUM")
    conn.close()

    db_sha256 = sha256_file(args.out_db)
    db_bytes = args.out_db.stat().st_size

    manifest = {
        "schemaVersion": int(payload.get("schemaVersion", 1)),
        "catalogVersion": str(payload.get("catalogVersion", "1.0.0")),
        "verifiedAt": str(payload.get("verifiedAt", "")),
        "builtAt": built_at,
        "dbAssetPath": f"catalog/{args.out_db.name}",
        "dbSha256": db_sha256,
        "dbBytes": db_bytes,
        "sourceJsonSha256": source_sha256,
        "roomVersion": room_version,
        "roomIdentityHash": identity_hash,
        "totalScenes": len(scene_rows),
        "licensedScenes": licensed_count,
        "referenceOnlyScenes": reference_only_count,
        "distinctVideos": len(distinct_videos),
        "totalFocusVocab": len(vocab_rows),
        "totalLicensedCues": len(cue_rows),
        "cefrCounts": cefr_counts,
    }
    args.out_manifest.parent.mkdir(parents=True, exist_ok=True)
    args.out_manifest.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(
        f"CATALOG DB OK: scenes={len(scene_rows)} (licensed={licensed_count}, refOnly={reference_only_count}), "
        f"videos={len(distinct_videos)}, vocab={len(vocab_rows)}, cues={len(cue_rows)}, "
        f"db={db_bytes:,} B, sha256={db_sha256[:16]}..."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
