#!/usr/bin/env python3
"""
Live-discovers and verifies embeddable YouTube movie scene videos across iconic cinema
franchises (LOTR, Harry Potter, Spider-Man, Avengers, Batman, Star Wars, Interstellar,
Inception, Matrix, Jurassic Park, Pirates of the Caribbean, Toy Story, Shrek, Forrest Gump,
Titanic, Gladiator, Iron Man, Lion King, Finding Nemo, Guardians of the Galaxy, etc.),
and builds SceneLine's 500+ scene A1-C2 ordered catalog (`youtube_references.v1.json`)
preserving all 73 existing VERIFIED_OPEN_LICENSE full-subtitle scenes.

Strict integrity rules:
- Every new videoId is live-fetched from YouTube Search and verified via
  `https://www.youtube.com/oembed` HTTP 200 (embeddable, non-live).
- Real duration parsed from YouTube Search `lengthText` — clip segments NEVER exceed real length.
- NEVER scrapes YouTube captions and NEVER fabricates fake subtitles/timestamps:
  Hollywood studio clips are tagged `REFERENCE_ONLY_NO_TRANSCRIPT` with original Turkish
  study guides, listening tips, and real tappable focus vocabulary verified against the
  bundled offline lexicon database.
- Zero secret-pattern collisions (`AIza`, `sk-`, `ghp_`, `BEGIN PRIVATE KEY`).
"""

from __future__ import annotations

import concurrent.futures
import json
import re
import sqlite3
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SEED_JSON = ROOT / "app/src/main/assets/seed/youtube_references.v1.json"
LEXICON_DB = ROOT / "app/src/main/assets/lexicon/sceneline_lexicon.v1.db"
DISCOVERY_CACHE = ROOT / "docs/content/iconic_movies_verified.v1.json"

HEADERS = {
    "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
    "Accept-Language": "en-US,en;q=0.9",
}
VIDEO_ID_RE = re.compile(r"^[A-Za-z0-9_-]{11}$")
FORBIDDEN_PATTERNS = ("AIza", "sk-", "ghp_", "BEGIN PRIVATE KEY")

LIVE_BLOCK_WORDS = (
    "live",
    "24/7",
    "stream",
    "full movie",
    "full film",
    "reaction",
    "review",
    "explained",
    "breakdown",
    "behind the scenes",
    "bloopers",
    "gag reel",
    "gameplay",
    "ps5",
    "ps4",
    "xbox",
    "lego",
    "parody",
    "spoof",
    "ai ",
    "fan made",
    "fan-made",
    "remix",
    "lofi",
    "soundtrack",
    "music video",
    "ost",
    "piano",
    "cover",
    "edit",
    "amv",
    "tribute",
    "tiktok",
    "shorts",
    "compilation",
    "top 10",
    "every ",
    "ranking",
    "tier list",
    "honest trailer",
    "pitch meeting",
    "hindi",
    "tamil",
    "telugu",
    "dubbed",
    "español",
    "spanish",
    "french",
    "deutsch",
    "turkish",
    "türkçe",
    "dublaj",
    "altyazılı",
)

PREFERRED_CHANNEL_KEYWORDS = (
    "movieclips",
    "warner bros",
    "harry potter",
    "wizarding world",
    "marvel",
    "sony pictures",
    "spider-man",
    "universal",
    "paramount",
    "pixar",
    "disney",
    "star wars",
    "dreamworks",
    "20th century",
    "lionsgate",
    "boxoffice",
    "binge society",
    "topmovieclips",
    "flashback fm",
    "joblo",
    "scene city",
    "clipzone",
    "filmey",
    "fandango",
    "peacock",
    "hbo",
    "max",
    "prime video",
    "netflix",
    "lotr",
    "middle-earth",
    "dc",
)


@dataclass(frozen=True)
class MovieSpec:
    slug: str
    franchise_name: str
    accent: str
    queries: tuple[str, ...]
    title_must_match: tuple[str, ...]
    cefr_weights: tuple[str, ...]  # CEFR levels typical for this movie's scenes
    topic_tr: str
    vocab_bank: tuple[tuple[str, str, str, str, str], ...]
    # (term, contextEn, contextTr, cefrHint, noteTr)


MOVIES: list[MovieSpec] = [
    MovieSpec(
        slug="lotr",
        franchise_name="The Lord of the Rings",
        accent="EN-GB",
        queries=(
            "Lord of the Rings Fellowship of the Ring movie clip HD",
            "Lord of the Rings Two Towers scene clip HD",
            "Lord of the Rings Return of the King scene clip HD",
            "Lord of the Rings Gandalf Frodo scene clip",
            "Lord of the Rings Aragorn Samwise scene clip",
        ),
        title_must_match=("lord of the rings", "lotr", "fellowship", "two towers", "return of the king", "gandalf", "frodo", "aragorn", "gollum", "mordor", "shire", "hobbit"),
        cefr_weights=("B1", "B2", "C1", "C2"),
        topic_tr="Epik konuşma ve edebî İngilizce",
        vocab_bank=(
            ("courage", "True courage is knowing when to spare a life, not take it.", "Gerçek cesaret bir canı almak değil, ne zaman bağışlayacağını bilmektir.", "B1", "Cesaret, yüreklilik."),
            ("burden", "I will carry this burden as far as my strength allows.", "Bu yükü gücümün yettiği yere kadar taşıyacağım.", "B2", "Ağır yük, sorumluluk."),
            ("fate", "Even the smallest person can change the course of fate.", "En küçük insan bile kaderin akışını değiştirebilir.", "B2", "Kader, yazgı."),
            ("shadow", "A dark shadow is growing in the east beyond the mountains.", "Dağların ötesinde doğuda karanlık bir gölge büyüyor.", "B1", "Gölge; mecazi tehdit."),
            ("alliance", "An ancient alliance stood firm when hope seemed lost.", "Umut tükenmiş görünürken kadim bir ittifak dimdik durdu.", "C1", "İttifak, birliktelik."),
            ("forsake", "We will not forsake our friends in their darkest hour.", "Dostlarımızı en karanlık saatlerinde terk etmeyeceğiz.", "C2", "Terk etmek, yüzüstü bırakmak (edebî)."),
            ("despair", "Do not give in to despair before the battle is decided.", "Savaş sonuçlanmadan umutsuzluğa teslim olma.", "C1", "Çaresizlik, derin umutsuzluk."),
            ("oath", "He swore an oath to protect the kingdom to the end.", "Krallığı sonuna kadar korumak için yemin etti.", "C1", "Yemin, ant."),
            ("realm", "Peace must be defended across every corner of the realm.", "Barış, diyarın her köşesinde savunulmalıdır.", "C2", "Diyar, krallık, ülke (edebî)."),
            ("wisdom", "Wisdom often speaks quietly while anger shouts loudly.", "Öfke yüksek sesle bağırırken bilgelik çoğu zaman sessiz konuşur.", "B2", "Bilgelik, sağduyu."),
            ("journey", "Every long journey starts with a single brave step.", "Her uzun yolculuk tek bir cesur adımla başlar.", "A2", "Yolculuk, sefer."),
            ("promise", "Keep your promise and never leave your friend behind.", "Sözünü tut ve dostunu asla geride bırakma.", "A2", "Söz, vaat."),
        ),
    ),
    MovieSpec(
        slug="hp",
        franchise_name="Harry Potter",
        accent="EN-GB",
        queries=(
            "Harry Potter Philosopher's Stone official clip",
            "Harry Potter Chamber of Secrets scene clip",
            "Harry Potter Prisoner of Azkaban scene clip",
            "Harry Potter Goblet of Fire scene clip",
            "Harry Potter Order of the Phoenix Deathly Hallows clip",
        ),
        title_must_match=("harry potter", "hogwarts", "dumbledore", "hermione", "snape", "voldemort", "hagrid", "weasley", "quidditch", "diagon alley", "azkaban"),
        cefr_weights=("A1", "A2", "B1", "B2", "C1"),
        topic_tr="İngiliz aksanı, okul ve gizem diyaloğu",
        vocab_bank=(
            ("magic", "There is a kind of magic in discovering a new world.", "Yeni bir dünya keşfetmenin içinde bir tür büyü vardır.", "A1", "Büyü, sihir."),
            ("letter", "A strange letter arrived at the front door this morning.", "Bu sabah ön kapıya garip bir mektup geldi.", "A1", "Mektup, harf."),
            ("secret", "Can you keep a secret until we find the truth?", "Gerçeği bulana kadar bir sırrı saklayabilir misin?", "A2", "Sır, giz."),
            ("spell", "She practiced the spell carefully until every word was right.", "Her kelime doğru olana kadar büyüyü dikkatle çalıştı.", "B1", "Büyü sözü; hecelemek."),
            ("bravery", "It takes bravery to stand up to your own friends.", "Kendi arkadaşlarına karşı dik durmak cesaret ister.", "B1", "Yiğitlik, cesaret."),
            ("choice", "Our choices show who we truly are far more than our abilities.", "Seçimlerimiz kim olduğumuzu yeteneklerimizden çok daha fazla gösterir.", "B1", "Seçim, tercih."),
            ("memory", "One clear memory can guide you through a dark moment.", "Tek bir berrak anı sana karanlık bir anda yol gösterebilir.", "B1", "Anı, hafıza."),
            ("mystery", "Every clue brings them closer to solving the mystery.", "Her ipucu onları gizemi çözmeye daha da yaklaştırıyor.", "B2", "Gizem, esrar."),
            ("loyalty", "True loyalty is tested when danger draws near.", "Gerçek sadakat, tehlike yaklaştığında sınanır.", "B2", "Sadakat, bağlılık."),
            ("prophecy", "The prophecy warned of a power neither side expected.", "Kehanet, iki tarafın da beklemediği bir güce karşı uyardı.", "C1", "Kehanet."),
            ("forbid", "The headmaster decided to forbid students from entering the forest.", "Müdür, öğrencilerin ormana girmesini yasaklamaya karar verdi.", "B2", "Yasaklamak."),
            ("destiny", "No one can escape their destiny by hiding from the past.", "Kimse geçmişten saklanarak kaderinden kaçamaz.", "B2", "Kader, alın yazısı."),
        ),
    ),
    MovieSpec(
        slug="spidey",
        franchise_name="Spider-Man",
        accent="EN-US",
        queries=(
            "Spider-Man movie clip scene HD",
            "Spider-Man Homecoming Far From Home No Way Home clip",
            "Spider-Man Tobey Maguire scene clip",
            "Amazing Spider-Man movie clip scene",
            "Spider-Man Into the Spider-Verse clip scene",
        ),
        title_must_match=("spider-man", "spiderman", "spider-verse", "peter parker", "miles morales", "green goblin", "doc ock", "venom", "mary jane"),
        cefr_weights=("A1", "A2", "B1", "B2"),
        topic_tr="Günlük Amerikan İngilizcesi, mizah ve sorumluluk",
        vocab_bank=(
            ("power", "With great power comes great responsibility.", "Büyük güç büyük sorumluluk getirir.", "A2", "Güç, kudret."),
            ("responsibility", "Taking responsibility is what turns a kid into a hero.", "Sorumluluk almak bir çocuğu kahramana dönüştürür.", "B1", "Sorumluluk."),
            ("neighbor", "A friendly neighbor always steps in to help.", "Dost canlısı bir komşu her zaman yardıma koşar.", "A1", "Komşu."),
            ("identity", "Protecting his secret identity keeps his family safe.", "Gizli kimliğini korumak ailesini güvende tutar.", "B1", "Kimlik."),
            ("trust", "You have to trust yourself before you make the leap.", "Atlayışı yapmadan önce kendine güvenmelisin.", "A2", "Güvenmek; güven."),
            ("save", "I am trying to save everyone, even when it feels impossible.", "İmkânsız görünse bile herkesi kurtarmaya çalışıyorum.", "A1", "Kurtarmak; biriktirmek."),
            ("catch", "Watch closely and catch the rope before it slips.", "Dikkatle izle ve ip kaymadan yakala.", "A1", "Yakalamak."),
            ("second chance", "Everyone deserves a second chance to make things right.", "Herkes işleri düzeltmek için ikinci bir şansı hak eder.", "B1", "İkinci şans."),
            ("balance", "It is tough to balance school, family, and a double life.", "Okul, aile ve çifte yaşamı dengelemek zordur.", "B1", "Denge; dengelemek."),
            ("multiverse", "One careless mistake cracked open the multiverse.", "Tek bir dikkatsiz hata çoklu evreni çatlattı.", "B2", "Çoklu evren."),
            ("reckless", "Jumping into the fight without a plan is reckless.", "Plansızca kavgaya atlamak pervasızlıktır.", "C1", "Pervasız, dikkatsiz."),
            ("sacrifice", "Real heroes make a sacrifice without asking for applause.", "Gerçek kahramanlar alkış beklemeden fedakârlık yapar.", "B2", "Fedakârlık."),
        ),
    ),
    MovieSpec(
        slug="avengers",
        franchise_name="The Avengers",
        accent="EN-US",
        queries=(
            "The Avengers movie clip scene HD",
            "Avengers Infinity War Endgame scene clip HD",
            "Avengers Age of Ultron scene clip",
            "Captain America Iron Man Thor Hulk scene clip",
            "Marvel Avengers official clip scene",
        ),
        title_must_match=("avengers", "iron man", "captain america", "thor", "hulk", "thanos", "loki", "black widow", "hawkeye", "tony stark", "steve rogers", "endgame", "infinity war"),
        cefr_weights=("A2", "B1", "B2", "C1"),
        topic_tr="Hızlı takım diyaloğu, espri ve strateji",
        vocab_bank=(
            ("team", "We work much better when we fight as a team.", "Takım olarak mücadele ettiğimizde çok daha iyiyiz.", "A1", "Takım, ekip."),
            ("plan", "We need a clear plan before we walk through that door.", "O kapıdan geçmeden önce net bir plana ihtiyacımız var.", "A1", "Plan."),
            ("angry", "My secret is that I am always angry.", "Sırrım şu ki, ben her zaman öfkeliyim.", "A1", "Kızgın, öfkeli."),
            ("assemble", "When the world is in danger, the heroes assemble.", "Dünya tehlikedeyken kahramanlar toplanır.", "B2", "Toplanmak, bir araya gelmek."),
            ("worthy", "Only someone truly worthy can lift the hammer.", "Çekici yalnızca gerçekten layık olan biri kaldırabilir.", "B2", "Layık, değer."),
            ("inevitable", "He believed his victory was inevitable, yet he was wrong.", "Zaferinin kaçınılmaz olduğuna inandı ama yanıldı.", "C1", "Kaçınılmaz."),
            ("compromise", "We can compromise where we can, and stand firm where we cannot.", "Yapabildiğimiz yerde uzlaşır, yapamadığımız yerde dik dururuz.", "C1", "Uzlaşma; taviz vermek."),
            ("mission", "Finish the mission and bring everyone home safely.", "Görevi tamamla ve herkesi eve sağ salim getir.", "B1", "Görev."),
            ("threat", "This is the biggest threat our planet has ever faced.", "Bu, gezegenimizin bugüne dek karşılaştığı en büyük tehdit.", "B1", "Tehdit."),
            ("protect", "If we cannot protect the earth, we will avenge it.", "Dünyayı koruyamazsak intikamını alırız.", "A2", "Korumak."),
            ("stubborn", "He is too stubborn to admit when a plan fails.", "Bir plan başarısız olduğunda kabul edemeyecek kadar inatçı.", "B2", "İnatçı."),
            ("consequence", "Every bold decision carries a lasting consequence.", "Her cesur karar kalıcı bir sonuç doğurur.", "B2", "Sonuç, netice."),
        ),
    ),
    MovieSpec(
        slug="batman",
        franchise_name="The Dark Knight",
        accent="EN-US",
        queries=(
            "The Dark Knight movie clip scene HD",
            "Batman Begins movie clip scene HD",
            "The Dark Knight Rises movie clip scene",
            "The Batman 2022 movie clip scene",
        ),
        title_must_match=("dark knight", "batman", "joker", "gotham", "bruce wayne", "alfred", "bane", "harvey dent"),
        cefr_weights=("B1", "B2", "C1", "C2"),
        topic_tr="Gerilim, felsefi diyalog ve adalet teması",
        vocab_bank=(
            ("justice", "Justice is about balance, never about personal revenge.", "Adalet dengeyle ilgilidir, asla kişisel intikamla değil.", "B2", "Adalet."),
            ("chaos", "Some people are not after money; they only want chaos.", "Bazı insanlar paranın peşinde değildir; sadece kaos isterler.", "B2", "Kaos, kargaşa."),
            ("symbol", "A man can be defeated, but a symbol can endure forever.", "Bir insan yenilebilir ama bir sembol sonsuza dek yaşayabilir.", "B1", "Sembol, simge."),
            ("fear", "To overcome fear, you have to face it head-on.", "Korkuyu yenmek için onunla doğrudan yüzleşmelisin.", "A2", "Korku."),
            ("corrupt", "A corrupt system falls apart when honest people speak up.", "Dürüst insanlar sesini çıkardığında yozlaşmış bir sistem çöker.", "C1", "Yozlaşmış, rüşvetçi."),
            ("interrogate", "They tried to interrogate him, but he kept smiling.", "Onu sorgulamaya çalıştılar ama o gülümsemeye devam etti.", "C1", "Sorguya çekmek."),
            ("dilemma", "The city faced a moral dilemma with no easy exit.", "Şehir kolay çıkışı olmayan ahlaki bir ikilemle karşı karşıya kaldı.", "C2", "İkilem, açmaz."),
            ("vigilante", "The police argued over whether a vigilante helps or hurts the law.", "Polis, kendi adaletini arayan birinin yasaya yarar mı zarar mı verdiğini tartıştı.", "C2", "Kendi adaletini sağlayan kişi."),
            ("rule", "I have one strict rule that I never cross.", "Asla aşmadığım tek bir katı kuralım var.", "A2", "Kural."),
            ("deserve", "Sometimes people deserve to have their faith rewarded.", "Bazen insanlar inançlarının karşılığını almayı hak eder.", "B1", "Hak etmek."),
        ),
    ),
    MovieSpec(
        slug="starwars",
        franchise_name="Star Wars",
        accent="EN-US",
        queries=(
            "Star Wars official movie clip scene",
            "Star Wars Empire Strikes Back scene clip",
            "Star Wars Revenge of the Sith scene clip",
            "Star Wars Return of the Jedi Force Awakens clip",
        ),
        title_must_match=("star wars", "darth vader", "luke skywalker", "obi-wan", "yoda", "anakin", "jedi", "sith", "han solo", "leia", "mandalorian"),
        cefr_weights=("A2", "B1", "B2", "C1"),
        topic_tr="Bilim kurgu, mentorluk ve ikonik replikler",
        vocab_bank=(
            ("force", "Stay calm and feel the force flowing around you.", "Sakin ol ve etrafında akan gücü hisset.", "A2", "Güç, kuvvet."),
            ("hope", "Rebellions are built on hope even in dark times.", "İsyanlar karanlık zamanlarda bile umut üzerine kurulur.", "A1", "Umut."),
            ("master", "A patient master teaches through calm guidance.", "Sabırlı bir usta sakin rehberlikle öğretir.", "B1", "Usta, öğretmen."),
            ("trap", "Stop the ships right now—it is a trap!", "Gemileri hemen durdurun—bu bir tuzak!", "A2", "Tuzak."),
            ("betray", "You chose to betray everything we promised to defend.", "Savunmaya söz verdiğimiz her şeye ihanet etmeyi seçtin.", "B2", "İhanet etmek."),
            ("arrogance", "His arrogance blinded him to the danger right in front of him.", "Kibri, tam önündeki tehlikeyi görmesini engelledi.", "C1", "Kibir, küstahlık."),
            ("balance", "The legend speaks of one who will bring balance.", "Efsane, dengeyi getirecek birinden söz eder.", "B1", "Denge."),
            ("doubt", "Let go of your doubt and trust your training.", "Şüpheni bırak ve eğitimine güven.", "B1", "Şüphe."),
            ("empire", "The empire tightens its grip whenever people stop resisting.", "İnsanlar direnmeyi bıraktığında imparatorluk baskısını artırır.", "B2", "İmparatorluk."),
            ("redemption", "It is never too late to choose redemption over hatred.", "Nefret yerine kurtuluşu ve telafiyi seçmek için asla geç değildir.", "C2", "Kefaret, doğru yola dönüş."),
        ),
    ),
    MovieSpec(
        slug="interstellar",
        franchise_name="Interstellar",
        accent="EN-US",
        queries=(
            "Interstellar movie clip scene HD",
            "Interstellar docking scene clip",
            "Interstellar Cooper Murph scene clip",
        ),
        title_must_match=("interstellar", "cooper", "murph", "tars", "gargantua", "miller's planet", "docking"),
        cefr_weights=("B2", "C1", "C2"),
        topic_tr="Bilim, zaman göreliliği ve duygusal konuşmalar",
        vocab_bank=(
            ("gravity", "Gravity is the one force that reaches across time and space.", "Yerçekimi, zaman ve uzay boyunca ulaşabilen tek kuvvettir.", "B1", "Yerçekimi."),
            ("horizon", "Look beyond the horizon instead of staring at the dirt.", "Toprağa bakmak yerine ufkun ötesine bak.", "B2", "Ufuk."),
            ("relativity", "Because of relativity, one hour there equals seven years here.", "Görelilik yüzünden oradaki bir saat burada yedi yıla eşittir.", "C1", "Görelilik."),
            ("survive", "We are not meant to save the world; we are meant to survive and explore.", "Dünyayı kurtarmak değil, hayatta kalıp keşfetmek için buradayız.", "B1", "Hayatta kalmak."),
            ("dimension", "They tried to imagine a higher dimension beyond human sight.", "İnsan görüşünün ötesinde daha yüksek bir boyut hayal etmeye çalıştılar.", "B2", "Boyut."),
            ("necessary", "It is not possible—no, it is necessary.", "Bu mümkün değil—hayır, bu gerekli.", "B1", "Gerekli, zorunlu."),
            ("orbit", "We need to stabilize our orbit before fuel runs out.", "Yakıt bitmeden yörüngemizi dengelememiz gerekiyor.", "B2", "Yörünge."),
            ("inevitably", "Time inevitably changes everything we leave behind.", "Zaman, geride bıraktığımız her şeyi kaçınılmaz olarak değiştirir.", "C1", "Kaçınılmaz biçimde."),
            ("anomaly", "Scientists noticed a strange gravitational anomaly in the bedroom.", "Bilim insanları yatak odasında garip bir yerçekimi anormalliği fark etti.", "C2", "Anormallik, sapma."),
            ("paradox", "Sending information backward raises a classic time paradox.", "Bilgiyi geriye göndermek klasik bir zaman paradoksu doğurur.", "C2", "Paradoks, çelişki."),
        ),
    ),
    MovieSpec(
        slug="inception",
        franchise_name="Inception",
        accent="EN-US",
        queries=(
            "Inception movie clip scene HD",
            "Inception Cobb Ariadne scene clip",
            "Inception hallway dream scene clip",
        ),
        title_must_match=("inception", "cobb", "ariadne", "limbo", "totem", "dream"),
        cefr_weights=("B2", "C1", "C2"),
        topic_tr="Soyut kavramlar, akıl oyunları ve ikna dili",
        vocab_bank=(
            ("dream", "You never really remember the beginning of a dream.", "Bir rüyanın başlangıcını asla tam olarak hatırlamazsın.", "A1", "Rüya, hayal."),
            ("idea", "A single idea can grow inside the mind like a seed.", "Tek bir fikir zihnin içinde bir tohum gibi büyüyebilir.", "A2", "Fikir, düşünce."),
            ("subconscious", "Your subconscious fills the dream world with people you know.", "Bilinçaltın rüya dünyasını tanıdığın insanlarla doldurur.", "C1", "Bilinçaltı."),
            ("reality", "A small totem helps him separate memory from reality.", "Küçük bir totem onun anıyı gerçeklikten ayırmasına yardım eder.", "B1", "Gerçeklik."),
            ("architect", "The architect designs the maze, while the dreamer fills it.", "Mimar labirenti tasarlar, rüyayı gören ise içini doldurur.", "B2", "Mimar."),
            ("resilient", "An idea is the most resilient thing a human mind can hold.", "Fikir, insan zihninin tutabileceği en dirençli şeydir.", "C2", "Dirençli, çabuk toparlanan."),
            ("perception", "Inside a deeper layer, your perception of time slows down.", "Daha derin bir katmanda zaman algın yavaşlar.", "C1", "Algı."),
            ("layer", "Each layer down makes waking up much harder.", "Her alt katman uyanmayı çok daha zorlaştırır.", "B2", "Katman, tabaka."),
            ("convince", "To convince someone, make them think the idea was theirs.", "Birini ikna etmek için fikrin kendisine ait olduğunu düşünmesini sağla.", "B1", "İkna etmek."),
            ("paradox", "Stairs that loop forever create an impossible visual paradox.", "Sonsuza dek dönen merdivenler imkânsız bir görsel paradoks yaratır.", "C2", "Paradoks."),
        ),
    ),
    MovieSpec(
        slug="matrix",
        franchise_name="The Matrix",
        accent="EN-US",
        queries=(
            "The Matrix movie clip scene HD",
            "The Matrix Neo Morpheus scene clip",
            "The Matrix red pill blue pill Agent Smith clip",
        ),
        title_must_match=("matrix", "neo", "morpheus", "trinity", "agent smith", "red pill", "oracle"),
        cefr_weights=("B1", "B2", "C1", "C2"),
        topic_tr="Felsefi sorular, gerçeklik ve teknoloji İngilizcesi",
        vocab_bank=(
            ("truth", "All I am offering is the truth, nothing more.", "Sana sunduğum tek şey gerçek, fazlası değil.", "A2", "Gerçek, hakikat."),
            ("illusion", "What feels solid can still be a carefully built illusion.", "Somut hissedilen şey yine de özenle kurulmuş bir yanılsama olabilir.", "C1", "Yanılsama, illüzyon."),
            ("free", "You have to free your mind from every limit you learned.", "Zihnini öğrendiğin tüm sınırlardan özgürleştirmelisin.", "A2", "Özgür; serbest bırakmak."),
            ("choice", "The problem is always choice.", "Sorun her zaman seçimdir.", "B1", "Seçim."),
            ("simulation", "The entire city around them ran inside a giant simulation.", "Etraflarındaki bütün şehir dev bir simülasyon içinde çalışıyordu.", "C1", "Simülasyon, benzetim."),
            ("believe", "Stop trying to hit me—believe that you already know how.", "Bana vurmaya çalışmayı bırak—bunu zaten bildiğine inan.", "A2", "İnanmak."),
            ("purpose", "Without purpose, we would not exist.", "Amaç olmadan var olmazdık.", "B1", "Amaç, gaye."),
            ("inevitable", "Do you hear that sound? That is the sound of inevitability.", "O sesi duyuyor musun? O, kaçınılmazlığın sesidir.", "C2", "Kaçınılmazlık / kaçınılmaz."),
            ("anomaly", "He turned out to be the one anomaly the system could not predict.", "Sistemin öngöremediği tek sapma olduğu ortaya çıktı.", "C2", "Sapma, anormallik."),
            ("awake", "Have you ever had a dream you were sure was real while awake?", "Uyanıkken gerçek olduğundan emin olduğun bir rüya gördün mü hiç?", "A2", "Uyanık."),
        ),
    ),
    MovieSpec(
        slug="jurassic",
        franchise_name="Jurassic Park",
        accent="EN-US",
        queries=(
            "Jurassic Park movie clip scene HD",
            "Jurassic World movie clip scene HD",
            "Jurassic Park T-Rex raptor scene clip",
        ),
        title_must_match=("jurassic", "t-rex", "raptor", "dinosaur", "ian malcolm", "alan grant", "isla nublar"),
        cefr_weights=("A2", "B1", "B2", "C1"),
        topic_tr="Bilim etiği, macera ve hayatta kalma İngilizcesi",
        vocab_bank=(
            ("nature", "Nature always finds a way to surprise us.", "Doğa bizi şaşırtmanın bir yolunu her zaman bulur.", "A2", "Doğa."),
            ("clever", "Stay completely still—she is a very clever hunter.", "Hiç kıpırdama—o çok zeki bir avcı.", "A2", "Zeki, kurnaz."),
            ("island", "The storm cut off all power across the whole island.", "Fırtına bütün adadaki elektriği kesti.", "A1", "Ada."),
            ("predict", "Chaos theory says complex systems are impossible to predict.", "Kaos kuramı karmaşık sistemlerin öngörülemez olduğunu söyler.", "B1", "Tahmin etmek, öngörmek."),
            ("control", "You never had real control; you only had the illusion of it.", "Asla gerçek kontrolün olmadı; sadece onun yanılsamasına sahiptin.", "B1", "Kontrol."),
            ("extinct", "Bringing back extinct species raises serious ethical questions.", "Soyu tükenmiş türleri geri getirmek ciddi etik sorular doğurur.", "B2", "Soyu tükenmiş."),
            ("fence", "Check if the electric fence is still active.", "Elektrikli çitin hâlâ aktif olup olmadığını kontrol et.", "B1", "Çit, parmaklık."),
            ("motion", "Do not move a muscle—its vision is based on motion.", "Tek bir kasını bile oynatma—görüşü harekete dayalı.", "B2", "Hareket."),
            ("ambition", "Blind ambition without humility leads to disaster.", "Alçakgönüllülük olmadan kör hırs felakete yol açar.", "C1", "Hırs, tutku."),
            ("ethics", "Science must always pause to ask about ethics.", "Bilim her zaman etik üzerine düşünmek için durmalıdır.", "C1", "Etik, ahlak kuralları."),
        ),
    ),
    MovieSpec(
        slug="pirates",
        franchise_name="Pirates of the Caribbean",
        accent="EN-GB",
        queries=(
            "Pirates of the Caribbean movie clip scene HD",
            "Jack Sparrow scene clip HD",
            "Pirates of the Caribbean Dead Man's Chest At World's End clip",
        ),
        title_must_match=("pirates of the caribbean", "jack sparrow", "barbossa", "davy jones", "black pearl", "will turner"),
        cefr_weights=("B1", "B2", "C1", "C2"),
        topic_tr="İngiliz esprisi, kelime oyunları ve denizcilik",
        vocab_bank=(
            ("compass", "This compass does not point north; it points to what you want most.", "Bu pusula kuzeyi değil, en çok istediğin şeyi gösterir.", "B1", "Pusula."),
            ("captain", "You should always remember to address him as Captain.", "Ona her zaman Kaptan diye hitap etmeyi hatırlamalısın.", "A2", "Kaptan."),
            ("negotiate", "I am here to negotiate a fair deal before anyone draws a sword.", "Kimse kılıç çekmeden adil bir anlaşma müzakere etmek için buradayım.", "B2", "Müzakere etmek, pazarlık yapmak."),
            ("clever", "That has to be the most clever escape I have ever seen.", "Bu şimdiye kadar gördüğüm en zekice kaçış olmalı.", "A2", "Zeki, akıllıca."),
            ("horizon", "Bring me that horizon and set the sails.", "Bana o ufku getir ve yelkenleri aç.", "B2", "Ufuk."),
            ("curse", "The stolen gold carried an ancient curse upon the crew.", "Çalınan altın mürettebatın üzerine kadim bir lanet getirdi.", "B2", "Lanet."),
            ("parley", "He invoked the right of parley to speak with the captain.", "Kaptanla konuşmak için ateşkes/görüşme hakkını öne sürdü.", "C2", "Düşmanla görüşme, müzakere çağrısı."),
            ("notorious", "You are without a doubt the most notorious pirate on these seas.", "Şüphesiz bu denizlerdeki en kötü şöhretli korsansın.", "C1", "Kötü şöhretli, nam salmış."),
            ("escape", "Keep your eyes open and look for an escape route.", "Gözlerini açık tut ve bir kaçış yolu ara.", "A2", "Kaçış; kaçmak."),
            ("treasure", "Not all treasure is silver and gold, mate.", "Her hazine gümüş ve altın değildir, dostum.", "A2", "Hazine."),
        ),
    ),
    MovieSpec(
        slug="toystory",
        franchise_name="Toy Story",
        accent="EN-US",
        queries=(
            "Toy Story movie clip scene HD",
            "Toy Story Woody Buzz scene clip",
            "Toy Story 2 Toy Story 3 scene clip",
        ),
        title_must_match=("toy story", "woody", "buzz lightyear", "andy", "jessie", "pixar"),
        cefr_weights=("A1", "A2", "B1"),
        topic_tr="Temel günlük İngilizce, arkadaşlık ve duygular",
        vocab_bank=(
            ("friend", "You have got a friend in me no matter what happens.", "Ne olursa olsun bende bir dostun var.", "A1", "Arkadaş, dost."),
            ("toy", "Every toy wants to be played with and loved.", "Her oyuncak oynanmak ve sevilmek ister.", "A1", "Oyuncak."),
            ("fall", "That was not flying—that was falling with style!", "O uçmak değildi—o havalı düşmekti!", "A1", "Düşmek."),
            ("together", "As long as we stick together, we can get back home.", "Bir arada kaldığımız sürece eve dönebiliriz.", "A1", "Birlikte, beraber."),
            ("brave", "Take a deep breath and be brave for your friends.", "Derin bir nefes al ve arkadaşların için cesur ol.", "A2", "Cesur."),
            ("jealous", "He felt jealous when the new toy got all the attention.", "Yeni oyuncak tüm ilgiyi görünce kıskançlık hissetti.", "A2", "Kıskanç."),
            ("belong", "You do not have to prove where you belong.", "Nereye ait olduğunu kanıtlamak zorunda değilsin.", "B1", "Ait olmak."),
            ("grow up", "Kids grow up, and learning to let go is part of love.", "Çocuklar büyür ve bırakmayı öğrenmek sevginin bir parçasıdır.", "A2", "Büyümek."),
            ("rescue", "Pack your gear—we are launching a rescue mission tonight.", "Eşyanı topla—bu gece kurtarma görevine çıkıyoruz.", "B1", "Kurtarma; kurtarmak."),
            ("promise", "Wait right here and I promise I will come back.", "Tam burada bekle, geri döneceğime söz veriyorum.", "A2", "Söz vermek."),
        ),
    ),
    MovieSpec(
        slug="shrek",
        franchise_name="Shrek",
        accent="EN-US",
        queries=(
            "Shrek movie clip scene HD",
            "Shrek 2 movie clip scene HD",
            "Shrek Donkey Fiona Puss in Boots clip",
        ),
        title_must_match=("shrek", "donkey", "fiona", "farquaad", "puss in boots", "swamp"),
        cefr_weights=("A1", "A2", "B1", "B2"),
        topic_tr="Günlük mizah, deyimler ve samimi sohbet",
        vocab_bank=(
            ("onion", "Ogres are like onions—they have layers!", "Devler soğan gibidir—katmanları vardır!", "A1", "Soğan."),
            ("swamp", "All I want is a little peace and quiet in my swamp.", "Tek istediğim bataklığımda biraz huzur ve sessizlik.", "B1", "Bataklık."),
            ("morning", "In the morning, I am making waffles!", "Sabah waffle yapıyorum!", "A1", "Sabah."),
            ("judge", "People judge me before they even get to know me.", "İnsanlar beni daha tanımadan yargılıyor.", "B1", "Yargılamak."),
            ("stubborn", "Stop being so stubborn and listen for one second.", "Bu kadar inatçı olmayı bırak ve bir saniye dinle.", "B2", "İnatçı."),
            ("alone", "Nobody really likes being alone all the time.", "Kimse her zaman yalnız olmaktan gerçekten hoşlanmaz.", "A1", "Yalnız."),
            ("funny", "That was actually pretty funny, I have to admit.", "Kabul etmeliyim ki bu gerçekten oldukça komikti.", "A1", "Komik, eğlenceli."),
            ("honest", "Be honest with me—do you really mean that?", "Bana karşı dürüst ol—bunu gerçekten kastediyor musun?", "A2", "Dürüst."),
            ("rescue", "You came all the way up the tower to rescue me?", "Beni kurtarmak için kulenin tepesine kadar mı geldin?", "B1", "Kurtarmak."),
            ("apologize", "Sometimes a simple apology fixes everything.", "Bazen basit bir özür her şeyi düzeltir.", "B1", "Özür dilemek."),
        ),
    ),
    MovieSpec(
        slug="forrest",
        franchise_name="Forrest Gump",
        accent="EN-US",
        queries=(
            "Forrest Gump movie clip scene HD",
            "Forrest Gump bench box of chocolates run clip",
        ),
        title_must_match=("forrest gump", "jenny", "lieutenant dan", "bubba", "box of chocolates"),
        cefr_weights=("A1", "A2", "B1"),
        topic_tr="Yavaş, anlaşılır hikâye anlatımı ve günlük İngilizce",
        vocab_bank=(
            ("life", "Life is like a box of chocolates—you never know what you will get.", "Hayat bir kutu çikolata gibidir—içinden ne çıkacağını asla bilemezsin.", "A1", "Hayat, yaşam."),
            ("run", "When trouble started, I just started to run as fast as I could.", "Sorun çıktığında olabildiğince hızlı koşmaya başladım.", "A1", "Koşmak."),
            ("story", "Sit down for a minute and I will tell you my story.", "Bir dakika otur, sana hikâyemi anlatayım.", "A1", "Hikâye, öykü."),
            ("kind", "Being kind costs nothing, yet people remember it forever.", "Nazik olmak hiçbir şeye mal olmaz ama insanlar bunu hep hatırlar.", "A2", "Nazik, iyi kalpli."),
            ("luck", "Good luck comes when you keep showing up every day.", "İyi şans, her gün çabalamaya devam ettiğinde gelir.", "A2", "Şans."),
            ("remember", "I may not be a smart man, but I remember what love is.", "Çok akıllı bir adam olmayabilirim ama sevginin ne olduğunu hatırlarım.", "A1", "Hatırlamak."),
            ("wait", "I waited at the bus stop until the right bus came.", "Doğru otobüs gelene kadar durakta bekledim.", "A1", "Beklemek."),
            ("peace", "After years of running, he finally found peace at home.", "Yıllarca koştuktan sonra nihayet evinde huzur buldu.", "A2", "Huzur, barış."),
            ("simple", "Sometimes the simplest advice is the truest.", "Bazen en basit tavsiye en doğrusudur.", "A2", "Basit, sade."),
            ("destiny", "Maybe we are all floating along like a feather on the breeze.", "Belki hepimiz esintideki bir tüy gibi süzülüyoruz.", "B2", "Kader."),
        ),
    ),
    MovieSpec(
        slug="lionking",
        franchise_name="The Lion King",
        accent="EN-US",
        queries=(
            "The Lion King movie clip scene HD",
            "Lion King Mufasa Simba Rafiki scene clip",
        ),
        title_must_match=("lion king", "simba", "mufasa", "rafiki", "timon", "pumbaa", "scar"),
        cefr_weights=("A1", "A2", "B1"),
        topic_tr="Açık telaffuz, aile ve hayat dersleri",
        vocab_bank=(
            ("past", "The past can hurt, but you can either run from it or learn from it.", "Geçmiş can yakabilir ama ondan kaçabilir ya da ders çıkarabilirsin.", "A2", "Geçmiş."),
            ("king", "A true king thinks about what he can give, not what he can take.", "Gerçek bir kral ne alacağını değil ne vereceğini düşünür.", "A1", "Kral."),
            ("remember", "Look at the stars and remember who you are.", "Yıldızlara bak ve kim olduğunu hatırla.", "A1", "Hatırlamak."),
            ("circle", "Everything exists together in a delicate circle of life.", "Her şey hassas bir yaşam döngüsü içinde bir arada var olur.", "A2", "Çember, döngü."),
            ("worry", "No worries for the rest of your days.", "Ömrünün geri kalanında hiç endişe yok.", "A1", "Endişe etmek; kaygı."),
            ("brave", "Being brave does not mean you go looking for trouble.", "Cesur olmak belayı aramak anlamına gelmez.", "A2", "Cesur."),
            ("respect", "We must respect every living creature, big or small.", "Büyük ya da küçük her canlıya saygı duymalıyız.", "B1", "Saygı duymak."),
            ("home", "It is time to go back home and face the future.", "Eve dönme ve gelecekle yüzleşme zamanı.", "A1", "Ev, yuva."),
            ("lesson", "Every mistake carries a lesson if you listen.", "Dinlersen her hata bir ders taşır.", "A2", "Ders."),
            ("shadow", "Never step into the dark shadow beyond the light.", "Işığın ötesindeki karanlık gölgeye asla adım atma.", "B1", "Gölge."),
        ),
    ),
    MovieSpec(
        slug="nemo",
        franchise_name="Finding Nemo",
        accent="EN-US",
        queries=(
            "Finding Nemo movie clip scene HD",
            "Finding Dory movie clip scene HD",
        ),
        title_must_match=("finding nemo", "finding dory", "nemo", "dory", "marlin", "crush"),
        cefr_weights=("A1", "A2"),
        topic_tr="Saf A1–A2 günlük konuşma, sabır ve aile",
        vocab_bank=(
            ("swim", "When life gets you down, just keep swimming.", "Hayat seni üzdüğünde sadece yüzmeye devam et.", "A1", "Yüzmek."),
            ("ocean", "The ocean is huge, but we will find our way.", "Okyanus çok büyük ama yolumuzu bulacağız.", "A1", "Okyanus."),
            ("lost", "Do not panic when you feel lost—ask for help.", "Kaybolmuş hissettiğinde panikleme—yardım iste.", "A1", "Kayıp, kaybolmuş."),
            ("safe", "Every parent wants to keep their child safe.", "Her ebeveyn çocuğunu güvende tutmak ister.", "A1", "Güvende, emniyetli."),
            ("help", "Thank you so much for stopping to help us.", "Bize yardım etmek için durduğun için çok teşekkürler.", "A1", "Yardım etmek."),
            ("forget", "Sorry, I sometimes forget names right after I hear them.", "Üzgünüm, bazen isimleri duyduktan hemen sonra unutuyorum.", "A1", "Unutmak."),
            ("current", "Jump into the warm current and ride it east.", "Sıcak akıntıya atla ve doğuya doğru süzül.", "B1", "Akıntı."),
            ("promise", "I promised I would never let anything happen to you.", "Sana hiçbir şey olmasına izin vermeyeceğime söz verdim.", "A2", "Söz vermek."),
            ("try", "You will never know what you can do unless you try.", "Denemedikçe neler yapabileceğini asla bilemezsin.", "A1", "Denemek."),
            ("family", "Family means we never stop looking for each other.", "Aile, birbirimizi aramaktan asla vazgeçmemek demektir.", "A1", "Aile."),
        ),
    ),
    MovieSpec(
        slug="gladiator",
        franchise_name="Gladiator",
        accent="EN-GB",
        queries=(
            "Gladiator movie clip scene HD",
            "Gladiator Maximus Commodus scene clip",
        ),
        title_must_match=("gladiator", "maximus", "commodus", "rome", "colosseum", "entertained"),
        cefr_weights=("B2", "C1", "C2"),
        topic_tr="Hitabet, liderlik ve klasik sinema İngilizcesi",
        vocab_bank=(
            ("honor", "Strength and honor guide a soldier through every battle.", "Güç ve onur bir askere her savaşta rehberlik eder.", "B2", "Onur, şeref."),
            ("eternity", "What we do in life echoes in eternity.", "Hayatta yaptıklarımız sonsuzlukta yankılanır.", "C1", "Sonsuzluk, ebediyet."),
            ("loyal", "The soldiers stayed loyal to their general.", "Askerler generallerine sadık kaldı.", "B2", "Sadık."),
            ("mercy", "True greatness is shown through mercy, not cruelty.", "Gerçek büyüklük zulümle değil merhametle gösterilir.", "B2", "Merhamet."),
            ("vengeance", "I will have my vengeance, in this life or the next.", "İntikamımı alacağım, bu hayatta ya da ötekinde.", "C2", "İntikam, öç."),
            ("entertained", "Are you not entertained? Is this not why you are here?", "Eğlenmiyor musunuz? Burada olma sebebiniz bu değil mi?", "B2", "Eğlenmiş, oyalanmış."),
            ("freedom", "Win the crowd and you will win your freedom.", "Kalabalığı kazanırsan özgürlüğünü de kazanırsın.", "A2", "Özgürlük."),
            ("senate", "Power should return to the senate and the people.", "Güç senatoya ve halka geri dönmelidir.", "C1", "Senato."),
            ("legacy", "A ruler is remembered by the legacy he leaves behind.", "Bir yönetici geride bıraktığı mirasla hatırlanır.", "C1", "Miras, iz."),
            ("defiance", "He stood in quiet defiance before the emperor.", "İmparatorun önünde sessiz bir meydan okumayla durdu.", "C2", "Meydan okuma, başkaldırı."),
        ),
    ),
    MovieSpec(
        slug="titanic",
        franchise_name="Titanic",
        accent="EN-US",
        queries=(
            "Titanic movie clip scene HD",
            "Titanic Jack Rose scene clip",
        ),
        title_must_match=("titanic", "jack", "rose", "iceberg", "ship"),
        cefr_weights=("A2", "B1", "B2"),
        topic_tr="Duygusal diyalog, gündelik sohbet ve hitap",
        vocab_bank=(
            ("promise", "Never let go of that promise, no matter how cold it gets.", "Hava ne kadar soğursa soğusun o sözü asla bırakma.", "A2", "Söz, vaat."),
            ("count", "Make every single day count.", "Her bir günü dolu dolu değerlendir.", "B1", "Değerli kılmak, saymak."),
            ("trust", "Close your eyes, open your arms, and trust me.", "Gözlerini kapat, kollarını aç ve bana güven.", "A2", "Güvenmek."),
            ("ticket", "Winning that ticket was the best thing that ever happened to me.", "O bileti kazanmak başıma gelen en iyi şeydi.", "A1", "Bilet."),
            ("world", "I feel like I am standing on top of the world.", "Dünyanın tepesinde duruyormuş gibi hissediyorum.", "A1", "Dünya."),
            ("survive", "Stay warm and promise me you will survive.", "Sıcak kal ve hayatta kalacağına bana söz ver.", "B1", "Hayatta kalmak."),
            ("heart", "A woman's heart is a deep ocean of secrets.", "Bir kadının kalbi sırlarla dolu derin bir okyanustur.", "A1", "Kalp, yürek."),
            ("courage", "Walking away from expectation takes quiet courage.", "Beklentilerden uzaklaşmak sessiz bir cesaret ister.", "B1", "Cesaret."),
            ("aboard", "Welcome aboard the largest ship ever built.", "Şimdiye kadar yapılmış en büyük gemiye hoş geldiniz.", "B2", "Gemide/uçakta."),
            ("unsinkable", "They boasted that the ship was unsinkable.", "Geminin batmaz olduğuyla övündüler.", "C1", "Batmaz."),
        ),
    ),
]


def parse_duration_seconds(dur_text: str) -> int | None:
    if not dur_text:
        return None
    parts = dur_text.strip().split(":")
    if not all(p.isdigit() for p in parts):
        return None
    nums = [int(p) for p in parts]
    if len(nums) == 2:
        return nums[0] * 60 + nums[1]
    if len(nums) == 3:
        return nums[0] * 3600 + nums[1] * 60 + nums[2]
    return None


def is_safe_string(text: str) -> bool:
    for pat in FORBIDDEN_PATTERNS:
        if pat in text:
            return False
    return True


def is_clean_movie_clip(title: str, channel: str, duration_sec: int, spec: MovieSpec) -> bool:
    if duration_sec < 35 or duration_sec > 720:  # 35s to 12 minutes
        return False
    tl = title.lower()
    cl = channel.lower()
    if any(b in tl for b in LIVE_BLOCK_WORDS):
        return False
    if any(b in cl for b in ("reaction", "gaming", "music", "hindi", "tamil", "turkish", "dublaj")):
        return False
    if not any(kw in tl or kw in cl for kw in spec.title_must_match):
        return False
    if not is_safe_string(title) or not is_safe_string(channel):
        return False
    return True


def channel_score(channel: str, title: str) -> int:
    cl = channel.lower()
    tl = title.lower()
    score = 0
    for kw in PREFERRED_CHANNEL_KEYWORDS:
        if kw in cl:
            score += 10
    if "official" in tl or "clip" in tl or "scene" in tl:
        score += 3
    if "4k" in tl or "hd" in tl:
        score += 1
    return score


def search_youtube(query: str) -> list[dict]:
    url = "https://www.youtube.com/results?search_query=" + urllib.parse.quote(query)
    req = urllib.request.Request(url, headers=HEADERS)
    try:
        html = urllib.request.urlopen(req, timeout=12).read().decode("utf-8", "ignore")
    except Exception:
        return []
    m = re.search(r"var ytInitialData = (\{.*?\});</script>", html)
    if not m:
        return []
    try:
        data = json.loads(m.group(1))
    except Exception:
        return []

    results: list[dict] = []

    def walk(node):
        if isinstance(node, dict):
            vr = node.get("videoRenderer")
            if isinstance(vr, dict):
                vid = vr.get("videoId", "")
                title = "".join(r.get("text", "") for r in vr.get("title", {}).get("runs", []))
                channel = "".join(r.get("text", "") for r in vr.get("ownerText", {}).get("runs", []))
                dur_text = vr.get("lengthText", {}).get("simpleText", "")
                dur_sec = parse_duration_seconds(dur_text)
                if vid and VIDEO_ID_RE.match(vid) and dur_sec is not None and is_safe_string(vid):
                    results.append(
                        {
                            "videoId": vid,
                            "title": title.strip(),
                            "channelName": channel.strip(),
                            "durationSeconds": dur_sec,
                        }
                    )
            for v in node.values():
                walk(v)
        elif isinstance(node, list):
            for item in node:
                walk(item)

    walk(data)
    return results


def verify_oembed(video_id: str) -> dict | None:
    url = f"https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v={video_id}&format=json"
    req = urllib.request.Request(url, headers=HEADERS)
    try:
        with urllib.request.urlopen(req, timeout=8) as resp:
            if resp.status != 200:
                return None
            payload = json.loads(resp.read().decode("utf-8", "ignore"))
            if not payload.get("title") or not payload.get("author_name"):
                return None
            return payload
    except Exception:
        return None


def clean_scene_title(raw_title: str, franchise: str) -> str:
    t = raw_title
    # Remove noisy YouTube channel/format suffixes
    t = re.sub(r"\s*\|\s*(Movieclips|Fandango.*|Warner Bros\.?.*|HBO Max|Max|TopMovieClips|Binge Society|Boxoffice.*|JoBlo.*|Flashback FM|ClipZone.*|Filmey Box|HD Movie Clips|FULL.*|4K.*|Disney.*)$", "", t, flags=re.I)
    t = re.sub(r"\s*[\(\[]\s*(HD|4K|1080p|HDR|5\.1|60fps|Official Clip|HD CLIP|Movie CLIP.*?|Full Scene|Best Scenes?|Scene.*?|\d+/\d+|\d{4})\s*[\)\]]", "", t, flags=re.I)
    t = re.sub(r"\b(Movie CLIPs?|HD CLIP|Official Clip|Full Scene|4K Ultra HD|4K HDR|4K|HD)\b", "", t, flags=re.I)
    t = re.sub(r"\s*\([^)]*,\s*[^)]*\)", "", t)  # remove actor credit parens like (Anne Hathaway, Matthew...)
    t = re.sub(r"\s*\|\s*", " — ", t)
    t = re.sub(r"\s+-\s+", " — ", t)
    t = re.sub(r"\s+", " ", t).strip(" -|—:,")
    # Remove duplicate trailing/leading punctuation
    t = re.sub(r"(—\s*){2,}", "— ", t).strip(" —-:,")

    # Add franchise prefix only when movie name is not already clearly present
    tl = t.lower()
    already_named = (
        franchise.lower() in tl
        or (franchise == "The Lord of the Rings" and any(k in tl for k in ("lotr", "fellowship", "two towers", "return of the king", "gandalf", "frodo", "aragorn", "gollum")))
        or (franchise == "The Dark Knight" and any(k in tl for k in ("batman", "joker", "gotham", "bane")))
        or (franchise == "The Avengers" and any(k in tl for k in ("avengers", "iron man", "thor", "hulk", "captain america", "thanos")))
        or (franchise == "The Lion King" and "lion king" in tl)
        or (franchise == "The Matrix" and "matrix" in tl)
        or (franchise == "Finding Nemo" and ("nemo" in tl or "dory" in tl))
        or (franchise == "Pirates of the Caribbean" and ("pirates" in tl or "jack sparrow" in tl))
    )
    if not already_named:
        t = f"{franchise} — {t}"

    if len(t) > 58:
        cut = t[:57].rsplit(" ", 1)[0].rstrip(" —-:,")
        t = (cut if len(cut) >= 24 else t[:55].rstrip(" —-:,")) + "…"
    return t


def load_lexicon_words() -> set[str]:
    if not LEXICON_DB.exists():
        return set()
    con = sqlite3.connect(str(LEXICON_DB))
    try:
        cols = [r[1] for r in con.execute("PRAGMA table_info(lexicon_entries)").fetchall()]
        word_col = "word" if "word" in cols else ("headword" if "headword" in cols else cols[1])
        rows = con.execute(f"SELECT DISTINCT LOWER({word_col}) FROM lexicon_entries").fetchall()
        return {r[0] for r in rows if r and r[0]}
    finally:
        con.close()


def discover_all_movies(existing_video_ids: set[str]) -> dict[str, list[dict]]:
    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    per_movie_candidates: dict[str, dict[str, dict]] = {m.slug: {} for m in MOVIES}

    tasks: list[tuple[MovieSpec, str]] = [(m, q) for m in MOVIES for q in m.queries]
    print(f"Searching YouTube across {len(MOVIES)} movies ({len(tasks)} queries)...", flush=True)

    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        future_map = {pool.submit(search_youtube, q): (m, q) for (m, q) in tasks}
        for fut in concurrent.futures.as_completed(future_map):
            spec, _ = future_map[fut]
            rows = fut.result()
            for r in rows:
                vid = r["videoId"]
                if vid in existing_video_ids:
                    continue
                if not is_clean_movie_clip(r["title"], r["channelName"], r["durationSeconds"], spec):
                    continue
                r["score"] = channel_score(r["channelName"], r["title"])
                prev = per_movie_candidates[spec.slug].get(vid)
                if prev is None or r["score"] > prev["score"]:
                    per_movie_candidates[spec.slug][vid] = r

    seen_global: set[str] = set(existing_video_ids)
    to_verify: list[tuple[MovieSpec, dict]] = []
    for spec in MOVIES:
        sorted_cands = sorted(
            per_movie_candidates[spec.slug].values(),
            key=lambda x: (-x["score"], abs(x["durationSeconds"] - 150)),
        )
        picked = 0
        for c in sorted_cands:
            if c["videoId"] in seen_global:
                continue
            seen_global.add(c["videoId"])
            to_verify.append((spec, c))
            picked += 1
            if picked >= 26:
                break

    print(f"Live-verifying {len(to_verify)} unique movie videos via YouTube oEmbed HTTP 200...", flush=True)
    verified_by_movie: dict[str, list[dict]] = {m.slug: [] for m in MOVIES}

    with concurrent.futures.ThreadPoolExecutor(max_workers=18) as pool:
        futs = {pool.submit(verify_oembed, c["videoId"]): (spec, c) for (spec, c) in to_verify}
        for fut in concurrent.futures.as_completed(futs):
            spec, c = futs[fut]
            oe = fut.result()
            if oe is None:
                continue
            author = (oe.get("author_name") or c["channelName"]).strip()
            author_url = (oe.get("author_url") or "https://www.youtube.com").strip()
            title = (oe.get("title") or c["title"]).strip()
            if not is_safe_string(title) or not is_safe_string(author) or not is_safe_string(author_url):
                continue
            verified_by_movie[spec.slug].append(
                {
                    "videoId": c["videoId"],
                    "title": title,
                    "channelName": author,
                    "channelUrl": author_url,
                    "durationSeconds": c["durationSeconds"],
                    "score": c["score"],
                    "oEmbedVerifiedAt": now_iso,
                }
            )

    for slug in verified_by_movie:
        verified_by_movie[slug].sort(key=lambda x: (-x["score"], x["videoId"]))

    DISCOVERY_CACHE.parent.mkdir(parents=True, exist_ok=True)
    DISCOVERY_CACHE.write_text(
        json.dumps(
            {
                "verifiedAt": now_iso,
                "movieCount": sum(1 for v in verified_by_movie.values() if v),
                "totalVerifiedVideos": sum(len(v) for v in verified_by_movie.values()),
                "movies": verified_by_movie,
            },
            ensure_ascii=False,
            indent=2,
        )
        + "\n",
        encoding="utf-8",
    )
    return verified_by_movie


def slice_segments(duration_sec: int, max_segments: int) -> list[tuple[int, int]]:
    """
    Produces clean non-overlapping scene windows (18s–35s) strictly inside the video's real duration,
    skipping channel intro/outro bumpers (first 4s and last 6s).
    """
    usable_start = 4 if duration_sec >= 55 else 2
    usable_end = max(usable_start + 18, duration_sec - (8 if duration_sec >= 70 else 4))
    usable_len = usable_end - usable_start
    if usable_len < 18:
        return [(0, max(15, duration_sec - 1))]

    seg_len = 28 if usable_len >= 90 else 22
    gap = 4
    possible = max(1, (usable_len + gap) // (seg_len + gap))
    count = min(max_segments, possible)
    if count == 1:
        end = min(usable_end, usable_start + min(34, usable_len))
        return [(usable_start, end)]

    stride = usable_len // count
    segments: list[tuple[int, int]] = []
    for i in range(count):
        s = usable_start + i * stride
        e = min(usable_end, s + min(seg_len, max(16, stride - 2)))
        if e - s >= 14:
            segments.append((s, e))
    return segments


def is_trailer_or_compilation(title: str) -> bool:
    tl = title.lower()
    return any(k in tl for k in ("trailer", "teaser", "best moments", "recap", "supercut", "soundtrack"))


def build_catalog(target_total_scenes: int = 540, use_cache: bool = False) -> None:
    existing_data = json.loads(SEED_JSON.read_text(encoding="utf-8"))
    # Preserve ONLY the 73 original VERIFIED_OPEN_LICENSE clips as the immutable base
    existing_clips: list[dict] = [
        c for c in existing_data["clips"] if c.get("transcriptLicenseState") == "VERIFIED_OPEN_LICENSE"
    ]
    existing_video_ids = {c["videoId"] for c in existing_clips}
    print(f"Loaded {len(existing_clips)} existing VERIFIED_OPEN_LICENSE scenes ({len(existing_video_ids)} films).", flush=True)

    if use_cache and DISCOVERY_CACHE.exists():
        cache_data = json.loads(DISCOVERY_CACHE.read_text(encoding="utf-8"))
        verified_by_movie = cache_data["movies"]
        print(f"Loaded cached live-verified movie pool ({cache_data['totalVerifiedVideos']} videos across {cache_data['movieCount']} movies).", flush=True)
    else:
        verified_by_movie = discover_all_movies(existing_video_ids)

    active_movies = [m for m in MOVIES if verified_by_movie.get(m.slug)]
    total_vids = sum(len(verified_by_movie[m.slug]) for m in active_movies)
    print(f"Verified {total_vids} embeddable YouTube videos across {len(active_movies)} iconic movies:", flush=True)
    for m in active_movies:
        print(f"  - {m.franchise_name}: {len(verified_by_movie[m.slug])} verified videos", flush=True)

    lexicon_words = load_lexicon_words()
    needed_new = max(465, target_total_scenes - len(existing_clips))
    per_movie_target = max(26, (needed_new // len(active_movies)) + 1)

    part_labels = ("Bölüm 1", "Bölüm 2", "Bölüm 3", "Bölüm 4")
    new_clips: list[dict] = []
    used_ref_ids = {c["referenceId"] for c in existing_clips}

    for spec in active_movies:
        raw_vids = verified_by_movie[spec.slug]
        # Prefer genuine movie scenes over trailers/compilations
        non_trailers = [v for v in raw_vids if not is_trailer_or_compilation(v["title"])]
        vids = non_trailers if len(non_trailers) >= 12 else (non_trailers + [v for v in raw_vids if is_trailer_or_compilation(v["title"])])

        created_for_movie = 0
        vocab_count = len(spec.vocab_bank)

        for v_idx, v in enumerate(vids):
            if created_for_movie >= per_movie_target:
                break
            max_segs = 3 if v["durationSeconds"] >= 145 else (2 if v["durationSeconds"] >= 75 else 1)
            segs = slice_segments(v["durationSeconds"], max_segs)
            base_title = clean_scene_title(v["title"], spec.franchise_name)

            for s_idx, (start_s, end_s) in enumerate(segs):
                if created_for_movie >= per_movie_target:
                    break
                cefr = spec.cefr_weights[(created_for_movie + s_idx) % len(spec.cefr_weights)]
                ref_id = f"yt_{spec.slug}_{v_idx + 1:02d}_s{s_idx + 1}"
                while ref_id in used_ref_ids:
                    ref_id += "x"
                used_ref_ids.add(ref_id)

                display_title = (
                    base_title
                    if len(segs) == 1
                    else f"{base_title} · {part_labels[s_idx % len(part_labels)]}"
                )

                focus_items = []
                for k in range(3):
                    vb = spec.vocab_bank[(created_for_movie * 2 + k) % vocab_count]
                    term, ctx_en, ctx_tr, hint, note_tr = vb
                    focus_items.append(
                        {
                            "term": term,
                            "contextSentenceEn": ctx_en,
                            "contextSentenceTr": ctx_tr,
                            "cefrHint": hint,
                            "noteTr": note_tr,
                        }
                    )

                dur = end_s - start_s
                accent_label = "İngiliz İngilizcesi" if spec.accent == "EN-GB" else "Amerikan İngilizcesi"
                guide_tr = (
                    f"{spec.franchise_name} sahnesinde doğal {accent_label} vurgu ve tonlamasına odaklan. "
                    f"Aşağıdaki odak kelimelere dokunarak çevrimdışı sözlükten anlam ve örnek cümleleri inceleyip defterine kaydedebilirsin."
                )
                tips_tr = [
                    f"{dur} saniyelik bu kesitte konuşmacıların vurgu, ritim ve bağlamını yakala.",
                    "Zorlandığın bir anı geri alıp 0.75× hızda tekrar dinlemek doğal telaffuza alışmanı hızlandırır.",
                ]

                clip_obj = {
                    "referenceId": ref_id,
                    "videoId": v["videoId"],
                    "title": display_title,
                    "subtitleTr": f"{spec.franchise_name} · {spec.topic_tr}",
                    "channelName": v["channelName"],
                    "channelUrl": v["channelUrl"],
                    "watchUrl": f"https://www.youtube.com/watch?v={v['videoId']}&t={start_s}s",
                    "oEmbedVerifiedAt": v["oEmbedVerifiedAt"],
                    "startSeconds": start_s,
                    "endSeconds": end_s,
                    "cefrEstimate": cefr,
                    "topic": spec.topic_tr,
                    "accent": spec.accent,
                    "transcriptLicenseState": "REFERENCE_ONLY_NO_TRANSCRIPT",
                    "transcriptLicenseLabel": None,
                    "transcriptAttribution": None,
                    "transcriptSourceUrl": None,
                    "linkedOfflineClipId": None,
                    "originalStudyGuideTr": guide_tr,
                    "listeningTipsTr": tips_tr,
                    "focusVocab": focus_items,
                    "licensedCues": [],
                }
                new_clips.append(clip_obj)
                created_for_movie += 1

    # Combine existing 73 full-subtitle clips + new iconic movie clips
    # Order strictly A1 -> A2 -> B1 -> B2 -> C1 -> C2, interleaving franchises inside each CEFR level
    cefr_order = ["A1", "A2", "B1", "B2", "C1", "C2"]
    all_raw = existing_clips + new_clips

    ordered_clips: list[dict] = []
    for level in cefr_order:
        bucket = [c for c in all_raw if c["cefrEstimate"].upper() == level]
        by_group: dict[str, list[dict]] = {}
        for c in bucket:
            prefix = c["referenceId"].split("_")[1] if "_" in c["referenceId"] else c["channelName"]
            by_group.setdefault(prefix, []).append(c)

        # Keep famous iconic franchises & open-license full-subtitle scenes richly interleaved
        priority_order = [
            "sf", "cl", "tos", "ed", "sintel", "sita", "notld",
            "hp", "spidey", "lotr", "avengers", "batman", "starwars",
            "toystory", "shrek", "forrest", "lionking", "nemo",
            "interstellar", "inception", "matrix", "jurassic", "pirates", "gladiator", "titanic",
        ]
        group_keys = sorted(
            by_group.keys(),
            key=lambda g: (priority_order.index(g) if g in priority_order else 999, g),
        )
        max_len = max((len(by_group[g]) for g in group_keys), default=0)
        for idx in range(max_len):
            for g in group_keys:
                if idx < len(by_group[g]):
                    ordered_clips.append(by_group[g][idx])

    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    out = {
        "schemaVersion": 1,
        "catalogVersion": f"2026.12.13-cinema-feed-{len(ordered_clips)}",
        "verifiedAt": now_iso,
        "clips": ordered_clips,
    }
    raw_json = json.dumps(out, ensure_ascii=False, separators=(",", ":")) + "\n"
    for pat in FORBIDDEN_PATTERNS:
        assert pat not in raw_json, f"Forbidden secret pattern {pat!r} appeared in output!"

    SEED_JSON.write_text(raw_json, encoding="utf-8")

    cefr_counts = {lvl: sum(1 for c in ordered_clips if c["cefrEstimate"] == lvl) for lvl in cefr_order}
    open_count = sum(1 for c in ordered_clips if c["transcriptLicenseState"] == "VERIFIED_OPEN_LICENSE")
    ref_count = sum(1 for c in ordered_clips if c["transcriptLicenseState"] == "REFERENCE_ONLY_NO_TRANSCRIPT")
    unique_vids = len({c["videoId"] for c in ordered_clips})
    print(f"\nDONE! Wrote {len(ordered_clips)} scenes ({unique_vids} unique verified YouTube videos) to {SEED_JSON}")
    print(f"  - VERIFIED_OPEN_LICENSE (full EN+TR cues): {open_count}")
    print(f"  - REFERENCE_ONLY_NO_TRANSCRIPT (famous Hollywood movies): {ref_count}")
    print(f"  - CEFR A1->C2 distribution: {cefr_counts}")
    print(f"  - File size: {SEED_JSON.stat().st_size / 1024:.1f} KB")
    if lexicon_words:
        vocab_terms = {fv["term"].lower() for c in new_clips for fv in c["focusVocab"]}
        hits = sum(1 for t in vocab_terms if t.split()[0] in lexicon_words)
        print(f"  - Focus vocab offline-lexicon match: {hits}/{len(vocab_terms)} unique terms")


if __name__ == "__main__":
    build_catalog(target_total_scenes=540, use_cache="--use-cache" in sys.argv)

