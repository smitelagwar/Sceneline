# SceneLine — Rakip Ürün, UX ve Performans Karşılaştırma Raporu (`benchmark.md`)

**Son Güncelleme:** 2026-12-11 (Aşama A7 Nihai Re-Audit)  
**Kapsam:** Belgelenmiş ürün sayfaları, yardım dokümanları ve açık kaynak depoları üzerinden A0–A7 arası tamamlanan özelliklerin UX/mimari karşılaştırması ile konteyner ortamında gerçek çalıştırılmış JVM/Robolectric ölçümleri. **Dürüstlük İlkesi:** Rakipler aynı fiziksel Android cihazda yan yana performans ölçümüne tabi tutulmamıştır; fiziksel cihaz Macrobenchmark, PSS bellek ve pil metrikleri ölçülmeden üstünlük iddia edilmez (§3).

---

## 1. Rakip Ürün Karşılaştırma Matrisi (A0–A7 Sonrası)

| Ürün | İncelenen Kaynak | Güçlü Yönler | Zayıf Yönler / Boşluklar | SceneLine Gerçekleştirilen Karşılığı | A0–A7 Durumu |
|---|---|---|---|---|---|
| **FluentU** | `fluentu.com/help/about-fluentu/` (HTTP 200) | Yapılandırılmış video ders akışı, tıklanabilir altyazı, kelime kartı bağlantısı | Çevrimdışı açık lisans kütüphanesi yok, abonelik bağımlı | 12 doğrulanmış açık lisans sahne + 9.452 kayıtlık çevrimdışı CEFR sözlüğü + 5 aşamalı aktif ders + **Klip Öncesi Deste** + kişisel kapsama analizi | **Tamamlandı (A1–A7)** |
| **Lingopie** | `join.lingopie.com/learn-languages` (HTTP 200) | Sinematik koyu oynatıcı, çift altyazı, hız ve döngü akışı | Uzun bölümlerde tek replik mikro-tekrar ve çevrimdışı açık içerik yok | 9–15 sn odaklı sahneler, tek dokunuş A–B döngüsü, **Hızlı Devam (exact ms)**, koyu/açık tema, tablet 2 sütunlu keşif ve yatay split-pane oynatıcı | **Tamamlandı (A1, A7)** |
| **eJOY English** | `ejoy-english.com/en/help/watch-videos...` (HTTP 200) | Çift altyazı, IPA, kelime defteri, çok adımlı video çalışması | Yoğun arayüz, YouTube/çevrimiçi bağımlılık | Sade sinematik arayüz, native Media3 çevrimdışı motor + ayrı resmî `ONLINE_YOUTUBE` IFrame adaptörü + **kök/çekim duyarlı Kelime→Sahne arama** (`held up` ↔ `hold up`) | **Tamamlandı (A1–A3, A7)** |
| **Cake** | Ürün incelemesi & mobil UX analizi | Kısa konuşma klipleri, tek elle mobil ergonomi, hızlı tekrar | Aşırı oyunlaştırma, reklam/kota baskısı, yapay telaffuz puanları | Oyunlaştırma gürültüsü yok, reklam/hesap/ücretli API yok, dürüst **Gölgeleme Stüdyosu** (gerçek ses dalgası + tempo/duraklama kıyaslaması, sahte telaffuz `%` yok) | **Tamamlandı (A1, A6)** |
| **Language Reactor** | `languagereactor.com` (HTTP 200) | Çift altyazı + yan transkript paneli, replik bazlı gezinme | Resmî native mobil uygulaması yok (masaüstü tarayıcı eklentisi) | Native Android portre + yatay/tablet split-pane transkript, otomatik takip/manuel kaydırma koruması, EN→TR bağlamsal kelime ve MWE hizalama | **Tamamlandı (A1–A2, A7)** |
| **asbplayer** | `github.com/asbplayer/asbplayer` (HTTP 200) | Hassas replik zamanlaması, yerel medya ve cümle madenciliği | Masaüstü odaklı yardımcı araç, mobilde kurulum sürtünmesi | Native Android'de tek dokunuş replik/kelime madenciliği (Room) + **Android SAF sıfır-izinli yerel JSON ilerleme dışa aktarma** | **Tamamlandı (A1–A2, A7)** |
| **Anki / FSRS** | `github.com/open-spaced-repetition/FSRS-Kotlin` (HTTP 200) | Kanıta dayalı aralıklı tekrar | Video bağlamı ve dinleme/üretim ayrımı manuel kurulum gerektirir | Saf Kotlin **FSRS-6** (21 ağırlık, ipucu tavanı, saat geri sarma koruması), 5 ölçülmüş beceri + `SHADOWING_SELF` ayrımı, son 7 gün ölçülmüş çalışma grafiği ve FSRS olgunluk dağılımı | **Tamamlandı (A4, A6–A7)** |

---

## 2. Konteyner Ortamında Gerçek Ölçülen JVM / Robolectric Metrikleri

- **Ortam:** AI Studio Linux konteyner, OpenJDK `21.0.13.1`, Robolectric (`SDK 34` / `SDK 36`)
- **Önemli Not:** Bu metrikler JVM/Robolectric üzerinde yürütülmüştür; **fiziksel Android cihaz ölçümü değildir.**

| Aşama | Ölçülen İşlem | Veri Seti / Örneklem | Ölçülen Sonuç | Hedef / Yorum |
|---|---|---|---|---|
| **A2** | `LexiconRepository.searchEntries` | `9.452` kayıtlı `sceneline_lexicon.v1.db`, 15 EN/TR/katlanmış/ifade sorgusu | p50: **`1.56 ms`**, p95: **`2.37 ms`** | `< 50 ms` hedefinin çok altında (FTS4 `unicode61`) |
| **A2** | `WordLookupService.lookupWordInCue` | 15 tam replik kelime dokunuşu (Token + MWE + Morfoloji + Room + TR Hizalama) | p50: **`7.16 ms`**, p95: **`12.49 ms`** | `< 50 ms` etkileşimli altyazı dokunuş hedefi karşılandı |
| **A7** | `CueTimelineIndex.primaryActiveCue` stres testi (`50.000` replik) | `50.000` sıralı sentetik replik üzerinde `2.000` rastgele zaman sorgusu | p50: **`0.0014 ms`**, p95: **`0.0045 ms`** | `< 1.0 ms` bütçesinin ~220× altında (`O(log N)`) |
| **A7** | 20 dakikalık simüle FSRS-6 oturumu (`240` tekrar / `40` hedef) | `FsrsScheduler.schedule` + karışık `AGAIN/HARD/GOOD/EASY` + ipucu tavanı | **0 `NaN`, 0 negatif/taşma, `< 58 ms` toplam test süresi** | Uzun tekrar oturumunda sayısal kararlılık doğrulandı |
| **A7** | `PersonalCoverageAnalyzer.analyzeClipCoverage` (12 gerçek sahne) | `12` doğrulanmış pilot sahne × `9.452` kayıtlık gerçek Room sözlüğü | Sıcak SQLite: **`196.55 ms` toplam (`16.38 ms/klip`)**; Soğuk Robolectric: **`3010.84 ms` toplam (`250.90 ms/klip`)** | Arka plan `Dispatchers.Default` akışında hesaplanır; UI iş parçacığını bloklamaz |
| **A7** | Release R8 küçültme + ART Baseline Profile derlemesi | `:app:minifyReleaseWithR8 :app:compileReleaseArtProfile` | **Başarılı (`2m 33s`)** | `baseline-prof.txt` ART HRF sözdizimi ve ProGuard kuralları derleme kapısından geçti |

---

## 3. Fiziksel Cihaz Macrobenchmark ve Profil Kapısı (Bekleyen Cihaz Ölçümleri)

AI Studio bulut konteynerinde `adb`/fiziksel cihaz olmadığından aşağıdaki ölçümler yayın öncesi fiziksel Android cihazda (tercihen orta/alt segment Android 13+ ARM64) doldurulacaktır (`docs/release_checklist.md` §6):

| Metrik | Hedef (Plan `05` / `07`) | Ölçüm Durumu |
|---|---|---|
| Soğuk açılış TTFD (`ReportDrawnWhen`, Baseline Profile ile) | `< 800 ms` (orta segment cihaz) | **Fiziksel cihaz ölçümü bekler** |
| Sıcak/ılık açılış TTFD | `< 350 ms` | **Fiziksel cihaz ölçümü bekler** |
| Oynatıcı + interaktif altyazı kaydırma kare süresi (`JankStats`) | `%95+` kare `16.6 ms` (60Hz) / `8.3 ms` (120Hz) altında | **Fiziksel cihaz ölçümü bekler** |
| 20–30 dk oynatma + gölgeleme PSS bellek eğilimi | Sabit tavan, sınırsız artış (`leak`) yok | **Fiziksel cihaz ölçümü bekler** |
| `whisper.cpp` (MIT) NDK/JNI soğuk açılış, RAM pik ve WER | `docs/a6_asr_spike.md` §4 kapıları | **Fiziksel ARM64 NDK cihazı bekler** |
