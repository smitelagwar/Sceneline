# Teknik referanslar, açık kaynak adayları ve karar günlüğü

Kontrol tarihi 10 Aralık 2026. Aşağıdaki dokümanlar ve GitHub referansları ajan tarafından yeniden açılıp güncel sürüm, lisans, compatibility ve issue durumu doğrulanmalı. Plan hazırlanırken özellikle Google AI Studio Android desteği, YouTube resmi politikaları ve IFrame/captions API, Media3, benchmark, rakiplerin belgelenmiş özellikleri, FSRS-Kotlin ve sherpa-onnx doğrulandı. Diğerleri mevcut konuşmadan gelen teknik adaylardır; bütün repolar build edilmedi.

## Birincil kaynaklar

| Kaynak | Kullanım |
|---|---|
| [AI Studio Build](https://ai.google.dev/gemini-api/docs/aistudio-build-mode) | Native Kotlin/Compose, emulator, GitHub akışı |
| [Android AI Studio duyurusu](https://android-developers.googleblog.com/2026/05/build-android-apps-google-ai-studio.html) | Native Android desteği |
| [AI Studio full-stack Android](https://developers.googleblog.com/en/build-full-stack-android-apps-with-gemini-in-google-ai-studio/) | Güncel dağıtım ve test imkanları; zorunlu Firebase değil |
| [Android architecture](https://developer.android.com/topic/architecture/recommendations) | UDF, ViewModel, test, performans |
| [Media3 hello world](https://developer.android.com/media/media3/exoplayer/hello-world) | Native player |
| [Media3 releases](https://developer.android.com/jetpack/androidx/releases/media3) | Stabil sürüm/API |
| [Media3 downloads](https://developer.android.com/media/media3/exoplayer/downloading-media) | Yalnız izinli medya offline |
| [Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview) | Startup ve runtime optimizasyon |
| [YouTube Terms](https://www.youtube.com/t/terms) | Platform kullanım koşulları |
| [YouTube Developer Policies](https://developers.google.com/youtube/terms/developer-policies) | Medya indirme/saklama, player, API Data |
| [IFrame API](https://developers.google.com/youtube/iframe_api_reference) | startSeconds/endSeconds, playback API |
| [Player parameters](https://developers.google.com/youtube/player_parameters) | Oynatıcı ayarları ve sınırlar |
| [Required Minimum Functionality](https://developers.google.com/youtube/terms/required-minimum-functionality) | Oynatıcı kimlik/Referer ve UX |
| [Captions download](https://developers.google.com/youtube/data/reference/rest/v3/captions/download) | Düzenleme yetkisi gerekir |
| [Videos resource](https://developers.google.com/youtube/data/reference/rest/v3/videos) | embeddable ve metadata |
| [Telif Hakları Genel Sorular](https://telifhaklari.ktb.gov.tr/TR-332449/genel-sorular.html) | Türkiye FSEK bağlamı; hukuki değerlendirme ayrıca |
| [Creative Commons licenses](https://creativecommons.org/share-your-work/cclicenses/) | İzin, atıf, uyarlama |
| [Sprite Fright medya](https://commons.wikimedia.org/wiki/File:Sprite_Fright_-_Blender_Open_Movie-full_movie.webm) | Pilot CC BY medya adayı |
| [Sprite Fright EN SRT](https://commons.wikimedia.org/wiki/TimedText:Sprite_Fright_-_Blender_Open_Movie-full_movie.webm.en.srt) | Aynı kaynak altyazı adayı |

## GitHub projeleri — kullanılacak / incelenecek

| Repo | Karar |
|---|---|
| https://github.com/smitelagwar/english | Ana veri ve pedagojik algoritma kaynağı; salt okunur |
| https://github.com/smitelagwar/ikinci-beyin | Özel kişisel öğretim referansı; dağıtım yok |
| https://github.com/androidx/media | Native player; resmi AndroidX |
| https://github.com/android/nowinandroid | Compose/architecture/benchmark referansı; komple kopyalama yok |
| https://github.com/PierfrancescoSoffritti/android-youtube-player | IFrame wrapper adayı; cihazlarda embed hataları raporlanmış, spike ve resmi politikaya uyum şart |
| https://github.com/asbplayer/asbplayer | Replik toplama UX referansı, web kodu native'e alınmaz |
| https://github.com/SubtitleEdit/subtitleedit | Altyazı QA ve desktop-agent aracı |
| https://github.com/FFmpeg/FFmpeg | İzinli medyanın dış pipeline işlenmesi |
| https://github.com/SYSTRAN/faster-whisper | Desktop/CI ASR, benchmark ile seç |
| https://github.com/m-bain/whisperx | Forced alignment; ASR metin ve ses doğrulaması |
| https://github.com/ggml-org/whisper.cpp | Native on-device ASR adayı |
| https://github.com/k2-fsa/sherpa-onnx | Android yerel TTS/ASR adayı, model lisansları ayrı |
| https://github.com/smacke/ffsubsync | İzinli medya zaman hizalama adayı |
| https://github.com/kaegi/alass | Drift / altyazı hizalama adayı |
| https://github.com/open-spaced-repetition/FSRS-Kotlin | Kotlin FSRS v6 aday implementasyon |

Ajan bağımlılık seçiminde lisans, son release, bakım durumu, açık kritik issue, ABI, Gradle uyumluluğu, APK boyutu, test ve supply chain inceler; SBOM ve NOTICE üretir. Model ağırlıklarının lisansı kod lisansından farklı olabilir. FFmpeg codec/dağıtım lisansları değerlendirilir. Bu liste tüm kütüphaneleri kurma talimatı değildir.

## Rakip kaynaklar

- FluentU: https://www.fluentu.com/help/about-fluentu/ — gerçek videolar, interaktif caption, quiz.
- Lingopie: https://help.lingopie.com/support/solutions/articles/150000076263-how-to-use-video-features — hız ve altyazı özellikleri; https://join.lingopie.com/learn-languages — video/flashcards.
- eJOY: https://ejoy-english.com/en/help/watch-videos-and-look-up-words-save-words-on-the-ejoy-english-2-app — çift altyazı, IPA, kelime kaydetme; https://ejoy-english.com/en/help/7-steps-to-learn-with-videos-on-app-ejoy-english-2 — dinleme/konuşma/yazma/roleplay.
- Language Reactor: https://www.languagereactor.com/ — sonraki UX benchmark referansı.
- Cake: https://www.youtube.com/channel/UCvzNwI8Qxb_isOnZJb48fiw — kısa video yaklaşımı. Ürün içi bütün özellikler doğrulanmadı.

## ADR (başlangıç kararları)

| ID | Seçim | Reddedilen alternatif / gerekçe |
|---|---|---|
| ADR-01 | Native Kotlin/Compose | React WebView/PWA portu; lifecycle ve player kontrolü, UX/perf hedefleri |
| ADR-02 | Ayrı medya motorları | YouTube'u ExoPlayer'a stream URL ile verme; platform kısıtları, kırılganlık |
| ADR-03 | Agent content pipeline | Android cihazda tüm katalog ASR/encode; enerji, hız ve bellek |
| ADR-04 | Bundled seed + versioned offline packs | Bütün filmleri APK/GitHub'a yükleme; şişme |
| ADR-05 | Room + stable upstream IDs | Tek JSON snapshot; migration ve arama zorluğu |
| ADR-06 | FSRS skill evidence | Sonsuza dek biliyorum / sahte XP; ölçülebilir öğrenme |
| ADR-07 | No compulsory runtime API | Gemini/Firebase zorunlu kullanım; kullanıcı offline/kota tercihi |
| ADR-08 | Opt-in on-device ASR | ASR'yi ilk sürümde zorunlu yapma; cihaz/ABI/termal risk |
| ADR-09 | Ayrı Android repo | Mevcut web uygulamasını bozma, kişisel repo'yu APK'ya kopyalama |
| ADR-10 | Kademeli test gate | Tek prompt, devasa değişiklik ve doğrulanmamış feature listesi |

## Risk kaydı

| Risk | Olasılık / etki | Önlem / fallback |
|---|---|---|
| YouTube video engeli/değişmesi | Yüksek / yüksek | Resmi embed test, dış bağlantı, izinli offline alternatif |
| Hak sahibinin şikâyeti | Orta / yüksek | Hak ledger, yayın gate, hızlı kaldırma, izinli katalog |
| Altyazı hatası / drift | Yüksek / yüksek | Kaynak hash, word alignment, QA, manuel düzeltme, cue-only fallback |
| AI Studio araç sınırlaması | Orta / yüksek | Küçük native dilim, CLI ve GitHub devir, desktop agent |
| Katalog barındırma maliyeti | Orta / orta | Bundled pilot, küçük paket, onaylı storage, kota |
| Sözlük lisans veya şema belirsizliği | Orta / yüksek | Pin commit, validation, hak denetimi, test fixture |
| Native model OOM/ısı | Yüksek / orta | ASR opsiyonel, cihaz spike, fallback kayıt/dinleme |
| UI regresyonu | Orta / yüksek | Aşama diff, tests, Macrobenchmark, stable release |
| Cihaz verisi kaybı | Orta / orta | Room migration, atomik güncelleme, isteğe bağlı export |
| Gerçekçi olmayan kalite iddiası | Yüksek / yüksek | Kanıtlı ölçüm, ayrı emulator/cihaz sonuçları, test edilmedi etiketi |

**Sınırlama:** Bu planın hazırlanmasında APK derlenmedi, video kesilmedi, altyazı üretilmedi ve rakip uygulamalar aynı cihazda çalıştırılıp kıyaslanmadı. AI Studio ve kaynak araçların yetkileri, dosya erişimi ve üretim imkanları A0'da doğrulanacak. Bu belgeler tasarım ve yürütme sözleşmesidir; nihai teknik performans veya hukuki izin garantisi değildir.
