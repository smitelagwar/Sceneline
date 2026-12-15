#!/usr/bin/env python3
"""
Independent integrity validator comparing pinned smitelagwar/english JSON against
SceneLine's prepackaged Room SQLite lexicon database.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sqlite3
import sys
from pathlib import Path


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate SceneLine prepackaged lexicon DB parity.")
    parser.add_argument("--source-json", required=True)
    parser.add_argument("--db", required=True)
    parser.add_argument("--schema-json", required=True)
    parser.add_argument("--manifest", required=True)
    args = parser.parse_args()

    src_json = json.loads(Path(args.source_json).read_text(encoding="utf-8"))
    schema_json = json.loads(Path(args.schema_json).read_text(encoding="utf-8"))
    manifest = json.loads(Path(args.manifest).read_text(encoding="utf-8"))
    db_path = Path(args.db)

    src_items = src_json["items"]
    expected_entries = len(src_items)
    expected_unique_ids = len({it["id"] for it in src_items})
    expected_examples = sum(
        (1 if (it.get("ex") and it.get("ext")) else 0) + len(it.get("exs") or [])
        for it in src_items
    )
    expected_tracks = src_json["counts"]
    expected_identity_hash = schema_json["database"]["identityHash"]

    conn = sqlite3.connect(str(db_path))
    actual_entries = conn.execute("SELECT COUNT(*) FROM lexicon_entries").fetchone()[0]
    actual_unique_ids = conn.execute("SELECT COUNT(DISTINCT id) FROM lexicon_entries").fetchone()[0]
    actual_examples = conn.execute("SELECT COUNT(*) FROM lexicon_examples").fetchone()[0]
    actual_expressions = conn.execute("SELECT COUNT(*) FROM lexicon_expressions").fetchone()[0]
    actual_supplemental = conn.execute("SELECT COUNT(*) FROM lexicon_supplemental").fetchone()[0]
    actual_tracks = dict(conn.execute("SELECT track, COUNT(*) FROM lexicon_entries GROUP BY track").fetchall())
    actual_hash = conn.execute("SELECT identity_hash FROM room_master_table WHERE id = 42").fetchone()[0]
    empty_words = conn.execute("SELECT COUNT(*) FROM lexicon_entries WHERE trim(word) = '' OR trim(tr) = ''").fetchone()[0]
    empty_examples = conn.execute("SELECT COUNT(*) FROM lexicon_examples WHERE trim(en) = '' OR trim(tr) = ''").fetchone()[0]

    # Sample FTS4 verification (EN + Turkish diacritics + folded Turkish)
    fts_en = conn.execute(
        "SELECT COUNT(*) FROM lexicon_entries_fts WHERE lexicon_entries_fts MATCH 'project*'"
    ).fetchone()[0]
    fts_tr_folded = conn.execute(
        "SELECT COUNT(*) FROM lexicon_entries_fts WHERE lexicon_entries_fts MATCH 'ozgur*'"
    ).fetchone()[0]
    fts_tr_diacritic = conn.execute(
        "SELECT COUNT(*) FROM lexicon_entries_fts WHERE lexicon_entries_fts MATCH 'özgür*'"
    ).fetchone()[0]

    # Exact ID set comparison
    db_ids = {r[0] for r in conn.execute("SELECT id FROM lexicon_entries").fetchall()}
    src_ids = {it["id"] for it in src_items}
    missing_ids = src_ids - db_ids
    extra_ids = db_ids - src_ids
    conn.close()

    errors: list[str] = []
    if actual_entries != expected_entries:
        errors.append(f"Entry count mismatch: db={actual_entries} vs src={expected_entries}")
    if actual_unique_ids != expected_unique_ids:
        errors.append(f"Unique ID mismatch: db={actual_unique_ids} vs src={expected_unique_ids}")
    if actual_examples != expected_examples:
        errors.append(f"Example count mismatch: db={actual_examples} vs src={expected_examples}")
    if actual_tracks != expected_tracks:
        errors.append(f"Track counts mismatch: db={actual_tracks} vs src={expected_tracks}")
    if actual_hash != expected_identity_hash:
        errors.append(f"Room identity_hash mismatch: db={actual_hash} vs schema={expected_identity_hash}")
    if missing_ids or extra_ids:
        errors.append(f"ID set diff: missing={len(missing_ids)}, extra={len(extra_ids)}")
    if empty_words > 0 or empty_examples > 0:
        errors.append(f"Empty fields detected: words={empty_words}, examples={empty_examples}")
    if fts_en == 0 or fts_tr_folded == 0 or fts_tr_diacritic == 0:
        errors.append(f"FTS4 sanity check failed: en={fts_en}, tr_folded={fts_tr_folded}, tr_diacritic={fts_tr_diacritic}")
    if sha256_file(db_path) != manifest["dbSha256"]:
        errors.append("Manifest dbSha256 does not match generated DB file")

    if errors:
        print("VALIDATION FAILED:", file=sys.stderr)
        for e in errors:
            print("  -", e, file=sys.stderr)
        return 1

    print(
        f"VALIDATION PASSED: entries={actual_entries}/{expected_entries}, "
        f"unique_ids={actual_unique_ids}, examples={actual_examples}/{expected_examples}, "
        f"expressions={actual_expressions}, supplemental={actual_supplemental}, "
        f"tracks={actual_tracks}, fts(project*={fts_en}, ozgur*={fts_tr_folded}, özgür*={fts_tr_diacritic})"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
