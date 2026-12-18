# SceneLine (English Scene Studio) — Değişiklik ve Devir Kaydı

---

## [2026-12-10 15:17 UTC] — Aşama A0 + A1: Temel Mimari, Marka/Logo/Motion ve İlk Gerçek Media3 Sahne Oynatıcısı

### 1. Hedef ve Aşama Sınırı
- `docs/plan/00_BASLA.md` – `09_TASARIM_MARKA_LOGO_MOTION.md` planına uygun olarak **yalnızca A0 ve A1 aşamaları** tamamlandı.
- A2–A7 kapsamındaki özellikler (9.452 kayıtlık sözlük aktarımı, YouTube IFrame adaptörü, FSRS, içerik fabrikası CLI, yerel ASR, Macrobenchmark) bilerek dışarıda bırakıldı.

### 2. Değiştirilen ve Oluşturulan Dosyalar

**Yapılandırma ve Platform Kimliği:**
- `metadata.json` (`name = "SceneLine"`, `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` korundu)
- `settings.gradle.kts` (`rootProject.name = "SceneLine"`)
- `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts` (`applicationId = "com.aistudio.sceneline.kxmrqv"`, `namespace = "com.example"` ve `signingConfigs` korundu; Media3 `1.11.1`, SplashScreen `1.2.0`, Room `2.7.0` + KSP şema çıkışı, DataStore `1.1.7`, Navigation Compose `2.8.9`, Kotlinx Serialization `1.9.0` eklendi; kullanılmayan Firebase/Retrofit/Moshi/OkHttp yorum satırına alındı)
- `app/src/main/AndroidManifest.xml` (`.SceneLineApplication`, `Theme.SceneLine.Splash`, gereksiz izin yok)
- `app/src/main/res/values/strings.xml`, `app/src/main/res/values/themes.xml`
- `app/src/main/res/font/plus_jakarta_sans.ttf`, `inter.ttf`, `jetbrains_mono.ttf`

**Marka, Logo, Adaptive İkon ve Splash:**
- `brand/logo-mark.svg`, `brand/logo-monochrome.svg`, `brand/wordmark.svg`, `brand/morph-spec.md`, `brand/store-icon-512.png`
- `docs/design/concepts/concept_a_aperture_pulse.svg`, `concept_b_dual_cue_join.svg`, `concept_c_echo_iris.svg` ve `previews/` küçük boyut doğrulamaları
- `app/src/main/res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `avd_splash_brand.xml`
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` ve `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png` (eski şablon `.webp` dosyaları kaldırıldı)

**Doğrulanmış CC BY 4.0 Pilot Medya (A1):**
- `app/src/main/assets/seed/pilot_catalog.v1.json`
- `app/src/main/assets/seed/media/sf_scene_01_snail.mp4`, `sf_scene_02_forest_project.mp4`, `sf_scene_03_wagtail.mp4`
- `app/src/main/assets/seed/thumbs/sf_scene_01_snail.jpg`, `sf_scene_02_forest_project.jpg`, `sf_scene_03_wagtail.jpg`

**Native Android Kaynak Kodu (`app/src/main/java/com/example/`):**
- `SceneLineApplication.kt`, `MainActivity.kt`
- `core/design/SceneMotion.kt`, `SceneTheme.kt`, `components/SceneLineLogoMark.kt`, `components/AssetThumbnail.kt`, `components/EmptyAndErrorStates.kt`
- `core/model/SceneModels.kt`
- `core/db/SceneEntities.kt`, `SceneDao.kt`, `SceneDatabase.kt` (Room şema çıkışı: `app/schemas/`)
- `core/prefs/UserPreferencesRepository.kt`
- `core/media/ScenePlayer.kt`, `Media3ScenePlayer.kt`
- `domain/timing/SubtitleParser.kt`, `CueTimelineIndex.kt`
- `data/catalog/SeedCatalogDto.kt`, `PilotCatalogRepository.kt`
- `data/learning/StudyProgressRepository.kt`
- `feature/main/MainAppViewModel.kt`, `feature/navigation/SceneNavigation.kt`
- `feature/today/TodayScreen.kt`, `feature/discover/DiscoverScreen.kt`, `feature/library/LibraryScreen.kt`, `feature/progress/ProgressScreen.kt`
- `feature/player/PlayerViewModel.kt`, `feature/player/PlayerScreen.kt`
- `feature/settings/SettingsSheet.kt`

**Testler ve Proje Belgeleri:**
- `app/src/test/java/com/example/domain/timing/SubtitleParserTest.kt`
- `app/src/test/java/com/example/domain/timing/CueTimelineIndexTest.kt`
- `app/src/test/java/com/example/SceneLineRobolectricTest.kt`
- `app/src/test/java/com/example/ExampleRobolectricTest.kt` (güncellendi)
- `AGENTS.md`, `docs/STATUS.md`, `docs/DECISIONS.md`, `docs/benchmark.md`, `DEGISIKLIK_KAYDI.md`
- `docs/plan/00_BASLA.md` – `09_TASARIM_MARKA_LOGO_MOTION.md`
- `docs/design/REFERENCE_LEDGER.md`, `BRAND.md`, `DESIGN_DECISIONS.md`, `MOTION.md`, `SCREEN_AUDIT.md`

### 3. Teknik ve Tasarım Kararları
- Tüm kararlar `docs/DECISIONS.md` içinde `ADR-01` – `ADR-10` olarak belgelendi.
- Logo Konsept B ("Dual Cue Join") 3 özgün konsept arasından seçildi; 2 iyileştirme turu sonucunda 66×66 dp güvenli alan içinde (`r_max = 31.24 dp < 33 dp`) konumlandırıldı.
- İlk PNG çıktısında ImageMagick'in `#AARRGGBB` renk sırasını farklı yorumlaması nedeniyle oluşan mavi çizgi hatası görsel incelemeyle yakalanıp temizlendi.
- `Media3ScenePlayer` içinde çalarken `seekTo` / `setCueLoop` çağrıldığında ticker neslinin durmaması için `startTicker()` yeniden başlatma düzeltmesi yapıldı.

### 4. Kaynaklar, Lisanslar ve Bütünlük (SHA-256)
- **Pilot Video ve EN Altyazı:** Blender Studio *Sprite Fright* (Wikimedia Commons, **CC BY 4.0**), TimedText EN SRT rev `1067494470`.
  - `sf_scene_01_snail.mp4`: `801e09d5a26f397dd15a01dc9ed614005e4ad4c0a5172edbf25759c7e29d5fe3`
  - `sf_scene_02_forest_project.mp4`: `4790b87e626c76eb298ec82f1281a478f9dc06d022216dd771ebb98b30571190`
  - `sf_scene_03_wagtail.mp4`: `6d99bd59311c667667001aa0c8a5e3521103e288a9cfd1bac989fc9740465d3d`
- **Mevcut Web Repo Denetimi (Salt Okunur):** `https://github.com/smitelagwar/english` commit `3c5c4c5483415b7ab65bc22c477b20b42cbf2b94` — `public/data/ingilizce-lexicon.v1.json` (`9.452` kayıt, `32.768` örnek, `8,256,875` byte, SHA-256 `d8dfb5ffe9846e967949483dc67ec0514bcaa78d0e9559186583e987b6056343`, repo `license: null`).
- **Tasarım/Rakip Referansları:** `docs/design/REFERENCE_LEDGER.md` içinde doğrulanan URL'ler ve erişilemeyenler (`pageflows.com`, `behance.net` HTTP 403) şeffaf biçimde kaydedildi.

### 5. Çalıştırılan Komutlar ve Gerçek Çıktılar
- `compile_applet`: Başarılı (hatasız APK derlemesi).
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 12s` — **13/13 test geçti** (0 başarısız, 0 hata, 0 atlanan).

### 6. Emülatör / Cihaz Kontrolü ve Test Edilemeyenler
- Ajan konteynerinde `adb` ve emülatör erişimi bulunmadığından canlı emülatör ekran görüntüsü, gerçek cihaz H.264 dekoder senkronu, canlı TalkBack taraması ve launcher ikon maskesi testi çalıştırılamadı. Kullanıcı AI Studio Streaming Emulator üzerinden canlı görsel kontrol yapabilir.

### 7. Geri Alma (Rollback) Yolu
- Tüm A0/A1 değişiklikleri tek aşamada temiz mimari katmanlarla eklenmiştir; `app/src/main/java/com/example/ui/theme/` altındaki orijinal şablon dosyaları dokunulmadan bırakılmıştır.

### 8. Sıradaki Tek Görev
- Kullanıcı onayı ve `smitelagwar/english` lisans beyanı netleştirildikten sonra **A2 Aşaması**: 9.452 kayıtlık sözlüğün Room + FTS5 aktarımı ve altyazı kelime dokunuşu.

---

## [2026-12-10 15:45 UTC] — Aşama A2: 9.452 Kayıtlık Çevrimdışı Sözlük, Native NLP/Hizalama Motoru ve Altyazı Kelime Dokunuşu

### 1. Hedef ve Aşama Sınırı
- Kullanıcı hak sahipliği izni (`https://github.com/smitelagwar/english`, salt okunur) ile **yalnızca A2 aşaması** (`docs/plan/06_ENGLISH_REPO_VE_OGRENME.md` ve `07_ASAMALAR_VE_TESTLER.md`) tamamlandı.
- A3–A7 kapsamındaki özellikler (YouTube IFrame adaptörü, FSRS, içerik fabrikası CLI, yerel ASR, Macrobenchmark) bilerek dışarıda bırakıldı.
- Kullanıcının kalıcı **`"Devam"` otonom geliştirme protokolü** `AGENTS.md` ve `docs/STATUS.md` dosyalarına işlendi.

### 2. Değiştirilen ve Oluşturulan Dosyalar

**Çevrimdışı Sözlük Dönüştürme ve Doğrulama Araçları:**
- `tools/lexicon/import_lexicon.py` (kayıpsız SQLite/Room dönüştürücü, küratörlü MWE + ek sözlük ayrıştırıcısı, manifest üreticisi)
- `tools/lexicon/validate_lexicon.py` (parity, benzersiz ID, örnek cümle, track dağılımı, Room `identity_hash` ve FTS bütünlük doğrulayıcısı)
- `app/src/main/assets/lexicon/sceneline_lexicon.v1.db` (`13,770,752` byte, SHA-256 `497f9d5a5c449c27b9e7585435aa7242dae8326088aa08d38fbd8de863655dc7`)
- `app/src/main/assets/lexicon/lexicon_manifest.v1.json`

**Room Veritabanı ve Şema Göçü (`app/schemas/`):**
- `app/src/main/java/com/example/core/db/LexiconEntities.kt`, `LexiconDao.kt`, `LexiconDatabase.kt` (export şema: `app/schemas/com.example.core.db.LexiconDatabase/1.json`)
- `app/src/main/java/com/example/core/db/SceneEntities.kt`, `SceneDao.kt`, `SceneDatabase.kt` (`v1 → v2` kayıpsız `MIGRATION_1_2`, yeni `saved_lexicon_items` ve `lexicon_review_state` tabloları; export şema: `app/schemas/com.example.core.db.SceneDatabase/2.json`)

**Native Kotlin Sözlük, Morfoloji, MWE ve Türkçe Hizalama Motoru:**
- `app/src/main/java/com/example/core/model/LexiconModels.kt`
- `app/src/main/java/com/example/domain/lexicon/TextNormalizer.kt` (EN `Locale.ROOT` & TR `İ→i`/`I→ı` + ASCII katlama + güvenli FTS sorgu kaçışı)
- `app/src/main/java/com/example/domain/lexicon/EnglishMorphology.kt` (düzensiz fiil/isim/sıfat tabloları, kısaltmalar, lemmatizer, bağlamsal POS ayrıştırma)
- `app/src/main/java/com/example/domain/lexicon/PhraseChunkAnalyzer.kt` (en uzun eşleşme MWE, çekimli baş fiil, ayrılabilir phrasal verb, yanlış pozitif koruması)
- `app/src/main/java/com/example/domain/lexicon/TurkishAlignmentEngine.kt` (ünlü uyumu, ek zinciri doğrulaması, yüksek güvenli EN→TR eşleme)
- `app/src/main/java/com/example/domain/lexicon/WordLookupService.kt` (tüm katmanları birleştiren bağlamsal arama + türev/ilişkili gövde çözümleme)
- `app/src/main/java/com/example/data/lexicon/LexiconRepository.kt`
- `app/src/main/java/com/example/data/learning/SavedLexiconRepository.kt`

**Oynatıcı, Kütüphane ve İlerleme Entegrasyonu:**
- `app/src/main/java/com/example/feature/player/InteractiveSubtitleText.kt` (tıklanabilir kelimeler, MWE alt çizgi vurgusu, EN→TR Türkçe hizalama vurgusu)
- `app/src/main/java/com/example/feature/player/WordLookupBottomSheet.kt` (akıcı açılan kelime/ifade paneli, bağlam + CEFR + IPA + örnek cümleler + tek dokunuşla kaydetme)
- `app/src/main/java/com/example/feature/player/PlayerViewModel.kt`, `PlayerScreen.kt` (dokunuşta otomatik duraklatma, A–B döngüsünü bozmadan kapamada devam, portre ve yatay split-pane desteği; `isLoadingFlow` yalnızca `scenePlayer.prepare()` sonrası `false` olur)
- `app/src/main/java/com/example/feature/library/DictionaryViewModel.kt`, `LibraryLexiconComponents.kt`, `LibraryScreen.kt` (`Sözlük`, `Kelimelerim` + basit A2 öz-bildirim tekrarı, `Replikler`)
- `app/src/main/java/com/example/SceneLineApplication.kt`, `MainActivity.kt`, `feature/main/MainAppViewModel.kt`, `feature/navigation/SceneNavigation.kt`, `feature/progress/ProgressScreen.kt`, `app/src/main/res/values/strings.xml`

**Testler ve Proje Belgeleri:**
- `app/src/test/java/com/example/domain/lexicon/LexiconNlpUnitTest.kt` (`5` birim testi)
- `app/src/test/java/com/example/LexiconIntegrationRobolectricTest.kt` (`6` entegrasyon/migration/latency testi)
- `AGENTS.md`, `docs/STATUS.md`, `docs/DECISIONS.md`, `docs/benchmark.md`, `DEGISIKLIK_KAYDI.md`

### 3. Teknik Kararlar ve Kaynak Doğrulaması
- Kararlar `docs/DECISIONS.md` içinde `ADR-11` – `ADR-14` olarak kaydedildi.
- `smitelagwar/english` (`3c5c4c5483415b7ab65bc22c477b20b42cbf2b94`) salt okunur incelendi; üçüncü taraf telifli sözlük paketi veya web `package.json` bağımlılığı projeye dahil edilmedi. Geçici okuma klasörü (`/tmp/english_src`) temizlendi.
- **FTS5 / FTS4 Şeffaflık Notu:** Robolectric SDK 36 Android SQLite runtime'ında `ENABLE_FTS5` bulunmadığı için `LexiconDatabase` otomatik olarak Room `@Fts4(unicode61)` indeksine düşmüş ve tam 9.452 kayıt üzerinde sıfır hatayla çalışmıştır; `ENABLE_FTS5` destekleyen SQLite ortamlarında FTS5 + `bm25()` otomatik etkinleşir.

### 4. Çalıştırılan Komutlar ve Gerçek Çıktılar
- `python3 tools/lexicon/validate_lexicon.py`: **PASSED** (`entries=9452/9452`, `unique_ids=9452`, `examples=32768/32768`, `expressions=2012`, `supplemental=927`, exact track parity, exact Room `identity_hash`).
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 18s` — **24/24 test geçti** (`0` başarısız, `0` hata, `0` atlanan).
  - JVM/Robolectric ölçümleri: `search_p50 = 1.56 ms`, `search_p95 = 2.37 ms`, `lookup_p50 = 7.16 ms`, `lookup_p95 = 12.49 ms`.
- `compile_applet`: Başarılı (hatasız APK derlemesi).

### 5. Bu Ortamda Test Edilemeyenler
- Canlı Android emülatör / fiziksel cihaz H.264 oynatma, canlı TalkBack, `%200` yazı ölçeği, `WordLookupBottomSheet` görsel/animasyon profili, gerçek cihaz ilk DB kopyalama süresi ve cihaz SQLite `ENABLE_FTS5` davranışı (konteynerde `adb`/emülatör yok; `docs/STATUS.md` §5'te bekleyen doğrulama görevi olarak korundu).

### 6. Geri Alma (Rollback) Yolu
- `LexiconDatabase` tamamen ayrı bir salt okunur Room veritabanıdır; `SceneDatabase` v1→v2 geçişi yalnızca iki yeni tablo ekler, A1 tablolarını (`playback_progress`, `saved_cues`) değiştirmez.

### 7. Sıradaki Aşama
- Kullanıcı **`"Devam"`** yazdığında otomatik olarak **A3 Aşaması** (YouTube Resmî IFrame Oynatıcı Adaptörü — Yalnızca Çevrimiçi) başlatılacaktır.

---

## [2026-12-10 15:58 UTC] — Aşama A3: Resmî YouTube IFrame Oynatıcı Adaptörü (`ONLINE_YOUTUBE` — Bağımsız Özellik)

### 1. Hedef ve Aşama Sınırı
- `"Devam"` protokolü uyarınca `docs/plan/03`, `05`, `07` ve `08` belgelerindeki **yalnızca A3 aşaması** gerçekleştirildi.
- Çevrimdışı `LICENSED_MEDIA` çekirdeği (`Media3ScenePlayer`) ile çevrimiçi `ONLINE_YOUTUBE` adaptörü (`YouTubeScenePlayer`) mimari ve yetenek (`PlayerCapabilities`) düzeyinde kesin olarak ayrıldı; `Media3ScenePlayer` derleme/çalışma zamanında `YouTubeReference` kaynaklarını reddeder.

### 2. Değiştirilen ve Oluşturulan Dosyalar

**Ağ Güvenliği ve Bağlantı İzleme:**
- `app/src/main/AndroidManifest.xml` (`INTERNET`, `ACCESS_NETWORK_STATE`, `usesCleartextTraffic="false"`, `networkSecurityConfig`)
- `app/src/main/res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`)
- `app/src/main/java/com/example/core/network/NetworkConnectivityMonitor.kt` (`NetworkStatusProvider` + `AndroidNetworkConnectivityMonitor`)

**YouTube Politika, Güvenlik, Hata Eşleme ve Resmî IFrame Adaptörü:**
- `app/src/main/java/com/example/domain/youtube/YouTubeUrlValidator.kt` (katı 11 karakter `videoId` doğrulaması, HTTPS-only WebView gezinme & alt kaynak izin listesi, güvenli harici izleme URL oluşturucu)
- `app/src/main/java/com/example/domain/youtube/YouTubeErrorMapper.kt` (IFrame `2`, `5`, `100`, `101`, `150`, `153` + `OFFLINE` + `CONNECTION_LOST` + `WEBVIEW_UNAVAILABLE` eşlemesi)
- `app/src/main/java/com/example/core/media/ScenePlayer.kt` (`SceneMediaSource.YouTubeReference` eklendi), `Media3ScenePlayer.kt` (YouTube kaynağını kesin reddeder)
- `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (`controls: 1`, `autoplay: 0`, Error 153 önleyici `origin` + `widget_referrer` + `strict-origin-when-cross-origin`)
- `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (sıkılaştırılmış WebView: `allowFileAccess=false`, `allowContentAccess=false`, `MIXED_CONTENT_NEVER_ALLOW`, `LOAD_NO_CACHE`, `mediaPlaybackRequiresUserGesture=true`, dar primitif JS köprüsü, `onPause`/`onStop` duraklatma)

**Doğrulanmış YouTube Referans Kataloğu ve Arayüz:**
- `app/src/main/assets/seed/youtube_references.v1.json` (canlı YouTube oEmbed ile doğrulanmış 4 resmî referans sahne: `_cMxraX_5RE` CC BY transkriptli 2 sahne + `R6MlUcmOul8` ve `Y-rmzh0PI3c` transkriptsiz referans modu)
- `app/src/main/java/com/example/core/model/YouTubeModels.kt`, `data/catalog/YouTubeCatalogRepository.kt`
- `app/src/main/java/com/example/feature/youtube/YouTubeStudyViewModel.kt`, `YouTubeStudyScreen.kt` (engelsiz `>= 220dp` 16:9 oynatıcı, çevrimdışı/hata fallback kartı, harici YouTube bağlantısı, çevrimdışı sözlük entegrasyonu)
- `app/src/main/java/com/example/data/learning/SavedLexiconRepository.kt` (`sourceClipId` aşırı yüklemesi)
- `app/src/main/java/com/example/SceneLineApplication.kt`, `MainActivity.kt`, `feature/main/MainAppViewModel.kt`, `feature/discover/DiscoverScreen.kt` (Çevrimdışı Sahneler / YouTube Çevrimiçi ayrımı), `feature/navigation/SceneNavigation.kt` (`YouTubeStudyRoute`), `app/src/main/res/values/strings.xml`

**Testler ve Proje Belgeleri:**
- `app/src/test/java/com/example/domain/youtube/YouTubePolicyUnitTest.kt` (`4` test)
- `app/src/test/java/com/example/YouTubeIntegrationRobolectricTest.kt` (`4` test)
- `docs/STATUS.md`, `docs/DECISIONS.md` (`ADR-15`, `ADR-16`), `DEGISIKLIK_KAYDI.md`

### 3. Çalıştırılan Komutlar ve Gerçek Çıktılar
- YouTube oEmbed doğrulaması (`https://www.youtube.com/oembed`): `_cMxraX_5RE` (*Sprite Fright*, `Blender Studio`), `R6MlUcmOul8` (*Tears of Steel*, `Blender`), `Y-rmzh0PI3c` (*Cosmos Laundromat*, `Blender`), `eRsGyueVLvQ` (*Sintel*, `Blender`) için `html_has_iframe = True` doğrulandı.
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 14s` — **32/32 test geçti** (`0` başarısız, `0` hata, `0` atlanan).
- `compile_applet`: Başarılı (hatasız APK derlemesi).

### 4. Bu Ortamda Test Edilemeyenler
- Canlı Android emülatör / fiziksel cihazda gerçek internet bağlantısıyla 3+ YouTube sahnesinin canlı video/reklam oynatımı, Error 153 canlı kontrolü ve ağ trafiği incelemesi (konteynerde `adb`/emülatör erişimi yok; `docs/STATUS.md` §5'te bekleyen doğrulama görevi olarak kaydedildi).

### 5. Geri Alma (Rollback) Yolu
- `feature/youtube/`, `domain/youtube/`, `core/network/` ve `assets/seed/youtube_references.v1.json` tamamen bağımsız eklendi; Room şeması (`SceneDatabase` v2, `LexiconDatabase` v1) ve A1/A2 çevrimdışı akışları değiştirilmedi.

### 6. Sıradaki Aşama
- Kullanıcı **`"Devam"`** yazdığında otomatik olarak **A4 Aşaması** (5 aşamalı öğrenme motoru + FSRS beceri bazlı tekrar) başlatılacaktır.

---

## [2026-12-11 09:50 UTC] — Aşama A4: 5 Aşamalı Aktif Öğrenme Dersleri ve Beceri Bazlı FSRS-6 Tekrar Motoru

### 1. Hedef ve Aşama Sınırı
- `"Devam"` protokolü uyarınca `docs/plan/06_ENGLISH_REPO_VE_OGRENME.md` ve `07_ASAMALAR_VE_TESTLER.md` belgelerindeki **yalnızca A4 aşaması** gerçekleştirildi.
- Klip çalışması 5 aşamalı aktif öğrenme akışına dönüştürüldü; izleme sayısı ve A2 öz beyanından kesin olarak ayrılmış append-only `review_events` + beceri bazlı FSRS-6 zamanlama motoru kuruldu.

### 2. Değiştirilen ve Oluşturulan Dosyalar

**A4 Alan Modelleri, FSRS-6 ve Cevap Değerlendirici:**
- `app/src/main/java/com/example/core/model/LearningModels.kt` (`LearningSkill`, `ExerciseTaskType`, `EvidenceSource`, `FsrsRating`, `FsrsCardState`, `ReviewEvent`, `FsrsReviewState`, `SkillEvidenceSummary`, `DictationTokenDiff`, `DictationEvaluation`, `LessonExercise` sealed hiyerarşisi, `ClipLesson`)
- `app/src/main/java/com/example/domain/learning/FsrsScheduler.kt` (saf Kotlin FSRS-6 21 ağırlıklı DSR modeli, `R(S,S)=0.90`, `fsrs-6.0-default-v1`, ipucu tavanı `HARD`, UTC saat geri sarma/DST koruması, geciken öncelikli kuyruk sıralaması)
- `app/src/main/java/com/example/domain/learning/AnswerEvaluator.kt` (Unicode NFC, kısaltma eşdeğerliği `c'mon↔come on` / `mustn't↔must not` / `mr↔mister`, kelime düzeyi Levenshtein `MATCH/SUBSTITUTION/INSERTION/DELETION` dikte hizalaması, belirsiz çoktan seçmeli reddi)

**Doğrulanmış 5 Aşamalı Ders Paketi ve Room v3 Göçü:**
- `app/src/main/assets/seed/clip_lessons.v1.json` (3 doğrulanmış CC BY 4.0 pilot sahne × 5 aşama = 15 alıştırma)
- `app/src/main/java/com/example/data/catalog/ClipLessonRepository.kt` (yükleme anında belirsiz çoktan seçmeli reddi)
- `app/src/main/java/com/example/core/db/SceneEntities.kt`, `SceneDao.kt`, `SceneDatabase.kt` (`v2 → v3` kayıpsız `MIGRATION_2_3`, export şema `app/schemas/com.example.core.db.SceneDatabase/3.json`)
- `app/src/main/java/com/example/data/learning/LearningEngineRepository.kt` (transaction + UUID `eventId` idempotent `recordMeasuredAttempt`, öz beyansız `skillSummaries`)

**Arayüz ve Gezinme Entegrasyonu:**
- `app/src/main/java/com/example/feature/lesson/LessonViewModel.kt`, `LessonScreen.kt` (5 aşamalı ders akışı, çevrimdışı `Media3ScenePlayer` 1.0x/0.75x replik dinleme çubuğu, Levenshtein renkli dikte fark şeridi, kademeli ipucu + FSRS tavan notu, ders sonu FSRS dökümü)
- `app/src/main/java/com/example/feature/review/FsrsReviewViewModel.kt`, `FsrsReviewScreen.kt` (öncelikli günlük FSRS-6 tekrar kuyruğu, 4 puanlık canlı aralık önizlemesi, çift dokunuş kilidi, erken pratik modu)
- `app/src/main/java/com/example/SceneLineApplication.kt`, `MainActivity.kt`, `feature/main/MainAppViewModel.kt`, `feature/navigation/SceneNavigation.kt` (`LessonRoute`, `ReviewRoute`), `feature/player/PlayerScreen.kt` (`5 Aşama` düğmesi), `feature/today/TodayScreen.kt` (`5 Aşama` CTA + `Akıllı Tekrar (FSRS-6)` kartı), `feature/progress/ProgressScreen.kt` (ölçülmüş 5 beceri ekseni ile izleme/öz beyanın net ayrımı), `app/src/main/res/values/strings.xml`

**Testler ve Proje Belgeleri:**
- `app/src/test/java/com/example/domain/learning/LearningEngineUnitTest.kt` (`7` birim testi)
- `app/src/test/java/com/example/LearningIntegrationRobolectricTest.kt` (`6` entegrasyon/migration/idempotency/restart/ViewModel + 10 sentetik öğrenici simülasyon testi)
- `app/src/test/java/com/example/LexiconIntegrationRobolectricTest.kt` (`MIGRATION_1_2 → MIGRATION_2_3` zincir güncellemesi)
- `docs/STATUS.md`, `docs/DECISIONS.md` (`ADR-17`, `ADR-18`), `DEGISIKLIK_KAYDI.md`

### 3. Çalıştırılan Komutlar ve Gerçek Çıktılar
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 50s` — **45/45 test geçti** (`0` başarısız, `0` hata, `0` atlanan).
- `compile_applet`: Başarılı (hatasız APK derlemesi).

### 4. Bu Ortamda Test Edilemeyenler
- Canlı cihaz/emülatörde `LessonScreen` içinde `Media3ScenePlayer` canlı sesli dikte çalımı, IME klavye açılışında `imePadding()` kaydırma davranışı, koyu/açık tema + `%200` yazı ölçeği görsel kontrolü ve gerçek insan kullanıcı oturumları (konteynerde `adb`/emülatör erişimi yok; 10 oturum testi sentetik otomasyon simülasyonu olarak `docs/STATUS.md` §5'te açıkça belgelendi).

### 5. Geri Alma (Rollback) Yolu
- `SceneDatabase` v2→v3 geçişi yalnızca yeni `review_events` ve `fsrs_review_states` tablolarını ekler; mevcut A1/A2 tablolarını değiştirmez. `feature/lesson/`, `feature/review/` ve `domain/learning/` izole paketlerdir.

### 6. Sıradaki Aşama
- Kullanıcı **`"Devam"`** yazdığında otomatik olarak **A5 Aşaması** (Çok Kaynaklı İçerik Fabrikası CLI — `tools/content/`) başlatılacaktır.

---

## [2026-12-11 11:04 UTC] — Aşama A5: Çok Kaynaklı İçerik Fabrikası CLI, 12 Kliplik Açık Pilot ve Android Paket Bütünlük Katmanı

### 1. Hedef ve Aşama Sınırı
- `"Devam"` protokolü uyarınca `docs/plan/03_MEDYA_TELIF_ICERIK_HATTI.md`, `04_ALTYAZI_SENKRON_CEVIRI.md` ve `07_ASAMALAR_VE_TESTLER.md` belgelerindeki **yalnızca A5 aşaması** tamamlandı.
- A6 (mikrofon/gölgeleme/yerel ASR) ve A7 (Macrobenchmark/Baseline Profile) kapsam dışında bırakıldı.

### 2. Değiştirilen ve Oluşturulan Dosyalar

**Çok Kaynaklı İçerik Fabrikası CLI (`tools/content/` — Android Çalışma Zamanından Bağımsız):**
- `tools/content/models.py`, `rights_gate.py`, `subtitle_tools.py`, `media_engine.py`, `packager.py`, `cli.py` (10 aşamalı boru hattı: `discover`, `verify-rights`, `ingest`, `transcribe`, `segment`, `translate`, `encode`, `validate`, `publish`, `recheck` + idempotent `build-pilot`)
- `tools/content/recipes/pilot_12_clips.v1.json` (küratörlü 12 sahne tarifi)
- `tools/content/test_content_factory.py` (`11` birim ve gerçek FFmpeg fikstür testi)

**Doğrulanmış 12 Kliplik Çok Kaynaklı Pilot ve QA Raporu (`13.28 MB`):**
- `app/src/main/assets/seed/media/sf_scene_04_campsite_rules.mp4` .. `sf_scene_08_friend_of_forest.mp4` + `tos_scene_01_follow_passions.mp4` .. `tos_scene_04_lesson_learned.mp4` (9 yeni doğrulanmış H.264/yuv420p/AAC/+faststart klip + 9 gerçek kare küçük resmi `seed/thumbs/*.jpg`)
- `app/src/main/assets/seed/pilot_catalog.v1.json` (`12` klip, `sourcesById` altında CC BY 4.0 *Sprite Fright* + CC BY 3.0 *Tears of Steel*)
- `app/src/main/assets/seed/pack_manifest.v1.json` (`sceneline_open_pilot_v1` v`1.1.0`, `25` dosyanın gerçek SHA-256 ve bayt kaydı)
- `docs/content_qa_report.v1.json` (12/12 PASS `ffprobe`/`volumedetect`/SHA-256/cue/hak raporu)

**Android İçerik Paketi Bütünlük, İndirme Politikası ve Hak İptali Katmanı:**
- `app/src/main/java/com/example/core/model/PackModels.kt`
- `app/src/main/java/com/example/core/pack/PackIntegrityValidator.kt` (SHA-256, Zip-Slip, zip-bomb, HTTPS/YouTube URL engeli, disk tamponu, atomik promotion/rollback, hak iptali filtresi)
- `app/src/main/java/com/example/data/pack/ContentPackManager.kt` (canlı gömülü paket SHA-256 denetimi, HTTP 206 Range devamlı indirme, iptalde `.part` koruma, Wi-Fi-only ve 250 MB kota politikası, bozuk paket geri alma, silme, öğrenme geçmişini koruyan hak iptali)
- `app/src/main/java/com/example/core/network/NetworkConnectivityMonitor.kt` (`isUnmeteredWifiNow()`)
- `app/src/main/java/com/example/core/model/SceneModels.kt`, `core/prefs/UserPreferencesRepository.kt` (`wifiOnlyDownloads`, `storageQuotaMb`)
- `app/src/main/java/com/example/data/catalog/SeedCatalogDto.kt`, `PilotCatalogRepository.kt` (çok kaynaklı `sourcesById` + `APPROVED` hak kapısı), `ClipLessonRepository.kt` & `feature/lesson/LessonViewModel.kt` (yeni 9 sahne için replik tabanlı aktif ders yedeği)
- `app/src/main/java/com/example/SceneLineApplication.kt`, `MainActivity.kt`, `feature/main/MainAppViewModel.kt`, `feature/navigation/SceneNavigation.kt`, `feature/library/LibraryScreen.kt`, `app/src/main/res/values/strings.xml`

**Testler ve Proje Belgeleri:**
- `app/src/test/java/com/example/core/pack/ContentPackUnitTest.kt` (`6` JVM testi)
- `app/src/test/java/com/example/ContentPackIntegrationRobolectricTest.kt` (`4` Robolectric entegrasyon testi)
- `app/src/test/java/com/example/SceneLineRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt`, `LearningIntegrationRobolectricTest.kt` (12 kliplik çok kaynaklı katalog güncellemeleri)
- `docs/STATUS.md`, `docs/DECISIONS.md` (`ADR-19`, `ADR-20`), `DEGISIKLIK_KAYDI.md`

### 3. Çalıştırılan Komutlar ve Gerçek Çıktılar
- `python3 tools/content/cli.py build-pilot --recipe tools/content/recipes/pilot_12_clips.v1.json --assets-root app/src/main/assets --report-out docs/content_qa_report.v1.json --cache-dir /tmp/sceneline_ingest_cache`: **SUCCESS** (2 kaynak SHA-1 kriptografik doğrulandı, 12/12 klip QA PASS, toplam `13.28 MB`).
- `python3 -m unittest discover -s tools/content -v`: **11/11 test geçti** (`8.224s`).
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 28s` — **55/55 test geçti** (`0` başarısız, `0` hata, `0` atlanan).
- `compile_applet`: Başarılı (hatasız APK derlemesi).

### 4. Bu Ortamda Test Edilemeyenler
- Canlı Android emülatör / fiziksel cihazda yeni 9 sahnenin donanım dekoder oynatımı, Kütüphane sekmesinde canlı `SHA-256 Bütünlüğünü Doğrula` görsel denetimi ve gerçek harici sunucuda ağ kesintisi sonrası HTTP 206 devam testi (`adb`/emülatör erişimi yok; `docs/STATUS.md` §5'te listelendi).

### 5. Geri Alma (Rollback) Yolu
- `tools/content/` Android çalışma zamanından tamamen ayrıdır; `SceneDatabase` v3 ve `LexiconDatabase` v1 şemalarında hiçbir değişiklik yapılmamıştır.

### 6. Sıradaki Aşama
- Kullanıcı **`"Devam"`** yazdığında otomatik olarak **A6 Aşaması** (Mikrofon, gölgeleme, ses dalgası ve isteğe bağlı yerel ASR) başlatılacaktır.

---

## [2026-12-11 13:26 UTC] — Aşama A6: Konuşma (Gölgeleme Stüdyosu), Ses Dalgası Karşılaştırması, Doğrulanmış Kelime Zamanlaması ve Opsiyonel Cihaz-İçi ASR

### 1. Hedef ve Aşama Sınırı
- `"Devam"` protokolü uyarınca `docs/plan/02_URUN_UX_VE_RAKIPLER.md`, `04_ALTYAZI_SENKRON_CEVIRI.md`, `05_ANDROID_MIMARI_VE_VERI.md`, `07_ASAMALAR_VE_TESTLER.md` ve `09_TASARIM_MARKA_LOGO_MOTION.md` belgelerindeki **yalnızca A6 aşaması** tamamlandı.
- A7 kapsamı (Macrobenchmark, Baseline Profile, yayın hazırlığı) bir sonraki `"Devam"` komutuna bırakıldı.

### 2. Değiştirilen ve Oluşturulan Dosyalar

**İzin, Alan Modelleri ve Doğrulanmış Kelime Düzeyi Zamanlama:**
- `app/src/main/AndroidManifest.xml` (`RECORD_AUDIO` — yalnızca çalışma zamanında Kayıt dokunuşunda istenir; arka plan kaydı yok)
- `app/src/main/java/com/example/core/model/SceneModels.kt` (`WordTiming`, `SceneCue.wordTimings`, `hasVerifiedWordTimings`)
- `app/src/main/java/com/example/core/model/LearningModels.kt` (`ExerciseTaskType.SHADOWING_PRACTICE`)
- `app/src/main/java/com/example/core/model/SpeechModels.kt` (`MicPermissionState`, `ShadowingCapturePhase`, `ShadowingPlaybackRole`, `WaveformSummary`, `ShadowingRecording`, `ShadowingPacingComparison`, `LocalAsrAvailability`, `ShadowingAsrComparison`, `LocalAsrModelSpec`, `DeviceAsrReadiness`, `LocalAsrDownloadState`)
- `app/src/main/java/com/example/data/catalog/SeedCatalogDto.kt`, `PilotCatalogRepository.kt` (opsiyonel `PilotWordTimingDto` eşlemesi)
- `app/src/main/java/com/example/domain/timing/CueTimelineIndex.kt` (`activeWordOrdinalAt` — yalnızca `FORCED_ALIGNMENT`/`MANUAL` doğrulamalı zamanlarda vurgu, sahte karaoke yok)

**Native PCM Ses Kaydı, Ses Odağı, Dalga Formu Analizi ve Yerel Saklama:**
- `app/src/main/java/com/example/core/speech/WavAudioCodec.kt` (16 kHz 16-bit mono RIFF WAV okuma/yazma, RMS dalga çubukları, dahili duraklama tespiti, nesnel süre/tempo karşılaştırması — sahte telaffuz `%` puanı yok)
- `app/src/main/java/com/example/core/speech/AudioFocusController.kt` (`AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE`, API 24+/26+ uyumlu, dış ses odağı kaybında temiz durdurma)
- `app/src/main/java/com/example/core/speech/ShadowingAudioRecorder.kt` (`AndroidPcmShadowingRecorder` — her başlangıçta canlı izin yeniden kontrolü, 20 sn tavanı, canlı RMS akışı, garantili `finally` kaynak bırakma)
- `app/src/main/java/com/example/core/speech/ReferenceAudioWaveformExtractor.kt` (`MediaExtractor` + `MediaCodec` ile gömülü lisanslı MP4 kliplerden gerçek PCM dalga formu çıkarımı; çözücü yoksa sahte çubuk üretmez)
- `app/src/main/java/com/example/core/speech/LocalRecordingPlayer.kt` (`AndroidWavAudioTrackPlayer` — gerçek ilerleme ve ses odağı)
- `app/src/main/java/com/example/data/speech/ShadowingRecordingStore.kt` (`ShadowingMediaPolicy` `ONLINE_YOUTUBE` engeli + `filesDir/shadowing_recordings/` sandbox, tekil/toplu silme, `.tmp` dosyalarını kotadan ayrı temizleyen 24 saat / 12 dosya kısa saklama politikası)

**Opsiyonel Cihaz-İçi ASR, Hesaplama Korumaları ve Spike Belgesi:**
- `app/src/main/java/com/example/core/speech/LocalAsrEngine.kt` (`ShadowingTranscriptComparator` dürüst kelime farkı + telaffuz feragatnamesi, `AndroidDeviceComputeMonitor` ABI/RAM/API 29+ termal koruma, `AndroidOnDeviceAsrEngine` Android 13+ yalnızca cihaz-içi çevrimdışı tanıma)
- `app/src/main/java/com/example/data/speech/AsrModelManager.kt` (açık lisanslı `whisper.cpp` MIT / `sherpa-onnx` Apache-2.0 kataloğu, Play DCL `.so`/`.dex`/`.jar`/`.apk` indirme engeli, HTTPS `HTTP 206 Range` devam/iptal, SHA-256 doğrulama + geri alma, `jniRuntimeCompiled = false` dürüst kapısı)
- `docs/a6_asr_spike.md` (Android cihaz-içi tanıma, `whisper.cpp` ve `sherpa-onnx` teknik kıyas + fiziksel cihaz NDK benchmark ölçütleri)

**Gölgeleme Stüdyosu Arayüzü, Oynatıcı ve İlerleme Entegrasyonu:**
- `app/src/main/java/com/example/feature/shadowing/ShadowingViewModel.kt`, `WaveformComparisonCanvas.kt`, `ShadowingScreen.kt` (çalışma zamanı mikrofon izni, Pasif Gölgeleme Modu, çift `Canvas` ses dalgası, `1.0×` / `0.75×` referans dinleme, `A → B` sırayla karşılaştırma, tekil/tüm kayıt silme, `SHADOWING_SELF` öz değerlendirme, opsiyonel yerel ASR kartı, `ON_STOP` arka plan temizliği)
- `app/src/main/java/com/example/feature/player/InteractiveSubtitleText.kt`, `PlayerViewModel.kt`, `PlayerScreen.kt` (doğrulanmış `activeWordOrdinal` vurgusu + üst çubukta 48dp `Gölgeleme` düğmesi)
- `app/src/main/java/com/example/SceneLineApplication.kt`, `feature/navigation/SceneNavigation.kt` (`ShadowingRoute`), `data/learning/LearningEngineRepository.kt`, `feature/main/MainAppViewModel.kt`, `feature/progress/ProgressScreen.kt` (`shadowingSelfEvalCount` ölçülmüş sınav becerilerinden ayrı gösterilir), `app/src/main/res/values/strings.xml`

**Testler ve Proje Belgeleri:**
- `app/src/test/java/com/example/core/speech/SpeechAndTimingUnitTest.kt` (`6` JVM birim testi)
- `app/src/test/java/com/example/ShadowingIntegrationRobolectricTest.kt` (`4` Robolectric entegrasyon testi)
- `ExampleRobolectricTest.kt`, `SceneLineRobolectricTest.kt`, `LexiconIntegrationRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt` (çevrimdışı `/root/.m2` önbelleğiyle deterministik `@Config(sdk = [34])` sabitlemesi)
- `docs/STATUS.md`, `docs/DECISIONS.md` (`ADR-21`, `ADR-22`), `DEGISIKLIK_KAYDI.md`

### 3. Testler Sırasında Yakalanan Gerçek Hatalar ve Düzeltmeler
- `AsrModelManager.downloadModelWeights` içinde `PackIntegrityValidator.hasSufficientDiskSpace` parametre sırasının ters çağrıldığı birim testiyle yakalanıp adlandırılmış argümanlarla düzeltildi.
- `ShadowingRecordingStore.pruneExpiredRecordings` içinde `.tmp` artık dosyalarının `.wav` kota sırasını tüketmesi testle yakalanıp `.tmp` temizliği `.wav` sayımından ayrıldı.

### 4. Çalıştırılan Komutlar ve Gerçek Çıktılar
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 18s` — **65/65 test geçti** (`0` başarısız, `0` hata, `0` atlanan).
- `compile_applet`: Başarılı (hatasız APK derlemesi).

### 5. Bu Ortamda Test Edilemeyenler
- Canlı mikrofonla `AudioRecord` / `AudioTrack` ve gerçek dış çağrı `AudioFocus` kesintisi, donanım `MediaCodec` ile gömülü MP4 dalga formu çıkarımı, Android 13+ canlı cihaz-içi `SpeechRecognizer` ve fiziksel ARM64 cihazda `whisper.cpp` NDK/JNI soğuk açılış/RAM/termal/WER benchmark'ı (`adb`/emülatör/mikrofon donanımı konteynerde yok; `docs/STATUS.md` §5'te listelendi).

### 6. Geri Alma (Rollback) Yolu
- `core/speech/`, `data/speech/` ve `feature/shadowing/` izole paketlerdir; Room şemaları (`SceneDatabase` v3 ve `LexiconDatabase` v1) değiştirilmemiştir (`SHADOWING_SELF` mevcut `review_events` / `fsrs_review_states` tablolarını `SELF_REPORT` kanıt kaynağıyla kullanır).

### 7. Sıradaki Aşama
- Kullanıcı **`"Devam"`** yazdığında otomatik olarak **A7 Aşaması** (Performans, Macrobenchmark/Baseline Profile, erişilebilirlik/pil/bellek denetimi ve yayın hazırlığı) başlatılacaktır.

---

## [2026-12-11 13:55 UTC] — Aşama A7: Premium Ürün Kalitesi, Kişisel Kapsama, Klip Öncesi Deste, R8, Baseline Profile ve Yayın Hazırlığı

### 1. Hedef ve Aşama Sınırı
- `"Devam"` protokolü uyarınca `docs/plan/02_URUN_UX_VE_RAKIPLER.md`, `05_ANDROID_MIMARI_VE_VERI.md`, `07_ASAMALAR_VE_TESTLER.md` ve `09_TASARIM_MARKA_LOGO_MOTION.md` belgelerindeki **A7 aşaması** (ana yol haritasının son aşaması) tamamlandı.
- Google Play Store'a yükleme veya harici yayın yapılmadı; tüm yayın kapıları `docs/release_checklist.md` içine kaydedildi.

### 2. Değiştirilen ve Oluşturulan Dosyalar

**Kişisel Sözlük Kapsaması, Klip Öncesi Deste, Kök Duyarlı Arama ve İleri Analitik:**
- `app/src/main/java/com/example/core/model/AnalyticsModels.kt` (`ClipCoverageReport`, `PreClipDeckItem`, `PreClipDeck`, `SceneWordSearchMatch`, `DailyStudyPoint`, `FsrsDistributionSummary`)
- `app/src/main/java/com/example/domain/analytics/PersonalCoverageAnalyzer.kt` (token vs benzersiz içerik kökü vs özel isim vs OOV kapsaması, çalışılmamış kelimeleri öne alan Klip Öncesi Deste üretici, kök/çekim duyarlı `searchScenesByWordOrLemma`, `SELF_REPORT` hariç 7 günlük ölçülmüş aktivite ve FSRS olgunluk dağılımı)
- `app/src/main/java/com/example/feature/discover/PreClipDeckSheet.kt` (ModalBottomSheet, dürüst kapsama şeridi, replik bağlamlı 48dp kaydetme butonları, "Sahneyi Aç" akışı)
- `app/src/main/java/com/example/feature/today/TodayScreen.kt` (Hızlı Devam — `primaryProgress.lastPositionMs` ile kaldığı milisaniyeden açılış, dinamik `CC BY 4.0 / CC BY 3.0` lisans etiketi, Klip Öncesi Deste erişimi ve kişisel kapsama etiketi)
- `app/src/main/java/com/example/feature/discover/DiscoverScreen.kt` (kök/çekim duyarlı Kelime→Sahne arama + eşleşen replik önizlemesi ve doğrudan `startMs` sıçraması, aksan filtre çipleri `EN-GB`/`EN-US`, tablet `≥ 840dp` 2 sütunlu ızgara, Klip Öncesi Deste)
- `app/src/main/java/com/example/feature/progress/ProgressScreen.kt` (Son 7 Gün Ölçülmüş Çalışma `Canvas` çubuk grafiği, FSRS kart olgunluk dağılım şeridi ve Kişisel Katalog Kapsaması kartı)
- `app/src/main/java/com/example/data/learning/SavedLexiconRepository.kt` (`saveItem` Klip Öncesi Deste kaydetme yardımcısı)

**Yerel SAF İlerleme Dışa Aktarma, Depolama/Kota, Gizlilik Dışlamaları ve Hak Bildirimleri:**
- `app/src/main/java/com/example/data/learning/ProgressExportService.kt` (Android SAF `CreateDocument` için sıfır depolama izinli JSON dışa aktarma; medya, altyazı metni ve ses kayıtları kesinlikle hariç)
- `app/src/main/java/com/example/core/prefs/UserPreferencesRepository.kt` (`setStorageQuotaMb`)
- `app/src/main/java/com/example/feature/settings/SettingsSheet.kt` (kaydırılabilir ayarlar, Wi-Fi-only anahtarı, `100 / 250 / 500 MB` kota çipleri, paket + gölgeleme kayıt boyutu ve tek dokunuşla kayıt temizliği, SAF JSON dışa aktarma, `AttributionsAndPrivacyDialog`)
- `app/src/main/java/com/example/SceneLineApplication.kt`, `MainActivity.kt` (`ReportDrawnWhen` TTFD sinyali), `feature/main/MainAppViewModel.kt`, `feature/navigation/SceneNavigation.kt`, `app/src/main/res/values/strings.xml`
- `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml` (`shadowing_recordings/`, `content_packs/`, `asr_models/`, `sceneline_lexicon.v1.db` bulut yedeği ve cihaz transferi dışlamaları)

**Release R8, ProGuard ve ART Baseline Profile:**
- `app/proguard-rules.pro` (`@JavascriptInterface` / `YouTubeScenePlayer$YouTubeJsBridge`, `kotlinx.serialization`, Room, stack trace satır numaraları koruması; release'te `Log.v`/`Log.d` temizliği)
- `app/build.gradle.kts` (`buildTypes.release` içinde `isMinifyEnabled = true` ve `isShrinkResources = true`; `signingConfigs` ve `applicationId` dokunulmadı)
- `app/src/main/baseline-prof.txt` (ART HRF başlangıç ve sıcak yol profili)

**Testler ve Yayın/Karşılaştırma Belgeleri:**
- `app/src/test/java/com/example/domain/analytics/AnalyticsAndStressUnitTest.kt` (`4` JVM testi: Kelime→Sahne arama, 7 günlük ölçülmüş aktivite + FSRS dağılımı, SAF JSON gizlilik sınırı, 50.000 replik stres + 20 dk simüle FSRS oturumu)
- `app/src/test/java/com/example/ReleaseReadinessRobolectricTest.kt` (`3` Robolectric testi: 12 gerçek sahne kişisel kapsama & Klip Öncesi Deste, `MainAppViewModel` Hızlı Devam + Deste kaydetme + SAF export, Play Policy izin/cleartext/metadata/gizli anahtar taraması)
- `docs/release_checklist.md`, `docs/benchmark.md`, `docs/STATUS.md`, `docs/DECISIONS.md` (`ADR-23`, `ADR-24`), `DEGISIKLIK_KAYDI.md`

### 3. Doğrulama Sırasında Yakalanan Gerçek Hatalar ve Düzeltmeler
- `:app:expandReleaseArtProfileWildcards` görevinde `baseline-prof.txt` içindeki 3 sınıf kuralında geçersiz `P` öneki (`PLcom/example/...;`) tespit edilip geçerli ART HRF sınıf kuralına (`Lcom/example/...;`) düzeltildi ve release R8 + ART profil derlemesi tamamen yeşile döndü.
- `ReleaseReadinessRobolectricTest` içinde `PreClipDeck` sıralamasının çalışılmamış kelimeleri ilk 6 slota öne aldığı doğrulandı ve birleştirilmiş manifest izin kapısı standart AndroidX normal izinleri (`WAKE_LOCK`, `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) ile geniş depolama/medya/konum/kamera yasaklarını netleştirdi.

### 4. Çalıştırılan Komutlar ve Gerçek Çıktılar
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 21s` — **72/72 test geçti** (`0` başarısız, `0` hata, `0` atlanan).
  - `A7_STRESS_50K_CUES`: `p50=0.0014 ms`, `p95=0.0045 ms` (`50.000` replik × `2.000` rastgele sorgu).
  - `A7_COVERAGE_12_CLIPS`: Sıcak SQLite `196.55 ms` toplam (`16.38 ms/klip`); soğuk Robolectric `3010.84 ms` (`250.90 ms/klip`).
- `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain`: `BUILD SUCCESSFUL in 2m 33s`.
- `compile_applet`: Başarılı (`Build succeeded - the applet is compiled`).

### 5. Bu Ortamda Test Edilemeyenler
- Fiziksel Android 13+ cihazda Macrobenchmark `BaselineProfileRule` profil yenilemesi, soğuk/sıcak açılış TTFD & `JankStats`, Android Profiler 20–30 dk PSS bellek/pil/termal testi, canlı TalkBack + `%200` yazı ölçeği + SAF `CreateDocument` dosya seçici akışı ve kullanıcı anahtarıyla imzalı Play AAB (`docs/release_checklist.md` §6 ve `docs/STATUS.md` §5'te listelendi).

### 6. Geri Alma (Rollback) Yolu
- `domain/analytics/`, `ProgressExportService.kt`, `PreClipDeckSheet.kt` ve `baseline-prof.txt` izole eklemelerdir; Room şemaları (`SceneDatabase` v3, `LexiconDatabase` v1) ve kullanıcı verisi etkilenmemiştir.

### 7. Sonraki Durum
- Ana yol haritasının tüm aşamaları (`A0–A7`) tamamlanmıştır. Bir sonraki **`"Devam"`** komutu yeni büyük özellik eklemeden §13.7 sürekli kalite, uyarı temizliği, güvenlik ve erişilebilirlik denetimini yürütecektir.

---

## [2026-12-11 14:07 UTC] — §13.7 Kalite, Güvenlik, Erişilebilirlik ve Sıfır-Uyarı Denetimi #1

### 1. Yapılan İyileştirmeler ve Hata Düzeltmeleri
- **İndirme URL & HTTP Yönlendirme Güvenliği:** `PackIntegrityValidator.validateDownloadUrl` içine loopback (`localhost`, `127.0.0.1`, `[::1]`), RFC1918 özel ağ (`10/8`, `172.16/12`, `192.168/16`), link-local/metadata (`169.254.169.254`) ve gömülü kimlik bilgisi (`user:pass@host`) engeli eklendi. `HttpsPackHttpTransport` ve `DefaultAsrModelHttpClient` içinde otomatik yönlendirme kapatılarak (`instanceFollowRedirects = false`) her yönlendirme adımı (maks. 5) HTTPS/genel sunucu ve çalıştırılabilir dosya (`.so`/`.dex`/`.jar`/`.apk`) yasaklarına göre yeniden doğrulandı.
- **Klip Öncesi Deste → Sahneye Dönüş Hatası Düzeltmesi:** `MainAppViewModel.savePreClipDeckItem` artık `sourceClipTitle` ve `sourceCueStartMs` alanlarını da kaydeder; böylece Klip Öncesi Deste'den kaydedilen kelimeler `Kütüphane → Kelimelerim` ekranından doğrudan ilgili sahne zaman koduna zıplayabilir.
- **Sıfır Derleyici Uyarısı & Tasarım Token Uyumu:** `ShadowingAudioRecorder.kt` (4 uyarı), `PlayerScreen.kt` (4 uyarı) ve `LibraryScreen.kt` (`Icons.AutoMirrored.Outlined.MenuBook`) uyarıları tamamen temizlendi; `YouTubeStudyScreen.kt` içindeki sabit `Color(0xFF0B1018)` renk kodu `SceneTheme.colors.videoStageBackdrop` tasarım tokenına taşındı; `SettingsSheet.kt` ve `PreClipDeckSheet.kt` alt içeriklerine `navigationBarsPadding()` eklendi.
- **Regresyon Testleri:** `ContentPackUnitTest` (özel ağ/loopback/metadata/kimlik URL engeli) ve `ReleaseReadinessRobolectricTest` (Pre-Clip kayıtlarında `sourceClipTitle`/`sourceCueStartMs` kalıcılığı) genişletildi.

### 2. Doğrulama Çıktıları
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 46s` — **73/73 test geçti** (`0` başarısız, `0` hata, **0 derleyici uyarısı**).
- `./gradlew :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain`: `BUILD SUCCESSFUL in 2m 30s` (**0 release derleyici uyarısı**).
- `compile_applet`: Başarılı (`Build succeeded - the applet is compiled`).

---

## [2026-12-11 15:44 UTC] — Çevrimiçi Sıralı YouTube "Sahne Akışı" (24 Tam Altyazılı Sahne · 113 Replik)

### 1. Kullanıcı Talebi ve Kapsam
- Uygulama çevrimiçi açıldığında kullanıcıyı doğrudan özenle seçilmiş, tamamı doğrulanmış resmî YouTube film kesitlerinden ve tam zaman kodlu EN + TR altyazılardan oluşan sıralı **"Sahne Akışı"** ekranıyla karşılamak; kesitler arasında tek dokunuşla (`Önceki`, `Sonraki Sahne`, `Kuyruk`, `Tekrar`, `Döngü`, `Oto-Geçiş`) akıcı geçiş sağlamak.

### 2. Değiştirilen ve Oluşturulan Dosyalar
- **24 Doğrulanmış Tam Altyazılı Sahne Kataloğu:** `app/src/main/assets/seed/youtube_references.v1.json` (`2026.12.11-youtube-feed-24` — 5 resmî Blender YouTube filminden `_cMxraX_5RE`, `Y-rmzh0PI3c`, `R6MlUcmOul8`, `eRsGyueVLvQ`, `TLkA0RELQ1g` oEmbed HTTP 200 + Wikimedia Commons CC BY `TimedText` EN SRT doğrulamalı **24 sahne / 113 replik**, `A2`–`C1`, doğal Türkçe çeviriler, dil notları ve odak kelimeler).
- **Yerinde YouTube Kesit Geçişi:** `YouTubeIFrameHtmlBuilder.kt` (`window.sceneLineLoadSegment` resmi `loadVideoById`/`cueVideoById`, JS `videoId` regex savunması, `150 ms` canlı altyazı zaman yoklaması) ve `YouTubeScenePlayer.kt` (WebView'i sıfırlamadan kesit değiştirme, `onBridgeReady` ile `hasLoadedHtml` bütünlüğü, kesit sonu `PlaybackPhase.ENDED` ve güvenli yeniden başlatma).
- **Sıralı Sahne Akışı UI ve Durum Yönetimi:** `feature/youtube/YouTubeFeedViewModel.kt`, `feature/youtube/YouTubeFeedScreen.kt`, `feature/youtube/YouTubeSceneQueueSheet.kt`, `feature/youtube/YouTubeStudyScreen.kt` (paylaşılan uyumlu fallback kartı), `feature/navigation/SceneNavigation.kt` (`FeedRoute` — Tab #1 `Akış` ve açılış ekranı `startDestination = FeedRoute`), `app/src/main/res/values/strings.xml`.
- **Testler ve Belgeler:** `YouTubePolicyUnitTest.kt`, `YouTubeIntegrationRobolectricTest.kt`, `docs/STATUS.md`, `docs/DECISIONS.md` (`ADR-25`), `DEGISIKLIK_KAYDI.md`.

### 3. Doğrulama Çıktıları
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 24s` — **74/74 test geçti** (`0` başarısız, `0` hata, **0 Kotlin derleyici uyarısı**).
- `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain`: `BUILD SUCCESSFUL` (**0 release derleyici uyarısı**).
- `compile_applet`: Başarılı (`Build succeeded - the applet is compiled`).

---

## [2026-12-11 15:54 UTC] — Gerçek Cihaz YouTube WebView ve Ağ Bağlantısı Kök Neden Düzeltmesi

### 1. Gerçek Telefonda Tespit Edilen 6 Kök Neden
1. `YouTubeScenePlayer.shouldOverrideUrlLoading`, YouTube'un iç çocuk `iframe` yönlendirmelerini (`request.isForMainFrame == false`) ana çerçeve kuralıyla kesip bozuyordu.
2. `YouTubeUrlValidator.isAllowedSubresourceUrl`, HTML5 MSE video akışı için zorunlu `blob:https://...`, `data:image/...`, `about:blank` ve resmi Google/YouTube alan adlarına (`*.google.com`, `*.googlesyndication.com`, `*.googleusercontent.com`, `*.googleadservices.com`, `*.gvt1.com`) `403 Forbidden` dönüyordu; ayrıca sentetik origin'deki `/favicon.ico` isteği gerçek DNS aramasına düşüyordu.
3. `YouTubeIFrameHtmlBuilder` içinde `<script src="https://www.youtube.com/iframe_api">` etiketi `window.onYouTubeIframeAPIReady` tanımından önce yer aldığı için yarış durumu (race condition) oluşabiliyordu ve betik yükleme hatası (`onerror`) / zaman aşımı bildirilmiyordu.
4. `onReceivedError` her türlü yerel/iptal hatasını genel `"Bağlantı kesildi"` kartına çevirip `WebView`'i söküyordu; `ON_RESUME` yaşam döngüsünde `webView.onResume()` / `resumeTimers()` çağrılmadığı için arka plandan dönünce WebView donuyordu.
5. `mediaPlaybackRequiresUserGesture = true`, üçüncü taraf çerezlerinin kapalı kalması (`CookieManager.setAcceptThirdPartyCookies`), `LOAD_NO_CACHE` ve açık `android:hardwareAccelerated="true"` eksikliği gerçek cihazlarda oynatımı ve sahne geçişlerini engelliyordu.
6. `AndroidNetworkConnectivityMonitor` belirli taşıma listesi dışındaki ağları (USB/BT paylaşım vb.) veya OEM `SecurityException` durumlarını yanlışlıkla çevrimdışı sayabiliyordu; ağ geri geldiğinde otomatik kurtarma yoktu ve `"Yeniden Dene"` butonu da bu kontrolü aşamıyordu.

### 2. Yapılan Düzeltmeler
- `YouTubeUrlValidator.kt`: `isAllowedSubframeNavigation` eklendi; `blob:https://...`, güvenli `data:` (HTML hariç), `about:blank` ve tüm resmi YouTube/Google player CDN alan adlarına izin verildi; `http://`, `file://`, `content://`, `javascript:`, `intent:` ve yabancı alan adları kesin engelli kaldı.
- `YouTubeIFrameHtmlBuilder.kt`: `<link rel="icon" href="data:," />` eklendi, `window.onYouTubeIframeAPIReady` önce kaydedilip `iframe_api` dinamik yüklendi, `onerror` ve 15 sn zaman aşımı için `onApiLoadError` tanı köprüsü eklendi.
- `YouTubeScenePlayer.kt`: Çocuk iframe yönlendirmeleri ayrıldı, sentetik origin isteklerine anında `204 No Content` dönüldü, `CookieManager` 3. parti çerezleri + donanım katmanı + `LOAD_DEFAULT` + `mediaPlaybackRequiresUserGesture = false` (ilk açılış yine `autoplay: 0`) ayarlandı, `onHostResumed()` ve dürüst SSL/ağ tanı mesajları eklendi.
- `AndroidManifest.xml`: `android:hardwareAccelerated="true"` açıkça eklendi.
- `NetworkConnectivityMonitor.kt`, `YouTubeFeedViewModel.kt`, `YouTubeStudyViewModel.kt`, `YouTubeFeedScreen.kt`, `YouTubeStudyScreen.kt`: Taşıma ayrımı olmaksızın `NET_CAPABILITY_INTERNET` kontrolü + OEM hata koruması, ağ geri gelince otomatik kurtarma, `"Yeniden Dene"` ile doğrudan WebView denemesi ve `ON_RESUME` geri yüklemesi eklendi.

### 3. Doğrulama Çıktıları
- `./gradlew :app:testDebugUnitTest --console=plain`: `BUILD SUCCESSFUL in 43s` — **75/75 test geçti** (`0` başarısız, `0` hata, **0 derleyici uyarısı**).
- `./gradlew :app:compileReleaseKotlin --console=plain`: `BUILD SUCCESSFUL in 13s` (**0 release uyarısı**).
- `compile_applet`: Başarılı (`Build succeeded - the applet is compiled`).
- **Dürüstlük Notu:** Bu konteynerde fiziksel telefon/ADB erişimi olmadığından canlı YouTube oynatımı konteyner içinde yürütülemedi; değişiklikler 75 birim/Robolectric testi ve gerçek debug/release derlemesiyle doğrulandı.

---

## [2026-12-11 16:07 UTC] — Gerçek Telefon Ekran Görüntüsündeki `net::ERR_HTTP_RESPONSE_CODE_FAILURE` Kesin Kök Neden Düzeltmesi

### 1. Ekran Görüntüsüyle Kesinleşen Kök Nedenler
1. **Ana Hata (`data:text/html;charset=utf-8;base64,` → `net::ERR_HTTP_RESPONSE_CODE_FAILURE`):** `WebView.loadDataWithBaseURL(...)` Android Chromium içinde kendi HTML'imizi `data:text/html;charset=utf-8;base64,...` olarak ana çerçeve isteği biçiminde `WebViewClient.shouldInterceptRequest` metoduna geçiriyordu. `YouTubeUrlValidator.isAllowedSubresourceUrl` ise `data:text/html` şemasını reddettiği için **kendi oynatıcı HTML'imize `403 Forbidden` dönüyorduk**; Chromium da bunu doğrudan `"Webpage not available — net::ERR_HTTP_RESPONSE_CODE_FAILURE"` ekranına çeviriyordu.
2. **Bölgesel Google Alan Adı Eksikliği (Türkiye):** `YouTubeUrlValidator` yalnızca `.google.com` uzantısına izin verdiği için Türkiye'deki cihazlarda YouTube/Google'ın çerez/onay yönlendirmelerinin kullandığı `www.google.com.tr`, `accounts.google.com.tr`, `consent.google.com.tr` gibi bölgesel ccTLD istekleri `403` ile kesiliyordu.
3. **Uygulama İçi Duraklatmada WebView Donma Riski:** `pause()` (ör. altyazıda kelimeye dokunma) içinde çağrılan `webView.onPause()`, WebView'in JS motorunu dondurarak kullanıcının oynatıcı içindeki Oynat tuşuna basmasını zorlaştırabiliyordu.

### 2. Yapılan Düzeltmeler
- `YouTubeIFrameHtmlBuilder.kt` & `YouTubeScenePlayer.kt`:
  - `loadDataWithBaseURL` yerine `WebViewAssetLoader` mimarisiyle **sentetik gerçek HTTPS sayfası** (`https://com.aistudio.sceneline.kxmrqv/player.html?v=<seq>`) doğrudan `shouldInterceptRequest` içinden `HTTP 200 OK` (`text/html`, `Referrer-Policy: strict-origin-when-cross-origin`, `Cache-Control: no-store`) olarak servis edildi. Böylece `data:text/html;base64` tamamen ortadan kalktı, gerçek HTTPS `origin`/`Referer` garanti altına alındı ve DNS sorgusu oluşmuyor.
  - Derinlik savunması olarak ana çerçeve (`request.isForMainFrame == true`) `data:text/html` istekleri hiçbir koşulda `403` ile engellenmeyecek şekilde korundu; `/favicon.ico` gibi diğer yerel yollar `204 No Content` döner.
  - `pause()` (yalnızca JS duraklatma) ile `onHostPaused()` (JS duraklatma + `webView.onPause()`) birbirinden ayrıldı (`YouTubeFeedViewModel` ve `YouTubeStudyViewModel` güncellendi).
  - `WebChromeClient.getDefaultVideoPoster()` koyu `1x1` bitmap döndürecek şekilde eklendi.
- `YouTubeUrlValidator.kt`: Bölgesel Google ccTLD alan adları (`google.com.tr`, `accounts.google.com.tr`, `google.co.uk`, `google.de` vb. — sahte `evil-google.com.tr` ve `google.com.evil.com` hariç) ile `.googletagmanager.com`, `.googletagservices.com`, `.withgoogle.com`, `.gvt2.com`, `.yt.be` eklendi.
- `YouTubeIntegrationRobolectricTest.kt` & `YouTubePolicyUnitTest.kt`: `webView.webViewClient.shouldInterceptRequest(...)` ve `shouldOverrideUrlLoading(...)` metotlarını doğrudan çağıran regresyon testleri eklendi.

### 3. Doğrulama Çıktıları
- `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain`: `BUILD SUCCESSFUL in 45s` — **76/76 test geçti** (`0` başarısız, `0` hata, **0 derleyici uyarısı**).
- `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain`: `BUILD SUCCESSFUL in 2m 20s`.
- `compile_applet`: Başarılı (`Build succeeded - the applet is compiled`).

---

## [2026-12-11 16:20 UTC] — Özel Sinema Oynatıcı Kontrolleri, Otomatik Oynatma, Video İçi Doğal Altyazı ve Kesintisiz Tam Ekran

### 1. Yapılan Geliştirmeler (Çalışan HTTPS WebView Bağlantısı Korundu)
- **Resmî IFrame API Yapılandırması (`YouTubeIFrameHtmlBuilder.kt`, `YouTubeScenePlayer.kt`):**
  - Çalışan `https://com.aistudio.sceneline.kxmrqv/player.html` bellek içi HTTPS servisi ve güvenlik politikasına dokunulmadı.
  - `controls: 0`, `fs: 0`, `disablekb: 1`, `cc_load_policy: 0`, `iv_load_policy: 3`, `autoplay: 1` eklendi; `onReady`, `onStateChange` ve sahne geçişlerinde `unloadModule('captions')` / `unloadModule('cc')` çağrılarak YouTube'un kendi altyazıları kapatıldı, hazır olunca otomatik oynatma başlatıldı ve altyazı yoklaması `100 ms` olarak sıklaştırıldı.
- **Özel SceneLine Sinema Oynatıcısı (`YouTubeCinemaViewport.kt` — yeni modül):**
  - Tek dokunuşla açılıp 3 sn sonra otomatik gizlenen yerel kontrol katmanı: Oynat/Duraklat/Tekrar, `-3 sn` / `+3 sn` atlama, sahne zaman aralığına kenetli interaktif zaman çubuğu (`Slider`), hız/altyazı modu/döngü (tam ekranda) ve Tam Ekran düğmesi.
  - **Video İçi Doğal Altyazı (`InVideoCinemaSubtitles`):** Senkron EN + TR (veya yalnızca EN / Kapalı) altyazılar doğrudan video karesinin alt ortasında sinema gölgeli yarı saydam şerit içinde gösterilir; HUD açıldığında otomatik yukarı kayar; video içindeki herhangi bir İngilizce kelimeye dokunulduğunda oynatma durur ve 9.452 kayıtlık sözlük açılır.
- **Kesintisiz Tam Ekran (`YouTubeFeedScreen.kt`, `SceneNavigation.kt`, `AndroidManifest.xml`):**
  - `movableContentOf` ile tek kalıcı `WebView` normal 16:9 ve yatay Tam Ekran arasında **yeniden yüklenmeden** taşınır.
  - `MainActivity` için `android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout"` eklendi; `FullscreenSystemBarsEffect` ile `SCREEN_ORIENTATION_SENSOR_LANDSCAPE`, `WindowInsetsControllerCompat` gizleme ve `BackHandler` geri dönüşü sağlandı; alt gezinme çubuğu tam ekranda gizlenir.
- **Otomatik Oynatma & Kontrol API (`YouTubeFeedViewModel.kt`):** İlk açılış, CEFR filtresi, yeniden deneme ve replik tıklamasında otomatik oynatma + `togglePlayPause`, `seekByDeltaMs`, `seekToPositionMs` eklendi.

### 2. Doğrulama Çıktıları
- `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain`: `BUILD SUCCESSFUL in 31s` — **76/76 test geçti** (`0` başarısız, `0` hata, **0 derleyici uyarısı**).
- `compile_applet`: Başarılı (`Build succeeded - the applet is compiled`).









---

## [2026-12-12 02:19 UTC] — Netflix/Prime/Vidstack Kalitesinde Sinema Oynatıcısı + Kalıcı İkinci Beyin (`MASTER.md`)

### 1. Değiştirilen ve Oluşturulan Dosyalar
- **İkinci Beyin Hafıza Sistemi:** `MASTER.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/MISTAKES_AND_GUARDRAILS.md`, `docs/brain/GOALS_AND_ROADMAP.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `AGENTS.md` (Bölüm 0 bağlayıcı kuralı).
- **Sinema Oynatıcısı & Replik Navigasyonu:**
  - `app/src/main/java/com/example/feature/youtube/CueNavigationPolicy.kt` (yeni)
  - `app/src/main/java/com/example/feature/youtube/YouTubePlayerMenus.kt` (yeni: `YouTubeSubtitlesSheet`, `YouTubePlayerSettingsSheet`)
  - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (sessiz + HD kalite + `onPlaybackQualityChange` köprüleri; çalışan HTTPS `/player.html` katmanı korunarak)
  - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (`YouTubeMediaTelemetry`, `toggleMute`, `setPreferredQuality`)
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt` (`jumpToPreviousCue`, `jumpToNextCue`, `relativePositionMs`, `activeCueOrdinal`, altyazı boyut/stil, ses ve kalite akışı)
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt` (Netflix/Prime/Vidstack buzlu cam HUD, sağ üst 3 buton, ortada Önceki/Sonraki Replik, çift dokunma replik atlama, `0:00 / kesit süresi` zamanlayıcı, replik işaretli `Canvas` zaman çubuğu, Ekran Kilidi)
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedScreen.kt` (menü sayfaları + transkriptte yalnızca göreceli kesit zaman kodları)
  - `app/src/main/res/values/strings.xml`
- **Testler:** `YouTubePolicyUnitTest.kt`, `YouTubeIntegrationRobolectricTest.kt`.

### 2. Doğrulama Sonuçları
- `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`78/78` test geçti, `17` paket, `0` uyarı)**.
- `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL**.
- `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-12 02:24 UTC] — Chromium WebView Renderer Crash (`aw_browser_terminator.cc`, code -1) Düzeltmesi
- `YouTubeScenePlayer.kt`: `setLayerType(LAYER_TYPE_HARDWARE)` kaldırıldı, `setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, true)` eklendi, `WebViewClient.onRenderProcessGone` + `webViewEpoch` otomatik kurtarma + `safelyDestroyWebView` tek sahipli temizlik eklendi.
- `YouTubeFeedScreen.kt`, `YouTubeFeedViewModel.kt`, `YouTubeStudyScreen.kt`, `YouTubeStudyViewModel.kt`: `key(webViewEpoch)` bağlandı, çift `webView.destroy()` kaldırıldı.
- `YouTubeIntegrationRobolectricTest.kt`: `LAYER_TYPE_NONE` ve `onRenderProcessGone` kurtarma testi eklendi (**79/79 test yeşil, 0 uyarı**).

---

## [2026-12-12 03:10 UTC] — 2.1 Saniyelik Sinematik Açılış Animasyonu ve Büyüyerek Eriyen Geçiş
- **Değiştirilen/Eklenen Dosyalar:**
  - `app/src/main/java/com/example/core/design/components/CinematicLaunchOverlay.kt` (yeni: `LaunchIntroPhase`, `LaunchIntroFrame`, `LaunchIntroChoreography`, `CinematicLaunchHost` — çift tonlu nefes alan radyal hale, kademeli logo birleşimi, kehribar kıvılcım, çapraz ışık yansıması, `SceneLine` marka yazısı, `1.0x → 1.28x` / `0.97x → 1.0x` senkron büyüyerek erime, sıfır titreşim).
  - `app/src/main/java/com/example/core/design/SceneMotion.kt`, `SceneTheme.kt`, `app/src/main/res/drawable/ic_splash_stage_backdrop.xml`, `app/src/main/res/values/themes.xml`, `strings.xml`.
  - `app/src/main/java/com/example/MainActivity.kt`, `feature/main/MainAppViewModel.kt`, `feature/navigation/SceneNavigation.kt`, `feature/youtube/YouTubeFeedViewModel.kt` (sıfır flaşlı sistem splash devri + süreç boyunca tek seferlik oynatma + açılış sırasında erken ses sızıntısını önleyen `releaseAutoPlayGate`).
  - `app/src/test/java/com/example/core/design/LaunchIntroChoreographyTest.kt` (`6` JVM birim testi).
  - `docs/brain/*.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`85/85` test yeşil, `18` paket, `0` uyarı)**.
  - `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-12 04:08 UTC] — Hızlı, Hafif ve Efektli Sahne Geçişleri + Sık Tıklanan Kontrollerin Hızlandırılması
- **Değiştirilen Dosyalar:**
  - `app/src/main/java/com/example/core/design/SceneMotion.kt` (sıkı çevik zamanlama: `tapFeedbackMs = 65`, `cueHighlightMs = 80`, `hudEnterMs = 110`, `hudExitMs = 140`, `screenTransitionMs = 135`, `sceneSwitchMs = 165`, `sheetTransitionMs = 180`, `snappySpring()` ve GPU-only `Modifier.snappyPressScale`).
  - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` & `YouTubeScenePlayer.kt` (aynı `videoId` içindeki sahne geçişleri ve `Tekrar` için yeniden tamponlamasız anlık `seekTo` hızlı yolu + `segEndSec` kesit sonu koruması).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt` (sınırlı bellek içi NLP çözümleme önbelleği + `Dispatchers.Default` bitişik Sonraki/Önceki sahne ön-ısıtması + `sceneTransitionDirection`/`sceneTransitionNonce`).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt`, `YouTubeFeedScreen.kt`, `YouTubePlayerMenus.kt`, `YouTubeSceneQueueSheet.kt`, `feature/navigation/SceneNavigation.kt` (yönlü sahne kayması + video kenarı hafif ışık darbesi + video içi altyazı akışı + canlı aktif replik oto-kaydırma + aktif sahneye odaklı kuyruk + `snappyPressScale` + hızlı `135 ms / 95 ms` sekme geçişleri; WebView üzerinde hiçbir `graphicsLayer` dönüşümü yok).
  - `app/src/test/java/com/example/domain/youtube/YouTubePolicyUnitTest.kt`, `core/design/LaunchIntroChoreographyTest.kt`, `YouTubeIntegrationRobolectricTest.kt`.
  - `docs/brain/*.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`85/85` test yeşil, `18` paket, `0` uyarı)**.
  - `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-12 04:20 UTC] — WebView `FrameLayout` İzolasyonu, Pencere Bağlantısı Sonrası Yükleme ve Açılış Bellek Çakışmasının Kaldırılması (`code -1`)
- **Değiştirilen/Eklenen Dosyalar:**
  - `app/src/main/java/com/example/feature/youtube/HardenedWebViewHost.kt` (yeni: `WebViewHostContainer : FrameLayout` + `HardenedWebViewHost` — WebView'i `FrameLayout` içinde izole eder ve `onViewAttachedToWindow` + `post` olmadan `attachWebView`/`loadUrl` başlatmaz).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedScreen.kt` & `YouTubeStudyScreen.kt` (ham `AndroidView(WebView)` yerine `HardenedWebViewHost` bağlandı).
  - `app/src/main/java/com/example/feature/main/MainAppViewModel.kt` & `feature/navigation/SceneNavigation.kt` (13.77 MB sözlük + 12 çevrimdışı klip kapsam analizi `Sahne Akışı` açılışından tamamen çıkarıldı; yalnızca `Bugün`, `Keşfet`, `İlerleme` açıldığında `ensureOfflineCoverageLoaded()` ile tembel yüklenir).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt` (ilk bitişik sahne NLP ön-ısıtması oynatıcı `READY`/`PLAYING` olana kadar ertelendi).
  - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (tek statik 1×1 `DEFAULT_VIDEO_POSTER` bitmap, yok edilmiş WebView korumaları ve `onRenderProcessGone` içinde `mainHandler.post` ile Chromium JNI yığınından güvenli çıkış).
  - `app/src/test/java/com/example/YouTubeIntegrationRobolectricTest.kt` & `ReleaseReadinessRobolectricTest.kt` (yeni regresyon testleri).
  - `docs/brain/MISTAKES_AND_GUARDRAILS.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`86/86` test yeşil, `18` paket, `0` uyarı)**.
  - `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-12 04:40 UTC] — Sahne Akışı'nda %100 Yerel Media3 Açık Akış Motoru, Sıfır YouTube İzi, En Altta Şeffaf Cümle Çubuğu ve Tertemiz Sahne Geçişleri (`T-11`)
- **Eklenen/Değiştirilen Dosyalar:**
  - `app/src/main/java/com/example/core/media/FeedPlaybackEngine.kt`, `OpenMediaStreamCatalog.kt`, `OpenMediaFeedPlayer.kt` (yeni: 5 CC BY Blender Open Movie'nin canlı doğrulanmış Wikimedia Commons HTTPS WebM akışlarını yerel AndroidX Media3 `ExoPlayer` ile oynatan, çoklu çözünürlüklü, sıfır YouTube logosu/WebView motoru).
  - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (`FeedPlaybackEngine` arayüzüne uyarlandı; `YouTubeStudyRoute` ve tüm testler korundu).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt`, `YouTubeFeedScreen.kt`, `feature/navigation/SceneNavigation.kt`, `res/values/strings.xml` (`Sahne Akışı` yerel `PlayerView(useController = false)` ile bağlandı; tüm "YouTube" metinleri ve `"YouTube'da Aç"` çipi kaldırıldı).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt` (`showControls` varsayılanı ve her sahne geçişi `false` — tertemiz geçiş; `CinemaScrubberBar` en alt kenara sabitlendi ve `ambientMode` ile hafif şeffaf konum + cümle timestamp işaretleri gösterir).
  - `app/src/test/java/com/example/YouTubeIntegrationRobolectricTest.kt` (`OpenMediaStreamCatalog` 24/24 sahne kapsamı ve çözünürlük testi).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `USER_PREFERENCES_AND_MINDSET.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`87/87` test yeşil, `18` paket, `0` uyarı)**.
  - `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-12 05:05 UTC] — Doğrudan YouTube Motorunun Geri Yüklenmesi + ±5 Önbellekli Çok-Slotlu YouTube Sahne Destesi (`T-12`)
- **Silinen Dosyalar (Gerçek Telefonda `Source error` Veren Wikimedia Motoru):**
  - `app/src/main/java/com/example/core/media/OpenMediaFeedPlayer.kt`
  - `app/src/main/java/com/example/core/media/OpenMediaStreamCatalog.kt`
  - `app/src/main/java/com/example/core/media/FeedPlaybackEngine.kt`
- **Değiştirilen Dosyalar:**
  - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (kanıtlanmış HTTPS `/player.html` üzerinde çok-slotlu `#player-deck`: soğuk açılışta yalnızca Slot 0, sonrasında `MAX_POOL_SLOTS = 5` yeniden kullanılabilir `YT.Player` slotu, en yakın `2` komşuda sessiz 1-kare ön-tamponlama, `150 ms` GPU çapraz geçiş, `sceneLineSetPreloadWindow`, `sceneLinePauseAll`, `<link rel="preconnect">`, tam köprü izolasyonu).
  - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (`ScenePlayer` geri yüklendi; `YouTubePreloadSpec` + `updatePreloadWindow` ±5 pencere aktarımı ve `onHostPaused` tüm slotları duraklatma eklendi).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt`, `YouTubeFeedScreen.kt`, `feature/navigation/SceneNavigation.kt` (`HardenedWebViewHost` + `YouTubeScenePlayer` geri bağlandı; `PRELOAD_WINDOW_RADIUS = 5` ile önceki 5 ve sonraki 5 sahnenin hem video ön-yüklemesi hem `Dispatchers.Default` NLP önbelleği kuruldu).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt` & `res/values/strings.xml` (`220 ms` buffering spinner debounce eklendi; tertemiz `showControls = false` sahne geçişi ve en altta hafif şeffaf `CinemaScrubberBar` korundu).
  - `app/src/test/java/com/example/domain/youtube/YouTubePolicyUnitTest.kt` & `YouTubeIntegrationRobolectricTest.kt` (`±5` pencere ön-yükleme, çok-slotlu deste ve güvenlik filtresi testleri).
  - `docs/brain/MISTAKES_AND_GUARDRAILS.md`, `USER_INSTRUCTIONS_ARCHIVE.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`87/87` test yeşil, `18` paket, `0` uyarı)**.
  - `./gradlew :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-12 05:39 UTC] — İstisnasız Birleşik Sinema Oynatıcısı (Çevrimiçi + Çevrimdışı), Radikal Sadelik, 73 Film/Animasyon Kesiti ve Ön-Isıtmalı Rastgele Düğmesi (`T-13`)
- **Değiştirilen Dosyalar:**
  - `app/src/main/assets/seed/youtube_references.v1.json` (`2026.12.12-cinema-feed-73` — 7 doğrulanmış açık/CC0/Public Domain animasyon ve filmden **73 sahne / 358 tam EN+TR replik**, `A1`–`C1` dağılımı, round-robin sıralama).
  - `app/src/main/java/com/example/core/media/ScenePlayer.kt`, `Media3ScenePlayer.kt`, `YouTubeScenePlayer.kt` (`PlayerState.isMuted`, `setMuted(Boolean)`, Media3 `0.5x–1.5x` hız aralığı, `MAX_PRELOAD_WINDOW_SIZE = 11`).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt`, `YouTubePlayerMenus.kt` (ortak `SceneCinemaViewport` + `CinemaViewportState` + `CinemaPlayerSettingsSheet`, tam ekran `Rastgele` düğmesi).
  - `app/src/main/java/com/example/feature/player/PlayerViewModel.kt`, `PlayerScreen.kt` (çevrimdışı Media3 oynatıcısı `SceneCinemaViewport` + `movableContentOf` kalıcı `PlayerView(useController = false)` + `FullscreenSystemBarsEffect` + sadeleştirilmiş üst çubuk ve transkripte taşındı).
  - `app/src/main/java/com/example/feature/youtube/YouTubeStudyViewModel.kt`, `YouTubeStudyScreen.kt` (Keşfet'ten açılan çevrimiçi sahne ekranı `SceneCinemaViewport` + `movableContentOf` + sadeleştirilmiş transkripte geçirildi).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt`, `YouTubeFeedScreen.kt`, `res/values/strings.xml` (tekrarlamayan karıştırmalı `randomScene()` + `upcomingRandomId` `±5` ön-yükleme entegrasyonu, `[← Önceki] [🎲 Rastgele] [↻] [Sonraki →]` çubuğu, tam ekran `Rastgele` düğmesi, gereksiz alt yazı ve çip satırlarının temizlenmesi).
  - `app/src/test/java/com/example/YouTubeIntegrationRobolectricTest.kt` & `SceneLineRobolectricTest.kt` (73 sahne bütünlüğü, `±5` + `upcomingRandomId` ön-yükleme, `randomScene` tekrarlamama/döngü ve çevrimdışı `PlayerViewModel` birleşik sinema kontrol testleri).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `USER_PREFERENCES_AND_MINDSET.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`89/89` test yeşil, `18` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-12 06:19 UTC] — Video Başındaki YouTube Simgesi, Share Tuşu ve Başlangıç Chrome'unun Kökten Temizlenmesi (`T-14`)
- **Değiştirilen Dosyalar:**
  - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (özel oynatıcı modunda tam `16:9` ortalanmış `#player-deck` + simetrik `top: -220px; height: calc(100% + 440px); pointer-events: none` iframe çerçevelemesi ile 16:9 videoyu kırpmadan üst kanal/başlık ve alt Share/`More videos`/`▶ YouTube` katmanlarının kadraj dışına alınması; `.yt-slot.active.revealed` + `scheduleSlotReveal(280 ms)` + `0.35 sn` polling sigortasıyla başlangıç/geçiş flaşının giderilmesi; `sceneLineSetPreloadWindow` tavanının `11` yapılması).
  - `app/src/test/java/com/example/domain/youtube/YouTubePolicyUnitTest.kt` (yeni çerçeveleme, görünürlük kapısı ve 11 öğeli ön-yükleme doğrulamaları).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`89/89` test yeşil, `18` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-13 01:20 UTC] — Zorunlu Okunan `ISTEMEDIKLERIM.md` Kırmızı Çizgiler Dosyası (`T-15`)
- **Oluşturulan / Güncellenen Dosyalar:**
  - `ISTEMEDIKLERIM.md` (yeni — kullanıcının oynatıcı, YouTube chrome, arayüz sadeliği, performans, açılış, veri/güvenilirlik ve ajan çalışma tarzı konusundaki tüm kırmızı çizgileri ve kesin yasakları).
  - `MASTER.md`, `AGENTS.md`, `docs/brain/VERIFICATION_AND_CHECKLIST.md` (`ISTEMEDIKLERIM.md` her komuttan önce zorunlu okuma ve her görev sonunda zorunlu güncelleme protokolüne bağlandı).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `USER_PREFERENCES_AND_MINDSET.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama:** Yalnızca dokümantasyon ve ajan sözleşmesi dosyaları güncellendi; uygulama koduna dokunulmadı (son doğrulanan derleme `89/89` test, `0` Kotlin uyarısı, R8/ART + `compile_applet` yeşil).

---

## [2026-12-13 01:40 UTC] — Kapsamlı Hızlandırma, Akıcı GPU Animasyonlar ve Kararlılık Optimizasyonu (`T-16`)
- **Değiştirilen Dosyalar:**
  - `app/src/main/java/com/example/data/catalog/YouTubeCatalogRepository.kt` (`@Volatile` kilitsiz önbellek hızlı yolu).
  - `app/src/main/java/com/example/feature/main/MainAppViewModel.kt` & `MainActivity.kt` (3 alanlı `AppShellChromeState` ile kök yeniden çizim izolasyonu; `progressSummaryFlow`/`weeklyActivityFlow`/`fsrsSummaryFlow` hesaplamaları `Dispatchers.Default` üzerine taşındı).
  - `app/src/main/java/com/example/core/design/components/CinematicLaunchOverlay.kt` (`LaunchWordmarkText` yaprak composable izolasyonuyla 2.1 sn açılış boyunca 0 dış recomposition).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt` & `core/media/YouTubeScenePlayer.kt` (`FeedDeckState` içinde önbellekli `filteredScenes`/`availableCefrLevels`, `sameCueIds` referans koruması, `onBridgeTimeUpdate` tik tekilleştirmesi).
  - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (`T-14` chrome gizleme kuralları %100 korunarak `MAX_HOT_STANDBY = 3`, `COLD_REVEAL_DELAY_MS = 240`, `HOT_REVEAL_DELAY_MS = 140`, `110 ms` çapraz geçiş, sıkılaştırılmış ön-yükleme pompası ve JS `lastReportedSec`/`lastReportedDur` JNI tekilleştirmesi).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt` (`InVideoCinemaSubtitles` recomposition güvenlik duvarı, HUD üst/alt/orta GPU `animateEnterExit` koreografisi, `CinemaScrubberBar` 60/120 fps `Animatable` enterpolasyonu + yumuşak ambient/aktif çubuk geçişi).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedScreen.kt`, `feature/player/PlayerScreen.kt`, `feature/today/TodayScreen.kt` (10 Hz tiklerden izole daraltılmış alt bileşenler, CEFR/kart `snappyPressScale`, `Tekrar`/`Rastgele` GPU mikro-animasyonları, aktif replik animasyonlu 3 dp vurgu şeridi).
  - `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt` (alt sekmeler arası yönlü yatay mikro-kayma + detay ekranlarında derinlik itme/çekme geçişleri, `reducedMotion`'da `snap()`).
  - `app/src/test/java/com/example/domain/youtube/YouTubePolicyUnitTest.kt` & `YouTubeIntegrationRobolectricTest.kt` (`T-16` hızlı ön-ısıtma, JNI/StateFlow tekilleştirme ve önbellekli liste kararlılığı testleri).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`90/90` test yeşil, `18` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-13 01:55 UTC] — Chromium WebView Renderer Crash (`code -1`) Düzeltmesi: Uyarlanabilir Bellek-Güvenli Deste & GPU Hijyeni
- **Değiştirilen Dosyalar:**
  - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (standart bütçe `MAX_POOL_SLOTS = 3` / `MAX_HOT_STANDBY = 1` + güvenli tek-slot `1/0` modu, kalıcı `will-change: opacity` kaldırılıp pasif slotlarda `visibility: hidden` GPU hijyeni, `seenVideoIds` ile aynı filmde çift iframe engeli, aktif video `PLAYING` olduktan `1200 ms` sonra `900 ms` aralıklı kademeli ön-ısıtma; `T-14` chrome temizliği %100 korundu).
  - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (yazılım emülatörü, düşük RAM'li cihaz veya ilk `onRenderProcessGone` sonrası kalıcı Tek-Slot Güvenli Mod `safeSingleSlotFallback`, normal kapatmada `about:blank` + `removeAllViews()` temizliği).
  - `app/src/test/java/com/example/domain/youtube/YouTubePolicyUnitTest.kt` & `YouTubeIntegrationRobolectricTest.kt` (yeni bellek/GPU hijyeni ve `onRenderProcessGone` sonrası güvenli tek-slot HTML kurtarma doğrulamaları).
  - `docs/brain/MISTAKES_AND_GUARDRAILS.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`90/90` test yeşil, `18` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-13 02:15 UTC] — Kusursuz Tam Ekran Sinema Deneyimi ve 3 Saniyelik İptal Edilebilir "Sıradaki Sahne" Geçişi (`T-17`)
- **Değiştirilen / Oluşturulan Dosyalar:**
  - `app/src/main/java/com/example/feature/youtube/FullscreenCinemaEnhancements.kt` (yeni modüler dosya — `KeepScreenOnEffect`, çentik/cutout korumalı + odak/alt sayfa sonrası otomatik sistem çubuğu gizlemeli + ekran kilidi Geri tuşu korumalı `FullscreenSystemBarsEffect`, `horizontalCutoutSafePadding`, 3 sn dairesel geri sayımlı `UpNextCountdownCard`, sıfır-izinli pencere parlaklık/medya sesi jest kapsülleri, `SpeedBoostOverlayPill`, `LiveScrubPreviewPill`).
  - `app/src/main/java/com/example/feature/youtube/CueNavigationPolicy.kt` (`cueAtPosition` canlı sürükleme cümle önizleme yardımcısı).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt` (varsayılan `autoAdvance = true`, `UpNextCountdownState`, `Dispatchers.Default` 3 sn monoton geri sayım, `cancelUpNextCountdown()`, `playUpNextNow()`, kullanıcı etkileşimlerinde otomatik iptal ve `setTemporarySpeedBoost()`).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt` (`KeepScreenOnEffect`, yatay cutout koruması, `36.dp` kenar korumalı sol parlaklık / sağ ses dikey kaydırma jestleri, basılı tutarak `1.5×` geçici hızlandırma, sürüklerken canlı cümle önizlemesi, `UpNextCountdownCard`, iptal sonrası temiz `Tekrar İzle`, `≥ 48.dp` erişilebilirlik hedefleri ve tıklanabilir tam ekran sahne kuyruğu sayacı).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedScreen.kt`, `YouTubeStudyScreen.kt`, `YouTubeStudyViewModel.kt`, `feature/player/PlayerScreen.kt`, `PlayerViewModel.kt` (tüm oynatıcı ekranlarında `rememberSaveable`, birleşik `FullscreenSystemBarsEffect`, hata anında tam ekrandan otomatik çıkış ve `setTemporarySpeedBoost` eşitliği).
  - `app/src/main/java/com/example/feature/youtube/YouTubePlayerMenus.kt`, `YouTubeSceneQueueSheet.kt`, `feature/player/WordLookupBottomSheet.kt`, `res/values/strings.xml` (yatay ekran `560.dp` alt sayfa genişliği, yatay cutout dolgusu ve Türkçe UI metinleri).
  - `app/src/test/java/com/example/domain/youtube/YouTubePolicyUnitTest.kt` & `YouTubeIntegrationRobolectricTest.kt` (`cueAtPosition`, `UpNextCountdownState`, 3 sn geri sayım iptal/kelime-iptal/otomatik-geçiş ve `1.5× → 0.75×` geçici hızlandırma geri dönüş testleri).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`92/92` test yeşil, `18` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-13 02:53 UTC] — 3.1 Saniyelik "Bana Doğru Büyüyen" Sinematik Açılış ve İlk Açılış Takılmalarının Giderilmesi (`T-19`)
- **Değiştirilen / Oluşturulan Dosyalar:**
  - `app/src/main/java/com/example/core/design/SceneMotion.kt` (`launchIntroTotalMs = 3100` [`reducedMotion = 280`], `launchIntroDissolveStartFraction = 0.70f`; uygulama içi çevik geçişler aynen korundu).
  - `app/src/main/java/com/example/core/design/components/CinematicLaunchOverlay.kt` (sakin logo birleşimi + `0.56..0.70` dingin bekleme + `930 ms` `1.0x → 2.45x` kullanıcıya doğru büyüyen kamera yakınlaşması, `isContentReady` hazır-kapısı, `onPoisedHoldReached` geri çağrısı ve `LaunchWordmarkText` `derivedStateOf` ile bekleme/büyüme boyunca 0 recomposition).
  - `app/src/main/java/com/example/core/network/StartupWarmup.kt` (yeni — `Dispatchers.IO` YouTube DNS ön-çözümlemesi + dingin bekleme anında WebView/Surface oluşturmadan `CookieManager.getInstance()` Chromium sağlayıcı ön-yüklemesi).
  - `app/src/main/java/com/example/feature/main/MainAppViewModel.kt` (`feedCatalogReady`, dar `activePreClipDeckFlow`, `onLaunchIntroPoisedHold`, öncelikli YouTube katalog yüklemesi ve ikincil I/O'ların `280 ms` kademelendirilmesi).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt` (541 sahnelik `groupBy`/indeksleme `Dispatchers.Default`'a taşındı).
  - `app/src/main/java/com/example/MainActivity.kt` & `feature/navigation/SceneNavigation.kt` (hazır-kapılı açılış bağlantısı; kök `SceneLineApp`'ten 14 kaynaklı `mainViewModel.uiState` aboneliği kaldırılarak açılış ve `Sahne Akışı` boyunca kök `Scaffold` yeniden çizimleri sıfırlandı).
  - `app/src/test/java/com/example/core/design/LaunchIntroChoreographyTest.kt` (3.1 sn zaman çizelgesi, dingin bekleme, `1.0x → 2.45x` yakınlaşma ve `reducedMotion` doğrulamaları).
  - `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `USER_INSTRUCTIONS_ARCHIVE.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`92/92` test yeşil, `18` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.


---

## [2026-12-13 08:45 UTC] — 10.000+ Sahne İçin İndeksli Yerel Room/SQLite Kataloğu, FTS4 Arama ve Sabit-RAM Sayfalı Listeleme (`T-20`)
- **Değiştirilen / Oluşturulan Dosyalar:**
  - `app/src/main/java/com/example/core/db/SceneCatalogEntities.kt`, `SceneCatalogDao.kt`, `SceneCatalogDatabase.kt` & `app/schemas/com.example.core.db.SceneCatalogDatabase/1.json` (yeni — kompozit indeksli `catalog_scenes`, `@Fts4(unicode61)` `catalog_scenes_fts`, `catalog_focus_vocab`, `catalog_licensed_cues`, `catalog_meta`; `exportSchema = true`, `fallbackToDestructiveMigration` yok).
  - `tools/content/build_catalog_db.py`, `app/src/main/assets/catalog/sceneline_catalog.v1.db` (`1,458,176 B`, SHA-256 `1028250315c99741...`, `541` sahne, `184` video, `1,553` odak kelime, `358` lisanslı replik, `PRAGMA integrity_check == ok`) & `app/src/main/assets/catalog/catalog_manifest.v1.json`.
  - `app/src/main/java/com/example/SceneLineApplication.kt` & `data/catalog/YouTubeCatalogRepository.kt` (çalışma zamanında sıfır JSON ayrıştırma; `getDeckSummary()`, `±5` `getSceneWindow()` + `48` kayıtlık LRU önbellek, O(1) SQL `OFFSET` `pickRandomScene()`, 40'lı `CatalogQueueRow` + Türkçe katlamalı FTS4 `getQueuePage()`).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt`, `YouTubeSceneQueueSheet.kt`, `YouTubeFeedScreen.kt`, `YouTubeCinemaViewport.kt` (tam katalog RAM listelerinin kaldırılması, `<= 11` kayan pencere, `64` kimlikli rastgele geçmiş halkası, ayrı `queueUiState` ile 40'ar satırlık sonsuz kaydırmalı FTS4 kuyruk listesi).
  - `app/src/main/java/com/example/feature/main/MainAppViewModel.kt`, `feature/discover/DiscoverScreen.kt`, `feature/navigation/SceneNavigation.kt` (`MainAppUiState`'ten tam YouTube listesinin çıkarılması ve 40'ar satırlık sonsuz kaydırmalı Room FTS4 Keşfet YouTube sekmesi).
  - `app/src/main/res/xml/backup_rules.xml` & `data_extraction_rules.xml` (`sceneline_catalog_v1.db` ve `sceneline_lexicon_v1.db` Auto Backup dışlamaları).
  - `app/build.gradle.kts` (Robolectric indirmeleri için Google Maven Central yansısı).
  - `app/src/test/java/com/example/SceneCatalogRoomRobolectricTest.kt` (yeni — paketli DB doğrulaması + **10.000 sahnelik** Room SQLite sabit-RAM/sayfalama/FTS4 stres testi), `YouTubeIntegrationRobolectricTest.kt` & `ReleaseReadinessRobolectricTest.kt`.
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `python3 tools/content/build_catalog_db.py` → `CATALOG DB OK: scenes=541 (licensed=73, refOnly=468), videos=184, vocab=1553, cues=358, db=1,458,176 B, sha256=1028250315c99741...`
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`94/94` test yeşil, `19` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-13 09:18 UTC] — Gerçek Cihaz Hız, Akıcılık ve Altyapı Yeniden Mimarisi (`T-21`)
- **Değiştirilen / Oluşturulan Dosyalar:**
  - `app/src/main/java/com/example/core/network/YouTubePosterCache.kt` (yeni — 24 kayıtlık `RGB_565` RAM LRU HD sahne poster önbelleği ve arka plan ön-getirme).
  - `app/src/main/java/com/example/core/network/StartupWarmup.kt` & `SceneLineApplication.kt` (`t = 0 ms` `Application.onCreate()` anında 5 YouTube/CDN alan adı DNS ön-çözümlemesi + `CookieManager` & `WebSettings.getDefaultUserAgent` Chromium `WebViewFactory` ön-yüklemesi).
  - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` & `feature/youtube/HardenedWebViewHost.kt` (`MutableContextWrapper` tabanlı park-et/geri-al WebView havuzu `acquireRetainedWebView`/`parkRetainedWebView` — sekmeler arası `< 2 ms` dönüş, 0 Activity sızıntısı, arka planda 0 oynatma; `@Immutable` `YouTubePreloadSpec`/`YouTubeMediaTelemetry`).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt`, `YouTubeStudyViewModel.kt`, `feature/player/PlayerViewModel.kt` (`chromeUiState` [`.distinctUntilChanged()`], izole `playbackPositionMs`, `upNextCountdownState`, `@Volatile windowScenesByOffset` ve `YouTubePosterCache.prefetch`).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt`, `YouTubeFeedScreen.kt`, `YouTubeStudyScreen.kt`, `feature/player/PlayerScreen.kt` (0-recomposition Canvas `DrawScope` `CinemaScrubberBar`, 1 Hz `CinemaRelativeTimecodeText`, `ScenePosterCurtain`, `UpNextCountdownOverlayHost`, tek-`LazyColumn` `FeedTranscriptPane` ve hatırlanan callback'ler).
  - `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt` (Activity kapsamlı `YouTubeFeedViewModel`, `remember` navigasyon callback'leri, hafif sekme geçişleri).
  - `app/src/main/java/com/example/core/design/components/CinematicLaunchOverlay.kt` (birim uzayda `remember` edilmiş `Brush`'lar + `withTransform` ile 120 fps'te 0 per-frame tahsis).
  - `app/src/main/java/com/example/core/model/SceneModels.kt`, `YouTubeModels.kt`, `LexiconModels.kt`, `core/media/ScenePlayer.kt`, `core/db/SceneCatalogDao.kt`, `feature/main/MainAppViewModel.kt` (`@Immutable` Compose kararlılık işaretleri).
  - `app/src/main/java/com/example/feature/discover/DiscoverScreen.kt`, `feature/progress/ProgressScreen.kt`, `feature/library/LibraryScreen.kt`, `core/design/components/AssetThumbnail.kt` (`Dispatchers.Default` kök araması, `remember` harita/toplam hesapları, `RGB_565` küçük resimler).
  - `app/src/main/baseline-prof.txt` (`feature/youtube`, `feature/discover`, `data/catalog`, `core/network`, `data/learning` ART AOT sıcak yolları).
  - `app/src/test/java/com/example/YouTubeIntegrationRobolectricTest.kt` (3 yeni performans regresyon testi: 0-emisyon `chromeUiState` izolasyonu, park edilen WebView sızıntısız yaşam döngüsü, `YouTubePosterCache` koruması).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `MISTAKES_AND_GUARDRAILS.md`, `WORK_LOG_AND_RATIONALE.md`, `GOALS_AND_ROADMAP.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`97/97` test yeşil, `19` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-13 09:42 UTC] — Geçiş Takılmalarının Sıfırlanması ve Geleceğe Dönük Derin Performans Zırhı (`T-22`)
- **Değiştirilen / Oluşturulan Dosyalar:**
  - `app/compose_compiler_config.conf` (yeni) & `app/build.gradle.kts` (`composeCompiler.stabilityConfigurationFiles` — `SceneLineContainer`, `ViewModel` + 8 ViewModel, `ScenePlayer` ailesi, `NetworkStatusProvider`, `StateFlow`/`SharedFlow`, `java.time.*` derleme zamanı kararlılığı).
  - `app/src/main/java/com/example/core/design/SceneMotion.kt` (`Modifier.snappyPressScale` non-`@Composable` `ModifierNodeElement` / `LayoutModifierNode` yeniden yazımı: durağan hâlde 0 `graphicsLayer`, ilk dokunuşa kadar 0 `Animatable`, basma boyunca 0 Compose recomposition).
  - `app/src/main/java/com/example/core/db/SqliteTurboPragmas.kt` (yeni) & `SceneCatalogDatabase.kt`, `LexiconDatabase.kt`, `SceneDatabase.kt` (güvenli `db.query` PRAGMA motoru: salt okunur DB'lerde `temp_store = MEMORY`, `mmap_size = 32 MB`, `cache_size = 4 MB`; yazılabilir DB'de `WAL` + `synchronous = NORMAL` + `temp_store = MEMORY` + `cache_size = 2 MB`).
  - `app/src/main/java/com/example/feature/main/MainAppViewModel.kt` & `MainActivity.kt` (açılış tamamlandıktan 2.5 sn sonra `Dispatchers.IO` üzerinde `LexiconRepository.warmupSearchIndex()` sessiz ön-ısıtması).
  - `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt` (`SceneBottomNavBar`/`SceneNavRail` izolasyonu, aynı sekme dokunuşu koruması, WebView Surface'ini kaydırmayan keskin `95 ms / 70 ms` üst-sekme GPU çapraz solması).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt`, `FullscreenCinemaEnhancements.kt`, `CueNavigationPolicy.kt` (çift-`FlowRow` `AnimatedContent` yerine tek-geçişli GPU `graphicsLayer` altyazı geçişi ve doğrudan Oynat/Duraklat ikonu, `UpNextCountdownCard` 20 Hz `shadowElevation` kaldırılması, sıfır-tahsisli `orderedByStart`).
  - `app/src/main/java/com/example/feature/youtube/YouTubeSceneQueueSheet.kt`, `YouTubeFeedScreen.kt`, `YouTubeStudyScreen.kt`, `feature/today/TodayScreen.kt`, `feature/discover/DiscoverScreen.kt`, `feature/discover/PreClipDeckSheet.kt`, `feature/library/LibraryScreen.kt`, `feature/library/LibraryLexiconComponents.kt`, `feature/progress/ProgressScreen.kt`, `feature/player/PlayerScreen.kt`, `feature/shadowing/ShadowingScreen.kt` (uygulama genelinde tüm `LazyColumn`/`LazyRow` listelerinde `contentType` geri dönüşümü, `YouTubeSceneQueueSheet` satırlarının hafifletilmesi, `TodayScreen` `remember` & `animateOnEnter = false`).
  - `app/src/main/baseline-prof.txt` (tüm ekran, sözlük ve tercih paketlerini kapsayan tam ART AOT profili).
  - `app/src/test/java/com/example/PerformanceGuardrailRobolectricTest.kt` (yeni — 4 kalıcı performans regresyon bekçi testi).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `MISTAKES_AND_GUARDRAILS.md`, `WORK_LOG_AND_RATIONALE.md`, `GOALS_AND_ROADMAP.md`, `VERIFICATION_AND_CHECKLIST.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`101/101` test yeşil, `20` paket, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-14 02:00 UTC] — %100 EN+TR Altyazılı Katalog (`T-23`) + Derin Araştırma Temelli Azami Hızlandırma (`T-24`)
- **Değiştirilen / Oluşturulan Dosyalar:**
  - `tools/content/build_subtitled_catalog.py` (yeni) & `tools/content/build_catalog_db.py` (sert `0` altyazısız sahne ve `0` boş EN/TR derleme kapısı).
  - `app/src/main/assets/seed/youtube_references.v1.json`, `app/src/main/assets/catalog/sceneline_catalog.v2.db` (`598,016 B`; eski `sceneline_catalog.v1.db` silindi), `app/src/main/assets/catalog/catalog_manifest.v1.json` (**148 sahne %100 EN+TR altyazılı, 0 altyazısız sahne, 704 gerçek senkron replik, 365 odak kelime, A1→C2**).
  - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`sceneline_catalog_v2.db` sürüm yükseltmesi + eski salt-okunur `sceneline_catalog_v1.db` otomatik temizliği).
  - `app/src/main/baselineProfiles/startup-prof.txt` (yeni — AGP/R8 DEX Layout Optimization için non-wildcard ART Startup Profile; birincil `classes.dex = 155 KB`, `classes2.dex = 4.5 MB`), `app/proguard-rules.pro` (`Log.i` release temizliği), `app/build.gradle.kts` (opt-in `-PenableComposeCompilerReports=true`), `app/compose_compiler_config.conf` (genişletilmiş stabilite kuralları).
  - `app/src/main/java/com/example/feature/youtube/FullscreenCinemaEnhancements.kt` (`Modifier.composed` yerine yerel `windowInsetsPadding(displayCutout.only(Horizontal))`, `reassertImmersiveTrigger: Boolean`, `Modifier.drawWithCache` geri sayım halkası & parlaklık/ses çubuğu).
  - `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt` (`Modifier.drawWithCache` ışık darbesi, dosya seviyesi `HudTopScrimBrush`/`HudBottomScrimBrush`/altyazı kenarlıkları, sıfır-recomposition `ScenePosterCurtain`, `remember` edilmiş EN/TR `TextStyle`).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedScreen.kt`, `feature/today/TodayScreen.kt`, `feature/navigation/SceneNavigation.kt` (ilkel `selectedTabIndex: Int` alt bar/ray, 7-öğeli `Row(horizontalScroll)` CEFR şeridi, `1 / N` rozetinde `AnimatedContent` temizliği, `TodayHeroScrimBrush` sabiti).
  - `app/src/main/java/com/example/SceneLineApplication.kt` (`Dispatchers.IO` üzerinde ilk katalog penceresi + ilk 6 sahne HD poster ön-ısıtması), `core/network/YouTubePosterCache.kt` (`BufferedInputStream` + `BitmapFactory.decodeStream`), `core/media/YouTubeIFrameHtmlBuilder.kt` (`iframe_api` preload scanner, `youtubei.googleapis.com` `preconnect`, `contain: strict`, sıkılaştırılmış bekleme/gösterim zamanlamaları — `T-14` ve Kural #8 %100 korunarak).
  - `app/src/test/java/com/example/SceneCatalogRoomRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `domain/youtube/YouTubePolicyUnitTest.kt`.
  - `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `USER_PREFERENCES_AND_MINDSET.md`, `MISTAKES_AND_GUARDRAILS.md`, `GOALS_AND_ROADMAP.md`, `VERIFICATION_AND_CHECKLIST.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:compileReleaseArtProfile --console=plain` → **BUILD SUCCESSFUL (`103/103` test yeşil, `20` paket, `0` Kotlin uyarısı; `classes.dex = 155 KB`, `classes2.dex = 4.5 MB`, `baseline.prof = 11 KB`)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-14 02:11 UTC] — Altyazı Kartlarına Tıklayınca O Repliğin Zamanına Atlama & Yer İmi İkonunun Kaldırılması (`T-25`)
- **Değiştirilen Dosyalar:**
  - `app/src/main/java/com/example/feature/player/InteractiveSubtitleText.kt` (`onWordTap` opsiyonel `((Int) -> Unit)? = null` yapıldı; `null` iken `pointerInput`/`detectTapGestures` eklenmeyerek üst üste altyazı kartlarındaki tek dokunuşun üst `Surface(onClick = ...)` bileşenine eksiksiz iletilmesi sağlandı; video içi `InVideoCinemaSubtitles` kelime dokunuşu korundu).
  - `app/src/main/java/com/example/feature/player/PlayerScreen.kt` (`OfflineTranscriptList` sağındaki `save_cue_button_*` yer imi ikonu tamamen kaldırıldı, kart içi dolgu simetrikleştirildi ve `onWordTap = null` ile tüm karttan repliğe zıplama sağlandı).
  - `app/src/main/java/com/example/feature/youtube/YouTubeFeedScreen.kt` & `YouTubeStudyScreen.kt` (`FeedTranscriptPane` ve `StudyTranscriptList` kartlarında `onWordTap = null`, `Surface(onClick = ...)` ve `snappyPressScale` birleştirildi).
  - `app/src/main/java/com/example/core/media/Media3ScenePlayer.kt` (`hasExplicitSeekPending` korumasıyla `STATE_ENDED` sonrası `seekTo(cue.startMs)` + `play()` çağrısında konumun `0L`'ye sıfırlanması engellendi).
  - `app/src/main/java/com/example/feature/player/PlayerViewModel.kt`, `feature/youtube/YouTubeFeedViewModel.kt`, `feature/youtube/YouTubeStudyViewModel.kt` (`seekToCue` çağrısında açık kelime araması/geri sayım temizliği ve kesit sınırları içinde güvenli atlama + anında oynatma).
  - `app/src/test/java/com/example/SceneLineRobolectricTest.kt` & `PerformanceGuardrailRobolectricTest.kt` (`T-25` repliğe zıplama + 3 ekranda sıfır yer imi ikonu & `onWordTap = null` bekçi testi).
  - `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `USER_PREFERENCES_AND_MINDSET.md`, `VERIFICATION_AND_CHECKLIST.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`104/104` test yeşil, `20` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-14 02:35 UTC] — Keşfet Ekranında Çevrimiçi + Çevrimdışı Karışık Rastgele Sahne Akışı (`T-26`)
- **Değiştirilen Dosyalar:**
  - `app/src/main/java/com/example/core/db/SceneCatalogDao.kt` (`CatalogQueueRow`'a `videoId` eklendi; `(((sortOrder * :seedA) + :seedB) & 2147483647) ASC, sortOrder ASC` ile 4 tohumlu-rastgele sayfalama sorgusu eklendi — sıfır Room şema değişikliği).
  - `app/src/main/java/com/example/data/catalog/YouTubeCatalogRepository.kt` (`getQueuePage`'e isteğe bağlı `shuffleSeed: Long?` ve 1-1 permütasyonlu `deriveSqlShuffleParams()` eklendi; `null` iken sıralı kuyruk korundu).
  - `app/src/main/java/com/example/feature/main/MainAppViewModel.kt` & `feature/navigation/SceneNavigation.kt` (`DiscoverYouTubeUiState.shuffleSeed`, `reshuffleDiscover()` ve `onReshuffleDiscover` bağlantısı).
  - `app/src/main/java/com/example/feature/discover/DiscoverScreen.kt` & `app/src/main/res/values/strings.xml` (birleşik çevrimiçi+çevrimdışı karışık rastgele akış `buildMixedDiscoverFeed`, `Karıştır` düğmesi `discover_shuffle_button`, gerçek posterli `DiscoverOnlineSceneCard` + `YouTubePosterCache.prefetch`, eski "YouTube" / ham zaman damgası temizliği, `Tümü` / `Yalnız Çevrimdışı` & CEFR & arama & 2 sütunlu tablet desteği).
  - `app/src/test/java/com/example/SceneCatalogRoomRobolectricTest.kt` (tohumlu-rastgele 148/148 sıfır-tekrar sayfalama, CEFR çeşitliliği, `videoId` dolu kontrolü, `buildMixedDiscoverFeed` harmanlama ve `reshuffleDiscover()` doğrulamaları).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `USER_PREFERENCES_AND_MINDSET.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`104/104` test yeşil, `20` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-15 02:44 UTC] — 100 Adet Özenle Seçilmiş 3–13 Saniyelik %100 Gerçek EN+TR Altyazılı A1 Kesiti ve `sceneline_catalog.v3.db` (`T-27`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - `tools/content/build_a1_curated_100.py` (yeni: resmi `ted.com` TED-Ed + Wikimedia Commons eşleşmiş `.en.srt`/`.tr.srt` + canlı `oEmbed HTTP 200` + `0.000 sn` YouTube senkron kapısı + A1 kelime/konuşma hızı puanlaması + kaba/argo/bozuk-TR elemesi ile 100 yeni A1 kesiti üreten boru hattı).
  - `docs/content/a1_100_curation_report.v1.json` (100 yeni A1 kesitinin kaynak, süre, video ve kanal dağılım raporu).
  - `app/src/main/assets/seed/youtube_references.v1.json` (`2026-12-15-a1-curated-100-v3`: mevcut 148 sahne korunarak `+100` yeni `yt_a1_*` 3–13 sn A1 kesiti eklendi → toplam `248` sahne, `78` video, `854` gerçek senkron EN+TR replik, `633` odak kelime, `0` altyazısız sahne; `A1: 117, A2: 36, B1: 61, B2: 25, C1: 5, C2: 4`).
  - `tools/content/build_catalog_db.py`, `app/src/main/assets/catalog/sceneline_catalog.v3.db` (`925,696 B`, `sha256 = bf310126a984e7244f09b40af8e361ef1b9f722d081197e584be26265b6dcaff`), `app/src/main/assets/catalog/catalog_manifest.v1.json`; kullanılmayan `sceneline_catalog.v2.db` silindi.
  - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`sceneline_catalog_v3.db`, açılışta eski `v1` ve `v2` salt-okunur önbelleklerini otomatik siler), `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`.
  - `app/src/test/java/com/example/SceneCatalogRoomRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt` (`248` sahne / tam `100` yeni `yt_a1_*` 3–15 sn A1 kesiti / `0` altyazısız sahne / `854` replik doğrulamaları + `chromeUiState` 20-tik testinde `200 ms` cue-sınır payı & `analyzedByCueId` yerleşimi).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `python3 tools/content/build_a1_curated_100.py && python3 tools/content/build_catalog_db.py` → `CATALOG DB OK: scenes=248 (licensed=248, refOnly=0), videos=78, vocab=633, cues=854, db=925,696 B`.
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`104/104` test yeşil, `20` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-15 03:04 UTC] — 100 Adet Özenle Seçilmiş 4–13 Saniyelik %100 Gerçek EN+TR Altyazılı A2 Kesiti ve `sceneline_catalog.v4.db` (`T-28`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - `tools/content/build_a2_curated_100.py` (yeni: resmi `ted.com` TED-Ed taze dersleri + Wikimedia Commons eşleşmiş `.en.srt`/`.tr.srt` + canlı `oEmbed HTTP 200` başlık doğrulaması + `0.000 sn` YouTube senkron kapısı + A2 kelime/konuşma hızı puanlaması + aile dostu/yazım/konu denetimi ile 100 yeni 4–13 sn A2 kesiti üreten boru hattı).
  - `docs/content/a2_100_curation_report.v1.json` (100 yeni A2 kesitinin kaynak, süre, video ve kanal dağılım raporu).
  - `app/src/main/assets/seed/youtube_references.v1.json` (`2026-12-15-a1-a2-curated-200-v4`: mevcut 248 sahne korunarak `+100` yeni `yt_a2_*` 4–13 sn A2 kesiti [`70` video, `64`'ü yepyeni, ort. `7.50 sn`, `180` replik] eklendi → toplam `348` sahne, `142` video, `1.034` gerçek senkron EN+TR replik, `930` odak kelime, `0` altyazısız sahne; `A1: 117, A2: 136, B1: 61, B2: 25, C1: 5, C2: 4`).
  - `tools/content/build_catalog_db.py`, `app/src/main/assets/catalog/sceneline_catalog.v4.db` (`1,286,144 B`, `sha256 = 4dc082afa416b4cb527303d3d9b2b996fbea30fbb3c5f5060d5143e9586d8e9e`), `app/src/main/assets/catalog/catalog_manifest.v1.json`; kullanılmayan `sceneline_catalog.v3.db` silindi.
  - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`sceneline_catalog_v4.db`, açılışta eski `v1`, `v2` ve `v3` salt-okunur önbelleklerini otomatik siler), `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`.
  - `app/src/test/java/com/example/SceneCatalogRoomRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt` (`348` sahne / `>= 136` A2 / tam `100` yeni `yt_a2_*` 3–15 sn A2 kesiti / `>= 135` video / `0` altyazısız sahne / `>= 1030` replik doğrulamaları).
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `python3 tools/content/build_a2_curated_100.py && python3 tools/content/build_catalog_db.py` → `CATALOG DB OK: scenes=348 (licensed=348, refOnly=0), videos=142, vocab=930, cues=1034, db=1,286,144 B`.
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`104/104` test yeşil, `20` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-15 03:23 UTC] — 100 Adet Özenle Seçilmiş 6–14 Saniyelik %100 Gerçek EN+TR Altyazılı B1 Kesiti ve `sceneline_catalog.v5.db` (`T-29`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - `tools/content/build_b1_curated_100.py` (yeni: Wikimedia Commons `{{From YouTube|...}}` + canlı `oEmbed HTTP 200` + başlık eşleştirme + paralel `ted.com` TED-Ed taze dersleri + `0.000 sn` YouTube senkron kapısı + B1 kelime/konuşma hızı puanlaması + URL/tırnak/yazım/konu denetimi ile 100 yeni 6–14 sn B1 kesiti üreten boru hattı).
  - `docs/content/b1_100_curation_report.v1.json` (100 yeni B1 kesitinin kaynak, süre, video ve kanal dağılım raporu).
  - `app/src/main/assets/seed/youtube_references.v1.json` (`2026-12-15-a1-a2-b1-curated-300-v5`: mevcut 348 sahne korunarak `+100` yeni `yt_b1_*` 6–14 sn B1 kesiti [`59` video, `56`'sı yepyeni, ort. `10.17 sn`, `+281` replik] eklendi → toplam `448` sahne, `198` video, `1.315` gerçek senkron EN+TR replik, `1.230` odak kelime, `0` altyazısız sahne; `A1: 117, A2: 136, B1: 161, B2: 25, C1: 5, C2: 4`).
  - `tools/content/build_catalog_db.py`, `app/src/main/assets/catalog/sceneline_catalog.v5.db` (`1,679,360 B`, `sha256 = e693287afd5dc75e26f8819ee4d46d136f79f41d6349ff7f582a1e88712e52c8`), `app/src/main/assets/catalog/catalog_manifest.v1.json`; kullanılmayan `sceneline_catalog.v4.db` silindi.
  - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`sceneline_catalog_v5.db`, açılışta eski `v1`–`v4` salt-okunur önbelleklerini otomatik siler), `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`.
  - `app/src/test/java/com/example/SceneCatalogRoomRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt` (`448` sahne / `>= 161` B1 / tam `100` yeni `yt_b1_*` 3–15 sn B1 kesiti / `>= 190` video / `0` altyazısız sahne / `>= 1310` replik doğrulamaları).
  - `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `USER_INSTRUCTIONS_ARCHIVE.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `python3 tools/content/build_b1_curated_100.py && python3 tools/content/build_catalog_db.py` → `CATALOG DB OK: scenes=448 (licensed=448, refOnly=0), videos=198, vocab=1230, cues=1315, db=1,679,360 B`.
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`104/104` test yeşil, `20` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-15 05:15 UTC] — "Bugün" Sekmesinin Silinmesi ve "Kalıplar" (Aynı Kelimeyi / Kalıbı Farklı Sahnelerde Duy — Context Chain) Altyapısı (`T-30`)
- **Değiştirilen, Oluşturulan ve Silinen Dosyalar:**
  - **Silindi:** `app/src/main/java/com/example/feature/today/TodayScreen.kt` ("Bugün" sekmesi kalıcı olarak kaldırıldı).
  - **Yeni Modül (`feature/patterns/`):**
    - `ContextChainModels.kt` (veri-odaklı 10 küratörlü kalıp — her biri `4–9` benzersiz YouTube videosunda gerçek EN+TR altyazıyla doğrulanmış — + tam-kelime sınır ve kehribar vurgu motoru `ContextChainMatcher`).
    - `ContextChainViewModel.kt` (aktivite kapsamlı ViewModel: tek sıcak `YouTubeScenePlayer` WebView önbelleği, 32-zincir + konuşmacı indeksi + NLP + poster önbelleği, 150 ms debounced canlı arama, `±5` komşu konuşmacı tam replik başlangıç saniyesiyle ön-yükleme, 10 Hz / 20 Hz izole akışlar).
    - `ContextChainHubScreen.kt` (sade 2 sütunlu uyarlanabilir Hub + canlı arama kutusu + önbellek hazır göstergesi).
    - `ContextChainPlayerScreen.kt` (birleşik `SceneCinemaViewport`, yatay konuşmacı geçiş şeridi, 3 sn iptal edilebilir Sıradaki Konuşmacı, tam ekran, kehribar kalıp vurgulu ve yer imisiz tıklanabilir altyazı kartları).
  - **Paylaşılan Bileşen & Altyapı:**
    - `app/src/main/java/com/example/core/design/components/CompactSceneRow.kt` (yeni: `DiscoverScreen` ve `ProgressScreen` için taşınan ortak çevrimdışı sahne satırı).
    - `app/src/main/java/com/example/core/db/SceneCatalogDao.kt` (`CatalogCuePhraseHit`, `getScenesByIds`, `findCuePhraseCandidates`).
    - `app/src/main/java/com/example/data/catalog/YouTubeCatalogRepository.kt` (`resolveContextChain`, `countContextChainScenes`, `isContextChainCached`, 32-kayıtlı LRU).
    - `app/src/main/java/com/example/feature/player/InteractiveSubtitleText.kt` & `app/src/main/java/com/example/feature/youtube/YouTubeCinemaViewport.kt` (`highlightedPhrase` kehribar kalıp vurgusu).
    - `app/src/main/java/com/example/feature/player/WordLookupBottomSheet.kt` (`Diğer sahnelerde duy (N sahne)` düğmesi — yalnızca gerçek eşleşme varsa gösterilir).
    - `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt`, `YouTubeFeedScreen.kt`, `YouTubeStudyScreen.kt`, `PlayerScreen.kt`, `DiscoverScreen.kt`, `ProgressScreen.kt`, `app/src/main/res/values/strings.xml`.
  - **Test & İkinci Beyin:**
    - `app/src/test/java/com/example/ContextChainRobolectricTest.kt` (3 yeni Robolectric testi).
    - `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `USER_PREFERENCES_AND_MINDSET.md`, `GOALS_AND_ROADMAP.md` (7 gelecek fikir havuzuyla), `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`.
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`107/107` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-15 05:50 UTC] — "Kalıplar" Instagram Reels Tarzı Dikey Kaydırma Yeniden Tasarımı, Çok-Kaynaklı Çeşitlilik (`sceneline_catalog.v6.db`) ve 19 Özgün SVG İkon (`T-31`)
- **Değiştirilen, Oluşturulan ve Silinen Dosyalar:**
  - **Çok-Türlü Katalog (`sceneline_catalog.v6.db`):**
    - `tools/content/build_diverse_patterns_pack.py`, `tools/content/build_catalog_db.py`, `docs/content/diverse_patterns_pack_report.v1.json`
    - `app/src/main/assets/seed/youtube_references.v1.json` (`448 → 491` sahne, `200` benzersiz video, `23` kanal, `1.382` gerçek senkron EN+TR replik, `0` altyazısız sahne)
    - `app/src/main/assets/catalog/sceneline_catalog.v6.db` (`1,789,952 B`, eski `v5.db` silindi) + `catalog_manifest.v1.json`
    - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`
  - **19 Özgün SceneLine SVG Vektör İkonu (`app/src/main/res/drawable/`):**
    - Alt gezinme (10): `ic_nav_feed_{outline,filled}.xml`, `ic_nav_patterns_{outline,filled}.xml`, `ic_nav_discover_{outline,filled}.xml`, `ic_nav_library_{outline,filled}.xml`, `ic_nav_progress_{outline,filled}.xml`
    - Reels aksiyon & arayüz (9): `ic_scene_replay.xml`, `ic_scene_next_pattern.xml`, `ic_scene_shuffle.xml`, `ic_scene_sliders.xml`, `ic_scene_search.xml`, `ic_scene_play.xml`, `ic_scene_pause.xml`, `ic_scene_chevron_down.xml`, `ic_scene_swipe_up.xml`
  - **Kalıplar Reels Motoru & Arayüzü:**
    - `app/src/main/java/com/example/feature/patterns/ContextChainModels.kt` (13 doğrulanmış kalıp, `sourceFamilyOf`, `genreDiversityOrder`, `PatternReelEntry`, `ReelOrderMode`)
    - `app/src/main/java/com/example/data/catalog/YouTubeCatalogRepository.kt` (sıkı kaynak-ailesi tekilleştirmesi ve çok-türlü harmanlama)
    - `app/src/main/java/com/example/feature/patterns/ContextChainViewModel.kt` (65-Reel kesintisiz akış, kalıp sınırını aşan `±5` ön-yükleme, `skipToNextPattern`, `toggleOrderMode`, özel kelime odak akışı)
    - `app/src/main/java/com/example/feature/patterns/ContextChainPlayerScreen.kt` (obsidyen tam ekran `VerticalPager` Reels sahnesi, çizim fazlı 5 parçalı canlı ilerleme çubuğu, cam kalıp kapsülü, sol altta kehribar vurgulu EN+TR altyazı, sağ altta 4 animasyonlu SVG tuşu)
    - `app/src/main/java/com/example/feature/patterns/ContextChainHubScreen.kt` (`PatternPickerBottomSheet` + `ReelsControlsBottomSheet`)
    - `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt`, `app/src/main/java/com/example/feature/player/WordLookupBottomSheet.kt`, `app/src/main/res/values/strings.xml`
  - **Testler & İkinci Beyin:**
    - `ContextChainRobolectricTest.kt`, `SceneCatalogRoomRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`
    - `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`107/107` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-15 06:31 UTC] — "Kalıplar" Eş Zamanlı 2 Boyutlu Instagram Story (Yatay) × Instagram Reels (Dikey) Mimarisi (`T-32`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **2D Story × Reels Motoru:**
    - `app/src/main/java/com/example/feature/patterns/ContextChainModels.kt` (`PatternStoryDeck`, `clipKeyAt`, 13 kalıp × 5 benzersiz kaynaklı klip)
    - `app/src/main/java/com/example/feature/patterns/ContextChainViewModel.kt` (2D konum/hafıza `clipIndexByDeckKey`, geri-besleme döngüsüz `onUserSettledPattern`/`onUserSettledClip`, Instagram Story `stepNextStoryClip`/`stepPreviousStoryClip`/`jumpToStorySegment` + `5/5` dikey devri, 2D öncelikli `push2DPreloadWindow` + `prewarm2DNeighbors`)
  - **2D Story × Reels Arayüzü & Modüler HUD:**
    - `app/src/main/java/com/example/feature/patterns/ContextChainPlayerScreen.kt` (dış `VerticalPager` × iç `HorizontalPager` + `graphicsLayer` derinlik ölçekleme, tek sıcak `HardenedWebViewHost` yalnızca yerleşmiş `(pattern, clip)` hücresinde, `0 ms` gecikmeli Story sol/sağ kenar dokunuşu + orta Oynat/Duraklat + basılı tut `1.5×` hızlandırma)
    - `app/src/main/java/com/example/feature/patterns/ContextChainStoryChrome.kt` (yeni: dokunulabilir 5 parçalı canlı `StorySegmentedProgressBar`, `FloatingPhrasePill`, 180 ms `StoryEdgeGlowOverlay`, `StageCenterFeedbackBadge`, 4 özgün animasyonlu SVG `ReelsRightActionRail`, `ReelPosterCurtain`, `FirstSwipeWhisperHint`)
    - `app/src/main/res/values/strings.xml` (`patterns_story_bar_cd`)
  - **Testler & İkinci Beyin:**
    - `app/src/test/java/com/example/ContextChainRobolectricTest.kt` (`13×5` 2D matris, 2D öncelikli ön-yükleme, Story/Reels geçiş + hatırlama + `0` recomposition `10 Hz` tik testleri)
    - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`107/107` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-15 06:52 UTC] — YouTube Orta `||` İkonunun Kökten Temizlenmesi, Telefon + Tablet Yatay/Tam Ekran Sinema, Tek Çatı Kontroller ve TikTok `2×` Hız (`T-33`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **YouTube `||` Yalıtımı & `2.0×` Hız Motoru:**
    - `app/src/main/java/com/example/feature/youtube/HardenedWebViewHost.kt` (`blockTouchInput = true`: `dispatchTouchEvent = false`, `onInterceptTouchEvent = true`, non-clickable/non-focusable `WebView`, `FOCUS_BLOCK_DESCENDANTS`)
    - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (`COLD_REVEAL_DELAY_MS = 520`, `HOT_REVEAL_DELAY_MS = 380`, `pState === 1 && t >= segStartSec + 0.60`, `state === 2 || state === 0` ve `sceneLinePause` `hideSlotReveal`, `safeSpeed` üst sınırı `2.0f`)
    - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (`0.5f..2.0f` hız desteği ve `supportedSpeeds` içine `2.0f`)
  - **Tam Ekran / Yatay Sinema (Telefon & Tablet), Obsidyen Dikey Üst Şerit & Tek Çatı Arayüz:**
    - `app/src/main/res/drawable/ic_scene_fullscreen.xml`, `ic_scene_exit_fullscreen.xml` (2 yeni özgün SceneLine SVG ikonu → toplam 21 özgün SVG)
    - `app/src/main/java/com/example/feature/youtube/FullscreenCinemaEnhancements.kt` (`FullscreenSystemBarsEffect(lockLandscapeOrientation)` + `DarkStatusBarIconsEffect`)
    - `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt` (`ContextChainRoute` edge-to-edge obsidyen kabuk + sıfır beyaz üst şerit + tam ekranda `NavigationRail`/`NavigationBar` gizleme)
    - `app/src/main/java/com/example/feature/patterns/ContextChainViewModel.kt` (`2.0f` hız + TikTok `2.0f` basılı tutma hızlandırması)
    - `app/src/main/java/com/example/feature/patterns/ContextChainHubScreen.kt` (kaydırılabilir tek çatı `ReelsControlsBottomSheet`: `0.5×–2.0×` Hız + basılı tut ipucu, Altyazı, Sıralı/Karışık, Oto Geçiş, Döngü, Ses, Sonraki Kalıp)
    - `app/src/main/java/com/example/feature/patterns/ContextChainStoryChrome.kt` (3 sade tuşlu dikey ray, otomatik gizlenen `LandscapeCinemaControlRow`, temiz `PausedCenterPlayOverlay`, `SpeedBoost2xPill`)
    - `app/src/main/java/com/example/feature/patterns/ContextChainPlayerScreen.kt` (telefon/tablet otomatik yatay sinema + manuel Tam Ekran + kaçış kapısı, `clipToBounds()` + matematiksel `16:9` aspect-fit, `3 sn` oto-gizlenen yatay HUD, `horizontalCutoutSafePadding` ortalanmış altyazı)
    - `app/src/main/res/values/strings.xml` (`2× Hızlı`, tam ekran, düzen ve kontrol metinleri)
  - **Testler & İkinci Beyin:**
    - `YouTubeIntegrationRobolectricTest.kt`, `YouTubePolicyUnitTest.kt`, `ContextChainRobolectricTest.kt`
    - `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/MISTAKES_AND_GUARDRAILS.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`107/107` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-16 00:55 UTC] — Sekmenin `Flicks` Olarak Yeniden Adlandırılması ve Özgün Kinetik `Flicks` Simgesi (`T-34`)
- **Değiştirilen Dosyalar:**
  - `app/src/main/res/values/strings.xml` (`nav_patterns` ve `patterns_title`: `Kalıplar` → `Flicks`)
  - `app/src/main/res/drawable/ic_nav_patterns_outline.xml` & `app/src/main/res/drawable/ic_nav_patterns_filled.xml` (özgün 180° simetrik kinetik çift-flick sinema amblemi + `evenOdd` negatif-alan oynat prizması; alt gezinme çubuğu, `NavigationRail` ve `WordLookupBottomSheet` genelinde etkin)
  - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`107/107` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-16 01:39 UTC] — Flicks Ağ-Uyarlamalı 2D Ön-Yükleme, Layer 0 Sıfır-Sökme Oynatıcı ve Kalıcı Hız Kilidi (`T-35`)
- **Değiştirilen Dosyalar:**
  - **Ağ Kalitesi & Dinamik Çok-Slot Video Destesi:**
    - `app/src/main/java/com/example/core/network/NetworkConnectivityMonitor.kt` (`NetworkQualityTier` [`OFFLINE`/`DATA_SAVER`/`BALANCED`/`HIGH`], canlı `networkQuality: StateFlow<NetworkQualityTier>` & `currentNetworkQualityNow()`)
    - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (canlı `window.sceneLineSetDeckBudget(...)`, kademeli `autoplay: 0` bekleme kabuğu + tekil seri `warmingSlotId`, `HOT_REVEAL_DELAY_MS = 140` / `COLD_REVEAL_DELAY_MS = 520`, polling `warmed ? 0.22 : 0.60`, `clean.length < 12`, `trimExcessStandbySlots`)
    - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (`DeckBudget`, `resolveDeckBudget`, `updateNetworkQuality`, `MAX_PRELOAD_WINDOW_SIZE = 12`, Kural #8 `SAFE 1/0` koruması)
  - **Flicks Layer 0 Sıfır-Sökme Oynatıcı & 12-Hedefli 2D Ön-Yükleme:**
    - `app/src/main/java/com/example/feature/patterns/ContextChainPlayerScreen.kt` (`persistentWebView(webViewEpoch)` `Layer 0`'a `key(uiState.streamRevision)` ve `VerticalPager`/`HorizontalPager` dışına taşındı; `currentPage` erken teslimi; tam ekran opak sürükleme kapağı + oynarken `16:9` şeffaf pencere)
    - `app/src/main/java/com/example/feature/patterns/ContextChainStoryChrome.kt` (`LOADING_SPINNER_DEBOUNCE_MS = 450L`, `EnterTransition.None` + `fadeOut(tween(90))` `ReelPosterCurtain`)
    - `app/src/main/java/com/example/feature/patterns/ContextChainViewModel.kt` (12-hedefli 2D öncelik grafı `(P+1, C+1)` ve `(P+1, C+2)` dâhil, canlı `networkQuality` ile slot/poster/NLP ölçekleme, idempotent `currentPage` teslimi, sıfır-WebView `prewarmCatalogSilently()`)
    - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt` (canlı `networkQuality` bağlandı)
    - `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt` (açılıştan `1.6 sn` sonra sessiz `prewarmCatalogSilently()`)
  - **Kalıcı Regresyon Testleri & İkinci Beyin:**
    - `app/src/test/java/com/example/domain/youtube/YouTubePolicyUnitTest.kt`, `app/src/test/java/com/example/ContextChainRobolectricTest.kt`, `app/src/test/java/com/example/PerformanceGuardrailRobolectricTest.kt`
    - `ISTEMEDIKLERIM.md`, `docs/brain/MISTAKES_AND_GUARDRAILS.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/VERIFICATION_AND_CHECKLIST.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`110/110` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-16 02:35 UTC] — Flicks Film, Çizgi Film ve Viral İçerik Paketi + 25 Küratörlü Kalıp (`sceneline_catalog.v7.db`, `T-36`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **İçerik Üretimi & `v7` Katalog Veritabanı:**
    - `tools/content/build_flicks_cinema_pack.py` (yeni — tam cümle sınırı, `-450 ms` / `+650 ms` ses payı, canlı YouTube `oEmbed HTTP 200` + Commons EN+TR `TimedText` doğrulamasıyla +95 hassas sinema/çizgi film/viral kesiti)
    - `tools/content/build_catalog_db.py` (`DEFAULT_OUT_DB` ve `dbAssetPath` → `sceneline_catalog.v7.db`)
    - `app/src/main/assets/seed/youtube_references.v1.json` (`586` sahne / `212` benzersiz video / `34` kanal / `1.514` replik / `0` altyazısız sahne)
    - `app/src/main/assets/catalog/sceneline_catalog.v7.db` (`2,060,288 B`, `PRAGMA integrity_check == ok`) & `catalog_manifest.v1.json`; eski `sceneline_catalog.v6.db` silindi
    - `docs/content/flicks_cinema_pack_report.v1.json` (yeni denetim raporu)
  - **Android Room & Flicks 25-Kalıp Çeşitlilik Motoru:**
    - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`v7` geçişi + `sceneline_catalog_v6.db` otomatik temizlik)
    - `app/src/main/res/xml/backup_rules.xml` & `data_extraction_rules.xml` (`sceneline_catalog_v7.db` dışlaması)
    - `app/src/main/java/com/example/feature/patterns/ContextChainModels.kt` (`13 → 25` küratörlü kalıp, her film/çizgi film için `film_<videoId>` benzersiz aile yalıtımı, 2D/3D çizgi film/animasyon/sinema öncelikli `genreDiversityOrder`)
  - **Testler & İkinci Beyin:**
    - `app/src/test/java/com/example/ContextChainRobolectricTest.kt`, `SceneCatalogRoomRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt`
    - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`110/110` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-16 03:20 UTC] — Flicks Ekranda Tutma (Retention) Motoru, Çapraz-Kalıp Tekrar Engeli, Sıkı 3–11 sn Kesit Sınırları & `v8` Katalog (`T-37`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **İçerik Genişlemesi & `v8` Katalog Veritabanı:**
    - `tools/content/build_flicks_retention_expansion.py` (yeni — `9` pürüzlü MT Türkçe satır düzeltmesi + canlı `oEmbed HTTP 200` + insan EN+TR doğrulamalı 4 yeni video [*Dark Souls III*, *Psych2Go: 9 Signs of Trauma*, *SCP: Secret Laboratory ×2*] ve 4 az kullanılmış sinema filminden +29 adet `3–8 sn` keskin kesit)
    - `tools/content/build_catalog_db.py`, `app/src/main/assets/seed/youtube_references.v1.json`, `app/src/main/assets/catalog/sceneline_catalog.v8.db` (`2,138,112 B`, `615` sahne / `216` video / `35` kanal / `1.543` replik / `0` altyazısız sahne) & `catalog_manifest.v1.json`; eski `sceneline_catalog.v7.db` silindi
    - `docs/content/flicks_retention_expansion_report.v1.json`
    - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`v8` geçişi + `v1..v7` otomatik temizlik), `backup_rules.xml`, `data_extraction_rules.xml`
  - **Flicks Retention, Kesit Hassasiyeti & Çapraz-Kalıp Tekrar Engeli Motoru:**
    - `app/src/main/java/com/example/feature/patterns/FlicksRetentionScheduler.kt` (yeni — 25 dikey kalıpta ardışık Story #1 tekrar engeli, küresel kaynak dengeleme, görsel tür ritmi, Story #1 eğlence kancası önceliği ve retention puanlaması)
    - `app/src/main/java/com/example/feature/patterns/ContextChainModels.kt` (`targetEndSeconds`, `computeCueAnchorBounds`, `scoreCueHitForRetention`, `cartoon_<videoId>` aile etiketi)
    - `app/src/main/java/com/example/data/catalog/YouTubeCatalogRepository.kt` (bozuk `hashCode()` döndürmesi ve rastgele seçim kaldırıldı; retention puanlı seçim + eğlence öncelikli sıralama + sıkı `targetEndSeconds`)
    - `app/src/main/java/com/example/feature/patterns/ContextChainViewModel.kt` (`CANDIDATE_POOL_SIZE = 14`, `FlicksRetentionScheduler.scheduleDecks` entegrasyonu ve `targetEndSeconds` oynatma/ön-yükleme bağlaması; `T-35` hız kilidi %100 korundu)
  - **Testler & İkinci Beyin:**
    - `app/src/test/java/com/example/ContextChainRobolectricTest.kt` (yeni `FlicksRetentionScheduler` çapraz-kalıp tekrar engeli + `3–11 sn` sıkı kesit sınırı + Story #1 eğlence kancası testi), `SceneCatalogRoomRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt`
    - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`111/111` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-16 04:08 UTC] — Popüler Filmler, Efsane Diziler ve Animasyonlar Paketi (`sceneline_catalog.v9.db`, `T-38`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **115 Yeni Popüler Film, Dizi & Animasyon Kesiti + `v9` Katalog Veritabanı:**
    - `tools/content/build_blockbuster_flicks_pack.py` (yeni — canlı YouTube `oEmbed HTTP 200` + milisaniye SRT doğrulamalı, elle denetlenmiş doğal Türkçe çevirili **115** yeni `3–9 sn` kesit: *The Lord of the Rings*, *Harry Potter*, *Game of Thrones*, *Friends*, *The Office*, *Brooklyn Nine-Nine*, *Marvel*, *Spider-Man*, *The Dark Knight / Joker*, *Star Wars*, *Interstellar*, *The Matrix*, *Pirates of the Caribbean*, *Shrek 1–2*, *Frozen 1–2*, *Toy Story 3*, *Pixar Lightyear*, *SpongeBob*, *Rick and Morty*, *Family Guy*, *Seinfeld*, *How I Met Your Mother*, *Hotel Transylvania 3*, *Mr. Peabody & Sherman*, *Mad Max: Fury Road*, *Léon*, *The Karate Kid*)
    - `tools/content/build_catalog_db.py`, `app/src/main/assets/seed/youtube_references.v1.json` (`v9.0.0`), `app/src/main/assets/catalog/sceneline_catalog.v9.db` (`2,437,120 B`, SHA-256 `c2daf2cc8143bbee...`, **`730` sahne / `282` video / `1.697` replik / `1.902` odak kelime / `0` altyazısız sahne**) & `catalog_manifest.v1.json`; eski `sceneline_catalog.v8.db` silindi
    - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`v9` geçişi + `v1..v8` otomatik temizlik), `backup_rules.xml`, `data_extraction_rules.xml`
  - **Franchise Çeşitlilik & Story #1 Retention Önceliği:**
    - `app/src/main/java/com/example/feature/patterns/ContextChainModels.kt` (`blockbuster_movie_*`, `blockbuster_series_*`, `blockbuster_anim_*` kanonik yapım aileleri ve öncelikli çeşitlilik sırası)
    - `app/src/main/java/com/example/feature/patterns/FlicksRetentionScheduler.kt` (`BLOCKBUSTER_MOVIE`, `TV_SERIES` görsel türleri ve Story #1 öncelik puanlaması; `T-35` hız kilidi %100 korundu)
  - **Testler & İkinci Beyin:**
    - `app/src/test/java/com/example/ContextChainRobolectricTest.kt`, `SceneCatalogRoomRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt`
    - `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`111/111` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-16 04:50 UTC] — Mega Film, Dizi, Çizgi Film & Anime Çeşitliliği + 50 Kalıplı Flicks (`sceneline_catalog.v10.db`, `T-39`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **219 Yeni Gerçek Sahneli Film, Dizi, Çizgi Film & Anime Kesiti + `v10` Katalog Veritabanı:**
    - `tools/content/build_blockbuster_flicks_pack_v2.py` (yeni — canlı YouTube `oEmbed HTTP 200` + resmî kanal/film-klip + otomatik SRT zaman-kodu çapraz doğrulamalı [`0` eksik video, `0` uyuşmazlık], doğal Türkçe çevirili **219** yeni `yt_bb2_*` kesiti: *Gladiator*, *The Godfather*, *Indiana Jones*, *Back to the Future*, *The Terminator*, *Rocky*, *The Matrix*, *Fast & Furious*, *Star Trek*, *Star Wars*, *The Dark Knight*, *Black Panther / Avengers*, *Zombieland*, *Legally Blonde*, *Scream*, *(500) Days of Summer*, *Diary of a Wimpy Kid*, *Wonder*, *The Adam Project*, *The Big Bang Theory / Young Sheldon*, *Modern Family*, *Breaking Bad*, *Friends*, *The Office*, *Brooklyn Nine-Nine*, *Mr. Bean*, *Game of Thrones*, *How to Train Your Dragon*, *Despicable Me*, *Moana*, *Tangled*, *Aladdin*, *The Lion King*, *Madagascar*, *Ice Age*, *Shrek*, *Frozen*, *Captain Underpants*, *SpongeBob SquarePants*, *Avatar: The Last Airbender*, *The Simpsons*, *South Park*, *American Dad!*, *Animaniacs*, *Curious George*, *Smiling Friends*, *Spidey and His Amazing Friends*, *Batman vs. TMNT*, *Anime Classics*)
    - `tools/content/build_catalog_db.py`, `app/src/main/assets/seed/youtube_references.v1.json` (`v10.0.0`), `app/src/main/assets/catalog/sceneline_catalog.v10.db` (`2,928,640 B`, SHA-256 `67f725ed2bbd99e2...`, **`949` sahne / `400` benzersiz video / `1.916` replik / `2.184` odak kelime / `0` altyazısız sahne**) & `catalog_manifest.v1.json`; eski `sceneline_catalog.v9.db` silindi
    - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`v10` geçişi + `v1..v9` otomatik temizlik), `backup_rules.xml`, `data_extraction_rules.xml`
  - **50 Küratörlü Flicks Kalıbı & 6-Kalıplı Retention Motoru:**
    - `app/src/main/java/com/example/feature/patterns/ContextChainModels.kt` (`25 → 50` gündelik İngilizce kalıbı ve tüm yeni yapımlar için kanonik `blockbuster_movie_*` / `blockbuster_series_*` / `blockbuster_anim_*` aile anahtarları)
    - `app/src/main/java/com/example/feature/patterns/FlicksRetentionScheduler.kt` (son-6-kalıp anti-tekrar penceresi `500 / 280 / 170 / 100 / 60 / 35`)
    - `app/src/main/java/com/example/feature/patterns/ContextChainViewModel.kt` (`CANDIDATE_POOL_SIZE = 18`; `T-35` hız kilidi %100 korundu)
  - **Testler & İkinci Beyin:**
    - `app/src/test/java/com/example/ContextChainRobolectricTest.kt`, `SceneCatalogRoomRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt`
    - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`111/111` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-17 03:06 UTC] — Flicks Video İçi Doğal Sinema Altyazıları, 78 Dikey `9:16` YouTube Shorts ve Hata 150 Kökten Çözümü (`sceneline_catalog.v11.db`, `T-40`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **78 Dikey `9:16` YouTube Shorts + Yasaklı/UNPLAYABLE Video Temizliği + `v11` Katalog Veritabanı:**
    - `tools/content/build_vertical_shorts_pack.py` (yeni — canlı `/embed/` `previewPlayabilityStatus == OK` & `playableInEmbed == True` doğrulamalı, milisaniye senkronlu EN+TR altyazılı **78** yeni `yt_vsh_*` dikey `9:16` Shorts kesiti [`49` benzersiz video] + `EDicZrBgB_M` dâhil `9` yasaklı/`UNPLAYABLE` videoya ait `28` bozuk klibin temizlenmesi)
    - `tools/content/build_catalog_db.py` (`/shorts/` `watchUrl` korunumu ve `v11` üretimi), `app/src/main/assets/seed/youtube_references.v1.json` (`v11.0.0`), `app/src/main/assets/catalog/sceneline_catalog.v11.db` (`3,022,848 B`, **`999` sahne / `440` canlı-gömülebilir video / `78` dikey `9:16` Shorts / `1.978` replik / `0` altyazısız sahne**) & `catalog_manifest.v1.json`; eski `sceneline_catalog.v10.db` silindi
    - `app/src/main/java/com/example/core/db/SceneCatalogDatabase.kt` (`v11` geçişi + `v1..v10` otomatik temizlik), `backup_rules.xml`, `data_extraction_rules.xml`
  - **Sıfır-Yenilemeli `9:16` Dikey Oynatıcı, Retention & Çalışma Zamanı Hata 150/101/100 Otomatik Kurtarma:**
    - `app/src/main/java/com/example/core/model/YouTubeModels.kt` (`isVerticalShort`), `app/src/main/java/com/example/domain/youtube/YouTubeUrlValidator.kt` (`buildExternalShortsUrl`), `app/src/main/java/com/example/data/catalog/YouTubeCatalogRepository.kt` (`/shorts/` `watchUrl` korunumu)
    - `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt` (`#player-deck.vertical-mode`, `window.sceneLineSetAspectMode`, `initialVerticalMode`)
    - `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt` (`setAspectMode`, `isVerticalModeForTest`, `reportError()` `_state`-önce sıralama koruması)
    - `app/src/main/java/com/example/feature/patterns/ContextChainModels.kt`, `FlicksRetentionScheduler.kt`, `ContextChainViewModel.kt` (`observeEmbedRestrictedAutoSkip()` oturum karantinası + anlık yedek sahne/atlama)
  - **Video İçi Doğal Sinema Altyazıları & Hizalı Çift Oranlı (`16:9` / `9:16`) Sahne:**
    - `app/src/main/java/com/example/feature/patterns/ContextChainPlayerScreen.kt` (paylaşımlı `FlicksStageGeometry`, video alt çerçevesine doğal sinema gölgesiyle sabitlenmiş etkileşimli EN+TR altyazılar, `"Sonraki Sahne"` hata tuşu; `T-35` Layer 0 hız kilidi %100 korundu), `ContextChainStoryChrome.kt`, `app/src/main/res/values/strings.xml`
  - **Testler & İkinci Beyin:**
    - `app/src/test/java/com/example/ContextChainRobolectricTest.kt`, `SceneCatalogRoomRobolectricTest.kt`, `YouTubeIntegrationRobolectricTest.kt`, `PerformanceGuardrailRobolectricTest.kt`, `domain/youtube/YouTubePolicyUnitTest.kt`
    - `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/MISTAKES_AND_GUARDRAILS.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`112/112` test yeşil, `21` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-17 03:22 UTC] — Açılış Videosunun Kaldırılması & Sade Netflix Tarzı `Anasayfa` (`HomeRoute`, `T-41`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **Netflix Tarzı Minimal `Anasayfa` & Veri Katmanı:**
    - `app/src/main/java/com/example/feature/home/HomeModels.kt`, `HomeViewModel.kt`, `HomeComponents.kt`, `HomeScreen.kt` (yeni — uçtan uca Hero Vitrini [`İzle` + `Rastgele`], minimal üst çubuk, 1–2 kelimelik Uygulama Modu şeridi, koşullu `Kaldığın Yerden` kartı ve sıfır-tekrarlı `Dikey Flicks`, `Kalıplar`, `Filmler`, `Diziler`, `Animasyon`, `Seviyeler`, `Çevrimdışı` şeritleri)
    - `app/src/main/java/com/example/core/db/SceneCatalogDao.kt` (`getVerticalShortsShowcase`, `getBlockbusterShowcase`), `app/src/main/java/com/example/data/catalog/YouTubeCatalogRepository.kt` (`loadHomeShowcase`), `app/src/main/java/com/example/core/network/YouTubePosterCache.kt` (`MAX_CACHED_POSTERS = 48`)
    - `app/src/main/res/drawable/ic_nav_home_filled.xml`, `ic_nav_home_outline.xml`, `app/src/main/res/values/strings.xml` (`nav_home`, `home_*`)
  - **Sıfır Açılış Videosu & Sorunsuz Geçişler:**
    - `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt` (`HomeRoute` başlangıç rotası, 5 temiz alt sekme: `Anasayfa / Flicks / Keşfet / Kütüphane / İlerleme`, `initialAutoPlayAllowed = false`, `FeedRoute` yığın rotası + geri dönüş)
    - `app/src/main/java/com/example/feature/youtube/YouTubeFeedViewModel.kt` (`openFromHome`), `YouTubeFeedScreen.kt` (opsiyonel `onBack` geri oku)
    - `app/src/main/java/com/example/feature/patterns/ContextChainViewModel.kt` (`openVerticalShortShowcase` ile `Anasayfa`'dan doğrudan `9:16` dikey Shorts destesi açılışı)
  - **Testler & İkinci Beyin:**
    - `app/src/test/java/com/example/HomeShowcaseRobolectricTest.kt` (`4/4` yeni test)
    - `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`116/116` test yeşil, `22` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-17 09:47 UTC] — Çok Cümleli Sinema Dinleme Anlama Testi: `Sahne Testi` (`ComprehensionRoute`, `T-42`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **42 Canlı-Doğrulanmış Çok Cümleli Sinema/Dizi/Çizgi Film Kataloğu:**
    - `tools/content/build_comprehension_pack.py` (yeni — `14` Film + `14` Dizi + `14` Çizgi Film [`A2–C1`, `3–5` senkron cümle, `3` Türkçe anlam seçeneği, `39/39` benzersiz `videoId` canlı `/embed/` `OK` + `oEmbed HTTP 200` doğrulamalı])
    - `app/src/main/assets/seed/comprehension_challenges.v1.json` (yeni — 42 sahne)
  - **`Sahne Testi` Veri, Kalıcılık, ViewModel & Sinema Arayüzü:**
    - `app/src/main/java/com/example/feature/comprehension/ComprehensionModels.kt`, `ComprehensionViewModel.kt`, `ComprehensionComponents.kt`, `ComprehensionScreen.kt` (yeni — kör dinleme, `Tekrar`/`0.75×`/`İpucu`/`Ses`, zümrüt/mercan 3 seçenek kartı, cevap sonrası senkron EN+TR kanıt + 9.452 çevrimdışı sözlük + Flicks geçişi, `#player-deck` ön-yükleme, `10 Hz` konum izolasyonu, Hata 100/101/150 otomatik atlama, portre + tablet split-pane, kategori/CEFR kuyruk sayfası)
    - `app/src/main/java/com/example/data/catalog/ComprehensionCatalogRepository.kt` (yeni), `app/src/main/java/com/example/core/prefs/UserPreferencesRepository.kt` (DataStore `comprehensionProgress` + `recordComprehensionAttempt`)
    - `app/src/main/res/drawable/ic_scene_comprehension.xml` (yeni), `app/src/main/res/values/strings.xml` (`home_quick_comprehension`, `home_section_comprehension`, `comprehension_*`)
  - **`Anasayfa` & Navigasyon Bağlantısı:**
    - `app/src/main/java/com/example/SceneLineApplication.kt`, `feature/home/HomeModels.kt`, `HomeViewModel.kt`, `HomeComponents.kt`, `HomeScreen.kt`, `feature/navigation/SceneNavigation.kt` (`ComprehensionRoute`, Hızlı Mod düğmesi + 12 kartlık yatay `Sahne Testi` şeridi; soğuk açılışta sıfır otomatik video korundu)
  - **Testler & İkinci Beyin:**
    - `app/src/test/java/com/example/ComprehensionRobolectricTest.kt` (yeni — `5/5`)
    - `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `USER_PREFERENCES_AND_MINDSET.md`, `GOALS_AND_ROADMAP.md`, `WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`121/121` test yeşil, `23` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-17 10:15 UTC] — Kapsamlı Hata Temizliği (`Sahne Testi`, Oynatıcı Motoru, `Anasayfa` & Navigasyon — `T-43`)
- **Değiştirilen Dosyalar:**
  - **Katalog & Quiz Kalitesi:** `tools/content/build_comprehension_pack.py`, `app/src/main/assets/seed/comprehension_challenges.v1.json` (42/42 dengeli Türkçe şık uzunlukları, `>= 300 ms` son cümle payı, `<= 5.0 sn` boşluk garantisi, kalıcı kalite doğrulama kapıları)
  - **Oynatıcı, Durum & Navigasyon:** `app/src/main/java/com/example/core/media/YouTubeIFrameHtmlBuilder.kt`, `YouTubeScenePlayer.kt`, `app/src/main/java/com/example/feature/comprehension/ComprehensionViewModel.kt`, `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt` (kesit sonu yeniden başlatma, `pendingMuted` köprü senkronu, DataStore `first()` ile ilk çözülmemiş sahneden devam, izole `activeCueOrdinal`, boş filtre senkron koruması, Activity-kapsamlı sıcak `ComprehensionViewModel`, `Anasayfa → Flicks` odak temizliği)
  - **Arayüz & Açık Tema Kontrastı:** `app/src/main/java/com/example/feature/comprehension/ComprehensionComponents.kt`, `ComprehensionScreen.kt`, `app/src/main/java/com/example/feature/home/HomeComponents.kt`, `HomeScreen.kt` (video üstü meta şeridi, duraklatma/bitiş HD poster perdesi + 450 ms spinner, `onDragEnd` tekil seek, `Sonraki Sahne` hata kurtarma, 360dp uyumlu kontrol çubuğu, `movableContentOf` rotasyon koruması, `T-25` kanıt tıklama düzeltmesi, Açık Tema Hero kontrastı ve durum çubuğu ikon polaritesi)
  - **Testler & İkinci Beyin:** `app/src/test/java/com/example/ComprehensionRobolectricTest.kt` (`7/7`), `docs/brain/MISTAKES_AND_GUARDRAILS.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`123/123` test yeşil, `23` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-17 10:36 UTC] — Uygulama Geneli Hız, Soğuk Başlangıç ve GPU Animasyon Koreografisi Optimizasyonu (`T-44`)
- **Değiştirilen Dosyalar:**
  - **Hareket Token'ları, Soğuk Başlangıç & Profiller:** `app/src/main/java/com/example/core/design/SceneMotion.kt` (sıkılaştırılmış `SceneMotionTokens`, `springBouncyPop`, `springCrispSettle`, sıfır-recomposition `Modifier.staggeredEntrance`, GPU `Modifier.shimmerBackdrop`), `CinematicLaunchOverlay.kt` (`1.85 sn` açılış + `650 ms` hazır-kapı üst sınırı), `SceneLineApplication.kt` (`Home`/`Comprehension`/ilk 14 HD poster `t = 0 ms` paralel ön-ısıtma), `YouTubePosterCache.kt` (`MAX_CACHED_POSTERS = 72`), `app/src/main/baselineProfiles/startup-prof.txt`, `app/compose_compiler_config.conf`
  - **Navigasyon, `Anasayfa`, `Keşfet` & `Kütüphane`:** `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt` (`450 ms` sessiz Flicks ön-ısıtma, `hostsLiveWebView()` saf GPU crossfade koruması, WebView dışı derinlik geçişi, yaylı aktif sekme ikonu), `HomeScreen.kt`, `HomeComponents.kt` (GPU çizim-fazlı `0.28f` Hero paralaksı, kademeli giriş, önbellekte 0 ms / ağda 145 ms poster fade-in + `shimmerBackdrop`, pürüzsüz üst çubuk), `DiscoverScreen.kt` ve `LibraryScreen.kt` (`animateItem(...)` liste geçişleri + `shimmerBackdrop`)
  - **`Flicks` & `Sahne Testi` 120 Hz Akıcılık:** `app/src/main/java/com/example/feature/patterns/ContextChainStoryChrome.kt` (`StorySegmentedProgressBar` 10 Hz recomposition sızıntısı sıfırlanıp çizim-fazlı 120 Hz `Animatable` enterpolasyonuna geçirildi; tüm HUD/geri bildirim rozetleri `SceneTheme.motion`'a hizalandı), `ContextChainPlayerScreen.kt` (keskinleştirilmiş sayfalayıcı yayları ve yatay HUD geçişleri), `app/src/main/java/com/example/feature/comprehension/ComprehensionComponents.kt` ve `ComprehensionScreen.kt` (120 Hz çizim-fazlı scrubber, doğru şıkta zümrüt nabız, yanlış şıkta hafif yatay mikro-titreşim, seri rozeti nabzı, `Tekrar` 360° yaylı dönüş, `Sonraki Sahne` yaylı açılış)
  - **Testler & İkinci Beyin:** `app/src/test/java/com/example/core/design/LaunchIntroChoreographyTest.kt` (`6/6`), `app/src/test/java/com/example/PerformanceGuardrailRobolectricTest.kt` (`10/10`), `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest --console=plain` → **BUILD SUCCESSFUL (`124/124` test yeşil, `23` paket, `0` başarısız, `0` hata, `0` atlanan, `0` Kotlin uyarısı)**.
  - `./gradlew :app:compileReleaseArtProfile --console=plain` (`:app:compileReleaseKotlin` + `:app:minifyReleaseWithR8` dâhil) → **BUILD SUCCESSFUL (`0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-17 10:51 UTC] — `Sahne Testi` Altyazısız İngilizce Şıklar, YouTube `⋮` Menüsü ve Süresiz Yatay Tam Ekran (`T-45`)
- **Değiştirilen ve Oluşturulan Dosyalar:**
  - **42 Sahne İngilizce Seçenek Kataloğu:** `tools/content/comprehension_english_options.py` (yeni), `tools/content/build_comprehension_pack.py`, `app/src/main/assets/seed/comprehension_challenges.v1.json` (v2.0.0 — 42 canlı-doğrulanmış sahne, tamamı İngilizce `textEn` şıklar, `0` Türkçe karakter, uzunluk dengeli, spoiler ve `"Kilit İfade"` alanları temizlendi)
  - **Altyazısız & Süresiz `Sahne Testi` + Yatay Tam Ekran + `⋮` Menüsü:** `app/src/main/java/com/example/feature/comprehension/ComprehensionModels.kt`, `ComprehensionCatalogRepository.kt`, `ComprehensionViewModel.kt`, `ComprehensionComponents.kt`, `ComprehensionSheets.kt` (yeni — `ComprehensionMoreSheet` + spoiler-free `ComprehensionQueueSheet`), `ComprehensionScreen.kt`, `app/src/main/java/com/example/feature/navigation/SceneNavigation.kt`, `app/src/main/res/values/strings.xml`
  - **Testler & İkinci Beyin:** `app/src/test/java/com/example/ComprehensionRobolectricTest.kt` (`8/8`), `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/USER_PREFERENCES_AND_MINDSET.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest --console=plain` → **BUILD SUCCESSFUL (`125/125` test yeşil, `23` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `./gradlew :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`0` Kotlin uyarısı)**; `compile_applet` → **Build succeeded - the applet is compiled**.

---

## [2026-12-18 00:40 UTC] — Sade `"Video oynatılamıyor"` Çevrimdışı/Hata UX, Otomatik Atlama Kaldırılması ve Oynatıcı Kararlılık/Hız İyileştirmesi (`T-46`)
- **Değiştirilen Dosyalar:**
  - **Sade Çevrimdışı/Hata UX & Otomatik Atlama İptali:** `app/src/main/res/values/strings.xml`, `app/src/main/java/com/example/feature/comprehension/ComprehensionComponents.kt`, `ComprehensionViewModel.kt`, `ComprehensionScreen.kt`
  - **Oynatıcı Motoru & Akış Kararlılığı/Hızı:** `app/src/main/java/com/example/core/media/YouTubeScenePlayer.kt`, `YouTubeIFrameHtmlBuilder.kt`, `app/src/main/java/com/example/feature/patterns/ContextChainViewModel.kt`
  - **Testler & İkinci Beyin:** `app/src/test/java/com/example/ComprehensionRobolectricTest.kt` (`9/9`), `app/src/test/java/com/example/PerformanceGuardrailRobolectricTest.kt` (`11/11`), `ISTEMEDIKLERIM.md`, `docs/brain/USER_INSTRUCTIONS_ARCHIVE.md`, `docs/brain/WORK_LOG_AND_RATIONALE.md`, `docs/STATUS.md`, `DEGISIKLIK_KAYDI.md`
- **Doğrulama Çıktıları:**
  - `./gradlew :app:testDebugUnitTest :app:compileReleaseKotlin --console=plain` → **BUILD SUCCESSFUL (`127/127` test yeşil, `23` paket, `0` başarısız, `0` hata, `0` Kotlin uyarısı)**.
  - `compile_applet` → **Build succeeded - the applet is compiled**.
