# SceneLine — Proje Durumu (`STATUS.md`)

- **Son Güncelleme:** 2026-12-15 06:52 UTC
- **Mevcut Durum:** **A0–A7 + %100 EN+TR Altyazılı 491 Sahnelik Çok-Türlü Katalog (`sceneline_catalog.v6.db`) + 2 Boyutlu Story × Reels × YouTube Tam Ekran Sinema "Kalıplar", WebView Dokunma Yalıtımı, Tek Çatı Kontroller, TikTok `2×` Hız & 21 Özgün SVG İkon (`T-30` → `T-33`) + Derin Hızlandırma (`T-24`) + Altyazı Kartı Repliğe Zıplama (`T-25`) + Karışık Keşfet (`T-26`) TAMAMLANDI (0 Derleyici Uyarısı · 107/107 Android Testi · Debug/Release Yeşil)**
- **Yayın Durumu:** Yayın öncesi hazırlık ve kontrol listesi (`docs/release_checklist.md`) tamamlandı; **Play Store yayını ve fiziksel cihaz Macrobenchmark/canlı doğrulama kapıları (§5) kullanıcı onayı ve fiziksel cihaz/emülatör erişimi bekler.**
- **Sonraki `"Devam"` Modu:** Önce zorunlu olarak `MASTER.md`, **`ISTEMEDIKLERIM.md`** ve `docs/brain/*.md` dosyaları okunur; ardından kullanıcı talebine veya §13.7 kalite denetimine göre ilerlenir.
- **Uygulama Kimliği:** `SceneLine` | `applicationId = com.aistudio.sceneline.kxmrqv` | `namespace = com.example`

---

## 1. Kalıcı "Devam" Otonom Protokolü

Kullanıcı yalnızca `"Devam"` yazdığında:
- `MASTER.md`, `ISTEMEDIKLERIM.md`, `docs/brain/*.md`, `AGENTS.md`, `docs/STATUS.md`, `docs/DECISIONS.md` ve `DEGISIKLIK_KAYDI.md` okunur.
- Ana yol haritasının tamamı (`A0–A7`) tamamlandığı için yeni büyük özellik eklenmez; §13.7 uyarınca hata/regresyon, performans, bellek/pil, güvenlik, içerik/altyazı doğruluğu, erişilebilirlik, tasarım/animasyon ve gereksiz kod/bağımlılık temizliği denetimi yürütülür.
- Ücretli servis/bulut ekleme, harici sistemde yayınlama veya mevcut GitHub repolarını değiştirme yasağı değişmez.

---

## 2. Aşama İlerleme Tablosu (A0–A7 + Çevrimiçi Sahne Akışı)

| Aşama | Kapsam | Durum | Doğrulanmış Kanıt / Not |
|---|---|---|---|
| **A0** | Ortam denetimi, `smitelagwar/english` salt okunur denetimi, 12+ tasarım/rakip araştırması, 3 logo konsepti + 2 revizyon + native ikon/splash, `SceneTheme` + `SceneMotion`, proje hafızası | **Tamamlandı** | Tüm belgeler `docs/` ve `brand/` altında |
| **A1** | Native Media3 (`ExoPlayer`) oynatıcı, doğrulanmış CC BY 4.0 *Sprite Fright* klipleri, EN/TR senkronize altyazı, satır tıklayıp zıplama, tekrar, A–B döngüsü, hız, altyazı modu, Room kalıcılığı, portre/yatay uyumlu düzen | **Tamamlandı** | Regresyonlarda yeşil |
| **A2** | `smitelagwar/english` (`9.452` kayıt, `32.768` örnek, `2.012` ifade, `927` ek sözlük) kayıpsız Room + FTS aktarımı, İngilizce morfoloji & phrase-chunk & Türkçe hizalama motoru, oynatıcıda kelime/ifade dokunuşu ve alt paneli, `SceneDatabase` v1→v2 `MIGRATION_1_2`, çevrimdışı sözlük & kelime defteri | **Tamamlandı** | `validate_lexicon.py` yeşil, JVM arama p50 `1.56 ms` |
| **A3 + Sahne Akışı** | İstisnasız çevrimiçi + çevrimdışı birleşik sinema oynatıcısı (`SceneCinemaViewport` + `CinemaPlayerSettingsSheet`), `ONLINE_YOUTUBE` uyarlanabilir çok-slotlu `±5` + ön-ısıtmalı `Rastgele` destesi (`YouTubeScenePlayer`, `MAX_PRELOAD_WINDOW_SIZE = 11`), açılış sekmesi **"Sahne Akışı"** (`FeedRoute`, `YouTubeFeedScreen`, `YouTubeFeedViewModel`), **%100 EN+TR altyazılı 448 sahne (`117` A1, `136` A2, `161` B1 [`100` yeni + `61` temel]) / 1.315 gerçek senkron replik / 198 video / 0 altyazısız sahne (`A1 → C2`, `sceneline_catalog.v5.db`)**, tıklanabilir kelime → 9.452 sözlük + Room/FSRS kaydı, çevrimdışı fallback → 12 çevrimdışı sahne | **Tamamlandı (JVM/Robolectric/R8/Derleme Doğrulandı)** | Canlı cihaz/emülatör YouTube + çevrimdışı oynatma doğrulaması §5'te bekler |
| **A4** | 5 aşamalı aktif sahne dersleri, saf Kotlin FSRS-6 (21 ağırlık, ipucu tavanı, saat geri sarma/DST koruması), Room v2→v3 `MIGRATION_2_3` (`review_events` idempotent + `fsrs_review_states`), günlük FSRS tekrar kuyruğu ve ölçülmüş beceri ekranı | **Tamamlandı (JVM/Derleme Doğrulandı)** | 3 elde hazırlanmış 5 aşamalı ders + yeni A5 sahneleri için otomatik replik tabanlı ders yedeği; canlı cihaz doğrulamaları §5'te bekler |
| **A5** | Çok kaynaklı içerik fabrikası CLI (`tools/content/` — 10 aşama + `build-pilot`), 2 açık lisanslı filmden **12 doğrulanmış sahne** (`8` *Sprite Fright* CC BY 4.0 EN-GB + `4` *Tears of Steel* CC BY 3.0 EN-US, `13.28 MB`), `pack_manifest.v1.json` + `docs/content_qa_report.v1.json`, Android `PackIntegrityValidator` & `ContentPackManager` | **Tamamlandı (CLI/JVM/Derleme Doğrulandı)** | `11/11` Python CLI testi yeşil; 50 kliplik katalog uzun vadeli içerik büyüme hedefidir (`12` doğrulanmış pilot klip paketlenmiştir) |
| **A6** | Native gölgeleme (shadowing) stüdyosu: çalışma zamanı `RECORD_AUDIO`, `AudioRecord` 16 kHz mono PCM WAV, `AudioFocusController`, gerçek `Canvas` referans + kullanıcı ses dalgası ve tempo/duraklama kıyaslaması, `A → B` dinleme, özel ses saklama/silme + 24s/12 dosya temizliği, yalnızca `FORCED_ALIGNMENT`/`MANUAL` doğrulanmış kelime vurgusu, `SHADOWING_SELF` izole öz değerlendirme, opsiyonel cihaz-içi çevrimdışı ASR + `AsrModelManager` + `docs/a6_asr_spike.md` | **Tamamlandı (JVM/Robolectric/Derleme Doğrulandı)** | Canlı mikrofon/MediaCodec/ARM64 NDK kapıları §5'te bekler |
| **A7** | Kişisel sözlük kapsaması (`PersonalCoverageAnalyzer`), **Klip Öncesi Deste** (`PreClipDeckSheet`), kök/çekim duyarlı **Kelime→Sahne arama** (`DiscoverScreen` + tablet 2 sütun + aksan filtresi `EN-GB`/`EN-US`), **Hızlı Devam (exact ms)**, son 7 gün ölçülmüş çalışma `Canvas` grafiği + FSRS olgunluk dağılımı + kişisel katalog kapsaması (`ProgressScreen`), **Depolama/Wi-Fi/kota yönetimi + sıfır-izinli Android SAF JSON ilerleme dışa aktarma + Haklar/Gizlilik/Açık Kaynak bildirimleri** (`SettingsSheet`), Auto Backup gizlilik dışlamaları (`backup_rules.xml`, `data_extraction_rules.xml`), **R8 küçültme + ProGuard kuralları**, küratörlü ART **Baseline Profile (`baseline-prof.txt`) + `ReportDrawnWhen` TTFD**, 50k replik stres & 20 dk FSRS simülasyonu, Play Policy yayın kapısı testi, `docs/benchmark.md` re-audit ve `docs/release_checklist.md` | **Tamamlandı (JVM/Robolectric/R8/ART Profil/Derleme Doğrulandı)** | **`74/74` Android testi**, `:app:minifyReleaseWithR8` + `:app:compileReleaseArtProfile` yeşil, `compile_applet` yeşil. Fiziksel cihaz Macrobenchmark/PSS bellek/TalkBack ve Play AAB imzalama kapıları §5'te açıkça listelenmiştir. |

---

## 3. Gerçek Derleme, Veri Bütünlüğü ve Test Sonuçları

### Ortam Doğrulaması
- OpenJDK `21.0.13.1`, Gradle `9.3.1`, AGP `9.1.1`, Kotlin `2.4.21`, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`
- Python `3.11.2`, FFmpeg `4.4.2`, FFprobe `4.4.2`
- Eksik/Erişilemeyen araçlar: `adb` / Android Emülatör (AI Studio bulut konteyner kısıtı), fiziksel ARM64 NDK test cihazı, `espeak`, `espeak-ng`, `piper`, release upload keystore (`my-upload-key.jks`)

### Room Şema Export Doğrulaması
- `app/schemas/com.example.core.db.SceneDatabase/1.json`, `2.json`, `3.json` (tümü KSP ile üretildi; `fallbackToDestructiveMigration` yok)
- `app/schemas/com.example.core.db.LexiconDatabase/1.json`
- `app/schemas/com.example.core.db.SceneCatalogDatabase/1.json` (`T-20`: önceden paketlenmiş indeksli + `@Fts4(unicode61)` sahne kataloğu; `fallbackToDestructiveMigration` yok)

### Release R8 & ART Baseline/Startup Profile Doğrulaması
- **Komut:** `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain`
- **Sonuç:** `BUILD SUCCESSFUL` (`0` release derleyici uyarısı; `baselineProfiles/startup-prof.txt` ile R8 DEX Layout Optimization aktif: `classes.dex = 155 KB`, `classes2.dex = 4.5 MB`, `baseline.prof = 11 KB`).
- **Debug APK (`compile_applet`):** `Build succeeded - the applet is compiled`.

### Python İçerik Fabrikası CLI Testleri (`python3 -m unittest discover -s tools/content -v`)
- **Sonuç:** **11/11 test geçti** (`8.224s`, `0` başarısız, `0` hata; A5 sonrası değiştirilmedi)

### Android Birim ve Robolectric Test Sonuçları (`./gradlew :app:testDebugUnitTest --console=plain`)
- **Sonuç:** `BUILD SUCCESSFUL` — **107/107 test geçti** (`21` paket, `0` başarısız, `0` hata, `0` atlanan, **0 Kotlin derleyici uyarısı**)
  - `com.example.ExampleUnitTest`: `1/1`
  - `com.example.ExampleRobolectricTest`: `1/1`
  - `com.example.core.design.LaunchIntroChoreographyTest`: `6/6` (3.1 sn sakin sinematik açılış zaman çizelgesi, kademeli logo birleşimi, ışık yansıması, dingin bekleme, `1.0x → 2.45x` kullanıcıya doğru büyüyen geçiş ve `reducedMotion` `280 ms` crossfade)
  - `com.example.domain.timing.SubtitleParserTest`: `4/4`
  - `com.example.domain.timing.CueTimelineIndexTest`: `3/3`
  - `com.example.SceneLineRobolectricTest`: `5/5` (çevrimdışı `PlayerViewModel` birleşik sinema kontrolleri + `T-25` üst üste altyazı kartına tıklayıp hedef `cue.startMs`'ye anında zıplama/oynatma dâhil)
  - `com.example.domain.lexicon.LexiconNlpUnitTest`: `5/5`
  - `com.example.LexiconIntegrationRobolectricTest`: `6/6`
  - `com.example.SceneCatalogRoomRobolectricTest`: `2/2` (`T-20` → `T-31`: önceden paketlenmiş `sceneline_catalog.v6.db` `491` sahne / `>= 117` A1 / `>= 136` A2 / `>= 161` B1 / `1.382` replik şema/FTS4/sayfalama bütünlüğü + **SQLite `0` altyazısız sahne ve `0` boş EN/TR replik kilidi** + **tohumlu-rastgele 491/491 sıfır-tekrar sayfalama + çevrimiçi/çevrimdışı karışık `buildMixedDiscoverFeed` + `reshuffleDiscover()`** + **10.000 sahnelik** Room SQLite stres testi)
  - `com.example.ContextChainRobolectricTest`: `3/3` (**`T-32` 2D Story × Reels Kalıplar bekçisi:** `sourceFamilyOf` kaynak-ailesi normalizasyonu, **13 küratörlü kalıbın tamamında kesin `5/5` benzersiz kaynak ailesi (`0` aynı-kaynak tekrarı)**, `13 × 5` 2D Story×Reels deste matrisi, 2D öncelikli ön-yükleme [`Story+1` + `Reel+1`], yatay Story kenar/segment adımlama ve `5/5 → sonraki kalıp 1/5` devri, dikey geçişte kalıp bazlı son Story klibi hatırlama, `skipToNextPattern()`, `toggleOrderMode()` karıştırma, özel kelime odak destesi + geri dönüş ve `10 Hz` tiklerde sıfır `chromeUiState` emisyonu)
  - `com.example.PerformanceGuardrailRobolectricTest`: `7/7` (**`T-22` + `T-24` + `T-25` kalıcı bekçi:** 3 Room SQLite `PRAGMA temp_store == 2`, `CueNavigationPolicy.orderedByStart` sıfır-tahsis, `compose_compiler_config.conf` kararlılık sözleşmesi, `YouTubeIFrameHtmlBuilder` preload + `contain: strict` + Kural #8 sıfır `will-change: opacity` + `T-14` chrome temizliği, `baseline-prof.txt` + `baselineProfiles/startup-prof.txt` doğrulaması, kayan RAM penceresinde `491` sahneli ardışık geçiş ve **3 oynatıcıda sıfır yer imi ikonu + `onWordTap = null` repliğe zıplama bekçisi**)
  - `com.example.domain.youtube.YouTubePolicyUnitTest`: `6/6` (`CueNavigationPolicy` göreceli 0:00 zamanlayıcı + replikten repliğe atlama + `cueAtPosition` canlı sürükleme önizlemesi + `UpNextCountdownState` 3 sn geri sayım matematiği + HD kalite rozetleri + uyarlanabilir bellek-güvenli `#player-deck` `3/1` & güvenli `1/0` mod + `contain: strict` + `T-14` chrome temizliği + bölgesel `google.com.tr` izin listesi)
  - `com.example.YouTubeIntegrationRobolectricTest`: `17/17` (`T-23` → `T-31` %100 EN+TR `491` sahne / tam `100` `yt_a1_*` + `100` `yt_a2_*` + `100` `yt_b1_*` + `43` çok-türlü çeşitlilik kesiti / `200` benzersiz video / `0` altyazısız sahne / `1.382` replik / kesin A1→C2 monoton sıralama + `T-21` 20 tikte 0 emisyon `chromeUiState` izolasyonu + park-et/geri-al `MutableContextWrapper` WebView havuzu + `YouTubePosterCache` + `±5` ve `upcomingRandomId` ön-yüklemesi + 3 sn iptal edilebilir "Sıradaki Sahne" + geçici `1.5×` hızlandırma + `onRenderProcessGone` kalıcı Tek-Slot Güvenli Mod + `LAYER_TYPE_NONE`)
  - `com.example.domain.learning.LearningEngineUnitTest`: `7/7`
  - `com.example.LearningIntegrationRobolectricTest`: `6/6`
  - `com.example.core.pack.ContentPackUnitTest`: `7/7`
  - `com.example.ContentPackIntegrationRobolectricTest`: `4/4`
  - `com.example.core.speech.SpeechAndTimingUnitTest`: `6/6`
  - `com.example.ShadowingIntegrationRobolectricTest`: `4/4`
  - `com.example.domain.analytics.AnalyticsAndStressUnitTest`: `4/4`
  - `com.example.ReleaseReadinessRobolectricTest`: `3/3`

---

## 4. Doğrulanmış Varlıklar ve Belgeler

- **Çevrimiçi YouTube Sahne Akışı Room/SQLite Kataloğu (`sceneline_catalog.v6.db`, `1,789,952 B` + `catalog_manifest.v1.json`, kaynak `youtube_references.v1.json`):** **%100 EN+TR altyazılı 491 sahne / 200 doğrulanmış YouTube videosu / 23 farklı kanal (`0` altyazısız sahne)**, `1.382` gerçek milisaniye senkronlu EN+TR replik, `1.357` odak kelime, `@Fts4(unicode61)` + kompozit indeksler, kesin monoton **`A1 → C2`** sıralama (`A1: 155, A2: 141, B1: 161, B2: 25, C1: 5, C2: 4`); eski `sceneline_catalog_v1.db`–`v5.db` güncellemede otomatik silinir.
- **Çevrimdışı Pilot Paket (`sceneline_open_pilot_v1`, v`1.1.0`, `13.28 MB`):** 12 doğrulanmış açık sahne (`8` *Sprite Fright* CC BY 4.0 EN-GB + `4` *Tears of Steel* CC BY 3.0 EN-US).
- **Çevrimdışı Sözlük (`sceneline_lexicon.v1.db`, `13.77 MB`):** `9.452` kayıt, `32.768` örnek, `2.012` ifade, `927` ek sözlük.
- **Yayın ve Karşılaştırma Belgeleri:** `docs/release_checklist.md`, `docs/benchmark.md`, `docs/a6_asr_spike.md`, `docs/content_qa_report.v1.json`.

---

## 5. Bekleyen Doğrulama Görevleri (Bu Ortamda Çalıştırılamayanlar)

AI Studio ajan yürütme konteynerinde `adb`, canlı Android emülatör, mikrofon donanımı, fiziksel ARM64 cihaz ve Play upload keystore bulunmadığı için aşağıdakiler ajan tarafından çalıştırılmamıştır; AI Studio Streaming Emulator veya fiziksel Android cihazda doğrulanmalıdır (`docs/release_checklist.md` §6):
1. **(A0/A1)** Canlı donanım H.264 dekoder `ExoPlayer` görüntü/ses senkronu, kulaklık çıkarma (`ACTION_AUDIO_BECOMING_NOISY`), Android 12+ Adaptive/Monochrome ikon maskeleri ve 2.1 sn `CinematicLaunchHost` açılış akışının canlı 60/120 fps görsel kontrolü.
2. **(A1/A2/A7)** Canlı TalkBack odak sırası, `%200` sistem yazı ölçeği, koyu/açık tema + portre/yatay/tablet (≥ 840dp) düzenleri, Android SAF `CreateDocument` dosya kaydetme akışı ve gerçek cihaz SQLite `ENABLE_FTS5` profili.
3. **(A3 + Sahne Akışı)** Canlı cihaz/emülatörde 24 YouTube Sahne Akışı kesitinin gerçek internetle Error 153 olmadan sıralı geçiş (`Önceki`/`Sonraki`/`loadVideoById`), 150 ms canlı altyazı vurgusu, kesit sonu döngü/oto-geçiş ve ağ yakalamada medya indirmesi olmadığının doğrulanması.
4. **(A4/A5)** Canlı `LessonScreen` 1.0x/0.75x sesli dikte, `imePadding()`, yeni 9 sahnenin canlı donanım oynatımı ve harici paket sunucusunda gerçek ağ kesintisi HTTP 206 devam testi.
5. **(A6)** Gerçek mikrofonla `AudioRecord`/`AudioTrack`/`AudioFocus`, `MediaCodec` canlı referans dalga formu çıkarımı, Android 13+ canlı cihaz-içi `SpeechRecognizer` ve fiziksel ARM64 cihazda `whisper.cpp` (MIT) NDK/JNI benchmark'ı.
6. **(A7)** Fiziksel Android 13+ cihazda Macrobenchmark `BaselineProfileRule` profil yenilemesi, soğuk/sıcak açılış TTFD & `JankStats` ölçümleri, Android Profiler 20–30 dk PSS bellek/pil/termal testi ve kullanıcı anahtarıyla imzalı Play AAB (`./gradlew :app:bundleRelease`) + mağaza ekran görüntüleri.

---

## 6. Bir Sonraki `"Devam"` Komutunda Yapılacaklar (§13.7 Sürekli Kalite Denetimi)

Ana yol haritası (`A0–A7`) ve Çevrimiçi Sıralı YouTube Sahne Akışı tamamlanmıştır. Bundan sonra kullanıcı yeni bir özellik talep etmedikçe fiziksel cihaz/emülatör doğrulama kapıları (§5) ve yayın onayı beklenir; ek `"Devam"` verilirse Compose UI erişilebilirlik/semantik/recomposition incelemesi veya içerik QA denetimi derinleştirilir.
