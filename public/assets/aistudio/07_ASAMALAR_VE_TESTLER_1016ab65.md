# Uygulama aşamaları, ajan istemleri, test ve yayın kapıları

Her aşama sonunda gerçek kanıt: commit/diff, build log, test sayıları, emulator ekranı, eksik iş, rights ledger. İlk aşamaları küçük tut; tek prompt ile yüz özellik istemek yapay zekâ kaynaklı regresyonu büyütür. A0+A1 ilk AI Studio isteminde; sonrakileri tek tek ver. Aşağıdaki hedefler plan, tamamlanma beyanı değil.

## A0 — Ortam ve temel repo

**İstem:** "00–08 belgelerini oku. Native Android Kotlin projesi aç. AI Studio ortamında Gradle, SDK, emulator, asset erişimi, GitHub ve terminal imkanlarını fiilen kontrol et. `AGENTS.md`, STATUS, DECISIONS, changelog yaz; stable bağımlılık sürümlerini sabitle. Web projesi oluşturma. Sadece build olan boş navigasyon ve bir test. Kısıtlarını raporla."

Gate: Android manifest, Kotlin kaynak, debug build ve emulator boot kanıtı. Gerçek cihaz henüz yoksa açıkça belirt. GitHub'dan repo erişimi yoksa kullanıcıdan medya değil, gerekli repo bağlantısı/onay veya daha sonraki ajana aktarım. Yeni repository ve publish onay gerektirir.

## A1 — Gerçek native dikey dilim

**İstem:** "A0 çıktısını koru. 03 belgesine göre izinli medya veya özgün içerik ile küçük gerçek bir klip seed'i hazırla. Media3 player, play/pause/seek, EN/TR cue, replay, temel progress, lifecycle. UI tasarımını 02'ye göre oluştur. Placeholder playback veya fake timestamp yok. En az bir gerçek klipte ses ve altyazı test et."

Gate: gerçek ses/görüntü, kaynak/izin, EN/TR doğrulaması; offline asset playback; play/pause/seek/rotate/back/process death; test cue ile gerçek cue ayrımı. Medya indirilemiyor/üretilmiyorsa fixture'ı açıkça TEST_ONLY işaretle, A1 gate'i başarısız say. AI Studio yeteneği olmayan ortam için CLI işini ajan hazırlasın, kullanıcıya film dosyası sağlama görevi verilmesin.

## A2 — English sözlüğü ve öğrenme paneli

**İstem:** "06'yı uygula. public English reposunu pinned commit'ten al, hakları denetle, veri şemasını ve gerçek sayıları raporla. Native Room/FTS, kelimeye dokunma, chunk/lemma eşlemesi, kaydet, özgün örnek cümle ve basit tekrar. Uygulama yeniden açılınca veriyi koru. Mevcut web repo'yu değiştirme."

Gate: JSON hash, sayılar ve field parity; 9.452 hedefiyle fark varsa neden; import/migration, FTS, 20+ phrase fixture, lookup latency; mevcut klip oynatma regresyonu. Gerçek veri erişilemiyorsa demo veriyi etiketle ve tam aktarım gate'i açma.

## A3 — YouTube adaptörü (bağımsız feature)

**İstem:** "03/04/05 kurallarına göre resmi YouTube player adaptörü ekle. Ajan tarafından doğrulanmış embeddable video ID'leri ve izinli ders verisi kullan. Başlangıç/bitiş aralığı, resmi kontroller, bağlantı ve hata fallback. Reklamları/logo/kontrolü kapatma; download, scrape, bypass, audio extract yok. İzinli transkript bulunmuyorsa ders paneli yerine referans göster. Online-only açık olsun."

Gate: 3–10 sn referans sahnelerden en az üçü gerçek cihaz/emülatörde çalışır (reklam ve seek sınırları ayrı); offline hata, embed blocked, region/age, 101/150/153, internet kesilmesi; no hidden background play; network inspection ile YouTube media cache/download olmadığını kontrol et. Resmi IFrame gereksinimleri ve wrapper sürümü doğrulanmadan bu aşama yayınlanmaz. Native offline öğrenme çalışmayı sürdürür.

## A4 — Öğrenme motoru ve kısa dersler

**İstem:** "Klip çalışmayı beş aşamalı öğrenmeye dönüştür. Dikte, cloze, anlam sorusu, minimal pair, farklı bağlam transferi ve FSRS tabanlı tekrar. 06 sözleşmesine göre ReviewEvent/ReviewState. Beceri kanıtlarını öz beyanla karıştırma. Her soru doğrulanmış doğru cevap ve bağlama sahip olsun."

Gate: quiz normalization/accepted variants, doğru yanlış, no hints ve hint, tekrar tarihi, timezone/DST, idempotency, app restart; tüm testlerin raporu. 10 kullanıcı oturumu script'i; gerçek kullanıcı testi yapılmadıysa yalnız otomasyon denir.

## A5 — İçerik fabrikası ve katalog

**İstem:** "03/04 pipeline'ını tools/content altında geliştir. Hak denetimi, bağımsız izinli video, ASR, çeviri, hizalama, encode, kalite raporu ve versiyonlu manifest. Önce 12, sonra 50 doğrulanmış gerçek klip. User supplied media yok. Ağır araçlar AI Studio'da yoksa masaüstü ajanı/CI için çalışan komut ve fixture testleri hazırla. Başarılı olmadığın işi saklama."

Gate: ilk 12 klibin tüm ses/çeviri/timing QA'sı; 50 katalog hedefi ayrı. Lisans/atıf dosyaları, hash, duplicate detection; karantina kuralı; paket indirme (Wi-Fi, resume, cancel, corruption, full disk, offline, revocation). Katalog için hosting/CI gerekiyorsa fiyat/limit ve onay, yoksa küçük bundled pilot.

## A6 — Konuşma ve gelişmiş zamanlama

**İstem:** "Önce native mikrofon kaydı, izin yönetimi ve referans/benim sesim karşılaştırma. Ardından opsiyonel yerel ASR model spike: sherpa-onnx veya whisper.cpp, arm64/x86_64, model lisansı, checksum, cihaz ölçümü. 04'e göre gerçek kelime zaman kodu varsa canlı kelime takip; yoksa replik. ASR metin doğruluğunu telaffuz skoru diye sunma."

Gate: mic allow/deny/revoke, başka app audio focus, kayıt silme, offline ASR, termal/RAM/batarya, model indirme/iptal; kalite yetersizse feature kapalı. Her iki medya motorunun izin/yetenekleri ayrı; YouTube sesi yakalanmaz. Model yoksa shadowing çalışır.

## A7 — Premium ürün kalitesi, genişleme ve yayın

**İstem:** "02 rakip matrisini tekrar denetle. Arama, kişisel kapsama, klip öncesi deste, indirilen paketler, erişilebilirlik, tablet/landscape, hızlı resume ve gelişmiş istatistik. 05 performans hedeflerini Macrobenchmark ile ölç, Baseline Profiles ve R8 uygula. Sonra release checklist."

Gate: gerçek düşük/orta segment cihaz, Android min ve güncel sürüm; 20–30 dk stress, cold/warm, jank, PSS, network; rakip hız kıyası ancak aynı cihaz ve karşılaştırılabilir senaryo. Play AAB imzalama, Data Safety, gizlilik, içerik hakları, reklam/YouTube compliance, açık kaynak atıfları, kullanıcı kontrolü. Yayın kullanıcı onayıyla; otomatik publish yok.

## Test matrisi (minimum)

| Sınıf | Önemli senaryolar |
|---|---|
| Parser | BOM, CRLF, UTF-8/TR, VTT NOTE, overlap, malformed, zero-duration, multi-line, injection |
| Clock | 0.5–2x, seek ileri/geri, pause, clip-relative ve source-absolute, offset/drift, concurrent callbacks |
| Player | lifecycle, rotation, background, audio focus, headset, corrupted file, unsupported codec, network |
| YouTube | official controls, ad, blocked embed, error 153, region, internet yok, dış link fallback |
| Storage | migration, full disk, download cancellation, checksum mismatch, rollback, deletion, process death |
| Lexicon | stable ID, schema/count/hash, duplicate, Turkish casing, inflection, contraction, phrase sense |
| Pedagoji | dictation variants, ambiguous answers, unmeasured skill, evidence, FSRS dates, hints |
| UI | TalkBack, 200% font, 48dp, dark/light, compact/tablet, landscape, reduced motion, keyboard |
| Security | ZIP traversal, size limits, untrusted text, cleartext, secret scanning, permissions, no upload |
| Rights | missing evidence, expired permission, platform restriction, transcript license, disabled catalog |

Örnek komutlar (proje gerçekten üretildikten sonra): `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` ; emulator bağlı ise `./gradlew :app:connectedDebugAndroidTest`; release/benchmark modülü kurulunca ilgili task'ları `./gradlew tasks` ile doğrula. Windows `gradlew.bat`. AI Studio'nun gerçek Gradle task'ına erişimi yoksa "çalıştırıldı" diye yazma. CI YAML stable JDK/Gradle cache ve secrets olmadan unit test, izinli test fixture; emulator CI opsiyonel.

## Hata yönetimi

Ajanın bir aşamayı tamamlayamaması durumunda: hangi komut, hangi hata, hangi iş etkilendi, yeniden üretim, en küçük çözüm, test. Sağlam eski commit'e geri dön; çalışan app'i toptan yeniden yazma. Ağır ASR veya CDN eksikliği temel native player/sözlük çalışmasını engellememeli. Hiçbir feature gizlice ücretli API'ye dönüştürülmez. Zorunlu hesap bağlantısı, lisans izni, fiziksel cihaz ve yayın yetkisi AI'nın tek başına tamamlayamayacağı işler olabilir; kullanıcıdan medya dosyası değil, gerektiğinde bu yetkiler istenir.
