#!/usr/bin/env python3
"""
Lossless reproducible importer for SceneLine's offline Room lexicon database.
Reads pinned assets from https://github.com/smitelagwar/english (owner-permitted,
read-only) and Room's exported schema JSON to emit a schema-exact prepackaged SQLite DB.
"""

from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import os
import re
import sqlite3
import sys
import unicodedata
from pathlib import Path

SOURCE_REPO = "https://github.com/smitelagwar/english"
DEFAULT_COMMIT = "3c5c4c5483415b7ab65bc22c477b20b42cbf2b94"

TR_LOWER_MAP = str.maketrans({"İ": "i", "I": "ı", "Ş": "ş", "Ğ": "ğ", "Ü": "ü", "Ö": "ö", "Ç": "ç"})
TR_FOLD_MAP = str.maketrans({
    "ç": "c", "ğ": "g", "ı": "i", "ö": "o", "ş": "s", "ü": "u",
    "â": "a", "î": "i", "û": "u",
})
APOSTROPHE_RE = re.compile(r"[\u2018\u2019\u02BC`]")
WHITESPACE_RE = re.compile(r"\s+")


def normalize_en(raw: str) -> str:
    s = unicodedata.normalize("NFC", raw or "")
    s = APOSTROPHE_RE.sub("'", s)
    s = WHITESPACE_RE.sub(" ", s).strip().lower()
    return s


def clean_headword(raw: str) -> str:
    s = normalize_en(raw)
    # Remove parenthetical disambiguators like "record (noun)" or "get (sth) across"
    s = re.sub(r"\([^)]*\)", " ", s)
    s = re.sub(r"\bsb/sth\b|\bsth/sb\b|\bsb\b|\bsth\b|\bsomeone\b|\bsomething\b", " ", s)
    # Take primary form before slash if present (e.g. "colour / color" -> "colour")
    if "/" in s:
        s = s.split("/", 1)[0]
    s = WHITESPACE_RE.sub(" ", s).strip(" -.,;:!?")
    return s


def expand_headword_variants(raw: str) -> list[str]:
    """Expand slash/optional variants like 'wake (sb) up' or 'put up with'."""
    s = normalize_en(raw)
    s = re.sub(r"\([^)]*\)", " ", s)
    s = re.sub(r"\bsb/sth\b|\bsth/sb\b|\bsb\b|\bsth\b|\bsomeone\b|\bsomething\b", " ", s)
    parts = [WHITESPACE_RE.sub(" ", p).strip(" -.,;:!?") for p in s.split("/")]
    out: list[str] = []
    for p in parts:
        if p and p not in out:
            out.append(p)
    return out


def normalize_tr(raw: str) -> str:
    s = unicodedata.normalize("NFC", raw or "")
    s = s.translate(TR_LOWER_MAP).lower()
    s = WHITESPACE_RE.sub(" ", s).strip()
    return s


def fold_tr(raw: str) -> str:
    return normalize_tr(raw).translate(TR_FOLD_MAP)


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def parse_ts_object_map(ts_text: str, const_name: str) -> list[tuple[str, str, str | None, str | None]]:
    """
    Parse TypeScript Record<string, { tr, pos?, track? }> or Record<string, Array<{ tr, pos, track? }>>
    from owner-authored TS files without needing a Node runtime.
    Returns list of (word_norm, tr, pos, track).
    """
    start_m = re.search(rf"const\s+{re.escape(const_name)}\b[^=]*=\s*\{{", ts_text)
    if not start_m:
        return []
    start = start_m.end() - 1
    depth = 0
    in_str: str | None = None
    esc = False
    end = len(ts_text)
    for i in range(start, len(ts_text)):
        ch = ts_text[i]
        if in_str:
            if esc:
                esc = False
            elif ch == "\\":
                esc = True
            elif ch == in_str:
                in_str = None
        else:
            if ch in ("'", '"', "`"):
                in_str = ch
            elif ch == "{":
                depth += 1
            elif ch == "}":
                depth -= 1
                if depth == 0:
                    end = i + 1
                    break
    block = ts_text[start:end]
    results: list[tuple[str, str, str | None, str | None]] = []

    # Match entries like:  key: { tr: "...", pos: "..." }  or  "key": [{ tr: "...", pos: "...", track: "..." }]
    entry_re = re.compile(
        r"""(?:^|\n)\s*(?:"([^"]+)"|'([^']+)'|([a-zA-Z0-9_'-]+))\s*:\s*(\[\s*\{.*?\}\s*\]|\{[^}]*\})""",
        re.S,
    )
    for m in entry_re.finditer(block):
        key = m.group(1) or m.group(2) or m.group(3)
        body = m.group(4)
        obj_matches = re.findall(r"\{[^{}]*\}", body)
        for obj in obj_matches:
            tr_m = re.search(r'tr\s*:\s*"((?:\\.|[^"\\])*)"', obj)
            if not tr_m:
                continue
            tr_val = bytes(tr_m.group(1), "utf-8").decode("unicode_escape") if "\\u" in tr_m.group(1) else tr_m.group(1).replace('\\"', '"')
            pos_m = re.search(r'pos\s*:\s*"((?:\\.|[^"\\])*)"', obj)
            track_m = re.search(r'track\s*:\s*"((?:\\.|[^"\\])*)"', obj)
            results.append((
                normalize_en(key),
                tr_val,
                pos_m.group(1) if pos_m else None,
                track_m.group(1) if track_m else None,
            ))
    return results


def parse_phrase_expressions_ts(ts_text: str) -> list[dict]:
    """Parse PhraseExpressionEntry objects from phrase-expressions*.ts."""
    entries: list[dict] = []
    # Match each object literal containing phrase: "..." and tr: "..."
    obj_re = re.compile(r"\{[^{}]*?\bphrase\s*:\s*\"(?:\\.|[^\"\\])*\"[^{}]*?\}", re.S)
    for m in obj_re.finditer(ts_text):
        obj = m.group(0)

        def str_field(name: str) -> str | None:
            fm = re.search(rf'\b{name}\s*:\s*"((?:\\.|[^"\\])*)"', obj)
            if not fm:
                return None
            return fm.group(1).replace('\\"', '"').replace("\\'", "'")

        def bool_field(name: str) -> bool:
            fm = re.search(rf"\b{name}\s*:\s*(true|false)\b", obj)
            return fm.group(1) == "true" if fm else False

        phrase = str_field("phrase")
        tr = str_field("tr")
        category = str_field("category") or "idiom"
        if not phrase or not tr:
            continue
        entries.append({
            "phrase": phrase,
            "tr": tr,
            "category": category,
            "verbInflect": bool_field("verbInflect"),
            "nounPlural": bool_field("nounPlural"),
            "separable": bool_field("separable"),
            "participleTr": str_field("participleTr"),
            "note": str_field("note"),
            "guardMode": str_field("guardMode"),
        })
    return entries


def is_separable_from_tip(tip: str | None) -> bool:
    if not tip:
        return False
    t = normalize_tr(tip)
    if "ayrılmaz" in t or "ayrilmaz" in t or "ayrılamaz" in t:
        return False
    return "ayrılabilir" in t or "ayrilabilir" in t or "ayrılır" in t or "ayrilir" in t


def category_for_track(track: str) -> str:
    if track == "PV":
        return "phrasal_verb"
    if track == "GK":
        return "idiom"
    if track == "ED":
        return "collocation"
    return "compound"


def execute_room_schema(conn: sqlite3.Connection, schema_json_path: Path) -> str:
    schema = json.loads(schema_json_path.read_text(encoding="utf-8"))
    db_spec = schema["database"]
    identity_hash = db_spec["identityHash"]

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

    conn.execute(f"PRAGMA user_version = {int(db_spec['version'])}")
    return identity_hash


def main() -> int:
    parser = argparse.ArgumentParser(description="Build SceneLine prepackaged Room lexicon database.")
    parser.add_argument("--source-dir", required=True, help="Directory holding fetched smitelagwar/english files")
    parser.add_argument("--schema-json", required=True, help="Room exported LexiconDatabase/1.json path")
    parser.add_argument("--out-db", required=True, help="Output SQLite DB path")
    parser.add_argument("--out-manifest", required=True, help="Output manifest JSON path")
    parser.add_argument("--commit", default=DEFAULT_COMMIT, help="Pinned upstream git commit")
    args = parser.parse_args()

    src_dir = Path(args.source_dir)
    lexicon_json_path = src_dir / "public/data/ingilizce-lexicon.v1.json"
    schema_json_path = Path(args.schema_json)
    out_db_path = Path(args.out_db)
    out_manifest_path = Path(args.out_manifest)

    if not lexicon_json_path.exists():
        print(f"ERROR: Missing lexicon JSON at {lexicon_json_path}", file=sys.stderr)
        return 1
    if not schema_json_path.exists():
        print(f"ERROR: Missing Room schema JSON at {schema_json_path}", file=sys.stderr)
        return 1

    source_sha256 = sha256_file(lexicon_json_path)
    bundle = json.loads(lexicon_json_path.read_text(encoding="utf-8"))
    if bundle.get("v") != 1:
        print(f"ERROR: Unsupported lexicon bundle schema version: {bundle.get('v')}", file=sys.stderr)
        return 1

    items = bundle["items"]
    seen_ids: set[str] = set()
    for it in items:
        item_id = it["id"]
        if item_id in seen_ids:
            print(f"ERROR: Duplicate upstream ID detected: {item_id}", file=sys.stderr)
            return 1
        seen_ids.add(item_id)

    out_db_path.parent.mkdir(parents=True, exist_ok=True)
    if out_db_path.exists():
        out_db_path.unlink()

    conn = sqlite3.connect(str(out_db_path))
    conn.execute("PRAGMA journal_mode = DELETE")
    conn.execute("PRAGMA synchronous = NORMAL")
    conn.execute("PRAGMA foreign_keys = ON")

    identity_hash = execute_room_schema(conn, schema_json_path)

    # 1. Insert all 9,452 lexicon entries and 32,768 examples losslessly
    entry_rows: list[tuple] = []
    example_rows: list[tuple] = []
    expr_rows: list[tuple] = []
    seen_expr_keys: set[tuple[str, str]] = set()
    track_counts: dict[str, int] = {}

    for it in items:
        item_id = it["id"]
        track = it["t"]
        track_counts[track] = track_counts.get(track, 0) + 1
        word_raw = it["w"]
        word_norm = normalize_en(word_raw)
        word_clean = clean_headword(word_raw)
        tr_raw = it["tr"]
        tr_norm = normalize_tr(tr_raw)
        tr_folded = fold_tr(tr_raw)
        ex_en = it.get("ex") or ""
        ex_tr = it.get("ext") or ""

        entry_rows.append((
            item_id,
            track,
            it["c"],
            word_raw,
            word_norm,
            word_clean,
            tr_raw,
            tr_norm,
            tr_folded,
            it.get("p"),
            it["s"],
            ex_en,
            ex_tr,
            it.get("tip"),
            it.get("pt"),
            it.get("tg"),
            int(bundle["v"]),
        ))

        ordinal = 0
        if ex_en and ex_tr:
            example_rows.append((
                item_id, ordinal, "primary", ex_en, ex_tr, None, None, None, None
            ))
            ordinal += 1

        for extra in it.get("exs") or []:
            example_rows.append((
                item_id,
                ordinal,
                extra.get("k") or "ex",
                extra.get("en") or "",
                extra.get("tr") or "",
                extra.get("l"),
                extra.get("n"),
                extra.get("bad"),
                extra.get("good"),
            ))
            ordinal += 1

        # Index multi-word lexicon entries into lexicon_expressions
        for variant in expand_headword_variants(word_raw):
            tokens = variant.split()
            if len(tokens) >= 2:
                dedup_key = (variant, item_id)
                if dedup_key not in seen_expr_keys:
                    seen_expr_keys.add(dedup_key)
                    is_pv = track == "PV"
                    expr_rows.append((
                        variant,
                        word_raw,
                        tokens[0],
                        len(tokens),
                        tr_raw,
                        category_for_track(track),
                        track,
                        item_id,
                        1 if (is_pv or track == "ED") else 0,
                        1 if track in ("ED", "A1", "A2", "B1", "B2", "C1", "C2") else 0,
                        1 if (is_pv and is_separable_from_tip(it.get("tip"))) else 0,
                        None,
                        it.get("tip"),
                        None,
                    ))

    # 2. Parse curated multi-word expressions from phrase-expressions*.ts
    phrase_files = [
        src_dir / "src/lib/ingilizce/phrase-expressions.ts",
        src_dir / "src/lib/ingilizce/phrase-expressions-stage2.ts",
        src_dir / "src/lib/ingilizce/phrase-expressions-stage3.ts",
        src_dir / "src/lib/ingilizce/phrase-expressions-stage4.ts",
    ]
    curated_expr_count = 0
    existing_phrase_keys = {r[0] for r in expr_rows}
    for pf in phrase_files:
        if not pf.exists():
            continue
        parsed = parse_phrase_expressions_ts(pf.read_text(encoding="utf-8"))
        for pe in parsed:
            pkey = normalize_en(pe["phrase"])
            tokens = pkey.split()
            if len(tokens) < 2:
                continue
            curated_expr_count += 1
            # Keep curated entry (if exact phraseKey not already registered from PV/GK/ED, or if curated has guardMode/participleTr)
            if pkey not in existing_phrase_keys or pe["guardMode"] or pe["participleTr"] or pe["separable"]:
                existing_phrase_keys.add(pkey)
                expr_rows.append((
                    pkey,
                    pe["phrase"],
                    tokens[0],
                    len(tokens),
                    pe["tr"],
                    pe["category"],
                    None,
                    None,
                    1 if pe["verbInflect"] else 0,
                    1 if pe["nounPlural"] else 0,
                    1 if pe["separable"] else 0,
                    pe["participleTr"],
                    pe["note"],
                    pe["guardMode"],
                ))

    # 3. Parse BUILTIN_GLOSSARY, SUPPLEMENTAL_GLOSSARY, EXTRA_SENSES
    supp_rows: list[tuple] = []
    word_lookup_ts = src_dir / "src/lib/ingilizce/word-lookup.ts"
    supp_ts = src_dir / "src/lib/ingilizce/supplemental-glossary.ts"
    if word_lookup_ts.exists():
        for w, tr_val, pos, track in parse_ts_object_map(word_lookup_ts.read_text(encoding="utf-8"), "BUILTIN_GLOSSARY"):
            supp_rows.append((w, "BUILTIN", tr_val, pos, track))
    if supp_ts.exists():
        supp_text = supp_ts.read_text(encoding="utf-8")
        for w, tr_val, pos, track in parse_ts_object_map(supp_text, "SUPPLEMENTAL_GLOSSARY"):
            supp_rows.append((w, "SUPPLEMENTAL", tr_val, pos, track))
        for w, tr_val, pos, track in parse_ts_object_map(supp_text, "EXTRA_SENSES"):
            supp_rows.append((w, "EXTRA_SENSE", tr_val, pos, track))

    with conn:
        conn.executemany(
            """
            INSERT INTO lexicon_entries (
                id, track, code, word, wordNorm, wordClean, tr, trNorm, trFolded,
                pos, section, primaryExEn, primaryExTr, tip, particle, tags, sourceVersion
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            entry_rows,
        )
        conn.executemany(
            """
            INSERT INTO lexicon_examples (
                entryId, ordinal, kind, en, tr, label, note, bad, good
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            example_rows,
        )
        conn.executemany(
            """
            INSERT INTO lexicon_expressions (
                phraseKey, phrase, firstWord, wordCount, tr, category, track, lexiconId,
                verbInflect, nounPlural, separable, participleTr, note, guardMode
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            expr_rows,
        )
        conn.executemany(
            """
            INSERT INTO lexicon_supplemental (wordNorm, kind, tr, pos, track)
            VALUES (?, ?, ?, ?, ?)
            """,
            supp_rows,
        )

        # Ensure FTS4 index is fully synchronized & optimized
        conn.execute("INSERT INTO lexicon_entries_fts(lexicon_entries_fts) VALUES('rebuild')")
        conn.execute("INSERT INTO lexicon_entries_fts(lexicon_entries_fts) VALUES('optimize')")

        converted_at = datetime.datetime.now(datetime.timezone.utc).isoformat()
        meta_rows = [
            ("schema_version", str(bundle["v"])),
            ("source_repo", SOURCE_REPO),
            ("source_commit", args.commit),
            ("source_sha256", source_sha256),
            ("built_at", str(bundle.get("builtAt", ""))),
            ("converted_at", converted_at),
            ("total_entries", str(len(entry_rows))),
            ("total_examples", str(len(example_rows))),
            ("total_expressions", str(len(expr_rows))),
            ("curated_expressions_parsed", str(curated_expr_count)),
            ("total_supplemental", str(len(supp_rows))),
            ("license_status", "OWNER_AUTHORIZED_FIRST_PARTY"),
            ("room_identity_hash", identity_hash),
        ]
        conn.executemany("INSERT OR REPLACE INTO lexicon_meta (key, value) VALUES (?, ?)", meta_rows)

    conn.execute("ANALYZE")
    conn.execute("VACUUM")
    conn.close()

    db_sha256 = sha256_file(out_db_path)
    db_size = out_db_path.stat().st_size

    manifest = {
        "schemaVersion": int(bundle["v"]),
        "sourceRepo": SOURCE_REPO,
        "sourceCommit": args.commit,
        "sourceJsonSha256": source_sha256,
        "sourceBuiltAt": bundle.get("builtAt"),
        "convertedAt": converted_at,
        "dbAssetPath": "lexicon/sceneline_lexicon.v1.db",
        "dbSha256": db_sha256,
        "dbBytes": db_size,
        "roomIdentityHash": identity_hash,
        "licenseStatus": "OWNER_AUTHORIZED_FIRST_PARTY",
        "licenseNote": (
            "Owner-permitted adaptation of smitelagwar/english lexicon and algorithms; "
            "no third-party copyrighted dictionary packs or web runtime libraries included."
        ),
        "totalEntries": len(entry_rows),
        "uniqueIds": len(seen_ids),
        "totalExamples": len(example_rows),
        "totalExpressions": len(expr_rows),
        "curatedExpressionsParsed": curated_expr_count,
        "totalSupplemental": len(supp_rows),
        "trackCounts": track_counts,
    }
    out_manifest_path.parent.mkdir(parents=True, exist_ok=True)
    out_manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(
        f"IMPORT OK: entries={len(entry_rows)}, examples={len(example_rows)}, "
        f"expressions={len(expr_rows)} (curated={curated_expr_count}), "
        f"supplemental={len(supp_rows)}, db={db_size:,} B, sha256={db_sha256[:16]}..."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
