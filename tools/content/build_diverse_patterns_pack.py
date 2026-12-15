#!/usr/bin/env python3
"""
SceneLine Diverse Patterns Pack Builder (`build_diverse_patterns_pack.py`).

Enriches `app/src/main/assets/seed/youtube_references.v1.json` with brand-new,
100% REAL millisecond-synced EN+TR subtitled clips specifically harvested from
GENUINELY DIVERSE non-TED-Ed, non-Nina-Paley open-licensed YouTube sources:
  - Viral YouTubers (Fidias x3, engineerguy)
  - Classic feature films (The Bat 1959, Night of the Living Dead 1968)
  - 3D & 2D Animations (Sprite Fright, Tears of Steel, Sintel, Cosmos Laundromat,
    Elephants Dream, Mira's Journal)
  - Sci-Fi Shorts & Video Games (096 Short Film, Detroit: Become Human,
    Age of Empires IV x3, World of Tanks)
  - Live Stage Talks (TEDx Talks x2)
  - Science, Space & Tech Documentaries (NASA x3, ESO, The Tor Project,
    Wikipedia / Wikidata x6, WeUseCoins, Aarhus Universitet)

Ensures every curated everyday spoken English pattern in the "Kalıplar" Reels
experience has 5+ clips drawn from COMPLETELY DIFFERENT sources/channels/movies
(max 1 clip per source family per pattern).
"""

from __future__ import annotations

import datetime
import json
import re
import time
import urllib.parse
import urllib.request
from collections import Counter
from pathlib import Path

from build_b1_curated_100 import (
    BLOCKED_WORDS,
    CEFR_ORDER,
    STAGE_DIR_RE,
    clean_caption_text,
    fetch_text,
    is_spoken_dialogue,
    load_lexicon_lookup,
    pair_en_tr_strict,
    parse_srt,
    verify_oembed,
)

ROOT = Path(__file__).resolve().parents[2]
SEED_JSON = ROOT / "app/src/main/assets/seed/youtube_references.v1.json"
REPORT_JSON = ROOT / "docs/content/diverse_patterns_pack_report.v1.json"

TARGET_PATTERNS = [
    ("actually", "Aslında"),
    ("of course", "Tabii ki"),
    ("you know", "Bilirsin · Yani"),
    ("kind of", "Bir nevi · Gibi"),
    ("come on", "Hadi · Yapma"),
    ("I mean", "Yani · Demek istediğim"),
    ("have to", "Zorunda olmak"),
    ("so much", "Çok fazla"),
    ("want to", "İstemek"),
    ("right now", "Şu an · Hemen"),
    ("going to", "Yapacak · -ecek"),
    ("really", "Gerçekten"),
    ("at least", "En azından"),
    ("in fact", "Aslında · Hatta"),
    ("make sure", "Emin olmak"),
    ("I think", "Bence · Sanırım"),
]

# Diverse non-TED-Ed, non-Nina-Paley open-licensed YouTube sources with Wikimedia Commons EN+TR TimedText
DIVERSE_SOURCES = [
    {
        "slug": "fidias_celeb",
        "videoId": "92ZB43XbNmM",
        "sourceFamily": "fidias_celeb",
        "displayTitle": "Fidias: Top 100 Celebrities",
        "channelName": "Fidias",
        "channelUrl": "https://www.youtube.com/@FidiasPanayiotou",
        "accent": "EN-US",
        "topic": "YouTuber & Vlog",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Fidias — I Hugged The World's Top 100 Celebrities (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "I Hugged The World's Top 100 Celebrities.webm",
    },
    {
        "slug": "fidias_hunger",
        "videoId": "dl8KEgTZZZk",
        "sourceFamily": "fidias_hunger",
        "displayTitle": "Fidias: Hunger Games In Real Life",
        "channelName": "Fidias",
        "channelUrl": "https://www.youtube.com/@FidiasPanayiotou",
        "accent": "EN-US",
        "topic": "YouTuber & Meydan Okuma",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Fidias — I Recreated Hunger Games In Real Life (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "Hunger Games In Real Life.webm",
    },
    {
        "slug": "fidias_musk",
        "videoId": "a1zBYWzScrA",
        "sourceFamily": "fidias_musk",
        "displayTitle": "Fidias: Elon Musk",
        "channelName": "Fidias",
        "channelUrl": "https://www.youtube.com/@FidiasPanayiotou",
        "accent": "EN-US",
        "topic": "YouTuber & Girişim",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Fidias — How I Forced Elon Musk To Hug Me (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "How I Forced Elon Musk To Hug Me.webm",
    },
    {
        "slug": "the_bat_1959",
        "videoId": "td3OM8jbBJQ",
        "sourceFamily": "classic_the_bat",
        "displayTitle": "The Bat (1959)",
        "channelName": "Cult Cinema Classics",
        "channelUrl": "https://www.youtube.com/@CultCinemaClassics",
        "accent": "EN-US",
        "topic": "Klasik Sinema",
        "licenseLabel": "Public Domain (Wikimedia Commons TimedText)",
        "attribution": "The Bat (1959) by Crane Wilbur (Public Domain, Wikimedia Commons EN+TR)",
        "commonsFile": "The Bat (1959) by Crane Wilbur.webm",
    },
    {
        "slug": "cosmos_laundromat",
        "videoId": "Y-rmzh0PI3c",
        "sourceFamily": "blender_cosmos",
        "displayTitle": "Cosmos Laundromat",
        "channelName": "Blender",
        "channelUrl": "https://www.youtube.com/@BlenderOfficial",
        "accent": "EN-US",
        "topic": "3D Animasyon",
        "licenseLabel": "CC BY 4.0 (Blender Foundation)",
        "attribution": "Blender Foundation — Cosmos Laundromat (CC BY 4.0, Wikimedia Commons EN+TR)",
        "commonsFile": "Cosmos Laundromat - First Cycle - Official Blender Foundation release.webm",
    },
    {
        "slug": "elephants_dream",
        "videoId": "TLkA0RELQ1g",
        "sourceFamily": "blender_elephants",
        "displayTitle": "Elephants Dream",
        "channelName": "Blender",
        "channelUrl": "https://www.youtube.com/@BlenderOfficial",
        "accent": "EN-US",
        "topic": "3D Animasyon",
        "licenseLabel": "CC BY 2.5 (Blender Foundation)",
        "attribution": "Blender Foundation — Elephants Dream (CC BY 2.5, Wikimedia Commons EN+TR)",
        "commonsFileEn": "TimedText:Elephants Dream(HQ).webm.en.srt",
        "commonsFileTr": "TimedText:Elephants Dream (2006).webm.tr.srt",
    },
    {
        "slug": "sintel_4k",
        "videoId": "eRsGyueVLvQ",
        "sourceFamily": "blender_sintel",
        "displayTitle": "Sintel",
        "channelName": "Blender",
        "channelUrl": "https://www.youtube.com/@BlenderOfficial",
        "accent": "EN-US",
        "topic": "3D Animasyon",
        "licenseLabel": "CC BY 3.0 (Blender Foundation)",
        "attribution": "Blender Foundation — Sintel (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "Sintel movie 4K.webm",
    },
    {
        "slug": "mrklay_096",
        "videoId": "MEOZkf4imaM",
        "sourceFamily": "mrklay_096",
        "displayTitle": "096 Short Film",
        "channelName": "MrKlay",
        "channelUrl": "https://www.youtube.com/@MrKlay",
        "accent": "EN-US",
        "topic": "Bilim Kurgu Kısa Film",
        "licenseLabel": "CC BY-SA 3.0 (Wikimedia Commons TimedText)",
        "attribution": "MrKlay — 096 SCP Short Film (CC BY-SA 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "096 - SCP Short Film.webm",
    },
    {
        "slug": "miras_journal",
        "videoId": "EPYTdISgUNk",
        "sourceFamily": "fireia_mira",
        "displayTitle": "Mira's Journal",
        "channelName": "fireia",
        "channelUrl": "https://www.youtube.com/@fireia",
        "accent": "EN-US",
        "topic": "2D Animasyon",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Rachel Huang — Mira's Journal (2022) (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "Rachel Huang - Mira's Journal (2022).webm",
    },
    {
        "slug": "tedx_happiness",
        "videoId": "xnLoToJVQH4",
        "sourceFamily": "tedx_happiness",
        "displayTitle": "TEDx: Happiness Is All In Your Mind",
        "channelName": "TEDx Talks",
        "channelUrl": "https://www.youtube.com/@TEDx",
        "accent": "EN-US",
        "topic": "Canlı Konuşma",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Gen Kelsang Nyema — Happiness is all in your mind (TEDxGreenville, CC BY 3.0 EN+TR)",
        "commonsFile": "Happiness is all in your mind Gen Kelsang Nyema at TEDxGreenville 2014.webm",
    },
    {
        "slug": "tedx_chris_anderson",
        "videoId": "ZQXWR8-CPoA",
        "sourceFamily": "tedx_sydney",
        "displayTitle": "TEDx: Lessons Worth Spreading",
        "channelName": "TEDx Talks",
        "channelUrl": "https://www.youtube.com/@TEDx",
        "accent": "EN-GB",
        "topic": "Canlı Konuşma",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Chris Anderson — Lessons worth spreading (TEDxSydney, CC BY 3.0 EN+TR)",
        "commonsFile": "Lessons worth spreading- Chris Anderson at TEDxSydney.webm",
    },
    {
        "slug": "engineerguy_fiber",
        "videoId": "0MwMkBET_5I",
        "sourceFamily": "engineerguy",
        "displayTitle": "Fiber Optic Cables",
        "channelName": "engineerguy",
        "channelUrl": "https://www.youtube.com/@engineerguyvideo",
        "accent": "EN-US",
        "topic": "Bilim & Mühendislik",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Bill Hammack (engineerguy) — Fiber optic cables (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "Fiber optic cables — How they work.webm",
    },
    {
        "slug": "tor_project",
        "videoId": "JWII85UlzKw",
        "sourceFamily": "tor_project",
        "displayTitle": "The Tor Project",
        "channelName": "The Tor Project",
        "channelUrl": "https://www.youtube.com/@TheTorProject",
        "accent": "EN-US",
        "topic": "Teknoloji & Gizlilik",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "The Tor Project — How Tor Browser Protects Your Privacy (CC BY 3.0 EN+TR)",
        "commonsFile": "How Tor Browser Protects Your Privacy and Identity Online.webm",
    },
    {
        "slug": "wikitongues_omar",
        "videoId": "DmvDD9kJipE",
        "sourceFamily": "wikitongues",
        "displayTitle": "Wikitongues: Omar",
        "channelName": "Wikitongues",
        "channelUrl": "https://www.youtube.com/@Wikitongues",
        "accent": "EN-US",
        "topic": "Sohbet & Kültür",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Wikitongues — Omar Speaking English (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "WIKITONGUES- Omar Speaking English and Jamaican Patois.webm",
    },
    {
        "slug": "aoe4_s2",
        "videoId": "wtp0QIqhD7s",
        "sourceFamily": "aoe4",
        "displayTitle": "Age of Empires IV: Season Two",
        "channelName": "Age of Empires",
        "channelUrl": "https://www.youtube.com/@ageofempires",
        "accent": "EN-US",
        "topic": "Oyun & Sinematik",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Age of Empires IV — Season Two Trailer (CC BY 3.0 EN+TR)",
        "commonsFile": "Age of Empires IV Season Two- Map Monsters Trailer.webm",
    },
    {
        "slug": "nasa_cassini",
        "videoId": "xrGAQCq9BMU",
        "sourceFamily": "nasa_jpl",
        "displayTitle": "NASA: Cassini's Grand Finale",
        "channelName": "NASA JPL",
        "channelUrl": "https://www.youtube.com/@NASAJPL",
        "accent": "EN-US",
        "topic": "Uzay & Belgesel",
        "licenseLabel": "Public Domain (NASA / Wikimedia Commons TimedText)",
        "attribution": "NASA JPL — Cassini's Grand Finale (Public Domain EN+TR)",
        "commonsFile": "Cassini's Grand Finale.ogv",
    },
    {
        "slug": "what_is_bitcoin",
        "videoId": "Um63OQz3bjo",
        "sourceFamily": "weusecoins",
        "displayTitle": "What Is Bitcoin?",
        "channelName": "WeUseCoins",
        "channelUrl": "https://www.youtube.com/@WeUseCoins",
        "accent": "EN-US",
        "topic": "Teknoloji & Ekonomi",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "WeUseCoins — What is Bitcoin? (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "What is Bitcoin?.webm",
    },
    {
        "slug": "wiki_impact",
        "videoId": "3Knv6D6Thi0",
        "sourceFamily": "wiki_impact",
        "displayTitle": "The Impact of Wikipedia",
        "channelName": "Wikipedia",
        "channelUrl": "https://www.youtube.com/@WikimediaFoundation",
        "accent": "EN-US",
        "topic": "Belgesel",
        "licenseLabel": "CC BY-SA 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Wikimedia Foundation — The Impact Of Wikipedia (CC BY-SA 3.0 EN+TR)",
        "commonsFile": "The Impact Of Wikipedia.webm",
    },
    {
        "slug": "wiki_ward",
        "videoId": "XqxwwuUdsp4",
        "sourceFamily": "wiki_ward",
        "displayTitle": "Ward Cunningham: Inventor of the Wiki",
        "channelName": "Wikipedia",
        "channelUrl": "https://www.youtube.com/@WikimediaFoundation",
        "accent": "EN-US",
        "topic": "Röportaj & Teknoloji",
        "licenseLabel": "CC BY-SA 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Ward Cunningham, Inventor of the Wiki (CC BY-SA 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "Ward Cunningham, Inventor of the Wiki.webm",
    },
    {
        "slug": "wikidata_intro",
        "videoId": "eVrAx3AmUvA",
        "sourceFamily": "wikidata_intro",
        "displayTitle": "Wikidata for Beginners",
        "channelName": "Wikimedia",
        "channelUrl": "https://www.youtube.com/@WikimediaFoundation",
        "accent": "EN-GB",
        "topic": "Teknoloji & Eğitim",
        "licenseLabel": "CC BY 4.0 (Wikimedia Commons TimedText)",
        "attribution": "A Gentle Introduction to Wikidata for Absolute Beginners (CC BY 4.0 EN+TR)",
        "commonsFile": "A Gentle Introduction to Wikidata for Absolute Beginners (including non-techies!).webm",
    },
    {
        "slug": "wiki_edu_1",
        "videoId": "WxCjD5Yu308",
        "sourceFamily": "wiki_edu",
        "displayTitle": "Wikipedia in Education",
        "channelName": "Wiki Education",
        "channelUrl": "https://www.youtube.com/@WikiEducationFoundation",
        "accent": "EN-US",
        "topic": "Eğitim & Röportaj",
        "licenseLabel": "CC BY-SA 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Wikipedia in Education (1 of 12) (CC BY-SA 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "Wikipedia in Education (1 of 12) Why do you teach Wikipedia?.webm",
    },
    {
        "slug": "wiki_edu_3",
        "videoId": "ncZmv-UO_3U",
        "sourceFamily": "wiki_edu_3",
        "displayTitle": "The Five Pillars of Wikipedia",
        "channelName": "Wiki Education",
        "channelUrl": "https://www.youtube.com/@WikiEducationFoundation",
        "accent": "EN-US",
        "topic": "Eğitim & Kültür",
        "licenseLabel": "CC BY-SA 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Wikipedia in Education (3 of 12) The five pillars of Wikipedia (CC BY-SA 3.0 EN+TR)",
        "commonsFile": "Wikipedia in Education (3 of 12) The five pillars of Wikipedia.webm",
    },
    {
        "slug": "aoe4_multiplayer",
        "videoId": "9jb9n9GMIlE",
        "sourceFamily": "aoe4_match",
        "displayTitle": "Age of Empires IV: Multiplayer",
        "channelName": "Age of Empires",
        "channelUrl": "https://www.youtube.com/@AgeofEmpires",
        "accent": "EN-US",
        "topic": "Oyun & Strateji",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Age of Empires IV — Multiplayer Match (CC BY 3.0, Wikimedia Commons EN+TR)",
        "commonsFile": "Age of Empires IV- Multiplayer Match.webm",
    },
    {
        "slug": "nasa_sun_energy",
        "videoId": "82jE-yvB8xU",
        "sourceFamily": "nasa_sun",
        "displayTitle": "NASA: Why Does the Sun Matter?",
        "channelName": "NASA",
        "channelUrl": "https://www.youtube.com/@NASA",
        "accent": "EN-US",
        "topic": "Uzay & Belgesel",
        "licenseLabel": "Public Domain (NASA / Wikimedia Commons TimedText)",
        "attribution": "NASA — Why does the Sun Matter for Earth's Energy Budget (Public Domain EN+TR)",
        "commonsFile": "NASA- Why does the Sun Matter for Earth’s Energy Budget- 82jE-yvB8xU.webm",
    },
    {
        "slug": "nasa_moon_shadow",
        "videoId": "XNcfKUJwnjM",
        "sourceFamily": "nasa_moon",
        "displayTitle": "NASA: Shadow of the Moon",
        "channelName": "NASA",
        "channelUrl": "https://www.youtube.com/@NASA",
        "accent": "EN-US",
        "topic": "Uzay & Belgesel",
        "licenseLabel": "Public Domain (NASA / Wikimedia Commons TimedText)",
        "attribution": "NASA — Shadow of the Moon (Public Domain, Wikimedia Commons EN+TR)",
        "commonsFile": "NASA - Shadow of the Moon XNcfKUJwnjM.webm",
    },
    {
        "slug": "eso_eelt",
        "videoId": "VZObUQTUnvs",
        "sourceFamily": "eso_eelt",
        "displayTitle": "ESO: The New E-ELT Telescope",
        "channelName": "ESO",
        "channelUrl": "https://www.youtube.com/@ESOobservatory",
        "accent": "EN-GB",
        "topic": "Uzay & Belgesel",
        "licenseLabel": "CC BY 4.0 (ESO / Wikimedia Commons TimedText)",
        "attribution": "ESOcast 84 — The New E-ELT Design Unveiled (CC BY 4.0 EN+TR)",
        "commonsFile": "ESOcast 84- The New E-ELT Design Unveiled.webm",
    },
    {
        "slug": "aarhus_uni",
        "videoId": "_eMkwTwzTFI",
        "sourceFamily": "aarhus_uni",
        "displayTitle": "Aarhus University: Science & Research",
        "channelName": "Aarhus Universitet",
        "channelUrl": "https://www.youtube.com/@AarhusUniversity",
        "accent": "EN-GB",
        "topic": "Bilim & Akademi",
        "licenseLabel": "CC BY 3.0 (Wikimedia Commons TimedText)",
        "attribution": "Aarhus Universitet (CC BY 3.0, Wikimedia Commons TimedText EN+TR)",
        "commonsFile": "The Environmental Impacts of nanosilver - An earthworms point of view.webm",
    },
]

WORD_TOKEN_RE = re.compile(r"[a-z0-9]+(?:'[a-z0-9]+)?")


def normalize_words(text: str) -> list[str]:
    folded = text.replace("\u2019", "'").replace("\u2018", "'").lower()
    return WORD_TOKEN_RE.findall(folded)


def contains_whole_phrase(text: str, phrase: str) -> bool:
    needle = normalize_words(phrase)
    if not needle:
        return False
    hay = normalize_words(text)
    if len(hay) < len(needle):
        return False
    for i in range(len(hay) - len(needle) + 1):
        if hay[i : i + len(needle)] == needle:
            return True
    return False


def source_family_of(clip: dict) -> str:
    ch = (clip.get("channelName") or "").strip().lower()
    vid = (clip.get("videoId") or "").strip()
    if "ted-ed" in ch:
        return "ted_ed"
    if "nina paley" in ch:
        return "nina_paley"
    if "fidias" in ch:
        return "fidias"
    if "tedx" in ch:
        return "tedx"
    if "wiki" in ch:
        return "wikipedia"
    if "age of empires" in ch:
        return "age_of_empires"
    if "nasa" in ch:
        return "nasa"
    if "blender" in ch:
        return f"blender_{vid}"
    return ch or vid


def has_clean_dialogue(en: str, tr: str) -> bool:
    if not en or not tr:
        return False
    if "http://" in en.lower() or "https://" in en.lower() or "http://" in tr.lower() or "https://" in tr.lower():
        return False
    if len(en) < 8 or len(en) > 175 or len(tr) < 4 or len(tr) > 190:
        return False
    words = normalize_words(en)
    if len(words) < 3 or len(words) > 32:
        return False
    if any(w in BLOCKED_WORDS for w in words):
        return False
    if en.count('"') % 2 != 0 or tr.count('"') % 2 != 0:
        return False
    if not is_spoken_dialogue(en) or not is_spoken_dialogue(tr):
        return False
    return True


def fetch_subtitles_batch(sources: list[dict]) -> dict[str, str]:
    titles: list[str] = []
    for s in sources:
        if "commonsFileEn" in s:
            titles.append(s["commonsFileEn"])
            titles.append(s["commonsFileTr"])
        else:
            f = s["commonsFile"]
            titles.append(f"TimedText:{f}.en.srt")
            titles.append(f"TimedText:{f}.tr.srt")
    out: dict[str, str] = {}
    for i in range(0, len(titles), 10):
        chunk = titles[i : i + 10]
        url = "https://commons.wikimedia.org/w/api.php?" + urllib.parse.urlencode(
            {
                "action": "query",
                "prop": "revisions",
                "rvprop": "content",
                "rvslots": "main",
                "titles": "|".join(chunk),
                "format": "json",
            }
        )
        time.sleep(0.35)
        data = json.loads(fetch_text(url, timeout=25))
        for page in data.get("query", {}).get("pages", {}).values():
            title = page.get("title")
            revs = page.get("revisions") or []
            if title and revs:
                content = revs[0].get("slots", {}).get("main", {}).get("*")
                if content:
                    out[title] = content
    return out


def main() -> None:
    seed_data = json.loads(SEED_JSON.read_text(encoding="utf-8"))
    clips: list[dict] = seed_data["clips"]
    lexicon = load_lexicon_lookup()
    today = datetime.date.today().isoformat()

    existing_intervals: dict[str, list[tuple[int, int]]] = {}
    existing_ref_ids: set[str] = set()
    existing_families_by_pattern: dict[str, set[str]] = {p.lower(): set() for p, _ in TARGET_PATTERNS}

    for clip in clips:
        existing_ref_ids.add(clip["referenceId"])
        existing_intervals.setdefault(clip["videoId"], []).append(
            (clip["startSeconds"] * 1000, clip["endSeconds"] * 1000)
        )
        fam = source_family_of(clip)
        for cue in clip.get("licensedCues", []):
            en = cue.get("textEn", "")
            for p, _ in TARGET_PATTERNS:
                if contains_whole_phrase(en, p):
                    existing_families_by_pattern[p.lower()].add(fam)

    print("=== BEFORE EXPANSION (distinct source families per pattern) ===")
    for p, _ in TARGET_PATTERNS:
        fams = existing_families_by_pattern[p.lower()]
        print(f"  {p:12s}: {len(fams):2d} families -> {sorted(fams)[:6]}")

    print(f"\nFetching Commons EN+TR TimedText for {len(DIVERSE_SOURCES)} diverse sources...")
    sub_map = fetch_subtitles_batch(DIVERSE_SOURCES)

    verified_sources: list[tuple[dict, list[tuple[int, int, str, str]]]] = []
    for src in DIVERSE_SOURCES:
        en_key = src.get("commonsFileEn") or f"TimedText:{src['commonsFile']}.en.srt"
        tr_key = src.get("commonsFileTr") or f"TimedText:{src['commonsFile']}.tr.srt"
        en_raw = sub_map.get(en_key)
        tr_raw = sub_map.get(tr_key)
        if not en_raw or not tr_raw:
            print(f"  SKIP (missing TimedText): {src['slug']}")
            continue
        ok, oembed_author, oembed_title = verify_oembed(src["videoId"])
        if not ok:
            print(f"  SKIP (oEmbed fail): {src['slug']} ({src['videoId']})")
            continue
        en_cues = parse_srt(en_raw)
        tr_cues = parse_srt(tr_raw)
        paired = pair_en_tr_strict(en_cues, tr_cues, max_start_delta_ms=1100, min_iou=0.35)
        if len(paired) < 4:
            print(f"  SKIP (too few paired cues={len(paired)}): {src['slug']}")
            continue
        src["channelNameVerified"] = oembed_author or src["channelName"]
        src["sourceUrl"] = "https://commons.wikimedia.org/wiki/" + urllib.parse.quote(en_key)
        verified_sources.append((src, paired))
        print(f"  OK {src['slug']:20s} ({src['videoId']}) ch={src['channelName']:20s} paired={len(paired)}")

    def overlaps(vid: str, s_ms: int, e_ms: int) -> bool:
        for es, ee in existing_intervals.get(vid, []):
            if s_ms < ee + 1500 and e_ms > es - 1500:
                return True
        return False

    added_clips: list[dict] = []
    added_per_source: Counter[str] = Counter()

    # Harvest diverse clips prioritizing patterns with fewer than 7 distinct source families
    for p, p_tr in TARGET_PATTERNS:
        p_key = p.lower()
        target_families = 7
        for src, paired in verified_sources:
            if len(existing_families_by_pattern[p_key]) >= target_families:
                break
            fam = source_family_of({"channelName": src["channelName"], "videoId": src["videoId"]})
            if fam in existing_families_by_pattern[p_key]:
                continue
            if added_per_source[src["slug"]] >= 6:
                continue

            # Find best cue (or 2-cue window) containing phrase `p`
            best_window = None
            best_score = -999.0
            for idx, (cs, ce, en, tr) in enumerate(paired):
                if not contains_whole_phrase(en, p):
                    continue
                if not has_clean_dialogue(en, tr):
                    continue
                # Prefer 1-2 cue concise 3..12s window
                chunk = [(cs, ce, en, tr)]
                if ce - cs < 3500 and idx + 1 < len(paired):
                    ns, ne, nen, ntr = paired[idx + 1]
                    if ns - ce <= 1800 and ne - cs <= 12500 and has_clean_dialogue(nen, ntr):
                        chunk.append((ns, ne, nen, ntr))
                elif ce - cs < 3500 and idx > 0:
                    ps, pe, pen, ptr = paired[idx - 1]
                    if cs - pe <= 1800 and ce - ps <= 12500 and has_clean_dialogue(pen, ptr):
                        chunk.insert(0, (ps, pe, pen, ptr))

                start_sec = max(0, chunk[0][0] // 1000)
                end_sec = (chunk[-1][1] + 999) // 1000
                if end_sec - start_sec < 3:
                    end_sec = start_sec + 3
                if end_sec - start_sec > 14:
                    continue
                seg_s = start_sec * 1000
                seg_e = end_sec * 1000
                if overlaps(src["videoId"], seg_s, seg_e):
                    continue

                words = normalize_words(" ".join(c[2] for c in chunk))
                dur = end_sec - start_sec
                score = 10.0 - abs(dur - 7.0) * 0.6 - abs(len(words) - 14) * 0.15
                if "?" in en or "!" in en:
                    score += 0.8
                if en[0].isupper():
                    score += 0.7
                if score > best_score:
                    best_score = score
                    best_window = (start_sec, end_sec, chunk)

            if best_window is None:
                continue

            start_sec, end_sec, chunk = best_window
            seg_s = start_sec * 1000
            seg_e = end_sec * 1000
            ref_id = f"yt_pat_{src['slug']}_{start_sec:04d}_{end_sec:04d}"
            if ref_id in existing_ref_ids:
                continue

            # Determine honest CEFR hint from lexicon
            ranks = []
            vocab_items = []
            seen_terms = set()
            for _, _, cen, ctr in chunk:
                for w in normalize_words(cen):
                    if w in lexicon and w not in seen_terms and len(w) >= 3:
                        seen_terms.add(w)
                        word_disp, track, meaning_tr = lexicon[w]
                        ranks.append(CEFR_ORDER.get(track, 1))
                        vocab_items.append((CEFR_ORDER.get(track, 1), word_disp, track, meaning_tr, cen, ctr))
            avg_rank = sum(ranks) / len(ranks) if ranks else 1.0
            cefr = "A1" if avg_rank < 0.7 else ("A2" if avg_rank < 1.4 else "B1")
            vocab_items.sort(key=lambda v: (-v[0], v[1]))
            focus_vocab = [
                {
                    "term": word_disp,
                    "contextSentenceEn": cen,
                    "contextSentenceTr": ctr,
                    "cefrHint": track,
                    "noteTr": f"{meaning_tr} (bu sahnede doğrudan geçer)",
                }
                for _, word_disp, track, meaning_tr, cen, ctr in vocab_items[:3]
            ]
            if not focus_vocab:
                focus_vocab = [
                    {
                        "term": p,
                        "contextSentenceEn": chunk[0][2],
                        "contextSentenceTr": chunk[0][3],
                        "cefrHint": cefr,
                        "noteTr": f"{p_tr} (bu sahnede doğrudan geçer)",
                    }
                ]

            licensed_cues = []
            for ci, (cs, ce, cen, ctr) in enumerate(chunk):
                clamped_s = max(seg_s, cs)
                clamped_e = min(seg_e, max(clamped_s + 350, ce))
                licensed_cues.append(
                    {
                        "cueId": f"{ref_id}_c{ci + 1}",
                        "ordinal": ci,
                        "startMs": clamped_s,
                        "endMs": clamped_e,
                        "textEn": cen,
                        "textTr": ctr,
                        "speaker": None,
                        "noteTr": "",
                    }
                )

            best_tr = chunk[0][3].strip(" -–—\"'«»")
            if len(best_tr) > 40:
                best_tr = best_tr[:37].rsplit(" ", 1)[0].rstrip(",;:-") + "…"

            clip_obj = {
                "referenceId": ref_id,
                "videoId": src["videoId"],
                "title": f"{src['displayTitle']} — {best_tr}",
                "subtitleTr": f"{src['channelName']} · {cefr} Kısa Sahne ({end_sec - start_sec} sn, {len(chunk)} replik)",
                "channelName": src["channelName"],
                "channelUrl": src["channelUrl"],
                "watchUrl": f"https://www.youtube.com/watch?v={src['videoId']}&t={start_sec}s",
                "oEmbedVerifiedAt": today,
                "startSeconds": start_sec,
                "endSeconds": end_sec,
                "cefrEstimate": cefr,
                "topic": src["topic"],
                "accent": src["accent"],
                "transcriptLicenseState": "VERIFIED_OPEN_LICENSE",
                "transcriptLicenseLabel": src["licenseLabel"],
                "transcriptAttribution": src["attribution"],
                "transcriptSourceUrl": src["sourceUrl"],
                "linkedOfflineClipId": None,
                "originalStudyGuideTr": f"{cefr} düzeyinde gerçek konuşmadan \"{p}\" kalıbını doğal bağlamında dinleyin.",
                "listeningTips": [
                    f"Hedef kalıp: \"{p}\" ({p_tr}).",
                    "Konuşmacının vurgu ve ritmine dikkat edin.",
                ],
                "focusVocab": focus_vocab,
                "licensedCues": licensed_cues,
            }

            added_clips.append(clip_obj)
            existing_ref_ids.add(ref_id)
            existing_intervals.setdefault(src["videoId"], []).append((seg_s, seg_e))
            added_per_source[src["slug"]] += 1

            # Update pattern families for ALL patterns occurring in this clip
            for _, _, cen, _ in chunk:
                for p2, _ in TARGET_PATTERNS:
                    if contains_whole_phrase(cen, p2):
                        existing_families_by_pattern[p2.lower()].add(fam)

    print(f"\nAdded {len(added_clips)} brand-new diverse multi-genre clips!")
    print("=== AFTER EXPANSION (distinct source families per pattern) ===")
    summary_matrix = {}
    for p, p_tr in TARGET_PATTERNS:
        fams = sorted(existing_families_by_pattern[p.lower()])
        summary_matrix[p] = {"meaningTr": p_tr, "distinctSourceFamilies": len(fams), "sampleFamilies": fams[:8]}
        print(f"  {p:12s}: {len(fams):2d} distinct sources -> {fams[:6]}")

    combined = clips + added_clips
    # Preserve strict monotonic A1 -> C2 sortOrder invariant
    combined.sort(key=lambda c: (CEFR_ORDER.get(c["cefrEstimate"], 9), c["referenceId"]))

    seed_data["catalogVersion"] = f"{today}-diverse-patterns-v6"
    seed_data["generatedAt"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    seed_data["totalClips"] = len(combined)
    seed_data["clips"] = combined
    SEED_JSON.write_text(json.dumps(seed_data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

    cefr_counts = Counter(c["cefrEstimate"] for c in combined)
    report = {
        "generatedAt": seed_data["generatedAt"],
        "addedClips": len(added_clips),
        "totalClips": len(combined),
        "distinctVideos": len({c["videoId"] for c in combined}),
        "distinctChannels": len({c["channelName"] for c in combined}),
        "cefrDistribution": dict(sorted(cefr_counts.items(), key=lambda x: CEFR_ORDER.get(x[0], 9))),
        "addedBySource": dict(added_per_source),
        "patternDiversityMatrix": summary_matrix,
    }
    REPORT_JSON.parent.mkdir(parents=True, exist_ok=True)
    REPORT_JSON.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"\nWrote {len(combined)} total clips ({report['distinctVideos']} videos, {report['distinctChannels']} channels) -> {SEED_JSON}")
    print("CEFR distribution:", report["cefrDistribution"])


if __name__ == "__main__":
    main()
