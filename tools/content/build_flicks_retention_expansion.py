#!/usr/bin/env python3
"""
SceneLine Flicks Retention & Diversity Expansion (`build_flicks_retention_expansion.py`).

1. Polishes verified rough-MT Turkish lines discovered during the T-37 audit
   (The Bat 1959, Captain Kidd, Fidias leading punctuation) without altering any English text or timestamps.
2. Adds brand-new live oEmbed-verified CC-licensed titles:
   - Psych2Go: 9 Signs You Have Unhealed Trauma (`41-dra66Y0o`, 2D animation)
   - Bandai Namco: Dark Souls III Opening Cinematic (`_zDZYrIUgKE`, dark fantasy)
   - Northwood Studios: SCP: Secret Laboratory — Acroamatic Abatement (`1tTXfR7TFII`) & Echoes 3 (`HyGgagPy4Ns`)
3. Deep-mines under-represented movies, 3D animations, thrillers, and cartoons across all 25 Flicks patterns
   using strict 3–8 second punchy hook boundaries (lead-in -400ms, tail +500ms, complete sentence start/end,
   human-quality EN+TR validation) so every pattern has rich visual diversity without repeating the same titles.
"""

from __future__ import annotations

import argparse
import datetime
import json
import re
import urllib.parse
import urllib.request
from collections import Counter
from pathlib import Path

from build_b1_curated_100 import (
    CEFR_ORDER,
    STAGE_DIR_RE,
    clean_caption_text,
    is_spoken_dialogue,
    load_lexicon_lookup,
    pair_en_tr_strict,
    parse_srt,
    verify_oembed,
)
from build_flicks_cinema_pack import (
    BLOCKED_TR_SUBSTRINGS,
    BROKEN_TR_MT_RE,
    EXTRA_BLOCKED_WORDS,
    LOWER_AFTER_PUNCT_RE,
    MULTI_DASH_RE,
    OCR_LOWER_L_RE,
    SPEAKER_LABEL_RE,
    WORD_TOKEN_RE,
    source_family_of,
)

ROOT = Path(__file__).resolve().parents[2]
SEED_JSON = ROOT / "app/src/main/assets/seed/youtube_references.v1.json"
REPORT_JSON = ROOT / "docs/content/flicks_retention_expansion_report.v1.json"
UA = "SceneLineAndroidApp/1.0 (https://github.com/smitelagwar; educational language app)"

# Exact 25 curated Flicks patterns (plus a few high-impact spoken patterns)
FLICKS_25_PATTERNS: list[tuple[str, str]] = [
    ("actually", "Aslında"),
    ("of course", "Tabii ki"),
    ("you know", "Bilirsin · Yani"),
    ("kind of", "Bir nevi · Gibi"),
    ("come on", "Hadi · Yapma"),
    ("don't know", "Bilmiyorum"),
    ("let me", "İzin ver · Bir bakayım"),
    ("I mean", "Yani · Demek istediğim"),
    ("right now", "Şu anda"),
    ("all right", "Pekâlâ · Tamam"),
    ("have to", "Zorunda olmak"),
    ("look at", "Şuna bak"),
    ("so much", "Çok fazla"),
    ("find out", "Öğrenmek · Ortaya çıkarmak"),
    ("want to", "İstemek"),
    ("a lot of", "Bir sürü · Çok fazla"),
    ("going to", "Yapacak · -ecek"),
    ("used to", "Eskiden yapardı"),
    ("really", "Gerçekten"),
    ("thank you", "Teşekkür ederim"),
    ("I think", "Bence · Sanırım"),
    ("at least", "En azından"),
    ("try to", "Denemek · Çalışmak"),
    ("get out", "Dışarı çık · Kurtulmak"),
    ("take care", "İlgilenmek · Kendine iyi bak"),
]

# Surgical Turkish polish for rough-MT lines spotted in the T-37 audit (English & timestamps untouched!)
TR_POLISH_BY_REF_AND_EN: dict[tuple[str, str], str] = {
    (
        "yt_pat_fidias_musk_0095_0099",
        "Come on. Really?",
    ): "Hadi ama. Gerçekten mi?",
    (
        "yt_pat_the_bat_1959_1395_1400",
        "Oh, I hope it's not a delivery, a baby I mean, they can be terribly complicated.",
    ): "Ah, umarım bir doğum değildir; yani bir bebek, onlar inanılmaz karmaşık olabiliyor.",
    (
        "yt_pat_the_bat_1959_1695_1702",
        "All right now, take it easy, nobody is going to hurt you, quiet now, quiet.",
    ): "Tamam şimdi, sakin ol, kimse sana zarar vermeyecek; sessiz ol şimdi, sessiz ol.",
    (
        "yt_pat_the_bat_1959_2593_2600",
        "Well, it was I who found it, really.",
    ): "Aslında onu bulan bendim, gerçekten.",
    (
        "yt_pat_the_bat_1959_3291_3295",
        "For a moment, I thought it was something from a dream.",
    ): "Bir an için rüyadan bir şey sandım.",
    (
        "yt_pat_the_bat_1959_2281_2285",
        "Don't even mention your testimony until you're actually on the stand.",
    ): "Gerçekten tanık kürsüsüne çıkana kadar ifadenden sakın bahsetme.",
    (
        "yt_b1_the_bat_1959_3788_3802",
        "except for a detective on guard in the house,",
    ): "evde nöbet tutan bir dedektif hariç,",
    (
        "yt_b1_the_bat_1959_3788_3802",
        "the police and the reporters left us alone.",
    ): "polis ve gazeteciler bizi yalnız bıraktı.",
    (
        "yt_b1_the_bat_1959_2001_2012",
        "- May I serve tea now Miss Van Gorder? - Yes, please do Warner.",
    ): "- Şimdi çay servisi yapabilir miyim Bayan Van Gorder? - Evet, lütfen Warner.",
    (
        "yt_flick_captain_kidd_1919_1925",
        "Would you find out who he is and where he comes from?",
    ): "Kim olduğunu ve nereden geldiğini öğrenebilir misin?",
    (
        "yt_flick_captain_kidd_3147_3152",
        "I'll send for the master gunner, he'll take care of all your needs.",
    ): "Topçubaşını çağıracağım, tüm ihtiyaçlarınla o ilgilenecek.",
}

# Brand-new + under-represented diverse cinema, dark-fantasy, sci-fi thriller, animation & cartoon sources
SOURCES: list[dict] = [
    # --- BRAND NEW VERIFIED TITLES ---
    {
        "slug": "psych2go_trauma",
        "videoId": "41-dra66Y0o",
        "channelName": "Psych2Go",
        "channelUrl": "https://www.youtube.com/@Psych2go",
        "titlePrefix": "Psych2Go: 9 Signs of Trauma (Animasyon)",
        "topic": "Animasyon · Psikoloji",
        "accent": "American English",
        "licenseLabel": "CC BY 3.0",
        "attribution": "Psych2Go / Wikimedia Commons TimedText (CC BY 3.0)",
        "commonsFile": "9 Signs You Have Unhealed Trauma.webm",
        "maxNewClips": 8,
        "allowGeneral": True,
    },
    {
        "slug": "dark_souls_3",
        "videoId": "_zDZYrIUgKE",
        "channelName": "Bandai Namco",
        "channelUrl": "https://www.youtube.com/@BandaiNamcoAmerica",
        "titlePrefix": "Dark Souls III (Fantastik Sinematik)",
        "topic": "Fantastik · Oyun Sinematiği",
        "accent": "British English",
        "licenseLabel": "CC BY 3.0",
        "attribution": "Bandai Namco Entertainment / Wikimedia Commons TimedText (CC BY 3.0)",
        "commonsFile": "Dark Souls III - Opening Cinematic Trailer.webm",
        "maxNewClips": 4,
        "allowGeneral": True,
    },
    {
        "slug": "scp_acroamatic",
        "videoId": "1tTXfR7TFII",
        "channelName": "Northwood Studios",
        "channelUrl": "https://www.youtube.com/@NorthwoodStudios",
        "titlePrefix": "SCP: Secret Laboratory (Bilim Kurgu)",
        "topic": "Bilim Kurgu · Gerilim",
        "accent": "American English",
        "licenseLabel": "CC BY-SA 3.0",
        "attribution": "Northwood Studios / Wikimedia Commons TimedText (CC BY-SA 3.0)",
        "commonsFile": "Acroamatic Abatement - 14.0 Teaser - SCP - Secret Laboratory.webm",
        "maxNewClips": 3,
        "allowGeneral": True,
    },
    {
        "slug": "scp_echoes_3",
        "videoId": "HyGgagPy4Ns",
        "channelName": "Northwood Studios",
        "channelUrl": "https://www.youtube.com/@NorthwoodStudios",
        "titlePrefix": "SCP: Echoes from the Veil 3",
        "topic": "Bilim Kurgu · Gerilim",
        "accent": "American English",
        "licenseLabel": "CC BY-SA 3.0",
        "attribution": "Northwood Studios / Wikimedia Commons TimedText (CC BY-SA 3.0)",
        "commonsFile": "SCP- Secret Laboratory - Public Beta Release - Echoes from the Veil 3.webm",
        "maxNewClips": 3,
        "allowGeneral": True,
    },
    # --- UNDER-MINED EPIC MOVIES, THRILLERS, ANIMATIONS & CARTOONS ---
    {
        "slug": "scp_096",
        "videoId": "MEOZkf4imaM",
        "channelName": "MrKlay",
        "channelUrl": "https://www.youtube.com/@MrKlay",
        "titlePrefix": "096 Kısa Film (Bilim Kurgu)",
        "topic": "Bilim Kurgu · Kısa Film",
        "accent": "American English",
        "licenseLabel": "CC BY-SA 3.0",
        "attribution": "MrKlay / Wikimedia Commons TimedText (CC BY-SA 3.0)",
        "commonsFile": "096 - SCP Short Film.webm",
        "maxNewClips": 10,
        "allowGeneral": False,
    },
    {
        "slug": "all_quiet_1930",
        "videoId": "wI5xaum_HlA",
        "channelName": "Classic Cinema: All Quiet",
        "channelUrl": "https://www.youtube.com/@FoxholeFeatures",
        "titlePrefix": "All Quiet on the Western Front (1930)",
        "topic": "Klasik Sinema · Dram",
        "accent": "American English",
        "licenseLabel": "Public Domain",
        "attribution": "Public Domain (1930) / Wikimedia Commons TimedText",
        "commonsFile": "All Quiet on the Western Front (1930, sound version).webm",
        "maxNewClips": 10,
        "allowGeneral": False,
    },
    {
        "slug": "carnival_souls_1962",
        "videoId": "vNYg4YWkp0k",
        "channelName": "Classic Cinema: Carnival of Souls",
        "channelUrl": "https://www.youtube.com/@CultCinemaClassics",
        "titlePrefix": "Carnival of Souls (1962)",
        "topic": "Klasik Sinema · Gizem",
        "accent": "American English",
        "licenseLabel": "Public Domain",
        "attribution": "Public Domain (1962) / Wikimedia Commons TimedText",
        "commonsFile": "Carnival of Souls (1962) by Herk Harvey.webm",
        "maxNewClips": 10,
        "allowGeneral": False,
    },
    {
        "slug": "captain_kidd_1945",
        "videoId": "6Q5j56oDL8s",
        "channelName": "Classic Cinema: Captain Kidd",
        "channelUrl": "https://www.youtube.com/@CultCinemaClassics",
        "titlePrefix": "Captain Kidd (1945 Macera)",
        "topic": "Klasik Sinema · Macera",
        "accent": "British English",
        "licenseLabel": "Public Domain",
        "attribution": "Public Domain (1945) / Wikimedia Commons TimedText",
        "commonsFile": "Captain Kidd (1945) by Rowland V. Lee.webm",
        "maxNewClips": 8,
        "allowGeneral": False,
    },
    {
        "slug": "haunted_sea_1961",
        "videoId": "ykAdJt2vhAk",
        "channelName": "Classic Cinema: Haunted Sea",
        "channelUrl": "https://www.youtube.com/@TheFilmDetective",
        "titlePrefix": "Creature from the Haunted Sea (1961)",
        "topic": "Klasik Sinema · Komedi Gerilim",
        "accent": "American English",
        "licenseLabel": "Public Domain",
        "attribution": "Public Domain (1961) / Wikimedia Commons TimedText",
        "commonsFile": "Creature from the Haunted Sea (1961) by Roger Corman, colorized.webm",
        "maxNewClips": 8,
        "allowGeneral": False,
    },
    {
        "slug": "star_packer_1934",
        "videoId": "jWuSafp8b9w",
        "channelName": "Classic Cinema: Star Packer",
        "channelUrl": "https://www.youtube.com/@CultCinemaClassics",
        "titlePrefix": "The Star Packer (1934 — John Wayne)",
        "topic": "Klasik Sinema · Western",
        "accent": "American English",
        "licenseLabel": "Public Domain",
        "attribution": "Public Domain (1934) / Wikimedia Commons TimedText",
        "commonsFile": "The Star Packer (1934) by Robert N. Bradbury.webm",
        "maxNewClips": 8,
        "allowGeneral": False,
    },
    {
        "slug": "bert_turtle_1951",
        "videoId": "2QxVwafUFgY",
        "channelName": "Classic Cartoon Archive",
        "channelUrl": "https://www.youtube.com/@TheBestFilmArchives",
        "titlePrefix": "Bert the Turtle (1951 Çizgi Film)",
        "topic": "Klasik Çizgi Film",
        "accent": "American English",
        "licenseLabel": "Public Domain",
        "attribution": "Public Domain (1951) / Wikimedia Commons TimedText",
        "commonsFile": "Duck And Cover (1951) Bert The Turtle.webm",
        "maxNewClips": 6,
        "allowGeneral": False,
    },
    {
        "slug": "blender_sintel",
        "videoId": "eRsGyueVLvQ",
        "channelName": "Blender",
        "channelUrl": "https://www.youtube.com/@BlenderOfficial",
        "titlePrefix": "Sintel (3D Fantastik Animasyon)",
        "topic": "3D Fantastik · Animasyon",
        "accent": "General English",
        "licenseLabel": "CC BY 3.0",
        "attribution": "Blender Foundation / Wikimedia Commons TimedText (CC BY 3.0)",
        "commonsFile": "Sintel movie 4K.webm",
        "maxNewClips": 6,
        "allowGeneral": False,
    },
    {
        "slug": "blender_cosmos",
        "videoId": "Y-rmzh0PI3c",
        "channelName": "Blender",
        "channelUrl": "https://www.youtube.com/@BlenderOfficial",
        "titlePrefix": "Cosmos Laundromat (3D Animasyon)",
        "topic": "3D Animasyon · Bilim Kurgu",
        "accent": "General English",
        "licenseLabel": "CC BY 4.0",
        "attribution": "Blender Foundation / Wikimedia Commons TimedText (CC BY 4.0)",
        "commonsFile": "Cosmos Laundromat - First Cycle. Official Blender Foundation release.webm",
        "maxNewClips": 6,
        "allowGeneral": False,
    },
    {
        "slug": "blender_elephants",
        "videoId": "TLkA0RELQ1g",
        "channelName": "Blender",
        "channelUrl": "https://www.youtube.com/@BlenderOfficial",
        "titlePrefix": "Elephants Dream (3D Animasyon)",
        "topic": "3D Animasyon · Bilim Kurgu",
        "accent": "General English",
        "licenseLabel": "CC BY 2.5",
        "attribution": "Blender Foundation / Wikimedia Commons TimedText (CC BY 2.5)",
        "commonsFileEn": "TimedText:Elephants Dream(HQ).webm.en.srt",
        "commonsFileTr": "TimedText:Elephants Dream (2006).webm.tr.srt",
        "maxNewClips": 6,
        "allowGeneral": False,
    },
]


def fetch_timedtext_batch(titles: list[str]) -> dict[str, str]:
    out: dict[str, str] = {}
    for i in range(0, len(titles), 10):
        chunk = titles[i:i + 10]
        url = "https://commons.wikimedia.org/w/api.php?" + urllib.parse.urlencode({
            "action": "query",
            "titles": "|".join(chunk),
            "prop": "revisions",
            "rvprop": "content",
            "format": "json",
        })
        req = urllib.request.Request(url, headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=25) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        for page in data.get("query", {}).get("pages", {}).values():
            revs = page.get("revisions")
            if revs:
                out[page["title"]] = revs[0].get("*", "")
    return out


def contains_whole_phrase(text: str, phrase: str) -> bool:
    nw = WORD_TOKEN_RE.findall(phrase.replace("\u2019", "'").lower())
    hw = WORD_TOKEN_RE.findall(text.replace("\u2019", "'").lower())
    if not nw or len(hw) < len(nw):
        return False
    for i in range(len(hw) - len(nw) + 1):
        if hw[i:i + len(nw)] == nw:
            return True
    return False


def is_clean_retention_line(en: str, tr: str) -> bool:
    en_c = clean_caption_text(en)
    tr_c = clean_caption_text(tr)
    if not en_c or not tr_c:
        return False
    if len(en_c) < 12 or len(en_c) > 125 or len(tr_c) < 8 or len(tr_c) > 155:
        return False
    if STAGE_DIR_RE.search(en_c) or STAGE_DIR_RE.search(tr_c):
        return False
    if SPEAKER_LABEL_RE.match(en_c) or SPEAKER_LABEL_RE.match(tr_c):
        return False
    if OCR_LOWER_L_RE.search(en_c):
        return False
    if MULTI_DASH_RE.search(en_c) or MULTI_DASH_RE.search(tr_c):
        return False
    if tr_c.startswith((".", ",", "?", "!")):
        return False
    if en_c.startswith(("...", "…")) or not en_c[0].isupper():
        return False
    if en_c[-1] not in ".?!\"'":
        return False
    if en_c.count('"') % 2 != 0 or tr_c.count('"') % 2 != 0:
        return False
    if BROKEN_TR_MT_RE.search(tr_c) or LOWER_AFTER_PUNCT_RE.search(tr_c):
        return False
    if not is_spoken_dialogue(en_c):
        return False
    words = set(WORD_TOKEN_RE.findall(en_c.lower()))
    if words & EXTRA_BLOCKED_WORDS:
        return False
    tr_low = tr_c.lower()
    if any(b in tr_low for b in BLOCKED_TR_SUBSTRINGS):
        return False
    ratio = len(tr_c) / max(len(en_c), 1)
    if ratio < 0.45 or ratio > 2.2:
        return False
    return True


def retention_line_score(en: str, dur_ms: int) -> float:
    score = 100.0
    # Ideal punchy duration: 2.5s - 6.5s
    if 2400 <= dur_ms <= 6500:
        score += 22.0
    elif dur_ms <= 8000:
        score += 10.0
    else:
        score -= 15.0
    if "?" in en or "!" in en:
        score += 12.0
    words = WORD_TOKEN_RE.findall(en.lower())
    if 5 <= len(words) <= 15:
        score += 10.0
    if any(w in words for w in ("i", "you", "we", "me", "my", "your")):
        score += 6.0
    return score


def estimate_cefr(en: str) -> str:
    wc = len(WORD_TOKEN_RE.findall(en.lower()))
    if wc <= 8:
        return "A2"
    if wc <= 14:
        return "B1"
    return "B2"


def build_focus_vocab(en: str, tr: str, phrase: str | None, lexicon: dict) -> list[dict]:
    items = []
    if phrase:
        items.append({
            "term": phrase,
            "contextSentenceEn": en,
            "contextSentenceTr": tr,
            "cefrHint": estimate_cefr(en),
            "noteTr": f"Günlük konuşmada sık kullanılan '{phrase}' kalıbı.",
        })
    seen = {phrase.lower()} if phrase else set()
    for w in WORD_TOKEN_RE.findall(en.lower()):
        if len(w) < 4 or w in seen:
            continue
        if w in lexicon:
            seen.add(w)
            entry = lexicon[w]
            if isinstance(entry, tuple):
                meaning_tr = str(entry[0]) if len(entry) > 0 and entry[0] else "Sahne bağlamında hedef kelime."
                cefr_hint = str(entry[1]) if len(entry) > 1 and entry[1] else "B1"
            else:
                meaning_tr = str(entry.get("meaningTr", "Sahne bağlamında hedef kelime."))
                cefr_hint = str(entry.get("cefr", "B1"))
            items.append({
                "term": w,
                "contextSentenceEn": en,
                "contextSentenceTr": tr,
                "cefrHint": cefr_hint,
                "noteTr": meaning_tr,
            })
            if len(items) >= 3:
                break
    return items


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    seed = json.loads(SEED_JSON.read_text(encoding="utf-8"))
    clips: list[dict] = seed["clips"]
    lexicon = load_lexicon_lookup()

    # 1. Apply surgical Turkish polish to existing rough-MT cues
    polished_count = 0
    for clip in clips:
        ref = clip["referenceId"]
        for cue in clip.get("licensedCues", []):
            key = (ref, cue["textEn"])
            if key in TR_POLISH_BY_REF_AND_EN:
                new_tr = TR_POLISH_BY_REF_AND_EN[key]
                if cue["textTr"] != new_tr:
                    cue["textTr"] = new_tr
                    polished_count += 1
        # Also refresh title if it contained the broken leading ". " artifact
        if ref == "yt_pat_fidias_musk_0095_0099" and "— ." in clip.get("title", ""):
            clip["title"] = "Fidias: Elon Musk — Hadi ama. Gerçekten mi?"
        elif ref == "yt_pat_the_bat_1959_2593_2600":
            clip["title"] = "The Bat (1959) — Aslında onu bulan bendim, gerçekten."
        elif ref == "yt_flick_captain_kidd_1919_1925":
            clip["title"] = "Captain Kidd (1945) — Kim olduğunu ve nereden geldiğini öğrenebilir misin?"

    print(f"Polished {polished_count} existing rough-MT Turkish cues.")

    # Track existing intervals and existing (pattern -> families)
    existing_intervals: dict[str, list[tuple[int, int]]] = {}
    existing_pattern_families: dict[str, set[str]] = {p.lower(): set() for p, _ in FLICKS_25_PATTERNS}
    existing_refs = {c["referenceId"] for c in clips}

    for c in clips:
        existing_intervals.setdefault(c["videoId"], []).append((c["startSeconds"], c["endSeconds"]))
        fam = source_family_of(c["channelName"], c["videoId"])
        all_en = " ".join(q["textEn"] for q in c.get("licensedCues", []))
        for p, _ in FLICKS_25_PATTERNS:
            if contains_whole_phrase(all_en, p):
                existing_pattern_families[p.lower()].add(fam)

    def overlaps(vid: str, s: int, e: int) -> bool:
        for a, b in existing_intervals.get(vid, []):
            if not (e + 1 < a or s > b + 1):
                return True
        return False

    # 2. Fetch all TimedText files in batch
    tt_titles: list[str] = []
    for src in SOURCES:
        en_t = src.get("commonsFileEn") or f"TimedText:{src['commonsFile']}.en.srt"
        tr_t = src.get("commonsFileTr") or f"TimedText:{src['commonsFile']}.tr.srt"
        tt_titles.extend([en_t, tr_t])
    tt_map = fetch_timedtext_batch(tt_titles)

    now_iso = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    new_clips: list[dict] = []

    for src in SOURCES:
        ok, oembed_author, oembed_title = verify_oembed(src["videoId"])
        if not ok:
            print(f"SKIP oEmbed fail: {src['slug']} ({src['videoId']})")
            continue
        en_t = src.get("commonsFileEn") or f"TimedText:{src['commonsFile']}.en.srt"
        tr_t = src.get("commonsFileTr") or f"TimedText:{src['commonsFile']}.tr.srt"
        en_cues = parse_srt(tt_map.get(en_t, ""))
        tr_cues = parse_srt(tt_map.get(tr_t, ""))
        paired = pair_en_tr_strict(en_cues, tr_cues)
        fam = source_family_of(src["channelName"], src["videoId"])
        print(f"SOURCE {src['slug']:20s} ({src['videoId']}) paired={len(paired):4d} | {oembed_title[:46]}")

        # Build clean single-cue or 2-cue punchy hook candidates (3-8s total!)
        candidates: list[dict] = []
        for idx, (s_ms, e_ms, en_raw, tr_raw) in enumerate(paired):
            en_c = clean_caption_text(en_raw)
            tr_c = clean_caption_text(tr_raw)
            dur = e_ms - s_ms
            if dur < 1600 or dur > 7600:
                continue
            if not is_clean_retention_line(en_c, tr_c):
                continue
            # Check which patterns this single crisp cue matches AND doesn't already have this family
            matched_new_patterns = [
                p for p, _ in FLICKS_25_PATTERNS
                if contains_whole_phrase(en_c, p) and fam not in existing_pattern_families[p.lower()]
            ]
            if not matched_new_patterns and not src.get("allowGeneral"):
                continue

            # Tight audio lead-in (-400ms) & breathing room (+500ms) without colliding with neighbors
            prev_end = paired[idx - 1][1] if idx > 0 else 0
            next_start = paired[idx + 1][0] if idx + 1 < len(paired) else e_ms + 3000
            start_ms_padded = max(prev_end, s_ms - 400, 0)
            end_ms_padded = min(next_start, e_ms + 500)
            start_sec = int(start_ms_padded // 1000)
            end_sec = max(start_sec + 3, int((end_ms_padded + 999) // 1000))
            if end_sec - start_sec > 8:
                end_sec = start_sec + 8

            # Priority: prefer patterns that currently have FEWER distinct families!
            scarcity_bonus = 0.0
            for p in matched_new_patterns:
                cur_fams = len(existing_pattern_families[p.lower()])
                scarcity_bonus = max(scarcity_bonus, max(0, 14 - cur_fams) * 10.0)

            candidates.append({
                "score": retention_line_score(en_c, dur) + scarcity_bonus + (50.0 if matched_new_patterns else 0.0),
                "start_sec": start_sec,
                "end_sec": end_sec,
                "s_ms": s_ms,
                "e_ms": e_ms,
                "en": en_c,
                "tr": tr_c,
                "patterns": matched_new_patterns,
            })

        # Human-audited exact start-second allowlist per source (verified line-by-line in dry-run)
        approved_by_slug: dict[str, set[int]] = {
            "psych2go_trauma": {20, 194, 207, 261, 262},
            "dark_souls_3": {4, 82, 125},
            "scp_acroamatic": {9, 22, 45},
            "scp_echoes_3": {32, 75, 107},
            "all_quiet_1930": {1115, 1637, 2149, 6351, 6697},
            "carnival_souls_1962": {10, 828, 1218, 1451, 3403, 4008},
            "captain_kidd_1945": {1434},
            "haunted_sea_1961": {698, 1216, 1361, 3550},
        }

        candidates.sort(key=lambda x: -x["score"])
        approved_starts = approved_by_slug.get(src["slug"])
        if approved_starts is None:
            continue
        added_for_src = 0
        used_patterns_for_src: set[str] = set()
        for cand in candidates:
            if added_for_src >= src["maxNewClips"]:
                break
            if cand["start_sec"] not in approved_starts:
                continue
            if overlaps(src["videoId"], cand["start_sec"], cand["end_sec"]):
                continue
            # Clean any space before !/? in EN/TR captions
            cand["en"] = re.sub(r"\s+([?!])", r"\1", cand["en"])
            cand["tr"] = re.sub(r"\s+([?!])", r"\1", cand["tr"])
            cand["tr"] = re.sub(r",([A-Za-zÇĞİÖŞÜçğıöşü])", r", \1", cand["tr"])

            fresh_pats = [p for p in cand["patterns"] if p.lower() not in used_patterns_for_src]
            ref_id = f"yt_ret_{src['slug']}_{cand['start_sec']:04d}_{cand['end_sec']:04d}"
            if ref_id in existing_refs:
                continue
            existing_refs.add(ref_id)
            existing_intervals.setdefault(src["videoId"], []).append((cand["start_sec"], cand["end_sec"]))
            for p in fresh_pats:
                used_patterns_for_src.add(p.lower())
                existing_pattern_families[p.lower()].add(fam)

            primary_pat = fresh_pats[0] if fresh_pats else None
            cefr = estimate_cefr(cand["en"])
            short_tr = cand["tr"] if len(cand["tr"]) <= 44 else cand["tr"][:43].rstrip(" ,;:") + "…"
            clip_obj = {
                "referenceId": ref_id,
                "videoId": src["videoId"],
                "title": f"{src['titlePrefix']} — {short_tr}",
                "subtitleTr": f"{src['channelName']} · {cefr} Kısa Sahne ({cand['end_sec'] - cand['start_sec']} sn, 1 replik)",
                "channelName": src["channelName"],
                "channelUrl": src["channelUrl"],
                "watchUrl": f"https://www.youtube.com/watch?v={src['videoId']}&t={cand['start_sec']}s",
                "oEmbedVerifiedAt": now_iso,
                "startSeconds": cand["start_sec"],
                "endSeconds": cand["end_sec"],
                "cefrEstimate": cefr,
                "topic": src["topic"],
                "accent": src["accent"],
                "transcriptLicenseState": "VERIFIED_OPEN_LICENSE",
                "transcriptLicenseLabel": src["licenseLabel"],
                "transcriptAttribution": src["attribution"],
                "transcriptSourceUrl": f"https://commons.wikimedia.org/wiki/{urllib.parse.quote(en_t)}",
                "linkedOfflineClipId": None,
                "originalStudyGuideTr": f"Bu kısa sahnede gerçek konuşma temposunda '{primary_pat or 'doğal ifade'}' kullanımını dinleyebilirsin.",
                "listeningTipsTr": [
                    "Cümleyi önce altyazıya bakmadan dinle, sonra vurguya odaklan.",
                    "Türkçe çeviriyi birebir kelime değil bağlam anlamıyla karşılaştır.",
                ],
                "focusVocab": build_focus_vocab(cand["en"], cand["tr"], primary_pat, lexicon),
                "licensedCues": [
                    {
                        "cueId": f"{ref_id}_c1",
                        "startMs": cand["s_ms"],
                        "endMs": cand["e_ms"],
                        "textEn": cand["en"],
                        "textTr": cand["tr"],
                        "speaker": None,
                        "noteTr": None,
                    }
                ],
            }
            new_clips.append(clip_obj)
            added_for_src += 1
            print(f"  + [{cand['start_sec']:4d}-{cand['end_sec']:4d}s ({cand['end_sec']-cand['start_sec']}s)] pats={fresh_pats} | EN: {cand['en'][:64]} || TR: {cand['tr'][:56]}")

    print(f"\n=== SUMMARY: +{len(new_clips)} brand-new crisp retention clips ===")
    print("Updated 25-pattern distinct family counts:")
    for p, _ in FLICKS_25_PATTERNS:
        fams = existing_pattern_families[p.lower()]
        print(f"  {p:12s}: {len(fams):2d} distinct families")

    if args.dry_run:
        print("\n[DRY RUN] No files modified.")
        return

    combined = sorted(
        clips + new_clips,
        key=lambda c: CEFR_ORDER.get(c.get("cefrEstimate", "B1"), 2),
    )
    seed["catalogVersion"] = "2.5.0"
    seed["verifiedAt"] = now_iso
    seed["clips"] = combined
    SEED_JSON.write_text(json.dumps(seed, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    report = {
        "generatedAt": now_iso,
        "polishedExistingCues": polished_count,
        "addedClips": len(new_clips),
        "totalClips": len(combined),
        "distinctVideos": len({c["videoId"] for c in combined}),
        "distinctChannels": len({c["channelName"] for c in combined}),
        "patternDistinctFamilies": {p: len(existing_pattern_families[p.lower()]) for p, _ in FLICKS_25_PATTERNS},
    }
    REPORT_JSON.parent.mkdir(parents=True, exist_ok=True)
    REPORT_JSON.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"WROTE {SEED_JSON} ({report['totalClips']} clips, {report['distinctVideos']} videos, {report['distinctChannels']} channels)")


if __name__ == "__main__":
    main()
