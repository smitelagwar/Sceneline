#!/usr/bin/env python3
"""
Discovers and live-verifies a broad, multi-category pool of embeddable English YouTube videos
(movies, TV series, animations, games, documentaries, YouTubers/vlogs, interviews/podcasts,
A1-A2 everyday English, and Shorts) using official YouTube Atom feeds + YouTube oEmbed HTTP 200
embeddability checks.
"""

from __future__ import annotations

import concurrent.futures
import json
import re
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from dataclasses import dataclass, asdict
from datetime import datetime, timezone
from pathlib import Path

HEADERS = {
    "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
    "Accept-Language": "en-US,en;q=0.9",
}

CHANNEL_ID_RE = re.compile(r'"externalId":"(UC[A-Za-z0-9_-]{22})"')
BROWSE_ID_RE = re.compile(r'"browseId":"(UC[A-Za-z0-9_-]{22})"')
RSS_LINK_RE = re.compile(r'feeds/videos\.xml\?channel_id=(UC[A-Za-z0-9_-]{22})')
VIDEO_ID_RE = re.compile(r'^[A-Za-z0-9_-]{11}$')


@dataclass(frozen=True)
class ChannelSpec:
    handle: str
    display_name: str
    category: str
    category_tr: str
    cefr_range: str
    accent: str
    channel_id: str | None = None
    max_videos: int = 10


CHANNELS: list[ChannelSpec] = [
    # 1. Movies & Short Films
    ChannelSpec("@Movieclips", "Rotten Tomatoes Movieclips", "movies_clips", "Film Kesitleri", "A2-B2", "EN-US", "UC3gNmTGu-TTbFPpfSs5kNkg", 15),
    ChannelSpec("@Omeleto", "Omeleto Short Films", "movies_clips", "Kısa Filmler", "A2-B2", "EN-US", "UCTMt7iMWa7jy0fNXIktwyLA", 15),
    ChannelSpec("@watchdust", "DUST Sci-Fi Short Films", "movies_clips", "Bilim Kurgu Kısa Filmler", "B1-B2", "EN-US", "UC70jgbudANvHe_Bn1PLmPQA", 12),
    ChannelSpec("@UniversalPictures", "Universal Pictures", "movies_clips", "Film Fragman & Kesitleri", "A2-B1", "EN-US", None, 12),
    ChannelSpec("@SonyPictures", "Sony Pictures", "movies_clips", "Film Fragman & Kesitleri", "A2-B1", "EN-US", None, 12),
    ChannelSpec("@ParamountPictures", "Paramount Pictures", "movies_clips", "Film Fragman & Kesitleri", "A2-B1", "EN-US", None, 12),
    ChannelSpec("@A24", "A24", "movies_clips", "Bağımsız Sinema", "B1-B2", "EN-US", None, 12),
    ChannelSpec("@wbpictures", "Warner Bros. Pictures", "movies_clips", "Film Fragman & Kesitleri", "A2-B1", "EN-US", None, 12),
    ChannelSpec("@LionsgateMovies", "Lionsgate Movies", "movies_clips", "Film Kesitleri", "A2-B1", "EN-US", None, 12),

    # 2. TV Series & Sitcoms
    ChannelSpec("@TheOffice", "The Office", "tv_series", "Diziler & Sitcom", "A2-B1", "EN-US", None, 15),
    ChannelSpec("@NBCBrooklyn99", "Brooklyn Nine-Nine", "tv_series", "Diziler & Sitcom", "A2-B1", "EN-US", None, 15),
    ChannelSpec("@friends", "Friends", "tv_series", "Diziler & Sitcom", "A1-B1", "EN-US", None, 15),
    ChannelSpec("@parksandrecreation", "Parks and Recreation", "tv_series", "Diziler & Sitcom", "A2-B1", "EN-US", None, 12),
    ChannelSpec("@netflix", "Netflix", "tv_series", "Diziler & Filmler", "A2-B2", "EN-US", "UCWOA1nsBx0Snuiv3F84NBjw", 12),
    ChannelSpec("@BBC", "BBC", "tv_series", "İngiliz Dizileri & TV", "A2-B2", "EN-GB", None, 12),
    ChannelSpec("@peacock", "Peacock", "tv_series", "Diziler & Sitcom", "A2-B1", "EN-US", None, 12),
    ChannelSpec("@ComedyCentral", "Comedy Central", "tv_series", "Komedi & Stand-Up", "B1-B2", "EN-US", None, 12),
    ChannelSpec("@HBO", "HBO", "tv_series", "Diziler", "B1-B2", "EN-US", None, 12),

    # 3. Animations & Cartoons (including pure A1 everyday dialogue!)
    ChannelSpec("@BlueyOfficialChannel", "Bluey Official", "animations", "Animasyon (A1 Günlük Dil)", "A1-A2", "EN-AU", None, 15),
    ChannelSpec("@PeppaPigOfficial", "Peppa Pig Official", "animations", "Animasyon (Saf A1)", "A1", "EN-GB", None, 15),
    ChannelSpec("@SesameStreet", "Sesame Street", "animations", "A1 Günlük Kelimeler & Kukla", "A1", "EN-US", None, 15),
    ChannelSpec("@pixar", "Pixar", "animations", "Animasyon Filmler", "A1-A2", "EN-US", "UC_IRYSp4auq7hKLvziWVH6w", 12),
    ChannelSpec("@DreamWorksTV", "DreamWorksTV", "animations", "Animasyon Filmler", "A1-B1", "EN-US", None, 12),
    ChannelSpec("@BlenderStudio", "Blender Studio", "animations", "Açık Lisanslı Animasyon", "A2-B1", "EN-GB", "UCbbDWMccTJCL0WmbMHNLZIw", 12),
    ChannelSpec("@cartoonnetwork", "Cartoon Network", "animations", "Çizgi Film", "A1-A2", "EN-US", None, 12),
    ChannelSpec("@kurzgesagt", "Kurzgesagt – In a Nutshell", "animations", "Bilim Animasyonu", "B1-B2", "EN-GB", "UCsXVk37bltHxD1rDPwtNM8Q", 12),
    ChannelSpec("@TEDEd", "TED-Ed", "animations", "Eğitici Animasyon", "A2-B2", "EN-US", "UCsooa4yRKGN_zEE8iknghZA", 12),
    ChannelSpec("@SimonsCat", "Simon's Cat", "animations", "Kısa Animasyon", "A1", "EN-GB", None, 10),
    ChannelSpec("@OverSimplified", "OverSimplified", "animations", "Tarih Animasyonu", "A2-B1", "EN-US", None, 10),

    # 4. Games, Cutscenes & Gaming YouTubers
    ChannelSpec("@IGN", "IGN", "games", "Oyun & İnceleme", "A2-B2", "EN-US", None, 12),
    ChannelSpec("@PlayStation", "PlayStation", "games", "Oyun Hikâye & Fragman", "A2-B1", "EN-US", "UC-2Y8dQb0S6DtpxNgAKoJKA", 12),
    ChannelSpec("@xbox", "Xbox", "games", "Oyun Hikâye & Fragman", "A2-B1", "EN-US", None, 12),
    ChannelSpec("@markiplier", "Markiplier", "games", "Oyun YouTuber", "A2-B1", "EN-US", "UC7_YxT-KID8kRbqZo7MyscQ", 12),
    ChannelSpec("@jacksepticeye", "jacksepticeye", "games", "Oyun YouTuber", "A2-B1", "EN-IE", None, 12),
    ChannelSpec("@PewDiePie", "PewDiePie", "games", "Oyun & Vlog YouTuber", "A2-B1", "EN-GB", None, 12),
    ChannelSpec("@GameSpot", "GameSpot", "games", "Oyun İnceleme & Hikâye", "A2-B2", "EN-US", None, 12),
    ChannelSpec("@Nintendo", "Nintendo", "games", "Oyun (A1-A2 Diyalog)", "A1-A2", "EN-US", None, 12),

    # 5. Documentaries, Nature, History & Science
    ChannelSpec("@bbcearth", "BBC Earth", "documentaries", "Doğa Belgeseli", "A2-B2", "EN-GB", "UCwmZiChSryoWQCZMIQezgTg", 15),
    ChannelSpec("@NatGeo", "National Geographic", "documentaries", "Belgesel", "A2-B2", "EN-US", "UCpVm7bg6pXKo1Pr6k5kxG9A", 15),
    ChannelSpec("@DWDocumentary", "DW Documentary", "documentaries", "Belgesel", "B1-B2", "EN-GB", "UCW39zufffsuGgpLHVGSA9EA", 12),
    ChannelSpec("@FreeDocumentary", "Free Documentary", "documentaries", "Belgesel", "B1-B2", "EN-US", None, 12),
    ChannelSpec("@Vox", "Vox", "documentaries", "Mini Belgesel & Kültür", "B1-B2", "EN-US", "UCLXo7UDZvByw2ixzpQCufnA", 12),
    ChannelSpec("@veritasium", "Veritasium", "documentaries", "Bilim Belgeseli", "B1-B2", "EN-US", "UCHnyfMqiRRG1u-2MsSQLbXA", 12),
    ChannelSpec("@johnnyharris", "Johnny Harris", "documentaries", "Tarih & Coğrafya Belgeseli", "B1-B2", "EN-US", None, 12),
    ChannelSpec("@eons", "PBS Eons", "documentaries", "Bilim & Tarih", "B1-B2", "EN-US", None, 12),
    ChannelSpec("@TomScottGo", "Tom Scott", "documentaries", "Kısa İlginç Belgeseller", "A2-B1", "EN-GB", None, 12),
    ChannelSpec("@HalfAsInteresting", "Half as Interesting", "documentaries", "Kısa Bilgi Belgeseli", "A2-B2", "EN-US", None, 12),
    ChannelSpec("@crashcourse", "CrashCourse", "documentaries", "Eğitim & Bilim", "B1-B2", "EN-US", None, 12),

    # 6. YouTubers, Vlogs, Challenges & Tech
    ChannelSpec("@MrBeast", "MrBeast", "youtubers_vlogs", "YouTuber & Challenge (A1-A2)", "A1-A2", "EN-US", "UCX6OQ3DkcsbYNE6H8uQQuVA", 15),
    ChannelSpec("@ryan", "Ryan Trahan", "youtubers_vlogs", "YouTuber & Günlük Vlog", "A1-A2", "EN-US", "UCnmGIkw-KdI0W5siakKPKog", 15),
    ChannelSpec("@YesTheory", "Yes Theory", "youtubers_vlogs", "Seyahat & Gerçek Sohbet", "A2-B1", "EN-US", "UCvK4bOhULCpmLabd2pDMtnA", 12),
    ChannelSpec("@MarkRober", "Mark Rober", "youtubers_vlogs", "Bilim & Mühendislik YouTuber", "A2-B1", "EN-US", "UCY1kMZp36IQSyNx_9h4mpCg", 12),
    ChannelSpec("@mkbhd", "Marques Brownlee (MKBHD)", "youtubers_vlogs", "Teknoloji YouTuber", "B1-B2", "EN-US", "UCBJycsmduvYEL83R_U4JriQ", 12),
    ChannelSpec("@dudeperfect", "Dude Perfect", "youtubers_vlogs", "Eğlence & Spor YouTuber", "A1-A2", "EN-US", None, 12),
    ChannelSpec("@aliabdaal", "Ali Abdaal", "youtubers_vlogs", "Verimlilik & Yaşam", "A2-B2", "EN-GB", None, 12),
    ChannelSpec("@NickDiGiovanni", "Nick DiGiovanni", "youtubers_vlogs", "Yemek & Günlük Kelimeler (A1-A2)", "A1-A2", "EN-US", None, 12),
    ChannelSpec("@NasDaily", "Nas Daily", "youtubers_vlogs", "Kısa Kültür Hikâyeleri (A1-A2)", "A1-A2", "EN-US", None, 12),
    ChannelSpec("@GoodMythicalMorning", "Good Mythical Morning", "youtubers_vlogs", "Günlük Sohbet & Eğlence", "A2-B1", "EN-US", None, 12),

    # 7. Interviews, Talk Shows & Podcasts
    ChannelSpec("@FirstWeFeast", "First We Feast (Hot Ones)", "interviews_podcasts", "Röportaj & Sohbet", "A2-B2", "EN-US", None, 12),
    ChannelSpec("@WIRED", "WIRED", "interviews_podcasts", "Röportaj & Uzman Cevapları", "A2-B2", "EN-US", "UCftwRNsjfRo08xYE31tkiyw", 12),
    ChannelSpec("@VanityFair", "Vanity Fair", "interviews_podcasts", "Oyuncu Röportajları", "A2-B2", "EN-US", None, 12),
    ChannelSpec("@ArchDigest", "Architectural Digest", "interviews_podcasts", "Ev Turları (A1-A2 Eşya/Oda)", "A1-B1", "EN-US", None, 12),
    ChannelSpec("@fallontonight", "The Tonight Show", "interviews_podcasts", "Talk Show & Sohbet", "A2-B1", "EN-US", None, 12),
    ChannelSpec("@jubilee", "Jubilee", "interviews_podcasts", "Sosyal Sohbet & Tartışma", "A2-B2", "EN-US", None, 12),
    ChannelSpec("@TED", "TED", "interviews_podcasts", "Konuşmalar", "B1-C1", "EN-US", None, 12),

    # 8. A1-A2 Everyday English & Storytelling
    ChannelSpec("@bbclearningenglish", "BBC Learning English", "a1_everyday_english", "A1-A2 Günlük İngilizce", "A1-A2", "EN-GB", None, 15),
    ChannelSpec("@EasyEnglishVideos", "Easy English", "a1_everyday_english", "A1 Günlük Diyaloglar", "A1", "EN-US", None, 15),
    ChannelSpec("@EnglishwithLucy", "English with Lucy", "a1_everyday_english", "A1-B1 İngiliz İngilizcesi", "A1-B1", "EN-GB", None, 12),
    ChannelSpec("@SpeakEnglishWithVanessa", "Speak English With Vanessa", "a1_everyday_english", "A1-A2 Gerçek Hayat İngilizcesi", "A1-A2", "EN-US", None, 12),
    ChannelSpec("@rachelsenglish", "Rachel's English", "a1_everyday_english", "A1-B1 Telaffuz & Günlük Dil", "A1-B1", "EN-US", None, 12),
    ChannelSpec("@StorylineOnline", "Storyline Online", "a1_everyday_english", "Ünlülerden A1 Hikâye Okuma", "A1-A2", "EN-US", None, 12),
    ChannelSpec("@LearnEnglishWithTVSeries", "Learn English With TV Series", "a1_everyday_english", "Dizi & Filmle İngilizce", "A1-B1", "EN-US", None, 12),
    ChannelSpec("@englishwithgreg", "English with Greg", "a1_everyday_english", "A1-A2 İngiliz İngilizcesi", "A1-A2", "EN-GB", None, 12),

    # 9. Shorts-focused Everyday English / Life / Comedy Creators
    ChannelSpec("@ZachKing", "Zach King", "shorts_creators", "Shorts & Kısa Hikâye (A1)", "A1-A2", "EN-US", None, 15),
    ChannelSpec("@MaxKlymenko", "Max Klymenko", "shorts_creators", "Shorts & Sokak Röportajı (A1-B1)", "A1-B1", "EN-GB", None, 15),
    ChannelSpec("@LukeDavidson", "Luke Davidson", "shorts_creators", "Shorts & Günlük Komedi (A1)", "A1-A2", "EN-US", None, 15),
    ChannelSpec("@smosh", "Smosh", "shorts_creators", "Kısa Skeç & Komedi", "A2-B1", "EN-US", None, 15),
]


def fetch_text(url: str, timeout: int = 10) -> str | None:
    try:
        req = urllib.request.Request(url, headers=HEADERS)
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            if resp.status != 200:
                return None
            return resp.read().decode("utf-8", errors="ignore")
    except Exception:
        return None


def resolve_channel_id(spec: ChannelSpec) -> str | None:
    if spec.channel_id:
        # Verify RSS actually exists for pre-supplied channel_id
        rss_test = fetch_text(f"https://www.youtube.com/feeds/videos.xml?channel_id={spec.channel_id}", timeout=8)
        if rss_test and "<entry>" in rss_test:
            return spec.channel_id
    handle_clean = spec.handle.lstrip("@")
    html = fetch_text(f"https://www.youtube.com/@{handle_clean}", timeout=10)
    if not html:
        return None
    for regex in (RSS_LINK_RE, CHANNEL_ID_RE, BROWSE_ID_RE):
        match = regex.search(html)
        if match:
            cid = match.group(1)
            rss_test = fetch_text(f"https://www.youtube.com/feeds/videos.xml?channel_id={cid}", timeout=8)
            if rss_test and "<entry>" in rss_test:
                return cid
    return None


def is_mostly_latin(title: str) -> bool:
    letters = [ch for ch in title if ch.isalpha()]
    if not letters:
        return False
    latin = sum(1 for ch in letters if ord(ch) < 0x0250)
    return (latin / len(letters)) >= 0.85


def fetch_channel_entries(spec: ChannelSpec) -> tuple[ChannelSpec, str | None, list[dict]]:
    cid = resolve_channel_id(spec)
    if not cid:
        return spec, None, []
    xml_text = fetch_text(f"https://www.youtube.com/feeds/videos.xml?channel_id={cid}", timeout=10)
    if not xml_text:
        return spec, cid, []
    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError:
        return spec, cid, []

    ns = {
        "atom": "http://www.w3.org/2005/Atom",
        "yt": "http://www.youtube.com/xml/schemas/2015",
        "media": "http://search.yahoo.com/mrss/",
    }
    channel_title = (root.findtext("atom:title", default=spec.display_name, namespaces=ns) or spec.display_name).strip()
    entries = []
    for entry in root.findall("atom:entry", ns)[: spec.max_videos]:
        vid = (entry.findtext("yt:videoId", default="", namespaces=ns) or "").strip()
        if not VIDEO_ID_RE.match(vid):
            continue
        title = (entry.findtext("atom:title", default="", namespaces=ns) or "").strip()
        if not title or not is_mostly_latin(title):
            continue
        title_lower = title.lower()
        # Exclude 24/7 or active livestreams since they cannot be clipped to fixed start/end seconds
        if "🔴 live" in title_lower or "live:" in title_lower or "24/7" in title_lower or "livestream" in title_lower:
            continue
        published = (entry.findtext("atom:published", default="", namespaces=ns) or "").strip()
        link_el = entry.find("atom:link", ns)
        href = link_el.attrib.get("href", "") if link_el is not None else ""
        is_short = "/shorts/" in href or "#shorts" in title.lower() or "#short" in title.lower()
        entries.append(
            {
                "videoId": vid,
                "rssTitle": title,
                "channelName": channel_title,
                "channelId": cid,
                "channelHandle": spec.handle,
                "category": "shorts" if is_short and spec.category == "shorts_creators" else spec.category,
                "categoryTr": "YouTube Shorts" if is_short else spec.category_tr,
                "cefrRange": spec.cefr_range,
                "accent": spec.accent,
                "isShort": is_short,
                "publishedAt": published,
                "watchUrl": f"https://www.youtube.com/watch?v={vid}",
                "shortsUrl": f"https://www.youtube.com/shorts/{vid}" if is_short else None,
            }
        )
    return spec, cid, entries


def verify_oembed(item: dict) -> dict | None:
    vid = item["videoId"]
    oembed_url = (
        "https://www.youtube.com/oembed?url="
        + urllib.parse.quote(f"https://www.youtube.com/watch?v={vid}", safe="")
        + "&format=json"
    )
    try:
        req = urllib.request.Request(oembed_url, headers=HEADERS)
        with urllib.request.urlopen(req, timeout=8) as resp:
            if resp.status != 200:
                return None
            data = json.loads(resp.read().decode("utf-8", errors="ignore"))
            verified = dict(item)
            verified["title"] = (data.get("title") or item["rssTitle"]).strip()
            verified["authorName"] = (data.get("author_name") or item["channelName"]).strip()
            verified["authorUrl"] = data.get("author_url")
            verified["thumbnailUrl"] = data.get("thumbnail_url")
            verified["embedVerifiedHttp200"] = True
            verified.pop("rssTitle", None)
            return verified
    except Exception:
        return None


def main() -> None:
    t0 = time.time()
    print(f"Resolving and scanning {len(CHANNELS)} YouTube channels...")

    raw_items: list[dict] = []
    resolved_channels = 0
    failed_channels: list[str] = []

    with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
        futures = [pool.submit(fetch_channel_entries, spec) for spec in CHANNELS]
        for fut in concurrent.futures.as_completed(futures):
            spec, cid, entries = fut.result()
            if cid and entries:
                resolved_channels += 1
                raw_items.extend(entries)
            else:
                failed_channels.append(f"{spec.display_name} ({spec.handle})")

    # Deduplicate by videoId
    deduped: dict[str, dict] = {}
    for item in raw_items:
        deduped.setdefault(item["videoId"], item)

    candidates = list(deduped.values())
    print(f"Fetched {len(candidates)} unique candidates from {resolved_channels}/{len(CHANNELS)} channels. Verifying oEmbed HTTP 200...")

    verified_videos: list[dict] = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=24) as pool:
        for res in pool.map(verify_oembed, candidates):
            if res is not None:
                verified_videos.append(res)

    # Stable sort by category, A1 friendliness, channel, publishedAt desc
    cat_order = {
        "a1_everyday_english": 0,
        "animations": 1,
        "movies_clips": 2,
        "tv_series": 3,
        "games": 4,
        "documentaries": 5,
        "youtubers_vlogs": 6,
        "interviews_podcasts": 7,
        "shorts": 8,
        "shorts_creators": 8,
    }
    verified_videos.sort(
        key=lambda v: (
            cat_order.get(v["category"], 99),
            v["cefrRange"],
            v["authorName"].lower(),
            v["publishedAt"],
        )
    )

    # Normalize shorts_creators -> shorts for clean reporting
    for v in verified_videos:
        if v["category"] == "shorts_creators":
            v["category"] = "shorts"

    category_counts: dict[str, int] = {}
    cefr_counts: dict[str, int] = {}
    shorts_count = 0
    a1_friendly_count = 0
    unique_channels = set()

    for v in verified_videos:
        category_counts[v["category"]] = category_counts.get(v["category"], 0) + 1
        cefr_counts[v["cefrRange"]] = cefr_counts.get(v["cefrRange"], 0) + 1
        if v["isShort"]:
            shorts_count += 1
        if "A1" in v["cefrRange"]:
            a1_friendly_count += 1
        unique_channels.add(v["channelId"])

    out_dir = Path("docs/content")
    out_dir.mkdir(parents=True, exist_ok=True)

    payload = {
        "schemaVersion": 1,
        "poolVersion": "2026.12.12-youtube-pool-v1",
        "generatedAtUtc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "verificationMethod": "YouTube official Atom feed + live YouTube oEmbed HTTP 200 embeddability check",
        "stats": {
            "totalVerifiedVideos": len(verified_videos),
            "uniqueChannels": len(unique_channels),
            "a1FriendlyVideos": a1_friendly_count,
            "shortsCount": shorts_count,
            "byCategory": category_counts,
            "byCefrRange": cefr_counts,
            "rejectedOrEmbedDisabledCount": len(candidates) - len(verified_videos),
        },
        "videos": verified_videos,
    }

    json_path = out_dir / "youtube_video_pool.v1.json"
    json_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")

    # Build human-readable Markdown index
    cat_labels = {
        "a1_everyday_english": "1. A1–A2 Günlük İngilizce & Hikâye Anlatımı",
        "animations": "2. Animasyonlar & Çizgi Filmler (A1–B2)",
        "movies_clips": "3. Gerçek Filmler, Film Kesitleri & Kısa Filmler",
        "tv_series": "4. Diziler & Sitcom Sahneleri",
        "games": "5. Oyunlar, Hikâye Sahneleri & Oyun YouTuber'ları",
        "documentaries": "6. Belgeseller, Doğa, Tarih & Bilim",
        "youtubers_vlogs": "7. Gerçek YouTuber'lar, Vloglar & Challenge Videoları",
        "interviews_podcasts": "8. Röportajlar, Talk Show & Sohbet",
        "shorts": "9. YouTube Shorts & Kısa Hızlı Replik Videoları",
    }

    md_lines = [
        "# SceneLine — Doğrulanmış Geniş YouTube Video Havuzu (`v1`)",
        "",
        f"- **Oluşturma Tarihi:** {payload['generatedAtUtc']}",
        f"- **Toplam Canlı Doğrulanmış Video:** **{len(verified_videos)} video** (`{len(unique_channels)}` farklı resmî/gerçek kanal)",
        f"- **A1 Dostu / Temel Günlük Dil İçeren:** **{a1_friendly_count} video**",
        f"- **YouTube Shorts / Kısa Format:** **{shorts_count} video**",
        f"- **Doğrulama Yöntemi:** Her video ID resmî YouTube Atom akışından çekilip canlı `youtube.com/oembed` **HTTP 200** (gömülebilirlik) kontrolünden geçirildi (`{len(candidates) - len(verified_videos)}` adet gömme kapalı/erişilemeyen video otomatik elendi).",
        f"- **Makine Okunur Katalog:** `docs/content/youtube_video_pool.v1.json`",
        "",
        "## Kategori Dağılımı",
        "",
        "| Kategori | Video Sayısı |",
        "|---|---:|",
    ]
    for cat_key, cat_label in cat_labels.items():
        md_lines.append(f"| {cat_label} | {category_counts.get(cat_key, 0)} |")

    md_lines.append("")

    for cat_key, cat_label in cat_labels.items():
        group = [v for v in verified_videos if v["category"] == cat_key]
        if not group:
            continue
        md_lines.append(f"## {cat_label} ({len(group)} video)")
        md_lines.append("")
        md_lines.append("| # | Video ID | Kanal | Seviye | Tür | Başlık | Bağlantı |")
        md_lines.append("|---:|---|---|---|---|---|---|")
        for idx, v in enumerate(group, start=1):
            safe_title = v["title"].replace("|", "\\|")
            safe_author = v["authorName"].replace("|", "\\|")
            kind = "Shorts" if v["isShort"] else "Video"
            md_lines.append(
                f"| {idx} | `{v['videoId']}` | {safe_author} | {v['cefrRange']} | {kind} | {safe_title} | {v['watchUrl']} |"
            )
        md_lines.append("")

    md_path = out_dir / "YOUTUBE_VIDEO_POOL.md"
    md_path.write_text("\n".join(md_lines), encoding="utf-8")

    elapsed = time.time() - t0
    print(f"DONE in {elapsed:.1f}s!")
    print(f"Verified videos: {len(verified_videos)} across {len(unique_channels)} channels")
    print(f"A1-friendly: {a1_friendly_count} | Shorts: {shorts_count}")
    print("By category:", json.dumps(category_counts, indent=2))
    if failed_channels:
        print(f"Skipped/unreachable channels ({len(failed_channels)}): {', '.join(failed_channels)}")


if __name__ == "__main__":
    main()
